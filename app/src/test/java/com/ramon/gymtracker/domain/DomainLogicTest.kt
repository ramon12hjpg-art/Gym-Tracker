package com.ramon.gymtracker.domain

import com.ramon.gymtracker.data.db.CompletedSetRow
import com.ramon.gymtracker.data.model.ExerciseType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TrainingStatsTest {
    // 2026-12-21 es lunes.
    private val monday = LocalDate.of(2026, 12, 21)

    @Test
    fun `racha vacía es cero`() {
        assertEquals(0, TrainingStats.currentStreak(emptySet(), setOf(1, 2, 3), monday))
    }

    @Test
    fun `los días de descanso no rompen la racha`() {
        // Rutina L-M-V; entrenó viernes 18, miércoles 16 y lunes 14. Hoy lunes 21 aún no entrena.
        val trained = setOf(monday.minusDays(3), monday.minusDays(5), monday.minusDays(7))
        assertEquals(3, TrainingStats.currentStreak(trained, setOf(1, 3, 5), monday))
    }

    @Test
    fun `faltar a un día programado rompe la racha`() {
        // Entrenó viernes 18 y lunes 14, pero faltó el miércoles 16.
        val trained = setOf(monday.minusDays(3), monday.minusDays(7))
        assertEquals(1, TrainingStats.currentStreak(trained, setOf(1, 3, 5), monday))
    }

    @Test
    fun `sin rutina cuenta días consecutivos`() {
        val trained = setOf(monday, monday.minusDays(1), monday.minusDays(2), monday.minusDays(4))
        assertEquals(3, TrainingStats.currentStreak(trained, emptySet(), monday))
    }

    @Test
    fun `entrenar en día de descanso suma a la racha`() {
        val sunday = monday.minusDays(1)
        val trained = setOf(sunday, monday.minusDays(3))
        assertEquals(2, TrainingStats.currentStreak(trained, setOf(1, 3, 5), monday))
    }

    @Test
    fun `próximo entrenamiento`() {
        assertEquals(monday, TrainingStats.nextScheduledDate(setOf(1, 3), monday, trainedToday = false))
        assertEquals(monday.plusDays(2), TrainingStats.nextScheduledDate(setOf(1, 3), monday, trainedToday = true))
        assertEquals(monday.plusDays(7), TrainingStats.nextScheduledDate(setOf(1), monday, trainedToday = true))
        assertNull(TrainingStats.nextScheduledDate(emptySet(), monday, trainedToday = false))
    }

    @Test
    fun `inicio de semana es lunes`() {
        assertEquals(monday, TrainingStats.startOfWeek(monday.plusDays(6)))
    }
}

class WeightUnitTest {
    @Test
    fun `conversión ida y vuelta conserva el valor mostrado`() {
        val kg = WeightUnit.LB.toKg(45.0)
        assertEquals("45", WeightUnit.LB.format(kg, withUnit = false))
        assertEquals("20.41", WeightUnit.KG.format(kg, withUnit = false))
    }

    @Test
    fun `formato y parseo`() {
        assertEquals("102.5 kg", WeightUnit.KG.format(102.5))
        assertEquals(12.5, parseDecimal("12,5")!!, 0.0001)
        assertNull(parseDecimal("abc"))
        assertEquals("1:15", formatSeconds(75))
        assertEquals("1 h 5 min", formatDuration(65 * 60_000L))
    }
}

class ActivityCalendarTest {
    @Test
    fun `sin entrenamientos no hay niveles`() {
        assertTrue(ActivityCalendar.levels(emptyMap()).isEmpty())
    }

    @Test
    fun `un entrenamiento enorme no aplana a los demás`() {
        val start = LocalDate.of(2026, 1, 1)
        val days = (0 until 20).associate { start.plusDays(it.toLong()) to 16 } + (start.plusDays(30) to 200)
        val levels = ActivityCalendar.levels(days)
        assertEquals(4, levels[start.plusDays(30)])
        // Los días normales quedan en un nivel medio, no en el más bajo.
        assertTrue(levels[start]!! >= 1)
        assertEquals(levels.size, 21)
    }

