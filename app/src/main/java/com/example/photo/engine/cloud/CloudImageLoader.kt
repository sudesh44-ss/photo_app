package com.example.photo.engine.cloud

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import coil.ImageLoader
import coil.disk.DiskCache
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.fetch.SourceResult
import coil.decode.DataSource
import coil.decode.ImageSource
import coil.intercept.Interceptor
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageResult
import coil.request.Options
import com.example.photo.engine.db.dao.CloudMediaEntity
import com.example.photo.util.CloudMediaThumbModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.Buffer
import okio.buffer
import okio.source
import java.io.ByteArrayInputStream
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Bridge registered by [B2StreamRepository] / [B2VaultManager] so [CloudImageLoader]
 * streams encrypted or private B2 objects with AWS SigV4 auth and 1 GB/day bandwidth tracking.
 */
object CloudB2RuntimeBridge {
    @Volatile
    var b2StreamFetcher: (suspend (ownerBucketId: String, objectKey: String, isGridThumb: Boolean) -> ByteArray?)? = null

    @Volatile
    var b2BandwidthSaverActiveProvider: (() -> Boolean)? = null

    fun isBandwidthSaverActive(): Boolean =
        b2BandwidthSaverActiveProvider?.invoke() == true
}

/**
 * Dedicated Zero-Bloat Stream-Only Coil [ImageLoader] for Cloud Media:
 * - Stores ONLY compressed thumbnails / viewer stream chunks inside an isolated 250 MB LRU disk cache
 *   (`cacheDir/cloud_thumb_cache`) — NEVER writes files into `DCIM/`, `Pictures/`, or public MediaStore.
 * - Automatically attaches OAuth Bearer headers for Google URLs, decrypts encrypted B2 objects via
 *   [CloudB2RuntimeBridge], and triggers size-targeted Google/B2 URL parameters (`=w400-h400` vs `=w2048`/`=dv`).
 */
object CloudImageLoader {

    const val CLOUD_DISK_CACHE_DIR = "cloud_thumb_cache"
    const val CLOUD_DISK_CACHE_MAX_BYTES: Long = 250L * 1024L * 1024L
    const val BASE_URL_REFRESH_THRESHOLD_MS: Long = 55L * 60L * 1000L
    const val GRID_STREAM_SIZE_PX: Int = 400
    const val VIEWER_STREAM_SIZE_PX: Int = 2048

    @Volatile
    private var instance: ImageLoader? = null

    fun get(context: Context): ImageLoader {
        return instance ?: synchronized(this) {
            instance ?: buildCloudImageLoader(context.applicationContext).also { instance = it }
        }
    }

    fun isBaseUrlStale(baseUrlFetchedAt: Long, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (baseUrlFetchedAt <= 0L) return true
        return (nowMs - baseUrlFetchedAt) > BASE_URL_REFRESH_THRESHOLD_MS
    }

    fun buildStreamGridUrl(item: CloudMediaEntity): String =
        item.thumbnailUrl(sizePx = GRID_STREAM_SIZE_PX)

    fun buildStreamViewerUrl(item: CloudMediaEntity): String =
        item.viewerStreamUrl(maxSizePx = VIEWER_STREAM_SIZE_PX)

    @OptIn(coil.annotation.ExperimentalCoilApi::class)
    fun clearCloudThumbCache(context: Context) {
        runCatching {
            instance?.diskCache?.clear()
            instance?.memoryCache?.clear()
            File(context.applicationContext.cacheDir, CLOUD_DISK_CACHE_DIR).deleteRecursively()
        }
    }

