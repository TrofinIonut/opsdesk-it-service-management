import { expect, signInWithCredentials, test, type Page } from './fixtures';

const baseUrl = process.env.OPSDESK_E2E_BASE_URL;
const credentials = {
  admin: [process.env.OPSDESK_E2E_ADMIN_EMAIL, process.env.OPSDESK_E2E_ADMIN_PASSWORD],
  technician: [process.env.OPSDESK_E2E_TECH_EMAIL, process.env.OPSDESK_E2E_TECH_PASSWORD],
  requester: [process.env.OPSDESK_E2E_REQUESTER_EMAIL, process.env.OPSDESK_E2E_REQUESTER_PASSWORD]
} as const;

async function apiStatus(page: Page, path: string): Promise<number> {
  return page.evaluate(async target => {
    const response = await fetch(target, { credentials: 'include' });
    return response.status;
  }, path);
}

function skipUnlessConfigured(role: keyof typeof credentials) {
  const [email, password] = credentials[role];
  test.skip(!baseUrl || !email || !password, `Set Compose ${role} test credentials to run this live check.`);
  return [email!, password!] as const;
}

test('live functional audit admin route and API smoke', async ({ page }) => {
  const [email, password] = skipUnlessConfigured('admin');
  const statuses: Record<string, number> = {};
  const consoleErrors: string[] = [];
  page.on('response', response => {
    const url = new URL(response.url());
    if (url.pathname.startsWith('/api/')) statuses[url.pathname] = response.status();
  });
  page.on('pageerror', error => consoleErrors.push(error.message));
  await signInWithCredentials(page, email, password);

  for (const [path, heading, apiPath] of [
    ['/dashboard', /Welcome back/, '/api/dashboard'],
    ['/tickets', 'Tickets', '/api/tickets'],
    ['/assets', 'Assets', '/api/assets'],
    ['/users', 'Users', '/api/users'],
    ['/categories', 'Categories', '/api/categories/all'],
    ['/profile', 'Profile', null]
  ] as const) {
    const responsePromise = apiPath
      ? page.waitForResponse(response => new URL(response.url()).pathname === apiPath)
      : null;
    await page.goto(path);
    await expect(page.getByRole('heading', { name: heading })).toBeVisible();
    if (responsePromise) {
      const response = await responsePromise;
      statuses[apiPath!] = response.status();
    }
  }

  expect(statuses['/api/dashboard']).toBe(200);
  expect(statuses['/api/tickets']).toBe(200);
  expect(statuses['/api/assets']).toBe(200);
  expect(statuses['/api/users']).toBe(200);
  expect(statuses['/api/categories/all']).toBe(200);
  expect(consoleErrors).toEqual([]);
  console.log(`ADMIN_ROUTE_STATUS ${JSON.stringify(statuses)} PAGE_ERRORS ${JSON.stringify(consoleErrors)}`);
});

test('live login hides development credentials and rejects invalid authentication safely', async ({ page }) => {
  test.skip(!baseUrl || !credentials.admin[0], 'Set the Compose URL and administrator email to run this live check.');
  await page.goto('/login');
  await expect(page.getByText('Demo accounts', { exact: true })).toHaveCount(0);

  await page.getByLabel('Email').fill(credentials.admin[0]!);
  await page.getByLabel('Password').fill(`Invalid-audit-${Date.now()}`);
  const invalidLoginPromise = page.waitForResponse(response =>
    response.request().method() === 'POST' && new URL(response.url()).pathname === '/api/auth/login');
  await page.getByRole('button', { name: 'Sign in' }).click();
  expect((await invalidLoginPromise).status()).toBe(401);
  await expect(page.getByRole('alert')).toBeVisible();

  const csrfChecks = await page.evaluate(async ({ email }) => {
    const body = JSON.stringify({ email, password: `Invalid-audit-${Date.now()}` });
    const noToken = await fetch('/api/auth/login', {
      method: 'POST', credentials: 'include',
      headers: { 'Content-Type': 'application/json' }, body
    });
    const csrfResponse = await fetch('/api/auth/csrf', { credentials: 'include' });
    const csrf = await csrfResponse.json() as { token: string };
    const invalidWithToken = await fetch('/api/auth/login', {
      method: 'POST', credentials: 'include',
      headers: { 'Content-Type': 'application/json', 'X-XSRF-TOKEN': csrf.token }, body
    });
    return { noToken: noToken.status, csrf: csrfResponse.status, invalidWithToken: invalidWithToken.status };
  }, { email: credentials.admin[0]! });
  expect(csrfChecks).toEqual({ noToken: 403, csrf: 200, invalidWithToken: 401 });
});

