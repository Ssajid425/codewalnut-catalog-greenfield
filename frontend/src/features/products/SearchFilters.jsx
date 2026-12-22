import { CATEGORY_OPTIONS, MAX_QUERY_LENGTH } from './constants.js';

export default function SearchFilters({ query, category, onQueryChange, onCategoryChange }) {
  return (
    <form className="row g-3 align-items-end" role="search" onSubmit={(event) => event.preventDefault()}>
      <div className="col-12 col-md-8">
        <label htmlFor="search-query" className="form-label">Product name starts with</label>
        <input
          id="search-query"
          type="search"
          className="form-control"
          placeholder="e.g. Alpha"
          maxLength={MAX_QUERY_LENGTH}
          autoComplete="off"
          aria-describedby="search-query-help"
          value={query}
          onChange={(event) => onQueryChange(event.target.value)}
        />
        <div id="search-query-help" className="form-text">
          Matches the start of the name, ignoring case. Up to {MAX_QUERY_LENGTH} characters.
        </div>
      </div>

      <div className="col-12 col-md-4">
        <label htmlFor="search-category" className="form-label">Category</label>
        <select
          id="search-category"
          className="form-select"
          value={category}
          onChange={(event) => onCategoryChange(event.target.value)}
        >
          {CATEGORY_OPTIONS.map((option) => (
            <option key={option.value} value={option.value}>{option.label}</option>
          ))}
        </select>
      </div>
    </form>
  );
}
