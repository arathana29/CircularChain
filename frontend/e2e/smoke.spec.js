import { test, expect } from '@playwright/test';

test('landing renders and language switch works', async ({ page }) => {
  await page.goto('/');
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
  await page.getByRole('combobox', { name: /language/i }).selectOption('ta');
  await expect(page.locator('html')).toHaveAttribute('lang', 'ta');
});

test('login shows validation', async ({ page }) => {
  await page.goto('/login');
  await page.getByRole('button', { name: /log in/i }).click();
  await expect(page.getByRole('alert')).toBeVisible();
});
