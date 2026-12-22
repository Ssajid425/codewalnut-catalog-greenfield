import { defineConfig } from '@playwright/test';
export default defineConfig({
  // 127.0.0.1, not localhost: Compose publishes on IPv4 only and Node may resolve localhost to ::1.
  testDir: './e2e', use: { baseURL: process.env.BASE_URL || 'http://127.0.0.1:5173' },
  reporter: 'list', workers: 1
});
