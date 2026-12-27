# Changelog

Todos los cambios importantes del proyecto. Formato basado en
[Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/). Agrega cada cambio en "Sin publicar"
y muévelo a una versión cuando se genere un APK nuevo para el teléfono.

## [Sin publicar]

### Agregado
- App de iPhone 0.1.0 en `ios/` (Swift/SwiftUI, aparte de Android): catálogo, rutina, entrenamiento
  e historial. GitHub Actions compila la IPA y `tools/ios/instalar-iphone.ps1` la instala por cable
  con xtool. Ver `docs/IOS.md`. La app de Android no cambia.
- Instalación de la app de iPhone para cualquier persona que clone el repositorio: scripts para
  Windows (`preparar-windows.ps1`, `instalar-iphone.ps1`) y macOS/Linux (`instalar-iphone.sh`);
  cada quien firma con su propio Apple ID. Guía en el README.
- App de iPhone 0.3.0: pestaña Comunidad con cuenta (iniciar sesión, crear, editar, cerrar y borrar),
  Feed (me gusta, publicar con foto, borrar) y perfil (foto, bio, seguir, buscar personas), con el
  mismo servidor y las mismas cuentas que Android. Guía PDF de instalación en `docs/`.
- App de iPhone 0.4.0: comentarios, avisos y compartir un entrenamiento terminado en el Feed.
- App de iPhone 0.5.0: publicar mi rutina, ver rutinas de otros y de la comunidad, y copiarlas.
- App de iPhone 0.6.0: retos con código (días entrenados o volumen) y tabla de avance.
- App de iPhone 0.7.0: racha en Inicio, récords por ejercicio, calendario anual de actividad y
  aviso de récord durante el entrenamiento.
- App de iPhone 0.8.0: registros corporales (peso, composición y medidas) con gráfica e IMC; se
  importan también del respaldo de Android.
- App de iPhone 0.9.0: objetivos (peso, ejercicio o personales) con avance; se importan del respaldo.
- App de iPhone 0.10.0: fotos de progreso (comparar antes y después, importar del respaldo) y rangos
  por músculo con la misma fórmula que Android, mostrarlos en el perfil y compararlos.
- App de iPhone 0.11.0: mapa anatómico en el detalle de cada ejercicio y en Rangos (cada músculo del
  color de su rango).
- App de iPhone 0.12.0: tipos de serie (calentamiento, aproximación, drop set, rest-pause, al fallo,
  PR) con etapas y superseries; se importan del respaldo de Android.
- App de iPhone 0.13.0: gráfica de progreso por ejercicio y ejercicios propios (crear, editar,
  archivar, foto); se importan del respaldo de Android.
- App de iPhone 0.14.0: nota fija del ejercicio y calculadora de discos; se importan del respaldo.
- App de iPhone 0.15.0: reordenar ejercicios en el entrenamiento, pantalla encendida al entrenar y
  aviso de subida de rango.
- App de iPhone 0.16.0: libras, exportar respaldo compatible con Android, recordatorio de
  entrenamiento y bloqueo con Face ID.
- App de iPhone 0.17.0: pantalla "Tus datos" al empezar y aviso de descanso en segundo plano.
- App de iPhone 0.18.0: cámara propia para fotos de progreso (guía, temporizador, frontal o
  trasera) y elegir hasta 30 fotos de la galería con su fecha original.
- App de iPhone 0.19.0: "Igual que la vez pasada" y "Guardar en récords" en cada serie, récords
  guardados a mano y masas corporales (grasa, libre de grasa, músculo) en % o kg.
- App de iPhone 0.20.0: "Continuar con Google" listo pero oculto hasta crear el ID de cliente de iOS;
  el hook del servidor acepta varios IDs de cliente.
- App de iPhone 0.21.0: Google activado con el ID de cliente de iOS (también en el hook del servidor).
- Manual de instalación en iPhone renovado: camino con Mac y Xcode (Apple ID normal, script
  `tools/ios/abrir-en-xcode.sh`), Mac con xtool y sin Mac, y explicación del Apple ID secundario.
- CI de Android en GitHub Actions (`android.yml`): pruebas unitarias, compilación del APK debug y
  pruebas de Room en un emulador de GitHub (API 34) en cada cambio. Primera corrida: todo pasó.
- Pruebas E2E de Android (`EndToEndTest.kt`, Compose UI Test) en el mismo CI: primera vez con
  "Tus datos", entrenamiento libre hasta finalizar y registro de peso. Si fallan, la anotación de
  GitHub muestra la pantalla y lo que había en la base.
- Pruebas de la app de iPhone (XCTest, 16 pruebas en `ios/GymTrackerTests/`): rachas, récords,
  volumen, kg/lb, rangos, "Tus datos", ZIP y respaldo (exportar e importar). Corren en un simulador de
  GitHub antes de compilar; si fallan, no se publica la IPA. Primera corrida: todo pasó.
