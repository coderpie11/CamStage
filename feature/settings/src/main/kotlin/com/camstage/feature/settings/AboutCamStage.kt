package com.camstage.feature.settings

import android.content.pm.ApplicationInfo
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun AboutCamStage(logo: Int) {
    val context = LocalContext.current
    val version = remember(context) {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        val build = if (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) "Debug" else "Release"
        "Version ${info.versionName}  •  Build ${info.longVersionCode}  •  $build"
    }
    val colors = MaterialTheme.colorScheme
    SettingsColumn {
        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Image(painterResource(logo), "CamStage app logo", Modifier.size(92.dp)
                .clip(CircleShape).background(Color(0xFF17191E)).scale(1.45f))
            Text("CamStage", style = MaterialTheme.typography.headlineMedium)
            Text(version, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            Text("100% Offline • Zero AI • Zero Internet Permission", color = colors.primary,
                style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
        GuideSection("Why CamStage",
            "Teach a lesson, explain a technical diagram or record a walkthrough on your phone. Presenters and creators can draw and narrate in one take, without a separate editing session.",
            "Choose 9:16 for Shorts and Reels or 16:9 for long-form lessons. Your recording has no watermark, and you need no account or subscription.")
        GuideSection("Private by design",
            "CamStage has no Internet permission, analytics, telemetry or cloud AI calls. Your work stays on your device until you choose to share it.",
            "Each project keeps private copies of your media. Reordering slides, cropping a frame or deleting a project leaves the Gallery originals untouched.",
            "CamStage renders its own scene. It never requests screen capture through MediaProjection, so other apps and notifications stay out of your video.")
        GuideSection("How the four layers work",
            "Layer 1 draws the framed slide and its background. Media3 ExoPlayer supplies video frames. OpenGL ES 3.0 runs custom GLSL shaders for slide transitions.",
            "Layer 2 lays your ink, shapes and text over the slide. Layer 3 adds the CameraX feed above your drawings when the camera is on.",
            "Two output surfaces share the scene. The preview adds resize dots. The encoder receives only Layers 1–3. MediaCodec encodes hardware H.264 video and AAC audio, then MediaMuxer combines them into an MP4.",
            "Layer 4 contains the controls, timers and tooltips built in Kotlin with Jetpack Compose and Material 3. Only you see them.")
        GuideSection("Projects & framing",
            "Create a project and import images, WebP, GIFs or videos. You can also select media in your Gallery and share it to CamStage.",
            "Open each slide to confirm its framing and background fill. Expand the preview to check text near the edges. Pinch to zoom and drag to pan.",
            "Drag a slide by its handle to change the sequence. Finish framing every slide before opening Stage.")
        GuideSection("Presenting on Stage",
            "Try the 10 GPU transitions in Transition Style. Swipe through the samples and tap Set Transition to save. Animated effects run for 250 ms. Crisp Instant Cut switches immediately.",
            "In Stage Controls, enable edge taps or volume keys independently. Left and Volume Up go back. Right and Volume Down advance.",
            "Use volume keys while drawing to change slides without leaving your tool. Press and hold a Stage button to see its tooltip.")
        GuideSection("Camera overlay",
            "Turn the camera off for slides, drawings and audio alone. Choose Front for a mirrored presenter view or Back to show objects and readable text. Use Flip to rotate the feed 180°.",
            "Choose a circle or a polygon with 3–10 sides. Drag the overlay into position or use one of six snap presets. Lock it to prevent accidental moves.",
            "The four-sided box expands to 100% of the frame. Drag any of its eight preview dots to resize it directly.",
            "Customize border thickness and animated RGB speed. Give the full-screen circle a blurred or solid background.")
        GuideSection("Drawing studio",
            "Write with Pen, emphasize a phrase with Highlighter or point with Arrow. Add circles, shapes with 3–6 sides or live multi-line text. Your camera stays above the ink.",
            "Move a single object or drag a marquee box around a group to move it together. The object eraser removes whole strokes with one sweep.",
            "Undo or redo an entire gesture, including a group erase. Clear removes the current slide’s drawings in one step.",
            "Drawings last for the session. Before stopping or leaving, tap Download to save an annotated PNG of the current image, GIF or video frame. The camera and controls stay out of the PNG.")
        GuideSection("Video & sound",
            "Video slides arrive paused on the first frame and stop on the last. Scrub the timeline or jump back or forward five seconds.",
            "Mute your mic and clip independently. The ring around the mic shows live RMS sound level. Audio & Mic sets your starting preferences.",
            "A digital PCM tap feeds clean clip audio directly to the mix. Hardware echo cancellation and noise suppression help keep speaker sound out of the mic when supported.",
            "Mute Speaker During Recording silences local playback while an unmuted clip still reaches the MP4.")
        GuideSection("Recording & drafts",
            "Open Record Quality to choose 720p or 1080p at 30 or 60 FPS. Start recording and use the three-second countdown to get ready. Orientation locks during capture.",
            "Pause and resume to leave breaks out of the timeline. Exiting or locking the phone saves a resumable draft so you can finish across sessions.",
            "On your next take, choose Continue to add to the draft, Save Old to export it first or Delete Old to discard it. MediaExtractor and MediaMuxer join compatible segments without re-encoding.",
            "Finish to export the MP4 to Movies/CamStage/ in Gallery. Open Recordings on Home to see recent videos, play one or share it.")
        Text("Built with Kotlin and open-source Android libraries. Thanks to the Android developer community.",
            Modifier.fillMaxWidth().padding(12.dp), textAlign = TextAlign.Center,
            color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun GuideSection(title: String, vararg points: String) {
    SettingsCard {
        Text(title, Modifier.padding(vertical = 8.dp).semantics { heading() },
            style = MaterialTheme.typography.titleLarge)
        for (point in points) {
            Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.padding(top = 8.dp).size(6.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
                Text(point, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
