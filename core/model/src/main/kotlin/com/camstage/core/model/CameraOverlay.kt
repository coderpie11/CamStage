package com.camstage.core.model

import kotlinx.serialization.Serializable
import kotlin.math.*

@Serializable
data class PolygonShapeSpec(val sides: Int = 0) {
    companion object {
        fun normalizeSides(rawSides: Int) = if (rawSides < 3) 0 else minOf(10, rawSides)
    }
}

@Serializable
enum class CameraSnapPreset {
    TOP_RIGHT, TOP_LEFT, BOTTOM_RIGHT, BOTTOM_LEFT, HALF_SCREEN_CIRCLE, FULL_SCREEN_CIRCLE, CUSTOM
}

@Serializable
enum class CameraBorderMode { SOLID, GRADIENT_2, GRADIENT_3, ANIMATED_RGB }

@Serializable
enum class FullScreenCameraBackground(val argb: Long) {
    BLURRED_CURRENT_SLIDE(0xFF111318), SOLID_CHARCOAL(0xFF111318), SOLID_OBSIDIAN(0xFF07080C),
    SOLID_DEEP_INDIGO(0xFF191944), SOLID_WARM_SLATE(0xFF393639)
}

@Serializable
data class CameraOverlayConfig(
    val polygonSides: Int = 0,
    val boxWidthFraction: Float = .36f,
    val boxHeightFraction: Float = .36f,
    val rotationDegrees: Float = 0f,
    val enabled: Boolean = true,
    val preset: CameraSnapPreset = CameraSnapPreset.BOTTOM_RIGHT,
    val centerX: Float = .78f,
    val centerY: Float = .80f,
    val radiusFraction: Float = .16f,
    val isLocked: Boolean = false,
    val borderWidthFraction: Float = .055f,
    val borderMode: CameraBorderMode = CameraBorderMode.ANIMATED_RGB,
    val solidColorArgb: Long = 0xFFFFFFFF,
    val gradientColor1Argb: Long = 0xFF4F46E5,
    val gradientColor2Argb: Long = 0xFF06B6D4,
    val gradientColor3Argb: Long = 0xFFEC4899,
    val rgbSpeed: Float = 1f,
    val fullScreenBackground: FullScreenCameraBackground = FullScreenCameraBackground.BLURRED_CURRENT_SLIDE,
)

data class CameraCircle(val x: Float, val y: Float, val radius: Float)

object CameraLayoutMath {
    val boxSizeRange = .16f..1f

    private fun clampAxis(center: Float, halfExtent: Float): Float =
        if (halfExtent >= .5f || !center.isFinite()) .5f else center.coerceIn(halfExtent, 1f - halfExtent)

    fun normalizeSides(rawSides: Int) = PolygonShapeSpec.normalizeSides(rawSides)

    fun normalized(c: CameraOverlayConfig) = c.copy(
        polygonSides = normalizeSides(c.polygonSides),
        boxWidthFraction = c.boxWidthFraction.coerceIn(boxSizeRange),
        boxHeightFraction = c.boxHeightFraction.coerceIn(boxSizeRange),
        rotationDegrees = if (c.rotationDegrees == 180f) 180f else 0f,
    )

    // Fold onto the nearest edge, with one vertex pointing up. Coordinates use positive Y up.
    fun signedDistance(x: Float, y: Float, radius: Float, sides: Int, flip: Boolean = false): Float {
        val n = normalizeSides(sides)
        if (n == 0) return hypot(x,y) - radius
        val half = PI / n
        val angle = atan2(x.toDouble(), y.toDouble()) + (if (flip) PI else 0.0)
        val folded = angle - (floor(angle / (2*half)) * 2 + 1) * half
        val length = hypot(x,y)
        val along = maxOf(0.0, abs(length * sin(folded)) - radius * sin(half))
        val normal = length * cos(folded) - radius * cos(half)
        return (hypot(along, normal) * sign(normal)).toFloat()
    }

    fun clampRadius(radiusFraction: Float) = radiusFraction.coerceIn(.10f, .46f)

    fun clampCenter(centerX: Float, centerY: Float, radiusFraction: Float, stageAspectRatio: Float): Pair<Float, Float> {
        require(stageAspectRatio > 0)
        val radius = clampRadius(radiusFraction)
        val dx = radius / maxOf(1f, stageAspectRatio)
        val dy = radius * minOf(1f, stageAspectRatio)
        return clampAxis(centerX, dx) to clampAxis(centerY, dy)
    }

