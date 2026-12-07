import { expect, test } from './fixtures';

test('live Compose admin creates a ticket and opens its history', async ({ adminPage: page }) => {

  const title = `Compose QA ticket ${Date.now()}`;
  const observed = new Map<string, { status: number; body: string }>();
  page.on('response', async response => {
    const url = new URL(response.url());
    if (url.pathname.startsWith('/api/tickets/')) {
      let body = '';
      try { body = await response.text(); } catch { /* The response may have no body. */ }
      observed.set(url.pathname, { status: response.status(), body });
    }
  });

  await page.goto('/tickets/new');
  await page.getByLabel('Title').fill(title);
  await page.getByLabel('Description').fill('Live Compose test to verify ticket persistence and history.');
  await page.getByLabel('Category').selectOption({ label: 'Email & Collab' });
  await page.getByLabel('Priority').selectOption('LOW');
  await page.getByLabel('Related asset (optional)').selectOption('');
  await page.getByLabel('Assign to (optional)').selectOption('');

  const createRequestPromise = page.waitForRequest(request =>
    request.method() === 'POST' && new URL(request.url()).pathname === '/api/tickets');
  const createResponsePromise = page.waitForResponse(response =>
    response.request().method() === 'POST' && new URL(response.url()).pathname === '/api/tickets');
  await page.getByRole('button', { name: 'Submit ticket' }).click();
  const createRequest = await createRequestPromise;
  const createResponse = await createResponsePromise;

  expect(createRequest.postDataJSON()).toMatchObject({
    title,
    category: 'Email & Collab',
    priority: 'LOW',
    assetId: null,
    assignedToId: null
  });
  expect(await createRequest.headerValue('x-xsrf-token')).toBeTruthy();
  expect(createResponse.status()).toBe(201);
  const created = await createResponse.json() as { id: number; ticketNumber: string };

  await expect(page).toHaveURL(new RegExp(`/tickets/${created.id}$`));
  const detailPath = `/api/tickets/${created.id}`;
  const historyPath = `${detailPath}/history`;
  await expect.poll(() => observed.has(detailPath) && observed.has(historyPath)).toBe(true);
  await test.info().attach('live-ticket-http.json', {
    contentType: 'application/json',
    body: JSON.stringify({
      create: {
        request: createRequest.postDataJSON(),
        csrfHeaderPresent: Boolean(await createRequest.headerValue('x-xsrf-token')),
        status: createResponse.status(),
        body: created
      },
      detail: observed.get(detailPath),
      history: observed.get(historyPath)
    }, null, 2)
  });
  expect(observed.get(detailPath)?.status).toBe(200);
  expect(observed.get(historyPath)?.status).toBe(200);
  await expect(page.getByRole('heading', { name: title })).toBeVisible();
  await expect(page.getByText(created.ticketNumber, { exact: true })).toBeVisible();

  const listResponsePromise = page.waitForResponse(response =>
    response.request().method() === 'GET' && new URL(response.url()).pathname === '/api/tickets');
  await page.goto('/tickets');
  const listResponse = await listResponsePromise;
  expect(listResponse.status()).toBe(200);
  await expect(page.getByText(title)).toBeVisible();
});
