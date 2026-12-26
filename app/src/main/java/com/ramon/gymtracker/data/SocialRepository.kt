package com.ramon.gymtracker.data

import com.ramon.gymtracker.domain.AccountAction
import com.ramon.gymtracker.domain.Recommendations
import com.ramon.gymtracker.domain.RoutineShare
import com.ramon.gymtracker.domain.SharedRoutine
import com.ramon.gymtracker.domain.SocialRules
import com.ramon.gymtracker.domain.TrainingGoal
import com.ramon.gymtracker.domain.TrainingLevel
import com.ramon.gymtracker.domain.WorkoutPostSummary
import com.ramon.gymtracker.domain.WorkoutPosts
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.net.URLEncoder

/** Persona en la red social (nunca incluye el correo). */
data class SocialUser(val id: String, val username: String, val name: String, val bio: String) {
    val displayName: String get() = name.ifBlank { "@$username" }
}

data class SocialProfile(
    val user: SocialUser,
    val followers: Int,
    val following: Int,
    /** Id del registro "yo sigo a esta persona", o null si no la sigo. */
    val myFollowId: String?,
    val isMe: Boolean,
)

/** Entrenamiento compartido en el Feed, con sus "me gusta". */
data class FeedPost(
    val id: String,
    val author: SocialUser?,
    val summary: WorkoutPostSummary?,
    val note: String,
    val created: String,
    val likes: Int = 0,
    /** Id de mi "me gusta", o null si no le he dado. */
    val myLikeId: String? = null,
    val isMine: Boolean = false,
)

/** Rutina publicada. [routine] solo viene al abrir el detalle (en las listas es null). */
data class PublishedRoutine(
    val id: String,
    val author: SocialUser?,
    val title: String,
    val description: String,
    val goal: TrainingGoal?,
    val level: TrainingLevel?,
    val days: Int,
    val copies: Int,
    val created: String,
    val routine: SharedRoutine?,
)

/**
 * Red social (etapa 4): perfiles, seguir personas y rutinas publicadas, en el mismo servidor y con
 * la misma sesión que [AccountRepository]. Sin sesión, todo lanza [AccountException].
 */
class SocialRepository(private val account: AccountRepository) {

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun myId(): String = account.state.first().session?.userId
        ?: throw AccountException("Inicia sesión para usar la comunidad", sessionExpired = true)

    // ---- Personas ----

    suspend fun searchUsers(query: String): List<SocialUser> {
        val q = SocialRules.filterText(query)
        if (q.length < 2) return emptyList()
        val me = myId()
        val res = get(
            "/api/collections/users/records",
            "filter" to "(username ~ '$q' || name ~ '$q') && id != '$me'",
            "sort" to "username", "perPage" to "30", "fields" to USER_FIELDS,
        )
        return res.items().map { it.toUser() }
    }

    suspend fun profile(userId: String): SocialProfile {
        val me = myId()
        val user = get("/api/collections/users/records/${enc(userId)}", "fields" to USER_FIELDS).toUser()
        val followers = count("following = '${safeId(userId)}'")
        val following = count("follower = '${safeId(userId)}'")
        val myFollow = if (userId == me) null else get(
            "/api/collections/follows/records",
            "filter" to "follower = '$me' && following = '${safeId(userId)}'", "perPage" to "1", "fields" to "id",
        ).items().firstOrNull()?.str("id")
        return SocialProfile(user, followers, following, myFollow, isMe = userId == me)
    }

    suspend fun updateBio(bio: String) {
        val body = buildJsonObject { put("bio", bio.trim().take(SocialRules.BIO_MAX)) }
        account.request("PATCH", "/api/collections/users/records/${enc(myId())}", body, AccountAction.SOCIAL, auth = true)
    }

    suspend fun follow(userId: String): String {
        val body = buildJsonObject {
            put("follower", myId())
            put("following", userId)
        }
        return account.request("POST", "/api/collections/follows/records", body, AccountAction.SOCIAL, auth = true).str("id")
    }

    suspend fun unfollow(followId: String) {
        account.request("DELETE", "/api/collections/follows/records/${enc(followId)}", null, AccountAction.SOCIAL, auth = true)
    }

