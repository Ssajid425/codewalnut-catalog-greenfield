import { expect, test } from '@playwright/test';
import { productIds, signInAndWaitForResults, VIEWER } from './helpers.js';

test('viewer signs in, filters, pages through results and sees no Hide control', async ({ page }) => {
  await signInAndWaitForResults(page, VIEWER);
  await expect(page.getByRole('button', { name: /^Hide/ })).toHaveCount(0);

  // Prefix search + category filter (A3), prices in USD.
  await page.getByLabel('Product name starts with').fill(' ALPHA ');
  await page.getByLabel('Category').selectOption('TOOLS');
  await expect(page.getByText('3 products found', { exact: true })).toBeVisible();
  await expect(productIds(page)).toHaveText(['FIX-001', 'FIX-002', 'FIX-003']);
  await expect(page.locator('tbody tr').first()).toContainText('$100.00');

  // Server-side paging with Previous/Next.
  await page.getByLabel('Product name starts with').fill('item');
  await page.getByLabel('Category').selectOption('');
  await expect(page.getByText('Page 1 of 2,353')).toBeVisible();
  await page.getByRole('button', { name: 'Next' }).click();
  await expect(page.getByText('Page 2 of 2,353')).toBeVisible();
  await expect(productIds(page).first()).toHaveText('P000022');
  await page.getByRole('button', { name: 'Previous' }).click();
  await expect(page.getByText('Page 1 of 2,353')).toBeVisible();

  // Changing a filter resets to the first page.
  await page.getByRole('button', { name: 'Next' }).click();
  await expect(page.getByText('Page 2 of 2,353')).toBeVisible();
  await page.getByLabel('Category').selectOption('OFFICE');
  await expect(page.getByText('Page 1 of 785')).toBeVisible();

  // No results.
  await page.getByLabel('Product name starts with').fill('zzz-no-such-product');
  await expect(page.getByText('No products match your search.')).toBeVisible();
});
