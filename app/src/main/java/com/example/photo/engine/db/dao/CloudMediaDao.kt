package com.example.photo.engine.db.dao

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.annotation.Keep
import java.util.Locale

@Keep
enum class CloudProvider {
    GOOGLE_PHOTOS,
    BACKBLAZE_B2
}

@Keep
object CloudSourceType {
    const val GOOGLE_PICKER = "GOOGLE_PICKER"
    const val TAKEOUT_VAULT = "TAKEOUT_VAULT"
    const val BACKBLAZE_B2 = "BACKBLAZE_B2"
}

@Keep
data class CloudMediaEntity(
    val id: Long = 0L,
    val ownerSubId: String,
    val mediaItemId: String,
    val sessionId: String,
    val mimeType: String,
    val filename: String,
    val createTimeMs: Long,
    val width: Int = 0,
    val height: Int = 0,
    val durationMs: Long = 0L,
    val cachedBaseUrl: String,
    val baseUrlFetchedAt: Long,
    val albumName: String? = null,
    val isScreenshot: Boolean = false,
    val isRecycled: Boolean = false,
    val recycledAt: Long = 0L,
    val isFavorite: Boolean = false,
    val sourceType: String = CloudSourceType.GOOGLE_PICKER,
    val localVaultPath: String = "",
    val b2ObjectKey: String = "",
    val thumbObjectKey: String = "",
    val sha256Hash: String = "",
    val isEncrypted: Boolean = false,
    val sizeBytes: Long = 0L
) {
    val isVideo: Boolean
        get() = mimeType.startsWith("video/", ignoreCase = true)

    val isTakeoutVault: Boolean
        get() = sourceType == CloudSourceType.TAKEOUT_VAULT || sessionId == "takeout_import"

    val isBackblazeB2: Boolean
        get() = sourceType == CloudSourceType.BACKBLAZE_B2 || sessionId == "backblaze_b2"

    fun thumbnailUrl(sizePx: Int = 400): String {
        if (localVaultPath.isNotBlank() && (isTakeoutVault || !isBackblazeB2)) {
            return if (localVaultPath.startsWith("file://")) localVaultPath else "file://$localVaultPath"
        }
        if (cachedBaseUrl.startsWith("content://") ||
            cachedBaseUrl.startsWith("file://") ||
            sessionId == "takeout_import" ||
            isBackblazeB2
        ) {
            return cachedBaseUrl
        }
        if (sessionId == "drive_api" || cachedBaseUrl.contains("googleapis.com/drive/")) {
            if (cachedBaseUrl.contains("googleusercontent.com")) {
                return cachedBaseUrl.replace(Regex("=s\\d+[^&]*$"), "=s$sizePx")
            }
            return cachedBaseUrl
        }
        val base = cachedBaseUrl.trimEnd('/')
        return if (base.contains("=w") || base.contains("=d")) base else "$base=w$sizePx-h$sizePx-c"
    }

    fun viewerStreamUrl(maxSizePx: Int = 2048): String {
        if (localVaultPath.isNotBlank()) {
            return if (localVaultPath.startsWith("file://")) localVaultPath else "file://$localVaultPath"
        }
        if (cachedBaseUrl.startsWith("content://") ||
            cachedBaseUrl.startsWith("file://") ||
            sessionId == "takeout_import" ||
            isBackblazeB2
        ) {
            return cachedBaseUrl
        }
        if (sessionId == "drive_api" || cachedBaseUrl.contains("googleapis.com/drive/")) {
            val fileId = mediaItemId.removePrefix("drive_")
            return if (fileId.isNotBlank()) {
                "https://www.googleapis.com/drive/v3/files/$fileId?alt=media"
            } else {
                cachedBaseUrl
            }
        }
        val base = cachedBaseUrl.trimEnd('/')
        return when {
            isVideo -> if (base.contains("=dv")) base else "$base=dv"
            base.contains("=w") || base.contains("=d") -> base
            else -> "$base=w$maxSizePx-h$maxSizePx"
        }
    }

    fun fullResolutionUrl(): String {
        if (localVaultPath.isNotBlank()) {
            return if (localVaultPath.startsWith("file://")) localVaultPath else "file://$localVaultPath"
        }
        if (cachedBaseUrl.startsWith("content://") ||
            cachedBaseUrl.startsWith("file://") ||
            sessionId == "takeout_import" ||
            isBackblazeB2
        ) {
            return cachedBaseUrl
        }
        if (sessionId == "drive_api" || cachedBaseUrl.contains("googleapis.com/drive/")) {
            val fileId = mediaItemId.removePrefix("drive_")
            return if (fileId.isNotBlank() && !cachedBaseUrl.contains("alt=media")) {
                "https://www.googleapis.com/drive/v3/files/$fileId?alt=media"
            } else {
                cachedBaseUrl
            }
        }
        val base = cachedBaseUrl.trimEnd('/')
        return when {
            isVideo -> if (base.contains("=dv")) base else "$base=dv"
            else -> if (base.contains("=d")) base else "$base=d"
        }
    }
}

