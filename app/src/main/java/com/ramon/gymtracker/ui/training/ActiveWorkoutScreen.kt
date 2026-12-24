package com.ramon.gymtracker.ui.training

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ramon.gymtracker.data.db.WorkoutExerciseWithSets
import com.ramon.gymtracker.data.db.WorkoutSetEntity
import com.ramon.gymtracker.data.model.ExerciseType
import com.ramon.gymtracker.domain.NewRecord
import com.ramon.gymtracker.domain.WeightUnit
import com.ramon.gymtracker.domain.countLabel
import com.ramon.gymtracker.domain.formatSeconds
import com.ramon.gymtracker.domain.parseDecimal
import com.ramon.gymtracker.ui.appViewModel
import com.ramon.gymtracker.ui.components.ConfirmDialog
import com.ramon.gymtracker.ui.components.GymCard
import com.ramon.gymtracker.ui.components.GymTopBar
import com.ramon.gymtracker.ui.components.MuscleTag
import com.ramon.gymtracker.ui.components.ScreenPadding
import com.ramon.gymtracker.ui.theme.Amber
import kotlinx.coroutines.delay

@Composable
fun ActiveWorkoutScreen(onBack: () -> Unit, onFinished: (Long) -> Unit) {
    val viewModel = appViewModel { c, _ ->
        ActiveWorkoutViewModel(c.database.workoutDao(), c.database.exerciseDao(), c.settingsRepository, c.workoutRepository)
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val allExercises by viewModel.allExercises.collectAsStateWithLifecycle()
    val finishResult by viewModel.finishResult.collectAsStateWithLifecycle()

    var showAddSheet by rememberSaveable { mutableStateOf(false) }
    var showFinishDialog by rememberSaveable { mutableStateOf(false) }
    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }

    // Si no hay entrenamiento en curso (p. ej. se descartó), volver.
    LaunchedEffect(state.loaded, state.workout, finishResult) {
        if (finishResult == FinishResult.Discarded || (state.loaded && state.workout == null && finishResult == null)) onBack()
    }

    val workout = state.workout
    Scaffold(
        topBar = {
            GymTopBar(
                title = workout?.let { elapsedLabel(it.workout.startedAt) } ?: "Entrenamiento",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { menuOpen = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = "Más opciones") }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Descartar entrenamiento") },
                            leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null) },
                            onClick = { menuOpen = false; showDiscardDialog = true },
                        )
                    }
                },
            )
        },
        bottomBar = {
            if (workout != null) {
                Column(Modifier.navigationBarsPadding().padding(16.dp)) {
                    Button(onClick = { showFinishDialog = true }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                        Icon(Icons.Rounded.Check, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Finalizar entrenamiento")
                    }
                }
            }
        },
    ) { padding ->
        if (workout == null) return@Scaffold
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = ScreenPadding,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    "Marca ✓ cada serie al terminarla. Todo se guarda automáticamente.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(workout.sortedExercises, key = { it.exercise.id }) { item ->
                ExerciseLogCard(
                    item = item,
                    unit = state.unit,
                    lastTime = state.lastTime[item.exercise.exerciseId].orEmpty(),
                    viewModel = viewModel,
                )
            }
            item {
                OutlinedButton(onClick = { showAddSheet = true }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Agregar ejercicio")
                }
            }
        }
    }

    if (showAddSheet) {
        ExerciseSearchSheet(exercises = allExercises, onSelect = viewModel::addExercise, onDismiss = { showAddSheet = false })
    }
    if (showFinishDialog) {
        val completed = state.completedSetCount
        ConfirmDialog(
            title = "Finalizar entrenamiento",
            message = if (completed == 0) {
                "No has marcado ninguna serie como hecha, así que el entrenamiento se descartará."
            } else {
                "Se guardarán ${countLabel(completed, "serie marcada", "series marcadas")}. Las series sin marcar no se guardarán."
            },
            confirmText = if (completed == 0) "Descartar" else "Finalizar",
            destructive = completed == 0,
            onConfirm = viewModel::finish,
            onDismiss = { showFinishDialog = false },
        )
    }
    if (showDiscardDialog) {
        ConfirmDialog(
            title = "Descartar entrenamiento",
            message = "Se eliminará el entrenamiento en curso y sus series. Esta acción no se puede deshacer.",
            confirmText = "Descartar",
            destructive = true,
            onConfirm = viewModel::discard,
            onDismiss = { showDiscardDialog = false },
        )
    }
    (finishResult as? FinishResult.Saved)?.let { saved ->
        if (saved.records.isEmpty()) {
            LaunchedEffect(saved) { onFinished(saved.workoutId) }
        } else {
            NewRecordsDialog(records = saved.records, unit = state.unit, onDismiss = { onFinished(saved.workoutId) })
        }
    }
}

