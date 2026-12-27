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
Crear el administrador desde el navegador de la PC, sin escribir la contraseña en comandos:
`ssh -L 8090:127.0.0.1:8090 USUARIO@IP`, luego
`journalctl -u pocketbase --no-pager | grep -o 'http://127.0.0.1:8090/_/#/pbinstall/[^ ]*' | tail -1`
y abrir ese enlace (si expiró, `sudo systemctl restart pocketbase` genera otro). Antes de correr
`setup.sh`: `sudo timedatectl set-timezone America/Mexico_City` para que el respaldo sea a las 4:00
hora local.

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
Hecho el 2026-12-25 (pasos 1 a 4):
- Ubuntu Server 26.04.1, usuario `ramon26r40`, Wi-Fi `192.168.1.89`, zona horaria
  `America/Mexico_City`. Acceso por SSH con la llave de la PC.
- Disco WDC de 2 TB formateado ext4 con etiqueta `respaldos`, montado en `/mnt/respaldos`
  (`nofail` en `/etc/fstab`).
- `setup.sh` con PocketBase 0.40.6: servicio activo, respaldo diario a las 4:00 (probado a mano:
  `/mnt/respaldos/pocketbase/2026-12-25_1906`), batería en modo conservación, actualizaciones
  automáticas. Superusuario creado desde el navegador con un túnel
  (`ssh -L 8090:127.0.0.1:8090 ...` y el enlace `pbinstall` de `journalctl -u pocketbase`).

- Tailscale 1.106.6 conectado a la cuenta del usuario: `gymserver`, `100.107.224.71`. Desactivar
  "key expiry" de `gymserver` en login.tailscale.com/admin/machines.

Etapa 3a (app 1.7.0): migración de cuentas en `pb_migrations/`. Para aplicarla en la laptop:
`scp -r server USUARIO@IP:~/` y `cd ~/server && sudo PB_VERSION=0.40.6 ./setup.sh` (respalda antes y
reinicia PocketBase). Luego `sudo tailscale funnel --bg 8090` → `https://gymserver.tailff5fa0.ts.net`.
El panel de administrador queda bloqueado desde internet (`superuserIPs` = 127.0.0.1); se usa con el
túnel SSH.

**Aplicado el 2026-12-25:** migración de cuentas activa (respaldo previo `2026-12-25_2008`) y Funnel
encendido en `https://gymserver.tailff5fa0.ts.net`. Funnel sí envía `X-Forwarded-For` (en `_logs`
aparece la IP real como `userIP`), así que el límite de peticiones y el bloqueo del panel usan la IP
del cliente. Ya llegan escaneos automáticos de bots (p. ej. `/storage/logs/laravel.log`): es normal
en una dirección pública y responden 404.

**Etapa 4, parte 1 (app 1.9.0), aplicada el 2026-12-26:** `1766800000_seguir_y_rutinas.js` (bio,
`follows`, `routines`) y `pb_hooks/rutinas.pb.js` (contador de copias), con respaldo previo
`2026-12-25_2144`. Probado con dos cuentas de prueba que después se borraron.

**Etapa 4, parte 2 (app 1.10.0), aplicada el 2026-12-26:** `1766900000_entrenamientos_y_me_gusta.js`
(`posts`, `likes`) y política de privacidad actualizada, con respaldo previo `2026-12-25_2215`.
Probado con dos cuentas de prueba que después se borraron.

**Rangos (app 1.15.0):** `1767300000_rangos.js` (campo `ranks` en `users`) y política de privacidad
actualizada. Probado en un servidor desechable (el dueño escribe, otro no puede, límite de tamaño,
vaciar con null).

**Publicaciones (app 1.14.0), aplicada el 2026-12-26:** `1767200000_publicaciones.js` y política de
privacidad actualizada, con respaldo previo `2026-12-25_2330`. Probado con una cuenta de prueba que
después se borró.

**Foto de perfil (app 1.12.0), aplicada el 2026-12-26:** `1767100000_foto_de_perfil.js` y política de
privacidad actualizada, con respaldo previo `2026-12-25_2302`. Probado con una cuenta de prueba que
después se borró. Las fotos quedan en `/opt/pocketbase/pb_data/storage`.

**Etapa 4, parte 3 (app 1.11.0), aplicada el 2026-12-26:** `1767000000_comentarios_y_retos.js`
(`comments`, `challenges`, `challenge_members`) y política de privacidad actualizada, con respaldo
previo `2026-12-25_2242`. Probado con dos cuentas de prueba que después se borraron.

**Google (app 1.8.0, aplicado el 2026-12-25):** `pb_hooks/google.pb.js` en `/opt/pocketbase/pb_hooks`
(respaldo previo `2026-12-25_2052`). Lleva el ID de cliente web de Google Cloud; si se cambia, hay
que cambiarlo también en la app (`AccountRules.GOOGLE_WEB_CLIENT_ID`).
Desde la app de iPhone 0.20.0 el hook acepta una lista (`GOOGLE_CLIENT_IDS`); cuando exista el ID de
cliente de iOS se agrega ahí (y en `GoogleAuth.iosClientID`) y se vuelve a copiar el hook. Con solo el
ID web se comporta igual que antes, así que no hace falta copiarlo todavía.
**2026-12-26:** con el ID de cliente de iOS, copiado a `/opt/pocketbase/pb_hooks` y PocketBase reiniciado (el anterior quedó en `~/google.pb.js.anterior`). Probado: el endpoint responde y rechaza tokens falsos.

**Páginas públicas (2026-12-25):** `pb_public/` (inicio, privacidad y estilo) en `/opt/pocketbase/pb_public`.
Google Cloud las usa como página principal y política de privacidad de la app publicada.
