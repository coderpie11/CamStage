package com.camstage.feature.stage

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.sqrt
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.camstage.core.model.formatDurationMs
import com.camstage.engine.audio.DualAudioMixerEngine
import com.camstage.engine.renderer.DualSurfaceStageRenderer

@Composable
internal fun AudioButtons(engine: DualAudioMixerEngine, micOff: Boolean, clipOff: Boolean,
                          mic: () -> Unit, clip: () -> Unit) {
    StageIconButton(if (micOff) "Unmute your mic" else "Mute your mic", mic) {
        val pulse = if (micOff) 0f else {
            val rms by engine.micLevel.collectAsState()
            val activity = sqrt(((rms - .008f) * 4f).coerceIn(0f, 1f))
            val animated by animateFloatAsState(activity, tween(if (activity == 0f) 220 else 90),
                label = "Microphone activity")
            animated
        }
        val colors = MaterialTheme.colorScheme
        val ring = if (micOff) colors.onSurface else colors.primary
        Box(Modifier.size(38.dp).drawWithContent {
            val radius = (16f + 1.5f * pulse).dp.toPx()
            drawCircle(ring, radius, alpha = .1f + .35f * pulse)
            drawCircle(ring, radius, style = Stroke((1.5f + 1.5f * pulse).dp.toPx()))
            drawContent()
            if (micOff) {
                val diagonal = Offset(radius, radius) / sqrt(2f)
                drawLine(colors.surface, center - diagonal, center + diagonal, 5.dp.toPx(), StrokeCap.Round)
                drawLine(ring, center - diagonal, center + diagonal, 2.5.dp.toPx(), StrokeCap.Round)
            }
        }, contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Mic, if (micOff) "Unmute your mic" else "Mute your mic",
                Modifier.size(22.dp), tint = colors.onSurface)
        }
    }
    StageIconButton(if (clipOff) "Unmute video sound" else "Mute video sound", clip) {
        Icon(if (clipOff) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp,
            if (clipOff) "Unmute clip" else "Mute clip")
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VideoDeck(renderer: DualSurfaceStageRenderer, id: String, modifier: Modifier) {
    val state by renderer.videoPlaybackState.collectAsState()
    var scrub by remember(id) { mutableStateOf<Float?>(null) }
    val end = state.durationMs
    val position = scrub?.toLong() ?: state.positionMs
    Surface(modifier.widthIn(max = 440.dp).fillMaxWidth(.94f), shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = .93f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.padding(horizontal = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            FlowRow(horizontalArrangement = Arrangement.Center, itemVerticalAlignment = Alignment.CenterVertically) {
                StageIconButton("Back five seconds", { renderer.seekVideoBy(-5000) }, enabled = end > 0) {
                    Icon(Icons.Outlined.Replay5, "Back 5 seconds")
                }
                StageIconButton(if (state.isPlaying) "Pause video" else "Play video", { renderer.toggleVideo(id) }) {
                    Icon(if (state.isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                        if (state.isPlaying) "Pause" else "Play")
                }
                StageIconButton("Forward five seconds", { renderer.seekVideoBy(5000) }, enabled = end > 0) {
                    Icon(Icons.Outlined.Forward5, "Forward 5 seconds")
                }
                Text(formatDurationMs(position) + " / " + formatDurationMs(end),
                    style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
            Slider(position.toFloat(), { scrub = it }, Modifier.height(48.dp),
                enabled = end > 0, valueRange = 0f..end.coerceAtLeast(1).toFloat(),
                onValueChangeFinished = {
                    scrub?.let { renderer.seekVideoTo(it.toLong()) }
                    scrub = null
                })
        }
    }
}

@Composable
internal fun VideoError(renderer: DualSurfaceStageRenderer, id: String) {
    val state = renderer.videoPlaybackState.collectAsState()
    val message by remember(id, state) {
        derivedStateOf { state.value.takeIf { it.isVideoSlide && it.slideId == id }?.error }
    }
    message?.let { Text(it, color = androidx.compose.ui.graphics.Color.White) }
}