@Composable
private fun elapsedLabel(startedAt: Long): String {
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

@Composable
private fun ExerciseLogCard(
    item: WorkoutExerciseWithSets,
    unit: WeightUnit,
    lastTime: List<WorkoutSetEntity>,
    viewModel: ActiveWorkoutViewModel,
) {
    val exercise = item.exercise
    val sets = item.sortedSets
    val isTime = exercise.exerciseType == ExerciseType.TIME
    var menuOpen by remember { mutableStateOf(false) }

    GymCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(exercise.exerciseName, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                MuscleTag(exercise.muscleGroup)
            }
            IconButton(onClick = { menuOpen = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = "Opciones del ejercicio") }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text("Quitar del entrenamiento") },
                    leadingIcon = { Icon(Icons.Rounded.Close, contentDescription = null) },
                    onClick = { menuOpen = false; viewModel.removeExercise(exercise.id) },
                )
            }
        }
        if (lastTime.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.History, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    "La última vez: " + lastTime.joinToString(" · ") { setSummary(it, unit, isTime) },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            HeaderText("Serie", Modifier.width(44.dp))
            HeaderText("Peso (${unit.label})", Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            HeaderText(if (isTime) "Segundos" else "Reps", Modifier.weight(1f))
            Spacer(Modifier.width(96.dp))
        }
        sets.forEachIndexed { index, set ->
            SetRow(
                number = index + 1,
                set = set,
                unit = unit,
                onWeightChange = { viewModel.updateWeight(set.id, it) },
                onRepsChange = { viewModel.updateReps(set.id, it) },
                onCompletedChange = { viewModel.setCompleted(set.id, it) },
                onDelete = { viewModel.deleteSet(set.id) },
            )
        }
        TextButton(onClick = { viewModel.addSet(exercise.id, sets.lastOrNull()) }) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Spacer(Modifier.width(4.dp))
            Text("Agregar serie")
        }
    }
}

@Composable
private fun HeaderText(text: String, modifier: Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier,
    )
}

fun setSummary(set: WorkoutSetEntity, unit: WeightUnit, isTime: Boolean): String {
    val amount = if (isTime) formatSeconds(set.reps) else "${set.reps}"
    return if (set.weightKg > 0) "${unit.format(set.weightKg)} × $amount" else if (isTime) amount else "$amount reps"
}

@Composable
private fun SetRow(
    number: Int,
    set: WorkoutSetEntity,
    unit: WeightUnit,
    onWeightChange: (Double) -> Unit,
    onRepsChange: (Int) -> Unit,
    onCompletedChange: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    // Texto local: la base guarda el valor, pero el campo conserva lo que el usuario escribe.
    var weightText by remember(set.id, unit) {
        mutableStateOf(if (set.weightKg > 0) unit.format(set.weightKg, withUnit = false) else "")
    }
    var repsText by remember(set.id) { mutableStateOf(if (set.reps > 0) set.reps.toString() else "") }
    val rowColor by animateColorAsState(
        if (set.isCompleted) MaterialTheme.colorScheme.secondary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceContainer,
        label = "setRowColor",
    )
    val fieldColors = OutlinedTextFieldDefaults.colors(
        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .background(rowColor, RoundedCornerShape(12.dp))
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("$number", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.width(44.dp))
        OutlinedTextField(
            value = weightText,
            onValueChange = { new ->
                if (new.matches(Regex("^\\d{0,4}([.,]\\d{0,2})?$"))) {
                    weightText = new
                    onWeightChange(unit.toKg(parseDecimal(new) ?: 0.0))
                }
            },
            placeholder = { Text("0", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.Center),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            colors = fieldColors,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        OutlinedTextField(
            value = repsText,
            onValueChange = { new ->
                if (new.length <= 4 && new.all(Char::isDigit)) {
                    repsText = new
                    onRepsChange(new.toIntOrNull() ?: 0)
                }
            },
            placeholder = { Text("0", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.Center),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            colors = fieldColors,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        FilledIconToggleButton(
            checked = set.isCompleted,
            onCheckedChange = onCompletedChange,
            enabled = set.isCompleted || (repsText.toIntOrNull() ?: 0) > 0,
            colors = IconButtonDefaults.filledIconToggleButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                checkedContainerColor = MaterialTheme.colorScheme.secondary,
                checkedContentColor = MaterialTheme.colorScheme.onSecondary,
            ),
        ) {
            Icon(Icons.Rounded.Check, contentDescription = if (set.isCompleted) "Serie hecha" else "Marcar serie como hecha")
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar serie", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun NewRecordsDialog(records: List<NewRecord>, unit: WeightUnit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = Amber, modifier = Modifier.size(48.dp)) },
        title = { Text(if (records.size == 1) "¡Nuevo récord personal!" else "¡${records.size} nuevos récords personales!") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                records.forEach { record ->
                    val detail = when (record) {
                        is NewRecord.Weight -> "${unit.format(record.weightKg)} × ${record.reps}"
                        is NewRecord.RepsAtWeight -> "${record.reps} reps con ${unit.format(record.weightKg)}"
                        is NewRecord.Duration -> formatSeconds(record.seconds)
                    }
                    Text("${record.exerciseName}: $detail", style = MaterialTheme.typography.bodyLarge)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("¡Genial!") } },
    )
}