    @Test
    fun `pocos días usan umbrales fijos`() {
        val d = LocalDate.of(2026, 3, 1)
        val levels = ActivityCalendar.levels(mapOf(d to 5, d.plusDays(1) to 12, d.plusDays(2) to 20, d.plusDays(3) to 30))
        assertEquals(listOf(1, 2, 3, 4), (0L..3L).map { levels[d.plusDays(it)] })
    }

    @Test
    fun `semanas del año empiezan en lunes y cubren todos los días`() {
        val weeks = ActivityCalendar.weeksOfYear(2026)
        assertEquals(365, weeks.flatten().count { it != null })
        assertEquals(java.time.DayOfWeek.THURSDAY, LocalDate.of(2026, 1, 1).dayOfWeek)
        assertNull(weeks.first()[0]) // lunes 29 dic 2025 queda fuera
        assertEquals(LocalDate.of(2026, 1, 1), weeks.first()[3])
    }

    @Test
    fun `numeración de series ignora calentamiento y aproximación`() {
        val labels = setLabels(
            listOf(
                com.ramon.gymtracker.data.db.SetType.WARMUP,
                com.ramon.gymtracker.data.db.SetType.APPROACH,
                com.ramon.gymtracker.data.db.SetType.NORMAL,
                com.ramon.gymtracker.data.db.SetType.DROP,
                com.ramon.gymtracker.data.db.SetType.FAILURE,
            )
        )
        assertEquals(listOf("C", "A", "1", "2", "3"), labels)
    }
}

class GoalProgressTest {
    @Test
    fun `progreso al bajar de peso`() {
        assertEquals(0.5f, progressFraction(start = 90.0, current = 85.0, target = 80.0), 0.001f)
    }

    @Test
    fun `progreso al subir y límites`() {
        assertEquals(0.25f, progressFraction(start = 60.0, current = 65.0, target = 80.0), 0.001f)
        assertEquals(1f, progressFraction(start = 60.0, current = 90.0, target = 80.0), 0.001f)
        assertEquals(0f, progressFraction(start = 60.0, current = 50.0, target = 80.0), 0.001f)
    }
}

class BestStreakTest {
    private val monday = LocalDate.of(2026, 12, 21)

    @Test
    fun `la mejor racha recuerda la más larga aunque se haya roto`() {
        // Rutina diaria: 3 días seguidos (1-3 dic), falta el 4, luego 2 días (5-6 dic).
        val d = LocalDate.of(2026, 12, 1)
        val trained = setOf(d, d.plusDays(1), d.plusDays(2), d.plusDays(4), d.plusDays(5))
        assertEquals(3, TrainingStats.bestStreak(trained, emptySet(), d.plusDays(5)))
    }

    @Test
    fun `los días de descanso no cortan la mejor racha`() {
        // Rutina L-M-V; entrenó lunes 14, miércoles 16, viernes 18 y lunes 21.
        val trained = setOf(monday.minusDays(7), monday.minusDays(5), monday.minusDays(3), monday)
        assertEquals(4, TrainingStats.bestStreak(trained, setOf(1, 3, 5), monday))
    }
}

class BodyCompositionTest {
    @Test
    fun `imc con peso y estatura`() {
        assertEquals(21.8, BodyComposition.bmi(63.0, 170.0)!!, 0.05)
        assertNull(BodyComposition.bmi(63.0, null))
        assertEquals("Normal", BodyComposition.bmiCategory(21.8))
        assertEquals("Sobrepeso", BodyComposition.bmiCategory(27.0))
    }

    @Test
    fun `conversión entre kg y porcentaje`() {
        assertEquals(12.6, BodyComposition.kgFromPercent(20.0, 63.0), 0.001)
        assertEquals(20.0, BodyComposition.percentFromKg(12.6, 63.0)!!, 0.001)
        assertEquals(80.0, BodyComposition.complement(20.0)!!, 0.001)
    }
}

class ExerciseNamesTest {
    @Test
    fun `nombres iguales sin importar acentos, mayúsculas ni espacios`() {
        assertTrue(ExerciseNames.same("Press inclinado en máquina", "press  inclinado en maquina "))
        assertTrue(ExerciseNames.same("Jalón al pecho", "JALON AL PECHO"))
        assertTrue(!ExerciseNames.same("Sentadilla", "Sentadilla hack"))
    }
}
