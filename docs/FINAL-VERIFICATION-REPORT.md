# CircularChain — Day 7: Final Verification Report

Date: 2026-12-17

Labels used: **PASS**, **FAIL**, **PARTIAL**, **NOT VERIFIED**.

No database reset, truncation, volume deletion, applied-migration edit, AI model change,
ledger rule change, financial behaviour change or Git/GitHub operation was performed.
No password, JWT secret or environment value is recorded in this report.

## 1. Executive summary

Day 7 closed the outstanding items from `docs/DAY-6-REPORT.md` that could be closed by
code, tests and verification. The clear technical, security, privacy and UI defects were
fixed. The items that need a person or an external decision remain open and are listed as
**NOT VERIFIED** or pending human action.

Final automated results:

- Backend Maven: **114 passed, 0 failed, 0 errors** — PASS.
- Frontend unit tests: **41 passed, 0 failed** in 10 files — PASS.
- Frontend production build: built successfully inside Docker rebuild — PASS.
- Playwright: **25 passed, 0 failed** (23 from Day 6 plus 2 new expired-token tests) — PASS.
- Python inference tests: **12 passed, 0 failed** — PASS.
- English/Tamil parity: **810 keys each, 0 placeholder mismatches** — PASS.

Closed in Day 7:

- Session-expiry cleanup now removes the cached `cc_user` profile; queued IndexedDB lots are
  never deleted.
- Two permanent Playwright expired-token tests were added (refresh-once success and
  failed-refresh redirect/clear/no-loop).
- A real media restore drill passed: 43 archive files restored, checksums OK, DB counts
  matched the backup baseline, all 43 images decoded.
- Privacy export now includes `dataRequests`; erasure clears collector `state`, recycler
  `city/district/state`, and lot location/notes.
- Privacy notice text in docs and EN/TA was corrected (offline storage disclosure, accurate
  retention/backups, erasure scope, no false consent-withdrawal claim).
- Several UI layout, contrast, label and Tamil-input defects were fixed and checked with
  screenshots and computed assertions.

Still open (human/external):

- Off-host backup copy and scheduling.
- Native Tamil review.
- AI field validation with consented field photos.
- AI commercial licensing and legal review.
- Product-owner decision on the ledger adjustment rule.

## 2. Outstanding-item matrix (from Day 6)

| # | Day 6 item | Day 7 status | Evidence |
| --- | --- | --- | --- |
| 1 | Expired-token browser flow not tested | **PASS** | Two new Playwright tests; see section 3 |
| 2 | Full media restore not performed | **PASS** | Drill passed; see section 4 |
| 3 | Off-host backup copy/scheduling | **NOT VERIFIED** | No authorised destination; see section 5 |
| 4 | Native Tamil review | **NOT VERIFIED** | Machine-assisted only; see section 6 |
| 5 | AI field validation | **NOT VERIFIED** | No field photos; see section 7 |
| 6 | AI commercial licensing | **NOT VERIFIED** | Legal review open; see section 8 |
| 7 | Privacy notice legal review | **PARTIAL** | Text corrected; legal review still pending; see section 9 |
| 8 | Ledger adjustment rule | **NOT VERIFIED** | Open product decision; see section 10 |
| 9 | UI defects (layout/contrast/labels) | **PASS** | Screenshots + assertions; see section 11 |
| 10 | Automated test regression | **PASS** | See section 12 |
| 11 | Docker/DB health | **PASS** | See section 13 |

## 3. Expired-token evidence

Backend support (unchanged): `TokenService.rotate` rejects an expired/revoked refresh token
with 401; `JwtAuthFilter` rejects an expired access token. The frontend interceptor in
`frontend/src/services/api.js` tries one silent refresh, then on failure calls
`clearSession()` and dispatches `cc:session-expired`.

Day 7 change: `clearSession()` now also removes `cc_user`, so the cached profile no longer
survives a failed refresh. Queued lots in IndexedDB are never touched.

New permanent tests in `frontend/e2e/auth.spec.js` (describe `expired access token handling`):

