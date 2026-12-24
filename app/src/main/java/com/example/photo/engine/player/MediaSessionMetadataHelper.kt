package com.example.photo.engine.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.content.FileProvider
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min

/**
 * Extracts and caches compact album-art thumbnails and builds rich Media3 [MediaItem]
 * metadata (`title`, `artist`, `artworkData`, `artworkUri`, `MEDIA_TYPE_MUSIC`) so system
 * Quick Settings, Lockscreen `MediaStyle`, OEM media switchers, and `NanoMusicGlanceWidget`
 * display complete track details cleanly.
 */
object MediaSessionMetadataHelper {

    private const val ARTWORK_CACHE_DIR = "nano_media_artwork"
    private const val MAX_ARTWORK_DIM_PX = 256

    @OptIn(UnstableApi::class)
    fun buildRichMediaMetadata(
        title: String,
        artist: String = "Glimpse Media",
        artworkBytes: ByteArray? = null,
        artworkUri: Uri? = null,
        durationMs: Long? = null
    ): MediaMetadata {
        val cleanTitle = NanoPlaybackStateStore.formatTrackTitle(title)
        val cleanArtist = artist.trim().ifBlank { "Glimpse Media" }
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(cleanTitle)
            .setDisplayTitle(cleanTitle)
            .setArtist(cleanArtist)
            .setAlbumTitle("Glimpse Player")
            .setIsPlayable(true)
            .setIsBrowsable(false)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)

        if (artworkBytes != null && artworkBytes.isNotEmpty()) {
            metadataBuilder.setArtworkData(artworkBytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
        }
        if (artworkUri != null) {
            metadataBuilder.setArtworkUri(artworkUri)
        }
        if (durationMs != null && durationMs > 0L) {
            metadataBuilder.setDurationMs(durationMs)
        }
        return metadataBuilder.build()
    }

    @OptIn(UnstableApi::class)
    fun buildRichMediaItem(
        uri: Uri,
        title: String,
        artist: String = "Glimpse Media",
        artworkBytes: ByteArray? = null,
        artworkUri: Uri? = null,
        durationMs: Long? = null
    ): MediaItem {
        val metadata = buildRichMediaMetadata(
            title = title,
            artist = artist,
            artworkBytes = artworkBytes,
            artworkUri = artworkUri,
            durationMs = durationMs
        )
        return MediaItem.Builder()
            .setUri(uri)
            .setMediaId(uri.toString())
            .setMediaMetadata(metadata)
            .build()
    }

    /**
     * Extracts cached or fresh `256x256` square JPEG cover art from embedded audio cover bytes
     * or a video frame at `1s` on background IO threads. Returns `(File?, ByteArray?)`.
     */
    fun extractAndCacheArtwork(
        context: Context,
        mediaUri: Uri
    ): Pair<File?, ByteArray?> {
        val cacheDir = File(context.cacheDir, ARTWORK_CACHE_DIR).apply { mkdirs() }
        val hashKey = Integer.toHexString(mediaUri.toString().hashCode())
        val targetFile = File(cacheDir, "art_$hashKey.jpg")
        if (targetFile.exists() && targetFile.length() > 128L) {
            val cachedBytes = runCatching { targetFile.readBytes() }.getOrNull()
            if (cachedBytes != null && cachedBytes.isNotEmpty()) {
                return targetFile to cachedBytes
            }
        }

        val bitmap = extractRawArtworkBitmap(context, mediaUri) ?: return null to null
        val square = try {
            cropAndScaleSquare(bitmap, MAX_ARTWORK_DIM_PX)
        } catch (t: Throwable) {
            if (!bitmap.isRecycled) bitmap.recycle()
            throw t
        }
        if (square !== bitmap && !bitmap.isRecycled) {
            bitmap.recycle()
        }

        val jpegBytes = try {
            ByteArrayOutputStream().use { out ->
                square.compress(Bitmap.CompressFormat.JPEG, 88, out)
                out.toByteArray()
            }
        } finally {
            if (!square.isRecycled) {
                square.recycle()
            }
        }

        runCatching {
            FileOutputStream(targetFile).use { fos -> fos.write(jpegBytes) }
            trimOldArtworkCache(cacheDir)
        }
        return (targetFile.takeIf { it.exists() }) to jpegBytes
    }

    fun resolveContentArtworkUri(context: Context, artworkFile: File?): Uri? {
        if (artworkFile == null || !artworkFile.exists()) return null
        return runCatching {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                artworkFile
            )
        }.getOrElse { Uri.fromFile(artworkFile) }
    }

    private fun extractRawArtworkBitmap(context: Context, mediaUri: Uri): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, mediaUri)
            val embedded = retriever.embeddedPicture
            if (embedded != null && embedded.isNotEmpty()) {
                BitmapFactory.decodeByteArray(embedded, 0, embedded.size)
            } else {
                retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun cropAndScaleSquare(src: Bitmap, sizePx: Int): Bitmap {
        val side = min(src.width, src.height).coerceAtLeast(1)
        val xOffset = ((src.width - side) / 2).coerceAtLeast(0)
        val yOffset = ((src.height - side) / 2).coerceAtLeast(0)
        val cropped = Bitmap.createBitmap(src, xOffset, yOffset, side, side)
        if (side <= sizePx) return cropped
        val scaled = Bitmap.createScaledBitmap(cropped, sizePx, sizePx, true)
        if (scaled !== cropped) cropped.recycle()
        return scaled
    }

    private fun trimOldArtworkCache(cacheDir: File, maxFiles: Int = 24) {
        val files = cacheDir.listFiles()?.sortedByDescending { it.lastModified() } ?: return
        if (files.size <= maxFiles) return
        files.drop(maxFiles).forEach { runCatching { it.delete() } }
    }
}
