# Phase 6 Plan — Visual Refinement & QA

Branch: `redesign/premium-ui`. Baseline inspection completed before any edit.

## Inspection findings

- Git: clean tree, correct branch, Phase 0–5 commits present (bd1c09e … dceeaac).
- Routes: 27 paths, 25 page components. Authenticated pages: 18
  (collector 8, recycler 4, admin 6). Public: 7.
- Pages already use shared `ui.jsx` components and i18n, but:
  - Two- and three-column layouts use inline `gridTemplateColumns` that do not
    stack on phones (360–390px), so columns squeeze or overflow.
  - Some English strings are hardcoded (NewLot save note, LotDetails "— change",
    PriceCheck "Offer"/"records"/warning sentence, Matches distance note,
    Admin Prices/Materials hints).
  - `ui.jsx` default labels (`Loading…`, `Try again`, `Cancel`, `Close`) are
    English-only.
- Tables scroll horizontally (`min-width: 620px`) — acceptable, will add a
  scroll affordance.
- Build and 2 Vitest tests pass at baseline.

## Approach

- Add reusable responsive layout classes in `components.css`:
  `.split` (2-col, stacks ≤900px), `.match-grid` (3-col match card),
  `.lot-row` (photo + body + actions), `.photo-split` (lot detail photo).
- Replace inline page grids with these classes. No API or logic changes.
- Move hardcoded strings to en/ta (then record in TAMIL_REVIEW.md).
- Update `ui.jsx` defaults to translated values (backward compatible).
- Per-role commits: collector, recycler, admin, then docs/tests.
- Verify build + Vitest after each role.

## Exit criteria

- 18 authenticated pages reviewed and refined for layout/responsiveness.
- Build and tests pass; unverified items documented in PHASE_6_REPORT.md.
