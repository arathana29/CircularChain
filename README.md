# CircularChain — Intelligent Informal Recycling Network

A collector-first recycling platform that helps informal scrap collectors in India find
authorised recyclers, judge whether a price offer is fair, hand material over with a
verifiable record, and keep a permanent earnings ledger.

Built for Smart India Hackathon problem statement **SIH26229** as a final-year project.

> **Current status:** complete website implementation pass done. Storage is now behind a
> full `StorageService` abstraction, split-origin media URLs and static-host config are
> prepared, and the demo guide has a 9-step sequence. Frontend 44 unit tests and build pass;
> backend compiles and 39 non-database unit tests pass; Compose config is valid. Day 7
> recorded results: backend 114, frontend 41, Playwright 25, Python 12 passed. Local English
> demo: **PASS with conditions** (Day 7). Production readiness, native Tamil review, AI field
> validation, AI commercial licensing, legal review, off-host backup and the ledger
> adjustment rule remain open. See
> [docs/COMPLETE-WEBSITE-VERIFICATION.md](docs/COMPLETE-WEBSITE-VERIFICATION.md) and
> [docs/FINAL-VERIFICATION-REPORT.md](docs/FINAL-VERIFICATION-REPORT.md).

---

## What the app does

| Role | Main abilities |
| --- | --- |
| **Collector** (kabadiwala) | Register with phone + PIN, create lots with a photo, get an AI material suggestion, confirm or correct the material, edit an eligible lot and see edit history, check rule-based price ranges, compare recyclers by estimated **net** earnings, select or cancel a recycler, confirm handover, confirm payment receipt, see earnings and ledger, read battery safety guidance aloud, and create lots **offline** for later sync |
| **Recycler** | See assigned incoming lots, search, filter and sort them, make an offer, accept or reject a lot, submit the actual received weight and final price, record a payment, see own payment/transaction history, and manage accepted materials and buying prices |
| **Admin** | See platform statistics, approve or reject recycler registrations, activate/deactivate accounts, manage materials and market prices, review transactions and disputes, add ledger adjustments, and view the audit log |

The UI supports **English and Tamil** through `react-i18next`.

---

## Technology stack

**Backend** — Java 21, Spring Boot 3.3.5, Maven, Spring Web, Spring Data JPA, Spring Security,
JJWT, BCrypt, PostgreSQL, Flyway, Bean Validation, JUnit 5.

**Frontend** — React 18, Vite 5, React Router 6, Axios, lucide-react, react-i18next,
Recharts, vite-plugin-pwa, Dexie (IndexedDB), Playwright and Vitest for tests.

**AI service** — Python 3.11, FastAPI, PyTorch CPU, MobileNetV3 Small (`etid-v1`), optional
Docker Compose `ai` profile.

**Operations** — Docker Compose, nginx, local file storage behind signed media URLs.

---

## Architecture and service responsibilities

```
Browser (React SPA, PWA)
        |
        v
frontend (nginx, port 8081) ---- /api ----> backend (Spring Boot, port 8080)
                                               |            |
                                               |            +--> inference (FastAPI, port 8090, optional ai profile)
                                               v
                                        db (PostgreSQL 16)
                                               |
                                        volumes: dbdata, uploads
```

- **frontend** serves the production React build and proxies `/api` to the backend. It does not
  expose `/uploads`.
- **backend** owns authentication, roles, business rules, Flyway migration checks, ledger,
  audit, matching, handover and price logic.
- **db** stores all accounts, lots, handovers, ledger entries, prices, media records and audit
  events in the named volume `dbdata`.
- **inference** is optional. It receives one image at a time from the backend, has no database
  access and no published port. It runs only with the `ai` profile.
- **uploads** is a named volume mounted at `/app/uploads`. Photos are private and returned
  through short-lived signed `/api/media` URLs.

---

## Prerequisites

- Docker Desktop with Docker Compose v2.
- A browser (Chrome is used for the Playwright suite).
- Optional local development tools: Java 21, Maven, Node.js 20+, Python 3.11.
- For the AI profile: the model files must exist in `ai/inference-service/models/`
  (`model.pt`, `metadata.json`, `reference_embeddings.npz`).

