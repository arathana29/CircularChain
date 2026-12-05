# CircularChain — Intelligent Informal Recycling Network

A collector-first recycling platform that helps informal scrap collectors in India find
authorised recyclers, judge whether a price offer is fair, hand material over with a
verifiable record, and keep a permanent earnings ledger.

Built for Smart India Hackathon problem statement **SIH26229** as a final-year project.

> **Honest status:** the backend, database, frontend and offline layer are implemented and
> were run together on this machine. 34 automated backend tests pass. Docker Compose and the
> GitHub Actions workflow are written but were **not executed here** (no Docker daemon on the
> development machine). See [docs/FINAL-REPORT.md](docs/FINAL-REPORT.md) for the exact
> implemented / verified / pending breakdown.

---

## What the app does

| Role | Main abilities |
| --- | --- |
| **Collector** (kabadiwala) | Register with phone + PIN, create material lots with a photo, check rule-based price ranges, compare recyclers by estimated **net** earnings, select a recycler, follow the lot journey, see earnings and ledger, read battery safety guidance aloud, create lots **offline** and sync later |
| **Recycler** | See incoming lots assigned by collectors, accept / reject / make an offer, confirm the actual received weight and final price (one transaction), manage accepted materials and buying prices, see reliability and completed transactions |
| **Admin** | Platform statistics, approve/reject recycler registrations and authorisation numbers, manage materials, add market prices marked **SOURCED** or **SIMULATED**, activate/deactivate accounts, review lots, handovers, ledger and flagged transactions |

Three languages of UI text: English and Tamil (fully keyed through `react-i18next`).

---

## Technology

**Backend** — Java 21, Spring Boot 3.3.5, Maven, Spring Web, Spring Data JPA, Spring Security,
JJWT 0.12.6, BCrypt, PostgreSQL, Flyway, Bean Validation, Lombok, JUnit 5, Mockito,
Spring Boot Test, Testcontainers.

**Frontend** — React 18, Vite 5, React Router 6, Axios, lucide-react, react-i18next,
Recharts, vite-plugin-pwa, Dexie (IndexedDB).

**Ops** — Docker, Docker Compose, nginx, GitHub Actions.

**Deliberately not used:** Redis (duplicates are prevented by a unique `client_uuid` and the
database itself) and any machine-learning price model (the price range is a documented
percentile rule).

---

## Repository layout

```
CircularChain/
├── backend/                     Spring Boot application
│   ├── src/main/java/com/circularchain/
│   │   ├── matching/            plain-Java ranking (Geo, Money, MatchConfig, Lot, Recycler,
│   │   │                        MatchResult, RecyclerMatcher, DemoData, Demo, RecyclerMatcherCheck)
│   │   ├── entity/              JPA entities and enums
│   │   ├── repository/          Spring Data repositories
│   │   ├── service/             business logic (prices, lots, matching, handover, ledger, admin)
│   │   ├── controller/          REST controllers
│   │   ├── security/            JWT filter, config, current-user helper
│   │   ├── dto/                 request/response records
│   │   ├── config/              properties, seeder, CORS
│   │   ├── exception/           ApiException + global handler
│   │   └── storage/             local file storage behind an interface
│   ├── src/main/resources/db/migration/   V1 schema, V2 reference data, V3 recycler prices
│   └── src/test/java/…          unit, API, database and concurrency tests
├── frontend/                    React + Vite application
│   └── src/{pages,components,layouts,services,hooks,context,routes,i18n,utils,styles}
├── docker-compose.yml           PostgreSQL + backend + frontend
├── .github/workflows/ci.yml     Backend tests + frontend build
├── .env.example                 Every supported environment variable
└── docs/                        Architecture, API, setup, demo script, final report
```

---

## Quick start

### Option A — Docker (one command, needs Docker Desktop running)

```bash
cp .env.example .env          # then set a real JWT_SECRET (32+ chars)
docker compose up --build
```

* App → <http://localhost:8081>
* API health → <http://localhost:8080/api/health>
* PostgreSQL → `localhost:5433`

### Option B — Run locally (what was used during development)

**1. Database** (PostgreSQL 16 or 17):

```sql
CREATE USER circularchain WITH PASSWORD 'circularchain';
CREATE DATABASE circularchain OWNER circularchain;
CREATE DATABASE circularchain_test OWNER circularchain;
```

**2. Backend** — Flyway creates every table and seeds the six materials on first start:

```bash
cd backend
mvn spring-boot:run
# or: mvn clean package && java -jar target/circularchain-backend-1.0.0.jar
```

Default: `jdbc:postgresql://localhost:5433/circularchain` (override with `DB_URL`,
`DB_USER`, `DB_PASSWORD`). See `.env.example` for every variable.

