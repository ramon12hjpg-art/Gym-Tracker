package com.ramon.gymtracker.domain

import com.ramon.gymtracker.data.db.CompletedSetRow
import com.ramon.gymtracker.data.db.ExerciseSetRow
import com.ramon.gymtracker.data.model.ExerciseType

/** Resumen de un ejercicio en un entrenamiento, para la gráfica de progreso. */
data class ExerciseSession(
    val workoutId: Long,
    val startedAt: Long,
    /** Serie con más peso (a igual peso, más repeticiones). */
    val bestWeightKg: Double,
    val bestReps: Int,
    /** Mejor 1RM estimado (fórmula de Epley) entre las series efectivas; 0 sin peso. */
    val estimatedOneRepMaxKg: Double,
    val volumeKg: Double,
    /** Más repeticiones (o segundos) en una sola serie. */
    val maxReps: Int,
    val totalReps: Int,
    val workingSets: Int,
)

/** Qué se grafica. */
enum class ProgressMetric(val label: String) {
    MAX_WEIGHT("Peso máximo"),
    ONE_REP_MAX("1RM estimado"),
    VOLUME("Volumen"),
    MAX_REPS("Más repeticiones"),
    TOTAL_REPS("Repeticiones totales"),
    BEST_TIME("Mejor tiempo");

    fun valueOf(session: ExerciseSession): Double = when (this) {
        MAX_WEIGHT -> session.bestWeightKg
        ONE_REP_MAX -> session.estimatedOneRepMaxKg
        VOLUME -> session.volumeKg
        MAX_REPS, BEST_TIME -> session.maxReps.toDouble()
        TOTAL_REPS -> session.totalReps.toDouble()
    }

    /** Si el valor es un peso (se convierte a la unidad del usuario al mostrarlo). */
    val isWeight: Boolean get() = this == MAX_WEIGHT || this == ONE_REP_MAX || this == VOLUME
}

/** Ejercicio con historial, para la lista de la pestaña Ejercicios. */
data class ExerciseHistoryItem(
    val exerciseId: Long,
    val name: String,
    val sessions: Int,
    val lastStartedAt: Long,
    val bestWeightKg: Double,
)

object ExerciseProgress {

    /** 1RM estimado con la fórmula de Epley. Con 1 repetición es el mismo peso. */
    fun epley(weightKg: Double, reps: Int): Double =
        if (weightKg <= 0 || reps <= 0) 0.0 else if (reps == 1) weightKg else weightKg * (1 + reps / 30.0)

    /** Agrupa las series por entrenamiento, ignorando calentamiento y aproximación. Más antiguo primero. */
    fun sessions(rows: List<ExerciseSetRow>): List<ExerciseSession> =
        rows.filter { it.type.isWorking && it.reps > 0 }
            .groupBy { it.workoutId }
            .map { (workoutId, sets) ->
                val best = sets.maxWith(compareBy({ it.weightKg }, { it.reps }))
                ExerciseSession(
                    workoutId = workoutId,
                    startedAt = sets.first().startedAt,
                    bestWeightKg = best.weightKg,
                    bestReps = best.reps,
                    estimatedOneRepMaxKg = sets.maxOf { epley(it.weightKg, it.reps) },
                    volumeKg = sets.sumOf { it.weightKg * it.reps },
                    maxReps = sets.maxOf { it.reps },
                    totalReps = sets.sumOf { it.reps },
                    workingSets = sets.size,
                )
            }
            .sortedBy { it.startedAt }

    /** Métricas que tienen sentido para el ejercicio: por tiempo, sin peso o con peso. */
    fun metricsFor(type: ExerciseType, sessions: List<ExerciseSession>): List<ProgressMetric> = when {
        type == ExerciseType.TIME -> listOf(ProgressMetric.BEST_TIME)
        sessions.any { it.bestWeightKg > 0 } -> listOf(ProgressMetric.MAX_WEIGHT, ProgressMetric.ONE_REP_MAX, ProgressMetric.VOLUME)
        else -> listOf(ProgressMetric.MAX_REPS, ProgressMetric.TOTAL_REPS)
    }

    /** Ejercicios con al menos una serie hecha, el usado más recientemente primero. */
    fun history(rows: List<CompletedSetRow>): List<ExerciseHistoryItem> =
        rows.groupBy { it.exerciseId }
            .map { (id, sets) ->
                val latest = sets.maxBy { it.startedAt }
                ExerciseHistoryItem(
                    exerciseId = id,
                    name = latest.exerciseName,
                    sessions = sets.map { it.workoutId }.distinct().size,
                    lastStartedAt = latest.startedAt,
                    bestWeightKg = sets.maxOf { it.weightKg },
                )
            }
            .sortedByDescending { it.lastStartedAt }
}
