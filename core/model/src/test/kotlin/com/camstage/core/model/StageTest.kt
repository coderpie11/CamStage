package com.camstage.core.model

import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class StageTest {
    @Test fun navigation() {
        val first = StageNavigator(3)
        assertSame(first, first.previous())
        assertEquals(1, first.next().index)
        val last = first.jumpTo(Int.MAX_VALUE)
        assertEquals(2, last.index)
        assertSame(last, last.next())
        assertEquals(1, last.direction)
        assertEquals(-1, last.previous().direction)
        assertEquals(0, last.jumpTo(Int.MIN_VALUE).index)
        assertEquals(0, StageNavigator(0).next().index)
    }
    @Test fun clock() {
        for (type in TransitionType.entries) {
            val values = (-1L..251L).map { TransitionClock.progress(type, it) }
            assertTrue(values.zipWithNext().all { (a,b) -> a <= b })
            assertEquals(1f, values.last(), 0f)
            if (type == TransitionType.CRISP_INSTANT_CUT) assertTrue(values.all { it == 1f })
            else {
                assertEquals(0f, values.first(), 0f)
                assertEquals(.5f, TransitionClock.progress(type, 125), .0001f)
                assertEquals(1f, TransitionClock.progress(type, 250), 0f)
            }
        }
    }
    @Test fun viewport() {
        for (preset in AspectRatioPreset.entries) {
            val aspect = preset.widthRatio.toFloat() / preset.heightRatio
            val fit = SlideViewportMath.fit(100,100,aspect,SlideFillConfig())
            assertEquals(minOf(1f,1/aspect), fit.halfWidth, .0001f)
            assertEquals(minOf(1f,aspect), fit.halfHeight, .0001f)
            val crop = SlideViewportMath.fit(100,100,aspect,SlideFillConfig(FillMode.ZOOM_PAN_FILL, zoomScale=2f,panX=.4f,panY=-.2f))
            assertEquals(0f,crop.u(.4f - 2*fit.halfWidth),.0001f)
            assertEquals(1f,crop.v(-.2f + 2*fit.halfHeight),.0001f)
        }
    }
    @Test fun preferences() {
        assertEquals(StagePreferences(), Json.decodeFromString<StagePreferences>("{}"))
        for (type in TransitionType.entries) {
            val prefs = StagePreferences(type,false,true)
            assertEquals(prefs, Json.decodeFromString<StagePreferences>(Json.encodeToString(prefs)))
        }
    }
}
