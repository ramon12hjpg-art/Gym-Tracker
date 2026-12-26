package com.ramon.gymtracker.data

import com.ramon.gymtracker.domain.AccountAction
import com.ramon.gymtracker.domain.AccountRules
import com.ramon.gymtracker.domain.ChallengeMetric
import com.ramon.gymtracker.domain.Challenges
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
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.net.URLEncoder

/** Persona en la red social (nunca incluye el correo). */
data class SocialUser(
    val id: String,
    val username: String,
    val name: String,
    val bio: String,
    /** Dirección completa de la foto de perfil, o vacío si no tiene (se muestra la inicial). */
    val avatarUrl: String = "",
    /** Rangos que la persona decidió mostrar ("PECHO" → 0..5); vacío si no los muestra. */
    val ranks: Map<String, Int> = emptyMap(),
) {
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
    val comments: Int = 0,
    /** false = publicación normal (texto y foto opcional, 1.14.0). */
    val isWorkout: Boolean = true,
    val text: String = "",
    /** Dirección completa de la foto, o vacío. */
    val imageUrl: String = "",
)

data class PostComment(val id: String, val user: SocialUser?, val text: String, val created: String, val canDelete: Boolean)

enum class NoticeType { FOLLOW, LIKE, COMMENT }

/** Aviso armado con follows, likes y comments que me apuntan (parte 3). [created] es el texto de PocketBase. */
data class Notice(val type: NoticeType, val user: SocialUser?, val postId: String?, val text: String, val created: String)

data class Challenge(
    val id: String,
    val creatorId: String,
    val title: String,
    val metric: ChallengeMetric?,
    val target: Double,
    val starts: java.time.LocalDate,
    val ends: java.time.LocalDate,
    val code: String,
)

data class ChallengeMember(val id: String, val user: SocialUser?, val value: Double)