- Los campos de peso y repeticiones de cada serie tienen nombre para el lector de pantalla
  ("Peso de la serie 1", "Repeticiones de la serie 1").

## [1.20.0] — 2026-12-26

Fases 4, 5 y 6 de la auditoría de diseño: Inicio, momentos de logro y accesibilidad. Sin cambios en
la base de datos (sigue en v5), el servidor ni las funciones existentes.

### Cambiado
- Inicio: primero lo que toca hoy y el botón grande; después la racha y la semana en un solo bloque;
  luego la actividad y el último entrenamiento.
- El calendario de actividad se dibuja con un solo `Canvas` (más ligero). Tocar un día sigue abriendo
  su entrenamiento; el lector de pantalla anuncia el total de días del año en lugar de cada cuadro.
- Feed sin nada que mostrar: un solo estado vacío con "Buscar personas" y "Publicar algo", en lugar
  de tres tarjetas vacías.
- Con letra grande del sistema, las 5 secciones de Progreso se desplazan para no cortar palabras; con
  letra normal siguen fijas.
- Los títulos largos de la barra superior terminan en "…" en lugar de cortarse.
- El botón + de Progreso dice qué agrega (registro corporal, objetivo o foto) al lector de pantalla.

### Agregado
- Aviso "Nuevo récord" al marcar una serie que supera tu mayor peso anterior en ese ejercicio, con
  vibración. Una vez por ejercicio y entrenamiento; no cuenta calentamientos ni aproximaciones.
- Aviso al subir de rango en algún músculo después de terminar un entrenamiento (la primera vez solo
  guarda tus rangos actuales para comparar).
- Último entrenamiento en Inicio: volumen total y cuántos récords de peso hubo ese día.
- Perfil: tus rangos (figura del cuerpo) como pieza principal, también sin cuenta. "Ver detalle" abre
  Progreso › Rangos.

### Corregido
- La foto del ejercicio se quedaba abierta aunque hubiera registro anterior (el historial llegaba
  después de la primera pintada). Ahora se pliega sola, salvo que la abras tú.

## [1.19.0] — 2026-12-26

Fase 3 de la auditoría de diseño: navegación y jerarquía. Sin cambios en la base de datos, el
servidor ni las funciones.

### Cambiado
- Historial y Progreso ya no repiten su título debajo de la pestaña; "Récords" se queda arriba a la
  derecha en Historial.
- Progreso: las 5 secciones (Cuerpo, Objetivos, Fotos, Ejercicios, Rangos) se ven a la vez, sin
  desplazar. Probado a 360 dp de ancho.
- Transiciones con dirección: entrar a un detalle se desliza desde la derecha y volver regresa;
  entre pestañas principales, fundido.

### Agregado
- Deslizar hacia abajo para recargar el Feed y el Perfil. El botón de actualizar del Feed se queda.

## [1.18.0] — 2026-12-26

Fase 2 de la auditoría de diseño: sistema visual. Sin cambios en la base de datos, el servidor ni las
funciones.

### Cambiado
- Los colores que estaban escritos a mano (figura anatómica, celdas del calendario de actividad,
  punto de rango vacío) pasan al tema con tonos grafito cálido; los contornos también.
- Números grandes con la unidad pequeña al lado ("61.8 kg", "13.3 %") en Progreso › Cuerpo.
- Estados vacíos más claros: icono en un círculo y más aire.
- "Composición corporal" con el mismo estilo de título que las demás secciones de Cuerpo.

### Interno
- `Theme.kt`: escala de espacios `Spacing`, estilo `NumericMediumStyle` y colores `BodyFill`,
  `BodyLine`, `CellEmpty`, `CellFuture`. Componente `ValueWithUnit` en `ui/components/Common.kt`.

## [1.17.0] — 2026-12-26

Nueva identidad visual (autorizada por el usuario, `docs/AUDITORIA-UX.md`). Sin cambios en la base
de datos, el servidor ni las funciones.

### Cambiado
- El verde es el único acento de marca: pestañas, enlaces, botones de texto y barra inferior dejan
  el morado. El morado y el azul se quedan solo donde tienen significado (músculos secundarios,
  superseries, series drop, gráfica corporal).
- Fondo y superficies en grafito cálido en lugar de negro azulado.
- Títulos, números grandes, peso y repeticiones de las series y el temporizador de descanso en letra
  condensada del sistema (no se descargó ninguna fuente).
- Subpestañas de Progreso: solo la seleccionada va en verde.

## [1.16.0] — 2026-12-26

Primera fase de la auditoría de diseño (`docs/AUDITORIA-UX.md`): comodidad durante el entrenamiento.
Sin cambios en la base de datos (sigue en la versión 5), el servidor ni la paleta.

