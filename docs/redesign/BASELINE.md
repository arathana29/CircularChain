# CircularChain — Phase 0 Baseline Audit

Generated on branch `redesign/premium-ui` (created from `master` at `44c0570`).
No application source code was modified during this phase.

## 1. Actual technology stack and versions

### Frontend (`frontend/`)

- React `^18.3.1`, React DOM `^18.3.1`
- Vite `^5.4.10`, `@vitejs/plugin-react` `^4.3.3`
- React Router DOM `^6.27.0`
- Axios `^1.7.7`
- i18next `^23.16.5`, react-i18next `^15.1.1`
- Recharts `^2.13.3`
- Dexie `^4.0.10` (IndexedDB offline queue)
- lucide-react `^0.453.0` (icons)
- vite-plugin-pwa `^0.20.5` (PWA / Workbox service worker)
- No test framework installed (no Vitest, no Testing Library, no Playwright).
- No lint script in `package.json`. Scripts: `dev`, `build`, `preview`.

### Backend (`backend/`)

- Spring Boot `3.3.5` (parent), Java `21`
- PostgreSQL driver, Flyway core + `flyway-database-postgresql`
- Spring Data JPA, Spring Security, JJWT `0.12.6`
- BCrypt (strength 10), Lombok
- Spring Boot Testcontainers, Testcontainers PostgreSQL (tests only)
- Maven (project-local `.tools/apache-maven-3.9.9`; no `mvn` on PATH)

### Other

- Docker / Docker Compose available (Docker 29.6.1). See `docker-compose.yml`.
- GitHub Actions CI (`.github/workflows/ci.yml`).
- PostgreSQL 17 installed locally (`C:\Program Files\PostgreSQL\17`), running on port 5433 in this workspace.

## 2. Repository structure

```
CircularChain/
├── backend/            Spring Boot 3.3.5 (Java 21) — controllers, services, JPA, Flyway
├── frontend/           React 18 + Vite 5 SPA, PWA, i18n en/ta
├── docs/               SETUP, ARCHITECTURE, API, DEMO-CHECKLIST, FINAL-REPORT
├── scripts/            start-db.cmd, stop-db.cmd, run-backend.cmd, run-tests.cmd
├── .vscode/            tasks.json, launch.json, extensions.json (settings.json gitignored)
├── docker-compose.yml, .env.example, README.md
└── .tools/             project-local Maven (gitignored)
```

Backend packages: `config, controller, dto, entity, exception, matching, repository, security, service, storage, validation`.
Frontend: `components, context, hooks, i18n, layouts, pages/{collector,recycler,admin,public-ish}, routes, services, styles, utils`.

## 3. Git branch and working tree status

- Branch: `redesign/premium-ui` (newly created from `master`).
- Working tree: **clean** at audit start. No uncommitted changes.
- `redesign/premium-ui` did not previously exist; created per Phase 0 instructions.
- Latest commit: `44c0570 Stop VS Code painting Java files orange and drop dead seeder code.`

## 4. Build and test results (baseline)

### Backend tests

Command (run from `backend/`, project-local Maven, JDK 21):

```
mvn -o test
```

Result: **Tests run: 34, Failures: 0, Errors: 0, Skipped: 0** (exit 0).

Breakdown: RecyclerMatcher 8, PriceStats 8, LotService 9, AuthFlow 8, HandoverConcurrency 1.

Also verified separately with `-Dmaven.compiler.compilerArgument=-Xlint:all`: zero compiler warnings.

### Frontend production build

Command (run from `frontend/`):

```
npm run build
```

Result: **exit 0**, built in 6.28s.

- `dist/assets/index-Du_414B3.js` 995.50 kB (gzip 290.86 kB) — single large bundle (no code splitting yet).
- CSS 22.10 kB (gzip 5.70 kB).
- PWA: precache 9 entries, 1023.14 KiB; `sw.js`, `workbox-*.js` generated.
- Warning: "Some chunks are larger than 500 kB" — relevant to Phase 4/5 route-level splitting.

### Frontend tests / lint

- No `test` script and no test runner dependency → **no frontend tests exist**.
- No `lint` script → **no lint step**. This is a pre-existing gap, not a failure introduced here.

### Pre-existing known issues (recorded, not fixed in Phase 0)

- Docker daemon was down on this machine during the earlier Docker check; Docker Compose build was not executed (see separate note). `.env` now exists locally with a real JWT secret.
- AI image classifier not built (no labelled dataset).
- Original ranking files referenced in the brief were never supplied; implementation follows the written spec with those class names.
- Tamil translations are machine-generated drafts (not reviewed by a native speaker).
- CI pipeline (`.github/workflows/ci.yml`) has never been executed (no push).

## 5. Complete route and page inventory

### Route paths (27 total)

Public (PublicLayout):
- `/` → Landing
- `/about` → About
- `/how-it-works` → HowItWorks

