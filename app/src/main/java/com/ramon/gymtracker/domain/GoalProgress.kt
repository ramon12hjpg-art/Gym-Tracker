package com.ramon.gymtracker.domain

import com.ramon.gymtracker.data.db.GoalEntity
import com.ramon.gymtracker.data.db.GoalType

/** Progreso de 0 a 1 desde el valor inicial hacia la meta; sirve para subir o bajar. */
fun progressFraction(start: Double, current: Double, target: Double): Float {
    if (target == start) return if (current == target) 1f else 0f
    return ((current - start) / (target - start)).toFloat().coerceIn(0f, 1f)
}

data class GoalWithProgress(
    val goal: GoalEntity,
    val currentValue: Double?,
    val progress: Float,
) {
    val isCompleted: Boolean get() = progress >= 1f
}

object GoalCalculator {
    fun evaluate(
        goal: GoalEntity,
        latestBodyWeightKg: Double?,
        maxWeightByExercise: Map<Long, Double>,
    ): GoalWithProgress {
        val current = when (goal.type) {
            GoalType.BODY_WEIGHT -> latestBodyWeightKg
            GoalType.EXERCISE -> goal.exerciseId?.let { maxWeightByExercise[it] } ?: goal.startValue
            GoalType.CUSTOM -> goal.manualCurrent ?: goal.startValue
        }
        val progress = current?.let { progressFraction(goal.startValue, it, goal.targetValue) } ?: 0f
        return GoalWithProgress(goal, current, progress)
    }
}
