package com.camstage.core.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.camstage.core.model.*

private val palette = listOf(0xFFFFFFFF, 0xFF111318, 0xFF4F46E5, 0xFF06B6D4, 0xFFEC4899,
    0xFFEF4444, 0xFFFBBF24, 0xFF34D399, 0xFF818CF8)

@Composable
private fun Swatches(label: String, selected: Long, change: (Long) -> Unit) {
    Text(label, style = MaterialTheme.typography.labelMedium)
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        palette.forEach { value ->
            Box(Modifier.size(44.dp).selectable(value == selected) { change(value) }
                .semantics { contentDescription = "$label #" + value.toString(16).takeLast(6) }
                .padding(4.dp).border(if (selected == value) 3.dp else 1.dp,
                    if (selected == value) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    CircleShape).padding(5.dp).background(Color(value), CircleShape))
        }
    }
}

@Composable
fun CameraControls(c: CameraOverlayConfig, change: (CameraOverlayConfig) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Front camera", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Switch(c.enabled, { change(c.copy(enabled = it)) })
    }
    Text("Polygon Sides", style = MaterialTheme.typography.titleSmall)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (n in listOf(0,3,4,5,6,7,8,9,10)) {
            FilterChip(c.polygonSides == n, { change(c.copy(polygonSides = n)) },
                { Text(if (n == 0) "Circle" else n.toString()) }, enabled = !c.isLocked)
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(when (c.polygonSides) {
            0 -> "Circle"
            3 -> "3 · Triangle"
            4 -> "4 · Expandable box"
            else -> c.polygonSides.toString() + "-sided polygon"
        }, Modifier.weight(1f))
        FilterChip(c.rotationDegrees == 180f,
            { change(c.copy(rotationDegrees = if (c.rotationDegrees == 0f) 180f else 0f)) },
            { Text("Flip 180°") }, enabled = !c.isLocked)
    }
    if (c.polygonSides == 4) {
        Text("Width · " + (c.boxWidthFraction * 100).toInt() + "%")
        Slider(c.boxWidthFraction, { change(c.copy(boxWidthFraction = it)) },
            enabled = !c.isLocked, valueRange = CameraLayoutMath.boxSizeRange)
        Text("Height · " + (c.boxHeightFraction * 100).toInt() + "%")
        Slider(c.boxHeightFraction, { change(c.copy(boxHeightFraction = it)) },
            enabled = !c.isLocked, valueRange = CameraLayoutMath.boxSizeRange)
    }
    Text("Border", style = MaterialTheme.typography.titleSmall)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        CameraBorderMode.entries.forEach { mode ->
            val name = when (mode) {
                CameraBorderMode.SOLID -> "Solid"
                CameraBorderMode.GRADIENT_2 -> "2-color gradient"
                CameraBorderMode.GRADIENT_3 -> "3-color gradient"
                CameraBorderMode.ANIMATED_RGB -> "Moving RGB"
            }
            FilterChip(c.borderMode == mode, { change(c.copy(borderMode = mode)) }, { Text(name) })
        }
    }
    FilterChip(c.borderWidthFraction == 0f,
        { change(c.copy(borderWidthFraction = if (c.borderWidthFraction == 0f) .055f else 0f)) },
        { Text("Borderless") })
    Text("Thickness · " + (c.borderWidthFraction * 1000).toInt()/10f + "%")
    Slider(c.borderWidthFraction, { change(c.copy(borderWidthFraction = it)) }, valueRange = 0f..0.14f)
    when (c.borderMode) {
        CameraBorderMode.ANIMATED_RGB -> {
            Text("Speed · %.2f cycles/s".format(c.rgbSpeed))
            Slider(c.rgbSpeed, { change(c.copy(rgbSpeed = it)) }, valueRange = .25f..3f)
        }
        CameraBorderMode.SOLID -> Swatches("Color", c.solidColorArgb) { change(c.copy(solidColorArgb = it)) }
        else -> {
            Swatches("Start", c.gradientColor1Argb) { change(c.copy(gradientColor1Argb = it)) }
            Swatches("End", c.gradientColor2Argb) { change(c.copy(gradientColor2Argb = it)) }
            if (c.borderMode == CameraBorderMode.GRADIENT_3)
                Swatches("Third color", c.gradientColor3Argb) { change(c.copy(gradientColor3Argb = it)) }
        }
    }
    Text("Full-screen background", style = MaterialTheme.typography.titleSmall)
    var open by remember { mutableStateOf(false) }
    fun label(bg: FullScreenCameraBackground) = bg.name.removePrefix("SOLID_").lowercase()
        .replace('_', ' ').replaceFirstChar { it.uppercase() }
    Box {
        OutlinedButton({ open = true }) { Text(label(c.fullScreenBackground)) }
        DropdownMenu(open, { open = false }) {
            FullScreenCameraBackground.entries.forEach { bg ->
                DropdownMenuItem({ Text(label(bg)) }, { open = false; change(c.copy(fullScreenBackground = bg)) })
            }
        }
    }
}
