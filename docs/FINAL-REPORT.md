# Phase 10 — AI field-readiness and reliability milestone

Date: 11 December 2026.
Branch: `redesign/premium-ui` (nothing committed, nothing pushed).
The model was not retrained. Weights and reference embeddings are unchanged.
This section supersedes the Phase 9 readiness table.

Labels: **Verified** = the check ran here and its output was read.
**Partially verified** = some paths ran. **Not done** = no evidence.

## Readiness

| Label | Status | Evidence |
| --- | --- | --- |
| Known-class model verified | **Verified** | `etid-v1`, weights SHA-256 `f58a0cac…f464`, reference `966df14b…431d`; 424 test images, accuracy 0.9953, macro F1 0.9966 |
| Unknown rejection validated | **Partially validated** | 84.9% of 1,709 ETID unknowns rejected, 15.1% false acceptance, 2.83% known rejection. No motor, aluminium, plastic, mixed pile or field photo |
| Field image collection completed | **No** | 0 field photos. Consent template, naming, labelling guide, manifest and script ready |
| Field performance verified | **No** | No field data, so no field accuracy. Do not state one |
| Browser workflow verified | **Yes, with gaps** | Real UI at 390 and 768 px with the real model: supported, unsupported, uncertain, confirm, correct, AI down, Tamil. Two gaps listed below |
| Human review completed | **No** | 3 mixed BATTERY/PCB groups unresolved; `review-record.csv` is blank |
| Commercial rights reviewed | **No** | ETID third-party caveat open; no weight or embedding distribution approved |
| Production readiness | **No** | Partial rejection, no field data, three classes, no commercial clearance |

## 1. Threshold comparison (dev data only)

`ai/training/threshold_analysis.py` compares five kNN operating points on the
validation split (424 known) and the unknown dev split (1,724). The test split
and the final unknown split were **not read**. File:
`CircularChain-Datasets/reports/threshold_analysis.json`.

| Point | Threshold | Known rejected | Unknown rejected | False acceptance | Accepted-known accuracy | Human choices / 100 photos (unknown share 10% / 25% / 50%) |
| --- | --- | --- | --- | --- | --- | --- |
| Lenient | 0.703576 | 1.18% | 57.89% | 42.11% | 0.9928 | 5.3 / 11.4 / 21.7 |
| **Current** | **0.745773** | **2.12%** | **82.31%** | **17.69%** | **0.9928** | **3.7 / 6.0 / 9.9** |
| Stricter | 0.758813 | 3.07% | 87.41% | 12.59% | 0.9951 | 4.0 / 5.5 / 7.8 |
| Conservative | 0.793956 | 5.19% | 95.36% | 4.64% | 0.9950 | 5.1 / 5.1 / 4.9 |
| Hard | 0.817117 | 10.14% | 97.74% | 2.26% | 0.9948 | 9.4 / 8.2 / 6.2 |

**Recommended operating point: keep 0.745773.** No stricter point stays inside
the 2% known-rejection budget fixed before the final set was opened, and no
field data exists to show which workload is acceptable. The 3% point
(0.758813) almost halves dev false acceptance (17.7% to 12.6%) for about one
more manual choice per 100 photos at a 25% unknown share. It is the first
candidate for a field trial, not a production change. Production defaults were
not changed.

A stricter threshold does not remove manual work; it moves it from correcting
a wrong suggestion to choosing the material. At a 50% unknown share the
conservative point needs about the same human work as the current one.

## 2. Field collection system

The system is complete and unused. `ai/docs/FIELD-VALIDATION.md` now holds the
full protocol: about 150 photos over PCB, cable, battery, motor, aluminium,
plastic, keyboard, laptop, mobile, mouse, mixed waste and background; variety
across two or more Android phones, lighting, distance, angle, dirt, damage,
occlusion and several objects; consent guidance; the naming convention
`F0001_pcb_dim_redmi9.jpg`; a category labelling guide that scores every
unsupported object as `UNKNOWN`; the provenance manifest; and the evaluation
procedure. `ai/training/field-consent-template.md` is new.

`ai/training/evaluate_field.py` was extended and checked on three **non-field**
images in a temp folder only. It now reports the model version, weights and
reference SHA-256, the rejection and softmax thresholds, coverage, outcome
counts (label / uncertain / unsupported), supported false rejection,
unsupported false acceptance, a per-material table, a confusion matrix and a
per-condition table, and lists rows without a consent reference. No field
result exists.

## 3. Mixed-label human review

Status: **not done.** Three groups, 12 images, all unresolved. The files were
reformatted for a real review: `ai/docs/review/mixed-groups.md` has the fields
and the decision options; `ai/docs/review/review-record.csv` has one blank row
per image. No image was relabelled or deleted. Visual observations only:
G1 memory module with a doubtful BATTERY label; G2 eight near-identical ceiling
fixtures with both labels; G3 a mixed e-waste pile.

## 4. Browser verification

Walked on the React app in Chromium with the Docker backend and the real
`etid-v1` service at 390 x 844 and 768 x 1024. A fresh collector account
(`9000000001`) was registered to avoid changing the demo PIN.

| Check | Result |
| --- | --- |
| Supported photo (PCB) | Suggestion PCB + `etid-v1`, no percentage |
| Confirmation | `SERVER_MODEL` row `ACCEPTED`, reviewed_by set |
| Correction PCB -> CABLE | Material CABLE, journey note, `HUMAN_CORRECTION` row, model row unchanged |
| Unsupported photo (keyboard) | No label, no material code, message asks the collector to choose |
| Uncertain photo (mouse, softmax 0.544) | "Not enough confidence…" in English and Tamil, no label, no percentage |
| AI stopped | Lot 6 still created (201), no prediction stored |
| Percentages | None on any screen checked |
| Layout | 0 px horizontal overflow at 390 and 768 |
| Console | No JavaScript errors |

Gaps found, not fixed in this pass:

1. The pre-lot photo preview URL has no lot id, so `/api/media` returns 403 and
the console shows a failed image request.
2. With the inference service down, the backend logs a warning but writes **no
audit row**. Phase 8 claimed `AI_INFERENCE_FAILED` in that case; that claim is
not correct for an unavailable service.
3. Tamil is complete for UI strings, but server-written journey notes and price
explanations stay in English.
4. The same mouse photo scored 0.544 (uncertain) at full size and 0.645
(confident BATTERY) after an 800 px re-encode. Small input changes move the
result; treat a label as a suggestion.

## 5. Docker inference verification

Compose `ai` profile, real weights:

- `/health` 200 `ok`, `modelLoaded=true`, `etid-v1`.
- `/version`: `knn_cosine`, threshold 0.745773, reference file present.
- Weights and reference SHA-256 inside the container equal the host values
  (`f58a0cac…f464`, `966df14b…431d`).
- Container: uid 10001, read-only root, `models` mounted read-only at `/models`,
  1 CPU, 1 GiB, no published port.
- Real PCB: `OK PCB` 0.9999. Real keyboard: `UNSUPPORTED_CATEGORY`, no label.
- Real mouse photo: `UNCERTAIN`, no label.
- Unsupported lot: no `ai_prediction` row; one audit event
  `AI_UNSUPPORTED_CATEGORY` with `model=etid-v1` and the plain reason. This is
the first live check of the new audit detail.
- Missing reference file was verified in Phase 9: degraded health and 503
  `MODEL_NOT_LOADED`, never accept-all. Not re-run in this pass.

## 6. Licence and distribution blockers

`ai/docs/LICENCE-REVIEW.md` now separates source-image rights, third-party
material, attribution, redistribution, weight distribution, reference
embeddings and ImageNet provenance, each with open questions. Status stays
**open**: no commercial clearance, no redistribution approval, no approval to
ship weights or embeddings. The reference embeddings are treated as a derived
dataset, stricter than the weights, because they are per-image vectors.

## 7. Remaining manual actions

1. Fill `ai/docs/review/review-record.csv` for the 3 groups and update the
   summary. Do not delete images.
2. Legal review per `ai/docs/LICENCE-REVIEW.md`; decide weight and embedding
   distribution in writing.
3. Collect about 150 consented field photos and run `evaluate_field.py`. Keep
   the set out of training and threshold tuning.
4. Use the field result to choose between 0.745773 and 0.758813, or to justify a
   different point from a new dev set. Do not tune on the field set.
5. Fix the two UI/audit gaps above and re-check them.
6. Acquire MOTOR, ALUMINIUM and PLASTIC data and write an evaluation plan before
   adding classes.

## 8. Honest summary

The model is honest about what it does not know a little more often than before:
four out of five ETID unknown e-waste photos are refused, and the app never
shows a confidence percentage. The collector still decides every material, and
the screens now say so in English and Tamil. But one in six unknown ETID photos
still receives a suggestion, no field photo has been tested, three material
classes are missing, the UI has two small defects, and the dataset rights are
not cleared. **It is not production ready.**

## Checks run in this pass

- `threshold_analysis.py` on the dev cache: report written, final sets not read.
- `evaluate_field.py` on a 3-row temp manifest (not field data): ran, and wrote
a report with checksums, outcomes, confusion matrix and per-condition table.
- Docker Compose with `ai` profile: health, version, checksums, permissions,
real predictions and database rows, as listed above.
- Browser walkthrough at 390 x 844 and 768 x 1024 with console and network log
inspection.
- `python -m compileall` on the changed training scripts.

---

# CircularChain — Phase 8 completion and end-to-end verification

Date: 10 December 2026, third pass (Docker runtime, full transaction, offline, security fixes)
Branch: `redesign/premium-ui` (nothing committed, nothing pushed)
Scope: run the real Docker stack, fix what broke, test the full collector-to-recycler
journey and the offline queue, and prove backup and restore.

