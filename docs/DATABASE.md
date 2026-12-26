# Base de datos

Room, archivo `gym_tracker.db`, **versión 5** (desde la 1.10.0). Los esquemas se exportan en
`app/schemas/com.ramon.gymtracker.data.db.GymDatabase/` (`1.json` a `5.json`; están en git y son
necesarios para las migraciones y sus pruebas). Definiciones: `data/db/Entities.kt`, `data/db/Daos.kt`, `data/db/GymDatabase.kt`.

Los enums (`MuscleGroup`, `ExerciseType`, `GoalType`, `SetType`) se guardan como **texto con su nombre**
(p. ej. `"PECHO"`). Por eso **nunca se debe renombrar ni quitar un valor de esos enums**: los datos
guardados dejarían de leerse. Agregar valores nuevos sí es seguro.

## Diagrama de relaciones

```
exercises ─┬─< routine_exercises            (FK exerciseId, CASCADE)
           │
           └ ┄ ┄ workout_exercises.exerciseId (sin FK: referencia "suave", el historial guarda copia)
           └ ┄ ┄ goals.exerciseId             (sin FK)

routine_day_muscles                          (independiente; clave día + grupo)

workouts ──< workout_exercises ──< workout_sets ──< set_segments   (FK con CASCADE en todos los niveles)

personal_records ┄ exercises                (sin FK; guarda copia del nombre)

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
| `catalogKey` | String? | (v2) clave del catálogo incluido en la app; null en personalizados |
| `equipment` | String? | (v2) nombre de `Equipment` (BARRA, MANCUERNA, POLEA, MAQUINA, SMITH…) |
| `baseWeightKg` | Double? | (v4) peso de la barra o de la máquina para la calculadora de discos; null = el de fábrica. En máquinas es por lado |
| `note` | String | (v4) nota fija del ejercicio; `''` por defecto |
| `photoFileName` | String? | (v4) foto propia (ejercicios personalizados), archivo en `filesDir/photos` |

Las fotos, músculos e instrucciones **no** se guardan en la base: se leen de
`assets/catalog/exercises.json` por `catalogKey`. `ExerciseCatalog.syncInto` (al arrancar, y después
de importar un respaldo) agrega los ejercicios nuevos del catálogo y enlaza los que ya existían por
nombre (comparado con `ExerciseNames.normalize`: sin acentos ni mayúsculas) o por `legacyName`, sin
cambiar su id. El enlazado toma nombre, grupo y equipo del catálogo y deja de ser personalizado. Si
hay un repetido activo, se une al del catálogo: `routine_exercises`, `workout_exercises.exerciseId`,
`goals.exerciseId` y `personal_records.exerciseId` pasan al bueno y el repetido se archiva. Si el
grupo cambia, se agrega a `routine_day_muscles` de los días donde está. La versión sincronizada se guarda en DataStore
(`catalog_version`).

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
para "la última vez" y los filtros. `position` para el orden. `supersetGroup` (v2, Int?): los ejercicios
del mismo entrenamiento con el mismo valor forman una superserie. Índices en `workoutId` y `exerciseId`.

### `workout_sets` — series
FK `workoutExerciseId → workout_exercises.id` con `CASCADE`.
| Columna | Tipo | Notas |
|---|---|---|
| `position` | Int | orden |
| `weightKg` | Double | siempre en kg; 0 = peso corporal |
| `reps` | Int | repeticiones, o **segundos** si el ejercicio es `TIME` |
| `isCompleted` | Boolean | solo las marcadas (✓) cuentan |
| `type` | SetType | (v2, por defecto `NORMAL`) NORMAL, WARMUP, APPROACH, DROP, REST_PAUSE, FAILURE, PR. WARMUP y APPROACH no son series efectivas |

### `set_segments` — etapas de drop set y rest-pause (v2)
FK `setId → workout_sets.id` con `CASCADE`. `position`, `weightKg`, `reps`. La primera etapa es la
propia serie; cada fila es una bajada (drop) o mini serie (rest-pause). Al cambiar el tipo de la
serie a otro, se borran sus etapas. Al finalizar se borran las etapas con 0 reps.

### `personal_records` — récords manuales (v2)
`exerciseId` (sin FK), `exerciseName` (copia), `weightKg`, `reps`, `date` (epochDay), `note`.
Índices en `exerciseId` y `date`. Solo los crea el usuario; nunca se generan desde el historial.

### `body_entries` — registros corporales

Desde la 1.13.0 la pantalla "Tus datos" agrega aquí un registro de hoy con peso y estatura cuando
cambian (sin cambio de esquema).
`date` = `LocalDate.toEpochDay()` (día, no instante). Campos opcionales: `weightKg`,
`bodyFatPercent`, `chestCm`, `waistCm`, `hipCm`, `armCm`, `legCm` y, desde la v3, `heightCm`,
`leanMassPercent` y `muscleMassPercent`. Las masas se guardan en % del peso; los kg se calculan al
mostrar. El IMC no se guarda: se calcula con `weightKg` y `heightCm` (o la última altura).
Índice en `date`.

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

### `workout_posts` — entrenamientos compartidos en el Feed (v5)
Una fila por entrenamiento compartido (`workoutId` es la llave, sin llave foránea para no tocar
`workouts`). `accountId` es la cuenta del servidor con la que se compartió; `note` el comentario;
`summaryJson` la copia del resumen (`domain/WorkoutPosts.kt`, pesos en kg) tomada al compartir;
`createdAt` en epoch millis. `remoteId` es null mientras está **pendiente de enviar** (cola sin señal)
y luego guarda el id de `posts` en el servidor. Quitar del Feed borra la fila. Borrar el
entrenamiento no la borra: lo ya publicado se quita desde el Feed o el perfil.

## Reglas importantes

- **Entrenamiento en curso**: se crea en Room al iniciar, así sobrevive al cierre de la app.
  `WorkoutRepository.startWorkout` devuelve el que ya existe en lugar de crear otro.
- **Finalizar** (`WorkoutRepository.finishWorkout`, en una transacción): borra series no marcadas,
  borra ejercicios sin series, pone `finishedAt`. Si no queda nada, borra el entrenamiento.
- **Estadísticas, calendario y metas** solo consideran entrenamientos con `finishedAt` no nulo, series con
  `isCompleted = 1` y `reps > 0`.
- **Actualizaciones de series por campo** (`updateSetWeight`, `updateSetReps`,
  `updateSetCompleted`): evitan que una copia vieja sobrescriba otro cambio. No reemplazar por un
  `@Update` de la entidad completa.
- **Borrar un entrenamiento** borra en cascada sus ejercicios y series.
- **Volumen por entrenamiento** (`WorkoutDao.volumesBetween`, 1.11.0, para los retos): solo
  entrenamientos terminados en el rango; suma peso × reps de series efectivas (sin calentamiento ni
  aproximación). Es una consulta; no cambia el esquema.

## Respaldo

`BackupManager` exporta un ZIP con `data.json` (todas las tablas + nombre y unidad,
`formatVersion = 1`) y `photos/`. Las entidades son `@Serializable` y se usan tal cual en el JSON.
`photos/` incluye las fotos de progreso y, desde la 1.6.0, las fotos propias de ejercicios
(`exercises.photoFileName`).

Importar sigue este orden seguro:
1. Extraer todo a `filesDir/photos_restore`. Si falla, no se tocó nada.
2. Reemplazar las tablas en una transacción.
3. Intercambiar carpetas con `PhotoStorage.replaceAllWith`: `photos` → `photos_previous`, luego
   `photos_restore` → `photos`, y al final se borra la anterior. Si el intercambio falla, se regresan
   las fotos anteriores.

**Respaldo automático de Android** (`res/xml/data_extraction_rules.xml`):
- La nube incluye la base de datos y `files/datastore/` (ajustes), pero no las fotos, por el límite de
  25 MB. Se excluye `datastore/account.preferences_pb` (sesión de la cuenta, 1.7.0) en la nube y en
  la transferencia entre teléfonos.
- La transferencia entre dispositivos incluye todo.
- Si creas archivos nuevos en `filesDir` que deban respaldarse, agrégalos a esas reglas.

**Si cambias una entidad, piensa también en el respaldo:**
- Columna nueva → dale valor por defecto en la data class, para que los respaldos viejos (sin ese
  campo) se sigan importando (`ignoreUnknownKeys = true` cubre el caso inverso).
- Tabla nueva → agrégala a `BackupData` (con valor por defecto `emptyList()`), a `BackupDao`, a la exportación, a la importación y a
  `TABLES_CHILD_FIRST` (hijos antes que padres).
- Cambio incompatible → sube `FORMAT_VERSION` y convierte los respaldos viejos al importar.

## Migraciones

| De → a | Tipo | Cambios |
|---|---|---|
| 1 → 2 | `AutoMigration` | `ALTER TABLE ADD COLUMN` (`exercises.catalogKey`, `exercises.equipment`, `workout_exercises.supersetGroup`, `workout_sets.type DEFAULT 'NORMAL'`) y `CREATE TABLE` (`set_segments`, `personal_records`). No reconstruye ni borra tablas. Probada con `MigrationTest` y con una copia real de los datos del usuario (v1.0 → v1.1.0 en el emulador: todos los conteos se conservaron). |
| 2 → 3 | `AutoMigration` | `ALTER TABLE body_entries ADD COLUMN` `heightCm`, `leanMassPercent`, `muscleMassPercent` (REAL, null). Probada con `MigrationTest` y con una copia real de los datos (v1.1.0 → v1.2.0 en el emulador). |
| 4 → 5 | `AutoMigration` | `CREATE TABLE workout_posts` (único SQL generado; no toca tablas existentes). Probada con `MigrationTest.migra4a5AgregaPublicacionesSinTocarDatos` y con una copia real de los datos del teléfono (v1.9.0 → v1.10.0 en el emulador: todos los conteos se conservaron, `integrity_check` = ok). |
| 3 → 4 | `AutoMigration` | `ALTER TABLE exercises ADD COLUMN` `baseWeightKg` (REAL, null), `note` (TEXT NOT NULL DEFAULT ''), `photoFileName` (TEXT, null). Probada con `MigrationTest` y con una copia real de los datos del teléfono (v1.5.0 → v1.6.0 en el emulador). |

**Cuidado:** agregar un índice a una tabla existente hace que Room la *reconstruya* (copia, borra la
original y renombra). Para tablas con hijos (como `exercises`) evítalo salvo que sea necesario y
pruébalo con datos reales.

`GymDatabase.create()` **no** usa
`fallbackToDestructiveMigration`: si un cambio de esquema no tiene migración, la app fallará al abrir en
lugar de borrar los datos. Así debe seguir.

Pasos para cualquier cambio de esquema:

1. Modifica la entidad y sube `version` en `@Database` (p. ej. 2 → 3).
2. Agrega la migración:
   - Cambios simples (tabla nueva, columna nueva con valor por defecto, índice):
     `AutoMigration(from = 2, to = 3)` en `autoMigrations`.
   - Renombrar o borrar columnas o tablas: `AutoMigration` con `spec` (`@RenameColumn`,
     `@DeleteColumn`…) o una `Migration(2, 3)` manual con SQL, registrada con `.addMigrations(...)`.
3. Compila: Room genera el nuevo `N.json` en `app/schemas/`. **Haz commit de ese archivo.**
4. Agrega una prueba a `MigrationTest` que cree la base en la versión anterior con datos, migre y
   verifique que los datos siguen ahí. Revisa también el SQL generado en
   `app/build/generated/ksp/.../*AutoMigration_*` (que no haya `DROP TABLE`).
5. Revisa el respaldo (sección anterior).
6. Prueba en el emulador instalando la versión nueva **encima** de la vieja con datos.
7. Actualiza este documento y `CHANGELOG.md`.
