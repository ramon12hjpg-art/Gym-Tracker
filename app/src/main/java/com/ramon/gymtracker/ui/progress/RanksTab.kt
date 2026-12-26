package com.ramon.gymtracker.ui.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ramon.gymtracker.data.AccountRepository
import com.ramon.gymtracker.data.RankRepository
import com.ramon.gymtracker.data.RankResult
import com.ramon.gymtracker.data.SettingsRepository
import com.ramon.gymtracker.domain.MuscleRank
import com.ramon.gymtracker.domain.MuscleRanks
import com.ramon.gymtracker.domain.Rank
import com.ramon.gymtracker.domain.WeightUnit
import com.ramon.gymtracker.ui.appViewModel
import com.ramon.gymtracker.ui.components.GymCard
import com.ramon.gymtracker.ui.components.RankMap
import com.ramon.gymtracker.ui.components.ScreenPadding
import com.ramon.gymtracker.ui.components.SectionTitle
import com.ramon.gymtracker.ui.social.SmallNote
import com.ramon.gymtracker.ui.theme.RankColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class RanksViewModel(
    private val ranks: RankRepository,
    private val settings: SettingsRepository,
    account: AccountRepository,
) : ViewModel() {
    val unit: StateFlow<WeightUnit> = settings.settings.map { it.weightUnit }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WeightUnit.KG)
    val shareRanks: StateFlow<Boolean> = settings.settings.map { it.shareRanks }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    val signedIn: StateFlow<Boolean> = account.state.map { it.session != null }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    private val _result = MutableStateFlow<RankResult?>(null)
    val result: StateFlow<RankResult?> = _result.asStateFlow()

    fun refresh() {
        viewModelScope.launch { _result.value = ranks.compute() }
    }

    fun setShare(enabled: Boolean) {
        viewModelScope.launch {
            settings.setShareRanks(enabled)
            ranks.syncShared()
        }
    }
}

/** Pestaña "Rangos" de Progreso: figura con el rango de cada músculo y cómo subir al siguiente. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RanksTab() {
    val viewModel = appViewModel { c, _ -> RanksViewModel(c.rankRepository, c.settingsRepository, c.accountRepository) }
    val result by viewModel.result.collectAsStateWithLifecycle()
    val unit by viewModel.unit.collectAsStateWithLifecycle()
    val share by viewModel.shareRanks.collectAsStateWithLifecycle()
    val signedIn by viewModel.signedIn.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.refresh() }

    LazyColumn(contentPadding = ScreenPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val r = result
        if (r == null) {
            item { CircularProgressIndicator(Modifier.padding(16.dp)) }
            return@LazyColumn
        }
        if (r.body == null) {
            item { GymCard { SmallNote("Completa tu sexo, estatura y peso en Ajustes › Mis datos para calcular tus rangos.") } }
            return@LazyColumn
        }
        item {
            GymCard {
                RankMap(r.ranks.mapValues { it.value.rank }, Modifier.fillMaxWidth().padding(16.dp))
                FlowRow(
                    Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Rank.entries.forEach { RankLegend(it) }
                }
            }
        }
        item { SectionTitle("Por músculo") }
        item {
            GymCard {
                MuscleRanks.groups.forEachIndexed { i, group ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    RankRow(group.displayName, r.ranks[group], unit)
                }
            }
        }
        item {
            GymCard {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Mostrar mis rangos en mi perfil", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            if (signedIn) "Se sube solo el rango de cada músculo, para compararte con otras personas. " +
                                "Tu peso, estatura, edad y los kilos que levantas no se suben."
                            else "Necesitas una cuenta para compararte con otras personas.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(checked = share && signedIn, onCheckedChange = viewModel::setShare, enabled = signedIn)
                }
            }
        }
        item {
            Text(
                "Es una estimación: usa tu mejor serie de los últimos ${MuscleRanks.WINDOW_DAYS} días en cada músculo, " +
                    "ajustada por el equipo (barra, mancuerna, máquina…), tu peso, estatura, edad y sexo.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun RankDot(rank: Rank?, size: Int = 12) {
    Box(Modifier.size(size.dp).background(rank?.let { RankColors[it.ordinal] } ?: com.ramon.gymtracker.ui.theme.BodyFill, CircleShape))
}

@Composable
private fun RankLegend(rank: Rank) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        RankDot(rank, 10)
        Spacer(Modifier.width(4.dp))
        Text(rank.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun RankRow(name: String, rank: MuscleRank?, unit: WeightUnit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        RankDot(rank?.rank, 14)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge)
            val detail = if (rank == null) "Sin series en los últimos ${MuscleRanks.WINDOW_DAYS} días"
            else buildString {
                append("${rank.exerciseName} · ")
                append(if (rank.weightKg > 0) "${unit.format(rank.weightKg)} × ${rank.reps}" else "${rank.reps} reps")
                val next = rank.rank.next
                if (next != null && rank.nextWeightKg != null) append(" · ${next.label}: ${unit.format(rank.nextWeightKg)} × ${rank.reps}")
            }
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            rank?.rank?.label ?: "Sin rango",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = rank?.rank?.let { RankColors[it.ordinal] } ?: MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Pide a Progreso abrir una sección al entrar (por ejemplo, Rangos desde el Perfil). Se usa una vez. */
object ProgressTabRequest {
    const val RANKS = 4
    private var pending: Int? = null
    fun request(tab: Int) { pending = tab }
    fun take(): Int? = pending.also { pending = null }
}

/**
 * Figura de rangos como pieza principal del Perfil propio (1.20.0). Se calcula en el teléfono, así
 * que se ve también sin cuenta. Sin datos personales o sin series recientes no muestra nada.
 */
@Composable
fun MyRanksCard(onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val viewModel = appViewModel { c, _ -> RanksViewModel(c.rankRepository, c.settingsRepository, c.accountRepository) }
    val result by viewModel.result.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.refresh() }
    val r = result ?: return
    if (r.body == null || r.ranks.isEmpty()) return
    GymCard(modifier = modifier, onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Tus rangos", style = MaterialTheme.typography.titleMedium)
                val top = r.ranks.values.maxByOrNull { it.rank.ordinal }
                if (top != null) {
                    Text(
                        "Mejor: ${top.group.displayName} en ${top.rank.label}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text("Ver detalle", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        RankMap(r.ranks.mapValues { it.value.rank }, Modifier.fillMaxWidth().padding(top = 12.dp))
    }
}
