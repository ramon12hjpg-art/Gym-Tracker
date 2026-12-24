package com.ramon.gymtracker.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.ramon.gymtracker.data.model.MuscleGroup
import kotlinx.coroutines.flow.Flow

@Dao
interface ExerciseDao {
    @Query("SELECT COUNT(*) FROM exercises")
    suspend fun count(): Int

    @Insert
    suspend fun insertAll(exercises: List<ExerciseEntity>)

    @Insert
    suspend fun insert(exercise: ExerciseEntity): Long

    @Update
    suspend fun update(exercise: ExerciseEntity)

    @Query("SELECT * FROM exercises WHERE id = :id")
    suspend fun getById(id: Long): ExerciseEntity?

    @Query("SELECT * FROM exercises WHERE isArchived = 0 ORDER BY name COLLATE LOCALIZED")
    fun observeActive(): Flow<List<ExerciseEntity>>

    @Query("SELECT * FROM exercises WHERE isArchived = 0 AND muscleGroup = :group ORDER BY name COLLATE LOCALIZED")
    fun observeActiveByGroup(group: MuscleGroup): Flow<List<ExerciseEntity>>

    @Query("SELECT * FROM exercises WHERE isCustom = 1 AND isArchived = 0 ORDER BY name COLLATE LOCALIZED")
    fun observeCustom(): Flow<List<ExerciseEntity>>
}

@Dao
interface RoutineDao {
    @Query("SELECT * FROM routine_day_muscles")
    fun observeDayMuscles(): Flow<List<RoutineDayMuscleEntity>>

    @Query("SELECT * FROM routine_day_muscles")
    suspend fun getDayMuscles(): List<RoutineDayMuscleEntity>

    @Query(
        """SELECT r.dayOfWeek, r.position, e.* FROM routine_exercises r
           JOIN exercises e ON e.id = r.exerciseId
           WHERE e.isArchived = 0 ORDER BY r.dayOfWeek, r.position"""
    )
    fun observeRoutineExercises(): Flow<List<RoutineExerciseDetail>>

    @Query(
        """SELECT r.dayOfWeek, r.position, e.* FROM routine_exercises r
           JOIN exercises e ON e.id = r.exerciseId
           WHERE e.isArchived = 0 AND r.dayOfWeek = :day ORDER BY r.position"""
    )
    suspend fun getRoutineExercisesForDay(day: Int): List<RoutineExerciseDetail>

    @Query("DELETE FROM routine_day_muscles WHERE dayOfWeek = :day")
    suspend fun clearDayMuscles(day: Int)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDayMuscles(items: List<RoutineDayMuscleEntity>)

    @Query(
        """DELETE FROM routine_exercises WHERE dayOfWeek = :day AND exerciseId IN
           (SELECT id FROM exercises WHERE muscleGroup NOT IN (:keptGroups))"""
    )
    suspend fun removeExercisesOutsideGroups(day: Int, keptGroups: List<MuscleGroup>)

    @Query("DELETE FROM routine_exercises WHERE dayOfWeek = :day")
    suspend fun clearDayExercises(day: Int)

    @Query(
        """DELETE FROM routine_exercises WHERE dayOfWeek = :day AND exerciseId IN
           (SELECT id FROM exercises WHERE muscleGroup = :group)"""
    )
    suspend fun clearDayGroupExercises(day: Int, group: MuscleGroup)

    @Query("DELETE FROM routine_exercises WHERE exerciseId = :exerciseId")
    suspend fun removeExerciseFromRoutine(exerciseId: Long)

    @Query("SELECT COALESCE(MAX(position), -1) FROM routine_exercises WHERE dayOfWeek = :day")
    suspend fun maxPosition(day: Int): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoutineExercises(items: List<RoutineExerciseEntity>)

    /** Reemplaza los grupos de un día y quita ejercicios de grupos que ya no están. */
    @Transaction
    suspend fun setDayMuscles(day: Int, groups: Set<MuscleGroup>) {
        clearDayMuscles(day)
        if (groups.isEmpty()) {
            clearDayExercises(day)
        } else {
            insertDayMuscles(groups.map { RoutineDayMuscleEntity(day, it) })
            removeExercisesOutsideGroups(day, groups.toList())
        }
    }

    /** Reemplaza los ejercicios de un grupo en un día, conservando el orden de selección. */
    @Transaction
    suspend fun setDayGroupExercises(day: Int, group: MuscleGroup, exerciseIds: List<Long>) {
        clearDayGroupExercises(day, group)
        val start = maxPosition(day) + 1
        insertRoutineExercises(exerciseIds.mapIndexed { i, id -> RoutineExerciseEntity(day, id, start + i) })
    }
}

