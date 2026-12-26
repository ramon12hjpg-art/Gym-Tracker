package com.ramon.gymtracker.ui.training

import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.AnimatedVisibility
import com.ramon.gymtracker.ui.components.exercisePhoto
import coil3.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import com.ramon.gymtracker.domain.PlateLoad
import com.ramon.gymtracker.data.db.WorkoutSetEntity
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.foundation.clickable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ramon.gymtracker.data.catalog.CatalogExercise
import com.ramon.gymtracker.data.catalog.Equipment
import com.ramon.gymtracker.data.catalog.MuscleLabels
import com.ramon.gymtracker.data.db.WorkoutExerciseWithSets
import com.ramon.gymtracker.data.model.ExerciseType
import com.ramon.gymtracker.domain.setLabels
import com.ramon.gymtracker.ui.appViewModel
import com.ramon.gymtracker.ui.components.ExerciseDemo
import com.ramon.gymtracker.ui.components.GymTopBar
import com.ramon.gymtracker.ui.components.MuscleMap
import com.ramon.gymtracker.ui.theme.Green
import com.ramon.gymtracker.ui.theme.Purple
import kotlinx.coroutines.launch

/**
 * Registro de un ejercicio. Se desliza entre los ejercicios del entrenamiento; en una superserie,
 * al marcar una serie pasa al siguiente ejercicio del grupo y el descanso empieza al cerrar la ronda.
 */
