package com.example.photo.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.unit.sp
import com.example.photo.model.TimelineGrouper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import com.example.photo.engine.security.findFragmentActivity
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.example.photo.model.ScreenshotItem
import com.example.photo.util.AppImageLoader
import com.example.photo.util.PersistentThumbModel
import com.example.photo.util.ThumbnailCacheManager
import java.io.File
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.GlassBorder
import com.example.photo.ui.theme.GlassCardFill
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.ui.theme.GlassSurfaceElevated
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Lightweight in-memory thumbnail cache using Android native APIs.
 */
object ThumbnailCache {
    private val maxMemory = (Runtime.getRuntime().maxMemory() / 1024).toInt()
    private val cacheSize = maxMemory / 8
    val cache = object : LruCache<String, Bitmap>(cacheSize) {
        override fun sizeOf(key: String, bitmap: Bitmap): Int {
            return bitmap.byteCount / 1024
        }
    }

    suspend fun loadThumbnail(
        context: Context,
        uri: Uri,
        targetSize: Int = 300,
        vaultFilePath: String? = null
    ): Bitmap? = withContext(Dispatchers.IO) {
        val cacheKey = (vaultFilePath ?: uri.toString()) + "_$targetSize"
        cache.get(cacheKey)?.let { return@withContext it }

        try {
            val bitmap = when {
                !vaultFilePath.isNullOrBlank() -> {
                    loadBitmapFromFile(File(vaultFilePath), targetSize)
                }
                uri.scheme == "file" || (uri.scheme == null && uri.path?.startsWith("/") == true) -> {
                    val file = File(uri.path ?: "")
                    if (file.exists()) loadBitmapFromFile(file, targetSize) else null
                }
                else -> {
                    loadBitmapFromContentResolver(context, uri, targetSize)
                }
            }
            bitmap?.let { cache.put(cacheKey, it) }
            bitmap
        } catch (_: Exception) {
            null
        }
    }

    private fun loadBitmapFromFile(file: File, targetSize: Int): Bitmap? {
        if (!file.exists() || file.length() == 0L) return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                return android.media.ThumbnailUtils.createImageThumbnail(file, Size(targetSize, targetSize), null)
            } catch (_: Exception) {}
        }
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        val w = opts.outWidth
        val h = opts.outHeight
        if (w <= 0 || h <= 0) return null

        var sample = 1
        if (w > targetSize || h > targetSize) {
            val halfW = w / 2
            val halfH = h / 2
            while ((halfW / sample) >= targetSize && (halfH / sample) >= targetSize) {
                sample *= 2
            }
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
        }
        return BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
    }

    private fun loadBitmapFromContentResolver(context: Context, uri: Uri, targetSize: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                return context.contentResolver.loadThumbnail(uri, Size(targetSize, targetSize), null)
            } catch (_: Exception) {}
        }
        val stream = context.contentResolver.openInputStream(uri)
        return stream?.use {
            val sample = if (targetSize > 800) 1 else 4
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeStream(it, null, opts)
        }
    }
}

