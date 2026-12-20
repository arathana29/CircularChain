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

function fieldControl(scope, page, label) {
  const escaped = label.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  return scope
    .locator('.field')
    .filter({ has: page.locator('label', { hasText: new RegExp(`^\\s*${escaped}\\s*$`) }) })
    .locator('input, textarea, select')
    .first();
}

const state = {};

test.describe.configure({ mode: 'serial' });

test('register isolated collector and recycler, then admin approves the recycler', async ({ page, request }) => {
  const pageErrors = monitorPageErrors(page);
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
  state.adminSession = await captureSession(page);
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
  expect(pageErrors).toEqual([]);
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

  // Cancel the selection through the UI. The lot returns to Ready, but editing
  // stays locked because a non-SYNCED journey event now exists.
  await page.getByRole('button', { name: 'Choose this recycler — Change' }).click();
  const changeDialog = page.getByRole('dialog');
  await expect(changeDialog).toBeVisible();
  await changeDialog.getByRole('button', { name: 'Confirm' }).click();
  await expect(page).toHaveURL(new RegExp(`/collector/matches/${state.lotId}$`));
  await page.goto(`/collector/lots/${state.lotId}`);
  await expect(page.locator('.page-head').getByText('Ready')).toBeVisible();
  await expect(page.getByText('Editing is locked for this lot.')).toBeVisible();
  await expect(page.getByRole('link', { name: 'Edit lot' })).toHaveCount(0);

  // Select the same recycler again so the rest of the workflow can continue.
  await page.getByRole('main').getByRole('link', { name: 'Find recycler' }).click();
  const cardAgain = page.locator('.card').filter({ hasText: state.recyclerName }).first();
  await expect(cardAgain).toBeVisible();
  await cardAgain.getByRole('button', { name: 'Choose this recycler' }).click();
  await page.getByRole('dialog').getByRole('button', { name: /Yes, choose/ }).click();
  await expect(page).toHaveURL(new RegExp(`/collector/lots/${state.lotId}$`));
  await expect(page.locator('.page-head').getByText('Recycler selected')).toBeVisible();
  expect(pageErrors).toEqual([]);
});

test('recycler makes an offer, accepts the lot and submits the handover', async ({ page }) => {
  const pageErrors = monitorPageErrors(page);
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
  expect(pageErrors).toEqual([]);
});

test('collector confirms the handover weights and price', async ({ page }) => {
  const pageErrors = monitorPageErrors(page);
  await useSession(page, state.collectorSession);
  await page.goto(`/collector/lots/${state.lotId}`);
  await page.getByRole('button', { name: 'Confirm weight and price' }).click();
  await expect(page.getByText('You confirmed the handover. The earning is now recorded.')).toBeVisible();
  await expect(page.getByText('Completed').first()).toBeVisible();
  await expect(page.getByText('No payment has been recorded yet.')).toBeVisible();
  expect(pageErrors).toEqual([]);
});

test('recycler records the payment', async ({ page }) => {
  const pageErrors = monitorPageErrors(page);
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
  expect(pageErrors).toEqual([]);
});

test('collector confirms the payment receipt and sees the earning', async ({ page }) => {
  const pageErrors = monitorPageErrors(page);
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
  expect(pageErrors).toEqual([]);
});

test('offline: lot is stored in IndexedDB, survives a failed sync, then syncs once', async ({ page, context, request }) => {
  const pageErrors = monitorPageErrors(page, {
    allow: [
      /ERR_INTERNET_DISCONNECTED/,
      /net::ERR_FAILED/,
      /http 500 \((xhr|fetch)\): \/api\/lots\/sync/,
      /status of 500/,
    ],
  });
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
  await page.getByRole('button', { name: 'Use my current location' }).click();
  await expect(page.getByText('Location captured')).toBeVisible();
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
  state.offlineLotId = synced[0].id;

  // Replaying the same clientUuid must not create a second lot.
  const replay = await request.post('/api/lots/sync', {
    headers: authHeaders,
    data: { lots: [{ clientUuid, materialId, estimatedWeightKg: 7, city: 'Offline Test City' }] },
  });
  expect(replay.ok()).toBeTruthy();
  expect((await serverLots()).filter((lot) => lot.city === 'Offline Test City')).toHaveLength(1);
  expect(pageErrors).toEqual([]);
});

