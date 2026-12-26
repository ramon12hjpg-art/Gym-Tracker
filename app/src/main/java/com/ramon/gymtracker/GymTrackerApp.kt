package com.ramon.gymtracker

import com.ramon.gymtracker.data.TrainingReminder
import com.ramon.gymtracker.data.RestNotifier
import kotlinx.coroutines.flow.MutableStateFlow
import android.app.Application
import android.content.Context
import com.ramon.gymtracker.data.AccountRepository
import com.ramon.gymtracker.data.BackupManager
import com.ramon.gymtracker.data.ChallengeRepository
import com.ramon.gymtracker.data.PhotoStorage
import com.ramon.gymtracker.data.RestTimer
import com.ramon.gymtracker.data.SettingsRepository
import com.ramon.gymtracker.data.WorkoutPostRepository
import com.ramon.gymtracker.data.WorkoutRepository
import com.ramon.gymtracker.data.catalog.Anatomy
import com.ramon.gymtracker.data.catalog.ExerciseCatalog
import com.ramon.gymtracker.data.db.GymDatabase
import com.ramon.gymtracker.data.model.ExerciseLibrary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import com.ramon.gymtracker.data.RankRepository
import com.ramon.gymtracker.data.RemoteImageCache
import com.ramon.gymtracker.data.SocialRepository
import com.ramon.gymtracker.domain.BaseRoutine
import com.ramon.gymtracker.domain.Recommendations
import kotlinx.coroutines.launch

/** Contenedor manual de dependencias: una sola instancia de cada cosa para toda la app. */
class AppContainer(context: Context) {
    val database: GymDatabase = GymDatabase.create(context)
    val settingsRepository = SettingsRepository(context)
    /** Cuenta opcional en el servidor propio (etapa 3a). */
    val accountRepository = AccountRepository(context)
    /** Perfiles, seguir y rutinas publicadas (etapa 4). */
    val socialRepository = SocialRepository(accountRepository)
    /** Fotos de perfil descargadas (cacheDir, no son datos del usuario). */
    val remoteImages = RemoteImageCache(context)
    /** Rutinas recomendadas incluidas en la app; se leen la primera vez que se piden. */
    val baseRoutines: List<BaseRoutine> by lazy {
        runCatching {
            context.assets.open("social/rutinas_base.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.map(Recommendations::parseBaseRoutines).getOrDefault(emptyList())
    }
    val workoutRepository = WorkoutRepository(database)
    /** Entrenamientos compartidos en el Feed y su cola de envío (etapa 4, parte 2). */
    val workoutPostRepository = WorkoutPostRepository(database, accountRepository, socialRepository)
    /** Retos por código y su avance (etapa 4, parte 3). */
    val challengeRepository = ChallengeRepository(database, accountRepository, socialRepository)
    /** Rangos por músculo (1.15.0). */
    val rankRepository = RankRepository(database, settingsRepository, accountRepository, socialRepository)
    val photoStorage = PhotoStorage(context)
    val catalog = ExerciseCatalog(context)
    val anatomy = Anatomy(context)
    val restTimer = RestTimer()
    val restNotifier = RestNotifier(context, restTimer, settingsRepository)
    val backupManager = BackupManager(context, database, settingsRepository, photoStorage, catalog)
    /** Texto de una rutina recibida de otra app, hasta que la pantalla de rutina la procese. */
    val pendingRoutine = MutableStateFlow<String?>(null)
}

class GymTrackerApp : Application() {

    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.restNotifier.start(appScope)
        TrainingReminder.start(this, container.settingsRepository, appScope)
        appScope.launch {
            seedExerciseLibraryIfEmpty()
            container.catalog.syncInto(container.database, container.settingsRepository)
        }
        // Lo que se compartió sin señal se envía al abrir la app.
        appScope.launch {
            runCatching { container.remoteImages.trim() }
            container.workoutPostRepository.sendPending()
            container.challengeRepository.syncMyProgress()
            container.rankRepository.syncShared()
        }
    }

    private suspend fun seedExerciseLibraryIfEmpty() {
        val dao = container.database.exerciseDao()
        if (dao.count() == 0) dao.insertAll(ExerciseLibrary.defaultExercises())
    }
}
