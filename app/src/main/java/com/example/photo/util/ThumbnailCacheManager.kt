package com.example.photo.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap

/**
 * High-performance persistent thumbnail cache manager providing:
 * 1. Dedicated persistent disk cache: [context.filesDir]/persistent_thumbs (320px WebP thumbnails never evicted by OS)
 * 2. Dedicated private vault cache: [context.filesDir]/hidden_vault/thumbs (isolated hidden thumbnails)
 * 3. Write-once guard keyed by source modification signature (DATE_MODIFIED + SIZE).
 * 4. Privacy-safe migration between persistent and vault cache on hide/unhide,
 *    with cleanup ONLY on permanent deletion.
 */
class ThumbnailCacheManager(private val context: Context) {

    private val inFlightLocks = ConcurrentHashMap<Long, Any>()
    private val openErrorLogCount = java.util.concurrent.atomic.AtomicInteger(0)

    companion object {
        private const val TAG = "ThumbnailCacheManager"
        const val THUMBNAIL_SIZE = 320
        const val QUALITY = 75
        const val PERSISTENT_THUMB_DIR = "persistent_thumbs"
        const val LEGACY_CACHE_THUMB_DIR = "thumb_cache"
        const val VAULT_THUMB_DIR = "hidden_vault/thumbs"

        @Volatile
        private var instance: ThumbnailCacheManager? = null

        fun getInstance(context: Context): ThumbnailCacheManager =
            instance ?: synchronized(this) {
                instance ?: ThumbnailCacheManager(context.applicationContext).also { instance = it }
            }

        internal fun resetForTest() {
            synchronized(this) {
                instance = null
            }
        }

        fun isThumbnailValidForSignature(
            thumbFile: File,
            cachedSourceModified: Long,
            cachedSourceSize: Long,
            currentModified: Long,
            currentSize: Long
        ): Boolean {
            if (!thumbFile.exists() || thumbFile.length() <= 0L) return false
            if (currentModified == 0L && currentSize == 0L) return false
            return cachedSourceModified == currentModified && cachedSourceSize == currentSize
        }
    }

    val persistentThumbsDir: File by lazy {
        File(context.filesDir, PERSISTENT_THUMB_DIR).apply {
            if (!exists()) mkdirs()
        }
    }

    val publicThumbDir: File
        get() = persistentThumbsDir

    val vaultThumbDir: File by lazy {
        File(context.filesDir, VAULT_THUMB_DIR).apply {
            if (!exists()) mkdirs()
        }
    }

    /**
     * Resolves the deterministic File location for an image thumbnail inside persistent storage.
     */
    fun getThumbnailFile(id: Long, isHidden: Boolean): File {
        val parentDir = if (isHidden) vaultThumbDir else persistentThumbsDir
        return File(parentDir, "$id.webp")
    }

    /**
     * Checks if a valid, non-empty thumbnail already exists on disk.
     */
    fun hasThumbnail(id: Long, isHidden: Boolean): Boolean {
        val file = getThumbnailFile(id, isHidden)
        return file.exists() && file.length() > 0L
    }

    /**
     * Write-once thumbnail guard: returns the existing persistent `.webp` path immediately without
     * decoding if the file exists and the source image signature (DATE_MODIFIED + SIZE) matches.
     * Regenerates only when missing or when the underlying file was modified.
     */
    suspend fun ensureThumbnail(
        id: Long,
        uri: Uri?,
        filePath: String?,
        isHidden: Boolean,
        vaultFilePath: String? = null,
        cachedSourceModified: Long = 0L,
        cachedSourceSize: Long = 0L,
        currentModified: Long = 0L,
        currentSize: Long = 0L
    ): String? = withContext(Dispatchers.IO) {
        val thumbFile = getThumbnailFile(id, isHidden)
        if (currentModified == 0L && currentSize == 0L && thumbFile.exists() && thumbFile.length() > 0L) {
            return@withContext thumbFile.absolutePath
        }
        if (isThumbnailValidForSignature(
                thumbFile = thumbFile,
                cachedSourceModified = cachedSourceModified,
                cachedSourceSize = cachedSourceSize,
                currentModified = currentModified,
                currentSize = currentSize
            )
        ) {
            return@withContext thumbFile.absolutePath
        }

        val lock = inFlightLocks.computeIfAbsent(id) { Any() }
        synchronized(lock) {
            if (currentModified == 0L && currentSize == 0L && thumbFile.exists() && thumbFile.length() > 0L) {
                return@synchronized thumbFile.absolutePath
            }
            if (isThumbnailValidForSignature(
                    thumbFile = thumbFile,
                    cachedSourceModified = cachedSourceModified,
                    cachedSourceSize = cachedSourceSize,
                    currentModified = currentModified,
                    currentSize = currentSize
                )
            ) {
                return@synchronized thumbFile.absolutePath
            }

            // If a legacy cacheDir thumbnail exists and signature is untouched, migrate once without decoding
            if (!isHidden && cachedSourceModified == currentModified && cachedSourceSize == currentSize &&
                (currentModified > 0L || currentSize > 0L)
            ) {
                val legacyFile = File(File(context.cacheDir, LEGACY_CACHE_THUMB_DIR), "$id.webp")
                if (legacyFile.exists() && legacyFile.length() > 0L) {
                    try {
                        legacyFile.copyTo(thumbFile, overwrite = true)
                        legacyFile.delete()
                        if (thumbFile.exists() && thumbFile.length() > 0L) {
                            return@synchronized thumbFile.absolutePath
                        }
                    } catch (_: Exception) {}
                }
            }

            generateAndWriteThumbnail(
                targetFile = thumbFile,
                id = id,
                uri = uri,
                filePath = filePath,
                vaultFilePath = vaultFilePath
            )?.absolutePath
        }
    }

