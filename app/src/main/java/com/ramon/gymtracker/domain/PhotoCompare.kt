package com.ramon.gymtracker.domain

import java.time.LocalDate
import kotlin.math.abs

/** Lógica de la comparación de dos fotos de progreso. Los días son `LocalDate.toEpochDay()`. */
object PhotoCompare {
    /** Días de margen para asociar un peso registrado a la fecha de una foto. */
    const val WEIGHT_WINDOW_DAYS = 7L

    /** Ordena dos fotos por fecha: la primera es "antes". */
    fun <T> ordered(a: T, b: T, dayOf: (T) -> Long): Pair<T, T> = if (dayOf(a) <= dayOf(b)) a to b else b to a

    /**
     * Peso registrado más cercano a [epochDay] (a lo más [WEIGHT_WINDOW_DAYS] de diferencia); si hay
     * empate, el anterior a la foto. [entries] son pares (día, kg).
     */
    fun weightNear(entries: List<Pair<Long, Double>>, epochDay: Long): Double? =
        entries
            .filter { abs(it.first - epochDay) <= WEIGHT_WINDOW_DAYS }
            .minWithOrNull(compareBy<Pair<Long, Double>>({ abs(it.first - epochDay) }, { if (it.first <= epochDay) 0 else 1 }))
            ?.second

    /**
     * Día de una fecha EXIF ("2026:12:24 18:30:05"). null si no se entiende o si es posterior a
     * [today] (reloj de la cámara mal puesto): en ese caso se usa la fecha de hoy.
     */
    fun exifDay(value: String?, today: LocalDate): Long? {
        val m = value?.trim()?.let { Regex("""^(\d{4})[:\-](\d{2})[:\-](\d{2})""").find(it) } ?: return null
        val date = runCatching {
            LocalDate.of(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
        }.getOrNull() ?: return null
        if (date.isAfter(today) || date.year < 2000) return null
        return date.toEpochDay()
    }

    /** "Mismo día", "1 día", "45 días", "120 días (4 meses)". */
    fun daysLabel(fromDay: Long, toDay: Long): String {
        val days = abs(toDay - fromDay)
        return when {
            days == 0L -> "Mismo día"
            days == 1L -> "1 día"
            days < 60 -> "$days días"
            else -> "$days días (${days / 30} meses)"
        }
    }
}
