package com.ramon.gymtracker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Diálogo para cambiar el orden de una lista: se arrastra desde el asa o se usan las flechas.
 * Nada se guarda hasta tocar Guardar.
 */
@Composable
fun <T> ReorderDialog(
    title: String,
    items: List<T>,
    label: (T) -> String,
    sublabel: (T) -> String? = { null },
    onDismiss: () -> Unit,
    onSave: (List<T>) -> Unit,
) {
    val order = remember { mutableStateListOf<T>().apply { addAll(items) } }
    var dragging by remember { mutableIntStateOf(-1) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val rowHeightPx = with(LocalDensity.current) { ROW_HEIGHT.toPx() }

    fun move(from: Int, to: Int) {
        if (to in order.indices && from in order.indices && from != to) order.add(to, order.removeAt(from))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState(), enabled = dragging < 0)) {
                order.forEachIndexed { index, item ->
                    val isDragged = index == dragging
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(ROW_HEIGHT)
                            .offset { IntOffset(0, if (isDragged) dragOffset.roundToInt() else 0) }
                            .background(
                                if (isDragged) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface.copy(alpha = 0f),
                                RoundedCornerShape(8.dp),
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.DragHandle,
                            contentDescription = "Arrastrar para mover",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(40.dp)
                                .padding(8.dp)
                                .pointerInput(Unit) {
                                    detectDragGestures(
                                        onDragStart = { dragging = order.indexOf(item); dragOffset = 0f },
                                        onDragEnd = { dragging = -1; dragOffset = 0f },
                                        onDragCancel = { dragging = -1; dragOffset = 0f },
                                    ) { change, amount ->
                                        change.consume()
                                        dragOffset += amount.y
                                        val current = dragging
                                        if (dragOffset > rowHeightPx / 2 && current < order.lastIndex) {
                                            move(current, current + 1); dragging = current + 1; dragOffset -= rowHeightPx
                                        } else if (dragOffset < -rowHeightPx / 2 && current > 0) {
                                            move(current, current - 1); dragging = current - 1; dragOffset += rowHeightPx
                                        }
                                    }
                                },
                        )
                        Spacer(Modifier.width(4.dp))
                        Column(Modifier.weight(1f)) {
                            Text(label(item), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            sublabel(item)?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                        }
                        IconButton(onClick = { move(index, index - 1) }, enabled = index > 0, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Subir")
                        }
                        IconButton(onClick = { move(index, index + 1) }, enabled = index < order.lastIndex, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Bajar")
                        }
                    }
                    if (index < order.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(order.toList()) }) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

private val ROW_HEIGHT = 56.dp