---

## Environment configuration

Copy the template and set your own values:

```bash
cp .env.example .env
```

Required values in `.env`:

- `DB_PASSWORD` — database password.
- `JWT_SECRET` — at least 32 characters. Startup refuses a missing or short value.

Common local/demo settings:

- `SPRING_PROFILES_ACTIVE=demo` and `SEED_ENABLED=true` — load demo data and demo accounts.
  Use this only for local development/demos. Production defaults to `prod` with no seeding.
- `AI_ENABLED=true`, `AI_MODEL_NAME=mobilenet_v3_small`, `AI_MODEL_VERSION=etid-v1` — enable
  AI material suggestions.
- `FRONTEND_PORT=8081` — host port for the app.

Never commit a real `.env` file. See `.env.example` for the complete list of supported
variables.

---

## Start the entire application

```bash
docker compose --profile ai up --build -d
```

Then open:

- App: <http://localhost:8081>
- Health: <http://localhost:8081/api/health>

The health response should report `"status":"UP"` and `"database":"UP"`.

### AI profile

The `ai` profile is required for AI-powered material suggestions. It starts the
`circularchain-inference` service. The backend must also have `AI_ENABLED=true` to call it.
Without the AI profile or with `AI_ENABLED=false`, the app still works: lot creation and
matching do not depend on AI, and the UI asks the collector to choose the material.

Verify the inference service:

```bash
docker compose --profile ai ps
docker exec circularchain-inference python -c "import urllib.request; print(urllib.request.urlopen('http://127.0.0.1:8090/health').read().decode())"
```

The model requires the files in `ai/inference-service/models/`. The model and threshold are
locked for this project.

---

## Stop the application safely

```bash
docker compose --profile ai stop
```

To remove containers but keep the database and uploads volumes:

```bash
docker compose --profile ai down
```

**Never run `docker compose down -v`.** It deletes the `dbdata` and `uploads` volumes and all
demo data and photos.

---

## Demo accounts

These accounts are for local demo use only. They exist only when the demo profile and seeding
are enabled.

| Role | Phone | PIN |
| --- | --- | --- |
| Collector (presentation account) | `9000000001` | `112233` |
| Collector (seeded account) | `9876543210` | `123456` |
| Recycler (primary) | `9876500001` | `123456` |
| Recycler (second) | `9876500002` | `123456` |
| Recycler (partial data) | `9876500003` | `123456` |
| Admin | `9000000000` | `432100` |

Demo passwords and all PINs use the demo configuration only. Demo logins appear in the UI
only in a development build with `VITE_SHOW_DEMO_LOGINS=true`.

---

## Database and Flyway

- PostgreSQL 16 runs in the `db` service. The host port is bound to loopback
  `127.0.0.1:5433`.
- Flyway runs automatically on backend startup and applies migrations `V1`–`V11`.
- **Never edit already-applied migrations V1–V11.** Any future schema change must be a new
  additive migration.
- The database volume is `dbdata`. Do not delete or reset it during normal demos.
- Backup and restore instructions are in [docs/BACKUP.md](docs/BACKUP.md).

Quick backup:

```bash
./scripts/backup.sh
```

The script writes a compressed SQL dump, a checksum file and an uploads archive into
`backups/`. Always verify a restore into a separate scratch database or temporary container.
Never test a restore against the live database.

---

## English and Tamil support

- All UI text is keyed in `frontend/src/i18n/en.json` and `frontend/src/i18n/ta.json`.
- Both files currently have the same key count and matching interpolation placeholders.
- A language selector is available on public pages, registration, and authenticated layouts.
- **Native Tamil review is pending.** The Tamil text is machine-assisted and has not been
  reviewed by a native speaker. See [docs/redesign/TAMIL_REVIEW.md](docs/redesign/TAMIL_REVIEW.md)
  and [docs/DAY-6-REPORT.md](docs/DAY-6-REPORT.md) for the human-review list.

---

## Offline functionality

- A collector can create a lot while offline. It is stored in the browser's IndexedDB with a
  device-generated UUID and shown in **My lots** as **Saved on phone**.
