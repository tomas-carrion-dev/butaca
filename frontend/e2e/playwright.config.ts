import { defineConfig } from '@playwright/test';
import { site } from './support/environment';

// How to run them, repeat them and read a failure: docs/engineering/testing.md
export default defineConfig({
  fullyParallel: true,
  workers: 2,
  // A test that fails sometimes has a cause to find. See "Flaky tests" in the guide
  retries: 0,
  forbidOnly: Boolean(process.env['CI']),
  timeout: 60_000,
  expect: { timeout: 10_000 },
  reporter: [['list'], ['html', { open: 'never' }]],
  use: {
    baseURL: site,
    locale: 'en-GB',
    actionTimeout: 10_000,
    navigationTimeout: 20_000,
    screenshot: 'only-on-failure',
    trace: 'retain-on-failure',
  },
});
