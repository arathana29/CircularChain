# CircularChain — Day 6: Final Quality Assurance and Demo Readiness Report

Date: 2026-12-17

Labels used: **PASS**, **FAIL**, **NOT VERIFIED**.

## 1. Summary of work completed

- Reviewed English/Tamil translations and fixed clear terminology defects plus hardcoded labels.
- Performed a real PostgreSQL backup and an isolated restore drill into a temporary container.
- Inspected the uploads volume and verified the media archive.
- Ran a role-based demo rehearsal with the existing demo accounts.
- Re-ran backend, frontend, Playwright and Python tests.
- Rebuilt and health-checked the four-service Docker stack.
- Updated README, demo checklist, earlier day reports, backup notes and the Tamil review handover.
- Created this Day 6 report.

No database reset, truncation, volume deletion, applied-migration edit, AI model change, ledger
rule change, financial behaviour change or Git/GitHub operation was performed.

## 2. Tamil language review findings

Automated check result:

- English keys: 810.
- Tamil keys: 810.
- Missing or extra keys: 0.
- Interpolation placeholder mismatches: 0.
- **PASS**.

Technical fixes made:

- Replaced the wrong Tamil term `விவசாயி` (farmer) with `சேகரிப்பாளர்` (collector) in 7 keys:
  `status.PENDING_CONFIRMATION`, `recycler.waitingCollector`,
  `recycler.collectorRejected`, `recycler.submittedPending`,
  `recycler.collectorConfirmedAt`, `recycler.twoSidedHint`, `handover.paymentDisclaimer`.
- Standardised the inconsistent Tamil ledger term `லெட்ஜர்` to `பேரேட்டு` in 4 keys:
  `edit.confirmText`, `lots.editBlockedHint`, `privacy.retentionText`,
  `privacy.closureText`.
- Added missing translations for hardcoded labels: latitude, longitude, menu, main navigation,
  quick navigation, session-check loading text and payment-reference placeholder.

Native Tamil review: **NOT VERIFIED**. This was not a native-speaker review.

Translations that still need human confirmation (also listed in
`docs/redesign/TAMIL_REVIEW.md`):

- All 810 Tamil strings, especially the 7 collector-term fixes and 4 ledger-term changes.
- New labels: `newLot.latitude`, `newLot.longitude`, `common.menu`, `common.mainNav`,
  `common.quickNav`, `auth.checkingSession`, `recycler.paymentReferencePlaceholder`.
- AI wording: `ai.*`, `lot.aiSuggestion`, `lot.aiDisclaimer`, `newLot.analysing`,
  `admin.aiTitle`, `admin.aiSub`.
- Price and matching wording: `price.insufficient`, `price.provenance`, `price.neverFinal`,
  `matches.distanceNote`.
- Errors and offline/sync messages: `errors.*`, `offline.*`, `sync.*`.
- Safety copy: `safety.*` (needs a safety reviewer as well as a translator).
- Privacy and legal draft text: `privacy.*`.
- Technical terms such as IndexedDB, UUID, ledger, percentile, transport cost and confidence.

## 3. Database backup details

- Method: `scripts/backup.sh` using `pg_dump` plain format piped through gzip.
- Database backup file: `backups/circularchain-20261217-094258.sql.gz`.
- Database backup size: 124,261 bytes.
- Uploads archive: `backups/uploads-20261217-094258.tar.gz` (61,850,922 bytes).
- Checksum file: `backups/circularchain-20261217-094258.sql.gz.sha256` (contains both archives).
- Checks:
  - `gzip -t`: **PASS**.
  - Dump contains schema (`CREATE TABLE` count: 23): **PASS**.
  - Backup file non-empty and checksum written: **PASS**.
  - Uploads archive readable, 47 entries including `uploads/lots/...`: **PASS**.
- Live row counts recorded before backup: account 79, lot 66, handover 40, ledger_entry 43,
  audit_event 1243, price_record 61, media_record 43, Flyway V11.
- Script defect found and fixed: `backup.sh` used `grep -q` with `set -o pipefail`; `grep -q`
  closed the pipe early and caused a false failure. The script now reads the whole dump before
  checking for `CREATE TABLE`.

## 4. Isolated restore verification results

