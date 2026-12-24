package com.ramon.gymtracker.ui.training

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ramon.gymtracker.data.DayPlan
import com.ramon.gymtracker.data.db.RoutineDao
import com.ramon.gymtracker.data.model.MuscleGroup
import com.ramon.gymtracker.data.observeWeekPlan
import com.ramon.gymtracker.domain.dayName
import com.ramon.gymtracker.ui.appViewModel
import com.ramon.gymtracker.ui.components.GymCard
import com.ramon.gymtracker.ui.components.GymTopBar
import com.ramon.gymtracker.ui.components.ScreenPadding
import com.ramon.gymtracker.ui.theme.color
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class RoutineEditViewModel(private val routineDao: RoutineDao) : ViewModel() {
    val week: StateFlow<List<DayPlan>?> = routineDao.observeWeekPlan()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Se guarda al instante: no hay botón de "guardar" que olvidar. */
    // Lee el estado actual de la base para no perder toques rápidos consecutivos.
    private val mutex = Mutex()

    fun toggleGroup(plan: DayPlan, group: MuscleGroup) {
        viewModelScope.launch {
            mutex.withLock {
                val current = routineDao.getDayMuscles()
                    .filter { it.dayOfWeek == plan.dayOfWeek }
                    .map { it.muscleGroup }
                    .toMutableSet()
                if (!current.add(group)) current.remove(group)
                routineDao.setDayMuscles(plan.dayOfWeek, current)
            }
        }
    }
}

@Composable
fun RoutineEditScreen(onBack: () -> Unit) {
    val viewModel = appViewModel { c, _ -> RoutineEditViewModel(c.database.routineDao()) }
    val week by viewModel.week.collectAsStateWithLifecycle()

    Scaffold(topBar = { GymTopBar("Editar rutina", onBack = onBack) }) { padding ->
        val days = week ?: return@Scaffold
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = ScreenPadding,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    "Selecciona los grupos musculares de cada día. Un día sin grupos es día de descanso. " +
                        "Los cambios se guardan automáticamente y no afectan tu historial.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(days, key = { it.dayOfWeek }) { plan ->
                GymCard {
                    Text(dayName(plan.dayOfWeek), style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (plan.isRestDay) "Descanso" else plan.groups.joinToString { it.displayName },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MuscleGroup.entries.forEach { group ->
                            val selected = group in plan.groups
                            FilterChip(
                                selected = selected,
                                onClick = { viewModel.toggleGroup(plan, group) },
                                label = { Text(group.displayName) },
                                leadingIcon = if (selected) {
                                    { Icon(Icons.Rounded.Check, contentDescription = null) }
                                } else null,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = group.color().copy(alpha = 0.22f),
                                    selectedLabelColor = group.color(),
                                    selectedLeadingIconColor = group.color(),
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}
