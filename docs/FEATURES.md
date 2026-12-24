# Funcionalidades implementadas

Estado de la versión 1.0.1 (versionCode 2). Actualiza este archivo cada vez que se agregue o cambie una
funcionalidad.

## General
- App **100% offline**: no tiene login ni servidores y no pide ningún permiso.
- Tema oscuro propio: fondo #0B0B0D, tarjetas #17171B, acentos morado #A78BFA, verde #4ADE80 y azul
  #60A5FA. Cada grupo muscular tiene su color.
- Barra inferior con 5 secciones: Inicio, Entrenar, Historial, Progreso y Ajustes.
- Ícono adaptativo (mancuerna morada y verde) con versión monocromática.
- Estados vacíos con mensaje y acción en todas las listas.

## Inicio (Dashboard)
- Al primer inicio pregunta el nombre una sola vez ("Omitir" lo deja vacío). El saludo cambia según la
  hora (Buenos días / Buenas tardes / Buenas noches).
- Tarjetas con datos reales: entrenamientos del año, días entrenados esta semana, racha actual y peso
  actual.
- Semana actual con un punto por día (entrenado, descanso, hoy) y gráfica de series completadas por día.
- Próximo entrenamiento según la rutina y último entrenamiento realizado (lleva a su detalle).
- Acceso para continuar el entrenamiento en curso.

## Rutina semanal (Entrenar)
- Vista de los 7 días con sus grupos musculares y número de ejercicios; los días sin grupos son de
  descanso.
- Edición de grupos musculares por día (15 grupos).
- Detalle del día: ejercicios agrupados por grupo muscular.
- Selector de ejercicios por grupo, con búsqueda y orden de selección.
- Biblioteca inicial de ejercicios. Los ejercicios pueden ser por repeticiones o por tiempo.
- Ejercicios personalizados creados desde el selector o desde Ajustes.

## Entrenamiento en curso
- Iniciar el entrenamiento de cualquier día de la rutina, incluso en día de descanso ("Entrenar de
  todos modos").
- Cronómetro de duración.
- Por cada ejercicio:
  - Series con peso y repeticiones (o segundos en ejercicios por tiempo).
  - Agregar y eliminar series.
  - Marcar una serie como hecha (✓), solo si tiene repeticiones mayores a 0.
- "La última vez": muestra las series anteriores del ejercicio y las usa para prellenar las nuevas.
- Agregar ejercicios extra durante la sesión (búsqueda en toda la biblioteca) y quitarlos.
- **Se guarda automáticamente** en la base de datos: sobrevive a salir de la pantalla o cerrar la app.
  Un aviso permite continuarlo.
- Finalizar entrenamiento: avisa cuántas series se guardarán; descarta las no marcadas y los ejercicios
  vacíos. Si no quedó nada, el entrenamiento se descarta.
- Descartar el entrenamiento con confirmación.
- Unidad kg o lb según los ajustes.

## Récords personales
- Se calculan automáticamente a partir de las series completadas:
  - Ejercicios por repeticiones: mayor peso, más repeticiones con un peso dado y 1RM estimado (Epley).
  - Ejercicios por tiempo: mayor duración.
- Al finalizar aparece el diálogo "¡Nuevo récord personal!" si se superó una marca anterior. La primera
  vez que se hace un ejercicio no cuenta como récord.
- Pantalla "Récords personales" con el mejor registro de cada ejercicio.

## Historial
- Lista de entrenamientos terminados con fecha, duración, número de ejercicios y series, y grupos
  musculares.
- Detalle de solo lectura con todos los ejercicios y series.
- Eliminar un entrenamiento con confirmación.
- El historial no cambia si después se edita la rutina o se edita o archiva un ejercicio.

## Progreso
- **Cuerpo**: registro de peso con fecha (selector de fecha), medidas opcionales (grasa corporal, pecho,
  cintura, cadera, brazo y pierna), gráfica de evolución del peso, lista de registros y eliminación.
- **Objetivos**:
  - De peso corporal y de ejercicio: el progreso se calcula solo.
  - Personales: con unidad libre y progreso actualizado a mano.
  - Barra de progreso (sirve tanto para subir como para bajar) y eliminación.
- **Fotos**:
  - Se agregan con el selector de fotos del sistema, sin permisos.
  - Se guardan comprimidas en el almacenamiento interno de la app.
  - Cuadrícula agrupada por mes.
  - Visor con nota editable y opción de eliminar.

## Ajustes
- Cambiar el nombre.
- Unidad de peso: kilogramos o libras (los datos se guardan siempre en kg).
- Acceso para editar la rutina semanal.
- Ejercicios personalizados: crear, editar (nombre, grupo, tipo) y eliminar (en realidad se archivan).
  Cambiar el grupo lo quita de la rutina.
- **Respaldo**:
  - Exportar a un archivo .zip con todos los datos y fotos.
  - Importar un .zip, que reemplaza todos los datos actuales (pide confirmación). Si falla, las
    fotos actuales se conservan.
- **Respaldo automático de Android**:
  - En la nube de Google se guardan la base de datos y los ajustes, sin fotos.
  - Al pasar a un teléfono nuevo con la transferencia de Android se copia todo.
- Acerca de Gym Tracker. Aclara que la app no ofrece recomendaciones médicas.
