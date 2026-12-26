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

    @Query("UPDATE exercises SET baseWeightKg = :kg WHERE id = :id")
    suspend fun updateBaseWeight(id: Long, kg: Double?)

    @Query("UPDATE exercises SET note = :note WHERE id = :id")
    suspend fun updateNote(id: Long, note: String)

    @Query("UPDATE exercises SET photoFileName = :fileName WHERE id = :id")
    suspend fun updatePhoto(id: Long, fileName: String?)

    @Query("SELECT * FROM exercises WHERE id = :id")
    suspend fun getById(id: Long): ExerciseEntity?

    @Query("SELECT * FROM exercises WHERE isArchived = 0 ORDER BY name COLLATE LOCALIZED")
    fun observeActive(): Flow<List<ExerciseEntity>>

    @Query("SELECT * FROM exercises WHERE isArchived = 0 AND muscleGroup = :group ORDER BY name COLLATE LOCALIZED")
    fun observeActiveByGroup(group: MuscleGroup): Flow<List<ExerciseEntity>>

    @Query("SELECT * FROM exercises WHERE isCustom = 1 AND isArchived = 0 ORDER BY name COLLATE LOCALIZED")
    fun observeCustom(): Flow<List<ExerciseEntity>>

    @Query("SELECT * FROM exercises")
    suspend fun getAll(): List<ExerciseEntity>

    @Query("SELECT * FROM exercises WHERE id IN (:ids)")
    fun observeByIds(ids: List<Long>): Flow<List<ExerciseEntity>>

    // ---- Unir un ejercicio duplicado en otro (sincronización del catálogo) ----

    /** Pasa los días de rutina de [from] a [to], salvo los días donde [to] ya está. */
    @Query(
        "UPDATE routine_exercises SET exerciseId = :to WHERE exerciseId = :from " +
            "AND dayOfWeek NOT IN (SELECT dayOfWeek FROM routine_exercises WHERE exerciseId = :to)"
    )
    suspend fun moveRoutineEntries(from: Long, to: Long)

    @Query("DELETE FROM routine_exercises WHERE exerciseId = :exerciseId")
    suspend fun deleteRoutineEntries(exerciseId: Long)

    /** Agrega a cada día de la rutina donde está el ejercicio el grupo muscular dado (si falta). */
    @Query(
        "INSERT OR IGNORE INTO routine_day_muscles (dayOfWeek, muscleGroup) " +
            "SELECT DISTINCT dayOfWeek, :group FROM routine_exercises WHERE exerciseId = :exerciseId"
    )
    suspend fun addGroupToRoutineDaysOf(exerciseId: Long, group: String)

    @Query("UPDATE workout_exercises SET exerciseId = :to WHERE exerciseId = :from")
    suspend fun moveWorkoutEntries(from: Long, to: Long)

    @Query("UPDATE goals SET exerciseId = :to WHERE exerciseId = :from")
    suspend fun moveGoals(from: Long, to: Long)

    @Query("UPDATE personal_records SET exerciseId = :to WHERE exerciseId = :from")
    suspend fun moveRecords(from: Long, to: Long)
}

