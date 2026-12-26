# Funcionalidades implementadas

Estado de la versión 1.14.0 (versionCode 20, base de datos versión 5). Actualiza este archivo cada vez
que se agregue o cambie una funcionalidad.


## Tus datos (1.13.0)

- Pantalla obligatoria al empezar (o una vez al abrir la app si falta algo): nombre opcional, sexo
  (Hombre/Mujer), año de nacimiento (10 a 100 años), estatura (100–250 cm) y peso (25–350 kg, en la
  unidad elegida). No se puede cerrar sin completarla. Se cambia en Ajustes › Mis datos.
- Peso y estatura se guardan como registro corporal de hoy solo si cambiaron; sexo y año, en Ajustes.
  Todo queda en el teléfono.

## General
- App **local primero**: todo funciona sin internet y sin cuenta. Desde la 1.7.0 hay una **cuenta
  opcional** en el servidor propio (ver Ajustes › Cuenta); entrenamientos, fotos y medidas siguen
  guardados solo en el teléfono.
- Diseño oscuro y plano:
  - Negro de fondo, superficies gris oscuro y texto blanco.
  - Identidad (1.17.0): el verde es el único acento de marca (acciones, pestañas, enlaces); fondo
    grafito cálido; títulos y números en letra condensada del sistema. El morado y el azul quedan
    solo con significado (músculos secundarios, superseries, series drop, gráfica corporal).
  - Listas con separadores en lugar de tarjetas, sin emojis ni frases genéricas.
- Barra inferior con 4 pestañas (1.9.0): Inicio, Entreno, Feed y Perfil. Entreno tiene arriba las
  pestañas Entrenar, Historial y Progreso. Ajustes se abre con el engrane de Perfil.
- Ícono adaptativo con versión monocromática.

## Inicio
- Orden (1.20.0): fecha y saludo → **Hoy** → racha y semana en un bloque → actividad → último
  entrenamiento.
