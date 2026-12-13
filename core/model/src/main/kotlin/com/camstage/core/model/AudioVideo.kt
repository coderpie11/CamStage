package com.camstage.core.model

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt
import kotlin.math.sqrt

@Serializable
data class AudioMixerConfig(
    val isMicMuted: Boolean = false,
    val isClipMuted: Boolean = false,
    val micGain: Float = 1f,
    val clipGain: Float = 1f,
    val enableEchoCancellation: Boolean = true,
    val muteSpeakerDuringRecording: Boolean = false,
) {
    init { require(micGain in 0f..2f && clipGain in 0f..2f) }
}

data class VideoPlaybackState(
    val isVideoSlide: Boolean = false,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val slideId: String? = null,
    val error: String? = null,
)

fun clampSeekPosition(targetMs: Long, durationMs: Long) = targetMs.coerceIn(0L, durationMs.coerceAtLeast(0))

fun seekDelta(currentMs: Long, deltaMs: Long, durationMs: Long): Long {
    val end = durationMs.coerceAtLeast(0)
    val current = clampSeekPosition(currentMs, end)
    return current + deltaMs.coerceIn(-current, end - current)
}

fun formatDurationMs(ms: Long): String {
    val seconds = ms.coerceAtLeast(0) / 1000
    return (seconds / 60).toString().padStart(2, '0') + ":" + (seconds % 60).toString().padStart(2, '0')
}

object PcmAudioMixer {
    const val RATE = 48000
    const val FRAME = RATE / 50

    fun mix(mic: ShortArray, clip: ShortArray, config: AudioMixerConfig,
            output: ShortArray = ShortArray(mic.size)): ShortArray {
        require(mic.size == clip.size && mic.size == output.size)
        val a = if (config.isMicMuted) 0f else config.micGain
        val b = if (config.isClipMuted) 0f else config.clipGain
        for (i in output.indices) {
            output[i] = (mic[i] * a + clip[i] * b).roundToInt().coerceIn(-32768, 32767).toShort()
        }
        return output
    }

    fun rms(samples: ShortArray): Float {
        if (samples.isEmpty()) return 0f
        var sum = 0.0
        for (s in samples) sum += s.toDouble() * s
        return (sqrt(sum / samples.size) / 32768.0).toFloat()
    }
}