### Agregado
- **Barra de acción abajo en cada ejercicio**, en la zona del pulgar: "Marcar serie N" (marca la
  siguiente serie pendiente; si faltan repeticiones lo dice) o "Siguiente ejercicio" / "Volver al
  entrenamiento", con flechas de anterior y siguiente a los lados. Las de arriba se quedan.
- Vibración corta al marcar una serie.
- Barra de avance en la lista del entrenamiento y botón "Finalizar entrenamiento" al final de la lista
  (el de arriba se queda).
- Explicación antes de pedir el permiso de notificaciones (aviso de fin del descanso).

### Cambiado
- Fila de serie más clara: el número lleva una flecha que indica que abre el tipo de serie; campos de
  peso y repeticiones más altos; un guion tenue en lugar del "0" de ejemplo; botón de discos más grande
  y en gris (antes era un punto azul); casilla de marcar más grande.
- La foto y la figura del ejercicio se pliegan cuando ya hay registro anterior (botón para verlas).
- Inicio: sin racha ya no aparece un "0" gigante; se invita a empezar y se muestra la mejor racha.
- Accesibilidad: contornos con contraste de 3:1 y botones de reordenar de 48 dp.

## [1.15.0] — 2026-12-26

Rangos por músculo. Sin cambios en la base de datos del teléfono (sigue en la versión 5).

### Agregado
- **Pestaña "Rangos" en Progreso**: figura del cuerpo (frente y espalda) con cada grupo muscular pintado
  del color de su rango: Bronce, Plata, Oro, Platino, Diamante o Heroico. Lista por músculo con el
  ejercicio y la serie que dan el rango y cuánto peso, con las mismas repeticiones, falta para el
  siguiente.
  - Estimación local (`domain/MuscleRanks.kt`): mejor serie efectiva de los últimos 90 días por grupo,
    1RM de Epley, peso llevado a "equivalente con barra" según el equipo y algunas máquinas conocidas,
    dividido entre el peso corporal y ajustado por peso, estatura, edad y sexo.
- **"Mostrar mis rangos en mi perfil"** (apagado por defecto): sube solo el número de rango de cada
  músculo; nunca peso, estatura, edad ni kilos. Se actualiza al abrir la app y al apagarlo se borran
  del servidor.
- **Comparar rangos**: en el perfil de quien muestra sus rangos, una pantalla pone su figura junto a la
  tuya con la tabla por músculo.
- Servidor: migración `1767300000_rangos.js` (campo `ranks` en `users`, JSON de hasta 1 KB). Política de
  privacidad actualizada.

### Cambiado
- Progreso: las pestañas se desplazan de lado para que quepa "Rangos". Las pestañas Ejercicios y Rangos
  no muestran el botón +.

## [1.14.0] — 2026-12-26

Publicaciones normales. Sin cambios en la base de datos del teléfono (sigue en la versión 5).

### Agregado
- **Publicaciones con texto y foto**: botón + en el Feed y "Nueva" en mi Perfil. Hasta 500 caracteres y
  una foto opcional, reducida a 1280 px (JPEG de menos de 400 KB). Usan los mismos me gusta, comentarios
  y avisos que los entrenamientos compartidos y se pueden borrar. Requieren conexión.
- Servidor: migración `1767200000_publicaciones.js` (en `posts`: `kind`, `text`, `image`; `summary` deja
  de ser obligatorio y solo lo llevan los entrenamientos). Aplicada con respaldo previo
  `2026-12-25_2330`. Política de privacidad actualizada.

### Cambiado
- Feed y Perfil: la sección "Entrenamientos" se llama "Publicaciones" e incluye ambos tipos. El aviso
  de me gusta dice "a tu publicación".

## [1.13.0] — 2026-12-26

Datos personales obligatorios. Sin cambios en la estructura de la base de datos (sigue en la versión 5).

### Agregado
- **Pantalla "Tus datos"** obligatoria al empezar: nombre (opcional), sexo (Hombre o Mujer), año de
  nacimiento, estatura (cm) y peso (en la unidad elegida). Si ya usas la app y falta alguno, aparece una
  vez al abrirla con lo que ya tienes prellenado; no se puede cerrar sin completarla.
- **Ajustes › Mis datos** para cambiarlos después.
- El sexo es el mismo dato del cuestionario de recomendaciones. El peso y la estatura se guardan como un
  registro corporal de hoy, solo si cambiaron (guardar sin cambios no toca el historial). El año de
  nacimiento se guarda solo en el teléfono (ajuste `birth_year`).

### Cambiado
- El cuestionario de recomendaciones ofrece solo Hombre o Mujer (antes también "Prefiero no decir").

## [1.12.0] — 2026-12-26

