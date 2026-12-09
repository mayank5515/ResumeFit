# Phase 4 — Market view, dashboard, rate limiting, caching

**Status:** ✅ Done (2026-12-07)

## Goal
See which skills the job market (several JDs) asks for versus what your resume covers, get a one-request
dashboard, and protect AI cost with a Redis cache plus a limit of **20 AI requests per hour per user**.

---

## What was built

### Backend (`backend/src/main/java/com/resumefit/`)

| Area | Files | What it does |
|---|---|---|
| **LLM cache** | `llm/LlmCache`, `RedisLlmCache`, `CacheKeys`, `CacheProperties`, `LlmService` | Validated AI answers and embeddings are stored in Redis. The same question again costs **no tokens** and returns in milliseconds |
| **Regenerate** | `LlmService.CacheMode`, `?regenerate=true` on rewrites and proof | "Regenerate" skips the cached answer, asks the AI again and replaces the cache entry |
| **Rate limit** | `ratelimit/AiRateLimited`, `AiRateLimiter` (Bucket4j), `AiRateLimitInterceptor`, `QuotaController`, `config/WebMvcConfig` | 20 AI requests per hour per user on the 5 AI endpoints. Over the limit → **429** with `Retry-After` and a readable message |
| **Market view** | `market/MarketAggregator`, `MarketService`, `MarketController`, `SkillFrequency`, `MarketDtos` | For 3–10 of your saved JDs: how often each skill is asked for, how often as a must-have, and whether your resume covers it. **No AI call**, because it reuses the JDs already parsed |
| **Dashboard** | `dashboard/DashboardService`, `DashboardController` | Counts, average fit, recent analyses / versions / market reports and your AI quota in **one request** |
| Config | `application.yml`, `docker-compose.yml`, `.env.example` | `REDIS_HOST/PORT/PASSWORD`, `AI_REQUESTS_PER_HOUR`, `LLM_CACHE_ENABLED`, `LLM_CACHE_TTL` |

#### How the cache works
- **Key** = SHA-256 of everything that can change the answer: model, task, prompt version, JSON schema,
  system prompt and the actual input (`llm:parse_jd:<hash>`, `emb:<hash>`). Change any of them and the old entry
  is simply never looked up again. Each part is length-prefixed, so `("ab","c")` and `("a","bc")` can't collide.
- **Only validated answers are cached.** On the way out of the cache they're validated again, so an entry from an
  older schema just counts as a miss.
- **TTL 7 days** (configurable). Embeddings are stored as exact base64 bytes, not rounded JSON numbers.
- **Redis down = no cache, not an error.** Reads and writes that fail are logged and treated as misses. The app keeps
  working, just slower and more expensive.
- Every call logs `cache=hit` or `cache=miss` (with tokens on a miss).
- **It works across users:** two people uploading the same resume or pasting the same JD share one AI call.
  Only the AI's answer is shared; every user's data is still stored and scoped separately.

#### How the rate limit works
- One **token bucket per user** (Bucket4j): capacity 20, refilled **gradually** (one every 3 minutes), so you can
  burst up to 20 and then get one back every few minutes.
- Applies to **AI endpoints only**: upload resume, create JD, create analysis, rewrites, proof-of-skill.
  Reading data, versions, downloads, the market view and the dashboard are free.
- **Every attempt counts**, including requests that later fail validation. Otherwise the quota (which protects AI
  spend) could be bypassed by sending files the AI then rejects.
- Each AI response carries `X-RateLimit-Limit` and `X-RateLimit-Remaining`. A 429 also carries `Retry-After` (seconds)
  and a message like *"You've used your 20 AI requests for this hour. Try again in 3 minutes."*
- Buckets live in memory, which is right for one backend instance. With several instances, switch to Bucket4j's
  Redis-backed proxy manager so they share one quota.
- A cache hit still counts as a request: the limit is about requests, not tokens.

#### How the market view works (`MarketAggregator`)
1. Each JD's must-have and nice-to-have skills are normalized (`SkillNormalizer`: "SpringBoot" → "spring boot",
   "k8s" → "kubernetes", "JS" → "javascript"). A skill counts **once per JD**; a must-have mention wins over a nice-to-have one.
