package com.example.photo.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.AppImageLoader
import com.example.photo.util.PersistentThumbModel
import java.io.File
import java.util.Locale

internal object SmartShareBundleFormatter {
    fun shouldShowBundleChooser(bundleItems: List<ScreenshotItem>): Boolean = bundleItems.size > 1

    fun formatCompactBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe >= 1024L * 1024L * 1024L -> String.format(Locale.US, "%.1f GB", safe / (1024.0 * 1024.0 * 1024.0))
            safe >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", safe / (1024.0 * 1024.0))
            safe >= 1024L -> String.format(Locale.US, "%.0f KB", safe / 1024.0)
            else -> "$safe B"
        }
    }

    fun formatHeaderSubtitle(groupTitle: String, bundleItems: List<ScreenshotItem>): String {
        val clean = groupTitle.trim().ifBlank { "Selected Group" }
        val count = bundleItems.size
        val noun = if (count == 1) "item" else "items"
        return "$clean • $count $noun"
    }

    fun formatFullBundleSubtitle(bundleItems: List<ScreenshotItem>): String {
        val totalBytes = bundleItems.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        val count = bundleItems.size
        val noun = if (count == 1) "item" else "items"
        return "$count $noun • ${formatCompactBytes(totalBytes)}"
    }
}

/**
 * Reusable Frosted Liquid Glass `Share Options` bottom sheet (`103723.jpg`) offering a 2-column
 * visual choice between sharing **Current Photo** (single rounded card) or **Full Bundle** (3-layer
 * fanned stack tucked behind a translucent frosted folder pocket).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartShareBundleSheet(
    groupTitle: String,
    currentItem: ScreenshotItem,
    bundleItems: List<ScreenshotItem>,
    onShareSingle: (ScreenshotItem) -> Unit,
    onShareBundle: (List<ScreenshotItem>) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    val haptic = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetBg = if (colors.isDark) Color(0xFF141416) else Color(0xFFFFFFFF)
    val sheetScrim = if (colors.isDark) Color.Black.copy(alpha = 0.72f) else Color.Black.copy(alpha = 0.45f)
    val cardBg = if (colors.isDark) Color(0xFF1B1C24) else Color(0xFFF3F4F8)
    val cardBorder = if (colors.isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f)

    val effectiveBundle = remember(bundleItems, currentItem) {
        if (bundleItems.isNotEmpty()) bundleItems else listOf(currentItem)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = sheetBg,
        scrimColor = sheetScrim
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Share Options",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = SmartShareBundleFormatter.formatHeaderSubtitle(groupTitle, effectiveBundle),
                        fontSize = 12.5.sp,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = colors.textSecondary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Left Card: Current Photo Only
                ShareChoiceOptionCard(
                    title = if (currentItem.isVideo) "Current Video" else "Current Photo",
                    subtitle = "1 item • ${SmartShareBundleFormatter.formatCompactBytes(currentItem.sizeBytes)}",
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    textPrimary = colors.textPrimary,
                    textSecondary = colors.textSecondary,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDismiss()
                        onShareSingle(currentItem)
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(126.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (colors.isDark) Color(0xFF0E0F14) else Color(0xFFE5E7EB))
                            .border(1.dp, cardBorder, RoundedCornerShape(18.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        SharePreviewThumb(item = currentItem, modifier = Modifier.fillMaxSize())
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(8.dp)
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.56f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Photo,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }

                // Right Card: Full Bundle (Fanned Stack + Translucent Frosted Folder Pocket `103723.jpg`)
                ShareChoiceOptionCard(
                    title = "Full Bundle",
                    subtitle = SmartShareBundleFormatter.formatFullBundleSubtitle(effectiveBundle),
                    cardBg = cardBg,
                    cardBorder = cardBorder,
                    textPrimary = colors.textPrimary,
                    textSecondary = colors.textSecondary,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onDismiss()
                        onShareBundle(effectiveBundle)
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    FannedBundleFolderPreview(
                        items = effectiveBundle,
                        isDark = colors.isDark,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(126.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun ShareChoiceOptionCard(
    title: String,
    subtitle: String,
    cardBg: Color,
    cardBorder: Color,
    textPrimary: Color,
    textSecondary: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    previewContent: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "shareOptionCardScale"
    )

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = cardBg,
        border = BorderStroke(1.dp, cardBorder),
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(22.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            previewContent()
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    fontSize = 11.5.sp,
                    color = textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun FannedBundleFolderPreview(
    items: List<ScreenshotItem>,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val previewSlice = remember(items) { items.take(3) }
    val folderBackColor = if (isDark) Color(0xFF12141B) else Color(0xFFE2E8F0)
    val pocketBrush = Brush.verticalGradient(
        colors = if (isDark) {
            listOf(
                Color.White.copy(alpha = 0.22f),
                Color(0xFF232634).copy(alpha = 0.88f)
            )
        } else {
            listOf(
                Color.White.copy(alpha = 0.92f),
                Color(0xFFE2E8F0).copy(alpha = 0.92f)
            )
        }
    )

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(folderBackColor)
            .border(
                1.dp,
                if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f),
                RoundedCornerShape(18.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        // 3 fanned cards sticking out cleanly above the translucent folder lip (`103723.jpg`)
        val angles = listOf(-8f, 0f, 8f)
        val xOffsets = listOf((-18).dp, 0.dp, 18.dp)
        previewSlice.forEachIndexed { idx, shot ->
            val rot = angles.getOrElse(idx) { 0f }
            val offX = xOffsets.getOrElse(idx) { 0.dp }
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(x = offX, y = 14.dp)
                    .size(width = 64.dp, height = 78.dp)
                    .graphicsLayer { rotationZ = rot }
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            ) {
                SharePreviewThumb(item = shot, modifier = Modifier.fillMaxSize())
            }
        }

        // Translucent Frosted Liquid Glass front folder pocket overlapping bottom 54%
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(66.dp)
                .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 18.dp, bottomEnd = 18.dp))
                .background(pocketBrush)
                .border(
                    width = 1.dp,
                    color = if (isDark) Color.White.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.90f),
                    shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
                )
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.align(Alignment.BottomStart),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Collections,
                    contentDescription = null,
                    tint = if (isDark) Color.White else Color(0xFF0F172A),
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "${items.size} items",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isDark) Color.White else Color(0xFF0F172A)
                )
            }
        }
    }
}

@Composable
private fun SharePreviewThumb(
    item: ScreenshotItem,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val modelData: Any = remember(item.id, item.vaultFilePath, item.uri) {
        item.vaultFilePath?.let { File(it) } ?: PersistentThumbModel(
            id = item.id,
            uri = item.uri,
            filePath = item.filePath,
            isHidden = item.isHidden,
            vaultFilePath = item.vaultFilePath,
            thumbnailPath = item.thumbnailPath
        )
    }
    AsyncImage(
        model = ImageRequest.Builder(context)
            .data(modelData)
            .size(320)
            .crossfade(true)
            .build(),
        imageLoader = AppImageLoader.get(context),
        contentDescription = item.filename,
        contentScale = ContentScale.Crop,
        modifier = modifier
    )
}
