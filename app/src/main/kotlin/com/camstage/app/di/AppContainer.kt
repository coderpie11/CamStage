package com.camstage.app.di

import android.content.Context
import com.camstage.core.storage.preferences.DataStoreThemePreferencesRepository
import com.camstage.core.storage.preferences.ThemePreferencesRepository
import com.camstage.core.storage.vault.LocalProjectVaultRepository
import com.camstage.core.storage.vault.NonDestructiveMediaImporter
import com.camstage.core.storage.vault.ProjectVaultRepository
import com.camstage.core.storage.vault.ProjectVaultStore
import com.camstage.core.storage.vault.SlideEdgeColorExtractor
import com.camstage.core.storage.vault.VaultPaths

/**
 * Manual constructor dependency injection container for CamStage.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    fun downloadSlide(image: android.graphics.Bitmap) =
        com.camstage.core.storage.vault.exportMergedSlide(appContext.contentResolver, image)

    val stagePreferences by lazy { com.camstage.core.storage.preferences.StagePreferencesRepository(appContext) }
    fun createMixer(config: com.camstage.core.model.AudioMixerConfig) =
        com.camstage.engine.audio.DualAudioMixerEngine(appContext, config)
    fun createRenderer(mixer: com.camstage.engine.audio.DualAudioMixerEngine, onError: (String)->Unit): com.camstage.engine.renderer.DualSurfaceStageRenderer =
        com.camstage.engine.renderer.DualSurfaceStageRendererImpl(appContext, mixer::newClipProcessor, mixer::setClipPlaying, onError)

    val themePreferencesRepository: ThemePreferencesRepository by lazy {
        DataStoreThemePreferencesRepository(appContext)
    }

    private val projectVaultStore: ProjectVaultStore by lazy {
        ProjectVaultStore(VaultPaths.projectsRoot(appContext.filesDir))
    }

    val projectVaultRepository: ProjectVaultRepository by lazy {
        LocalProjectVaultRepository(projectVaultStore)
    }

    val slideEdgeColorExtractor: SlideEdgeColorExtractor by lazy {
        SlideEdgeColorExtractor(appContext)
    }

    val nonDestructiveMediaImporter: NonDestructiveMediaImporter by lazy {
        NonDestructiveMediaImporter(
            context = appContext,
            repository = projectVaultRepository,
            edgeColorExtractor = slideEdgeColorExtractor,
        )
    }
}
