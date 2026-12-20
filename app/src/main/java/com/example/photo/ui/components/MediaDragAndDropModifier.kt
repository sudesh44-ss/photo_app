package com.example.photo.ui.components

import android.content.ClipData
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Point
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.view.View
import androidx.compose.foundation.draganddrop.dragAndDropSource
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropTransferData
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path as ComposePath
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil.memory.MemoryCache
import com.example.photo.engine.viewer.SubjectCutoutResult
import com.example.photo.model.ScreenshotItem
import com.example.photo.util.AppImageLoader
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure helper & Android System DragShadow builder for cross-app drag-and-drop (`100896.jpg`):
 * - Uses `View.DRAG_FLAG_GLOBAL or View.DRAG_FLAG_GLOBAL_URI_READ` so split-screen / floating
 *   windows (Gemini, NEXA, WhatsApp, Gmail, Notes) immediately gain read permission on drop.
 * - Renders a `96.dp × 96.dp` (`16.dp` corner radius) floating thumbnail with hairline border,
 *   soft elevation shadow, and multi-select count pill badge (`3`).
 */
object MediaDragAndDropHelper {

    const val GLOBAL_DRAG_FLAGS: Int = View.DRAG_FLAG_GLOBAL or View.DRAG_FLAG_GLOBAL_URI_READ
    const val SHADOW_CARD_DP: Float = 96f
    const val SHADOW_CORNER_DP: Float = 16f

    fun isItemEligibleForDrag(
        isHidden: Boolean,
        isRecycled: Boolean,
        hasValidUri: Boolean,
        isViewerLocked: Boolean = false
    ): Boolean = !isViewerLocked && !isHidden && !isRecycled && hasValidUri

    fun filterDraggableMedia(
        items: List<ScreenshotItem>,
        isViewerLocked: Boolean = false
    ): List<ScreenshotItem> {
        if (isViewerLocked) return emptyList()
        return items.filter { item ->
            isItemEligibleForDrag(
                isHidden = item.isHidden,
                isRecycled = item.isRecycled,
                hasValidUri = item.uri != Uri.EMPTY,
                isViewerLocked = false
            )
        }
    }

    fun resolveDragBatchIds(
        primaryId: Long,
        selectedIds: List<Long>,
        eligibleIds: Set<Long>,
        isViewerLocked: Boolean = false
    ): List<Long> {
        if (isViewerLocked || primaryId !in eligibleIds) return emptyList()
        val validSelected = selectedIds.filter { it in eligibleIds }.distinct()
        return if (primaryId in validSelected) {
            listOf(primaryId) + validSelected.filter { it != primaryId }
        } else {
            listOf(primaryId)
        }
    }

    fun resolveDragBatch(
        primaryItem: ScreenshotItem,
        selectedItems: List<ScreenshotItem>,
        isViewerLocked: Boolean = false
    ): List<ScreenshotItem> {
        if (isViewerLocked) return emptyList()
        val validById = (listOf(primaryItem) + selectedItems)
            .let { filterDraggableMedia(it, isViewerLocked = false) }
            .associateBy { it.id }
        val orderedIds = resolveDragBatchIds(
            primaryId = primaryItem.id,
            selectedIds = selectedItems.map { it.id },
            eligibleIds = validById.keys,
            isViewerLocked = false
        )
        return orderedIds.mapNotNull { validById[it] }
    }

    fun buildMediaClipData(
        context: Context,
        uris: List<Uri>,
        label: String = "Glimpse Media"
    ): ClipData? {
        val valid = uris.filter { it != Uri.EMPTY }.distinct()
        if (valid.isEmpty()) return null
        val clip = ClipData.newUri(context.contentResolver, label, valid.first())
        for (idx in 1 until valid.size) {
            clip.addItem(ClipData.Item(valid[idx]))
        }
        return clip
    }

    fun buildTransferData(
        context: Context,
        items: List<ScreenshotItem>,
        isViewerLocked: Boolean = false
    ): DragAndDropTransferData? {
        val valid = filterDraggableMedia(items, isViewerLocked)
        val clip = buildMediaClipData(context, valid.map { it.uri }) ?: return null
        return DragAndDropTransferData(
            clipData = clip,
            flags = GLOBAL_DRAG_FLAGS
        )
    }