Foto de perfil. Sin cambios en la base de datos del teléfono (sigue en la versión 5) ni dependencias nuevas.

### Agregado
- **Foto de perfil**: en Perfil, tocar el círculo (icono de cámara) permite elegir, cambiar o quitar la
  foto. Se recorta cuadrada al centro, se reduce a 512 × 512 y se sube como JPEG de menos de 300 KB.
- La foto se ve en Feed, comentarios, avisos, tablas de retos, búsqueda y perfiles; sin señal o mientras
  carga se ve la inicial. Las fotos descargadas se guardan en la caché (`cacheDir/remote_images`, máx.
  30 MB), fuera de los datos del usuario y del respaldo.
- Servidor: migración `1767100000_foto_de_perfil.js`, que limita el campo `users.avatar` de PocketBase
  a un JPEG de hasta 300 KB (antes aceptaba SVG, GIF y hasta 5 MB). Aplicada con respaldo previo
  `2026-12-25_2302`. Política de privacidad actualizada.

## [1.11.0] — 2026-12-26

Etapa 4, parte 3 de la red social. Sin cambios en la base de datos del teléfono (sigue en la versión 5).

### Agregado
- **Comentarios** en los entrenamientos compartidos (hasta 500 caracteres). El botón "Comentar" /
  "N comentarios" de cada tarjeta abre el entrenamiento con sus comentarios. Puede comentar cualquier
  persona con cuenta; cada quien borra los suyos y el dueño del entrenamiento puede borrar cualquiera.
- **Avisos** dentro de la app: campana en el Feed con el número de nuevos (seguidores, me gusta y
  comentarios en mis entrenamientos). Tocar un aviso abre el perfil o el entrenamiento. Se revisan al
  abrir o actualizar el Feed; no hay notificaciones con la app cerrada.
- **Retos** por código (desde el Feed): días entrenados o volumen, este mes / próximo mes / 4 semanas,
  meta opcional. Código de 6 caracteres para compartir; tabla con barra de avance. El teléfono calcula
  el avance con sus entrenamientos y solo sube el número; se actualiza al abrir la app y las pantallas
  de retos. Quien lo creó lo puede eliminar; los demás pueden salir.
- Servidor: migración `1767000000_comentarios_y_retos.js` (colecciones `comments`, `challenges` y
  `challenge_members`), aplicada con respaldo previo `2026-12-25_2242`. Política de privacidad
  actualizada.

### Corregido
- Si la cuenta ya no existe en el servidor (por ejemplo, se borró desde otro teléfono), Perfil y Feed
  cierran la sesión y ofrecen iniciar sesión otra vez, en lugar de quedarse en "Ya no existe en el
  servidor".

## [1.10.0] — 2026-12-26

Etapa 4, parte 2 de la red social. **La base de datos del teléfono pasa a la versión 5** (tabla nueva
`workout_posts`, migración automática que solo crea esa tabla).

### Agregado
- **Compartir en el Feed** desde el detalle de un entrenamiento terminado, con un comentario opcional
  (hasta 280). Se publica el mismo resumen que la tarjeta de compartir (grupos, duración, series,
  volumen y la mejor serie de cada ejercicio); fotos, medidas y las demás series no. Se puede quitar.
- **Cola sin señal**: lo compartido sin conexión queda "Pendiente de enviar" y se envía al abrir la
  app, al abrir el Feed o con "Reintentar". Solo se envía con la cuenta que lo compartió.
- **Feed**: sección "Entrenamientos" (míos y de quienes sigo) con **me gusta**. Los pesos se muestran
  en la unidad de quien ve (kg o lb).
- **Perfil**: entrenamientos compartidos de cada persona; los propios se pueden quitar.
- Respaldo ZIP: incluye `workout_posts` (los respaldos anteriores se siguen importando).
- Servidor: migración `1766900000_entrenamientos_y_me_gusta.js` (colecciones `posts` y `likes`),
  aplicada con respaldo previo `2026-12-25_2215`. Política de privacidad actualizada.

## [1.9.0] — 2026-12-26

Etapa 4, parte 1 de la red social. Sin cambios en la base de datos del teléfono (sigue en la versión 4).

### Agregado
- **Perfil**: nombre, @usuario, una frase (hasta 150 caracteres), seguidores y siguiendo. Desde ahí se
  **publica la rutina semanal actual** con nombre, descripción, objetivo y nivel (sin pesos ni
  historial), y se ve a quién sigues. Una rutina publicada se puede quitar desde su pantalla.
- **Buscar personas** por @usuario o nombre, ver su perfil y **seguirlas** (relación de un solo lado).
- **Feed**: rutinas de quienes sigues y las más copiadas de la comunidad.
- **Copiar una rutina** de otra persona: usa la vista previa y confirmación de "Importar rutina" que ya
  existía y reemplaza la semana (historial, récords y objetivos no cambian). Cuenta como copia en el
  servidor.
