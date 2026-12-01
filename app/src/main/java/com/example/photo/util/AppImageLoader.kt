package com.example.photo.util

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import coil.ImageLoader
import coil.disk.DiskCache
import coil.intercept.Interceptor
import coil.memory.MemoryCache
import coil.request.ImageResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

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
 * Custom Coil Interceptor executing strictly on Dispatchers.IO:
 * - Serves existing persistent_thumbs/{id}.webp instantly when present.
 * - Falls back cleanly to downsampled source decoding while saving the 320px WebP cache
 *   so no thumbnail is ever decoded twice.
 */
private class PersistentThumbnailInterceptor(
    private val appContext: Context
) : Interceptor {

    private val thumbManager by lazy { ThumbnailCacheManager.getInstance(appContext) }

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val data = chain.request.data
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
 * - Memory Cache: 30% of available app RAM.
 * - Disk Cache: 250 MB for processed thumbnails.
 * - Hardware bitmaps + RGB_565 config (50% less RAM, 2x decode throughput).
 * - Crossfade disabled to avoid frame/pop-in stutter during fast scrolling.
 */
object AppImageLoader {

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

    private fun buildImageLoader(context: Context): ImageLoader {
        return ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder(context)
                    .maxSizePercent(0.30)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(context.cacheDir, "coil_image_cache"))
                    .maxSizeBytes(250L * 1024 * 1024)
                    .build()
            }
            .components {
                add(PersistentThumbnailInterceptor(context))
            }
            .bitmapConfig(Bitmap.Config.RGB_565)
            .allowHardware(true)
            .crossfade(false)
            .respectCacheHeaders(false)
            .build()
    }
}
