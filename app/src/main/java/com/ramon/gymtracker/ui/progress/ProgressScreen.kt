package com.ramon.gymtracker.ui.progress

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MonitorWeight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ramon.gymtracker.data.db.BodyEntryEntity
import com.ramon.gymtracker.domain.WeightUnit
import com.ramon.gymtracker.domain.formatChart
import com.ramon.gymtracker.domain.formatLong
import com.ramon.gymtracker.domain.formatNumber
import com.ramon.gymtracker.domain.formatShort
import com.ramon.gymtracker.domain.parseDecimal
import com.ramon.gymtracker.ui.appViewModel
import com.ramon.gymtracker.ui.components.ChartPoint
import com.ramon.gymtracker.ui.components.ConfirmDialog
import com.ramon.gymtracker.ui.components.DecimalField
import com.ramon.gymtracker.ui.components.EmptyState
import com.ramon.gymtracker.ui.components.GymCard
import com.ramon.gymtracker.ui.components.GymTopBar
import com.ramon.gymtracker.ui.components.LineChart
import com.ramon.gymtracker.ui.components.ScreenPadding
import com.ramon.gymtracker.ui.components.SectionTitle
import com.ramon.gymtracker.ui.theme.Blue
import com.ramon.gymtracker.ui.theme.Green
import java.time.LocalDate

private val tabs = listOf("Cuerpo", "Objetivos", "Fotos")

@Composable
fun ProgressScreen(onOpenPhoto: (Long) -> Unit) {
    val viewModel = appViewModel { c, _ -> ProgressViewModel(c.database, c.settingsRepository, c.photoStorage) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showBodyDialog by rememberSaveable { mutableStateOf(false) }
    var showGoalDialog by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    // Photo Picker del sistema: no requiere permisos de almacenamiento.
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let(viewModel::importPhoto)
    }
    val pickPhoto = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    LaunchedEffect(message) {
        message?.let { snackbarHostState.showSnackbar(it); viewModel.messageShown() }
    }

    Scaffold(
        topBar = { GymTopBar("Progreso") },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(onClick = {
                when (selectedTab) {
                    0 -> showBodyDialog = true
                    1 -> showGoalDialog = true
                    else -> pickPhoto()
                }
            }) {
                Icon(if (selectedTab == 2) Icons.Rounded.AddAPhoto else Icons.Rounded.Add, contentDescription = "Agregar")
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            PrimaryTabRow(selectedTabIndex = selectedTab, containerColor = MaterialTheme.colorScheme.background) {
                tabs.forEachIndexed { index, title ->
                    Tab(selected = selectedTab == index, onClick = { selectedTab = index }, text = { Text(title) })
                }
            }
            if (!state.loaded) return@Column
            when (selectedTab) {
                0 -> BodyTab(state, onAdd = { showBodyDialog = true }, onDelete = viewModel::deleteBodyEntry)
                1 -> GoalsTab(state, viewModel, onAdd = { showGoalDialog = true })
                else -> PhotosTab(state.photos, onAdd = pickPhoto, onOpenPhoto = onOpenPhoto)
            }
        }
    }

    if (showBodyDialog) {
        BodyEntryDialog(unit = state.unit, onDismiss = { showBodyDialog = false }, onSave = { viewModel.addBodyEntry(it) })
    }
    if (showGoalDialog) {
        GoalDialog(state = state, viewModel = viewModel, onDismiss = { showGoalDialog = false })
    }
}

// ---------------- Pestaña Cuerpo ----------------

