package com.ramon.gymtracker.ui.social

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ramon.gymtracker.data.FeedPost
import com.ramon.gymtracker.data.PostComment
import com.ramon.gymtracker.data.SettingsRepository
import com.ramon.gymtracker.data.SocialRepository
import com.ramon.gymtracker.data.WorkoutPostRepository
import com.ramon.gymtracker.domain.SocialRules
import com.ramon.gymtracker.domain.WeightUnit
import com.ramon.gymtracker.ui.appViewModel
import com.ramon.gymtracker.ui.components.ConfirmDialog
import com.ramon.gymtracker.ui.components.GymCard
import com.ramon.gymtracker.ui.components.GymTopBar
import com.ramon.gymtracker.ui.components.ScreenPadding
import com.ramon.gymtracker.ui.components.SectionTitle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PostDetailUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val post: FeedPost? = null,
    val comments: List<PostComment> = emptyList(),
    /** El entrenamiento ya no existe (lo quitó su autor). */
    val missing: Boolean = false,
)

class PostDetailViewModel(
    private val postId: String,
    private val social: SocialRepository,
    private val posts: WorkoutPostRepository,
    settings: SettingsRepository,
) : ViewModel() {
    val unit: StateFlow<WeightUnit> = settings.settings.map { it.weightUnit }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WeightUnit.KG)
    private val _state = MutableStateFlow(PostDetailUiState())
    val state: StateFlow<PostDetailUiState> = _state.asStateFlow()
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
                val post = social.post(postId)
                if (post == null) PostDetailUiState(loading = false, missing = true)
                else PostDetailUiState(loading = false, post = post, comments = social.comments(post))
            }.onSuccess { _state.value = it }
                .onFailure { _state.value = _state.value.copy(loading = false, error = it.message) }
        }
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

    fun send(text: String, onSent: () -> Unit) {
        if (text.isBlank()) return
        action {
            social.addComment(postId, text)
            onSent()
            val post = _state.value.post ?: return@action
            val comments = social.comments(post)
            _state.value = _state.value.copy(comments = comments, post = post.copy(comments = comments.size))
        }
    }

    fun deleteComment(comment: PostComment) = action("Comentario borrado") {
        social.deleteComment(comment.id)
        val post = _state.value.post ?: return@action
        val comments = _state.value.comments.filterNot { it.id == comment.id }
        _state.value = _state.value.copy(comments = comments, post = post.copy(comments = comments.size))
    }

    fun toggleLike() {
        val post = _state.value.post ?: return
        action { _state.value = _state.value.copy(post = social.toggleLike(post)) }
    }

    fun deletePost(onDeleted: () -> Unit) {
        val post = _state.value.post ?: return
        action(if (post.isWorkout) "Entrenamiento quitado del Feed" else "Publicación borrada") {
            posts.deleteRemote(post.id)
            onDeleted()
        }
    }
}

/** Un entrenamiento compartido con sus comentarios. */
@Composable
fun PostDetailScreen(postId: String, onBack: () -> Unit, onOpenUser: (String) -> Unit) {
    val viewModel = appViewModel { c, _ -> PostDetailViewModel(postId, c.socialRepository, c.workoutPostRepository, c.settingsRepository) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val unit by viewModel.unit.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) { message?.let { snackbar.showSnackbar(it); viewModel.messageShown() } }
    var text by rememberSaveable { mutableStateOf("") }
    var toDelete by remember { mutableStateOf<PostComment?>(null) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = { GymTopBar(if (state.post?.isWorkout == false) "Publicación" else "Entrenamiento", onBack = onBack) },
        bottomBar = {
            if (state.post != null) {
                Row(
                    Modifier.fillMaxWidth().imePadding().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it.take(SocialRules.COMMENT_MAX) },
                        placeholder = { Text("Escribe un comentario") },
                        maxLines = 4,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { viewModel.send(text) { text = "" } }, enabled = text.isNotBlank() && !busy) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Enviar comentario")
                    }
                }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = ScreenPadding,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.loading && state.post == null) item { CircularProgressIndicator(Modifier.padding(16.dp)) }
            state.error?.let { item { GymCard { SmallNote(it) } } }
            if (state.missing) item { GymCard { SmallNote("Esta publicación ya no está en el Feed.") } }
            state.post?.let { post ->
                item {
                    PostCard(
                        post = post,
                        unit = unit,
                        onOpenUser = { if (!post.isMine) onOpenUser(it) },
                        onLike = viewModel::toggleLike,
                        onDelete = if (post.isMine) ({ viewModel.deletePost(onBack) }) else null,
                    )
                }
                item { SectionTitle("Comentarios") }
                item {
                    GymCard {
                        if (state.comments.isEmpty()) SmallNote("Todavía no hay comentarios. Escribe el primero.")
                        state.comments.forEachIndexed { i, comment ->
                            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            CommentRow(comment, onOpenUser, onDelete = { toDelete = comment })
                        }
                    }
                }
            }
        }
    }
    toDelete?.let { comment ->
        ConfirmDialog(
            title = "Borrar comentario",
            message = "Se borrará este comentario para todos.",
            confirmText = "Borrar",
            destructive = true,
            onConfirm = { toDelete = null; viewModel.deleteComment(comment) },
            onDismiss = { toDelete = null },
        )
    }
}

@Composable
private fun CommentRow(comment: PostComment, onOpenUser: (String) -> Unit, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp)) {
        comment.user?.let { user ->
            Column(Modifier.clickable { onOpenUser(user.id) }) { Avatar(user, size = 32) }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(comment.user?.displayName ?: "Usuario", style = MaterialTheme.typography.labelLarge)
            Text(comment.text, style = MaterialTheme.typography.bodyMedium)
        }
        if (comment.canDelete) {
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Borrar comentario", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