- **Rutinas recomendadas**: cuestionario (objetivo, experiencia, días por semana y sexo) que se guarda
  solo en el teléfono; ordena 9 rutinas base incluidas en la app (`assets/social/rutinas_base.json`,
  generadas con `tools/social/build_base_routines.py` desde el catálogo) y las de la comunidad. El sexo
  solo cambia el énfasis (pierna y glúteo, o torso). Se abre solo al iniciar sesión por primera vez.
- Servidor: migración `1766800000_seguir_y_rutinas.js` (campo `bio`, colecciones `follows` y
  `routines`) y `pb_hooks/rutinas.pb.js` (`POST /api/gym/routines/{id}/copy`, cuenta copias sin
  dejar que el cliente las cambie). Aplicada con respaldo previo `2026-12-25_2144`.
- Servidor: página de inicio y política de privacidad (`server/pb_public/`), servidas en
  `https://gymserver.tailff5fa0.ts.net` (antes respondía 404). Con ellas se publicó el inicio de sesión
  con Google: ya no hace falta agregar a cada amigo como usuario de prueba. `setup.sh` las instala.

### Cambiado
- **Barra inferior con 4 pestañas**: Inicio, Entreno, Feed y Perfil. En Entreno, Entrenar, Historial y
  Progreso son pestañas de arriba (nada se quitó). Ajustes se abre con el engrane de Perfil y ahora
  tiene botón de volver.
- Política de privacidad: incluye perfil, rutinas publicadas y a quién sigues.

## [1.8.0] — 2026-12-25

### Agregado
- **Continuar con Google** (Ajustes › Cuenta): selector de cuentas de Google del teléfono; la primera
  vez solo pide el @usuario (el nombre viene de Google).
- **Bienvenida con cuenta opcional**: al instalar (o una vez al actualizar) se ofrece "Continuar con
  Google", "Usar correo y contraseña" o "Ahora no". Si no había nombre para el saludo, se usa el de
  la cuenta.
- Dependencias: `androidx.credentials` (+ `credentials-play-services-auth`) y `googleid`, necesarias
  para el selector oficial de Google.
- Servidor: `server/pb_hooks/google.pb.js` (`POST /api/gym/google`) verifica el token con Google y
  crea o abre la cuenta. Si el correo ya tenía una cuenta sin verificar, queda verificada y su
  contraseña anterior deja de funcionar. `setup.sh` instala `pb_hooks`.

## [1.7.1] — 2026-12-25

### Cambiado
- Ajustes › Cuenta ya no muestra la dirección del servidor ni deja cambiarla: la app usa siempre el
  servidor propio. Las pruebas se hacen contra el servidor real con cuentas de prueba.
- La app ya no permite conexiones sin cifrar a ninguna dirección (antes, solo al emulador).

## [1.7.0] — 2026-12-26

### Agregado
- **Cuenta opcional** (Ajustes › Cuenta), primer paso de la red social: crear cuenta con correo,
  nombre de usuario y nombre visible; iniciar sesión con correo o usuario; editarla, cerrar sesión y
  eliminarla del servidor. La app sigue funcionando igual sin cuenta y sin internet; entrenamientos,
  fotos y medidas no se suben. La sesión no entra en ningún respaldo.
- Permiso de internet (solo HTTPS; texto plano únicamente hacia el emulador/localhost para pruebas).
- Servidor: migración `server/pb_migrations/1766700000_cuentas_users.js` (nombre de usuario único,
  reglas de lectura, límite de peticiones y panel de administrador solo desde la laptop). `setup.sh`
  respalda la base y aplica las migraciones al correrlo.

### Agregado
- Carpeta `server/` con los scripts para la laptop servidor (Ubuntu Server + PocketBase): instalación
  como servicio, respaldo diario al disco duro con 30 días, tapa cerrada sin suspender, batería en
  modo conservación. Aún sin probar en la laptop. Diseño de datos de la red social en `docs/SOCIAL.md`.
- Guía paso a paso para borrar Windows e instalar Ubuntu Server en la laptop
  (`server/INSTALAR-UBUNTU.md`). Actualizada tras instalarlo en la laptop: Ubuntu 26.04, disco de
  respaldos de 2 TB, cable de red obligatorio durante la instalación, Wi-Fi bloqueado por `rfkill`,
  tapa sin suspender, limpieza del menú de arranque y solución a los errores encontrados.

## [1.6.2] — 2026-12-25

### Cambiado
- **Comparar fotos: ahora eliges cuáles.** El botón "Comparar fotos" activa la selección en la
  galería: marcas 2 fotos y tocas Comparar. En la comparación, el selector muestra todas las fotos y
  elegir la del otro lado las intercambia (antes, con 2 fotos no se podía elegir nada).
