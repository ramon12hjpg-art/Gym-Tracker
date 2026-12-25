package com.ramon.gymtracker.ui.training

import com.ramon.gymtracker.ui.components.exercisePhoto
import androidx.compose.material.icons.rounded.SwapVert
import com.ramon.gymtracker.ui.components.ReorderDialog
import androidx.compose.material3.IconButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import com.ramon.gymtracker.data.catalog.Equipment
import com.ramon.gymtracker.ui.appContainer
import com.ramon.gymtracker.ui.components.ExerciseThumb
import com.ramon.gymtracker.ui.theme.color
import com.ramon.gymtracker.ui.theme.Green
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.ramon.gymtracker.data.DayPlan
import com.ramon.gymtracker.data.WorkoutRepository
import com.ramon.gymtracker.data.db.RoutineDao
import com.ramon.gymtracker.data.db.WorkoutDao
import com.ramon.gymtracker.data.model.ExerciseType
import com.ramon.gymtracker.data.model.MuscleGroup
import com.ramon.gymtracker.data.observeWeekPlan
import com.ramon.gymtracker.domain.dayName
import com.ramon.gymtracker.ui.appViewModel
import com.ramon.gymtracker.ui.components.EmptyState
import com.ramon.gymtracker.ui.components.GymTopBar
import com.ramon.gymtracker.ui.navigation.DayDetailRoute
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DayDetailUiState(val plan: DayPlan, val hasActiveWorkout: Boolean)

class DayDetailViewModel(
    savedState: SavedStateHandle,
    private val routineDao: RoutineDao,
    workoutDao: WorkoutDao,
    private val workoutRepository: WorkoutRepository,
) : ViewModel() {
    val dayOfWeek = savedState.toRoute<DayDetailRoute>().dayOfWeek

    val uiState: StateFlow<DayDetailUiState?> = combine(
        routineDao.observeWeekPlan().map { week -> week.first { it.dayOfWeek == dayOfWeek } },
        workoutDao.observeActiveWorkout(),
    ) { plan, active -> DayDetailUiState(plan, active != null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Inicia el entrenamiento con los ejercicios del día (o vacío si es descanso). */
    fun reorder(exerciseIds: List<Long>) = viewModelScope.launch { routineDao.reorderDay(dayOfWeek, exerciseIds) }

    fun startWorkout(onStarted: () -> Unit) {
        viewModelScope.launch {
            val plan = uiState.value?.plan
            workoutRepository.startWorkout(if (plan == null || plan.isRestDay) null else dayOfWeek)
            onStarted()
        }
    }
}

@Composable
fun DayDetailScreen(
    onBack: () -> Unit,
    onEditGroupExercises: (Int, MuscleGroup) -> Unit,
    onEditRoutine: () -> Unit,
    onWorkoutStarted: () -> Unit,
) {
    val viewModel = appViewModel { c, saved ->
        DayDetailViewModel(saved, c.database.routineDao(), c.database.workoutDao(), c.workoutRepository)
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showReorder by remember { mutableStateOf(false) }
    if (showReorder) state?.let { s ->
        ReorderDialog(
            title = "Orden del entrenamiento",
            items = s.plan.exercises,
            label = { it.name },
            sublabel = { it.muscleGroup.displayName },
            onDismiss = { showReorder = false },
            onSave = { list -> viewModel.reorder(list.map { it.id }); showReorder = false },
        )
    }

    Scaffold(
        topBar = {
            GymTopBar(dayName(viewModel.dayOfWeek), onBack = onBack, actions = {
                if ((state?.plan?.exercises?.size ?: 0) >= 2) {
                    IconButton(onClick = { showReorder = true }) { Icon(Icons.Rounded.SwapVert, contentDescription = "Orden del entrenamiento") }
                }
            })
        },
        bottomBar = {
            state?.let { s ->
                Column(Modifier.navigationBarsPadding().padding(16.dp)) {
                    if (s.hasActiveWorkout) {
                        Button(onClick = onWorkoutStarted, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                            Text("Continuar entrenamiento en curso")
                        }
                    } else {
                        val label = if (s.plan.isRestDay) "Entrenar de todos modos" else "Iniciar entrenamiento"
                        Button(
                            onClick = { viewModel.startWorkout(onWorkoutStarted) },
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Green, contentColor = MaterialTheme.colorScheme.onSecondary),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(label)
                        }
                    }
                }
            }
        },
    ) { padding ->
        val s = state ?: return@Scaffold
        val catalog = appContainer().catalog
        LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (s.plan.isRestDay) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.SelfImprovement,
                        title = "Día de descanso",
                        message = "No hay grupos musculares asignados a este día. Puedes agregarlos desde Editar rutina " +
                            "o iniciar un entrenamiento libre.",
                        action = { OutlinedButton(onClick = onEditRoutine) { Text("Editar rutina") } },
                    )
                }
            }
            items(s.plan.groups, key = { it.name }) { group ->
                val exercises = s.plan.exercisesFor(group)
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(group.displayName.uppercase(), style = MaterialTheme.typography.labelLarge, color = group.color(), modifier = Modifier.weight(1f))
                    TextButton(onClick = { onEditGroupExercises(viewModel.dayOfWeek, group) }) {
                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.padding(end = 4.dp))
                        Text(if (exercises.isEmpty()) "Elegir ejercicios" else "Editar")
                    }
                }
                if (exercises.isEmpty()) {
                    Text(
                        "Aún no eliges ejercicios para este grupo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                } else {
                    exercises.forEach { exercise ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            ExerciseThumb(catalog.get(exercise.catalogKey), exercise.muscleGroup, 40.dp, photo = exercisePhoto(exercise))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(exercise.name, style = MaterialTheme.typography.bodyLarge)
                                Equipment.fromNameOrNull(exercise.equipment)?.let {
                                    Text(it.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (exercise.type == ExerciseType.TIME) {
                                Icon(Icons.Rounded.Timer, contentDescription = "Por tiempo", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
                HorizontalDivider(Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}
