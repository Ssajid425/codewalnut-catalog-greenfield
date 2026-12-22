import { useState } from 'react';
import ErrorAlert from '../../components/ErrorAlert.jsx';
import { useLogin } from './useLogin.js';

export default function LoginPage({ sessionExpired }) {
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const loginMutation = useLogin();

  function handleSubmit(event) {
    event.preventDefault();
    loginMutation.mutate({ username, password });
  }

  return (
    <main className="container py-5">
      <div className="row justify-content-center">
        <div className="col-12 col-sm-10 col-md-7 col-lg-5">
          <h1 className="h3 mb-4 text-center">Catalog Search</h1>

          {sessionExpired && !loginMutation.isError && (
            <div className="alert alert-warning" role="status">
              Your session has ended. Please sign in again.
            </div>
          )}

          <form className="card card-body shadow-sm" onSubmit={handleSubmit} noValidate aria-labelledby="sign-in-heading">
            <h2 id="sign-in-heading" className="h5 mb-3">Sign in</h2>

            <ErrorAlert error={loginMutation.error} />

            <div className="mb-3">
              <label htmlFor="username" className="form-label">Username</label>
              <input
                id="username"
                name="username"
                className="form-control"
                autoComplete="username"
                autoFocus
                required
                value={username}
                onChange={(event) => setUsername(event.target.value)}
              />
            </div>

            <div className="mb-4">
              <label htmlFor="password" className="form-label">Password</label>
              <input
                id="password"
                name="password"
                type="password"
                className="form-control"
                autoComplete="current-password"
                required
                value={password}
                onChange={(event) => setPassword(event.target.value)}
              />
            </div>

            <button type="submit" className="btn btn-primary w-100" disabled={loginMutation.isPending}>
              {loginMutation.isPending ? (
                <>
                  <span className="spinner-border spinner-border-sm me-2" aria-hidden="true" />
                  Signing in…
                </>
              ) : (
                'Sign in'
              )}
            </button>
          </form>
        </div>
      </div>
    </main>
  );
}
