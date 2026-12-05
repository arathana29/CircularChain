# Production Hardening Report

## Verification performed
- Backend: 34 tests pass (RecyclerMatcher 8, PriceStats 8, LotService 9, AuthFlow 8, HandoverConcurrency 1). Not re-run in this phase (no backend changes).
- Frontend: `npm run build` passes (exit 0). Latest: main chunk 531.67 kB (gzip 179.29 kB), Recharts chunk 386.39 kB (gzip 106.35 kB).
- Frontend tests: `npm test` passes (2 files, 2 tests) — i18n parity + smoke.
- i18n parity: 470+ keys identical in en/ta (verified by test).
- Landing page rendered via dev server (Phase 1); verified sections present.

## Not verified (honestly)
- No full browser click-through of redesigned flows.
- No Playwright run (browsers not installed); spec file added at `frontend/e2e/smoke.spec.js`.
- No Lighthouse/accessibility audit run; contrast issues documented in `DESIGN_SYSTEM.md`.
- Docker Compose not run (network-blocked in earlier session).
- Tamil strings are machine drafts (see `TAMIL_REVIEW.md`).
- Mobile layouts at 360/390/768/1024/1280 not visually checked; responsive rules documented.

## Packaging
- Production build: `cd frontend && npm run build` → `frontend/dist`.
- Backend: `mvn -q -pl backend package` (JDK 21, Maven 3.9.9 local).
- Docker: `docker compose up --build` (requires `.env` with JWT_SECRET).

## Remaining risks
- Accent solid buttons use `--accent` (3.32:1) — should use `--accent-dark` for filled buttons (tracked).
- `--muted` on `--surface-2` passes after darkening; re-check after any new background.
- No frontend lint/typecheck configured.
