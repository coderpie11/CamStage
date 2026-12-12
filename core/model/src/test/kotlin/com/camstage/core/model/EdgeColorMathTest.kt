package com.camstage.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class EdgeColorMathTest {

    @Test
    fun `empty pixel array defaults to opaque black`() {
        assertEquals(0xFF000000L, EdgeColorMath.averageArgb(intArrayOf()))
    }

    @Test
    fun `uniform pixel array returns exact opaque color`() {
        val indigo = 0xFF4F46E5.toInt()
        val result = EdgeColorMath.averageArgb(intArrayOf(indigo, indigo, indigo))
        assertEquals(0xFF4F46E5L, result)
    }

    @Test
    fun `mixed pixel array averages RGB channels and enforces opaque alpha`() {
        // Pure red (with 0x00 alpha) + Pure blue (with 0x80 alpha) -> (127, 0, 127)
        val pixels = intArrayOf(
            0x00FF0000,
            0x800000FF.toInt(),
        )
        val result = EdgeColorMath.averageArgb(pixels)
        assertEquals(0xFF7F007FL, result)
    }

    @Test
    fun `large pixel array averages accurately without integer overflow`() {
        val white = 0xFFFFFFFF.toInt()
        val pixels = IntArray(10_000) { white }
        assertEquals(0xFFFFFFFFL, EdgeColorMath.averageArgb(pixels))
    }
}
