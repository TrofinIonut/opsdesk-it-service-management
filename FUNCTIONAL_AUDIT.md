# OpsDesk Functional Audit

**Date:** 2026-12-05 (Europe/Bucharest)  
**Target:** Existing Docker Compose application backed by the existing PostgreSQL volume.  
**Result:** Tested paths pass after repair. Actions not reached or unsupported are explicitly marked NOT VERIFIED below. No real user credentials, session values, or CSRF token values are recorded here.

## Status Key

- **PASS** — exercised in a browser/API call or verified by the stated live check.
- **FAIL** — exercised and currently broken.
- **NOT VERIFIED** — not exercised, or not implemented in the current product/API.

No known action in the final tested path remains in FAIL state. The “initial failures” table records the state before fixes.

## Pages and Areas Inspected

Login, dashboard, ticket list/create/detail, assets, users, categories, profile, forbidden/not-found routes, application shell/navigation, profile menu, modal, pagination, badges, API/security configuration, controllers/services/repositories/DTOs, and PostgreSQL relationships/migrations.

## Initial Failures and Repairs

| Action or condition | Initial result | Root cause | Repair and current evidence |
| --- | --- | --- | --- |
| `/assets` frontend route | **FAIL** | Nginx treated the SPA route as a static assets directory. | Exact route rewrites to the SPA; live `/assets` and `/assets/` now return HTML 200 while hashed assets remain static. |
| Requester self-profile and assigned-assets reads | **FAIL** | Spring Security expression could not read the current user's ID from the custom principal. | Exposed the principal ID and enforced self-only access; live self reads return 200 and another user's records return 403. |
| Requester dashboard | **FAIL** | Global counts and technician workload were returned to requesters. | Requester aggregates are scoped to that requester and workload is omitted; live own-ticket count matches dashboard count. |
| User creation/edit role payload | **FAIL** | Frontend sent a role name string while DTO/service expected a role entity. | DTO validates role strings and service resolves the role; live invalid email returns 400 and valid creation/edit succeeds. |
| Long asset form save | **FAIL** | Modal content exceeded the viewport and the footer was not reachable. | Modal has bounded height and scrolling; live asset create/edit succeeded, then cleanup returned 204. |
| Ticket detail update | **FAIL** | DTO mapping touched lazy requester/category/priority references after the read transaction. | Entity graph and transactional mapping load required details; live requester edit returns 200 and persists after reload. |
| Ticket comment listing | **FAIL** | Comment DTO mapping touched a lazy author outside the transaction. | Comment author entity graph; live admin and requester comment reads succeeded. |
| Ticket unassignment | **FAIL** | UI sent `0`, while the repository expected an unassigned sentinel; the service did not accept a blank assignment. | UI sends an empty value; service records `UNASSIGNED`; repository recognizes `__unassigned__`; live admin/technician unassignment and list filter pass. |
| PostgreSQL ticket date filters | **FAIL** | PostgreSQL could not infer types for nullable filter parameters. | Typed `COALESCE` predicates; repository tests pass. |
| Concurrent ticket references | **NOT VERIFIED** | The initial `repository.count() + 1` design could allocate duplicate numbers under concurrent requests; duplicate allocation was not observed directly. | PostgreSQL sequence initialized from existing references; concurrent uniqueness regression test passes. |
| CSRF/session integration | **FAIL** | Deferred CSRF token and session security context were not reliably materialized/persisted for the SPA. | Cookie/header token issuance and session repository configuration; live writes succeed with matching token and missing-token write returns 403. |
| Production login details | **FAIL** | Development demo account details were included in the production frontend. | Details render only in Vite development builds; live production page contains no “Demo accounts” text. |
| Build blockers | **FAIL** | `User.java`, four imported pages, and Vitest setup were absent/misplaced; dependency versions needed alignment. | Files/dependencies restored; Maven, TypeScript, unit tests, and production build pass. |

## Current Action Matrix

### Authentication, Profile, and Navigation

