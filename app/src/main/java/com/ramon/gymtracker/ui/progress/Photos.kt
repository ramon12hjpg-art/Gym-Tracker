package com.ramon.gymtracker.ui.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import com.ramon.gymtracker.ui.theme.Green
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.ramon.gymtracker.data.PhotoStorage
import com.ramon.gymtracker.data.db.PhotoDao
import com.ramon.gymtracker.data.db.PhotoEntity
import com.ramon.gymtracker.domain.formatLong
import com.ramon.gymtracker.domain.formatShort
import com.ramon.gymtracker.ui.appViewModel
import com.ramon.gymtracker.ui.components.ConfirmDialog
import com.ramon.gymtracker.ui.components.EmptyState
import com.ramon.gymtracker.ui.components.GymTopBar
import com.ramon.gymtracker.ui.navigation.PhotoViewerRoute
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import com.ramon.gymtracker.domain.SpanishLocale

private val monthFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", SpanishLocale)

@Composable
private fun photoFile(fileName: String): File {
    val app = LocalContext.current.applicationContext as GymTrackerApp
    return app.container.photoStorage.fileFor(fileName)
}

/** Galería ordenada del más reciente al más antiguo, agrupada por mes. */
@Composable
fun PhotosTab(
    photos: List<PhotoEntity>,
    onTakePhoto: () -> Unit,
    onPickPhoto: () -> Unit,
    onOpenPhoto: (Long) -> Unit,
    onCompare: (Long, Long) -> Unit = { _, _ -> },
) {
    if (photos.isEmpty()) {
        EmptyState(
            icon = Icons.Rounded.PhotoLibrary,
            title = "Fotos de progreso",
            message = "Tómate una foto o elige una de tu galería para comparar tu evolución. Se guardan solo en este dispositivo.",
            action = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onTakePhoto) { Text("Tomar foto") }
                    OutlinedButton(onClick = onPickPhoto) { Text("Galería") }
                }
            },
        )
        return
    }
    val byMonth = photos.groupBy { YearMonth.from(LocalDate.ofEpochDay(it.date)) }
    // Modo de selección para comparar: se marcan 2 fotos (en el orden en que se tocan).
    var selecting by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf(listOf<Long>()) }
    if (selecting && photos.size < 2) selecting = false
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (photos.size >= 2) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "compare") {
                if (!selecting) {
                    OutlinedButton(onClick = { selected = emptyList(); selecting = true }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Compare, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Comparar fotos")
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Elige 2 fotos (${selected.size}/2)",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { selecting = false; selected = emptyList() }) { Text("Cancelar") }
                        Button(
                            onClick = {
                                val (a, b) = selected
                                selecting = false
                                selected = emptyList()
                                onCompare(a, b)
                            },
                            enabled = selected.size == 2,
                        ) { Text("Comparar") }
                    }
                }
            }
        }
        byMonth.forEach { (month, monthPhotos) ->
            item(span = { GridItemSpan(maxLineSpan) }, key = "header-$month") {
                Text(
                    month.format(monthFormatter).replaceFirstChar { it.titlecase(SpanishLocale) },
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                )
            }
            items(monthPhotos, key = { it.id }) { photo ->
                val order = selected.indexOf(photo.id)
                Box(
                    Modifier
                        .aspectRatio(0.75f)
                        .clip(RoundedCornerShape(12.dp))
                        .then(if (order >= 0) Modifier.border(3.dp, Green, RoundedCornerShape(12.dp)) else Modifier)
                        .clickable {
                            if (!selecting) onOpenPhoto(photo.id)
                            else selected = when {
                                order >= 0 -> selected - photo.id
                                selected.size < 2 -> selected + photo.id
                                else -> listOf(selected[1], photo.id) // reemplaza la primera elegida
                            }
                        },
                ) {
                    AsyncImage(
                        model = photoFile(photo.fileName),
                        contentDescription = "Foto del ${LocalDate.ofEpochDay(photo.date).formatShort()}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    )
                    Text(
                        LocalDate.ofEpochDay(photo.date).formatShort(),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(6.dp)
                            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                    if (selecting) {
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(if (order >= 0) Green else MaterialTheme.colorScheme.background.copy(alpha = 0.6f))
                                .border(2.dp, if (order >= 0) Green else MaterialTheme.colorScheme.onSurface, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (order >= 0) Text("${order + 1}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.background)
                        }
                    }
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(72.dp)) }
    }
}

// ---------------- Visor de foto ----------------

class PhotoViewerViewModel(
    savedState: SavedStateHandle,
    private val photoDao: PhotoDao,
    private val photoStorage: PhotoStorage,
) : ViewModel() {
    private val photoId = savedState.toRoute<PhotoViewerRoute>().photoId
    val photo: StateFlow<PhotoEntity?> = photoDao.observeById(photoId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun saveNote(note: String) {
        val current = photo.value ?: return
        viewModelScope.launch { photoDao.update(current.copy(note = note.trim())) }
    }

    fun delete(onDeleted: () -> Unit) {
        val current = photo.value ?: return
        viewModelScope.launch {
            photoDao.delete(current)
            photoStorage.delete(current.fileName)
            onDeleted()
        }
    }
}

@Composable
fun PhotoViewerScreen(onBack: () -> Unit) {
    val viewModel = appViewModel { c, saved -> PhotoViewerViewModel(saved, c.database.photoDao(), c.photoStorage) }
    val photo by viewModel.photo.collectAsStateWithLifecycle()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var note by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(photo?.id) { if (note == null) photo?.let { note = it.note } }

    Scaffold(
        topBar = {
            GymTopBar(photo?.let { LocalDate.ofEpochDay(it.date).formatShort() } ?: "", onBack = onBack, actions = {
                IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar foto") }
            })
        },
    ) { padding ->
        val p = photo ?: return@Scaffold
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())) {
            AsyncImage(
                model = photoFile(p.fileName),
                contentDescription = "Foto de progreso",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth(),
            )
            Column(Modifier.padding(16.dp)) {
                Text(LocalDate.ofEpochDay(p.date).formatLong(), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = note.orEmpty(),
                    onValueChange = { note = it.take(300) },
                    label = { Text("Nota") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                )
                if (note != null && note!!.trim() != p.note) {
                    TextButton(onClick = { viewModel.saveNote(note!!) }, modifier = Modifier.align(Alignment.End)) { Text("Guardar nota") }
                }
            }
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = "Eliminar foto",
            message = "La foto se borrará de la app. La original en tu galería no se modifica.",
            confirmText = "Eliminar",
            destructive = true,
            onConfirm = { viewModel.delete(onBack) },
            onDismiss = { confirmDelete = false },
        )
    }
}
