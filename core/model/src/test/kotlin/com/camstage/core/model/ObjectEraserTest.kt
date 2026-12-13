package com.camstage.core.model

import org.junit.Assert.*
import org.junit.Test

class ObjectEraserTest {
    private fun p(x: Float, y: Float) = AnnotationPoint(x, y)
    private fun stroke(tool: AnnotationTool, vararg points: AnnotationPoint) =
        AnnotationStroke(tool.name, tool, 0xff000000, .01f, 1f, points.toList())
    private val pen = stroke(AnnotationTool.PEN, p(.1f,.2f), p(.5f,.2f), p(.5f,.8f))
    private val marker = stroke(AnnotationTool.HIGHLIGHTER, p(.1f,.6f), p(.4f,.6f))
        .copy(widthFraction = .1f)
    private fun page(vararg strokes: AnnotationStroke) = strokes.fold(AnnotationHistory()) { h, s ->
        h.beginStroke(s).commitStroke()
    }
    private fun AnnotationHistory.touch(x: Float, y: Float, aspect: Float = 1f) =
        beginStroke(stroke(AnnotationTool.ERASER, p(x,y)), aspect)

    @Test fun penHitsRemoveAllSegmentsImmediately() {
        assertTrue(page(pen).touch(.3f,.22f).strokes.isEmpty())
        assertTrue(page(pen).touch(.5f,.7f).strokes.isEmpty())
        assertEquals(listOf(pen), page(pen).touch(.25f,.5f).strokes)
    }

    @Test fun dotAndAspectCorrectDistance() {
        val dot = page(stroke(AnnotationTool.PEN, p(.5f,.5f)))
        assertTrue(dot.touch(.52f,.5f,9f/16).strokes.isEmpty())
        assertFalse(dot.touch(.52f,.5f,16f/9).strokes.isEmpty())
        assertFalse(dot.touch(.5f,.52f,9f/16).strokes.isEmpty())
    }

    @Test fun wideHighlighterUsesItsWidth() {
        assertTrue(page(marker).touch(.3f,.655f).strokes.isEmpty())
        assertFalse(page(marker).touch(.3f,.67f).strokes.isEmpty())
    }

    @Test fun arrowShaftAndBothWings() {
        val arrow = page(stroke(AnnotationTool.ARROW, p(.1f,.5f), p(.9f,.5f)).copy(widthFraction = .04f))
        assertTrue(arrow.touch(.45f,.5f).strokes.isEmpty())
        assertTrue(arrow.touch(.74f,.58f).strokes.isEmpty())
        assertTrue(arrow.touch(.74f,.42f).strokes.isEmpty())
        assertFalse(arrow.touch(.45f,.58f).strokes.isEmpty())
    }

    @Test fun rectangleEdgesAllowInsideToleranceButNotCenter() {
        val box = page(stroke(AnnotationTool.RECTANGLE, p(.8f,.8f), p(.2f,.2f)))
        for (edge in listOf(.22f,.78f)) {
            assertTrue(box.touch(edge,.5f).strokes.isEmpty())
            assertTrue(box.touch(.5f,edge).strokes.isEmpty())
        }
        assertFalse(box.touch(.5f,.5f).strokes.isEmpty())
    }

    @Test fun fastSweepAndMultipleHitsAreOneUndo() {
        val original = page(pen, marker)
        val live = original.touch(.25f,.05f).appendPoint(p(.25f,.4f))
        assertEquals(listOf(marker), live.strokes)
        val erased = live.appendPoint(p(.25f,.95f)).commitStroke()
        assertTrue(erased.strokes.isEmpty())
        assertEquals(original.cursor + 1, erased.cursor)
        assertEquals(original.strokes, erased.undo().strokes)
        assertEquals(erased, erased.undo().redo())
    }

    @Test fun tapErasesOverlappingObjectsOnly() {
        val other = marker.copy(id = "second", points = listOf(p(.3f,.2f)))
        val original = page(pen, marker, other)
        val erased = original.touch(.3f,.2f).commitStroke()
        assertEquals(listOf(marker), erased.strokes)
        assertEquals(original.strokes, erased.undo().strokes)
    }

    @Test fun missPreservesRedoAndHitBranchesHistory() {
        val undone = page(pen, marker).undo()
        assertEquals(undone, undone.touch(.9f,.9f).commitStroke())
        assertFalse(undone.touch(.3f,.2f).commitStroke().canRedo)
    }
}
