import { formatCount } from '../../lib/format.js';
import { MAX_PAGE } from './constants.js';

export default function PaginationControls({ page, totalPages, disabled, onPageChange }) {
  const lastReachablePage = Math.min(totalPages - 1, MAX_PAGE);
  const hasPrevious = page > 0;
  const hasNext = page < lastReachablePage;

  return (
    <nav className="d-flex flex-wrap align-items-center justify-content-between gap-2" aria-label="Search results pages">
      <button
        type="button"
        className="btn btn-outline-primary"
        disabled={disabled || !hasPrevious}
        onClick={() => onPageChange(page - 1)}
      >
        Previous
      </button>
      <span className="text-secondary" aria-live="polite">
        Page {formatCount(page + 1)} of {formatCount(Math.max(totalPages, 1))}
      </span>
      <button
        type="button"
        className="btn btn-outline-primary"
        disabled={disabled || !hasNext}
        onClick={() => onPageChange(page + 1)}
      >
        Next
      </button>
    </nav>
  );
}
