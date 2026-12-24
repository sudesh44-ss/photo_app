package com.example.photo.engine.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.util.Log
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.Tensor
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class FacePoseBucket {
    FRONT,
    LEFT_ANGLE,
    RIGHT_ANGLE,
    ALT_LOOK;

    companion object {
        fun fromRaw(raw: String?): FacePoseBucket {
            if (raw.isNullOrBlank()) return FRONT
            return entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: FRONT
        }

        fun fromAngles(headEulerAngleY: Float, headEulerAngleZ: Float = 0f): FacePoseBucket = when {
            headEulerAngleY <= -15f -> LEFT_ANGLE
            headEulerAngleY >= 15f -> RIGHT_ANGLE
            abs(headEulerAngleZ) >= 15f -> ALT_LOOK
            else -> FRONT
        }
    }
}

data class PoseAnchor(
    val embedding: FloatArray,
    val poseBucket: FacePoseBucket = FacePoseBucket.FRONT,
    val yawDeg: Float = 0f,
    val qualityScore: Float = 0f
)

data class MultiAnchorPersonTarget(
    val personId: Long,
    val centroidEmbedding: FloatArray,
    val exemplarEmbeddings: List<FloatArray>,
    val photoCount: Int,
    val avatarScore: Float,
    val gender: FaceGender = FaceGender.UNKNOWN,
    val poseAnchors: List<PoseAnchor> = emptyList(),
    val lastSeenTimestampMs: Long = 0L
)

data class HighPrecisionFaceAssignment(
    val faceIndex: Int,
    val matchedPersonId: Long?,
    val bestCandidatePersonId: Long?,
    val bestSimilarity: Float,
    val runnerUpPersonId: Long?,
    val runnerUpSimilarity: Float,
    val margin: Float,
    val isAmbiguousLookalike: Boolean,
    val isTransitiveBridge: Boolean = false
)

data class ClusterMergeInput(
    val personId: Long,
    val name: String?,
    val photoCount: Int,
    val centroidEmbedding: FloatArray,
    val exemplarEmbeddings: List<FloatArray> = emptyList(),
    val avatarScore: Float = 0f,
    val gender: FaceGender = FaceGender.UNKNOWN,
    val poseAnchors: List<PoseAnchor> = emptyList()
)

/**
 * 100% On-Device 512D ArcFace / GhostFaceNet Face Recognition & Lookalike Guard.
 *
 * - Performs 5-point facial landmark similarity alignment (`112x112` ArcFace canonical template).
 * - Extracts L2-normalized **512-dimensional** face embeddings via `models/arcface_512.tflite`
 *   (with NNAPI / GPU / 4-thread CPU XNNPACK acceleration).
 * - Prevents false merges on lookalikes / siblings / twins via top-3 multi-anchor matching,
 *   strict `>= 0.78f` auto-merge similarity, and `>= 0.06f` margin gap over runner-up.
 */
class HighPrecisionFaceEngine(private val context: Context) {

    private val appContext = context.applicationContext ?: context
    private val inferenceMutex = Mutex()

    init {
        AiResourceLifecycleCoordinator.registerIdleReleaser("HighPrecisionFaceEngine") {
            releaseIfIdle()
        }
    }

    @Volatile
    private var interpreter: Interpreter? = null

    @Volatile
    private var modelChecked = false

    @Volatile
    private var gpuDelegateRef: AutoCloseable? = null

    val isReady: Boolean
        get() = getOrLoadInterpreter() != null

    val embeddingDimension: Int
        get() = synchronized(this) {
            val interp = getOrLoadInterpreter() ?: return ARCFACE_EMBEDDING_DIM
            runCatching { interp.getOutputTensor(0).shape().lastOrNull()?.takeIf { it > 0 } }
                .getOrNull() ?: ARCFACE_EMBEDDING_DIM
        }

    /**
     * Safely releases the LiteRT Interpreter and GPU delegate ONLY if no inference is active.
     * Closes Interpreter before its GPU delegate and resets [modelChecked] for lazy recreation.
     */
    fun releaseIfIdle(): Boolean {
        if (!inferenceMutex.tryLock()) return false
        return try {
            synchronized(this) {
                val interp = interpreter
                val delegate = gpuDelegateRef
                if (interp == null && delegate == null) return false
                interpreter = null
                gpuDelegateRef = null
                modelChecked = false
                runCatching { interp?.close() }
                runCatching { delegate?.close() }
                true
            }
        } finally {
            inferenceMutex.unlock()
        }
    }

    private fun getOrLoadInterpreter(): Interpreter? {
        if (interpreter != null) return interpreter
        if (modelChecked) return null
        synchronized(this) {
            if (interpreter != null) return interpreter
            if (modelChecked) return null
            modelChecked = true
            val buffer = loadModelBuffer(MODEL_CANDIDATES) ?: return null
            val loaded = try {
                val gpuClass = Class.forName("org.tensorflow.lite.gpu.GpuDelegate")
                val gpuInstance = gpuClass.getDeclaredConstructor().newInstance()
                val delegate = gpuInstance as? AutoCloseable
                val opts = Interpreter.Options().apply {
                    setNumThreads(4)
                    addDelegate(gpuInstance as org.tensorflow.lite.Delegate)
                }
                buffer.rewind()
                Interpreter(buffer, opts).also { gpuDelegateRef = delegate }
            } catch (_: Throwable) {
                try {
                    buffer.rewind()
                    Interpreter(
                        buffer,
                        Interpreter.Options().apply {
                            setNumThreads(4)
                            setUseNNAPI(true)
                        }
                    )
                } catch (_: Throwable) {
                    try {
                        buffer.rewind()
                        Interpreter(
                            buffer,
                            Interpreter.Options().apply {
                                setNumThreads(4)
                                setUseXNNPACK(true)
                            }
                        )
                    } catch (_: Throwable) {
                        try {
                            buffer.rewind()
                            Interpreter(buffer, Interpreter.Options().setNumThreads(4))
                        } catch (e: Throwable) {
                            Log.w(TAG, "Failed initializing ArcFace 512D interpreter: ${e.message}")
                            null
                        }
                    }
                }
            }
            if (loaded != null) {
                val outDim = loaded.getOutputTensor(0).shape().lastOrNull() ?: ARCFACE_EMBEDDING_DIM
                Log.i(TAG, "Loaded 512D ArcFace/GhostFaceNet model (outputDim=$outDim)")
            }
            interpreter = loaded
            return loaded
        }
    }

