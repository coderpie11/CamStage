package com.camstage.core.model

import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class RecordingDraftTest {
    @Test fun appendAndRoundTripPreserveQualitySlideAndSubmillisecondCarry() {
        val draft = RecordingDraft("p", StageAspectRatio.LANDSCAPE_16_9,
            RecordingConfig(RecordingResolution.HD_720P, 60, 12, 128), emptyList(), 0, 0, 1)
            .append(RecordingDraftSegment("seg_001.mp4", 1000600, 1000600, 999000), 2, 10)
            .append(RecordingDraftSegment("seg_002.mp4", 2000700, 2000000, 2000700), 5, 20)
        assertEquals(3001L, draft.totalElapsedMs)
        assertEquals(5, draft.lastSlideIndex)
        assertEquals(draft, Json.decodeFromString(RecordingDraft.serializer(),
            Json.encodeToString(RecordingDraft.serializer(), draft)))
        assertThrows(IllegalArgumentException::class.java) { draft.append(draft.segments.first(), 1, 50) }
    }

    @Test fun refuseUnsafeSegmentNamesAndEmptyTracks() {
        for (name in listOf("../seg_001.mp4", "/seg_123.mp4", "draft.json"))
            assertThrows(IllegalArgumentException::class.java) { RecordingDraftSegment(name, 1, 1, 1) }
        assertThrows(IllegalArgumentException::class.java) { RecordingDraftSegment("seg_001.mp4", 1, 0, 1) }
    }
}
