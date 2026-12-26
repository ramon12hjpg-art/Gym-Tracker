package com.ramon.gymtracker.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.abs

/** Objetivo de una rutina o de la persona. [key] es el valor que guarda el servidor. */
enum class TrainingGoal(val key: String, val label: String) {
    MUSCLE("musculo", "Ganar músculo"),
    FAT_LOSS("grasa", "Perder grasa"),
    STRENGTH("fuerza", "Ganar fuerza"),
    HEALTH("salud", "Salud y constancia");

    companion object {
        fun fromKey(key: String?) = entries.firstOrNull { it.key == key }
    }
}

enum class TrainingLevel(val key: String, val label: String) {
    BEGINNER("principiante", "Principiante"),
    INTERMEDIATE("intermedio", "Intermedio"),
    ADVANCED("avanzado", "Avanzado");

    companion object {
        fun fromKey(key: String?) = entries.firstOrNull { it.key == key }
    }
}

/** Solo se usa para ordenar recomendaciones (más pierna y glúteo, o más torso). Nunca se sube. */
enum class Sex(val key: String, val label: String) {
    FEMALE("mujer", "Mujer"),
    MALE("hombre", "Hombre"),
    UNSPECIFIED("ninguno", "Prefiero no decir");

    companion object {
        fun fromKey(key: String?) = entries.firstOrNull { it.key == key }
    }
}

/** Respuestas del cuestionario de recomendaciones. Se guardan solo en el teléfono. */
data class TrainingProfile(val goal: TrainingGoal, val level: TrainingLevel, val days: Int, val sex: Sex)

/** Rutina incluida en la app (`assets/social/rutinas_base.json`). */
@Serializable
data class BaseRoutine(
    val id: String,
    val title: String,
    val description: String,
    val goal: String,
    val level: String,
    /** "general", "pierna_gluteo" o "torso". */
    val emphasis: String = "general",
    val days: Int,
    val routine: SharedRoutine,
)

@Serializable
private data class BaseRoutineFile(val version: Int = 1, val routines: List<BaseRoutine>)

object Recommendations {
    private val json = Json { ignoreUnknownKeys = true }

    fun parseBaseRoutines(text: String): List<BaseRoutine> =
        runCatching { json.decodeFromString(BaseRoutineFile.serializer(), text).routines }.getOrDefault(emptyList())

    /**
     * Qué tan bien queda una rutina para la persona (más alto = mejor):
     * objetivo (+6), nivel (+4 igual, +1 vecino, -4 si es dos niveles arriba), días por semana
     * (-2 por cada día de diferencia) y énfasis según el sexo (+2). Así el sexo solo desempata.
     */
    fun score(profile: TrainingProfile, goal: String, level: String, days: Int, emphasis: String = "general"): Int {
        var score = 0
        if (TrainingGoal.fromKey(goal) == profile.goal) score += 6
        val routineLevel = TrainingLevel.fromKey(level)
        if (routineLevel != null) {
            val diff = routineLevel.ordinal - profile.level.ordinal
            score += when {
                diff == 0 -> 4
                abs(diff) == 1 -> 1
                diff >= 2 -> -4
                else -> 0
            }
        }
        score -= 2 * abs(days - profile.days)
        val preferred = when (profile.sex) {
            Sex.FEMALE -> "pierna_gluteo"
            Sex.MALE -> "torso"
            Sex.UNSPECIFIED -> null
        }
        if (preferred != null && emphasis == preferred) score += 2
        return score
    }

    fun rankBase(profile: TrainingProfile, routines: List<BaseRoutine>): List<BaseRoutine> =
        routines.sortedByDescending { score(profile, it.goal, it.level, it.days, it.emphasis) }

    /** Días con algún grupo o ejercicio: lo que se publica como "días por semana". */
    fun trainingDays(routine: SharedRoutine): Int =
        routine.days.count { it.groups.isNotEmpty() || it.exercises.isNotEmpty() }.coerceIn(1, 7)
}

/** Reglas de lo que se publica, iguales a las del servidor (`1766800000_seguir_y_rutinas.js`). */
object SocialRules {
    const val TITLE_MIN = 3
    const val TITLE_MAX = 60
    const val DESCRIPTION_MAX = 500
    const val COMMENT_MAX = 500
    const val POST_TEXT_MAX = 500
    const val BIO_MAX = 150

    fun titleError(title: String): String? = when {
        title.trim().length < TITLE_MIN -> "Mínimo $TITLE_MIN caracteres"
        title.trim().length > TITLE_MAX -> "Máximo $TITLE_MAX caracteres"
        else -> null
    }

    /** Texto seguro para un filtro de PocketBase entre comillas simples. */
    fun filterText(query: String): String =
        query.trim().take(30).filter { it.isLetterOrDigit() || it == '_' || it == '.' || it == ' ' }
}
