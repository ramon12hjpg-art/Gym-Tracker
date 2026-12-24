package com.ramon.gymtracker.ui.training

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ramon.gymtracker.data.DayPlan
import com.ramon.gymtracker.data.db.WorkoutDao
import com.ramon.gymtracker.data.db.RoutineDao
import com.ramon.gymtracker.data.observeWeekPlan
import com.ramon.gymtracker.domain.dayName
import com.ramon.gymtracker.ui.appViewModel
import com.ramon.gymtracker.ui.components.EmptyState
import com.ramon.gymtracker.ui.components.GymCard
import com.ramon.gymtracker.ui.components.GymTopBar
import com.ramon.gymtracker.ui.components.IconBadge
import com.ramon.gymtracker.ui.components.MuscleTags
import com.ramon.gymtracker.ui.components.ScreenPadding
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

data class TrainingUiState(
    val week: List<DayPlan> = emptyList(),
    val hasActiveWorkout: Boolean = false,
    val loaded: Boolean = false,
) {
    val hasRoutine: Boolean get() = week.any { !it.isRestDay }
}

class TrainingViewModel(routineDao: RoutineDao, workoutDao: WorkoutDao) : ViewModel() {
    val uiState: StateFlow<TrainingUiState> =
        combine(routineDao.observeWeekPlan(), workoutDao.observeActiveWorkout()) { week, active ->
            TrainingUiState(week = week, hasActiveWorkout = active != null, loaded = true)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TrainingUiState())
}

@Composable
fun TrainingScreen(
    onOpenDay: (Int) -> Unit,
    onEditRoutine: () -> Unit,
    onOpenActiveWorkout: () -> Unit,
) {
    val viewModel = appViewModel { c, _ -> TrainingViewModel(c.database.routineDao(), c.database.workoutDao()) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val today = LocalDate.now().dayOfWeek.value

    Scaffold(
        topBar = {
            GymTopBar("Entrenamiento", actions = {
                TextButton(onClick = onEditRoutine) {
                    Icon(Icons.Rounded.Edit, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Editar rutina")
                }
            })
        },
    ) { padding ->
        if (!state.loaded) return@Scaffold
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = ScreenPadding,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.hasActiveWorkout) {
                item { ActiveWorkoutBanner(onOpenActiveWorkout) }
            }
            if (!state.hasRoutine) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.EventNote,
                        title = "Configura tu rutina semanal",
                        message = "Elige qué grupos musculares entrenas cada día. Solo tendrás que hacerlo una vez.",
                        action = { Button(onClick = onEditRoutine) { Text("Crear rutina") } },
                    )
                }
            }
            items(state.week, key = { it.dayOfWeek }) { plan ->
                DayCard(plan = plan, isToday = plan.dayOfWeek == today, onClick = { onOpenDay(plan.dayOfWeek) })
            }
        }
    }
}

@Composable
fun ActiveWorkoutBanner(onClick: () -> Unit) {
    GymCard(onClick = onClick, containerColor = MaterialTheme.colorScheme.primaryContainer) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Entrenamiento en curso", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text("Toca para continuar", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}

@Composable
private fun DayCard(plan: DayPlan, isToday: Boolean, onClick: () -> Unit) {
    GymCard(
        onClick = onClick,
        containerColor = if (isToday) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(dayName(plan.dayOfWeek), style = MaterialTheme.typography.titleMedium)
                    if (isToday) {
                        Spacer(Modifier.width(8.dp))
                        Text("HOY", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (plan.isRestDay) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(Icons.Rounded.SelfImprovement, MaterialTheme.colorScheme.onSurfaceVariant, size = 24)
                        Spacer(Modifier.width(8.dp))
                        Text("Descanso", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    MuscleTags(plan.groups)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        exerciseCountLabel(plan.exercises.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

fun exerciseCountLabel(count: Int): String = when (count) {
    0 -> "Sin ejercicios elegidos"
    1 -> "1 ejercicio"
    else -> "$count ejercicios"
}
