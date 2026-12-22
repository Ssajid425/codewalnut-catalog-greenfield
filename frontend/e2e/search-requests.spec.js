import { expect, test } from '@playwright/test';
import { productIds, signInAndWaitForResults, VIEWER } from './helpers.js';

const searchQuery = (url) => new URL(url).searchParams.get('q');
const isSearch = (url) => new URL(url).pathname === '/api/products/search';

test('rapid typing sends one request for the final text, not one per keystroke', async ({ page }) => {
  await signInAndWaitForResults(page, VIEWER);
  const queries = [];
  page.on('request', (request) => {
    if (isSearch(request.url())) queries.push(searchQuery(request.url()));
  });

  // 50 ms between keys is faster than the 300 ms debounce.
  await page.getByLabel('Product name starts with').pressSequentially('alpha', { delay: 50 });
  await expect(page.getByText('4 products found', { exact: true })).toBeVisible();

  expect(queries).toEqual(['alpha']);
});

test('a delayed response for an older query never replaces newer results', async ({ page }) => {
  await signInAndWaitForResults(page, VIEWER);

  // Hold the response for "alp" until the newer query has been answered and rendered.
  let releaseOldResponse;
  const oldResponseReleased = new Promise((resolve) => { releaseOldResponse = resolve; });
  let oldRouteDone;
  const oldRouteFinished = new Promise((resolve) => { oldRouteDone = resolve; });
  await page.route((url) => isSearch(url.href) && searchQuery(url.href) === 'alp', async (route) => {
    try {
      const response = await route.fetch();
      await oldResponseReleased;
      await route.fulfill({ response });
    } catch {
      // The app aborted the stale request; that is an acceptable outcome too.
    } finally {
      oldRouteDone();
    }
  });

  const search = page.getByLabel('Product name starts with');
  const oldRequestSent = page.waitForRequest((request) => isSearch(request.url()) && searchQuery(request.url()) === 'alp');
  await search.fill('alp');
  await oldRequestSent;

  await search.fill('alpha note');
  await expect(page.getByText('1 product found', { exact: true })).toBeVisible();
  await expect(productIds(page)).toHaveText(['FIX-007']);

  releaseOldResponse();
  await oldRouteFinished;

  await expect(page.getByText('1 product found', { exact: true })).toBeVisible();
  await expect(productIds(page)).toHaveText(['FIX-007']);
  await expect(search).toHaveValue('alpha note');
});
