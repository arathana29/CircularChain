import { test, expect } from '@playwright/test';
import { expectNoHorizontalOverflow, login, logout } from './helpers.js';

test.describe('authentication, roles and navigation', () => {
  test('demo accounts log in and route to their own role area', async ({ page }) => {
    await login(page, '9876543210', '123456', '/collector');
    await expect(page.getByRole('link', { name: 'My lots' }).first()).toBeVisible();
    for (const path of ['/collector', '/collector/lots', '/collector/earnings', '/collector/new-lot']) {
      await page.goto(path);
      await expect(page.locator('.page-head h1')).toBeVisible();
      await expectNoHorizontalOverflow(page);
    }
    await logout(page);

    await login(page, '9876500001', '123456', '/recycler');
    await expect(page.getByRole('link', { name: 'Incoming lots' }).first()).toBeVisible();
    for (const path of ['/recycler', '/recycler/lots', '/recycler/prices', '/recycler/transactions']) {
      await page.goto(path);
      await expect(page.locator('.page-head h1')).toBeVisible();
      await expectNoHorizontalOverflow(page);
    }
    await logout(page);

    await login(page, '9000000000', '432100', '/admin');
    await expect(page.getByRole('heading', { name: 'Platform overview' })).toBeVisible();
    await expect(page.getByText('AI material intelligence')).toBeVisible();
    await expect(page.getByText(/etid-v1/).first()).toBeVisible();
    await logout(page);
  });

  test('protected routes redirect and role boundaries hold', async ({ page }) => {
    await page.goto('/admin');
    await expect(page).toHaveURL(/\/login$/);

    await login(page, '9876543210', '123456', '/collector');
    await page.goto('/admin');
    await expect(page).toHaveURL(/\/collector$/);
    await page.goto('/recycler/lots');
    await expect(page).toHaveURL(/\/collector$/);
    await page.goto('/recycler/transactions');
    await expect(page).toHaveURL(/\/collector$/);
    await page.goto('/admin/audit');
    await expect(page).toHaveURL(/\/collector$/);
    await page.goto('/collector/lots');
    await expect(page.locator('.page-head h1')).toHaveText('My lots');
    await logout(page);

    await login(page, '9876500001', '123456', '/recycler');
    await page.goto('/collector');
    await expect(page).toHaveURL(/\/recycler$/);
    await page.goto('/admin');
    await expect(page).toHaveURL(/\/recycler$/);
    await logout(page);
  });

  test('admin can open the management pages', async ({ page }) => {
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
      await page.goto(path);
      await expect(page.locator('.page-head h1')).toHaveText(heading);
      await expectNoHorizontalOverflow(page);
    }
    await expect(page.locator('.page-head')).toBeVisible();
    await logout(page);
  });

  test('login shows a validation error for empty fields', async ({ page }) => {
    await page.goto('/login');
    await page.getByRole('button', { name: 'Log in' }).click();
    await expect(page.getByRole('alert')).toBeVisible();
  });
});

test.describe('mobile navigation at 390px', () => {
  test.use({ viewport: { width: 390, height: 844 } });

  test('menu opens the sidebar and navigation works', async ({ page }) => {
    await login(page, '9876543210', '123456', '/collector');
    await expect(page.locator('.mobile-nav')).toBeVisible();

    await page.getByRole('button', { name: 'Menu' }).click();
    const sidebar = page.locator('aside.sidebar.open');
    await expect(sidebar).toBeVisible();
    await sidebar.getByRole('link', { name: 'My lots' }).click();
    await expect(page).toHaveURL(/\/collector\/lots$/);
    await expect(page.locator('.page-head h1')).toHaveText('My lots');
    await expect(page.locator('aside.sidebar')).not.toHaveClass(/open/);

    await logout(page);
  });
});
