package com.camstage.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class RecordingTimeTest {
    @Test fun zeroAndNegative() {
        assertEquals("00:00:00.000", formatRecordingTime(0))
        assertEquals("00:00:00.000", formatRecordingTime(-1))
    }

    @Test fun subSecondPrecision() {
        assertEquals("00:00:00.007", formatRecordingTime(7))
        assertEquals("00:00:00.999", formatRecordingTime(999))
        assertEquals("00:00:01.000", formatRecordingTime(1000))
    }

    @Test fun rollsMinutesAndHours() {
        assertEquals("00:04:18.350", formatRecordingTime(258_350))
        assertEquals("00:59:59.999", formatRecordingTime(3_599_999))
        assertEquals("01:00:00.000", formatRecordingTime(3_600_000))
        assertEquals("24:00:00.001", formatRecordingTime(86_400_001))
    }

    @Test fun draftAndRepeatedPausesExcludeCountdownAndBreaks() {
        val clock = RecordingTimelineClock(0)
        val draftMs = 3_599_900L
        fun display(ms: Long) = formatRecordingTime(draftMs + clock.elapsedRecordingMs(ms * 1_000_000))
        clock.pause(0)
        assertEquals("00:59:59.900", display(3000))
        clock.resume(3_000_000_000)
        clock.pause(3_100_000_000)
        assertEquals("01:00:00.000", display(9000))
        clock.resume(9_000_000_000)
        clock.pause(9_123_000_000)
        assertEquals("01:00:00.123", display(12000))
        clock.resume(12_000_000_000)
        assertEquals("01:00:00.125", display(12002))
    }
}