    suspend fun extract512Embedding(
        sourceBitmap: Bitmap,
        candidate: DetectedFaceCandidate,
        fallbackAlignedCrop: Bitmap? = null
    ): FloatArray = inferenceMutex.withLock {
        if (sourceBitmap.isRecycled) return@withLock FloatArray(0)
        val extractor = FaceEmbeddingExtractor.getInstance(appContext)
        val layout = extractor.getInputLayoutSafe() ?: return@withLock FloatArray(0)
        val inputSize = layout.inputSize
        val rawAligned = alignFace5Point(sourceBitmap, candidate, inputSize)
            ?: FaceAligner.alignFace(sourceBitmap, candidate, inputSize)
            ?: fallbackAlignedCrop?.takeIf { !it.isRecycled }?.let {
                if (it.width == inputSize && it.height == inputSize) it
                else Bitmap.createScaledBitmap(it, inputSize, inputSize, true)
            }
            ?: return@withLock FloatArray(0)
        // Stage 4: Conditional YUV CLAHE (4x4 grid, clipLimit = 2.5f) ONLY when avgBrightness < 75.0
        val alignedBitmap = FaceLightingEnhancer.enhanceIfDimLight(rawAligned)
        if (rawAligned !== fallbackAlignedCrop && rawAligned !== alignedBitmap && !rawAligned.isRecycled) {
            rawAligned.recycle()
        }

        val shouldRecycleAligned = alignedBitmap !== fallbackAlignedCrop
        try {
            if (alignedBitmap.isRecycled) return@withLock FloatArray(0)
            val pixelCount = inputSize * inputSize
            val pixels = IntArray(pixelCount)
            alignedBitmap.getPixels(pixels, 0, inputSize, 0, 0, inputSize, inputSize)

            val primaryEmb = extractor.extractEmbeddingFromPixels(pixels, inputSize)
            if (primaryEmb.isEmpty()) return@withLock FloatArray(0)

            if (abs(candidate.headEulerAngleY) >= MIRROR_AUGMENT_MIN_YAW_DEG) {
                val mirroredPixels = flipHorizontalPixels(pixels, inputSize, inputSize)
                val mirrorEmb = extractor.extractEmbeddingFromPixels(mirroredPixels, inputSize)
                if (mirrorEmb.size == primaryEmb.size) {
                    return@withLock averageL2Embeddings(primaryEmb, mirrorEmb)
                }
            }
            primaryEmb
        } catch (e: Throwable) {
            Log.w(TAG, "512D ArcFace inference error: ${e.message}")
            FloatArray(0)
        } finally {
            if (shouldRecycleAligned && !alignedBitmap.isRecycled) {
                alignedBitmap.recycle()
            }
        }
    }

    private fun runArcFaceOnPixels(
        model: Interpreter,
        inputTensor: Tensor,
        pixels: IntArray,
        inputSize: Int
    ): FloatArray {
        val pixelCount = inputSize * inputSize
        val inputBuf = when (inputTensor.dataType()) {
            DataType.INT8 -> {
                val q = inputTensor.quantizationParams()
                ByteBuffer.allocateDirect(pixelCount * 3).order(ByteOrder.nativeOrder()).apply {
                    for (px in pixels) {
                        put((((((px shr 16) and 0xFF) - 127.5f) / 128f) / q.scale + q.zeroPoint).roundToInt().coerceIn(-128, 127).toByte())
                        put((((((px shr 8) and 0xFF) - 127.5f) / 128f) / q.scale + q.zeroPoint).roundToInt().coerceIn(-128, 127).toByte())
                        put(((((px and 0xFF) - 127.5f) / 128f) / q.scale + q.zeroPoint).roundToInt().coerceIn(-128, 127).toByte())
                    }
                    rewind()
                }
            }
            DataType.UINT8 -> {
                val q = inputTensor.quantizationParams()
                ByteBuffer.allocateDirect(pixelCount * 3).order(ByteOrder.nativeOrder()).apply {
                    for (px in pixels) {
                        put((((((px shr 16) and 0xFF) - 127.5f) / 128f) / q.scale + q.zeroPoint).roundToInt().coerceIn(0, 255).toByte())
                        put((((((px shr 8) and 0xFF) - 127.5f) / 128f) / q.scale + q.zeroPoint).roundToInt().coerceIn(0, 255).toByte())
                        put(((((px and 0xFF) - 127.5f) / 128f) / q.scale + q.zeroPoint).roundToInt().coerceIn(0, 255).toByte())
                    }
                    rewind()
                }
            }
            else -> {
                ByteBuffer.allocateDirect(4 * pixelCount * 3).order(ByteOrder.nativeOrder()).apply {
                    for (px in pixels) {
                        putFloat((((px shr 16) and 0xFF) - 127.5f) / 128f)
                        putFloat((((px shr 8) and 0xFF) - 127.5f) / 128f)
                        putFloat(((px and 0xFF) - 127.5f) / 128f)
                    }
                    rewind()
                }
            }
        }

        val outTensor = model.getOutputTensor(0)
        val dim = outTensor.shape().lastOrNull()?.takeIf { it > 0 } ?: ARCFACE_EMBEDDING_DIM
        val rawFloatOut = when (outTensor.dataType()) {
            DataType.INT8 -> {
                val q = outTensor.quantizationParams()
                val outArr = Array(1) { ByteArray(dim) }
                model.run(inputBuf, outArr)
                FloatArray(dim) { i -> (outArr[0][i].toInt() - q.zeroPoint) * q.scale }
            }
            DataType.UINT8 -> {
                val q = outTensor.quantizationParams()
                val outArr = Array(1) { ByteArray(dim) }
                model.run(inputBuf, outArr)
                FloatArray(dim) { i -> ((outArr[0][i].toInt() and 0xFF) - q.zeroPoint) * q.scale }
            }
            else -> {
                val outArr = Array(1) { FloatArray(dim) }
                model.run(inputBuf, outArr)
                outArr[0]
            }
        }
        return l2Normalize(rawFloatOut)
    }

