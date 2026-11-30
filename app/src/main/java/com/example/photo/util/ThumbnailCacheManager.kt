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

/**
 * High-performance thumbnail cache manager providing:
 * 1. Dedicated public disk cache: [context.cacheDir]/thumb_cache (pre-generated 360px WebP thumbnails)
 * 2. Dedicated private vault cache: [context.filesDir]/hidden_vault/thumbs (isolated hidden thumbnails)
 * 3. Fast atomic write, downsampled decoding targeting 360px without full-res bitmap allocation.
 * 4. Privacy-safe migration between public and vault cache on hide/unhide.
 */
class ThumbnailCacheManager(private val context: Context) {

    companion object {
        private const val TAG = "ThumbnailCacheManager"
        const val THUMBNAIL_SIZE = 360
        const val QUALITY = 78
        const val PUBLIC_THUMB_DIR = "thumb_cache"
        const val VAULT_THUMB_DIR = "hidden_vault/thumbs"

        @Volatile
        private var instance: ThumbnailCacheManager? = null

        fun getInstance(context: Context): ThumbnailCacheManager =
            instance ?: synchronized(this) {
                instance ?: ThumbnailCacheManager(context.applicationContext).also { instance = it }
            }
    }

    val publicThumbDir: File by lazy {
        File(context.cacheDir, PUBLIC_THUMB_DIR).apply {
            if (!exists()) mkdirs()
        }
    }

    val vaultThumbDir: File by lazy {
        File(context.filesDir, VAULT_THUMB_DIR).apply {
            if (!exists()) mkdirs()
        }
    }

    /**
     * Resolves the deterministic File location for an image thumbnail.
     */
    fun getThumbnailFile(id: Long, isHidden: Boolean): File {
        val parentDir = if (isHidden) vaultThumbDir else publicThumbDir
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
     * Generates a 360px WebP thumbnail with downsampled decoding (inSampleSize)
     * and atomically writes it to disk.
     */
    suspend fun getOrCreateThumbnail(
        id: Long,
        uri: Uri?,
        filePath: String?,
        isHidden: Boolean,
        vaultFilePath: String? = null
    ): File? = withContext(Dispatchers.IO) {
        val targetFile = getThumbnailFile(id, isHidden)
        if (targetFile.exists() && targetFile.length() > 0L) {
            return@withContext targetFile
        }

        try {
            val bitmap = decodeDownsampledBitmap(
                uri = uri,
                filePath = filePath,
                vaultFilePath = vaultFilePath,
                targetSize = THUMBNAIL_SIZE
            ) ?: return@withContext null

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
                    out.flush()
                }
            } finally {
                bitmap.recycle()
            }

            if (writeOk && tempFile.exists() && tempFile.length() > 0L) {
                if (targetFile.exists()) targetFile.delete()
                val renamed = tempFile.renameTo(targetFile)
                if (renamed) {
                    return@withContext targetFile
                } else {
                    // Fallback: copy bytes if atomic rename fails across filesystem boundaries
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                    return@withContext targetFile
                }
            } else {
                tempFile.delete()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to create thumbnail for image $id: ${e.message}")
        }
        null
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

            fun openStream(): java.io.InputStream? {
                return when {
                    !vaultFilePath.isNullOrBlank() -> {
                        val f = File(vaultFilePath)
                        if (f.exists() && f.canRead()) FileInputStream(f) else null
                    }
                    !filePath.isNullOrBlank() -> {
                        val f = File(filePath)
                        if (f.exists() && f.canRead()) FileInputStream(f) else null
                    }
                    uri != null -> {
                        try {
                            context.contentResolver.openInputStream(uri)
                        } catch (_: Exception) { null }
                    }
                    else -> null
                }
            }

            openStream()?.use { stream ->
                BitmapFactory.decodeStream(stream, null, options)
            } ?: return null

            val origWidth = options.outWidth
            val origHeight = options.outHeight
            if (origWidth <= 0 || origHeight <= 0) return null

            // Calculate inSampleSize
            var inSampleSize = 1
            if (origWidth > targetSize || origHeight > targetSize) {
                val halfWidth = origWidth / 2
                val halfHeight = origHeight / 2
                while ((halfWidth / inSampleSize) >= targetSize && (halfHeight / inSampleSize) >= targetSize) {
                    inSampleSize *= 2
                }
            }

            // Decode actual downsampled bitmap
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
     * Deletes thumbnails from both public and vault cache.
     */
    fun onImagesDeleted(ids: Set<Long>) {
        if (ids.isEmpty()) return
        for (id in ids) {
            try {
                File(publicThumbDir, "$id.webp").delete()
            } catch (_: Exception) {}
            try {
                File(vaultThumbDir, "$id.webp").delete()
            } catch (_: Exception) {}
        }
    }

    /**
     * Calculates the total size of cached thumbnails on disk.
     */
    fun getDiskCacheSizeBytes(): Long {
        var size = 0L
        publicThumbDir.listFiles()?.forEach { size += it.length() }
        vaultThumbDir.listFiles()?.forEach { size += it.length() }
        return size
    }

    /**
     * Clears all public thumbnails (does NOT clear vault thumbnails).
     */
    fun clearPublicCache() {
        publicThumbDir.listFiles()?.forEach { it.delete() }
    }
}
