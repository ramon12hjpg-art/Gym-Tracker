package com.ramon.gymtracker.ui.social

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ramon.gymtracker.data.SocialRepository
import com.ramon.gymtracker.data.SocialUser
import com.ramon.gymtracker.ui.appViewModel
import com.ramon.gymtracker.ui.components.GymTopBar
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

data class SearchUiState(val results: List<SocialUser> = emptyList(), val searched: Boolean = false, val error: String? = null)

@OptIn(FlowPreview::class)
class SearchUsersViewModel(private val social: SocialRepository) : ViewModel() {
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()
    private val _state = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    init {
        _query.debounce(350).distinctUntilChanged().onEach { q ->
            if (q.trim().length < 2) { _state.value = SearchUiState(); return@onEach }
            runCatching { social.searchUsers(q) }
                .onSuccess { _state.value = SearchUiState(it, searched = true) }
                .onFailure { _state.value = SearchUiState(error = it.message, searched = true) }
        }.launchIn(viewModelScope)
    }

    fun setQuery(value: String) { _query.value = value.take(30) }
}

@Composable
fun SearchUsersScreen(onBack: () -> Unit, onOpenUser: (String) -> Unit) {
    val viewModel = appViewModel { c, _ -> SearchUsersViewModel(c.socialRepository) }
    val query by viewModel.query.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val focus = androidx.compose.runtime.remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(Unit) { focus.requestFocus() }
    Scaffold(topBar = { GymTopBar("Buscar personas", onBack = onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            OutlinedTextField(
                value = query,
                onValueChange = viewModel::setQuery,
                placeholder = { androidx.compose.material3.Text("@usuario o nombre") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                    .then(androidx.compose.ui.Modifier.focusRequester(focus)),
            )
            when {
                state.error != null -> SmallNote(state.error.orEmpty())
                state.searched && state.results.isEmpty() -> SmallNote("No encontramos a nadie con \"$query\".")
                !state.searched -> SmallNote("Escribe al menos 2 letras del @usuario o nombre de la persona.")
            }
            LazyColumn {
                items(state.results, key = { it.id }) { user ->
                    UserRow(user) { onOpenUser(user.id) }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}
