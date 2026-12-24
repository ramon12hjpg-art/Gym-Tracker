package com.ramon.gymtracker.domain

/**
 * Cálculos de composición corporal. Las masas (grasa, libre de grasa, músculo) se guardan como
 * porcentaje del peso; los kg se calculan con el peso del mismo registro.
 */
object BodyComposition {

    /** IMC = peso (kg) / estatura (m)². Null si falta alguno o no es válido. */
    fun bmi(weightKg: Double?, heightCm: Double?): Double? {
        if (weightKg == null || heightCm == null || weightKg <= 0 || heightCm <= 0) return null
        val m = heightCm / 100.0
        return weightKg / (m * m)
    }

    /** Clasificación de la OMS para adultos. */
    fun bmiCategory(bmi: Double): String = when {
        bmi < 18.5 -> "Bajo peso"
        bmi < 25.0 -> "Normal"
        bmi < 30.0 -> "Sobrepeso"
        else -> "Obesidad"
    }

    fun kgFromPercent(percent: Double, weightKg: Double): Double = weightKg * percent / 100.0

    fun percentFromKg(kg: Double, weightKg: Double): Double? =
        if (weightKg > 0) kg / weightKg * 100.0 else null

    /** Si solo se conoce una de las dos, la otra es lo que falta para el 100 %. */
    fun complement(percent: Double?): Double? = percent?.let { 100.0 - it }
}
