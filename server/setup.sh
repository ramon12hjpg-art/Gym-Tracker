#!/usr/bin/env bash
# Prepara la laptop (Ubuntu Server 26.04 LTS) como servidor de la red social de Gym Tracker.
# Uso:  sudo PB_VERSION=0.xx.x ./setup.sh
# Es seguro correrlo varias veces. NO formatea discos ni toca datos existentes de PocketBase.
set -euo pipefail

PB_VERSION="${PB_VERSION:?Indica la versión de PocketBase, por ejemplo: sudo PB_VERSION=0.30.0 ./setup.sh}"
PB_DIR=/opt/pocketbase
HERE="$(cd "$(dirname "$0")" && pwd)"

[[ $EUID -eq 0 ]] || { echo "Ejecuta con sudo"; exit 1; }

echo "== Paquetes y actualizaciones de seguridad automáticas"
apt-get update
apt-get install -y unzip sqlite3 rsync unattended-upgrades curl
dpkg-reconfigure -f noninteractive unattended-upgrades

echo "== Usuario y carpeta de PocketBase"
id pocketbase &>/dev/null || useradd --system --home "$PB_DIR" --shell /usr/sbin/nologin pocketbase
mkdir -p "$PB_DIR"

if [[ ! -x "$PB_DIR/pocketbase" ]] || ! "$PB_DIR/pocketbase" --version | grep -q "$PB_VERSION"; then
  echo "== Descargando PocketBase $PB_VERSION y verificando su checksum"
  tmp="$(mktemp -d)"
  base="https://github.com/pocketbase/pocketbase/releases/download/v${PB_VERSION}"
  zip="pocketbase_${PB_VERSION}_linux_amd64.zip"
  curl -fsSL -o "$tmp/$zip" "$base/$zip"
  curl -fsSL -o "$tmp/checksums.txt" "$base/checksums.txt"
  (cd "$tmp" && grep " $zip\$" checksums.txt | sha256sum -c -)
  systemctl stop pocketbase 2>/dev/null || true
  unzip -o "$tmp/$zip" pocketbase -d "$PB_DIR"
  rm -rf "$tmp"
fi
chown -R pocketbase:pocketbase "$PB_DIR"

echo "== Reglas y colecciones (migraciones de PocketBase)"
# Se aplican solas al arrancar el servicio. Antes se respalda lo que haya, si el disco está montado.
if ls "$HERE"/pb_migrations/*.js &>/dev/null; then
  if [[ -f "$PB_DIR/pb_data/data.db" ]] && mountpoint -q /mnt/respaldos && [[ -x /usr/local/bin/gymtracker-backup ]]; then
    /usr/local/bin/gymtracker-backup
  fi
  mkdir -p "$PB_DIR/pb_migrations"
  install -m 644 "$HERE"/pb_migrations/*.js "$PB_DIR/pb_migrations/"
  chown -R pocketbase:pocketbase "$PB_DIR/pb_migrations"
fi

echo "== Código del servidor (pb_hooks: inicio de sesión con Google)"
if ls "$HERE"/pb_hooks/*.pb.js &>/dev/null; then
  if grep -q '"PENDIENTE' "$HERE"/pb_hooks/*.pb.js; then
    echo "AVISO: falta el ID de cliente de Google en pb_hooks; no se instala el inicio con Google."
  else
    mkdir -p "$PB_DIR/pb_hooks"
    install -m 644 "$HERE"/pb_hooks/*.pb.js "$PB_DIR/pb_hooks/"
    chown -R pocketbase:pocketbase "$PB_DIR/pb_hooks"
  fi
fi

echo "== Páginas públicas (inicio y política de privacidad, requeridas por Google)"
if [[ -d "$HERE/pb_public" ]]; then
  mkdir -p "$PB_DIR/pb_public"
  install -m 644 "$HERE"/pb_public/* "$PB_DIR/pb_public/"
  chown -R pocketbase:pocketbase "$PB_DIR/pb_public"
fi

echo "== Servicio (arranca solo al prender la laptop; escucha solo en esta máquina)"
install -m 644 "$HERE/systemd/pocketbase.service" /etc/systemd/system/pocketbase.service
install -m 755 "$HERE/backup.sh" /usr/local/bin/gymtracker-backup
install -m 644 "$HERE/systemd/gymtracker-backup.service" /etc/systemd/system/
install -m 644 "$HERE/systemd/gymtracker-backup.timer" /etc/systemd/system/
systemctl daemon-reload
systemctl enable pocketbase
systemctl restart pocketbase   # aplica migraciones nuevas
systemctl enable --now gymtracker-backup.timer

echo "== No suspender al cerrar la tapa"
mkdir -p /etc/systemd/logind.conf.d
cat > /etc/systemd/logind.conf.d/gymtracker.conf <<'CONF'
[Login]
HandleLidSwitch=ignore
HandleLidSwitchExternalPower=ignore
HandleLidSwitchDocked=ignore
CONF
systemctl restart systemd-logind || true

echo "== Carga de batería limitada (modo conservación de Lenovo), si el equipo lo tiene"
install -m 644 "$HERE/systemd/battery-conservation.service" /etc/systemd/system/
systemctl daemon-reload
systemctl enable --now battery-conservation.service || echo "   (este modelo no tiene modo conservación)"

echo
echo "Listo. PocketBase: http://127.0.0.1:8090/_/ (solo desde la laptop)."
echo "Pendiente a mano: disco de respaldos (/mnt/respaldos) y Tailscale. Ver server/README.md."
mountpoint -q /mnt/respaldos || echo "AVISO: /mnt/respaldos no está montado; los respaldos no correrán hasta montarlo."
