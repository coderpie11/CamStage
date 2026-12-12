package com.camstage.core.model

import java.io.File
import java.io.RandomAccessFile

fun File.hasGifHeader(): Boolean = inputStream().use {
    val header = ByteArray(6)
    it.read(header) == 6 && String(header, Charsets.US_ASCII) in setOf("GIF87a", "GIF89a")
}

fun File.hasAnimatedWebP(): Boolean = RandomAccessFile(this, "r").use { input ->
    if (input.length() < 20 || input.readInt() != 0x52494646) return false
    input.seek(8)
    if (input.readInt() != 0x57454250) return false
    while (input.filePointer + 8 <= input.length()) {
        val tag = input.readInt()
        val size = Integer.reverseBytes(input.readInt()).toLong() and 0xffffffffL
        if (size > input.length() - input.filePointer) return false
        if (tag == 0x414e494d && size >= 6) return true
        input.seek(input.filePointer + size + size % 2)
    }
    false
}

class AnimationClock {
    private var deadline = -1L
    fun due(now: Long) = now >= deadline
    fun advance(now: Long, delayMs: Int) {
        val duration = if (delayMs < 20) 100 else delayMs
        deadline = if (deadline < 0 || now - deadline >= duration) now + duration else deadline + duration
    }
}
