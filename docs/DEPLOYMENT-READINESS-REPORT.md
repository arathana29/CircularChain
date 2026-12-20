# CircularChain — Phase 1: Deployment Readiness Inspection Report

Date: 2026-12-20

Status labels used in this report:

- **VERIFIED** — confirmed by a safe read-only check or direct file inspection during this phase.
- **IMPLEMENTED BUT NOT VERIFIED** — code or configuration exists, but the target environment or runtime path was not tested in this phase.
- **INCOMPLETE** — some required work exists, but a necessary part is missing.
- **BLOCKED** — a technical, hosting, external or legal constraint prevents safe progress now.
- **HUMAN ACTION REQUIRED** — a person, owner, reviewer or external authority must act or decide.
- **OPTIONAL** — useful improvement for production, not required for a basic public demo.

Inspection rule: this phase changed no application source, no frontend or backend configuration, no migration, no database record, no upload, no Docker volume, no demo account and no AI model. Docker was not started, stopped, rebuilt or reset. The only file created is this report.

Live checks today are separated from Day 7 records. Day 7 test counts and health values are recorded evidence; they were not re-run today because Docker was not running.

---

## 1. Executive summary

The existing local demo files and configuration remain present and were not changed. Compose syntax is valid, the local `.env` still selects demo mode with AI enabled, the AI model checksums match the locked `etid-v1` records, and both local backup files pass SHA-256 verification. However, **the local stack is not running now**: Docker Desktop is not running, `docker compose ps` cannot connect to the Docker API, and `http://localhost:8081` is unreachable. The safe startup command is recorded in section 21.

The application is **not ready for public deployment**. The code has a solid local-demo foundation, but the proposed free hosting design has real blockers:

1. **Render Free backend is too small and unreliable for this stack.** Render Free gives 0.1 CPU and 512 MB RAM, spins down after 15 minutes, has an ephemeral filesystem and can restart the service at any time. The local Compose limits are 768 MB for development and 1 GB for production. A Spring Boot 3.3.5 / Java 21 service with HikariCP and image processing is not safely supported in 512 MB.
2. **Supabase Free is usable only for a small pilot, not a dependable public service.** It has 500 MB database size, 1 GB storage, 5 GB egress, no automated backups, and pauses projects after a week of low activity. Supabase Free storage is not a drop-in replacement for the current local filesystem storage.
3. **Online AI hosting is blocked by memory, latency, security and licensing.** The inference image needs PyTorch CPU, the Compose limit is 1 CPU / 1 GB, and the model files are 10 MB on disk. Free hosting options either lack enough memory, cold-start too slowly for the backend's 8-second read timeout, require a paid plan for Docker compute, or would expose an unauthenticated service. The AI licensing review also forbids publishing the weights or reference embeddings until legal clearance exists.
4. **Cloud media storage is not implemented yet.** `StorageService` exposes only `storeImage`. `MediaController`, `MediaService`, `RetentionOperations` and `HttpLotImageInference` still read or delete files directly from the local filesystem.
5. **A split Vercel frontend and Render backend is not a configuration-only change.** The frontend can call a different API origin through `VITE_API_BASE_URL`, but returned media URLs are relative `/api/media?...`. They would resolve to the Vercel domain and fail. The nginx CSP is also not applied automatically on Vercel, and no `vercel.json` exists for SPA rewrites or headers.
6. **Human and legal work remains open:** native Tamil review, field-photo validation (0 photos collected), AI commercial licensing, legal review of the privacy notice, off-host backup and scheduling, and the ledger adjustment rule.

Local demo protection status:

| Check | Current result | Status |
| --- | --- | --- |
| Application source/config/migrations unchanged in this phase | No edits made; only this report created | VERIFIED |
| Docker Compose config valid (`docker compose --profile ai config --quiet`) | Exit code 0 | VERIFIED |
| Docker daemon available | Not running; Docker API pipe missing | BLOCKED |
| Live containers/health at inspection time | Could not check because Docker is stopped | BLOCKED |
| Local demo remains usable after starting Docker | Startup files, model and backups are present; live start was not run by rule | IMPLEMENTED BUT NOT VERIFIED |
| Latest repository migration | V11 present | VERIFIED |
| Current live Flyway schema version | Not checked now; Day 7 recorded version 11 | BLOCKED |
| Locked AI model files and checksums | All three checksums match the Day 7 record | VERIFIED |
| Live inference health (`etid-v1` loaded) | Not checked now; Day 7 recorded `modelLoaded=true`, `modelVersion=etid-v1` | BLOCKED |
| Local backup files and checksums | Both files present; both checksums OK | VERIFIED |
| Off-host backup copy and schedule | No authorised destination or schedule | HUMAN ACTION REQUIRED |
| Public deployment of the proposed free stack | Not ready | BLOCKED |

---

## 2. Current project architecture

### 2.1 Components

| Component | Technology | Build / run | Port / address | Evidence | Status |
| --- | --- | --- | --- | --- | --- |
| Frontend | React 18, Vite 5, React Router 6, Axios, react-i18next, Dexie, vite-plugin-pwa | `npm run build` produces `dist/`; Docker multi-stage build uses Node 20 and serves with unprivileged nginx | Container 8080; local host 8081 | `frontend/package.json`, `frontend/vite.config.js`, `frontend/Dockerfile`, `frontend/nginx.conf` | VERIFIED |
| Backend | Java 21, Spring Boot 3.3.5, Maven, Spring Web, Spring Security, Spring Data JPA, JJWT 0.12.6, Bean Validation, Flyway | `mvn test`; Dockerfile builds jar with Maven and runs on Eclipse Temurin 21 JRE as uid 1001 | Internal 8080; no host port in Compose | `backend/pom.xml`, `backend/Dockerfile`, `backend/src/main/resources/application.yml` | VERIFIED |
| Database | PostgreSQL 16 Alpine, Hibernate `ddl-auto: validate`, Flyway enabled at startup, HikariCP pool size 10 | Docker service `db`; volume `dbdata` | Internal 5432; loopback host `127.0.0.1:5433` | `docker-compose.yml`, `application.yml` | VERIFIED |
| AI inference | Python 3.11, FastAPI, Uvicorn 1 worker, PyTorch 2.5.1 CPU, torchvision 0.20.1, MobileNetV3-Small | Docker Compose profile `ai`; model files mounted read-only | Internal `inference:8090`; no published host port | `ai/inference-service/Dockerfile`, `requirements.txt`, `app/main.py`, `docker-compose.yml` | VERIFIED |
| Image storage | Local filesystem through `StorageService`; files under `/app/uploads`; database stores relative paths | Named volume `uploads`; served only through signed `/api/media` URLs | No public `/uploads` route | `LocalFileStorageService.java`, `MediaController.java`, `docker-compose.yml` | VERIFIED |
| Reverse proxy (local) | nginx frontend container; proxies `/api/` to backend | `frontend/nginx.conf` | Host 8081 | `frontend/nginx.conf` | VERIFIED |
| Production Linux VM stack | `docker-compose.prod.yml` adds TLS nginx gateway; no host ports for db/backend/frontend | Not started or tested in this phase | Gateway 80/443 | `docker-compose.prod.yml`, `deploy/gateway/nginx.conf`, `docs/DEPLOYMENT.md` | IMPLEMENTED BUT NOT VERIFIED |

### 2.2 API structure

Controllers under `backend/src/main/java/com/circularchain/controller/` expose these main areas:

- `/api/auth` — collector and recycler registration, login, refresh, logout, logout-all, change PIN, current user.
- `/api/lots` — collector lot creation, listing, detail, offline sync, edit, matching, recycler selection, handover confirmation, payment confirmation, material verification/correction.
- `/api/recycler` — recycler incoming lots, offer/accept/reject, handover submission, payment record, profile, materials and prices, stats.
- `/api/admin` — dashboard, recycler approval/rejection, users, materials, prices, lots, transactions, disputes, ledger adjustment, audit, AI overview/evaluation.
- `/api/uploads` and `/api/media` — authenticated image upload and signed-URL image read.
- `/api/ai` — authenticated status/classify/lot AI views; collector-only actions.
- `/api/privacy` — authenticated export, consent, erasure request, request history.
- `/api/materials`, `/api/prices`, `/api/ledger`, `/api/health` — public reference reads, collector ledger, and health.

### 2.3 Docker Compose services, profiles, ports, volumes

`docker-compose.yml`:

- Services: `db`, `backend`, `inference` (profile `ai`), `frontend`.
- Published ports: `frontend` host `${FRONTEND_PORT:-8081}` to container 8080; `db` loopback `127.0.0.1:5433` to 5432. Backend and inference have no published ports.
- Named volumes: `dbdata` at `/var/lib/postgresql/data`; `uploads` at `/app/uploads`. Model files use a read-only bind mount from `ai/inference-service/models` to `/models`.
- Networks: no explicit network, so Compose default network.
- Resource limits: db 512 MB; backend 768 MB; inference 1 GB and 1 CPU; frontend 128 MB.
- Security: `no-new-privileges`; backend non-root; inference non-root and read-only root filesystem with tmpfs `/tmp`.
- Health checks: db `pg_isready`; backend `/api/health` contains `"status":"UP"`; inference `/health`; frontend `/healthz`.

