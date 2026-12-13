package com.camstage.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material.icons.outlined.Swipe
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.*
import androidx.compose.material3.*
import com.camstage.core.model.*
import com.camstage.core.storage.preferences.StagePreferencesRepository
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.camstage.core.model.ThemeMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    stageRepository: StagePreferencesRepository,
    themeMode: ThemeMode,
    onToggleTheme: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = themeMode == ThemeMode.DARK

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Prominent Sun / Moon Theme Toggle Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Appearance",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (isDark) "Dark Mode · Pure Charcoal" else "Light Mode · Off-White",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    FilledTonalButton(
                        onClick = onToggleTheme,
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(
                            imageVector = if (isDark) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                            contentDescription = if (isDark) "Switch to Light Mode" else "Switch to Dark Mode",
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isDark) "Sun" else "Moon",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }

            SettingsPlaceholderCard(
                icon = Icons.Outlined.Videocam,
                title = "Recording Quality",
                subtitle = "1080p / 720p · 30 / 60 fps · Hardware H.264 + AAC",
                phaseBadge = "Phase 8",
            )

            val prefs by stageRepository.preferences.collectAsState(StagePreferences())
            val scope = rememberCoroutineScope()
            var expanded by remember { mutableStateOf(false) }
            Text("Transition style", style = MaterialTheme.typography.titleMedium)
            androidx.compose.foundation.layout.Box {
                FilledTonalButton({ expanded=true }) { Text(prefs.selectedTransition.displayName) }
                DropdownMenu(expanded,{ expanded=false }) {
                    val descriptions = listOf("Switch immediately","Zoom into a crossfade","Sweep with directional blur",
                        "Push over a receding card","Open a circle from the center","Blur through the crossfade",
                        "Glide at two speeds","Shrink the outgoing slide","Rotate between shaded faces","Part from the center")
                    TransitionType.entries.forEach { type ->
                        DropdownMenuItem(text={ Column { Text(type.displayName); Text(descriptions[type.ordinal],style=MaterialTheme.typography.bodySmall) } },
                            onClick={ expanded=false; scope.launch { stageRepository.transition(type) } })
                    }
                }
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                Text("Invisible edge tap zones")
                Switch(prefs.enableEdgeTapNavigation,{ scope.launch { stageRepository.edgeTap(it) } })
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                Text("Volume Up / Down keys")
                Switch(prefs.enableVolumeKeyNavigation,{ scope.launch { stageRepository.volumeKeys(it) } })
            }

            var pending by remember { mutableStateOf<AudioMixerConfig?>(null) }
            val audio = pending ?: prefs.audioConfig
            fun update(value: AudioMixerConfig) {
                pending = value
                scope.launch { stageRepository.audio(value) }
            }
            Text("Audio defaults", style = MaterialTheme.typography.titleMedium)
            AudioSwitch("Echo cancellation", audio.enableEchoCancellation) {
                update(audio.copy(enableEchoCancellation = it))
            }
            AudioSwitch("Mute microphone", audio.isMicMuted) { update(audio.copy(isMicMuted = it)) }
            AudioSwitch("Mute clip audio", audio.isClipMuted) { update(audio.copy(isClipMuted = it)) }
            AudioSwitch("Mute speaker during recording", audio.muteSpeakerDuringRecording) {
                update(audio.copy(muteSpeakerDuringRecording = it))
            }
            AudioGain("Microphone", audio.micGain) { update(audio.copy(micGain = it)) }
            AudioGain("Clip", audio.clipGain) { update(audio.copy(clipGain = it)) }

            var camera by remember { mutableStateOf<CameraOverlayConfig?>(null) }
            com.camstage.core.theme.CameraControls(camera ?: prefs.cameraConfig) { updated ->
                camera = updated
                scope.launch { stageRepository.camera(updated) }
            }
        }
    }
}

@Composable
private fun SettingsPlaceholderCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    phaseBadge: String,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(42.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(10.dp),
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Text(
                    text = phaseBadge,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun AudioSwitch(title: String, value: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f))
        Switch(value, change)
    }
}

@Composable
private fun AudioGain(title: String, value: Float, change: (Float) -> Unit) {
    var drag by remember { mutableStateOf<Float?>(null) }
    val gain = drag ?: value
    Column {
        Text(title + " gain · " + kotlin.math.round(gain * 100).toInt() + "%")
        Slider(gain, { drag = it }, valueRange = 0f..2f, onValueChangeFinished = {
            drag?.let(change)
            drag = null
        })
    }
}
