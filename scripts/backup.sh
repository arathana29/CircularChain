#!/usr/bin/env bash
# Nightly database backup for the CircularChain Docker stack.
#
#   ./scripts/backup.sh                 # uses docker-compose.yml
#   COMPOSE_FILE=docker-compose.prod.yml ./scripts/backup.sh
#
# Writes backups/circularchain-YYYYmmdd-HHMMSS.sql.gz and prints a checksum.
# Photos are NOT in the database: back up the uploads volume separately (the
# script does that too when it can reach the container).
#
# A backup that cannot be restored is not a backup. Run scripts/restore.sh
# into a scratch database at least once and read docs/BACKUP.md.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

COMPOSE_FILE="${COMPOSE_FILE:-docker-compose.yml}"
DB_USER="${DB_USER:-circularchain}"
DB_NAME="${DB_NAME:-circularchain}"
STAMP="$(date +%Y%m%d-%H%M%S)"
OUT_DIR="$ROOT/backups"
SQL_FILE="$OUT_DIR/circularchain-$STAMP.sql.gz"
PHOTO_FILE="$OUT_DIR/uploads-$STAMP.tar.gz"

mkdir -p "$OUT_DIR"

echo "==> Dumping database '$DB_NAME' as '$DB_USER' ($COMPOSE_FILE)"
docker compose -f "$COMPOSE_FILE" exec -T db \
  pg_dump --username "$DB_USER" --dbname "$DB_NAME" \
  --format=plain --no-owner --no-privileges \
  | gzip -9 > "$SQL_FILE"

# A zero-length or header-only dump means the backup silently failed.
if [ ! -s "$SQL_FILE" ] || ! gzip -t "$SQL_FILE" 2>/dev/null; then
  echo "ERROR: backup file is empty or corrupt: $SQL_FILE" >&2
  rm -f "$SQL_FILE"
  exit 1
fi

echo "==> Verifying the dump contains the schema"
if ! gzip -dc "$SQL_FILE" | grep "CREATE TABLE" > /dev/null; then
  echo "ERROR: dump has no CREATE TABLE statement: $SQL_FILE" >&2
  exit 1
fi

echo "==> Archiving uploaded photos"
if ! docker compose -f "$COMPOSE_FILE" exec -T backend \
      tar -czf - -C /app uploads > "$PHOTO_FILE"; then
  echo "WARNING: photo archive failed; the database backup is still valid." >&2
  rm -f "$PHOTO_FILE"
fi

( cd "$OUT_DIR" && sha256sum "$(basename "$SQL_FILE")" > "$(basename "$SQL_FILE").sha256" )
[ -f "$PHOTO_FILE" ] && ( cd "$OUT_DIR" && sha256sum "$(basename "$PHOTO_FILE")" >> "$(basename "$SQL_FILE").sha256" )

echo "==> Done"
ls -lh "$OUT_DIR" | tail -5
echo
echo "Old backups are NOT deleted automatically. Keep at least 30 days off-host."
