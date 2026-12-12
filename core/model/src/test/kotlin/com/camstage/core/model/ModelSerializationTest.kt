package com.camstage.core.model

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelSerializationTest {

    private val json = Json {
        prettyPrint = false
        encodeDefaults = true
    }

    @Test
    fun `all 10 transitions are defined`() {
        val expected = setOf(
            TransitionType.CRISP_INSTANT_CUT,
            TransitionType.DYNAMIC_ZOOM_PUNCH,
            TransitionType.MOTION_BLUR_WHIP_PAN,
            TransitionType.DEPTH_CARD_PUSH_3D,
            TransitionType.RADIAL_IRIS_REVEAL,
            TransitionType.MORPH_BLUR_DISSOLVE,
            TransitionType.PARALLAX_GLIDE,
            TransitionType.ZOOM_OUT_DROP,
            TransitionType.SUBTLE_CUBE_TURN_3D,
            TransitionType.MINIMALIST_SPLIT_CURTAIN,
        )
        assertEquals(10, TransitionType.entries.size)
        assertEquals(expected, TransitionType.entries.toSet())
    }

    @Test
    fun `project document round-trips cleanly through kotlinx serialization`() {
        val original = ProjectDocument(
            id = "proj-001",
            name = "Phase 2 Demo Deck",
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            createdAtEpochMs = 1_700_000_000_000L,
            updatedAtEpochMs = 1_700_000_123_456L,
            lockedTransition = TransitionType.MORPH_BLUR_DISSOLVE,
            slides = listOf(
                SlideItem(
                    id = "slide-0",
                    mediaType = MediaType.IMAGE,
                    relativeMediaPath = "media/slide-0.png",
                    originalFileName = "intro.png",
                    widthPx = 1080,
                    heightPx = 1920,
                    durationMs = 0L,
                    fillConfig = SlideFillConfig(
                        mode = FillMode.MATCHED_FULL,
                        solidColorArgb = 0xFF111318,
                        zoomScale = 1.0f,
                        panX = 0f,
                        panY = 0f,
                    ),
                    hasSavedOverlay = true,
                    overlayRelativePath = "overlays/slide-0.png",
                ),
                SlideItem(
                    id = "slide-1",
                    mediaType = MediaType.VIDEO,
                    relativeMediaPath = "media/slide-1.mp4",
                    originalFileName = "demo_clip.mp4",
                    widthPx = 1920,
                    heightPx = 1080,
                    durationMs = 14_500L,
                    fillConfig = SlideFillConfig(
                        mode = FillMode.UNRESOLVED,
                    ),
                ),
            ),
            recordings = listOf(
                RecordingItem(
                    id = "rec-0",
                    fileName = "take_01.mp4",
                    relativePath = "recordings/take_01.mp4",
                    createdAtEpochMs = 1_700_000_200_000L,
                    durationMs = 32_100L,
                    widthPx = 1080,
                    heightPx = 1920,
                    fps = 30,
                    sizeBytes = 12_400_512L,
                ),
            ),
        )

        val encoded = json.encodeToString(ProjectDocument.serializer(), original)
        val decoded = json.decodeFromString(ProjectDocument.serializer(), encoded)

        assertEquals(original, decoded)
        assertTrue(encoded.contains("MORPH_BLUR_DISSOLVE"))

        val summary = decoded.toSummary()
        assertEquals(2, summary.slideCount)
        assertEquals(1, summary.unresolvedFillCount)
        assertEquals(1, summary.recordingCount)
    }

    @Test
    fun `enums round-trip cleanly through json`() {
        val themeEncoded = json.encodeToString(ThemeMode.serializer(), ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, json.decodeFromString(ThemeMode.serializer(), themeEncoded))

        val qualityEncoded = json.encodeToString(RecordingQuality.serializer(), RecordingQuality.FHD_1080P_60)
        assertEquals(
            RecordingQuality.FHD_1080P_60,
            json.decodeFromString(RecordingQuality.serializer(), qualityEncoded),
        )

        val border = CameraBorderConfig(
            style = CameraBorderStyle.ANIMATED_RGB,
            thicknessDp = 4.5f,
            rgbSpeed = 1.8f,
        )
        val borderEncoded = json.encodeToString(CameraBorderConfig.serializer(), border)
        assertEquals(border, json.decodeFromString(CameraBorderConfig.serializer(), borderEncoded))
    }

    @Test
    fun `legacy slide fill config without edge colors deserializes with defaults`() {
        val legacyJson = """
            {
              "mode": "SOLID_COLOR",
              "solidColorArgb": 4283385573,
              "zoomScale": 1.5,
              "panX": -0.25,
              "panY": 0.5
            }
        """.trimIndent()

        val decoded = json.decodeFromString(SlideFillConfig.serializer(), legacyJson)

        assertEquals(FillMode.SOLID_COLOR, decoded.mode)
        assertEquals(0xFF4F46E5L, decoded.solidColorArgb)
        assertEquals(1.5f, decoded.zoomScale, 0.0001f)
        assertEquals(-0.25f, decoded.panX, 0.0001f)
        assertEquals(0.5f, decoded.panY, 0.0001f)
        assertEquals(0xFF000000L, decoded.edgeTopColorArgb)
        assertEquals(0xFF000000L, decoded.edgeBottomColorArgb)
        assertEquals(0xFF000000L, decoded.edgeLeftColorArgb)
        assertEquals(0xFF000000L, decoded.edgeRightColorArgb)
    }
}
