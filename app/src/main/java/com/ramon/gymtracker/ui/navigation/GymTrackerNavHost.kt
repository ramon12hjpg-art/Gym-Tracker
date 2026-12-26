package com.ramon.gymtracker.ui.navigation

import com.ramon.gymtracker.ui.progress.ExerciseProgressScreen
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import com.ramon.gymtracker.ui.appContainer
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.ramon.gymtracker.ui.dashboard.DashboardScreen
import com.ramon.gymtracker.ui.history.RecordsScreen
import com.ramon.gymtracker.ui.history.HistoryScreen
import com.ramon.gymtracker.ui.history.WorkoutDetailScreen
import com.ramon.gymtracker.ui.progress.PhotoCameraScreen
import com.ramon.gymtracker.ui.progress.PhotoCompareScreen
import com.ramon.gymtracker.ui.progress.PhotoViewerScreen
import com.ramon.gymtracker.ui.progress.ProgressScreen
import com.ramon.gymtracker.ui.settings.AccountScreen
import com.ramon.gymtracker.ui.settings.CustomExercisesScreen
import com.ramon.gymtracker.ui.settings.SettingsScreen
import com.ramon.gymtracker.ui.training.ActiveWorkoutScreen
import com.ramon.gymtracker.ui.training.DayDetailScreen
import com.ramon.gymtracker.ui.training.ExercisePickerScreen
import com.ramon.gymtracker.ui.training.ExerciseSessionScreen
import com.ramon.gymtracker.ui.training.RoutineEditScreen
import com.ramon.gymtracker.ui.training.TrainingScreen

