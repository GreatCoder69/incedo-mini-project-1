import { expect, test, Page } from '@playwright/test';

const password = process.env['DEMO_PASSWORD'] || 'Northstar!2026';

async function csrf(page: Page) {
  const response = await page.request.get('/api/v1/auth/csrf');
  expect(response.ok()).toBe(true);
  const { token, headerName } = await response.json();
  return { [headerName]: token as string };
}

test('admin can rerun a completed month and filter top accounts by dates and limit', async ({ page }) => {
  test.setTimeout(60000);
  const email = `report-${crypto.randomUUID()}@example.test`;
  const registered = await page.request.post('/api/v1/auth/register', { headers: await csrf(page),
    data: { email, displayName: 'Report Reviewer', password } });
  expect(registered.status()).toBe(201);
  const signedIn = await page.request.post('/api/v1/auth/login', { headers: await csrf(page), form: { email, password } });
  expect(signedIn.status()).toBe(204);
  const opened = await page.request.post('/api/v1/accounts', { headers: await csrf(page), data: { type: 'CURRENT' } });
  expect(opened.status()).toBe(201);
  const { id } = await opened.json();
  const deposit = await page.request.post(`/api/v1/accounts/${id}/transactions`, {
    headers: { ...await csrf(page), 'Idempotency-Key': crypto.randomUUID() }, data: { operation: 'DEPOSIT', amount: '50.00' }
  });
  expect(deposit.ok()).toBe(true);
  await page.goto('/admin/reports');
  await expect(page).toHaveURL(/\/dashboard$/);
  await page.getByRole('button', { name: 'Sign out' }).click();
  await expect(page).toHaveURL(/\/login/);
  await page.getByLabel('Email address').fill('admin@northstar.demo');
  await page.getByLabel('Password', { exact: true }).fill(password);
  await page.getByRole('button', { name: 'Sign in to InceVault' }).click();
  await page.getByRole('link', { name: 'Reports' }).click();
  await expect(page).toHaveURL(/\/admin\/reports$/);
  const runButton = page.getByRole('button', { name: 'Run interest for', exact: false });
  await expect(runButton).toBeEnabled();
  const month = await page.getByLabel('Interest month').inputValue();
  expect(month).toMatch(/^\d{4}-\d{2}$/);
  await page.getByRole('button', { name: 'Run interest for ' + month }).click();
  await page.getByRole('button', { name: 'Confirm interest run' }).click();
  await expect(page.getByText(/\d+ new credits?\. 0 errors\./)).toBeVisible();
  const runs = page.getByRole('table', { name: 'Recent interest runs' });
  await expect(runs.locator('tbody tr').first()).toContainText('COMPLETED');
  await runButton.click();
  await page.getByRole('button', { name: 'Confirm interest run' }).click();
  await expect(page.getByText('0 new credits. 0 errors.')).toBeVisible();

  await page.getByRole('button', { name: 'Top accounts' }).click();
  const table = page.getByRole('table', { name: 'Top accounts by transaction volume' });
  await expect(table).toBeVisible();
  await page.getByLabel('Top N').fill('1');
  await page.getByRole('button', { name: 'Apply report filters' }).click();
  await expect(table.locator('tbody tr')).toHaveCount(1);
  await page.getByLabel('From date').fill('1998-01-01');
  await page.getByLabel('To date').fill('1998-01-02');
  await page.getByRole('button', { name: 'Apply report filters' }).click();
  await expect(page.getByText('No transactions match this date range.')).toBeVisible();
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true);
});
