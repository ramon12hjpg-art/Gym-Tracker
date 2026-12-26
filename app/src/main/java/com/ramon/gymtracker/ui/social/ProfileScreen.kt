@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.ramon.gymtracker.ui.social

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ramon.gymtracker.data.AccountException
import com.ramon.gymtracker.data.AccountRepository
import com.ramon.gymtracker.data.PublishedRoutine
import com.ramon.gymtracker.data.SocialProfile
import com.ramon.gymtracker.data.SocialRepository
import com.ramon.gymtracker.data.SocialUser
import com.ramon.gymtracker.data.observeWeekPlan
import com.ramon.gymtracker.data.db.GymDatabase
import com.ramon.gymtracker.domain.RoutineShare
import com.ramon.gymtracker.domain.SocialRules
import com.ramon.gymtracker.domain.TrainingGoal
import com.ramon.gymtracker.domain.TrainingLevel
import com.ramon.gymtracker.data.FeedPost
import com.ramon.gymtracker.data.SettingsRepository
import com.ramon.gymtracker.data.WorkoutPostRepository
import com.ramon.gymtracker.domain.WeightUnit
import com.ramon.gymtracker.ui.appViewModel
import com.ramon.gymtracker.ui.components.GymCard
import com.ramon.gymtracker.ui.components.GymTopBar
import com.ramon.gymtracker.ui.components.IconBadge
import com.ramon.gymtracker.ui.components.ListRow
import com.ramon.gymtracker.ui.components.ScreenPadding
import com.ramon.gymtracker.ui.components.SectionTitle
import com.ramon.gymtracker.ui.theme.Green
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ProfileUiState(
    val loading: Boolean = false,
    val error: String? = null,
    val profile: SocialProfile? = null,
    val routines: List<PublishedRoutine> = emptyList(),
    /** Solo en el perfil propio. */
    val followingUsers: List<SocialUser> = emptyList(),
    /** Últimos entrenamientos compartidos (parte 2). */
    val posts: List<FeedPost> = emptyList(),
)

/** [userId] null = mi perfil. */
class ProfileViewModel(
    private val userId: String?,
    private val account: AccountRepository,
    private val social: SocialRepository,
    private val database: GymDatabase,
    private val postRepository: WorkoutPostRepository,
    settings: SettingsRepository,
) : ViewModel() {
    val unit: StateFlow<WeightUnit> = settings.settings.map { it.weightUnit }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WeightUnit.KG)
    val signedIn: StateFlow<Boolean?> = account.state.map { it.session != null }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _state = MutableStateFlow(ProfileUiState())
    val state: StateFlow<ProfileUiState> = _state.asStateFlow()
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()
    fun messageShown() { _message.value = null }

    fun refresh() {
        viewModelScope.launch {
            _state.value = _state.value.copy(loading = true, error = null)
            runCatching {
                val id = userId ?: social.myId()
                ProfileUiState(
                    profile = social.profile(id),
                    routines = social.routinesBy(id),
                    followingUsers = if (userId == null) social.followingUsers() else emptyList(),
                    posts = social.postsBy(id),
                )
            }.onSuccess { _state.value = it }
                .onFailure {
                    _state.value = _state.value.copy(loading = false, error = it.message)
                    // Sesión vencida, o mi cuenta ya no existe (se borró desde otro teléfono): se revisa la
                    // sesión y, si no sirve, se cierra para que la pantalla ofrezca iniciar sesión otra vez.
                    val e = it as? AccountException
                    if (e != null && (e.sessionExpired || (userId == null && e.status == 404))) runCatching { account.refresh() }
                }
        }
    }

    fun toggleFollow() {
        val profile = _state.value.profile ?: return
        action {
            if (profile.myFollowId != null) {
                social.unfollow(profile.myFollowId)
                _state.value = _state.value.copy(profile = profile.copy(myFollowId = null, followers = profile.followers - 1))
            } else {
                val id = social.follow(profile.user.id)
                _state.value = _state.value.copy(profile = profile.copy(myFollowId = id, followers = profile.followers + 1))
            }
        }
    }

    fun toggleLike(post: FeedPost) = action {
        val updated = social.toggleLike(post)
        _state.value = _state.value.copy(posts = _state.value.posts.map { if (it.id == post.id) updated else it })
    }

    fun deletePost(post: FeedPost) = action("Entrenamiento quitado del Feed") {
        postRepository.deleteRemote(post.id)
        _state.value = _state.value.copy(posts = _state.value.posts.filterNot { it.id == post.id })
    }

    fun setAvatar(context: android.content.Context, uri: android.net.Uri) = action("Foto de perfil actualizada") {
        social.uploadAvatar(com.ramon.gymtracker.data.AvatarImage.fromUri(context, uri))
        refresh()
    }

    fun removeAvatar() = action("Foto de perfil quitada") {
        social.removeAvatar()
        refresh()
    }

    fun saveBio(bio: String, onDone: () -> Unit) = action("Perfil actualizado") {
        social.updateBio(bio)
        onDone()
        refresh()
    }

    /** Publica la rutina semanal que tengo ahora en el teléfono. */
    fun publishCurrentRoutine(title: String, description: String, goal: TrainingGoal, level: TrainingLevel, onDone: () -> Unit) =
        action("Rutina publicada") {
            val week = database.routineDao().observeWeekPlan().first()
            if (week.none { it.exercises.isNotEmpty() }) throw IllegalStateException("Tu rutina no tiene ejercicios todavía")
            social.publishRoutine(title, description, goal, level, RoutineShare.fromWeek(week, author = null))
            onDone()
            refresh()
        }

    private fun action(success: String? = null, block: suspend () -> Unit) {
        if (_busy.value) return
        viewModelScope.launch {
            _busy.value = true
            runCatching { block() }
                .onSuccess { success?.let { _message.value = it } }
                .onFailure { _message.value = it.message ?: "No se pudo completar" }
            _busy.value = false
        }
    }
}