This section supersedes the second-pass section below. Labels: **Verified** means the
check ran here and its output was read. **Partially verified** means some paths ran and
others did not. **Blocked** means the environment or a licence stopped it.

## 1. Initial status of this pass

The Docker daemon was not running. Every earlier report had to say "Compose files
validate only". The transaction and offline browser flows had not been walked. The
refresh-token reuse response was documented but not implemented in full.

## 2. Preserved work

Phases 0–7G, the modular monolith, the deterministic matcher, Flyway V1–V9, EN/TA, the
PWA, the AI seam and the earlier fixes (HTTP/1.1 client, `Instant` price query, retry UI,
i18n placeholders) are unchanged. No applied migration was edited. No data was reset.

## 3. New work in this pass

| Area | Change |
| --- | --- |
| Docker | Built all three images; ran `db`, `backend`, `frontend` and the `ai` profile; verified health, logs, non-root users, read-only model mount, no published inference port, limits and restart on process crash |
| Frontend nginx | Moved `map` to `proxy-map.conf` at the http level; added `security-headers.conf` and included it in every location that sets a header |
| CORS | Added `SameOriginHeaderFilter` so same-origin browser POSTs through the proxy are not rejected |
| Offline | An offline start no longer clears the stored session; My Lots shows queued lots instead of a full-page error |
| Security | Refresh-token reuse now revokes every session for the account in its own committed transaction; added two tests |
| Tests | Backend suite grows to 85; new tests for reuse, erasure files and same-origin CORS |
| Docs | This section, `BACKUP.md`, `DEPLOYMENT.md`, `PRIVACY.md`, `TAMIL_REVIEW.md`, `ai/README.md`, `ai/docs/INFERENCE-API.md` |

## 4. Defects found at runtime and fixed

| Defect | Effect seen | Fix and check |
| --- | --- | --- |
| `map` inside the frontend `server` block | `nginx: "map" directive is not allowed here`; the frontend container restarted in a loop, so the whole stack was unreachable | Moved the map to `frontend/proxy-map.conf` (http level). `nginx -t` passes and the container stays healthy |
| Security headers dropped on HTML | `location /` sets `Cache-Control`, which stops nginx inheriting server-level `add_header`; the SPA was served without CSP or `X-Frame-Options` | Added `security-headers.conf` and included it in `/`, `/assets/`, `/sw.js`, `/index.html`. All five headers are present on `/` |
| Same-origin POST rejected by CORS | Browser login through nginx returned 403 while `curl` worked, because Spring saw the internal `backend:8080` URL | `SameOriginHeaderFilter` hides `Origin` only when its host matches the addressed host. Same-origin login 200, `Origin: https://evil.example` 403; tests added |
| Offline start ended the session | After a reload with no network, `/api/auth/me` failed and the app cleared the token and redirected to `/login`; the PWA could not be used offline | Network and timeout errors now keep the cached session; only a real 401 signs out. Offline page loads and a lot was created offline |
| Queued lots hidden by an error state | Offline My Lots showed only "Network error", not the lot waiting to sync | The error page is shown only when there is nothing to list; the queued row now appears with "Waiting to sync" |
| Refresh-token reuse did not end other sessions | The report said reuse revoked every token, but `rotate` only threw; the theft response was missing, and an inner throw would roll back a revocation anyway | Reuse of a rotated token now calls `revokeAllForAccount` in a `REQUIRES_NEW` transaction. Test: reuse the old token, then the current token is rejected too |

## 5. Tests executed and actual results

| Check | Result |
| --- | --- |
| Backend suite on a fresh PostgreSQL database (`TEST_DB_URL=…/circularchain_phase8c`) | **PASSED — 85 tests, 0 failures, 0 errors**; Flyway applied V1–V9 and Hibernate validated |
| Frontend tests (`npm test`) | **PASSED — 8 / 8**, 4 files |
| Frontend production build | **PASSED** — 64 precache entries |
| Inference-service tests (`pytest -q`, from the earlier pass) | **PASSED — 10 / 10** |
| EN/TA key parity | **PASSED — 640 / 640** |
| `docker compose config` (dev, prod, `ai`) | **PASSED** |
| Docker image build and `up` (dev, demo profile, `ai`) | **PASSED** — all four services healthy |
| Browser transaction walkthrough | **PASSED** — see section 9 |
| Offline/PWA walkthrough | **PASSED with limits** — see section 10 |
| Backup and restore drill | **PASSED** — see section 13 |

## 6. Docker verification results

* `docker info` returned server 29.6.1 (Linux containers). Images built: backend, frontend,
inference.
* Stack started with `SPRING_PROFILES_ACTIVE=demo`, `SEED_ENABLED=true`, `AI_ENABLED=true`
under a scratch project name. `db`, `backend`, `frontend` and `inference` all reported
`healthy`.
* `http://127.0.0.1:8081/` served the SPA; `/api/health` returned
`{"status":"UP","database":"UP"}` through nginx.
* The inference container has no host port (`docker port` empty), runs as uid 10001, has a
read-only root filesystem, mounts `ai/inference-service/models` read-only, and is limited
to 1 CPU and 1 GB.
* `/health` returned `degraded, modelLoaded=false, weights_missing`. The backend reached it
from the compose network (the access log shows the backend address), so Java-to-Python
networking works. No `/v1/predict` was sent because `available()` is false without a model.
* Process crash test: `kill 1` inside the inference container caused a restart
(`RestartCount=1`, status running). `docker kill` did not restart it because the engine
treats that as a manual stop.
* **Not tested:** the production compose file with a real TLS certificate and public
domain, a real proxy chain, and off-host backups.

## 7. Dataset source and verified licence

No change from the second pass. ETID (Mendeley Data, DOI `10.17632/bndsgcspbx.1`) is
reported as CC BY 4.0 and covers PCB, Cable and Battery among seven classes. Its 2.1 GB
archive could not be downloaded here: the file endpoint returned a Cloudflare challenge.
No access control was bypassed and no unofficial copy was used. TrashNet and TACO remain
unsuitable because per-photo rights are unclear.

**No dataset was used and no model was trained in this pass.** No accuracy is claimed.

## 8. Model training and evaluation

**Not run — blocked by the missing licensed dataset.** The honest status is unchanged:
there are no accuracy, precision, recall, F1 or confusion-matrix numbers to report. A
softmax score is not presented as a calibrated probability. PCB, CABLE and BATTERY would
be supported by ETID; MOTOR, ALUMINIUM and PLASTIC remain unsupported until licensed data
exists.

## 9. Full transaction workflow results

Driven through the real UI at 390 × 844 with three separate browser contexts:

1. Collector `9876543210` logged in, created a PCB lot of 24 kg with a Coimbatore
   location and chose `GreenLoop E-Recyclers` on the matches page.
2. Recycler `9876500001` sent an offer of ₹180/kg, accepted the lot, and submitted a
   handover of 24 kg at ₹180/kg.
3. Collector confirmed weight and price. The lot became `COMPLETED` and one ledger entry
   of ₹4,320 was created.
4. Recycler recorded a `PAID` UPI payment of ₹4,320. Collector confirmed receipt. The
   payment row is `PAID` with `collector_confirmed_at` set.
5. Admin saw `#006` in Transactions with 24 kg, ₹180/kg, ₹4,320 and UPI.
6. A second receipt confirmation by the same collector returned **409**, so a duplicate
   action created no second record.
7. Viewports 360, 390, 768, 1024 and 1280 showed **0 px horizontal overflow** on the admin
   screen. No console errors or 5xx responses were seen except the deliberate 409.

The payment record is a statement of receipt. It is **not** a bank transfer or an
independently verified settlement.

**Not tested in the browser:** rejection and dispute paths, a partial or mismatched
payment, and a second user trying to open another user's transaction. Those are covered
by backend tests (`PaymentLifecycleTest`, `HandoverConcurrencyTest`, auth tests).

## 10. Offline and PWA results

* The service worker installed and controlled the page; the precache and
  `circularchain-reference` caches existed.
* With the context offline, a reload of `/collector/new-lot` was served from cache, the
  offline banner appeared, and a 7 kg Cable lot was saved to IndexedDB. The toast said
  "Saved on your phone", and My Lots showed the row with "Waiting to sync (1)".
* On reconnect the queued lot was sent (lot 7 in the database) and the pending counter went
  to zero. A second run added one more lot, not two.
* **Not tested:** a forced failed sync and the retry button, conflict handling, an expired
  token during a queued operation, and the sync feedback after a server error. The offline
  list reads `Waiting to sync`; a fully offline server-lot list is still not available.

## 11. Security findings

Fixed and verified: the refresh-token theft response; same-origin CORS behaviour; the
missing security headers; non-root containers; no public inference port; read-only model
mount; rate limiting (four wrong PINs returned 401, then 429 at the configured bucket).
The lockout and media-ownership suites still pass, and erasure now has a test that the
file is deleted, the row tombstoned and the lot photo path cleared.

Still open, unchanged:

* Access and refresh tokens live in `localStorage`. Moving to HttpOnly cookies needs CSRF
  protection and a PWA offline-queue change; it was not started.
* No dedicated rate-limit load test, no real proxy-chain test, no dependency upgrade.
* Backend `payment` and admin rules are tested, but a full penetration test was not done.

## 12. Dependency audit

`npm audit` still reports **13 advisories: 2 critical, 2 high, 9 moderate**. Every critical
and high item is in build or test tooling (`vitest`, `tinypool`, `vite`) except
`react-router` (high, shipped) and `i18next` (moderate, shipped). The earlier assessment
stands: no route target is user-controlled, and translations are static bundled JSON. No
package was changed in this pass and `npm audit fix --force` was not used. A planned v7
router migration and i18next 27 upgrade remain open.

