# Red social — diseño (borrador, etapas 3 a 5)

Servidor: PocketBase en la laptop (`server/README.md`). **Etapa 3a hecha (1.7.0):** cuentas con
correo y contraseña (`server/pb_migrations/1766700000_cuentas_users.js`, `data/AccountRepository.kt`).
**Etapa 3b hecha (1.8.0):** Google con Credential Manager y `server/pb_hooks/google.pb.js`.
Proyecto de Google Cloud "Gym Tracker" (ID de cliente web en `AccountRules.GOOGLE_WEB_CLIENT_ID`).
Publicada **En producción** el 2026-12-25 (cualquiera con Google puede entrar; solo pide correo y
nombre, sin revisión de Google). Marca: página principal `https://gymserver.tailff5fa0.ts.net`,
privacidad `/privacidad.html` (`server/pb_public/`), dominio autorizado `tailff5fa0.ts.net`, sin logo
(un logo exige verificación).

**Etapa 4, parte 1 hecha (1.9.0):** decisiones del usuario (2026-12-25): 4 pestañas (Inicio, Entreno,
Feed, Perfil), relación "Seguir" de un solo lado, copiar una rutina reemplaza la semana con
confirmación, y recomendaciones con rutinas base de la app más las de la comunidad (respuestas solo
en el teléfono; el sexo solo cambia el énfasis). Colecciones nuevas en
`server/pb_migrations/1766800000_seguir_y_rutinas.js`:

| Colección | Campos | Reglas |
|---|---|---|
| `users.bio` | texto, máx. 150 | Igual que `users` |
| `follows` | `follower`, `following` (users, borrado en cascada), `created`; único por par | Leer: con sesión. Crear: solo como `follower` y no a uno mismo. Borrar: el `follower`. Sin editar |
| `routines` | `author`, `title` (3–60), `description` (≤500), `goal`, `level`, `days` (1–7), `data` (JSON de rutina, ≤64 KB), `copies` | Leer: con sesión. Crear/editar/borrar: el autor; `copies` solo lo cambia `POST /api/gym/routines/{id}/copy` (`pb_hooks/rutinas.pb.js`), que no cuenta copias del propio autor |

**Parte 2 hecha (1.10.0):** `server/pb_migrations/1766900000_entrenamientos_y_me_gusta.js`.

| Colección | Campos | Reglas |
|---|---|---|
| `posts` | `author`, `summary` (JSON de `domain/WorkoutPosts.kt`, ≤16 KB), `note` (≤280), `created` | Leer: con sesión. Crear: solo como autor. Borrar: el autor. Sin editar |
| `likes` | `post` (borrado en cascada), `user`, `created`; único por par | Leer: con sesión. Crear y borrar: solo el propio `user` |

En la app, compartir guarda primero en Room (`workout_posts`) y luego envía; los conteos de me gusta
se calculan en la app con una consulta a `likes` por página del Feed.

**Parte 3 hecha (1.11.0):** `server/pb_migrations/1767000000_comentarios_y_retos.js`.

| Colección | Campos | Reglas |
|---|---|---|
| `comments` | `post` y `user` (borrado en cascada), `text` (1–500), `created` | Leer: con sesión. Crear: solo como `user`. Borrar: el autor del comentario o el autor del post. Sin editar |
| `challenges` | `creator`, `title` (3–60), `metric` (`dias`/`volumen`), `target`, `starts`/`ends` (`AAAA-MM-DD`), `code` (6, único) | Leer: con sesión. Crear: solo como creador. Borrar: el creador. Sin editar |
| `challenge_members` | `challenge` y `user` (cascada), `value`, `created`, `updated`; único por par | Leer: con sesión. Crear y borrar: el propio `user`. Editar: solo su `value` |

Los avisos no tienen colección: la app consulta `follows`, `likes` y `comments` que apuntan a mí y
cuenta como nuevo lo posterior a `notices_seen_at`. El avance de los retos lo calcula la app
(`domain/Challenges.kt`, `WorkoutDao.volumesBetween`) y lo sube con `ChallengeRepository.syncMyProgress`.

