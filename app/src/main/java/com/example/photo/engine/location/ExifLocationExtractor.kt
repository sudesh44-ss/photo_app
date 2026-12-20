package com.example.photo.engine.location

import android.content.Context
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import java.io.File
import java.util.Locale
import kotlin.math.abs

data class CameraExifSignals(
    val isSelfie: Boolean = false,
    val hasCameraExif: Boolean = false
)

data class ExtractedGpsMetadata(
    val latitude: Double? = null,
    val longitude: Double? = null,
    val cameraModel: String? = null,
    val dateTakenExif: String? = null,
    val focalLength: String? = null,
    val isoSpeed: String? = null,
    val aperture: String? = null
) {
    val hasValidCoordinates: Boolean
        get() = latitude != null && longitude != null &&
            isValidGpsCoordinate(latitude, longitude)

    fun formattedDegrees(): String? {
        val lat = latitude ?: return null
        val lon = longitude ?: return null
        if (!isValidGpsCoordinate(lat, lon)) return null
        val ns = if (lat >= 0) "N" else "S"
        val ew = if (lon >= 0) "E" else "W"
        return String.format(Locale.US, "%.3f° %s, %.3f° %s", abs(lat), ns, abs(lon), ew)
    }

    companion object {
        fun isValidGpsCoordinate(lat: Double, lon: Double): Boolean {
            if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return false
            // Reject Null Island (0.0, 0.0) or stripped EXIF zero tags
            return abs(lat) > 0.0001 || abs(lon) > 0.0001
        }
    }
}

/**
 * Extracts unredacted EXIF GPS coordinates & metadata from images and videos on Android 10+
 * via `MediaStore.setRequireOriginal(uri)` (requiring `ACCESS_MEDIA_LOCATION`), with safe fallback.
 */
object ExifLocationExtractor {

