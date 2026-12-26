package com.ramon.gymtracker.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Ejercicio dentro de un entrenamiento compartido: nombre, grupo y su mejor serie. El peso va en kg
 * para que cada persona lo vea en su propia unidad.
 */
@Serializable
data class PostExercise(
    val name: String,
    val group: String,
    val bestKg: Double = 0.0,
    val bestReps: Int = 0,
    val isTime: Boolean = false,
)

/**
 * Resumen de un entrenamiento compartido en el Feed (etapa 4, parte 2). Es el mismo contenido que
 * la tarjeta de compartir: grupos, duración, series, volumen y la mejor serie de cada ejercicio.
 * Nunca incluye fotos, medidas ni las demás series.
 */
@Serializable
data class WorkoutPostSummary(
    val v: Int = 1,
    /** Inicio del entrenamiento (epoch millis). */
    val startedAt: Long,
    val durationMinutes: Int? = null,
    val groups: List<String> = emptyList(),
    val exercises: List<PostExercise> = emptyList(),
    /** Total de ejercicios; puede ser mayor que [exercises] si se recortó la lista. */
    val exerciseCount: Int = 0,
    val workingSets: Int = 0,
    val volumeKg: Double = 0.0,
)

/** Serie de un ejercicio, lo mínimo para armar el resumen. */
data class PostSetInput(val weightKg: Double, val reps: Int, val isWorking: Boolean)

data class PostExerciseInput(
    val name: String,
    val group: String,
    val isTime: Boolean,
    val sets: List<PostSetInput>,
    /** Kilos × repeticiones de las etapas de drop set / rest-pause (cuentan para el volumen). */
    val segmentsVolumeKg: Double = 0.0,
)

object WorkoutPosts {
    const val NOTE_MAX = 280
    const val MAX_EXERCISES = 15

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun encode(summary: WorkoutPostSummary): String = json.encodeToString(WorkoutPostSummary.serializer(), summary)

    fun decode(text: String): WorkoutPostSummary? =
        runCatching { json.decodeFromString(WorkoutPostSummary.serializer(), text) }.getOrNull()

    /** Mismas cuentas que el detalle del entrenamiento y su tarjeta de compartir. */
    fun build(startedAt: Long, finishedAt: Long?, exercises: List<PostExerciseInput>): WorkoutPostSummary {
        val working = exercises.flatMap { e -> e.sets.filter { it.isWorking } }
        val volume = working.sumOf { it.weightKg * it.reps.coerceAtLeast(0) } + exercises.sumOf { it.segmentsVolumeKg }
        return WorkoutPostSummary(
            startedAt = startedAt,
            durationMinutes = finishedAt?.let { ((it - startedAt) / 60_000).toInt().coerceAtLeast(0) },
            groups = exercises.map { it.group }.distinct(),
            exercises = exercises.take(MAX_EXERCISES).map { e ->
                val best = e.sets.filter { it.isWorking && (it.reps > 0 || it.weightKg > 0) }
                    .maxWithOrNull(compareBy({ it.weightKg }, { it.reps }))
                PostExercise(e.name, e.group, best?.weightKg ?: 0.0, best?.reps ?: 0, e.isTime)
            },
            exerciseCount = exercises.size,
            workingSets = working.size,
            volumeKg = volume,
        )
    }

    fun title(summary: WorkoutPostSummary): String =
        summary.groups.take(3).joinToString(" · ").ifBlank { "Entrenamiento" }

    fun cleanNote(note: String): String = note.trim().take(NOTE_MAX)
}
