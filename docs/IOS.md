# App de iPhone (iOS)

La app de Android (APK) sigue igual. La de iPhone es una app nativa aparte, en Swift con SwiftUI, en
la carpeta `ios/` de este mismo repositorio. No comparte código Kotlin; sí usa los mismos archivos de
catálogo e imágenes (`app/src/main/assets/catalog` y `exercises`), así que hay una sola fuente de
verdad para los ejercicios.

## Cómo se construye (sin Mac)

1. Cada `push` a `main` que toque `ios/`, el catálogo o el flujo, ejecuta `.github/workflows/ios.yml`
   en una Mac de GitHub Actions (gratis porque el repositorio es público).
2. El flujo genera el proyecto de Xcode con XcodeGen (`ios/project.yml`) y primero corre las pruebas
   (`ios/GymTrackerTests/`, XCTest) en un simulador de iPhone. **Si alguna falla, no se publica la IPA.**
   Prueban rachas, récords, volumen, kg/lb, rangos, "Tus datos", el ZIP y exportar e importar el
   respaldo; usan una base en memoria. En Xcode se corren con ⌘U.
3. Si pasan, compila sin firmar y empaqueta `GymTracker.ipa`.
4. La IPA se publica en *Releases › ios-latest*:
   `https://github.com/ramon12hjpg-art/Gym-Tracker/releases/download/ios-latest/GymTracker.ipa`
5. Si fallan las pruebas o la compilación, los errores salen como anotaciones del trabajo (se leen sin sesión).

## Instalación para cualquier persona

Ver la sección "Instalar en iPhone" del `README.md`. Scripts:
- `tools/ios/preparar-windows.ps1`: una vez por laptop con Windows (WSL + Ubuntu, usbipd-win,
  usbmuxd, xtool). Probado en la PC del autor.
- `tools/ios/instalar-iphone.ps1`: descarga la última IPA de Releases y la instala (`-Ipa` para un
  archivo propio). Sin iPhone conectado se detiene con un aviso claro.
- `tools/ios/instalar-iphone.sh`: macOS y Linux (requiere xtool; en Linux también usbmuxd).

- `tools/ios/abrir-en-xcode.sh`: en Mac, genera el proyecto con firma automática (`ios/local.yml`
  incluye `project.yml` y pone el ID del paquete guardado en `ios/.bundle-id`, ambos fuera de git) y lo
  abre en Xcode. `--bundle-id` cambia el ID si ya está ocupado. GitHub Actions lo prueba con `--sin-abrir`.
  Con Xcode se usa el Apple ID normal (herramienta oficial); con xtool se recomienda uno secundario.

Cada persona firma con su propio Apple ID; no se comparte ningún certificado. Guía para compartir:
`docs/Guia-instalacion-iPhone.pdf` (se regenera con `python3 tools/ios/generar-guia-pdf.py docs/Guia-instalacion-iPhone.pdf`,
requiere reportlab y las fuentes Arial/Consolas de Windows; se corrió desde WSL).

Estado: la IPA 0.2.0 compiló en GitHub Actions el 2026-12-26 (9 MB, iOS 17+). Aún no se ha probado en
un iPhone real.

## Cómo se instala por cable (Windows)

Preparado en la PC: WSL con Ubuntu, `usbipd-win` (pasa el USB a WSL), `usbmuxd`/`libimobiledevice`
y `xtool` 1.26 en `/usr/local/bin/xtool` dentro de WSL.

```powershell
powershell -ExecutionPolicy Bypass -File tools\ios\instalar-iphone.ps1
```

El script descarga la última IPA, pasa el iPhone a WSL y ejecuta `xtool install`, que **firma la IPA
con tu Apple ID** y la instala.

Lo que solo puede hacer el usuario:
- Conectar el iPhone, desbloquearlo y tocar **Confiar en esta computadora**.
- La primera vez, escribir su Apple ID en `xtool auth login` (modo *Password* si no paga el programa
  de desarrollador; xtool recomienda una cuenta secundaria porque usa accesos no oficiales).
- Activar **Ajustes › Privacidad y seguridad › Modo de desarrollador** (iOS 16+) y, tras instalar,
  confiar en su cuenta en **Ajustes › General › VPN y gestión de dispositivos**.

