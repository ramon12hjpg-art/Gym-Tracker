package com.ramon.gymtracker.domain

/**
 * Datos personales obligatorios (1.13.0): sexo, año de nacimiento, estatura y peso. Se usan en el
 * IMC, las recomendaciones y los rangos por músculo. Se guardan solo en el teléfono: sexo y año en
 * Ajustes, estatura y peso como registro corporal (`body_entries`).
 */
object ProfileData {
    const val HEIGHT_MIN_CM = 100.0
    const val HEIGHT_MAX_CM = 250.0
    const val WEIGHT_MIN_KG = 25.0
    const val WEIGHT_MAX_KG = 350.0
    const val AGE_MIN = 10
    const val AGE_MAX = 100

    /** Para pedir el sexo solo se ofrece Hombre o Mujer. */
    val sexOptions: List<Sex> = listOf(Sex.MALE, Sex.FEMALE)

    fun heightError(cm: Double?): String? = when {
        cm == null -> "Escribe tu estatura"
        cm < HEIGHT_MIN_CM || cm > HEIGHT_MAX_CM -> "Entre ${HEIGHT_MIN_CM.toInt()} y ${HEIGHT_MAX_CM.toInt()} cm"
        else -> null
    }

    fun weightError(kg: Double?, unit: WeightUnit): String? = when {
        kg == null -> "Escribe tu peso"
        kg < WEIGHT_MIN_KG || kg > WEIGHT_MAX_KG ->
            "Entre ${formatNumber(unit.fromKg(WEIGHT_MIN_KG), 0)} y ${formatNumber(unit.fromKg(WEIGHT_MAX_KG), 0)} ${unit.label}"
        else -> null
    }

    fun birthYearError(year: Int?, currentYear: Int): String? = when {
        year == null -> "Escribe tu año de nacimiento"
        year > currentYear - AGE_MIN || year < currentYear - AGE_MAX -> "Entre ${currentYear - AGE_MAX} y ${currentYear - AGE_MIN}"
        else -> null
    }

    fun isComplete(sex: Sex?, birthYear: Int?, weightKg: Double?, heightCm: Double?, currentYear: Int): Boolean =
        sex in sexOptions && birthYearError(birthYear, currentYear) == null &&
            weightError(weightKg, WeightUnit.KG) == null && heightError(heightCm) == null

    /** Edad cumplida o por cumplir este año (no se pide el día de nacimiento). */
    fun age(birthYear: Int, currentYear: Int): Int = currentYear - birthYear
}
