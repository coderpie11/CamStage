package com.camstage.feature.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.camstage.core.model.*
import com.camstage.core.theme.studioChoiceColors

// TODO: Paste GitHub repo URL here before public release
const val GITHUB_REPO_URL = "https://github.com/coderpie11/CamStage"

@Composable
fun StudioMenu(
    themeMode: ThemeMode,
    toggleTheme: () -> Unit,
    preferences: StagePreferences,
    saveQuality: (RecordingConfig) -> Unit,
    open: (StudioPage) -> Unit,
) {
    val context = LocalContext.current
    var expanded by rememberSaveable { mutableStateOf(false) }
    var quality by remember { mutableStateOf(preferences.recordingConfig) }
    fun change(config: RecordingConfig) {
        quality = config
        saveQuality(config)
    }
    Column(Modifier.fillMaxHeight().padding(horizontal = 16.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 18.dp)) {
            ThemePill(themeMode, toggleTheme)
            Spacer(Modifier.height(20.dp))
            MenuRow("Record Quality", Icons.Outlined.HighQuality,
                "${quality.resolutionPreset.shortEdge}p  •  ${quality.targetFps} FPS", expanded) { expanded = !expanded }
            AnimatedVisibility(expanded) {
                SettingsCard {
                    Text("Resolution", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RecordingResolution.entries.forEach { resolution ->
                            FilterChip(quality.resolutionPreset == resolution,
                                { change(quality.copy(resolutionPreset = resolution)) },
                                { Text("${resolution.shortEdge}p") }, modifier = Modifier.weight(1f), colors = studioChoiceColors())
                        }
                    }
                    Text("Frame rate", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (fps in listOf(30, 60)) {
                            FilterChip(quality.targetFps == fps, { change(quality.copy(targetFps = fps)) },
                                { Text("$fps FPS") }, modifier = Modifier.weight(1f), colors = studioChoiceColors())
                        }
                    }
                }
            }
            MenuRow("Transition Style", Icons.Outlined.AutoAwesomeMotion, preferences.selectedTransition.displayName) {
                open(StudioPage.TRANSITIONS)
            }
            MenuRow("Stage Controls", Icons.Outlined.Tune) { open(StudioPage.CONTROLS) }
            MenuRow("Camera", Icons.Outlined.PhotoCamera) { open(StudioPage.CAMERA) }
            MenuRow("Audio & Mic", Icons.Outlined.Mic) { open(StudioPage.AUDIO) }
        }
        HorizontalDivider(Modifier.padding(bottom = 6.dp))
        MenuRow("GitHub", null) {
            if (GITHUB_REPO_URL.isBlank()) {
                Toast.makeText(context, "GitHub repository link coming soon", Toast.LENGTH_SHORT).show()
            } else try {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GITHUB_REPO_URL)))
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(context, "No browser available", Toast.LENGTH_SHORT).show()
            }
        }
        MenuRow("About", Icons.Outlined.Info) { open(StudioPage.ABOUT) }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun ThemePill(theme: ThemeMode, toggle: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().selectableGroup().background(colors.surfaceVariant, CircleShape).padding(4.dp)) {
        for (mode in listOf(ThemeMode.DARK, ThemeMode.LIGHT)) {
            val selected = mode == theme
            val dark = mode == ThemeMode.DARK
            val tint by animateColorAsState(if (selected) colors.onPrimary else colors.onSurfaceVariant, label = "Mode")
            val fill by animateColorAsState(if (selected) colors.primary else colors.surfaceVariant, label = "Mode fill")
            Row(Modifier.weight(1f).clip(CircleShape).background(fill)
                .selectable(selected, role = Role.RadioButton) { if (!selected) toggle() }
                .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                Icon(if (dark) Icons.Outlined.DarkMode else Icons.Outlined.LightMode, null, Modifier.size(19.dp), tint)
                Text(if (dark) "Dark" else "Light", color = tint, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun MenuRow(title: String, icon: ImageVector?, detail: String? = null,
                    expanded: Boolean? = null, click: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val rotation by animateFloatAsState(if (expanded == true) -90f else 90f, label = "Expand quality")
    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).clickable(role = Role.Button, onClick = click)
        .padding(horizontal = 8.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(40.dp).background(colors.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
            if (icon != null) Icon(icon, null, Modifier.size(21.dp), colors.primary)
            else Icon(painterResource(R.drawable.ic_github), null, Modifier.size(21.dp), colors.primary)
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant)
        }
        Icon(Icons.Outlined.ChevronRight, null, Modifier.size(20.dp).rotate(if (expanded == null) 0f else rotation),
            colors.onSurfaceVariant)
    }
}
