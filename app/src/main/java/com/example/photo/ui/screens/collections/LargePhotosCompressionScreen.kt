package com.example.photo.ui.screens.collections

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.photo.engine.editor.BatchCompressionProgress
import com.example.photo.engine.editor.CompressionOutputFormat
import com.example.photo.engine.editor.CompressionPreviewData
import com.example.photo.engine.editor.LosslessImageCompressor
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.components.EmptyState
import com.example.photo.ui.components.GlassFastScrollbar
import com.example.photo.ui.components.GlassPill
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.components.ScreenshotGridItem
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors
import java.io.File
import java.util.Locale

private data class PendingCompressionRequest(
    val items: List<ScreenshotItem>,
    val replaceOriginals: Boolean,
    val format: CompressionOutputFormat
)

/**
 * Smart Collection screen for large images (`>= 3 MB`, ordered largest to smallest)
 * featuring Solo Zoomable Before/After Comparison and `Select All` Batch Lossless Compression.
 */
@Composable
fun LargePhotosCompressionScreen(
    items: List<ScreenshotItem>,
    batchProgress: BatchCompressionProgress,
    columns: Int = 3,
    onBackClick: () -> Unit,
    onOpenFullViewer: (ScreenshotItem, List<ScreenshotItem>) -> Unit,
    onStartCompression: (
        items: List<ScreenshotItem>,
        replaceOriginals: Boolean,
        format: CompressionOutputFormat,
        onPermissionRequired: (android.content.IntentSender) -> Unit
    ) -> Unit,
    onDismissBatchProgress: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val gridState = rememberLazyGridState()

    val orderedItems = remember(items) { LosslessImageCompressor.filterLargeImages(items) }
    var selectedIds by remember { mutableStateOf(emptySet<Long>()) }
    var selectedFormat by remember { mutableStateOf(CompressionOutputFormat.JPEG) }
    var soloPreviewItem by remember { mutableStateOf<ScreenshotItem?>(null) }
    var pendingModePickerItems by remember { mutableStateOf<List<ScreenshotItem>?>(null) }
    var pendingPermissionRetry by remember { mutableStateOf<PendingCompressionRequest?>(null) }

    // Keep selection trimmed cleanly when compressed items leave the 3+ MB list
    LaunchedEffect(orderedItems) {
        val validIds = orderedItems.map { it.id }.toSet()
        if (selectedIds.any { it !in validIds }) {
            selectedIds = selectedIds.intersect(validIds)
        }
    }

    val writePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val pending = pendingPermissionRetry
        pendingPermissionRetry = null
        if (result.resultCode == Activity.RESULT_OK && pending != null) {
            onStartCompression(
                pending.items,
                pending.replaceOriginals,
                pending.format
            ) { /* already granted via createWriteRequest */ }
        }
    }

    val launchCompression: (List<ScreenshotItem>, Boolean, CompressionOutputFormat) -> Unit =
        { targetItems, replaceOriginals, format ->
            val preflightSender = if (replaceOriginals) {
                LosslessImageCompressor.buildBatchWriteRequestIntentSender(context, targetItems)
            } else null

            if (preflightSender != null) {
                pendingPermissionRetry = PendingCompressionRequest(targetItems, replaceOriginals, format)
                writePermissionLauncher.launch(IntentSenderRequest.Builder(preflightSender).build())
            } else {
                onStartCompression(targetItems, replaceOriginals, format) { sender ->
                    pendingPermissionRetry = PendingCompressionRequest(targetItems, replaceOriginals, format)
                    writePermissionLauncher.launch(IntentSenderRequest.Builder(sender).build())
                }
            }
        }

    val isSelectionMode = selectedIds.isNotEmpty()
    BackHandler(enabled = soloPreviewItem != null || pendingModePickerItems != null || isSelectionMode) {
        when {
            soloPreviewItem != null -> soloPreviewItem = null
            pendingModePickerItems != null -> pendingModePickerItems = null
            isSelectionMode -> selectedIds = emptySet()
        }
    }

    val totalBytes = remember(orderedItems) { orderedItems.sumOf { it.sizeBytes } }
    val totalEstAfterBytes = remember(orderedItems, selectedFormat) {
        orderedItems.sumOf { LosslessImageCompressor.estimateCompressedBytes(it.sizeBytes, it.originalMimeType, selectedFormat) }
    }
    val totalEstSavedBytes = (totalBytes - totalEstAfterBytes).coerceAtLeast(0L)
    val allSelected = orderedItems.isNotEmpty() && selectedIds.size == orderedItems.size

    val selectedItemsList = remember(orderedItems, selectedIds) {
        orderedItems.filter { it.id in selectedIds }
    }
    val selectedOriginalBytes = remember(selectedItemsList) { selectedItemsList.sumOf { it.sizeBytes } }
    val selectedEstAfterBytes = remember(selectedItemsList, selectedFormat) {
        selectedItemsList.sumOf {
            LosslessImageCompressor.estimateCompressedBytes(it.sizeBytes, it.originalMimeType, selectedFormat)
        }
    }

    val gap = when (columns) {
        2 -> 10.dp
        4 -> 4.dp
        else -> 6.dp
    }
    val radius = when (columns) {
        2 -> 16.dp
        4 -> 8.dp
        else -> 12.dp
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = "Compress Photos",
                onBackClick = {
                    if (isSelectionMode) selectedIds = emptySet() else onBackClick()
                },
                actions = {
                    if (orderedItems.isNotEmpty()) {
                        IconButton(onClick = {
                            selectedIds = if (allSelected) emptySet() else orderedItems.map { it.id }.toSet()
                        }) {
                            Icon(
                                imageVector = AppIcons.Check,
                                contentDescription = if (allSelected) "Deselect All" else "Select All",
                                tint = if (allSelected) Color(0xFF34D399) else colors.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            )

            if (orderedItems.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyState(
                        icon = AppIcons.Sparkles,
                        title = "All Large Photos Optimized",
                        description = "Images larger than 3 MB (3,145,728 bytes) appear here sorted largest-first for visually lossless compression."
                    )
                }
            } else {
                // Top Storage Savings Banner + Format Toggle + Select All Pill
                val bannerShape = RoundedCornerShape(AppRadii.cardLarge)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.sm, vertical = 6.dp)
                        .clip(bannerShape)
                        .background(colors.cardFillBrush)
                        .border(1.dp, colors.cardBorderBrush, bannerShape)
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "${orderedItems.size} photo${if (orderedItems.size == 1) "" else "s"} > 3 MB • ${formatCompressSize(totalBytes)} total",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Est. save ~${formatCompressSize(totalEstSavedBytes)} • Full resolution & EXIF preserved",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.sp,
                                color = if (colors.isDark) Color(0xFF6EE7B7) else Color(0xFF059669)
                            )
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GlassPill(
                                text = if (allSelected) "Deselect All" else "Select All (${orderedItems.size})",
                                isSelected = allSelected,
                                leadingIcon = AppIcons.Check,
                                onClick = {
                                    selectedIds = if (allSelected) emptySet() else orderedItems.map { it.id }.toSet()
                                }
                            )
                            CompressionOutputFormat.entries.forEach { fmt ->
                                GlassPill(
                                    text = "${fmt.extension.uppercase(Locale.US)} ${fmt.defaultQuality}%",
                                    isSelected = selectedFormat == fmt,
                                    onClick = { selectedFormat = fmt }
                                )
                            }
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(columns),
                        contentPadding = PaddingValues(
                            start = AppSpacing.sm,
                            end = AppSpacing.sm,
                            top = AppSpacing.xs,
                            bottom = if (isSelectionMode) 116.dp else AppSpacing.subScreenBottomPadding
                        ),
                        horizontalArrangement = Arrangement.spacedBy(gap),
                        verticalArrangement = Arrangement.spacedBy(gap),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(
                            items = orderedItems,
                            key = { "large_${it.id}" }
                        ) { item ->
                            Box {
                                ScreenshotGridItem(
                                    item = item,
                                    isSelected = item.id in selectedIds,
                                    isSelectionMode = isSelectionMode,
                                    onClick = {
                                        if (isSelectionMode) {
                                            selectedIds = if (item.id in selectedIds) {
                                                selectedIds - item.id
                                            } else {
                                                selectedIds + item.id
                                            }
                                        } else {
                                            soloPreviewItem = item
                                        }
                                    },
                                    onLongClick = {
                                        selectedIds = if (item.id in selectedIds) {
                                            selectedIds - item.id
                                        } else {
                                            selectedIds + item.id
                                        }
                                    },
                                    cornerRadius = radius
                                )

                                // Corner exact file size badge (ordered largest -> smallest)
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(6.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xCC0D0E12))
                                        .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                                        .padding(horizontal = 7.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = formatCompressSize(item.sizeBytes),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White
                                        )
                                    )
                                }

                                // Quick solo compress trigger when not in selection mode
                                if (!isSelectionMode) {
                                    Row(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(6.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xD90E0E13))
                                            .border(1.dp, Color(0x8834D399), CircleShape)
                                            .clickable { soloPreviewItem = item }
                                            .padding(horizontal = 7.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.Sparkle,
                                            contentDescription = "Compress",
                                            tint = Color(0xFF6EE7B7),
                                            modifier = Modifier.size(10.dp)
                                        )
                                        Text(
                                            text = "Compress",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color(0xFF6EE7B7)
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (orderedItems.size > 15) {
                        GlassFastScrollbar(
                            gridState = gridState,
                            itemCount = orderedItems.size,
                            showAlphabetBubble = false,
                            topPadding = 8.dp,
                            bottomPadding = if (isSelectionMode) 116.dp else 92.dp,
                            modifier = Modifier.align(Alignment.CenterEnd)
                        )
                    }
                }
            }
        }

        // Batch / Select All Floating Frosted Compression Dock
        if (isSelectionMode) {
            val dockShape = RoundedCornerShape(AppRadii.cardLarge)
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .fillMaxWidth()
                    .clip(dockShape)
                    .background(if (colors.isDark) Color(0xEB101116) else Color(0xF5FFFFFF))
                    .border(1.dp, colors.cardBorderBrush, dockShape)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${selectedItemsList.size} selected • ${formatCompressSize(selectedOriginalBytes)}",
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Est. -> ${formatCompressSize(selectedEstAfterBytes)} (Save ${formatCompressSize((selectedOriginalBytes - selectedEstAfterBytes).coerceAtLeast(0L))})",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 11.sp,
                            color = if (colors.isDark) Color(0xFF6EE7B7) else Color(0xFF059669)
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (colors.isDark) Color.White else Color(0xFF111116))
                        .clickable { pendingModePickerItems = selectedItemsList }
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = "Compress (${selectedItemsList.size})",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            color = if (colors.isDark) Color.Black else Color.White
                        )
                    )
                }
            }
        }

        // Solo Before vs After Zoomable Comparison Overlay
        soloPreviewItem?.let { item ->
            SoloCompressCompareDialog(
                item = item,
                format = selectedFormat,
                onDismiss = { soloPreviewItem = null },
                onOpenViewer = {
                    soloPreviewItem = null
                    onOpenFullViewer(item, orderedItems)
                },
                onCompressReplace = {
                    soloPreviewItem = null
                    launchCompression(listOf(item), true, selectedFormat)
                },
                onCompressCopy = {
                    soloPreviewItem = null
                    launchCompression(listOf(item), false, selectedFormat)
                }
            )
        }

        // Batch Replace Originals vs Save Copy Picker Overlay
        pendingModePickerItems?.let { targetList ->
            BatchCompressionModeOverlay(
                items = targetList,
                format = selectedFormat,
                onReplaceOriginals = {
                    pendingModePickerItems = null
                    selectedIds = emptySet()
                    launchCompression(targetList, true, selectedFormat)
                },
                onSaveCopies = {
                    pendingModePickerItems = null
                    selectedIds = emptySet()
                    launchCompression(targetList, false, selectedFormat)
                },
                onDismiss = { pendingModePickerItems = null }
            )
        }

        // Live Batch Progress & Completion Frosted Overlay
        if (batchProgress.isRunning || batchProgress.isCompleted) {
            BatchCompressionProgressOverlay(
                progress = batchProgress,
                onDismiss = onDismissBatchProgress
            )
        }
    }
}

