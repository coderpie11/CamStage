package com.camstage.core.model

import com.camstage.core.model.RecordingTrack.*
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class RecordingTest {
    @Test fun legacyDefaultsAndRoundTrip() {
        val old = Json.decodeFromString<StagePreferences>("{}")
        assertEquals(RecordingConfig(), old.recordingConfig)
        val updated = old.copy(recordingConfig = RecordingConfig(RecordingResolution.HD_720P,60,8,128))
        assertEquals(updated, Json.decodeFromString<StagePreferences>(Json.encodeToString(updated)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidRate() { RecordingConfig(targetFps = 45) }

    @Test fun gapRemovedFromBothTracksAndTimer() {
        val clock = RecordingTimelineClock(1_000_000_000)
        for (track in RecordingTrack.entries) assertEquals(980_000L, clock.presentationTimeUs(track,1_980_000_000))
        clock.pause(2_000_000_000)
        clock.pause(3_000_000_000)
        assertEquals(1000L, clock.elapsedRecordingMs(10_000_000_000))
        for (track in RecordingTrack.entries) assertNull(clock.presentationTimeUs(track,8_000_000_000))
        clock.resume(17_000_000_000)
        assertEquals(15_000_000_000L, clock.pausedDurationNs)
        for (track in RecordingTrack.entries) {
            assertNull(clock.presentationTimeUs(track,16_999_999_999))
            assertEquals(1_000_000L, clock.presentationTimeUs(track,17_000_000_000))
        }
        assertEquals(1020L, clock.elapsedRecordingMs(17_020_000_000))
    }

    @Test fun strictlyIncreasingPerTrackEvenOnDuplicateOrLateCallback() {
        val c = RecordingTimelineClock(1000)
        assertNull(c.presentationTimeUs(VIDEO,999))
        assertEquals(0L,c.presentationTimeUs(VIDEO,1000))
        assertEquals(1L,c.presentationTimeUs(VIDEO,1001))
        assertEquals(2L,c.presentationTimeUs(VIDEO,1000))
        assertEquals(0L,c.presentationTimeUs(AUDIO,1000))
    }

    @Test fun repeatedPausesAccumulateAtNanosecondPrecision() {
        val c = RecordingTimelineClock(0)
        c.pause(1001)
        c.resume(2502)
        c.resume(5000)
        c.pause(5502)
        c.resume(7001)
        assertEquals(3000L,c.pausedDurationNs)
        assertEquals(5L,c.presentationTimeUs(AUDIO,8000))
    }

    @Test fun cameraHandlesScaleExactlyWithMasterBlit() {
        val camera = CameraOverlayConfig(polygonSides=4,centerX=.5f,centerY=.5f,
            boxWidthFraction=1f,boxHeightFraction=.7f)
        val master = CameraLayoutMath.stageViewportRect(camera,1080f,1920f)
        val ui = CameraLayoutMath.stageViewportRect(camera,393f,699f)
        for ((i,j) in CameraBoxPixels.handles) {
            assertEquals(master.handleX(i)/1080, ui.handleX(i)/393, .00001f)
            assertEquals(master.handleY(j)/1920, ui.handleY(j)/699, .00001f)
            assertEquals(i to j,ui.hit(ui.handleX(i),ui.handleY(j),22f))
        }
        assertNull(ui.hit(ui.x,ui.y,22f))
    }

    @Test fun countdownEndsAtDeadlineEvenWhenTicksAreLate() {
        val timer = RecordingCountdown(8000)
        assertEquals(3, timer.digit(8000))
        assertEquals(2, timer.digit(9028))
        assertEquals(972L, timer.untilNextTickMs(9028))
        assertEquals(1, timer.digit(10999))
        assertEquals(1L, timer.untilNextTickMs(10999))
        assertEquals(0, timer.digit(11000))
        assertEquals(0L, timer.untilNextTickMs(11000))
        assertEquals(0, timer.digit(11048))
    }
}
