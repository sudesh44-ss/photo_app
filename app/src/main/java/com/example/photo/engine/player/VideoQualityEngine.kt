package com.example.photo.engine.player

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.VisibleForTesting
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import kotlin.coroutines.resume
import kotlin.math.min

/**
 * Resolution and playback quality choices exposed in Glimpse's YouTube-style Quality Sheet.
 * Supports both Adaptive Stream Track Selection (HLS/DASH) and On-Demand Media3 Transformer
 * hardware proxy caching for heavy local 4K/60fps/high-bitrate videos.
 */
enum class WatchQualityChoice(
    val label: String,
    val shortLabel: String,
    val subtitle: String,
    val targetHeight: Int?,
    val maxBitrateBps: Int?,
    val linkedOption: VideoQualityOption
) {
    AUTO(
        label = "Auto",
        shortLabel = "Auto",
        subtitle = "Recommended • adapts cleanly to stream & hardware",
        targetHeight = null,
        maxBitrateBps = null,
        linkedOption = VideoQualityOption.AUTO
    ),
    ORIGINAL(
        label = "Original",
        shortLabel = "Original",
        subtitle = "Play original source file unaltered",
        targetHeight = null,
        maxBitrateBps = null,
        linkedOption = VideoQualityOption.AUTO
    ),
    UHD_4K(
        label = "2160p 4K",
        shortLabel = "4K",
        subtitle = "Ultra HD clarity",
        targetHeight = 2160,
        maxBitrateBps = 35_000_000,
        linkedOption = VideoQualityOption.UHD_4K
    ),
    QHD_2K(
        label = "1440p 2K",
        shortLabel = "1440p",
        subtitle = "Quad HD crisp playback",
        targetHeight = 1440,
        maxBitrateBps = 16_000_000,
        linkedOption = VideoQualityOption.QHD_2K
    ),
    FHD_1080(
        label = "1080p Full HD",
        shortLabel = "1080p",
        subtitle = "High definition balanced playback",
        targetHeight = 1080,
        maxBitrateBps = 8_500_000,
        linkedOption = VideoQualityOption.FHD_1080
    ),
    HD_720(
        label = "720p HD",
        shortLabel = "720p",
        subtitle = "Smooth zero-lag playback",
        targetHeight = 720,
        maxBitrateBps = 4_500_000,
        linkedOption = VideoQualityOption.HD_720
    ),
    SD_480(
        label = "480p SD",
        shortLabel = "480p",
        subtitle = "Fast load & battery saver",
        targetHeight = 480,
        maxBitrateBps = 2_000_000,
        linkedOption = VideoQualityOption.SD_480
    ),
    SD_360(
        label = "360p",
        shortLabel = "360p",
        subtitle = "Lightweight compact playback",
        targetHeight = 360,
        maxBitrateBps = 1_000_000,
        linkedOption = VideoQualityOption.SD_360
    ),
    LD_240(
        label = "240p",
        shortLabel = "240p",
        subtitle = "Low data / ultra-fast seek",
        targetHeight = 240,
        maxBitrateBps = 550_000,
        linkedOption = VideoQualityOption.LD_240
    ),
    LD_144(
        label = "144p",
        shortLabel = "144p",
        subtitle = "Minimal bandwidth preview",
        targetHeight = 144,
        maxBitrateBps = 280_000,
        linkedOption = VideoQualityOption.LD_144
    )
}

enum class QualityDeliveryMode {
    NATIVE_STREAM,
    SOURCE_FILE,
    CACHED_PROXY,
    ON_DEMAND_PROXY
}

data class WatchQualityEntry(
    val choice: WatchQualityChoice,
    val deliveryMode: QualityDeliveryMode,
    val badgeText: String
)

object VideoQualityEngine {