@Composable
private fun BodyTab(state: ProgressUiState, onAdd: () -> Unit, onDelete: (BodyEntryEntity) -> Unit) {
    val unit = state.unit
    val weightEntries = remember(state.bodyEntries) { state.bodyEntries.filter { it.weightKg != null }.sortedBy { it.date } }
    var toDelete by remember { mutableStateOf<BodyEntryEntity?>(null) }

    LazyColumn(contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (state.bodyEntries.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Rounded.MonitorWeight,
                    title = "Registra tu peso y medidas",
                    message = "Lleva un control de tu peso corporal y, si quieres, de tus medidas. Ningún campo es obligatorio.",
                    action = { OutlinedButton(onClick = onAdd) { Text("Agregar registro") } },
                )
            }
        }
        if (weightEntries.isNotEmpty()) {
            item {
                GymCard {
                    val latest = weightEntries.last().weightKg!!
                    val first = weightEntries.first().weightKg!!
                    Text("Peso actual", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(unit.format(latest), style = MaterialTheme.typography.headlineMedium)
                        if (weightEntries.size > 1) {
                            val diff = latest - first
                            Spacer(Modifier.width(10.dp))
                            Text(
                                (if (diff > 0) "+" else "") + unit.format(diff) + " desde el inicio",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 6.dp),
                            )
                        }
                    }
                    if (weightEntries.size > 1) {
                        Spacer(Modifier.height(12.dp))
                        LineChart(
                            points = weightEntries.map { ChartPoint(it.date, unit.fromKg(it.weightKg!!)) },
                            color = Blue,
                            startLabel = LocalDate.ofEpochDay(weightEntries.first().date).formatChart(),
                            endLabel = LocalDate.ofEpochDay(weightEntries.last().date).formatChart(),
                            formatY = { "${formatNumber(it, 1)} ${unit.label}" },
                        )
                    } else {
                        Text(
                            "Agrega otro registro para ver tu gráfica de evolución.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        if (state.bodyEntries.isNotEmpty()) item { SectionTitle("Registros") }
        items(state.bodyEntries, key = { it.id }) { entry -> BodyEntryCard(entry, unit, onDelete = { toDelete = entry }) }
        item { Spacer(Modifier.height(72.dp)) }
    }

    toDelete?.let { entry ->
        ConfirmDialog(
            title = "Eliminar registro",
            message = "Se eliminará el registro del ${LocalDate.ofEpochDay(entry.date).formatShort()}.",
            confirmText = "Eliminar",
            destructive = true,
            onConfirm = { onDelete(entry) },
            onDismiss = { toDelete = null },
        )
    }
}

@Composable
private fun BodyEntryCard(entry: BodyEntryEntity, unit: WeightUnit, onDelete: () -> Unit) {
    val measures = listOfNotNull(
        entry.bodyFatPercent?.let { "Grasa ${formatNumber(it, 1)} %" },
        entry.chestCm?.let { "Pecho ${formatNumber(it, 1)} cm" },
        entry.waistCm?.let { "Cintura ${formatNumber(it, 1)} cm" },
        entry.hipCm?.let { "Cadera ${formatNumber(it, 1)} cm" },
        entry.armCm?.let { "Brazo ${formatNumber(it, 1)} cm" },
        entry.legCm?.let { "Pierna ${formatNumber(it, 1)} cm" },
    )
    GymCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(LocalDate.ofEpochDay(entry.date).formatShort(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                entry.weightKg?.let { Text(unit.format(it), style = MaterialTheme.typography.titleLarge) }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar registro", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (measures.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(measures.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BodyEntryDialog(unit: WeightUnit, onDismiss: () -> Unit, onSave: (BodyEntryEntity) -> Unit) {
    var dateEpochDay by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    var weight by rememberSaveable { mutableStateOf("") }
    var fat by rememberSaveable { mutableStateOf("") }
    var chest by rememberSaveable { mutableStateOf("") }
    var waist by rememberSaveable { mutableStateOf("") }
    var hip by rememberSaveable { mutableStateOf("") }
    var arm by rememberSaveable { mutableStateOf("") }
    var leg by rememberSaveable { mutableStateOf("") }
    var showMeasures by rememberSaveable { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    val entry = BodyEntryEntity(
        date = dateEpochDay,
        weightKg = parseDecimal(weight)?.takeIf { it > 0 }?.let(unit::toKg),
        bodyFatPercent = parseDecimal(fat)?.takeIf { it in 0.0..100.0 },
        chestCm = parseDecimal(chest)?.takeIf { it > 0 },
        waistCm = parseDecimal(waist)?.takeIf { it > 0 },
        hipCm = parseDecimal(hip)?.takeIf { it > 0 },
        armCm = parseDecimal(arm)?.takeIf { it > 0 },
        legCm = parseDecimal(leg)?.takeIf { it > 0 },
    )
    val hasAnyValue = listOf(entry.weightKg, entry.bodyFatPercent, entry.chestCm, entry.waistCm, entry.hipCm, entry.armCm, entry.legCm).any { it != null }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nuevo registro") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { showDatePicker = true }) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(LocalDate.ofEpochDay(dateEpochDay).formatLong())
                }
                DecimalField(weight, { weight = it }, "Peso corporal", suffix = unit.label)
                TextButton(onClick = { showMeasures = !showMeasures }) {
                    Text(if (showMeasures) "Ocultar medidas" else "Agregar medidas (opcional)")
                    Icon(if (showMeasures) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null)
                }
                AnimatedVisibility(showMeasures) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DecimalField(fat, { fat = it }, "Grasa corporal", suffix = "%")
                        DecimalField(chest, { chest = it }, "Pecho", suffix = "cm")
                        DecimalField(waist, { waist = it }, "Cintura", suffix = "cm")
                        DecimalField(hip, { hip = it }, "Cadera", suffix = "cm")
                        DecimalField(arm, { arm = it }, "Brazo", suffix = "cm")
                        DecimalField(leg, { leg = it }, "Pierna", suffix = "cm")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = hasAnyValue, onClick = { onSave(entry); onDismiss() }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = dateEpochDay * MILLIS_PER_DAY,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis / MILLIS_PER_DAY <= LocalDate.now().toEpochDay()
            },
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { dateEpochDay = it / MILLIS_PER_DAY }
                    showDatePicker = false
                }) { Text("Aceptar") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancelar") } },
        ) { DatePicker(state = pickerState) }
    }
}

private const val MILLIS_PER_DAY = 86_400_000L

/** Color de la barra de progreso según el estado del objetivo. */
fun goalColor(completed: Boolean) = if (completed) Green else Blue
