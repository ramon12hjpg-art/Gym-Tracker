package com.ramon.gymtracker.domain

import com.ramon.gymtracker.data.DayPlan
import com.ramon.gymtracker.data.db.ExerciseEntity
import com.ramon.gymtracker.data.model.ExerciseType
import com.ramon.gymtracker.data.model.MuscleGroup
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Rutina en formato de archivo para compartir con amigos. Guarda nombres y claves del catálogo
 * (no ids locales), así cada teléfono la enlaza con sus propios ejercicios.
 * Los grupos y tipos van como texto para tolerar valores que esta versión no conozca.
 */
@Serializable
data class SharedRoutine(
    val format: String = RoutineShare.FORMAT,
    val version: Int = RoutineShare.VERSION,
    val author: String? = null,
    val days: List<SharedDay>,
)

@Serializable
data class SharedDay(val day: Int, val groups: List<String>, val exercises: List<SharedExercise> = emptyList())

@Serializable
data class SharedExercise(val name: String, val group: String, val type: String = "REPS", val key: String? = null)

/** Cómo quedará un ejercicio importado: uno que ya existe o uno nuevo personalizado. */
sealed interface ImportedExercise {
    val group: MuscleGroup
    data class Existing(val exercise: ExerciseEntity) : ImportedExercise {
        override val group get() = exercise.muscleGroup
    }
    data class New(val name: String, override val group: MuscleGroup, val type: ExerciseType) : ImportedExercise
}

data class ImportedDay(val day: Int, val groups: Set<MuscleGroup>, val exercises: List<ImportedExercise>)

data class RoutineImportPlan(val author: String?, val days: List<ImportedDay>) {
    val trainingDays: Int get() = days.count { it.groups.isNotEmpty() }
    val exerciseCount: Int get() = days.sumOf { it.exercises.size }
    val newExercises: List<ImportedExercise.New>
        get() = days.flatMap { it.exercises }.filterIsInstance<ImportedExercise.New>()
            .distinctBy { ExerciseNames.normalize(it.name) }
    /** Ejercicios archivados que se vuelven a mostrar porque la rutina los usa. */
    val restored: List<ExerciseEntity>
        get() = days.flatMap { it.exercises }.filterIsInstance<ImportedExercise.Existing>()
            .map { it.exercise }.filter { it.isArchived }.distinctBy { it.id }
}

object RoutineShare {
    const val FORMAT = "gymtracker-rutina"
    const val VERSION = 1
    const val MIME = "application/json"

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }

    fun fromWeek(week: List<DayPlan>, author: String?): SharedRoutine = SharedRoutine(
        author = author?.takeIf { it.isNotBlank() },
        days = week.sortedBy { it.dayOfWeek }.map { plan ->
            SharedDay(
                day = plan.dayOfWeek,
                groups = plan.groups.map { it.name },
                exercises = plan.exercises.map { SharedExercise(it.name, it.muscleGroup.name, it.type.name, it.catalogKey) },
            )
        },
    )

    fun encode(routine: SharedRoutine): String = json.encodeToString(SharedRoutine.serializer(), routine)

    /** Lee un archivo de rutina; devuelve null si no es una rutina de Gym Tracker válida. */
    fun decode(text: String): SharedRoutine? {
        val routine = runCatching { json.decodeFromString(SharedRoutine.serializer(), text) }.getOrNull() ?: return null
        if (routine.format != FORMAT || routine.days.none { it.day in 1..7 }) return null
        return routine
    }

    /**
     * Enlaza cada ejercicio con la biblioteca: primero por clave del catálogo, luego por nombre
     * (sin acentos ni mayúsculas). Prefiere los activos; si solo hay uno archivado, lo reutiliza.
     * Si no hay ninguno, se creará como personalizado. Los grupos desconocidos se ignoran.
     */
    fun plan(routine: SharedRoutine, library: List<ExerciseEntity>): RoutineImportPlan {
        val ordered = library.sortedBy { it.isArchived } // activos primero
        val byKey = ordered.filter { it.catalogKey != null }.groupBy { it.catalogKey }
        val byName = ordered.groupBy { ExerciseNames.normalize(it.name) }
        val days = (1..7).map { day ->
            val shared = routine.days.firstOrNull { it.day == day }
            val groups = shared?.groups.orEmpty().mapNotNull { g -> MuscleGroup.entries.firstOrNull { it.name == g } }.toMutableSet()
            val seen = mutableSetOf<String>()
            val exercises = shared?.exercises.orEmpty().mapNotNull { ex ->
                val group = MuscleGroup.entries.firstOrNull { it.name == ex.group } ?: return@mapNotNull null
                val name = ex.name.trim().ifBlank { return@mapNotNull null }
                if (!seen.add(ExerciseNames.normalize(name))) return@mapNotNull null
                val match = ex.key?.let { byKey[it]?.firstOrNull() } ?: byName[ExerciseNames.normalize(name)]?.firstOrNull()
                match?.let { ImportedExercise.Existing(it) }
                    ?: ImportedExercise.New(name, group, ExerciseType.entries.firstOrNull { it.name == ex.type } ?: ExerciseType.REPS)
            }
            // La rutina solo muestra ejercicios de los grupos del día.
            exercises.forEach { groups += it.group }
            ImportedDay(day, groups, exercises)
        }
        return RoutineImportPlan(routine.author, days)
    }
}