/**
 * AMOLED Liquid Glass Grid item for screenshot thumbnails.
 * Adapts corner radius to current column density (2 cols: 16.dp, 3 cols: 12.dp, 4 cols: 8.dp).
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun ScreenshotGridItem(
    item: ScreenshotItem,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = AppRadii.md,
    enableLongClickGesture: Boolean = true,
    tileAspectRatio: Float = 1f,
    burstCount: Int = 0,
    dragItems: List<ScreenshotItem> = listOf(item),
    enableCrossAppDrag: Boolean = true
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val haptics = LocalHapticFeedback.current
    val boundsRegistry = LocalThumbnailBoundsRegistry.current
    val isInMultiWindow = remember(context) { context.findFragmentActivity()?.isInMultiWindowMode == true }

    if (boundsRegistry != null) {
        DisposableEffect(item.id, boundsRegistry) {
            onDispose { boundsRegistry.removeMediaBounds(item.id) }
        }
    }

    // Zero main-thread File.exists() or disk I/O during composition:
    // PersistentThumbnailInterceptor resolves persistent_thumbs/*.webp strictly on Dispatchers.IO.
    val thumbModel = remember(item.id, item.isHidden, item.thumbnailPath, item.vaultFilePath, item.uri) {
        PersistentThumbModel(
            id = item.id,
            uri = item.uri,
            filePath = item.filePath,
            isHidden = item.isHidden,
            vaultFilePath = item.vaultFilePath,
            thumbnailPath = item.thumbnailPath
        )
    }

    val cacheKey = "thumb_${item.id}_${item.dateModified}_${item.sizeBytes}_${item.isHidden}"
    val imageRequest = remember(thumbModel, cacheKey) {
        ImageRequest.Builder(context)
            .data(thumbModel)
            .memoryCacheKey(cacheKey)
            .diskCacheKey(cacheKey)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .bitmapConfig(Bitmap.Config.RGB_565)
            .allowHardware(true)
            .size(ThumbnailCacheManager.THUMBNAIL_SIZE, ThumbnailCacheManager.THUMBNAIL_SIZE)
            .scale(Scale.FILL)
            .crossfade(false)
            .build()
    }

    val scale by animateFloatAsState(
        targetValue = if (isSelected) 0.90f else 1f,
        label = "selectionTileScale"
    )
    val animatedCorner by animateDpAsState(
        targetValue = if (isSelected) 16.dp else cornerRadius,
        label = "selectionTileCorner"
    )

    val useComposeDragSource = enableLongClickGesture &&
        enableCrossAppDrag &&
        !item.isHidden &&
        !item.isRecycled &&
        (isInMultiWindow || (isSelectionMode && isSelected))

    val dragPreviewImage = if (useComposeDragSource) {
        remember(item.id, item.dateModified, item.sizeBytes, useComposeDragSource) {
            MediaDragAndDropHelper.findCachedThumbnailBitmap(context, item)?.asImageBitmap()
        }
    } else {
        null
    }

    val dragSourceModifier = if (useComposeDragSource) {
        Modifier.glimpseMediaDragSource(
            items = dragItems.ifEmpty { listOf(item) },
            previewBitmap = dragPreviewImage,
            enabled = true
        )
    } else {
        Modifier
    }

    val interactionModifier = if (enableLongClickGesture && !useComposeDragSource) {
        Modifier.combinedClickable(
            onClick = onClick,
            onLongClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onLongClick()
            }
        )
    } else {
        Modifier.clickable(onClick = onClick)
    }

    Box(
        modifier = modifier
            .aspectRatio(tileAspectRatio)
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    boundsRegistry?.updateMediaBounds(item.id, coords.boundsInRoot())
                }
            }
            .clip(RoundedCornerShape(cornerRadius))
            .background(if (isSelected) Color(0xFF121214) else colors.cardFill)
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) Color(0x55FFFFFF) else colors.border,
                shape = RoundedCornerShape(cornerRadius)
            )
            .then(dragSourceModifier)
            .then(interactionModifier)
    ) {
        AsyncImage(
            model = imageRequest,
            imageLoader = AppImageLoader.get(context),
            contentDescription = item.filename,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(scaleX = scale, scaleY = scale)
                .clip(RoundedCornerShape(animatedCorner))
        )

        // Favorite Badge
        if (item.isFavorite) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(20.dp),
                shape = CircleShape,
                color = colors.background.copy(alpha = 0.75f),
                border = androidx.compose.foundation.BorderStroke(1.dp, colors.border)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = AppIcons.Star,
                        contentDescription = "Favorite",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
        }

        // Hidden by folder badge
        if (item.hiddenByFolderId != null) {
            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(20.dp),
                shape = CircleShape,
                color = colors.background.copy(alpha = 0.75f),
                border = androidx.compose.foundation.BorderStroke(1.dp, colors.border)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = AppIcons.FolderLock,
                        contentDescription = "Hidden by Folder",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
        }

        // Video Duration Pill Badge (`01:22 ▶` — 591014ba...jpg / 100520.jpg)
        if (item.isVideo) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 6.dp, vertical = 2.5.dp)
            ) {
                Text(
                    text = "${TimelineGrouper.formatVideoDurationClock(item.durationMs)} ▶",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = Color.White,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }
        } else if (burstCount > 1) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.72f))
                    .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                    .padding(horizontal = 7.dp, vertical = 2.5.dp)
            ) {
                Text(
                    text = "$burstCount shots",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = Color.White,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }
        }

        // Selection Checkmark Overlay
        if (isSelectionMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        if (isSelected) Color.White.copy(alpha = 0.14f)
                        else Color.Transparent
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(
                        if (isSelected) {
                            if (!colors.isDark) Color(0xFF111114) else Color.White.copy(alpha = 0.94f)
                        } else {
                            Color(0x4D000000)
                        }
                    )
                    .border(
                        width = if (isSelected) 1.dp else 1.5.dp,
                        color = if (isSelected) Color.White else Color.White,
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = AppIcons.Check,
                        contentDescription = "Selected",
                        tint = if (!colors.isDark) Color.White else Color.Black,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}
