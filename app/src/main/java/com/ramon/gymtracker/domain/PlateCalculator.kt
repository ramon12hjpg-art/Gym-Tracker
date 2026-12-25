package com.ramon.gymtracker.domain

import kotlin.math.abs
import kotlin.math.round

/** Equipo, por nombre de [com.ramon.gymtracker.data.catalog.Equipment], que se carga con discos. */
enum class PlateLoad(
    /** Etiqueta del peso vacío en el panel. */
    val baseLabel: String,
    /** El peso vacío se captura por lado (máquinas) o completo (barras). */
    val basePerSide: Boolean,
    /** Peso vacío si el usuario no ha puesto uno, en kg (completo o por lado según [basePerSide]). */
    val defaultBaseKg: Double,
) {
    BARRA("Peso de la barra", basePerSide = false, defaultBaseKg = 20.0),
    BARRA_Z("Peso de la barra", basePerSide = false, defaultBaseKg = 10.0),
    SMITH("Peso de la barra del Smith", basePerSide = false, defaultBaseKg = 0.0),
    MAQUINA("Peso de la máquina por lado", basePerSide = true, defaultBaseKg = 0.0);

    companion object {
        fun forEquipment(equipment: String?): PlateLoad? = entries.firstOrNull { it.name == equipment }
    }
}

/**
 * Calculadora de discos: total = peso vacío + discos de los dos lados.
 * Ej.: máquina de 5 kg por lado con un disco de 20 por lado → (5 + 20) × 2 = 50 kg.
 * La serie guarda solo el total en kg; los discos se vuelven a calcular al abrir el panel.
 */
object PlateCalculator {
    /** Discos disponibles en kg, de mayor a menor. */
    val PLATES = listOf(20.0, 15.0, 10.0, 5.0, 2.5)

    /** Peso vacío completo (los dos lados) en kg. [storedBaseKg] es exercises.baseWeightKg. */
    fun baseTotalKg(load: PlateLoad, storedBaseKg: Double?): Double {
        val base = storedBaseKg ?: load.defaultBaseKg
        return if (load.basePerSide) base * 2 else base
    }

    /** Total de la serie con [platesPerSide] (kg del disco → cuántos por lado). */
    fun totalKg(baseTotalKg: Double, platesPerSide: Map<Double, Int>): Double =
        baseTotalKg + 2 * platesPerSide.entries.sumOf { (kg, count) -> kg * count }

    /**
     * Discos por lado que dan [totalKg] con el menor número de discos (de mayor a menor).
     * Si no cuadra exacto (p. ej. 61 kg), [Breakdown.remainderKg] dice cuánto sobra en total.
     */
    fun breakdown(totalKg: Double, baseTotalKg: Double): Breakdown {
        var perSide = (totalKg - baseTotalKg) / 2
        if (perSide <= 0.001) return Breakdown(emptyMap(), 0.0)
        val counts = linkedMapOf<Double, Int>()
        for (plate in PLATES) {
            val n = ((perSide + 0.001) / plate).toInt()
            if (n > 0) {
                counts[plate] = n
                perSide -= n * plate
            }
        }
        val remainder = round(perSide * 2 * 100) / 100
        return Breakdown(counts, if (abs(remainder) < 0.01) 0.0 else remainder)
    }

    data class Breakdown(val platesPerSide: Map<Double, Int>, val remainderKg: Double)
}