@Composable
fun GymTrackerNavHost(navController: NavHostController = rememberNavController()) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val pendingRoutine by appContainer().pendingRoutine.collectAsState()
    LaunchedEffect(pendingRoutine != null) {
        // Abre "Editar rutina", que muestra la confirmación de importar.
        if (pendingRoutine != null && currentDestination?.hasRoute(RoutineEditRoute::class) != true) {
            navController.navigate(RoutineEditRoute) { launchSingleTop = true }
        }
    }
    val showBottomBar = topLevelDestinations.any { dest ->
        currentDestination?.hierarchy?.any { it.hasRoute(dest.route::class) } == true
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    topLevelDestinations.forEach { dest ->
                        val selected = currentDestination?.hierarchy?.any { it.hasRoute(dest.route::class) } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navController.navigateToTopLevel(dest.route) },
                            icon = { Icon(dest.icon, contentDescription = null) },
                            label = { Text(dest.label) },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(Modifier.padding(innerPadding).consumeWindowInsets(innerPadding)) {
            NavHost(
                navController = navController,
                startDestination = DashboardRoute,
                enterTransition = { fadeIn() },
                exitTransition = { fadeOut() },
            ) {
                composable<DashboardRoute> {
                    DashboardScreen(
                        onOpenActiveWorkout = { navController.navigate(ActiveWorkoutRoute) },
                        onOpenWorkout = { navController.navigate(WorkoutDetailRoute(it)) },
                        onEditRoutine = { navController.navigate(RoutineEditRoute) },
                        onOpenAccount = { google -> navController.navigate(AccountRoute(startGoogle = google)) },
                    )
                }
                composable<TrainingRoute> {
                    TrainingScreen(
                        onOpenDay = { navController.navigate(DayDetailRoute(it)) },
                        onEditRoutine = { navController.navigate(RoutineEditRoute) },
                        onOpenActiveWorkout = { navController.navigate(ActiveWorkoutRoute) },
                    )
                }
                composable<HistoryRoute> {
                    HistoryScreen(
                        onOpenWorkout = { navController.navigate(WorkoutDetailRoute(it)) },
                        onOpenRecords = { navController.navigate(RecordsRoute) },
                    )
                }
                composable<ProgressRoute> {
                    ProgressScreen(
                        onOpenPhoto = { navController.navigate(PhotoViewerRoute(it)) },
                        onComparePhotos = { first, second -> navController.navigate(PhotoCompareRoute(first, second)) },
                        onTakePhoto = { navController.navigate(PhotoCameraRoute) },
                        onOpenExercise = { navController.navigate(ExerciseProgressRoute(it)) },
                    )
                }
                composable<SettingsRoute> {
                    SettingsScreen(
                        onEditRoutine = { navController.navigate(RoutineEditRoute) },
                        onManageCustomExercises = { navController.navigate(CustomExercisesRoute) },
                        onOpenAccount = { navController.navigate(AccountRoute()) },
                    )
                }
                composable<RoutineEditRoute> {
                    RoutineEditScreen(onBack = navController::popBackStack)
                }
                composable<DayDetailRoute> {
                    DayDetailScreen(
                        onBack = navController::popBackStack,
                        onEditGroupExercises = { day, group -> navController.navigate(ExercisePickerRoute(day, group.name)) },
                        onEditRoutine = { navController.navigate(RoutineEditRoute) },
                        onWorkoutStarted = { navController.navigate(ActiveWorkoutRoute) },
                    )
                }
                composable<ExercisePickerRoute> {
                    ExercisePickerScreen(onBack = navController::popBackStack)
                }
                composable<ActiveWorkoutRoute> {
                    ActiveWorkoutScreen(
                        onBack = navController::popBackStack,
                        onOpenExercise = { navController.navigate(ExerciseSessionRoute(it)) },
                        onFinished = { workoutId ->
                            navController.navigate(WorkoutDetailRoute(workoutId)) {
                                popUpTo(ActiveWorkoutRoute) { inclusive = true }
                            }
                        },
                    )
                }
                composable<ExerciseSessionRoute> { entry ->
                    val route = entry.toRoute<ExerciseSessionRoute>()
                    ExerciseSessionScreen(
                        startId = route.workoutExerciseId,
                        onBack = navController::popBackStack,
                        editWorkoutId = route.editWorkoutId,
                        onOpenProgress = { navController.navigate(ExerciseProgressRoute(it)) },
                    )
                }
                composable<EditWorkoutRoute> { entry ->
                    val workoutId = entry.toRoute<EditWorkoutRoute>().workoutId
                    ActiveWorkoutScreen(
                        onBack = navController::popBackStack,
                        onOpenExercise = { navController.navigate(ExerciseSessionRoute(it, editWorkoutId = workoutId)) },
                        onFinished = {},
                        editWorkoutId = workoutId,
                        // Borrado desde la edición: vuelve a donde estaba antes del detalle.
                        onDeleted = { navController.popBackStack<WorkoutDetailRoute>(inclusive = true) },
                    )
                }
                composable<ExerciseProgressRoute> {
                    ExerciseProgressScreen(
                        onBack = navController::popBackStack,
                        onOpenWorkout = { navController.navigate(WorkoutDetailRoute(it)) },
                    )
                }
                composable<WorkoutDetailRoute> {
                    WorkoutDetailScreen(
                        onBack = navController::popBackStack,
                        onEdit = { navController.navigate(EditWorkoutRoute(it)) },
                        onOpenProgress = { navController.navigate(ExerciseProgressRoute(it)) },
                    )
                }
                composable<RecordsRoute> {
                    RecordsScreen(onBack = navController::popBackStack)
                }
                composable<PhotoViewerRoute> {
                    PhotoViewerScreen(onBack = navController::popBackStack)
                }
                composable<PhotoCompareRoute> {
                    PhotoCompareScreen(onBack = navController::popBackStack)
                }
                composable<PhotoCameraRoute> {
                    PhotoCameraScreen(onBack = navController::popBackStack)
                }
                composable<CustomExercisesRoute> {
                    CustomExercisesScreen(onBack = navController::popBackStack)
                }
                composable<AccountRoute> { entry ->
                    AccountScreen(onBack = navController::popBackStack, startGoogle = entry.toRoute<AccountRoute>().startGoogle)
                }
            }
        }
    }
}

private fun NavHostController.navigateToTopLevel(route: Any) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