| Action | Status | Evidence / limit |
| --- | --- | --- |
| Valid sign-in as administrator, technician, and requester | **PASS** | Live Compose login succeeded for all three roles. |
| Invalid password and visible error state | **PASS** | Live login returned 401 and displayed an alert. |
| Unsafe login without CSRF header | **PASS** | Live request returned 403; tokened invalid login returned 401. |
| Logout/session invalidation | **PASS** | Admin logout returned 200 and `/api/auth/me` then returned 401; disposable requester test account logout also passed. |
| Production login page hides development account details | **PASS** | Checked in rebuilt Compose frontend. Vite development mode still provides the local development helper. |
| Profile details read | **PASS** | Live profile displayed the disposable user's real account data. |
| Password mismatch validation | **PASS** | Mismatched confirmation displayed an error and sent no password-change request. |
| Change own password and sign in using the new password | **PASS** | Performed only on a disposable audit account; API returned 204 and fresh sign-in succeeded. |
| Not-found and forbidden route rendering | **PASS** | Playwright route tests verified both pages. |
| Browser back/forward between ticket list and details | **PASS** | Live ticket workflow navigated both directions successfully. |
| Edit name/email from Profile | **NOT VERIFIED** | Profile is display-only for identity fields; no such action is presented. |

### Dashboards

| Action | Status | Evidence / limit |
| --- | --- | --- |
| Administrator dashboard route/API | **PASS** | Live route and `/api/dashboard` returned 200 without browser page errors. |
| Technician dashboard landing | **PASS** | Live technician sign-in landed on `/dashboard`. |
| Requester dashboard scope | **PASS** | Live requester open-ticket count equaled its own ticket list count; technician workload array was empty. |
| Exact staff metric totals against direct SQL | **NOT VERIFIED** | Staff dashboard content loaded, but every aggregate was not independently recomputed from database rows. |

### Tickets

| Action | Status | Evidence / limit |
| --- | --- | --- |
| Admin creates ticket; detail, history, and list persistence | **PASS** | Live Compose POST returned 201; detail/history/list returned 200 and row appeared in list. Test row was removed after verification. |
| Requester creates ticket with their assigned asset | **PASS** | Live POST returned 201 and response `assetId` matched the real asset selected from `/api/assets/by-user/{self}`. |
| Technician creates ticket | **NOT VERIFIED** | Backend route permits staff roles, but no live technician-created ticket was submitted. |
| Requester lists only their tickets | **PASS** | Live list response contained only the signed-in requester's ID. |
| Requester edits own NEW ticket and discards unsaved edits | **PASS** | PUT returned 200; discard restored stored title; saved title/description persisted after refresh. |
| Administrator edits ticket title/category/description in detail form | **NOT VERIFIED** | Requester NEW-ticket edit was exercised; the administrator detail edit form was not separately submitted. |
| Other requester reads someone else's ticket/comments/history | **PASS** | Each endpoint returned 403. |
| Admin priority change | **PASS** | Medium-to-high priority action returned 200 and updated the detail view. |
| Admin assign and unassign | **PASS** | Both actions returned 200; history and unassigned filter reflected the change. |
| Technician available-ticket filter and claim | **PASS** | Unassigned ticket appeared in queue; claim returned 200 and assigned the signed-in technician. |
| Technician assigned-ticket filter and self-unassign | **PASS** | Assignee filter returned the ticket; self-unassign returned 200 and history recorded it. |
| Status change to OPEN and IN_PROGRESS | **PASS** | Admin and technician actions returned 200 and updated the status badge. |
| Resolve dialog cancel and successful resolution | **PASS** | Cancel caused no request; valid resolution returned 200 with a resolution note. |
| Requester reopens resolved ticket | **PASS** | Reopen returned 200; final status and `RESOLVED → REOPENED` history were verified. |
| Public comment and internal notes | **PASS** | Public note was visible to requester/admin; admin and technician internal notes were visible to staff and absent from requester view. |
| Ticket history | **PASS** | Live API contained create, priority, assign/unassign, status, resolve, and reopen actions with expected transitions. |
| Search/status/priority/category and assignee filters | **PASS** | Combined ticket filters found the expected row; unassigned filter returned the unassigned ticket. |
| Ticket-list pagination | **PASS** | Next/Previous were exercised when multiple pages existed; after audit cleanup, the one-page disabled state was also checked. |
| PENDING/CLOSED/CANCELLED status transitions | **NOT VERIFIED** | Live workflow exercised OPEN, IN_PROGRESS, RESOLVED, and REOPENED only. |
| Ticket deletion | **NOT VERIFIED** | No ticket delete endpoint or UI action exists. |

