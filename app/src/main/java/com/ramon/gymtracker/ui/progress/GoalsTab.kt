package com.ramon.gymtracker.ui.progress

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import com.ramon.gymtracker.data.db.ExerciseEntity
import com.ramon.gymtracker.data.db.GoalEntity
import com.ramon.gymtracker.data.db.GoalType
import com.ramon.gymtracker.domain.GoalWithProgress
import com.ramon.gymtracker.domain.WeightUnit
import com.ramon.gymtracker.domain.formatNumber
import com.ramon.gymtracker.domain.parseDecimal
import com.ramon.gymtracker.ui.components.ConfirmDialog
import com.ramon.gymtracker.ui.components.DecimalField
import com.ramon.gymtracker.ui.components.EmptyState
import com.ramon.gymtracker.ui.components.GymCard
import com.ramon.gymtracker.ui.components.ScreenPadding
import com.ramon.gymtracker.ui.training.ExerciseSearchSheet
import kotlin.math.roundToInt

@Composable
fun GoalsTab(state: ProgressUiState, viewModel: ProgressViewModel, onAdd: () -> Unit) {
    var toDelete by remember { mutableStateOf<GoalEntity?>(null) }
    var toUpdate by remember { mutableStateOf<GoalEntity?>(null) }

    LazyColumn(contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (state.goals.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Rounded.Flag,
                    title = "Define tus objetivos",
                    message = "Metas de peso corporal o de un ejercicio se actualizan solas con tus registros. " +
                        "También puedes crear metas personales.",
                    action = { OutlinedButton(onClick = onAdd) { Text("Nuevo objetivo") } },
                )
            }
        }
        items(state.goals, key = { it.goal.id }) { item ->
            GoalCard(item, state.unit, onDelete = { toDelete = item.goal }, onUpdate = { toUpdate = item.goal })
        }
        item { Spacer(Modifier.height(72.dp)) }
    }

    toDelete?.let { goal ->
        ConfirmDialog(
            title = "Eliminar objetivo",
            message = "Se eliminará \"${goal.title}\".",
            confirmText = "Eliminar",
            destructive = true,
            onConfirm = { viewModel.deleteGoal(goal) },
            onDismiss = { toDelete = null },
        )
    }
    toUpdate?.let { goal ->
        UpdateCustomGoalDialog(goal, onDismiss = { toUpdate = null }, onSave = { viewModel.updateCustomGoalProgress(goal, it) })
    }
}

private fun GoalEntity.formatValue(value: Double, unit: WeightUnit): String = when (type) {
    GoalType.CUSTOM -> formatNumber(value) + (customUnit?.let { " $it" } ?: "")
    else -> unit.format(value)
}

@Composable
private fun GoalCard(item: GoalWithProgress, unit: WeightUnit, onDelete: () -> Unit, onUpdate: () -> Unit) {
    val goal = item.goal
    val animated by animateFloatAsState(item.progress, label = "goalProgress")
    val color = goalColor(item.isCompleted)
    GymCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    when (goal.type) {
                        GoalType.BODY_WEIGHT -> "Peso corporal"
                        GoalType.EXERCISE -> "Ejercicio"
                        GoalType.CUSTOM -> "Meta personal"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(goal.title, style = MaterialTheme.typography.titleMedium)
            }
            if (item.isCompleted) Icon(Icons.Rounded.CheckCircle, contentDescription = "Completado", tint = color)
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar objetivo", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(10.dp))
        LinearProgressIndicator(
            progress = { animated },
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            strokeCap = StrokeCap.Round,
            modifier = Modifier.fillMaxWidth().height(10.dp),
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            val current = item.currentValue?.let { goal.formatValue(it, unit) } ?: "—"
            Text(
                "$current → ${goal.formatValue(goal.targetValue, unit)}",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            Text("${(item.progress * 100).roundToInt()} %", style = MaterialTheme.typography.titleMedium, color = color)
        }
        Text(
            "Inicio: ${goal.formatValue(goal.startValue, unit)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (goal.type == GoalType.CUSTOM) {
            TextButton(onClick = onUpdate) { Text("Actualizar progreso") }
        }
    }
}

