# Arquitectura

Gym Tracker es una app de un solo módulo (`:app`) y una sola Activity, con interfaz 100% Jetpack
Compose y datos locales en Room. No usa red.

## Tecnologías y dependencias

| Área | Tecnología | Versión |
|---|---|---|
| Build | Android Gradle Plugin (Kotlin integrado), Gradle wrapper | AGP 9.3.3, Gradle 9.5.0 |
| Lenguaje | Kotlin (JVM 17) | 2.3.21 |
| SDK | compileSdk / targetSdk 37, **minSdk 33 (Android 13)** | — |
| UI | Compose BOM, Material 3, material-icons-extended | 2026.02.01, 1.7.8 |
| Navegación | Navigation Compose con rutas tipadas (kotlinx.serialization) | 2.10.2 |
| Estado | Lifecycle ViewModel + `collectAsStateWithLifecycle` | 2.11.1 |
| Base de datos | Room (KSP, plugin de Room, esquema exportado) | 2.8.5 / KSP 2.3.16 |
| Preferencias | DataStore Preferences | 1.2.1 |
| Cuenta con Google | Credential Manager (`credentials`, `credentials-play-services-auth`) + `googleid` | 1.5.0 / 1.1.1 |
| Serialización | kotlinx-serialization-json (rutas y respaldo) | 1.10.0 |
| Imágenes | Coil 3 (`coil-compose`) | 3.3.0 |
| Cámara | CameraX (`camera-camera2`, `camera-lifecycle`, `camera-view`) para fotos de progreso | 1.5.1 |
| Bloqueo | `BiometricPrompt` del sistema (sin librería; minSdk 33) | — |
| Pruebas | JUnit 4, AndroidX Test, room-testing | — |

Todas las versiones están en `gradle/libs.versions.toml`. El release tiene R8 activado
(`optimization { enable = true }`). Debug y release se firman con `keystore/gymtracker.keystore`
(fuera de git; ver "Llave de firma" en `CLAUDE.md`).

## Capas

```
com.ramon.gymtracker
├── GymTrackerApp.kt      Application + AppContainer (inyección manual de dependencias)
├── MainActivity.kt       edge-to-edge, GymTrackerTheme { GymTrackerNavHost() }
├── data/                 Fuente de verdad: Room, DataStore y archivos
│   ├── db/               Entities.kt, Daos.kt, GymDatabase.kt
│   ├── model/            MuscleGroup (enum), ExerciseType, ExerciseLibrary (biblioteca de la v1, siembra inicial)
│   ├── catalog/          ExerciseCatalog (catálogo JSON + sincronización), Equipment, Anatomy (mapa de músculos)
│   ├── RestTimer.kt           Temporizador de descanso (vive en el AppContainer)
│   ├── RestAlerts.kt          RestNotifier + RestAlertService: notificación del descanso en segundo plano
│   ├── TrainingReminder.kt    Alarma diaria del recordatorio + receptor (alarma, reinicio, actualización)
│   ├── WorkoutRepository.kt   Operaciones de varios pasos sobre entrenamientos
│   ├── SettingsRepository.kt  Nombre y unidad (DataStore)
│   ├── AccountRepository.kt   Cuenta opcional en PocketBase (HttpURLConnection + DataStore `account`)
│   ├── GoogleSignIn.kt        Selector de Google (Credential Manager) → ID token para el servidor
│   ├── PhotoStorage.kt        Copia/compresión de fotos en filesDir/photos
│   ├── BackupManager.kt       Exportar/importar ZIP (data.json + photos/)
│   └── RoutinePlan.kt         DayPlan y observeWeekPlan() (los 7 días)
├── domain/               Lógica pura (sin Android), cubierta por pruebas unitarias
│   ├── WeightUnit.kt          kg/lb, formato y parseo de números, duración
│   ├── Dates.kt               Formato de fechas es-MX, nombres de días
│   ├── TrainingStats.kt       Racha, inicio de semana, próximo día de rutina
│   ├── ActivityCalendar.kt    Niveles del calendario anual, semanas del año, numeración de series
│   ├── GoalProgress.kt        Progreso de objetivos
│   ├── ExerciseProgress.kt    Sesiones por ejercicio, métricas y 1RM (gráfica de progreso)
│   ├── PlateCalculator.kt     Discos por lado ↔ total, peso base por equipo (PlateLoad)
│   ├── PhotoCompare.kt        Orden, peso cercano y tiempo entre dos fotos; fecha EXIF
│   └── ReminderSchedule.kt    Próxima hora del recordatorio
└── ui/
    ├── AppViewModelProvider.kt  helper appViewModel { container, handle -> VM }
    ├── navigation/              Routes.kt, GymTrackerNavHost.kt (barra inferior)
    ├── theme/                   Theme.kt (paleta, formas, color por grupo muscular)
    ├── components/              Common.kt (tarjetas, diálogos, campos), Charts.kt (Canvas), ReorderDialog.kt
    ├── dashboard/               Inicio
    ├── training/                Rutina, días, selector de ejercicios, entrenamiento en curso
    ├── history/                 Historial, detalle, récords
    ├── progress/                Cuerpo, objetivos, fotos, visor de foto
    └── settings/                Ajustes y ejercicios personalizados
```

