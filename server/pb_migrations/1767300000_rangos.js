/// <reference path="../pb_data/types.d.ts" />
// Rangos por músculo (app 1.15.0). Solo si la persona activa "Mostrar mis rangos en mi perfil", la app
// sube aquí el rango de cada grupo: {"PECHO": 2, "ESPALDA": 1, ...} (0 = Bronce … 5 = Heroico).
// Nunca se suben peso, estatura, edad ni los kilos levantados. Al desactivarlo, la app lo vacía.
// Lo cambia solo el dueño (updateRule de users) y lo ve quien tiene sesión.
migrate((app) => {
  const users = app.findCollectionByNameOrId("users")
  users.fields.add(new JSONField({ name: "ranks", maxSize: 1024 }))
  app.save(users)
}, (app) => {
  const users = app.findCollectionByNameOrId("users")
  users.fields.removeByName("ranks")
  app.save(users)
})
