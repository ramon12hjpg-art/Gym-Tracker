# Gym Tracker

App Android para registrar tus entrenamientos, tu rutina semanal y tu progreso físico.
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

## Pruebas

```bash
./gradlew testDebugUnitTest            # lógica: rachas, récords, unidades y objetivos
./gradlew connectedDebugAndroidTest    # base de datos (requiere dispositivo o emulador)
```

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
