package com.camstage.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.camstage.core.model.*
import com.camstage.core.theme.CameraControls

enum class StudioPage(val title: String) {
    TRANSITIONS("Transition Style"), CONTROLS("Stage Controls"), CAMERA("Camera"),
    AUDIO("Audio & Mic"), ABOUT("About CamStage")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioPageLayout(page: StudioPage, back: () -> Unit, content: @Composable () -> Unit) {
    Scaffold(topBar = {
        TopAppBar(
            title = { Text(page.title, style = MaterialTheme.typography.titleLarge) },
            navigationIcon = {
                IconButton(back) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back to studio") }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        )
    }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.widthIn(max = 720.dp).fillMaxSize()) { content() }
        }
    }
}

@Composable
internal fun SettingsColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())
        .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
}

@Composable
internal fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 10.dp), content = content)
    }
}

@Composable
private fun SettingSwitch(title: String, detail: String, enabled: Boolean, update: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(enabled, role = Role.Switch, onValueChange = update)
        .padding(vertical = 15.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(enabled, onCheckedChange = null)
    }
}

@Composable
fun StageControlSettings(prefs: StagePreferences, edgeTap: (Boolean) -> Unit, volumeKeys: (Boolean) -> Unit) {
    SettingsColumn {
        SettingsCard {
            SettingSwitch("Invisible Edge Tap Zones", "Tap the left edge to go back or the right edge to advance.",
                prefs.enableEdgeTapNavigation, edgeTap)
            HorizontalDivider()
            SettingSwitch("Volume Up / Down Key Navigation", "Volume Up goes back. Volume Down advances, even while drawing.",
                prefs.enableVolumeKeyNavigation, volumeKeys)
        }
    }
}

@Composable
fun CameraSettings(config: CameraOverlayConfig, save: (CameraOverlayConfig) -> Unit) {
    var current by remember { mutableStateOf(config) }
    fun update(next: CameraOverlayConfig) {
        current = next
        save(next)
    }
    SettingsColumn {
        SettingsCard {
            CameraControls(current, sizePreview = { CameraSizePreview(current, ::update) }, change = ::update)
        }
    }
}

@Composable
fun AudioSettings(config: AudioMixerConfig, save: (AudioMixerConfig) -> Unit) {
    var audio by remember { mutableStateOf(config) }
    fun change(next: AudioMixerConfig) {
        audio = next
        save(next)
    }
    SettingsColumn {
        SettingsCard {
            SettingSwitch("Mute Microphone", "Start Stage with your microphone muted.", audio.isMicMuted) {
                change(audio.copy(isMicMuted = it))
            }
            HorizontalDivider()
            SettingSwitch("Acoustic Echo Cancellation", "Use device echo cancellation and noise suppression when available.",
                audio.enableEchoCancellation) { change(audio.copy(enableEchoCancellation = it)) }
            HorizontalDivider()
            SettingSwitch("Mute Clip Audio", "Silence video slides in playback and in the recording.", audio.isClipMuted) {
                change(audio.copy(isClipMuted = it))
            }
            HorizontalDivider()
            SettingSwitch("Mute Speaker During Recording", "Keep clip sound in the MP4 while silencing local playback.",
                audio.muteSpeakerDuringRecording) { change(audio.copy(muteSpeakerDuringRecording = it)) }
        }
    }
}
