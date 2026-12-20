package com.example.photo.engine.db.dao

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import java.util.UUID

enum class MomentLayoutStyle {
    HERO_COLLAGE,
    TWO_COLUMN_SPLIT,
    FULL_HERO;

    fun next(): MomentLayoutStyle = when (this) {
        HERO_COLLAGE -> TWO_COLUMN_SPLIT
        TWO_COLUMN_SPLIT -> FULL_HERO
        FULL_HERO -> HERO_COLLAGE
    }

    companion object {
        fun fromRaw(raw: String?): MomentLayoutStyle =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: HERO_COLLAGE
    }
}

data class MomentEntity(
    val momentId: Long = 0L,
    val clusterKey: String,
    val customTitle: String? = null,
    val dateLabel: String,
    val timestamp: Long,
    val isSuggested: Boolean = false,
    val isHidden: Boolean = false,
    val subtitleDateRange: String? = null,
    val layoutStyle: MomentLayoutStyle = MomentLayoutStyle.HERO_COLLAGE,
    val isShared: Boolean = false,
    val shareToken: String? = null,
    val autoAddClusterIds: String = "",
    val notifyNewActivity: Boolean = true,
    val dismissedActivityBanner: Boolean = false,
    val membersCsv: String = "You"
)

data class MomentImageCrossRef(
    val momentId: Long,
    val imageId: Long
)

data class MomentWithImageIds(
    val moment: MomentEntity,
    val imageIds: List<Long>
)

data class MomentActivityRecord(
    val id: Long = 0L,
    val momentId: Long,
    val authorLabel: String,
    val message: String,
    val createdAt: Long
)

/**
 * SQLite DAO managing persisted chronological Moments & Collaborative Highlight Albums
 * (`moments`, `moment_images`, and `moment_activity` tables).
 */
open class MomentDao(private val db: SQLiteDatabase) {

    private val hasLiveDatabase: Boolean
        get() = try {
            db.isOpen
        } catch (_: Throwable) {
            false
        }

