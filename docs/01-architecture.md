# Architecture

## Backend layering
```
controller  →  service  →  repository
   │              │             │
 DTO records   domain logic   Spring Data JPA (always filtered by userId)
 @Valid         LlmService
```
- **Controllers** are thin: validate (`jakarta.validation`), read the current user, call a service, return a DTO.
- **Services** hold the logic and transactions. Pure logic (scoring, skill normalization, diff) sits in
  small, framework-free classes so it's easy to unit test.
- **Repositories** never expose unscoped finders for user data: `findByIdAndUserId`, `findAllByUserIdOrderByCreatedAtDesc`.
- **DTOs** are Java `record`s; MapStruct maps entity ↔ DTO.
- **Errors**: `GlobalExceptionHandler` (`@RestControllerAdvice`) returns one shape:
  ```json
  { "timestamp": "...", "status": 400, "error": "Bad Request",
    "message": "Validation failed", "path": "/api/auth/register",
    "fieldErrors": [{ "field": "email", "message": "must be a well-formed email address" }] }
  ```

## Packages (package-by-feature)
```
com.resumefit
  config/      CORS, Jackson, OpenAPI, Redis, Spring AI beans
  security/    JwtService, JwtAuthFilter, SecurityConfig, CurrentUser
  common/      exceptions, error DTO, GlobalExceptionHandler, JSON helpers
  auth/        AuthController, AuthService, User entity, UserRepository
  resume/      upload, Tika extraction, parsing, embedding
  jd/          JD parsing, embedding
  analysis/    ScoringService (pure), AnalysisService, cosine similarity
  rewrite/     bullet rewriter
  proof/       proof-of-skill
  version/     resume versions + DiffService (pure)
  export/      DOCX (POI) / PDF (PDFBox) download of versions and original resumes
  skills/      SkillNormalizer (pure): canonical skill names + aliases
  llm/         LlmService, prompt templates, JSON schema validation, cache, usage logging
  ratelimit/   Bucket4j per-user quota on @AiRateLimited endpoints (interceptor) + /api/quota
  market/      market view: skill frequency across 3-10 JDs (pure Java, no AI)
  dashboard/   one-request dashboard aggregate
```

## Data model

```mermaid
erDiagram
  users ||--o{ resumes : owns
  users ||--o{ job_descriptions : owns
  users ||--o{ analyses : owns
  users ||--o{ resume_versions : owns
  users ||--o{ market_reports : owns
  resumes ||--o{ analyses : "analysed in"
  job_descriptions ||--o{ analyses : "analysed against"
  resumes ||--o{ resume_versions : "tailored into"
  job_descriptions ||--o{ resume_versions : "for"
  resume_versions ||--o| resume_versions : "parent"
  users { bigint id PK; text email UK; text password_hash; text display_name; timestamptz created_at }
  resumes { bigint id PK; bigint user_id FK; text file_name; text raw_text; jsonb parsed_json; vector embedding; timestamptz created_at }
  job_descriptions { bigint id PK; bigint user_id FK; text company; text role; text raw_text; jsonb parsed_json; vector embedding; timestamptz created_at }
  analyses { bigint id PK; bigint user_id FK; bigint resume_id FK; bigint jd_id FK; numeric score; numeric embedding_score; numeric llm_score; jsonb matched_json; jsonb missing_json; jsonb weak_json; jsonb suggestions_json; timestamptz created_at }
  resume_versions { bigint id PK; bigint user_id FK; bigint resume_id FK; bigint jd_id FK; text label; jsonb content_json; bigint parent_version_id FK; timestamptz created_at }
  market_reports { bigint id PK; bigint user_id FK; bigint resume_id FK; bigint_array jd_ids; jsonb skill_frequency_json; timestamptz created_at }
```
Every table has `created_at` and (except `users`) a `user_id` with an index. Embeddings are `vector(1536)`
(text-embedding-3-small).

### JSON shapes
- `resumes.parsed_json`: `{contact{name,email,phone,location,links[]}, summary, skills[], experience[{company, role, period, bullets[{id, text}]}], projects[{name, bullets[{id,text}], tech[]}], education[]}`.
  `contact`/`summary` are absent on resumes parsed before they existed and are backfilled on first export.
  Bullet IDs (`exp0-b1`, `proj1-b0`) are assigned **in Java** after parsing, so they are stable and never invented by the LLM.
- `job_descriptions.parsed_json`: `{role, seniority, mustHave[], niceToHave[], responsibilities[]}`
- `resume_versions.content_json`: the full parsed resume with accepted rewrites applied (same shape and bullet ids as the original).
- `analyses.suggestions_json`: `{summary, rubric, rewrites[]?, proofOfSkill[]?}`. Rewrites and proof are added when generated.

