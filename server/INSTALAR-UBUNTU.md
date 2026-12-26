# Instalar Ubuntu Server en la laptop (borra Windows)

Guía para dejar la laptop Lenovo solo con Ubuntu Server 26.04 LTS, lista para el servidor de Gym Tracker.
Tiempo aproximado: 1 hora. **Todo lo que hay en la laptop se borra**, así que empieza por el paso 0.

## Qué necesitas
- La laptop conectada al cargador.
- Una memoria USB de 4 GB o más (la ISO pesa 2.7 GB). **Se borra.**
- Tu PC con Windows, para preparar la USB.
- **Un cable de red de la laptop al módem durante la instalación (obligatorio en la práctica).** El
  instalador descarga el arranque (GRUB/shim) al final; sin internet la instalación falla o queda
  sin arranque. El Wi-Fi de esta laptop no funciona en el instalador (ver "Si algo sale mal").
  Después de instalar se configura el Wi-Fi y el cable ya no hace falta.

## 0. Respaldar lo que quieras conservar
1. Copia a otro lado (USB, disco externo, Google Drive) los archivos de la laptop que quieras guardar:
   Documentos, Fotos, Descargas, Escritorio, partidas de juegos, etc.
2. **El disco duro de 2 TB (WDC) también se va a borrar** más adelante (se usará para los respaldos del
   servidor). Si tiene algo tuyo, respáldalo también.
3. Si usas alguna cuenta solo en esa laptop (contraseñas guardadas en el navegador, etc.), revisa
   que estén en tu cuenta de Google/Microsoft o en otro equipo.

## 1. Descargar Ubuntu Server (en tu PC)
1. Entra a **ubuntu.com/download/server** y descarga **Ubuntu Server 26.04 LTS** (archivo `.iso`,
   unos 2.7 GB). LTS significa que recibe actualizaciones de seguridad durante años.
2. Descarga **Rufus** de **rufus.ie** (la versión "portable" no se instala).

## 2. Crear la USB de instalación (en tu PC)
1. Conecta la USB y abre Rufus.
2. **Dispositivo:** tu USB (revisa que sea la correcta; se borra).
3. **Elección de arranque:** botón *Seleccionar* y elige el `.iso` de Ubuntu.
4. **Esquema de partición:** GPT. **Sistema destino:** UEFI.
5. Botón *Empezar*. Si pregunta el modo, elige **Escribir en modo Imagen ISO (recomendado)**.
6. Espera a que diga *Preparado* y cierra Rufus.

## 3. Arrancar la laptop desde la USB
1. Apaga la laptop por completo y conecta la USB.
2. Enciéndela y presiona varias veces **F12** (en algunas Lenovo es **Fn + F12**) para abrir el menú
   de arranque. Si no aparece, apágala y usa el **botón Novo**: un agujerito o botón pequeño en un
   costado (se presiona con un clip) → *Boot Menu*.
3. Elige la USB (suele llamarse como la marca de la memoria o "EFI USB Device").
4. En el menú negro elige **Try or Install Ubuntu Server** y espera.

> Si dice que el arranque seguro (Secure Boot) lo impide: entra a la BIOS (**F2** o **Fn + F2** al
> encender, o botón Novo → *BIOS Setup*) y en *Security* desactiva **Secure Boot**, guarda con F10
> y repite. Normalmente no hace falta: Ubuntu funciona con Secure Boot activado.

## 4. Instalar
Muévete con las flechas, **Espacio** para marcar y **Enter** para aceptar.

1. **Idioma:** Español.
2. **Teclado:** *Spanish (Latin American)*. Pruébalo escribiendo la ñ y la @.
3. **Tipo de instalación:** *Ubuntu Server* (no la versión "minimized").
4. **Red:** con el cable conectado, `enp2s0` debe mostrar **DHCPv4** y una dirección como
   `192.168.1.91`. **No continúes sin dirección.** Si no aparece sola: selecciona la tarjeta →
   *Edit IPv4* → *Automatic (DHCP)* → *Save*. Aparece el aviso "WiFi support packages will be
   installed in the target system": es bueno, deja listo el Wi-Fi para después.
5. **Proxy:** déjalo vacío. **Mirror (servidor de descarga):** el que propone
   (`mx.archive.ubuntu.com`); espera a que diga *This mirror location passed tests* (2–5 min).
6. **Almacenamiento — el paso importante:**
   - Elige **Usar un disco entero** (*Use an entire disk*).
   - **El instalador propone el disco equivocado** (el WDC de 1.819T). Cámbialo en la lista al
     **KINGSTON SA400S37240G** (223.570G). **No elijas el WDC.** Si dudas, toma foto y mándamela.
   - Deja marcado *Configurar este disco como un grupo LVM*.
   - **No marques** *Cifrar con LUKS*: el servidor pediría una contraseña cada vez que se reinicie
     y no volvería solo después de un apagón.
   - En el resumen revisa que el Kingston tenga `/boot/efi`, `/boot` y `/`, y que el WDC diga
     *existing, already formatted as ntfs, not mounted*; confirma **Continuar**. Aquí se borran Windows y Kali.