    open fun getAllMomentsWithImages(includeHidden: Boolean = false): List<MomentWithImageIds> {
        if (!hasLiveDatabase) return emptyList()
        val moments = mutableListOf<MomentEntity>()
        val whereClause = if (includeHidden) null else "is_hidden = 0"
        db.query(
            "moments",
            arrayOf(
                "moment_id",
                "cluster_key",
                "custom_title",
                "date_label",
                "subtitle_date_range",
                "timestamp",
                "is_suggested",
                "is_hidden",
                "layout_style",
                "is_shared",
                "share_token",
                "auto_add_cluster_ids",
                "notify_new_activity",
                "dismissed_activity_banner",
                "members_csv"
            ),
            whereClause,
            null,
            null,
            null,
            "timestamp DESC, moment_id DESC"
        ).use { c ->
            while (c.moveToNext()) {
                moments.add(
                    MomentEntity(
                        momentId = c.getLong(0),
                        clusterKey = c.getString(1),
                        customTitle = c.getString(2),
                        dateLabel = c.getString(3),
                        subtitleDateRange = if (!c.isNull(4)) c.getString(4) else null,
                        timestamp = c.getLong(5),
                        isSuggested = c.getInt(6) == 1,
                        isHidden = c.getInt(7) == 1,
                        layoutStyle = MomentLayoutStyle.fromRaw(if (!c.isNull(8)) c.getString(8) else null),
                        isShared = c.getInt(9) == 1,
                        shareToken = if (!c.isNull(10)) c.getString(10) else null,
                        autoAddClusterIds = if (!c.isNull(11)) c.getString(11) else "",
                        notifyNewActivity = c.isNull(12) || c.getInt(12) == 1,
                        dismissedActivityBanner = !c.isNull(13) && c.getInt(13) == 1,
                        membersCsv = if (!c.isNull(14) && c.getString(14).isNotBlank()) c.getString(14) else "You"
                    )
                )
            }
        }
        if (moments.isEmpty()) return emptyList()

        val imageMap = LinkedHashMap<Long, MutableList<Long>>()
        db.rawQuery(
            """
            SELECT mi.moment_id, mi.image_id
            FROM moment_images mi
            INNER JOIN images i ON i.id = mi.image_id
            WHERE i.is_hidden = 0 AND i.is_recycled = 0
            ORDER BY i.date_added DESC
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                val mId = c.getLong(0)
                val imgId = c.getLong(1)
                imageMap.getOrPut(mId) { mutableListOf() }.add(imgId)
            }
        }

        return moments.map { entity ->
            MomentWithImageIds(entity, imageMap[entity.momentId].orEmpty())
        }
    }

    open fun getKnownClusterKeys(): Set<String> {
        if (!hasLiveDatabase) return emptySet()
        val keys = HashSet<String>()
        db.query("moments", arrayOf("cluster_key"), null, null, null, null, null).use { c ->
            while (c.moveToNext()) {
                keys.add(c.getString(0))
            }
        }
        return keys
    }

    open fun upsertAutoCluster(entity: MomentEntity, imageIds: List<Long>): Long {
        if (!hasLiveDatabase || imageIds.isEmpty()) return -1L
        var existingId = -1L
        db.query(
            "moments",
            arrayOf("moment_id"),
            "cluster_key = ?",
            arrayOf(entity.clusterKey),
            null,
            null,
            null
        ).use { c ->
            if (c.moveToFirst()) existingId = c.getLong(0)
        }

        if (existingId != -1L) {
            // Preserve user's title / isSuggested / isHidden / layout / share settings, sync new items
            insertCrossRefs(existingId, imageIds)
            return existingId
        }

        val cv = ContentValues().apply {
            put("cluster_key", entity.clusterKey)
            if (entity.customTitle != null) put("custom_title", entity.customTitle) else putNull("custom_title")
            put("date_label", entity.dateLabel)
            if (entity.subtitleDateRange != null) put("subtitle_date_range", entity.subtitleDateRange) else putNull("subtitle_date_range")
            put("timestamp", entity.timestamp)
            put("is_suggested", if (entity.isSuggested) 1 else 0)
            put("is_hidden", if (entity.isHidden) 1 else 0)
            put("layout_style", entity.layoutStyle.name)
            put("is_shared", if (entity.isShared) 1 else 0)
            if (entity.shareToken != null) put("share_token", entity.shareToken) else putNull("share_token")
            put("auto_add_cluster_ids", entity.autoAddClusterIds)
            put("notify_new_activity", if (entity.notifyNewActivity) 1 else 0)
            put("dismissed_activity_banner", if (entity.dismissedActivityBanner) 1 else 0)
            put("members_csv", entity.membersCsv)
        }
        val newId = db.insertWithOnConflict("moments", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
        if (newId > 0L) {
            insertCrossRefs(newId, imageIds)
        }
        return newId
    }

    open fun createCustomMoment(
        title: String?,
        dateLabel: String,
        timestamp: Long,
        imageIds: List<Long>,
        subtitleDateRange: String? = null
    ): Long {
        if (!hasLiveDatabase || imageIds.isEmpty()) return -1L
        val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() }
        val cv = ContentValues().apply {
            put("cluster_key", "manual_${System.currentTimeMillis()}_${imageIds.first()}")
            if (cleanTitle != null) put("custom_title", cleanTitle) else putNull("custom_title")
            put("date_label", dateLabel)
            if (subtitleDateRange != null) put("subtitle_date_range", subtitleDateRange) else putNull("subtitle_date_range")
            put("timestamp", timestamp)
            put("is_suggested", 0)
            put("is_hidden", 0)
            put("layout_style", MomentLayoutStyle.HERO_COLLAGE.name)
        }
        val id = db.insert("moments", null, cv)
        if (id > 0L) {
            insertCrossRefs(id, imageIds)
        }
        return id
    }

    open fun updateTitle(momentId: Long, newTitle: String?) {
        if (!hasLiveDatabase) return
        val clean = newTitle?.trim()?.takeIf { it.isNotEmpty() }
        val cv = ContentValues().apply {
            if (clean != null) put("custom_title", clean) else putNull("custom_title")
        }
        db.update("moments", cv, "moment_id = ?", arrayOf(momentId.toString()))
    }

    open fun updateLayoutStyle(momentId: Long, layoutStyle: MomentLayoutStyle) {
        if (!hasLiveDatabase) return
        val cv = ContentValues().apply {
            put("layout_style", layoutStyle.name)
        }
        db.update("moments", cv, "moment_id = ?", arrayOf(momentId.toString()))
    }

    open fun setSharedState(momentId: Long, isShared: Boolean, shareToken: String? = null) {
        if (!hasLiveDatabase) return
        val effectiveToken = if (isShared) {
            shareToken?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString().replace("-", "").take(12)
        } else {
            shareToken
        }
        val cv = ContentValues().apply {
            put("is_shared", if (isShared) 1 else 0)
            if (effectiveToken != null) put("share_token", effectiveToken) else putNull("share_token")
        }
        db.update("moments", cv, "moment_id = ?", arrayOf(momentId.toString()))
    }

    open fun setAutoAddClusterIds(momentId: Long, clusterIds: Set<Long>) {
        if (!hasLiveDatabase) return
        val serialized = clusterIds.sorted().joinToString(",")
        val cv = ContentValues().apply {
            put("auto_add_cluster_ids", serialized)
        }
        db.update("moments", cv, "moment_id = ?", arrayOf(momentId.toString()))
    }

    open fun setNotifyNewActivity(momentId: Long, enabled: Boolean) {
        if (!hasLiveDatabase) return
        val cv = ContentValues().apply {
            put("notify_new_activity", if (enabled) 1 else 0)
        }
        db.update("moments", cv, "moment_id = ?", arrayOf(momentId.toString()))
    }

    open fun dismissActivityBanner(momentId: Long) {
        if (!hasLiveDatabase) return
        val cv = ContentValues().apply {
            put("dismissed_activity_banner", 1)
        }
        db.update("moments", cv, "moment_id = ?", arrayOf(momentId.toString()))
    }

    open fun updateMembers(momentId: Long, members: List<String>) {
        if (!hasLiveDatabase) return
        val csv = members.map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(",").ifBlank { "You" }
        val cv = ContentValues().apply {
            put("members_csv", csv)
        }
        db.update("moments", cv, "moment_id = ?", arrayOf(momentId.toString()))
    }

    open fun addMomentActivity(momentId: Long, authorLabel: String, message: String): Long {
        if (!hasLiveDatabase || message.isBlank()) return -1L
        val cv = ContentValues().apply {
            put("moment_id", momentId)
            put("author_label", authorLabel.ifBlank { "You" })
            put("message", message.trim())
            put("created_at", System.currentTimeMillis())
        }
        return db.insert("moment_activity", null, cv)
    }

    open fun getMomentActivities(momentId: Long): List<MomentActivityRecord> {
        if (!hasLiveDatabase) return emptyList()
        val list = mutableListOf<MomentActivityRecord>()
        try {
            db.query(
                "moment_activity",
                arrayOf("id", "moment_id", "author_label", "message", "created_at"),
                "moment_id = ?",
                arrayOf(momentId.toString()),
                null,
                null,
                "created_at DESC"
            ).use { c ->
                while (c.moveToNext()) {
                    list += MomentActivityRecord(
                        id = c.getLong(0),
                        momentId = c.getLong(1),
                        authorLabel = c.getString(2),
                        message = c.getString(3),
                        createdAt = c.getLong(4)
                    )
                }
            }
        } catch (_: Exception) {}
        return list
    }

    open fun promoteSuggestion(momentId: Long) {
        if (!hasLiveDatabase) return
        val cv = ContentValues().apply { put("is_suggested", 0) }
        db.update("moments", cv, "moment_id = ?", arrayOf(momentId.toString()))
    }

    open fun hideMoment(momentId: Long) {
        if (!hasLiveDatabase) return
        val cv = ContentValues().apply { put("is_hidden", 1) }
        db.update("moments", cv, "moment_id = ?", arrayOf(momentId.toString()))
    }

    open fun setMomentImages(momentId: Long, imageIds: List<Long>) {
        if (!hasLiveDatabase) return
        db.beginTransaction()
        try {
            db.delete("moment_images", "moment_id = ?", arrayOf(momentId.toString()))
            insertCrossRefs(momentId, imageIds)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    open fun appendMomentImages(momentId: Long, imageIds: List<Long>) {
        if (!hasLiveDatabase || imageIds.isEmpty()) return
        insertCrossRefs(momentId, imageIds)
    }

    private fun insertCrossRefs(momentId: Long, imageIds: List<Long>) {
        for (imageId in imageIds.distinct()) {
            val refCv = ContentValues().apply {
                put("moment_id", momentId)
                put("image_id", imageId)
            }
            db.insertWithOnConflict("moment_images", null, refCv, SQLiteDatabase.CONFLICT_IGNORE)
        }
    }
}
