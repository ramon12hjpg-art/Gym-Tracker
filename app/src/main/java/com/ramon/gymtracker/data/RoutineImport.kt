package com.ramon.gymtracker.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.ramon.gymtracker.data.db.ExerciseEntity
import com.ramon.gymtracker.data.db.GymDatabase
import com.ramon.gymtracker.data.db.RoutineDayMuscleEntity
import com.ramon.gymtracker.data.db.RoutineExerciseEntity
import com.ramon.gymtracker.domain.ExerciseNames
import com.ramon.gymtracker.domain.ImportedExercise
import com.ramon.gymtracker.domain.RoutineImportPlan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Tamaño máximo de un archivo de rutina; una rutina real pesa unos pocos KB. */
private const val MAX_ROUTINE_BYTES = 512 * 1024

/** Lee el texto de un archivo de rutina elegido o recibido de otra app. null si no se puede leer. */
suspend fun readRoutineText(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
    runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val bytes = input.readNBytes(MAX_ROUTINE_BYTES + 1)
            if (bytes.size > MAX_ROUTINE_BYTES) null else bytes.toString(Charsets.UTF_8)
        }
    }.getOrNull()
}

/**
 * Reemplaza la rutina semanal por la importada, todo en una transacción.
 * No toca el historial ni borra ejercicios: crea los que falten como personalizados y vuelve a
 * mostrar los archivados que la rutina usa.
 */
suspend fun GymDatabase.applyRoutineImport(plan: RoutineImportPlan) = withTransaction {
    val exercises = exerciseDao()
    val routine = routineDao()
    plan.restored.forEach { exercises.update(it.copy(isArchived = false)) }
    val created = mutableMapOf<String, Long>()
    plan.days.forEach { day ->
        routine.clearDayExercises(day.day)
        routine.clearDayMuscles(day.day)
        if (day.groups.isNotEmpty()) {
            routine.insertDayMuscles(day.groups.map { RoutineDayMuscleEntity(day.day, it) })
        }
        val ids = day.exercises.map { item ->
            when (item) {
                is ImportedExercise.Existing -> item.exercise.id
                is ImportedExercise.New -> created.getOrPut(ExerciseNames.normalize(item.name)) {
                    exercises.insert(ExerciseEntity(name = item.name, muscleGroup = item.group, type = item.type, isCustom = true))
                }
            }
        }.distinct()
        routine.insertRoutineExercises(ids.mapIndexed { i, id -> RoutineExerciseEntity(day.day, id, i) })
    }
}
