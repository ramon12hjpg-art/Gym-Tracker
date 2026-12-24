package com.ramon.gymtracker.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** Cálculos de estadísticas de entrenamiento. Funciones puras para poder probarlas. */
object TrainingStats {

    /**
     * Racha de días entrenados. Los días de descanso de la rutina (no programados) no la rompen,
     * y el día de hoy tampoco mientras no termine. Si no hay rutina, todos los días cuentan como
     * programados.
     */
    fun currentStreak(
        trainedDates: Set<LocalDate>,
        scheduledDays: Set<Int>,
        today: LocalDate,
    ): Int {
        if (trainedDates.isEmpty()) return 0
        val earliest = trainedDates.min()
        val isScheduled = { date: LocalDate -> scheduledDays.isEmpty() || date.dayOfWeek.value in scheduledDays }
        var streak = 0
        var date = today
        while (!date.isBefore(earliest)) {
            when {
                date in trainedDates -> streak++
                date == today -> Unit // hoy aún puede entrenar
                isScheduled(date) -> return streak
            }
            date = date.minusDays(1)
        }
        return streak
    }

    fun startOfWeek(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    /** Próximo día programado a partir de hoy (incluido si todavía no entrenó hoy). */
    fun nextScheduledDate(scheduledDays: Set<Int>, today: LocalDate, trainedToday: Boolean): LocalDate? {
        if (scheduledDays.isEmpty()) return null
        val startOffset = if (trainedToday) 1 else 0
        return (startOffset..7 + startOffset).asSequence()
            .map { today.plusDays(it.toLong()) }
            .firstOrNull { it.dayOfWeek.value in scheduledDays }
    }
}
