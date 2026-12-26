package com.ramon.gymtracker.data

import com.ramon.gymtracker.domain.Sex
import com.ramon.gymtracker.domain.TrainingGoal
import com.ramon.gymtracker.domain.TrainingLevel
import com.ramon.gymtracker.domain.TrainingProfile
import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.ramon.gymtracker.domain.WeightUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")

data class UserSettings(
    /** null = todavía no se ha preguntado el nombre. */
    val userName: String? = null,
    val weightUnit: WeightUnit = WeightUnit.KG,
    /** Descanso entre series en segundos; 0 = temporizador apagado. */
    val restSeconds: Int = DEFAULT_REST_SECONDS,
    /** Última versión del catálogo de ejercicios ya sincronizada con la base. */
    val catalogVersion: Int = 0,
    /** Pedir huella/PIN al abrir la app. No va en el respaldo: depende de cada teléfono. */
    val appLockEnabled: Boolean = false,
    /** No dejar que la pantalla se apague durante un entrenamiento en curso. */
    val keepScreenOn: Boolean = true,
    /** Notificación con cuenta regresiva del descanso y aviso al terminar si estás fuera de la app. */
    val restAlert: Boolean = true,
    /** Ya se pidió una vez el permiso de notificaciones (no volver a pedirlo solo). */
    val notificationsAsked: Boolean = false,
    /** Recordatorio los días con rutina; apagado por defecto. */
    val reminderEnabled: Boolean = false,
    /** Hora del recordatorio en minutos desde medianoche (18:00 por defecto). */
    val reminderMinutes: Int = DEFAULT_REMINDER_MINUTES,
    /** Ya se ofreció una vez crear cuenta o entrar con Google (1.8.0). No va en el respaldo. */
    val accountOfferShown: Boolean = false,
    /** Fecha (texto de PocketBase) del aviso más nuevo que ya se vio; lo posterior cuenta como no leído. */
    val noticesSeenAt: String = "",
    /** Sexo (misma clave que el cuestionario de recomendaciones); null si nunca se eligió. */
    val sex: Sex? = null,
    /** Año de nacimiento, solo local (para ajustar los rangos por edad). */
    val birthYear: Int? = null,
    /** "Mostrar mis rangos en mi perfil" (1.15.0): sube solo el rango de cada músculo. */
    val shareRanks: Boolean = false,
    /** Últimos rangos vistos ("PECHO:2,…") para avisar cuando suben (1.20.0). No va en el respaldo. */
    val lastRanks: String? = null,
    /** Cuestionario de recomendaciones (objetivo, nivel, días, sexo); null = sin contestar. Solo local. */
    val trainingProfile: TrainingProfile? = null,
)

const val DEFAULT_REST_SECONDS = 90
const val DEFAULT_REMINDER_MINUTES = 18 * 60

class SettingsRepository(private val context: Context) {

    private val userNameKey = stringPreferencesKey("user_name")
    private val weightUnitKey = stringPreferencesKey("weight_unit")
    private val restSecondsKey = intPreferencesKey("rest_seconds")
    private val catalogVersionKey = intPreferencesKey("catalog_version")
    private val appLockKey = booleanPreferencesKey("app_lock")
    private val keepScreenOnKey = booleanPreferencesKey("keep_screen_on")
    private val restAlertKey = booleanPreferencesKey("rest_alert")
    private val notificationsAskedKey = booleanPreferencesKey("notifications_asked")
    private val reminderEnabledKey = booleanPreferencesKey("reminder_enabled")
    private val reminderMinutesKey = intPreferencesKey("reminder_minutes")
    private val accountOfferShownKey = booleanPreferencesKey("account_offer_shown")
    private val noticesSeenAtKey = stringPreferencesKey("notices_seen_at")
    private val birthYearKey = intPreferencesKey("birth_year")
    private val shareRanksKey = booleanPreferencesKey("share_ranks")
    private val lastRanksKey = stringPreferencesKey("last_ranks")
    private val goalKey = stringPreferencesKey("profile_goal")
    private val levelKey = stringPreferencesKey("profile_level")
    private val daysKey = intPreferencesKey("profile_days")
    private val sexKey = stringPreferencesKey("profile_sex")