test('recycler rejects a lot, collector re-selects, then collector rejects handover numbers', async ({ page }) => {
  const pageErrors = monitorPageErrors(page);
  await useSession(page, state.collectorSession);
  await page.goto(`/collector/matches/${state.offlineLotId}`);
  const card = page.locator('.card').filter({ hasText: state.recyclerName }).first();
  await expect(card).toBeVisible();
  await card.getByRole('button', { name: 'Choose this recycler' }).click();
  await page.getByRole('dialog').getByRole('button', { name: /Yes, choose/ }).click();
  await expect(page).toHaveURL(new RegExp(`/collector/lots/${state.offlineLotId}$`));
  await expect(page.locator('.page-head').getByText('Recycler selected')).toBeVisible();

  // Recycler rejects the lot with an optional reason.
  await useSession(page, state.recyclerSession);
  await page.goto('/recycler/lots');
  const incomingCard = page.locator('.card').filter({ hasText: 'Offline Test City' }).first();
  await expect(incomingCard).toBeVisible();
  await incomingCard.getByRole('button', { name: 'Reject' }).click();
  const rejectDialog = page.getByRole('dialog');
  await expect(rejectDialog).toBeVisible();
  await fieldControl(rejectDialog, page, 'Reason (optional)').fill('E2E recycler cannot take this lot');
  await rejectDialog.getByRole('button', { name: 'Yes, reject' }).click();
  await expect(rejectDialog).toBeHidden();
  await expect(page.locator('.card').filter({ hasText: 'Offline Test City' })).toHaveCount(0);

  // Collector sees the rejection and can choose again.
  await useSession(page, state.collectorSession);
  await page.goto(`/collector/lots/${state.offlineLotId}`);
  await expect(page.locator('.page-head').getByText('Rejected', { exact: true })).toBeVisible();
  await expect(page.getByText(/E2E recycler cannot take this lot/).first()).toBeVisible();
  await page.getByRole('main').getByRole('link', { name: 'Find recycler' }).click();
  const cardAgain = page.locator('.card').filter({ hasText: state.recyclerName }).first();
  await expect(cardAgain).toBeVisible();
  await cardAgain.getByRole('button', { name: 'Choose this recycler' }).click();
  await page.getByRole('dialog').getByRole('button', { name: /Yes, choose/ }).click();
  await expect(page).toHaveURL(new RegExp(`/collector/lots/${state.offlineLotId}$`));

  // Recycler accepts and submits final numbers.
  await useSession(page, state.recyclerSession);
  await page.goto('/recycler/lots');
  const acceptedCard = page.locator('.card').filter({ hasText: 'Offline Test City' }).first();
  await expect(acceptedCard.getByRole('button', { name: 'Accept lot' })).toBeVisible();
  await acceptedCard.getByRole('button', { name: 'Accept lot' }).click();
  await expect(acceptedCard.getByRole('button', { name: 'Confirm handover' })).toBeVisible();
  await acceptedCard.getByRole('button', { name: 'Confirm handover' }).click();
  await expect(page).toHaveURL(new RegExp(`/recycler/lots/${state.offlineLotId}/confirm$`));
  const numbers = page.locator('form input[type="number"]');
  await numbers.nth(0).fill('7');
  await numbers.nth(1).fill('320');
  await page.getByRole('button', { name: 'Confirm and create ledger entry' }).click();
  const confirmDialog = page.getByRole('dialog');
  await expect(confirmDialog).toBeVisible();
  await confirmDialog.getByRole('button', { name: 'Confirm and create ledger entry' }).click();
  await expect(page).toHaveURL(/\/recycler\/lots$/);

  // Collector rejects the final numbers; the handover goes under review.
  await useSession(page, state.collectorSession);
  await page.goto(`/collector/lots/${state.offlineLotId}`);
  await page.getByRole('button', { name: 'Reject these numbers' }).click();
  const handoverRejectDialog = page.getByRole('dialog');
  await expect(handoverRejectDialog).toBeVisible();
  await handoverRejectDialog.getByRole('button', { name: 'Reject these numbers' }).click();
  await expect(page.locator('.page-head').getByText('Under review')).toBeVisible();
  await expect(page.getByText('This handover is under review.')).toBeVisible();
  await expect(
    page.getByText('You rejected the final numbers. The lot is under review.').first()
  ).toBeVisible();
  expect(pageErrors).toEqual([]);
});

