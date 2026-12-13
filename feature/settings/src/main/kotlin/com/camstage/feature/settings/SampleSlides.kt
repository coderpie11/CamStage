package com.camstage.feature.settings

import android.graphics.*

/** Static local art uploaded once per preview context. */
internal fun sampleSlides(): List<Bitmap> = listOf(
    slide("#190F18") {
        for (i in 0..12) {
            val x = 490f + i * 39
            val y = 420f - i * 41
            val facade = Path().apply {
                moveTo(x, y); lineTo(x + 88, y - 110); lineTo(x + 88, 540f); lineTo(x, 540f); close()
            }
            canvas.drawPath(facade, paint(if (i % 2 == 0) "#E4314C" else "#A81433"))
            canvas.drawLine(x, y, x, 540f, paint("#FF9499", 3f))
        }
        label("01   /   DESIGN", 60f, 90f, 25f, "#FF8991")
        label("Form", 54f, 242f, 102f, "#FFF4F1")
        label("& light", 54f, 359f, 102f, "#FFF4F1")
        label("Studies in architecture", 60f, 465f, 30f, "#FFADB0")
    },
    slide("#042E32") {
        label("02   /   INSIGHTS", 60f, 90f, 25f, "#89F6DA")
        label("Reach", 58f, 185f, 60f, "#EDFFF7")
        label("+48%", 50f, 322f, 120f, "#68F9C9")
        label("Audience growth", 60f, 405f, 29f, "#BDECE0")
        for (i in 0..4) canvas.drawLine(450f, 450f - 85 * i, 900f, 450f - 85 * i, paint("#21605D", 2f))
        listOf(90, 160, 125, 238, 205, 295, 367).forEachIndexed { i, height ->
            val x = 470f + 62 * i
            canvas.drawRoundRect(x, 450f - height, x + 42f, 450f, 12f, 12f,
                paint(if (i == 6) "#EAFFAC" else "#17CFAB"))
        }
    },
    slide("#FFC46C") {
        label("03   /   SCIENCE", 60f, 90f, 25f, "#66431D")
        canvas.drawCircle(700f, 265f, 188f, paint("#222834"))
        canvas.save()
        canvas.rotate(-32f, 700f, 265f)
        for (i in 1..4) canvas.drawOval(700f - i * 70, 265f - i * 24,
            700f + i * 70, 265f + i * 24, paint("#FFF2C6", 3f))
        canvas.drawCircle(910f, 265f, 21f, paint("#EF573F"))
        canvas.restore()
        label("Orbital", 54f, 260f, 89f, "#222834")
        label("motion", 54f, 350f, 89f, "#222834")
        label("Gravity in action", 60f, 465f, 30f, "#634217")
    },
)

private fun slide(background: String, draw: SlideArt.() -> Unit): Bitmap =
    Bitmap.createBitmap(960, 540, Bitmap.Config.ARGB_8888).also {
        it.eraseColor(Color.parseColor(background))
        SlideArt(Canvas(it)).draw()
    }

private class SlideArt(val canvas: Canvas) {
    fun paint(hex: String, width: Float = 0f) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor(hex)
        if (width > 0) {
            strokeWidth = width
            style = Paint.Style.STROKE
        }
    }

    fun label(text: String, x: Float, y: Float, size: Float, hex: String) {
        canvas.drawText(text, x, y, paint(hex).apply {
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            textSize = size
            letterSpacing = if (size < 30f) .12f else -.035f
        })
    }
}
