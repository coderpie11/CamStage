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
    val shortBadge: String,
) {
    PORTRAIT_9_16(9, 16, "9:16 Vertical", "9:16"),
    LANDSCAPE_16_9(16, 9, "16:9 Horizontal", "16:9"),
}

@Serializable
enum class MediaType(val badgeLabel: String) {
    IMAGE("IMG"),
    GIF("GIF"),
    VIDEO("VID"),
}

@Serializable
enum class FillMode {
    MATCHED_FULL,
    UNRESOLVED,
    AUTO_EDGE_EXTEND,
    BLURRED_BACKGROUND,
    SOLID_COLOR,
    ZOOM_PAN_FILL,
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
data class SlideFillConfig(
    val mode: FillMode = FillMode.UNRESOLVED,
    val solidColorArgb: Long = 0xFF000000,
    val zoomScale: Float = 1f,
    val panX: Float = 0f,
    val panY: Float = 0f,
    val edgeTopColorArgb: Long = 0xFF000000,
    val edgeBottomColorArgb: Long = 0xFF000000,
    val edgeLeftColorArgb: Long = 0xFF000000,
    val edgeRightColorArgb: Long = 0xFF000000,
)

@Serializable
data class SlideItem(
    val id: String,
    val mediaType: MediaType,
    val relativeMediaPath: String,
    val originalFileName: String,
    val widthPx: Int,
    val heightPx: Int,
    val durationMs: Long = 0L,
    val fillConfig: SlideFillConfig = SlideFillConfig(),
    val hasSavedOverlay: Boolean = false,
    val overlayRelativePath: String? = null,
)

@Serializable
data class RecordingItem(
    val id: String,
    val fileName: String,
    val relativePath: String,
    val createdAtEpochMs: Long,
    val durationMs: Long,
    val widthPx: Int,
    val heightPx: Int,
    val fps: Int,
    val sizeBytes: Long,
)

@Serializable
data class ProjectDocument(
    val id: String,
    val name: String,
    val aspectRatio: AspectRatioPreset,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val slides: List<SlideItem> = emptyList(),
    val recordings: List<RecordingItem> = emptyList(),
    val lockedTransition: TransitionType? = null,
)

@Serializable
data class ProjectSummary(
    val id: String,
    val name: String,
    val aspectRatio: AspectRatioPreset,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val slideCount: Int = 0,
    val unresolvedFillCount: Int = 0,
    val recordingCount: Int = 0,
    val lockedTransition: TransitionType? = null,
)

fun ProjectDocument.toSummary(): ProjectSummary = ProjectSummary(
    id = id,
    name = name,
    aspectRatio = aspectRatio,
    createdAtEpochMs = createdAtEpochMs,
    updatedAtEpochMs = updatedAtEpochMs,
    slideCount = slides.size,
    unresolvedFillCount = slides.count { it.fillConfig.mode == FillMode.UNRESOLVED },
    recordingCount = recordings.size,
    lockedTransition = lockedTransition,
)
