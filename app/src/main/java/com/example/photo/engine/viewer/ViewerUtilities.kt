package com.example.photo.engine.viewer

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.print.PrintHelper
import com.example.photo.model.ScreenshotItem
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

enum class LensBarcodeKind {
    URL,
    UPI,
    TEXT
}

data class LensDetectedCode(
    val rawValue: String,
    val displayLabel: String,
    val kind: LensBarcodeKind
)

data class GlimpseLensResult(
    val recognizedText: String,
    val codes: List<LensDetectedCode>
)

data class MediaExifDetails(
    val cameraModel: String? = null,
    val dateTakenExif: String? = null,
    val focalLength: String? = null,
    val isoSpeed: String? = null,
    val aperture: String? = null,
    val gpsLocation: String? = null,
    val placeTitle: String? = null,
    val placeSubtitle: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val formattedDegrees: String? = null
)

/**
 * Local-first viewer utilities: Glimpse Lens (offline OCR + QR/Barcode scan),
 * Clipboard image copy, Android "Use as" chooser, Cast settings, Exif details, and PrintHelper.
 */
object ViewerUtilities {

    fun classifyBarcodeValue(rawValue: String): LensBarcodeKind {
        val clean = rawValue.trim().lowercase()
        return when {
            clean.startsWith("http://") || clean.startsWith("https://") -> LensBarcodeKind.URL
            clean.startsWith("upi://") -> LensBarcodeKind.UPI
            else -> LensBarcodeKind.TEXT
        }
    }

