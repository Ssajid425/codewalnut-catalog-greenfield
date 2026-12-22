import { useSyncExternalStore } from 'react';
import { getSnapshot, subscribe } from './session.js';

/** @returns {{ session: { token: string, role: string, username: string } | null, expired: boolean }} */
export function useSession() {
  return useSyncExternalStore(subscribe, getSnapshot);
}
