package com.ramon.gymtracker.ui.training

import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Button
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.rounded.Album
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.DisposableEffect
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ramon.gymtracker.data.RestState
import com.ramon.gymtracker.data.db.SetSegmentEntity
import com.ramon.gymtracker.data.db.SetType
import com.ramon.gymtracker.data.db.WorkoutSetEntity
import com.ramon.gymtracker.domain.WeightUnit
import com.ramon.gymtracker.domain.formatSeconds
import com.ramon.gymtracker.domain.parseDecimal
import com.ramon.gymtracker.ui.theme.Amber
import com.ramon.gymtracker.ui.theme.Blue
import com.ramon.gymtracker.ui.theme.Green
import com.ramon.gymtracker.ui.theme.Purple
import com.ramon.gymtracker.ui.theme.Red
import kotlinx.coroutines.delay

/** Color de la etiqueta de cada tipo de serie. */
fun SetType.color(): Color? = when (this) {
    SetType.NORMAL -> null
    SetType.WARMUP -> Amber
    SetType.APPROACH -> Blue
    SetType.DROP, SetType.REST_PAUSE -> Purple
    SetType.FAILURE -> Red
    SetType.PR -> Green
}

/** Texto corto de una serie: "80 kg × 8", "45 s" o "12 reps". */
fun setSummary(weightKg: Double, reps: Int, unit: WeightUnit, isTime: Boolean): String {
    val amount = if (isTime) formatSeconds(reps) else "$reps"
    return when {
        weightKg > 0 -> "${unit.format(weightKg, withUnit = false)} × $amount"
        isTime -> amount
        else -> "$amount reps"
    }
}

fun setSummary(set: WorkoutSetEntity, unit: WeightUnit, isTime: Boolean): String = setSummary(set.weightKg, set.reps, unit, isTime)

/** Igual que [setSummary] pero con la unidad junto al peso: "80 kg × 8". */
fun setSummaryWithUnit(weightKg: Double, reps: Int, unit: WeightUnit, isTime: Boolean): String {
    val amount = if (isTime) formatSeconds(reps) else "$reps"
    return when {
        weightKg > 0 -> "${unit.format(weightKg)} × $amount"
        isTime -> amount
        else -> "$amount reps · corporal"
    }
}

/** Encabezado de la tabla de series. */
@Composable
fun SetTableHeader(unit: WeightUnit, isTime: Boolean) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        HeaderCell("SERIE", Modifier.width(44.dp))
        HeaderCell("ANTERIOR", Modifier.weight(1.3f))
        HeaderCell(unit.label.uppercase(), Modifier.weight(1f))
        HeaderCell(if (isTime) "SEG" else "REPS", Modifier.weight(1f))
        Spacer(Modifier.width(48.dp))
    }
}

@Composable
private fun HeaderCell(text: String, modifier: Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier,
    )
}

/**
 * Fila de una serie. La etiqueta abre el menú de tipo; "Anterior" copia la serie de la vez pasada.
 * Los campos guardan cada cambio al instante.
 */
