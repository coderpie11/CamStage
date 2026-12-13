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
    private val session = RecordingSession()
    private val current = MutableStateFlow(RecordingStatus())
    val status: StateFlow<RecordingStatus> = current
    private var clock: RecordingTimelineClock? = null

    @Volatile var slideIndex = 0
    @Volatile private var exportRequested = false
    private var previousMs = 0L

    // AppContainer serializes these operations with capture, including across Stage
    // recreation. Re-entry cannot see a half-finished segment or race an export.
    suspend fun loadDraft() = withContext(worker) { drafts.loadDraft(projectId) }

    suspend fun resolveDraft(expected: RecordingDraft, save: Boolean) = withContext(worker) {
        check(drafts.loadDraft(projectId) == expected) { "Recording draft changed" }
        if (save) publish(expected)
        drafts.deleteDraft(projectId)
    }

    @Synchronized fun startRecording(aspect: AspectRatioPreset, config: RecordingConfig, draft: RecordingDraft?) {
        if (session.state != IDLE) return
        previousMs = draft?.totalElapsedMs ?: 0
        exportRequested = false
        session.transition(RECORDING)
        current.value = RecordingStatus(RECORDING, previousMs)
        CoroutineScope(worker).launch { record(aspect, config, draft) }
    }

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
    fun leaveStage() = finalizeRecording(export = false)

    @Synchronized private fun finalizeRecording(export: Boolean) {
        if (!session.transition(FINALIZING)) return
        exportRequested = export
        clock?.pause()
        mixer.setMixedPcmConsumer(null)
        update()
    }

    @Synchronized private fun update() {
        current.value = RecordingStatus(session.state, previousMs + (clock?.elapsedRecordingMs() ?: 0))
    }

    private fun record(aspect: AspectRatioPreset, config: RecordingConfig, previous: RecordingDraft?) {
        var saved: String? = null
        var error: String? = null
        try {
            check(drafts.loadDraft(projectId) == previous) { "Recording draft changed" }
            var draft = previous ?: RecordingDraft(projectId, aspect, config, emptyList(), 0,
                slideIndex, System.currentTimeMillis())
            check(draft.aspectRatio == aspect) { "Draft aspect ratio differs from project" }
            val writer = SegmentWriter(
                nextFile = { drafts.nextSegmentFile(projectId) },
                commit = { segment ->
                    val updated = draft.append(segment, slideIndex, System.currentTimeMillis())
                    drafts.saveDraft(updated)
                    draft = updated
                },
                fps = draft.config.targetFps,
            )
            CodecPipeline(writer).use { pipeline -> capture(pipeline, draft.aspectRatio, draft.config) }
            if (exportRequested) {
                saved = publish(draft)
                drafts.deleteDraft(projectId)
            }
        } catch (e: Exception) {
            error = e.message ?: "Could not save recording"
        } finally {
            leaveStage()
            synchronized(this) {
                clock = null
                session.transition(IDLE)
                current.value = RecordingStatus(lastSavedLabel = saved, errorMessage = error)
            }
        }
    }

    private fun capture(pipeline: CodecPipeline, aspect: AspectRatioPreset, config: RecordingConfig) {
        val (w, h) = config.dimensions(aspect)
        val surface = pipeline.start(config, w, h)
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
            renderer.attachRecordingSurface(surface, w, h, timeline, config.targetFps,
                { failure.set(it) }, { lastFrame.set(System.nanoTime()) })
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
            leaveStage()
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
