import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { searchProducts } from '../../api/productsApi.js';
import { productKeys } from './productKeys.js';

/**
 * Server-paginated product search.
 *
 * Stale responses cannot win: every (q, category, page, size) combination is its own query key,
 * and the component only ever renders the data of the current key. When the key changes, the
 * previous request's AbortSignal is aborted because TanStack Query cancels queries that lose
 * their last observer while fetching, and we pass that signal to fetch().
 *
 * `keepPreviousData` keeps the old page on screen (marked as placeholder) while the next one loads,
 * so the table does not flash empty between pages.
 */
export function useProductSearch(params) {
  return useQuery({
    queryKey: productKeys.search(params),
    queryFn: ({ signal }) => searchProducts(params, { signal }),
    placeholderData: keepPreviousData,
  });
}
