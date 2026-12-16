import { test, expect } from '@playwright/test';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { captureSession, expectNoHorizontalOverflow, login, logout, monitorPageErrors, useSession } from './helpers.js';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const PHOTO = path.join(__dirname, 'fixtures', 'pcb.png');
const PIN = '246810';

/** A fresh 10-digit number for this test run, so demo data is never touched. */
function uniquePhone() {
  return '9' + String(Date.now() % 1_000_000_000).padStart(9, '0');
}

const state = {};

test.describe.configure({ mode: 'serial' });

test('register isolated collector and recycler, then admin approves the recycler', async ({ page, request }) => {
  state.collectorPhone = uniquePhone();
  await page.goto('/register/collector');
  await page.locator('#name').fill('E2E Collector');
  await page.locator('#phone').fill(state.collectorPhone);
  await page.locator('#pin').fill(PIN);
  await page.locator('#village').fill('Kuniyamuthur');
  await page.locator('#district').fill('Coimbatore');
  await page.locator('input[type="checkbox"]').check();
  await page.getByRole('button', { name: 'Create account' }).click();
  await expect.poll(() => new URL(page.url()).pathname).toBe('/collector');
  state.collectorSession = await captureSession(page);
  expect(state.collectorSession.token).toBeTruthy();
  await logout(page);

  state.recyclerPhone = uniquePhone();
  state.recyclerName = `E2E Recyclers ${state.recyclerPhone.slice(-4)}`;
  await page.goto('/register/recycler');
  await page.locator('#bname').fill(state.recyclerName);
  await page.locator('#rphone').fill(state.recyclerPhone);
  await page.locator('#authno').fill(`E2E/TEST/${state.recyclerPhone.slice(-6)}`);
  await page.locator('#rpin').fill(PIN);
  await page.getByRole('button', { name: 'Use my current location' }).click();
  await expect(page.getByText('Location captured')).toBeVisible();
  await page.locator('#loc-address').fill('SIDCO Industrial Estate');
  await page.locator('#loc-city').fill('Coimbatore');
  await page.locator('button.material-option', { hasText: 'PCB' }).click();
  await page.locator('input[type="checkbox"]').check();
  await page.getByRole('button', { name: 'Create account' }).click();
  await expect.poll(() => new URL(page.url()).pathname).toBe('/recycler');
  await expect(page.getByRole('alert')).toHaveCount(0);
  state.recyclerSession = await captureSession(page);
  expect(state.recyclerSession.token).toBeTruthy();
  await logout(page);

  await login(page, '9000000000', '432100', '/admin');
  await page.goto('/admin/recyclers');
  const row = page.locator('tbody tr', { hasText: state.recyclerName });
  await expect(row).toBeVisible();
  await row.getByRole('button', { name: 'Approve' }).click();
  await expect(row.getByText('Verified')).toBeVisible();
  await logout(page);

  // Give the fresh recycler buying prices so it is eligible in matching.
  const materials = await (await request.get('/api/materials')).json();
  const idByCode = Object.fromEntries(materials.map((m) => [m.code, m.id]));
  const updated = await request.put('/api/recycler/materials', {
    headers: { Authorization: `Bearer ${state.recyclerSession.token}` },
    data: {
      materials: [
        { materialId: idByCode.PCB, pricePerKg: 210 },
        { materialId: idByCode.CABLE, pricePerKg: 320 },
        { materialId: idByCode.BATTERY, pricePerKg: 48 },
      ],
      minQuantityKg: 5,
    },
  });
  expect(updated.ok()).toBeTruthy();
});

