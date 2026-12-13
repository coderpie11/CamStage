package com.camstage.core.model

import kotlinx.serialization.Serializable

@Serializable
data class StagePreferences(
    val selectedTransition: TransitionType = TransitionType.DYNAMIC_ZOOM_PUNCH,
    val enableEdgeTapNavigation: Boolean = true,
    val enableVolumeKeyNavigation: Boolean = true,
    val cameraConfig: CameraOverlayConfig = CameraOverlayConfig(),
    val audioConfig: AudioMixerConfig = AudioMixerConfig(),
    val recordingConfig: RecordingConfig = RecordingConfig(),
)

data class StageNavigator(val count: Int, val index: Int = 0, val direction: Int = 0) {
    init {
        require(count >= 0 && index in 0..maxOf(0, count - 1))
    }
    fun next() = jumpTo(index + 1)
    fun previous() = jumpTo(index - 1)
    fun jumpTo(target: Int): StageNavigator {
        val destination = target.coerceIn(0, maxOf(0, count - 1))
        return if (destination == index) this else copy(index = destination, direction = destination.compareTo(index))
    }
}

object TransitionClock {
    fun progress(type: TransitionType, elapsedMs: Long): Float {
        if (type == TransitionType.CRISP_INSTANT_CUT) return 1f
        val t = elapsedMs.coerceIn(0, 250) / 250f
        return t * t * (3f - 2f * t)
    }
}

// Half extents in clip space. UV and pan use the editor's top-left origin.
data class SlideViewportMath(val halfWidth: Float, val halfHeight: Float, val panX: Float, val panY: Float) {
    fun u(x: Float) = (x - panX) / (2 * halfWidth) + .5f
    fun v(y: Float) = (y - panY) / (2 * halfHeight) + .5f
    companion object {
        fun fit(width: Int, height: Int, aspect: Float, config: SlideFillConfig): SlideViewportMath {
            val ratio = width.coerceAtLeast(1).toFloat() / height.coerceAtLeast(1) / (aspect.takeIf { it.isFinite() && it > 0f } ?: 1f)
            val zoom = config.mode == FillMode.ZOOM_PAN_FILL
            val scale = if (zoom) FillTransformMath.clampZoom(config.zoomScale) else 1f
            return SlideViewportMath(minOf(1f, ratio) * scale, minOf(1f, 1f / ratio) * scale,
                if (zoom) FillTransformMath.clampPan(config.panX) else 0f,
                if (zoom) FillTransformMath.clampPan(config.panY) else 0f)
        }
    }
}
