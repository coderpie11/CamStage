package com.camstage.engine.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import java.nio.ByteOrder
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer

class ClipPcmTest {
    private val mono = AudioProcessor.AudioFormat(48000, 1, C.ENCODING_PCM_16BIT)

    @Test fun pipelineMayPollForOutputBeforeFirstDecodedSample() {
        val pipeline = androidx.media3.common.audio.AudioProcessingPipeline(
            com.google.common.collect.ImmutableList.of(ClipPcmAudioProcessor()))
        pipeline.configure(mono)
        pipeline.flush()
        assertFalse(pipeline.output.hasRemaining())
        pipeline.queueEndOfStream()
        assertTrue(pipeline.isEnded)
        pipeline.reset()
    }

    @Test fun emptyBufferBeforeFirstSampleIsANoOp() {
        val tap = ClipPcmAudioProcessor()
        tap.configure(mono)
        tap.flush()
        tap.queueInput(AudioProcessor.EMPTY_BUFFER)
        assertFalse(tap.output.hasRemaining())
    }

    @Test fun digitalTapPreservesSpeakerAndDropsQueuedAudioOnSeek() {
        val tap = ClipPcmAudioProcessor()
        val format = AudioProcessor.AudioFormat(48000, 1, C.ENCODING_PCM_16BIT)
        assertEquals(format, tap.configure(format))
        tap.flush()
        val input = ByteBuffer.allocateDirect(6).order(ByteOrder.nativeOrder())
        input.putShort(120).putShort(-500).putShort(31000).flip()
        tap.queueInput(input)
        assertFalse(input.hasRemaining())
        val speakers = ShortArray(3)
        tap.output.asShortBuffer().get(speakers)
        assertArrayEquals(shortArrayOf(120,-500,31000), speakers)
        val mix = ShortArray(2)
        tap.drain(mix, muted = false)
        assertArrayEquals(shortArrayOf(120,-500), mix)
        tap.flush()
        tap.drain(mix, muted = false)
        assertArrayEquals(ShortArray(2), mix)
        tap.reset()
    }

    @Test fun unsupportedFormatDoesNotActivateAndResetClearsState() {
        val tap = ClipPcmAudioProcessor()
        assertFalse(tap.isActive)
        val unsupported = AudioProcessor.AudioFormat(44100, 2, C.ENCODING_PCM_FLOAT)
        assertSame(AudioProcessor.AudioFormat.NOT_SET, tap.configure(unsupported))
        assertFalse(tap.isActive)
        assertEquals(mono, tap.configure(mono))
        assertTrue(tap.isActive)
        tap.flush()
        tap.queueInput(ByteBuffer.wrap(byteArrayOf(1, 2)))
        tap.reset()
        assertFalse(tap.isActive)
        assertFalse(tap.output.hasRemaining())
        val samples = ShortArray(1) { 99 }
        tap.drain(samples, false)
        assertEquals(0, samples.first().toInt())
        tap.configure(mono)
        tap.flush()
        tap.queueInput(AudioProcessor.EMPTY_BUFFER)
        assertFalse(tap.output.hasRemaining())
    }

    @Test fun slicedReadOnlyBufferPreservesOnlyRemainingBytesAndOutputOrder() {
        val tap = ClipPcmAudioProcessor()
        tap.configure(mono)
        tap.flush()
        for (count in listOf(16, 4, 2)) {
            val bytes = ByteArray(20) { (it * 13).toByte() }
            val input = ByteBuffer.wrap(bytes).asReadOnlyBuffer()
            input.position(2)
            input.limit(count + 2)
            tap.queueInput(input)
            assertEquals(count + 2, input.position())
            assertEquals(count + 2, input.limit())
            val output = tap.output
            assertEquals(ByteOrder.nativeOrder(), output.order())
            assertEquals(0, output.position())
            assertEquals(count, output.limit())
            assertArrayEquals(bytes.copyOfRange(2, count + 2), ByteArray(count).also { output.get(it) })
        }
    }

    @Test fun muteDrainsWithoutReplayingStaleSamples() {
        val tap = ClipPcmAudioProcessor()
        tap.configure(mono)
        tap.flush()
        val data = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder())
        data.putShort(120).putShort(31000).flip()
        tap.queueInput(data)
        val out = ShortArray(1)
        tap.drain(out, true)
        assertEquals(0, out[0].toInt())
        tap.drain(out, false)
        assertEquals(31000, out[0].toInt())
        assertEquals(120, tap.output.short.toInt())
    }

    @Test fun pipelineRetainsMonoStereoAndSurroundFrames() {
        for (channels in listOf(1, 2, 6, 8)) {
            val tap = ClipPcmAudioProcessor()
            val pipeline = androidx.media3.common.audio.AudioProcessingPipeline(
                com.google.common.collect.ImmutableList.of(tap))
            val format = AudioProcessor.AudioFormat(48000, channels, C.ENCODING_PCM_16BIT)
            assertEquals(format, pipeline.configure(format))
            pipeline.flush()
            val data = ByteBuffer.allocateDirect(channels * 2).order(ByteOrder.nativeOrder())
            repeat(channels) { data.putShort(420) }
            data.flip()
            pipeline.queueInput(data)
            val output = pipeline.output
            repeat(channels) { assertEquals(420, output.short.toInt()) }
            val samples = ShortArray(1)
            tap.drain(samples, false)
            assertEquals(420, samples.single().toInt())
            pipeline.queueEndOfStream()
            assertTrue(pipeline.isEnded)
            pipeline.reset()
        }
    }

    @Test fun boundedWrapAndSilence() {
        val ring = PcmRing(3)
        for (i in 1..4) ring.offer(i.toShort())
        val out = ShortArray(2)
        ring.drain(out)
        assertArrayEquals(shortArrayOf(1,2),out)
        ring.offer(5)
        ring.drain(out)
        assertArrayEquals(shortArrayOf(3,5),out)
        ring.drain(out)
        assertArrayEquals(ShortArray(2),out)
    }

    @Test fun stereoDownmix() {
        val ring = PcmRing()
        val data = ByteBuffer.allocate(8).putShort(30000).putShort(30000).putShort(-200).putShort(80)
        data.flip()
        MonoConverter().convert(data,48000,2,ring)
        val out = ShortArray(2)
        ring.drain(out)
        assertArrayEquals(shortArrayOf(30000,-60),out)
    }

    @Test fun fractionalPhaseAcrossBuffers() {
        val ring = PcmRing()
        val converter = MonoConverter()
        repeat(3) {
            val data = ByteBuffer.allocate(294)
            repeat(147) { data.putShort(100) }
            data.flip()
            converter.convert(data,44100,1,ring)
        }
        val out = ShortArray(481)
        ring.drain(out)
        assertArrayEquals(ShortArray(481) { if (it < 480) 100 else 0 }, out)
    }
}
