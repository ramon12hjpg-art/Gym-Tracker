/// <reference path="../pb_data/types.d.ts" />
// Etapa 4 (parte 1): perfil, seguir personas y rutinas publicadas.
// - users.bio: frase corta del perfil.
// - follows: "A sigue a B" (sin aceptar, como Instagram). Solo A crea o borra su propio "seguir".
// - routines: rutinas publicadas para que otros las vean y copien. `data` es el mismo formato que
//   el archivo de rutina de la app (gymtracker-rutina). `copies` solo lo sube el servidor.
// Al eliminar una cuenta se borran sus "seguir" y sus rutinas (cascadeDelete).
migrate((app) => {
  const users = app.findCollectionByNameOrId("users")
  users.fields.add(new TextField({ name: "bio", max: 150 }))
  app.save(users)

  const signedIn = "@request.auth.id != ''"

  const follows = new Collection({
    type: "base",
    name: "follows",
    listRule: signedIn,
    viewRule: signedIn,
    createRule: signedIn + " && follower = @request.auth.id && following != @request.auth.id",
    updateRule: null,
    deleteRule: "follower = @request.auth.id",
    fields: [
      { type: "relation", name: "follower", required: true, collectionId: users.id, maxSelect: 1, cascadeDelete: true },
      { type: "relation", name: "following", required: true, collectionId: users.id, maxSelect: 1, cascadeDelete: true },
      { type: "autodate", name: "created", onCreate: true },
    ],
    indexes: [
      "CREATE UNIQUE INDEX idx_follows_pair ON follows (follower, following)",
      "CREATE INDEX idx_follows_following ON follows (following)",
    ],
  })
  app.save(follows)

  const routines = new Collection({
    type: "base",
    name: "routines",
    listRule: signedIn,
    viewRule: signedIn,
    createRule: signedIn + " && author = @request.auth.id && @request.body.copies:isset = false",
    updateRule: "author = @request.auth.id && @request.body.author:isset = false && @request.body.copies:isset = false",
    deleteRule: "author = @request.auth.id",
    fields: [
      { type: "relation", name: "author", required: true, collectionId: users.id, maxSelect: 1, cascadeDelete: true },
      { type: "text", name: "title", required: true, min: 3, max: 60 },
      { type: "text", name: "description", max: 500 },
      { type: "select", name: "goal", required: true, maxSelect: 1, values: ["musculo", "grasa", "fuerza", "salud"] },
      { type: "select", name: "level", required: true, maxSelect: 1, values: ["principiante", "intermedio", "avanzado"] },
      { type: "number", name: "days", required: true, min: 1, max: 7, onlyInt: true },
      { type: "json", name: "data", required: true, maxSize: 65536 },
      { type: "number", name: "copies", min: 0, onlyInt: true },
      { type: "autodate", name: "created", onCreate: true },
      { type: "autodate", name: "updated", onCreate: true, onUpdate: true },
    ],
    indexes: [
      "CREATE INDEX idx_routines_author ON routines (author)",
      "CREATE INDEX idx_routines_created ON routines (created)",
    ],
  })
  app.save(routines)
}, (app) => {
  app.delete(app.findCollectionByNameOrId("routines"))
  app.delete(app.findCollectionByNameOrId("follows"))
  const users = app.findCollectionByNameOrId("users")
  users.fields.removeByName("bio")
  app.save(users)
})
