package com.ramon.gymtracker.domain

/**
 * Reglas de la cuenta (etapa 3a), sin dependencias de Android. Deben coincidir con
 * `server/pb_migrations/1766700000_cuentas_users.js`.
 */
object AccountRules {
    const val USERNAME_MIN = 3
    const val USERNAME_MAX = 20
    /** Mínimo de PocketBase para el campo password. */
    const val PASSWORD_MIN = 8
    const val NAME_MAX = 30
    const val DEFAULT_SERVER_URL = "https://gymserver.tailff5fa0.ts.net"

    /** ID de cliente "Aplicación web" de Google Cloud (público). El servidor revisa que el token sea para él. */
    const val GOOGLE_WEB_CLIENT_ID = "956871391786-annu1ts5p72g8i03t1tj3vrap9ic0062.apps.googleusercontent.com"

    private val usernamePattern = Regex("^[a-z0-9_.]+$")

    /** Quita espacios y pasa a minúsculas; el servidor solo acepta minúsculas. */
    fun normalizeUsername(input: String): String = input.trim().lowercase()

    /** Mensaje de error para mostrar debajo del campo, o null si el nombre es válido. */
    fun usernameError(username: String): String? = when {
        username.length < USERNAME_MIN -> "Mínimo $USERNAME_MIN caracteres"
        username.length > USERNAME_MAX -> "Máximo $USERNAME_MAX caracteres"
        !usernamePattern.matches(username) -> "Solo letras sin acento, números, punto y guion bajo"
        else -> null
    }

    fun passwordError(password: String): String? =
        if (password.length < PASSWORD_MIN) "Mínimo $PASSWORD_MIN caracteres" else null

    fun emailError(email: String): String? {
        val e = email.trim()
        val at = e.indexOf('@')
        return if (at <= 0 || at != e.lastIndexOf('@') || '.' !in e.substring(at + 1) || e.endsWith(".") || ' ' in e) {
            "Correo no válido"
        } else null
    }

    /**
     * Normaliza la dirección del servidor: agrega https:// si falta y quita la diagonal final.
     * Devuelve null si no parece una dirección.
     */
    fun normalizeServerUrl(input: String): String? {
        var url = input.trim().trimEnd('/')
        if (url.isEmpty() || ' ' in url) return null
        if (!url.startsWith("http://") && !url.startsWith("https://")) url = "https://$url"
        val host = url.substringAfter("://").substringBefore('/').substringBefore(':')
        return if (host.isEmpty() || (!host.contains('.') && host != "localhost")) null else url
    }
}

/** Qué estaba haciendo la app cuando el servidor respondió con error. */
enum class AccountAction { REGISTER, LOGIN, UPDATE, DELETE, REFRESH, GOOGLE, SOCIAL }

/**
 * Traduce una respuesta de error de PocketBase a un mensaje en español.
 * [status]: código HTTP (0 = sin conexión). [fieldCodes]: `data.<campo>.code` de la respuesta.
 */
fun accountErrorMessage(status: Int, fieldCodes: Map<String, String>, action: AccountAction): String {
    if (status == 0) return "No se pudo conectar con el servidor. Revisa tu internet o intenta más tarde."
    if (status == 429) return "Demasiados intentos. Espera un momento y vuelve a intentarlo."
    fieldCodes["username"]?.let { code ->
        return when (code) {
            "validation_not_unique" -> "Ese nombre de usuario ya está ocupado"
            else -> "Nombre de usuario no válido"
        }
    }
    fieldCodes["email"]?.let { code ->
        return when (code) {
            "validation_not_unique" -> "Ya hay una cuenta con ese correo"
            else -> "Correo no válido"
        }
    }
    if (fieldCodes.containsKey("password") || fieldCodes.containsKey("passwordConfirm")) {
        return "La contraseña debe tener al menos ${AccountRules.PASSWORD_MIN} caracteres"
    }
    if (fieldCodes.containsKey("name")) return "Nombre no válido"
    return when {
        action == AccountAction.LOGIN && status == 400 -> "Usuario, correo o contraseña incorrectos"
        action == AccountAction.GOOGLE && (status == 400 || status == 401) -> "Google no confirmó tu cuenta. Intenta de nuevo."
        status == 401 || status == 403 -> "Tu sesión expiró. Vuelve a iniciar sesión."
        action == AccountAction.SOCIAL && status == 404 -> "Ya no existe en el servidor"
        action == AccountAction.SOCIAL && status == 400 -> "No se pudo guardar. Revisa los datos."
        status == 404 && action != AccountAction.LOGIN -> "Tu cuenta ya no existe en el servidor"
        status >= 500 -> "El servidor tuvo un problema. Intenta más tarde."
        else -> "No se pudo completar la operación (código $status)"
    }
}