/** Un reto en el que estoy, con mi registro de participante. */
data class MyChallenge(val challenge: Challenge, val memberId: String, val myValue: Double)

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

    /** Sube mi foto de perfil (JPEG ya reducido con [com.ramon.gymtracker.data.AvatarImage]). */
    suspend fun uploadAvatar(jpeg: ByteArray) {
        account.upload("PATCH", "/api/collections/users/records/${enc(myId())}", emptyMap(), "avatar", jpeg, AccountAction.SOCIAL)
    }

    /** Sube mis rangos (solo el número de rango por grupo) o los quita con null. */
    suspend fun setRanks(ranks: Map<String, Int>?) {
        val body = buildJsonObject {
            if (ranks == null) put("ranks", kotlinx.serialization.json.JsonNull)
            else put("ranks", buildJsonObject { ranks.forEach { (k, v) -> put(k, v) } })
        }
        account.request("PATCH", "/api/collections/users/records/${enc(myId())}", body, AccountAction.SOCIAL, auth = true)
    }

    suspend fun removeAvatar() {
        val body = buildJsonObject { put("avatar", kotlinx.serialization.json.JsonNull) }
        account.request("PATCH", "/api/collections/users/records/${enc(myId())}", body, AccountAction.SOCIAL, auth = true)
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
            "expand" to "following", "fields" to "expand.following.id,expand.following.username,expand.following.name,expand.following.avatar,expand.following.bio",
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
            put("kind", "entrenamiento")
            put("summary", json.parseToJsonElement(summaryJson))
            put("note", WorkoutPosts.cleanNote(note))
        }
        return account.request("POST", "/api/collections/posts/records", body, AccountAction.SOCIAL, auth = true).str("id")
    }

    /** Publicación normal: texto (hasta 500) y una foto opcional ya reducida con [PostImage]. */
    suspend fun createNormalPost(text: String, jpeg: ByteArray?): String {
        val fields = mapOf("author" to myId(), "kind" to "publicacion", "text" to text.trim().take(SocialRules.POST_TEXT_MAX))
        return account.upload("POST", "/api/collections/posts/records", fields, "image", jpeg, AccountAction.SOCIAL).str("id")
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

    suspend fun post(id: String): FeedPost? = listPosts("id = '${safeId(id)}'", perPage = 1).firstOrNull()

    // ---- Comentarios (parte 3) ----

    suspend fun comments(post: FeedPost): List<PostComment> {
        val me = myId()
        return get(
            "/api/collections/comments/records",
            "filter" to "post = '${safeId(post.id)}'", "sort" to "created", "perPage" to "200",
            "expand" to "user", "fields" to "id,user,text,created,expand.user.id,expand.user.username,expand.user.name,expand.user.avatar",
        ).items().map {
            val userId = it.str("user")
            PostComment(it.str("id"), it.expandedUser("user"), it.str("text"), it.str("created"), canDelete = userId == me || post.isMine)
        }
    }

    suspend fun addComment(postId: String, text: String) {
        val body = buildJsonObject {
            put("post", postId)
            put("user", myId())
            put("text", text.trim().take(SocialRules.COMMENT_MAX))
        }
        account.request("POST", "/api/collections/comments/records", body, AccountAction.SOCIAL, auth = true)
    }

    suspend fun deleteComment(id: String) {
        try {
            account.request("DELETE", "/api/collections/comments/records/${enc(id)}", null, AccountAction.SOCIAL, auth = true)
        } catch (e: AccountException) {
            if (e.status != 404) throw e
        }
    }

    // ---- Avisos (parte 3) ----

    /** Últimos avisos: quién me siguió, me dio me gusta o comentó. Lo mío no cuenta. */
    suspend fun notices(): List<Notice> {
        val me = myId()
        val follows = get(
            "/api/collections/follows/records",
            "filter" to "following = '$me'", "sort" to "-created", "perPage" to "20",
            "expand" to "follower", "fields" to "created,expand.follower.id,expand.follower.username,expand.follower.name,expand.follower.avatar",
        ).items().map { Notice(NoticeType.FOLLOW, it.expandedUser("follower"), null, "", it.str("created")) }
        val likes = get(
            "/api/collections/likes/records",
            "filter" to "post.author = '$me' && user != '$me'", "sort" to "-created", "perPage" to "20",
            "expand" to "user", "fields" to "post,created,expand.user.id,expand.user.username,expand.user.name,expand.user.avatar",
        ).items().map { Notice(NoticeType.LIKE, it.expandedUser("user"), it.str("post"), "", it.str("created")) }
        val comments = get(
            "/api/collections/comments/records",
            "filter" to "post.author = '$me' && user != '$me'", "sort" to "-created", "perPage" to "20",
            "expand" to "user", "fields" to "post,text,created,expand.user.id,expand.user.username,expand.user.name,expand.user.avatar",
        ).items().map { Notice(NoticeType.COMMENT, it.expandedUser("user"), it.str("post"), it.str("text"), it.str("created")) }
        return (follows + likes + comments).sortedByDescending { it.created }.take(40)
    }

    // ---- Retos (parte 3) ----

    suspend fun createChallenge(title: String, metric: ChallengeMetric, target: Double, starts: String, ends: String, code: String): String {
        val body = buildJsonObject {
            put("creator", myId())
            put("title", title.trim())
            put("metric", metric.key)
            put("target", target)
            put("starts", starts)
            put("ends", ends)
            put("code", code)
        }
        return account.request("POST", "/api/collections/challenges/records", body, AccountAction.SOCIAL, auth = true).str("id")
    }

    suspend fun challengeByCode(code: String): Challenge? = get(
        "/api/collections/challenges/records",
        "filter" to "code = '${Challenges.normalizeCode(code)}'", "perPage" to "1",
    ).items().firstOrNull()?.toChallenge()

    suspend fun challenge(id: String): Challenge = get("/api/collections/challenges/records/${enc(id)}").toChallenge()

    suspend fun joinChallenge(challengeId: String, value: Double): String {
        val body = buildJsonObject {
            put("challenge", challengeId)
            put("user", myId())
            put("value", value)
        }
        return account.request("POST", "/api/collections/challenge_members/records", body, AccountAction.SOCIAL, auth = true).str("id")
    }

    suspend fun updateChallengeValue(memberId: String, value: Double) {
        val body = buildJsonObject { put("value", value) }
        account.request("PATCH", "/api/collections/challenge_members/records/${enc(memberId)}", body, AccountAction.SOCIAL, auth = true)
    }

    suspend fun leaveChallenge(memberId: String) {
        account.request("DELETE", "/api/collections/challenge_members/records/${enc(memberId)}", null, AccountAction.SOCIAL, auth = true)
    }

    suspend fun deleteChallenge(id: String) {
        account.request("DELETE", "/api/collections/challenges/records/${enc(id)}", null, AccountAction.SOCIAL, auth = true)
    }

    suspend fun myChallenges(): List<MyChallenge> = get(
        "/api/collections/challenge_members/records",
        "filter" to "user = '${myId()}'", "sort" to "-created", "perPage" to "50", "expand" to "challenge",
    ).items().mapNotNull { item ->
        val challenge = item["expand"]?.jsonObject?.get("challenge")?.jsonObject?.toChallenge() ?: return@mapNotNull null
        MyChallenge(challenge, item.str("id"), item.num("value"))
    }

    /** Tabla del reto, de mayor a menor avance. */
    suspend fun challengeMembers(challengeId: String): List<ChallengeMember> = get(
        "/api/collections/challenge_members/records",
        "filter" to "challenge = '${safeId(challengeId)}'", "sort" to "-value,created", "perPage" to "200",
        "expand" to "user", "fields" to "id,value,expand.user.id,expand.user.username,expand.user.name,expand.user.avatar",
    ).items().map { ChallengeMember(it.str("id"), it.expandedUser("user"), it.num("value")) }

    private suspend fun listPosts(filter: String, perPage: Int): List<FeedPost> {
        val me = myId()
        val posts = get(
            "/api/collections/posts/records",
            "filter" to filter, "sort" to "-created", "perPage" to "$perPage",
            "expand" to "author", "fields" to POST_FIELDS,
        ).items().map { item ->
            val author = item["expand"]?.jsonObject?.get("author")?.jsonObject?.toUser()
            val id = item.str("id")
            val isWorkout = item.str("kind") != "publicacion"
            val image = item.str("image")
            FeedPost(
                id = id,
                author = author,
                summary = if (isWorkout) item["summary"]?.let { WorkoutPosts.decode(it.toString()) } else null,
                note = item.str("note"),
                created = item.str("created"),
                isMine = item.str("author") == me,
                isWorkout = isWorkout,
                text = item.str("text"),
                imageUrl = if (image.isEmpty()) "" else "$baseUrl/api/files/posts/${enc(id)}/${enc(image)}",
            )
        }
        if (posts.isEmpty()) return posts
        // "Me gusta" de esos entrenamientos en una sola consulta.
        val likes = get(
            "/api/collections/likes/records",
            "filter" to posts.joinToString(" || ") { "post = '${safeId(it.id)}'" },
            "perPage" to "500", "fields" to "id,post,user",
        ).items()
        val comments = get(
            "/api/collections/comments/records",
            "filter" to posts.joinToString(" || ") { "post = '${safeId(it.id)}'" },
            "perPage" to "500", "fields" to "post",
        ).items().groupingBy { it.str("post") }.eachCount()
        return posts.map { post ->
            val mine = likes.filter { it.str("post") == post.id }
            post.copy(
                likes = mine.size,
                myLikeId = mine.firstOrNull { it.str("user") == me }?.str("id"),
                comments = comments[post.id] ?: 0,
            )
        }
    }

    // ---- Ayudantes ----

    private suspend fun listRoutines(vararg params: Pair<String, String>): List<PublishedRoutine> =
        get("/api/collections/routines/records", *params, "expand" to "author", "fields" to ROUTINE_LIST_FIELDS)
            .items().map { it.toRoutine(withData = false) }

    private suspend fun count(filter: String): Int =
        get("/api/collections/follows/records", "filter" to filter, "perPage" to "1", "fields" to "id")
            .get("totalItems")?.jsonPrimitive?.intOrNull ?: 0

    /** Servidor actual, para armar la dirección de las fotos de perfil. */
    @Volatile private var baseUrl: String = AccountRules.DEFAULT_SERVER_URL

    private suspend fun get(path: String, vararg params: Pair<String, String>): JsonObject {
        baseUrl = account.state.first().serverUrl
        val query = params.joinToString("&") { (k, v) -> "${enc(k)}=${enc(v)}" }
        return account.request("GET", if (query.isEmpty()) path else "$path?$query", null, AccountAction.SOCIAL, auth = true)
    }

    private fun JsonObject.items(): List<JsonObject> =
        (this["items"] as? JsonArray)?.map { it.jsonObject }.orEmpty()

    private fun JsonObject.str(name: String): String = this[name]?.jsonPrimitive?.contentOrNull.orEmpty()

    private fun JsonObject.expandedUser(field: String): SocialUser? =
        this["expand"]?.jsonObject?.get(field)?.jsonObject?.toUser()

    private fun JsonObject.num(name: String): Double = this[name]?.jsonPrimitive?.doubleOrNull ?: 0.0

    private fun JsonObject.toChallenge() = Challenge(
        id = str("id"),
        creatorId = str("creator"),
        title = str("title"),
        metric = ChallengeMetric.fromKey(str("metric")),
        target = num("target"),
        starts = runCatching { java.time.LocalDate.parse(str("starts")) }.getOrDefault(java.time.LocalDate.MIN),
        ends = runCatching { java.time.LocalDate.parse(str("ends")) }.getOrDefault(java.time.LocalDate.MIN),
        code = str("code"),
    )

    private fun JsonObject.toUser(): SocialUser {
        val id = str("id")
        val file = str("avatar")
        val url = if (file.isEmpty() || id.isEmpty()) "" else "$baseUrl/api/files/users/${enc(id)}/${enc(file)}"
        val ranks = (this["ranks"] as? JsonObject)?.mapNotNull { (k, v) -> v.jsonPrimitive.intOrNull?.let { k to it } }?.toMap().orEmpty()
        return SocialUser(id, str("username"), str("name"), str("bio"), url, ranks)
    }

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
        const val USER_FIELDS = "id,username,name,bio,avatar,ranks"
        const val POST_FIELDS = "id,author,summary,note,created,kind,text,image,expand.author.id,expand.author.username,expand.author.name,expand.author.avatar"
        const val ROUTINE_LIST_FIELDS =
            "id,title,description,goal,level,days,copies,created,author,expand.author.id,expand.author.username,expand.author.name,expand.author.avatar"
    }
}
