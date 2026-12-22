import { QueryClient } from '@tanstack/react-query';
import { ApiError } from '../api/apiClient.js';

/** Retry only transient failures (network errors, 5xx). 4xx answers will not change on retry. */
function shouldRetry(failureCount, error) {
  const transient = error instanceof ApiError && (error.status === 0 || error.status >= 500);
  return transient && failureCount < 2;
}

export function createQueryClient() {
  return new QueryClient({
    defaultOptions: {
      queries: {
        retry: shouldRetry,
        staleTime: 30_000,
        refetchOnWindowFocus: false,
      },
      mutations: {
        retry: false,
      },
    },
  });
}
