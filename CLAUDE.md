# CLAUDE.md — Gym Tracker

Instrucciones permanentes para trabajar en este proyecto. Léelas antes de cada tarea.

## Qué es el proyecto

App Android offline (Kotlin + Jetpack Compose + Room) para registrar entrenamientos, rutina semanal,
progreso corporal, fotos y récords personales. Sin login, sin servidores, sin internet.
El usuario habla español: **todos los textos de la app y la documentación van en español (es-MX)**.

Documentación (mantenla al día):

| Archivo | Contenido |
|---|---|
| `docs/ARCHITECTURE.md` | Capas, paquetes, navegación, dependencias, flujo de datos |
| `docs/FEATURES.md` | Todas las funcionalidades implementadas |
| `docs/DATABASE.md` | Tablas, relaciones, reglas y guía de migraciones |
| `docs/ROADMAP.md` | Pendientes, riesgos conocidos e ideas |
| `CHANGELOG.md` | Historial de cambios |
| `SPEC.md` | Especificación original y reglas de dominio |
| `docs/IOS.md` | App de iPhone (Swift en `ios/`): compilación en GitHub Actions e instalación con xtool |

## Reglas de trabajo (obligatorias)

1. **Nunca elimines funcionalidades existentes** sin autorización explícita del usuario.
2. **No reemplaces código que funciona** solo por preferir otra implementación.
3. **Antes de modificar una funcionalidad, identifica qué depende de ella** (busca usos del DAO,
   entidad, ViewModel o composable) y menciónalo en tu plan.
4. **Nunca cambies la estructura de la base de datos sin una migración.** Lee antes la sección
   "Migraciones" de `docs/DATABASE.md`. Los datos del usuario deben sobrevivir a cada actualización.
5. **Conserva los datos del usuario**: entrenamientos, fotos (`filesDir/photos`), registros corporales,
   objetivos y ajustes. Nunca uses `fallbackToDestructiveMigration`, nunca borres archivos de
   `filesDir` y nunca desinstales la app del teléfono del usuario.
6. **No agregues dependencias** salvo que sean claramente necesarias; justifica cada una.
7. **Mantén el diseño visual actual** (paleta oscura, componentes de `ui/components`) salvo que se pida.
8. **Cambios pequeños y controlados.** No reescribas pantallas ni módulos completos.
9. **Compila después de cada cambio** (ver Comandos) y corre las pruebas unitarias.
10. Al terminar un cambio: actualiza `CHANGELOG.md`; `docs/FEATURES.md` si se agregó o cambió una
    funcionalidad; mantén `docs/ROADMAP.md` al día; y `docs/DATABASE.md` si cambió el esquema.
11. Para una nueva característica, primero analiza cómo se integra con lo existente y propón la
    integración antes de escribir código.

## Comandos

Gradle necesita el JDK de Android Studio (el Java del sistema no funciona):

```bash
export JAVA_HOME="/c/Program Files/Android/Android Studio/jbr"
./gradlew :app:assembleDebug              # compilar
./gradlew :app:testDebugUnitTest          # pruebas unitarias (domain/)
./gradlew :app:connectedDebugAndroidTest  # pruebas de Room; requiere dispositivo o emulador
```

**Cuidado:** `connectedDebugAndroidTest` desinstala la app al terminar, lo que **borra los datos de
ese dispositivo**. Nunca lo ejecutes en el teléfono real del usuario (Redmi 10C); solo en el emulador.