    /**
     * Aligns an upright face using all 5 facial landmarks (`leftEye, rightEye, nose, mouthLeft, mouthRight`)
     * mapped via least-squares similarity transform onto the canonical `112x112` ArcFace template.
     */
    fun alignFace5Point(
        source: Bitmap,
        candidate: DetectedFaceCandidate,
        targetSize: Int = INPUT_SIZE_PX
    ): Bitmap? {
        val pts = canonicalize5PointCorrespondences(candidate, targetSize) ?: return null
        val srcPoints = pts.first
        val dstPoints = pts.second
        val matrixValues = solveSimilarityMatrix(srcPoints, dstPoints) ?: return null
        val matrix = Matrix().apply { setValues(matrixValues) }
        val aligned = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
        aligned.eraseColor(Color.BLACK)
        Canvas(aligned).drawBitmap(source, matrix, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        return aligned
    }

    fun isValidHumanAvatarFile(avatarPath: String): Boolean {
        if (avatarPath.isBlank()) return true
        val f = java.io.File(avatarPath)
        if (!f.exists() || !f.isFile) return true
        val bmp = try {
            android.graphics.BitmapFactory.decodeFile(avatarPath)
        } catch (_: Throwable) {
            null
        } ?: return true
        return try {
            !isLikelyMonochromeTextCrop(bmp) && RealHumanFaceValidator.isBitmapRealHumanFace(bmp)
        } finally {
            if (!bmp.isRecycled) bmp.recycle()
        }
    }

    fun close(): Boolean = releaseIfIdle()

    private fun loadModelBuffer(candidates: List<String>): ByteBuffer? {
        for (path in candidates) {
            try {
                val afd = appContext.assets.openFd(path)
                val fis = FileInputStream(afd.fileDescriptor)
                return fis.channel.map(FileChannel.MapMode.READ_ONLY, afd.startOffset, afd.declaredLength)
            } catch (_: Exception) {
            }
            try {
                val bytes = appContext.assets.open(path).use { it.readBytes() }
                return ByteBuffer.allocateDirect(bytes.size).apply {
                    order(ByteOrder.nativeOrder())
                    put(bytes)
                    rewind()
                }
            } catch (_: Exception) {
            }
        }
        return null
    }

    companion object {
        private const val TAG = "HighPrecisionFaceEngine"
        const val INPUT_SIZE_PX = 112
        const val ARCFACE_EMBEDDING_DIM = 512
        const val TOP_EXEMPLARS_PER_PERSON = 8
        const val MAX_ANCHORS_PER_POSE_BUCKET = 2
        const val MIRROR_AUGMENT_MIN_YAW_DEG = 14f

        // Pose-Aware & Complete-Linkage Guarded Identity Matching:
        // - Core Match: centroid >= 0.65f or same-pose >= 0.70f / cross-angle >= 0.64f AND minMemberSim >= 0.52f
        // - Pass 2 Safe Secondary Attachment: 0.58f..0.65f ONLY to verified core clusters (photoCount >= 2)
        //   while still enforcing minMemberSim >= 0.50f and rival margin >= 0.06f (zero snowball chain drift).
        const val SAME_POSE_COSINE_THRESHOLD = 0.70f
        const val CROSS_ANGLE_COSINE_THRESHOLD = 0.64f
        const val CONSOLIDATION_CROSS_ANGLE_THRESHOLD = 0.65f
        const val COMPLETE_LINKAGE_CORE_CENTROID_THRESHOLD = 0.65f
        const val COMPLETE_LINKAGE_MIN_MEMBER_THRESHOLD = 0.52f
        const val SECONDARY_PASS_ATTACH_THRESHOLD = 0.58f
        const val SECONDARY_PASS_MIN_MEMBER_THRESHOLD = 0.50f
        const val INTER_CLUSTER_COLLAPSE_WARNING_THRESHOLD = 0.45f
        const val SAME_POSE_MARGIN_GAP = 0.06f
        const val CROSS_ANGLE_MARGIN_GAP = 0.05f

        // 6-Stage Multi-Anchor + Event-Window + Margin Gap Rules
        const val SIX_STAGE_MAX_ANCHORS_PER_PERSON = 5
        const val SIX_STAGE_MIN_ANCHOR_QUALITY = 0.75f
        const val SIX_STAGE_MIN_YAW_DIVERSITY_DEG = 10f
        const val EVENT_WINDOW_MS = 900_000L // 15 minutes
        const val EVENT_WINDOW_MIN_BASE_SCORE = 0.64f
        const val EVENT_WINDOW_CONTEXT_BOOST = 0.06f
        const val SIX_STAGE_AUTO_ASSIGN_THRESHOLD = 0.72f
        const val SIX_STAGE_REVIEW_LOWER_BOUND = 0.58f
        const val SIX_STAGE_MARGIN_GAP = 0.08f
        const val SIX_STAGE_NEW_CLUSTER_MIN_QUALITY = 0.70f
        const val SIX_STAGE_NEW_CLUSTER_MAX_ABS_YAW = 20f

        /**
         * Evaluates weighted multi-anchor similarity (`0.65 * maxSim + 0.35 * top3AvgSim`)
         * and applies the +0.06 15-minute Event-Window boost when `baseScore >= 0.64f`.
         */
        fun computeSixStageEnsembleScore(
            faceEmbedding: FloatArray,
            person: MultiAnchorPersonTarget,
            isInEventWindow: Boolean
        ): Float {
            val dim = faceEmbedding.size
            if (dim == 0) return 0f
            val sims = buildList {
                for (pa in person.poseAnchors) {
                    if (pa.embedding.size == dim) add(cosineSimilarity(faceEmbedding, pa.embedding))
                }
                if (isEmpty()) {
                    for (ex in person.exemplarEmbeddings) {
                        if (ex.size == dim) add(cosineSimilarity(faceEmbedding, ex))
                    }
                }
                if (person.centroidEmbedding.size == dim) {
                    add(cosineSimilarity(faceEmbedding, person.centroidEmbedding))
                }
            }.sortedDescending()
            if (sims.isEmpty()) return 0f
            val maxAnchor = sims.first()
            val top3Count = minOf(3, sims.size)
            val top3Avg = sims.take(top3Count).average().toFloat()
            val baseScore = (0.65f * maxAnchor + 0.35f * top3Avg).coerceIn(-1f, 1f)
            return if (isInEventWindow && baseScore >= EVENT_WINDOW_MIN_BASE_SCORE) {
                (baseScore + EVENT_WINDOW_CONTEXT_BOOST).coerceAtMost(1.0f)
            } else {
                baseScore
            }
        }

        /**
         * Returns true when a newly assigned face satisfies anchor promotion diversity criteria
         * (`MAX_ANCHORS = 5`, `qualityScore >= 0.75f`, `abs(yaw - existingYaw) >= 10 deg`).
         */
        fun shouldUpdateAnchorsIfBetter(
            qualityScore: Float,
            yawAngle: Float,
            existingAnchors: List<PoseAnchor>,
            maxAnchors: Int = SIX_STAGE_MAX_ANCHORS_PER_PERSON
        ): Boolean {
            if (qualityScore < SIX_STAGE_MIN_ANCHOR_QUALITY) return false
            if (existingAnchors.isEmpty()) return true
            val isAngleDiverse = existingAnchors.all { existing ->
                abs(yawAngle - existing.yawDeg) >= SIX_STAGE_MIN_YAW_DIVERSITY_DEG
            }
            if (existingAnchors.size < maxAnchors) {
                return isAngleDiverse || existingAnchors.any { qualityScore > it.qualityScore }
            }
            val lowestQuality = existingAnchors.minOf { it.qualityScore }
            return isAngleDiverse && qualityScore > lowestQuality
        }

        /**
         * Enforces strict quality & frontal-pose gate before spawning a brand-new cluster.
         */
        fun shouldCreateSixStageCluster(
            bestScore: Float,
            sharpnessVariance: Double,
            normalizedQualityScore: Float,
            yawAngle: Float,
            blockedByCompleteLinkage: Boolean = false
        ): Boolean {
            if (!blockedByCompleteLinkage && bestScore >= SIX_STAGE_REVIEW_LOWER_BOUND) return false
            return sharpnessVariance >= FaceMathUtils.MIN_NEW_CLUSTER_SHARPNESS &&
                normalizedQualityScore >= SIX_STAGE_NEW_CLUSTER_MIN_QUALITY &&
                abs(yawAngle) <= SIX_STAGE_NEW_CLUSTER_MAX_ABS_YAW
        }

        const val AUTO_MERGE_COSINE_THRESHOLD = SAME_POSE_COSINE_THRESHOLD
        const val MIN_TOP2_ANCHOR_MEAN = 0.68f
        const val TRANSITIVE_BRIDGE_THRESHOLD = CROSS_ANGLE_COSINE_THRESHOLD
        const val LOOKALIKE_REVIEW_LOWER_BOUND = 0.60f
        const val MIN_LOOKALIKE_MARGIN_GAP = SAME_POSE_MARGIN_GAP
        const val ANCHOR_DIVERSITY_MIN_SIM = 0.62f
        const val ANCHOR_DIVERSITY_MAX_SIM = 0.94f
        const val MIN_FACE_ASPECT_RATIO = RealHumanFaceValidator.MIN_STRICT_ASPECT_RATIO
        const val MAX_FACE_ASPECT_RATIO = RealHumanFaceValidator.MAX_STRICT_ASPECT_RATIO
        const val MAX_SCREENSHOT_TEXT_BOX_COVERAGE = RealHumanFaceValidator.MAX_OCR_OVERLAP_RATIO

        fun flipHorizontalPixels(pixels: IntArray, width: Int, height: Int): IntArray {
            if (width <= 1 || height <= 0 || pixels.size < width * height) return pixels
            val out = IntArray(width * height)
            for (y in 0 until height) {
                val rowOff = y * width
                for (x in 0 until width) {
                    out[rowOff + x] = pixels[rowOff + (width - 1 - x)]
                }
            }
            return out
        }

        fun averageL2Embeddings(a: FloatArray, b: FloatArray): FloatArray {
            if (a.isEmpty()) return b
            if (b.isEmpty() || a.size != b.size) return a
            val sum = FloatArray(a.size) { i -> a[i] + b[i] }
            return l2Normalize(sum)
        }

        fun hasValidFaceAspectRatio(box: PixelBox): Boolean {
            if (box.width <= 0f || box.height <= 0f) return false
            val aspect = box.width / box.height
            return aspect in MIN_FACE_ASPECT_RATIO..MAX_FACE_ASPECT_RATIO
        }

        fun computeOcrBlockOverlapRatio(faceBox: PixelBox, textBoxes: List<PixelBox>): Float {
            val faceArea = faceBox.area
            if (faceArea <= 1f || textBoxes.isEmpty()) return 0f
            var coveredArea = 0f
            for (tb in textBoxes) {
                val iLeft = max(faceBox.left, tb.left)
                val iTop = max(faceBox.top, tb.top)
                val iRight = minOf(faceBox.right, tb.right)
                val iBottom = minOf(faceBox.bottom, tb.bottom)
                if (iRight > iLeft && iBottom > iTop) {
                    coveredArea += (iRight - iLeft) * (iBottom - iTop)
                }
            }
            return (coveredArea / faceArea).coerceIn(0f, 1f)
        }

        /**
         * Delegates to [RealHumanFaceValidator.validateGeometryPoseAndOcr] enforcing
         * 64x64 min size, 0.68..1.35 aspect ratio, 5-point anatomical geometry, pose bounds,
         * and OCR text-box rejection (> 15% overlap or >= 2 words).
         */
        fun validateHumanFaceCandidate(
            candidate: DetectedFaceCandidate,
            isScreenshot: Boolean,
            ocrCoverageRatio: Float = 0f,
            hasTextHeavyScreenshotFallback: Boolean = false,
            ocrWordCount: Int = 0
        ): Boolean {
            if (isScreenshot && hasTextHeavyScreenshotFallback &&
                (candidate.mouthLeftX == null || candidate.mouthRightX == null)
            ) {
                return false
            }
            return RealHumanFaceValidator.validateGeometryPoseAndOcr(
                candidate = candidate,
                ocrMetrics = OcrBoxMetrics(
                    overlapAreaRatio = ocrCoverageRatio,
                    overlappingWordCount = ocrWordCount
                )
            )
        }

        fun shouldAddDiverseAnchor(
            candidateEmbedding: FloatArray,
            existingAnchors: List<FloatArray>,
            maxAnchors: Int = TOP_EXEMPLARS_PER_PERSON
        ): Boolean {
            if (candidateEmbedding.isEmpty()) return false
            if (existingAnchors.size >= maxAnchors) return false
            if (existingAnchors.isEmpty()) return true
            val matchingDim = existingAnchors.filter { it.size == candidateEmbedding.size }
            if (matchingDim.isEmpty()) return true
            val maxSim = matchingDim.maxOf { cosineSimilarity(candidateEmbedding, it) }
            return maxSim in ANCHOR_DIVERSITY_MIN_SIM..ANCHOR_DIVERSITY_MAX_SIM
        }

        fun shouldAddPoseBucketAnchor(
            candidateEmbedding: FloatArray,
            candidateBucket: FacePoseBucket,
            existingPoseAnchors: List<PoseAnchor>,
            maxTotalAnchors: Int = TOP_EXEMPLARS_PER_PERSON,
            maxPerBucket: Int = MAX_ANCHORS_PER_POSE_BUCKET
        ): Boolean {
            if (candidateEmbedding.isEmpty()) return false
            if (existingPoseAnchors.size >= maxTotalAnchors) return false
            val bucketAnchors = existingPoseAnchors.filter {
                it.poseBucket == candidateBucket && it.embedding.size == candidateEmbedding.size
            }
            if (bucketAnchors.size >= maxPerBucket) return false
            if (bucketAnchors.isEmpty()) return true
            val maxBucketSim = bucketAnchors.maxOf { cosineSimilarity(candidateEmbedding, it.embedding) }
            return maxBucketSim <= ANCHOR_DIVERSITY_MAX_SIM
        }

        /**
         * Detects bimodal monochrome / low-chroma text-page crops (e.g. black text on white background
         * or white text on pure black dark-mode background) that carry no human skin/tonal distribution.
         */
        fun isLikelyMonochromeTextCrop(crop: Bitmap): Boolean {
            if (crop.isRecycled || crop.width < 16 || crop.height < 16) return false
            val w = crop.width
            val h = crop.height
            val stepX = max(1, w / 24)
            val stepY = max(1, h / 24)
            var count = 0
            var extremeMonoCount = 0
            var midtoneCount = 0
            var chromaSum = 0.0
            var y = 0
            while (y < h) {
                var x = 0
                while (x < w) {
                    val px = crop.getPixel(x, y)
                    val r = (px shr 16) and 0xFF
                    val g = (px shr 8) and 0xFF
                    val b = px and 0xFF
                    val maxC = maxOf(r, g, b)
                    val minC = minOf(r, g, b)
                    chromaSum += (maxC - minC)
                    val luma = 0.299f * r + 0.587f * g + 0.114f * b
                    if (luma > 220f || luma < 42f) {
                        extremeMonoCount++
                    } else if (luma in 60f..200f) {
                        midtoneCount++
                    }
                    count++
                    x += stepX
                }
                y += stepY
            }
            if (count == 0) return false
            val avgChroma = chromaSum / count.toDouble()
            val extremeFraction = extremeMonoCount.toFloat() / count.toFloat()
            val midtoneFraction = midtoneCount.toFloat() / count.toFloat()
            return avgChroma < 8.5 && extremeFraction > 0.74f && midtoneFraction < 0.18f
        }

        val MODEL_CANDIDATES = listOf(
            "models/ghostface_512_int8.tflite",
            "models/edgeface_s_int8.tflite",
            "models/arcface_512.tflite",
            "arcface_512.tflite",
            "models/ghostfacenet_float16.tflite"
        )

        // Canonical ArcFace 112x112 5-point reference coordinates (viewer left/right eyes, nose, mouth corners)
        private val ARCFACE_REF_112 = arrayOf(
            floatArrayOf(38.2946f, 51.6963f),
            floatArrayOf(73.5318f, 51.5014f),
            floatArrayOf(56.0252f, 71.7366f),
            floatArrayOf(41.5493f, 92.3655f),
            floatArrayOf(70.7299f, 92.2041f)
        )

        /**
         * Canonicalizes ML Kit's anatomical eye/mouth landmarks by viewer x-coordinate so
         * viewer-left eye always aligns to `(38.29, 51.70)` without mirror inversions.
         */
        fun canonicalize5PointCorrespondences(
            candidate: DetectedFaceCandidate,
            targetSize: Int = INPUT_SIZE_PX
        ): Pair<List<Pair<Float, Float>>, List<Pair<Float, Float>>>? {
            val leX = candidate.leftEyeX ?: return null
            val leY = candidate.leftEyeY ?: return null
            val reX = candidate.rightEyeX ?: return null
            val reY = candidate.rightEyeY ?: return null
            val nX = candidate.noseX ?: return null
            val nY = candidate.noseY ?: return null
            val mlX = candidate.mouthLeftX ?: return null
            val mlY = candidate.mouthLeftY ?: return null
            val mrX = candidate.mouthRightX ?: return null
            val mrY = candidate.mouthRightY ?: return null

            val (vLeftEye, vRightEye) = if (leX <= reX) {
                (leX to leY) to (reX to reY)
            } else {
                (reX to reY) to (leX to leY)
            }
            val (vLeftMouth, vRightMouth) = if (mlX <= mrX) {
                (mlX to mlY) to (mrX to mrY)
            } else {
                (mrX to mrY) to (mlX to mlY)
            }

            val scale = targetSize.toFloat() / INPUT_SIZE_PX.toFloat()
            val src = listOf(vLeftEye, vRightEye, nX to nY, vLeftMouth, vRightMouth)
            val dst = ARCFACE_REF_112.map { (it[0] * scale) to (it[1] * scale) }
            return src to dst
        }

        /**
         * Solves least-squares 2D similarity transform (`scale + rotation + translation`)
         * mapping [source] landmarks to [destination] coordinates. Returns 3x3 Android Matrix values.
         */
        fun solveSimilarityMatrix(
            source: List<Pair<Float, Float>>,
            destination: List<Pair<Float, Float>>
        ): FloatArray? {
            if (source.size != destination.size || source.size < 2) return null
            var srcCx = 0.0
            var srcCy = 0.0
            var dstCx = 0.0
            var dstCy = 0.0
            for (i in source.indices) {
                srcCx += source[i].first
                srcCy += source[i].second
                dstCx += destination[i].first
                dstCy += destination[i].second
            }
            srcCx /= source.size
            srcCy /= source.size
            dstCx /= source.size
            dstCy /= source.size

            var denom = 0.0
            var aNum = 0.0
            var bNum = 0.0
            for (i in source.indices) {
                val sx = source[i].first - srcCx
                val sy = source[i].second - srcCy
                val dx = destination[i].first - dstCx
                val dy = destination[i].second - dstCy
                denom += sx * sx + sy * sy
                aNum += sx * dx + sy * dy
                bNum += sx * dy - sy * dx
            }
            if (denom < 1e-4) return null
            val a = (aNum / denom).toFloat()
            val b = (bNum / denom).toFloat()
            val tx = (dstCx - a * srcCx + b * srcCy).toFloat()
            val ty = (dstCy - b * srcCx - a * srcCy).toFloat()
            return floatArrayOf(a, -b, tx, b, a, ty, 0f, 0f, 1f)
        }

        fun maxMultiAnchorSimilarity(
            faceEmbedding: FloatArray,
            person: MultiAnchorPersonTarget
        ): Float {
            var best = if (person.centroidEmbedding.size == faceEmbedding.size) {
                cosineSimilarity(faceEmbedding, person.centroidEmbedding)
            } else {
                0f
            }
            for (ex in person.exemplarEmbeddings) {
                if (ex.size == faceEmbedding.size) {
                    best = max(best, cosineSimilarity(faceEmbedding, ex))
                }
            }
            return best
        }

        fun top2AnchorMeanSimilarity(
            faceEmbedding: FloatArray,
            person: MultiAnchorPersonTarget
        ): Pair<Float, Float> {
            val scores = buildList {
                if (person.exemplarEmbeddings.isNotEmpty()) {
                    for (ex in person.exemplarEmbeddings) {
                        if (ex.size == faceEmbedding.size) add(cosineSimilarity(faceEmbedding, ex))
                    }
                    if (isEmpty() && person.centroidEmbedding.size == faceEmbedding.size) {
                        add(cosineSimilarity(faceEmbedding, person.centroidEmbedding))
                    }
                } else if (person.centroidEmbedding.size == faceEmbedding.size) {
                    add(cosineSimilarity(faceEmbedding, person.centroidEmbedding))
                }
            }.sortedDescending()
            val maxSim = scores.firstOrNull() ?: 0f
            val top2Mean = if (scores.size >= 2) (scores[0] + scores[1]) * 0.5f else maxSim
            return maxSim to top2Mean
        }

        /**
         * Evaluates all faces in a photo against each person's strict multi-anchor bank:
         * - Primary match requires `maxAnchorSimilarity >= 0.72f`, `top2AnchorMean >= 0.68f`
         *   (when cluster has `>= 2` anchors), AND rival margin gap `>= 0.08f`.
         * - Clashes (`margin < 0.08f`) NEVER auto-merge into one profile.
         */
        fun assignFacesHighPrecision(
            faces: List<FaceMatchInput>,
            existingPeople: List<MultiAnchorPersonTarget>,
            autoMergeThreshold: Float = SAME_POSE_COSINE_THRESHOLD,
            transitiveBridgeThreshold: Float = CROSS_ANGLE_COSINE_THRESHOLD,
            reviewLowerBound: Float = LOOKALIKE_REVIEW_LOWER_BOUND,
            minMarginGap: Float = SAME_POSE_MARGIN_GAP,
            minTop2Mean: Float = MIN_TOP2_ANCHOR_MEAN,
            crossAngleMarginGap: Float = CROSS_ANGLE_MARGIN_GAP,
            minMemberThreshold: Float = COMPLETE_LINKAGE_MIN_MEMBER_THRESHOLD,
            excludedPersonIds: Set<Long> = emptySet(),
            capturedAtMs: Long = 0L
        ): List<HighPrecisionFaceAssignment> {
            if (faces.isEmpty()) return emptyList()
            val eligiblePeople = if (excludedPersonIds.isEmpty()) {
                existingPeople
            } else {
                existingPeople.filter { it.personId !in excludedPersonIds }
            }
            if (eligiblePeople.isEmpty()) {
                return faces.map { face ->
                    HighPrecisionFaceAssignment(
                        faceIndex = face.index,
                        matchedPersonId = null,
                        bestCandidatePersonId = null,
                        bestSimilarity = 0f,
                        runnerUpPersonId = null,
                        runnerUpSimilarity = 0f,
                        margin = 0f,
                        isAmbiguousLookalike = false,
                        isTransitiveBridge = false
                    )
                }
            }

            data class PersonScore(
                val personId: Long,
                val photoCount: Int,
                val maxSim: Float,
                val top2Mean: Float,
                val centroidSim: Float,
                val minMemberSim: Float,
                val isCrossAngle: Boolean,
                val isBurstNeighbor: Boolean = false
            )

            data class FaceEvaluation(
                val face: FaceMatchInput,
                val rankedPeople: List<PersonScore>
            )

            val evaluations = faces.map { face ->
                val dim = face.embedding.size
                val ranked = eligiblePeople
                    .mapNotNull { person ->
                        if (!FaceGenderClassifier.isGenderCompatible(face.gender, person.gender)) {
                            return@mapNotNull null
                        }
                        val anchors = buildList<PoseAnchor> {
                            if (person.poseAnchors.isNotEmpty()) {
                                for (pa in person.poseAnchors) {
                                    if (pa.embedding.size == dim) add(pa)
                                }
                            } else {
                                for (ex in person.exemplarEmbeddings) {
                                    if (ex.size == dim) add(PoseAnchor(ex, FacePoseBucket.FRONT))
                                }
                            }
                            if (isEmpty() && person.centroidEmbedding.size == dim) {
                                add(PoseAnchor(person.centroidEmbedding, FacePoseBucket.FRONT))
                            }
                        }
                        if (anchors.isEmpty()) return@mapNotNull null

                        var bestAnchorSim = -1f
                        var bestBucket = face.poseBucket
                        var minMemberSim = Float.POSITIVE_INFINITY
                        val allScores = FloatArray(anchors.size)
                        for (i in anchors.indices) {
                            val anchor = anchors[i]
                            val sim = cosineSimilarity(face.embedding, anchor.embedding)
                            allScores[i] = sim
                            if (sim < minMemberSim) minMemberSim = sim
                            if (sim > bestAnchorSim) {
                                bestAnchorSim = sim
                                bestBucket = anchor.poseBucket
                            }
                        }
                        var centroidSim = bestAnchorSim
                        if (person.centroidEmbedding.size == dim) {
                            centroidSim = cosineSimilarity(face.embedding, person.centroidEmbedding)
                            if (centroidSim < minMemberSim) minMemberSim = centroidSim
                            if (centroidSim > bestAnchorSim) {
                                bestAnchorSim = centroidSim
                                bestBucket = FacePoseBucket.FRONT
                            }
                        }
                        if (!minMemberSim.isFinite()) minMemberSim = bestAnchorSim
                        allScores.sortDescending()
                        val top2Mean = if (allScores.size >= 2) {
                            (allScores[0] + allScores[1]) * 0.5f
                        } else {
                            bestAnchorSim
                        }
                        val isBurstNeighbor = capturedAtMs > 0L &&
                            person.lastSeenTimestampMs > 0L &&
                            abs(capturedAtMs - person.lastSeenTimestampMs) <= FaceClusterMatcher.BURST_COOCCURRENCE_WINDOW_MS
                        PersonScore(
                            personId = person.personId,
                            photoCount = person.photoCount,
                            maxSim = bestAnchorSim,
                            top2Mean = top2Mean,
                            centroidSim = centroidSim,
                            minMemberSim = minMemberSim,
                            isCrossAngle = (bestBucket != face.poseBucket),
                            isBurstNeighbor = isBurstNeighbor
                        )
                    }
                    .sortedByDescending { it.maxSim }
                FaceEvaluation(face, ranked)
            }

            data class AutoMergeCandidate(
                val faceIndex: Int,
                val personId: Long,
                val bestSim: Float,
                val runnerUpId: Long?,
                val runnerUpSim: Float,
                val margin: Float,
                val isSecondaryAttachment: Boolean,
                val isPass1Core: Boolean
            )

            val autoCandidates = mutableListOf<AutoMergeCandidate>()
            for (eval in evaluations) {
                val best = eval.rankedPeople.firstOrNull() ?: continue
                val runnerUp = eval.rankedPeople.getOrNull(1)
                val margin = if (runnerUp != null) best.maxSim - runnerUp.maxSim else best.maxSim
                val burstRelax = if (best.isBurstNeighbor) FaceClusterMatcher.BURST_THRESHOLD_RELAXATION else 0f

                // Complete-Linkage Guard: blocks snowball chain merges (`Person A ~ Bridge ~ Person B`)
                val passesPass1CompleteLinkage = best.minMemberSim >= minMemberThreshold
                val pass1CoreEligible = if (!passesPass1CompleteLinkage) {
                    false
                } else if (best.isCrossAngle) {
                    val passesMargin = runnerUp == null || margin >= crossAngleMarginGap
                    val strongCentroidOrCross = best.centroidSim >= COMPLETE_LINKAGE_CORE_CENTROID_THRESHOLD ||
                        best.maxSim >= (transitiveBridgeThreshold - burstRelax).coerceAtLeast(0.60f)
                    strongCentroidOrCross && passesMargin
                } else {
                    val passesMargin = runnerUp == null || margin >= minMarginGap
                    val passesTop2 = best.top2Mean >= (minTop2Mean - burstRelax).coerceAtLeast(0.60f)
                    val passesCore = best.centroidSim >= COMPLETE_LINKAGE_CORE_CENTROID_THRESHOLD ||
                        best.maxSim >= (autoMergeThreshold - burstRelax).coerceAtLeast(0.64f)
                    passesCore && passesTop2 && passesMargin
                }

                // Pass 2: Safe Secondary Attachment for angled/cross-pose faces ONLY into verified core clusters (`photoCount >= 2`);
                // crisp straight-on FRONT vs FRONT pairs below 0.65f remain flagged as lookalikes.
                val pass2SecondaryEligible = !pass1CoreEligible &&
                    best.isCrossAngle &&
                    best.photoCount >= 2 &&
                    best.maxSim >= SECONDARY_PASS_ATTACH_THRESHOLD &&
                    best.minMemberSim >= SECONDARY_PASS_MIN_MEMBER_THRESHOLD &&
                    (runnerUp == null || margin >= minMarginGap)

                if (pass1CoreEligible || pass2SecondaryEligible) {
                    autoCandidates += AutoMergeCandidate(
                        faceIndex = eval.face.index,
                        personId = best.personId,
                        bestSim = best.maxSim,
                        runnerUpId = runnerUp?.personId,
                        runnerUpSim = runnerUp?.maxSim ?: 0f,
                        margin = margin,
                        isSecondaryAttachment = pass2SecondaryEligible || best.isCrossAngle,
                        isPass1Core = pass1CoreEligible
                    )
                }
            }
            autoCandidates.sortWith(
                compareByDescending<AutoMergeCandidate> { it.isPass1Core }
                    .thenByDescending { it.bestSim }
            )

            val claimedFaces = HashSet<Int>()
            val claimedPeople = HashSet<Long>()
            val resultByFaceIndex = HashMap<Int, HighPrecisionFaceAssignment>()

            for (cand in autoCandidates) {
                if (cand.faceIndex in claimedFaces || cand.personId in claimedPeople) continue
                claimedFaces += cand.faceIndex
                claimedPeople += cand.personId
                resultByFaceIndex[cand.faceIndex] = HighPrecisionFaceAssignment(
                    faceIndex = cand.faceIndex,
                    matchedPersonId = cand.personId,
                    bestCandidatePersonId = cand.personId,
                    bestSimilarity = cand.bestSim,
                    runnerUpPersonId = cand.runnerUpId,
                    runnerUpSimilarity = cand.runnerUpSim,
                    margin = cand.margin,
                    isAmbiguousLookalike = false,
                    isTransitiveBridge = cand.isSecondaryAttachment
                )
            }

            for (eval in evaluations) {
                if (eval.face.index in resultByFaceIndex) continue
                val availableBest = eval.rankedPeople.firstOrNull { it.personId !in claimedPeople }
                    ?: eval.rankedPeople.firstOrNull()
                val availableRunnerUp = eval.rankedPeople.firstOrNull {
                    it.personId != availableBest?.personId
                }
                val bestSim = availableBest?.maxSim ?: 0f
                val runnerSim = availableRunnerUp?.maxSim ?: 0f
                val margin = if (availableRunnerUp != null) bestSim - runnerSim else bestSim
                val blockedCompleteLinkage = availableBest != null && availableBest.minMemberSim < minMemberThreshold
                val isAmbiguous = availableBest != null && !blockedCompleteLinkage && bestSim >= reviewLowerBound
                resultByFaceIndex[eval.face.index] = HighPrecisionFaceAssignment(
                    faceIndex = eval.face.index,
                    matchedPersonId = null,
                    bestCandidatePersonId = availableBest?.personId,
                    bestSimilarity = bestSim,
                    runnerUpPersonId = availableRunnerUp?.personId,
                    runnerUpSimilarity = runnerSim,
                    margin = margin,
                    isAmbiguousLookalike = isAmbiguous,
                    isTransitiveBridge = blockedCompleteLinkage
                )
            }

            return faces.map { resultByFaceIndex.getValue(it.index) }
        }

        /**
         * Plans hierarchical multi-anchor consolidation merges `(sourcePersonId to targetPersonId)`
         * across existing stored clusters so fragmented clusters of the same person unite without
         * merging differently named individuals or colliding lookalikes within [minMarginGap].
         */
        fun planFragmentedClusterMerges(
            clusters: List<ClusterMergeInput>,
            autoMergeThreshold: Float = SAME_POSE_COSINE_THRESHOLD,
            transitiveBridgeThreshold: Float = CONSOLIDATION_CROSS_ANGLE_THRESHOLD,
            minMarginGap: Float = SAME_POSE_MARGIN_GAP,
            crossAngleMarginGap: Float = CROSS_ANGLE_MARGIN_GAP,
            maxAnchorsPerPerson: Int = TOP_EXEMPLARS_PER_PERSON,
            coOccurringPairs: Set<Pair<Long, Long>> = emptySet()
        ): List<Pair<Long, Long>> {
            if (clusters.size <= 1) return emptyList()

            fun coOccurKey(a: Long, b: Long): Pair<Long, Long> = minOf(a, b) to maxOf(a, b)
            val blockedPairs = coOccurringPairs.map { coOccurKey(it.first, it.second) }.toMutableSet()

            fun selectBalancedPoseAnchors(anchors: List<PoseAnchor>): List<PoseAnchor> {
                val valid = anchors.filter { it.embedding.isNotEmpty() }
                if (valid.size <= maxAnchorsPerPerson) return valid
                val chosen = mutableListOf<PoseAnchor>()
                for (bucket in FacePoseBucket.entries) {
                    chosen += valid.filter { it.poseBucket == bucket }.take(MAX_ANCHORS_PER_POSE_BUCKET)
                }
                return chosen.take(maxAnchorsPerPerson)
            }

            val active = clusters.map { c ->
                val basePoseAnchors = if (c.poseAnchors.isNotEmpty()) {
                    c.poseAnchors
                } else {
                    buildList {
                        if (c.centroidEmbedding.isNotEmpty()) add(PoseAnchor(c.centroidEmbedding, FacePoseBucket.FRONT))
                        for (ex in c.exemplarEmbeddings) {
                            if (ex.isNotEmpty()) add(PoseAnchor(ex, FacePoseBucket.FRONT))
                        }
                    }
                }
                val balanced = selectBalancedPoseAnchors(basePoseAnchors)
                c.copy(
                    exemplarEmbeddings = balanced.map { it.embedding },
                    poseAnchors = balanced
                )
            }.toMutableList()

            fun bestPairScore(a: ClusterMergeInput, b: ClusterMergeInput): Triple<Float, Float, Boolean> {
                val aAnchors = a.poseAnchors.ifEmpty {
                    (listOf(a.centroidEmbedding) + a.exemplarEmbeddings).filter { it.isNotEmpty() }
                        .map { PoseAnchor(it, FacePoseBucket.FRONT) }
                }
                val bAnchors = b.poseAnchors.ifEmpty {
                    (listOf(b.centroidEmbedding) + b.exemplarEmbeddings).filter { it.isNotEmpty() }
                        .map { PoseAnchor(it, FacePoseBucket.FRONT) }
                }
                var bestSim = 0f
                var minPairSim = Float.POSITIVE_INFINITY
                var bestCrossAngle = false
                for (pa in aAnchors) {
                    for (pb in bAnchors) {
                        if (pa.embedding.size == pb.embedding.size) {
                            val sim = cosineSimilarity(pa.embedding, pb.embedding)
                            if (sim < minPairSim) minPairSim = sim
                            if (sim > bestSim) {
                                bestSim = sim
                                bestCrossAngle = (pa.poseBucket != pb.poseBucket)
                            }
                        }
                    }
                }
                if (a.centroidEmbedding.isNotEmpty() && a.centroidEmbedding.size == b.centroidEmbedding.size) {
                    val centSim = cosineSimilarity(a.centroidEmbedding, b.centroidEmbedding)
                    if (centSim < minPairSim) minPairSim = centSim
                }
                if (!minPairSim.isFinite()) minPairSim = bestSim
                return Triple(bestSim, minPairSim, bestCrossAngle)
            }

            fun hasDifferentExplicitNames(a: ClusterMergeInput, b: ClusterMergeInput): Boolean {
                val na = a.name?.trim().takeIf { !it.isNullOrEmpty() } ?: return false
                val nb = b.name?.trim().takeIf { !it.isNullOrEmpty() } ?: return false
                return !na.equals(nb, ignoreCase = true)
            }

            fun pickCanonicalTarget(a: ClusterMergeInput, b: ClusterMergeInput): Pair<ClusterMergeInput, ClusterMergeInput> {
                val aNamed = !a.name.isNullOrBlank()
                val bNamed = !b.name.isNullOrBlank()
                val aWins = when {
                    aNamed != bNamed -> aNamed
                    a.photoCount != b.photoCount -> a.photoCount > b.photoCount
                    a.avatarScore != b.avatarScore -> a.avatarScore > b.avatarScore
                    else -> a.personId < b.personId
                }
                return if (aWins) b to a else a to b
            }

            val plannedMerges = mutableListOf<Pair<Long, Long>>()

            while (active.size > 1) {
                var bestSourceIdx = -1
                var bestTargetIdx = -1
                var highestSim = -1f

                for (i in active.indices) {
                    val cA = active[i]
                    val rankedNeighbors = active.indices
                        .asSequence()
                        .filter { j ->
                            j != i &&
                                coOccurKey(cA.personId, active[j].personId) !in blockedPairs &&
                                FaceGenderClassifier.isGenderCompatible(cA.gender, active[j].gender)
                        }
                        .map { j ->
                            val (sim, minSim, crossAngle) = bestPairScore(cA, active[j])
                            Pair(j, Triple(sim, minSim, crossAngle))
                        }
                        .sortedByDescending { it.second.first }
                        .toList()

                    val bestNeighbor = rankedNeighbors.firstOrNull() ?: continue
                    val bestIdx = bestNeighbor.first
                    val bestSim = bestNeighbor.second.first
                    val minPairSim = bestNeighbor.second.second
                    val isCrossAngle = bestNeighbor.second.third
                    val reqThreshold = if (isCrossAngle) transitiveBridgeThreshold else autoMergeThreshold
                    val reqMargin = if (isCrossAngle) crossAngleMarginGap else minMarginGap
                    if (bestSim < reqThreshold || minPairSim < COMPLETE_LINKAGE_MIN_MEMBER_THRESHOLD) continue

                    val cB = active[bestIdx]
                    if (hasDifferentExplicitNames(cA, cB)) continue
                    if (!FaceGenderClassifier.isGenderCompatible(cA.gender, cB.gender)) continue

                    val competingRunnerUp = rankedNeighbors.firstOrNull { (idx, _) ->
                        idx != bestIdx && !hasDifferentExplicitNames(cB, active[idx])
                    }
                    val passesMargin = competingRunnerUp == null || (bestSim - competingRunnerUp.second.first) >= reqMargin
                    if (!passesMargin) continue

                    if (bestSim > highestSim) {
                        highestSim = bestSim
                        bestSourceIdx = i
                        bestTargetIdx = bestIdx
                    }
                }

                if (bestSourceIdx < 0 || bestTargetIdx < 0) break

                val cA = active[bestSourceIdx]
                val cB = active[bestTargetIdx]
                val (source, target) = pickCanonicalTarget(cA, cB)
                plannedMerges += source.personId to target.personId

                // Inherit co-occurrence exclusions onto target so multi-step merges never unite same-photo faces
                val inherited = mutableListOf<Pair<Long, Long>>()
                for (pair in blockedPairs) {
                    if (pair.first == source.personId && pair.second != target.personId) {
                        inherited += coOccurKey(target.personId, pair.second)
                    } else if (pair.second == source.personId && pair.first != target.personId) {
                        inherited += coOccurKey(target.personId, pair.first)
                    }
                }
                blockedPairs.addAll(inherited)

                val mergedPoseAnchors = selectBalancedPoseAnchors(target.poseAnchors + source.poseAnchors)
                val updatedTarget = target.copy(
                    photoCount = target.photoCount + source.photoCount,
                    exemplarEmbeddings = mergedPoseAnchors.map { it.embedding },
                    poseAnchors = mergedPoseAnchors,
                    avatarScore = max(target.avatarScore, source.avatarScore)
                )
                val targetIndexInActive = active.indexOfFirst { it.personId == target.personId }
                val sourceIndexInActive = active.indexOfFirst { it.personId == source.personId }
                if (targetIndexInActive >= 0) active[targetIndexInActive] = updatedTarget
                if (sourceIndexInActive >= 0) active.removeAt(sourceIndexInActive)
            }

            return plannedMerges
        }

        /**
         * Greedy max-min diversity sampler keeping up to [maxCount] maximally distinct pose/hairstyle anchors.
         */
        fun selectDiverseVectors(vectors: List<FloatArray>, maxCount: Int): List<FloatArray> {
            val valid = vectors.filter { it.isNotEmpty() }
            if (valid.size <= maxCount || maxCount <= 0) return valid.take(maxCount.coerceAtLeast(0))
            val selected = mutableListOf(valid.first())
            val remaining = valid.drop(1).toMutableList()
            while (selected.size < maxCount && remaining.isNotEmpty()) {
                var bestIdx = 0
                var lowestMaxSim = Float.POSITIVE_INFINITY
                for (i in remaining.indices) {
                    val cand = remaining[i]
                    var maxSimToSelected = -1f
                    for (kept in selected) {
                        if (cand.size == kept.size) {
                            val s = cosineSimilarity(cand, kept)
                            if (s > maxSimToSelected) maxSimToSelected = s
                        }
                    }
                    if (maxSimToSelected < lowestMaxSim) {
                        lowestMaxSim = maxSimToSelected
                        bestIdx = i
                    }
                }
                selected += remaining.removeAt(bestIdx)
            }
            return selected
        }

        fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
            if (a.isEmpty() || a.size != b.size) return 0f
            var dot = 0f
            var normA = 0f
            var normB = 0f
            for (i in a.indices) {
                dot += a[i] * b[i]
                normA += a[i] * a[i]
                normB += b[i] * b[i]
            }
            val denom = sqrt(normA) * sqrt(normB)
            return if (denom > 1e-6f) (dot / denom).coerceIn(-1f, 1f) else 0f
        }

        fun l2Normalize(vec: FloatArray): FloatArray {
            var sumSq = 0f
            for (v in vec) sumSq += v * v
            val norm = sqrt(sumSq)
            if (norm <= 1e-6f) return vec
            return FloatArray(vec.size) { idx -> vec[idx] / norm }
        }
    }
}
