import { useState } from 'react';
import ErrorAlert from '../../components/ErrorAlert.jsx';
import { useDebouncedValue } from '../../hooks/useDebouncedValue.js';
import { formatCount } from '../../lib/format.js';
import { PAGE_SIZE, SEARCH_DEBOUNCE_MS } from './constants.js';
import PaginationControls from './PaginationControls.jsx';
import ProductTable from './ProductTable.jsx';
import SearchFilters from './SearchFilters.jsx';
import { useHideProduct } from './useHideProduct.js';
import { useProductSearch } from './useProductSearch.js';

/**
 * The page number belongs to one set of filters. Storing it together with the filters it was
 * chosen for means a filter change resets paging to 0 in the same render, so no request is ever
 * sent for "new filters + old page".
 */
function usePageForFilters(filterKey) {
  const [paging, setPaging] = useState({ filterKey, page: 0 });
  const page = paging.filterKey === filterKey ? paging.page : 0;
  const setPage = (nextPage) => setPaging({ filterKey, page: nextPage });
  return [page, setPage];
}

export default function SearchPage({ canHide }) {
  const [query, setQuery] = useState('');
  const [category, setCategory] = useState('');
  // Typing only triggers a request once the user pauses; category changes apply immediately.
  const debouncedQuery = useDebouncedValue(query.trim(), SEARCH_DEBOUNCE_MS);
  const [page, setPage] = usePageForFilters(JSON.stringify([debouncedQuery, category]));

  const search = useProductSearch({ q: debouncedQuery, category, page, size: PAGE_SIZE });
  const hideProduct = useHideProduct();
  const [hiddenNotice, setHiddenNotice] = useState('');

  function handleHide(product) {
    setHiddenNotice('');
    hideProduct.mutate(product, {
      onSuccess: () => setHiddenNotice(`“${product.name}” (${product.id}) is now hidden.`),
    });
  }

  const results = search.data;
  const showingOldResults = search.isPlaceholderData;

  return (
    <main className="container py-4">
      <h1 className="visually-hidden">Product search</h1>

      <section className="card card-body shadow-sm mb-4" aria-label="Search filters">
        <SearchFilters
          query={query}
          category={category}
          onQueryChange={setQuery}
          onCategoryChange={setCategory}
        />
      </section>

      <section aria-labelledby="results-heading" aria-busy={search.isFetching}>
        <h2 id="results-heading" className="visually-hidden">Results</h2>

        {hiddenNotice && (
          <div className="alert alert-success alert-dismissible" role="status">
            {hiddenNotice}
            <button type="button" className="btn-close" aria-label="Dismiss" onClick={() => setHiddenNotice('')} />
          </div>
        )}
        <ErrorAlert error={hideProduct.error} />
        <ErrorAlert error={search.error} onRetry={() => search.refetch()} />

        <div className="d-flex align-items-center gap-2 mb-2 text-secondary" role="status" aria-live="polite">
          {search.isPending && <span>Loading products…</span>}
          {results && (
            <span>
              <strong>{formatCount(results.total)}</strong> {results.total === 1 ? 'product' : 'products'} found
            </span>
          )}
          {search.isFetching && !search.isPending && (
            <span className="spinner-border spinner-border-sm" aria-label="Updating results" />
          )}
        </div>

        {results && results.items.length === 0 && (
          <p className="alert alert-info">
            {results.total === 0 ? 'No products match your search.' : 'There are no products on this page.'}
          </p>
        )}

        {results && results.items.length > 0 && (
          <div className={showingOldResults ? 'opacity-50' : undefined}>
            <ProductTable
              products={results.items}
              canHide={canHide}
              hidingId={hideProduct.isPending ? hideProduct.variables?.id : undefined}
              hideDisabled={hideProduct.isPending || showingOldResults}
              onHide={handleHide}
            />
          </div>
        )}

        {results && results.totalPages > 0 && (
          <div className="mt-3">
            <PaginationControls
              page={page}
              totalPages={results.totalPages}
              disabled={showingOldResults}
              onPageChange={setPage}
            />
          </div>
        )}
      </section>
    </main>
  );
}