test('API security: other recycler, wrong roles, invalid tokens and private fields', async ({ request }) => {
  const ownTransactions = await (await request.get('/api/recycler/transactions', {
    headers: { Authorization: `Bearer ${state.recyclerSession.token}` },
  })).json();
  const ownRecord = ownTransactions.find((row) => row.lotId === state.lotId);
  expect(ownRecord).toBeTruthy();
  expect('collectorPhone' in ownRecord).toBe(false);
  expect('address' in ownRecord).toBe(false);

  const demoLogin = await request.post('/api/auth/login', {
    data: { phone: '9876500001', pin: '123456' },
  });
  expect(demoLogin.ok()).toBeTruthy();
  const otherRecyclerToken = (await demoLogin.json()).token;
  const authOther = { Authorization: `Bearer ${otherRecyclerToken}` };

  expect((await request.get(`/api/recycler/lots/${state.lotId}`, { headers: authOther })).status()).toBe(403);
  expect((await request.post(`/api/recycler/lots/${state.lotId}/accept`, { headers: authOther })).status()).toBe(403);
  expect((await request.post(`/api/recycler/lots/${state.lotId}/confirm-handover`, {
    headers: authOther,
    data: { actualWeightKg: 1, finalPricePerKg: 1, paymentMode: 'CASH' },
  })).status()).toBe(403);
  const otherTransactions = await (await request.get('/api/recycler/transactions', { headers: authOther })).json();
  expect(otherTransactions.some((row) => row.lotId === state.lotId)).toBe(false);

  // Invalid or missing authentication is rejected.
  expect((await request.get('/api/lots')).status()).toBe(401);
  expect((await request.get('/api/lots', { headers: { Authorization: 'Bearer invalid.token' } })).status()).toBe(401);
  expect((await request.get('/api/lots', { headers: { Authorization: `Bearer ${otherRecyclerToken}` } })).status()).toBe(403);

  // Collector and recycler cannot call admin mutations.
  const collectorAuth = { Authorization: `Bearer ${state.collectorSession.token}` };
  const recyclerAuth = { Authorization: `Bearer ${state.recyclerSession.token}` };
  const adminAuth = { Authorization: `Bearer ${state.adminSession.token}` };
  expect((await request.get('/api/admin/users', { headers: collectorAuth })).status()).toBe(403);
  expect((await request.put(`/api/admin/users/${state.collectorSession.user.accountId}/active?active=false`, { headers: collectorAuth })).status()).toBe(403);
  expect((await request.post('/api/admin/materials', { headers: collectorAuth, data: { code: 'BLOCKED', name: 'Blocked' } })).status()).toBe(403);
  expect((await request.post('/api/admin/prices', { headers: collectorAuth, data: {} })).status()).toBe(403);
  expect((await request.get('/api/admin/users', { headers: recyclerAuth })).status()).toBe(403);
  expect((await request.post('/api/admin/materials', { headers: recyclerAuth, data: { code: 'BLOCKED', name: 'Blocked' } })).status()).toBe(403);
  expect((await request.post('/api/admin/prices', { headers: recyclerAuth, data: {} })).status()).toBe(403);
  expect((await request.get('/api/recycler/transactions', { headers: adminAuth })).status()).toBe(403);
  expect((await request.get('/api/lots', { headers: adminAuth })).status()).toBe(403);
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
  const pageErrors = monitorPageErrors(page);
  await useSession(page, state.adminSession);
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
  await page.setViewportSize({ width: 390, height: 844 });
  const dialogBox = await dialog.boundingBox();
  expect(dialogBox.width).toBeLessThanOrEqual(390);
  const modalOverflow = await page.evaluate(
    () => document.documentElement.scrollWidth - window.innerWidth
  );
  expect(modalOverflow).toBeLessThanOrEqual(1);
  await page.setViewportSize({ width: 1280, height: 900 });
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
});