- **Subir varias fotos a la vez** desde la galería (hasta 30). Cada una toma la fecha en que se tomó
  (datos EXIF de la foto); si no la trae o es una fecha futura, queda la de hoy.

## [1.6.1] — 2026-12-25

### Agregado
- **Comparar fotos de progreso** lado a lado (Progreso › Fotos › Comparar fotos, con 2 fotos o más):
  abre la más antigua contra la más reciente, cada una se cambia tocándola, y muestra el tiempo entre
  ellas, el cambio de peso (si hay un registro a 7 días o menos de cada foto) y sus notas. Sin
  cambios en la base de datos.

## [1.6.0] — 2026-12-25

### Agregado
- **Calcular el peso con discos** (barra, barra Z, Smith y máquinas de discos): botón de disco junto
  al peso de cada serie. Se elige cuántos discos de 20, 15, 10, 5 y 2.5 kg van **por lado** y la app
  suma el total con el peso de la barra o de la máquina (p. ej. máquina de 5 kg por lado + un disco de
  20 por lado = 50 kg). El peso base se recuerda por ejercicio. La serie guarda solo el total.
- **Nota fija del ejercicio** (p. ej. "asiento en 4"): se escribe en la página del ejercicio y
  aparece cada vez que lo haces.
- **Reordenar ejercicios** arrastrando o con flechas: en el entrenamiento (menú › Reordenar
  ejercicios; las superseries se mueven juntas) y en la rutina de cada día.
- **Recordatorio de entrenamiento** (Ajustes › Entrenamiento, apagado por defecto): notificación a la
  hora elegida los días con rutina, solo si aún no entrenaste. Se vuelve a programar al reiniciar el
  teléfono o actualizar la app (permiso `RECEIVE_BOOT_COMPLETED`).
- **Gráficas de medidas y composición** en Progreso › Cuerpo: cintura, pecho, cadera, brazo, pierna,
  % de grasa, % de músculo y % libre de grasa.
- **Foto propia para ejercicios personalizados** (Ajustes › Ejercicios personalizados): se muestra en
  listas, en la rutina y en el entrenamiento, y entra en el respaldo ZIP.

### Base de datos
- Versión 4: `exercises` gana `baseWeightKg`, `note` y `photoFileName` con `AutoMigration` 3 → 4
  (solo `ALTER TABLE ADD COLUMN`). Probada con `MigrationTest` y con una copia real de los datos del
  teléfono en el emulador: todos los conteos se conservaron.

## [1.5.0] — 2026-12-25

### Agregado
- **Gráfica de progreso por ejercicio**: nueva pestaña Progreso › Ejercicios con los ejercicios que
  has hecho; cada uno abre su gráfica (peso máximo, 1RM estimado con Epley, volumen, repeticiones o
  tiempo, según el ejercicio), su mejor marca, el cambio desde la primera sesión y la lista de
  sesiones. También se abre tocando un ejercicio en el detalle de un entrenamiento o desde el menú
  "Ver progreso" durante el entrenamiento. Solo cuenta series marcadas de entrenamientos terminados;
  el calentamiento no cuenta.
- **Pantalla encendida durante el entrenamiento** (Ajustes › Entrenamiento, activado por defecto).
- **Aviso de descanso en segundo plano**: cuenta regresiva en las notificaciones mientras corre el
  descanso y aviso con vibración al terminar si estás en otra app. Pide el permiso de notificaciones
  la primera vez que entras a un entrenamiento; se puede apagar en Ajustes.
- **Editar un entrenamiento terminado** (botón lápiz en su detalle): corregir pesos y repeticiones,
  agregar o quitar series y ejercicios. Las fechas y la duración no cambian. Al terminar se quitan
  las series sin marcar; si no queda ninguna, ofrece eliminar el entrenamiento.

### Notas
- Sin cambios en la base de datos (versión 3); solo una consulta nueva.

## [1.4.0] — 2026-12-25

### Agregado
- Tarjetas para compartir como imagen (1080×1350, con el estilo de la app) por WhatsApp, Instagram,
  etc., con vista previa antes de enviar:
  - **Entrenamiento** (botón compartir en su detalle, también al terminar): grupos, duración,
    ejercicios, series, volumen, la mejor serie de cada ejercicio y la racha.
  - **Racha** (botón junto al saludo en Inicio): días de racha, mejor racha, semana y días de la semana.
  - **Récord** (botón en cada récord).
- Compartir e importar la rutina (Editar rutina semanal, botones arriba):
  - Se comparte como archivo `.json` con nombres y claves del catálogo, no con ids del teléfono.
  - Se importa eligiendo el archivo o abriéndolo directo desde WhatsApp o Archivos.
  - Al importar enlaza cada ejercicio con los tuyos (por catálogo o por nombre), crea como
    personalizados los que no tengas y pide confirmación antes de reemplazar la rutina. El
    historial, los récords y los objetivos no cambian.
