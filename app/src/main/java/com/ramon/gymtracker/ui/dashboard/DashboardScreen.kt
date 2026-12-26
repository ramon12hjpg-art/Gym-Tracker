package com.ramon.gymtracker.ui.dashboard

import com.ramon.gymtracker.ui.components.IconBadge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Share
import com.ramon.gymtracker.domain.ShareCard
import com.ramon.gymtracker.domain.ShareCards
import com.ramon.gymtracker.domain.ShareDayState
import com.ramon.gymtracker.domain.ShareWeekDay
import com.ramon.gymtracker.ui.share.ShareCardDialog
import androidx.compose.ui.unit.sp
import com.ramon.gymtracker.ui.theme.Amber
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
import com.ramon.gymtracker.ui.settings.PersonalDataDialog
import com.ramon.gymtracker.ui.settings.PersonalDataViewModel
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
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
import com.ramon.gymtracker.ui.appContainer
import com.ramon.gymtracker.ui.appViewModel
import com.ramon.gymtracker.ui.theme.Green
import com.ramon.gymtracker.ui.training.elapsedLabel
import com.ramon.gymtracker.ui.training.exerciseCountLabel
import java.time.LocalDate
import kotlinx.coroutines.launch

/**
 * Inicio: qué toca hoy (acción principal), calendario anual de actividad y último entrenamiento.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    onOpenActiveWorkout: () -> Unit,
    onOpenWorkout: (Long) -> Unit,
    onEditRoutine: () -> Unit,
    onOpenAccount: (google: Boolean) -> Unit,
) {
    val viewModel = appViewModel { c, _ -> DashboardViewModel(c) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lastExtra by viewModel.lastExtra.collectAsStateWithLifecycle()
    val rankUps by viewModel.rankUps.collectAsStateWithLifecycle()
    var selectedDay by rememberSaveable { mutableStateOf<Long?>(null) }
    if (!state.loaded) return

    Scaffold { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 24.dp)) {
            // 1.20.0: primero lo que toca hoy; la racha y la semana van juntas después.
            item { Header(state) }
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
                Column(Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
                    StreakRow(state)
                    Spacer(Modifier.height(16.dp))
                    WeekRow(state.week)
                }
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
                    WorkoutLine(
                        last,
                        showRelativeDate = true,
                        extra = lastExtra?.takeIf { it.workoutId == last.id },
                        unit = state.unit,
                    ) { onOpenWorkout(last.id) }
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

    if (rankUps.isNotEmpty()) RankUpDialog(rankUps, onDismiss = viewModel::rankUpsShown)

    // Una sola vez (al instalar o al actualizar a 1.8.0) se ofrece la cuenta opcional; después, el nombre.
    val container = appContainer()
    val settings by container.settingsRepository.settings.collectAsStateWithLifecycle(initialValue = null)
    val account by container.accountRepository.state.collectAsStateWithLifecycle(initialValue = null)
    val scope = rememberCoroutineScope()
    val personalVm = appViewModel { c, _ -> PersonalDataViewModel(c.settingsRepository, c.database) }
    val personal by personalVm.data.collectAsStateWithLifecycle()
    val offerAccount = settings?.accountOfferShown == false && account != null && account?.session == null
    fun choose(action: () -> Unit) {
        scope.launch { container.settingsRepository.setAccountOfferShown() }
        action()
    }
    if (offerAccount) {
        AccountOfferDialog(
            onGoogle = { choose { onOpenAccount(true) } },
            onEmail = { choose { onOpenAccount(false) } },
            onLater = { choose {} },
        )
    } else if (personal?.complete == false) {
        // 1.13.0: sexo, año de nacimiento, estatura y peso son obligatorios (incluye el nombre opcional).
        PersonalDataDialog(required = true, onDone = {})
    } else if (settings != null && state.userName == null) {
        NameDialog(onSave = viewModel::saveName)
    }
}

@Composable
private fun Header(state: DashboardUiState) {
    val userName = state.userName
    var showShare by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp)) {
        Text(
            LocalDate.now().formatLong().uppercase(SpanishLocale),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (userName.isNullOrBlank()) "Gym Tracker" else "Hola, $userName",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { showShare = true }) {
                Icon(Icons.Rounded.Share, contentDescription = "Compartir racha", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if (showShare) {
        ShareCardDialog(streakShareCard(state), onDismiss = { showShare = false })
    }
}

private val weekLetters = listOf("L", "M", "M", "J", "V", "S", "D")

private fun streakShareCard(state: DashboardUiState): ShareCard {
    val today = LocalDate.now()
    return ShareCards.streak(
        dateLabel = today.formatLong(),
        streak = state.streak,
        bestStreak = state.bestStreak,
        daysThisWeek = state.daysTrainedThisWeek,
        scheduledPerWeek = state.scheduledDaysPerWeek,
        week = state.week.mapIndexed { i, day ->
            ShareWeekDay(
                letter = weekLetters[i],
                state = when {
                    day.trained -> ShareDayState.TRAINED
                    day.scheduled -> ShareDayState.SCHEDULED
                    else -> ShareDayState.REST
                },
                isToday = day.date == today,
            )
        },
    )
}

/** Racha: número grande, fuego, qué sigue hoy y avance hacia la mejor racha. */
@Composable
private fun StreakRow(state: DashboardUiState) {
    val streak = state.streak
    val best = state.bestStreak
    val active = streak > 0
    val todayScheduled = state.week.firstOrNull { it.date == LocalDate.now() }?.scheduled == true
    val accent = if (active) Amber else MaterialTheme.colorScheme.onSurfaceVariant
    if (!active) {
        // Sin racha: nada de un "0" gigante. Se invita a empezar y se recuerda la mejor marca.
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(Icons.Rounded.LocalFireDepartment, Amber, size = 44)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(
                    when {
                        state.activeWorkoutStartedAt != null -> "Termina tu entrenamiento para empezar una racha"
                        todayScheduled -> "Entrena hoy para empezar una racha"
                        else -> "Tu próxima racha empieza el siguiente día de entreno"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                if (best > 0) {
                    Text(
                        "Tu mejor racha: ${countLabel(best, "día", "días")}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        return
    }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "$streak",
                fontSize = 64.sp,
                lineHeight = 64.sp,
                letterSpacing = (-2).sp,
                fontWeight = FontWeight.Bold,
                color = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(14.dp))
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.LocalFireDepartment, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        when (streak) {
                            0 -> "Sin racha activa"
                            1 -> "día de racha"
                            else -> "días de racha"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    when {
                        state.trainedToday -> "Hoy ya sumaste a tu racha"
                        state.activeWorkoutStartedAt != null -> "Termina tu entrenamiento para sumar"
                        todayScheduled && streak == 0 -> "Entrena hoy para empezar una racha"
                        todayScheduled -> "Entrena hoy para llegar a ${streak + 1}"
                        else -> "Hoy descansas; tu racha sigue"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (state.trainedToday) Green else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (best > 0) {
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Mejor racha: ${countLabel(best, "día", "días")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    if (streak >= best) "Es tu mejor racha" else "Faltan ${best - streak + 1} para superarla",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (streak >= best) FontWeight.Bold else FontWeight.Normal,
                    color = if (streak >= best) Amber else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier.fillMaxWidth().height(6.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape)
            ) {
                Box(
                    Modifier.fillMaxWidth((streak.toFloat() / best).coerceIn(0f, 1f)).height(6.dp)
                        .background(Amber, CircleShape)
                )
            }
        }
    }
}

/** L M M J V S D de esta semana: verde = entrenado, aro = toca, punto = descanso. */
@Composable
private fun WeekRow(week: List<WeekDayState>) {
    val today = LocalDate.now()
    val letters = listOf("L", "M", "M", "J", "V", "S", "D")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        week.forEachIndexed { i, day ->
            val isToday = day.date == today
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    letters[i],
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                    color = if (isToday) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                    when {
                        day.trained -> Box(
                            Modifier.size(32.dp).background(Green, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = "Entrenado", tint = MaterialTheme.colorScheme.background, modifier = Modifier.size(20.dp))
                        }
                        day.scheduled -> Box(
                            Modifier.size(32.dp).border(
                                2.dp,
                                if (isToday) Green else MaterialTheme.colorScheme.outline,
                                CircleShape,
                            )
                        )
                        else -> Box(Modifier.size(6.dp).background(MaterialTheme.colorScheme.outline, CircleShape))
                    }
                }
            }
        }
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
                if (state.scheduledDaysPerWeek > 0) "Semana: ${state.daysTrainedThisWeek}/${state.scheduledDaysPerWeek}" else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            ActivityLegend()
        }
    }
}

