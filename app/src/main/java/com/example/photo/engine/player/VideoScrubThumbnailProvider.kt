package com.example.photo.engine.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.media.ThumbnailUtils
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Adaptive timeline keyframe thumbnail extractor with LruCache + disk WEBP cache (`Dispatchers.IO`)
 * powering 60fps YouTube-style seek bar scrubbing previews across all containers.
 */
class VideoScrubThumbnailProvider(
    context: Context,
    private val videoUri: Uri,
    private val filePath: String = "",
    private val durationMs: Long,
    private val isPortraitVideo: Boolean = false
) {
    private val appContext = context.applicationContext ?: context
    private val memoryCache = LruCache<Long, ImageBitmap>(MAX_MEMORY_FRAMES)
    private val cacheDir: File by lazy {
        val hash = sha256Short("${videoUri}_${durationMs}")
        File(appContext.cacheDir, "video_scrub_thumbs/$hash").apply {
            if (!exists()) mkdirs()
        }
    }

    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    val keyframeTimestampsMs: List<Long> = computeKeyframeTimestampsMs(durationMs)

    private var extractionJob: Job? = null

    fun startExtraction(scope: CoroutineScope) {
        if (extractionJob?.isActive == true || keyframeTimestampsMs.isEmpty()) return
        extractionJob = scope.launch(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            var retrieverReady = false
            try {
                retrieverReady = runCatching {
                    if (filePath.isNotBlank() && File(filePath).exists()) {
                        retriever.setDataSource(filePath)
                    } else {
                        retriever.setDataSource(appContext, videoUri)
                    }
                    true
                }.getOrDefault(false)

                val metaW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                val metaH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                val portrait = isPortraitVideo || (metaH > metaW && metaW > 0)
                val targetW = if (portrait) 90 else 160
                val targetH = if (portrait) 160 else 90

                // Pre-load any already cached thumbnails first for instant warm scrubbing
                val remaining = ArrayList<Long>(keyframeTimestampsMs.size)
                for (ts in keyframeTimestampsMs) {
                    ensureActive()
                    val diskFile = File(cacheDir, "$ts.webp")
                    if (diskFile.exists() && diskFile.length() > 0L) {
                        BitmapFactory.decodeFile(diskFile.absolutePath)?.let { bmp ->
                            memoryCache.put(ts, bmp.asImageBitmap())
                            _revision.value++
                            continue
                        }
                    }
                    remaining.add(ts)
                }

                // Extract missing frames cleanly off the main thread
                for (ts in remaining) {
                    ensureActive()
                    val bmp = extractScaledFrame(retriever, retrieverReady, ts, targetW, targetH)
                        ?: continue
                    try {
                        memoryCache.put(ts, bmp.asImageBitmap())
                        saveToDiskCache(ts, bmp)
                        _revision.value++
                    } catch (_: Exception) {
                        if (!bmp.isRecycled) bmp.recycle()
                    }
                }
            } finally {
                runCatching { retriever.release() }
            }
        }
    }

    fun getNearestThumbnail(positionMs: Long): ImageBitmap? {
        if (keyframeTimestampsMs.isEmpty()) return null
        val nearestTs = nearestKeyframeTimestampMs(keyframeTimestampsMs, positionMs) ?: return null
        memoryCache.get(nearestTs)?.let { return it }

        // Fallback to closest already-cached neighbor so scrubbing never flickers blank while distant frames load
        var bestDist = Long.MAX_VALUE
        var bestBmp: ImageBitmap? = null
        val snapshot = memoryCache.snapshot()
        for ((ts, bmp) in snapshot) {
            val dist = kotlin.math.abs(ts - positionMs)
            if (dist < bestDist) {
                bestDist = dist
                bestBmp = bmp
            }
        }
        return bestBmp
    }

    fun getNearestKeyframeIndex(positionMs: Long): Int {
        if (keyframeTimestampsMs.isEmpty()) return -1
        val nearestTs = nearestKeyframeTimestampMs(keyframeTimestampsMs, positionMs) ?: return -1
        return keyframeTimestampsMs.indexOf(nearestTs)
    }

    fun cancel() {
        extractionJob?.cancel()
        extractionJob = null
    }

    private fun extractScaledFrame(
        retriever: MediaMetadataRetriever,
        retrieverReady: Boolean,
        tsMs: Long,
        targetW: Int,
        targetH: Int
    ): Bitmap? {
        if (retrieverReady) {
            val timeUs = tsMs.coerceAtLeast(0L) * 1000L
            val scaled = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                runCatching {
                    retriever.getScaledFrameAtTime(
                        timeUs,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        targetW,
                        targetH
                    )
                }.getOrNull()
            } else {
                null
            }
            if (scaled != null) return scaled

            val full = runCatching {
                retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }.getOrNull()
            if (full != null) {
                return Bitmap.createScaledBitmap(full, targetW, targetH, true).also {
                    if (it !== full) full.recycle()
                }
            }
        }

        // Secondary fallback via ThumbnailUtils for non-standard container headers when filePath is readable
        if (filePath.isNotBlank() && File(filePath).exists()) {
            @Suppress("DEPRECATION")
            val thumb = runCatching {
                ThumbnailUtils.createVideoThumbnail(filePath, android.provider.MediaStore.Video.Thumbnails.MICRO_KIND)
            }.getOrNull()
            if (thumb != null) {
                return Bitmap.createScaledBitmap(thumb, targetW, targetH, true).also {
                    if (it !== thumb) thumb.recycle()
                }
            }
        }
        return null
    }

    private fun saveToDiskCache(tsMs: Long, bitmap: Bitmap) {
        val outFile = File(cacheDir, "$tsMs.webp")
        val tmpFile = File(cacheDir, "$tsMs.tmp")
        val fmt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
        FileOutputStream(tmpFile).use { fos ->
            bitmap.compress(fmt, 72, fos)
        }
        tmpFile.renameTo(outFile)
    }

    companion object {
        private const val MAX_MEMORY_FRAMES = 100

        /**
         * Adaptive keyframe spacing:
         * - `< 2 min`: 1 frame every 2s (max 60)
         * - `2..15 min`: 1 frame every 5s (max 90)
         * - `> 15 min`: 60 evenly spaced keyframes
         */
        fun computeKeyframeTimestampsMs(durationMs: Long): List<Long> {
            if (durationMs <= 0L) return emptyList()
            val maxSafeEnd = (durationMs - 100L).coerceAtLeast(0L)
            return when {
                durationMs < 120_000L -> {
                    val step = 2_000L
                    val list = mutableListOf<Long>()
                    var t = 0L
                    while (t <= maxSafeEnd && list.size < 60) {
                        list.add(t)
                        t += step
                    }
                    if (list.isEmpty()) list.add(0L)
                    list
                }
                durationMs <= 900_000L -> {
                    val step = 5_000L
                    val list = mutableListOf<Long>()
                    var t = 0L
                    while (t <= maxSafeEnd && list.size < 90) {
                        list.add(t)
                        t += step
                    }
                    if (list.isEmpty()) list.add(0L)
                    list
                }
                else -> {
                    val count = 60
                    List(count) { idx ->
                        ((idx.toDouble() / (count - 1).toDouble()) * maxSafeEnd.toDouble()).roundToLong()
                    }
                }
            }
        }

        fun nearestKeyframeTimestampMs(timestamps: List<Long>, positionMs: Long): Long? {
            if (timestamps.isEmpty()) return null
            val idx = timestamps.binarySearch(positionMs)
            if (idx >= 0) return timestamps[idx]
            val insertion = -idx - 1
            return when {
                insertion <= 0 -> timestamps.first()
                insertion >= timestamps.size -> timestamps.last()
                else -> {
                    val left = timestamps[insertion - 1]
                    val right = timestamps[insertion]
                    if (positionMs - left <= right - positionMs) left else right
                }
            }
        }

        fun clampPreviewCardOffsetX(
            rawThumbCenterX: Float,
            cardWidthPx: Float,
            containerWidthPx: Float,
            edgeMarginPx: Float
        ): Float {
            val maxOffset = (containerWidthPx - cardWidthPx - edgeMarginPx).coerceAtLeast(edgeMarginPx)
            return (rawThumbCenterX - cardWidthPx / 2f).coerceIn(edgeMarginPx, maxOffset)
        }

        private fun sha256Short(input: String): String {
            return try {
                val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
                digest.take(12).joinToString("") { "%02x".format(it) }
            } catch (_: Exception) {
                input.hashCode().toString()
            }
        }
    }
}
