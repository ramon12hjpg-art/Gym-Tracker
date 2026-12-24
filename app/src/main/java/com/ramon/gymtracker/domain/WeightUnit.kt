package com.ramon.gymtracker.domain

import java.math.BigDecimal
import java.math.RoundingMode

/** Unidad de visualización. Los datos siempre se guardan en kg. */
enum class WeightUnit(val label: String) {
    KG("kg"), LB("lb");

    fun fromKg(kg: Double): Double = if (this == KG) kg else kg * LB_PER_KG
    fun toKg(value: Double): Double = if (this == KG) value else value / LB_PER_KG

    /** "45", "20.4", "102.5 kg" … */
    fun format(kg: Double, withUnit: Boolean = true): String {
        val number = formatNumber(fromKg(kg))
        return if (withUnit) "$number $label" else number
    }

    companion object {
        const val LB_PER_KG = 2.2046226218
    }
}

/** Formatea con hasta 2 decimales, sin ceros sobrantes. */
fun formatNumber(value: Double, maxDecimals: Int = 2): String =
    BigDecimal(value).setScale(maxDecimals, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

/** Acepta coma o punto como separador decimal. */
fun parseDecimal(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()

/** 75 s -> "1:15" */
fun formatSeconds(totalSeconds: Int): String {
    val m = totalSeconds / 60
    val s = totalSeconds % 60
    return if (m > 0) "%d:%02d".format(m, s) else "$s s"
}

/** "1 serie", "3 series" */
fun countLabel(count: Int, singular: String, plural: String): String = "$count ${if (count == 1) singular else plural}"

fun formatDuration(millis: Long): String {
    val totalMinutes = millis / 60_000
    val h = totalMinutes / 60
    val m = totalMinutes % 60
    return if (h > 0) "${h} h ${m} min" else "$m min"
}
