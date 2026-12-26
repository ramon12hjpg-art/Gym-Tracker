package com.ramon.gymtracker.ui.training

import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Button
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.NotificationsActive
import com.ramon.gymtracker.ui.components.exercisePhoto
import androidx.compose.material.icons.rounded.SwapVert
import com.ramon.gymtracker.ui.components.ReorderDialog
import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import com.ramon.gymtracker.data.RestNotifier
import com.ramon.gymtracker.domain.formatLong
import com.ramon.gymtracker.domain.toLocalDate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ramon.gymtracker.data.catalog.Equipment
import com.ramon.gymtracker.data.db.WorkoutExerciseWithSets
import com.ramon.gymtracker.data.model.ExerciseType
import com.ramon.gymtracker.domain.countLabel
import com.ramon.gymtracker.ui.appViewModel
import com.ramon.gymtracker.ui.components.ConfirmDialog
import com.ramon.gymtracker.ui.components.ExerciseThumb
import com.ramon.gymtracker.ui.components.GymTopBar
import com.ramon.gymtracker.ui.theme.Green
import com.ramon.gymtracker.ui.theme.Purple

/** Bloque de la lista: un ejercicio suelto o una superserie con sus miembros. */
private data class WorkoutBlock(val supersetGroup: Int?, val items: List<WorkoutExerciseWithSets>)

private fun blocksOf(exercises: List<WorkoutExerciseWithSets>): List<WorkoutBlock> {
    val emitted = mutableSetOf<Int>()
    return exercises.mapNotNull { item ->
        val group = item.exercise.supersetGroup
        when {
            group == null -> WorkoutBlock(null, listOf(item))
            group in emitted -> null
            else -> {
                emitted += group
                WorkoutBlock(group, exercises.filter { it.exercise.supersetGroup == group })
            }
        }
    }
}

/**
 * Pantalla principal del entrenamiento en curso: lista de ejercicios con estado y último
 * rendimiento. Cada ejercicio abre su pantalla de registro.
 */
