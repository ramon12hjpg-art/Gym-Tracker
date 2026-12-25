package com.ramon.gymtracker.data

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.ramon.gymtracker.GymTrackerApp
import com.ramon.gymtracker.MainActivity
import com.ramon.gymtracker.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Avisos del descanso entre series:
 * - Mientras corre, una notificación con cuenta regresiva (servicio en primer plano), para verlo
 *   desde otra app o con la pantalla apagada.
 * - Al terminar, si estás fuera de la app, una notificación que vibra.
 * Dentro de la app sigue funcionando la barra de descanso con su vibración, como antes.
 * Se apaga desde Ajustes. Sin el permiso de notificaciones simplemente no se ven.
 */
class RestNotifier(
    private val context: Context,
    private val restTimer: RestTimer,
    private val settings: SettingsRepository,
) {
    /** La app está en pantalla (lo actualiza MainActivity). */
    @Volatile var appVisible: Boolean = false

    fun start(scope: CoroutineScope) {
        createChannels()
        scope.launch {
            var previous: RestState? = null
            combine(restTimer.state, settings.settings.map { it.restAlert }.distinctUntilChanged()) { rest, enabled -> rest to enabled }
                .collect { (rest, enabled) ->
                    if (rest != null && enabled) {
                        startService(rest)
                    } else {
                        context.stopService(Intent(context, RestAlertService::class.java))
                        val ended = previous?.let { System.currentTimeMillis() >= it.endsAt - 1_500 } == true
                        if (rest == null && ended && enabled && !appVisible) notifyDone()
                    }
                    previous = rest
                }
        }
    }

    private fun startService(rest: RestState) {
        val intent = Intent(context, RestAlertService::class.java).putExtra(RestAlertService.EXTRA_ENDS_AT, rest.endsAt)
        // Si Android no deja iniciarlo (p. ej. desde segundo plano), la barra de la app sigue funcionando.
        runCatching { context.startForegroundService(intent) }
    }

    private fun notifyDone() {
        if (!canNotify(context)) return
        val notification = NotificationCompat.Builder(context, CHANNEL_DONE)
            .setSmallIcon(R.drawable.ic_stat_rest)
            .setContentTitle("Descanso terminado")
            .setContentText("Hora de la siguiente serie")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVibrate(VIBRATION)
            .setAutoCancel(true)
            .setTimeoutAfter(60_000)
            .setContentIntent(openAppIntent(context))
            .build()
        context.getSystemService(NotificationManager::class.java).notify(ID_DONE, notification)
    }

    private fun createChannels() {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_COUNTDOWN, "Descanso en curso", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Cuenta regresiva del descanso entre series"
                setShowBadge(false)
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_DONE, "Fin del descanso", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Aviso cuando termina el descanso y estás fuera de la app"
                enableVibration(true)
                vibrationPattern = VIBRATION
            }
        )
    }

    companion object {
        const val CHANNEL_COUNTDOWN = "rest_countdown"
        const val CHANNEL_DONE = "rest_done"
        const val ID_COUNTDOWN = 41
        const val ID_DONE = 42
        private val VIBRATION = longArrayOf(0, 300, 150, 300, 150, 300)

        fun canNotify(context: Context): Boolean =
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

        fun openAppIntent(context: Context): PendingIntent = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}

/**
 * Servicio en primer plano que dura lo que el descanso. Mantiene la cuenta regresiva visible y,
 * al llegar a cero, detiene el temporizador aunque la pantalla de la app no esté abierta.
 */
class RestAlertService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var wakeLock: PowerManager.WakeLock? = null
    private val finish = Runnable {
        (application as GymTrackerApp).container.restTimer.stop()
        stopSelf()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val endsAt = intent?.getLongExtra(EXTRA_ENDS_AT, 0L) ?: 0L
        val remaining = endsAt - System.currentTimeMillis()
        ServiceCompat.startForeground(
            this, RestNotifier.ID_COUNTDOWN, countdownNotification(endsAt),
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0,
        )
        handler.removeCallbacks(finish)
        if (remaining <= 0) {
            finish.run()
            return START_NOT_STICKY
        }
        // Sin esto, con la pantalla apagada el aviso podría llegar tarde.
        wakeLock?.takeIf { it.isHeld }?.release()
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "GymTracker:descanso")
            .apply { acquire(remaining + 10_000) }
        handler.postDelayed(finish, remaining)
        return START_NOT_STICKY
    }

    private fun countdownNotification(endsAt: Long): Notification =
        NotificationCompat.Builder(this, RestNotifier.CHANNEL_COUNTDOWN)
            .setSmallIcon(R.drawable.ic_stat_rest)
            .setContentTitle("Descanso")
            .setContentText("Toca para volver al entrenamiento")
            .setWhen(endsAt)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setContentIntent(RestNotifier.openAppIntent(this))
            .build()

    override fun onDestroy() {
        handler.removeCallbacks(finish)
        wakeLock?.takeIf { it.isHeld }?.release()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    companion object {
        const val EXTRA_ENDS_AT = "ends_at"
    }
}
