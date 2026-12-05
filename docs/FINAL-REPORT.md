# CircularChain — Final implementation report

Date: 5 December 2026 · Stack: Spring Boot 3.3.5 / Java 21 · PostgreSQL · React 18 + Vite 5

---

## 1. Features implemented

### Authentication and security
- Collector registration and login with **phone + 4–6 digit PIN**, BCrypt hashing.
- Recycler registration that starts **unverified**; admin approval required before matching.
- JWT (HS256, configurable TTL) with a request filter, role-based URL rules and ownership
  checks in the service layer.
- Account lockout after 5 wrong PINs for 15 minutes; generic "invalid phone or PIN" response
  so the API does not reveal which phones exist.
- Public registration can never create an ADMIN; ADMIN comes from the seeder/config only.
- CORS restricted to configured origins; file upload validated by type and size with random
  server-side names.

### Price intelligence
- 25th/75th percentile of **SOURCED** prices, 30-day window widening to 90 days below 5 records.
- Midpoint, sample count, window used, source list, reliability flag.
- Trend UP/FLAT/DOWN from older vs newer half averages with a 2 % tolerance (configurable).
- Offer deviation with a −7 % "below market" warning.
- SIMULATED prices are never mixed into a range; they are returned separately with a note, and
  unavailable data produces an explanation instead of a fabricated number.
- UI: range meter, Recharts price history, source table, reliability badge, offer checker.

### Lot management
- Create lot with material, estimated weight, coordinates, address, city, notes, photo.
- Client `client_uuid` with a unique constraint → retrying a create or sync returns the same lot.
- Offline queue endpoint `POST /api/lots/sync` processed **one lot per transaction** (partial
  success), returning per-lot results.
- Status machine DRAFT → SYNCED → MATCHED → HANDED_OVER → COMPLETED / REJECTED with validation
  and a `lot_event` row for every transition.
- Photo upload to local storage behind a `FileStorage` interface.

### Recycler matching
- Plain-Java `com.circularchain.matching` package (Geo, Money, MatchConfig, Lot, Recycler,
  MatchResult, RecyclerMatcher, DemoData, Demo, RecyclerMatcherCheck) with the specified
  algorithm and no Spring dependencies.
- Hard filters: active, authorised, accepts every material, has a buying price.
- Haversine distance × 1.3 road factor, ₹6/km (both configurable, 150 km cap).
- `score = 100 × (0.55·net + 0.25·reliability + 0.20·quantity fit)` with clamped,
  zero-safe normalisation.
- Pooling flag instead of rejection below minimum quantity.
- Generated explanation text per recycler.

### Handover and ledger
- One `@Transactional` confirmation with `findByIdForUpdate` (SELECT … FOR UPDATE).
- Validates ownership, status and duplicate handover before writing.
- Creates handover + ledger entry + lot event, sets COMPLETED, raises reliability by 2 %
  (capped at 1.00).
- Immutable ledger enforced by a PostgreSQL trigger; corrections must be new adjustment rows.
- Unique index on `ledger_entry.lot_id` as a second guard.

### Admin
- Dashboard totals (collectors, recyclers, pending verification, active lots, completed
  transactions, recorded value) and recent activity.
- Recycler approval / rejection / activation, authorisation number review.
- Material create/edit/deactivate including safety notes and hazardous flag.
- Price management with SOURCED / SIMULATED, source text and source date.
- User management, all lots, handovers, ledger entries and a flagged-transactions view.

### Frontend
- 25 unique page components / 27 route paths: public (landing, about, how it works, login, collector register, recycler register,
  404), collector (dashboard, new lot, price check, matches, my lots, lot details, earnings,
  safety), recycler (dashboard, incoming lots, confirm handover, prices/profile), admin
  (dashboard, recyclers, materials, prices, users, transactions).
- Design system in `global.css` using the requested palette, cards, tables, timeline, price
  meter, responsive sidebar + mobile bottom navigation, mobile-first collector screens.
- Loading / empty / error / success states, confirmation dialogs, disabled states, form
  validation on every form.
