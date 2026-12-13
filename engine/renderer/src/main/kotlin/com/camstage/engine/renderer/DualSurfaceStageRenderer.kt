package com.camstage.engine.renderer

import android.view.Surface
import com.camstage.core.model.AnnotationHistory
import com.camstage.core.model.AspectRatioPreset
import com.camstage.core.model.CameraOverlayConfig
import androidx.lifecycle.LifecycleOwner
import com.camstage.core.model.TransitionType

/**
 * Contract for the OpenGL ES 3.0 dual-surface renderer (Layers 1–3 only).
 * Preview and encoder InputSurface share the same EGL context without any Layer 4 UI overlays.
 * Full EGL + GLSL shader implementation begins in Phase 4.
 */
interface DualSurfaceStageRenderer {
    fun attachPreviewSurface(surface: Surface, width: Int, height: Int)
    fun detachPreviewSurface()
    fun attachEncoderSurface(surface: Surface, width: Int, height: Int)
    fun detachEncoderSurface()
    fun setAspectRatio(preset: AspectRatioPreset)
    fun setActiveTransition(transitionType: TransitionType)
    fun showSlide(item: com.camstage.core.model.SlideItem, file: java.io.File, direction: Int, ink: AnnotationHistory = AnnotationHistory())
    fun setAnnotations(slideId: String, ink: AnnotationHistory)
    fun mergedSlide(slideId: String, ready: (android.graphics.Bitmap?) -> Unit)
    fun setEncoderSurface(surface: Surface?, width: Int, height: Int) {
        if (surface == null) detachEncoderSurface() else attachEncoderSurface(surface,width,height)
    }
    fun setOverlayLayers(annotation: StageLayer?, camera: StageLayer?)
    fun bindCamera(owner: LifecycleOwner?, rotation: Int, unavailable: () -> Unit)
    fun cameraStyle(config: CameraOverlayConfig, backgroundFade: Float)
    fun toggleVideo(slideId: String)
    fun pauseVideo()
    val videoPlaybackState: kotlinx.coroutines.flow.StateFlow<com.camstage.core.model.VideoPlaybackState>
    fun seekVideoBy(deltaMs: Long)
    fun seekVideoTo(positionMs: Long)
    fun setClipMuted(muted: Boolean)
    fun setMuteSpeakerDuringRecording(muted: Boolean)
    fun release()
}
