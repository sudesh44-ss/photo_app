package com.example.photo.engine.db.dao

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import com.example.photo.engine.ai.ClusterGenderVoteState
import com.example.photo.engine.ai.ClusterMatchCandidate
import com.example.photo.engine.ai.FaceClusterUpgradePreserver
import com.example.photo.engine.ai.FaceGender
import com.example.photo.engine.ai.FaceGenderClassifier
import com.example.photo.engine.ai.FacePoseBucket
import com.example.photo.engine.ai.PoseAnchor
import com.example.photo.engine.ai.PreservedPersonMetadata
import java.nio.ByteBuffer
import java.nio.ByteOrder

enum class MemoryPreference {
    DEFAULT,
    SHOW_MORE,
    SHOW_LESS,
    BLOCKED;

    companion object {
        fun fromRaw(raw: String?, legacyHidden: Boolean = false): MemoryPreference {
            val matched = entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) }
            if (matched != null) return matched
            return if (legacyHidden) BLOCKED else DEFAULT
        }
    }
}

data class LinkedFaceDiagnostic(
    val personId: Long,
    val faceBounds: String,
    val confidencePercent: Int = 0,
    val runnerUpClusterId: Long? = null,
    val runnerUpConfidencePercent: Int = 0,
    val isUserVerified: Boolean = false,
    val calibrationBreakdownJson: String = ""
)

data class LowConfidenceFaceNudge(
    val imageId: Long,
    val personId: Long,
    val personName: String?,
    val avatarPath: String?,
    val faceBounds: String,
    val confidencePercent: Int,
    val isUserVerified: Boolean = false,
    val isNudgeDismissed: Boolean = false
)

data class PersonEntity(
    val personId: Long = 0L,
    val name: String? = null,
    val avatarPath: String,
    val embeddingBlob: ByteArray,
    val avatarScore: Float = 0f,
    val isHidden: Boolean = false,
    val customSortOrder: Int = Int.MAX_VALUE,
    val customFeatureMediaUri: String? = null,
    val hideFromMemories: Boolean = false,
    val memoryPreference: MemoryPreference = if (hideFromMemories) MemoryPreference.BLOCKED else MemoryPreference.DEFAULT,
    val gender: FaceGender = FaceGender.UNKNOWN,
    val maleVotes: Int = 0,
    val femaleVotes: Int = 0,
    val isGenderManualOverride: Boolean = false,
    val isCurrentUser: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun isWithinThreeDays(nowMillis: Long = System.currentTimeMillis()): Boolean =
        com.example.photo.data.isFaceClusterWithinThreeDays(createdAt = createdAt, nowMillis = nowMillis)
}

data class ImagePersonCrossRef(
    val imageId: Long,
    val personId: Long,
    val faceBounds: String
)

data class PersonWithCount(
    val personId: Long,
    val name: String?,
    val avatarPath: String,
    val photoCount: Int,
    val isHidden: Boolean,
    val updatedAt: Long,
    val embedding: FloatArray,
    val avatarScore: Float = 0f,
    val customSortOrder: Int = Int.MAX_VALUE,
    val customFeatureMediaUri: String? = null,
    val hideFromMemories: Boolean = false,
    val memoryPreference: MemoryPreference = if (hideFromMemories) MemoryPreference.BLOCKED else MemoryPreference.DEFAULT,
    val gender: FaceGender = FaceGender.UNKNOWN,
    val maleVotes: Int = 0,
    val femaleVotes: Int = 0,
    val isGenderManualOverride: Boolean = false,
    val isCurrentUser: Boolean = false,
    val createdAt: Long = 0L
)

data class DetectedPersonInImage(
    val personId: Long,
    val name: String?,
    val avatarPath: String,
    val faceBounds: String
)

data class FaceReviewSuggestionRecord(
    val id: Long,
    val sourcePersonId: Long,
    val targetPersonId: Long,
    val similarity: Float,
    val margin: Float,
    val status: String
)

data class FaceClusterSimilarityDiagnostics(
    val clusterCount: Int = 0,
    val totalLinkedFaces: Int = 0,
    val avgIntraClusterSimilarity: Float = 0f,
    val avgInterClusterSimilarity: Float = 0f,
    val minIntraClusterSimilarity: Float = 0f,
    val maxInterClusterSimilarity: Float = 0f,
    val hasCollapseWarning: Boolean = false
)

/**
 * SQLite DAO managing on-device face clusters (`people`), `image_people` cross-references,
 * and incremental face scan tracking.
 */
open class PersonDao(private val db: SQLiteDatabase) {

    private val hasLiveDatabase: Boolean
        get() = try {
            db.isOpen
        } catch (_: Throwable) {
            false
        }

    open fun insertPerson(entity: PersonEntity): Long {
        if (!hasLiveDatabase) return -1L
        val cv = ContentValues().apply {
            if (entity.name != null) put("name", entity.name.trim()) else putNull("name")
            put("avatar_path", entity.avatarPath)
            put("embedding_blob", entity.embeddingBlob)
            put("avatar_score", entity.avatarScore)
            put("is_hidden", if (entity.isHidden) 1 else 0)
            put("custom_sort_order", entity.customSortOrder)
            if (!entity.customFeatureMediaUri.isNullOrBlank()) {
                put("custom_feature_media_uri", entity.customFeatureMediaUri)
            } else {
                putNull("custom_feature_media_uri")
            }
            val effectiveHide = entity.hideFromMemories ||
                entity.memoryPreference == MemoryPreference.BLOCKED ||
                entity.memoryPreference == MemoryPreference.SHOW_LESS
            val effectivePref = if (entity.hideFromMemories && entity.memoryPreference == MemoryPreference.DEFAULT) {
                MemoryPreference.BLOCKED
            } else {
                entity.memoryPreference
            }
            put("hide_from_memories", if (effectiveHide) 1 else 0)
            put("memory_preference", effectivePref.name)
            put("gender", entity.gender.name)
            put("male_votes", entity.maleVotes)
            put("female_votes", entity.femaleVotes)
            put("gender_manual_override", if (entity.isGenderManualOverride) 1 else 0)
            put("is_current_user", if (entity.isCurrentUser) 1 else 0)
            put("created_at", if (entity.createdAt > 0L) entity.createdAt else System.currentTimeMillis())
            put("updated_at", entity.updatedAt)
        }
        return db.insert("people", null, cv)
    }

