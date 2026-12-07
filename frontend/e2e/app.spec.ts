import { expect, test, type Page } from './fixtures';

const requester = {
  id: 21, email: 'requester@example.test', fullName: 'Casey Requester',
  role: 'REQUESTER', active: true, createdAt: null, updatedAt: null
};

const technician = {
  id: 22, email: 'technician@example.test', fullName: 'Morgan Technician',
  role: 'TECHNICIAN', active: true, createdAt: null, updatedAt: null
};

async function authenticateAs(page: Page, user: object) {
  await page.route('**/api/auth/me', route => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: JSON.stringify(user)
  }));
}

test('unknown paths render the not-found page', async ({ page }) => {
  await page.route('**/api/auth/me', route => route.fulfill({
    status: 401,
    contentType: 'application/problem+json',
    body: JSON.stringify({ status: 401, title: 'Unauthorized' })
  }));
  await page.goto('/does-not-exist');

  await expect(page.getByRole('heading', { name: 'This page isn’t here' })).toBeVisible();
});

test('sign-in obtains a CSRF token and opens the live dashboard route', async ({ page }) => {
  let signedIn = false;
  const user = {
    id: 23, email: 'casey@example.test', fullName: 'Casey Requester',
    role: 'REQUESTER', active: true, createdAt: null, updatedAt: null
  };

  await page.route('**/api/auth/me', route => route.fulfill({
    status: signedIn ? 200 : 401,
    contentType: 'application/json',
    body: JSON.stringify(signedIn ? user : { status: 401, title: 'Unauthorized' })
  }));
  await page.route('**/api/auth/csrf', route => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: JSON.stringify({ token: 'e2e-csrf-token', headerName: 'X-XSRF-TOKEN' })
  }));
  await page.route('**/api/auth/login', async route => {
    expect(await route.request().headerValue('x-xsrf-token')).toBe('e2e-csrf-token');
    signedIn = true;
    await route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify(user) });
  });
  await page.route('**/api/dashboard', route => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: JSON.stringify({
      openTickets: 0, resolvedOrClosedTickets: 0, unassignedOpenTickets: 0,
      byPriority: [], byCategory: [], technicianWorkload: [],
      avgResolutionHoursLast30d: null, myQueue: { myOpen: 0, unassignedOpen: 0 }
    })
  }));

  await page.goto('/login');
  await page.getByLabel('Email').fill('casey@example.test');
  await page.getByLabel('Password').fill('a-test-password');
  await page.getByRole('button', { name: 'Sign in' }).click();

  await expect(page.getByRole('heading', { name: 'Welcome back, Casey.' })).toBeVisible();
});

test('requesters are redirected away from administrator pages', async ({ page }) => {
  await authenticateAs(page, requester);
  await page.goto('/users');

  await expect(page).toHaveURL(/\/forbidden$/);
  await expect(page.getByRole('heading', { name: 'You don’t have access to this page' })).toBeVisible();
});

test('technicians can open the live asset inventory page', async ({ page }) => {
  await authenticateAs(page, technician);
  await page.route('**/api/assets**', route => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: JSON.stringify({ content: [], page: 0, size: 10, totalElements: 0, totalPages: 0 })
  }));
  await page.goto('/assets');

  await expect(page.getByRole('heading', { name: 'Assets' })).toBeVisible();
  await expect(page.getByText('No assets match these filters.')).toBeVisible();
});

test('requesters create a ticket with CSRF protection and reach its detail page', async ({ page }) => {
  const requester = {
    id: 23, email: 'casey@example.test', fullName: 'Casey Requester',
    role: 'REQUESTER', active: true, createdAt: null, updatedAt: null
  };
  const ticket = {
    id: 44, ticketNumber: 'OPS-000044', title: 'Laptop cannot connect',
    description: 'The laptop cannot connect to office Wi-Fi.', status: 'NEW', priority: 'HIGH',
    category: 'Hardware', requesterId: 23, requesterName: 'Casey Requester',
    assignedToId: null, assignedToName: null, assetId: null, assetTag: null, assetName: null,
    resolutionNotes: null, createdAt: '2026-12-05T10:00:00Z', updatedAt: '2026-12-05T10:00:00Z',
    resolvedAt: null, closedAt: null
  };

  await authenticateAs(page, requester);
  await page.route('**/api/auth/csrf', route => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: JSON.stringify({ token: 'ticket-create-csrf', headerName: 'X-XSRF-TOKEN' })
  }));
  await page.route('**/api/categories', route => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: JSON.stringify([{ id: 1, name: 'Hardware', description: 'Equipment', active: true }])
  }));
  await page.route('**/api/assets/by-user/23', route => route.fulfill({
    status: 200, contentType: 'application/json', body: '[]'
  }));
  await page.route('**/api/tickets', async route => {
    expect(route.request().method()).toBe('POST');
    expect(await route.request().headerValue('x-xsrf-token')).toBe('ticket-create-csrf');
    expect(route.request().postDataJSON()).toMatchObject({
      title: 'Laptop cannot connect', priority: 'HIGH', category: 'Hardware'
    });
    await route.fulfill({ status: 201, contentType: 'application/json', body: JSON.stringify(ticket) });
  });
  await page.route('**/api/tickets/44', route => route.fulfill({
    status: 200, contentType: 'application/json', body: JSON.stringify(ticket)
  }));
  await page.route('**/api/tickets/44/comments', route => route.fulfill({
    status: 200, contentType: 'application/json', body: '[]'
  }));
  await page.route('**/api/tickets/44/history', route => route.fulfill({
    status: 200, contentType: 'application/json', body: '[]'
  }));

  await page.goto('/tickets/new');
  await page.getByLabel('Title').fill('Laptop cannot connect');
  await page.getByLabel('Description').fill('The laptop cannot connect to office Wi-Fi.');
  await page.getByLabel('Category').selectOption('Hardware');
  await page.getByLabel('Priority').selectOption('HIGH');
  await page.getByRole('button', { name: 'Submit ticket' }).click();

  await expect(page.getByRole('heading', { name: 'Laptop cannot connect' })).toBeVisible();
  await expect(page.getByText('OPS-000044', { exact: true })).toBeVisible();
});
