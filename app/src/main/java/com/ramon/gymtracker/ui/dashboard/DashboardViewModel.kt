package com.ramon.gymtracker.ui.dashboard

import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.map
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ramon.gymtracker.AppContainer
import com.ramon.gymtracker.data.DayPlan
import com.ramon.gymtracker.data.db.WorkoutSummary
import com.ramon.gymtracker.data.observeWeekPlan
import com.ramon.gymtracker.domain.ActivityCalendar
import com.ramon.gymtracker.domain.TrainingStats
import com.ramon.gymtracker.domain.toLocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

/** Datos del calendario anual. Solo cuenta entrenamientos terminados. */
data class CalendarState(
    val year: Int,
    val levels: Map<LocalDate, Int> = emptyMap(),
    val workoutsByDay: Map<LocalDate, List<WorkoutSummary>> = emptyMap(),
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
) {
    val daysTrained: Int get() = workoutsByDay.size
}

/** Un día de la semana actual en el encabezado de Inicio. */
data class WeekDayState(val date: LocalDate, val trained: Boolean, val scheduled: Boolean)

data class DashboardUiState(
    val loaded: Boolean = false,
    val userName: String? = null,
    val today: DayPlan? = null,
    val trainedToday: Boolean = false,
    val activeWorkoutStartedAt: Long? = null,
    val streak: Int = 0,
    val bestStreak: Int = 0,
    val week: List<WeekDayState> = emptyList(),
    val daysTrainedThisWeek: Int = 0,
    val scheduledDaysPerWeek: Int = 0,
    val lastWorkout: WorkoutSummary? = null,
    val calendar: CalendarState = CalendarState(LocalDate.now().year),
    val unit: com.ramon.gymtracker.domain.WeightUnit = com.ramon.gymtracker.domain.WeightUnit.KG,
)

/** Datos extra del último entrenamiento en Inicio (1.20.0). */
data class LastWorkoutExtra(val workoutId: Long, val volumeKg: Double, val records: Int)

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModel(private val container: AppContainer) : ViewModel() {
    private val db = container.database

    private val lastId = db.workoutDao().observeFinishedSummaries()
        .map { it.firstOrNull() }
        .distinctUntilChanged { a, b -> a?.id == b?.id && a?.finishedAt == b?.finishedAt }

    /** Volumen y récords de peso del último entrenamiento. */
    val lastExtra: StateFlow<LastWorkoutExtra?> = lastId
        .mapLatest { w ->
            w?.let {
                val dao = db.workoutDao()
                LastWorkoutExtra(
                    it.id,
                    dao.volumesBetween(it.startedAt, it.startedAt + 1).firstOrNull()?.volumeKg ?: 0.0,
                    dao.weightRecordCount(it.id, it.startedAt),
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _rankUps = MutableStateFlow<List<com.ramon.gymtracker.domain.MuscleRank>>(emptyList())
    /** Grupos que subieron de rango desde la última vez (se revisa al abrir y al terminar un entrenamiento). */
    val rankUps: StateFlow<List<com.ramon.gymtracker.domain.MuscleRank>> = _rankUps.asStateFlow()

    init {
        viewModelScope.launch {
            lastId.collect {
                val ups = runCatching { container.rankRepository.checkRankUps() }.getOrDefault(emptyList())
                if (ups.isNotEmpty()) _rankUps.value = ups
            }
        }
    }

    fun rankUpsShown() { _rankUps.value = emptyList() }
    private val selectedYear = MutableStateFlow(LocalDate.now().year)

    private val yearSummaries = selectedYear.flatMapLatest { year ->
        val zone = ZoneId.systemDefault()
        db.workoutDao().observeSummariesBetween(
            LocalDate.of(year, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli(),
            LocalDate.of(year + 1, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli(),
        )
    }

    val uiState: StateFlow<DashboardUiState> = combine(
        db.workoutDao().observeFinishedSummaries(),
        yearSummaries,
        db.routineDao().observeWeekPlan(),
        container.settingsRepository.settings,
        db.workoutDao().observeActiveWorkout(),
    ) { all, year, weekPlan, settings, active ->
        buildState(all, year, weekPlan, settings.userName, active?.workout?.startedAt).copy(unit = settings.weightUnit)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardUiState())

    fun saveName(name: String) {
        viewModelScope.launch { container.settingsRepository.setUserName(name) }
    }

    fun changeYear(delta: Int) {
        selectedYear.value += delta
    }

    /** Inicia el entrenamiento de hoy (o uno libre si es descanso) y avisa para abrir la lista. */
    fun startToday(onStarted: () -> Unit) {
        viewModelScope.launch {
            val plan = uiState.value.today
            container.workoutRepository.startWorkout(if (plan == null || plan.isRestDay) null else plan.dayOfWeek)
            onStarted()
        }
    }

    private fun buildState(
        all: List<WorkoutSummary>,
        year: List<WorkoutSummary>,
        weekPlan: List<DayPlan>,
        userName: String?,
        activeStartedAt: Long?,
    ): DashboardUiState {
        val today = LocalDate.now()
        val trainedDates = all.map { it.startedAt.toLocalDate() }.toSet()
        val scheduledDays = weekPlan.filterNot { it.isRestDay }.map { it.dayOfWeek }.toSet()
        val monday = TrainingStats.startOfWeek(today)
        val byDay = year.groupBy { it.startedAt.toLocalDate() }
        val firstYear = all.minOfOrNull { it.startedAt.toLocalDate().year } ?: today.year
        val shownYear = selectedYear.value
        return DashboardUiState(
            loaded = true,
            userName = userName,
            today = weekPlan.firstOrNull { it.dayOfWeek == today.dayOfWeek.value },
            trainedToday = today in trainedDates,
            activeWorkoutStartedAt = activeStartedAt,
            streak = TrainingStats.currentStreak(trainedDates, scheduledDays, today),
            bestStreak = TrainingStats.bestStreak(trainedDates, scheduledDays, today),
            week = (0L..6L).map { i ->
                val date = monday.plusDays(i)
                WeekDayState(date, date in trainedDates, scheduledDays.isEmpty() || date.dayOfWeek.value in scheduledDays)
            },
            daysTrainedThisWeek = trainedDates.count { !it.isBefore(monday) && !it.isAfter(today) },
            scheduledDaysPerWeek = scheduledDays.size,
            lastWorkout = all.firstOrNull(),
            calendar = CalendarState(
                year = shownYear,
                levels = ActivityCalendar.levels(byDay.mapValues { (_, list) -> list.sumOf { it.workingSetCount }.coerceAtLeast(1) }),
                workoutsByDay = byDay,
                canGoBack = shownYear > firstYear,
                canGoForward = shownYear < today.year,
            ),
        )
    }
}
