package com.camstage.feature.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.camstage.core.model.*
import com.camstage.core.theme.studioChoiceColors
import kotlin.math.*

@Composable
internal fun CameraSizePreview(config: CameraOverlayConfig, save: (CameraOverlayConfig) -> Unit) {
    var portrait by rememberSaveable { mutableStateOf(true) }
    val aspect = if (portrait) 9f/16 else 16f/9
    val placed = CameraLayoutMath.placed(config, aspect)
    val custom = CameraLayoutMath.customSize(config)
    val expanded = placed.sizeBeforeExpansion != null
    // Sizing while expanded explicitly returns to the normal centered overlay.
    fun resize(next: CameraOverlayConfig) {
        save(CameraLayoutMath.placed(if (expanded) next.copy(preset = CameraSnapPreset.CENTER) else next, aspect))
    }
    Surface(Modifier.fillMaxWidth().padding(top = 8.dp), shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Camera Size & Stage Preview", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (vertical in listOf(true, false)) {
                    FilterChip(portrait == vertical, { portrait = vertical },
                        { Text(if (vertical) "9:16 Portrait" else "16:9 Landscape") },
                        colors = studioChoiceColors())
                }
            }
            Canvas(Modifier.heightIn(max = 248.dp).aspectRatio(aspect)
                .semantics { contentDescription = "Sample slide with camera at ${placed.preset.name.lowercase().replace('_',' ')}" }) {
                drawSample(placed)
            }
            Spacer(Modifier.height(6.dp))
            for ((left,right) in listOf(CameraSnapPreset.TOP_LEFT to CameraSnapPreset.TOP_RIGHT,
                CameraSnapPreset.BOTTOM_LEFT to CameraSnapPreset.BOTTOM_RIGHT)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (anchor in listOf(left,right)) {
                        FilterChip(config.preset == anchor, { save(CameraLayoutMath.presetTarget(anchor, aspect, config)) },
                            { Text(anchor.name.lowercase().replace('_',' ').replaceFirstChar { it.uppercase() }) },
                            modifier = Modifier.weight(1f), colors = studioChoiceColors(), enabled = !config.isLocked)
                    }
                }
            }
            if (config.isLocked) Text("Unlock on Stage to move or resize.", style = MaterialTheme.typography.bodySmall)
            if (expanded) Text("Expanded on Stage. Adjusting size returns to the saved layout at center.",
                style = MaterialTheme.typography.bodySmall)
            if (custom.polygonSides == 4) {
                SizeSlider("Box Width", custom.boxWidthFraction, CameraLayoutMath.boxSizeRange, !config.isLocked) {
                    resize(custom.copy(boxWidthFraction = it))
                }
                SizeSlider("Box Height", custom.boxHeightFraction, CameraLayoutMath.boxSizeRange, !config.isLocked) {
                    resize(custom.copy(boxHeightFraction = it))
                }
            } else {
                SizeSlider("Camera Size", custom.radiusFraction * 2, CameraLayoutMath.diameterRange, !config.isLocked) {
                    resize(custom.copy(radiusFraction = it / 2))
                }
                Text("Diameter as a share of the shorter edge", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun SizeSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>,
                       enabled: Boolean, change: (Float) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Text("${(value * 100).roundToInt()}%", color = MaterialTheme.colorScheme.primary)
    }
    Slider(value.coerceIn(range), change, enabled = enabled, valueRange = range,
        steps = ((range.endInclusive - range.start) * 100).roundToInt() - 1)
}

private fun DrawScope.drawSample(c: CameraOverlayConfig) {
    val w = size.width
    val h = size.height
    drawRect(Brush.linearGradient(listOf(Color(0xFF292D39), Color(0xFF11131A))))
    for (i in 1..9) {
        drawLine(Color(0x18FFFFFF), Offset(w*i/10,0f), Offset(w*i/10,h))
        drawLine(Color(0x18FFFFFF), Offset(0f,h*i/10), Offset(w,h*i/10))
    }
    drawLine(Color(0xFFFF888E), Offset(.09f*w,.15f*h), Offset(.32f*w,.15f*h), .04f*size.minDimension)
    drawLine(Color.White, Offset(.09f*w,.25f*h), Offset(.65f*w,.25f*h), .055f*size.minDimension)
    for (i in 0..5) {
        val height = (.13f + i*.055f)*h
        drawRect(Color(0xFFE55261), Offset((.09f+.14f*i)*w, .88f*h-height), androidx.compose.ui.geometry.Size(.10f*w,height))
    }
    val center = Offset(c.centerX*w, c.centerY*h)
    val radius = size.minDimension*c.radiusFraction
    val hw = if (c.polygonSides == 4) w*c.boxWidthFraction/2 else radius
    val hh = if (c.polygonSides == 4) h*c.boxHeightFraction/2 else radius
    val bounds = Rect(center.x-hw,center.y-hh,center.x+hw,center.y+hh)
    val path = Path().apply {
        when (c.polygonSides) {
            0 -> addOval(bounds)
            4 -> addRect(bounds)
            else -> {
                for (i in 0 until c.polygonSides) {
                    val angle = i*2*PI/c.polygonSides + Math.toRadians(c.rotationDegrees.toDouble())
                    val x = center.x + radius*sin(angle).toFloat()
                    val y = center.y - radius*cos(angle).toFloat()
                    if (i == 0) moveTo(x,y) else lineTo(x,y)
                }
                close()
            }
        }
    }
    val r = min(hw,hh)
    clipPath(path) {
        drawRect(Color(0xFF508493))
        drawCircle(Color(0xFFD6F3FA), .32f*r, center - Offset(0f,.23f*r))
        drawCircle(Color(0xFFD6F3FA), .7f*r, center + Offset(0f,.92f*r))
        val colors = when (c.borderMode) {
            CameraBorderMode.SOLID -> listOf(c.solidColorArgb,c.solidColorArgb)
            CameraBorderMode.GRADIENT_2 -> listOf(c.gradientColor1Argb,c.gradientColor2Argb)
            CameraBorderMode.GRADIENT_3 -> listOf(c.gradientColor1Argb,c.gradientColor2Argb,c.gradientColor3Argb)
            CameraBorderMode.ANIMATED_RGB -> emptyList()
        }
        val brush = if (colors.isEmpty()) Brush.sweepGradient(listOf(Color.Red,Color.Green,Color.Blue,Color.Red),center)
            else Brush.linearGradient(colors.map { Color(it) }, bounds.bottomLeft, bounds.topRight)
        if (c.borderWidthFraction > 0) drawPath(path,brush,style = Stroke(2*r*c.borderWidthFraction))
    }
}
