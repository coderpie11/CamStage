package com.camstage.core.model

import kotlin.math.abs

/**
 * Evaluates whether imported media matches the project's target aspect ratio within tolerance.
 */
object AspectRatioMatcher {

    private const val ASPECT_TOLERANCE_FRACTION = 0.02

    /**
     * Returns `false` only if [mediaWidthPx] / [mediaHeightPx] matches [target] (`9:16` or `16:9`)
     * within a 2% relative tolerance; otherwise returns `true`.
     */
    fun needsFillConfiguration(
        mediaWidthPx: Int,
        mediaHeightPx: Int,
        target: AspectRatioPreset,
    ): Boolean {
        if (mediaWidthPx <= 0 || mediaHeightPx <= 0) return true
        val mediaRatio = mediaWidthPx.toDouble() / mediaHeightPx.toDouble()
        val targetRatio = target.widthRatio.toDouble() / target.heightRatio.toDouble()
        val relativeDelta = abs(mediaRatio - targetRatio) / targetRatio
        return relativeDelta > ASPECT_TOLERANCE_FRACTION
    }
}