@Composable
fun SetRow(
    label: String,
    set: WorkoutSetEntity,
    previous: WorkoutSetEntity?,
    unit: WeightUnit,
    isTime: Boolean,
    segments: List<SetSegmentEntity>,
    onWeight: (Double) -> Unit,
    onReps: (Int) -> Unit,
    onCompleted: (Boolean) -> Unit,
    onType: (SetType) -> Unit,
    onCopyPrevious: () -> Unit,
    onSaveRecord: () -> Unit,
    onDelete: () -> Unit,
    onAddSegment: () -> Unit,
    onSegmentWeight: (Long, Double) -> Unit,
    onSegmentReps: (Long, Int) -> Unit,
    onDeleteSegment: (Long) -> Unit,
    /** Si no es null, se muestra el botón de discos junto al peso (barras y máquinas). */
    onPlates: (() -> Unit)? = null,
) {
    val rowColor = if (set.isCompleted) Green.copy(alpha = 0.10f) else Color.Transparent
    Column(Modifier.fillMaxWidth().background(rowColor, RoundedCornerShape(8.dp))) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SetLabel(label, set, previous != null, onType, onCopyPrevious, onSaveRecord, onDelete, Modifier.width(44.dp))
            Text(
                previous?.let { setSummary(it, unit, isTime) } ?: "—",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier
                    .weight(if (onPlates != null) 0.9f else 1.3f)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = previous != null && !set.isCompleted, onClickLabel = "Copiar la serie anterior") { onCopyPrevious() }
                    .padding(vertical = 12.dp),
            )
            if (onPlates != null) {
                IconButton(onClick = onPlates, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Rounded.Album, contentDescription = "Calcular con discos", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            NumberCell(
                key = "w${set.id}${unit.name}",
                initial = if (set.weightKg > 0) unit.format(set.weightKg, withUnit = false) else "",
                decimal = true,
                onValue = { onWeight(unit.toKg(parseDecimal(it) ?: 0.0)) },
                modifier = Modifier.weight(1f),
                externalValue = set.weightKg,
                format = { if (it > 0) unit.format(it, withUnit = false) else "" },
                description = "Peso de la serie $label",
            )
            Spacer(Modifier.width(6.dp))
            NumberCell(
                key = "r${set.id}",
                initial = if (set.reps > 0) set.reps.toString() else "",
                decimal = false,
                onValue = { onReps(it.toIntOrNull() ?: 0) },
                modifier = Modifier.weight(1f),
                externalValue = set.reps.toDouble(),
                format = { if (it > 0) it.toInt().toString() else "" },
                description = (if (isTime) "Segundos de la serie " else "Repeticiones de la serie ") + label,
            )
            CheckButton(
                checked = set.isCompleted,
                enabled = set.isCompleted || set.reps > 0,
                onChange = onCompleted,
            )
        }
        if (set.type == SetType.DROP || set.type == SetType.REST_PAUSE) {
            val stageName = if (set.type == SetType.DROP) "Drop" else "Pausa"
            segments.forEachIndexed { index, segment ->
                Row(
                    Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Spacer(Modifier.width(44.dp))
                    Text(
                        "↳ $stageName ${index + 1}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Purple,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1.3f),
                    )
                    NumberCell(
                        key = "sw${segment.id}${unit.name}",
                        initial = if (segment.weightKg > 0) unit.format(segment.weightKg, withUnit = false) else "",
                        decimal = true,
                        onValue = { onSegmentWeight(segment.id, unit.toKg(parseDecimal(it) ?: 0.0)) },
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(6.dp))
                    NumberCell(
                        key = "sr${segment.id}",
                        initial = if (segment.reps > 0) segment.reps.toString() else "",
                        decimal = false,
                        onValue = { onSegmentReps(segment.id, it.toIntOrNull() ?: 0) },
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { onDeleteSegment(segment.id) }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Quitar $stageName ${index + 1}", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            TextButton(onClick = onAddSegment, modifier = Modifier.padding(start = 40.dp)) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (set.type == SetType.DROP) "Agregar drop" else "Agregar pausa", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun SetLabel(
    label: String,
    set: WorkoutSetEntity,
    hasPrevious: Boolean,
    onType: (SetType) -> Unit,
    onCopyPrevious: () -> Unit,
    onSaveRecord: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier,
) {
    var open by remember { mutableStateOf(false) }
    val color = set.type.color()
    Box(modifier, contentAlignment = Alignment.Center) {
        // Número (o letra del tipo) con una flecha pequeña: indica que abre el menú de tipo de serie.
        Column(
            Modifier
                .size(width = 40.dp, height = 44.dp)
                .clip(RoundedCornerShape(8.dp))
                .background((color ?: MaterialTheme.colorScheme.surfaceContainerHigh).copy(alpha = if (color != null) 0.18f else 1f))
                .clickable(onClickLabel = "Tipo de serie y opciones") { open = true },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = color ?: MaterialTheme.colorScheme.onSurface,
            )
            Icon(
                Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp),
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Text(
                "Tipo de serie",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
            SetType.entries.forEach { type ->
                DropdownMenuItem(
                    text = { Text(type.label) },
                    leadingIcon = {
                        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                            Text(type.short.ifEmpty { "N" }, color = type.color() ?: MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
                        }
                    },
                    trailingIcon = { if (type == set.type) Icon(Icons.Rounded.Check, contentDescription = "Seleccionado") },
                    onClick = { open = false; onType(type) },
                )
            }
            HorizontalDivider()
            if (hasPrevious) {
                DropdownMenuItem(text = { Text("Igual que la vez pasada") }, onClick = { open = false; onCopyPrevious() })
            }
            if (set.reps > 0) {
                DropdownMenuItem(text = { Text("Guardar en récords") }, onClick = { open = false; onSaveRecord() })
            }
            DropdownMenuItem(
                text = { Text("Eliminar serie", color = MaterialTheme.colorScheme.error) },
                onClick = { open = false; onDelete() },
            )
        }
    }
}

/**
 * Campo numérico compacto. Conserva lo que el usuario escribe; si el valor cambia desde fuera
 * (p. ej. al copiar la serie anterior) se actualiza.
 */
@Composable
fun NumberCell(
    key: String,
    initial: String,
    decimal: Boolean,
    onValue: (String) -> Unit,
    modifier: Modifier = Modifier,
    externalValue: Double? = null,
    format: (Double) -> String = { "" },
    /** Nombre para el lector de pantalla (y las pruebas), p. ej. "Peso de la serie 1". */
    description: String? = null,
) {
    var text by remember(key) { mutableStateOf(initial) }
    // Sincroniza cambios externos sin pisar lo que el usuario está escribiendo.
    LaunchedEffect(key, externalValue) {
        if (externalValue != null) {
            val current = if (decimal) parseDecimal(text) ?: 0.0 else (text.toIntOrNull() ?: 0).toDouble()
            if (kotlin.math.abs(current - externalValue) > 0.001) text = format(externalValue)
        }
    }
    val pattern = if (decimal) Regex("^\\d{0,4}([.,]\\d{0,2})?$") else Regex("^\\d{0,4}$")
    BasicTextField(
        value = text,
        onValueChange = { new -> if (new.matches(pattern)) { text = new; onValue(new) } },
        singleLine = true,
        textStyle = MaterialTheme.typography.titleLarge.copy(fontFamily = com.ramon.gymtracker.ui.theme.Condensed, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(
            keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number,
            imeAction = ImeAction.Next,
        ),
        modifier = modifier.heightIn(min = 44.dp)
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier),
        decorationBox = { inner ->
            Box(
                Modifier.fillMaxWidth().heightIn(min = 44.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) {
                // Un guion tenue en vez de "0", para no confundirlo con un valor ya escrito.
                if (text.isEmpty()) Text("–", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.outline)
                inner()
            }
        },
    )
}

@Composable
private fun CheckButton(checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    val view = LocalView.current
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(
                    when {
                        checked -> Green
                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                )
                .clickable(enabled = enabled, onClickLabel = if (checked) "Desmarcar serie" else "Marcar serie como hecha") {
                    if (!checked) view.confirmHaptic()
                    onChange(!checked)
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Check,
                contentDescription = if (checked) "Serie hecha" else "Marcar serie como hecha",
                tint = when {
                    checked -> MaterialTheme.colorScheme.onSecondary
                    enabled -> MaterialTheme.colorScheme.onSurface
                    else -> MaterialTheme.colorScheme.outline
                },
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** Barra de descanso: cuenta regresiva, ±15 s y saltar. Vibra al terminar. */
@Composable
fun RestTimerBar(rest: RestState?, onAdjust: (Int) -> Unit, onStop: () -> Unit) {
    if (rest == null) return
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val context = LocalContext.current
    LaunchedEffect(rest) {
        while (true) {
            now = System.currentTimeMillis()
            if (now >= rest.endsAt) {
                val vibrator = context.getSystemService(VibratorManager::class.java)?.defaultVibrator
                vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 250, 150, 250), -1))
                onStop()
                break
            }
            delay(250)
        }
    }
    val remaining = ((rest.endsAt - now) / 1000).coerceAtLeast(0).toInt()
    val progress = (remaining / rest.totalSeconds.toFloat()).coerceIn(0f, 1f)
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(3.dp),
                color = Blue,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                drawStopIndicator = {},
            )
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Descanso", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        "%d:%02d".format(remaining / 60, remaining % 60),
                        style = com.ramon.gymtracker.ui.theme.StatNumberStyle,
                        fontWeight = FontWeight.Bold,
                    )
                }
                TextButton(onClick = { onAdjust(-15) }) { Text("−15 s") }
                TextButton(onClick = { onAdjust(15) }) { Text("+15 s") }
                TextButton(onClick = onStop) { Text("Saltar") }
            }
        }
    }
}

