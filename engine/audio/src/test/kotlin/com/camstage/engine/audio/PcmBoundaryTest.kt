package com.camstage.engine.audio

import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class PcmBoundaryTest {
    @Test fun completeFramesAtTwentyRateAndChannelCombinations() {
        for (rate in listOf(8000,22050,44100,48000,96000)) for (channels in listOf(1,2,6,8)) {
            val frames = rate / 10
            val data = ByteBuffer.allocate(frames * channels * 2).order(ByteOrder.nativeOrder())
            repeat(frames * channels) { data.putShort(1234) }
            data.flip()
            val ring = PcmRing()
            MonoConverter().convert(data,rate,channels,ring)
            val result = ShortArray(4801)
            ring.drain(result)
            assertTrue("rate=$rate channels=$channels",result.take(4800).all { it.toInt() == 1234 })
            assertEquals(0,result.last().toInt())
        }
    }

    @Test fun emptyAndSingleFrameUnderflowUsesSilence() {
        val converter = MonoConverter()
        val ring = PcmRing()
        converter.convert(ByteBuffer.allocate(0),48000,1,ring)
        converter.convert(ByteBuffer.wrap(byteArrayOf(0,7)),48000,1,ring)
        val out = ShortArray(3)
        ring.drain(out)
        assertArrayEquals(shortArrayOf(7,0,0),out)
    }
}
