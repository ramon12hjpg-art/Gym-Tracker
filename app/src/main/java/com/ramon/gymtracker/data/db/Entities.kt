package com.ramon.gymtracker.data.db

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Junction
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.ramon.gymtracker.data.model.ExerciseType
import com.ramon.gymtracker.data.model.MuscleGroup
import kotlinx.serialization.Serializable

// Las entidades son @Serializable para reutilizarlas directamente en el respaldo JSON.

/**
 * Ejercicio de la biblioteca. Nunca se borra físicamente: se archiva.
 * [catalogKey] lo vincula con el catálogo incluido en la app (fotos, músculos, instrucciones);
 * es null en ejercicios personalizados. [equipment] es el nombre de [com.ramon.gymtracker.data.catalog.Equipment].
 */
@Serializable
@Entity(tableName = "exercises")
data class ExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val muscleGroup: MuscleGroup,
    val type: ExerciseType = ExerciseType.REPS,
    val isCustom: Boolean = false,
    val isArchived: Boolean = false,
    val catalogKey: String? = null,
    val equipment: String? = null,
    /**
     * Peso vacío para la calculadora de discos (v4): barra completa o máquina por lado. null usa el
     * valor por defecto del equipo (barra 20 kg, máquina 0).
     */
    val baseWeightKg: Double? = null,
    /** Nota fija del ejercicio (v4), visible cada vez que se hace. */
    @ColumnInfo(defaultValue = "") val note: String = "",
    /** Foto propia del ejercicio en filesDir/photos (v4); solo personalizados. */
    val photoFileName: String? = null,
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
    /** Ejercicios del mismo entrenamiento con el mismo valor forman una superserie. */
    val supersetGroup: Int? = null,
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
    @ColumnInfo(defaultValue = "NORMAL") val type: SetType = SetType.NORMAL,
)

/**
 * Tipo de serie. Se guarda por nombre: nunca renombres ni quites valores.
 * DROP y REST_PAUSE usan [SetSegmentEntity] para sus etapas adicionales.
 */
enum class SetType(val label: String, val short: String) {
    NORMAL("Normal", ""),
    WARMUP("Calentamiento", "C"),
    APPROACH("Aproximación", "A"),
    DROP("Drop set", "D"),
    REST_PAUSE("Rest-pause", "RP"),
    FAILURE("Al fallo", "F"),
    PR("Récord (PR)", "PR");

    /** Las series de calentamiento y aproximación no cuentan como series efectivas. */
    val isWorking: Boolean get() = this != WARMUP && this != APPROACH
}

/**
 * Etapa extra de una serie: cada bajada de peso de un drop set o cada mini serie de un rest-pause.
 * La primera etapa es la propia serie (peso y reps de [WorkoutSetEntity]).
 */
@Serializable
@Entity(
    tableName = "set_segments",
    foreignKeys = [ForeignKey(
        entity = WorkoutSetEntity::class,
        parentColumns = ["id"],
        childColumns = ["setId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("setId")],
)
data class SetSegmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val setId: Long,
    val position: Int,
    val weightKg: Double = 0.0,
    val reps: Int = 0,
)

/** Récord personal registrado a mano. Guarda copia del nombre del ejercicio. date = epochDay. */
@Serializable
@Entity(tableName = "personal_records", indices = [Index("exerciseId"), Index("date")])
data class PersonalRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val exerciseId: Long,
    val exerciseName: String,
    val weightKg: Double,
    val reps: Int,
    val date: Long,
    val note: String = "",
)

/**
 * Entrenamiento que el usuario decidió compartir en el Feed (versión 5 de la base). Sirve como cola de
 * envío y para saber qué entrenamiento ya se compartió. [summaryJson] es una copia del resumen
 * (`domain/WorkoutPosts.kt`) tal como se tomó al compartir. [remoteId] es null mientras no se haya
 * enviado al servidor. [accountId] es la cuenta con la que se compartió: solo se envía con esa sesión.
 * Sin llave foránea a `workouts` para no tocar esa tabla.
 */
@Serializable
@Entity(tableName = "workout_posts")
data class WorkoutPostEntity(
    @PrimaryKey val workoutId: Long,
    val accountId: String,
    val note: String = "",
    val summaryJson: String,
    val createdAt: Long,
    val remoteId: String? = null,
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
    /** Estatura en cm (para el IMC). Agregado en la versión 3 de la base. */
    val heightCm: Double? = null,
    /** Masa libre de grasa y masa muscular, en % del peso. Agregados en la versión 3. */
    val leanMassPercent: Double? = null,
    val muscleMassPercent: Double? = null,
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
    /** Etapas de drop sets y rest-pause de todas las series de este ejercicio. */
    @Relation(
        entity = SetSegmentEntity::class,
        parentColumn = "id",
        entityColumn = "setId",
        associateBy = Junction(WorkoutSetEntity::class, parentColumn = "workoutExerciseId", entityColumn = "id"),
    )
    val segments: List<SetSegmentEntity> = emptyList(),
) {
    val sortedSets: List<WorkoutSetEntity> get() = sets.sortedBy { it.position }

    fun segmentsFor(setId: Long): List<SetSegmentEntity> = segments.filter { it.setId == setId }.sortedBy { it.position }

    /** Hecho: tiene series y todas están marcadas. */
    val isDone: Boolean get() = sets.isNotEmpty() && sets.all { it.isCompleted }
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
    /** Series efectivas: sin calentamiento ni aproximación. Se usa para la intensidad del calendario. */
    val workingSetCount: Int,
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

/** Serie hecha de un ejercicio, con su tipo, para la gráfica de progreso. */
data class ExerciseSetRow(
    val workoutId: Long,
    val startedAt: Long,
    val weightKg: Double,
    val reps: Int,
    val type: SetType,
)

/** Ejercicio que aparece en el historial, para el filtro por ejercicio. */
data class HistoryExerciseOption(val exerciseId: Long, val exerciseName: String)

/** Ejercicio de la rutina con sus datos, para mostrar los días. */
data class RoutineExerciseDetail(
    val dayOfWeek: Int,
    val position: Int,
    @Embedded val exercise: ExerciseEntity,
)

/** Fila de [WorkoutDao.volumesBetween] (no es una tabla). */
data class WorkoutVolumeRow(val startedAt: Long, val volumeKg: Double)

/** Fila de [WorkoutDao.rankSetsSince] (POJO, no es tabla). */
data class RankSetRow(
    val muscleGroup: MuscleGroup,
    val exerciseName: String,
    val catalogKey: String?,
    val equipment: String?,
    val weightKg: Double,
    val reps: Int,
)
