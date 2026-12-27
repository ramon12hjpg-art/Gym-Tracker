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

13. **Catálogo**: los ejercicios del catálogo se enlazan por `catalogKey`. Si en el futuro cambia
    `tools/catalog/catalogo_es.tsv`, se debe subir `CATALOG_VERSION` en `build_catalog.py` para que
    la app vuelva a sincronizar. Nunca cambies una clave (`key`) existente.

## Funcionalidades pendientes

- [x] Temporizador de descanso (1.1.0). Vibra con la app abierta; no hay notificación en segundo
  plano, lo que requeriría pedir el permiso de notificaciones.
- [x] Mantener la pantalla encendida durante el entrenamiento (1.5.0).
- [x] Temporizador de descanso con notificación si la app está en segundo plano (1.5.0).
- [x] Gráfica de progreso por ejercicio (1.5.0).
- [x] Editar un entrenamiento terminado (1.5.0).
- [x] Calculadora de discos y peso de máquina (1.6.0). La serie guarda solo el total.
- [x] Reordenar ejercicios del entrenamiento y de la rutina (1.6.0).
- [x] Nota fija por ejercicio (1.6.0). No hay nota por entrenamiento ni por sesión (el usuario
  eligió solo la fija).
- [x] Recordatorio del día de entrenamiento (1.6.0). Alarma no exacta con margen de 10 minutos; con
  el teléfono en reposo profundo o el ahorro de batería de MIUI puede llegar tarde.
- [x] Gráficas de medidas corporales y composición (1.6.0).
- [x] Foto propia de ejercicios personalizados (1.6.0).
- [x] Comparar dos fotos de progreso lado a lado (1.6.1; elegir cuáles en 1.6.2).
- [x] Subir varias fotos de progreso a la vez, con la fecha de la foto (1.6.2).
- [x] Cuenta opcional con correo y contraseña (1.7.0, etapa 3a de la red social).
- [ ] Recuperar contraseña por correo: requiere configurar SMTP en PocketBase.
- [x] Iniciar sesión con Google (1.8.0, etapa 3b).
- [x] Página de inicio y política de privacidad en el servidor; app de Google publicada (2026-12-25).
  Si cambian los datos que guarda la cuenta (etapa 4: publicaciones, amigos), actualizar
  `server/pb_public/privacidad.html`.
- [x] Etapa 4, parte 1 (1.9.0): 4 pestañas, perfil, buscar, seguir, publicar y copiar rutinas,
  rutinas recomendadas. Sin cambios en Room.
- [x] Etapa 4, parte 2 (1.10.0): compartir entrenamientos en el Feed con cola sin señal
  (`workout_posts`, base v5) y me gusta. La cola se envía al abrir la app o el Feed (sin WorkManager,
  para no agregar dependencias); si la app no se abre, no se envía en segundo plano.
- [x] Etapa 4, parte 3 (1.11.0): comentarios, avisos dentro de la app (sin push) y retos por código.
  Los avisos y el avance de los retos se actualizan al abrir la app o el Feed (sin segundo plano).
  Pendiente posible: fechas libres en los retos (hoy 3 opciones).
- [x] Foto de perfil (1.12.0).
- [x] Publicaciones con texto y foto (1.14.0).
- [x] Datos obligatorios (1.13.0): pantalla "Tus datos" con sexo, año, estatura y peso.
- [x] Rangos por músculo (1.15.0): figura con Bronce…Heroico, opción de mostrarlos y comparar.
  Riesgos y pendientes posibles: los cortes y factores por equipo son una estimación propia (ajustar
  con uso real); ejercicios personalizados sin equipo usan factor 0.8; los rangos compartidos solo se
  actualizan al abrir la app o al cambiar la opción.
- [ ] Moderación: reportar o bloquear usuarios y rutinas si la comunidad crece.

## Mejoras propuestas en la 1.1.0 (pendientes de aprobación)

- **Superseries guardadas en la rutina**, para no tener que vincularlas en cada entrenamiento.
- **Nota por entrenamiento o por sesión de un ejercicio** (la nota fija ya existe desde 1.6.0).
- **Plantillas de calentamiento**: generar automáticamente las series de aproximación según el peso
  de trabajo.

## Función social (etapa 1 hecha en la 1.4.0; servidor decidido el 2026-12-25)

