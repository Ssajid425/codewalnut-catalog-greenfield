import { useQueryClient } from '@tanstack/react-query';
import { useEffect } from 'react';
import AppHeader from './components/AppHeader.jsx';
import { endSession } from './auth/session.js';
import { useSession } from './auth/useSession.js';
import LoginPage from './features/auth/LoginPage.jsx';
import SearchPage from './features/products/SearchPage.jsx';

export default function App() {
  const { session, expired } = useSession();
  const queryClient = useQueryClient();

  // Signing out (or a 401) drops all cached data so the next user never sees it.
  useEffect(() => {
    if (!session) queryClient.clear();
  }, [session, queryClient]);

  if (!session) {
    return <LoginPage sessionExpired={expired} />;
  }

  return (
    <>
      <AppHeader session={session} onSignOut={() => endSession()} />
      {/* key: a new sign-in starts with fresh filters and paging. */}
      <SearchPage key={session.token} canHide={session.role === 'ADMIN'} />
    </>
  );
}