- Restore target: temporary container `circularchain-restore-check` using
  `postgres:16-alpine`, tmpfs storage only, no published port, no bind or named volume.
- Live database was not used as the restore target. Existing Docker volume was not reused or
  deleted.
- Restore command used `psql --set ON_ERROR_STOP=1`.
- Restore result: **PASS**.
- Restored row counts matched the live baseline exactly:
  - account 79, lot 66, handover 40, ledger_entry 43, audit_event 1243, price_record 61,
    media_record 43, recycler_offer 40, lot_edit_history 17.
- Flyway state: latest version **11**, success true. **PASS**.
- Representative records:
  - Demo accounts `9000000000` ADMIN active, `9000000001` COLLECTOR active,
    `9876500001` RECYCLER active: **PASS**.
  - Lot statuses present: COMPLETED 29, DISPUTED 11, MATCHED 1, SYNCED 25.
  - `trg_ledger_entry_immutable` trigger present.
- Temporary container removed after verification. No live data was changed by the restore test.

## 5. Media backup assessment

- Uploaded photos are stored in the `uploads` Docker volume, not in PostgreSQL. They require a
  separate backup: **PASS**.
- The backup script created and checksummed the uploads archive: **PASS**.
- A full media restore into a separate environment was **NOT VERIFIED**. The archive was only
  listed and checksum-checked; existing uploads were not modified or extracted over live files.
- Safe procedure is documented in `docs/BACKUP.md`: back up the uploads volume with the
  database; restore into a temporary location or replacement volume first; never overwrite
  existing uploads during a drill.

## 6. Collector demo rehearsal results

Account used for the direct browser rehearsal: existing demo collector `9000000001`.
Created records are listed at the end of this section.

| Item | Status | Evidence |
| --- | --- | --- |
| Login, logout and dashboard | PASS | Real browser login/logout, dashboard greeting and session |
| Create new lot | PASS | Created lot #73 |
| Upload photograph | PASS | Photo uploaded and visible |
| AI material suggestion | PASS | Real inference returned PCB with model `etid-v1` |
| Human confirmation or correction | PASS | Confirmed PCB; correction flow also passed in Playwright |
| My Lots and lot details | PASS | Lot #73 opened with journey and photo |
| Eligible lot editing and edit history | PASS | Weight 10 → 11 kg edit; history row visible |
| Matching and recycler selection | PASS | GreenLoop E-Recyclers selected |
| Selection cancellation | PASS | Cancelled through Change/Confirm, then re-selected |
| Handover submission | PASS | Recycler submitted 11 kg at ₹210/kg |
| Collector confirmation | PASS | Lot #73 became COMPLETED |
| Earnings and receipt | PASS | ₹2,310 earning row; receipt confirmation visible |
| Payment record and receipt confirmation | PASS | UPI reference `DAY6-UPI-REHEARSAL`; collector confirmed receipt |
| Offline lot creation | PASS | Lot #74 saved in IndexedDB and queued |
| Failed synchronization handling | PASS | Simulated 500 kept the lot queued as FAILED with Retry now; no server lot created |
| Retry, sync and duplicate protection | PASS | Retry synced lot #74; replaying the same client UUID kept one lot |
| Missing location handling | PASS | Lot #74 has no location; matches page shows "Add a location to this lot first." |

Created records:

- Lot #73: completed PCB lot, 11 kg, ₹210/kg, ₹2,310, payment UPI/PAID reference
  `DAY6-UPI-REHEARSAL`, collector `9000000001`, recycler `9876500001`.
- Lot #74: synced Cable lot, 5 kg, no location, notes `DAY6 offline no-location`.
- Admin ledger adjustment on lot #73: -₹1, reason `DAY6 demo rehearsal adjustment`.
- Playwright also created isolated test accounts, lots, materials, prices, offers, handovers
  and audit rows in the demo database as part of the automated regression suite. No existing
  rows were deleted to remove them.

## 7. Recycler demo rehearsal results