- Fecha y saludo con el nombre (se pregunta una sola vez).
- **Racha**:
  - Número grande de días de racha con un ícono de fuego (gris cuando no hay racha) y una línea de
    qué sigue ("Entrena hoy para llegar a N").
  - Barra de avance hacia la mejor racha histórica ("Faltan N para superarla" o "Es tu mejor
    racha").
  - Los días de descanso no rompen la racha.
- **Semana actual** (L a D): verde con palomita si entrenaste, aro si toca entrenar (verde hoy) y
  punto si es descanso.
- **Hoy**: qué grupos tocan según la rutina y botón verde "Iniciar entrenamiento". Si hay uno en
  curso, "Continuar entrenamiento" con el tiempo transcurrido. En descanso o sin rutina ofrece un
  entrenamiento libre.
- **Calendario anual de actividad** (estilo GitHub):
  - Un cuadro por día, con meses arriba y lunes, miércoles y viernes a la izquierda.
  - Color: gris oscuro si no entrenaste; 4 tonos de verde según las series efectivas del día
    (cuartiles del año, así un entrenamiento muy largo no distorsiona el resto).
  - Solo cuenta entrenamientos terminados.
  - Total de días entrenados del año y flechas para ver años anteriores.
  - Al tocar un día abre su entrenamiento (o la lista, si hubo varios).
  - Hoy se marca con borde; los días futuros aparecen apagados.
- Días entrenados esta semana (debajo del calendario).
- Último entrenamiento, que lleva a su detalle, con su volumen total y cuántos récords de peso hubo
  (1.20.0).
- **Subida de rango** (1.20.0): al terminar un entrenamiento, si algún músculo subió de rango aparece
  un aviso con el color del metal y vibración.
- **Compartir racha** (botón junto al saludo): tarjeta de imagen con la racha, la mejor racha y la semana.

## Rutina (pestaña Entrenar)
- Semana en lista: día, grupos musculares y número de ejercicios; hoy resaltado en verde.
- Edición de grupos musculares por día (15 grupos).
- Detalle del día con foto y equipo de cada ejercicio.
- **Orden del entrenamiento** (botón en el detalle del día): reordenar arrastrando o con flechas.
- Selector de ejercicios por grupo con búsqueda; los elegidos aparecen arriba.
- Ejercicios personalizados.
- **Compartir rutina** (Editar rutina semanal): archivo `.json` por el menú del sistema.
- **Importar rutina**: eligiendo el archivo o abriéndolo desde WhatsApp/Archivos. Enlaza con los
  ejercicios propios (clave del catálogo o nombre sin acentos), crea como personalizados los que
  falten, vuelve a mostrar los archivados que use y pide confirmación antes de reemplazar la rutina.
  No toca historial, récords ni objetivos.

## Catálogo de ejercicios
- **187 ejercicios** con barra, mancuernas, máquinas, poleas, Smith, barra Z y peso corporal.
- Cada uno tiene:
  - Nombre en español, grupo y equipo.
  - Músculos principales y secundarios.
  - Instrucciones breves.
  - 2 fotos (inicio y fin del movimiento).
- Fuente: free-exercise-db (dominio público). Funciona sin internet y pesa unos 8 MB.
- Los ejercicios que el usuario ya tenía se enlazan al catálogo por nombre (sin importar acentos ni
  mayúsculas) o por su nombre anterior, y toman el nombre, fotos e instrucciones del catálogo.
- Si había dos iguales, el repetido se une al del catálogo: rutina, historial, objetivos y récords
  pasan a ese, y el repetido se archiva.
- **No se pueden crear ejercicios con un nombre que ya existe**; el diálogo dice cuál y en qué grupo.
- Búsqueda con filtros por grupo muscular y por equipo.

## Navegación (1.19.0)
- Entre pestañas principales hay fundido; al abrir un detalle se desliza desde la derecha y al volver
  regresa. En Feed y Perfil se puede deslizar hacia abajo para recargar.

## Entrenamiento
- **Nuevo récord** (1.20.0): al marcar una serie que supera tu mayor peso anterior en ese ejercicio
  aparece un aviso verde arriba, con vibración, una vez por ejercicio. No cuenta calentamientos ni
  aproximaciones.
- **Barra de acción inferior (1.16.0)** en cada ejercicio: marcar la siguiente serie, pasar al
  siguiente ejercicio y flechas de anterior/siguiente. Vibra al marcar. Barra de avance y "Finalizar
  entrenamiento" al final de la lista. La foto y la figura se pliegan si ya hay registro anterior.
- **Iniciar** crea el entrenamiento con los ejercicios del día y muestra primero la **lista de
  ejercicios**. Cada uno muestra:
  - Foto, nombre, grupo y equipo.
  - Último rendimiento ("Última: 80 × 8 · 80 × 7").
  - Estado: pendiente (0/3), en progreso (2/3) o completado (✓ verde).
- Al tocar un ejercicio se abre su **pantalla individual**:
  - Animación de la técnica (alterna la foto de inicio y la de fin) y mapa anatómico de frente y
    espalda, con los músculos principales en verde y los secundarios en morado.
  - Nombre, grupo, equipo y lista de músculos.
  - "Última vez" con todas las series anteriores.
  - Tabla de series: SERIE, ANTERIOR, KG/LB, REPS y ✓.
  - "Cómo hacerlo" con instrucciones numeradas.
  - Navegación entre ejercicios deslizando o con flechas ("3 de 7").
- **Series**:
  - Agregar, editar y eliminar series.
  - Las nuevas se prellenan con la última vez (incluido su tipo).
  - Tocar "Anterior" copia la serie de la vez pasada; también existe la opción "Igual que la vez
    pasada" en el menú de la serie.
  - Solo cuentan las marcadas con ✓. Al finalizar se descartan las no marcadas.
- **Tipos de serie** (se eligen tocando el número de la serie):
  - Normal.
  - Calentamiento (C) y Aproximación (A): no consumen número ni cuentan como series efectivas.
  - Drop set (D): registra varias bajadas con su propio peso y repeticiones. Sugiere un 20 % menos
    en cada bajada.
  - Rest-pause (RP): registra mini series después de la principal.
  - Al fallo (F).
  - PR.
- **Superseries**: desde el menú del entrenamiento se vinculan 2 o más ejercicios.
  - Se muestran agrupados con una barra morada.
  - Al marcar una serie pasa al siguiente ejercicio del grupo, y el descanso empieza solo al cerrar
    la ronda.
  - Se puede quitar un ejercicio de la superserie.
- **Temporizador de descanso**:
  - Arranca al marcar una serie.
  - Botones −15 s, +15 s y Saltar.
  - Vibra al terminar y sigue corriendo aunque cambies de pantalla.
  - Duración configurable en Ajustes (apagado, o de 30 s a 5 min; 1:30 por defecto).
  - Con la app en segundo plano: cuenta regresiva en las notificaciones y aviso con vibración al
    terminar (servicio en primer plano; se puede apagar en Ajustes).
- **Calcular con discos** (ejercicios con barra, barra Z, Smith o máquina): botón de disco junto al
  peso. Discos de 20, 15, 10, 5 y 2.5 kg por lado más el peso de la barra (20 kg; Z 10 kg) o de la
  máquina por lado, que se recuerda por ejercicio. Al abrirlo con un peso ya puesto, propone los
  discos. La serie guarda solo el total.
- **Nota fija del ejercicio** en su página (máx. 300 caracteres); se ve cada vez que lo haces.
- **Reordenar ejercicios** (menú › Reordenar ejercicios): arrastrando o con flechas; las superseries
  se mueven juntas.
- **Pantalla encendida** mientras estás en un entrenamiento (se puede apagar en Ajustes).
- **"Ver progreso"** en el menú de cada ejercicio abre su gráfica.
- **"Guardar en récords"** desde el menú de una serie (acción manual).
- **Guardado automático**: cada cambio se guarda en la base al instante. Si sales o se cierra la app,
  el entrenamiento sigue en curso.
- Finalizar (con resumen de cuántas series se guardan) o descartar con confirmación.

## Historial
- Agrupado por **mes y año** con encabezado fijo y conteo de entrenamientos.
- Cada fila muestra fecha (día y día de la semana), grupos musculares, número de ejercicios y duración.
- **Búsqueda** por nombre de ejercicio y **filtros** por grupo muscular, ejercicio y rango de fechas,
  resueltos con consultas SQL.
- **Carga progresiva**: 60 entrenamientos a la vez, más al acercarse al final.
- **Detalle**:
  - Duración, ejercicios, series efectivas y volumen total.
  - Cada ejercicio con su foto y la etiqueta de superserie.
  - Series con número o tipo, peso, repeticiones y etapas de drop o rest-pause.
- Eliminar un entrenamiento con confirmación. Los registros antiguos nunca se borran solos.
- **Editar un entrenamiento terminado** (lápiz en el detalle): misma pantalla del entrenamiento, sin
  temporizador ni "última vez". Las series nuevas entran ya marcadas; al tocar Listo se quitan las
  que queden sin marcar. Fechas y duración se conservan. Si no queda ninguna serie, ofrece eliminarlo.
- Tocar un ejercicio del detalle abre su gráfica de progreso.
- **Compartir entrenamiento**: tarjeta de imagen (1080×1350) con grupos, datos, la mejor serie de
  cada ejercicio (hasta 6) y la racha, con vista previa antes de enviar.

## Récords personales
- Se registran **a mano**: ejercicio, peso, repeticiones, fecha y nota opcional.
- Se pueden editar y eliminar.
- Agrupados por ejercicio.
- No se generan ni duplican automáticamente a partir del historial.
- Botón para compartir cada récord como tarjeta de imagen.

## Progreso
- **Cuerpo**:
  - Registro con fecha: peso y altura arriba (la altura se precarga con la última).
  - "Datos corporales": masa de grasa, masa libre de grasa y masa muscular, cada una en % o en kg
    (se convierte con el peso del registro o el último).
  - "Medidas en cm": pecho, cintura, cadera, brazo y pierna.
  - IMC automático con su clasificación.
  - Gráfica de peso, resumen de composición corporal (% y kg) y lista de registros.
  - Gráfica de medidas y composición: se elige cintura, pecho, cadera, brazo, pierna, % de grasa,
    % de músculo o % libre de grasa (solo las que tienen datos); último valor y cambio desde el inicio.
- **Objetivos**:
  - De peso corporal y de ejercicio: progreso automático.
  - Personales: progreso manual.
- **Fotos**:
  - Tomar foto con la cámara de la app: permiso de cámara con explicación, foto anterior como guía
    semitransparente, temporizador (3 o 10 s), cámara frontal o trasera, y revisión antes de guardar.
  - O elegir de la galería con el selector del sistema (sin permisos), **varias a la vez** (hasta
    30). Cada una toma la fecha en que se tomó (EXIF); sin ese dato, la de hoy.
  - Se guardan comprimidas, en cuadrícula por mes, con visor, nota y opción de eliminar.
  - **Comparar fotos** (con 2 o más): el botón activa la selección en la galería; se marcan 2 fotos
    y se abren lado a lado (la más antigua como "antes"). Tocar una foto la cambia; elegir la del otro
    lado las intercambia. Muestra el tiempo entre ellas, el cambio de peso (registro a 7 días o menos
    de cada foto) y las notas.
- **Ejercicios**:
  - Lista de los ejercicios hechos (sesiones, última fecha y mejor peso).
  - Gráfica por ejercicio con métricas según el tipo: peso máximo, 1RM estimado (Epley), volumen,
    repeticiones máximas o totales, mejor tiempo. Mejor marca, última vez y cambio desde la primera
    sesión; lista de sesiones que abre cada entrenamiento.
  - Cuenta solo series marcadas de entrenamientos terminados, sin calentamiento.
- **Rangos (1.15.0)**:
  - Figura de frente y espalda con cada grupo pintado según su rango: Bronce, Plata, Oro, Platino,
    Diamante o Heroico (sin series en 90 días queda gris). Cardio no tiene rango.
  - Por músculo: rango, ejercicio y serie que lo dan, y el peso que falta (mismas repeticiones) para
    el siguiente rango.
  - Cálculo en el teléfono: mejor serie efectiva (marcada, sin calentamiento ni aproximación, de 1 a 20
    repeticiones) de los últimos 90 días; 1RM de Epley (hasta 12 reps); equipo convertido a "equivalente
    con barra" (mancuerna ×1.6 por mano, máquina ×0.75, polea ×0.8, Smith ×0.85; prensa ×0.45 y otras
    máquinas con su propio factor); en peso corporal cuenta una parte del cuerpo más el lastre.
    Se divide entre el peso corporal y se ajusta por peso, estatura, edad y sexo (cortes para mujeres
    ×0.7 en tren superior y ×0.8 en tren inferior). Es una estimación, no una medición.
  - Necesita sexo, estatura y peso (pantalla "Tus datos").
  - "Mostrar mis rangos en mi perfil" (requiere cuenta, apagado por defecto): sube solo el rango de
    cada músculo. Quien lo muestra tiene "Comparar rangos" en su perfil.

