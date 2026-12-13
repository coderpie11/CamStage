package com.camstage.engine.renderer

import android.content.Context
import android.opengl.*
import android.opengl.GLES30.*
import android.os.*
import android.view.Surface
import com.camstage.core.model.*
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.atomic.AtomicBoolean

/** Called on the GL thread with the composite framebuffer bound. */
fun interface StageLayer { fun render(width: Int, height: Int, timestampNs: Long) }

internal class StageGlThread : HandlerThread("CamStage GL")

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class DualSurfaceStageRendererImpl(
    private val context: Context,
    private val processor: () -> androidx.media3.common.audio.AudioProcessor,
    private val flushClip: () -> Unit,
    private val clipPlaying: (Boolean) -> Unit,
    private val onError: (String) -> Unit,
) : DualSurfaceStageRenderer {
    private val thread = StageGlThread().apply { start() }
    private val handler = Handler(thread.looper)
    private val main = Handler(Looper.getMainLooper())
    private lateinit var egl: EglCore
    private lateinit var fill: Program
    private lateinit var blur: Program
    private lateinit var blend: Program
    private data class Output(val window: EGLSurface,val width:Int,val height:Int)
    private var preview: Output? = null
    private var encoder: Output? = null
    private var composite: StageCompositeFbo? = null
    private var from: StageCompositeFbo? = null
    private var to: StageCompositeFbo? = null
    private var horizontal: StageCompositeFbo? = null
    private var blurred: StageCompositeFbo? = null
    private var media: SlideMedia? = null
    private var outgoing: SlideMedia? = null
    private val video = kotlinx.coroutines.flow.MutableStateFlow(VideoPlaybackState())
    override val videoPlaybackState: kotlinx.coroutines.flow.StateFlow<VideoPlaybackState> = video
    private var micLive = false
    override fun setMicLive(live: Boolean) = post {
        micLive = live
        media?.setVoiceRouting(live && encoder != null)
    }
    override fun refreshClipAudio() = post { media?.refreshClipAudio() }

    private var clipMuted = false
    private var silentRecording = false
    private val silent get() = clipMuted || (silentRecording && encoder != null)

    override fun setClipMuted(muted: Boolean) = post {
        clipMuted = muted
        media?.setMuted(silent)
    }
    override fun setMuteSpeakerDuringRecording(muted: Boolean) = post {
        silentRecording = muted
        media?.setMuted(silent)
    }
    override fun seekVideoBy(deltaMs: Long) = post {
        media?.let {
            val state = it.state()
            it.seek(seekDelta(state.positionMs, deltaMs, state.durationMs))
            request()
        }
    }
    override fun seekVideoTo(positionMs: Long) = post {
        media?.seek(positionMs)
        request()
    }

    override fun toggleVideo(slideId: String) = post {
        media?.takeIf { it.item.id == slideId }?.toggle()
        request()
    }
    override fun pauseVideo() = post { media?.pause() }
    private var aspect = AspectRatioPreset.PORTRAIT_9_16
    private var transition = TransitionType.DYNAMIC_ZOOM_PUNCH
    private var active = transition
    private var start = -1000L
    private var direction = 1
    private var annotation: StageLayer? = null
    private var camera: StageLayer? = null
    @Volatile private var closed=false
    private val cameraSource = FrontCameraSource(context, handler) { if (!closed) request() }
    private var handles: CameraHandlesPass? = null
    @Volatile private var drawing = false

    override fun setDrawMode(drawing: Boolean) {
        this.drawing = drawing
        request()
    }

    private var cameraPass: CameraPass? = null
    private data class CameraStyle(val config: CameraOverlayConfig, val fade: Float)
    private val liveCamera = AtomicReference(CameraStyle(CameraOverlayConfig(), 0f))
    private data class Capture(val clock: RecordingTimelineClock, val period: Long,
                               val failure: (String) -> Unit, val rendered: (Long) -> Unit,
                               var due: Long = 0L)
    private var capture: Capture? = null
    private val released = CountDownLatch(1)

    override fun bindCamera(owner: androidx.lifecycle.LifecycleOwner?, rotation: Int, lens: CameraLens, unavailable: () -> Unit) {
        if (!closed) cameraSource.bind(owner, rotation, lens, unavailable)
    }

    override fun cameraStyle(config: CameraOverlayConfig, backgroundFade: Float) {
        liveCamera.set(CameraStyle(config, backgroundFade))
        request()
    }
    private var failed=false
    private fun guard(action: () -> Unit) {
        if (!closed && !failed) try { action() } catch (e: Exception) {
            failed=true
            capture?.failure?.invoke("Stage rendering failed")
            main.post { onError(e.message ?: "Stage renderer failed") }
        }
    }
    private fun post(action: () -> Unit) { handler.post { guard(action) } }
    init { post { egl=EglCore(); fill=Program(FILL); blur=Program(BLUR); blend=Program(TRANSITION) } }
    private val queued = AtomicBoolean()
    private val tick = Runnable { request() }
    private val frame = Runnable {
        queued.set(false)
        handler.removeCallbacks(tick)
        guard { render() }
    }
    private fun request() {
        if (!closed && queued.compareAndSet(false, true)) handler.post(frame)
    }
    private fun output(old: Output?,surface:Surface?,w:Int,h:Int): Output? {
        old?.let { egl.destroy(it.window) }
        return surface?.takeIf { it.isValid && w>0 && h>0 }?.let {
            val win=egl.window(it)
            if(win==EGL14.EGL_NO_SURFACE) null else Output(win,w,h)
        }
    }
    override fun attachPreviewSurface(surface:Surface,width:Int,height:Int)=post {
        preview=output(preview,surface,width,height); request()
    }
    override fun detachPreviewSurface() {
        if (closed) return
        val done=CountDownLatch(1)
        if(handler.post { try { preview=output(preview,null,0,0) } finally { done.countDown() } }) done.await()
    }
    // The recorder worker must not release the codec Surface until GL has destroyed its window.
    private fun recordingCommand(block: () -> Unit) {
        val task = FutureTask<Unit> { block() }
        if (closed || !handler.post(task)) {
            check(released.await(5, TimeUnit.SECONDS))
            return
        }
        task.get(5, TimeUnit.SECONDS)
    }

    override fun attachRecordingSurface(surface: Surface, width: Int, height: Int,
        clock: RecordingTimelineClock, fps: Int, onFailure: (String) -> Unit,
        onFrameRendered: (Long) -> Unit) = recordingCommand {
        check(!failed && !closed && encoder == null)
        encoder = checkNotNull(output(null, surface, width, height)) { "Cannot attach recording surface" }
        capture = Capture(clock, 1_000_000_000L / fps, onFailure, onFrameRendered)
        targetsReset()
        targets()
        media?.setVoiceRouting(micLive)
        media?.refreshClipAudio()
        media?.setMuted(silent)
        request()
    }

    override fun detachRecordingSurface() = recordingCommand {
        if (encoder != null) {
            capture = null
            encoder = output(encoder, null, 0, 0)
            media?.setVoiceRouting(false)
            media?.setMuted(silent)
            request()
        }
    }

    override fun requestRecordingFrame() = request()

    override fun setActiveTransition(transitionType:TransitionType)=post { transition=transitionType }
    override fun setAspectRatio(preset:AspectRatioPreset)=post {
        if(aspect!=preset){ aspect=preset; targetsReset(); request() }
    }
    override fun setOverlayLayers(annotation:StageLayer?,camera:StageLayer?)=post {
        this.annotation=annotation; this.camera=camera; request()
    }
    private fun targetsReset() {
        listOf(composite,from,to,horizontal,blurred).forEach { it?.release() }
        displayed = null
        composite=null; from=null; to=null; horizontal=null; blurred=null; start=-1000
    }
    private fun targets() {
        if(composite!=null)return
        val w=encoder?.width ?: aspect.widthRatio*80
        val h=encoder?.height ?: aspect.heightRatio*80
        composite=StageCompositeFbo(w,h); from=StageCompositeFbo(w,h); to=StageCompositeFbo(w,h)
        horizontal=StageCompositeFbo(maxOf(1,w/4),maxOf(1,h/4))
        blurred=StageCompositeFbo(maxOf(1,w/4),maxOf(1,h/4))
    }
    private var inkLayer: AnnotationLayerRenderer? = null
    private var annotations = AnnotationHistory()

    override fun setAnnotations(slideId: String, ink: AnnotationHistory) = post {
        if (media?.item?.id == slideId) {
            annotations = ink
            request()
        }
    }

    private fun drawInk(target: StageCompositeFbo) {
        if (annotations.cursor == 0 && annotations.active == null) return
        val layer = inkLayer ?: AnnotationLayerRenderer().also { inkLayer = it }
        layer.render(annotations, target.width, target.height)
    }

    private var displayed: SlideMedia? = null

    override fun mergedSlide(slideId: String, ready: (android.graphics.Bitmap?) -> Unit) = post {
        val source = media
        val target = to
        if (source == null || displayed !== source || source.item.id != slideId || target == null) {
            ready(null)
            return@post
        }
        // Reuse the last presented texture. Do not tick GIF or latch another video frame.
        val bitmap = try {
            layerOne(source, target, advance = false)
            drawInk(target)
            val pixels = java.nio.ByteBuffer.allocateDirect(target.width * target.height * 4)
            glReadPixels(0, 0, target.width, target.height, GL_RGBA, GL_UNSIGNED_BYTE, pixels)
            check(glGetError() == GL_NO_ERROR)
            android.graphics.Bitmap.createBitmap(target.width, target.height,
                android.graphics.Bitmap.Config.ARGB_8888).apply { copyPixelsFromBuffer(pixels) }
        } catch (_: Exception) { null }
        ready(bitmap)
    }

    override fun showSlide(item:SlideItem,file:File,direction:Int,ink:AnnotationHistory)=post {
        displayed = null
        clipPlaying(false)
        flushClip()
        video.value = VideoPlaybackState()
        annotations = ink
        targets()
        outgoing?.release()
        outgoing = null
        val previous = media
        previous?.pause()
        if (previous?.isAnimated == true) outgoing = previous
        else if (previous != null) {
            layerOne(previous, from!!)
            previous.release()
        }
        media = null
        try {
            media = SlideMedia(item, file, context, handler, processor, silent, micLive && encoder != null, flushClip, { playing ->
                clipPlaying(playing)
                request()
            }, ::request)
        } catch (e: Exception) {
            if (item.mediaType == MediaType.VIDEO) {
                video.value = VideoPlaybackState(isVideoSlide = true, slideId = item.id,
                    error = e.message ?: "Unable to open video")
            } else main.post { if (!closed) onError(e.message ?: "Unable to open slide") }
        }
        active=transition; this.direction=direction
        start=if(previous==null) -1000L else SystemClock.uptimeMillis()
        request()
    }
    private fun layerOne(source:SlideMedia,target:StageCompositeFbo, advance: Boolean = true) {
        if (advance) source.update()
        val cfg=source.item.fillConfig
        val aspect=target.width.toFloat()/target.height
        val quad=SlideViewportMath.fit(source.item.widthPx,source.item.heightPx,aspect,cfg)
        if(cfg.mode==FillMode.BLURRED_BACKGROUND){
            val ratio=source.item.widthPx.coerceAtLeast(1).toFloat()/source.item.heightPx.coerceAtLeast(1)/aspect
            blur.use()
            horizontal!!.bind(); blur.sampler("src",source.color)
            glUniform2f(blur.loc("scaleUV"),minOf(1f,1/ratio),minOf(1f,ratio))
            glUniform2f(blur.loc("stepUV"),2f/horizontal!!.width,0f); blur.draw()
            blurred!!.bind(); blur.sampler("src",horizontal!!.color)
            glUniform2f(blur.loc("scaleUV"),1f,1f)
            glUniform2f(blur.loc("stepUV"),0f,2f/blurred!!.height); blur.draw()
        }
        target.bind(); fill.use(); fill.sampler("src",source.color); fill.sampler("background",blurred!!.color,1)
        glUniform2f(fill.loc("extent"),quad.halfWidth,quad.halfHeight)
        glUniform2f(fill.loc("pan"),quad.panX,quad.panY)
        glUniform1i(fill.loc("mode"),cfg.mode.ordinal)
        fun color(name:String,value:Long){
            val c=value.toInt()
            glUniform4f(fill.loc(name),(c ushr 16 and 255)/255f,(c ushr 8 and 255)/255f,(c and 255)/255f,(c ushr 24)/255f)
        }
        color("solid",cfg.solidColorArgb); color("topEdge",cfg.edgeTopColorArgb); color("bottomEdge",cfg.edgeBottomColorArgb)
        color("leftEdge",cfg.edgeLeftColorArgb); color("rightEdge",cfg.edgeRightColorArgb)
        fill.draw()
    }
    private fun render() {
        if(preview==null && encoder==null)return
        targets()
        val master=composite!!
        var p=TransitionClock.progress(active,SystemClock.uptimeMillis()-start)
        val time=System.nanoTime()
        val slide=media
        if(slide==null){ master.bind(); glClearColor(0f,0f,0f,1f); glClear(GL_COLOR_BUFFER_BIT) }
        else {
            if (slide.item.mediaType == MediaType.VIDEO) video.value = slide.state()
            layerOne(slide,to!!)
            if (slide.hasFrame) displayed = slide
            if (!slide.frameReady && start >= 0) { start=SystemClock.uptimeMillis(); p=0f }
            if (p < 1f) outgoing?.let { layerOne(it, from!!) }
            master.bind(); blend.use(); blend.sampler("uFromTex",from!!.color); blend.sampler("uToTex",to!!.color,1)
            glUniform1f(blend.loc("uProgress"),p); glUniform1f(blend.loc("uDirection"),direction.toFloat())
            glUniform1f(blend.loc("uAspect"),master.width.toFloat()/master.height)
            glUniform1i(blend.loc("style"),active.ordinal); blend.draw()
        }
        if (p >= 1f && outgoing != null) {
            outgoing?.release()
            outgoing = null
        }
        drawInk(master)
        annotation?.render(master.width,master.height,time); master.bind()
        val (config, fade) = liveCamera.get()
        if (config.isCameraEnabled) camera?.render(master.width,master.height,time)
        val cameraDrawn = cameraSource.feed?.takeIf {
            config.isCameraEnabled && it.requestedLens == config.cameraLens
        }?.let { feed ->
            val pass = cameraPass ?: CameraPass().also { cameraPass = it }
            pass.render(feed, config, master, blur, horizontal!!, blurred!!, fade, slide != null, time)
        }
        fun present(o:Output,ptsNs: Long? = null):Boolean {
            if(!EGL14.eglMakeCurrent(egl.display,o.window,o.window,EGL14.eglGetCurrentContext()))return false
            glBindFramebuffer(GL_READ_FRAMEBUFFER,master.id); glBindFramebuffer(GL_DRAW_FRAMEBUFFER,0)
            glBlitFramebuffer(0,0,master.width,master.height,0,0,o.width,o.height,GL_COLOR_BUFFER_BIT,GL_LINEAR)
            if (o === preview && ptsNs == null && cameraDrawn == true &&
                config.polygonSides == 4 && !config.isLocked && !drawing) {
                val pass = handles ?: CameraHandlesPass().also { handles = it }
                pass.render(config, o.width, o.height, context.resources.displayMetrics.density)
            }
            if (ptsNs != null && !EGLExt.eglPresentationTimeANDROID(egl.display,o.window,ptsNs)) return false
            return EGL14.eglSwapBuffers(egl.display,o.window)
        }
        preview?.let { if (!present(it)) preview = output(it,null,0,0) }
        val session = capture
        val window = encoder
        if (session != null && window != null && time >= session.due) {
            val us = session.clock.presentationTimeUs(RecordingTrack.VIDEO, time)
            if (us != null) {
                val pts = us * 1000
                if (present(window, pts)) session.rendered(pts)
                else {
                    capture = null
                    session.failure("Encoder surface swap failed")
                }
                session.due = if (time - session.due >= session.period) time + session.period
                    else session.due + session.period
            }
        }
        egl.current()
        val movingRing = cameraSource.feed != null && config.isCameraEnabled && config.borderWidthFraction > 0 &&
            config.borderMode == CameraBorderMode.ANIMATED_RGB
        val animate = p < 1 || media?.isAnimated == true || media?.playing == true || camera != null || movingRing
        val now = System.nanoTime()
        val next = capture?.takeUnless { it.clock.isPaused() }?.due
        val delay = minOf(if (animate) time + 16_000_000L else Long.MAX_VALUE, next ?: Long.MAX_VALUE)
        if (delay != Long.MAX_VALUE) handler.postDelayed(tick, ((delay - now + 999_999) / 1_000_000).coerceAtLeast(0))
    }
    override fun release() {
        if(closed)return
        closed=true
        clipPlaying(false)
        cameraSource.bind(null, 0, CameraLens.FRONT) {}
        handler.post {
            try {
                inkLayer?.release()
                cameraPass?.release()
                handles?.release()
                outgoing?.release()
                media?.release(); targetsReset()
                if(::fill.isInitialized)fill.release()
                if(::blur.isInitialized)blur.release()
                if(::blend.isInitialized)blend.release()
                preview?.let { egl.destroy(it.window) }; encoder?.let { egl.destroy(it.window) }
                if(::egl.isInitialized)egl.release()
            } finally { released.countDown(); thread.quitSafely() }
        }
    }
}