Auth (no layout wrapper):
- `/login` → Login
- `/register` → RegisterCollector
- `/register/collector` → RegisterCollector
- `/register/recycler` → RegisterRecycler

Collector (ProtectedRoute role COLLECTOR, AppLayout):
- `/collector` (index) → CollectorDashboard
- `/collector/new-lot` → NewLot
- `/collector/prices` → PriceCheck
- `/collector/matches` → Matches
- `/collector/matches/:lotId` → Matches
- `/collector/lots` → MyLots
- `/collector/lots/:id` → LotDetails
- `/collector/earnings` → Earnings
- `/collector/safety` → Safety

Recycler (ProtectedRoute role RECYCLER, AppLayout):
- `/recycler` (index) → RecyclerDashboard
- `/recycler/lots` → IncomingLots
- `/recycler/lots/:id/confirm` → ConfirmHandover
- `/recycler/prices` → RecyclerPrices

Admin (ProtectedRoute role ADMIN, AppLayout):
- `/admin` (index) → AdminDashboard
- `/admin/recyclers` → AdminRecyclers
- `/admin/materials` → AdminMaterials
- `/admin/prices` → AdminPrices
- `/admin/users` → AdminUsers
- `/admin/transactions` → AdminTransactions

Fallback: `*` → NotFound

### Unique page components (25)

- Public (7): Landing, About, HowItWorks, Login, RegisterCollector, RegisterRecycler, NotFound
- Collector (8): Dashboard, NewLot, PriceCheck, Matches, MyLots, LotDetails, Earnings, Safety
- Recycler (4): Dashboard, IncomingLots, ConfirmHandover, Prices (RecyclerPrices)
- Admin (6): Dashboard, Recyclers, Materials, Prices (AdminPrices), Users, Transactions

Note: project documentation (`docs/FINAL-REPORT.md`) states "22 pages". The actual count is **25 unique page components / 27 route paths**. The discrepancy is recorded here and should be corrected in documentation during Phase 5.

## 6. Role-wise page counts

| Role | Pages |
|---|---|
| Public | 7 |
| Collector | 8 |
| Recycler | 4 |
| Admin | 6 |
| **Total unique components** | **25** |

## 7. Shared component inventory

`frontend/src/components/ui.jsx` exports (props as defined):
- `Card({ children, className, ...rest })`
- `SectionHead({ title, action })`
- `PageHead({ title, subtitle, actions })`
- `Stat({ label, value, note, icon, accent = false })`
- `Badge({ children, tone = 'grey', className })`
- `Field({ label, error, hint, children, htmlFor })`
- `Spinner({ light = false })`
- `LoadingBlock({ label = 'Loading…' })`
- `EmptyState({ icon, title, text, action })`
- `ErrorState({ message, onRetry, retryLabel = 'Try again' })`
- `Modal({ open, onClose, title, children, wide = false })`
- `ConfirmDialog({ open, title, text, confirmLabel, cancelLabel = 'Cancel', onConfirm, onCancel, busy, danger })`

Other shared components:
- `StatusBadge` (default export) — maps lot/recycler statuses to tones.
- `LanguageSwitcher`, `LocationPicker`, `MaterialIcon`, `PhotoUpload`, `PriceChart`.

Layouts: `PublicLayout`, `AppLayout` (sidebar + mobile bottom nav).

Contexts: `AuthContext`, `ToastContext`.
Hooks: `useFetch`, `useOnline`, `useSync`.
Services: `api`, `auth`, `lots`, `materials`, `prices`, `recycler`, `ledger`, `admin`.
Utils: `db` (Dexie), `format`, `sync` (offline sync).

## 8. API dependency overview

All API calls go through `services/api.js` (Axios) with base URL from `VITE_API_BASE_URL` (empty in dev; Vite proxies `/api` and `/uploads` to `http://127.0.0.1:8080`).

Backend controllers (9): Auth, Health, Material, Price, Recycler, Lot, Ledger, Admin, Upload.

Endpoints used by the frontend include auth (login/register), materials, prices (SOURCED/SIMULATED), recyclers (matching, approval), lots (create/sync/list/detail), ledger, admin (recyclers/materials/prices/users/transactions), and file upload (`/uploads`).

Role-based route protection is enforced client-side via `ProtectedRoute` and server-side via Spring Security (`/api/admin/**` ADMIN, `/api/recycler/**` RECYCLER, `/api/lots/**` + `/api/ledger/**` COLLECTOR).

## 9. Inline style count

Inline `style={{...}}` declarations: **289** across the frontend source (per-file counts range from 1 to 24; heaviest: `collector/PriceCheck.jsx` 24, `collector/LotDetails.jsx` 21, `collector/Safety.jsx` 20, `collector/NewLot.jsx` 19, `admin/Transactions.jsx` 9, `admin/Dashboard.jsx` 12).

Repeated styling patterns are concentrated in page-level layout (grids, spacing, widths). These will be migrated to CSS classes page-by-page during Phases 1–3, not in a bulk rewrite.

