package com.ramon.gymtracker.ui.training

import com.ramon.gymtracker.ui.components.exercisePhoto
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.ramon.gymtracker.data.db.ExerciseDao
import com.ramon.gymtracker.data.db.ExerciseEntity
import com.ramon.gymtracker.data.db.RoutineDao
import com.ramon.gymtracker.data.db.findActiveByName
import com.ramon.gymtracker.domain.ExerciseNames
import com.ramon.gymtracker.data.model.ExerciseType
import com.ramon.gymtracker.data.model.MuscleGroup
import com.ramon.gymtracker.domain.dayName
import com.ramon.gymtracker.ui.appViewModel
import com.ramon.gymtracker.ui.components.GymTopBar
import com.ramon.gymtracker.ui.components.ExerciseThumb
import com.ramon.gymtracker.ui.appContainer
import com.ramon.gymtracker.data.catalog.CatalogExercise
import com.ramon.gymtracker.data.catalog.Equipment
import com.ramon.gymtracker.ui.navigation.ExercisePickerRoute
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class PickerUiState(val exercises: List<ExerciseEntity>, val selectedIds: Set<Long>)

class ExercisePickerViewModel(
    savedState: SavedStateHandle,
    private val exerciseDao: ExerciseDao,
    private val routineDao: RoutineDao,
) : ViewModel() {
    private val route = savedState.toRoute<ExercisePickerRoute>()
    val dayOfWeek = route.dayOfWeek
    val group: MuscleGroup = MuscleGroup.valueOf(route.muscleGroup)
    private val mutex = Mutex()

    val uiState: StateFlow<PickerUiState?> = combine(
        exerciseDao.observeActiveByGroup(group),
        routineDao.observeRoutineExercises(),
    ) { exercises, routine ->
        PickerUiState(
            exercises = exercises,
            selectedIds = routine.filter { it.dayOfWeek == dayOfWeek && it.exercise.muscleGroup == group }
                .map { it.exercise.id }.toSet(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Agrega o quita el ejercicio del día; se guarda al instante. */
    fun toggle(exerciseId: Long) {
        viewModelScope.launch {
            mutex.withLock {
                val current = routineDao.getRoutineExercisesForDay(dayOfWeek)
                    .filter { it.exercise.muscleGroup == group }
                    .map { it.exercise.id }
                val updated = if (exerciseId in current) current - exerciseId else current + exerciseId
                routineDao.setDayGroupExercises(dayOfWeek, group, updated)
            }
        }
    }

    fun createCustomExercise(name: String, type: ExerciseType) {
        viewModelScope.launch {
            // Si ya existe uno con ese nombre se usa ese en lugar de crear un repetido.
            val existing = exerciseDao.findActiveByName(name)
            val id = existing?.id ?: exerciseDao.insert(ExerciseEntity(name = name.trim(), muscleGroup = group, type = type, isCustom = true))
            if (existing == null || existing.muscleGroup == group) toggle(id)
        }
    }
}

@Composable
fun ExercisePickerScreen(onBack: () -> Unit) {
    val viewModel = appViewModel { c, saved ->
        ExercisePickerViewModel(saved, c.database.exerciseDao(), c.database.routineDao())
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }

    Scaffold(
        topBar = { GymTopBar("${viewModel.group.displayName} · ${dayName(viewModel.dayOfWeek)}", onBack = onBack) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showCreateDialog = true },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("Ejercicio propio") },
            )
        },
    ) { padding ->
        val s = state ?: return@Scaffold
        val catalog = appContainer().catalog
        val q = query.trim().lowercase()
        val visible = s.exercises.filter { q.isEmpty() || it.name.lowercase().contains(q) }
        val (chosen, others) = visible.partition { it.id in s.selectedIds }
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Buscar en ${viewModel.group.displayName.lowercase()}") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                )
                Text(
                    "Marca los ejercicios que harás este día. Quitar uno no borra su historial.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            if (chosen.isNotEmpty()) {
                item { PickerSection("ELEGIDOS (${chosen.size})") }
                items(chosen, key = { it.id }) { exercise -> PickerRow(exercise, true, catalog.get(exercise.catalogKey)) { viewModel.toggle(exercise.id) } }
            }
            item { PickerSection("TODOS") }
            items(others, key = { it.id }) { exercise -> PickerRow(exercise, false, catalog.get(exercise.catalogKey)) { viewModel.toggle(exercise.id) } }
            item { Spacer(Modifier.height(96.dp)) }
        }
    }

    if (showCreateDialog) {
        CustomExerciseDialog(
            title = "Nuevo ejercicio de ${viewModel.group.displayName.lowercase()}",
            onDismiss = { showCreateDialog = false },
            onConfirm = { name, type, _ -> viewModel.createCustomExercise(name, type) },
        )
    }
}