Con Apple ID gratuito la app caduca a los **7 días**: se vuelve a correr el script (los datos se
conservan si no se desinstala). Con el programa de pago (99 USD/año) dura un año.

Si xtool marca `AFCClient.Error.muxError`, la alternativa es usar iTunes de Windows como puente (ver
la nota en la guía de instalación de xtool).

## Qué tiene la versión 0.1.0

- Inicio: lo que toca hoy, iniciar o continuar entrenamiento, la semana y el último entrenamiento.
- Rutina semanal por día: agregar del catálogo, series objetivo, reordenar y quitar.
- Entrenamiento: series con peso, repeticiones o segundos (se rellenan con la última vez), marcar
  serie con vibración, agregar o quitar series y ejercicios, finalizar o descartar. Todo se guarda al
  instante (SwiftData).
- Historial con detalle y volumen; eliminar con confirmación.
- Catálogo de 187 ejercicios con fotos, búsqueda sin acentos y pasos.

## Google activado (0.21.0)

- ID de cliente de iOS creado el 2026-12-26 en el proyecto `gym-tracker-518902` y puesto en
  `GoogleAuth.iosClientID` y en `GOOGLE_CLIENT_IDS` del hook. El botón ya aparece. Hook instalado
  en el servidor el mismo día. Falta probar el inicio con Google en un iPhone real.

## Continuar con Google (0.20.0)

- `GoogleAuth.swift`: OAuth de Google con PKCE en la hoja segura del sistema
  (ASWebAuthenticationSession), sin dependencias. El ID token va a `/api/gym/google`, el mismo
  endpoint que Android: si la cuenta existe entra; si es nueva pide @usuario y nombre
  (`GoogleUsernameView`). El botón sale en Comunidad y en Iniciar sesión.
- **El botón no aparece mientras `GoogleAuth.iosClientID` esté vacío.** Para activarlo:
  1. En Google Cloud Console, en el mismo proyecto del ID web de Android: APIs y servicios ›
     Credenciales › Crear credenciales › ID de cliente de OAuth › tipo **iOS**. ID del paquete:
     `com.ramon.gymtracker`. Crear y copiar el ID (termina en `.apps.googleusercontent.com`).
  2. Ponerlo en `GoogleAuth.iosClientID` y agregarlo a `GOOGLE_CLIENT_IDS` en
     `server/pb_hooks/google.pb.js`.
  3. Copiar el hook a `/opt/pocketbase/pb_hooks` en el servidor y `sudo systemctl restart pocketbase`.
  No hace falta registrar el esquema de URL en el Info.plist: la hoja del sistema recibe la respuesta.

## Vez pasada, récords a mano y masas en kg (0.19.0)

- Menú de cada serie (tocar su número): además del tipo, "Igual que la vez pasada (80 kg × 8)"
  copia peso y reps (o segundos) de la misma serie del último entrenamiento con ese ejercicio, y
  "Guardar en récords" la guarda como récord.
- Récords guardados a mano (`PersonalRecord`, como `personal_records` de Android): sección
  "Guardados a mano" arriba de los récords del historial, con + para crear (ejercicio, peso, reps,
  fecha y nota de hasta 200 caracteres), tocar para editar y eliminar con confirmación. Se
  exportan e importan en el respaldo (se reemplazan solo si el respaldo trae alguno).
- Cuerpo: nueva masa libre de grasa (`leanMassPercent`). Grasa, masa libre y músculo se capturan
  en % o en kg/lb (botón junto a cada campo; convierte lo escrito con el peso del registro o el
  último) y se guardan en %. El resumen muestra la composición en % y kg (la masa libre se calcula
  como 100 − grasa si no hay dato). La gráfica solo ofrece las medidas con datos.

## Cámara de fotos de progreso y varias fotos a la vez (0.18.0)

- Botón + de Fotos: "Tomar foto" o "Elegir de la galería".
- Cámara propia (`ProgressCamera.swift`, AVFoundation): foto anterior como guía semitransparente
  (se oculta con el botón Guía), temporizador sin tiempo, 3 o 10 s (tocar el disparador durante la
  cuenta la cancela), cámara frontal o trasera. La frontal se guarda en espejo, como se ve. La foto
  pasa a "Nueva foto" para revisar fecha y nota antes de guardar. Permiso de cámara con explicación
  (`NSCameraUsageDescription`); si se niega, la pantalla lleva a Ajustes del iPhone.