`docker-compose.prod.yml` (for a single hardened VM):

- Services add `gateway` (nginx 1.27 Alpine, ports 80/443) and remove published host ports from db/backend/frontend.
- `frontend`, `backend`, `db` and `inference` stay on the internal network; gateway mounts TLS certificates and ACME webroot.
- Production defaults: `SPRING_PROFILES_ACTIVE=prod`, `SEED_ENABLED=false`, `TRUSTED_PROXIES=172.16.0.0/12`.

### 2.4 Environment and external dependencies

`.env.example` documents all supported variables. Actual local `.env` variable names were inspected without printing values. Category list:

- Database: `DB_URL`, `DB_USER`, `DB_PASSWORD`.
- Server and CORS: `SERVER_PORT`, `FRONTEND_PORT`, `CORS_ORIGINS`.
- Profiles and demo seed: `SPRING_PROFILES_ACTIVE`, `SEED_ENABLED`, `ADMIN_PHONE`, `ADMIN_PIN`, `DEMO_PIN`.
- Security: `JWT_SECRET`, `JWT_TTL_MINUTES`, `JWT_REFRESH_DAYS`, `AUTH_MAX_FAILED_ATTEMPTS`, `AUTH_LOCKOUT_MINUTES`, auth/upload rate limits.
- Proxy: `TRUSTED_PROXIES`.
- Storage and media: `STORAGE_DIR`, `MEDIA_URL_MINUTES`.
- AI: `AI_ENABLED`, `AI_SERVICE_URL`, `AI_CONNECT_TIMEOUT_MS`, `AI_READ_TIMEOUT_MS`, `AI_CONFIDENCE_THRESHOLD`, `AI_MODEL_NAME`, `AI_MODEL_VERSION`.
- Privacy retention: `PRIVACY_CONSENT_VERSION`, `AUDIT_RETENTION_DAYS`, `MEDIA_RETENTION_DAYS`, `DATA_REQUEST_RETENTION_DAYS`, `UNATTACHED_MEDIA_RETENTION_HOURS`.
- Tests: `TEST_DB_URL`, `TEST_DB_USER`, `TEST_DB_PASSWORD`, `USE_TESTCONTAINERS`.
- Frontend: `VITE_API_BASE_URL` (see `frontend/.env.example`).

Local `.env` safe facts (no secrets): `SPRING_PROFILES_ACTIVE=demo`, `SEED_ENABLED=true`, `AI_ENABLED=true`, `AI_MODEL_NAME=mobilenet_v3_small`, `AI_MODEL_VERSION=etid-v1`, `AI_SERVICE_URL=http://inference:8090`, `FRONTEND_PORT=8081`, `SERVER_PORT=8080`, `STORAGE_DIR=./uploads`. `DB_PASSWORD` and `JWT_SECRET` are set. This is a local demo configuration and must not be used as a public production configuration (section 12).

External service dependencies at runtime: none for core login, lots, matching, handover and ledger. The AI service is internal and optional for availability. Payments are recorded receipts, not a payment gateway. There is no email, SMS, push or cloud storage integration.

---

## 3. Existing features and their implementation status

| Feature | Implementation | Status | Evidence |
| --- | --- | --- | --- |
| Collector registration, PIN login, PIN change, logout | Phone + PIN; BCrypt; JWT access token; rotating refresh token; consent required; 6-digit PIN for new accounts | IMPLEMENTED BUT NOT VERIFIED online | `AuthController.java`, `AuthService.java`, `AuthDtos.java`, `TokenService.java` |
| Recycler registration and admin approval | Public registration creates `authorized=false`; admin approve/reject; only active + authorized recyclers appear in matching | VERIFIED in code; online flow not tested | `AuthService.java`, `AdminService.java`, `RecyclerMatcher.java`, `LotService.java` |
| Role-based access control | Security rules enforce ADMIN, RECYCLER, COLLECTOR paths; ownership checks in services | VERIFIED in code; public access tests pending | `SecurityConfig.java`, controllers/services, Day 7 tests |
| Lot creation and editing | Create with material, weight, photo, location, notes; safe edit only before recycler/financial activity; edit history and optimistic version | IMPLEMENTED BUT NOT VERIFIED online | `LotService.java`, `V11__lot_edit_history_and_version.sql` |
| Offline queue and sync | IndexedDB `pendingLots` includes photo blob; sync on reconnect/retry; idempotent `client_uuid`; session expiry preserves queue | IMPLEMENTED BUT NOT VERIFIED online | `frontend/src/utils/db.js`, `frontend/src/utils/sync.js`, `frontend/src/hooks/useSync.js`, `NewLot.jsx` |
| Price intelligence | Percentile price estimates from `SOURCED` records; `SIMULATED` demo prices excluded from estimates | VERIFIED in code; not re-run today | `PriceStatsService.java`, `DataSeeder.java`, price tests, Day 7 report |
| Recycler matching | Hard filters for active/authorized recyclers and material/price; distance, transport cost, net return, reliability, quantity fit | VERIFIED in code; not re-run today | `RecyclerMatcher.java`, `RecyclerRepository.java`, `MatchingService.java` |
| Two-sided handover and ledger | Recycler submits weight/price/payment mode; collector confirms or rejects; immutable ledger and one earning per handover | VERIFIED in code; not re-run today | `HandoverService.java`, `V1__schema.sql`, `V5__two_sided_handover.sql`, Day 7 reports |
| Payments | Recorded as receipts; collector confirms receipt; no bank transfer or gateway | VERIFIED in code | `HandoverService.java`, `Payment*.java` |
| AI material suggestion | Server-side image classification; only BATTERY, CABLE, PCB; suggestion only; human confirmation/correction required; failures do not block lot creation | IMPLEMENTED BUT NOT VERIFIED online | `HttpLotImageInference.java`, `AiPredictionService.java`, `AiService.java`, `AiSuggestion.jsx` |
| Privacy tools | Export, consent, erasure/pseudonymisation, request history; erasure removes photos and personal fields but keeps financial ledger | VERIFIED in code; legal review pending | `PrivacyService.java`, `PrivacyController.java`, `docs/PRIVACY.md` |
| Audit and retention | Append-only audit events; nightly retention job; immutable ledger entries | VERIFIED in code; live scheduler not checked | `V8__audit_and_consent.sql`, `RetentionService.java`, `RetentionOperations.java` |
| PWA and offline app shell | Manifest/service worker generated by `vite-plugin-pwa`; app shell precache; reference GET caching | IMPLEMENTED BUT NOT VERIFIED on public HTTPS host | `frontend/vite.config.js`, `frontend/e2e/workflow.spec.js` |
| Bilingual UI (English/Tamil) | react-i18next; 810 keys each per Day 7 record; language switcher | IMPLEMENTED BUT NOT VERIFIED for native quality | `frontend/src/i18n/en.json`, `ta.json`, Day 7 report, `docs/redesign/TAMIL_REVIEW.md` |
| Public cloud deployment | No public deployment configuration, no cloud storage adapter, no cloud backup schedule | INCOMPLETE | `docs/DEPLOYMENT.md` (single-VM runbook only), repository inspection |

---

## 4. Local demo health and protection status

### 4.1 Live checks performed today (2026-12-20)

| Check | Command / method | Observed result | Status |
| --- | --- | --- | --- |
| Compose configuration, default | `docker compose config --quiet` | Exit code 0 | VERIFIED |
| Compose configuration, AI profile | `docker compose --profile ai config --quiet` | Exit code 0 | VERIFIED |
| Docker daemon | `docker info --format '{{.ServerVersion}}'` | Failed to connect to `npipe:////./pipe/dockerDesktopLinuxEngine` (daemon not running), exit 1 | BLOCKED |
| Running containers | `docker compose ps --format json` | Failed to connect to Docker API | BLOCKED |
| Frontend HTTP availability | `curl -sS -m 10 http://localhost:8081/api/health` | Connection failed, HTTP 000 | BLOCKED |
| Local backup files | `ls -lh backups` | DB dump 122 KB, uploads archive 59 MB, checksum file 200 bytes (17 Dec 2026) | VERIFIED |
| Backup checksums | `cd backups && sha256sum -c circularchain-20261217-094258.sql.gz.sha256` | Both DB dump and uploads archive `OK` | VERIFIED |
| Uploads archive readable | `tar -tvzf backups/uploads-20261217-094258.tar.gz` | 47 entries; 43 regular files; exit 0 | VERIFIED |
| AI model files | `ls -lh ai/inference-service/models` | `model.pt` 6.0 MB, `reference_embeddings.npz` 4.1 MB, `metadata.json` 9.2 KB, `README.md` 485 B | VERIFIED |
| AI model checksums | `sha256sum` of the three files | Matches recorded Day 7 SHA-256 values | VERIFIED |
| Model metadata | `ai/inference-service/models/metadata.json` | `modelName=mobilenet_v3_small`, `modelVersion=etid-v1`, labels BATTERY/CABLE/PCB, rejection `knn_cosine` threshold 0.745773 | VERIFIED |
| Live containers, backend health, DB connectivity, Flyway version, AI health | Not available | Docker daemon stopped; not started by inspection rule | BLOCKED |
| Live database and upload volumes | Not available | Cannot inspect Docker named volumes while daemon is stopped | BLOCKED |
| Local `.env` configuration | Variable names and safe non-secret facts only | Demo profile, seed true, AI enabled, model `etid-v1`; required DB and JWT secrets set; no values printed | VERIFIED |

