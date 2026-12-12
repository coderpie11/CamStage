package com.camstage.engine.renderer

import android.graphics.Bitmap
import android.opengl.GLES30.*
import android.opengl.GLUtils
import android.os.SystemClock
import com.camstage.core.model.SampledGif
import com.camstage.core.model.AnimationClock
import java.io.File

internal class GifFrames(file: File) {
    private val decoder = SampledGif(file)
    private val bitmap = Bitmap.createBitmap(decoder.outputWidth, decoder.outputHeight, Bitmap.Config.ARGB_8888)
    private val clock = AnimationClock()
    private var allocated = false

    fun update(texture: Int) {
        val now = SystemClock.uptimeMillis()
        if (!clock.due(now)) return
        val delay = decoder.advance()
        bitmap.setPixels(decoder.pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        glBindTexture(GL_TEXTURE_2D, texture)
        if (!allocated) GLUtils.texImage2D(GL_TEXTURE_2D, 0, bitmap, 0)
        else GLUtils.texSubImage2D(GL_TEXTURE_2D, 0, 0, 0, bitmap)
        allocated = true
        clock.advance(now, delay)
    }

    fun close() {
        decoder.close()
        bitmap.recycle()
    }
}
