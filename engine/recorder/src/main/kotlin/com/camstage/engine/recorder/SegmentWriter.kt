package com.camstage.engine.recorder

import android.media.MediaCodec
import android.media.MediaFormat
import android.media.MediaMuxer
import com.camstage.core.model.RecordingDraftSegment
import java.io.File
import java.nio.ByteBuffer

internal fun videoDurationUs(first: Long, last: Long, delta: Long, fps: Int): Long =
    last - first + (delta.takeIf { it > 0 } ?: (1_000_000L / fps))

/** Rotate the container at sync frames without restarting either codec. Only a
 * closed, two-track MP4 can become reachable from the atomic draft manifest. */
internal class SegmentWriter(
    private val nextFile: () -> File,
    private val commit: (RecordingDraftSegment) -> Unit,
    private val fps: Int,
) : AutoCloseable {
    private class Track {
        lateinit var format: MediaFormat
        val ready get() = ::format.isInitialized
        var id = -1
        var first = -1L
        var last = -1L
        var delta = 0L

        fun register(muxer: MediaMuxer) {
            id = muxer.addTrack(format)
            first = -1
            last = -1
            delta = 0
        }
    }
    private val video = Track()
    private val audio = Track()
    private var file: File? = null
    private var muxer: MediaMuxer? = null
    private data class Pending(val video: Boolean, val data: ByteBuffer, val info: MediaCodec.BufferInfo)
    private val pending = ArrayDeque<Pending>()
    private val audioAhead = ArrayDeque<Pending>()
    private var cutUs: Long? = null
    private val checkpointUs = 5_000_000L

    fun register(isVideo: Boolean, format: MediaFormat) {
        val track = if (isVideo) video else audio
        check(!track.ready)
        track.format = format
        if (video.ready && audio.ready) {
            open()
            flushPending()
        }
    }

    private fun open() {
        val target = nextFile()
        file = target
        val output = MediaMuxer(target.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        muxer = output
        video.register(output)
        audio.register(output)
        output.start()
    }

    private fun enqueue(queue: ArrayDeque<Pending>, video: Boolean, data: ByteBuffer, info: MediaCodec.BufferInfo) {
        check(queue.size < 512) { "Waiting for recording tracks" }
        val copy = ByteBuffer.allocateDirect(info.size)
        data.position(info.offset)
        data.limit(info.offset + info.size)
        copy.put(data).flip()
        queue.addLast(Pending(video, copy, MediaCodec.BufferInfo().apply {
            set(0, info.size, info.presentationTimeUs, info.flags)
        }))
    }

    fun write(isVideo: Boolean, data: ByteBuffer, info: MediaCodec.BufferInfo) {
        if (muxer == null) {
            enqueue(pending, isVideo, data, info)
            return
        }
        val pts = info.presentationTimeUs
        // The encoders can report output in either order. Near a checkpoint,
        // retain speculative AAC until we know which side of the keyframe it falls on.
        if (!isVideo && cutUs == null && video.first >= 0 && pts - video.first >= checkpointUs &&
            pts > video.last) {
            enqueue(audioAhead, false, data, info)
            return
        }
        if (isVideo && cutUs == null) {
            while (audioAhead.isNotEmpty() && audioAhead.first().info.presentationTimeUs < pts) {
                val sample = audioAhead.removeFirst()
                output(false, sample.data, sample.info)
            }
            if (video.first >= 0 && audio.first >= 0 && pts - video.first >= checkpointUs &&
                info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME != 0) {
                cutUs = pts
            }
        }
        // If the video leads instead, hold the new GOP until its first audio unit.
        val cut = cutUs
        if (cut != null) {
            if (isVideo) enqueue(pending, true, data, info)
            val audioPts = audioAhead.firstOrNull()?.info?.presentationTimeUs ?: if (isVideo) return else pts
            if (audioPts >= cut) {
                seal(cut - video.first, audioPts - audio.first)
                open()
                cutUs = null
                flushPending()
            }
            if (isVideo) return
        }
        output(isVideo, data, info)
    }

    private fun flushPending() {
        for (queue in listOf(pending, audioAhead)) {
            while (queue.isNotEmpty()) {
                val sample = queue.removeFirst()
                output(sample.video, sample.data, sample.info)
            }
        }
    }

    private fun output(isVideo: Boolean, data: ByteBuffer, info: MediaCodec.BufferInfo) {
        val track = if (isVideo) video else audio
        val pts = info.presentationTimeUs
        if (track.first < 0) track.first = pts
        if (track.last >= 0) track.delta = pts - track.last
        track.last = pts
        info.presentationTimeUs = pts - track.first
        checkNotNull(muxer).writeSampleData(track.id, data, info)
    }

    private fun seal(videoUs: Long, audioUs: Long) {
        val output = checkNotNull(muxer)
        output.stop()
        output.release()
        muxer = null
        val segment = RecordingDraftSegment(checkNotNull(file).name, videoUs, videoUs, audioUs)
        commit(segment)
        file = null
    }

    fun finish() {
        check(muxer != null) { "Recording too short" }
        flushPending()
        check(video.first >= 0 && audio.first >= 0) { "Recording too short" }
        // AAC-LC produces 1024-sample access units at 48 kHz.
        seal(videoDurationUs(video.first, video.last, video.delta, fps),
            audio.last - audio.first + 1_024_000_000L / 48_000)
    }

    override fun close() {
        runCatching { muxer?.release() }
        file?.delete()
    }
}
