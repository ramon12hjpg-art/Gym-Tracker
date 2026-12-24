# Changelog

Todos los cambios importantes del proyecto. Formato basado en
[Keep a Changelog](https://keepachangelog.com/es-ES/1.1.0/). Agrega cada cambio en "Sin publicar"
y muévelo a una versión cuando se genere un APK nuevo para el teléfono.

## [Sin publicar]

### Documentación
- Se agregaron `CLAUDE.md` (reglas de trabajo), `docs/ARCHITECTURE.md`, `docs/FEATURES.md`,
  `docs/DATABASE.md`, `docs/ROADMAP.md` y este `CHANGELOG.md`.
- Sin cambios en el comportamiento de la app.

## [1.0] — 2026-12-23

Primera versión funcional (versionCode 1, base de datos versión 1).

### Agregado
- Proyecto Android con Kotlin, Jetpack Compose, Material 3, Room, Navigation Compose, DataStore y
  Coil.
- Inicio con estadísticas reales, racha, semana actual, próximo y último entrenamiento.
- Rutina semanal por día con grupos musculares y ejercicios, biblioteca inicial y ejercicios
  personalizados.
- Registro de entrenamientos:
  - Series de peso y repeticiones o de tiempo, que se marcan como hechas.
  - "La última vez" y series prellenadas.
  - Ejercicios extra durante la sesión.
  - Guardado automático del entrenamiento en curso.
- Historial con detalle de solo lectura y eliminación.
- Récords personales automáticos (mayor peso, repeticiones, 1RM estimado y duración) con aviso de
  récord nuevo.
- Progreso: peso corporal con gráfica, medidas opcionales, objetivos y fotos de progreso.
- Ajustes: nombre, unidad kg/lb, ejercicios personalizados y respaldo ZIP (exportar e importar).
- Ícono adaptativo de la app.
- 18 pruebas unitarias de lógica y 2 pruebas instrumentadas de Room.
- README del repositorio.
