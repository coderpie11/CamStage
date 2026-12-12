package com.camstage.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FillTransformMathTest {

    private fun slide(id: String, mode: FillMode) = SlideItem(
        id = id,
        mediaType = MediaType.IMAGE,
        relativeMediaPath = "media/$id.png",
        originalFileName = "$id.png",
        widthPx = 1080,
        heightPx = 1080,
        fillConfig = SlideFillConfig(mode = mode),
    )

    @Test
    fun `clampZoom constrains scale to 1x through 4x and handles NaN`() {
        assertEquals(1.0f, FillTransformMath.clampZoom(0.25f), 0.0001f)
        assertEquals(1.0f, FillTransformMath.clampZoom(1.0f), 0.0001f)
        assertEquals(2.35f, FillTransformMath.clampZoom(2.35f), 0.0001f)
        assertEquals(4.0f, FillTransformMath.clampZoom(9.5f), 0.0001f)
        assertEquals(1.0f, FillTransformMath.clampZoom(Float.NaN), 0.0001f)
    }

    @Test
    fun `clampPan constrains normalized pan to -1 through +1 and handles NaN`() {
        assertEquals(-1.0f, FillTransformMath.clampPan(-2.5f), 0.0001f)
        assertEquals(-0.4f, FillTransformMath.clampPan(-0.4f), 0.0001f)
        assertEquals(0.75f, FillTransformMath.clampPan(0.75f), 0.0001f)
        assertEquals(1.0f, FillTransformMath.clampPan(3.2f), 0.0001f)
        assertEquals(0.0f, FillTransformMath.clampPan(Float.NaN), 0.0001f)
    }

    @Test
    fun `unresolved helpers detect queue presence and first index`() {
        val allResolved = listOf(
            slide("0", FillMode.MATCHED_FULL),
            slide("1", FillMode.AUTO_EDGE_EXTEND),
        )
        assertFalse(FillTransformMath.hasUnresolvedSlides(allResolved))
        assertEquals(-1, FillTransformMath.firstUnresolvedIndex(allResolved))
        assertTrue(FillTransformMath.unresolvedSlideIds(allResolved).isEmpty())

        val mixed = listOf(
            slide("0", FillMode.MATCHED_FULL),
            slide("1", FillMode.UNRESOLVED),
            slide("2", FillMode.SOLID_COLOR),
            slide("3", FillMode.UNRESOLVED),
        )
        assertTrue(FillTransformMath.hasUnresolvedSlides(mixed))
        assertEquals(1, FillTransformMath.firstUnresolvedIndex(mixed))
        assertEquals(listOf("1", "3"), FillTransformMath.unresolvedSlideIds(mixed))
    }
}