test('collector creates a lot with photo preview, confirms the AI suggestion and corrects the material', async ({ page, request }) => {
  const pageErrors = monitorPageErrors(page);
  await useSession(page, state.collectorSession);
  await page.goto('/collector');
  await page.getByRole('link', { name: 'Create a lot' }).first().click();
  await expect(page).toHaveURL(/\/collector\/new-lot$/);
  await expect(page.getByText('1. What material is it?')).toBeVisible();

  await page.locator('input[type="file"][accept="image/jpeg,image/png,image/webp"]').setInputFiles(PHOTO);
  const preview = page.locator('img[alt="Material photo"]');
  await expect(preview).toBeVisible();
  await expect(preview).toHaveAttribute('src', /^(blob:|data:|http|\/api\/media)/);
  // Wait for the server upload; the lot must be created with the uploaded photo path.
  await expect(page.getByText('Photo uploaded')).toBeVisible();

  await expect(page.getByText('Suggested material:')).toBeVisible({ timeout: 30_000 });
  await expect(page.locator('.ai-suggestion').getByText('PCB', { exact: true })).toBeVisible();
  await expect(page.getByText(/etid-v1/)).toBeVisible();
  await page.getByRole('button', { name: 'Confirm this material' }).click();
  await expect(page.locator('button.material-option.selected', { hasText: 'PCB' })).toBeVisible();

  await page.locator('#weight').fill('10');
  await page.getByRole('button', { name: 'Use my current location' }).click();
  await expect(page.getByText('Location captured')).toBeVisible();
  await page.locator('#loc-city').fill('Coimbatore');
  await page.getByRole('button', { name: 'Save lot' }).click();
  await expect(page).toHaveURL(/\/collector\/matches\/\d+$/);
  state.lotId = Number(page.url().split('/').pop());

  const authHeaders = { Authorization: `Bearer ${state.collectorSession.token}` };

  // Inference is scheduled after the lot commit; wait for the stored suggestion.
  await expect.poll(async () => {
    const ai = await (await request.get(`/api/lots/${state.lotId}/ai`, { headers: authHeaders })).json();
    return ai.items?.[0]?.suggestedMaterialCode || null;
  }, { timeout: 30_000 }).toBe('PCB');

  await page.getByRole('link', { name: 'Lot details' }).click();
  await expect(page).toHaveURL(new RegExp(`/collector/lots/${state.lotId}$`));
  await expect(page.getByRole('button', { name: 'Choose another material' })).toBeVisible();
  await page.getByRole('button', { name: 'Choose another material' }).click();
  await page.locator('select[id^="correct-"]').selectOption({ label: 'Cable' });
  await expect(page.getByText('Material corrected.')).toBeVisible();
  await expect(page.getByText('Collector corrected the material from PCB to Cable')).toBeVisible();

  await expect.poll(async () => {
    const lot = await (await request.get(`/api/lots/${state.lotId}`, { headers: authHeaders })).json();
    return lot.items?.[0]?.materialCode;
  }).toBe('CABLE');

  // Safe collector editing before any offer, selection or financial activity.
  await expect(page.getByRole('link', { name: 'Edit lot' })).toBeVisible();
  await page.getByRole('link', { name: 'Edit lot' }).click();
  await expect(page).toHaveURL(new RegExp(`/collector/lots/${state.lotId}/edit$`));
  await expect(page.getByRole('heading', { name: 'Edit lot' })).toBeVisible();
  await expectNoHorizontalOverflow(page);
  await page.locator('.topbar select').selectOption('ta');
  await expect(page.getByRole('heading', { name: 'லாட்டைத் திருத்து' })).toBeVisible();
  await expectNoHorizontalOverflow(page, [390, 768]);
  await page.locator('.topbar select').selectOption('en');
  await expect(page.getByRole('heading', { name: 'Edit lot' })).toBeVisible();

  await page.getByLabel('Estimated weight (kg)').fill('11');
  await page.getByLabel('Notes for the recycler').fill('Edited E2E note');
  await page.getByLabel('Reason (optional)').fill('Corrected weight before matching');
  await page.getByRole('button', { name: 'Review changes' }).click();
  const editDialog = page.getByRole('dialog');
  await expect(editDialog).toBeVisible();
  await page.setViewportSize({ width: 390, height: 844 });
  const dialogBox = await editDialog.boundingBox();
  expect(dialogBox.width).toBeLessThanOrEqual(390);
  const modalOverflow = await page.evaluate(
    () => document.documentElement.scrollWidth - window.innerWidth
  );
  expect(modalOverflow).toBeLessThanOrEqual(1);
  await page.setViewportSize({ width: 1280, height: 900 });
  await editDialog.getByRole('button', { name: 'Save changes' }).click();
  await expect(page).toHaveURL(new RegExp(`/collector/lots/${state.lotId}$`));
  await expect(page.getByText('Lot details saved.').first()).toBeVisible();
  await expect(page.getByText('Edit history', { exact: true })).toBeVisible();
  await expect(page.getByText('Edited by Collector').first()).toBeVisible();
  await expect(page.getByText('Weight: 10 kg → 11 kg').first()).toBeVisible();
  await expect(page.getByText('Corrected weight before matching').first()).toBeVisible();
  await expect(page.locator('.page-head').getByText('Edit lot')).toBeVisible();

  await page.getByRole('main').getByRole('link', { name: 'Find recycler' }).click();
  await expect(page).toHaveURL(new RegExp(`/collector/matches/${state.lotId}$`));
  const card = page.locator('.card').filter({ hasText: state.recyclerName }).first();
  await expect(card).toBeVisible();
  await card.getByRole('button', { name: 'Choose this recycler' }).click();
  const dialog = page.getByRole('dialog');
  await expect(dialog).toBeVisible();
  await dialog.getByRole('button', { name: /Yes, choose/ }).click();
  await expect(page).toHaveURL(new RegExp(`/collector/lots/${state.lotId}$`));
  await expect(page.getByText(state.recyclerName).first()).toBeVisible();
  await expect(page.getByText('Editing is locked for this lot.')).toBeVisible();
  await expect(page.getByRole('link', { name: 'Edit lot' })).toHaveCount(0);
  expect(pageErrors).toEqual([]);
});