    /**
     * Atomically assigns at most one cluster as `My Face` (`is_current_user = 1`),
     * clearing any previous assignment, or unpins all if `personId == null`.
     */
    open fun setCurrentUserPerson(personId: Long?): Boolean {
        if (!hasLiveDatabase) return false
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            val clearCv = ContentValues().apply {
                put("is_current_user", 0)
            }
            db.update("people", clearCv, "is_current_user != 0", null)
            var matched = true
            if (personId != null && personId > 0L) {
                val setCv = ContentValues().apply {
                    put("is_current_user", 1)
                    put("is_hidden", 0)
                    put("updated_at", now)
                }
                val rows = db.update("people", setCv, "person_id = ?", arrayOf(personId.toString()))
                matched = rows > 0
            }
            db.setTransactionSuccessful()
            return matched
        } catch (_: Exception) {
            return false
        } finally {
            db.endTransaction()
        }
    }

    open fun updatePersonAvatarAndEmbedding(
        personId: Long,
        embedding: FloatArray,
        avatarPath: String? = null,
        avatarScore: Float? = null,
        gender: FaceGender? = null,
        maleVotes: Int? = null,
        femaleVotes: Int? = null
    ) {
        if (!hasLiveDatabase) return
        val cv = ContentValues().apply {
            put("embedding_blob", floatArrayToBytes(embedding))
            if (!avatarPath.isNullOrBlank()) {
                put("avatar_path", avatarPath)
            }
            if (avatarScore != null) {
                put("avatar_score", avatarScore)
            }
            if (gender != null) {
                put("gender", gender.name)
            }
            if (maleVotes != null) {
                put("male_votes", maleVotes)
            }
            if (femaleVotes != null) {
                put("female_votes", femaleVotes)
            }
            put("updated_at", System.currentTimeMillis())
        }
        db.update("people", cv, "person_id = ?", arrayOf(personId.toString()))
    }

    open fun setPersonGenderManual(personId: Long, gender: FaceGender) {
        if (!hasLiveDatabase) return
        val cv = ContentValues().apply {
            put("gender", gender.name)
            put("gender_manual_override", 1)
            put("updated_at", System.currentTimeMillis())
        }
        db.update("people", cv, "person_id = ?", arrayOf(personId.toString()))
    }

    private fun buildImagePeopleContentValues(
        imageId: Long,
        personId: Long,
        faceBounds: String,
        confidencePercent: Int,
        runnerUpClusterId: Long?,
        runnerUpConfidencePercent: Int,
        isUserVerified: Boolean,
        calibrationBreakdownJson: String,
        qualityScore: Float = 0f,
        yawAngle: Float = 0f,
        isAnchor: Boolean = false
    ): ContentValues = ContentValues().apply {
        put("image_id", imageId)
        put("person_id", personId)
        put("face_bounds", faceBounds)
        put("confidence_percent", confidencePercent.coerceIn(0, 100))
        if (runnerUpClusterId != null) {
            put("runner_up_cluster_id", runnerUpClusterId)
        } else {
            putNull("runner_up_cluster_id")
        }
        put("runner_up_confidence_percent", runnerUpConfidencePercent.coerceIn(0, 100))
        put("is_user_verified", if (isUserVerified) 1 else 0)
        put("calibration_breakdown", calibrationBreakdownJson)
        put("quality_score", qualityScore)
        put("yaw_angle", yawAngle)
        put("is_anchor", if (isAnchor) 1 else 0)
        if (isUserVerified) {
            put("nudge_dismissed", 1)
        }
    }

    open fun linkImageToPerson(
        imageId: Long,
        personId: Long,
        faceBounds: String,
        confidencePercent: Int = 0,
        runnerUpClusterId: Long? = null,
        runnerUpConfidencePercent: Int = 0,
        isUserVerified: Boolean = false,
        calibrationBreakdownJson: String = "",
        qualityScore: Float = 0f,
        yawAngle: Float = 0f,
        isAnchor: Boolean = false
    ) {
        if (!hasLiveDatabase) return
        val cv = buildImagePeopleContentValues(
            imageId = imageId,
            personId = personId,
            faceBounds = faceBounds,
            confidencePercent = confidencePercent,
            runnerUpClusterId = runnerUpClusterId,
            runnerUpConfidencePercent = runnerUpConfidencePercent,
            isUserVerified = isUserVerified,
            calibrationBreakdownJson = calibrationBreakdownJson,
            qualityScore = qualityScore,
            yawAngle = yawAngle,
            isAnchor = isAnchor
        )
        try {
            db.insertWithOnConflict("image_people", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        } catch (e: Exception) {
            android.util.Log.w("PersonDao", "linkImageToPerson failed for image=$imageId person=$personId: ${e.message}")
            throw e
        }
    }

    open fun recordRejectedMatch(
        imageId: Long,
        faceBounds: String,
        rejectedClusterId: Long
    ) {
        if (!hasLiveDatabase) return
        try {
            val cv = ContentValues().apply {
                put("image_id", imageId)
                put("face_bounds", faceBounds)
                put("rejected_cluster_id", rejectedClusterId)
                put("rejected_at", System.currentTimeMillis())
            }
            db.insertWithOnConflict("rejected_matches", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
        } catch (_: Exception) {}
    }

    open fun getRejectedClusterIdsForImage(imageId: Long): Set<Long> {
        if (!hasLiveDatabase) return emptySet()
        val ids = HashSet<Long>()
        try {
            db.rawQuery(
                "SELECT DISTINCT rejected_cluster_id FROM rejected_matches WHERE image_id = ?;",
                arrayOf(imageId.toString())
            ).use { c ->
                while (c.moveToNext()) {
                    ids.add(c.getLong(0))
                }
            }
        } catch (_: Exception) {}
        return ids
    }

    open fun getEventWindowClusterIds(
        capturedAtMs: Long,
        windowMs: Long = 900_000L
    ): Set<Long> {
        if (!hasLiveDatabase || capturedAtMs <= 0L) return emptySet()
        val ids = HashSet<Long>()
        val low = capturedAtMs - windowMs
        val high = capturedAtMs + windowMs
        try {
            db.rawQuery(
                """
                SELECT DISTINCT ip.person_id
                FROM image_people ip
                INNER JOIN images i ON ip.image_id = i.id
                WHERE i.is_recycled = 0
                  AND COALESCE(i.original_date_taken, i.date_added) BETWEEN ? AND ?;
                """.trimIndent(),
                arrayOf(low.toString(), high.toString())
            ).use { c ->
                while (c.moveToNext()) {
                    ids.add(c.getLong(0))
                }
            }
        } catch (_: Exception) {}
        return ids
    }

    open fun clearUnverifiedLinksForSafeReindex(): Int {
        if (!hasLiveDatabase) return 0
        return try {
            val removed = db.delete("image_people", "COALESCE(is_user_verified, 0) = 0", null)
            // Keep verified links + named clusters + rejected_matches intact; clear unverified scan history to re-score
            db.execSQL(
                """
                DELETE FROM face_scan_history
                WHERE image_id NOT IN (
                    SELECT DISTINCT image_id FROM image_people WHERE COALESCE(is_user_verified, 0) = 1
                );
                """.trimIndent()
            )
            removed
        } catch (_: Exception) {
            0
        }
    }

    open fun getLinkedPersonIdsForImage(imageId: Long): Set<Long> {
        if (!hasLiveDatabase) return emptySet()
        val ids = HashSet<Long>()
        val cursor = db.rawQuery(
            "SELECT person_id FROM image_people WHERE image_id = ?;",
            arrayOf(imageId.toString())
        )
        cursor.use { c ->
            while (c.moveToNext()) {
                ids.add(c.getLong(0))
            }
        }
        return ids
    }

    open fun updatePersonName(personId: Long, newName: String?) {
        if (!hasLiveDatabase) return
        val trimmed = newName?.trim()?.takeIf { it.isNotEmpty() }
        var existingName: String? = null
        var existingOrder = Int.MAX_VALUE
        db.rawQuery(
            "SELECT name, custom_sort_order FROM people WHERE person_id = ? LIMIT 1;",
            arrayOf(personId.toString())
        ).use { c ->
            if (c.moveToFirst()) {
                existingName = if (!c.isNull(0)) c.getString(0) else null
                existingOrder = c.getInt(1)
            }
        }
        val cv = ContentValues().apply {
            if (trimmed != null) {
                put("name", trimmed)
                if (existingName.isNullOrBlank() || existingOrder == Int.MAX_VALUE) {
                    val maxOrder = db.rawQuery(
                        "SELECT COALESCE(MAX(custom_sort_order), -1) FROM people WHERE name IS NOT NULL AND TRIM(name) != '' AND custom_sort_order < ?;",
                        arrayOf(Int.MAX_VALUE.toString())
                    ).use { c -> if (c.moveToFirst()) c.getInt(0) else -1 }
                    put("custom_sort_order", maxOrder + 1)
                }
            } else {
                putNull("name")
                put("custom_sort_order", Int.MAX_VALUE)
            }
            put("updated_at", System.currentTimeMillis())
        }
        db.update("people", cv, "person_id = ?", arrayOf(personId.toString()))
    }

    open fun updateSortOrders(orderedNamedPersonIds: List<Long>) {
        if (!hasLiveDatabase || orderedNamedPersonIds.isEmpty()) return
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            orderedNamedPersonIds.forEachIndexed { idx, pid ->
                val cv = ContentValues().apply {
                    put("custom_sort_order", idx)
                    put("updated_at", now)
                }
                db.update("people", cv, "person_id = ?", arrayOf(pid.toString()))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    open fun persistClusterOrder(orderedClusterIds: List<Long>) {
        updateSortOrders(orderedClusterIds)
    }

    open fun updateClusterName(clusterId: Long, name: String?) {
        updatePersonName(clusterId, name)
    }

    open fun updateFeaturePhoto(clusterId: Long, mediaUri: String?) {
        if (!hasLiveDatabase) return
        val cv = ContentValues().apply {
            val clean = mediaUri?.trim()?.takeIf { it.isNotEmpty() }
            if (clean != null) put("custom_feature_media_uri", clean) else putNull("custom_feature_media_uri")
            put("updated_at", System.currentTimeMillis())
        }
        db.update("people", cv, "person_id = ?", arrayOf(clusterId.toString()))
    }

    open fun setHideFromMemories(clusterId: Long, hidden: Boolean) {
        if (!hasLiveDatabase) return
        val nextPref = if (hidden) MemoryPreference.BLOCKED else MemoryPreference.DEFAULT
        updateMemoryPreference(listOf(clusterId), nextPref)
    }

    open fun updateMemoryPreference(clusterIds: List<Long>, pref: MemoryPreference) {
        if (!hasLiveDatabase || clusterIds.isEmpty()) return
        val hideFlag = if (pref == MemoryPreference.BLOCKED || pref == MemoryPreference.SHOW_LESS) 1 else 0
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            val placeholders = clusterIds.joinToString(",") { "?" }
            val args = arrayOf(pref.name, hideFlag.toString(), now.toString()) +
                clusterIds.map { it.toString() }.toTypedArray()
            db.execSQL(
                "UPDATE people SET memory_preference = ?, hide_from_memories = ?, updated_at = ? WHERE person_id IN ($placeholders);",
                args
            )
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    open fun getImageFaceMemoryPreferences(): Map<Long, List<MemoryPreference>> {
        if (!hasLiveDatabase) return emptyMap()
        val map = LinkedHashMap<Long, MutableList<MemoryPreference>>()
        try {
            db.rawQuery(
                """
                SELECT ip.image_id, p.memory_preference, p.hide_from_memories
                FROM image_people ip
                JOIN people p ON p.person_id = ip.person_id
                WHERE p.is_hidden = 0;
                """.trimIndent(),
                null
            ).use { c ->
                while (c.moveToNext()) {
                    val imageId = c.getLong(0)
                    val pref = MemoryPreference.fromRaw(
                        raw = if (!c.isNull(1)) c.getString(1) else null,
                        legacyHidden = c.getInt(2) == 1
                    )
                    map.getOrPut(imageId) { mutableListOf() }.add(pref)
                }
            }
        } catch (_: Exception) {}
        return map
    }

    open fun removeMediaFromCluster(clusterId: Long, mediaIds: List<Long>): List<Pair<Long, String>> {
        if (!hasLiveDatabase || mediaIds.isEmpty()) return emptyList()
        val captured = mutableListOf<Pair<Long, String>>()
        db.beginTransaction()
        try {
            val placeholders = mediaIds.joinToString(",") { "?" }
            val args = arrayOf(clusterId.toString()) + mediaIds.map { it.toString() }.toTypedArray()
            db.rawQuery(
                "SELECT image_id, face_bounds FROM image_people WHERE person_id = ? AND image_id IN ($placeholders);",
                args
            ).use { c ->
                while (c.moveToNext()) {
                    captured.add(c.getLong(0) to c.getString(1).orEmpty())
                }
            }
            db.delete(
                "image_people",
                "person_id = ? AND image_id IN ($placeholders)",
                args
            )
            db.delete(
                "face_exemplars",
                "person_id = ? AND image_id IN ($placeholders)",
                args
            )
            // Persist negative constraint so subsequent re-scans do not pull rejected faces back in
            val nowMs = System.currentTimeMillis()
            for ((imgId, bounds) in captured) {
                val rejCv = ContentValues().apply {
                    put("image_id", imgId)
                    put("face_bounds", bounds)
                    put("rejected_cluster_id", clusterId)
                    put("rejected_at", nowMs)
                }
                db.insertWithOnConflict("rejected_matches", null, rejCv, SQLiteDatabase.CONFLICT_IGNORE)
            }
            val remaining = db.rawQuery(
                "SELECT COUNT(*) FROM image_people WHERE person_id = ?;",
                arrayOf(clusterId.toString())
            ).use { if (it.moveToNext()) it.getInt(0) else 0 }
            if (remaining == 0) {
                db.delete("people", "person_id = ?", arrayOf(clusterId.toString()))
            } else {
                // Recompute centroid strictly from remaining exemplars so ejected outsiders leave zero drift
                val remVecs = mutableListOf<FloatArray>()
                db.rawQuery(
                    "SELECT embedding_blob FROM face_exemplars WHERE person_id = ? ORDER BY quality_score DESC;",
                    arrayOf(clusterId.toString())
                ).use { c ->
                    while (c.moveToNext()) {
                        val blob = c.getBlob(0)
                        if (blob != null && blob.isNotEmpty()) {
                            val vec = bytesToFloatArray(blob)
                            if (vec.isNotEmpty()) remVecs += vec
                        }
                    }
                }
                val recomputedCentroid = recomputeMeanL2Centroid(remVecs)
                val upd = ContentValues().apply {
                    put("updated_at", nowMs)
                    if (recomputedCentroid.isNotEmpty()) {
                        put("embedding_blob", floatArrayToBytes(recomputedCentroid))
                    }
                }
                db.update("people", upd, "person_id = ?", arrayOf(clusterId.toString()))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return captured
    }

    open fun restoreMediaToCluster(clusterId: Long, links: List<Pair<Long, String>>) {
        if (!hasLiveDatabase || links.isEmpty()) return
        db.beginTransaction()
        try {
            for ((imgId, bounds) in links) {
                val cv = ContentValues().apply {
                    put("image_id", imgId)
                    put("person_id", clusterId)
                    put("face_bounds", bounds)
                }
                db.insertWithOnConflict("image_people", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            val upd = ContentValues().apply { put("updated_at", System.currentTimeMillis()) }
            db.update("people", upd, "person_id = ?", arrayOf(clusterId.toString()))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    open fun getHiddenFromMemoriesImageIds(): Set<Long> {
        if (!hasLiveDatabase) return emptySet()
        val ids = HashSet<Long>()
        try {
            db.rawQuery(
                """
                SELECT DISTINCT ip.image_id
                FROM image_people ip
                JOIN people p ON p.person_id = ip.person_id
                WHERE p.hide_from_memories = 1;
                """.trimIndent(),
                null
            ).use { c ->
                while (c.moveToNext()) ids.add(c.getLong(0))
            }
        } catch (_: Exception) {}
        return ids
    }

    open fun findSimilarUnnamedClusters(
        targetPersonId: Long,
        minSimilarity: Float = 0.50f,
        maxSimilarity: Float = 0.6499f
    ): List<Pair<Long, Float>> {
        if (!hasLiveDatabase) return emptyList()
        val all = getAllPeopleForMatching()
        val target = all.firstOrNull { it.personId == targetPersonId } ?: return emptyList()
        val exemplars = getTopExemplarsByPerson(com.example.photo.engine.ai.HighPrecisionFaceEngine.TOP_EXEMPLARS_PER_PERSON)
        val targetVecs = (listOf(target.embedding) + exemplars[targetPersonId].orEmpty())
            .filter { it.isNotEmpty() }
        if (targetVecs.isEmpty()) return emptyList()

        val matches = mutableListOf<Pair<Long, Float>>()
        for (cand in all) {
            if (cand.personId == targetPersonId || cand.isHidden) continue
            if (!cand.name.isNullOrBlank()) continue
            val candVecs = (listOf(cand.embedding) + exemplars[cand.personId].orEmpty())
                .filter { it.isNotEmpty() }
            var bestSim = -1f
            for (tv in targetVecs) {
                for (cv in candVecs) {
                    if (tv.size == cv.size) {
                        val s = com.example.photo.engine.ai.HighPrecisionFaceEngine.cosineSimilarity(tv, cv)
                        if (s > bestSim) bestSim = s
                    }
                }
            }
            if (bestSim in minSimilarity..maxSimilarity) {
                matches.add(cand.personId to bestSim)
            }
        }
        return matches.sortedByDescending { it.second }
    }

    open fun setPersonHidden(personId: Long, isHidden: Boolean) {
        if (!hasLiveDatabase) return
        val cv = ContentValues().apply {
            put("is_hidden", if (isHidden) 1 else 0)
            put("updated_at", System.currentTimeMillis())
        }
        db.update("people", cv, "person_id = ?", arrayOf(personId.toString()))
    }

    open fun removeImageFromPerson(imageId: Long, personId: Long) {
        if (!hasLiveDatabase) return
        db.delete(
            "image_people",
            "image_id = ? AND person_id = ?",
            arrayOf(imageId.toString(), personId.toString())
        )
        // Clean up empty clusters that have no remaining linked photos
        val countCursor = db.rawQuery(
            "SELECT COUNT(*) FROM image_people WHERE person_id = ?;",
            arrayOf(personId.toString())
        )
        val remaining = countCursor.use { if (it.moveToNext()) it.getInt(0) else 0 }
        if (remaining == 0) {
            db.delete("people", "person_id = ?", arrayOf(personId.toString()))
        }
    }

    /**
     * Reassigns a single face link on [imageId] cleanly from [oldPersonId] to [newPersonId]
     * (or removes it completely when [newPersonId] is null for "Not a person / Ignore").
     */
    open fun reassignImageFace(
        imageId: Long,
        oldPersonId: Long?,
        newPersonId: Long?,
        faceBoundsJson: String,
        confidencePercent: Int = 100,
        runnerUpClusterId: Long? = null,
        runnerUpConfidencePercent: Int = 0,
        isUserVerified: Boolean = true,
        calibrationBreakdownJson: String = ""
    ) {
        if (!hasLiveDatabase) return
        db.beginTransaction()
        try {
            if (oldPersonId != null && oldPersonId != newPersonId) {
                try {
                    val rejCv = ContentValues().apply {
                        put("image_id", imageId)
                        put("face_bounds", faceBoundsJson)
                        put("rejected_cluster_id", oldPersonId)
                        put("rejected_at", System.currentTimeMillis())
                    }
                    db.insertWithOnConflict("rejected_matches", null, rejCv, SQLiteDatabase.CONFLICT_IGNORE)
                } catch (_: Exception) {}
                db.delete(
                    "image_people",
                    "image_id = ? AND person_id = ?",
                    arrayOf(imageId.toString(), oldPersonId.toString())
                )
                db.delete(
                    "face_exemplars",
                    "person_id = ? AND image_id = ?",
                    arrayOf(oldPersonId.toString(), imageId.toString())
                )
                val remainCount = db.rawQuery(
                    "SELECT COUNT(*) FROM image_people WHERE person_id = ?;",
                    arrayOf(oldPersonId.toString())
                ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
                if (remainCount == 0) {
                    db.delete("people", "person_id = ?", arrayOf(oldPersonId.toString()))
                }
            }
            if (newPersonId != null) {
                val cv = buildImagePeopleContentValues(
                    imageId = imageId,
                    personId = newPersonId,
                    faceBounds = faceBoundsJson,
                    confidencePercent = if (isUserVerified) 100 else confidencePercent,
                    runnerUpClusterId = runnerUpClusterId,
                    runnerUpConfidencePercent = runnerUpConfidencePercent,
                    isUserVerified = isUserVerified,
                    calibrationBreakdownJson = calibrationBreakdownJson
                )
                db.insertWithOnConflict("image_people", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                val upd = ContentValues().apply {
                    put("updated_at", System.currentTimeMillis())
                }
                db.update("people", upd, "person_id = ?", arrayOf(newPersonId.toString()))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    open fun findVisiblePersonByNormalizedName(
        candidateName: String,
        excludePersonId: Long
    ): PersonWithCount? {
        if (!hasLiveDatabase) return null
        val normalized = candidateName.trim().lowercase()
        if (normalized.isEmpty()) return null
        val query = """
            SELECT p.person_id, p.name, p.avatar_path, p.embedding_blob, p.avatar_score, p.is_hidden, p.custom_sort_order, p.custom_feature_media_uri, p.hide_from_memories, p.memory_preference, p.gender, p.male_votes, p.female_votes, p.gender_manual_override, p.is_current_user, COALESCE(NULLIF(p.created_at, 0), p.updated_at) AS created_at, p.updated_at,
                   COUNT(DISTINCT ip.image_id) AS photo_count
            FROM people p
            LEFT JOIN image_people ip ON p.person_id = ip.person_id
            WHERE p.person_id != ?
              AND p.is_hidden = 0
              AND p.name IS NOT NULL
              AND TRIM(LOWER(p.name)) = ?
            GROUP BY p.person_id
            LIMIT 1;
        """.trimIndent()
        return readPeopleRows(query, arrayOf(excludePersonId.toString(), normalized)).firstOrNull()
    }

    open fun mergePeople(sourcePersonId: Long, targetPersonId: Long) {
        if (!hasLiveDatabase || sourcePersonId == targetPersonId) return
        db.beginTransaction()
        try {
            val cursor = db.rawQuery(
                "SELECT image_id, face_bounds FROM image_people WHERE person_id = ?;",
                arrayOf(sourcePersonId.toString())
            )
            val rows = mutableListOf<Pair<Long, String>>()
            cursor.use { c ->
                val imgCol = c.getColumnIndexOrThrow("image_id")
                val boundsCol = c.getColumnIndexOrThrow("face_bounds")
                while (c.moveToNext()) {
                    rows.add(c.getLong(imgCol) to c.getString(boundsCol))
                }
            }
            for ((imgId, bounds) in rows) {
                val cv = ContentValues().apply {
                    put("image_id", imgId)
                    put("person_id", targetPersonId)
                    put("face_bounds", bounds)
                }
                db.insertWithOnConflict("image_people", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
            }
            db.delete("image_people", "person_id = ?", arrayOf(sourcePersonId.toString()))
            try {
                val existingTargetExemplars = db.rawQuery(
                    "SELECT COUNT(*) FROM face_exemplars WHERE person_id = ?;",
                    arrayOf(targetPersonId.toString())
                ).use { if (it.moveToFirst()) it.getInt(0) else 0 }
                val remainingCap = (8 - existingTargetExemplars).coerceIn(0, 2)
                if (remainingCap > 0) {
                    db.execSQL(
                        "INSERT OR IGNORE INTO face_exemplars (person_id, image_id, embedding_blob, quality_score, pose_bucket, yaw_deg, created_at) " +
                            "SELECT ?, image_id, embedding_blob, quality_score, COALESCE(pose_bucket, 'FRONT'), COALESCE(yaw_deg, 0), created_at FROM face_exemplars WHERE person_id = ? ORDER BY quality_score DESC LIMIT ?;",
                        arrayOf(targetPersonId.toString(), sourcePersonId.toString(), remainingCap.toString())
                    )
                }
                db.delete("face_exemplars", "person_id = ?", arrayOf(sourcePersonId.toString()))
                db.delete(
                    "face_review_suggestions",
                    "source_person_id = ? OR target_person_id = ?",
                    arrayOf(sourcePersonId.toString(), sourcePersonId.toString())
                )
            } catch (_: Exception) {}
            var srcMale = 0
            var srcFemale = 0
            var srcCreatedAt = 0L
            var srcIsCurrentUser = false
            try {
                db.rawQuery(
                    "SELECT male_votes, female_votes, COALESCE(NULLIF(created_at, 0), updated_at), COALESCE(is_current_user, 0) FROM people WHERE person_id = ? LIMIT 1;",
                    arrayOf(sourcePersonId.toString())
                ).use { sc ->
                    if (sc.moveToFirst()) {
                        srcMale = sc.getInt(0)
                        srcFemale = sc.getInt(1)
                        srcCreatedAt = sc.getLong(2)
                        srcIsCurrentUser = sc.getInt(3) == 1
                    }
                }
            } catch (_: Exception) {}
            db.delete("people", "person_id = ?", arrayOf(sourcePersonId.toString()))
            val upd = ContentValues().apply {
                put("updated_at", System.currentTimeMillis())
                if (srcIsCurrentUser) {
                    put("is_current_user", 1)
                }
            }
            try {
                db.rawQuery(
                    "SELECT gender, male_votes, female_votes, gender_manual_override, COALESCE(NULLIF(created_at, 0), updated_at) FROM people WHERE person_id = ? LIMIT 1;",
                    arrayOf(targetPersonId.toString())
                ).use { tc ->
                    if (tc.moveToFirst()) {
                        val curGender = FaceGender.fromRaw(tc.getString(0))
                        val combinedMale = tc.getInt(1) + srcMale
                        val combinedFemale = tc.getInt(2) + srcFemale
                        val manual = tc.getInt(3) == 1
                        val targetCreatedAt = tc.getLong(4)
                        val minCreatedAt = when {
                            targetCreatedAt > 0L && srcCreatedAt > 0L -> minOf(targetCreatedAt, srcCreatedAt)
                            targetCreatedAt > 0L -> targetCreatedAt
                            else -> srcCreatedAt
                        }
                        if (minCreatedAt > 0L) {
                            upd.put("created_at", minCreatedAt)
                        }
                        upd.put("male_votes", combinedMale)
                        upd.put("female_votes", combinedFemale)
                        if (!manual) {
                            val nextGender = when {
                                combinedMale > combinedFemale -> FaceGender.MALE
                                combinedFemale > combinedMale -> FaceGender.FEMALE
                                else -> curGender
                            }
                            upd.put("gender", nextGender.name)
                        }
                    }
                }
            } catch (_: Exception) {}
            db.update("people", upd, "person_id = ?", arrayOf(targetPersonId.toString()))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    open fun getAllVisiblePeople(): List<PersonWithCount> {
        if (!hasLiveDatabase) return emptyList()
        val query = """
            SELECT p.person_id, p.name, p.avatar_path, p.embedding_blob, p.avatar_score, p.is_hidden, p.custom_sort_order, p.custom_feature_media_uri, p.hide_from_memories, p.memory_preference, p.gender, p.male_votes, p.female_votes, p.gender_manual_override, p.is_current_user, COALESCE(NULLIF(p.created_at, 0), p.updated_at) AS created_at, p.updated_at,
                   COUNT(DISTINCT ip.image_id) AS photo_count
            FROM people p
            LEFT JOIN image_people ip ON p.person_id = ip.person_id
            LEFT JOIN images i ON ip.image_id = i.id
            WHERE p.is_hidden = 0
              AND (i.id IS NULL OR (i.is_recycled = 0 AND i.is_hidden = 0 AND i.is_archived = 0))
            GROUP BY p.person_id
            HAVING photo_count > 0 OR COALESCE(p.is_current_user, 0) = 1
            ORDER BY (CASE WHEN COALESCE(p.is_current_user, 0) = 1 THEN 0 ELSE 1 END) ASC,
                     (CASE WHEN p.name IS NOT NULL AND TRIM(p.name) != '' THEN 0 ELSE 1 END) ASC,
                     p.custom_sort_order ASC,
                     photo_count DESC,
                     p.updated_at DESC;
        """.trimIndent()
        return readPeopleRows(query)
    }

    open fun getAllPeopleForMatching(): List<PersonWithCount> {
        if (!hasLiveDatabase) return emptyList()
        val query = """
            SELECT p.person_id, p.name, p.avatar_path, p.embedding_blob, p.avatar_score, p.is_hidden, p.custom_sort_order, p.custom_feature_media_uri, p.hide_from_memories, p.memory_preference, p.gender, p.male_votes, p.female_votes, p.gender_manual_override, p.is_current_user, COALESCE(NULLIF(p.created_at, 0), p.updated_at) AS created_at, p.updated_at,
                   (SELECT COUNT(*) FROM image_people ip WHERE ip.person_id = p.person_id) AS photo_count
            FROM people p;
        """.trimIndent()
        return readPeopleRows(query)
    }

    open fun getPersonById(personId: Long): PersonWithCount? {
        if (!hasLiveDatabase || personId <= 0L) return null
        val query = """
            SELECT p.person_id, p.name, p.avatar_path, p.embedding_blob, p.avatar_score, p.is_hidden, p.custom_sort_order, p.custom_feature_media_uri, p.hide_from_memories, p.memory_preference, p.gender, p.male_votes, p.female_votes, p.gender_manual_override, p.is_current_user, COALESCE(NULLIF(p.created_at, 0), p.updated_at) AS created_at, p.updated_at,
                   (SELECT COUNT(*) FROM image_people ip WHERE ip.person_id = p.person_id) AS photo_count
            FROM people p
            WHERE p.person_id = ?
            LIMIT 1;
        """.trimIndent()
        return readPeopleRows(query, arrayOf(personId.toString())).firstOrNull()
    }

    private fun readPeopleRows(query: String, selectionArgs: Array<String>? = null): List<PersonWithCount> {
        val list = mutableListOf<PersonWithCount>()
        val cursor = db.rawQuery(query, selectionArgs)
        cursor.use { c ->
            val idCol = c.getColumnIndexOrThrow("person_id")
            val nameCol = c.getColumnIndexOrThrow("name")
            val avatarCol = c.getColumnIndexOrThrow("avatar_path")
            val blobCol = c.getColumnIndexOrThrow("embedding_blob")
            val scoreCol = c.getColumnIndexOrThrow("avatar_score")
            val hidCol = c.getColumnIndexOrThrow("is_hidden")
            val ordCol = c.getColumnIndex("custom_sort_order")
            val featCol = c.getColumnIndex("custom_feature_media_uri")
            val memCol = c.getColumnIndex("hide_from_memories")
            val memPrefCol = c.getColumnIndex("memory_preference")
            val genderCol = c.getColumnIndex("gender")
            val maleCol = c.getColumnIndex("male_votes")
            val femaleCol = c.getColumnIndex("female_votes")
            val manualCol = c.getColumnIndex("gender_manual_override")
            val currentUserCol = c.getColumnIndex("is_current_user")
            val createdCol = c.getColumnIndex("created_at")
            val updCol = c.getColumnIndexOrThrow("updated_at")
            val cntCol = c.getColumnIndexOrThrow("photo_count")
            while (c.moveToNext()) {
                val legacyHide = memCol != -1 && c.getInt(memCol) == 1
                val pref = MemoryPreference.fromRaw(
                    raw = if (memPrefCol != -1 && !c.isNull(memPrefCol)) c.getString(memPrefCol) else null,
                    legacyHidden = legacyHide
                )
                val gender = if (genderCol != -1 && !c.isNull(genderCol)) {
                    FaceGender.fromRaw(c.getString(genderCol))
                } else {
                    FaceGender.UNKNOWN
                }
                val maleVotes = if (maleCol != -1 && !c.isNull(maleCol)) c.getInt(maleCol) else 0
                val femaleVotes = if (femaleCol != -1 && !c.isNull(femaleCol)) c.getInt(femaleCol) else 0
                val isManual = manualCol != -1 && !c.isNull(manualCol) && c.getInt(manualCol) == 1
                val isCurrentUser = currentUserCol != -1 && !c.isNull(currentUserCol) && c.getInt(currentUserCol) == 1
                list.add(
                    PersonWithCount(
                        personId = c.getLong(idCol),
                        name = if (!c.isNull(nameCol)) c.getString(nameCol) else null,
                        avatarPath = c.getString(avatarCol),
                        photoCount = c.getInt(cntCol),
                        isHidden = c.getInt(hidCol) == 1,
                        updatedAt = c.getLong(updCol),
                        embedding = bytesToFloatArray(c.getBlob(blobCol)),
                        avatarScore = c.getFloat(scoreCol),
                        customSortOrder = if (ordCol != -1 && !c.isNull(ordCol)) c.getInt(ordCol) else Int.MAX_VALUE,
                        customFeatureMediaUri = if (featCol != -1 && !c.isNull(featCol)) c.getString(featCol) else null,
                        hideFromMemories = pref == MemoryPreference.BLOCKED || pref == MemoryPreference.SHOW_LESS,
                        memoryPreference = pref,
                        gender = gender,
                        maleVotes = maleVotes,
                        femaleVotes = femaleVotes,
                        isGenderManualOverride = isManual,
                        isCurrentUser = isCurrentUser,
                        createdAt = if (createdCol != -1 && !c.isNull(createdCol)) c.getLong(createdCol) else c.getLong(updCol)
                    )
                )
            }
        }
        return list
    }

    open fun getPeopleInImage(imageId: Long): List<DetectedPersonInImage> {
        if (!hasLiveDatabase) return emptyList()
        val list = mutableListOf<DetectedPersonInImage>()
        val query = """
            SELECT p.person_id, p.name, COALESCE(NULLIF(TRIM(p.custom_feature_media_uri), ''), p.avatar_path) AS effective_avatar, ip.face_bounds
            FROM image_people ip
            JOIN people p ON ip.person_id = p.person_id
            WHERE ip.image_id = ?
              AND p.is_hidden = 0
            ORDER BY (p.name IS NOT NULL AND p.name != '') DESC, p.person_id ASC;
        """.trimIndent()
        val cursor = db.rawQuery(query, arrayOf(imageId.toString()))
        cursor.use { c ->
            val idCol = c.getColumnIndexOrThrow("person_id")
            val nameCol = c.getColumnIndexOrThrow("name")
            val avatarCol = c.getColumnIndexOrThrow("effective_avatar")
            val boundsCol = c.getColumnIndexOrThrow("face_bounds")
            while (c.moveToNext()) {
                list.add(
                    DetectedPersonInImage(
                        personId = c.getLong(idCol),
                        name = if (!c.isNull(nameCol)) c.getString(nameCol) else null,
                        avatarPath = c.getString(avatarCol),
                        faceBounds = c.getString(boundsCol)
                    )
                )
            }
        }
        return list
    }

    open fun getImageIdsForPerson(personId: Long): List<Long> {
        if (!hasLiveDatabase) return emptyList()
        val ids = mutableListOf<Long>()
        val query = """
            SELECT ip.image_id
            FROM image_people ip
            LEFT JOIN images i ON ip.image_id = i.id
            WHERE ip.person_id = ?
              AND (i.id IS NULL OR (i.is_recycled = 0 AND i.is_hidden = 0 AND i.is_archived = 0))
            ORDER BY COALESCE(i.date_added, ip.image_id) DESC;
        """.trimIndent()
        val cursor = db.rawQuery(query, arrayOf(personId.toString()))
        cursor.use { c ->
            while (c.moveToNext()) {
                ids.add(c.getLong(0))
            }
        }
        return ids
    }

    open fun getImageIdsMatchingPersonName(queryText: String): Map<Long, List<String>> {
        if (!hasLiveDatabase) return emptyMap()
        val clean = queryText.trim()
        if (clean.isEmpty()) return emptyMap()
        val map = linkedMapOf<Long, MutableList<String>>()
        val sql = """
            SELECT ip.image_id, p.name
            FROM people p
            JOIN image_people ip ON p.person_id = ip.person_id
            LEFT JOIN images i ON ip.image_id = i.id
            WHERE p.is_hidden = 0
              AND p.name IS NOT NULL
              AND LOWER(p.name) LIKE ?
              AND (i.id IS NULL OR (i.is_recycled = 0 AND i.is_hidden = 0 AND i.is_archived = 0))
            ORDER BY COALESCE(i.date_added, ip.image_id) DESC;
        """.trimIndent()
        val cursor = db.rawQuery(sql, arrayOf("%${clean.lowercase()}%"))
        cursor.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val name = c.getString(1)
                if (!name.isNullOrBlank()) {
                    map.getOrPut(id) { mutableListOf() }.add(name)
                }
            }
        }
        return map
    }

    open fun markImageFaceScanned(imageId: Long, scanVersion: Int = CURRENT_FACE_SCAN_VERSION) {
        if (!hasLiveDatabase) return
        val cv = ContentValues().apply {
            put("image_id", imageId)
            put("scanned_at", System.currentTimeMillis())
            put("scan_version", scanVersion)
        }
        try {
            db.insertWithOnConflict("face_scan_history", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        } catch (e: Exception) {
            android.util.Log.w("PersonDao", "markImageFaceScanned failed for image=$imageId: ${e.message}")
        }
    }

    open fun clearFaceScanHistory() {
        if (!hasLiveDatabase) return
        try {
            db.delete("face_scan_history", null, null)
        } catch (e: Exception) {
            android.util.Log.w("PersonDao", "clearFaceScanHistory failed: ${e.message}")
        }
    }

    open fun pruneOrphanPeopleWithoutLinks(): Int {
        if (!hasLiveDatabase) return 0
        return try {
            db.delete(
                "people",
                "COALESCE(is_current_user, 0) = 0 AND person_id NOT IN (SELECT DISTINCT person_id FROM image_people)",
                null
            )
        } catch (_: Exception) {
            0
        }
    }

    /**
     * Purges existing unnamed clusters produced by text-heavy screenshots or non-human face crops.
     */
    open fun purgeTextScreenshotFalsePositiveClusters(
        isValidAvatarFile: ((String) -> Boolean)? = null
    ): Int {
        if (!hasLiveDatabase) return 0
        var purged = 0
        db.beginTransaction()
        try {
            val suspectPersonIds = HashSet<Long>()
            db.rawQuery(
                """
                SELECT p.person_id, p.avatar_path,
                       COUNT(ip.image_id) AS total_links,
                       SUM(CASE WHEN COALESCE(i.is_screenshot, 0) = 1
                                 AND (LOWER(COALESCE(i.category_id, '')) IN ('receipts','upi','payments','documents','bills','notes','code','tickets')
                                      OR LENGTH(TRIM(COALESCE(i.ocr_text, ''))) >= 60)
                                THEN 1 ELSE 0 END) AS text_ss_links
                FROM people p
                JOIN image_people ip ON p.person_id = ip.person_id
                LEFT JOIN images i ON ip.image_id = i.id
                WHERE COALESCE(p.is_current_user, 0) = 0
                  AND (p.name IS NULL OR TRIM(p.name) = '')
                GROUP BY p.person_id;
                """.trimIndent(),
                null
            ).use { c ->
                while (c.moveToNext()) {
                    val pid = c.getLong(0)
                    val avPath = c.getString(1).orEmpty()
                    val total = c.getInt(2)
                    val textSs = c.getInt(3)
                    val allTextScreenshots = total > 0 && textSs == total
                    val invalidAvatar = isValidAvatarFile != null && !isValidAvatarFile(avPath)
                    if (allTextScreenshots || invalidAvatar) {
                        suspectPersonIds += pid
                    }
                }
            }
            for (pid in suspectPersonIds) {
                db.delete("image_people", "person_id = ?", arrayOf(pid.toString()))
                db.delete("face_exemplars", "person_id = ?", arrayOf(pid.toString()))
                db.delete("people", "person_id = ?", arrayOf(pid.toString()))
                purged++
            }
            purged += pruneOrphanPeopleWithoutLinks()
            db.setTransactionSuccessful()
        } catch (e: Exception) {
            android.util.Log.w("PersonDao", "purgeTextScreenshotFalsePositiveClusters error: ${e.message}")
        } finally {
            db.endTransaction()
        }
        return purged
    }

    open fun hasUnupgradedFaceScanHistory(minVersion: Int = CURRENT_FACE_SCAN_VERSION): Boolean {
        if (!hasLiveDatabase) return false
        return try {
            val hasOldHistory = db.rawQuery(
                "SELECT 1 FROM face_scan_history WHERE scan_version < ? LIMIT 1;",
                arrayOf(minVersion.toString())
            ).use { it.moveToFirst() }
            if (hasOldHistory) return true

            val peopleCount = db.rawQuery("SELECT COUNT(*) FROM people;", null).use { c ->
                if (c.moveToFirst()) c.getInt(0) else 0
            }
            if (peopleCount == 0) return false

            val currentScanned = db.rawQuery(
                "SELECT COUNT(*) FROM face_scan_history WHERE scan_version >= ?;",
                arrayOf(minVersion.toString())
            ).use { c -> if (c.moveToFirst()) c.getInt(0) else 0 }
            currentScanned == 0
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Snapshots all existing face clusters (names, custom sort order, hidden/memory preferences,
     * custom feature cover URI, manual gender override, original `created_at`, embedding, and
     * linked `image_id`s) into `preserved_people_metadata` before an engine upgrade purge runs.
     * Crash-safe: does NOT drop existing `restored = 0` snapshots if `people` is already empty.
     */
    open fun snapshotPeopleBeforeUpgradePurge(): Int {
        if (!hasLiveDatabase) return 0
        val existingPeople = getAllPeopleForMatching()
        if (existingPeople.isEmpty()) return 0

        val imageIdsByPerson = HashMap<Long, MutableSet<Long>>()
        try {
            db.rawQuery("SELECT person_id, image_id FROM image_people;", null).use { c ->
                while (c.moveToNext()) {
                    imageIdsByPerson.getOrPut(c.getLong(0)) { LinkedHashSet() }.add(c.getLong(1))
                }
            }
        } catch (_: Exception) {}

        val existingSnapshots = getUnrestoredPreservedMetadata()
        val existingNamedKeys = existingSnapshots
            .mapNotNull { it.name?.trim()?.lowercase()?.takeIf(String::isNotEmpty) }
            .toHashSet()

        var inserted = 0
        db.beginTransaction()
        try {
            db.delete("preserved_people_metadata", "restored = 1", null)
            for (person in existingPeople) {
                val linkedIds = imageIdsByPerson[person.personId].orEmpty()
                val normalizedName = person.name?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
                if (normalizedName != null && normalizedName in existingNamedKeys) {
                    continue
                }
                val hasCustomizations = !person.name.isNullOrBlank() ||
                    person.isHidden ||
                    person.customSortOrder != Int.MAX_VALUE ||
                    !person.customFeatureMediaUri.isNullOrBlank() ||
                    person.hideFromMemories ||
                    person.memoryPreference != MemoryPreference.DEFAULT ||
                    person.isGenderManualOverride
                if (!hasCustomizations && person.createdAt <= 0L) {
                    continue
                }
                if (!hasCustomizations && linkedIds.isEmpty()) {
                    continue
                }

                val cv = ContentValues().apply {
                    if (!person.name.isNullOrBlank()) put("name", person.name.trim()) else putNull("name")
                    put("custom_sort_order", person.customSortOrder)
                    put("is_hidden", if (person.isHidden) 1 else 0)
                    if (!person.customFeatureMediaUri.isNullOrBlank()) {
                        put("custom_feature_media_uri", person.customFeatureMediaUri)
                    } else {
                        putNull("custom_feature_media_uri")
                    }
                    put("hide_from_memories", if (person.hideFromMemories) 1 else 0)
                    put("memory_preference", person.memoryPreference.name)
                    put("gender", person.gender.name)
                    put("gender_manual_override", if (person.isGenderManualOverride) 1 else 0)
                    put("created_at", person.createdAt)
                    if (person.embedding.isNotEmpty()) {
                        put("embedding_blob", floatArrayToBytes(person.embedding))
                    } else {
                        putNull("embedding_blob")
                    }
                    put("image_ids_csv", FaceClusterUpgradePreserver.encodeImageIdsCsv(linkedIds))
                    put("restored", 0)
                }
                if (db.insert("preserved_people_metadata", null, cv) > 0L) {
                    inserted++
                    if (normalizedName != null) existingNamedKeys += normalizedName
                }
            }
            db.setTransactionSuccessful()
        } catch (e: Exception) {
            android.util.Log.w("PersonDao", "snapshotPeopleBeforeUpgradePurge error: ${e.message}")
        } finally {
            db.endTransaction()
        }
        return inserted
    }

    open fun hasUnrestoredPreservedMetadata(): Boolean {
        if (!hasLiveDatabase) return false
        return try {
            db.rawQuery(
                "SELECT EXISTS(SELECT 1 FROM preserved_people_metadata WHERE restored = 0 LIMIT 1);",
                null
            ).use { c -> c.moveToFirst() && c.getInt(0) == 1 }
        } catch (_: Exception) {
            false
        }
    }

    open fun getUnrestoredPreservedMetadata(): List<PreservedPersonMetadata> {
        if (!hasLiveDatabase) return emptyList()
        val list = mutableListOf<PreservedPersonMetadata>()
        try {
            db.rawQuery(
                """
                SELECT snapshot_id, name, custom_sort_order, is_hidden, custom_feature_media_uri,
                       hide_from_memories, memory_preference, gender, gender_manual_override,
                       created_at, embedding_blob, image_ids_csv, restored
                FROM preserved_people_metadata
                WHERE restored = 0
                ORDER BY snapshot_id ASC;
                """.trimIndent(),
                null
            ).use { c ->
                while (c.moveToNext()) {
                    val legacyHide = c.getInt(5) == 1
                    val pref = MemoryPreference.fromRaw(
                        raw = if (!c.isNull(6)) c.getString(6) else null,
                        legacyHidden = legacyHide
                    )
                    val blob = if (!c.isNull(10)) c.getBlob(10) else null
                    list += PreservedPersonMetadata(
                        snapshotId = c.getLong(0),
                        name = if (!c.isNull(1)) c.getString(1) else null,
                        customSortOrder = c.getInt(2),
                        isHidden = c.getInt(3) == 1,
                        customFeatureMediaUri = if (!c.isNull(4)) c.getString(4) else null,
                        hideFromMemories = legacyHide,
                        memoryPreference = pref,
                        gender = FaceGender.fromRaw(if (!c.isNull(7)) c.getString(7) else null),
                        isGenderManualOverride = c.getInt(8) == 1,
                        createdAt = c.getLong(9),
                        embedding = if (blob != null) bytesToFloatArray(blob) else FloatArray(0),
                        linkedImageIds = FaceClusterUpgradePreserver.decodeImageIdsCsv(
                            if (!c.isNull(11)) c.getString(11) else null
                        ),
                        restored = c.getInt(12) == 1
                    )
                }
            }
        } catch (_: Exception) {}
        return list
    }

    private fun applyPreservedMetadataInternal(personId: Long, snapshot: PreservedPersonMetadata): Boolean {
        val current = getPersonById(personId) ?: return false
        val cv = ContentValues()
        var applied = false

        val cleanName = snapshot.name?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanName != null && current.name.isNullOrBlank()) {
            val duplicate = findVisiblePersonByNormalizedName(cleanName, excludePersonId = personId)
            if (duplicate == null) {
                cv.put("name", cleanName)
                applied = true
            }
        }
        if (snapshot.customSortOrder != Int.MAX_VALUE && current.customSortOrder == Int.MAX_VALUE) {
            cv.put("custom_sort_order", snapshot.customSortOrder)
            applied = true
        }
        if (snapshot.isHidden && !current.isHidden) {
            cv.put("is_hidden", 1)
            applied = true
        }
        if (!snapshot.customFeatureMediaUri.isNullOrBlank() && current.customFeatureMediaUri.isNullOrBlank()) {
            cv.put("custom_feature_media_uri", snapshot.customFeatureMediaUri)
            applied = true
        }
        if ((snapshot.hideFromMemories || snapshot.memoryPreference != MemoryPreference.DEFAULT) &&
            current.memoryPreference == MemoryPreference.DEFAULT
        ) {
            val effectiveHide = snapshot.hideFromMemories ||
                snapshot.memoryPreference == MemoryPreference.BLOCKED ||
                snapshot.memoryPreference == MemoryPreference.SHOW_LESS
            cv.put("hide_from_memories", if (effectiveHide) 1 else 0)
            cv.put("memory_preference", snapshot.memoryPreference.name)
            applied = true
        }
        if (snapshot.isGenderManualOverride && !current.isGenderManualOverride) {
            cv.put("gender", snapshot.gender.name)
            cv.put("gender_manual_override", 1)
            applied = true
        }
        if (snapshot.createdAt > 0L && (current.createdAt <= 0L || snapshot.createdAt < current.createdAt)) {
            cv.put("created_at", snapshot.createdAt)
            applied = true
        }

        if (applied) {
            db.update("people", cv, "person_id = ?", arrayOf(personId.toString()))
        }
        val markCv = ContentValues().apply { put("restored", 1) }
        db.update("preserved_people_metadata", markCv, "snapshot_id = ?", arrayOf(snapshot.snapshotId.toString()))
        return applied
    }

    open fun tryRestorePreservedMetadataForCluster(
        personId: Long,
        linkedImageIds: Set<Long>,
        embedding: FloatArray,
        gender: FaceGender
    ): Boolean {
        if (!hasLiveDatabase || personId <= 0L || !hasUnrestoredPreservedMetadata()) return false
        val snapshots = getUnrestoredPreservedMetadata()
        if (snapshots.isEmpty()) return false
        val current = getPersonById(personId) ?: return false
        val candidate = ClusterMatchCandidate(
            personId = personId,
            linkedImageIds = linkedImageIds,
            embedding = embedding,
            gender = gender,
            existingName = current.name,
            existingCreatedAt = current.createdAt
        )
        val match = FaceClusterUpgradePreserver.findBestMatchingSnapshot(candidate, snapshots) ?: return false
        var restored = false
        db.beginTransaction()
        try {
            restored = applyPreservedMetadataInternal(personId, match)
            db.setTransactionSuccessful()
        } catch (_: Exception) {
        } finally {
            db.endTransaction()
        }
        return restored
    }

    open fun reconcileRemainingPreservedMetadata(): Int {
        if (!hasLiveDatabase || !hasUnrestoredPreservedMetadata()) return 0
        val snapshots = getUnrestoredPreservedMetadata()
        if (snapshots.isEmpty()) return 0
        val activePeople = getAllPeopleForMatching()
        if (activePeople.isEmpty()) return 0

        val imageIdsByPerson = HashMap<Long, MutableSet<Long>>()
        try {
            db.rawQuery("SELECT person_id, image_id FROM image_people;", null).use { c ->
                while (c.moveToNext()) {
                    imageIdsByPerson.getOrPut(c.getLong(0)) { LinkedHashSet() }.add(c.getLong(1))
                }
            }
        } catch (_: Exception) {}

        val candidates = activePeople.map { p ->
            ClusterMatchCandidate(
                personId = p.personId,
                linkedImageIds = imageIdsByPerson[p.personId].orEmpty(),
                embedding = p.embedding,
                gender = p.gender,
                existingName = p.name,
                existingCreatedAt = p.createdAt
            )
        }
        val assignments = FaceClusterUpgradePreserver.reconcileBatch(candidates, snapshots)
        if (assignments.isEmpty()) return 0

        var appliedCount = 0
        db.beginTransaction()
        try {
            for ((personId, snapshot) in assignments) {
                if (applyPreservedMetadataInternal(personId, snapshot)) {
                    appliedCount++
                }
            }
            db.setTransactionSuccessful()
        } catch (_: Exception) {
        } finally {
            db.endTransaction()
        }
        return appliedCount
    }

    open fun clearRestoredPreservedMetadata(): Int {
        if (!hasLiveDatabase) return 0
        return try {
            db.delete("preserved_people_metadata", "restored = 1", null)
        } catch (_: Exception) {
            0
        }
    }

    /**
     * Stages restored [PreservedPersonMetadata] records from an external backup:
     * 1. Stages remaining records into `preserved_people_metadata` (`restored = 0`) so
     *    subsequent face indexing automatically re-attaches saved names, sort orders, and settings.
     * 2. Immediately reconciles against any already-scanned `people` clusters in DB.
     */
    open fun restoreAndStageExternalBackupPeople(snapshots: List<PreservedPersonMetadata>): Int {
        if (!hasLiveDatabase || snapshots.isEmpty()) return 0
        val existingUnrestored = getUnrestoredPreservedMetadata()
        val existingNamedKeys = existingUnrestored
            .mapNotNull { it.name?.trim()?.lowercase()?.takeIf(String::isNotEmpty) }
            .toHashSet()

        db.beginTransaction()
        try {
            for (snap in snapshots) {
                val normalizedName = snap.name?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
                if (normalizedName != null && normalizedName in existingNamedKeys) continue
                val cv = ContentValues().apply {
                    if (!snap.name.isNullOrBlank()) put("name", snap.name.trim()) else putNull("name")
                    put("custom_sort_order", snap.customSortOrder)
                    put("is_hidden", if (snap.isHidden) 1 else 0)
                    if (!snap.customFeatureMediaUri.isNullOrBlank()) {
                        put("custom_feature_media_uri", snap.customFeatureMediaUri)
                    } else {
                        putNull("custom_feature_media_uri")
                    }
                    put("hide_from_memories", if (snap.hideFromMemories) 1 else 0)
                    put("memory_preference", snap.memoryPreference.name)
                    put("gender", snap.gender.name)
                    put("gender_manual_override", if (snap.isGenderManualOverride) 1 else 0)
                    put("created_at", snap.createdAt)
                    if (snap.embedding.isNotEmpty()) {
                        put("embedding_blob", floatArrayToBytes(snap.embedding))
                    } else {
                        putNull("embedding_blob")
                    }
                    put("image_ids_csv", FaceClusterUpgradePreserver.encodeImageIdsCsv(snap.linkedImageIds))
                    put("restored", 0)
                }
                if (db.insert("preserved_people_metadata", null, cv) > 0L && normalizedName != null) {
                    existingNamedKeys += normalizedName
                }
            }
            db.setTransactionSuccessful()
        } catch (_: Exception) {
        } finally {
            db.endTransaction()
        }

        val immediateRestored = reconcileRemainingPreservedMetadata()
        return if (immediateRestored > 0) immediateRestored else snapshots.size
    }

    open fun purgeAllFaceClustersForCleanReindex(): Int {
        if (!hasLiveDatabase) return 0
        snapshotPeopleBeforeUpgradePurge()
        var removedPeople = 0
        db.beginTransaction()
        try {
            db.delete("image_people", null, null)
            db.delete("face_exemplars", null, null)
            db.delete("face_review_suggestions", null, null)
            removedPeople = db.delete("people", null, null)
            db.delete("face_scan_history", null, null)
            db.setTransactionSuccessful()
        } catch (e: Exception) {
            android.util.Log.w("PersonDao", "purgeAllFaceClustersForCleanReindex error: ${e.message}")
        } finally {
            db.endTransaction()
        }
        return removedPeople
    }

    open fun getFaceScannedImageIds(minScanVersion: Int = CURRENT_FACE_SCAN_VERSION): Set<Long> {
        if (!hasLiveDatabase) return emptySet()
        val ids = HashSet<Long>()
        val cursor = db.rawQuery(
            "SELECT image_id FROM face_scan_history WHERE scan_version >= ?;",
            arrayOf(minScanVersion.toString())
        )
        cursor.use { c ->
            while (c.moveToNext()) {
                ids.add(c.getLong(0))
            }
        }
        return ids
    }

    open fun getLinkedFacesWithBoundsForImage(imageId: Long): List<Pair<Long, String>> =
        getLinkedFaceDiagnosticsForImage(imageId).map { it.personId to it.faceBounds }

    open fun getLinkedFaceDiagnosticsForImage(imageId: Long): List<LinkedFaceDiagnostic> {
        if (!hasLiveDatabase) return emptyList()
        val list = mutableListOf<LinkedFaceDiagnostic>()
        try {
            db.rawQuery(
                """
                SELECT person_id, face_bounds, COALESCE(confidence_percent, 0),
                       runner_up_cluster_id, COALESCE(runner_up_confidence_percent, 0),
                       COALESCE(is_user_verified, 0), COALESCE(calibration_breakdown, '')
                FROM image_people
                WHERE image_id = ?;
                """.trimIndent(),
                arrayOf(imageId.toString())
            ).use { c ->
                while (c.moveToNext()) {
                    list.add(
                        LinkedFaceDiagnostic(
                            personId = c.getLong(0),
                            faceBounds = c.getString(1).orEmpty(),
                            confidencePercent = c.getInt(2).coerceIn(0, 100),
                            runnerUpClusterId = if (!c.isNull(3)) c.getLong(3) else null,
                            runnerUpConfidencePercent = c.getInt(4).coerceIn(0, 100),
                            isUserVerified = c.getInt(5) == 1,
                            calibrationBreakdownJson = c.getString(6).orEmpty()
                        )
                    )
                }
            }
        } catch (_: Exception) {
            try {
                db.rawQuery(
                    "SELECT person_id, face_bounds FROM image_people WHERE image_id = ?;",
                    arrayOf(imageId.toString())
                ).use { c ->
                    while (c.moveToNext()) {
                        list.add(LinkedFaceDiagnostic(personId = c.getLong(0), faceBounds = c.getString(1).orEmpty()))
                    }
                }
            } catch (_: Exception) {}
        }
        return list
    }

    /**
     * Returns image IDs containing unverified faces whose calibrated confidence is below
     * [confidenceThreshold], sorted from lowest confidence first for rapid batch review.
     */
    open fun getUncertainFaceImageIds(
        confidenceThreshold: Int = 90,
        limit: Int = 80
    ): List<Pair<Long, Int>> {
        if (!hasLiveDatabase) return emptyList()
        val result = mutableListOf<Pair<Long, Int>>()
        try {
            db.rawQuery(
                """
                SELECT ip.image_id, MIN(COALESCE(ip.confidence_percent, 0)) AS min_conf
                FROM image_people ip
                INNER JOIN people p ON p.person_id = ip.person_id
                WHERE p.is_hidden = 0
                  AND COALESCE(ip.is_user_verified, 0) = 0
                  AND COALESCE(ip.review_status, 'PENDING') = 'PENDING'
                  AND COALESCE(ip.confidence_percent, 0) < ?
                GROUP BY ip.image_id
                ORDER BY min_conf ASC, ip.image_id DESC
                LIMIT ?;
                """.trimIndent(),
                arrayOf(confidenceThreshold.toString(), limit.coerceIn(1, 300).toString())
            ).use { c ->
                while (c.moveToNext()) {
                    result.add(c.getLong(0) to c.getInt(1).coerceIn(0, 100))
                }
            }
        } catch (_: Exception) {}
        return result
    }

    /**
     * Returns the lowest-confidence unverified, non-dismissed calibrated face on [imageId]
     * whose confidence is `<= maxConfidenceInclusive` (`25%` Red zone by default).
     */
    open fun getLowestConfidenceUnverifiedFace(
        imageId: Long,
        maxConfidenceInclusive: Int = 25
    ): LowConfidenceFaceNudge? {
        if (!hasLiveDatabase) return null
        try {
            db.rawQuery(
                """
                SELECT ip.image_id, ip.person_id, p.name, p.avatar_path, ip.face_bounds,
                       COALESCE(ip.confidence_percent, 0) AS conf,
                       COALESCE(ip.is_user_verified, 0) AS verified,
                       COALESCE(ip.nudge_dismissed, 0) AS dismissed
                FROM image_people ip
                INNER JOIN people p ON p.person_id = ip.person_id
                WHERE ip.image_id = ?
                  AND p.is_hidden = 0
                  AND COALESCE(ip.is_user_verified, 0) = 0
                  AND COALESCE(ip.nudge_dismissed, 0) = 0
                  AND COALESCE(ip.confidence_percent, 0) <= ?
                  AND (COALESCE(ip.confidence_percent, 0) > 0 OR COALESCE(ip.calibration_breakdown, '') != '')
                ORDER BY conf ASC
                LIMIT 1;
                """.trimIndent(),
                arrayOf(imageId.toString(), maxConfidenceInclusive.coerceIn(0, 100).toString())
            ).use { c ->
                if (c.moveToFirst()) {
                    return LowConfidenceFaceNudge(
                        imageId = c.getLong(0),
                        personId = c.getLong(1),
                        personName = if (!c.isNull(2)) c.getString(2) else null,
                        avatarPath = if (!c.isNull(3)) c.getString(3) else null,
                        faceBounds = c.getString(4).orEmpty(),
                        confidencePercent = c.getInt(5).coerceIn(0, 100),
                        isUserVerified = c.getInt(6) == 1,
                        isNudgeDismissed = c.getInt(7) == 1
                    )
                }
            }
        } catch (_: Exception) {}
        return null
    }

    open fun markLowConfidenceNudgeDismissed(imageId: Long) {
        if (!hasLiveDatabase) return
        try {
            val cv = ContentValues().apply { put("nudge_dismissed", 1) }
            db.update("image_people", cv, "image_id = ?", arrayOf(imageId.toString()))
        } catch (_: Exception) {}
    }

    open fun upsertFaceExemplar(
        personId: Long,
        imageId: Long,
        embedding: FloatArray,
        qualityScore: Float,
        poseBucket: FacePoseBucket = FacePoseBucket.FRONT,
        yawDeg: Float = 0f,
        maxExemplarsPerPerson: Int = com.example.photo.engine.ai.HighPrecisionFaceEngine.TOP_EXEMPLARS_PER_PERSON,
        isUserVerified: Boolean = false
    ) {
        if (!hasLiveDatabase || embedding.isEmpty()) return
        try {
            val effectiveQuality = if (isUserVerified) {
                maxOf(qualityScore, com.example.photo.engine.ai.FaceFeedbackRanker.USER_VERIFIED_EXEMPLAR_QUALITY)
            } else {
                qualityScore
            }
            val cv = ContentValues().apply {
                put("person_id", personId)
                put("image_id", imageId)
                put("embedding_blob", floatArrayToBytes(embedding))
                put("quality_score", effectiveQuality)
                put("pose_bucket", poseBucket.name)
                put("yaw_deg", yawDeg)
                put("created_at", System.currentTimeMillis())
            }
            db.insertWithOnConflict("face_exemplars", null, cv, SQLiteDatabase.CONFLICT_REPLACE)

            pruneExemplarsToDiverseBank(personId, maxExemplarsPerPerson)
        } catch (_: Exception) {}
    }

    private fun pruneExemplarsToDiverseBank(personId: Long, maxExemplarsPerPerson: Int) {
        if (!hasLiveDatabase || maxExemplarsPerPerson <= 0) return
        data class ExemplarRow(
            val id: Long,
            val vec: FloatArray,
            val quality: Float,
            val bucket: FacePoseBucket
        )
        val rows = mutableListOf<ExemplarRow>()
        db.rawQuery(
            "SELECT id, embedding_blob, quality_score, COALESCE(pose_bucket, 'FRONT') FROM face_exemplars WHERE person_id = ? ORDER BY quality_score DESC, created_at DESC;",
            arrayOf(personId.toString())
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val vec = bytesToFloatArray(c.getBlob(1))
                val quality = c.getFloat(2)
                val bucket = FacePoseBucket.fromRaw(c.getString(3))
                if (vec.isNotEmpty()) rows += ExemplarRow(id, vec, quality, bucket)
            }
        }
        val maxPerBucket = com.example.photo.engine.ai.HighPrecisionFaceEngine.MAX_ANCHORS_PER_POSE_BUCKET
        val needsBucketTrim = rows.groupBy { it.bucket }.any { it.value.size > maxPerBucket }
        if (rows.size <= maxExemplarsPerPerson && !needsBucketTrim) return

        // Keep up to 2 high-clarity anchors per pose bucket (FRONT, LEFT_ANGLE, RIGHT_ANGLE, ALT_LOOK), up to 8 total
        val selected = mutableListOf<ExemplarRow>()
        for (bucket in FacePoseBucket.entries) {
            val bucketRows = rows.filter { it.bucket == bucket }
            if (bucketRows.isNotEmpty()) {
                selected += bucketRows.first()
                if (bucketRows.size > 1 && maxPerBucket > 1) {
                    val anchor0 = bucketRows.first().vec
                    val mostDiverseInBucket = bucketRows.drop(1).minByOrNull { cand ->
                        if (cand.vec.size == anchor0.size) {
                            com.example.photo.engine.ai.HighPrecisionFaceEngine.cosineSimilarity(cand.vec, anchor0)
                        } else 1f
                    }
                    if (mostDiverseInBucket != null) selected += mostDiverseInBucket
                }
            }
        }
        val keepIds = selected.take(maxExemplarsPerPerson).map { it.id }
        if (keepIds.isNotEmpty()) {
            val placeholders = keepIds.joinToString(",") { "?" }
            val args = arrayOf(personId.toString()) + keepIds.map { it.toString() }.toTypedArray()
            db.delete("face_exemplars", "person_id = ? AND id NOT IN ($placeholders)", args)
        }
    }

    open fun getCoOccurringPersonPairs(): Set<Pair<Long, Long>> {
        if (!hasLiveDatabase) return emptySet()
        val pairs = HashSet<Pair<Long, Long>>()
        try {
            db.rawQuery(
                """
                SELECT DISTINCT a.person_id, b.person_id
                FROM image_people a
                JOIN image_people b ON a.image_id = b.image_id AND a.person_id < b.person_id;
                """.trimIndent(),
                null
            ).use { c ->
                while (c.moveToNext()) {
                    pairs += c.getLong(0) to c.getLong(1)
                }
            }
        } catch (_: Exception) {}
        return pairs
    }

    /**
     * Post-scan 2-pass consolidation uniting same-gender non-co-occurring clusters across
     * camera angles (`>= 0.63f` cross-angle or `>= 0.70f` same-pose).
     */
    open fun consolidateSamePersonAngles(): Int = consolidateFragmentedClusters()

    open fun consolidateFragmentedClusters(): Int {
        if (!hasLiveDatabase) return 0
        return try {
            val visible = getAllVisiblePeople()
            if (visible.size <= 1) return 0
            val poseAnchors = getTopPoseAnchorsByPerson(
                com.example.photo.engine.ai.HighPrecisionFaceEngine.TOP_EXEMPLARS_PER_PERSON
            )
            val coOccurring = getCoOccurringPersonPairs()
            val inputs = visible.map { p ->
                val anchors = poseAnchors[p.personId].orEmpty()
                com.example.photo.engine.ai.ClusterMergeInput(
                    personId = p.personId,
                    name = p.name,
                    photoCount = p.photoCount,
                    centroidEmbedding = p.embedding,
                    exemplarEmbeddings = anchors.map { it.embedding },
                    avatarScore = p.avatarScore,
                    gender = p.gender,
                    poseAnchors = anchors
                )
            }
            val merges = com.example.photo.engine.ai.HighPrecisionFaceEngine.planFragmentedClusterMerges(
                clusters = inputs,
                coOccurringPairs = coOccurring
            )
            if (merges.isEmpty()) return 0
            val affectedTargets = HashSet<Long>()
            for ((srcId, dstId) in merges) {
                mergePeople(srcId, dstId)
                affectedTargets += dstId
            }
            for (targetId in affectedTargets) {
                pruneExemplarsToDiverseBank(
                    targetId,
                    com.example.photo.engine.ai.HighPrecisionFaceEngine.TOP_EXEMPLARS_PER_PERSON
                )
            }
            merges.size
        } catch (_: Exception) {
            0
        }
    }

    open fun getTopPoseAnchorsByPerson(
        maxPerPerson: Int = com.example.photo.engine.ai.HighPrecisionFaceEngine.TOP_EXEMPLARS_PER_PERSON
    ): Map<Long, List<PoseAnchor>> {
        if (!hasLiveDatabase) return emptyMap()
        val map = LinkedHashMap<Long, MutableList<PoseAnchor>>()
        try {
            db.rawQuery(
                "SELECT person_id, embedding_blob, quality_score, COALESCE(pose_bucket, 'FRONT'), COALESCE(yaw_deg, 0) FROM face_exemplars ORDER BY person_id ASC, quality_score DESC, created_at DESC;",
                null
            ).use { c ->
                while (c.moveToNext()) {
                    val pid = c.getLong(0)
                    val list = map.getOrPut(pid) { mutableListOf() }
                    if (list.size < maxPerPerson) {
                        val emb = bytesToFloatArray(c.getBlob(1))
                        if (emb.isNotEmpty()) {
                            list.add(
                                PoseAnchor(
                                    embedding = emb,
                                    poseBucket = FacePoseBucket.fromRaw(c.getString(3)),
                                    yawDeg = c.getFloat(4),
                                    qualityScore = c.getFloat(2)
                                )
                            )
                        }
                    }
                }
            }
        } catch (_: Exception) {}
        return map
    }

    open fun computeClusterSimilarityDiagnostics(): FaceClusterSimilarityDiagnostics {
        if (!hasLiveDatabase) return FaceClusterSimilarityDiagnostics()
        return try {
            val clusters = getAllVisiblePeople()
            val exemplars = getTopExemplarsByPerson(
                com.example.photo.engine.ai.HighPrecisionFaceEngine.TOP_EXEMPLARS_PER_PERSON
            )
            computeClusterSimilarityDiagnostics(clusters, exemplars)
        } catch (_: Exception) {
            FaceClusterSimilarityDiagnostics()
        }
    }

    open fun getTopExemplarsByPerson(
        maxPerPerson: Int = com.example.photo.engine.ai.HighPrecisionFaceEngine.TOP_EXEMPLARS_PER_PERSON
    ): Map<Long, List<FloatArray>> {
        return getTopPoseAnchorsByPerson(maxPerPerson).mapValues { (_, anchors) ->
            anchors.map { it.embedding }
        }
    }

    open fun enqueueFaceReviewSuggestion(
        sourcePersonId: Long,
        targetPersonId: Long,
        similarity: Float,
        margin: Float
    ) {
        if (!hasLiveDatabase || sourcePersonId == targetPersonId) return
        val first = minOf(sourcePersonId, targetPersonId)
        val second = maxOf(sourcePersonId, targetPersonId)
        try {
            val existingStatus = db.rawQuery(
                "SELECT status FROM face_review_suggestions WHERE source_person_id = ? AND target_person_id = ? LIMIT 1;",
                arrayOf(first.toString(), second.toString())
            ).use { c -> if (c.moveToFirst()) c.getString(0) else null }

            if (existingStatus == "REJECTED" || existingStatus == "MERGED") return

            val cv = ContentValues().apply {
                put("source_person_id", first)
                put("target_person_id", second)
                put("similarity", similarity)
                put("margin", margin)
                put("status", "PENDING")
                put("created_at", System.currentTimeMillis())
            }
            db.insertWithOnConflict("face_review_suggestions", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        } catch (_: Exception) {}
    }

    open fun getPendingFaceReviewSuggestions(): List<FaceReviewSuggestionRecord> {
        if (!hasLiveDatabase) return emptyList()
        val list = mutableListOf<FaceReviewSuggestionRecord>()
        try {
            val sql = """
                SELECT fr.id, fr.source_person_id, fr.target_person_id, fr.similarity, fr.margin, fr.status
                FROM face_review_suggestions fr
                JOIN people p1 ON p1.person_id = fr.source_person_id
                JOIN people p2 ON p2.person_id = fr.target_person_id
                WHERE fr.status = 'PENDING'
                  AND p1.is_hidden = 0
                  AND p2.is_hidden = 0
                ORDER BY fr.similarity DESC, fr.created_at DESC
                LIMIT 20;
            """.trimIndent()
            db.rawQuery(sql, null).use { c ->
                while (c.moveToNext()) {
                    list += FaceReviewSuggestionRecord(
                        id = c.getLong(0),
                        sourcePersonId = c.getLong(1),
                        targetPersonId = c.getLong(2),
                        similarity = c.getFloat(3),
                        margin = c.getFloat(4),
                        status = c.getString(5)
                    )
                }
            }
        } catch (_: Exception) {}
        return list
    }

    open fun resolveFaceReviewSuggestion(suggestionId: Long, acceptedMerge: Boolean) {
        if (!hasLiveDatabase) return
        try {
            val row = db.rawQuery(
                "SELECT source_person_id, target_person_id FROM face_review_suggestions WHERE id = ? LIMIT 1;",
                arrayOf(suggestionId.toString())
            ).use { c ->
                if (c.moveToFirst()) c.getLong(0) to c.getLong(1) else null
            } ?: return

            if (acceptedMerge) {
                val (src, dst) = row
                // Prefer merging into named person if one of them already has a name
                val namedTarget = db.rawQuery(
                    "SELECT person_id FROM people WHERE person_id IN (?, ?) AND name IS NOT NULL AND TRIM(name) != '' LIMIT 1;",
                    arrayOf(src.toString(), dst.toString())
                ).use { c -> if (c.moveToFirst()) c.getLong(0) else null }
                val finalTarget = namedTarget ?: minOf(src, dst)
                val finalSource = if (finalTarget == src) dst else src
                mergePeople(finalSource, finalTarget)
                val cv = ContentValues().apply { put("status", "MERGED") }
                db.update("face_review_suggestions", cv, "id = ?", arrayOf(suggestionId.toString()))
            } else {
                val cv = ContentValues().apply { put("status", "REJECTED") }
                db.update("face_review_suggestions", cv, "id = ?", arrayOf(suggestionId.toString()))
            }
        } catch (_: Exception) {}
    }

    open fun markFaceReviewStatus(
        imageId: Long,
        personId: Long?,
        faceBoundsJson: String,
        status: String
    ) {
        if (!hasLiveDatabase) return
        try {
            val now = System.currentTimeMillis()
            val cv = ContentValues().apply {
                put("review_status", status)
                put("reviewed_at", now)
                if (status == "VERIFIED") {
                    put("is_user_verified", 1)
                }
            }
            val updated = if (personId != null && personId > 0L) {
                db.update(
                    "image_people",
                    cv,
                    "image_id = ? AND person_id = ? AND face_bounds = ?",
                    arrayOf(imageId.toString(), personId.toString(), faceBoundsJson)
                )
            } else {
                0
            }
            if (updated == 0 && personId != null && personId > 0L) {
                db.update(
                    "image_people",
                    cv,
                    "image_id = ? AND person_id = ?",
                    arrayOf(imageId.toString(), personId.toString())
                )
            }
        } catch (_: Exception) {}
    }

    open fun getNotSureFaceCount(): Int {
        if (!hasLiveDatabase) return 0
        return try {
            db.rawQuery(
                "SELECT COUNT(*) FROM image_people WHERE COALESCE(review_status, 'PENDING') = 'NOT_SURE';",
                null
            ).use { if (it.moveToFirst()) it.getInt(0) else 0 }
        } catch (_: Exception) {
            0
        }
    }

    open fun insertFaceFeedbackPair(pair: com.example.photo.engine.ai.FaceFeedbackPair): Long {
        if (!hasLiveDatabase) return -1L
        return try {
            val resolvedHash = pair.pairHash.ifBlank {
                com.example.photo.engine.ai.FaceAdaptiveLearningEngine.computePairHash(pair.faceIdA, pair.faceIdB)
            }
            val resolvedUpdatedAt = if (pair.updatedAt > 0L) pair.updatedAt else pair.timestamp
            val cv = ContentValues().apply {
                put("face_id_a", pair.faceIdA)
                put("face_id_b", pair.faceIdB)
                put("cluster_id_a", pair.clusterIdA)
                put("cluster_id_b", pair.clusterIdB)
                put("label", pair.label.name)
                put("raw_cosine_similarity", pair.rawCosineSimilarity)
                put("quality_score_a", pair.qualityScoreA)
                put("quality_score_b", pair.qualityScoreB)
                put("reason_tag", pair.reasonTag)
                put("timestamp", pair.timestamp)
                put("pair_hash", resolvedHash)
                put("updated_at", resolvedUpdatedAt)
                put("model_signature", pair.modelSignature.ifBlank { com.example.photo.engine.ai.FaceAdaptiveLearningEngine.CURRENT_MODEL_SIGNATURE })
                put("source_device_tag", pair.sourceDeviceTag)
                put("is_synced", if (pair.isSynced) 1 else 0)
            }
            db.insert("face_feedback_pairs", null, cv)
        } catch (_: Exception) {
            -1L
        }
    }

    open fun updateFaceFeedbackPair(pair: com.example.photo.engine.ai.FaceFeedbackPair): Int {
        if (!hasLiveDatabase || pair.pairHash.isBlank()) return 0
        return try {
            val cv = ContentValues().apply {
                put("label", pair.label.name)
                put("raw_cosine_similarity", pair.rawCosineSimilarity)
                put("quality_score_a", pair.qualityScoreA)
                put("quality_score_b", pair.qualityScoreB)
                put("reason_tag", pair.reasonTag)
                put("updated_at", if (pair.updatedAt > 0L) pair.updatedAt else System.currentTimeMillis())
                put("model_signature", pair.modelSignature.ifBlank { com.example.photo.engine.ai.FaceAdaptiveLearningEngine.CURRENT_MODEL_SIGNATURE })
                put("source_device_tag", pair.sourceDeviceTag)
                put("is_synced", 0)
            }
            db.update("face_feedback_pairs", cv, "pair_hash = ?", arrayOf(pair.pairHash))
        } catch (_: Exception) {
            0
        }
    }

    open fun getUnsyncedFeedbackPairs(): List<com.example.photo.engine.ai.FaceFeedbackPair> {
        if (!hasLiveDatabase) return emptyList()
        return queryFeedbackPairs("WHERE is_synced = 0 ORDER BY id ASC;")
    }

    open fun markFeedbackPairsAsSynced(ids: List<Long>): Int {
        if (!hasLiveDatabase || ids.isEmpty()) return 0
        return try {
            var updated = 0
            val cv = ContentValues().apply { put("is_synced", 1) }
            for (chunk in ids.chunked(200)) {
                val placeholders = chunk.joinToString(",") { "?" }
                val args = chunk.map { it.toString() }.toTypedArray()
                updated += db.update("face_feedback_pairs", cv, "id IN ($placeholders)", args)
            }
            updated
        } catch (_: Exception) {
            0
        }
    }

    open fun getAllFaceFeedbackPairs(): List<com.example.photo.engine.ai.FaceFeedbackPair> {
        if (!hasLiveDatabase) return emptyList()
        return queryFeedbackPairs("ORDER BY id ASC;")
    }

    private fun queryFeedbackPairs(clause: String): List<com.example.photo.engine.ai.FaceFeedbackPair> {
        return try {
            val result = mutableListOf<com.example.photo.engine.ai.FaceFeedbackPair>()
            db.rawQuery(
                "SELECT id, face_id_a, face_id_b, cluster_id_a, cluster_id_b, label, raw_cosine_similarity, quality_score_a, quality_score_b, reason_tag, timestamp, pair_hash, updated_at, model_signature, source_device_tag, is_synced FROM face_feedback_pairs $clause",
                null
            ).use { c ->
                while (c.moveToNext()) {
                    val faceA = c.getString(1) ?: ""
                    val faceB = c.getString(2) ?: ""
                    val ts = c.getLong(10)
                    val storedHash = c.getString(11) ?: ""
                    val updatedAt = c.getLong(12).let { if (it > 0L) it else ts }
                    result.add(
                        com.example.photo.engine.ai.FaceFeedbackPair(
                            id = c.getLong(0),
                            faceIdA = faceA,
                            faceIdB = faceB,
                            clusterIdA = c.getLong(3),
                            clusterIdB = c.getLong(4),
                            label = com.example.photo.engine.ai.FeedbackLabel.fromRaw(c.getString(5)),
                            rawCosineSimilarity = c.getFloat(6),
                            qualityScoreA = c.getFloat(7),
                            qualityScoreB = c.getFloat(8),
                            reasonTag = c.getString(9) ?: "",
                            timestamp = ts,
                            pairHash = storedHash.ifBlank {
                                com.example.photo.engine.ai.FaceAdaptiveLearningEngine.computePairHash(faceA, faceB)
                            },
                            updatedAt = updatedAt,
                            modelSignature = (c.getString(13) ?: "").ifBlank {
                                com.example.photo.engine.ai.FaceAdaptiveLearningEngine.CURRENT_MODEL_SIGNATURE
                            },
                            sourceDeviceTag = c.getString(14) ?: "",
                            isSynced = c.getInt(15) == 1
                        )
                    )
                }
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    open fun upsertPersonClusterProfile(profile: com.example.photo.engine.ai.PersonClusterProfile) {
        if (!hasLiveDatabase || profile.clusterId <= 0L) return
        try {
            val cv = ContentValues().apply {
                put("cluster_id", profile.clusterId)
                put("prototypes_json", com.example.photo.engine.ai.FaceAdaptiveLearningEngine.serializePrototypes(profile.prototypes))
                put("adaptive_threshold", com.example.photo.engine.ai.FaceAdaptiveLearningEngine.clampThreshold(profile.adaptiveThreshold))
                put("updated_at", profile.updatedAt)
                put("global_model_version", profile.globalModelVersion)
                if (!profile.displayName.isNullOrBlank()) {
                    put("display_name", profile.displayName.trim())
                } else {
                    putNull("display_name")
                }
                put("model_signature", profile.modelSignature.ifBlank { com.example.photo.engine.ai.FaceAdaptiveLearningEngine.CURRENT_MODEL_SIGNATURE })
            }
            db.insertWithOnConflict("person_cluster_profiles", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        } catch (_: Exception) {}
    }

    open fun getPersonClusterProfile(clusterId: Long): com.example.photo.engine.ai.PersonClusterProfile? {
        if (!hasLiveDatabase || clusterId <= 0L) return null
        return try {
            db.rawQuery(
                "SELECT cluster_id, prototypes_json, adaptive_threshold, updated_at, global_model_version, display_name, model_signature FROM person_cluster_profiles WHERE cluster_id = ? LIMIT 1;",
                arrayOf(clusterId.toString())
            ).use { c ->
                if (c.moveToFirst()) {
                    com.example.photo.engine.ai.PersonClusterProfile(
                        clusterId = c.getLong(0),
                        prototypes = com.example.photo.engine.ai.FaceAdaptiveLearningEngine.deserializePrototypes(c.getString(1)),
                        adaptiveThreshold = com.example.photo.engine.ai.FaceAdaptiveLearningEngine.clampThreshold(c.getFloat(2)),
                        updatedAt = c.getLong(3),
                        globalModelVersion = c.getInt(4).let { if (it > 0) it else com.example.photo.engine.ai.FaceAdaptiveLearningEngine.CURRENT_GLOBAL_MODEL_VERSION },
                        displayName = c.getString(5),
                        modelSignature = (c.getString(6) ?: "").ifBlank { com.example.photo.engine.ai.FaceAdaptiveLearningEngine.CURRENT_MODEL_SIGNATURE }
                    )
                } else {
                    null
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    open fun getAllPersonClusterProfiles(): Map<Long, com.example.photo.engine.ai.PersonClusterProfile> {
        if (!hasLiveDatabase) return emptyMap()
        return try {
            val map = LinkedHashMap<Long, com.example.photo.engine.ai.PersonClusterProfile>()
            db.rawQuery(
                "SELECT cluster_id, prototypes_json, adaptive_threshold, updated_at, global_model_version, display_name, model_signature FROM person_cluster_profiles;",
                null
            ).use { c ->
                while (c.moveToNext()) {
                    val cid = c.getLong(0)
                    map[cid] = com.example.photo.engine.ai.PersonClusterProfile(
                        clusterId = cid,
                        prototypes = com.example.photo.engine.ai.FaceAdaptiveLearningEngine.deserializePrototypes(c.getString(1)),
                        adaptiveThreshold = com.example.photo.engine.ai.FaceAdaptiveLearningEngine.clampThreshold(c.getFloat(2)),
                        updatedAt = c.getLong(3),
                        globalModelVersion = c.getInt(4).let { if (it > 0) it else com.example.photo.engine.ai.FaceAdaptiveLearningEngine.CURRENT_GLOBAL_MODEL_VERSION },
                        displayName = c.getString(5),
                        modelSignature = (c.getString(6) ?: "").ifBlank { com.example.photo.engine.ai.FaceAdaptiveLearningEngine.CURRENT_MODEL_SIGNATURE }
                    )
                }
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    open fun deletePersonClusterProfile(clusterId: Long) {
        if (!hasLiveDatabase || clusterId <= 0L) return
        try {
            db.delete("person_cluster_profiles", "cluster_id = ?", arrayOf(clusterId.toString()))
        } catch (_: Exception) {}
    }

    /**
     * Records a `SAME` feedback pair for a user-initiated merge and updates the target cluster's
     * multi-prototype profile & adaptive threshold BEFORE the source cluster row is deleted.
     */
    open fun recordMergeFeedbackAndUpdateProfile(
        sourcePersonId: Long,
        targetPersonId: Long,
        reasonTag: String = "USER_MERGE"
    ) {
        if (!hasLiveDatabase || sourcePersonId <= 0L || targetPersonId <= 0L || sourcePersonId == targetPersonId) return
        try {
            val source = getPersonById(sourcePersonId) ?: return
            val target = getPersonById(targetPersonId) ?: return
            val existingSourceProfile = getPersonClusterProfile(sourcePersonId)
            val existingTargetProfile = getPersonClusterProfile(targetPersonId)
                ?: com.example.photo.engine.ai.PersonClusterProfile(
                    clusterId = targetPersonId,
                    prototypes = if (target.embedding.isNotEmpty()) listOf(target.embedding) else emptyList(),
                    adaptiveThreshold = com.example.photo.engine.ai.FaceAdaptiveLearningEngine.DEFAULT_ADAPTIVE_THRESHOLD
                )
            val sourcePrototypes = buildList {
                existingSourceProfile?.prototypes?.let { addAll(it) }
                if (isEmpty() && source.embedding.isNotEmpty()) add(source.embedding)
            }
            val rawSim = if (source.embedding.isNotEmpty() && target.embedding.isNotEmpty()) {
                com.example.photo.engine.ai.FaceAdaptiveLearningEngine.cosineSimilarity(source.embedding, target.embedding)
            } else {
                0f
            }
            val qualityA = (source.avatarScore / 100f).coerceIn(0f, 1f).let { if (it <= 0f) 0.7f else it }
            val qualityB = (target.avatarScore / 100f).coerceIn(0f, 1f).let { if (it <= 0f) 0.7f else it }
            val now = System.currentTimeMillis()
            insertFaceFeedbackPair(
                com.example.photo.engine.ai.FaceFeedbackPair(
                    faceIdA = "cluster:$sourcePersonId",
                    faceIdB = "cluster:$targetPersonId",
                    clusterIdA = sourcePersonId,
                    clusterIdB = targetPersonId,
                    label = com.example.photo.engine.ai.FeedbackLabel.SAME,
                    rawCosineSimilarity = rawSim,
                    qualityScoreA = qualityA,
                    qualityScoreB = qualityB,
                    reasonTag = reasonTag,
                    timestamp = now
                )
            )
            val updated = com.example.photo.engine.ai.FaceAdaptiveLearningEngine.updateProfileOnMerge(
                targetProfile = existingTargetProfile,
                sourcePrototypes = sourcePrototypes,
                rawCosineSimilarity = rawSim,
                qualityScoreA = qualityA,
                qualityScoreB = qualityB,
                nowMs = now
            )
            upsertPersonClusterProfile(updated)
            deletePersonClusterProfile(sourcePersonId)
        } catch (_: Exception) {}
    }

    companion object {
        const val CURRENT_FACE_SCAN_VERSION = 11
        fun floatArrayToBytes(values: FloatArray): ByteArray {
            val buffer = ByteBuffer.allocate(values.size * 4).order(ByteOrder.LITTLE_ENDIAN)
            for (v in values) buffer.putFloat(v)
            return buffer.array()
        }

        fun bytesToFloatArray(bytes: ByteArray): FloatArray {
            if (bytes.size < 4 || bytes.size % 4 != 0) return FloatArray(0)
            val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val arr = FloatArray(bytes.size / 4)
            for (i in arr.indices) {
                arr[i] = buffer.getFloat()
            }
            return arr
        }

        fun recomputeMeanL2Centroid(vectors: List<FloatArray>): FloatArray {
            val valid = vectors.filter { it.isNotEmpty() }
            if (valid.isEmpty()) return FloatArray(0)
            val dim = valid.first().size
            val sum = FloatArray(dim)
            var count = 0
            for (vec in valid) {
                if (vec.size == dim) {
                    for (i in 0 until dim) sum[i] += vec[i]
                    count++
                }
            }
            if (count == 0) return FloatArray(0)
            for (i in 0 until dim) sum[i] /= count.toFloat()
            return com.example.photo.engine.ai.FaceMathUtils.l2Normalize(sum)
        }

        fun computeClusterSimilarityDiagnostics(
            clusters: List<PersonWithCount>,
            exemplarsByPerson: Map<Long, List<FloatArray>>
        ): FaceClusterSimilarityDiagnostics {
            val totalFaces = clusters.sumOf { it.photoCount.coerceAtLeast(0) }
            val validClusters = clusters.filter { it.embedding.isNotEmpty() }
            var intraSum = 0.0
            var intraCount = 0
            var minIntra = 1f
            for (c in validClusters) {
                val exList = exemplarsByPerson[c.personId].orEmpty()
                for (ex in exList) {
                    if (ex.size == c.embedding.size) {
                        val sim = com.example.photo.engine.ai.FaceMathUtils.cosineSimilarity(ex, c.embedding)
                        intraSum += sim
                        intraCount++
                        if (sim < minIntra) minIntra = sim
                    }
                }
            }
            var interSum = 0.0
            var interCount = 0
            var maxInter = -1f
            for (i in validClusters.indices) {
                for (j in i + 1 until validClusters.size) {
                    val a = validClusters[i].embedding
                    val b = validClusters[j].embedding
                    if (a.size == b.size) {
                        val sim = com.example.photo.engine.ai.FaceMathUtils.cosineSimilarity(a, b)
                        interSum += sim
                        interCount++
                        if (sim > maxInter) maxInter = sim
                    }
                }
            }
            val avgIntra = if (intraCount > 0) (intraSum / intraCount).toFloat() else 0f
            val avgInter = if (interCount > 0) (interSum / interCount).toFloat() else 0f
            val warn = avgInter > com.example.photo.engine.ai.HighPrecisionFaceEngine.INTER_CLUSTER_COLLAPSE_WARNING_THRESHOLD
            return FaceClusterSimilarityDiagnostics(
                clusterCount = clusters.size,
                totalLinkedFaces = totalFaces,
                avgIntraClusterSimilarity = avgIntra,
                avgInterClusterSimilarity = avgInter,
                minIntraClusterSimilarity = if (intraCount > 0) minIntra else 0f,
                maxInterClusterSimilarity = if (interCount > 0) maxInter else 0f,
                hasCollapseWarning = warn
            )
        }
    }
}
