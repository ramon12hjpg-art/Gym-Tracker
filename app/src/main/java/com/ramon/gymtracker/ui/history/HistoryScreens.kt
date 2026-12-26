package com.ramon.gymtracker.ui.history

import androidx.compose.material.icons.rounded.DynamicFeed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import com.ramon.gymtracker.data.db.WorkoutPostEntity
import com.ramon.gymtracker.domain.PostExerciseInput
import com.ramon.gymtracker.domain.PostSetInput
import com.ramon.gymtracker.domain.WorkoutPosts
import com.ramon.gymtracker.ui.theme.Green
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Share
import com.ramon.gymtracker.data.observeWeekPlan
import com.ramon.gymtracker.domain.ShareCard
import com.ramon.gymtracker.domain.ShareCards
import com.ramon.gymtracker.domain.ShareExerciseLine
import com.ramon.gymtracker.domain.TrainingStats
import com.ramon.gymtracker.ui.share.ShareCardDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.ramon.gymtracker.AppContainer
import com.ramon.gymtracker.data.db.HistoryExerciseOption
import com.ramon.gymtracker.data.db.SetType
import com.ramon.gymtracker.data.db.WorkoutSummary
import com.ramon.gymtracker.data.db.WorkoutWithExercises
import com.ramon.gymtracker.data.model.ExerciseType
import com.ramon.gymtracker.data.model.MuscleGroup
import com.ramon.gymtracker.domain.SpanishLocale
import com.ramon.gymtracker.domain.WeightUnit
import com.ramon.gymtracker.domain.countLabel
import com.ramon.gymtracker.domain.formatDuration
import com.ramon.gymtracker.domain.formatLong
import com.ramon.gymtracker.domain.formatShort
import com.ramon.gymtracker.domain.setLabels
import com.ramon.gymtracker.domain.toLocalDate
import com.ramon.gymtracker.ui.appContainer
import com.ramon.gymtracker.ui.appViewModel
import com.ramon.gymtracker.ui.components.ConfirmDialog
import com.ramon.gymtracker.ui.components.EmptyState
import com.ramon.gymtracker.ui.components.ExerciseThumb
import com.ramon.gymtracker.ui.components.GymTopBar
import com.ramon.gymtracker.ui.navigation.WorkoutDetailRoute
import com.ramon.gymtracker.ui.theme.Purple
import com.ramon.gymtracker.ui.training.color
import com.ramon.gymtracker.ui.training.setSummaryWithUnit
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

// ---------------- Lista ----------------

data class HistoryFilters(
    val query: String = "",
    val group: MuscleGroup? = null,
    val exercise: HistoryExerciseOption? = null,
    val from: LocalDate? = null,
    val to: LocalDate? = null,
) {
    val isActive: Boolean get() = query.isNotBlank() || group != null || exercise != null || from != null
}

