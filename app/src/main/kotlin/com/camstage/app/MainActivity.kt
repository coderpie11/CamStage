package com.camstage.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.camstage.app.navigation.CamStageAppShell
import com.camstage.core.model.ThemeMode
import com.camstage.core.theme.CamStageTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val themeRepo = (application as CamStageApplication).appContainer.themePreferencesRepository

        setContent {
            val themeMode by themeRepo.themeMode.collectAsStateWithLifecycle(
                initialValue = ThemeMode.LIGHT,
            )
            val isDark = themeMode == ThemeMode.DARK
            val coroutineScope = rememberCoroutineScope()

            LaunchedEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT,
                        )
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT,
                        )
                    },
                )
            }

            CamStageTheme(darkTheme = isDark) {
                CamStageAppShell(
                    themeMode = themeMode,
                    onToggleTheme = {
                        coroutineScope.launch {
                            themeRepo.toggleThemeMode()
                        }
                    },
                )
            }
        }
    }
}
