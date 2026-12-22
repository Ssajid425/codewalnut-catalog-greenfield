export const PAGE_SIZE = 20;
export const SEARCH_DEBOUNCE_MS = 300;
/** Mirrors the API limits (catalog-service SearchCriteria). */
export const MAX_QUERY_LENGTH = 80;
export const MAX_PAGE = 1000;

/** `value` must match the API enum exactly (case-sensitive). Empty string = all categories. */
export const CATEGORY_OPTIONS = [
  { value: '', label: 'All categories' },
  { value: 'TOOLS', label: 'Tools' },
  { value: 'OFFICE', label: 'Office' },
  { value: 'ELECTRONICS', label: 'Electronics' },
];

export const CATEGORY_LABELS = Object.fromEntries(
  CATEGORY_OPTIONS.filter((option) => option.value).map((option) => [option.value, option.label]),
);
