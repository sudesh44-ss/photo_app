package com.example.photo.engine.ai

import android.content.Context
import android.graphics.Bitmap
import com.example.photo.engine.editor.ImageEditorPipeline
import com.example.photo.engine.ingestion.SimilarityGroupingEngine
import com.example.photo.model.ScreenshotItem
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.math.abs

data class BurstShotScore(
    val itemId: Long,
    val compositeScore: Float,
    val sharpnessScore: Float,
    val eyeOpenProbability: Float?,
    val smileProbability: Float?,
    val faceCount: Int,
    val isBestShot: Boolean = false
)

data class BurstStack(
    val stackId: Long,
    val items: List<ScreenshotItem>,
    val bestShotId: Long? = null
) {
    val count: Int get() = items.size
}

/**
 * Feature 6: Burst & Near-Duplicate Stack Manager with AI Best-Shot Selector.
 *
 * Groups rapid shots (`<= 5,000ms` between consecutive frames and high visual similarity `>= 0.92`
 * via MobileCLIP cosine similarity, dHash/pHash bit similarity `>= 0.90`, or same camera burst prefix)
 * and evaluates ML Kit `FaceDetection` (eyes-open + smile) + Laplacian sharpness to nominate `★ Best Shot`.
 */
object BurstStackManager {

    const val BURST_TIME_WINDOW_MS: Long = 5_000L
    const val MIN_BURST_COSINE_SIMILARITY: Float = 0.92f
    const val MIN_BURST_HASH_SIMILARITY: Float = 0.90f // <= 6 bit flips out of 64

    fun effectiveTimestampMs(item: ScreenshotItem): Long {
        val taken = item.originalDateTaken ?: 0L
        if (taken > 0L) return if (taken < 10_000_000_000L) taken * 1000L else taken
        val added = item.dateAdded
        return if (added in 1L..9_999_999_999L) added * 1000L else added
    }

    fun computeCompositeBestShotScore(
        eyeOpenAvg: Float?,
        smileProb: Float?,
        normalizedSharpness: Float,
        faceCount: Int
    ): Float {
        val sharp = normalizedSharpness.coerceIn(0f, 1f)
        return if (faceCount > 0) {
            val eyeScore = (eyeOpenAvg ?: 0.5f).coerceIn(0f, 1f)
            val smileScore = (smileProb ?: 0.3f).coerceIn(0f, 1f)
            // Strongly penalize blinked eyes while valuing sharpness and genuine smiles
            (eyeScore * 0.52f) + (sharp * 0.34f) + (smileScore * 0.14f)
        } else {
            sharp
        }
    }

    fun isHighBurstSimilarity(
        a: ScreenshotItem,
        b: ScreenshotItem,
        embeddingsById: Map<Long, FloatArray> = emptyMap()
    ): Boolean {
        val embA = embeddingsById[a.id]
        val embB = embeddingsById[b.id]
        if (embA != null && embB != null) {
            if (SimilarityGroupingEngine.cosineSimilarity(embA, embB) >= MIN_BURST_COSINE_SIMILARITY) {
                return true
            }
        }
        val hashA = SimilarityGroupingEngine.parseHex64OrNull(a.dhash ?: a.phash)
        val hashB = SimilarityGroupingEngine.parseHex64OrNull(b.dhash ?: b.phash)
        if (hashA != null && hashB != null) {
            val dist = java.lang.Long.bitCount(hashA xor hashB)
            val sim = 1f - (dist.toFloat() / 64f)
            if (sim >= MIN_BURST_HASH_SIMILARITY) return true
        }
        if (a.similarGroupId != null && a.similarGroupId == b.similarGroupId) return true
        if (!a.isScreenshot && !b.isScreenshot &&
            a.bucketId != null && a.bucketId == b.bucketId &&
            a.width == b.width && a.height == b.height
        ) {
            val dt = abs(effectiveTimestampMs(a) - effectiveTimestampMs(b))
            if (dt <= 1_800L) return true
        }
        return false
    }

    /**
     * Groups photos into burst stacks (`size >= 2`) and returns both stacks and `imageId -> BurstStack` index.
     */
    fun buildBurstStacks(
        items: List<ScreenshotItem>,
        embeddingsById: Map<Long, FloatArray> = emptyMap()
    ): List<BurstStack> {
        val candidates = items
            .filter { !it.isVideo && !it.isRecycled && !it.isHidden && !it.isArchived }
            .sortedWith(compareBy<ScreenshotItem> { effectiveTimestampMs(it) }.thenBy { it.id })
        if (candidates.size < 2) return emptyList()

        val stacks = mutableListOf<BurstStack>()
        var currentGroup = mutableListOf(candidates.first())

        for (i in 1 until candidates.size) {
            val prev = currentGroup.last()
            val cur = candidates[i]
            val deltaMs = abs(effectiveTimestampMs(cur) - effectiveTimestampMs(prev))
            if (deltaMs <= BURST_TIME_WINDOW_MS && isHighBurstSimilarity(prev, cur, embeddingsById)) {
                currentGroup.add(cur)
            } else {
                if (currentGroup.size >= 2) {
                    val stackId = currentGroup.minOf { it.id }
                    stacks += BurstStack(stackId = stackId, items = currentGroup.toList())
                }
                currentGroup = mutableListOf(cur)
            }
        }
        if (currentGroup.size >= 2) {
            val stackId = currentGroup.minOf { it.id }
            stacks += BurstStack(stackId = stackId, items = currentGroup.toList())
        }
        return stacks
    }