private const val PAGE_SIZE = 60

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModel(container: AppContainer) : ViewModel() {
    private val dao = container.database.workoutDao()
    val filters = MutableStateFlow(HistoryFilters())
    private val limit = MutableStateFlow(PAGE_SIZE)

    val workouts: StateFlow<List<WorkoutSummary>?> = combine(filters, limit) { f, l -> f to l }
        .flatMapLatest { (f, l) ->
            val zone = ZoneId.systemDefault()
            dao.observeHistory(
                fromMillis = f.from?.atStartOfDay(zone)?.toInstant()?.toEpochMilli() ?: 0L,
                toMillis = f.to?.plusDays(1)?.atStartOfDay(zone)?.toInstant()?.toEpochMilli() ?: Long.MAX_VALUE,
                group = f.group,
                exerciseId = f.exercise?.exerciseId,
                nameQuery = f.query.trim().ifEmpty { null },
                limit = l,
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val exerciseOptions: StateFlow<List<HistoryExerciseOption>> = dao.observeHistoryExercises()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val canLoadMore: Boolean get() = (workouts.value?.size ?: 0) >= limit.value

    fun update(transform: (HistoryFilters) -> HistoryFilters) {
        filters.value = transform(filters.value)
        limit.value = PAGE_SIZE
    }

    fun loadMore() {
        if (canLoadMore) limit.value += PAGE_SIZE
    }
}

private val monthHeaderFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", SpanishLocale)
private val weekdayFormatter = DateTimeFormatter.ofPattern("EEE", SpanishLocale)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(onOpenWorkout: (Long) -> Unit, onOpenRecords: () -> Unit) {
    val viewModel = appViewModel { c, _ -> HistoryViewModel(c) }
    val workouts by viewModel.workouts.collectAsStateWithLifecycle()
    val filters by viewModel.filters.collectAsStateWithLifecycle()
    val exerciseOptions by viewModel.exerciseOptions.collectAsStateWithLifecycle()
    var showExerciseSheet by rememberSaveable { mutableStateOf(false) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            // La pestaña de arriba ya dice "Historial" (1.19.0): solo queda la acción, sin título repetido.
            Row(
                Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 4.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onOpenRecords) {
                    Icon(Icons.Rounded.EmojiEvents, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Récords")
                }
            }
        },
    ) { padding ->
        val list = workouts ?: return@Scaffold
        val listState = rememberLazyListState()
        val nearEnd by remember {
            derivedStateOf {
                val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                last >= listState.layoutInfo.totalItemsCount - 5
            }
        }
        LaunchedEffect(nearEnd, list.size) { if (nearEnd) viewModel.loadMore() }

        val byMonth = remember(list) { list.groupBy { it.startedAt.toLocalDate().withDayOfMonth(1) } }
        LazyColumn(Modifier.fillMaxSize().padding(padding), state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                OutlinedTextField(
                    value = filters.query,
                    onValueChange = { q -> viewModel.update { it.copy(query = q) } },
                    placeholder = { Text("Buscar por ejercicio") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (filters.query.isNotEmpty()) {
                            IconButton(onClick = { viewModel.update { it.copy(query = "") } }) { Icon(Icons.Rounded.Close, contentDescription = "Borrar búsqueda") }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                )
                FilterRow(
                    filters = filters,
                    onGroup = { g -> viewModel.update { it.copy(group = g) } },
                    onPickExercise = { showExerciseSheet = true },
                    onClearExercise = { viewModel.update { it.copy(exercise = null) } },
                    onPickDates = { showDatePicker = true },
                    onClearDates = { viewModel.update { it.copy(from = null, to = null) } },
                )
            }
            if (list.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.History,
                        title = if (filters.isActive) "Sin resultados" else "Sin entrenamientos todavía",
                        message = if (filters.isActive) "Ningún entrenamiento coincide con los filtros." else "Cuando termines un entrenamiento aparecerá aquí.",
                    )
                }
            }
            byMonth.forEach { (month, items) ->
                stickyHeader(key = "m$month") {
                    Row(
                        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            month.format(monthHeaderFormatter).uppercase(SpanishLocale),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            countLabel(items.size, "entrenamiento", "entrenamientos"),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(items, key = { it.id }) { summary -> HistoryRow(summary) { onOpenWorkout(summary.id) } }
            }
        }
    }

    if (showExerciseSheet) {
        ModalBottomSheet(onDismissRequest = { showExerciseSheet = false }) {
            Text("Filtrar por ejercicio", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            LazyColumn(Modifier.heightIn(max = 480.dp)) {
                items(exerciseOptions, key = { it.exerciseId }) { option ->
                    Text(
                        option.exerciseName,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.update { it.copy(exercise = option) }; showExerciseSheet = false }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    )
                }
            }
        }
    }
    if (showDatePicker) {
        val pickerState = rememberDateRangePickerState(
            initialSelectedStartDateMillis = filters.from?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
            initialSelectedEndDateMillis = filters.to?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    enabled = pickerState.selectedStartDateMillis != null,
                    onClick = {
                        val from = pickerState.selectedStartDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                        val to = (pickerState.selectedEndDateMillis ?: pickerState.selectedStartDateMillis)
                            ?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                        viewModel.update { it.copy(from = from, to = to) }
                        showDatePicker = false
                    },
                ) { Text("Aplicar") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancelar") } },
        ) {
            DateRangePicker(state = pickerState, modifier = Modifier.height(480.dp), title = null, showModeToggle = false)
        }
    }
}

@Composable
private fun FilterRow(
    filters: HistoryFilters,
    onGroup: (MuscleGroup?) -> Unit,
    onPickExercise: () -> Unit,
    onClearExercise: () -> Unit,
    onPickDates: () -> Unit,
    onClearDates: () -> Unit,
) {
    var groupMenu by remember { mutableStateOf(false) }
    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
    )
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Box {
                FilterChip(
                    selected = filters.group != null,
                    onClick = { groupMenu = true },
                    label = { Text(filters.group?.displayName ?: "Grupo muscular") },
                    trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, contentDescription = null) },
                    colors = chipColors,
                )
                DropdownMenu(expanded = groupMenu, onDismissRequest = { groupMenu = false }) {
                    DropdownMenuItem(text = { Text("Todos") }, onClick = { groupMenu = false; onGroup(null) })
                    MuscleGroup.entries.forEach { g ->
                        DropdownMenuItem(text = { Text(g.displayName) }, onClick = { groupMenu = false; onGroup(g) })
                    }
                }
            }
        }
        item {
            FilterChip(
                selected = filters.exercise != null,
                onClick = { if (filters.exercise != null) onClearExercise() else onPickExercise() },
                label = { Text(filters.exercise?.exerciseName ?: "Ejercicio", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                trailingIcon = {
                    Icon(if (filters.exercise != null) Icons.Rounded.Close else Icons.Rounded.ArrowDropDown, contentDescription = if (filters.exercise != null) "Quitar filtro" else null)
                },
                colors = chipColors,
            )
        }
        item {
            val label = when {
                filters.from == null -> "Fechas"
                filters.from == filters.to -> filters.from.formatShort()
                else -> "${filters.from.formatShort()} – ${filters.to?.formatShort()}"
            }
            FilterChip(
                selected = filters.from != null,
                onClick = { if (filters.from != null) onClearDates() else onPickDates() },
                label = { Text(label) },
                trailingIcon = {
                    Icon(if (filters.from != null) Icons.Rounded.Close else Icons.Rounded.ArrowDropDown, contentDescription = if (filters.from != null) "Quitar filtro" else null)
                },
                colors = chipColors,
            )
        }
    }
}

