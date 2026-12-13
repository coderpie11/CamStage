package com.camstage.feature.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun AboutCamStage(logo: Int) {
    val colors = MaterialTheme.colorScheme
    SettingsColumn {
        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Image(painterResource(logo), "CamStage app logo", Modifier.size(92.dp)
                .clip(CircleShape).background(Color(0xFF17191E)).scale(1.45f))
            Text("CamStage", style = MaterialTheme.typography.headlineMedium)
            Text("100% Offline • Zero AI • Zero Internet Permission", color = colors.primary,
                style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
        GuideSection("Your phone as a studio",
            "Start with the idea you want someone to understand. Put the key visual on a slide, keep your face clear of the details and draw as you explain. Your audience sees the lesson while your controls stay private.",
            "Teach a lesson, explain a technical diagram or record a walkthrough on your phone. Presenters and creators can draw and narrate in one take, without a separate editing session.",
            "Choose 9:16 for Shorts and Reels or 16:9 for long-form lessons. Your recording has no watermark, and you need no account or subscription.")
        GuideSection("Private by design",
            "CamStage has no Internet permission, analytics, telemetry or cloud AI calls. Your work stays on your device until you choose to share it.",
            "Each project keeps private copies of your media. Reordering slides, cropping a frame or deleting a project leaves the Gallery originals untouched.",
            "Hardware capture records the scene that CamStage creates. There is no screen-recording prompt. Other apps and notifications stay out of your video.")
        GuideSection("How the four layers work",
            "Layer 1 draws the framed slide and its background. Media3 ExoPlayer supplies video frames. OpenGL ES 3.0 runs custom GLSL shaders for slide transitions.",
            "Layer 2 lays your ink, shapes and text over the slide. Layer 3 adds the CameraX feed above your drawings when the camera is on.",
            "Two output surfaces share the scene. The preview adds resize dots. The encoder receives only Layers 1–3. MediaCodec encodes hardware H.264 video and AAC audio, then MediaMuxer combines them into an MP4.",
            "Layer 4 contains the controls, timers and tooltips built in Kotlin with Jetpack Compose and Material 3. Only you see them.")
        GuideSection("01   Project vault & slide sequencing",
            "Give each lesson a project. Rename a draft as your outline evolves, or delete a finished project to free its private storage. Export any takes you want to keep first.",
            "Create a project and import still images, animated WebP, GIFs or videos. You can also select media in your Gallery and share it to CamStage.",
            "Open each slide to confirm its framing and background fill. Expand the preview to check text near the edges. Pinch to zoom and drag to pan.",
            "Use Edge Extend to carry the edge colors into empty space. Choose blur to echo a photo, or a solid color for diagrams. Zoom and pan when the subject matters more than the margins.",
            "Drag a slide by its handle to change the sequence. Finish framing every slide before opening Stage.")
        GuideSection("02   Stage & GPU transitions",
            "Open Transition Style from the studio menu. Compare three sample slides with Prev and Next. Try a cube turn for a new chapter or an instant cut for adjacent steps. Back leaves your previous choice intact.",
            "Try the 10 GPU transitions in Transition Style. Swipe through the samples and tap Set Transition to save. Animated effects run for 250 ms. Crisp Instant Cut switches immediately.",
            "In Stage Controls, enable edge taps or volume keys independently. Left and Volume Up go back. Right and Volume Down advance.",
            "Use volume keys while drawing to change slides without leaving your tool. Press and hold a Stage button to see its tooltip.")
        GuideSection("03   Precision camera overlay",
            "In Camera, switch between a 9:16 portrait and 16:9 landscape sample. This changes only the preview. Check whether the overlay covers labels, captions or a key part of the chart.",
            "Set a circle or polygon’s diameter from 16% to 85% of the shorter edge. For a box, adjust width and height independently from 16% to 100%. Test the four corners and see the same dimensions at each stop.",
            "Turn the camera off for slides, drawings and audio alone. Choose Front for a mirrored presenter view or Back to show objects and readable text. Use Flip to rotate the feed 180°.",
            "Choose a circle or a polygon with 3–10 sides. Drag the overlay into position or use a corner or Center without resizing it. Lock it to prevent accidental moves.",
            "Choose Half Screen Circle for a close-up or Full Screen Circle for a presenter break. Snap back to a corner or Center to restore the size you had before expanding.",
            "The four-sided box expands to 100% of the frame. Drag any of its eight preview dots to resize it directly. The dots track the box on the same preview frame and never enter the recording.",
            "Customize border thickness and animated RGB speed. Give the full-screen circle a blurred or solid background.")
        GuideSection("04   Drawing & diagramming",
            "Enter Draw Mode to give the canvas to your tools. Layer 2 stays behind the Layer 3 camera. Choose ink color and thickness before drawing, then use volume navigation to revisit earlier marks.",
            "Write with Pen, emphasize a phrase with Highlighter or point with Arrow. Add circles, shapes with 3–6 sides or live multi-line text. Try a shape around a key number, an arrow to its source and a short caption. Your camera stays above the ink.",
            "Move a single object or drag a marquee box around a group to move it together. The object eraser removes whole strokes with one sweep.",
            "Undo or redo an entire gesture, including a group erase. Clear removes the current slide’s drawings in one step.",
            "Stopping a recording or leaving Stage clears session ink. Before stopping or leaving, tap Download to save an annotated PNG of the current image, GIF or video frame. The camera and controls stay out of the PNG.")
        GuideSection("05   Video deck & dual audio",
            "Introduce the clip over its paused opening frame. Tap Play, pause on a detail to annotate it, then use the seekbar or ±5s controls to replay a difficult step.",
            "Video slides arrive paused on the first frame and stop on the last. Scrub the timeline or jump back or forward five seconds.",
            "Mute your mic and clip independently. The full circle around the mic shows live RMS sound level. Audio & Mic sets your starting preferences.",
            "A digital PCM tap feeds clean clip audio directly to the mix. Hardware echo cancellation and noise suppression help keep speaker sound out of the mic when supported.",
            "Mute Speaker During Recording silences local playback while an unmuted clip still reaches the MP4.")
        GuideSection("06   Hardware recording & drafts",
            "For a long lesson, plan a break between chapters. Pick the frame rate before starting. Higher frame rates capture more motion and can put more load on the device.",
            "Open Record Quality to choose 720p or 1080p at 30 or 60 FPS. Start recording and use the three-second countdown to get ready. Orientation locks during capture.",
            "Pause and resume to leave breaks out of the timeline. Exiting or locking the phone saves a resumable draft so you can finish across sessions.",
            "On your next take, choose Continue to add to the draft, Save Old to export it first or Delete Old to discard it. MediaExtractor reads the compressed tracks and MediaMuxer joins compatible segments without re-encoding, preserving quality.",
            "Finish to export the MP4 to Movies/CamStage/ in Gallery. Open Recordings on Home to see the latest exports first. Check the date, duration, resolution and size, then tap the thumbnail for Gallery playback or Share to send a copy.")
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
