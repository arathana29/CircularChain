import { expect } from '@playwright/test';

/** Restores a saved session before the app loads, without another login request. */
export async function useSession(page, session) {
  await page.addInitScript((saved) => {
    localStorage.setItem('cc_token', saved.token);
    localStorage.setItem('cc_refresh', saved.refresh);
    localStorage.setItem('cc_user', JSON.stringify(saved.user));
  }, session);
}

/** Captures the current browser session for later steps in the serial workflow. */
export async function captureSession(page) {
  return page.evaluate(() => ({
    token: localStorage.getItem('cc_token'),
    refresh: localStorage.getItem('cc_refresh'),
    user: JSON.parse(localStorage.getItem('cc_user')),
  }));
}

/** Logs in through the real login page and waits for the role home route. */
export async function login(page, phone, pin, expectedPath) {
  await page.goto('/login');
  await expect(page.locator('#phone')).toBeVisible();
  await page.locator('#phone').fill(phone);
  await page.locator('#pin').fill(pin);
  await page.getByRole('button', { name: 'Log in' }).click();
  await expect(page).toHaveURL(new RegExp(`${expectedPath.replace(/\//g, '\\/')}$`));
}

/** Signs out from the sidebar, opening the mobile menu on narrow screens. */
export async function logout(page) {
  const width = page.viewportSize()?.width ?? 1280;
  if (width <= 960) {
    await page.getByRole('button', { name: 'Menu' }).click();
  }
  const signOut = page.getByRole('button', { name: 'Sign out' }).first();
  await expect(signOut).toBeVisible();
  await signOut.click();
  await expect(page).toHaveURL(/\/login$/);
}

/** Checks the main widths without changing the test's final viewport. */
export async function expectNoHorizontalOverflow(page, widths = [390, 768, 1024, 1280]) {
  const original = page.viewportSize();
  for (const width of widths) {
    const height = width === 390 ? 844 : width === 768 ? 1024 : width === 1024 ? 768 : 900;
    await page.setViewportSize({ width, height });
    const overflow = await page.evaluate(
      () => document.documentElement.scrollWidth - window.innerWidth
    );
    expect(overflow, `horizontal overflow at ${width}px`).toBeLessThanOrEqual(1);
  }
  if (original) await page.setViewportSize(original);
}

/** Collects unexpected console/page errors and failed HTTP responses. */
export function monitorPageErrors(page) {
  const errors = [];
  page.on('pageerror', (err) => errors.push(`pageerror: ${err.message}`));
  page.on('console', (msg) => {
    if (msg.type() === 'error') errors.push(`console: ${msg.text()}`);
  });
  page.on('response', (response) => {
    if (response.status() >= 400) {
      errors.push(`http ${response.status()}: ${new URL(response.url()).pathname}`);
    }
  });
  page.on('requestfailed', (request) => {
    const reason = request.failure()?.errorText || 'unknown';
    if (!reason.includes('net::ERR_ABORTED')) {
      errors.push(`request failed: ${new URL(request.url()).pathname} (${reason})`);
    }
  });
  return errors;
}
