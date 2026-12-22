import { expect } from '@playwright/test';

export const VIEWER = { username: 'viewer', password: 'ViewerDemo123!' };
export const ADMIN = { username: 'admin', password: 'AdminDemo123!' };

export async function signIn(page, { username, password }) {
  await page.goto('/');
  await page.getByLabel('Username').fill(username);
  await page.getByLabel('Password').fill(password);
  await page.getByRole('button', { name: 'Sign in' }).click();
}

/** Signs in and waits until the first (unfiltered) results are on screen. */
export async function signInAndWaitForResults(page, user) {
  await signIn(page, user);
  await expect(page.getByText('47,064 products found', { exact: true })).toBeVisible();
}

export function productIds(page) {
  return page.locator('tbody tr td:first-child');
}

/** Restores a product's visibility through the real API (via the Vite proxy), so tests can repeat. */
export async function setVisibility(request, id, active) {
  const login = await request.post('/api/auth/login', { data: ADMIN });
  expect(login.ok()).toBeTruthy();
  const { accessToken } = await login.json();
  const response = await request.patch(`/api/products/${id}/visibility`, {
    headers: { Authorization: `Bearer ${accessToken}` },
    data: { active },
  });
  expect(response.status()).toBe(204);
}
