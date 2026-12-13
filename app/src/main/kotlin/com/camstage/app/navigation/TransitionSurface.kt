package com.camstage.app.navigation

import android.graphics.Bitmap
import android.opengl.GLSurfaceView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.camstage.app.di.AppContainer
import com.camstage.feature.settings.PreviewFrame

@Composable
internal fun TransitionSurface(container: AppContainer, slides: List<Bitmap>, frame: PreviewFrame) {
    val renderer = remember(slides) { container.createTransitionPreview(slides) }
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { context ->
            GLSurfaceView(context).apply {
                setEGLContextClientVersion(3)
                setRenderer(renderer)
                renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
            }
        },
        update = { view ->
            renderer.setFrame(frame.from, frame.to, frame.type, frame.direction, frame.progress)
            view.requestRender()
        },
        onRelease = { it.onPause() },
    )
}
