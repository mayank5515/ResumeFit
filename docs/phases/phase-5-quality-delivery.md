# Phase 5 — Tests, seed data, CI, README, deployment

**Status:** ⬜ Not started

## Goal
Make the project trustworthy and shippable: automated tests, a demo account, CI on every push, and clear docs to deploy it.

## What gets built
| Area | Files |
|------|-------|
| Unit tests | `ScoringServiceTest`, `CosineSimilarityTest`, `SkillNormalizerTest`, `DiffServiceTest`, `UnsupportedClaimDetectorTest` |
| Integration tests | `AbstractIntegrationTest` (Testcontainers `pgvector/pgvector:pg16` + Redis), `AuthFlowIT`, `ResumeAnalysisIT`, `UserScopingIT`, `RateLimitIT`; LLM mocked with `StubLlmService` + JSON fixtures |
| Seed | `SeedDataRunner` (profile `seed`) or `scripts/seed.sql` + sample resume + 3 sample JDs under `backend/src/main/resources/seed/` |
| CI | `.github/workflows/ci.yml`: backend `mvn verify` (Docker available on ubuntu runners), frontend `npm ci && npm run lint && npm run build` |
| Docs | `README.md` (problem, features, Mermaid architecture, screenshots placeholder, setup, env vars, deploy, design decisions) |
| Deploy | `render.yaml` (backend + Postgres + Redis), `frontend/vercel.json` (SPA rewrites), production `application-prod.yml` |

## Steps
1. Unit tests for the pure classes (edge cases: zero vectors, score clamping, alias chains, empty diffs).
2. Integration tests: the full HTTP flow with MockMvc against real Postgres/Redis containers; user A can't read user B's data (404).
3. Seed: demo user `demo@resumefit.dev` (password from env `SEED_DEMO_PASSWORD`), 1 resume with pre-parsed JSON
   and embeddings from fixtures (no OpenAI needed), 3 JDs.
4. CI workflow with caching for Maven and npm.
5. README plus the deployment guide: Render (Docker web service, managed Postgres with pgvector, Key Value/Redis,
   env vars) and Vercel (root `frontend`, `VITE_API_BASE_URL`, CORS origin set on the backend).

## How to verify
- `mvn verify` green locally and in GitHub Actions; no network calls to OpenAI in tests.
- A fresh `docker compose up` with `SPRING_PROFILES_ACTIVE=seed` → log in as the demo user → the dashboard already shows data.

## Notes
_(filled in at the end of the phase)_
