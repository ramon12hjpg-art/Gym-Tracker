# Instalar Ubuntu Server en la laptop (borra Windows)

Guía para dejar la laptop Lenovo solo con Ubuntu Server 24.04, lista para el servidor de Gym Tracker.
Tiempo aproximado: 1 hora. **Todo lo que hay en la laptop se borra**, así que empieza por el paso 0.

## Qué necesitas
- La laptop conectada al cargador.
- Una memoria USB de 8 GB o más. **Se borra.**
- Tu PC con Windows, para preparar la USB.
- De preferencia, un cable de red de la laptop al módem (más estable que Wi-Fi). Si no, Wi-Fi sirve.

## 0. Respaldar lo que quieras conservar
1. Copia a otro lado (USB, disco externo, Google Drive) los archivos de la laptop que quieras guardar:
   Documentos, Fotos, Descargas, Escritorio, partidas de juegos, etc.
2. **El disco duro de 1 TB también se va a borrar** más adelante (se usará para los respaldos del
   servidor). Si tiene algo tuyo, respáldalo también.
3. Si usas alguna cuenta solo en esa laptop (contraseñas guardadas en el navegador, etc.), revisa
   que estén en tu cuenta de Google/Microsoft o en otro equipo.

## 1. Descargar Ubuntu Server (en tu PC)
1. Entra a **ubuntu.com/download/server** y descarga **Ubuntu Server 24.04 LTS** (archivo `.iso`,
   unos 3 GB). LTS significa que recibe actualizaciones de seguridad durante años.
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
4. **Red:** si conectaste el cable, ya aparece una dirección. Con Wi-Fi: elige la tarjeta
   inalámbrica, tu red y escribe la contraseña. Anota la dirección que salga (algo como
   `192.168.1.50`), aunque se puede ver después.
5. **Proxy:** déjalo vacío. **Mirror (servidor de descarga):** el que propone; continúa.
6. **Almacenamiento — el paso importante:**
   - Elige **Usar un disco entero** (*Use an entire disk*).
   - En la lista de discos elige el **SSD** (el más pequeño, normalmente de 256 o 512 GB, a veces
     dice *NVMe*). **No elijas el de 1 TB.** Si dudas, toma foto de la lista y mándamela.
   - Deja marcado *Configurar este disco como un grupo LVM*.
   - **No marques** *Cifrar con LUKS*: el servidor pediría una contraseña cada vez que se reinicie
     y no volvería solo después de un apagón.
   - En el resumen revisa que el SSD es el que se va a formatear y confirma **Continuar**. Aquí se
     borra Windows.
7. **Perfil:**
   - Tu nombre: el que quieras.
   - **Nombre del servidor:** `gymserver`
   - **Nombre de usuario:** por ejemplo `ramon` (minúsculas, sin acentos).
   - **Contraseña:** una que no olvides. **Anótala en un lugar seguro**; no me la compartas.
8. **Ubuntu Pro:** *Skip for now* (no hace falta).
9. **SSH:** marca **Install OpenSSH server** (con Espacio). No importes identidad. Esto permite que
   la configures desde tu PC.
10. **Snaps destacados:** no marques ninguno; continúa.
11. Espera a que termine (10–20 min). Cuando aparezca **Reboot Now**, elígelo y **quita la USB**
    cuando lo pida.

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
4. Por ahora **no cierres la tapa**: hasta que corramos `setup.sh`, cerrarla la suspende.

## Siguiente
Con la dirección y el usuario sigo desde tu PC con los pasos 2 a 5 de `server/README.md`:
acceso por SSH con llave, disco de respaldos, PocketBase y Tailscale Funnel.

## Si algo sale mal
- **No arranca desde la USB:** prueba otro puerto USB o vuelve a crearla con Rufus.
- **No aparece el Wi-Fi en el instalador:** conecta el cable de red; el Wi-Fi se configura después.
- **Pantalla negra después de reiniciar:** espera 2 minutos; si sigue, toma foto y mándamela.
- **Te equivocaste de disco antes de confirmar:** elige *Atrás*; nada se borra hasta confirmar.
