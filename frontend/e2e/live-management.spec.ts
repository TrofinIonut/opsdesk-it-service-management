import { expect, signInWithCredentials, test, type BrowserContext } from './fixtures';
import { mkdir } from 'node:fs/promises';
import path from 'node:path';

const baseUrl = process.env.OPSDESK_E2E_BASE_URL;
const adminEmail = process.env.OPSDESK_E2E_ADMIN_EMAIL;
const adminPassword = process.env.OPSDESK_E2E_ADMIN_PASSWORD;

test('live admin category, asset and user management workflows', async ({ page, browser }) => {
  test.setTimeout(60_000);
  test.skip(!baseUrl || !adminEmail || !adminPassword, 'Set Compose URL and admin test credentials to run this live check.');

  const suffix = Date.now();
  const categoryName = `AUDIT ${suffix}`;
  const editedCategoryName = `${categoryName} Updated`;
  const assetName = `Audit asset ${suffix}`;
  const assetTag = `AUDIT-${suffix}`;
  const userEmail = `opsdesk-audit-${suffix}@example.test`;
  const userName = `Audit User ${suffix}`;
  const initialPassword = `AuditOnly${suffix}A1`;
  const resetPassword = `ResetAudit${suffix}B2`;
  const changedPassword = `ChangedAudit${suffix}C3`;
  let assetId: number | undefined;
  let userContext: BrowserContext | undefined;

  try {
    await signInWithCredentials(page, adminEmail!, adminPassword!);

    await capturePortfolioScreenshots(page);

    await page.goto('/profile');
    const profileName = page.getByLabel('Name');
    const profileEmail = page.getByLabel('Email');
    const originalName = await profileName.inputValue();
    const originalEmail = await profileEmail.inputValue();
    await profileName.fill(`${originalName} Portfolio`);
    await profileEmail.fill(`portfolio-${suffix}@opsdesk.test`);
    const profileUpdatePromise = page.waitForResponse(response =>
      response.request().method() === 'PUT' && new URL(response.url()).pathname === '/api/auth/profile');
    await page.getByRole('button', { name: 'Save profile' }).click();
    expect((await profileUpdatePromise).status()).toBe(200);
    await expect(profileName).toHaveValue(`${originalName} Portfolio`);
    await page.reload();
    await expect(page.getByLabel('Email')).toHaveValue(`portfolio-${suffix}@opsdesk.test`);
    await page.getByLabel('Name').fill(originalName);
    await page.getByLabel('Email').fill(originalEmail);
    const profileRestorePromise = page.waitForResponse(response =>
      response.request().method() === 'PUT' && new URL(response.url()).pathname === '/api/auth/profile');
    await page.getByRole('button', { name: 'Save profile' }).click();
    expect((await profileRestorePromise).status()).toBe(200);

    await page.goto('/categories');
    await page.getByRole('button', { name: 'Add category' }).click();
    const categoryDialog = page.getByRole('dialog', { name: 'Add category' });
    await categoryDialog.getByRole('textbox').nth(0).fill(categoryName);
    await categoryDialog.getByRole('textbox').nth(1).fill('Temporary live audit category.');
    const categoryCreatePromise = page.waitForResponse(response =>
      response.request().method() === 'POST' && new URL(response.url()).pathname === '/api/categories');
    await categoryDialog.getByRole('button', { name: 'Save' }).click();
    const categoryCreate = await categoryCreatePromise;
    expect(categoryCreate.status()).toBe(201);
    const category = await categoryCreate.json() as { id: number };
    console.log(`AUDIT_CATEGORY_ID ${category.id}`);
    await expect(page.getByText(categoryName, { exact: true })).toBeVisible();

    const categoryRow = page.getByRole('row').filter({ hasText: categoryName });
    await categoryRow.getByRole('button', { name: 'Edit' }).click();
    const categoryEditDialog = page.getByRole('dialog', { name: `Edit ${categoryName}` });
    await categoryEditDialog.getByRole('textbox').nth(0).fill(editedCategoryName);
    const categoryUpdatePromise = page.waitForResponse(response =>
      response.request().method() === 'PUT' && new URL(response.url()).pathname === `/api/categories/${category.id}`);
    await categoryEditDialog.getByRole('button', { name: 'Save' }).click();
    expect((await categoryUpdatePromise).status()).toBe(200);
    const editedCategoryRow = page.getByRole('row').filter({ hasText: editedCategoryName });
    await expect(editedCategoryRow).toBeVisible();
    const categoryDeactivatePromise = page.waitForResponse(response =>
      response.request().method() === 'PUT' && new URL(response.url()).pathname === `/api/categories/${category.id}`);
    await editedCategoryRow.getByRole('button', { name: 'Deactivate' }).click();
    expect((await categoryDeactivatePromise).status()).toBe(200);
    await expect(page.getByRole('row').filter({ hasText: editedCategoryName })
      .getByRole('button', { name: 'Activate' })).toBeVisible();
    const categoryActivatePromise = page.waitForResponse(response =>
      response.request().method() === 'PUT' && new URL(response.url()).pathname === `/api/categories/${category.id}`);
    await page.getByRole('row').filter({ hasText: editedCategoryName })
      .getByRole('button', { name: 'Activate' }).click();
    expect((await categoryActivatePromise).status()).toBe(200);
    await expect(page.getByRole('row').filter({ hasText: editedCategoryName })
      .getByRole('button', { name: 'Deactivate' })).toBeVisible();

    await page.goto('/assets');
    await page.getByRole('button', { name: 'Add asset' }).click();
    const assetDialog = page.getByRole('dialog', { name: 'Add asset' });
    await assetDialog.getByLabel('Name').fill(assetName);
    await assetDialog.getByLabel('Asset tag').fill(assetTag);
    await assetDialog.getByLabel('Type').fill('Audit fixture');
    await assetDialog.getByLabel('Status').selectOption('IN_STOCK');
    page.on('request', request => {
      const requestUrl = new URL(request.url());
      if (requestUrl.pathname === '/api/assets' && request.method() !== 'GET') {
        console.log(`ASSET_REQUEST ${request.method()} ${requestUrl.pathname}`);
      }
    });
    page.on('response', response => {
      const responseUrl = new URL(response.url());
      if (responseUrl.pathname === '/api/assets' && response.request().method() !== 'GET') {
        console.log(`ASSET_RESPONSE ${response.status()}`);
      }
    });
    page.on('console', message => {
      if (message.text() === 'AUDIT_ASSET_NATIVE_CLICK' || message.type() === 'error') {
        console.log(`BROWSER_${message.type().toUpperCase()} ${message.text().replace(/(token|cookie|password|authorization)[^,;]*/gi, '[redacted]')}`);
      }
    });
    const assetSaveButton = assetDialog.getByRole('button', { name: 'Save asset' });
    await expect(assetSaveButton).toBeEnabled();
    await assetSaveButton.evaluate(element => element.addEventListener('click', () =>
      console.log('AUDIT_ASSET_NATIVE_CLICK'), { once: true }));
    const assetCreatePromise = page.waitForResponse(response =>
      response.request().method() === 'POST' && new URL(response.url()).pathname === '/api/assets');
    await assetSaveButton.click();
    const assetCreate = await assetCreatePromise;
    expect(assetCreate.status()).toBe(201);
    assetId = (await assetCreate.json() as { id: number }).id;
    console.log(`AUDIT_ASSET_ID ${assetId}`);
    await expect(page.getByText(assetTag, { exact: true })).toBeVisible();

    const assetRow = page.getByRole('row').filter({ hasText: assetTag });
    await assetRow.getByRole('button', { name: 'Edit' }).click();
    const assetEditDialog = page.getByRole('dialog', { name: `Edit ${assetName}` });
    await expect(assetEditDialog.getByLabel('Purchase date')).toBeVisible();
    await assetEditDialog.getByLabel('Status').selectOption('REPAIR');
    const assetUpdatePromise = page.waitForResponse(response =>
      response.request().method() === 'PUT' && new URL(response.url()).pathname === `/api/assets/${assetId}`);
    await assetEditDialog.getByRole('button', { name: 'Save asset' }).click();
    expect((await assetUpdatePromise).status()).toBe(200);
    await expect(page.getByRole('row').filter({ hasText: assetTag })).toContainText('REPAIR');

    await page.getByLabel('Search').fill(assetTag);
    await expect(page.getByRole('row').filter({ hasText: assetTag })).toBeVisible();
    await page.getByLabel('Search').fill(`no-match-${suffix}`);
    await expect(page.getByText('No assets match these filters.')).toBeVisible();
    await page.getByLabel('Search').fill(assetTag);
    const createdAssetRow = page.getByRole('row').filter({ hasText: assetTag });
    page.once('dialog', dialog => dialog.accept());
    const assetDeletePromise = page.waitForResponse(response =>
      response.request().method() === 'DELETE' && new URL(response.url()).pathname === `/api/assets/${assetId}`);
    await createdAssetRow.getByRole('button', { name: 'Delete' }).click();
    expect((await assetDeletePromise).status()).toBe(204);
    await expect(page.getByRole('row').filter({ hasText: assetTag })).toHaveCount(0);
    assetId = undefined;

    await page.goto('/users');
    await page.getByRole('button', { name: 'Add user' }).click();
    const userDialog = page.getByRole('dialog', { name: 'Create user' });
    await userDialog.locator('input').nth(0).fill(userName);
    await userDialog.locator('input').nth(1).fill('invalid-email');
    await userDialog.getByRole('combobox').selectOption('REQUESTER');
    await userDialog.locator('input[type="password"]').fill(initialPassword);
    const invalidUserResponsePromise = page.waitForResponse(response =>
      response.request().method() === 'POST' && new URL(response.url()).pathname === '/api/users');
    await userDialog.getByRole('button', { name: 'Create user' }).click();
    expect((await invalidUserResponsePromise).status()).toBe(400);
    await expect(userDialog.locator('.form-error')).toBeVisible();

    await userDialog.locator('input').nth(1).fill(userEmail);
    const userCreatePromise = page.waitForResponse(response =>
      response.request().method() === 'POST' && new URL(response.url()).pathname === '/api/users');
    await userDialog.getByRole('button', { name: 'Create user' }).click();
    const userCreate = await userCreatePromise;
    expect(userCreate.status()).toBe(201);
    const createdUser = await userCreate.json() as { id: number };
    console.log(`AUDIT_USER_ID ${createdUser.id}`);
    const userRow = page.getByRole('row').filter({ hasText: userEmail });
    await expect(userRow).toBeVisible();

    await userRow.getByRole('button', { name: 'Edit' }).click();
    const userEditDialog = page.getByRole('dialog', { name: `Edit ${userName}` });
    await userEditDialog.locator('input').nth(0).fill(`${userName} Edited`);
    const userUpdatePromise = page.waitForResponse(response =>
      response.request().method() === 'PUT' && new URL(response.url()).pathname === `/api/users/${createdUser.id}`);
    await userEditDialog.getByRole('button', { name: 'Save' }).click();
    expect((await userUpdatePromise).status()).toBe(200);
    const updatedUserRow = page.getByRole('row').filter({ hasText: userEmail });
    await expect(updatedUserRow).toContainText(`${userName} Edited`);

    const resetRow = page.getByRole('row').filter({ hasText: userEmail });
    await resetRow.getByRole('button', { name: 'Reset PW' }).click();
    const resetDialog = page.getByRole('dialog', { name: `Reset password for ${userName} Edited` });
    await resetDialog.locator('input[type="password"]').fill(resetPassword);
    const resetPromise = page.waitForResponse(response =>
      response.request().method() === 'POST' && new URL(response.url()).pathname === `/api/users/${createdUser.id}/password`);
    await resetDialog.getByRole('button', { name: 'Reset password' }).click();
    expect((await resetPromise).status()).toBe(204);

    const deactivatePromise = page.waitForResponse(response =>
      response.request().method() === 'POST' && new URL(response.url()).pathname === `/api/users/${createdUser.id}/active`);
    await updatedUserRow.getByRole('button', { name: 'Deactivate' }).click();
    expect((await deactivatePromise).status()).toBe(200);
    await expect(page.getByRole('row').filter({ hasText: userEmail })
      .getByRole('button', { name: 'Activate' })).toBeVisible();
    const activatePromise = page.waitForResponse(response =>
      response.request().method() === 'POST' && new URL(response.url()).pathname === `/api/users/${createdUser.id}/active`);
    await page.getByRole('row').filter({ hasText: userEmail }).getByRole('button', { name: 'Activate' }).click();
    expect((await activatePromise).status()).toBe(200);

    userContext = await browser.newContext({ baseURL: baseUrl });
    const userPage = await userContext.newPage();
    await signInWithCredentials(userPage, userEmail, resetPassword);
    await userPage.goto('/profile');
    await expect(userPage.getByRole('heading', { name: 'Profile' })).toBeVisible();
    await expect(userPage.getByLabel('Email')).toHaveValue(userEmail);
    await userPage.getByLabel('Current password', { exact: true }).fill(resetPassword);
    await userPage.getByLabel('New password', { exact: true }).fill(changedPassword);
    await userPage.getByLabel('Confirm new password', { exact: true }).fill(`${changedPassword}Mismatch`);
    let mismatchedPasswordSubmitted = false;
    userPage.on('request', request => {
      if (request.method() === 'POST' && new URL(request.url()).pathname === '/api/users/me/password') {
        mismatchedPasswordSubmitted = true;
      }
    });
    await userPage.getByRole('button', { name: 'Change password' }).click();
    await expect(userPage.getByRole('alert')).toHaveText('The new passwords do not match.');
    expect(mismatchedPasswordSubmitted).toBe(false);
    await userPage.getByLabel('Confirm new password', { exact: true }).fill(changedPassword);
    const changePasswordPromise = userPage.waitForResponse(response =>
      response.request().method() === 'POST' && new URL(response.url()).pathname === '/api/users/me/password');
    await userPage.getByRole('button', { name: 'Change password' }).click();
    expect((await changePasswordPromise).status()).toBe(204);

    const userNameAfterPassword = await userPage.evaluate(async () =>
      (await (await fetch('/api/auth/me', { credentials: 'include' })).json() as { fullName: string }).fullName);
    await userPage.getByRole('button', { name: userNameAfterPassword }).click();
    const userLogoutPromise = userPage.waitForResponse(response =>
      response.request().method() === 'POST' && new URL(response.url()).pathname === '/api/auth/logout');
    await userPage.getByRole('menuitem', { name: 'Sign out' }).click();
    expect((await userLogoutPromise).status()).toBe(200);
    await signInWithCredentials(userPage, userEmail, changedPassword);
    expect(await userPage.evaluate(async () => (await fetch('/api/auth/me', { credentials: 'include' })).status)).toBe(200);

    const changedUserLogoutPromise = userPage.waitForResponse(response =>
      response.request().method() === 'POST' && new URL(response.url()).pathname === '/api/auth/logout');
    await userPage.getByRole('button', { name: userNameAfterPassword }).click();
    await userPage.getByRole('menuitem', { name: 'Sign out' }).click();
    expect((await changedUserLogoutPromise).status()).toBe(200);
  } finally {
    if (assetId !== undefined) {
      const deleteStatus = await page.evaluate(async id => {
        const csrf = await (await fetch('/api/auth/csrf', { credentials: 'include' })).json() as { token: string };
        return (await fetch(`/api/assets/${id}`, {
          method: 'DELETE',
          credentials: 'include',
          headers: { 'X-XSRF-TOKEN': csrf.token }
        })).status;
      }, assetId).catch(() => 0);
      console.log(`AUDIT_ASSET_CLEANUP_STATUS ${deleteStatus}`);
    }
    await userContext?.close();
  }
});