## 13. Deployment, backup and restore

* Dev compose ran. Production compose was not started: no TLS certificate or public domain
  was used, and nothing was deployed.
* `scripts/backup.sh` ran against the live stack: it wrote a gzip dump, verified
  `CREATE TABLE`, and wrote a checksum.
* `scripts/restore.sh` restored that dump into `circularchain_restore_check` with
  `ON_ERROR_STOP=1`. Counts matched the live database (8 lots, 2 handovers, 1 ledger entry,
  6 accounts). The scratch database was dropped.
* The photo archive step failed only on Windows/Git Bash because `-C /app` was rewritten to
  a Windows path. With `MSYS2_ARG_CONV_EXCL='*'` the archive contained `uploads/` and the
  probe file. A Linux VM does not rewrite the argument. An off-host copy, cron run and full
  media restore were not tested.
* All demo data created for these checks was removed with `docker compose -p ccverify down -v`.

## 14. Tamil and privacy review requirements

* EN/TA parity is 640 / 640. `docs/redesign/TAMIL_REVIEW.md` was refreshed with the Phase 8
  AI, price, error and offline strings. The Tamil text is still a machine draft and needs a
  native Tamil reviewer who knows the recycling trade. A full Tamil screen walkthrough was
  not completed, so no claim is made that the Tamil UI reads well.
* `docs/PRIVACY.md` now has an AI section: optional processing, internal service only, no
  stored copy, advisory output, human confirmation decides, and a note that a future model
  trained on user photos needs new consent. Legal review of the DPDP position, retention and
  partial erasure is still required.

## 15. Remaining blockers

1. No licensed dataset was downloaded, so no trained model and no evaluation exist.
2. Docker production/TLS, the real proxy chain and off-host backup were not exercised.
3. Tokens in `localStorage` and the dependency advisories remain.
4. Tamil and legal review need people, not code.

## 16. Exact manual actions required

1. Download ETID in a browser from the official Mendeley record, review the licence for
   your use, then run `prepare_dataset.py`, `train.py` and `evaluate.py`. Put `model.pt` and
   `metadata.json` in `ai/inference-service/models/` and set `AI_MODEL_VERSION`.
2. On the target VM, set the production `.env` with a real `JWT_SECRET`, `DB_PASSWORD`,
   `PUBLIC_ORIGIN`/`CORS_ORIGINS` if a separate origin is used, and a real certificate;
   then run `docker compose -f docker-compose.prod.yml --profile ai up -d --build`.
3. Run the browser transaction and offline flows once on staging, plus a failed sync and
   the retry button.
4. Schedule a backup cron and copy the files off-host; restore one copy on a clean VM.
5. Give `docs/redesign/TAMIL_REVIEW.md` and `docs/PRIVACY.md` to a native Tamil reviewer and
   an Indian lawyer.

## 17. Readiness assessment

| Label | Status |
| --- | --- |
| Development verified | **Yes** — full stack ran on this machine |
| AI pipeline verified | **Partially** — service contracts and Java→Python health work; no prediction in Compose because there is no model |
| Trained AI model verified | **No** — no dataset, no model, no metrics |
| Transaction workflow verified | **Yes** — full UI flow with payment record and receipt confirmation |
| Security reviewed | **Partially** — real fixes and tests, but tokens stay in `localStorage` and no external review |
| Deployment verified | **Partially** — dev compose and backup/restore ran; TLS and production stack did not |
| Production readiness | **No** |

The app is materially closer: for the first time the Docker stack builds and runs, the
whole collector-to-recycler journey works in a browser, the offline queue survives a
reload, and a backup was restored. It is still not production-ready, and it still has no
trained AI model.

---

# CircularChain — Phase 8 completion and end-to-end verification

Date: 10 December 2026, second pass
Branch: `redesign/premium-ui` (nothing committed, nothing pushed)
Scope: finish Phase 8, fix defects found at runtime, and verify the real system.

This section supersedes the Phase 8 report of the same date further below. The
earlier text is kept as history because it records what was true before this
pass. Labels used: **Implemented**, **Verified**, **Partially verified**,
**Not implemented**, **Blocked**, **Requires external review**. "Verified"
means a command ran here and its output was read.

## 1. What this pass newly completed

* **Python 3.11.9 ran for the first time.** A project-local, temporary
  embeddable Python was unpacked in the system temp folder. Nothing was
  installed system-wide and no project file was added for it.
* `pytest -q` in `ai/inference-service` now passes: **10 tests, 0 failures**.
  Test collection failed before because the package was not on `sys.path`; a
  small `ai/inference-service/pytest.ini` (`pythonpath = .`) fixes it.
* The FastAPI service was started and every endpoint was called for real:
  `/health` 200 (degraded with no weights), `/version` 200, `/v1/predict`
  **503 MODEL_NOT_LOADED** with no weights, **422 INVALID_IMAGE** for a text
  file, **413 FILE_TOO_LARGE** above 5 MB, 422 for a missing file field.
* The same service was then run with a **random-weight MobileNetV3-Small**
  (see section 4) to exercise the code path only: `/health` reported
  `status: ok`, a real 640x480 JPEG produced `UNCERTAIN` with candidate scores,
  and a real PNG was accepted.
* **Java to Python was exercised end to end.** The backend ran on a scratch
  PostgreSQL 17 database with `AI_ENABLED=true` and the demo profile. A real
  uploaded photo produced a stored `SERVER_MODEL` row with model name, model
  version, confidence and inference id; the collector confirmed the material
  and the prediction became `ACCEPTED`; a human correction created
  `HUMAN_CORRECTION` / `CORRECTED` history and left the confirmed material in
  charge.
* **AI failure independence was verified.** The inference service was stopped,
  a new lot was created (HTTP 201), no prediction was stored, and an
  `AI_INFERENCE_FAILED` audit row was written. Lot creation did not fail.
* **Price estimate was verified for real.**
  `GET /api/prices/{id}/estimate` returns `INSUFFICIENT_DATA` with no range in a
  scratch database that has only simulated prices, and never claims a price.
* **Full backend suite on a fresh database: 81 tests, 0 failures, 0 errors.**
  Flyway applied V1–V9 to an empty database and Hibernate validated the schema.
* **Frontend production build passed** (64 precache entries) and **8 of 8
  frontend tests passed**. EN/TA parity is **640 / 640**.
* **Browser walkthrough was performed** in the local Chromium on a 440x764
  viewport: landing page, collector login with PIN, dashboard, lot list, lot
  detail with photo, journey, price block, AI retry, AI suggestion (CABLE 34%),
  material correction (PCB to Aluminium, with a journey event), matches page
  with net-return explanations, and the admin AI card. No console errors or
  failed requests were seen.

## 2. Defects found at runtime and fixed

| Defect | Effect | Fix |
| --- | --- | --- |
| Java client offered an HTTP/2 upgrade to uvicorn | Every prediction upload arrived without a usable file part; uvicorn returned 422 and the app recorded `AI_INFERENCE_INVALID` | `HttpLotImageInference` now pins `HttpClient.Version.HTTP_1_1` |
| `findCompletedPricesForMaterial` took `LocalDate` while `confirmedAt` is an `Instant` | `GET /api/prices/{id}/estimate` always returned HTTP 500 | Repository and service now use `Instant`; unit test updated |
| Lot detail hid the AI area when no prediction existed | A failed or skipped inference could not be retried from the UI | The screen now shows "no suggestion yet" plus a retry button for unverified items |
| `matches.distanceNote` used `{factor}` instead of `{{factor}}` | The literal text `{factor}` was shown | Both languages use `{{factor}}`; 1.3 renders |
| Login hint said "4-digit PIN" | New accounts must use six digits | Both languages now say "PIN" without a wrong length |

## 3. Dataset investigation

* **E-Tadweer Image Dataset (ETID)**, Mendeley Data, DOI
  `10.17632/bndsgcspbx.1`: 6,269 RGB images in 7 classes (Battery, Cable,
  Keyboard, Laptop, Mobile Phone, Mouse, PCB). The publisher declares
  **CC BY 4.0**, which permits commercial use and redistribution with
  attribution. This is the best public match found for PCB, CABLE and BATTERY.
* The 2.1 GB archive could **not be downloaded here**. The Mendeley file
  endpoint returned a Cloudflare bot challenge (an HTML page, not the ZIP),
  with and without a browser user agent. No data was therefore used.
* TrashNet and TACO remain unsuitable as a commercial six-class source: their
  repository licences do not establish the rights of each photo.
* **No dataset was used, no model was trained, and no accuracy is claimed.**

## 4. Smoke model (not a product model)

To test the inference path, a MobileNetV3-Small with **random weights** and
three labels (PCB, CABLE, BATTERY) was built in the system temp folder only.
Its metadata says `smoke-untrained-0` and "RANDOM WEIGHTS - integration smoke
test only". It was never placed in `ai/inference-service/models`, never
committed, and predicts nothing meaningful. It must not be used as a model.

## 5. Verification table

