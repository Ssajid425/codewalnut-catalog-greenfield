/** TanStack Query keys for products. Invalidating `all` refreshes every cached search. */
export const productKeys = {
  all: ['products'],
  search: (params) => ['products', 'search', params],
};
