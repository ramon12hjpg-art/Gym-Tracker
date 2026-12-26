package com.ramon.gymtracker.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DynamicFeed
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.serialization.Serializable
import kotlin.reflect.KClass

// Secciones principales (barra inferior). Entreno agrupa Entrenar, Historial y Progreso.
@Serializable object DashboardRoute
@Serializable object TrainingRoute
@Serializable object HistoryRoute
@Serializable object ProgressRoute
@Serializable object FeedRoute
@Serializable object ProfileRoute

// Red social
@Serializable data class UserProfileRoute(val userId: String)
/** Una rutina publicada ([remoteId]) o una de las incluidas en la app ([baseId]). */
@Serializable data class RoutineDetailRoute(val remoteId: String? = null, val baseId: String? = null)
@Serializable object SearchUsersRoute
@Serializable object RecommendRoute
@Serializable data class PostDetailRoute(val postId: String)
@Serializable object NoticesRoute
@Serializable data class CompareRanksRoute(val userId: String)
@Serializable object ChallengesRoute
@Serializable data class ChallengeDetailRoute(val challengeId: String)

// Pantallas secundarias
@Serializable object SettingsRoute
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

/** [routes]: pantallas en las que esta pestaña se ve seleccionada (la primera es a la que lleva). */
data class TopLevelDestination(val route: Any, val label: String, val icon: ImageVector, val routes: List<KClass<*>>)

val topLevelDestinations = listOf(
    TopLevelDestination(DashboardRoute, "Inicio", Icons.Rounded.Home, listOf(DashboardRoute::class)),
    TopLevelDestination(
        TrainingRoute, "Entreno", Icons.Rounded.FitnessCenter,
        listOf(TrainingRoute::class, HistoryRoute::class, ProgressRoute::class),
    ),
    TopLevelDestination(FeedRoute, "Feed", Icons.Rounded.DynamicFeed, listOf(FeedRoute::class)),
    TopLevelDestination(ProfileRoute, "Perfil", Icons.Rounded.Person, listOf(ProfileRoute::class)),
)

/** Pestañas de arriba dentro de Entreno. */
val trainingTabs = listOf(TrainingRoute to "Entrenar", HistoryRoute to "Historial", ProgressRoute to "Progreso")
