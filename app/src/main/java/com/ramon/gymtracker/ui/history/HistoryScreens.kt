package com.ramon.gymtracker.ui.history

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.ramon.gymtracker.data.SettingsRepository
import com.ramon.gymtracker.data.WorkoutRepository
import com.ramon.gymtracker.data.db.WorkoutDao
import com.ramon.gymtracker.data.db.WorkoutSummary
import com.ramon.gymtracker.data.db.WorkoutWithExercises
import com.ramon.gymtracker.data.model.ExerciseType
import com.ramon.gymtracker.domain.ExerciseRecord
import com.ramon.gymtracker.domain.PersonalRecords
import com.ramon.gymtracker.domain.WeightUnit
import com.ramon.gymtracker.domain.countLabel
import com.ramon.gymtracker.domain.dayName
import com.ramon.gymtracker.domain.formatDuration
import com.ramon.gymtracker.domain.formatLong
import com.ramon.gymtracker.domain.formatSeconds
import com.ramon.gymtracker.domain.formatShort
import com.ramon.gymtracker.domain.toLocalDate
import com.ramon.gymtracker.ui.appViewModel
import com.ramon.gymtracker.ui.components.ConfirmDialog
import com.ramon.gymtracker.ui.components.EmptyState
import com.ramon.gymtracker.ui.components.GymCard
import com.ramon.gymtracker.ui.components.GymTopBar
import com.ramon.gymtracker.ui.components.MuscleTag
import com.ramon.gymtracker.ui.components.MuscleTags
import com.ramon.gymtracker.ui.components.ScreenPadding
import com.ramon.gymtracker.ui.theme.Amber
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

// ---------------- Lista del historial ----------------

class HistoryViewModel(workoutDao: WorkoutDao) : ViewModel() {
    val workouts: StateFlow<List<WorkoutSummary>?> = workoutDao.observeFinishedSummaries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

@Composable
fun HistoryScreen(onOpenWorkout: (Long) -> Unit, onOpenRecords: () -> Unit) {
    val viewModel = appViewModel { c, _ -> HistoryViewModel(c.database.workoutDao()) }
    val workouts by viewModel.workouts.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            GymTopBar("Historial", actions = {
                IconButton(onClick = onOpenRecords) { Icon(Icons.Rounded.EmojiEvents, contentDescription = "Récords personales", tint = Amber) }
            })
        },
    ) { padding ->
        val list = workouts ?: return@Scaffold
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = ScreenPadding,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (list.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.History,
                        title = "Sin entrenamientos todavía",
                        message = "Cuando finalices un entrenamiento aparecerá aquí, del más reciente al más antiguo.",
                    )
                }
            }
            items(list, key = { it.id }) { summary -> WorkoutSummaryCard(summary) { onOpenWorkout(summary.id) } }
        }
    }
}

@Composable
private fun WorkoutSummaryCard(summary: WorkoutSummary, onClick: () -> Unit) {
    val date = summary.startedAt.toLocalDate()
    GymCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(dayName(date.dayOfWeek.value), style = MaterialTheme.typography.titleMedium)
                Text(date.formatShort(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                "${countLabel(summary.exerciseCount, "ejercicio", "ejercicios")}\n${formatDuration(summary.finishedAt - summary.startedAt)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
            )
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(10.dp))
        MuscleTags(summary.groups)
    }
}

// ---------------- Detalle (solo lectura) ----------------

data class WorkoutDetailUiState(val workout: WorkoutWithExercises?, val unit: WeightUnit, val loaded: Boolean = true)