- Sin dependencias nuevas ni cambios en la base de datos. Los archivos temporales para compartir van
  en `cache/share` y se exponen solo con un `FileProvider` limitado a esa carpeta.

### Cambiado
- La app abre en una sola ventana (`singleTask`) para que un archivo abierto desde otra app llegue a
  la sesión que ya está abierta.

## [1.3.0] — 2026-12-25

### Agregado
- Bloqueo con huella, rostro o PIN del teléfono (Ajustes › Privacidad):
  - Lo pide al abrir la app y al volver después de más de un minuto fuera. Elegir una foto o un
    respaldo no la bloquea.
  - Para activarlo se confirma una vez. Si el teléfono ya no tiene bloqueo de pantalla, la app deja
    pasar para que nunca te quedes fuera de tus datos.
  - Con el bloqueo activo, la vista de apps recientes no muestra el contenido.
  - Usa la API del sistema (sin librerías nuevas) y el permiso normal `USE_BIOMETRIC`.
- Cámara propia para las fotos de progreso (Progreso › Fotos › Tomar foto):
  - Pide el permiso de cámara con una explicación; si se niega para siempre, lleva a los ajustes
    del teléfono.
  - Muestra la foto anterior semitransparente como guía, con temporizador de 3 o 10 s, cámara
    frontal o trasera, y revisión antes de guardar (Repetir / Guardar).
  - La foto se guarda reducida en el almacenamiento interno, igual que las elegidas de la galería.
  - Nueva dependencia: CameraX 1.5.1 (`camera-camera2`, `camera-lifecycle`, `camera-view`).
- El botón de la pestaña Fotos ahora ofrece "Tomar foto" o "Elegir de la galería".

## [1.2.1] — 2026-12-24

### Cambiado
- Nuevo diseño de la racha en Inicio en lugar de la flama dibujada:
  - Número grande y fuego pequeño en ámbar junto a "días de racha", con la línea de qué sigue hoy.
  - Barra de avance hacia la mejor racha: "Faltan N para superarla" o "Es tu mejor racha".

## [1.2.0] — 2026-12-24

Base de datos versión 3, con una migración que solo agrega tres columnas opcionales. Se probó con
una copia real de los datos del usuario (1.1.0 → 1.2.0 en el emulador).

### Agregado
- **Composición corporal** en Progreso → Cuerpo:
  - Masa de grasa, masa libre de grasa y masa muscular, capturables en % o en kg.
  - IMC calculado con el peso y la altura, con su clasificación.
  - Resumen "Composición corporal" con los valores más recientes en % y en kg.
- **Encabezado de Inicio con racha**:
  - Fueguito con el número de días de racha, la mejor racha y una línea de qué sigue.
  - Los 7 días de la semana marcados: entrenado, toca o descanso.
- Ejercicio **Curl en máquina** en el catálogo (187 ejercicios).
- **No se pueden crear ejercicios repetidos.** El nombre se compara sin acentos, mayúsculas ni
  espacios extra, y el diálogo avisa cuál ya existe.

### Cambiado
- Formulario de registro corporal:
  - Arriba van solo el peso y la altura; la altura se precarga con la última registrada.
  - Abajo hay dos secciones desplegables: "Datos corporales" y "Medidas en cm".
- "Pájaros en máquina" ahora se llama **Pájaros en pec deck**.
- **Los ejercicios personalizados que ya tenían equivalente pasan al catálogo**, con fotos,
  instrucciones y nombre del catálogo:
  - Si existía uno repetido, su rutina, historial, objetivos y récords pasan al del catálogo y el
    repetido se archiva; nunca se borra.
  - Si el grupo muscular cambia, el día de la rutina agrega ese grupo para que el ejercicio no
    desaparezca.
  - Los entrenamientos pasados conservan el nombre con que se registraron.
- En el calendario, la racha pasó al encabezado; abajo queda "Semana: x/y".
- `tools/catalog/build_catalog.py` ahora:
  - Descarga solo las fotos que faltan.
  - No exige las fuentes del mapa anatómico.
  - Acepta un `legacyName` para enlazar nombres viejos.

## [1.1.0] — 2026-12-24

Actualización grande de experiencia de entrenamiento y diseño. Base de datos versión 2, con una
migración que solo agrega columnas y tablas, probada con una copia real de los datos del usuario.

### Agregado
- **Nuevo flujo de entrenamiento**:
  - Al iniciar aparece la lista de ejercicios del día con foto, estado y último rendimiento.
  - Cada ejercicio abre su propia pantalla, con animación de la técnica, mapa anatómico, músculos,
    instrucciones, "última vez" y la tabla de series.
  - Se puede deslizar entre ejercicios.
