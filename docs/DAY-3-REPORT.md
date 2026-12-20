# CircularChain — Day 3: Missing Screens, Workflow Completion and Regression Protection

> **Later status (Day 6):** collector lot editing listed as not implemented here was added in
> Day 4. The ledger adjustment status rule remains unchanged. Tamil native review is still
> pending. See `docs/DAY-6-REPORT.md` for current verified status.

Date: 16 December 2026.  
Scope: inspect the existing Day 2 system, add focused regression tests, implement safe Admin and Recycler screens, improve incoming-lot discovery, and verify all layers. No Day 1/2 working feature was rebuilt. No database reset, truncation or Flyway edit was performed.

Status labels used only below: **WORKING AND VERIFIED**, **IMPLEMENTED BUT NOT VERIFIED**, **PARTIALLY WORKING**, **BROKEN**, **NOT IMPLEMENTED**.

## 1. Features inspected

- Documentation: `docs/DAY-2-REPORT.md`, `docs/DEMO-CHECKLIST.md`, `docs/API.md`, `docs/SETUP.md`, `README.md`.
- Collector: lot creation, offline sync, lot details, AI verification/correction, matching, selection, cancellation, handover confirmation, payment receipt, earnings.
- Recycler: incoming lots, offer/accept/reject, handover submission, payment recording, profile prices, dashboard, ownership checks.
- Admin: audit endpoint, ledger adjustment endpoint, lot list, user/recycler management, material/price management, role protection.
- Backend: controllers, services, repositories, entities, security configuration, Flyway migrations (`V1`–`V9`), existing tests.
- Frontend: routes, role guard, layout navigation, admin/recycler pages, API services, translations, tests and Playwright specs.

## 2. Features implemented

| Feature | Status | Evidence |
| --- | --- | --- |
| Recycler selection transition regression tests | WORKING AND VERIFIED | 9 tests in `LotTransitionRegressionTest`; valid, invalid-state and concurrent selection cases pass |
| Selection cancellation regression tests | WORKING AND VERIFIED | Valid cancellation, invalid states, and stale offer closure verified in database assertions |
| Handover submission regression tests | WORKING AND VERIFIED | Acceptance path, direct-from-MATCHED rejection, terminal/unrelated states and repeated submissions pass |
| Admin audit log page | WORKING AND VERIFIED | `/admin/audit`, ADMIN route and navigation, pagination, loading/empty/error states, credential redaction; unit, API and browser checks pass |
| Recycler payment/transaction history | WORKING AND VERIFIED | New own-records endpoint and `/recycler/transactions` page; ownership isolation, payment-disclaimer text, unit and browser checks pass |
| Recycler incoming-lot search, filters and sorting | WORKING AND VERIFIED | Search, material/status/city/offer/weight filters, six sort orders and clear action; unit and browser checks pass |
| Admin ledger adjustment form | WORKING AND VERIFIED | Admin-only context lookup, validation, confirmation step, duplicate-submit protection, idempotent backend request id and audit event; unit, API and browser checks pass |
| Collector lot editing | NOT IMPLEMENTED | Deliberately left unexposed; precise gaps are listed in section 3 |

## 3. Features deliberately not implemented and why

### Collector lot editing — NOT IMPLEMENTED

The existing data model and service have no lot edit endpoint, no edit-history table and no optimistic-lock/version column. Editing a lot would have to define safe rules for these interactions:

- AI suggestion versus human-confirmed material; the suggestion must remain a suggestion and the confirmed material must not be silently rewritten.
- Existing recycler offers and a selected recycler; changing material or weight could make an offer meaningless.
- Handover, ledger and audit history; a pre-acceptance cutoff must be enforced server-side, not only in the UI.
- Creation information and history preservation; there is currently no place to record the original values or each edit.

Adding this safely needs a small API design, a migration for edit history/versioning, ownership and transition checks, plus tests for offers/handovers/payments. It was left out of Day 3 instead of adding a rushed edit path that could compromise financial records.

## 4. Backend changes

- Added `V10__ledger_adjustment_idempotency.sql`: additive `adjustment_request_id` column and partial unique index on `ledger_entry`. Existing rows are unchanged.
- `LedgerService.adjust`: now requires a request id, validates non-zero and bounded amounts, requires a reason of at least three characters, locks the lot row, returns the existing entry for an identical retry, and rejects reuse of a request id for a different adjustment. It still appends a new `ADJUSTMENT` row and writes `LEDGER_ADJUSTMENT` audit metadata.
- `LedgerService.entriesForLot` and `AdminService.lotContext`: provide lot/account context and existing ledger rows for the admin form.
- `AdminController`: added `GET /api/admin/lots/{id}`; existing `GET /api/admin/audit` and `POST /api/admin/ledger/adjustment` continue under ADMIN-only security.
- `HandoverService.transactions` and `RecyclerController`: added `GET /api/recycler/transactions`, filtered by the authenticated recycler id. The response includes only own handovers, lot reference, material, quantities/amounts, payment record and collector name; collector phone/address are not included.
- `LotService.cancelSelection`: also refuses cancellation when a handover already exists and closes open/accepted offers as `REJECTED` so cancellation leaves consistent state.
- No change to AI model, weights, categories, confidence threshold or the `0.745773` rejection threshold.

## 5. Frontend changes

