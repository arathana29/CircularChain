# CircularChain — Complete Website Implementation and Verification

Date: 2026-12-20

Labels used for each feature:

- **COMPLETED AND VERIFIED** — implemented and confirmed by a check run now or by recorded evidence named in this report.
- **IMPLEMENTED BUT NOT VERIFIED** — code exists and compiles/builds, but the runtime path was not executed in this pass.
- **INCOMPLETE** — a required part is missing.
- **BLOCKED** — an external or technical constraint stops verification now.
- **REQUIRES HUMAN ACTION** — a person, reviewer or owner must decide or act.

Scope rule followed in this pass: no database reset or deletion, no `docker compose down -v`, no
Docker volume or upload deletion, no edit of Flyway migrations V1–V11, no AI model/weight/
threshold change, no demo credential change, no Git commit/push/branch, no deployment, no cloud
account. Docker Desktop was not running during this pass, so the live stack was not started or
rebuilt. Live results below are separated from recorded Day 7 results.

---

## 1. Executive summary

The application code covers the full Collector, Recycler and Admin flows, the AI suggestion
flow, signed private image access, offline queue with duplicate prevention, English/Tamil UI,
and production-style Docker configuration. A previous full runtime pass on 17 December 2026
(Day 7) recorded: backend 114 tests, frontend 41 unit tests, Playwright 25 tests, Python 12
tests passed, production build passed, all four containers healthy, Flyway version 11, AI
`etid-v1` loaded, and a media restore drill passed.

This pass closed four remaining gaps:

1. Image storage now uses one `StorageService` interface for store, read, exists and delete.
   `MediaController`, `MediaService` (erasure/retention) and `HttpLotImageInference` no longer
   read or delete local paths directly. A future object-storage adapter can be added behind the
   same interface without changing database paths or signed URLs.
2. Signed photo URLs now resolve against `VITE_API_BASE_URL` when the API is on another origin.
3. The photo picker now accepts only JPEG and PNG, matching the backend validation (WebP removed).
4. A static-host configuration (`frontend/vercel.json`) and deployment documentation for split
   hosting, same-origin proxying and a future cloud storage adapter were added.

Checks run today:

| Check | Result | Status |
| --- | --- | --- |
| Frontend unit tests (`npm test`) | 44 passed, 0 failed in 11 files (41 previous + 3 new media URL tests) | COMPLETED AND VERIFIED |
| Frontend production build (`npm run build`) | Built successfully; PWA service worker generated (71 precache entries) | COMPLETED AND VERIFIED |
| Backend compile + non-database unit tests | 39 passed, 0 failed, 0 errors across 6 test classes (includes 3 new storage tests) | COMPLETED AND VERIFIED |
| Docker Compose config (`docker compose config --quiet`) | Exit 0 (default and `ai` profile) | COMPLETED AND VERIFIED |
| Backend tests that need PostgreSQL (integration/web) | Not run: Docker daemon stopped, test database unavailable. `LotServiceTest` failed to start its Spring context for this reason only | BLOCKED |
| Playwright browser tests | Not re-run today; stack not running. Day 7 recorded 25 passed | BLOCKED today / recorded |
| Python inference tests | Not re-run today; no local Python and Docker daemon stopped. Day 7 recorded 12 passed | BLOCKED today / recorded |
| Live app, `/api/health`, Flyway version, AI health | Not re-run today; Docker daemon stopped. Day 7 recorded healthy at version 11 and `etid-v1` | BLOCKED today / recorded |
| Git operations / deployment / database changes | None performed | COMPLETED AND VERIFIED (no change) |

No essential application feature was found missing in code. The remaining gaps are runtime
verification blocked by the stopped Docker daemon and the human/legal items in sections 17–19.

---

## 2. Features already complete