2. For every skill: `count` (JDs mentioning it), `frequency` = count ÷ JDs × 100 (one decimal), `mustHaveCount`.
3. **Covered** = in your resume's skills or project tech (normalized), or mentioned in any bullet or job title.
4. Sorted by count, then must-have count, then name. The summary gives "you cover X of the top 10" and your top 5 gaps.
5. Saved in `market_reports` (JD ids, resume id, skill list). A JD deleted later is left out of the list, but its counts stay.

### API endpoints added

| Method | Path | Body | Result |
|---|---|---|---|
| POST | `/api/market-reports` | `{resumeId, jdIds: [3–10 distinct ids]}` | 201 `{totalJds, jds[], skills[{skill, count, frequency, mustHaveCount, covered}], summary{topSkillsCovered, topSkillsTotal, topMissing[]}}` |
| GET | `/api/market-reports`, `/api/market-reports/{id}` | — | list / one report |
| DELETE | `/api/market-reports/{id}` | — | 204 |
| GET | `/api/dashboard` | — | `{counts{resumes, jobDescriptions, analyses, versions, marketReports, averageScore}, recentAnalyses, recentVersions, recentMarketReports, aiQuota}` |
| GET | `/api/quota` | — | `{limit, remaining, secondsUntilNext}` (reading it doesn't use quota) |
| POST | `/api/analyses/{id}/rewrites?regenerate=true`, `/api/analyses/{id}/proof?regenerate=true` | — | as before, but skip the cache |

New errors: **429** over the AI limit · market report: 400 for fewer than 3, more than 10 or duplicate JDs, 404 if any JD or the
resume isn't yours.

### Frontend (`frontend/src/`)

| Where | What changed |
|---|---|
| **Market view** (`/market`) | Pick a resume and 3–10 saved JDs (counter, the button only works at 3–10) → **horizontal bar chart** of the top 15 skills by demand (green = on your resume, red = gap) → "You cover X of the N most-asked skills", biggest gaps, and a full **table** (also the accessible version of the chart). Past reports listed, delete. Loads on demand |
| **Sidebar** | A live **"AI requests left 16 / 20"** meter (amber when low, red at 0 with "next one in N min"). It refreshes after every action and every minute |
| **Dashboard** | One `/api/dashboard` request: 4 tiles (analyses, average fit, saved versions, AI requests left), recent analyses, latest versions, market reports |
| **Result page** | **Regenerate** buttons now really ask the AI again (`regenerate=true`); first-time buttons use the cache |
| Errors | A 429 shows the server's message ("…Try again in 3 minutes") in the same alert as other errors |

The `ComingSoonPage` placeholder is gone: every page in the spec now exists.

### Tests (158 total, all passing)
- **New unit tests:** `MarketAggregatorTest` (normalization across spellings, once per JD, must-have wins, coverage from
  skills, bullets and project tech, rounding, summary), `AiRateLimiterTest` (limit then 429 with ~20 min wait, per-user
  buckets, reading the quota is free, readable messages), `CacheKeysTest` (key changes with each input, no collisions,
  exact vector round trip), 5 new caching tests in `LlmServiceTest` (hit, different input, refresh, invalid answers never
  cached, stale entries ignored, embeddings).
- **New integration tests** (Testcontainers now runs a real **Redis** next to Postgres, flushed before each test):
  `CachingIT` (a second user uploading the same resume and JD makes **zero** AI calls, keys have a TTL; regenerate calls the
  AI and replaces the entry), `RateLimitIT` (own context with a limit of 3: headers count down, rejected input still counts,
  4th → 429 with `Retry-After`, read endpoints unaffected, other users unaffected, no token → 401 not 429),
  `MarketFlowIT` (normalized counts and coverage with **no AI call**, 3–10 and duplicate validation, someone else's JD → 404,
  deleted JD keeps the report readable, dashboard numbers including quota).

### Postman
**59 requests.** New folder **"Market, dashboard and quota"**: two more JDs (and checks the `X-RateLimit-*` headers), the
same JD again (must be served from cache in under 2 s), market report with full checks, 2-JD and duplicate errors, list, get,
dashboard and quota. Cleanup deletes the report.

---

## How to test

### 0. Before testing
- **Restart the IntelliJ backend.** It now needs **Redis** on `localhost:6379`, which `docker compose` already runs
  (`docker compose up -d redis` if only Postgres is up). No new environment variables are required; the defaults are
  `AI_REQUESTS_PER_HOUR=20` and the cache on.
- **Re-import** `postman/ResumeFit.postman_collection.json` (59 requests).
- Docker stack: `docker compose up --build -d` (backend on **8081** for Postman).

### 1. Automated tests (no key needed)
```powershell
cd backend; mvn verify
```
Expect `Tests run: 120` (unit), `Tests run: 38` (integration), `BUILD SUCCESS`. Docker must be running: the tests start
their own Postgres **and** Redis.

### 2. Postman (real AI)
**Run collection** (about 14 AI requests, well under the limit of 20; each run registers a new user).
- *Create JD #2* checks `X-RateLimit-Limit: 20` and a sensible `X-RateLimit-Remaining`.
- *Same JD text again → served from cache* must answer in **under 2 seconds**. The first parse took several.
- *Create market report* checks normalization (lowercase names, no duplicates), sorting, `frequency = count ÷ 3`,
  booleans for `covered`, and the summary.
- *Dashboard* and *AI quota* check counts, recent lists and `limit = 20`.

### 3. Cache: see it in the backend log
1. Upload the same resume twice (Resumes page, or Postman "Upload resume" twice).
2. The first upload logs `llm task=PARSE_RESUME cache=miss … promptTokens=…`; the second logs `llm task=PARSE_RESUME cache=hit`
   and `llm task=EMBED cache=hit`, with no tokens and almost instant.
3. Optional: look inside Redis.
   ```powershell
   docker compose exec redis redis-cli --scan --pattern "llm:*"
   ```
   ```powershell
   docker compose exec redis redis-cli ttl <one of the keys>
   ```
   The TTL should be about 604800 seconds (7 days).

### 4. Rate limit: see a 429
The quickest way is a small limit. In your IntelliJ run configuration add `AI_REQUESTS_PER_HOUR=3`, restart, then:
1. Make 3 AI requests (e.g. create 3 JDs in Postman, or upload 3 times). The sidebar meter goes 2 → 1 → 0 and turns red.
2. The 4th request → **429** "You've used your 3 AI requests for this hour. Try again in 20 minutes." In Postman, check the
   `Retry-After` header. In the UI, the same message appears as an alert and the meter shows "Next one in 20 min".
3. Browsing, downloads, the dashboard and the market view still work.
4. Remove the variable again (back to 20) and restart.

### 5. Browser
`cd frontend; npm run dev` → http://localhost:5173
1. **Sidebar:** "AI requests left 20 / 20". It drops by one after each upload, analysis, rewrite or proof.
2. **Market view:** with at least 3 saved JDs (every JD pasted in New analysis is saved), pick a resume and 3+ JDs →
   **Generate report** (instant). Check that the chart is green and red by coverage, the summary line and the biggest gaps;
   that the table lists every skill with %, (count/total) and must-have count; and that the **AI meter doesn't move**.
3. Try picking 2 JDs: the button stays disabled with "Select 1 more". The list stops at 10.
4. **Analysis result → Regenerate** on rewrites: new wording comes back (a real AI call, the meter drops); the first
   "Rewrite my bullets" on another analysis with identical inputs is instant.
5. **Dashboard:** 4 tiles including AI requests left; the market reports card links into the report.

---

## Decisions and notes
- **Cache inside `LlmService`, below every feature.** Every AI call already goes through it, so caching (and the
  `cache=hit/miss` log) applies everywhere without touching the features. Tests swap Redis for an in-memory map in unit
  tests and use a real Redis in integration tests.
- **Prompt version in the key.** `Prompts.VERSION` is part of the key, so improving a prompt never serves old answers.
  Changing the model (`OPENAI_CHAT_MODEL`) does the same.
- **Bucket4j in memory, per instance.** Simple and fast for one backend. The switch to the Redis-backed version (shared
  quota across instances) is a contained change in `AiRateLimiter`.
- **Gradual refill instead of an hourly reset.** It's friendlier ("one back every 3 minutes" instead of waiting up to an
  hour) and stops a burst at the boundary of two hours from doubling the effective limit.
- **The market view uses no AI.** JDs are parsed once when saved; the report is pure Java over the stored results, so
  it's instant, free and deterministic.
- **The deprecated placeholder page was removed** along with the last "coming soon" route.