@Composable
private fun HistoryRow(summary: WorkoutSummary, onClick: () -> Unit) {
    val date = summary.startedAt.toLocalDate()
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(44.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${date.dayOfMonth}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                date.format(weekdayFormatter).trimEnd('.').uppercase(SpanishLocale),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                summary.groups.joinToString(" · ") { it.displayName }.ifEmpty { "Entrenamiento" },
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOf(
                    countLabel(summary.exerciseCount, "ejercicio", "ejercicios"),
                    formatDuration(summary.finishedAt - summary.startedAt),
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    HorizontalDivider(Modifier.padding(start = 74.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

// ---------------- Detalle (solo lectura) ----------------

data class WorkoutDetailUiState(
    val workout: WorkoutWithExercises?,
    val unit: WeightUnit,
    val catalogKeys: Map<Long, String?>,
    val streak: Int = 0,
)

class WorkoutDetailViewModel(savedState: SavedStateHandle, private val container: AppContainer) : ViewModel() {
    private val workoutId = savedState.toRoute<WorkoutDetailRoute>().workoutId

    @OptIn(ExperimentalCoroutinesApi::class)
    /** Racha actual, para la tarjeta de compartir (misma regla que Inicio). */
    private val streak = combine(
        container.database.workoutDao().observeFinishedSummaries(),
        container.database.routineDao().observeWeekPlan(),
    ) { all, plan ->
        TrainingStats.currentStreak(
            all.map { it.startedAt.toLocalDate() }.toSet(),
            plan.filterNot { it.isRestDay }.map { it.dayOfWeek }.toSet(),
            LocalDate.now(),
        )
    }

    val uiState: StateFlow<WorkoutDetailUiState?> = container.database.workoutDao().observeWorkout(workoutId)
        .flatMapLatest { w ->
            val ids = w?.exercises?.map { it.exercise.exerciseId }.orEmpty()
            combine(container.database.exerciseDao().observeByIds(ids), container.settingsRepository.settings, streak) { lib, s, st ->
                WorkoutDetailUiState(w, s.weightUnit, lib.associate { it.id to it.catalogKey }, st)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun delete(onDeleted: () -> Unit) {
        viewModelScope.launch {
            container.workoutRepository.deleteFinishedWorkout(workoutId)
            onDeleted()
        }
    }

    // ---- Compartir en el Feed (etapa 4, parte 2) ----

    val signedIn: StateFlow<Boolean?> = container.accountRepository.state.map { it.session != null }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val post: StateFlow<WorkoutPostEntity?> = container.workoutPostRepository.observe(workoutId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    private val _feedBusy = MutableStateFlow(false)
    val feedBusy: StateFlow<Boolean> = _feedBusy.asStateFlow()
    private val _feedMessage = MutableStateFlow<String?>(null)
    val feedMessage: StateFlow<String?> = _feedMessage.asStateFlow()
    fun feedMessageShown() { _feedMessage.value = null }

    private fun feedAction(block: suspend () -> String?) {
        if (_feedBusy.value) return
        viewModelScope.launch {
            _feedBusy.value = true
            runCatching { block() }
                .onSuccess { msg -> msg?.let { _feedMessage.value = it } }
                .onFailure { _feedMessage.value = it.message ?: "No se pudo completar" }
            _feedBusy.value = false
        }
    }

    fun shareToFeed(note: String, onDone: () -> Unit) = feedAction {
        val detail = uiState.value?.workout ?: return@feedAction null
        val summary = WorkoutPosts.build(
            startedAt = detail.workout.startedAt,
            finishedAt = detail.workout.finishedAt,
            exercises = detail.sortedExercises.map { item ->
                PostExerciseInput(
                    name = item.exercise.exerciseName,
                    group = item.exercise.muscleGroup.displayName,
                    isTime = item.exercise.exerciseType == ExerciseType.TIME,
                    sets = item.sets.map { PostSetInput(it.weightKg, it.reps, it.type.isWorking) },
                    segmentsVolumeKg = item.segments.sumOf { it.weightKg * it.reps },
                )
            },
        )
        val sent = container.workoutPostRepository.share(workoutId, summary, note)
        onDone()
        if (sent) "Compartido en el Feed" else "Sin conexión: se enviará cuando haya internet"
    }

    fun retrySend() = feedAction {
        container.workoutPostRepository.sendPending()
        if (post.value?.remoteId != null) "Compartido en el Feed" else "Todavía sin conexión con el servidor"
    }

    fun unshare() = feedAction {
        container.workoutPostRepository.unshare(workoutId)
        "Quitado del Feed"
    }
}

/** Botón y estado de "Compartir en el Feed" debajo de los datos del entrenamiento. */
@Composable
private fun FeedShareRow(
    signedIn: Boolean?,
    post: WorkoutPostEntity?,
    busy: Boolean,
    onShare: () -> Unit,
    onRetry: () -> Unit,
    onUnshare: () -> Unit,
    onLogin: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        when {
            post?.remoteId != null -> {
                Text("Compartido en el Feed", style = MaterialTheme.typography.bodyMedium, color = Green, modifier = Modifier.weight(1f))
                TextButton(onClick = onUnshare, enabled = !busy) { Text("Quitar") }
            }
            post != null -> {
                Text(
                    "Pendiente de enviar al Feed",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onRetry, enabled = !busy) { Text("Reintentar") }
                TextButton(onClick = onUnshare, enabled = !busy) { Text("Quitar") }
            }
            signedIn == true -> OutlinedButton(onClick = onShare, enabled = !busy) {
                Icon(Icons.Rounded.DynamicFeed, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Compartir en el Feed")
            }
            signedIn == false -> TextButton(onClick = onLogin) { Text("Inicia sesión para compartir en el Feed") }
        }
    }
}

@Composable
private fun FeedShareDialog(busy: Boolean, onDismiss: () -> Unit, onShare: (String) -> Unit) {
    var note by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Compartir en el Feed") },
        text = {
            Column {
                Text(
                    "Lo verán las personas con cuenta en Gym Tracker: grupos, duración, series, volumen y la " +
                        "mejor serie de cada ejercicio. Tus fotos, medidas y las demás series no se publican.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(WorkoutPosts.NOTE_MAX) },
                    label = { Text("Comentario (opcional)") },
                    supportingText = { Text("${note.length}/${WorkoutPosts.NOTE_MAX}") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onShare(note) }, enabled = !busy) { Text("Compartir") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
fun WorkoutDetailScreen(
    onBack: () -> Unit,
    onEdit: (Long) -> Unit = {},
    onOpenProgress: (Long) -> Unit = {},
    onLogin: () -> Unit = {},
) {
    val viewModel = appViewModel { c, saved -> WorkoutDetailViewModel(saved, c) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val signedIn by viewModel.signedIn.collectAsStateWithLifecycle()
    val feedPost by viewModel.post.collectAsStateWithLifecycle()
    val feedBusy by viewModel.feedBusy.collectAsStateWithLifecycle()
    val feedMessage by viewModel.feedMessage.collectAsStateWithLifecycle()
    var showFeedShare by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(feedMessage) { feedMessage?.let { snackbar.showSnackbar(it); viewModel.feedMessageShown() } }
    val catalog = appContainer().catalog
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var showShare by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            GymTopBar("Entrenamiento", onBack = onBack, actions = {
                val finished = state?.workout?.workout?.takeIf { it.finishedAt != null }
                if (finished != null) {
                    IconButton(onClick = { onEdit(finished.id) }) { Icon(Icons.Rounded.Edit, contentDescription = "Editar entrenamiento") }
                    IconButton(onClick = { showShare = true }) { Icon(Icons.Rounded.Share, contentDescription = "Compartir entrenamiento") }
                }
                if (state?.workout != null) {
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar entrenamiento") }
                }
            })
        },
    ) { padding ->
        val s = state ?: return@Scaffold
        val detail = s.workout ?: return@Scaffold
        val w = detail.workout
        val allSets = detail.exercises.flatMap { it.sets }
        val workingSets = allSets.filter { it.type.isWorking }
        val volumeKg = workingSets.sumOf { it.weightKg * it.reps.coerceAtLeast(0) } +
            detail.exercises.flatMap { it.segments }.sumOf { it.weightKg * it.reps }
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Text(w.startedAt.toLocalDate().formatLong(), style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        w.finishedAt?.let { DetailStat("Duración", formatDuration(it - w.startedAt)) }
                        DetailStat("Ejercicios", "${detail.exercises.size}")
                        DetailStat("Series", "${workingSets.size}")
                        if (volumeKg > 0) DetailStat("Volumen", s.unit.format(volumeKg))
                    }
                    Spacer(Modifier.height(12.dp))
                }
                if (w.finishedAt != null) {
                    FeedShareRow(
                        signedIn = signedIn,
                        post = feedPost,
                        busy = feedBusy,
                        onShare = { showFeedShare = true },
                        onRetry = viewModel::retrySend,
                        onUnshare = viewModel::unshare,
                        onLogin = onLogin,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            items(detail.sortedExercises, key = { it.exercise.id }) { item ->
                val isTime = item.exercise.exerciseType == ExerciseType.TIME
                val sets = item.sortedSets
                val labels = setLabels(sets.map { it.type })
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    // Tocar el ejercicio abre su gráfica de progreso.
                    Row(Modifier.clickable { onOpenProgress(item.exercise.exerciseId) }, verticalAlignment = Alignment.CenterVertically) {
                        ExerciseThumb(catalog.get(s.catalogKeys[item.exercise.exerciseId]), item.exercise.muscleGroup, 40.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(item.exercise.exerciseName, style = MaterialTheme.typography.titleMedium)
                            Text(
                                listOfNotNull(item.exercise.muscleGroup.displayName, item.exercise.supersetGroup?.let { "Superserie" }).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (item.exercise.supersetGroup != null) Purple else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    sets.forEachIndexed { index, set ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.width(52.dp).padding(start = 4.dp)) {
                                Text(
                                    labels[index],
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = set.type.color() ?: MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                setSummaryWithUnit(set.weightKg, set.reps, s.unit, isTime),
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                            )
                            if (set.type != SetType.NORMAL && set.type.isWorking) {
                                Text(set.type.label, style = MaterialTheme.typography.labelMedium, color = set.type.color() ?: MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        item.segmentsFor(set.id).forEach { segment ->
                            Text(
                                "↳ " + setSummaryWithUnit(segment.weightKg, segment.reps, s.unit, isTime),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 56.dp, top = 2.dp, bottom = 2.dp),
                            )
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }

    val shareState = state
    if (showShare && shareState?.workout != null) {
        ShareCardDialog(workoutShareCard(shareState), onDismiss = { showShare = false })
    }
    if (showFeedShare) {
        FeedShareDialog(busy = feedBusy, onDismiss = { showFeedShare = false }) { note ->
            viewModel.shareToFeed(note) { showFeedShare = false }
        }
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = "Eliminar entrenamiento",
            message = "Se borrará este entrenamiento del historial y dejará de contar en el calendario y las estadísticas. No se puede deshacer.",
            confirmText = "Eliminar",
            destructive = true,
            onConfirm = { viewModel.delete(onBack) },
            onDismiss = { confirmDelete = false },
        )
    }
}

/** Tarjeta de compartir del entrenamiento: grupos, datos y la mejor serie de cada ejercicio. */
private fun workoutShareCard(s: WorkoutDetailUiState): ShareCard {
    val detail = s.workout!!
    val w = detail.workout
    val working = detail.exercises.flatMap { it.sets }.filter { it.type.isWorking }
    val volumeKg = working.sumOf { it.weightKg * it.reps.coerceAtLeast(0) } +
        detail.exercises.flatMap { it.segments }.sumOf { it.weightKg * it.reps }
    val lines = detail.sortedExercises.map { item ->
        val isTime = item.exercise.exerciseType == ExerciseType.TIME
        val best = item.sets.filter { it.type.isWorking && (it.reps > 0 || it.weightKg > 0) }
            .maxWithOrNull(compareBy({ it.weightKg }, { it.reps }))
        ShareExerciseLine(
            name = item.exercise.exerciseName,
            group = item.exercise.muscleGroup.displayName,
            best = best?.let { setSummaryWithUnit(it.weightKg, it.reps, s.unit, isTime) } ?: "",
        )
    }
    return ShareCards.workout(
        dateLabel = w.startedAt.toLocalDate().formatLong(),
        durationMillis = w.finishedAt?.let { it - w.startedAt },
        exercises = lines,
        workingSets = working.size,
        volumeLabel = if (volumeKg > 0) s.unit.format(volumeKg) else null,
        streak = s.streak,
    )
}

@Composable
private fun DetailStat(label: String, value: String) {
    Column {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

