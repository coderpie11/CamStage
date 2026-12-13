package com.camstage.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class RecordingResolution(val shortEdge: Int) { HD_720P(720), HD_1080P(1080) }

@Serializable
data class RecordingConfig(
    val resolutionPreset: RecordingResolution = RecordingResolution.HD_1080P,
    val targetFps: Int = 30,
    val videoBitrateMbps: Int = 10,
    val audioBitrateKbps: Int = 160,
) {
    init {
        require(targetFps == 30 || targetFps == 60)
        require(videoBitrateMbps in 1..200 && audioBitrateKbps in 1..512)
    }
}

enum class RecordingState { IDLE, RECORDING, PAUSED, FINALIZING }

data class RecordingStatus(
    val state: RecordingState = RecordingState.IDLE,
    val elapsedMs: Long = 0,
    val lastSavedLabel: String? = null,
    val errorMessage: String? = null,
)

enum class RecordingTrack { VIDEO, AUDIO }

/** Both producers use System.nanoTime. Ignore late callbacks from an earlier active interval. */
class RecordingTimelineClock(val startTimeNs: Long = System.nanoTime()) {
    var pausedDurationNs = 0L
        private set
    var pauseStartedNs: Long? = null
        private set
    private var intervalStart = startTimeNs
    private val last = LongArray(RecordingTrack.entries.size) { -1L }

    @Synchronized fun pause(nowNs: Long = System.nanoTime()) {
        if (pauseStartedNs == null) pauseStartedNs = maxOf(intervalStart, nowNs)
    }

    @Synchronized fun resume(nowNs: Long = System.nanoTime()) {
        val since = pauseStartedNs ?: return
        intervalStart = maxOf(since, nowNs)
        pausedDurationNs += intervalStart - since
        pauseStartedNs = null
    }

    @Synchronized fun elapsedRecordingMs(nowNs: Long = System.nanoTime()) =
        ((pauseStartedNs ?: nowNs) - startTimeNs - pausedDurationNs).coerceAtLeast(0) / 1_000_000

    @Synchronized fun presentationTimeUs(track: RecordingTrack, nowNs: Long): Long? {
        if (pauseStartedNs != null || nowNs < intervalStart) return null
        val pts = (nowNs - startTimeNs - pausedDurationNs) / 1000
        val index = track.ordinal
        last[index] = maxOf(pts, last[index] + 1)
        return last[index]
    }

    @Synchronized fun isPaused() = pauseStartedNs != null
}