- Galería: hasta 30 a la vez, sin permisos (selector del sistema). Una sola se revisa antes de
  guardar; varias se guardan directo. Cada una toma la fecha en que se tomó (EXIF); sin ese dato,
  la de hoy, y se avisa cuántas fueron.

## Tus datos y aviso de descanso (0.17.0)

- "Tus datos" (`ProfileDataView`): nombre opcional, sexo, año de nacimiento (10 a 100 años),
  estatura (100–250 cm) y peso (25–350 kg, en la unidad elegida), con las reglas de Android. Es
  obligatoria al abrir la app si falta algo; se cambia en Ajustes › Mis datos. Peso y estatura se
  guardan como registro corporal de hoy solo si cambiaron; sexo y año en el iPhone (los mismos que
  usa Rangos).
- Aviso de fin de descanso con la app en segundo plano o el iPhone bloqueado: notificación local que
  se reprograma con −15/+15 s y se cancela al saltar, finalizar o descartar. Se puede apagar en
  Ajustes.

## Ajustes: libras, respaldo, recordatorio y Face ID (0.16.0)

- Unidad de peso kg o lb (`weightUnit`). Todo se guarda en kg y se convierte solo al mostrar y al
  capturar (series, bajadas, récords, progreso, cuerpo, objetivos, rangos, Feed). Los discos de la
  calculadora siguen en kg.
- Exportar respaldo: ZIP con `data.json` en el formato de Android (formatVersion 2, ids numéricos
  propios del respaldo) y la carpeta `photos/`; se importa en Android o en otro iPhone. ZIP sin
  compresión escrito por `ZipWriter` (sin dependencias). Se comparte con la hoja del sistema.
- Recordatorio de entrenamiento a la hora elegida los días con rutina: iOS no deja revisar en segundo
  plano, así que se programan los próximos 14 días y se reprograman al abrir la app y al terminar un
  entrenamiento (si ya entrenaste hoy, no avisa).
- Bloqueo con Face ID, Touch ID o código al abrir la app o al volver después de un minuto
  (`NSFaceIDUsageDescription` en el Info.plist).

## Reordenar, pantalla encendida y subida de rango (0.15.0)

- "Reordenar ejercicios" en el entrenamiento: se arrastran; una superserie se mueve completa.
- La pantalla no se bloquea mientras el entrenamiento está abierto (Ajustes › Pantalla encendida al
  entrenar, activado por defecto).
- Aviso "Subiste de rango" en Inicio al terminar un entrenamiento, con los músculos que subieron y
  "Ver rangos". Los últimos rangos vistos se guardan en `profile.lastRanks` ("PECHO:2,…"); la primera
  vez solo se guardan.

## Nota del ejercicio y discos (0.14.0)

- Nota fija de cada ejercicio (máx. 300 caracteres), del catálogo o propio: se escribe en el
  entrenamiento o en el detalle del ejercicio y se ve cada vez que se hace. Modelo `ExercisePrefs`
  por clave.
- Calcular con discos en ejercicios con barra, barra Z, Smith o máquina: discos de 20, 15, 10, 5 y
  2.5 kg por lado más el peso vacío (barra 20 kg, Z 10 kg, máquina por lado), que se recuerda por
  ejercicio. Al abrirlo con un peso ya puesto propone los discos. La serie guarda solo el total.
- El respaldo de Android trae la nota y el peso vacío de cada ejercicio.

## Progreso por ejercicio y ejercicios propios (0.13.0)

- Gráfica por ejercicio (`ExerciseProgressView`), con las métricas de Android según el tipo: peso
  máximo, 1RM estimado (Epley) y volumen; más repeticiones y totales sin peso; mejor tiempo. Mejor
  marca, última vez, cambio desde el inicio y lista de sesiones que abre cada entrenamiento. Solo
  series efectivas marcadas. Se abre desde el detalle del ejercicio, Récords y el menú del ejercicio
  en el entrenamiento.
