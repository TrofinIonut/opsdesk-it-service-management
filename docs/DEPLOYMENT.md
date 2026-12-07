# Deployment and data protection notes

## Production configuration

Do not use the development Compose defaults in a deployment. Run the backend with the `prod` Spring profile and supply database values and the allowed browser origins from a protected environment or secret store. An example variable set is in [production.env.example](production.env.example); it contains placeholders, not working credentials.

The production profile:

- Requires `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, and `SPRING_DATASOURCE_PASSWORD` with no fallback values.
- Requires an explicit `APP_ALLOWED_ORIGINS` list. Use only the exact HTTPS frontend origin(s).
- Forces secure servlet and CSRF cookies and uses a 30-minute default inactivity timeout.
- Disables Swagger UI and OpenAPI endpoints and hides actuator health details.
- Does not start development demo account or demo ticket seeders.

TLS termination, proxy routing, firewall rules, database TLS, persistent logs, and host-level secret delivery are responsibilities of the deployment environment. Forward `X-Forwarded-Proto` and `X-Forwarded-For` when TLS terminates at a trusted reverse proxy. Restrict PostgreSQL to the application network and approved administrative connections.

### First administrator

For a new database, set `OPSDESK_BOOTSTRAP_ADMIN=true` plus a unique email, display name, and strong password in the protected environment for the first start. The bootstrap creates an account only when no active administrator exists; it never changes an existing account. Remove the bootstrap password and email variables and set the flag back to `false` after the first successful startup. If the bootstrap email already belongs to an account, startup fails safely instead of changing its role.

### Session scaling

OpsDesk currently stores servlet sessions in the application process. Run one backend instance unless a shared Spring Session store and its configuration have been added. Do not enable multiple API replicas with independent in-memory sessions and expect sign-in to persist across them.

## Database backups

The development Compose stack uses the named `opsdesk-postgres-data` volume. A normal stop does not delete it. For local backup, use PostgreSQL tools against the running `postgres` service and store the dump outside the repository:

```powershell
docker compose exec -T postgres pg_dump -U opsdesk -d opsdesk > .\opsdesk-backup.sql
```

Protect the backup as sensitive data. Test restoration into a separate database or isolated environment before relying on it. Do not restore over a live database as a routine verification step, and do not use `docker compose down -v` to stop the development stack.

Production backup frequency, encryption, off-site retention, restore time objectives, and restore drills must be chosen by the operator. They are not configured by this repository.