@Composable
fun ProfileScreen(
    userId: String?,
    onBack: (() -> Unit)?,
    onOpenRoutine: (String) -> Unit,
    onOpenUser: (String) -> Unit,
    onSettings: () -> Unit,
    onSearch: () -> Unit,
    onLogin: () -> Unit,
    onAccount: () -> Unit,
    onRecommend: () -> Unit,
    onOpenPost: (String) -> Unit = {},
    onCompareRanks: (String) -> Unit = {},
    onOpenRanks: () -> Unit = {},
) {
    val viewModel = appViewModel { c, _ -> ProfileViewModel(userId, c.accountRepository, c.socialRepository, c.database, c.workoutPostRepository, c.settingsRepository) }
    val unit by viewModel.unit.collectAsStateWithLifecycle()
    val signedIn by viewModel.signedIn.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); viewModel.messageShown() } }
    LaunchedEffect(signedIn) { if (signedIn == true) viewModel.refresh() }
    var editBio by rememberSaveable { mutableStateOf(false) }
    var avatarMenu by rememberSaveable { mutableStateOf(false) }
    var newPost by rememberSaveable { mutableStateOf(false) }
    if (newPost) {
        NewPostDialog(onDismiss = { newPost = false }, onPosted = { newPost = false; viewModel.refresh() })
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.setAvatar(context, uri)
    }
    var publish by rememberSaveable { mutableStateOf(false) }
    val mine = userId == null
    val profile = state.profile

    Scaffold(
        topBar = {
            GymTopBar(
                title = if (mine) "Perfil" else profile?.let { "@${it.user.username}" } ?: "Perfil",
                onBack = onBack,
                actions = {
                    if (mine) {
                        if (signedIn == true) IconButton(onClick = onSearch) { Icon(Icons.Rounded.Search, contentDescription = "Buscar personas") }
                        IconButton(onClick = onSettings) { Icon(Icons.Rounded.Settings, contentDescription = "Ajustes") }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (signedIn == false) {
            LazyColumn(Modifier.fillMaxSize().padding(padding)) {
                // 1.20.0: los rangos se calculan en el teléfono, así que se ven también sin cuenta.
                if (mine) item { com.ramon.gymtracker.ui.progress.MyRanksCard(onOpenRanks, Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }
                item {
                    LoginPrompt(
                        "Tu perfil muestra tus rutinas publicadas para que otras personas las copien. La app funciona igual sin cuenta.",
                        onLogin = onLogin,
                        onRecommend = onRecommend,
                    )
                }
            }
            return@Scaffold
        }
        // Deslizar hacia abajo para recargar (1.19.0).
androidx.compose.material3.pulltorefresh.PullToRefreshBox(isRefreshing = state.loading && profile != null, onRefresh = viewModel::refresh, modifier = Modifier.fillMaxSize().padding(padding)) {
LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = ScreenPadding,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (mine) item { com.ramon.gymtracker.ui.progress.MyRanksCard(onOpenRanks) }
            state.error?.let { error ->
                item {
                    GymCard {
                        SmallNote(error)
                        TextButton(onClick = viewModel::refresh, modifier = Modifier.padding(start = 8.dp)) { Text("Reintentar") }
                    }
                }
            }
            if (profile == null) {
                if (state.loading) item { CircularProgressIndicator(Modifier.padding(16.dp)) }
                return@LazyColumn
            }
            item {
                ProfileHeader(
                    profile,
                    onAvatarClick = if (mine && !busy) ({ avatarMenu = true }) else null,
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (mine) {
                        OutlinedButton(onClick = { editBio = true }, modifier = Modifier.weight(1f)) { Text("Editar perfil") }
                        OutlinedButton(onClick = onAccount, modifier = Modifier.weight(1f)) { Text("Cuenta") }
                    } else if (profile.myFollowId == null) {
                        Button(onClick = viewModel::toggleFollow, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Seguir") }
                    } else {
                        OutlinedButton(onClick = viewModel::toggleFollow, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Siguiendo") }
                    }
                }
            }
            if (!mine && profile.user.ranks.isNotEmpty()) {
                item {
                    GymCard {
                        ListRow(
                            title = "Comparar rangos",
                            subtitle = "Tus rangos por músculo contra los de ${profile.user.displayName}",
                            leading = { IconBadge(Icons.Rounded.EmojiEvents, Green) },
                            onClick = { onCompareRanks(profile.user.id) },
                        )
                    }
                }
            }
            if (mine) {
                item {
                    GymCard {
                        ListRow(
                            title = "Rutinas recomendadas",
                            subtitle = "Según tu objetivo, nivel y días por semana",
                            leading = { IconBadge(Icons.Rounded.AutoAwesome, Green) },
                            onClick = onRecommend,
                        )
                    }
                }
            }
            item {
                SectionTitle(if (mine) "Mis rutinas publicadas" else "Rutinas") {
                    if (mine) TextButton(onClick = { publish = true }) { Text("Publicar") }
                }
            }
            item {
                GymCard {
                    if (state.routines.isEmpty()) {
                        SmallNote(
                            if (mine) "Publica tu rutina de la semana para que tus amigos la vean y la copien."
                            else "Todavía no publica rutinas.",
                        )
                    } else {
                        RoutineList(state.routines, showAuthor = false, onOpenRoutine)
                    }
                }
            }
            item {
                SectionTitle(if (mine) "Mis publicaciones" else "Publicaciones") {
                    if (mine) TextButton(onClick = { newPost = true }) { Text("Nueva") }
                }
            }
            if (state.posts.isEmpty()) {
                item {
                    GymCard {
                        SmallNote(
                            if (mine) "Toca Nueva para publicar texto o una foto, o comparte un entrenamiento desde Historial."
                            else "Todavía no tiene publicaciones.",
                        )
                    }
                }
            }
            items(state.posts, key = { it.id }) { post ->
                PostCard(
                    post = post,
                    unit = unit,
                    onOpenUser = null,
                    onLike = { viewModel.toggleLike(post) },
                    onDelete = if (post.isMine) ({ viewModel.deletePost(post) }) else null,
                    onOpenComments = { onOpenPost(post.id) },
                )
            }
            if (mine && state.followingUsers.isNotEmpty()) {
                item { SectionTitle("Siguiendo") }
                item {
                    GymCard {
                        state.followingUsers.forEachIndexed { i, user ->
                            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            UserRow(user) { onOpenUser(user.id) }
                        }
                    }
                }
            }
        }
}
    }

    if (avatarMenu && profile != null) {
        AlertDialog(
            onDismissRequest = { avatarMenu = false },
            title = { Text("Foto de perfil") },
            text = { Text("La ven las personas con cuenta en tu perfil, tus publicaciones, comentarios y retos.") },
            confirmButton = {
                TextButton(onClick = {
                    avatarMenu = false
                    avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }) { Text(if (profile.user.avatarUrl.isEmpty()) "Elegir foto" else "Cambiar foto") }
            },
            dismissButton = {
                if (profile.user.avatarUrl.isNotEmpty()) {
                    TextButton(onClick = { avatarMenu = false; viewModel.removeAvatar() }) { Text("Quitar foto") }
                } else {
                    TextButton(onClick = { avatarMenu = false }) { Text("Cancelar") }
                }
            },
        )
    }
    if (editBio && profile != null) {
        BioDialog(initial = profile.user.bio, busy = busy, onDismiss = { editBio = false }) { bio ->
            viewModel.saveBio(bio) { editBio = false }
        }
    }
    if (publish) {
        PublishRoutineDialog(busy = busy, onDismiss = { publish = false }) { title, description, goal, level ->
            viewModel.publishCurrentRoutine(title, description, goal, level) { publish = false }
        }
    }
}

@Composable
private fun ProfileHeader(profile: SocialProfile, onAvatarClick: (() -> Unit)? = null) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(if (onAvatarClick != null) Modifier.clickable(onClickLabel = "Cambiar foto de perfil", onClick = onAvatarClick) else Modifier) {
                Avatar(profile.user, size = 72)
                if (onAvatarClick != null) {
                    Icon(
                        Icons.Rounded.PhotoCamera,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.align(Alignment.BottomEnd).size(22.dp)
                            .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape).padding(3.dp),
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(profile.user.displayName, style = MaterialTheme.typography.titleLarge)
                Text("@${profile.user.username}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (profile.user.bio.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(profile.user.bio, style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Count(profile.followers, if (profile.followers == 1) "seguidor" else "seguidores")
            Count(profile.following, "siguiendo")
        }
    }
}

@Composable
private fun Count(value: Int, label: String) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text("$value", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun BioDialog(initial: String, busy: Boolean, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var bio by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Editar perfil") },
        text = {
            OutlinedTextField(
                value = bio,
                onValueChange = { bio = it.take(SocialRules.BIO_MAX) },
                label = { Text("Sobre ti") },
                placeholder = { Text("Ej. Entreno 4 días, enfocado en fuerza") },
                supportingText = { Text("${bio.length}/${SocialRules.BIO_MAX}") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
        },
        confirmButton = { TextButton(onClick = { onSave(bio) }, enabled = !busy) { Text("Guardar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
private fun PublishRoutineDialog(
    busy: Boolean,
    onDismiss: () -> Unit,
    onPublish: (String, String, TrainingGoal, TrainingLevel) -> Unit,
) {
    var title by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var goal by rememberSaveable { mutableStateOf(TrainingGoal.MUSCLE) }
    var level by rememberSaveable { mutableStateOf(TrainingLevel.BEGINNER) }
    val titleError = SocialRules.titleError(title)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Publicar mi rutina") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Text(
                        "Se publica tu rutina semanal actual (días, grupos y ejercicios). Pesos, historial y fotos no se publican.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                item {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it.take(SocialRules.TITLE_MAX) },
                        label = { Text("Nombre de la rutina") },
                        singleLine = true,
                        isError = title.isNotEmpty() && titleError != null,
                        supportingText = titleError?.takeIf { title.isNotEmpty() }?.let { { Text(it) } },
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    )
                }
                item {
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it.take(SocialRules.DESCRIPTION_MAX) },
                        label = { Text("Descripción (opcional)") },
                        placeholder = { Text("Series, repeticiones, consejos...") },
                        minLines = 2,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    )
                }
                item { ChoiceChips("Objetivo", TrainingGoal.entries, goal, { it.label }) { goal = it } }
                item { ChoiceChips("Nivel", TrainingLevel.entries, level, { it.label }) { level = it } }
            }
        },
        confirmButton = {
            TextButton(onClick = { onPublish(title, description, goal, level) }, enabled = !busy && titleError == null) { Text("Publicar") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}