    fun resolveOriginalMediaUri(context: Context, uri: Uri): Uri {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            uri.scheme.equals("content", ignoreCase = true)
        ) {
            try {
                return MediaStore.setRequireOriginal(uri)
            } catch (_: UnsupportedOperationException) {
            } catch (_: SecurityException) {
            } catch (_: Throwable) {
            }
        }
        return uri
    }

    fun extractImageExif(
        context: Context,
        uri: Uri,
        filePath: String = ""
    ): ExtractedGpsMetadata {
        val originalUri = resolveOriginalMediaUri(context, uri)
        val exif = try {
            context.contentResolver.openInputStream(originalUri)?.use { stream ->
                ExifInterface(stream)
            }
        } catch (_: Throwable) {
            null
        } ?: try {
            if (filePath.isNotBlank() && File(filePath).exists()) ExifInterface(filePath) else null
        } catch (_: Throwable) {
            null
        } ?: return ExtractedGpsMetadata()

        val make = exif.getAttribute(ExifInterface.TAG_MAKE)?.trim()
        val model = exif.getAttribute(ExifInterface.TAG_MODEL)?.trim()
        val camera = listOfNotNull(make, model)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" ")
            .takeIf { it.isNotBlank() }

        @Suppress("DEPRECATION")
        val dateStr = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
            ?: exif.getAttribute(ExifInterface.TAG_DATETIME)

        val latLong = FloatArray(2)
        @Suppress("DEPRECATION")
        val hasLatLong = exif.getLatLong(latLong)
        val lat = if (hasLatLong) latLong[0].toDouble() else null
        val lon = if (hasLatLong) latLong[1].toDouble() else null

        val valid = lat != null && lon != null && ExtractedGpsMetadata.isValidGpsCoordinate(lat, lon)
        val rawFocal = exif.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, -1.0)
        val focalLabel = if (rawFocal > 0.0) String.format(Locale.US, "%.2f mm", rawFocal) else null
        @Suppress("DEPRECATION")
        val rawIso = exif.getAttribute(ExifInterface.TAG_ISO_SPEED_RATINGS)
            ?: exif.getAttribute("PhotographicSensitivity")
        val isoLabel = rawIso?.trim()?.takeIf { it.isNotBlank() }?.let { "ISO $it" }
        val rawFNum = exif.getAttributeDouble(ExifInterface.TAG_F_NUMBER, -1.0)
        val apertureLabel = if (rawFNum > 0.0) String.format(Locale.US, "f/%.1f", rawFNum) else null

        return ExtractedGpsMetadata(
            latitude = if (valid) lat else null,
            longitude = if (valid) lon else null,
            cameraModel = camera,
            dateTakenExif = dateStr?.takeIf { it.isNotBlank() },
            focalLength = focalLabel,
            isoSpeed = isoLabel,
            aperture = apertureLabel
        )
    }

    fun extractVideoLocation(context: Context, uri: Uri, filePath: String = ""): ExtractedGpsMetadata {
        val originalUri = resolveOriginalMediaUri(context, uri)
        val retriever = MediaMetadataRetriever()
        return try {
            try {
                retriever.setDataSource(context, originalUri)
            } catch (_: Throwable) {
                if (filePath.isNotBlank() && File(filePath).exists()) {
                    retriever.setDataSource(filePath)
                } else {
                    return ExtractedGpsMetadata()
                }
            }
            val rawLoc = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION)
            val parsed = parseIso6709Location(rawLoc)
            ExtractedGpsMetadata(
                latitude = parsed?.first,
                longitude = parsed?.second
            )
        } catch (_: Throwable) {
            ExtractedGpsMetadata()
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * Parses video ISO-6709 coordinate strings (e.g., `"+23.5245+080.8364/"` or `"+37.7749-122.4194+015.0/"`).
     */
    fun parseIso6709Location(raw: String?): Pair<Double, Double>? {
        if (raw.isNullOrBlank()) return null
        val match = ISO_6709_REGEX.find(raw.trim()) ?: return null
        val lat = match.groupValues[1].toDoubleOrNull() ?: return null
        val lon = match.groupValues[2].toDoubleOrNull() ?: return null
        return if (ExtractedGpsMetadata.isValidGpsCoordinate(lat, lon)) lat to lon else null
    }

    private val ISO_6709_REGEX = Regex("""([+-]\d+(?:\.\d+)?)([+-]\d+(?:\.\d+)?)""")

    fun extractCameraAndSelfieFlags(
        context: Context,
        uri: Uri,
        filePath: String = "",
        filename: String = ""
    ): CameraExifSignals {
        val exif = try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream)
            }
        } catch (_: Throwable) {
            null
        } ?: try {
            if (filePath.isNotBlank() && File(filePath).exists()) ExifInterface(filePath) else null
        } catch (_: Throwable) {
            null
        }

        val lowerName = filename.lowercase(Locale.ROOT)
        val lowerPath = filePath.lowercase(Locale.ROOT)
        val hasSelfieNameHint = lowerName.contains("selfie") ||
            lowerName.contains("_front") ||
            lowerName.contains("front_") ||
            lowerPath.contains("/selfies/")

        if (exif == null) {
            return CameraExifSignals(isSelfie = hasSelfieNameHint, hasCameraExif = false)
        }

        val make = exif.getAttribute(ExifInterface.TAG_MAKE)?.trim().orEmpty()
        val model = exif.getAttribute(ExifInterface.TAG_MODEL)?.trim().orEmpty()
        val hasCamera = make.isNotBlank() || model.isNotBlank()

        val lensModel = exif.getAttribute("LensModel")?.lowercase(Locale.ROOT).orEmpty()
        val lensMake = exif.getAttribute("LensMake")?.lowercase(Locale.ROOT).orEmpty()
        val software = exif.getAttribute(ExifInterface.TAG_SOFTWARE)?.lowercase(Locale.ROOT).orEmpty()
        val hasFrontLensTag = lensModel.contains("front") ||
            lensModel.contains("selfie") ||
            lensMake.contains("front") ||
            software.contains("front")

        return CameraExifSignals(
            isSelfie = hasFrontLensTag || hasSelfieNameHint,
            hasCameraExif = hasCamera
        )
    }
}
