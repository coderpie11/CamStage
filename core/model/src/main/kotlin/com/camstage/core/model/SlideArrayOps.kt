package com.camstage.core.model

/**
 * Pure list operations for the 0-indexed slide presentation sequence (`0, 1, 2...`).
 */
object SlideArrayOps {

    fun reorder(
        slides: List<SlideItem>,
        fromIndex: Int,
        toIndex: Int,
    ): List<SlideItem> {
        if (slides.isEmpty() || fromIndex == toIndex) return slides
        if (fromIndex !in slides.indices || toIndex !in slides.indices) return slides

        val mutable = slides.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)
        return mutable.toList()
    }

    fun removeById(
        slides: List<SlideItem>,
        slideId: String,
    ): List<SlideItem> = slides.filterNot { it.id == slideId }

    fun appendAll(
        slides: List<SlideItem>,
        newSlides: List<SlideItem>,
    ): List<SlideItem> = if (newSlides.isEmpty()) slides else slides + newSlides
}