    /** Personas que sigo (hasta 200 en esta versión). */
    suspend fun followingUsers(): List<SocialUser> {
        val res = get(
            "/api/collections/follows/records",
            "filter" to "follower = '${myId()}'", "perPage" to "200", "sort" to "-created",
            "expand" to "following", "fields" to "expand.following.id,expand.following.username,expand.following.name,expand.following.bio",
        )
        return res.items().mapNotNull { it["expand"]?.jsonObject?.get("following")?.jsonObject?.toUser() }
    }

    // ---- Rutinas ----

    suspend fun routinesBy(userId: String): List<PublishedRoutine> = listRoutines(
        "filter" to "author = '${safeId(userId)}'", "sort" to "-created",
    )

    /** Rutinas nuevas de la gente que sigo. */
    suspend fun followingRoutines(following: List<SocialUser>): List<PublishedRoutine> {
        if (following.isEmpty()) return emptyList()
        val filter = following.take(50).joinToString(" || ") { "author = '${safeId(it.id)}'" }
        return listRoutines("filter" to filter, "sort" to "-created", "perPage" to "30")
    }

    /** Las más copiadas, opcionalmente del objetivo y nivel indicados. */
    suspend fun popularRoutines(goal: TrainingGoal? = null, level: TrainingLevel? = null): List<PublishedRoutine> {
        val parts = listOfNotNull(goal?.let { "goal = '${it.key}'" }, level?.let { "level = '${it.key}'" })
        val params = mutableListOf("sort" to "-copies,-created", "perPage" to "30")
        if (parts.isNotEmpty()) params += "filter" to parts.joinToString(" && ")
        return listRoutines(*params.toTypedArray())
    }

    suspend fun routine(id: String): PublishedRoutine =
        get("/api/collections/routines/records/${enc(id)}", "expand" to "author").toRoutine(withData = true)

    suspend fun publishRoutine(
        title: String,
        description: String,
        goal: TrainingGoal,
        level: TrainingLevel,
        routine: SharedRoutine,
    ): String {
        val body = buildJsonObject {
            put("author", myId())
            put("title", title.trim())
            put("description", description.trim().take(SocialRules.DESCRIPTION_MAX))
            put("goal", goal.key)
            put("level", level.key)
            put("days", Recommendations.trainingDays(routine))
            put("data", json.parseToJsonElement(RoutineShare.encode(routine.copy(author = null))))
        }
        return account.request("POST", "/api/collections/routines/records", body, AccountAction.SOCIAL, auth = true).str("id")
    }

    suspend fun deleteRoutine(id: String) {
        account.request("DELETE", "/api/collections/routines/records/${enc(id)}", null, AccountAction.SOCIAL, auth = true)
    }

    /** Suma una copia al contador. Si falla no importa: la copia en el teléfono ya se hizo. */
    suspend fun registerCopy(id: String) {
        runCatching { account.request("POST", "/api/gym/routines/${enc(id)}/copy", null, AccountAction.SOCIAL, auth = true) }
    }

    // ---- Entrenamientos compartidos (parte 2) ----

    suspend fun createPost(summaryJson: String, note: String): String {
        val body = buildJsonObject {
            put("author", myId())
            put("summary", json.parseToJsonElement(summaryJson))
            put("note", WorkoutPosts.cleanNote(note))
        }
        return account.request("POST", "/api/collections/posts/records", body, AccountAction.SOCIAL, auth = true).str("id")
    }

    /** Si ya no existía en el servidor, se toma como borrado. */
    suspend fun deletePost(id: String) {
        try {
            account.request("DELETE", "/api/collections/posts/records/${enc(id)}", null, AccountAction.SOCIAL, auth = true)
        } catch (e: AccountException) {
            if (e.status != 404) throw e
        }
    }

    suspend fun postsBy(userId: String): List<FeedPost> =
        listPosts("author = '${safeId(userId)}'", perPage = 20)

    /** Entrenamientos recientes míos y de la gente que sigo. */
    suspend fun feedPosts(following: List<SocialUser>): List<FeedPost> {
        val ids = (following.take(50).map { it.id } + myId()).distinct()
        return listPosts(ids.joinToString(" || ") { "author = '${safeId(it)}'" }, perPage = 30)
    }

    suspend fun like(postId: String): String {
        val body = buildJsonObject {
            put("post", postId)
            put("user", myId())
        }
        return account.request("POST", "/api/collections/likes/records", body, AccountAction.SOCIAL, auth = true).str("id")
    }