### Flujo de datos

```
Room / DataStore ──Flow──▶ ViewModel (combine + stateIn) ──StateFlow──▶ Composable
        ▲                                                                  │
        └──────────── suspend (DAO o repositorio) ◀──── evento del usuario ┘
```

- La UI **nunca** guarda copias del estado: observa `Flow`s de Room, así que cualquier cambio en la
  base se refleja solo en todas las pantallas.
- La mayoría de los ViewModels usan los DAOs directamente. Las operaciones de varios pasos o con
  reglas (iniciar/finalizar entrenamiento, respaldo, fotos) pasan por `WorkoutRepository`,
  `BackupManager` y `PhotoStorage`.
- Las reglas de negocio puras (racha, récords, objetivos, unidades) viven en `domain/` y se prueban sin
  emulador.

### Inyección de dependencias

`AppContainer` (en `GymTrackerApp.kt`) crea una sola instancia de: `GymDatabase`,
`SettingsRepository`, `AccountRepository`, `WorkoutRepository`, `PhotoStorage`, `ExerciseCatalog`, `Anatomy`, `RestTimer` y
`BackupManager`. Desde un composable se accede con `appContainer()` (solo para objetos de lectura como
el catálogo). Las pantallas obtienen su
ViewModel con:

```kotlin
val vm = appViewModel { container, savedStateHandle -> DayDetailViewModel(container.database, ...) }
```

Al arrancar, `GymTrackerApp` siembra la biblioteca de la v1 si `exercises` está vacía y luego sincroniza
el catálogo (`ExerciseCatalog.syncInto`).

## Navegación

Un único `NavHost` (`GymTrackerNavHost.kt`) con rutas `@Serializable` (`Routes.kt`). La barra inferior
aparece en las 4 pestañas principales (`topLevelDestinations`); la pestaña Entreno queda seleccionada
en `TrainingRoute`, `HistoryRoute` y `ProgressRoute`, que muestran arriba `TrainingTabs`.

| Sección (barra) | Ruta | Pantallas secundarias |
|---|---|---|
| Inicio | `DashboardRoute` | — |
| Entreno › Entrenar | `TrainingRoute` | `RoutineEditRoute`, `DayDetailRoute(day)`, `ExercisePickerRoute(day, group)`, `ActiveWorkoutRoute`, `ExerciseSessionRoute(workoutExerciseId, editWorkoutId?)` |
| Entreno › Historial | `HistoryRoute` | `WorkoutDetailRoute(id)`, `EditWorkoutRoute(workoutId)`, `RecordsRoute` |
| Entreno › Progreso | `ProgressRoute` | `PhotoViewerRoute(id)`, `PhotoCompareRoute(first, second)`, `ExerciseProgressRoute(exerciseId)` |
| Feed | `FeedRoute` | `RoutineDetailRoute(remoteId?, baseId?)`, `UserProfileRoute(userId)`, `SearchUsersRoute`, `RecommendRoute` |
| Perfil | `ProfileRoute` | `SettingsRoute` (engrane) › `CustomExercisesRoute`, `AccountRoute(startGoogle)`; además las del Feed |

