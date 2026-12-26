package com.ramon.gymtracker.ui.progress

import androidx.compose.material3.FilterChip
import androidx.compose.foundation.horizontalScroll
import com.ramon.gymtracker.ui.theme.Purple
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ramon.gymtracker.data.db.BodyEntryEntity
import com.ramon.gymtracker.domain.BodyComposition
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
import com.ramon.gymtracker.ui.components.ValueWithUnit
import com.ramon.gymtracker.ui.components.EmptyState
import com.ramon.gymtracker.ui.components.GymCard
import com.ramon.gymtracker.ui.components.LineChart
import com.ramon.gymtracker.ui.components.ScreenPadding
import com.ramon.gymtracker.ui.components.SectionTitle
import com.ramon.gymtracker.ui.theme.Blue
import com.ramon.gymtracker.ui.theme.Green
import java.time.LocalDate

private val tabs = listOf("Cuerpo", "Objetivos", "Fotos", "Ejercicios", "Rangos")

private const val MAX_PHOTOS_PER_PICK = 30

@Composable
fun ProgressScreen(
    onOpenPhoto: (Long) -> Unit,
    onTakePhoto: () -> Unit,
    onOpenExercise: (Long) -> Unit = {},
    onComparePhotos: (Long, Long) -> Unit = { _, _ -> },
) {
    val viewModel = appViewModel { c, _ -> ProgressViewModel(c.database, c.settingsRepository, c.photoStorage) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val exerciseHistory by viewModel.exerciseHistory.collectAsStateWithLifecycle()
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { ProgressTabRequest.take()?.let { selectedTab = it } }
    var showBodyDialog by rememberSaveable { mutableStateOf(false) }
    var showGoalDialog by rememberSaveable { mutableStateOf(false) }
    var showPhotoMenu by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    // Photo Picker del sistema: no requiere permisos de almacenamiento.
    // Se pueden elegir varias a la vez.
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PHOTOS_PER_PICK)) { uris ->
        viewModel.importPhotos(uris)
    }
    val pickPhoto = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    LaunchedEffect(message) {
        message?.let { snackbarHostState.showSnackbar(it); viewModel.messageShown() }
    }

    Scaffold(
        // Sin título: la pestaña de arriba ya dice "Progreso" (1.19.0).
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            // Las pestañas Ejercicios y Rangos solo muestran datos: no tienen botón de agregar.
            if (selectedTab < 3) Box {
                FloatingActionButton(onClick = {
                    when (selectedTab) {
                        0 -> showBodyDialog = true
                        1 -> showGoalDialog = true
                        else -> showPhotoMenu = true
                    }
                }) {
                    Icon(
                        if (selectedTab == 2) Icons.Rounded.AddAPhoto else Icons.Rounded.Add,
                        contentDescription = when (selectedTab) { 0 -> "Agregar registro corporal"; 1 -> "Agregar objetivo"; else -> "Agregar foto" },
                    )
                }
                DropdownMenu(expanded = showPhotoMenu, onDismissRequest = { showPhotoMenu = false }) {
                    DropdownMenuItem(
                        text = { Text("Tomar foto") },
                        leadingIcon = { Icon(Icons.Rounded.PhotoCamera, contentDescription = null) },
                        onClick = { showPhotoMenu = false; onTakePhoto() },
                    )
                    DropdownMenuItem(
                        text = { Text("Elegir de la galería") },
                        leadingIcon = { Icon(Icons.Rounded.PhotoLibrary, contentDescription = null) },
                        onClick = { showPhotoMenu = false; pickPhoto() },
                    )
                }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            // Las 5 secciones visibles a la vez, sin desplazar (1.19.0).
            // 1.20.0: con letra grande del sistema las 5 pestañas no caben fijas; entonces se desplazan.
            val largeFont = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.15f
            val tabContent: @Composable () -> Unit = {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        modifier = Modifier.height(48.dp).then(if (largeFont) Modifier.padding(horizontal = 12.dp) else Modifier),
                        selectedContentColor = MaterialTheme.colorScheme.primary,
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ) {
                        // Sin el relleno lateral de la pestaña estándar, para que las 5 palabras quepan completas.
                        Text(
                            title,
                            maxLines = 1,
                            softWrap = false,
                            style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 0.sp),
                        )
                    }
                }
                        }
            if (largeFont) {
                androidx.compose.material3.PrimaryScrollableTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = MaterialTheme.colorScheme.background,
                    edgePadding = 8.dp,
                    tabs = tabContent,
                )
            } else {
                PrimaryTabRow(selectedTabIndex = selectedTab, containerColor = MaterialTheme.colorScheme.background, tabs = tabContent)
            }
            if (!state.loaded) return@Column
            when (selectedTab) {
                0 -> BodyTab(state, onAdd = { showBodyDialog = true }, onDelete = viewModel::deleteBodyEntry)
                1 -> GoalsTab(state, viewModel, onAdd = { showGoalDialog = true })
                2 -> PhotosTab(state.photos, onTakePhoto = onTakePhoto, onPickPhoto = pickPhoto, onOpenPhoto = onOpenPhoto, onCompare = onComparePhotos)
                3 -> ExercisesTab(exerciseHistory, state.unit, onOpen = onOpenExercise)
                else -> RanksTab()
            }
        }
    }

    if (showBodyDialog) {
        BodyEntryDialog(
            unit = state.unit,
            lastHeightCm = state.latestHeightCm,
            lastWeightKg = state.latestWeightKg,
            onDismiss = { showBodyDialog = false }, onSave = { viewModel.addBodyEntry(it) })
    }
    if (showGoalDialog) {
        GoalDialog(state = state, viewModel = viewModel, onDismiss = { showGoalDialog = false })
    }
}

