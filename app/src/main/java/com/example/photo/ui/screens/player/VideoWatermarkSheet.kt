package com.example.photo.ui.screens.player

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SaveAs
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.editor.OnDeviceWatermarkRemover
import com.example.photo.engine.editor.PreparedCleanVideoResult
import com.example.photo.engine.editor.VideoWatermarkCleaner
import com.example.photo.engine.editor.VideoWatermarkPreviewResult
import com.example.photo.engine.editor.VideoWatermarkRemovalMode
import com.example.photo.engine.editor.VideoWatermarkSaveResult
import com.example.photo.engine.editor.WatermarkBrushStroke
import com.example.photo.engine.editor.WatermarkCornerPreset
import com.example.photo.engine.editor.WatermarkMaskSpec
import com.example.photo.ui.components.BeforeAfterSplitReveal
import com.example.photo.ui.components.SynchronizedSplitVideoPreview
import com.example.photo.ui.components.WatermarkEraseAnimationDefaults
import com.example.photo.ui.components.WatermarkErasePathBuilder
import com.example.photo.ui.theme.LocalAppColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Interactive Frosted Liquid Glass sheet for **Zero-Flicker Full-Quality Video Watermark Removal**
 * (`16-frame Temporal Static-Logo & Reverse Alpha-Matte Solver` + `Media3 Transformer` locked
 * to `>= 1.05x` original bitrate & native resolution/FPS).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoWatermarkSheet(
    videoUri: Uri,
    filePath: String,
    videoTitle: String,
    onDismiss: () -> Unit,
    onExportCompleted: (uri: Uri, overwroteOriginal: Boolean) -> Unit,
    onPlaySavedVideo: ((Uri, String) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalAppColors.current
    val isDark = colors.isDark
    val sheetBg = if (!isDark) Color(0xFFFFFFFF) else if (colors.isAmoled) Color(0xFF0A0A0D) else colors.surfaceElevated
    val cardBg = if (!isDark) Color(0xFFF3F4F6) else Color(0xFF15161B)
    val cardBorder = if (!isDark) Color(0x18000000) else Color(0x28FFFFFF)
    val accentCyan = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)

    var previewResult by remember(videoUri) { mutableStateOf<VideoWatermarkPreviewResult?>(null) }
    var detectedMask by remember(videoUri) { mutableStateOf<WatermarkMaskSpec?>(null) }
    var cleanedFrame by remember(videoUri) { mutableStateOf<Bitmap?>(null) }
    var manualStrokes by remember(videoUri) { mutableStateOf<List<WatermarkBrushStroke>>(emptyList()) }
    var activeStrokePoints by remember(videoUri) { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }
    var brushSizeDp by remember { mutableFloatStateOf(OnDeviceWatermarkRemover.DEFAULT_MANUAL_BRUSH_DP) }

    var isAnalyzing by remember(videoUri) { mutableStateOf(true) }
    var isExporting by remember(videoUri) { mutableStateOf(false) }
    var exportProgress by remember(videoUri) { mutableFloatStateOf(0f) }
    var exportStartMs by remember(videoUri) { mutableLongStateOf(0L) }
    var exportJob by remember(videoUri) { mutableStateOf<Job?>(null) }
    var thermalHint by remember(videoUri) { mutableStateOf<String?>(null) }
    var preparedVideo by remember(videoUri) { mutableStateOf<PreparedCleanVideoResult.Ready?>(null) }
    var savedCopyResult by remember(videoUri) { mutableStateOf<VideoWatermarkSaveResult.SavedCopy?>(null) }
    var removalMode by remember(videoUri) { mutableStateOf(VideoWatermarkRemovalMode.REVERSE_ALPHA) }
    var selectedCornerPreset by remember(videoUri) { mutableStateOf(WatermarkCornerPreset.BOTTOM_RIGHT) }
    var strengthFraction by remember(videoUri) { mutableFloatStateOf(0.90f) }
    var featherRadiusPx by remember(videoUri) { mutableIntStateOf(8) }
    var cropPercent by remember(videoUri) { mutableFloatStateOf(3.5f) }
    var isPaintMode by remember(videoUri) { mutableStateOf(false) }
    var isComparingOriginal by remember { mutableStateOf(false) }
    var showReplaceConfirm by remember { mutableStateOf(false) }
    val previewSweepProgress = remember(videoUri) { Animatable(0f) }

    fun discardPreparedTemp() {
        val stale = preparedVideo
        preparedVideo = null
        stale?.let { runCatching { it.tempFile.delete() } }
    }

    fun handleSaveResult(res: VideoWatermarkSaveResult, onNeedPermission: (IntentSenderRequest) -> Unit) {
        when (res) {
            is VideoWatermarkSaveResult.SavedCopy -> {
                preparedVideo = null
                savedCopyResult = res
                Toast.makeText(context, "Saved ${res.displayName}", Toast.LENGTH_SHORT).show()
                onExportCompleted(res.uri, false)
            }
            is VideoWatermarkSaveResult.ReplacedOriginal -> {
                preparedVideo = null
                Toast.makeText(context, "Updated original video", Toast.LENGTH_SHORT).show()
                onExportCompleted(res.uri, true)
                onDismiss()
            }
            is VideoWatermarkSaveResult.RequiresWritePermission -> {
                onNeedPermission(IntentSenderRequest.Builder(res.intentSender).build())
            }
            is VideoWatermarkSaveResult.Error -> {
                Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val writePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            scope.launch {
                isExporting = true
                val existing = preparedVideo
                val retry = if (existing != null && existing.tempFile.exists()) {
                    VideoWatermarkCleaner.publishPreparedVideo(
                        context = context,
                        videoUri = videoUri,
                        filePath = filePath,
                        prepared = existing,
                        replaceOriginal = true
                    )
                } else {
                    exportStartMs = System.currentTimeMillis()
                    VideoWatermarkCleaner.exportCleanedVideo(
                        context = context,
                        videoUri = videoUri,
                        filePath = filePath,
                        displayTitle = videoTitle,
                        maskSpec = detectedMask,
                        manualStrokes = manualStrokes,
                        removalMode = removalMode,
                        strengthFraction = strengthFraction,
                        featherRadiusPx = featherRadiusPx,
                        cropPercent = cropPercent,
                        replaceOriginal = true,
                        onProgress = { exportProgress = it },
                        onThermalHint = { thermalHint = it }
                    )
                }
                isExporting = false
                handleSaveResult(retry) {}
            }
        }
    }

    fun publishOrExportVideo(replaceOriginal: Boolean) {
        exportJob?.cancel()
        savedCopyResult = null
        exportStartMs = System.currentTimeMillis()
        isExporting = true
        isPaintMode = false
        exportJob = scope.launch {
            try {
                val ready = preparedVideo?.takeIf { it.tempFile.exists() } ?: run {
                    exportProgress = 0.04f
                    when (
                        val prep = VideoWatermarkCleaner.prepareCleanedTempVideo(
                            context = context,
                            videoUri = videoUri,
                            filePath = filePath,
                            displayTitle = videoTitle,
                            maskSpec = detectedMask,
                            manualStrokes = manualStrokes,
                            removalMode = removalMode,
                            strengthFraction = strengthFraction,
                            featherRadiusPx = featherRadiusPx,
                            cropPercent = cropPercent,
                            onProgress = { exportProgress = it },
                            onThermalHint = { thermalHint = it }
                        )
                    ) {
                        is PreparedCleanVideoResult.Error -> {
                            Toast.makeText(context, prep.message, Toast.LENGTH_SHORT).show()
                            return@launch
                        }
                        is PreparedCleanVideoResult.Ready -> {
                            preparedVideo = prep
                            prep
                        }
                    }
                }
                val saveRes = VideoWatermarkCleaner.publishPreparedVideo(
                    context = context,
                    videoUri = videoUri,
                    filePath = filePath,
                    prepared = ready,
                    replaceOriginal = replaceOriginal
                )
                handleSaveResult(saveRes) { req ->
                    runCatching { writePermissionLauncher.launch(req) }
                }
            } finally {
                isExporting = false
                exportJob = null
            }
        }
    }

    fun renderLiveSplitPreview() {
        exportJob?.cancel()
        discardPreparedTemp()
        savedCopyResult = null
        exportStartMs = System.currentTimeMillis()
        isExporting = true
        isPaintMode = false
        exportProgress = 0.04f
        exportJob = scope.launch {
            try {
                when (
                    val prep = VideoWatermarkCleaner.prepareCleanedTempVideo(
                        context = context,
                        videoUri = videoUri,
                        filePath = filePath,
                        displayTitle = videoTitle,
                        maskSpec = detectedMask,
                        manualStrokes = manualStrokes,
                        removalMode = removalMode,
                        strengthFraction = strengthFraction,
                        featherRadiusPx = featherRadiusPx,
                        cropPercent = cropPercent,
                        onProgress = { exportProgress = it },
                        onThermalHint = { thermalHint = it }
                    )
                ) {
                    is PreparedCleanVideoResult.Error -> {
                        Toast.makeText(context, prep.message, Toast.LENGTH_SHORT).show()
                    }
                    is PreparedCleanVideoResult.Ready -> {
                        preparedVideo = prep
                    }
                }
            } finally {
                isExporting = false
                exportJob = null
            }
        }
    }

    LaunchedEffect(videoUri) {
        isAnalyzing = true
        isPaintMode = false
        previewSweepProgress.snapTo(0f)
        coroutineScope {
            val analyzeJob = async {
                VideoWatermarkCleaner.analyzeAndPreviewVideoWatermark(
                    context = context,
                    videoUri = videoUri,
                    filePath = filePath
                )
            }
            val sweepJob = async {
                previewSweepProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = WatermarkEraseAnimationDefaults.MIN_VISUAL_SWEEP_MS.toInt(),
                        easing = FastOutSlowInEasing
                    )
                )
            }
            val res = analyzeJob.await()
            previewResult = res
            val autoMask = res.detectedMask
            val effectiveMask = autoMask ?: VideoWatermarkCleaner.buildMaskSpecForPreset(
                preset = selectedCornerPreset,
                specs = res.sourceSpecs,
                featherRadiusPx = featherRadiusPx
            )
            detectedMask = effectiveMask
            if (autoMask != null) {
                selectedCornerPreset = VideoWatermarkCleaner.inferCornerPreset(autoMask.normalizedBox)
                cleanedFrame = res.cleanedPreviewFrame
            } else {
                val base = res.firstSampleFrame
                val previewOut = if (base != null && effectiveMask != null) {
                    VideoWatermarkCleaner.previewCleanedFrameForMode(
                        context = context,
                        sourceBitmap = base,
                        maskSpec = effectiveMask,
                        manualStrokes = manualStrokes,
                        removalMode = removalMode,
                        featherRadiusPx = featherRadiusPx,
                        cropPercent = cropPercent
                    )
                } else {
                    res.cleanedPreviewFrame
                }
                if (res.cleanedPreviewFrame != null && res.cleanedPreviewFrame !== previewOut && res.cleanedPreviewFrame !== base && !res.cleanedPreviewFrame.isRecycled) {
                    res.cleanedPreviewFrame.recycle()
                }
                cleanedFrame = previewOut
            }
            sweepJob.await()
        }
        isAnalyzing = false
    }

    DisposableEffect(videoUri) {
        onDispose {
            exportJob?.cancel()
            exportJob = null
            previewResult?.firstSampleFrame?.let { if (!it.isRecycled) it.recycle() }
            cleanedFrame?.let { if (!it.isRecycled) it.recycle() }
            discardPreparedTemp()
        }
    }

    fun updatePreviewFrame(
        strokes: List<WatermarkBrushStroke>,
        overrideMask: WatermarkMaskSpec? = detectedMask
    ) {
        val base = previewResult?.firstSampleFrame ?: return
        discardPreparedTemp()
        savedCopyResult = null
        scope.launch {
            isAnalyzing = true
            isPaintMode = false
            previewSweepProgress.snapTo(0f)
            coroutineScope {
                val cleanJob = async {
                    VideoWatermarkCleaner.previewCleanedFrameForMode(
                        context = context,
                        sourceBitmap = base,
                        maskSpec = overrideMask,
                        manualStrokes = strokes,
                        removalMode = removalMode,
                        featherRadiusPx = featherRadiusPx,
                        cropPercent = cropPercent
                    )
                }
                val sweepJob = async {
                    previewSweepProgress.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = WatermarkEraseAnimationDefaults.MIN_VISUAL_SWEEP_MS.toInt(),
                            easing = FastOutSlowInEasing
                        )
                    )
                }
                val out = cleanJob.await()
                val prev = cleanedFrame
                cleanedFrame = out
                if (prev != null && prev !== base && !prev.isRecycled) prev.recycle()
                sweepJob.await()
            }
            isAnalyzing = false
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = { if (!isExporting) onDismiss() },
        sheetState = sheetState,
        containerColor = sheetBg,
        contentColor = colors.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            tint = accentCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Video Watermark Remover",
                            color = colors.textPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val specs = previewResult?.sourceSpecs
                    val sub = buildString {
                        if (detectedMask != null) {
                            append("✦ ${detectedMask!!.providerLabel} detected")
                        } else {
                            append("Brush corner logo or stamp to remove")
                        }
                        if (specs != null) {
                            append(" • ${specs.width}×${specs.height} @ ${specs.frameRate.toInt()}fps")
                        }
                    }
                    Text(
                        text = sub,
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (isComparingOriginal) accentCyan else cardBg,
                        border = BorderStroke(1.dp, if (isComparingOriginal) accentCyan else cardBorder),
                        modifier = Modifier
                            .clip(CircleShape)
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onPress = {
                                        isComparingOriginal = true
                                        tryAwaitRelease()
                                        isComparingOriginal = false
                                    }
                                )
                            }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Compare,
                                contentDescription = "Hold to compare",
                                tint = if (isComparingOriginal) Color.White else colors.textPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (isComparingOriginal) "Before" else "Hold Compare",
                                color = if (isComparingOriginal) Color.White else colors.textPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    IconButton(
                        enabled = !isExporting,
                        onClick = onDismiss,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Live Synchronized Video Split Preview OR Animated Sample Frame Erase Sweep + Manual Brush Canvas
            val beforeFrame = previewResult?.firstSampleFrame
            val afterFrame = cleanedFrame ?: previewResult?.firstSampleFrame
            val readyTemp = preparedVideo?.takeIf { it.tempFile.exists() }
            val targetBounds = remember(detectedMask, manualStrokes) {
                WatermarkErasePathBuilder.resolveTargetBounds(detectedMask?.normalizedBox, manualStrokes)
            }
            val activeProcess = isAnalyzing || isExporting
            val activeProgress = if (isExporting) exportProgress else previewSweepProgress.value
            val activePct = (activeProgress * 100f).roundToInt().coerceIn(0, 100)

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(250.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (isDark) Color(0xFF060608) else Color(0xFFE5E7EB))
                    .border(1.dp, cardBorder, RoundedCornerShape(18.dp))
            ) {
                if (beforeFrame == null) {
                    CircularProgressIndicator(color = accentCyan)
                } else {
                    val aspect = (beforeFrame.width.toFloat() / beforeFrame.height.coerceAtLeast(1).toFloat())
                        .coerceIn(0.45f, 2.2f)
                    BoxWithConstraints(
                        modifier = Modifier
                            .aspectRatio(aspect)
                            .fillMaxSize()
                    ) {
                        val canvasMinDp = minOf(maxWidth.value, maxHeight.value)
                        val normRadius = OnDeviceWatermarkRemover.brushDpToNormalizedRadius(brushSizeDp, canvasMinDp)

                        if (readyTemp != null && !isExporting && !isComparingOriginal && !isPaintMode) {
                            SynchronizedSplitVideoPreview(
                                originalUri = videoUri,
                                cleanedUri = Uri.fromFile(readyTemp.tempFile),
                                watermarkBounds = targetBounds,
                                accentColor = accentCyan,
                                isDark = isDark,
                                enableHorizontalDrag = true
                            )
                        } else {
                            BeforeAfterSplitReveal(
                                isProcessing = activeProcess,
                                processingProgress = activeProgress,
                                statusLabel = "Cleaning video... $activePct%",
                                thermalHint = thermalHint,
                                watermarkBounds = targetBounds,
                                accentColor = accentCyan,
                                isDark = isDark,
                                enableHorizontalDrag = !isPaintMode,
                                enablePinchZoom = !isPaintMode,
                                forceShowBefore = isComparingOriginal,
                                resetSplitKey = cleanedFrame,
                                beforeContent = {
                                    Image(
                                        bitmap = beforeFrame.asImageBitmap(),
                                        contentDescription = "Before video watermark",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                },
                                afterContent = {
                                    Image(
                                        bitmap = (afterFrame ?: beforeFrame).asImageBitmap(),
                                        contentDescription = "After cleaned video watermark",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            )
                        }

                        if (isPaintMode || isComparingOriginal || manualStrokes.isNotEmpty() || activeStrokePoints.isNotEmpty()) {
                            Canvas(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(
                                        if (isPaintMode && !activeProcess) {
                                            Modifier.pointerInput(isAnalyzing, isExporting, normRadius) {
                                                detectDragGestures(
                                                    onDragStart = { start ->
                                                        val nx = (start.x / size.width.toFloat()).coerceIn(0f, 1f)
                                                        val ny = (start.y / size.height.toFloat()).coerceIn(0f, 1f)
                                                        activeStrokePoints = listOf(nx to ny)
                                                    },
                                                    onDrag = { change, _ ->
                                                        change.consume()
                                                        val nx = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                                        val ny = (change.position.y / size.height.toFloat()).coerceIn(0f, 1f)
                                                        activeStrokePoints = activeStrokePoints + (nx to ny)
                                                    },
                                                    onDragEnd = {
                                                        if (activeStrokePoints.isNotEmpty()) {
                                                            manualStrokes = manualStrokes + WatermarkBrushStroke(
                                                                points = activeStrokePoints,
                                                                normalizedRadius = normRadius
                                                            )
                                                            activeStrokePoints = emptyList()
                                                            discardPreparedTemp()
                                                        }
                                                    },
                                                    onDragCancel = {
                                                        activeStrokePoints = emptyList()
                                                    }
                                                )
                                            }
                                        } else {
                                            Modifier
                                        }
                                    )
                            ) {
                                if (isComparingOriginal) {
                                    detectedMask?.normalizedBox?.let { b ->
                                        drawRect(
                                            color = Color(0xAA38BDF8),
                                            topLeft = Offset(b.left * size.width, b.top * size.height),
                                            size = Size(b.width * size.width, b.height * size.height),
                                            style = Stroke(width = 2.dp.toPx())
                                        )
                                    }
                                }
                                if (isPaintMode) {
                                    val minDimPx = minOf(size.width, size.height)
                                    val allStrokes = manualStrokes + listOfNotNull(
                                        activeStrokePoints.takeIf { it.isNotEmpty() }?.let {
                                            WatermarkBrushStroke(it, normRadius)
                                        }
                                    )
                                    for (stroke in allStrokes) {
                                        if (stroke.points.isEmpty()) continue
                                        val strokePx = stroke.normalizedRadius * 2f * minDimPx
                                        if (stroke.points.size == 1) {
                                            val (px, py) = stroke.points.first()
                                            drawCircle(
                                                color = Color(0x88EF4444),
                                                radius = strokePx * 0.5f,
                                                center = Offset(px * size.width, py * size.height)
                                            )
                                        } else {
                                            val path = Path().apply {
                                                val f = stroke.points.first()
                                                moveTo(f.first * size.width, f.second * size.height)
                                                for (i in 1 until stroke.points.size) {
                                                    val pt = stroke.points[i]
                                                    lineTo(pt.first * size.width, pt.second * size.height)
                                                }
                                            }
                                            drawPath(
                                                path = path,
                                                color = Color(0x88EF4444),
                                                style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (isExporting) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = accentCyan.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, accentCyan.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        val pct = (exportProgress * 100).toInt().coerceIn(0, 100)
                        val elapsedSec = ((System.currentTimeMillis() - exportStartMs) / 1000L).coerceAtLeast(1L)
                        val etaText = if (exportProgress > 0.08f) {
                            val totalEst = (elapsedSec / exportProgress).toLong()
                            val rem = (totalEst - elapsedSec).coerceAtLeast(1L)
                            " • ~${rem}s left"
                        } else ""
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${removalMode.label} export (audio kept)... $pct%$etaText",
                                color = colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    exportJob?.cancel()
                                    exportJob = null
                                    isExporting = false
                                    discardPreparedTemp()
                                }
                            ) {
                                Text("Cancel", color = Color(0xFFF87171), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        if (!thermalHint.isNullOrBlank()) {
                            Text(
                                text = thermalHint!!,
                                color = accentCyan,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        LinearProgressIndicator(
                            progress = { exportProgress.coerceIn(0f, 1f) },
                            color = accentCyan,
                            trackColor = colors.textSecondary.copy(alpha = 0.2f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape)
                        )
                    }
                }
            }

            // Saved Clean Copy completion card (`Play Video` + `Share`)
            savedCopyResult?.let { saved ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF10B981).copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = Color(0xFF34D399),
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Saved Clean Copy",
                                    color = colors.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = saved.displayName,
                                    color = colors.textSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    if (onPlaySavedVideo != null) {
                                        onPlaySavedVideo(saved.uri, saved.displayName)
                                        onDismiss()
                                    } else {
                                        val playIntent = Intent(Intent.ACTION_VIEW).apply {
                                            setDataAndType(saved.uri, "video/*")
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        runCatching { context.startActivity(playIntent) }
                                    }
                                },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(containerColor = accentCyan, contentColor = Color.White),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Play Video", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            OutlinedButton(
                                onClick = {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "video/mp4"
                                        putExtra(Intent.EXTRA_STREAM, saved.uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    runCatching {
                                        context.startActivity(Intent.createChooser(shareIntent, "Share Clean Video"))
                                    }
                                },
                                shape = CircleShape,
                                border = BorderStroke(1.dp, cardBorder),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Share", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            // Corner Presets + Removal Mode Selector (`Reverse-Alpha | AI Inpaint | Micro-Crop`)
            if (!isExporting) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    VideoWatermarkRemovalMode.entries.forEach { mode ->
                        val active = removalMode == mode
                        Surface(
                            shape = CircleShape,
                            color = if (active) accentCyan else cardBg,
                            border = BorderStroke(1.dp, if (active) accentCyan else cardBorder),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    if (removalMode != mode) {
                                        removalMode = mode
                                        updatePreviewFrame(manualStrokes)
                                    }
                                }
                        ) {
                            Text(
                                text = mode.label,
                                color = if (active) Color.White else colors.textPrimary,
                                fontSize = 11.5.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                if (removalMode != VideoWatermarkRemovalMode.MICRO_CROP) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        WatermarkCornerPreset.entries.forEach { preset ->
                            val selected = selectedCornerPreset == preset
                            Surface(
                                shape = CircleShape,
                                color = if (selected) colors.textPrimary else cardBg,
                                border = BorderStroke(1.dp, if (selected) colors.textPrimary else cardBorder),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        selectedCornerPreset = preset
                                        if (preset == WatermarkCornerPreset.CUSTOM) {
                                            isPaintMode = true
                                        } else {
                                            isPaintMode = false
                                            val newMask = VideoWatermarkCleaner.buildMaskSpecForPreset(
                                                preset = preset,
                                                specs = previewResult?.sourceSpecs,
                                                featherRadiusPx = featherRadiusPx
                                            )
                                            detectedMask = newMask
                                            updatePreviewFrame(manualStrokes, overrideMask = newMask)
                                        }
                                    }
                            ) {
                                Text(
                                    text = preset.label,
                                    color = if (selected) colors.background else colors.textSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Strength / Softness / Crop % + Brush controls
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = cardBg,
                border = BorderStroke(1.dp, cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (removalMode == VideoWatermarkRemovalMode.MICRO_CROP) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Crop ${String.format(java.util.Locale.US, "%.1f", cropPercent)}%",
                                color = colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Slider(
                                value = cropPercent,
                                onValueChange = { cropPercent = it },
                                onValueChangeFinished = { updatePreviewFrame(manualStrokes) },
                                valueRange = 2f..5f,
                                colors = SliderDefaults.colors(
                                    thumbColor = accentCyan,
                                    activeTrackColor = accentCyan,
                                    inactiveTrackColor = colors.textSecondary.copy(alpha = 0.2f)
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Strength ${(strengthFraction * 100).roundToInt()}%",
                                color = colors.textPrimary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Slider(
                                value = strengthFraction,
                                onValueChange = { strengthFraction = it },
                                onValueChangeFinished = { discardPreparedTemp() },
                                valueRange = 0.5f..1.0f,
                                colors = SliderDefaults.colors(
                                    thumbColor = accentCyan,
                                    activeTrackColor = accentCyan,
                                    inactiveTrackColor = colors.textSecondary.copy(alpha = 0.2f)
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Softness ${featherRadiusPx}px",
                                color = colors.textPrimary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Slider(
                                value = featherRadiusPx.toFloat(),
                                onValueChange = { featherRadiusPx = it.roundToInt().coerceIn(2, 16) },
                                onValueChangeFinished = { updatePreviewFrame(manualStrokes) },
                                valueRange = 2f..16f,
                                colors = SliderDefaults.colors(
                                    thumbColor = accentCyan,
                                    activeTrackColor = accentCyan,
                                    inactiveTrackColor = colors.textSecondary.copy(alpha = 0.2f)
                                ),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Brush ${brushSizeDp.toInt()}dp",
                            color = colors.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Slider(
                            value = brushSizeDp,
                            onValueChange = {
                                brushSizeDp = it
                                isPaintMode = true
                                selectedCornerPreset = WatermarkCornerPreset.CUSTOM
                            },
                            valueRange = OnDeviceWatermarkRemover.MIN_MANUAL_BRUSH_DP..OnDeviceWatermarkRemover.MAX_MANUAL_BRUSH_DP,
                            colors = SliderDefaults.colors(
                                thumbColor = Color(0xFFEF4444),
                                activeTrackColor = Color(0xFFEF4444),
                                inactiveTrackColor = colors.textSecondary.copy(alpha = 0.2f)
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            enabled = !isExporting && !isAnalyzing,
                            onClick = { isPaintMode = !isPaintMode },
                            shape = CircleShape,
                            border = BorderStroke(1.dp, if (isPaintMode) accentCyan else cardBorder),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = if (isPaintMode) Icons.Outlined.Compare else Icons.Outlined.Brush,
                                contentDescription = null,
                                tint = if (isPaintMode) accentCyan else colors.textPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isPaintMode) "Split" else "Brush",
                                color = if (isPaintMode) accentCyan else colors.textPrimary,
                                fontSize = 11.sp
                            )
                        }
                        OutlinedButton(
                            enabled = manualStrokes.isNotEmpty() && !isExporting && !isAnalyzing,
                            onClick = {
                                manualStrokes = manualStrokes.dropLast(1)
                                discardPreparedTemp()
                            },
                            shape = CircleShape,
                            border = BorderStroke(1.dp, cardBorder),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("Undo", fontSize = 11.sp)
                        }
                        OutlinedButton(
                            enabled = !isExporting && !isAnalyzing,
                            onClick = {
                                manualStrokes = emptyList()
                                updatePreviewFrame(emptyList())
                            },
                            shape = CircleShape,
                            border = BorderStroke(1.dp, cardBorder),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("Reset", fontSize = 11.sp)
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        Button(
                            enabled = !isExporting && !isAnalyzing && (manualStrokes.isNotEmpty() || detectedMask != null),
                            onClick = { renderLiveSplitPreview() },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = accentCyan, contentColor = Color.White),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Outlined.CleaningServices, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (readyTemp != null) "Re-Clean" else "Clean",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Explicit Save Copy (Default) & Replace Original buttons
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                val hasTarget = detectedMask != null || manualStrokes.isNotEmpty()
                OutlinedButton(
                    enabled = hasTarget && !isExporting && !isAnalyzing,
                    onClick = { showReplaceConfirm = true },
                    shape = CircleShape,
                    border = BorderStroke(1.dp, cardBorder),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
                    Icon(Icons.Outlined.SaveAs, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Replace Original", color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }

                Button(
                    enabled = hasTarget && !isExporting && !isAnalyzing,
                    onClick = { publishOrExportVideo(replaceOriginal = false) },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primaryButtonFill,
                        contentColor = colors.primaryButtonContent
                    ),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save Copy", fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }

    if (showReplaceConfirm) {
        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = { showReplaceConfirm = false },
            containerColor = sheetBg,
            title = {
                Text("Replace original video?", color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
            },
            text = {
                Text(
                    "This overwrites the existing video at full resolution and bitrate while keeping Room DB metadata intact.",
                    color = colors.textSecondary,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showReplaceConfirm = false
                        publishOrExportVideo(replaceOriginal = true)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primaryButtonFill,
                        contentColor = colors.primaryButtonContent
                    )
                ) {
                    Text("Replace Original")
                }
            },
            dismissButton = {
                TextButton(onClick = { showReplaceConfirm = false }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }
}
