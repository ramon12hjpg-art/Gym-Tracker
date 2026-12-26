# Red social — diseño (borrador, etapas 3 a 5)

Servidor: PocketBase en la laptop (`server/README.md`). **Etapa 3a hecha (1.7.0):** cuentas con
correo y contraseña (`server/pb_migrations/1766700000_cuentas_users.js`, `data/AccountRepository.kt`).
**Etapa 3b hecha (1.8.0):** Google con Credential Manager y `server/pb_hooks/google.pb.js`.
Proyecto de Google Cloud "Gym Tracker" (ID de cliente web en `AccountRules.GOOGLE_WEB_CLIENT_ID`).
Publicada **En producción** el 2026-12-25 (cualquiera con Google puede entrar; solo pide correo y
nombre, sin revisión de Google). Marca: página principal `https://gymserver.tailff5fa0.ts.net`,
privacidad `/privacidad.html` (`server/pb_public/`), dominio autorizado `tailff5fa0.ts.net`, sin logo
(un logo exige verificación). Pendiente: amigos y muro (4), competir (5).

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
