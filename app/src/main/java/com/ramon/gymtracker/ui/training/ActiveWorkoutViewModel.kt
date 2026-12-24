package com.ramon.gymtracker.ui.training

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ramon.gymtracker.data.SettingsRepository
import com.ramon.gymtracker.data.WorkoutRepository
import com.ramon.gymtracker.data.db.ExerciseDao
import com.ramon.gymtracker.data.db.ExerciseEntity
import com.ramon.gymtracker.data.db.WorkoutDao
import com.ramon.gymtracker.data.db.WorkoutSetEntity
import com.ramon.gymtracker.data.db.WorkoutWithExercises
import com.ramon.gymtracker.domain.NewRecord
import com.ramon.gymtracker.domain.WeightUnit
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ActiveWorkoutUiState(
    val loaded: Boolean = false,
    val workout: WorkoutWithExercises? = null,
    val unit: WeightUnit = WeightUnit.KG,
    /** Series de la última vez por id de ejercicio. */
    val lastTime: Map<Long, List<WorkoutSetEntity>> = emptyMap(),
) {
    val completedSetCount: Int get() = workout?.exercises?.sumOf { e -> e.sets.count { it.isCompleted } } ?: 0
}

sealed interface FinishResult {
    data class Saved(val workoutId: Long, val records: List<NewRecord>) : FinishResult
    data object Discarded : FinishResult
    /** Guardando: evita que la pantalla se cierre al desaparecer el entrenamiento en curso. */
    data object InProgress : FinishResult
}

@OptIn(ExperimentalCoroutinesApi::class)
class ActiveWorkoutViewModel(
    workoutDao: WorkoutDao,
    exerciseDao: ExerciseDao,
    settingsRepository: SettingsRepository,
    private val repository: WorkoutRepository,
) : ViewModel() {

    private val activeWorkout = workoutDao.observeActiveWorkout()

    private val lastTime = activeWorkout
        .map { w -> w?.exercises?.map { it.exercise.exerciseId }?.toSet().orEmpty() }
        .distinctUntilChanged()
        .mapLatest { ids -> ids.associateWith { workoutDao.getLastCompletedSets(it) } }
        .onStart { emit(emptyMap()) }

    val uiState: StateFlow<ActiveWorkoutUiState> = combine(
        activeWorkout, settingsRepository.settings, lastTime,
    ) { workout, settings, last ->
        ActiveWorkoutUiState(loaded = true, workout = workout, unit = settings.weightUnit, lastTime = last)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ActiveWorkoutUiState())

    val allExercises: StateFlow<List<ExerciseEntity>> = exerciseDao.observeActive()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _finishResult = MutableStateFlow<FinishResult?>(null)
    val finishResult: StateFlow<FinishResult?> = _finishResult.asStateFlow()

    fun updateWeight(setId: Long, kg: Double) = launch { repository.updateSetWeight(setId, kg) }
    fun updateReps(setId: Long, reps: Int) = launch { repository.updateSetReps(setId, reps) }
    fun setCompleted(setId: Long, completed: Boolean) = launch { repository.updateSetCompleted(setId, completed) }
    fun deleteSet(setId: Long) = launch { repository.deleteSet(setId) }
    fun addSet(workoutExerciseId: Long, last: WorkoutSetEntity?) = launch { repository.addSet(workoutExerciseId, last) }
    fun removeExercise(workoutExerciseId: Long) = launch { repository.removeExercise(workoutExerciseId) }

    fun addExercise(exercise: ExerciseEntity) {
        val workoutId = uiState.value.workout?.workout?.id ?: return
        launch { repository.addExercise(workoutId, exercise) }
    }

    fun finish() {
        val workoutId = uiState.value.workout?.workout?.id ?: return
        _finishResult.value = FinishResult.InProgress
        launch {
            val records = repository.finishWorkout(workoutId)
            _finishResult.value = if (records == null) FinishResult.Discarded else FinishResult.Saved(workoutId, records)
        }
    }

    fun discard() {
        val workoutId = uiState.value.workout?.workout?.id ?: return
        _finishResult.value = FinishResult.InProgress
        launch {
            repository.discardWorkout(workoutId)
            _finishResult.value = FinishResult.Discarded
        }
    }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }
}
