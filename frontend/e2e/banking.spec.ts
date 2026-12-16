import { test, expect, Page } from '@playwright/test';

const password = 'Phase2Example!2026';

async function registerAndSignIn(page: Page) {
  const email = `phase2-${crypto.randomUUID()}@example.test`;
  await page.goto('/register');
  await page.getByLabel('Full name').fill('Test Customer');
  await page.getByLabel('Email address').fill(email);
  await page.getByLabel('Password', { exact: true }).fill(password);
  await page.getByRole('button', { name: 'Create profile' }).click();
  await expect(page.getByRole('status')).toContainText('Profile created');
  await page.getByLabel('Email address').fill(email);
  await page.getByLabel('Password', { exact: true }).fill(password);
  await page.getByRole('button', { name: 'Sign in to Northstar' }).click();
  await expect(page.getByText('No accounts yet.', { exact: false })).toBeVisible();
}

async function openAccount(page: Page, type: 'SAVINGS' | 'CURRENT') {
  await page.getByRole('button', { name: 'Open account', exact: true }).click();
  await page.getByLabel('Account type').selectOption(type);
  await page.getByRole('button', { name: 'Confirm account opening' }).click();
  const card = page.getByRole('link', { name: new RegExp(`^${type} account ending`) });
  await expect(card).toContainText('₹0.00');
  await card.click();
  const number = page.getByText('Account number', { exact: true }).locator('..').locator('dd');
  await expect(number).toHaveText(/^\d{12}$/);
  return (await number.textContent())!;
}

async function review(page: Page, type: 'DEPOSIT' | 'WITHDRAWAL' | 'TRANSFER', amount: string, destination?: string) {
  await page.getByLabel('Transaction type', { exact: true }).selectOption(type);
  await page.getByLabel('Amount (₹)').fill(amount);
  if (destination) await page.getByLabel('Destination account number').fill(destination);
  await page.getByRole('button', { name: 'Review transaction' }).click();
  await expect(page.getByRole('heading', { name: 'Review transaction' })).toBeVisible();
  await page.getByRole('button', { name: 'Confirm transaction' }).click();
}

test('onboarding, zero-balance accounts, receipts, overdraft rejection, transfer and refresh', async ({ page }) => {
  await registerAndSignIn(page);
  const currentNumber = await openAccount(page, 'CURRENT');
  await page.getByRole('link', { name: 'Back to overview' }).click();
  const savingsNumber = await openAccount(page, 'SAVINGS');
  expect(savingsNumber).not.toBe(currentNumber);

  await review(page, 'DEPOSIT', '1000.50');
  await expect(page.getByRole('heading', { name: 'Deposit complete' })).toBeVisible();
  await expect(page.getByTestId('receipt-reference')).toHaveText(/^[\da-f-]{36}$/);
  await expect(page.getByTestId('available-balance')).toHaveText('₹1,000.50');

  await review(page, 'WITHDRAWAL', '100.25');
  await expect(page.getByRole('heading', { name: 'Withdrawal complete' })).toBeVisible();
  await expect(page.getByTestId('available-balance')).toHaveText('₹900.25');
  await review(page, 'WITHDRAWAL', '901.00');
  await expect(page.getByRole('alert')).toContainText('Insufficient funds');
  await expect(page.getByTestId('available-balance')).toHaveText('₹900.25');

  await review(page, 'TRANSFER', '300.10', currentNumber);
  await expect(page.getByRole('heading', { name: 'Transfer complete' })).toBeVisible();
  await expect(page.getByTestId('available-balance')).toHaveText('₹600.15');
  await page.reload();
  await expect(page.getByTestId('available-balance')).toHaveText('₹600.15');
  await page.getByRole('link', { name: 'Back to overview' }).click();
  await expect(page.getByRole('link', { name: /^CURRENT account ending/ })).toContainText('₹300.10');
  await expect(page.getByTestId('total-balance')).toHaveText('₹900.25');
  expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true);
});

test('recover after losing the response and refreshing, without a second deposit', async ({ page }) => {
  await registerAndSignIn(page);
  await openAccount(page, 'SAVINGS');

  let originalReceipt: string | undefined;
  const route = '**/api/v1/accounts/*/transactions';
  await page.route(route, async request => {
    const response = await request.fetch();
    expect(response.ok()).toBe(true);
    originalReceipt = (await response.json()).reference;
    await request.abort('failed');
  }, { times: 1 });
  await review(page, 'DEPOSIT', '11.25');
  await expect(page.getByRole('alert')).toContainText('could not be confirmed');
  await page.reload();
  await expect(page.getByTestId('available-balance')).toHaveText('₹11.25');
  await page.getByRole('button', { name: 'Retry same transaction' }).click();
  expect(originalReceipt).toBeDefined();
  await expect(page.getByTestId('receipt-reference')).toHaveText(originalReceipt!);
  await expect(page.getByTestId('available-balance')).toHaveText('₹11.25');
});