    private const val TAG = "VideoQualityEngine"
    const val PROXY_CACHE_FOLDER = "video_proxies"
    const val DEFAULT_PROXY_CACHE_MAX_BYTES = 500L * 1024L * 1024L // 500 MB LRU cap
    private const val MIN_VALID_PROXY_BYTES = 8L * 1024L
    private const val RESOLUTION_MATCH_TOLERANCE_PX = 40

    fun proxyCacheDir(context: Context): File {
        return File(context.cacheDir, PROXY_CACHE_FOLDER).apply { mkdirs() }
    }

    /**
     * Never upscales low-resolution sources: filters out resolution tiers above the video's
     * native short edge (e.g. a 720p clip will never show 1080p/1440p/4K).
     */
    fun availableChoicesForVideo(
        nativeWidthPx: Int,
        nativeHeightPx: Int,
        availableTrackShortEdges: List<Int> = emptyList(),
        isAdaptiveStream: Boolean = false
    ): List<WatchQualityChoice> {
        val nativeShortEdge = when {
            nativeWidthPx > 0 && nativeHeightPx > 0 -> min(nativeWidthPx, nativeHeightPx)
            availableTrackShortEdges.isNotEmpty() -> availableTrackShortEdges.maxOrNull() ?: 0
            else -> 0
        }
        val effectiveAdaptiveCeiling = if (isAdaptiveStream && availableTrackShortEdges.isNotEmpty()) {
            availableTrackShortEdges.maxOrNull() ?: nativeShortEdge
        } else {
            nativeShortEdge
        }

        return WatchQualityChoice.entries.filter { choice ->
            val targetH = choice.targetHeight ?: return@filter true // Always keep AUTO & ORIGINAL
            if (isAdaptiveStream && availableTrackShortEdges.isNotEmpty()) {
                VideoQualityController.isOptionAvailable(
                    choice.linkedOption,
                    effectiveAdaptiveCeiling,
                    availableTrackShortEdges
                ) &&
                    (effectiveAdaptiveCeiling <= 0 || targetH <= effectiveAdaptiveCeiling + RESOLUTION_MATCH_TOLERANCE_PX)
            } else {
                // Local videos: allow Original plus downscale tiers strictly <= native short edge
                nativeShortEdge <= 0 || targetH <= nativeShortEdge + RESOLUTION_MATCH_TOLERANCE_PX
            }
        }
    }

    fun buildQualityEntries(
        choices: List<WatchQualityChoice>,
        isAdaptiveStream: Boolean,
        mediaSignature: String,
        proxyCacheDirectory: File
    ): List<WatchQualityEntry> {
        return choices.map { choice ->
            val targetH = choice.targetHeight
            val mode = when {
                choice == WatchQualityChoice.AUTO ->
                    if (isAdaptiveStream) QualityDeliveryMode.NATIVE_STREAM else QualityDeliveryMode.SOURCE_FILE
                choice == WatchQualityChoice.ORIGINAL -> QualityDeliveryMode.SOURCE_FILE
                isAdaptiveStream -> QualityDeliveryMode.NATIVE_STREAM
                targetH != null && peekCachedProxyFile(proxyCacheDirectory, mediaSignature, targetH) != null ->
                    QualityDeliveryMode.CACHED_PROXY
                else -> QualityDeliveryMode.ON_DEMAND_PROXY
            }
            val badge = when (mode) {
                QualityDeliveryMode.NATIVE_STREAM -> "Native Stream"
                QualityDeliveryMode.SOURCE_FILE -> if (choice == WatchQualityChoice.ORIGINAL) "Lossless Source" else "Native Source"
                QualityDeliveryMode.CACHED_PROXY -> "Cached Ready"
                QualityDeliveryMode.ON_DEMAND_PROXY -> "Fast HW Proxy"
            }
            WatchQualityEntry(choice = choice, deliveryMode = mode, badgeText = badge)
        }
    }

