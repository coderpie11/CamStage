package com.camstage.feature.editor

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Pinch
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.ImageDecoderDecoder
import coil.decode.VideoFrameDecoder
import coil.request.ImageRequest
import com.camstage.core.model.AspectRatioPreset
import com.camstage.core.model.FillMode
import com.camstage.core.model.FillTransformMath
import com.camstage.core.model.SlideFillConfig
import com.camstage.core.model.SlideItem
import com.camstage.core.storage.vault.ProjectVaultRepository
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

private data class FillPresetSwatch(
    val label: String,
    val argb: Long,
)

private val curatedSwatches = listOf(
    FillPresetSwatch("Black", 0xFF000000L),
    FillPresetSwatch("White", 0xFFFFFFFFL),
    FillPresetSwatch("Charcoal", 0xFF111318L),
    FillPresetSwatch("Off-White", 0xFFF8FAACL.let { 0xFFF8FAFCL }),
    FillPresetSwatch("Slate", 0xFF0F172AL),
    FillPresetSwatch("Indigo", 0xFF4F46E5L),
    FillPresetSwatch("Teal", 0xFF0D9488L),
    FillPresetSwatch("Warm Gray", 0xFF78716CL),
)

private data class SelectableFillOption(
    val mode: FillMode,
    val label: String,
    val icon: ImageVector,
)

