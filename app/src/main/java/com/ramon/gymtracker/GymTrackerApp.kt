package com.ramon.gymtracker

import com.ramon.gymtracker.data.TrainingReminder
import com.ramon.gymtracker.data.RestNotifier
import kotlinx.coroutines.flow.MutableStateFlow
import android.app.Application
import android.content.Context
import com.ramon.gymtracker.data.AccountRepository
import com.ramon.gymtracker.data.BackupManager
import com.ramon.gymtracker.data.PhotoStorage
import com.ramon.gymtracker.data.RestTimer
import com.ramon.gymtracker.data.SettingsRepository
import com.ramon.gymtracker.data.WorkoutRepository
import com.ramon.gymtracker.data.catalog.Anatomy
import com.ramon.gymtracker.data.catalog.ExerciseCatalog
import com.ramon.gymtracker.data.db.GymDatabase
import com.ramon.gymtracker.data.model.ExerciseLibrary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Contenedor manual de dependencias: una sola instancia de cada cosa para toda la app. */
class AppContainer(context: Context) {
    val database: GymDatabase = GymDatabase.create(context)
    val settingsRepository = SettingsRepository(context)
    /** Cuenta opcional en el servidor propio (etapa 3a). */
    val accountRepository = AccountRepository(context)
    val workoutRepository = WorkoutRepository(database)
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
    }

    private suspend fun seedExerciseLibraryIfEmpty() {
        val dao = container.database.exerciseDao()
        if (dao.count() == 0) dao.insertAll(ExerciseLibrary.defaultExercises())
    }
}