    /**
     * Generates a 360px WebP thumbnail with downsampled decoding (inSampleSize)
     * and atomically writes it to disk.
     */
    suspend fun getOrCreateThumbnail(
        id: Long,
        uri: Uri?,
        filePath: String?,
        isHidden: Boolean,
        vaultFilePath: String? = null,
        forceRegenerate: Boolean = false
    ): File? = withContext(Dispatchers.IO) {
        val targetFile = getThumbnailFile(id, isHidden)
        if (!forceRegenerate && targetFile.exists() && targetFile.length() > 0L) {
            return@withContext targetFile
        }
        generateAndWriteThumbnail(
            targetFile = targetFile,
            id = id,
            uri = uri,
            filePath = filePath,
            vaultFilePath = vaultFilePath
        )
    }

    private fun generateAndWriteThumbnail(
        targetFile: File,
        id: Long,
        uri: Uri?,
        filePath: String?,
        vaultFilePath: String?
    ): File? {
        try {
            val bitmap = decodeDownsampledBitmap(
                uri = uri,
                filePath = filePath,
                vaultFilePath = vaultFilePath,
                targetSize = THUMBNAIL_SIZE
            ) ?: return null

            targetFile.parentFile?.mkdirs()
            val tempFile = File(targetFile.parentFile, "${id}_${System.currentTimeMillis()}.tmp")
            val compressFormat = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }

            var writeOk = false
            try {
                FileOutputStream(tempFile).use { out ->
                    writeOk = bitmap.compress(compressFormat, QUALITY, out)
                    if (!writeOk && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        @Suppress("DEPRECATION")
                        writeOk = bitmap.compress(Bitmap.CompressFormat.WEBP, QUALITY, out)
                    }
                    out.flush()
                }
            } finally {
                bitmap.recycle()
            }

            if (writeOk && tempFile.exists() && tempFile.length() > 0L) {
                if (targetFile.exists()) targetFile.delete()
                val renamed = tempFile.renameTo(targetFile)
                if (renamed) {
                    return targetFile
                } else {
                    // Fallback: copy bytes if atomic rename fails across filesystem boundaries
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                    return targetFile
                }
            } else {
                Log.w(TAG, "WebP compress failed (writeOk=$writeOk, len=${tempFile.length()}) for image $id")
                tempFile.delete()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to create thumbnail for image $id: ${e.message}")
        }
        return null
    }

