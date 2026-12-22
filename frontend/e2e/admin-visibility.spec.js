import { expect, test } from '@playwright/test';
import { ADMIN, productIds, setVisibility, signInAndWaitForResults } from './helpers.js';

test.afterEach(async ({ request }) => {
  await setVisibility(request, 'FIX-007', true);
});

test('admin hides a product and it disappears from search results', async ({ page }) => {
  await signInAndWaitForResults(page, ADMIN);
  await page.getByLabel('Product name starts with').fill('alpha');
  await page.getByLabel('Category').selectOption('OFFICE');
  await expect(productIds(page)).toHaveText(['FIX-007']);

  await page.getByRole('button', { name: 'Hide Alpha Notebook (FIX-007)' }).click();

  await expect(page.getByText('“Alpha Notebook” (FIX-007) is now hidden.')).toBeVisible();
  await expect(page.getByText('No products match your search.')).toBeVisible();
});