@Dao
interface WorkoutDao {
    @Insert
    suspend fun insertWorkout(workout: WorkoutEntity): Long

    @Update
    suspend fun updateWorkout(workout: WorkoutEntity)

    @Query("DELETE FROM workouts WHERE id = :id")
    suspend fun deleteWorkout(id: Long)

    @Insert
    suspend fun insertExercise(exercise: WorkoutExerciseEntity): Long

    @Query("DELETE FROM workout_exercises WHERE id = :id")
    suspend fun deleteExercise(id: Long)

    @Insert
    suspend fun insertSet(set: WorkoutSetEntity): Long

    @Insert
    suspend fun insertSets(sets: List<WorkoutSetEntity>)

    // Actualizaciones por campo: evitan sobrescribir cambios con una copia vieja de la serie.
    @Query("UPDATE workout_sets SET weightKg = :weightKg WHERE id = :setId")
    suspend fun updateSetWeight(setId: Long, weightKg: Double)

    @Query("UPDATE workout_sets SET reps = :reps WHERE id = :setId")
    suspend fun updateSetReps(setId: Long, reps: Int)

    @Query("UPDATE workout_sets SET isCompleted = :completed WHERE id = :setId")
    suspend fun updateSetCompleted(setId: Long, completed: Boolean)

    @Query("DELETE FROM workout_sets WHERE id = :setId")
    suspend fun deleteSet(setId: Long)

    @Query("SELECT * FROM workouts WHERE finishedAt IS NULL ORDER BY startedAt DESC LIMIT 1")
    suspend fun getActiveWorkout(): WorkoutEntity?

    @Transaction
    @Query("SELECT * FROM workouts WHERE finishedAt IS NULL ORDER BY startedAt DESC LIMIT 1")
    fun observeActiveWorkout(): Flow<WorkoutWithExercises?>

    @Transaction
    @Query("SELECT * FROM workouts WHERE id = :id")
    fun observeWorkout(id: Long): Flow<WorkoutWithExercises?>

    @Transaction
    @Query("SELECT * FROM workouts WHERE id = :id")
    suspend fun getWorkout(id: Long): WorkoutWithExercises?

    @Query(
        """SELECT w.id, w.startedAt, w.finishedAt,
                  COUNT(DISTINCT we.id) AS exerciseCount,
                  COUNT(s.id) AS setCount,
                  GROUP_CONCAT(DISTINCT we.muscleGroup) AS muscleGroups
           FROM workouts w
           LEFT JOIN workout_exercises we ON we.workoutId = w.id
           LEFT JOIN workout_sets s ON s.workoutExerciseId = we.id
           WHERE w.finishedAt IS NOT NULL
           GROUP BY w.id ORDER BY w.startedAt DESC"""
    )
    fun observeFinishedSummaries(): Flow<List<WorkoutSummary>>

    @Query(
        """SELECT we.exerciseId, we.exerciseName, we.exerciseType, s.weightKg, s.reps,
                  w.id AS workoutId, w.startedAt
           FROM workout_sets s
           JOIN workout_exercises we ON we.id = s.workoutExerciseId
           JOIN workouts w ON w.id = we.workoutId
           WHERE w.finishedAt IS NOT NULL AND s.isCompleted = 1 AND s.reps > 0
           ORDER BY w.startedAt"""
    )
    fun observeCompletedSets(): Flow<List<CompletedSetRow>>

    @Query(
        """SELECT we.exerciseId, we.exerciseName, we.exerciseType, s.weightKg, s.reps,
                  w.id AS workoutId, w.startedAt
           FROM workout_sets s
           JOIN workout_exercises we ON we.id = s.workoutExerciseId
           JOIN workouts w ON w.id = we.workoutId
           WHERE w.finishedAt IS NOT NULL AND s.isCompleted = 1 AND s.reps > 0
           AND we.exerciseId IN (:exerciseIds)"""
    )
    suspend fun getCompletedSetsFor(exerciseIds: List<Long>): List<CompletedSetRow>

