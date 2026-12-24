package com.example.photo.engine.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Rect
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import com.example.photo.engine.db.dao.PersonDao
import com.example.photo.engine.db.dao.PersonEntity
import com.example.photo.engine.db.dao.PersonWithCount
import com.example.photo.engine.ingestion.ImageIngestionEngine
import com.example.photo.model.ScreenshotItem
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

private const val TAG = "FaceClusteringEngine"

/**
 * 100% On-Device Offline Multi-Scale Face Detection, Eye-Aligned Cropping,
 * Embedding Extraction & Greedy One-to-One Clustering Engine.
 *
 * Pipeline:
 * 1. Smart pre-filter: dense text/UPI screenshots run fast Pass-1 only; photos/mixed media run
 *    Two-Pass detection at 1440px + 2x2 overlapping 55% quadrants deduplicated via IoU > 0.45.
 * 2. Eye-landmark alignment rotates each face crop upright -> tight 112x112 neural crop (+8% pad)
 *    and 160x160 WebP portrait avatar (+24% pad) with automatic frontal quality upgrades.
 * 3. MobileFaceNet (FLOAT32/INT8 via LiteRT NNAPI/CPU-4) or MobileNetV3+landmark fallback extracts
 *    L2-normalized embeddings, matched greedily 1-to-1 per image with adaptive threshold
 *    (>= 0.66 standard, >= 0.61 tiny face < 80px).
 */
