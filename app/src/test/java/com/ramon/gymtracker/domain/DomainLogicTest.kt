package com.ramon.gymtracker.domain

import com.ramon.gymtracker.data.DayPlan
import com.ramon.gymtracker.data.db.CompletedSetRow
import com.ramon.gymtracker.data.db.ExerciseEntity
import com.ramon.gymtracker.data.db.ExerciseSetRow
import com.ramon.gymtracker.data.db.SetType
import com.ramon.gymtracker.data.model.MuscleGroup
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

class RoutineShareTest {
    private fun ex(id: Long, name: String, group: MuscleGroup, key: String? = null, archived: Boolean = false) =
        ExerciseEntity(id = id, name = name, muscleGroup = group, catalogKey = key, isArchived = archived)

    private val library = listOf(
        ex(1, "Press de banca", MuscleGroup.PECHO, key = "Barbell_Bench_Press"),
        ex(2, "Sentadilla", MuscleGroup.CUADRICEPS),
        ex(3, "Curl martillo", MuscleGroup.BICEPS, archived = true),
    )

    private val week = (1..7).map { day ->
        when (day) {
            1 -> DayPlan(1, listOf(MuscleGroup.PECHO), listOf(library[0]))
            3 -> DayPlan(3, listOf(MuscleGroup.CUADRICEPS), listOf(library[1]))
            else -> DayPlan(day, emptyList(), emptyList())
        }
    }

    @Test
    fun `una rutina exportada se vuelve a leer igual`() {
        val text = RoutineShare.encode(RoutineShare.fromWeek(week, "Ramón"))
        val back = RoutineShare.decode(text)!!
        assertEquals("Ramón", back.author)
        assertEquals(listOf("PECHO"), back.days.first { it.day == 1 }.groups)
        assertEquals("Barbell_Bench_Press", back.days.first { it.day == 1 }.exercises.single().key)
    }

    @Test
    fun `un archivo que no es rutina se rechaza`() {
        assertNull(RoutineShare.decode("{\"hola\": 1}"))
        assertNull(RoutineShare.decode("no es json"))
        assertNull(RoutineShare.decode(""))
    }

    @Test
    fun `enlaza por clave, por nombre y crea los que faltan`() {
        val shared = SharedRoutine(days = listOf(
            SharedDay(1, listOf("PECHO"), listOf(
                SharedExercise("Bench press", "PECHO", key = "Barbell_Bench_Press"), // otra traducción, misma clave
                SharedExercise("SENTADILLA", "CUADRICEPS"),                               // por nombre; agrega el grupo
                SharedExercise("Curl martillo", "BICEPS"),                            // archivado: se reutiliza
                SharedExercise("Remo pendlay", "ESPALDA"),                            // no existe: nuevo
                SharedExercise("Remo Pendlay", "ESPALDA"),                            // repetido: se ignora
                SharedExercise("Raro", "GRUPO_DESCONOCIDO"),                          // grupo desconocido: se ignora
            )),
            SharedDay(9, listOf("PECHO")),                                            // día inválido: se ignora
        ))
        val plan = RoutineShare.plan(shared, library)
        val monday = plan.days.first { it.day == 1 }
        assertEquals(4, monday.exercises.size)
        assertEquals(1L, (monday.exercises[0] as ImportedExercise.Existing).exercise.id)
        assertEquals(2L, (monday.exercises[1] as ImportedExercise.Existing).exercise.id)
        assertTrue(MuscleGroup.CUADRICEPS in monday.groups && MuscleGroup.ESPALDA in monday.groups)
        assertEquals(listOf("Remo pendlay"), plan.newExercises.map { it.name })
        assertEquals(listOf(3L), plan.restored.map { it.id })
        assertEquals(1, plan.trainingDays)
        assertEquals(7, plan.days.size)
    }
}

