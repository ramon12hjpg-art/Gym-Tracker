package com.ramon.gymtracker.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.ramon.gymtracker.domain.AccountAction
import com.ramon.gymtracker.domain.AccountRules
import com.ramon.gymtracker.domain.accountErrorMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Archivo aparte de los ajustes: guarda la sesión (token). Está excluido del respaldo automático
 * de Android y del ZIP manual (ver `data_extraction_rules.xml`), para que nunca salga del teléfono.
 */
private val Context.accountStore by preferencesDataStore(name = "account")

/** Cuenta con sesión iniciada. El token nunca se muestra en pantalla. */
data class AccountSession(
    val userId: String,
    val username: String,
    val email: String,
    val name: String,
)

data class AccountState(
    val serverUrl: String = AccountRules.DEFAULT_SERVER_URL,
    val session: AccountSession? = null,
)

/** Cuenta de Google nueva: falta elegir el @usuario. [idToken] sirve para terminar (dura ~1 hora). */
data class PendingGoogleAccount(val idToken: String, val suggestedName: String)

/** Error del servidor ya traducido al español. */
/** [status]: código HTTP de la respuesta (0 si no hubo conexión). */
class AccountException(message: String, val sessionExpired: Boolean = false, val status: Int = 0) : Exception(message)

/**
 * Cuenta opcional en el servidor de PocketBase (etapa 3a). La app funciona igual sin cuenta.
 * Usa el cliente HTTP de Android y kotlinx.serialization (sin dependencias nuevas).
 */
class AccountRepository(private val context: Context) {

    private val tokenKey = stringPreferencesKey("token")
    private val userIdKey = stringPreferencesKey("user_id")
    private val usernameKey = stringPreferencesKey("username")
    private val emailKey = stringPreferencesKey("email")
    private val nameKey = stringPreferencesKey("name")

    private val json = Json { ignoreUnknownKeys = true }

    val state: Flow<AccountState> = context.accountStore.data.map { prefs ->
        // La dirección del servidor es fija y no se muestra al usuario. Si una versión de prueba
        // guardó otra (`server_url`), se ignora.
        AccountState(session = sessionFrom(prefs))
    }

    private fun sessionFrom(prefs: Preferences): AccountSession? {
        if (prefs[tokenKey].isNullOrEmpty()) return null
        return AccountSession(
            userId = prefs[userIdKey] ?: return null,
            username = prefs[usernameKey].orEmpty(),
            email = prefs[emailKey].orEmpty(),
            name = prefs[nameKey].orEmpty(),
        )
    }

    suspend fun register(email: String, password: String, username: String, name: String) {
        val body = buildJsonObject {
            put("email", email.trim())
            put("password", password)
            put("passwordConfirm", password)
            put("username", AccountRules.normalizeUsername(username))
            put("name", name.trim())
        }
        request("POST", "/api/collections/users/records", body, AccountAction.REGISTER, auth = false)
        login(email, password)
    }

    suspend fun login(identity: String, password: String) {
        val body = buildJsonObject {
            put("identity", identity.trim().let { if ('@' in it) it else AccountRules.normalizeUsername(it) })
            put("password", password)
        }
        saveAuth(request("POST", "/api/collections/users/auth-with-password", body, AccountAction.LOGIN, auth = false))
    }

    /**
     * Entra con la cuenta de Google ya verificada por el selector del teléfono. Si es la primera vez,
     * devuelve [PendingGoogleAccount] para pedir el @usuario y luego llamar a [finishGoogleAccount].
     */
    suspend fun loginWithGoogle(idToken: String): PendingGoogleAccount? {
        val response = request("POST", "/api/gym/google", buildJsonObject { put("idToken", idToken) }, AccountAction.GOOGLE, auth = false)
        if (response["needsUsername"]?.jsonPrimitive?.booleanOrNull == true) {
            return PendingGoogleAccount(idToken, response["name"]?.jsonPrimitive?.contentOrNull.orEmpty())
        }
        saveAuth(response)
        return null
    }

    suspend fun finishGoogleAccount(pending: PendingGoogleAccount, username: String, name: String) {
        val body = buildJsonObject {
            put("idToken", pending.idToken)
            put("username", AccountRules.normalizeUsername(username))
            put("name", name.trim())
        }
        saveAuth(request("POST", "/api/gym/google", body, AccountAction.GOOGLE, auth = false))
    }

    /**
     * Renueva el token y trae los datos actuales de la cuenta. Si el servidor dice que la sesión ya
     * no vale, la cierra en el teléfono. Sin conexión, deja todo como estaba.
     */
    suspend fun refresh() {
        if (currentToken() == null) return
        try {
            saveAuth(request("POST", "/api/collections/users/auth-refresh", null, AccountAction.REFRESH, auth = true))
        } catch (e: AccountException) {
            if (e.sessionExpired) logout()
            throw e
        }
    }

    suspend fun updateProfile(username: String, name: String) {
        val session = state.first().session ?: throw AccountException("No has iniciado sesión")
        val body = buildJsonObject {
            put("username", AccountRules.normalizeUsername(username))
            put("name", name.trim())
        }
        val record = request("PATCH", "/api/collections/users/records/${enc(session.userId)}", body, AccountAction.UPDATE, auth = true)
        saveRecord(record)
    }

