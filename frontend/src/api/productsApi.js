import { apiRequest } from './apiClient.js';

/**
 * GET /api/products/search (catalog-service, port 8082). Paging happens on the server.
 * @param {{ q: string, category: string, page: number, size: number }} params
 * @param {{ signal?: AbortSignal }} [options]
 * @returns {Promise<{ items: Array<{id: string, name: string, category: string, priceCents: number}>,
 *                     page: number, size: number, total: number, totalPages: number }>}
 */
export function searchProducts({ q, category, page, size }, { signal } = {}) {
  const query = new URLSearchParams({ q, category, page: String(page), size: String(size) });
  return apiRequest(`/api/products/search?${query}`, { signal });
}

/** PATCH /api/products/{id}/visibility (ADMIN only). Resolves to null on 204. */
export function setProductVisibility(id, active) {
  return apiRequest(`/api/products/${encodeURIComponent(id)}/visibility`, {
    method: 'PATCH',
    body: { active },
  });
}
