package com.camstage.core.model

import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class CameraLensTest {
    @Test fun legacyPreferencesDefaultToEnabledFrontCamera() {
        val config = Json.decodeFromString(CameraOverlayConfig.serializer(), "{}")
        assertTrue(config.isCameraEnabled)
        assertEquals(CameraLens.FRONT, config.cameraLens)
    }

    @Test fun oldDisabledCameraStaysOffAndKeepsItsShape() {
        val old = Json.decodeFromString(CameraOverlayConfig.serializer(), """{"enabled":false,"polygonSides":4}""")
        assertFalse(old.isCameraEnabled)
        assertEquals(4, old.polygonSides)
        assertNull(StageViewport(900f,1600f).cameraHit(old, 702f, 1280f, 44f))
    }

    @Test fun rearLensAndOffStateRoundTripAndSurviveLayoutChanges() {
        val config = CameraOverlayConfig(isCameraEnabled = false, cameraLens = CameraLens.BACK)
        val prefs = StagePreferences(cameraConfig = config)
        val saved = Json.encodeToString(StagePreferences.serializer(), prefs)
        assertTrue(saved.contains("isCameraEnabled"))
        assertEquals(prefs, Json.decodeFromString(StagePreferences.serializer(), saved))
        val snapped = CameraLayoutMath.presetTarget(CameraSnapPreset.TOP_LEFT, 16f / 9, config)
        assertFalse(snapped.isCameraEnabled)
        assertEquals(CameraLens.BACK, snapped.cameraLens)
    }

    @Test fun onlyFrontIsMirroredEvenWithReflectedCameraBuffers() {
        assertTrue(CameraLens.FRONT.needsHorizontalFlip(-1f))
        assertFalse(CameraLens.FRONT.needsHorizontalFlip(.85f))
        assertFalse(CameraLens.BACK.needsHorizontalFlip(-.85f))
        assertTrue(CameraLens.BACK.needsHorizontalFlip(1f))
    }
}