    /** Borra la cuenta en el servidor (solo la cuenta; los datos del teléfono no se tocan). */
    suspend fun deleteAccount() {
        val session = state.first().session ?: throw AccountException("No has iniciado sesión")
        request("DELETE", "/api/collections/users/records/${enc(session.userId)}", null, AccountAction.DELETE, auth = true)
        logout()
    }

    /** Cierra la sesión solo en este teléfono. */
    suspend fun logout() {
        context.accountStore.edit { prefs ->
            listOf(tokenKey, userIdKey, usernameKey, emailKey, nameKey).forEach { prefs.remove(it) }
        }
    }

    private suspend fun currentToken(): String? = context.accountStore.data.first()[tokenKey]?.ifEmpty { null }

    private suspend fun saveAuth(response: JsonObject) {
        val token = response["token"]?.jsonPrimitive?.contentOrNull
            ?: throw AccountException("Respuesta inesperada del servidor")
        val record = response["record"]?.jsonObject ?: throw AccountException("Respuesta inesperada del servidor")
        context.accountStore.edit { it[tokenKey] = token }
        saveRecord(record)
    }

    private suspend fun saveRecord(record: JsonObject) {
        fun field(name: String) = record[name]?.jsonPrimitive?.contentOrNull.orEmpty()
        context.accountStore.edit { prefs ->
            prefs[userIdKey] = field("id")
            prefs[usernameKey] = field("username")
            // El correo solo viene cuando la respuesta es del propio dueño; si no viene, se conserva.
            field("email").takeIf { it.isNotEmpty() }?.let { prefs[emailKey] = it }
            prefs[nameKey] = field("name")
        }
    }

    /** Petición HTTP al servidor; también la usa [SocialRepository]. */
    internal suspend fun request(
        method: String,
        path: String,
        body: JsonObject?,
        action: AccountAction,
        auth: Boolean,
    ): JsonObject = execute(method, path, action, auth, body?.let { "application/json; charset=utf-8" to it.toString().toByteArray(Charsets.UTF_8) })

    /**
     * Petición multipart con campos de texto y, si viene, un archivo JPEG en [fileField]. La usan la
     * foto de perfil (PATCH) y las publicaciones con foto (POST).
     */
    internal suspend fun upload(
        method: String,
        path: String,
        fields: Map<String, String>,
        fileField: String,
        jpeg: ByteArray?,
        action: AccountAction,
    ): JsonObject {
        val boundary = "----gymtracker" + java.util.UUID.randomUUID().toString().replace("-", "")
        val out = java.io.ByteArrayOutputStream()
        fun write(text: String) = out.write(text.toByteArray(Charsets.UTF_8))
        fields.forEach { (name, value) ->
            write("--$boundary\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n$value\r\n")
        }
        if (jpeg != null) {
            write("--$boundary\r\nContent-Disposition: form-data; name=\"$fileField\"; filename=\"foto.jpg\"\r\nContent-Type: image/jpeg\r\n\r\n")
            out.write(jpeg)
            write("\r\n")
        }
        write("--$boundary--\r\n")
        return execute(method, path, action, auth = true, body = "multipart/form-data; boundary=$boundary" to out.toByteArray())
    }

    private suspend fun execute(
        method: String,
        path: String,
        action: AccountAction,
        auth: Boolean,
        body: Pair<String, ByteArray>?,
    ): JsonObject = withContext(Dispatchers.IO) {
        val base = state.first().serverUrl
        val token = if (auth) currentToken() ?: throw AccountException("No has iniciado sesión", sessionExpired = true) else null
        val connection = try {
            (URL(base + path).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("Accept", "application/json")
                token?.let { setRequestProperty("Authorization", it) }
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", body.first)
                    outputStream.use { it.write(body.second) }
                }
            }
        } catch (e: IOException) {
            throw AccountException(accountErrorMessage(0, emptyMap(), action))
        }
        try {
            val status = try { connection.responseCode } catch (e: IOException) {
                throw AccountException(accountErrorMessage(0, emptyMap(), action))
            }
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val parsed = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
            if (status in 200..299) return@withContext parsed ?: JsonObject(emptyMap())
            val codes = parsed?.get("data")?.let { data ->
                runCatching {
                    data.jsonObject.mapNotNull { (field, value) ->
                        value.jsonObject["code"]?.jsonPrimitive?.contentOrNull?.let { field to it }
                    }.toMap()
                }.getOrNull()
            }.orEmpty()
            throw AccountException(
                accountErrorMessage(status, codes, action),
                // En la red social un 404 es "esa rutina o persona ya no existe", no una sesión vencida.
                sessionExpired = auth && (status == 401 || status == 403 || (status == 404 && action != AccountAction.SOCIAL)),
                status = status,
            )
        } catch (e: IOException) {
            throw AccountException(accountErrorMessage(0, emptyMap(), action))
        } finally {
            connection.disconnect()
        }
    }

    private fun enc(value: String) = URLEncoder.encode(value, "UTF-8")

    private companion object {
        const val TIMEOUT_MS = 15_000
    }
}
