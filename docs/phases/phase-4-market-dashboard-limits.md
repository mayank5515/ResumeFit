# Phase 4 — Market view, dashboard, rate limiting, caching

**Status:** ⬜ Not started

## Goal
See which skills the market (several JDs) demands versus what your resume covers, get a dashboard overview,
and protect cost with a Redis cache plus a 20 req/hour/user limit on LLM endpoints.

## What gets built
| Area | Files |
|------|-------|
| Market | `SkillNormalizer` (pure: lowercase, trim, punctuation, alias map), `MarketService`, `MarketController`, `SkillFrequency` record |
| Dashboard | `DashboardController` / `DashboardService` → one aggregate DTO |
| Caching | Redis config; `LlmCache` used inside `LlmService` (SHA-256 key, TTL) |
| Rate limit | `RateLimitFilter` (Bucket4j, per-user bucket, capacity 20, refill 20/h), `X-RateLimit-Remaining`, 429 with `Retry-After` |
| Frontend | `MarketPage` (JD multi-select 3–10, Recharts horizontal bar chart + table), real `DashboardPage`, quota meter in the sidebar, 429 toast |

## Steps
1. **SkillNormalizer:** `"SpringBoot"`, `"spring-boot"`, `"Spring Boot"` → `"spring boot"`; `"js"` → `"javascript"`,
   `"ts"` → `"typescript"`, `"k8s"` → `"kubernetes"`, `"postgres"` → `"postgresql"`, and so on (alias map in code, easy to extend).
2. **Market report:** for the selected JDs (3–10, all owned by the user) collect `mustHave ∪ niceToHave` → normalize →
   frequency % = JDs containing the skill / total; `covered` = the normalized skill is in the resume's normalized skills.
   Save to `market_reports`. (No LLM call: it reuses the stored parsed JDs.)
3. **Dashboard:** counts, average score, last 5 analyses, last 5 versions, last 3 market reports.
4. **Caching** in `LlmService` (chat + embeddings) and logging of `cache=hit|miss`.
5. **Rate limiting** on LLM routes only; the bucket is keyed by userId (in-memory Bucket4j for a single instance;
   the Redis-backed proxy is noted for multi-instance deployments).
6. **Frontend** pages and quota meter (reads `X-RateLimit-Remaining`).

## API endpoints
| Method | Path | Notes |
|--------|------|-------|
| POST | `/api/market-reports` | `{resumeId, jdIds[3..10]}` |
| GET | `/api/market-reports`, `/api/market-reports/{id}` | |
| GET | `/api/dashboard` | aggregate |

## How to verify
- Run the same analysis twice → the second is fast, and the log shows `cache=hit` with no tokens used.
- The 21st LLM call in an hour → 429 with `Retry-After`; the UI shows a toast.
- A market report over 3 JDs where 2 mention "SpringBoot" and "spring boot" → one bar, "spring boot 67%".

## Notes
_(filled in at the end of the phase)_