    val settings: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            userName = prefs[userNameKey],
            weightUnit = prefs[weightUnitKey]?.let { runCatching { WeightUnit.valueOf(it) }.getOrNull() } ?: WeightUnit.KG,
            restSeconds = prefs[restSecondsKey] ?: DEFAULT_REST_SECONDS,
            catalogVersion = prefs[catalogVersionKey] ?: 0,
            appLockEnabled = prefs[appLockKey] ?: false,
            keepScreenOn = prefs[keepScreenOnKey] ?: true,
            restAlert = prefs[restAlertKey] ?: true,
            notificationsAsked = prefs[notificationsAskedKey] ?: false,
            reminderEnabled = prefs[reminderEnabledKey] ?: false,
            reminderMinutes = prefs[reminderMinutesKey] ?: DEFAULT_REMINDER_MINUTES,
            accountOfferShown = prefs[accountOfferShownKey] ?: false,
            noticesSeenAt = prefs[noticesSeenAtKey] ?: "",
            sex = Sex.fromKey(prefs[sexKey]),
            birthYear = prefs[birthYearKey],
            shareRanks = prefs[shareRanksKey] ?: false,
            lastRanks = prefs[lastRanksKey],
            trainingProfile = run {
                val goal = TrainingGoal.fromKey(prefs[goalKey]) ?: return@run null
                val level = TrainingLevel.fromKey(prefs[levelKey]) ?: return@run null
                TrainingProfile(goal, level, (prefs[daysKey] ?: 3).coerceIn(1, 7), Sex.fromKey(prefs[sexKey]) ?: Sex.UNSPECIFIED)
            },
        )
    }

    suspend fun current(): UserSettings = settings.first()

    suspend fun setTrainingProfile(profile: TrainingProfile) {
        context.dataStore.edit {
            it[goalKey] = profile.goal.key
            it[levelKey] = profile.level.key
            it[daysKey] = profile.days.coerceIn(1, 7)
            it[sexKey] = profile.sex.key
        }
    }

    /** Guarda nombre, sexo y año de nacimiento de la pantalla "Tus datos". */
    suspend fun setPersonalData(name: String, sex: Sex, birthYear: Int) {
        context.dataStore.edit {
            it[userNameKey] = name.trim()
            it[sexKey] = sex.key
            it[birthYearKey] = birthYear
        }
    }

    suspend fun setLastRanks(encoded: String) {
        context.dataStore.edit { it[lastRanksKey] = encoded }
    }

    suspend fun setShareRanks(enabled: Boolean) {
        context.dataStore.edit { it[shareRanksKey] = enabled }
    }

    suspend fun setNoticesSeenAt(created: String) {
        context.dataStore.edit { it[noticesSeenAtKey] = created }
    }

    suspend fun setAccountOfferShown() {
        context.dataStore.edit { it[accountOfferShownKey] = true }
    }

    suspend fun setUserName(name: String) {
        context.dataStore.edit { it[userNameKey] = name.trim() }
    }

    suspend fun setWeightUnit(unit: WeightUnit) {
        context.dataStore.edit { it[weightUnitKey] = unit.name }
    }

    suspend fun setRestSeconds(seconds: Int) {
        context.dataStore.edit { it[restSecondsKey] = seconds.coerceIn(0, 600) }
    }

    suspend fun setCatalogVersion(version: Int) {
        context.dataStore.edit { it[catalogVersionKey] = version }
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        context.dataStore.edit { it[appLockKey] = enabled }
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        context.dataStore.edit { it[keepScreenOnKey] = enabled }
    }

    suspend fun setRestAlert(enabled: Boolean) {
        context.dataStore.edit { it[restAlertKey] = enabled }
    }

    suspend fun setReminder(enabled: Boolean, minutes: Int) {
        context.dataStore.edit {
            it[reminderEnabledKey] = enabled
            it[reminderMinutesKey] = minutes.coerceIn(0, 24 * 60 - 1)
        }
    }

    suspend fun setNotificationsAsked() {
        context.dataStore.edit { it[notificationsAskedKey] = true }
    }
}
