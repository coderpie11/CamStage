package com.camstage.feature.stage

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.runtime.*
import com.camstage.core.model.*
import com.camstage.engine.renderer.DualSurfaceStageRenderer
import kotlinx.coroutines.*
import java.io.File
import java.util.UUID

internal class StageAnnotations(
    preset: AspectRatioPreset,
    private val downloadSlide: (android.graphics.Bitmap) -> Unit,
    private val renderer: DualSurfaceStageRenderer,
    private val context: Context,
) {
    private var deck by mutableStateOf(SlideAnnotationDeck())
    private val aspect = preset.widthRatio.toFloat() / preset.heightRatio
    private var slide by mutableStateOf<SlideItem?>(null)
    val history get() = slide?.let { deck[it.id] } ?: AnnotationHistory()
    var downloading by mutableStateOf(false)
        private set
    var drawing by mutableStateOf(false)
        private set
    var tool by mutableStateOf(AnnotationTool.PEN)
        private set
    var sides by mutableIntStateOf(4)
    var fontSize by mutableFloatStateOf(.055f)
    var anchor by mutableStateOf<AnnotationPoint?>(null)
    private var selected by mutableStateOf(emptySet<String>())
    private var start by mutableStateOf<AnnotationPoint?>(null)
    private var marquee by mutableStateOf<InkBounds?>(null)
    private var group = false
    private var original: AnnotationHistory? = null
    val selecting get() = start != null
    val frame get() = marquee ?: history.strokes.filter { it.id in selected }.bounds()

    fun deselect() {
        selected = emptySet()
        group = false
        original = null
        start = null
        marquee = null
        anchor = null
    }
    fun choose(value: AnnotationTool) {
        deselect()
        tool = value
    }

    fun confirmText(value: String) {
        val point = anchor ?: return
        anchor = null
        if (value.isBlank()) return
        val stroke = com.camstage.engine.renderer.measuredTextStroke(
            UUID.randomUUID().toString(), value, point, color, fontSize, aspect)
        change(history.beginStroke(stroke).commitStroke())
    }

    var color by mutableLongStateOf(0xFFEF4444)
    var width by mutableFloatStateOf(.009f)

    private fun message(text: String) {
        Handler(Looper.getMainLooper()).post { Toast.makeText(context, text, Toast.LENGTH_SHORT).show() }
    }

    fun show(item: SlideItem, file: File, direction: Int) {
        commit()
        deselect()
        slide = item
        renderer.showSlide(item, file, direction, history)
    }

    fun clearSessionAnnotations() {
        deselect()
        deck = SlideAnnotationDeck()
        slide?.let { renderer.setAnnotations(it.id, history) }
    }

    fun exit() {
        clearSessionAnnotations()
        slide = null
    }

    fun toggle() {
        commit()
        deselect()
        drawing = !drawing
        renderer.setDrawMode(drawing)
    }

    private fun change(next: AnnotationHistory) {
        val item = slide ?: return
        deck = deck.put(item.id, next)
        renderer.setAnnotations(item.id, next)
    }

    fun begin(id: String, point: AnnotationPoint) {
        if (id != slide?.id || !drawing) return
        if (tool == AnnotationTool.TEXT) {
            anchor = point.bounded()
            return
        }
        if (tool == AnnotationTool.SELECT) {
            start = point
            if (frame?.contains(point) != true) {
                group = false
                selected = history.strokes.pick(point, aspect)?.let { setOf(it) } ?: emptySet()
            }
            original = history
            return
        }
        val marker = tool == AnnotationTool.HIGHLIGHTER
        val scale = when (tool) {
            AnnotationTool.HIGHLIGHTER -> 5f
            AnnotationTool.ERASER -> 6f
            else -> 1f
        }
        change(history.beginStroke(AnnotationStroke(UUID.randomUUID().toString(), tool, color,
            width * scale, if (marker) .38f else 1f, listOf(point), polygonSides = sides), aspect))
    }
    fun append(point: AnnotationPoint) {
        val origin = start
        if (origin != null) {
            val p = point.bounded()
            if (selected.isEmpty()) marquee = InkBounds.between(origin, p)
            else change(original!!.move(selected, p.x-origin.x, p.y-origin.y))
            return
        }
        if (history.active != null) change(history.appendPoint(point, aspect))
    }
    fun commit() {
        if (start != null && !group) selected = emptySet()
        marquee?.let {
            selected = history.strokes.marquee(it)
            group = selected.isNotEmpty()
        }
        start = null
        original = null
        marquee = null
        if (history.active != null) change(history.commitStroke(aspect))
    }
    fun undo() { deselect(); change(history.undo()) }
    fun redo() { deselect(); change(history.redo()) }
    fun clear() { deselect(); change(history.clear()) }
    fun download() {
        val id = slide?.id ?: return
        if (downloading) return
        commit()
        downloading = true
        renderer.mergedSlide(id) { image ->
            // A requested Gallery write owns its bitmap and can finish after Stage closes.
            CoroutineScope(Dispatchers.IO).launch {
                val result = try {
                    if (image == null) "Frame unavailable" else {
                        downloadSlide(image)
                        "Saved to Gallery"
                    }
                } catch (_: Exception) { "Could not save to Gallery" }
                withContext(Dispatchers.Main) {
                    downloading = false
                    message(result)
                }
            }
        }
    }
}