private val fillOptions = listOf(
    SelectableFillOption(FillMode.AUTO_EDGE_EXTEND, "Edge Extend", Icons.Outlined.AutoAwesome),
    SelectableFillOption(FillMode.BLURRED_BACKGROUND, "Blurred", Icons.Outlined.BlurOn),
    SelectableFillOption(FillMode.SOLID_COLOR, "Solid Color", Icons.Outlined.Palette),
    SelectableFillOption(FillMode.ZOOM_PAN_FILL, "Zoom & Pan", Icons.Outlined.Pinch),
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SlideFillEditorScreen(
    projectId: String,
    initialSlideId: String?,
    queueUnresolvedOnly: Boolean,
    repository: ProjectVaultRepository,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val project by repository.observeProject(projectId).collectAsStateWithLifecycle(initialValue = null)

    var queueIds by remember(projectId, initialSlideId, queueUnresolvedOnly) {
        mutableStateOf<List<String>?>(null)
    }
    var queueIndex by remember(projectId, initialSlideId, queueUnresolvedOnly) {
        mutableIntStateOf(0)
    }

    LaunchedEffect(project, initialSlideId, queueUnresolvedOnly) {
        val doc = project ?: return@LaunchedEffect
        if (queueIds == null) {
            val resolvedQueue = if (queueUnresolvedOnly) {
                FillTransformMath.unresolvedSlideIds(doc.slides)
            } else if (initialSlideId != null) {
                listOf(initialSlideId)
            } else {
                emptyList()
            }
            if (resolvedQueue.isEmpty()) {
                onDone()
            } else {
                queueIds = resolvedQueue
                queueIndex = 0
            }
        }
    }

    val activeSlideId = queueIds?.getOrNull(queueIndex)
    val activeSlide = project?.slides?.firstOrNull { it.id == activeSlideId }

    val offlineImageLoader = remember(context) {
        ImageLoader.Builder(context)
            .components {
                add(ImageDecoderDecoder.Factory())
                add(VideoFrameDecoder.Factory())
            }
            .build()
    }

    DisposableEffect(offlineImageLoader) {
        onDispose { offlineImageLoader.shutdown() }
    }

    var selectedMode by remember { mutableStateOf(FillMode.AUTO_EDGE_EXTEND) }
    var solidColorArgb by remember { mutableLongStateOf(0xFF000000L) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(activeSlide?.id) {
        val slide = activeSlide ?: return@LaunchedEffect
        val cfg = slide.fillConfig
        selectedMode = when (cfg.mode) {
            FillMode.UNRESOLVED -> FillMode.AUTO_EDGE_EXTEND
            FillMode.MATCHED_FULL -> FillMode.AUTO_EDGE_EXTEND
            else -> cfg.mode
        }
        solidColorArgb = cfg.solidColorArgb
        zoomScale = FillTransformMath.clampZoom(cfg.zoomScale)
        panX = FillTransformMath.clampPan(cfg.panX)
        panY = FillTransformMath.clampPan(cfg.panY)
    }

    val totalInQueue = queueIds?.size ?: 0
    val hasMoreInQueue = queueUnresolvedOnly && queueIndex < (totalInQueue - 1)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onDone, enabled = !isSaving) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Close Fill Editor",
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = if (queueUnresolvedOnly && totalInQueue > 0) {
                                "Configure Slide ${queueIndex + 1} of $totalInQueue"
                            } else {
                                "Slide Fit & Fill"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        activeSlide?.let { slide ->
                            Text(
                                text = slide.originalFileName,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                },
                actions = {
                    Button(
                        onClick = {
                            val slide = activeSlide ?: return@Button
                            scope.launch {
                                isSaving = true
                                try {
                                    val newConfig = SlideFillConfig(
                                        mode = selectedMode,
                                        solidColorArgb = solidColorArgb,
                                        zoomScale = FillTransformMath.clampZoom(zoomScale),
                                        panX = FillTransformMath.clampPan(panX),
                                        panY = FillTransformMath.clampPan(panY),
                                        edgeTopColorArgb = slide.fillConfig.edgeTopColorArgb,
                                        edgeBottomColorArgb = slide.fillConfig.edgeBottomColorArgb,
                                        edgeLeftColorArgb = slide.fillConfig.edgeLeftColorArgb,
                                        edgeRightColorArgb = slide.fillConfig.edgeRightColorArgb,
                                    )
                                    repository.updateSlideFillConfig(
                                        projectId = projectId,
                                        slideId = slide.id,
                                        fillConfig = newConfig,
                                    )
                                    if (hasMoreInQueue) {
                                        queueIndex += 1
                                    } else {
                                        onDone()
                                    }
                                } finally {
                                    isSaving = false
                                }
                            }
                        },
                        enabled = activeSlide != null && !isSaving,
                        modifier = Modifier.padding(end = 10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = when {
                                !queueUnresolvedOnly -> "Save"
                                hasMoreInQueue -> "Save & Next"
                                else -> "Save & Done"
                            },
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
    ) { innerPadding ->
        val currentProject = project
        val slide = activeSlide
        if (currentProject == null || slide == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Loading slide...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return@Scaffold
        }

        val mediaFile = remember(projectId, slide.relativeMediaPath) {
            repository.resolveProjectFile(projectId, slide.relativeMediaPath)
        }

        var expanded by remember(slide.id) { mutableStateOf(false) }
        if (expanded) {
            Dialog(onDismissRequest = { expanded = false },
                properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    SlideFillPreviewStage(
                        aspectRatioPreset = currentProject.aspectRatio, slide = slide,
                        mediaFile = mediaFile, imageLoader = offlineImageLoader,
                        selectedMode = selectedMode, solidColorArgb = solidColorArgb,
                        zoomScale = zoomScale, panX = panX, panY = panY,
                        fullScreen = true,
                        onTransformChange = { scale, x, y ->
                            selectedMode = FillMode.ZOOM_PAN_FILL
                            zoomScale = scale; panX = x; panY = y
                        },
                    )
                    Row(Modifier.align(Alignment.TopEnd).padding(16.dp).background(MaterialTheme.colorScheme.surface),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { zoomScale = 1f; panX = 0f; panY = 0f }) { Text("Reset") }
                        Button(onClick = { expanded = false }) { Text("Done") }
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Accurate Live Preview Canvas locked to project aspect ratio
            Box {
            SlideFillPreviewStage(
                onExpand = { expanded = true },
                aspectRatioPreset = currentProject.aspectRatio,
                slide = slide,
                mediaFile = mediaFile,
                imageLoader = offlineImageLoader,
                selectedMode = selectedMode,
                solidColorArgb = solidColorArgb,
                zoomScale = zoomScale,
                panX = panX,
                panY = panY,
                onTransformChange = { newScale, newPanX, newPanY ->
                    zoomScale = newScale
                    panX = newPanX
                    panY = newPanY
                },
            )

                IconButton(onClick = { expanded = true }, modifier = Modifier.align(Alignment.TopEnd)) {
                    Icon(Icons.Outlined.Fullscreen, contentDescription = "Expand framing preview")
                }
            }

            // Fill Mode Selector
            Text(
                text = "Background Fill Mode",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                fillOptions.forEach { option ->
                    FilterChip(
                        selected = selectedMode == option.mode,
                        onClick = { selectedMode = option.mode },
                        leadingIcon = {
                            Icon(
                                imageVector = option.icon,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        label = { Text(option.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
                        ),
                    )
                }
            }

            // Mode-specific controls
            when (selectedMode) {
                FillMode.AUTO_EDGE_EXTEND -> {
                    ModeInfoCard(
                        title = "Auto Edge-Color Extend",
                        body = "Extends sampled border colors from the slide edges into a seamless gradient behind your media.",
                    )
                }

                FillMode.BLURRED_BACKGROUND -> {
                    ModeInfoCard(
                        title = "Blurred Background",
                        body = "Places a soft-blurred, aspect-filled copy of this slide behind the centered foreground media.",
                    )
                }

                FillMode.SOLID_COLOR -> {
                    SolidColorControls(
                        selectedArgb = solidColorArgb,
                        onColorSelected = { solidColorArgb = it },
                    )
                }

                FillMode.ZOOM_PAN_FILL -> {
                    ZoomPanControls(
                        zoomScale = zoomScale,
                        panX = panX,
                        panY = panY,
                        onReset = {
                            zoomScale = 1.0f
                            panX = 0.0f
                            panY = 0.0f
                        },
                    )
                }

                FillMode.MATCHED_FULL,
                FillMode.UNRESOLVED,
                -> Unit
            }
        }
    }
}

@Composable
private fun SlideFillPreviewStage(
    aspectRatioPreset: AspectRatioPreset,
    slide: SlideItem,
    mediaFile: File,
    imageLoader: ImageLoader,
    selectedMode: FillMode,
    solidColorArgb: Long,
    zoomScale: Float,
    panX: Float,
    panY: Float,
    onTransformChange: (scale: Float, panX: Float, panY: Float) -> Unit,
    fullScreen: Boolean = false,
    onExpand: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val targetRatio = aspectRatioPreset.widthRatio.toFloat() / aspectRatioPreset.heightRatio.toFloat()
    val maxPreviewHeight = if (aspectRatioPreset == AspectRatioPreset.PORTRAIT_9_16) 360.dp else 230.dp

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (fullScreen) Modifier.fillMaxHeight() else Modifier.height(maxPreviewHeight))
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
            .padding(12.dp),
        contentAlignment = Alignment.Center,
    ) {
        val containerRatio = if (maxHeight.value > 0f) maxWidth.value / maxHeight.value else targetRatio
        val matchHeightFirst = containerRatio >= targetRatio

        var frameWidthPx by remember { mutableFloatStateOf(1f) }
        var frameHeightPx by remember { mutableFloatStateOf(1f) }

        val latestScale by rememberUpdatedState(zoomScale)
        val latestPanX by rememberUpdatedState(panX)
        val latestPanY by rememberUpdatedState(panY)
        val latestTransform by rememberUpdatedState(onTransformChange)
        val zoomModifier = if (fullScreen || selectedMode == FillMode.ZOOM_PAN_FILL) {
            Modifier.pointerInput(slide.id, fullScreen) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val nextScale = FillTransformMath.clampZoom(latestScale * zoom)
                    val halfW = (frameWidthPx * 0.5f).coerceAtLeast(1f)
                    val halfH = (frameHeightPx * 0.5f).coerceAtLeast(1f)
                    val nextPanX = FillTransformMath.clampPan(latestPanX + (pan.x / halfW))
                    val nextPanY = FillTransformMath.clampPan(latestPanY + (pan.y / halfH))
                    latestTransform(nextScale, nextPanX, nextPanY)
                }
            }
        } else {
            Modifier
        }

        Box(
            modifier = Modifier
                .then(
                    if (matchHeightFirst) {
                        Modifier
                            .fillMaxHeight()
                            .aspectRatio(targetRatio, matchHeightConstraintsFirst = true)
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(targetRatio, matchHeightConstraintsFirst = false)
                    },
                )
                .clip(RoundedCornerShape(12.dp))
                .clipToBounds()
                .background(Color.Black)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                .onSizeChanged { size ->
                    frameWidthPx = size.width.toFloat().coerceAtLeast(1f)
                    frameHeightPx = size.height.toFloat().coerceAtLeast(1f)
                }
                .then(zoomModifier)
                .pointerInput(slide.id, onExpand != null) {
                    detectTapGestures { onExpand?.invoke() }
                },
            contentAlignment = Alignment.Center,
        ) {
            // Background Fill Layer
            when (selectedMode) {
                FillMode.AUTO_EDGE_EXTEND -> {
                    val topColor = Color(slide.fillConfig.edgeTopColorArgb)
                    val bottomColor = Color(slide.fillConfig.edgeBottomColorArgb)
                    val leftColor = Color(slide.fillConfig.edgeLeftColorArgb)
                    val rightColor = Color(slide.fillConfig.edgeRightColorArgb)

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Brush.verticalGradient(listOf(topColor, bottomColor)))
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        leftColor.copy(alpha = 0.55f),
                                        Color.Transparent,
                                        rightColor.copy(alpha = 0.55f),
                                    ),
                                ),
                            ),
                    )
                }

                FillMode.BLURRED_BACKGROUND -> {
                    val blurRequest = remember(mediaFile.absolutePath, Build.VERSION.SDK_INT) {
                        ImageRequest.Builder(context)
                            .data(mediaFile)
                            .apply {
                                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                                    // Low-res downsample upscaled with Crop produces a smooth blur fallback on API 29-30
                                    size(48)
                                }
                            }
                            .crossfade(false)
                            .build()
                    }
                    AsyncImage(
                        model = blurRequest,
                        imageLoader = imageLoader,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = 1.15f
                                scaleY = 1.15f
                            }
                            .then(
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    Modifier.blur(24.dp)
                                } else {
                                    Modifier.alpha(0.88f)
                                },
                            ),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.2f)),
                    )
                }

                FillMode.SOLID_COLOR -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(solidColorArgb)),
                    )
                }

                FillMode.ZOOM_PAN_FILL,
                FillMode.MATCHED_FULL,
                FillMode.UNRESOLVED,
                -> Unit
            }

            // Foreground Slide Media Layer
            val mediaRequest = remember(mediaFile.absolutePath) {
                ImageRequest.Builder(context)
                    .data(mediaFile)
                    .crossfade(false)
                    .build()
            }

            AsyncImage(
                model = mediaRequest,
                imageLoader = imageLoader,
                contentDescription = slide.originalFileName,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        if (selectedMode == FillMode.ZOOM_PAN_FILL) {
                            scaleX = zoomScale
                            scaleY = zoomScale
                            translationX = panX * (frameWidthPx * 0.5f)
                            translationY = panY * (frameHeightPx * 0.5f)
                        }
                    },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SolidColorControls(
    selectedArgb: Long,
    onColorSelected: (Long) -> Unit,
) {
    val red = ((selectedArgb ushr 16) and 0xFF).toInt()
    val green = ((selectedArgb ushr 8) and 0xFF).toInt()
    val blue = (selectedArgb and 0xFF).toInt()

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Solid Matte Color",
                    style = MaterialTheme.typography.titleMedium,
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(Color(selectedArgb))
                                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                        )
                        Text(
                            text = String.format(Locale.US, "#%02X%02X%02X", red, green, blue),
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                curatedSwatches.forEach { swatch ->
                    val isSelected = swatch.argb == selectedArgb
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color(swatch.argb))
                            .border(
                                width = if (isSelected) 3.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                shape = CircleShape,
                            )
                            .clickable { onColorSelected(swatch.argb) },
                    )
                }
            }

            RgbSliderRow(
                label = "R",
                value = red,
                accentColor = Color(0xFFEF4444),
                onValueChange = { newR ->
                    onColorSelected(composeOpaqueArgb(newR, green, blue))
                },
            )
            RgbSliderRow(
                label = "G",
                value = green,
                accentColor = Color(0xFF22C55E),
                onValueChange = { newG ->
                    onColorSelected(composeOpaqueArgb(red, newG, blue))
                },
            )
            RgbSliderRow(
                label = "B",
                value = blue,
                accentColor = Color(0xFF3B82F6),
                onValueChange = { newB ->
                    onColorSelected(composeOpaqueArgb(red, green, newB))
                },
            )
        }
    }
}