test('admin deactivates and reactivates an isolated user, blocks self-deactivation and wrong roles', async ({ page, request }) => {
  const pageErrors = monitorPageErrors(page);
  await useSession(page, state.adminSession);
  await page.goto('/admin/users');

  const row = page.locator('tbody tr', { hasText: state.collectorPhone }).first();
  await expect(row).toBeVisible();
  await expect(row.getByText('Active', { exact: true })).toBeVisible();
  await row.getByRole('button', { name: 'Deactivate' }).click();
  await expect(row.getByText('Inactive', { exact: true })).toBeVisible();
  await expect(row.getByRole('button', { name: 'Activate' })).toBeVisible();
  await expect(page.getByText('Account status updated.').first()).toBeVisible();

  const meAfterDeactivate = await request.get('/api/auth/me', {
    headers: { Authorization: `Bearer ${state.collectorSession.token}` },
  });
  expect(meAfterDeactivate.status()).toBe(401);

  await page.reload();
  const rowAfterReload = page.locator('tbody tr', { hasText: state.collectorPhone }).first();
  await expect(rowAfterReload.getByText('Inactive', { exact: true })).toBeVisible();
  await rowAfterReload.getByRole('button', { name: 'Activate' }).click();
  await expect(rowAfterReload.getByText('Active', { exact: true })).toBeVisible();
  await page.reload();
  await expect(page.locator('tbody tr', { hasText: state.collectorPhone }).first().getByText('Active', { exact: true })).toBeVisible();

  // Find the demo administrator's own row through the real pagination.
  let adminRow = page.locator('tbody tr', { hasText: '9000000000' });
  for (let index = 0; index < 20 && (await adminRow.count()) === 0; index += 1) {
    const next = page.getByRole('button', { name: 'Next' });
    if (await next.isDisabled()) break;
    await Promise.all([
      page.waitForResponse((response) => response.url().includes('/api/admin/users') && response.ok()),
      next.click(),
    ]);
    adminRow = page.locator('tbody tr', { hasText: '9000000000' });
  }
  await expect(adminRow.first()).toBeVisible();
  await expect(adminRow.first().getByRole('button')).toBeDisabled();

  const selfAttempt = await request.put(`/api/admin/users/${state.adminSession.user.accountId}/active?active=false`, {
    headers: { Authorization: `Bearer ${state.adminSession.token}` },
  });
  expect(selfAttempt.status()).toBe(400);
  expect(pageErrors).toEqual([]);
});

test('admin creates, edits, deactivates an isolated material and sees it after refresh', async ({ page }) => {
  const pageErrors = monitorPageErrors(page, {
    allow: [
      /http 409 \((xhr|fetch)\): \/api\/admin\/materials/,
      /status of 409/,
    ],
  });
  const suffix = String(Date.now() % 1_000_000).padStart(6, '0');
  state.materialCode = `E2EQA${suffix}`;
  state.materialName = `E2E QA Material ${suffix}`;
  state.materialNameEdited = `${state.materialName} Edited`;

  await useSession(page, state.adminSession);
  await page.goto('/admin/materials');
  await page.getByRole('button', { name: 'Add material' }).click();
  const dialog = page.getByRole('dialog');
  await expect(dialog).toBeVisible();

  await dialog.getByRole('button', { name: 'Save' }).click();
  await expect(dialog.getByText('Code and name are required.')).toBeVisible();

  await fieldControl(dialog, page, 'Code').fill('PCB');
  await fieldControl(dialog, page, 'Name').fill('Duplicate PCB');
  await dialog.getByRole('button', { name: 'Save' }).click();
  await expect(dialog.getByText(/already exists/i)).toBeVisible();

  await fieldControl(dialog, page, 'Code').fill(state.materialCode);
  await fieldControl(dialog, page, 'Name').fill(state.materialName);
  await fieldControl(dialog, page, 'Description').fill('Isolated material created by the Day 5 browser test');
  await dialog.getByRole('button', { name: 'Save' }).click();
  await expect(dialog).toBeHidden();

  const createdRow = page.locator('tbody tr', { hasText: state.materialName });
  await expect(createdRow).toBeVisible();
  await page.reload();
  await expect(page.locator('tbody tr', { hasText: state.materialName })).toBeVisible();

  await page.locator('tbody tr', { hasText: state.materialName }).getByRole('button', { name: 'Edit' }).click();
  const editDialog = page.getByRole('dialog');
  await expect(editDialog).toBeVisible();
  await page.setViewportSize({ width: 390, height: 844 });
  const modalBox = await editDialog.boundingBox();
  expect(modalBox.width).toBeLessThanOrEqual(390);
  const overflow = await page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth);
  expect(overflow).toBeLessThanOrEqual(1);
  await page.setViewportSize({ width: 1280, height: 900 });
  await fieldControl(editDialog, page, 'Name').fill(state.materialNameEdited);
  const hazardous = fieldControl(editDialog, page, 'Hazardous material');
  await hazardous.selectOption('yes');
  await editDialog.getByRole('button', { name: 'Save' }).click();
  await expect(editDialog).toBeHidden();

  const editedRow = page.locator('tbody tr', { hasText: state.materialNameEdited });
  await expect(editedRow).toBeVisible();
  await expect(editedRow.getByText('Hazardous material')).toBeVisible();
  await page.reload();
  await expect(page.locator('tbody tr', { hasText: state.materialNameEdited })).toBeVisible();
  expect(pageErrors).toEqual([]);
});

