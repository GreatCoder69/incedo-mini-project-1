import { test, expect, Page } from '@playwright/test';

const password = process.env['DEMO_PASSWORD'] || 'Northstar!2026';
async function login(page: Page, email = 'aarav@northstar.demo') {
  await page.goto('/login');
  await page.getByLabel('Email address').fill(email);
  await page.getByLabel('Password', { exact: true }).fill(password);
  await page.getByRole('button', { name: 'Sign in to Northstar' }).click();
}

test('customer journey, refresh, account detail, logout, and protected route', async ({ page }) => {
  const pageErrors: string[] = [];
  page.on('pageerror', error => pageErrors.push(error.message));
  await page.goto('/dashboard');
  await expect(page).toHaveURL(/\/login/);
  await login(page);
  await expect(page.getByRole('heading', { name: 'Hello, Aarav.' })).toBeVisible();
  await expect(page.getByTestId('total-balance')).toHaveText('₹0.00');
  await expect(page.locator('.account-card')).toHaveCount(2);
  await page.reload();
  await expect(page.getByRole('heading', { name: 'Hello, Aarav.' })).toBeVisible();
  await page.getByRole('link', { name: 'SAVINGS account ending 0001' }).click();
  await expect(page.getByRole('heading', { name: 'Savings account.' })).toBeVisible();
  await expect(page.locator('dd').filter({ hasText: '100000000001' })).toBeVisible();
  await page.reload();
  await expect(page.getByRole('heading', { name: 'Savings account.' })).toBeVisible();
  await page.getByRole('button', { name: 'Sign out' }).click();
  await expect(page).toHaveURL(/\/login/);
  await page.goto('/dashboard');
  await expect(page).toHaveURL(/\/login/);
  expect(pageErrors).toEqual([]);
});

test('wrong password stays on login and displays an actionable error', async ({ page }) => {
  await page.goto('/login');
  await page.getByLabel('Email address').fill('aarav@northstar.demo');
  await page.getByLabel('Password', { exact: true }).fill('wrong-password');
  await page.getByRole('button', { name: 'Sign in to Northstar' }).click();
  await expect(page.getByRole('alert')).toContainText('Email or password is incorrect');
  await expect(page).toHaveURL(/\/login/);
});

test('admin gets live summary and cannot navigate into customer dashboard', async ({ page }) => {
  await login(page, 'admin@northstar.demo');
  await expect(page.getByRole('heading', { name: 'Administration.' })).toBeVisible();
  const customers = page.locator('.admin-metrics .metric-card').first().locator('strong');
  await expect(customers).toBeVisible();
  expect(Number(await customers.textContent())).toBeGreaterThanOrEqual(2);
  await page.goto('/dashboard');
  await expect(page).toHaveURL(/\/admin/);
  await page.getByRole('button', { name: 'Sign out' }).click();
  await expect(page).toHaveURL(/\/login/);
});

test('second customer sees only their account and layouts do not overflow', async ({ page }) => {
  await login(page, 'isha@northstar.demo');
  await expect(page.getByRole('heading', { name: 'Hello, Isha.' })).toBeVisible();
  await expect(page.locator('.account-card')).toHaveCount(1);
  await expect(page.locator('.account-card')).toContainText('0003');
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true);
});

test('screenshots for visual review', async ({ page }, testInfo) => {
  await page.goto('/login');
  await expect(page.locator('.login-layout')).toHaveCSS('display', 'grid');
  await page.screenshot({ path: testInfo.outputPath('login.png'), fullPage: true });
  await login(page);
  await expect(page.locator('.account-card')).toHaveCount(2);
  await expect(page.locator('.app-layout')).toHaveCSS('display', 'grid');
  await page.screenshot({ path: testInfo.outputPath('dashboard.png'), fullPage: true });
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true);
});
