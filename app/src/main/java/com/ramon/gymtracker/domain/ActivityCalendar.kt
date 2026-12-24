package com.ramon.gymtracker.domain

import com.ramon.gymtracker.data.db.SetType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** Lógica del calendario anual de actividad (estilo GitHub). */
object ActivityCalendar {

    /** Niveles de intensidad: 0 = sin entrenar, 1..4 = de menos a más series efectivas. */
    const val MAX_LEVEL = 4

    /**
     * Calcula el nivel de cada día según sus series efectivas, por cuartiles de los días entrenados
     * del periodo. Así un entrenamiento muy largo queda en el nivel 4 sin aplanar a los demás.
     * Con pocos días entrenados se usan umbrales fijos razonables.
     */
    fun levels(setsPerDay: Map<LocalDate, Int>): Map<LocalDate, Int> {
        val values = setsPerDay.values.filter { it > 0 }.sorted()
        if (values.isEmpty()) return emptyMap()
        val thresholds = if (values.size < 8) {
            listOf(8, 15, 22)
        } else {
            listOf(quantile(values, 0.25), quantile(values, 0.5), quantile(values, 0.75))
        }
        return setsPerDay.filterValues { it > 0 }.mapValues { (_, sets) ->
            when {
                sets <= thresholds[0] -> 1
                sets <= thresholds[1] -> 2
                sets <= thresholds[2] -> 3
                else -> 4
            }
        }
    }

    private fun quantile(sorted: List<Int>, q: Double): Int = sorted[((sorted.size - 1) * q).toInt()]

    /**
     * Semanas (columnas) que cubren el año: cada una empieza en lunes. Los días fuera del año
     * quedan como null para dibujar el hueco.
     */
    fun weeksOfYear(year: Int): List<List<LocalDate?>> {
        val first = LocalDate.of(year, 1, 1)
        val last = LocalDate.of(year, 12, 31)
        var monday = first.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weeks = mutableListOf<List<LocalDate?>>()
        while (!monday.isAfter(last)) {
            weeks += (0L..6L).map { offset -> monday.plusDays(offset).takeIf { it.year == year } }
            monday = monday.plusWeeks(1)
        }
        return weeks
    }
}

/**
 * Etiqueta de cada serie en el registro: las efectivas se numeran 1, 2, 3…; el calentamiento y la
 * aproximación muestran su letra y no consumen número.
 */
fun setLabels(types: List<SetType>): List<String> {
    var number = 0
    return types.map { type ->
        if (type.isWorking) {
            number++
            number.toString()
        } else {
            type.short
        }
    }
}
