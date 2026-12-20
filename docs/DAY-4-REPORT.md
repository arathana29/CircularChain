# CircularChain — Day 4: Safe Collector Lot Editing and Full Workflow Validation

> **Later status (Day 6):** Day 5 completed browser checks for admin activation, material and
> price forms. Day 6 fixed seven wrong Tamil collector terms and standardised the Tamil ledger
> term. Native Tamil review is still pending. See `docs/DAY-6-REPORT.md`.

Date: 16 December 2026.  
Scope: inspect the existing lifecycle, implement safe Collector lot editing, review the Admin ledger adjustment rule, review English/Tamil text, run role workflows and responsive checks, and re-verify the complete stack. No Day 1–3 feature was rebuilt. No Git/GitHub operation, deployment, data reset or applied-migration edit was performed.

Status labels used only below: **WORKING AND VERIFIED**, **IMPLEMENTED BUT NOT VERIFIED**, **PARTIALLY WORKING**, **BROKEN**, **NOT IMPLEMENTED**.

## 1. Lot editing design and eligibility rule

Collector lot editing is allowed only when **all** of these conditions are true:

1. The caller is an authenticated `COLLECTOR` and owns the lot.
2. The lot status is exactly `SYNCED`.
3. The lot has exactly one material item.
4. `selected_recycler_id` is null.
5. No `recycler_offer` row exists for the lot, regardless of offer status.
6. No `lot_event` row exists for the lot with a status other than `SYNCED`. This blocks a lot that had a prior selection, even after cancellation returned it to `SYNCED`.
7. No `handover` row exists for the lot.
8. No `payment` row exists for its handover.
9. No `ledger_entry` row exists for the lot, whether `EARNING` or `ADJUSTMENT`.

The backend checks these rules while holding `SELECT ... FOR UPDATE` on the lot row. A client sends the `editVersion` it last saw; the backend rejects the request with `STALE_LOT_VERSION` if the row changed. This prevents two simultaneous edits from silently overwriting each other.

Editable fields:
- Material (`materialId`, must be active).
- Estimated weight (0.10 to 5000.00 kg).
- Address, city, district and state with existing length limits.
- Latitude (-90 to 90) and longitude (-180 to 180).
- Notes (maximum 500 characters).
- Optional edit reason (maximum 300 characters).

Photo replacement is not part of this edit. Photo ownership, signed URLs and old-file cleanup need a separate media lifecycle design, so the editor keeps the existing photo unchanged and says so on screen.

AI rule:
- An AI suggestion is never changed by an edit.
- Editing weight/location/notes with the same material leaves `lot_item.predicted_label`, `predicted_confidence`, verification state and all `ai_prediction` rows unchanged.
- A material change requires `confirmMaterialChange: true` and a separate checkbox in the confirmation modal. Without it the API returns 409 `MATERIAL_CONFIRMATION_REQUIRED`.
- With confirmation, the item material becomes the human choice, `verified` is set, and `AiPredictionService.recordHumanCorrection` appends a `HUMAN_CORRECTION` row. The original suggestions stay in history.

## 2. Whether lot editing was implemented

**Collector lot editing: WORKING AND VERIFIED.**

The lifecycle inspection confirmed a safe pre-activity window. Editing is enforced by the backend, not only by hiding the frontend button. Ineligible lots show a locked explanation on the details page and no Edit action.

## 3. Backend and frontend changes

### Backend
- Added the collector-only endpoint `PUT /api/lots/{id}` under the existing `/api/lots/**` `COLLECTOR` rule.
- Added `LotDtos.EditLotRequest` validation and `LotDtos.EditHistoryView`; `LotDetail` now also returns `editable`, `editBlockReason`, `editVersion` and `editHistory`.
- Added `LotService.edit` with:
  - ownership check returning 404 for another collector;
  - lot row lock;
  - current-version check;
  - eligibility guards for status, selection, offers, journey history, handover, payment and ledger;
  - active-material check and field validation;
  - explicit material-change confirmation;
  - append of edit history, journey event and audit event;
  - idempotent handling of the same `requestId` and payload;
  - conflict error when a `requestId` is reused for different data.
- Added `LotEditHistory` entity and repository.
- Added repository checks used by the guard: offer existence by lot, ledger existence by lot, payment existence by lot, and non-`SYNCED` journey event existence.
- Added clear errors: 400 validation, 404 not owner, 403 wrong role, 409 `LOT_NOT_EDITABLE`, `STALE_LOT_VERSION`, `MATERIAL_CONFIRMATION_REQUIRED`, `EDIT_REQUEST_CONFLICT`.
- No existing endpoint behaviour, AI threshold, model, weights or category list was changed.

