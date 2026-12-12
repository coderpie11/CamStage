package com.camstage.core.storage.preferences

import android.content.Context
import androidx.datastore.preferences.core.*
import com.camstage.core.model.*
import kotlinx.coroutines.flow.map

class StagePreferencesRepository(context: Context) {
    private val store = context.settingsDataStore
    private val style = stringPreferencesKey("stage.transition")
    private val edges = booleanPreferencesKey("stage.edges")
    private val keys = booleanPreferencesKey("stage.volume")
    val preferences = store.data.map { p -> StagePreferences(
        TransitionType.entries.find { it.name == p[style] } ?: StagePreferences().selectedTransition,
        p[edges] ?: true, p[keys] ?: true)
    }
    suspend fun transition(value: TransitionType) { store.edit { it[style] = value.name } }
    suspend fun edgeTap(value: Boolean) { store.edit { it[edges] = value } }
    suspend fun volumeKeys(value: Boolean) { store.edit { it[keys] = value } }
}
