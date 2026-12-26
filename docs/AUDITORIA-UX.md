# Auditoría de diseño y experiencia (UI/UX) — Gym Tracker 1.15.0

Fecha: 2026-12-26. Solo diagnóstico: no se cambió código.

Método: se recorrieron las pantallas en el emulador (Inicio, Entrenar, Historial, Progreso con sus 5
pestañas, entrenamiento en curso, ejercicio, Feed, Perfil, Comparar rangos). También se revisó
`ui/theme/Theme.kt`, `ui/components/Common.kt`, la navegación y el uso de animaciones, accesibilidad
y listas en los 60 archivos de `ui/`, unas 12 600 líneas.

---

## 1. Resumen

La app es **sólida en funciones y ordenada**: listas con separadores, poco ruido y un verde claro para
la acción principal. Lo que le falta es **carácter y comodidad en el momento de uso**, que es dentro del
gimnasio, con el teléfono en una mano, entre series, cansado y con prisa.

Tres causas explican casi todo:

1. **Se ve como una plantilla de Material 3.** La tipografía es Roboto sin cambios. Los colores son
   los "400" de Tailwind: violeta, verde, azul, ámbar y rojo. Hay etiquetas en MAYÚSCULAS sobre cada
   sección y textos tipo "A · B · C" por todos lados. Nada de esto es propio de un gimnasio.
2. **Los números no son los protagonistas.** En una app de fuerza lo que importa es 62.5 kg × 8, el
   temporizador o la racha. Hoy esos números usan la misma letra que cualquier texto.
3. **Las acciones importantes están arriba**, donde el pulgar no llega: Finalizar, Editar rutina,
   Récords, las flechas entre ejercicios y los iconos del Feed. Abajo casi solo está la barra de
   navegación.

---

## 2. Diagnóstico por área

### 2.1 Pantallas

| Pantalla | Qué funciona | Problemas |
|---|---|---|
| **Inicio** | Hoy y "Iniciar entrenamiento" son claros; el saludo es cálido | El "0" gigante en gris de "Sin racha activa" se lee como un fracaso y es lo primero que se ve. La racha, la semana (círculos) y la actividad (cuadrícula) cuentan casi lo mismo tres veces. La cuadrícula ocupa media pantalla y casi siempre está vacía. El título de hoy ("Cuádriceps · Femoral · Glúteos · Abdomen") se corta en 2 líneas con letra enorme. |
| **Entrenar** (rutina) | Lista semanal limpia; HOY en verde | Cada día es solo texto: no hay pista visual de qué toca ni del progreso de la semana. "Descanso" tiene la misma flecha que un día con ejercicios. |
| **Historial** | Filtros útiles; buen uso de la fecha grande | El título "Historial" repite la pestaña que está justo arriba. Los filtros se salen por la derecha sin indicar que hay más. Cada entrenamiento muestra solo grupos y duración, sin el volumen ni los récords del día. |
| **Progreso** | Mucha información valiosa | Hay **3 niveles de pestañas**: barra inferior › Entreno › Progreso › Cuerpo/Objetivos/Fotos/Ejercicios/Rangos. "Progreso" aparece dos veces (pestaña y título). El botón + morado tapa contenido. La gráfica de peso con 2 puntos ocupa media pantalla. |
| **Entrenamiento en curso** | Se guarda todo al instante; hay superseries y temporizador | Finalizar está arriba a la derecha. El avance ("0 de 6") es solo texto, sin barra. Sin anterior registrado, la lista se ve apagada. |
| **Ejercicio (series)** | Foto, músculos, "Última vez" e instrucciones juntos | La foto y la figura ocupan el primer cuarto de la pantalla en **cada** ejercicio, aunque ya se conozca. La fila de la serie es densa: el "1" es un botón oculto para cambiar el tipo (necesita un párrafo de ayuda para entenderse), el punto azul no se entiende, y el "0" de ejemplo de los campos kg/reps se confunde con un valor real. Las flechas para cambiar de ejercicio están arriba. Marcar la serie es lo más frecuente, pero no tiene ninguna respuesta física ni visual especial. |
| **Feed** | Atajos a Recomendadas y Retos | Sin contenido se ven tres tarjetas vacías seguidas. El botón + morado no sigue la regla de "verde = acción principal". Hay un botón de recargar en lugar de deslizar hacia abajo. |
| **Perfil / Comparar rangos** | La figura con rangos es lo más distintivo de la app | La figura queda dentro de una tarjeta genérica. El rango no se celebra al subir de nivel. |
| **Permiso de notificaciones** | — | Se pide en frío, en cuanto empieza el entrenamiento, sin explicar antes para qué sirve (el aviso del fin del descanso). |

