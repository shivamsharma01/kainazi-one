#!/usr/bin/env bash
# Restore a gzipped logical dump created by backup-mysql.sh into a target MySQL.
# DESTROYS existing objects in the target database for that schema.
#
# Usage:
#   ./scripts/restore-mysql.sh path/to/dump.sql.gz
#
# Safety: refuses to run unless CONFIRM_RESTORE=YES is set. Prefer a disposable
# database (see verify-backup-restore.sh) before touching production.

set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
DUMP="${1:-}"
COMPOSE_FILE="${COMPOSE_FILE:-docker-compose.yml}"
SERVICE="${MYSQL_SERVICE:-mysql}"
DB_NAME="${MYSQL_DATABASE:-kainazi}"
DB_USER="${MYSQL_USER:-kainazi}"
DB_PASSWORD="${MYSQL_PASSWORD:-}"

if [[ -z "$DUMP" || ! -f "$DUMP" ]]; then
  echo "Usage: CONFIRM_RESTORE=YES $0 path/to/dump.sql.gz" >&2
  exit 1
fi

if [[ "${CONFIRM_RESTORE:-}" != "YES" ]]; then
  echo "Refusing restore without CONFIRM_RESTORE=YES" >&2
  exit 1
fi

if [[ -z "$DB_PASSWORD" && -f "$ROOT/.env" ]]; then
  # shellcheck disable=SC1091
  set -a
  source "$ROOT/.env"
  set +a
  DB_PASSWORD="${MYSQL_PASSWORD:-}"
  DB_NAME="${MYSQL_DATABASE:-$DB_NAME}"
  DB_USER="${MYSQL_USER:-$DB_USER}"
fi

if [[ -z "$DB_PASSWORD" ]]; then
  echo "MYSQL_PASSWORD is required." >&2
  exit 1
fi

echo "Restoring '$DUMP' into database '$DB_NAME' on Compose service '$SERVICE'..."
gunzip -c "$DUMP" | docker compose -f "$ROOT/$COMPOSE_FILE" exec -T \
  -e MYSQL_PWD="$DB_PASSWORD" \
  "$SERVICE" \
  mysql -u "$DB_USER" "$DB_NAME"

echo "Restore finished. Run application health checks and spot-check critical tables before serving traffic."