## 10. Hardcoded UI strings by file

Translation coverage is already strong: `en.json` and `ta.json` both have **470 keys with identical key sets (0 missing in either direction)**. Every page uses `t()` extensively (14–57 calls per page).

Remaining hardcoded English appears in a few places worth flagging for Phase 2/3:

- `components/ui.jsx`: default labels such as `'Loading…'`, `'Try again'`, `'Cancel'`, `'Close'` (accessibility label) — these are component defaults, not page text, but should be moved to translation keys for consistency.
- `components/StatusBadge.jsx`: fallback to raw status string when a key is missing (acceptable fallback).
- `pages/NotFound.jsx`: only 2 `t()` calls — likely contains hardcoded text.
- Landing page: `Landing.jsx` has 14 `t()` calls but the brief notes landing-page copy should be audited for hardcoded strings and moved into the translation system.

A full string-by-string extraction was not performed in this pass; it will be done page-by-page during the redesign phases.

## 11. Translation gaps

- Key parity: **0 missing** in either direction (470/470).
- No missing translation keys detected.
- Tamil strings are machine-generated drafts and have not been reviewed by a native speaker. This is recorded in `docs/redesign/TAMIL_REVIEW.md` (to be created in Phase 5).
- Safety-related translations should be flagged for native review.

## 12. Animation inventory

Existing motion is minimal and CSS-based:

- `@keyframes` count: **8** in `global.css`.
- `transition` declarations: **7** in `global.css`.
- No Framer Motion (or any animation library) installed. Phase 4 will add `framer-motion` with `LazyMotion`/`domAnimation`.
- No `prefers-reduced-motion` handling detected in CSS or JS — a gap to address in Phase 1/4.
- No layout animations on long lists observed.

## 13. Responsive design observations

- Single stylesheet `global.css` (1763 lines) with media queries (breakpoints present in CSS).
- Mobile bottom navigation is collector-focused; recycler and admin rely on the sidebar.
- Forms, tables and charts are used across pages; table responsiveness on 375px needs per-page verification (Phase 5).
- `viewport-fit=cover` set in `index.html`; PWA manifest configured.

## 14. PWA and offline behaviour observations

- VitePWA with `registerType: 'autoUpdate'`, manifest (theme `#1E3A2B`, background `#FAF8F5`, standalone display).
- Workbox: precaches JS/CSS/HTML/SVG/PNG/WOFF2; navigate fallback `/index.html` with denylist for `/api` and `/uploads`; runtime caching for GET `/api/materials` and `/api/prices` (NetworkFirst, 5s timeout, 24h).
- Offline lot queue: Dexie DB `circularchain`, store `pendingLots` keyed by `clientUuid` + `createdAt`, plus `meta`. `syncPendingLots()` uploads photos first, then POSTs `/api/lots/sync`; only server-confirmed lots are removed from IndexedDB. Client UUID is unique in PostgreSQL, preventing duplicate lots on retry.
- `useOnline` and `useSync` hooks drive sync status.
- Offline functionality must be preserved through all redesign phases (no animations on lot creation/price check/offline queue).

## 15. Known issues and existing failures

- No frontend tests or lint (pre-existing gap).
- Large single JS bundle (995.5 KB) — code-splitting deferred to Phase 5.
- Docker Compose build not run (daemon was down; pull was extremely slow on this network). `.env` created locally with a real secret. Compose file and Dockerfiles are present and reviewed but unexecuted.
- AI image classifier not built (no labelled dataset; any accuracy claim would be fabricated).
- Original ranking files (`Geo`, `Money`, `MatchConfig`, `Lot`, `Recycler`, `MatchResult`, `RecyclerMatcher`, `DemoData`, `Demo`, `RecyclerMatcherCheck`) were never supplied; spec implemented with those class names.
- Tamil translations are machine-generated drafts (not native-reviewed).
- CI pipeline never executed (no push).
- No `prefers-reduced-motion` handling yet.
- No `.gitattributes`; line-ending warnings possible (CRLF on Windows).

## 16. Screenshots

Baseline screenshots were **not captured** in this pass. Browser tooling is available (`preview_open`/`preview_screenshot`), but capturing 25 pages × 2 widths × 2 languages was not performed to keep the audit focused and avoid fabricating verification. They can be generated on demand before/after the redesign using the preview tools, or by running the dev server (`npm run dev` on 127.0.0.1:5173) and capturing at 375px and 1280px. This is recorded as "not captured" rather than claimed.

---

Phase 0 exit criteria status:
- Repository state documented: yes.
- Baseline checks attempted: yes (backend 34 tests pass; frontend build passes; no frontend tests/lint exist).
- Actual routes and pages inventoried: yes (27 routes, 25 unique components).
- Existing functionality identified: yes.
- Existing failures recorded: yes.
- `docs/redesign/BASELINE.md` created: yes.

No application source code was changed. STOP — awaiting approval ("next phase").
