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

class PersonalRecordsTest {
    private fun row(exercise: Long, workout: Long, kg: Double, reps: Int, type: ExerciseType = ExerciseType.REPS) =
        CompletedSetRow(exercise, "Ejercicio $exercise", type, kg, reps, workout, startedAt = workout)

    @Test
    fun `1RM de Epley`() {
        assertEquals(100.0, PersonalRecords.estimatedOneRepMax(100.0, 1), 0.001)
        assertEquals(120.0, PersonalRecords.estimatedOneRepMax(100.0, 6), 0.001)
    }

    @Test
    fun `calcula mejores marcas`() {
        val record = PersonalRecords.computeRecords(listOf(row(1, 1, 50.0, 8), row(1, 2, 60.0, 3), row(1, 2, 60.0, 5))).single()
        assertEquals(60.0, record.maxWeightKg, 0.001)
        assertEquals(5, record.repsAtMaxWeight)
        assertEquals(8, record.maxReps)
    }

    @Test
    fun `primera vez no es récord`() {
        assertTrue(PersonalRecords.detectNewRecords(1, listOf(row(1, 1, 100.0, 5))).isEmpty())
    }

    @Test
    fun `detecta récord de peso`() {
        val records = PersonalRecords.detectNewRecords(2, listOf(row(1, 1, 50.0, 8), row(1, 2, 55.0, 6)))
        assertEquals(NewRecord.Weight("Ejercicio 1", 55.0, 6), records.single())
    }

    @Test
    fun `detecta más repeticiones con el mismo peso`() {
        val records = PersonalRecords.detectNewRecords(2, listOf(row(1, 1, 50.0, 8), row(1, 2, 50.0, 10)))
        assertEquals(NewRecord.RepsAtWeight("Ejercicio 1", 50.0, 10), records.single())
    }

    @Test
    fun `igualar no es récord`() {
        assertTrue(PersonalRecords.detectNewRecords(2, listOf(row(1, 1, 50.0, 8), row(1, 2, 50.0, 8))).isEmpty())
    }

    @Test
    fun `récord de duración`() {
        val rows = listOf(row(1, 1, 0.0, 60, ExerciseType.TIME), row(1, 2, 0.0, 90, ExerciseType.TIME))
        assertEquals(NewRecord.Duration("Ejercicio 1", 90), PersonalRecords.detectNewRecords(2, rows).single())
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
