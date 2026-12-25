package com.ramon.gymtracker.domain

import java.time.LocalDateTime
import java.time.LocalTime

/** Cuándo debe sonar el recordatorio diario. */
object ReminderSchedule {
    /** Próxima vez a la hora [minutesOfDay]: hoy si todavía no pasa, si no mañana. */
    fun next(now: LocalDateTime, minutesOfDay: Int): LocalDateTime {
        val time = LocalTime.of(minutesOfDay / 60, minutesOfDay % 60)
        val today = now.toLocalDate().atTime(time)
        return if (today.isAfter(now)) today else today.plusDays(1)
    }

    /** "18:00" a partir de minutos desde medianoche. */
    fun label(minutesOfDay: Int): String = "%02d:%02d".format(minutesOfDay / 60, minutesOfDay % 60)
}