test('recycler makes an offer, accepts the lot and submits the handover', async ({ page }) => {
  await useSession(page, state.recyclerSession);
  await page.goto('/recycler/lots');
  const card = page.locator('.card').filter({ hasText: 'Cable' }).first();
  await expect(card).toBeVisible();

  await card.getByRole('button', { name: 'Make an offer' }).click();
  let dialog = page.getByRole('dialog');
  await expect(dialog).toBeVisible();
  await dialog.locator('input[type="number"]').fill('205');
  await dialog.getByRole('button', { name: 'Make an offer' }).click();
  await expect(dialog).toBeHidden();
  await expect(page.getByText(/205/).first()).toBeVisible();

  await card.getByRole('button', { name: 'Accept lot' }).click();
  await expect(card.getByRole('button', { name: 'Confirm handover' })).toBeVisible();
  await card.getByRole('button', { name: 'Confirm handover' }).click();
  await expect(page).toHaveURL(new RegExp(`/recycler/lots/${state.lotId}/confirm$`));

  const numbers = page.locator('form input[type="number"]');
  await numbers.nth(0).fill('10');
  await numbers.nth(1).fill('320');
  await page.getByRole('button', { name: 'Confirm and create ledger entry' }).click();
  dialog = page.getByRole('dialog');
  await expect(dialog).toBeVisible();
  await dialog.getByRole('button', { name: 'Confirm and create ledger entry' }).click();
  await expect(page).toHaveURL(/\/recycler\/lots$/);
  await expect(page.locator('.card').filter({ hasText: 'Cable' }).first().getByText('Waiting for collector')).toBeVisible();
});

test('collector confirms the handover weights and price', async ({ page }) => {
  await useSession(page, state.collectorSession);
  await page.goto(`/collector/lots/${state.lotId}`);
  await page.getByRole('button', { name: 'Confirm weight and price' }).click();
  await expect(page.getByText('You confirmed the handover. The earning is now recorded.')).toBeVisible();
  await expect(page.getByText('Completed').first()).toBeVisible();
  await expect(page.getByText('No payment has been recorded yet.')).toBeVisible();
});

