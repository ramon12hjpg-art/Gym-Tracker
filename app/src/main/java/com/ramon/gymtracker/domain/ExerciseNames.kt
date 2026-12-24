package com.ramon.gymtracker.domain

import java.text.Normalizer

/** Comparación de nombres de ejercicios para no tener duplicados. */
object ExerciseNames {

    private val marks = Regex("\\p{Mn}+")
    private val spaces = Regex("\\s+")

    /**
     * Forma comparable de un nombre: sin acentos, en minúsculas y con espacios simples.
     * "Press inclinado en máquina" y "press  inclinado en maquina" dan lo mismo.
     */
    fun normalize(name: String): String =
        Normalizer.normalize(name.trim(), Normalizer.Form.NFD)
            .replace(marks, "")
            .lowercase()
            .replace(spaces, " ")

    fun same(a: String, b: String): Boolean = normalize(a) == normalize(b)
}