class ShareCardsTest {
    @Test
    fun `la tarjeta del entrenamiento resume grupos y recorta la lista`() {
        val lines = (1..8).map { ShareExerciseLine("Ejercicio $it", if (it % 2 == 0) "Pecho" else "Tríceps", "60 kg × 8") }
        val card = ShareCards.workout("lunes, 21 de diciembre", 3_600_000, lines, 24, "5000 kg", 3)
        assertEquals("Tríceps · Pecho", card.title)
        assertEquals(ShareCards.MAX_ROWS, card.rows.size)
        assertEquals(2, card.moreRows)
        assertEquals("3 días de racha", card.footer)
        assertEquals(listOf("Duración", "Ejercicios", "Series", "Volumen"), card.stats.map { it.label })
    }

    @Test
    fun `sin racha no hay pie`() {
        assertNull(ShareCards.workout("hoy", null, emptyList(), 0, null, 0).footer)
    }
}

class ExerciseProgressTest {
    private fun row(workout: Long, day: Long, kg: Double, reps: Int, type: SetType = SetType.NORMAL) =
        ExerciseSetRow(workoutId = workout, startedAt = day * 86_400_000, weightKg = kg, reps = reps, type = type)

    @Test
    fun `agrupa por entrenamiento e ignora el calentamiento`() {
        val sessions = ExerciseProgress.sessions(listOf(
            row(1, 1, 100.0, 10, SetType.WARMUP), row(1, 1, 60.0, 8), row(1, 1, 60.0, 10), row(1, 1, 50.0, 12),
            row(2, 5, 62.5, 6),
        ))
        assertEquals(2, sessions.size)
        val first = sessions[0]
        assertEquals(60.0, first.bestWeightKg, 0.0)
        assertEquals(10, first.bestReps)            // a igual peso, más repeticiones
        assertEquals(3, first.workingSets)
        assertEquals(60.0 * 8 + 60.0 * 10 + 50.0 * 12, first.volumeKg, 0.001)
        assertEquals(80.0, first.estimatedOneRepMaxKg, 0.001) // 60 × (1 + 10/30)
        assertEquals(2L, sessions[1].workoutId)
    }

    @Test
    fun `epley con una repetición es el mismo peso`() {
        assertEquals(100.0, ExerciseProgress.epley(100.0, 1), 0.0)
        assertEquals(0.0, ExerciseProgress.epley(0.0, 10), 0.0)
    }

    @Test
    fun `métricas según el tipo de ejercicio`() {
        val withWeight = ExerciseProgress.sessions(listOf(row(1, 1, 20.0, 10)))
        val bodyweight = ExerciseProgress.sessions(listOf(row(1, 1, 0.0, 15)))
        assertEquals(ProgressMetric.MAX_WEIGHT, ExerciseProgress.metricsFor(ExerciseType.REPS, withWeight).first())
        assertEquals(listOf(ProgressMetric.MAX_REPS, ProgressMetric.TOTAL_REPS), ExerciseProgress.metricsFor(ExerciseType.REPS, bodyweight))
        assertEquals(listOf(ProgressMetric.BEST_TIME), ExerciseProgress.metricsFor(ExerciseType.TIME, bodyweight))
    }
}

class PlateCalculatorTest {
    @Test
    fun `máquina de 5 kg por lado con un disco de 20 por lado da 50`() {
        val base = PlateCalculator.baseTotalKg(PlateLoad.MAQUINA, 5.0)
        assertEquals(10.0, base, 0.0)
        assertEquals(50.0, PlateCalculator.totalKg(base, mapOf(20.0 to 1)), 0.0)
    }

    @Test
    fun `barra olímpica por defecto pesa 20`() {
        val base = PlateCalculator.baseTotalKg(PlateLoad.BARRA, null)
        assertEquals(20.0, base, 0.0)
        assertEquals(100.0, PlateCalculator.totalKg(base, mapOf(20.0 to 1, 15.0 to 1, 5.0 to 1)), 0.0)
    }

    @Test
    fun `descompone el total en discos por lado`() {
        val b = PlateCalculator.breakdown(totalKg = 105.0, baseTotalKg = 20.0) // 42.5 por lado
        assertEquals(mapOf(20.0 to 2, 2.5 to 1), b.platesPerSide)
        assertEquals(0.0, b.remainderKg, 0.0)
        val odd = PlateCalculator.breakdown(totalKg = 61.0, baseTotalKg = 20.0)
        assertEquals(mapOf(20.0 to 1), odd.platesPerSide)
        assertEquals(1.0, odd.remainderKg, 0.001)
        assertEquals(emptyMap<Double, Int>(), PlateCalculator.breakdown(15.0, 20.0).platesPerSide)
    }

