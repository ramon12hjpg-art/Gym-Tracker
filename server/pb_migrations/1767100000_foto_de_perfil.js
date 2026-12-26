/// <reference path="../pb_data/types.d.ts" />
// Foto de perfil (app 1.12.0).
// PocketBase ya trae `users.avatar` (archivo), pero acepta SVG, GIF y hasta 5 MB. La app sube un JPEG
// cuadrado de ~60 KB, así que aquí se limita a un JPEG de hasta 300 KB. Si el campo no existe, se crea.
// Lo puede cambiar solo el dueño (updateRule de users) y lo ve quien tiene sesión.
migrate((app) => {
  const users = app.findCollectionByNameOrId("users")
  let avatar = users.fields.getByName("avatar")
  if (!avatar) {
    avatar = new FileField({ name: "avatar" })
    users.fields.add(avatar)
  }
  avatar.maxSelect = 1
  avatar.maxSize = 300 * 1024
  avatar.mimeTypes = ["image/jpeg"]
  avatar.protected = false
  app.save(users)
}, (app) => {
  const users = app.findCollectionByNameOrId("users")
  const avatar = users.fields.getByName("avatar")
  if (avatar) {
    avatar.maxSize = 5242880
    avatar.mimeTypes = ["image/jpeg", "image/png", "image/svg+xml", "image/gif", "image/webp"]
    app.save(users)
  }
})