    fun buildCutoutTransferData(
        context: Context,
        cutoutUri: Uri,
        isViewerLocked: Boolean = false
    ): DragAndDropTransferData? {
        if (isViewerLocked || cutoutUri == Uri.EMPTY) return null
        val clip = buildMediaClipData(context, listOf(cutoutUri), "Glimpse Sticker") ?: return null
        return DragAndDropTransferData(
            clipData = clip,
            flags = GLOBAL_DRAG_FLAGS
        )
    }

    fun findCachedThumbnailBitmap(context: Context, item: ScreenshotItem): Bitmap? {
        val cacheKey = "thumb_${item.id}_${item.dateModified}_${item.sizeBytes}_${item.isHidden}"
        val coilBmp = runCatching {
            AppImageLoader.get(context).memoryCache?.get(MemoryCache.Key(cacheKey))?.bitmap
        }.getOrNull()
        val raw = coilBmp ?: ThumbnailCache.cache.get((item.vaultFilePath ?: item.uri.toString()) + "_300")
        return toSoftwareBitmap(raw)
    }

    fun toSoftwareBitmap(bitmap: Bitmap?): Bitmap? {
        if (bitmap == null || bitmap.isRecycled) return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bitmap.config == Bitmap.Config.HARDWARE) {
            return runCatching { bitmap.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
        }
        return bitmap
    }

    fun launchSystemDrag(
        view: View,
        context: Context,
        items: List<ScreenshotItem>,
        previewBitmap: Bitmap?,
        isViewerLocked: Boolean = false
    ): Boolean {
        val valid = filterDraggableMedia(items, isViewerLocked)
        if (valid.isEmpty()) return false
        val clip = buildMediaClipData(context, valid.map { it.uri }) ?: return false
        val first = valid.first()
        val shadow = GlimpseDragShadowBuilder(
            density = context.resources.displayMetrics.density.coerceAtLeast(1f),
            previewBitmap = toSoftwareBitmap(previewBitmap),
            itemCount = valid.size,
            isVideo = first.isVideo
        )
        return startDragCompat(view, clip, shadow)
    }

    fun launchSystemCutoutDrag(
        view: View,
        context: Context,
        cutout: SubjectCutoutResult,
        isViewerLocked: Boolean = false
    ): Boolean {
        if (isViewerLocked || cutout.contentUri == Uri.EMPTY) return false
        val clip = buildMediaClipData(context, listOf(cutout.contentUri), "Glimpse Sticker") ?: return false
        val shadow = GlimpseDragShadowBuilder(
            density = context.resources.displayMetrics.density.coerceAtLeast(1f),
            previewBitmap = cutout.cutoutBitmap,
            itemCount = 1,
            isVideo = false
        )
        return startDragCompat(view, clip, shadow)
    }

    fun launchSystemUriDrag(
        view: View,
        context: Context,
        uris: List<Uri>,
        label: String = "Glimpse Media",
        previewBitmap: Bitmap?,
        isVideo: Boolean = false,
        isViewerLocked: Boolean = false
    ): Boolean {
        if (isViewerLocked) return false
        val clip = buildMediaClipData(context, uris, label) ?: return false
        val shadow = GlimpseDragShadowBuilder(
            density = context.resources.displayMetrics.density.coerceAtLeast(1f),
            previewBitmap = previewBitmap,
            itemCount = uris.size,
            isVideo = isVideo
        )
        return startDragCompat(view, clip, shadow)
    }

    private fun startDragCompat(
        view: View,
        clipData: ClipData,
        shadowBuilder: View.DragShadowBuilder
    ): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                view.startDragAndDrop(clipData, shadowBuilder, null, GLOBAL_DRAG_FLAGS)
            } else {
                @Suppress("DEPRECATION")
                view.startDrag(clipData, shadowBuilder, null, 0)
            }
        }.getOrDefault(false)
    }
}

/**
 * Android View [View.DragShadowBuilder] rendering a sleek `96.dp × 96.dp` (`16.dp` rounded corners)
 * thumbnail card with soft elevation drop shadow, hairline white border, and optional count badge.
 */
