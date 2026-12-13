package com.camstage.core.model

import kotlin.math.*

data class InkBounds(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    operator fun contains(p: AnnotationPoint) = p.x in left..right && p.y in top..bottom
    fun intersects(other: InkBounds) = left <= other.right && right >= other.left &&
        top <= other.bottom && bottom >= other.top

    companion object {
        fun between(a: AnnotationPoint, b: AnnotationPoint) =
            InkBounds(min(a.x,b.x), min(a.y,b.y), max(a.x,b.x), max(a.y,b.y))
    }
}

fun List<AnnotationStroke>.bounds(): InkBounds? {
    var left = 1f
    var top = 1f
    var right = 0f
    var bottom = 0f
    for (stroke in this) for (p in stroke.points) {
        left = min(left, p.x)
        top = min(top, p.y)
        right = max(right, p.x)
        bottom = max(bottom, p.y)
    }
    return if (left > right) null else InkBounds(left,top,right,bottom)
}

fun List<AnnotationStroke>.marquee(area: InkBounds) =
    filter { listOf(it).bounds()?.intersects(area) == true }.map { it.id }.toSet()

fun List<AnnotationStroke>.pick(point: AnnotationPoint, aspect: Float): String? {
    val hit = EraserSweep(point, point, aspect, .025f)
    return lastOrNull(hit::hits)?.id
}

fun AnnotationStroke.fitCircle(aspect: Float): AnnotationStroke {
    if (tool != AnnotationTool.SHAPES || polygonSides != 0 || points.size < 2) return this
    val b = InkBounds.between(points.first(), points.last())
    val dx = min(b.right-b.left, (b.bottom-b.top) / aspect) / 2
    val dy = dx * aspect
    val cx = (b.left+b.right)/2
    val cy = (b.top+b.bottom)/2
    return copy(points = listOf(AnnotationPoint(cx-dx,cy-dy).bounded(), AnnotationPoint(cx+dx,cy+dy).bounded()))
}

// A circle uses the shorter physical dimension. Polygon outlines span the dragged bounds.
fun AnnotationStroke.outline(aspect: Float): List<AnnotationPoint> {
    val b = InkBounds.between(points.first(), points.last())
    if (polygonSides == 4) return listOf(AnnotationPoint(b.left,b.top), AnnotationPoint(b.right,b.top),
        AnnotationPoint(b.right,b.bottom), AnnotationPoint(b.left,b.bottom))
    val count = if (polygonSides == 0) 96 else polygonSides
    val unit = List(count) {
        val angle = 2 * PI * it / count
        AnnotationPoint(sin(angle).toFloat(), -cos(angle).toFloat())
    }
    val w = b.right - b.left
    val h = b.bottom - b.top
    val minX = unit.minOf { it.x }
    val maxX = unit.maxOf { it.x }
    val maxY = unit.maxOf { it.y }
    val width = if (polygonSides == 0) min(w, h / aspect) else w
    val height = if (polygonSides == 0) min(h, w * aspect) else h
    return unit.map {
        AnnotationPoint(b.left + (w-width)/2 + width * (it.x-minX)/(maxX-minX),
            b.top + (h-height)/2 + height * (it.y+1)/(maxY+1))
    }
}

// Text points are the measured top-left anchor and opposite corner.
fun textStroke(id: String, text: String, anchor: AnnotationPoint, color: Long, size: Float,
               width: Float, height: Float): AnnotationStroke {
    val x = anchor.x.coerceIn(0f, (1f-width).coerceAtLeast(0f))
    val y = anchor.y.coerceIn(0f, (1f-height).coerceAtLeast(0f))
    return AnnotationStroke(id, AnnotationTool.TEXT, color, 0f, 1f,
        listOf(AnnotationPoint(x,y), AnnotationPoint(x+width,y+height).bounded()),
        text = text, fontSizeFraction = size)
}
