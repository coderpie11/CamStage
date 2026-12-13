package com.camstage.engine.recorder

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.view.Surface
import com.camstage.core.model.PcmAudioMixer
import com.camstage.core.model.RecordingConfig
import com.camstage.core.model.AspectRatioPreset
import java.nio.ByteOrder

/** One worker owns both codec drains and all muxer calls. */
internal class CodecPipeline : AutoCloseable {
    lateinit var writer: SegmentWriter
    val inputSurface get() = checkNotNull(surface)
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
    private fun audioEncoder(format: MediaFormat): MediaCodec {
        val mime = checkNotNull(format.getString(MediaFormat.KEY_MIME))
        val candidates = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
            .filter { it.isEncoder && !it.isAlias &&
                it.supportedTypes.any { type -> type.equals(mime, true) } }
            .sortedByDescending { it.isHardwareAccelerated }
        var failure: Exception? = null
        for (info in candidates) {
            var codec: MediaCodec? = null
            try {
                codec = MediaCodec.createByCodecName(info.name)
                codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                return codec
            } catch (e: Exception) {
                failure = e
                runCatching { codec?.release() }
            }
        }
        throw IllegalStateException("AAC encoder unavailable", failure)
    }

    private fun hardware(): List<AvcDevice> = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
        .filter { it.isEncoder && !it.isAlias && it.isHardwareAccelerated }
        .mapNotNull { info ->
            runCatching {
                val caps = info.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC)
                if (MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface !in caps.colorFormats) return@mapNotNull null
                val video = checkNotNull(caps.videoCapabilities)
                AvcDevice(info.name, video.bitrateRange.lower..video.bitrateRange.upper) { w,h,fps ->
                    runCatching {
                        video.isSizeSupported(w,h) && video.areSizeAndRateSupported(w,h,fps.toDouble())
                    }.getOrDefault(false)
                }
            }.getOrNull()
        }

    private fun tryVideo(choice: EncoderChoice, aspect: AspectRatioPreset): Boolean {
        val config = choice.config
        val (width,height) = config.dimensions(aspect)
        val avc = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, choice.bitrate)
            setInteger(MediaFormat.KEY_FRAME_RATE, config.targetFps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0)
        }
        // Some vendor codecs reject advertised formats only during configure/start.
        var codec: MediaCodec? = null
        var input: Surface? = null
        try {
            codec = MediaCodec.createByCodecName(choice.name)
            codec.configure(avc, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            input = codec.createInputSurface()
            codec.start()
            video.codec = codec
            surface = input
            return true
        } catch (_: Exception) {
            runCatching { input?.release() }
            runCatching { codec?.release() }
            return false
        }
    }

    fun start(config: RecordingConfig, aspect: AspectRatioPreset, continuing: Boolean): EncoderChoice {
        val choice = encoderChoices(config, aspect, hardware(), continuing).firstOrNull { tryVideo(it, aspect) }
            ?: error(if (continuing) "Cannot resume at this quality. Save your existing draft first."
                else "No compatible hardware H.264 encoder is available. You can still present slides.")
        val aac = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, PcmAudioMixer.RATE, 1).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, config.audioBitrateKbps * 1000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, PcmAudioMixer.FRAME * 2)
        }
        audio.codec = audioEncoder(aac)
        audio.codec.start()
        return choice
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
        runCatching { surface?.release() }
        if (::writer.isInitialized) writer.close()
    }
}
