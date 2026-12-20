import { test, expect } from '@playwright/test';
import {
  captureSession,
  checkScreenResponsive,
  languageSelect,
  login,
  logout,
  makeExpiredAccessToken,
  monitorPageErrors,
  useSession,
} from './helpers.js';

test.describe('authentication, roles and navigation', () => {
  test('demo accounts log in and route to their own role area', async ({ page }) => {
    const pageErrors = monitorPageErrors(page);

    await login(page, '9876543210', '123456', '/collector');
    await expect(page.locator('.user-role')).toHaveText('Collector');
    await expect(page.getByRole('link', { name: 'My lots' }).first()).toBeVisible();
    for (const path of ['/collector', '/collector/lots', '/collector/earnings', '/collector/new-lot', '/collector/prices', '/collector/safety']) {
      await checkScreenResponsive(page, path);
    }
    await logout(page);

    await login(page, '9876500001', '123456', '/recycler');
    await expect(page.locator('.user-role')).toHaveText('Recycler');
    await expect(page.getByRole('link', { name: 'Incoming lots' }).first()).toBeVisible();
    for (const path of ['/recycler', '/recycler/lots', '/recycler/prices', '/recycler/transactions']) {
      await checkScreenResponsive(page, path);
    }
    await logout(page);

    await login(page, '9000000000', '432100', '/admin');
    await expect(page.locator('.user-role')).toHaveText('Admin');
    await expect(page.getByRole('heading', { name: 'Platform overview' })).toBeVisible();
    await expect(page.getByText('AI material intelligence')).toBeVisible();
    await expect(page.getByText(/etid-v1/).first()).toBeVisible();
    await logout(page);

    expect(pageErrors).toEqual([]);
  });

  test('protected routes redirect and role boundaries hold', async ({ page }) => {
    const pageErrors = monitorPageErrors(page);
    await page.goto('/admin');
    await expect(page).toHaveURL(/\/login$/);

    await login(page, '9876543210', '123456', '/collector');
    for (const path of ['/admin', '/admin/users', '/admin/materials', '/admin/prices', '/recycler/lots', '/recycler/transactions', '/admin/audit']) {
      await page.goto(path);
      await expect(page).toHaveURL(/\/collector$/);
    }
    await page.goto('/collector/lots');
    await expect(page.locator('.page-head h1')).toHaveText('My lots');
    await logout(page);

    await login(page, '9876500001', '123456', '/recycler');
    for (const path of ['/collector', '/collector/earnings', '/admin', '/admin/ledger']) {
      await page.goto(path);
      await expect(page).toHaveURL(/\/recycler$/);
    }
    await page.goto('/recycler/transactions');
    await expect(page.locator('.page-head h1')).toHaveText('Payment and transaction history');
    await logout(page);

    expect(pageErrors).toEqual([]);
  });

  test('admin can open the management pages in English and Tamil at all widths', async ({ page }) => {
    const pageErrors = monitorPageErrors(page);
    await login(page, '9000000000', '432100', '/admin');
    for (const [path, heading] of [
      ['/admin/recyclers', 'Recycler management'],
      ['/admin/materials', 'Material management'],
      ['/admin/prices', 'Market price management'],
      ['/admin/users', 'Users'],
      ['/admin/transactions', 'Transactions'],
      ['/admin/ledger', 'Ledger adjustment'],
      ['/admin/audit', 'Audit log'],
    ]) {
      await checkScreenResponsive(page, path, { heading });
    }
    await logout(page);
    expect(pageErrors).toEqual([]);
  });

  test('login shows a validation error for empty fields', async ({ page }) => {
    const pageErrors = monitorPageErrors(page);
    await page.goto('/login');
    await page.getByRole('button', { name: 'Log in' }).click();
    await expect(page.getByRole('alert')).toBeVisible();
    expect(pageErrors).toEqual([]);
  });
});