- English + Tamil through react-i18next (identical key sets, persisted choice, English fallback).
- Web Speech API read-aloud on the battery safety card with an "unavailable" message.

### Offline
- PWA with precached shell and runtime caching for materials/prices.
- Dexie/IndexedDB queue, service-worker registration, `crypto.randomUUID()`, "Saved on phone"
  state, automatic retry, "Synced" only after server confirmation, duplicate prevention via
  `client_uuid`, data survives closing the app.

---

## 2. Features tested (actually executed)

| Area | Evidence |
| --- | --- |
| Backend compile | `mvn compile` → BUILD SUCCESS |
| Backend test suite | `mvn test` → **34 tests, 0 failures, 0 errors** |
| Ranking | `RecyclerMatcherTest` (8 tests): distance, filters, ordering, net maths, pooling, score bounds, missing location/price |
| Price rules | `PriceStatsServiceTest` (8 tests): percentiles, 30→90 fallback, unavailable, UP/FLAT, −7 % warning |
| Lots | `LotServiceTest` (9 tests): creation, duplicate UUID, cross-collector isolation, unverified recycler, selection/journey, matching, sync partial failure, ledger trigger present |
| Auth/API | `AuthFlowTest` (8 tests): register/login/me, wrong PIN, duplicate phone, validation, 401/403, no ADMIN self-registration |
| Concurrency | `HandoverConcurrencyTest`: 10 threads → exactly 1 handover, 1 ledger entry, 1 COMPLETED status; UPDATE and DELETE on the ledger rejected by the trigger |
| Frontend build | `npm run build` → success, PWA service worker generated |
| Live integration | Backend on :8080 + Vite on :5173: collector login through the UI, dashboard shows real data from PostgreSQL (₹2,562 earned, 1 completed handover, lot list), price endpoint returns ranges and the honest unavailable state, Tamil switch renders correctly, no console errors (only React Router v7 future-flag warnings) |
| End-to-end API journey | Scripted run against the dev database: login, wrong PIN 401, materials, price + offer warning, lot create, duplicate UUID idempotency, sync, 2 ranked matches, select, accept, confirm (12.2 kg × ₹210 = ₹2,562), duplicate confirm 409, ledger, journey, role boundaries 403, admin dashboard |

---

## 3. Features pending / not verified here

| Item | Why | What you need |
| --- | --- | --- |
| `docker compose up` end to end | Docker daemon was not running on this machine | Start Docker Desktop, `cp .env.example .env`, set `JWT_SECRET`, `docker compose up --build` |
| Testcontainers path (`USE_TESTCONTAINERS=true`) | Same Docker limitation | Docker running, then `USE_TESTCONTAINERS=true mvn test` |
| Database version | Local PostgreSQL is 17; brief asks 16 | Compose uses `postgres:16-alpine`; Flyway logs a harmless "newer than tested" warning on 17 |
| CI workflow execution | Needs a GitHub remote and a push | Push the repo; the workflow runs backend tests on `postgres:16` and builds the frontend |
| AI classifier (FastAPI + MobileNetV2) | No labelled dataset available; accuracy cannot be honestly reported | Provide a labelled dataset per class, train, measure, then connect |
| Native Tamil review | I am not a native speaker | Have a Tamil speaker read `frontend/src/i18n/ta.json` |
| Original ranking source files | They were not in the workspace | Send the files; they can replace the reconstructed classes |
| Automated frontend unit/E2E tests | Core was verified manually and by API tests | Optional: add Vitest/Playwright |

---

## 4. Startup commands

```bash
# Database (PostgreSQL 16/17). Create once:
#   CREATE USER circularchain WITH PASSWORD 'circularchain';
#   CREATE DATABASE circularchain OWNER circularchain;
#   CREATE DATABASE circularchain_test OWNER circularchain;

# Backend — http://localhost:8080
cd backend
mvn spring-boot:run

# Frontend — http://127.0.0.1:5173
cd frontend
npm ci
npm run dev
```

