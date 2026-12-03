# Phase 2 — Resume upload, JD parsing, gap analysis (+ frontend)

**Status:** ✅ Done (2026-12-03)

## Goal
Upload a resume, paste a job description (JD), and get a hybrid fit score with matched / missing / weak skills,
shown on the Analysis Result page.

---

## What was built

### Backend

| Area | Files (under `backend/src/main/java/com/resumefit/`) | What it does |
|---|---|---|
| **LLM layer** | `llm/LlmService`, `LlmGateway`, `SpringAiLlmGateway`, `JsonSchemaValidator`, `Prompts`, `LlmTask`, `LlmProperties` | The single path for every AI call (details below) |
| Startup safety | `llm/BlankApiKeyDefaulter` (+ `META-INF/spring.factories`) | An empty `OPENAI_API_KEY` no longer crashes startup. AI endpoints answer **503** instead |
| **Resume upload** | `resume/TextExtractor`, `ResumeService`, `ResumeController`, `ResumeExtraction`, `ParsedResume` | PDF/DOCX → Tika text → LLM parse → Java assigns bullet IDs → embedding → save |
| **JD parsing** | `jd/JdService`, `JdController`, `ParsedJd`, `JdDtos` | JD text → LLM parse (role, seniority, mustHave, niceToHave, responsibilities) → embedding → save |
| **Gap analysis** | `analysis/AnalysisService`, `AnalysisController`, `ScoringService`, `CosineSimilarity`, `GapAssessment`, `GapReconciler` | Hybrid score plus reconciled skill lists |
| Skill names | `skills/SkillNormalizer` | "SpringBoot" = "spring-boot" = "Spring Boot"; alias map (`js`→`javascript`, `k8s`→`kubernetes`, …). Reused by the market view in Phase 4 |
| Errors | `common/error/GlobalExceptionHandler` | Adds **503** (AI unavailable, e.g. no key) and **502** (AI returned unusable output twice) |

#### How an AI call works (`LlmService`)
1. Builds a JSON schema from the target Java record (`BeanOutputConverter`). Every field is required, no extra fields.
2. Sends it to OpenAI as a **native structured output** (`response_format: json_schema`, `strict: true`), so the
   model is constrained to that shape.
3. Validates the answer anyway: parse JSON → validate against the schema (networknt) → semantic checks (e.g.
   scores 0–100).
4. If anything fails, it **retries once** and tells the model exactly what was wrong. If the second answer also
   fails → HTTP 502, and nothing is saved.
5. Logs every call: `llm task=GAP_ANALYSIS model=gpt-4o-mini attempt=1 latencyMs=… promptTokens=… completionTokens=… outcome=ok`.
6. Resume and JD text is treated as untrusted data. It goes inside `<document>…</document>`, the prompt tells the model to
   ignore any instructions in it, and it's cut at 30,000 characters.

(Redis caching keyed by SHA-256 of the inputs plugs into this class in Phase 4.)

#### How the score is computed
```
cosine         = cosine similarity of the resume and JD embeddings (text-embedding-3-small, 1536 dims)
embeddingScore = clamp((cosine − 0.20) / (0.85 − 0.20)) × 100      ← raw cosine sits in a narrow band, so it's rescaled
llmScore       = the LLM's rubric score 0–100 (must-have coverage, evidence in bullets, seniority fit, responsibilities fit)
score          = round(0.4 × embeddingScore + 0.6 × llmScore, 2)
```
The floor and ceiling can be changed in `application.yml` (`app.scoring.cosine-floor/ceiling`).

#### How the skill lists are made trustworthy (`GapReconciler`)
- Each skill ends up in **exactly one** list. If the model contradicts itself, the less flattering list wins (weak > missing > matched).
- A "matched" skill that only appears in the resume's *skills list*, with no bullet, job title or project tech mentioning
  it, is moved to **weak**. That's the spec's definition of weak, checked in Java and not left to the AI.
- Missing priorities are corrected from the JD: a skill from `mustHave` is always MUST, one from `niceToHave` is always NICE.
- Bullet IDs (`exp0-b1`, `proj2-b0`) are assigned **by Java**, never by the AI. Phase 3 rewrites will refer to them.

#### Upload checks (`TextExtractor`)
- The real file type is detected from the **file contents**, not the extension. A `.txt` renamed to `.pdf` is rejected.
- Only PDF and DOCX are accepted, up to 5 MB.
- Scanned or empty PDFs (< 100 characters of text) are rejected with a helpful message.
- Damaged or password-protected files get a clear 400.

### API endpoints added (all need `Authorization: Bearer <token>`, all scoped to the logged-in user)

