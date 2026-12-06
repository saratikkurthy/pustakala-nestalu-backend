# Pustakala Nestalu — Backend

Spring Boot backend for **Pustakala Nestalu**, a book-request website.
The admin (Babu) creates login IDs with default passwords; users log in,
change their password, and submit book requests. The admin sees all
requests in the order they were created, updates pages delivered, and
marks each request In Progress / Rejected / Completed. Users see only
their own requests.

- Java 17, Spring Boot 3.2.5, Spring Security + JWT (stateless)
- PostgreSQL (Hibernate `ddl-auto=update`)
- Deployed on Render (Docker, free tier) — see `Dockerfile`

## Run locally

You need JDK 17, Maven, and a PostgreSQL database.

```bash
# 1. Create a local database
createdb bookrequest

# 2. Run (defaults point at localhost:5432/bookrequest, postgres/postgres)
mvn spring-boot:run
```

On first startup, if no admin exists, one is created from the
`ADMIN_*` env vars below (default login `admin` / `admin123` — you will
be asked to change the password at first login).

## Environment variables

| Variable | Default | Purpose |
|---|---|---|
| `PORT` | `8080` | HTTP port (Render sets this) |
| `DB_URL` | `jdbc:postgresql://localhost:5432/bookrequest` | JDBC URL |
| `DB_USERNAME` | `postgres` | Database user |
| `DB_PASSWORD` | `postgres` | Database password |
| `JWT_SECRET` | dev-only placeholder | JWT signing secret — **set a long random value in production** |
| `JWT_EXPIRATION_MS` | `86400000` (24 h) | Token lifetime |
| `ADMIN_LOGIN_ID` | `admin` | First admin's login ID (seed only) |
| `ADMIN_PASSWORD` | `admin123` | First admin's password (seed only) |
| `ADMIN_NAME` | `Admin` | First admin's display name (seed only) |
| `ADMIN_EMAIL` | `admin@example.com` | First admin's email (seed only) |

## API summary

All errors return `{"error": "..."}` with a proper HTTP status
(400 validation, 401 bad credentials, 403 disabled/forbidden,
404 not found, 409 duplicate login ID).

### Auth
| Method & path | Auth | Body → Response |
|---|---|---|
| `POST /api/auth/login` | public | `{loginId, password}` → `{token, loginId, role, displayName, email, mustChangePassword}` |
| `POST /api/auth/change-password` | Bearer | `{currentPassword, newPassword}` → 204 |

### Admin (role `ADMIN` only)
| Method & path | Body → Response |
|---|---|
| `POST /api/admin/users` | `{loginId, displayName, email, defaultPassword}` → 201 user (must change password at first login) |
| `GET /api/admin/users` | → list of users (never includes password hashes) |
| `PATCH /api/admin/users/{id}/enabled` | `{enabled}` → updated user |
| `POST /api/admin/users/{id}/reset-password` | `{newPassword}` → updated user (must change password at next login) |
| `GET /api/admin/requests` | → all requests, oldest first, with requester loginId/name/email |
| `PATCH /api/admin/requests/{id}/status` | `{status}` (`NEW`/`IN_PROGRESS`/`REJECTED`/`COMPLETED`) → updated request; `COMPLETED` stamps `completedDate`, leaving `COMPLETED` clears it |
| `PATCH /api/admin/requests/{id}/pages-delivered` | `{pagesDelivered}` → updated request (must be 0..pagesRequested when pagesRequested is set) |

### User (any logged-in role)
| Method & path | Body → Response |
|---|---|
| `POST /api/requests` | `{personName, email, bookTitle, pagesRequested?, bookLink?, notes?}` → 201 request (status `NEW`) |
| `GET /api/requests/mine` | → caller's own requests, newest first |

## Tests

```bash
mvn test
```

JUnit 5 + Mockito unit tests for the services (user creation/reset/
enable, login + disabled-account handling, request status transitions
including completed-date set/clear, pages-delivered bounds, own-requests
isolation). No database needed — repositories are mocked.

## Deploy (Render)

1. Create a PostgreSQL database on Render (free tier) and copy its
   **Internal Database URL**; convert it to JDBC form:
   `jdbc:postgresql://<host>:<port>/<db>` and set `DB_URL`,
   `DB_USERNAME`, `DB_PASSWORD`.
2. Create a Web Service from this repo with **Language: Docker** and
   **Root Directory: blank** (the `Dockerfile` is at the repo root).
3. Set env vars: `JWT_SECRET` (long random string), `ADMIN_LOGIN_ID`,
   `ADMIN_PASSWORD`, `ADMIN_NAME`, `ADMIN_EMAIL`.
4. After the first deploy, log in as the seeded admin and change the
   password immediately.

CI (`.github/workflows/ci.yml`) runs `mvn test package` on every push.
