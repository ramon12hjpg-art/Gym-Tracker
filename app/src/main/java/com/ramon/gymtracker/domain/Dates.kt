package com.ramon.gymtracker.domain

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

val SpanishLocale: Locale = Locale.forLanguageTag("es-MX")

fun Long.toLocalDate(zone: ZoneId = ZoneId.systemDefault()): LocalDate =
    Instant.ofEpochMilli(this).atZone(zone).toLocalDate()

/** "Lunes", "Martes"… para 1..7 */
fun dayName(dayOfWeek: Int): String =
    DayOfWeek.of(dayOfWeek).getDisplayName(TextStyle.FULL, SpanishLocale).replaceFirstChar { it.titlecase(SpanishLocale) }

/** "L", "M", "M"… para 1..7 */
fun dayInitial(dayOfWeek: Int): String = dayName(dayOfWeek).take(1)

private val longDateFormatter = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM yyyy", SpanishLocale)
private val shortDateFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", SpanishLocale)
private val chartDateFormatter = DateTimeFormatter.ofPattern("d MMM", SpanishLocale)

fun LocalDate.formatLong(): String = format(longDateFormatter).replaceFirstChar { it.titlecase(SpanishLocale) }
fun LocalDate.formatShort(): String = format(shortDateFormatter)
fun LocalDate.formatChart(): String = format(chartDateFormatter)

/** "Hoy", "Ayer", "Hace 3 días" o fecha corta. */
fun LocalDate.relativeLabel(today: LocalDate = LocalDate.now()): String {
    val days = today.toEpochDay() - toEpochDay()
    return when {
        days == 0L -> "Hoy"
        days == 1L -> "Ayer"
        days in 2..6 -> "Hace $days días"
        else -> formatShort()
    }
}
