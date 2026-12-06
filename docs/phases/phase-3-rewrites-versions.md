# Phase 3 — Bullet rewriter, proof-of-skill, versions + diff

**Status:** ✅ Done (2026-12-05)

## Goal
Turn an analysis into action: honest bullet rewrites that you accept or reject, small projects that close your gaps,
and saved tailored versions of your resume that you can compare side by side.

---

## What was built

### Backend (`backend/src/main/java/com/resumefit/`)

| Area | Files | What it does |
|---|---|---|
| **Bullet rewriter** | `rewrite/RewriteService`, `RewriteController`, `RewriteBatch`, `BulletRewrite`, `UnsupportedClaimDetector` | Rewrites the resume's bullets for the analysis' JD and flags anything not in the original |
| **Proof-of-skill** | `proof/ProofService`, `ProofController`, `ProofBatch`, `ProofOfSkill` | One small project per missing or weak skill: what to build, hours, what it proves |
| **Versions** | `version/VersionService`, `VersionController`, `VersionContent`, `DiffService`, `VersionDtos` | Save a tailored copy (original + accepted rewrites), list them, compare any two |
| Storage | `analysis/AnalysisDtos.Insights`, `AnalysisService.updateInsights` | Rewrites and proof are saved in `analyses.suggestions_json`, next to the summary and rubric |
| LLM | `llm/LlmTask` (+`REWRITE_BULLETS`, `PROOF_OF_SKILL`), `llm/Prompts` (version 3) | Two new prompts, both going through the same `LlmService` (schema validation, one retry, logging) |

#### How hallucinations are prevented in rewrites (3 layers)
1. **The prompt** forbids inventing metrics, numbers, tools, employers or experience. Anything uncertain must be listed
   in `unsupportedClaims`.
2. **Java fills in `original` from the stored resume.** The AI only returns `sourceBulletId`, `rewritten`,
   `keywordsAdded` and `unsupportedClaims`. If it returns an unknown ID, skips a bullet or repeats one, the answer is
   rejected and retried once.
