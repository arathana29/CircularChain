# API reference

Base URL: `http://localhost:8080` (direct) or `/api` through the Vite/nginx proxy.

All responses are JSON. Authenticated calls need `Authorization: Bearer <token>`.
Errors use one shape:

```json
{ "timestamp": "2026-12-05T09:31:00Z", "status": 409, "code": "CONFLICT",
  "message": "This lot has already been handed over.", "path": "/api/lots/12" }
```

| Status | Meaning in this API |
| --- | --- |
| 200 | OK |
| 201 | Created (registration, lot, price, material) |
| 400 | Validation failed (`VALIDATION_ERROR`) |
| 401 | Missing/expired token or wrong PIN |
| 403 | Authenticated but wrong role, or account deactivated |
| 404 | Not found — also used when a resource belongs to someone else |
| 409 | Business rule conflict (duplicate phone, illegal status change, already handed over) |
| 429 | Too many attempts, including a temporary lock after repeated wrong PINs |
| 413/415 | Photo too large / wrong type |

---

## Authentication — `/api/auth`

| Method | Path | Role | Body / notes |
| --- | --- | --- | --- |
| POST | `/register` | public | `{name, phone, pin, city?, district?, state?, preferredLanguage?}` → 201 `{token, user}`. Role is always COLLECTOR. |
| POST | `/recycler/register` | public | `{name, phone, pin, authorizationNo, city, ...}` → 201, account starts **unverified**. |
| POST | `/login` | public | `{phone, pin}` → `{token, refreshToken, user}`. New accounts use six digits; a legacy four-digit PIN is accepted once and then must be changed. Five wrong PINs lock the account for a short time. |
| POST | `/refresh` | public | `{refreshToken}` → a new token pair. Reusing a rotated token revokes every session for the account. |
| POST | `/logout` | public | `{refreshToken}` → revokes that refresh token. |
| POST | `/logout-all` | any | revokes all refresh tokens for the current account. |
| POST | `/change-pin` | any | `{currentPin, newPin}` → `{token, refreshToken, user}`. New PIN must be six digits. |
| GET | `/me` | any | current profile |

Demo accounts in the README use six-digit PINs: collector `9876543210` / `123456`, recycler
`9876500001` / `123456`, admin `9000000000` / `432100`.

`user` = `{id, role, phone, name, preferredLanguage, collectorId?, recyclerId?, authorized?, active}`.

---

## Materials — `/api/materials`

| Method | Path | Role | Notes |
| --- | --- | --- | --- |
| GET | `` | public | active materials, ordered by name |
| GET | `/{id}` | public | one material |

Material: `{id, code, name, description, icon, hazardous, safetyNote, active}`.

---

## Prices — `/api/prices`

| Method | Path | Role | Notes |
| --- | --- | --- | --- |
| GET | `/{materialId}?city=Coimbatore&offer=195` | public | rule-based range |

Response highlights: `available`, `reliable`, `lowerPrice`, `upperPrice`, `midpoint`,
`sampleCount`, `windowDays` (30 or 90), `trend` (`UP`/`FLAT`/`DOWN`), `trendPercent`,
`sources[]`, `locationScope`, `offerDeviationPercent`, `offerBelowMarket`, `offerMessage`,
and — only when no sourced data exists — `demoSamples[]` + `demoNote` (SIMULATED).

---

## Lots — `/api/lots` (COLLECTOR)

| Method | Path | Notes |
| --- | --- | --- |
| POST | `` | `{clientUuid, materialId, estimatedWeightKg, latitude?, longitude?, address?, city?, notes?, photoPath?, items?}` → 201. Repeating a `clientUuid` returns the existing lot. |
| GET | `` | the logged-in collector's lots |
| GET | `/{id}` | detail incl. items, selected recycler, handover, journey, `editable`, `editBlockReason`, `editVersion`, `editHistory` |
| PUT | `/{id}` | safe collector edit: `{materialId, estimatedWeightKg, latitude?, longitude?, address?, city?, district?, state?, notes?, reason?, expectedVersion, requestId, confirmMaterialChange?}`. Allowed only for the owning collector on a single-item `SYNCED` lot with no selected recycler, offers, non-`SYNCED` journey events, handover, payment or ledger rows. A material change needs `confirmMaterialChange: true`. Returns 409 for `LOT_NOT_EDITABLE`, `STALE_LOT_VERSION`, `MATERIAL_CONFIRMATION_REQUIRED` or `EDIT_REQUEST_CONFLICT`; a repeated identical `requestId` returns the existing edit without new history. |
| POST | `/sync` | `{lots:[…]}` offline queue; per-lot result `{clientUuid, status, lotId?, message?}` with `synced`/`failed` counts |
| GET | `/{id}/matches` | ranked recyclers + `locationAvailable`, `message` |
| GET | `/{id}/journey` | status timeline |
| POST | `/{id}/select-recycler` | `{recyclerId}` → status MATCHED |
| DELETE | `/{id}/selection` | undo a selection before handover |