## Perfil: tus rangos (1.20.0)
- Arriba del Perfil propio, con o sin cuenta: la figura de rangos y tu mejor músculo. "Ver detalle"
  abre Progreso › Rangos.

## Red social (1.9.0, requiere cuenta)
- Feed vacío (1.20.0): un solo aviso con "Buscar personas" y "Publicar algo".
- **Perfil**: inicial como avatar, nombre, @usuario, frase editable (hasta 150), seguidores y
  siguiendo; botones "Editar perfil" y "Cuenta"; lista de rutinas publicadas y de personas seguidas.
  Sin sesión muestra "Únete a la comunidad" y el acceso a rutinas recomendadas.
- **Publicar rutina**: la semana actual (días, grupos y ejercicios) con nombre (3 a 60), descripción
  (hasta 500), objetivo y nivel. No se publican pesos, historial ni fotos. Se quita desde su pantalla.
- **Buscar personas** por @usuario o nombre (desde Perfil o Feed); perfil ajeno con botón
  Seguir/Siguiendo y sus rutinas.
- **Feed**: "Entrenamientos" (los míos y de quienes sigo, con me gusta), "Rutinas de quienes sigues"
  y "Más copiadas".
- **Compartir en el Feed (1.10.0)**: en el detalle de un entrenamiento terminado, con comentario
  opcional (hasta 280). Se publican grupos, duración, ejercicios, series, volumen y la mejor serie de
  cada ejercicio (pesos en kg; cada quien los ve en su unidad). Estados: "Compartido en el Feed"
  (Quitar) o "Pendiente de enviar" (Reintentar, Quitar) si no había conexión; lo pendiente se envía al
  abrir la app o el Feed. Sin sesión, el botón lleva a iniciar sesión.
