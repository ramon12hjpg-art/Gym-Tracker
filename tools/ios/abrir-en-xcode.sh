#!/usr/bin/env bash
# Genera el proyecto de Xcode de Gym Tracker y lo abre (solo Mac). Desde Xcode se instala en el
# iPhone con tu Apple ID normal (Xcode es la herramienta oficial de Apple).
#
# Uso:
#   bash tools/ios/abrir-en-xcode.sh                                   # genera y abre
#   bash tools/ios/abrir-en-xcode.sh --bundle-id com.ramon.gymtracker.ana   # cambia el ID del paquete
#   bash tools/ios/abrir-en-xcode.sh --sin-abrir                       # solo genera (lo usa GitHub)
#
# El ID del paquete elegido se guarda en ios/.bundle-id (no se sube a git) para que no cambie al
# actualizar: si cambiara, el iPhone lo tomaría como otra app y no vería los datos de la anterior.
set -euo pipefail

OPEN=1
NEW_ID=""
while [ $# -gt 0 ]; do
  case "$1" in
    --bundle-id) NEW_ID="${2:-}"; shift 2 ;;
    --sin-abrir) OPEN=0; shift ;;
    *) echo "Opción desconocida: $1"; exit 1 ;;
  esac
done

cd "$(dirname "$0")/../../ios"

if ! command -v xcodegen >/dev/null; then
  echo "Falta XcodeGen. Instálalo con:  brew install xcodegen"
  exit 1
fi

if [ -n "$NEW_ID" ]; then
  if ! printf '%s' "$NEW_ID" | grep -Eq '^[A-Za-z][A-Za-z0-9-]*(\.[A-Za-z][A-Za-z0-9-]*)+$'; then
    echo "ID no válido: usa letras, números y puntos, por ejemplo com.ramon.gymtracker.ana"
    exit 1
  fi
  if [ -f .bundle-id ] && [ "$(cat .bundle-id)" != "$NEW_ID" ]; then
    echo "Aviso: cambias el ID de $(cat .bundle-id) a $NEW_ID. El iPhone lo instalará como otra app,"
    echo "sin los datos de la anterior. Si ya tienes datos, exporta antes un respaldo en Ajustes de la app."
  fi
  printf '%s\n' "$NEW_ID" > .bundle-id
fi
[ -f .bundle-id ] || printf '%s\n' "com.ramon.gymtracker" > .bundle-id
BUNDLE_ID="$(tr -d '[:space:]' < .bundle-id)"

# Proyecto local: el de GitHub más el ID del paquete y la firma automática con tu Apple ID.
cat > local.yml <<YAML
include:
  - project.yml
targets:
  GymTracker:
    settings:
      base:
        PRODUCT_BUNDLE_IDENTIFIER: $BUNDLE_ID
        CODE_SIGN_STYLE: Automatic
  GymTrackerTests:
    settings:
      base:
        PRODUCT_BUNDLE_IDENTIFIER: $BUNDLE_ID.tests
        CODE_SIGN_STYLE: Automatic
YAML

xcodegen generate --spec local.yml
grep -q "PRODUCT_BUNDLE_IDENTIFIER = $BUNDLE_ID;" GymTracker.xcodeproj/project.pbxproj || {
  echo "El proyecto no tomó el ID del paquete $BUNDLE_ID"
  exit 1
}
echo "Proyecto listo (ID del paquete: $BUNDLE_ID)."
if [ "$OPEN" = 1 ]; then
  open GymTracker.xcodeproj
  echo "En Xcode: elige tu equipo en Signing & Capabilities, tu iPhone arriba y presiona el botón de Play."
fi