- Test A — `expired access token refreshes once and the protected page loads`:
  - Registers an isolated collector through `/api/auth/register` (avoids the 10/min login
    rate limit).
  - Replaces the access token with a correctly signed JWT whose `exp` is one hour in the past
    (`makeExpiredAccessToken` in `frontend/e2e/helpers.js`, signed with the local JWT secret;
    the secret is read from `.env` and never logged).
  - Navigates in-app; the request returns 401, the interceptor refreshes once, the new token
    is stored, and the protected page loads. Asserts exactly one `/api/auth/refresh` call and
    that the token changed.
  - Result: **PASS**.

- Test B — `failed refresh redirects to login, clears the session and does not loop`:
  - Same isolated registration; access token replaced with an expired JWT and the refresh
    token replaced with an invalid string.
  - In-app navigation returns 401; the single refresh fails; the app redirects to `/login`,
    clears `cc_token`, `cc_refresh` and `cc_user`, and shows no protected page heading.
  - Waits 1.2 s to confirm there is no retry loop. Asserts exactly one refresh call.
  - Result: **PASS**.

Both tests pass with no unhandled page errors. Total Playwright count rose from 23 to 25.

## 4. Media restore evidence

A full media restore drill was performed into a temporary location. Live database and live
uploads were not modified.

- Archive: `backups/uploads-20261217-094258.tar.gz` (Day 6 backup).
- Files in archive: 43. Files restored: 43. Checksums: OK.
- Restored DB counts matched the backup baseline exactly: account 79, lot 66, handover 40,
  ledger_entry 43, audit_event 1243, media_record 43, price_record 61.
- All 43 restored image references resolved to files: 0 missing, 0 orphans.
- All 43 images decoded with Pillow: 31 PNG + 12 JPEG, 0 failures.
- Live DB/uploads left untouched; temporary restore resources cleaned up.

Result: **PASS**.

## 5. Off-host backup status

**NOT VERIFIED.** No authorised off-host destination exists. Local backup files exist in
`backups/` (SQL dump, uploads archive, checksum). The backup script and restore procedure are
documented in `docs/BACKUP.md`. Copying backups off-host, scheduling and testing a restore
on the target host remain human tasks.

## 6. Tamil status

Automated checks (from Day 6, unchanged in Day 7):

- English keys: 810. Tamil keys: 810. Missing/extra: 0. Placeholder mismatches: 0. PASS.

Day 7 changes:

- `docs/redesign/TAMIL_REVIEW.md` updated with a Day 7 section listing the 3 privacy keys
  changed (`privacy.offlineStorage`, `privacy.retentionText`, `privacy.closureText`).
- UI: Tamil hero band heading now fits at 390 px (padding/font-size/overflow-wrap rules).
- Tamil PIN placeholders use normal letter spacing via the `pin-input` class on Login,
  ChangePin, RegisterCollector and RegisterRecycler.

Native Tamil review: **NOT VERIFIED**. The text is machine-assisted. The full handover list
remains in `docs/redesign/TAMIL_REVIEW.md`.

## 7. AI field validation

**NOT VERIFIED.** No field photos have been collected. The protocol, consent template,
naming convention and evaluation script exist (`ai/docs/FIELD-VALIDATION.md`,
`ai/training/evaluate_field.py`). Day 7 added proposed acceptance criteria to
`ai/docs/FIELD-VALIDATION.md`. The model is unchanged: MobileNetV3 Small `etid-v1`, three
classes (BATTERY, CABLE, PCB), threshold 0.745773. No accuracy claim is made for field use.

## 8. AI licensing

**NOT VERIFIED.** `ai/docs/LICENCE-REVIEW.md` updated with a Day 7 checksum/status note.
Dataset rights (ETID, declared CC BY 4.0), third-party material, attribution,
redistribution, weight distribution and reference-embedding distribution remain open.
No commercial clearance exists. No weights or embeddings were redistributed.

## 9. Privacy findings

Day 7 changes to `backend/src/main/java/com/circularchain/service/PrivacyService.java`:

- Data export now includes `dataRequests`.
- Erasure clears collector `state`, recycler `city/district/state`, and lot
  `location/notes`. Recycler latitude/longitude remain because those columns are non-null.

Documentation and i18n:

