package com.example.photo.engine.ai

import kotlin.math.sqrt

enum class FeedbackLabel {
    SAME,
    DIFF;

    companion object {
        fun fromRaw(raw: String?): FeedbackLabel =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: SAME
    }
}

data class FaceFeedbackPair(
    val id: Long = 0L,
    val faceIdA: String,
    val faceIdB: String,
    val clusterIdA: Long,
    val clusterIdB: Long,
    val label: FeedbackLabel,
    val rawCosineSimilarity: Float,
    val qualityScoreA: Float,
    val qualityScoreB: Float,
    val reasonTag: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val pairHash: String = "",
    val updatedAt: Long = timestamp,
    val modelSignature: String = FaceAdaptiveLearningEngine.CURRENT_MODEL_SIGNATURE,
    val sourceDeviceTag: String = "",
    val isSynced: Boolean = false
)

data class PersonClusterProfile(
    val clusterId: Long,
    val prototypes: List<FloatArray>,
    val adaptiveThreshold: Float = FaceAdaptiveLearningEngine.DEFAULT_ADAPTIVE_THRESHOLD,
    val updatedAt: Long = System.currentTimeMillis(),
    val globalModelVersion: Int = FaceAdaptiveLearningEngine.CURRENT_GLOBAL_MODEL_VERSION,
    val displayName: String? = null,
    val modelSignature: String = FaceAdaptiveLearningEngine.CURRENT_MODEL_SIGNATURE
)

data class AdaptiveAssignmentDecision(
    val matchedClusterId: Long?,
    val bestSimilarity: Float,
    val thresholdUsed: Float,
    val reason: String
)

/**
 * 100% On-Device Self-Learning Face Clustering Engine.
 *
 * Uses zero cloud calls, zero neural network retraining, and zero global projection matrices:
 * - Multi-prototype representation (up to 4 diverse L2-normalized embeddings per cluster)
 * - Per-person adaptive cosine thresholds clamped strictly to `[0.52f, 0.82f]` (default `0.65f`)
 * - Hard local `SAME` / `DIFF` feedback constraints preventing auto-re-merging of split faces
 * - Quality safeguard: ignores threshold shifts when `min(qualityScoreA, qualityScoreB) < 0.35f`
 */
object FaceAdaptiveLearningEngine {

    const val DEFAULT_ADAPTIVE_THRESHOLD = 0.65f
    const val MIN_ADAPTIVE_THRESHOLD = 0.52f
    const val MAX_ADAPTIVE_THRESHOLD = 0.82f
    const val MAX_PROTOTYPES_PER_CLUSTER = 4
    const val MIN_FEEDBACK_QUALITY = 0.35f
    const val CURRENT_MODEL_SIGNATURE = "GhostFaceNetV2_512D_INT8"
    const val CURRENT_GLOBAL_MODEL_VERSION = 1
    private const val MERGE_TARGET_MARGIN = 0.02f
    private const val SPLIT_TARGET_MARGIN = 0.03f
    private const val THRESHOLD_LEARNING_RATE = 0.35f

    /**
     * Deterministic sorted SHA-256 fingerprint for deduplicating feedback pairs across devices.
     */
    fun computePairHash(idOrEmbeddingHashA: String, idOrEmbeddingHashB: String): String {
        val (first, second) = if (idOrEmbeddingHashA <= idOrEmbeddingHashB) {
            idOrEmbeddingHashA to idOrEmbeddingHashB
        } else {
            idOrEmbeddingHashB to idOrEmbeddingHashA
        }
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest("$first|$second".toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            val v = b.toInt() and 0xFF
            sb.append("0123456789abcdef"[v ushr 4])
            sb.append("0123456789abcdef"[v and 0x0F])
        }
        return sb.toString()
    }

    fun clampThreshold(value: Float): Float {
        if (!value.isFinite()) return DEFAULT_ADAPTIVE_THRESHOLD
        return value.coerceIn(MIN_ADAPTIVE_THRESHOLD, MAX_ADAPTIVE_THRESHOLD)
    }

    fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        if (a.isEmpty() || b.isEmpty() || a.size != b.size) return 0f
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in a.indices) {
            val av = a[i].toDouble()
            val bv = b[i].toDouble()
            dot += av * bv
            normA += av * av
            normB += bv * bv
        }
        val denom = sqrt(normA) * sqrt(normB)
        if (denom <= 1e-12) return 0f
        return (dot / denom).toFloat().coerceIn(-1f, 1f)
    }

    fun l2Normalize(vec: FloatArray): FloatArray {
        if (vec.isEmpty()) return vec
        var sumSq = 0.0
        for (v in vec) sumSq += v.toDouble() * v.toDouble()
        val norm = sqrt(sumSq)
        if (norm <= 1e-12) return vec.copyOf()
        val inv = (1.0 / norm).toFloat()
        return FloatArray(vec.size) { i -> vec[i] * inv }
    }

    /**
     * Computes maximum cosine similarity between an embedding and a cluster's prototype bank.
     */
    fun maxSimilarityToPrototypes(embedding: FloatArray, prototypes: List<FloatArray>): Float {
        if (embedding.isEmpty() || prototypes.isEmpty()) return 0f
        var best = -1f
        for (proto in prototypes) {
            if (proto.size != embedding.size) continue
            val sim = cosineSimilarity(embedding, proto)
            if (sim > best) best = sim
        }
        return if (best <= -1f) 0f else best
    }

    /**
     * Selects up to [maxPrototypes] mutually diverse embeddings via greedy farthest-first selection.
     */
    fun selectDiversePrototypes(
        existing: List<FloatArray>,
        additions: List<FloatArray>,
        maxPrototypes: Int = MAX_PROTOTYPES_PER_CLUSTER
    ): List<FloatArray> {
        val pool = (existing + additions)
            .filter { it.isNotEmpty() }
            .map { l2Normalize(it) }
        if (pool.isEmpty() || maxPrototypes <= 0) return emptyList()
        if (pool.size <= maxPrototypes) return pool

        val selected = mutableListOf(pool.first())
        val remaining = pool.drop(1).toMutableList()
        while (selected.size < maxPrototypes && remaining.isNotEmpty()) {
            var bestIdx = 0
            var lowestMaxSim = Float.MAX_VALUE
            for (i in remaining.indices) {
                val cand = remaining[i]
                var maxSimToSelected = -1f
                for (chosen in selected) {
                    if (chosen.size == cand.size) {
                        val sim = cosineSimilarity(cand, chosen)
                        if (sim > maxSimToSelected) maxSimToSelected = sim
                    }
                }
                if (maxSimToSelected < lowestMaxSim) {
                    lowestMaxSim = maxSimToSelected
                    bestIdx = i
                }
            }
            selected.add(remaining.removeAt(bestIdx))
        }
        return selected
    }

    /**
     * Updates a cluster profile after a user-confirmed `SAME` merge.
     * - Merges diverse prototypes (capped at [MAX_PROTOTYPES_PER_CLUSTER]).
     * - Gently lowers `adaptiveThreshold` toward `maxOf(0.52f, rawCosineSimilarity - 0.02f)`
     *   ONLY when both quality scores are `>= 0.35f`.
     */
    fun updateProfileOnMerge(
        targetProfile: PersonClusterProfile,
        sourcePrototypes: List<FloatArray>,
        rawCosineSimilarity: Float,
        qualityScoreA: Float,
        qualityScoreB: Float,
        nowMs: Long = System.currentTimeMillis()
    ): PersonClusterProfile {
        val updatedPrototypes = selectDiversePrototypes(
            existing = targetProfile.prototypes,
            additions = sourcePrototypes,
            maxPrototypes = MAX_PROTOTYPES_PER_CLUSTER
        )
        val currentThreshold = clampThreshold(targetProfile.adaptiveThreshold)
        val qualityOk = minOf(qualityScoreA, qualityScoreB) >= MIN_FEEDBACK_QUALITY
        val nextThreshold = if (qualityOk) {
            val target = maxOf(MIN_ADAPTIVE_THRESHOLD, rawCosineSimilarity - MERGE_TARGET_MARGIN)
            if (target < currentThreshold) {
                clampThreshold(currentThreshold + THRESHOLD_LEARNING_RATE * (target - currentThreshold))
            } else {
                currentThreshold
            }
        } else {
            currentThreshold
        }
        return targetProfile.copy(
            prototypes = updatedPrototypes,
            adaptiveThreshold = nextThreshold,
            updatedAt = nowMs
        )
    }

    /**
     * Tightens a cluster profile's `adaptiveThreshold` after a user-confirmed `DIFF` split / Face Fix.
     * - Gently moves `adaptiveThreshold` toward `minOf(0.82f, rawCosineSimilarity + 0.03f)`
     *   ONLY when both quality scores are `>= 0.35f`.
     */
    fun updateProfileOnSplit(
        profile: PersonClusterProfile,
        rawCosineSimilarity: Float,
        qualityScoreA: Float,
        qualityScoreB: Float,
        nowMs: Long = System.currentTimeMillis()
    ): PersonClusterProfile {
        val currentThreshold = clampThreshold(profile.adaptiveThreshold)
        val qualityOk = minOf(qualityScoreA, qualityScoreB) >= MIN_FEEDBACK_QUALITY
        val nextThreshold = if (qualityOk) {
            val target = minOf(MAX_ADAPTIVE_THRESHOLD, rawCosineSimilarity + SPLIT_TARGET_MARGIN)
            if (target > currentThreshold) {
                clampThreshold(currentThreshold + THRESHOLD_LEARNING_RATE * (target - currentThreshold))
            } else {
                currentThreshold
            }
        } else {
            currentThreshold
        }
        return profile.copy(
            adaptiveThreshold = nextThreshold,
            updatedAt = nowMs
        )
    }

    /**
     * Computes the set of cluster IDs blocked from matching [faceId] (or [sourceClusterId])
     * by any `FeedbackLabel.DIFF` hard constraint.
     */
    fun resolveDiffBlockedClusterIds(
        faceId: String,
        feedbackPairs: List<FaceFeedbackPair>,
        sourceClusterId: Long? = null
    ): Set<Long> {
        if (feedbackPairs.isEmpty()) return emptySet()
        val blocked = mutableSetOf<Long>()
        for (pair in feedbackPairs) {
            if (pair.label != FeedbackLabel.DIFF) continue
            if (pair.faceIdA == faceId || pair.faceIdB == faceId) {
                if (pair.clusterIdA > 0L) blocked.add(pair.clusterIdA)
                if (pair.clusterIdB > 0L) blocked.add(pair.clusterIdB)
            } else if (sourceClusterId != null && sourceClusterId > 0L) {
                if (pair.clusterIdA == sourceClusterId && pair.clusterIdB > 0L) {
                    blocked.add(pair.clusterIdB)
                } else if (pair.clusterIdB == sourceClusterId && pair.clusterIdA > 0L) {
                    blocked.add(pair.clusterIdA)
                }
            }
        }
        return blocked
    }

    /**
     * Resolves an explicit `FeedbackLabel.SAME` target cluster if present and not blocked.
     */
    fun resolveSameLinkedClusterId(
        faceId: String,
        feedbackPairs: List<FaceFeedbackPair>,
        blockedClusterIds: Set<Long>,
        sourceClusterId: Long? = null
    ): Long? {
        if (feedbackPairs.isEmpty()) return null
        for (pair in feedbackPairs.asReversed()) {
            if (pair.label != FeedbackLabel.SAME) continue
            val candidate = when {
                pair.faceIdA == faceId || pair.faceIdB == faceId ->
                    pair.clusterIdB.takeIf { it > 0L } ?: pair.clusterIdA.takeIf { it > 0L }
                sourceClusterId != null && sourceClusterId > 0L && pair.clusterIdA == sourceClusterId ->
                    pair.clusterIdB.takeIf { it > 0L }
                sourceClusterId != null && sourceClusterId > 0L && pair.clusterIdB == sourceClusterId ->
                    pair.clusterIdA.takeIf { it > 0L }
                else -> null
            }
            if (candidate != null && candidate !in blockedClusterIds) {
                return candidate
            }
        }
        return null
    }

    /**
     * Assigns a face embedding to the best matching cluster profile:
     * 1. Skips any cluster blocked by a `DIFF` hard constraint or in [excludedClusterIds].
     * 2. Honors explicit `SAME` links first (unless blocked/excluded).
     * 3. Scores remaining clusters by max cosine similarity across their multi-prototype list.
     * 4. Assigns ONLY if `bestScore >= bestCluster.adaptiveThreshold`.
     */
    fun assignFaceToCluster(
        faceId: String,
        faceEmbedding: FloatArray,
        clusterProfiles: List<PersonClusterProfile>,
        feedbackPairs: List<FaceFeedbackPair>,
        excludedClusterIds: Set<Long> = emptySet(),
        sourceClusterId: Long? = null
    ): AdaptiveAssignmentDecision {
        val diffBlocked = resolveDiffBlockedClusterIds(faceId, feedbackPairs, sourceClusterId)
        val allBlocked = excludedClusterIds + diffBlocked

        val sameCluster = resolveSameLinkedClusterId(faceId, feedbackPairs, allBlocked, sourceClusterId)
        if (sameCluster != null) {
            val profile = clusterProfiles.firstOrNull { it.clusterId == sameCluster }
            val sim = if (profile != null && faceEmbedding.isNotEmpty()) {
                maxSimilarityToPrototypes(faceEmbedding, profile.prototypes)
            } else {
                1f
            }
            val threshold = profile?.let { clampThreshold(it.adaptiveThreshold) } ?: DEFAULT_ADAPTIVE_THRESHOLD
            return AdaptiveAssignmentDecision(
                matchedClusterId = sameCluster,
                bestSimilarity = sim,
                thresholdUsed = threshold,
                reason = "SAME_LINK"
            )
        }

        if (faceEmbedding.isEmpty() || clusterProfiles.isEmpty()) {
            return AdaptiveAssignmentDecision(null, 0f, DEFAULT_ADAPTIVE_THRESHOLD, "NO_CANDIDATES")
        }

        var bestProfile: PersonClusterProfile? = null
        var bestScore = -1f
        for (profile in clusterProfiles) {
            if (profile.clusterId in allBlocked) continue
            val score = maxSimilarityToPrototypes(faceEmbedding, profile.prototypes)
            if (score > bestScore) {
                bestScore = score
                bestProfile = profile
            }
        }

        val winner = bestProfile
            ?: return AdaptiveAssignmentDecision(null, 0f, DEFAULT_ADAPTIVE_THRESHOLD, "ALL_BLOCKED")
        val threshold = clampThreshold(winner.adaptiveThreshold)
        return if (bestScore >= threshold) {
            AdaptiveAssignmentDecision(winner.clusterId, bestScore, threshold, "PROTOTYPE_MATCH")
        } else {
            AdaptiveAssignmentDecision(null, bestScore, threshold, "BELOW_THRESHOLD")
        }
    }

    /**
     * Pure-Kotlin JSON serializer for `List<FloatArray>` so it works identically on Android and JVM tests.
     */
    fun serializePrototypes(prototypes: List<FloatArray>): String {
        if (prototypes.isEmpty()) return "[]"
        val sb = StringBuilder("[")
        prototypes.forEachIndexed { idx, vec ->
            if (idx > 0) sb.append(',')
            sb.append('[')
            vec.forEachIndexed { j, v ->
                if (j > 0) sb.append(',')
                sb.append(if (v.isFinite()) v else 0f)
            }
            sb.append(']')
        }
        sb.append(']')
        return sb.toString()
    }

    /**
     * Pure-Kotlin JSON deserializer matching [serializePrototypes].
     */
    fun deserializePrototypes(json: String?): List<FloatArray> {
        val raw = json?.trim().orEmpty()
        if (raw.length < 4 || raw == "[]") return emptyList()
        val result = mutableListOf<FloatArray>()
        var i = 0
        while (i < raw.length) {
            if (raw[i] == '[') {
                // Skip outer array bracket
                if (i == 0) {
                    i++
                    continue
                }
                val end = raw.indexOf(']', i + 1)
                if (end < 0) break
                val body = raw.substring(i + 1, end).trim()
                if (body.isNotEmpty()) {
                    val parts = body.split(',')
                    val vec = FloatArray(parts.size)
                    var valid = true
                    for (k in parts.indices) {
                        val parsed = parts[k].trim().toFloatOrNull()
                        if (parsed == null || !parsed.isFinite()) {
                            valid = false
                            break
                        }
                        vec[k] = parsed
                    }
                    if (valid && vec.isNotEmpty()) {
                        result.add(vec)
                    }
                }
                i = end + 1
            } else {
                i++
            }
        }
        return result
    }
}