@Composable
fun ActiveWorkoutScreen(
    onBack: () -> Unit,
    onOpenExercise: (Long) -> Unit,
    onFinished: (Long) -> Unit,
    editWorkoutId: Long? = null,
    onDeleted: () -> Unit = onBack,
) {
    val viewModel = appViewModel { c, _ -> ActiveWorkoutViewModel(c, editWorkoutId) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val allExercises by viewModel.allExercises.collectAsStateWithLifecycle()
    val finishResult by viewModel.finishResult.collectAsStateWithLifecycle()
    val rest by viewModel.rest.collectAsStateWithLifecycle()

    var showAddSheet by rememberSaveable { mutableStateOf(false) }
    var showFinishDialog by rememberSaveable { mutableStateOf(false) }
    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }
    var showSupersetDialog by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var showEmptyEditDialog by rememberSaveable { mutableStateOf(false) }
    val editing = viewModel.isEditing
    val context = LocalContext.current

    KeepScreenOn(state.keepScreenOn && !editing && state.workout != null)
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    var explainNotifications by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.loaded) {
        // Una sola vez: para avisar del fin del descanso cuando estás en otra app. Antes de la
        // ventana del sistema se explica para qué sirve.
        if (state.loaded && !editing && state.restAlert && !state.notificationsAsked && !RestNotifier.canNotify(context)) {
            viewModel.markNotificationsAsked()
            explainNotifications = true
        }
    }
    if (explainNotifications) {
        AlertDialog(
            onDismissRequest = { explainNotifications = false },
            icon = { Icon(Icons.Rounded.NotificationsActive, contentDescription = null) },
            title = { Text("Aviso de fin del descanso") },
            text = { Text("Si sales de la app entre series, te avisamos cuando termine el descanso. Solo se usa para eso.") },
            confirmButton = {
                TextButton(onClick = { explainNotifications = false; notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                    Text("Permitir avisos")
                }
            },
            dismissButton = { TextButton(onClick = { explainNotifications = false }) { Text("Ahora no") } },
        )
    }
    // Al salir de la edición se quitan las series sin marcar; si no queda ninguna, se pregunta.
    val doneEditing = {
        viewModel.finishEditing { remaining -> if (remaining == 0) showEmptyEditDialog = true else onBack() }
    }
    BackHandler(enabled = editing) { doneEditing() }

    LaunchedEffect(state.loaded, state.workout, finishResult) {
        if (finishResult == FinishResult.Discarded || (state.loaded && state.workout == null && finishResult == null)) onBack()
    }
    (finishResult as? FinishResult.Saved)?.let { saved -> LaunchedEffect(saved) { onFinished(saved.workoutId) } }

    val workout = state.workout
    var showReorder by remember { mutableStateOf(false) }
    if (showReorder) {
        // Las superseries se mueven juntas para no separar sus ejercicios.
        ReorderDialog(
            title = "Reordenar ejercicios",
            items = blocksOf(state.exercises),
            label = { block -> block.items.joinToString(" + ") { it.exercise.exerciseName } },
            sublabel = { block -> if (block.items.size > 1) "Superserie" else block.items.first().exercise.muscleGroup.displayName },
            onDismiss = { showReorder = false },
            onSave = { blocks ->
                viewModel.reorderExercises(blocks.flatMap { b -> b.items.map { it.exercise.id } })
                showReorder = false
            },
        )
    }
    Scaffold(
        topBar = {
            GymTopBar(
                title = if (editing) "Editar entrenamiento" else "Entrenamiento",
                subtitle = workout?.let { if (editing) it.workout.startedAt.toLocalDate().formatLong() else elapsedLabel(it.workout.startedAt) },
                onBack = if (editing) doneEditing else onBack,
                actions = {
                    if (editing) {
                        TextButton(onClick = doneEditing, enabled = workout != null) {
                            Text("Listo", color = Green, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        TextButton(onClick = { showFinishDialog = true }, enabled = workout != null) {
                            Text("Finalizar", color = Green, fontWeight = FontWeight.Bold)
                        }
                    }
                    IconButton(onClick = { menuOpen = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = "Más opciones") }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Reordenar ejercicios") },
                            leadingIcon = { Icon(Icons.Rounded.SwapVert, contentDescription = null) },
                            enabled = state.exercises.size >= 2,
                            onClick = { menuOpen = false; showReorder = true },
                        )
                        DropdownMenuItem(
                            text = { Text("Crear superserie") },
                            leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null) },
                            enabled = state.exercises.count { it.exercise.supersetGroup == null } >= 2,
                            onClick = { menuOpen = false; showSupersetDialog = true },
                        )
                        if (!editing) {
                            DropdownMenuItem(
                                text = { Text("Descartar entrenamiento", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                onClick = { menuOpen = false; showDiscardDialog = true },
                            )
                        }
                    }
                },
            )
        },
        bottomBar = { WorkoutBottomArea(if (editing) null else rest, viewModel::adjustRest, viewModel::stopRest) },
    ) { padding ->
        if (workout == null) return@Scaffold
        val blocks = blocksOf(state.exercises)
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
            item {
                val total = state.exercises.size
                val done = state.exercises.count { it.isDone }
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(
                        when {
                            editing -> "Corrige pesos y repeticiones o agrega lo que faltó. Las series sin marcar se quitarán al terminar."
                            total == 0 -> "Agrega el primer ejercicio"
                            else -> "$done de ${countLabel(total, "ejercicio", "ejercicios")} completados"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!editing && total > 0) {
                        val progress by animateFloatAsState(done / total.toFloat(), label = "avance")
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth().height(6.dp),
                            color = Green,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            strokeCap = StrokeCap.Round,
                            drawStopIndicator = {},
                        )
                    }
                }
            }
            blocks.forEach { block ->
                if (block.supersetGroup != null) {
                    item(key = "ss${block.supersetGroup}") {
                        Row(Modifier.padding(start = 16.dp, top = 12.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Link, contentDescription = null, tint = Purple, modifier = Modifier.padding(end = 6.dp))
                            Text("SUPERSERIE", style = MaterialTheme.typography.labelMedium, color = Purple, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                items(block.items, key = { it.exercise.id }) { item ->
                    WorkoutExerciseRow(
                        item = item,
                        inSuperset = block.supersetGroup != null,
                        // Al editar no hay "última vez": sería este mismo entrenamiento.
                        lastSummary = if (editing) null else state.lastTime[item.exercise.exerciseId].orEmpty()
                            .joinToString("  ·  ") { setSummary(it, state.unit, item.exercise.exerciseType == ExerciseType.TIME) },
                        equipment = Equipment.fromNameOrNull(state.library[item.exercise.exerciseId]?.equipment)?.label,
                        thumb = { ExerciseThumb(viewModel.catalogFor(item), item.exercise.muscleGroup, 52.dp, photo = exercisePhoto(state.library[item.exercise.exerciseId])) },
                        onClick = { onOpenExercise(item.exercise.id) },
                    )
                }
            }
            item {
                OutlinedButton(
                    onClick = { showAddSheet = true },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp).height(48.dp),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Agregar ejercicio")
                }
                // Finalizar también al final de la lista, donde llega el pulgar (el de arriba se queda).
                if (!editing && state.exercises.isNotEmpty()) {
                    Button(
                        onClick = { showFinishDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = Green, contentColor = MaterialTheme.colorScheme.onSecondary),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(52.dp),
                    ) {
                        Icon(Icons.Rounded.Flag, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Finalizar entrenamiento", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }

    if (showAddSheet) {
        ExerciseSearchSheet(exercises = allExercises, onSelect = viewModel::addExercise, onDismiss = { showAddSheet = false })
    }
    if (showSupersetDialog) {
        SupersetDialog(
            candidates = state.exercises.filter { it.exercise.supersetGroup == null },
            onConfirm = { ids -> viewModel.linkSuperset(ids); showSupersetDialog = false },
            onDismiss = { showSupersetDialog = false },
        )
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
    if (showEmptyEditDialog) {
        ConfirmDialog(
            title = "Sin series",
            message = "Este entrenamiento ya no tiene series marcadas. ¿Quieres eliminarlo del historial? Si no, sigue editando y marca al menos una.",
            confirmText = "Eliminar",
            destructive = true,
            onConfirm = { showEmptyEditDialog = false; viewModel.deleteEditedWorkout(onDeleted) },
            onDismiss = { showEmptyEditDialog = false },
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
}

@Composable
private fun WorkoutExerciseRow(
    item: WorkoutExerciseWithSets,
    inSuperset: Boolean,
    lastSummary: String?,
    equipment: String?,
    thumb: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = if (inSuperset) 0.dp else 16.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (inSuperset) {
            Box(Modifier.padding(start = 16.dp, end = 12.dp).width(3.dp).height(64.dp).background(Purple))
        }
        Row(Modifier.weight(1f).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            thumb()
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(item.exercise.exerciseName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(item.exercise.muscleGroup.displayName, equipment).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (lastSummary != null) Text(
                    if (lastSummary.isEmpty()) "Sin registro anterior" else "Última: $lastSummary",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (lastSummary.isEmpty()) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.tertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            ExerciseStatus(done = item.sets.count { it.isCompleted }, total = item.sets.size)
        }
    }
    HorizontalDivider(Modifier.padding(start = 80.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun SupersetDialog(candidates: List<WorkoutExerciseWithSets>, onConfirm: (List<Long>) -> Unit, onDismiss: () -> Unit) {
    val selected = remember { mutableStateListOf<Long>() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Crear superserie") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "Elige 2 o más ejercicios para alternarlos sin descanso entre ellos.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                candidates.forEach { item ->
                    val id = item.exercise.id
                    Row(
                        Modifier.fillMaxWidth().clickable { if (id in selected) selected.remove(id) else selected.add(id) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = id in selected, onCheckedChange = { if (it) selected.add(id) else selected.remove(id) })
                        Text(item.exercise.exerciseName, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(candidates.map { it.exercise.id }.filter { it in selected }) }, enabled = selected.size >= 2) {
                Text("Crear")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