- `docs/PRIVACY.md` and `docs/RETENTION.md` updated: offline browser storage disclosure,
  accurate retention/backups, erasure scope.
- `docs/BACKUP.md` updated with Day 7 media restore evidence.
- EN/TA privacy strings updated for 3 keys (offline storage, retention, closure). No false
  consent-withdrawal claim remains.

Legal review of the privacy notice: **NOT VERIFIED** (pending). The notice is a draft.

## 10. Ledger decision note

No change was made to ledger behaviour. The open product decision remains:

- Ledger adjustments are currently allowed when a lot has a selected recycler.
- Restricting adjustments to `COMPLETED` lots only is a pending product-owner decision.

Status: **NOT VERIFIED / pending product owner.** No behaviour was changed.

## 11. UI review

Defects fixed and verified by screenshots plus computed assertions (1280 px and 390 px):

1. Hero now stacks below 1080 px (CSS import order had overridden the rule); panel is full
   width at 390/768/1024 px.
2. Header primary button text is now white (`.public-links a.btn-primary { color: #fff; }`).
3. Tamil hero band heading fits at 390 px (mobile padding/font-size/overflow-wrap).
4. Sidebar user name and role are now separate block lines with ellipsis.
5. Admin sidebar shows `ADMIN` instead of `COLLECTOR`
   (`AppLayout.jsx` role label fixed to `t('auth.' + role.toLowerCase())`).
6. Audit table badges stay on one line; the table scrolls sideways.
7. Tamil PIN placeholders use normal letter spacing via the `pin-input` class on Login,
   ChangePin, RegisterCollector, RegisterRecycler.

Playwright `auth.spec.js` test 1 now asserts role labels for all three demo roles
(Collector, Recycler, Admin).

Screenshots reviewed: landing EN (1280), collector/recycler/admin dashboards (1280), admin
audit (1280), landing TA (390), login TA (390), collector lots/new lot (390), recycler lots
(390), admin audit/ledger (390). Admin sidebar confirmed `ADMIN`. Temporary review folder
deleted.

Result: **PASS**.

## 12. Automated tests

Final Day 7 runs:

| Suite | Result | Status |
| --- | --- | --- |
| Backend Maven | 114 passed, 0 failed, 0 errors | PASS |
| Frontend unit tests | 41 passed, 0 failed (10 files) | PASS |
| Frontend production build | Built successfully (Docker rebuild) | PASS |
| Playwright | 25 passed, 0 failed (23 + 2 new) | PASS |
| Python inference | 12 passed, 0 failed | PASS |
| English/Tamil parity | 810 keys each, 0 placeholder mismatches | PASS |

Commands used:

- Backend: Maven container on `circularchain_default`, DB `circularchain_test`, host `~/.m2`.
- Frontend: `npm test`, `npm run build`, `npx playwright test`.
- Python: pytest inside the built `circularchain-inference` image.
- Compose: `docker compose --profile ai config --quiet`.

No test was weakened to make it pass. Login rate limit (10/min) was avoided in the new
expired-token tests by using registration sessions.

## 13. Docker/DB health

Final Day 7 stack state (rebuilt, all four containers healthy):

- `circularchain-db`, `circularchain-backend`, `circularchain-frontend`,
  `circularchain-inference`: healthy.
- App: `http://localhost:8081`.
- `/api/health`: `{"status":"UP","service":"circularchain","database":"UP"}`.
- Flyway latest version: 11.
- Inference health: `modelLoaded=true`, `modelVersion=etid-v1`, classes BATTERY/CABLE/PCB.

Final live counts after the last browser run: account 115, lot 88, handover 61,
ledger_entry 64, audit_event 1722, media_record 54, price_record 70, recycler_offer 61,
lot_edit_history 28. Lot statuses: COMPLETED 40, DISPUTED 21, MATCHED 1, SYNCED 26. All
increased from the pre-Day-7 baseline; no rows were deleted.

Note: Docker was not running at the time this report was written; the values above are the
recorded final Day 7 results. Re-run `docker compose --profile ai up --build -d` to restart.

## 14. Defects fixed in Day 7

