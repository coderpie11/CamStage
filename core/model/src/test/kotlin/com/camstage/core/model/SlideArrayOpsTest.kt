package com.camstage.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class SlideArrayOpsTest {

    private fun slide(id: String) = SlideItem(
        id = id,
        mediaType = MediaType.IMAGE,
        relativeMediaPath = "media/$id.png",
        originalFileName = "$id.png",
        widthPx = 1080,
        heightPx = 1920,
        fillConfig = SlideFillConfig(mode = FillMode.MATCHED_FULL),
    )

    @Test
    fun `reorder moves item down and up accurately`() {
        val initial = listOf(slide("0"), slide("1"), slide("2"), slide("3"))

        val movedDown = SlideArrayOps.reorder(initial, fromIndex = 0, toIndex = 2)
        assertEquals(listOf("1", "2", "0", "3"), movedDown.map { it.id })

        val movedUp = SlideArrayOps.reorder(movedDown, fromIndex = 3, toIndex = 1)
        assertEquals(listOf("1", "3", "2", "0"), movedUp.map { it.id })
    }

    @Test
    fun `reorder is a no-op for equal indices, empty list, or out-of-bounds indices`() {
        val initial = listOf(slide("a"), slide("b"))

        assertSame(initial, SlideArrayOps.reorder(initial, fromIndex = 1, toIndex = 1))
        assertSame(initial, SlideArrayOps.reorder(initial, fromIndex = -1, toIndex = 0))
        assertSame(initial, SlideArrayOps.reorder(initial, fromIndex = 0, toIndex = 5))

        val empty = emptyList<SlideItem>()
        assertSame(empty, SlideArrayOps.reorder(empty, fromIndex = 0, toIndex = 0))
    }

    @Test
    fun `removeById removes matching slide only`() {
        val initial = listOf(slide("a"), slide("b"), slide("c"))

        val removed = SlideArrayOps.removeById(initial, "b")
        assertEquals(listOf("a", "c"), removed.map { it.id })

        val unchanged = SlideArrayOps.removeById(initial, "missing")
        assertEquals(listOf("a", "b", "c"), unchanged.map { it.id })
    }

    @Test
    fun `appendAll appends new slides at end preserving order`() {
        val initial = listOf(slide("0"), slide("1"))
        val added = listOf(slide("2"), slide("3"))

        val combined = SlideArrayOps.appendAll(initial, added)
        assertEquals(listOf("0", "1", "2", "3"), combined.map { it.id })
        assertSame(initial, SlideArrayOps.appendAll(initial, emptyList()))
    }
}
