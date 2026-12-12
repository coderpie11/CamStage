package com.camstage.app

import android.app.Application
import com.camstage.app.di.AppContainer

class CamStageApplication : Application() {
    lateinit var appContainer: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        appContainer = AppContainer(this)
    }
}