@Composable
private fun PickerSection(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp),
    )
}

@Composable
private fun PickerRow(exercise: ExerciseEntity, selected: Boolean, catalog: CatalogExercise?, onToggle: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onToggle)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ExerciseThumb(catalog, exercise.muscleGroup, 44.dp, photo = exercisePhoto(exercise))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(exercise.name, style = MaterialTheme.typography.bodyLarge)
            val detail = listOfNotNull(
                Equipment.fromNameOrNull(exercise.equipment)?.label,
                "Personalizado".takeIf { exercise.isCustom },
                "Por tiempo".takeIf { exercise.type == ExerciseType.TIME },
            ).joinToString(" · ")
            if (detail.isNotEmpty()) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Checkbox(checked = selected, onCheckedChange = { onToggle() })
    }
}

/** Diálogo para crear o editar un ejercicio personalizado. Si [groupSelectable], permite elegir el grupo. */
@Composable
fun CustomExerciseDialog(
    title: String,
    onDismiss: () -> Unit,
    onConfirm: (name: String, type: ExerciseType, group: MuscleGroup?) -> Unit,
    initialName: String = "",
    initialType: ExerciseType = ExerciseType.REPS,
    initialGroup: MuscleGroup? = null,
    groupSelectable: Boolean = false,
    /** Ejercicio que se está editando (no cuenta como repetido de sí mismo). */
    editingId: Long? = null,
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    val active by appContainer().database.exerciseDao().observeActive().collectAsStateWithLifecycle(emptyList())
    val duplicate = remember(name, active) {
        name.takeIf { it.isNotBlank() }?.let { n -> active.firstOrNull { it.id != editingId && ExerciseNames.same(it.name, n) } }
    }
    var type by rememberSaveable { mutableStateOf(initialType) }
    var group by rememberSaveable { mutableStateOf(initialGroup ?: MuscleGroup.PECHO) }
    var groupMenuOpen by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    label = { Text("Nombre") },
                    singleLine = true,
                    isError = duplicate != null,
                    supportingText = duplicate?.let { d -> { Text("Ya existe \"${d.name}\" en ${d.muscleGroup.displayName}") } },
                )
                if (groupSelectable) {
                    Spacer(Modifier.height(12.dp))
                    Text("Grupo muscular", style = MaterialTheme.typography.labelLarge)
                    androidx.compose.foundation.layout.Box {
                        TextButton(onClick = { groupMenuOpen = true }) { Text(group.displayName) }
                        androidx.compose.material3.DropdownMenu(expanded = groupMenuOpen, onDismissRequest = { groupMenuOpen = false }) {
                            MuscleGroup.entries.forEach { g ->
                                androidx.compose.material3.DropdownMenuItem(
                                    text = { Text(g.displayName) },
                                    onClick = { group = g; groupMenuOpen = false },
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("Se mide por", style = MaterialTheme.typography.labelLarge)
                listOf(ExerciseType.REPS to "Peso y repeticiones", ExerciseType.TIME to "Tiempo").forEach { (option, label) ->
                    Row(
                        Modifier.selectable(selected = type == option, onClick = { type = option }).padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = type == option, onClick = { type = option })
                        Text(label)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && duplicate == null,
                onClick = { onConfirm(name.trim(), type, group); onDismiss() },
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
