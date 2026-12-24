# Roadmap

Pendientes, riesgos y posibles mejoras. Ninguna se implementa sin que el usuario la pida o la apruebe.
Mueve cada punto a `CHANGELOG.md` cuando se termine.

## Riesgos y deuda técnica (detectados en el análisis inicial)

Ordenados por prioridad. Los primeros afectan directamente la seguridad de los datos del usuario.

### Alta: protección de datos

1. **No hay firma de release configurada.** La app se instala con la llave *debug* de esta computadora.
   Android solo permite actualizar una app firmada con la misma llave, así que:
   - Si se formatea la PC o se pierde `~/.android/debug.keystore`, no se podrá actualizar la app
     sin desinstalarla, y **desinstalar borra todos los datos**.
   - Propuesta: crear una llave propia de release, guardarla fuera del repositorio con un respaldo, y
     antes de cambiar de llave exportar un respaldo ZIP desde la app.
2. **El respaldo automático de Android usa la plantilla por defecto** (`allowBackup="true"`, reglas
   en `res/xml` sin configurar).
   - Google Drive guarda máximo 25 MB por app. Cuando las fotos superen ese tamaño, el respaldo en la
     nube **dejará de hacerse por completo**.
   - Propuesta: definir reglas que incluyan la base de datos y los ajustes y excluyan `photos/`, cuyo
     respaldo seguiría siendo el ZIP manual.
3. **Importar un respaldo borra las fotos actuales antes de copiar las nuevas** (`BackupManager.import`).
   Si la copia falla a la mitad (por ejemplo, poco espacio), se pierden fotos.
   - Propuesta: guardar un respaldo automático antes de importar, o copiar primero a una carpeta
     temporal y solo después reemplazar.
4. **Aún no hay pruebas de migración.** Antes del primer cambio de esquema (v1 → v2), agregar una
   prueba con `MigrationTestHelper` (ver `DATABASE.md`).

### Media: rendimiento a largo plazo

5. **Los récords y estadísticas cargan todas las series completadas en memoria**
   (`WorkoutDao.observeCompletedSets`) y se recalculan con cada cambio. Con pocos años de datos no hay
   problema; si se vuelve lento, calcular los máximos con SQL (`GROUP BY exerciseId`) o guardarlos en
   caché.
6. **`versionCode` sigue en 1.** Subirlo en cada APK que se instale en el teléfono, para identificar
   versiones y registrar los cambios en `CHANGELOG.md`.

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
