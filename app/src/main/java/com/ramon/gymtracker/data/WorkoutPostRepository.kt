package com.ramon.gymtracker.data

import com.ramon.gymtracker.data.db.GymDatabase
import com.ramon.gymtracker.data.db.WorkoutPostEntity
import com.ramon.gymtracker.domain.WorkoutPostSummary
import com.ramon.gymtracker.domain.WorkoutPosts
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Entrenamientos compartidos en el Feed. Compartir primero guarda en Room (`workout_posts`) y luego
 * intenta enviar: sin señal o con el servidor apagado, queda pendiente y se envía al abrir la app,
 * al abrir el Feed o al compartir otro. Solo se envía con la cuenta que lo compartió.
 */
class WorkoutPostRepository(
    database: GymDatabase,
    private val account: AccountRepository,
    private val social: SocialRepository,
) {
    private val dao = database.workoutPostDao()
    private val sending = Mutex()

    fun observe(workoutId: Long): Flow<WorkoutPostEntity?> = dao.observe(workoutId)

    /** Guarda el entrenamiento para compartir e intenta enviarlo. Devuelve true si ya quedó enviado. */
    suspend fun share(workoutId: Long, summary: WorkoutPostSummary, note: String): Boolean {
        val accountId = social.myId()
        dao.upsert(
            WorkoutPostEntity(
                workoutId = workoutId,
                accountId = accountId,
                note = WorkoutPosts.cleanNote(note),
                summaryJson = WorkoutPosts.encode(summary),
                createdAt = System.currentTimeMillis(),
            ),
        )
        sendPending()
        return dao.get(workoutId)?.remoteId != null
    }

    /** Envía lo pendiente de la cuenta actual. Los errores se ignoran: se reintenta después. */
    suspend fun sendPending() {
        val accountId = account.state.first().session?.userId ?: return
        sending.withLock {
            for (post in dao.pending(accountId)) {
                val remoteId = runCatching { social.createPost(post.summaryJson, post.note) }.getOrNull() ?: return
                dao.markSent(post.workoutId, remoteId)
            }
        }
    }

    /** Quita el entrenamiento del Feed (y de la cola si no se había enviado). */
    suspend fun unshare(workoutId: Long) {
        val post = dao.get(workoutId) ?: return
        post.remoteId?.let { social.deletePost(it) }
        dao.delete(workoutId)
    }

    /** Borra una publicación propia desde el Feed o el perfil. */
    suspend fun deleteRemote(remoteId: String) {
        social.deletePost(remoteId)
        dao.deleteByRemoteId(remoteId)
    }
}
