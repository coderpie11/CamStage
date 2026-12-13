package com.camstage.feature.settings

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.camstage.core.model.TransitionClock
import com.camstage.core.model.TransitionType
import kotlinx.coroutines.launch

data class PreviewFrame(val from: Int, val to: Int, val type: TransitionType, val direction: Int, val progress: Float)

@Composable
fun TransitionSettings(
    initial: TransitionType,
    save: suspend (TransitionType) -> Unit,
    done: () -> Unit,
    surface: @Composable (List<Bitmap>, PreviewFrame) -> Unit,
) {
    val context = LocalContext.current
    val slides = remember { sampleSlides() }
    var selected by rememberSaveable { mutableStateOf(initial) }
    var index by rememberSaveable { mutableIntStateOf(0) }
    var frame by remember { mutableStateOf(PreviewFrame(index, index, selected, 1, 1f)) }
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }

    fun advance(direction: Int) {
        val previous = index
        index = (index + direction + slides.size) % slides.size
        frame = PreviewFrame(previous, index, selected, direction, TransitionClock.progress(selected, 0))
    }
    LaunchedEffect(index, selected) {
        if (frame.progress == 1f) return@LaunchedEffect
        val start = withFrameNanos { it }
        while (frame.progress < 1f) {
            val elapsed = (withFrameNanos { it } - start) / 1_000_000
            frame = frame.copy(progress = TransitionClock.progress(frame.type, elapsed))
        }
    }

    @Composable fun Preview(modifier: Modifier) {
        Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.weight(1f, fill = false).aspectRatio(16f / 9f)) {
                surface(slides, frame)
                Box(Modifier.matchParentSize().semantics {
                    contentDescription = "Preview slide ${index + 1} of 3. Swipe left or right."
                }.pointerInput(Unit) {
                    var distance = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { distance = 0f },
                        onHorizontalDrag = { change, dx -> change.consume(); distance += dx },
                        onDragEnd = {
                            if (distance < -24.dp.toPx()) advance(1)
                            if (distance > 24.dp.toPx()) advance(-1)
                        },
                    )
                })
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton({ advance(-1) }) { Icon(Icons.Outlined.ChevronLeft, null); Text("Prev") }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(slides.size) { i ->
                        val active = index == i
                        Box(Modifier.size(if (active) 22.dp else 7.dp, 7.dp).background(
                            if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            CircleShape))
                    }
                }
                TextButton({ advance(1) }) { Text("Next"); Icon(Icons.Outlined.ChevronRight, null) }
            }
        }
    }

    @Composable fun Choices(modifier: Modifier) {
        Column(modifier) {
            LazyVerticalGrid(GridCells.Fixed(2), Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 6.dp)) {
                items(TransitionType.entries, key = { it.name }) { type ->
                    val chosen = selected == type
                    val colors = MaterialTheme.colorScheme
                    Surface(selected = chosen, onClick = { selected = type; advance(1) }, enabled = !saving,
                        shape = MaterialTheme.shapes.large,
                        color = if (chosen) colors.primaryContainer else colors.surfaceContainerLow,
                        contentColor = if (chosen) colors.onPrimaryContainer else colors.onSurface,
                        border = BorderStroke(1.dp, if (chosen) colors.primary else colors.outlineVariant)) {
                        Row(Modifier.heightIn(min = 62.dp).padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (chosen) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                                null, Modifier.size(18.dp), if (chosen) colors.primary else colors.outline)
                            Text(type.displayName, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
            Button(onClick = {
                saving = true
                scope.launch {
                    try {
                        save(selected)
                        Toast.makeText(context, "Transition set to ${selected.displayName}", Toast.LENGTH_SHORT).show()
                        done()
                    } catch (_: java.io.IOException) {
                        saving = false
                        Toast.makeText(context, "Couldn’t save transition", Toast.LENGTH_SHORT).show()
                    }
                }
            }, enabled = !saving, modifier = Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(min = 50.dp)) {
                Text("Set Transition")
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 8.dp)) {
        if (maxHeight < 400.dp && maxWidth > maxHeight) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Preview(Modifier.weight(1f).fillMaxHeight())
                Choices(Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            val previewLimit = maxHeight * .5f
            Column {
                Preview(Modifier.fillMaxWidth().heightIn(max = previewLimit))
                Choices(Modifier.weight(1f))
            }
        }
    }
}
