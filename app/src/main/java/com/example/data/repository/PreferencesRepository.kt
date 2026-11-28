package com.example.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.orbitPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "orbit_prefs")

data class OrbitPreferences(
    val darkTheme: Boolean = true,
    val autoExpandOnAlert: Boolean = true,
    val defaultFocusMinutes: Int = 25
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val AUTO_EXPAND_ON_ALERT = booleanPreferencesKey("auto_expand_on_alert")
        val DEFAULT_FOCUS_MINUTES = intPreferencesKey("default_focus_minutes")
    }

    val preferencesFlow: Flow<OrbitPreferences> = context.orbitPrefsDataStore.data.map { prefs ->
        OrbitPreferences(
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            autoExpandOnAlert = prefs[Keys.AUTO_EXPAND_ON_ALERT] ?: true,
            defaultFocusMinutes = prefs[Keys.DEFAULT_FOCUS_MINUTES] ?: 25
        )
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.orbitPrefsDataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setAutoExpandOnAlert(enabled: Boolean) {
        context.orbitPrefsDataStore.edit { it[Keys.AUTO_EXPAND_ON_ALERT] = enabled }
    }

    suspend fun setDefaultFocusMinutes(minutes: Int) {
        context.orbitPrefsDataStore.edit {
            it[Keys.DEFAULT_FOCUS_MINUTES] = minutes.coerceIn(5, 90)
        }
    }
}
