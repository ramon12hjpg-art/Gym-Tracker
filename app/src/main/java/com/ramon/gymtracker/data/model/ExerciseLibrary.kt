package com.ramon.gymtracker.data.model

import com.ramon.gymtracker.data.db.ExerciseEntity
import com.ramon.gymtracker.data.model.MuscleGroup.*

/** Biblioteca inicial de ejercicios. Se inserta una sola vez cuando la base está vacía. */
object ExerciseLibrary {

    private val repsExercises: Map<MuscleGroup, List<String>> = mapOf(
        PECHO to listOf(
            "Press de banca", "Press inclinado con barra", "Press inclinado con mancuernas",
            "Press declinado", "Aperturas con mancuernas", "Cruce de poleas", "Press en máquina",
            "Pec deck", "Fondos en paralelas", "Lagartijas",
        ),
        ESPALDA to listOf(
            "Jalón al pecho", "Remo con barra", "Remo con mancuerna", "Remo en polea",
            "Dominadas", "Remo en máquina", "Pullover en polea", "Remo en T",
        ),
        HOMBROS to listOf(
            "Press militar", "Press con mancuernas sentado", "Elevaciones laterales",
            "Elevaciones frontales", "Pájaros", "Face pull", "Press Arnold",
        ),
        BICEPS to listOf(
            "Curl con barra", "Curl martillo", "Curl con mancuernas", "Curl en polea",
            "Curl predicador", "Curl concentrado",
        ),
        TRICEPS to listOf(
            "Extensión en polea", "Press francés", "Extensión por encima de la cabeza",
            "Fondos asistidos", "Press cerrado", "Patada de tríceps",
        ),
        ANTEBRAZOS to listOf("Curl de muñeca", "Curl inverso"),
        TRAPECIO to listOf("Encogimientos con mancuernas", "Encogimientos con barra"),
        CUADRICEPS to listOf(
            "Sentadilla", "Prensa", "Extensión de cuádriceps", "Sentadilla búlgara",
            "Sentadilla hack", "Zancadas",
        ),
        FEMORAL to listOf("Peso muerto rumano", "Curl femoral acostado", "Curl femoral sentado"),
        GLUTEOS to listOf("Hip thrust", "Patada de glúteo", "Sentadilla sumo", "Abducción en máquina"),
        ADUCTORES to listOf("Aducción en máquina"),
        PANTORRILLAS to listOf("Elevación de talones de pie", "Elevación de talones sentado"),
        ABDOMEN to listOf("Crunch", "Elevaciones de piernas", "Crunch en polea", "Rueda abdominal"),
        LUMBAR to listOf("Peso muerto", "Hiperextensiones"),
    )

    private val timeExercises: Map<MuscleGroup, List<String>> = mapOf(
        ANTEBRAZOS to listOf("Farmer's walk"),
        ABDOMEN to listOf("Plancha"),
        CARDIO to listOf("Caminadora", "Bicicleta estática", "Elíptica", "Escaladora", "Remo ergómetro"),
    )

    fun defaultExercises(): List<ExerciseEntity> =
        repsExercises.flatMap { (group, names) ->
            names.map { ExerciseEntity(name = it, muscleGroup = group, type = ExerciseType.REPS) }
        } + timeExercises.flatMap { (group, names) ->
            names.map { ExerciseEntity(name = it, muscleGroup = group, type = ExerciseType.TIME) }
        }
}
