# Demo checklist and video plan

Aim for **10–12 minutes**. Do a full rehearsal first; the only thing that usually breaks a
live demo is an empty price window or a forgotten login.

## Before you present

- [ ] Stack started: `docker compose --profile ai up --build -d` → <http://localhost:8081> opens.
- [ ] `GET /api/health` returns `{"status":"UP","database":"UP"}`.
- [ ] All four services are healthy (`docker compose --profile ai ps`).
- [ ] A lot you can hand over exists, or create one during the demo (30 seconds).
- [ ] Browser zoom 100 %, one extra tab with the admin login ready.
- [ ] Phone/hotspot ready if you want to show offline mode (turn Wi-Fi off, not airplane mode
      with devtools closed — devtools → Network → Offline is more reliable).
- [ ] Keep this file open on a second screen.

## Demo accounts

These are the demo accounts from the README. All PINs are six digits.

| Role | Phone | PIN |
| --- | --- | --- |
| Collector | 9876543210 | 123456 |
| Recycler | 9876500001 | 123456 |
| Admin | 9000000000 | 432100 |

Other seeded demo recyclers use phone `9876500002`, `9876500003` and `9876500004`
with PIN `123456`. Demo logins appear only in a development build with
`VITE_SHOW_DEMO_LOGINS=true`.

---

## Script

### 1. Landing page (45 s)
Open `/`. Point out: problem statement, three-step explanation, "How it works", language
selector. Switch to **தமிழ்** and back — the whole UI changes instantly.

### 2. Collector logs in (30 s)
`9876543210` / `123456` → dashboard. Say out loud: phone + six-digit PIN, BCrypt hash, JWT.
Show total earned, active lots, quick actions, recent lots.

### 3. Price intelligence (1.5 min)
Open **Price check** → choose **PCB** → city *Coimbatore*. Explain:
25th/75th percentile of sourced prices, 30-day window widening to 90, midpoint, trend, sample
count. Enter an offer of `150` → the **−7 % warning** appears ("below the market range").
Then choose **Aluminium** to show the honest empty state: no sourced data → no invented number;
demo values are labelled SIMULATED in a separate block.

### 4. Create a lot (2 min)
**New lot** → material PCB → take/upload a photo (or drop an image) → weight `12.5` →
**Use my location** (or type a city) → create. Show the success toast and the new lot in
**My lots**.

### 5. Offline mode (1.5 min)
DevTools → Network → **Offline**. Create another lot. It shows **"Saved on phone"** and the
lot appears in My lots with a local badge. Go back online → the queue syncs automatically →
status becomes **"Synced"** only after the server confirms. Mention `client_uuid` prevents
duplicates if the sync retries.

### 6. Matching (2 min)
Open the lot → **Find recycler**. Walk down the cards: distance (estimated road km), price/kg,
gross, transport cost (₹6/km), **net return**, reliability, quantity fit, score.
Read an explanation sentence aloud. Point at a recycler whose minimum quantity is higher →
**"suitable for pooling"** instead of being rejected.

### 7. Select and hand over (2 min)
Select the top recycler → status **Matched**. Log out → log in as recycler `9876500001` /
`123456`.
**Incoming lots** → the lot is there with photo, weight, collector city. Send an offer, then
accept it.
Open **Confirm handover** → actual weight `12.2`, final price `210`, payment mode UPI →
confirm. The lot waits for the collector to confirm the weight and price.

### 8. Collector's earnings (1 min)
Back as collector → open the lot → **Confirm weight and price**. The lot becomes
**Completed** and one ledger entry is written.
As recycler, **Record payment** (UPI, PAID, reference), then back as collector → **I
received this payment**. Point out the **Receipt confirmed** badge.
Open **Earnings**: total, pending, ledger rows. Open the lot → **journey timeline** SYNCED →
MATCHED → HANDED_OVER → COMPLETED with timestamps.
Refresh the page — the numbers persist (real database, not local state).

### 9. Admin (1.5 min)
Log in `9000000000` / `432100`. Dashboard counters → **Recyclers** → approve a pending one
(it now becomes eligible for matching) → **Prices** → add a price **marked SOURCED** with a
source and date → return to Price check and show that the range changed.
Mention: admin accounts cannot be created by public registration.

### 10. Safety card (30 s)
Collector → **Safety** → battery card → **Read aloud** (Web Speech API). Show what happens
when no voice is available (message instead of silence).

### 11. Engineering close (1 min)
Terminal:
```bash
cd backend && mvn test        # full suite, including the 10-thread concurrency test
```
Show `HandoverConcurrencyTest` passing. Then `docker compose config` (or the running stack) and
the CI badge on GitHub.

---

## Video plan (screen recording)

| Time | Shot |
| --- | --- |
| 0:00–0:20 | Title slide: name, problem, one-sentence solution |
| 0:20–1:00 | Landing page + Tamil switch |
| 1:00–2:30 | Collector login, dashboard |
| 2:30–4:00 | Price check: range, trend, low-offer warning, honest empty state |
| 4:00–6:00 | New lot with photo + location; offline lot and sync |
| 6:00–7:30 | Matches: net return maths, pooling flag, explanation |
| 7:30–9:00 | Recycler accept + confirm handover (ledger) |
| 9:00–10:00 | Earnings + journey timeline |
| 10:00–11:00 | Admin approval + sourced price update |
| 11:00–12:00 | Safety read-aloud, `mvn test` output, architecture slide |

Recording tips: 1080p, browser only (no desktop), enlarge the cursor, narrate the *why* not
the *what*, and record the offline segment twice — it is the most impressive and the most
fragile.

---

## Questions examiners usually ask

1. **Why percentiles and not an average?** Outliers (one panic price) distort an average; the
   25th–75th band describes the normal range.
2. **Why not machine learning for prices?** You cannot collect enough labelled data; a
   documented rule is explainable and auditable. ML is used nowhere to invent prices.
3. **What if two recyclers confirm at once?** `SELECT … FOR UPDATE` serialises them; the
   second sees COMPLETED and gets 409. Proven by a 10-thread test.
4. **How do you prevent duplicate lots offline?** A client-generated UUID with a unique
   database constraint; the retry returns the existing lot.
5. **Why can't a collector see another collector's earnings?** Every query filters by the
   authenticated collector id, not by an id sent from the browser.
6. **How does a recycler become visible in matching?** Admin approval sets `authorized`; only
   then is it eligible, and it must also accept every material in the lot.
