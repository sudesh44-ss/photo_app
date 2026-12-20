package com.example.photo.engine.viewer

import android.app.RecoverableSecurityException
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.location.Geocoder
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.example.photo.engine.db.PhotoDatabaseHelper
import com.example.photo.engine.db.dao.ImageRecordDao
import com.example.photo.model.ScreenshotItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToLong

sealed class ExifUpdateResult {
    data class Success(val updatedCount: Int, val resolvedLocationName: String?) : ExifUpdateResult()
    data class RequiresWritePermission(val intentSender: IntentSender) : ExifUpdateResult()
    data class Failure(val message: String) : ExifUpdateResult()
}

data class ExifMetadataSnapshot(
    val dateTakenMs: Long,
    val formattedExifDate: String,
    val latitude: Double?,
    val longitude: Double?,
    val locationLabel: String?
)

/**
 * Feature 8 (Part B): EXIF / Camera Metadata Editor & Date/Location Fixer.
 *
 * Updates `ExifInterface.TAG_DATETIME_ORIGINAL` / `TAG_DATETIME` / `TAG_GPS_*`, syncs
 * Android `MediaStore` `DATE_TAKEN` & `DATE_MODIFIED` (supporting API 30+ `createWriteRequest`),
 * and immediately updates `ImageRecordDao` (`images` + `exif_edit_history` audit table).
 */
object ExifMetadataEditor {

    private const val EXIF_DATE_PATTERN = "yyyy:MM:dd HH:mm:ss"

    fun formatExifDateTime(epochMs: Long): String {
        val fmt = SimpleDateFormat(EXIF_DATE_PATTERN, Locale.US)
        return fmt.format(Date(epochMs.coerceAtLeast(0L)))
    }

