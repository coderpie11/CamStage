package com.camstage.core.model

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class GalleryRecording(
    val contentUri: String,
    val fileName: String,
    val addedSeconds: Long,
    val durationMs: Long,
    val widthPx: Int,
    val heightPx: Int,
    val sizeBytes: Long,
) {
    val duration get() = formatDurationMs(durationMs)
    val resolution get() = if (widthPx > 0 && heightPx > 0) "$widthPx × $heightPx" else "MP4"

    fun timestamp(zone: ZoneId = ZoneId.systemDefault()): String =
        dateFormat.withZone(zone).format(Instant.ofEpochSecond(addedSeconds))

    val fileSize: String get() = when {
        sizeBytes <= 0 -> "—"
        sizeBytes < 100_000 -> "<0.1 MB"
        else -> String.format(Locale.US, "%.1f MB", sizeBytes / 1_000_000.0)
    }

    private companion object {
        val dateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, uuuu • h:mm a", Locale.US)
    }
}
