# ResumeFit — Overview

## Problem
Job seekers send the same resume to very different job descriptions (JDs) and can't tell
*why* it doesn't fit. Keyword-matching tools are shallow, and "AI resume writers" invent
experience. ResumeFit measures the gap between a resume and a JD, explains it, suggests
**honest** rewrites (with no invented metrics, tools or experience) and keeps track of tailored versions.

## Features (by phase)
| # | Feature | Phase |
|---|---------|-------|
| 1 | Register / login (BCrypt + JWT), every query user-scoped | 1 |
| 2 | Resume upload (PDF/DOCX ≤ 5 MB) → Tika text → LLM-parsed structure + embedding | 2 |
| 3 | JD input → LLM-parsed requirements + embedding | 2 |
| 4 | Gap analysis: hybrid score + matched / missing / weak skills | 2 |
| 5 | Bullet rewriter with `unsupportedClaims` ⚠ | 3 |
| 6 | Proof-of-skill mini projects | 3 |
| 7 | Resume version history + side-by-side diff | 3 |
| 8 | Multi-JD market view (skill frequency vs. coverage) | 4 |
| 9 | Dashboard | 4 |
| 10 | Rate limit LLM endpoints: 20 req/hour/user, plus Redis caching | 4 |
| — | Tests, seed data, CI, README, deployment | 5 |

## Components and how they connect

```mermaid
flowchart TB
  B[Browser] --> FE["frontend<br/>React + Vite (nginx :80)"]
  FE -- "REST /api + Bearer JWT" --> BE["backend<br/>Spring Boot 3 (:8080)"]
  BE -- "JPA / Flyway" --> PG[("postgres + pgvector<br/>:5432")]
  BE -- "cache" --> RD[("redis<br/>:6379")]
  BE -- "Spring AI (HTTPS)" --> OAI["OpenAI API<br/>gpt-4o-mini, text-embedding-3-small"]
```

| Component | Responsibility | Talks to |
|-----------|----------------|----------|
| **frontend** | Pages, forms, charts, diff view. Stores the JWT, sends it on every call. | backend only (`/api`, proxied by nginx in Docker and by Vite in dev) |
| **backend** | Auth, validation, business logic, scoring, LLM orchestration, persistence | postgres, redis, OpenAI |
| **postgres + pgvector** | All data, including JSONB parsed documents and `vector(1536)` embeddings | — |
| **redis** | Cache of LLM responses keyed by SHA-256 of inputs (rate-limit buckets can live here too) | — |
| **OpenAI** | Chat completions (structured JSON) and embeddings | — |

**Key rule:** the browser never talks to OpenAI or the DB. The OpenAI key exists only in
the backend's environment.

## Life of a request (LLM endpoint, e.g. "run analysis")

```mermaid
sequenceDiagram
  participant UI as React
  participant F as JwtAuthFilter
  participant R as RateLimitFilter
  participant C as AnalysisController
  participant S as AnalysisService
  participant L as LlmService
  participant Redis
  participant AI as OpenAI
  participant DB as Postgres
  UI->>F: POST /api/analyses {resumeId, jdId}
  F->>R: userId from JWT
  R->>C: token left in bucket? (else 429)
  C->>S: validated DTO + userId
  S->>DB: load resume & JD (WHERE user_id = ?)
  S->>S: cosine(resume.embedding, jd.embedding) → 0–100
  S->>L: rubric prompt
  L->>Redis: GET sha256(model+prompt+inputs)
  alt cache miss
    L->>AI: chat completion (JSON schema)
    L->>L: validate → retry once if invalid
    L->>Redis: SET
  end
  L-->>S: GapResult record
  S->>DB: INSERT analyses (score = 0.4·emb + 0.6·llm)
  S-->>UI: AnalysisResponse
```

## Repository layout
```
Resume_Gap_Analyzer/
  backend/          Spring Boot (package com.resumefit, package-by-feature)
  frontend/         React + Vite + TS
  docs/             you are here
  docker-compose.yml
  .env.example
  .github/workflows/ci.yml   (Phase 5)
  README.md                  (Phase 5)
```

## Doc map
- [01-architecture.md](01-architecture.md): backend layers, data model, LLM design, scoring, security
- [02-ui-design.md](02-ui-design.md): design system and every page; [ui/mockups.html](ui/mockups.html) to view in a browser
- [phases/](phases/): one doc per phase with steps, endpoints, verification and status
