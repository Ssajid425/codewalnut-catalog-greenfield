/** Shows an error message from an ApiError (or any Error). Renders nothing when there is no error. */
export default function ErrorAlert({ error, onRetry }) {
  if (!error) return null;

  return (
    <div className="alert alert-danger d-flex flex-wrap align-items-center gap-2" role="alert">
      <span className="me-auto">{error.message || 'Something went wrong.'}</span>
      {onRetry && (
        <button type="button" className="btn btn-sm btn-outline-danger" onClick={onRetry}>
          Try again
        </button>
      )}
    </div>
  );
}
