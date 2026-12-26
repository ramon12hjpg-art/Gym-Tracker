/// <reference path="../pb_data/types.d.ts" />
// Etapa 4 (parte 3): comentarios en entrenamientos compartidos y retos por código.
// - comments: comentario en un entrenamiento (`posts`). Lo borra quien lo escribió o el autor del
//   entrenamiento. No se edita.
// - challenges: reto con fechas (texto AAAA-MM-DD, sin zona horaria) y métrica: "dias" (días
//   entrenados) o "volumen" (kg). `code` es el código de 6 caracteres para unirse.
// - challenge_members: quién está en un reto y su avance (`value`), que calcula y sube la app de cada
//   persona. Solo se sube ese número, nunca el detalle de los entrenamientos.
// Los avisos (te siguieron, me gusta, comentarios) no necesitan colección: la app los arma con
// follows, likes y comments.
migrate((app) => {
  const users = app.findCollectionByNameOrId("users")
  const posts = app.findCollectionByNameOrId("posts")
  const signedIn = "@request.auth.id != ''"
  const date = "^\\d{4}-\\d{2}-\\d{2}$"

  const comments = new Collection({
    type: "base",
    name: "comments",
    listRule: signedIn,
    viewRule: signedIn,
    createRule: signedIn + " && user = @request.auth.id",
    updateRule: null,
    deleteRule: "user = @request.auth.id || post.author = @request.auth.id",
    fields: [
      { type: "relation", name: "post", required: true, collectionId: posts.id, maxSelect: 1, cascadeDelete: true },
      { type: "relation", name: "user", required: true, collectionId: users.id, maxSelect: 1, cascadeDelete: true },
      { type: "text", name: "text", required: true, min: 1, max: 500 },
      { type: "autodate", name: "created", onCreate: true },
    ],
    indexes: [
      "CREATE INDEX idx_comments_post ON comments (post)",
      "CREATE INDEX idx_comments_created ON comments (created)",
    ],
  })
  app.save(comments)

  const challenges = new Collection({
    type: "base",
    name: "challenges",
    listRule: signedIn,
    viewRule: signedIn,
    createRule: signedIn + " && creator = @request.auth.id",
    updateRule: null,
    deleteRule: "creator = @request.auth.id",
    fields: [
      { type: "relation", name: "creator", required: true, collectionId: users.id, maxSelect: 1, cascadeDelete: true },
      { type: "text", name: "title", required: true, min: 3, max: 60 },
      { type: "select", name: "metric", required: true, maxSelect: 1, values: ["dias", "volumen"] },
      { type: "number", name: "target", min: 0, max: 100000000 },
      { type: "text", name: "starts", required: true, pattern: date },
      { type: "text", name: "ends", required: true, pattern: date },
      { type: "text", name: "code", required: true, min: 6, max: 6, pattern: "^[A-Z0-9]+$" },
      { type: "autodate", name: "created", onCreate: true },
    ],
    indexes: [
      "CREATE UNIQUE INDEX idx_challenges_code ON challenges (code)",
    ],
  })
  app.save(challenges)

  const members = new Collection({
    type: "base",
    name: "challenge_members",
    listRule: signedIn,
    viewRule: signedIn,
    createRule: signedIn + " && user = @request.auth.id",
    updateRule: "user = @request.auth.id && @request.body.user:isset = false && @request.body.challenge:isset = false",
    deleteRule: "user = @request.auth.id",
    fields: [
      { type: "relation", name: "challenge", required: true, collectionId: challenges.id, maxSelect: 1, cascadeDelete: true },
      { type: "relation", name: "user", required: true, collectionId: users.id, maxSelect: 1, cascadeDelete: true },
      { type: "number", name: "value", min: 0, max: 100000000 },
      { type: "autodate", name: "created", onCreate: true },
      { type: "autodate", name: "updated", onCreate: true, onUpdate: true },
    ],
    indexes: [
      "CREATE UNIQUE INDEX idx_members_pair ON challenge_members (challenge, user)",
      "CREATE INDEX idx_members_user ON challenge_members (user)",
    ],
  })
  app.save(members)
}, (app) => {
  app.delete(app.findCollectionByNameOrId("challenge_members"))
  app.delete(app.findCollectionByNameOrId("challenges"))
  app.delete(app.findCollectionByNameOrId("comments"))
})