- New `AdminAudit` page at `/admin/audit`: table of actual audit fields, pagination, loading/empty/error/retry states, responsive table wrapper, defensive redaction of credential-like metadata.
- New `RecyclerHistory` page at `/recycler/transactions`: own handovers and payment records, lot/material/weight/amount/status/payment/receipt columns, clear “record only, not a transfer” notice, loading/empty/error/retry states.
- `IncomingLots` page: client-side search, material/status/city/offer-status filters, weight range, six sort orders, result count and clear-filters action. The existing offer/accept/reject/payment workflow is unchanged.
- New `AdminLedgerAdjustment` page at `/admin/ledger`: lot id lookup plus recent lots, affected collector/account and lot context, existing ledger rows, amount/reason validation, confirmation modal, busy guard and retry-safe request id.
- Added role navigation entries for Admin audit/ledger adjustment and Recycler history, including mobile quick navigation and titles.
- Added English and Tamil translations for all new labels and messages; existing language switching was preserved.
- Updated admin and recycler API service functions.

## 6. API changes

- New: `GET /api/recycler/transactions` (RECYCLER; own records only).
- New: `GET /api/admin/lots/{id}` (ADMIN; lot context plus ledger entries).
- Changed: `POST /api/admin/ledger/adjustment` now requires `requestId` (UUID), adds bounded amount validation, and makes repeated identical requests idempotent. Existing fields `lotId`, `amount`, `reason` remain.
- Existing endpoints now documented in `docs/API.md`: `GET /api/admin/audit`, `POST /api/admin/ledger/adjustment`, `GET /api/admin/lots/{id}`, `GET /api/recycler/transactions`.
- Authorization unchanged: `/api/admin/**` requires ADMIN; `/api/recycler/**` requires RECYCLER; collector endpoints remain COLLECTOR-only.

## 7. New tests and their results

- `LotTransitionRegressionTest` — 9 tests:
  - valid selection, blocked selection from MATCHED/HANDED_OVER/PENDING_CONFIRMATION/COMPLETED/DISPUTED, concurrent selection with one winner and one `MATCHED` event;
  - valid cancellation restores `SYNCED`, clears selection and rejects open offers; invalid cancellation states keep state;
  - submission after acceptance, direct-from-MATCHED rejection, unrelated/terminal state rejection, repeated submission and duplicate handover/ledger protection.
- `AdminLedgerAndRecyclerHistoryTest` — 4 tests:
  - anonymous/wrong-role access to audit, adjustment, admin lot context and recycler history;
  - adjustment validation for missing request id, zero amount, weak reason and oversized amount;
  - append-only ledger check, idempotent duplicate, request-id conflict, audit row, context ledger entries;
  - own-only recycler transactions and absence of collector phone/address.
- Frontend unit tests added: `day3-utils.test.js` (8 tests) and `day3-pages.test.jsx` (5 tests) covering filters/sorting, redaction, adjustment validation, audit page, history page and adjustment form confirmation/submission.

## 8. Full test results

- Backend (`mvn -f backend/pom.xml -B test`): **100 tests passed, 0 failures, 0 errors, 0 skipped**.
- Frontend unit tests (`npm test`): **29 tests passed, 0 failures** (7 files).
- Frontend production build (`npm run build`): **passed**.
- Playwright (`npx playwright test`, Docker stack on `http://localhost:8081`): **16 tests passed** in 31.9 s.
  - Includes the 14 existing tests plus new checks for recycler filters/search/clear/sort/history and admin ledger adjustment/audit, plus 390 px and 768 px overflow checks on the audit page.
- Python inference tests (existing suite run read-only inside the built inference image): **12 passed** in 1.26 s.
- AI threshold/model files were not modified.

## 9. Docker and health status

- `docker compose --profile ai config --quiet`: **passed**.
- Rebuilt images with `docker compose --profile ai up --build -d`; volumes were preserved.
- All four services healthy after verification:
  - `circularchain-db`
  - `circularchain-backend`
  - `circularchain-frontend` (port 8081)
  - `circularchain-inference`
- `GET /api/health` on port 8081 returned `{"status":"UP","service":"circularchain","database":"UP",...}`.
- Docker database confirmed migration `V10` applied and `adjustment_request_id` present; existing tables and rows were preserved.
- An isolated local E2E database was used briefly for an early local run and then dropped; local test processes were stopped. The existing local development database was not reset or truncated; it received only the same additive `V10` migration when a local backend was started briefly.

## 10. Database preservation confirmation

- No `docker compose down -v`, no volume removal, no database reset, no truncation of production/demo data, no deletion of existing records.
- No already-applied Flyway migration was edited. Only new additive migration `V10` was created and applied by Flyway.
- Existing ledger rows remain append-only; adjustment uses new `ADJUSTMENT` rows. Existing ledger immutability trigger was not changed.
- Playwright created isolated collector/lot data in the Docker demo database as the existing suite already does; no demo collector/recycler record was edited to make tests pass.

## 11. Remaining defects and limitations

- Collector lot editing remains **NOT IMPLEMENTED** for the reasons in section 3.
- Incoming-lot filters/sorting are client-side over the recycler’s permitted API list; suitable for current data volume. Server-side paging/filtering would be a later scaling improvement.
- Admin audit API supports pagination only; no server-side action/actor filter exists yet. The new UI does not invent unsupported filters.
- Ledger adjustments can still be attached to any lot with a selected recycler under the existing backend business rule; this is documented and append-only, but a more explicit “completed lot only” rule may be considered with product review.
- Payment records remain statements only; no money transfer or bank verification is performed, by design.
- Tamil text added in this pass has not had native-speaker review.

## 12. Recommended Day 4 priorities

1. Design and implement safe collector lot editing with an explicit pre-acceptance state rule, ownership checks, edit-history migration and regression tests for offers/handovers.
2. Consider server-side filtering/pagination for recycler incoming lots if lot volume grows.
3. Add optional server-side audit filters (action, actor, date) only after defining indexes and tests.
4. Native Tamil review and final UI copy review for new screens.
5. Re-run final demo rehearsal and deployment/backup checks on the target host without changing the locked AI threshold.
