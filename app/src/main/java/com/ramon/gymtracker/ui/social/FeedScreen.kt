@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.ramon.gymtracker.ui.social

import com.ramon.gymtracker.ui.components.EmptyState
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import kotlinx.coroutines.flow.combine
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import com.ramon.gymtracker.data.AccountRepository
import com.ramon.gymtracker.data.FeedPost
import com.ramon.gymtracker.data.SettingsRepository
import com.ramon.gymtracker.data.WorkoutPostRepository
import com.ramon.gymtracker.domain.WeightUnit
import com.ramon.gymtracker.data.PublishedRoutine
import com.ramon.gymtracker.data.SocialRepository
import com.ramon.gymtracker.data.SocialUser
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class FeedUiState(
    val loading: Boolean = false,
    val error: String? = null,
    val following: List<SocialUser> = emptyList(),
    val fromFollowing: List<PublishedRoutine> = emptyList(),
    val popular: List<PublishedRoutine> = emptyList(),
    /** Entrenamientos compartidos míos y de quienes sigo (parte 2). */
    val posts: List<FeedPost> = emptyList(),
    /** Fechas de los avisos recientes, para contar los no leídos (parte 3). */
    val noticeDates: List<String> = emptyList(),
    val loaded: Boolean = false,
)

class FeedViewModel(
    private val account: AccountRepository,
    private val social: SocialRepository,
    private val posts: WorkoutPostRepository,
    settings: SettingsRepository,
) : ViewModel() {
    val unit: StateFlow<WeightUnit> = settings.settings.map { it.weightUnit }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WeightUnit.KG)
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun clearMessage() { _message.value = null }

    /** null = todavía no se sabe; luego si hay sesión. */
    val signedIn: StateFlow<Boolean?> = account.state.map { it.session != null }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _state = MutableStateFlow(FeedUiState())
    val state: StateFlow<FeedUiState> = _state.asStateFlow()

    /** Avisos más nuevos que el último visto; baja solo al abrir Avisos. */
    val unreadNotices: StateFlow<Int> = combine(_state, settings.settings) { s, prefs ->
        s.noticeDates.count { it > prefs.noticesSeenAt }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    fun refresh() {
        if (_state.value.loading) return
        viewModelScope.launch {
            _state.value = _state.value.copy(loading = true, error = null)
            runCatching {
                posts.sendPending()
                val following = social.followingUsers()
                FeedUiState(
                    following = following,
                    fromFollowing = social.followingRoutines(following),
                    popular = social.popularRoutines(),
                    posts = social.feedPosts(following),
                    noticeDates = runCatching { social.notices().map { it.created } }.getOrDefault(emptyList()),
                    loaded = true,
                )
            }.onSuccess { _state.value = it }
                .onFailure {
                    _state.value = _state.value.copy(loading = false, error = it.message)
                    if ((it as? com.ramon.gymtracker.data.AccountException)?.sessionExpired == true) runCatching { account.refresh() }
                }
        }
    }

    fun toggleLike(post: FeedPost) {
        viewModelScope.launch {
            runCatching { social.toggleLike(post) }
                .onSuccess { updated -> _state.value = _state.value.copy(posts = _state.value.posts.map { if (it.id == post.id) updated else it }) }
                .onFailure { _message.value = it.message }
        }
    }

    fun delete(post: FeedPost) {
        viewModelScope.launch {
            runCatching { posts.deleteRemote(post.id) }
                .onSuccess { _state.value = _state.value.copy(posts = _state.value.posts.filterNot { it.id == post.id }) }
                .onFailure { _message.value = it.message }
        }
    }
}

