package com.camstage.app.di

import android.content.Context
import com.camstage.core.storage.preferences.DataStoreThemePreferencesRepository
import com.camstage.core.storage.preferences.ThemePreferencesRepository

/**
 * Manual constructor dependency injection container for CamStage.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val themePreferencesRepository: ThemePreferencesRepository by lazy {
        DataStoreThemePreferencesRepository(appContext)
    }
}