    fun isMultiRenditionAdaptiveStream(player: ExoPlayer?, mediaUri: Uri?): Boolean {
        val trackEdges = player?.currentTracks?.let {
            VideoQualityController.extractVideoTrackShortEdges(it)
        }.orEmpty()
        if (trackEdges.distinct().size > 1) return true
        val uriText = mediaUri?.toString().orEmpty().lowercase()
        val isAdaptiveExtension = uriText.contains(".m3u8") || uriText.contains(".mpd")
        val isHttp = uriText.startsWith("http://") || uriText.startsWith("https://")
        return isAdaptiveExtension || (isHttp && trackEdges.isNotEmpty())
    }

    @UnstableApi
    fun applyAdaptiveTrackQuality(
        player: ExoPlayer,
        choice: WatchQualityChoice,
        trackSelector: androidx.media3.exoplayer.trackselection.DefaultTrackSelector? = null
    ) {
        val fmt = player.videoFormat
        VideoQualityController.applyQualityToPlayer(
            player = player,
            trackSelector = trackSelector,
            option = choice.linkedOption,
            nativeWidth = fmt?.width ?: 0,
            nativeHeight = fmt?.height ?: 0,
            currentTracks = player.currentTracks
        )
    }

    fun buildMediaSignature(
        mediaId: Long,
        sourceUri: Uri,
        fileSizeBytes: Long,
        dateModifiedSec: Long
    ): String {
        val raw = "${mediaId}_${fileSizeBytes}_${dateModifiedSec}_${sourceUri}"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }

    fun buildProxyFile(proxyDir: File, mediaSignature: String, targetHeight: Int): File {
        val safeSig = mediaSignature.replace(Regex("[^A-Za-z0-9_-]"), "_")
        return File(proxyDir, "${safeSig}_${targetHeight}p.mp4")
    }

    fun peekCachedProxyFile(proxyDir: File, mediaSignature: String, targetHeight: Int): File? {
        val candidate = buildProxyFile(proxyDir, mediaSignature, targetHeight)
        return if (candidate.exists() && candidate.isFile && candidate.length() >= MIN_VALID_PROXY_BYTES) {
            candidate
        } else {
            null
        }
    }

    fun resolveCachedProxyWithTouch(proxyDir: File, mediaSignature: String, targetHeight: Int): File? {
        val hit = peekCachedProxyFile(proxyDir, mediaSignature, targetHeight) ?: return null
        runCatching { hit.setLastModified(System.currentTimeMillis()) }
        return hit
    }