Al iniciar sesión en `AccountRoute`, si no hay respuestas del cuestionario se abre `RecommendRoute`.

Al finalizar un entrenamiento, `ActiveWorkoutRoute` navega a `WorkoutDetailRoute` y se quita de la pila.

## Dónde está cada ViewModel

| ViewModel | Archivo |
|---|---|
| `DashboardViewModel` | `ui/dashboard/DashboardViewModel.kt` |
| `TrainingViewModel` | `ui/training/TrainingScreen.kt` |
| `RoutineEditViewModel` | `ui/training/RoutineEditScreen.kt` |
| `DayDetailViewModel` | `ui/training/DayDetailScreen.kt` |
| `ExercisePickerViewModel` | `ui/training/ExercisePickerScreen.kt` |
| `ActiveWorkoutViewModel` (lista y pantalla por ejercicio; con `editWorkoutId` edita uno terminado) | `ui/training/ActiveWorkoutViewModel.kt` |
| `HistoryViewModel`, `WorkoutDetailViewModel` | `ui/history/HistoryScreens.kt` |
| `RecordsViewModel` | `ui/history/RecordsScreen.kt` |
| `ProgressViewModel` | `ui/progress/ProgressViewModel.kt` |
| `ExerciseProgressViewModel` (gráfica por ejercicio) y pestaña `ExercisesTab` | `ui/progress/ExerciseProgress.kt` |
| `PhotoViewerViewModel` | `ui/progress/Photos.kt` |
| `PhotoCameraViewModel` (cámara de fotos de progreso) | `ui/progress/PhotoCamera.kt` |
| Bloqueo de la app (`AppLock`, `LockScreen`; lo usa `MainActivity`) | `ui/lock/AppLock.kt` |
| Tarjetas para compartir: contenido (`ShareCards`) y dibujo/envío (`ShareCardRenderer`, `ShareCardDialog`) | `domain/ShareCards.kt`, `ui/share/ShareCardImage.kt` |
| Rutina por archivo: formato y enlace (`RoutineShare`), lectura e importación en transacción | `domain/RoutineShare.kt`, `data/RoutineImport.kt` |
| Rutina recibida de otra app (`AppContainer.pendingRoutine`; `MainActivity` la lee, "Editar rutina" la muestra) | `MainActivity.kt`, `ui/training/RoutineEditScreen.kt` |
| `FileProvider` (solo `cache/share`) | `AndroidManifest.xml`, `res/xml/file_paths.xml` |
| `SettingsViewModel`, `CustomExercisesViewModel` | `ui/settings/SettingsScreens.kt` |
| `AccountViewModel` (cuenta: entrar, crear, editar, cerrar, eliminar; reglas en `domain/Account.kt`) | `ui/settings/AccountScreen.kt` |
| Red social: peticiones al servidor (`SocialRepository`, usa `AccountRepository.request`) | `data/SocialRepository.kt` |
| Entrenamientos compartidos y cola de envío (`WorkoutPostRepository`, tabla `workout_posts`); resumen en `domain/WorkoutPosts.kt`; tarjeta `PostCard` | `data/WorkoutPostRepository.kt`, `ui/social/PostComponents.kt` |
| Datos personales obligatorios ("Tus datos", `PersonalDataViewModel`; reglas en `domain/ProfileData.kt`) | `ui/settings/PersonalDataDialog.kt` |
| Publicaciones normales (`NewPostDialog`, `NewPostViewModel`; foto con `PostImage`) | `ui/social/NewPostDialog.kt` |
| Rangos por músculo: cálculo puro (`MuscleRanks`, `Rank`) | `domain/MuscleRanks.kt` |
| Rangos: series de 90 días, datos corporales y subida opcional (`RankRepository`) | `data/RankRepository.kt` |
| Pestaña Rangos de Progreso (`RanksTab`, `RanksViewModel`) y figura coloreada (`RankMap` en `ui/components/ExerciseVisuals.kt`) | `ui/progress/RanksTab.kt` |
| Comparar rangos con otro perfil (`CompareRanksScreen`, ruta `CompareRanksRoute`) | `ui/social/CompareRanksScreen.kt` |
| Foto de perfil: preparar el JPEG (`AvatarImage`) y caché de imágenes del servidor (`RemoteImageCache`, en `cacheDir`); subida multipart con `AccountRepository.upload` | `data/AvatarImage.kt` |
| Retos y su avance (`ChallengeRepository`; lógica en `domain/Challenges.kt`); comentarios y avisos en `SocialRepository` | `data/ChallengeRepository.kt`, `ui/social/ChallengesScreen.kt`, `ui/social/PostDetailScreen.kt`, `ui/social/NoticesScreen.kt` |
| `FeedViewModel`, `ProfileViewModel`, `SearchUsersViewModel`, `RoutineDetailViewModel`, `RecommendViewModel` | `ui/social/*.kt` |
| Recomendaciones y reglas (`Recommendations`, `SocialRules`, `TrainingProfile`); rutinas base en `AppContainer.baseRoutines` | `domain/Social.kt`, `assets/social/rutinas_base.json` |

