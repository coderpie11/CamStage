package com.camstage.feature.stage

import androidx.compose.foundation.border
import android.hardware.display.DisplayManager
import android.view.SurfaceHolder
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import android.view.SurfaceView
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import com.camstage.engine.audio.DualAudioMixerEngine
import com.camstage.engine.recorder.StageVideoRecorder
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.animation.core.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.camstage.core.model.*
import com.camstage.engine.renderer.DualSurfaceStageRenderer
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StageScreen(project: ProjectDocument, prefs: StagePreferences,
    downloadSlide: (android.graphics.Bitmap) -> Unit,
    saveCamera: (CameraOverlayConfig) -> Unit,
    saveAudio: (AudioMixerConfig) -> Unit,
    createMixer: (AudioMixerConfig) -> DualAudioMixerEngine,
    createRenderer: (DualAudioMixerEngine, (String)->Unit)->DualSurfaceStageRenderer,
    createRecorder: (String, DualSurfaceStageRenderer, DualAudioMixerEngine) -> StageVideoRecorder,
    resolveFile: (String)->File,
    registerVolume: (((Boolean)->Unit)?)->Unit, exit: ()->Unit) {
    var error by remember { mutableStateOf<String?>(null) }
    var audio by remember(project.id) { mutableStateOf(prefs.audioConfig) }
    val mixer = remember(project.id) { createMixer(audio) }
    val renderer = remember(mixer) { createRenderer(mixer) { error=it } }
    val recorder = remember(renderer) { createRecorder(project.id, renderer, mixer) }
    val context = LocalContext.current
    val micPermission = android.Manifest.permission.RECORD_AUDIO
    var allowed by remember { mutableStateOf(context.checkSelfPermission(micPermission) == android.content.pm.PackageManager.PERMISSION_GRANTED) }
    fun applyAudio(value: AudioMixerConfig) {
        mixer.setConfig(value.copy(isMicMuted = !allowed || value.isMicMuted))
        renderer.setMicLive(allowed && !value.isMicMuted)
        renderer.setClipMuted(value.isClipMuted)
        renderer.setMuteSpeakerDuringRecording(value.muteSpeakerDuringRecording)
    }
    fun changeAudio(value: AudioMixerConfig) {
        audio = value
        applyAudio(value)
        saveAudio(value)
    }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        allowed = it
        changeAudio(audio.copy(isMicMuted = !it))
    }
    LifecycleResumeEffect(mixer) {
        allowed = context.checkSelfPermission(micPermission) == android.content.pm.PackageManager.PERMISSION_GRANTED
        applyAudio(audio)
        mixer.setResumed(true)
        onPauseOrDispose {
            recorder.leaveStage()
            mixer.setResumed(false)
            renderer.pauseVideo()
        }
    }
    val ink = remember(renderer) {
        StageAnnotations(project.aspectRatio, downloadSlide, renderer, context.applicationContext)
    }
    DisposableEffect(renderer) {
        onDispose {
            recorder.leaveStage()
            ink.exit()
            renderer.release()
            mixer.close()
        }
    }
    val count=project.slides.size
    var index by rememberSaveable(project.id) { mutableIntStateOf(0) }
    var direction by remember { mutableIntStateOf(1) }
    val current=index.coerceIn(0,maxOf(0,count-1))
    SideEffect { recorder.slideIndex = current }
    val recording = rememberRecordingControls(recorder, ink, project.aspectRatio, prefs.recordingConfig) { saved ->
        if (saved in project.slides.indices) {
            ink.commit()
            index = saved
        }
    }
    val navigate: (Boolean)->Unit = { forward ->
        val state=StageNavigator(count,index.coerceIn(0,maxOf(0,count-1)))
        val target=if(forward)state.next() else state.previous()
        if (target != state) {
            ink.commit()
            direction = target.direction
            index = target.index
        }
    }
    val latest by rememberUpdatedState(navigate)
    DisposableEffect(prefs.enableVolumeKeyNavigation) {
        registerVolume(if(prefs.enableVolumeKeyNavigation) ({ next -> latest(next) }) else null)
        onDispose { registerVolume(null) }
    }
    var style by rememberSaveable(project.id) { mutableStateOf(project.lockedTransition ?: prefs.selectedTransition) }
    val aspect=project.aspectRatio
    LaunchedEffect(renderer,aspect) { renderer.setAspectRatio(aspect) }
    LaunchedEffect(renderer,style) { renderer.setActiveTransition(style) }
    val slide=project.slides.getOrNull(current)
    var deckVisible by remember(slide?.id) { mutableStateOf(true) }
    val video = slide?.mediaType == MediaType.VIDEO
    val showDeck = video && !ink.drawing && deckVisible
    LaunchedEffect(renderer, slide) {
        error = null
        if (slide != null) ink.show(slide, resolveFile(slide.relativeMediaPath), direction)
    }
    val ratio = aspect.widthRatio.toFloat() / aspect.heightRatio
    val owner = LocalLifecycleOwner.current
    val view = LocalView.current
    var rotation by remember(view) { mutableIntStateOf(view.display?.rotation ?: 0) }
    // A half turn may leave window dimensions unchanged. ROTATION_0 is the
    // display's natural orientation, including landscape-natural tablets.
    DisposableEffect(view) {
        val manager = context.getSystemService(DisplayManager::class.java)
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(id: Int) = Unit
            override fun onDisplayRemoved(id: Int) = Unit
            override fun onDisplayChanged(id: Int) {
                view.display?.let { rotation = it.rotation }
            }
        }
        manager.registerDisplayListener(listener, null)
        view.display?.let { rotation = it.rotation }
        onDispose { manager.unregisterDisplayListener(listener) }
    }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    val permission = android.Manifest.permission.CAMERA
    var granted by remember { mutableStateOf(context.checkSelfPermission(permission) == android.content.pm.PackageManager.PERMISSION_GRANTED) }
    LifecycleResumeEffect(permission) {
        granted = context.checkSelfPermission(permission) == android.content.pm.PackageManager.PERMISSION_GRANTED
        onPauseOrDispose { }
    }
    var available by remember { mutableStateOf(true) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    var asked by rememberSaveable { mutableStateOf(false) }
    var config by remember(project.id) { mutableStateOf(CameraLayoutMath.placed(prefs.cameraConfig, ratio)) }
    var fade by remember { mutableFloatStateOf(if (config.preset == CameraSnapPreset.FULL_SCREEN_CIRCLE) 1f else 0f) }
    var targetSnap by remember { mutableStateOf<CameraOverlayConfig?>(null) }
    var snapping by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val active = granted && available && config.isCameraEnabled
    LaunchedEffect(config.isCameraEnabled) {
        if (config.isCameraEnabled && !granted && !asked) {
            asked = true
            launcher.launch(permission)
        }
    }
    val lens = config.cameraLens
    DisposableEffect(renderer, active, owner, rotation, lens) {
        if (active) renderer.bindCamera(owner, rotation, lens) { available = false }
        onDispose { if (active) renderer.bindCamera(null, rotation, lens) {} }
    }
    LaunchedEffect(renderer) { renderer.cameraStyle(config, fade) }
    fun updateCamera(next: CameraOverlayConfig, background: Float = fade) {
        config = next
        fade = background
        renderer.cameraStyle(next, background)
    }
    fun snap(preset: CameraSnapPreset) {
        snapping?.cancel()
        val from = config
        val target = CameraLayoutMath.presetTarget(preset, ratio, targetSnap ?: config)
        val initialFade = fade
        val targetFade = if (preset == CameraSnapPreset.FULL_SCREEN_CIRCLE) 1f else 0f
        targetSnap = target
        saveCamera(target)
        snapping = scope.launch {
            animate(0f, 1f, animationSpec = tween(220, easing = LinearOutSlowInEasing)) { t, _ ->
                updateCamera(CameraLayoutMath.lerpConfig(from, target, t), initialFade + (targetFade - initialFade) * t)
            }
            targetSnap = null
        }
    }
    var sheet by remember { mutableStateOf(false) }
    var presets by remember { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        // Use only the space outside the aspect-locked canvas. Never resize the
        // project, or change touch coordinates, to make room for controls.
        val gutter = (maxWidth - maxHeight * ratio) / 2
        val recordingState = recording.state()
        val showTimer = !recording.running &&
            (recordingState == RecordingState.RECORDING || recordingState == RecordingState.PAUSED)
        val sideControls = !showTimer && maxWidth >= 600.dp && gutter >= 80.dp
        // Give transport its own strip outside the touch canvas, even with the camera at bottom center.
        Box(Modifier.padding(bottom = if (showDeck) 148.dp else 0.dp).aspectRatio(ratio)
            .onSizeChanged { viewport = it }) {
            AndroidView(factory={ context -> SurfaceView(context).apply {
                holder.addCallback(object: SurfaceHolder.Callback {
                    override fun surfaceCreated(holder:SurfaceHolder) = Unit
                    override fun surfaceChanged(holder:SurfaceHolder,format:Int,width:Int,height:Int) =
                        renderer.attachPreviewSurface(holder.surface,width,height)
                    override fun surfaceDestroyed(holder:SurfaceHolder) = renderer.detachPreviewSurface()
                })
            } },modifier=Modifier.fillMaxSize())
            // Decide ownership on first contact and keep it for the entire gesture.
            if (ink.drawing && slide != null) key(viewport, rotation) { DrawingSurface(ink, slide.id) }
            else Box(Modifier.fillMaxSize().pointerInput(active, config.isLocked, prefs.enableEdgeTapNavigation, ratio, viewport, rotation) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val w = size.width.toFloat()
                    val h = size.height.toFloat()
                    val movable = active && !config.isLocked
                    val box = movable && config.polygonSides == 4
                    // Pointer input and SurfaceView are siblings filling the same aspect-locked
                    // bounds. Compose has already removed both the bars and transport offset.
                    val handle = if (movable) StageViewport(w, h).cameraHit(
                        config, down.position.x, down.position.y, 44.dp.toPx()) else null
                    val (hx, hy) = handle ?: (0 to 0)
                    val moving = handle != null
                    var transformed = false
                    var multi = false
                    try {
                        do {
                            val event = awaitPointerEvent()
                            multi = multi || event.changes.size > 1
                            if (event.changes.any { it.isConsumed }) return@awaitEachGesture
                            if (event.changes.any { (it.position - down.position).getDistance() > viewConfiguration.touchSlop })
                                transformed = true
                            if (moving && transformed) {
                                snapping?.cancel()
                                targetSnap = null
                                val pan = event.calculatePan()
                                val resize = box && !multi && (hx != 0 || hy != 0)
                                val zoom = event.calculateZoom()
                                val width = if (resize) (config.boxWidthFraction + hx*pan.x/w).coerceIn(CameraLayoutMath.boxSizeRange)
                                    else if (box) config.boxWidthFraction * zoom else config.boxWidthFraction
                                val height = if (resize) (config.boxHeightFraction + hy*pan.y/h).coerceIn(CameraLayoutMath.boxSizeRange)
                                    else if (box) config.boxHeightFraction * zoom else config.boxHeightFraction
                                val dx = if (resize) hx*(width-config.boxWidthFraction)/2 else pan.x/w
                                val dy = if (resize) hy*(height-config.boxHeightFraction)/2 else pan.y/h
                                updateCamera(CameraLayoutMath.bounded(config.copy(
                                    centerX = config.centerX + dx, centerY = config.centerY + dy,
                                    boxWidthFraction = width, boxHeightFraction = height,
                                    radiusFraction = if (box) config.radiusFraction else config.radiusFraction * zoom,
                                    preset = CameraSnapPreset.CUSTOM, sizeBeforeExpansion = null), ratio), 0f)
                                event.changes.forEach { it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                    } finally {
                        if (moving && transformed) saveCamera(config)
                    }
                    if (!moving && !multi && !transformed && prefs.enableEdgeTapNavigation) {
                        if (down.position.x < w * .18f) latest(false)
                        else if (down.position.x > w * .82f) latest(true)
                    }
                }
            })
        }
        if (showDeck) VideoDeck(renderer, slide.id,
            Modifier.align(Alignment.BottomCenter).padding(bottom = 64.dp))
        Row(Modifier.align(Alignment.TopCenter).padding(horizontal = 8.dp, vertical = 4.dp)
            .widthIn(max = 520.dp).fillMaxWidth()
            .background(Color(0xCD13151B), MaterialTheme.shapes.extraLarge)
            .border(1.dp, Color.White.copy(.12f), MaterialTheme.shapes.extraLarge)
            .padding(horizontal = 4.dp),
            horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
            StageTextButton("Exit stage", exit) {
                Icon(Icons.Outlined.ChevronLeft, null, tint = Color.White)
                Text("Exit", color = Color.White)
            }
            Text("${if (count == 0) 0 else current + 1} / $count", color = Color.White,
                style = MaterialTheme.typography.labelLarge)
            var menu by remember { mutableStateOf(false) }
            Box(Modifier.weight(1f, fill = false)) {
                StageTextButton("Change slide transition", { menu = true }) {
                    Text(style.displayName, color = Color.White, maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
                DropdownMenu(menu,{menu=false}) { TransitionType.entries.forEach {
                    DropdownMenuItem(text={Text(it.displayName)},onClick={ style=it;menu=false })
                } }
            }
        }
        if (ink.drawing) {
            Column(Modifier.align(Alignment.BottomCenter).padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                if (showTimer || recording.running) {
                    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RecordingTimer(recording)
                            RecordingButtons(recording)
                        }
                    }
                }
                AnnotationToolbar(ink, Modifier)
            }
        }
        if (!ink.drawing) StageControlBar(sideControls, gutter, recording) {
            RecordingButtons(recording)
            StageIconButton("Draw behind camera", ink::toggle, enabled = slide != null) {
                Icon(Icons.Outlined.Edit, "Draw mode")
            }
            AudioButtons(mixer, !allowed || audio.isMicMuted, audio.isClipMuted, {
                if (!allowed) micLauncher.launch(micPermission)
                else changeAudio(audio.copy(isMicMuted = !audio.isMicMuted))
            }, { changeAudio(audio.copy(isClipMuted = !audio.isClipMuted)) })
            if (video) StageIconButton(if (deckVisible) "Hide video controls" else "Show video controls", { deckVisible = !deckVisible }) {
                Icon(Icons.Outlined.Movie, if (deckVisible) "Hide video controls" else "Show video controls")
            }
            if (active) {
                StageIconButton(if (config.isLocked) "Unlock camera position" else "Lock camera position", {
                    snapping?.cancel()
                    val locked = (targetSnap ?: config).copy(isLocked = !config.isLocked)
                    targetSnap = null
                    updateCamera(locked, if (locked.preset == CameraSnapPreset.FULL_SCREEN_CIRCLE) 1f else 0f)
                    saveCamera(config)
                }) {
                    Icon(if (config.isLocked) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                        if (config.isLocked) "Unlock camera" else "Lock camera")
                }
                Box {
                    StageIconButton("Choose camera position", { presets = true }, enabled = !config.isLocked) {
                        Icon(Icons.Outlined.GridView, "Camera positions")
                    }
                    DropdownMenu(presets, { presets = false }) {
                        CameraSnapPreset.entries.filter { it != CameraSnapPreset.CUSTOM }.forEach { preset ->
                            DropdownMenuItem({ Text(preset.name.lowercase().replace('_',' ').replaceFirstChar { it.uppercase() }) },
                                { presets = false; snap(preset) })
                        }
                    }
                }
            } else {
                StageTextButton("Enable camera", {
                    available = true
                    updateCamera(config.copy(isCameraEnabled = true))
                    saveCamera(config)
                    if (!granted) {
                        asked = true
                        launcher.launch(permission)
                    }
                }) { Text(if (available) "Enable camera" else "Retry camera") }
            }
            StageIconButton("Change camera style", { sheet = true }, enabled = targetSnap == null) { Icon(Icons.Outlined.Tune, "Camera style") }
        }
        RecordingOverlay(recording)
        error?.let { Text(it, color = Color.White) }
        if (video) VideoError(renderer, slide.id)
        if (sheet) ModalBottomSheet(onDismissRequest = { sheet = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.fillMaxWidth().fillMaxHeight(.45f).verticalScroll(rememberScrollState()).padding(16.dp)) {
                com.camstage.core.theme.CameraControls(config) { updated ->
                    snapping?.cancel()
                    if (updated.cameraLens != config.cameraLens || updated.isCameraEnabled != config.isCameraEnabled) {
                        available = true
                    }
                    val placed = CameraLayoutMath.placed(updated, ratio)
                    updateCamera(placed, if (placed.preset == CameraSnapPreset.FULL_SCREEN_CIRCLE) 1f else 0f)
                    saveCamera(config)
                }
            }
        }
    }
}

@Composable
private fun BoxScope.StageControlBar(side: Boolean, gutter: androidx.compose.ui.unit.Dp,
                                     recording: RecordingControls,
                                     content: @Composable () -> Unit) {
    val shape = MaterialTheme.shapes.extraLarge
    val bar = Modifier.align(if (side) Alignment.CenterEnd else Alignment.BottomCenter)
        .padding(8.dp)
        .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = .93f), shape)
        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        if (side) {
            Column(bar.widthIn(max = gutter - 16.dp).verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally) { content() }
        } else {
            Row(bar, verticalAlignment = Alignment.CenterVertically) {
                RecordingTimer(recording)
                Row(Modifier.weight(1f, fill = false).horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically) { content() }
            }
        }
    }
}
