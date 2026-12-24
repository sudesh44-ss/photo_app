package com.example.photo.util

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.media.ThumbnailUtils
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import coil.ImageLoader
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.decode.SvgDecoder
import coil.decode.VideoFrameDecoder
import coil.disk.DiskCache
import coil.intercept.Interceptor
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ErrorResult
import coil.request.ImageResult
import coil.request.videoFrameMillis
import com.example.photo.engine.cloud.CloudMediaAuthRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Lightweight request model passed from Compose grid items directly to Coil without performing
 * any File.exists() or ContentResolver I/O on the Main thread.
 */
data class PersistentThumbModel(
    val id: Long,
    val uri: Uri,
    val filePath: String,
    val isHidden: Boolean,
    val vaultFilePath: String?,
    val thumbnailPath: String?
)

/**
 * Lightweight request model for MediaStore video thumbnails, cached on Dispatchers.IO.
 */
data class MediaVideoThumbModel(
    val id: Long,
    val uri: Uri,
    val filePath: String
)

/**
 * Zero-local-storage Google Photos streaming model loaded directly by Coil with Bearer auth.
 */
data class CloudMediaThumbModel(
    val ownerSubId: String,
    val mediaItemId: String,
    val imageUrl: String
)

/**
 * Custom Coil Interceptor executing strictly on Dispatchers.IO:
 * - Serves existing persistent_thumbs/{id}.webp instantly when present.
 * - Falls back cleanly to downsampled source decoding while saving the 320px WebP cache
 *   so no thumbnail is ever decoded twice.
 */
private class PersistentThumbnailInterceptor(
    private val appContext: Context
) : Interceptor {

    private val thumbManager by lazy { ThumbnailCacheManager.getInstance(appContext) }
    private val videoThumbDir by lazy {
        File(appContext.cacheDir, "video_thumbs_v2").apply { if (!exists()) mkdirs() }
    }

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val data = chain.request.data
        if (data is CloudMediaThumbModel) {
            if (data.imageUrl.startsWith("b2://")) {
                return chain.proceed(
                    chain.request.newBuilder()
                        .memoryCacheKey("cloud_${data.ownerSubId}_${data.mediaItemId}_${chain.size}")
                        .diskCacheKey("cloud_b2_${data.ownerSubId}_${data.mediaItemId}_${chain.size}")
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .build()
                )
            }
            val token = CloudMediaAuthRegistry.resolveToken(data.ownerSubId)
            val isRemoteCloud = !data.imageUrl.startsWith("content://") && !data.imageUrl.startsWith("file://")
            val builder = chain.request.newBuilder()
                .data(data.imageUrl)
                .memoryCacheKey("cloud_${data.ownerSubId}_${data.mediaItemId}_${chain.size}")
            if (isRemoteCloud) {
                builder.diskCachePolicy(CachePolicy.DISABLED)
                    .memoryCachePolicy(CachePolicy.ENABLED)
            } else {
                builder.diskCacheKey("cloud_${data.ownerSubId}_${data.mediaItemId}_${chain.size}")
            }
            if (!token.isNullOrBlank() && isRemoteCloud) {
                builder.addHeader("Authorization", "Bearer $token")
            }
            return chain.proceed(builder.build())
        }
        if (data is MediaVideoThumbModel) {
            val resolvedVideoThumb = withContext(Dispatchers.IO) {
                val outFile = File(videoThumbDir, "${data.id}.webp")
                if (outFile.exists() && outFile.length() > 128L) {
                    return@withContext outFile
                }
                val bitmap: Bitmap? = decodeNonBlackVideoFrame(appContext, data)
                if (bitmap != null) {
                    try {
                        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            Bitmap.CompressFormat.WEBP_LOSSY
                        } else {
                            @Suppress("DEPRECATION")
                            Bitmap.CompressFormat.WEBP
                        }
                        FileOutputStream(outFile).use { fos ->
                            bitmap.compress(format, 84, fos)
                        }
                        outFile
                    } catch (_: Exception) {
                        data.filePath.takeIf { it.isNotBlank() && File(it).exists() }?.let { File(it) } ?: data.uri
                    } finally {
                        if (!bitmap.isRecycled) {
                            bitmap.recycle()
                        }
                    }
                } else {
                    data.filePath.takeIf { it.isNotBlank() && File(it).exists() }?.let { File(it) } ?: data.uri
                }
            }
            if (resolvedVideoThumb is File && resolvedVideoThumb.parentFile == videoThumbDir) {
                return chain.proceed(
                    chain.request.newBuilder()
                        .data(resolvedVideoThumb)
                        .memoryCacheKey("vid_thumb_v2_${data.id}")
                        .diskCacheKey("vid_thumb_v2_${data.id}")
                        .build()
                )
            }
            val firstAttempt = chain.proceed(
                chain.request.newBuilder()
                    .data(resolvedVideoThumb)
                    .videoFrameMillis(1000L)
                    .memoryCacheKey("vid_thumb_v2_${data.id}")
                    .diskCacheKey("vid_thumb_v2_${data.id}")
                    .build()
            )
            if (firstAttempt !is ErrorResult) return firstAttempt
            return chain.proceed(
                chain.request.newBuilder()
                    .data(resolvedVideoThumb)
                    .videoFrameMillis(0L)
                    .memoryCacheKey("vid_thumb_v2_${data.id}")
                    .diskCacheKey("vid_thumb_v2_${data.id}")
                    .build()
            )
        }
        if (data !is PersistentThumbModel) {
            return chain.proceed(chain.request)
        }

        val resolvedModel: Any = withContext(Dispatchers.IO) {
            val expectedFile = if (!data.isHidden && !data.thumbnailPath.isNullOrBlank()) {
                File(data.thumbnailPath)
            } else {
                thumbManager.getThumbnailFile(data.id, data.isHidden)
            }
            if (expectedFile.exists() && expectedFile.length() > 0L) {
                return@withContext expectedFile
            }

            val generatedPath = try {
                thumbManager.ensureThumbnail(
                    id = data.id,
                    uri = data.uri,
                    filePath = data.filePath,
                    isHidden = data.isHidden,
                    vaultFilePath = data.vaultFilePath
                )
            } catch (e: Exception) {
                android.util.Log.w("AppImageLoader", "ensureThumbnail exception for ${data.id}: ${e.message}")
                null
            }

            if (generatedPath != null) {
                File(generatedPath)
            } else {
                android.util.Log.w("AppImageLoader", "Thumbnail fallback to URI for id=${data.id}")
                data.vaultFilePath?.let { File(it) } ?: data.uri
            }
        }

        val updatedRequest = chain.request.newBuilder()
            .data(resolvedModel)
            .build()
        return chain.proceed(updatedRequest)
    }
}