**3. Frontend:**

```bash
cd frontend
npm ci
npm run dev        # http://127.0.0.1:5173  (proxies /api and /uploads to :8080)
```

**4. Production build of the frontend:** `npm run build` → `frontend/dist`.

The backend seeds demo data only while the `demo` profile is active (it is the default).
Start with `-Dspring.profiles.active=prod` and `SEED_ENABLED=false` for an empty database.

---

## Demo accounts (demo profile)

| Role | Phone | PIN |
| --- | --- | --- |
| Collector | `9876543210` | `1234` |
| Recycler (primary, full data) | `9876500001` | `1234` |
| Recycler (second) | `9876500002` | `1234` |
| Recycler (partial data) | `9876500003` | `1234` |
| Admin | `9000000000` | `4321` |

All prices created by the seeder are labelled **SIMULATED** with the source text
"CircularChain demo dataset". The interface never shows them as real market data; when no
sourced records exist it says a reliable estimate cannot be generated.

---

## Core business rules (short version)

* **Price range** — 25th and 75th percentile of **SOURCED** prices per kg from the last 30
  days; if fewer than 5 records exist the window widens to 90 days. Midpoint =
  `(lower + upper) / 2`. An offer more than **7%** below the midpoint triggers a warning.
  Trend compares the older and newer halves of the window; a change under **2%** is `FLAT`.
* **Ranking** — hard filters (active, authorised, accepts every material, has a buying price),
  then `score = 100 × (0.55·netFactor + 0.25·reliability + 0.20·quantityFit)`, where
  `net = price × weight − roadDistance × ₹6/km` and `roadDistance = haversine × 1.3`.
  A lot below a recycler's minimum is flagged **suitable for pooling**, never silently dropped.
* **Handover** — one `@Transactional` method: lock the lot with `SELECT … FOR UPDATE`,
  verify, create `handover`, create one immutable `ledger_entry`, append `lot_event`, update
  reliability and set the status to `COMPLETED`. Ten simultaneous confirmations produce
  exactly one handover and one ledger row (proved by an automated test).

Full explanations: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

---

## Tests

```bash
cd backend
mvn test                                   # 34 tests, uses circularchain_test on :5433
USE_TESTCONTAINERS=true mvn test           # same suite against a disposable postgres:16 container
```

| Test class | What it proves |
| --- | --- |
| `RecyclerMatcherTest` | Haversine/road distance, eligibility filters, ranking order, pooling flag, score bounds, missing location / missing price |
| `PriceStatsServiceTest` | Percentiles, 30→90 day fallback, unavailable state, UP/FLAT/DOWN, −7% offer warning |
| `LotServiceTest` | Lot creation, duplicate `client_uuid` idempotency, cross-collector isolation, unverified recycler rejection, selection + journey, sync partial failure, ledger trigger |
| `AuthFlowTest` | Register/login/me, wrong PIN, duplicate phone, validation, 401/403 boundaries, ADMIN cannot be self-registered |
| `HandoverConcurrencyTest` | 10 threads confirming one lot → 1 handover, 1 ledger entry, immutable ledger |

Frontend: `npm run build` (production build passes).

---

## Documentation

* [docs/SETUP.md](docs/SETUP.md) — environment setup, database, running, troubleshooting
* [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) — beginner-friendly module-by-module explanation
* [docs/API.md](docs/API.md) — every endpoint, role and payload
* [docs/DEMO-CHECKLIST.md](docs/DEMO-CHECKLIST.md) — 12-minute demo script and video plan
* [docs/FINAL-REPORT.md](docs/FINAL-REPORT.md) — implemented / tested / pending, limitations

---

## Known limitations

1. The original plain-Java ranking files named in the brief were **not present in the
   workspace**. Their specified logic was implemented from the written rules, keeping the
   requested class names in `com.circularchain.matching`. If you have the originals, they can
   be dropped in and the adapter re-checked.
2. Docker was not running on the development machine, so `docker compose up` and the
   Testcontainers path are written but unexecuted; the same suite was run against a local
   PostgreSQL 17 instance instead of 16 (Flyway logs a "newer than tested" warning).
3. Distance is straight-line Haversine × 1.3, an estimate — not a real road route. The UI
   labels it "estimated".
4. Offline mode covers lot creation and the app shell. Recycler matching and live price
   checks need connectivity, and the UI says so.
5. The optional AI material classifier (FastAPI + MobileNetV2) is **not built**: there is no
   labelled dataset here, and reporting accuracy without training would be dishonest.
6. Tamil strings were written carefully but have not been reviewed by a native speaker.
7. Photos are stored on the local filesystem behind a `FileStorage` interface; moving to S3/R2
   means adding one implementation.