The current host has a local `.pgdata` directory (about 81 MB), but `docker-compose.yml` uses the named volume `dbdata`, not that directory. Its contents were not read or changed, and it was not treated as proof of the running database.

### 4.2 Day 7 recorded state (historical, not re-tested today)

From `docs/FINAL-VERIFICATION-REPORT.md`:

- All four containers (`db`, `backend`, `frontend`, `inference`) were healthy at the final Day 7 rebuild.
- `/api/health` returned `{"status":"UP","service":"circularchain","database":"UP"}`.
- Flyway latest version was 11.
- Inference health reported `modelLoaded=true`, `modelVersion=etid-v1`, classes BATTERY/CABLE/PCB.
- Automated results recorded: backend 114 passed; frontend unit 41 passed; Playwright 25 passed; Python inference 12 passed; English/Tamil parity 810 keys each; production build passed.
- Media restore drill recorded as passed: checksums OK; 43 archive files restored; restored counts matched the backup baseline; all 43 images decoded.
- Recorded counts after the final browser run: account 115, lot 88, handover 61, ledger_entry 64, audit_event 1722, media_record 54, price_record 70, recycler_offer 61, lot_edit_history 28. These counts were **not** revalidated today.

Those values are evidence of the previous run, not current live health.

### 4.3 Safe local use for a college demonstration

Exact startup command:

```bash
docker compose --profile ai up --build -d
```

App URL: <http://localhost:8081>

Health check: <http://localhost:8081/api/health>

The local `.env` is already configured for the demo profile and AI. Demo accounts exist in the local database and are documented for local use in `README.md` and `docs/DEMO-CHECKLIST.md`; credentials are deliberately not repeated in this report. The seeded demo administrator is marked `mustChangePin` and must set a personal PIN on first login.

For the demonstration:

1. Start Docker Desktop first (it was not running during this inspection).
2. Run the startup command above.
3. Wait until all four services are healthy with `docker compose --profile ai ps`.
4. Open `http://localhost:8081` and follow `docs/DEMO-CHECKLIST.md`.
5. Keep Docker volumes intact. Safe stop: `docker compose --profile ai stop`. Removing containers while keeping volumes: `docker compose --profile ai down`.

**Never run `docker compose down -v` or `docker compose --profile ai down -v`.** That deletes the database and uploads volumes.

Local demo protection result: **VERIFIED at file/config/checksum level; live start not performed by rule.** The existing local demo is safe from changes made in this phase and is expected to be usable after startup, but live availability today is **BLOCKED** by the stopped Docker daemon.

---

## 5. Database and migration status

| Item | Result | Status |
| --- | --- | --- |
| Database engine | PostgreSQL 16 (`postgres:16-alpine`) | VERIFIED |
| Flyway | Enabled on backend startup; `ddl-auto: validate` | VERIFIED |
| Migration files | `V1__schema.sql` through `V11__lot_edit_history_and_version.sql`; no V12 or later in repository | VERIFIED |
| Latest schema version in code | V11 | VERIFIED |
| Current live schema version | Not checked now; Day 7 recorded version 11 | BLOCKED |
| Applied migrations edited in this phase | None | VERIFIED |
| Persistence | Named volume `dbdata`; local DB host port loopback only `127.0.0.1:5433` | VERIFIED in config |
| Existing backup files | `backups/circularchain-20261217-094258.sql.gz` and `backups/uploads-20261217-094258.tar.gz` | VERIFIED |
| Existing backup checksum | Both files pass the checksum file | VERIFIED |
| Day 7 restore drill | Recorded passed against a temporary restore location; live DB/uploads untouched | IMPLEMENTED BUT NOT VERIFIED today |
| Off-host backup and schedule | No destination or schedule | HUMAN ACTION REQUIRED |
| Supabase compatibility | PostgreSQL schema should be portable; SSL and pooler configuration must be tested on a scratch project | INCOMPLETE |
| Data migration to cloud | No migration or restore into cloud has been performed | INCOMPLETE |

Schema integrity protections visible in migrations:

- `lot.client_uuid` is `uuid not null unique`; sync retries return the existing lot.
- `handover.lot_id` is unique; one handover per lot.
- Ledger entries are protected by an immutability trigger; corrections must use a new `ADJUSTMENT` row.
- Audit events and lot edit history are append-only triggers.
- `lot_item.verified` and AI prediction history keep human confirmation separate from model suggestions.
- V9 adds media ownership/lot binding, tombstones for deleted photos, payment integrity checks and human correction rows.
- V11 adds `edit_version` and append-only edit history.

Supabase notes for a future migration:

- Supabase Free limits (checked 20 December 2026): 500 MB database, 1 GB file storage, 5 GB egress, 2 active projects, no automatic backups, project pause after one week of low activity. The current database dump is only 122 KB compressed and the 43 restored image files are in a 59 MB archive, so the current data size is far below 500 MB. Growth and abuse are the real limits.
- Use a session pooler on port 5432 with `sslmode=require` for an IPv4 persistent backend, or the direct connection when IPv6 or an IPv4 add-on is available. Avoid transaction pooler port 6543 for Hibernate/Flyway unless prepared statements are disabled and Flyway migration is separately validated. Supabase's own Spring Boot guidance recommends session pooler port 5432 for this reason.
- Run and validate Flyway V1–V11 on a separate scratch Supabase project before touching any live data. Do not connect the local app to a public production database for tests.

---

## 6. Authentication and registration readiness

### 6.1 Existing behaviour

| Behaviour | Current implementation | Evidence | Status |
| --- | --- | --- | --- |
| Public Collector registration | `POST /api/auth/register`; role hard-coded to `COLLECTOR`; requires consent; creates collector + account in one transaction; returns session | `AuthService.registerCollector`, `AuthDtos.RegisterCollectorRequest` | VERIFIED in code; online test pending |
| Public Recycler registration | `POST /api/auth/recycler/register`; authorization number required as text; `authorized=false`, `active=true`; can log in and manage own profile/prices, but is excluded from matching until admin approval | `AuthService.registerRecycler`, `RecyclerMatcher.evaluate`, `RecyclerRepository` | VERIFIED in code; online test pending |
| Admin creation | No public admin registration endpoint. `DataSeeder` creates admin only when **both** the `demo` profile and `SEED_ENABLED=true` are active; seeded admin has `mustChangePin=true`. Production runbook says create first admin manually with a BCrypt hash. | `DataSeeder.java`, `SecurityConfig.java`, `docs/DEPLOYMENT.md` section 7 | VERIFIED in code; production bootstrap HUMAN ACTION REQUIRED |
| Recycler approval/rejection | Admin-only `PUT /api/admin/recyclers/{id}/approve` and `/reject`; approve sets authorized + active + verified time; reject sets authorized false + inactive; audited | `AdminController.java`, `AdminService.java` | VERIFIED in code |
| PIN login | Phone normalised, 6-digit PIN for new accounts; legacy 4-digit login accepted once and forces PIN change; BCrypt cost 10; generic wrong-phone/wrong-PIN message | `AuthService.java`, `AuthDtos.java`, `SecurityConfig.passwordEncoder` | VERIFIED in code |
| PIN storage | BCrypt hash only; plain PIN is never stored; PIN change revokes all tokens | `Account.pinHash`, `AuthService.changePin` | VERIFIED |
| Access token | HS256 JWT; TTL default 60 minutes, capped at 60; includes role, account id and token version; startup rejects missing/short/known dev secrets outside demo/test | `JwtService.java`, `application.yml` | VERIFIED |
| Refresh token | Opaque 32-byte random token; only SHA-256 hash stored in DB; 14-day expiry; rotates on use; reuse of a rotated token revokes all sessions | `TokenService.java`, `V4__auth_hardening.sql` | VERIFIED |
| Token storage in browser | Access and refresh tokens and cached user are stored in `localStorage` under `cc_token`, `cc_refresh`, `cc_user`; failed refresh clears all three but leaves IndexedDB queue | `frontend/src/services/api.js`, `AuthContext.jsx` | VERIFIED |
| Logout | Frontend clears local session immediately, then calls `/api/auth/logout` to revoke refresh token; access token stays valid until expiry unless logout-all or PIN change bumps token version | `AuthContext.jsx`, `TokenService.java`, `JwtAuthFilter.java` | VERIFIED |
| Account lockout | 5 failed PINs lock for 15 minutes; DB row lock prevents parallel bypass; per-account 8 attempts/min and per-IP login 10/min | `LoginAttemptService.java`, `RateLimitFilter.java`, `application.yml` | VERIFIED in code; Day 7 backend lockout test recorded |
| Role-based endpoint protection | `/api/admin/**` requires ADMIN; `/api/recycler/**` requires RECYCLER; `/api/lots/**`, `/api/ledger/**`, `/api/ai/**` collector actions require COLLECTOR; any unlisted API route requires authentication | `SecurityConfig.java` | VERIFIED in code; public access testing pending |
| Unauthorized API access | Missing/invalid token returns JSON 401; authenticated wrong role returns JSON 403; `/api/auth/me` is not public; `/api/media/**` is public only with a valid signed URL | `SecurityConfig.java`, `MediaUrlService.java` | VERIFIED in code |
| CORS | Allowed origins come from `CORS_ORIGINS`; default only localhost Vite origins; credentials disabled; Authorization header allowed; same-origin proxy requests hide a matching Origin header | `SecurityConfig.java`, `SameOriginHeaderFilter.java`, `application.yml` | VERIFIED in code; production origin needs configuration |
| Sensitive data in API responses | DTOs do not expose PIN hashes, token hashes or secrets; login errors are generic for unknown phone/wrong PIN; inactive account returns a distinct 403; registration conflict reveals an existing phone | `AuthDtos.java`, `AuthService.java`, error handler | VERIFIED in code; minor enumeration risk |
| CSRF | Disabled because API is stateless Bearer-token based and `allowCredentials=false`; no auth cookies | `SecurityConfig.java` | VERIFIED in code |

