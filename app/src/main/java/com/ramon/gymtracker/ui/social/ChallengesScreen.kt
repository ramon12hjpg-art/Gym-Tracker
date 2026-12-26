package com.ramon.gymtracker.ui.social

import android.content.Intent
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ramon.gymtracker.data.AccountRepository
import com.ramon.gymtracker.data.Challenge
import com.ramon.gymtracker.data.ChallengeMember
import com.ramon.gymtracker.data.ChallengeRepository
import com.ramon.gymtracker.data.MyChallenge
import com.ramon.gymtracker.data.SettingsRepository
import com.ramon.gymtracker.data.SocialRepository
import com.ramon.gymtracker.domain.ChallengeMetric
import com.ramon.gymtracker.domain.ChallengePeriod
import com.ramon.gymtracker.domain.ChallengeStatus
import com.ramon.gymtracker.domain.Challenges
import com.ramon.gymtracker.domain.WeightUnit
import com.ramon.gymtracker.ui.appViewModel
import com.ramon.gymtracker.ui.components.ConfirmDialog
import com.ramon.gymtracker.ui.components.GymCard
import com.ramon.gymtracker.ui.components.GymTopBar
import com.ramon.gymtracker.ui.components.ScreenPadding
import com.ramon.gymtracker.ui.components.SectionTitle
import com.ramon.gymtracker.ui.theme.Green
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

/** "12 días" o "8,450 kg" en la unidad de quien lo ve. */
fun challengeValue(metric: ChallengeMetric?, value: Double, unit: WeightUnit): String = when (metric) {
    ChallengeMetric.VOLUME -> unit.format(value)
    else -> value.toInt().let { if (it == 1) "1 día" else "$it días" }
}

private fun statusLabel(challenge: Challenge, today: LocalDate): String =
    when (Challenges.status(challenge.starts, challenge.ends, today)) {
        ChallengeStatus.UPCOMING -> "Empieza el ${challenge.starts.dayOfMonth}"
        ChallengeStatus.ACTIVE -> Challenges.daysLeft(challenge.ends, today).let { if (it == 1) "Último día" else "Quedan $it días" }
        ChallengeStatus.FINISHED -> "Terminado"
    }

// ---------------------------------------------------------------- Lista de retos

data class ChallengesUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val mine: List<MyChallenge> = emptyList(),
)

class ChallengesViewModel(
    private val social: SocialRepository,
    private val challenges: ChallengeRepository,
    settings: SettingsRepository,
) : ViewModel() {
    val unit: StateFlow<WeightUnit> = settings.settings.map { it.weightUnit }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WeightUnit.KG)
    private val _state = MutableStateFlow(ChallengesUiState())
    val state: StateFlow<ChallengesUiState> = _state.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun messageShown() { _message.value = null }

    fun refresh() {
        viewModelScope.launch {
            _state.value = _state.value.copy(loading = true, error = null)
            runCatching {
                challenges.syncMyProgress()
                social.myChallenges()
            }.onSuccess { _state.value = ChallengesUiState(loading = false, mine = it) }
                .onFailure { _state.value = _state.value.copy(loading = false, error = it.message) }
        }
    }

    private fun action(block: suspend () -> Unit) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            runCatching { block() }.onFailure { _message.value = it.message ?: "No se pudo completar" }
            _busy.value = false
        }
    }

    fun create(title: String, metric: ChallengeMetric, targetInUnit: Double, period: ChallengePeriod, unit: WeightUnit, onCreated: (String) -> Unit) =
        action {
            val (starts, ends) = Challenges.dates(period, LocalDate.now())
            val target = if (metric == ChallengeMetric.VOLUME) unit.toKg(targetInUnit) else targetInUnit
            onCreated(challenges.create(title, metric, target, starts, ends))
        }

    /** Busca el reto; si ya estoy en él solo lo abre. */
    fun join(code: String, onJoined: (String) -> Unit) = action {
        val challenge = challenges.findByCode(code)
        if (_state.value.mine.none { it.challenge.id == challenge.id }) challenges.join(challenge)
        onJoined(challenge.id)
    }
}

