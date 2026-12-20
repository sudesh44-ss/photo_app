package com.example.photo.engine.ingestion

import com.example.photo.engine.db.dao.ImageRecordDao
import com.example.photo.engine.db.dao.SemanticEmbeddingDao
import com.example.photo.engine.db.dao.SimilarityCandidateRecord
import com.example.photo.model.ScreenshotItem
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sqrt

data class OldImagesTimelineSection(
    val sectionKey: String,
    val headerTitle: String,
    val dateRangeSubtitle: String,
    val yearLabel: String,
    val shortBadgeLabel: String,
    val items: List<ScreenshotItem>
)

/**
 * Scan-time visual similarity clustering engine distinguishing exact/near duplicates
 * (`is_duplicate = 1`) from visually similar shots, burst clicks, and subtle pose/angle changes
 * (`dHash` Hamming distance `4..12` OR MobileCLIP cosine similarity `>= 0.88f` within `24h`).
 * Also provides chronological `Date & Year` timeline helpers for `Old Images (3+ Months)`.
 */
object SimilarityGroupingEngine {

    const val MIN_SIMILAR_DHASH_DISTANCE = 4
    const val MAX_SIMILAR_DHASH_DISTANCE = 12
    const val MIN_VISUAL_COSINE_SIMILARITY = 0.88f
    const val MAX_BURST_WINDOW_MS = 24L * 60L * 60L * 1000L
    const val OLD_IMAGES_THRESHOLD_MS = 90L * 24L * 60L * 60L * 1000L

    fun reconcile(
        imageRecordDao: ImageRecordDao,
        semanticEmbeddingDao: SemanticEmbeddingDao? = null
    ): Int {
        val candidates = imageRecordDao.getActiveSimilarityCandidates()
        if (candidates.isEmpty()) return 0
        val embeddings = try {
            semanticEmbeddingDao?.getAllEmbeddings(512).orEmpty()
        } catch (_: Throwable) {
            emptyMap()
        }
        val assigned = clusterSimilarCandidates(candidates, embeddings)
        val delta = LinkedHashMap<Long, Long?>()
        for (cand in candidates) {
            val targetGroup = assigned[cand.imageId]
            if (targetGroup != cand.currentSimilarGroupId) {
                delta[cand.imageId] = targetGroup
            }
        }
        if (delta.isNotEmpty()) {
            imageRecordDao.updateSimilarGroupAssignments(delta)
        }
        return assigned.size
    }

    /**
     * Union-Find clustering within a 24-hour sliding window over non-duplicate images.
     * Singletons return no entry; groups of size >= 2 receive `min(imageId)` as deterministic `groupId`.
     */
    fun clusterSimilarCandidates(
        candidates: List<SimilarityCandidateRecord>,
        embeddingsById: Map<Long, FloatArray> = emptyMap(),
        maxWindowMs: Long = MAX_BURST_WINDOW_MS
    ): Map<Long, Long> {
        if (candidates.size < 2) return emptyMap()
        val sorted = candidates.sortedWith(compareBy<SimilarityCandidateRecord> { it.dateAddedMs }.thenBy { it.imageId })
        val n = sorted.size
        val parsedHashes = Array<Long?>(n) { idx -> parseHex64OrNull(sorted[idx].dhash) }
        val vectors = Array<FloatArray?>(n) { idx -> embeddingsById[sorted[idx].imageId] }
        val parent = IntArray(n) { it }

        fun find(x: Int): Int {
            var root = x
            while (parent[root] != root) root = parent[root]
            var cur = x
            while (cur != root) {
                val next = parent[cur]
                parent[cur] = root
                cur = next
            }
            return root
        }

        fun union(a: Int, b: Int) {
            val ra = find(a)
            val rb = find(b)
            if (ra != rb) parent[rb] = ra
        }

        for (i in 0 until n) {
            val a = sorted[i]
            val hashA = parsedHashes[i]
            val vecA = vectors[i]
            if (hashA == null && vecA == null) continue

            for (j in (i + 1) until n) {
                val b = sorted[j]
                if (abs(b.dateAddedMs - a.dateAddedMs) > maxWindowMs) break

                val hashB = parsedHashes[j]
                val dhashSimilar = if (hashA != null && hashB != null) {
                    val dist = java.lang.Long.bitCount(hashA xor hashB)
                    dist in MIN_SIMILAR_DHASH_DISTANCE..MAX_SIMILAR_DHASH_DISTANCE
                } else {
                    false
                }

                val embeddingSimilar = if (!dhashSimilar) {
                    val vecB = vectors[j]
                    vecA != null && vecB != null &&
                        cosineSimilarity(vecA, vecB) >= MIN_VISUAL_COSINE_SIMILARITY
                } else {
                    false
                }

                if (dhashSimilar || embeddingSimilar) {
                    union(i, j)
                }
            }
        }

        val components = LinkedHashMap<Int, MutableList<Int>>()
        for (i in 0 until n) {
            components.getOrPut(find(i)) { mutableListOf() }.add(i)
        }

        val out = LinkedHashMap<Long, Long>()
        for ((_, memberIndices) in components) {
            if (memberIndices.size < 2) continue
            val groupId = memberIndices.minOf { sorted[it].imageId }
            for (idx in memberIndices) {
                out[sorted[idx].imageId] = groupId
            }
        }
        return out
    }

