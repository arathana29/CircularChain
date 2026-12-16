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
development. Nothing else needs to be created: Flyway applies all migrations (`V1`–`V11`) on startup.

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
mvn test                                  # backend suite against your test database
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
docker compose --profile ai up --build -d
```

* frontend → <http://localhost:8081>
* backend (through the frontend proxy) → <http://localhost:8081/api/health>
* db → `localhost:5433`, data in the `dbdata` volume, photos in the `uploads` volume.

Stop the containers and keep the data: `docker compose --profile ai stop`.
Remove the containers and network only: `docker compose --profile ai down`.

**Never run `docker compose down -v`.** It deletes the data volumes.

---

## 7. Common problems

| Symptom | Cause / fix |
| --- | --- |
| `Connection to localhost:5433 refused` | PostgreSQL not running, or it listens on 5432 → set `DB_URL`. |
| `Flyway … newer than this version of Flyway` | You are on PostgreSQL 17; it is a warning, migrations still apply. Use the `postgres:16` image to match the brief exactly. |
| `Schema-validation: missing table` | Flyway did not run (bad `DB_URL`) or `ddl-auto` was changed. Keep `validate`. |
| `401` right after login | Token expired (`JWT_TTL_MINUTES`) or `JWT_SECRET` changed while a token was alive — log in again. |
| CORS error in the browser | Call the API through the Vite proxy (relative `/api/...`), or add your origin to `CORS_ORIGINS`. |
| Photos 404 | Signed media URL expired or the photo was deleted. Photos are private and only load through short-lived `/api/media` links; reload the lot. |
| Photo upload 413 | File above 5 MB (`spring.servlet.multipart.max-file-size`). |
| Recycler missing from matches | By design: inactive, unverified, missing a buying price, or does not accept every material in the lot. |
| "A reliable estimate is not available" | Fewer than 5 **SOURCED** records in 30/90 days. Add sourced prices in the admin panel; SIMULATED rows never count. |
| Lot shows "Saved on phone" forever | Still offline, or `/api/lots/sync` failed — open My Lots and check the message; the data stays in IndexedDB until the server confirms. |
| Frontend build: `Rollup failed to resolve import` | `npm ci` not run, or a file path/name typo in an import. |
| Windows: `mvn` not found | Use the project-local Maven or set `JAVA_HOME` and add Maven's `bin` to `PATH`. |

---

## 8. Where the demo data lives

`DataSeeder` runs **only** when `SPRING_PROFILES_ACTIVE=demo` and `SEED_ENABLED=true`.
With the demo settings in `.env`, it creates these accounts (all PINs are six digits):

* admin `9000000000` / `432100`
* collector `9876543210` / `123456` (Tamil preference to demo i18n)
* recyclers `9876500001`, `9876500002`, `9876500003`, `9876500004` / `123456`, one partially configured on purpose
* six materials come from Flyway, not the seeder
* price records, all `SIMULATED`, source "CircularChain demo dataset (sample …)"

The default profile is `prod`. Demo accounts appear only when the demo profile and
`SEED_ENABLED=true` are both set, as in `.env`.

For a clean start:

```bash
SEED_ENABLED=false mvn spring-boot:run -Dspring-boot.run.profiles=prod
```

Then create the first admin through the configured `ADMIN_PHONE`/`ADMIN_PIN` (seeder) or
directly in the database with a BCrypt hash — public registration can never create an ADMIN.

---

## 9. Run from VS Code

Open the **project root folder** in VS Code (`File → Open Folder → CircularChain`), not
`backend` or `frontend`, so the `.vscode` folder and the relative paths are picked up.

### Extensions (one time)

VS Code offers them from `.vscode/extensions.json` → **Install All**:

* *Extension Pack for Java* — language support, Maven project import, debugger
* *Spring Boot Extension Pack* — beans, endpoints, `application.yml` support
* *PostgreSQL* — browse tables (optional)

### The easy way — tasks

`Ctrl+Shift+B` (or **Terminal → Run Task…**) and pick one:

| Task | What it does |
| --- | --- |
| `Run: everything` | backend **and** frontend in two terminals |
| `Run: backend` | starts PostgreSQL if needed, then Spring Boot on `:8080` |
| `Run: frontend` | `npm run dev` on `http://127.0.0.1:5173` |
| `Run: start database` | PostgreSQL on `127.0.0.1:5433` only |
| `Run: backend tests` | the backend JUnit test suite |
| `Run: frontend build` | production build into `frontend/dist` |
| `Run: stop database` | stops PostgreSQL |

Then open <http://127.0.0.1:5173> and log in with a demo account.

The tasks call the small scripts in `scripts\`, which set `JAVA_HOME` to the JDK and use the
project-local Maven in `.tools\`, so **nothing needs to be on your PATH**. If your JDK is not
at `C:\Program Files\Java\jdk-21.0.11`, edit `JDK_HOME` at the top of
`scripts\run-backend.cmd` and `scripts\run-tests.cmd`.

You can also start the same scripts by hand:

```
scripts\start-db.cmd
scripts\run-backend.cmd
scripts\run-tests.cmd
```

### Breakpoints — F5

**Run and Debug** offers `Debug: backend (Spring Boot)` (F5 with breakpoints in Java), and
`Debug: full stack` (backend + Chrome attached to the running Vite server). The backend
config starts PostgreSQL first through the `preLaunchTask`.

Start the **frontend** task once (`Run: frontend`) before using the Chrome debugger —
otherwise `http://127.0.0.1:5173` is not listening yet.

> `.vscode/settings.json` is deliberately git-ignored (it holds machine-specific paths).
> `tasks.json`, `launch.json` and `extensions.json` are committed.

### Why some Java files look orange

The Explorer paints a file **orange with a number badge** when the Java language server
reports warnings in it (red would mean errors). Those warnings are not git state —
`git status` stays clean — and they are not compiler problems: `mvn -Xlint:all` reports
zero warnings.

They come from Eclipse null-type-safety analysis. `java.compile.nullAnalysis.mode`
defaults to `automatic`, which switches the analysis on as soon as it sees one nullness
annotation in the project — `security/JwtAuthFilter.java` uses Spring's `@NonNull`. Every
file without nullness annotations then gets a warning of its own. This project uses plain
Java nulls (no `@NonNullByDefault`, no `package-info.java`), so the analysis only adds
noise. Keep it off in your local `.vscode/settings.json`:

```json
{
  "java.compile.nullAnalysis.mode": "ignore",
  "java.configuration.updateBuildConfiguration": "automatic"
}
```

Reload the window (`Developer: Reload Window`) after changing it. To read the message
for any remaining decoration, open the Problems panel with `Ctrl+Shift+M`.
