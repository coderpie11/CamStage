package com.camstage.core.model

/**
 * Pure Kotlin ARGB average color computation for Auto Edge-Color Extend fill.
 */
object EdgeColorMath {

    private const val DEFAULT_BLACK_ARGB = 0xFF000000L

    /**
     * Computes the opaque ARGB (`0xFFRRGGBB`) average of the RGB channels in [pixels].
     * Returns `0xFF000000` if [pixels] is empty.
     */
    fun averageArgb(pixels: IntArray): Long {
        if (pixels.isEmpty()) return DEFAULT_BLACK_ARGB

        var sumR = 0L
        var sumG = 0L
        var sumB = 0L

        for (argb in pixels) {
            sumR += (argb ushr 16) and 0xFF
            sumG += (argb ushr 8) and 0xFF
            sumB += argb and 0xFF
        }

        val count = pixels.size.toLong()
        val avgR = (sumR / count) and 0xFF
        val avgG = (sumG / count) and 0xFF
        val avgB = (sumB / count) and 0xFF

        return (0xFFL shl 24) or (avgR shl 16) or (avgG shl 8) or avgB
    }
}
