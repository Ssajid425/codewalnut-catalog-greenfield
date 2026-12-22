import { useMutation, useQueryClient } from '@tanstack/react-query';
import { setProductVisibility } from '../../api/productsApi.js';
import { productKeys } from './productKeys.js';

/** Admin-only hide mutation. On success every cached search is refetched, so the product disappears. */
export function useHideProduct() {
  const queryClient = useQueryClient();

  return useMutation({
    mutationFn: (product) => setProductVisibility(product.id, false),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: productKeys.all }),
  });
}