internal class GlimpseDragShadowBuilder(
    private val density: Float,
    private val previewBitmap: Bitmap?,
    private val itemCount: Int,
    private val isVideo: Boolean
) : View.DragShadowBuilder() {

    private val cardPx: Float = MediaDragAndDropHelper.SHADOW_CARD_DP * density
    private val cornerPx: Float = MediaDragAndDropHelper.SHADOW_CORNER_DP * density
    private val shadowPadPx: Float = 10f * density
    private val totalSizePx: Int = (cardPx + shadowPadPx * 2f).roundToInt()

    override fun onProvideShadowMetrics(outShadowSize: Point, outShadowTouchPoint: Point) {
        outShadowSize.set(totalSizePx, totalSizePx)
        outShadowTouchPoint.set(totalSizePx / 2, totalSizePx / 2)
    }

    override fun onDrawShadow(canvas: Canvas) {
        val left = shadowPadPx
        val top = shadowPadPx
        val right = left + cardPx
        val bottom = top + cardPx
        val cardRect = RectF(left, top, right, bottom)

        // Elevated shadow halo + frosted dark backing
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.argb(235, 18, 20, 26)
            setShadowLayer(8f * density, 0f, 3f * density, AndroidColor.argb(145, 0, 0, 0))
        }
        canvas.drawRoundRect(cardRect, cornerPx, cornerPx, bgPaint)

        // Clipped center-cropped thumbnail bitmap
        val bmp = previewBitmap
        if (bmp != null && !bmp.isRecycled && bmp.width > 0 && bmp.height > 0) {
            canvas.save()
            val clipPath = Path().apply {
                addRoundRect(cardRect, cornerPx, cornerPx, Path.Direction.CW)
            }
            canvas.clipPath(clipPath)
            val srcW = bmp.width.toFloat()
            val srcH = bmp.height.toFloat()
            val scale = maxOf(cardPx / srcW, cardPx / srcH)
            val drawW = srcW * scale
            val drawH = srcH * scale
            val drawLeft = left + (cardPx - drawW) * 0.5f
            val drawTop = top + (cardPx - drawH) * 0.5f
            val destRect = RectF(drawLeft, drawTop, drawLeft + drawW, drawTop + drawH)
            val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(bmp, null, destRect, bmpPaint)
            canvas.restore()
        }

        // Crisp hairline white/glass border (`100896.jpg`)
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.6f * density
            color = AndroidColor.argb(225, 255, 255, 255)
        }
        canvas.drawRoundRect(cardRect, cornerPx, cornerPx, borderPaint)

        // Bottom-left compact video pill
        if (isVideo) {
            val pillW = 24f * density
            val pillH = 16f * density
            val pillRect = RectF(left + 6f * density, bottom - 6f * density - pillH, left + 6f * density + pillW, bottom - 6f * density)
            val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.argb(200, 12, 13, 18)
            }
            canvas.drawRoundRect(pillRect, pillH / 2f, pillH / 2f, pillPaint)
            val triPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.WHITE }
            val cx = pillRect.centerX()
            val cy = pillRect.centerY()
            val r = 4f * density
            val tri = Path().apply {
                moveTo(cx - r * 0.5f, cy - r)
                lineTo(cx + r, cy)
                lineTo(cx - r * 0.5f, cy + r)
                close()
            }
            canvas.drawPath(tri, triPaint)
        }

        // Top-right multi-item count pill badge (`3`)
        if (itemCount > 1) {
            val badgeText = itemCount.toString()
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.WHITE
                textSize = 12f * density
                isFakeBoldText = true
                textAlign = Paint.Align.CENTER
            }
            val badgeHeight = 22f * density
            val textWidth = textPaint.measureText(badgeText)
            val badgeWidth = maxOf(badgeHeight, textWidth + 12f * density)
            val badgeRight = right - 4f * density
            val badgeTop = top + 4f * density
            val badgeRect = RectF(badgeRight - badgeWidth, badgeTop, badgeRight, badgeTop + badgeHeight)
            val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = AndroidColor.argb(255, 37, 99, 235)
            }
            canvas.drawRoundRect(badgeRect, badgeHeight / 2f, badgeHeight / 2f, badgePaint)
            val badgeBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.2f * density
                color = AndroidColor.WHITE
            }
            canvas.drawRoundRect(badgeRect, badgeHeight / 2f, badgeHeight / 2f, badgeBorder)
            val textY = badgeRect.centerY() - (textPaint.descent() + textPaint.ascent()) * 0.5f
            canvas.drawText(badgeText, badgeRect.centerX(), textY, textPaint)
        }
    }
}

/**
 * Reusable Jetpack Compose modifier enabling cross-app drag-and-drop via [Modifier.dragAndDropSource]
 * with a `96.dp × 96.dp` (`16.dp` radius) rounded thumbnail preview and multi-select count badge.
 */