test('admin validates and creates an isolated price, checks refresh and deactivates the test material', async ({ page, request }) => {
  const pageErrors = monitorPageErrors(page);
  await useSession(page, state.adminSession);
  await page.goto('/admin/prices');
  const form = page.locator('form').first();
  const materialSelect = fieldControl(form, page, 'Material');
  await expect(materialSelect.locator('option', { hasText: state.materialNameEdited })).toHaveCount(1);

  // Invalid inputs are rejected before any request is sent.
  await form.getByRole('button', { name: 'Add' }).click();
  await expect(page.getByText('Choose a material to begin.')).toBeVisible();

  await materialSelect.selectOption({ label: state.materialNameEdited });
  const priceInput = fieldControl(form, page, 'Price per kg (₹)');
  const locationInput = fieldControl(form, page, 'Location');
  const sourceInput = fieldControl(form, page, 'Source');
  const dateInput = fieldControl(form, page, 'Source date');

  await priceInput.fill('0');
  await form.getByRole('button', { name: 'Add' }).click();
  await expect(page.getByText('Enter a price greater than zero.')).toBeVisible();

  await priceInput.fill('100');
  await locationInput.fill('');
  await form.getByRole('button', { name: 'Add' }).click();
  await expect(page.getByText('Enter a location.')).toBeVisible();

  await locationInput.fill('Coimbatore');
  await sourceInput.fill('   ');
  await form.getByRole('button', { name: 'Add' }).click();
  await expect(page.getByText('Enter a source for the price.')).toBeVisible();

  const source = `QA E2E isolated source ${state.materialCode}`;
  await sourceInput.fill(source);
  await dateInput.fill('2099-01-01');
  await form.getByRole('button', { name: 'Add' }).click();
  await expect(page.getByText('Choose a source date that is not in the future.')).toBeVisible();

  const today = new Date().toISOString().slice(0, 10);
  await dateInput.fill(today);
  await form.getByRole('button', { name: 'Add' }).click();
  await expect(page.getByText('Price record added.').first()).toBeVisible();

  const recordRow = page.locator('tbody tr', { hasText: source });
  await expect(recordRow).toBeVisible();
  await expect(recordRow).toContainText(state.materialNameEdited);
  await expect(recordRow).toContainText('100');
  await page.reload();
  await expect(page.locator('tbody tr', { hasText: source })).toContainText(state.materialNameEdited);

  const prices = await (await request.get('/api/admin/prices', {
    headers: { Authorization: `Bearer ${state.adminSession.token}` },
  })).json();
  const saved = prices.records.find((record) => record.source === `QA E2E isolated source ${state.materialCode}`);
  expect(saved).toBeTruthy();
  expect(saved.materialCode).toBe(state.materialCode);
  expect(Number(saved.pricePerKg)).toBe(100);

  // Deactivate the isolated material so it does not enter the public catalogue.
  await page.goto('/admin/materials');
  const materialRow = page.locator('tbody tr', { hasText: state.materialNameEdited });
  await materialRow.getByRole('button', { name: 'Deactivate' }).click();
  await expect(materialRow.getByText('No', { exact: true })).toBeVisible();
  await expect(materialRow.getByRole('button', { name: 'Activate' })).toBeVisible();
  await page.reload();
  await expect(page.locator('tbody tr', { hasText: state.materialNameEdited }).getByRole('button', { name: 'Activate' })).toBeVisible();
  const publicMaterials = await (await request.get('/api/materials')).json();
  expect(publicMaterials.some((material) => material.code === state.materialCode)).toBe(false);
  expect(pageErrors).toEqual([]);
});

test('admin rejects the isolated recycler and the status persists after refresh', async ({ page }) => {
  const pageErrors = monitorPageErrors(page);
  await useSession(page, state.adminSession);
  await page.goto('/admin/recyclers');
  const row = page.locator('tbody tr', { hasText: state.recyclerName });
  await expect(row.getByText('Verified')).toBeVisible();
  await row.getByRole('button', { name: 'Reject', exact: true }).click();
  const dialog = page.getByRole('dialog');
  await expect(dialog).toBeVisible();
  await dialog.getByRole('button', { name: 'Reject', exact: true }).click();
  await expect(dialog).toBeHidden();
  await expect(row.getByText('Pending', { exact: true })).toBeVisible();
  await expect(row.getByRole('button', { name: 'Approve' })).toBeVisible();
  await page.reload();
  const reloadedRow = page.locator('tbody tr', { hasText: state.recyclerName });
  await expect(reloadedRow.getByText('Pending', { exact: true })).toBeVisible();
  await expect(reloadedRow.getByRole('button', { name: 'Approve' })).toBeVisible();
  expect(pageErrors).toEqual([]);
});
