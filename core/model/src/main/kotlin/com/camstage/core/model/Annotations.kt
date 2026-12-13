package com.camstage.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class AnnotationTool { PEN, HIGHLIGHTER, ARROW, SHAPES, TEXT, SELECT, ERASER }

@Serializable
data class AnnotationPoint(val x: Float, val y: Float) {
    fun bounded() = AnnotationPoint(limit(x), limit(y))
    private fun limit(value: Float) = if (value.isNaN()) 0f else value.coerceIn(0f, 1f)
}

@Serializable
data class AnnotationStroke(
    val id: String,
    val tool: AnnotationTool,
    val colorArgb: Long,
    val widthFraction: Float,
    val alpha: Float,
    val points: List<AnnotationPoint>,
    val polygonSides: Int = 4,
    val text: String = "",
    val fontSizeFraction: Float = .055f,
) {
    init { require(polygonSides == 0 || polygonSides in 3..6) }
}

// An empty edit is Clear. Erase stores object IDs once per gesture, never a bitmap mask.
@Serializable
data class AnnotationEdit(val stroke: AnnotationStroke? = null, val removed: Set<String> = emptySet(),
                          val moved: List<AnnotationStroke> = emptyList())

@Serializable
data class AnnotationHistory(
    val actions: List<AnnotationEdit> = emptyList(),
    val cursor: Int = actions.size,
    val active: AnnotationStroke? = null,
    val pendingRemoval: Set<String> = emptySet(),
) {
    init { require(cursor in 0..actions.size) }
    val canUndo get() = cursor > 0
    val canRedo get() = cursor < actions.size
    val strokes: List<AnnotationStroke> get() {
        val visible = linkedMapOf<String, AnnotationStroke>()
        for (i in 0 until cursor) {
            val edit = actions[i]
            when {
                edit.stroke != null -> visible[edit.stroke.id] = edit.stroke
                edit.moved.isNotEmpty() -> edit.moved.forEach { visible[it.id] = it }
                edit.removed.isNotEmpty() -> edit.removed.forEach(visible::remove)
                else -> visible.clear()
            }
        }
        pendingRemoval.forEach(visible::remove)
        return visible.values.toList()
    }

    fun beginStroke(stroke: AnnotationStroke, aspect: Float = 1f): AnnotationHistory {
        val started = copy(active = stroke.copy(points = emptyList()), pendingRemoval = emptySet())
        return stroke.points.fold(started) { history, point -> history.appendPoint(point, aspect) }
    }

    fun appendPoint(point: AnnotationPoint, aspect: Float = 1f): AnnotationHistory {
        val stroke = active ?: return this
        val next = point.bounded()
        val last = stroke.points.lastOrNull()
        if (last == next) return this
        if (stroke.tool == AnnotationTool.ERASER) {
            val sweep = EraserSweep(last ?: next, next, aspect, maxOf(.025f, stroke.widthFraction / 2))
            val hits = strokes.filter(sweep::hits).map { it.id }
            return copy(active = stroke.copy(points = listOf(next)),
                pendingRemoval = if (hits.isEmpty()) pendingRemoval else pendingRemoval + hits)
        }
        val points = when (stroke.tool) {
            AnnotationTool.ARROW, AnnotationTool.SHAPES -> stroke.points.take(1) + next
            else -> stroke.points + next
        }
        return copy(active = stroke.copy(points = points))
    }

    private fun push(edit: AnnotationEdit) = AnnotationHistory(actions.take(cursor) + edit)
    fun commitStroke(aspect: Float = 1f) = when {
        active == null || active.points.isEmpty() -> copy(active = null)
        active.tool != AnnotationTool.ERASER -> push(AnnotationEdit(stroke = active.fitCircle(aspect)))
        pendingRemoval.isEmpty() -> copy(active = null)
        else -> push(AnnotationEdit(removed = pendingRemoval))
    }
    fun move(ids: Set<String>, dx: Float, dy: Float): AnnotationHistory {
        val selected = strokes.filter { it.id in ids }
        val box = selected.bounds() ?: return this
        val x = dx.coerceIn(-box.left, 1f - box.right)
        val y = dy.coerceIn(-box.top, 1f - box.bottom)
        if (x == 0f && y == 0f) return this
        return push(AnnotationEdit(moved = selected.map { item ->
            item.copy(points = item.points.map { AnnotationPoint(it.x + x, it.y + y).bounded() })
        }))
    }

    fun undo() = if (canUndo) AnnotationHistory(actions, cursor - 1) else this
    fun redo() = if (canRedo) AnnotationHistory(actions, cursor + 1) else this
    fun clear() = if (strokes.isEmpty()) copy(active = null) else push(AnnotationEdit())
}

@Serializable
data class SlideAnnotationDeck(val slides: Map<String, AnnotationHistory> = emptyMap()) {
    operator fun get(id: String) = slides[id] ?: AnnotationHistory()
    fun put(id: String, history: AnnotationHistory) = copy(slides = slides + (id to history))
}

object AnnotationPersistencePolicy {
    fun isPersistentSlide(mediaType: MediaType) = when (mediaType) {
        MediaType.IMAGE, MediaType.GIF, MediaType.VIDEO -> false
    }
}
