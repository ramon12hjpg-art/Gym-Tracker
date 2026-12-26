package com.ramon.gymtracker.ui.training

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ramon.gymtracker.AppContainer
import com.ramon.gymtracker.data.RestState
import com.ramon.gymtracker.data.catalog.CatalogExercise
import com.ramon.gymtracker.data.db.ExerciseEntity
import com.ramon.gymtracker.data.db.PersonalRecordEntity
import com.ramon.gymtracker.data.db.SetType
import com.ramon.gymtracker.data.db.WorkoutExerciseWithSets
import com.ramon.gymtracker.data.db.WorkoutSetEntity
import com.ramon.gymtracker.data.db.WorkoutWithExercises
import com.ramon.gymtracker.domain.WeightUnit
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class ActiveWorkoutUiState(
    val loaded: Boolean = false,
    val workout: WorkoutWithExercises? = null,
    val unit: WeightUnit = WeightUnit.KG,
    val restSeconds: Int = 0,
    /** Series de la última vez por id de ejercicio. */
    val lastTime: Map<Long, List<WorkoutSetEntity>> = emptyMap(),
    /** Ejercicios de la biblioteca por id (para catálogo, equipo e imágenes). */
    val library: Map<Long, ExerciseEntity> = emptyMap(),
    /** Editando un entrenamiento ya terminado (no hay descanso ni "Finalizar"). */
    val isEditing: Boolean = false,
    val keepScreenOn: Boolean = true,
    val restAlert: Boolean = true,
    val notificationsAsked: Boolean = true,
) {
    val exercises: List<WorkoutExerciseWithSets> get() = workout?.sortedExercises.orEmpty()
    val completedSetCount: Int get() = workout?.exercises?.sumOf { e -> e.sets.count { it.isCompleted } } ?: 0
}

/** Nuevo récord de peso al marcar una serie (1.20.0): se celebra una vez por ejercicio y entrenamiento. */
data class RecordEvent(val exerciseName: String, val weightKg: Double, val previousKg: Double)

sealed interface FinishResult {
    data class Saved(val workoutId: Long) : FinishResult
    data object Discarded : FinishResult
    /** Guardando: evita que la pantalla se cierre al desaparecer el entrenamiento en curso. */
    data object InProgress : FinishResult
}