**Foto de perfil (1.12.0):** `1767100000_foto_de_perfil.js` limita `users.avatar` (campo de archivo
que ya trae PocketBase) a un JPEG de hasta 300 KB. Lo cambia solo el dueño y lo ve quien tiene sesión;
el archivo se sirve en `/api/files/users/{id}/{archivo}` (no protegido). La app lo descarga a
`cacheDir/remote_images` (`RemoteImageCache`) y lo muestra con Coil, sin módulos de red nuevos.

**Publicaciones (1.14.0):** `1767200000_publicaciones.js` agrega a `posts` `kind`
(`entrenamiento`/`publicacion`; vacío en los anteriores = entrenamiento), `text` (≤500) e `image` (JPEG
≤400 KB). `summary` ya no es obligatorio; la regla de crear exige resumen en los entrenamientos y lo
prohíbe en las publicaciones. La app envía la publicación con `AccountRepository.upload` (multipart).

**Rangos (1.15.0):** `1767300000_rangos.js` agrega `users.ranks` (JSON ≤1 KB, por ejemplo
`{"PECHO": 2}` con 0 = Bronce … 5 = Heroico). Lo escribe solo el dueño y lo ve quien tiene sesión. La
app lo llena solo si "Mostrar mis rangos" está activo (`RankRepository.syncShared`, al abrir la app) y lo
pone en null al apagarlo. El cálculo y los datos corporales se quedan en el teléfono.

Pendiente: competir (5). La tabla de abajo es el borrador original; `friendships` se
reemplazó por `follows`.

## Principios
- **Local primero.** Room sigue siendo la fuente de verdad; la app funciona sin cuenta ni señal.
- **Nada se comparte por defecto.** Cada publicación es una decisión explícita del usuario.
- **Fotos de progreso y medidas corporales nunca se suben** salvo que el usuario lo elija una por una.
- **Cola de envío:** lo publicado sin señal (o con la laptop apagada) se guarda en Room y se
  envía después. Esto sí requiere una tabla nueva en Room con su migración.
- Iniciar sesión con Google es **opcional** (OAuth2 de PocketBase con Google).

## Colecciones de PocketBase
| Colección | Campos principales | Quién puede leer |
|---|---|---|
| `users` (auth) | `username` (único), `name`, `avatar` | Usuarios con sesión (para buscar por nombre de usuario) |
| `friendships` | `from`, `to` (users), `status` = pending/accepted | Solo `from` y `to` |
| `posts` | `author`, `kind` (workout/record/streak), `summary` (JSON: grupos, duración, series, volumen, mejores series), `created` | El autor y sus amigos aceptados |
| `reactions` | `post`, `user`, `type` (fuerte/fuego/aplauso; sin emojis) | Igual que el post |
| `comments` | `post`, `user`, `text` (máx. 500) | Igual que el post |
| `challenges` | `title`, `metric` (days/volume/streak), `starts`, `ends`, `members` | Miembros |

Reglas: solo el dueño crea, edita o borra lo suyo; `friendships` pasa a `accepted` solo por `to`.
El `summary` de un post es el mismo resumen que la tarjeta de compartir (`domain/ShareCards.kt`),
así el muro y la imagen muestran lo mismo. Las reglas exactas se escriben y prueban en la laptop.

## En la app (cuando se haga)
- Sin dependencias nuevas: `HttpURLConnection` de Android y kotlinx.serialization (ya estaba), más el
  permiso `INTERNET`.
- `users` (3a): `username` único con patrón `^[a-z0-9_.]+$` (3–20), login con correo o usuario,
  lectura solo con sesión, correo oculto. Ajustes del servidor: límite de peticiones,
  `X-Forwarded-For` como proxy de confianza y panel de administrador solo desde `127.0.0.1`.
- Ajustes: "Cuenta" (iniciar/cerrar sesión, nombre de usuario) y "Qué compartir".
- Pestaña "Amigos": muro, solicitudes, tabla del grupo.
