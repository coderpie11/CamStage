package com.camstage.engine.renderer

import android.content.Context
import android.graphics.*
import android.net.Uri
import android.opengl.GLES11Ext.GL_TEXTURE_EXTERNAL_OES
import android.opengl.GLES30.*
import android.opengl.GLUtils
import android.os.Handler
import android.view.Surface
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.common.audio.AudioProcessor
import com.camstage.core.model.*
import java.io.File

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal class SlideMedia(val item: SlideItem, file: File, context: Context, private val handler: Handler,
    processor: () -> AudioProcessor, muted: Boolean, voice: Boolean,
    private val flushClip: () -> Unit,
    private val playback: (Boolean) -> Unit,
    private val invalidate: () -> Unit) {
    private val tex = texture()
    private var webp: WebPFrames? = null
    private var gif: GifFrames? = null
    private var external = 0
    private var stream: SurfaceTexture? = null
    private var surface: Surface? = null
    private var player: ExoPlayer? = null
    private var video: StageCompositeFbo? = null
    private var oes: Program? = null
    private val matrix = FloatArray(16)
    private var dirty = false
    private var closed = false
    var frameReady = item.mediaType != MediaType.VIDEO
        private set
    var hasFrame = false
        private set
    val isAnimated get() = gif != null || webp != null
    val playing get() = player?.isPlaying == true
    private fun attributes(voice: Boolean) = if (voice) AudioAttributes.Builder()
        .setUsage(C.USAGE_VOICE_COMMUNICATION)
        .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
        .build() else AudioAttributes.DEFAULT

    fun setVoiceRouting(voice: Boolean) { player?.setAudioAttributes(attributes(voice), false) }

    // Flush the AudioTrack's decoder lookahead too, so after a tap reset both
    // speaker and digital PCM restart at the visible playhead.
    fun refreshClipAudio() {
        val p = player ?: return
        if (p.isPlaying) seek(p.currentPosition) else flushClip()
    }

    fun setMuted(value: Boolean) { player?.volume = if (value) 0f else 1f }
    fun state(): VideoPlaybackState {
        val p = player ?: return VideoPlaybackState()
        val duration = p.duration.takeIf { it > 0 } ?: item.durationMs.coerceAtLeast(0)
        return VideoPlaybackState(true, p.isPlaying, clampSeekPosition(p.currentPosition, duration),
            duration, item.id, p.playerError?.errorCodeName)
    }

    fun seek(position: Long) {
        val p = player ?: return
        val end = state().durationMs
        if (end <= 0) return
        // Keep an actual decodable frame at the endpoint, including while paused.
        flushClip()
        p.seekTo(clampSeekPosition(position, end - 1))
    }

    fun pause() { player?.pause() }
    fun toggle() {
        player?.run {
            if (playbackState == Player.STATE_ENDED) {
                seekTo(0)
                play()
            } else if (playWhenReady) pause() else {
                seek(currentPosition)
                play()
            }
        }
    }
    val color get() = video?.color ?: tex
    init {
        try {
            if (file.hasGifHeader()) {
                gif = GifFrames(file)
                frameReady = true
            } else if (file.hasAnimatedWebP()) {
                webp = WebPFrames(file)
                frameReady = true
            } else if (item.mediaType == MediaType.VIDEO) {
                val scale = minOf(1f,1920f/maxOf(1,item.widthPx,item.heightPx))
                video = StageCompositeFbo(maxOf(1,(item.widthPx*scale).toInt()),maxOf(1,(item.heightPx*scale).toInt()))
                glClearColor(0f,0f,0f,1f); glClear(GL_COLOR_BUFFER_BIT)
                oes = Program("""#version 300 es
#extension GL_OES_EGL_image_external_essl3 : require
precision highp float;
uniform samplerExternalOES src;
uniform mat4 transform;
in vec2 uv;
out vec4 color;
void main(){color=texture(src,(transform*vec4(uv.x,1.-uv.y,0,1)).xy);}
""")
                external = texture(GL_TEXTURE_EXTERNAL_OES)
                stream = SurfaceTexture(external).also {
                    it.setOnFrameAvailableListener({ if (!closed) { dirty=true; invalidate() } },handler)
                }
                surface = Surface(stream)
                val tap = processor()
                val factory = object : DefaultRenderersFactory(context) {
                    override fun buildAudioSink(context: Context, enableFloatOutput: Boolean,
                                                enableAudioTrackPlaybackParams: Boolean) =
                        DefaultAudioSink.Builder(context)
                            .setEnableFloatOutput(false)
                            .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                            .setAudioProcessors(arrayOf(tap))
                            .build()
                }
                player = ExoPlayer.Builder(context, factory).setLooper(handler.looper)
                    .setAudioAttributes(attributes(voice), false).build()
                player!!.apply {
                    volume = if (muted) 0f else 1f
                    playWhenReady = false
                    repeatMode = Player.REPEAT_MODE_OFF
                    addListener(object : Player.Listener {
                        override fun onEvents(player: Player, events: Player.Events) {
                            if (!closed) playback(player.isPlaying)
                        }
                        override fun onPlayerError(error: PlaybackException) {
                            if (closed) return
                            frameReady = true
                            invalidate()
                        }
                    })
                    setVideoSurface(surface)
                    setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
                    prepare()
                }
            } else {
                val pixels = ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder,info,_ ->
                    decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
                    val factor=minOf(1f,1920f/maxOf(info.size.width,info.size.height))
                    decoder.setTargetSize(maxOf(1,(info.size.width*factor).toInt()),maxOf(1,(info.size.height*factor).toInt()))
                }
                try {
                    glBindTexture(GL_TEXTURE_2D, tex)
                    GLUtils.texImage2D(GL_TEXTURE_2D, 0, pixels, 0)
                } finally { pixels.recycle() }
            }
        } catch (e: Throwable) { release(); throw e }
    }
    fun update() {
        gif?.update(tex)
        webp?.update(tex)
        if (video == null) hasFrame = true
        if (!dirty) return
        dirty=false
        stream?.let {
            it.updateTexImage(); it.getTransformMatrix(matrix); frameReady=true
            hasFrame = true
            video!!.bind()
            oes!!.apply { use(); sampler("src",external,0,GL_TEXTURE_EXTERNAL_OES)
                glUniformMatrix4fv(loc("transform"),1,false,matrix,0); draw() }
        }
    }
    fun release() {
        if (closed) return
        closed=true
        runCatching { gif?.close() }
        runCatching { webp?.close() }
        runCatching { player?.release() }
        runCatching { surface?.release() }
        runCatching { stream?.release() }
        oes?.release()
        video?.release()
        glDeleteTextures(2,intArrayOf(tex,external),0)
    }
}
