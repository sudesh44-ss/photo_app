package com.example.photo.engine.db.dao

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import java.util.Locale

data class PlaceCacheEntity(
    val placeBucketKey: String,
    val latitude: Double,
    val longitude: Double,
    val primaryTitle: String,
    val subtitle: String,
    val resolvedAt: Long = System.currentTimeMillis()
)

data class MediaLocationEntity(
    val mediaId: Long,
    val mediaType: String = "IMAGE",
    val latitude: Double,
    val longitude: Double,
    val placeBucketKey: String,
    val placeName: String? = null,
    val placeSubtitle: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * SQLite DAO caching reverse-geocoded ~1.1 km neighborhood buckets (`place_cache`)
 * and per-media GPS coordinates + resolved place titles (`media_locations`).
 */
open class PlaceCacheDao(private val db: SQLiteDatabase) {

    private val hasLiveDb: Boolean
        get() = try { db.isOpen } catch (_: Throwable) { false }

    open fun upsertPlaceCache(entity: PlaceCacheEntity) {
        if (!hasLiveDb) return
        val cv = ContentValues().apply {
            put("place_bucket_key", entity.placeBucketKey)
            put("latitude", entity.latitude)
            put("longitude", entity.longitude)
            put("primary_title", entity.primaryTitle)
            put("subtitle", entity.subtitle)
            put("resolved_at", entity.resolvedAt)
        }
        db.insertWithOnConflict("place_cache", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    open fun getPlaceCache(bucketKey: String): PlaceCacheEntity? {
        if (!hasLiveDb) return null
        val cursor = db.rawQuery(
            "SELECT place_bucket_key, latitude, longitude, primary_title, subtitle, resolved_at FROM place_cache WHERE place_bucket_key = ? LIMIT 1;",
            arrayOf(bucketKey)
        )
        return cursor.use { c ->
            if (c.moveToFirst()) {
                PlaceCacheEntity(
                    placeBucketKey = c.getString(0),
                    latitude = c.getDouble(1),
                    longitude = c.getDouble(2),
                    primaryTitle = c.getString(3),
                    subtitle = c.getString(4),
                    resolvedAt = c.getLong(5)
                )
            } else null
        }
    }

    open fun upsertMediaLocation(entity: MediaLocationEntity) {
        if (!hasLiveDb) return
        val cv = ContentValues().apply {
            put("media_id", entity.mediaId)
            put("media_type", entity.mediaType)
            put("latitude", entity.latitude)
            put("longitude", entity.longitude)
            put("place_bucket_key", entity.placeBucketKey)
            if (!entity.placeName.isNullOrBlank()) put("place_name", entity.placeName) else putNull("place_name")
            if (!entity.placeSubtitle.isNullOrBlank()) put("place_subtitle", entity.placeSubtitle) else putNull("place_subtitle")
            put("updated_at", entity.updatedAt)
        }
        db.insertWithOnConflict("media_locations", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    open fun getMediaLocation(mediaId: Long, mediaType: String = "IMAGE"): MediaLocationEntity? {
        if (!hasLiveDb) return null
        val cursor = db.rawQuery(
            """
            SELECT media_id, media_type, latitude, longitude, place_bucket_key, place_name, place_subtitle, updated_at
            FROM media_locations
            WHERE media_id = ? AND media_type = ?
            LIMIT 1;
            """.trimIndent(),
            arrayOf(mediaId.toString(), mediaType)
        )
        return cursor.use { c ->
            if (c.moveToFirst()) {
                MediaLocationEntity(
                    mediaId = c.getLong(0),
                    mediaType = c.getString(1),
                    latitude = c.getDouble(2),
                    longitude = c.getDouble(3),
                    placeBucketKey = c.getString(4),
                    placeName = if (!c.isNull(5)) c.getString(5) else null,
                    placeSubtitle = if (!c.isNull(6)) c.getString(6) else null,
                    updatedAt = c.getLong(7)
                )
            } else null
        }
    }

    open fun getAllGeotaggedMedia(mediaType: String = "IMAGE"): List<MediaLocationEntity> {
        if (!hasLiveDb) return emptyList()
        val list = mutableListOf<MediaLocationEntity>()
        val cursor = db.rawQuery(
            """
            SELECT media_id, media_type, latitude, longitude, place_bucket_key, place_name, place_subtitle, updated_at
            FROM media_locations
            WHERE media_type = ?
            ORDER BY updated_at DESC;
            """.trimIndent(),
            arrayOf(mediaType)
        )
        cursor.use { c ->
            while (c.moveToNext()) {
                list += MediaLocationEntity(
                    mediaId = c.getLong(0),
                    mediaType = c.getString(1),
                    latitude = c.getDouble(2),
                    longitude = c.getDouble(3),
                    placeBucketKey = c.getString(4),
                    placeName = if (!c.isNull(5)) c.getString(5) else null,
                    placeSubtitle = if (!c.isNull(6)) c.getString(6) else null,
                    updatedAt = c.getLong(7)
                )
            }
        }
        return list
    }

    open fun getIndexedLocationIds(mediaType: String = "IMAGE"): Set<Long> {
        if (!hasLiveDb) return emptySet()
        val set = HashSet<Long>()
        val cursor = db.rawQuery(
            "SELECT media_id FROM media_locations WHERE media_type = ?;",
            arrayOf(mediaType)
        )
        cursor.use { c ->
            while (c.moveToNext()) set.add(c.getLong(0))
        }
        return set
    }

    open fun getPendingUnresolvedBuckets(): List<Triple<String, Double, Double>> {
        if (!hasLiveDb) return emptyList()
        val list = mutableListOf<Triple<String, Double, Double>>()
        val cursor = db.rawQuery(
            """
            SELECT place_bucket_key, AVG(latitude), AVG(longitude)
            FROM media_locations
            WHERE place_name IS NULL OR TRIM(place_name) = ''
            GROUP BY place_bucket_key;
            """.trimIndent(),
            null
        )
        cursor.use { c ->
            while (c.moveToNext()) {
                list += Triple(c.getString(0), c.getDouble(1), c.getDouble(2))
            }
        }
        return list
    }

    open fun applyResolvedPlaceToBucket(
        bucketKey: String,
        primaryTitle: String,
        subtitle: String
    ) {
        if (!hasLiveDb) return
        val cv = ContentValues().apply {
            put("place_name", primaryTitle)
            put("place_subtitle", subtitle)
            put("updated_at", System.currentTimeMillis())
        }
        db.update("media_locations", cv, "place_bucket_key = ?", arrayOf(bucketKey))
    }

    companion object {
        const val SPATIAL_BUCKET_DEG = 0.05

        /**
         * Snaps `(latitude, longitude)` onto a ~5 km (`0.05°`) spatial grid so hundreds
         * of photos in the same city/trip area group into one cluster & one Geocoder lookup.
         */
        fun computePlaceBucketKey(latitude: Double, longitude: Double): String {
            val snappedLat = kotlin.math.round(latitude / SPATIAL_BUCKET_DEG) * SPATIAL_BUCKET_DEG
            val snappedLon = kotlin.math.round(longitude / SPATIAL_BUCKET_DEG) * SPATIAL_BUCKET_DEG
            return String.format(Locale.US, "%.2f_%.2f", snappedLat, snappedLon)
        }
    }
}