- When the network returns, the app syncs the queue automatically or with **Retry now**.
- A failed sync stays in the queue with an error message. Retrying the same UUID is
  idempotent and does not create a duplicate lot.
- **Offline-created lots need a location before matching.** If no location was captured, the
  lot syncs but the matches screen asks the collector to add a location first.
- Live price checks and matching require connectivity.

---

## Testing commands

With the Docker stack running:

```bash
# Frontend unit tests (includes English/Tamil parity)
cd frontend
npm test
npm run build

# Playwright browser tests (needs the stack on http://localhost:8081 and Chrome)
npx playwright test

# Backend tests
cd ../backend
mvn test
# or against a disposable PostgreSQL 16 container:
USE_TESTCONTAINERS=true mvn test

# Python inference tests (inside the built inference image)
cd ..
docker run --rm \
  -v "$(pwd -W)/ai/inference-service/tests:/app/tests" \
  -v "$(pwd -W)/ai/inference-service/pytest.ini:/app/pytest.ini" \
  circularchain-inference python -m pytest -q

# Docker Compose validation
docker compose --profile ai config --quiet
```

Backend tests need a test database or Testcontainers. They must not run against the live
`circularchain` database.

---

## Known limitations

1. **AI suggestions are not authoritative.** The collector must confirm or correct the
   material. The model has not been externally validated using field-collected photographs.
   It currently supports only BATTERY, CABLE and PCB. It is not production ready.
2. **Payments are records and receipts, not bank transfers.** CircularChain does not move
   money or verify a bank transfer.
3. **Native Tamil review is pending.** Machine-assisted translations need a native speaker,
   especially for safety copy, errors and technical terms.
4. **Offline lots require location before matching.** Distance and transport estimates need
   coordinates.
5. Distance is straight-line Haversine × 1.3, an estimate — not a real road route.
6. Matching and price checks need connectivity.
7. Media files are stored on the local filesystem behind a `FileStorage` interface. The
   `uploads` volume needs a separate backup from the database.
8. `docs/PRIVACY.md` is a draft and needs legal review.
9. Ledger adjustments are allowed when a lot has a selected recycler. Restricting adjustments
   to `COMPLETED` lots only is an open product decision.
10. This project is not a public deployment, is not production ready, has no commercial AI
    licensing clearance and has no bank integration.
11. Automated tests create isolated test accounts, lots, materials and prices in the demo
    database. Do not delete existing records to hide test data.

---

## Documentation

- [docs/COMPLETE-WEBSITE-VERIFICATION.md](docs/COMPLETE-WEBSITE-VERIFICATION.md) — complete website verification, fixes, test results and remaining work
- [docs/DEPLOYMENT-READINESS-REPORT.md](docs/DEPLOYMENT-READINESS-REPORT.md) — Phase 1 deployment readiness inspection
- [docs/FINAL-VERIFICATION-REPORT.md](docs/FINAL-VERIFICATION-REPORT.md) — Day 7 final verification, defects fixed and readiness
- [docs/DAY-6-REPORT.md](docs/DAY-6-REPORT.md) — final QA, backup drill, demo rehearsal and readiness
- [docs/DAY-5-REPORT.md](docs/DAY-5-REPORT.md) — Day 5 QA report
- [docs/DAY-4-REPORT.md](docs/DAY-4-REPORT.md) — lot editing and full workflow validation
- [docs/DAY-3-REPORT.md](docs/DAY-3-REPORT.md) — missing screens and regression protection
- [docs/DAY-2-REPORT.md](docs/DAY-2-REPORT.md) — core feature completeness
- [docs/DAY-1-REPORT.md](docs/DAY-1-REPORT.md) — reconstructed Day 1 baseline record
- [docs/DEMO-CHECKLIST.md](docs/DEMO-CHECKLIST.md) — demo script and video plan
- [docs/BACKUP.md](docs/BACKUP.md) — backup, restore and media procedure
- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) — module-by-module explanation
- [docs/API.md](docs/API.md) — endpoint reference
- [docs/AI-ARCHITECTURE.md](docs/AI-ARCHITECTURE.md) — AI flow, failures and limits
- [docs/redesign/TAMIL_REVIEW.md](docs/redesign/TAMIL_REVIEW.md) — Tamil review handover list
