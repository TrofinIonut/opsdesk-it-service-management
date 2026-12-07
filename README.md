# OpsDesk

[![CI](https://github.com/TrofinIonut/opsdesk-it-service-management/actions/workflows/ci.yml/badge.svg)](https://github.com/TrofinIonut/opsdesk-it-service-management/actions/workflows/ci.yml)

OpsDesk is a full-stack IT service desk application for submitting and tracking support tickets, managing IT assets, and administering users and ticket categories. It uses role-scoped access and stores ticket activity in PostgreSQL.

> This checkout has not been published and the workflow badge has no remote run result yet. The local CI-equivalent suite and its latest results are documented in [PROJECT_STATUS.md](PROJECT_STATUS.md).

## Screenshots

These are real browser captures from the isolated Playwright acceptance environment. User email values in the user-management capture are replaced with a neutral label before capture.

| Dashboard and live metrics | Ticket list | Ticket history |
| --- | --- | --- |
| ![Administrator dashboard](docs/assets/screenshots/admin-dashboard.png) | ![Ticket list](docs/assets/screenshots/ticket-list.png) | ![Ticket details and history](docs/assets/screenshots/ticket-detail-history.png) |

| Ticket creation | Asset inventory | User management |
| --- | --- | --- |
| ![Ticket creation form](docs/assets/screenshots/ticket-create.png) | ![Asset inventory](docs/assets/screenshots/asset-inventory.png) | ![User management](docs/assets/screenshots/user-management.png) |

| Category administration |
| --- |
| ![Category management](docs/assets/screenshots/category-management.png) |

## Capabilities

- Session-based sign-in, CSRF protection, role checks, and self-service profile/password updates.
- Ticket creation, editing, assignment, priority/status changes, public comments, staff-only notes, filters, pagination, and history.
- Asset inventory with duplicate-tag validation and deletion blocked when a ticket references the asset.
- User administration with role and account-state changes, password reset, and protection against removing the last active administrator.
- Category create/edit/activate/deactivate workflows with duplicate-name checks.
- Database-backed dashboard counts, priority/category breakdowns, technician workload, and average resolution time. Requester data is scoped to the signed-in user.
- Repeatable Maven, Vitest, lint, production build, and Chromium acceptance checks using a disposable database stack.

| Role | Main access |
| --- | --- |
| Requester | Own tickets, public comments, own profile and password, and assets assigned to them. |
| Technician | Staff ticket queue and actions, internal notes, inventory, and profile/password. |
| Administrator | Staff workflows plus user and category administration. |

Ticket history is retained; the application does not provide hard-delete actions for tickets, users, or categories. See the [functional audit](FUNCTIONAL_AUDIT.md) for action-by-action evidence and limits.

## Technology and architecture

- **Frontend:** React 19, TypeScript, Vite, React Router, TanStack Query, Vitest, Playwright.
- **Backend:** Java 21, Spring Boot 3.4, Spring Security, Spring Data JPA, Flyway, Springdoc OpenAPI 2.7.
- **Data:** PostgreSQL 16 for Compose, H2 in PostgreSQL mode for repository integration tests.
- **Runtime:** Docker Compose for local use and the disposable browser-test stack; Nginx serves the SPA and proxies `/api` to Spring Boot.

See [architecture and data-flow diagrams](docs/ARCHITECTURE.md) for the request, session, ticket, and relationship views.

## Run locally with Docker Compose

Requirements: Docker Desktop with Compose v2. Copy the development example if you want to override the documented local values:

```powershell
Copy-Item .env.example .env
docker compose up --build
```

Open `http://localhost:5173`. The development-only accounts are seeded with bcrypt hashes at startup:

| Role | Email | Password |
| --- | --- | --- |
| Administrator | `admin@opsdesk.local` | `Admin!Pass1234` |
| Technician | `tech@opsdesk.local` | `Tech!Pass1234` |
| Requester | `user@opsdesk.local` | `User!Pass1234` |

These credentials and `.env.example` database values are for local development only. Do not copy them into a deployed environment. The Compose database persists in the named `opsdesk-postgres-data` volume. Use `docker compose down` to stop local services; do not add `-v` if you want to keep local records.

## Run checks individually

Backend (Java 21 required unless using the Docker-based full runner):

```powershell
cd backend
./mvnw -B -ntp clean verify
```

Frontend:

```powershell
cd frontend
npm ci
npm test
npm run lint
npm run build
```

## Run the complete isolated suite

On Windows PowerShell 5.1 or PowerShell 7, from the repository root:

```powershell
.\scripts\run-acceptance-tests.ps1
```

The runner validates its dedicated Compose configuration before Docker actions, creates a unique project and PostgreSQL volume for each run, and removes only that isolated volume after the browser tests. It never uses the normal development Compose file or `opsdesk-postgres-data`. Node.js, npm, Docker Desktop, and a Chromium install are required. If Java 21 is not on `PATH`, Maven runs in a temporary Maven/Java container. See [docs/TESTING.md](docs/TESTING.md) for individual commands, runner details, and reports.

## API documentation

With the development profile, Swagger UI is available at `http://localhost:8080/swagger-ui.html` and the OpenAPI document at `http://localhost:8080/v3/api-docs`. Both are disabled by the production profile.

## Production setup

The local Compose file is a development convenience, not a production deployment template. Production requires externally supplied PostgreSQL credentials and an explicit CORS origin list, sets both session and CSRF cookies to `Secure`, disables public Swagger endpoints, hides health details, and does not run the dev account seeder. Start with [the production environment example](docs/production.env.example) and follow [the deployment and backup notes](docs/DEPLOYMENT.md).

For a new production database, the Flyway migration disables the fixed local demo accounts. To create the first administrator, use the documented one-time bootstrap variables, then remove those credentials after startup. The app uses server-generated servlet sessions; there is no unused custom session-signing secret.

## Known limitations

- Ticket attachments, in-app notifications, SLA policy/deadline tracking, and a settings page are not implemented. No upload/download controls or fake notification data are exposed.
- The dashboard provides current database-backed aggregates, not resolved-over-time charts or SLA compliance reporting.
- Password recovery by email is not implemented because no real mail integration is configured.
- Servlet sessions are held by the application instance. Multi-instance deployments need a shared session store and an operational deployment configuration.
- Production deployment, remote CI, and public GitHub publication have not been performed from this workspace.

## License

See [LICENSE](LICENSE).