@Composable
private fun SoloCompressCompareDialog(
    item: ScreenshotItem,
    format: CompressionOutputFormat,
    onDismiss: () -> Unit,
    onOpenViewer: () -> Unit,
    onCompressReplace: () -> Unit,
    onCompressCopy: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    var preview by remember(item.id, format) { mutableStateOf<CompressionPreviewData?>(null) }
    var isLoading by remember(item.id, format) { mutableStateOf(true) }
    var splitFraction by remember { mutableFloatStateOf(0.5f) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(item.id, format) {
        isLoading = true
        preview = LosslessImageCompressor.generatePreview(context, item, format)
        isLoading = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD9000000))
            .clickable(onClick = onDismiss)
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        val cardShape = RoundedCornerShape(24.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .background(if (colors.isDark) Color(0xFF101116) else Color.White)
                .border(1.dp, colors.cardBorderBrush, cardShape)
                .clickable(enabled = false, onClick = {})
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.filename,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${item.width} × ${item.height} • Full resolution preserved",
                        style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
                    )
                }
                TextButton(onClick = onOpenViewer) {
                    Text("Full View")
                }
            }

            // Interactive Split Before vs After Pinch-to-Zoom Preview
            val previewBoxShape = RoundedCornerShape(18.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(previewBoxShape)
                    .background(Color.Black)
                    .clipToBounds()
                    .pointerInput(item.id) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newScale = (zoomScale * zoom).coerceIn(1f, 5f)
                            zoomScale = newScale
                            panOffset = if (newScale > 1f) {
                                Offset(panOffset.x + pan.x, panOffset.y + pan.y)
                            } else {
                                Offset.Zero
                            }
                        }
                    }
                    .pointerInput(preview) {
                        detectHorizontalDragGestures { change, _ ->
                            if (zoomScale <= 1.05f && size.width > 0) {
                                change.consume()
                                splitFraction = (change.position.x / size.width.toFloat()).coerceIn(0.02f, 0.98f)
                            }
                        }
                    }
            ) {
                // Original layer (left side / full base)
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(item.uri)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .build(),
                    contentDescription = "Original photo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = zoomScale
                            scaleY = zoomScale
                            translationX = panOffset.x
                            translationY = panOffset.y
                        }
                )

                // Compressed preview layer (full identical size, clipped right of splitFraction)
                val previewFile = preview?.previewFilePath?.let { File(it) }?.takeIf { it.exists() }
                if (previewFile != null) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(previewFile)
                            .diskCachePolicy(CachePolicy.DISABLED)
                            .build(),
                        contentDescription = "Compressed preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .drawWithContent {
                                clipRect(left = size.width * splitFraction) {
                                    this@drawWithContent.drawContent()
                                }
                            }
                            .graphicsLayer {
                                scaleX = zoomScale
                                scaleY = zoomScale
                                translationX = panOffset.x
                                translationY = panOffset.y
                            }
                    )
                }

                // Vertical split divider handle
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val splitX = size.width * splitFraction
                    drawLine(
                        color = Color.White,
                        start = Offset(splitX, 0f),
                        end = Offset(splitX, size.height),
                        strokeWidth = 2.dp.toPx()
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 8.dp.toPx(),
                        center = Offset(splitX, size.height / 2f)
                    )
                }

                // Before / After corner pills
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                        .clip(CircleShape)
                        .background(Color(0xCC0D0E12))
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Before: ${formatCompressSize(item.sizeBytes)}",
                        style = MaterialTheme.typography.labelSmall.copy(color = Color.White)
                    )
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .clip(CircleShape)
                        .background(Color(0xD9064E3B))
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    val afterText = when {
                        isLoading -> "Calculating..."
                        preview != null -> "After: ${formatCompressSize(preview!!.compressedBytes)} (-${preview!!.savingsPercent}%)"
                        else -> "Preview unavailable"
                    }
                    Text(
                        text = afterText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = Color(0xFF6EE7B7),
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }

                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center).size(28.dp),
                        color = Color.White,
                        strokeWidth = 2.5.dp
                    )
                }
            }

            if (preview != null) {
                Text(
                    text = "Save ${formatCompressSize(preview!!.bytesSaved)} (${preview!!.savingsPercent}% smaller) • Zero visible quality loss",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.Medium,
                        color = if (colors.isDark) Color(0xFF6EE7B7) else Color(0xFF059669)
                    )
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .border(1.dp, colors.cardBorderBrush, CircleShape)
                        .clickable(onClick = onCompressCopy)
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Save Copy",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1.35f)
                        .clip(CircleShape)
                        .background(if (colors.isDark) Color.White else Color(0xFF111116))
                        .clickable(onClick = onCompressReplace)
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (preview != null) {
                            "Replace Original (-${formatCompressSize(preview!!.bytesSaved)})"
                        } else {
                            "Replace Original"
                        },
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            color = if (colors.isDark) Color.Black else Color.White
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun BatchCompressionModeOverlay(
    items: List<ScreenshotItem>,
    format: CompressionOutputFormat,
    onReplaceOriginals: () -> Unit,
    onSaveCopies: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    val totalOrig = remember(items) { items.sumOf { it.sizeBytes } }
    val estAfter = remember(items, format) {
        items.sumOf { LosslessImageCompressor.estimateCompressedBytes(it.sizeBytes, it.originalMimeType, format) }
    }
    val estSave = (totalOrig - estAfter).coerceAtLeast(0L)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xCC000000))
            .clickable(onClick = onDismiss)
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        val shape = RoundedCornerShape(24.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(if (colors.isDark) Color(0xFF101116) else Color.White)
                .border(1.dp, colors.cardBorderBrush, shape)
                .clickable(enabled = false, onClick = {})
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Compress ${items.size} Photo${if (items.size == 1) "" else "s"}",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            )
            Text(
                text = "${formatCompressSize(totalOrig)} -> Est. ${formatCompressSize(estAfter)} (Save ~${formatCompressSize(estSave)}). Full pixel resolution and EXIF metadata remain untouched.",
                style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(if (colors.isDark) Color.White else Color(0xFF111116))
                    .clickable(onClick = onReplaceOriginals)
                    .padding(vertical = 13.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Replace Originals (Free Up Space)",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        color = if (colors.isDark) Color.Black else Color.White
                    )
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .border(1.dp, colors.cardBorderBrush, CircleShape)
                    .clickable(onClick = onSaveCopies)
                    .padding(vertical = 13.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Save Compressed Copies (Pictures/Glimpse_Compressed)",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                )
            }
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                Text("Cancel")
            }
        }
    }
}

