package com.ramon.gymtracker.data.catalog

import android.content.Context
import androidx.room.withTransaction
import com.ramon.gymtracker.data.SettingsRepository
import com.ramon.gymtracker.data.db.ExerciseEntity
import com.ramon.gymtracker.data.db.GymDatabase
import com.ramon.gymtracker.data.model.ExerciseType
import com.ramon.gymtracker.data.model.MuscleGroup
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
     * Agrega al usuario los ejercicios nuevos del catálogo y enlaza los que ya tenía, sin duplicar
     * ni cambiar nombres. Solo corre cuando sube la versión del catálogo (o tras importar un respaldo).
     */
    suspend fun syncInto(db: GymDatabase, settings: SettingsRepository) = withContext(Dispatchers.IO) {
        if (settings.current().catalogVersion >= version) return@withContext
        val dao = db.exerciseDao()
        db.withTransaction {
            val existing = dao.getAll()
            val linkedKeys = existing.mapNotNull { it.catalogKey }.toMutableSet()
            val byName = existing.groupBy { it.name.trim().lowercase() }
            for (entry in exercises) {
                if (entry.key in linkedKeys) continue
                val sameName = byName[(entry.legacyName ?: entry.name).trim().lowercase()].orEmpty() +
                    byName[entry.name.trim().lowercase()].orEmpty()
                val libraryMatch = sameName.firstOrNull { !it.isCustom && it.catalogKey == null }
                when {
                    libraryMatch != null -> {
                        dao.update(libraryMatch.copy(catalogKey = entry.key, equipment = entry.equipment))
                        linkedKeys += entry.key
                    }
                    // Ya existe uno personalizado con ese nombre: no se duplica.
                    sameName.isNotEmpty() -> Unit
                    else -> {
                        dao.insert(
                            ExerciseEntity(
                                name = entry.name,
                                muscleGroup = entry.muscleGroup,
                                type = entry.exerciseType,
                                catalogKey = entry.key,
                                equipment = entry.equipment,
                            )
                        )
                        linkedKeys += entry.key
                    }
                }
            }
        }
        settings.setCatalogVersion(version)
    }
}
