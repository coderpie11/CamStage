package com.camstage.core.model

import kotlin.math.hypot

/** Shared arrow geometry in isotropic units (pixels or fractions of the shorter side). */
data class ArrowHead(val dx: Float, val dy: Float) {
    companion object {
        fun from(vx: Float, vy: Float, width: Float): ArrowHead {
            val length = hypot(vx, vy)
            if (length == 0f) return ArrowHead(0f, 0f)
            val scale = minOf(.65f, width * 4f / length)
            return ArrowHead(vx * scale, vy * scale)
        }
    }
}

/** Sweep a capsule between consecutive touch samples so fast drags cannot skip thin objects. */
internal class EraserSweep(from: AnnotationPoint, to: AnnotationPoint, private val aspect: Float, val radius: Float) {
    private val sx = maxOf(1f, aspect)
    private val sy = maxOf(1f, 1f / aspect)
    private val ax = from.x * sx
    private val ay = from.y * sy
    private val bx = to.x * sx
    private val by = to.y * sy

    private fun near(px: Float, py: Float, x: Float, y: Float, u: Float, v: Float, r: Float): Boolean {
        val dx = u - x
        val dy = v - y
        val length2 = dx * dx + dy * dy
        val t = if (length2 == 0f) 0f else (((px-x)*dx + (py-y)*dy) / length2).coerceIn(0f, 1f)
        val ex = px - x - t * dx
        val ey = py - y - t * dy
        return ex * ex + ey * ey <= r * r
    }

    private fun intersects(x: Float, y: Float, u: Float, v: Float, r: Float): Boolean {
        if (maxOf(x,u) + r < minOf(ax,bx) || minOf(x,u) - r > maxOf(ax,bx) ||
            maxOf(y,v) + r < minOf(ay,by) || minOf(y,v) - r > maxOf(ay,by)) return false
        val c = (bx-ax)*(y-ay) - (by-ay)*(x-ax)
        val d = (bx-ax)*(v-ay) - (by-ay)*(u-ax)
        val a = (u-x)*(ay-y) - (v-y)*(ax-x)
        val b = (u-x)*(by-y) - (v-y)*(bx-x)
        return (c*d < 0f && a*b < 0f) ||
            near(ax,ay,x,y,u,v,r) || near(bx,by,x,y,u,v,r) ||
            near(x,y,ax,ay,bx,by,r) || near(u,v,ax,ay,bx,by,r)
    }

    fun hits(stroke: AnnotationStroke): Boolean {
        val points = stroke.points
        if (points.isEmpty()) return false
        val r = maxOf(radius, stroke.widthFraction * .6f)
        val x = points.first().x * sx
        val y = points.first().y * sy
        if (points.size == 1) return near(x,y,ax,ay,bx,by,r)
        val u = points.last().x * sx
        val v = points.last().y * sy
        return when (stroke.tool) {
            AnnotationTool.SHAPES -> {
                val outline = stroke.outline(aspect)
                outline.indices.any { i ->
                    val p = outline[i]
                    val q = outline[(i+1) % outline.size]
                    intersects(p.x*sx,p.y*sy,q.x*sx,q.y*sy,r)
                }
            }
            AnnotationTool.TEXT -> (ax in x..u && ay in y..v) ||
                intersects(x,y,u,y,r) || intersects(u,y,u,v,r) ||
                intersects(u,v,x,v,r) || intersects(x,v,x,y,r)
            AnnotationTool.SELECT -> false
            AnnotationTool.ARROW -> {
                val (dx, dy) = ArrowHead.from(u-x, v-y, stroke.widthFraction)
                val left = u-dx-dy*.5f
                val top = v-dy+dx*.5f
                val right = u-dx+dy*.5f
                val bottom = v-dy-dx*.5f
                intersects(x,y,u,v,r) || intersects(u,v,left,top,r) ||
                    intersects(u,v,right,bottom,r) || intersects(left,top,right,bottom,r)
            }
            AnnotationTool.PEN, AnnotationTool.HIGHLIGHTER -> (1..points.lastIndex).any { i ->
                val p = points[i-1]
                val q = points[i]
                intersects(p.x*sx,p.y*sy,q.x*sx,q.y*sy,r)
            }
            AnnotationTool.ERASER -> false
        }
    }
}