- **Catálogo de 186 ejercicios** con fotos e instrucciones en español (free-exercise-db, dominio
  público) y mapa de músculos (react-native-body-highlighter, MIT). Todo está incluido en la app y
  funciona sin internet.
- **Tipos de serie**: normal, calentamiento, aproximación, drop set con etapas, rest-pause con mini
  series, al fallo y PR.
- **Superseries** que vinculan 2 o más ejercicios.
- **Temporizador de descanso** configurable con vibración.
- Columna **"Anterior"** y opción "Igual que la vez pasada" para copiar la serie anterior.
- **Calendario anual de actividad** estilo GitHub en Inicio, con años anteriores y detalle por día.
- **Historial**:
  - Organizado por mes y año.
  - Búsqueda y filtros por grupo, ejercicio y fechas.
  - Carga progresiva.
  - Detalle con volumen, tipos de serie y etapas.
- **Récords personales manuales** (crear, editar, eliminar, con nota), más "Guardar en récords"
  desde una serie.
- Pruebas: migración v1→v2 con datos, drop set/superserie/tipos, calendario y numeración de series.

### Cambiado
- Rediseño visual:
  - Listas y separadores en lugar de tarjetas, esquinas más discretas y sin emojis.
  - Inicio centrado en "qué toca hoy".
  - Rutina semanal en lista.
- El selector de ejercicios de la rutina tiene búsqueda, fotos y muestra arriba los elegidos.
- La búsqueda de ejercicios filtra también por equipo.
- El respaldo ZIP pasa a formatVersion 2: incluye etapas, récords y descanso. Sigue importando
  respaldos de la versión 1.0.
- versionCode 3, versionName 1.1.0.

### Eliminado (a petición del usuario)
- Récords automáticos y el aviso "¡Nuevo récord personal!". No había datos guardados de ellos: se
  calculaban al vuelo.
- Tarjetas de estadísticas de Inicio (entrenamientos del año, peso) y la gráfica semanal. Su
  información está ahora en el calendario o en Progreso.

## [1.0.1] — 2026-12-24

Protección de los datos del usuario. Sin cambios visibles en la app ni en la base de datos (sigue en
la versión 1).

### Cambiado
- **Firma fija**: la app se firma con `keystore/gymtracker.keystore`, la misma llave de la 1.0, así
  que se actualiza encima sin perder datos. La llave ya no depende de la carpeta `.android` de la PC.
- **Respaldo automático de Android**: la nube (límite de 25 MB) ahora incluye solo la base de datos
  y los ajustes, sin fotos, para que el respaldo no se detenga cuando las fotos crezcan. La
  transferencia entre teléfonos sigue copiando todo.
- **Importar respaldo más seguro**:
  - Las fotos del respaldo se preparan en una carpeta aparte y las actuales se reemplazan solo al
    final, con renombres.
  - Si algo falla, se conservan las fotos anteriores.
  - Antes se borraban todas las fotos antes de copiar las nuevas.
- versionCode 2, versionName 1.0.1.

### Agregado
- Prueba instrumentada `BackupManagerTest`: exportar e importar conserva datos y fotos, y un archivo
  inválido no borra nada.

### Documentación
- Se agregaron `CLAUDE.md` (reglas de trabajo), `docs/ARCHITECTURE.md`, `docs/FEATURES.md`,
  `docs/DATABASE.md`, `docs/ROADMAP.md` y este `CHANGELOG.md`.
- Sin cambios en el comportamiento de la app.

## [1.0] — 2026-12-23

Primera versión funcional (versionCode 1, base de datos versión 1).

### Agregado
- Proyecto Android con Kotlin, Jetpack Compose, Material 3, Room, Navigation Compose, DataStore y
  Coil.
- Inicio con estadísticas reales, racha, semana actual, próximo y último entrenamiento.
- Rutina semanal por día con grupos musculares y ejercicios, biblioteca inicial y ejercicios
  personalizados.
- Registro de entrenamientos:
  - Series de peso y repeticiones o de tiempo, que se marcan como hechas.
  - "La última vez" y series prellenadas.
  - Ejercicios extra durante la sesión.
  - Guardado automático del entrenamiento en curso.
- Historial con detalle de solo lectura y eliminación.
- Récords personales automáticos (mayor peso, repeticiones, 1RM estimado y duración) con aviso de
  récord nuevo.
- Progreso: peso corporal con gráfica, medidas opcionales, objetivos y fotos de progreso.
- Ajustes: nombre, unidad kg/lb, ejercicios personalizados y respaldo ZIP (exportar e importar).
- Ícono adaptativo de la app.
- 18 pruebas unitarias de lógica y 2 pruebas instrumentadas de Room.
- README del repositorio.
