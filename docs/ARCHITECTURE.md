# OpsDesk architecture

## Runtime components

```mermaid
flowchart LR
  Browser[Browser: React SPA]
  Proxy[Nginx: static assets and /api proxy]
  API[Spring Boot REST API]
  DB[(PostgreSQL)]
  Browser -->|HTTPS in deployment / HTTP locally| Proxy
  Proxy -->|same-origin /api requests| API
  API -->|JPA and Flyway| DB
```

The browser uses the Nginx frontend origin in Compose. Nginx serves the single-page app and forwards `/api` requests to Spring Boot. The API validates requests, applies role and record-level authorization, and reads or writes PostgreSQL records through Spring Data repositories. Flyway manages schema migrations; Hibernate validates the schema at startup.

## Session and CSRF flow

```mermaid
sequenceDiagram
  participant B as Browser / SPA
  participant N as Nginx
  participant S as Spring Security and API
  B->>N: GET /api/auth/csrf
  N->>S: Forward request
  S-->>B: CSRF token JSON and readable XSRF-TOKEN cookie
  B->>S: POST /api/auth/login + CSRF cookie/header
  S-->>B: User details + HttpOnly OPSD_SESSION cookie
  B->>S: GET /api/auth/me + session cookie
  S-->>B: Current user details
  B->>S: POST/PUT/PATCH/DELETE + session and matching CSRF header
  S->>S: Authenticate session, validate CSRF, authorize role and record access
  S-->>B: API response or RFC 9457 error
```

The app uses servlet sessions rather than browser-stored bearer tokens. The session cookie is HTTP-only and same-site Lax. In production, the servlet cookie and readable CSRF cookie set `Secure`; they must be served over HTTPS. CORS is restricted to configured origins. Public unsafe requests are rejected without a valid matching CSRF token.

## Ticket lifecycle and audit trail

```mermaid
stateDiagram-v2
  [*] --> NEW: requester or staff creates
  NEW --> OPEN: staff opens
  NEW --> IN_PROGRESS: staff starts work
  OPEN --> IN_PROGRESS: staff starts work
  IN_PROGRESS --> PENDING: waiting
  PENDING --> IN_PROGRESS: work resumes
  IN_PROGRESS --> RESOLVED: staff resolves with notes
  PENDING --> RESOLVED: staff resolves with notes
  RESOLVED --> CLOSED: staff closes
  RESOLVED --> REOPENED: requester or staff reopens
  CLOSED --> REOPENED: authorized reopen
  REOPENED --> IN_PROGRESS: staff resumes work
```

Ticket status, assignment, priority, and content updates are persisted as ticket changes. Comments are separate rows; staff-only internal comments are filtered from requester views. Ticket history stores the actor, action, previous/next values where relevant, note, and timestamp. Tickets have no hard-delete operation. Cancellation and archiving are not implemented.

## Important relationships

```mermaid
erDiagram
  ROLE ||--o{ USER : grants
  USER ||--o{ TICKET : requests
  USER o|--o{ TICKET : assigned_to
  TICKET_CATEGORY ||--o{ TICKET : classifies
  TICKET_PRIORITY ||--o{ TICKET : prioritizes
  TICKET_STATUS ||--o{ TICKET : tracks
  ASSET o|--o{ TICKET : references
  USER o|--o{ ASSET : assigned_to
  TICKET ||--o{ TICKET_COMMENT : has
  USER ||--o{ TICKET_COMMENT : writes
  TICKET ||--o{ TICKET_HISTORY : records
  USER o|--o{ TICKET_HISTORY : acts
```

User and ticket references are kept for history. Accounts are deactivated instead of deleted. Categories are deactivated instead of deleted. Asset deletion is allowed only if no ticket references the asset.
