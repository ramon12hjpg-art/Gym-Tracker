package com.ramon.gymtracker.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ramon.gymtracker.domain.countLabel
import com.ramon.gymtracker.domain.dayInitial
import com.ramon.gymtracker.domain.dayName
import com.ramon.gymtracker.domain.formatLong
import com.ramon.gymtracker.domain.relativeLabel
import com.ramon.gymtracker.domain.toLocalDate
import com.ramon.gymtracker.ui.appViewModel
import com.ramon.gymtracker.ui.components.BarChart
import com.ramon.gymtracker.ui.components.BarValue
import com.ramon.gymtracker.ui.components.GymCard
import com.ramon.gymtracker.ui.components.IconBadge
import com.ramon.gymtracker.ui.components.MuscleTags
import com.ramon.gymtracker.ui.components.ScreenPadding
import com.ramon.gymtracker.ui.components.SectionTitle
import com.ramon.gymtracker.ui.components.StatCard
import com.ramon.gymtracker.ui.theme.Amber
import com.ramon.gymtracker.ui.theme.Blue
import com.ramon.gymtracker.ui.theme.Green
import com.ramon.gymtracker.ui.theme.Purple
import com.ramon.gymtracker.ui.training.ActiveWorkoutBanner
import java.time.LocalDate
import java.time.LocalTime

@Composable
fun DashboardScreen(
    onOpenActiveWorkout: () -> Unit,
    onOpenDay: (Int) -> Unit,
    onOpenWorkout: (Long) -> Unit,
    onEditRoutine: () -> Unit,
) {
    val viewModel = appViewModel { c, _ -> DashboardViewModel(c.database, c.settingsRepository) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    if (!state.loaded) return

    Scaffold { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = ScreenPadding,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Greeting(state.userName) }
            if (state.hasActiveWorkout) item { ActiveWorkoutBanner(onOpenActiveWorkout) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatCard(
                        icon = Icons.Rounded.LocalFireDepartment,
                        value = state.streak.toString(),
                        label = if (state.streak == 1) "día de racha" else "días de racha",
                        accent = Amber,
                        modifier = Modifier.weight(1f),
                    )
                    StatCard(
                        icon = Icons.Rounded.Today,
                        value = if (state.scheduledDaysPerWeek > 0) "${state.daysTrainedThisWeek}/${state.scheduledDaysPerWeek}" else "${state.daysTrainedThisWeek}",
                        label = "días esta semana",
                        accent = Green,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StatCard(
                        icon = Icons.Rounded.CalendarMonth,
                        value = state.workoutsThisYear.toString(),
                        label = "entrenamientos en ${LocalDate.now().year}",
                        accent = Purple,
                        modifier = Modifier.weight(1f),
                    )
                    StatCard(
                        icon = Icons.Rounded.MonitorWeight,
                        value = state.latestWeight?.weightKg?.let { state.unit.format(it) } ?: "—",
                        label = state.latestWeight?.let { "peso · ${LocalDate.ofEpochDay(it.date).relativeLabel().lowercase()}" } ?: "sin registros de peso",
                        accent = Blue,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            item { WeekCard(state) }
            item { SectionTitle("Próximo entrenamiento") }
            item {
                val next = state.nextWorkout
                if (next == null) {
                    GymCard(onClick = onEditRoutine) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconBadge(Icons.Rounded.EventAvailable, Purple)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Sin rutina configurada", style = MaterialTheme.typography.titleMedium)
                                Text("Configura tu rutina semanal para ver aquí tu próximo entrenamiento.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                } else {
                    GymCard(onClick = { onOpenDay(next.plan.dayOfWeek) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                val whenLabel = when (next.date) {
                                    LocalDate.now() -> "Hoy"
                                    LocalDate.now().plusDays(1) -> "Mañana"
                                    else -> dayName(next.plan.dayOfWeek)
                                }
                                Text(whenLabel, style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(8.dp))
                                MuscleTags(next.plan.groups)
                            }
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            item { SectionTitle("Último entrenamiento") }
            item {
                val last = state.lastWorkout
                if (last == null) {
                    GymCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconBadge(Icons.Rounded.FitnessCenter, Green)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                "Aún no registras entrenamientos. Inicia uno desde la pestaña Entrenar.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    GymCard(onClick = { onOpenWorkout(last.id) }) {
                        val date = last.startedAt.toLocalDate()
                        Text(date.relativeLabel(), style = MaterialTheme.typography.titleMedium)
                        Text(date.formatLong(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        MuscleTags(last.groups)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "${countLabel(last.exerciseCount, "ejercicio", "ejercicios")} · ${countLabel(last.setCount, "serie", "series")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    if (state.userName == null) {
        NameDialog(onSave = viewModel::saveName)
    }
}

@Composable
private fun Greeting(userName: String?) {
    val hour = LocalTime.now().hour
    val salutation = when (hour) {
        in 5..11 -> "Buenos días"
        in 12..18 -> "Buenas tardes"
        else -> "Buenas noches"
    }
    Column(Modifier.padding(top = 8.dp, bottom = 4.dp)) {
        Text(
            if (userName.isNullOrBlank()) "$salutation 👋" else "$salutation, $userName 👋",
            style = MaterialTheme.typography.headlineMedium,
        )
        Text(
            LocalDate.now().formatLong(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun WeekCard(state: DashboardUiState) {
    val today = LocalDate.now()
    GymCard {
        Text("Esta semana", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            state.week.forEach { day ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        dayInitial(day.date.dayOfWeek.value),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (day.date == today) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (day.date == today) FontWeight.Bold else FontWeight.Normal,
                    )
                    Spacer(Modifier.height(6.dp))
                    DayDot(trained = day.trained, scheduled = day.scheduled, isToday = day.date == today, isFuture = day.date.isAfter(today))
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("Series completadas por día", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        BarChart(
            bars = state.week.map { BarValue(dayInitial(it.date.dayOfWeek.value), it.setCount, it.date == today) },
            color = Purple,
        )
    }
}

@Composable
private fun DayDot(trained: Boolean, scheduled: Boolean, isToday: Boolean, isFuture: Boolean) {
    val size = 34.dp
    when {
        trained -> Box(
            Modifier.size(size).background(Green, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.Check, contentDescription = "Entrenado", tint = Color(0xFF05250F), modifier = Modifier.size(20.dp)) }
        scheduled -> Box(
            Modifier.size(size).border(2.dp, if (isToday) Purple else MaterialTheme.colorScheme.outline, CircleShape)
                .background(if (!isFuture && !isToday) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent, CircleShape),
        )
        else -> Box(Modifier.size(size).background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f), CircleShape))
    }
}

/** Se muestra una sola vez para personalizar el saludo. */
@Composable
private fun NameDialog(onSave: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = {},
        title = { Text("¡Bienvenido a Gym Tracker!") },
        text = {
            Column {
                Text("¿Cómo te llamas? Lo usaremos para saludarte.")
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(value = name, onValueChange = { name = it.take(30) }, label = { Text("Nombre") }, singleLine = true)
            }
        },
        confirmButton = { Button(onClick = { onSave(name) }, enabled = name.isNotBlank()) { Text("Continuar") } },
        dismissButton = { TextButton(onClick = { onSave("") }) { Text("Omitir") } },
    )
}