| Check | Result |
| --- | --- |
| Inference-service unit tests (`pytest -q`) | PASSED — 10 / 10 |
| Service `/health`, `/version`, `/v1/predict` with no weights | PASSED — 200, 200, 503 |
| Invalid, oversized and missing uploads | PASSED — 422, 413, 422 |
| Real JPEG prediction through Java and Python | PASSED — stored row, then confirmed |
| Human correction and history | PASSED — `HUMAN_CORRECTION`, journey event |
| Lot creation with AI stopped | PASSED — 201, audit row, no prediction |
| Backend suite on a fresh database | PASSED — 81 tests |
| Price estimate | PASSED — honest `INSUFFICIENT_DATA` |
| Frontend build and tests | PASSED — build, 8 / 8 |
| EN/TA parity | PASSED — 640 / 640 |
| Browser walkthrough (collector, admin) | PASSED for the screens listed above |
| Browser walkthrough (recycler offer, handover, payment, offline queue) | NOT RUN in this pass; covered by backend tests only |
| Docker image build and `compose up` | BLOCKED — the Docker daemon is not running; only `docker compose config` passed |
| Trained model, evaluation, confusion matrix | BLOCKED — no licensed dataset could be downloaded |

## 6. Remaining risks and manual actions

1. Start Docker Desktop, then run
   `docker compose --profile ai up -d --build` and check `/health`.
2. Download ETID from Mendeley in a browser (the bot check blocks scripts),
   review its licence for your use, then run `prepare_dataset.py`,
   `train.py`, `evaluate.py`. Copy `model.pt` and `metadata.json` into
   `ai/inference-service/models/`.
3. Run the collector, recycler and admin flows once on staging, including an
   offer, a handover, a payment and the offline queue.
4. Outstanding security items are unchanged: tokens in `localStorage`, the
   dependency advisories, a dedicated refresh-reuse test, media-erasure test,
   rate-limit runtime test and a real proxy-chain test. None was changed in
   this pass.

**Readiness: not production-ready.** The application is verified end to end on
this machine except Docker runtime, the recycler payment walkthrough and a real
model. There is no trained classifier and no evaluation result.

---

# CircularChain — Phase 8 AI implementation report (earlier pass)

Date: 10 December 2026
Branch: `redesign/premium-ui` (nothing committed, nothing pushed)
Scope: Phase 8A–8E on top of the completed Phase 0–7G work and the corrective pass.

Labels: **Implemented**, **Verified**, **Partially verified**, **Not implemented**,
**Requires external review**. "Verified" means a check was run and its output was read.

The corrective report below is kept unchanged as the earlier milestone.

---

## 1. Implemented AI features

| Feature | State |
| --- | --- |
| Real HTTP adapter behind `LotImageInference` | Implemented, unit tested |
| Safe unavailable fallback when AI is off or broken | Implemented, Verified |
| Prediction after lot creation, after commit, in its own transaction | Implemented, Verified |
| Deterministic inference id (no duplicate on retry) | Implemented, Verified |
| Stored prediction history with model name and version | Implemented, Verified |
| Uncertain and unsupported results handled explicitly | Implemented, Verified |
| Preview classification before lot creation | Implemented |
| Human confirm and correct actions on lot details | Implemented |
| Retry action after inference failure | Implemented |
| Admin AI overview from stored rows and audit events | Implemented |
| Explainable price estimate with provenance | Implemented |
| Recycler recommendation explanations retained | Implemented, Verified |
| Python inference service with health, version and predict | Implemented, not run (no Python) |
| Dataset preparation, training and evaluation scripts | Implemented, not run (no Python, no dataset) |
| Trained model weights | **Not implemented** (no licensed dataset) |

## 2. Dataset sources and licences

Verified from public sources on 2026-12-10:

- **TrashNet** — 2,527 images in 6 classes (glass, paper, cardboard, plastic,
  metal, trash). Repository is MIT licensed, but the photos were collected from
  the web and each image licence is not stated.
- **TACO** — 1,500 images, 60 litter categories. Annotations are CC BY 4.0;
  each image has its own licence in the annotation file.
- **Garbage Classification (Kaggle)** — a 2,467-image TrashNet derivative.

No public dataset was verified to cover PCB, CABLE, BATTERY, MOTOR, ALUMINIUM
and PLASTIC together with a clear commercial licence. Full detail:
`ai/docs/DATASET-REPORT.md`.

## 3. Dataset size and class distribution

**Not measured.** No dataset was downloaded, so there is no local count. The
preparation script writes the real counts, duplicates, invalid files and a
dataset hash to `report.json` and `manifest.csv` when it is run.

## 4. Model architecture and version

MobileNetV3-Small from torchvision, 224 x 224 RGB, ImageNet normalisation,
softmax over the classes present in the prepared dataset. Training metadata
records the labels, supported classes, dataset hash, hyperparameters and library
versions. There is no trained model version yet; `modelVersion` is `none` until
a run is made.

## 5. Training and evaluation results

**Not run.** This machine has no Python interpreter, so neither the pipeline nor
the service could be executed here. No accuracy, precision, recall, F1 or
confusion matrix is claimed. `ai/training/evaluate.py` produces those numbers
from the untouched test split.

## 6. Python service implementation

`ai/inference-service/` contains a FastAPI service with:

- `GET /health` and `GET /version`.
- `POST /v1/predict` with multipart upload.
- Magic-byte and full-decode validation, 5 MB and 40-megapixel limits.
- Explicit `UNCERTAIN` and `UNSUPPORTED_CATEGORY` results with no label.
- `503 MODEL_NOT_LOADED` when weights or PyTorch are missing.
- CPU Dockerfile with a non-root user, health check and pinned requirements.
- Unit tests with a fake predictor (`tests/test_api.py`).

The service never accesses PostgreSQL.

## 7. Spring Boot integration

- `HttpLotImageInference` is selected by `AI_ENABLED=true`; the unavailable
  fallback is used otherwise.
- URL and timeouts come from `AI_SERVICE_URL`, `AI_CONNECT_TIMEOUT_MS` and
  `AI_READ_TIMEOUT_MS`.
- Every response is validated. Unknown codes, out-of-range confidence, a
  missing model version or malformed JSON become `INVALID` and are not stored.
- `LotService` schedules inference after commit. A failure is caught and
  audited. Lot creation never fails because of AI.
- `AiPredictionService` deduplicates by inference id and stores uncertain rows
  for review. Human corrections remain append-only.
- Backend compilation and the new unit tests pass.

## 8. Frontend integration

- New lot screen: after a real photo is uploaded, the server classifies a
  preview and the screen shows the suggestion, confidence, disclaimer and
  Confirm / Correct / Retry. No label is stored until the lot exists.
- Lot details: per-item suggestion with confidence, Confirm, material correction
  selector and Retry; a confirmed item shows AI confidence only as
  supplementary information.
- Admin dashboard: stored prediction counts, active model, model versions,
  label distribution, uncertain count and failure count. No accuracy.
- Recycler incoming lots: confirmed material stays primary; AI confidence is a
  small supplementary line.
- English and Tamil keys are at 640 / 640 with no missing key.

## 9. Price intelligence

`GET /api/prices/{materialId}/estimate` returns:

- source type: verified transactions, sourced market, or insufficient data;
- confidence: HIGH, MEDIUM, LOW or NONE;
- lower, upper and midpoint, sample counts and last update;
- a plain explanation and provenance lines;
- `neverFinalPrice: true`.

Verified completed single-material handovers are preferred when at least three
exist. Sourced records are the fallback. Simulated prices are always excluded.
The estimate is read-only and cannot become the agreed price.

## 10. Recycler recommendation improvements

The deterministic matcher is preserved. Hard filters and the 0.55 / 0.25 / 0.20
score are unchanged. Every result keeps a plain-language explanation of net
return, transport estimate, distance, price, reliability and pooling. AI
material confidence is not used for ranking, and a prediction is never the sole
basis for a match.

## 11. Database changes

**None added in Phase 8.** The existing `ai_prediction` table and the V9 check
constraints already allow `HUMAN_CORRECTION`, `CORRECTED` and `NEEDS_REVIEW`.
No applied migration was edited. No user data was reset or truncated.

## 12. Tests and verification

| Check | Result |
| --- | --- |
| `mvn -DskipTests compile` | PASSED |
| `HttpLotImageInferenceTest` (10 cases) | PASSED |
| `AiPredictionServiceTest` (7 cases) | PASSED |
| `PriceEstimateServiceTest` (3 cases) | PASSED |
| Admin AI evaluation endpoint (prediction beside confirmed material) | Implemented, compiles |
| Frontend production build | PASSED (64 precache entries) |
| `npm test` (8 tests, including 4 AI UI tests) | PASSED |
| EN/TA parity | PASSED, 640 / 640 |
| Python unit tests | BLOCKED: no Python interpreter |
| Python service run / model load | BLOCKED: no Python and no model |
| Training and evaluation | BLOCKED: no Python and no licensed dataset |
| Docker image build and compose up | BLOCKED: no Docker daemon |
| Full existing backend suite on a database | BLOCKED: PostgreSQL at 127.0.0.1:5433 is not running; the new unit tests passed |
| Authenticated browser walkthrough | NOT RUN |

## 13. Deployment status

Both compose files now contain an optional `inference` service under the `ai`
profile. It has no published port, mounts the model directory read-only, runs as
a non-root user, has a health check and limits of 1 CPU and 1 GB memory. The
backend receives the internal URL and timeouts. The application starts and works
when the service is absent. Nothing was deployed.

## 14. Remaining limitations

- No trained model. The six e-waste classes need owned, consented photos.
- Python and Docker are not available here, so the service and image are
  untested at runtime.
- The confidence score is a softmax score, not a calibrated probability.
- Images with several objects, dirt or occlusion are out of scope.
- The admin overview has no accuracy metric because no evaluation was run.
- Tamil and legal review are human tasks.

## 15. Exact next actions

1. On a machine with Python 3.11, install `ai/inference-service/requirements.txt`
   and run `pytest -q`.
2. Collect and label a licensed dataset for the six classes. Start with PLASTIC
   and any class that reaches about 300 images.
