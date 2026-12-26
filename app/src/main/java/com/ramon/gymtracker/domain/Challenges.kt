package com.ramon.gymtracker.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.random.Random

/** Qué cuenta en un reto. [key] es el valor guardado en el servidor. */
enum class ChallengeMetric(val key: String, val label: String) {
    DAYS("dias", "Días entrenados"),
    VOLUME("volumen", "Volumen");

    companion object {
        fun fromKey(key: String?) = entries.firstOrNull { it.key == key }
    }
}

enum class ChallengeStatus { UPCOMING, ACTIVE, FINISHED }

/** Entrenamiento terminado con su volumen, lo mínimo para calcular el avance de un reto. */
data class WorkoutVolumePoint(val startedAt: Long, val volumeKg: Double)

/** Fechas sugeridas al crear un reto (sin calendario: cubren los casos comunes). */
enum class ChallengePeriod(val label: String) { THIS_MONTH("Este mes"), NEXT_MONTH("Próximo mes"), FOUR_WEEKS("4 semanas desde hoy") }

object Challenges {
    const val TITLE_MIN = 3
    const val TITLE_MAX = 60
    const val CODE_LENGTH = 6
    /** Sin 0/O ni 1/I para que el código se pueda dictar sin confusiones. */
    private const val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    fun newCode(random: Random = Random.Default): String =
        (1..CODE_LENGTH).map { CODE_ALPHABET[random.nextInt(CODE_ALPHABET.length)] }.joinToString("")

    /** Lo que escribe la persona: mayúsculas, solo letras y números, 6 caracteres. */
    fun normalizeCode(input: String): String =
        input.uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }.take(CODE_LENGTH)

    fun titleError(title: String): String? = when (title.trim().length) {
        in 0 until TITLE_MIN -> "Escribe al menos $TITLE_MIN letras"
        in TITLE_MIN..TITLE_MAX -> null
        else -> "Máximo $TITLE_MAX caracteres"
    }

    fun dates(period: ChallengePeriod, today: LocalDate): Pair<LocalDate, LocalDate> = when (period) {
        ChallengePeriod.THIS_MONTH -> today.withDayOfMonth(1) to today.with(TemporalAdjusters.lastDayOfMonth())
        ChallengePeriod.NEXT_MONTH -> today.plusMonths(1).withDayOfMonth(1).let { it to it.with(TemporalAdjusters.lastDayOfMonth()) }
        ChallengePeriod.FOUR_WEEKS -> today to today.plusDays(27)
    }

    fun status(starts: LocalDate, ends: LocalDate, today: LocalDate): ChallengeStatus = when {
        today.isBefore(starts) -> ChallengeStatus.UPCOMING
        today.isAfter(ends) -> ChallengeStatus.FINISHED
        else -> ChallengeStatus.ACTIVE
    }

    /** Días que quedan, contando hoy (0 si ya terminó). */
    fun daysLeft(ends: LocalDate, today: LocalDate): Int =
        (ChronoUnit.DAYS.between(today, ends) + 1).toInt().coerceAtLeast(0)

    /** Inicio y fin (exclusivo) del reto en epoch millis, en la zona del teléfono. */
    fun range(starts: LocalDate, ends: LocalDate, zone: ZoneId): Pair<Long, Long> =
        starts.atStartOfDay(zone).toInstant().toEpochMilli() to ends.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

    /**
     * Avance de un reto: días distintos con entrenamiento o kilos totales, solo con lo que cae dentro
     * de las fechas. Es lo único que se sube al servidor.
     */
    fun progress(metric: ChallengeMetric, workouts: List<WorkoutVolumePoint>, starts: LocalDate, ends: LocalDate, zone: ZoneId): Double {
        val inRange = workouts.filter {
            val day = Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate()
            !day.isBefore(starts) && !day.isAfter(ends)
        }
        return when (metric) {
            ChallengeMetric.DAYS -> inRange.map { Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate() }.distinct().size.toDouble()
            ChallengeMetric.VOLUME -> inRange.sumOf { it.volumeKg }.let { kotlin.math.round(it) }
        }
    }

    /** "12 de diciembre" o "12 dic – 5 ene". */
    fun periodLabel(starts: LocalDate, ends: LocalDate): String {
        val short = java.time.format.DateTimeFormatter.ofPattern("d MMM", SpanishLocale)
        return "${starts.format(short)} – ${ends.format(short)}".replace(".", "")
    }
}
