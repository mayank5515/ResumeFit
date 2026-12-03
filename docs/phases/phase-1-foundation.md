# Phase 1 — Foundation: scaffolding, docker-compose, schema, auth

**Status:** ✅ Done (2026-12-03)

## Goal
A running skeleton: `docker compose up` starts Postgres (pgvector), Redis, the backend and the frontend.
The full database schema exists, and a user can register, log in and see a protected app shell.

## What gets built
| Area | Files |
|------|-------|
| Backend project | `backend/pom.xml`, `ResumeFitApplication.java`, `application.yml`, `application-test.yml` |
| Schema | `db/migration/V1__init.sql` (pgvector extension + 7 tables) |
| Entities | `UserOwnedEntity` (base: id, user_id, created_at), `User`, `Resume`, `JobDescription`, `Analysis`, `ResumeVersion`, `MarketReport` + user-scoped repositories |
| Security | `SecurityConfig`, `JwtService`, `JwtAuthFilter`, `UserPrincipal`, `CurrentUser`, `RestAuthEntryPoint` |
| Auth | `AuthController`, `AuthService`, records `RegisterRequest`, `LoginRequest`, `AuthResponse`, `UserDto` |
| Errors | `GlobalExceptionHandler`, `ApiError`, `ApiErrorWriter` (for filters), `NotFoundException`, `ConflictException`, `BadRequestException` |
| Tests | `JwtServiceTest` (unit), `AuthFlowIT`, `SchemaIT` (Testcontainers `pgvector/pgvector:pg16`) |
| Frontend | Vite + TS + Tailwind v4, `api/client.ts` (fetch + `ApiError`), `auth/AuthContext.tsx`, `RouteGuards.tsx`, `AppShell` (sidebar + mobile drawer), `LoginPage`, `RegisterPage`, `DashboardPage`, `ComingSoonPage` placeholders, shared `Button`/`TextField`/`Alert`/`EmptyState` |
| Infra | `docker-compose.yml`, `backend/Dockerfile`, `frontend/Dockerfile`, `frontend/nginx.conf`, `.env.example`, `.gitignore` |

## Steps
1. **Backend scaffold:** Spring Boot 3.x, Java 21, Maven. Dependencies: web, data-jpa, security, validation, actuator,
   flyway-core + flyway-database-postgresql, postgresql, jjwt, lombok, mapstruct, hibernate-vector,
   test, testcontainers-postgresql.
2. **Config:** `application.yml` reads every secret from env vars (see `01-architecture.md` → Configuration).
3. **Flyway V1:** `CREATE EXTENSION IF NOT EXISTS vector;` then `users`, `resumes`, `job_descriptions`, `analyses`,
   `resume_versions`, `market_reports`, with FKs (`ON DELETE CASCADE` from users), `user_id` indexes and `created_at`.
4. **Entities and repositories:** jsonb → `@Type(JsonType.class)`, vector → `float[]` through a small custom Hibernate type
   (used in Phase 2). Repositories expose only user-scoped finders.
5. **Security:** BCrypt encoder; `JwtService` (issue/verify, HS256); a stateless filter chain allowing
   `/api/auth/**` and `/actuator/health`, with everything else authenticated; 401 returns JSON via the entry point; CORS from env.
6. **Auth endpoints and error handler**, including duplicate email → 409 and bad credentials → 401.
7. **Frontend:** Vite React-TS, Tailwind, React Router, TanStack Query. A fetch client adds `Authorization: Bearer`
   and turns non-2xx into `ApiError`. `AuthContext` stores the token in localStorage and loads `/me` on boot.
   Routes: `/login`, `/register`, and a protected `AppShell` with Dashboard / Resumes / New analysis / Versions / Market placeholders.
8. **Docker:** multi-stage Dockerfiles (Maven → JRE 21; Node → nginx). nginx serves the SPA and proxies `/api` → `backend:8080`.
   Compose: Postgres with a healthcheck, `depends_on: condition: service_healthy`, env from `.env`.
9. Update this doc's status and summarize.

## API endpoints
| Method | Path | Body | Response |
|--------|------|------|----------|
| POST | `/api/auth/register` | `{email, password(≥8), displayName}` | 201 `{token, user}` |
| POST | `/api/auth/login` | `{email, password}` | 200 `{token, user}` |
| GET | `/api/auth/me` | — (Bearer) | 200 `{id, email, displayName}` |

## How to verify
```powershell
copy .env.example .env   # then set JWT_SECRET
docker compose up --build
```
- Backend log shows `Successfully applied 1 migration ... v1`.
- Register: `POST http://localhost/api/auth/register` → 201 with a token. Calling `/api/auth/me` without a token → 401 JSON.
- Invalid email → 400 with `fieldErrors`.
- UI: http://localhost → register → dashboard shell; a refresh keeps you logged in; logout returns to `/login`.
- `cd backend; mvn verify` runs unit tests (`*Test`, Surefire) and integration tests (`*IT`, Failsafe). Docker must be running.

## Notes
- Spring AI, Tika, Redis client and Bucket4j are **not** added yet, so Phase 1 runs without an OpenAI key.

### What was verified
- `mvn verify`: 12 tests green (5 unit, 7 integration). `SchemaIT` round-trips jsonb, `vector(1536)` and `bigint[]`,
  and checks that another user's id finds nothing. Hibernate `ddl-auto: validate` passes against the Flyway schema.
- `docker compose up --build`: all 4 containers healthy, Flyway applied V1, 7 tables created.
- curl through nginx (:80): register 201 → `/me` 200; no token 401; invalid body 400 with 3 fieldErrors;
  duplicate email (different case) 409; wrong password 401; SPA deep link `/analyses/new` serves index.html.
- Browser: client-side validation, register → dashboard, a deep link survives a refresh, logout clears the token,
  protected routes redirect to `/login`, wrong-password alert, login on mobile, drawer opens and closes with Escape.

### Decisions made during the build
- **Spring Boot 3.5.16** (latest 3.x; 4.x exists but the spec says Boot 3), Java release 21. Builds fine on newer local JDKs.
- **jsonb and vector use Hibernate's own types** (`@JdbcTypeCode(SqlTypes.JSON)`, `SqlTypes.VECTOR` via `hibernate-vector`)
  instead of hypersistence-utils, so there's one less dependency.
- **Entities hold `userId` as a column, not a `@ManyToOne`**, which keeps "WHERE user_id = ?" explicit in every repository.
  Repositories expose only `...AndUserId` finders.
- Emails are stored lower-cased, plus a unique index on `lower(email)`. Login does a dummy BCrypt check for unknown
  emails so response time doesn't reveal which emails exist.
- Passwords are limited to 8–72 characters (BCrypt ignores bytes after 72, so longer ones are rejected rather than silently cut).
- `market_reports` got an extra nullable `resume_id` (which resume coverage was computed against) and a CHECK for 3–10 JDs.
- `analyses` scores have CHECK 0–100.
- Frontend: **TypeScript 6.0**, not 7, because typescript-eslint supports `<6.1`. The JWT is kept in localStorage along with its
  expiry; a 401 on any authenticated call signs the user out everywhere.
- The JWT secret is required: the app refuses to start if `JWT_SECRET` is missing or shorter than 32 bytes.
- Every host port can be overridden in `.env` (e.g. `BACKEND_PORT=8081` if 8080 is taken).
