package com.ramon.gymtracker.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

data class ChartPoint(val x: Long, val y: Double)

/**
 * Gráfica de línea simple con área degradada. Los puntos se reparten por su valor x (p. ej. días)
 * para respetar la distancia real entre registros.
 */
@Composable
fun LineChart(
    points: List<ChartPoint>,
    color: Color,
    modifier: Modifier = Modifier,
    startLabel: String = "",
    endLabel: String = "",
    formatY: (Double) -> String = { it.toString() },
) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(points) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(700))
    }
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val minY = points.minOf { it.y }
    val maxY = points.maxOf { it.y }
    Column(modifier) {
        Row(Modifier.fillMaxWidth()) {
            Text(formatY(maxY), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Canvas(Modifier.fillMaxWidth().height(160.dp).padding(vertical = 8.dp)) {
            val minX = points.first().x
            val spanX = (points.last().x - minX).coerceAtLeast(1)
            val spanY = (maxY - minY).takeIf { it > 0 } ?: 1.0
            fun offsetOf(p: ChartPoint): Offset {
                val x = if (points.size == 1) size.width / 2 else (p.x - minX).toFloat() / spanX * size.width
                val y = size.height - ((p.y - minY) / spanY).toFloat() * size.height
                return Offset(x, if (maxY == minY) size.height / 2 else y)
            }
            repeat(3) { i ->
                val y = size.height * i / 2f
                drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx())
            }
            val offsets = points.map(::offsetOf)
            val clipWidth = size.width * progress.value
            val line = Path().apply {
                offsets.forEachIndexed { i, o -> if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) }
            }
            val area = Path().apply {
                addPath(line)
                lineTo(offsets.last().x, size.height)
                lineTo(offsets.first().x, size.height)
                close()
            }
            clipRect(right = clipWidth) {
                drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.35f), Color.Transparent)))
                drawPath(line, color, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                offsets.forEach { drawCircle(color, radius = 4.dp.toPx(), center = it) }
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Text(formatY(minY), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth()) {
            Text(startLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Text(endLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

data class BarValue(val label: String, val value: Int, val highlighted: Boolean = false)

/** Barras verticales animadas (p. ej. series por día de la semana). */
@Composable
fun BarChart(
    bars: List<BarValue>,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val maxValue = bars.maxOfOrNull { it.value }?.coerceAtLeast(1) ?: 1
    Row(
        modifier = modifier.fillMaxWidth().height(120.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        bars.forEach { bar ->
            val animated = remember { Animatable(0f) }
            LaunchedEffect(bar.value, maxValue) { animated.animateTo(bar.value.toFloat() / maxValue, tween(600)) }
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (bar.value > 0) bar.value.toString() else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(animated.value.coerceAtLeast(0.04f))
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (bar.value > 0) color else MaterialTheme.colorScheme.surfaceContainerHighest)
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    bar.label,
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                    color = if (bar.highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

