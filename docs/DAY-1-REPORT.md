# CircularChain — Day 1 Report (Reconstructed Baseline)

Date: 2026-12-17 (reconstructed during Day 6).

This file was missing from the workspace when Day 6 documentation was reviewed. It is a short,
honest record reconstructed from the existing code and earlier project documents. It does not
claim new test results for Day 1.

## Baseline delivered before Day 2

- Project structure: Spring Boot backend with PostgreSQL/Flyway, React/Vite frontend, Docker
  Compose files, AI inference service and documentation.
- Database migrations `V1`–`V8` created the core schema, reference data, authentication,
  handover, geography, media/AI and audit/consent structures.
- Collector flow: registration/login, lot creation with photo, price check, matching,
  recycler selection, handover confirmation, earnings and offline lot capture.
- Recycler flow: login, incoming lots, offers, accept/reject, handover submission, payment
  record and buying prices.
- Admin flow: dashboard, recycler approval, materials, prices, users and transactions.
- Security baseline: role-based access, JWT authentication, BCrypt PIN hashing, signed media
  URLs, ownership checks and append-only audit/ledger protections.
- English/Tamil keyed UI and a demo-data profile were present.

## Verification history

Day 1 verification details are recorded in the existing project history and later reports,
including `docs/FINAL-REPORT.md`, `docs/CHANGELOG.md` and the Day 2–6 reports. Day 6 did not
re-run a separate Day 1 test set. Current Day 6 results are in `docs/DAY-6-REPORT.md`.
