export default function AppHeader({ session, onSignOut }) {
  return (
    <header className="navbar bg-body-tertiary border-bottom">
      <div className="container flex-wrap gap-2">
        <span className="navbar-brand mb-0 h1">Catalog Search</span>
        <div className="d-flex align-items-center gap-3">
          <span className="text-secondary small">
            Signed in as <strong>{session.username}</strong>{' '}
            <span className="badge text-bg-secondary">{session.role}</span>
          </span>
          <button type="button" className="btn btn-outline-secondary btn-sm" onClick={onSignOut}>
            Sign out
          </button>
        </div>
      </div>
    </header>
  );
}
