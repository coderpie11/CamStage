package com.camstage.engine.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import com.camstage.core.model.PcmAudioMixer.RATE
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Single writer and single reader. Publish after copying, never wait on the playback thread. */
internal class PcmRing(capacity: Int = RATE * 2) {
    private val data = ShortArray(capacity)
    @Volatile private var written = 0L
    @Volatile private var read = 0L

    fun offer(sample: Short) {
        val index = written
        if (index - read >= data.size) return
        data[(index % data.size).toInt()] = sample
        written = index + 1
    }

    fun drain(out: ShortArray) {
        var cursor = read
        val count = minOf(out.size.toLong(), written - cursor).toInt()
        for (i in 0 until count) out[i] = data[(cursor++ % data.size).toInt()]
        read = cursor
        out.fill(0, count)
    }
}

/** Carry the fractional sample position across arbitrary decoder buffer boundaries. */
internal class MonoConverter {
    private var phase = 0
    private var previous = 0
    private var initialized = false

    fun convert(input: ByteBuffer, rate: Int, channels: Int, ring: PcmRing) {
        while (input.remaining() >= channels * 2) {
            var sum = 0
            repeat(channels) { sum += input.short.toInt() }
            val current = sum / channels
            val last = if (initialized) previous else current
            initialized = true
            phase += RATE
            while (phase >= rate) {
                phase -= rate
                ring.offer((current + (last - current).toLong() * phase / RATE).toShort())
            }
            previous = current
        }
    }
}

/** Leave the speaker stream byte-for-byte intact. Flush swaps queues on seek or reconfiguration. */
internal class ClipPcmAudioProcessor : BaseAudioProcessor() {
    @Volatile private var ring = PcmRing()
    private var converter = MonoConverter()

    // BaseAudioProcessor derives isActive from the pending format. Only flush commits it.
    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat =
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT &&
            inputAudioFormat.sampleRate > 0 && inputAudioFormat.channelCount > 0) inputAudioFormat
        else AudioFormat.NOT_SET

    override fun onFlush() {
        // BaseAudioProcessor.reset() also calls flush before clearing both format fields.
        converter = MonoConverter()
        ring = PcmRing()
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val count = inputBuffer.remaining()
        // Pipeline.getOutput() polls with EMPTY_BUFFER, also the base class's initial output.
        // Even a zero-byte put into the same buffer throws IllegalArgumentException.
        if (count == 0 || hasPendingOutput()) return
        val output = replaceOutputBuffer(count).order(ByteOrder.nativeOrder())
        output.put(inputBuffer)
        output.flip()
        val format = inputAudioFormat
        if (format.encoding == C.ENCODING_PCM_16BIT && format.sampleRate > 0 && format.channelCount > 0) {
            converter.convert(output.duplicate().order(ByteOrder.nativeOrder()),
                format.sampleRate, format.channelCount, ring)
        }
    }

    // Mute at presentation time, not decode time. Advance through queued samples even while muted.
    fun drain(out: ShortArray, muted: Boolean) {
        ring.drain(out)
        if (muted) out.fill(0)
    }
}
