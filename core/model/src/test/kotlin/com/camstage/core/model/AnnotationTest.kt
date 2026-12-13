package com.camstage.core.model

import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class AnnotationTest {
    private val pen = AnnotationStroke("a", AnnotationTool.PEN, 0xffffffff, .01f, 1f,
        listOf(AnnotationPoint(-1f, 2f)))
    private val drawn = AnnotationHistory().beginStroke(pen).appendPoint(AnnotationPoint(.4f,-1f)).commitStroke()

    @Test fun normalizedStroke() {
        assertEquals(listOf(AnnotationPoint(0f,1f), AnnotationPoint(.4f,0f)), drawn.strokes.single().points)
        assertNull(drawn.active)
        assertFalse(AnnotationHistory().commitStroke().canUndo)
    }
    @Test fun branchingDropsRedo() {
        val undone = drawn.undo()
        assertFalse(undone.canUndo)
        assertTrue(undone.canRedo)
        assertEquals(drawn, undone.redo())
        val branch = undone.beginStroke(pen.copy(id = "b")).commitStroke()
        assertFalse(branch.canRedo)
        assertEquals("b",branch.strokes.single().id)
    }
    @Test fun clearRestoresPreviousPage() {
        val cleared = drawn.clear()
        assertTrue(cleared.strokes.isEmpty())
        assertEquals(drawn.strokes, cleared.undo().strokes)
        assertTrue(cleared.undo().redo().strokes.isEmpty())
    }
    @Test fun independentSlideHistorySurvivesJson() {
        val deck = SlideAnnotationDeck().put("a",drawn).put("b",drawn.undo())
        val restored = Json.decodeFromString<SlideAnnotationDeck>(Json.encodeToString(deck))
        assertEquals(drawn,restored["a"])
        assertTrue(restored["b"].canRedo)
        assertFalse(restored["c"].canUndo)
    }
    @Test fun shapesRetainOnlyEndpoints() {
        val arrow = drawn.beginStroke(pen.copy(tool = AnnotationTool.ARROW))
            .appendPoint(AnnotationPoint(.3f,.4f)).appendPoint(AnnotationPoint(.8f,.9f))
        assertEquals(2,arrow.active!!.points.size)
        assertEquals(.8f,arrow.active!!.points.last().x,0f)
    }
    @Test fun everySlideIsSessionOnly() {
        MediaType.entries.forEach { assertFalse(AnnotationPersistencePolicy.isPersistentSlide(it)) }
    }
}
