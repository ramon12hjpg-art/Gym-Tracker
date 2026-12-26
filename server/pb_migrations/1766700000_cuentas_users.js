/// <reference path="../pb_data/types.d.ts" />
// Etapa 3a: cuentas de Gym Tracker.
// - Campo `username` único (minúsculas, números, punto y guion bajo; 3 a 20 caracteres).
// - Iniciar sesión con correo o con nombre de usuario.
// - Usuarios visibles solo para quien tiene sesión (para buscar amigos en la etapa 4).
//   El correo sigue oculto para los demás (emailVisibility = false).
// - Límite de peticiones activado, porque el servidor queda expuesto con Tailscale Funnel.
migrate((app) => {
  const users = app.findCollectionByNameOrId("users")

  users.fields.add(new TextField({
    name: "username",
    required: true,
    min: 3,
    max: 20,
    pattern: "^[a-z0-9_.]+$",
    presentable: true,
  }))
  users.addIndex("idx_users_username", true, "`username`", "")

  users.passwordAuth.identityFields = ["email", "username"]
  users.listRule = "@request.auth.id != ''"
  users.viewRule = "@request.auth.id != ''"
  // createRule ("" = cualquiera puede registrarse), updateRule y deleteRule (solo el dueño)
  // se quedan como vienen en PocketBase.
  app.save(users)

  const settings = app.settings()
  settings.meta.appName = "Gym Tracker"
  settings.rateLimits.enabled = true
  // Detrás de Tailscale Funnel la IP real del cliente llega en este encabezado; sin él, todas las
  // peticiones parecerían venir de 127.0.0.1 y compartirían el mismo límite.
  settings.trustedProxy.headers = ["X-Forwarded-For"]
  settings.trustedProxy.useLeftmostIP = true
  // El panel de administrador solo responde a peticiones hechas desde la propia laptop (túnel SSH:
  // ssh -L 8090:127.0.0.1:8090). Desde internet (Funnel, con X-Forwarded-For) queda bloqueado.
  settings.superuserIPs = ["127.0.0.1", "::1"]
  app.save(settings)
}, (app) => {
  const users = app.findCollectionByNameOrId("users")
  users.removeIndex("idx_users_username")
  users.fields.removeByName("username")
  users.passwordAuth.identityFields = ["email"]
  users.listRule = "id = @request.auth.id"
  users.viewRule = "id = @request.auth.id"
  app.save(users)
})
