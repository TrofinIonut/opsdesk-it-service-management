# OpsDesk Project Status

**Last updated:** 2026-12-05 (Europe/Bucharest)  
**Workspace:** `C:\Users\Ionut\.deepai-code\scratch\2026-12-05-project-opsdesk-full-stack-it-023ccc61\opsdesk`  
**State:** Existing application recovered, builds successfully, and now has a repeatable isolated acceptance run. Unsupported and unverified actions are listed in [FUNCTIONAL_AUDIT.md](FUNCTIONAL_AUDIT.md).

## Milestones

1. **Repository audit and recovery — complete.** The existing React, Spring Boot, and PostgreSQL application was kept. The misplaced backend source, missing frontend routes, and missing test setup were confirmed and repaired.
2. **Build blockers — complete.** Backend `mvn verify`, frontend typecheck/production build, and frontend unit tests pass.
3. **Security and persistence — complete for the tested paths.** Session authentication, CSRF, role restrictions, ticket number allocation, and lazy relationship loading were checked by regression tests and live Compose tests.
4. **Functional browser audit — complete for actions marked PASS.** Live runs covered all three roles, ticket lifecycle, category/asset/user management, profile password change, authorization, history, and CSRF.
5. **Status and action inventory — complete.** See the detailed PASS / NOT VERIFIED matrix in [FUNCTIONAL_AUDIT.md](FUNCTIONAL_AUDIT.md).
6. **Automated testing system — complete.** Added a PowerShell full-suite runner, isolated per-run PostgreSQL/browser stack, role sign-in fixtures, CI workflow, reports, and additional frontend/backend tests. See [docs/TESTING.md](docs/TESTING.md).

## Verified Repairs

- Moved `User.java` into the Maven source tree at `backend/src/main/java/com/opsdesk/domain/User.java`.
- Added `AssetsPage`, `ProfilePage`, `NotFoundPage`, and `ForbiddenPage`; mounted the auth/toast providers and restored the Vitest setup file.
- Fixed Spring Security's deferred CSRF token handling and saved authentication context to the session. Unsafe requests require the matching CSRF cookie/header pair.
- Aligned Springdoc with the Spring Boot 3.4 line.
- Replaced `count() + 1` ticket references with the PostgreSQL sequence in Flyway V4. It starts after the highest existing reference and remains monotonic after test cleanup.
- Updated dev demo-ticket seeding to allocate numbers from that same sequence, so the first live ticket after a clean startup cannot collide with seeded `OPS-` references.
- Normalized asset tags before duplicate checks, made asset editing wait for loaded record data, and associated user-management labels with their form controls.
- Fixed nullable date-filter typing for PostgreSQL, ticket response mapping that touched lazy entities after the transaction, and comment author loading.
- Fixed requester self-profile/asset authorization expressions, requester dashboard scoping, and the user role request DTO mismatch.
- Restricted staff inventory endpoints to staff and kept requesters limited to their own profile and assigned assets.
- Fixed the `/assets` Nginx route collision, long asset dialog scrolling, and the ticket unassignment value/query behavior.
- Removed development demo account text from production builds; it remains available only in Vite development mode.
- Added regression coverage for authorization, dashboard scope, user roles, ticket history/comments, and live management/lifecycle workflows.

## Final Verification Record