    fun bounded(config: CameraOverlayConfig, aspect: Float): CameraOverlayConfig {
        val shape = normalized(config)
        val (x, y) = if (shape.polygonSides == 4) {
            val dx = shape.boxWidthFraction / 2
            val dy = shape.boxHeightFraction / 2
            clampAxis(shape.centerX, dx) to clampAxis(shape.centerY, dy)
        } else clampCenter(config.centerX, config.centerY, config.radiusFraction, aspect)
        return shape.copy(centerX = x, centerY = y, radiusFraction = clampRadius(config.radiusFraction),
            borderWidthFraction = config.borderWidthFraction.coerceIn(0f, .14f), rgbSpeed = config.rgbSpeed.coerceIn(.25f, 3f))
    }

    fun pixels(config: CameraOverlayConfig, width: Int, height: Int): CameraCircle {
        val c = bounded(config, width.toFloat() / height)
        return CameraCircle(c.centerX * width, c.centerY * height, c.radiusFraction * minOf(width, height))
    }

    fun presetTarget(preset: CameraSnapPreset, stageAspectRatio: Float,
                     base: CameraOverlayConfig = CameraOverlayConfig()): CameraOverlayConfig {
        val margin = .20f
        val x = margin / maxOf(1f, stageAspectRatio)
        val y = margin * minOf(1f, stageAspectRatio)
        val c = base.copy(preset = preset, radiusFraction = .16f)
        val target = when (preset) {
            CameraSnapPreset.TOP_RIGHT -> c.copy(centerX = 1-x, centerY = y)
            CameraSnapPreset.TOP_LEFT -> c.copy(centerX = x, centerY = y)
            CameraSnapPreset.BOTTOM_RIGHT -> c.copy(centerX = 1-x, centerY = 1-y)
            CameraSnapPreset.BOTTOM_LEFT -> c.copy(centerX = x, centerY = 1-y)
            CameraSnapPreset.HALF_SCREEN_CIRCLE -> c.copy(centerX = .5f, centerY = .5f, radiusFraction = .25f)
            CameraSnapPreset.FULL_SCREEN_CIRCLE -> c.copy(centerX = .5f, centerY = .5f, radiusFraction = .46f)
            CameraSnapPreset.CUSTOM -> bounded(base.copy(preset = preset), stageAspectRatio)
        }
        if (base.polygonSides != 4 || preset == CameraSnapPreset.CUSTOM) return target
        val diameter = target.radiusFraction * 2
        return bounded(target.copy(boxWidthFraction = diameter / maxOf(1f, stageAspectRatio),
            boxHeightFraction = diameter * minOf(1f, stageAspectRatio)), stageAspectRatio)
    }

    fun isPointInsideCamera(normX: Float, normY: Float, config: CameraOverlayConfig, stageAspectRatio: Float): Boolean {
        val c = bounded(config, stageAspectRatio)
        val dx = (normX - c.centerX) * maxOf(1f, stageAspectRatio)
        val dy = (normY - c.centerY) / minOf(1f, stageAspectRatio)
        if (!c.enabled) return false
        if (c.polygonSides == 4) return abs(normX - c.centerX) <= c.boxWidthFraction/2 &&
            abs(normY - c.centerY) <= c.boxHeightFraction/2
        return signedDistance(dx, -dy, c.radiusFraction, c.polygonSides, c.rotationDegrees == 180f) <= 0f
    }

    fun lerpConfig(from: CameraOverlayConfig, to: CameraOverlayConfig, easedT: Float): CameraOverlayConfig {
        if (easedT <= 0) return from
        if (easedT >= 1) return to
        fun mix(a: Float, b: Float) = a + (b - a) * easedT
        return to.copy(centerX = mix(from.centerX, to.centerX), centerY = mix(from.centerY, to.centerY),
            boxWidthFraction = mix(from.boxWidthFraction, to.boxWidthFraction),
            boxHeightFraction = mix(from.boxHeightFraction, to.boxHeightFraction),
            radiusFraction = mix(from.radiusFraction, to.radiusFraction))
    }
}
