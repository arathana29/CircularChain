import { expect } from '@playwright/test';
import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import { fileURLToPath } from 'node:url';

/** Reads the local JWT secret without logging it, for a signed expired-token test. */
function localJwtSecret() {
  if (process.env.JWT_SECRET) return process.env.JWT_SECRET.trim();
  const envPath = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../../.env');
  if (!fs.existsSync(envPath)) return null;
  for (const line of fs.readFileSync(envPath, 'utf8').split(/\r?\n/)) {
    if (!line.startsWith('JWT_SECRET=')) continue;
    let value = line.slice('JWT_SECRET='.length).trim();
    if ((value.startsWith('"') && value.endsWith('"')) ||
        (value.startsWith("'") && value.endsWith("'"))) {
      value = value.slice(1, -1);
    }
    return value;
  }
  return null;
}

/**
 * Creates a correctly signed JWT whose exp is one hour in the past. Used only
 * by the browser session-expiry tests; the secret is never printed.
 */
export function makeExpiredAccessToken(validToken) {
  const secret = localJwtSecret();
  if (!secret) throw new Error('JWT_SECRET is required for the expired-token browser test');
  const payload = JSON.parse(Buffer.from(validToken.split('.')[1], 'base64url').toString('utf8'));
  const now = Math.floor(Date.now() / 1000);
  payload.iat = now - 7200;
  payload.exp = now - 3600;
  payload.jti = crypto.randomUUID();
  const header = Buffer.from(JSON.stringify({ alg: 'HS256', typ: 'JWT' })).toString('base64url');
  const body = Buffer.from(JSON.stringify(payload)).toString('base64url');
  const signature = crypto.createHmac('sha256', secret)
    .update(`${header}.${body}`).digest('base64url');
  return `${header}.${body}.${signature}`;
}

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

/** Returns the language select on a page, including public/auth screens. */
export function languageSelect(page) {
  return page.locator('select').filter({ has: page.locator('option[value="ta"]') }).first();
}

/** Checks overflow and obvious clipped button/heading text in English and Tamil. */
export async function checkScreenResponsive(page, path, { heading } = {}) {
  await page.goto(path);
  const h1 = heading
    ? page.locator('.page-head h1').first()
    : page.locator('h1').first();
  await expect(h1).toBeVisible();
  if (heading) await expect(h1).toHaveText(heading);
  await expectNoHorizontalOverflow(page);
  await expectNoClippedText(page);
  const select = languageSelect(page);
  await select.selectOption('ta');
  await expect(page.locator('html')).toHaveAttribute('lang', 'ta');
  await expect(h1).toBeVisible();
  await expectNoHorizontalOverflow(page);
  await expectNoClippedText(page);
  await select.selectOption('en');
  await expect(page.locator('html')).toHaveAttribute('lang', 'en');
  if (heading) await expect(h1).toHaveText(heading);
}

/** Checks visible buttons and main headings for clipped text. */
export async function expectNoClippedText(page) {
  const clipped = await page.evaluate(() => {
    const nodes = document.querySelectorAll('button, a.btn, .page-head h1');
    return [...nodes]
      .filter((el) => {
        const rect = el.getBoundingClientRect();
        const style = getComputedStyle(el);
        if (rect.width === 0 || rect.height === 0 || style.visibility === 'hidden') return false;
        return el.clientWidth > 0 && el.scrollWidth > el.clientWidth + 2;
      })
      .map((el) => `${el.tagName.toLowerCase()}: ${(el.textContent || '').trim().slice(0, 60)} (${el.scrollWidth} > ${el.clientWidth})`);
  });
  expect(clipped, 'clipped controls or headings').toEqual([]);
}

/**
 * Collects unexpected page errors, console errors, failed requests and HTTP >= 400
 * responses, including failed image/media loads. Expected negative tests must pass
 * narrow allow rules instead of hiding all errors.
 */
export function monitorPageErrors(page, { allow = [] } = {}) {
  const errors = [];
  const isAllowed = (text) =>
    allow.some((rule) => (rule instanceof RegExp ? rule.test(text) : text.includes(rule)));
  const record = (text) => {
    if (!isAllowed(text)) errors.push(text);
  };

  page.on('pageerror', (err) => record(`pageerror: ${err.message}`));
  page.on('console', (msg) => {
    if (msg.type() === 'error') record(`console: ${msg.text()}`);
  });
  page.on('response', (response) => {
    if (response.status() >= 400) {
      const type = response.request().resourceType();
      record(`http ${response.status()} (${type}): ${new URL(response.url()).pathname}`);
    }
  });
  page.on('requestfailed', (request) => {
    const reason = request.failure()?.errorText || 'unknown';
    const type = request.resourceType();
    // Navigation can cancel an in-flight fetch or image load. Real failures
    // still surface as HTTP errors, ERR_FAILED or a missing image.
    if (reason.includes('net::ERR_ABORTED')) return;
    record(`request failed (${type}): ${new URL(request.url()).pathname} (${reason})`);
  });
  page.on('crash', () => record('page crashed'));
  return errors;
}
