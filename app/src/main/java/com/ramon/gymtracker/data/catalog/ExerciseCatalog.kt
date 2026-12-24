package com.ramon.gymtracker.data.catalog

import android.content.Context
import androidx.room.withTransaction
import com.ramon.gymtracker.data.SettingsRepository
import com.ramon.gymtracker.data.db.ExerciseEntity
import com.ramon.gymtracker.data.db.GymDatabase
import com.ramon.gymtracker.data.model.ExerciseType
import com.ramon.gymtracker.data.model.MuscleGroup
import com.ramon.gymtracker.domain.ExerciseNames
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Equipo con que se hace un ejercicio. Se guarda por nombre en exercises.equipment. */
enum class Equipment(val label: String) {
    BARRA("Barra"),
    MANCUERNA("Mancuernas"),
    POLEA("Polea"),
    MAQUINA("Máquina"),
    SMITH("Smith"),
    BARRA_Z("Barra Z"),
    PESO_CORPORAL("Peso corporal"),
    PESA_RUSA("Pesa rusa"),
    OTRO("Otro");

    companion object {
        fun fromNameOrNull(name: String?): Equipment? = entries.firstOrNull { it.name == name }
    }
}

@Serializable
data class CatalogExercise(
    val key: String,
    val name: String,
    val group: String,
    val type: String,
    val equipment: String,
    /** Músculos con los nombres de free-exercise-db (p. ej. "chest", "lats"). */
    val primary: List<String>,
    val secondary: List<String>,
    val steps: List<String>,
    val images: Int,
    /** Nombre con que existía en la biblioteca de la versión 1, para enlazarlo sin duplicar. */
    val legacyName: String? = null,
) {
    val muscleGroup: MuscleGroup get() = MuscleGroup.valueOf(group)
    val exerciseType: ExerciseType get() = ExerciseType.valueOf(type)

    fun imageUri(index: Int): String = "file:///android_asset/exercises/$key/$index.jpg"
}

@Serializable
private data class CatalogFile(val version: Int, val exercises: List<CatalogExercise>)

/** Nombre en español de cada músculo del catálogo. */
val MuscleLabels: Map<String, String> = mapOf(
    "abdominals" to "Abdomen", "abductors" to "Abductores", "adductors" to "Aductores",
    "biceps" to "Bíceps", "calves" to "Pantorrillas", "chest" to "Pecho", "forearms" to "Antebrazos",
    "glutes" to "Glúteos", "hamstrings" to "Femorales", "lats" to "Dorsales", "lower back" to "Lumbar",
    "middle back" to "Espalda media", "neck" to "Cuello", "quadriceps" to "Cuádriceps",
    "shoulders" to "Hombros", "traps" to "Trapecio", "triceps" to "Tríceps",
)

/**
 * Catálogo de ejercicios incluido en la app (assets/catalog/exercises.json y assets/exercises/).
 * Fuente: free-exercise-db (dominio público). Ver tools/catalog/.
 */
class ExerciseCatalog(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true }

    private val file: CatalogFile by lazy {
        context.assets.open("catalog/exercises.json").use { json.decodeFromString(CatalogFile.serializer(), it.readBytes().decodeToString()) }
    }

    val version: Int get() = file.version
    val exercises: List<CatalogExercise> get() = file.exercises
    private val byKey: Map<String, CatalogExercise> by lazy { file.exercises.associateBy { it.key } }

    fun get(key: String?): CatalogExercise? = key?.let { byKey[it] }

    /**
     * Agrega al usuario los ejercicios nuevos del catálogo y enlaza los que ya tenía (por nombre, sin
     * importar acentos ni mayúsculas, o por su nombre anterior `legacyName`). Si había dos con el
     * mismo nombre, une el repetido en el del catálogo. Solo corre cuando sube la versión del
     * catálogo (o tras importar un respaldo).
     */
    suspend fun syncInto(db: GymDatabase, settings: SettingsRepository) = withContext(Dispatchers.IO) {
        if (settings.current().catalogVersion >= version) return@withContext
        val dao = db.exerciseDao()
        db.withTransaction {
            val all = dao.getAll()
            val linked = all.filter { it.catalogKey != null }.associateBy { it.catalogKey!! }
            // Ejercicios activos sin catálogo (de la biblioteca v1 o creados por el usuario).
            val pool = all.filter { it.catalogKey == null && !it.isArchived }.toMutableList()
            for (entry in exercises) {
                val names = listOfNotNull(entry.name, entry.legacyName).map(ExerciseNames::normalize).toSet()
                val matches = pool.filter { ExerciseNames.normalize(it.name) in names }
                pool -= matches.toSet()
                var target = linked[entry.key]
                val rest: List<ExerciseEntity>
                if (target == null) {
                    val pick = matches.firstOrNull { !it.isCustom } ?: matches.firstOrNull()
                    if (pick == null) {
                        dao.insert(
                            ExerciseEntity(
                                name = entry.name,
                                muscleGroup = entry.muscleGroup,
                                type = entry.exerciseType,
                                catalogKey = entry.key,
                                equipment = entry.equipment,
                            )
                        )
                        continue
                    }
                    // Se enlaza el que ya existía: toma nombre, grupo, fotos e instrucciones del catálogo.
                    target = pick.copy(
                        name = entry.name,
                        muscleGroup = entry.muscleGroup,
                        catalogKey = entry.key,
                        equipment = entry.equipment,
                        isCustom = false,
                    )
                    dao.update(target)
                    if (pick.muscleGroup != entry.muscleGroup) dao.addGroupToRoutineDaysOf(target.id, entry.muscleGroup.name)
                    rest = matches - pick
                } else {
                    if (!target.isCustom && target.name != entry.name) dao.update(target.copy(name = entry.name))
                    rest = matches
                }
                rest.forEach { mergeInto(dao, it, target) }
            }
        }
        settings.setCatalogVersion(version)
    }

    /**
     * Une un ejercicio repetido en [target]: su rutina, historial, objetivos y récords pasan a
     * [target] y el repetido se archiva (nunca se borra).
     */
    private suspend fun mergeInto(dao: com.ramon.gymtracker.data.db.ExerciseDao, dup: ExerciseEntity, target: ExerciseEntity) {
        dao.moveRoutineEntries(dup.id, target.id)
        dao.deleteRoutineEntries(dup.id)
        // Si el repetido estaba en un día con otro grupo, ese día también muestra el grupo del bueno.
        dao.addGroupToRoutineDaysOf(target.id, target.muscleGroup.name)
        dao.moveWorkoutEntries(dup.id, target.id)
        dao.moveGoals(dup.id, target.id)
        dao.moveRecords(dup.id, target.id)
        dao.update(dup.copy(isArchived = true))
    }
}
