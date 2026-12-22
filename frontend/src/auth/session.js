/**
 * In-memory session store. The access token lives only in this module's memory:
 * never in localStorage, sessionStorage or cookies. A page refresh therefore requires
 * signing in again, which the spec allows.
 */
const SIGNED_OUT = { session: null, expired: false };

let state = SIGNED_OUT;
const listeners = new Set();

function setState(next) {
  state = next;
  listeners.forEach((listener) => listener());
}

export function subscribe(listener) {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

/** Snapshot for useSyncExternalStore: replaced (never mutated) whenever the session changes. */
export function getSnapshot() {
  return state;
}

/** @param {{ token: string, role: string, username: string }} session */
export function startSession(session) {
  setState({ session, expired: false });
}

/** `expired` marks a server-side rejection (401) so the login page can explain the sign-out. */
export function endSession({ expired = false } = {}) {
  if (state.session) setState(expired ? { session: null, expired: true } : SIGNED_OUT);
}