/** Ejercicio activo con el mismo nombre (sin importar acentos ni mayúsculas), o null. */
suspend fun ExerciseDao.findActiveByName(name: String, exceptId: Long? = null): ExerciseEntity? {
    val target = com.ramon.gymtracker.domain.ExerciseNames.normalize(name)
    return getAll().firstOrNull {
        !it.isArchived && it.id != exceptId && com.ramon.gymtracker.domain.ExerciseNames.normalize(it.name) == target
    }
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

    @Query("UPDATE routine_exercises SET position = :position WHERE dayOfWeek = :day AND exerciseId = :exerciseId")
    suspend fun updateRoutinePosition(day: Int, exerciseId: Long, position: Int)

    /** Nuevo orden de los ejercicios de un día (el orden en que entran al entrenamiento). */
    @Transaction
    suspend fun reorderDay(day: Int, exerciseIds: List<Long>) {
        exerciseIds.forEachIndexed { i, id -> updateRoutinePosition(day, id, i) }
    }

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

    @Query("UPDATE workout_sets SET type = :type WHERE id = :setId")
    suspend fun updateSetType(setId: Long, type: SetType)

    @Query("DELETE FROM workout_sets WHERE id = :setId")
    suspend fun deleteSet(setId: Long)

    @Query("SELECT * FROM workout_sets WHERE id = :setId")
    suspend fun getSet(setId: Long): WorkoutSetEntity?

    @Query("SELECT * FROM workout_sets WHERE workoutExerciseId = :workoutExerciseId ORDER BY position")
    suspend fun getSets(workoutExerciseId: Long): List<WorkoutSetEntity>

    // Etapas de drop sets y rest-pause
    @Insert
    suspend fun insertSegment(segment: SetSegmentEntity): Long

    @Query("UPDATE set_segments SET weightKg = :weightKg WHERE id = :id")
    suspend fun updateSegmentWeight(id: Long, weightKg: Double)

    @Query("UPDATE set_segments SET reps = :reps WHERE id = :id")
    suspend fun updateSegmentReps(id: Long, reps: Int)

    @Query("DELETE FROM set_segments WHERE id = :id")
    suspend fun deleteSegment(id: Long)

    @Query("DELETE FROM set_segments WHERE setId = :setId")
    suspend fun deleteSegmentsOf(setId: Long)

    @Query("SELECT * FROM set_segments WHERE setId = :setId ORDER BY position")
    suspend fun getSegments(setId: Long): List<SetSegmentEntity>

    @Query("DELETE FROM set_segments WHERE reps = 0 AND setId IN (SELECT s.id FROM workout_sets s JOIN workout_exercises we ON we.id = s.workoutExerciseId WHERE we.workoutId = :workoutId)")
    suspend fun deleteEmptySegments(workoutId: Long)

    // Superseries
    @Query("UPDATE workout_exercises SET supersetGroup = :group WHERE id IN (:ids)")
    suspend fun setSupersetGroup(ids: List<Long>, group: Int?)

    @Query("SELECT COALESCE(MAX(supersetGroup), 0) FROM workout_exercises WHERE workoutId = :workoutId")
    suspend fun maxSupersetGroup(workoutId: Long): Int

    @Query("SELECT * FROM workout_exercises WHERE workoutId = :workoutId AND supersetGroup = :group")
    suspend fun getSupersetMembers(workoutId: Long, group: Int): List<WorkoutExerciseEntity>

    @Query("SELECT * FROM workout_exercises WHERE id = :id")
    suspend fun getWorkoutExercise(id: Long): WorkoutExerciseEntity?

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
                  COUNT(CASE WHEN s.type NOT IN ('WARMUP', 'APPROACH') THEN s.id END) AS workingSetCount,
                  GROUP_CONCAT(DISTINCT we.muscleGroup) AS muscleGroups
           FROM workouts w
           LEFT JOIN workout_exercises we ON we.workoutId = w.id
           LEFT JOIN workout_sets s ON s.workoutExerciseId = we.id
           WHERE w.finishedAt IS NOT NULL
           GROUP BY w.id ORDER BY w.startedAt DESC"""
    )
    fun observeFinishedSummaries(): Flow<List<WorkoutSummary>>

    /**
     * Volumen de cada entrenamiento terminado en un rango (para los retos): kilos × repeticiones de las
     * series efectivas más las etapas de drop set / rest-pause, igual que el detalle del entrenamiento.
     */
    @Query(
        """SELECT w.startedAt AS startedAt,
                  COALESCE((SELECT SUM(s.weightKg * MAX(s.reps, 0)) FROM workout_sets s
                            JOIN workout_exercises we ON s.workoutExerciseId = we.id
                            WHERE we.workoutId = w.id AND s.type NOT IN ('WARMUP', 'APPROACH')), 0)
                + COALESCE((SELECT SUM(g.weightKg * g.reps) FROM set_segments g
                            JOIN workout_sets s2 ON g.setId = s2.id
                            JOIN workout_exercises we2 ON s2.workoutExerciseId = we2.id
                            WHERE we2.workoutId = w.id), 0) AS volumeKg
           FROM workouts w
           WHERE w.finishedAt IS NOT NULL AND w.startedAt >= :fromMillis AND w.startedAt < :toMillis"""
    )
    suspend fun volumesBetween(fromMillis: Long, toMillis: Long): List<WorkoutVolumeRow>

    /**
     * Series efectivas (marcadas, sin calentamiento ni aproximación, con repeticiones) de ejercicios por
     * repeticiones en entrenamientos terminados desde [fromMillis]. Para los rangos por músculo (1.15.0).
     */
    @Query(
        """SELECT we.muscleGroup AS muscleGroup, we.exerciseName AS exerciseName, e.catalogKey AS catalogKey,
                  e.equipment AS equipment, s.weightKg AS weightKg, s.reps AS reps
           FROM workout_sets s
           JOIN workout_exercises we ON s.workoutExerciseId = we.id
           JOIN workouts w ON we.workoutId = w.id
           LEFT JOIN exercises e ON we.exerciseId = e.id
           WHERE w.finishedAt IS NOT NULL AND w.startedAt >= :fromMillis AND s.isCompleted = 1 AND s.reps > 0
             AND s.type NOT IN ('WARMUP', 'APPROACH') AND we.exerciseType = 'REPS'"""
    )
    suspend fun rankSetsSince(fromMillis: Long): List<RankSetRow>

    /** Mayor peso de series efectivas marcadas de un ejercicio en entrenamientos terminados antes de [beforeMillis] (1.20.0). */
    @Query(
        """SELECT MAX(s.weightKg) FROM workout_sets s
           JOIN workout_exercises we ON s.workoutExerciseId = we.id
           JOIN workouts w ON we.workoutId = w.id
           WHERE we.exerciseId = :exerciseId AND w.finishedAt IS NOT NULL AND w.startedAt < :beforeMillis
             AND s.isCompleted = 1 AND s.reps > 0 AND s.type NOT IN ('WARMUP', 'APPROACH')"""
    )
    suspend fun bestWeightBefore(exerciseId: Long, beforeMillis: Long): Double?

    /**
     * Ejercicios de un entrenamiento cuyo mayor peso superó todo lo anterior (récords de peso del día,
     * 1.20.0). Un ejercicio sin historial previo no cuenta.
     */
    @Query(
        """SELECT COUNT(*) FROM (
               SELECT we.exerciseId AS ex, MAX(s.weightKg) AS best FROM workout_sets s
               JOIN workout_exercises we ON s.workoutExerciseId = we.id
               WHERE we.workoutId = :workoutId AND s.isCompleted = 1 AND s.reps > 0 AND s.weightKg > 0
                 AND s.type NOT IN ('WARMUP', 'APPROACH')
               GROUP BY we.exerciseId) cur
           WHERE cur.best > (
               SELECT MAX(s2.weightKg) FROM workout_sets s2
               JOIN workout_exercises we2 ON s2.workoutExerciseId = we2.id
               JOIN workouts w2 ON we2.workoutId = w2.id
               WHERE we2.exerciseId = cur.ex AND w2.finishedAt IS NOT NULL AND w2.startedAt < :startedAt
                 AND s2.isCompleted = 1 AND s2.reps > 0 AND s2.type NOT IN ('WARMUP', 'APPROACH'))"""
    )
    suspend fun weightRecordCount(workoutId: Long, startedAt: Long): Int

    /** Entrenamientos terminados entre dos instantes (epoch ms, fin exclusivo). */
    @Query(
        """SELECT w.id, w.startedAt, w.finishedAt,
                  COUNT(DISTINCT we.id) AS exerciseCount,
                  COUNT(s.id) AS setCount,
                  COUNT(CASE WHEN s.type NOT IN ('WARMUP', 'APPROACH') THEN s.id END) AS workingSetCount,
                  GROUP_CONCAT(DISTINCT we.muscleGroup) AS muscleGroups
           FROM workouts w
           LEFT JOIN workout_exercises we ON we.workoutId = w.id
           LEFT JOIN workout_sets s ON s.workoutExerciseId = we.id
           WHERE w.finishedAt IS NOT NULL AND w.startedAt >= :fromMillis AND w.startedAt < :toMillis
           GROUP BY w.id ORDER BY w.startedAt DESC"""
    )
    fun observeSummariesBetween(fromMillis: Long, toMillis: Long): Flow<List<WorkoutSummary>>

    /**
     * Historial filtrado con carga progresiva (`limit`). Cada filtro es opcional (null = sin filtro).
     * `nameQuery` busca en los nombres de los ejercicios del entrenamiento.
     */
    @Query(
        """SELECT w.id, w.startedAt, w.finishedAt,
                  COUNT(DISTINCT we.id) AS exerciseCount,
                  COUNT(s.id) AS setCount,
                  COUNT(CASE WHEN s.type NOT IN ('WARMUP', 'APPROACH') THEN s.id END) AS workingSetCount,
                  GROUP_CONCAT(DISTINCT we.muscleGroup) AS muscleGroups
           FROM workouts w
           LEFT JOIN workout_exercises we ON we.workoutId = w.id
           LEFT JOIN workout_sets s ON s.workoutExerciseId = we.id
           WHERE w.finishedAt IS NOT NULL
             AND w.startedAt >= :fromMillis AND w.startedAt < :toMillis
             AND (:group IS NULL OR EXISTS (SELECT 1 FROM workout_exercises g WHERE g.workoutId = w.id AND g.muscleGroup = :group))
             AND (:exerciseId IS NULL OR EXISTS (SELECT 1 FROM workout_exercises e WHERE e.workoutId = w.id AND e.exerciseId = :exerciseId))
             AND (:nameQuery IS NULL OR EXISTS (SELECT 1 FROM workout_exercises n WHERE n.workoutId = w.id AND n.exerciseName LIKE '%' || :nameQuery || '%'))
           GROUP BY w.id ORDER BY w.startedAt DESC LIMIT :limit"""
    )
    fun observeHistory(
        fromMillis: Long,
        toMillis: Long,
        group: MuscleGroup?,
        exerciseId: Long?,
        nameQuery: String?,
        limit: Int,
    ): Flow<List<WorkoutSummary>>

    @Query(
        """SELECT DISTINCT we.exerciseId, we.exerciseName FROM workout_exercises we
           JOIN workouts w ON w.id = we.workoutId WHERE w.finishedAt IS NOT NULL
           GROUP BY we.exerciseId ORDER BY we.exerciseName COLLATE LOCALIZED"""
    )
    fun observeHistoryExercises(): Flow<List<HistoryExerciseOption>>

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

    /** Series hechas de un ejercicio en entrenamientos terminados (gráfica de progreso). */
    @Query(
        """SELECT w.id AS workoutId, w.startedAt, s.weightKg, s.reps, s.type
           FROM workout_sets s
           JOIN workout_exercises we ON we.id = s.workoutExerciseId
           JOIN workouts w ON w.id = we.workoutId
           WHERE we.exerciseId = :exerciseId AND w.finishedAt IS NOT NULL AND s.isCompleted = 1
           ORDER BY w.startedAt, s.position"""
    )
    fun observeExerciseSets(exerciseId: Long): Flow<List<ExerciseSetRow>>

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

    @Query("SELECT COUNT(*) FROM workouts WHERE startedAt >= :fromMillis")
    suspend fun countWorkoutsSince(fromMillis: Long): Int

    @Query("UPDATE workout_exercises SET position = :position WHERE id = :id")
    suspend fun updateExercisePosition(id: Long, position: Int)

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

    @Query("SELECT * FROM body_entries WHERE heightCm IS NOT NULL ORDER BY date DESC, id DESC LIMIT 1")
    fun observeLatestHeight(): Flow<BodyEntryEntity?>
}

@Dao
interface WorkoutPostDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(post: WorkoutPostEntity)

    @Query("SELECT * FROM workout_posts WHERE workoutId = :workoutId")
    fun observe(workoutId: Long): Flow<WorkoutPostEntity?>

    @Query("SELECT * FROM workout_posts WHERE workoutId = :workoutId")
    suspend fun get(workoutId: Long): WorkoutPostEntity?

    @Query("SELECT * FROM workout_posts WHERE remoteId IS NULL AND accountId = :accountId ORDER BY createdAt")
    suspend fun pending(accountId: String): List<WorkoutPostEntity>

    @Query("UPDATE workout_posts SET remoteId = :remoteId WHERE workoutId = :workoutId")
    suspend fun markSent(workoutId: Long, remoteId: String)

    @Query("DELETE FROM workout_posts WHERE workoutId = :workoutId")
    suspend fun delete(workoutId: Long)

    @Query("DELETE FROM workout_posts WHERE remoteId = :remoteId")
    suspend fun deleteByRemoteId(remoteId: String)
}

@Dao
interface PersonalRecordDao {
    @Insert
    suspend fun insert(record: PersonalRecordEntity): Long

    @Update
    suspend fun update(record: PersonalRecordEntity)

    @Delete
    suspend fun delete(record: PersonalRecordEntity)

    @Query("SELECT * FROM personal_records ORDER BY date DESC, id DESC")
    fun observeAll(): Flow<List<PersonalRecordEntity>>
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
    @Query("SELECT * FROM set_segments") suspend fun setSegments(): List<SetSegmentEntity>
    @Query("SELECT * FROM personal_records") suspend fun personalRecords(): List<PersonalRecordEntity>
    @Query("SELECT * FROM workout_posts") suspend fun workoutPosts(): List<WorkoutPostEntity>

    @Insert suspend fun insertExercises(items: List<ExerciseEntity>)
    @Insert suspend fun insertRoutineDayMuscles(items: List<RoutineDayMuscleEntity>)
    @Insert suspend fun insertRoutineExercises(items: List<RoutineExerciseEntity>)
    @Insert suspend fun insertWorkouts(items: List<WorkoutEntity>)
    @Insert suspend fun insertWorkoutExercises(items: List<WorkoutExerciseEntity>)
    @Insert suspend fun insertWorkoutSets(items: List<WorkoutSetEntity>)
    @Insert suspend fun insertBodyEntries(items: List<BodyEntryEntity>)
    @Insert suspend fun insertGoals(items: List<GoalEntity>)
    @Insert suspend fun insertPhotos(items: List<PhotoEntity>)
    @Insert suspend fun insertSetSegments(items: List<SetSegmentEntity>)
    @Insert suspend fun insertPersonalRecords(items: List<PersonalRecordEntity>)
    @Insert suspend fun insertWorkoutPosts(items: List<WorkoutPostEntity>)
}
