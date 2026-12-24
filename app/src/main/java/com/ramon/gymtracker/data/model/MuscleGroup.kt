package com.ramon.gymtracker.data.model

/** Región del cuerpo, usada para dar color a los grupos musculares. */
enum class BodyRegion { UPPER, LOWER, CORE, CARDIO }

/** Lista fija de grupos musculares. Se guarda en Room por su nombre (`name`). */
enum class MuscleGroup(val displayName: String, val region: BodyRegion) {
    PECHO("Pecho", BodyRegion.UPPER),
    ESPALDA("Espalda", BodyRegion.UPPER),
    HOMBROS("Hombros", BodyRegion.UPPER),
    BICEPS("Bíceps", BodyRegion.UPPER),
    TRICEPS("Tríceps", BodyRegion.UPPER),
    ANTEBRAZOS("Antebrazos", BodyRegion.UPPER),
    TRAPECIO("Trapecio", BodyRegion.UPPER),
    CUADRICEPS("Cuádriceps", BodyRegion.LOWER),
    FEMORAL("Femoral", BodyRegion.LOWER),
    GLUTEOS("Glúteos", BodyRegion.LOWER),
    ADUCTORES("Aductores", BodyRegion.LOWER),
    PANTORRILLAS("Pantorrillas", BodyRegion.LOWER),
    ABDOMEN("Abdomen", BodyRegion.CORE),
    LUMBAR("Lumbar", BodyRegion.CORE),
    CARDIO("Cardio", BodyRegion.CARDIO);

    companion object {
        fun fromNameOrNull(name: String): MuscleGroup? = entries.firstOrNull { it.name == name }
    }
}

/** Cómo se mide un ejercicio: peso × repeticiones, o duración en segundos. */
enum class ExerciseType { REPS, TIME }
