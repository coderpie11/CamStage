package com.camstage.core.storage.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.camstage.core.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "camstage_settings",
)

interface ThemePreferencesRepository {
    val themeMode: Flow<ThemeMode>
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun toggleThemeMode()
}

class DataStoreThemePreferencesRepository(
    private val context: Context,
) : ThemePreferencesRepository {

    private val themeModeKey = stringPreferencesKey("theme_mode")

    override val themeMode: Flow<ThemeMode> = context.settingsDataStore.data.map { prefs ->
        val raw = prefs[themeModeKey]
        ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.LIGHT
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { prefs ->
            prefs[themeModeKey] = mode.name
        }
    }

    override suspend fun toggleThemeMode() {
        context.settingsDataStore.edit { prefs ->
            val current = ThemeMode.entries.firstOrNull { it.name == prefs[themeModeKey] } ?: ThemeMode.LIGHT
            prefs[themeModeKey] = if (current == ThemeMode.LIGHT) ThemeMode.DARK.name else ThemeMode.LIGHT.name
        }
    }
}
