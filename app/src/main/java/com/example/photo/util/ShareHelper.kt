package com.example.photo.util

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.photo.model.ScreenshotItem
import java.io.File
import java.util.Locale

/**
 * Centralized utility for Android native image sharing.
 *
 * Implements Android Sharesheet best practices:
 * - Single-image sharing: Uses Intent.ACTION_SEND, sets ClipData with image URI,
 *   sets MIME type, and propagates read URI permissions so Android 10+ (API 29+)
 *   ChooserActivity can render the native image preview header.
 * - Multi-image sharing: Uses Intent.ACTION_SEND_MULTIPLE with all image URIs in
 *   EXTRA_STREAM and ClipData, preserving all attachments without generating any
 *   collage, merged image, or single-image preview header.
 */
object ShareHelper {

    @Volatile
    var customShareSheetHandler: ((List<ScreenshotItem>) -> Unit)? = null

    /**
     * Resolves the exact MIME type for an image URI, falling back to file extension and fallback MIME type.
     */
    fun resolveMimeType(context: Context, uri: Uri, filename: String? = null): String {
        try {
            val crType = context.contentResolver.getType(uri)
            if (!crType.isNullOrBlank()) return crType
        } catch (_: Exception) {}

        if (!filename.isNullOrBlank()) {
            val ext = filename.substringAfterLast('.', "").lowercase(Locale.ROOT)
            if (ext.isNotEmpty()) {
                val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                if (!mime.isNullOrBlank()) return mime
            }
        }
        return "image/*"
    }

    /**
     * Resolves the common MIME type for a collection of images.
     * Returns the specific MIME type if all images match (e.g. "image/png"),
     * or fallback wildcard if mixed or undetermined.
     */
    fun resolveCommonMimeType(context: Context, items: List<ScreenshotItem>): String {
        if (items.isEmpty()) return "image/*"
        val types = items.map { resolveMimeType(context, it.uri, it.filename) }.distinct()
        return if (types.size == 1) types.first() else "image/*"
    }

    /**
     * Resolves a shareable URI. If the item is in the isolated hidden vault, generates
     * a secure content URI via FileProvider so other applications can receive it without FileUriExposedException.
     */
    fun getShareableUri(context: Context, item: ScreenshotItem): Uri {
        if (item.isHidden && !item.vaultFilePath.isNullOrBlank()) {
            val file = File(item.vaultFilePath)
            if (file.exists()) {
                try {
                    return FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        file
                    )
                } catch (_: Exception) {}
            }
        }
        return item.uri
    }

    /**
     * Creates an Intent for sharing exactly ONE image with native Android Sharesheet preview support.
     * Sets ClipData and read URI permission flags so Android 10+ ChooserActivity can render the rich preview.
     */
    fun createSingleImageShareIntent(context: Context, item: ScreenshotItem): Intent {
        val shareUri = getShareableUri(context, item)
        val mimeType = resolveMimeType(context, shareUri, item.filename)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, shareUri)
            putExtra(Intent.EXTRA_TITLE, item.filename)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newUri(context.contentResolver, item.filename, shareUri)
        }

        val chooserIntent = Intent.createChooser(shareIntent, null).apply {
            clipData = shareIntent.clipData
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return chooserIntent
    }

    /**
     * Creates an Intent for sharing MULTIPLE images using ACTION_SEND_MULTIPLE.
     * Avoids single-image preview header while properly attaching all selected items.
     */
    fun createMultipleImagesShareIntent(context: Context, items: List<ScreenshotItem>): Intent {
        require(items.isNotEmpty()) { "Cannot share empty list of images" }

        if (items.size == 1) {
            return createSingleImageShareIntent(context, items.first())
        }

        val uris = ArrayList<Uri>(items.map { getShareableUri(context, it) })
        val commonMimeType = resolveCommonMimeType(context, items)

        val shareIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = commonMimeType
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

            // Construct ClipData with all URIs to grant read permissions for all items to the target app
            val clipData = ClipData.newUri(context.contentResolver, "Images", uris.first())
            for (i in 1 until uris.size) {
                clipData.addItem(ClipData.Item(uris[i]))
            }
            this.clipData = clipData
        }

        val chooserIntent = Intent.createChooser(shareIntent, null).apply {
            clipData = shareIntent.clipData
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return chooserIntent
    }

    /**
     * Opens Glimpse's custom Frosted Liquid Glass Share Sheet when foreground UI host is active;
     * safely falls back to the native Android Sharesheet when invoked from background overlays.
     */
    fun shareImages(context: Context, items: List<ScreenshotItem>) {
        if (items.isEmpty()) {
            Toast.makeText(context, "No items selected to share", Toast.LENGTH_SHORT).show()
            return
        }
        val handler = customShareSheetHandler
        if (handler != null) {
            handler.invoke(items)
            return
        }
        launchSystemChooser(context, items)
    }

    /**
     * Opens the native Android Sharesheet directly (used by "More / System Share" fallback).
     */
    fun launchSystemChooser(context: Context, items: List<ScreenshotItem>) {
        if (items.isEmpty()) return
        try {
            val intent = if (items.size == 1) {
                createSingleImageShareIntent(context, items.first())
            } else {
                createMultipleImagesShareIntent(context, items)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "Unable to share: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
        }
    }

    fun launchSystemChooserForPayload(context: Context, payload: PreparedSharePayload) {
        if (payload.uris.isEmpty()) return
        try {
            val baseIntent = ShareExportEngine.buildTargetedShareIntent(
                context = context,
                payload = payload,
                packageName = null,
                activityName = null
            )
            val chooserTitle = if (payload.uris.size <= 1 && !payload.mimeType.startsWith("video/") && payload.mimeType != "application/zip") {
                "Share Image"
            } else {
                "Share via"
            }
            val chooser = Intent.createChooser(baseIntent, chooserTitle).apply {
                clipData = baseIntent.clipData
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(chooser)
        } catch (e: Exception) {
            Toast.makeText(context, "Unable to share: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
        }
    }
}
