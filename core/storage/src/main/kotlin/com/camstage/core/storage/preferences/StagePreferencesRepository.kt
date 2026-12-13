package com.camstage.core.storage.preferences

import android.content.Context
import androidx.datastore.preferences.core.*
import com.camstage.core.model.*
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

class StagePreferencesRepository(context: Context) {
    private val store = context.settingsDataStore
    private val style = stringPreferencesKey("stage.transition")
    private val edges = booleanPreferencesKey("stage.edges")
    private val keys = booleanPreferencesKey("stage.volume")
    private val cameraKey = stringPreferencesKey("stage.camera")
    private val json = Json { ignoreUnknownKeys = true }
    suspend fun camera(config: CameraOverlayConfig) {
        store.edit { it[cameraKey] = json.encodeToString(CameraOverlayConfig.serializer(), CameraLayoutMath.normalized(config)) }
    }
    private val audioKey = stringPreferencesKey("stage.audio")
    suspend fun audio(config: AudioMixerConfig) {
        store.edit { it[audioKey] = json.encodeToString(AudioMixerConfig.serializer(), config) }
    }
    private val recordingKey = stringPreferencesKey("stage.recording")
    suspend fun recording(config: RecordingConfig) {
        store.edit { it[recordingKey] = json.encodeToString(RecordingConfig.serializer(), config) }
    }
    val preferences = store.data.map { p -> StagePreferences(
        TransitionType.entries.find { it.name == p[style] } ?: StagePreferences().selectedTransition,
        p[edges] ?: true, p[keys] ?: true,
        p[cameraKey]?.let { raw -> runCatching { json.decodeFromString(CameraOverlayConfig.serializer(), raw) }.getOrNull()?.let(CameraLayoutMath::normalized) }
            ?: CameraOverlayConfig(),
        p[audioKey]?.let { raw -> runCatching { json.decodeFromString(AudioMixerConfig.serializer(), raw) }.getOrNull() }
            ?: AudioMixerConfig(),
        p[recordingKey]?.let { raw ->
            runCatching { json.decodeFromString(RecordingConfig.serializer(), raw) }.getOrNull()
        } ?: RecordingConfig())
    }
    suspend fun transition(value: TransitionType) { store.edit { it[style] = value.name } }
    suspend fun edgeTap(value: Boolean) { store.edit { it[edges] = value } }
    suspend fun volumeKeys(value: Boolean) { store.edit { it[keys] = value } }
}