### Assets

| Action | Status | Evidence / limit |
| --- | --- | --- |
| Admin/technician open inventory | **PASS** | Live pages and `/api/assets` returned 200. |
| Requester blocked from staff inventory | **PASS** | UI redirects to forbidden; API returns 403. |
| Requester reads own assigned assets only | **PASS** | Self returns 200; another user's asset list returns 403. |
| Create and edit asset | **PASS** | Live POST returned 201; PUT returned 200 and updated status persisted in the list. |
| Asset search and no-match empty state | **PASS** | Live search found the created row and a no-match query showed the empty state. |
| Asset API deletion | **PASS** | Audit asset cleanup through the existing DELETE endpoint returned 204. |
| Delete asset from inventory UI | **NOT VERIFIED** | The current inventory page exposes no Delete button. |
| Asset status filter, assigned-user edit, and pagination | **NOT VERIFIED** | Those controls were not submitted; the seeded inventory is below the 10-row page size. |

### Users and Categories

| Action | Status | Evidence / limit |
| --- | --- | --- |
| Admin creates user with invalid email / valid data | **PASS** | Invalid email returned 400 with a visible form error; valid create returned 201. |
| Edit user profile fields | **PASS** | Full name update returned 200 and persisted. |
| Admin resets password and account signs in | **PASS** | Reset returned 204; disposable account signed in with the reset password. |
| Activate/deactivate user | **PASS** | Both active-state changes returned 200 and updated row actions. |
| User search/role/status filters and pagination | **NOT VERIFIED** | Not exercised; the existing dataset has fewer than 20 users. |
| Change role through user edit | **NOT VERIFIED** | The test edited full name; role reassignment was not submitted. |
| Delete user | **NOT VERIFIED** | No user delete endpoint or UI action exists. |
| Create/edit/deactivate/reactivate category | **PASS** | Live create returned 201; edit/toggles returned 200 and row state changed. |
| Delete category | **NOT VERIFIED** | No category delete endpoint or UI action exists. |
| Access admin users/categories as technician/requester | **PASS** | Live APIs returned 403; protected routes redirected to Forbidden. |

### Administrative and Miscellaneous Actions

| Action | Status | Evidence / limit |
| --- | --- | --- |
| Administrative settings page and actions | **NOT VERIFIED** | No settings route or API exists in this project. |
| Cancel the Resolve dialog | **PASS** | Dialog closed without submitting a request. |
| Cancel/close all create/edit dialogs | **NOT VERIFIED** | Long asset dialog save and category/user actions were exercised; every modal cancel/close path was not. |
| Empty ticket list and ticket API error states | **NOT VERIFIED** | Asset empty state was tested; ticket-list empty/error and invalid ticket detail were not exercised live. |

## Authorization Summary

| Role | Verified access | Verified restrictions |
| --- | --- | --- |
| **ADMIN** | Dashboard, full ticket queue, ticket actions, assets, users, categories, profile. | Valid create/edit/manage flows; logout invalidates session. |
| **TECHNICIAN** | Ticket queue, assigned/available filters, claim/status/comment/internal note/unassign, asset inventory. | Users and category APIs return 403. |
| **REQUESTER** | Own dashboard/ticket list/details/history, public comments, profile/password, own assigned assets. | Other requester's ticket/comments/history, profile, and assets return 403; staff inventory/user/category endpoints return 403; assigned creation is denied. |

## Data Safety and Test Cleanup

The existing named volume `opsdesk-postgres-data` remained mounted throughout. QA ticket IDs 23–26 (`OPS-000013` through `OPS-000016`) remained present. Temporary audit tickets/comments/history, one remaining audit asset, audit users, and audit categories were removed only after checking their exact IDs and references. Final counts match the pre-test database: 17 tickets, 5 users, 6 assets, 7 categories. The ticket number sequence was not reset, so consumed audit numbers will not be reused.

## Source Areas Changed

Recovery and regression work touched the existing backend security, DTO/service/repository/controller, entity, migration, and test files; the frontend route/provider/API client/pages/components/test setup; Playwright live suites; Springdoc/Maven and frontend build configuration; Nginx; and `.github/workflows/ci.yml`. The latest functional-audit changes are the production login credential gate and expanded live checks in `frontend/e2e/live-audit.spec.ts`, `frontend/e2e/live-management.spec.ts`, and `frontend/e2e/live-ticket-workflow.spec.ts`.

