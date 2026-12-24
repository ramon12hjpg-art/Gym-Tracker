package com.ramon.gymtracker.data

import com.ramon.gymtracker.data.db.ExerciseEntity
import com.ramon.gymtracker.data.db.RoutineDao
import com.ramon.gymtracker.data.model.MuscleGroup
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** Plan de un día de la rutina. dayOfWeek: 1 = lunes … 7 = domingo. */
data class DayPlan(
    val dayOfWeek: Int,
    val groups: List<MuscleGroup>,
    val exercises: List<ExerciseEntity>,
) {
    val isRestDay: Boolean get() = groups.isEmpty()
    fun exercisesFor(group: MuscleGroup) = exercises.filter { it.muscleGroup == group }
}

/** Rutina completa de lunes a domingo, siempre con 7 elementos. */
fun RoutineDao.observeWeekPlan(): Flow<List<DayPlan>> =
    combine(observeDayMuscles(), observeRoutineExercises()) { muscles, exercises ->
        (1..7).map { day ->
            DayPlan(
                dayOfWeek = day,
                groups = muscles.filter { it.dayOfWeek == day }.map { it.muscleGroup }.sortedBy { it.ordinal },
                exercises = exercises.filter { it.dayOfWeek == day }.sortedBy { it.position }.map { it.exercise },
            )
        }
    }
