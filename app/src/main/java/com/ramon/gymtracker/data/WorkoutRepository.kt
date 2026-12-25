package com.ramon.gymtracker.data

import androidx.room.withTransaction
import com.ramon.gymtracker.data.db.ExerciseEntity
import com.ramon.gymtracker.data.db.GymDatabase
import com.ramon.gymtracker.data.db.SetSegmentEntity
import com.ramon.gymtracker.data.db.SetType
import com.ramon.gymtracker.data.db.WorkoutEntity
import com.ramon.gymtracker.data.db.WorkoutExerciseEntity
import com.ramon.gymtracker.data.db.WorkoutSetEntity

/** Operaciones de varios pasos sobre entrenamientos. Todo se guarda al instante en Room. */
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

    /** Nuevo orden de los ejercicios de un entrenamiento (ids de workout_exercises). */
    suspend fun reorderExercises(workoutExerciseIds: List<Long>) = db.withTransaction {
        workoutExerciseIds.forEachIndexed { i, id -> workoutDao.updateExercisePosition(id, i) }
    }

    suspend fun addExercise(workoutId: Long, exercise: ExerciseEntity): Long = db.withTransaction {
        addExerciseInternal(workoutId, exercise, workoutDao.maxExercisePosition(workoutId) + 1)
    }

    /** Agrega el ejercicio con series prellenadas de la última vez (sin marcar, con su tipo). */
    private suspend fun addExerciseInternal(workoutId: Long, exercise: ExerciseEntity, position: Int): Long {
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
                WorkoutSetEntity(workoutExerciseId = workoutExerciseId, position = i, weightKg = s.weightKg, reps = s.reps, type = s.type)
            }
        }
        workoutDao.insertSets(sets)
        return workoutExerciseId
    }

    /** [completed]: al editar un entrenamiento terminado, la serie agregada ya cuenta como hecha. */
    suspend fun addSet(workoutExerciseId: Long, previous: WorkoutSetEntity?, completed: Boolean = false) {
        workoutDao.insertSet(
            WorkoutSetEntity(
                workoutExerciseId = workoutExerciseId,
                isCompleted = completed,
                position = (previous?.position ?: -1) + 1,
                weightKg = previous?.weightKg ?: 0.0,
                reps = previous?.reps ?: 0,
                // Una serie nueva después de un calentamiento normalmente ya es efectiva.
                type = previous?.type?.takeIf { it.isWorking && it != SetType.PR } ?: SetType.NORMAL,
            )
        )
    }

    suspend fun updateSetWeight(setId: Long, weightKg: Double) = workoutDao.updateSetWeight(setId, weightKg)
    suspend fun updateSetReps(setId: Long, reps: Int) = workoutDao.updateSetReps(setId, reps)
    suspend fun updateSetCompleted(setId: Long, completed: Boolean) = workoutDao.updateSetCompleted(setId, completed)
    suspend fun deleteSet(setId: Long) = workoutDao.deleteSet(setId)

    /** Copia peso y reps a una serie (botón "igual que la vez pasada"). */
    suspend fun copyToSet(setId: Long, weightKg: Double, reps: Int) = db.withTransaction {
        workoutDao.updateSetWeight(setId, weightKg)
        workoutDao.updateSetReps(setId, reps)
    }

    /**
     * Cambia el tipo de una serie. Al pasar a drop set o rest-pause se crea la primera etapa extra;
     * al salir de esos tipos se borran sus etapas.
     */
    suspend fun setSetType(setId: Long, type: SetType) = db.withTransaction {
        val set = workoutDao.getSet(setId) ?: return@withTransaction
        if (set.type == type) return@withTransaction
        workoutDao.updateSetType(setId, type)
        val needsSegments = type == SetType.DROP || type == SetType.REST_PAUSE
        if (!needsSegments) {
            workoutDao.deleteSegmentsOf(setId)
        } else if (workoutDao.getSegments(setId).isEmpty()) {
            workoutDao.insertSegment(firstSegmentFor(set, type))
        } else if (type == SetType.REST_PAUSE) {
            // Cambió de drop a rest-pause: las etapas no tienen sentido, se reinician.
            workoutDao.deleteSegmentsOf(setId)
            workoutDao.insertSegment(firstSegmentFor(set, type))
        }
    }

    private fun firstSegmentFor(set: WorkoutSetEntity, type: SetType) = SetSegmentEntity(
        setId = set.id,
        position = 0,
        // Drop: sugiere ~20 % menos de peso. Rest-pause: el mismo peso.
        weightKg = if (type == SetType.DROP) roundToHalf(set.weightKg * 0.8) else set.weightKg,
    )

    suspend fun addSegment(setId: Long) = db.withTransaction {
        val set = workoutDao.getSet(setId) ?: return@withTransaction
        val segments = workoutDao.getSegments(setId)
        val lastWeight = segments.lastOrNull()?.weightKg ?: set.weightKg
        workoutDao.insertSegment(
            SetSegmentEntity(
                setId = setId,
                position = (segments.lastOrNull()?.position ?: -1) + 1,
                weightKg = if (set.type == SetType.DROP) roundToHalf(lastWeight * 0.8) else lastWeight,
            )
        )
    }

    suspend fun updateSegmentWeight(id: Long, weightKg: Double) = workoutDao.updateSegmentWeight(id, weightKg)
    suspend fun updateSegmentReps(id: Long, reps: Int) = workoutDao.updateSegmentReps(id, reps)
    suspend fun deleteSegment(id: Long) = workoutDao.deleteSegment(id)

    /** Une los ejercicios en una superserie nueva (deben ser al menos dos). */
    suspend fun linkSuperset(workoutId: Long, workoutExerciseIds: List<Long>) = db.withTransaction {
        if (workoutExerciseIds.size < 2) return@withTransaction
        workoutDao.setSupersetGroup(workoutExerciseIds, workoutDao.maxSupersetGroup(workoutId) + 1)
    }

    /** Saca un ejercicio de su superserie; si queda uno solo, la superserie desaparece. */
    suspend fun unlinkSuperset(workoutExerciseId: Long) = db.withTransaction {
        val exercise = workoutDao.getWorkoutExercise(workoutExerciseId) ?: return@withTransaction
        val group = exercise.supersetGroup ?: return@withTransaction
        workoutDao.setSupersetGroup(listOf(workoutExerciseId), null)
        val rest = workoutDao.getSupersetMembers(exercise.workoutId, group)
        if (rest.size < 2) workoutDao.setSupersetGroup(rest.map { it.id }, null)
    }

    suspend fun removeExercise(workoutExerciseId: Long) = db.withTransaction {
        unlinkSuperset(workoutExerciseId)
        workoutDao.deleteExercise(workoutExerciseId)
    }

    suspend fun discardWorkout(workoutId: Long) = workoutDao.deleteWorkout(workoutId)
    suspend fun deleteFinishedWorkout(workoutId: Long) = workoutDao.deleteWorkout(workoutId)

    /**
     * Finaliza: quita series no marcadas, etapas vacías y ejercicios sin series, y guarda la hora
     * de fin. Devuelve el id, o null si no quedó ninguna serie (el entrenamiento se descarta).
     */
    suspend fun finishWorkout(workoutId: Long): Long? = db.withTransaction {
        workoutDao.deleteIncompleteSets(workoutId)
        workoutDao.deleteEmptySegments(workoutId)
        workoutDao.deleteEmptyExercises(workoutId)
        val workout = workoutDao.getWorkout(workoutId) ?: return@withTransaction null
        if (workout.exercises.isEmpty()) {
            workoutDao.deleteWorkout(workoutId)
            return@withTransaction null
        }
        workoutDao.updateWorkout(workout.workout.copy(finishedAt = System.currentTimeMillis()))
        workoutId
    }

    /**
     * Al terminar de editar un entrenamiento ya guardado: quita series sin marcar, etapas vacías y
     * ejercicios sin series. Conserva las fechas y nunca borra el entrenamiento (eso solo con
     * "Eliminar"). Devuelve cuántas series hechas quedaron.
     */
    suspend fun tidyFinishedWorkout(workoutId: Long): Int = db.withTransaction {
        workoutDao.deleteIncompleteSets(workoutId)
        workoutDao.deleteEmptySegments(workoutId)
        workoutDao.deleteEmptyExercises(workoutId)
        workoutDao.getWorkout(workoutId)?.exercises?.sumOf { it.sets.size } ?: 0
    }

    private fun roundToHalf(kg: Double): Double = Math.round(kg * 2) / 2.0
}