### File-Level Repair Map

This checkout has no `.git` metadata, so it cannot produce a byte-for-byte diff against the supplied archive. The following file paths are the implementation and regression-test files identified from the recovery work:

| Area | Files | Purpose |
| --- | --- | --- |
| Backend dependency and schema | `backend/pom.xml`; `backend/src/main/resources/db/migration/V4__ticket_number_sequence.sql` | Align Springdoc and initialize the monotonic ticket-number sequence. |
| Backend entities and requests | `backend/src/main/java/com/opsdesk/domain/User.java`, `Ticket.java`, `TicketComment.java`, `TicketHistory.java`; `backend/src/main/java/com/opsdesk/dto/CreateUserRequest.java`, `UpdateUserRequest.java`, `OwnPasswordChangeRequest.java` | Correct source placement, persistence mappings/timestamps, and frontend-compatible validated user/password requests. |
| Backend security and controllers | `backend/src/main/java/com/opsdesk/config/SecurityConfig.java`; `backend/src/main/java/com/opsdesk/security/OpsUserDetailsService.java`; `backend/src/main/java/com/opsdesk/web/AuthController.java`, `AssetController.java`, `TicketController.java`, `UserController.java`, `GlobalExceptionHandler.java` | Session/CSRF behavior, principal IDs, endpoint authorization, and safe validation/problem responses. |
| Backend services and repositories | `backend/src/main/java/com/opsdesk/service/AssetService.java`, `DashboardService.java`, `TicketService.java`, `UserService.java`; `backend/src/main/java/com/opsdesk/repository/AssetRepository.java`, `TicketCommentRepository.java`, `TicketHistoryRepository.java`, `TicketRepository.java`, `UserRepository.java` | Role-scoped metrics and data, ticket sequence/lifecycle/history, lazy loading, filters, assets, and user role mapping. |
| Backend regression tests | `backend/src/test/java/com/opsdesk/service/DashboardServiceTest.java`, `TicketServiceTest.java`, `UserServiceTest.java`; `backend/src/test/java/com/opsdesk/web/AuthorizationTest.java`; `backend/src/test/java/com/opsdesk/repository/TicketRepositoryIT.java` | Scope, assignment, role mapping, security, and PostgreSQL-compatible repository regressions. |
| Frontend shell, auth, and pages | `frontend/src/App.tsx`, `main.tsx`, `api/client.ts`, `auth/AuthContext.tsx`; `pages/AssetsPage.tsx`, `DashboardPage.tsx`, `ForbiddenPage.tsx`, `LoginPage.tsx`, `NotFoundPage.tsx`, `ProfilePage.tsx`, `TicketCreatePage.tsx`, `TicketDetailPage.tsx`; `components/Modal.tsx` | Restore routes/providers, CSRF-aware requests, production credential gating, requester dashboard scope, ticket actions, and usable asset dialogs. |
| Frontend routes and tests | `frontend/nginx.conf`; `frontend/src/test/setup.ts`; `frontend/src/api/client.test.ts`; `frontend/src/pages/AssetsPage.test.tsx`, `ProfilePage.test.tsx`, `StatusPages.test.tsx`, `TicketCreatePage.test.tsx`, `TicketDetailPage.test.tsx`, `TicketListPage.test.tsx`; `frontend/e2e/app.spec.ts`, `live-audit.spec.ts`, `live-compose.spec.ts`, `live-management.spec.ts`, `live-ticket-workflow.spec.ts` | SPA route fallback, unit setup/regressions, standard browser routes, and real Compose workflows. |
| Build and delivery configuration | `frontend/package.json`, `package-lock.json`, `vite.config.ts`, `vitest.config.ts`, `playwright.config.ts`, `eslint.config.js`; `.gitignore`; `.github/workflows/ci.yml` | Separate app/test configuration, reproducible frontend scripts, generated-file ignores, and CI checks. |
| Audit records | `PROJECT_STATUS.md`; `FUNCTIONAL_AUDIT.md` | Milestone/test record and this role/action status matrix. |
