package com.camstage.core.model

import org.junit.Assert.*
import org.junit.Test

class StageViewportTest {
    private val box = CameraOverlayConfig(polygonSides = 4, centerX = .5f, centerY = .5f,
        boxWidthFraction = .5f, boxHeightFraction = .5f)

    @Test fun screenOffsetsAndAllEightHandlesMapToTheBlittedBox() {
        for (v in listOf(StageViewport(900f, 1600f, top = 210f), StageViewport(1600f, 900f, left = 180f))) {
            for (width in listOf(.5f, 1f)) for (height in listOf(.5f, 1f)) {
                val c = box.copy(boxWidthFraction = width, boxHeightFraction = height)
                for ((i, j) in CameraBoxPixels.handles) {
                    val x = v.left + v.width * (.5f + i * width / 2)
                    val y = v.top + v.height * (.5f + j * height / 2)
                    assertEquals(i to j, v.cameraHit(c, x, y, 44f))
                }
                assertEquals(0 to 0, v.cameraHit(c, v.left + v.width / 2, v.top + v.height / 2, 44f))
                assertNull(v.cameraHit(c, v.left - 1, v.top, 44f))
            }
        }
    }

    @Test fun circularRadiusAndCornerPriorityBeforeEdgeAndBody() {
        val v = StageViewport(240f, 400f)
        assertEquals(-1 to -1, v.cameraHit(box, 104f, 100f, 44f))
        assertEquals(0 to -1, v.cameraHit(box, 105f, 100f, 44f))
        assertEquals(0 to 0, v.cameraHit(box, 120f, 150f, 44f))
        assertNull(v.cameraHit(box, 21f, 61f, 44f))
        assertNull(v.cameraHit(box.copy(isLocked = true), 120f, 150f, 44f))
    }
}
