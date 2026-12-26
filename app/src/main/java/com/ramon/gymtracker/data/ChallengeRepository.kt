package com.ramon.gymtracker.data

import com.ramon.gymtracker.data.db.GymDatabase
import com.ramon.gymtracker.domain.ChallengeMetric
import com.ramon.gymtracker.domain.Challenges
import com.ramon.gymtracker.domain.WorkoutVolumePoint
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.ZoneId

/**
 * Retos por código (parte 3). El avance de cada persona lo calcula su teléfono con sus propios
 * entrenamientos y solo sube el número (días o kilos) al servidor.
 */
class ChallengeRepository(
    private val database: GymDatabase,
    private val account: AccountRepository,
    private val social: SocialRepository,
) {
    private val syncing = Mutex()
    private val zone: ZoneId get() = ZoneId.systemDefault()

    suspend fun myProgress(challenge: Challenge): Double {
        val metric = challenge.metric ?: return 0.0
        val (from, to) = Challenges.range(challenge.starts, challenge.ends, zone)
        val points = database.workoutDao().volumesBetween(from, to).map { WorkoutVolumePoint(it.startedAt, it.volumeKg) }
        return Challenges.progress(metric, points, challenge.starts, challenge.ends, zone)
    }

    /** Crea el reto con un código nuevo y me une. Si el código ya existía, prueba otro. */
    suspend fun create(title: String, metric: ChallengeMetric, target: Double, starts: LocalDate, ends: LocalDate): String {
        var lastError: Exception? = null
        repeat(3) {
            val code = Challenges.newCode()
            try {
                val id = social.createChallenge(title, metric, target, starts.toString(), ends.toString(), code)
                join(social.challenge(id))
                return id
            } catch (e: AccountException) {
                if (e.status != 400) throw e
                lastError = e
            }
        }
        throw lastError ?: AccountException("No se pudo crear el reto")
    }

    suspend fun findByCode(code: String): Challenge =
        social.challengeByCode(code) ?: throw AccountException("No hay ningún reto con ese código")

    suspend fun join(challenge: Challenge): String = social.joinChallenge(challenge.id, myProgress(challenge))

    /** Sube mi avance en los retos en los que estoy (los terminados hace más de una semana ya no). */
    suspend fun syncMyProgress() {
        if (account.state.first().session == null) return
        syncing.withLock {
            val today = LocalDate.now()
            runCatching { social.myChallenges() }.getOrNull().orEmpty()
                .filter { !it.challenge.starts.isAfter(today) && !today.isAfter(it.challenge.ends.plusDays(7)) }
                .forEach { mine ->
                    val value = myProgress(mine.challenge)
                    if (value != mine.myValue) runCatching { social.updateChallengeValue(mine.memberId, value) }
                }
        }
    }
}