### 6.2 Security assessment and recommendations

- **Local demo config:** `.env` currently uses `SPRING_PROFILES_ACTIVE=demo` and `SEED_ENABLED=true`. That is correct for the local demonstration but unsafe for a public host. Public deployment must use `prod`, `SEED_ENABLED=false`, empty demo admin/PIN variables and unique production DB/JWT secrets.
- **Admin protection:** There is no public endpoint that creates ADMIN accounts. Keep that property. Create the first production admin only through a controlled server-side procedure, force a strong personal PIN and never enable demo seeding.
- **Collector registration:** Open registration is appropriate for the product goal, but it has no phone OTP or CAPTCHA. Per-IP registration limit is 5/min and is held in memory in one process. A public free deployment needs edge rate limiting, monitoring, lower upload quota, and optionally OTP/CAPTCHA before broad launch.
- **Recycler approval:** Pending recyclers can log in and set their own prices/materials, but cannot receive or see lots because matching filters on `active && authorized` and selection checks both flags. Admin must actually verify the authorization number; today it is only a text field.
- **Token trade-off:** Storing tokens in `localStorage` works across origins with Bearer auth and avoids cookie/SameSite problems, but XSS could steal them. The nginx CSP helps in the current Docker deployment; a Vercel deployment must add equivalent security headers. Moving to HttpOnly cookies is a larger change and would require explicit CSRF design; it is optional for this project.
- **Lockout abuse:** Five bad PINs can lock a known account for 15 minutes. This is acceptable for a small pilot but can be used for denial of service. Monitor lockouts; no change is recommended before launch.
- **Cross-origin auth:** Bearer tokens plus `CORS_ORIGINS` are compatible with a separate frontend origin because credentials are not used. The frontend API client supports `VITE_API_BASE_URL`. However, media URLs and CSP still need work (sections 7 and 10).

---

## 7. Frontend deployment readiness

| Finding | Evidence | Status |
| --- | --- | --- |
| Framework and build | React 18 + Vite 5; `npm run build` outputs `dist/`; Docker build uses Node 20 | VERIFIED |
| Static hosting suitability | SPA assets are static; Vercel Hobby or another static host can serve the build | VERIFIED |
| SPA fallback and headers on Vercel | No `vercel.json` or equivalent in repository; nginx fallback and security headers are Docker-only | INCOMPLETE |
| Security headers/CSP on Vercel | nginx sends CSP, X-Frame-Options, nosniff, Referrer-Policy and Permissions-Policy; Vercel will not read `frontend/security-headers.conf` unless configured separately | INCOMPLETE |
| API base URL support | `api.js` supports `VITE_API_BASE_URL`; empty means same origin | VERIFIED |
| Media URLs across origins | Backend signs relative `/api/media?...`; `photoUrl()` leaves a leading `/` unchanged, so on a separate frontend host these images point to the frontend host, not the backend | INCOMPLETE (blocker for naive split hosting) |
| CSP compatibility for split origins | Current CSP uses `connect-src 'self'` and `img-src 'self' data: blob:`; a separate API origin needs explicit CSP or same-origin proxying | INCOMPLETE |
| PWA on Vercel | Vite PWA produces manifest/service worker; HTTPS on Vercel supports service workers; production HTTPS and SPA rewrite must be tested | IMPLEMENTED BUT NOT VERIFIED |
| Offline API caching across origins | Workbox runtime cache matches `/api/materials` and `/api/prices` by pathname; cross-origin behavior was not tested | IMPLEMENTED BUT NOT VERIFIED |
| Demo login exposure | Demo logins are gated by `import.meta.env.DEV` and not enabled in Docker build; production bundle does not include demo credentials | VERIFIED |
| Vercel Hobby terms | Hobby is free for personal/non-commercial use; Vercel terms restrict commercial use and allow plan changes | HUMAN ACTION REQUIRED (confirm non-commercial use) |

Recommended frontend approach:

- For a **same-origin** launch, host the frontend and API under one origin, or configure a Vercel rewrite `/api/*` to the backend HTTPS origin. This preserves relative signed media URLs and allows a strict `'self'` CSP. Test the rewrite with uploads, auth headers and offline sync before relying on it.
- If using a **separate API origin**, you need: `VITE_API_BASE_URL`, `CORS_ORIGINS` on the backend, CSP `connect-src`/`img-src` including the API origin, and a frontend change so signed media URLs resolve against the API origin. CORS `allowCredentials` can stay false because auth uses Bearer headers.
- Add SPA rewrite and security headers to the static host configuration before public launch. No such change was made in this phase.

---

## 8. Backend deployment readiness

| Finding | Evidence | Status |
| --- | --- | --- |
| Runtime and build | Java 21, Spring Boot 3.3.5, Maven; Dockerfile builds jar and runs as non-root uid 1001 | VERIFIED |
| Memory requirement | Compose limits: 768 MB local, 1 GB prod; JVM uses `-XX:MaxRAMPercentage=75`; HikariCP pool 10; image decoding can use extra heap | VERIFIED |
| Render Free compatibility | Render Free is 0.1 CPU / 512 MB RAM; half the local memory limit and far below the prod limit | BLOCKED for reliable public use |
| Render Free lifecycle | Spins down after 15 idle minutes, takes about 1 minute to wake, ephemeral filesystem, no persistent disk, can restart at any time, 750 free instance hours/month | VERIFIED from provider docs |
| Render external service calls | Free service may be suspended for unusually high service-initiated traffic such as external DB/storage calls | BLOCKED risk for external Supabase/object storage |
| Backend health probe | `/api/health` checks DB `select 1`; container healthcheck requires `"status":"UP"` | VERIFIED in code |
| Startup migration | Flyway runs automatically at startup against the configured datasource | VERIFIED in code |
| Database connection | Default Hikari pool size 10; needs SSL and compatible pooler for Supabase | INCOMPLETE until target DB tested |
| CORS for separate frontend | Environment variable `CORS_ORIGINS` exists; default is localhost Vite origins only | IMPLEMENTED BUT NOT VERIFIED |
| File upload limits | Backend multipart max file 5 MB / request 6 MB; frontend nginx `client_max_body_size 8m`; gateway 8m | VERIFIED |
| Timeouts | Frontend Axios timeout 20 s; AI classification request timeout 25 s; nginx proxy read timeout 60 s; backend AI connect 2 s / read 8 s | VERIFIED |
| Rate limiting | Login/register/PIN/session/upload limits are in-memory in one backend process; per-account login limit and DB lockout still work across instances | VERIFIED; multi-instance limitation is OPTIONAL to fix |
| Production single-VM runbook | `docs/DEPLOYMENT.md` describes hardened VM with TLS gateway; not started or tested in this phase | IMPLEMENTED BUT NOT VERIFIED |
| Render paid alternative | Render `1c-2g` (1 CPU / 2 GB) is listed as a paid compute plan; exact price must be confirmed in the account | OPTIONAL / HUMAN ACTION REQUIRED (budget) |

Conclusion: a free Render web service is suitable only for a smoke test with low traffic and accepted cold starts. It is not a safe target for the "anyone can visit and use the app" requirement. Use a paid 2 GB instance or an always-on VM for the backend.

---

## 9. AI deployment readiness

