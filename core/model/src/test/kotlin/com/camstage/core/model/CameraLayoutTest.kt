package com.camstage.core.model

import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class CameraLayoutTest {
    private val aspects = listOf(9f/16, 16f/9)
    private val default = CameraOverlayConfig()

    private val anchors = listOf(CameraSnapPreset.TOP_LEFT, CameraSnapPreset.TOP_RIGHT,
        CameraSnapPreset.BOTTOM_LEFT, CameraSnapPreset.BOTTOM_RIGHT, CameraSnapPreset.CENTER)

    @Test fun positionOnlySnapsPreserveAllSizeAndStyleFields() {
        for (aspect in aspects) for (sides in listOf(0, 4, 7)) for (anchor in anchors) {
            val c = default.copy(polygonSides = sides, radiusFraction = .317f, boxWidthFraction = .73f,
                boxHeightFraction = .43f, borderWidthFraction = .092f, rgbSpeed = 2.4f)
            val next = CameraLayoutMath.presetTarget(anchor, aspect, c)
            assertEquals(c.copy(preset = anchor, centerX = next.centerX, centerY = next.centerY), next)
            val dx = if (sides == 4) .365f else .317f / maxOf(1f, aspect)
            val dy = if (sides == 4) .215f else .317f * minOf(1f, aspect)
            assertEquals(listOf(dx,1-dx,dx,1-dx,.5f)[anchors.indexOf(anchor)], next.centerX, .00001f)
            assertEquals(listOf(dy,dy,1-dy,1-dy,.5f)[anchors.indexOf(anchor)], next.centerY, .00001f)
        }
    }

    @Test fun expandedSizeRestoresAfterPersistenceAndAspectChange() {
        for (aspect in aspects) for (sides in listOf(0,4,9)) {
            val c = default.copy(polygonSides = sides, radiusFraction = .28f,
                boxWidthFraction = .78f, boxHeightFraction = .49f)
            val half = CameraLayoutMath.presetTarget(CameraSnapPreset.HALF_SCREEN_CIRCLE, aspect, c)
            val full = CameraLayoutMath.presetTarget(CameraSnapPreset.FULL_SCREEN_CIRCLE, aspect, half)
            val saved = Json.decodeFromString<CameraOverlayConfig>(Json.encodeToString(full))
            for (anchor in anchors) assertEquals(CameraLayoutMath.presetTarget(anchor, 1/aspect, c),
                CameraLayoutMath.presetTarget(anchor, 1/aspect, saved))
        }
    }

    @Test fun previewDiameterEndpointsMatchStagePixels() {
        for ((w,h) in listOf(900 to 1600,1600 to 900)) for (diameter in listOf(.16f,.85f)) {
            val c = CameraLayoutMath.placed(default.copy(radiusFraction = diameter/2), w.toFloat()/h)
            assertEquals(900 * diameter, CameraLayoutMath.pixels(c,w,h).radius * 2, .001f)
        }
    }

    @Test fun pixelsKeepShortEdgeRadius() {
        for ((w,h) in listOf(900 to 1600, 1600 to 900)) {
            val circle = CameraLayoutMath.pixels(default, w, h)
            assertEquals(144f, circle.radius, .001f)
            assertEquals(.78f*w, circle.x, .001f)
            assertEquals(.80f*h, circle.y, .001f)
        }
    }

    @Test fun presetsAreDistinctAndContained() {
        for (aspect in aspects) {
            val targets = CameraSnapPreset.entries.dropLast(1).map { CameraLayoutMath.presetTarget(it, aspect) }
            assertEquals(7, targets.map { Triple(it.centerX,it.centerY,it.radiusFraction) }.distinct().size)
            targets.forEach { assertEquals(it, CameraLayoutMath.bounded(it, aspect)) }
            assertEquals(.46f, targets.last().radiusFraction, 0f)
            assertEquals(.25f, targets[5].radiusFraction, 0f)
            assertTrue(targets[0].centerX > .5f && targets[0].centerY < .5f)
            assertTrue(targets[3].centerX < .5f && targets[3].centerY > .5f)
        }
    }

    @Test fun dragCannotClipAtExtremes() {
        assertEquals(.08f, CameraLayoutMath.clampRadius(-1f), 0f)
        assertEquals(.46f, CameraLayoutMath.clampRadius(2f), 0f)
        for ((w,h) in listOf(900 to 1600, 1600 to 900)) {
            val c = CameraLayoutMath.pixels(default.copy(centerX = -1f, centerY = 2f, radiusFraction = .9f), w,h)
            assertEquals(c.radius, c.x, .001f)
            assertEquals(h - c.radius, c.y, .001f)
        }
    }

    @Test fun hitTestUsesCircleInsteadOfBoundingBox() {
        for (aspect in aspects) {
            val dx = .15f / maxOf(1f,aspect)
            val dy = .15f * minOf(1f,aspect)
            fun hit(x:Float,y:Float) = CameraLayoutMath.isPointInsideCamera(.78f+x,.80f+y,default,aspect)
            assertTrue(hit(dx,0f))
            assertTrue(hit(0f,dy))
            assertFalse(hit(dx,dy))
            assertFalse(CameraLayoutMath.isPointInsideCamera(.78f,.8f,default.copy(isCameraEnabled=false),aspect))
        }
    }

    @Test fun interpolationPreservesStyleAndEndpoints() {
        val to = CameraLayoutMath.presetTarget(CameraSnapPreset.FULL_SCREEN_CIRCLE,1f,default)
        assertEquals(default,CameraLayoutMath.lerpConfig(default,to,-1f))
        assertEquals(to,CameraLayoutMath.lerpConfig(default,to,2f))
        val mid = CameraLayoutMath.lerpConfig(default,to,.5f)
        assertEquals(.31f,mid.radiusFraction,.0001f)
        assertEquals(.64f,mid.centerX,.0001f)
        assertEquals(default.borderMode,mid.borderMode)
    }

    @Test fun preferencesReadPreviousSchemaAndRoundTrip() {
        assertEquals(default, Json.decodeFromString<StagePreferences>("""{"enableVolumeKeyNavigation":false}""").cameraConfig)
        for (mode in CameraBorderMode.entries) {
            val prefs = StagePreferences(cameraConfig = default.copy(borderMode = mode, isLocked = true,
                fullScreenBackground = FullScreenCameraBackground.SOLID_WARM_SLATE, rgbSpeed = 2.7f))
            assertEquals(prefs, Json.decodeFromString<StagePreferences>(Json.encodeToString(prefs)))
        }
    }

    @Test fun gifSignaturesIgnoreFileExtension() {
        val file = kotlin.io.path.createTempFile(suffix = ".jpg").toFile()
        try {
            for (text in listOf("GIF87a", "GIF89a", "GIF89", "PNG123")) {
                file.writeText(text)
                assertEquals(text == "GIF87a" || text == "GIF89a", file.hasGifHeader())
            }
        } finally { file.delete() }
    }

    @Test fun shapesNormalizeAndRoundTrip() {
        for (n in -1..12) {
            val expected = if (n < 3) 0 else minOf(n,10)
            assertEquals(expected, CameraLayoutMath.normalizeSides(n))
        }
        assertEquals(0,Json.decodeFromString<CameraOverlayConfig>("{}").polygonSides)
        val box = default.copy(polygonSides=4, boxWidthFraction=.8f, boxHeightFraction=.22f, rotationDegrees=180f)
        assertEquals(box, Json.decodeFromString<CameraOverlayConfig>(Json.encodeToString(box)))
    }

    @Test fun polygonEdgesAndFlip() {
        for (n in 3..10) {
            val angle = Math.PI / n
            val x = kotlin.math.sin(angle).toFloat()
            val y = kotlin.math.cos(angle).toFloat()
            assertEquals(0f, CameraLayoutMath.signedDistance(0f,1f,1f,n), .0001f)
            assertEquals(0f, CameraLayoutMath.signedDistance(x*y,y*y,1f,n), .0001f)
            assertTrue(CameraLayoutMath.signedDistance(x,y,1f,n) > 0f)
        }
        for (aspect in aspects) {
            val triangle = default.copy(polygonSides=3, centerX=.5f, centerY=.5f)
            val top = .5f - .14f * minOf(1f,aspect)
            assertTrue(CameraLayoutMath.isPointInsideCamera(.5f,top,triangle,aspect))
            assertFalse(CameraLayoutMath.isPointInsideCamera(.5f,top,triangle.copy(rotationDegrees=180f),aspect))
        }
    }

    @Test fun fullBoxLocksOnlyTheFilledAxes() {
        for (aspect in aspects) {
            val base = default.copy(polygonSides = 4, centerX = .3f, centerY = .7f)
            val wide = CameraLayoutMath.bounded(base.copy(boxWidthFraction = 1f), aspect)
            assertEquals(.5f, wide.centerX, 0f)
            assertEquals(.7f, wide.centerY, 0f)
            val tall = CameraLayoutMath.bounded(base.copy(boxHeightFraction = 1f), aspect)
            assertEquals(.3f, tall.centerX, 0f)
            assertEquals(.5f, tall.centerY, 0f)
            val full = CameraLayoutMath.bounded(tall.copy(boxWidthFraction = 2f,
                centerX = Float.NaN, centerY = -1f), aspect)
            assertEquals(1f, full.boxWidthFraction, 0f)
            assertEquals(1f, full.boxHeightFraction, 0f)
            assertEquals(.5f, full.centerX, 0f)
            assertEquals(.5f, full.centerY, 0f)
            assertEquals(full, CameraLayoutMath.bounded(full, aspect))
            assertTrue(CameraLayoutMath.isPointInsideCamera(0f, 1f, full, aspect))
        }
    }

    @Test fun boxBoundsAndSnaps() {
        for (aspect in aspects) {
            val box = CameraLayoutMath.bounded(default.copy(polygonSides=4, centerX=-1f, centerY=2f,
                boxWidthFraction=1f, boxHeightFraction=.1f),aspect)
            assertEquals(.5f,box.centerX,.0001f)
            assertEquals(.92f,box.centerY,.0001f)
            assertTrue(CameraLayoutMath.isPointInsideCamera(.9f,.95f,box,aspect))
            assertFalse(CameraLayoutMath.isPointInsideCamera(.9f,.8f,box,aspect))
            val to = CameraLayoutMath.presetTarget(CameraSnapPreset.FULL_SCREEN_CIRCLE,aspect,box)
            assertEquals(to.boxWidthFraction*aspect,to.boxHeightFraction,.0001f)
            val mid = CameraLayoutMath.lerpConfig(box,to,.5f)
            assertEquals((box.boxHeightFraction+to.boxHeightFraction)/2,mid.boxHeightFraction,.0001f)
            assertEquals(mid,CameraLayoutMath.bounded(mid,aspect))
        }
    }
}
