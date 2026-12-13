package com.camstage.engine.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder.AudioSource
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AudioEffect
import android.media.audiofx.NoiseSuppressor
import com.camstage.core.model.PcmAudioMixer.FRAME
import com.camstage.core.model.PcmAudioMixer.RATE

/** Owned only by the capture worker. Non-blocking reads permit prompt mute and shutdown. */
internal class MicAudioCapturer(private val context: Context) : AutoCloseable {
    private var recorder: AudioRecord? = null
    private val effects = mutableListOf<AudioEffect>()

    private fun enable(create: () -> AudioEffect?) {
        runCatching {
            create()?.let {
                effects.add(it)
                it.enabled = true
            }
        }
    }

    fun open(echo: Boolean): Boolean {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            return false
        val mono = AudioFormat.CHANNEL_IN_MONO
        val pcm = AudioFormat.ENCODING_PCM_16BIT
        val sources = if (echo) listOf(AudioSource.VOICE_COMMUNICATION, AudioSource.MIC) else listOf(AudioSource.MIC)
        for (source in sources) {
            try {
                val size = maxOf(FRAME * 8, AudioRecord.getMinBufferSize(RATE, mono, pcm))
                val input = AudioRecord(source, RATE, mono, pcm, size)
                recorder = input
                check(input.state == AudioRecord.STATE_INITIALIZED)
                if (echo) {
                    enable { if (AcousticEchoCanceler.isAvailable()) AcousticEchoCanceler.create(input.audioSessionId) else null }
                    enable { if (NoiseSuppressor.isAvailable()) NoiseSuppressor.create(input.audioSessionId) else null }
                }
                input.startRecording()
                check(input.recordingState == AudioRecord.RECORDSTATE_RECORDING)
                return true
            } catch (_: RuntimeException) { close() }
        }
        return false
    }

    fun read(samples: ShortArray): Int = try {
        recorder?.read(samples, 0, samples.size, AudioRecord.READ_NON_BLOCKING) ?: -1
    } catch (_: RuntimeException) { -1 }

    override fun close() {
        recorder?.let { runCatching { it.stop() } }
        effects.forEach { runCatching { it.release() } }
        effects.clear()
        runCatching { recorder?.release() }
        recorder = null
    }
}