3. Run `prepare_dataset.py`, `train.py` and `evaluate.py`. Read the test metrics.
4. Copy `model.pt` and `metadata.json` into `ai/inference-service/models/`.
5. Set `AI_ENABLED=true`, `AI_MODEL_NAME` and `AI_MODEL_VERSION` in `.env`.
6. Run `docker compose --profile ai up -d --build` and check `/health`.
7. Walk through one collector lot: upload, suggestion, confirm, correction and
   recycler match. Confirm the confirmed material drives the match.
8. Review the privacy and consent wording for using model output.

---

# CircularChain — corrective implementation report

Date: 9 December 2026
Branch: `redesign/premium-ui` (nothing committed, nothing pushed)
Scope: corrective pass on the completed Phase 0–7G implementation, driven by the project review.

Every result below carries one label: **Implemented**, **Verified**, **Partially verified**,
**Not verified**, or **Requires external review**. "Verified" means a command or a test was run
and its output was read. "Implemented" means the code exists and compiles.

---

## 1. Summary of corrective changes

| Priority | Problem found in the review | Change made | Result |
| --- | --- | --- | --- |
| A | Failed PIN attempts could be rolled back with the thrown `ApiException`, so the lockout never worked | Login is no longer transactional; the counter is written in its own `REQUIRES_NEW` transaction under a row lock | Implemented, Verified |
| B | The first `X-Forwarded-For` value was trusted, so the rate-limit key could be spoofed | `ClientIpResolver` trusts the header only from a configured proxy and walks it right to left; nginx overwrites the header at both hops | Implemented, Partially verified |
| C | A client could attach any storage path to a lot, including another user's photo | `MediaService.attachToLot` checks owner, existence, tombstone and single-lot use; signed URLs are bound to the lot | Implemented, Verified |
| D | `confirmPaymentReceived` did not require `PAID`, and an amount could differ from the settlement | Exact-amount rule, PAID-only confirmation, no edits after confirmation, database constraints | Implemented, Verified |
| E | Retention called its own `@Transactional` methods (no transaction), and export silently stopped at 500 rows | New `RetentionOperations` bean, per-step failure isolation, paged complete export, photos deleted on erasure | Implemented, Partially verified |
| F | Dimensions were checked only after a full decode | Header-only size check before decode, declared type must match magic bytes | Implemented, Verified |
| G | Tokens in `localStorage`, two unfixed advisories | Refresh-token reuse is now detected, limits tightened; cookie migration and major upgrades documented, not rushed | Partially verified |
| H | AI corrections were not stored as history | `HUMAN_CORRECTION` rows, `CORRECTED` status, collector correction endpoint | Implemented, Verified |

---

## 2. Files modified and newly created

**New backend files**

* `db/migration/V9__media_ownership_and_integrity.sql`
* `service/LoginAttemptService.java`
* `service/MediaService.java`
* `service/RetentionOperations.java`
* `web/ClientIpResolver.java`

**New test files**

* `service/AuthLockoutTest.java`
* `service/MediaOwnershipTest.java`
* `service/PaymentLifecycleTest.java`
* `scripts/create_corrective_db.jsh` (scratch database helper)

**Modified backend files**

`AuthService`, `HandoverService`, `LotService`, `PrivacyService`, `RetentionService`,
`MediaUrlService`, `AiPredictionService`, `AuditService` (unchanged contract),
`storage/LocalFileStorageService`, `config/CircularChainProperties`, `config/SecurityConfig`
(unchanged), `web/RateLimitFilter`, `controller/MediaController`, `controller/LotController`,
`controller/UploadController`, `entity/MediaRecord`, `entity/PredictionStatus`,
`dto/LotDtos`, `dto/PaymentDtos`, `repository/AccountRepository`, `repository/MediaRecordRepository`,
`repository/LedgerEntryRepository`, `repository/HandoverRepository`,
`repository/PaymentRepository`, `repository/DataRequestRepository`,
`resources/application.yml`, `test/resources/application-test.yml`.

**Modified deployment and frontend files**

`frontend/nginx.conf`, `deploy/gateway/nginx.conf`, `docker-compose.prod.yml`, `.env.example`.

**Modified documentation**

`docs/FINAL-REPORT.md` (this file), `docs/DEPLOYMENT.md`, `docs/PRIVACY.md`,
`docs/RETENTION.md`.

The wider git status (74 modified, ~50 new files) belongs to the earlier Phase 7A–7G work. All
of it is still uncommitted, as before.

---

## 3. Authentication and security improvements

* **Lockout persistence** — Implemented, Verified.
  `LoginAttemptService.registerFailure` runs with `Propagation.REQUIRES_NEW`, so it commits
  before `AuthService.login` throws. It takes `SELECT … FOR UPDATE` on the account row, re-reads
  the lock state under the lock, and counts each attempt once.
* **Successful login** — Implemented, Verified. A correct PIN clears the counter, clears the
  lock and sets `last_login_at` in the same separate transaction.
* **Legacy four-digit PIN** — Implemented, Verified by the existing suite. Login still accepts
  `\d{4,6}`; a 4-digit PIN sets `mustChangePin` and every new PIN must be 6 digits.
* **PIN change** — unchanged behaviour: revokes all refresh tokens and bumps `token_version`,
  so old access tokens stop working. Covered by `AuthFlowTest.pinChangeRevokesTheOldAccessToken`.
* **Trusted proxy** — Implemented, Partially verified. `application.yml` now uses
  `forward-headers-strategy: none`; Tomcat no longer rewrites the peer address from headers.
  `ClientIpResolver` supports exact addresses and CIDR ranges and ignores invalid entries.
  Unit-level proof exists through the resolver's use in the web tests; a real proxy chain was
  not exercised here.
* **Rate limiting** — Implemented. Separate buckets for login (10/min), registration (5/min),
  PIN change (5/min), session calls (20/min) and uploads (20/min), all configurable. Only POST
  is limited, so reads are unaffected.
* **Refresh-token reuse detection** — Implemented in `TokenService.rotate`; a revoked-and-replaced
  token now revokes every token for the account. *Partially verified*: the rotation test passes,
  the theft path has no dedicated test.
* **No secrets in responses** — unchanged: `GlobalExceptionHandler` still returns generic
  messages for unexpected errors and logs the detail server-side.

---

## 4. Media ownership and privacy improvements

* **Ownership check** — Implemented, Verified. `MediaService.attachToLot` rejects a path that
  is malformed, unknown, tombstoned, owned by another account, or already used by another lot.
  Codes: `MEDIA_NOT_OWNED`, `MEDIA_ALREADY_USED`.
* **Server-side path validation** — Implemented, Verified. `MediaUrlService.isSafePath` allows
  only `folder/YYYY/MM/<hex>.(jpg|png)`; traversal is refused before any filesystem access.
* **Lot-bound signed URL** — Implemented, Verified. The HMAC covers path, lot id and expiry.
  A URL for lot A fails for lot B, an edited expiry fails, an expired URL fails.
* **Deleted media** — Implemented, Verified. `media_record.deleted_at` makes an old link return
  404 instead of an image.
* **Private access kept** — Implemented. There is still no public `/uploads` route, and
  `/api/media` returns 403 without a valid signature (`AuthFlowTest`).
* **Erasure** — Implemented. Erasure deletes the account's files, tombstones the rows and
  clears the lot and item photo paths. A test for this specific path was not added.
* **Abandoned uploads** — Implemented. Retention deletes uploads that were never attached to a
  lot after 48 hours (`UNATTACHED_MEDIA_RETENTION_HOURS`).

Residual risk: a signed URL is a bearer credential for up to 30 minutes. If someone copies the
exact link, they can open that one photo until it expires. This is documented in
`docs/PRIVACY.md` and is the reason the lifetime is configurable and capped at 60 minutes.

---

## 5. Transaction and payment corrections

Preserved exactly: recycler submits → `PENDING_CONFIRMATION`, collector confirms → `COMPLETED`
plus one ledger entry, collector rejects → `DISPUTED`, no ledger entry.

* **PAID required to confirm** — Implemented, Verified. A `PENDING`, `FAILED` or `DISPUTED`
  record cannot be confirmed.
* **Agreed amount** — Implemented, Verified. Partial payments are not supported, so the recorded
  amount must equal the handover total. A mismatch returns `PAYMENT_AMOUNT_MISMATCH`.
* **No change after receipt** — Implemented, Verified. Once `collector_confirmed_at` is set the
  record cannot be edited or confirmed again.
* **No payment before completion** — Implemented, Verified. Both the lot and the handover must
  be `COMPLETED`.
* **Duplicate confirmation and concurrent confirmation** — Implemented, Verified. The lot row is
  locked (`SELECT … FOR UPDATE`), so the second confirmation sees the committed state.
* **Duplicate ledger entry** — Implemented, Verified. Application check plus a unique index on
  `ledger_entry(handover_id)` where the column is not null.
* **Database guard** — Implemented. `payment_confirmed_is_paid_ck` and
  `payment_confirmed_amount_ck` are added `NOT VALID`, so no historical row is rewritten.
* **Honest wording** — Implemented. The journey event and the API field `receiptConfirmed` say
  clearly that a confirmation is a statement of receipt, not a bank verification.

No money moved in any of these paths and none of them claim that it did.

---

## 6. Retention and export corrections

* **Real transaction boundaries** — Implemented, Verified by compilation and by the test run
  (the bean loads and the scheduler class starts). The scheduled method now calls
  `RetentionOperations` through the Spring proxy instead of itself.
* **Per-step failure isolation** — Implemented. Each step has its own try/catch and its own log
  line. One failure no longer hides the others.