- Ejercicios propios (modelo `CustomExercise`): crear (desde Ejercicios o al elegir uno), editar
  nombre, grupo, tipo, equipo y foto, y archivar (nunca se borran; "Archivados" los muestra). La clave
  es `custom:` + el nombre original y no cambia, así que el historial importado de Android se enlaza.
  `Catalog.find(key)` busca en el catálogo y en los propios.
- El respaldo de Android trae los ejercicios propios (con su foto y si están archivados); se agregan
  los que falten y la rutina ya no los omite.

## Tipos de serie y superseries (0.12.0)

- Al tocar el número de una serie se elige su tipo, con los mismos nombres que Android (`kind`:
  NORMAL, WARMUP, APPROACH, DROP, REST_PAUSE, FAILURE, PR). Calentamiento (C) y aproximación (A) no
  consumen número ni cuentan para volumen, récords, rangos, retos ni estadísticas (`WorkoutSet.counts`).
- Drop set y rest-pause guardan sus etapas en el modelo `SetSegment` (como `set_segments`); cada
  bajada sugiere un 20 % menos de peso. Las etapas suman al volumen y se ven en el historial.
- Las series nuevas toman el tipo de la vez pasada.
- Superseries: "Crear superserie" vincula 2 o más ejercicios (`WorkoutExercise.supersetGroup`). Se
  muestran juntos con una barra morada; al marcar una serie la lista baja al siguiente del grupo y el
  descanso empieza al cerrar la ronda. Se puede quitar un ejercicio de la superserie.
- Las propiedades nuevas tienen valor por defecto: SwiftData migra solo y los datos se conservan.
- El respaldo de Android trae tipos, etapas y superseries.

## Mapa anatómico (0.11.0)

- `Data/Anatomy.swift` lee el mismo `catalog/anatomy.json` de Android (react-native-body-highlighter,
  MIT) con un lector propio de trazos SVG (incluye arcos, convertidos a curvas de Bézier) y lo dibuja
  con `Canvas`, sin dependencias.
- En el detalle del ejercicio: músculos principales en verde y secundarios en morado.
- En Rangos: frente y espalda con cada músculo del color de su rango (gris si no tiene).

## Fotos y rangos (0.10.0)

- Fotos de progreso: modelo `ProgressPhoto` (archivo en Documents/photos, reducido a 2000 px),
  agregar desde la galería con fecha y nota, ver con el peso más cercano (±7 días), eliminar con
  confirmación y comparar dos (antes y después, días entre ellas y cambio de peso). Se abren desde
  "Fotos" en la sección Cuerpo.
- El respaldo de Android también trae las fotos (`photos` en data.json y la carpeta `photos/` del
  ZIP). Se agregan las que faltan por nombre de archivo; nunca se borran las del iPhone.
- Rangos por músculo (`Data/Ranks.swift`): la misma fórmula, cortes, factores y colores que
  `MuscleRanks` de Android, con las series completadas de los últimos 90 días. Sexo y año de
  nacimiento se guardan solo en el iPhone (`profile.sex`, `profile.birthYear`); peso y estatura salen
  de Cuerpo. "Mostrar mis rangos en mi perfil" sube solo el número de rango de cada músculo.
- Comparar rangos desde el perfil de otra persona (solo si ella los muestra).



## Objetivos (0.9.0)

- Modelo SwiftData nuevo `Goal` (migración ligera, igual que `BodyEntry`): peso corporal, peso en
  un ejercicio o meta personal con unidad libre. El avance va de 0 a 100 % desde el valor inicial
  (sirve para subir o bajar), con el último peso o el mejor peso del ejercicio; las personales se
  actualizan a mano. Se abre desde "Objetivos" en la sección Cuerpo de Inicio.
- El respaldo de Android también trae `goals` (reemplaza los del iPhone si el respaldo trae alguno).

## Cuerpo (0.8.0)

- Modelo SwiftData nuevo `BodyEntry` (un registro por día, "yyyy-MM-dd"; peso, grasa, masa
  muscular, estatura y medidas de pecho, cintura, cadera, brazo y pierna, todos opcionales). Agregar
  una entidad es una migración ligera automática de SwiftData: los datos existentes se conservan.
- Inicio muestra el último peso; "Cuerpo" tiene el resumen (peso, cambio desde el inicio, grasa e
  IMC), una gráfica por medida (Swift Charts, incluido en iOS) y la lista para editar o eliminar.
  Guardar en un día que ya tiene registro lo completa en lugar de duplicarlo.
