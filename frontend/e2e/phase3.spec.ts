import { test, expect, Page } from '@playwright/test';

const reviewerPassword = 'Phase3Example!2026';

async function csrf(page: Page) {
  const response = await page.request.get('/api/v1/auth/csrf');
  expect(response.ok()).toBe(true);
  const { token, headerName } = await response.json();
  return { [headerName]: token as string };
}

async function signIn(page: Page, email: string, password: string) {
  await page.goto('/login');
  await page.getByLabel('Email address').fill(email);
  await page.getByLabel('Password', { exact: true }).fill(password);
  await page.getByRole('button', { name: 'Sign in to Northstar' }).click();
  await expect(page).toHaveURL(email === 'admin@northstar.demo' ? /\/admin$/ : /\/dashboard$/);
}

async function postMoney(page: Page, accountId: string, operation: string, amount: string) {
  return page.request.post(`/api/v1/accounts/${accountId}/transactions`, {
    headers: { ...await csrf(page), 'Idempotency-Key': crypto.randomUUID() },
    data: { operation, amount }
  });
}

test('statement pagination and filtering, admin controls, closed-account history', async ({ page }) => {
  test.setTimeout(90000);
  const email = `phase3-browser-${crypto.randomUUID()}@example.test`;
  const created = await page.request.post('/api/v1/auth/register', { headers: await csrf(page),
    data: { email, password: reviewerPassword, displayName: 'Statement Reviewer' } });
  expect(created.status()).toBe(201);
  await signIn(page, email, reviewerPassword);

  const opened = await page.request.post('/api/v1/accounts', { headers: await csrf(page), data: { type: 'SAVINGS' } });
  expect(opened.status()).toBe(201);
  const { id, accountNumber } = await opened.json();
  expect((await postMoney(page, id, 'DEPOSIT', '100')).ok()).toBe(true);
  for (let i = 0; i < 10; i++) expect((await postMoney(page, id, 'DEPOSIT', '1')).ok()).toBe(true);
  expect((await postMoney(page, id, 'WITHDRAWAL', '10')).ok()).toBe(true);

  await page.goto(`/accounts/${id}`);
  const statement = page.getByRole('table', { name: 'Statement transactions' });
  const rows = statement.locator('tbody tr');
  await expect(rows).toHaveCount(10);
  await expect(rows.first()).toContainText('Withdrawal');
  await expect(page.getByTestId('statement-opening')).toHaveText('₹0.00');
  await expect(page.getByTestId('statement-closing')).toHaveText('₹100.00');
  await page.getByRole('button', { name: 'Next statement page' }).click();
  await expect(rows).toHaveCount(2);
  await expect(rows.first().locator('.running-balance')).toHaveText('₹101.00');
  await expect(rows.last().locator('.running-balance')).toHaveText('₹100.00');
  await page.getByRole('button', { name: 'Previous statement page' }).click();
  await expect(rows).toHaveCount(10);
  await page.getByLabel('Filter by transaction type').selectOption('WITHDRAWAL');
  await page.getByRole('button', { name: 'Apply filters' }).click();
  await expect(rows).toHaveCount(1);
  await expect(rows.first().locator('.running-balance')).toHaveText('₹100.00');
  await page.getByLabel('From date').fill('1999-01-01');
  await page.getByLabel('To date').fill('1999-01-01');
  await page.getByRole('button', { name: 'Apply filters' }).click();
  await expect(page.getByText('No transactions match these filters.')).toBeVisible();
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true);

  await page.getByRole('button', { name: 'Sign out' }).click();
  await expect(page).toHaveURL(/\/login/);
  const demoPassword = process.env['DEMO_PASSWORD'] || 'Northstar!2026';
  await signIn(page, 'admin@northstar.demo', demoPassword);
  await page.getByLabel('Name or email').fill(email);
  await page.getByRole('button', { name: 'Search', exact: true }).click();
  await page.getByRole('row').filter({ hasText: email }).getByRole('button', { name: 'View accounts' }).click();
  await page.getByRole('row').filter({ hasText: accountNumber }).getByRole('button', { name: 'Manage' }).click();
  await expect(page.getByRole('heading', { name: `Account ${accountNumber}` })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Close account', exact: true })).toBeDisabled();
  await page.getByRole('button', { name: 'Freeze', exact: true }).click();
  await expect(page.getByRole('button', { name: 'Confirm freeze account' })).toBeDisabled();
  await page.getByLabel('Reason (required)').fill('Review demonstration');
  await page.getByRole('button', { name: 'Confirm freeze account' }).click();
  await expect(page.getByText('Account frozen.')).toBeVisible();
  await expect(page.getByText('ACTIVE → FROZEN')).toBeVisible();
  await expect(page.getByText('Review demonstration')).toBeVisible();
  await page.getByRole('button', { name: 'Back to directory' }).click();
  await page.getByLabel('Account status').selectOption('FROZEN');
  await page.getByRole('button', { name: 'Search', exact: true }).click();
  await expect(page.getByRole('row').filter({ hasText: accountNumber })).toContainText('FROZEN');
  await page.getByRole('row').filter({ hasText: accountNumber }).getByRole('button', { name: 'Manage' }).click();
  await page.getByRole('button', { name: 'Unfreeze', exact: true }).click();
  await page.getByLabel('Reason (required)').fill('Review completed');
  await page.getByRole('button', { name: 'Confirm unfreeze account' }).click();
  await expect(page.getByText('FROZEN → ACTIVE')).toBeVisible();

  await page.getByRole('button', { name: 'Sign out' }).click();
  await expect(page).toHaveURL(/\/login/);
  await signIn(page, email, reviewerPassword);
  expect((await postMoney(page, id, 'WITHDRAWAL', '100')).ok()).toBe(true);
  await page.getByRole('button', { name: 'Sign out' }).click();
  await expect(page).toHaveURL(/\/login/);
  await signIn(page, 'admin@northstar.demo', demoPassword);
  await page.getByRole('button', { name: 'Accounts', exact: true }).click();
  await page.getByLabel('Account number, customer name or email').fill(accountNumber);
  await page.getByRole('button', { name: 'Search', exact: true }).click();
  await page.getByRole('row').filter({ hasText: accountNumber }).getByRole('button', { name: 'Manage' }).click();
  await page.getByRole('button', { name: 'Close account', exact: true }).click();
  await page.getByLabel('Reason (required)').fill('Customer requested closure');
  await page.getByRole('button', { name: 'Confirm close account' }).click();
  await expect(page.getByText('This account is permanently closed.')).toBeVisible();
  await expect(page.getByText('ACTIVE → CLOSED')).toBeVisible();

  await page.getByRole('button', { name: 'Sign out' }).click();
  await expect(page).toHaveURL(/\/login/);
  await signIn(page, email, reviewerPassword);
  await page.goto(`/accounts/${id}`);
  await expect(page.getByText('Money movements require an active account.')).toBeVisible();
  await expect(statement).toBeVisible();
  await expect(rows.first().locator('.running-balance')).toHaveText('₹0.00');
});
