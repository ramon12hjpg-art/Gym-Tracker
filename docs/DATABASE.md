# Base de datos

Room, archivo `gym_tracker.db`, **versión 1**. El esquema se exporta en
`app/schemas/com.ramon.gymtracker.data.db.GymDatabase/1.json` (está en git y es necesario para las
migraciones). Definiciones: `data/db/Entities.kt`, `data/db/Daos.kt`, `data/db/GymDatabase.kt`.

Los enums (`MuscleGroup`, `ExerciseType`, `GoalType`) se guardan como **texto con su nombre**
(p. ej. `"PECHO"`). Por eso **nunca se debe renombrar ni quitar un valor de esos enums**: los datos
guardados dejarían de leerse. Agregar valores nuevos sí es seguro.

## Diagrama de relaciones

```
exercises ─┬─< routine_exercises            (FK exerciseId, CASCADE)
           │
           └ ┄ ┄ workout_exercises.exerciseId (sin FK: referencia "suave", el historial guarda copia)
           └ ┄ ┄ goals.exerciseId             (sin FK)

routine_day_muscles                          (independiente; clave día + grupo)

workouts ──< workout_exercises ──< workout_sets   (FK con CASCADE en ambos niveles)

body_entries                                 (independiente)
photos                                       (independiente; el archivo vive en filesDir/photos)
```

`──<` = uno a muchos con llave foránea. `┄` = guarda el id pero sin llave foránea.

## Tablas

### `exercises` — biblioteca de ejercicios
| Columna | Tipo | Notas |
|---|---|---|
| `id` | Long PK autoincremental | |
| `name` | String | |
| `muscleGroup` | MuscleGroup | |
| `type` | ExerciseType | `REPS` (peso × reps) o `TIME` (segundos) |
| `isCustom` | Boolean | creado por el usuario |
| `isArchived` | Boolean | **nunca se borra**: se archiva y se oculta de listas y rutina |

Se siembra con `ExerciseLibrary.defaultExercises()` cuando la tabla está vacía.

### `routine_day_muscles` — grupos de cada día
PK compuesta (`dayOfWeek`, `muscleGroup`). `dayOfWeek`: 1 = lunes … 7 = domingo. Un día sin filas
es día de descanso.

### `routine_exercises` — ejercicios elegidos por día
PK compuesta (`dayOfWeek`, `exerciseId`), `position` para el orden. FK `exerciseId → exercises.id`
con `CASCADE` (en la práctica no se dispara porque los ejercicios no se borran). Índice en
`exerciseId`.
- Al quitar un grupo de un día se quitan sus ejercicios (`RoutineDao.setDayMuscles`).
- Al cambiar el grupo de un ejercicio personalizado se quita de la rutina.

### `workouts` — entrenamientos
| Columna | Tipo | Notas |
|---|---|---|
| `id` | Long PK | |
| `startedAt` | Long (epoch ms) | |
| `finishedAt` | Long? | **`null` = en curso**. Solo puede haber uno en curso |
| `routineDayOfWeek` | Int? | día de rutina con que se inició (null = libre) |

Índice en `finishedAt`.

### `workout_exercises` — ejercicios de un entrenamiento
FK `workoutId → workouts.id` con `CASCADE`. Guarda **copia** de `exerciseName`, `muscleGroup` y
`exerciseType` para que el historial no cambie si se edita o archiva el ejercicio. `exerciseId` se usa
para agrupar récords y "la última vez". `position` para el orden. Índices en `workoutId` y `exerciseId`.

### `workout_sets` — series
FK `workoutExerciseId → workout_exercises.id` con `CASCADE`.
| Columna | Tipo | Notas |
|---|---|---|
| `position` | Int | orden |
| `weightKg` | Double | siempre en kg; 0 = peso corporal |
| `reps` | Int | repeticiones, o **segundos** si el ejercicio es `TIME` |
| `isCompleted` | Boolean | solo las marcadas (✓) cuentan |

### `body_entries` — registros corporales
`date` = `LocalDate.toEpochDay()` (día, no instante). Campos opcionales: `weightKg`,
`bodyFatPercent`, `chestCm`, `waistCm`, `hipCm`, `armCm`, `legCm`. Índice en `date`.