| Feature | Evidence | Status |
| --- | --- | --- |
| Collector registration, login, logout, PIN change, profile | `AuthService`, `AuthController`, `AuthContext`, `Login.jsx`, `RegisterCollector.jsx`, `ChangePin.jsx`; Day 7 backend and Playwright runs | COMPLETED AND VERIFIED (recorded Day 7) |
| Recycler registration, login/logout, profile, admin approval/rejection, restrictions | Public registration sets `authorized=false`; matching filters `active && authorized`; admin approve/reject endpoints audited | COMPLETED AND VERIFIED (recorded Day 7) |
| Admin protected login, no public admin registration | `/api/admin/**` requires ADMIN; no public admin registration endpoint; seeded admin only in demo profile with `mustChangePin` | COMPLETED AND VERIFIED (code + Day 7 tests) |
| Collector dashboard, lots, edit, edit history, matches, selection, offers, handover confirmation, earnings, receipts | `LotService`, `HandoverService`, collector pages; Day 7 Playwright workflow | COMPLETED AND VERIFIED (recorded Day 7) |
| Recycler dashboard, incoming lots, search/filter/sort, offers, accept/reject, handover submit, payment record, history, prices | `RecyclerService`, `HandoverService`, recycler pages; Day 7 tests | COMPLETED AND VERIFIED (recorded Day 7) |
| Admin dashboard, users, recycler approvals, materials, prices, transactions, audit log, ledger adjustment | `AdminService`, admin pages, `AdminOperationsSecurityTest`; Day 7 browser checks | COMPLETED AND VERIFIED (recorded Day 7) |
| AI suggestion `etid-v1` (BATTERY, CABLE, PCB), unknown rejection, human confirmation/correction, failure handling | `HttpLotImageInference`, `AiPredictionService`, `AiSuggestion.jsx`; model checksums unchanged; Day 7 inference health `modelLoaded=true`, `modelVersion=etid-v1` | COMPLETED AND VERIFIED (model + code); field accuracy REQUIRES HUMAN ACTION |
| Image upload validation, signed private access, ownership, tombstones | `LocalFileStorageService`, `MediaUrlService`, `MediaController`, `MediaService`; Day 7 `MediaOwnershipTest` and media restore drill | COMPLETED AND VERIFIED (recorded Day 7); refactor compiled and unit-tested today |
| Offline queue, offline photos, retry, duplicate prevention, session expiry keeps queue | `db.js`, `sync.js`, `useSync.js`, `NewLot.jsx`, `MyLots.jsx`; Day 7 Playwright offline and expired-token tests | COMPLETED AND VERIFIED (recorded Day 7) |
| English/Tamil keys and layout | 810 keys each, 0 placeholder mismatches (Day 7); Tamil layout fixes recorded Day 7 | COMPLETED AND VERIFIED for parity; native Tamil quality REQUIRES HUMAN ACTION |
| Payments as recorded receipts, no gateway | `HandoverService`, `Payment` entities, UI wording; no payment provider code | COMPLETED AND VERIFIED |
| PWA service worker and manifest | `vite-plugin-pwa`; today's build generated `dist/sw.js` with 71 precache entries | COMPLETED AND VERIFIED (build); live HTTPS behaviour IMPLEMENTED BUT NOT VERIFIED |

---

## 3. Features fixed in this pass

| # | Defect | Fix | Evidence | Status |
| --- | --- | --- | --- | --- |
| 1 | Cloud storage could not be added cleanly: `MediaController`, `MediaService` and `HttpLotImageInference` read or deleted local files directly, while `StorageService` had only `storeImage` | Added `read`, `exists`, `delete` to `StorageService`; implemented them safely in `LocalFileStorageService`; routed all three callers through the interface | Backend compiles; `LocalFileStorageServiceTest` 3 tests pass | COMPLETED AND VERIFIED (unit); live server not started |
| 2 | Split-origin deployment broke photos: `photoUrl()` left `/api/media?...` relative even when `VITE_API_BASE_URL` was set | `photoUrl()` now prefixes `VITE_API_BASE_URL` (no trailing slash) for relative paths; absolute/blob/data URLs unchanged | `photoUrl.test.js` 3 tests pass; frontend build passes | COMPLETED AND VERIFIED |
| 3 | Photo picker offered WebP, but the backend rejects WebP | File picker `accept` changed to `image/jpeg,image/png` | Code inspection; frontend build passes | COMPLETED AND VERIFIED (code); browser upload not re-run |
| 4 | No static-host config existed for Vercel (SPA fallback, headers, cache rules) | Added `frontend/vercel.json` with SPA rewrite, security headers and cache headers; documented same-origin rewrite and cross-origin CSP steps | File created; `npm run build` passes | IMPLEMENTED BUT NOT VERIFIED on Vercel (no deployment by rule) |
| 5 | Deployment documentation did not describe split hosting, env checklist or the storage adapter path | Extended `docs/DEPLOYMENT.md` sections 10–13; updated `.env.example` and `frontend/.env.example` comments | File inspection | COMPLETED AND VERIFIED (documentation) |
| 6 | Demo guide had a long script but no compact 9-step sequence | Added a short 9-step sequence to `docs/DEMO-CHECKLIST.md` covering the requested flow | File inspection | COMPLETED AND VERIFIED (documentation) |

