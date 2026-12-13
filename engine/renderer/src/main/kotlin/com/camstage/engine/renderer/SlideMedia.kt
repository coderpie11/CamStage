package com.camstage.engine.renderer

import android.content.Context
import android.graphics.*
import android.net.Uri
import android.opengl.GLES11Ext.GL_TEXTURE_EXTERNAL_OES
import android.opengl.GLES30.*
import android.opengl.GLUtils
import android.os.Handler
import android.view.Surface
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.exoplayer.ExoPlayer
import com.camstage.core.model.*
import java.io.File

internal class SlideMedia(val item: SlideItem, file: File, context: Context, private val handler: Handler,
    private val playback: (Boolean, String?) -> Unit,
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
    fun pause() { player?.pause() }
    fun toggle() {
        player?.run {
            if (playbackState == Player.STATE_ENDED) {
                seekTo(0)
                play()
            } else if (playWhenReady) pause() else play()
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
                player = ExoPlayer.Builder(context).setLooper(handler.looper).build().apply {
                    playWhenReady = false
                    repeatMode = Player.REPEAT_MODE_OFF
                    addListener(object : Player.Listener {
                        override fun onEvents(player: Player, events: Player.Events) {
                            if (!closed) playback(player.playWhenReady && player.playbackState != Player.STATE_ENDED,
                                player.playerError?.errorCodeName)
                        }
                        override fun onPlayerError(error: PlaybackException) {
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
        closed=true
        gif?.close()
        webp?.close()
        player?.release(); surface?.release(); stream?.release(); oes?.release(); video?.release()
        glDeleteTextures(2,intArrayOf(tex,external),0)
    }
}