    suspend fun unlike(likeId: String) {
        try {
            account.request("DELETE", "/api/collections/likes/records/${enc(likeId)}", null, AccountAction.SOCIAL, auth = true)
        } catch (e: AccountException) {
            if (e.status != 404) throw e
        }
    }

    /** Da o quita "me gusta" y devuelve el entrenamiento con el conteo actualizado. */
    suspend fun toggleLike(post: FeedPost): FeedPost =
        if (post.myLikeId != null) {
            unlike(post.myLikeId)
            post.copy(myLikeId = null, likes = (post.likes - 1).coerceAtLeast(0))
        } else {
            post.copy(myLikeId = like(post.id), likes = post.likes + 1)
        }

    private suspend fun listPosts(filter: String, perPage: Int): List<FeedPost> {
        val me = myId()
        val posts = get(
            "/api/collections/posts/records",
            "filter" to filter, "sort" to "-created", "perPage" to "$perPage",
            "expand" to "author", "fields" to POST_FIELDS,
        ).items().map { item ->
            val author = item["expand"]?.jsonObject?.get("author")?.jsonObject?.toUser()
            FeedPost(
                id = item.str("id"),
                author = author,
                summary = item["summary"]?.let { WorkoutPosts.decode(it.toString()) },
                note = item.str("note"),
                created = item.str("created"),
                isMine = item.str("author") == me,
            )
        }
        if (posts.isEmpty()) return posts
        // "Me gusta" de esos entrenamientos en una sola consulta.
        val likes = get(
            "/api/collections/likes/records",
            "filter" to posts.joinToString(" || ") { "post = '${safeId(it.id)}'" },
            "perPage" to "500", "fields" to "id,post,user",
        ).items()
        return posts.map { post ->
            val mine = likes.filter { it.str("post") == post.id }
            post.copy(likes = mine.size, myLikeId = mine.firstOrNull { it.str("user") == me }?.str("id"))
        }
    }

    // ---- Ayudantes ----

    private suspend fun listRoutines(vararg params: Pair<String, String>): List<PublishedRoutine> =
        get("/api/collections/routines/records", *params, "expand" to "author", "fields" to ROUTINE_LIST_FIELDS)
            .items().map { it.toRoutine(withData = false) }

    private suspend fun count(filter: String): Int =
        get("/api/collections/follows/records", "filter" to filter, "perPage" to "1", "fields" to "id")
            .get("totalItems")?.jsonPrimitive?.intOrNull ?: 0

    private suspend fun get(path: String, vararg params: Pair<String, String>): JsonObject {
        val query = params.joinToString("&") { (k, v) -> "${enc(k)}=${enc(v)}" }
        return account.request("GET", if (query.isEmpty()) path else "$path?$query", null, AccountAction.SOCIAL, auth = true)
    }

    private fun JsonObject.items(): List<JsonObject> =
        (this["items"] as? JsonArray)?.map { it.jsonObject }.orEmpty()

    private fun JsonObject.str(name: String): String = this[name]?.jsonPrimitive?.contentOrNull.orEmpty()

    private fun JsonObject.toUser() = SocialUser(str("id"), str("username"), str("name"), str("bio"))

    private fun JsonObject.toRoutine(withData: Boolean) = PublishedRoutine(
        id = str("id"),
        author = this["expand"]?.jsonObject?.get("author")?.jsonObject?.toUser(),
        title = str("title"),
        description = str("description"),
        goal = TrainingGoal.fromKey(str("goal")),
        level = TrainingLevel.fromKey(str("level")),
        days = this["days"]?.jsonPrimitive?.intOrNull ?: 0,
        copies = this["copies"]?.jsonPrimitive?.intOrNull ?: 0,
        created = str("created"),
        routine = if (withData) this["data"]?.let { RoutineShare.decode(it.toString()) } else null,
    )

    private fun enc(value: String) = URLEncoder.encode(value, "UTF-8")

    /** Los ids de PocketBase son alfanuméricos; cualquier otra cosa se descarta antes del filtro. */
    private fun safeId(id: String) = id.filter { it.isLetterOrDigit() }

    private companion object {
        const val USER_FIELDS = "id,username,name,bio"
        const val POST_FIELDS = "id,author,summary,note,created,expand.author.id,expand.author.username,expand.author.name"
        const val ROUTINE_LIST_FIELDS =
            "id,title,description,goal,level,days,copies,created,author,expand.author.id,expand.author.username,expand.author.name"
    }
}
