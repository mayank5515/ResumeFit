# UI Design

Open **[ui/mockups.html](ui/mockups.html)** in a browser to see every page. It's built with Tailwind
classes, so it maps straight onto the real frontend.

## Design tokens
| Token | Value (Tailwind) | Use |
|-------|------------------|-----|
| Page background | `slate-50` | app canvas |
| Surface | `white` + `border-slate-200` | cards, tables |
| Sidebar | `slate-900`, text `slate-300`, active `indigo-500/20` + `white` | navigation |
| Accent | `indigo-600` (hover `indigo-700`) | **one** primary button per view, links, focus ring |
| Matched / added | `emerald-50` bg, `emerald-700` text | matched chips, diff additions, "covered" bars |
| Missing / removed | `rose-50` bg, `rose-700` text | missing chips, diff removals, "gap" bars |
| Weak / unsupported | `amber-50` bg, `amber-700` text, ⚠ icon | weak chips, unsupported-claim badges |
| Type | Inter / system-ui; 14 px body, 20–24 px page titles, `font-semibold` titles only | |
| Radius | `rounded-lg` controls, `rounded-xl` cards | |

Score color: **≥ 75 emerald, 50–74 amber, < 50 rose**. It's used on the gauge, in dashboard rows and on badges.

## Layout
- **Auth pages:** centered card (max-w-sm) on `slate-50`, logo above.
- **App shell:** fixed left sidebar (w-60) with logo, nav (Dashboard, Resumes, New analysis, Versions,
  Market view), an LLM quota meter ("14 / 20 this hour") and the user menu with logout. Content area: `max-w-6xl`, `p-6`.
- **Mobile (< md):** the sidebar becomes a top bar with a hamburger that opens a drawer; grids collapse to one column;
  the diff viewer switches to unified (inline) mode.

## Pages
| Page | Route | Key elements |
|------|-------|--------------|
| Login / Register | `/login`, `/register` | email, password (+ name on register), inline field errors from the API's `fieldErrors`, submit shows a spinner |
| Dashboard | `/` | 3 metric tiles (analyses, avg score, versions); recent analyses list with score badge; latest versions; market reports; empty state "Run your first analysis" |
| Resumes / Upload | `/resumes` | drag-and-drop zone (PDF/DOCX, 5 MB, checked on the client too), upload progress, list of resumes; selecting one shows the parsed preview (skills chips, experience with bullets) |
| New analysis | `/analyses/new` | resume select, company, role, JD textarea (character counter), "Analyze" button; a progress step label while running ("Parsing JD…" → "Scoring…") |
| Analysis result | `/analyses/:id` | half-donut gauge + breakdown `embedding × 0.4 + LLM × 0.6`; matched / missing (MUST vs NICE tag) / weak chips; **Rewrites** card list with original (struck), rewritten, `+keywords`, ⚠ unsupported-claims badge (amber border), Accept / Reject toggles; **Proof-of-skill** cards (skill, mini project, hours, what it proves); "Save tailored version" opens a label dialog |
| Versions | `/versions` | list grouped by JD (label, date, parent); two selects (A / B) → side-by-side diff (react-diff-viewer-continued), split or unified toggle |
| Market view | `/market` | JD checklist (shows a count; enabled only at 3–10), "Generate report"; horizontal Recharts bar chart of skill frequency %, bars colored covered (emerald) vs gap (rose), sortable table under it; past reports list |

## States (every async view)
- **Loading:** skeleton blocks shaped like the content (no full-page spinners).
- **Error:** inline alert with the API `message` and a **Retry** button (TanStack Query `refetch`); 401 → redirect to login.
- **Empty:** a headline that invites action plus one primary button.
- **429:** a toast like "Hourly AI limit reached, try again in 23 min" (from `Retry-After`).

## Accessibility
- Every input has a `<label>`; errors are linked with `aria-describedby`.
- Visible focus ring (`ring-2 ring-indigo-500`); every control can be reached with the keyboard; the dialog traps focus.
- Chips and badges always pair color with an icon or word (✓ / ✗ / ⚠, "must"), never color alone.
- Gauge has `role="img"` and an `aria-label="Fit score 76 out of 100"`; the chart has a table alternative.
- AA contrast for all text tokens above.