test('live functional audit technician routes and protected APIs', async ({ page }) => {
  const [email, password] = skipUnlessConfigured('technician');
  await signInWithCredentials(page, email, password);
  const statuses: Record<string, number> = {};
  page.on('response', response => {
    const path = new URL(response.url()).pathname;
    if (path.startsWith('/api/')) statuses[path] = response.status();
  });
  const ticketsResponsePromise = page.waitForResponse(response => new URL(response.url()).pathname === '/api/tickets');
  await page.goto('/tickets');
  await expect(page.getByRole('heading', { name: 'Tickets' })).toBeVisible();
  statuses['/api/tickets'] = (await ticketsResponsePromise).status();
  const assetsResponsePromise = page.waitForResponse(response => new URL(response.url()).pathname === '/api/assets');
  await page.goto('/assets');
  await expect(page.getByRole('heading', { name: 'Assets' })).toBeVisible();
  statuses['/api/assets'] = (await assetsResponsePromise).status();

  await page.goto('/users');
  await expect(page).toHaveURL(/\/forbidden$/);
  const usersStatus = await apiStatus(page, '/api/users');
  const categoriesStatus = await apiStatus(page, '/api/categories/all');
  const assetsStatus = await apiStatus(page, '/api/assets');
  expect(statuses['/api/tickets']).toBe(200);
  expect(statuses['/api/assets']).toBe(200);
  expect(usersStatus).toBe(403);
  expect(categoriesStatus).toBe(403);
  expect(assetsStatus).toBe(200);
  console.log(`TECHNICIAN_API_STATUS ${JSON.stringify({ usersStatus, categoriesStatus, assetsStatus })}`);
});

test('live functional audit requester routes, dashboard scope, and protected APIs', async ({ page }) => {
  const [email, password] = skipUnlessConfigured('requester');
  await signInWithCredentials(page, email, password);
  await expect(page.getByRole('heading', { name: /Welcome back/ })).toBeVisible();
  await page.goto('/tickets');
  await expect(page.getByRole('heading', { name: 'Tickets' })).toBeVisible();
  await page.goto('/tickets/new');
  await expect(page.getByRole('heading', { name: 'New ticket' })).toBeVisible();
  await page.goto('/assets');
  await expect(page).toHaveURL(/\/forbidden$/);

  const assetsStatus = await apiStatus(page, '/api/assets');
  const usersStatus = await apiStatus(page, '/api/users');
  const techniciansStatus = await apiStatus(page, '/api/users/technicians');
  const currentUser = await page.evaluate(async (): Promise<{ id: number }> =>
    await (await fetch('/api/auth/me')).json() as { id: number });
  const requesterTicketList = await page.evaluate(async () => {
    const response = await fetch('/api/tickets?size=100', { credentials: 'include' });
    const result = await response.json() as { content: { requesterId: number }[] };
    return { status: response.status, requesterIds: result.content.map(ticket => ticket.requesterId) };
  });
  const assignedCreationStatus = await page.evaluate(async requesterId => {
    const [csrfResponse, categoryResponse] = await Promise.all([
      fetch('/api/auth/csrf', { credentials: 'include' }),
      fetch('/api/categories', { credentials: 'include' })
    ]);
    const csrf = await csrfResponse.json() as { token: string };
    const categories = await categoryResponse.json() as { name: string }[];
    const response = await fetch('/api/tickets', {
      method: 'POST',
      credentials: 'include',
      headers: { 'Content-Type': 'application/json', 'X-XSRF-TOKEN': csrf.token },
      body: JSON.stringify({
        title: 'Authorization audit request',
        description: 'This request must be rejected before persistence.',
        category: categories[0].name,
        priority: 'LOW',
        assetId: null,
        assignedToId: requesterId
      })
    });
    return response.status;
  }, currentUser.id);
  const ownUserStatus = await apiStatus(page, `/api/users/${currentUser.id}`);
  const otherUserStatus = await apiStatus(page, `/api/users/${currentUser.id + 9999}`);
  const ownAssetsStatus = await apiStatus(page, `/api/assets/by-user/${currentUser.id}`);
  const otherAssetsStatus = await apiStatus(page, '/api/assets/by-user/999999');
  const ownOpenTickets = await page.evaluate(async () => {
    const openStatuses = ['NEW', 'OPEN', 'IN_PROGRESS', 'PENDING', 'REOPENED'];
    const pages = await Promise.all(openStatuses.map(async status => {
      const response = await fetch(`/api/tickets?status=${status}&size=1`);
      const result = await response.json() as { totalElements: number };
      return result.totalElements;
    }));
    return pages.reduce((sum, total) => sum + total, 0);
  });
  const dashboard = await page.evaluate(async (): Promise<{
    openTickets: number;
    technicianWorkload: unknown[];
  }> => await (await fetch('/api/dashboard')).json() as {
    openTickets: number;
    technicianWorkload: unknown[];
  });
  console.log(`REQUESTER_API_STATUS ${JSON.stringify({ assetsStatus, usersStatus, techniciansStatus, assignedCreationStatus, ownUserStatus, otherUserStatus, ownAssetsStatus, otherAssetsStatus, dashboardOpen: dashboard.openTickets, ownOpenTickets, workloadNames: dashboard.technicianWorkload.length, ticketListStatus: requesterTicketList.status, ticketListOnlyOwn: requesterTicketList.requesterIds.every(id => id === currentUser.id) })}`);
  expect(assetsStatus).toBe(403);
  expect(usersStatus).toBe(403);
  expect(techniciansStatus).toBe(403);
  expect(ownAssetsStatus).toBe(200);
  expect(otherAssetsStatus).toBe(403);
  expect(assignedCreationStatus).toBe(403);
  expect(ownUserStatus).toBe(200);
  expect(otherUserStatus).toBe(403);
  expect(requesterTicketList.status).toBe(200);
  expect(requesterTicketList.requesterIds.length).toBeGreaterThan(0);
  expect(requesterTicketList.requesterIds.every(id => id === currentUser.id)).toBe(true);
  expect(dashboard.openTickets).toBe(ownOpenTickets);
  expect(dashboard.technicianWorkload).toHaveLength(0);
});
