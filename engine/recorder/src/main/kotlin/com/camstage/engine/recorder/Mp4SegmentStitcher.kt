package com.camstage.engine.recorder

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import com.camstage.core.model.RecordingDraft
import com.camstage.core.model.RecordingDraftStore
import java.io.FileDescriptor
import java.nio.ByteBuffer

/** Each track has its own origin, cumulative duration and monotonic guard. */
internal class SegmentTimeline {
    private var baseUs = 0L
    private var firstUs: Long? = null
    private var lastUs = -1L

    fun map(ptsUs: Long): Long {
        val origin = firstUs ?: ptsUs.also { firstUs = it }
        lastUs = maxOf(lastUs + 1, baseUs + (ptsUs - origin))
        return lastUs
    }

    fun advance(durationUs: Long) {
        check(firstUs != null && durationUs > 0) { "Empty recording track" }
        baseUs += durationUs
        firstUs = null
    }
}

/** Stream compressed access units directly into a pending MediaStore file. */
internal class Mp4SegmentStitcher(private val store: RecordingDraftStore) {
    private class Track(val mime: String, vararg val keys: String) {
        val timeline = SegmentTimeline()
        private var format: MediaFormat? = null
        var source = -1
        var output = -1

        fun select(extractor: MediaExtractor, muxer: MediaMuxer) {
            source = (0 until extractor.trackCount).first {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME) == mime
            }
            val next = extractor.getTrackFormat(source)
            val first = format
            if (first == null) {
                format = next
                output = muxer.addTrack(next)
            } else {
                check(keys.all { first.getInteger(it) == next.getInteger(it) } &&
                    listOf("csd-0", "csd-1").all { first.getByteBuffer(it) == next.getByteBuffer(it) }) {
                    "Recording codec changed. Draft retained."
                }
            }
            extractor.selectTrack(source)
        }
    }

    fun stitch(draft: RecordingDraft, destination: FileDescriptor) {
        val video = Track(MediaFormat.MIMETYPE_VIDEO_AVC, MediaFormat.KEY_WIDTH, MediaFormat.KEY_HEIGHT)
        val audio = Track(MediaFormat.MIMETYPE_AUDIO_AAC, MediaFormat.KEY_SAMPLE_RATE, MediaFormat.KEY_CHANNEL_COUNT)
        val info = MediaCodec.BufferInfo()
        var buffer = ByteBuffer.allocateDirect(512 * 1024)
        val muxer = MediaMuxer(destination, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try {
            for ((index, segment) in draft.segments.withIndex()) {
                val extractor = MediaExtractor()
                try {
                    extractor.setDataSource(store.segmentFile(draft.projectId, segment).absolutePath)
                    video.select(extractor, muxer)
                    audio.select(extractor, muxer)
                    if (index == 0) muxer.start()
                    var firstVideo = true
                    while (extractor.sampleTrackIndex >= 0) {
                        val track = if (extractor.sampleTrackIndex == video.source) video else audio
                        val sync = extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0
                        if (track === video && firstVideo) {
                            check(sync) { "Segment does not start with a keyframe" }
                            firstVideo = false
                        }
                        val size = extractor.sampleSize
                        check(size in 1..Int.MAX_VALUE.toLong())
                        if (size > buffer.capacity()) buffer = ByteBuffer.allocateDirect(size.toInt())
                        buffer.clear()
                        check(extractor.readSampleData(buffer, 0) == size.toInt())
                        info.set(0, size.toInt(), track.timeline.map(extractor.sampleTime),
                            if (sync) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                        muxer.writeSampleData(track.output, buffer, info)
                        if (!extractor.advance()) break
                    }
                    video.timeline.advance(segment.videoDurationUs)
                    audio.timeline.advance(segment.audioDurationUs)
                } finally {
                    extractor.release()
                }
            }
            muxer.stop()
        } finally {
            muxer.release()
        }
    }
}
