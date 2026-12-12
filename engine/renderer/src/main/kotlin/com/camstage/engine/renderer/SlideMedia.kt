package com.camstage.engine.renderer

import android.content.Context
import android.graphics.*
import android.graphics.drawable.*
import android.net.Uri
import android.opengl.GLES11Ext.GL_TEXTURE_EXTERNAL_OES
import android.opengl.GLES30.*
import android.opengl.GLUtils
import android.os.Handler
import android.view.Surface
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import com.camstage.core.model.*
import java.io.File

internal class SlideMedia(val item: SlideItem, file: File, context: Context, private val handler: Handler,
    private val invalidate: () -> Unit) : Drawable.Callback {
    private val tex = texture()
    private var bitmap: Bitmap? = null
    private var canvas: Canvas? = null
    private var animation: AnimatedImageDrawable? = null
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
    val isAnimated get() = animation != null
    val color get() = video?.color ?: tex
    init {
        try {
            if (item.mediaType == MediaType.VIDEO) {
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
                    playWhenReady=false
                    setVideoSurface(surface)
                    setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
                    prepare()
                }
            } else {
                val drawable = ImageDecoder.decodeDrawable(ImageDecoder.createSource(file)) { decoder,info,_ ->
                    decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
                    val factor=minOf(1f,1920f/maxOf(info.size.width,info.size.height))
                    decoder.setTargetSize(maxOf(1,(info.size.width*factor).toInt()),maxOf(1,(info.size.height*factor).toInt()))
                }
                val pixels = if (drawable is BitmapDrawable) drawable.bitmap else
                    Bitmap.createBitmap(drawable.intrinsicWidth, drawable.intrinsicHeight, Bitmap.Config.ARGB_8888)
                if (drawable !is BitmapDrawable) {
                    canvas=Canvas(pixels)
                    drawable.setBounds(0,0,pixels.width,pixels.height)
                    drawable.draw(canvas!!)
                }
                glBindTexture(GL_TEXTURE_2D,tex)
                GLUtils.texImage2D(GL_TEXTURE_2D,0,pixels,0)
                if (drawable is AnimatedImageDrawable) {
                    bitmap=pixels
                    animation=drawable
                    drawable.callback=this
                    drawable.repeatCount=AnimatedImageDrawable.REPEAT_INFINITE
                    drawable.setBounds(0,0,pixels.width,pixels.height)
                    drawable.start()
                    dirty=true
                } else pixels.recycle()
            }
        } catch (e: Throwable) { release(); throw e }
    }
    override fun invalidateDrawable(who: Drawable) { if (!closed) { dirty=true; invalidate() } }
    override fun scheduleDrawable(who: Drawable, what: Runnable, `when`: Long) { handler.postAtTime(what,who,`when`) }
    override fun unscheduleDrawable(who: Drawable, what: Runnable) { handler.removeCallbacks(what,who) }
    fun update() {
        if (!dirty && !isAnimated) return
        dirty=false
        stream?.let {
            it.updateTexImage(); it.getTransformMatrix(matrix); frameReady=true
            video!!.bind()
            oes!!.apply { use(); sampler("src",external,0,GL_TEXTURE_EXTERNAL_OES)
                glUniformMatrix4fv(loc("transform"),1,false,matrix,0); draw() }
        }
        animation?.let {
            bitmap!!.eraseColor(0); it.draw(canvas!!)
            glBindTexture(GL_TEXTURE_2D,tex); GLUtils.texSubImage2D(GL_TEXTURE_2D,0,0,0,bitmap!!)
        }
    }
    fun release() {
        closed=true
        animation?.let { it.stop(); it.callback=null; handler.removeCallbacksAndMessages(it) }
        bitmap?.recycle()
        player?.release(); surface?.release(); stream?.release(); oes?.release(); video?.release()
        glDeleteTextures(2,intArrayOf(tex,external),0)
    }
}