### Frontend
- Added collector route `/collector/lots/:id/edit` and `EditLot.jsx`.
- Added `editLot` to the lots API service.
- Added an **Edit lot** link on eligible lot details and a visible locked notice with explanation on ineligible lots.
- Edit form shows existing material, weight, location, district, state and notes, plus an optional reason. The photo is shown read-only with an explanation.
- Added client-side validation, a confirmation modal, explicit material-change checkbox, busy/duplicate-submit guard, stable request id across retries, and success/error feedback.
- Added edit history card on lot details, showing actor, time, optional reason and readable before/after changes.
- Added localized journey text for the new edit event.
- Added English and Tamil text for all new labels and known edit API errors.

## 4. New migration and why it was needed

Added `V11__lot_edit_history_and_version.sql` (additive only):

- `alter table lot add column edit_version integer not null default 0` gives each lot a safe concurrent-edit version. Existing lots start at 0 with no data rewritten.
- New table `lot_edit_history` stores the lot, actor account/phone/role, optional reason, before JSON, after JSON, unique request id and timestamp.
- Index on `lot_id, created_at desc, id desc`.
- Trigger `trg_lot_edit_history_immutable` blocks `UPDATE` and `DELETE`, matching the append-only style of ledger and audit rows.

No applied migration (`V1`–`V10`) was edited.

## 5. Edit-history and audit behaviour

For each successful edit:
- One new `lot_edit_history` row is appended.
- Before/after values include material id/code/name, estimated weight, city, district, state, address, latitude, longitude and notes.
- The actor account id, phone and role `COLLECTOR` are stored, plus timestamp and optional reason.
- One new lot journey event records `Collector edited the lot details` with actor role `COLLECTOR`.
- One `LOT_EDITED` audit row records the lot id, changed field names and request id. It contains no PIN, token, address or free-form note.
- Original creation fields (`created_at`, `client_uuid`, collector ownership, original journey rows, original predictions) are preserved.
- An identical retry with the same request id returns the existing state and does not add history, journey or audit rows. A retry with the same request id and different values returns 409 `EDIT_REQUEST_CONFLICT`.
- The database trigger was tested: direct update and delete of an edit-history row both fail with `append-only`.

## 6. Ledger adjustment business-rule review

Current rule found in code (`LedgerService.adjust`): a lot must have a selected recycler. The code does **not** require status `COMPLETED`. It therefore permits an adjustment for `MATCHED`, `HANDED_OVER`, `PENDING_CONFIRMATION` or `COMPLETED` lots when a recycler is selected.

Documentation review:
- `docs/RETENTION.md` describes adjustments as the way to resolve disputes instead of editing history.
- `docs/DAY-3-REPORT.md` already noted that adjustments can attach to a lot with a selected recycler and that a completed-only rule needs review.
- Existing tests use a completed lot and do not define an earlier-state business rule.

Decision: **no financial behaviour was changed**. The rule remains as implemented because the product decision is unclear. The open decision is whether adjustments should be restricted to `COMPLETED` lots, or also allowed for disputes in `PENDING_CONFIRMATION` / `DISPUTED` (note that `DISPUTED` can have a selected recycler, while recycler rejection clears selection).

Existing properties re-verified in the full suite: ledger rows remain append-only by trigger, adjustments append new `ADJUSTMENT` rows, `requestId` replay is idempotent, conflicting reuse returns 409, and `LEDGER_ADJUSTMENT` audit rows are written. Admin ledger adjustment form + API: **WORKING AND VERIFIED**.

## 7. English/Tamil review findings

What was checked:
- All English and Tamil keys: **0 missing keys**; identical key sets.
- Interpolation placeholders: found **1 existing mismatch** in `price.warningBelow`, where Tamil used single braces `{value}` instead of `{{value}}`. Fixed to `{{value}}% ...` in `ta.json`. Added a permanent unit test that compares placeholder sets for every key.
- New edit labels, validation errors, confirmation text, edit-history text, journey event and known edit API error codes have both English and Tamil entries.
- Terminology checked against existing usage for lot (`லாட்`), material (`பொருள்`), offer (`விலை பரிந்துரை`), handover (`ஒப்படைப்பு`), payment (`பணம்`) and ledger (`லெட்ஜர்`).
- Financial amounts use the existing `formatMoney`/`formatNumber` helpers and were not changed. Units remain `kg`, `km`, `₹`/`Rs` and `%` as before.
- Automated overflow checks were run in English and Tamil on the new/edit-related screens at the required widths. No clipped page-width overflow was found.
- Six Tamil values are intentionally identical to English because they are proper names or technical tokens: app name, language names, PIN, UPI and PCB.

