package com.ramon.gymtracker.data

import com.ramon.gymtracker.data.db.GymDatabase
import com.ramon.gymtracker.data.model.MuscleGroup
import com.ramon.gymtracker.domain.MuscleRank
import com.ramon.gymtracker.domain.MuscleRanks
import com.ramon.gymtracker.domain.ProfileData
import com.ramon.gymtracker.domain.RankBody
import com.ramon.gymtracker.domain.RankSet
import com.ramon.gymtracker.domain.Sex
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

/** Resultado de calcular los rangos; [body] es null si faltan datos personales. */
data class RankResult(val body: RankBody?, val ranks: Map<MuscleGroup, MuscleRank>)

/**
 * Rangos por músculo (1.15.0). Se calculan en el teléfono con los entrenamientos de los últimos 90
 * días; al servidor solo sube el número de rango de cada grupo y solo si el usuario lo activa.
 */
class RankRepository(
    private val database: GymDatabase,
    private val settings: SettingsRepository,
    private val account: AccountRepository,
    private val social: SocialRepository,
) {
    private val syncing = Mutex()
    private val checking = Mutex()

    /**
     * Compara los rangos actuales con los últimos vistos, guarda los actuales y devuelve los grupos que
     * subieron (1.20.0). La primera vez solo guarda. Sin datos personales no hace nada.
     */
    suspend fun checkRankUps(): List<MuscleRank> = checking.withLock {
        val result = compute()
        if (result.body == null) return@withLock emptyList()
        val previous = settings.settings.first().lastRanks?.let { MuscleRanks.decode(it) }
        settings.setLastRanks(MuscleRanks.encode(result.ranks))
        MuscleRanks.rankUps(previous, result.ranks)
    }

    suspend fun compute(): RankResult {
        val s = settings.settings.first()
        val weight = database.bodyDao().getLatestWeight()?.weightKg
        val height = database.bodyDao().observeLatestHeight().first()?.heightCm
        val year = LocalDate.now().year
        val sex = s.sex
        if (sex == null || sex == Sex.UNSPECIFIED || weight == null || height == null) return RankResult(null, emptyMap())
        val body = RankBody(sex, weight, height, s.birthYear?.let { ProfileData.age(it, year) })
        val from = System.currentTimeMillis() - MuscleRanks.WINDOW_DAYS * 24L * 60 * 60 * 1000
        val sets = database.workoutDao().rankSetsSince(from).map {
            RankSet(it.muscleGroup, it.exerciseName, it.catalogKey, it.equipment, it.weightKg, it.reps)
        }
        return RankResult(body, MuscleRanks.compute(sets, body))
    }

    /**
     * Si "Mostrar mis rangos" está activo, sube los rangos actuales; si no, los quita del perfil.
     * Sin sesión o sin señal no hace nada (se reintenta la próxima vez).
     */
    suspend fun syncShared() {
        if (account.state.first().session == null) return
        syncing.withLock {
            runCatching {
                if (settings.settings.first().shareRanks) social.setRanks(MuscleRanks.shareable(compute().ranks))
                else social.setRanks(null)
            }
        }
    }
}