test('recycler records the payment', async ({ page }) => {
  await useSession(page, state.recyclerSession);
  await page.goto('/recycler/lots');
  const card = page.locator('.card').filter({ hasText: 'Cable' }).first();
  await card.getByRole('button', { name: 'Record payment' }).click();
  const dialog = page.getByRole('dialog');
  await expect(dialog).toBeVisible();
  const selects = dialog.locator('select');
  await selects.nth(0).selectOption('UPI');
  await selects.nth(1).selectOption('PAID');
  await dialog.locator('input[placeholder="UPI / bank reference"]').fill(`E2E-UPI-${state.recyclerPhone.slice(-4)}`);
  await dialog.getByRole('button', { name: 'Save' }).click();
  await expect(dialog).toBeHidden();
  await expect(page.getByText('Payment status: Paid')).toBeVisible();
});

test('collector confirms the payment receipt and sees the earning', async ({ page }) => {
  await useSession(page, state.collectorSession);
  await page.goto(`/collector/lots/${state.lotId}`);
  await page.getByRole('button', { name: 'I received this payment' }).click();
  await expect(page.getByText('Payment receipt confirmed.')).toBeVisible();
  await expect(page.getByText('Receipt confirmed', { exact: true })).toBeVisible();
  await expect(
    page.getByText('Collector confirmed receiving the recorded payment. This is a receipt statement, not a bank verification.')
  ).toBeVisible();

  await page.goto('/collector/earnings');
  await expect(page.getByText(/3,200/).first()).toBeVisible();
  await expect(page.getByText('Cable').first()).toBeVisible();
});

