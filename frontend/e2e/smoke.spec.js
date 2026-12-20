import { test, expect } from '@playwright/test';
import { checkScreenResponsive, monitorPageErrors } from './helpers.js';

test('landing renders and language switch works', async ({ page }) => {
  const pageErrors = monitorPageErrors(page);
  await page.goto('/');
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
  await page.getByRole('combobox', { name: /language/i }).selectOption('ta');
  await expect(page.locator('html')).toHaveAttribute('lang', 'ta');
  expect(pageErrors).toEqual([]);
});

test('public pages are responsive in English and Tamil', async ({ page }) => {
  const pageErrors = monitorPageErrors(page);
  for (const path of ['/', '/login', '/register/collector', '/register/recycler', '/about', '/how-it-works', '/privacy']) {
    await checkScreenResponsive(page, path);
  }
  expect(pageErrors).toEqual([]);
});

test('login shows validation', async ({ page }) => {
  const pageErrors = monitorPageErrors(page);
  await page.goto('/login');
  await page.getByRole('button', { name: /log in/i }).click();
  await expect(page.getByRole('alert')).toBeVisible();
  expect(pageErrors).toEqual([]);
});
