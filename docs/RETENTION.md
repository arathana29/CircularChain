# Retention and deletion rules

Retention is enforced by two mechanisms:

1. **Database constraints** — the ledger and handover history cannot be edited or deleted by
   the application.
2. **Scheduled cleanup** — `RetentionService` runs nightly at 02:30 server time
   (`circularchain.retention-cron`, default `0 30 2 * * *`).

The scheduled method does no database work itself. Every step is a separate
`@Transactional` method on `RetentionOperations`, which Spring calls through its proxy. This
matters: calling a transactional method from inside the same class would skip the proxy and
run with no transaction.

Every step is wrapped in its own `try/catch`. One failing step is logged and the other steps
still run. Each step logs its own count:

```
Retention step 'refresh tokens' finished: 12 rows
Retention step 'abandoned uploads' failed. Other steps continue.
```

All periods are configuration, not code. Set them with environment variables.

| Data | Default | Variable | Deleted by |
| --- | --- | --- | --- |
| Refresh tokens | until expiry (14 days) | `JWT_REFRESH_DAYS` | `RetentionOperations` |
| Audit events | 730 days | `AUDIT_RETENTION_DAYS` | `RetentionOperations` |
| Data requests | 365 days | `DATA_REQUEST_RETENTION_DAYS` | `RetentionOperations` |
| Uploads never attached to a lot | 48 hours | `UNATTACHED_MEDIA_RETENTION_HOURS` | `RetentionOperations` |
| Lot photos (orphaned) | 365 days | `MEDIA_RETENTION_DAYS` | `RetentionOperations` |
| Account data | while the account exists | — | Erasure request only |
| Ledger entries | permanently | — | Never |
| Handover records | permanently | — | Never |
| Price records | permanently | — | Admin decision, not automatic |

A value of `0` or less disables that step. A test profile can disable a step without code
changes.

---

## 1. What the nightly job does

* **Refresh tokens**: deletes rows whose `expires_at` is in the past. A revoked but unexpired
  token stays until it expires, so a replay attempt is still detectable as a revocation.
* **Audit events**: deletes rows older than `AUDIT_RETENTION_DAYS`. The append-only trigger is
  disabled for that one statement and re-enabled in a `finally` block, inside the same
  transaction. Nothing else in the application may delete audit rows.
* **Abandoned uploads**: deletes a stored file that was never attached to a lot and is older
  than `UNATTACHED_MEDIA_RETENTION_HOURS`. The `media_record` row becomes a tombstone
  (`deleted_at` set), so an old signed link returns 404.
* **Orphan media**: deletes files older than `MEDIA_RETENTION_DAYS` that no lot references.
* **Data requests**: deletes completed `data_request` rows older than
  `DATA_REQUEST_RETENTION_DAYS`.

Each media step handles at most 200 rows per run, so one large cleanup cannot hold a
transaction for a long time. The next night continues where it stopped.

A failure is logged and does not stop the application. Check the log weekly; a job that fails
every night is a silent retention breach.

```bash
docker compose logs --since 24h backend | grep Retention
```

---

## 2. What is never deleted

* `ledger_entry` — the earnings history. One row per completed handover, plus adjustments.
  A database trigger blocks `DELETE` and `UPDATE`. A unique index allows one handover link per
  row.
* `handover` — the record of both parties' confirmation, weight, price and payment state.
* `lot_event` — the journey history used to resolve disputes.

Disputes are resolved by an administrator adding an **adjustment** ledger entry, never by
editing history. The adjustment is audited.

---

## 3. Erasure requests

An erasure request does not delete financial rows. It:

1. replaces the name with a pseudonym;
2. replaces the phone with a non-routable placeholder so the number can be reused;
3. clears collector village/city/district/state and latitude/longitude, recycler contact
   person/address/city/district/state, and lot address/city/district/state/latitude/longitude/
   notes; recycler latitude/longitude remain because the database columns are non-null and
   the account is deactivated;
4. deletes the account's photos: the files are removed from disk, the `media_record` row gets
   a `deleted_at` tombstone, and the lot and item photo paths are cleared;
5. increments `tokenVersion` and revokes refresh tokens;
6. sets `anonymised_at` and deactivates the account;
7. writes a `data_request` row and an audit event.

Ledger and handover rows stay, linked to the pseudonymised account. They no longer identify
the person. This is the documented limit of erasure: one user's request must not rewrite
another user's earnings. Legal review must confirm that this approach is acceptable.

Photos may still exist in a database backup taken before the request. See section 4.

---

## 4. Backups

Deleting a row does not delete it from older backups. Set a backup retention (for example 30
daily and 12 monthly), and let old archives expire on their own schedule. Document that
window in the privacy notice. See [BACKUP.md](BACKUP.md).

---

## 5. Verification

The retention steps are covered by the build and by
`MediaOwnershipTest`/`PaymentLifecycleTest` for the data they touch. The nightly schedule was
not triggered against a live database in this environment: doing so would change real rows.

Before launch, run one manual trigger on a scratch database and compare row counts. Do not
shorten retention to seconds "just to see it work" on a database that holds real records.
