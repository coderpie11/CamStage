package com.camstage.feature.stage

import android.content.pm.ActivityInfo
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.camstage.core.model.*
import com.camstage.core.model.RecordingState.*
import com.camstage.core.theme.RecordingActiveRed
import com.camstage.engine.recorder.StageVideoRecorder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal class RecordingControls(val recorder: StageVideoRecorder) {
    @Composable fun state(): com.camstage.core.model.RecordingState {
        val status = recorder.status.collectAsState()
        return remember(status) { derivedStateOf { status.value.state } }.value
    }
    var countdown by mutableIntStateOf(0)
    var running by mutableStateOf(false)
    var foreground by mutableStateOf(false)
    var checkDraft by mutableStateOf(false)
    var startRequested by mutableStateOf(false)
    var prompt by mutableStateOf<RecordingDraft?>(null)
    var continuing by mutableStateOf<RecordingDraft?>(null)
    var resolving by mutableStateOf(false)

    fun cancel() {
        recorder.cancelPreparation()
        continuing = null
        startRequested = false
        running = false
        countdown = 0
    }
}

@Composable
internal fun rememberRecordingControls(recorder: StageVideoRecorder, ink: StageAnnotations,
                                      aspect: AspectRatioPreset, config: RecordingConfig,
                                      restoreSlide: (Int) -> Unit): RecordingControls {
    val controls = remember(recorder) { RecordingControls(recorder) }
    val state = controls.state()
    val activity = LocalActivity.current
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    LifecycleResumeEffect(controls) {
        controls.foreground = true
        controls.checkDraft = true
        onPauseOrDispose {
            controls.foreground = false
            controls.cancel()
            controls.prompt = null
        }
    }
    LaunchedEffect(controls.foreground, controls.checkDraft, state, controls.resolving) {
        if (!controls.foreground || !controls.checkDraft || controls.resolving || state != IDLE)
            return@LaunchedEffect
        try {
            val draft = recorder.loadDraft()
            controls.checkDraft = false
            controls.prompt = draft
            if (draft == null && controls.startRequested) controls.running = true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            controls.checkDraft = false
            Toast.makeText(context, e.message ?: "Cannot read recording draft", Toast.LENGTH_SHORT).show()
        }
        controls.startRequested = false
    }
    controls.prompt?.let { draft ->
        DraftDialog(draft, dismiss = { controls.prompt = null }, resume = {
            controls.prompt = null
            restoreSlide(draft.lastSlideIndex)
            controls.continuing = draft
            controls.running = true
        }, replace = { save ->
            controls.prompt = null
            controls.resolving = true
            scope.launch {
                try {
                    recorder.resolveDraft(draft, save)
                    if (save) Toast.makeText(context, "Previous recording saved to Gallery", Toast.LENGTH_SHORT).show()
                    if (controls.foreground) {
                        controls.checkDraft = false
                        controls.running = true
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Toast.makeText(context, e.message ?: "Could not finish draft", Toast.LENGTH_SHORT).show()
                    controls.checkDraft = true
                } finally {
                    controls.resolving = false
                }
            }
        })
    }
    if (controls.running || state != IDLE) {
        DisposableEffect(activity) {
            val previous = activity?.requestedOrientation
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED
            onDispose { if (previous != null) activity.requestedOrientation = previous }
        }
    }
    LaunchedEffect(controls.running) {
        if (!controls.running) return@LaunchedEffect
        val from = recorder.status.value.state
        val timer = RecordingCountdown(android.os.SystemClock.uptimeMillis())
        if (from == IDLE) recorder.prepareRecording(aspect, config, controls.continuing)
        try {
            while (controls.running) {
                val now = android.os.SystemClock.uptimeMillis()
                controls.countdown = timer.digit(now)
                if (controls.countdown == 0) break
                delay(timer.untilNextTickMs(now))
            }
            // No exit animation or pointer interception at zero. Signal the worker
            // without waiting for its codec, GL or storage work.
            controls.countdown = 0
            if (controls.running && from == recorder.status.value.state) {
                if (from == PAUSED) recorder.resumeRecording()
                else if (from == IDLE) recorder.startPrepared()
            }
        } finally {
            controls.cancel()
        }
    }
    LaunchedEffect(recorder) {
        recorder.qualityNotices.collect { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
    }
    LaunchedEffect(recorder) {
        recorder.status.collect { result ->
            if (result.state == IDLE && (result.lastSavedLabel != null || result.errorMessage != null)) {
                controls.cancel()
                if (result.errorMessage != null) controls.checkDraft = true
                if (result.lastSavedLabel != null) ink.clearSessionAnnotations()
                Toast.makeText(context, result.errorMessage ?: "Recording saved to Gallery", Toast.LENGTH_SHORT).show()
            }
        }
    }
    return controls
}

@Composable
internal fun RecordingButtons(controls: RecordingControls) {
    val recorder = controls.recorder
    val state = controls.state()
    val idle = state == IDLE
    val label = when {
        controls.running -> "Cancel countdown"
        idle -> "Start recording"
        else -> "Stop and save recording"
    }
    StageIconButton(label, {
        when {
            controls.running -> controls.cancel()
            idle -> {
                controls.startRequested = true
                controls.checkDraft = true
            }
            else -> recorder.stopRecording()
        }
    }, enabled = state != FINALIZING && !controls.resolving && !(idle && controls.checkDraft)) {
        Icon(if (idle && !controls.running) Icons.Outlined.FiberManualRecord else Icons.Outlined.Stop,
            label, tint = RecordingActiveRed, modifier = Modifier.size(32.dp))
    }
    if (!controls.running && (state == RECORDING || state == PAUSED)) {
        val paused = state == PAUSED
        val action = if (paused) "Resume recording" else "Pause recording"
        StageIconButton(action, {
            if (paused) controls.running = true else recorder.pauseRecording()
        }) { Icon(if (paused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause, action) }
    }
}

@Composable
internal fun RecordingTimer(controls: RecordingControls) {
    val state = controls.state()
    if (controls.running || (state != RECORDING && state != PAUSED)) return
    val recorder = controls.recorder
    val paused = state == PAUSED
    val elapsed by produceState(recorder.elapsedRecordingMs(), recorder, state) {
        do {
            val next = SystemClock.elapsedRealtime() + 40L
            value = recorder.elapsedRecordingMs()
            if (paused) break
            delay((next - SystemClock.elapsedRealtime()).coerceAtLeast(1L))
        } while (true)
    }
    val size = with(LocalDensity.current) { minOf(14.sp.toDp(), 16.dp).toSp() }
    Surface(Modifier.padding(horizontal = 4.dp), shape = CircleShape, color = Color(0xFF17181D)) {
        Row(Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (paused) Icon(Icons.Outlined.Pause, "Paused", Modifier.size(12.dp), tint = Color(0xFFFFCD77))
            else Box(Modifier.size(12.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(8.dp).background(RecordingActiveRed, CircleShape))
            }
            Text(formatRecordingTime(elapsed), color = Color.White, fontFamily = FontFamily.Monospace,
                fontSize = size, lineHeight = size * 1.25f, letterSpacing = 0.sp, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
internal fun BoxScope.RecordingOverlay(controls: RecordingControls) {
    val state = controls.state()
    if (controls.resolving) {
        CircularProgressIndicator(Modifier.align(Alignment.Center))
    }
    if (controls.countdown > 0) {
        Box(Modifier.align(Alignment.Center).size(104.dp)
            .background(Color(0xD615171E), CircleShape)
            .border(2.dp, RecordingActiveRed, CircleShape), contentAlignment = Alignment.Center) {
            Text(controls.countdown.toString(), color = Color.White, style = MaterialTheme.typography.displayLarge)
        }
    }
    if (state == FINALIZING) {
        Surface(Modifier.align(Alignment.TopCenter).padding(top = 58.dp),
            shape = MaterialTheme.shapes.extraLarge, color = Color(0xEB15171E), contentColor = Color.White) {
            Text("Saving…", Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun DraftDialog(draft: RecordingDraft, dismiss: () -> Unit, resume: () -> Unit,
                        replace: (save: Boolean) -> Unit) {
    var choosingNew by remember(draft) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("Unfinished Recording (" + formatDurationMs(draft.totalElapsedMs) + ")") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (choosingNew) {
                    Text("Save the previous recording or permanently delete it before starting a new one.")
                    Button({ replace(true) }, Modifier.fillMaxWidth()) { Text("Save Old to Gallery & Start New") }
                    OutlinedButton({ replace(false) }, Modifier.fillMaxWidth()) {
                        Text("Delete Old & Start New", color = MaterialTheme.colorScheme.error)
                    }
                } else {
                    Text("${draft.config.resolutionPreset.shortEdge}p  ·  ${draft.config.targetFps} fps")
                    Button(resume, Modifier.fillMaxWidth()) { Text("Continue Old Recording") }
                    OutlinedButton({ choosingNew = true }, Modifier.fillMaxWidth()) { Text("Start New Recording") }
                }
            }
        },
        confirmButton = { TextButton(dismiss) { Text("Not Now") } },
        dismissButton = { if (choosingNew) TextButton({ choosingNew = false }) { Text("Back") } },
    )
}
