# Gym Tracker — Especificación mejorada

App Android offline (Kotlin, Jetpack Compose, Material 3, Room) para registrar rutina semanal,
entrenamientos, progreso corporal, fotos y récords. Sin login, sin servidores.

## Decisiones técnicas

| Tema | Decisión |
|---|---|
| Paquete | `com.ramon.gymtracker`, minSdk 33 (Android 13+) |
| Persistencia | Room (KSP, esquema exportado en `app/schemas`) + DataStore para preferencias |
| DI | Contenedor manual (`AppContainer`) |
| Navegación | Navigation Compose con rutas tipadas (kotlinx.serialization) |
| Gráficas | Canvas de Compose (sin librerías) |
| Fotos | Photo Picker del sistema (sin permisos), copia comprimida en `filesDir/photos`, metadatos en Room |
| Respaldo | ZIP (data.json + fotos) vía Storage Access Framework; exportar e importar |
| Pesos | Siempre guardados en kg (Double); se convierten solo al mostrar |

## Reglas de dominio

- **Rutina por día**: cada día de la semana tiene grupos musculares y ejercicios propios.
  Un día sin grupos es día de descanso.
- **Historial independiente**: cada ejercicio de un entrenamiento guarda copia de nombre, grupo
  y tipo. Los ejercicios nunca se borran físicamente: se archivan.
- **Entrenamiento en curso**: se guarda en Room desde que inicia (`finishedAt = null`), así
  sobrevive a cierres de la app.
- **Series**: solo las series marcadas como hechas (✓) cuentan. Al finalizar se descartan las no
  marcadas.
- **Tipos de ejercicio**: por repeticiones (peso × reps, peso 0 = peso corporal) o por tiempo
  (segundos).
- **Racha**: días entrenados consecutivos; los días de descanso de la rutina no la rompen, y hoy
  no la rompe mientras no termine.
- **Récords**: calculados de entrenamientos finalizados: mayor peso, más reps con un peso dado,
  1RM estimado (Epley). Se notifica al finalizar si se supera un registro previo.
- **Objetivos**: peso corporal y ejercicio se actualizan solos; los personales, a mano. El progreso
  va del valor inicial a la meta (sirve para subir o bajar).

## Funciones extra aprobadas

1. "La última vez" por ejercicio y series prellenadas.
2. Marcar series como hechas.
3. 1RM estimado.
4. Iniciar la rutina de cualquier día y agregar ejercicios sueltos al entrenamiento.
5. Nombre pedido una vez + pantallas vacías con guía.

## Navegación

Inicio · Entrenamiento · Historial (con Récords) · Progreso (Cuerpo, Objetivos, Fotos) · Ajustes