    fun buildUseAsChooserIntent(uri: Uri, mimeType: String?): Intent {
        val safeMime = mimeType?.takeIf { it.startsWith("image/") } ?: "image/*"
        val attachIntent = Intent(Intent.ACTION_ATTACH_DATA).apply {
            setDataAndType(uri, safeMime)
            putExtra("mimeType", safeMime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(attachIntent, "Use as").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun resolveShareableUri(context: Context, item: ScreenshotItem): Uri {
        val vaultPath = item.vaultFilePath
        if (!vaultPath.isNullOrBlank()) {
            val f = File(vaultPath)
            if (f.exists()) {
                return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
            }
        }
        if (item.uri.scheme == "file" && item.filePath.isNotBlank()) {
            val f = File(item.filePath)
            if (f.exists()) {
                return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
            }
        }
        return item.uri
    }

    fun copyImageUriToClipboard(context: Context, item: ScreenshotItem): Boolean {
        return try {
            val targetUri = resolveShareableUri(context, item)
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = ClipData.newUri(context.contentResolver, item.filename, targetUri)
            clipboard.setPrimaryClip(clip)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openUseAsChooser(context: Context, item: ScreenshotItem): Boolean {
        return try {
            val uri = resolveShareableUri(context, item)
            val chooser = buildUseAsChooserIntent(uri, item.originalMimeType)
            context.startActivity(chooser)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openSetAsWallpaper(context: Context, item: ScreenshotItem): Boolean {
        val uri = resolveShareableUri(context, item)
        return try {
            val wm = android.app.WallpaperManager.getInstance(context)
            val cropIntent = wm.getCropAndSetWallpaperIntent(uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(cropIntent)
            true
        } catch (_: Exception) {
            openUseAsChooser(context, item)
        }
    }

    fun openSetAsContactPicture(context: Context, item: ScreenshotItem): Boolean {
        return try {
            val uri = resolveShareableUri(context, item)
            val safeMime = item.originalMimeType?.takeIf { it.startsWith("image/") } ?: "image/*"
            val attachIntent = Intent(Intent.ACTION_ATTACH_DATA).apply {
                setDataAndType(uri, safeMime)
                putExtra("mimeType", "vnd.android.cursor.item/contact")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(attachIntent, "Set contact profile picture").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openGoogleLens(context: Context, item: ScreenshotItem): Boolean {
        val uri = resolveShareableUri(context, item)
        return GoogleLensLauncher.launch(context, uri).isLaunched
    }

    fun openCastSettings(context: Context): Boolean {
        return try {
            val intent = Intent(Settings.ACTION_CAST_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            try {
                val fallback = Intent(Settings.ACTION_DISPLAY_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallback)
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    suspend fun printImage(context: Context, item: ScreenshotItem): Boolean {
        val bitmap = withContext(Dispatchers.IO) {
            decodePrintBitmap(context, item)
        } ?: return false
        return try {
            val printHelper = PrintHelper(context).apply {
                scaleMode = PrintHelper.SCALE_MODE_FIT
            }
            printHelper.printBitmap(item.filename.ifBlank { "Glimpse_Image" }, bitmap)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun decodePrintBitmap(context: Context, item: ScreenshotItem): Bitmap? {
        return try {
            val path = item.vaultFilePath?.takeIf { File(it).exists() } ?: item.filePath
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            if (path.isNotBlank() && File(path).exists()) {
                BitmapFactory.decodeFile(path, bounds)
            } else {
                context.contentResolver.openInputStream(item.uri)?.use {
                    BitmapFactory.decodeStream(it, null, bounds)
                }
            }
            val maxDim = 2400
            var sample = 1
            while ((bounds.outWidth / sample) > maxDim || (bounds.outHeight / sample) > maxDim) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            if (path.isNotBlank() && File(path).exists()) {
                BitmapFactory.decodeFile(path, opts)
            } else {
                context.contentResolver.openInputStream(item.uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun readExifDetails(context: Context, item: ScreenshotItem): MediaExifDetails =
        withContext(Dispatchers.IO) {
            try {
                val exifMeta = com.example.photo.engine.location.ExifLocationExtractor.extractImageExif(
                    context = context,
                    uri = item.uri,
                    filePath = item.filePath
                )
                val lat = exifMeta.latitude
                val lon = exifMeta.longitude
                val degreesLabel = exifMeta.formattedDegrees()

                var resolvedTitle: String? = null
                var resolvedSubtitle: String? = null
                if (lat != null && lon != null) {
                    val resolved = runCatching {
                        com.example.photo.data.MediaRepository.getInstance(context)
                            .placeGeocoderRepository
                            .resolveOrQueueCoordinate(item.id, "IMAGE", lat, lon)
                    }.getOrNull()
                    resolvedTitle = resolved?.placeName?.takeIf { it.isNotBlank() }
                    resolvedSubtitle = resolved?.placeSubtitle?.takeIf { it.isNotBlank() }
                }

                val displayLocation = item.locationName?.takeIf { it.isNotBlank() }
                    ?: listOfNotNull(resolvedSubtitle ?: resolvedTitle, degreesLabel)
                        .distinct()
                        .joinToString(" • ")
                        .takeIf { it.isNotBlank() }

                MediaExifDetails(
                    cameraModel = exifMeta.cameraModel,
                    dateTakenExif = exifMeta.dateTakenExif,
                    focalLength = exifMeta.focalLength,
                    isoSpeed = exifMeta.isoSpeed,
                    aperture = exifMeta.aperture,
                    gpsLocation = displayLocation,
                    placeTitle = item.locationName ?: resolvedTitle,
                    placeSubtitle = resolvedSubtitle,
                    latitude = lat,
                    longitude = lon,
                    formattedDegrees = degreesLabel
                )
            } catch (_: Exception) {
                MediaExifDetails(
                    gpsLocation = item.locationName,
                    placeTitle = item.locationName
                )
            }
        }

    /**
     * Runs offline ML Kit Text Recognition + Barcode/QR Scanning on [item] for Glimpse Lens.
     */
    suspend fun runGlimpseLens(context: Context, item: ScreenshotItem): GlimpseLensResult =
        withContext(Dispatchers.Default) {
            val bitmap = withContext(Dispatchers.IO) { decodePrintBitmap(context, item) }
                ?: return@withContext GlimpseLensResult(item.ocrText.orEmpty(), emptyList())

            val input = InputImage.fromBitmap(bitmap, 0)
            val textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            val recognizedText = suspendCancellableCoroutine<String> { cont ->
                textRecognizer.process(input)
                    .addOnSuccessListener { result ->
                        if (cont.isActive) cont.resume(result.text.trim())
                    }
                    .addOnFailureListener {
                        if (cont.isActive) cont.resume(item.ocrText.orEmpty())
                    }
            }.also { runCatching { textRecognizer.close() } }

            val barcodeScanner = BarcodeScanning.getClient()
            val codes = suspendCancellableCoroutine<List<LensDetectedCode>> { cont ->
                barcodeScanner.process(input)
                    .addOnSuccessListener { barcodes ->
                        val mapped = barcodes.mapNotNull { b ->
                            val raw = b.rawValue?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                            val display = b.displayValue?.trim()?.takeIf { it.isNotEmpty() } ?: raw
                            LensDetectedCode(
                                rawValue = raw,
                                displayLabel = display,
                                kind = classifyBarcodeValue(raw)
                            )
                        }.distinctBy { it.rawValue }
                        if (cont.isActive) cont.resume(mapped)
                    }
                    .addOnFailureListener {
                        if (cont.isActive) cont.resume(emptyList())
                    }
            }.also { runCatching { barcodeScanner.close() } }

            if (!bitmap.isRecycled) bitmap.recycle()
            GlimpseLensResult(
                recognizedText = recognizedText.ifBlank { item.ocrText.orEmpty() },
                codes = codes
            )
        }
}
