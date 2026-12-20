package com.example.photo.engine.location

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.net.Uri
import android.os.Build
import com.example.photo.engine.db.dao.MediaLocationEntity
import com.example.photo.engine.db.dao.PlaceCacheDao
import com.example.photo.engine.db.dao.PlaceCacheEntity
import com.example.photo.engine.performance.ReindexLocationsWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.coroutines.resume

data class ResolvedPlaceLabel(
    val bucketKey: String,
    val primaryTitle: String,
    val subtitle: String,
    val latitude: Double,
    val longitude: Double
)

/**
 * Reverse-geocodes GPS coordinates into clean human-readable Place labels
 * (`subLocality ?: locality ?: subAdminArea ?: adminArea` + `locality, adminArea, countryName`),
 * caching `~1.1 km` coordinate buckets in SQLite `place_cache` to prevent redundant Geocoder calls.
 */
class PlaceGeocoderRepository(
    context: Context,
    val placeCacheDao: PlaceCacheDao
) {
    private val appContext = context.applicationContext ?: context

    suspend fun resolveOrQueueCoordinate(
        mediaId: Long,
        mediaType: String,
        latitude: Double,
        longitude: Double
    ): MediaLocationEntity = withContext(Dispatchers.IO) {
        val bucketKey = PlaceCacheDao.computePlaceBucketKey(latitude, longitude)
        val cached = placeCacheDao.getPlaceCache(bucketKey)
        if (cached != null && cached.primaryTitle.isNotBlank()) {
            val entity = MediaLocationEntity(
                mediaId = mediaId,
                mediaType = mediaType,
                latitude = latitude,
                longitude = longitude,
                placeBucketKey = bucketKey,
                placeName = cached.primaryTitle,
                placeSubtitle = cached.subtitle
            )
            placeCacheDao.upsertMediaLocation(entity)
            return@withContext entity
        }

        val resolved = reverseGeocodeAddress(latitude, longitude)
        if (resolved != null) {
            placeCacheDao.upsertPlaceCache(
                PlaceCacheEntity(
                    placeBucketKey = bucketKey,
                    latitude = latitude,
                    longitude = longitude,
                    primaryTitle = resolved.primaryTitle,
                    subtitle = resolved.subtitle
                )
            )
            val entity = MediaLocationEntity(
                mediaId = mediaId,
                mediaType = mediaType,
                latitude = latitude,
                longitude = longitude,
                placeBucketKey = bucketKey,
                placeName = resolved.primaryTitle,
                placeSubtitle = resolved.subtitle
            )
            placeCacheDao.upsertMediaLocation(entity)
            placeCacheDao.applyResolvedPlaceToBucket(bucketKey, resolved.primaryTitle, resolved.subtitle)
            entity
        } else {
            // Save raw coordinates offline and schedule network-connected retry via WorkManager
            val pending = MediaLocationEntity(
                mediaId = mediaId,
                mediaType = mediaType,
                latitude = latitude,
                longitude = longitude,
                placeBucketKey = bucketKey,
                placeName = null,
                placeSubtitle = null
            )
            placeCacheDao.upsertMediaLocation(pending)
            runCatching { ReindexLocationsWorker.enqueueNetworkRetry(appContext) }
            pending
        }
    }

    suspend fun extractAndResolveImage(
        mediaId: Long,
        uri: Uri,
        filePath: String = ""
    ): MediaLocationEntity? = withContext(Dispatchers.IO) {
        val existing = placeCacheDao.getMediaLocation(mediaId, "IMAGE")
        if (existing != null && !existing.placeName.isNullOrBlank()) {
            return@withContext existing
        }
        val exif = ExifLocationExtractor.extractImageExif(appContext, uri, filePath)
        val lat = exif.latitude ?: return@withContext existing
        val lon = exif.longitude ?: return@withContext existing
        resolveOrQueueCoordinate(mediaId, "IMAGE", lat, lon)
    }

    suspend fun retryPendingBuckets(): Int = withContext(Dispatchers.IO) {
        val pending = placeCacheDao.getPendingUnresolvedBuckets()
        if (pending.isEmpty()) return@withContext 0
        var resolvedCount = 0
        for ((bucketKey, lat, lon) in pending) {
            val cached = placeCacheDao.getPlaceCache(bucketKey)
            val label = if (cached != null && cached.primaryTitle.isNotBlank()) {
                ResolvedPlaceLabel(bucketKey, cached.primaryTitle, cached.subtitle, lat, lon)
            } else {
                reverseGeocodeAddress(lat, lon)?.also {
                    placeCacheDao.upsertPlaceCache(
                        PlaceCacheEntity(
                            placeBucketKey = bucketKey,
                            latitude = lat,
                            longitude = lon,
                            primaryTitle = it.primaryTitle,
                            subtitle = it.subtitle
                        )
                    )
                }
            }
            if (label != null) {
                placeCacheDao.applyResolvedPlaceToBucket(bucketKey, label.primaryTitle, label.subtitle)
                resolvedCount++
            }
        }
        resolvedCount
    }

    suspend fun reverseGeocodeAddress(latitude: Double, longitude: Double): ResolvedPlaceLabel? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(appContext, Locale.getDefault())
        val address = fetchFirstAddress(geocoder, latitude, longitude) ?: return null
        val (title, subtitle) = formatPlaceLabels(
            subLocality = address.subLocality,
            locality = address.locality,
            subAdminArea = address.subAdminArea,
            adminArea = address.adminArea,
            countryName = address.countryName
        ) ?: return null
        return ResolvedPlaceLabel(
            bucketKey = PlaceCacheDao.computePlaceBucketKey(latitude, longitude),
            primaryTitle = title,
            subtitle = subtitle,
            latitude = latitude,
            longitude = longitude
        )
    }

    private suspend fun fetchFirstAddress(
        geocoder: Geocoder,
        latitude: Double,
        longitude: Double
    ): Address? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            suspendCancellableCoroutine { cont ->
                try {
                    geocoder.getFromLocation(
                        latitude,
                        longitude,
                        1,
                        object : Geocoder.GeocodeListener {
                            override fun onGeocode(addresses: MutableList<Address>) {
                                if (cont.isActive) cont.resume(addresses.firstOrNull())
                            }

                            override fun onError(errorMessage: String?) {
                                if (cont.isActive) cont.resume(null)
                            }
                        }
                    )
                } catch (_: Throwable) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        } else {
            withContext(Dispatchers.IO) {
                try {
                    @Suppress("DEPRECATION")
                    geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
                } catch (_: Throwable) {
                    null
                }
            }
        }
    }

    companion object {
        fun formatCoordinateClusterLabel(latitude: Double, longitude: Double): String {
            val ns = if (latitude >= 0.0) "N" else "S"
            val ew = if (longitude >= 0.0) "E" else "W"
            return String.format(
                Locale.US,
                "%.2f° %s, %.2f° %s",
                kotlin.math.abs(latitude),
                ns,
                kotlin.math.abs(longitude),
                ew
            )
        }

        fun formatPlaceLabels(
            subLocality: String?,
            locality: String?,
            subAdminArea: String?,
            adminArea: String?,
            countryName: String?
        ): Pair<String, String>? {
            val cleanSubLoc = subLocality?.trim()?.takeIf { it.isNotEmpty() }
            val cleanLoc = locality?.trim()?.takeIf { it.isNotEmpty() }
            val cleanSubAdmin = subAdminArea?.trim()?.takeIf { it.isNotEmpty() }
            val cleanAdmin = adminArea?.trim()?.takeIf { it.isNotEmpty() }
            val cleanCountry = countryName?.trim()?.takeIf { it.isNotEmpty() }

            val primaryTitle = cleanSubLoc ?: cleanLoc ?: cleanSubAdmin ?: cleanAdmin ?: cleanCountry
                ?: return null
            val subtitle = listOfNotNull(cleanLoc, cleanAdmin, cleanCountry)
                .distinct()
                .joinToString(", ")
                .ifBlank { primaryTitle }
            return primaryTitle to subtitle
        }
    }
}