No other feature was found to be a dummy button or placeholder during this pass. The earlier
Day 7 browser review recorded all pages, buttons and forms working; no dead controls were found
in route/page source inspection now.

---

## 4. Files changed

Backend:
- `backend/src/main/java/com/circularchain/storage/StorageService.java` — added `read`, `exists`, `delete`.
- `backend/src/main/java/com/circularchain/storage/LocalFileStorageService.java` — implemented the new methods with path confinement.
- `backend/src/main/java/com/circularchain/controller/MediaController.java` — streams bytes through `StorageService`.
- `backend/src/main/java/com/circularchain/service/MediaService.java` — deletes through `StorageService`.
- `backend/src/main/java/com/circularchain/ai/HttpLotImageInference.java` — reads image bytes through `StorageService`.
- `backend/src/main/java/com/circularchain/ai/AiInferenceConfig.java` — injects `StorageService` into the HTTP adapter.
- `backend/src/test/java/com/circularchain/ai/HttpLotImageInferenceTest.java` — passes a test storage stub (tests unchanged in meaning).
- `backend/src/test/java/com/circularchain/storage/LocalFileStorageServiceTest.java` — new unit tests for read/exists/delete and path traversal.

Frontend:
- `frontend/src/utils/format.js` — `photoUrl` resolves relative media URLs against `VITE_API_BASE_URL`.
- `frontend/src/components/PhotoUpload.jsx` — JPEG/PNG only.
- `frontend/src/test/photoUrl.test.js` — new unit tests.
- `frontend/vercel.json` — new static-host config.
- `frontend/.env.example` — documented `VITE_API_BASE_URL` and CSP requirement.

Configuration and documentation:
- `.env.example` — storage comment notes the `StorageService` adapter path.
- `docs/DEPLOYMENT.md` — added sections 10–13.
- `docs/DEMO-CHECKLIST.md` — added the short 9-step sequence.
- `README.md` — status and documentation links updated.
- `docs/COMPLETE-WEBSITE-VERIFICATION.md` — this report.

No other files were modified in this pass. Pre-existing uncommitted changes from earlier sprints were left as they were.

---

## 5. Database migrations added

None. No migration was added, edited or executed in this pass. Migrations remain `V1`–`V11`
with `V11__lot_edit_history_and_version.sql` as the latest. No database record, volume or
upload was changed. The live schema version was not re-queried today because Docker was stopped;
Day 7 recorded Flyway version 11.

---

## 6. Authentication verification

| Check | Evidence | Status |
| --- | --- | --- |
| Collector registration and login | `AuthFlowTest`, Playwright `auth.spec.js`, Day 7 run | COMPLETED AND VERIFIED (recorded Day 7) |
| Recycler registration and admin approval/rejection | `AuthService`, `AdminService`, Day 7 tests | COMPLETED AND VERIFIED (recorded Day 7) |
| Admin protected login; no public admin registration | `SecurityConfig`, `DataSeeder` (demo only) | COMPLETED AND VERIFIED (code + Day 7 tests) |
| Logout, session refresh, expired token handling | `TokenService`, `api.js`, 2 Playwright expired-token tests (Day 7) | COMPLETED AND VERIFIED (recorded Day 7) |
| PIN change and lockout | `AuthLockoutTest`, `ChangePin.jsx` | COMPLETED AND VERIFIED (recorded Day 7) |
| Role access boundaries | `SecurityConfig`, `AdminOperationsSecurityTest`, direct URL checks (Day 5/7) | COMPLETED AND VERIFIED (recorded Day 7) |
| Re-run of live login today | Not possible; Docker daemon stopped | BLOCKED today |

---

## 7. Collector verification

Collector features (create lot, photo, AI suggestion, manual confirm/correct, weight, location,
safe edit, status, offers, select/reject, handover, history, earnings, receipts, offline create
and sync) exist in the collector pages and `LotService`/`HandoverService`. The Day 7 Playwright
workflow and backend tests recorded these flows passing through the real backend and database.
The offline queue keeps the photo blob and retries idempotently with the unique `client_uuid`.
Status: **COMPLETED AND VERIFIED (recorded Day 7); live re-run today BLOCKED by stopped Docker.**