@Keep
data class CloudAlbumSummary(
    val albumName: String,
    val coverMedia: CloudMediaEntity,
    val itemCount: Int,
    val latestTimeMs: Long
)

@Keep
data class CloudPersonEntity(
    val personId: Long = 0L,
    val ownerSubId: String,
    val name: String? = null,
    val avatarPath: String,
    val embeddingBlob: ByteArray,
    val avatarScore: Float = 0f,
    val isHidden: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Keep
data class CloudPersonCluster(
    val personId: Long,
    val ownerSubId: String,
    val name: String?,
    val avatarPath: String,
    val photoCount: Int,
    val isHidden: Boolean,
    val items: List<CloudMediaEntity>,
    val embedding: FloatArray = FloatArray(0),
    val avatarScore: Float = 0f,
    val createdAt: Long = 0L
) {
    val isNamed: Boolean get() = !name.isNullOrBlank()
    val displayName: String get() = name?.takeIf { it.isNotBlank() } ?: "Add a name"
    fun isWithinThreeDays(nowMillis: Long = System.currentTimeMillis()): Boolean =
        com.example.photo.data.isFaceClusterWithinThreeDays(createdAt = createdAt, nowMillis = nowMillis)
}

fun findDuplicateNamedCloudCluster(
    clusters: List<CloudPersonCluster>,
    candidateName: String?,
    excludePersonId: Long
): CloudPersonCluster? {
    val normalized = candidateName?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
    return clusters.firstOrNull { cand ->
        cand.personId != excludePersonId &&
            !cand.name.isNullOrBlank() &&
            cand.name.trim().lowercase() == normalized
    }
}

@Keep
data class DetectedCloudPersonInMedia(
    val personId: Long,
    val ownerSubId: String,
    val name: String?,
    val avatarPath: String,
    val faceBounds: String
)

/**
 * Strictly account-isolated SQLite DAO (`WHERE owner_sub_id = ?`) for streamed
 * Google Photos Picker media items, per-account Cloud Recycle Bin, cloud albums,
 * and per-account on-device cloud face clusters.
 */
open class CloudMediaDao(private val db: SQLiteDatabase) {

    private val hasLiveDb: Boolean
        get() = try { db.isOpen } catch (_: Throwable) { false }

    open fun upsertMediaItems(items: List<CloudMediaEntity>) {
        if (!hasLiveDb || items.isEmpty()) return
        db.beginTransaction()
        try {
            for (item in items) {
                val cv = ContentValues().apply {
                    put("owner_sub_id", item.ownerSubId)
                    put("media_item_id", item.mediaItemId)
                    put("session_id", item.sessionId)
                    put("mime_type", item.mimeType)
                    put("filename", item.filename)
                    put("create_time_ms", item.createTimeMs)
                    put("width", item.width)
                    put("height", item.height)
                    put("duration_ms", item.durationMs)
                    put("cached_base_url", item.cachedBaseUrl)
                    put("base_url_fetched_at", item.baseUrlFetchedAt)
                    if (!item.albumName.isNullOrBlank()) put("album_name", item.albumName) else putNull("album_name")
                    put("is_screenshot", if (item.isScreenshot) 1 else 0)
                    put("is_recycled", if (item.isRecycled) 1 else 0)
                    put("recycled_at", item.recycledAt)
                    put("is_favorite", if (item.isFavorite) 1 else 0)
                    put("source_type", item.sourceType)
                    put("local_vault_path", item.localVaultPath)
                    put("b2_object_key", item.b2ObjectKey)
                    put("thumb_object_key", item.thumbObjectKey)
                    put("sha256_hash", item.sha256Hash)
                    put("is_encrypted", if (item.isEncrypted) 1 else 0)
                    put("size_bytes", item.sizeBytes)
                }
                // Cumulative multi-batch merge (`CONFLICT_IGNORE`) never overwrites/drops existing items or favorites/face links
                val insertedId = db.insertWithOnConflict("cloud_media", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
                if (insertedId == -1L && (item.cachedBaseUrl.isNotBlank() || item.b2ObjectKey.isNotBlank())) {
                    val refreshCv = ContentValues().apply {
                        if (item.cachedBaseUrl.isNotBlank()) put("cached_base_url", item.cachedBaseUrl)
                        put("base_url_fetched_at", item.baseUrlFetchedAt)
                        if (item.sessionId.isNotBlank()) put("session_id", item.sessionId)
                        if (item.localVaultPath.isNotBlank()) put("local_vault_path", item.localVaultPath)
                        if (item.b2ObjectKey.isNotBlank()) put("b2_object_key", item.b2ObjectKey)
                        if (item.thumbObjectKey.isNotBlank()) put("thumb_object_key", item.thumbObjectKey)
                        if (item.sha256Hash.isNotBlank()) put("sha256_hash", item.sha256Hash)
                        if (item.sizeBytes > 0L) put("size_bytes", item.sizeBytes)
                    }
                    db.update(
                        "cloud_media",
                        refreshCv,
                        "owner_sub_id = ? AND media_item_id = ?",
                        arrayOf(item.ownerSubId, item.mediaItemId)
                    )
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    open fun getActiveMediaForAccount(subId: String): List<CloudMediaEntity> =
        queryMedia(
            selection = "owner_sub_id = ? AND is_recycled = 0",
            args = arrayOf(subId)
        )

    open fun getRecycledMediaForAccount(subId: String): List<CloudMediaEntity> =
        queryMedia(
            selection = "owner_sub_id = ? AND is_recycled = 1",
            args = arrayOf(subId),
            orderBy = "recycled_at DESC, create_time_ms DESC"
        )

    open fun getMediaById(ownerSubId: String, mediaRowId: Long): CloudMediaEntity? =
        queryMedia(
            selection = "owner_sub_id = ? AND id = ?",
            args = arrayOf(ownerSubId, mediaRowId.toString())
        ).firstOrNull()

    open fun getStaleBaseUrlItems(ownerSubId: String, staleCutoffMs: Long): List<CloudMediaEntity> =
        queryMedia(
            selection = "owner_sub_id = ? AND is_recycled = 0 AND base_url_fetched_at < ?",
            args = arrayOf(ownerSubId, staleCutoffMs.toString())
        )

    open fun updateCachedBaseUrl(
        ownerSubId: String,
        mediaItemId: String,
        freshBaseUrl: String,
        fetchedAtMs: Long = System.currentTimeMillis()
    ) {
        if (!hasLiveDb) return
        val cv = ContentValues().apply {
            put("cached_base_url", freshBaseUrl)
            put("base_url_fetched_at", fetchedAtMs)
        }
        db.update(
            "cloud_media",
            cv,
            "owner_sub_id = ? AND media_item_id = ?",
            arrayOf(ownerSubId, mediaItemId)
        )
    }

    open fun moveToCloudRecycleBin(ownerSubId: String, ids: Set<Long>, nowMs: Long = System.currentTimeMillis()) {
        if (!hasLiveDb || ids.isEmpty()) return
        db.beginTransaction()
        try {
            val cv = ContentValues().apply {
                put("is_recycled", 1)
                put("recycled_at", nowMs)
            }
            for (id in ids) {
                db.update(
                    "cloud_media",
                    cv,
                    "owner_sub_id = ? AND id = ?",
                    arrayOf(ownerSubId, id.toString())
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    open fun restoreFromCloudRecycleBin(ownerSubId: String, ids: Set<Long>) {
        if (!hasLiveDb || ids.isEmpty()) return
        db.beginTransaction()
        try {
            val cv = ContentValues().apply {
                put("is_recycled", 0)
                put("recycled_at", 0L)
            }
            for (id in ids) {
                db.update(
                    "cloud_media",
                    cv,
                    "owner_sub_id = ? AND id = ?",
                    arrayOf(ownerSubId, id.toString())
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    open fun setCloudFavorites(ownerSubId: String, ids: Set<Long>, isFavorite: Boolean) {
        if (!hasLiveDb || ids.isEmpty()) return
        db.beginTransaction()
        try {
            val cv = ContentValues().apply { put("is_favorite", if (isFavorite) 1 else 0) }
            for (id in ids) {
                db.update("cloud_media", cv, "owner_sub_id = ? AND id = ?", arrayOf(ownerSubId, id.toString()))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    open fun assignCloudMediaToAlbum(ownerSubId: String, ids: Set<Long>, albumName: String) {
        val cleanName = albumName.trim()
        if (!hasLiveDb || ids.isEmpty() || cleanName.isEmpty()) return
        db.beginTransaction()
        try {
            val cv = ContentValues().apply { put("album_name", cleanName) }
            for (id in ids) {
                db.update("cloud_media", cv, "owner_sub_id = ? AND id = ?", arrayOf(ownerSubId, id.toString()))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    open fun permanentlyDeleteFromCloud(ownerSubId: String, ids: Set<Long>) {
        if (!hasLiveDb || ids.isEmpty()) return
        db.beginTransaction()
        try {
            for (id in ids) {
                db.delete("cloud_image_people", "owner_sub_id = ? AND cloud_media_id = ?", arrayOf(ownerSubId, id.toString()))
                db.delete("cloud_media", "owner_sub_id = ? AND id = ?", arrayOf(ownerSubId, id.toString()))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    open fun deleteAllAccountData(ownerSubId: String) {
        if (!hasLiveDb) return
        db.beginTransaction()
        try {
            db.delete("cloud_image_people", "owner_sub_id = ?", arrayOf(ownerSubId))
            db.delete("cloud_people", "owner_sub_id = ?", arrayOf(ownerSubId))
            db.delete("cloud_media", "owner_sub_id = ?", arrayOf(ownerSubId))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    open fun getAlbumsForAccount(ownerSubId: String): List<CloudAlbumSummary> {
        val active = getActiveMediaForAccount(ownerSubId)
        if (active.isEmpty()) return emptyList()
        return active.groupBy { item ->
            item.albumName?.takeIf { it.isNotBlank() } ?: "Google Photos Library"
        }.map { (albumName, list) ->
            val sorted = list.sortedByDescending { it.createTimeMs }
            CloudAlbumSummary(
                albumName = albumName,
                coverMedia = sorted.first(),
                itemCount = sorted.size,
                latestTimeMs = sorted.first().createTimeMs
            )
        }.sortedByDescending { it.latestTimeMs }
    }

    open fun getAlbumsContainingMedia(ownerSubId: String, item: CloudMediaEntity): List<CloudAlbumSummary> {
        val albumTitle = item.albumName?.takeIf { it.isNotBlank() } ?: "Google Photos Library"
        return getAlbumsForAccount(ownerSubId).filter { it.albumName == albumTitle }
    }

    // ---- Isolated Cloud People & Face Clustering Queries ----

    open fun insertCloudPerson(entity: CloudPersonEntity): Long {
        if (!hasLiveDb) return -1L
        val cv = ContentValues().apply {
            put("owner_sub_id", entity.ownerSubId)
            if (!entity.name.isNullOrBlank()) put("name", entity.name.trim()) else putNull("name")
            put("avatar_path", entity.avatarPath)
            put("embedding_blob", entity.embeddingBlob)
            put("avatar_score", entity.avatarScore)
            put("is_hidden", if (entity.isHidden) 1 else 0)
            put("created_at", if (entity.createdAt > 0L) entity.createdAt else System.currentTimeMillis())
            put("updated_at", entity.updatedAt)
        }
        return db.insert("cloud_people", null, cv)
    }

    open fun updateCloudPersonAvatarAndEmbedding(
        ownerSubId: String,
        personId: Long,
        embedding: FloatArray,
        avatarPath: String? = null,
        avatarScore: Float? = null
    ) {
        if (!hasLiveDb) return
        val cv = ContentValues().apply {
            put("embedding_blob", PersonDao.floatArrayToBytes(embedding))
            if (!avatarPath.isNullOrBlank()) put("avatar_path", avatarPath)
            if (avatarScore != null) put("avatar_score", avatarScore)
            put("updated_at", System.currentTimeMillis())
        }
        db.update("cloud_people", cv, "owner_sub_id = ? AND person_id = ?", arrayOf(ownerSubId, personId.toString()))
    }

    open fun linkCloudMediaToPerson(ownerSubId: String, cloudMediaId: Long, personId: Long, faceBounds: String) {
        if (!hasLiveDb) return
        val cv = ContentValues().apply {
            put("owner_sub_id", ownerSubId)
            put("cloud_media_id", cloudMediaId)
            put("person_id", personId)
            put("face_bounds", faceBounds)
        }
        db.insertWithOnConflict("cloud_image_people", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    open fun getFaceScannedCloudMediaIds(ownerSubId: String): Set<Long> {
        if (!hasLiveDb) return emptySet()
        val set = HashSet<Long>()
        val cursor = db.rawQuery(
            "SELECT id FROM cloud_media WHERE owner_sub_id = ? AND face_scanned = 1;",
            arrayOf(ownerSubId)
        )
        cursor.use { c ->
            while (c.moveToNext()) set.add(c.getLong(0))
        }
        return set
    }

    open fun clearFaceScanMarksIfNoPeople(ownerSubId: String) {
        if (!hasLiveDb) return
        try {
            val countPeople = db.rawQuery(
                "SELECT COUNT(*) FROM cloud_people WHERE owner_sub_id = ?;",
                arrayOf(ownerSubId)
            ).use { if (it.moveToFirst()) it.getInt(0) else 0 }
            if (countPeople == 0) {
                val cv = ContentValues().apply { put("face_scanned", 0) }
                db.update("cloud_media", cv, "owner_sub_id = ?", arrayOf(ownerSubId))
            }
        } catch (_: Exception) {}
    }

    open fun markCloudMediaFaceScanned(ownerSubId: String, cloudMediaId: Long) {
        if (!hasLiveDb) return
        val cv = ContentValues().apply { put("face_scanned", 1) }
        db.update("cloud_media", cv, "owner_sub_id = ? AND id = ?", arrayOf(ownerSubId, cloudMediaId.toString()))
    }

    open fun getAllPeopleForAccount(ownerSubId: String, includeHidden: Boolean = false): List<CloudPersonCluster> {
        if (!hasLiveDb) return emptyList()
        val activeById = getActiveMediaForAccount(ownerSubId).associateBy { it.id }
        val hiddenClause = if (includeHidden) "" else "AND p.is_hidden = 0"
        val cursor = db.rawQuery(
            """
            SELECT p.person_id, p.owner_sub_id, p.name, p.avatar_path, p.embedding_blob, p.avatar_score, p.is_hidden, COALESCE(NULLIF(p.created_at, 0), p.updated_at) AS created_at
            FROM cloud_people p
            WHERE p.owner_sub_id = ? $hiddenClause
            ORDER BY (p.name IS NOT NULL AND p.name != '') DESC, p.updated_at DESC;
            """.trimIndent(),
            arrayOf(ownerSubId)
        )
        val result = mutableListOf<CloudPersonCluster>()
        cursor.use { c ->
            val pidCol = c.getColumnIndexOrThrow("person_id")
            val subCol = c.getColumnIndexOrThrow("owner_sub_id")
            val nameCol = c.getColumnIndexOrThrow("name")
            val avCol = c.getColumnIndexOrThrow("avatar_path")
            val embCol = c.getColumnIndexOrThrow("embedding_blob")
            val scoreCol = c.getColumnIndexOrThrow("avatar_score")
            val hidCol = c.getColumnIndexOrThrow("is_hidden")
            val createdCol = c.getColumnIndex("created_at")
            while (c.moveToNext()) {
                val pid = c.getLong(pidCol)
                val memberIds = getMediaIdsForCloudPerson(ownerSubId, pid)
                val memberItems = memberIds.mapNotNull { activeById[it] }
                if (memberItems.isEmpty() && !includeHidden) continue
                result += CloudPersonCluster(
                    personId = pid,
                    ownerSubId = c.getString(subCol),
                    name = if (!c.isNull(nameCol)) c.getString(nameCol) else null,
                    avatarPath = c.getString(avCol),
                    photoCount = memberItems.size,
                    isHidden = c.getInt(hidCol) == 1,
                    items = memberItems,
                    embedding = PersonDao.bytesToFloatArray(c.getBlob(embCol)),
                    avatarScore = c.getFloat(scoreCol),
                    createdAt = if (createdCol != -1 && !c.isNull(createdCol)) c.getLong(createdCol) else 0L
                )
            }
        }
        return result.sortedWith(compareByDescending<CloudPersonCluster> { it.isNamed }.thenByDescending { it.photoCount })
    }

    open fun getPeopleInCloudMedia(ownerSubId: String, cloudMediaId: Long): List<DetectedCloudPersonInMedia> {
        if (!hasLiveDb) return emptyList()
        val list = mutableListOf<DetectedCloudPersonInMedia>()
        val cursor = db.rawQuery(
            """
            SELECT p.person_id, p.owner_sub_id, p.name, p.avatar_path, cip.face_bounds
            FROM cloud_image_people cip
            JOIN cloud_people p ON cip.person_id = p.person_id AND cip.owner_sub_id = p.owner_sub_id
            WHERE cip.owner_sub_id = ? AND cip.cloud_media_id = ? AND p.is_hidden = 0
            ORDER BY (p.name IS NOT NULL AND p.name != '') DESC, p.person_id ASC;
            """.trimIndent(),
            arrayOf(ownerSubId, cloudMediaId.toString())
        )
        cursor.use { c ->
            val pidCol = c.getColumnIndexOrThrow("person_id")
            val subCol = c.getColumnIndexOrThrow("owner_sub_id")
            val nameCol = c.getColumnIndexOrThrow("name")
            val avCol = c.getColumnIndexOrThrow("avatar_path")
            val bndCol = c.getColumnIndexOrThrow("face_bounds")
            while (c.moveToNext()) {
                list += DetectedCloudPersonInMedia(
                    personId = c.getLong(pidCol),
                    ownerSubId = c.getString(subCol),
                    name = if (!c.isNull(nameCol)) c.getString(nameCol) else null,
                    avatarPath = c.getString(avCol),
                    faceBounds = c.getString(bndCol)
                )
            }
        }
        return list
    }

    open fun renameCloudPerson(ownerSubId: String, personId: Long, newName: String?) {
        if (!hasLiveDb) return
        val clean = newName?.trim()?.takeIf { it.isNotEmpty() }
        val cv = ContentValues().apply {
            if (clean != null) put("name", clean) else putNull("name")
            put("updated_at", System.currentTimeMillis())
        }
        db.update("cloud_people", cv, "owner_sub_id = ? AND person_id = ?", arrayOf(ownerSubId, personId.toString()))
    }

    open fun findCloudPersonByNormalizedName(
        ownerSubId: String,
        candidateName: String,
        excludePersonId: Long
    ): CloudPersonCluster? {
        if (!hasLiveDb) return null
        val normalized = candidateName.trim().lowercase()
        if (normalized.isEmpty()) return null
        return findDuplicateNamedCloudCluster(
            clusters = getAllPeopleForAccount(ownerSubId, includeHidden = false),
            candidateName = normalized,
            excludePersonId = excludePersonId
        )
    }

    open fun mergeCloudPeople(ownerSubId: String, sourcePersonId: Long, targetPersonId: Long) {
        if (!hasLiveDb || sourcePersonId == targetPersonId) return
        db.beginTransaction()
        try {
            val cursor = db.rawQuery(
                "SELECT cloud_media_id, face_bounds FROM cloud_image_people WHERE owner_sub_id = ? AND person_id = ?;",
                arrayOf(ownerSubId, sourcePersonId.toString())
            )
            val rows = mutableListOf<Pair<Long, String>>()
            cursor.use { c ->
                while (c.moveToNext()) rows += c.getLong(0) to c.getString(1)
            }
            for ((mediaId, bounds) in rows) {
                val cv = ContentValues().apply {
                    put("owner_sub_id", ownerSubId)
                    put("cloud_media_id", mediaId)
                    put("person_id", targetPersonId)
                    put("face_bounds", bounds)
                }
                db.insertWithOnConflict("cloud_image_people", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
            }
            val srcCreated = runCatching {
                db.rawQuery(
                    "SELECT COALESCE(NULLIF(created_at, 0), updated_at) FROM cloud_people WHERE owner_sub_id = ? AND person_id = ? LIMIT 1;",
                    arrayOf(ownerSubId, sourcePersonId.toString())
                ).use { if (it.moveToFirst()) it.getLong(0) else 0L }
            }.getOrDefault(0L)
            val tgtCreated = runCatching {
                db.rawQuery(
                    "SELECT COALESCE(NULLIF(created_at, 0), updated_at) FROM cloud_people WHERE owner_sub_id = ? AND person_id = ? LIMIT 1;",
                    arrayOf(ownerSubId, targetPersonId.toString())
                ).use { if (it.moveToFirst()) it.getLong(0) else 0L }
            }.getOrDefault(0L)
            db.delete("cloud_image_people", "owner_sub_id = ? AND person_id = ?", arrayOf(ownerSubId, sourcePersonId.toString()))
            db.delete("cloud_people", "owner_sub_id = ? AND person_id = ?", arrayOf(ownerSubId, sourcePersonId.toString()))
            val minCreated = when {
                srcCreated > 0L && tgtCreated > 0L -> minOf(srcCreated, tgtCreated)
                tgtCreated > 0L -> tgtCreated
                else -> srcCreated
            }
            val upd = ContentValues().apply {
                if (minCreated > 0L) put("created_at", minCreated)
                put("updated_at", System.currentTimeMillis())
            }
            db.update("cloud_people", upd, "owner_sub_id = ? AND person_id = ?", arrayOf(ownerSubId, targetPersonId.toString()))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun getMediaIdsForCloudPerson(ownerSubId: String, personId: Long): List<Long> {
        val ids = mutableListOf<Long>()
        val cursor = db.rawQuery(
            """
            SELECT m.id
            FROM cloud_image_people cip
            JOIN cloud_media m ON cip.cloud_media_id = m.id AND cip.owner_sub_id = m.owner_sub_id
            WHERE cip.owner_sub_id = ? AND cip.person_id = ? AND m.is_recycled = 0
            ORDER BY m.create_time_ms DESC;
            """.trimIndent(),
            arrayOf(ownerSubId, personId.toString())
        )
        cursor.use { c ->
            while (c.moveToNext()) ids += c.getLong(0)
        }
        return ids
    }

    open fun getMediaByItemId(ownerSubId: String, mediaItemId: String): CloudMediaEntity? =
        queryMedia(
            selection = "owner_sub_id = ? AND media_item_id = ?",
            args = arrayOf(ownerSubId, mediaItemId)
        ).firstOrNull()

    open fun findBySha256(ownerSubId: String, sha256Hash: String): CloudMediaEntity? {
        if (sha256Hash.isBlank()) return null
        return queryMedia(
            selection = "owner_sub_id = ? AND sha256_hash = ? AND is_recycled = 0",
            args = arrayOf(ownerSubId, sha256Hash)
        ).firstOrNull()
    }

    open fun getMediaBySourceType(ownerSubId: String, sourceType: String): List<CloudMediaEntity> =
        queryMedia(
            selection = "owner_sub_id = ? AND source_type = ? AND is_recycled = 0",
            args = arrayOf(ownerSubId, sourceType)
        )

    private fun queryMedia(
        selection: String,
        args: Array<String>,
        orderBy: String = "create_time_ms DESC, id DESC"
    ): List<CloudMediaEntity> {
        if (!hasLiveDb) return emptyList()
        val list = mutableListOf<CloudMediaEntity>()
        val cursor = db.query(
            "cloud_media",
            null,
            selection,
            args,
            null,
            null,
            orderBy
        )
        cursor.use { c ->
            val idCol = c.getColumnIndexOrThrow("id")
            val subCol = c.getColumnIndexOrThrow("owner_sub_id")
            val itemCol = c.getColumnIndexOrThrow("media_item_id")
            val sesCol = c.getColumnIndexOrThrow("session_id")
            val mimeCol = c.getColumnIndexOrThrow("mime_type")
            val fnCol = c.getColumnIndexOrThrow("filename")
            val tsCol = c.getColumnIndexOrThrow("create_time_ms")
            val wCol = c.getColumnIndexOrThrow("width")
            val hCol = c.getColumnIndexOrThrow("height")
            val durCol = c.getColumnIndexOrThrow("duration_ms")
            val urlCol = c.getColumnIndexOrThrow("cached_base_url")
            val fetchedCol = c.getColumnIndexOrThrow("base_url_fetched_at")
            val albCol = c.getColumnIndexOrThrow("album_name")
            val ssCol = c.getColumnIndexOrThrow("is_screenshot")
            val recCol = c.getColumnIndexOrThrow("is_recycled")
            val recAtCol = c.getColumnIndexOrThrow("recycled_at")
            val favCol = c.getColumnIndex("is_favorite")
            val srcCol = c.getColumnIndex("source_type")
            val vaultCol = c.getColumnIndex("local_vault_path")
            val b2Col = c.getColumnIndex("b2_object_key")
            val thumbCol = c.getColumnIndex("thumb_object_key")
            val shaCol = c.getColumnIndex("sha256_hash")
            val encCol = c.getColumnIndex("is_encrypted")
            val sizeCol = c.getColumnIndex("size_bytes")
            while (c.moveToNext()) {
                val mime = c.getString(mimeCol)
                val filename = c.getString(fnCol)
                list += CloudMediaEntity(
                    id = c.getLong(idCol),
                    ownerSubId = c.getString(subCol),
                    mediaItemId = c.getString(itemCol),
                    sessionId = c.getString(sesCol),
                    mimeType = mime,
                    filename = filename,
                    createTimeMs = c.getLong(tsCol),
                    width = c.getInt(wCol),
                    height = c.getInt(hCol),
                    durationMs = c.getLong(durCol),
                    cachedBaseUrl = c.getString(urlCol),
                    baseUrlFetchedAt = c.getLong(fetchedCol),
                    albumName = if (!c.isNull(albCol)) c.getString(albCol) else null,
                    isScreenshot = c.getInt(ssCol) == 1 || filename.lowercase(Locale.ROOT).contains("screenshot"),
                    isRecycled = c.getInt(recCol) == 1,
                    recycledAt = c.getLong(recAtCol),
                    isFavorite = favCol != -1 && c.getInt(favCol) == 1,
                    sourceType = if (srcCol != -1 && !c.isNull(srcCol)) c.getString(srcCol) else CloudSourceType.GOOGLE_PICKER,
                    localVaultPath = if (vaultCol != -1 && !c.isNull(vaultCol)) c.getString(vaultCol) else "",
                    b2ObjectKey = if (b2Col != -1 && !c.isNull(b2Col)) c.getString(b2Col) else "",
                    thumbObjectKey = if (thumbCol != -1 && !c.isNull(thumbCol)) c.getString(thumbCol) else "",
                    sha256Hash = if (shaCol != -1 && !c.isNull(shaCol)) c.getString(shaCol) else "",
                    isEncrypted = encCol != -1 && c.getInt(encCol) == 1,
                    sizeBytes = if (sizeCol != -1 && !c.isNull(sizeCol)) c.getLong(sizeCol) else 0L
                )
            }
        }
        return list
    }
}