/** Tiempo transcurrido desde [startedAt], actualizado cada segundo. */
@Composable
fun elapsedLabel(startedAt: Long): String {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            now = System.currentTimeMillis()
        }
    }
    val totalSeconds = ((now - startedAt) / 1000).coerceAtLeast(0)
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

/** Indicador redondo de estado de un ejercicio en la lista. */
@Composable
fun ExerciseStatus(done: Int, total: Int) {
    val complete = total > 0 && done == total
    Box(
        Modifier
            .size(30.dp)
            .background(
                when {
                    complete -> Green
                    done > 0 -> Green.copy(alpha = 0.18f)
                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                },
                CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (complete) {
            Icon(Icons.Rounded.Check, contentDescription = "Completado", tint = MaterialTheme.colorScheme.onSecondary, modifier = Modifier.size(18.dp))
        } else {
            Text(
                "$done/$total",
                style = MaterialTheme.typography.labelSmall,
                color = if (done > 0) Green else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Barra inferior con navegación y espacio para el descanso. */
@Composable
fun WorkoutBottomArea(rest: RestState?, onAdjust: (Int) -> Unit, onStop: () -> Unit, content: @Composable () -> Unit = {}) {
    Column(Modifier.navigationBarsPadding()) {
        RestTimerBar(rest, onAdjust, onStop)
        content()
    }
}

/** Pantallas que piden mantener la pantalla encendida; se cuenta para no apagarla al pasar de una a otra. */
private object ScreenOnRequests { var count = 0 }

/** Mantiene la pantalla encendida mientras este composable esté visible y [enabled] sea true. */
@Composable
fun KeepScreenOn(enabled: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, enabled) {
        if (!enabled) return@DisposableEffect onDispose {}
        ScreenOnRequests.count++
        view.keepScreenOn = true
        onDispose {
            ScreenOnRequests.count--
            view.keepScreenOn = ScreenOnRequests.count > 0
        }
    }
}

/** Vibración corta de confirmación (marcar una serie, etc.). */
fun android.view.View.confirmHaptic() {
    performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM)
}

/**
 * Barra de acción del ejercicio, en la zona del pulgar: ejercicio anterior, acción principal
 * (marcar la siguiente serie o pasar al siguiente ejercicio) y ejercicio siguiente.
 */
@Composable
fun SessionActionBar(
    primaryText: String,
    primaryEnabled: Boolean,
    hint: String?,
    onPrimary: () -> Unit,
    hasPrevious: Boolean,
    hasNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    val view = LocalView.current
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
            if (hint != null) {
                Text(
                    hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPrevious, enabled = hasPrevious, modifier = Modifier.size(52.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Ejercicio anterior")
                }
                Button(
                    onClick = { view.confirmHaptic(); onPrimary() },
                    enabled = primaryEnabled,
                    colors = ButtonDefaults.buttonColors(containerColor = Green, contentColor = MaterialTheme.colorScheme.onSecondary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).height(52.dp),
                ) {
                    Text(primaryText, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                }
                IconButton(onClick = onNext, enabled = hasNext, modifier = Modifier.size(52.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Siguiente ejercicio")
                }
            }
        }
    }
}

/**
 * Aviso breve de nuevo récord de peso (1.20.0): baja desde arriba en verde, vibra y se va solo a los
 * pocos segundos o al tocarlo.
 */
@Composable
fun RecordBanner(
    event: RecordEvent?,
    unit: WeightUnit,
    modifier: Modifier = Modifier,
    onDone: () -> Unit,
) {
    val view = androidx.compose.ui.platform.LocalView.current
    var last by remember { mutableStateOf<RecordEvent?>(null) }
    LaunchedEffect(event) {
        if (event != null) {
            last = event
            view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
            kotlinx.coroutines.delay(3_500)
            onDone()
        }
    }
    androidx.compose.animation.AnimatedVisibility(
        visible = event != null,
        modifier = modifier,
        enter = androidx.compose.animation.slideInVertically { -it } + androidx.compose.animation.fadeIn(),
        exit = androidx.compose.animation.slideOutVertically { -it } + androidx.compose.animation.fadeOut(),
    ) {
        val shown = event ?: last ?: return@AnimatedVisibility
        androidx.compose.material3.Surface(
            onClick = onDone,
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = RoundedCornerShape(16.dp),
            shadowElevation = 8.dp,
            modifier = Modifier.fillMaxWidth().padding(12.dp),
        ) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(androidx.compose.material.icons.Icons.Rounded.EmojiEvents, contentDescription = null, modifier = Modifier.size(32.dp))
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Nuevo récord", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "${shown.exerciseName}: ${unit.format(shown.weightKg)} (antes ${unit.format(shown.previousKg)})",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}