## Almacenamiento

| Qué | Dónde |
|---|---|
| Datos | Room, archivo `gym_tracker.db` (ver `DATABASE.md`) |
| Nombre y unidad | DataStore `settings` (`user_name`, `weight_unit`) |
| Sesión de la cuenta | DataStore `account` (token, id, usuario, correo, nombre). La dirección del servidor es la constante `AccountRules.DEFAULT_SERVER_URL`. Excluido del respaldo automático y del ZIP |
| Red | Permiso `INTERNET`; solo HTTPS, sin excepciones (`res/xml/network_security_config.xml`) |
| Fotos | `filesDir/photos/<uuid>.jpg`, máx. 2048 px, JPEG calidad 88 |
| Respaldo | ZIP elegido por el usuario mediante Storage Access Framework |

## Catálogo de ejercicios (assets)

- `assets/catalog/exercises.json`: 186 ejercicios (clave, nombre, grupo, tipo, equipo, músculos,
  pasos, número de fotos, `legacyName`).
- `assets/catalog/anatomy.json`: trazos del cuerpo por músculo (frente y espalda).
- `assets/exercises/<clave>/0.jpg` y `1.jpg`: fotos de inicio y fin (480 px, unos 8 MB en total).
- Se regeneran con `tools/catalog/build_catalog.py`, que lee `tools/catalog/catalogo_es.tsv`
  (nombres e instrucciones en español) y descarga las fotos de free-exercise-db. Ver `CLAUDE.md`.

## Pruebas

- `app/src/test/.../domain/DomainLogicTest.kt`: 16 pruebas de rachas, calendario, numeración de series,
  objetivos y unidades.
- `app/src/androidTest/.../data/DatabaseTest.kt`: 3 pruebas de Room (finalizar, prellenado, drop set,
  superserie y tipos de serie).
- `app/src/androidTest/.../data/MigrationTest.kt`: migración 1 → 2 con datos.
- `app/src/androidTest/.../data/BackupManagerTest.kt`: 2 pruebas del respaldo (exportar e importar
  conserva datos y fotos; un archivo inválido no borra nada).

## Notas de mantenimiento

Ver la sección "Riesgos y deuda técnica" de `ROADMAP.md` para los puntos de organización y
mantenimiento detectados.
