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
    fun `project summary round-trips cleanly through kotlinx serialization`() {
        val original = ProjectSummary(
            id = "proj-001",
            name = "Phase 1 Demo Deck",
            aspectRatio = AspectRatioPreset.PORTRAIT_9_16,
            createdAtEpochMs = 1_700_000_000_000L,
            updatedAtEpochMs = 1_700_000_123_456L,
            lockedTransition = TransitionType.MORPH_BLUR_DISSOLVE,
            slides = listOf(
                SlideItem(
                    id = "slide-0",
                    orderIndex = 0,
                    mediaFileName = "00_intro.png",
                    mediaType = SlideMediaType.IMAGE,
                    width = 1080,
                    height = 1920,
                    overlayFileName = "slide-0.png",
                    fillConfig = SlideFillConfig(
                        mode = FillMode.BLURRED_BACKGROUND,
                        backgroundColorArgb = 0xFF111318,
                        scale = 1.25f,
                        offsetX = 0.05f,
                        offsetY = -0.02f,
                        configured = true,
                    ),
                ),
                SlideItem(
                    id = "slide-1",
                    orderIndex = 1,
                    mediaFileName = "01_clip.mp4",
                    mediaType = SlideMediaType.VIDEO,
                    width = 1920,
                    height = 1080,
                    fillConfig = SlideFillConfig(
                        mode = FillMode.AUTO_EDGE_COLOR_EXTEND,
                        configured = true,
                    ),
                ),
            ),
        )

        val encoded = json.encodeToString(ProjectSummary.serializer(), original)
        val decoded = json.decodeFromString(ProjectSummary.serializer(), encoded)

        assertEquals(original, decoded)
        assertTrue(encoded.contains("MORPH_BLUR_DISSOLVE"))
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
}
