package com.example.photo.ui.screens.viewer

import android.app.Activity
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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SaveAs
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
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
import com.example.photo.engine.editor.AiWatermarkDetector
import com.example.photo.engine.editor.OnDeviceWatermarkRemover
import com.example.photo.engine.editor.WatermarkBrushStroke
import com.example.photo.engine.editor.WatermarkMaskSpec
import com.example.photo.engine.editor.WatermarkSaveResult
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.components.BeforeAfterSplitReveal
import com.example.photo.ui.components.WatermarkEraseAnimationDefaults
import com.example.photo.ui.components.WatermarkErasePathBuilder
import com.example.photo.ui.theme.LocalAppColors
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Interactive Frosted Liquid Glass On-Device AI Watermark Remover (`Gemini`, `Meta AI`, `ChatGPT`,
 * `Claude` 1-Tap Auto-Clean + Manual `12dp–48dp` Brush Touch-Up, Hold-to-Compare, `Save Copy` /
 * `Replace Original`).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatermarkRemoverSheet(
    item: ScreenshotItem,
    initialMaskSpec: WatermarkMaskSpec? = null,
    onDismiss: () -> Unit,
    onSaveSuccess: (uri: Uri, overwroteOriginal: Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalAppColors.current
    val isDark = colors.isDark
    val sheetBg = if (!isDark) Color(0xFFFFFFFF) else if (colors.isAmoled) Color(0xFF0A0A0D) else colors.surfaceElevated
    val cardBg = if (!isDark) Color(0xFFF3F4F6) else Color(0xFF15161B)
    val cardBorder = if (!isDark) Color(0x18000000) else Color(0x28FFFFFF)
    val accentCyan = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)

    var sourceBitmap by remember(item.id) { mutableStateOf<Bitmap?>(null) }
    var cleanedBitmap by remember(item.id) { mutableStateOf<Bitmap?>(null) }
    var activeMask by remember(item.id) { mutableStateOf(initialMaskSpec) }
    var manualStrokes by remember(item.id) { mutableStateOf<List<WatermarkBrushStroke>>(emptyList()) }
    var activeStrokePoints by remember(item.id) { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }
    var brushSizeDp by remember { mutableFloatStateOf(OnDeviceWatermarkRemover.DEFAULT_MANUAL_BRUSH_DP) }

    var isProcessing by remember(item.id) { mutableStateOf(true) }
    var isSaving by remember(item.id) { mutableStateOf(false) }
    var isComparingOriginal by remember { mutableStateOf(false) }
    var isPaintMode by remember(item.id) { mutableStateOf(false) }
    var hasCleanedResult by remember(item.id) { mutableStateOf(false) }
    var lastCleanElapsedMs by remember(item.id) { mutableLongStateOf(0L) }
    var showReplaceConfirm by remember { mutableStateOf(false) }
    val sweepProgress = remember(item.id) { Animatable(0f) }

    val writePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val bmp = cleanedBitmap ?: return@rememberLauncherForActivityResult
        if (result.resultCode == Activity.RESULT_OK) {
            scope.launch {
                isSaving = true
                val retry = OnDeviceWatermarkRemover.replaceOriginalInGallery(context, item, bmp)
                isSaving = false
                when (retry) {
                    is WatermarkSaveResult.ReplacedOriginal -> {
                        Toast.makeText(context, "Updated original photo", Toast.LENGTH_SHORT).show()
                        onSaveSuccess(retry.uri, true)
                        onDismiss()
                    }
                    is WatermarkSaveResult.Error -> {
                        Toast.makeText(context, retry.message, Toast.LENGTH_SHORT).show()
                    }
                    else -> Unit
                }
            }
        }
    }

    LaunchedEffect(item.id) {
        isProcessing = true
        isPaintMode = false
        hasCleanedResult = false
        try {
            val fullRes = OnDeviceWatermarkRemover.decodeFullResSourceBitmap(context, item)
            sourceBitmap = fullRes
            if (fullRes != null) {
                val mask = activeMask ?: AiWatermarkDetector.detectCornerWatermark(fullRes)
                activeMask = mask
                if (mask != null) {
                    sweepProgress.snapTo(0f)
                    val startNs = System.nanoTime()
                    val cleaned = coroutineScope {
                        val animJob = async {
                            sweepProgress.animateTo(
                                targetValue = 0.88f,
                                animationSpec = tween(
                                    durationMillis = (WatermarkEraseAnimationDefaults.MIN_VISUAL_SWEEP_MS * 0.72f).toInt(),
                                    easing = FastOutSlowInEasing
                                )
                            )
                        }
                        val out = kotlinx.coroutines.withTimeoutOrNull(8_000L) {
                            OnDeviceWatermarkRemover.removeWatermarks(
                                context = context,
                                sourceBitmap = fullRes,
                                maskSpec = mask,
                                manualStrokes = emptyList()
                            )
                        } ?: fullRes.copy(Bitmap.Config.ARGB_8888, true)
                        animJob.await()
                        out
                    }
                    cleanedBitmap = cleaned
                    lastCleanElapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                    sweepProgress.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
                    hasCleanedResult = true
                } else {
                    cleanedBitmap = fullRes.copy(Bitmap.Config.ARGB_8888, true)
                    isPaintMode = true
                }
            }
        } finally {
            isProcessing = false
        }
    }

    DisposableEffect(item.id) {
        onDispose {
            sourceBitmap?.let { if (!it.isRecycled) it.recycle() }
            cleanedBitmap?.let { if (!it.isRecycled) it.recycle() }
        }
    }

    fun executeClean(useStrokes: List<WatermarkBrushStroke>, maskOverride: WatermarkMaskSpec? = activeMask) {
        val base = sourceBitmap ?: return
        if (isProcessing) return
        scope.launch {
            isProcessing = true
            isPaintMode = false
            try {
                sweepProgress.snapTo(0f)
                val startNs = System.nanoTime()
                val out = coroutineScope {
                    val animJob = async {
                        sweepProgress.animateTo(
                            targetValue = 0.88f,
                            animationSpec = tween(
                                durationMillis = (WatermarkEraseAnimationDefaults.MIN_VISUAL_SWEEP_MS * 0.72f).toInt(),
                                easing = FastOutSlowInEasing
                            )
                        )
                    }
                    val cleaned = kotlinx.coroutines.withTimeoutOrNull(8_000L) {
                        OnDeviceWatermarkRemover.removeWatermarks(
                            context = context,
                            sourceBitmap = base,
                            maskSpec = maskOverride,
                            manualStrokes = useStrokes
                        )
                    } ?: base.copy(Bitmap.Config.ARGB_8888, true)
                    animJob.await()
                    cleaned
                }
                lastCleanElapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                val prev = cleanedBitmap
                cleanedBitmap = out
                if (prev != null && prev !== base && !prev.isRecycled) {
                    prev.recycle()
                }
                sweepProgress.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
                hasCleanedResult = true
            } finally {
                isProcessing = false
            }
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = { if (!isSaving) onDismiss() },
        sheetState = sheetState,
        containerColor = sheetBg,
        contentColor = colors.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header + Hold-to-Compare (`Before / After`) + Close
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
                            text = "Watermark Remover",
                            color = colors.textPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (hasCleanedResult && !isProcessing) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0xFF22C55E).copy(alpha = 0.18f))
                                    .border(1.dp, Color(0xFF22C55E).copy(alpha = 0.45f), CircleShape)
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Cleaned ✓",
                                    color = Color(0xFF4ADE80),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                    val subtitleText = when {
                        isProcessing -> "Cleaning corner badge cleanly on-device..."
                        activeMask != null && lastCleanElapsedMs > 0L ->
                            "${activeMask!!.providerLabel} mark removed (${lastCleanElapsedMs}ms) • Paint to refine"
                        manualStrokes.isNotEmpty() && lastCleanElapsedMs > 0L ->
                            "Brush mask cleaned (${lastCleanElapsedMs}ms) • Paint more or save"
                        else -> "Paint over any watermark or logo with the brush below"
                    }
                    Text(
                        text = subtitleText,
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
                    // Hold-to-Compare Before/After pill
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
                        enabled = !isSaving,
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

            // Animated Erase Sweep + Interactive `< | >` Split-Curtain Preview + Manual Brush Stage
            val beforeBmp = sourceBitmap
            val afterBmp = cleanedBitmap ?: sourceBitmap
            val targetBounds = remember(activeMask, manualStrokes) {
                WatermarkErasePathBuilder.resolveTargetBounds(activeMask?.normalizedBox, manualStrokes)
            }
            BoxWithConstraints(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(310.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (isDark) Color(0xFF060608) else Color(0xFFE5E7EB))
                    .border(1.dp, cardBorder, RoundedCornerShape(20.dp))
            ) {
                if (beforeBmp == null || afterBmp == null) {
                    CircularProgressIndicator(color = accentCyan)
                } else {
                    val trueAspect = (beforeBmp.width.toFloat() / beforeBmp.height.coerceAtLeast(1).toFloat())
                        .coerceAtLeast(0.1f)
                    val boxW = maxWidth.value
                    val boxH = maxHeight.value
                    val (fitWDp, fitHDp) = if (trueAspect > (boxW / boxH)) {
                        maxWidth to (maxWidth / trueAspect)
                    } else {
                        (maxHeight * trueAspect) to maxHeight
                    }
                    BoxWithConstraints(
                        modifier = Modifier
                            .size(width = fitWDp, height = fitHDp)
                            .clipToBounds()
                    ) {
                        val canvasMinDp = minOf(maxWidth.value, maxHeight.value)
                        val normRadius = OnDeviceWatermarkRemover.brushDpToNormalizedRadius(brushSizeDp, canvasMinDp)
                        val pct = (sweepProgress.value * 100f).roundToInt().coerceIn(0, 100)

                        BeforeAfterSplitReveal(
                            isProcessing = isProcessing,
                            processingProgress = sweepProgress.value,
                            statusLabel = "Cleaning image... $pct%",
                            watermarkBounds = targetBounds,
                            accentColor = accentCyan,
                            isDark = isDark,
                            enableHorizontalDrag = !isPaintMode,
                            enablePinchZoom = !isPaintMode,
                            forceShowBefore = isComparingOriginal,
                            resetSplitKey = lastCleanElapsedMs,
                            beforeContent = {
                                Image(
                                    bitmap = beforeBmp.asImageBitmap(),
                                    contentDescription = "Before watermark",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            },
                            afterContent = {
                                Image(
                                    bitmap = afterBmp.asImageBitmap(),
                                    contentDescription = "Cleaned after watermark",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        )

                        // Manual Brush Painting Overlay (clipped strictly to image bounds)
                        if (isPaintMode || isComparingOriginal || (!isProcessing && activeStrokePoints.isNotEmpty())) {
                            Canvas(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clipToBounds()
                                    .then(
                                        if (isPaintMode && !isProcessing && !isSaving) {
                                            Modifier.pointerInput(isProcessing, isSaving, normRadius) {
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
                                    activeMask?.normalizedBox?.let { b ->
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
                                    val allVisibleStrokes = manualStrokes + listOfNotNull(
                                        activeStrokePoints.takeIf { it.isNotEmpty() }?.let {
                                            WatermarkBrushStroke(it, normRadius)
                                        }
                                    )
                                    for (stroke in allVisibleStrokes) {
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
                                                val first = stroke.points.first()
                                                moveTo(first.first * size.width, first.second * size.height)
                                                for (i in 1 until stroke.points.size) {
                                                    val pt = stroke.points[i]
                                                    lineTo(pt.first * size.width, pt.second * size.height)
                                                }
                                            }
                                            drawPath(
                                                path = path,
                                                color = Color(0x88EF4444),
                                                style = Stroke(
                                                    width = strokePx,
                                                    cap = StrokeCap.Round,
                                                    join = StrokeJoin.Round
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Manual Brush Controls (`12dp–48dp`) + Split/Brush Toggle + Undo / Reset / Clean
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = cardBg,
                border = BorderStroke(1.dp, cardBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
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
                            enabled = !isProcessing && !isSaving,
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
                            enabled = manualStrokes.isNotEmpty() && !isProcessing && !isSaving,
                            onClick = { manualStrokes = manualStrokes.dropLast(1) },
                            shape = CircleShape,
                            border = BorderStroke(1.dp, cardBorder),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("Undo", fontSize = 11.sp)
                        }

                        OutlinedButton(
                            enabled = !isProcessing && !isSaving,
                            onClick = {
                                manualStrokes = emptyList()
                                isPaintMode = false
                                hasCleanedResult = false
                                sourceBitmap?.let { src ->
                                    val prev = cleanedBitmap
                                    cleanedBitmap = src.copy(Bitmap.Config.ARGB_8888, true)
                                    if (prev != null && prev !== src && !prev.isRecycled) prev.recycle()
                                    lastCleanElapsedMs = 0L
                                }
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
                            enabled = !isProcessing && !isSaving && (manualStrokes.isNotEmpty() || activeMask != null),
                            onClick = { executeClean(manualStrokes, activeMask) },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accentCyan,
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Outlined.CleaningServices, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Clean", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Explicit Save Workflow: Save Copy (Default) + Replace Original
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    enabled = cleanedBitmap != null && !isProcessing && !isSaving,
                    onClick = { showReplaceConfirm = true },
                    shape = CircleShape,
                    border = BorderStroke(1.dp, cardBorder),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SaveAs,
                        contentDescription = null,
                        tint = colors.textPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Replace Original",
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }

                Button(
                    enabled = cleanedBitmap != null && !isProcessing && !isSaving,
                    onClick = {
                        val bmp = cleanedBitmap ?: return@Button
                        scope.launch {
                            isSaving = true
                            val res = OnDeviceWatermarkRemover.saveCleanCopyToGallery(context, item, bmp)
                            isSaving = false
                            when (res) {
                                is WatermarkSaveResult.SavedCopy -> {
                                    Toast.makeText(context, "Saved ${res.displayName}", Toast.LENGTH_SHORT).show()
                                    onSaveSuccess(res.uri, false)
                                    onDismiss()
                                }
                                is WatermarkSaveResult.Error -> {
                                    Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                                }
                                else -> Unit
                            }
                        }
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primaryButtonFill,
                        contentColor = colors.primaryButtonContent
                    ),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = colors.primaryButtonContent
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Save Copy",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }

    if (showReplaceConfirm) {
        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = { showReplaceConfirm = false },
            containerColor = sheetBg,
            title = {
                Text(
                    text = "Replace original image?",
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Text(
                    text = "This updates the original file in MediaStore with the watermark removed while preserving all AI insights, face tags, and collections.",
                    color = colors.textSecondary,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showReplaceConfirm = false
                        val bmp = cleanedBitmap ?: return@Button
                        scope.launch {
                            isSaving = true
                            val res = OnDeviceWatermarkRemover.replaceOriginalInGallery(context, item, bmp)
                            isSaving = false
                            when (res) {
                                is WatermarkSaveResult.ReplacedOriginal -> {
                                    Toast.makeText(context, "Updated original photo", Toast.LENGTH_SHORT).show()
                                    onSaveSuccess(res.uri, true)
                                    onDismiss()
                                }
                                is WatermarkSaveResult.RequiresWritePermission -> {
                                    runCatching {
                                        writePermissionLauncher.launch(
                                            IntentSenderRequest.Builder(res.intentSender).build()
                                        )
                                    }
                                }
                                is WatermarkSaveResult.Error -> {
                                    Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                                }
                                else -> Unit
                            }
                        }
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
