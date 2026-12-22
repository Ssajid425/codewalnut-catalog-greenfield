import { apiRequest } from './apiClient.js';

/**
 * POST /api/auth/login (auth-service, port 8081).
 * @param {{ username: string, password: string }} credentials
 * @returns {Promise<{ accessToken: string, role: string }>}
 */
export function login(credentials) {
  return apiRequest('/api/auth/login', { method: 'POST', body: credentials, authenticated: false });
}
