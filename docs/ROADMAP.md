# Roadmap

Pendientes, riesgos y posibles mejoras. Ninguna se implementa sin que el usuario la pida o la apruebe.
Mueve cada punto a `CHANGELOG.md` cuando se termine.

## Riesgos y deuda técnica (detectados en el análisis inicial)

Ordenados por prioridad. Los primeros afectan directamente la seguridad de los datos del usuario.

### Alta: protección de datos

Puntos 1 a 3 resueltos en la versión 1.0.1 (ver `CHANGELOG.md`):

1. ~~Firma ligada a la llave debug de la PC.~~ Ahora se usa `keystore/gymtracker.keystore`.
   **Pendiente del usuario:** guardar una copia de ese archivo fuera de la PC (Drive, USB).
2. ~~Respaldo automático con plantilla por defecto.~~ Ahora la nube guarda la base de datos y los
   ajustes, sin fotos.
   - Efecto secundario conocido: si Android restaura la app desde la nube, las fotos aparecen en la
     lista pero sin imagen hasta que se importe el ZIP.
   - Posible mejora: ocultar o marcar las fotos cuyo archivo no exista.
3. ~~Importar borraba las fotos antes de copiar las nuevas.~~ Ahora se intercambian al final.
4. **Aún no hay pruebas de migración.** Antes del primer cambio de esquema (v1 → v2), agregar una
   prueba con `MigrationTestHelper` (ver `DATABASE.md`).

### Media: rendimiento a largo plazo

5. **Los récords y estadísticas cargan todas las series completadas en memoria**
   (`WorkoutDao.observeCompletedSets`) y se recalculan con cada cambio. Con pocos años de datos no hay
   problema; si se vuelve lento, calcular los máximos con SQL (`GROUP BY exerciseId`) o guardarlos en
   caché.
6. ~~`versionCode` seguía en 1.~~ Ya está en 2 (1.0.1). La regla de subirlo con cada APK está en
   `CLAUDE.md`.

### Baja: organización

7. **Varios archivos combinan pantalla y ViewModel** (`SettingsScreens.kt` 366 líneas,
   `HistoryScreens.kt` 304, `ActiveWorkoutScreen.kt` 396). Funcionan bien. Separarlos solo cuando se
   vayan a modificar y crezcan más, no como refactor por sí mismo.
8. **La mayoría de los ViewModels usan los DAOs directamente.** Es aceptable para lecturas. Las
   reglas nuevas de varios pasos deben ir en un repositorio (como `WorkoutRepository`) o en `domain/`.
9. **No hay pruebas de interfaz** (Compose UI tests). Las pruebas cubren `domain/` y dos flujos de
   Room.
10. **Las fechas dependen de la zona horaria del teléfono.** Si el usuario viaja, un entrenamiento
    cerca de medianoche podría contarse en otro día. Es poco probable y no requiere acción por ahora.
11. **Archivos de foto huérfanos.** Si se borra la fila pero falla el borrado del archivo (o al
    revés), puede quedar un archivo sin uso. El impacto es mínimo. Se podría hacer una limpieza
    ocasional de archivos que no estén en la tabla `photos`.

12. **Dependencias con versiones nuevas disponibles.** Lint (0 errores) solo reporta 10 avisos de
    actualización: AGP 9.5.3, Kotlin 2.5.0, Compose BOM 2026.12.00, core-ktx, activity-compose,
    DataStore, kotlinx-serialization y Coil. Actualizarlas de una en una o en grupos pequeños,
    compilando y probando cada vez. Kotlin y KSP deben subir juntos.

## Funcionalidades pendientes

Propuestas en el análisis inicial que se dejaron fuera a propósito:

- [ ] Temporizador de descanso entre series (necesitaría permiso de notificaciones si suena en
  segundo plano).
- [ ] Mantener la pantalla encendida durante el entrenamiento.

## Ideas futuras (sin compromiso)

- Gráfica de progreso por ejercicio (peso máximo o 1RM estimado en el tiempo).
- Editar un entrenamiento ya finalizado (hoy solo se puede ver o borrar).
- Reordenar ejercicios dentro de un día de la rutina o del entrenamiento.
- Notas por entrenamiento o por ejercicio.
- Comparar dos fotos de progreso lado a lado.
- Exportar el historial a CSV.
- Recordatorio del día de entrenamiento (requiere permiso de notificaciones).
- Calculadora de discos para la barra.
- Gráficas de medidas corporales además del peso.