@Composable
fun ChallengesScreen(onBack: () -> Unit, onOpenChallenge: (String) -> Unit) {
    val viewModel = appViewModel { c, _ -> ChallengesViewModel(c.socialRepository, c.challengeRepository, c.settingsRepository) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val unit by viewModel.unit.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); viewModel.messageShown() } }
    LaunchedEffect(Unit) { viewModel.refresh() }
    var showCreate by rememberSaveable { mutableStateOf(false) }
    var showJoin by rememberSaveable { mutableStateOf(false) }
    val today = LocalDate.now()

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }, topBar = { GymTopBar("Retos", onBack = onBack) }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = ScreenPadding,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    "Compite con tus amigos por días entrenados o volumen en unas fechas. Tu teléfono calcula tu " +
                        "avance y solo sube ese número.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { showCreate = true }, enabled = !busy, modifier = Modifier.weight(1f)) { Text("Crear reto") }
                    OutlinedButton(onClick = { showJoin = true }, enabled = !busy, modifier = Modifier.weight(1f)) { Text("Unirme con código") }
                }
            }
            if (state.loading && state.mine.isEmpty()) item { CircularProgressIndicator(Modifier.padding(16.dp)) }
            state.error?.let { item { GymCard { SmallNote(it) } } }
            item { SectionTitle("Mis retos") }
            item {
                GymCard {
                    if (!state.loading && state.mine.isEmpty()) SmallNote("Todavía no estás en ningún reto. Crea uno o pide el código a un amigo.")
                    state.mine.forEachIndexed { i, mine ->
                        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        val c = mine.challenge
                        Column(Modifier.fillMaxWidth().clickable { onOpenChallenge(c.id) }.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Text(c.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            Text(
                                listOfNotNull(c.metric?.label, Challenges.periodLabel(c.starts, c.ends), statusLabel(c, today)).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text("Tú: ${challengeValue(c.metric, mine.myValue, unit)}", style = MaterialTheme.typography.bodySmall, color = Green)
                        }
                    }
                }
            }
        }
    }
    if (showCreate) {
        CreateChallengeDialog(unit = unit, busy = busy, onDismiss = { showCreate = false }) { title, metric, target, period ->
            viewModel.create(title, metric, target, period, unit) { id -> showCreate = false; onOpenChallenge(id) }
        }
    }
    if (showJoin) {
        JoinChallengeDialog(busy = busy, onDismiss = { showJoin = false }) { code ->
            viewModel.join(code) { id -> showJoin = false; onOpenChallenge(id) }
        }
    }
}