Instalar en el teléfono del usuario (Redmi 10C, serial `2b0cf461`):
1. Respaldo previo de sus datos (la app debug lo permite sin tocarlos):
   `adb -s 2b0cf461 exec-out run-as com.ramon.gymtracker tar -cf - databases files > respaldo.tar`
   (guardar en `C:\Users\ramon\GymTracker-respaldos\<fecha>\`).
2. `adb -s 2b0cf461 install -r app/build/outputs/apk/debug/app-debug.apk` (nunca desinstalar).
3. Si MIUI responde `INSTALL_FAILED_USER_RESTRICTED`, copiar el APK con
   `adb push ... /sdcard/Download/GymTracker.apk` para que el usuario lo instale desde Archivos.
Instalar encima conserva los datos **siempre que esté firmada con la misma llave** (ver abajo).

Probar una migración con datos reales: en el **emulador**, instalar la versión anterior, copiar ahí
el respaldo del teléfono (`run-as ... cp` a `databases/`), instalar la nueva con `install -r` y
revisar conteos con sqlite (con la app detenida).

**Las pruebas instrumentadas borran datos de la app del dispositivo donde corren** (`BackupManagerTest`
borra `filesDir/photos` y reemplaza ajustes; `EndToEndTest` borra entrenamientos, rutina, registros
corporales, objetivos y récords de la base real). Si probaste una migración con datos reales en el
emulador, corre las pruebas instrumentadas después de revisar todo, o vuelve a copiar el respaldo.

**Pruebas instrumentadas con el teléfono conectado:** `connectedDebugAndroidTest` corre en *todos*
los dispositivos conectados. Si el teléfono está conectado, ejecútalas a mano solo en el emulador:

```bash
adb -s emulator-5554 install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s emulator-5554 shell am instrument -w com.ramon.gymtracker.test/androidx.test.runner.AndroidJUnitRunner
```

## Llave de firma

- La app se firma con `keystore/gymtracker.keystore` (configurada en `app/build.gradle.kts`, tanto
  debug como release). Es una copia de la llave debug con la que se instaló la versión 1.0, válida
  hasta 2056. Huella SHA-256: `00:9D:21:9C:…:5C:6A:66`.
- El archivo **no está en git** (`/keystore/` en `.gitignore`). El usuario debe guardar una copia
  fuera de la PC. Si se pierde, la app no se podrá actualizar sin desinstalarla, y desinstalar borra
  los datos.
- **Nunca cambies la llave** ni la configuración de firma sin autorización. Antes de cualquier cambio
  de llave, el usuario debe exportar un respaldo ZIP.
- Sube `versionCode` y `versionName` cada vez que generes un APK para el teléfono.

## Catálogo de ejercicios

- Fuente de verdad: `tools/catalog/catalogo_es.tsv` (id de free-exercise-db, nombre en español,
  grupo, tipo, nombre anterior `legacyName`, pasos separados por `|`). El `legacyName` sirve para
  enlazar un ejercicio que el usuario ya tiene con otro nombre.
- Regenerar: `python -I tools/catalog/build_catalog.py <carpeta_trabajo> app/src/main/assets` con
  `JAVA_HOME` apuntando al JBR (las fotos se reducen con `ImageShrink.java`).
  - La carpeta de trabajo necesita `exercises.json` (de `dist/` en free-exercise-db).
  - `body/` solo es necesario si se regenera el mapa anatómico.
  - Solo se descargan las fotos que faltan en `assets/exercises/`.
  - Nada de la carpeta de trabajo se sube al repo.
- Si cambias el catálogo, sube `CATALOG_VERSION` en `build_catalog.py` para que la app vuelva a
  sincronizar. Nunca cambies ni reutilices una `key` existente.
- La sincronización une ejercicios repetidos (mismo nombre sin acentos ni mayúsculas): mueve la
  rutina, el historial, los objetivos y los récords al del catálogo y archiva el repetido.
- Licencias: free-exercise-db (Unlicense, dominio público) y react-native-body-highlighter (MIT, con
  crédito en "Acerca de").

## Convenciones

- Paquete `com.ramon.gymtracker`. Capas: `data/` (Room, repositorios, archivos), `domain/` (lógica
  pura en Kotlin, con pruebas) y `ui/` (pantallas Compose + ViewModels).
- **Los pesos se guardan siempre en kg** (`Double`); se convierten solo al mostrar con `WeightUnit`.
- Fechas: instantes en epoch millis (`Long`); días de calendario (`body_entries.date`) como
  `LocalDate.toEpochDay()`. Día de la semana: 1 = lunes … 7 = domingo.
- La lógica que no necesita Android va en `domain/`, con pruebas en
  `app/src/test/.../DomainLogicTest.kt`.
- Los ViewModels se crean con `appViewModel { container, savedStateHandle -> ... }`
  (`ui/AppViewModelProvider.kt`); las dependencias vienen de `AppContainer` (`GymTrackerApp.kt`).
- Navegación: rutas tipadas `@Serializable` en `ui/navigation/Routes.kt`.
- Colores y componentes: usa `ui/theme/Theme.kt` y `ui/components/Common.kt`; no pongas colores
  nuevos a mano.
- Los textos de la UI se escriben en español directamente en los composables (no en `strings.xml`);
  mantén esa consistencia.
- Los ejercicios **se archivan, nunca se borran**. El historial guarda una copia de nombre, grupo y tipo.
- Todo cambio durante un entrenamiento se guarda al instante en Room (por campo, no con `@Update` de la
  entidad completa). No guardes estado del entrenamiento solo en memoria.
- Diseño: listas con `HorizontalDivider`, etiquetas de sección en mayúsculas (`labelMedium`), verde para
  la acción principal y el progreso. Sin emojis, degradados ni tarjetas decorativas.
- Commits en español, uno por cambio, terminando con la línea `Co-Authored-By`. Remoto:
  `github.com/ramon12hjpg-art/Gym-Tracker`, rama `main`.