class WorkoutDetailViewModel(
    savedState: SavedStateHandle,
    workoutDao: WorkoutDao,
    settingsRepository: SettingsRepository,
    private val repository: WorkoutRepository,
) : ViewModel() {
    private val workoutId = savedState.toRoute<com.ramon.gymtracker.ui.navigation.WorkoutDetailRoute>().workoutId

    val uiState: StateFlow<WorkoutDetailUiState?> =
        combine(workoutDao.observeWorkout(workoutId), settingsRepository.settings) { w, s -> WorkoutDetailUiState(w, s.weightUnit) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun delete(onDeleted: () -> Unit) {
        viewModelScope.launch {
            repository.deleteFinishedWorkout(workoutId)
            onDeleted()
        }
    }
}

@Composable
fun WorkoutDetailScreen(onBack: () -> Unit) {
    val viewModel = appViewModel { c, saved ->
        WorkoutDetailViewModel(saved, c.database.workoutDao(), c.settingsRepository, c.workoutRepository)
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            GymTopBar("Detalle", onBack = onBack, actions = {
                if (state?.workout != null) {
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar entrenamiento") }
                }
            })
        },
    ) { padding ->
        val s = state ?: return@Scaffold
        val detail = s.workout ?: return@Scaffold
        val w = detail.workout
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = ScreenPadding,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(w.startedAt.toLocalDate().formatLong(), style = MaterialTheme.typography.titleLarge)
                val totalSets = detail.exercises.sumOf { it.sets.size }
                val duration = w.finishedAt?.let { " · ${formatDuration(it - w.startedAt)}" }.orEmpty()
                Text(
                    "${countLabel(detail.exercises.size, "ejercicio", "ejercicios")} · ${countLabel(totalSets, "serie", "series")}$duration",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(detail.sortedExercises, key = { it.exercise.id }) { item ->
                val isTime = item.exercise.exerciseType == ExerciseType.TIME
                GymCard {
                    Text(item.exercise.exerciseName, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    MuscleTag(item.exercise.muscleGroup)
                    Spacer(Modifier.height(10.dp))
                    Row(Modifier.fillMaxWidth()) {
                        TableHeader("Serie", Modifier.weight(0.6f))
                        TableHeader("Peso", Modifier.weight(1f))
                        TableHeader(if (isTime) "Tiempo" else "Reps", Modifier.weight(1f))
                    }
                    item.sortedSets.forEachIndexed { index, set ->
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                            Text("${index + 1}", modifier = Modifier.weight(0.6f))
                            Text(if (set.weightKg > 0) s.unit.format(set.weightKg) else "Corporal", modifier = Modifier.weight(1f))
                            Text(if (isTime) formatSeconds(set.reps) else "${set.reps}", modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = "Eliminar entrenamiento",
            message = "Se borrará este entrenamiento del historial y dejará de contar en estadísticas y récords. No se puede deshacer.",
            confirmText = "Eliminar",
            destructive = true,
            onConfirm = { viewModel.delete(onBack) },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun TableHeader(text: String, modifier: Modifier) {
    Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
}

// ---------------- Récords personales ----------------

data class RecordsUiState(val records: List<ExerciseRecord>, val unit: WeightUnit)

class RecordsViewModel(workoutDao: WorkoutDao, settingsRepository: SettingsRepository) : ViewModel() {
    val uiState: StateFlow<RecordsUiState?> =
        combine(workoutDao.observeCompletedSets(), settingsRepository.settings) { rows, s ->
            RecordsUiState(PersonalRecords.computeRecords(rows), s.weightUnit)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

@Composable
fun RecordsScreen(onBack: () -> Unit) {
    val viewModel = appViewModel { c, _ -> RecordsViewModel(c.database.workoutDao(), c.settingsRepository) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(topBar = { GymTopBar("Récords personales", onBack = onBack) }) { padding ->
        val s = state ?: return@Scaffold
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = ScreenPadding,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (s.records.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.EmojiEvents,
                        title = "Aún no hay récords",
                        message = "Se calculan automáticamente con tus entrenamientos finalizados.",
                    )
                }
            }
            items(s.records, key = { it.exerciseId }) { record -> RecordCard(record, s.unit) }
        }
    }
}

@Composable
private fun RecordCard(record: ExerciseRecord, unit: WeightUnit) {
    GymCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = Amber)
            Spacer(Modifier.width(10.dp))
            Text(record.exerciseName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            if (record.type == ExerciseType.TIME) {
                RecordValue("Mayor duración", formatSeconds(record.maxReps))
                if (record.maxWeightKg > 0) RecordValue("Mayor peso", unit.format(record.maxWeightKg))
            } else if (record.maxWeightKg > 0) {
                RecordValue("Mayor peso", "${unit.format(record.maxWeightKg)} × ${record.repsAtMaxWeight}")
                RecordValue("1RM estimado", unit.format(record.bestEstimatedOneRepMaxKg))
            } else {
                RecordValue("Más repeticiones", "${record.maxReps}")
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            "Última vez: ${record.lastPerformedAt.toLocalDate().formatShort()}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun RecordValue(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}
