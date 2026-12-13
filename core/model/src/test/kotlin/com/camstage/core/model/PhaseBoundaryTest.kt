package com.camstage.core.model

import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class PhaseBoundaryTest {
    @Test fun legacyVaultAndPreferencesUseSafeDefaults() {
        val doc = Json.decodeFromString<ProjectDocument>("""{"id":"legacy","name":"Demo",
            "createdAtEpochMs":1,"updatedAtEpochMs":2,"aspectRatio":"PORTRAIT_9_16",
            "slides":[{"id":"s","mediaType":"IMAGE","relativeMediaPath":"media/a.jpg",
            "originalFileName":"a.jpg","widthPx":20,"heightPx":30}]}""")
        assertEquals(FillMode.UNRESOLVED, doc.slides.single().fillConfig.mode)
        val prefs = Json.decodeFromString<StagePreferences>("""{"cameraConfig":{"polygonSides":6}}""")
        assertEquals(6, prefs.cameraConfig.polygonSides)
        assertTrue(prefs.cameraConfig.isCameraEnabled)
        assertEquals(CameraLens.FRONT, prefs.cameraConfig.cameraLens)
        assertEquals(AudioMixerConfig(), prefs.audioConfig)
        assertEquals(RecordingConfig(), prefs.recordingConfig)
    }

    @Test fun invalidGeometryCannotPoisonCameraOrHitTesting() {
        val bad = CameraOverlayConfig(centerX = Float.NaN, centerY = Float.POSITIVE_INFINITY,
            radiusFraction = Float.NaN, rgbSpeed = Float.NaN, borderWidthFraction = Float.NaN,
            boxWidthFraction = Float.NaN, boxHeightFraction = Float.NEGATIVE_INFINITY)
        assertNull(StageViewport(0f,0f).cameraHit(bad,0f,0f,44f))
        assertEquals(0f, CameraLayoutMath.pixels(bad,0,0).radius,0f)
        val c = CameraLayoutMath.bounded(bad, 1f)
        assertTrue(listOf(c.centerX,c.centerY,c.radiusFraction,c.borderWidthFraction,c.rgbSpeed,
            c.boxWidthFraction,c.boxHeightFraction).all { it.isFinite() })
        assertTrue(SlideViewportMath.fit(0,0,Float.NaN,SlideFillConfig()).u(0f).isFinite())
    }

    @Test fun fullBoxOnSquareAndTallWindows() {
        for (ratio in listOf(1f,9f/21,21f/9)) for (preset in listOf(CameraSnapPreset.TOP_LEFT,
            CameraSnapPreset.BOTTOM_RIGHT,CameraSnapPreset.CENTER)) {
            val c = CameraLayoutMath.presetTarget(preset,ratio,CameraOverlayConfig(
                polygonSides = 4,boxWidthFraction = 1f,boxHeightFraction = 1f))
            assertEquals(.5f,c.centerX,0f)
            assertEquals(.5f,c.centerY,0f)
            assertTrue(CameraLayoutMath.isPointInsideCamera(1f,1f,c,ratio))
        }
    }

    @Test fun navigationSaturatesForEmptyAndOutOfRangeInput() {
        assertEquals(StageNavigator(0), StageNavigator(0).next().previous())
        assertEquals(0,StageNavigator(4,2).jumpTo(Int.MIN_VALUE).index)
        assertEquals(3,StageNavigator(4,2).jumpTo(Int.MAX_VALUE).index)
        assertTrue(SlideArrayOps.reorder(emptyList(),-1,3).isEmpty())
    }

    @Test fun emptyStrokeAndDeepUndoRedoAreSafe() {
        val empty = AnnotationStroke("a",AnnotationTool.PEN,0L,.01f,1f,emptyList())
        var h = AnnotationHistory().beginStroke(empty).commitStroke()
        assertFalse(h.canUndo)
        repeat(1000) { h = h.beginStroke(empty.copy(id = it.toString())).appendPoint(AnnotationPoint(.5f,.5f)).commitStroke() }
        repeat(1200) { h = h.undo() }
        assertTrue(h.strokes.isEmpty())
        repeat(1200) { h = h.redo() }
        assertEquals(1000,h.strokes.size)
    }
}