| Finding | Evidence | Status |
| --- | --- | --- |
| Model identity | MobileNetV3-Small `etid-v1`; classes BATTERY, CABLE, PCB; 224x224 input; unsupported MOTOR/ALUMINIUM/PLASTIC | VERIFIED from `metadata.json` |
| Model files present | `model.pt` 6.0 MB, `reference_embeddings.npz` 4.1 MB, `metadata.json` 9.2 KB, read-only bind mount in Compose | VERIFIED |
| Checksums | Match recorded Day 7 SHA-256 values for all three files | VERIFIED |
| Rejection rule | kNN cosine on training embeddings; threshold 0.745773; 1,981 reference images; known rejection rate 2.83%, unknown rejection 84.9% on ETID unknown set per metadata | VERIFIED from metadata/docs |
| Runtime dependencies | Python 3.11, PyTorch 2.5.1 CPU, torchvision 0.20.1, FastAPI 0.115.6, Pillow, NumPy; root filesystem read-only; non-root uid 10001 | VERIFIED |
| Resource requirement | Compose limit 1 CPU / 1 GB RAM; model files on CPU; health check `/health`; 8 s backend read timeout; UI classify timeout 25 s | VERIFIED |
| Health endpoint contract | `/health` returns `modelLoaded`, model name/version and supported classes; `/version` includes rejection details; no docs UI (`docs_url=None`) | VERIFIED in code |
| Backend integration | `HttpLotImageInference` reads the stored image on the server, sends multipart over HTTP/1.1, validates codes/confidence/version, stores only server predictions; failures/timeouts never block lot creation | VERIFIED in code |
| Human authority | Prediction rows are immutable history; collector confirms or corrects; no auto-confirmation | VERIFIED in code |
| Current live inference health | Not checked now (Docker stopped); Day 7 recorded `modelLoaded=true`, `modelVersion=etid-v1` | BLOCKED |
| Public inference endpoint security | FastAPI `/health`, `/version` and `/v1/predict` have no authentication, rate limit or origin restriction; Compose relies on internal network only | BLOCKED if exposed directly |
| Cloud storage compatibility | `HttpLotImageInference` resolves `properties.storage.directory` and reads a local path; moving images to object storage requires passing bytes or a fetch path | INCOMPLETE |
| Free hosting options | Render Free 512 MB / 0.1 CPU and spin-down is too small; Hugging Face Docker Spaces require a paid plan per current docs; Google Cloud Run free tier exists but cold starts and min-instance costs apply; Oracle Always Free VM has enough memory if capacity is available | BLOCKED / HUMAN ACTION REQUIRED |
| AI field validation | 0 field photos; acceptance criteria proposed only; no field accuracy result | HUMAN ACTION REQUIRED |
| AI commercial licensing / weight distribution | Licensing review is open; no commercial clearance; weights/reference embeddings must not be published or shipped public | HUMAN ACTION REQUIRED / BLOCKED for public distribution |
| Preserve model | No model, weight, threshold or inference code changed in this phase | VERIFIED |

Key deployment rule: the model must stay internal behind the backend. Do not publish a public AI URL or a public container image containing the weights until licensing is cleared. If a separate hosted AI service is used, add service-to-service authentication or private networking, and raise/align timeouts for cold starts only after testing and approval.

---

## 10. Image storage readiness

| Finding | Evidence | Status |
| --- | --- | --- |
| Current storage location | Backend `STORAGE_DIR=/app/uploads`; Docker named volume `uploads`; local development uses `./uploads` | VERIFIED |
| Survival across container recreation | Named volume keeps files when containers are recreated on the same host; volume backup is separate from DB backup | VERIFIED |
| Survival across hosting platforms | Render Free has ephemeral filesystem and no persistent disk; Vercel is static only; cloud files would be lost on Render restart/redeploy | BLOCKED |
| Filesystem coupling | `LocalFileStorageService.storeImage` writes local disk; `MediaController` returns `FileSystemResource`; `MediaService.deleteFile` uses `Files.deleteIfExists`; `HttpLotImageInference` reads local path; retention uses local delete | VERIFIED |
| Database reference format | `media_record.storage_path` and lot/item `photo_path` store relative paths like `lots/YYYY/MM/<random>.jpg`; uniqueness and ownership enforced | VERIFIED |
| Image serving and protection | No public `/uploads` route; `/api/media` requires an HMAC-signed URL bound to path + lot + expiry or path + uploader + expiry; preview URL is refused after attachment; deleted records return 404 | VERIFIED in code |
| Upload validation | JPEG/PNG only; MIME must match magic bytes; decoded with ImageIO; re-encoded to strip EXIF/GPS; max 5 MB, 40 MP, 8000 px; per-account quota 500 MB; upload rate 20/min | VERIFIED in code |
| Minor UI mismatch | `PhotoUpload` file picker accepts `image/webp`, but backend rejects WebP; user sees an upload error | OPTIONAL fix |
| Cloud object storage integration | Not implemented; `StorageService` is a partial abstraction and direct filesystem reads/writes must be refactored | INCOMPLETE |
| Existing image data size | 43 regular files in the verified uploads archive; archive 59 MB compressed | VERIFIED |
| Free storage allowance | Supabase Free 1 GB (50 MB max file) or Cloudflare R2 10 GB-month free with 1M writes / 10M reads; both have account/billing requirements and separate limits | VERIFIED from provider docs |
| Duplicate/reference preservation on migration | Relative path format can remain the same if objects are stored under the same key; media URL signing can stay path-based; a migration must copy all files, verify checksums/counts, and preserve `media_record` rows | IMPLEMENTED BUT NOT VERIFIED |
| Existing uploads changed in this phase | None | VERIFIED |

Cloud storage path. To move images without breaking existing references:

1. Add a `StorageService` implementation for the chosen object store (for example S3-compatible R2 or Supabase Storage) that stores, reads, deletes and checks existence using the existing relative key.
2. Change `MediaController` to stream bytes from storage; change `MediaService` deletion and `HttpLotImageInference` to use storage bytes; update retention operations.
3. Copy the existing 43 files into the bucket under their existing relative keys, verify checksums and DB references, then switch the backend.
4. Keep the existing `/api/media` signed URL contract so the frontend and database paths do not change.
5. Use a private bucket. Do not make uploaded photos public.

Account quota warning: the per-account upload quota is 500 MB. A 1 GB Supabase Storage bucket could be filled by two accounts, and a free bucket has limited egress. Lower the quota or use lifecycle controls before public registration opens.

---

## 11. PWA and offline readiness

| Finding | Evidence | Status |
| --- | --- | --- |
| PWA implementation | `vite-plugin-pwa` generates manifest and service worker; `registerType: autoUpdate`; app shell precached; SPA navigation fallback excludes `/api` and `/uploads` | VERIFIED |
| Manifest and icons | Name/short name/theme/background/display/start URL/scope; SVG any + maskable icons | VERIFIED |
| HTTPS requirement | Public PWA installation and service worker require HTTPS; localhost is treated as secure for development; Vercel and VM gateway provide HTTPS | VERIFIED |
| Offline queue storage | Dexie IndexedDB database `circularchain`, table `pendingLots`, includes `photoBlob` when photo was not uploaded online | VERIFIED |
| Offline lot creation | When offline, NewLot stores material, weight, location, notes and photo blob locally; My Lots shows local status | VERIFIED in code |
| Sync flow | On reconnect or manual retry, sync uploads photo first, saves returned path in IndexedDB, then calls `POST /api/lots/sync`; only server-confirmed synced lots are removed | VERIFIED |
| Duplicate prevention | Client generates `crypto.randomUUID()`; `lot.client_uuid` unique in PostgreSQL; sync returns existing lot for retry; sync runs one at a time per tab | VERIFIED |
| Retry/failure handling | Failed attempts show error and retry; exponential backoff; after 5 attempts status becomes `DEAD` with manual `Retry now`; photo kept throughout | VERIFIED |
| Session expiry | Failed refresh clears tokens and cached user but never deletes IndexedDB queued lots; sync throws `SyncAuthError` and keeps queue | VERIFIED in code; Day 7 Playwright expired-token tests recorded |
| Offline photos | Photo `File` is stored in IndexedDB when offline; it is uploaded before lot sync on retry | VERIFIED in code; online sync not tested |
| Offline lot matching | A lot created without coordinates can sync, but matching asks for a location first; matching and price checks require connectivity | VERIFIED |
| Cross-origin deployed sync | If API is on a different origin, the sync request needs correct `VITE_API_BASE_URL`, CORS, CSP, and session handling; this path is untested | INCOMPLETE |
| Browser storage eviction | No `navigator.storage.persist()` request was found; browsers may evict IndexedDB under storage pressure | OPTIONAL improvement |
| Existing IndexedDB data changed in this phase | None | VERIFIED |

---

## 12. Security risks and blockers