    @Test
    fun `solo barras y máquinas usan discos`() {
        assertEquals(PlateLoad.BARRA, PlateLoad.forEquipment("BARRA"))
        assertEquals(PlateLoad.MAQUINA, PlateLoad.forEquipment("MAQUINA"))
        assertEquals(null, PlateLoad.forEquipment("MANCUERNA"))
        assertEquals(null, PlateLoad.forEquipment(null))
    }
}

class ReminderScheduleTest {
    @Test
    fun `suena hoy si la hora no ha pasado y mañana si ya pasó`() {
        val morning = java.time.LocalDateTime.of(2026, 12, 25, 9, 30)
        assertEquals(java.time.LocalDateTime.of(2026, 12, 25, 18, 0), ReminderSchedule.next(morning, 18 * 60))
        val night = java.time.LocalDateTime.of(2026, 12, 25, 18, 0)
        assertEquals(java.time.LocalDateTime.of(2026, 12, 26, 18, 0), ReminderSchedule.next(night, 18 * 60))
        assertEquals("07:05", ReminderSchedule.label(7 * 60 + 5))
    }
}

class PhotoCompareTest {
    @Test
    fun `ordena por fecha y usa el peso más cercano`() {
        assertEquals(1L to 5L, PhotoCompare.ordered(5L, 1L) { it })
        val weights = listOf(100L to 70.0, 110L to 68.0, 130L to 66.0)
        assertEquals(70.0, PhotoCompare.weightNear(weights, 103L)!!, 0.0)
        assertEquals(68.0, PhotoCompare.weightNear(weights, 107L)!!, 0.0)
        assertEquals(70.0, PhotoCompare.weightNear(weights, 105L)!!, 0.0) // empate: el anterior
        assertEquals(null, PhotoCompare.weightNear(weights, 120L))
    }

    @Test
    fun `lee la fecha EXIF y descarta fechas imposibles`() {
        val today = java.time.LocalDate.of(2026, 12, 25)
        assertEquals(java.time.LocalDate.of(2026, 3, 4).toEpochDay(), PhotoCompare.exifDay("2026:03:04 18:30:05", today))
        assertEquals(null, PhotoCompare.exifDay("2027:01:01 00:00:00", today)) // en el futuro
        assertEquals(null, PhotoCompare.exifDay("0000:00:00 00:00:00", today))
        assertEquals(null, PhotoCompare.exifDay("", today))
        assertEquals(null, PhotoCompare.exifDay(null, today))
    }

    @Test
    fun `describe el tiempo entre fotos`() {
        assertEquals("Mismo día", PhotoCompare.daysLabel(10, 10))
        assertEquals("1 día", PhotoCompare.daysLabel(10, 11))
        assertEquals("45 días", PhotoCompare.daysLabel(0, 45))
        assertEquals("120 días (4 meses)", PhotoCompare.daysLabel(0, 120))
    }
}

class AccountRulesTest {
    @Test
    fun usernameIsNormalizedAndValidated() {
        assertEquals("ramon_12", AccountRules.normalizeUsername("  Ramon_12 "))
        assertNull(AccountRules.usernameError("ramon.gym_1"))
        assertEquals("Mínimo 3 caracteres", AccountRules.usernameError("ab"))
        assertEquals("Máximo 20 caracteres", AccountRules.usernameError("a".repeat(21)))
        assertEquals("Solo letras sin acento, números, punto y guion bajo", AccountRules.usernameError("ramón"))
        assertEquals("Solo letras sin acento, números, punto y guion bajo", AccountRules.usernameError("ra mon"))
    }

