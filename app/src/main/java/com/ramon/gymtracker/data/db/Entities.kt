package com.ramon.gymtracker.data.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.ramon.gymtracker.data.model.ExerciseType
import com.ramon.gymtracker.data.model.MuscleGroup
import kotlinx.serialization.Serializable

// Las entidades son @Serializable para reutilizarlas directamente en el respaldo JSON.

/** Ejercicio de la biblioteca. Nunca se borra físicamente: se archiva. */
@Serializable
@Entity(tableName = "exercises")
data class ExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val muscleGroup: MuscleGroup,
    val type: ExerciseType = ExerciseType.REPS,
    val isCustom: Boolean = false,
    val isArchived: Boolean = false,
)

/** Grupo muscular asignado a un día de la rutina. dayOfWeek: 1 = lunes … 7 = domingo. */
@Serializable
@Entity(tableName = "routine_day_muscles", primaryKeys = ["dayOfWeek", "muscleGroup"])
data class RoutineDayMuscleEntity(
    val dayOfWeek: Int,
    val muscleGroup: MuscleGroup,
)

/** Ejercicio elegido para un día de la rutina. */
@Serializable
@Entity(
    tableName = "routine_exercises",
    primaryKeys = ["dayOfWeek", "exerciseId"],
    foreignKeys = [ForeignKey(
        entity = ExerciseEntity::class,
        parentColumns = ["id"],
        childColumns = ["exerciseId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("exerciseId")],
)
data class RoutineExerciseEntity(
    val dayOfWeek: Int,
    val exerciseId: Long,
    val position: Int,
)

/** Entrenamiento. finishedAt == null significa "en curso". Fechas en epoch millis. */
@Serializable
@Entity(tableName = "workouts", indices = [Index("finishedAt")])
data class WorkoutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startedAt: Long,
    val finishedAt: Long? = null,
    val routineDayOfWeek: Int? = null,
)

/**
 * Ejercicio realizado en un entrenamiento. Guarda una copia del nombre, grupo y tipo para que
 * cambiar o archivar el ejercicio no altere el historial.
 */
@Serializable
@Entity(
    tableName = "workout_exercises",
    foreignKeys = [ForeignKey(
        entity = WorkoutEntity::class,
        parentColumns = ["id"],
        childColumns = ["workoutId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("workoutId"), Index("exerciseId")],
)
data class WorkoutExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutId: Long,
    val exerciseId: Long,
    val exerciseName: String,
    val muscleGroup: MuscleGroup,
    val exerciseType: ExerciseType,
    val position: Int,
)

/** Serie. Para ejercicios por tiempo, `reps` guarda segundos. */
@Serializable
@Entity(
    tableName = "workout_sets",
    foreignKeys = [ForeignKey(
        entity = WorkoutExerciseEntity::class,
        parentColumns = ["id"],
        childColumns = ["workoutExerciseId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("workoutExerciseId")],
)
data class WorkoutSetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutExerciseId: Long,
    val position: Int,
    val weightKg: Double = 0.0,
    val reps: Int = 0,
    val isCompleted: Boolean = false,
)

/** Registro corporal. Todos los campos de medida son opcionales. date = LocalDate.toEpochDay(). */
@Serializable
@Entity(tableName = "body_entries", indices = [Index("date")])
data class BodyEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: Long,
    val weightKg: Double? = null,
    val bodyFatPercent: Double? = null,
    val chestCm: Double? = null,
    val waistCm: Double? = null,
    val hipCm: Double? = null,
    val armCm: Double? = null,
    val legCm: Double? = null,
)

enum class GoalType { BODY_WEIGHT, EXERCISE, CUSTOM }

/**
 * Objetivo. BODY_WEIGHT y EXERCISE guardan valores en kg y su valor actual se calcula de los
 * registros. CUSTOM usa manualCurrent y una unidad libre.
 */
@Serializable
@Entity(tableName = "goals")
data class GoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: GoalType,
    val title: String,
    val exerciseId: Long? = null,
    val startValue: Double,
    val targetValue: Double,
    val manualCurrent: Double? = null,
    val customUnit: String? = null,
    val createdAt: Long,
)

/** Metadatos de una foto. El archivo vive en filesDir/photos/fileName. */
@Serializable
@Entity(tableName = "photos", indices = [Index("date")])
data class PhotoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileName: String,
    val date: Long,
    val note: String = "",
)

// ---------- Resultados de consultas ----------

data class WorkoutExerciseWithSets(
    @Embedded val exercise: WorkoutExerciseEntity,
    @Relation(parentColumn = "id", entityColumn = "workoutExerciseId")
    val sets: List<WorkoutSetEntity>,
) {
    val sortedSets: List<WorkoutSetEntity> get() = sets.sortedBy { it.position }
}

data class WorkoutWithExercises(
    @Embedded val workout: WorkoutEntity,
    @Relation(entity = WorkoutExerciseEntity::class, parentColumn = "id", entityColumn = "workoutId")
    val exercises: List<WorkoutExerciseWithSets>,
) {
    val sortedExercises: List<WorkoutExerciseWithSets> get() = exercises.sortedBy { it.exercise.position }
}

/** Resumen de un entrenamiento finalizado para listas y estadísticas. */
data class WorkoutSummary(
    val id: Long,
    val startedAt: Long,
    val finishedAt: Long,
    val exerciseCount: Int,
    val setCount: Int,
    val muscleGroups: String?,
) {
    val groups: List<MuscleGroup>
        get() = muscleGroups.orEmpty().split(',').mapNotNull { MuscleGroup.fromNameOrNull(it.trim()) }.distinct()
}

/** Una serie completada con los datos de su ejercicio (para récords y metas). */
data class CompletedSetRow(
    val exerciseId: Long,
    val exerciseName: String,
    val exerciseType: ExerciseType,
    val weightKg: Double,
    val reps: Int,
    val workoutId: Long,
    val startedAt: Long,
)

/** Ejercicio de la rutina con sus datos, para mostrar los días. */
data class RoutineExerciseDetail(
    val dayOfWeek: Int,
    val position: Int,
    @Embedded val exercise: ExerciseEntity,
)