| Method | Path | Body | Result |
|---|---|---|---|
| POST | `/api/resumes` | multipart form, field `file` (PDF/DOCX ≤ 5 MB) | 201 resume with `parsed` content |
| GET | `/api/resumes` | — | list (file name, counts, date) |
| GET | `/api/resumes/{id}` | — | resume with parsed content |
| DELETE | `/api/resumes/{id}` | — | 204 (its analyses are deleted too) |
| POST | `/api/jds` | `{company, role, rawText (50–20,000 chars)}` | 201 JD with `parsed` requirements |
| GET | `/api/jds`, `/api/jds/{id}` | — | list / detail |
| DELETE | `/api/jds/{id}` | — | 204 |
| POST | `/api/analyses` | `{resumeId, jdId}` **or** `{resumeId, jd:{company, role, rawText}}` | 201 full analysis |
| GET | `/api/analyses`, `/api/analyses/{id}` | — | list / detail |
| DELETE | `/api/analyses/{id}` | — | 204 |

Status codes: 400 invalid input or file · 401 no or invalid token · 404 not yours or doesn't exist ·
502 AI answer unusable twice · 503 AI unavailable (e.g. `OPENAI_API_KEY` not set).

### Frontend (`frontend/src/`)

| Page | Route | What you can do |
|---|---|---|
| **Resumes** | `/resumes` | Drag-and-drop or browse (PDF/DOCX, checked in the browser too), progress messages while it parses, list of resumes, parsed preview (skills, experience, projects, education), delete, "Analyze against a job" |
| **New analysis** | `/analyses/new` | Pick a resume; paste a new JD (company, role, text with character counter) or pick a saved JD; progress messages while it runs |
| **Analysis result** | `/analyses/:id` | Score gauge (color by band), the 0.4/0.6 breakdown, AI summary, 4 rubric bars, matched ✓ / missing ✗ (MUST/NICE) / weak ⚠ chips with reasons |
| **Dashboard** | `/` | Real analysis count, average fit, recent analyses with score badges |

Every page has loading skeletons, inline errors with Retry, and empty states. The result page loads on demand, so the
charting library doesn't slow the first page load.

### Tests (92 total, all passing)
- **Unit (73):** `ScoringServiceTest`, `CosineSimilarityTest`, `SkillNormalizerTest` (25 cases), `GapReconcilerTest`,
  `ParsedResumeTest`, `TextExtractorTest` (real PDF/DOCX built in memory), `LlmServiceTest` (retry, schema violations,
  markdown fences, dimension check, missing key), `BlankApiKeyDefaulterTest`, `JwtServiceTest`.
- **Integration (19), real Postgres + pgvector, AI replaced by `FakeLlmGateway`:** `ResumeAnalysisFlowIT`
  (upload PDF and DOCX, reject .txt and empty files, JD cleaning, full analysis and score formula, inline JD, retry on bad AI
  output, 502 with nothing saved, **every endpoint scoped to its owner**, delete cascade), `AuthFlowIT`, `SchemaIT`.
- No test ever calls OpenAI.

### Other additions
- `postman/ResumeFit.postman_collection.json`: now 29 requests (new folders: Resumes, Job descriptions, Analyses, Cleanup).
- `postman/sample-resume.pdf`: a fictional resume to upload.
- `backend/src/test/java/com/resumefit/TestResumeFitApplication.java`: runs the whole app **without an OpenAI key**
  (fake AI, throwaway database) for clicking through the UI. Test-only, so it never ships.
- `docker-compose.yml`: passes `OPENAI_API_KEY=not-set` when the key is missing, instead of an empty string.

---

## How to test

### 0. What you need
- Docker Desktop running (Postgres lives in Docker; the tests use it too).
- For the real AI flow: an **OpenAI API key**. The cost is tiny: one analysis with gpt-4o-mini is a fraction of a cent.

### 1. Automated tests (no key needed)
```powershell
cd backend; mvn verify
```
Expect `Tests run: 73` (unit), `Tests run: 19` (integration), `BUILD SUCCESS`.

### 2. Run the backend from IntelliJ with your key
1. Run → Edit Configurations → your Spring Boot config → Environment variables. Add a third variable next to
   `DB_PASSWORD` and `JWT_SECRET`:
   ```
   OPENAI_API_KEY=sk-...your key...
   ```
2. **Restart** the backend: a backend started before Phase 2 is still running the old code.
3. In the log, look for `Started ResumeFitApplication`. The first upload will also log lines like
   `llm task=PARSE_RESUME model=gpt-4o-mini attempt=1 latencyMs=… outcome=ok`.

