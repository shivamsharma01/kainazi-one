#!/usr/bin/env bash
# Logical MySQL backup compatible with the Compose MySQL service in this repository.
# Usage (from repo root, with Compose MySQL running):
#   ./scripts/backup-mysql.sh [output-dir]
#
# Defaults to ./backups/mysql. Does not upload off-host; schedule/cloud sync is operator-owned.

set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
OUT_DIR="${1:-$ROOT/backups/mysql}"
STAMP="$(date -u +%Y%m%dT%H%M%SZ)"
COMPOSE_FILE="${COMPOSE_FILE:-docker-compose.yml}"
SERVICE="${MYSQL_SERVICE:-mysql}"
DB_NAME="${MYSQL_DATABASE:-kainazi}"
DB_USER="${MYSQL_USER:-kainazi}"
DB_PASSWORD="${MYSQL_PASSWORD:-}"

if [[ -z "$DB_PASSWORD" ]]; then
  if [[ -f "$ROOT/.env" ]]; then
    # shellcheck disable=SC1091
    set -a
    source "$ROOT/.env"
    set +a
    DB_PASSWORD="${MYSQL_PASSWORD:-}"
    DB_NAME="${MYSQL_DATABASE:-$DB_NAME}"
    DB_USER="${MYSQL_USER:-$DB_USER}"
  fi
fi

if [[ -z "$DB_PASSWORD" ]]; then
  echo "MYSQL_PASSWORD is required (export it or provide .env)." >&2
  exit 1
fi

mkdir -p "$OUT_DIR"
OUT_FILE="$OUT_DIR/${DB_NAME}-${STAMP}.sql.gz"

echo "Creating logical dump of database '$DB_NAME' via Compose service '$SERVICE'..."
# Password is passed via env inside the container; it is not echoed.
docker compose -f "$ROOT/$COMPOSE_FILE" exec -T \
  -e MYSQL_PWD="$DB_PASSWORD" \
  "$SERVICE" \
  mysqldump -u "$DB_USER" --single-transaction --routines --triggers --hex-blob --no-tablespaces "$DB_NAME" \
  | gzip -c >"$OUT_FILE"

# Restrictive permissions on backup artifacts
chmod 600 "$OUT_FILE"
echo "Wrote $OUT_FILE"
echo "NOTE: A backup is not verified until a restore has been tested. See scripts/verify-backup-restore.sh"
