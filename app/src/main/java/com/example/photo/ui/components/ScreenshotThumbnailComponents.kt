package com.example.photo.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Scale
import com.example.photo.model.ScreenshotItem
import com.example.photo.util.AppImageLoader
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
    cornerRadius: Dp = AppRadii.md
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current

    val thumbManager = remember { ThumbnailCacheManager.getInstance(context) }
    val thumbFile = remember(item.id, item.isHidden) {
        thumbManager.getThumbnailFile(item.id, item.isHidden)
    }
    val hasDiskThumb = remember(thumbFile, item.id) {
        thumbFile.exists() && thumbFile.length() > 0L
    }

    if (!hasDiskThumb) {
        LaunchedEffect(item.id, item.isHidden) {
            thumbManager.getOrCreateThumbnail(
                id = item.id,
                uri = item.uri,
                filePath = item.filePath,
                isHidden = item.isHidden,
                vaultFilePath = item.vaultFilePath
            )
        }
    }

    val model = remember(item.id, item.isHidden, hasDiskThumb) {
        if (hasDiskThumb) {
            thumbFile
        } else {
            item.vaultFilePath?.let { File(it) } ?: item.uri
        }
    }

    val imageRequest = remember(model) {
        ImageRequest.Builder(context)
            .data(model)
            .size(ThumbnailCacheManager.THUMBNAIL_SIZE, ThumbnailCacheManager.THUMBNAIL_SIZE)
            .scale(Scale.FILL)
            .crossfade(false)
            .build()
    }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(cornerRadius))
            .background(colors.cardFill)
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) colors.textPrimary else colors.border,
                shape = RoundedCornerShape(cornerRadius)
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        AsyncImage(
            model = imageRequest,
            imageLoader = AppImageLoader.get(context),
            contentDescription = item.filename,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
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

        // Selection Checkmark Overlay
        if (isSelectionMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        if (isSelected) colors.textPrimary.copy(alpha = 0.2f)
                        else Color.Transparent
                    )
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) colors.textPrimary else colors.background.copy(alpha = 0.6f))
                    .border(1.dp, colors.textPrimary, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = AppIcons.Check,
                        contentDescription = "Selected",
                        tint = colors.background,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}
