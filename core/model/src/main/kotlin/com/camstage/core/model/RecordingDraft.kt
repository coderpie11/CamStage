package com.camstage.core.model

import kotlinx.serialization.Serializable
import java.io.File

typealias StageAspectRatio = AspectRatioPreset

@Serializable
data class RecordingDraftSegment(
    val fileName: String,
    val durationUs: Long,
    val videoDurationUs: Long,
    val audioDurationUs: Long,
) {
    init {
        require(fileName.matches(Regex("seg_[0-9]{3,}\\.mp4")))
        require(videoDurationUs > 0 && audioDurationUs > 0 && durationUs > 0)
    }
}

@Serializable
data class RecordingDraft(
    val projectId: String,
    val aspectRatio: StageAspectRatio,
    val config: RecordingConfig,
    val segments: List<RecordingDraftSegment>,
    val totalElapsedMs: Long,
    val lastSlideIndex: Int,
    val updatedAtEpochMs: Long,
) {
    init {
        require(projectId.isNotBlank() && totalElapsedMs >= 0 && lastSlideIndex >= 0)
        require(segments.distinctBy { it.fileName }.size == segments.size)
    }

    fun append(segment: RecordingDraftSegment, slideIndex: Int, nowMs: Long): RecordingDraft {
        val updated = segments + segment
        return copy(segments = updated, totalElapsedMs = updated.sumOf { it.durationUs } / 1000,
            lastSlideIndex = slideIndex, updatedAtEpochMs = nowMs)
    }
}

/** Synchronous private-vault operations, called on a recording or IO worker. */
interface RecordingDraftStore {
    fun loadDraft(projectId: String): RecordingDraft?
    fun saveDraft(draft: RecordingDraft)
    fun nextSegmentFile(projectId: String): File
    fun segmentFile(projectId: String, segment: RecordingDraftSegment): File
    fun deleteDraft(projectId: String)
}
