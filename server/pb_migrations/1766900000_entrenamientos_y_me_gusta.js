/// <reference path="../pb_data/types.d.ts" />
// Etapa 4 (parte 2): entrenamientos compartidos en el Feed y "me gusta".
// - posts: resumen de un entrenamiento que el usuario decidió compartir. `summary` es el mismo
//   contenido que la tarjeta de compartir de la app (grupos, duración, series, volumen y la mejor
//   serie de cada ejercicio), con los pesos en kg. Nunca incluye fotos ni medidas. No se edita:
//   se borra y se vuelve a compartir.
// - likes: "A le dio me gusta a este entrenamiento". Uno por persona y entrenamiento.
// Al eliminar una cuenta se borran sus entrenamientos y sus me gusta; al borrar un entrenamiento,
// sus me gusta (cascadeDelete).
migrate((app) => {
  const users = app.findCollectionByNameOrId("users")
  const signedIn = "@request.auth.id != ''"

  const posts = new Collection({
    type: "base",
    name: "posts",
    listRule: signedIn,
    viewRule: signedIn,
    createRule: signedIn + " && author = @request.auth.id",
    updateRule: null,
    deleteRule: "author = @request.auth.id",
    fields: [
      { type: "relation", name: "author", required: true, collectionId: users.id, maxSelect: 1, cascadeDelete: true },
      { type: "json", name: "summary", required: true, maxSize: 16384 },
      { type: "text", name: "note", max: 280 },
      { type: "autodate", name: "created", onCreate: true },
    ],
    indexes: [
      "CREATE INDEX idx_posts_author ON posts (author)",
      "CREATE INDEX idx_posts_created ON posts (created)",
    ],
  })
  app.save(posts)

  const likes = new Collection({
    type: "base",
    name: "likes",
    listRule: signedIn,
    viewRule: signedIn,
    createRule: signedIn + " && user = @request.auth.id",
    updateRule: null,
    deleteRule: "user = @request.auth.id",
    fields: [
      { type: "relation", name: "post", required: true, collectionId: posts.id, maxSelect: 1, cascadeDelete: true },
      { type: "relation", name: "user", required: true, collectionId: users.id, maxSelect: 1, cascadeDelete: true },
      { type: "autodate", name: "created", onCreate: true },
    ],
    indexes: [
      "CREATE UNIQUE INDEX idx_likes_pair ON likes (post, user)",
    ],
  })
  app.save(likes)
}, (app) => {
  app.delete(app.findCollectionByNameOrId("likes"))
  app.delete(app.findCollectionByNameOrId("posts"))
})