test.describe('expired access token handling', () => {
  async function createIsolatedCollector(request) {
    const phone = `98${String(Date.now()).slice(-8)}`;
    const response = await request.post('/api/auth/register', {
      data: {
        name: 'Session Expiry Test',
        phone,
        pin: '123456',
        city: 'Coimbatore',
        preferredLanguage: 'en',
        consentAccepted: true,
      },
    });
    expect(response.ok(), await response.text()).toBeTruthy();
    const auth = await response.json();
    return {
      phone,
      session: { token: auth.token, refresh: auth.refreshToken, user: auth.user },
    };
  }

  test('expired access token refreshes once and the protected page loads', async ({ page, request }) => {
    const { session } = await createIsolatedCollector(request);
    const refreshCalls = [];
    page.on('request', (req) => {
      if (new URL(req.url()).pathname === '/api/auth/refresh') refreshCalls.push(req.method());
    });
    const pageErrors = monitorPageErrors(page, {
      allow: [
        /http 401 .*\/api\/(lots|auth\/me|auth\/refresh)/,
        /console: Failed to load resource: the server responded with a status of 401/,
      ],
    });

    await useSession(page, session);
    await page.goto('/collector');
    await expect(page.getByRole('link', { name: 'My lots' }).first()).toBeVisible();
    const before = await captureSession(page);
    const expired = makeExpiredAccessToken(before.token);
    await page.evaluate((token) => localStorage.setItem('cc_token', token), expired);

    // In-app navigation triggers a protected API request with the expired token.
    await page.getByRole('link', { name: 'My lots' }).first().click();
    await expect(page).toHaveURL(/\/collector\/lots$/);
    await expect(page.locator('.page-head h1')).toHaveText('My lots');

    // Wait for the 401 response and the single silent refresh to finish.
    await expect.poll(async () => (await captureSession(page)).token, { timeout: 10000 })
      .not.toBe(expired);
    await expect.poll(() => refreshCalls.length, { timeout: 10000 }).toBe(1);

    const after = await captureSession(page);
    expect(after.token).not.toBe(expired);
    expect(after.token).not.toBe(before.token);
    expect(after.refresh).not.toBe(before.refresh);
    expect(refreshCalls).toHaveLength(1);
    expect(pageErrors).toEqual([]);
  });

  test('failed refresh redirects to login, clears the session and does not loop', async ({ page, request }) => {
    const { session } = await createIsolatedCollector(request);
    const refreshCalls = [];
    page.on('request', (req) => {
      if (new URL(req.url()).pathname === '/api/auth/refresh') refreshCalls.push(req.method());
    });
    const pageErrors = monitorPageErrors(page, {
      allow: [
        /http 401 .*\/api\/(lots|auth\/me|auth\/refresh)/,
        /console: Failed to load resource: the server responded with a status of 401/,
      ],
    });

    await useSession(page, session);
    await page.goto('/collector');
    await expect(page.getByRole('link', { name: 'My lots' }).first()).toBeVisible();
    const before = await captureSession(page);
    const expired = makeExpiredAccessToken(before.token);
    await page.evaluate((token) => {
      localStorage.setItem('cc_token', token);
      localStorage.setItem('cc_refresh', 'not-a-valid-refresh-token');
    }, expired);

    await page.getByRole('link', { name: 'My lots' }).first().click();
    await expect(page).toHaveURL(/\/login$/);
    await expect(page.locator('#phone')).toBeVisible();
    await expect(page.locator('.page-head h1')).toHaveCount(0);

    // Wait to confirm there is no retry loop or late protected response.
    await page.waitForTimeout(1200);
    const cleared = await page.evaluate(() => ({
      token: localStorage.getItem('cc_token'),
      refresh: localStorage.getItem('cc_refresh'),
      user: localStorage.getItem('cc_user'),
    }));
    expect(cleared).toEqual({ token: null, refresh: null, user: null });
    expect(refreshCalls).toHaveLength(1);
    expect(pageErrors).toEqual([]);
  });
});

test.describe('mobile navigation at 390px', () => {
  test.use({ viewport: { width: 390, height: 844 } });

  test('menu opens the sidebar and navigation works', async ({ page }) => {
    const pageErrors = monitorPageErrors(page);
    await login(page, '9876543210', '123456', '/collector');
    await expect(page.locator('.mobile-nav')).toBeVisible();

    await page.getByRole('button', { name: 'Menu' }).click();
    const sidebar = page.locator('aside.sidebar.open');
    await expect(sidebar).toBeVisible();
    await sidebar.getByRole('link', { name: 'My lots' }).click();
    await expect(page).toHaveURL(/\/collector\/lots$/);
    await expect(page.locator('.page-head h1')).toHaveText('My lots');
    await expect(page.locator('aside.sidebar')).not.toHaveClass(/open/);

    // Language switch is available on the mobile layout too.
    await languageSelect(page).selectOption('ta');
    await expect(page.locator('html')).toHaveAttribute('lang', 'ta');
    await languageSelect(page).selectOption('en');

    await logout(page);
    expect(pageErrors).toEqual([]);
  });
});
