package com.example.photo.engine.capture

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

data class GhostClipboardResult(
    val cacheFile: File,
    val contentUri: Uri,
    val width: Int,
    val height: Int
)

/**
 * Zero-Clutter Ghost Clipboard Screenshot Engine.
 * Writes captured bitmaps ONLY to private cache (`cacheDir/ghost_clipboard`) and places a
 * FileProvider `content://` URI on system Clipboard without inserting anything into MediaStore/Gallery
 * unless the user explicitly invokes `saveToGalleryNow(...)`.
 */
object GhostClipboardCaptureEngine {

    private const val CACHE_SUBDIR = "ghost_clipboard"
    private const val MAX_CACHE_AGE_MS = 60L * 60L * 1000L

    fun buildGhostCacheFilename(nowMs: Long = System.currentTimeMillis()): String =
        "glimpse_ghost_$nowMs.png"

    fun copyBitmapToClipboardOnly(
        context: Context,
        bitmap: Bitmap,
        nowMs: Long = System.currentTimeMillis()
    ): GhostClipboardResult? {
        val dir = File(context.cacheDir, CACHE_SUBDIR).apply { mkdirs() }
        pruneExpiredGhostFiles(dir, nowMs)

        val outFile = File(dir, buildGhostCacheFilename(nowMs))
        val saved = runCatching {
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
            }
        }.isSuccess
        if (!saved || !outFile.exists()) return null

        val contentUri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        }.getOrNull() ?: return null

        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newUri(context.contentResolver, "Glimpse Ghost Screenshot", contentUri))

        return GhostClipboardResult(
            cacheFile = outFile,
            contentUri = contentUri,
            width = bitmap.width,
            height = bitmap.height
        )
    }

    fun buildShareIntent(context: Context, contentUri: Uri): Intent {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, contentUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, "Share Ghost Capture")
    }

    fun saveToGalleryNow(
        context: Context,
        sourceFile: File,
        nowMs: Long = System.currentTimeMillis()
    ): Uri? {
        if (!sourceFile.exists()) return null
        val displayName = "Glimpse_Clip_$nowMs.png"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Screenshots")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val insertedUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return try {
            resolver.openOutputStream(insertedUri)?.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(insertedUri, values, null, null)
            }
            insertedUri
        } catch (_: Exception) {
            runCatching { resolver.delete(insertedUri, null, null) }
            null
        }
    }

    fun captureCurrentActivityWindow(
        activity: Activity,
        onCaptured: (Bitmap?) -> Unit
    ) {
        val window = activity.window ?: return onCaptured(null)
        val decor = window.decorView
        if (decor.width <= 0 || decor.height <= 0) return onCaptured(null)
        val bitmap = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            android.view.PixelCopy.request(
                window,
                bitmap,
                { copyResult ->
                    if (copyResult == android.view.PixelCopy.SUCCESS) {
                        onCaptured(bitmap)
                    } else {
                        bitmap.recycle()
                        onCaptured(null)
                    }
                },
                android.os.Handler(android.os.Looper.getMainLooper())
            )
        } else {
            onCaptured(null)
        }
    }

    internal fun pruneExpiredGhostFiles(dir: File, nowMs: Long, maxAgeMs: Long = MAX_CACHE_AGE_MS): Int {
        var deleted = 0
        dir.listFiles()?.forEach { file ->
            if (file.isFile && (nowMs - file.lastModified()) > maxAgeMs) {
                if (file.delete()) deleted++
            }
        }
        return deleted
    }
}
