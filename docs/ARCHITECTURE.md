# Architecture — explained in plain English

This document explains how CircularChain fits together, module by module. It assumes you know
basic Java and a little React, but nothing about Spring internals.

---

## 1. The big picture

```
Browser (React + Vite)
   │  fetch/axios  →  /api/...        (same origin: Vite proxy in dev, nginx in Docker)
   ▼
Spring Boot REST API  ──►  Service layer (business rules)  ──►  Repositories (JPA)  ──►  PostgreSQL
   │                              │
   │                              └─► FileStorage (photos on disk, /uploads/** served)
   └─ JWT filter reads the token on every request and puts the user in the SecurityContext
```

Three ideas keep the code understandable:

1. **Controllers are thin.** They read the request, call one service method, and return a DTO.
2. **Services own the rules.** Percentiles, ranking, locking, ledger creation — all here.
3. **Entities are never sent to the browser.** DTO records shape the JSON, so the database
   schema can change without breaking the UI (and password hashes never leak).

---

## 2. Database design

Eleven tables (Flyway `V1__schema.sql`):

| Table | Purpose | Key relationships |
| --- | --- | --- |
| `collector` | person who collects scrap | 1 → many `lot` |
| `recycler` | authorised buyer | 1 → many `lot` (selected), `recycler_offer`, `recycler_material` |
| `material` | PCB, Cable, Battery, Motor, Aluminium, Plastic | referenced by lots, prices, recycler prices |
| `price_record` | one market price entry | material_id, kind (`SOURCED`/`SIMULATED`), source_date |
| `recycler_offer` | a recycler's offer on a lot | lot_id, recycler_id |
| `lot` | one collection batch | collector_id, selected_recycler_id, unique `client_uuid` |
| `lot_item` | material + weight inside a lot | lot_id, material_id |
| `handover` | the physical handover record | lot_id (unique), recycler_id, weights, prices |
| `ledger_entry` | money owed to the collector | lot_id, handover_id, amount |
| `lot_event` | status history (the "journey") | lot_id, from_status → to_status |
| `account` | login identity | unique phone, role, pin_hash, collector_id / recycler_id |

**Relationships in words**

* A collector has many lots; a lot belongs to exactly one collector.
* A lot has one or more items (material + weight); those are what matching uses.
* A lot may be assigned to at most one recycler, and then has at most one handover.
* A handover produces exactly one ledger entry (enforced by a unique constraint on `lot_id`).
* Every status change writes a `lot_event`, which is what the collector's timeline shows.

**Money and weight** use `BigDecimal` in Java and `numeric(12,2)` / `numeric(10,3)` in
PostgreSQL. Never `float`/`double` — they cannot represent 0.10 exactly and money must be exact.

**Why `client_uuid`?** The phone generates the UUID before it talks to the server. If the
request times out and is retried, the second insert hits the unique constraint, the service
finds the existing lot and returns it. That is idempotency: the same lot, not two lots.

**Why `account` is separate from `collector`/`recycler`?** Login (phone, PIN hash, role,
active flag) is one concern; the business profile (name, city, reliability, materials) is
another. A recycler can be deactivated without deleting the business history.

---

## 3. Authentication and authorisation

1. **Register** (`POST /api/auth/register`): phone + PIN are validated, the PIN is hashed with
   BCrypt, an `account` row and a `collector` row are created in one transaction, and a JWT is
   returned. The role is hard-coded to `COLLECTOR` — a request cannot ask to be ADMIN.
2. **Recycler register** (`POST /api/auth/recycler/register`) creates an `authorized = false`
   account. It can log in and see its own data, but it never appears in matching until an
   admin approves it.
3. **Login** (`POST /api/auth/login`): look up by phone → BCrypt check → JWT (HS256, expiry
   from config). Five wrong PINs lock the account for 15 minutes (`circularchain.auth.*`).
4. **Every later request** carries `Authorization: Bearer <token>`. `JwtAuthFilter` validates
   the signature and expiry, loads the account, and sets the Spring Security context.
5. **Authorisation** is two-layered: URL rules in `SecurityConfig`
   (`/api/admin/**` → ADMIN, `/api/recycler/**` → RECYCLER, everything else authenticated
   except auth/materials/prices/health), plus service-level ownership checks — e.g.
   `LotService.getForCollector(id, collectorId)` filters by the logged-in collector, so a
   collector cannot read or select on someone else's lot even with a guessed id.