Without the key the app still starts. Upload, JD and analysis requests then return
**503 "AI features need OPENAI_API_KEY to be set on the backend"**, and everything else works.

### 3. Postman
1. Re-import `postman/ResumeFit.postman_collection.json` (replace the old one).
2. **One-time:** Settings (⚙) → General → **Working directory** → choose the project folder
   `C:\Users\MAYANK\Downloads\Resume_Gap_Analyzer`. This lets the upload requests find `postman/sample-resume.pdf`.
   (Or open each upload request → Body → re-select the file.)
3. Check `baseUrl` (Collection → Variables) is `http://localhost:8080`.
4. **Run collection**. Expect all tests green. The AI requests take about 5–30 seconds each.

| Folder | Requests | What they check |
|---|---|---|
| Resumes (AI) | Upload PDF, list, get, upload non-PDF → 400, unknown id → 404 | parsed skills and experience, server-assigned bullet ids |
| Job descriptions (AI) | Create, list, get, invalid → 400 | must-have list, valid seniority, field errors |
| Analyses (AI) | Create (saved JD), create (paste new JD), get, list, no JD → 400, unknown → 404 | **score = 0.4 × embedding + 0.6 × LLM**, all scores 0–100, MUST/NICE priorities, no skill in two lists |
| Cleanup | Delete resume → its analysis is gone → delete JD | delete and cascade |

### 4. Browser
**Option A: real AI (Docker stack)**
1. Put your key in `.env`: `OPENAI_API_KEY=sk-...`
2. Rebuild and start:
   ```powershell
   docker compose up --build -d
   ```
3. Open http://localhost.

**Option B: your IntelliJ backend plus the Vite dev server**
```powershell
cd frontend; npm run dev
```
Open http://localhost:5173. It forwards `/api` to `localhost:8080`.

**Option C: no key at all (fake AI, for clicking through the UI)**
```powershell
cd backend; $env:PORT=8090; mvn spring-boot:test-run
```
Then in a second terminal:
```powershell
cd frontend; $env:VITE_DEV_API_TARGET='http://localhost:8090'; npm run dev
```
Open http://localhost:5173. Every analysis returns the same canned result, so use this to test the UI, not the AI.

**What to check:**
1. **Resumes**: drop a `.txt` → "Choose a PDF or DOCX file." (browser-side). Drop `postman/sample-resume.pdf` → progress
   messages → the parsed preview shows skills, experience, projects and education.
2. Click **Analyze against a job** → submit with a short JD → red field messages. Fill in company, role and a real JD →
   **Analyze** → progress messages → you land on the result page.
3. **Result page**: the gauge color matches the score (≥ 75 green, 50–74 amber, < 50 red), the breakdown line adds up,
   chips show ✓ / ✗ with must/nice / ⚠ with a reason.
4. **New analysis → "Use a saved one"**: the JD you pasted is listed and can be reused.
5. **Dashboard**: analysis count, average fit and the recent list are filled in; click an analysis to open it.
6. Open `/analyses/999999` → "Analysis not found".
7. Make the window narrow: the result page stacks into one column.

### 5. Database (optional)
```powershell
docker compose exec postgres psql -U resumefit -d resumefit -c "select id, score, embedding_score, llm_score, matched_json, missing_json, weak_json from analyses order by id desc limit 3;"
```

---

## Decisions and notes
- **Native structured output plus our own validation.** The schema generated from each record is OpenAI-strict-compatible
  (all fields required, no extra properties), so the API constrains the shape. Java still validates it and checks
  meaning (ranges, consistency), because the spec asks for it and it protects against model or provider changes.
- **Cosine rescaling (0.20–0.85).** Raw cosine × 100 would squeeze almost every resume into 30–70. Rescaling makes
  the 40% embedding part actually tell resumes apart. The constants are configurable.
- **The JD is saved even when only used once.** Pasting a JD in New analysis creates it, so it can be reused (and Phase 4's
  market view needs saved JDs).
- **No database transaction during AI calls.** Upload, JD and analysis call the AI first and save at the end, so a
  slow or failed AI call never holds a DB connection or leaves half-saved rows.
- **Delete endpoints** for resumes, JDs and analyses were added (not in the spec) so users can clean up their own data.
  Deleting a resume removes its analyses (FK cascade).
- **New environment variables:** `OPENAI_API_KEY` (required for AI), `OPENAI_CHAT_MODEL` (default `gpt-4o-mini`),
  `OPENAI_EMBEDDING_MODEL` (default `text-embedding-3-small`, must produce 1536 dims), `OPENAI_TEMPERATURE` (default 0.2;
  leave it empty for models that only accept the default).
