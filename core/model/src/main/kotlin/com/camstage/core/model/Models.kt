package com.camstage.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class ThemeMode {
    LIGHT,
    DARK,
}

@Serializable
enum class AspectRatioPreset(
    val widthRatio: Int,
    val heightRatio: Int,
    val displayLabel: String,
) {
    PORTRAIT_9_16(9, 16, "9:16 Vertical"),
    LANDSCAPE_16_9(16, 9, "16:9 Horizontal"),
}

@Serializable
enum class FillMode {
    AUTO_EDGE_COLOR_EXTEND,
    BLURRED_BACKGROUND,
    SOLID_COLOR,
    PINCH_ZOOM_PAN,
}

@Serializable
enum class TransitionType(val displayName: String) {
    CRISP_INSTANT_CUT("Crisp Instant Cut"),
    DYNAMIC_ZOOM_PUNCH("Dynamic Zoom Punch"),
    MOTION_BLUR_WHIP_PAN("Motion-Blur Whip Pan"),
    DEPTH_CARD_PUSH_3D("3D Depth Card Push"),
    RADIAL_IRIS_REVEAL("Radial Iris Reveal"),
    MORPH_BLUR_DISSOLVE("Morph Blur Dissolve"),
    PARALLAX_GLIDE("Parallax Glide"),
    ZOOM_OUT_DROP("Zoom-Out Drop"),
    SUBTLE_CUBE_TURN_3D("Subtle 3D Cube Turn"),
    MINIMALIST_SPLIT_CURTAIN("Minimalist Split Curtain"),
}

@Serializable
enum class CameraBorderStyle {
    SOLID,
    GRADIENT_2,
    GRADIENT_3,
    ANIMATED_RGB,
}

@Serializable
data class CameraBorderConfig(
    val style: CameraBorderStyle = CameraBorderStyle.SOLID,
    val thicknessDp: Float = 3f,
    val primaryColorArgb: Long = 0xFF4F46E5,
    val secondaryColorArgb: Long = 0xFF818CF8,
    val tertiaryColorArgb: Long = 0xFFF8FAFC,
    val rgbSpeed: Float = 1.0f,
)

@Serializable
enum class RecordingQuality(
    val shortEdgePx: Int,
    val longEdgePx: Int,
    val fps: Int,
    val displayLabel: String,
) {
    HD_720P_30(720, 1280, 30, "720p · 30 fps"),
    HD_720P_60(720, 1280, 60, "720p · 60 fps"),
    FHD_1080P_30(1080, 1920, 30, "1080p · 30 fps"),
    FHD_1080P_60(1080, 1920, 60, "1080p · 60 fps"),
}

@Serializable
enum class SlideMediaType {
    IMAGE,
    GIF,
    VIDEO,
}

@Serializable
data class SlideFillConfig(
    val mode: FillMode = FillMode.AUTO_EDGE_COLOR_EXTEND,
    val backgroundColorArgb: Long = 0xFF0F172A,
    val scale: Float = 1.0f,
    val offsetX: Float = 0.0f,
    val offsetY: Float = 0.0f,
    val configured: Boolean = false,
)

@Serializable
data class SlideItem(
    val id: String,
    val orderIndex: Int,
    val mediaFileName: String,
    val mediaType: SlideMediaType,
    val width: Int = 0,
    val height: Int = 0,
    val overlayFileName: String? = null,
    val fillConfig: SlideFillConfig = SlideFillConfig(),
)

@Serializable
data class ProjectSummary(
    val id: String,
    val name: String,
    val aspectRatio: AspectRatioPreset,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val slides: List<SlideItem> = emptyList(),
    val lockedTransition: TransitionType? = null,
)
