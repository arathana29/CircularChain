# Day 5 Report — Full Application Quality Assurance and Demo Readiness

> **Day 6 update:** seven wrong Tamil collector terms and four inconsistent Tamil ledger terms
> were fixed. English/Tamil parity is now 810 keys each with no placeholder mismatches. Native
> Tamil review is still pending. See `docs/DAY-6-REPORT.md` for the final QA report.

Date: 2026-12-16

## 1. Features inspected

- Collector: login/logout, dashboard, new lot, photo upload, AI suggestion, material correction, My Lots, lot details, edit, edit history, matching, selection, cancellation, handover, earnings, receipt, offline sync.
- Recycler: login/logout, dashboard, incoming lots, search/filter/sort/clear, lot details, offer, accept/reject, handover submit, payment, transaction history, private record access.
- Admin: login/logout, dashboard, user activation/deactivation, recycler approval/rejection, materials, prices, transactions, audit log, ledger adjustment.
- Security: ownership checks, role boundaries, direct URL access, invalid tokens, cross-user access, media URLs, duplicate requests, lifecycle transitions, stale-version protection, append-only records.
- Localisation: English/Tamil key and placeholder parity, layout at 390/768/1024/1280 px.
- Infrastructure: Docker Compose, health checks, Flyway, database.

## 2. Admin actions tested through the browser

- User activation and deactivation: WORKING AND VERIFIED.
- Self-deactivation blocked: WORKING AND VERIFIED.
- Wrong-role access to admin pages blocked: WORKING AND VERIFIED.
- Material create, edit, validation, refresh, deactivation: WORKING AND VERIFIED.
- Price create/update, validation, refresh, deactivation: WORKING AND VERIFIED.
- Recycler approval and rejection with persistence after refresh: WORKING AND VERIFIED.
- Ledger adjustment with confirmation and duplicate-request protection: WORKING AND VERIFIED.
- Audit log viewing: WORKING AND VERIFIED.

## 3. Full role-based regression results

- Playwright suite: 23 tests passed, 0 failed.
- Collector workflow, including offline sync and replay idempotency: WORKING AND VERIFIED.
- Recycler workflow, including rejection, re-selection and handover: WORKING AND VERIFIED.
- Admin workflow: WORKING AND VERIFIED.
- Direct URL and role-boundary checks: WORKING AND VERIFIED.

## 4. Browser errors found and fixed

- Fixed sidebar overflow caused by long Tamil user role text.
- Fixed recycler dashboard button overflow caused by a long Tamil label.
- Fixed public navigation overflow on narrow screens.
- Fixed missing language switcher on recycler registration.
- Fixed Playwright error-monitor rules that used `fetch` while the browser reported `xhr`.
- Fixed Playwright heading checks for admin management pages.
- No unhandled JavaScript errors remain in the full Playwright run.

## 5. Security and API findings

- Ownership and role checks: WORKING AND VERIFIED.
- Invalid or expired tokens redirect to login: WORKING AND VERIFIED.
- Cross-user lot and transaction access returns not found: WORKING AND VERIFIED.
- Ledger adjustment requires a selected recycler and a non-zero amount: WORKING AND VERIFIED.
- Duplicate adjustment requests are idempotent; conflicting reuse is rejected: WORKING AND VERIFIED.
- Stale-version protection for lot editing is covered by backend tests: WORKING AND VERIFIED.
- Ledger, audit and edit-history records remain append-only: WORKING AND VERIFIED.

## 6. Ledger adjustment recommendation

Current implementation allows adjustments when a lot has a selected recycler. It does not require `COMPLETED`. Allowed statuses are effectively `MATCHED`, `HANDED_OVER`, `PENDING_CONFIRMATION`, `COMPLETED` and `DISPUTED` where selection remains.

Advantages of completed-only adjustments:
- Simpler financial reporting.
- Avoids changing in-flight handover values.

Advantages of dispute-resolution adjustments:
- Allows correction during disputes without cancelling the handover.
- Keeps the ledger as the single source of truth for corrections.

Recommendation: keep the current behaviour unless product requirements say otherwise. The exact decision needed is whether finance requires completed-only corrections or permits dispute-resolution corrections.

## 7. English/Tamil findings

- Automated key parity: 803 keys in each language, no missing or extra keys.
- Placeholder parity: 0 mismatches.
- Tamil layout issues found and fixed in sidebar and recycler dashboard.
- Native Tamil validation: NOT PERFORMED. Human review is still required for wording, tone and terminology.

Screens and strings requiring human review:
- Recycler dashboard long labels.
- Admin material and price forms.
- Audit and ledger wording.
- All Tamil error messages.

## 8. Responsive checks

- Checked at 390, 768, 1024 and 1280 px.
- English and Tamil checked.
- Fixed overflow in public navigation, sidebar and recycler dashboard.
- Remaining visual review should focus on data-heavy tables on 390 px.

## 9. Performance and reliability findings

- No unnecessary duplicate submissions found in tested flows.
- Offline queue stores lots in IndexedDB and retries after reconnect.
- Session persists after refresh.
- Docker restart behaviour not changed; volumes preserve data.
- Large image upload handled by existing signed media URLs.

## 10. Backend, frontend, Playwright and Python test results

- Backend Maven tests: 114 passed, 0 failed, 0 errors.
- Frontend unit tests: 41 passed, 0 failed.
- Production frontend build: passed.
- Playwright suite: 23 passed, 0 failed.
- Python inference tests: 12 passed, 0 failed.
- Docker Compose config: valid.

## 11. Docker and database health

- All four containers healthy.
- `/api/health` reports database UP.
- Flyway reports version 11.
- Application opens at `http://localhost:8081`.

## 12. Data-preservation confirmation

- No `docker compose down -v` was run.
- No demo data was reset, truncated or deleted.
- No Flyway migration was edited.
- Only additive code and documentation changes were made.

## 13. Remaining limitations

- Tamil copy needs native-speaker review.
- AI inference requires the optional `ai` profile and model files.
- Payments are recorded, not processed.
- Offline lots need location before matching.

## 14. Recommended Day 6 priorities

- Native Tamil review.
- End-to-end demo rehearsal.
- Backup and restore drill.
- Final documentation polish.
EOF
echo done