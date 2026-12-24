package com.ramon.gymtracker.data

import androidx.room.withTransaction
import com.ramon.gymtracker.data.db.ExerciseEntity
import com.ramon.gymtracker.data.db.GymDatabase
import com.ramon.gymtracker.data.db.WorkoutEntity
import com.ramon.gymtracker.data.db.WorkoutExerciseEntity
import com.ramon.gymtracker.data.db.WorkoutSetEntity
import com.ramon.gymtracker.domain.NewRecord
import com.ramon.gymtracker.domain.PersonalRecords

/** Operaciones de varios pasos sobre entrenamientos. */
class WorkoutRepository(private val db: GymDatabase) {

    private val workoutDao = db.workoutDao()
    private val routineDao = db.routineDao()

    /**
     * Crea un entrenamiento en curso con los ejercicios del día indicado (o vacío si day es null).
     * Si ya hay uno en curso, lo devuelve sin crear otro.
     */
    suspend fun startWorkout(dayOfWeek: Int?): Long = db.withTransaction {
        workoutDao.getActiveWorkout()?.let { return@withTransaction it.id }
        val workoutId = workoutDao.insertWorkout(
            WorkoutEntity(startedAt = System.currentTimeMillis(), routineDayOfWeek = dayOfWeek)
        )
        if (dayOfWeek != null) {
            routineDao.getRoutineExercisesForDay(dayOfWeek).forEachIndexed { index, detail ->
                addExerciseInternal(workoutId, detail.exercise, index)
            }
        }
        workoutId
    }

    suspend fun addExercise(workoutId: Long, exercise: ExerciseEntity) = db.withTransaction {
        addExerciseInternal(workoutId, exercise, workoutDao.maxExercisePosition(workoutId) + 1)
    }

    /** Agrega el ejercicio con series prellenadas de la última vez (sin marcar). */
    private suspend fun addExerciseInternal(workoutId: Long, exercise: ExerciseEntity, position: Int) {
        val workoutExerciseId = workoutDao.insertExercise(
            WorkoutExerciseEntity(
                workoutId = workoutId,
                exerciseId = exercise.id,
                exerciseName = exercise.name,
                muscleGroup = exercise.muscleGroup,
                exerciseType = exercise.type,
                position = position,
            )
        )
        val lastSets = workoutDao.getLastCompletedSets(exercise.id)
        val sets = if (lastSets.isEmpty()) {
            listOf(WorkoutSetEntity(workoutExerciseId = workoutExerciseId, position = 0))
        } else {
            lastSets.mapIndexed { i, s ->
                WorkoutSetEntity(workoutExerciseId = workoutExerciseId, position = i, weightKg = s.weightKg, reps = s.reps)
            }
        }
        workoutDao.insertSets(sets)
    }

    suspend fun addSet(workoutExerciseId: Long, previous: WorkoutSetEntity?) {
        workoutDao.insertSet(
            WorkoutSetEntity(
                workoutExerciseId = workoutExerciseId,
                position = (previous?.position ?: -1) + 1,
                weightKg = previous?.weightKg ?: 0.0,
                reps = previous?.reps ?: 0,
            )
        )
    }

    suspend fun updateSetWeight(setId: Long, weightKg: Double) = workoutDao.updateSetWeight(setId, weightKg)
    suspend fun updateSetReps(setId: Long, reps: Int) = workoutDao.updateSetReps(setId, reps)
    suspend fun updateSetCompleted(setId: Long, completed: Boolean) = workoutDao.updateSetCompleted(setId, completed)
    suspend fun deleteSet(setId: Long) = workoutDao.deleteSet(setId)
    suspend fun removeExercise(workoutExerciseId: Long) = workoutDao.deleteExercise(workoutExerciseId)
    suspend fun discardWorkout(workoutId: Long) = workoutDao.deleteWorkout(workoutId)
    suspend fun deleteFinishedWorkout(workoutId: Long) = workoutDao.deleteWorkout(workoutId)

    /**
     * Finaliza: quita series no marcadas y ejercicios vacíos, guarda la hora de fin y devuelve los
     * récords nuevos. Si no queda ninguna serie, el entrenamiento se descarta y devuelve null.
     */
    suspend fun finishWorkout(workoutId: Long): List<NewRecord>? {
        val saved = db.withTransaction {
            workoutDao.deleteIncompleteSets(workoutId)
            workoutDao.deleteEmptyExercises(workoutId)
            val workout = workoutDao.getWorkout(workoutId) ?: return@withTransaction null
            if (workout.exercises.isEmpty()) {
                workoutDao.deleteWorkout(workoutId)
                return@withTransaction null
            }
            workoutDao.updateWorkout(workout.workout.copy(finishedAt = System.currentTimeMillis()))
            workout
        } ?: return null
        val exerciseIds = saved.exercises.map { it.exercise.exerciseId }.distinct()
        return PersonalRecords.detectNewRecords(workoutId, workoutDao.getCompletedSetsFor(exerciseIds))
    }
}
