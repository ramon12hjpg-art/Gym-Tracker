package com.ramon.gymtracker.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.serialization.Serializable

// Secciones principales (barra inferior)
@Serializable object DashboardRoute
@Serializable object TrainingRoute
@Serializable object HistoryRoute
@Serializable object ProgressRoute
@Serializable object SettingsRoute

// Pantallas secundarias
@Serializable object RoutineEditRoute
@Serializable data class DayDetailRoute(val dayOfWeek: Int)
@Serializable data class ExercisePickerRoute(val dayOfWeek: Int, val muscleGroup: String)
@Serializable object ActiveWorkoutRoute
/** [editWorkoutId]: al editar un entrenamiento terminado; null = el que está en curso. */
@Serializable data class ExerciseSessionRoute(val workoutExerciseId: Long, val editWorkoutId: Long? = null)
@Serializable data class EditWorkoutRoute(val workoutId: Long)
@Serializable data class ExerciseProgressRoute(val exerciseId: Long)
@Serializable data class WorkoutDetailRoute(val workoutId: Long)
@Serializable object RecordsRoute
@Serializable data class PhotoViewerRoute(val photoId: Long)
@Serializable data class PhotoCompareRoute(val firstPhotoId: Long, val secondPhotoId: Long)
@Serializable object PhotoCameraRoute
@Serializable object CustomExercisesRoute
/** [startGoogle]: abre el selector de Google al entrar (desde la bienvenida). */
@Serializable data class AccountRoute(val startGoogle: Boolean = false)

data class TopLevelDestination(val route: Any, val label: String, val icon: ImageVector)

val topLevelDestinations = listOf(
    TopLevelDestination(DashboardRoute, "Inicio", Icons.Rounded.Home),
    TopLevelDestination(TrainingRoute, "Entrenar", Icons.Rounded.FitnessCenter),
    TopLevelDestination(HistoryRoute, "Historial", Icons.Rounded.History),
    TopLevelDestination(ProgressRoute, "Progreso", Icons.Rounded.Insights),
    TopLevelDestination(SettingsRoute, "Ajustes", Icons.Rounded.Settings),
)
