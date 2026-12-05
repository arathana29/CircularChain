# Setup and troubleshooting

## 1. Prerequisites

| Tool | Version | Check |
| --- | --- | --- |
| Java JDK | 21 | `java -version` |
| Maven | 3.9+ | `mvn -v` (or use the bundled `mvnw`/local Maven) |
| PostgreSQL | 16 or 17 | `psql --version` |
| Node.js | 20+ | `node -v` |
| Docker Desktop | optional | `docker compose version` |

---

## 2. Create the databases

```sql
CREATE USER circularchain WITH PASSWORD 'circularchain';
CREATE DATABASE circularchain      OWNER circularchain;
CREATE DATABASE circularchain_test OWNER circularchain;
```

If your PostgreSQL runs on 5432, either use that port in `DB_URL` or keep 5433 as used during
development. Nothing else needs to be created: Flyway applies `V1`, `V2` and `V3` on startup.

Verify the schema afterwards:

```bash
psql -h localhost -p 5433 -U circularchain -d circularchain -c "\dt"
# account, collector, flyway_schema_history, handover, ledger_entry, lot, lot_event,
# lot_item, material, price_record, recycler, recycler_material, recycler_offer
```

---

## 3. Environment variables

Copy `.env.example` to `.env` and fill it in.

* **Docker Compose** reads `.env` automatically.
* **Running from Maven/IDE** does *not* read `.env`. Either export the variables in the shell
  (`export DB_URL=...`) or pass them as JVM system properties
  (`-DDB_URL=...`) / IDE run-configuration environment entries.

Never commit `.env`; `.gitignore` excludes it and `.env.example` documents the names only.

---

## 4. Run

```bash
# terminal 1 — backend (http://localhost:8080)
cd backend
mvn spring-boot:run
#   Windows: mvn spring-boot:run "-Dspring-boot.run.jvmArguments=-Duser.timezone=UTC"

# terminal 2 — frontend (http://127.0.0.1:5173)
cd frontend
npm ci
npm run dev
```

First backend start creates every table, inserts the six materials, and (demo profile) the
demo accounts with SIMULATED prices.

```bash
# production build
cd backend  && mvn clean package -DskipTests
cd frontend && npm run build          # → frontend/dist
```

---

## 5. Tests

```bash
cd backend
mvn test                                  # 34 tests against circularchain_test
USE_TESTCONTAINERS=true mvn test          # Docker-based, disposable postgres:16
```

The database-backed tests truncate only their own transactional tables (lots, handovers,
ledger, accounts, …). The six reference materials created by Flyway are preserved.
Do not point `TEST_DB_URL` at your development database.

Frontend:

```bash
cd frontend
npm run build        # type/JSX/bundle check
npm run preview      # serve the built app
```

---

## 6. Docker

```bash
cp .env.example .env
# edit .env → set a real JWT_SECRET (openssl rand -base64 48)
docker compose up --build
```

* frontend → <http://localhost:8081>
* backend → <http://localhost:8080/api/health>
* db → `localhost:5433`, data in the `dbdata` volume, photos in the `uploads` volume.

Stop: `docker compose down` (keeps data). Wipe everything: `docker compose down -v`.

---

## 7. Common problems

| Symptom | Cause / fix |
| --- | --- |
| `Connection to localhost:5433 refused` | PostgreSQL not running, or it listens on 5432 → set `DB_URL`. |
| `Flyway … newer than this version of Flyway` | You are on PostgreSQL 17; it is a warning, migrations still apply. Use the `postgres:16` image to match the brief exactly. |
| `Schema-validation: missing table` | Flyway did not run (bad `DB_URL`) or `ddl-auto` was changed. Keep `validate`. |
| `401` right after login | Token expired (`JWT_TTL_MINUTES`) or `JWT_SECRET` changed while a token was alive — log in again. |
| CORS error in the browser | Call the API through the Vite proxy (relative `/api/...`), or add your origin to `CORS_ORIGINS`. |
| Photos 404 | Backend started from a different working directory → check `STORAGE_DIR`; frontend proxies `/uploads`. |
| Photo upload 413 | File above 5 MB (`spring.servlet.multipart.max-file-size`). |
| Recycler missing from matches | By design: inactive, unverified, missing a buying price, or does not accept every material in the lot. |
| "A reliable estimate is not available" | Fewer than 5 **SOURCED** records in 30/90 days. Add sourced prices in the admin panel; SIMULATED rows never count. |
| Lot shows "Saved on phone" forever | Still offline, or `/api/lots/sync` failed — open My Lots and check the message; the data stays in IndexedDB until the server confirms. |
| Frontend build: `Rollup failed to resolve import` | `npm ci` not run, or a file path/name typo in an import. |
| Windows: `mvn` not found | Use the project-local Maven or set `JAVA_HOME` and add Maven's `bin` to `PATH`. |

---

## 8. Where the demo data lives

`DataSeeder` runs **only** when the `demo` profile is active (it is the default). It creates:

* admin `9000000000` / `4321`
* collector `9876543210` / `1234` (Tamil preference to demo i18n)
* recyclers `9876500001…4` / `1234`, one partially configured on purpose
* six materials come from Flyway, not the seeder
* price records, all `SIMULATED`, source "CircularChain demo dataset (sample …)"

For a clean start:

```bash
SEED_ENABLED=false mvn spring-boot:run -Dspring-boot.run.profiles=prod
```

Then create the first admin through the configured `ADMIN_PHONE`/`ADMIN_PIN` (seeder) or
directly in the database with a BCrypt hash — public registration can never create an ADMIN.
