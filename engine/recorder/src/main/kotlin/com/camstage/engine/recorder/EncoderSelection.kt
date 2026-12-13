package com.camstage.engine.recorder

import com.camstage.core.model.*

internal data class AvcDevice(val name: String, val bitrate: IntRange,
    val supports: (width: Int, height: Int, fps: Int) -> Boolean)

internal data class EncoderChoice(val name: String, val config: RecordingConfig, val bitrate: Int)

// Exhaust all hardware at each quality before reducing resolution. Keep a
// continued draft's dimensions and cadence fixed for lossless stitching.
internal fun encoderChoices(request: RecordingConfig, aspect: AspectRatioPreset,
    devices: List<AvcDevice>, continuing: Boolean): List<EncoderChoice> = buildList {
    val presets = linkedSetOf(request)
    if (!continuing) {
        presets += request.copy(targetFps = 30)
        presets += request.copy(resolutionPreset = RecordingResolution.HD_720P, targetFps = 30)
    }
    val desired = request.videoBitrateMbps * 1_000_000
    for (config in presets) {
        val (w,h) = config.dimensions(aspect)
        val compatible = devices.mapNotNull { device ->
            if (device.bitrate.isEmpty() || !device.supports(w,h,config.targetFps)) return@mapNotNull null
            val rate = desired.coerceIn(device.bitrate)
            EncoderChoice(device.name, config.copy(videoBitrateMbps = (rate / 1_000_000).coerceIn(1,200)), rate)
        }
        addAll(compatible.sortedBy { kotlin.math.abs(it.bitrate - desired) })
    }
}