@OptIn(ExperimentalCoroutinesApi::class)
class ActiveWorkoutViewModel(
    private val container: AppContainer,
    /** Si no es null, se edita ese entrenamiento terminado en lugar del que está en curso. */
    private val editWorkoutId: Long? = null,
) : ViewModel() {
    val isEditing: Boolean get() = editWorkoutId != null

    private val workoutDao = container.database.workoutDao()
    private val repository = container.workoutRepository
    val catalog = container.catalog

    private val activeWorkout = editWorkoutId?.let { workoutDao.observeWorkout(it) } ?: workoutDao.observeActiveWorkout()

    private val exerciseIds = activeWorkout
        .map { w -> w?.exercises?.map { it.exercise.exerciseId }?.toSet().orEmpty() }
        .distinctUntilChanged()

    private val lastTime = exerciseIds
        // Al editar, "la última vez" sería este mismo entrenamiento: no se muestra.
        .mapLatest { ids -> if (isEditing) emptyMap() else ids.associateWith { workoutDao.getLastCompletedSets(it) } }
        .onStart { emit(emptyMap()) }

    private val library = exerciseIds
        .flatMapLatest { ids -> container.database.exerciseDao().observeByIds(ids.toList()) }
        .map { list -> list.associateBy { it.id } }
        .onStart { emit(emptyMap()) }

    val uiState: StateFlow<ActiveWorkoutUiState> = combine(
        activeWorkout, container.settingsRepository.settings, lastTime, library,
    ) { workout, settings, last, lib ->
        ActiveWorkoutUiState(
            loaded = true, workout = workout, unit = settings.weightUnit, restSeconds = settings.restSeconds,
            lastTime = last, library = lib, isEditing = isEditing,
            keepScreenOn = settings.keepScreenOn, restAlert = settings.restAlert,
            notificationsAsked = settings.notificationsAsked,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ActiveWorkoutUiState())

    val allExercises: StateFlow<List<ExerciseEntity>> = container.database.exerciseDao().observeActive()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val rest: StateFlow<RestState?> = container.restTimer.state

    private val _finishResult = MutableStateFlow<FinishResult?>(null)
    val finishResult: StateFlow<FinishResult?> = _finishResult.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun messageShown() { _message.value = null }

    fun catalogFor(item: WorkoutExerciseWithSets): CatalogExercise? =
        catalog.get(uiState.value.library[item.exercise.exerciseId]?.catalogKey)

    fun updateWeight(setId: Long, kg: Double) = launch { repository.updateSetWeight(setId, kg) }

    fun reorderExercises(workoutExerciseIds: List<Long>) = launch { repository.reorderExercises(workoutExerciseIds) }

    /** Peso vacío de la calculadora de discos, guardado en el ejercicio para la próxima vez. */
    fun setBaseWeight(exerciseId: Long, kg: Double) = launch { container.database.exerciseDao().updateBaseWeight(exerciseId, kg) }

    /** Nota fija del ejercicio (visible cada vez que se hace). */
    fun setExerciseNote(exerciseId: Long, note: String) = launch { container.database.exerciseDao().updateNote(exerciseId, note.trim()) }
    fun updateReps(setId: Long, reps: Int) = launch { repository.updateSetReps(setId, reps) }
    fun deleteSet(setId: Long) = launch { repository.deleteSet(setId) }
    fun addSet(workoutExerciseId: Long, last: WorkoutSetEntity?) = launch { repository.addSet(workoutExerciseId, last, completed = isEditing) }
    fun setType(setId: Long, type: SetType) = launch { repository.setSetType(setId, type) }
    fun copyToSet(setId: Long, from: WorkoutSetEntity) = launch { repository.copyToSet(setId, from.weightKg, from.reps) }
    fun addSegment(setId: Long) = launch { repository.addSegment(setId) }
    fun updateSegmentWeight(id: Long, kg: Double) = launch { repository.updateSegmentWeight(id, kg) }
    fun updateSegmentReps(id: Long, reps: Int) = launch { repository.updateSegmentReps(id, reps) }
    fun deleteSegment(id: Long) = launch { repository.deleteSegment(id) }
    fun removeExercise(workoutExerciseId: Long) = launch { repository.removeExercise(workoutExerciseId) }
    fun unlinkSuperset(workoutExerciseId: Long) = launch { repository.unlinkSuperset(workoutExerciseId) }

    private val _record = MutableStateFlow<RecordEvent?>(null)
    val record: StateFlow<RecordEvent?> = _record.asStateFlow()
    private val celebrated = mutableSetOf<Long>()

    fun recordShown() { _record.value = null }

    /** Marca o desmarca una serie. Al marcarla arranca el descanso configurado. */
    fun setCompleted(setId: Long, completed: Boolean, startRest: Boolean = true) = launch {
        repository.updateSetCompleted(setId, completed)
        if (completed && startRest && !isEditing) container.restTimer.start(uiState.value.restSeconds)
        if (completed && !isEditing) checkRecord(setId)
    }

    /** Compara la serie con el mejor peso de entrenamientos anteriores del mismo ejercicio. */
    private suspend fun checkRecord(setId: Long) {
        val workout = uiState.value.workout ?: return
        val item = workout.exercises.firstOrNull { e -> e.sets.any { it.id == setId } } ?: return
        val set = item.sets.first { it.id == setId }
        if (set.type == SetType.WARMUP || set.type == SetType.APPROACH || set.weightKg <= 0.0 || set.reps <= 0) return
        val exerciseId = item.exercise.exerciseId
        if (exerciseId in celebrated) return
        val best = workoutDao.bestWeightBefore(exerciseId, workout.workout.startedAt) ?: return
        if (set.weightKg > best + 1e-6) {
            celebrated += exerciseId
            _record.value = RecordEvent(item.exercise.exerciseName, set.weightKg, best)
        }
    }

    fun adjustRest(delta: Int) = container.restTimer.adjust(delta)
    fun stopRest() = container.restTimer.stop()

    fun linkSuperset(workoutExerciseIds: List<Long>) {
        val workoutId = uiState.value.workout?.workout?.id ?: return
        launch { repository.linkSuperset(workoutId, workoutExerciseIds) }
    }

    fun addExercise(exercise: ExerciseEntity) {
        val workoutId = uiState.value.workout?.workout?.id ?: return
        launch { repository.addExercise(workoutId, exercise) }
    }

    /** Guarda la serie como récord personal (acción manual del usuario). */
    fun saveAsRecord(item: WorkoutExerciseWithSets, set: WorkoutSetEntity) = launch {
        container.database.personalRecordDao().insert(
            PersonalRecordEntity(
                exerciseId = item.exercise.exerciseId,
                exerciseName = item.exercise.exerciseName,
                weightKg = set.weightKg,
                reps = set.reps,
                date = LocalDate.now().toEpochDay(),
            )
        )
        _message.value = "Guardado en Récords personales"
    }

    fun finish() {
        val workoutId = uiState.value.workout?.workout?.id ?: return
        _finishResult.value = FinishResult.InProgress
        launch {
            container.restTimer.stop()
            val saved = repository.finishWorkout(workoutId)
            _finishResult.value = if (saved == null) FinishResult.Discarded else FinishResult.Saved(saved)
        }
    }

    fun discard() {
        val workoutId = uiState.value.workout?.workout?.id ?: return
        _finishResult.value = FinishResult.InProgress
        launch {
            container.restTimer.stop()
            repository.discardWorkout(workoutId)
            _finishResult.value = FinishResult.Discarded
        }
    }

    fun markNotificationsAsked() = launch { container.settingsRepository.setNotificationsAsked() }

    /** Terminar de editar: limpia lo no marcado. [onDone] recibe cuántas series hechas quedaron. */
    fun finishEditing(onDone: (Int) -> Unit) {
        val id = editWorkoutId ?: return
        viewModelScope.launch { onDone(repository.tidyFinishedWorkout(id)) }
    }

    fun deleteEditedWorkout(onDone: () -> Unit) {
        val id = editWorkoutId ?: return
        viewModelScope.launch { repository.deleteFinishedWorkout(id); onDone() }
    }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }
}
