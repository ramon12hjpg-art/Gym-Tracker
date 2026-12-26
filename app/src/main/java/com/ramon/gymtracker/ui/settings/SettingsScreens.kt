package com.ramon.gymtracker.ui.settings

import com.ramon.gymtracker.ui.components.exercisePhoto
import com.ramon.gymtracker.ui.components.ExerciseThumb
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.activity.result.PickVisualMediaRequest
import android.app.TimePickerDialog
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Schedule
import com.ramon.gymtracker.domain.ReminderSchedule
import android.Manifest
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.LightMode
import com.ramon.gymtracker.data.RestNotifier
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material.icons.rounded.Lock
import com.ramon.gymtracker.ui.lock.AppLock
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EditCalendar
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Scale
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ramon.gymtracker.data.BackupManager
import com.ramon.gymtracker.data.SettingsRepository
import com.ramon.gymtracker.data.UserSettings
import com.ramon.gymtracker.data.db.ExerciseDao
import com.ramon.gymtracker.data.db.ExerciseEntity
import com.ramon.gymtracker.data.db.RoutineDao
import com.ramon.gymtracker.domain.WeightUnit
import com.ramon.gymtracker.ui.appContainer
import com.ramon.gymtracker.ui.appViewModel
import com.ramon.gymtracker.ui.components.ConfirmDialog
import com.ramon.gymtracker.ui.components.EmptyState
import com.ramon.gymtracker.ui.components.GymCard
import com.ramon.gymtracker.ui.components.GymTopBar
import com.ramon.gymtracker.ui.components.ListRow
import com.ramon.gymtracker.ui.components.MuscleTag
import com.ramon.gymtracker.ui.components.ScreenPadding
import com.ramon.gymtracker.ui.components.SectionTitle
import com.ramon.gymtracker.ui.theme.Amber
import com.ramon.gymtracker.ui.theme.Blue
import com.ramon.gymtracker.ui.theme.Green
import com.ramon.gymtracker.ui.theme.Purple
import com.ramon.gymtracker.ui.training.CustomExerciseDialog
import com.ramon.gymtracker.data.db.findActiveByName
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