| # | Risk / blocker | Evidence | Status / action |
| --- | --- | --- | --- |
| 1 | Public host could accidentally use local demo profile or seed demo accounts | Local `.env` is `demo` + `SEED_ENABLED=true`; prod Compose defaults are safe | BLOCKED until production env is checked; never deploy local `.env` |
| 2 | No production secrets exist yet for a public host | Local secrets were not printed; public deployment needs new DB/JWT secrets | HUMAN ACTION REQUIRED |
| 3 | Public AI endpoint would be unauthenticated | FastAPI has no auth; Compose only isolates it on internal network | BLOCKED; keep internal or add service auth/private network |
| 4 | AI weights/embeddings have no commercial or distribution clearance | `ai/docs/LICENCE-REVIEW.md` verdict open; no weight publication approved | HUMAN ACTION REQUIRED / BLOCKED for public registry or public Space |
| 5 | Render Free is undersized and cold-starts | 0.1 CPU / 512 MB, 15 min idle spin-down, ~1 min wake; Compose limits 768 MB/1 GB | BLOCKED for reliable public backend |
| 6 | Supabase Free pauses and has no backups | Free pause after 7 days low activity; no automatic backups; 500 MB DB / 1 GB storage | BLOCKED for always-available launch; acceptable only for pilot |
| 7 | Split Vercel/Render hosting breaks relative media URLs and CSP | `MediaUrlService.sign` returns `/api/media?...`; `photoUrl` leaves it relative; CSP is `'self'` in nginx only | INCOMPLETE; fix media base / use same-origin proxy / configure headers |
| 8 | Render Free has ephemeral disk; local uploads do not survive | `uploads` named volume only works on local/VM host; no object storage implementation | BLOCKED; implement object storage before public use |
| 9 | Tokens live in localStorage; XSS protection depends on headers | `api.js`, `AuthContext.jsx`; CSP exists only in Docker nginx config | INCOMPLETE; add CSP/security headers on Vercel and dependency hygiene |
| 10 | In-memory rate limiting per backend instance | `RateLimitFilter.java` comment and code; per-account lockout is DB-backed | INCOMPLETE for multi-instance; use one instance or shared limiter/edge limits |
| 11 | Open public registration can be abused to fill free DB/storage | Registration 5/min per IP; upload quota 500 MB/account; no OTP/CAPTCHA | INCOMPLETE; add edge limits, lower quotas, monitor; optional OTP/CAPTCHA |
| 12 | Recycler authorization number is unverified free text; only admin approval gates matching | `RegisterRecyclerRequest.authorizationNo`, `AdminService.approve` | HUMAN ACTION REQUIRED; admin must verify documents |
| 13 | Demo lockout can be used for denial of service on a known phone | 5 wrong PINs locks 15 minutes | OPTIONAL / monitor |
| 14 | Existing single-VM prod TLS stack is untested | `docs/DEPLOYMENT.md` says files syntax-checked, stack not started, no certificate issued | IMPLEMENTED BUT NOT VERIFIED; test on target host |
| 15 | No off-host backup or schedule | Local backups exist and checksums pass; no remote copy | HUMAN ACTION REQUIRED |
| 16 | Privacy notice and Tamil copy are not legally/natively reviewed | `docs/PRIVACY.md` draft; `docs/redesign/TAMIL_REVIEW.md` pending | HUMAN ACTION REQUIRED |
| 17 | AI has no field accuracy evidence | 0 field photos; only ETID test results | HUMAN ACTION REQUIRED; do not claim field accuracy |
| 18 | Unsupported WebP picker mismatch | Frontend accepts `image/webp`; backend rejects WebP | OPTIONAL fix |

No credentials, passwords, JWT secrets or API keys are recorded in this report.

---

## 13. Free hosting compatibility assessment

Limits below were checked against provider documentation on 20 December 2026. Free tiers change; confirm in the provider dashboard before creating accounts.

| Service / plan | Relevant current limits | Fit for CircularChain | Status |
| --- | --- | --- | --- |
| Vercel Hobby (frontend static) | Free; 100 GB Fast Data Transfer; 1M CDN requests; non-commercial/personal use only; functions 4 CPU-hrs, 360 GB-hrs, 1M invocations if used; 100 GB Fast Data Transfer overage pauses feature | Good fit for static Vite/PWA build if the project remains non-commercial. Vercel is not needed for the API; SPA rewrite, headers and API/media origin must be configured. | IMPLEMENTED BUT NOT VERIFIED |
| Render Free web service (backend) | 0.1 CPU, 512 MB RAM; spins down after 15 minutes, ~1 minute wake; ephemeral disk; no persistent disk; 750 instance hours/month; may restart at any time; service-initiated traffic threshold; no private network receive | Not suitable for reliable Spring Boot with 768 MB–1 GB intended limit, image processing and external DB/storage. Cold starts and OOM risk. Free Postgres also expires after 30 days and has no backups. | BLOCKED |
| Render paid web service | Example plans: 0.5 CPU/512 MB or 1 CPU/2 GB; persistent disks only on paid service; no spin-down on paid plans | Viable small deployment if budget is allowed. Need 2 GB or verify 512 MB carefully; AI should not share 512 MB. Price and terms must be confirmed. | OPTIONAL / HUMAN ACTION REQUIRED (budget) |
| Supabase Free (PostgreSQL + Storage) | 500 MB DB, shared CPU/500 MB RAM, 5 GB egress, 1 GB storage, 50 MB max file, 2 active projects, pauses after 7 days low activity, no automatic backups/PITR | Database fits current small data; not reliable for always-on public access unless upgraded. Storage needs application integration and 1 GB is tight. Use session pooler 5432 + `sslmode=require`; test Flyway on IPv4 path. | BLOCKED for dependable public; pilot possible |
| Supabase Pro | From $25/month; 8 GB disk per project, 100 GB storage, daily backups 7 days, projects not paused; session/direct connection limits depend on compute | Recommended before real public users if staying on Supabase. Still needs off-host backup copy if required by policy. | OPTIONAL / HUMAN ACTION REQUIRED (budget) |
| Cloudflare R2 Free | 10 GB-month storage, 1M Class A writes, 10M Class B reads, free egress; account with R2 subscription/checkout required | Good fit for private object storage at current 59 MB archive. Requires code integration and migration. | INCOMPLETE (integration needed) |
| Google Cloud Run Free Tier | Request-based free tier: 2M requests, 360,000 GiB-seconds memory, 180,000 vCPU-seconds, 1 GB North America egress per month; billing account required; cold starts when scaled to zero; min instances cost money | Could host backend or FastAPI with 1–2 GiB memory, but Spring Boot and PyTorch cold starts; backend AI 8 s timeout; public AI service needs auth; billing overage risk. Not zero-setup. | IMPLEMENTED BUT NOT VERIFIED (requires deployment work) |
| Hugging Face Spaces | CPU Basic 2 vCPU/16 GB, 50 GB ephemeral disk; current docs state Docker/Gradio compute Spaces require a paid plan (ZeroGPU exception for up to 2 Gradio Spaces); public Spaces expose files | Not recommended here: Docker compute needs paid plan, public exposure conflicts with weight-distribution rule, and AI image would be downloadable/public. | BLOCKED |
| Oracle Cloud Always Free VM | As of Dec 2026: Ampere A1 2 OCPU/12 GB total (1,500 OCPU-hrs + 9,000 GB-hrs per month), 200 GB block storage, 10 TB outbound; card/phone verification; home-region only; capacity can be unavailable; idle-resource reclaim risk; two AMD micro VMs also available | Strong fit for always-on backend + inference on one private Docker host, avoiding cold starts and 512 MB limits. Requires Linux/TLS operations and card; not guaranteed capacity. Best free-compute option for a full stack if available. | OPTIONAL / HUMAN ACTION REQUIRED (account/capacity) |
| Low-cost VPS (e.g. 2 GB+ RAM) | Paid; Docker Compose can run the existing `docker-compose.prod.yml` and AI profile | Simplest reliable fallback if free capacity is unavailable. Still needs domain, TLS, backups and hardening. | OPTIONAL / HUMAN ACTION REQUIRED (budget) |

Main conclusion: **the complete application cannot be run reliably on the specific free combination of Vercel + Render Free + Supabase Free + free AI hosting.** The static frontend fits Vercel; the database fits Supabase Free only for a small pilot; the backend and AI need more memory/always-on behaviour; images need object storage; and AI licensing prevents public weight distribution.

---

## 14. Recommended deployment architecture

### 14.1 Recommended free-first public pilot

Use this only after the missing development and human approvals in sections 17–19 are complete.

```text
Browser (HTTPS)
   |
   v
Vercel Hobby static frontend (non-commercial) OR frontend on the same VM
   |
   |  /api/* via Vercel rewrite or same-origin gateway (preferred)
   v
TLS gateway -> Spring Boot backend (always-on VM, no public AI port)
                    |                  |
                    |                  +--> FastAPI inference (internal, private network)
                    |
                    +--> Supabase PostgreSQL (session pooler 5432, sslmode=require)
                    |
                    +--> Cloudflare R2 private bucket (signed app proxy /api/media)

Off-host backup: pg_dump + R2 copy + destination outside the app host
```

Recommended choices:

1. **Frontend:** Vercel Hobby for the static React/Vite/PWA build if the use is non-commercial. Configure SPA rewrite, security headers/CSP, `VITE_API_BASE_URL` or a Vercel `/api/*` rewrite. Alternatively serve the frontend from the same VM gateway to avoid cross-origin media issues entirely.
2. **Backend + AI compute:** one always-on Docker host. Prefer Oracle Cloud Always Free Ampere A1 (2 OCPU / 12 GB) if capacity is available; otherwise a low-cost 2 GB+ VPS or Render paid `1c-2g`. Run Spring Boot and FastAPI together on the internal Compose network. Do not expose FastAPI publicly. This removes Render Free's 512 MB limit, its 15-minute spin-down and its ephemeral disk, and keeps AI weights private.
3. **Database:** Supabase Free PostgreSQL for a small pilot, or Supabase Pro / self-managed Postgres on the VM before real public users. Use SSL and the session pooler (port 5432) for the IPv4 path; test Flyway V1–V11 on a scratch database.
4. **Images:** Cloudflare R2 Free (10 GB) or Supabase Storage (1 GB) behind the existing signed `/api/media` endpoint. Private bucket only. Refactor storage reads/deletes/AI reads before launch.
5. **Backups:** database dump plus object-storage inventory/backup copied off-host on a schedule. Test restore into a scratch database and a scratch bucket. Supabase Free has no automated backups.
6. **Domain/TLS:** use provider HTTPS for Vercel and either provider TLS or the existing nginx gateway + ACME certificates for the VM. Never expose database, backend or AI ports directly to the internet.

### 14.2 Strictly zero-cost best-effort fallback