@Composable
fun ExerciseSessionScreen(
    startId: Long,
    onBack: () -> Unit,
    editWorkoutId: Long? = null,
    onOpenProgress: (Long) -> Unit = {},
) {
    val viewModel = appViewModel { c, _ -> ActiveWorkoutViewModel(c, editWorkoutId) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val rest by viewModel.rest.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val record by viewModel.record.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); viewModel.messageShown() } }

    LaunchedEffect(state.loaded, state.workout) { if (state.loaded && state.workout == null) onBack() }
    KeepScreenOn(state.keepScreenOn && !viewModel.isEditing && state.workout != null)
    val exercises = state.exercises
    if (exercises.isEmpty()) {
        Scaffold(topBar = { GymTopBar("Ejercicio", onBack = onBack) }) { Box(Modifier.padding(it)) }
        return
    }
    val initialPage = exercises.indexOfFirst { it.exercise.id == startId }.coerceAtLeast(0)
    val pager = rememberPagerState(initialPage = initialPage) { exercises.size }
    val scope = rememberCoroutineScope()
    val current = exercises.getOrNull(pager.currentPage)
    var menuOpen by remember { mutableStateOf(false) }

    // Marca una serie. En una superserie el descanso empieza al cerrar la ronda y, si no es el
    // último ejercicio del grupo, pasa al siguiente.
    fun completeSet(item: WorkoutExerciseWithSets, setId: Long) {
        val members = item.exercise.supersetGroup?.let { g -> exercises.filter { it.exercise.supersetGroup == g } }.orEmpty()
        if (members.size < 2) {
            viewModel.setCompleted(setId, true)
            return
        }
        val index = members.indexOfFirst { it.exercise.id == item.exercise.id }
        val isLast = index == members.lastIndex
        viewModel.setCompleted(setId, true, startRest = isLast)
        val next = members[(index + 1) % members.size]
        val nextPage = exercises.indexOfFirst { it.exercise.id == next.exercise.id }
        if (!isLast && nextPage >= 0) scope.launch { pager.animateScrollToPage(nextPage) }
    }

    Scaffold(
        topBar = {
            GymTopBar(
                title = "${pager.currentPage + 1} de ${exercises.size}",
                subtitle = state.workout?.let { if (viewModel.isEditing) "Editando" else elapsedLabel(it.workout.startedAt) },
                onBack = onBack,
                actions = {
                    IconButton(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }, enabled = pager.currentPage > 0) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Ejercicio anterior")
                    }
                    IconButton(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }, enabled = pager.currentPage < exercises.lastIndex) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Siguiente ejercicio")
                    }
                    IconButton(onClick = { menuOpen = true }) { Icon(Icons.Rounded.MoreVert, contentDescription = "Opciones del ejercicio") }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        if (current?.exercise?.supersetGroup != null) {
                            DropdownMenuItem(
                                text = { Text("Quitar de la superserie") },
                                leadingIcon = { Icon(Icons.Rounded.LinkOff, contentDescription = null) },
                                onClick = { menuOpen = false; viewModel.unlinkSuperset(current.exercise.id) },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Ver progreso") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.ShowChart, contentDescription = null) },
                            onClick = { menuOpen = false; current?.let { onOpenProgress(it.exercise.exerciseId) } },
                        )
                        DropdownMenuItem(
                            text = { Text("Quitar del entrenamiento", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Rounded.Close, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                            onClick = { menuOpen = false; current?.let { viewModel.removeExercise(it.exercise.id) } },
                        )
                    }
                },
            )
        },
        bottomBar = {
            WorkoutBottomArea(if (viewModel.isEditing) null else rest, viewModel::adjustRest, viewModel::stopRest) {
                val page = pager.currentPage
                val item = exercises.getOrNull(page)
                if (item != null) {
                    val sets = item.sortedSets
                    val labels = setLabels(sets.map { it.type })
                    val nextIndex = sets.indexOfFirst { !it.isCompleted }
                    val nextSet = sets.getOrNull(nextIndex)
                    val hasNextExercise = page < exercises.lastIndex
                    val isTime = item.exercise.exerciseType == ExerciseType.TIME
                    val goNext = { scope.launch { pager.animateScrollToPage(page + 1) }; Unit }
                    when {
                        nextSet != null -> SessionActionBar(
                            primaryText = "Marcar serie ${labels[nextIndex]}",
                            primaryEnabled = nextSet.reps > 0,
                            hint = if (nextSet.reps > 0) null else if (isTime) "Escribe los segundos de la serie ${labels[nextIndex]}" else "Escribe las repeticiones de la serie ${labels[nextIndex]}",
                            onPrimary = { completeSet(item, nextSet.id) },
                            hasPrevious = page > 0,
                            hasNext = hasNextExercise,
                            onPrevious = { scope.launch { pager.animateScrollToPage(page - 1) } },
                            onNext = goNext,
                        )
                        else -> SessionActionBar(
                            primaryText = if (hasNextExercise) "Siguiente ejercicio" else "Volver al entrenamiento",
                            primaryEnabled = true,
                            hint = null,
                            onPrimary = { if (hasNextExercise) goNext() else onBack() },
                            hasPrevious = page > 0,
                            hasNext = hasNextExercise,
                            onPrevious = { scope.launch { pager.animateScrollToPage(page - 1) } },
                            onNext = goNext,
                        )
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize().padding(padding), key = { exercises[it].exercise.id }) { page ->
            val item = exercises[page]
            val members = item.exercise.supersetGroup?.let { g -> exercises.filter { it.exercise.supersetGroup == g } }.orEmpty()
            ExercisePage(
                item = item,
                catalog = viewModel.catalogFor(item),
                equipment = Equipment.fromNameOrNull(state.library[item.exercise.exerciseId]?.equipment)?.label,
                state = state,
                supersetPartners = members.filter { it.exercise.id != item.exercise.id }.map { it.exercise.exerciseName },
                viewModel = viewModel,
                onSetCompleted = { setId -> completeSet(item, setId) },
            )
        }
        // Celebración breve al batir un récord de peso (1.20.0), encima del contenido.
        RecordBanner(record, state.unit, Modifier.padding(padding), onDone = viewModel::recordShown)
    }
}

@Composable
private fun ExercisePage(
    item: WorkoutExerciseWithSets,
    catalog: CatalogExercise?,
    equipment: String?,
    state: ActiveWorkoutUiState,
    supersetPartners: List<String>,
    viewModel: ActiveWorkoutViewModel,
    onSetCompleted: (Long) -> Unit,
) {
    val exercise = item.exercise
    val isTime = exercise.exerciseType == ExerciseType.TIME
    val sets = item.sortedSets
    val labels = setLabels(sets.map { it.type })
    val previous = state.lastTime[exercise.exerciseId].orEmpty()
    val libraryExercise = state.library[exercise.exerciseId]
    val plateLoad = if (isTime) null else PlateLoad.forEquipment(libraryExercise?.equipment)
    var platesForSet by remember { mutableStateOf<WorkoutSetEntity?>(null) }
    var editingNote by remember { mutableStateOf(false) }
    val note = libraryExercise?.note.orEmpty()
    // La foto y los músculos se ven completos la primera vez; si ya hay registro anterior, plegados.
    // El registro anterior llega después de la primera pintada: mientras la persona no toque el botón,
    // se sigue la regla automática (antes se quedaba abierta aunque hubiera historial).
    var mediaChoice by rememberSaveable(exercise.id) { mutableStateOf<Boolean?>(null) }
    val showMedia = mediaChoice ?: (previous.isEmpty() || state.isEditing)

    platesForSet?.let { set ->
        if (plateLoad != null) PlateCalculatorDialog(
            load = plateLoad,
            storedBaseKg = libraryExercise?.baseWeightKg,
            currentTotalKg = set.weightKg,
            unit = state.unit,
            onDismiss = { platesForSet = null },
            onApply = { total, newBase ->
                newBase?.let { viewModel.setBaseWeight(exercise.exerciseId, it) }
                viewModel.updateWeight(set.id, total)
                platesForSet = null
            },
        )
    }
    if (editingNote) {
        var text by remember { mutableStateOf(note) }
        AlertDialog(
            onDismissRequest = { editingNote = false },
            title = { Text("Nota del ejercicio") },
            text = {
                Column {
                    Text(
                        "Se muestra cada vez que hagas este ejercicio. Ej.: asiento en 4, agarre abierto.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = text, onValueChange = { if (it.length <= 300) text = it }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                }
            },
            confirmButton = { TextButton(onClick = { viewModel.setExerciseNote(exercise.exerciseId, text); editingNote = false }) { Text("Guardar") } },
            dismissButton = { TextButton(onClick = { editingNote = false }) { Text("Cancelar") } },
        )
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
        item {
            Column(Modifier.padding(horizontal = 16.dp)) {
                val ownPhoto = exercisePhoto(libraryExercise)
                val hasMedia = ownPhoto != null || (catalog != null && catalog.images > 0)
                AnimatedVisibility(visible = hasMedia && showMedia) {
                    Column {
                        if (ownPhoto != null) {
                            AsyncImage(
                                model = ownPhoto,
                                contentDescription = "Foto de ${exercise.exerciseName}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(12.dp)),
                            )
                        } else if (catalog != null) {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                ExerciseDemo(catalog, Modifier.weight(1.6f))
                                MuscleMap(catalog.primary, catalog.secondary, Modifier.weight(1f).height(130.dp))
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(exercise.exerciseName, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                    if (hasMedia) {
                        IconButton(onClick = { mediaChoice = !showMedia }) {
                            Icon(
                                if (showMedia) Icons.Rounded.ExpandLess else Icons.Rounded.Image,
                                contentDescription = if (showMedia) "Ocultar foto" else "Ver foto y músculos",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Text(
                    listOfNotNull(exercise.muscleGroup.displayName, equipment).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (catalog != null) {
                    Spacer(Modifier.height(8.dp))
                    MuscleLine("Principales", catalog.primary, Green)
                    if (catalog.secondary.isNotEmpty()) MuscleLine("Secundarios", catalog.secondary, Purple)
                }
                Spacer(Modifier.height(12.dp))
                // Nota fija del ejercicio: se guarda en el ejercicio, no en este entrenamiento.
                if (note.isNotEmpty()) {
                    Text("NOTA", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        note,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.fillMaxWidth().clickable(onClickLabel = "Editar nota") { editingNote = true }.padding(vertical = 4.dp),
                    )
                } else if (libraryExercise != null) {
                    TextButton(onClick = { editingNote = true }, contentPadding = PaddingValues(0.dp)) {
                        Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Agregar nota del ejercicio")
                    }
                }
                if (supersetPartners.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Superserie con ${supersetPartners.joinToString(", ")}",
                        style = MaterialTheme.typography.labelLarge,
                        color = Purple,
                    )
                }
                Spacer(Modifier.height(16.dp))
                // Al editar un entrenamiento terminado no hay "última vez" que mostrar.
                if (!state.isEditing) Text("ÚLTIMA VEZ", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (!state.isEditing) Text(
                    if (previous.isEmpty()) "Sin registro anterior de este ejercicio"
                    else previous.joinToString("   ") { setSummary(it, state.unit, isTime) },
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (previous.isEmpty()) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.tertiary,
                )
                Spacer(Modifier.height(12.dp))
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Box(Modifier.padding(horizontal = 12.dp)) { SetTableHeader(state.unit, isTime) }
        }
        itemsIndexed(sets, key = { _, s -> s.id }) { index, set ->
            Box(Modifier.padding(horizontal = 12.dp, vertical = 2.dp)) {
                SetRow(
                    label = labels[index],
                    set = set,
                    previous = previous.getOrNull(index),
                    unit = state.unit,
                    isTime = isTime,
                    segments = item.segmentsFor(set.id),
                    onWeight = { viewModel.updateWeight(set.id, it) },
                    onReps = { viewModel.updateReps(set.id, it) },
                    onCompleted = { checked -> if (checked) onSetCompleted(set.id) else viewModel.setCompleted(set.id, false) },
                    onType = { viewModel.setType(set.id, it) },
                    onCopyPrevious = { previous.getOrNull(index)?.let { viewModel.copyToSet(set.id, it) } },
                    onSaveRecord = { viewModel.saveAsRecord(item, set) },
                    onDelete = { viewModel.deleteSet(set.id) },
                    onAddSegment = { viewModel.addSegment(set.id) },
                    onSegmentWeight = viewModel::updateSegmentWeight,
                    onSegmentReps = viewModel::updateSegmentReps,
                    onDeleteSegment = viewModel::deleteSegment,
                    onPlates = if (plateLoad != null) ({ platesForSet = set }) else null,
                )
            }
        }
        item {
            TextButton(
                onClick = { viewModel.addSet(exercise.id, sets.lastOrNull()) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Agregar serie")
            }
            Text(
                "Toca el número de una serie para elegir su tipo. Toca \"Anterior\" para copiar la última vez.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        if (catalog != null && catalog.steps.isNotEmpty()) {
            item {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 20.dp)) {
                    Text("CÓMO HACERLO", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    catalog.steps.forEachIndexed { i, step ->
                        Row(Modifier.padding(vertical = 4.dp)) {
                            Box(
                                Modifier.size(22.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("${i + 1}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(step, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MuscleLine(label: String, muscles: List<String>, color: androidx.compose.ui.graphics.Color) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 1.dp)) {
        Box(Modifier.size(8.dp).background(color, CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(
            "$label: ${muscles.joinToString(", ") { MuscleLabels[it] ?: it }}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
