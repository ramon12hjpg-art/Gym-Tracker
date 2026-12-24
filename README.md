# Gym Tracker

App Android para registrar tus entrenamientos, tu rutina semanal y tu progreso físico.
Funciona **100% sin conexión**: no tiene login ni servidores y no necesita internet. Todos tus datos se quedan en tu teléfono.

## Funciones

- **Inicio**: entrenamientos del año, días entrenados en la semana, racha, último y próximo entrenamiento, peso actual y gráfica semanal.
- **Rutina semanal**: asigna grupos musculares y ejercicios a cada día. Los días sin grupos son de descanso.
- **Biblioteca de ejercicios**: incluye ejercicios para 15 grupos musculares y permite crear ejercicios propios. Los ejercicios pueden ser por repeticiones (peso × reps) o por tiempo.
- **Registro de entrenamientos**:
  - Series con peso y repeticiones, que se marcan como hechas con ✓.
  - Muestra "La última vez" y prellena las series con tu entrenamiento anterior.
  - Puedes agregar ejercicios extra durante la sesión.
  - El entrenamiento en curso se guarda solo y no se pierde si cierras la app.
- **Historial**: detalle de cada entrenamiento terminado.
- **Récords personales automáticos**: mayor peso, más repeticiones con un peso y 1RM estimado (fórmula de Epley). Al superar una marca anterior aparece el aviso "¡Nuevo récord personal!".
- **Progreso**:
  - Peso corporal con gráfica.
  - Medidas opcionales: grasa, pecho, cintura, cadera, brazo y pierna.
  - Objetivos con barra de progreso.
  - Fotos de progreso agrupadas por mes.
- **Ajustes**: tu nombre, unidad (kg / lb), rutina, ejercicios personalizados y respaldo.
- **Respaldo**: exporta e importa un archivo ZIP con todos tus datos y fotos.

## Tecnología

| | |
|---|---|
| Lenguaje | Kotlin |
| Interfaz | Jetpack Compose + Material 3 (tema oscuro) |
| Base de datos | Room (KSP) y DataStore para preferencias |
| Navegación | Navigation Compose con rutas tipadas |
| Imágenes | Coil |
| Gráficas | Canvas de Compose, sin librerías externas |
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