@Composable
fun FeedScreen(
    onOpenRoutine: (String) -> Unit,
    onOpenUser: (String) -> Unit,
    onSearch: () -> Unit,
    onLogin: () -> Unit,
    onRecommend: () -> Unit,
    onOpenPost: (String) -> Unit,
    onNotices: () -> Unit,
    onChallenges: () -> Unit,
) {
    val viewModel = appViewModel { c, _ -> FeedViewModel(c.accountRepository, c.socialRepository, c.workoutPostRepository, c.settingsRepository) }
    val signedIn by viewModel.signedIn.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val unit by viewModel.unit.collectAsStateWithLifecycle()
    val unread by viewModel.unreadNotices.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); viewModel.clearMessage() } }
    LaunchedEffect(signedIn) { if (signedIn == true) viewModel.refresh() }
    var newPost by rememberSaveable { mutableStateOf(false) }
    if (newPost) {
        NewPostDialog(onDismiss = { newPost = false }, onPosted = { newPost = false; viewModel.refresh() })
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }, floatingActionButton = {
        if (signedIn == true) {
            FloatingActionButton(onClick = { newPost = true }) { Icon(Icons.Rounded.Add, contentDescription = "Nueva publicación") }
        }
    }, topBar = {
        GymTopBar("Feed", actions = {
            if (signedIn == true) {
                IconButton(onClick = onNotices) {
                    BadgedBox(badge = { if (unread > 0) Badge { Text(if (unread > 9) "9+" else "$unread") } }) {
                        Icon(Icons.Rounded.Notifications, contentDescription = if (unread > 0) "Avisos, $unread nuevos" else "Avisos")
                    }
                }
                IconButton(onClick = viewModel::refresh) { Icon(Icons.Rounded.Refresh, contentDescription = "Actualizar") }
                IconButton(onClick = onSearch) { Icon(Icons.Rounded.Search, contentDescription = "Buscar personas") }
            }
        })
    }) { padding ->
        when (signedIn) {
            null -> Unit
            false -> LazyColumn(Modifier.fillMaxSize().padding(padding)) {
                item {
                    LoginPrompt(
                        "Con una cuenta puedes seguir a otras personas, ver sus entrenamientos y las rutinas que publican, y copiarlas.",
                        onLogin = onLogin,
                        onRecommend = onRecommend,
                    )
                }
            }
            true -> // Deslizar hacia abajo para recargar (1.19.0).
androidx.compose.material3.pulltorefresh.PullToRefreshBox(isRefreshing = state.loading && state.loaded, onRefresh = viewModel::refresh, modifier = Modifier.fillMaxSize().padding(padding)) {
LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = ScreenPadding,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    GymCard {
                        ListRow(
                            title = "Rutinas recomendadas para ti",
                            subtitle = "Según tu objetivo, nivel y días por semana",
                            leading = { IconBadge(Icons.Rounded.AutoAwesome, Green) },
                            onClick = onRecommend,
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        ListRow(
                            title = "Retos",
                            subtitle = "Compite con tus amigos por días o volumen",
                            leading = { IconBadge(Icons.Rounded.EmojiEvents, Green) },
                            onClick = onChallenges,
                        )
                    }
                }
                state.error?.let { error ->
                    item {
                        GymCard {
                            SmallNote(error)
                            TextButton(onClick = viewModel::refresh, modifier = Modifier.padding(start = 8.dp)) { Text("Reintentar") }
                        }
                    }
                }
                if (state.loading && !state.loaded) item { CircularProgressIndicator(Modifier.padding(16.dp)) }
                // 1.20.0: si no hay nada que mostrar, un solo estado vacío con acciones en lugar de tres tarjetas.
                val allEmpty = state.posts.isEmpty() && state.following.isEmpty() && state.popular.isEmpty()
                if (state.loaded && allEmpty) {
                    item {
                        EmptyState(
                            icon = Icons.Rounded.Groups,
                            title = "Tu Feed está vacío",
                            message = "Sigue a tus amigos para ver sus entrenamientos y rutinas, o publica el tuyo.",
                            action = {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Button(onClick = onSearch) { Text("Buscar personas") }
                                    TextButton(onClick = { newPost = true }) { Text("Publicar algo") }
                                }
                            },
                        )
                    }
                }
                if (state.loaded && !allEmpty) {
                    item { SectionTitle("Publicaciones") }
                    if (state.posts.isEmpty()) {
                        item {
                            GymCard {
                                SmallNote(
                                    "Aquí salen tus publicaciones y las de quienes sigues. Toca + para publicar algo, o " +
                                        "comparte un entrenamiento desde Historial con \"Compartir en el Feed\".",
                                )
                            }
                        }
                    }
                    items(state.posts, key = { it.id }) { post ->
                        PostCard(
                            post = post,
                            unit = unit,
                            onOpenUser = { if (!post.isMine) onOpenUser(it) },
                            onLike = { viewModel.toggleLike(post) },
                            onDelete = if (post.isMine) ({ viewModel.delete(post) }) else null,
                            onOpenComments = { onOpenPost(post.id) },
                        )
                    }
                    item { SectionTitle("Rutinas de quienes sigues") }
                    item {
                        GymCard {
                            when {
                                state.following.isEmpty() -> {
                                    SmallNote("Aún no sigues a nadie. Busca a tus amigos por su @usuario o nombre.")
                                    TextButton(onClick = onSearch, modifier = Modifier.padding(start = 8.dp)) { Text("Buscar personas") }
                                }
                                state.fromFollowing.isEmpty() ->
                                    SmallNote("Las ${state.following.size} personas que sigues todavía no publican rutinas.")
                                else -> RoutineList(state.fromFollowing, showAuthor = true, onOpenRoutine)
                            }
                        }
                    }
                    item { SectionTitle("Más copiadas") }
                    item {
                        GymCard {
                            if (state.popular.isEmpty()) {
                                SmallNote("Nadie ha publicado rutinas todavía. Sé el primero desde tu Perfil.")
                            } else {
                                RoutineList(state.popular, showAuthor = true, onOpenRoutine)
                            }
                        }
                    }
                }
            }
}
        }
    }
}

@Composable
fun RoutineList(routines: List<PublishedRoutine>, showAuthor: Boolean, onOpen: (String) -> Unit) {
    routines.forEachIndexed { index, routine ->
        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        PublishedRoutineRow(routine, showAuthor) { onOpen(routine.id) }
    }
}
