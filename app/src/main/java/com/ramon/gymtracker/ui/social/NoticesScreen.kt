package com.ramon.gymtracker.ui.social

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ramon.gymtracker.data.Notice
import com.ramon.gymtracker.data.NoticeType
import com.ramon.gymtracker.data.SettingsRepository
import com.ramon.gymtracker.data.SocialRepository
import com.ramon.gymtracker.ui.appViewModel
import com.ramon.gymtracker.ui.components.GymCard
import com.ramon.gymtracker.ui.components.GymTopBar
import com.ramon.gymtracker.ui.components.ScreenPadding
import com.ramon.gymtracker.ui.theme.Green
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class NoticesUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val notices: List<Notice> = emptyList(),
    /** Lo que era nuevo al abrir la pantalla (se resalta aunque ya quedó como visto). */
    val unreadAfter: String = "",
)

class NoticesViewModel(private val social: SocialRepository, private val settings: SettingsRepository) : ViewModel() {
    private val _state = MutableStateFlow(NoticesUiState())
    val state: StateFlow<NoticesUiState> = _state.asStateFlow()

    init { refresh() }

    fun refresh() {
        viewModelScope.launch {
            _state.value = _state.value.copy(loading = true, error = null)
            runCatching {
                val seen = settings.settings.first().noticesSeenAt
                val notices = social.notices()
                notices.firstOrNull()?.let { settings.setNoticesSeenAt(it.created) }
                NoticesUiState(loading = false, notices = notices, unreadAfter = seen)
            }.onSuccess { _state.value = it }
                .onFailure { _state.value = _state.value.copy(loading = false, error = it.message) }
        }
    }
}

/** Avisos dentro de la app: nuevos seguidores, me gusta y comentarios en mis entrenamientos. */
@Composable
fun NoticesScreen(onBack: () -> Unit, onOpenUser: (String) -> Unit, onOpenPost: (String) -> Unit) {
    val viewModel = appViewModel { c, _ -> NoticesViewModel(c.socialRepository, c.settingsRepository) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(topBar = { GymTopBar("Avisos", onBack = onBack) }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = ScreenPadding,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (state.loading && state.notices.isEmpty()) item { CircularProgressIndicator(Modifier.padding(16.dp)) }
            state.error?.let { item { GymCard { SmallNote(it) } } }
            if (!state.loading && state.error == null && state.notices.isEmpty()) {
                item { GymCard { SmallNote("Aquí verás cuando alguien te siga, le dé me gusta o comente tus entrenamientos.") } }
            }
            if (state.notices.isNotEmpty()) {
                item {
                    GymCard {
                        state.notices.forEachIndexed { i, notice ->
                            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            NoticeRow(notice, unread = notice.created > state.unreadAfter) {
                                when {
                                    notice.postId != null -> onOpenPost(notice.postId)
                                    notice.user != null -> onOpenUser(notice.user.id)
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
private fun NoticeRow(notice: Notice, unread: Boolean, onClick: () -> Unit) {
    val who = notice.user?.displayName ?: "Alguien"
    val what = when (notice.type) {
        NoticeType.FOLLOW -> "empezó a seguirte"
        NoticeType.LIKE -> "le dio me gusta a tu entrenamiento"
        NoticeType.COMMENT -> "comentó: ${notice.text}"
    }
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        notice.user?.let { Avatar(it, size = 36) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("$who $what", style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text(noticeDate(notice.created), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (unread) Text("Nuevo", style = MaterialTheme.typography.labelMedium, color = Green)
    }
}

/** "2026-12-26 04:21:00.123Z" → fecha y hora locales cortas. */
private fun noticeDate(created: String): String = runCatching {
    val instant = java.time.Instant.parse(created.replace(' ', 'T'))
    val local = instant.atZone(java.time.ZoneId.systemDefault())
    local.format(java.time.format.DateTimeFormatter.ofPattern("d MMM, HH:mm", com.ramon.gymtracker.domain.SpanishLocale)).replace(".", "")
}.getOrDefault("")