### 2.2 Navegación y arquitectura visual
- 4 pestañas abajo; dentro de Entreno, 3 pestañas arriba; dentro de Progreso, 5 pestañas más. Para ver
  los rangos hay que hacer 3 elecciones en 3 estilos de pestaña distintos.
- **Títulos repetidos**: la pestaña dice "Historial" y la pantalla también. Igual con "Progreso".
- Las acciones secundarias de cada pantalla aparecen en lugares distintos: texto con icono arriba a la
  derecha, botón flotante, icono en la barra o botón dentro de una tarjeta.
- La transición entre pantallas es siempre el mismo fundido. No se nota si se entra a un detalle o se
  vuelve.

### 2.3 Jerarquía de información
- En Inicio pesa más lo que *no* hiciste (racha 0) que lo que toca hacer hoy.
- Las etiquetas en mayúsculas (SÁBADO…, HOY, ACTIVIDAD, ÚLTIMO ENTRENAMIENTO, COMPOSICIÓN CORPORAL)
  compiten con los títulos y no agregan información.
- En Ejercicio, el orden es: foto › nombre › nota › última vez › **series** › instrucciones. Lo que se usa
  20 veces por sesión, las series, queda a media pantalla.

### 2.4 Colores, tipografía y espaciado
- **Dos acentos compiten**: el morado (pestañas, enlaces, navegación, botón flotante) y el verde
  (acción principal, progreso). Además, azul, ámbar y rojo se usan como colores de grupo muscular. El
  resultado es "arcoíris de sistema", sin una identidad.
- El fondo `#0B0B0D` es el negro casi puro de muchas plantillas. Las superficies apenas se distinguen
  (`#141417` y `#1F1F24`), así que todo se ve plano.
- Tipografía: Roboto con pesos estándar. No hay una letra para números (pesos, reps, tiempo) ni
  números de ancho fijo, así que el temporizador "baila".
- Espaciado: la base de 16 dp es consistente, pero no hay una escala de separación entre secciones.
  Cada pantalla usa 8, 12 o 16 a su manera.
- Hay 7 colores escritos a mano fuera del tema (por ejemplo, la palomita de serie completada).

### 2.5 Componentes
- `GymCard` es igual para todo: el mismo radio, el mismo fondo y el mismo relleno, sea un estado
  vacío, un atajo o una gráfica. Eso es el "kit de tarjetas" genérico.
- Las filas de serie, los campos de peso (alto fijo de 38 a 48 dp) y las casillas son pequeños para
  usarse con prisa.
- Los estados vacíos son párrafos largos dentro de tarjetas. Explican mucho y no invitan a hacer algo.

### 2.6 Usuarios nuevos
- Hay funciones valiosas escondidas: el tipo de serie (tocar el número), copiar la serie anterior
  (tocar "Anterior"), la calculadora de discos y las superseries en el menú ⋮.
- Se necesitan textos de ayuda permanentes para entender la fila de serie. Eso indica que el control
  no se explica solo.

### 2.7 Accesibilidad
- Hay botones de icono de 34 a 36 dp, por ejemplo la calculadora de discos (`WorkoutComponents.kt`
  :172). El mínimo de Android es 48 dp.
- Los círculos vacíos de la semana y las casillas usan `#4A4A55` sobre negro, con un contraste de
  unos 2.2:1 (el mínimo para elementos así es 3:1).
- Las alturas fijas en filas y campos recortan el texto si la persona usa letra grande del sistema.
- Hay 58 `contentDescription = null`. La mayoría son decorativos y está bien, pero hay que revisar los
  que acompañan un número sin texto.
- La racha y la semana usan principalmente el color para decir "entrenado".

