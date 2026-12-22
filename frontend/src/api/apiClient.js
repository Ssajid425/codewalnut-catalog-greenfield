import { endSession, getSnapshot } from '../auth/session.js';

/** An HTTP failure with a message that is safe to show to the user. `status` 0 means a network error. */
export class ApiError extends Error {
  constructor(status, message) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
  }
}

const FALLBACK_MESSAGES = {
  400: 'The request was invalid. Check your input and try again.',
  401: 'Your session is not valid. Please sign in again.',
  403: 'You do not have permission to do that.',
  404: 'The requested item was not found.',
};

async function readErrorMessage(response) {
  try {
    const body = await response.json();
    if (typeof body?.detail === 'string' && body.detail.trim()) return body.detail;
  } catch {
    // Body was empty or not JSON; fall through to a generic message.
  }
  if (response.status >= 500) return 'The server had a problem. Please try again.';
  return FALLBACK_MESSAGES[response.status] ?? `Request failed (HTTP ${response.status}).`;
}

/**
 * Single fetch wrapper for both services (reached through the Vite /api proxy).
 * - Adds the bearer token for authenticated calls.
 * - Ends the session on 401, but only if the rejected token is still the current one,
 *   so a late response from an old session cannot sign out a newer one.
 * - Throws ApiError for non-2xx responses; AbortError is re-thrown untouched.
 */
export async function apiRequest(path, { method = 'GET', body, signal, authenticated = true } = {}) {
  const token = authenticated ? getSnapshot().session?.token : undefined;
  const headers = { Accept: 'application/json' };
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  if (token) headers.Authorization = `Bearer ${token}`;

  let response;
  try {
    response = await fetch(path, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body),
      signal,
    });
  } catch (error) {
    if (error?.name === 'AbortError') throw error;
    throw new ApiError(0, 'Unable to reach the server. Check your connection and try again.');
  }

  if (response.status === 401 && authenticated && getSnapshot().session?.token === token) {
    endSession({ expired: true });
  }
  if (!response.ok) {
    throw new ApiError(response.status, await readErrorMessage(response));
  }
  return response.status === 204 ? null : response.json();
}
