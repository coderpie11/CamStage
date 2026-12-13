package com.camstage.engine.renderer

import android.graphics.*
import android.opengl.GLES30.*
import android.opengl.GLUtils
import com.camstage.core.model.*
import kotlin.math.*

private const val INK = HEADER + """
uniform sampler2D uAnnotationTex;
void main() {
    color = texture(uAnnotationTex, vec2(uv.x, 1.0-uv.y));
}
"""

private class InkCanvas(width: Int, height: Int) {
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    fun draw(stroke: AnnotationStroke) {
        val points = stroke.points
        if (stroke.tool == AnnotationTool.ERASER || points.isEmpty()) return
        val tool = stroke.tool
        val width = stroke.widthFraction * min(bitmap.width, bitmap.height)
        paint.color = stroke.colorArgb.toInt()
        paint.alpha = (stroke.alpha.coerceIn(0f,1f) * 255).roundToInt()
        paint.strokeWidth = width
        paint.strokeCap = if (tool == AnnotationTool.HIGHLIGHTER) Paint.Cap.SQUARE else Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        paint.style = Paint.Style.STROKE
        fun x(i: Int) = points[i].x * bitmap.width
        fun y(i: Int) = points[i].y * bitmap.height
        val ax = x(0)
        val ay = y(0)
        val bx = x(points.lastIndex)
        val by = y(points.lastIndex)
        path.rewind()
        if (points.size == 1) {
            paint.style = Paint.Style.FILL
            canvas.drawCircle(ax, ay, width/2, paint)
            return
        }
        when (tool) {
            AnnotationTool.TEXT -> {
                val font = annotationFont(stroke.fontSizeFraction * min(bitmap.width, bitmap.height))
                font.color = stroke.colorArgb.toInt()
                font.setShadowLayer(font.textSize * .06f, 0f, 1f, Color.BLACK)
                var baseline = ay - font.ascent()
                for (line in stroke.text.lines()) {
                    canvas.drawText(line, ax, baseline, font)
                    baseline += font.fontSpacing
                }
            }
            AnnotationTool.SHAPES -> {
                if (stroke.polygonSides == 0) {
                    canvas.drawCircle((ax+bx)/2, (ay+by)/2, min(abs(ax-bx), abs(ay-by))/2, paint)
                } else {
                    stroke.outline(bitmap.width.toFloat()/bitmap.height).forEachIndexed { i, p ->
                        val px = p.x * bitmap.width
                        val py = p.y * bitmap.height
                        if (i == 0) path.moveTo(px,py) else path.lineTo(px,py)
                    }
                    path.close()
                    canvas.drawPath(path,paint)
                }
            }
            AnnotationTool.ARROW -> {
                val (dx, dy) = ArrowHead.from(bx-ax, by-ay, width)
                canvas.drawLine(ax, ay, bx-dx*.8f, by-dy*.8f, paint)
                path.moveTo(bx,by)
                path.lineTo(bx-dx-dy*.5f, by-dy+dx*.5f)
                path.lineTo(bx-dx+dy*.5f, by-dy-dx*.5f)
                path.close()
                paint.style = Paint.Style.FILL
                canvas.drawPath(path,paint)
            }
            else -> {
                path.moveTo(ax,ay)
                for (i in 1 until points.lastIndex) {
                    path.quadTo(x(i),y(i),(x(i)+x(i+1))/2,(y(i)+y(i+1))/2)
                }
                path.lineTo(bx,by)
                canvas.drawPath(path,paint)
            }
        }
    }
}

class AnnotationLayerRenderer {
    private val program = Program(INK)
    private val tex = texture()
    private var committed: InkCanvas? = null
    private var preview: InkCanvas? = null
    private var previous: AnnotationHistory? = null
    private var visible = false

    fun render(history: AnnotationHistory, width: Int, height: Int) {
        val resized = committed?.bitmap?.width != width || committed?.bitmap?.height != height
        if (resized) {
            committed?.bitmap?.recycle()
            preview?.bitmap?.recycle()
            committed = InkCanvas(width,height)
            preview = InkCanvas(width,height)
        }
        val liveStroke = history.active?.takeUnless { it.tool == AnnotationTool.ERASER }
        val changed = resized || previous?.actions !== history.actions ||
            previous?.cursor != history.cursor || previous?.pendingRemoval != history.pendingRemoval
        val previousLive = previous?.active?.takeUnless { it.tool == AnnotationTool.ERASER }
        if (changed || liveStroke !== previousLive) {
            val base = committed!!
            if (changed) {
                base.bitmap.eraseColor(0)
                val strokes = history.strokes
                visible = strokes.isNotEmpty()
                strokes.forEach(base::draw)
            }
            val image = liveStroke?.let {
                val live = preview!!
                live.bitmap.eraseColor(0)
                live.canvas.drawBitmap(base.bitmap, 0f, 0f, null)
                live.draw(it)
                live.bitmap
            } ?: base.bitmap
            glActiveTexture(GL_TEXTURE0)
            glBindTexture(GL_TEXTURE_2D,tex)
            if (resized) GLUtils.texImage2D(GL_TEXTURE_2D,0,image,0)
            else GLUtils.texSubImage2D(GL_TEXTURE_2D,0,0,0,image)
            previous = history
        }
        if (!visible && liveStroke == null) return
        program.use()
        program.sampler("uAnnotationTex",tex)
        // Android ARGB bitmaps already contain premultiplied alpha.
        glEnable(GL_BLEND)
        glBlendFunc(GL_ONE,GL_ONE_MINUS_SRC_ALPHA)
        program.draw()
        glDisable(GL_BLEND)
    }

    fun release() {
        committed?.bitmap?.recycle()
        preview?.bitmap?.recycle()
        glDeleteTextures(1,intArrayOf(tex),0)
        program.release()
    }
}

private fun annotationFont(size: Float) = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
    textSize = size
    typeface = Typeface.DEFAULT_BOLD
}

fun measuredTextStroke(id: String, text: String, anchor: AnnotationPoint, color: Long,
                       size: Float, aspect: Float): AnnotationStroke {
    val font = annotationFont(1000f)
    val lines = text.lines()
    val w = lines.maxOf { font.measureText(it) } / (1000f * max(1f, aspect))
    val h = (font.descent() - font.ascent() + (lines.size-1)*font.fontSpacing) / (1000f * max(1f, 1/aspect))
    val fitted = min(size, .99f / max(w,h))
    return textStroke(id, text, anchor, color, fitted, w*fitted, h*fitted)
}
