package com.ramon.gymtracker.domain

import com.ramon.gymtracker.data.db.CompletedSetRow
import com.ramon.gymtracker.data.model.ExerciseType
import kotlin.math.abs

/** Mejores marcas de un ejercicio. Para ejercicios por tiempo solo aplica maxReps (segundos). */
data class ExerciseRecord(
    val exerciseId: Long,
    val exerciseName: String,
    val type: ExerciseType,
    val maxWeightKg: Double,
    val repsAtMaxWeight: Int,
    val maxReps: Int,
    val bestEstimatedOneRepMaxKg: Double,
    val lastPerformedAt: Long,
)

/** Récord nuevo detectado al finalizar un entrenamiento. */
sealed interface NewRecord {
    val exerciseName: String
    data class Weight(override val exerciseName: String, val weightKg: Double, val reps: Int) : NewRecord
    data class RepsAtWeight(override val exerciseName: String, val weightKg: Double, val reps: Int) : NewRecord
    data class Duration(override val exerciseName: String, val seconds: Int) : NewRecord
}

object PersonalRecords {

    /** 1RM estimado con la fórmula de Epley. Con 1 repetición devuelve el mismo peso. */
    fun estimatedOneRepMax(weightKg: Double, reps: Int): Double =
        if (reps <= 1) weightKg else weightKg * (1 + reps / 30.0)

    private fun sameWeight(a: Double, b: Double) = abs(a - b) < 0.01

    fun computeRecords(rows: List<CompletedSetRow>): List<ExerciseRecord> =
        rows.groupBy { it.exerciseId }.map { (id, sets) ->
            val maxWeight = sets.maxOf { it.weightKg }
            ExerciseRecord(
                exerciseId = id,
                exerciseName = sets.maxBy { it.startedAt }.exerciseName,
                type = sets.first().exerciseType,
                maxWeightKg = maxWeight,
                repsAtMaxWeight = sets.filter { sameWeight(it.weightKg, maxWeight) }.maxOf { it.reps },
                maxReps = sets.maxOf { it.reps },
                bestEstimatedOneRepMaxKg = sets.maxOf { estimatedOneRepMax(it.weightKg, it.reps) },
                lastPerformedAt = sets.maxOf { it.startedAt },
            )
        }.sortedBy { it.exerciseName.lowercase() }

    /**
     * Compara las series de un entrenamiento recién finalizado contra el historial previo.
     * Un ejercicio sin historial previo no genera récords (la primera vez no cuenta).
     */
    fun detectNewRecords(workoutId: Long, rows: List<CompletedSetRow>): List<NewRecord> {
        val (current, previous) = rows.partition { it.workoutId == workoutId }
        val previousByExercise = previous.groupBy { it.exerciseId }
        return current.groupBy { it.exerciseId }.mapNotNull { (exerciseId, sets) ->
            val history = previousByExercise[exerciseId] ?: return@mapNotNull null
            val name = sets.first().exerciseName
            if (sets.first().exerciseType == ExerciseType.TIME) {
                val best = sets.maxOf { it.reps }
                return@mapNotNull if (best > history.maxOf { it.reps }) NewRecord.Duration(name, best) else null
            }
            val bestSet = sets.maxWith(compareBy({ it.weightKg }, { it.reps }))
            if (bestSet.weightKg > history.maxOf { it.weightKg } + 0.001) {
                return@mapNotNull NewRecord.Weight(name, bestSet.weightKg, bestSet.reps)
            }
            // Más repeticiones que nunca con un mismo peso.
            sets.sortedByDescending { it.weightKg }.firstNotNullOfOrNull { set ->
                val prevAtWeight = history.filter { sameWeight(it.weightKg, set.weightKg) }
                if (prevAtWeight.isNotEmpty() && set.reps > prevAtWeight.maxOf { it.reps }) {
                    NewRecord.RepsAtWeight(name, set.weightKg, set.reps)
                } else null
            }
        }
    }
}
