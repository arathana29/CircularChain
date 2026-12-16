#!/usr/bin/env bash
# Restores a CircularChain database backup.
#
#   ./scripts/restore.sh backups/circularchain-20260101-023000.sql.gz circularchain_restore_check
#
# The target database must already exist and must NOT be the live database
# unless you pass --force. The safe drill is to restore into a scratch
# database, count the rows, then drop the scratch database.
#
#   docker compose exec db createdb -U circularchain circularchain_restore_check
#   ./scripts/restore.sh backups/circularchain-...sql.gz circularchain_restore_check
set -euo pipefail

if [ $# -lt 2 ]; then
  echo "Usage: $0 <backup.sql.gz> <target-database> [--force]" >&2
  exit 2
fi

DUMP="$1"
TARGET="$2"
FORCE="${3:-}"
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

COMPOSE_FILE="${COMPOSE_FILE:-docker-compose.yml}"
DB_USER="${DB_USER:-circularchain}"
LIVE_DB="${DB_NAME:-circularchain}"

[ -f "$DUMP" ] || { echo "ERROR: no such file: $DUMP" >&2; exit 1; }
gzip -t "$DUMP" || { echo "ERROR: $DUMP is not a valid gzip file" >&2; exit 1; }

if [ "$TARGET" = "$LIVE_DB" ] && [ "$FORCE" != "--force" ]; then
  echo "REFUSING to overwrite the live database '$LIVE_DB' without --force." >&2
  echo "Restore into a scratch database first." >&2
  exit 1
fi

if [ -f "$DUMP.sha256" ]; then
  echo "==> Checking checksum"
  ( cd "$(dirname "$DUMP")" && sha256sum -c "$(basename "$DUMP").sha256" )
fi

echo "==> Restoring '$DUMP' into '$TARGET'"
# ON_ERROR_STOP makes psql fail loudly instead of half-restoring.
gzip -dc "$DUMP" | docker compose -f "$COMPOSE_FILE" exec -T db \
  psql --username "$DB_USER" --dbname "$TARGET" \
       --set ON_ERROR_STOP=1 --quiet

echo "==> Row counts"
docker compose -f "$COMPOSE_FILE" exec -T db \
  psql --username "$DB_USER" --dbname "$TARGET" --set ON_ERROR_STOP=1 -c "
    select 'account' as table_name, count(*) from account
    union all select 'lot', count(*) from lot
    union all select 'handover', count(*) from handover
    union all select 'ledger_entry', count(*) from ledger_entry
    union all select 'audit_event', count(*) from audit_event
    order by 1;"

echo "==> Done. The application is NOT restarted by this script."
