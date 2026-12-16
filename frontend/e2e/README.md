# Browser tests (Playwright)

These tests drive the running CircularChain app in real Chrome.

## Start the app first

From the project root:

```bash
docker compose --profile ai up --build -d
```

The app must be reachable at <http://localhost:8081>. To use another URL set `E2E_BASE_URL`.

## Run the tests

```bash
cd frontend
npm ci
npm run test:e2e
```

The config uses the Chrome channel already installed on this machine (`channel: 'chrome'`), so
no browser download is needed. To run one file:

```bash
npx playwright test e2e/auth.spec.js
npx playwright test e2e/workflow.spec.js
npx playwright test e2e/smoke.spec.js
```

## What the tests cover

* `auth.spec.js` — demo login for collector, recycler and admin; role-based redirects;
  admin management pages; mobile menu navigation at 390px.
* `smoke.spec.js` — landing page language switch and empty-login validation.
* `workflow.spec.js` — full flow in serial order:
  1. Register a new collector and recycler through the UI, approve the recycler as admin,
     and set the recycler's buying prices through the API.
  2. Collector uploads `fixtures/pcb.png` (a generated photo, not a dataset image), sees the
     real `etid-v1` suggestion, confirms it, creates a lot, then corrects the material to
     Cable and selects the fresh recycler.
  3. Recycler sends an offer, accepts the lot and submits the handover.
  4. Collector confirms the handover.
  5. Recycler records a UPI payment and the collector confirms receipt.
  6. Offline PWA/IndexedDB: the shell loads offline, a lot is queued in IndexedDB, reload
     keeps it, a forced 500 keeps it with a retry message, retry syncs once, and replaying
     the same `clientUuid` creates no duplicate.

## Test data

* Demo accounts are only used to log in and view pages. The admin login approves the new test
  recycler; it does not change existing demo accounts or lots.
* Each run creates two isolated test accounts and one completed transaction, plus one offline
  lot, under those new accounts. There is no delete API, so these records stay. Do not run
  the suite repeatedly if you want a clean demo database.
* Registration is rate-limited to 5 requests per minute per IP. One run uses 2 registrations;
  wait about a minute before another run.
* Registration numbers are generated from the current time. If a test fails before it stores
  the account numbers, a retry creates new accounts.

## Artifacts

On failure, Playwright keeps a screenshot and trace. Remove `frontend/test-results` and
`frontend/playwright-report` after you read them.
