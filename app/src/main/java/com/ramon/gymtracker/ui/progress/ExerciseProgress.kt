package com.ramon.gymtracker.ui.progress

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.ramon.gymtracker.AppContainer
import com.ramon.gymtracker.data.model.ExerciseType
import com.ramon.gymtracker.domain.ExerciseHistoryItem
import com.ramon.gymtracker.domain.ExerciseProgress
import com.ramon.gymtracker.domain.ExerciseSession
import com.ramon.gymtracker.domain.ProgressMetric
import com.ramon.gymtracker.domain.WeightUnit
import com.ramon.gymtracker.domain.countLabel
import com.ramon.gymtracker.domain.formatChart
import com.ramon.gymtracker.domain.formatNumber
import com.ramon.gymtracker.domain.formatSeconds
import com.ramon.gymtracker.domain.formatShort
import com.ramon.gymtracker.domain.toLocalDate
import com.ramon.gymtracker.ui.appViewModel
import com.ramon.gymtracker.ui.components.ChartPoint
import com.ramon.gymtracker.ui.components.EmptyState
import com.ramon.gymtracker.ui.components.GymTopBar
import com.ramon.gymtracker.ui.components.LineChart
import com.ramon.gymtracker.ui.navigation.ExerciseProgressRoute
import com.ramon.gymtracker.ui.theme.Green
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class ExerciseProgressUiState(
    val name: String,
    val group: String,
    val type: ExerciseType,
    val sessions: List<ExerciseSession>,
    val unit: WeightUnit,
)

class ExerciseProgressViewModel(savedState: SavedStateHandle, container: AppContainer) : ViewModel() {
    private val exerciseId = savedState.toRoute<ExerciseProgressRoute>().exerciseId

    val uiState: StateFlow<ExerciseProgressUiState?> = combine(
        container.database.exerciseDao().observeByIds(listOf(exerciseId)),
        container.database.workoutDao().observeExerciseSets(exerciseId),
        container.settingsRepository.settings,
    ) { exercises, rows, settings ->
        val exercise = exercises.firstOrNull()
        ExerciseProgressUiState(
            name = exercise?.name ?: "Ejercicio",
            group = exercise?.muscleGroup?.displayName.orEmpty(),
            type = exercise?.type ?: ExerciseType.REPS,
            sessions = ExerciseProgress.sessions(rows),
            unit = settings.weightUnit,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

private fun ProgressMetric.format(value: Double, unit: WeightUnit): String = when {
    this == ProgressMetric.BEST_TIME -> formatSeconds(value.toInt())
    isWeight -> unit.format(value)
    else -> "${formatNumber(value, 0)} reps"
}

private fun bestSetLabel(session: ExerciseSession, type: ExerciseType, unit: WeightUnit): String {
    val amount = if (type == ExerciseType.TIME) formatSeconds(session.maxReps) else "${session.bestReps} reps"
    return if (session.bestWeightKg > 0) "${unit.format(session.bestWeightKg)} × ${session.bestReps}" else amount
}

/** Gráfica e historial de un ejercicio. */
@Composable
fun ExerciseProgressScreen(onBack: () -> Unit, onOpenWorkout: (Long) -> Unit) {
    val viewModel = appViewModel { c, saved -> ExerciseProgressViewModel(saved, c) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var metricName by rememberSaveable { mutableStateOf<String?>(null) }

    Scaffold(topBar = { GymTopBar(state?.name ?: "Progreso", onBack = onBack, subtitle = state?.group) }) { padding ->
        val s = state ?: return@Scaffold
        if (s.sessions.isEmpty()) {
            Column(Modifier.padding(padding)) {
                EmptyState(
                    icon = Icons.AutoMirrored.Rounded.ShowChart,
                    title = "Aún no hay progreso",
                    message = "Cuando termines un entrenamiento con series marcadas de este ejercicio, aquí verás su evolución.",
                )
            }
            return@Scaffold
        }
        val metrics = ExerciseProgress.metricsFor(s.type, s.sessions)
        val metric = metrics.firstOrNull { it.name == metricName } ?: metrics.first()
        val best = s.sessions.maxBy { metric.valueOf(it) }
        val first = s.sessions.first()
        val last = s.sessions.last()
        val change = metric.valueOf(last) - metric.valueOf(first)

        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        Stat(metric.format(metric.valueOf(best), s.unit), "Mejor")
                        Stat(metric.format(metric.valueOf(last), s.unit), "Última vez")
                        Stat(countLabel(s.sessions.size, "sesión", "sesiones"), "Registradas")
                    }
                    if (s.sessions.size > 1) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            when {
                                change > 0 -> "+${metric.format(change, s.unit)} desde el ${first.startedAt.toLocalDate().formatShort()}"
                                change < 0 -> "${metric.format(change, s.unit)} desde el ${first.startedAt.toLocalDate().formatShort()}"
                                else -> "Igual que el ${first.startedAt.toLocalDate().formatShort()}"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (change > 0) Green else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (metrics.size > 1) {
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            metrics.forEach { m ->
                                FilterChip(selected = m == metric, onClick = { metricName = m.name }, label = { Text(m.label) })
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    if (s.sessions.size < 2) {
                        Text(
                            "Con dos o más sesiones verás aquí la línea de tu progreso.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else LineChart(
                        points = s.sessions.map {
                            ChartPoint(it.startedAt, if (metric.isWeight) s.unit.fromKg(metric.valueOf(it)) else metric.valueOf(it))
                        },
                        color = Green,
                        startLabel = first.startedAt.toLocalDate().formatChart(),
                        endLabel = last.startedAt.toLocalDate().formatChart(),
                        formatY = { v -> if (metric.isWeight) "${formatNumber(v, 1)} ${s.unit.label}" else metric.format(v, s.unit) },
                    )
                    if (metric == ProgressMetric.ONE_REP_MAX) {
                        Text(
                            "Estimado con la fórmula de Epley a partir de tus series; es una referencia, no una marca real.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Text("SESIONES", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                HorizontalDivider(Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
            }
            items(s.sessions.reversed(), key = { it.workoutId }) { session ->
                Row(
                    Modifier.fillMaxWidth().clickable { onOpenWorkout(session.workoutId) }.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(bestSetLabel(session, s.type, s.unit), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        Text(
                            listOfNotNull(
                                countLabel(session.workingSets, "serie", "series"),
                                if (session.volumeKg > 0) "volumen ${s.unit.format(session.volumeKg)}" else null,
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(session.startedAt.toLocalDate().formatShort(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}

@Composable
private fun Stat(value: String, label: String) {
    Column {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Pestaña "Ejercicios" de Progreso: los ejercicios que has hecho, para abrir su gráfica. */
@Composable
fun ExercisesTab(items: List<ExerciseHistoryItem>, unit: WeightUnit, onOpen: (Long) -> Unit) {
    if (items.isEmpty()) {
        EmptyState(
            icon = Icons.AutoMirrored.Rounded.ShowChart,
            title = "Sin ejercicios todavía",
            message = "Termina un entrenamiento y aquí aparecerán tus ejercicios con su gráfica de progreso.",
        )
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        items(items, key = { it.exerciseId }) { item ->
            Row(
                Modifier.fillMaxWidth().clickable { onOpen(item.exerciseId) }.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(item.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    Text(
                        "${countLabel(item.sessions, "sesión", "sesiones")} · última ${item.lastStartedAt.toLocalDate().formatShort()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (item.bestWeightKg > 0) {
                    Text(unit.format(item.bestWeightKg), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}
