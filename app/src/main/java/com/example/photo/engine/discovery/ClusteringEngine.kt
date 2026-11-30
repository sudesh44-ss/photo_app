package com.example.photo.engine.discovery

import kotlin.math.sqrt

/**
 * Cluster representation containing centroid vector, member image IDs, and coherence.
 */
data class ImageCluster(
    val clusterId: Long,
    val name: String,
    val centroid: FloatArray,
    val memberImageIds: MutableList<Long> = mutableListOf(),
    val coherenceScore: Float = 1.0f,
    val dominantKeywords: List<String> = emptyList()
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ImageCluster) return false
        return clusterId == other.clusterId
    }

    override fun hashCode(): Int = clusterId.hashCode()
}

/**
 * Lightweight incremental clustering engine operating locally on 512-dimensional
 * visual embeddings and semantic feature vectors.
 */
class ClusteringEngine(
    private val similarityThreshold: Float = 0.80f,
    private val mergeThreshold: Float = 0.88f
) {

    /**
     * Calculates cosine similarity between two L2-normalized vectors.
     */
    fun cosineSimilarity(vecA: FloatArray, vecB: FloatArray): Float {
        if (vecA.size != vecB.size || vecA.isEmpty()) return 0f
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in vecA.indices) {
            val a = vecA[i]
            val b = vecB[i]
            dot += (a * b)
            normA += (a * a)
            normB += (b * b)
        }
        val denom = sqrt(normA) * sqrt(normB)
        return if (denom > 1e-9) (dot / denom).toFloat().coerceIn(-1.0f, 1.0f) else 0f
    }

    /**
     * Incrementally assigns an image embedding to the best matching cluster,
     * or creates a new cluster candidate if no existing cluster meets the threshold.
     */
    fun assignToCluster(
        imageId: Long,
        embedding: FloatArray,
        existingClusters: MutableList<ImageCluster>,
        suggestedName: String = "Topic Cluster"
    ): ImageCluster {
        var bestCluster: ImageCluster? = null
        var maxSim = -1.0f

        for (cluster in existingClusters) {
            val sim = cosineSimilarity(embedding, cluster.centroid)
            if (sim > maxSim) {
                maxSim = sim
                bestCluster = cluster
            }
        }

        return if (bestCluster != null && maxSim >= similarityThreshold) {
            // Add to existing cluster and update centroid incrementally
            bestCluster.memberImageIds.add(imageId)
            val updatedCentroid = updateCentroid(bestCluster.centroid, embedding, bestCluster.memberImageIds.size)
            System.arraycopy(updatedCentroid, 0, bestCluster.centroid, 0, bestCluster.centroid.size)
            bestCluster
        } else {
            // Create a new cluster
            val newId = System.currentTimeMillis() + (0..999).random()
            val newCluster = ImageCluster(
                clusterId = newId,
                name = suggestedName,
                centroid = embedding.copyOf(),
                memberImageIds = mutableListOf(imageId),
                coherenceScore = 1.0f
            )
            existingClusters.add(newCluster)
            newCluster
        }
    }

    /**
     * Merges clusters that have grown semantically close.
     */
    fun mergeCloseClusters(clusters: MutableList<ImageCluster>): Boolean {
        var mergedAny = false
        val toRemove = mutableSetOf<ImageCluster>()

        for (i in 0 until clusters.size) {
            val c1 = clusters[i]
            if (toRemove.contains(c1)) continue

            for (j in i + 1 until clusters.size) {
                val c2 = clusters[j]
                if (toRemove.contains(c2)) continue

                val sim = cosineSimilarity(c1.centroid, c2.centroid)
                if (sim >= mergeThreshold) {
                    // Merge c2 into c1
                    c1.memberImageIds.addAll(c2.memberImageIds)
                    val combinedSize = c1.memberImageIds.size
                    val newCentroid = updateCentroid(c1.centroid, c2.centroid, combinedSize)
                    System.arraycopy(newCentroid, 0, c1.centroid, 0, c1.centroid.size)
                    toRemove.add(c2)
                    mergedAny = true
                }
            }
        }

        clusters.removeAll(toRemove)
        return mergedAny
    }

    private fun updateCentroid(currentCentroid: FloatArray, newVector: FloatArray, totalItems: Int): FloatArray {
        val result = FloatArray(currentCentroid.size)
        val weight = 1.0f / totalItems.toFloat()
        var norm = 0.0

        for (i in currentCentroid.indices) {
            result[i] = currentCentroid[i] * (1f - weight) + newVector[i] * weight
            norm += (result[i] * result[i])
        }

        // Re-normalize to unit length
        val sqrtNorm = sqrt(norm).toFloat()
        if (sqrtNorm > 1e-9) {
            for (i in result.indices) {
                result[i] /= sqrtNorm
            }
        }
        return result
    }
}