    fun selectBestShotId(group: List<ScreenshotItem>): Long? {
        if (group.isEmpty()) return null
        return group.maxWithOrNull(
            compareBy<ScreenshotItem>(
                { it.width.toLong() * it.height.toLong() },
                { it.ocrQuality ?: 0f },
                { it.sizeBytes },
                { -it.dateAdded }
            )
        )?.id
    }

    fun computeOldImagesCutoffMs(nowMs: Long = System.currentTimeMillis()): Long =
        (nowMs - OLD_IMAGES_THRESHOLD_MS).coerceAtLeast(1L)

    fun filterOldImages(
        items: List<ScreenshotItem>,
        cutoffMs: Long = computeOldImagesCutoffMs()
    ): List<ScreenshotItem> = items
        .filter { !it.isVideo && !it.isRecycled && !it.isHidden && !it.isArchived && it.dateAdded in 1L..cutoffMs }
        .sortedByDescending { it.dateAdded }

    fun buildOldImagesTimelineSections(
        items: List<ScreenshotItem>,
        locale: Locale = Locale.getDefault()
    ): List<OldImagesTimelineSection> {
        if (items.isEmpty()) return emptyList()
        val ordered = items.sortedByDescending { it.dateAdded }
        val cal = Calendar.getInstance(locale)
        val monthYearFmt = SimpleDateFormat("MMMM yyyy", locale)
        val shortMonthYearFmt = SimpleDateFormat("MMM yyyy", locale)
        val shortDayFmt = SimpleDateFormat("MMM d", locale)
        val yearFmt = SimpleDateFormat("yyyy", locale)

        val buckets = LinkedHashMap<String, MutableList<ScreenshotItem>>()
        for (item in ordered) {
            cal.timeInMillis = item.dateAdded
            val key = "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.MONTH)}"
            buckets.getOrPut(key) { mutableListOf() }.add(item)
        }

        return buckets.map { (key, list) ->
            val newest = list.first().dateAdded
            val oldest = list.last().dateAdded
            val monthYear = monthYearFmt.format(Date(newest))
            val newestDay = shortDayFmt.format(Date(newest))
            val oldestDay = shortDayFmt.format(Date(oldest))
            val rangeSubtitle = if (newestDay == oldestDay) newestDay else "$newestDay – $oldestDay"
            OldImagesTimelineSection(
                sectionKey = key,
                headerTitle = monthYear,
                dateRangeSubtitle = rangeSubtitle,
                yearLabel = yearFmt.format(Date(newest)),
                shortBadgeLabel = shortMonthYearFmt.format(Date(newest)),
                items = list
            )
        }
    }

    internal fun parseHex64OrNull(hex: String?): Long? {
        if (hex == null || hex.length != 16) return null
        var value = 0L
        for (i in 0 until 16) {
            val digit = Character.digit(hex[i], 16)
            if (digit == -1) return null
            value = (value shl 4) or digit.toLong()
        }
        return value
    }

    internal fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        if (a.isEmpty() || a.size != b.size) return 0f
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in a.indices) {
            val va = a[i].toDouble()
            val vb = b[i].toDouble()
            dot += va * vb
            normA += va * va
            normB += vb * vb
        }
        if (normA <= 0.0 || normB <= 0.0) return 0f
        return (dot / (sqrt(normA) * sqrt(normB))).toFloat()
    }
}