| Check | Result | Notes |
| --- | --- | --- |
| Complete isolated runner | **PASS** | Run `run-20261205-213150-aa3ba2c7`; 95 passed, 0 failed, 0 skipped in 124.48 seconds. Includes backend, frontend, image build, health checks, and real Chromium against disposable PostgreSQL. |
| Backend Maven Wrapper `clean verify` | **PASS** | Ran `backend/mvnw` in the Java 21 Maven container because Java is not installed on the Windows host. 45 unit/MVC tests and 15 repository integration tests passed. Repository integration tests use H2 in PostgreSQL mode; real PostgreSQL persistence was checked in browser acceptance. |
| Frontend Vitest | **PASS** | 23 tests across 10 files. Includes dashboard, user, category, asset, ticket, profile, status-page, and API client behavior. |
| Frontend lint | **PASS with warnings** | 0 errors; 2 existing Fast Refresh warnings in `AuthContext.tsx` and `Toast.tsx`. |
| Frontend production build | **PASS** | TypeScript and Vite production build succeeded. Rollup printed harmless Zod annotation-position notices. |
| Chromium acceptance | **PASS** | 12 passed, 0 skipped. The five UI-focused checks and all seven previously Compose-gated live checks ran against the isolated stack. |
| Failure diagnostics | **PASS** | The first isolated run produced failure screenshots and service logs. Tests exposed a seeded ticket-number collision, an untrimmed asset-tag duplicate lookup, and an asset edit loading race; all were fixed before the passing run. The API failure collector covers pages in the multi-role flow and records only method, path, and status. Traces remain disabled to prevent form credentials from entering report archives. |
| Acceptance storage cleanup | **PASS** | Runner removed only the unique acceptance project, network, containers, and its per-run volume after tests. No acceptance volumes remain. |
| Development PostgreSQL volume and data | **PRESERVED** | `opsdesk-postgres-data` and the existing PostgreSQL container were unchanged. Counts were 18 tickets, 5 users, 6 assets, and 7 categories both before and after. QA tickets IDs 23–26 (`OPS-000013`–`OPS-000016`) remain present. |
| GitHub Actions | **NOT RUN REMOTELY** | `.github/workflows/ci.yml` now runs the same full command on pushes and pull requests with Java/Node caches and artifact uploads. No remote run, push, or publication was performed. |

The final machine-readable and HTML reports are in [the passing run folder](.opsdesk-test-results/run-20261205-213150-aa3ba2c7/summary.md); the detailed instructions are in [docs/TESTING.md](docs/TESTING.md).

## Acceptance runner repair (2026-12-20)

The runner file on `fix/opsdesk-acceptance-runner` ended inside `Invoke-Checked`, so none of its stage orchestration or guarded Compose cleanup could execute. Restored the complete implementation from the repository's `scripts/backup_acceptance.ps1` and moved `npm ci` ahead of frontend test commands. CI now parses the runner before invoking it. PowerShell 7.7 and Windows PowerShell 5.1 parser checks passed. In this checkout, Maven `clean verify` passed (61 unit/MVC tests and 21 repository integration tests), and frontend dependency installation, 30 Vitest tests, lint, and production build passed. The Docker CLI is present but Docker Desktop's Linux engine is unavailable, so Compose rendering, isolated service startup, Playwright acceptance, and cleanup could not be verified in this run. The older passing run above is a separate historical run and does not validate this repair's live stack.

## Changed Areas

- **Backend:** source placement; security/session/CSRF; user and asset authorization; dashboard scoping; ticket sequence and dev seed coordination; search, lazy loading, assignment, history, asset tag validation, and regression tests.
- **Frontend:** missing pages and providers; CSRF-aware API client; ticket/dashboard/profile/assets behavior; user form accessibility; asset edit loading; Vitest and Playwright role fixtures.
- **Project configuration:** isolated Compose stack, guarded PowerShell runner, Maven/Vitest/Playwright reports, CI workflow, testing documentation, and build configuration.
- **Live audit additions:** `frontend/e2e/live-audit.spec.ts`, `frontend/e2e/live-management.spec.ts`, and `frontend/e2e/live-ticket-workflow.spec.ts` now exercise the real Compose services. Their audit-created database records were cleaned after verification.

This workspace has no `.git` metadata, so a Git diff and the archive-to-checkout history cannot be produced. No push, publication, or external sharing was done. No passwords, session values, or CSRF tokens are included in this report.

## Remaining Work

- Review the NOT VERIFIED rows in [FUNCTIONAL_AUDIT.md](FUNCTIONAL_AUDIT.md) before treating every optional operation as production-ready. Ticket/user/category delete actions and an administrative settings page are not implemented in the current API/UI.
- Run the GitHub Actions workflow after connecting the workspace to its repository; it was not run remotely here.
- The two non-blocking Fast Refresh lint warnings remain.