Limitations:
- This is a code/text review, **not a native Tamil speaker review**. All Tamil text still needs human review.
- Server error messages outside the new edit page are generally returned in English; only the new edit page maps its known error codes to Tamil. Existing screens still display some backend messages as sent.

## 8. Full role-based demo rehearsal results

| Role and feature | Status | Evidence from Day 4 |
| --- | --- | --- |
| Collector login/logout and dashboard | WORKING AND VERIFIED | Playwright demo login test + dashboard render at 390/768/1024/1280 |
| Collector dedicated profile screen | NOT IMPLEMENTED | No collector profile route/page exists; account data is exposed through auth/registration and privacy pages |
| Collector create lot with photo, AI suggestion, confirm and correct | WORKING AND VERIFIED | Playwright workflow test passes |
| Collector lot details, journey and edit history | WORKING AND VERIFIED | Playwright edit/step + details assertions pass |
| Collector safe lot editing | WORKING AND VERIFIED | 9 backend regression tests, 8 frontend tests, Playwright edit flow in English/Tamil and 390 px modal check |
| Collector matching and recycler selection | WORKING AND VERIFIED | Playwright workflow selects isolated recycler; backend transition tests pass |
| Collector selection cancellation | WORKING AND VERIFIED | Backend regression tests pass; UI button path was not clicked in the Day 4 browser run |
| Collector handover confirmation and payment receipt | WORKING AND VERIFIED | Playwright workflow passes |
| Collector handover rejection | WORKING AND VERIFIED | Backend lifecycle/payment tests pass; UI rejection button was not clicked in the Day 4 browser run |
| Collector earnings and offline sync | WORKING AND VERIFIED | Playwright earnings and IndexedDB offline tests pass |
| Recycler login/logout, dashboard and buying-prices page | WORKING AND VERIFIED | Playwright demo login + page render/overflow; API buying-price update used by workflow setup |
| Recycler incoming search, filters, sorting, clearing and history | WORKING AND VERIFIED | Playwright test passes in English/Tamil at all four widths |
| Recycler offer, accept, handover submission, payment recording | WORKING AND VERIFIED | Playwright workflow passes |
| Recycler reject action | WORKING AND VERIFIED | Backend regression/lifecycle tests pass; UI reject button was not clicked in the Day 4 browser run |
| Admin login/logout, dashboard, recycler approval | WORKING AND VERIFIED | Playwright demo login, approval workflow and responsive checks pass |
| Admin management pages render (recyclers, materials, prices, users, transactions, ledger, audit) | WORKING AND VERIFIED | Playwright admin route test checks headings and overflow at 390/768/1024/1280 |
| Admin dedicated lots list page | NOT IMPLEMENTED | No `/admin/lots` route; admin lot data is available through `/api/admin/lots`, dashboard and ledger-adjustment context |
| Admin activation/deactivation, material and price edit forms | IMPLEMENTED BUT NOT VERIFIED | Pages render and existing backend tests pass, but these form actions were not re-clicked in the Day 4 browser rehearsal |
| Admin ledger adjustment with confirmation, duplicate protection and audit | WORKING AND VERIFIED | Backend API tests + Playwright adjustment/audit flow + Tamil/width checks pass |

