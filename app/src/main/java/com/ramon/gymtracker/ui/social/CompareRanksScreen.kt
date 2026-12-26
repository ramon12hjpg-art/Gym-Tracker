package com.ramon.gymtracker.ui.social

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ramon.gymtracker.data.RankRepository
import com.ramon.gymtracker.data.SocialRepository
import com.ramon.gymtracker.data.SocialUser
import com.ramon.gymtracker.data.model.MuscleGroup
import com.ramon.gymtracker.domain.MuscleRanks
import com.ramon.gymtracker.domain.Rank
import com.ramon.gymtracker.ui.appViewModel
import com.ramon.gymtracker.ui.components.GymCard
import com.ramon.gymtracker.ui.components.GymTopBar
import com.ramon.gymtracker.ui.components.RankMap
import com.ramon.gymtracker.ui.components.ScreenPadding
import com.ramon.gymtracker.ui.components.SectionTitle
import com.ramon.gymtracker.ui.progress.RankDot
import com.ramon.gymtracker.ui.theme.RankColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class CompareRanksUiState(
    val loading: Boolean = true,
    val error: String? = null,
    val other: SocialUser? = null,
    val mine: Map<MuscleGroup, Rank> = emptyMap(),
    val theirs: Map<MuscleGroup, Rank> = emptyMap(),
    val mineMissingData: Boolean = false,
)

class CompareRanksViewModel(private val userId: String, private val social: SocialRepository, private val ranks: RankRepository) : ViewModel() {
    private val _state = MutableStateFlow(CompareRanksUiState())
    val state: StateFlow<CompareRanksUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            runCatching {
                val other = social.profile(userId).user
                val mine = ranks.compute()
                CompareRanksUiState(
                    loading = false,
                    other = other,
                    mine = mine.ranks.mapValues { it.value.rank },
                    theirs = other.ranks.mapNotNull { (k, v) ->
                        val group = MuscleGroup.fromNameOrNull(k) ?: return@mapNotNull null
                        Rank.fromOrdinal(v)?.let { group to it }
                    }.toMap(),
                    mineMissingData = mine.body == null,
                )
            }.onSuccess { _state.value = it }
                .onFailure { _state.value = CompareRanksUiState(loading = false, error = it.message) }
        }
    }
}

/** Mis rangos (calculados en el teléfono) contra los que otra persona decidió mostrar. */
@Composable
fun CompareRanksScreen(userId: String, onBack: () -> Unit) {
    val viewModel = appViewModel { c, _ -> CompareRanksViewModel(userId, c.socialRepository, c.rankRepository) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val otherName = state.other?.displayName ?: "Otra persona"
    Scaffold(topBar = { GymTopBar("Comparar rangos", onBack = onBack) }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (state.loading) item { CircularProgressIndicator(Modifier.padding(16.dp)) }
            state.error?.let { item { GymCard { SmallNote(it) } } }
            if (state.loading || state.error != null) return@LazyColumn
            if (state.theirs.isEmpty()) item { GymCard { SmallNote("$otherName no muestra sus rangos.") } }
            if (state.mineMissingData) item { GymCard { SmallNote("Completa tus datos en Ajustes › Mis datos para ver tus rangos.") } }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Tú", style = MaterialTheme.typography.titleSmall)
                        RankMap(state.mine, Modifier.fillMaxWidth().padding(top = 6.dp))
                    }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(otherName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        RankMap(state.theirs, Modifier.fillMaxWidth().padding(top = 6.dp))
                    }
                }
            }
            item { SectionTitle("Por músculo") }
            item {
                GymCard {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text("", Modifier.weight(1.2f))
                        Text("Tú", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                        Text(otherName, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    MuscleRanks.groups.forEach { group ->
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(group.displayName, Modifier.weight(1.2f), style = MaterialTheme.typography.bodyMedium)
                            RankCell(state.mine[group], state.theirs[group], Modifier.weight(1f))
                            RankCell(state.theirs[group], state.mine[group], Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RankCell(rank: Rank?, other: Rank?, modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        RankDot(rank, 10)
        Spacer(Modifier.width(6.dp))
        val ahead = rank != null && (other == null || rank > other)
        Text(
            rank?.label ?: "—",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (ahead) FontWeight.Bold else FontWeight.Normal,
            color = rank?.let { RankColors[it.ordinal] } ?: MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