    @Test
    fun emailAndPasswordChecks() {
        assertNull(AccountRules.emailError("ramon@example.com"))
        assertEquals("Correo no válido", AccountRules.emailError("ramon@example"))
        assertEquals("Correo no válido", AccountRules.emailError("@example.com"))
        assertEquals("Correo no válido", AccountRules.emailError("a@b@c.com"))
        assertNull(AccountRules.passwordError("12345678"))
        assertEquals("Mínimo 8 caracteres", AccountRules.passwordError("1234567"))
    }

    @Test
    fun serverUrlIsNormalized() {
        assertEquals("https://gymserver.tailff5fa0.ts.net", AccountRules.normalizeServerUrl("gymserver.tailff5fa0.ts.net/"))
        assertEquals("http://10.0.2.2:8091", AccountRules.normalizeServerUrl(" http://10.0.2.2:8091 "))
        assertNull(AccountRules.normalizeServerUrl(""))
        assertNull(AccountRules.normalizeServerUrl("no es url"))
        assertNull(AccountRules.normalizeServerUrl("gymserver"))
    }

    @Test
    fun serverErrorsAreTranslated() {
        assertEquals(
            "Ese nombre de usuario ya está ocupado",
            accountErrorMessage(400, mapOf("username" to "validation_not_unique"), AccountAction.REGISTER),
        )
        assertEquals(
            "Ya hay una cuenta con ese correo",
            accountErrorMessage(400, mapOf("email" to "validation_not_unique"), AccountAction.REGISTER),
        )
        assertEquals("Usuario, correo o contraseña incorrectos", accountErrorMessage(400, emptyMap(), AccountAction.LOGIN))
        assertEquals("Google no confirmó tu cuenta. Intenta de nuevo.", accountErrorMessage(401, emptyMap(), AccountAction.GOOGLE))
        assertEquals(
            "Ese nombre de usuario ya está ocupado",
            accountErrorMessage(400, mapOf("username" to "validation_not_unique"), AccountAction.GOOGLE),
        )
        assertEquals("Tu sesión expiró. Vuelve a iniciar sesión.", accountErrorMessage(401, emptyMap(), AccountAction.REFRESH))
        assertTrue(accountErrorMessage(0, emptyMap(), AccountAction.LOGIN).startsWith("No se pudo conectar"))
        assertTrue(accountErrorMessage(429, emptyMap(), AccountAction.LOGIN).startsWith("Demasiados intentos"))
        assertTrue(accountErrorMessage(502, emptyMap(), AccountAction.UPDATE).startsWith("El servidor tuvo un problema"))
    }
}

class RecommendationsTest {
    private val begMuscleFemale = TrainingProfile(TrainingGoal.MUSCLE, TrainingLevel.BEGINNER, 3, Sex.FEMALE)

    @Test
    fun scorePrefersGoalLevelAndDays() {
        val exact = Recommendations.score(begMuscleFemale, "musculo", "principiante", 3)
        val otherGoal = Recommendations.score(begMuscleFemale, "fuerza", "principiante", 3)
        val tooHard = Recommendations.score(begMuscleFemale, "musculo", "avanzado", 3)
        val moreDays = Recommendations.score(begMuscleFemale, "musculo", "principiante", 6)
        assertTrue(exact > otherGoal)
        assertTrue(exact > tooHard)
        assertTrue(exact > moreDays)
    }

    @Test
    fun sexOnlyBreaksTies() {
        val glute = Recommendations.score(begMuscleFemale, "musculo", "principiante", 3, "pierna_gluteo")
        val general = Recommendations.score(begMuscleFemale, "musculo", "principiante", 3, "general")
        assertEquals(2, glute - general)
        val male = begMuscleFemale.copy(sex = Sex.MALE)
        // Para un hombre la rutina de glúteo no gana puntos, pero sigue siendo buena opción.
        assertEquals(
            Recommendations.score(male, "musculo", "principiante", 3, "general"),
            Recommendations.score(male, "musculo", "principiante", 3, "pierna_gluteo"),
        )
        // Un objetivo distinto pesa más que el énfasis.
        assertTrue(general > Recommendations.score(begMuscleFemale, "grasa", "principiante", 3, "pierna_gluteo"))
    }

