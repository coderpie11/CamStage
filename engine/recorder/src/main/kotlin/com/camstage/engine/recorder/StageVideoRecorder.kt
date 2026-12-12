package com.camstage.engine.recorder

import com.camstage.core.model.AspectRatioPreset
import com.camstage.core.model.RecordingQuality
import java.io.File

enum class RecorderState {
    IDLE,
    COUNTDOWN,
    RECORDING,
    PAUSED,
    STOPPING,
}

/**
 * Contract for hardware MediaCodec (H.264 + AAC) + MediaMuxer recorder with PTS pause-offset stitching.
 * Full implementation begins in Phase 8.
 */
interface StageVideoRecorder {
    val state: RecorderState
    fun startRecording(
        outputFile: File,
        aspectRatio: AspectRatioPreset,
        quality: RecordingQuality,
    )
    fun pauseRecording()
    fun resumeRecording()
    fun stopRecording()
}