- **Me gusta**: uno por persona y entrenamiento; tocar otra vez lo quita. En el perfil de cada
  persona salen sus entrenamientos compartidos y los propios se pueden quitar.
- **Publicaciones (1.14.0)**: botón + del Feed o "Nueva" en mi Perfil abre "Nueva publicación": texto
  (hasta 500) y una foto opcional del selector de fotos (vista previa, se puede quitar). Se sube
  reducida a 1280 px. Sale en "Publicaciones" del Feed y del perfil, con me gusta, comentarios y
  avisos; el autor la borra con el bote. Sin conexión muestra el error y conserva lo escrito.
- **Foto de perfil (1.12.0)**: en mi Perfil, tocar el círculo con el icono de cámara: Elegir/Cambiar
  foto (selector de fotos de Android) o Quitar foto. Se sube recortada a 512 × 512 (JPEG, < 300 KB) y
  reemplaza la inicial en todos los lugares donde aparece una persona.
- **Comentarios (1.11.0)**: "Comentar" / "N comentarios" en cada entrenamiento abre su pantalla con
  los comentarios y un campo para escribir (hasta 500). Borran el autor del comentario y el dueño del
  entrenamiento, con confirmación.
- **Avisos (1.11.0)**: campana en el Feed con un contador de nuevos; la pantalla Avisos lista quién me
  siguió, dio me gusta o comentó (los últimos 40) y marca "Nuevo" lo no visto. Al abrirla todo queda
  visto (ajuste local `notices_seen_at`). Solo dentro de la app, sin notificaciones push.