    @Test
    fun filterTextRemovesQuotes() {
        assertEquals("ana or 1", SocialRules.filterText("ana' or '1"))
        assertEquals("ramon.gym", SocialRules.filterText("  ramon.gym "))
    }

    @Test
    fun trainingDaysCountsUsedDays() {
        val routine = SharedRoutine(
            days = listOf(
                SharedDay(1, listOf("PECHO")),
                SharedDay(2, emptyList()),
                SharedDay(4, emptyList(), listOf(SharedExercise("Sentadilla", "CUADRICEPS"))),
            ),
        )
        assertEquals(2, Recommendations.trainingDays(routine))
    }
}

class WorkoutPostsTest {
    private fun ex(name: String, group: String, vararg sets: PostSetInput, segments: Double = 0.0) =
        PostExerciseInput(name, group, isTime = false, sets = sets.toList(), segmentsVolumeKg = segments)

    @Test
    fun buildUsesWorkingSetsAndBestSet() {
        val s = WorkoutPosts.build(
            startedAt = 0L,
            finishedAt = 65 * 60_000L,
            exercises = listOf(
                ex("Press banca", "Pecho", PostSetInput(40.0, 10, false), PostSetInput(60.0, 8, true), PostSetInput(65.0, 5, true)),
                ex("Fondos", "Pecho", PostSetInput(0.0, 12, true), segments = 50.0),
                ex("Remo", "Espalda", PostSetInput(50.0, 10, true)),
            ),
        )
        assertEquals(65, s.durationMinutes)
        assertEquals(listOf("Pecho", "Espalda"), s.groups)
        assertEquals(3, s.exerciseCount)
        assertEquals(4, s.workingSets)
        // 60×8 + 65×5 + 0×12 + 50 (etapas) + 50×10; el calentamiento no cuenta.
        assertEquals(480.0 + 325.0 + 50.0 + 500.0, s.volumeKg, 0.001)
        assertEquals(65.0, s.exercises[0].bestKg, 0.001)
        assertEquals(5, s.exercises[0].bestReps)
        assertEquals("Pecho · Espalda", WorkoutPosts.title(s))
    }

    @Test
    fun buildTrimsLongWorkoutsButKeepsCount() {
        val many = (1..20).map { ex("E$it", "Pecho", PostSetInput(10.0, 10, true)) }
        val s = WorkoutPosts.build(0L, null, many)
        assertEquals(WorkoutPosts.MAX_EXERCISES, s.exercises.size)
        assertEquals(20, s.exerciseCount)
        assertEquals(null, s.durationMinutes)
    }

    @Test
    fun encodeDecodeRoundTripAndBadText() {
        val s = WorkoutPosts.build(1000L, 2000L, listOf(ex("Sentadilla", "Cuádriceps", PostSetInput(80.0, 5, true))))
        assertEquals(s, WorkoutPosts.decode(WorkoutPosts.encode(s)))
        assertEquals(null, WorkoutPosts.decode("no es json"))
        // Campos desconocidos de una versión futura no rompen la lectura.
        assertEquals(5L, WorkoutPosts.decode("""{"startedAt":5,"nuevo":true}""")?.startedAt)
    }

    @Test
    fun noteIsTrimmedAndLimited() {
        assertEquals("hola", WorkoutPosts.cleanNote("  hola  "))
        assertEquals(WorkoutPosts.NOTE_MAX, WorkoutPosts.cleanNote("x".repeat(400)).length)
    }
}

class ChallengesTest {
    private val zone = java.time.ZoneId.of("America/Mexico_City")
    private fun at(day: java.time.LocalDate, hour: Int) = day.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun progressCountsDistinctDaysOnlyInsideDates() {
        val d1 = java.time.LocalDate.of(2026, 12, 1)
        val workouts = listOf(
            WorkoutVolumePoint(at(d1, 7), 1000.0),
            WorkoutVolumePoint(at(d1, 19), 500.0), // mismo día: cuenta una vez
            WorkoutVolumePoint(at(d1.plusDays(5), 23), 800.0), // 23:00 local sigue siendo ese día
            WorkoutVolumePoint(at(d1.minusDays(1), 10), 9999.0), // antes del reto
            WorkoutVolumePoint(at(java.time.LocalDate.of(2027, 1, 1), 0), 9999.0), // después
        )
        val ends = java.time.LocalDate.of(2026, 12, 31)
        assertEquals(2.0, Challenges.progress(ChallengeMetric.DAYS, workouts, d1, ends, zone), 0.0)
        assertEquals(2300.0, Challenges.progress(ChallengeMetric.VOLUME, workouts, d1, ends, zone), 0.0)
    }

