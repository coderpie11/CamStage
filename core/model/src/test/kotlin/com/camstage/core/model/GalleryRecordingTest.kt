package com.camstage.core.model

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class GalleryRecordingTest {
    private val clip = GalleryRecording("content://media/1", "test.mp4",
        Instant.parse("2026-12-13T12:12:00Z").epochSecond, 504999, 1080, 1920, 12_750_000)

    @Test fun mediaStoreSecondsUseLocalDateAndTwelveHourTime() {
        assertEquals("Dec 13, 2026 • 5:42 PM", clip.timestamp(ZoneId.of("Asia/Kolkata")))
        assertEquals("Dec 14, 2026 • 1:12 AM", clip.timestamp(ZoneId.of("Pacific/Auckland")))
    }

    @Test fun durationKeepsElapsedMinutesAndTruncatesFractions() {
        assertEquals("08:24", clip.duration)
        assertEquals("60:01", clip.copy(durationMs = 3601000).duration)
        assertEquals("00:00", clip.copy(durationMs = -1).duration)
    }

    @Test fun decimalMegabytesRoundAndHandleTinyOrMissingFiles() {
        assertEquals("12.8 MB", clip.fileSize)
        assertEquals("<0.1 MB", clip.copy(sizeBytes = 3000).fileSize)
        assertEquals("—", clip.copy(sizeBytes = 0).fileSize)
    }

    @Test fun portraitResolutionKeepsWidthFirst() {
        assertEquals("1080 × 1920", clip.resolution)
        assertEquals("MP4", clip.copy(widthPx = 0).resolution)
    }
}