### 2.8 Uso con una sola mano
En un teléfono de 6.5 a 6.7", como el Redmi 10C, el tercio superior queda fuera del alcance del pulgar.
Ahí están hoy:
- Finalizar entrenamiento.
- Las flechas entre ejercicios.
- Editar rutina y Récords.
- Notificaciones, Recargar y Buscar en el Feed.
- Buscar personas y Ajustes en el Perfil.

Lo más frecuente durante un entrenamiento (marcar la serie, pasar al siguiente, ver el descanso)
debería estar en el tercio inferior.

### 2.9 Animaciones y transiciones
En todo `ui/` hay 3 `AnimatedVisibility`, 2 `Crossfade`, 2 `animateFloatAsState` y un solo fundido
entre pantallas. **No hay vibración (háptica) en ninguna parte.** Nada responde al completar una serie,
batir un récord, subir de rango o terminar el descanso. Son los momentos que hacen que alguien vuelva
al día siguiente.

### 2.10 Rendimiento de Compose
En general está bien: Room con Flow, `LazyColumn` en las listas y las rutas del mapa anatómico se leen
una sola vez. Hay detalles menores:
- 2 de 24 `items(...)` no tienen `key`. Si la lista cambia, se pueden recomponer filas de más.
- La cuadrícula de actividad dibuja unos 180 `Box`. Un solo `Canvas` sería más ligero.
- No hay un *baseline profile*. La primera apertura y el primer desplazamiento pueden sentirse lentos
  en un teléfono de gama baja como el Redmi 10C. Agregarlo requiere una dependencia, así que queda
  como opcional.

---

## 3. Qué la hace parecer genérica y cómo darle identidad propia

**Señales genéricas:**
- Roboto sin cambios.
- Los colores 400 de Tailwind.
- Morado de Material como color de marca.
- Etiquetas en MAYÚSCULAS sobre todo.
- "A · B · C" por todos lados.
- Tarjetas idénticas.
- Un negro de plantilla.
- Ningún momento de celebración.

**Propuesta de identidad: "la libreta del gimnasio"**

La idea es una libreta de entrenamiento con números grandes y el desgaste del gimnasio. La app ya
tiene un elemento único que ninguna plantilla trae: **los rangos por músculo (Bronce → Heroico)**. Se
convierten en el lenguaje de la marca.

| Elemento | Hoy | Propuesta |
|---|---|---|
| Acento | Morado + verde + arcoíris | **Un solo acento de acción: el verde que ya existe.** El morado deja de ser marca. Los metales de los rangos son la única otra familia de color, reservada para logros. Los grupos musculares se distinguen por la figura y la etiqueta, no por 4 colores. |
| Fondo | `#0B0B0D` frío y plano | Grafito cálido con 3 niveles de superficie bien separados, para que la jerarquía se vea sin bordes. |
| Tipografía | Roboto | **Una sola letra condensada para números** (pesos, reps, tiempo, racha), con cifras de ancho fijo. El texto sigue en la letra del sistema. Es un archivo de fuente libre (OFL) en `res/font`, sin dependencia nueva. Por ejemplo Barlow Condensed o Archivo Narrow, a elegir viendo pruebas. |
| Etiquetas | MAYÚSCULAS espaciadas | Títulos de sección en minúsculas y con peso. Se quitan las etiquetas que solo repiten lo que ya se ve. |
| Números | Del tamaño del texto | Protagonistas: "62.5" grande y "kg" pequeño al lado, igual en series, Inicio, Historial y Progreso. |
| Momentos | Ninguno | Vibración al marcar una serie. Animación corta y una sola vez al batir un récord o subir de rango, con el color del metal. Aviso con vibración al terminar el descanso. |
| Tarjetas | Todas iguales | Menos tarjetas: listas y bloques abiertos. Se reserva la superficie elevada para lo que se toca (hoy, la serie activa). |

Esto respeta las reglas del proyecto: sin emojis, sin degradados decorativos, listas con
separadores y verde para la acción y el progreso. La paleta y la letra se cambian solo con tu permiso,
porque la regla 7 pide mantener el diseño actual salvo que lo pidas.

---

## 4. Mejoras propuestas, en orden de prioridad

Cada fase es un cambio pequeño con su propia versión y APK, sin tocar la base de datos, el servidor ni
los endpoints, y sin quitar funciones.