@Composable
private fun BatchCompressionProgressOverlay(
    progress: BatchCompressionProgress,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    val frac = if (progress.totalCount > 0) {
        progress.currentIndex.toFloat() / progress.totalCount.toFloat()
    } else 0f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD9000000))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        val shape = RoundedCornerShape(24.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(if (colors.isDark) Color(0xFF101116) else Color.White)
                .border(1.dp, colors.cardBorderBrush, shape)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = when {
                    !progress.errorMessage.isNullOrBlank() -> "Compression Paused"
                    progress.isCompleted -> "Space Saved!"
                    else -> "Compressing ${progress.currentIndex} / ${progress.totalCount}"
                },
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            )
            if (progress.isRunning) {
                LinearProgressIndicator(
                    progress = { frac.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                    color = Color(0xFF34D399)
                )
                Text(
                    text = "Saved ${formatCompressSize(progress.savedBytesSoFar)} so far • ${progress.currentFilename}",
                    style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                val summary = progress.errorMessage ?: buildString {
                    append("Compressed ${progress.completedCount} photo${if (progress.completedCount == 1) "" else "s"}")
                    append(" • Freed ${formatCompressSize(progress.savedBytesSoFar)}")
                    if (progress.skippedCount > 0) {
                        append(" (${progress.skippedCount} already optimal)")
                    }
                }
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium.copy(color = colors.textSecondary)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(if (colors.isDark) Color.White else Color(0xFF111116))
                        .clickable(onClick = onDismiss)
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Done",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            color = if (colors.isDark) Color.Black else Color.White
                        )
                    )
                }
            }
        }
    }
}

private fun formatCompressSize(bytes: Long): String {
    return when {
        bytes >= 1024L * 1024L * 1024L -> String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        bytes >= 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> "$bytes B"
    }
}