- Importar el respaldo de Android también trae `bodyEntries` (si el respaldo trae alguno, reemplaza
  los del iPhone; los del mismo día se juntan).

## Constancia y récords (0.7.0)

- Inicio muestra la racha actual y la mejor (mismas reglas que Android: los días sin rutina no la
  cortan; sin rutina cuenta cada día; hoy no la corta mientras no termine).
- Récords: mayor peso (con sus repeticiones) o más repeticiones/segundos de cada ejercicio, con
  búsqueda (`Data/Stats.swift`, `Views/StatsViews.swift`).
- Actividad: calendario anual, un cuadro por día con 4 niveles de verde según las series
  completadas (cuartiles, como `ActivityCalendar`); tocar un día muestra sus entrenamientos.
- Aviso de récord durante el entrenamiento cuando una serie supera el mayor peso anterior (de otros
  entrenamientos y de las demás series de hoy), con vibración.

## Comunidad (0.3.0)

Pestaña Comunidad, con el mismo servidor PocketBase y las mismas cuentas que Android
(`AccountRules.serverURL` = `DEFAULT_SERVER_URL` de Android):

- Cuenta: iniciar sesión con correo o @usuario, crear cuenta, cambiar @usuario y nombre, cerrar
  sesión y borrar la cuenta (los datos del iPhone no se tocan). El token va en el llavero
  (`kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly`); se renueva al abrir la pestaña.
- Feed: publicaciones propias y de la gente que sigo (entrenamientos compartidos desde Android y
  publicaciones normales), me gusta, publicar texto con foto opcional y borrar las propias.
- Perfil: foto (512 px, hasta 280 KB), bio, seguidores y seguidos, seguir y dejar de seguir, y sus
  publicaciones. Buscar personas por @usuario o nombre.
- Código: `Data/Account.swift` (cuenta y HTTP), `Data/Social.swift` (consultas, igual que
  `SocialRepository` de Android), `Views/Social/`.

En 0.4.0 se agregaron:

- Comentarios: tocar el globo de una publicación abre el detalle con sus comentarios; se puede
  comentar (hasta 500) y borrar los propios o cualquiera de una publicación propia.
- Avisos (campana del Feed, con marca de nuevos): quién me siguió, me dio me gusta o comentó. Lo
  visto se guarda en `social.noticesSeenAt`.
- Compartir un entrenamiento terminado desde su detalle, con nota opcional (hasta 280), y quitarlo
  del Feed. Mismo JSON que `WorkoutPostSummary` de Android. Qué entrenamiento se compartió se guarda
  en los ajustes (`social.sharedWorkouts`, por cuenta) para no tocar el esquema de SwiftData. A
  diferencia de Android no hay cola sin conexión: si falla, se muestra el error y se reintenta a mano.

En 0.5.0 se agregaron las rutinas publicadas: la sección Rutinas del perfil (publicar mi rutina
semanal con nombre, descripción, objetivo y nivel; ver las de otra persona), "Rutinas de la
comunidad" en el Feed (más copiadas, filtro por objetivo y nivel) y el detalle con días y ejercicios.
"Copiar a mi rutina" reemplaza la rutina semanal con confirmación (como en Android) y suma una copia
en el servidor. Los ejercicios se enlazan por `key` del catálogo o por nombre; los propios de quien la
publicó que no están en el catálogo no se copian y se avisa cuántos.

En 0.6.0 se agregaron los retos ("Retos" en el Feed): crear uno (días entrenados o volumen; este
mes, el próximo o 4 semanas; meta opcional), unirse con el código de 6 caracteres, compartir el
código, tabla con avance y salir o eliminar. Igual que Android, el avance lo calcula el iPhone con sus
entrenamientos terminados dentro de las fechas y solo sube el número; se actualiza al abrir Retos.

Google en iPhone: ver "Continuar con Google (0.20.0)"; está hecho pero oculto hasta tener el ID de cliente de iOS.

## Pendiente (por fases)

1. Probar todo en un iPhone real.

Diferencias técnicas con Android: datos en SwiftData (no Room); los ejercicios del catálogo se leen
del JSON incluido; los propios viven en SwiftData.
