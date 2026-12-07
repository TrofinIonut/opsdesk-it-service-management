import { test as base, expect, type BrowserContext, type Page, type TestInfo } from '@playwright/test';

export type OpsDeskRole = 'ADMIN' | 'TECHNICIAN' | 'REQUESTER';

const roleEnvironment: Record<OpsDeskRole, [string, string]> = {
  ADMIN: ['OPSDESK_E2E_ADMIN_EMAIL', 'OPSDESK_E2E_ADMIN_PASSWORD'],
  TECHNICIAN: ['OPSDESK_E2E_TECH_EMAIL', 'OPSDESK_E2E_TECH_PASSWORD'],
  REQUESTER: ['OPSDESK_E2E_REQUESTER_EMAIL', 'OPSDESK_E2E_REQUESTER_PASSWORD']
};

export function credentialsConfigured(role: OpsDeskRole): boolean {
  const [emailKey, passwordKey] = roleEnvironment[role];
  return Boolean(process.env[emailKey] && process.env[passwordKey]);
}

function credentialsFor(role: OpsDeskRole): [string, string] {
  const [emailKey, passwordKey] = roleEnvironment[role];
  const email = process.env[emailKey];
  const password = process.env[passwordKey];
  if (!email || !password) throw new Error(`Missing dedicated ${role} browser test credentials.`);
  return [email, password];
}

export async function signInWithCredentials(page: Page, email: string, password: string): Promise<void> {
  await page.goto('/login');
  await page.getByLabel('Email').fill(email);
  await page.getByLabel('Password').fill(password);
  const responsePromise = page.waitForResponse(response =>
    response.request().method() === 'POST' && new URL(response.url()).pathname === '/api/auth/login');
  await page.getByRole('button', { name: 'Sign in' }).click();
  const response = await responsePromise;
  expect(response.status(), 'login response status').toBe(200);
  await expect(page).toHaveURL(/\/dashboard$/);
}

export async function signInAs(page: Page, role: OpsDeskRole): Promise<void> {
  const [email, password] = credentialsFor(role);
  await signInWithCredentials(page, email, password);
}

type RoleFixtures = {
  adminPage: Page;
  technicianPage: Page;
  requesterPage: Page;
  apiFailures: ApiFailure[];
};

export type ApiFailure = { method: string; path: string; status: number | 'network-error' };

export function monitorApiFailures(page: Page, failures: ApiFailure[]): void {
  page.on('response', response => {
    const url = new URL(response.url());
    if (url.pathname.startsWith('/api/') && response.status() >= 400) {
      failures.push({ method: response.request().method(), path: url.pathname, status: response.status() });
    }
  });
  page.on('requestfailed', request => {
    const url = new URL(request.url());
    if (url.pathname.startsWith('/api/')) {
      failures.push({ method: request.method(), path: url.pathname, status: 'network-error' });
    }
  });
}

export const test = base.extend<RoleFixtures>({
  apiFailures: async ({}, runFixture, testInfo: TestInfo) => {
    const failures: ApiFailure[] = [];
    await runFixture(failures);
    if (testInfo.status !== testInfo.expectedStatus && failures.length) {
      await testInfo.attach('failed-api-requests.json', {
        contentType: 'application/json',
        body: Buffer.from(JSON.stringify(failures, null, 2))
      });
    }
  },
  page: async ({ page, apiFailures }, runFixture) => {
    monitorApiFailures(page, apiFailures);
    await runFixture(page);
  },
  adminPage: async ({ page }, runFixture) => {
    test.skip(!process.env.OPSDESK_E2E_BASE_URL || !credentialsConfigured('ADMIN'), 'An isolated app URL and dedicated administrator credentials are required for this live check.');
    await signInAs(page, 'ADMIN');
    await runFixture(page);
  },
  technicianPage: async ({ page }, runFixture) => {
    test.skip(!process.env.OPSDESK_E2E_BASE_URL || !credentialsConfigured('TECHNICIAN'), 'An isolated app URL and dedicated technician credentials are required for this live check.');
    await signInAs(page, 'TECHNICIAN');
    await runFixture(page);
  },
  requesterPage: async ({ page }, runFixture) => {
    test.skip(!process.env.OPSDESK_E2E_BASE_URL || !credentialsConfigured('REQUESTER'), 'An isolated app URL and dedicated requester credentials are required for this live check.');
    await signInAs(page, 'REQUESTER');
    await runFixture(page);
  }
});

export { expect };
export type { BrowserContext, Page };