Vercel Hobby + Render Free backend + Supabase Free + Cloud Run scale-to-zero AI is technically testable but **not recommended** for "anyone can use it" availability:

- Render Free can OOM or spin down; first requests take about a minute.
- Supabase Free pauses after low activity and has no backups.
- AI cold starts can exceed the backend's 8-second timeout; exposing it needs auth work; public weight hosting is not approved.
- Render Free's ephemeral disk loses local photos, so object storage is mandatory.

Mark this path **BLOCKED** for reliable online AI and public availability. It can be used only as an intermittent prototype after explicit approval.

### 14.3 Not recommended

- Do not deploy the local `.env` or demo profile to any public host.
- Do not make the FastAPI service public without authentication.
- Do not push an image containing `model.pt` or `reference_embeddings.npz` to a public registry.
- Do not use Render Free with local disk for photos.
- Do not rely on Supabase Free as the only copy of data.

No deployment was performed in this phase.

---

## 15. Database strategy recommendation

| Option | Pros | Cons | Recommendation / status |
| --- | --- | --- | --- |
| Supabase Free PostgreSQL | Fast setup; PostgreSQL-compatible; 500 MB fits current compressed dump (122 KB); session pooler IPv4 path; 2 projects for dev/prod separation | Pauses after 7 days low activity; no automated backups; shared CPU/500 MB RAM; connection limits; SSL/pooler configuration needed | Acceptable for a controlled pilot only; status INCOMPLETE pending scratch migration test |
| Supabase Pro | No pause; 8 GB disk; daily backups for 7 days; clearer production operation | From $25/month plus compute considerations; off-host copy still recommended | Recommended managed option before real public users; HUMAN ACTION REQUIRED (budget) |
| PostgreSQL on the same always-on VM | Keeps current Compose design; no third-party pause; no external DB egress; full control | You own backups, patching, TLS/network isolation and restore drills; single point of failure | Good fit if running Oracle Always Free / VPS; HUMAN ACTION REQUIRED (operations) |
| Render Free Postgres | Free 1 GB | Expires 30 days after creation; no backups; one per workspace; not suitable | Do not use |

Connection and migration plan:

1. Create a **separate** Supabase scratch project. Do not point the local application at a public production DB for tests.
2. Set `DB_URL` with `sslmode=require`; use the shared session pooler on 5432 for persistent Spring Boot on IPv4, or direct connection with IPv6/IPv4 add-on. Avoid transaction pooler 6543 for Hibernate/Flyway unless prepared statements and migration behaviour are proven.
3. Run the existing Flyway chain V1–V11 unchanged on the scratch DB. Do not edit applied migrations. Confirm Hibernate `validate` succeeds.
4. Restore the local backup dump into a scratch database, then run a row-count and relationship check. For production cutover, use a new backup and a controlled restore; never overwrite the live local database.
5. Repeat the Day 7 authorisation-aware backup and restore drill on the target DB and object store.
6. Keep `circularchain_test` tests isolated from production.

Database decision: **Supabase Pro or VM-hosted Postgres for reliable public use; Supabase Free only for a pilot while accepting pause and no-backup limits.** No database or record was changed in this phase.

---

## 16. Registration policy recommendation

| Role | Recommended public policy | Reason | Status |
| --- | --- | --- | --- |
| Collector | Keep public self-registration, but add edge rate limits and monitoring; require privacy consent; keep 6-digit PIN and lockout; consider phone OTP/CAPTCHA before broad launch; lower upload quota from 500 MB for free-tier storage | Open registration is required for the product goal, but anonymous signup can fill a 500 MB DB / 1 GB bucket and PIN login is the only identity check | HUMAN ACTION REQUIRED (policy approval); code supports current flow |
| Recycler | Keep public registration but require admin approval before matching; verify the authorization number manually; consider temporarily pausing self-registration at launch and onboarding known recyclers manually; keep `authorized=false` and `active=true` until approval | A pending recycler cannot receive lots, but fake entries can clutter admin queues and free-tier DB; authorization number is unverified text | HUMAN ACTION REQUIRED (policy); current approval gate is VERIFIED in code |
| Admin | No public registration ever. Create the first admin through a controlled server-side procedure; force a personal 6-digit PIN; keep admin count small; use unique credentials | Admin can adjust ledgers, approve recyclers and change prices | VERIFIED in code; production bootstrap HUMAN ACTION REQUIRED |
| Demo accounts | Never seed in production; set `SPRING_PROFILES_ACTIVE=prod`, `SEED_ENABLED=false`, and leave demo/admin PIN variables empty | Demo credentials and weak dev secret are only safe locally | VERIFIED config controls; must be checked at deploy time |

Additional launch controls:

- Add rate limiting at the hosting edge/CDN because the backend limiter is in memory per instance.
- Add a registration abuse response plan: monitor registrations, disable accounts, clean unattached uploads via retention.
- Do not rely on the 5/min registration limit alone for a public free host.
- Decide whether collector accounts need phone verification; no SMS provider exists today.
- Do not allow profile fields to contain extra personal data beyond what the privacy notice explains.

---

## 17. Missing development work

### 17.1 Essential for a public deployment

| Item | Why it is required | Current state | Status |
| --- | --- | --- | --- |
| Frontend hosting configuration | SPA routes, security headers/CSP, environment variable, PWA on public HTTPS | No Vercel/static-host configuration in repository | INCOMPLETE |
| Media URL strategy for separate origins | Relative `/api/media?...` URLs break on a separate frontend origin | Needs same-origin proxy or frontend media-base change | INCOMPLETE |
| Object storage implementation | Render Free ephemeral disk; cloud persistence; private storage | Only local storage exists | INCOMPLETE |
| Storage migration of 43 existing images | Preserve existing references and verify files | Not started for cloud | INCOMPLETE |
| Cloud database setup and Flyway test | Supabase SSL/session pooler and schema compatibility | Not tested on target | INCOMPLETE |
| Always-on backend and AI host | Memory, cold start, private AI network, backups | Not provisioned | BLOCKED / HUMAN ACTION REQUIRED (accounts, approval) |
| AI service authentication/private networking | Prevent public abuse and weight exposure | No auth in FastAPI | INCOMPLETE |
| AI input from object storage | Local path read in `HttpLotImageInference` | Not implemented | INCOMPLETE |
| Cloud backup and off-host schedule | Supabase Free has no backups; local script uses Docker container | No off-host schedule | HUMAN ACTION REQUIRED |
| Production admin bootstrap | No admin registration endpoint; needs documented controlled creation | Runbook text exists; not executed | HUMAN ACTION REQUIRED |
| Online E2E tests | Public registration, login, refresh/logout, upload, AI, offline sync, admin, CORS, lockout | Local tests only; public origin untested | INCOMPLETE |
| Public security verification | Check exposed ports, headers, rate limits, admin access, sensitive responses | Not performed on public host | INCOMPLETE |
| Domain, DNS, TLS and redirects | HTTPS, HSTS, certificate renewal | Local prod runbook untested | INCOMPLETE |

### 17.2 Optional production improvements (not essential for a small demo)

| Item | Reason | Status |
| --- | --- | --- |
| Phone OTP / CAPTCHA | Reduce fake accounts and abuse | OPTIONAL |
| Admin MFA or hardware-backed admin access | Stronger admin protection | OPTIONAL |
| Shared rate-limit store | Multiple backend instances would bypass in-memory counters | OPTIONAL |
| External log/metric/alert stack | Faster incident detection | OPTIONAL |
| Staging environment separate from public | Safer release testing | OPTIONAL |
| Stored evidence for recycler authorization documents | Better approval quality | OPTIONAL |
| Persistent IndexedDB storage request | Reduce browser eviction risk | OPTIONAL |
| WebP support or removal from picker | Remove confusing UI/backend mismatch | OPTIONAL |
| Automated dependency scanning and patching | Supply-chain hygiene | OPTIONAL |

### 17.3 Human, legal and external tasks

| Item | Current state | Status |
| --- | --- | --- |
| Off-host backup destination and schedule | Local backups only; no remote copy | HUMAN ACTION REQUIRED |
| Native Tamil review | 810 strings per Day 7; machine-assisted; no native expert sign-off | HUMAN ACTION REQUIRED |
| AI field validation | 0 photos; protocol and script exist; acceptance criteria proposed only | HUMAN ACTION REQUIRED |
| AI commercial licensing and weight distribution | Review open; no commercial clearance | HUMAN ACTION REQUIRED / BLOCKED |
| Privacy notice legal review | Draft corrected in Day 7; no qualified legal sign-off | HUMAN ACTION REQUIRED |
| Ledger adjustment rule | Currently allowed when lot has selected recycler; completed-only restriction is an open product decision | HUMAN ACTION REQUIRED |
| Final human demo rehearsal | Local demo exists; not rehearsed in this phase | HUMAN ACTION REQUIRED |

---

## 18. Required human and legal work

