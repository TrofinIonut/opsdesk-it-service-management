# OpsDesk automated testing

## Full test run

From the project root in Windows PowerShell 5.1 or PowerShell 7, run:

```powershell
.\scripts\run-acceptance-tests.ps1
```

This command runs the Maven Wrapper unit, MVC, and repository integration tests; installs the locked frontend dependencies; runs Vitest, ESLint, and the production build; builds and starts a disposable PostgreSQL/backend/frontend Compose stack; waits for service health; and runs the existing Playwright suite in real Chromium.

The runner is parsed and executed with Windows PowerShell 5.1 in the supported Windows path and also works under PowerShell 7. It uses the Maven Wrapper directly when Java 21 is installed. If Java is not on `PATH`, it invokes the same `backend/mvnw` wrapper inside the Maven 3.9.9/Java 21 Docker image. Docker Desktop, Node.js, npm, and Chromium are required. On Linux, run the script with PowerShell 7 (`pwsh`). The GitHub Actions workflow runs the same command with cached Java and Node installations.

CI parses the runner with PowerShell before starting it and fails on parser errors. The full local run performs the same Compose safety validation before any build, start, or cleanup command. A missing Docker daemon prevents the live Compose and browser stages from running; it is reported as a failed prerequisite rather than a passing acceptance run.

## Individual checks

From the project root:

```powershell
# Backend unit, MVC, and repository integration tests (requires Java 21)
./backend/mvnw.cmd -B -ntp clean verify

# Frontend checks
Push-Location frontend
npm ci
npm test
npm run lint
npm run build
npm run e2e
Pop-Location

# Isolated Compose and Chromium checks only (still installs frontend dependencies)
./scripts/run-acceptance-tests.ps1 -AcceptanceOnly
```

`npm run e2e` alone runs the UI-focused browser checks against Vite and skips the Compose-gated live cases when no acceptance URL and role credentials are supplied. Use the runner for live browser tests; it creates and supplies those credentials itself.

## Isolation and cleanup

Browser tests use `docker-compose.acceptance.yml`, which is separate from the development `docker-compose.yml`. Each run receives a unique Compose project and a uniquely named PostgreSQL volume. Compose configuration is rendered and checked before any build, start, or teardown: the volume must belong to that run, all three expected services must be present, and no fixed container name or development volume may appear. Only the frontend is published, bound to loopback on a free local port; PostgreSQL and the backend stay on the private Compose network.

The runner creates random database and three role passwords in its process environment. The test account emails are dedicated `@opsdesk.test` addresses. Passwords are never passed as command-line arguments, printed, or written to reports. Browser traces are disabled because they can store form values; failed API requests are attached with only the HTTP method, API path, and status. Playwright captures screenshots on failures. When acceptance fails after startup, the runner saves sanitized service logs before removing that run's containers, network, and volume.

The live admin-management browser check also captures genuine application screens into `docs/assets/screenshots/` (dashboard, ticket list/detail/create, assets, users, and categories). User email values in the user-management capture are replaced with a neutral label before saving. There is no notifications screen to capture because notifications are not implemented.

The runner never invokes Compose against the development file and never removes `opsdesk-postgres-data`. Its `down --volumes` call is guarded by the validated acceptance file and exact unique project name. If the isolation validation fails, Docker build/start/cleanup actions are skipped.

## Reports

Every run writes to a new ignored folder under `.opsdesk-test-results/`:

- `summary.md` and `summary.json`: total passing, failing, and skipped test cases, elapsed time, stage results, and feature PASS/FAIL/NOT VERIFIED statuses.
- `playwright-report/html/index.html` and `playwright-results.json`: browser results.
- `artifacts/`: failure screenshots and attachments, including sanitized API failures.
- `vitest-results.json` and copied Maven Surefire/Failsafe XML reports.
- `logs/`: stage output; Compose service logs are included when the live stack fails.

The report explicitly marks ticket deletion/archiving, administrative settings/SLA policies, SLA deadlines/reporting, notifications, and attachments as NOT IMPLEMENTED. A passing test run does not upgrade unimplemented features to PASS.

## Coverage currently exercised

- JUnit: ticket create and lifecycle validation, assignment, comments/history, search and pagination/repository relationships, authorization, user password/profile/role behavior, last-active-administrator protection, production admin bootstrap validation, dashboard scoping, and asset/category service rules.
- Vitest: API/CSRF client behavior, ticket forms/list/detail/history, editable profile and password form, assets and safe deletion confirmation, dashboard, categories, users, and status pages.
- Chromium against disposable PostgreSQL: all three roles, login/logout and CSRF, route/API authorization, ticket create/edit/assignment/status/comments/internal-note privacy/history/pagination, requester privacy, admin profile edit/reload, and admin asset/category/user/password workflows. The live management flow checks deleting an unreferenced asset; service tests protect assets referenced by tickets. The live specs assert API responses and read refreshed server data after writes.

See [PROJECT_STATUS.md](../PROJECT_STATUS.md) for the latest execution totals and changes. See [FUNCTIONAL_AUDIT.md](../FUNCTIONAL_AUDIT.md) for the product feature audit, including actions that remain unimplemented or unverified.