    /** Series de la última vez que se completó el ejercicio (excluye el entrenamiento en curso). */
    @Query(
        """SELECT s.* FROM workout_sets s
           JOIN workout_exercises we ON we.id = s.workoutExerciseId
           WHERE s.isCompleted = 1 AND we.id = (
               SELECT we2.id FROM workout_exercises we2
               JOIN workouts w2 ON w2.id = we2.workoutId
               WHERE we2.exerciseId = :exerciseId AND w2.finishedAt IS NOT NULL
               ORDER BY w2.startedAt DESC LIMIT 1)
           ORDER BY s.position"""
    )
    suspend fun getLastCompletedSets(exerciseId: Long): List<WorkoutSetEntity>

    @Query("DELETE FROM workout_sets WHERE isCompleted = 0 AND workoutExerciseId IN (SELECT id FROM workout_exercises WHERE workoutId = :workoutId)")
    suspend fun deleteIncompleteSets(workoutId: Long)

    @Query("DELETE FROM workout_exercises WHERE workoutId = :workoutId AND id NOT IN (SELECT workoutExerciseId FROM workout_sets)")
    suspend fun deleteEmptyExercises(workoutId: Long)

    @Query("SELECT COALESCE(MAX(position), -1) FROM workout_exercises WHERE workoutId = :workoutId")
    suspend fun maxExercisePosition(workoutId: Long): Int
}

@Dao
interface BodyDao {
    @Insert
    suspend fun insert(entry: BodyEntryEntity): Long

    @Delete
    suspend fun delete(entry: BodyEntryEntity)

    @Query("SELECT * FROM body_entries ORDER BY date DESC, id DESC")
    fun observeAll(): Flow<List<BodyEntryEntity>>

    @Query("SELECT * FROM body_entries WHERE weightKg IS NOT NULL ORDER BY date DESC, id DESC LIMIT 1")
    fun observeLatestWeight(): Flow<BodyEntryEntity?>

    @Query("SELECT * FROM body_entries WHERE weightKg IS NOT NULL ORDER BY date DESC, id DESC LIMIT 1")
    suspend fun getLatestWeight(): BodyEntryEntity?
}

@Dao
interface GoalDao {
    @Insert
    suspend fun insert(goal: GoalEntity): Long

    @Update
    suspend fun update(goal: GoalEntity)

    @Delete
    suspend fun delete(goal: GoalEntity)

    @Query("SELECT * FROM goals ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<GoalEntity>>
}

@Dao
interface PhotoDao {
    @Insert
    suspend fun insert(photo: PhotoEntity): Long

    @Update
    suspend fun update(photo: PhotoEntity)

    @Delete
    suspend fun delete(photo: PhotoEntity)

    @Query("SELECT * FROM photos ORDER BY date DESC, id DESC")
    fun observeAll(): Flow<List<PhotoEntity>>

    @Query("SELECT * FROM photos WHERE id = :id")
    fun observeById(id: Long): Flow<PhotoEntity?>
}

/** Lectura y escritura completa de la base, usada por el respaldo. */
@Dao
interface BackupDao {
    @Query("SELECT * FROM exercises") suspend fun exercises(): List<ExerciseEntity>
    @Query("SELECT * FROM routine_day_muscles") suspend fun routineDayMuscles(): List<RoutineDayMuscleEntity>
    @Query("SELECT * FROM routine_exercises") suspend fun routineExercises(): List<RoutineExerciseEntity>
    @Query("SELECT * FROM workouts") suspend fun workouts(): List<WorkoutEntity>
    @Query("SELECT * FROM workout_exercises") suspend fun workoutExercises(): List<WorkoutExerciseEntity>
    @Query("SELECT * FROM workout_sets") suspend fun workoutSets(): List<WorkoutSetEntity>
    @Query("SELECT * FROM body_entries") suspend fun bodyEntries(): List<BodyEntryEntity>
    @Query("SELECT * FROM goals") suspend fun goals(): List<GoalEntity>
    @Query("SELECT * FROM photos") suspend fun photos(): List<PhotoEntity>

    @Insert suspend fun insertExercises(items: List<ExerciseEntity>)
    @Insert suspend fun insertRoutineDayMuscles(items: List<RoutineDayMuscleEntity>)
    @Insert suspend fun insertRoutineExercises(items: List<RoutineExerciseEntity>)
    @Insert suspend fun insertWorkouts(items: List<WorkoutEntity>)
    @Insert suspend fun insertWorkoutExercises(items: List<WorkoutExerciseEntity>)
    @Insert suspend fun insertWorkoutSets(items: List<WorkoutSetEntity>)
    @Insert suspend fun insertBodyEntries(items: List<BodyEntryEntity>)
    @Insert suspend fun insertGoals(items: List<GoalEntity>)
    @Insert suspend fun insertPhotos(items: List<PhotoEntity>)
}
