package com.ramon.gymtracker.ui.social

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ramon.gymtracker.data.AccountRepository
import com.ramon.gymtracker.data.PublishedRoutine
import com.ramon.gymtracker.data.SettingsRepository
import com.ramon.gymtracker.data.SocialRepository
import com.ramon.gymtracker.domain.BaseRoutine
import com.ramon.gymtracker.domain.Recommendations
import com.ramon.gymtracker.domain.Sex
import com.ramon.gymtracker.domain.TrainingGoal
import com.ramon.gymtracker.domain.TrainingLevel
import com.ramon.gymtracker.domain.TrainingProfile
import com.ramon.gymtracker.ui.appViewModel
import com.ramon.gymtracker.ui.components.GymCard
import com.ramon.gymtracker.ui.components.GymTopBar
import com.ramon.gymtracker.ui.components.ScreenPadding
import com.ramon.gymtracker.ui.components.SectionTitle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class RecommendViewModel(
    private val settings: SettingsRepository,
    private val account: AccountRepository,
    private val social: SocialRepository,
    private val baseRoutines: List<BaseRoutine>,
) : ViewModel() {
    /** null mientras carga; [Unit] envuelto para distinguir "sin contestar". */
    val profile: StateFlow<Loaded<TrainingProfile?>> = settings.settings.map { Loaded(it.trainingProfile) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Loaded(null, loaded = false))

    private val _community = MutableStateFlow<List<PublishedRoutine>>(emptyList())
    val community: StateFlow<List<PublishedRoutine>> = _community.asStateFlow()

    fun ranked(profile: TrainingProfile): List<BaseRoutine> = Recommendations.rankBase(profile, baseRoutines)

    fun save(profile: TrainingProfile) {
        viewModelScope.launch { settings.setTrainingProfile(profile) }
    }

    /** Rutinas de la comunidad ordenadas con el mismo puntaje (solo con sesión; sin señal, nada). */
    fun loadCommunity(profile: TrainingProfile) {
        viewModelScope.launch {
            if (account.state.first().session == null) return@launch
            runCatching { social.popularRoutines(goal = profile.goal) }
                .onSuccess { list ->
                    _community.value = list.sortedByDescending {
                        Recommendations.score(profile, it.goal?.key.orEmpty(), it.level?.key.orEmpty(), it.days)
                    }.take(10)
                }
        }
    }
}

data class Loaded<T>(val value: T, val loaded: Boolean = true)

@Composable
fun RecommendScreen(onBack: () -> Unit, onOpenBase: (String) -> Unit, onOpenRoutine: (String) -> Unit) {
    val viewModel = appViewModel { c, _ ->
        RecommendViewModel(c.settingsRepository, c.accountRepository, c.socialRepository, c.baseRoutines)
    }
    val loaded by viewModel.profile.collectAsStateWithLifecycle()
    val community by viewModel.community.collectAsStateWithLifecycle()
    var editing by rememberSaveable { mutableStateOf(false) }
    val profile = loaded.value
    LaunchedEffect(profile) { profile?.let(viewModel::loadCommunity) }

    Scaffold(topBar = { GymTopBar("Rutinas recomendadas", onBack = onBack) }) { padding ->
        if (!loaded.loaded) return@Scaffold
        if (profile == null || editing) {
            Questionnaire(
                initial = profile,
                modifier = Modifier.padding(padding),
                onDone = { viewModel.save(it); editing = false },
            )
            return@Scaffold
        }
        val ranked = viewModel.ranked(profile)
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = ScreenPadding,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column {
                    Text(
                        "${profile.goal.label} · ${profile.level.label} · ${profile.days} días por semana",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = { editing = true }) { Text("Cambiar respuestas") }
                }
            }
            item { SectionTitle("Para ti") }
            item {
                GymCard {
                    ranked.take(3).forEachIndexed { i, routine ->
                        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        BaseRoutineRow(routine, highlight = if (i == 0) "Mejor opción para ti" else null) { onOpenBase(routine.id) }
                    }
                }
            }
            if (community.isNotEmpty()) {
                item { SectionTitle("De la comunidad") }
                item { GymCard { RoutineList(community, showAuthor = true, onOpenRoutine) } }
            }
            if (ranked.size > 3) {
                item { SectionTitle("Otras rutinas base") }
                item {
                    GymCard {
                        ranked.drop(3).forEachIndexed { i, routine ->
                            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            BaseRoutineRow(routine) { onOpenBase(routine.id) }
                        }
                    }
                }
            }
            item {
                Text(
                    "Tus respuestas se guardan solo en este teléfono y sirven para ordenar las rutinas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Questionnaire(initial: TrainingProfile?, modifier: Modifier, onDone: (TrainingProfile) -> Unit) {
    var goal by rememberSaveable { mutableStateOf(initial?.goal) }
    var level by rememberSaveable { mutableStateOf(initial?.level) }
    var days by rememberSaveable { mutableIntStateOf(initial?.days ?: 3) }
    var sex by rememberSaveable { mutableStateOf(initial?.sex) }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = ScreenPadding,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Text(
                "Contesta 4 preguntas y te mostramos las rutinas que mejor te quedan. Puedes copiar una a tu " +
                    "semana con un toque.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item { ChoiceChips("¿Cuál es tu objetivo?", TrainingGoal.entries, goal, { it.label }) { goal = it } }
        item { ChoiceChips("¿Cuánta experiencia tienes?", TrainingLevel.entries, level, { it.label }) { level = it } }
        item { ChoiceChips("¿Cuántos días por semana puedes entrenar?", (2..6).toList(), days, { "$it días" }) { days = it } }
        item {
            ChoiceChips("Sexo", com.ramon.gymtracker.domain.ProfileData.sexOptions, sex, { it.label }) { sex = it }
            Text(
                "Solo cambia el énfasis (más pierna y glúteo, o más torso). Todas las rutinas sirven para cualquiera.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        item {
            Spacer(Modifier.height(4.dp))
            val g = goal
            val l = level
            Button(
                onClick = { if (g != null && l != null) onDone(TrainingProfile(g, l, days, sex ?: Sex.UNSPECIFIED)) },
                enabled = g != null && l != null,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Ver mis rutinas") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> ChoiceChips(label: String, options: List<T>, selected: T?, text: (T) -> String, onSelect: (T) -> Unit) {
    Column {
        Text(label, style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { option ->
                FilterChip(selected = option == selected, onClick = { onSelect(option) }, label = { Text(text(option)) })
            }
        }
    }
}
