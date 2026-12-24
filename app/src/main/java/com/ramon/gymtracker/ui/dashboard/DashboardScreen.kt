package com.ramon.gymtracker.ui.dashboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ramon.gymtracker.data.db.WorkoutSummary
import com.ramon.gymtracker.domain.SpanishLocale
import com.ramon.gymtracker.domain.countLabel
import com.ramon.gymtracker.domain.formatDuration
import com.ramon.gymtracker.domain.formatLong
import com.ramon.gymtracker.domain.relativeLabel
import com.ramon.gymtracker.domain.toLocalDate
import com.ramon.gymtracker.ui.appViewModel
import com.ramon.gymtracker.ui.theme.Green
import com.ramon.gymtracker.ui.training.elapsedLabel
import com.ramon.gymtracker.ui.training.exerciseCountLabel
import java.time.LocalDate

/**
 * Inicio: qué toca hoy (acción principal), calendario anual de actividad y último entrenamiento.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    onOpenActiveWorkout: () -> Unit,
    onOpenWorkout: (Long) -> Unit,
    onEditRoutine: () -> Unit,
) {
    val viewModel = appViewModel { c, _ -> DashboardViewModel(c) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var selectedDay by rememberSaveable { mutableStateOf<Long?>(null) }
    if (!state.loaded) return

    Scaffold { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 24.dp)) {
            item { Header(state.userName) }
            item {
                TodaySection(
                    state = state,
                    onContinue = onOpenActiveWorkout,
                    onStart = { viewModel.startToday(onOpenActiveWorkout) },
                    onEditRoutine = onEditRoutine,
                )
            }
            item { SectionDivider() }
            item {
                CalendarSection(
                    state = state,
                    onYear = viewModel::changeYear,
                    onDayClick = { date ->
                        val workouts = state.calendar.workoutsByDay[date].orEmpty()
                        if (workouts.size == 1) onOpenWorkout(workouts.first().id) else selectedDay = date.toEpochDay()
                    },
                )
            }
            state.lastWorkout?.let { last ->
                item { SectionDivider() }
                item {
                    SectionLabel("ÚLTIMO ENTRENAMIENTO")
                    WorkoutLine(last, showRelativeDate = true) { onOpenWorkout(last.id) }
                }
            }
        }
    }

    selectedDay?.let { epochDay ->
        val date = LocalDate.ofEpochDay(epochDay)
        ModalBottomSheet(onDismissRequest = { selectedDay = null }) {
            Text(date.formatLong(), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp))
            Spacer(Modifier.height(8.dp))
            state.calendar.workoutsByDay[date].orEmpty().forEach { w ->
                WorkoutLine(w, showRelativeDate = false) { selectedDay = null; onOpenWorkout(w.id) }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (state.userName == null) {
        NameDialog(onSave = viewModel::saveName)
    }
}

@Composable
private fun Header(userName: String?) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp)) {
        Text(
            LocalDate.now().formatLong().uppercase(SpanishLocale),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            if (userName.isNullOrBlank()) "Gym Tracker" else "Hola, $userName",
            style = MaterialTheme.typography.headlineMedium,
        )
    }
}

@Composable
private fun TodaySection(
    state: DashboardUiState,
    onContinue: () -> Unit,
    onStart: () -> Unit,
    onEditRoutine: () -> Unit,
) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        SectionLabel("HOY", padded = false)
        val plan = state.today
        val activeStartedAt = state.activeWorkoutStartedAt
        when {
            activeStartedAt != null -> {
                Text("Entrenamiento en curso", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Llevas ${elapsedLabel(activeStartedAt)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                PrimaryButton("Continuar entrenamiento", onContinue)
            }
            plan == null || state.scheduledDaysPerWeek == 0 -> {
                Text("Sin rutina configurada", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Define qué entrenas cada día para que la app te diga qué toca hoy.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onEditRoutine) { Text("Crear rutina") }
                    OutlinedButton(onClick = onStart) { Text("Entrenamiento libre") }
                }
            }
            plan.isRestDay -> {
                Text("Día de descanso", style = MaterialTheme.typography.titleLarge)
                Text(
                    "No tienes nada programado para hoy.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onStart, contentPadding = PaddingValues(0.dp)) { Text("Entrenar de todos modos") }
            }
            else -> {
                Text(plan.groups.joinToString(" · ") { it.displayName }, style = MaterialTheme.typography.titleLarge)
                Text(
                    if (state.trainedToday) "Ya registraste un entrenamiento hoy" else exerciseCountLabel(plan.exercises.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (state.trainedToday) Green else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                PrimaryButton(if (state.trainedToday) "Iniciar otro entrenamiento" else "Iniciar entrenamiento", onStart)
            }
        }
    }
}

@Composable
private fun PrimaryButton(text: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(52.dp),
        shape = MaterialTheme.shapes.medium,
        colors = ButtonDefaults.buttonColors(containerColor = Green, contentColor = MaterialTheme.colorScheme.onSecondary),
    ) {
        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text(text, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun CalendarSection(state: DashboardUiState, onYear: (Int) -> Unit, onDayClick: (LocalDate) -> Unit) {
    val calendar = state.calendar
    Column(Modifier.padding(vertical = 12.dp)) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                SectionLabel("ACTIVIDAD", padded = false)
                Text(
                    "${countLabel(calendar.daysTrained, "día entrenado", "días entrenados")} en ${calendar.year}",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            IconButton(onClick = { onYear(-1) }, enabled = calendar.canGoBack) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Año anterior")
            }
            Text("${calendar.year}", style = MaterialTheme.typography.labelLarge)
            IconButton(onClick = { onYear(1) }, enabled = calendar.canGoForward) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Año siguiente")
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.padding(horizontal = 16.dp)) {
            ActivityCalendarGrid(calendar.year, calendar.levels, onDayClick)
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                buildString {
                    append("Racha: ${countLabel(state.streak, "día", "días")}")
                    if (state.scheduledDaysPerWeek > 0) append("  ·  Semana: ${state.daysTrainedThisWeek}/${state.scheduledDaysPerWeek}")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            ActivityLegend()
        }
    }
}

@Composable
private fun WorkoutLine(summary: WorkoutSummary, showRelativeDate: Boolean, onClick: () -> Unit) {
    val date = summary.startedAt.toLocalDate()
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                summary.groups.joinToString(" · ") { it.displayName }.ifEmpty { "Entrenamiento" },
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOfNotNull(
                    date.relativeLabel().takeIf { showRelativeDate },
                    countLabel(summary.exerciseCount, "ejercicio", "ejercicios"),
                    formatDuration(summary.finishedAt - summary.startedAt),
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SectionLabel(text: String, padded: Boolean = true) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = if (padded) Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 2.dp) else Modifier.padding(bottom = 2.dp),
    )
}

@Composable
private fun SectionDivider() {
    HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun NameDialog(onSave: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Bienvenido a Gym Tracker") },
        text = {
            Column {
                Text("¿Cómo te llamas? Solo se usa para saludarte en Inicio.")
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(value = name, onValueChange = { name = it.take(30) }, label = { Text("Nombre") }, singleLine = true)
            }
        },
        confirmButton = { Button(onClick = { onSave(name) }, enabled = name.isNotBlank()) { Text("Continuar") } },
        dismissButton = { TextButton(onClick = { onSave("") }) { Text("Omitir") } },
    )
}
