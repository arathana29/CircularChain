# Tamil (தமிழ்) Review Log

**Status:** All Tamil strings in `frontend/src/i18n/ta.json` are machine-generated drafts.
They have not been reviewed by a native speaker. A reviewer should check tone,
terminology (scrap/recycling vocabulary) and grammar before release.

## Scope
- 470+ keys, identical key set to `en.json` (verified by `src/test/i18n-parity.test.js`).
- Machine draft generated during Phases 1–5.

## Phase 6 additions (machine drafts)
- `newLot.serverSaved`, `newLot.phoneSaved`
- `matches.change`, `matches.distanceNote`
- `price.offerLabel`, `price.records`, `price.warningBelow`
- `admin.priceSourceHint`, `admin.codeHint`
- `common.tableScroll`

## Known problem areas
- Technical terms: "IndexedDB", "UUID", "ledger", "percentile", "transport cost".
- Safety copy (battery/cable guidance) — must be reviewed by a safety reviewer, not only a translator.
- Number formatting: Indian grouping (lakh/crore) is used in `format.js`; verify Tamil locale output.
- Date formatting in `ta` locale.

## Review process
1. Export `ta.json` to a reviewer.
2. Apply corrections in place, keeping key set identical.
3. Re-run `npm test` (i18n parity) after edits.
4. Mark this file "Reviewed by <name> on <date>" once complete.

## Sign-off
- [ ] Not yet reviewed.
