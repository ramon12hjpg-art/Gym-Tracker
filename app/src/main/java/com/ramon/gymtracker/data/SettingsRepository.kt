package com.ramon.gymtracker.data

import android.content.Context
import androidx.datastore.preferences.core.edit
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
)

class SettingsRepository(private val context: Context) {

    private val userNameKey = stringPreferencesKey("user_name")
    private val weightUnitKey = stringPreferencesKey("weight_unit")

    val settings: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            userName = prefs[userNameKey],
            weightUnit = prefs[weightUnitKey]?.let { runCatching { WeightUnit.valueOf(it) }.getOrNull() } ?: WeightUnit.KG,
        )
    }

    suspend fun current(): UserSettings = settings.first()

    suspend fun setUserName(name: String) {
        context.dataStore.edit { it[userNameKey] = name.trim() }
    }

    suspend fun setWeightUnit(unit: WeightUnit) {
        context.dataStore.edit { it[weightUnitKey] = unit.name }
    }
}