---

## 8. Recycler verification

Recycler features (dashboard, profile/approval visibility, incoming lots, search/filter/sort,
material and weight details, offers, accept/reject, handover, history, payment records, price
management, restrictions) exist in the recycler pages and `RecyclerService`. Unapproved
recyclers are excluded from matching and selection. Day 7 tests recorded these flows passing;
today the backend compiles and the matcher unit tests (8) pass. Live browser re-run today:
**BLOCKED**.

---

## 9. Admin verification

Admin features (dashboard statistics, user management, recycler approvals, materials, prices,
transactions, audit log, ledger adjustment with validation and confirmation, duplicate-request
protection) exist in the admin pages and `AdminService`. Day 7 recorded `AdminOperationsSecurityTest`
and browser checks passing. Ledger adjustments remain allowed when a lot has a selected recycler;
the decision to restrict them to `COMPLETED` lots only is still a product decision and was not
changed. Payment records represent recorded payments, not bank transfers. Live re-run today:
**BLOCKED**. Ledger rule: **REQUIRES HUMAN ACTION** (decision), current behaviour preserved.

---

## 10. AI verification

| Check | Result | Status |
| --- | --- | --- |
| Model identity preserved | `etid-v1`, MobileNetV3-Small, classes BATTERY/CABLE/PCB, threshold 0.745773; checksums matched the locked Day 7 record in the prior inspection | COMPLETED AND VERIFIED |
| Backend response validation and human authority | `HttpLotImageInferenceTest` 10 tests pass today; `AiPredictionServiceTest` 7 tests pass today | COMPLETED AND VERIFIED |
| Failure and unavailable handling | `UnavailableLotImageInference`, failure audits, UI unavailable/uncertain states; unit tests pass | COMPLETED AND VERIFIED |
| Image read path for inference | Refactored to `StorageService.read/exists`; compiles and adapter tests pass | COMPLETED AND VERIFIED (unit); live inference not run today |
| Live inference health and classification | Not run today; Docker stopped. Day 7 recorded `modelLoaded=true`, `modelVersion=etid-v1`, classes correct | BLOCKED today / recorded Day 7 |
| Real-world accuracy | No field photos collected | REQUIRES HUMAN ACTION |
| Commercial licensing and public weight distribution | Review open; weights remain private | REQUIRES HUMAN ACTION |

AI remains a suggestion only. The model was not retrained and no category was added.

---

## 11. Image storage verification

| Check | Result | Status |
| --- | --- | --- |
| Storage abstraction covers store, read, exists, delete | `StorageService` and `LocalFileStorageService` | COMPLETED AND VERIFIED |
| Path traversal and missing-file safety | `LocalFileStorageServiceTest` 3 tests pass today (read, exists, delete, traversal, outside-root protection) | COMPLETED AND VERIFIED |
| Media controller uses abstraction | `MediaController` reads through `StorageService`; compiles | COMPLETED AND VERIFIED (compile); browser media re-run not run today |
| Erasure/retention deletion uses abstraction | `MediaService` calls `storageService.delete`; `RetentionOperations` calls `MediaService.deleteFile` | COMPLETED AND VERIFIED (compile) |
| Signed URL contract and ownership unchanged | `/api/media` signing and record checks unchanged | COMPLETED AND VERIFIED (code) |
| Existing uploads preserved | No file, volume or record was touched in this pass | COMPLETED AND VERIFIED (no change) |
| Cloud object storage adapter | Not implemented; interface and documentation prepared | INCOMPLETE by design (future work) |
| Live upload/retrieve in browser today | Docker daemon stopped; Day 7 recorded upload, signed retrieval and restore drill passing | BLOCKED today / recorded Day 7 |

---

## 12. Offline synchronization verification

The IndexedDB queue, offline photo storage, retry/backoff, duplicate prevention
(`client_uuid` unique) and session-expiry preservation exist in `db.js`, `sync.js`, `useSync.js`
and `NewLot.jsx`. Day 7 recorded Playwright offline sync and expired-token tests passing. The
cross-origin sync path is prepared by `VITE_API_BASE_URL` and `vercel.json`, but was not tested
on a public host. Status: **COMPLETED AND VERIFIED (recorded Day 7 local); cross-origin path
IMPLEMENTED BUT NOT VERIFIED; live re-run today BLOCKED.**

