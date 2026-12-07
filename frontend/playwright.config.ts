import { existsSync } from 'node:fs';
import path from 'node:path';
import { defineConfig } from '@playwright/test';

const systemChrome = 'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe';
const executablePath = process.platform === 'win32' && existsSync(systemChrome)
  ? systemChrome
  : undefined;
const composeBaseUrl = process.env.OPSDESK_E2E_BASE_URL;
const acceptanceRun = process.env.OPSDESK_ACCEPTANCE_RUN === '1';
const reportDir = process.env.OPSDESK_TEST_REPORT_DIR
  ?? path.resolve(process.cwd(), '..', '.opsdesk-test-results', 'playwright');

export default defineConfig({
  testDir: './e2e',
  fullyParallel: !acceptanceRun,
  workers: acceptanceRun ? 1 : undefined,
  reporter: acceptanceRun
    ? [
        ['list'],
        ['html', { outputFolder: path.join(reportDir, 'playwright-report', 'html'), open: 'never' }],
        ['json', { outputFile: path.join(reportDir, 'playwright-results.json') }]
      ]
    : 'list',
  outputDir: path.join(reportDir, 'artifacts'),
  use: {
    baseURL: composeBaseUrl ?? 'http://127.0.0.1:4173',
    screenshot: 'only-on-failure',
    // Traces record form fields and request data. API failures and failure screenshots
    // provide diagnostics without storing login credentials in a trace archive.
    trace: 'off',
    launchOptions: executablePath ? { executablePath } : undefined
  },
  projects: [{ name: 'chromium', use: { browserName: 'chromium' } }],
  webServer: composeBaseUrl ? undefined : {
    command: 'npm run dev -- --host 127.0.0.1 --port 4173 --strictPort',
    url: 'http://127.0.0.1:4173',
    reuseExistingServer: !process.env.CI,
    timeout: 30_000
  }
});