@Composable
fun Modifier.glimpseMediaDragSource(
    items: List<ScreenshotItem>,
    previewBitmap: ImageBitmap? = null,
    enabled: Boolean = true,
    isViewerLocked: Boolean = false
): Modifier {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val draggableItems = MediaDragAndDropHelper.filterDraggableMedia(items, isViewerLocked)
    if (!enabled || draggableItems.isEmpty()) return this

    return this.dragAndDropSource(
        drawDragDecoration = {
            drawCompactGlimpseDragDecoration(
                previewBitmap = previewBitmap,
                itemCount = draggableItems.size
            )
        },
        transferData = { _ ->
            val transferData = MediaDragAndDropHelper.buildTransferData(
                context = context,
                items = draggableItems,
                isViewerLocked = isViewerLocked
            ) ?: return@dragAndDropSource null
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            transferData
        }
    )
}

/**
 * Single/multi-URI Compose drag source variant (for Smart Subject Cutout PNGs and [VideosScreen] rows).
 */
@Composable
fun Modifier.glimpseUriDragSource(
    uris: List<Uri>,
    label: String = "Glimpse Media",
    previewBitmap: ImageBitmap? = null,
    enabled: Boolean = true,
    isViewerLocked: Boolean = false
): Modifier {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val validUris = uris.filter { it != Uri.EMPTY }
    if (!enabled || isViewerLocked || validUris.isEmpty()) return this

    return this.dragAndDropSource(
        drawDragDecoration = {
            drawCompactGlimpseDragDecoration(
                previewBitmap = previewBitmap,
                itemCount = validUris.size
            )
        },
        transferData = { _ ->
            val clip = MediaDragAndDropHelper.buildMediaClipData(context, validUris, label)
                ?: return@dragAndDropSource null
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            DragAndDropTransferData(
                clipData = clip,
                flags = MediaDragAndDropHelper.GLOBAL_DRAG_FLAGS
            )
        }
    )
}

private fun DrawScope.drawCompactGlimpseDragDecoration(
    previewBitmap: ImageBitmap?,
    itemCount: Int
) {
    val targetSide = min(size.minDimension, 96.dp.toPx()).coerceAtLeast(48.dp.toPx())
    val left = (size.width - targetSide) * 0.5f
    val top = (size.height - targetSide) * 0.5f
    val cornerPx = 16.dp.toPx()

    drawRoundRect(
        color = Color(0xEC121319),
        topLeft = Offset(left, top),
        size = Size(targetSide, targetSide),
        cornerRadius = CornerRadius(cornerPx, cornerPx)
    )

    if (previewBitmap != null && previewBitmap.width > 0 && previewBitmap.height > 0) {
        val clip = ComposePath().apply {
            addRoundRect(
                androidx.compose.ui.geometry.RoundRect(
                    left = left,
                    top = top,
                    right = left + targetSide,
                    bottom = top + targetSide,
                    cornerRadius = CornerRadius(cornerPx, cornerPx)
                )
            )
        }
        clipPath(clip) {
            val scale = maxOf(
                targetSide / previewBitmap.width.toFloat(),
                targetSide / previewBitmap.height.toFloat()
            )
            val drawW = (previewBitmap.width * scale).roundToInt().coerceAtLeast(1)
            val drawH = (previewBitmap.height * scale).roundToInt().coerceAtLeast(1)
            val drawX = (left + (targetSide - drawW) * 0.5f).roundToInt()
            val drawY = (top + (targetSide - drawH) * 0.5f).roundToInt()
            drawImage(
                image = previewBitmap,
                dstOffset = IntOffset(drawX, drawY),
                dstSize = IntSize(drawW, drawH)
            )
        }
    }

    drawRoundRect(
        color = Color.White.copy(alpha = 0.88f),
        topLeft = Offset(left, top),
        size = Size(targetSide, targetSide),
        cornerRadius = CornerRadius(cornerPx, cornerPx),
        style = Stroke(width = 1.6.dp.toPx())
    )

    if (itemCount > 1) {
        val badgeRadius = 10.dp.toPx()
        val center = Offset(left + targetSide - 12.dp.toPx(), top + 12.dp.toPx())
        drawCircle(
            color = Color(0xFF2563EB),
            radius = badgeRadius,
            center = center
        )
        drawCircle(
            color = Color.White,
            radius = badgeRadius,
            center = center,
            style = Stroke(width = 1.2.dp.toPx())
        )
    }
}
