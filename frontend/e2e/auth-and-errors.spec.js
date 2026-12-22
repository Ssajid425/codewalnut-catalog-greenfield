import { expect, test } from '@playwright/test';
import { signIn, signInAndWaitForResults, VIEWER } from './helpers.js';

test('invalid credentials show a generic error and keep the user signed out', async ({ page }) => {
  await signIn(page, { username: 'viewer', password: 'wrong-password' });
  await expect(page.getByRole('alert')).toHaveText('Invalid username or password');
  await expect(page.getByLabel('Username')).toBeVisible();
});

test('a 401 from the catalog clears the session and asks the user to sign in again', async ({ page }) => {
  await signInAndWaitForResults(page, VIEWER);
  await page.route('**/api/products/search**', (route) =>
    route.fulfill({ status: 401, contentType: 'application/json', body: '{"detail":"Token expired"}' }));

  await page.getByLabel('Product name starts with').fill('item');
  await expect(page.getByText('Your session has ended. Please sign in again.')).toBeVisible();
  await expect(page.getByLabel('Username')).toBeVisible();
  await expect(page.getByRole('button', { name: 'Sign out' })).toHaveCount(0);
});

test('a failing search API is shown to the user with a retry option', async ({ page }) => {
  await signInAndWaitForResults(page, VIEWER);
  await page.route('**/api/products/search**', (route) =>
    route.fulfill({ status: 500, contentType: 'application/json', body: '{}' }));

  await page.getByLabel('Product name starts with').fill('item');
  const alert = page.getByRole('alert');
  await expect(alert).toContainText('The server had a problem. Please try again.');

  await page.unroute('**/api/products/search**');
  await alert.getByRole('button', { name: 'Try again' }).click();
  await expect(page.getByText('47,064 products found', { exact: true })).toBeHidden();
  await expect(page.getByText(/products found$/)).toBeVisible();
  await expect(page.getByRole('alert')).toHaveCount(0);
});
