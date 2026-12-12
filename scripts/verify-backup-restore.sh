#!/usr/bin/env bash
# Proves backup → restore on a disposable MySQL 8.4 container (never production).
# Requires Docker. Uses the local Compose MySQL only as the dump source when available;
# otherwise seeds a temporary source database with a trivial schema.
#
# Usage (from repo root):
#   ./scripts/verify-backup-restore.sh

set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
WORK="$(mktemp -d "${TMPDIR:-/tmp}/kainazi-restore-XXXXXX")"
SOURCE_NAME="kainazi-verify-src-$$"
TARGET_NAME="kainazi-verify-tgt-$$"
NETWORK="kainazi-verify-net-$$"
DUMP="$WORK/sample.sql.gz"

cleanup() {
  docker rm -f "$SOURCE_NAME" "$TARGET_NAME" >/dev/null 2>&1 || true
  docker network rm "$NETWORK" >/dev/null 2>&1 || true
  rm -rf "$WORK"
}
trap cleanup EXIT

echo "Creating disposable MySQL 8.4 source/target containers..."
docker network create "$NETWORK" >/dev/null
docker run -d --name "$SOURCE_NAME" --network "$NETWORK" \
  -e MYSQL_ROOT_PASSWORD=verifyroot \
  -e MYSQL_DATABASE=kainazi \
  -e MYSQL_USER=kainazi \
  -e MYSQL_PASSWORD=verify-pass \
  mysql:8.4 >/dev/null
docker run -d --name "$TARGET_NAME" --network "$NETWORK" \
  -e MYSQL_ROOT_PASSWORD=verifyroot \
  -e MYSQL_DATABASE=kainazi \
  -e MYSQL_USER=kainazi \
  -e MYSQL_PASSWORD=verify-pass \
  mysql:8.4 >/dev/null

wait_ready() {
  local name="$1"
  for _ in $(seq 1 90); do
    # Wait until auth + schema init finished (ping alone is too early).
    if docker exec "$name" mysql -uroot -pverifyroot -e "SELECT 1" kainazi >/dev/null 2>&1; then
      return 0
    fi
    sleep 2
  done
  echo "MySQL container $name did not become ready" >&2
  exit 1
}

wait_ready "$SOURCE_NAME"
wait_ready "$TARGET_NAME"

echo "Seeding source with a marker table..."
docker exec -i "$SOURCE_NAME" mysql -uroot -pverifyroot kainazi <<'SQL'
CREATE TABLE restore_marker (
  id INT PRIMARY KEY,
  note VARCHAR(64) NOT NULL
);
INSERT INTO restore_marker (id, note) VALUES (1, 'backup-restore-ok');
SQL

echo "Taking logical dump..."
docker exec -e MYSQL_PWD=verify-pass "$SOURCE_NAME" \
  mysqldump -u kainazi --single-transaction --routines --triggers --hex-blob --no-tablespaces kainazi \
  | gzip -c >"$DUMP"

echo "Restoring into empty target..."
gunzip -c "$DUMP" | docker exec -i -e MYSQL_PWD=verify-pass "$TARGET_NAME" \
  mysql -u kainazi kainazi

NOTE="$(docker exec -e MYSQL_PWD=verify-pass "$TARGET_NAME" \
  mysql -N -u kainazi kainazi -e "SELECT note FROM restore_marker WHERE id = 1;")"

if [[ "$NOTE" != "backup-restore-ok" ]]; then
  echo "Restore verification FAILED (got: '$NOTE')" >&2
  exit 1
fi

echo "Restore verification PASSED on disposable MySQL 8.4 (marker row present)."
echo "Dump exercised: $DUMP (removed on exit)."
echo "Operator next step: run the same dump/restore path against a staging clone of production data."
