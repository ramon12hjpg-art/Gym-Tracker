package com.ramon.gymtracker.ui.training

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.ramon.gymtracker.AppContainer
import com.ramon.gymtracker.data.applyRoutineImport
import com.ramon.gymtracker.data.readRoutineText
import com.ramon.gymtracker.domain.RoutineImportPlan
import com.ramon.gymtracker.domain.RoutineShare
import com.ramon.gymtracker.domain.countLabel
import com.ramon.gymtracker.ui.components.ConfirmDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.ramon.gymtracker.ui.appContainer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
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

class RoutineEditViewModel(private val container: AppContainer) : ViewModel() {
    private val routineDao: RoutineDao = container.database.routineDao()
    val week: StateFlow<List<DayPlan>?> = routineDao.observeWeekPlan()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Rutina leída de un archivo, esperando confirmación para reemplazar la actual. */
    private val _importPlan = MutableStateFlow<RoutineImportPlan?>(null)
    val importPlan: StateFlow<RoutineImportPlan?> = _importPlan.asStateFlow()
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun messageShown() { _message.value = null }

    /** Archivo abierto desde otra app (WhatsApp, Archivos…); lo toma solo la pantalla visible. */
    fun receivePending() {
        val text = container.pendingRoutine.value ?: return
        container.pendingRoutine.value = null
        viewModelScope.launch { prepareImport(text) }
    }

    fun importFrom(context: Context, uri: Uri) {
        viewModelScope.launch {
            val text = readRoutineText(context, uri)
            if (text == null) _message.value = "No se pudo leer el archivo" else prepareImport(text)
        }
    }

    private suspend fun prepareImport(text: String) {
        val routine = RoutineShare.decode(text)
        if (routine == null) {
            _message.value = "Este archivo no es una rutina de Gym Tracker"
            return
        }
        _importPlan.value = RoutineShare.plan(routine, container.database.exerciseDao().getAll())
    }

    fun cancelImport() { _importPlan.value = null }

    fun confirmImport() {
        val plan = _importPlan.value ?: return
        _importPlan.value = null
        viewModelScope.launch {
            _message.value = runCatching { container.database.applyRoutineImport(plan) }.fold(
                onSuccess = { "Rutina importada" },
                onFailure = { "No se pudo importar: ${it.message ?: "error desconocido"}" },
            )
        }
    }

    /** Escribe la rutina actual en un archivo temporal para compartirla. */
    fun share(context: Context) {
        val days = week.value ?: return
        viewModelScope.launch {
            val name = container.settingsRepository.settings.first().userName
            val text = RoutineShare.encode(RoutineShare.fromWeek(days, name))
            val file = withContext(Dispatchers.IO) {
                val dir = File(context.cacheDir, "share").apply { mkdirs() }
                dir.listFiles()?.forEach { it.delete() }
                File(dir, "rutina-gymtracker.json").apply { writeText(text) }
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = RoutineShare.MIME
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, "Mi rutina de Gym Tracker. Ábrela con la app para importarla.")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(send, "Compartir rutina"))
        }
    }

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
    val viewModel = appViewModel { c, _ -> RoutineEditViewModel(c) }
    val week by viewModel.week.collectAsStateWithLifecycle()
    val importPlan by viewModel.importPlan.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.importFrom(context, it) }
    }
    LaunchedEffect(message) {
        message?.let { snackbarHostState.showSnackbar(it); viewModel.messageShown() }
    }
    val pending by appContainer().pendingRoutine.collectAsStateWithLifecycle()
    LaunchedEffect(pending) { if (pending != null) viewModel.receivePending() }

    Scaffold(
        topBar = {
            GymTopBar("Editar rutina", onBack = onBack, actions = {
                IconButton(onClick = { picker.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }) {
                    Icon(Icons.Rounded.FileOpen, contentDescription = "Importar rutina")
                }
                IconButton(onClick = { viewModel.share(context) }) {
                    Icon(Icons.Rounded.Share, contentDescription = "Compartir rutina")
                }
            })
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val days = week ?: return@Scaffold
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = ScreenPadding,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    "Selecciona los grupos musculares de cada día. Un día sin grupos es día de descanso. " +
                        "Los cambios se guardan automáticamente y no afectan tu historial. " +
                        "Con los botones de arriba puedes compartir tu rutina o importar la de un amigo.",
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

    importPlan?.let { plan ->
        val newCount = plan.newExercises.size
        ConfirmDialog(
            title = "Importar rutina",
            message = buildString {
                append(plan.author?.let { "Rutina de $it: " } ?: "Rutina: ")
                append(countLabel(plan.trainingDays, "día de entrenamiento", "días de entrenamiento"))
                append(" y ").append(countLabel(plan.exerciseCount, "ejercicio", "ejercicios")).append(". ")
                if (newCount == 1) append("Se agregará 1 ejercicio personalizado que no tenías. ")
                if (newCount > 1) append("Se agregarán $newCount ejercicios personalizados que no tenías. ")
                append("Reemplazará tu rutina actual; tu historial, récords y objetivos no cambian.")
            },
            confirmText = "Importar",
            onConfirm = viewModel::confirmImport,
            onDismiss = viewModel::cancelImport,
        )
    }
}