The JWT secret comes from `JWT_SECRET`; the development default exists only so the project
runs out of the box. Passwords/PINs are never logged, and PINs are never stored in plain text.

---

## 4. Price intelligence (`PriceStatsService`)

Input: material id, optional city, optional offer price.

1. Ask the repository for **SOURCED** records in the last 30 days (optionally filtered to the
   city; if the city has nothing, fall back to all locations and say so).
2. Fewer than 5 records? Widen to 90 days.
3. Sort the prices and take the **25th and 75th percentiles** (linear interpolation between
   neighbouring samples — documented, deterministic, no ML).
4. `midpoint = (lower + upper) / 2`.
5. Trend: split the window in half by date, average each half, compare.
   `deviation = (newer − older) / older × 100`. Above `+2%` → `UP`, below `−2%` → `DOWN`,
   otherwise `FLAT`. Both numbers live in `application.yml`.
6. Offer check: `deviationPercent = (offer − midpoint) / midpoint × 100`. Below `−7%` the
   API sets `offerBelowMarket = true` and the UI warns the collector to negotiate.

**The honesty rule:** `SIMULATED` rows are never mixed into the range. If no sourced records
exist the response is `available = false` with an explanation, and any demo values travel in a
separate `demoSamples` field with a `demoNote`. This is why the dashboard sometimes says
"a reliable estimate is not available" instead of showing a number — that is correct
behaviour, not a bug.

---

## 5. Recycling ranking (`matching` package)

`RecyclerMatcher` is deliberately **plain Java** (no Spring, no JPA) so it can be unit-tested
with simple objects and reused anywhere:

```
MatchConfig   weights, cost per km, road factor, max distance (validated to sum to 1.00)
Geo           haversineKm(...) and roadKm(...) = haversine × roadFactor
Money         scale/round helpers for BigDecimal
Lot           id + lines (material, weight) + coordinates
Recycler      id, name, location, active, authorized, reliability, minQty, materials+prices
MatchResult   id, name, distance, price/kg, gross, transport, net, reliability, quantityFit,
              poolingSuitable, score, explanation
RecyclerMatcher.rank(recyclers, lot, config) → sorted List<MatchResult>
DemoData / Demo / RecyclerMatcherCheck   console demo + assertion-style self check
```

**Hard filters** (a recycler disappears if any fails): active, authorised, accepts *every*
material in the lot, and has a buying price for each of them.

**Scoring**

```
net          = pricePerKg × weight − roadDistanceKm × costPerKm
netFactor    = net / maxNetAmongCandidates      (0…1, 0 when all are ≤ 0)
quantityFit  = min(weight, minQty) / max(weight, minQty)   (1 when minQty = 0)
score        = 100 × (0.55·netFactor + 0.25·reliability + 0.20·quantityFit)
```

`reliability` is stored 0…1 (default 0.80). Values are clamped, and division by zero is
guarded, so missing or zero data never produces `NaN` or a crash.

**Pooling:** if `weight < minQty` the result keeps `poolingSuitable = true` (and a lower
quantity fit) but stays in the list with an explanation — the brief says do not auto-reject.

**Explanation text** is generated from the numbers, e.g. "Recommended because this recycler
offers a higher estimated net return, accepts this material and is within a reasonable
distance."

`MatchingService` is the adapter: it loads containers from the database, converts entities to
`matching.Lot`/`matching.Recycler`, calls the matcher, and converts results back to DTOs.

---

## 6. Lots, statuses and the journey

```
DRAFT → SYNCED → MATCHED → HANDED_OVER → COMPLETED
                        ↘ REJECTED
```

* A lot is created `SYNCED` (online) or stored in IndexedDB as a local draft and synced later.
* `POST /api/lots/{id}/select-recycler` moves `SYNCED → MATCHED` and writes a `lot_event`.
* Recycler accept → `HANDED_OVER` (ready to confirm); reject → `REJECTED`.
* Confirmation → `COMPLETED`.

`LotService` checks the current status before each transition and throws a 409 with a readable
message otherwise, so an old browser tab cannot force an illegal jump.

---

## 7. Handover + ledger — the transaction that must not go wrong

`HandoverService.confirmHandover` is one `@Transactional` method:

```java
Lot lot = lotRepository.findByIdForUpdate(lotId)      // SELECT ... FOR UPDATE
    .orElseThrow(...);
// verify: assigned to this recycler, status HANDED_OVER, not already handed over
Handover handover = handoverRepository.save(...);      // actual weight, price, payment mode
ledgerEntryRepository.save(...);                       // amount = actualWeight × finalPrice
lot.setStatus(COMPLETED);
lotEventRepository.save(...);
recycler.setReliability(min(1.00, reliability + 0.02));
```