@Composable
private fun CreateChallengeDialog(
    unit: WeightUnit,
    busy: Boolean,
    onDismiss: () -> Unit,
    onCreate: (String, ChallengeMetric, Double, ChallengePeriod) -> Unit,
) {
    var title by rememberSaveable { mutableStateOf("") }
    var metric by rememberSaveable { mutableStateOf(ChallengeMetric.DAYS) }
    var period by rememberSaveable { mutableStateOf(ChallengePeriod.THIS_MONTH) }
    var target by rememberSaveable { mutableStateOf("") }
    val titleError = if (title.isNotEmpty()) Challenges.titleError(title) else null
    val (starts, ends) = Challenges.dates(period, LocalDate.now())
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Crear reto") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(Challenges.TITLE_MAX) },
                    label = { Text("Nombre del reto") },
                    isError = titleError != null,
                    supportingText = titleError?.let { { Text(it) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                ChoiceChips("¿Qué cuenta?", ChallengeMetric.entries, metric, { it.label }) { metric = it }
                ChoiceChips("Fechas", ChallengePeriod.entries, period, { it.label }) { period = it }
                Text(Challenges.periodLabel(starts, ends), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = target,
                    onValueChange = { v -> target = v.filter { it.isDigit() }.take(9) },
                    label = { Text(if (metric == ChallengeMetric.DAYS) "Meta en días (opcional)" else "Meta en ${unit.label} (opcional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onCreate(title.trim(), metric, target.toDoubleOrNull() ?: 0.0, period) },
                enabled = !busy && Challenges.titleError(title) == null,
            ) { Text("Crear") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
private fun JoinChallengeDialog(busy: Boolean, onDismiss: () -> Unit, onJoin: (String) -> Unit) {
    var code by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Unirme a un reto") },
        text = {
            OutlinedTextField(
                value = code,
                onValueChange = { code = Challenges.normalizeCode(it) },
                label = { Text("Código de 6 caracteres") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onJoin(code) }, enabled = !busy && code.length == Challenges.CODE_LENGTH) { Text("Unirme") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

// ---------------------------------------------------------------- Detalle de un reto

data class ChallengeDetailUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val challenge: Challenge? = null,
    val members: List<ChallengeMember> = emptyList(),
    val myId: String = "",
)

class ChallengeDetailViewModel(
    private val challengeId: String,
    private val social: SocialRepository,
    private val challenges: ChallengeRepository,
    account: AccountRepository,
    settings: SettingsRepository,
) : ViewModel() {
    val unit: StateFlow<WeightUnit> = settings.settings.map { it.weightUnit }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WeightUnit.KG)
    private val _state = MutableStateFlow(ChallengeDetailUiState())
    val state: StateFlow<ChallengeDetailUiState> = _state.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun messageShown() { _message.value = null }

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            _state.value = _state.value.copy(loading = true, error = null)
            runCatching {
                challenges.syncMyProgress()
                ChallengeDetailUiState(
                    loading = false,
                    challenge = social.challenge(challengeId),
                    members = social.challengeMembers(challengeId),
                    myId = social.myId(),
                )
            }.onSuccess { _state.value = it }
                .onFailure { _state.value = _state.value.copy(loading = false, error = it.message) }
        }
    }

    private fun action(block: suspend () -> Unit) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            runCatching { block() }.onFailure { _message.value = it.message ?: "No se pudo completar" }
            _busy.value = false
        }
    }

    fun leave(onDone: () -> Unit) = action {
        val me = _state.value.members.firstOrNull { it.user?.id == _state.value.myId } ?: return@action
        social.leaveChallenge(me.id)
        onDone()
    }

    fun delete(onDone: () -> Unit) = action {
        social.deleteChallenge(challengeId)
        onDone()
    }
}

@Composable
fun ChallengeDetailScreen(challengeId: String, onBack: () -> Unit, onOpenUser: (String) -> Unit) {
    val viewModel = appViewModel { c, _ ->
        ChallengeDetailViewModel(challengeId, c.socialRepository, c.challengeRepository, c.accountRepository, c.settingsRepository)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val unit by viewModel.unit.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); viewModel.messageShown() } }
    var confirmLeave by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val challenge = state.challenge
    val isCreator = challenge != null && challenge.creatorId == state.myId

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            GymTopBar("Reto", onBack = onBack, actions = {
                if (challenge != null) {
                    IconButton(onClick = {
                        val text = "Únete a mi reto \"${challenge.title}\" en Gym Tracker con el código ${challenge.code}"
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                        context.startActivity(Intent.createChooser(send, "Compartir código"))
                    }) { Icon(Icons.Rounded.Share, contentDescription = "Compartir código") }
                }
            })
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = ScreenPadding,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.loading && challenge == null) item { CircularProgressIndicator(Modifier.padding(16.dp)) }
            state.error?.let { item { GymCard { SmallNote(it) } } }
            if (challenge != null) {
                item {
                    Column {
                        Text(challenge.title, style = MaterialTheme.typography.headlineSmall)
                        Text(
                            listOfNotNull(challenge.metric?.label, Challenges.periodLabel(challenge.starts, challenge.ends), statusLabel(challenge, LocalDate.now()))
                                .joinToString(" · "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (challenge.target > 0) {
                            Text("Meta: ${challengeValue(challenge.metric, challenge.target, unit)}", style = MaterialTheme.typography.bodyMedium)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("Código: ${challenge.code}", style = MaterialTheme.typography.titleMedium, color = Green)
                    }
                }
                item { SectionTitle("Tabla") }
                item {
                    GymCard {
                        if (state.members.isEmpty()) SmallNote("Nadie se ha unido todavía.")
                        val best = state.members.maxOfOrNull { it.value } ?: 0.0
                        state.members.forEachIndexed { i, member ->
                            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            MemberRow(
                                position = i + 1,
                                member = member,
                                isMe = member.user?.id == state.myId,
                                valueLabel = challengeValue(challenge.metric, member.value, unit),
                                fraction = when {
                                    challenge.target > 0 -> (member.value / challenge.target).toFloat()
                                    best > 0 -> (member.value / best).toFloat()
                                    else -> 0f
                                }.coerceIn(0f, 1f),
                                onClick = { member.user?.let { if (it.id != state.myId) onOpenUser(it.id) } },
                            )
                        }
                    }
                }
                item {
                    if (isCreator) {
                        TextButton(onClick = { confirmDelete = true }, enabled = !busy) { Text("Eliminar reto") }
                    } else if (state.members.any { it.user?.id == state.myId }) {
                        TextButton(onClick = { confirmLeave = true }, enabled = !busy) { Text("Salir del reto") }
                    }
                }
            }
        }
    }
    if (confirmLeave) {
        ConfirmDialog(
            title = "Salir del reto",
            message = "Dejarás de aparecer en la tabla. Puedes volver a unirte con el código.",
            confirmText = "Salir",
            destructive = true,
            onConfirm = { confirmLeave = false; viewModel.leave(onBack) },
            onDismiss = { confirmLeave = false },
        )
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = "Eliminar reto",
            message = "Se borrará el reto y su tabla para todos los participantes.",
            confirmText = "Eliminar",
            destructive = true,
            onConfirm = { confirmDelete = false; viewModel.delete(onBack) },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun MemberRow(position: Int, member: ChallengeMember, isMe: Boolean, valueLabel: String, fraction: Float, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (position == 1 && member.value > 0) {
                Icon(Icons.Rounded.EmojiEvents, contentDescription = "Primer lugar", tint = Green)
            } else {
                Text("$position", style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(24.dp))
            }
            Spacer(Modifier.width(10.dp))
            member.user?.let { Avatar(it, size = 32) }
            Spacer(Modifier.width(10.dp))
            Text(
                (member.user?.displayName ?: "Usuario") + if (isMe) " (tú)" else "",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(valueLabel, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(6.dp))
        LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth(), color = Green)
    }
}
