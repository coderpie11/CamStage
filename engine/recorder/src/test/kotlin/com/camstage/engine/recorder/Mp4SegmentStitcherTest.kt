package com.camstage.engine.recorder

import org.junit.Assert.*
import org.junit.Test

class Mp4SegmentStitcherTest {
    @Test fun remuxNormalizesOriginsAndOffsetsEachTrackIndependently() {
        val video = SegmentTimeline()
        val audio = SegmentTimeline()
        repeat(100) {
            assertEquals(it * 1_000_000L, video.map(8000))
            assertEquals(it * 1_000_000L + 33333, video.map(41333))
            assertEquals(it * 1_002_000L, audio.map(1100))
            assertEquals(it * 1_002_000L + 21333, audio.map(22433))
            video.advance(1_000_000)
            audio.advance(1_002_000)
        }
    }

    @Test fun equalOrRegressingTimestampsStayStrictlyMonotonicAcrossCuts() {
        val timeline = SegmentTimeline()
        assertEquals(0L, timeline.map(100))
        assertEquals(1L, timeline.map(100))
        assertEquals(2L, timeline.map(99))
        timeline.advance(2)
        assertEquals(3L, timeline.map(0))
    }

    @Test fun emptySegmentIsRejected() {
        assertThrows(IllegalStateException::class.java) { SegmentTimeline().advance(1) }
    }
}