- **Retos (1.11.0)**: desde el Feed. Crear (nombre, días entrenados o volumen, fechas: este mes,
  próximo mes o 4 semanas desde hoy, meta opcional en días o en la unidad de peso) o unirse con un
  código de 6 caracteres. El detalle muestra fechas, días restantes, código (botón compartir), meta y la
  tabla ordenada con barra de avance. El avance lo calcula el teléfono (días distintos con
  entrenamiento terminado, o kilos de series efectivas dentro de las fechas) y sube solo el número.
  El creador puede eliminarlo; los demás, salir.
- **Detalle de rutina**: autor, descripción, ejercicios por día y "Copiar a mi rutina", que abre la
  confirmación de importar y reemplaza la semana. Copiar una rutina ajena suma una copia.
- **Rutinas recomendadas**: cuestionario de objetivo, experiencia, días (2 a 6) y sexo, guardado solo
  en el teléfono (Cambiar respuestas). Muestra "Para ti" (3 mejores de las 9 rutinas base), "De la
  comunidad" (más copiadas del mismo objetivo) y "Otras rutinas base". Funciona sin cuenta con las
  rutinas base. Se abre solo la primera vez que se inicia sesión.

## Ajustes
- **Cuenta (opcional, 1.7.0)** en el servidor propio (PocketBase en la laptop):
  - **Continuar con Google** (1.8.0): selector de cuentas del teléfono; la primera vez pide el
    @usuario. Al instalar o actualizar se ofrece una vez (Google, correo o "Ahora no").
  - Crear cuenta con correo, nombre de usuario único (`@usuario`: minúsculas, números, punto y guion
    bajo; 3 a 20) y nombre visible opcional. Iniciar sesión con correo o nombre de usuario.
  - Editar nombre de usuario y nombre, cerrar sesión (solo en el teléfono) y eliminar la cuenta del
    servidor (los datos del teléfono no se tocan).
  - Mensajes de error en español (nombre ocupado, correo repetido, contraseña corta, sin conexión,
    demasiados intentos). La sesión se renueva al abrir la pantalla.
  - El servidor (`https://gymserver.tailff5fa0.ts.net`) es fijo y no se muestra al usuario (1.7.1).
  - La sesión no entra en el respaldo automático ni en el ZIP. Aún no hay recuperación de contraseña
    por correo (el servidor no tiene correo configurado).
- Nombre y unidad de peso (kg o lb; todo se guarda en kg).
- Descanso entre series, aviso de descanso en segundo plano y pantalla encendida.
- **Recordatorio de entrenamiento** (apagado por defecto) con hora elegible: notificación los días con
  rutina si aún no entrenaste. Sobrevive a reinicios y actualizaciones.
- **Privacidad**: bloqueo con huella, rostro o PIN al abrir la app o al volver después de un minuto.
  No entra en el respaldo (depende de cada teléfono).
- Editar rutina y ejercicios personalizados (crear, editar y archivar). A un personalizado se le
  puede poner, cambiar o quitar una **foto propia** de la galería; se ve en listas, rutina y
  entrenamiento, y entra en el respaldo.
- **Respaldo**:
  - Exportar a un archivo ZIP con datos, fotos y ajustes.
  - Importar un respaldo: reemplaza todo y acepta respaldos de la versión 1.0. Si falla, las fotos
    actuales se conservan.
- Respaldo automático de Android: en la nube, la base de datos y los ajustes (sin fotos); en la
  transferencia entre teléfonos, todo.
- Acerca de, con créditos de las fuentes del catálogo y del mapa anatómico.
