package com.ramon.gymtracker.domain

/**
 * Contenido de una tarjeta para compartir (imagen). Es independiente de cómo se dibuja: la UI la
 * convierte en un bitmap con los colores de la app.
 */
data class ShareCard(
    /** Línea pequeña arriba del título (fecha o tipo de tarjeta), en mayúsculas. */
    val eyebrow: String,
    val title: String,
    /** Número grande opcional (por ejemplo "80 kg × 6" o "12"). */
    val highlight: String? = null,
    /** Datos en fila: valor y etiqueta. */
    val stats: List<ShareStat> = emptyList(),
    /** Renglones de dos columnas (ejercicio y mejor serie). */
    val rows: List<Pair<String, String>> = emptyList(),
    /** Renglones que no cupieron ("y N más"). */
    val moreRows: Int = 0,
    /** Semana L..D para la tarjeta de racha. */
    val week: List<ShareWeekDay>? = null,
    /** Línea final, por ejemplo la racha. */
    val footer: String? = null,
)

data class ShareStat(val value: String, val label: String)

enum class ShareDayState { TRAINED, SCHEDULED, REST }

data class ShareWeekDay(val letter: String, val state: ShareDayState, val isToday: Boolean)

/** Un ejercicio del entrenamiento con su mejor serie ya formateada. */
data class ShareExerciseLine(val name: String, val group: String, val best: String)

object ShareCards {
    const val MAX_ROWS = 6

    fun streakFooter(streak: Int): String? =
        if (streak > 0) countLabel(streak, "día de racha", "días de racha") else null

    fun workout(
        dateLabel: String,
        durationMillis: Long?,
        exercises: List<ShareExerciseLine>,
        workingSets: Int,
        volumeLabel: String?,
        streak: Int,
    ): ShareCard {
        val groups = exercises.map { it.group }.distinct()
        return ShareCard(
            eyebrow = dateLabel.uppercase(SpanishLocale),
            title = groups.take(3).joinToString(" · ").ifBlank { "Entrenamiento" },
            stats = listOfNotNull(
                durationMillis?.let { ShareStat(formatDuration(it), "Duración") },
                ShareStat("${exercises.size}", "Ejercicios"),
                ShareStat("$workingSets", "Series"),
                volumeLabel?.let { ShareStat(it, "Volumen") },
            ),
            rows = exercises.take(MAX_ROWS).map { it.name to it.best },
            moreRows = (exercises.size - MAX_ROWS).coerceAtLeast(0),
            footer = streakFooter(streak),
        )
    }

    fun streak(
        dateLabel: String,
        streak: Int,
        bestStreak: Int,
        daysThisWeek: Int,
        scheduledPerWeek: Int,
        week: List<ShareWeekDay>,
    ): ShareCard = ShareCard(
        eyebrow = dateLabel.uppercase(SpanishLocale),
        title = "Mi racha",
        highlight = countLabel(streak, "día", "días"),
        stats = listOfNotNull(
            ShareStat(countLabel(bestStreak, "día", "días"), "Mejor racha"),
            if (scheduledPerWeek > 0) ShareStat("$daysThisWeek/$scheduledPerWeek", "Esta semana")
            else ShareStat("$daysThisWeek", "Esta semana"),
        ),
        week = week,
        footer = if (streak > 0 && streak >= bestStreak) "Mi mejor racha" else null,
    )

    fun record(
        dateLabel: String,
        exerciseName: String,
        valueLabel: String,
        note: String,
        streak: Int,
    ): ShareCard = ShareCard(
        eyebrow = "RÉCORD PERSONAL · ${dateLabel.uppercase(SpanishLocale)}",
        title = exerciseName,
        highlight = valueLabel,
        rows = if (note.isNotBlank()) listOf(note to "") else emptyList(),
        footer = streakFooter(streak),
    )
}
