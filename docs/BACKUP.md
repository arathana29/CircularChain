# Backup and restore

Two things must be backed up:

1. **PostgreSQL** — accounts, lots, handovers, ledger entries, prices, audit events.
2. **The uploads volume** — the original lot photos.

The ledger is append-only and cannot be deleted by the application. Losing it means losing
financial history, so treat the database backup as the most important file on the server.

> **Day 7 verification (17 December 2026):** the uploads archive was restored into an isolated
> temporary directory and checked against a restored copy of the database in a temporary
> `postgres:16-alpine` container with tmpfs storage, no published port and no volume. Both
> archives passed SHA-256 checks. The archive has 43 file entries; the restored copy had the
> same 43 entries in the same structure. The restored database (account 79, lot 66, handover
> 40, ledger_entry 43, audit_event 1243, media_record 43, price_record 61) had 43 active media
> references, matching the 43 archive files with 0 missing files and 0 orphan files. All 43
> images decoded with Pillow (31 PNG + 12 JPEG, no failures). Live uploads and the live
> database were not touched. Off-host copy remains **NOT VERIFIED** because no authorised
> destination is configured; see section 3. See `docs/FINAL-VERIFICATION-REPORT.md`.
>
> **Day 6 verification (17 December 2026):** the drill was repeated. `scripts/backup.sh`
> wrote `backups/circularchain-20261217-094258.sql.gz` (124,261 bytes) and
> `backups/uploads-20261217-094258.tar.gz` (61,850,922 bytes), plus SHA-256 checksums. The
> SQL dump was restored into a temporary, isolated `postgres:16-alpine` container with tmpfs
> storage and no published port. Row counts and Flyway V11 matched the live database. The
> temporary container was removed. During this run a `pipefail` + `grep -q` false failure in
> `scripts/backup.sh` was found and fixed; the script now reads the full dump before checking
> for `CREATE TABLE`. See `docs/DAY-6-REPORT.md`.
>
> **Earlier verification status (10 December 2026, updated):** the drill was run for real on a local
> Docker stack. `scripts/backup.sh` wrote a gzip dump, verified that it contains `CREATE
> TABLE`, and wrote a `.sha256` file. `scripts/restore.sh` restored that dump into the
> scratch database `circularchain_restore_check` with `ON_ERROR_STOP=1`. The counts matched
> the live database: 8 lots, 2 handovers, 1 ledger entry and 6 accounts. The scratch database
> was then dropped.
>
> One environment-specific issue was seen: on Windows with Git Bash the photo-archive step
> failed because bash rewrote the container path `-C /app` into a Windows path. The same
> command with `MSYS2_ARG_CONV_EXCL='*'` produced a valid `uploads.tar.gz` containing the
> uploads directory. A Linux VM does not rewrite the argument, so the script is correct there.
> An off-host copy, a cron run and a full media restore were **not** tested.

---

## 1. Run a backup

```bash
# local stack
./scripts/backup.sh

# production stack
COMPOSE_FILE=docker-compose.prod.yml ./scripts/backup.sh
```

The script:

* writes `backups/circularchain-YYYYmmdd-HHMMSS.sql.gz`;
* fails if the archive is empty, is not valid gzip, or contains no `CREATE TABLE`;
* writes `backups/uploads-YYYYmmdd-HHMMSS.tar.gz` for the photos;
* writes a `.sha256` file for each archive.

A failed check is a failed backup. Do not ignore a warning.

---

## 2. Schedule it

Host cron, 02:00 every day:

```
0 2 * * * cd /home/ubuntu/circularchain && COMPOSE_FILE=docker-compose.prod.yml ./scripts/backup.sh >> backups/backup.log 2>&1
```

Retention: keep 30 daily, 12 monthly. The script does **not** delete old files; deleting
backups automatically without a copy is how people lose data.

---

## 3. Copy the backups off the server

**Status: NOT VERIFIED.** No authorised off-host destination (object storage, remote server
or backup service) is configured in this repository or environment. Do not use a personal
account or invent cloud credentials. A local folder is not off-host.

A backup on the same disk is not a backup. Before launch, an operator must:

