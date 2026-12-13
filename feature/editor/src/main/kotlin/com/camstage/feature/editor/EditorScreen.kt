package com.camstage.feature.editor

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.ImageDecoderDecoder
import coil.decode.VideoFrameDecoder
import coil.request.ImageRequest
import com.camstage.core.model.FillMode
import com.camstage.core.model.FillTransformMath
import com.camstage.core.model.MediaType
import com.camstage.core.model.SlideArrayOps
import com.camstage.core.model.SlideItem
import com.camstage.core.storage.vault.NonDestructiveMediaImporter
import com.camstage.core.storage.vault.ProjectVaultRepository
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    projectId: String,
    repository: ProjectVaultRepository,
    mediaImporter: NonDestructiveMediaImporter,
    onBack: () -> Unit,
    onEditSlideFill: (slideId: String) -> Unit,
    onConfigureUnresolvedSlides: () -> Unit,
    onOpenStage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val project by repository.observeProject(projectId).collectAsStateWithLifecycle(initialValue = null)

    var isImporting by remember { mutableStateOf(false) }
    var showUnresolvedStageDialog by remember { mutableStateOf(false) }

    // Local preview ordering during touch drag so drag-and-drop stays responsive before committing
    var displaySlides by remember { mutableStateOf<List<SlideItem>>(emptyList()) }
    var draggingFromIndex by remember { mutableIntStateOf(-1) }
    var draggingCurrentIndex by remember { mutableIntStateOf(-1) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(project?.slides) {
        if (draggingCurrentIndex == -1) {
            displaySlides = project?.slides.orEmpty()
        }
    }

    val offlineImageLoader = remember(context) {
        ImageLoader.Builder(context)
            .components {
                add(ImageDecoderDecoder.Factory())
                add(VideoFrameDecoder.Factory())
            }
            .build()
    }

    DisposableEffect(offlineImageLoader) {
        onDispose {
            offlineImageLoader.shutdown()
        }
    }

    val mediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                isImporting = true
                try {
                    val result = mediaImporter.importUris(projectId, uris)
                    val importedCount = result.importedSlides.size
                    if (FillTransformMath.hasUnresolvedSlides(result.importedSlides)) {
                        onConfigureUnresolvedSlides()
                    } else {
                        val msg = buildString {
                            append("Imported $importedCount ${if (importedCount == 1) "slide" else "slides"}")
                            if (result.skippedCount > 0) {
                                append(" (${result.skippedCount} skipped)")
                            }
                        }
                        snackbarHostState.showSnackbar(msg)
                    }
                } finally {
                    isImporting = false
                }
            }
        }
    }

    val compact = with(LocalDensity.current) {
        LocalWindowInfo.current.containerSize.width < 400.dp.roundToPx() || fontScale > 1.3f
    }
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back to Projects",
                        )
                    }
                },
                title = {
                    Column {
                        Text(project?.name ?: "Editor", style = MaterialTheme.typography.titleMedium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (LocalDensity.current.fontScale <= 1.3f) project?.let { doc ->
                            val count = displaySlides.size
                            Text("${doc.aspectRatio.shortBadge}   •   $count " + if (count == 1) "slide" else "slides",
                                style = MaterialTheme.typography.labelMedium, maxLines = 1,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                },
                actions = {
                    FilledTonalButton(
                        onClick = { mediaPickerLauncher.launch(arrayOf("image/*", "video/*")) },
                        enabled = !isImporting && project != null,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AddPhotoAlternate,
                            contentDescription = if (compact) "Add Media" else null,
                            modifier = Modifier.size(18.dp),
                        )
                        if (!compact) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add Media", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Button(
                        onClick = {
                            val slides = project?.slides.orEmpty()
                            if (FillTransformMath.hasUnresolvedSlides(slides)) {
                                showUnresolvedStageDialog = true
                            } else {
                                onOpenStage(projectId)
                            }
                        },
                        enabled = project != null,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.padding(end = 8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PlayArrow,
                            contentDescription = if (compact) "Stage" else null,
                            modifier = Modifier.size(18.dp),
                        )
                        if (!compact) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Stage", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .wrapContentWidth(Alignment.CenterHorizontally)
                .widthIn(max = 840.dp)
                .fillMaxWidth(),
        ) {
            if (isImporting) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            val currentProject = project
            if (currentProject == null) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Project not found",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else if (displaySlides.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "Add your first slide",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = "Choose photos, GIFs or videos for your project. Your originals stay in Gallery.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            Button(
                                onClick = { mediaPickerLauncher.launch(arrayOf("image/*", "video/*")) },
                                enabled = !isImporting,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AddPhotoAlternate,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Add Media")
                            }
                        }
                    }
                }
            } else {
                val unresolvedCount = displaySlides.count { it.fillConfig.mode == FillMode.UNRESOLVED }
                if (unresolvedCount > 0) {
                    UnresolvedFillBanner(
                        compact = compact,
                        unresolvedCount = unresolvedCount,
                        onConfigureNow = onConfigureUnresolvedSlides,
                    )
                }

                var itemHeightPx by remember { mutableFloatStateOf(160f) }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    itemsIndexed(displaySlides, key = { _, item -> item.id }) { index, slide ->
                        val isDragging = index == draggingCurrentIndex
                        val mediaFile = remember(projectId, slide.relativeMediaPath) {
                            repository.resolveProjectFile(projectId, slide.relativeMediaPath)
                        }

                        SlideSequenceCard(
                            narrow = compact,
                            index = index,
                            totalCount = displaySlides.size,
                            slide = slide,
                            mediaFile = mediaFile,
                            imageLoader = offlineImageLoader,
                            isDragging = isDragging,
                            dragTranslationY = if (isDragging) dragOffsetY else 0f,
                            onMeasuredHeight = { height ->
                                if (height > 0f) itemHeightPx = height
                            },
                            onClick = { onEditSlideFill(slide.id) },
                            onDragStart = {
                                draggingFromIndex = index
                                draggingCurrentIndex = index
                                dragOffsetY = 0f
                            },
                            onDragDelta = { deltaY ->
                                if (draggingCurrentIndex in displaySlides.indices) {
                                    dragOffsetY += deltaY
                                    val stepPx = (itemHeightPx + 10f).coerceAtLeast(80f)
                                    while (dragOffsetY > stepPx * 0.65f && draggingCurrentIndex < displaySlides.lastIndex) {
                                        val nextIndex = draggingCurrentIndex + 1
                                        displaySlides = SlideArrayOps.reorder(
                                            displaySlides,
                                            draggingCurrentIndex,
                                            nextIndex,
                                        )
                                        draggingCurrentIndex = nextIndex
                                        dragOffsetY -= stepPx
                                    }
                                    while (dragOffsetY < -stepPx * 0.65f && draggingCurrentIndex > 0) {
                                        val prevIndex = draggingCurrentIndex - 1
                                        displaySlides = SlideArrayOps.reorder(
                                            displaySlides,
                                            draggingCurrentIndex,
                                            prevIndex,
                                        )
                                        draggingCurrentIndex = prevIndex
                                        dragOffsetY += stepPx
                                    }
                                }
                            },
                            onDragEnd = {
                                val from = draggingFromIndex
                                val to = draggingCurrentIndex
                                draggingFromIndex = -1
                                draggingCurrentIndex = -1
                                dragOffsetY = 0f
                                if (from != -1 && to != -1 && from != to) {
                                    scope.launch {
                                        repository.reorderSlides(projectId, from, to)
                                    }
                                }
                            },
                            onMoveUp = {
                                if (index > 0) {
                                    scope.launch {
                                        repository.reorderSlides(projectId, index, index - 1)
                                    }
                                }
                            },
                            onMoveDown = {
                                if (index < displaySlides.lastIndex) {
                                    scope.launch {
                                        repository.reorderSlides(projectId, index, index + 1)
                                    }
                                }
                            },
                            onDelete = {
                                scope.launch {
                                    repository.deleteSlide(projectId, slide.id)
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    if (showUnresolvedStageDialog) {
        val unresolvedCount = displaySlides.count { it.fillConfig.mode == FillMode.UNRESOLVED }
        val slideWord = if (unresolvedCount == 1) "slide still needs" else "slides still need"
        AlertDialog(
            onDismissRequest = { showUnresolvedStageDialog = false },
            title = { Text("Slide Framing Required") },
            text = {
                Text(
                    text = "$unresolvedCount $slideWord background fill configured to match this project's aspect ratio before starting Stage.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showUnresolvedStageDialog = false
                        onConfigureUnresolvedSlides()
                    },
                ) {
                    Text("Configure Now")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUnresolvedStageDialog = false }) {
                    Text("Later")
                }
            },
        )
    }
}

@Composable
private fun UnresolvedFillBanner(
    compact: Boolean,
    unresolvedCount: Int,
    onConfigureNow: () -> Unit,
) {
    val label = if (unresolvedCount == 1) {
        "1 slide needs background fill"
    } else {
        "$unresolvedCount slides need background fill"
    }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            FilledTonalButton(
                onClick = onConfigureNow,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            ) {
                if (compact) Icon(Icons.Outlined.Tune, "Configure now") else Text(
                    text = "Configure Now",
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}

@Composable
private fun SlideSequenceCard(
    narrow: Boolean,
    index: Int,
    totalCount: Int,
    slide: SlideItem,
    mediaFile: File,
    imageLoader: ImageLoader,
    isDragging: Boolean,
    dragTranslationY: Float,
    onMeasuredHeight: (Float) -> Unit,
    onClick: () -> Unit,
    onDragStart: () -> Unit,
    onDragDelta: (Float) -> Unit,
    onDragEnd: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val lift by animateFloatAsState(if (isDragging) 1.02f else 1f,
        spring(stiffness = 650f), label = "Lift slide")
    val latestDragStart by androidx.compose.runtime.rememberUpdatedState(onDragStart)
    val latestDragDelta by androidx.compose.runtime.rememberUpdatedState(onDragDelta)
    val latestDragEnd by androidx.compose.runtime.rememberUpdatedState(onDragEnd)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(if (isDragging) 10f else 0f)
            .onSizeChanged { size -> onMeasuredHeight(size.height.toFloat()) }
            .graphicsLayer {
                translationY = dragTranslationY
                scaleX = lift
                scaleY = lift
            }
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isDragging) 7.dp else 1.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        border = BorderStroke(
            width = if (isDragging) 2.dp else 1.dp,
            color = if (isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Drag Handle
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .pointerInput(slide.id) {
                        detectVerticalDragGestures(
                            onDragStart = { latestDragStart() },
                            onDragEnd = { latestDragEnd() },
                            onDragCancel = { latestDragEnd() },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                latestDragDelta(dragAmount)
                            },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.DragHandle,
                    contentDescription = "Drag to reorder slide $index",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Keep the sequence number on the thumbnail, leaving room for the filename.
            Box {
                AsyncImage(
                    model = remember(mediaFile.absolutePath) {
                        ImageRequest.Builder(context).data(mediaFile).crossfade(false).build()
                    },
                    imageLoader = imageLoader,
                    contentDescription = slide.originalFileName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(if (narrow) 48.dp else 74.dp, 86.dp).clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                )
                Surface(Modifier.padding(4.dp), shape = RoundedCornerShape(7.dp),
                    color = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary) {
                    Text(index.toString(), Modifier.padding(7.dp, 3.dp),
                        style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.width(12.dp))

            // Slide metadata & badges
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = slide.originalFileName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val typeLabel = if (slide.mediaType == MediaType.VIDEO && slide.durationMs > 0L) {
                        "${slide.mediaType.badgeLabel} · ${formatDurationMs(slide.durationMs)}"
                    } else {
                        slide.mediaType.badgeLabel
                    }

                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.background,
                    ) {
                        Text(
                            text = typeLabel, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }

                    if (!narrow && slide.widthPx > 0 && slide.heightPx > 0) {
                        Text(
                            text = "${slide.widthPx}×${slide.heightPx}", maxLines = 1, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (slide.fillConfig.mode == FillMode.UNRESOLVED) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                    ) {
                        Text(
                            text = "Fill Required", maxLines = 2, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (!narrow) Icon(
                                imageVector = Icons.Outlined.Tune,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = slide.fillConfig.mode.displayChipLabel(),
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }

            // Precision Move Up / Down + Delete controls
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val moveButtons: @Composable () -> Unit = {
                    IconButton(
                        onClick = onMoveUp,
                        enabled = index > 0,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.KeyboardArrowUp,
                            contentDescription = "Move slide up",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(
                        onClick = onMoveDown,
                        enabled = index < totalCount - 1,
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.KeyboardArrowDown,
                            contentDescription = "Move slide down",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                if (narrow) moveButtons() else Row { moveButtons() }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Delete slide",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

private fun FillMode.displayChipLabel(): String = when (this) {
    FillMode.MATCHED_FULL -> "Full Match"
    FillMode.UNRESOLVED -> "Fill Required"
    FillMode.AUTO_EDGE_EXTEND -> "Edge Extend"
    FillMode.BLURRED_BACKGROUND -> "Blurred"
    FillMode.SOLID_COLOR -> "Solid Color"
    FillMode.ZOOM_PAN_FILL -> "Zoom & Pan"
}

private fun formatDurationMs(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}