The Day 4 browser run monitored console errors, page errors, failed requests and HTTP >= 400 responses in the new/extended edit, recycler and admin workflow tests. All passed with an empty error list. Existing tests that intentionally simulate failures (for example the offline test's forced 500) were excluded from that monitor.

## 9. Responsive checks

Automated Playwright checks were run at **390 px, 768 px, 1024 px and 1280 px**:

- Collector: dashboard, My lots, earnings, new lot; edit page, edit confirmation modal and lot details. English and Tamil checked on the edit/details flow. The edit modal was opened at 390 px and fitted within the viewport.
- Recycler: dashboard, incoming lots, prices, transaction history. Incoming lots and history were checked in English and Tamil at the main widths, with no horizontal overflow.
- Admin: dashboard, recyclers, materials, prices, users, transactions, ledger adjustment and audit log. Ledger adjustment and audit were also checked in Tamil at narrow widths.
- Mobile navigation test at 390 px passes.
- No horizontal overflow was found in the checked screens. No unexpected console error or failed normal API request was reported in the monitored new/extended tests.

## 10. Backend, frontend, Playwright and Python test results

- Backend (`mvn test`, isolated local `circularchain_test` on PostgreSQL 17): **109 tests passed, 0 failures, 0 errors, 0 skipped**.
  - Added `LotEditRegressionTest` with **9 tests**: owner edit + history/audit/AI preservation/idempotency/append-only history, explicit material confirmation, role and ownership isolation, matched/offers rejection, handover/financial rejection at every stage, invalid material/quantity/coordinates/fields, inactive material, stale version, concurrent edits, plus database-level guards.
- Frontend unit (`npm test`): **38 tests passed, 0 failures** across 9 files.
  - Added `lotEdit.test.js` (5 tests), `day4-edit.test.jsx` (3 tests), and one extra i18n placeholder-parity test.
- Frontend production build (`npm run build`): **passed**.
- Full Playwright suite (Docker stack on `http://localhost:8081`): **16 tests passed** in 44.7 s.
  - Expanded existing tests cover safe editing, edit history, lock after selection, responsive widths, Tamil text and browser-error monitoring.
- Python inference tests (existing suite run read-only inside the built inference image): **12 passed** in 1.40 s.
- AI model, weights, categories, confidence values and thresholds were not changed.

## 11. Docker and database health

- `docker compose --profile ai config --quiet`: **passed**.
- Stack was rebuilt with `docker compose --profile ai up --build -d`; a transient Docker registry timeout on the first frontend rebuild was resolved by retrying.
- All four services healthy:
  - `circularchain-db`
  - `circularchain-backend`
  - `circularchain-frontend` (port 8081)
  - `circularchain-inference`
- `GET /api/health` returned `{"status":"UP","service":"circularchain","database":"UP",...}`.
- Docker database confirmed:
  - Flyway highest numeric version = 11, one history row for V11;
  - `lot.edit_version` column exists;
  - `lot_edit_history` table exists;
  - backend log shows `Successfully applied 1 migration ... now at version v11`;
  - no backend ERROR/Exception entries in the checked log tail.
- Local PostgreSQL used for the Maven test suite was stopped after the run; no local server is left running.

## 12. Data-preservation confirmation

- No `docker compose down -v`, volume deletion, database reset, truncation of the demo database or deletion of existing demo data.
- No applied Flyway migration was edited. Only new additive `V11` was added and applied by Flyway on startup.
- No existing ledger row or demo financial record was changed. Ledger entries remain append-only; verified by trigger tests.
- Existing demo collector (`9876543210`) and demo recycler (`9876500001`) rows remain present. Demo records were not edited to pass tests.
- Backend tests use isolated test data and truncate only the test database's transactional tables through the existing test helper. Playwright uses fresh isolated collector/recycler/lot records; the two new Day 4 Playwright runs added isolated test lots, audit rows and edit-history rows only.
- Temporary local test PostgreSQL was started on a separate port and stopped afterwards. Existing local development data was not reset or truncated.

## 13. Remaining limitations and defects

- Collector lot editing does not include photo replacement or multi-item lot editing. Multi-item lots show `MULTI_ITEM_UNSUPPORTED` and are not editable.
- The edit history shows structured field changes and reason; it does not show photo changes because photo edits are not supported.
- Collector and Recycler have no dedicated profile page; profile-related data is handled through registration/auth, privacy export/erasure and recycler buying-prices screens. Admin has no separate lots list screen.
- Ledger adjustment status rule is an open product decision (see section 6); current behaviour was intentionally left unchanged.
- Some existing server-generated errors remain English-only in the UI; new edit errors are mapped in English/Tamil client-side.
- Tamil text has not been reviewed by a native speaker.
- Admin activation/deactivation, material and price form submissions were not re-clicked in the Day 4 browser rehearsal; only page render/overflow and existing backend coverage apply.
- Browser error monitoring was added to the new/extended workflow tests, not to every older test.
- Existing dependency advisories for React Router v6 and i18next remain unchanged; fixes require major upgrades.
- The project still needs deployment/TLS and off-host backup checks on a real host before launch.

## 14. Recommended Day 5 priorities

1. Make the ledger-adjustment business decision with the product owner; if completed-only is chosen, add a clear rule and tests for all lot statuses before changing code.
2. Add a full browser rehearsal for Admin activation/deactivation and material/price forms, and baseline console-error monitoring for all specs.
3. Design photo editing separately if needed: owner upload, old-file retention/deletion, signed URL rotation and edit-history record.
4. Add native Tamil review, especially for the new edit screen, errors and privacy text.
5. Decide whether multi-item lots need editing; otherwise keep the single-item rule and document it for users.
6. Run staging deployment, TLS gateway and off-host backup/restore checks without changing the locked AI model or threshold.
