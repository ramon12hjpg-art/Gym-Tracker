package com.ramon.gymtracker.domain

import com.ramon.gymtracker.data.model.MuscleGroup
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.pow

/** Rangos por músculo (1.15.0), de menor a mayor. */
enum class Rank(val label: String) {
    BRONCE("Bronce"), PLATA("Plata"), ORO("Oro"), PLATINO("Platino"), DIAMANTE("Diamante"), HEROICO("Heroico");

    val next: Rank? get() = entries.getOrNull(ordinal + 1)

    companion object {
        fun fromOrdinal(i: Int?): Rank? = i?.let { entries.getOrNull(it) }
    }
}

/** Una serie efectiva de los últimos [MuscleRanks.WINDOW_DAYS] días. */
data class RankSet(
    val group: MuscleGroup,
    val exerciseName: String,
    val catalogKey: String?,
    val equipment: String?,
    val weightKg: Double,
    val reps: Int,
)

data class RankBody(val sex: Sex, val weightKg: Double, val heightCm: Double, val age: Int?)

data class MuscleRank(
    val group: MuscleGroup,
    val rank: Rank,
    val score: Double,
    val exerciseName: String,
    val weightKg: Double,
    val reps: Int,
    /** Peso que haría falta en ese ejercicio, con las mismas repeticiones, para el siguiente rango. */
    val nextWeightKg: Double?,
)

/**
 * Estimación propia (no es una medición):
 * 1. Máximo estimado de cada serie con la fórmula de Epley, peso × (1 + reps / 30), con reps hasta 12
 *    (series de más de 20 no cuentan).
 * 2. El peso se lleva a un "equivalente con barra" según el equipo (una mancuerna cuenta ×1.6 porque
 *    se anota por mano; una máquina ×0.75…) y algunas máquinas conocidas tienen su propio factor (la
 *    prensa ×0.45). En ejercicios de peso corporal la carga es una parte del peso del cuerpo más el lastre.
 * 3. Se divide entre el peso corporal y se corrige: cuerpos más pesados tienen menos fuerza relativa
 *    (exponente 1/3), más estatura es más difícil (exponente 0.4) y fuera de 23–40 años se compensa la edad.
 * 4. El mejor resultado de cada grupo se compara con los cortes de abajo (hombres; en mujeres ×0.7 en
 *    tren superior y ×0.8 en tren inferior).
 */
object MuscleRanks {
    const val WINDOW_DAYS = 90
    const val MAX_COUNTED_REPS = 12
    const val MAX_REPS = 20

    /** Grupos con rango (cardio no). */
    val groups: List<MuscleGroup> = MuscleGroup.entries.filter { it != MuscleGroup.CARDIO }

    /** Cortes para Plata, Oro, Platino, Diamante y Heroico (debajo de Plata es Bronce). Hombres. */
    val thresholds: Map<MuscleGroup, List<Double>> = mapOf(
        MuscleGroup.PECHO to listOf(0.6, 0.9, 1.2, 1.5, 1.8),
        MuscleGroup.ESPALDA to listOf(0.55, 0.8, 1.05, 1.3, 1.6),
        MuscleGroup.HOMBROS to listOf(0.4, 0.6, 0.8, 1.0, 1.2),
        MuscleGroup.BICEPS to listOf(0.3, 0.45, 0.6, 0.75, 0.9),
        MuscleGroup.TRICEPS to listOf(0.35, 0.55, 0.75, 0.95, 1.15),
        MuscleGroup.ANTEBRAZOS to listOf(0.2, 0.3, 0.4, 0.5, 0.6),
        MuscleGroup.TRAPECIO to listOf(0.8, 1.2, 1.6, 2.0, 2.4),
        MuscleGroup.CUADRICEPS to listOf(0.8, 1.2, 1.6, 2.0, 2.4),
        MuscleGroup.FEMORAL to listOf(0.7, 1.0, 1.4, 1.8, 2.2),
        MuscleGroup.GLUTEOS to listOf(0.9, 1.4, 1.9, 2.4, 3.0),
        MuscleGroup.ADUCTORES to listOf(0.5, 0.8, 1.1, 1.4, 1.7),
        MuscleGroup.PANTORRILLAS to listOf(0.8, 1.2, 1.6, 2.0, 2.5),
        MuscleGroup.ABDOMEN to listOf(0.5, 0.8, 1.1, 1.4, 1.8),
        MuscleGroup.LUMBAR to listOf(0.5, 0.8, 1.1, 1.4, 1.7),
    )

    private val lowerBody = setOf(
        MuscleGroup.CUADRICEPS, MuscleGroup.FEMORAL, MuscleGroup.GLUTEOS, MuscleGroup.ADUCTORES, MuscleGroup.PANTORRILLAS,
    )

    private val equipmentFactor = mapOf(
        "BARRA" to 1.0, "BARRA_Z" to 1.0, "SMITH" to 0.85, "MANCUERNA" to 1.6, "PESA_RUSA" to 1.6,
        "MAQUINA" to 0.75, "POLEA" to 0.8,
    )
    private const val DEFAULT_FACTOR = 0.8

    /** Máquinas que sobreestiman mucho la fuerza frente al ejercicio con barra. */
    private val keyFactor = mapOf(
        "leg_press" to 0.45,
        "calf_press_on_the_leg_press_machine" to 0.55,
        "hack_squat" to 0.7,
        "leg_extensions" to 0.6,
        "butterfly" to 0.6,
        "machine_bench_press" to 0.85,
        "leverage_incline_chest_press" to 0.7,
    )