async function capturePortfolioScreenshots(page: import('@playwright/test').Page) {
  const screenshotDir = path.resolve(process.cwd(), '..', 'docs', 'assets', 'screenshots');
  await mkdir(screenshotDir, { recursive: true });
  const capture = async (name: string, label: string, route: string) => {
    await page.goto(route);
    await page.locator('h1').first().waitFor({ state: 'visible' });
    await page.waitForLoadState('networkidle');
    const buf = await page.screenshot({ fullPage: true });
    await import('@playwright/test').then(t => t.test.info().attach(label, { body: buf, contentType: 'image/png' }));
    await page.screenshot({ path: path.join(screenshotDir, name), fullPage: true });
  };

  // 1. Login page
  // adminPage is already authenticated; the app redirects authenticated users away from /login.
  // Clear this test context's session before capturing the public login screen and signing in again.
  await page.context().clearCookies();
  await page.goto('/login');
  await page.getByRole('heading', { name: 'Sign in' }).waitFor({ state: 'visible' });
  await page.waitForLoadState('networkidle');
  const loginBuf = await page.screenshot({ fullPage: true });
  await import('@playwright/test').then(t => t.test.info().attach('Login page', { body: loginBuf, contentType: 'image/png' }));
  await page.screenshot({ path: path.join(screenshotDir, 'login-page.png'), fullPage: true });

  await signInWithCredentials(page, adminEmail!, adminPassword!);

  // 2. Administrator dashboard
  await capture('admin-dashboard.png', 'Administrator dashboard', '/dashboard');

  // 3. Ticket list
  await capture('ticket-list.png', 'Ticket list', '/tickets');

  // 4. Ticket details
  const ticketId = await page.evaluate(async () => {
    const response = await fetch('/api/tickets?page=0&size=1', { credentials: 'include' });
    if (!response.ok) return null;
    const result = await response.json() as { content?: Array<{ id: number }> };
    return result.content?.[0]?.id ?? null;
  });
  if (ticketId !== null) {
    await capture('ticket-detail-history.png', 'Ticket details', `/tickets/${ticketId}`);
  }

  // 5. Asset inventory
  await capture('asset-inventory.png', 'Asset inventory', '/assets');

  // 6. Category management
  await capture('category-management.png', 'Category management', '/categories');

  // 7. User management
  await page.goto('/users');
  await page.locator('h1').first().waitFor({ state: 'visible' });
  await page.waitForLoadState('networkidle');
  await page.locator('table').evaluate((table: {
    querySelectorAll: (selector: string) => Iterable<{ textContent: string | null }>;
  }) => {
    for (const cell of table.querySelectorAll('td')) {
      if (cell.textContent?.includes('@')) cell.textContent = 'hidden@example.test';
    }
  });
  const userMgmtBuf = await page.screenshot({ fullPage: true });
  await import('@playwright/test').then(t => t.test.info().attach('User management', { body: userMgmtBuf, contentType: 'image/png' }));
  await page.screenshot({ path: path.join(screenshotDir, 'user-management.png'), fullPage: true });

  // 8. User profile
  await capture('user-profile.png', 'User profile', '/profile');
}
