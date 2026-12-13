package com.camstage.feature.stage

import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
            val text = ink.tool == AnnotationTool.TEXT
            var tap = true
            if (!text) ink.begin(slideId, point(down.position))
            try {
                while (true) {
                    val event = awaitPointerEvent()
                    val pointer = event.changes.firstOrNull { it.id == down.id } ?: break
                    if ((pointer.position-down.position).getDistance() > viewConfiguration.touchSlop) tap = false
                    if (!text && (!tap || ink.tool != AnnotationTool.SELECT) && pointer.position != pointer.previousPosition)
                        ink.append(point(pointer.position))
                    if (text && tap && !pointer.pressed) ink.begin(slideId, point(down.position))
                    pointer.consume()
                    if (!pointer.pressed) break
                }
            } finally { ink.commit() }
        }
    }) {
        if (ink.tool == AnnotationTool.SELECT) ink.frame?.let { bounds ->
            val accent = MaterialTheme.colorScheme.primary
            Canvas(Modifier.fillMaxSize()) {
                val corner = Offset(bounds.left * size.width, bounds.top * size.height)
                val extent = Size((bounds.right-bounds.left)*size.width, (bounds.bottom-bounds.top)*size.height)
                val pad = 5.dp.toPx()
                val start = corner - Offset(pad,pad)
                val rect = Size(extent.width+2*pad, extent.height+2*pad)
                drawRect(accent.copy(alpha=.12f), start, rect)
                drawRect(Color.White, start, rect, style = Stroke(3.dp.toPx()))
                drawRect(accent, start, rect, style = Stroke(2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(2*pad,pad))))
            }
        }
    }
    if (ink.anchor != null) TextEntry(ink)
}

@Composable
internal fun AnnotationToolbar(ink: StageAnnotations, modifier: Modifier) {
    val history = ink.history
    if (history.active != null || ink.selecting || ink.anchor != null) return
    Surface(modifier, shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = .94f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.padding(horizontal = 6.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                for (tool in AnnotationTool.entries) {
                    val (label, icon) = when (tool) {
                        AnnotationTool.PEN -> "Draw with pen" to Icons.Outlined.Edit
                        AnnotationTool.HIGHLIGHTER -> "Highlight strokes" to Icons.Outlined.Brush
                        AnnotationTool.ARROW -> "Draw arrow" to Icons.Outlined.NorthEast
                        AnnotationTool.SHAPES -> "Draw shapes" to Icons.Outlined.Category
                        AnnotationTool.TEXT -> "Add text" to Icons.Outlined.Title
                        AnnotationTool.SELECT -> "Select and move" to Icons.Outlined.OpenWith
                        AnnotationTool.ERASER -> "Erase whole objects" to Icons.Outlined.DeleteSweep
                    }
                    StageIconButton(label, { ink.choose(tool) }) {
                        val selected = tool == ink.tool
                        Icon(icon, label, Modifier.size(36.dp)
                            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent, CircleShape)
                            .padding(7.dp), tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
            if (ink.tool == AnnotationTool.SHAPES) Row(Modifier.horizontalScroll(rememberScrollState())) {
                for ((n,name) in listOf(0 to "Circle", 3 to "Triangle", 4 to "Rectangle", 5 to "Pentagon", 6 to "Hexagon")) {
                    StageTextButton("Draw " + name.lowercase(), { ink.sides = n }) {
                        Text((if (ink.sides == n) "✓ " else "") + if (n == 0) name else n.toString())
                    }
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                StageIconButton("Undo last action", ink::undo, enabled = history.canUndo) { Icon(Icons.AutoMirrored.Outlined.Undo, "Undo") }
                StageIconButton("Redo last action", ink::redo, enabled = history.canRedo) { Icon(Icons.AutoMirrored.Outlined.Redo, "Redo") }
                StageIconButton("Clear slide drawings", ink::clear, enabled = history.strokes.isNotEmpty()) { Icon(Icons.Outlined.Delete, "Clear slide") }
                StageIconButton("Download to Gallery", ink::download, enabled = !ink.downloading) {
                    Icon(Icons.Outlined.Download, "Download to Gallery")
                }
                if (ink.tool == AnnotationTool.SELECT && ink.frame != null)
                    StageTextButton("Deselect objects", ink::deselect) { Text("Deselect") }
                StageTextButton("Finish drawing", ink::toggle) { Text("Done") }
            }
            if (ink.tool != AnnotationTool.SELECT) Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                var sizes by remember { mutableStateOf(false) }
                Box {
                    val text = ink.tool == AnnotationTool.TEXT
                    val widths = if (text) listOf("Small" to .035f, "Medium" to .055f, "Large" to .09f) else listOf("Thin" to .004f, "Medium" to .009f, "Thick" to .018f)
                    StageTextButton(if (text) "Choose text size" else "Choose stroke width", { sizes = true }) {
                        Text(widths.first { it.second == (if (text) ink.fontSize else ink.width) }.first)
                    }
                    DropdownMenu(sizes, { sizes = false }) {
                        widths.forEach { (name, value) ->
                            DropdownMenuItem({ Text(name) }, { if (text) ink.fontSize = value else ink.width = value; sizes = false })
                        }
                    }
                }
                colors.forEach { (name, argb) ->
                    val chosen = ink.color == argb
                    Box(Modifier.size(48.dp).selectable(chosen) { ink.color = argb }
                        .semantics { contentDescription = name }
                        .padding(8.dp).border(if (chosen) 3.dp else 1.dp,
                            if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                        .padding(5.dp).background(Color(argb), CircleShape))
                }
            }
        }
    }
}

@Composable
private fun TextEntry(ink: StageAnnotations) {
    var value by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    AlertDialog(onDismissRequest = { ink.anchor = null }, title = { Text("Add text") },
        text = {
            OutlinedTextField(value, { value = it }, Modifier.focusRequester(focus),
                placeholder = { Text("Type here") }, minLines = 2, maxLines = 5)
            LaunchedEffect(Unit) { focus.requestFocus() }
        },
        confirmButton = {
            StageTextButton("Place text", { ink.confirmText(value) }) { Text("Confirm") }
        },
        dismissButton = {
            StageTextButton("Cancel text", { ink.anchor = null }) { Text("Cancel") }
        })
}