    /** Parte del peso corporal que se mueve en ejercicios sin pesas (dominadas ≈ todo, lagartijas ≈ 65 %). */
    private val bodyweightShare = mapOf(
        MuscleGroup.PECHO to 0.65, MuscleGroup.ESPALDA to 1.0, MuscleGroup.BICEPS to 1.0, MuscleGroup.TRICEPS to 0.9,
        MuscleGroup.HOMBROS to 0.6, MuscleGroup.CUADRICEPS to 0.75, MuscleGroup.GLUTEOS to 0.6, MuscleGroup.FEMORAL to 0.5,
        MuscleGroup.PANTORRILLAS to 1.0, MuscleGroup.ABDOMEN to 0.3, MuscleGroup.LUMBAR to 0.5,
    )
    private const val DEFAULT_BODYWEIGHT_SHARE = 0.5

    private fun isBodyweight(set: RankSet) = set.equipment == "PESO_CORPORAL"

    private fun factor(set: RankSet): Double =
        set.catalogKey?.let { keyFactor[it] } ?: equipmentFactor[set.equipment] ?: DEFAULT_FACTOR

    /** Carga "equivalente con barra" en kg; null si la serie no sirve para estimar. */
    fun load(set: RankSet, bodyKg: Double): Double? {
        if (set.reps < 1 || set.reps > MAX_REPS || set.weightKg < 0) return null
        return if (isBodyweight(set)) bodyKg * (bodyweightShare[set.group] ?: DEFAULT_BODYWEIGHT_SHARE) + set.weightKg
        else if (set.weightKg <= 0) null else set.weightKg * factor(set)
    }

    fun epley(load: Double, reps: Int): Double = load * (1 + min(reps, MAX_COUNTED_REPS) / 30.0)

    /** Multiplica la fuerza relativa para comparar personas distintas. */
    fun adjustment(body: RankBody): Double {
        val female = body.sex == Sex.FEMALE
        val refWeight = if (female) 62.0 else 80.0
        val refHeight = if (female) 162.0 else 175.0
        val age = body.age
        val ageFactor = when {
            age == null -> 1.0
            age < 23 -> 1 + 0.015 * (23 - age.coerceAtLeast(14))
            age > 40 -> 1 + 0.01 * (age.coerceAtMost(80) - 40)
            else -> 1.0
        }
        return (body.weightKg / refWeight).pow(1.0 / 3) * (body.heightCm / refHeight).pow(0.4) * ageFactor
    }

    fun cutoffs(group: MuscleGroup, sex: Sex): List<Double> {
        val base = thresholds.getValue(group)
        val k = if (sex != Sex.FEMALE) 1.0 else if (group in lowerBody) 0.8 else 0.7
        return base.map { it * k }
    }

    fun rankFor(score: Double, cutoffs: List<Double>): Rank = Rank.entries[cutoffs.count { score >= it }]

    /** Rango de cada grupo con datos; los grupos sin series válidas no aparecen. */
    fun compute(sets: List<RankSet>, body: RankBody): Map<MuscleGroup, MuscleRank> {
        if (body.weightKg <= 0 || body.heightCm <= 0) return emptyMap()
        val adj = adjustment(body)
        return sets.filter { it.group in thresholds }
            .mapNotNull { set -> load(set, body.weightKg)?.let { set to epley(it, set.reps) / body.weightKg * adj } }
            .groupBy { it.first.group }
            .mapValues { (group, scored) ->
                val (best, score) = scored.maxBy { it.second }
                val cut = cutoffs(group, body.sex)
                val rank = rankFor(score, cut)
                val nextWeight = rank.next?.let { next ->
                    val neededScore = cut[next.ordinal - 1]
                    val neededLoad = neededScore * body.weightKg / adj / (1 + min(best.reps, MAX_COUNTED_REPS) / 30.0)
                    val raw = if (isBodyweight(best)) neededLoad - body.weightKg * (bodyweightShare[group] ?: DEFAULT_BODYWEIGHT_SHARE)
                    else neededLoad / factor(best)
                    ceil(raw.coerceAtLeast(0.0) * 2) / 2
                }
                MuscleRank(group, rank, score, best.exerciseName, best.weightKg, best.reps, nextWeight)
            }
    }

    /** Lo que se sube al perfil: solo el rango de cada grupo ("PECHO" → 2). */
    fun shareable(ranks: Map<MuscleGroup, MuscleRank>): Map<String, Int> = ranks.mapKeys { it.key.name }.mapValues { it.value.rank.ordinal }

    /** Rangos guardados en ajustes para detectar subidas (1.20.0): "ESPALDA:3,PECHO:2". */
    fun encode(ranks: Map<MuscleGroup, MuscleRank>): String =
        ranks.entries.sortedBy { it.key.name }.joinToString(",") { "${it.key.name}:${it.value.rank.ordinal}" }

    fun decode(text: String): Map<String, Int> = text.split(',').mapNotNull { part ->
        val pieces = part.split(':')
        if (pieces.size != 2) null else pieces[1].trim().toIntOrNull()?.let { pieces[0].trim() to it }
    }.toMap()

    /**
     * Grupos que subieron de rango respecto a [previous], del rango más alto al más bajo. Sin registro
     * anterior (primera vez) no hay subidas; un grupo que antes no tenía rango tampoco cuenta.
     */
    fun rankUps(previous: Map<String, Int>?, current: Map<MuscleGroup, MuscleRank>): List<MuscleRank> {
        if (previous == null) return emptyList()
        return current.values
            .filter { r -> previous[r.group.name]?.let { r.rank.ordinal > it } == true }
            .sortedByDescending { it.rank.ordinal }
    }
}