@Composable
private fun RgbSliderRow(
    label: String,
    value: Int,
    accentColor: Color,
    onValueChange: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.width(16.dp),
        )
        Slider(
            value = value.toFloat(),
            onValueChange = { onValueChange(it.roundToInt().coerceIn(0, 255)) },
            valueRange = 0f..255f,
            colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor,
            ),
            modifier = Modifier.weight(1f),
        )
        Text(
            text = value.toString().padStart(3, ' '),
            style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
            modifier = Modifier.width(32.dp),
        )
    }
}

@Composable
private fun ZoomPanControls(
    zoomScale: Float,
    panX: Float,
    panY: Float,
    onReset: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "Pinch Zoom & Drag Pan",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = String.format(
                        Locale.US,
                        "Pinch or drag directly in the preview above · %.2fx (X: %.2f, Y: %.2f)",
                        zoomScale,
                        panX,
                        panY,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            OutlinedButton(onClick = onReset) {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Reset Framing")
            }
        }
    }
}

@Composable
private fun ModeInfoCard(
    title: String,
    body: String,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun composeOpaqueArgb(r: Int, g: Int, b: Int): Long {
    val rr = r.coerceIn(0, 255).toLong()
    val gg = g.coerceIn(0, 255).toLong()
    val bb = b.coerceIn(0, 255).toLong()
    return (0xFFL shl 24) or (rr shl 16) or (gg shl 8) or bb
}
