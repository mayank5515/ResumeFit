# ResumeFit

**See how well your resume fits a job, why, and how to close the gap honestly.**

ResumeFit compares a resume with a job description and gives a hybrid fit score, the skills you match, miss or can't
prove, bullet rewrites that never invent experience, small projects that would close each gap, tailored resume versions
you can compare and download, and a market view across many job postings.

![CI](https://img.shields.io/badge/CI-GitHub%20Actions-2088FF) ![Java 21](https://img.shields.io/badge/Java-21-orange)
![Spring Boot 3.5](https://img.shields.io/badge/Spring%20Boot-3.5-6DB33F) ![React 19](https://img.shields.io/badge/React-19-61DAFB)

> Live demo: _add your Vercel URL here_ · Demo login: _demo@resumefit.dev / the password you set as `SEED_DEMO_PASSWORD`_

---

## The problem
People send the same resume to very different jobs and can't tell why it doesn't land. Keyword checkers are shallow
("you're missing 'Kafka'"), and AI resume writers happily invent metrics and tools. ResumeFit is built around two ideas:

1. **Explain the fit.** Combine semantic similarity with a rubric, and show exactly which requirements are matched,
   missing (must-have vs nice-to-have) or *listed but never shown in your experience*.
2. **Never lie for you.** Every rewritten bullet is checked in code. Any number or tool that isn't in your original is
   flagged ⚠, and nothing is applied unless you accept it.

## Features
| | |
|---|---|
| **Resume upload** | PDF/DOCX (≤ 5 MB, type detected from the file contents) → text via Apache Tika → structured skills, experience, projects, education, contact and summary |
| **Job descriptions** | Parsed into role, seniority, must-have, nice-to-have and responsibilities |
| **Gap analysis** | Score = **0.4 × embedding similarity + 0.6 × AI rubric**, with matched / missing (MUST/NICE) / weak skills, a summary and 4 rubric bars |
| **Honest bullet rewriter** | Per bullet: original → rewritten, keywords added, **unsupported claims ⚠**; accept/reject each |
| **Proof-of-skill** | One mini project per missing or weak skill, with estimated hours and what it proves |
| **Versions + diff** | Save original + accepted rewrites as a labelled version (or build on another), compare any two side by side |
| **Download** | Any version or the original as **DOCX or PDF** in a clean, ATS-friendly template |
| **Market view** | Pick 3–10 job descriptions → skill demand (normalized: "SpringBoot" = "spring boot") vs your coverage, as a bar chart |
| **Dashboard** | Analyses, average fit, versions, market reports and remaining AI quota in one view |
| **Cost and abuse protection** | Redis cache for identical AI work; **20 AI requests/hour/user** (429 + `Retry-After`) |
| **Security** | BCrypt + JWT, every query scoped to the logged-in user (other users' data → 404), consistent JSON errors |

## Screenshots
> _Placeholder:_ save screenshots as `docs/screenshots/analysis.png`, `rewrites.png`, `versions.png` and `market.png`,
> then uncomment the table below.

<!--
| Analysis result | Rewrites with ⚠ claims | Versions diff | Market view |
|---|---|---|---|
| ![Analysis result](docs/screenshots/analysis.png) | ![Rewrites](docs/screenshots/rewrites.png) | ![Versions diff](docs/screenshots/versions.png) | ![Market view](docs/screenshots/market.png) |
-->

## Architecture

```mermaid
flowchart LR
  U[Browser] --> FE["Frontend<br/>React + Vite + Tailwind<br/>(nginx / Vercel)"]
  FE -- "REST /api · JWT" --> BE

  subgraph BE["Backend · Spring Boot 3 (Java 21)"]
    direction TB
    F["JWT filter → AI rate limit (Bucket4j)"] --> C[Controllers]
    C --> S["Services<br/>scoring · reconciler · claim detector<br/>diff · market · export"]
    S --> L["LlmService<br/>schema · validate · retry · log"]
    S --> R[(Repositories<br/>user-scoped)]
  end

  L <--> RD[("Redis<br/>LLM cache")]
  L --> OAI["OpenAI<br/>gpt-4o-mini · text-embedding-3-small"]
  R --> PG[("PostgreSQL + pgvector<br/>Flyway")]
```

**Life of an analysis:** load resume + JD (scoped to you) → cosine similarity of their embeddings (rescaled to 0–100) →
AI rubric over both parsed documents (JSON-schema output, validated, one retry) → Java reconciles the skill lists →
`0.4 × embedding + 0.6 × rubric` → saved. Identical AI work later comes from Redis.

More detail: [docs/00-overview.md](docs/00-overview.md) · [docs/01-architecture.md](docs/01-architecture.md) ·
[docs/02-ui-design.md](docs/02-ui-design.md) · phase docs in [docs/phases/](docs/phases/).

**Tech:** Java 21, Spring Boot 3.5 (Web, Security, Data JPA, Validation, Actuator), Spring AI 1.1 (OpenAI), Apache Tika,
Apache POI, PDFBox, PostgreSQL 16 + pgvector, Flyway, Redis, Bucket4j, Lombok, MapStruct, JUnit 5, Testcontainers ·
React 19, TypeScript, Vite, Tailwind CSS 4, React Router, TanStack Query, Recharts, react-diff-viewer-continued, Vitest ·
Docker Compose, GitHub Actions, Render, Vercel.

## Run it locally

**Requirements:** Docker Desktop. (For development outside Docker: Java 21+, Maven 3.9+, Node 24.)

```powershell
copy .env.example .env
```
Edit `.env`: set `JWT_SECRET` (32+ random characters; a PowerShell one-liner is in the file), `POSTGRES_PASSWORD`, and
`OPENAI_API_KEY` for the AI features. Optionally set `SEED_DEMO_DATA=true` and `SEED_DEMO_PASSWORD` for a ready-made
demo account.
```powershell
docker compose up --build -d
```
Open **http://localhost** (the API is at `http://localhost/api`, and directly at port `BACKEND_PORT`, default 8080).

Without an OpenAI key the app still runs: everything except upload / JD parsing / analysis / rewrites / proof works,
and those return a clear 503.

### Development mode
```powershell
docker compose up -d postgres redis
```
```powershell
cd backend; mvn spring-boot:run
```
(Set `DB_PASSWORD`, `JWT_SECRET` and `OPENAI_API_KEY` as environment variables, e.g. in your IDE run configuration.)
```powershell
cd frontend; npm install; npm run dev
```
Open http://localhost:5173. The Vite dev server forwards `/api` to `localhost:8080`.

**No API key? Try the UI with a fake AI:** `cd backend; mvn spring-boot:test-run` starts the app with a throwaway
database and Redis and canned AI answers (test code only, never shipped).

### Tests
```powershell
cd backend; mvn verify
```
```powershell
cd frontend; npm test
```
Backend: 122 unit + 41 integration tests (Testcontainers runs pgvector Postgres and Redis; the AI is faked, so no key
and no cost). Frontend: 15 Vitest unit tests. A Postman collection with 59 requests is in
[postman/](postman/ResumeFit.postman_collection.json).

## Environment variables
| Variable | Purpose | Default |
|---|---|---|
| `JWT_SECRET` | HS256 signing key, **32+ bytes**. The app refuses to start without it | — |
| `OPENAI_API_KEY` | AI features (without it they answer 503) | — |
| `OPENAI_CHAT_MODEL` / `OPENAI_EMBEDDING_MODEL` | Models (the embedding must have 1536 dimensions) | `gpt-4o-mini` / `text-embedding-3-small` |
| `OPENAI_TEMPERATURE` | Leave empty for models that only accept the default | `0.2` |
| `DB_URL` **or** `DB_HOST` + `DB_PORT` + `DB_NAME` **or** `DATABASE_URL` (`postgresql://user:pass@host:port/db`, as Render provides) | PostgreSQL (with pgvector) | `localhost:5432/resumefit` |
| `DB_USER` / `DB_PASSWORD` | Database login | `resumefit` / `resumefit` |
| `POSTGRES_DB` / `POSTGRES_USER` / `POSTGRES_PASSWORD` | Database created by docker compose | `resumefit` |
| `REDIS_HOST` / `REDIS_PORT` / `REDIS_PASSWORD` **or** `REDIS_URL` (`redis://host:port`) | Redis for the AI cache | `localhost` / `6379` / — |
| `AI_REQUESTS_PER_HOUR` | Per-user AI quota | `20` |
| `LLM_CACHE_ENABLED` / `LLM_CACHE_TTL` | AI answer cache | `true` / `7d` |
| `CORS_ORIGINS` | Origins allowed to call the API directly (your frontend URL) | `http://localhost,http://localhost:5173` |
| `SEED_DEMO_DATA` / `SEED_DEMO_EMAIL` / `SEED_DEMO_PASSWORD` | Create the demo account on startup (idempotent, no AI needed) | `false` / `demo@resumefit.dev` / — |
| `JWT_EXPIRY_MINUTES` | Token lifetime | `1440` |
| `PORT` | HTTP port (set by Render) | `8080` |
| `VITE_API_BASE_URL` | **Frontend build:** API base URL | `/api` |
| `FRONTEND_PORT` / `BACKEND_PORT` / `POSTGRES_PORT` / `REDIS_PORT` | Host ports for docker compose | `80` / `8080` / `5432` / `6379` |

Secrets only ever live in `.env` (git-ignored), your IDE or the hosting dashboard, never in the repo.

## Deploy: Render (backend, database, Redis) + Vercel (frontend)

### 1. Backend on Render
1. Push the repo to GitHub.
2. Render dashboard → **New → Blueprint** → select the repo. [`render.yaml`](render.yaml) creates:
   - `resumefit-api`: the backend as a Docker web service, health check `/actuator/health/readiness`;
   - `resumefit-db`: PostgreSQL (Flyway creates the pgvector extension and all tables on first start);
   - `resumefit-cache`: Key Value (Redis) for the AI cache;
   - all connection details wired in automatically, plus a generated `JWT_SECRET`.
3. When asked, enter **`OPENAI_API_KEY`** and **`CORS_ORIGINS`**. For now use a placeholder like `https://example.com`;
   you'll set the real Vercel URL in step 3.
4. Wait for the deploy, then open `https://<your-service>.onrender.com/actuator/health`; it should show `{"status":"UP"…}`.
5. *(Optional demo account)* In the service's **Environment**, set `SEED_DEMO_DATA=true` and `SEED_DEMO_PASSWORD`, deploy
   once, then set `SEED_DEMO_DATA=false` again.

Free-plan notes: the service sleeps after ~15 minutes idle (the first request then takes about a minute), and the free
database expires after 30 days. Switch the plans in `render.yaml` for anything long-lived.

### 2. Frontend on Vercel
1. Vercel → **Add New → Project** → import the repo → set **Root Directory** to `frontend`
   (the framework is detected as Vite; [`frontend/vercel.json`](frontend/vercel.json) adds SPA routing and caching headers).
2. Add the environment variable **`VITE_API_BASE_URL`** = `https://<your-service>.onrender.com/api`.
3. Deploy, and note the URL (e.g. `https://resumefit.vercel.app`).

### 3. Connect them
In Render → `resumefit-api` → Environment, set **`CORS_ORIGINS`** to your Vercel URL exactly (no trailing slash; separate
several with commas) and save. It redeploys. Open the Vercel URL, register, upload a resume. Done.

## Design decisions
**Why hybrid scoring?** Embedding similarity is cheap, deterministic and good at "same field and vocabulary", but it
can't say *what* is missing. An AI rubric understands requirements and evidence, but varies a little between runs. The
score is `0.4 × embedding + 0.6 × rubric`: the rubric drives it (it knows a must-have is missing), and the embedding keeps
it stable. Raw cosine between professional documents sits in a narrow band (~0.2–0.85), so it's rescaled to 0–100 first,
otherwise the 40% would barely move.

**How hallucinations are prevented.**
- *Structure:* every AI call goes through one `LlmService` that requests a strict JSON schema (generated from a Java
  record), validates the answer against that schema plus semantic rules (score ranges, every bullet ID exists, one
  rewrite per bullet), and retries once with the exact problems listed; otherwise 502 and nothing is saved.
- *Untrusted input:* resume and JD text is wrapped as data, and the prompt tells the model to ignore instructions inside it.
- *Rewrites:* the model never returns the "original"; Java takes it from the stored resume. Then
  `UnsupportedClaimDetector` flags every number and every known tool in the rewrite that isn't in the original
  ("40%", "Kafka"), on top of what the model admits. Nothing reaches a saved version unless you accept it.
- *Skill lists:* Java reconciles the AI's matched / missing / weak lists. A skill only in your skills section, with no
  bullet using it, is "weak" by rule, not by the AI's opinion; must-have vs nice-to-have comes from the JD.

**Caching.** Validated AI answers and embeddings go to Redis under a SHA-256 of model + task + prompt version + schema
+ input, so the same question costs nothing the second time, and any prompt or model change invalidates old entries
automatically. Entries are validated again when read; Redis being down just means no cache. "Regenerate" bypasses it.

**Rate limiting.** One Bucket4j token bucket per user (20/hour, refilled gradually) on the AI endpoints only. Every
attempt counts, so the quota that protects AI spend can't be dodged with rejected uploads. In-memory buckets suit a single
instance; Bucket4j's Redis backend is the drop-in for several.

**Data isolation.** Entities store `userId`; repositories only expose `…ByIdAndUserId` lookups, and the user ID always
comes from the verified JWT. Asking for someone else's resource returns 404, which doesn't reveal that it exists.

**Market view without AI.** JDs are parsed once when saved; the market report is pure Java over stored results:
instant, free and deterministic.

## Project structure
```
backend/    Spring Boot API (package-by-feature: auth, resume, jd, analysis, rewrite, proof, version, export, market, ...)
frontend/   React app (pages, components, api clients)
docs/       overview, architecture, UI design + mockups, one doc per phase (what was built and how to test it)
postman/    API collection + sample resume
.github/    CI: backend tests, frontend lint/test/build, Docker image builds
render.yaml Render blueprint · frontend/vercel.json Vercel config · docker-compose.yml local stack
```