test('offline: lot is stored in IndexedDB, survives a failed sync, then syncs once', async ({ page, context, request }) => {
  await useSession(page, state.collectorSession);
  await page.goto('/collector/new-lot');
  await expect(page.getByText('1. What material is it?')).toBeVisible();

  await expect.poll(async () => page.evaluate(async () => {
    if (!('serviceWorker' in navigator)) return false;
    const registration = await navigator.serviceWorker.ready;
    return Boolean(registration.active);
  }), { timeout: 30_000 }).toBe(true);
  await page.reload();
  await expect.poll(() => page.evaluate(() => Boolean(navigator.serviceWorker.controller)), { timeout: 15_000 }).toBe(true);
  // Let the controlled page fetch and cache the material list before going offline.
  await expect(page.locator('button.material-option', { hasText: 'Cable' })).toBeVisible();
  await expect.poll(() => page.evaluate(async () => {
    const cache = await caches.open('circularchain-reference');
    const keys = await cache.keys();
    return keys.some((req) => new URL(req.url).pathname.startsWith('/api/materials'));
  }), { timeout: 15_000 }).toBe(true);

  await context.setOffline(true);
  await page.reload();
  await expect(page).toHaveURL(/\/collector\/new-lot$/);
  await expect(page.getByRole('heading', { name: 'Create a lot' })).toBeVisible();
  await expect(page.getByText('You are offline').first()).toBeVisible();

  await page.locator('button.material-option', { hasText: 'Cable' }).click();
  await page.locator('#weight').fill('7');
  await page.locator('#loc-city').fill('Offline Test City');
  await page.getByRole('button', { name: 'Save lot' }).click();
  await expect(page).toHaveURL(/\/collector\/lots$/);
  await expect(page.getByText('Saved on your phone').first()).toBeVisible();
  await expect(page.getByRole('button', { name: /Waiting to sync \(1\)/ })).toBeVisible();

  const pendingFromDb = () => page.evaluate(() => new Promise((resolve, reject) => {
    const open = indexedDB.open('circularchain');
    open.onerror = () => reject(open.error);
    open.onsuccess = () => {
      const db = open.result;
      try {
        const tx = db.transaction('pendingLots', 'readonly');
        const request2 = tx.objectStore('pendingLots').getAll();
        request2.onsuccess = () => {
          const rows = request2.result || [];
          db.close();
          resolve(rows.map((row) => ({
            clientUuid: row.clientUuid,
            materialId: row.materialId,
            weight: row.estimatedWeightKg,
            status: row.status,
            attempts: row.attempts || 0,
          })));
        };
        request2.onerror = () => reject(request2.error);
      } catch (err) {
        try { db.close(); } catch { /* ignore */ }
        reject(err);
      }
    };
  }));

  let pending = await pendingFromDb();
  expect(pending).toHaveLength(1);
  expect(pending[0].status).toBe('QUEUED');
  expect(Number(pending[0].weight)).toBe(7);
  const { clientUuid, materialId } = pending[0];

  // Reload offline: the queued lot survives and stays visible.
  await page.reload();
  await expect(page.getByText('Saved on phone').first()).toBeVisible();
  await expect(page.getByText(/Waiting to sync/).first()).toBeVisible();
  pending = await pendingFromDb();
  expect(pending).toHaveLength(1);

  // Failed sync: the server returns 500. Data must stay and an error must show.
  await page.route('**/api/lots/sync', (route) => route.fulfill({
    status: 500,
    contentType: 'application/json',
    body: JSON.stringify({ status: 500, code: 'INTERNAL_ERROR', message: 'Simulated server error' }),
  }));
  await context.setOffline(false);
  await page.evaluate(() => window.dispatchEvent(new Event('online')));
  await expect(page.getByRole('button', { name: 'Retry now' })).toBeVisible({ timeout: 20_000 });
  await expect(page.getByText(/Simulated server error/).first()).toBeVisible();
  pending = await pendingFromDb();
  expect(pending).toHaveLength(1);
  expect(pending[0].status).toBe('FAILED');
  expect(pending[0].attempts).toBe(1);

  const authHeaders = { Authorization: `Bearer ${state.collectorSession.token}` };
  const serverLots = () => request.get('/api/lots', { headers: authHeaders }).then((res) => res.json());
  expect((await serverLots()).filter((lot) => lot.city === 'Offline Test City')).toHaveLength(0);

  // Retry after the server recovers: the lot syncs and leaves IndexedDB.
  await page.unroute('**/api/lots/sync');
  await page.getByRole('button', { name: 'Retry now' }).click();
  await expect.poll(async () => (await pendingFromDb()).length, { timeout: 20_000 }).toBe(0);
  await expect(page.getByRole('button', { name: /Waiting to sync/ })).toHaveCount(0);
  await expect(page.locator('.card').filter({ hasText: 'Offline Test City' }).first()).toBeVisible({ timeout: 20_000 });

  const synced = (await serverLots()).filter((lot) => lot.city === 'Offline Test City');
  expect(synced).toHaveLength(1);
  expect(Number(synced[0].estimatedWeightKg)).toBe(7);

  // Replaying the same clientUuid must not create a second lot.
  const replay = await request.post('/api/lots/sync', {
    headers: authHeaders,
    data: { lots: [{ clientUuid, materialId, estimatedWeightKg: 7, city: 'Offline Test City' }] },
  });
  expect(replay.ok()).toBeTruthy();
  expect((await serverLots()).filter((lot) => lot.city === 'Offline Test City')).toHaveLength(1);
});