1. **Off-host backup owner:** choose an authorised destination outside the app host; define schedule, retention, encryption and access; copy DB dump and uploads archive; test a restore there. Do not claim backup readiness until restored.
2. **Native Tamil reviewer:** review all 810 strings, starting with safety copy, errors, privacy notice and technical terms in `docs/redesign/TAMIL_REVIEW.md`; record approval or corrections.
3. **Field validation owner:** collect about 150 consented field photos with consent references; pre-register acceptance criteria; do not train on field photos; run `ai/training/evaluate_field.py`; publish version/checksums/threshold with results. No field accuracy exists today.
4. **Legal/licensing reviewer:** resolve ETID source-image rights, third-party caveat, attribution, weight and reference-embedding distribution, ImageNet/torchvision position and commercial use. Keep weights private until written approval.
5. **Privacy/legal reviewer:** review `docs/PRIVACY.md` and the public privacy notice for the intended public deployment, including offline IndexedDB storage, retention, backups, erasure limits and financial-ledger retention.
6. **Product owner:** decide the ledger adjustment rule (selected-recycler vs completed-only). No change was made.
7. **Hosting/account owner:** decide free-only vs small budget; create accounts, domain/DNS, billing/verification if needed for Oracle/Vercel/Cloudflare/Supabase/Google; confirm Vercel non-commercial use.
8. **Project owner:** approve the registration policy, upload quota reduction, production admin bootstrap method and any code/config changes needed for cloud deployment.

---

## 19. Ordered implementation roadmap

| Phase | Work | Exit criteria | Status |
| --- | --- | --- | --- |
| 0. Freeze and approve (now) | Approve architecture, budget, provider accounts, registration policy, storage provider and code-change scope | Written decision; local demo untouched | HUMAN ACTION REQUIRED |
| 1. Protect and baseline | Start local Docker only when approved; confirm all containers healthy; take a fresh backup; verify checksums; confirm local demo rehearsal | Fresh backup + local demo check recorded | BLOCKED now by Docker stopped; not started by rule |
| 2. Prepare staging infrastructure | Create scratch Supabase project, R2/Supabase bucket, backend/AI host, domain; configure separate production secrets | Staging endpoints exist; no demo data in production | INCOMPLETE |
| 3. Implement approved changes | Frontend deploy config/rewrites/headers; media URL strategy; object storage adapter and read/delete/AI bytes; cloud DB SSL/pooler; AI private auth; lower quota if approved | Build passes; tests added/updated; no applied migration edits | INCOMPLETE (not started) |
| 4. Migrate and validate data | Copy DB dump and 43 images to staging; run Flyway V1–V11; verify counts/checksums; run restore drill | Restored counts/files match; isolated tests pass | INCOMPLETE |
| 5. Deploy staging end-to-end | Deploy frontend, backend, AI private service, DB and bucket; configure HTTPS/domain | Health checks pass; online registration/login/upload/AI/offline sync/admin/lockout/CORS pass | INCOMPLETE |
| 6. Security and operations | Public access checks, headers, ports, rate limits, admin bootstrap, backup schedule/off-host copy, monitoring | Security checklist passes; backup restore on target passes | INCOMPLETE |
| 7. Human/legal gates | Tamil sign-off, field validation, AI licensing, privacy legal review, ledger rule, demo rehearsal | Written approvals recorded | HUMAN ACTION REQUIRED |
| 8. Public launch | Final production config review; deploy; monitor; keep local demo separate | Approval to launch; rollback and backup plan ready | BLOCKED until prior gates close |

No phase after 0 was started in this inspection.

---

## 20. Estimated effort and risks

These are planning estimates, not measured results.

| Workstream | Effort estimate | Main risks |
| --- | --- | --- |
| Frontend deploy config, media URL/CSP strategy, object storage UI adjustments | 1–2 working days | Hidden cross-origin media/auth issues; Vercel rewrite behavior; PWA caching across origins |
| Backend object storage refactor, AI bytes input, cloud DB/SSL/pooler, prod admin bootstrap | 2–4 working days | Storage adapter touches upload, read, delete and AI; Flyway/Hibernate pooler behavior; regression in signed media access |
| AI private hosting and timeout/warm-up work | 1–2 working days (excluding licensing) | Weights privacy/distribution; cold-start timeout; memory; service auth |
| Staging infrastructure, domain, TLS, data/image migration, restore drill | 2–3 working days | Provider capacity (Oracle), SSL/pooler mistakes, missed object keys/checksums |
| Online E2E and public security verification | 2–3 working days | Rate limits, lockout, CORS, admin protection, uploads and offline sync on real host |
| Backup scheduling and off-host restore test | 1–2 working days | No automated Supabase backups; secrets handling; restore verification |
| Native Tamil review | 2–4 days of reviewer time | Safety/error wording; 810 strings; UI fit in Tamil |
| Field-photo validation | 1–2 weeks elapsed (collection + review + evaluation) | Consent, 150 photos, device/lighting variety, field results may fail criteria |
| AI licensing and privacy legal review | 1–4 weeks external, uncertain | Dataset provenance, weight distribution, commercial terms, no guaranteed approval |
| Ledger rule decision and demo rehearsal | 0.5–1 day | Product ambiguity; presentation environment readiness |

Realistic total:

- **Technical public pilot (if providers cooperate and no legal blocker for AI):** about **8–14 working days** for one developer.
- **With external review and field validation:** likely **3–6 weeks** before a confident public launch.
- **Zero-cost strict free architecture:** time estimate is not reliable because Render Free memory/cold start, Supabase pause and free AI hosting constraints may require redesign or paid capacity.

Top risks, in order:

1. Public AI cannot be hosted legally or reliably on free tiers without changing the deployment and obtaining licensing clearance.
2. Free backend/DB tiers can sleep, pause, restart or run out of memory, breaking the "anyone can use it" requirement.
3. Object storage refactor can accidentally break existing signed media references if paths or reads are not preserved.
4. Split Vercel/Render origin can silently break photos and offline sync unless media URLs and CSP are handled.
5. Free-tier abuse through open registration and large 500 MB per-account upload quota.
6. Losing data because Supabase Free has no automated backups and off-host backups are not in place.
7. Accidentally enabling demo profile/demo accounts or dev secrets in production.

---

## 21. Exact commands required to run the existing local demo

Prerequisite: start Docker Desktop and wait until the Docker daemon is running. It was **not** running during this inspection, so these commands were not executed today.

Check Compose and start the full demo:

```bash
docker compose --profile ai config --quiet
docker compose --profile ai up --build -d
```

Check containers and services:

```bash
docker compose --profile ai ps
curl -fsS http://localhost:8081/api/health
```

Expected health response:

```json
{"status":"UP","service":"circularchain","database":"UP"}
```

Check the AI service health from inside the internal network:

```bash
docker compose --profile ai exec -T inference python -c "import urllib.request; print(urllib.request.urlopen('http://127.0.0.1:8090/health').read().decode())"
```

Expected fields: `modelLoaded=true`, `modelVersion=etid-v1`, classes `BATTERY`, `CABLE`, `PCB`.

Open the local app:

```text
http://localhost:8081
```

For the college demonstration, use the demo accounts and 10–12 minute script in `docs/DEMO-CHECKLIST.md`. Demo credentials are not repeated in this report. They are valid only with the local demo profile and seeded data.

Safe stop and container removal:

```bash
# Stop containers, keep all data
docker compose --profile ai stop

# Remove containers, keep named volumes dbdata and uploads
docker compose --profile ai down
```

**Never run `docker compose down -v`, `docker compose --profile ai down -v`, or any command that deletes the `dbdata` or `uploads` volume.** Do not run backend tests against the live `circularchain` database; tests use a separate test database. Do not run `scripts/backup.sh` over existing backups without reviewing disk space and retention.

Local URLs and ports after startup:

- App: <http://localhost:8081>
- Health: <http://localhost:8081/api/health>
- PostgreSQL: `127.0.0.1:5433` (loopback only)
- Backend and inference: internal Docker network only, no host port.

---

## Appendix A — Provider references checked (20 December 2026)

- Render free limits: <https://render.com/docs/free>
- Render compute plans: <https://render.com/docs/compute-plans>
- Supabase pricing and free limits: <https://supabase.com/pricing>
- Supabase free project pausing: <https://supabase.com/docs/guides/platform/free-project-pausing>
- Supabase Spring Boot / pooler guidance: <https://supabase.com/docs/guides/getting-started/quickstarts/spring-boot>
- Supabase connection methods: <https://supabase.com/docs/guides/database/connecting-to-postgres>
- Vercel Hobby plan: <https://vercel.com/docs/plans/hobby>
- Vercel terms (Hobby non-commercial use): <https://vercel.com/terms>
- Cloudflare R2 pricing: <https://developers.cloudflare.com/r2/pricing/>
- Google Cloud Free Tier (Cloud Run limits): <https://docs.cloud.google.com/free/docs/free-cloud-features>
- Hugging Face Spaces overview: <https://huggingface.co/docs/hub/en/spaces-overview>
- Oracle Cloud Always Free: <https://docs.oracle.com/en-us/iaas/Content/FreeTier/freetier_topic-Always_Free_Resources.htm>

Repository evidence: `docker-compose.yml`, `docker-compose.prod.yml`, `docs/DEPLOYMENT.md`, `docs/FINAL-VERIFICATION-REPORT.md`, `docs/DEMO-CHECKLIST.md`, `docs/BACKUP.md`, `docs/PRIVACY.md`, `ai/docs/LICENCE-REVIEW.md`, `ai/docs/FIELD-VALIDATION.md`, `ai/inference-service/models/metadata.json`, and the backend/frontend source files named in each section.
