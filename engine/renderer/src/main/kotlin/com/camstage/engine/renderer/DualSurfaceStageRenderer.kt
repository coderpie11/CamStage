package com.camstage.engine.renderer

import android.view.Surface
import com.camstage.core.model.AspectRatioPreset
import com.camstage.core.model.CameraBorderConfig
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
    fun setCameraBorder(config: CameraBorderConfig)
    fun release()
}
