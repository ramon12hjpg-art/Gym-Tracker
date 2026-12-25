#!/usr/bin/env bash
# Respaldo diario de PocketBase al disco duro. Copia en caliente y segura de SQLite (.backup).
# Conserva 30 días. Si el disco de respaldos no está montado, no hace nada (no llena el SSD).
set -euo pipefail
SRC=/opt/pocketbase/pb_data
ROOT=/mnt/respaldos
DEST="$ROOT/pocketbase"
KEEP_DAYS=30

mountpoint -q "$ROOT" || { echo "$ROOT no está montado; respaldo omitido" >&2; exit 1; }
stamp="$(date +%F_%H%M)"
out="$DEST/$stamp"
mkdir -p "$out"
for db in data.db auxiliary.db; do
  [[ -f "$SRC/$db" ]] && sqlite3 "$SRC/$db" ".backup '$out/$db'"
done
[[ -d "$SRC/storage" ]] && rsync -a "$SRC/storage/" "$out/storage/"
sqlite3 "$out/data.db" "PRAGMA integrity_check;" | grep -qx ok || { echo "Respaldo dañado: $out" >&2; exit 1; }
# Solo borra respaldos viejos dentro de su propia carpeta y solo si el de hoy salió bien.
find "$DEST" -mindepth 1 -maxdepth 1 -type d -name '20*' -mtime +"$KEEP_DAYS" -exec rm -rf {} +
echo "Respaldo listo: $out"