1. Choose an authorised off-host destination and record its owner and access policy.
2. Configure credentials outside the repository (for example in the host's secret store,
   never in `.env` committed to Git or in documentation).
3. Copy both `backups/circularchain-*.sql.gz` and `backups/uploads-*.tar.gz` with the
   `.sha256` file after every backup run, for example:

   ```bash
   # Example only; replace with the approved destination and credentials.
   aws s3 sync backups/ s3://<approved-bucket>/circularchain/ --exclude '*.log'
   ```

4. Verify the copy at the destination, not just the upload exit code:

   ```bash
   # On the destination host or after downloading a test copy:
   sha256sum -c circularchain-<stamp>.sql.gz.sha256
   gzip -t circularchain-<stamp>.sql.gz
   tar -tzf uploads-<stamp>.tar.gz >/dev/null
   ```

5. Record a restore test from the off-host copy into an isolated scratch environment before
   relying on it. Encrypt copies at rest and restrict access. The database contains phone
   numbers, locations and photos of people's workplaces.

Do not mark off-host backup as verified until steps 1-5 have been done with an authorised
destination.

---

## 4. Restore drill (do this once, now)

Never test a restore against the live database.

```bash
# 1. Create a scratch database
docker compose -f docker-compose.prod.yml exec db \
  createdb -U circularchain circularchain_restore_check

# 2. Restore into it
COMPOSE_FILE=docker-compose.prod.yml ./scripts/restore.sh \
  backups/circularchain-20260101-020000.sql.gz circularchain_restore_check

# 3. Compare the row counts printed by the script with the live database
docker compose -f docker-compose.prod.yml exec db \
  psql -U circularchain -d circularchain -c \
  "select count(*) from ledger_entry;"

# 4. Drop the scratch database
docker compose -f docker-compose.prod.yml exec db \
  dropdb -U circularchain circularchain_restore_check
```

Record the date, the backup file and the row counts. A restore that you have not seen work
is a guess.

---

## 5. Real restore (data loss event)

1. Stop the application so no new writes arrive:
   `docker compose -f docker-compose.prod.yml stop backend frontend gateway`
2. Take a backup of the broken state first. It may still contain rows worth keeping.
3. Restore:

   ```bash
   COMPOSE_FILE=docker-compose.prod.yml ./scripts/restore.sh \
     backups/circularchain-<newest>.sql.gz circularchain --force
   ```

4. Restore the photos:

   ```bash
   docker compose -f docker-compose.prod.yml exec -T backend \
     tar -xzf - -C /app < backups/uploads-<newest>.tar.gz
   ```

5. Start the stack. Flyway checks the schema version at startup.
6. Check `/api/health`, log in as an administrator, and open one lot with a photo.

If the newest backup is corrupt, use the one before it, then reconcile the gap from the audit
log and handover records. Do not invent missing ledger rows.

---

## 5a. Full media restore drill (isolated)

Never extract the uploads archive over the live uploads directory. A safe drill is:

```bash
# 1. Check the archive and extract into a temporary directory outside the project
mkdir -p /tmp/circularchain-media-restore
tar -xzf backups/uploads-<stamp>.tar.gz -C /tmp/circularchain-media-restore

# 2. Compare archive entries with the extracted files
# 3. Restore the SQL dump into a temporary database or temporary container only
# 4. Compare media_record.storage_path, lot.photo_path and lot_item.photo_path
#    with the extracted files: 0 missing and 0 orphan files expected
# 5. Decode representative or all images with an image library
# 6. Delete only the temporary directory and temporary container
```

The Day 7 drill did this with 43 files and 43 database references: 0 missing, 0 orphan, all
images decoded. The repository contains the backup archives under `backups/`; the uploads
volume (`uploads`) must be backed up together with the database (`dbdata`).

---

## 6. What the backup does not include

* `.env` — store the secrets in a password manager. Without `JWT_SECRET`, existing sessions
  become invalid, which is acceptable; without `DB_PASSWORD` the database cannot start.
* TLS certificates — they can be reissued.
* Docker images — they can be rebuilt from git.
