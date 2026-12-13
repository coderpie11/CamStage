package com.camstage.engine.renderer

import android.view.Surface
import com.camstage.core.model.CameraLens
import com.camstage.core.model.RecordingTimelineClock
import com.camstage.core.model.AnnotationHistory
import com.camstage.core.model.AspectRatioPreset
import com.camstage.core.model.CameraOverlayConfig
import androidx.lifecycle.LifecycleOwner
import com.camstage.core.model.TransitionType

/**
 * Contract for the OpenGL ES 3.0 dual-surface renderer (Layers 1–3 only).
 * Preview and encoder InputSurface share the same EGL context without any Layer 4 UI overlays.
 */
interface DualSurfaceStageRenderer {
    fun attachPreviewSurface(surface: Surface, width: Int, height: Int)
    fun detachPreviewSurface()
    fun attachRecordingSurface(surface: Surface, width: Int, height: Int,
                               onFrameRendered: (presentationTimeNs: Long) -> Unit) =
        attachRecordingSurface(surface, width, height, RecordingTimelineClock(), 30, {}, onFrameRendered)
    fun attachRecordingSurface(surface: Surface, width: Int, height: Int,
                               clock: RecordingTimelineClock, fps: Int, onFailure: (String) -> Unit,
                               onFrameRendered: (presentationTimeNs: Long) -> Unit)
    fun detachRecordingSurface()
    fun requestRecordingFrame()
    fun setAspectRatio(preset: AspectRatioPreset)
    fun setActiveTransition(transitionType: TransitionType)
    fun showSlide(item: com.camstage.core.model.SlideItem, file: java.io.File, direction: Int, ink: AnnotationHistory = AnnotationHistory())
    fun setAnnotations(slideId: String, ink: AnnotationHistory)
    fun mergedSlide(slideId: String, ready: (android.graphics.Bitmap?) -> Unit)
    fun setOverlayLayers(annotation: StageLayer?, camera: StageLayer?)
    fun bindCamera(owner: LifecycleOwner?, rotation: Int, lens: CameraLens, unavailable: () -> Unit)
    fun setDrawMode(drawing: Boolean)
    fun cameraStyle(config: CameraOverlayConfig, backgroundFade: Float)
    fun toggleVideo(slideId: String)
    fun pauseVideo()
    val videoPlaybackState: kotlinx.coroutines.flow.StateFlow<com.camstage.core.model.VideoPlaybackState>
    fun seekVideoBy(deltaMs: Long)
    fun seekVideoTo(positionMs: Long)
    fun setMicLive(live: Boolean)
    fun refreshClipAudio()
    fun setClipMuted(muted: Boolean)
    fun setMuteSpeakerDuringRecording(muted: Boolean)
    fun release()
}
