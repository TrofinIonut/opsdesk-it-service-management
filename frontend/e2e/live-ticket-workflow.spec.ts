import { expect, monitorApiFailures, signInAs, test, type ApiFailure, type BrowserContext } from './fixtures';

const baseUrl = process.env.OPSDESK_E2E_BASE_URL;
const roleCredentialsPresent = [
  process.env.OPSDESK_E2E_ADMIN_EMAIL, process.env.OPSDESK_E2E_ADMIN_PASSWORD,
  process.env.OPSDESK_E2E_TECH_EMAIL, process.env.OPSDESK_E2E_TECH_PASSWORD,
  process.env.OPSDESK_E2E_REQUESTER_EMAIL, process.env.OPSDESK_E2E_REQUESTER_PASSWORD
].every(Boolean);

test('live requester ticket lifecycle, staff actions, comments, history and logout', async ({ browser, apiFailures }) => {
  test.setTimeout(60_000);
  test.skip(!baseUrl || !roleCredentialsPresent,
    'Set Compose URL and test credentials for all three roles.');

  const timestamp = Date.now();
  const publicComment = `AUDIT_PUBLIC_${timestamp}`;
  const internalNote = `AUDIT_INTERNAL_${timestamp}`;
  const initialTitle = `AUDIT ticket ${timestamp}`;
  const editedTitle = `AUDIT edited ticket ${timestamp}`;
  const requestContext = await browser.newContext({ baseURL: baseUrl });
  const adminContext = await browser.newContext({ baseURL: baseUrl });
  const technicianContext = await browser.newContext({ baseURL: baseUrl });
  const requesterPage = await requestContext.newPage();
  const adminPage = await adminContext.newPage();
  const technicianPage = await technicianContext.newPage();
  for (const page of [requesterPage, adminPage, technicianPage]) {
    monitorApiFailures(page, apiFailures as ApiFailure[]);
  }

  try {
    await signInAs(requesterPage, 'REQUESTER');
    await requesterPage.goto('/tickets/new');
    const requesterInfo = await requesterPage.evaluate(async () =>
      await (await fetch('/api/auth/me', { credentials: 'include' })).json() as { id: number });
    const assignedAssets = await requesterPage.evaluate(async requesterId =>
      await (await fetch(`/api/assets/by-user/${requesterId}`, { credentials: 'include' }))
        .json() as { id: number }[], requesterInfo.id);
    expect(assignedAssets.length).toBeGreaterThan(0);
    const categories = await requesterPage.evaluate(async () =>
      await (await fetch('/api/categories', { credentials: 'include' })).json() as { name: string }[]);
    expect(categories.length).toBeGreaterThan(0);
    await requesterPage.getByLabel('Title').fill(initialTitle);
    await requesterPage.getByLabel('Description').fill('Live audit ticket for role, comment and lifecycle checks.');
    await requesterPage.getByLabel('Category').selectOption({ label: categories[0].name });
    await requesterPage.getByLabel('Priority').selectOption('MEDIUM');
    await requesterPage.getByLabel('Related asset (optional)').selectOption(String(assignedAssets[0].id));
    const createResponsePromise = requesterPage.waitForResponse(response =>
      response.request().method() === 'POST' && new URL(response.url()).pathname === '/api/tickets');
    await requesterPage.getByRole('button', { name: 'Submit ticket' }).click();
    const createResponse = await createResponsePromise;
    expect(createResponse.status()).toBe(201);
    const created = await createResponse.json() as { id: number; ticketNumber: string; assetId: number | null };
    expect(created.assetId).toBe(assignedAssets[0].id);
    console.log(`AUDIT_TICKET_ID ${created.id} ${created.ticketNumber}`);
    await expect(requesterPage).toHaveURL(new RegExp(`/tickets/${created.id}$`));
    await expect(requesterPage.getByRole('heading', { name: initialTitle })).toBeVisible();

    // Requesters can edit their own NEW tickets, and discard reloads stored values.
    await requesterPage.getByLabel('Title', { exact: true }).last().fill('Discarded audit title');
    await requesterPage.getByRole('button', { name: 'Discard' }).click();
    await expect(requesterPage.getByRole('heading', { name: initialTitle })).toBeVisible();
    await requesterPage.getByLabel('Title', { exact: true }).last().fill(editedTitle);
    await requesterPage.getByLabel('Description', { exact: true }).last()
      .fill('Updated by the requester during the live audit.');
    const editResponsePromise = requesterPage.waitForResponse(response =>
      response.request().method() === 'PUT' && new URL(response.url()).pathname === `/api/tickets/${created.id}`);
    await requesterPage.getByRole('button', { name: 'Save changes' }).click();
    expect((await editResponsePromise).status()).toBe(200);
    await expect(requesterPage.getByRole('heading', { name: editedTitle })).toBeVisible();

    await requesterPage.getByLabel('Add a comment').fill(publicComment);
    const publicCommentResponsePromise = requesterPage.waitForResponse(response =>
      response.request().method() === 'POST' && new URL(response.url()).pathname === `/api/tickets/${created.id}/comments`);
    await requesterPage.getByRole('button', { name: 'Post comment' }).click();
    expect((await publicCommentResponsePromise).status()).toBe(201);
    await expect(requesterPage.getByText(publicComment, { exact: true })).toBeVisible();

    await signInAs(adminPage, 'ADMIN');
    await adminPage.goto(`/tickets/${created.id}`);
    await expect(adminPage.getByRole('heading', { name: editedTitle })).toBeVisible();
    await expect(adminPage.getByText(publicComment, { exact: true })).toBeVisible();
    await adminPage.getByLabel('Internal note (hidden from requester)').check();
    await adminPage.getByLabel('Add a comment').fill(internalNote);
    const internalCommentResponsePromise = adminPage.waitForResponse(response =>
      response.request().method() === 'POST' && new URL(response.url()).pathname === `/api/tickets/${created.id}/comments`);
    await adminPage.getByRole('button', { name: 'Post comment' }).click();
    expect((await internalCommentResponsePromise).status()).toBe(201);
    const adminCommentInfo = await adminPage.evaluate(async id => {
      const response = await fetch(`/api/tickets/${id}/comments`, { credentials: 'include' });
      const comments = await response.json() as { internal: boolean; body: string }[];
      return {
        status: response.status,
        flags: comments.map(comment => ({
          internal: comment.internal,
          auditInternal: comment.body.startsWith('AUDIT_INTERNAL_')
        }))
      };
    }, created.id);
    console.log(`ADMIN_COMMENT_FLAGS ${JSON.stringify(adminCommentInfo)}`);
    expect(adminCommentInfo.status).toBe(200);
    expect(adminCommentInfo.flags).toContainEqual({ internal: true, auditInternal: true });
    await expect(adminPage.getByText(internalNote, { exact: true })).toBeVisible();

    // Requesters may see public discussion and history, but internal notes remain private.
    await requesterPage.reload();
    await expect(requesterPage.getByText(publicComment, { exact: true })).toBeVisible();
    await expect(requesterPage.getByText(internalNote, { exact: true })).toHaveCount(0);
    const requesterId = await requesterPage.evaluate(async () =>
      (await (await fetch('/api/auth/me', { credentials: 'include' })).json() as { id: number }).id);
    const otherTicketId = await adminPage.evaluate(async ({ ownId, requesterId }) => {
      const result = await (await fetch('/api/tickets?size=50', { credentials: 'include' })).json() as {
        content: { id: number; requesterId: number }[];
      };
      return result.content.find(ticket => ticket.id !== ownId && ticket.requesterId !== requesterId)?.id ?? null;
    }, { ownId: created.id, requesterId });
    expect(otherTicketId).not.toBeNull();
    const otherTicketAccess = await requesterPage.evaluate(async id => {
      const ticket = await fetch(`/api/tickets/${id}`, { credentials: 'include' });
      const history = await fetch(`/api/tickets/${id}/history`, { credentials: 'include' });
      const comments = await fetch(`/api/tickets/${id}/comments`, { credentials: 'include' });
      return { ticket: ticket.status, history: history.status, comments: comments.status };
    }, otherTicketId);
    expect(otherTicketAccess).toEqual({ ticket: 403, history: 403, comments: 403 });

    const priorityResponsePromise = adminPage.waitForResponse(response =>
      response.request().method() === 'POST' && new URL(response.url()).pathname === `/api/tickets/${created.id}/actions`);
    await adminPage.getByLabel('Change priority').selectOption('HIGH');
    expect((await priorityResponsePromise).status()).toBe(200);
    await expect(adminPage.getByText('HIGH', { exact: true })).toBeVisible();

    await adminPage.getByLabel('Assign technician').selectOption({ index: 1 });
    const assignmentResponsePromise = adminPage.waitForResponse(response =>
      response.request().method() === 'POST' && new URL(response.url()).pathname === `/api/tickets/${created.id}/actions`);
    await adminPage.getByRole('button', { name: 'Update assignment' }).click();
    expect((await assignmentResponsePromise).status()).toBe(200);
    await expect(adminPage.getByText('Unassigned', { exact: true })).toHaveCount(0);

    await adminPage.getByLabel('Assign technician').selectOption('__unassign__');
    const unassignResponsePromise = adminPage.waitForResponse(response =>
      response.request().method() === 'POST' && new URL(response.url()).pathname === `/api/tickets/${created.id}/actions`);
    await adminPage.getByRole('button', { name: 'Update assignment' }).click();
    expect((await unassignResponsePromise).status()).toBe(200);
    await expect(adminPage.getByText('Unassigned', { exact: true })).toBeVisible();
    await expect(adminPage.getByText('Unassigned', { exact: true })).toHaveCount(1);

    const statusResponsePromise = adminPage.waitForResponse(response =>
      response.request().method() === 'POST' && new URL(response.url()).pathname === `/api/tickets/${created.id}/actions`);
    await adminPage.getByLabel('Move to status').selectOption('OPEN');
    expect((await statusResponsePromise).status()).toBe(200);
    await expect(adminPage.getByText('OPEN', { exact: true })).toBeVisible();

    await signInAs(technicianPage, 'TECHNICIAN');
    await technicianPage.goto('/tickets');
    await technicianPage.getByLabel('Assignee').selectOption('__unassigned__');
    await technicianPage.getByRole('button', { name: 'Apply' }).click();
    await expect(technicianPage.getByText(editedTitle, { exact: true })).toBeVisible();
    await technicianPage.goto(`/tickets/${created.id}`);
    await expect(technicianPage.getByRole('heading', { name: editedTitle })).toBeVisible();
    const claimResponsePromise = technicianPage.waitForResponse(response =>
      response.request().method() === 'POST' && new URL(response.url()).pathname === `/api/tickets/${created.id}/actions`);
    await technicianPage.getByRole('button', { name: 'Claim ticket' }).click();
    const claimResponse = await claimResponsePromise;
    expect(claimResponse.status()).toBe(200);
    const technicianInfo = await technicianPage.evaluate(async () =>
      await (await fetch('/api/auth/me', { credentials: 'include' })).json() as { email: string; fullName: string });
    await expect(technicianPage.getByRole('definition').filter({ hasText: technicianInfo.fullName })).toBeVisible();
    await technicianPage.goto('/tickets');
    await technicianPage.getByLabel('Assignee').selectOption(technicianInfo.email);
    await technicianPage.getByRole('button', { name: 'Apply' }).click();
    await expect(technicianPage.getByText(editedTitle, { exact: true })).toBeVisible();
    await technicianPage.goto(`/tickets/${created.id}`);

    const technicianStatusResponsePromise = technicianPage.waitForResponse(response =>
      response.request().method() === 'POST' && new URL(response.url()).pathname === `/api/tickets/${created.id}/actions`);
    await technicianPage.getByLabel('Move to status').selectOption('IN_PROGRESS');
    expect((await technicianStatusResponsePromise).status()).toBe(200);
    await expect(technicianPage.getByText('IN PROGRESS', { exact: true })).toBeVisible();

    const technicianInternalNote = `AUDIT_TECH_INTERNAL_${timestamp}`;
    await technicianPage.getByLabel('Internal note (hidden from requester)').check();
    await technicianPage.getByLabel('Add a comment').fill(technicianInternalNote);
    const technicianCommentResponsePromise = technicianPage.waitForResponse(response =>
      response.request().method() === 'POST' && new URL(response.url()).pathname === `/api/tickets/${created.id}/comments`);
    await technicianPage.getByRole('button', { name: 'Post comment' }).click();
    expect((await technicianCommentResponsePromise).status()).toBe(201);
    await expect(technicianPage.getByText(technicianInternalNote, { exact: true })).toBeVisible();

    await technicianPage.getByLabel('Assign technician').selectOption('__unassign__');
    const technicianUnassignResponsePromise = technicianPage.waitForResponse(response =>
      response.request().method() === 'POST' && new URL(response.url()).pathname === `/api/tickets/${created.id}/actions`);
    await technicianPage.getByRole('button', { name: 'Update assignment' }).click();
    expect((await technicianUnassignResponsePromise).status()).toBe(200);
    await expect(technicianPage.getByText('Unassigned', { exact: true })).toBeVisible();
    await adminPage.reload();

    await adminPage.getByRole('button', { name: 'Resolve' }).click();
    const resolveDialog = adminPage.getByRole('dialog', { name: `Resolve ${created.ticketNumber}` });
    await resolveDialog.getByRole('button', { name: 'Cancel' }).click();
    await expect(resolveDialog).toHaveCount(0);
    await adminPage.getByRole('button', { name: 'Resolve' }).click();
    const reopenedResolveDialog = adminPage.getByRole('dialog', { name: `Resolve ${created.ticketNumber}` });
    await reopenedResolveDialog.getByLabel('Resolution notes').fill('Live audit resolution.');
    const resolveResponsePromise = adminPage.waitForResponse(response =>
      response.request().method() === 'POST' && new URL(response.url()).pathname === `/api/tickets/${created.id}/actions`);
    await reopenedResolveDialog.getByRole('button', { name: 'Resolve ticket' }).click();
    expect((await resolveResponsePromise).status()).toBe(200);
    await expect(adminPage.getByText('RESOLVED', { exact: true })).toBeVisible();

    await requesterPage.reload();
    await expect(requesterPage.getByText(technicianInternalNote, { exact: true })).toHaveCount(0);
    await requesterPage.getByRole('button', { name: 'Reopen' }).click();
    const reopenDialog = requesterPage.getByRole('dialog', { name: `Reopen ${created.ticketNumber}` });
    await reopenDialog.getByLabel('Reason (optional)').fill('Requester confirmed the issue remains.');
    const reopenResponsePromise = requesterPage.waitForResponse(response =>
      response.request().method() === 'POST' && new URL(response.url()).pathname === `/api/tickets/${created.id}/actions`);
    await reopenDialog.getByRole('button', { name: 'Reopen' }).click();
    expect((await reopenResponsePromise).status()).toBe(200);
    await expect(requesterPage.getByText('REOPENED', { exact: true })).toBeVisible();
    const historyInfo = await requesterPage.evaluate(async id => {
      const response = await fetch(`/api/tickets/${id}/history`, { credentials: 'include' });
      const history = await response.json() as { action: string; fromValue: string | null; toValue: string | null }[];
      return { status: response.status, actions: history.map(entry => entry.action), transitions: history };
    }, created.id);
    expect(historyInfo.status).toBe(200);
    for (const action of ['CREATED', 'PRIORITY_CHANGED', 'ASSIGNED', 'UNASSIGNED', 'STATUS_CHANGED', 'RESOLVED', 'REOPENED']) {
      expect(historyInfo.actions).toContain(action);
    }
    expect(historyInfo.transitions).toContainEqual(expect.objectContaining({ fromValue: 'OPEN', toValue: 'IN_PROGRESS' }));
    expect(historyInfo.transitions).toContainEqual(expect.objectContaining({ fromValue: 'IN_PROGRESS', toValue: 'RESOLVED' }));
    expect(historyInfo.transitions).toContainEqual(expect.objectContaining({ fromValue: 'RESOLVED', toValue: 'REOPENED' }));

    await adminPage.goto('/tickets');
    const pagination = adminPage.getByRole('navigation', { name: 'Pagination' });
    const paginationLabel = pagination.getByText(/Page \d+ of \d+/);
    await expect(paginationLabel).toBeVisible();
    const pageCountMatch = (await paginationLabel.textContent())?.match(/Page 1 of (\d+)/);
    expect(pageCountMatch).not.toBeNull();
    const pageCount = Number(pageCountMatch![1]);
    if (pageCount > 1) {
      await pagination.getByRole('button', { name: 'Next' }).click();
      await expect(paginationLabel).toHaveText(`Page 2 of ${pageCount}`);
      await pagination.getByRole('button', { name: 'Previous' }).click();
      await expect(paginationLabel).toHaveText(`Page 1 of ${pageCount}`);
    } else {
      await expect(pagination.getByRole('button', { name: 'Previous' })).toBeDisabled();
      await expect(pagination.getByRole('button', { name: 'Next' })).toBeDisabled();
    }

    await adminPage.getByLabel('Search').fill(editedTitle);
    await adminPage.getByLabel('Status').selectOption('REOPENED');
    await adminPage.getByLabel('Priority').selectOption('HIGH');
    await adminPage.getByLabel('Category').selectOption({ label: categories[0].name });
    await adminPage.getByRole('button', { name: 'Apply' }).click();
    await expect(adminPage.getByText(editedTitle, { exact: true })).toBeVisible();
    await adminPage.getByRole('row').filter({ hasText: created.ticketNumber }).click();
    await expect(adminPage.getByRole('heading', { name: editedTitle })).toBeVisible();
    await adminPage.goBack();
    await expect(adminPage).toHaveURL(/\/tickets$/);
    await adminPage.goForward();
    await expect(adminPage.getByRole('heading', { name: editedTitle })).toBeVisible();

    await adminPage.goto('/tickets');
    await adminPage.getByLabel('Assignee').selectOption('__unassigned__');
    await adminPage.getByRole('button', { name: 'Apply' }).click();
    await expect(adminPage.getByText(editedTitle, { exact: true })).toBeVisible();
    await expect(adminPage.getByText(created.ticketNumber, { exact: true })).toBeVisible();

    const adminInfo = await adminPage.evaluate(async () =>
      await (await fetch('/api/auth/me', { credentials: 'include' })).json() as { fullName: string });
    await adminPage.getByRole('button', { name: adminInfo.fullName }).click();
    const logoutResponsePromise = adminPage.waitForResponse(response =>
      response.request().method() === 'POST' && new URL(response.url()).pathname === '/api/auth/logout');
    await adminPage.getByRole('menuitem', { name: 'Sign out' }).click();
    expect((await logoutResponsePromise).status()).toBe(200);
    await expect(adminPage).toHaveURL(/\/login$/);
    expect(await adminPage.evaluate(async () =>
      (await fetch('/api/auth/me', { credentials: 'include' })).status)).toBe(401);
  } finally {
    await requestContext.close();
    await adminContext.close();
    await technicianContext.close();
  }
});
