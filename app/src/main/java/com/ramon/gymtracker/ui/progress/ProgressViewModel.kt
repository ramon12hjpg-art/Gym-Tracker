package com.ramon.gymtracker.ui.progress

import com.ramon.gymtracker.domain.ExerciseHistoryItem
import com.ramon.gymtracker.domain.ExerciseProgress
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ramon.gymtracker.data.PhotoStorage
import com.ramon.gymtracker.data.SettingsRepository
import com.ramon.gymtracker.data.db.BodyEntryEntity
import com.ramon.gymtracker.data.db.ExerciseEntity
import com.ramon.gymtracker.data.db.GoalEntity
import com.ramon.gymtracker.data.db.GoalType
import com.ramon.gymtracker.data.db.GymDatabase
import com.ramon.gymtracker.data.db.PhotoEntity
import com.ramon.gymtracker.domain.GoalCalculator
import com.ramon.gymtracker.domain.GoalWithProgress
import com.ramon.gymtracker.domain.WeightUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class ProgressUiState(
    val loaded: Boolean = false,
    val unit: WeightUnit = WeightUnit.KG,
    val bodyEntries: List<BodyEntryEntity> = emptyList(),
    val goals: List<GoalWithProgress> = emptyList(),
    val photos: List<PhotoEntity> = emptyList(),
    val exercises: List<ExerciseEntity> = emptyList(),
    val maxWeightByExercise: Map<Long, Double> = emptyMap(),
) {
    val latestWeightKg: Double? get() = bodyEntries.firstOrNull { it.weightKg != null }?.weightKg
    val latestHeightCm: Double? get() = bodyEntries.firstOrNull { it.heightCm != null }?.heightCm
}

class ProgressViewModel(
    private val db: GymDatabase,
    settingsRepository: SettingsRepository,
    private val photoStorage: PhotoStorage,
) : ViewModel() {

    private val maxWeights = db.workoutDao().observeCompletedSets().map { rows ->
        rows.groupBy { it.exerciseId }.mapValues { (_, sets) -> sets.maxOf { it.weightKg } }
    }

    /** Ejercicios con historial para la pestaña Ejercicios. */
    val exerciseHistory: StateFlow<List<ExerciseHistoryItem>> = db.workoutDao().observeCompletedSets()
        .map { ExerciseProgress.history(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val bodyAndGoals = combine(db.bodyDao().observeAll(), db.goalDao().observeAll(), maxWeights) { body, goals, max ->
        Triple(body, goals, max)
    }

    val uiState: StateFlow<ProgressUiState> = combine(
        bodyAndGoals,
        db.photoDao().observeAll(),
        db.exerciseDao().observeActive(),
        settingsRepository.settings,
    ) { (body, goals, max), photos, exercises, settings ->
        val latestWeight = body.firstOrNull { it.weightKg != null }?.weightKg
        ProgressUiState(
            loaded = true,
            unit = settings.weightUnit,
            bodyEntries = body,
            goals = goals.map { GoalCalculator.evaluate(it, latestWeight, max) },
            photos = photos,
            exercises = exercises,
            maxWeightByExercise = max,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProgressUiState())

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun messageShown() { _message.value = null }

    // ----- Cuerpo -----
    fun addBodyEntry(entry: BodyEntryEntity) = viewModelScope.launch { db.bodyDao().insert(entry) }
    fun deleteBodyEntry(entry: BodyEntryEntity) = viewModelScope.launch { db.bodyDao().delete(entry) }

    // ----- Objetivos -----
    fun addBodyWeightGoal(targetKg: Double) {
        val start = uiState.value.latestWeightKg ?: return
        insertGoal(GoalEntity(type = GoalType.BODY_WEIGHT, title = "Peso corporal", startValue = start, targetValue = targetKg, createdAt = now()))
    }

    fun addExerciseGoal(exercise: ExerciseEntity, targetKg: Double) {
        val start = uiState.value.maxWeightByExercise[exercise.id] ?: 0.0
        insertGoal(
            GoalEntity(
                type = GoalType.EXERCISE, title = exercise.name, exerciseId = exercise.id,
                startValue = start, targetValue = targetKg, createdAt = now(),
            )
        )
    }

    fun addCustomGoal(title: String, start: Double, target: Double, unitLabel: String) {
        insertGoal(
            GoalEntity(
                type = GoalType.CUSTOM, title = title, startValue = start, targetValue = target,
                manualCurrent = start, customUnit = unitLabel.ifBlank { null }, createdAt = now(),
            )
        )
    }

    fun updateCustomGoalProgress(goal: GoalEntity, current: Double) =
        viewModelScope.launch { db.goalDao().update(goal.copy(manualCurrent = current)) }

    fun deleteGoal(goal: GoalEntity) = viewModelScope.launch { db.goalDao().delete(goal) }

    private fun insertGoal(goal: GoalEntity) = viewModelScope.launch { db.goalDao().insert(goal) }

    // ----- Fotos -----
    /**
     * Guarda las fotos elegidas en la galería, una por una (cada una queda guardada aunque otra
     * falle). La fecha es la de la foto (EXIF) o, si no la trae, la de hoy.
     */
    fun importPhotos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            var saved = 0
            uris.forEach { uri ->
                runCatching {
                    val day = photoStorage.takenEpochDay(uri) ?: LocalDate.now().toEpochDay()
                    val fileName = photoStorage.importFromUri(uri)
                    db.photoDao().insert(PhotoEntity(fileName = fileName, date = day))
                }.onSuccess { saved++ }
            }
            val failed = uris.size - saved
            _message.value = when {
                failed == 0 && saved == 1 -> null
                failed == 0 -> "$saved fotos guardadas"
                saved == 0 -> if (failed == 1) "No se pudo guardar la foto" else "No se pudieron guardar las fotos"
                else -> "$saved fotos guardadas; $failed no se pudieron guardar"
            }
        }
    }

    private fun now() = System.currentTimeMillis()
}
