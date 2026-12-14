package com.camstage.engine.recorder

import android.content.ContentValues
import android.content.Context
import android.provider.MediaStore
import com.camstage.core.model.*
import com.camstage.core.model.RecordingState.*
import com.camstage.engine.audio.DualAudioMixerEngine
import com.camstage.engine.renderer.DualSurfaceStageRenderer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.*
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.atomic.AtomicLong

class StageVideoRecorder(
    private val context: Context,
    private val renderer: DualSurfaceStageRenderer,
    private val mixer: DualAudioMixerEngine,
    private val projectId: String,
    private val drafts: RecordingDraftStore,
    private val worker: CoroutineDispatcher,
) {
    private val notices = kotlinx.coroutines.flow.MutableSharedFlow<String>(extraBufferCapacity = 1)
    val qualityNotices: kotlinx.coroutines.flow.SharedFlow<String> = notices
    private val session = RecordingSession()
    private val current = MutableStateFlow(RecordingStatus())
    val status: StateFlow<RecordingStatus> = current
    @Volatile private var clock: RecordingTimelineClock? = null

    @Volatile var slideIndex = 0
    @Volatile private var exportRequested = false
    @Volatile private var previousMs = 0L

    /** Read the existing timeline without increasing status emissions or taking the recorder lock. */
    fun elapsedRecordingMs(): Long = previousMs + (clock?.elapsedRecordingMs() ?: 0L)

    // AppContainer serializes these operations with capture, including across Stage
    // recreation. Re-entry cannot see a half-finished segment or race an export.
    suspend fun loadDraft() = withContext(worker) { drafts.loadDraft(projectId) }

    suspend fun resolveDraft(expected: RecordingDraft, save: Boolean) = withContext(worker) {
        check(drafts.loadDraft(projectId) == expected) { "Recording draft changed" }
        if (save) publish(expected)
        drafts.deleteDraft(projectId)
    }

    // Run codec and EGL setup during the countdown. The timeline stays paused
    // and neither producer can submit samples until the UI signals Start.
    @Synchronized fun prepareRecording(aspect: AspectRatioPreset, config: RecordingConfig, draft: RecordingDraft?) {
        val start = session.prepare() ?: return
        previousMs = draft?.totalElapsedMs ?: 0
        exportRequested = false
        current.value = RecordingStatus()
        CoroutineScope(worker).launch { record(aspect, config, draft, start) }
    }

    @Synchronized fun startPrepared() {
        if (session.startPrepared()) current.value = RecordingStatus(RECORDING, previousMs)
    }

    @Synchronized fun cancelPreparation() = session.cancelPreparation()

    @Synchronized fun pauseRecording() {
        if (session.state != RECORDING) return
        clock?.pause()
        mixer.flushClip()
        session.transition(PAUSED)
        update()
    }

    @Synchronized fun resumeRecording() {
        if (session.state != PAUSED) return
        mixer.flushClip()
        renderer.refreshClipAudio()
        clock?.resume()
        session.transition(RECORDING)
        renderer.requestRecordingFrame()
        update()
    }

    fun stopRecording() = finalizeRecording(export = true)
    @Synchronized fun leaveStage() {
        cancelPreparation()
        finalizeRecording(export = false)
    }

    @Synchronized private fun finalizeRecording(export: Boolean) {
        if (!session.transition(FINALIZING)) return
        exportRequested = export
        clock?.pause()
        mixer.setMixedPcmConsumer(null)
        update()
    }

    @Synchronized private fun update() {
        current.value = RecordingStatus(session.state, elapsedRecordingMs())
    }

    private suspend fun record(aspect: AspectRatioPreset, config: RecordingConfig, previous: RecordingDraft?,
                               start: Deferred<Boolean>) {
        var saved: String? = null
        var error: String? = null
        try {
            if (start.isCompleted && !start.await()) return
            check(drafts.loadDraft(projectId) == previous) { "Recording draft changed" }
            var draft = previous ?: RecordingDraft(projectId, aspect, config, emptyList(), 0,
                slideIndex, System.currentTimeMillis())
            check(draft.aspectRatio == aspect) { "Draft aspect ratio differs from project" }
            CodecPipeline().use { pipeline ->
                val requested = draft.config
                val choice = pipeline.start(requested, aspect, previous != null)
                if (previous == null) draft = draft.copy(config = choice.config)
                if (choice.config != requested || choice.bitrate != requested.videoBitrateMbps * 1_000_000) {
                    if (synchronized(this) { session.countdown === start }) notices.tryEmit(
                        "Encoder limit. Using ${choice.config.resolutionPreset.shortEdge}p at " +
                            "${choice.config.targetFps} FPS, ${choice.bitrate / 1000} kbps")
                }
                pipeline.writer = SegmentWriter(
                    nextFile = { drafts.nextSegmentFile(projectId) },
                    commit = { segment ->
                        val updated = draft.append(segment, slideIndex, System.currentTimeMillis())
                        drafts.saveDraft(updated)
                        draft = updated
                    },
                    fps = draft.config.targetFps,
                )
                capture(pipeline, aspect, draft.config, start)
            }
            if (start.await() && exportRequested) {
                saved = publish(draft)
                drafts.deleteDraft(projectId)
            }
        } catch (e: Exception) {
            error = e.message ?: "Could not save recording"
        } finally {
            synchronized(this) {
                // A cancelled countdown may already have been replaced by a new one.
                if (session.countdown === start) {
                    session.cancelPreparation()
                    finalizeRecording(export = false)
                    clock = null
                    session.transition(IDLE)
                    current.value = RecordingStatus(lastSavedLabel = saved, errorMessage = error)
                }
            }
        }
    }

    private suspend fun capture(pipeline: CodecPipeline, aspect: AspectRatioPreset, config: RecordingConfig,
                                start: Deferred<Boolean>) {
        val (w, h) = config.dimensions(aspect)
        val surface = pipeline.inputSurface
        val blocks = ArrayBlockingQueue<PcmBlock>(150)
        val lastFrame = AtomicLong(System.nanoTime())
        val failure = java.util.concurrent.atomic.AtomicReference<String?>()
        // Neither producer may count EGL allocation as part of the lesson.
        val timeline = RecordingTimelineClock().also { it.pause(it.startTimeNs) }
        val aligner = AudioAlignment()
        var pending: PcmBlock? = null
        fun pump() {
            pipeline.drain()
            while (true) {
                val next = blocks.peek() ?: return
                val block = pending ?: aligner.next(next) ?: run {
                    blocks.remove()
                    return
                }
                if (!pipeline.feed(block)) {
                    pending = block
                    return
                }
                pending = null
                aligner.accept(block)
                if (!block.padding) blocks.remove()
            }
        }
        try {
            if (start.isCompleted && !start.await()) return
            renderer.attachRecordingSurface(surface, w, h, timeline, config.targetFps,
                { failure.set(it) }, { lastFrame.set(System.nanoTime()) })
            if (!start.await()) return
            lastFrame.set(System.nanoTime())
            synchronized(this) {
                if (session.state != FINALIZING) {
                    clock = timeline
                    mixer.setMixedPcmConsumer { pcm, _, _, timeUs ->
                        val pts = timeline.presentationTimeUs(RecordingTrack.AUDIO, timeUs * 1000)
                        if (pts != null && !blocks.offer(PcmBlock(pcm.copyOf(), pts)))
                            failure.set("Audio encoder cannot keep up")
                    }
                    if (session.state == RECORDING) timeline.resume()
                    renderer.requestRecordingFrame()
                }
            }
            var nextUpdate = 0L
            while (current.value.state != FINALIZING) {
                pump()
                if (failure.get() != null) break
                val now = System.nanoTime()
                if (timeline.isPaused()) lastFrame.set(now)
                if (now - lastFrame.get() >= 6_000_000_000L) {
                    failure.compareAndSet(null, "No video frames received")
                    break
                }
                if (now >= nextUpdate) {
                    update()
                    nextUpdate = now + 100_000_000L
                }
                Thread.sleep(4)
            }
        } finally {
            synchronized(this) {
                if (session.countdown === start) finalizeRecording(export = false)
            }
            renderer.detachRecordingSurface()
        }
        val deadline = System.nanoTime() + 5_000_000_000L
        while (blocks.isNotEmpty()) {
            check(System.nanoTime() < deadline) { "Audio encoder stalled" }
            pump()
            Thread.sleep(2)
        }
        pipeline.finish(aligner.endUs)
        failure.get()?.let { error("$it. Recording retained as a draft.") }
    }

    private fun publish(draft: RecordingDraft): String {
        val name = "CamStage_" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")) + ".mp4"
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/CamStage")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = checkNotNull(resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values))
        try {
            if (draft.segments.size == 1) {
                val file = drafts.segmentFile(projectId, draft.segments.single())
                checkNotNull(resolver.openOutputStream(uri)).use { output ->
                    file.inputStream().use { input -> check(input.copyTo(output) == file.length()) }
                }
            } else {
                checkNotNull(resolver.openFileDescriptor(uri, "rw")).use {
                    Mp4SegmentStitcher(drafts).stitch(draft, it.fileDescriptor)
                }
            }
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            check(resolver.update(uri, values, null, null) == 1)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
        return name
    }
}
