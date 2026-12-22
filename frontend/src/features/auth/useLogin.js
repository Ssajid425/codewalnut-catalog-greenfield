import { useMutation } from '@tanstack/react-query';
import { login } from '../../api/authApi.js';
import { startSession } from '../../auth/session.js';

/** Login mutation. The role comes from the server response, never from the UI. */
export function useLogin() {
  return useMutation({
    mutationFn: login,
    onSuccess: (data, credentials) => {
      startSession({ token: data.accessToken, role: data.role, username: credentials.username });
    },
  });
}