---

## Recycler — `/api/recycler` (RECYCLER)

| Method | Path | Notes |
| --- | --- | --- |
| GET | `/lots` | lots assigned to me (filter `?status=`) |
| GET | `/lots/{id}` | one assigned lot |
| POST | `/lots/{id}/accept` | status → HANDED_OVER (awaiting confirmation) |
| POST | `/lots/{id}/reject` | `{reason?}` → REJECTED |
| POST | `/lots/{id}/offer` | `{pricePerKg, note?}` |
| POST | `/lots/{id}/confirm-handover` | `{actualWeightKg, finalPricePerKg, paymentMode, notes?}` → handover + ledger, status COMPLETED |
| GET | `/transactions` | the logged-in recycler's own handovers and payment records |
| GET | `/profile` | profile + accepted materials and buying prices |
| PUT | `/materials` | `{materials:[{materialId, pricePerKg}], minQuantityKg?}` |
| GET | `/stats` | dashboard counters |

---

## Ledger — `/api/ledger` (COLLECTOR)

| Method | Path | Notes |
| --- | --- | --- |
| GET | `` | entries for the logged-in collector |
| GET | `/summary` | `totalEarned`, `pendingEstimated`, `completedTransactions`, `activeLots` |

---

## Uploads — `/api/uploads`

| Method | Path | Notes |
| --- | --- | --- |
| POST | `/images` | multipart field `file`; JPEG/PNG/WebP ≤ 5 MB → `{path, url}` |

Photos are private. There is no public `/uploads` route. `url` is a signed, short-lived
`/api/media` link. Before the photo is attached to a lot, the link is bound to the uploader's
account (`u=`). After attach, it is bound to the lot (`l=`). A tampered or expired link returns
403, and an unattached preview link stops working after attach.

---

## Admin — `/api/admin` (ADMIN only)

| Method | Path | Notes |
| --- | --- | --- |
| GET | `/dashboard` | platform counters + recent activity |
| GET | `/recyclers` | all recyclers with verification state |
| PUT | `/recyclers/{id}/approve` | sets authorised = true |
| PUT | `/recyclers/{id}/reject` | `{reason?}` |
| PUT | `/recyclers/{id}` | edit details / activate / deactivate |
| GET | `/users` | collectors + recyclers |
| PUT | `/users/{id}/active` | `{active: true|false}` |
| GET | `/materials` | including inactive |
| POST | `/materials` | create material |
| PUT | `/materials/{id}` | edit / deactivate |
| GET | `/prices` | price records with kind, source, date |
| POST | `/prices` | `{materialId, pricePerKg, location, kind, source, sourceDate}` |
| GET | `/lots` | every lot |
| GET | `/lots/{id}` | one lot with its existing ledger entries (for adjustment context) |
| GET | `/transactions` | handovers + ledger |
| POST | `/ledger/adjustment` | `{lotId, amount, reason, requestId}` → new `ADJUSTMENT` row; `requestId` makes retries idempotent; audit event written |
| GET | `/audit?page=0&size=20` | paginated audit events, newest first |
| GET | `/flagged` | low-offer / suspicious transactions |

---

## Health

`GET /api/health` → `{status: "UP", database: "UP"}` — used by Docker/uptime checks.

---

## Example: the golden path with curl

```bash
# 1. login
TOKEN=$(curl -s -X POST localhost:8080/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"phone":"9876543210","pin":"123456"}' | jq -r .token)

# 2. create a lot
UUID=$(uuidgen)
LOT=$(curl -s -X POST localhost:8080/api/lots \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d "{\"clientUuid\":\"$UUID\",\"materialId\":5,\"estimatedWeightKg\":12.5,
       \"latitude\":11.0168,\"longitude\":76.9558,\"city\":\"Coimbatore\"}" | jq .id)

# 3. price range and matches
curl -s "localhost:8080/api/prices/5?city=Coimbatore&offer=180" | jq
curl -s "localhost:8080/api/lots/$LOT/matches" -H "Authorization: Bearer $TOKEN" | jq

# 4. select the top recycler, then let the recycler confirm
curl -s -X POST "localhost:8080/api/lots/$LOT/select-recycler" \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"recyclerId":1}'
```
