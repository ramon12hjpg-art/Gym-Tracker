/// <reference path="../pb_data/types.d.ts" />
// Publicaciones normales (app 1.14.0): texto (hasta 500) y una foto opcional, en la misma colección
// `posts` que los entrenamientos compartidos, así usan los mismos me gusta, comentarios y avisos.
// - kind: "entrenamiento" o "publicacion" (los registros anteriores quedan vacíos = entrenamiento).
// - summary deja de ser obligatorio (solo lo llevan los entrenamientos).
// - image: un JPEG de hasta 400 KB (la app lo reduce a 1280 px antes de subirlo).
// Reglas de crear: siendo el autor, y o bien un entrenamiento con resumen, o bien una publicación sin
// resumen. Que una publicación lleve texto o foto lo valida la app.
migrate((app) => {
  const posts = app.findCollectionByNameOrId("posts")
  posts.fields.getByName("summary").required = false
  posts.fields.add(new SelectField({ name: "kind", values: ["entrenamiento", "publicacion"], maxSelect: 1 }))
  posts.fields.add(new TextField({ name: "text", max: 500 }))
  posts.fields.add(new FileField({ name: "image", maxSelect: 1, maxSize: 400 * 1024, mimeTypes: ["image/jpeg"], protected: false }))
  posts.createRule = "@request.auth.id != '' && author = @request.auth.id && (" +
    "(@request.body.kind = 'publicacion' && @request.body.summary:isset = false) || " +
    "(@request.body.kind != 'publicacion' && @request.body.summary:isset = true))"
  app.save(posts)
}, (app) => {
  const posts = app.findCollectionByNameOrId("posts")
  posts.fields.removeByName("image")
  posts.fields.removeByName("text")
  posts.fields.removeByName("kind")
  posts.fields.getByName("summary").required = true
  posts.createRule = "@request.auth.id != '' && author = @request.auth.id"
  app.save(posts)
})