@Composable
private fun WorkoutLine(
    summary: WorkoutSummary,
    showRelativeDate: Boolean,
    extra: LastWorkoutExtra? = null,
    unit: com.ramon.gymtracker.domain.WeightUnit = com.ramon.gymtracker.domain.WeightUnit.KG,
    onClick: () -> Unit,
) {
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
            if (extra != null && (extra.volumeKg > 0 || extra.records > 0)) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (extra.volumeKg > 0) {
                        com.ramon.gymtracker.ui.components.ValueWithUnit(
                            com.ramon.gymtracker.domain.formatNumber(unit.fromKg(extra.volumeKg), 0),
                            "${unit.label} de volumen",
                            style = com.ramon.gymtracker.ui.theme.NumericMediumStyle,
                        )
                    }
                    if (extra.records > 0) {
                        Spacer(Modifier.width(16.dp))
                        Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            countLabel(extra.records, "récord", "récords"),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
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
private fun AccountOfferDialog(onGoogle: () -> Unit, onEmail: () -> Unit, onLater: () -> Unit) {
    AlertDialog(
        onDismissRequest = {},
        title = { Text("Bienvenido a Gym Tracker") },
        text = {
            Column {
                Text(
                    "Con una cuenta podrás agregar amigos y compartir tus entrenamientos cuando tú quieras. " +
                        "Es opcional: la app funciona igual sin cuenta y tus datos se quedan en este teléfono.",
                )
                Spacer(Modifier.height(16.dp))
                Button(onClick = onGoogle, modifier = Modifier.fillMaxWidth()) { Text("Continuar con Google") }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onEmail, modifier = Modifier.fillMaxWidth()) { Text("Usar correo y contraseña") }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Puedes hacerlo después en Ajustes › Cuenta.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = onLater) { Text("Ahora no") } },
    )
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

/** Celebración al subir de rango (1.20.0): el color del metal de cada grupo y una vibración. */
@Composable
private fun RankUpDialog(ups: List<com.ramon.gymtracker.domain.MuscleRank>, onDismiss: () -> Unit) {
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.LaunchedEffect(Unit) { view.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS) }
    val top = com.ramon.gymtracker.ui.theme.RankColors[ups.first().rank.ordinal]
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = top, modifier = Modifier.size(40.dp)) },
        title = { Text(if (ups.size == 1) "Subiste de rango" else "Subiste de rango en ${ups.size} músculos") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ups.forEach { r ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        com.ramon.gymtracker.ui.progress.RankDot(r.rank, 14)
                        Spacer(Modifier.width(10.dp))
                        Text(r.group.displayName, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Text(
                            r.rank.label,
                            style = MaterialTheme.typography.titleMedium,
                            color = com.ramon.gymtracker.ui.theme.RankColors[r.rank.ordinal],
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Genial") } },
    )
}