// ---------------- Ajustes ----------------

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val backupManager: BackupManager,
) : ViewModel() {
    val settings: StateFlow<UserSettings?> = settingsRepository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun messageShown() { _message.value = null }

    fun setUnit(unit: WeightUnit) = viewModelScope.launch { settingsRepository.setWeightUnit(unit) }
    fun setName(name: String) = viewModelScope.launch { settingsRepository.setUserName(name) }
    fun setRestSeconds(seconds: Int) = viewModelScope.launch { settingsRepository.setRestSeconds(seconds) }
    fun setAppLock(enabled: Boolean) = viewModelScope.launch { settingsRepository.setAppLockEnabled(enabled) }
    fun setKeepScreenOn(enabled: Boolean) = viewModelScope.launch { settingsRepository.setKeepScreenOn(enabled) }
    fun setRestAlert(enabled: Boolean) = viewModelScope.launch { settingsRepository.setRestAlert(enabled) }
    fun setReminder(enabled: Boolean, minutes: Int) = viewModelScope.launch { settingsRepository.setReminder(enabled, minutes) }
    fun showMessage(text: String) { _message.value = text }

    fun export(uri: Uri) = runBackupTask("Respaldo exportado correctamente") { backupManager.export(uri) }
    fun import(uri: Uri) = runBackupTask("Datos restaurados correctamente") { backupManager.import(uri) }

    private fun runBackupTask(successMessage: String, task: suspend () -> Unit) {
        viewModelScope.launch {
            _busy.value = true
            _message.value = runCatching { task() }.fold(
                onSuccess = { successMessage },
                onFailure = { "Error: ${it.message ?: "no se pudo completar la operación"}" },
            )
            _busy.value = false
        }
    }
}

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onEditRoutine: () -> Unit,
    onManageCustomExercises: () -> Unit,
    onOpenAccount: () -> Unit,
) {
    val viewModel = appViewModel { c, _ -> SettingsViewModel(c.settingsRepository, c.backupManager) }
    val account by appContainer().accountRepository.state.collectAsStateWithLifecycle(initialValue = null)
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showNameDialog by rememberSaveable { mutableStateOf(false) }
    var showPersonalData by rememberSaveable { mutableStateOf(false) }
    var showAbout by rememberSaveable { mutableStateOf(false) }
    var showRestDialog by rememberSaveable { mutableStateOf(false) }
    var pendingImport by remember { mutableStateOf<Uri?>(null) }
    val context = LocalContext.current
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) viewModel.showMessage("Sin permiso de notificaciones el aviso no se mostrará. Puedes darlo en los ajustes del teléfono.")
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri?.let(viewModel::export)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        pendingImport = uri
    }

    LaunchedEffect(message) {
        message?.let { snackbarHostState.showSnackbar(it); viewModel.messageShown() }
    }

    Scaffold(topBar = { GymTopBar("Ajustes", onBack = onBack) }, snackbarHost = { SnackbarHost(snackbarHostState) }) { padding ->
        val s = settings ?: return@Scaffold
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = ScreenPadding,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { SectionTitle("Cuenta") }
            item {
                GymCard {
                    val session = account?.session
                    ListRowCompact(
                        Icons.Rounded.AccountCircle,
                        Purple,
                        if (session == null) "Cuenta" else "@${session.username}",
                        if (session == null) "Opcional: para amigos y compartir" else "Sesión iniciada",
                        onClick = onOpenAccount,
                    )
                }
            }
            item { SectionTitle("Preferencias") }
            item {
                GymCard {
                    ListRowCompact(Icons.Rounded.Badge, Purple, "Nombre", s.userName?.ifBlank { null } ?: "Sin nombre") { showNameDialog = true }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ListRowCompact(
                        Icons.Rounded.Person,
                        Purple,
                        "Mis datos",
                        listOfNotNull(s.sex?.takeIf { it != com.ramon.gymtracker.domain.Sex.UNSPECIFIED }?.label, s.birthYear?.let { "nacimiento $it" })
                            .joinToString(" · ").ifEmpty { "Sexo, año de nacimiento, estatura y peso" },
                    ) { showPersonalData = true }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(12.dp))
                    Text("Unidad de peso", style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(8.dp))
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        WeightUnit.entries.forEachIndexed { index, unit ->
                            SegmentedButton(
                                selected = s.weightUnit == unit,
                                onClick = { viewModel.setUnit(unit) },
                                shape = SegmentedButtonDefaults.itemShape(index, WeightUnit.entries.size),
                                icon = {},
                            ) { Text(if (unit == WeightUnit.KG) "Kilogramos (kg)" else "Libras (lb)") }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Tus registros se guardan con precisión y solo cambia cómo se muestran.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item { SectionTitle("Entrenamiento") }
            item {
                GymCard {
                    ListRowCompact(Icons.Rounded.Timer, Green, "Descanso entre series", restLabel(s.restSeconds)) { showRestDialog = true }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    val toggleRestAlert = { enable: Boolean ->
                        viewModel.setRestAlert(enable)
                        if (enable && !RestNotifier.canNotify(context)) notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    ListRow(
                        title = "Aviso de descanso",
                        subtitle = "Cuenta regresiva en las notificaciones y vibración al terminar si estás en otra app",
                        leading = { Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = Green) },
                        trailing = { Switch(checked = s.restAlert, onCheckedChange = { toggleRestAlert(it) }) },
                        onClick = { toggleRestAlert(!s.restAlert) },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    val toggleReminder = { enable: Boolean ->
                        viewModel.setReminder(enable, s.reminderMinutes)
                        if (enable && !RestNotifier.canNotify(context)) notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    ListRow(
                        title = "Recordatorio de entrenamiento",
                        subtitle = if (s.reminderEnabled) "Los días con rutina a las ${ReminderSchedule.label(s.reminderMinutes)}, si aún no entrenaste"
                        else "Aviso los días con rutina",
                        leading = { Icon(Icons.Rounded.Alarm, contentDescription = null, tint = Green) },
                        trailing = { Switch(checked = s.reminderEnabled, onCheckedChange = { toggleReminder(it) }) },
                        onClick = { toggleReminder(!s.reminderEnabled) },
                    )
                    if (s.reminderEnabled) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        ListRowCompact(Icons.Rounded.Schedule, Green, "Hora del recordatorio", ReminderSchedule.label(s.reminderMinutes)) {
                            TimePickerDialog(
                                context,
                                { _, hour, minute -> viewModel.setReminder(true, hour * 60 + minute) },
                                s.reminderMinutes / 60, s.reminderMinutes % 60, true,
                            ).show()
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ListRow(
                        title = "Pantalla encendida",
                        subtitle = "No dejar que se apague durante un entrenamiento",
                        leading = { Icon(Icons.Rounded.LightMode, contentDescription = null, tint = Green) },
                        trailing = { Switch(checked = s.keepScreenOn, onCheckedChange = { viewModel.setKeepScreenOn(it) }) },
                        onClick = { viewModel.setKeepScreenOn(!s.keepScreenOn) },
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ListRowCompact(Icons.Rounded.EditCalendar, Green, "Editar rutina semanal", "Grupos musculares por día", onClick = onEditRoutine)
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ListRowCompact(Icons.Rounded.FitnessCenter, Green, "Ejercicios personalizados", "Crear, editar o eliminar", onClick = onManageCustomExercises)
                }
            }
            item { SectionTitle("Privacidad") }
            item {
                GymCard {
                    val toggleLock = { enable: Boolean ->
                        when {
                            !enable -> viewModel.setAppLock(false)
                            !AppLock.isAvailable(context) -> viewModel.showMessage(
                                "Primero configura una huella o un bloqueo de pantalla en los ajustes del teléfono"
                            )
                            // Se confirma una vez para comprobar que funciona antes de activarlo.
                            else -> AppLock.authenticate(context, "Activar bloqueo", onSuccess = { viewModel.setAppLock(true) })
                        }
                    }
                    ListRow(
                        title = "Bloqueo con huella o PIN",
                        subtitle = "Pide desbloquear al abrir la app o al volver después de un minuto",
                        leading = { Icon(Icons.Rounded.Lock, contentDescription = null, tint = Purple) },
                        trailing = { Switch(checked = s.appLockEnabled, onCheckedChange = { toggleLock(it) }) },
                        onClick = { toggleLock(!s.appLockEnabled) },
                    )
                }
            }
            item { SectionTitle("Respaldo") }
            item {
                GymCard {
                    ListRowCompact(Icons.Rounded.CloudUpload, Blue, "Exportar respaldo", "Guarda un archivo .zip con todos tus datos y fotos") {
                        exportLauncher.launch("gymtracker-respaldo-${LocalDate.now()}.zip")
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ListRowCompact(Icons.Rounded.CloudDownload, Blue, "Importar respaldo", "Restaura tus datos desde un archivo .zip") {
                        importLauncher.launch(arrayOf("application/zip", "application/octet-stream"))
                    }
                    if (busy) {
                        Spacer(Modifier.height(8.dp))
                        CircularProgressIndicator(Modifier.padding(8.dp))
                    }
                }
            }
            item { SectionTitle("Información") }
            item {
                GymCard {
                    ListRowCompact(Icons.Rounded.Info, Amber, "Acerca de Gym Tracker", "Versión ${appVersion()}") { showAbout = true }
                }
            }
        }
    }

    if (showRestDialog) {
        AlertDialog(
            onDismissRequest = { showRestDialog = false },
            title = { Text("Descanso entre series") },
            text = {
                Column {
                    Text(
                        "Al marcar una serie como hecha empieza la cuenta regresiva y el teléfono vibra al terminar.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    listOf(0, 30, 60, 90, 120, 150, 180, 240, 300).forEach { seconds ->
                        Row(
                            Modifier.fillMaxWidth().selectable(selected = settings?.restSeconds == seconds) {
                                viewModel.setRestSeconds(seconds); showRestDialog = false
                            }.padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = settings?.restSeconds == seconds, onClick = { viewModel.setRestSeconds(seconds); showRestDialog = false })
                            Text(restLabel(seconds))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showRestDialog = false }) { Text("Cerrar") } },
        )
    }
    if (showPersonalData) {
        PersonalDataDialog(required = false, onDone = { showPersonalData = false })
    }
    if (showNameDialog) {
        NameEditDialog(initial = settings?.userName.orEmpty(), onDismiss = { showNameDialog = false }, onSave = viewModel::setName)
    }
    pendingImport?.let { uri ->
        ConfirmDialog(
            title = "Importar respaldo",
            message = "Se reemplazarán TODOS los datos actuales (rutina, historial, progreso y fotos) por los del respaldo. ¿Continuar?",
            confirmText = "Importar",
            destructive = true,
            onConfirm = { viewModel.import(uri) },
            onDismiss = { pendingImport = null },
        )
    }
    if (showAbout) {
        AlertDialog(
            onDismissRequest = { showAbout = false },
            title = { Text("Gym Tracker") },
            text = {
                Text(
                    "Versión ${appVersion()}\n\nRegistra tu rutina, entrenamientos, progreso corporal y fotos. " +
                        "Funciona sin internet: tus entrenamientos, fotos y medidas se guardan únicamente en este dispositivo. " +
                        "La cuenta es opcional y solo envía al servidor tu correo, nombre de usuario y nombre.\n\n" +
                        "Esta app no ofrece recomendaciones médicas.\n\n" +
                        "Créditos:\n" +
                        "• Fotos e información de ejercicios: free-exercise-db (dominio público).\n" +
                        "• Mapa de músculos: react-native-body-highlighter, © 2022 ELABBASSI Hicham (licencia MIT)."
                )
            },
            confirmButton = { TextButton(onClick = { showAbout = false }) { Text("Cerrar") } },
        )
    }
}

private fun restLabel(seconds: Int): String = when {
    seconds <= 0 -> "Apagado"
    seconds % 60 == 0 -> "${seconds / 60} min"
    seconds > 60 -> "${seconds / 60}:%02d min".format(seconds % 60)
    else -> "$seconds s"
}

@Composable
private fun appVersion(): String {
    val context = LocalContext.current
    return remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0" }
}

@Composable
private fun ListRowCompact(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: androidx.compose.ui.graphics.Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Column(Modifier.padding(vertical = 2.dp)) {
        ListRow(
            title = title,
            subtitle = subtitle,
            leading = { Icon(icon, contentDescription = null, tint = accent) },
            trailing = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
            onClick = onClick,
        )
    }
}

@Composable
private fun NameEditDialog(initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tu nombre") },
        text = { OutlinedTextField(value = name, onValueChange = { name = it.take(30) }, singleLine = true, label = { Text("Nombre") }) },
        confirmButton = { TextButton(onClick = { onSave(name); onDismiss() }) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

// ---------------- Ejercicios personalizados ----------------

class CustomExercisesViewModel(
    private val exerciseDao: ExerciseDao,
    private val routineDao: RoutineDao,
    private val photoStorage: com.ramon.gymtracker.data.PhotoStorage,
) : ViewModel() {
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message
    fun messageShown() { _message.value = null }

    /**
     * Pone o cambia la foto propia del ejercicio. La anterior solo se borra cuando la nueva ya quedó
     * guardada en la base.
     */
    fun setPhoto(exercise: ExerciseEntity, uri: android.net.Uri) = viewModelScope.launch {
        val fileName = runCatching { photoStorage.importFromUri(uri) }.getOrElse {
            _message.value = "No se pudo usar esa imagen"
            return@launch
        }
        exerciseDao.updatePhoto(exercise.id, fileName)
        exercise.photoFileName?.takeIf { it != fileName }?.let(photoStorage::delete)
    }

    fun removePhoto(exercise: ExerciseEntity) = viewModelScope.launch {
        val old = exercise.photoFileName ?: return@launch
        exerciseDao.updatePhoto(exercise.id, null)
        photoStorage.delete(old)
    }

    val exercises: StateFlow<List<ExerciseEntity>?> = exerciseDao.observeCustom()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun create(name: String, type: com.ramon.gymtracker.data.model.ExerciseType, group: com.ramon.gymtracker.data.model.MuscleGroup) =
        viewModelScope.launch {
            if (exerciseDao.findActiveByName(name) == null) {
                exerciseDao.insert(ExerciseEntity(name = name, muscleGroup = group, type = type, isCustom = true))
            }
        }

    /** Si cambia de grupo muscular, se quita de la rutina para no quedar en un grupo que no le corresponde. */
    fun update(original: ExerciseEntity, updated: ExerciseEntity) = viewModelScope.launch {
        if (exerciseDao.findActiveByName(updated.name, exceptId = updated.id) != null) return@launch
        exerciseDao.update(updated)
        if (original.muscleGroup != updated.muscleGroup) routineDao.removeExerciseFromRoutine(updated.id)
    }

    /** Archiva: desaparece de la biblioteca y la rutina, pero el historial lo conserva. */
    fun archive(exercise: ExerciseEntity) = viewModelScope.launch { exerciseDao.update(exercise.copy(isArchived = true)) }
}

@Composable
fun CustomExercisesScreen(onBack: () -> Unit) {
    val viewModel = appViewModel { c, _ -> CustomExercisesViewModel(c.database.exerciseDao(), c.database.routineDao(), c.photoStorage) }
    val exercises by viewModel.exercises.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); viewModel.messageShown() } }
    var photoFor by remember { mutableStateOf<ExerciseEntity?>(null) }
    var photoMenuFor by remember { mutableStateOf<ExerciseEntity?>(null) }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val target = photoFor
        if (uri != null && target != null) viewModel.setPhoto(target, uri)
        photoFor = null
    }
    val pickPhotoFor = { exercise: ExerciseEntity ->
        photoFor = exercise
        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    var showCreate by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<ExerciseEntity?>(null) }
    var deleting by remember { mutableStateOf<ExerciseEntity?>(null) }

    Scaffold(
        topBar = { GymTopBar("Ejercicios personalizados", onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showCreate = true },
                icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                text = { Text("Nuevo") },
            )
        },
    ) { padding ->
        val list = exercises ?: return@Scaffold
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            if (list.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.FitnessCenter,
                        title = "Sin ejercicios personalizados",
                        message = "Crea ejercicios que no estén en la biblioteca, indicando su nombre y grupo muscular.",
                    )
                }
            }
            items(list, key = { it.id }) { exercise ->
                ListRow(
                    title = exercise.name,
                    subtitle = if (exercise.type == com.ramon.gymtracker.data.model.ExerciseType.TIME) "Por tiempo" else "Peso y repeticiones",
                    leading = {
                        val photo = exercisePhoto(exercise)
                        if (photo != null) ExerciseThumb(null, exercise.muscleGroup, 44.dp, photo = photo) else MuscleTag(exercise.muscleGroup)
                    },
                    trailing = {
                        IconButton(onClick = { if (exercise.photoFileName != null) photoMenuFor = exercise else pickPhotoFor(exercise) }) {
                            Icon(Icons.Rounded.AddAPhoto, contentDescription = "Foto del ejercicio", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { deleting = exercise }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                    onClick = { editing = exercise },
                )
            }
            item { Spacer(Modifier.height(96.dp)) }
        }
    }

    if (showCreate) {
        CustomExerciseDialog(
            title = "Nuevo ejercicio",
            groupSelectable = true,
            onDismiss = { showCreate = false },
            onConfirm = { name, type, group -> viewModel.create(name, type, group ?: com.ramon.gymtracker.data.model.MuscleGroup.PECHO) },
        )
    }
    editing?.let { exercise ->
        CustomExerciseDialog(
            title = "Editar ejercicio",
            groupSelectable = true,
            initialName = exercise.name,
            initialType = exercise.type,
            initialGroup = exercise.muscleGroup,
            editingId = exercise.id,
            onDismiss = { editing = null },
            onConfirm = { name, type, group -> viewModel.update(exercise, exercise.copy(name = name, type = type, muscleGroup = group ?: exercise.muscleGroup)) },
        )
    }
    photoMenuFor?.let { exercise ->
        AlertDialog(
            onDismissRequest = { photoMenuFor = null },
            title = { Text("Foto de ${exercise.name}") },
            text = { Text("Puedes cambiarla por otra de tu galería o quitarla.") },
            confirmButton = { TextButton(onClick = { photoMenuFor = null; pickPhotoFor(exercise) }) { Text("Cambiar") } },
            dismissButton = {
                TextButton(onClick = { photoMenuFor = null; viewModel.removePhoto(exercise) }) {
                    Text("Quitar", color = MaterialTheme.colorScheme.error)
                }
            },
        )
    }
    deleting?.let { exercise ->
        ConfirmDialog(
            title = "Eliminar ejercicio",
            message = "\"${exercise.name}\" se quitará de la biblioteca y de tu rutina. Tus entrenamientos anteriores lo conservan.",
            confirmText = "Eliminar",
            destructive = true,
            onConfirm = { viewModel.archive(exercise) },
            onDismiss = { deleting = null },
        )
    }
}