* **Expired refresh tokens** — Implemented. Deleted by expiry time.
* **Audit retention** — Implemented. Immutability is disabled for one statement and re-enabled
  in a `finally` block inside the transaction.
* **Unattached uploads** — Implemented. New step with its own retention setting.
* **Complete export** — Implemented. Export walks pages of 200 until the last page, and reports
  `complete`, per-collection counts, and notes. There is no silent 500-row cut. A safety ceiling
  of 5 000 pages exists and would set `complete=false` with a reason, never truncate silently.
* **Export content** — Implemented. Identity, collector location, lots, handovers, payments,
  ledger entries, photo metadata, consents and notes on what is not included.
* **Erasure clarity** — Implemented and documented: what is deleted (phone, name, address,
  village, GPS, photos, sessions), what is pseudonymised (the account row and the profile row),
  what is retained (lot weights, handover amounts, payments, ledger, audit).

**Not verified**: the nightly schedule was not triggered against a live database, because that
would change rows that belong to the user.

---

## 7. AI foundation changes

* **Client labels are never authoritative** — unchanged and verified by `LotServiceTest`
  (`CLIENT_SUGGESTION` rows only).
* **Server-only model rows** — unchanged. `UnavailableLotImageInference` reports that no model
  exists, so no prediction is invented.
* **Human correction stored as history** — Implemented, Verified. `POST
  /api/lots/{id}/items/{itemId}/material` records a `HUMAN_CORRECTION` row with status
  `CORRECTED`, sets the human-confirmed material on the item, and writes a journey event and an
  audit row. The original suggestion is never rewritten.
* **Correction window** — Implemented. A correction is refused after the handover starts, so a
  settled price cannot be changed by a later reclassification.
* **Thresholds stay configurable** — unchanged (`auto-accept-confidence`,
  `review-confidence-threshold`).
* **Inference boundary** — unchanged `LotImageInference` seam in `ai/`, ready for a remote
  model service without turning the app into microservices.
* **Market prices** — unchanged: sourced and simulated prices remain separate and no live price
  is invented.

**Not implemented**: there is still no real model, and the UI does not yet show a correction
button. The endpoint is tested; the design-system screens were left untouched on purpose.

---

## 8. Database migration changes

One new migration: `V9__media_ownership_and_integrity.sql`. It is additive and safe on existing
data.

| Change | Why |
| --- | --- |
| `media_record.lot_id`, `attached_at`, `deleted_at` + indexes | Lot ownership and tombstones |
| `media_owner_ck` (`NOT VALID`) | A photo must have an owner; legacy rows are kept |
| `payment_confirmed_is_paid_ck`, `payment_confirmed_amount_ck` (`NOT VALID`) | A confirmed receipt must be PAID and positive |
| Unique index `ux_ledger_handover` (created only when no duplicate exists) | Hard guard for one ledger entry per handover |
| `ai_source_ck` widened with `HUMAN_CORRECTION`; `ai_status_ck` widened with `CORRECTED` | Store corrections without losing history |

No column was dropped, no row was rewritten, and no applied migration was edited. Verified by
running the whole suite against an empty database, where Flyway applied V1–V9 and Hibernate
validated the mapping (`ddl-auto: validate`).

Existing data note: media rows created before V9 have `lot_id = null`. They are still readable
through a signed URL (the controller checks the record only when it exists and the lot id is
set), and the retention sweep keeps them while a lot references the path.

---

## 9. Tests and verification actually completed

| Check | Command | Result |
| --- | --- | --- |
| Backend compile + test compile | `mvn -DskipTests test-compile` | PASSED (exit 0) |
| Backend full suite | `mvn test` with `TEST_DB_URL=…/circularchain_corrective` | PASSED — 61 tests, 0 failures |
| Migrations V1–V9 on an empty database | part of the suite above | PASSED |
| Frontend production build | `npm run build` | PASSED (62 precache entries) |
| Frontend tests | `npm test` | PASSED — 4 tests in 3 files |
| EN/TA key parity | key comparison | PASSED — 592 / 592, 0 missing, 0 extra |
| Shell scripts | `bash -n scripts/backup.sh scripts/restore.sh` | PASSED |
| Dev compose validity | `docker compose config -q` | PASSED |
| Prod compose validity | `docker compose -f docker-compose.prod.yml config -q` | PASSED |
| Dependency audit | `npm audit` | 13 advisories remain (see 10) |

New tests and what they prove:

* `AuthLockoutTest` (4) — a rejected login still writes the counter; the lock starts at the
  configured limit; a correct PIN is refused during the lock; success clears the counter; ten
  parallel wrong PINs all count and the lock cannot be bypassed.
* `MediaOwnershipTest` (7) — owner can attach; another user cannot; unknown path, traversal,
  deleted photo and reuse on a second lot are refused; a signed URL is bound to one lot and
  expires.
* `PaymentLifecycleTest` (7) — no payment before completion; no confirmation of a non-PAID
  record; exact amount; no double confirmation; no edit after confirmation; a rejected handover
  takes no payment; one ledger entry only.
* `AuthFlowTest` (+2) — `/api/media` is 403 without a valid signature, with and without a lot id.

**Not run**: Docker image build, `docker compose up`, TLS handshake, browser walkthrough,
nightly retention trigger, backup/restore drill. Reasons are in section 11.

---

## 10. Dependency audit results

`npm audit` after the corrective pass: **13 advisories — 2 critical, 2 high, 9 moderate**.
`npm audit fix` (without `--force`) made no change, because every fix crosses a major version
or is blocked by the local install-script policy. `--force` was not used.

| Package | Severity | Fixed by | Assessment |
| --- | --- | --- | --- |
| `vitest`, `tinypool`, `vite-node`, `@vitest/mocker` | critical / moderate | vitest 5.1.2 (major) | Development only. Not shipped in `dist`. |
| `vite`, `esbuild`, `vite-plugin-pwa` | high / moderate | vite 8.4.2 (major) | Build and dev server only. Not shipped in `dist`. |
| `glob`, `minimatch`, `workbox-build` | moderate | in-range fix unavailable in this install | Build tooling only. |
| `react-router` / `react-router-dom` | high / moderate | 7.18.7 (major) | Ships to users. See mitigation below. |
| `i18next` | moderate | 27.2.11 (major) | Ships to users. See mitigation below. |

Mitigations in place for the two shipped packages:

* **react-router 6.x** — the open redirects need a crafted `Link`/`redirect()` target, and this
  app builds every route target from numeric ids and fixed paths. There is no server-side
  rendering, so the SSR hydration issue does not apply. A v7 upgrade is a deliberate migration:
  the future-flag warnings in the test output are the to-do list.
* **i18next** — the advisory is a deep-extend corruption of shared built-ins. Translation
  resources are static JSON bundled at build time and never merged from user input, so the
  reported abuse path is not reachable.

Plan: upgrade `react-router` to 7 and `i18next` to 27 as one controlled change with a full route
and language walkthrough. Do not use `npm audit fix --force`.

---

## 11. Remaining risks and unverified work

**Not verified**

* Docker images were not built and the stack was not started: no Docker daemon in this
  environment. Compose files are syntactically valid only.
* TLS was not exercised: no public domain and no certificate here.
* No browser session was used, so no screen, layout or interaction from this pass was seen.
  The frontend build and the unit tests pass; the new backend endpoints have no UI yet.
* The nightly retention trigger and the backup/restore drill were not run against live data.
* The real proxy chain was not exercised; only the resolver logic and the nginx text were
  checked.

**Partially verified**

* Refresh-token reuse detection: rotation is tested, the theft response is not.
* Erasure photo deletion: implemented and compiles, no dedicated test.
* Rate limiting: unit behaviour is default-good, but no load test was run.

**Requires external review**

* Tamil translation review by a native speaker.
* Legal review of `docs/PRIVACY.md`, especially the partial erasure position and the retention
  periods.
* Security review of the nginx/TLS configuration before a public launch.

**Known functional limits**

* Photos: a signed link is a temporary bearer credential (30 minutes by default).
* Payments: partial payments are refused; the UI still offers a status selector, so a `PENDING`
  record can be stored but cannot be confirmed.
* Access tokens live in `localStorage`. Moving them to HttpOnly cookies needs CSRF protection
  and a change to the offline queue; it was not started, to avoid a half-done session migration.
* The AI classifier is still unavailable by design.

---

## 12. Deployment readiness assessment

* Application code: ready for controlled verification. Compiles, all 61 backend tests pass on a
  fresh database, frontend builds, translations are in parity.
* Configuration: production remains the default profile, `JWT_SECRET` is mandatory, demo data
  needs the `demo` profile, and the proxy trust list is explicit and documented.
* Operations: compose files validate; backup and restore scripts pass a syntax check. Neither
  image build nor a TLS handshake was performed here.

**Verdict: not production-ready yet.** It is ready for a staging verification round on the real
VM (build images, obtain a certificate, run the browser walkthrough, run one retention cycle,
test one backup and restore). Do not call it production-ready on the strength of a compile and
a test suite.

---

## 13. Recommended next implementation milestone

**Milestone: staging verification and session hardening.**

1. Build both images on the staging VM and run the non-root health checks.
2. Obtain a certificate and confirm the gateway overwrites `X-Forwarded-For`; test a spoofed
   header from outside.
3. Run the browser walkthrough: login, 6-digit PIN change, offline lot queue, handover both
   ways, payment record and confirm, media access, privacy export and erasure.
4. Run one retention cycle on staging and read the five log lines.
5. Do one backup and one restore drill.
6. Then move access and refresh tokens to HttpOnly cookies with CSRF protection, and upgrade
   `react-router` to 7 and `i18next` to 27 in one reviewed change.