**Estado:** tarjetas para compartir y rutina por archivo listas (1.4.0). El usuario decidió alojar
el servidor en su laptop Lenovo con Ubuntu Server + PocketBase y Tailscale Funnel (`server/`,
`docs/SOCIAL.md`). Siguiente: el usuario instala Ubuntu; luego se prueba `server/setup.sh`.
Pendiente de etapa 1: código QR para la rutina (necesitaría una librería; por ahora solo archivo),
retos por código y tarjeta del récord sin probar en pantalla (el emulador no tenía récords).

El usuario quiere que sus amigos usen la app y compartir entre ellos. Se propuso hacerlo en dos etapas.

**Etapa 1, sin servidor ni cuentas** (la app sigue sin internet):
- Tarjeta de imagen del entrenamiento, la racha o un récord, para compartir con el menú del sistema
  (WhatsApp, Instagram).
- Compartir la rutina como archivo o código QR, que un amigo importa con los ejercicios del catálogo.
- Retos por código (p. ej. 4 entrenamientos por semana en un mes), cada quien con su avance.

**Etapa 2, con servidor** (PocketBase en la laptop del usuario):
- Inicio de sesión con Google como primer paso (decidido el 2026-12-25: se hace junto con el
  servidor, no antes). Debe ser opcional: la app y los datos locales siguen funcionando sin cuenta
  ni señal. Con PocketBase: OAuth2 de Google (proyecto de Google Cloud) y permiso de internet.
- Cuentas, amigos por usuario o QR, muro con reacciones y comentarios.
- Tabla del grupo (racha, días del mes, volumen), retos con fecha límite y récords comparados.

**Decisiones abiertas para la etapa 2:**
- Privacidad: los datos se quedan en el teléfono y solo sube lo que se publique; fotos y medidas
  nunca suben por defecto.
- Permiso de internet, con la app funcionando igual sin señal.
- Distribución: APK para pocos amigos o Google Play (cuenta de 25 USD).
- Costo del servidor si crece.

## Ideas futuras (sin compromiso)

- Exportar el historial a CSV.
- Discos configurables (p. ej. 1.25 kg o discos en libras) para la calculadora.
- Cambiar a mano la fecha de una foto de progreso (útil si la foto no trae fecha EXIF).
- Ejercicios de cardio (caminadora, bicicleta, elíptica, escaladora, remo) con foto: el catálogo
  libre no trae fotos de estos aparatos.

## Auditoría de diseño (2026-12-26, `docs/AUDITORIA-UX.md`)
- [x] Fase 1, entrenamiento en curso (1.16.0).
- [x] Nueva identidad: verde único acento, grafito cálido, letra condensada (1.17.0).
- [x] Fase 2, sistema visual (1.18.0). Sin hacer: variantes de `GymCard` (se verá pantalla por pantalla
  en las fases 3 y 4) y archivo de fuente propio (se usa la condensada del sistema).
- [x] Fase 3, navegación y jerarquía (1.19.0). El punto "acciones en un lugar predecible" queda para
  revisarse pantalla por pantalla.
- [x] Fases 4 a 6: Inicio, momentos de logro, accesibilidad (1.20.0). Pendiente: *baseline profile*
  (necesita una dependencia, se consultaría antes) y descripciones por día del calendario para el
  lector de pantalla (hoy anuncia solo el total del año).

## Pruebas y CI/CD (propuesto el 2026-12-26)
- [x] CI de Android: pruebas unitarias, APK debug y pruebas de Room en emulador (`android.yml`).
- [x] Pruebas E2E en Android (Compose UI Test, `EndToEndTest.kt`): primera vez con "Tus datos",
  entrenamiento libre hasta finalizar y registro de peso. Corren en el emulador del CI.
- [ ] Más recorridos E2E: exportar e importar respaldo (necesita el selector de archivos del sistema),
  rutina semanal, objetivos y fotos.
- [x] Pruebas unitarias de la app de iPhone (XCTest, `ios/GymTrackerTests/`) en el flujo `ios.yml`;
  si fallan no se publica la IPA.
- [ ] CD de Android (publicar el APK en Releases): requiere decidir si la llave de firma se guarda
  como secreto de GitHub. Sin esa llave el APK no se instala encima de la app del teléfono.
