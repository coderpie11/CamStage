package com.camstage.core.model

import org.junit.Assert.*
import org.junit.Test

class DrawingStudioTest {
    private fun p(x: Float, y: Float) = AnnotationPoint(x,y)
    private fun shape(n: Int) = AnnotationStroke("shape", AnnotationTool.SHAPES, 0xff000000, .01f,
        1f, listOf(p(.2f,.2f),p(.8f,.8f)), polygonSides = n)
    private val text = textStroke("text","Hello\nStage",p(.35f,.4f),0xff000000,.055f,.2f,.15f)
    private val arrow = shape(4).copy(id="arrow", tool=AnnotationTool.ARROW,
        points=listOf(p(.8f,.5f),p(.9f,.5f)))
    private val dot = shape(4).copy(id="dot", tool=AnnotationTool.PEN, points=listOf(p(.05f,.05f)))
    private val page = listOf(shape(4),text,arrow,dot).fold(AnnotationHistory()) { h,s -> h.beginStroke(s).commitStroke() }

    @Test fun outlinesSelectAndEraseButLeaveCentersEmpty() {
        for (aspect in listOf(9f/16,16f/9)) for (n in listOf(0,3,4,5,6)) {
            val item = shape(n)
            val outline = item.outline(aspect)
            val edge = p((outline[0].x+outline[1].x)/2,(outline[0].y+outline[1].y)/2)
            assertEquals("shape",listOf(item).pick(edge,aspect))
            assertNull(listOf(item).pick(p(.5f,.5f),aspect))
            val history = AnnotationHistory().beginStroke(item).commitStroke(aspect)
            val erased = history.beginStroke(dot.copy(tool=AnnotationTool.ERASER,points=listOf(edge)),aspect).commitStroke()
            assertTrue(erased.strokes.isEmpty())
            assertEquals(history.strokes,erased.undo().strokes)
        }
    }
    @Test fun circleSelectionUsesVisibleDiameterInBothOrientations() {
        for (aspect in listOf(9f/16,16f/9)) {
            val circle = AnnotationHistory().beginStroke(shape(0)).commitStroke(aspect)
            val bounds = circle.strokes.bounds()!!
            assertEquals((bounds.right-bounds.left)*aspect,bounds.bottom-bounds.top,.0001f)
            val outside = if (aspect > 1f) p(.21f,.5f) else p(.5f,.21f)
            assertTrue(circle.strokes.marquee(InkBounds.between(outside,outside)).isEmpty())
        }
    }

    @Test(expected = IllegalArgumentException::class) fun rejectsSevenSides() { shape(7) }

    @Test fun textBoundsFollowSingleMoveWithoutMovingContainer() {
        assertEquals("Hello\nStage",text.text)
        assertEquals("text", page.strokes.pick(p(.45f,.5f),1f))
        val moved = page.move(setOf("text"),.2f,.2f)
        assertNull(moved.strokes.pick(p(.45f,.5f),1f))
        assertEquals("text", moved.strokes.pick(p(.65f,.7f),1f))
        assertEquals(shape(4),moved.strokes.first())
        assertEquals(page.strokes,moved.undo().strokes)
        assertEquals(moved,moved.undo().redo())
        val erased = moved.beginStroke(dot.copy(tool=AnnotationTool.ERASER, points=listOf(p(.65f,.7f)))).commitStroke()
        assertEquals(listOf(shape(4),arrow,dot),erased.strokes)
    }

    @Test fun marqueeAndGroupTranslationAreAtomicAndConstrained() {
        val ids = page.strokes.marquee(InkBounds.between(p(.81f,.85f),p(.15f,.15f)))
        assertEquals(setOf("shape","text","arrow"),ids)
        val moved = page.move(ids, .5f, -.5f)
        assertEquals(page.cursor+1,moved.cursor)
        assertEquals(dot,moved.strokes.last())
        for (i in 0..2) {
            val a = page.strokes[i].points.first()
            val b = moved.strokes[i].points.first()
            assertEquals(.1f,b.x-a.x,.0001f)
            assertEquals(-.2f,b.y-a.y,.0001f)
        }
        assertEquals(page.strokes,moved.undo().strokes)
        assertEquals(moved,moved.undo().redo())
        assertEquals("arrow",moved.strokes.pick(p(.95f,.3f),1f))
        assertEquals(moved,moved.move(ids,0f,0f))
    }
}