## LlmService design
One entry point: `<T> T call(LlmTask task, Map<String,Object> vars, Class<T> type)`.
1. Render the prompt template for the task (system rules + user content).
2. Cache key = `SHA-256(model + task + templateVersion + canonical JSON of vars)`, so a prompt change invalidates the cache.
3. Redis `GET` → on a hit, deserialize and return (and log `cache=hit`).
4. On a miss: call the model through `LlmGateway` (Spring AI `ChatModel`) with **native structured output**:
   `response_format: json_schema, strict: true`, using the schema `BeanOutputConverter` generates from the record.
5. Validate the JSON against the schema (networknt) plus semantic checks (e.g. scores 0–100, later: every `sourceBulletId` exists).
   If invalid → **retry once** with the problems appended. If still invalid → `LlmOutputException` (HTTP 502).
   No API key / provider failure → `LlmUnavailableException` (HTTP 503).
6. Cache with a TTL (e.g. 7 days) and log `task, model, latencyMs, promptTokens, completionTokens, cache`.
Embeddings go through `LlmService.embed(text)`, cached the same way.

In tests, the `LlmGateway` (not `LlmService`) is replaced by `FakeLlmGateway`, so the real validation/retry logic
runs against canned answers and no network is used.

## Scoring (hybrid)
```
embeddingScore = clamp((cosine(resumeVec, jdVec) - 0.20) / (0.85 - 0.20), 0, 1) * 100   (floor/ceiling configurable)
llmScore       = LLM rubric 0–100 (must-have coverage, evidence in bullets, seniority fit, responsibilities)
score          = round(0.4 * embeddingScore + 0.6 * llmScore, 1)
```
Why hybrid: embeddings are deterministic and cheap but blind to *what* is missing. The LLM rubric
understands requirements but varies from run to run. Mixing them makes the score stable and explainable.
`weak` = a skill that appears in `skills[]` but no bullet backs it up (checked by the LLM and by a Java keyword cross-check).

## Hallucination controls
- The rewriter only gets the original bullets (with IDs) and the JD. The system prompt forbids new metrics, tools or experience.
- The model returns `{sourceBulletId, rewritten, keywordsAdded[], unsupportedClaims[]}`; `original` is filled in by Java
  from the stored resume, and unknown/missing/duplicate ids trigger the retry.
- Java post-check (`UnsupportedClaimDetector`): any number or known tool/skill in `rewritten` that isn't in `original`
  is **added** to `unsupportedClaims`. The UI shows ⚠, and the user must accept each rewrite explicitly.

## Security
- BCrypt password hashing; stateless JWT (HS256, secret from `JWT_SECRET`, expiry from env).
- `JwtAuthFilter` puts a `UserPrincipal(id, email)` in the security context; the `CurrentUser` helper reads it.
- `userId` is **never** taken from request bodies or params. Another user's resource → 404.
- CORS only for `CORS_ORIGINS`. Upload: MIME sniffed by Tika (PDF/DOCX only), 5 MB limit.
- Rate limit: Bucket4j, 20 tokens/hour/user (gradual refill) on endpoints marked `@AiRateLimited`: upload resume,
  create JD, create analysis, rewrites, proof → 429 with `Retry-After`; `X-RateLimit-Limit/Remaining` on every AI response.

## Configuration (env vars)
| Var | Purpose | Default |
|-----|---------|---------|
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | Postgres | compose values |
| `REDIS_HOST`, `REDIS_PORT` | Redis | `redis`, `6379` |
| `JWT_SECRET` | HS256 key (≥ 32 bytes) | none, required |
| `JWT_EXPIRY_MINUTES` | token lifetime | `1440` |
| `OPENAI_API_KEY` | OpenAI | none, required from Phase 2 |
| `OPENAI_CHAT_MODEL` | chat model | `gpt-4o-mini` |
| `OPENAI_EMBEDDING_MODEL` | embeddings | `text-embedding-3-small` |
| `CORS_ORIGINS` | allowed origins | `http://localhost,http://localhost:5173` |
| `AI_REQUESTS_PER_HOUR` | per-user AI quota | `20` |
| `LLM_CACHE_ENABLED`, `LLM_CACHE_TTL` | Redis cache for AI answers/embeddings | `true`, `7d` |
| `REDIS_PASSWORD` | Redis auth (managed Redis) | empty |
| `VITE_API_BASE_URL` | frontend API base (Vercel) | `/api` |
