package com.ramon.gymtracker

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.lifecycleScope
import com.ramon.gymtracker.data.readRoutineText
import kotlinx.coroutines.launch
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.withResumed
import com.ramon.gymtracker.ui.lock.AppLock
import com.ramon.gymtracker.ui.lock.LockScreen
import com.ramon.gymtracker.ui.navigation.GymTrackerNavHost
import com.ramon.gymtracker.ui.theme.GymTrackerTheme

class MainActivity : ComponentActivity() {

    /** true cuando ya se desbloqueó en esta sesión. Sobrevive a rotaciones, no a cerrar la app. */
    private var unlocked by mutableStateOf(false)
    private var lockMessage by mutableStateOf<String?>(null)
    private var authInProgress = false
    private var stoppedAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        unlocked = savedInstanceState?.getBoolean(KEY_UNLOCKED) ?: false
        stoppedAt = savedInstanceState?.getLong(KEY_STOPPED_AT) ?: 0L
        // Tema siempre oscuro: barras del sistema con iconos claros.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        val settingsRepository = (application as GymTrackerApp).container.settingsRepository
        if (savedInstanceState == null) receiveRoutine(intent)
        setContent {
            GymTrackerTheme {
                val settings by settingsRepository.settings.collectAsStateWithLifecycle(initialValue = null)
                val lockEnabled = settings?.appLockEnabled
                LaunchedEffect(lockEnabled) {
                    // Con el bloqueo activo, la vista de apps recientes no muestra el contenido.
                    if (lockEnabled != null) setRecentsScreenshotEnabled(!lockEnabled)
                }
                LaunchedEffect(lockEnabled) {
                    // Sin bloqueo se considera desbloqueada; así activarlo no bloquea en ese momento.
                    if (lockEnabled == false) unlocked = true
                }
                val locked = lockEnabled == true && !unlocked
                LaunchedEffect(locked) {
                    // Una sola vez por bloqueo; si se cancela, queda el botón "Desbloquear".
                    if (locked) lifecycle.withResumed { requestUnlock() }
                }
                Box(Modifier.fillMaxSize()) {
                    // La app sigue debajo para no perder la pantalla en la que estabas.
                    if (lockEnabled != null) GymTrackerNavHost()
                    when {
                        lockEnabled == null -> Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
                        locked -> LockScreen(lockMessage, onUnlock = ::requestUnlock, onBack = { moveTaskToBack(true) })
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receiveRoutine(intent)
    }

    /** Rutina abierta o compartida desde otra app: se lee ya (el permiso del archivo es temporal). */
    private fun receiveRoutine(intent: Intent?) {
        val uri = when (intent?.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            else -> null
        } ?: return
        val container = (application as GymTrackerApp).container
        lifecycleScope.launch {
            container.pendingRoutine.value = readRoutineText(this@MainActivity, uri)
                ?: "" // vacío: la pantalla avisa que no es una rutina válida
        }
    }

    private fun requestUnlock() {
        if (authInProgress || unlocked) return
        authInProgress = true
        AppLock.authenticate(
            this,
            title = "Desbloquear Gym Tracker",
            onSuccess = {
                authInProgress = false
                lockMessage = null
                unlocked = true
            },
            onError = {
                authInProgress = false
                lockMessage = it
            },
        )
    }

    override fun onStart() {
        super.onStart()
        (application as GymTrackerApp).container.restNotifier.appVisible = true
        if (stoppedAt != 0L && SystemClock.elapsedRealtime() - stoppedAt > LOCK_AFTER_MS) unlocked = false
        stoppedAt = 0L
    }

    override fun onStop() {
        super.onStop()
        (application as GymTrackerApp).container.restNotifier.appVisible = false
        if (!isChangingConfigurations) stoppedAt = SystemClock.elapsedRealtime()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_UNLOCKED, unlocked)
        outState.putLong(KEY_STOPPED_AT, stoppedAt)
    }

    private companion object {
        /** Tiempo fuera de la app antes de volver a pedir desbloqueo (elegir una foto no la bloquea). */
        const val LOCK_AFTER_MS = 60_000L
        const val KEY_UNLOCKED = "unlocked"
        const val KEY_STOPPED_AT = "stopped_at"
    }
}
