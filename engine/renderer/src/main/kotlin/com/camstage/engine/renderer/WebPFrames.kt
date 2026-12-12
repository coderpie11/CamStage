package com.camstage.engine.renderer

import android.graphics.*
import android.opengl.GLES30.*
import android.opengl.GLUtils
import android.os.SystemClock
import com.camstage.core.model.AnimationClock
import java.io.File
import java.io.RandomAccessFile

/** Read ANMF subframes as standalone WebP images, compositing deltas onto one canvas. */
internal class WebPFrames(file: File) {
    private val input = RandomAccessFile(file, "r")
    private val clock = AnimationClock()
    private val bitmap: Bitmap
    private val canvas: Canvas
    private val rect = RectF()
    private val options = BitmapFactory.Options().apply { inMutable = true }
    private var packet = ByteArray(0)
    private var allocated = false
    private var dispose = false
    private var background = 0
    private var next = 12L

    private fun short24() = input.readUnsignedByte() or (input.readUnsignedByte() shl 8) or
        (input.readUnsignedByte() shl 16)

    init {
        try {
            input.seek(12)
            require(input.readInt() == 0x56503858) // VP8X
            input.seek(24)
            val width = short24() + 1
            val height = short24() + 1
            var sample = 1
            while (maxOf(width,height) > 1920 * sample) sample *= 2
            options.inSampleSize = sample
            bitmap = Bitmap.createBitmap((width+sample-1)/sample, (height+sample-1)/sample, Bitmap.Config.ARGB_8888)
            canvas = Canvas(bitmap)
            canvas.scale(1f/sample, 1f/sample)
        } catch (e: Throwable) {
            input.close()
            throw e
        }
    }

    private fun clearRect() {
        canvas.save()
        canvas.clipRect(rect)
        canvas.drawColor(background, PorterDuff.Mode.SRC)
        canvas.restore()
    }

    fun update(texture: Int) {
        val now = SystemClock.uptimeMillis()
        if (!clock.due(now)) return
        if (dispose) clearRect()
        var looped = false
        while (true) {
            if (next + 8 > input.length()) {
                require(!looped)
                looped = true
                next = 12
            }
            input.seek(next)
            val tag = input.readInt()
            val length = Integer.reverseBytes(input.readInt())
            require(length >= 0 && length <= input.length() - input.filePointer)
            next = input.filePointer + length + length % 2
            if (tag == 0x414e494d) {
                background = Integer.reverseBytes(input.readInt())
                bitmap.eraseColor(background)
            }
            if (tag != 0x414e4d46) continue
            require(length in 24..67_108_864)
            val x = short24() * 2
            val y = short24() * 2
            val width = short24() + 1
            val height = short24() + 1
            val delay = short24()
            val flags = input.readUnsignedByte()
            rect.set(x.toFloat(), y.toFloat(), (x+width).toFloat(), (y+height).toFloat())
            dispose = flags and 1 != 0
            if (flags and 2 != 0) clearRect()
            val payload = length - 16
            if (packet.size < payload + 30) packet = ByteArray(payload + 30)
            input.readFully(packet, 30, payload)
            // ALPH + VP8 needs an extended header. VP8L and opaque VP8 need only RIFF.
            val offset = if (packet[30] == 65.toByte()) 0 else 18
            val size = payload + 30 - offset
            fun little(pos: Int, value: Int, count: Int) {
                for (i in 0 until count) packet[pos+i] = (value ushr (8*i)).toByte()
            }
            little(offset, 0x46464952, 4)
            little(offset+4, size-8, 4)
            little(offset+8, 0x50424557, 4)
            if (offset == 0) {
                little(12, 0x58385056, 4)
                little(16, 10, 4)
                little(20, 16, 4)
                little(24, width-1, 3)
                little(27, height-1, 3)
            }
            val buffer = options.inBitmap
            if (buffer == null || buffer.allocationByteCount < bitmap.allocationByteCount) {
                buffer?.recycle()
                options.inBitmap = Bitmap.createBitmap(bitmap.width,bitmap.height,Bitmap.Config.ARGB_8888)
            }
            val frame = requireNotNull(BitmapFactory.decodeByteArray(packet, offset, size, options))
            canvas.drawBitmap(frame, null, rect, null)
            glBindTexture(GL_TEXTURE_2D, texture)
            if (allocated) GLUtils.texSubImage2D(GL_TEXTURE_2D,0,0,0,bitmap)
            else GLUtils.texImage2D(GL_TEXTURE_2D,0,bitmap,0)
            allocated = true
            clock.advance(now, delay)
            return
        }
    }

    fun close() {
        input.close()
        bitmap.recycle()
        options.inBitmap?.recycle()
    }
}