7. **Perfil:**
   - Tu nombre: el que quieras.
   - **Nombre del servidor:** `gymserver`
   - **Nombre de usuario:** por ejemplo `ramon` (minúsculas, sin acentos).
   - **Contraseña:** una que no olvides. **Anótala en un lugar seguro**; no me la compartas.
8. **Ubuntu Pro:** *Skip for now* (no hace falta).
9. **SSH:** marca **Install OpenSSH server** (con Espacio). No importes identidad. Esto permite que
   la configures desde tu PC.
10. **Snaps destacados:** no marques ninguno; continúa.
11. Espera a que termine (10–30 min). Cuando aparezca **Reboot Now**, **antes de reiniciar**
    comprueba el arranque: **Ctrl + Alt + F2** y `ls /target/boot/efi/EFI` debe mostrar `BOOT` y
    `ubuntu`. Si sale vacío, la instalación no tuvo internet: no reinicies, revisa la red y repite.
    Vuelve con **Ctrl + Alt + F1**, elige **Reboot Now** y **quita la USB** cuando lo pida.

## 5. Primer inicio
1. Al terminar de arrancar verás `gymserver login:`. Escribe tu usuario y tu contraseña (la
   contraseña no se ve mientras la escribes; es normal).
2. Actualiza el sistema:
   ```bash
   sudo apt update && sudo apt full-upgrade -y
   ```
3. Mira la dirección de la laptop en tu red:
   ```bash
   ip -4 addr | grep inet
   ```
   Es la que empieza con `192.168.` (o `10.`). **Mándame esa dirección y tu nombre de usuario.**
4. Desde aquí todo se hace por SSH desde la PC: `ssh USUARIO@IP` en PowerShell.

## 6. Wi-Fi, tapa y arranque
En esta laptop (Qualcomm QCA9377) el Wi-Fi viene **bloqueado por software** (`rfkill`); por eso el
instalador daba `scan failed -100`. El driver sí viene incluido.

1. Desbloquear: `sudo apt install -y rfkill && sudo rfkill unblock wifi` (el estado se conserva al
   reiniciar).
2. Crear `/etc/netplan/60-wifi.yaml` con `sudo nano` (la contraseña la escribe el usuario):
   ```yaml
   network:
     version: 2
     wifis:
       wlp1s0:
         dhcp4: true
         optional: true
         access-points:
           "NOMBRE_DE_LA_RED":
             password: "CONTRASEÑA"
   ```
   Luego `sudo chmod 600 /etc/netplan/60-wifi.yaml && sudo netplan apply` y comprobar con
   `ip -4 -br addr`.
3. Tapa cerrada sin suspender (también lo hace `setup.sh`): archivo
   `/etc/systemd/logind.conf.d/tapa.conf` con `[Login]` y `HandleLidSwitch=ignore`,
   `HandleLidSwitchExternalPower=ignore`, `HandleLidSwitchDocked=ignore`.
4. Quitar del menú de arranque las entradas viejas: `sudo efibootmgr` y borrar las de Windows y
   Kali con `sudo efibootmgr -b NNNN -B`. Ubuntu debe quedar primero en `BootOrder`.
5. Prueba final: `sudo reboot`, desconectar el cable y entrar por SSH a la dirección del Wi-Fi.

## Siguiente
Pasos 2 a 5 de `server/README.md`: acceso por SSH con llave, disco de respaldos, PocketBase y
Tailscale Funnel.

## Si algo sale mal
- **No arranca desde la USB:** prueba otro puerto USB o vuelve a crearla con Rufus.
- **Wi-Fi: `scan failed -100` en el instalador:** es el bloqueo `rfkill`. Usa el cable y configura
  el Wi-Fi después (paso 6).
- **El instalador se reinicia en bucle con `Server in ERROR state but no error received`:** la
  instalación falló. **Ctrl + Alt + F2** y
  `sudo grep -iE "error|fail" /var/log/installer/curtin-install.log | tail -n 30`. Si dice que
  `apt-get update` falló al instalar `grub-efi-amd64`/`shim-signed`, faltó internet: reinicia y
  repite con el cable.
- **Al elegir el disco en el menú de arranque vuelve al menú:** el Kingston no tiene arranque
  (`EFI` vacío) porque la instalación no tuvo internet. Reinstala con el cable.
- **Internet desde el celular por USB (anclaje):** el Redmi aparece como `usb0` pero no recibió
  dirección por DHCP; mejor usar cable.
- **Pantalla negra después de reiniciar:** espera 2 minutos; si sigue, toma foto y mándamela.
- **Te equivocaste de disco antes de confirmar:** elige *Atrás*; nada se borra hasta confirmar.