7. After that, start the first real AI milestone: a Python inference service behind
   `LotImageInference`, evaluated against the `HUMAN_CORRECTION` rows this pass now records.

---

## Suggested commit messages

1. `fix(auth): persist failed PIN attempts and lockout in their own transaction`
2. `fix(security): trust forwarded IP headers only from configured proxies`
3. `fix(media): bind photos to their owner and lot and require a lot-bound signed URL`
4. `fix(payments): require PAID, exact amount and a single confirmed receipt`
5. `fix(retention): run cleanup through a proxy-backed transactional bean and add a complete export`
6. `feat(uploads): reject oversized images before decoding`
7. `feat(ai): store human corrections as immutable prediction history`
8. `chore(db): add V9 media ownership and payment integrity migration`
9. `test: cover lockout persistence, media ownership and the payment state machine`
10. `docs: rewrite the corrective report, retention, privacy and deployment notes`

---

# CircularChain — Dataset acquisition pass (10 December 2026)

Scope: acquire, validate, organise and prepare e-waste image datasets for the
existing MobileNetV3-Small pipeline. No model was trained. No weights were
produced.

## What was done

- Accessed the official Mendeley records for ETID (bndsgcspbx/1) and the
  Bangladeshi E-Waste dataset (77383kmdnw/1) through the public API. Both
  declare CC BY 4.0; both carry the standard "further permission may be
  required for third-party content" caveat.
- Downloaded both archives through normal, authorised access (no proxy, no
  bypass). Verified size and SHA-256 against the official records.
  - ETID.zip: 2,138,154,315 bytes, SHA-256
    518d1f20407f23ae4a09b7cd9da30877799e815907fc602c43ba25c214bc9b63.
  - Bangladesh-EWaste.zip: 72,987,704 bytes, SHA-256
    f73b30286225c208e98b34f81eb5ffef7baf79e883039d2087e8db53f6ee284e.
- Extracted both into `CircularChain-Datasets/` (outside the repository).
- Validated ETID: 6269 images, 7 classes, 0 corrupt, 38 too small, 1 too large,
  2 non-image files, 2 exact duplicate groups (cross-class Mobile/Mouse).
- Validated Bangladeshi: 2157 images, 12 YOLO classes, all 640x640, 0 corrupt,
  0 exact duplicates, single class per image.
- Mapped classes. ETID: Battery->BATTERY, Cable->CABLE, PCB->PCB; Keyboard,
  Laptop, Mobile, Mouse -> unsupported. Bangladeshi: Battery_Waste->BATTERY,
  PCB->PCB, Plastic_Waste->PLASTIC; Metal_Waste and the rest -> unsupported.
- Prepared ETID supported classes with the existing pipeline:
  2829 images (PCB 1201, CABLE 183, BATTERY 1445), split 1981/424/424,
  dataset hash 328808ba690374a1cef71d6d48fd5b16f9d7a0131080b4a64a985dd82f2c5e88.
- Bangladeshi kept separate and not prepared (Roboflow augmented export;
  requires review before use).

## What was NOT done

- No model training, no weights, no metrics.
- MOTOR and ALUMINIUM remain without any usable public data.
- Bangladeshi was not merged into the training set.
- Near-duplicate detection beyond exact SHA-256 was not performed.

## Remaining manual actions

1. Licence review of ETID's underlying third-party sources before any
   commercial use of a model trained on it.
2. Collect or source MOTOR and ALUMINIUM images with permission.
3. Review Bangladeshi's Roboflow terms and augmented duplicates before use.
4. Run `train.py` and `evaluate.py` on `prepared/etid/` only after the above.
5. Copy `model.pt` and `metadata.json` into `ai/inference-service/models/`.

# Phase 8 - dataset audit, training and evaluation

Date: 11 December 2026.
Branch: `redesign/premium-ui` (nothing committed, nothing pushed).

This section covers the training pass and supersedes the "no model trained"
statements above. Labels: **Verified**, **Partially verified**,
**Not implemented**, **Blocked**, **Requires external review**.

## Readiness

| Item | Status | Evidence |
| --- | --- | --- |
| Dataset verified | **Verified** | 2,829 manifest rows = 2,829 files, 0 missing, 0 unlisted, all SHA-256 and sizes matched, labels and splits valid |
| Dataset leakage checked | **Verified** | 0 exact duplicates; embedding near-duplicate audit passes with 0 groups across splits after `fix_split.py` moved 1,273 images |
| Model trained | **Verified** | `etid-v1`, MobileNetV3-Small, 20 epochs, best validation macro F1 0.9949 |
| Model evaluated | **Verified** | 424 test images: accuracy 0.9953, macro F1 0.9966, baseline macro F1 0.2257 |
| Real inference verified | **Verified** | Spring Boot -> FastAPI -> `etid-v1` stored `SERVER_MODEL` rows; confirm, correct, invalid image, missing weights and service-down paths exercised |
| Unsupported/unknown rejection | **Not implemented** | Noise and a keyboard photo were labelled as supported classes above 0.55 |
| Commercial usage rights | **Requires external review** | ETID CC BY 4.0 with a third-party-content caveat |
| Production readiness | **Not claimed** | Experimental model, three classes, no OOD rejection, no field photos |

## 1. Dataset audit

The prepared ETID subset passed every structural check. Nothing was silently
removed or relabelled.

- 7 Battery images were excluded because they are smaller than 224 px:
  `Ewaste-5_battery_2/3/4/6/9/103/119.jpg`. 1,452 - 7 = 1,445.
- The two known cross-class duplicates are Mobile/Mouse pairs. Both classes are
  unsupported and were never in the prepared set, so they cannot leak.
- A 64-bit dHash check was tried first and rejected as unreliable: different
  batteries on the same conveyor collide. MobileNetV3 ImageNet embeddings with
  cosine >= 0.97 replaced it.
- The audit found near-duplicate groups across the old split boundaries. The
  split was rebuilt so every group stays in one split. 1,273 images moved; no
  image was deleted; no label changed; class targets 70/15/15 were kept.
- New dataset hash
  `e8ad5d65f235dc66ad6c94c6128835fb5b720b74ef87b753eeb2891b72df3b29`.
  The old hash belongs to the pre-audit split.
- 3 near-duplicate groups mix BATTERY and PCB. They stay in one split and were
  not relabelled; a human must review them.

## 2. Training

- Pretrained MobileNetV3-Small (`IMAGENET1K_V1`, torchvision), new 3-class head.
- AdamW, lr 3e-4, weight decay 1e-4, cosine annealing, batch 32, 20 epochs,
  seed 1337, class-weighted cross entropy, the project's augmentation.
- Validation-based selection on macro F1. The test split was opened once, after
training.
- Environment: Python 3.11.15, torch 2.5.1+cu121, torchvision 0.20.1+cu121,
  CUDA 12.1, GTX 1650. Duration 1,487.6 s.

## 3. Measured test results (424 images)

| Class | Precision | Recall | F1 | Support |
| --- | --- | --- | --- | --- |
| BATTERY | 0.9909 | 1.0000 | 0.9954 | 217 |
| CABLE | 1.0000 | 1.0000 | 1.0000 | 27 |
| PCB | 1.0000 | 0.9889 | 0.9944 | 180 |
| Macro | 0.9970 | 0.9963 | 0.9966 | 424 |

Accuracy 0.9953; test loss 0.0303. The only errors are 2 PCB images predicted
as BATTERY. Baseline (always BATTERY): accuracy 0.5118, macro F1 0.2257. The
model beats the baseline.

Overfitting: train loss fell to 0.0058 while validation loss flattened near
0.03, and train accuracy 0.9975 against validation 0.9929. The high score shows
these three ETID classes are visually easy; it is not evidence of field
performance.

## 4. Real inference

- Direct FastAPI calls: correct PCB, CABLE (PNG) and BATTERY results; white
  image returned UNCERTAIN; invalid file returned 422; missing weights returned
  503 on a second instance.
- Spring Boot flow: a real CABLE upload produced a stored `SERVER_MODEL` row
  (`mobilenet_v3_small`, `etid-v1`, confidence 1.0, inference id). The collector
  confirmed it (`ACCEPTED`) and then corrected it to PCB; a
  `HUMAN_CORRECTION`/`CORRECTED` row was added and the model row kept its
  original label. The confirmed material stayed in charge.
- With the Python service stopped, lot creation returned HTTP 201 and stored no
  prediction.

## 5. Limitations

- Only PCB, CABLE and BATTERY are supported. MOTOR, ALUMINIUM and PLASTIC are
  unsupported and must be chosen by a human.
- Unknown input is not rejected. Random noise -> PCB 63.7%; blurred keyboard ->
  BATTERY 98.5%; keyboard -> PCB 72.3%. The 0.55 threshold is not an
  out-of-distribution guard.
- Softmax scores are not calibrated confidence.
- No CircularChain field photos were used or tested.
- ETID third-party rights need legal review before commercial use of the model
  or its weights.

## 6. Remaining tasks

1. Legal review of ETID source-image rights before commercial use.
2. Implement and evaluate unknown/unsupported rejection (fourth class, energy
   or distance score, or a separate detector).
3. Collect CircularChain field photos with consent for MOTOR, ALUMINIUM and
   PLASTIC and for a real-world validation set.
4. Human review of the 3 mixed BATTERY/PCB near-duplicate groups.
5. Decide the model distribution path and whether weights can be shipped.
6. Optional: Docker `ai` profile run with the real weights and a Compose
   prediction call.

# Phase 9 - AI reliability, unknown rejection and field readiness