    fun getCloudThumbCacheSizeBytes(context: Context): Long {
        val dir = File(context.applicationContext.cacheDir, CLOUD_DISK_CACHE_DIR)
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private fun buildCloudImageLoader(context: Context): ImageLoader {
        val cacheDir = File(context.cacheDir, CLOUD_DISK_CACHE_DIR).apply { if (!exists()) mkdirs() }
        val httpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val req = chain.request()
                val subId = req.tag(String::class.java)
                val finalReq = if (!subId.isNullOrBlank() && req.header("Authorization") == null) {
                    val token = CloudMediaAuthRegistry.resolveToken(subId)
                    if (!token.isNullOrBlank()) {
                        req.newBuilder().header("Authorization", "Bearer $token").build()
                    } else {
                        req
                    }
                } else {
                    req
                }
                chain.proceed(finalReq)
            }
            .build()

        return ImageLoader.Builder(context)
            .okHttpClient(httpClient)
            .memoryCache {
                MemoryCache.Builder(context)
                    .maxSizePercent(0.18)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir)
                    .maxSizeBytes(CLOUD_DISK_CACHE_MAX_BYTES)
                    .build()
            }
            .components {
                add(CloudStreamModelInterceptor())
                add(B2StreamFetcher.Factory(context))
            }
            .bitmapConfig(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) Bitmap.Config.ARGB_8888 else Bitmap.Config.RGB_565)
            .allowHardware(true)
            .crossfade(false)
            .respectCacheHeaders(false)
            .build()
    }
}

private class CloudStreamModelInterceptor : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val data = chain.request.data
        if (data !is CloudMediaThumbModel) {
            return chain.proceed(chain.request)
        }
        // B2 private vault stream token (`b2://bucketId/objectKey`)
        if (data.imageUrl.startsWith("b2://")) {
            val builder = chain.request.newBuilder()
                .memoryCacheKey("b2_mem_${data.ownerSubId}_${data.mediaItemId}_${chain.size}")
                .diskCacheKey("b2_disk_${data.ownerSubId}_${data.mediaItemId}_${chain.size}")
                .diskCachePolicy(CachePolicy.ENABLED)
                .memoryCachePolicy(CachePolicy.ENABLED)
            return chain.proceed(builder.build())
        }

        val isLocalVaultFile = data.imageUrl.startsWith("file://") ||
            data.imageUrl.startsWith("content://") ||
            File(data.imageUrl).exists()

        val resolvedUrl = if (!isLocalVaultFile && !data.imageUrl.contains("=w") && !data.imageUrl.contains("=d")) {
            val clean = data.imageUrl.trimEnd('/')
            "$clean=w${CloudImageLoader.GRID_STREAM_SIZE_PX}-h${CloudImageLoader.GRID_STREAM_SIZE_PX}"
        } else {
            data.imageUrl
        }

        val token = if (!isLocalVaultFile) CloudMediaAuthRegistry.resolveToken(data.ownerSubId) else null
        val builder = chain.request.newBuilder()
            .data(resolvedUrl)
            .tag(String::class.java, data.ownerSubId)
            .memoryCacheKey("cloud_mem_${data.ownerSubId}_${data.mediaItemId}_${chain.size}")
            .diskCacheKey("cloud_disk_${data.ownerSubId}_${data.mediaItemId}_${chain.size}")
            .diskCachePolicy(CachePolicy.ENABLED)
            .memoryCachePolicy(CachePolicy.ENABLED)

        if (!token.isNullOrBlank() && !isLocalVaultFile) {
            builder.addHeader("Authorization", "Bearer $token")
        }
        return chain.proceed(builder.build())
    }
}

internal class B2StreamFetcher(
    private val context: Context,
    private val model: CloudMediaThumbModel,
    private val options: Options
) : Fetcher {

    override suspend fun fetch(): FetchResult? = withContext(Dispatchers.IO) {
        val uri = Uri.parse(model.imageUrl)
        val bucketId = uri.host ?: model.ownerSubId
        val objectKey = uri.path?.trimStart('/') ?: return@withContext null
        val isGridThumb = objectKey.startsWith("thumbs/")
        val fetcher = CloudB2RuntimeBridge.b2StreamFetcher ?: return@withContext null
        val bytes = fetcher.invoke(bucketId, objectKey, isGridThumb) ?: return@withContext null
        val source = ByteArrayInputStream(bytes).source().buffer()
        SourceResult(
            source = ImageSource(source = source, context = context),
            mimeType = if (isGridThumb) "image/webp" else "image/jpeg",
            dataSource = DataSource.NETWORK
        )
    }

    class Factory(private val context: Context) : Fetcher.Factory<CloudMediaThumbModel> {
        override fun create(
            data: CloudMediaThumbModel,
            options: Options,
            imageLoader: ImageLoader
        ): Fetcher? {
            if (!data.imageUrl.startsWith("b2://")) return null
            return B2StreamFetcher(context, data, options)
        }
    }
}