---

## 13. English and Tamil verification

- English/Tamil key parity: 810 keys each, 0 missing/extra, 0 placeholder mismatches (Day 7
  recorded; the `i18n-parity` test ran again today as part of the frontend suite and passed).
- No translation key was added or changed in this pass, so parity is unchanged.
- Native Tamil review remains open (`docs/redesign/TAMIL_REVIEW.md`).
- Status: parity **COMPLETED AND VERIFIED**; native quality **REQUIRES HUMAN ACTION**.

---

## 14. Responsive design verification

Day 7 recorded screenshots and computed layout assertions at 1280 px and 390 px, including
dashboard, audit and ledger screens in English and Tamil, and fixed the hero stacking, button
contrast, sidebar, admin role label, audit badge and Tamil PIN input defects. This pass changed
no CSS or layout. A fresh visual review was not performed today (no running stack). Status:
**COMPLETED AND VERIFIED (recorded Day 7); fresh visual check not run today (BLOCKED by stopped
Docker).**

---

## 15. Automated test results

Today (2026-12-20):

| Suite | Command | Result |
| --- | --- | --- |
| Frontend unit tests | `cd frontend && npm test` | **44 passed, 0 failed** in 11 files (3 new) |
| Frontend production build | `cd frontend && npm run build` | **Passed**; PWA generated `dist/sw.js`, 71 precache entries |
| Backend compile | Maven `test-compile` (offline) | **Passed**; 130 main files, 17 test files compiled |
| Backend non-DB unit tests | `mvn -o -B -Dtest=HttpLotImageInferenceTest,LocalFileStorageServiceTest,RecyclerMatcherTest,AiPredictionServiceTest,PriceEstimateServiceTest,PriceStatsServiceTest test` | **39 passed, 0 failed, 0 errors** |
| Docker Compose config | `docker compose config --quiet` and `--profile ai` | **Exit 0** for both |
| Backend PostgreSQL tests | `mvn test` with `LotServiceTest` attempted | Spring context could not start because the test database/Docker is unavailable; **not a code failure**. Not counted as passed. |
| Playwright / Python / live health | Not run (Docker daemon stopped) | **Not verified today** |

Recorded Day 7 (2026-12-17, `docs/FINAL-VERIFICATION-REPORT.md`): backend 114 passed, frontend
41 passed, Playwright 25 passed, Python 12 passed, production build passed, media restore drill
passed, all four containers healthy, Flyway version 11, inference `etid-v1` loaded.

No test was weakened or skipped to obtain a pass.

---

## 16. Local demonstration instructions

Start:

```bash
docker compose --profile ai up --build -d
```

Open `http://localhost:8081`; health is `http://localhost:8081/api/health`.
Safe stop: `docker compose --profile ai stop`. Remove containers only: `docker compose --profile ai down`.
**Never run `docker compose down -v`.**

Demo accounts (local demo only): Collector `9000000001` / `112233`; Recycler `9876500001` /
`123456`; Admin `9000000000` / `432100`. All existing demo credentials are unchanged.

Short 9-step sequence (full script in `docs/DEMO-CHECKLIST.md`):

1. Collector login (`9000000001` / `112233`).
2. New lot: PCB, photo, weight `12.5`, location, create.
3. AI suggestion appears; confirm or correct manually.
4. Find recycler → select top recycler → log in as recycler, send offer, accept.
5. Collector sees the lot Matched with the selected recycler.
6. Recycler **Confirm handover**: actual weight, final price, payment mode.
7. Collector **Confirm weight and price** → lot Completed.
8. Recycler **Record payment** → collector **I received this payment** → receipt confirmed.
9. Admin login → dashboard counters → **Audit** history.

The live stack was not started in this pass because Docker Desktop was not running. The
startup command, local `.env` demo settings, model files and backups were not changed. Local
demonstration usability today is **BLOCKED only by the stopped Docker daemon**; previously
recorded Day 7 status was PASS with conditions.

---

## 17. Future deployment requirements

Prepared in this pass: configurable `VITE_API_BASE_URL` and media origin handling, static-host
config, CORS via `CORS_ORIGINS`, env-based DB/AI/storage settings, `StorageService` abstraction,
HTTPS-compatible relative URLs, no hardcoded production secrets, database and internal AI ports
not published, and deployment documentation.