    /**
     * Decodes an image downsampled strictly to ~360px without allocating full-res bitmap into RAM.
     */
    private fun decodeDownsampledBitmap(
        uri: Uri?,
        filePath: String?,
        vaultFilePath: String?,
        targetSize: Int
    ): Bitmap? {
        try {
            // First: determine original bounds
            val options = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }

            var lastOpenError: String? = null
            fun openStream(): java.io.InputStream? {
                if (!vaultFilePath.isNullOrBlank()) {
                    try {
                        val f = File(vaultFilePath)
                        if (f.exists() && f.canRead()) return FileInputStream(f)
                    } catch (e: Exception) {
                        lastOpenError = "vault:${e.javaClass.simpleName}:${e.message}"
                    }
                }
                if (!filePath.isNullOrBlank()) {
                    try {
                        val f = File(filePath)
                        if (f.exists() && f.canRead()) return FileInputStream(f)
                        else lastOpenError = "file(exists=${f.exists()},read=${f.canRead()})"
                    } catch (e: Exception) {
                        lastOpenError = "file:${e.javaClass.simpleName}:${e.message}"
                    }
                }
                if (uri != null) {
                    try {
                        val s = context.contentResolver.openInputStream(uri)
                        if (s != null) return s
                        lastOpenError = "${lastOpenError.orEmpty()}|uri_null"
                    } catch (e: Exception) {
                        lastOpenError = "${lastOpenError.orEmpty()}|uri:${e.javaClass.simpleName}:${e.message}"
                    }
                }
                return null
            }

            val boundsStream = openStream()
            if (boundsStream == null) {
                if (openErrorLogCount.getAndIncrement() < 15) {
                    Log.w(TAG, "decodeDownsampledBitmap openStream null ($lastOpenError): filePath=$filePath uri=$uri")
                }
                return null
            }
            boundsStream.use { stream ->
                BitmapFactory.decodeStream(stream, null, options)
            }

            val origWidth = options.outWidth
            val origHeight = options.outHeight
            if (origWidth <= 0 || origHeight <= 0) {
                Log.w(TAG, "decodeDownsampledBitmap invalid bounds (${origWidth}x${origHeight}) for uri=$uri")
                return null
            }

            // Calculate inSampleSize
            var inSampleSize = 1
            if (origWidth > targetSize || origHeight > targetSize) {
                val halfWidth = origWidth / 2
                val halfHeight = origHeight / 2
                while ((halfWidth / inSampleSize) >= targetSize && (halfHeight / inSampleSize) >= targetSize) {
                    inSampleSize *= 2
                }
            }

            // Decode downsampled ARGB_8888 for lossless input to WebP encoder (Coil loads cached WebP as RGB_565)
            val decodeOptions = BitmapFactory.Options().apply {
                this.inSampleSize = inSampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }

            return openStream()?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Downsampling error: ${e.message}")
            return null
        }
    }

    /**
     * Privacy isolation: Moves cached thumbnails from public cache into private vault cache.
     */
    fun onImagesHidden(ids: Set<Long>) {
        if (ids.isEmpty()) return
        for (id in ids) {
            val publicFile = File(publicThumbDir, "$id.webp")
            val vaultFile = File(vaultThumbDir, "$id.webp")
            if (publicFile.exists()) {
                try {
                    publicFile.copyTo(vaultFile, overwrite = true)
                    publicFile.delete()
                } catch (e: Exception) {
                    Log.w(TAG, "Failed moving thumbnail to vault for image $id: ${e.message}")
                }
            }
        }
    }

    /**
     * Restores thumbnails from private vault cache back to public cache.
     */
    fun onImagesUnhidden(ids: Set<Long>) {
        if (ids.isEmpty()) return
        for (id in ids) {
            val vaultFile = File(vaultThumbDir, "$id.webp")
            val publicFile = File(publicThumbDir, "$id.webp")
            if (vaultFile.exists()) {
                try {
                    vaultFile.copyTo(publicFile, overwrite = true)
                    vaultFile.delete()
                } catch (e: Exception) {
                    Log.w(TAG, "Failed moving thumbnail from vault for image $id: ${e.message}")
                }
            }
        }
    }

    /**
     * Deletes thumbnails from persistent, legacy, and vault caches.
     */
    fun onImagesDeleted(ids: Set<Long>) {
        if (ids.isEmpty()) return
        val legacyDir = File(context.cacheDir, LEGACY_CACHE_THUMB_DIR)
        for (id in ids) {
            try {
                File(persistentThumbsDir, "$id.webp").delete()
            } catch (_: Exception) {}
            try {
                File(vaultThumbDir, "$id.webp").delete()
            } catch (_: Exception) {}
            try {
                File(legacyDir, "$id.webp").delete()
            } catch (_: Exception) {}
        }
    }

    /**
     * Calculates the total size of cached thumbnails on disk.
     */
    fun getDiskCacheSizeBytes(): Long {
        var size = 0L
        persistentThumbsDir.listFiles()?.forEach { size += it.length() }
        vaultThumbDir.listFiles()?.forEach { size += it.length() }
        return size
    }

    /**
     * Clears all public thumbnails (does NOT clear vault thumbnails).
     */
    fun clearPublicCache() {
        persistentThumbsDir.listFiles()?.forEach { it.delete() }
        File(context.cacheDir, LEGACY_CACHE_THUMB_DIR).listFiles()?.forEach { it.delete() }
    }
}