| Item | Status | Evidence |
| --- | --- | --- |
| Login, logout and dashboard | PASS | Demo recycler `9876500001` |
| Incoming lots | PASS | Lot #73 visible with photo, address, collector and weight |
| Search, filters and sorting | PASS | Playwright search, material/status/weight filters, sort and clear |
| Lot details | PASS | Card details and confirm page |
| Offer submission | PASS | Offer ₹205/kg sent |
| Offer acceptance | PASS | Lot accepted |
| Offer rejection | PASS | Playwright isolated lot rejection and collector re-selection |
| Handover workflow | PASS | Submitted 11 kg at ₹210/kg; collector later confirmed |
| Payment record | PASS | UPI/PAID with reference |
| Transaction history | PASS | Own row visible; disclaimer shown |
| Private-record access restrictions | PASS | Own-history API has no collector phone or address; other recycler gets 403; Playwright ownership checks passed |

## 8. Admin demo rehearsal results

| Item | Status | Evidence |
| --- | --- | --- |
| Login, logout and dashboard | PASS | Demo admin `9000000000` |
| User management and activation controls | PASS | Playwright isolated user deactivate/reactivate; self-deactivation blocked |
| Recycler approval and rejection | PASS | Playwright isolated recycler approval and rejection; demo recycler state was not changed |
| Material management | PASS | Browser create/edit/validation/deactivate on isolated test material |
| Price management | PASS | Browser validation/create/refresh on isolated test price |
| Transaction monitoring | PASS | Transactions page loaded; lot #73 row visible with amounts |
| Audit logs | PASS | Audit page shows `LEDGER_ADJUSTMENT` |
| Ledger adjustment and confirmation | PASS | -₹1 adjustment on lot #73; confirmation dialog and audit row |
| Validation and duplicate-submission protection | PASS | Backend tests cover request id replay/conflict; frontend tests cover form confirmation and busy guard |

## 9. Cross-role security verification

| Check | Status | Evidence |
| --- | --- | --- |
| Direct URL access restrictions | PASS | Playwright protected-route checks |
| Role-based authorization | PASS | Collector/recycler/admin 403 and redirect checks |
| Ownership checks | PASS | API security test: other recycler gets 403; own-only history |
| Session persistence after refresh | PASS | Browser refresh tests and admin persistence checks |
| Invalid token handling | PASS | Missing/invalid token gets 401; Playwright checks |
| Expired token browser flow | NOT VERIFIED | Not tested with a deliberately expired access token in the browser |
| Error handling and loading states | PASS | Error states and retry checks passed on tested pages |
| No duplicate submissions | PASS | Stable request ids, idempotent sync/adjustment/edit tests |
| No unhandled browser errors | PASS | Final Playwright run: no unhandled errors; expected offline/500 failures explicitly allowed |

## 10. Responsive UI review

- Automated browser checks ran at 390, 768, 1024 and 1280 px across public pages, login and
  registration, collector pages, recycler pages and admin pages.
- English and Tamil were checked on public pages, login/registration, edit flow, recycler
  incoming/history, admin management pages, ledger adjustment and audit.
- Checks covered horizontal page overflow, clipped buttons/headings, mobile navigation,
  sidebar, filters, tables and confirmation dialogs at 390 px.
- Final Playwright result: **23 passed**.
- Data-heavy tables use horizontal scroll wrappers on small screens.
- A manual visual screenshot review was not performed; this was an automated layout check.

## 11. Documentation changes

- Rewrote `README.md`: purpose, features, stack, architecture, prerequisites, environment,
  startup/shutdown, demo accounts, database/Flyway, AI profile, English/Tamil, offline,
  testing, backup and known limitations.
- Updated `docs/DEMO-CHECKLIST.md`: presentation collector account, AI caveat, safe shutdown,
  limitations and simulated/real capabilities.
- Created missing `docs/DAY-1-REPORT.md` as an honest reconstructed baseline.
- Added later-status notes to `docs/DAY-2-REPORT.md`, `docs/DAY-3-REPORT.md`,
  `docs/DAY-4-REPORT.md` and `docs/DAY-5-REPORT.md`.
- Updated `docs/BACKUP.md` with the Day 6 drill and script fix.
- Updated `docs/redesign/TAMIL_REVIEW.md` with 810-key scope and Day 6 fixes.
- Created `docs/DAY-6-REPORT.md`.

No secrets or environment values were added to documentation.

## 12. Final automated test results