3. **Java checks every rewrite itself** (`UnsupportedClaimDetector`), whatever the AI admits to:
   - any **number** in the rewrite that isn't in the original ("40%", "3x", "$2M", "10k", "5+") is flagged;
   - any **tool or skill** (from the JD's skills plus your own skills and project tech) that the rewrite mentions and
     the original doesn't is flagged. It knows variants: "k8s" = "Kubernetes", "SpringBoot" = "Spring Boot".

   These flags are **added** to the AI's own list, without duplicates. The UI shows a ⚠ badge and an amber border, and
   you decide.

#### Other rules
- Up to **30 bullets** per rewrite request. You can send `{"bulletIds": [...]}` to rewrite only some bullets.
- Proof-of-skill covers up to **8 skills**: must-have gaps first, then nice-to-have gaps, then weak skills. Hours must be
  between 1 and 80. With no gaps, nothing is sent to the AI.
- Rewrites and proof are **stored**, so reopening an analysis shows them without another AI call. "Regenerate" replaces them.
- A version is **the base content with your accepted rewrites swapped in by bullet ID**. The base is the original resume,
  or an earlier version (`parentVersionId`), which builds a chain. Unknown or duplicate bullet IDs → 400.
- **Diff** matches bullets by their stable ID. It reports exactly which bullets changed, were added or were removed,
  and also returns both sides as readable text for the side-by-side viewer.
- Deleting a version keeps any versions built on it (their parent link is cleared). Deleting a resume deletes its versions.

### API endpoints added (all need a Bearer token, all scoped to the logged-in user)

| Method | Path | Body | Result |
|---|---|---|---|
| POST | `/api/analyses/{id}/rewrites` | optional `{"bulletIds": ["exp0-b1"]}` | `{analysisId, rewrites:[{sourceBulletId, original, rewritten, keywordsAdded[], unsupportedClaims[]}]}` |
| POST | `/api/analyses/{id}/proof` | — | `{analysisId, items:[{skill, miniProject, estimatedHours, whatItProves}]}` |
| GET | `/api/analyses/{id}` | — | now also includes `rewrites` and `proofOfSkill` once generated |
| POST | `/api/versions` | `{resumeId, jdId?, label, parentVersionId?, acceptedRewrites:[{sourceBulletId, rewritten}]}` | 201 version with its full `content` |
| GET | `/api/versions?resumeId=&jdId=` | — | list (label, job, parent label, how many bullets differ from the original) |
| GET | `/api/versions/{id}` | — | one version with content |
| DELETE | `/api/versions/{id}` | — | 204 |
| GET | `/api/versions/diff?from=…&to=…` | each side is a version id (`12`) or `original:<resumeId>` | `{from, to, leftText, rightText, changes[], stats{changed, added, removed, unchanged}}` |

### Frontend (`frontend/src/`)

| Where | What you can do |
|---|---|
| **Analysis result** (`/analyses/:id`) | **Bullet rewrites:** "Rewrite my bullets" → cards showing the original (struck through) and the rewrite, `+keyword` tags, **⚠ unsupported claims** listed in amber, Accept / Reject. Accepting a flagged rewrite shows a reminder to keep it only if every flagged detail is true. **Save tailored version (N)** opens a dialog (label, build on original or an earlier version). **Proof-of-skill:** "Suggest projects" → cards with hours and a must-have / nice-to-have / weak tag |
| **Versions** (`/versions`) | Versions grouped by job, "N bullets changed", parent shown, delete. Pick any two (original or versions) and compare them **side by side or inline** with word-level highlighting; ⇄ swaps the sides. Phones switch to inline automatically. After saving, you land here with the right comparison already open |
| **Dashboard** | Real "Saved versions" count plus a "Latest versions" list |

New components: `RewriteCard`, `ProofCard`, `SaveVersionDialog`, `Dialog` (native `<dialog>`: focus trap, Escape,
returns focus). The Versions page loads on demand, because the diff viewer is large.

### Tests (119 total, all passing)
- **New unit tests (20):** `UnsupportedClaimDetectorTest` (invented metrics, existing numbers, new tools, variant spellings,
  merge), `RewriteBatchTest`, `ProofBatchTest` (+ gap ordering and cap), `VersionContentTest`, `DiffServiceTest`
  (changed, added and removed bullets, text rendering).
- **New integration test `RewritesVersionsFlowIT` (7):** Java flags "40%" and "Kafka" even though the fake AI reported
  nothing; rewrites are stored and reopening makes no new AI call; selected bullets only; an unknown ID from the AI → retry;
  proof covers missing and weak skills; save → chain → list → diff → delete parent keeps child; validation; **every new
  endpoint is scoped to its owner**.
- No test calls OpenAI.

### Postman
`postman/ResumeFit.postman_collection.json` now has **44 requests**. New folder **"Rewrites, proof and versions (AI)"**,
plus version cleanup in **Cleanup**.

---

## How to test

### 0. What you need before testing
- **Nothing new to configure.** Same as Phase 2: Docker running, and `OPENAI_API_KEY` in your IntelliJ run configuration.
- **Restart the IntelliJ backend** so it runs the Phase 3 code.
- **Re-import the Postman collection**, replacing the old one. The working directory setting from Phase 2 stays.
- To try the Docker stack too: `docker compose up --build -d`. The Docker backend is on port **8081**, so set Postman's
  `baseUrl` to `http://localhost:8081` for it.

### 1. Automated tests (no key needed)
```powershell
cd backend; mvn verify
```
Expect `Tests run: 93` (unit), `Tests run: 26` (integration), `BUILD SUCCESS`.

### 2. Postman (real AI)
**Run collection** with `baseUrl` = `http://localhost:8080`. All 44 should pass. The new folder takes about 20–60 s in
total (two AI calls).

| Request | Checks |
|---|---|
| Generate rewrites | one rewrite per bullet, the stored original, ID format, no duplicates; remembers one changed rewrite |
| Rewrites are stored on the analysis | GET analysis returns them (no AI call) |
| Rewrite unknown bullet → 400 | the error names the bad ID |
| Generate proof-of-skill | every item complete, hours 1–80, at most 8, no duplicates |
| Save version / Save child version | the accepted text lands on the right bullet; the child remembers its parent |
| List versions / Get version | both versions listed; the child shows its parent's label |
| Diff original vs v1 | **exactly 1 bullet changed, and it's the accepted one** |
| Diff v1 vs v2 | 0 changed (the child added nothing) |
| Bad diff ref / unknown bullet / unknown version | 400 / 400 / 404 |
| Cleanup | delete v1 → the child survives without a parent → delete resume and JD |

If "Diff original vs v1" ever shows 0 changed, the AI decided no bullet could be honestly improved, so the "changed"
rewrite equals the original. Run "Generate rewrites" again.

### 3. Browser
```powershell
cd frontend; npm run dev
```
Open http://localhost:5173 (uses your IntelliJ backend on 8080).

1. Open an analysis (Dashboard → click one, or run a new one).
2. **Bullet rewrites → "Rewrite my bullets".** You should see:
   - each card with the original struck through and the new text below;
   - `+ keyword` tags;
   - cards with **⚠ unsupported claims** have an amber border and list exactly what was added (e.g. a number or a tool
     that's not in your original).
3. Click **Accept** on two rewrites (include a flagged one). The flagged one shows the "keep it only if true" reminder,
   and a **Save tailored version (2)** button appears.
4. Reload the page: the rewrites are still there, and no new AI call happens (check the backend log, there's no
   `llm task=REWRITE_BULLETS` line). Accept/reject choices reset on reload by design.
5. **Proof-of-skill → "Suggest projects":** one card per missing or weak skill, with hours and a tag.
6. Accept again → **Save tailored version** → the dialog opens with the cursor in **Label**. Type "Stripe v1" → Enter.
   You land on **Versions** with *Original vs Stripe v1* open: "2 changed", the changed bullets highlighted word by word.
7. Try **Inline**, then **⇄** (swap), then pick other versions in the dropdowns.
8. Save another version from the same analysis with **Build on → Stripe v1**. On Versions it says "from Stripe v1".
9. Delete a version (✕) → confirm → it disappears; versions built on it stay.
10. **Dashboard:** "Saved versions" count and "Latest versions" are filled in.
11. Narrow the window to phone size: the Versions page stacks and the diff switches to inline.

### 4. Database (optional)
```powershell
docker compose exec postgres psql -U resumefit -d resumefit -c "select id, label, parent_version_id, jd_id from resume_versions order by id desc limit 5;"
```

---

## Decisions and notes
- **Rewrites and proof live in `analyses.suggestions_json`.** The spec's table already has a suggestions column, so no
  migration was needed, and reopening an analysis is free.
- **The AI never returns `original`.** Java always takes it from the stored resume, so the AI can't quietly change what
  "before" looks like.
- **Java flags are added, never removed.** If the AI and Java disagree, you see both. Strictness is the point: adding
  "REST" to a bullet that only said "APIs" is flagged, and you decide whether it's true.
- **Accept/reject is a browser-only choice until you save a version.** Only the version is stored. That keeps the
  model simple: a version is the source of truth for "what I accepted".
- **The diff matches by bullet ID, not text similarity.** Versions only ever change bullet text, so ID matching gives
  exact "this bullet changed" answers. The text view is still a normal word-level diff.
- **AI cost:** rewriting a typical resume (~10–15 bullets) is about 1.5–2.5k input and 1k output tokens with
  gpt-4o-mini, roughly $0.001. Proof-of-skill costs about $0.0005.

---

# Addendum: download versions as DOCX / PDF (added 2026-12-05)

## What was built
| Area | Files | What it does |
|---|---|---|
| **Header in parsing** | `resume/Contact`, `ResumeHeader`, `ParsedResume` (+`contact`, `summary`), `ResumeExtraction`, `llm/Prompts` (version 4) | Uploads now also extract **name, email, phone, location, links** and the resume's own **summary** (copied verbatim, never written by the AI) |
| **Header backfill** | `ResumeService.parsedWithHeader`, `LlmTask.PARSE_HEADER` | Resumes uploaded *before* this change get their header extracted **once** on first download (one small AI call on the top ~4,000 characters), then it's stored. Without an API key, the download still works, just without a header |
| **Renderers** | `export/DocxRenderer` (Apache POI), `export/PdfRenderer` (PDFBox) | Clean single-column template: name, contact line, Summary, Skills, Experience, Projects, Education. Real selectable text, no tables or images, so applicant tracking systems can read it. The PDF is A4 with word wrap, page breaks and long-URL splitting, and characters the built-in font can't draw (emoji, non-Latin scripts) become "?" instead of failing |
| **Endpoints** | `export/ExportController`, `ExportService`, `ExportFormat` | Downloads with a safe file name, e.g. `alex-morgan-stripe-v1.docx` |
| Frontend | `components/DownloadButtons`, `api/client.ts` → `downloadFile()` | **DOCX / PDF** buttons on every version (Versions page) and on the original (Resumes page). The resume preview now also shows the name, contact line and summary |
| Dev fix | `frontend/vite.config.ts` | The dev proxy drops the `Origin` header, so `npm run dev` works on **any** port (it used to get 403 on ports other than 5173) |

### Endpoints
| Method | Path | Result |
|---|---|---|
| GET | `/api/versions/{id}/export?format=docx\|pdf` | the tailored version (accepted rewrites applied); header from its resume |
| GET | `/api/resumes/{id}/export?format=docx\|pdf` | the original resume in the same template |

`format` defaults to `docx`. Anything else → 400 "format must be docx or pdf". Someone else's version or resume → 404.

### Limitations (by design)
- It's a **standard template**, not your original layout, fonts or colours. Only the content (text structure) is stored.
- Sections the parser doesn't capture (certifications, awards, languages, …) aren't in the download yet.
- The summary is used as written in your resume; rewrites only change experience and project bullets.

### Tests (133 total, all passing)
- `RenderersTest` (7): both formats contain every section as real text; long resumes flow onto more pages; emoji,
  non-Latin text and a 200-character URL don't break the PDF; empty header → "Resume" with empty sections skipped; safe
  ASCII file names; format parsing.
- `ParsedResumeCompatTest` (3): resumes stored without a header still load; header flags never leak into stored JSON.
- `ExportFlowIT` (4): version DOCX has the accepted rewrite and the header (and not the old text); version and original as
  PDF; an **old resume gets its header extracted once and stored** (the second download makes no AI call); bad format,
  unknown ID, another user's files and no token are rejected.

## How to test downloads

**Before testing:** restart the IntelliJ backend (new code), re-import the Postman collection (**48 requests**), and
**upload a fresh resume** if you want to see the header extracted at upload time. Older resumes get it on their first
download instead.

1. **Automated:** `cd backend; mvn verify` should show `Tests run: 103` and `Tests run: 30`, `BUILD SUCCESS`.
2. **Postman:** Run collection. New requests in "Rewrites, proof and versions (AI)":
   - *Download version (DOCX)*: 200, Word content type, `attachment; filename="….docx"`, more than 1 KB;
   - *Download version (PDF)*: 200, `application/pdf`, the body starts with `%PDF-`;
   - *Download original resume (PDF)*: file name ends with `original.pdf`;
   - *Download with bad format → 400*.

   To look at a file, open the request, Send, then **Save Response → Save to a file**.
3. **Browser** (`npm run dev`):
   - **Resumes:** the preview shows your name, contact line and summary at the top. Click **DOCX** or **PDF** next to
     "Download" to get the original in the clean template.
   - **Versions:** every version row has **Download DOCX · PDF**. Open the file and check that the bullets you accepted
     are there and the rest matches your original.
   - Open the DOCX in Word or Google Docs and check it's editable. In the PDF, try selecting text, which proves it's
     real text that applicant tracking systems can read.
4. **Old resume backfill:** download a resume uploaded before this change. The backend logs
   `llm task=PARSE_HEADER … outcome=ok` and `resume header backfilled id=…` once. A second download logs nothing new.