class FaceClusteringEngine(
    private val context: Context,
    private val personDao: PersonDao
) {
    private val appContext = context.applicationContext ?: context
    private val clusterMutex = Mutex()

    private val faceDetector by lazy {
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setContourMode(FaceDetectorOptions.CONTOUR_MODE_ALL)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .setMinFaceSize(MIN_FACE_SIZE_RATIO)
            .enableTracking()
            .build()
        FaceDetection.getClient(options)
    }

    private var faceNetInterpreter: Interpreter? = null
    private var faceNetChecked = false
    private val highPrecisionFaceEngine by lazy { HighPrecisionFaceEngine(appContext) }
    private val textRecognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private val fallbackVisionAdapter by lazy {
        LiteRtVisionModelAdapter(appContext, "models/mobilenet_v3_small.tflite")
    }
    private val semanticVisionEngine by lazy {
        SemanticVisionEngine(appContext)
    }

    fun purgeInvalidTextScreenshotPeople(): Int {
        return personDao.purgeTextScreenshotFalsePositiveClusters { avatarPath ->
            highPrecisionFaceEngine.isValidHumanAvatarFile(avatarPath)
        }
    }

    private val avatarDir: File by lazy {
        File(appContext.filesDir, "face_avatars").apply { if (!exists()) mkdirs() }
    }

    private fun getOrLoadFaceNet(): Interpreter? {
        if (faceNetChecked) return faceNetInterpreter
        faceNetChecked = true
        val modelCandidates = listOf(
            "models/mobilefacenet_int8.tflite",
            "models/mobilefacenet.tflite",
            "mobilefacenet_int8.tflite",
            "mobilefacenet.tflite",
            "models/arcface_512.tflite",
            "arcface_512.tflite"
        )
        for (path in modelCandidates) {
            try {
                val bytes = appContext.assets.open(path).use { it.readBytes() }
                val buffer = ByteBuffer.allocateDirect(bytes.size).apply {
                    order(ByteOrder.nativeOrder())
                    put(bytes)
                    rewind()
                }
                faceNetInterpreter = try {
                    val nnapiOptions = Interpreter.Options().apply {
                        setNumThreads(4)
                        setUseNNAPI(true)
                    }
                    Interpreter(buffer, nnapiOptions)
                } catch (nnapiErr: Throwable) {
                    Log.w(TAG, "NNAPI unavailable for $path, falling back to 4-thread CPU: ${nnapiErr.message}")
                    buffer.rewind()
                    Interpreter(buffer, Interpreter.Options().setNumThreads(4))
                }
                Log.i(TAG, "Loaded face embedding model from $path")
                break
            } catch (e: Exception) {
                Log.d(TAG, "Face model candidate not loaded ($path): ${e.message}")
            }
        }
        if (faceNetInterpreter == null) {
            Log.w(TAG, "No secondary FaceNet/ArcFace candidate loaded in FaceClusteringEngine; relying on HighPrecisionFaceEngine / MobileNetV3 fallback")
        }
        return faceNetInterpreter
    }

    /**
     * Incrementally detects and clusters faces across un-scanned images (or images from prior scan versions).
     * Returns true if any new face links, bounds updates, or clusters were created.
     */
    suspend fun clusterUnscannedImages(
        items: List<ScreenshotItem>,
        batchLimit: Int = 60,
        cooperativeYieldDelayMs: Long = 0L,
        onItemProcessed: ((processedCount: Int, totalCount: Int, clustersChanged: Boolean) -> Unit)? = null
    ): Boolean = withContext(Dispatchers.Default) {
        if (items.isEmpty()) return@withContext false

        val alreadyScanned = withContext(Dispatchers.IO) {
            // Clean orphaned legacy avatar files once after DB purge migration (e.g. v21).
            if (personDao.getAllPeopleForMatching().isEmpty()) {
                avatarDir.listFiles()?.forEach { file ->
                    if (file.isFile && (file.name.startsWith("person_") || file.name.startsWith("tmp_"))) {
                        file.delete()
                    }
                }
            }
            personDao.getFaceScannedImageIds(PersonDao.CURRENT_FACE_SCAN_VERSION)
        }
        val candidates = filterEligibleFaceCandidates(items, alreadyScanned).take(batchLimit)

        if (candidates.isEmpty()) return@withContext false

        var anyChanges = false
        for ((idx, item) in candidates.withIndex()) {
            com.example.photo.engine.performance.UiInteractionMonitor.throttleIfUserInteracting()
            var itemChanged = false
            var decodedBitmap: Bitmap? = null
            try {
                withTimeoutOrNull(5_000L) {
                    decodedBitmap = withContext(Dispatchers.IO) {
                        decodeDownscaledBitmap(item.uri, item.filePath, MAX_ANALYSIS_DIM)
                    }
                    val bitmap = decodedBitmap
                    if (bitmap == null) {
                        Log.w(TAG, "Skipping unreadable bitmap id=${item.id} (${item.filename})")
                        return@withTimeoutOrNull
                    }
                    val detected = detectAllFacesMultiScale(
                        bitmap = bitmap,
                        enableQuadrantTiling = shouldUseMultiScaleTiling(item)
                    )
                    if (detected.isNotEmpty()) {
                        val hasTextHeavyMeta = (item.ocrText?.trim()?.length ?: 0) >= 60 ||
                            item.categoryId?.lowercase().orEmpty() in TEXT_HEAVY_CATEGORY_IDS
                        itemChanged = clusterFacesForImage(
                            imageId = item.id,
                            bitmap = bitmap,
                            faces = detected,
                            isScreenshot = item.isScreenshot,
                            hasTextHeavyMetadata = hasTextHeavyMeta,
                            capturedAtMs = item.dateAdded
                        )
                        if (itemChanged) anyChanges = true
                    }
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (e: Throwable) {
                Log.w(TAG, "Face clustering failed/skipped for image ${item.id}: ${e.message}")
            } finally {
                decodedBitmap?.let { bmp ->
                    if (!bmp.isRecycled) bmp.recycle()
                }
                if (coroutineContext.isActive) {
                    withContext(NonCancellable + Dispatchers.IO) {
                        runCatching {
                            personDao.markImageFaceScanned(item.id, PersonDao.CURRENT_FACE_SCAN_VERSION)
                        }
                    }
                    onItemProcessed?.invoke(idx + 1, candidates.size, itemChanged)
                }
            }
            com.example.photo.engine.performance.UiInteractionMonitor.throttleIfUserInteracting()
            if (cooperativeYieldDelayMs > 0L) {
                kotlinx.coroutines.delay(cooperativeYieldDelayMs)
            }
        }
        anyChanges
    }

    /**
     * Stage 1 Single-Decode Pipeline Hook: reuses the caller's already-decoded bitmap
     * (shared across OCR, MobileCLIP, and ML Kit FaceDetector) to avoid duplicate decodes.
     */
    suspend fun clusterDecodedImageIfUnscanned(
        item: ScreenshotItem,
        sharedBitmap: Bitmap
    ): Boolean = withContext(Dispatchers.Default) {
        if (sharedBitmap.isRecycled || item.isVideo || item.isRecycled || item.isHidden || item.isArchived) {
            return@withContext false
        }
        val alreadyScanned = withContext(Dispatchers.IO) {
            personDao.getFaceScannedImageIds(PersonDao.CURRENT_FACE_SCAN_VERSION)
        }
        if (item.id in alreadyScanned) return@withContext false

        com.example.photo.engine.performance.UiInteractionMonitor.throttleIfUserInteracting()
        var changed = false
        try {
            val detected = detectAllFacesMultiScale(
                bitmap = sharedBitmap,
                enableQuadrantTiling = shouldUseMultiScaleTiling(item)
            )
            if (detected.isNotEmpty()) {
                val hasTextHeavyMeta = (item.ocrText?.trim()?.length ?: 0) >= 60 ||
                    item.categoryId?.lowercase().orEmpty() in TEXT_HEAVY_CATEGORY_IDS
                changed = clusterFacesForImage(
                    imageId = item.id,
                    bitmap = sharedBitmap,
                    faces = detected,
                    isScreenshot = item.isScreenshot,
                    hasTextHeavyMetadata = hasTextHeavyMeta,
                    capturedAtMs = item.originalDateTaken ?: item.dateAdded
                )
            }
            withContext(Dispatchers.IO) {
                personDao.markImageFaceScanned(item.id, PersonDao.CURRENT_FACE_SCAN_VERSION)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Shared-bitmap face pass failed for image ${item.id}: ${e.message}")
        }
        changed
    }

    suspend fun countRemainingUnscanned(items: List<ScreenshotItem>): Int {
        if (items.isEmpty()) return 0
        val alreadyScanned = withContext(Dispatchers.IO) {
            personDao.getFaceScannedImageIds(PersonDao.CURRENT_FACE_SCAN_VERSION)
        }
        return filterEligibleFaceCandidates(items, alreadyScanned).size
    }

    internal fun filterEligibleFaceCandidates(
        items: List<ScreenshotItem>,
        alreadyScanned: Set<Long>
    ): List<ScreenshotItem> = FaceScanRecoveryHelper.filterEligibleCandidates(items, alreadyScanned)

    /**
     * Pass 1: full 1440px bitmap scan.
     * Pass 2: 4 overlapping quadrants (`55% x 55%` with `10%` overlap) for tiny/background group faces,
     * merged via IoU Non-Maximum Suppression (`> 0.45f`).
     */
    private suspend fun detectAllFacesMultiScale(
        bitmap: Bitmap,
        enableQuadrantTiling: Boolean
    ): List<DetectedFaceCandidate> {
        val rawCandidates = mutableListOf<DetectedFaceCandidate>()

        val fullFaces = detectFacesSuspend(bitmap)
        for (face in fullFaces) {
            rawCandidates += FaceAligner.fromMlKitFace(face, tileOffsetX = 0, tileOffsetY = 0, fromTile = false)
        }

        if (enableQuadrantTiling && max(bitmap.width, bitmap.height) >= MIN_TILE_SOURCE_DIM) {
            val tiles = FaceAligner.computeQuadrantTiles(bitmap.width, bitmap.height)
            for (tile in tiles) {
                val tileBitmap = try {
                    Bitmap.createBitmap(bitmap, tile.left, tile.top, tile.width, tile.height)
                } catch (_: Exception) {
                    null
                } ?: continue

                try {
                    val tileFaces = detectFacesSuspend(tileBitmap)
                    for (face in tileFaces) {
                        rawCandidates += FaceAligner.fromMlKitFace(
                            face = face,
                            tileOffsetX = tile.left,
                            tileOffsetY = tile.top,
                            fromTile = true
                        )
                    }
                } finally {
                    tileBitmap.recycle()
                }
            }
        }

        return FaceAligner.deduplicateFacesNms(
            candidates = rawCandidates,
            iouThreshold = FaceAligner.DEFAULT_NMS_IOU_THRESHOLD
        )
    }

    private data class PreparedFace(
        val index: Int,
        val candidate: DetectedFaceCandidate,
        val crops: AlignedFaceCrops,
        val embedding: FloatArray,
        val normalizedBoundsJson: String,
        val avatarScore: Float,
        val gender: FaceGender = FaceGender.UNKNOWN,
        val poseBucket: FacePoseBucket = FacePoseBucket.FRONT,
        val isSharpAnchor: Boolean = true,
        val laplacianVariance: Float = FaceConfidenceCalibrator.HIGH_SHARPNESS_LAPLACIAN,
        val eyeDistancePx: Float = FaceConfidenceCalibrator.HIGH_RES_EYE_DISTANCE_PX,
        val normalizedQualityScore: Float = 0.8f
    )

    private suspend fun clusterFacesForImage(
        imageId: Long,
        bitmap: Bitmap,
        faces: List<DetectedFaceCandidate>,
        isScreenshot: Boolean = false,
        hasTextHeavyMetadata: Boolean = false,
        capturedAtMs: Long = 0L
    ): Boolean = clusterMutex.withLock {
        val fiveAnchors = if (semanticVisionEngine.isImageReady && semanticVisionEngine.isTextReady) {
            semanticVisionEngine.getRealVsFiveNonHumanAnchors()
        } else {
            null
        }
        val hasCameraExif = !isScreenshot
        val prepared = mutableListOf<PreparedFace>()
        try {
            for ((idx, candidate) in faces.withIndex()) {
                com.example.photo.engine.performance.UiInteractionMonitor.throttleIfUserInteracting()
                val ocrMetrics = measureFaceBoxOcrMetrics(bitmap, candidate.box)
                if (!RealHumanFaceValidator.validateGeometryPoseAndOcr(
                        candidate = candidate,
                        ocrMetrics = ocrMetrics
                    ) || !FaceAligner.passesStage2LandmarkAndScreenshotGate(
                        candidate = candidate,
                        isScreenshotOrNoExif = isScreenshot,
                        ocrMetrics = ocrMetrics
                    )
                ) {
                    continue
                }
                val crops = try {
                    FaceAligner.alignAndCropDual(bitmap, candidate)
                } catch (_: Exception) {
                    continue
                }
                // Stage 3: Exact 5-point similarity transform onto canonical 112x112 ArcFace template
                val affine112 = try {
                    highPrecisionFaceEngine.alignFace5Point(bitmap, candidate, HighPrecisionFaceEngine.INPUT_SIZE_PX)
                        ?: FaceAligner.alignFace(bitmap, candidate, HighPrecisionFaceEngine.INPUT_SIZE_PX)
                } catch (_: Exception) {
                    null
                }
                val evalCrop = affine112 ?: crops.modelBitmap
                if (!FaceAligner.isValidAlignedFaceCrop(evalCrop)) {
                    if (affine112 != null && !affine112.isRecycled) affine112.recycle()
                    crops.modelBitmap.recycle()
                    crops.avatarBitmap.recycle()
                    continue
                }
                // Stage 4: Conditional YUV CLAHE when avgBrightness < 75.0 before quality/embedding
                val enhancedEvalCrop = FaceLightingEnhancer.enhanceIfDimLight(evalCrop)
                val modelW = enhancedEvalCrop.width
                val modelH = enhancedEvalCrop.height
                val modelPixels = IntArray(modelW * modelH)
                enhancedEvalCrop.getPixels(modelPixels, 0, modelW, 0, 0, modelW, modelH)
                // Stage 5: Strict Laplacian variance sharpness check (drop blurry crops < 100.0)
                val sixStageSharpness = FaceMathUtils.calculateSharpnessFromPixels(modelPixels, modelW, modelH)
                if (sixStageSharpness < FaceMathUtils.MIN_CLUSTERING_SHARPNESS) {
                    if (enhancedEvalCrop !== evalCrop && !enhancedEvalCrop.isRecycled) enhancedEvalCrop.recycle()
                    if (affine112 != null && !affine112.isRecycled) affine112.recycle()
                    crops.modelBitmap.recycle()
                    crops.avatarBitmap.recycle()
                    continue
                }
                if (enhancedEvalCrop !== evalCrop && !enhancedEvalCrop.isRecycled) {
                    enhancedEvalCrop.recycle()
                }
                if (affine112 != null && !affine112.isRecycled) {
                    affine112.recycle()
                }

                val clip14xEmb = if (fiveAnchors != null) {
                    val crop14x = runCatching {
                        RealHumanFaceValidator.extract14xPaddedFaceBitmap(bitmap, candidate.box)
                    }.getOrNull()
                    if (crop14x != null) {
                        try {
                            semanticVisionEngine.encodeImage(crop14x)
                        } finally {
                            if (crop14x !== bitmap && !crop14x.isRecycled) crop14x.recycle()
                        }
                    } else FloatArray(0)
                } else {
                    FloatArray(0)
                }

                val fiveLayerDecision = RealHumanFaceValidator.evaluateFiveLayerFaceGate(
                    pixels = modelPixels,
                    width = modelW,
                    height = modelH,
                    eyeToFaceOvalAreaRatio = candidate.eyeToFaceOvalAreaRatio,
                    hasCameraExif = hasCameraExif,
                    faceEmbedding14x = clip14xEmb,
                    realHumanAnchor = fiveAnchors?.first ?: FloatArray(0),
                    nonHumanAnchors = fiveAnchors?.second ?: emptyList()
                )
                if (!fiveLayerDecision.isRealHuman) {
                    crops.modelBitmap.recycle()
                    crops.avatarBitmap.recycle()
                    continue
                }
                val lapSharpness = FaceClusterMatcher.computeLaplacianVariance(modelPixels, modelW, modelH)
                val normalizedQuality = FaceMathUtils.computeNormalizedFaceQuality(
                    sharpnessVariance = lapSharpness.toDouble(),
                    faceWidthPx = candidate.box.width,
                    yawAngle = candidate.headEulerAngleY
                )
                val isSharpAnchor = FaceClusterMatcher.shouldPromoteClusterAnchor(
                    laplacianVariance = lapSharpness,
                    faceWidthPx = candidate.box.width
                ) || lapSharpness >= FaceMathUtils.MIN_CLUSTERING_SHARPNESS.toFloat()

                val normalizedBoundsObj = NormalizedFaceBounds.fromPixelBox(
                    box = candidate.box,
                    imageWidth = bitmap.width,
                    imageHeight = bitmap.height
                )
                val embedding = try {
                    val arcface512 = highPrecisionFaceEngine.extract512Embedding(
                        sourceBitmap = bitmap,
                        candidate = candidate,
                        fallbackAlignedCrop = crops.modelBitmap
                    )
                    if (arcface512.isNotEmpty()) arcface512 else extractFaceEmbedding(crops.modelBitmap, candidate)
                } catch (_: Exception) {
                    FloatArray(0)
                }
                if (embedding.isEmpty()) {
                    crops.modelBitmap.recycle()
                    crops.avatarBitmap.recycle()
                    continue
                }

                val normalizedJson = normalizedBoundsObj.toJsonString()

                val avatarScore = FaceAligner.computeAvatarQualityScore(
                    faceWidthPx = candidate.box.width,
                    faceHeightPx = candidate.box.height,
                    headEulerAngleY = candidate.headEulerAngleY
                )
                val genderResult = runCatching {
                    FaceGenderClassifier.classifyFace(
                        alignedFaceBitmap112 = crops.modelBitmap,
                        candidate = candidate,
                        semanticVisionEngine = semanticVisionEngine
                    )
                }.getOrDefault(GenderClassificationResult())

                prepared += PreparedFace(
                    index = idx,
                    candidate = candidate,
                    crops = crops,
                    embedding = embedding,
                    normalizedBoundsJson = normalizedJson,
                    avatarScore = avatarScore,
                    gender = genderResult.gender,
                    poseBucket = FacePoseBucket.fromAngles(
                        headEulerAngleY = candidate.headEulerAngleY,
                        headEulerAngleZ = candidate.headEulerAngleZ
                    ),
                    isSharpAnchor = isSharpAnchor,
                    laplacianVariance = lapSharpness,
                    eyeDistancePx = FaceConfidenceCalibrator.computeEyeDistancePx(candidate),
                    normalizedQualityScore = normalizedQuality
                )
            }

            if (prepared.isEmpty()) return@withLock false

            val knownPeople = withContext(Dispatchers.IO) {
                personDao.getAllPeopleForMatching().toMutableList()
            }
            val poseAnchorsByPerson = withContext(Dispatchers.IO) {
                personDao.getTopPoseAnchorsByPerson(HighPrecisionFaceEngine.TOP_EXEMPLARS_PER_PERSON)
                    .mapValues { it.value.toMutableList() }
                    .toMutableMap()
            }
            val existingDiagnostics = withContext(Dispatchers.IO) {
                personDao.getLinkedFaceDiagnosticsForImage(imageId)
            }
            val rejectedClusterIds = withContext(Dispatchers.IO) {
                personDao.getRejectedClusterIdsForImage(imageId)
            }
            val adaptiveFeedbackPairs = withContext(Dispatchers.IO) {
                personDao.getAllFaceFeedbackPairs()
            }
            val adaptiveProfilesMap = withContext(Dispatchers.IO) {
                personDao.getAllPersonClusterProfiles()
            }
            val eventWindowClusterIds = withContext(Dispatchers.IO) {
                personDao.getEventWindowClusterIds(capturedAtMs, HighPrecisionFaceEngine.EVENT_WINDOW_MS)
            }
            val existingDiagByPerson = existingDiagnostics.associateBy { it.personId }
            val alreadyLinkedInImage = existingDiagnostics.map { it.personId }.toSet()
            val excludedForAssignment = alreadyLinkedInImage + rejectedClusterIds

            // Map already-linked face boxes (from prior scan version) so named clusters upgrade in-place to 512D without duplicates.
            val preAssignedByFaceIndex = HashMap<Int, Long>()
            if (existingDiagnostics.isNotEmpty()) {
                val parsedLinks = existingDiagnostics.mapNotNull { diag ->
                    NormalizedFaceBounds.parseJson(diag.faceBounds)?.let { bounds ->
                        diag.personId to PixelBox(bounds.left, bounds.top, bounds.right, bounds.bottom)
                    }
                }
                for (face in prepared) {
                    val nb = NormalizedFaceBounds.fromPixelBox(face.candidate.box, bitmap.width, bitmap.height)
                    val curBox = PixelBox(nb.left, nb.top, nb.right, nb.bottom)
                    val bestPre = parsedLinks
                        .map { (pid, box) -> pid to FaceAligner.computeIoU(curBox, box) }
                        .filter { it.second >= 0.35f }
                        .maxByOrNull { it.second }
                    if (bestPre != null && bestPre.first !in preAssignedByFaceIndex.values) {
                        preAssignedByFaceIndex[face.index] = bestPre.first
                    }
                }
            }

            val remainingPrepared = prepared.filter { it.index !in preAssignedByFaceIndex }
            val highPrecisionFaces = remainingPrepared.filter {
                it.embedding.size == HighPrecisionFaceEngine.ARCFACE_EMBEDDING_DIM
            }
            val legacyFaces = remainingPrepared.filter {
                it.embedding.size != HighPrecisionFaceEngine.ARCFACE_EMBEDDING_DIM
            }

            val hpAssignments = if (highPrecisionFaces.isNotEmpty()) {
                val faceDiffBlocked = highPrecisionFaces.flatMap { face ->
                    val nb = NormalizedFaceBounds.fromPixelBox(face.candidate.box, bitmap.width, bitmap.height)
                    FaceAdaptiveLearningEngine.resolveDiffBlockedClusterIds(
                        faceId = "$imageId:${nb.toJsonString()}",
                        feedbackPairs = adaptiveFeedbackPairs
                    )
                }.toSet()
                val effectiveExcluded = excludedForAssignment + faceDiffBlocked
                val multiTargets = knownPeople.filter { person ->
                    person.personId !in preAssignedByFaceIndex.values &&
                        person.personId !in effectiveExcluded &&
                        (person.embedding.size == HighPrecisionFaceEngine.ARCFACE_EMBEDDING_DIM ||
                            poseAnchorsByPerson[person.personId].orEmpty().any {
                                it.embedding.size == HighPrecisionFaceEngine.ARCFACE_EMBEDDING_DIM
                            })
                }.map { person ->
                    val personAnchors = poseAnchorsByPerson[person.personId].orEmpty()
                    val inEventWindow = person.personId in eventWindowClusterIds
                    MultiAnchorPersonTarget(
                        personId = person.personId,
                        centroidEmbedding = person.embedding,
                        exemplarEmbeddings = personAnchors.map { it.embedding },
                        photoCount = person.photoCount,
                        avatarScore = person.avatarScore,
                        gender = person.gender,
                        poseAnchors = personAnchors,
                        lastSeenTimestampMs = if (inEventWindow && capturedAtMs > 0L) capturedAtMs else person.updatedAt
                    )
                }
                val baseMap = HighPrecisionFaceEngine.assignFacesHighPrecision(
                    faces = highPrecisionFaces.map {
                        FaceMatchInput(
                            index = it.index,
                            embedding = it.embedding,
                            faceWidthPx = it.candidate.box.width,
                            gender = it.gender,
                            poseBucket = it.poseBucket,
                            headEulerAngleY = it.candidate.headEulerAngleY
                        )
                    },
                    existingPeople = multiTargets,
                    excludedPersonIds = effectiveExcluded,
                    capturedAtMs = capturedAtMs
                ).associateBy { it.faceIndex }.toMutableMap()

                if (adaptiveProfilesMap.isNotEmpty() || adaptiveFeedbackPairs.isNotEmpty()) {
                    val assignedClusterIds = baseMap.values.mapNotNull { it.matchedPersonId }.toMutableSet()
                    val allProfiles = adaptiveProfilesMap.values.toList()
                    for (face in highPrecisionFaces) {
                        val existing = baseMap[face.index]
                        if (existing?.matchedPersonId != null) continue
                        val nb = NormalizedFaceBounds.fromPixelBox(face.candidate.box, bitmap.width, bitmap.height)
                        val adaptive = FaceAdaptiveLearningEngine.assignFaceToCluster(
                            faceId = "$imageId:${nb.toJsonString()}",
                            faceEmbedding = face.embedding,
                            clusterProfiles = allProfiles,
                            feedbackPairs = adaptiveFeedbackPairs,
                            excludedClusterIds = effectiveExcluded + assignedClusterIds + preAssignedByFaceIndex.values
                        )
                        val matchedId = adaptive.matchedClusterId
                        if (matchedId != null) {
                            assignedClusterIds.add(matchedId)
                            baseMap[face.index] = HighPrecisionFaceAssignment(
                                faceIndex = face.index,
                                matchedPersonId = matchedId,
                                bestCandidatePersonId = matchedId,
                                bestSimilarity = adaptive.bestSimilarity,
                                runnerUpPersonId = null,
                                runnerUpSimilarity = 0f,
                                margin = 1f,
                                isAmbiguousLookalike = false,
                                isTransitiveBridge = false
                            )
                        }
                    }
                }
                baseMap
            } else {
                emptyMap()
            }

            val legacyAssignments = if (legacyFaces.isNotEmpty()) {
                FaceAligner.assignFacesGreedyOneToOne(
                    faces = legacyFaces.map {
                        FaceMatchInput(
                            index = it.index,
                            embedding = it.embedding,
                            faceWidthPx = it.candidate.box.width,
                            gender = it.gender,
                            poseBucket = it.poseBucket,
                            headEulerAngleY = it.candidate.headEulerAngleY
                        )
                    },
                    existingPeople = knownPeople.filter {
                        it.personId !in preAssignedByFaceIndex.values &&
                            it.personId !in alreadyLinkedInImage
                    }.map {
                        PersonMatchTarget(
                            personId = it.personId,
                            centroidEmbedding = it.embedding,
                            photoCount = it.photoCount,
                            avatarScore = it.avatarScore,
                            gender = it.gender
                        )
                    },
                    similarityFn = ::cosineSimilarity
                ).associateBy { it.faceIndex }
            } else {
                emptyMap()
            }

            var changed = false
            for (face in prepared) {
                val hpAssign = hpAssignments[face.index]
                val legacyAssign = legacyAssignments[face.index]
                val preAssignedId = preAssignedByFaceIndex[face.index]
                val matchedId = preAssignedId
                    ?: hpAssign?.matchedPersonId
                    ?: legacyAssign?.matchedPersonId
                val matchedIdx = if (matchedId != null) {
                    knownPeople.indexOfFirst { it.personId == matchedId }
                } else {
                    -1
                }

                if (matchedIdx >= 0) {
                    val matched = knownPeople[matchedIdx]
                    val existingDiag = existingDiagByPerson[matched.personId]
                    val isReScanSameLink = matched.personId in alreadyLinkedInImage
                    val matchedSim = when {
                        hpAssign?.matchedPersonId == matched.personId -> hpAssign.bestSimilarity
                        legacyAssign?.matchedPersonId == matched.personId -> legacyAssign.similarity
                        matched.embedding.size == face.embedding.size ->
                            cosineSimilarity(face.embedding, matched.embedding).coerceIn(0f, 1f)
                        else -> 0f
                    }
                    val personAnchors = poseAnchorsByPerson[matched.personId].orEmpty()
                    val verifiedAnchorCount = personAnchors.count {
                        it.qualityScore >= FaceFeedbackRanker.USER_VERIFIED_EXEMPLAR_QUALITY
                    }
                    val matchedVerifiedSideAnchor = personAnchors.any {
                        it.qualityScore >= FaceFeedbackRanker.USER_VERIFIED_EXEMPLAR_QUALITY &&
                            it.embedding.size == face.embedding.size &&
                            cosineSimilarity(face.embedding, it.embedding) >= 0.62f
                    }
                    var runnerUpId = hpAssign?.runnerUpPersonId
                        ?: hpAssign?.bestCandidatePersonId?.takeIf { it != matched.personId }
                    var runnerUpSim = when {
                        hpAssign?.runnerUpPersonId != null -> hpAssign.runnerUpSimilarity
                        runnerUpId != null && hpAssign?.bestCandidatePersonId == runnerUpId -> hpAssign.bestSimilarity
                        else -> 0f
                    }
                    if (runnerUpId == null) {
                        val fallbackRunnerUp = knownPeople
                            .asSequence()
                            .filter {
                                it.personId != matched.personId &&
                                    !it.isHidden &&
                                    it.embedding.size == face.embedding.size &&
                                    FaceGenderClassifier.isGenderCompatible(face.gender, it.gender)
                            }
                            .map { it.personId to cosineSimilarity(face.embedding, it.embedding).coerceIn(0f, 1f) }
                            .maxByOrNull { it.second }
                        if (fallbackRunnerUp != null) {
                            runnerUpId = fallbackRunnerUp.first
                            runnerUpSim = fallbackRunnerUp.second
                        }
                    }
                    val wasUserVerified = existingDiag?.isUserVerified == true
                    val calResult = FaceConfidenceCalibrator.calibrate(
                        bestCosineSim = matchedSim,
                        secondBestCosineSim = runnerUpSim,
                        hasRunnerUp = runnerUpId != null,
                        laplacianVariance = face.laplacianVariance,
                        eyeDistancePx = face.eyeDistancePx,
                        headEulerAngleY = face.candidate.headEulerAngleY,
                        headEulerAngleX = face.candidate.headEulerAngleX,
                        isUserVerified = wasUserVerified,
                        matchedVerifiedSideAnchor = matchedVerifiedSideAnchor,
                        verifiedAnchorCount = verifiedAnchorCount
                    )
                    val computedConfidence = calResult.confidencePercent
                    val runnerUpConfidence = if (runnerUpId != null) {
                        FaceConfidenceCalibrator.calibrateSuggestedCandidatePercent(
                            cosineSimilarity = runnerUpSim,
                            laplacianVariance = face.laplacianVariance,
                            eyeDistancePx = face.eyeDistancePx
                        )
                    } else {
                        0
                    }
                    val dimChanged = matched.embedding.size != face.embedding.size
                    val updatedCentroid = when {
                        dimChanged -> face.embedding
                        hpAssign?.isTransitiveBridge == true -> matched.embedding
                        !face.isSharpAnchor || isReScanSameLink || abs(face.candidate.headEulerAngleY) > 24f -> matched.embedding
                        else -> updateRunningCentroid(
                            existing = matched.embedding,
                            existingCount = matched.photoCount.coerceAtLeast(1),
                            added = face.embedding
                        )
                    }

                    val isFrontalUpgrade =
                        face.isSharpAnchor &&
                            abs(face.candidate.headEulerAngleY) < FaceAligner.FRONTAL_YAW_LIMIT_DEG &&
                            face.avatarScore > matched.avatarScore * 1.15f
                    var upgradedAvatarPath: String? = null
                    var upgradedScore: Float? = null

                    if (isFrontalUpgrade) {
                        val targetAvatar = File(avatarDir, "person_${matched.personId}.webp")
                        val saved = withContext(Dispatchers.IO) {
                            saveAvatarWebp(face.crops.avatarBitmap, targetAvatar)
                        }
                        if (saved) {
                            upgradedAvatarPath = targetAvatar.absolutePath
                            upgradedScore = face.avatarScore
                        }
                    }

                    val nextGenderState = if (isReScanSameLink && (matched.maleVotes > 0 || matched.femaleVotes > 0)) {
                        ClusterGenderVoteState(
                            gender = matched.gender,
                            maleVotes = matched.maleVotes,
                            femaleVotes = matched.femaleVotes,
                            isManualOverride = matched.isGenderManualOverride
                        )
                    } else {
                        FaceGenderClassifier.resolveClusterMajorityVote(
                            current = ClusterGenderVoteState(
                                gender = matched.gender,
                                maleVotes = matched.maleVotes,
                                femaleVotes = matched.femaleVotes,
                                isManualOverride = matched.isGenderManualOverride
                            ),
                            newFaceGender = face.gender
                        )
                    }

                    val isAnchorPromoted = face.isSharpAnchor && HighPrecisionFaceEngine.shouldUpdateAnchorsIfBetter(
                        qualityScore = face.normalizedQualityScore,
                        yawAngle = face.candidate.headEulerAngleY,
                        existingAnchors = personAnchors
                    )
                    withContext(Dispatchers.IO) {
                        personDao.linkImageToPerson(
                            imageId = imageId,
                            personId = matched.personId,
                            faceBounds = face.normalizedBoundsJson,
                            confidencePercent = computedConfidence,
                            runnerUpClusterId = runnerUpId,
                            runnerUpConfidencePercent = runnerUpConfidence,
                            isUserVerified = wasUserVerified || calResult.confidencePercent == 100,
                            calibrationBreakdownJson = calResult.breakdown.toJson(),
                            qualityScore = face.normalizedQualityScore,
                            yawAngle = face.candidate.headEulerAngleY,
                            isAnchor = isAnchorPromoted
                        )
                        personDao.updatePersonAvatarAndEmbedding(
                            personId = matched.personId,
                            embedding = updatedCentroid,
                            avatarPath = upgradedAvatarPath,
                            avatarScore = upgradedScore,
                            gender = nextGenderState.gender,
                            maleVotes = nextGenderState.maleVotes,
                            femaleVotes = nextGenderState.femaleVotes
                        )
                        if (dimChanged || (face.isSharpAnchor && HighPrecisionFaceEngine.shouldAddPoseBucketAnchor(
                                candidateEmbedding = face.embedding,
                                candidateBucket = face.poseBucket,
                                existingPoseAnchors = poseAnchorsByPerson[matched.personId].orEmpty()
                            ))
                        ) {
                            personDao.upsertFaceExemplar(
                                personId = matched.personId,
                                imageId = imageId,
                                embedding = face.embedding,
                                qualityScore = face.avatarScore,
                                poseBucket = face.poseBucket,
                                yawDeg = face.candidate.headEulerAngleY,
                                maxExemplarsPerPerson = HighPrecisionFaceEngine.TOP_EXEMPLARS_PER_PERSON
                            )
                        }
                        if (matched.name.isNullOrBlank() && personDao.hasUnrestoredPreservedMetadata()) {
                            personDao.tryRestorePreservedMetadataForCluster(
                                personId = matched.personId,
                                linkedImageIds = setOf(imageId),
                                embedding = updatedCentroid,
                                gender = nextGenderState.gender
                            )
                        }
                    }
                    poseAnchorsByPerson.getOrPut(matched.personId) { mutableListOf() }.let { list ->
                        if (dimChanged) list.clear()
                        if (face.isSharpAnchor && HighPrecisionFaceEngine.shouldAddPoseBucketAnchor(
                                candidateEmbedding = face.embedding,
                                candidateBucket = face.poseBucket,
                                existingPoseAnchors = list
                            )
                        ) {
                            list.add(
                                PoseAnchor(
                                    embedding = face.embedding,
                                    poseBucket = face.poseBucket,
                                    yawDeg = face.candidate.headEulerAngleY,
                                    qualityScore = face.avatarScore
                                )
                            )
                        }
                    }
                    val refreshedMatched = withContext(Dispatchers.IO) {
                        if (matched.name.isNullOrBlank()) personDao.getPersonById(matched.personId) else null
                    }
                    knownPeople[matchedIdx] = refreshedMatched ?: matched.copy(
                        photoCount = if (isReScanSameLink) matched.photoCount else matched.photoCount + 1,
                        embedding = updatedCentroid,
                        avatarPath = upgradedAvatarPath ?: matched.avatarPath,
                        avatarScore = upgradedScore ?: matched.avatarScore,
                        gender = nextGenderState.gender,
                        maleVotes = nextGenderState.maleVotes,
                        femaleVotes = nextGenderState.femaleVotes
                    )
                    changed = true
                } else {
                    val allowNewCluster = HighPrecisionFaceEngine.shouldCreateSixStageCluster(
                        bestScore = hpAssign?.bestSimilarity ?: 0f,
                        sharpnessVariance = face.laplacianVariance.toDouble(),
                        normalizedQualityScore = face.normalizedQualityScore,
                        yawAngle = face.candidate.headEulerAngleY,
                        blockedByCompleteLinkage = hpAssign?.matchedPersonId == null && hpAssign?.isTransitiveBridge == true
                    )
                    if (!allowNewCluster && knownPeople.isNotEmpty()) {
                        // Do not pollute library with blurry/side-profile junk clusters
                        continue
                    }
                    val tempAvatar = File(avatarDir, "tmp_${System.nanoTime()}.webp")
                    val savedOk = withContext(Dispatchers.IO) {
                        saveAvatarWebp(face.crops.avatarBitmap, tempAvatar)
                    }
                    if (!savedOk) continue

                    val initGender = face.gender
                    val initMaleVotes = if (initGender == FaceGender.MALE) 1 else 0
                    val initFemaleVotes = if (initGender == FaceGender.FEMALE) 1 else 0
                    val newPersonId = withContext(Dispatchers.IO) {
                        val insertedId = personDao.insertPerson(
                            PersonEntity(
                                name = null,
                                avatarPath = tempAvatar.absolutePath,
                                embeddingBlob = PersonDao.floatArrayToBytes(face.embedding),
                                avatarScore = face.avatarScore,
                                isHidden = false,
                                gender = initGender,
                                maleVotes = initMaleVotes,
                                femaleVotes = initFemaleVotes,
                                createdAt = System.currentTimeMillis(),
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                        if (insertedId > 0L) {
                            val finalAvatar = File(avatarDir, "person_${insertedId}.webp")
                            if (tempAvatar.renameTo(finalAvatar)) {
                                personDao.updatePersonAvatarAndEmbedding(
                                    personId = insertedId,
                                    embedding = face.embedding,
                                    avatarPath = finalAvatar.absolutePath,
                                    avatarScore = face.avatarScore,
                                    gender = initGender,
                                    maleVotes = initMaleVotes,
                                    femaleVotes = initFemaleVotes
                                )
                            }
                            val newClusterRunnerUpId = hpAssign?.bestCandidatePersonId
                            val bestOtherSim = hpAssign?.bestSimilarity ?: 0f
                            val newClusterCal = FaceConfidenceCalibrator.calibrate(
                                bestCosineSim = if (newClusterRunnerUpId != null) (1f - bestOtherSim).coerceIn(0.32f, 0.78f) else 0.80f,
                                secondBestCosineSim = bestOtherSim,
                                hasRunnerUp = newClusterRunnerUpId != null,
                                laplacianVariance = face.laplacianVariance,
                                eyeDistancePx = face.eyeDistancePx,
                                headEulerAngleY = face.candidate.headEulerAngleY,
                                headEulerAngleX = face.candidate.headEulerAngleX,
                                isUserVerified = false
                            )
                            val newClusterRunnerUpPct = if (newClusterRunnerUpId != null) {
                                FaceConfidenceCalibrator.calibrateSuggestedCandidatePercent(
                                    cosineSimilarity = bestOtherSim,
                                    laplacianVariance = face.laplacianVariance,
                                    eyeDistancePx = face.eyeDistancePx
                                )
                            } else {
                                0
                            }
                            personDao.linkImageToPerson(
                                imageId = imageId,
                                personId = insertedId,
                                faceBounds = face.normalizedBoundsJson,
                                confidencePercent = newClusterCal.confidencePercent,
                                runnerUpClusterId = newClusterRunnerUpId,
                                runnerUpConfidencePercent = newClusterRunnerUpPct,
                                isUserVerified = false,
                                calibrationBreakdownJson = newClusterCal.breakdown.toJson(),
                                qualityScore = face.normalizedQualityScore,
                                yawAngle = face.candidate.headEulerAngleY,
                                isAnchor = true
                            )
                            personDao.upsertFaceExemplar(
                                personId = insertedId,
                                imageId = imageId,
                                embedding = face.embedding,
                                qualityScore = face.avatarScore,
                                poseBucket = face.poseBucket,
                                yawDeg = face.candidate.headEulerAngleY,
                                maxExemplarsPerPerson = HighPrecisionFaceEngine.TOP_EXEMPLARS_PER_PERSON
                            )
                            personDao.tryRestorePreservedMetadataForCluster(
                                personId = insertedId,
                                linkedImageIds = setOf(imageId),
                                embedding = face.embedding,
                                gender = initGender
                            )
                            if (hpAssign?.isAmbiguousLookalike == true && hpAssign.bestCandidatePersonId != null) {
                                personDao.enqueueFaceReviewSuggestion(
                                    sourcePersonId = insertedId,
                                    targetPersonId = hpAssign.bestCandidatePersonId,
                                    similarity = hpAssign.bestSimilarity,
                                    margin = hpAssign.margin
                                )
                            }
                        } else {
                            tempAvatar.delete()
                        }
                        insertedId
                    }
                    if (newPersonId > 0L) {
                        val finalAvatarPath = File(avatarDir, "person_${newPersonId}.webp").absolutePath
                        val restoredPerson = withContext(Dispatchers.IO) {
                            personDao.getPersonById(newPersonId)
                        }
                        knownPeople.add(
                            restoredPerson ?: PersonWithCount(
                                personId = newPersonId,
                                name = null,
                                avatarPath = finalAvatarPath,
                                photoCount = 1,
                                isHidden = false,
                                updatedAt = System.currentTimeMillis(),
                                embedding = face.embedding,
                                avatarScore = face.avatarScore,
                                gender = initGender,
                                maleVotes = initMaleVotes,
                                femaleVotes = initFemaleVotes
                            )
                        )
                        poseAnchorsByPerson[newPersonId] = mutableListOf(
                            PoseAnchor(
                                embedding = face.embedding,
                                poseBucket = face.poseBucket,
                                yawDeg = face.candidate.headEulerAngleY,
                                qualityScore = face.avatarScore
                            )
                        )
                        changed = true
                    }
                }
            }
            changed
        } finally {
            for (item in prepared) {
                if (!item.crops.modelBitmap.isRecycled) item.crops.modelBitmap.recycle()
                if (!item.crops.avatarBitmap.isRecycled) item.crops.avatarBitmap.recycle()
            }
        }
    }

    private fun extractFaceEmbedding(modelBitmap: Bitmap, candidate: DetectedFaceCandidate): FloatArray {
        val faceNet = getOrLoadFaceNet()
        if (faceNet != null) {
            val inputTensor = faceNet.getInputTensor(0)
            val inShape = inputTensor.shape()
            val layout = FaceEmbeddingExtractor.resolveInputLayout(inShape)
            val inputSize = layout.inputSize
            val scaled = if (modelBitmap.width == inputSize && modelBitmap.height == inputSize) {
                modelBitmap
            } else {
                Bitmap.createScaledBitmap(modelBitmap, inputSize, inputSize, true)
            }
            try {
                val dataType = inputTensor.dataType()
                val channels = 3
                val pixelCount = inputSize * inputSize
                val pixels = IntArray(pixelCount)
                scaled.getPixels(pixels, 0, inputSize, 0, 0, inputSize, inputSize)

                val inputBuf = when (dataType) {
                    DataType.UINT8 -> {
                        val q = inputTensor.quantizationParams()
                        ByteBuffer.allocateDirect(pixelCount * channels).apply {
                            order(ByteOrder.nativeOrder())
                            for (px in pixels) {
                                val r = (((px shr 16) and 0xFF) - 127.5f) / 128f
                                val g = (((px shr 8) and 0xFF) - 127.5f) / 128f
                                val b = ((px and 0xFF) - 127.5f) / 128f
                                put(((r / q.scale) + q.zeroPoint).roundToInt().coerceIn(0, 255).toByte())
                                put(((g / q.scale) + q.zeroPoint).roundToInt().coerceIn(0, 255).toByte())
                                put(((b / q.scale) + q.zeroPoint).roundToInt().coerceIn(0, 255).toByte())
                            }
                            rewind()
                        }
                    }
                    DataType.INT8 -> {
                        val q = inputTensor.quantizationParams()
                        ByteBuffer.allocateDirect(pixelCount * channels).apply {
                            order(ByteOrder.nativeOrder())
                            for (px in pixels) {
                                val r = (((px shr 16) and 0xFF) - 127.5f) / 128f
                                val g = (((px shr 8) and 0xFF) - 127.5f) / 128f
                                val b = ((px and 0xFF) - 127.5f) / 128f
                                put(((r / q.scale) + q.zeroPoint).roundToInt().coerceIn(-128, 127).toByte())
                                put(((g / q.scale) + q.zeroPoint).roundToInt().coerceIn(-128, 127).toByte())
                                put(((b / q.scale) + q.zeroPoint).roundToInt().coerceIn(-128, 127).toByte())
                            }
                            rewind()
                        }
                    }
                    else -> {
                        ByteBuffer.allocateDirect(4 * pixelCount * channels).apply {
                            order(ByteOrder.nativeOrder())
                            for (px in pixels) {
                                putFloat((((px shr 16) and 0xFF) - 127.5f) / 128f)
                                putFloat((((px shr 8) and 0xFF) - 127.5f) / 128f)
                                putFloat(((px and 0xFF) - 127.5f) / 128f)
                            }
                            rewind()
                        }
                    }
                }

                val outTensor = faceNet.getOutputTensor(0)
                val outShape = outTensor.shape()
                val dim = outShape.lastOrNull()?.takeIf { it > 0 } ?: EMBEDDING_DIM
                val floatOut = when (outTensor.dataType()) {
                    DataType.UINT8 -> {
                        val q = outTensor.quantizationParams()
                        val rawOut = Array(1) { ByteArray(dim) }
                        faceNet.run(inputBuf, rawOut)
                        FloatArray(dim) { i -> ((rawOut[0][i].toInt() and 0xFF) - q.zeroPoint) * q.scale }
                    }
                    DataType.INT8 -> {
                        val q = outTensor.quantizationParams()
                        val rawOut = Array(1) { ByteArray(dim) }
                        faceNet.run(inputBuf, rawOut)
                        FloatArray(dim) { i -> (rawOut[0][i].toInt() - q.zeroPoint) * q.scale }
                    }
                    else -> {
                        val rawOut = Array(1) { FloatArray(dim) }
                        faceNet.run(inputBuf, rawOut)
                        rawOut[0]
                    }
                }
                return l2Normalize(floatOut)
            } catch (e: Exception) {
                Log.w(TAG, "MobileFaceNet inference failed, falling back: ${e.message}")
            } finally {
                if (scaled !== modelBitmap) scaled.recycle()
            }
        }

        // Neural + facial landmark fallback using bundled MobileNetV3-Small LiteRT model on the aligned 112x112 crop
        val visionEmb = try {
            fallbackVisionAdapter.extractEmbedding(modelBitmap)
        } catch (_: Exception) {
            FloatArray(0)
        }
        val foldedNeural = FaceAligner.foldEmbeddingToDim(visionEmb, 160)
        val landmarkVec = extractLandmarkVector(candidate)
        val result = FloatArray(EMBEDDING_DIM)
        val neuralCount = min(160, foldedNeural.size)
        for (i in 0 until neuralCount) {
            result[i] = foldedNeural[i]
        }
        val landmarkOffset = 160
        for (i in landmarkVec.indices) {
            if (landmarkOffset + i < result.size) {
                result[landmarkOffset + i] = landmarkVec[i] * 0.6f
            }
        }
        return l2Normalize(result)
    }

    private fun extractLandmarkVector(candidate: DetectedFaceCandidate): FloatArray {
        val vec = FloatArray(32)
        val w = candidate.box.width.coerceAtLeast(1f)
        val h = candidate.box.height.coerceAtLeast(1f)
        val cx = candidate.box.centerX
        val cy = candidate.box.centerY

        val pts = listOf(
            candidate.leftEyeX to candidate.leftEyeY,
            candidate.rightEyeX to candidate.rightEyeY,
            candidate.noseX to candidate.noseY,
            candidate.mouthLeftX to candidate.mouthLeftY,
            candidate.mouthRightX to candidate.mouthRightY
        )
        var idx = 0
        for ((px, py) in pts) {
            if (px != null && py != null && idx + 1 < 10) {
                vec[idx] = ((px - cx) / w).coerceIn(-1f, 1f)
                vec[idx + 1] = ((py - cy) / h).coerceIn(-1f, 1f)
            }
            idx += 2
        }

        val eyeDist = if (candidate.hasEyeLandmarks) {
            hypot(
                candidate.rightEyeX!! - candidate.leftEyeX!!,
                candidate.rightEyeY!! - candidate.leftEyeY!!
            ).coerceAtLeast(1f)
        } else {
            w * 0.4f
        }

        vec[20] = (eyeDist / w).coerceIn(0f, 1f)
        if (candidate.mouthLeftX != null && candidate.mouthLeftY != null &&
            candidate.mouthRightX != null && candidate.mouthRightY != null
        ) {
            vec[21] = (hypot(
                candidate.mouthRightX - candidate.mouthLeftX,
                candidate.mouthRightY - candidate.mouthLeftY
            ) / eyeDist).coerceIn(0f, 2f) / 2f
        }
        if (candidate.noseX != null && candidate.noseY != null &&
            candidate.leftEyeX != null && candidate.leftEyeY != null
        ) {
            vec[22] = (hypot(
                candidate.noseX - candidate.leftEyeX,
                candidate.noseY - candidate.leftEyeY
            ) / eyeDist).coerceIn(0f, 2f) / 2f
        }
        if (candidate.noseX != null && candidate.noseY != null &&
            candidate.rightEyeX != null && candidate.rightEyeY != null
        ) {
            vec[23] = (hypot(
                candidate.noseX - candidate.rightEyeX,
                candidate.noseY - candidate.rightEyeY
            ) / eyeDist).coerceIn(0f, 2f) / 2f
        }
        vec[24] = (candidate.headEulerAngleY / 90f).coerceIn(-1f, 1f)
        vec[25] = (candidate.headEulerAngleZ / 90f).coerceIn(-1f, 1f)
        return vec
    }

    private suspend fun detectFacesSuspend(bitmap: Bitmap): List<Face> {
        val safeCopy = try {
            bitmap.copy(bitmap.config ?: Bitmap.Config.ARGB_8888, false)
        } catch (_: Throwable) {
            return emptyList()
        } ?: return emptyList()
        return suspendCancellableCoroutine { cont ->
            val input = InputImage.fromBitmap(safeCopy, 0)
            faceDetector.process(input)
                .addOnSuccessListener { faces ->
                    if (cont.isActive) cont.resume(faces)
                }
                .addOnFailureListener {
                    if (cont.isActive) cont.resume(emptyList())
                }
                .addOnCompleteListener {
                    if (!safeCopy.isRecycled) safeCopy.recycle()
                }
        }
    }

    private suspend fun measureFaceBoxOcrMetrics(bitmap: Bitmap, box: PixelBox): OcrBoxMetrics {
        val left = box.left.roundToInt().coerceIn(0, (bitmap.width - 1).coerceAtLeast(0))
        val top = box.top.roundToInt().coerceIn(0, (bitmap.height - 1).coerceAtLeast(0))
        val right = box.right.roundToInt().coerceIn(left + 1, bitmap.width.coerceAtLeast(left + 1))
        val bottom = box.bottom.roundToInt().coerceIn(top + 1, bitmap.height.coerceAtLeast(top + 1))
        val cropW = (right - left).coerceAtLeast(1)
        val cropH = (bottom - top).coerceAtLeast(1)
        if (cropW < 16 || cropH < 16) return OcrBoxMetrics()
        val cropBitmap = try {
            Bitmap.createBitmap(bitmap, left, top, cropW, cropH)
        } catch (_: Throwable) {
            return OcrBoxMetrics()
        }
        return suspendCancellableCoroutine { cont ->
            val input = InputImage.fromBitmap(cropBitmap, 0)
            textRecognizer.process(input)
                .addOnSuccessListener { result ->
                    val boxes = result.textBlocks.mapNotNull { block ->
                        block.boundingBox?.let { r ->
                            PixelBox(r.left.toFloat(), r.top.toFloat(), r.right.toFloat(), r.bottom.toFloat())
                        }
                    }
                    val ratio = HighPrecisionFaceEngine.computeOcrBlockOverlapRatio(
                        faceBox = PixelBox(0f, 0f, cropW.toFloat(), cropH.toFloat()),
                        textBoxes = boxes
                    )
                    val wordCount = RealHumanFaceValidator.countOcrWords(result.text)
                    if (cont.isActive) cont.resume(OcrBoxMetrics(ratio, wordCount))
                }
                .addOnFailureListener {
                    if (cont.isActive) cont.resume(OcrBoxMetrics())
                }
                .addOnCompleteListener {
                    if (!cropBitmap.isRecycled) cropBitmap.recycle()
                }
        }
    }

    private fun readExifOrientation(uri: Uri, filePath: String): Int {
        val streamOrFileOrientation = try {
            val fromFile = if (filePath.isNotBlank() && File(filePath).exists()) {
                ExifInterface(filePath).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_UNDEFINED
                )
            } else {
                ExifInterface.ORIENTATION_UNDEFINED
            }
            if (fromFile != ExifInterface.ORIENTATION_UNDEFINED && fromFile != ExifInterface.ORIENTATION_NORMAL) {
                fromFile
            } else {
                appContext.contentResolver.openInputStream(uri)?.use { stream ->
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_UNDEFINED
                    )
                } ?: ExifInterface.ORIENTATION_UNDEFINED
            }
        } catch (_: Throwable) {
            ExifInterface.ORIENTATION_UNDEFINED
        }
        if (streamOrFileOrientation != ExifInterface.ORIENTATION_UNDEFINED &&
            streamOrFileOrientation != ExifInterface.ORIENTATION_NORMAL
        ) {
            return streamOrFileOrientation
        }

        // Scoped storage / OEM MediaStore orientation fallback
        val mediaOrientationDeg = try {
            appContext.contentResolver.query(
                uri,
                arrayOf(MediaStore.Images.Media.ORIENTATION),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getInt(0) else 0
            } ?: 0
        } catch (_: Throwable) {
            0
        }
        return when (((mediaOrientationDeg % 360) + 360) % 360) {
            90 -> ExifInterface.ORIENTATION_ROTATE_90
            180 -> ExifInterface.ORIENTATION_ROTATE_180
            270 -> ExifInterface.ORIENTATION_ROTATE_270
            else -> ExifInterface.ORIENTATION_NORMAL
        }
    }

    private fun decodeDownscaledBitmap(uri: Uri, filePath: String, maxDim: Int): Bitmap? {
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            if (filePath.isNotBlank() && File(filePath).exists()) {
                BitmapFactory.decodeFile(filePath, boundsOpts)
            } else {
                appContext.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, boundsOpts)
                }
            }
            val srcW = boundsOpts.outWidth
            val srcH = boundsOpts.outHeight
            if (srcW <= 0 || srcH <= 0) return null

            var sample = 1
            while ((srcW / sample) > maxDim * 2 || (srcH / sample) > maxDim * 2) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = if (filePath.isNotBlank() && File(filePath).exists()) {
                BitmapFactory.decodeFile(filePath, decodeOpts)
            } else {
                appContext.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, decodeOpts)
                }
            } ?: return null

            val exifOrientation = readExifOrientation(uri, filePath)
            val (rotDeg, mirror) = FaceAligner.resolveExifTransform(exifOrientation)
            val upright = if (rotDeg != 0f || mirror) {
                val matrix = Matrix().apply {
                    if (mirror) postScale(-1f, 1f)
                    if (rotDeg != 0f) postRotate(rotDeg)
                }
                val transformed = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
                if (transformed !== raw) raw.recycle()
                transformed
            } else {
                raw
            }

            val longest = max(upright.width, upright.height)
            if (longest <= maxDim) return upright
            val scale = maxDim.toFloat() / longest.toFloat()
            val scaled = Bitmap.createScaledBitmap(
                upright,
                (upright.width * scale).roundToInt().coerceAtLeast(1),
                (upright.height * scale).roundToInt().coerceAtLeast(1),
                true
            )
            if (scaled !== upright) upright.recycle()
            scaled
        } catch (_: Exception) {
            null
        }
    }

    private fun saveAvatarWebp(faceBitmap: Bitmap, targetFile: File): Boolean {
        return try {
            val scaled = if (faceBitmap.width == AVATAR_SIZE_PX && faceBitmap.height == AVATAR_SIZE_PX) {
                faceBitmap
            } else {
                Bitmap.createScaledBitmap(faceBitmap, AVATAR_SIZE_PX, AVATAR_SIZE_PX, true)
            }
            try {
                val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
                FileOutputStream(targetFile).use { fos ->
                    scaled.compress(format, 85, fos)
                }
                true
            } finally {
                if (scaled !== faceBitmap) scaled.recycle()
            }
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Extracts high-res face crops, GhostFaceNetV2 embeddings, current cluster assignments, and
     * runner-up suggested matches for the `Identify & Fix` screen (`FaceFeedbackScreen`).
     */
    @Volatile
    private var cachedPeopleForMatching: List<com.example.photo.engine.db.dao.PersonWithCount>? = null

    @Volatile
    private var cachedPeopleLoadedAtMs: Long = 0L

    private fun getCachedPeopleForMatching(): List<com.example.photo.engine.db.dao.PersonWithCount> {
        val now = System.currentTimeMillis()
        val cached = cachedPeopleForMatching
        if (cached != null && (now - cachedPeopleLoadedAtMs) < 30_000L) {
            return cached
        }
        return personDao.getAllPeopleForMatching().also {
            cachedPeopleForMatching = it
            cachedPeopleLoadedAtMs = now
        }
    }

    fun invalidatePeopleCache() {
        cachedPeopleForMatching = null
        cachedPeopleLoadedAtMs = 0L
    }

    suspend fun extractFaceCorrectionSlots(item: ScreenshotItem): List<FaceCorrectionSlot> = withContext(Dispatchers.Default) {
        val bitmap = withContext(Dispatchers.IO) {
            decodeDownscaledBitmap(item.uri, item.filePath, MAX_ANALYSIS_DIM)
        } ?: return@withContext emptyList()

        val allPeople = withContext(Dispatchers.IO) { getCachedPeopleForMatching() }
        val peopleById = allPeople.associateBy { it.personId }
        val linkedWithBounds = withContext(Dispatchers.IO) {
            personDao.getLinkedFaceDiagnosticsForImage(item.id)
        }
        val parsedLinks = linkedWithBounds.mapNotNull { diag ->
            NormalizedFaceBounds.parseJson(diag.faceBounds)?.let { nb ->
                diag to PixelBox(
                    nb.left * bitmap.width,
                    nb.top * bitmap.height,
                    nb.right * bitmap.width,
                    nb.bottom * bitmap.height
                )
            }
        }

        val slots = mutableListOf<FaceCorrectionSlot>()
        try {
            // Skip 4x quadrant tile detection when DB already has face bounds for this image (~5x faster on screenshots/grids).
            val detected = detectAllFacesMultiScale(
                bitmap = bitmap,
                enableQuadrantTiling = linkedWithBounds.isEmpty()
            )
            for ((idx, candidate) in detected.withIndex()) {
                val crops = runCatching { FaceAligner.alignAndCropDual(bitmap, candidate) }.getOrNull() ?: continue
                if (!FaceAligner.isValidAlignedFaceCrop(crops.modelBitmap)) {
                    crops.modelBitmap.recycle()
                    crops.avatarBitmap.recycle()
                    continue
                }
                val modelW = crops.modelBitmap.width
                val modelH = crops.modelBitmap.height
                val modelPixels = IntArray(modelW * modelH)
                crops.modelBitmap.getPixels(modelPixels, 0, modelW, 0, 0, modelW, modelH)
                val lapSharpness = FaceClusterMatcher.computeLaplacianVariance(modelPixels, modelW, modelH)
                val eyeDistPx = FaceConfidenceCalibrator.computeEyeDistancePx(candidate)

                val emb = runCatching {
                    val arc = highPrecisionFaceEngine.extract512Embedding(bitmap, candidate, crops.modelBitmap)
                    if (arc.isNotEmpty()) arc else extractFaceEmbedding(crops.modelBitmap, candidate)
                }.getOrDefault(FloatArray(0))
                val genderRes = runCatching {
                    FaceGenderClassifier.classifyFace(crops.modelBitmap, candidate, semanticVisionEngine)
                }.getOrDefault(GenderClassificationResult())
                crops.modelBitmap.recycle()

                val nb = NormalizedFaceBounds.fromPixelBox(candidate.box, bitmap.width, bitmap.height)
                val matchedLink = parsedLinks
                    .map { (diag, box) -> diag to FaceAligner.computeIoU(candidate.box, box) }
                    .filter { it.second >= 0.25f }
                    .maxByOrNull { it.second }
                val linkedDiag = matchedLink?.first
                val assignedId = linkedDiag?.personId
                val assignedPerson = assignedId?.let { peopleById[it] }

                val suggested = FaceFeedbackRanker.findTopSuggestedMatch(
                    faceEmbedding = emb,
                    currentPersonId = assignedId,
                    candidates = allPeople
                )
                val isVerified = linkedDiag?.isUserVerified == true
                val storedBreakdown = FaceCalibrationBreakdown.fromJson(linkedDiag?.calibrationBreakdownJson)
                val computedCosine = if (assignedPerson != null && emb.size == assignedPerson.embedding.size) {
                    cosineSimilarity(emb, assignedPerson.embedding).coerceIn(0f, 1f)
                } else {
                    0f
                }
                val liveCalResult = FaceConfidenceCalibrator.calibrate(
                    bestCosineSim = computedCosine,
                    secondBestCosineSim = suggested?.similarityScore ?: 0f,
                    hasRunnerUp = suggested != null,
                    laplacianVariance = lapSharpness,
                    eyeDistancePx = eyeDistPx,
                    headEulerAngleY = candidate.headEulerAngleY,
                    headEulerAngleX = candidate.headEulerAngleX,
                    isUserVerified = isVerified
                )
                val primaryConfidence = when {
                    isVerified -> 100
                    (linkedDiag?.confidencePercent ?: 0) > 0 && storedBreakdown != null -> linkedDiag!!.confidencePercent
                    assignedPerson != null && emb.size == assignedPerson.embedding.size -> liveCalResult.confidencePercent
                    (linkedDiag?.confidencePercent ?: 0) > 0 -> linkedDiag!!.confidencePercent
                    else -> 0
                }
                val breakdown = when {
                    storedBreakdown != null -> storedBreakdown.copy(usedVerifiedAnchor = isVerified || storedBreakdown.usedVerifiedAnchor)
                    else -> liveCalResult.breakdown
                }
                val runnerUpId = suggested?.personId ?: linkedDiag?.runnerUpClusterId
                val runnerUpPct = when {
                    suggested != null -> FaceConfidenceCalibrator.calibrateSuggestedCandidatePercent(
                        cosineSimilarity = suggested.similarityScore,
                        laplacianVariance = lapSharpness,
                        eyeDistancePx = eyeDistPx
                    )
                    (linkedDiag?.runnerUpConfidencePercent ?: 0) > 0 -> linkedDiag!!.runnerUpConfidencePercent
                    else -> 0
                }
                slots += FaceCorrectionSlot(
                    slotIndex = idx,
                    currentPersonId = assignedId,
                    currentPersonName = assignedPerson?.name,
                    currentAvatarPath = assignedPerson?.avatarPath,
                    normalizedBounds = nb,
                    faceCropBitmap = crops.avatarBitmap,
                    faceEmbedding = emb,
                    poseBucket = FacePoseBucket.fromAngles(candidate.headEulerAngleY, candidate.headEulerAngleZ),
                    yawDeg = candidate.headEulerAngleY,
                    gender = genderRes.gender,
                    suggestedCandidate = suggested?.copy(confidencePercent = runnerUpPct),
                    confidencePercent = primaryConfidence,
                    runnerUpClusterId = runnerUpId,
                    runnerUpConfidencePercent = runnerUpPct,
                    isUserVerified = isVerified,
                    calibrationBreakdown = breakdown
                )
            }

            // Fallback: if detector returned 0 raw faces but DB has linked boxes, surface those boxes cleanly
            if (slots.isEmpty() && parsedLinks.isNotEmpty()) {
                for ((idx, pair) in parsedLinks.withIndex()) {
                    val (diag, box) = pair
                    val pid = diag.personId
                    val assignedPerson = peopleById[pid]
                    val cropRect = computePaddedSquareCrop(
                        bounds = Rect(box.left.roundToInt(), box.top.roundToInt(), box.right.roundToInt(), box.bottom.roundToInt()),
                        bitmapWidth = bitmap.width,
                        bitmapHeight = bitmap.height
                    )
                    val cropBmp = runCatching {
                        Bitmap.createBitmap(bitmap, cropRect.left, cropRect.top, cropRect.width(), cropRect.height())
                    }.getOrNull()
                    val emb = assignedPerson?.embedding ?: FloatArray(0)
                    val suggested = FaceFeedbackRanker.findTopSuggestedMatch(emb, pid, allPeople)
                    val primaryConfidence = when {
                        diag.isUserVerified -> 100
                        diag.confidencePercent > 0 -> diag.confidencePercent
                        else -> 0
                    }
                    val storedBreakdown = FaceCalibrationBreakdown.fromJson(diag.calibrationBreakdownJson)
                    slots += FaceCorrectionSlot(
                        slotIndex = idx,
                        currentPersonId = pid,
                        currentPersonName = assignedPerson?.name,
                        currentAvatarPath = assignedPerson?.avatarPath,
                        normalizedBounds = NormalizedFaceBounds.fromPixelBox(box, bitmap.width, bitmap.height),
                        faceCropBitmap = cropBmp,
                        faceEmbedding = emb,
                        poseBucket = FacePoseBucket.FRONT,
                        yawDeg = 0f,
                        gender = assignedPerson?.gender ?: FaceGender.UNKNOWN,
                        suggestedCandidate = suggested,
                        confidencePercent = primaryConfidence,
                        runnerUpClusterId = suggested?.personId ?: diag.runnerUpClusterId,
                        runnerUpConfidencePercent = suggested?.confidencePercent ?: diag.runnerUpConfidencePercent,
                        isUserVerified = diag.isUserVerified,
                        calibrationBreakdown = storedBreakdown
                    )
                }
            }
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
        slots
    }

    /**
     * Commits active-learning face reassignments (`targetPersonId`, `+ Create New Person`, or
     * `"Not a person / Ignore"`), adding user-verified embeddings into the 4-bucket Pose Anchor Bank.
     */
    suspend fun commitFaceCorrections(
        imageId: Long,
        corrections: List<FaceCorrectionCommit>
    ): Boolean = clusterMutex.withLock {
        if (corrections.isEmpty()) return@withLock false
        withContext(Dispatchers.IO) {
            commitFaceCorrectionsLocked(imageId, corrections)
        }
    }

    /**
     * Commits an entire batch of staged `Identify & Fix` review decisions atomically under a
     * single mutex lock so rapid multi-photo verification saves cleanly in one pass.
     */
    suspend fun commitBatchFaceCorrections(
        batch: Map<Long, List<FaceCorrectionCommit>>
    ): Boolean = clusterMutex.withLock {
        if (batch.isEmpty()) return@withLock false
        withContext(Dispatchers.IO) {
            var anyChanged = false
            for ((imgId, commits) in batch) {
                if (commits.isNotEmpty() && commitFaceCorrectionsLocked(imgId, commits)) {
                    anyChanged = true
                }
            }
            anyChanged
        }
    }

    private fun commitFaceCorrectionsLocked(
        imageId: Long,
        corrections: List<FaceCorrectionCommit>
    ): Boolean {
        var anyChanged = false
        for (item in corrections) {
                if (item.markAsNotSure) {
                    if (item.oldPersonId != null) {
                        personDao.markFaceReviewStatus(
                            imageId = imageId,
                            personId = item.oldPersonId,
                            faceBoundsJson = item.normalizedBoundsJson,
                            status = "NOT_SURE"
                        )
                        anyChanged = true
                    }
                    continue
                }
                if (item.markAsNotAPerson) {
                    if (item.oldPersonId != null) {
                        val faceId = "$imageId:${item.normalizedBoundsJson}"
                        val oldCluster = personDao.getPersonById(item.oldPersonId)
                        val rawSim = if (oldCluster != null && item.faceEmbedding.isNotEmpty() && oldCluster.embedding.isNotEmpty()) {
                            FaceAdaptiveLearningEngine.cosineSimilarity(item.faceEmbedding, oldCluster.embedding)
                        } else 0f
                        personDao.insertFaceFeedbackPair(
                            FaceFeedbackPair(
                                faceIdA = faceId,
                                faceIdB = "cluster:${item.oldPersonId}",
                                clusterIdA = item.oldPersonId,
                                clusterIdB = item.oldPersonId,
                                label = FeedbackLabel.DIFF,
                                rawCosineSimilarity = rawSim,
                                qualityScoreA = 0.8f,
                                qualityScoreB = 0.8f,
                                reasonTag = "NOT_A_PERSON"
                            )
                        )
                        personDao.markFaceReviewStatus(
                            imageId = imageId,
                            personId = item.oldPersonId,
                            faceBoundsJson = item.normalizedBoundsJson,
                            status = "NOT_A_PERSON"
                        )
                        personDao.reassignImageFace(
                            imageId = imageId,
                            oldPersonId = item.oldPersonId,
                            newPersonId = null,
                            faceBoundsJson = item.normalizedBoundsJson
                        )
                        anyChanged = true
                    }
                    continue
                }

                val newName = item.createNewPersonName?.trim()?.takeIf { it.isNotEmpty() }
                var resolvedTargetId = item.targetPersonId

                if (resolvedTargetId == null && newName != null) {
                    val existingByName = personDao.findVisiblePersonByNormalizedName(newName, excludePersonId = -1L)
                    if (existingByName != null) {
                        resolvedTargetId = existingByName.personId
                    } else {
                        val tmpAvatar = File(avatarDir, "tmp_${System.nanoTime()}.webp")
                        val saved = item.faceCropBitmap?.let { saveAvatarWebp(it, tmpAvatar) } ?: false
                        val initMaleVotes = if (item.gender == FaceGender.MALE) 1 else 0
                        val initFemaleVotes = if (item.gender == FaceGender.FEMALE) 1 else 0
                        val insertedId = personDao.insertPerson(
                            PersonEntity(
                                name = newName,
                                avatarPath = if (saved) tmpAvatar.absolutePath else "",
                                embeddingBlob = PersonDao.floatArrayToBytes(item.faceEmbedding),
                                avatarScore = 5000f,
                                isHidden = false,
                                gender = item.gender,
                                maleVotes = initMaleVotes,
                                femaleVotes = initFemaleVotes,
                                createdAt = System.currentTimeMillis(),
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                        if (insertedId > 0L) {
                            if (saved) {
                                val finalAvatar = File(avatarDir, "person_${insertedId}.webp")
                                if (tmpAvatar.renameTo(finalAvatar)) {
                                    personDao.updatePersonAvatarAndEmbedding(
                                        personId = insertedId,
                                        embedding = item.faceEmbedding,
                                        avatarPath = finalAvatar.absolutePath,
                                        avatarScore = 5000f,
                                        gender = item.gender
                                    )
                                }
                            }
                            resolvedTargetId = insertedId
                        } else {
                            tmpAvatar.delete()
                        }
                    }
                }

                val finalTargetId = resolvedTargetId ?: continue
                personDao.reassignImageFace(
                    imageId = imageId,
                    oldPersonId = item.oldPersonId,
                    newPersonId = finalTargetId,
                    faceBoundsJson = item.normalizedBoundsJson,
                    confidencePercent = 100,
                    runnerUpClusterId = null,
                    runnerUpConfidencePercent = 0,
                    isUserVerified = true,
                    calibrationBreakdownJson = item.calibrationBreakdownJson
                )
                personDao.markFaceReviewStatus(
                    imageId = imageId,
                    personId = finalTargetId,
                    faceBoundsJson = item.normalizedBoundsJson,
                    status = "VERIFIED"
                )

                // Active-Learning Anchor Boost: store verified pose exemplar & blend centroid
                if (item.faceEmbedding.isNotEmpty()) {
                    personDao.upsertFaceExemplar(
                        personId = finalTargetId,
                        imageId = imageId,
                        embedding = item.faceEmbedding,
                        qualityScore = FaceFeedbackRanker.USER_VERIFIED_EXEMPLAR_QUALITY,
                        poseBucket = item.poseBucket,
                        yawDeg = item.yawDeg,
                        maxExemplarsPerPerson = HighPrecisionFaceEngine.TOP_EXEMPLARS_PER_PERSON,
                        isUserVerified = true
                    )
                    val targetCluster = personDao.getPersonById(finalTargetId)
                    if (targetCluster != null) {
                        val updatedCentroid = FaceFeedbackRanker.blendVerifiedCentroid(
                            existing = targetCluster.embedding,
                            verifiedAddition = item.faceEmbedding
                        )
                        personDao.updatePersonAvatarAndEmbedding(
                            personId = finalTargetId,
                            embedding = updatedCentroid,
                            avatarPath = null,
                            avatarScore = null
                        )
                        val faceId = "$imageId:${item.normalizedBoundsJson}"
                        val now = System.currentTimeMillis()
                        val targetSim = FaceAdaptiveLearningEngine.cosineSimilarity(item.faceEmbedding, targetCluster.embedding)
                        // If reassigned from another cluster, record DIFF hard constraint & tighten old cluster threshold
                        val oldPid = item.oldPersonId
                        if (oldPid != null && oldPid > 0L && oldPid != finalTargetId) {
                            val oldCluster = personDao.getPersonById(oldPid)
                            val oldSim = if (oldCluster != null && oldCluster.embedding.isNotEmpty()) {
                                FaceAdaptiveLearningEngine.cosineSimilarity(item.faceEmbedding, oldCluster.embedding)
                            } else 0f
                            personDao.insertFaceFeedbackPair(
                                FaceFeedbackPair(
                                    faceIdA = faceId,
                                    faceIdB = "cluster:$oldPid",
                                    clusterIdA = oldPid,
                                    clusterIdB = finalTargetId,
                                    label = FeedbackLabel.DIFF,
                                    rawCosineSimilarity = oldSim,
                                    qualityScoreA = 0.8f,
                                    qualityScoreB = 0.8f,
                                    reasonTag = "USER_SPLIT_REASSIGN",
                                    timestamp = now
                                )
                            )
                            val existingOldProfile = personDao.getPersonClusterProfile(oldPid)
                                ?: PersonClusterProfile(
                                    clusterId = oldPid,
                                    prototypes = if (oldCluster != null && oldCluster.embedding.isNotEmpty()) listOf(oldCluster.embedding) else emptyList(),
                                    adaptiveThreshold = FaceAdaptiveLearningEngine.DEFAULT_ADAPTIVE_THRESHOLD
                                )
                            personDao.upsertPersonClusterProfile(
                                FaceAdaptiveLearningEngine.updateProfileOnSplit(
                                    profile = existingOldProfile,
                                    rawCosineSimilarity = oldSim,
                                    qualityScoreA = 0.8f,
                                    qualityScoreB = 0.8f,
                                    nowMs = now
                                )
                            )
                        }
                        // Record SAME feedback & update target multi-prototype profile
                        personDao.insertFaceFeedbackPair(
                            FaceFeedbackPair(
                                faceIdA = faceId,
                                faceIdB = "cluster:$finalTargetId",
                                clusterIdA = finalTargetId,
                                clusterIdB = finalTargetId,
                                label = FeedbackLabel.SAME,
                                rawCosineSimilarity = targetSim,
                                qualityScoreA = 0.85f,
                                qualityScoreB = 0.85f,
                                reasonTag = if (oldPid == finalTargetId) "USER_CONFIRM" else "USER_ASSIGN",
                                timestamp = now
                            )
                        )
                        val existingTargetProfile = personDao.getPersonClusterProfile(finalTargetId)
                            ?: PersonClusterProfile(
                                clusterId = finalTargetId,
                                prototypes = if (targetCluster.embedding.isNotEmpty()) listOf(targetCluster.embedding) else emptyList(),
                                adaptiveThreshold = FaceAdaptiveLearningEngine.DEFAULT_ADAPTIVE_THRESHOLD
                            )
                        personDao.upsertPersonClusterProfile(
                            FaceAdaptiveLearningEngine.updateProfileOnMerge(
                                targetProfile = existingTargetProfile,
                                sourcePrototypes = listOf(item.faceEmbedding),
                                rawCosineSimilarity = targetSim,
                                qualityScoreA = 0.85f,
                                qualityScoreB = 0.85f,
                                nowMs = now
                            )
                        )
                    }
                }
                anyChanged = true
            }
            if (anyChanged) {
                personDao.markImageFaceScanned(imageId, PersonDao.CURRENT_FACE_SCAN_VERSION)
            }
        return anyChanged
    }

    sealed class MyFaceEnrollmentResult {
        data class MatchedExisting(val personId: Long, val similarity: Float) : MyFaceEnrollmentResult()
        data class CreatedNew(val personId: Long) : MyFaceEnrollmentResult()
        data object NoFaceDetected : MyFaceEnrollmentResult()
    }

    suspend fun enrollMyFaceFromUri(
        uri: Uri,
        matchedImageId: Long? = null
    ): MyFaceEnrollmentResult {
        val bitmap = withContext(Dispatchers.IO) {
            decodeDownscaledBitmap(uri, "", MAX_ANALYSIS_DIM)
        } ?: return MyFaceEnrollmentResult.NoFaceDetected
        return try {
            enrollMyFaceFromBitmap(bitmap, matchedImageId)
        } finally {
            bitmap.recycle()
        }
    }

    suspend fun enrollMyFaceFromBitmap(
        bitmap: Bitmap,
        matchedImageId: Long? = null
    ): MyFaceEnrollmentResult = withContext(Dispatchers.Default) {
        if (bitmap.isRecycled || bitmap.width < 32 || bitmap.height < 32) {
            return@withContext MyFaceEnrollmentResult.NoFaceDetected
        }
        val detected = detectAllFacesMultiScale(bitmap, enableQuadrantTiling = false)
            .ifEmpty { detectAllFacesMultiScale(bitmap, enableQuadrantTiling = true) }
        val primary = detected.maxByOrNull { it.box.area }
            ?: return@withContext MyFaceEnrollmentResult.NoFaceDetected

        val crops = runCatching { FaceAligner.alignAndCropDual(bitmap, primary) }.getOrNull()
            ?: return@withContext MyFaceEnrollmentResult.NoFaceDetected
        if (!FaceAligner.isValidAlignedFaceCrop(crops.modelBitmap)) {
            crops.modelBitmap.recycle()
            crops.avatarBitmap.recycle()
            return@withContext MyFaceEnrollmentResult.NoFaceDetected
        }

        val emb = runCatching {
            val arc = highPrecisionFaceEngine.extract512Embedding(bitmap, primary, crops.modelBitmap)
            if (arc.isNotEmpty()) arc else extractFaceEmbedding(crops.modelBitmap, primary)
        }.getOrDefault(FloatArray(0))
        val genderRes = runCatching {
            FaceGenderClassifier.classifyFace(crops.modelBitmap, primary, semanticVisionEngine)
        }.getOrDefault(GenderClassificationResult())
        crops.modelBitmap.recycle()

        if (emb.isEmpty()) {
            crops.avatarBitmap.recycle()
            return@withContext MyFaceEnrollmentResult.NoFaceDetected
        }

        withContext(Dispatchers.IO) {
            clusterMutex.withLock {
                val allPeople = personDao.getAllPeopleForMatching()
                var bestPerson: PersonWithCount? = null
                var bestSim = -1f
                for (cand in allPeople) {
                    if (cand.embedding.size != emb.size) continue
                    val sim = cosineSimilarity(emb, cand.embedding)
                    if (sim > bestSim) {
                        bestSim = sim
                        bestPerson = cand
                    }
                }
                if (bestPerson != null && bestSim >= MY_FACE_ENROLL_MATCH_THRESHOLD) {
                    crops.avatarBitmap.recycle()
                    personDao.setCurrentUserPerson(bestPerson.personId)
                    return@withLock MyFaceEnrollmentResult.MatchedExisting(bestPerson.personId, bestSim)
                }

                val avatarDir = File(appContext.filesDir, "people_avatars").apply { mkdirs() }
                val tmpFile = File(avatarDir, "tmp_me_${System.nanoTime()}.webp")
                val saved = saveAvatarWebp(crops.avatarBitmap, tmpFile)
                crops.avatarBitmap.recycle()

                val now = System.currentTimeMillis()
                val insertedId = personDao.insertPerson(
                    PersonEntity(
                        name = null,
                        avatarPath = if (saved) tmpFile.absolutePath else "",
                        embeddingBlob = PersonDao.floatArrayToBytes(emb),
                        avatarScore = 5000f,
                        isHidden = false,
                        isCurrentUser = true,
                        gender = genderRes.gender,
                        maleVotes = if (genderRes.gender == FaceGender.MALE) 1 else 0,
                        femaleVotes = if (genderRes.gender == FaceGender.FEMALE) 1 else 0,
                        createdAt = now,
                        updatedAt = now
                    )
                )
                if (insertedId <= 0L) {
                    tmpFile.delete()
                    return@withLock MyFaceEnrollmentResult.NoFaceDetected
                }
                if (saved) {
                    val finalFile = File(avatarDir, "person_${insertedId}.webp")
                    if (tmpFile.renameTo(finalFile)) {
                        personDao.updatePersonAvatarAndEmbedding(
                            personId = insertedId,
                            embedding = emb,
                            avatarPath = finalFile.absolutePath,
                            avatarScore = 5000f,
                            gender = genderRes.gender
                        )
                    }
                }
                if (matchedImageId != null && matchedImageId > 0L) {
                    val boundsJson = NormalizedFaceBounds.fromPixelBox(primary.box, bitmap.width, bitmap.height).toJsonString()
                    personDao.reassignImageFace(
                        imageId = matchedImageId,
                        oldPersonId = null,
                        newPersonId = insertedId,
                        faceBoundsJson = boundsJson,
                        confidencePercent = 100,
                        runnerUpClusterId = null,
                        runnerUpConfidencePercent = 0,
                        isUserVerified = true,
                        calibrationBreakdownJson = "{}"
                    )
                }
                personDao.setCurrentUserPerson(insertedId)
                MyFaceEnrollmentResult.CreatedNew(insertedId)
            }
        }
    }

    /**
     * On-demand higher-resolution (`1280px`) face rescan triggered from Photo Viewer `More -> Rescan Faces`.
     * Runs existing ML Kit detector with relaxed `minFaceSize = 0.04f`, skips overlapping saved boxes
     * (`IoU > 0.5f`), and returns how many new faces were detected and stored.
     */
    suspend fun rescanSingleImageForFaces(item: ScreenshotItem): Int = withContext(Dispatchers.Default) {
        if (item.isVideo || item.isRecycled) return@withContext 0
        val bitmap = withContext(Dispatchers.IO) {
            decodeDownscaledBitmap(item.uri, item.filePath, FaceRescanHelper.RESCAN_MAX_DIM_PX)
        } ?: return@withContext 0
        try {
            val detector = FaceDetection.getClient(
                FaceDetectorOptions.Builder()
                    .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
                    .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                    .setMinFaceSize(FaceRescanHelper.RESCAN_MIN_FACE_SIZE)
                    .build()
            )
            val safeCopy = try {
                bitmap.copy(bitmap.config ?: Bitmap.Config.ARGB_8888, false)
            } catch (_: Throwable) {
                runCatching { detector.close() }
                return@withContext 0
            } ?: run {
                runCatching { detector.close() }
                return@withContext 0
            }
            val detectedFaces = suspendCancellableCoroutine<List<com.google.mlkit.vision.face.Face>> { cont ->
                val input = InputImage.fromBitmap(safeCopy, 0)
                detector.process(input)
                    .addOnSuccessListener { faces ->
                        if (cont.isActive) cont.resume(faces) {}
                    }
                    .addOnFailureListener {
                        if (cont.isActive) cont.resume(emptyList()) {}
                    }
                    .addOnCompleteListener {
                        if (!safeCopy.isRecycled) safeCopy.recycle()
                        runCatching { detector.close() }
                    }
            }
            if (detectedFaces.isEmpty()) return@withContext 0

            val existingBounds = withContext(Dispatchers.IO) {
                personDao.getLinkedFaceDiagnosticsForImage(item.id)
                    .mapNotNull { NormalizedFaceBounds.parseJson(it.faceBounds) }
            }
            val candidates = detectedFaces.map {
                FaceAligner.fromMlKitFace(it, tileOffsetX = 0, tileOffsetY = 0, fromTile = false)
            }
            val newCandidates = candidates.filter { cand ->
                val nb = NormalizedFaceBounds.fromPixelBox(cand.box, bitmap.width, bitmap.height)
                existingBounds.none { saved ->
                    FaceRescanHelper.computeNormalizedIoU(nb, saved) > FaceRescanHelper.DUPLICATE_FACE_IOU_THRESHOLD
                }
            }
            if (newCandidates.isEmpty()) return@withContext 0

            clusterFacesForImage(
                imageId = item.id,
                bitmap = bitmap,
                faces = newCandidates,
                isScreenshot = item.isScreenshot,
                hasTextHeavyMetadata = false,
                capturedAtMs = item.dateAdded
            )
            newCandidates.size
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    /**
     * Fallback for Manual Face Tag Mode: crops the user-marked normalized region from the bitmap,
     * extracts a GhostFaceNetV2 embedding, and saves it as a user-verified face entry.
     */
    suspend fun saveManualFaceRegion(
        item: ScreenshotItem,
        bounds: NormalizedFaceBounds
    ): Boolean = withContext(Dispatchers.Default) {
        if (item.isVideo || item.isRecycled) return@withContext false
        val bitmap = withContext(Dispatchers.IO) {
            decodeDownscaledBitmap(item.uri, item.filePath, FaceRescanHelper.RESCAN_MAX_DIM_PX)
        } ?: return@withContext false
        try {
            val left = (bounds.left * bitmap.width).toInt().coerceIn(0, (bitmap.width - 1).coerceAtLeast(0))
            val top = (bounds.top * bitmap.height).toInt().coerceIn(0, (bitmap.height - 1).coerceAtLeast(0))
            val right = (bounds.right * bitmap.width).toInt().coerceIn(left + 1, bitmap.width)
            val bottom = (bounds.bottom * bitmap.height).toInt().coerceIn(top + 1, bitmap.height)
            val cropW = (right - left).coerceAtLeast(16)
            val cropH = (bottom - top).coerceAtLeast(16)
            val crop = Bitmap.createBitmap(bitmap, left, top, cropW, cropH)
            try {
                val embedding = runCatching {
                    val aligned = Bitmap.createScaledBitmap(crop, HighPrecisionFaceEngine.INPUT_SIZE_PX, HighPrecisionFaceEngine.INPUT_SIZE_PX, true)
                    try {
                        val candidate = DetectedFaceCandidate(
                            box = PixelBox(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat()),
                            headEulerAngleY = 0f,
                            headEulerAngleX = 0f,
                            headEulerAngleZ = 0f
                        )
                        val v512 = highPrecisionFaceEngine.extract512Embedding(bitmap, candidate, aligned)
                        if (v512.isNotEmpty()) v512 else extractFaceEmbedding(aligned, candidate)
                    } finally {
                        if (aligned !== crop && !aligned.isRecycled) aligned.recycle()
                    }
                }.getOrDefault(FloatArray(0))

                withContext(Dispatchers.IO) {
                    val tmpAvatar = File(avatarDir, "manual_${System.nanoTime()}.webp")
                    val savedAvatar = saveAvatarWebp(crop, tmpAvatar)
                    val personId = personDao.insertPerson(
                        PersonEntity(
                            name = null,
                            avatarPath = if (savedAvatar) tmpAvatar.absolutePath else "",
                            embeddingBlob = PersonDao.floatArrayToBytes(embedding),
                            avatarScore = FaceFeedbackRanker.USER_VERIFIED_EXEMPLAR_QUALITY,
                            isHidden = false,
                            createdAt = System.currentTimeMillis(),
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                    if (personId > 0L) {
                        if (savedAvatar) {
                            val finalAvatar = File(avatarDir, "person_${personId}.webp")
                            if (tmpAvatar.renameTo(finalAvatar)) {
                                personDao.updatePersonAvatarAndEmbedding(
                                    personId = personId,
                                    embedding = embedding,
                                    avatarPath = finalAvatar.absolutePath,
                                    avatarScore = FaceFeedbackRanker.USER_VERIFIED_EXEMPLAR_QUALITY
                                )
                            }
                        }
                        personDao.reassignImageFace(
                            imageId = item.id,
                            oldPersonId = null,
                            newPersonId = personId,
                            faceBoundsJson = bounds.toJsonString(),
                            confidencePercent = 100,
                            runnerUpClusterId = null,
                            runnerUpConfidencePercent = 0,
                            isUserVerified = true
                        )
                        personDao.markFaceReviewStatus(
                            imageId = item.id,
                            personId = personId,
                            faceBoundsJson = bounds.toJsonString(),
                            status = "VERIFIED"
                        )
                        true
                    } else {
                        tmpAvatar.delete()
                        false
                    }
                }
            } finally {
                if (!crop.isRecycled) crop.recycle()
            }
        } catch (_: Throwable) {
            false
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    companion object {
        const val MY_FACE_ENROLL_MATCH_THRESHOLD = 0.68f
        const val MAX_ANALYSIS_DIM = 1440
        const val MIN_TILE_SOURCE_DIM = 720
        const val MIN_FACE_SIZE_RATIO = 0.05f
        const val MIN_FACE_PIXEL_SIDE = RealHumanFaceValidator.MIN_FACE_BOX_PX
        const val MAX_HEAD_YAW_DEG = RealHumanFaceValidator.MAX_YAW_DEG
        const val AVATAR_SIZE_PX = 160
        const val EMBEDDING_DIM = 192
        const val SIMILARITY_THRESHOLD = FaceAligner.STANDARD_SIMILARITY_THRESHOLD

        private val TEXT_HEAVY_CATEGORY_IDS = setOf(
            "receipts", "upi", "payments", "documents", "bills", "notes", "code", "tickets"
        )

        /**
         * Smart Pre-Filter: pure text/UPI/receipt screenshots run single-pass detection (~3x faster),
         * whereas photos and mixed visual media use Two-Pass multi-scale quadrant tiling.
         */
        fun shouldUseMultiScaleTiling(item: ScreenshotItem): Boolean {
            if (!item.isScreenshot) return true
            val textLen = item.ocrText?.trim()?.length ?: 0
            val cat = item.categoryId?.lowercase().orEmpty()
            if (cat in TEXT_HEAVY_CATEGORY_IDS && textLen >= 100) return false
            if (textLen >= 280) return false
            return true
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

        fun updateRunningCentroid(existing: FloatArray, existingCount: Int, added: FloatArray): FloatArray {
            if (existing.size != added.size || existing.isEmpty()) return l2Normalize(added)
            val n = existingCount.coerceAtLeast(1).toFloat()
            val merged = FloatArray(existing.size) { i ->
                (existing[i] * n + added[i]) / (n + 1f)
            }
            return l2Normalize(merged)
        }

        fun computePaddedSquareCrop(
            bounds: Rect,
            bitmapWidth: Int,
            bitmapHeight: Int,
            padFraction: Float = 0.25f
        ): Rect {
            val baseSize = max(bounds.width(), bounds.height()).coerceAtLeast(1)
            val halfSide = ((baseSize * (1f + padFraction * 2f)) / 2f).roundToInt()
            val cx = bounds.centerX()
            val cy = bounds.centerY()
            val left = (cx - halfSide).coerceIn(0, (bitmapWidth - 1).coerceAtLeast(0))
            val top = (cy - halfSide).coerceIn(0, (bitmapHeight - 1).coerceAtLeast(0))
            val right = (cx + halfSide).coerceIn(left + 1, bitmapWidth.coerceAtLeast(left + 1))
            val bottom = (cy + halfSide).coerceIn(top + 1, bitmapHeight.coerceAtLeast(top + 1))
            return Rect(left, top, right, bottom)
        }
    }
}

data class FaceScanProgressState(
    val isScanning: Boolean = false,
    val scannedCount: Int = 0,
    val totalCount: Int = 0,
    val peopleFound: Int = 0,
    val isReindexingMode: Boolean = false
)

/**
 * Pure JVM-testable helper governing auto-recovery when `people` is empty despite active media,
 * and formatting live progress banner copy in `AllPeopleScreen`.
 */
object FaceScanRecoveryHelper {
    fun filterEligibleCandidates(
        items: List<ScreenshotItem>,
        alreadyScanned: Set<Long>
    ): List<ScreenshotItem> = items.filter { item ->
        !item.isRecycled &&
            !item.isHidden &&
            !item.isArchived &&
            item.id !in alreadyScanned &&
            !item.isVideo &&
            (item.sizeBytes > 0L || item.width > 0) &&
            ImageIngestionEngine.isSupportedMediaAsset(
                mimeType = item.originalMimeType,
                displayName = item.filename,
                filePath = item.filePath
            )
    }

    fun shouldTriggerEmptyClusterRecovery(
        visiblePeopleCount: Int,
        activePhotoCount: Int
    ): Boolean = visiblePeopleCount == 0 && activePhotoCount > 0

    fun formatProgressLabel(progress: FaceScanProgressState): String {
        if (!progress.isScanning) return ""
        if (progress.isReindexingMode) {
            return if (progress.totalCount > 0) {
                "Re-indexing real human faces... ${progress.scannedCount.coerceAtMost(progress.totalCount)} / ${progress.totalCount}"
            } else {
                "Re-indexing real human faces..."
            }
        }
        return if (progress.totalCount > 0) {
            "Scanning faces • ${progress.scannedCount.coerceAtMost(progress.totalCount)} / ${progress.totalCount} • ${progress.peopleFound} people"
        } else {
            "Scanning library for faces..."
        }
    }
}
