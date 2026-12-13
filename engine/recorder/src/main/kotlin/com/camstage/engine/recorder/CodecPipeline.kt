package com.camstage.engine.recorder

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.view.Surface
import com.camstage.core.model.PcmAudioMixer
import com.camstage.core.model.RecordingConfig
import java.nio.ByteOrder

/** One worker owns both codec drains and all muxer calls. */
internal class CodecPipeline(private val writer: SegmentWriter) : AutoCloseable {
    private class Track {
        lateinit var codec: MediaCodec
        val info = MediaCodec.BufferInfo()
        var ended = false
        var lastUs = -1L
        fun release() {
            if (::codec.isInitialized) {
                runCatching { codec.stop() }
                runCatching { codec.release() }
            }
        }
    }
    private val video = Track()
    private val audio = Track()
    private var surface: Surface? = null
    private fun encoder(format: MediaFormat, requireHardware: Boolean): MediaCodec {
        val mime = checkNotNull(format.getString(MediaFormat.KEY_MIME))
        val candidates = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
            .filter { it.isEncoder && !it.isAlias && (!requireHardware || it.isHardwareAccelerated) &&
                it.supportedTypes.any { type -> type.equals(mime, true) } }
            .sortedByDescending { it.isHardwareAccelerated }
        if (requireHardware && candidates.isEmpty()) error("This device has no hardware AVC encoder")
        var failure: Exception? = null
        for (info in candidates) {
            var codec: MediaCodec? = null
            try {
                codec = MediaCodec.createByCodecName(info.name)
                codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                return codec
            } catch (e: Exception) {
                failure = e
                codec?.release()
            }
        }
        throw IllegalStateException(if (requireHardware) "Hardware AVC unavailable at this quality. Try 720p at 30 fps."
            else "AAC encoder unavailable", failure)
    }

    fun start(config: RecordingConfig, width: Int, height: Int): Surface {
        val avc = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, config.videoBitrateMbps * 1_000_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, config.targetFps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
        }
        val aac = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, PcmAudioMixer.RATE, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, config.audioBitrateKbps * 1000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, PcmAudioMixer.FRAME * 2)
        }
        video.codec = encoder(avc, requireHardware = true)
        surface = video.codec.createInputSurface()
        audio.codec = encoder(aac, requireHardware = false)
        video.codec.start()
        audio.codec.start()
        return checkNotNull(surface)
    }

    private fun drain(track: Track) {
        repeat(32) {
            if (track.ended) return
            val info = track.info
            val index = track.codec.dequeueOutputBuffer(info, 0)
            when {
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> writer.register(track === video, track.codec.outputFormat)
                index < 0 -> return
                else -> try {
                    if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                        info.presentationTimeUs = maxOf(track.lastUs + 1, info.presentationTimeUs)
                        track.lastUs = info.presentationTimeUs
                        writer.write(track === video, checkNotNull(track.codec.getOutputBuffer(index)), info)
                    }
                    track.ended = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                } finally { track.codec.releaseOutputBuffer(index, false) }
            }
        }
    }

    fun drain() {
        drain(video)
        drain(audio)
    }

    fun feed(block: PcmBlock): Boolean {
        val index = audio.codec.dequeueInputBuffer(0)
        if (index < 0) return false
        val buffer = checkNotNull(audio.codec.getInputBuffer(index))
        buffer.clear()
        buffer.order(ByteOrder.nativeOrder()).asShortBuffer().put(block.pcm)
        audio.codec.queueInputBuffer(index, 0, block.pcm.size * 2, block.ptsUs, 0)
        return true
    }

    fun finish(audioEndUs: Long) {
        video.codec.signalEndOfInputStream()
        val deadline = System.nanoTime() + 10_000_000_000L
        var sent = false
        while (!video.ended || !audio.ended) {
            check(System.nanoTime() < deadline) { "Encoder did not finish" }
            drain()
            if (!sent) {
                val index = audio.codec.dequeueInputBuffer(1000)
                if (index >= 0) {
                    audio.codec.queueInputBuffer(index, 0, 0, audioEndUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    sent = true
                }
            }
            Thread.sleep(2)
        }
        writer.finish()
    }

    override fun close() {
        video.release()
        audio.release()
        surface?.release()
        writer.close()
    }
}
