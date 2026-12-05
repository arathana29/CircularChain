# Changelog

## redesign/premium-ui branch

### Phase 0 — Baseline audit (bd1c09e)
- `docs/redesign/BASELINE.md`. No source changes.

### Phase 1 — Premium design system (2d0f629)
- Split `global.css` into tokens/base/layout/components.
- Enhanced tokens; clamp typography; darkened `--muted` for WCAG AA.
- Focus rings, 48px touch targets, button loading state.
- `docs/redesign/DESIGN_SYSTEM.md`.

### Phase 2 — Public pages (2bb2db4)
- i18n cleanup (landing, how-it-works, auth, registration).
- PIN show/hide on login.

### Phase 3 — Navigation (8b9793e)
- Mobile bottom nav for recycler and admin roles.

### Phase 4 — Motion + code splitting (492651a)
- `src/motion/*` (PageTransition, Reveal, Stagger, CountUp, AnimatedBar).
- React.lazy per route; main chunk 531.67 kB (from 995.50 kB).

### Phase 5 — Tests + docs (this commit)
- Vitest + RTL setup; i18n parity test; LanguageSwitcher smoke test.
- Playwright smoke spec.
- `TAMIL_REVIEW.md`, `PRODUCTION_HARDENING.md`, `CHANGELOG.md`.
- Page count corrected (22 → 25 components / 27 routes).
