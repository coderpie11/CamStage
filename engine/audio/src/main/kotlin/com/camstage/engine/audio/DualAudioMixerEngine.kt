package com.camstage.engine.audio

import android.content.Context
import android.os.Process
import androidx.media3.common.audio.AudioProcessor
import com.camstage.core.model.AudioMixerConfig
import com.camstage.core.model.PcmAudioMixer
import com.camstage.core.model.PcmAudioMixer.FRAME
import com.camstage.core.model.PcmAudioMixer.RATE
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.locks.LockSupport

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class DualAudioMixerEngine(context: Context, initial: AudioMixerConfig) : AutoCloseable {
    private val capture = MicAudioCapturer(context.applicationContext)
    private val level = MutableStateFlow(0f)
    val micLevel: StateFlow<Float> = level
    @Volatile private var settings = initial
    @Volatile private var resumed = false
    @Volatile private var closed = false
    @Volatile private var mic: PcmRing? = null
    private val clip = ClipInput()
    @Volatile private var consumer: ((ShortArray, Int, Int, Long) -> Unit)? = null
    private val input = Thread(::captureLoop, "CamStage mic").apply { start() }
    private val mixer = Thread(::mixLoop, "CamStage mix").apply { start() }

    fun setConfig(config: AudioMixerConfig) {
        settings = config
        if (config.isMicMuted) level.value = 0f
        LockSupport.unpark(input)
    }

    fun setResumed(value: Boolean) {
        resumed = value
        if (!value) level.value = 0f
        LockSupport.unpark(input)
        LockSupport.unpark(mixer)
    }

    fun newClipProcessor(): AudioProcessor = clip.replace()
    fun setClipPlaying(value: Boolean) = clip.playing(value)
    fun flushClip() = clip.flush()

    /** Synchronous callback on the mixer thread. Copy the reusable mono frame if retaining it.
     * PTS uses the same monotonic time base as the renderer's EGL presentation timestamps. */
    fun setMixedPcmConsumer(consumer: ((pcm: ShortArray, sampleRate: Int, channels: Int, presentationTimeUs: Long) -> Unit)?) {
        this.consumer = consumer
    }

    private fun captureLoop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        val samples = ShortArray(FRAME)
        try {
            while (!closed) {
                val config = settings
                if (!resumed || config.isMicMuted || !capture.open(config.enableEchoCancellation)) {
                    LockSupport.parkNanos(500_000_000)
                    continue
                }
                val queue = PcmRing(FRAME * 4)
                mic = queue
                while (!closed && resumed && !settings.isMicMuted &&
                    config.enableEchoCancellation == settings.enableEchoCancellation) {
                    val count = capture.read(samples)
                    if (count < 0) break
                    if (count == 0) LockSupport.parkNanos(2_000_000)
                    for (i in 0 until count) queue.offer(samples[i])
                }
                mic = null
                capture.close()
            }
        } finally { capture.close() }
    }

    private fun mixLoop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        val voice = ShortArray(FRAME)
        val music = ShortArray(FRAME)
        val output = ShortArray(FRAME)
        val period = 20_000_000L
        var next = System.nanoTime()
        while (!closed) {
            if (!resumed) {
                LockSupport.park()
                next = System.nanoTime()
                continue
            }
            val wait = next - System.nanoTime()
            if (wait > 0) {
                LockSupport.parkNanos(wait)
                continue
            }
            mic?.drain(voice) ?: voice.fill(0)
            val sink = consumer
            val config = settings
            clip.drain(music, config.isClipMuted)
            level.value = if (config.isMicMuted) 0f else PcmAudioMixer.rms(voice)
            PcmAudioMixer.mix(voice, music, config, output)
            if (resumed && !closed && sink === consumer) sink?.invoke(output, RATE, 1, next / 1000)
            next += period
            if (System.nanoTime() - next > period) next = System.nanoTime()
        }
    }

    override fun close() {
        closed = true
        consumer = null
        LockSupport.unpark(input)
        LockSupport.unpark(mixer)
        input.join()
        mixer.join()
        clip.playing(false)
        level.value = 0f
    }
}
