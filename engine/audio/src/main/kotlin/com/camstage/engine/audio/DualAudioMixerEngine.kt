package com.camstage.engine.audio

/**
 * Contract for the zero-echo dual audio engine:
 * AudioRecord (AcousticEchoCanceler) + internal Media3 AudioProcessor PCM tap + lock-free PCM mixer.
 * Full implementation begins in Phase 7.
 */
interface DualAudioMixerEngine {
    fun setMicMuted(muted: Boolean)
    fun setClipMuted(muted: Boolean)
    fun setMuteSpeakerDuringRecording(muted: Boolean)
    fun startCapture()
    fun stopCapture()
    fun release()
}
