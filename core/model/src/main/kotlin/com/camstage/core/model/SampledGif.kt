package com.camstage.core.model

import java.io.BufferedInputStream
import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile
import java.io.InputStream

/** Sequential GIF reader for sources too large for a full-size palette-index buffer.
 * Retains only sampled canvas pixels, GIF disposal state and the 12-bit LZW dictionary.
 */
class SampledGif(file: File, maxEdge: Int = 1920) : Closeable {
    private val source = RandomAccessFile(file, "r")
    private val input = BufferedInputStream(object : InputStream() {
        override fun read() = source.read()
        override fun read(b: ByteArray, off: Int, len: Int) = source.read(b, off, len)
    })
    private val width: Int
    private val height: Int
    private val step: Int
    val outputWidth: Int
    val outputHeight: Int
    val pixels: IntArray
    private val global = IntArray(256)
    private val local = IntArray(256)
    private val prefix = IntArray(4096)
    private val suffix = IntArray(4096)
    private val stack = IntArray(4097)
    private var backup: IntArray? = null
    private var disposal = 0
    private var left = 0
    private var top = 0
    private var right = 0
    private var bottom = 0
    private var blockRemaining = 0
    private val firstBlock: Long

    init {
        try {
            require(maxEdge > 0)
            repeat(6) { byte() }
            width = word()
            height = word()
            require(width > 0 && height > 0)
            step = (maxOf(width,height) - 1) / maxEdge + 1
            outputWidth = (width - 1) / step + 1
            outputHeight = (height - 1) / step + 1
            pixels = IntArray(outputWidth * outputHeight)
            val flags = byte()
            word()
            if (flags and 128 != 0) palette(global, flags)
            firstBlock = source.filePointer - input.available()
        } catch (e: Throwable) {
            source.close()
            throw e
        }
    }

    private fun byte() = input.read().also { require(it >= 0) }
    private fun word() = byte() or (byte() shl 8)
    private fun palette(table: IntArray, flags: Int) {
        repeat(2 shl (flags and 7)) { i ->
            table[i] = -0x1000000 or (byte() shl 16) or (byte() shl 8) or byte()
        }
    }
    private fun skipBlocks() {
        while (true) {
            val length = byte()
            if (length == 0) return
            repeat(length) { byte() }
        }
    }

    /** Returns the display duration of the newly composited frame in milliseconds. */
    fun advance(): Int {
        when (disposal) {
            2 -> for (y in top until bottom) pixels.fill(0, y * outputWidth + left, y * outputWidth + right)
            3 -> backup?.copyInto(pixels)
        }
        var delay = 100
        var transparent = -1
        var rewound = false
        disposal = 0
        while (true) {
            when (byte()) {
                0x3b -> {
                    require(!rewound)
                    rewound = true
                    while (input.available() > 0) input.skip(input.available().toLong())
                    source.seek(firstBlock)
                    pixels.fill(0)
                }
                0x21 -> if (byte() == 0xf9) {
                    require(byte() == 4)
                    val flags = byte()
                    disposal = (flags shr 2) and 7
                    delay = (word() * 10).let { if (it < 20) 100 else it }
                    val index = byte()
                    transparent = if (flags and 1 != 0) index else -1
                    require(byte() == 0)
                } else skipBlocks()
                0x2c -> break
                0 -> continue
                else -> error("Invalid GIF block")
            }
        }
        val x0 = word()
        val y0 = word()
        val w = word()
        val h = word()
        require(w > 0 && h > 0)
        fun sampled(value: Int) = (value + step - 1) / step
        left = sampled(x0).coerceAtMost(outputWidth)
        top = sampled(y0).coerceAtMost(outputHeight)
        right = sampled(x0+w).coerceAtMost(outputWidth)
        bottom = sampled(y0+h).coerceAtMost(outputHeight)
        if (disposal == 3) {
            val saved = backup ?: IntArray(pixels.size).also { backup = it }
            pixels.copyInto(saved)
        }
        val flags = byte()
        val colors = if (flags and 128 == 0) global else local.also { palette(it, flags) }
        val interlaced = flags and 64 != 0
        var pass = 0
        var row = 0
        var x = x0
        decode { index ->
            if (row < h && index != transparent && x < width && x % step == 0) {
                val y = y0 + row
                if (y < height && y % step == 0)
                    pixels[y / step * outputWidth + x / step] = colors[index]
            }
            if (++x == x0 + w) {
                x = x0
                if (!interlaced) row++ else {
                    row += strides[pass]
                    while (row >= h && pass < 3) row = starts[++pass]
                }
            }
        }
        return delay
    }

    private inline fun decode(emit: (Int) -> Unit) {
        val minimum = byte()
        require(minimum in 2..8)
        val clear = 1 shl minimum
        var size = minimum + 1
        var next = clear + 2
        var previous = -1
        var first = 0
        var bits = 0
        var buffered = 0
        blockRemaining = 0
        while (true) {
            while (bits < size) {
                if (blockRemaining == 0) {
                    blockRemaining = byte()
                    if (blockRemaining == 0) return
                }
                buffered = buffered or (byte() shl bits)
                bits += 8
                blockRemaining--
            }
            val code = buffered and ((1 shl size) - 1)
            buffered = buffered ushr size
            bits -= size
            if (code == clear + 1) break
            if (code == clear) {
                size = minimum + 1
                next = clear + 2
                previous = -1
                continue
            }
            require(code <= next)
            var current = code
            var count = 0
            if (code == next) {
                require(previous >= 0)
                stack[count++] = first
                current = previous
            }
            while (current >= clear) {
                stack[count++] = suffix[current]
                current = prefix[current]
            }
            first = current
            emit(first)
            while (count > 0) emit(stack[--count])
            if (previous >= 0 && next < 4096) {
                prefix[next] = previous
                suffix[next++] = first
                if (next == 1 shl size && size < 12) size++
            }
            previous = code
        }
        repeat(blockRemaining) { byte() }
        skipBlocks()
    }

    override fun close() = source.close()

    private companion object {
        val starts = intArrayOf(0, 4, 2, 1)
        val strides = intArrayOf(8, 8, 4, 2)
    }
}
