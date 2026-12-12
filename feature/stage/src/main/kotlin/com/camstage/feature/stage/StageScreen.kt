package com.camstage.feature.stage

import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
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

@Composable
fun StageScreen(project: ProjectDocument, prefs: StagePreferences,
    createRenderer: ((String)->Unit)->DualSurfaceStageRenderer, resolveFile: (String)->File,
    registerVolume: (((Boolean)->Unit)?)->Unit, exit: ()->Unit) {
    var error by remember { mutableStateOf<String?>(null) }
    val renderer = remember(project.id) { createRenderer { error=it } }
    DisposableEffect(renderer) { onDispose { renderer.release() } }
    val count=project.slides.size
    var index by rememberSaveable(project.id) { mutableIntStateOf(0) }
    var direction by remember { mutableIntStateOf(1) }
    val current=index.coerceIn(0,maxOf(0,count-1))
    val navigate: (Boolean)->Unit = { forward ->
        val state=StageNavigator(count,index.coerceIn(0,maxOf(0,count-1)))
        val target=if(forward)state.next() else state.previous()
        if(target!=state){ direction=target.direction; index=target.index }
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
    LaunchedEffect(renderer,slide) { slide?.let { renderer.showSlide(it,resolveFile(it.relativeMediaPath),direction) } }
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
            if(prefs.enableEdgeTapNavigation) Box(Modifier.fillMaxSize().pointerInput(Unit){
                detectTapGestures { if(it.x<size.width*.18f) latest(false) else if(it.x>size.width*.82f) latest(true) }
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
        (error ?: if(count==0)"No slides" else null)?.let { Text(it,color=Color.White) }
    }
}