### `goals` — objetivos
| Columna | Notas |
|---|---|
| `type` | `BODY_WEIGHT`, `EXERCISE` o `CUSTOM` |
| `title` | texto |
| `exerciseId` | solo para `EXERCISE` (sin FK) |
| `startValue`, `targetValue` | en kg para peso/ejercicio; unidad libre en `CUSTOM` |
| `manualCurrent` | valor actual, solo `CUSTOM` |
| `customUnit` | etiqueta de unidad, solo `CUSTOM` |
| `createdAt` | epoch ms |

El valor actual de `BODY_WEIGHT` y `EXERCISE` no se guarda: se calcula de `body_entries` y de las
series completadas.

### `photos` — metadatos de fotos
`fileName` (archivo en `filesDir/photos`), `date` (epoch ms), `note`. Índice en `date`. Al borrar
una foto se borra la fila y luego el archivo.

## Reglas importantes

- **Entrenamiento en curso**: se crea en Room al iniciar, así sobrevive al cierre de la app.
  `WorkoutRepository.startWorkout` devuelve el que ya existe en lugar de crear otro.
- **Finalizar** (`WorkoutRepository.finishWorkout`, en una transacción): borra series no marcadas,
  borra ejercicios sin series, pone `finishedAt`. Si no queda nada, borra el entrenamiento.
- **Estadísticas y récords** solo consideran entrenamientos con `finishedAt` no nulo, series con
  `isCompleted = 1` y `reps > 0`.
- **Actualizaciones de series por campo** (`updateSetWeight`, `updateSetReps`,
  `updateSetCompleted`): evitan que una copia vieja sobrescriba otro cambio. No reemplazar por un
  `@Update` de la entidad completa.
- **Borrar un entrenamiento** borra en cascada sus ejercicios y series.

## Respaldo

`BackupManager` exporta un ZIP con `data.json` (todas las tablas + nombre y unidad,
`formatVersion = 1`) y `photos/`. Las entidades son `@Serializable` y se usan tal cual en el JSON.

Importar sigue este orden seguro:
1. Extraer todo a `filesDir/photos_restore`. Si falla, no se tocó nada.
2. Reemplazar las tablas en una transacción.
3. Intercambiar carpetas con `PhotoStorage.replaceAllWith`: `photos` → `photos_previous`, luego
   `photos_restore` → `photos`, y al final se borra la anterior. Si el intercambio falla, se regresan
   las fotos anteriores.

**Respaldo automático de Android** (`res/xml/data_extraction_rules.xml`):
- La nube incluye la base de datos y `files/datastore/` (ajustes), pero no las fotos, por el límite de
  25 MB.
- La transferencia entre dispositivos incluye todo.
- Si creas archivos nuevos en `filesDir` que deban respaldarse, agrégalos a esas reglas.

**Si cambias una entidad, piensa también en el respaldo:**
- Columna nueva → dale valor por defecto en la data class, para que los respaldos viejos (sin ese
  campo) se sigan importando (`ignoreUnknownKeys = true` cubre el caso inverso).
- Tabla nueva → agrégala a `BackupData`, a `BackupDao`, a la exportación, a la importación y a
  `TABLES_CHILD_FIRST` (hijos antes que padres).
- Cambio incompatible → sube `FORMAT_VERSION` y convierte los respaldos viejos al importar.

## Migraciones

Hoy no hay migraciones porque la base sigue en la versión 1. `GymDatabase.create()` **no** usa
`fallbackToDestructiveMigration`: si un cambio de esquema no tiene migración, la app fallará al abrir en
lugar de borrar los datos. Así debe seguir.

Pasos para cualquier cambio de esquema:

1. Modifica la entidad y sube `version` en `@Database` (1 → 2).
2. Agrega la migración:
   - Cambios simples (tabla nueva, columna nueva con valor por defecto, índice):
     `autoMigrations = [AutoMigration(from = 1, to = 2)]`.
   - Renombrar o borrar columnas o tablas: `AutoMigration` con `spec` (`@RenameColumn`,
     `@DeleteColumn`…) o una `Migration(1, 2)` manual con SQL, registrada con `.addMigrations(...)`.
3. Compila: Room genera `2.json` en `app/schemas/`. **Haz commit de ese archivo.**
4. Agrega una prueba con `MigrationTestHelper` (dependencia `room-testing` ya incluida) que cree la
   base en v1 con datos, migre a v2 y verifique que los datos siguen ahí.
5. Revisa el respaldo (sección anterior).
6. Prueba en el emulador instalando la versión nueva **encima** de la vieja con datos.
7. Actualiza este documento y `CHANGELOG.md`.
