package com.ramon.gymtracker.ui.components

import java.io.File
import com.ramon.gymtracker.data.db.ExerciseEntity
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.ramon.gymtracker.ui.theme.RankColors
import com.ramon.gymtracker.domain.Rank
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.ramon.gymtracker.ui.appContainer
import com.ramon.gymtracker.data.catalog.Anatomy
import com.ramon.gymtracker.data.catalog.AnatomySide
import com.ramon.gymtracker.data.catalog.CatalogExercise
import com.ramon.gymtracker.data.model.MuscleGroup
import com.ramon.gymtracker.ui.theme.Green
import com.ramon.gymtracker.ui.theme.Purple
import com.ramon.gymtracker.ui.theme.SurfaceHigh
import com.ramon.gymtracker.ui.theme.color
import kotlinx.coroutines.delay

/** Miniatura cuadrada del ejercicio: su foto del catálogo o, si no tiene, las iniciales del grupo. */
@Composable
fun ExerciseThumb(catalog: CatalogExercise?, group: MuscleGroup, size: Dp = 48.dp, photo: File? = null) {
    val shape = RoundedCornerShape(8.dp)
    if (photo != null) {
        // Foto propia de un ejercicio personalizado.
        AsyncImage(
            model = photo,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(size).clip(shape).background(SurfaceHigh),
        )
    } else if (catalog != null && catalog.images > 0) {
        AsyncImage(
            model = catalog.imageUri(0),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(size).clip(shape).background(SurfaceHigh),
        )
    } else {
        Box(
            Modifier.size(size).background(group.color().copy(alpha = 0.14f), shape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                group.displayName.take(2).uppercase(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = group.color(),
            )
        }
    }
}

/**
 * Demostración del ejercicio: alterna la foto de inicio y la de fin, como una animación lenta.
 * Pausa más tiempo en cada posición para que se lea la técnica.
 */
@Composable
fun ExerciseDemo(catalog: CatalogExercise, modifier: Modifier = Modifier) {
    var frame by remember(catalog.key) { mutableIntStateOf(0) }
    if (catalog.images > 1) {
        LaunchedEffect(catalog.key) {
            while (true) {
                delay(1_400)
                frame = (frame + 1) % catalog.images
            }
        }
    }
    Crossfade(
        targetState = frame,
        animationSpec = tween(450),
        label = "exerciseDemo",
        modifier = modifier.fillMaxWidth().aspectRatio(3f / 2f).clip(RoundedCornerShape(12.dp)).background(SurfaceHigh),
    ) { index ->
        AsyncImage(
            model = catalog.imageUri(index),
            contentDescription = "Demostración de ${catalog.name}",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/** Mapa anatómico (frente y espalda) con los músculos principales en verde y los secundarios en morado. */
@Composable
fun MuscleMap(primary: List<String>, secondary: List<String>, modifier: Modifier = Modifier) {
    val anatomy = appContainer().anatomy
    val primarySlugs = remember(primary) { primary.flatMap { Anatomy.SlugsByMuscle[it].orEmpty() }.toSet() }
    val secondarySlugs = remember(secondary) { secondary.flatMap { Anatomy.SlugsByMuscle[it].orEmpty() }.toSet() - primarySlugs }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        BodyView(anatomy.front, primarySlugs, secondarySlugs, Modifier.weight(1f))
        BodyView(anatomy.back, primarySlugs, secondarySlugs, Modifier.weight(1f))
    }
}

/** Partes del dibujo de cada grupo muscular de la app (para los rangos). */
val SlugsByGroup: Map<MuscleGroup, List<String>> = mapOf(
    MuscleGroup.PECHO to listOf("chest"),
    MuscleGroup.ESPALDA to listOf("upper-back"),
    MuscleGroup.HOMBROS to listOf("deltoids"),
    MuscleGroup.BICEPS to listOf("biceps"),
    MuscleGroup.TRICEPS to listOf("triceps"),
    MuscleGroup.ANTEBRAZOS to listOf("forearm"),
    MuscleGroup.TRAPECIO to listOf("trapezius"),
    MuscleGroup.CUADRICEPS to listOf("quadriceps"),
    MuscleGroup.FEMORAL to listOf("hamstring"),
    MuscleGroup.GLUTEOS to listOf("gluteal"),
    MuscleGroup.ADUCTORES to listOf("adductors"),
    MuscleGroup.PANTORRILLAS to listOf("calves"),
    MuscleGroup.ABDOMEN to listOf("abs", "obliques"),
    MuscleGroup.LUMBAR to listOf("lower-back"),
)

/** Figura de frente y espalda con cada grupo pintado del color de su rango; sin rango queda gris. */
@Composable
fun RankMap(ranks: Map<MuscleGroup, Rank>, modifier: Modifier = Modifier) {
    val anatomy = appContainer().anatomy
    val colors = remember(ranks) {
        ranks.flatMap { (group, rank) -> SlugsByGroup[group].orEmpty().map { it to RankColors[rank.ordinal] } }.toMap()
    }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        ColoredBodyView(anatomy.front, colors, Modifier.weight(1f))
        ColoredBodyView(anatomy.back, colors, Modifier.weight(1f))
    }
}

@Composable
private fun ColoredBodyView(side: AnatomySide, colors: Map<String, Color>, modifier: Modifier) {
    Canvas(modifier.aspectRatio(side.width / side.height)) {
        val s = size.width / side.width
        scale(s, pivot = Offset.Zero) {
            translate(left = -side.offsetX) {
                side.parts.forEach { (slug, paths) ->
                    val color = colors[slug] ?: if (slug in HiddenParts) BodyBase.copy(alpha = 0.6f) else BodyBase
                    paths.forEach { drawPath(it, color) }
                }
                drawPath(side.outline, BodyOutline, style = Stroke(width = 2f / s))
            }
        }
    }
}

private val BodyBase = com.ramon.gymtracker.ui.theme.BodyFill
private val BodyOutline = com.ramon.gymtracker.ui.theme.BodyLine
private val HiddenParts = setOf("hair", "head", "hands", "feet", "ankles", "knees")

@Composable
private fun BodyView(side: AnatomySide, primary: Set<String>, secondary: Set<String>, modifier: Modifier) {
    Canvas(modifier.aspectRatio(side.width / side.height)) {
        val s = size.width / side.width
        scale(s, pivot = Offset.Zero) {
            translate(left = -side.offsetX) {
                side.parts.forEach { (slug, paths) ->
                    val color = when (slug) {
                        in primary -> Green
                        in secondary -> Purple.copy(alpha = 0.75f)
                        in HiddenParts -> BodyBase.copy(alpha = 0.6f)
                        else -> BodyBase
                    }
                    paths.forEach { drawPath(it, color) }
                }
                drawPath(side.outline, BodyOutline, style = Stroke(width = 2f / s))
            }
        }
    }
}

/** Archivo de la foto propia del ejercicio, si tiene una (vive en filesDir/photos). */
@Composable
fun exercisePhoto(exercise: ExerciseEntity?): File? {
    val name = exercise?.photoFileName ?: return null
    val storage = appContainer().photoStorage
    return remember(name) { storage.fileFor(name).takeIf { it.exists() } }
}