test('recycler can search, filter, clear and sort incoming lots, then open own history', async ({ page }) => {
  const pageErrors = monitorPageErrors(page);
  await useSession(page, state.recyclerSession);
  await page.goto('/recycler/lots');
  const card = page.locator('.card').filter({ hasText: 'Cable' }).first();
  await expect(card).toBeVisible();

  const search = page.getByLabel('Search lot, material, city or collector');
  await search.fill('E2E Collector');
  await expect(card).toBeVisible();
  await search.fill('no-such-lot-xyz');
  await expect(page.getByText('No lots match these filters')).toBeVisible();
  await page.getByRole('button', { name: 'Clear filters' }).last().click();
  await expect(card).toBeVisible();

  await page.getByLabel('Sort by').selectOption('weight_desc');
  await expect(card).toBeVisible();
  await page.getByRole('combobox', { name: 'Material', exact: true }).selectOption('CABLE');
  await expect(card).toBeVisible();
  await page.getByRole('button', { name: 'Clear filters' }).click();
  await expect(card).toBeVisible();

  await expectNoHorizontalOverflow(page);
  await page.locator('.topbar select').selectOption('ta');
  await expect(page.locator('.page-head h1')).toHaveText('வரும் லாட்கள்');
  await expectNoHorizontalOverflow(page, [390, 768]);
  await page.locator('.topbar select').selectOption('en');

  await page.goto('/recycler/transactions');
  await expect(page.locator('.page-head h1')).toHaveText('Payment and transaction history');
  await expect(page.getByText(/does not transfer money/i)).toBeVisible();
  await expect(page.locator('tbody tr').filter({ hasText: 'Cable' }).first()).toBeVisible();
  await expect(page.getByText('Receipt confirmed').first()).toBeVisible();
  await expectNoHorizontalOverflow(page);
  await page.locator('.topbar select').selectOption('ta');
  await expect(page.locator('.page-head h1')).toHaveText('கட்டண மற்றும் பரிவர்த்தனை வரலாறு');
  await expectNoHorizontalOverflow(page, [390, 768]);
  await page.locator('.topbar select').selectOption('en');
  expect(pageErrors).toEqual([]);
});

test('admin records a ledger adjustment on the isolated test lot and sees it in audit', async ({ page }) => {
  await login(page, '9000000000', '432100', '/admin');
  const pageErrors = monitorPageErrors(page);
  await page.goto('/admin/ledger');
  await expect(page.locator('.page-head h1')).toHaveText('Ledger adjustment');

  await page.getByLabel('Lot id').fill(String(state.lotId));
  await page.getByRole('button', { name: 'Load lot' }).click();
  await expect(page.getByText('E2E Collector').first()).toBeVisible();
  await expect(page.getByText('Handover for lot #' + state.lotId).first()).toBeVisible();

  await page.getByLabel('Adjustment amount (₹)').fill('-1.25');
  await page.getByLabel('Reason').fill('E2E adjustment correction');
  await page.getByRole('button', { name: 'Review adjustment' }).click();
  const dialog = page.getByRole('dialog');
  await expect(dialog).toBeVisible();
  await expect(dialog.getByText(/not a payment/i)).toBeVisible();
  await dialog.getByRole('button', { name: 'Add adjustment' }).click();
  await expect(page.getByText('Ledger adjustment recorded.')).toBeVisible();
  await expect(page.getByText('E2E adjustment correction').first()).toBeVisible();
  await expect(page.getByText('-₹1.25').first()).toBeVisible();
  await expectNoHorizontalOverflow(page);
  await page.locator('.topbar select').selectOption('ta');
  await expect(page.locator('.page-head h1')).toHaveText('பேரேட்டு திருத்தம்');
  await expectNoHorizontalOverflow(page, [390, 768]);
  await page.locator('.topbar select').selectOption('en');

  await page.goto('/admin/audit');
  await expect(page.locator('.page-head h1')).toHaveText('Audit log');
  await expect(page.getByText('LEDGER_ADJUSTMENT').first()).toBeVisible();
  await expectNoHorizontalOverflow(page);
  await page.locator('.topbar select').selectOption('ta');
  await expect(page.locator('.page-head h1')).toHaveText('தணிக்கை பதிவு');
  await expectNoHorizontalOverflow(page, [390, 768]);
  await page.locator('.topbar select').selectOption('en');
  expect(pageErrors).toEqual([]);

  await logout(page);
});