### Fase 1 — Entrenamiento en curso (lo que más se usa)
1. **Barra inferior de acción** en Ejercicio, en la zona del pulgar: "Marcar serie" o "Siguiente
   ejercicio" y el temporizador de descanso. Las flechas de arriba se quedan.
2. **Fila de serie más clara**: el tipo de serie se ve como una etiqueta ("Normal", "Calent.", "Drop")
   que abre el selector, campos de kg/reps más altos, el "0" de ejemplo más tenue que un valor real, y
   "Anterior" con texto en lugar del punto azul. Se puede quitar el párrafo de ayuda.
3. **Foto y figura plegables**: grandes la primera vez y luego compactas, con un toque para verlas.
4. **Vibración y animación** al marcar una serie y al terminar el descanso.
5. **Explicar el permiso de notificaciones** antes de pedirlo.
6. Barra de avance real ("2 de 6") en la lista del entrenamiento y "Finalizar" también al final de la
   lista.

### Fase 2 — Sistema visual (base para todo lo demás)
1. Tokens en `Theme.kt`: un acento, superficies en 3 niveles, metales de rango y colores de estado.
   Los 7 colores escritos a mano pasan al tema.
2. Letra para números en `res/font` y estilos `Numeric*` en la tipografía.
3. Escala de espaciado (4/8/12/16/24/32) y radios según jerarquía.
4. Variantes de `GymCard` (elevada, abierta, de estado vacío) y un `EmptyState` corto con acción.
5. Quitar etiquetas en mayúsculas redundantes.

### Fase 3 — Navegación y jerarquía
1. Quitar los títulos que repiten la pestaña (Historial, Progreso).
2. En Progreso, cambiar las 5 pestañas desplazables por botones de selección visibles a la vez. Se
   mantienen las mismas 5 secciones.
3. Acciones de cada pantalla en un lugar predecible y alcanzable.
4. Deslizar hacia abajo para recargar el Feed y el Perfil, en lugar del botón.
5. Transiciones con dirección: entrar a un detalle se desliza y volver regresa.

### Fase 4 — Inicio
1. Primero **lo que toca hoy** y el botón grande. La racha queda compacta, sin el "0" gigante; si no
   hay racha, se muestra "Tu mejor racha: 2 días".
2. Unir la semana y la racha en un solo bloque.
3. La cuadrícula de actividad compacta (meses recientes) y dibujada con `Canvas`.
4. El último entrenamiento con un dato útil: el volumen y los récords del día.

### Fase 5 — Momentos de logro y social
1. Celebración breve al batir un récord o subir de rango, con el color del metal y vibración.
2. La figura de rangos como pieza principal del Perfil.
3. Estados vacíos del Feed: uno solo, con una acción clara, en lugar de tres tarjetas.

> Fases 4 y 5 hechas en la 1.20.0.

### Fase 6 — Accesibilidad y rendimiento (transversal, se revisa en cada fase)
> Hecha en la 1.20.0, salvo el *baseline profile*. Probado con letra a 1.3 y a 360 dp.
- Todos los toques de al menos 48 dp, contraste de 3:1 en contornos y de 4.5:1 en texto.
- Probar con letra grande del sistema y quitar alturas fijas.
- Revisar los `contentDescription`.
- Poner `key` en todas las listas.
- *Baseline profile* opcional (necesita una dependencia; se consultaría antes).

---

## 5. Qué no se toca
- No se quita ninguna función ni pantalla, ni se inventan pantallas o datos.
- Base de datos (sigue en v5), servidor, endpoints, cuenta y sincronización: igual.
- Arquitectura: los mismos ViewModels, rutas y repositorios. Los cambios son de composables, tema y
  componentes.
- Textos en español y reglas del proyecto (sin emojis ni degradados, listas con separadores).

## 6. Decisiones que necesito de ti
1. ¿Autorizas cambiar la identidad (un solo acento, adiós al morado como marca, letra para números)
   o prefieres mejorar la experiencia manteniendo la paleta actual?
2. ¿Empiezo por la Fase 1 (entrenamiento en curso), como recomiendo?
3. Antes de cambiar la paleta y la letra, ¿quieres ver una maqueta en el emulador con 2 o 3
   pantallas, sin instalar nada en tu teléfono?
