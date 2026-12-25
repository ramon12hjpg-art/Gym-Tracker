package com.ramon.gymtracker.ui.history

import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.IconButton
import com.ramon.gymtracker.domain.ShareCards
import com.ramon.gymtracker.domain.formatLong
import com.ramon.gymtracker.ui.share.ShareCardDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ramon.gymtracker.AppContainer
import com.ramon.gymtracker.data.db.ExerciseEntity
import com.ramon.gymtracker.data.db.PersonalRecordEntity
import com.ramon.gymtracker.domain.WeightUnit
import com.ramon.gymtracker.domain.formatShort
import com.ramon.gymtracker.domain.parseDecimal
import com.ramon.gymtracker.ui.appViewModel
import com.ramon.gymtracker.ui.components.ConfirmDialog
import com.ramon.gymtracker.ui.components.DecimalField
import com.ramon.gymtracker.ui.components.EmptyState
import com.ramon.gymtracker.ui.components.GymTopBar
import com.ramon.gymtracker.ui.training.ExerciseSearchSheet
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

data class RecordsUiState(val records: List<PersonalRecordEntity>, val unit: WeightUnit)

/** Récords personales registrados a mano. No se generan solos a partir del historial. */
class RecordsViewModel(private val container: AppContainer) : ViewModel() {
    private val dao = container.database.personalRecordDao()

    val uiState: StateFlow<RecordsUiState?> = combine(dao.observeAll(), container.settingsRepository.settings) { r, s ->
        RecordsUiState(r, s.weightUnit)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val exercises: StateFlow<List<ExerciseEntity>> = container.database.exerciseDao().observeActive()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun save(record: PersonalRecordEntity) = viewModelScope.launch {
        if (record.id == 0L) dao.insert(record) else dao.update(record)
    }

    fun delete(record: PersonalRecordEntity) = viewModelScope.launch { dao.delete(record) }
}

@Composable
fun RecordsScreen(onBack: () -> Unit) {
    val viewModel = appViewModel { c, _ -> RecordsViewModel(c) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val exercises by viewModel.exercises.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<PersonalRecordEntity?>(null) }
    var creating by rememberSaveable { mutableStateOf(false) }
    var sharing by remember { mutableStateOf<PersonalRecordEntity?>(null) }

    Scaffold(
        topBar = { GymTopBar("Récords personales", onBack = onBack) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { creating = true },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("Nuevo récord") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
    ) { padding ->
        val s = state ?: return@Scaffold
        if (s.records.isEmpty()) {
            Column(Modifier.padding(padding)) {
                EmptyState(
                    icon = Icons.Rounded.EmojiEvents,
                    title = "Aún no hay récords",
                    message = "Registra tus mejores marcas a mano. También puedes guardar una serie desde el entrenamiento " +
                        "con la opción \"Guardar en récords\".",
                )
            }
            return@Scaffold
        }
        // Agrupados por ejercicio, el más reciente primero.
        val grouped = s.records.groupBy { it.exerciseId }.values.sortedByDescending { list -> list.maxOf { it.date } }
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 96.dp)) {
            grouped.forEach { list ->
                item(key = "h${list.first().exerciseId}") {
                    Text(
                        list.first().exerciseName,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                    )
                }
                items(list.sortedByDescending { it.date }, key = { it.id }) { record ->
                    Row(
                        Modifier.fillMaxWidth().clickable { editing = record }.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                (if (record.weightKg > 0) "${s.unit.format(record.weightKg)} × " else "") + "${record.reps} reps",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            if (record.note.isNotBlank()) {
                                Text(record.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Text(
                            LocalDate.ofEpochDay(record.date).formatShort(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        IconButton(onClick = { sharing = record }) {
                            Icon(Icons.Rounded.Share, contentDescription = "Compartir récord", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }

    val unit = state?.unit ?: WeightUnit.KG
    sharing?.let { record ->
        ShareCardDialog(
            ShareCards.record(
                dateLabel = LocalDate.ofEpochDay(record.date).formatLong(),
                exerciseName = record.exerciseName,
                valueLabel = (if (record.weightKg > 0) "${unit.format(record.weightKg)} × " else "") + "${record.reps} reps",
                note = record.note,
                streak = 0,
            ),
            onDismiss = { sharing = null },
        )
    }
    if (creating || editing != null) {
        RecordDialog(
            initial = editing,
            unit = unit,
            exercises = exercises,
            onSave = { viewModel.save(it); creating = false; editing = null },
            onDelete = editing?.let { r -> { viewModel.delete(r); editing = null } },
            onDismiss = { creating = false; editing = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecordDialog(
    initial: PersonalRecordEntity?,
    unit: WeightUnit,
    exercises: List<ExerciseEntity>,
    onSave: (PersonalRecordEntity) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var exerciseId by remember { mutableStateOf(initial?.exerciseId) }
    var exerciseName by remember { mutableStateOf(initial?.exerciseName.orEmpty()) }
    var weight by remember { mutableStateOf(initial?.weightKg?.takeIf { it > 0 }?.let { unit.format(it, withUnit = false) }.orEmpty()) }
    var reps by remember { mutableStateOf(initial?.reps?.toString().orEmpty()) }
    var date by remember { mutableStateOf(initial?.date?.let(LocalDate::ofEpochDay) ?: LocalDate.now()) }
    var note by remember { mutableStateOf(initial?.note.orEmpty()) }
    var pickExercise by remember { mutableStateOf(false) }
    var pickDate by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val repsValue = reps.toIntOrNull() ?: 0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Nuevo récord" else "Editar récord") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = { pickExercise = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(exerciseName.ifEmpty { "Elegir ejercicio" })
                }
                Row {
                    DecimalField(weight, { weight = it }, "Peso", Modifier.weight(1f), suffix = unit.label)
                    Spacer(Modifier.width(8.dp))
                    OutlinedTextField(
                        value = reps,
                        onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) reps = it },
                        label = { Text("Reps") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedButton(onClick = { pickDate = true }, modifier = Modifier.fillMaxWidth()) { Text("Fecha: ${date.formatShort()}") }
                OutlinedTextField(
                    value = note,
                    onValueChange = { if (it.length <= 200) note = it },
                    label = { Text("Nota (opcional)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (onDelete != null) {
                    TextButton(onClick = { confirmDelete = true }) { Text("Eliminar récord", color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = exerciseId != null && repsValue > 0,
                onClick = {
                    onSave(
                        PersonalRecordEntity(
                            id = initial?.id ?: 0,
                            exerciseId = exerciseId!!,
                            exerciseName = exerciseName,
                            weightKg = unit.toKg(parseDecimal(weight) ?: 0.0),
                            reps = repsValue,
                            date = date.toEpochDay(),
                            note = note.trim(),
                        )
                    )
                },
            ) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )

    if (pickExercise) {
        ExerciseSearchSheet(
            exercises = exercises,
            onSelect = { exerciseId = it.id; exerciseName = it.name },
            onDismiss = { pickExercise = false },
        )
    }
    if (pickDate) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    pickDate = false
                }) { Text("Aceptar") }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text("Cancelar") } },
        ) { DatePicker(pickerState) }
    }
    if (confirmDelete && onDelete != null) {
        ConfirmDialog(
            title = "Eliminar récord",
            message = "Se eliminará este récord. No se puede deshacer.",
            confirmText = "Eliminar",
            destructive = true,
            onConfirm = onDelete,
            onDismiss = { confirmDelete = false },
        )
    }
}
