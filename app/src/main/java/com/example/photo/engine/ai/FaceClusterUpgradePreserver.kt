package com.example.photo.engine.ai

import com.example.photo.engine.db.dao.MemoryPreference

data class PreservedPersonMetadata(
    val snapshotId: Long = 0L,
    val name: String? = null,
    val customSortOrder: Int = Int.MAX_VALUE,
    val isHidden: Boolean = false,
    val customFeatureMediaUri: String? = null,
    val hideFromMemories: Boolean = false,
    val memoryPreference: MemoryPreference = MemoryPreference.DEFAULT,
    val gender: FaceGender = FaceGender.UNKNOWN,
    val isGenderManualOverride: Boolean = false,
    val createdAt: Long = 0L,
    val embedding: FloatArray = FloatArray(0),
    val linkedImageIds: Set<Long> = emptySet(),
    val restored: Boolean = false
) {
    fun hasUserCustomizations(): Boolean {
        return !name.isNullOrBlank() ||
            isHidden ||
            customSortOrder != Int.MAX_VALUE ||
            !customFeatureMediaUri.isNullOrBlank() ||
            hideFromMemories ||
            memoryPreference != MemoryPreference.DEFAULT ||
            isGenderManualOverride
    }
}

data class ClusterMatchCandidate(
    val personId: Long,
    val linkedImageIds: Set<Long>,
    val embedding: FloatArray,
    val gender: FaceGender = FaceGender.UNKNOWN,
    val existingName: String? = null,
    val existingCreatedAt: Long = 0L
)

/**
 * Pure matching & reconciliation engine that preserves user-assigned names, custom sort orders,
 * hidden/memory preferences, custom cover photos, manual gender overrides, and original cluster
 * creation timestamps when an app update upgrades `CURRENT_FACE_SCAN_VERSION` and triggers a clean
 * face embedding re-index.
 */
object FaceClusterUpgradePreserver {

    const val DEFAULT_EMBEDDING_MATCH_THRESHOLD = 0.72f

    fun encodeImageIdsCsv(imageIds: Collection<Long>): String {
        if (imageIds.isEmpty()) return ""
        return imageIds.asSequence().distinct().sorted().joinToString(",")
    }

    fun decodeImageIdsCsv(raw: String?): Set<Long> {
        if (raw.isNullOrBlank()) return emptySet()
        return raw.split(',')
            .asSequence()
            .mapNotNull { it.trim().toLongOrNull() }
            .toSet()
    }

    fun findBestMatchingSnapshot(
        candidate: ClusterMatchCandidate,
        snapshots: List<PreservedPersonMetadata>,
        similarityThreshold: Float = DEFAULT_EMBEDDING_MATCH_THRESHOLD,
        cosineSimilarityFn: (FloatArray, FloatArray) -> Float = HighPrecisionFaceEngine::cosineSimilarity
    ): PreservedPersonMetadata? {
        var bestSnapshot: PreservedPersonMetadata? = null
        var bestScore = Float.NEGATIVE_INFINITY

        for (snapshot in snapshots) {
            if (snapshot.restored) continue
            val score = scoreMatch(
                candidate = candidate,
                snapshot = snapshot,
                similarityThreshold = similarityThreshold,
                cosineSimilarityFn = cosineSimilarityFn
            ) ?: continue

            if (score > bestScore) {
                bestScore = score
                bestSnapshot = snapshot
            }
        }
        return bestSnapshot
    }

    /**
     * Produces a 1-to-1 assignment from active cluster IDs (`personId`) to unrestored
     * [PreservedPersonMetadata] snapshots, preferring exact shared-image overlaps first and
     * high-confidence embedding similarity second while preserving customized clusters first.
     */
    fun reconcileBatch(
        candidates: List<ClusterMatchCandidate>,
        snapshots: List<PreservedPersonMetadata>,
        similarityThreshold: Float = DEFAULT_EMBEDDING_MATCH_THRESHOLD,
        cosineSimilarityFn: (FloatArray, FloatArray) -> Float = HighPrecisionFaceEngine::cosineSimilarity
    ): Map<Long, PreservedPersonMetadata> {
        if (candidates.isEmpty() || snapshots.isEmpty()) return emptyMap()

        data class ScoredPair(
            val candidate: ClusterMatchCandidate,
            val snapshot: PreservedPersonMetadata,
            val score: Float
        )

        val pairs = ArrayList<ScoredPair>()
        for (candidate in candidates) {
            for (snapshot in snapshots) {
                if (snapshot.restored) continue
                val score = scoreMatch(
                    candidate = candidate,
                    snapshot = snapshot,
                    similarityThreshold = similarityThreshold,
                    cosineSimilarityFn = cosineSimilarityFn
                ) ?: continue
                pairs += ScoredPair(candidate = candidate, snapshot = snapshot, score = score)
            }
        }

        pairs.sortWith(
            compareByDescending<ScoredPair> { it.score }
                .thenBy { it.snapshot.customSortOrder }
                .thenBy { it.snapshot.snapshotId }
        )

        val assignedPersonIds = HashSet<Long>()
        val usedSnapshotIds = HashSet<Long>()
        val result = LinkedHashMap<Long, PreservedPersonMetadata>()

        for (pair in pairs) {
            if (pair.candidate.personId in assignedPersonIds) continue
            if (pair.snapshot.snapshotId in usedSnapshotIds) continue
            assignedPersonIds += pair.candidate.personId
            usedSnapshotIds += pair.snapshot.snapshotId
            result[pair.candidate.personId] = pair.snapshot
        }
        return result
    }

    private fun scoreMatch(
        candidate: ClusterMatchCandidate,
        snapshot: PreservedPersonMetadata,
        similarityThreshold: Float,
        cosineSimilarityFn: (FloatArray, FloatArray) -> Float
    ): Float? {
        val overlapCount = if (candidate.linkedImageIds.isEmpty() || snapshot.linkedImageIds.isEmpty()) {
            0
        } else {
            candidate.linkedImageIds.count { it in snapshot.linkedImageIds }
        }

        val similarity = if (
            candidate.embedding.isNotEmpty() &&
            snapshot.embedding.isNotEmpty() &&
            candidate.embedding.size == snapshot.embedding.size
        ) {
            cosineSimilarityFn(candidate.embedding, snapshot.embedding)
        } else {
            -1f
        }

        val conflictingAutoGender = overlapCount == 0 &&
            !snapshot.isGenderManualOverride &&
            snapshot.gender != FaceGender.UNKNOWN &&
            candidate.gender != FaceGender.UNKNOWN &&
            snapshot.gender != candidate.gender
        if (conflictingAutoGender) return null

        val isEligible = overlapCount >= 1 || similarity >= similarityThreshold
        if (!isEligible) return null

        val customizationBoost = if (snapshot.hasUserCustomizations()) 2f else 0f
        val namedBoost = if (!snapshot.name.isNullOrBlank()) 3f else 0f
        val unnamedCandidateBoost = if (candidate.existingName.isNullOrBlank()) 1f else 0f
        return (overlapCount.coerceAtMost(20) * 10f) +
            similarity.coerceIn(0f, 1f) +
            customizationBoost +
            namedBoost +
            unnamedCandidateBoost
    }
}
