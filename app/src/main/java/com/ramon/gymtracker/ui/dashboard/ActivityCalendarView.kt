package com.ramon.gymtracker.ui.dashboard

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ramon.gymtracker.domain.ActivityCalendar
import com.ramon.gymtracker.domain.SpanishLocale
import com.ramon.gymtracker.domain.formatShort
import com.ramon.gymtracker.ui.theme.Green
import java.time.LocalDate
import java.time.format.TextStyle

private val CellSize = 12.dp
private val CellGap = 3.dp
private val EmptyCell = com.ramon.gymtracker.ui.theme.CellEmpty
private val FutureCell = com.ramon.gymtracker.ui.theme.CellFuture
private val LabelStyle = androidx.compose.ui.text.TextStyle(fontSize = 10.sp, lineHeight = 12.sp)

/** Color de cada nivel de intensidad (0 = sin entrenar). */
fun activityColor(level: Int): Color = when (level) {
    0 -> EmptyCell
    1 -> Green.copy(alpha = 0.28f)
    2 -> Green.copy(alpha = 0.48f)
    3 -> Green.copy(alpha = 0.72f)
    else -> Green
}

/**
 * Calendario anual estilo GitHub: una columna por semana (lunes a domingo), un cuadro por día.
 * Se desplaza horizontalmente y abre centrado en la semana actual.
 */
@Composable
fun ActivityCalendarGrid(
    year: Int,
    levels: Map<LocalDate, Int>,
    onDayClick: (LocalDate) -> Unit,
) {
    val weeks = remember(year) { ActivityCalendar.weeksOfYear(year) }
    val today = LocalDate.now()
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    LaunchedEffect(year) {
        val column = if (year == today.year) weeks.indexOfFirst { week -> week.any { it == today } } else weeks.lastIndex
        val px = with(density) { ((CellSize + CellGap) * (column - 10).coerceAtLeast(0)).toPx() }
        scroll.scrollTo(px.toInt())
    }

    Row {
        // Días de la semana (lunes, miércoles, viernes), fijos a la izquierda.
        Column(Modifier.padding(top = 16.dp, end = 4.dp), verticalArrangement = Arrangement.spacedBy(CellGap)) {
            listOf("L", "", "X", "", "V", "", "").forEach { label ->
                Box(Modifier.height(CellSize).width(12.dp), contentAlignment = Alignment.CenterStart) {
                    Text(label, style = LabelStyle, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.wrapContentHeight(unbounded = true))
                }
            }
        }
        Column(Modifier.horizontalScroll(scroll)) {
            // Nombres de los meses sobre la primera semana de cada uno.
            Row(Modifier.height(16.dp), horizontalArrangement = Arrangement.spacedBy(CellGap)) {
                weeks.forEachIndexed { index, week ->
                    val firstOfMonth = week.firstOrNull { it != null && it.dayOfMonth <= 7 }
                    val showLabel = firstOfMonth != null &&
                        (index == 0 || weeks[index - 1].none { it != null && it.month == firstOfMonth.month })
                    Box(Modifier.width(CellSize)) {
                        if (showLabel) {
                            Text(
                                firstOfMonth!!.month.getDisplayName(TextStyle.SHORT, SpanishLocale).trimEnd('.').replaceFirstChar { it.titlecase(SpanishLocale) },
                                style = LabelStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                softWrap = false,
                                modifier = Modifier.wrapContentWidth(Alignment.Start, unbounded = true),
                            )
                        }
                    }
                }
            }
            // 1.20.0: un solo Canvas en lugar de un cuadro por día (menos trabajo de Compose).
            val outline = MaterialTheme.colorScheme.onSurfaceVariant
            val cell = with(density) { CellSize.toPx() }
            val gap = with(density) { CellGap.toPx() }
            val radius = with(density) { 2.dp.toPx() }
            val stroke = with(density) { 1.dp.toPx() }
            val trainedDays = levels.count { (d, l) -> l > 0 && d.year == year }
            androidx.compose.foundation.Canvas(
                Modifier
                    .size(width = (CellSize + CellGap) * weeks.size - CellGap, height = (CellSize + CellGap) * 7 - CellGap)
                    .semantics { contentDescription = "Actividad de $year: $trainedDays días entrenados" }
                    .pointerInput(weeks, levels) {
                        detectTapGestures { offset ->
                            val date = weeks.getOrNull((offset.x / (cell + gap)).toInt())?.getOrNull((offset.y / (cell + gap)).toInt())
                            if (date != null && (levels[date] ?: 0) > 0) onDayClick(date)
                        }
                    },
            ) {
                weeks.forEachIndexed { column, week ->
                    week.forEachIndexed { row, date ->
                        if (date == null) return@forEachIndexed
                        val color = if (date.isAfter(today)) FutureCell else activityColor(levels[date] ?: 0)
                        val topLeft = androidx.compose.ui.geometry.Offset(column * (cell + gap), row * (cell + gap))
                        val cellSize = androidx.compose.ui.geometry.Size(cell, cell)
                        val corner = androidx.compose.ui.geometry.CornerRadius(radius, radius)
                        drawRoundRect(color, topLeft, cellSize, corner)
                        if (date == today) {
                            drawRoundRect(outline, topLeft, cellSize, corner, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
                        }
                    }
                }
            }
        }
    }
}

/** Leyenda "Menos ▢▢▢▢▢ Más". */
@Composable
fun ActivityLegend() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Menos", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(4.dp))
        (0..ActivityCalendar.MAX_LEVEL).forEach { level ->
            Box(Modifier.padding(horizontal = 1.5.dp).size(10.dp).background(activityColor(level), RoundedCornerShape(2.dp)))
        }
        Spacer(Modifier.width(4.dp))
        Text("Más", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
