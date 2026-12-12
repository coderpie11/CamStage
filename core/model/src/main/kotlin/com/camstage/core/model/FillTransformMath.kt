package com.camstage.core.model

/**
 * Pure clamping and unresolved-queue helpers for slide framing & background fill.
 */
object FillTransformMath {
    const val MIN_ZOOM_SCALE = 1.0f
    const val MAX_ZOOM_SCALE = 4.0f
    const val MIN_PAN = -1.0f
    const val MAX_PAN = 1.0f

    fun clampZoom(scale: Float): Float =
        if (scale.isNaN()) MIN_ZOOM_SCALE else scale.coerceIn(MIN_ZOOM_SCALE, MAX_ZOOM_SCALE)

    fun clampPan(pan: Float): Float =
        if (pan.isNaN()) 0f else pan.coerceIn(MIN_PAN, MAX_PAN)

    fun clampConfig(config: SlideFillConfig): SlideFillConfig = config.copy(
        zoomScale = clampZoom(config.zoomScale),
        panX = clampPan(config.panX),
        panY = clampPan(config.panY),
    )

    fun hasUnresolvedSlides(slides: List<SlideItem>): Boolean =
        slides.any { it.fillConfig.mode == FillMode.UNRESOLVED }

    fun firstUnresolvedIndex(slides: List<SlideItem>): Int =
        slides.indexOfFirst { it.fillConfig.mode == FillMode.UNRESOLVED }

    fun unresolvedSlideIds(slides: List<SlideItem>): List<String> =
        slides.filter { it.fillConfig.mode == FillMode.UNRESOLVED }.map { it.id }
}
