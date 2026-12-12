#!/usr/bin/env bash
# Archive local shipping-label / Tag Loop workbook storage.
# LabelStorage holds both shipping PDFs and Tag Loop xlsx under KAINAZI_SHIPPING_STORAGE.
#
# Usage:
#   KAINAZI_SHIPPING_STORAGE=./.data/shipping-labels ./scripts/backup-files.sh [output-dir]
# Compose prod volume example:
#   ./scripts/backup-files.sh ./backups/files --compose-volume kainazi_shipping_labels

set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
OUT_DIR="${1:-$ROOT/backups/files}"
STAMP="$(date -u +%Y%m%dT%H%M%SZ)"
COMPOSE_VOLUME=""

shift || true
while [[ $# -gt 0 ]]; do
  case "$1" in
    --compose-volume)
      COMPOSE_VOLUME="${2:-}"
      shift 2
      ;;
    *)
      echo "Unknown argument: $1" >&2
      exit 1
      ;;
  esac
done

mkdir -p "$OUT_DIR"
OUT_FILE="$OUT_DIR/shipping-storage-${STAMP}.tar.gz"

if [[ -n "$COMPOSE_VOLUME" ]]; then
  echo "Archiving Docker volume '$COMPOSE_VOLUME'..."
  docker run --rm \
    -v "${COMPOSE_VOLUME}:/data:ro" \
    -v "$OUT_DIR:/out" \
    alpine:3.20 \
    tar -czf "/out/$(basename "$OUT_FILE")" -C /data .
  chmod 600 "$OUT_FILE"
  echo "Wrote $OUT_FILE"
  exit 0
fi

STORAGE_DIR="${KAINAZI_SHIPPING_STORAGE:-$ROOT/.data/shipping-labels}"
if [[ ! -d "$STORAGE_DIR" ]]; then
  echo "Storage directory not found: $STORAGE_DIR" >&2
  echo "Set KAINAZI_SHIPPING_STORAGE or pass --compose-volume <name>." >&2
  exit 1
fi

echo "Archiving filesystem storage at $STORAGE_DIR..."
tar -czf "$OUT_FILE" -C "$STORAGE_DIR" .
chmod 600 "$OUT_FILE"
echo "Wrote $OUT_FILE"
echo "NOTE: Restore files only after DB restore when object keys must match DB rows. See docs/operations.md"
