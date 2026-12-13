package com.camstage.feature.stage

import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import kotlin.math.abs
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
    createRenderer: ((String)->Unit)->DualSurfaceStageRenderer, resolveFile: (String)->File,
    registerVolume: (((Boolean)->Unit)?)->Unit, exit: ()->Unit) {
    var error by remember { mutableStateOf<String?>(null) }
    val renderer = remember(project.id) { createRenderer { error=it } }
    val context = LocalContext.current
    val ink = remember(renderer) {
        StageAnnotations(project.aspectRatio, downloadSlide, renderer, context.applicationContext)
    }
    DisposableEffect(renderer) {
        onDispose {
            ink.exit()
            renderer.release()
        }
    }
    val count=project.slides.size
    var index by rememberSaveable(project.id) { mutableIntStateOf(0) }
    var direction by remember { mutableIntStateOf(1) }
    val current=index.coerceIn(0,maxOf(0,count-1))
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
    var playing by remember(slide?.id) { mutableStateOf(false) }
    DisposableEffect(renderer, slide?.id) {
        renderer.playbackListener { id, value, failure ->
            if (id == slide?.id) {
                playing = value
                if (failure != null) error = failure
            }
        }
        onDispose { renderer.playbackListener(null) }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { renderer.pauseVideo() }
    LaunchedEffect(renderer, slide) {
        error = null
        if (slide != null) ink.show(slide, resolveFile(slide.relativeMediaPath), direction)
    }
    val ratio = aspect.widthRatio.toFloat() / aspect.heightRatio
    val owner = LocalLifecycleOwner.current
    val rotation = LocalView.current.display?.rotation ?: 0
    val permission = android.Manifest.permission.CAMERA
    var granted by remember { mutableStateOf(context.checkSelfPermission(permission) == 0) }
    var available by remember { mutableStateOf(true) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    var asked by rememberSaveable { mutableStateOf(false) }
    var config by remember(project.id) { mutableStateOf(CameraLayoutMath.bounded(prefs.cameraConfig, ratio)) }
    var fade by remember { mutableFloatStateOf(if (config.preset == CameraSnapPreset.FULL_SCREEN_CIRCLE) 1f else 0f) }
    var targetSnap by remember { mutableStateOf<CameraOverlayConfig?>(null) }
    var snapping by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val active = granted && available && config.enabled
    LaunchedEffect(config.enabled) {
        if (config.enabled && !granted && !asked) {
            asked = true
            launcher.launch(permission)
        }
    }
    DisposableEffect(renderer, active, owner, rotation) {
        if (active) renderer.bindCamera(owner, rotation) { available = false }
        onDispose { if (active) renderer.bindCamera(null, rotation) {} }
    }
    LaunchedEffect(renderer, config, fade) { renderer.cameraStyle(config, fade) }
    fun snap(preset: CameraSnapPreset) {
        snapping?.cancel()
        val from = config
        val target = CameraLayoutMath.presetTarget(preset, ratio, config)
        val initialFade = fade
        val targetFade = if (preset == CameraSnapPreset.FULL_SCREEN_CIRCLE) 1f else 0f
        targetSnap = target
        saveCamera(target)
        snapping = scope.launch {
            animate(0f, 1f, animationSpec = tween(220, easing = LinearOutSlowInEasing)) { t, _ ->
                config = CameraLayoutMath.lerpConfig(from, target, t)
                fade = initialFade + (targetFade - initialFade) * t
            }
            targetSnap = null
        }
    }
    var sheet by remember { mutableStateOf(false) }
    var presets by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Color.Black),contentAlignment=Alignment.Center) {
        Box(Modifier.aspectRatio(aspect.widthRatio.toFloat()/aspect.heightRatio)) {
            AndroidView(factory={ context -> SurfaceView(context).apply {
                holder.addCallback(object: SurfaceHolder.Callback {
                    override fun surfaceCreated(holder:SurfaceHolder) = Unit
                    override fun surfaceChanged(holder:SurfaceHolder,format:Int,width:Int,height:Int) =
                        renderer.attachPreviewSurface(holder.surface,width,height)
                    override fun surfaceDestroyed(holder:SurfaceHolder) = renderer.detachPreviewSurface()
                })
            } },modifier=Modifier.fillMaxSize())
            if (!ink.drawing && active && !config.isLocked && config.polygonSides == 4) {
                Canvas(Modifier.fillMaxSize()) {
                    for (i in -1..1) for (j in -1..1) {
                        if (i == 0 && j == 0) continue
                        val point = Offset((config.centerX + i * config.boxWidthFraction / 2) * size.width,
                            (config.centerY + j * config.boxHeightFraction / 2) * size.height)
                        drawCircle(Color.Black.copy(alpha = .55f), 5.dp.toPx(), point)
                        drawCircle(Color.White.copy(alpha = .9f), 3.dp.toPx(), point)
                    }
                }
            }
            // Decide ownership on first contact and keep it for the entire gesture.
            if (ink.drawing && slide != null) DrawingSurface(ink, slide.id)
            else Box(Modifier.fillMaxSize().pointerInput(active, config.isLocked, prefs.enableEdgeTapNavigation, ratio) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val w = size.width.toFloat()
                    val h = size.height.toFloat()
                    val moving = active && !config.isLocked && CameraLayoutMath.isPointInsideCamera(
                        down.position.x / w, down.position.y / h, config, ratio)
                    val box = moving && config.polygonSides == 4
                    val grip = 18.dp.toPx()
                    fun handleSide(delta: Float, halfSize: Float): Int = when {
                        abs(delta) < halfSize * .5f -> 0
                        abs(delta) < halfSize - grip -> 0
                        delta > 0 -> 1
                        else -> -1
                    }
                    val hx = handleSide(down.position.x - config.centerX*w, config.boxWidthFraction*w/2)
                    val hy = handleSide(down.position.y - config.centerY*h, config.boxHeightFraction*h/2)
                    var transformed = false
                    var multi = false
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
                            val width = if (resize) (config.boxWidthFraction + hx*pan.x/w).coerceIn(.16f, .92f)
                                else if (box) config.boxWidthFraction * zoom else config.boxWidthFraction
                            val height = if (resize) (config.boxHeightFraction + hy*pan.y/h).coerceIn(.16f, .92f)
                                else if (box) config.boxHeightFraction * zoom else config.boxHeightFraction
                            val dx = if (resize) hx*(width-config.boxWidthFraction)/2 else pan.x/w
                            val dy = if (resize) hy*(height-config.boxHeightFraction)/2 else pan.y/h
                            config = CameraLayoutMath.bounded(config.copy(
                                centerX = config.centerX + dx, centerY = config.centerY + dy,
                                boxWidthFraction = width, boxHeightFraction = height,
                                radiusFraction = if (box) config.radiusFraction else config.radiusFraction * zoom,
                                preset = CameraSnapPreset.CUSTOM), ratio)
                            fade = 0f
                            event.changes.forEach { it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                    if (moving && transformed) saveCamera(config)
                    if (!moving && !multi && !transformed && prefs.enableEdgeTapNavigation) {
                        if (down.position.x < w * .18f) latest(false)
                        else if (down.position.x > w * .82f) latest(true)
                    }
                }
            })
        }
        Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().background(Color.Black.copy(alpha=.55f)).padding(horizontal=8.dp),
            horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
            TextButton(exit) { Text("‹ Exit",color=Color.White) }
            Text("${if (count == 0) 0 else current + 1} / $count",color=Color.White)
            var menu by remember { mutableStateOf(false) }
            Box {
                TextButton({menu=true}) { Text(style.displayName,color=Color.White) }
                DropdownMenu(menu,{menu=false}) { TransitionType.entries.forEach {
                    DropdownMenuItem(text={Text(it.displayName)},onClick={ style=it;menu=false })
                } }
            }
        }
        if (ink.drawing) {
            AnnotationToolbar(ink, Modifier.align(Alignment.BottomCenter).padding(6.dp))
        }
        if (!ink.drawing) Row(Modifier.align(Alignment.BottomCenter).padding(8.dp)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = .86f), MaterialTheme.shapes.large),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(ink::toggle, enabled = slide != null) {
                Icon(Icons.Outlined.Edit, "Draw mode")
            }
            if (slide?.mediaType == MediaType.VIDEO) {
                IconButton({ renderer.toggleVideo(slide.id) }) {
                    Icon(if (playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                        if (playing) "Pause" else "Play")
                }
            }
            if (active) {
                IconButton({
                    snapping?.cancel()
                    config = (targetSnap ?: config).copy(isLocked = !config.isLocked)
                    targetSnap = null
                    fade = if (config.preset == CameraSnapPreset.FULL_SCREEN_CIRCLE) 1f else 0f
                    saveCamera(config)
                }) {
                    Icon(if (config.isLocked) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                        if (config.isLocked) "Unlock camera" else "Lock camera")
                }
                Box {
                    IconButton({ presets = true }, enabled = !config.isLocked) {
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
                TextButton({
                    available = true
                    config = config.copy(enabled = true)
                    saveCamera(config)
                    if (!granted) {
                        asked = true
                        launcher.launch(permission)
                    }
                }) { Text(if (available) "Enable camera" else "Retry camera") }
            }
            IconButton({ sheet = true }, enabled = targetSnap == null) { Icon(Icons.Outlined.Tune, "Camera style") }
        }
        error?.let { Text(it, color = Color.White) }
        if (sheet) ModalBottomSheet(onDismissRequest = { sheet = false }) {
            Column(Modifier.fillMaxWidth().fillMaxHeight(.45f).verticalScroll(rememberScrollState()).padding(16.dp)) {
                com.camstage.core.theme.CameraControls(config) { updated ->
                    snapping?.cancel()
                    config = CameraLayoutMath.bounded(updated, ratio)
                    saveCamera(config)
                }
            }
        }
    }
}
