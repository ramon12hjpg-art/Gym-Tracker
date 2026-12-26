package com.ramon.gymtracker.ui.navigation

import com.ramon.gymtracker.ui.progress.ExerciseProgressScreen
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import com.ramon.gymtracker.ui.appContainer
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.navigation.NavBackStackEntry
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
import com.ramon.gymtracker.ui.social.ChallengeDetailScreen
import com.ramon.gymtracker.ui.social.CompareRanksScreen
import com.ramon.gymtracker.ui.social.ChallengesScreen
import com.ramon.gymtracker.ui.social.FeedScreen
import com.ramon.gymtracker.ui.social.NoticesScreen
import com.ramon.gymtracker.ui.social.PostDetailScreen
import com.ramon.gymtracker.ui.social.ProfileScreen
import com.ramon.gymtracker.ui.social.RecommendScreen
import com.ramon.gymtracker.ui.social.RoutineDetailScreen
import com.ramon.gymtracker.ui.social.SearchUsersScreen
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
    fun isOn(routes: List<kotlin.reflect.KClass<*>>) =
        currentDestination?.hierarchy?.any { d -> routes.any { d.hasRoute(it) } } == true
    val showBottomBar = topLevelDestinations.any { isOn(it.routes) }
    val settings by appContainer().settingsRepository.settings.collectAsState(initial = null)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    topLevelDestinations.forEach { dest ->
                        val selected = isOn(dest.routes)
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
                // Entre pestañas principales, fundido; al entrar a un detalle se desliza desde la derecha
                // y al volver regresa (1.19.0).
                enterTransition = {
                    if (initialState.isTopLevel() && targetState.isTopLevel()) fadeIn(tween(180))
                    else slideInHorizontally(tween(260)) { it / 5 } + fadeIn(tween(260))
                },
                exitTransition = {
                    if (initialState.isTopLevel() && targetState.isTopLevel()) fadeOut(tween(140))
                    else slideOutHorizontally(tween(260)) { -it / 10 } + fadeOut(tween(200))
                },
                popEnterTransition = {
                    if (initialState.isTopLevel() && targetState.isTopLevel()) fadeIn(tween(180))
                    else slideInHorizontally(tween(260)) { -it / 10 } + fadeIn(tween(260))
                },
                popExitTransition = {
                    if (initialState.isTopLevel() && targetState.isTopLevel()) fadeOut(tween(140))
                    else slideOutHorizontally(tween(220)) { it / 5 } + fadeOut(tween(180))
                },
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
                    androidx.compose.foundation.layout.Column {
                        TrainingTabs(TrainingRoute, navController)
                        androidx.compose.foundation.layout.Box(Modifier.weight(1f)) {
                            TrainingScreen(
                                onOpenDay = { navController.navigate(DayDetailRoute(it)) },
                                onEditRoutine = { navController.navigate(RoutineEditRoute) },
                                onOpenActiveWorkout = { navController.navigate(ActiveWorkoutRoute) },
                            )
                        }
                    }
                }
                composable<HistoryRoute> {
                    androidx.compose.foundation.layout.Column {
                        TrainingTabs(HistoryRoute, navController)
                        androidx.compose.foundation.layout.Box(Modifier.weight(1f)) {
                            HistoryScreen(
                                onOpenWorkout = { navController.navigate(WorkoutDetailRoute(it)) },
                                onOpenRecords = { navController.navigate(RecordsRoute) },
                            )
                        }
                    }
                }
                composable<ProgressRoute> {
                    androidx.compose.foundation.layout.Column {
                        TrainingTabs(ProgressRoute, navController)
                        androidx.compose.foundation.layout.Box(Modifier.weight(1f)) {
                            ProgressScreen(
                                onOpenPhoto = { navController.navigate(PhotoViewerRoute(it)) },
                                onComparePhotos = { first, second -> navController.navigate(PhotoCompareRoute(first, second)) },
                                onTakePhoto = { navController.navigate(PhotoCameraRoute) },
                                onOpenExercise = { navController.navigate(ExerciseProgressRoute(it)) },
                            )
                        }
                    }
                }
                composable<FeedRoute> {
                    FeedScreen(
                        onOpenRoutine = { navController.navigate(RoutineDetailRoute(remoteId = it)) },
                        onOpenUser = { navController.navigate(UserProfileRoute(it)) },
                        onSearch = { navController.navigate(SearchUsersRoute) },
                        onLogin = { navController.navigate(AccountRoute()) },
                        onRecommend = { navController.navigate(RecommendRoute) },
                        onOpenPost = { navController.navigate(PostDetailRoute(it)) },
                        onNotices = { navController.navigate(NoticesRoute) },
                        onChallenges = { navController.navigate(ChallengesRoute) },
                    )
                }
                composable<PostDetailRoute> { entry ->
                    PostDetailScreen(
                        postId = entry.toRoute<PostDetailRoute>().postId,
                        onBack = navController::popBackStack,
                        onOpenUser = { navController.navigate(UserProfileRoute(it)) },
                    )
                }
                composable<NoticesRoute> {
                    NoticesScreen(
                        onBack = navController::popBackStack,
                        onOpenUser = { navController.navigate(UserProfileRoute(it)) },
                        onOpenPost = { navController.navigate(PostDetailRoute(it)) },
                    )
                }
                composable<ChallengesRoute> {
                    ChallengesScreen(
                        onBack = navController::popBackStack,
                        onOpenChallenge = { navController.navigate(ChallengeDetailRoute(it)) },
                    )
                }
                composable<ChallengeDetailRoute> { entry ->
                    ChallengeDetailScreen(
                        challengeId = entry.toRoute<ChallengeDetailRoute>().challengeId,
                        onBack = navController::popBackStack,
                        onOpenUser = { navController.navigate(UserProfileRoute(it)) },
                    )
                }
                composable<ProfileRoute> {
                    ProfileScreen(
                        userId = null,
                        onBack = null,
                        onOpenRoutine = { navController.navigate(RoutineDetailRoute(remoteId = it)) },
                        onOpenUser = { navController.navigate(UserProfileRoute(it)) },
                        onSettings = { navController.navigate(SettingsRoute) },
                        onSearch = { navController.navigate(SearchUsersRoute) },
                        onLogin = { navController.navigate(AccountRoute()) },
                        onAccount = { navController.navigate(AccountRoute()) },
                        onRecommend = { navController.navigate(RecommendRoute) },
                        onOpenPost = { navController.navigate(PostDetailRoute(it)) },
                        onOpenRanks = {
                            com.ramon.gymtracker.ui.progress.ProgressTabRequest.request(com.ramon.gymtracker.ui.progress.ProgressTabRequest.RANKS)
                            navController.navigateToTopLevel(ProgressRoute)
                        },
                    )
                }
                composable<UserProfileRoute> { entry ->
                    ProfileScreen(
                        userId = entry.toRoute<UserProfileRoute>().userId,
                        onBack = navController::popBackStack,
                        onOpenRoutine = { navController.navigate(RoutineDetailRoute(remoteId = it)) },
                        onOpenUser = { navController.navigate(UserProfileRoute(it)) },
                        onSettings = {},
                        onSearch = {},
                        onLogin = { navController.navigate(AccountRoute()) },
                        onAccount = {},
                        onRecommend = {},
                        onOpenPost = { navController.navigate(PostDetailRoute(it)) },
                        onCompareRanks = { navController.navigate(CompareRanksRoute(it)) },
                    )
                }
                composable<CompareRanksRoute> { entry ->
                    CompareRanksScreen(userId = entry.toRoute<CompareRanksRoute>().userId, onBack = navController::popBackStack)
                }
                composable<RoutineDetailRoute> { entry ->
                    val route = entry.toRoute<RoutineDetailRoute>()
                    RoutineDetailScreen(
                        remoteId = route.remoteId,
                        baseId = route.baseId,
                        onBack = navController::popBackStack,
                        onOpenUser = { navController.navigate(UserProfileRoute(it)) },
                    )
                }
                composable<SearchUsersRoute> {
                    SearchUsersScreen(
                        onBack = navController::popBackStack,
                        onOpenUser = { navController.navigate(UserProfileRoute(it)) },
                    )
                }
                composable<RecommendRoute> {
                    RecommendScreen(
                        onBack = navController::popBackStack,
                        onOpenBase = { navController.navigate(RoutineDetailRoute(baseId = it)) },
                        onOpenRoutine = { navController.navigate(RoutineDetailRoute(remoteId = it)) },
                    )
                }
                composable<SettingsRoute> {
                    SettingsScreen(
                        onBack = navController::popBackStack,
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
                        onLogin = { navController.navigate(AccountRoute()) },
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
                    AccountScreen(
                        onBack = navController::popBackStack,
                        startGoogle = entry.toRoute<AccountRoute>().startGoogle,
                        // Al iniciar sesión por primera vez se ofrecen rutinas según objetivo y nivel.
                        onLoggedIn = {
                            if (settings?.trainingProfile == null) {
                                navController.navigate(RecommendRoute) { popUpTo<AccountRoute> { inclusive = true } }
                            }
                        },
                    )
                }
            }
        }
    }
}

/** Pestañas Entrenar / Historial / Progreso arriba de cada una de esas pantallas. */
@Composable
private fun TrainingTabs(current: Any, navController: NavHostController) {
    androidx.compose.material3.PrimaryTabRow(
        selectedTabIndex = trainingTabs.indexOfFirst { it.first == current },
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        trainingTabs.forEach { (route, label) ->
            androidx.compose.material3.Tab(
                selected = route == current,
                onClick = { if (route != current) navController.navigateToTopLevel(route) },
                text = { Text(label) },
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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

/** Pantallas que tienen pestaña propia (inferior o de Entreno): entre ellas no hay deslizamiento. */
private fun NavBackStackEntry.isTopLevel(): Boolean =
    topLevelDestinations.any { t -> t.routes.any { destination.hasRoute(it) } }