    /**
     * Enforces an LRU disk budget on [proxyDir] so cached playback proxies stay under [maxBytes] (default 500 MB).
     * Returns total bytes reclaimed.
     */
    @VisibleForTesting
    fun pruneProxyCacheToLimit(
        proxyDir: File,
        maxBytes: Long = DEFAULT_PROXY_CACHE_MAX_BYTES,
        protectedFile: File? = null
    ): Long {
        if (!proxyDir.exists() || !proxyDir.isDirectory) return 0L
        val files = proxyDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".mp4", ignoreCase = true) && !it.name.contains(".tmp.") }
            ?: return 0L

        var totalBytes = files.sumOf { it.length() }
        if (totalBytes <= maxBytes) return 0L

        var reclaimed = 0L
        val oldestFirst = files.sortedBy { it.lastModified() }
        for (file in oldestFirst) {
            if (totalBytes <= maxBytes) break
            if (protectedFile != null && file.absolutePath == protectedFile.absolutePath) continue
            val size = file.length()
            if (file.delete()) {
                totalBytes -= size
                reclaimed += size
            }
        }
        return reclaimed
    }

    /**
     * Resolves or creates a smooth hardware-transcoded H.264/AAC proxy file at [targetHeight] using
     * Media3 [Transformer] with [Presentation.createForHeight].
     */
    @UnstableApi
    suspend fun getOrCreateSmoothProxy(
        context: Context,
        sourceUri: Uri,
        mediaSignature: String,
        targetHeight: Int,
        onProgress: (Float) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val cacheDir = proxyCacheDir(context)
        resolveCachedProxyWithTouch(cacheDir, mediaSignature, targetHeight)?.let { cached ->
            onProgress(1f)
            return@withContext Result.success(cached)
        }

        // Clean stale tmp files older than 30 minutes before exporting
        val staleCutoff = System.currentTimeMillis() - 30L * 60L * 1000L
        cacheDir.listFiles()
            ?.filter { it.isFile && it.name.contains(".tmp.") && it.lastModified() < staleCutoff }
            ?.forEach { it.delete() }

        pruneProxyCacheToLimit(cacheDir, DEFAULT_PROXY_CACHE_MAX_BYTES)

        val finalFile = buildProxyFile(cacheDir, mediaSignature, targetHeight)
        val tempFile = File(cacheDir, "${finalFile.nameWithoutExtension}.tmp.${System.currentTimeMillis()}.mp4")

        val exportSuccess = runCatching {
            transcodeProxyWithTransformer(
                context = context,
                sourceUri = sourceUri,
                outFile = tempFile,
                targetHeight = targetHeight,
                onProgress = onProgress
            )
        }.onFailure {
            Log.e(TAG, "Proxy transcode threw exception for height=${targetHeight}p", it)
        }.getOrDefault(false)

        if (!exportSuccess || !tempFile.exists() || tempFile.length() < MIN_VALID_PROXY_BYTES) {
            runCatching { tempFile.delete() }
            return@withContext Result.failure(
                IllegalStateException("Hardware proxy export failed for ${targetHeight}p")
            )
        }

        if (finalFile.exists()) {
            finalFile.delete()
        }
        val moved = tempFile.renameTo(finalFile)
        val resultFile = if (moved && finalFile.exists()) {
            finalFile
        } else {
            tempFile.copyTo(finalFile, overwrite = true)
            tempFile.delete()
            finalFile
        }
        runCatching { resultFile.setLastModified(System.currentTimeMillis()) }
        pruneProxyCacheToLimit(cacheDir, DEFAULT_PROXY_CACHE_MAX_BYTES, protectedFile = resultFile)
        Result.success(resultFile)
    }

    @UnstableApi
    private suspend fun transcodeProxyWithTransformer(
        context: Context,
        sourceUri: Uri,
        outFile: File,
        targetHeight: Int,
        onProgress: (Float) -> Unit
    ): Boolean = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            val videoEffects = listOf(Presentation.createForHeight(targetHeight))
            val edited = EditedMediaItem.Builder(MediaItem.fromUri(sourceUri))
                .setEffects(Effects(emptyList(), videoEffects))
                .build()

            var completed = false
            val mainHandler = Handler(Looper.getMainLooper())
            val transformer = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .setLooper(Looper.getMainLooper())
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        completed = true
                        onProgress(1f)
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        completed = true
                        Log.w(TAG, "Transformer error: ${exportException.errorCodeName}", exportException)
                        if (cont.isActive) cont.resume(false)
                    }
                })
                .build()

            val holder = ProgressHolder()
            val progressRunnable = object : Runnable {
                override fun run() {
                    if (!completed && cont.isActive) {
                        val state = runCatching { transformer.getProgress(holder) }.getOrNull()
                        if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                            onProgress((holder.progress / 100f).coerceIn(0f, 0.99f))
                        }
                        mainHandler.postDelayed(this, 180L)
                    }
                }
            }

            runCatching {
                transformer.start(edited, outFile.absolutePath)
                mainHandler.postDelayed(progressRunnable, 180L)
            }.onFailure {
                completed = true
                if (cont.isActive) cont.resume(false)
            }

            cont.invokeOnCancellation {
                completed = true
                mainHandler.post {
                    mainHandler.removeCallbacks(progressRunnable)
                    runCatching { transformer.cancel() }
                    runCatching { outFile.delete() }
                }
            }
        }
    }
}