    @Test
    fun codesAreSixCharsWithoutAmbiguousLetters() {
        val code = Challenges.newCode(kotlin.random.Random(7))
        assertEquals(6, code.length)
        assertEquals(true, code.none { it in "01IO" })
        assertEquals("AB12CD", Challenges.normalizeCode(" ab-12 cd!x"))
    }

    @Test
    fun periodsAndStatus() {
        val today = java.time.LocalDate.of(2026, 2, 10)
        assertEquals(java.time.LocalDate.of(2026, 2, 1) to java.time.LocalDate.of(2026, 2, 28), Challenges.dates(ChallengePeriod.THIS_MONTH, today))
        assertEquals(java.time.LocalDate.of(2026, 3, 1) to java.time.LocalDate.of(2026, 3, 31), Challenges.dates(ChallengePeriod.NEXT_MONTH, today))
        assertEquals(today to today.plusDays(27), Challenges.dates(ChallengePeriod.FOUR_WEEKS, today))
        assertEquals(ChallengeStatus.UPCOMING, Challenges.status(today.plusDays(1), today.plusDays(5), today))
        assertEquals(ChallengeStatus.ACTIVE, Challenges.status(today, today, today))
        assertEquals(ChallengeStatus.FINISHED, Challenges.status(today.minusDays(5), today.minusDays(1), today))
        assertEquals(1, Challenges.daysLeft(today, today))
        assertEquals(null, Challenges.titleError("Diciembre"))
        assertEquals(true, Challenges.titleError("ab") != null)
    }
}

class ProfileDataTest {
    @Test
    fun requiredDataValidation() {
        assertEquals(null, ProfileData.heightError(175.0))
        assertEquals(true, ProfileData.heightError(null) != null)
        assertEquals(true, ProfileData.heightError(90.0) != null)
        assertEquals(null, ProfileData.weightError(80.0, WeightUnit.KG))
        assertEquals(true, ProfileData.weightError(400.0, WeightUnit.KG) != null)
        assertEquals(null, ProfileData.birthYearError(1995, 2026))
        assertEquals(true, ProfileData.birthYearError(2020, 2026) != null)
        assertEquals(true, ProfileData.birthYearError(1900, 2026) != null)
    }

    @Test
    fun completeNeedsMaleOrFemale() {
        assertEquals(true, ProfileData.isComplete(Sex.MALE, 1995, 80.0, 175.0, 2026))
        assertEquals(false, ProfileData.isComplete(Sex.UNSPECIFIED, 1995, 80.0, 175.0, 2026))
        assertEquals(false, ProfileData.isComplete(Sex.FEMALE, null, 60.0, 160.0, 2026))
        assertEquals(false, ProfileData.isComplete(Sex.FEMALE, 1995, null, 160.0, 2026))
        assertEquals(31, ProfileData.age(1995, 2026))
    }
}

class MuscleRanksTest {
    private val man = RankBody(Sex.MALE, weightKg = 80.0, heightCm = 175.0, age = 30)

    private fun set(group: com.ramon.gymtracker.data.model.MuscleGroup, kg: Double, reps: Int, equipment: String? = "BARRA", key: String? = null) =
        RankSet(group, "Ejercicio", key, equipment, kg, reps)

