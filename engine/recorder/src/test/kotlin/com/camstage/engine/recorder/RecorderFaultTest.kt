package com.camstage.engine.recorder

import com.camstage.core.model.*
import com.camstage.core.model.RecordingState.*
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread

class RecorderFaultTest {
    @Test fun cancelAndStartHaveOnlyOneWinnerUnderRecorderLock() {
        repeat(40) {
            val session = RecordingSession()
            val start = session.prepare()!!
            val gate = CountDownLatch(1)
            val a = thread { gate.await(); synchronized(session) { session.startPrepared() } }
            val b = thread { gate.await(); synchronized(session) { session.cancelPreparation() } }
            gate.countDown()
            a.join()
            b.join()
            assertTrue(start.isCompleted)
            assertEquals(session.state == RECORDING, session.countdown === start)
        }
    }

    @Test fun backgroundDuringFinalizeCannotRestartOrDoubleStop() {
        val s = RecordingSession()
        s.prepare()
        assertTrue(s.startPrepared())
        repeat(500) {
            assertTrue(s.transition(PAUSED))
            assertTrue(s.transition(RECORDING))
        }
        assertTrue(s.transition(FINALIZING))
        s.cancelPreparation()
        assertFalse(s.transition(FINALIZING))
        assertNull(s.prepare())
        assertTrue(s.transition(IDLE))
    }

    @Test fun noSamplesDoesNotPublishAndOneFrameHasPositiveDuration() {
        SegmentWriter({ error("unexpected file") }, { error("unexpected commit") },30).use {
            assertThrows(IllegalStateException::class.java) { it.finish() }
        }
        assertThrows(IllegalArgumentException::class.java) { RecordingDraftSegment("seg_001.mp4",0,0,0) }
        assertEquals(33_333L, videoDurationUs(80_000, 80_000, 0, 30))
    }

    @Test fun lowEndEncoderRejectsBothFullHdRates() {
        val low = AvcDevice("limited", 1..3_000_000) { w,h,f -> w <= 1280 && h <= 720 && f <= 30 }
        val plan = encoderChoices(RecordingConfig(targetFps=60),AspectRatioPreset.LANDSCAPE_16_9,listOf(low),false).single()
        assertEquals(720,plan.config.resolutionPreset.shortEdge)
        assertEquals(30,plan.config.targetFps)
        assertEquals(3_000_000,plan.bitrate)
    }
}