    fun findBurstStackForMedia(
        mediaId: Long,
        items: List<ScreenshotItem>,
        embeddingsById: Map<Long, FloatArray> = emptyMap()
    ): BurstStack? {
        if (items.size < 2) return null
        val target = items.firstOrNull { it.id == mediaId } ?: return null
        val targetTs = effectiveTimestampMs(target)
        val nearbyWindow = items.filter {
            !it.isVideo && !it.isRecycled && !it.isHidden &&
                abs(effectiveTimestampMs(it) - targetTs) <= BURST_TIME_WINDOW_MS * 4L
        }
        return buildBurstStacks(nearbyWindow, embeddingsById)
            .firstOrNull { stack -> stack.items.any { it.id == mediaId } }
    }

    suspend fun evaluateBurstScores(
        context: Context,
        stack: BurstStack
    ): List<BurstShotScore> = withContext(Dispatchers.Default) {
        if (stack.items.isEmpty()) return@withContext emptyList()
        val appContext = context.applicationContext ?: context
        val detector = FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
                .setMinFaceSize(0.08f)
                .build()
        )

        data class RawMetrics(
            val item: ScreenshotItem,
            val sharpness: Float,
            val eyeOpen: Float?,
            val smile: Float?,
            val faceCount: Int
        )

        val rawList = try {
            stack.items.map { item ->
                val bmp = ImageEditorPipeline.decodeBoundedBitmap(
                    context = appContext,
                    uri = item.uri,
                    filePath = item.filePath,
                    maxDimension = 720,
                    imageId = item.id
                )
                if (bmp == null) {
                    RawMetrics(item, 0f, null, null, 0)
                } else {
                    val sharpness = computeBitmapSharpness(bmp)
                    val faces = suspendCancellableCoroutine { cont ->
                        detector.process(InputImage.fromBitmap(bmp, 0))
                            .addOnSuccessListener { list -> if (cont.isActive) cont.resume(list) }
                            .addOnFailureListener { if (cont.isActive) cont.resume(emptyList()) }
                            .addOnCompleteListener { if (!bmp.isRecycled) bmp.recycle() }
                    }

                    val eyeVals = faces.mapNotNull { face ->
                        val l = face.leftEyeOpenProbability
                        val r = face.rightEyeOpenProbability
                        when {
                            l != null && r != null && l >= 0f && r >= 0f -> (l + r) * 0.5f
                            l != null && l >= 0f -> l
                            r != null && r >= 0f -> r
                            else -> null
                        }
                    }
                    val smileVals = faces.mapNotNull { face ->
                        face.smilingProbability?.takeIf { it >= 0f }
                    }
                    RawMetrics(
                        item = item,
                        sharpness = sharpness,
                        eyeOpen = if (eyeVals.isNotEmpty()) eyeVals.average().toFloat() else null,
                        smile = if (smileVals.isNotEmpty()) smileVals.average().toFloat() else null,
                        faceCount = faces.size
                    )
                }
            }
        } finally {
            runCatching { detector.close() }
        }

        val maxSharp = rawList.maxOfOrNull { it.sharpness }?.coerceAtLeast(1e-3f) ?: 1f
        val scored = rawList.map { m ->
            val normSharp = (m.sharpness / maxSharp).coerceIn(0f, 1f)
            val composite = computeCompositeBestShotScore(
                eyeOpenAvg = m.eyeOpen,
                smileProb = m.smile,
                normalizedSharpness = normSharp,
                faceCount = m.faceCount
            )
            BurstShotScore(
                itemId = m.item.id,
                compositeScore = composite,
                sharpnessScore = m.sharpness,
                eyeOpenProbability = m.eyeOpen,
                smileProbability = m.smile,
                faceCount = m.faceCount
            )
        }
        val bestId = scored.maxByOrNull { it.compositeScore }?.itemId
        scored.map { it.copy(isBestShot = it.itemId == bestId) }
    }

    private fun computeBitmapSharpness(bitmap: Bitmap): Float {
        val targetW = bitmap.width.coerceAtMost(240).coerceAtLeast(16)
        val scale = targetW.toFloat() / bitmap.width.coerceAtLeast(1).toFloat()
        val targetH = (bitmap.height * scale).toInt().coerceAtLeast(16)
        val scaled = if (bitmap.width > targetW) {
            Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
        } else {
            bitmap
        }
        val pixels = IntArray(scaled.width * scaled.height)
        scaled.getPixels(pixels, 0, scaled.width, 0, 0, scaled.width, scaled.height)
        val score = FaceClusterMatcher.computeLaplacianVariance(pixels, scaled.width, scaled.height)
        if (scaled !== bitmap && !scaled.isRecycled) scaled.recycle()
        return score
    }
}
