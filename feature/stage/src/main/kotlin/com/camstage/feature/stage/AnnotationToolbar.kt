package com.camstage.feature.stage

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.camstage.core.model.*

private val colors = linkedMapOf("White" to 0xFFFFFFFFL, "Black" to 0xFF000000L,
    "Red" to 0xFFEF4444L, "Yellow" to 0xFFFFDF00L, "Cyan" to 0xFF00E5FFL,
    "Green" to 0xFF22C55EL, "Indigo" to 0xFF4F46E5L, "Pink" to 0xFFEC4899L)

@Composable
internal fun DrawingSurface(ink: StageAnnotations, slideId: String) {
    Box(Modifier.fillMaxSize().pointerInput(slideId, ink) {
        awaitEachGesture {
            val down = awaitFirstDown()
            fun point(p: Offset) = AnnotationPoint(p.x / size.width, p.y / size.height)
            down.consume()
            ink.begin(slideId, point(down.position))
            try {
                while (true) {
                    val event = awaitPointerEvent()
                    val pointer = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (pointer.position != pointer.previousPosition) ink.append(point(pointer.position))
                    pointer.consume()
                    if (!pointer.pressed) break
                }
            } finally { ink.commit() }
        }
    })
}

@Composable
internal fun AnnotationToolbar(ink: StageAnnotations, modifier: Modifier) {
    val history = ink.history
    if (history.active != null) return
    Surface(modifier, shape = MaterialTheme.shapes.large, tonalElevation = 4.dp) {
        Column(Modifier.padding(horizontal = 6.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                var open by remember { mutableStateOf(false) }
                Box {
                    StageTextButton("Choose drawing tool", { open = true }) {
                        Text(ink.tool.name.lowercase().replaceFirstChar { it.uppercase() })
                        Icon(Icons.Outlined.ArrowDropDown, null)
                    }
                    DropdownMenu(open, { open = false }) {
                        AnnotationTool.entries.forEach { tool ->
                            DropdownMenuItem({ Text(tool.name.lowercase().replaceFirstChar { it.uppercase() }) },
                                { ink.tool = tool; open = false })
                        }
                    }
                }
                StageIconButton("Undo last action", ink::undo, enabled = history.canUndo) { Icon(Icons.AutoMirrored.Outlined.Undo, "Undo") }
                StageIconButton("Redo last action", ink::redo, enabled = history.canRedo) { Icon(Icons.AutoMirrored.Outlined.Redo, "Redo") }
                StageIconButton("Clear slide drawings", ink::clear, enabled = history.strokes.isNotEmpty()) { Icon(Icons.Outlined.DeleteSweep, "Clear slide") }
                StageIconButton("Download to Gallery", ink::download, enabled = !ink.downloading) {
                    Icon(Icons.Outlined.Download, "Download to Gallery")
                }
                StageTextButton("Finish drawing", ink::toggle) { Text("Done") }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                var sizes by remember { mutableStateOf(false) }
                Box {
                    val widths = listOf("Thin" to .004f, "Medium" to .009f, "Thick" to .018f)
                    StageTextButton("Choose stroke width", { sizes = true }) { Text(widths.first { it.second == ink.width }.first) }
                    DropdownMenu(sizes, { sizes = false }) {
                        widths.forEach { (name, value) ->
                            DropdownMenuItem({ Text(name) }, { ink.width = value; sizes = false })
                        }
                    }
                }
                colors.forEach { (name, argb) ->
                    val chosen = ink.color == argb
                    Box(Modifier.size(36.dp).selectable(chosen) { ink.color = argb }
                        .semantics { contentDescription = name }
                        .padding(2.dp).border(if (chosen) 3.dp else 1.dp,
                            if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                        .padding(5.dp).background(Color(argb), CircleShape))
                }
            }
        }
    }
}
