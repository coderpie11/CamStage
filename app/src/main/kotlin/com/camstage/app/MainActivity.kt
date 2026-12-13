package com.camstage.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.camstage.app.navigation.CamStageAppShell
import com.camstage.core.model.ThemeMode
import com.camstage.core.theme.CamStageTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var stageVolume: ((Boolean)->Unit)? = null
    private fun handleVolume(code: Int, event: android.view.KeyEvent): Boolean {
        val navigate = stageVolume ?: return false
        val next = code == android.view.KeyEvent.KEYCODE_VOLUME_DOWN
        if (!next && code != android.view.KeyEvent.KEYCODE_VOLUME_UP) return false
        if (event.action == android.view.KeyEvent.ACTION_DOWN && event.repeatCount == 0) navigate(next)
        return true
    }

    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent) =
        handleVolume(keyCode, event) || super.onKeyDown(keyCode, event)

    override fun onKeyUp(keyCode: Int, event: android.view.KeyEvent) =
        handleVolume(keyCode, event) || super.onKeyUp(keyCode, event)

    private var pendingSharedUris by mutableStateOf<List<Uri>>(emptyList())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        consumeShareIntent(intent)

        val container = (application as CamStageApplication).appContainer
        val themeRepo = container.themePreferencesRepository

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
                    registerVolume = { stageVolume = it },
                    appContainer = container,
                    themeMode = themeMode,
                    pendingSharedUris = pendingSharedUris,
                    onClearSharedUris = { pendingSharedUris = emptyList() },
                    onToggleTheme = {
                        coroutineScope.launch {
                            themeRepo.toggleThemeMode()
                        }
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeShareIntent(intent)
    }

    private fun consumeShareIntent(intent: Intent?) {
        if (intent == null) return
        val extracted = try { when (intent.action) {
            Intent.ACTION_SEND -> {
                val single = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                listOfNotNull(single)
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val list = IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                list?.filterNotNull().orEmpty()
            }
            else -> emptyList()
        }.ifEmpty {
            extractClipDataUris(intent)
        }.filter { it.scheme == "content" && !it.authority.isNullOrBlank() }.distinct()
        } catch (_: RuntimeException) {
            // Invalid Parcelable types or malformed extras from another app.
            return
        }

        if (extracted.isNotEmpty()) {
            pendingSharedUris = extracted
            // Clear action so configuration changes do not re-trigger the intake sheet
            intent.action = null
        }
    }

    private fun extractClipDataUris(intent: Intent): List<Uri> {
        val action = intent.action
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE) {
            return emptyList()
        }
        val clipData = intent.clipData ?: return emptyList()
        return buildList {
            for (i in 0 until clipData.itemCount) {
                clipData.getItemAt(i).uri?.let { add(it) }
            }
        }
    }
}
