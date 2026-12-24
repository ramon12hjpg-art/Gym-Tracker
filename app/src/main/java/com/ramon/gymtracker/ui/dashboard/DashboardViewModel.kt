package com.ramon.gymtracker.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ramon.gymtracker.data.DayPlan
import com.ramon.gymtracker.data.SettingsRepository
import com.ramon.gymtracker.data.db.BodyEntryEntity
import com.ramon.gymtracker.data.db.GymDatabase
import com.ramon.gymtracker.data.db.WorkoutSummary
import com.ramon.gymtracker.data.observeWeekPlan
import com.ramon.gymtracker.domain.TrainingStats
import com.ramon.gymtracker.domain.WeightUnit
import com.ramon.gymtracker.domain.toLocalDate
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class WeekDayStatus(
    val date: LocalDate,
    val trained: Boolean,
    val scheduled: Boolean,
    val setCount: Int,
)

data class NextWorkout(val date: LocalDate, val plan: DayPlan)

data class DashboardUiState(
    val loaded: Boolean = false,
    val userName: String? = null,
    val unit: WeightUnit = WeightUnit.KG,
    val workoutsThisYear: Int = 0,
    val daysTrainedThisWeek: Int = 0,
    val scheduledDaysPerWeek: Int = 0,
    val streak: Int = 0,
    val lastWorkout: WorkoutSummary? = null,
    val nextWorkout: NextWorkout? = null,
    val latestWeight: BodyEntryEntity? = null,
    val week: List<WeekDayStatus> = emptyList(),
    val hasActiveWorkout: Boolean = false,
    val hasRoutine: Boolean = false,
)

class DashboardViewModel(db: GymDatabase, private val settingsRepository: SettingsRepository) : ViewModel() {

    val uiState: StateFlow<DashboardUiState> = combine(
        db.workoutDao().observeFinishedSummaries(),
        db.routineDao().observeWeekPlan(),
        db.bodyDao().observeLatestWeight(),
        settingsRepository.settings,
        db.workoutDao().observeActiveWorkout(),
    ) { summaries, weekPlan, latestWeight, settings, active ->
        buildState(summaries, weekPlan, latestWeight, settings.userName, settings.weightUnit, active != null)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardUiState())

    fun saveName(name: String) {
        viewModelScope.launch { settingsRepository.setUserName(name) }
    }

    private fun buildState(
        summaries: List<WorkoutSummary>,
        weekPlan: List<DayPlan>,
        latestWeight: BodyEntryEntity?,
        userName: String?,
        unit: WeightUnit,
        hasActiveWorkout: Boolean,
    ): DashboardUiState {
        val today = LocalDate.now()
        val setsByDate = summaries.groupBy { it.startedAt.toLocalDate() }.mapValues { (_, list) -> list.sumOf { it.setCount } }
        val trainedDates = setsByDate.keys
        val scheduledDays = weekPlan.filterNot { it.isRestDay }.map { it.dayOfWeek }.toSet()
        val monday = TrainingStats.startOfWeek(today)
        val week = (0..6).map { offset ->
            val date = monday.plusDays(offset.toLong())
            WeekDayStatus(
                date = date,
                trained = date in trainedDates,
                scheduled = date.dayOfWeek.value in scheduledDays,
                setCount = setsByDate[date] ?: 0,
            )
        }
        val nextDate = TrainingStats.nextScheduledDate(scheduledDays, today, trainedToday = today in trainedDates)
        return DashboardUiState(
            loaded = true,
            userName = userName,
            unit = unit,
            workoutsThisYear = summaries.count { it.startedAt.toLocalDate().year == today.year },
            daysTrainedThisWeek = week.count { it.trained },
            scheduledDaysPerWeek = scheduledDays.size,
            streak = TrainingStats.currentStreak(trainedDates, scheduledDays, today),
            lastWorkout = summaries.firstOrNull(),
            nextWorkout = nextDate?.let { date -> NextWorkout(date, weekPlan.first { it.dayOfWeek == date.dayOfWeek.value }) },
            latestWeight = latestWeight,
            week = week,
            hasActiveWorkout = hasActiveWorkout,
            hasRoutine = scheduledDays.isNotEmpty(),
        )
    }
}