Docker alternative: `cp .env.example .env && docker compose up --build` → <http://localhost:8081>.

Test: `cd backend && mvn test`.

---

## 5. Demo login credentials (demo profile)

| Role | Phone | PIN | Notes |
| --- | --- | --- | --- |
| Collector | 9876543210 | 1234 | Tamil preference, has lots and earnings |
| Recycler | 9876500001 | 1234 | Full profile with buying prices |
| Recycler | 9876500002 | 1234 | Second eligible recycler |
| Recycler | 9876500003 | 1234 | Partially configured (demonstrates filtering) |
| Admin | 9000000000 | 4321 | Approvals, materials, prices |

---

## 6. How to test each role

**Collector** — log in → dashboard → *New lot* (photo + weight + location) → *Price check*
(enter an offer of 150 for PCB to trigger the warning) → *My lots* → open the lot → *Find
recycler* → select the top one → *Earnings* after the recycler confirms → *Safety* → *Read
aloud*. Turn the network off in DevTools and create a lot to see "Saved on phone", then go
online to see it sync.

**Recycler** — log in as 9876500001 → *Incoming lots* → accept the assigned lot → open it →
*Confirm handover* with actual weight 12.2 and final price 210 → the lot becomes COMPLETED and
the collector's ledger gains ₹2,562. Try confirming the same lot again → 409.

**Admin** — log in → dashboard counters → *Recyclers* → approve a pending recycler (it becomes
eligible for matching) → *Materials* → edit a safety note → *Prices* → add a SOURCED price with
source and date → the collector's price check now shows a real range → *Users* → deactivate an
account and verify its login is refused → *Transactions* to review handovers and ledger rows.

---

## 7. How to run the complete application

1. Start PostgreSQL and create the two databases.
2. `cd backend && mvn spring-boot:run` (Flyway migrates and seeds on first run).
3. `cd frontend && npm ci && npm run dev`.
4. Open <http://127.0.0.1:5173>, log in with the demo collector.
5. Perform the journey in section 6; keep the backend terminal visible for the SQL/HTTP logs.
6. Optional: `docker compose up --build` for the containerised version on port 8081.

---

## 8. Known limitations

1. **Original ranking files absent.** The brief said to ask rather than invent; the workspace
   was empty, so the specified algorithm was implemented from the written rules with the same
   class names in `com.circularchain.matching`. Replace with your originals if you have them.
2. **Docker/Testcontainers unexecuted** (no daemon here). Compose, Dockerfiles and the CI
   workflow are complete but unverified on this machine.
3. **PostgreSQL 17 locally, 16 in Docker/CI.** The schema uses no version-specific features.
4. **Distance is an estimate** — straight-line Haversine × 1.3, labelled "estimated road km".
   Real routing would need a mapping provider.
5. **Offline scope**: app shell + lot creation. Matching and live price checks require the
   network; cached reads may be stale. Stated in the UI.
6. **Photos are on local disk** (volume in Compose). Not CDN-backed; not scanned for malware.
7. **No AI classifier.** Without a dataset, any accuracy number would be fabricated.
8. **Tamil translations** need a native review; admin-entered source/prices text stays in
   whatever language the admin typed.
9. **Rate limiting is per-account PIN lockout**, not IP-level throttling.
10. **Reliability** is a simple +2 % per successful handover; a production system would use a
    time-decayed score.
11. **No email/SMS notifications** — status changes are visible in the app only.
12. **Accessibility**: semantic HTML, labels, focus styles and large tap targets are in place,
    but no formal WCAG audit was run.

---

## 9. Suggested next steps

1. Run `docker compose up --build` and the CI workflow once Docker and GitHub are available.
2. Replace the reconstructed matching classes with your original files and re-run
   `mvn test`.
3. Get the Tamil file reviewed by a native speaker.
4. Add Playwright smoke tests for login → lot → match → confirm.
5. If a dataset becomes available: train MobileNetV2, report the real test accuracy and the
   confusion matrix, and wire the confidence threshold at 60 %.