// ---------------- Pestaña Cuerpo ----------------

/** Medidas y composición que se pueden graficar además del peso. */
private enum class BodyMetric(val label: String, val suffix: String, val value: (BodyEntryEntity) -> Double?) {
    WAIST("Cintura", "cm", { it.waistCm }),
    CHEST("Pecho", "cm", { it.chestCm }),
    HIP("Cadera", "cm", { it.hipCm }),
    ARM("Brazo", "cm", { it.armCm }),
    LEG("Pierna", "cm", { it.legCm }),
    FAT("% grasa", "%", { it.bodyFatPercent }),
    MUSCLE("% músculo", "%", { it.muscleMassPercent }),
    LEAN("% libre de grasa", "%", { it.leanMassPercent }),
}

/** Gráfica de medidas y composición: solo aparecen las que tienen datos. */
@Composable
private fun MeasurementsChartCard(entries: List<BodyEntryEntity>) {
    val available = remember(entries) { BodyMetric.entries.filter { m -> entries.any { m.value(it) != null } } }
    if (available.isEmpty()) return
    var selectedName by rememberSaveable { mutableStateOf<String?>(null) }
    val metric = available.firstOrNull { it.name == selectedName } ?: available.first()
    val points = remember(entries, metric) {
        entries.mapNotNull { e -> metric.value(e)?.let { e.date to it } }.sortedBy { it.first }
    }
    GymCard {
        Text("Medidas y composición", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (available.size > 1) {
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                available.forEach { m -> FilterChip(selected = m == metric, onClick = { selectedName = m.name }, label = { Text(m.label) }) }
            }
        }
        val latest = points.last().second
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            ValueWithUnit(formatNumber(latest, 1), metric.suffix)
            if (points.size > 1) {
                val diff = latest - points.first().second
                Spacer(Modifier.width(10.dp))
                Text(
                    (if (diff > 0) "+" else "") + formatNumber(diff, 1) + " ${metric.suffix} desde el inicio",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }
        }
        if (points.size > 1) {
            Spacer(Modifier.height(12.dp))
            LineChart(
                points = points.map { ChartPoint(it.first, it.second) },
                color = Purple,
                startLabel = LocalDate.ofEpochDay(points.first().first).formatChart(),
                endLabel = LocalDate.ofEpochDay(points.last().first).formatChart(),
                formatY = { "${formatNumber(it, 1)} ${metric.suffix}" },
            )
        } else {
            Text(
                "Con dos registros de ${metric.label.lowercase()} verás su gráfica.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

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
                    message = "Lleva un control de tu peso, altura, composición corporal y medidas. Ningún campo es obligatorio.",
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
                        ValueWithUnit(unit.format(latest, withUnit = false), unit.label)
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
        item { CompositionCard(state) }
        item { MeasurementsChartCard(state.bodyEntries) }
        if (state.bodyEntries.isNotEmpty()) item { SectionTitle("Registros") }
        items(state.bodyEntries, key = { it.id }) { entry -> BodyEntryCard(entry, unit, state.latestHeightCm, onDelete = { toDelete = entry }) }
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

/** Resumen de la composición corporal más reciente: IMC, grasa, masa libre de grasa y músculo. */
@Composable
private fun CompositionCard(state: ProgressUiState) {
    val unit = state.unit
    val weight = state.latestWeightKg
    val bmi = BodyComposition.bmi(weight, state.latestHeightCm)
    val fat = state.bodyEntries.firstOrNull { it.bodyFatPercent != null }
    val lean = state.bodyEntries.firstOrNull { it.leanMassPercent != null || it.bodyFatPercent != null }
    val muscle = state.bodyEntries.firstOrNull { it.muscleMassPercent != null }
    if (bmi == null && fat == null && lean == null && muscle == null) return
    GymCard {
        Text("Composición corporal", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        bmi?.let { CompositionLine("IMC", formatNumber(it, 1), BodyComposition.bmiCategory(it)) }
        fat?.let { e -> CompositionLine("Masa de grasa", percentLabel(e.bodyFatPercent!!), kgLabel(e.bodyFatPercent, e.weightKg ?: weight, unit)) }
        lean?.let { e ->
            val p = e.leanMassPercent ?: BodyComposition.complement(e.bodyFatPercent)!!
            CompositionLine("Masa libre de grasa", percentLabel(p), kgLabel(p, e.weightKg ?: weight, unit))
        }
        muscle?.let { e -> CompositionLine("Masa muscular", percentLabel(e.muscleMassPercent!!), kgLabel(e.muscleMassPercent, e.weightKg ?: weight, unit)) }
        if (bmi == null) {
            Text(
                "Registra tu altura para calcular el IMC.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CompositionLine(label: String, value: String, detail: String?) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        detail?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(10.dp))
        }
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}

private fun percentLabel(p: Double) = "${formatNumber(p, 1)} %"

private fun kgLabel(percent: Double?, weightKg: Double?, unit: WeightUnit): String? =
    if (percent != null && weightKg != null) unit.format(BodyComposition.kgFromPercent(percent, weightKg)) else null

@Composable
private fun BodyEntryCard(entry: BodyEntryEntity, unit: WeightUnit, heightCm: Double?, onDelete: () -> Unit) {
    fun mass(label: String, percent: Double?) = percent?.let { p ->
        "$label ${percentLabel(p)}" + (kgLabel(p, entry.weightKg, unit)?.let { " ($it)" } ?: "")
    }
    val composition = listOfNotNull(
        BodyComposition.bmi(entry.weightKg, entry.heightCm ?: heightCm)?.let { "IMC ${formatNumber(it, 1)}" },
        mass("Grasa", entry.bodyFatPercent),
        mass("Libre de grasa", entry.leanMassPercent),
        mass("Músculo", entry.muscleMassPercent),
    )
    val measures = listOfNotNull(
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
        listOf(composition, measures).filter { it.isNotEmpty() }.forEach { line ->
            Spacer(Modifier.height(4.dp))
            Text(line.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Encabezado que abre o cierra una sección opcional del formulario. */
@Composable
private fun SectionToggle(title: String, subtitle: String, expanded: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(
            if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
            contentDescription = if (expanded) "Ocultar" else "Mostrar",
            tint = MaterialTheme.colorScheme.primary,
        )
    }
}

/** Campo de masa corporal que se puede capturar en % o en kg/lb; siempre se guarda en %. */
@Composable
private fun MassField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    inPercent: Boolean,
    onToggle: () -> Unit,
    unit: WeightUnit,
    weightKnown: Boolean,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        DecimalField(value, onValueChange, label, modifier = Modifier.weight(1f), suffix = if (inPercent) "%" else unit.label)
        TextButton(onClick = onToggle, enabled = weightKnown || !inPercent) {
            Text(if (inPercent) unit.label else "%")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BodyEntryDialog(
    unit: WeightUnit,
    lastHeightCm: Double?,
    lastWeightKg: Double?,
    onDismiss: () -> Unit,
    onSave: (BodyEntryEntity) -> Unit,
) {
    var dateEpochDay by rememberSaveable { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    var weight by rememberSaveable { mutableStateOf("") }
    val initialHeight = lastHeightCm?.let { formatNumber(it, 1) } ?: ""
    var height by rememberSaveable { mutableStateOf(initialHeight) }
    var fat by rememberSaveable { mutableStateOf("") }
    var fatPct by rememberSaveable { mutableStateOf(true) }
    var lean by rememberSaveable { mutableStateOf("") }
    var leanPct by rememberSaveable { mutableStateOf(true) }
    var muscle by rememberSaveable { mutableStateOf("") }
    var musclePct by rememberSaveable { mutableStateOf(true) }
    var chest by rememberSaveable { mutableStateOf("") }
    var waist by rememberSaveable { mutableStateOf("") }
    var hip by rememberSaveable { mutableStateOf("") }
    var arm by rememberSaveable { mutableStateOf("") }
    var leg by rememberSaveable { mutableStateOf("") }
    var showComposition by rememberSaveable { mutableStateOf(false) }
    var showMeasures by rememberSaveable { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    val weightKg = parseDecimal(weight)?.takeIf { it > 0 }?.let(unit::toKg)
    // Para convertir kg a % se usa el peso de este registro o, si no se escribió, el último registrado.
    val refWeightKg = weightKg ?: lastWeightKg
    val heightCm = parseDecimal(height)?.takeIf { it in 50.0..250.0 }
    fun percentOf(text: String, inPercent: Boolean): Double? {
        val v = parseDecimal(text)?.takeIf { it > 0 } ?: return null
        val p = if (inPercent) v else refWeightKg?.let { BodyComposition.percentFromKg(unit.toKg(v), it) }
        return p?.takeIf { it in 0.0..100.0 }
    }
    /** Cambia la unidad del campo convirtiendo lo ya escrito. */
    fun toggled(text: String, inPercent: Boolean): String {
        val v = parseDecimal(text) ?: return text
        val w = refWeightKg ?: return text
        val converted = if (inPercent) unit.fromKg(BodyComposition.kgFromPercent(v, w))
        else BodyComposition.percentFromKg(unit.toKg(v), w) ?: return text
        return formatNumber(converted, 2)
    }

    val entry = BodyEntryEntity(
        date = dateEpochDay,
        weightKg = weightKg,
        heightCm = heightCm,
        bodyFatPercent = percentOf(fat, fatPct),
        leanMassPercent = percentOf(lean, leanPct),
        muscleMassPercent = percentOf(muscle, musclePct),
        chestCm = parseDecimal(chest)?.takeIf { it > 0 },
        waistCm = parseDecimal(waist)?.takeIf { it > 0 },
        hipCm = parseDecimal(hip)?.takeIf { it > 0 },
        armCm = parseDecimal(arm)?.takeIf { it > 0 },
        legCm = parseDecimal(leg)?.takeIf { it > 0 },
    )
    // La altura que ya venía escrita no cuenta sola como registro nuevo.
    val heightChanged = height.trim() != initialHeight && entry.heightCm != null
    val hasAnyValue = heightChanged || listOf(
        entry.weightKg, entry.bodyFatPercent, entry.leanMassPercent, entry.muscleMassPercent,
        entry.chestCm, entry.waistCm, entry.hipCm, entry.armCm, entry.legCm,
    ).any { it != null }
    val bmi = BodyComposition.bmi(refWeightKg, heightCm)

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
                DecimalField(height, { height = it }, "Altura", suffix = "cm")
                bmi?.let {
                    Text(
                        "IMC ${formatNumber(it, 1)} · ${BodyComposition.bmiCategory(it)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
                SectionToggle("Datos corporales", "Grasa, masa libre de grasa y músculo", showComposition) { showComposition = !showComposition }
                AnimatedVisibility(showComposition) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val known = refWeightKg != null
                        MassField(fat, { fat = it }, "Masa de grasa", fatPct, { fat = toggled(fat, fatPct); fatPct = !fatPct }, unit, known)
                        MassField(lean, { lean = it }, "Masa libre de grasa", leanPct, { lean = toggled(lean, leanPct); leanPct = !leanPct }, unit, known)
                        MassField(muscle, { muscle = it }, "Masa muscular", musclePct, { muscle = toggled(muscle, musclePct); musclePct = !musclePct }, unit, known)
                        if (!known) {
                            Text(
                                "Escribe tu peso para capturar las masas en ${unit.label}.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                SectionToggle("Medidas en cm", "Pecho, cintura, cadera, brazo y pierna", showMeasures) { showMeasures = !showMeasures }
                AnimatedVisibility(showMeasures) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