Still required before public deployment:

| Requirement | Status |
| --- | --- |
| Hosting for frontend, backend, database and AI as separate services (Vercel cannot host all) | Documented; REQUIRES HUMAN ACTION (provider/budget approval) |
| Always-on backend with at least 2 GB RAM or a VM | REQUIRES HUMAN ACTION |
| Production PostgreSQL with backups; Supabase Free is pilot-only | REQUIRES HUMAN ACTION |
| Cloud object storage adapter and migration of existing 43 files | INCOMPLETE (interface prepared) |
| Production secrets, `prod` profile, `SEED_ENABLED=false`, no demo accounts | Documented; REQUIRES HUMAN ACTION at deploy time |
| Production admin provisioning | Documented; REQUIRES HUMAN ACTION |
| Registration abuse prevention (edge rate limits, optional OTP/CAPTCHA), upload quota review | INCOMPLETE for public launch |
| HTTPS certificates and DNS | REQUIRES HUMAN ACTION |
| Off-host backup and schedule | REQUIRES HUMAN ACTION |
| Public deployment smoke test | BLOCKED until hosting exists; deployment not permitted in this pass |

---

## 18. Remaining human decisions

1. Hosting plan and budget (recommended free-first: Vercel Hobby static frontend + always-on VM
   backend/database/AI; strictly free PaaS is not reliable for public use).
2. Provider choice for PostgreSQL and private object storage.
3. Registration policy for a public pilot (open Collector signup with edge limits; Recycler
   signup with admin approval and manual authorization check).
4. Ledger adjustment rule: keep adjustments allowed after recycler selection (current) or
   restrict to `COMPLETED` lots only.
5. AI commercial licensing clearance and permission to distribute weights/embeddings.
6. Native Tamil review of all 810 strings.
7. Legal review of `docs/PRIVACY.md` and retention policy.
8. Field-photo validation for AI accuracy claims.
9. Off-host backup destination, schedule and restore test on the target host.

---

## 19. Known limitations

- AI suggestions are not authoritative and have no field validation; only BATTERY, CABLE and PCB
  are supported.
- Payments are recorded receipts, not bank transfers; there is no payment gateway.
- Tamil text is machine-assisted and has not been reviewed by a native speaker.
- Offline lots without location need a location before matching; matching and price checks need
  connectivity.
- Distance is a straight-line Haversine estimate × 1.3, not a real road route.
- Image storage is local filesystem only; cloud object storage is not implemented yet.
- The production single-VM stack and `frontend/vercel.json` were not executed on a public host.
- Backend integration tests, Playwright tests, Python tests and live health were not re-run today
  because Docker Desktop was not running; Day 7 recorded results are cited as historical evidence.
- Existing test accounts and records created by automated tests remain in the demo database by
  design and were not deleted.
- Local `.env` uses the demo profile and seeding; it must never be used on a public host.

---

## 20. Final completion status

| Area | Status |
| --- | --- |
| Local website code completeness (all roles, workflows, AI suggestion, media, offline, i18n) | COMPLETED AND VERIFIED (recorded Day 7 runtime; source inspected now) |
| Storage abstraction for future cloud storage | COMPLETED AND VERIFIED (unit); cloud adapter INCOMPLETE (future) |
| Split-origin media URL handling | COMPLETED AND VERIFIED (unit) |
| Photo picker format fix | COMPLETED AND VERIFIED (code/build) |
| Static-host config and deployment docs | IMPLEMENTED BUT NOT VERIFIED on a public host (not deployed by rule) |
| Local demo protection | No source data, DB, model, migration, credential or volume changed in this pass; startup command preserved |
| Live local demonstration today | BLOCKED by stopped Docker daemon; not started by rule |
| Frontend tests/build, backend unit tests, Compose config | COMPLETED AND VERIFIED today |
| DB-backed backend tests, Playwright, Python, live health | BLOCKED today (Docker stopped); recorded Day 7 passed |
| Public launch | NOT READY — hosting, backups, cloud storage, abuse limits, field validation, Tamil review, legal/licensing and product decisions remain |

Overall: the implementation work requested in this pass is complete and the code builds and
passes all checks that do not need the stopped Docker daemon. The local demo is expected to work
with the unchanged startup command, but it was not started in this pass, so live runtime
behaviour today is **not verified**.