    fun parseExifDateTime(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            SimpleDateFormat(EXIF_DATE_PATTERN, Locale.US).parse(raw.trim())?.time
        }.getOrNull()
    }

    /**
     * Converts decimal degrees into RFC/EXIF rational DMS string (`dd/1,mm/1,ss/1000`).
     */
    fun decimalToExifDms(decimalDegrees: Double): String {
        val absDeg = abs(decimalDegrees)
        val deg = floor(absDeg).toInt()
        val minFloat = (absDeg - deg) * 60.0
        val min = floor(minFloat).toInt()
        val secMillis = ((minFloat - min) * 60.0 * 1000.0).roundToLong().coerceIn(0L, 59_999L)
        return "$deg/1,$min/1,$secMillis/1000"
    }

    fun resolveLatitudeRef(lat: Double): String = if (lat >= 0.0) "N" else "S"

    fun resolveLongitudeRef(lon: Double): String = if (lon >= 0.0) "E" else "W"

    suspend fun readSnapshot(context: Context, item: ScreenshotItem): ExifMetadataSnapshot =
        withContext(Dispatchers.IO) {
            val appContext = context.applicationContext ?: context
            var dateTaken = item.originalDateTaken ?: item.dateAdded
            var lat: Double? = null
            var lon: Double? = null
            runCatching {
                val pfd = appContext.contentResolver.openFileDescriptor(item.uri, "r")
                if (pfd != null) {
                    pfd.use { fd ->
                        val exif = ExifInterface(fd.fileDescriptor)
                        parseExifDateTime(exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))?.let {
                            dateTaken = it
                        }
                        val latLong = FloatArray(2)
                        @Suppress("DEPRECATION")
                        if (exif.getLatLong(latLong)) {
                            lat = latLong[0].toDouble()
                            lon = latLong[1].toDouble()
                        }
                    }
                } else if (item.filePath.isNotBlank() && File(item.filePath).exists()) {
                    val exif = ExifInterface(item.filePath)
                    parseExifDateTime(exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))?.let {
                        dateTaken = it
                    }
                    val latLong = FloatArray(2)
                    @Suppress("DEPRECATION")
                    if (exif.getLatLong(latLong)) {
                        lat = latLong[0].toDouble()
                        lon = latLong[1].toDouble()
                    }
                }
            }
            ExifMetadataSnapshot(
                dateTakenMs = dateTaken,
                formattedExifDate = formatExifDateTime(dateTaken),
                latitude = lat,
                longitude = lon,
                locationLabel = item.locationName
            )
        }

    suspend fun applyMetadataUpdate(
        context: Context,
        items: List<ScreenshotItem>,
        newDateTakenMs: Long?,
        latitude: Double?,
        longitude: Double?,
        stripGps: Boolean,
        customLocationName: String? = null
    ): ExifUpdateResult = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext ExifUpdateResult.Failure("No media selected")
        val appContext = context.applicationContext ?: context
        val resolver = appContext.contentResolver
        val helper = PhotoDatabaseHelper.getInstance(appContext)
        val dao = ImageRecordDao(helper.writableDatabase)

        val resolvedPlaceName = when {
            stripGps -> null
            !customLocationName.isNullOrBlank() -> customLocationName.trim()
            latitude != null && longitude != null -> reverseGeocodeQuick(appContext, latitude, longitude)
                ?: String.format(Locale.US, "%.4f, %.4f", latitude, longitude)
            else -> null
        }

        val timestampUpdates = LinkedHashMap<Long, Pair<Long, Long>>()
        val updatedIds = LinkedHashSet<Long>()
        val exifDateStr = newDateTakenMs?.let { formatExifDateTime(it) }

        for (item in items) {
            try {
                if (!item.isVideo) {
                    val wroteFd = runCatching {
                        resolver.openFileDescriptor(item.uri, "rw")?.use { pfd ->
                            val exif = ExifInterface(pfd.fileDescriptor)
                            applyExifAttributes(exif, exifDateStr, latitude, longitude, stripGps)
                            exif.saveAttributes()
                            true
                        } ?: false
                    }.getOrElse { throwable ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && throwable is RecoverableSecurityException) {
                            return@withContext ExifUpdateResult.RequiresWritePermission(
                                throwable.userAction.actionIntent.intentSender
                            )
                        }
                        false
                    }
                    if (!wroteFd && item.filePath.isNotBlank() && File(item.filePath).canWrite()) {
                        val exif = ExifInterface(item.filePath)
                        applyExifAttributes(exif, exifDateStr, latitude, longitude, stripGps)
                        exif.saveAttributes()
                    }
                }

                // Sync MediaStore DATE_TAKEN / DATE_MODIFIED
                if (newDateTakenMs != null) {
                    val cv = ContentValues().apply {
                        put(MediaStore.MediaColumns.DATE_MODIFIED, newDateTakenMs / 1000L)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            put(MediaStore.MediaColumns.DATE_TAKEN, newDateTakenMs)
                        }
                    }
                    runCatching { resolver.update(item.uri, cv, null, null) }
                    timestampUpdates[item.id] = newDateTakenMs to newDateTakenMs
                }
                updatedIds += item.id
            } catch (sec: SecurityException) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val sender = runCatching {
                        MediaStore.createWriteRequest(resolver, items.map { it.uri }).intentSender
                    }.getOrNull()
                    if (sender != null) return@withContext ExifUpdateResult.RequiresWritePermission(sender)
                }
                return@withContext ExifUpdateResult.Failure(sec.message ?: "Write permission denied")
            } catch (_: Throwable) {
                // Keep processing DB sync cleanly
                if (newDateTakenMs != null) {
                    timestampUpdates[item.id] = newDateTakenMs to newDateTakenMs
                }
                updatedIds += item.id
            }
        }

        if (timestampUpdates.isNotEmpty()) {
            dao.updateImagesTimestamp(timestampUpdates)
        }
        if (stripGps) {
            dao.setImagesLocation(updatedIds, null)
        } else if (!resolvedPlaceName.isNullOrBlank()) {
            dao.setImagesLocation(updatedIds, resolvedPlaceName)
        }
        logExifEditAudit(
            helper = helper,
            itemIds = updatedIds,
            exifDateStr = exifDateStr,
            locationSummary = if (stripGps) "STRIPPED_GPS" else resolvedPlaceName
        )
        ExifUpdateResult.Success(updatedCount = updatedIds.size, resolvedLocationName = resolvedPlaceName)
    }

    private fun applyExifAttributes(
        exif: ExifInterface,
        exifDateStr: String?,
        latitude: Double?,
        longitude: Double?,
        stripGps: Boolean
    ) {
        if (!exifDateStr.isNullOrBlank()) {
            exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, exifDateStr)
            exif.setAttribute(ExifInterface.TAG_DATETIME_DIGITIZED, exifDateStr)
            exif.setAttribute(ExifInterface.TAG_DATETIME, exifDateStr)
        }
        if (stripGps) {
            exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE, null)
            exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, null)
            exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE, null)
            exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF, null)
            exif.setAttribute(ExifInterface.TAG_GPS_ALTITUDE, null)
            exif.setAttribute(ExifInterface.TAG_GPS_ALTITUDE_REF, null)
        } else if (latitude != null && longitude != null) {
            exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE, decimalToExifDms(latitude))
            exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, resolveLatitudeRef(latitude))
            exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE, decimalToExifDms(longitude))
            exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF, resolveLongitudeRef(longitude))
        }
    }

    private fun reverseGeocodeQuick(context: Context, lat: Double, lon: Double): String? {
        return runCatching {
            @Suppress("DEPRECATION")
            val list = Geocoder(context, Locale.getDefault()).getFromLocation(lat, lon, 1)
            val addr = list?.firstOrNull() ?: return@runCatching null
            listOfNotNull(addr.locality, addr.adminArea).distinct().joinToString(", ").takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    private fun logExifEditAudit(
        helper: PhotoDatabaseHelper,
        itemIds: Set<Long>,
        exifDateStr: String?,
        locationSummary: String?
    ) {
        val now = System.currentTimeMillis()
        runCatching {
            val db = helper.writableDatabase
            db.beginTransaction()
            try {
                for (id in itemIds) {
                    val cv = ContentValues().apply {
                        put("image_id", id)
                        put("edited_exif_date", exifDateStr ?: "")
                        put("edited_location", locationSummary ?: "")
                        put("updated_at", now)
                    }
                    db.insert("exif_edit_history", null, cv)
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }
}