@Composable
private fun UpdateCustomGoalDialog(goal: GoalEntity, onDismiss: () -> Unit, onSave: (Double) -> Unit) {
    var value by rememberSaveable { mutableStateOf(goal.manualCurrent?.let { formatNumber(it) } ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(goal.title) },
        text = { DecimalField(value, { value = it }, "Valor actual", suffix = goal.customUnit) },
        confirmButton = {
            val parsed = parseDecimal(value)
            TextButton(enabled = parsed != null, onClick = { onSave(parsed!!); onDismiss() }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
fun GoalDialog(state: ProgressUiState, viewModel: ProgressViewModel, onDismiss: () -> Unit) {
    var type by rememberSaveable { mutableStateOf(GoalType.BODY_WEIGHT) }
    var target by rememberSaveable { mutableStateOf("") }
    var title by rememberSaveable { mutableStateOf("") }
    var start by rememberSaveable { mutableStateOf("") }
    var customUnit by rememberSaveable { mutableStateOf("") }
    var exerciseId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showExerciseSheet by remember { mutableStateOf(false) }
    val unit = state.unit
    val exercise: ExerciseEntity? = state.exercises.firstOrNull { it.id == exerciseId }
    val targetValue = parseDecimal(target)

    val canSave = when (type) {
        GoalType.BODY_WEIGHT -> state.latestWeightKg != null && targetValue != null && targetValue > 0
        GoalType.EXERCISE -> exercise != null && targetValue != null && targetValue > 0
        GoalType.CUSTOM -> title.isNotBlank() && targetValue != null && parseDecimal(start) != null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nuevo objetivo") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val options = listOf(GoalType.BODY_WEIGHT to "Peso", GoalType.EXERCISE to "Ejercicio", GoalType.CUSTOM to "Personal")
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    options.forEachIndexed { index, (option, label) ->
                        SegmentedButton(
                            selected = type == option,
                            onClick = { type = option },
                            shape = SegmentedButtonDefaults.itemShape(index, options.size),
                        ) { Text(label) }
                    }
                }
                when (type) {
                    GoalType.BODY_WEIGHT -> {
                        val latest = state.latestWeightKg
                        if (latest == null) {
                            Text(
                                "Primero registra tu peso actual en la pestaña Cuerpo.",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        } else {
                            Text("Peso actual: ${unit.format(latest)}", style = MaterialTheme.typography.bodyMedium)
                            DecimalField(target, { target = it }, "Peso objetivo", suffix = unit.label)
                        }
                    }
                    GoalType.EXERCISE -> {
                        OutlinedButton(onClick = { showExerciseSheet = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(exercise?.name ?: "Elegir ejercicio")
                        }
                        exercise?.let { ex ->
                            val best = state.maxWeightByExercise[ex.id]
                            Text(
                                best?.let { "Mejor marca actual: ${unit.format(it)}" } ?: "Aún no tienes registros de este ejercicio.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        DecimalField(target, { target = it }, "Peso objetivo", suffix = unit.label)
                    }
                    GoalType.CUSTOM -> {
                        OutlinedTextField(title, { title = it.take(50) }, label = { Text("Meta") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(customUnit, { customUnit = it.take(12) }, label = { Text("Unidad (opcional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        DecimalField(start, { start = it }, "Valor inicial")
                        DecimalField(target, { target = it }, "Valor objetivo")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = canSave, onClick = {
                val t = targetValue ?: return@TextButton
                when (type) {
                    GoalType.BODY_WEIGHT -> viewModel.addBodyWeightGoal(unit.toKg(t))
                    GoalType.EXERCISE -> exercise?.let { viewModel.addExerciseGoal(it, unit.toKg(t)) }
                    GoalType.CUSTOM -> viewModel.addCustomGoal(title.trim(), parseDecimal(start) ?: 0.0, t, customUnit.trim())
                }
                onDismiss()
            }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )

    if (showExerciseSheet) {
        ExerciseSearchSheet(
            exercises = state.exercises,
            onSelect = { exerciseId = it.id },
            onDismiss = { showExerciseSheet = false },
        )
    }
}
