package com.ramon.gymtracker.ui.social

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ramon.gymtracker.data.AccountRepository
import com.ramon.gymtracker.data.SocialRepository
import com.ramon.gymtracker.data.SocialUser
import com.ramon.gymtracker.data.model.MuscleGroup
import com.ramon.gymtracker.domain.BaseRoutine
import com.ramon.gymtracker.domain.RoutineShare
import com.ramon.gymtracker.domain.SharedRoutine
import com.ramon.gymtracker.domain.TrainingGoal
import com.ramon.gymtracker.domain.TrainingLevel
import com.ramon.gymtracker.domain.dayName
import com.ramon.gymtracker.ui.appViewModel
import com.ramon.gymtracker.ui.components.ConfirmDialog
import com.ramon.gymtracker.ui.components.GymCard
import com.ramon.gymtracker.ui.components.GymTopBar
import com.ramon.gymtracker.ui.components.ScreenPadding
import com.ramon.gymtracker.ui.components.SectionTitle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Lo que muestra el detalle, venga del servidor o de las rutinas incluidas en la app. */
data class RoutineDetail(
    val title: String,
    val description: String,
    val tags: String,
    val author: SocialUser?,
    val copies: Int,
    val routine: SharedRoutine,
    val isMine: Boolean,
)

class RoutineDetailViewModel(
    private val remoteId: String?,
    private val baseId: String?,
    private val account: AccountRepository,
    private val social: SocialRepository,
    private val baseRoutines: List<BaseRoutine>,
    private val pendingRoutine: MutableStateFlow<String?>,
) : ViewModel() {
    private val _detail = MutableStateFlow<RoutineDetail?>(null)
    val detail: StateFlow<RoutineDetail?> = _detail.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    private val _deleted = MutableStateFlow(false)
    val deleted: StateFlow<Boolean> = _deleted.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            _error.value = null
            if (baseId != null) {
                val base = baseRoutines.firstOrNull { it.id == baseId }
                if (base == null) { _error.value = "Rutina no encontrada"; return@launch }
                _detail.value = RoutineDetail(
                    title = base.title,
                    description = base.description,
                    tags = routineTags(TrainingGoal.fromKey(base.goal), TrainingLevel.fromKey(base.level), base.days),
                    author = null,
                    copies = 0,
                    routine = base.routine,
                    isMine = false,
                )
                return@launch
            }
            runCatching {
                val r = social.routine(remoteId.orEmpty())
                val me = account.state.first().session?.userId
                RoutineDetail(
                    title = r.title,
                    description = r.description,
                    tags = routineTags(r.goal, r.level, r.days),
                    author = r.author,
                    copies = r.copies,
                    routine = r.routine ?: throw IllegalStateException("La rutina está dañada"),
                    isMine = r.author?.id == me,
                )
            }.onSuccess { _detail.value = it }.onFailure { _error.value = it.message }
        }
    }

    /**
     * La deja lista para "Editar rutina", que muestra la vista previa y pide confirmar antes de
     * reemplazar la rutina actual (el mismo camino que importar un archivo).
     */
    fun copyToMyRoutine() {
        val detail = _detail.value ?: return
        pendingRoutine.value = RoutineShare.encode(detail.routine.copy(author = detail.author?.let { "@${it.username}" } ?: "Gym Tracker"))
        if (remoteId != null && !detail.isMine) viewModelScope.launch { social.registerCopy(remoteId) }
    }

    fun delete() {
        val id = remoteId ?: return
        viewModelScope.launch {
            runCatching { social.deleteRoutine(id) }
                .onSuccess { _deleted.value = true }
                .onFailure { _error.value = it.message }
        }
    }
}

@Composable
fun RoutineDetailScreen(
    remoteId: String?,
    baseId: String?,
    onBack: () -> Unit,
    onOpenUser: (String) -> Unit,
) {
    val viewModel = appViewModel { c, _ ->
        RoutineDetailViewModel(remoteId, baseId, c.accountRepository, c.socialRepository, c.baseRoutines, c.pendingRoutine)
    }
    val detail by viewModel.detail.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val deleted by viewModel.deleted.collectAsStateWithLifecycle()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(deleted) { if (deleted) onBack() }
    LaunchedEffect(error) { error?.let { if (detail != null) snackbar.showSnackbar(it) } }

    Scaffold(
        topBar = {
            GymTopBar("Rutina", onBack = onBack, actions = {
                if (detail?.isMine == true) {
                    IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Rounded.Delete, contentDescription = "Quitar publicación") }
                }
            })
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (detail != null) {
                Button(
                    onClick = viewModel::copyToMyRoutine,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                ) { Text("Copiar a mi rutina") }
            }
        },
    ) { padding ->
        val d = detail
        if (d == null) {
            Column(Modifier.padding(padding)) {
                if (error != null) SmallNote(error.orEmpty()) else CircularProgressIndicator(Modifier.padding(24.dp))
            }
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = ScreenPadding,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column {
                    Text(d.title, style = MaterialTheme.typography.headlineSmall)
                    Text(d.tags, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (d.copies > 0) {
                        Text(
                            "${d.copies} ${if (d.copies == 1) "persona la copió" else "personas la copiaron"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item {
                GymCard {
                    val author = d.author
                    if (author != null) UserRow(author) { onOpenUser(author.id) }
                    else SmallNote("Rutina incluida en Gym Tracker")
                }
            }
            if (d.description.isNotBlank()) {
                item { Text(d.description, style = MaterialTheme.typography.bodyMedium) }
            }
            val days = d.routine.days.filter { it.exercises.isNotEmpty() }.sortedBy { it.day }
            items(days, key = { it.day }) { day ->
                Column {
                    val groups = day.groups.mapNotNull(MuscleGroup::fromNameOrNull).joinToString(", ") { it.displayName }
                    SectionTitle("${dayName(day.day)} · $groups")
                    GymCard {
                        day.exercises.forEachIndexed { i, ex ->
                            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text(
                                ex.name,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            )
                        }
                    }
                }
            }
            item {
                Text(
                    "Al copiarla verás una vista previa antes de reemplazar tu rutina semanal. Tu historial no se toca.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = "Quitar publicación",
            message = "La rutina dejará de verse en tu perfil. Quien ya la copió la conserva. Tu rutina del teléfono no cambia.",
            confirmText = "Quitar",
            destructive = true,
            onConfirm = viewModel::delete,
            onDismiss = { confirmDelete = false },
        )
    }
}
