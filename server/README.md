# Servidor de Gym Tracker (laptop)

Servidor de la futura red social (etapas 3 a 5 del `docs/ROADMAP.md`). Corre en una laptop Lenovo
con **Ubuntu Server 26.04 LTS** y **PocketBase**. La app sigue funcionando sin él: el servidor solo
guarda lo que cada persona decida publicar. El diseño de datos está en `docs/SOCIAL.md`.

| Pieza | Dónde |
|---|---|
| Sistema y PocketBase | SSD, `/opt/pocketbase` (datos en `pb_data/`) |
| Respaldos diarios (4:00, 30 días) | Disco duro WDC de 2 TB, `/mnt/respaldos/pocketbase/<fecha>` |
| Acceso desde internet | Tailscale Funnel (HTTPS, sin abrir puertos del módem) |

## 1. Instalar Ubuntu Server (lo hace el usuario)
Guía paso a paso en [`INSTALAR-UBUNTU.md`](INSTALAR-UBUNTU.md): respaldo previo, USB con Rufus,
instalar **en el SSD Kingston** sin cifrado y **con cable de red**, marcar "Install OpenSSH server",
nombre de equipo `gymserver`. No elegir el disco WDC de 2 TB. Después: Wi-Fi, tapa y arranque
(paso 6 de la guía).

**Hecho el 2026-12-25:** Ubuntu Server 26.04.1 instalado, usuario `ramon26r40`, Wi-Fi en
`192.168.1.89` (DHCP del módem; conviene reservarla en el módem), tapa sin suspender, entradas
viejas de arranque borradas. El WDC de 2 TB sigue con su NTFS sin tocar.

## 2. Acceso por SSH desde la PC (con llave, sin compartir contraseñas)
En la PC (PowerShell): `ssh-keygen -t ed25519` y luego
`type $env:USERPROFILE\.ssh\id_ed25519.pub | ssh USUARIO@IP "mkdir -p ~/.ssh && cat >> ~/.ssh/authorized_keys"`.

## 3. Disco de respaldos (se hace junto con el usuario, borra ese disco)
1. `lsblk -o NAME,SIZE,MODEL` y confirmar cuál es el WDC de 2 TB (era `sda`).
2. Solo si está vacío o ya respaldado: `sudo mkfs.ext4 -L respaldos /dev/sdX1` (crear la partición
   con `sudo fdisk /dev/sdX` si no tiene).
3. `sudo mkdir -p /mnt/respaldos` y agregar a `/etc/fstab`:
   `LABEL=respaldos /mnt/respaldos ext4 defaults,nofail 0 2`; luego `sudo mount -a`.

## 4. PocketBase y ajustes de la laptop
Copiar esta carpeta (`scp -r server USUARIO@IP:~/`) y en la laptop:
```bash
cd ~/server && sudo PB_VERSION=<última versión de github.com/pocketbase/pocketbase/releases> ./setup.sh
```
Instala PocketBase (verificando su checksum) como servicio, el respaldo diario, la tapa cerrada sin
suspender, el modo conservación de batería y actualizaciones de seguridad automáticas.
Crear el administrador: `sudo -u pocketbase /opt/pocketbase/pocketbase superuser create CORREO`
(la contraseña la escribe el usuario).

## 5. Tailscale Funnel
```bash
curl -fsSL https://tailscale.com/install.sh | sh
sudo tailscale up            # el usuario inicia sesión con su cuenta
sudo tailscale funnel --bg 8090
```
La dirección pública queda como `https://gymserver.<red>.ts.net`; esa va en la app.

## Restaurar un respaldo
```bash
sudo systemctl stop pocketbase
sudo cp -a /opt/pocketbase/pb_data /opt/pocketbase/pb_data.antes-de-restaurar
sudo cp /mnt/respaldos/pocketbase/<fecha>/*.db /opt/pocketbase/pb_data/
sudo rsync -a /mnt/respaldos/pocketbase/<fecha>/storage/ /opt/pocketbase/pb_data/storage/
sudo chown -R pocketbase:pocketbase /opt/pocketbase && sudo systemctl start pocketbase
```

## Estado
Ubuntu instalado y accesible por SSH (paso 1). `setup.sh` aún **no se ha corrido**; escribe su
propio `gymtracker.conf` para la tapa (repite `tapa.conf`, no estorba).
