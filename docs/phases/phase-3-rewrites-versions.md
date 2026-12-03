# Phase 3 — Bullet rewriter, proof-of-skill, versions + diff

**Status:** ⬜ Not started

## Goal
Turn an analysis into action: honest bullet rewrites (accept/reject), mini projects that close gaps,
and saved tailored versions you can diff side by side.

## What gets built
| Area | Files |
|------|-------|
| Rewriter | `RewriteController`, `RewriteService`, `BulletRewrite` record, `UnsupportedClaimDetector` (Java post-check) |
| Proof | `ProofController`, `ProofService`, `ProofOfSkill` record |
| Versions | `VersionController`, `VersionService`, `DiffService` (pure, line/bullet-level), `DiffResponse` record |
| Frontend | rewrite cards with ⚠ badge + accept/reject, proof cards, "Save tailored version" dialog, `VersionsPage` with react-diff-viewer-continued |

## Steps
1. **Rewriter prompt:** input = bullets `[{id, text}]` + the parsed JD. Rules: never invent metrics, tools or experience;
   keep the meaning; put anything uncertain in `unsupportedClaims`.
   Output `[{sourceBulletId, original, rewritten, keywordsAdded[], unsupportedClaims[]}]`.
2. **Validation:** every `sourceBulletId` must exist and `original` must equal the stored text (otherwise retry).
   `UnsupportedClaimDetector` flags numbers or tech terms that are new in `rewritten` and adds them to `unsupportedClaims`.
3. **Proof-of-skill:** for each missing or weak skill of an analysis → `{skill, miniProject, estimatedHours, whatItProves}`.
4. **Versions:** `POST` builds `content_json` = original parsed resume with the accepted rewrites applied by bullet ID;
   `parent_version_id` = the chosen base (or null for the original).
5. **Diff:** `DiffService` flattens two versions into ordered lines (section, entry, bullet) and returns
   `{left, right, changes[{type: ADDED|REMOVED|CHANGED|SAME, bulletId, before, after}]}`; the UI also gets the plain texts for the viewer.
6. **Frontend** wiring plus states.

## API endpoints
| Method | Path | Notes |
|--------|------|-------|
| POST | `/api/analyses/{id}/rewrites` | optional `{bulletIds[]}`; default = all bullets |
| POST | `/api/analyses/{id}/proof` | |
| POST | `/api/versions` | `{resumeId, jdId, label, parentVersionId?, acceptedRewrites[{sourceBulletId, rewritten}]}` |
| GET | `/api/versions?resumeId=&jdId=` | list |
| GET | `/api/versions/{id}` | |
| GET | `/api/versions/diff?from={id or 'original:<resumeId>'}&to={id}` | |

## How to verify
- A rewrite that adds a number not in the original shows ⚠ in the UI.
- Accept 2 of 3 rewrites → save "Stripe v1" → the diff against the original shows exactly 2 changed bullets.

## Notes
_(filled in at the end of the phase)_