**Why `SELECT … FOR UPDATE`?** Ten devices could press "Confirm" at the same moment. Without a
lock all ten read "not yet handed over" and all ten insert a ledger row — the collector gets
paid ten times. The row lock makes the second transaction wait until the first commits, then
it re-reads `COMPLETED` and fails cleanly with 409. `HandoverConcurrencyTest` starts ten real
threads against PostgreSQL and asserts exactly one handover and one ledger entry.

**Immutability:** a database trigger (`trg_ledger_entry_immutable`) raises an exception on any
`UPDATE` or `DELETE` of `ledger_entry`. Corrections are new rows (an adjustment entry) that
reference the original, so the audit trail is preserved. A unique index on
`ledger_entry.lot_id` is the second line of defence against duplicates.

---

## 8. Offline mode (PWA + IndexedDB)

* `vite-plugin-pwa` precaches the app shell, so the UI opens without a network.
* `utils/db.js` defines a Dexie table `pendingLots` (plus a sync queue) in IndexedDB.
* `NewLot.jsx` generates `crypto.randomUUID()`, keeps the photo as a `Blob`, and saves the lot
  locally with the status **"Saved on phone"**. It never says "synced".
* `useOnline` watches `navigator.onLine` + the `online` event; `utils/sync.js` then posts the
  queue to `POST /api/lots/sync`, which the backend processes **one lot per transaction**: a
  bad lot fails alone and the rest succeed (partial success is reported per lot).
* The server uses `client_uuid` to make retries idempotent, so a flaky connection cannot
  create duplicates.
* Succeeded entries are removed from IndexedDB and the UI flips to **"Synced"** only after the
  server confirms. The photo is uploaded after the lot exists, and the lot is patched with the
  returned path.

Limitation (shown in the UI): matching and live price checks need the network. Cached
catalogue/price reads are served from the service-worker cache but may be stale.

---

## 9. Photos

`POST /api/uploads/images` (multipart, 5 MB limit) validates content type and size, generates a
random file name (never trusts the client's name), verifies the write actually happened, and
returns a path such as `/uploads/lots/8f3c….jpg`. Only the path is stored in PostgreSQL.
`FileStorage` is an interface, so an S3/R2 implementation can replace the local one without
touching controllers.

---

## 10. Frontend structure

```
src/
├── main.jsx, App.jsx          bootstrap, providers, router
├── routes/AppRoutes.jsx       public + protected routes per role
├── layouts/                   AppLayout (sidebar + mobile nav + offline bar), PublicLayout
├── context/                   AuthContext (token, user, login/logout), ToastContext
├── hooks/                     useFetch, useOnline, useSync
├── services/                  one module per API area, axios instance + JWT interceptor
├── pages/{collector,recycler,admin,public}
├── components/                ui.jsx primitives, StatusBadge, PhotoUpload, LocationPicker,
│                              PriceChart, MaterialIcon, LanguageSwitcher
├── i18n/                      en.json, ta.json (identical key sets)
├── utils/                     format.js (₹, kg, dates), db.js (Dexie), sync.js
└── styles/global.css          the whole design system
```

**Data flow:** page → `useFetch(() => service.call(), deps)` → axios (adds the JWT) → backend →
JSON → DTO-shaped state → render. Loading, empty, error and success states are handled by the
shared components, so no page silently shows a blank screen.

**Protected routes:** `ProtectedRoute` checks `AuthContext`; while the token is being restored
it shows a loading block instead of redirecting (otherwise a refresh would bounce you to login).
A 401 from any request clears the session and returns to `/login`.

---

## 11. Configuration

Everything tunable lives in `application.yml` under `circularchain.*` and can be overridden by
environment variables (12-factor style): pricing windows and thresholds, the 7% offer rule,
matching weights, ₹6/km and 1.3 road factor, 150 km cap, storage directory and limits, JWT
secret and TTL, CORS origins, seed accounts.

---

## 12. If you have five minutes before a viva

1. `Geo` is pure maths: haversine + road factor.
2. `PriceStatsService` is percentiles + a documented tolerance.
3. `RecyclerMatcher` filters, normalises, weights, sorts, explains.
4. `HandoverService` locks one row, writes four records, commits.
5. `client_uuid` + unique constraints make retries safe.
6. JWT + URL rules + ownership checks protect data.
