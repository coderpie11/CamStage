package com.camstage.engine.recorder

import com.camstage.core.model.*
import com.camstage.core.model.RecordingState.*
import org.junit.Assert.*
import org.junit.Test
import kotlinx.coroutines.runBlocking

class RecordingSessionTest {
    @Test fun preparationDoesNotRecordBeforeZeroAndStartIsOneShot() = runBlocking {
        val session = RecordingSession()
        val start = session.prepare()!!
        assertEquals(IDLE, session.state)
        assertFalse(start.isCompleted)
        assertNull(session.prepare())
        assertTrue(session.startPrepared())
        session.cancelPreparation()
        assertTrue(start.await())
        assertEquals(RECORDING, session.state)
        assertFalse(session.startPrepared())
        assertTrue(session.transition(FINALIZING))
        assertTrue(session.transition(IDLE))
        assertNull(session.countdown)
    }

    @Test fun cancellingReleasesWorkerAndIsolatesRapidRetry() = runBlocking {
        val session = RecordingSession()
        val first = session.prepare()!!
        session.cancelPreparation()
        assertFalse(session.startPrepared())
        val second = session.prepare()!!
        assertFalse(first.await())
        assertFalse(second.isCompleted)
        assertTrue(session.startPrepared())
        assertTrue(second.await())
    }

    @Test fun exactLandscapeAndPortraitDimensions() {
        for (resolution in RecordingResolution.entries) {
            val c = RecordingConfig(resolution)
            val (short,long) = if (resolution == RecordingResolution.HD_720P) 720 to 1280 else 1080 to 1920
            assertEquals(short to long, c.dimensions(AspectRatioPreset.PORTRAIT_9_16))
            assertEquals(long to short, c.dimensions(AspectRatioPreset.LANDSCAPE_16_9))
        }
    }

    @Test fun legalLifecycleAndDoubleStop() {
        val session = RecordingSession()
        assertEquals(IDLE,session.state)
        assertFalse(session.transition(PAUSED))
        for (state in listOf(RECORDING, PAUSED, RECORDING, FINALIZING, IDLE)) {
            assertTrue(session.transition(state))
            assertEquals(state,session.state)
            assertFalse(session.transition(state))
        }
    }

    @Test fun emergencyStopDuringPause() {
        val session = RecordingSession()
        assertTrue(session.transition(RECORDING))
        assertTrue(session.transition(PAUSED))
        assertTrue(session.transition(FINALIZING))
        assertFalse(session.transition(RECORDING))
        assertTrue(session.transition(IDLE))
    }

    @Test fun audioAlignmentNeverOverlapsOrResubmitsPartialTicks() {
        val alignment = AudioAlignment()
        val samples = ShortArray(960) { it.toShort() }
        val first = alignment.next(PcmBlock(samples, 15_000))!!
        assertEquals(0L, first.ptsUs)
        alignment.accept(first)
        assertNull(alignment.next(PcmBlock(samples, 19_999)))
        val afterGap = PcmBlock(samples, 42_000)
        val gap = alignment.next(afterGap)!!
        assertTrue(gap.padding)
        assertEquals(20_000L, gap.ptsUs)
        assertArrayEquals(ShortArray(960), gap.pcm)
        alignment.accept(gap)
        val next = alignment.next(afterGap)!!
        assertSame(samples, next.pcm)
        assertEquals(40_000L, next.ptsUs)
        alignment.accept(next)
        assertEquals(60_000L, alignment.endUs)
        assertNull(alignment.next(afterGap))
    }

    @Test fun mixedFramesStayAlignedAfterManyPauses() {
        val clock = RecordingTimelineClock(0)
        var wall = 0L
        repeat(200) { index ->
            for (track in RecordingTrack.entries)
                assertEquals(index * 20_000L, clock.presentationTimeUs(track,wall))
            wall += 20_000_000
            if (index % 5 == 0) {
                clock.pause(wall)
                wall += 15_000_000_000
                clock.resume(wall)
            }
        }
        assertEquals(4000L,clock.elapsedRecordingMs(wall))
    }
}
