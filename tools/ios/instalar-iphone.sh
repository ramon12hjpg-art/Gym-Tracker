#!/usr/bin/env bash
# Instala Gym Tracker en un iPhone por cable desde macOS o Linux.
# Requisito: xtool  (macOS: brew install xtool-org/tap/xtool ; Linux: ver docs/IOS.md)
#            y en Linux también usbmuxd.
# Uso, con el iPhone conectado y desbloqueado:   bash tools/ios/instalar-iphone.sh [ruta/opcional.ipa]
set -euo pipefail

URL="https://github.com/ramon12hjpg-art/Gym-Tracker/releases/download/ios-latest/GymTracker.ipa"
IPA="${1:-}"

if ! command -v xtool >/dev/null; then
  echo "Falta xtool."
  echo "  macOS: brew install xtool-org/tap/xtool"
  echo "  Linux: descarga xtool-\$(uname -m).AppImage de https://github.com/xtool-org/xtool/releases/latest a /usr/local/bin/xtool"
  exit 1
fi
export APPIMAGE_EXTRACT_AND_RUN=1

if [ -z "$IPA" ]; then
  IPA="$(mktemp -d)/GymTracker.ipa"
  echo "Descargando la última versión de la app..."
  curl -fL "$URL" -o "$IPA"
fi
[ -f "$IPA" ] || { echo "No encuentro $IPA"; exit 1; }

if ! xtool auth status 2>/dev/null | grep -qi 'logged in'; then
  echo "Inicia sesión con TU Apple ID. Si no pagas el programa de desarrollador de Apple, elige 1 (Password)."
  xtool auth login
fi

xtool install --usb "$IPA"

echo
echo "Listo. La primera vez, en el iPhone:"
echo "  - Ajustes > General > VPN y gestión de dispositivos: confía en tu Apple ID."
echo "  - Si lo pide: Ajustes > Privacidad y seguridad > Modo de desarrollador."
echo "Con un Apple ID gratuito la app dura 7 días; vuelve a correr el script para renovarla."
