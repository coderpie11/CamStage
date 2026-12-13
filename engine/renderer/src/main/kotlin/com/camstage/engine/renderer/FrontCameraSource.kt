package com.camstage.engine.renderer

import com.camstage.core.model.CameraLens
import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.GLES11Ext.GL_TEXTURE_EXTERNAL_OES
import android.opengl.GLES30.*
import android.os.Handler
import android.view.Surface
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.lifecycle.LifecycleOwner

/** Binding is main-thread confined. Each request owns its texture until CameraX returns it. */
internal class FrontCameraSource(
    private val context: Context,
    private val handler: Handler,
    private val redraw: () -> Unit,
) {
    private var provider: ProcessCameraProvider? = null
    @Volatile private var preview: Preview? = null
    var feed: Feed? = null
        private set

    fun bind(owner: LifecycleOwner?, rotation: Int, lens: CameraLens, unavailable: () -> Unit) {
        preview?.let { provider?.unbind(it) }
        preview = null
        handler.post { feed = null; redraw() }
        if (owner == null) return
        val useCase = Preview.Builder().setTargetRotation(rotation).build()
        preview = useCase
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (preview === useCase) {
                try {
                    val cameras = future.get()
                    provider = cameras
                    val choices = listOf(lens, if (lens == CameraLens.FRONT) CameraLens.BACK else CameraLens.FRONT)
                    for (actual in choices) {
                        val selector = if (actual == CameraLens.FRONT) CameraSelector.DEFAULT_FRONT_CAMERA
                            else CameraSelector.DEFAULT_BACK_CAMERA
                        if (!runCatching { cameras.hasCamera(selector) }.getOrDefault(false)) continue
                        useCase.setSurfaceProvider { request ->
                            if (!handler.post {
                                if (preview !== useCase) request.willNotProvideSurface()
                                else feed = Feed(request, rotation, lens, actual)
                            }) request.willNotProvideSurface()
                        }
                        try {
                            cameras.bindToLifecycle(owner, selector, useCase)
                            return@addListener
                        } catch (_: IllegalArgumentException) {
                            cameras.unbind(useCase)
                        }
                    }
                    preview = null
                    unavailable()
                } catch (_: Exception) {
                    preview = null
                    unavailable()
                }
            }
        }, context.mainExecutor)
    }

    inner class Feed(request: SurfaceRequest, private val displayRotation: Int,
                     val requestedLens: CameraLens, private val actualLens: CameraLens) {
        val mirror: Boolean
            get() = actualLens.needsHorizontalFlip(transform[0] * transform[5] - transform[1] * transform[4])
        val id = texture(GL_TEXTURE_EXTERNAL_OES)
        private val stream = SurfaceTexture(id)
        val transform = FloatArray(16)
        private var pending = false
        private var ready = false
        val size = request.resolution
        private var bufferRotation = 0
        private var hasCameraTransform = true
        private var transformationKnown = false
        // Camera2 normally supplies sensor orientation in the texture matrix.
        // Processed buffers instead carry a remaining clockwise rotation in CameraX.
        val rotation: Int
            get() = if (hasCameraTransform) displayRotation else (4 - bufferRotation / 90) % 4
        init {
            request.setTransformationInfoListener({ command -> handler.post(command) }) { info ->
                bufferRotation = info.rotationDegrees
                hasCameraTransform = info.hasCameraTransform()
                transformationKnown = true
                redraw()
            }
            stream.setDefaultBufferSize(size.width, size.height)
            stream.setOnFrameAvailableListener({
                if (feed === this) {
                    pending = true
                    redraw()
                }
            }, handler)
            val surface = Surface(stream)
            request.provideSurface(surface, context.mainExecutor) {
                request.clearTransformationInfoListener()
                surface.release()
                if (!handler.post {
                    if (feed === this) feed = null
                    stream.release()
                    glDeleteTextures(1, intArrayOf(id), 0)
                    redraw()
                }) stream.release()
            }
        }

        fun update(): Boolean {
            if (pending) {
                pending = false
                stream.updateTexImage()
                stream.getTransformMatrix(transform)
                ready = true
            }
            return ready && transformationKnown
        }
    }
}
