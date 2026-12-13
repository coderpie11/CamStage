package com.camstage.feature.stage

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.*
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties

private class HintPosition(private val gap: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize,
                                   layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val x = anchorBounds.center.x - popupContentSize.width / 2
        val above = anchorBounds.top - gap - popupContentSize.height
        val y = if (above >= gap) above else anchorBounds.bottom + gap
        return IntOffset(x.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0)),
            y.coerceIn(0, (windowSize.height - popupContentSize.height).coerceAtLeast(0)))
    }
}

@Composable
private fun StageHint(label: String, content: @Composable () -> Unit) {
    var held by remember { mutableStateOf(false) }
    // Observe before the Material button. Short taps, keyboard and accessibility clicks
    // stay with Material. Only a sustained hold takes ownership of the release.
    Box(Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val finished = withTimeoutOrNull(300L) {
                val up = waitForUpOrCancellation(PointerEventPass.Initial)
                if (up != null && up.uptimeMillis - down.uptimeMillis >= 300L) up.consume()
                true
            }
            if (finished == null) {
                held = true
                try {
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed && it.id == down.id })
                } finally {
                    held = false
                }
            }
        }
    }) {
        content()
        if (held) {
            val gap = with(LocalDensity.current) { 6.dp.roundToPx() }
            Popup(popupPositionProvider = remember(gap) { HintPosition(gap) },
                properties = PopupProperties(focusable = false, dismissOnClickOutside = false)) {
                Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.onSurface,
                    contentColor = MaterialTheme.colorScheme.surface, shadowElevation = 4.dp) {
                    Text(label, Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
internal fun StageIconButton(label: String, onClick: () -> Unit, enabled: Boolean = true,
                             content: @Composable () -> Unit) {
    StageHint(label) { IconButton(onClick, modifier = Modifier.semantics { contentDescription = label }, enabled = enabled, content = content) }
}

@Composable
internal fun StageTextButton(label: String, onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
    StageHint(label) { TextButton(onClick, modifier = Modifier.semantics { contentDescription = label }, content = content) }
}
