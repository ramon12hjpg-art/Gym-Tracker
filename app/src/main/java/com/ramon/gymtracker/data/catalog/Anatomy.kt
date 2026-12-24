package com.ramon.gymtracker.data.catalog

import android.content.Context
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.PathParser
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private data class AnatomySideJson(val viewBox: List<Float>, val outline: String, val parts: Map<String, List<String>>)

@Serializable
private data class AnatomyJson(val front: AnatomySideJson, val back: AnatomySideJson)

/** Una vista del cuerpo ya convertida a Paths de Compose. */
class AnatomySide(val offsetX: Float, val width: Float, val height: Float, val outline: Path, val parts: Map<String, List<Path>>)

/**
 * Dibujo del cuerpo humano por músculos (react-native-body-highlighter, licencia MIT).
 * Se carga una sola vez desde assets/catalog/anatomy.json.
 */
class Anatomy(private val context: Context) {

    private val data: Pair<AnatomySide, AnatomySide> by lazy {
        val raw = context.assets.open("catalog/anatomy.json").use { it.readBytes().decodeToString() }
        val parsed = Json.decodeFromString(AnatomyJson.serializer(), raw)
        parsed.front.toSide() to parsed.back.toSide()
    }

    val front: AnatomySide get() = data.first
    val back: AnatomySide get() = data.second

    private fun AnatomySideJson.toSide() = AnatomySide(
        offsetX = viewBox[0],
        width = viewBox[2],
        height = viewBox[3],
        outline = PathParser().parsePathString(outline).toPath(),
        parts = parts.mapValues { (_, list) -> list.map { PathParser().parsePathString(it).toPath() } },
    )

    companion object {
        /** Partes del dibujo que corresponden a cada músculo del catálogo. */
        val SlugsByMuscle: Map<String, List<String>> = mapOf(
            "abdominals" to listOf("abs", "obliques"),
            "abductors" to listOf("gluteal"),
            "adductors" to listOf("adductors"),
            "biceps" to listOf("biceps"),
            "calves" to listOf("calves"),
            "chest" to listOf("chest"),
            "forearms" to listOf("forearm"),
            "glutes" to listOf("gluteal"),
            "hamstrings" to listOf("hamstring"),
            "lats" to listOf("upper-back"),
            "lower back" to listOf("lower-back"),
            "middle back" to listOf("upper-back"),
            "neck" to listOf("neck"),
            "quadriceps" to listOf("quadriceps"),
            "shoulders" to listOf("deltoids"),
            "traps" to listOf("trapezius"),
            "triceps" to listOf("triceps"),
        )
    }
}
