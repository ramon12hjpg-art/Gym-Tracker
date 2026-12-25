package com.ramon.gymtracker.data

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.ramon.gymtracker.GymTrackerApp
import com.ramon.gymtracker.R
import com.ramon.gymtracker.domain.ReminderSchedule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Recordatorio del día de entrenamiento: una alarma diaria (con 10 minutos de margen, sin permisos especiales) que
 * al sonar revisa si hoy hay rutina y si todavía no entrenaste; solo entonces avisa.
 */
object TrainingReminder {
    private const val CHANNEL_ID = "training_reminder"
    private const val NOTIFICATION_ID = 43
    private const val REQUEST_CODE = 43
    private const val WINDOW_MILLIS = 10 * 60 * 1000L

    /** Programa o cancela la alarma cada vez que cambia el ajuste (y al abrir la app). */
    fun start(context: Context, settings: SettingsRepository, scope: CoroutineScope) {
        scope.launch {
            settings.settings
                .map { it.reminderEnabled to it.reminderMinutes }
                .distinctUntilChanged()
                .collect { (enabled, minutes) -> if (enabled) schedule(context, minutes) else cancel(context) }
        }
    }

    fun schedule(context: Context, minutesOfDay: Int) {
        val zone = ZoneId.systemDefault()
        val next = ReminderSchedule.next(LocalDateTime.now(zone), minutesOfDay)
        val alarms = context.getSystemService(AlarmManager::class.java)
        // Ventana de 10 minutos: no requiere el permiso de alarmas exactas y no se atrasa hasta una
        // hora como setAndAllowWhileIdle. Con el teléfono en reposo profundo puede esperar un poco más.
        alarms.setWindow(AlarmManager.RTC_WAKEUP, next.atZone(zone).toInstant().toEpochMilli(), WINDOW_MILLIS, pendingIntent(context))
    }

    fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(pendingIntent(context))
    }

    private fun pendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, REQUEST_CODE,
        Intent(context, TrainingReminderReceiver::class.java).setAction(ACTION_FIRE),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    const val ACTION_FIRE = "com.ramon.gymtracker.REMINDER"

    /** Al sonar: avisa si hoy toca entrenar y aún no hay entrenamiento; luego programa el siguiente. */
    internal suspend fun fire(context: Context) {
        val container = (context.applicationContext as GymTrackerApp).container
        val settings = container.settingsRepository.current()
        if (!settings.reminderEnabled) return
        try {
            val today = LocalDate.now()
            val plan = container.database.routineDao().observeWeekPlan().first()
                .first { it.dayOfWeek == today.dayOfWeek.value }
            val startOfDay = today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val trainedToday = container.database.workoutDao().countWorkoutsSince(startOfDay) > 0
            if (!plan.isRestDay && !trainedToday && RestNotifier.canNotify(context)) {
                notify(context, plan.groups.joinToString(" · ") { it.displayName })
            }
        } finally {
            schedule(context, settings.reminderMinutes)
        }
    }

    private fun notify(context: Context, groups: String) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Recordatorio de entrenamiento", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Aviso los días que tienen rutina"
            }
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_rest)
            .setContentTitle("Hoy toca entrenar")
            .setContentText(groups)
            .setContentIntent(RestNotifier.openAppIntent(context))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }
}

/** Recibe la alarma del recordatorio y la vuelve a programar tras reiniciar o actualizar la app. */
class TrainingReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    TrainingReminder.ACTION_FIRE -> TrainingReminder.fire(context)
                    else -> {
                        // Reinicio del teléfono o actualización: las alarmas se pierden, se programan de nuevo.
                        val settings = (context.applicationContext as GymTrackerApp).container.settingsRepository.current()
                        if (settings.reminderEnabled) TrainingReminder.schedule(context, settings.reminderMinutes)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }
}
