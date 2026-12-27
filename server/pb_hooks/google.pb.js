/// <reference path="../pb_data/types.d.ts" />

// Inicio de sesión con Google (etapa 3b).
// La app obtiene un "ID token" del selector de cuentas de Google del teléfono y lo manda aquí.
// Este código le pregunta a Google si el token es válido y para esta app, y entonces:
//  - si ya hay una cuenta con ese correo, inicia sesión en ella;
//  - si no, pide a la app un @usuario (respuesta { needsUsername: true }) y luego crea la cuenta.
// Responde igual que el inicio de sesión normal de PocketBase ({ token, record }).
//
// Nota: en PocketBase cada handler corre aislado; las constantes van DENTRO de la función.
routerAdd("POST", "/api/gym/google", (e) => {
    // IDs de cliente del proyecto de Google Cloud (no son secretos): "Aplicación web" (lo usa Android)
    // y, cuando exista, el de "iOS" (la app de iPhone; mismo valor que GoogleAuth.iosClientID).
    const GOOGLE_CLIENT_IDS = [
        "956871391786-annu1ts5p72g8i03t1tj3vrap9ic0062.apps.googleusercontent.com",
        "956871391786-o8ndutmogapjs1e9m09pno3qs7j9qln9.apps.googleusercontent.com",
    ]

    const body = e.requestInfo().body || {}
    const idToken = String(body.idToken || "")
    if (!idToken || idToken.length > 4096) {
        throw new BadRequestError("Falta el token de Google.")
    }

    let info
    try {
        const res = $http.send({
            url: "https://oauth2.googleapis.com/tokeninfo?id_token=" + encodeURIComponent(idToken),
            method: "GET",
            timeout: 10,
        })
        if (res.statusCode !== 200) throw new Error("token rechazado")
        info = res.json
    } catch (err) {
        throw new UnauthorizedError("Google no confirmó la cuenta.")
    }

    const issOk = info.iss === "accounts.google.com" || info.iss === "https://accounts.google.com"
    const notExpired = Number(info.exp) * 1000 > Date.now()
    if (GOOGLE_CLIENT_IDS.indexOf(info.aud) < 0 || !issOk || !notExpired ||
        String(info.email_verified) !== "true" || !info.email) {
        throw new UnauthorizedError("Google no confirmó la cuenta.")
    }
    const email = String(info.email).toLowerCase()

    let record = null
    try {
        record = $app.findAuthRecordByEmail("users", email)
    } catch (_) {
        record = null
    }

    if (record) {
        if (!record.verified()) {
            // Cuenta creada antes con correo y contraseña, nunca verificada. Google acaba de probar
            // que este correo es de quien entra: se marca verificada y se cambia la contraseña por
            // una al azar, por si alguien más había registrado ese correo (cierra otras sesiones).
            record.setVerified(true)
            record.setRandomPassword()
            $app.save(record)
        }
        return $apis.recordAuthResponse(e, record, "google", null)
    }

    const username = String(body.username || "").trim().toLowerCase()
    const googleName = String(info.name || "").slice(0, 30)
    if (!username) {
        return e.json(200, { needsUsername: true, name: googleName })
    }

    record = new Record($app.findCollectionByNameOrId("users"))
    record.set("email", email)
    record.set("username", username)
    record.set("name", String(body.name != null ? body.name : googleName).trim().slice(0, 30))
    record.setVerified(true)
    record.setRandomPassword()
    $app.save(record) // si el @usuario está ocupado o no es válido, responde 400 con data.username
    return $apis.recordAuthResponse(e, record, "google", null)
})
