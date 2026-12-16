# Backup and restore

Two things must be backed up:

1. **PostgreSQL** — accounts, lots, handovers, ledger entries, prices, audit events.
2. **The uploads volume** — the original lot photos.

The ledger is append-only and cannot be deleted by the application. Losing it means losing
financial history, so treat the database backup as the most important file on the server.

> **Verification status (10 December 2026, updated):** the drill was run for real on a local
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

A backup on the same disk is not a backup. Copy `backups/` to object storage or another
machine after every run, for example:

```bash
aws s3 sync backups/ s3://your-bucket/circularchain/ --exclude '*.log'
```

Encrypt the copies at rest and restrict access. The database contains phone numbers,
locations and photos of people's workplaces.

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

## 6. What the backup does not include

* `.env` — store the secrets in a password manager. Without `JWT_SECRET`, existing sessions
  become invalid, which is acceptable; without `DB_PASSWORD` the database cannot start.
* TLS certificates — they can be reissued.
* Docker images — they can be rebuilt from git.