Date: 11 December 2026.
Branch: `redesign/premium-ui` (nothing committed, nothing pushed).
This section supersedes the "unknown rejection not implemented" line in Phase 8.
Everything below was measured with the existing `etid-v1` weights. The model was
not retrained.

## Readiness

| Item | Status | Evidence |
| --- | --- | --- |
| Model training verified | **Verified** | `etid-v1`, unchanged weights SHA-256 `f58a0cac…f464`, trained on the audited 2,829-image split |
| Known-class evaluation verified | **Verified** | 424 test images: accuracy 0.9953, macro F1 0.9966; 0.9951 on accepted photos after rejection |
| Unknown-material rejection verified | **Partially verified** | kNN rule: 84.9% of 1,709 ETID unknowns rejected, 15.1% false acceptance, 2.83% known rejection, AUROC 0.9813. No motor, aluminium, plastic or field photo tested |
| Field validation completed | **Not completed** | 0 field photos. Workflow and script ready |
| Docker inference verified | **Verified** | Compose `ai` profile with real weights: `OK PCB`, keyboard rejected, security settings checked, backend stored a real `SERVER_MODEL` row |
| Human correction workflow verified | **Verified** | Confirmation -> `ACCEPTED`; correction -> `HUMAN_CORRECTION`/`CORRECTED`; model row unchanged; unsupported item audited and human-corrected |
| Commercial rights reviewed | **Requires external review** | ETID third-party caveat unresolved. No legal approval |
| Production readiness | **Not production ready** | Partial rejection, no field data, no commercial clearance, three classes |

## 1. Existing model status

MobileNetV3-Small, version `etid-v1`, three classes (BATTERY, CABLE, PCB).
Weights `ai/inference-service/models/model.pt`, 6,206,618 bytes, unchanged.
Metadata was extended with the rejection rule; `model.pt` was not modified.
Test accuracy 0.9953, macro F1 0.9966 on 424 images. Training verified in Phase 8.

## 2. Rejection method selected

Five scores were compared on a dev set and applied once to a final set:
maximum softmax, negative entropy, energy (logsumexp), nearest class centroid,
and k-nearest-neighbour cosine similarity.

| Score | Dev AUROC | Final unknown rejection (about 2-3% known rejection) |
| --- | --- | --- |
| Maximum softmax | 0.9172 | 52.5% |
| Negative entropy | 0.9180 | 53.0% |
| Energy | 0.9346 | 62.2% |
| Class centroid | 0.8699 | 23.1% |
| **kNN, k=5** | **0.9845** | **84.9%** |

Selected: mean cosine similarity of the 5 nearest training embeddings,
threshold 0.745773. It is computed from the same MobileNetV3 penultimate
embedding already produced by the model. No external service, no new model.
The rule runs before the existing 0.55 softmax gate. A missing reference file
makes the service report the model as not loaded (503) instead of accepting
everything.

## 3. Unknown evaluation set provenance

- Source: ETID v1 Keyboard, Laptop, Mobile and Mouse folders, which the prepared
  dataset never used. Not ETID test images of the supported classes.
- 3,433 originals: dev 1,724, final 1,709. Keyboard 684, laptop 528,
  mobile 1,123, mouse 1,098.
- 288 derived stress copies (blurred, dark, low resolution) and 20 synthetic
  probes.
- Manifest records path, label, category, split, condition, transform, origin,
  source URL, licence, SHA-256 and size.
- Licence: ETID CC BY 4.0 with the same unresolved third-party caveat.
- Limits: in-domain e-waste only; dev/final split is not near-duplicate
  group-aware; no motors, aluminium, plastic, mixed-waste or field photos.

## 4. Known-class performance after rejection

| Metric | Value |
| --- | --- |
| Accuracy without rejection | 0.9953 |
| Known rejection rate (FRR) | 0.0283 |
| Accuracy after rejection (correct and accepted, over all known) | 0.9670 |
| Accuracy on accepted known photos | 0.9951 |
| Accepted known photos | 412 / 424 |

Twelve known photos are sent to manual selection. The accuracy of the photos
that remain automatic does not drop measurably.

## 5. Unknown-class rejection metrics

| Metric | Value |
| --- | --- |
| Unknown rejection rate | 0.8490 |
| False acceptance rate (FAR) | 0.1510 |
| Unknown photos accepted | 258 / 1,709 |
| AUROC (known vs unknown) | 0.9813 |
| Synthetic probes rejected | 20 / 20 |

Per category rejection: keyboard 72.4%, laptop 91.8%, mobile 92.5%, mouse 81.6%.
Keyboard is the weakest. A keyboard can look like a PCB, so this is expected.

## 6. False acceptance and false rejection rates

- Known false rejection: 2.83% (12 of 424). Causes extra manual selection.
- Unknown false acceptance: 15.1% (258 of 1,709). These still receive a
  suggestion, but the suggestion is never authoritative and a human must
  confirm it.
- Trade-off: lowering the threshold rejects more unknowns and more knowns. The
  2% dev budget was fixed before the final set was opened. No tuning on final.

## 7. Human review of the three mixed-label groups

Status: **unresolved**.

`ai/docs/review/mixed-groups.md` lists all 12 images with paths, labels,
SHA-256, origin and a decision field. `ai/docs/review/mixed-groups.png` is the
contact sheet. Visual observations (not decisions):

- Group 1: both photos show a memory module; the BATTERY label is doubtful.
- Group 2: eight near-identical ceiling-fixture photos carry both labels; at
  least one is wrong.
- Group 3: one pile of mixed e-waste; one label cannot describe the scene.

No image was relabelled, moved or deleted. They remain inside one split.

## 8. Field-testing readiness and results

Readiness: **workflow ready, validation not started**.
`ai/docs/FIELD-VALIDATION.md` defines consent, conditions, sample plan and
reporting. `ai/training/field-manifest-template.csv` and
`ai/training/evaluate_field.py` are ready. Field photos: **0**. Field accuracy:
**none, do not state one**. No field image was used for training or threshold
selection.

## 9. Calibration results

Temperature scaling fitted on validation only: T = 1.45.

| Set | NLL raw -> scaled | ECE raw -> scaled |
| --- | --- | --- |
| Validation | 0.0285 -> 0.0243 | 0.0079 -> 0.0066 |
| Test | 0.0303 -> 0.0271 | 0.0062 -> 0.0066 |

Raw softmax was already close on this easy test set. The app no longer shows a
confidence percentage. Raw softmax is not called calibrated confidence.

## 10. Docker inference results

Real Compose stack, Docker Desktop 29.6.1:

- `/health` 200 `ok`, `modelLoaded=true`, `etid-v1`.
- `/version`: `knn_cosine`, threshold 0.745773.
- Real PCB photo: `OK PCB` 0.9999. Real keyboard photo:
  `UNSUPPORTED_CATEGORY`, no label.
- Container: uid 10001, read-only root, models mounted read-only, 1 CPU,
  1 GiB, no published port.
- Empty model mount: `/health` degraded, predict 503 `MODEL_NOT_LOADED`.

## 11. Java-to-Python integration results

Through the running Compose stack (backend -> inference -> PostgreSQL):

- Uploaded PCB photo created row id 1: `PCB`, confidence 0.9999,
  `mobilenet_v3_small`, `etid-v1`, `SERVER_MODEL`, `SUGGESTED`.
- Uploaded keyboard photo created the lot (HTTP 201), stored no prediction row,
  and wrote one audit event `AI_UNSUPPORTED_CATEGORY` with the plain reason.
- Human confirmation set row 1 to `ACCEPTED`.
- Human correction on the unsupported item added a `HUMAN_CORRECTION` /
  `CORRECTED` row; no model row changed.
- With inference stopped, lot creation returned 201 and stored no prediction.

## 12. Dataset and model licence concerns

- ETID is CC BY 4.0 with a third-party-content caveat. Per-image provenance is
  not supplied. The chain of title is incomplete.
- ImageNet pretrained weights come from torchvision 0.20.1
  (`IMAGENET1K_V1`); record it in any model card.
- The reference embeddings are derived from ETID training images.
- No commercial approval. Do not publish the weights.
- Full record and reviewer questions: `ai/docs/LICENCE-REVIEW.md`.

## 13. Exact remaining manual actions

1. Legal review of ETID source-image rights and of weight distribution.
2. Human decision on the 3 mixed-label groups in
   `ai/docs/review/mixed-groups.md`.
3. Collect consented field photos (about 150) and run
   `evaluate_field.py`. Do not tune on that set.
4. Decide whether 15.1% false acceptance is acceptable. If not, choose a
   stricter threshold and measure the extra manual workload.
5. Collect MOTOR, ALUMINIUM and PLASTIC data per the acquisition plan; do not
   add classes without an evaluation plan.
6. Keep the threshold and metadata under version control with the model.

## 14. Final readiness assessment

The model is technically complete for a three-class experimental deployment.
It now refuses most unknown e-waste instead of confidently calling it PCB,
CABLE or BATTERY, and the app shows no misleading confidence percentage. The
Java, Docker and human-correction paths work with the real weights.

It is **not production ready**. 15.1% of ETID unknowns still pass, no field
photo was tested, three material classes are missing, and commercial rights are
not reviewed. Treat every prediction as a suggestion that a person must check.

## Checks run in this pass

- `pytest -q` in `ai/inference-service`: 12 passed.
- `mvn test` in `backend`: 85 passed, 0 failures.
- `npm test` in `frontend`: 8 passed; `npm run build` succeeded.
- English/Tamil key parity test passed.
- Docker Compose inference and Java->Python flow: manual curl checks listed
  above.
- Dataset audit, rejection and calibration scripts were run; their JSON reports
  are in `CircularChain-Datasets/reports/`.
