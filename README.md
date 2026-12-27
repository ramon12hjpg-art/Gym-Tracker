# Gym Tracker

App para Android (y versión para iPhone) para registrar tus entrenamientos, tu rutina semanal y tu progreso físico.
Funciona **100% sin conexión**: no tiene login ni servidores y no necesita internet. Todos tus datos se quedan en tu teléfono.

## Funciones

- **Inicio**: qué toca hoy, botón para empezar y calendario anual de actividad estilo GitHub.
- **Entrenamiento**: lista de ejercicios del día y una pantalla por ejercicio con:
  - Animación de la técnica, mapa de músculos e instrucciones.
  - La última vez y el registro de series.
- **Series**: calentamiento, aproximación, drop sets con etapas, rest-pause, al fallo, PR y
  superseries; temporizador de descanso con vibración.
- **Catálogo** de 186 ejercicios con fotos (barra, mancuernas, máquinas, poleas y peso corporal) y
  ejercicios personalizados.
- **Historial** por mes con búsqueda, filtros y detalle completo.
- **Récords personales** registrados a mano.
- **Progreso**: peso, medidas, objetivos y fotos.
- **Respaldo** en ZIP (exportar/importar) y respaldo automático de Android.

## Tecnología

| | |
|---|---|
| Lenguaje | Kotlin |
| Interfaz | Jetpack Compose + Material 3 (tema oscuro) |
| Base de datos | Room (KSP) y DataStore para preferencias |
| Navegación | Navigation Compose con rutas tipadas |
| Imágenes | Coil |
| Gráficas | Canvas de Compose, sin librerías externas |
| Catálogo | free-exercise-db (dominio público) y react-native-body-highlighter (MIT), incluidos en la app |
| Fotos | Photo Picker del sistema, sin pedir permisos |

**Requisitos:** Android 13 o superior (minSdk 33). Compila con targetSdk 37.

## Cómo ejecutarla

1. Clona el repositorio:
   ```bash
   git clone https://github.com/ramon12hjpg-art/Gym-Tracker.git
   ```
2. Ábrelo en **Android Studio** (versión reciente, con AGP 9) y espera a que sincronice Gradle.
3. Conecta un teléfono con depuración USB o abre un emulador, y presiona **Run**.

Desde la terminal también puedes compilarla e instalarla:

```bash
./gradlew assembleDebug        # genera app/build/outputs/apk/debug/app-debug.apk
./gradlew installDebug         # instala en el dispositivo conectado
```

## Instalar en iPhone (desde tu laptop, por cable)

También hay una versión para iPhone (carpeta `ios/`, en Swift). No necesitas Mac: GitHub la compila
y tu laptop la firma con **tu propio Apple ID** y la instala por cable.

Guía en PDF para compartir: [docs/Guia-instalacion-iPhone.pdf](docs/Guia-instalacion-iPhone.pdf).

**Necesitas:** un iPhone con iOS 17 o superior, su cable, un Apple ID (sirve uno gratuito) y una
laptop con Windows 10/11, macOS o Linux.

### Mac con Xcode (recomendado si tienes Mac)

Xcode es la herramienta oficial de Apple, así que aquí usas tu Apple ID de siempre. Instala Xcode
(App Store) y agrega tu Apple ID en *Xcode › Settings › Accounts*. Luego:

```bash
brew install xcodegen
git clone https://github.com/ramon12hjpg-art/Gym-Tracker.git
cd Gym-Tracker
bash tools/ios/abrir-en-xcode.sh
```

En Xcode elige tu *Personal Team* en *Signing & Capabilities*, tu iPhone como destino y presiona
Play. Si el ID del paquete ya está ocupado: `bash tools/ios/abrir-en-xcode.sh --bundle-id
com.ramon.gymtracker.tunombre`. Pasos con detalle en `docs/Guia-instalacion-iPhone.pdf`.

### Windows

```powershell
git clone https://github.com/ramon12hjpg-art/Gym-Tracker.git
cd Gym-Tracker
powershell -ExecutionPolicy Bypass -File tools\ios\preparar-windows.ps1
```

`preparar-windows.ps1` se corre una sola vez: instala WSL con Ubuntu, usbipd-win y xtool. Si pide
reiniciar o crear un usuario de Ubuntu, hazlo y vuelve a correrlo. Después, con el iPhone conectado
y desbloqueado:

```powershell
powershell -ExecutionPolicy Bypass -File tools\ios\instalar-iphone.ps1
```

### Mac sin Xcode o Linux (xtool)

```bash
git clone https://github.com/ramon12hjpg-art/Gym-Tracker.git
cd Gym-Tracker
brew install xtool-org/tap/xtool     # macOS. En Linux: ver docs/IOS.md
bash tools/ios/instalar-iphone.sh
```

### La primera vez

1. En el iPhone toca **Confiar en esta computadora** al conectarlo.
2. El script te pide iniciar sesión en xtool con tu Apple ID. Si no pagas el programa de
   desarrollador de Apple elige **1 (Password)**. xtool usa accesos no oficiales de Apple en ese modo,
   así que puedes usar un Apple ID secundario.
3. En el iPhone: **Ajustes › General › VPN y gestión de dispositivos** y confía en tu Apple ID. Si
   aparece, activa **Ajustes › Privacidad y seguridad › Modo de desarrollador**.

Con un Apple ID gratuito la app deja de abrir a los **7 días** (límite de Apple): vuelve a correr el
script de instalar para renovarla; tus datos se conservan. Para pasar tus datos de Android, exporta un
respaldo ZIP en la app de Android e impórtalo en **Ajustes** de la app de iPhone.

## Pruebas

```bash
./gradlew testDebugUnitTest            # lógica: rachas, récords, unidades y objetivos
./gradlew connectedDebugAndroidTest    # base de datos y E2E (requiere dispositivo o emulador)
```

**Pruebas E2E** (`app/src/androidTest/.../ui/EndToEndTest.kt`): abren la app real y la usan tocando la
pantalla: primera vez con "Tus datos", entrenamiento libre (agregar ejercicio, llenar y marcar una
serie, finalizar) y nuevo registro de peso. **Borran los entrenamientos, la rutina y los registros del
dispositivo donde corren**: solo en un emulador, nunca en tu teléfono.

**CI en GitHub** (`.github/workflows/android.yml`): en cada cambio de la app de Android, GitHub corre
las pruebas unitarias, compila el APK debug y corre las pruebas de base de datos y E2E en un
emulador propio (API 34). Si una prueba falla, el error (con lo que se veía en pantalla) aparece como
anotación en el resumen de la corrida. Los resultados se ven en la pestaña *Actions*; si algo falla, el reporte queda como
artefacto 7 días. La app de iPhone tiene su propio flujo (`ios.yml`): corre sus pruebas (XCTest) en un simulador y, si
pasan, compila y publica la IPA.

## Estructura

```
app/src/main/java/com/ramon/gymtracker/
├── data/      Room (entidades, DAOs), repositorios, fotos y respaldo
├── domain/    Lógica pura: rachas, récords, objetivos, unidades y fechas
└── ui/        Pantallas Compose: inicio, entrenamiento, historial, progreso y ajustes
```

## Documentación

- [Arquitectura](docs/ARCHITECTURE.md)
- [Funcionalidades](docs/FEATURES.md)
- [Base de datos](docs/DATABASE.md)
- [Roadmap](docs/ROADMAP.md)
- [Changelog](CHANGELOG.md)
- [Especificación original](SPEC.md)