/**
 * Singleton Coil ImageLoader configured for 120fps Jetpack Compose grid scrolling:
 * - Memory Cache: 12% of available app RAM (balanced to prevent LOW_MEMORY kills alongside ML models).
 * - Disk Cache: 250 MB for processed thumbnails.
 * - Hardware bitmaps + RGB_565 config (50% less RAM, 2x decode throughput).
 * - Crossfade disabled to avoid frame/pop-in stutter during fast scrolling.
 */
object AppImageLoader {

    const val MEMORY_CACHE_MAX_PERCENT: Double = 0.12
    const val DISK_CACHE_MAX_BYTES: Long = 250L * 1024L * 1024L
    const val GRID_THUMB_SIZE: Int = 360
    const val VIEWER_PREWARM_WIDTH: Int = 1080
    const val VIEWER_PREWARM_HEIGHT: Int = 1920

    @Volatile
    private var instance: ImageLoader? = null

    fun get(context: Context): ImageLoader {
        return instance ?: synchronized(this) {
            instance ?: buildImageLoader(context.applicationContext).also {
                instance = it
                coil.Coil.setImageLoader(it)
            }
        }
    }

    /**
     * Pre-warms neighbor viewer frames (`settledPage - 1` and `settledPage + 1`) into
     * memory/disk caches off the main thread so horizontal swipes land on decoded bitmaps.
     */
    fun prewarmViewerModels(context: Context, models: List<Any>) {
        if (models.isEmpty()) return
        val appContext = context.applicationContext
        val loader = get(appContext)
        models.forEach { model ->
            val request = coil.request.ImageRequest.Builder(appContext)
                .data(model)
                .size(VIEWER_PREWARM_WIDTH, VIEWER_PREWARM_HEIGHT)
                .allowHardware(true)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .crossfade(false)
                .build()
            loader.enqueue(request)
        }
    }

    private fun buildImageLoader(context: Context): ImageLoader {
        return ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder(context)
                    .maxSizePercent(MEMORY_CACHE_MAX_PERCENT)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(context.cacheDir, "coil_image_cache"))
                    .maxSizeBytes(DISK_CACHE_MAX_BYTES)
                    .build()
            }
            .components {
                add(PersistentThumbnailInterceptor(context))
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
                add(SvgDecoder.Factory())
                add(ExtendedImageDecoderFactory())
                add(VideoFrameDecoder.Factory())
                add(com.example.photo.engine.cloud.B2StreamFetcher.Factory(context))
            }
            .allowRgb565(true)
            .allowHardware(true)
            .crossfade(false)
            .respectCacheHeaders(false)
            .build()
    }
}

private fun decodeNonBlackVideoFrame(appContext: Context, data: MediaVideoThumbModel): Bitmap? {
    val retriever = MediaMetadataRetriever()
    val retrieverBitmap = try {
        val localFile = data.filePath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() && it.canRead() }
        if (localFile != null) {
            retriever.setDataSource(localFile.absolutePath)
        } else {
            retriever.setDataSource(appContext, data.uri)
        }
        val frameAtOneSec = retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        if (frameAtOneSec != null && !isNearBlackBitmap(frameAtOneSec)) {
            frameAtOneSec
        } else {
            frameAtOneSec?.recycle()
            retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        }
    } catch (_: Throwable) {
        null
    } finally {
        runCatching { retriever.release() }
    }
    if (retrieverBitmap != null) return retrieverBitmap

    return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appContext.contentResolver.loadThumbnail(data.uri, Size(360, 360), null)
        } else {
            @Suppress("DEPRECATION")
            ThumbnailUtils.createVideoThumbnail(data.filePath, MediaStore.Images.Thumbnails.MINI_KIND)
        }
    } catch (_: Throwable) {
        null
    }
}

private fun isNearBlackBitmap(bitmap: Bitmap): Boolean {
    val w = bitmap.width
    val h = bitmap.height
    if (w <= 0 || h <= 0) return true
    var brightSamples = 0
    val stepX = (w / 5).coerceAtLeast(1)
    val stepY = (h / 5).coerceAtLeast(1)
    var y = stepY / 2
    while (y < h) {
        var x = stepX / 2
        while (x < w) {
            val px = bitmap.getPixel(x, y)
            val r = (px shr 16) and 0xFF
            val g = (px shr 8) and 0xFF
            val b = px and 0xFF
            if (r > 18 || g > 18 || b > 18) {
                brightSamples += 1
                if (brightSamples >= 2) return false
            }
            x += stepX
        }
        y += stepY
    }
    return true
}