1. `frontend/src/services/api.js`: `clearSession()` now removes `cc_user`; refresh-failure
   path and direct 401 path both use it. Queued lots remain in IndexedDB.
2. `frontend/src/layouts/AppLayout.jsx`: sidebar role label fixed to
   `t('auth.' + role.toLowerCase())` so admin shows `ADMIN`.
3. `frontend/src/styles/components.css`: hero stacking at <=1080 px; white primary button
   text; audit badge nowrap + horizontal scroll; Tamil band mobile padding/font; `pin-input`
   letter spacing.
4. `frontend/src/styles/layout.css`: `.user-name`/`.user-role` as block lines with ellipsis.
5. `frontend/src/pages/Login.jsx`, `ChangePin.jsx`, `RegisterCollector.jsx`,
   `RegisterRecycler.jsx`: added `pin-input` class.
6. `backend/src/main/java/com/circularchain/service/PrivacyService.java`: export includes
   `dataRequests`; erasure clears extra fields.
7. `frontend/src/i18n/en.json`, `ta.json`: 3 privacy strings updated.
8. `docs/PRIVACY.md`, `docs/RETENTION.md`, `docs/BACKUP.md`: corrected disclosures.
9. `docs/redesign/TAMIL_REVIEW.md`: Day 7 section with 3 privacy keys.
10. `ai/docs/FIELD-VALIDATION.md`: proposed acceptance criteria.
11. `ai/docs/LICENCE-REVIEW.md`: Day 7 checksum/status note.
12. `frontend/e2e/auth.spec.js`: 2 expired-token tests; role-label assertions.
13. `frontend/e2e/helpers.js`: `makeExpiredAccessToken`.

## 15. Files changed

Backend:
- `backend/src/main/java/com/circularchain/service/PrivacyService.java`

Frontend:
- `frontend/src/services/api.js`
- `frontend/src/layouts/AppLayout.jsx`
- `frontend/src/styles/components.css`
- `frontend/src/styles/layout.css`
- `frontend/src/pages/Login.jsx`
- `frontend/src/pages/ChangePin.jsx`
- `frontend/src/pages/RegisterCollector.jsx`
- `frontend/src/pages/RegisterRecycler.jsx`
- `frontend/src/i18n/en.json`
- `frontend/src/i18n/ta.json`
- `frontend/e2e/auth.spec.js`
- `frontend/e2e/helpers.js`

Documentation:
- `docs/PRIVACY.md`
- `docs/RETENTION.md`
- `docs/BACKUP.md`
- `docs/redesign/TAMIL_REVIEW.md`
- `ai/docs/FIELD-VALIDATION.md`
- `ai/docs/LICENCE-REVIEW.md`
- `docs/FINAL-VERIFICATION-REPORT.md` (this file)
- `README.md`
- `docs/DEMO-CHECKLIST.md`

No migration, database record, Docker volume or upload was changed.

## 16. Human actions required

1. Copy backups off-host and schedule them; test a full media restore on the target host.
2. Have a native Tamil speaker review all 810 strings, starting with
   `docs/redesign/TAMIL_REVIEW.md`.
3. Complete field-photo validation (about 150 consented photos) and run
   `ai/training/evaluate_field.py`.
4. Complete legal review of `docs/PRIVACY.md` and the AI licensing review in
   `ai/docs/LICENCE-REVIEW.md`.
5. Decide the ledger adjustment rule (selected-recycler vs completed-only) with the product
   owner.
6. Perform a final human visual rehearsal of the demo on the presentation machine.

## 17. Local demo readiness

**PASS with conditions.** The stack is healthy, core Collector/Recycler/Admin workflows pass
automated and direct rehearsal, AI inference works with the locked model, backup/restore is
proven in isolation, expired-token handling is tested, and media restore passed. Tamil review,
field validation, commercial licensing, legal review, off-host backup and the ledger rule
remain open but do not block a local English demo.

## 18. Production readiness

**NOT VERIFIED / NOT CLAIMED.** This is a local Docker demo, not a public deployment.
Production readiness, public deployment, commercial AI licensing and bank integration are not
claimed. Tokens remain in `localStorage`; dependency advisories remain; no TLS/proxy
production stack was exercised here.