| Suite | Result | Status |
| --- | --- | --- |
| Backend Maven | 114 passed, 0 failed, 0 errors | PASS |
| Frontend unit tests | 41 passed, 0 failed (10 files) | PASS |
| Production frontend build | Built successfully | PASS |
| Playwright | 23 passed, 0 failed | PASS |
| Python inference | 12 passed, 0 failed | PASS |
| English/Tamil parity | 810 keys each, 0 placeholder mismatches | PASS |
| Docker Compose config | Valid | PASS |

Commands used after final code changes:

- Backend: `mvn -B test -Dspring.datasource.url=jdbc:postgresql://circularchain-db:5432/circularchain_test`
  inside a Maven container on the project Docker network, against `circularchain_test`.
- Frontend: `npm test`, `npm run build`, `npx playwright test`.
- Python: pytest inside the built `circularchain-inference` image with tests mounted read-only.
- Compose: `docker compose --profile ai config --quiet`.

## 13. Docker and database health

- Docker Compose configuration: **PASS**.
- All four containers healthy:
  - `circularchain-db`
  - `circularchain-backend`
  - `circularchain-frontend`
  - `circularchain-inference`
- Frontend loads at `http://localhost:8081`: **PASS**.
- `/api/health`: `{"status":"UP","service":"circularchain","database":"UP"}`: **PASS**.
- Database connection: **PASS**.
- Flyway latest applied version: **11**: **PASS**.
- AI inference health: `modelLoaded=true`, model `mobilenet_v3_small`, version `etid-v1`:
  **PASS**. Real browser suggestion returned PCB with `etid-v1`.
- Authentication for Collector, Recycler and Admin demo accounts: **PASS**.
- Data preservation:
  - Backup baseline counts were preserved in the restored copy: **PASS**.
  - Live counts increased after rehearsal/tests; no existing rows were deleted or reset.
  - Demo account states and PINs were not changed; all three demo accounts remained active and
    authenticated.
- No unnecessary dependencies or architectural changes were added.

## 14. Defects fixed

1. `scripts/backup.sh`: fixed false failure caused by `grep -q` with `pipefail`.
2. Tamil translations: fixed 7 wrong collector terms and 4 inconsistent ledger terms.
3. Hardcoded English labels: latitude/longitude, loading text, menu/navigation aria labels and
   payment reference placeholder now use translations.
4. Playwright monitor: ignored navigation-cancelled requests (`net::ERR_ABORTED`) while keeping
   HTTP and real request failure checks.
5. Playwright price test: made the test price source unique per run so the test does not match
   older test records.

## 15. Unresolved issues

- Native Tamil review remains pending: **NOT VERIFIED**.
- AI model field validation and commercial licensing review remain pending: **NOT VERIFIED**.
- Privacy notice legal review remains pending: **NOT VERIFIED**.
- Expired-token browser flow was not separately tested: **NOT VERIFIED**.
- Full media restore into a separate environment was not performed: **NOT VERIFIED**.
- Some server-generated validation errors remain English-only in the UI.
- Ledger adjustment status rule (selected recycler required, completed-only not enforced) is
  still an open product decision; no behaviour was changed.
- Automated tests leave isolated test records in the demo database, including active `E2EQA`
  test materials from earlier runs. They were left in place to respect the no-deletion rule.
- Off-host backup copy, scheduling and production TLS deployment were not performed here.

## 16. Manual tasks requiring attention

1. Have a native Tamil speaker review `frontend/src/i18n/ta.json`, starting with the list in
   section 2 and `docs/redesign/TAMIL_REVIEW.md`.
2. Complete privacy/legal review of `docs/PRIVACY.md` and consent text.
3. Complete field-photo validation and commercial licensing review for the AI model before any
   public or commercial use.
4. Decide the ledger adjustment rule with the product owner.
5. Copy backups off-host and test a full media restore on the target host.
6. Perform a final human visual rehearsal of the demo script on the presentation machine.

## 17. Final readiness assessment

- **Local live presentation/demo in English: PASS with conditions.** The stack is healthy, the
  core Collector, Recycler and Admin workflows passed both automated and direct demo rehearsal,
  AI inference works with the locked model, and backup/restore was proven in isolation.
- **Completely demo-ready for every audience: NOT VERIFIED.** Native Tamil review, expired-token
  browser handling and full media restore remain unverified.
- **Production readiness, public deployment, commercial AI licensing and bank integration:
  NOT VERIFIED / NOT CLAIMED.**
