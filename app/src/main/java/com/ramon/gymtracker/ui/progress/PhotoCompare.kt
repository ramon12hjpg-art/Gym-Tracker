package com.ramon.gymtracker.ui.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import coil3.compose.AsyncImage
import com.ramon.gymtracker.GymTrackerApp
import com.ramon.gymtracker.data.SettingsRepository
import com.ramon.gymtracker.data.db.BodyDao
import com.ramon.gymtracker.data.db.PhotoDao
import com.ramon.gymtracker.data.db.PhotoEntity
import com.ramon.gymtracker.domain.PhotoCompare
import com.ramon.gymtracker.domain.WeightUnit
import com.ramon.gymtracker.domain.formatShort
import com.ramon.gymtracker.ui.appViewModel
import com.ramon.gymtracker.ui.components.GymTopBar
import com.ramon.gymtracker.ui.navigation.PhotoCompareRoute
import com.ramon.gymtracker.ui.theme.Green
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

data class PhotoCompareState(
    val photos: List<PhotoEntity> = emptyList(),
    val weights: List<Pair<Long, Double>> = emptyList(),
    val unit: WeightUnit = WeightUnit.KG,
)

class PhotoCompareViewModel(
    savedState: SavedStateHandle,
    photoDao: PhotoDao,
    bodyDao: BodyDao,
    settings: SettingsRepository,
) : ViewModel() {
    val initial = savedState.toRoute<PhotoCompareRoute>()
    /** null mientras carga. */
    val state: StateFlow<PhotoCompareState?> = combine(photoDao.observeAll(), bodyDao.observeAll(), settings.settings) { photos, body, s ->
        PhotoCompareState(
            photos = photos,
            weights = body.mapNotNull { e -> e.weightKg?.let { e.date to it } },
            unit = s.weightUnit,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

/** Dos fotos lado a lado: la más antigua a la izquierda. Tocar una permite cambiarla. */
@Composable
fun PhotoCompareScreen(onBack: () -> Unit) {
    val viewModel = appViewModel { c, saved -> PhotoCompareViewModel(saved, c.database.photoDao(), c.database.bodyDao(), c.settingsRepository) }
    val loaded by viewModel.state.collectAsStateWithLifecycle()
    var firstId by rememberSaveable { mutableStateOf(viewModel.initial.firstPhotoId) }
    var secondId by rememberSaveable { mutableStateOf(viewModel.initial.secondPhotoId) }
    var choosing by rememberSaveable { mutableStateOf<Int?>(null) } // 0 = antes, 1 = después

    val state = loaded ?: return
    val a = state.photos.firstOrNull { it.id == firstId }
    val b = state.photos.firstOrNull { it.id == secondId }
    // Si alguna foto ya no existe: usa la más antigua y la más reciente, o vuelve si quedan menos de 2.
    LaunchedEffect(a == null || b == null, state.photos.size) {
        if (a != null && b != null) return@LaunchedEffect
        if (state.photos.size < 2) onBack() else {
            firstId = state.photos.last().id
            secondId = state.photos.first().id
        }
    }

    Scaffold(topBar = { GymTopBar("Comparar fotos", onBack = onBack) }) { padding ->
        if (a == null || b == null) return@Scaffold
        val (before, after) = PhotoCompare.ordered(a, b) { it.date }
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ComparePhoto("ANTES", before, Modifier.weight(1f)) { choosing = if (before.id == firstId) 0 else 1 }
                ComparePhoto("DESPUÉS", after, Modifier.weight(1f)) { choosing = if (after.id == firstId) 0 else 1 }
            }
            Text(
                "Toca una foto para cambiarla",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp),
            )
            Spacer(Modifier.height(16.dp))
            Column(Modifier.padding(horizontal = 16.dp)) {
                Text("DIFERENCIA", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                CompareRow("Tiempo", PhotoCompare.daysLabel(before.date, after.date))
                val wBefore = PhotoCompare.weightNear(state.weights, before.date)
                val wAfter = PhotoCompare.weightNear(state.weights, after.date)
                if (wBefore != null && wAfter != null) {
                    HorizontalDivider()
                    val diff = wAfter - wBefore
                    val change = when {
                        kotlin.math.abs(diff) < 0.05 -> "sin cambio"
                        diff > 0 -> "+${state.unit.format(diff)}"
                        else -> "−${state.unit.format(-diff)}"
                    }
                    CompareRow("Peso", "${state.unit.format(wBefore)} → ${state.unit.format(wAfter)} ($change)")
                } else {
                    HorizontalDivider()
                    Text(
                        "Registra tu peso cerca de la fecha de cada foto para ver el cambio aquí.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                }
                if (before.note.isNotBlank() || after.note.isNotBlank()) {
                    HorizontalDivider()
                    if (before.note.isNotBlank()) CompareRow("Nota de antes", before.note)
                    if (after.note.isNotBlank()) CompareRow("Nota de después", after.note)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    val slot = choosing
    if (slot != null) {
        val currentId = if (slot == 0) firstId else secondId
        val otherId = if (slot == 0) secondId else firstId
        PhotoChooserDialog(
            photos = state.photos,
            selectedId = currentId,
            onDismiss = { choosing = null },
            onChoose = { id ->
                // Elegir la foto del otro lado las intercambia.
                if (id == otherId) {
                    firstId = secondId.also { secondId = firstId }
                } else if (slot == 0) firstId = id else secondId = id
                choosing = null
            },
        )
    }
}

@Composable
private fun ComparePhoto(label: String, photo: PhotoEntity, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        AsyncImage(
            model = comparePhotoFile(photo.fileName),
            contentDescription = "Foto de $label",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.75f)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable(onClick = onClick),
        )
        Spacer(Modifier.height(4.dp))
        Text(LocalDate.ofEpochDay(photo.date).formatShort(), style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun CompareRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}

@Composable
private fun PhotoChooserDialog(photos: List<PhotoEntity>, selectedId: Long, onDismiss: () -> Unit, onChoose: (Long) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Elegir foto") },
        text = {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.heightIn(max = 420.dp),
            ) {
                items(photos, key = { it.id }) { photo ->
                    val selected = photo.id == selectedId
                    Box(
                        Modifier
                            .aspectRatio(0.75f)
                            .clip(RoundedCornerShape(10.dp))
                            .then(if (selected) Modifier.border(3.dp, Green, RoundedCornerShape(10.dp)) else Modifier)
                            .clickable { onChoose(photo.id) },
                    ) {
                        AsyncImage(
                            model = comparePhotoFile(photo.fileName),
                            contentDescription = "Foto del ${LocalDate.ofEpochDay(photo.date).formatShort()}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        )
                        Text(
                            LocalDate.ofEpochDay(photo.date).formatShort(),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(4.dp)
                                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 4.dp, vertical = 1.dp),
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
private fun comparePhotoFile(fileName: String) =
    (LocalContext.current.applicationContext as GymTrackerApp).container.photoStorage.fileFor(fileName)