    @Test
    fun referenceManGetsExpectedRanks() {
        assertEquals(1.0, MuscleRanks.adjustment(man), 1e-9)
        // 80 kg × 1 rep en banca = 1.0 × peso corporal → Oro (corte 0.9), siguiente Platino a 1.2.
        val r = MuscleRanks.compute(listOf(set(com.ramon.gymtracker.data.model.MuscleGroup.PECHO, 80.0, 1)), man)
        val chest = r.getValue(com.ramon.gymtracker.data.model.MuscleGroup.PECHO)
        assertEquals(Rank.ORO, chest.rank)
        assertEquals(93.0, chest.nextWeightKg!!, 0.01) // 1.2 × 80 / (1 + 1/30) = 92.9 → 93 (medio kilo hacia arriba)
    }

    @Test
    fun machinesAndRepsAreDiscounted() {
        val g = com.ramon.gymtracker.data.model.MuscleGroup.CUADRICEPS
        // Prensa 140 × 10 con factor 0.45: 140 × 0.45 × 1.333 / 80 = 1.05 → Plata.
        val press = MuscleRanks.compute(listOf(set(g, 140.0, 10, "MAQUINA", "leg_press")), man).getValue(g)
        assertEquals(Rank.PLATA, press.rank)
        // Más de 20 repeticiones no cuentan; sin series válidas no hay rango.
        assertEquals(true, MuscleRanks.compute(listOf(set(g, 100.0, 25)), man).isEmpty())
        // Las repeticiones por encima de 12 cuentan como 12.
        assertEquals(MuscleRanks.epley(100.0, 12), MuscleRanks.epley(100.0, 18), 1e-9)
    }

    @Test
    fun bodyweightWomenAndAge() {
        val back = com.ramon.gymtracker.data.model.MuscleGroup.ESPALDA
        // 8 dominadas sin lastre: 80 × 1.267 / 80 = 1.27 → Platino (1.05) pero no Diamante (1.3).
        assertEquals(Rank.PLATINO, MuscleRanks.compute(listOf(set(back, 0.0, 8, "PESO_CORPORAL")), man).getValue(back).rank)
        // Mujer de referencia: cortes de tren superior × 0.7.
        val woman = RankBody(Sex.FEMALE, 62.0, 162.0, 30)
        assertEquals(0.42, MuscleRanks.cutoffs(com.ramon.gymtracker.data.model.MuscleGroup.PECHO, Sex.FEMALE)[0], 1e-9)
        assertEquals(1.0, MuscleRanks.adjustment(woman), 1e-9)
        // A los 50 años la misma fuerza vale 10 % más.
        assertEquals(1.1, MuscleRanks.adjustment(man.copy(age = 50)), 1e-9)
        assertEquals(Rank.HEROICO, MuscleRanks.rankFor(5.0, MuscleRanks.cutoffs(back, Sex.MALE)))
        assertEquals(Rank.BRONCE, MuscleRanks.rankFor(0.1, MuscleRanks.cutoffs(back, Sex.MALE)))
    }

    @Test
    fun rankUpsOnlyCountIncreases() {
        fun r(g: MuscleGroup, rank: Rank) = MuscleRank(g, rank, 1.0, "x", 50.0, 5, null)
        val current = mapOf(
            MuscleGroup.PECHO to r(MuscleGroup.PECHO, Rank.ORO),
            MuscleGroup.ESPALDA to r(MuscleGroup.ESPALDA, Rank.PLATA),
            MuscleGroup.ABDOMEN to r(MuscleGroup.ABDOMEN, Rank.DIAMANTE),
        )
        val encoded = MuscleRanks.encode(current)
        assertEquals("ABDOMEN:4,ESPALDA:1,PECHO:2", encoded)
        assertEquals(mapOf("ABDOMEN" to 4, "ESPALDA" to 1, "PECHO" to 2), MuscleRanks.decode(encoded))
        // Primera vez: no hay subidas.
        assertTrue(MuscleRanks.rankUps(null, current).isEmpty())
        // Pecho sube de Plata a Oro, Espalda baja, Abdomen no tenía rango antes.
        val ups = MuscleRanks.rankUps(mapOf("PECHO" to 1, "ESPALDA" to 2), current)
        assertEquals(listOf(MuscleGroup.PECHO), ups.map { it.group })
        assertTrue(MuscleRanks.decode("basura,PECHO:x,:").isEmpty())
    }
}
