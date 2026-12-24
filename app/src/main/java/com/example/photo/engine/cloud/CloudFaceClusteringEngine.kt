package com.example.photo.engine.cloud

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import com.example.photo.engine.ai.DetectedFaceCandidate
import com.example.photo.engine.ai.FaceAligner
import com.example.photo.engine.ai.FaceClusteringEngine
import com.example.photo.engine.ai.FaceGender
import com.example.photo.engine.ai.FaceGenderClassifier
import com.example.photo.engine.ai.FaceMatchInput
import com.example.photo.engine.ai.GenderClassificationResult
import com.example.photo.engine.ai.HighPrecisionFaceEngine
import com.example.photo.engine.ai.LiteRtVisionModelAdapter
import com.example.photo.engine.ai.NormalizedFaceBounds
import com.example.photo.engine.ai.OcrBoxMetrics
import com.example.photo.engine.ai.PersonMatchTarget
import com.example.photo.engine.ai.PixelBox
import com.example.photo.engine.ai.RealHumanFaceValidator
import com.example.photo.engine.ai.SemanticVisionEngine
import com.example.photo.engine.db.dao.CloudMediaDao
import com.example.photo.engine.db.dao.CloudMediaEntity
import com.example.photo.engine.db.dao.CloudPersonEntity
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * On-device ML Kit + upright crop face clustering engine for Google Photos cloud streams.
 * Streams `=w600-h600-c` thumbnails purely in memory with Bearer auth and stores face clusters
 * + `160x160` avatars strictly isolated under `ownerSubId`.
 */
class CloudFaceClusteringEngine(
    context: Context,
    private val cloudMediaDao: CloudMediaDao
) {
    private val appContext = context.applicationContext ?: context
    private val clusterMutex = Mutex()
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private val faceDetector by lazy {
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_NONE)
            .setMinFaceSize(FaceClusteringEngine.MIN_FACE_SIZE_RATIO)
            .build()
        FaceDetection.getClient(options)
    }

    private val highPrecisionFaceEngine by lazy {
        HighPrecisionFaceEngine(appContext)
    }
    private val visionAdapter by lazy {
        LiteRtVisionModelAdapter(appContext, "models/mobilenet_v3_small.tflite")
    }
    private val semanticVisionEngine by lazy {
        SemanticVisionEngine(appContext)
    }
    private val textRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun clusterUnscannedCloudMedia(
        ownerSubId: String,
        bearerToken: String?,
        batchLimit: Int = 40
    ): Boolean = withContext(Dispatchers.Default) {
        val activePhotos = withContext(Dispatchers.IO) {
            cloudMediaDao.getActiveMediaForAccount(ownerSubId).filter { !it.isVideo }
        }
        if (activePhotos.isEmpty()) return@withContext false
        val scannedIds = withContext(Dispatchers.IO) {
            cloudMediaDao.getFaceScannedCloudMediaIds(ownerSubId)
        }
        val candidates = activePhotos.filter { it.id !in scannedIds }.take(batchLimit)
        if (candidates.isEmpty()) return@withContext false

        val accountAvatarDir = File(appContext.filesDir, "cloud_face_avatars/$ownerSubId").apply {
            if (!exists()) mkdirs()
        }
        var changed = false

        for (media in candidates) {
            val bmp = withContext(Dispatchers.IO) {
                downloadCloudThumbBitmap(media, bearerToken)
            }
            if (bmp == null) {
                // Do not permanently mark unreadable/offline downloads as scanned
                continue
            }
            try {
                val faces = detectFacesSuspend(bmp).map {
                    FaceAligner.fromMlKitFace(it, tileOffsetX = 0, tileOffsetY = 0, fromTile = false)
                }
                if (faces.isNotEmpty()) {
                    if (assignFacesToAccountClusters(ownerSubId, media.id, bmp, faces, media.isScreenshot, accountAvatarDir)) {
                        changed = true
                    }
                }
                withContext(Dispatchers.IO) {
                    cloudMediaDao.markCloudMediaFaceScanned(ownerSubId, media.id)
                }
            } catch (_: Throwable) {
            } finally {
                if (!bmp.isRecycled) bmp.recycle()
            }
        }
        changed
    }

    private suspend fun assignFacesToAccountClusters(
        ownerSubId: String,
        cloudMediaId: Long,
        bitmap: Bitmap,
        faces: List<DetectedFaceCandidate>,
        isScreenshot: Boolean,
        avatarDir: File
    ): Boolean = clusterMutex.withLock {
        val existingClusters = withContext(Dispatchers.IO) {
            cloudMediaDao.getAllPeopleForAccount(ownerSubId, includeHidden = true)
        }.toMutableList()

        val matchTargets = existingClusters.map {
            PersonMatchTarget(
                personId = it.personId,
                centroidEmbedding = it.embedding,
                photoCount = it.photoCount.coerceAtLeast(1),
                avatarScore = it.avatarScore
            )
        }

        val humanPrototypes = if (semanticVisionEngine.isImageReady && semanticVisionEngine.isTextReady) {
            semanticVisionEngine.getHumanVsIllustrationPrototypes()
        } else {
            null
        }
        val validFaces = mutableListOf<QuadCloudFace>()
        for (candidate in faces) {
            val ocrMetrics = measureFaceBoxOcrMetrics(bitmap, candidate.box)
            if (!RealHumanFaceValidator.validateGeometryPoseAndOcr(
                    candidate = candidate,
                    ocrMetrics = ocrMetrics
                )
            ) {
                continue
            }
            val crops = runCatching { FaceAligner.alignAndCropDual(bitmap, candidate) }.getOrNull() ?: continue
            if (!FaceAligner.isValidAlignedFaceCrop(crops.modelBitmap) ||
                !RealHumanFaceValidator.isBitmapRealHumanFace(crops.modelBitmap)
            ) {
                crops.modelBitmap.recycle()
                crops.avatarBitmap.recycle()
                continue
            }
            if (humanPrototypes != null) {
                val clipEmb = runCatching {
                    semanticVisionEngine.encodeImage(crops.avatarBitmap)
                }.getOrNull()
                if (clipEmb != null && clipEmb.isNotEmpty() &&
                    !RealHumanFaceValidator.isSemanticRealHuman(
                        imageEmbedding = clipEmb,
                        humanPromptEmbedding = humanPrototypes.first,
                        illustrationPromptEmbedding = humanPrototypes.second
                    )
                ) {
                    crops.modelBitmap.recycle()
                    crops.avatarBitmap.recycle()
                    continue
                }
            }
            val emb512 = runCatching {
                highPrecisionFaceEngine.extract512Embedding(
                    sourceBitmap = bitmap,
                    candidate = candidate,
                    fallbackAlignedCrop = crops.modelBitmap
                )
            }.getOrDefault(FloatArray(0))
            val emb = if (emb512.isNotEmpty()) {
                emb512
            } else {
                val rawEmb = runCatching { visionAdapter.extractEmbedding(crops.modelBitmap) }.getOrDefault(FloatArray(0))
                FaceClusteringEngine.l2Normalize(FaceAligner.foldEmbeddingToDim(rawEmb, 160))
            }
            val genderResult = if (emb.isNotEmpty()) {
                runCatching {
                    FaceGenderClassifier.classifyFace(
                        alignedFaceBitmap112 = crops.modelBitmap,
                        candidate = candidate,
                        semanticVisionEngine = semanticVisionEngine
                    )
                }.getOrDefault(GenderClassificationResult())
            } else {
                GenderClassificationResult()
            }
            crops.modelBitmap.recycle()
            if (emb.isEmpty()) {
                crops.avatarBitmap.recycle()
                continue
            }
            val boundsJson = NormalizedFaceBounds.fromPixelBox(
                candidate.box,
                bitmap.width,
                bitmap.height
            ).toJsonString()
            validFaces += QuadCloudFace(candidate, emb, crops.avatarBitmap, boundsJson, genderResult.gender)
        }

        if (validFaces.isEmpty()) return@withLock false

        val hpDim = com.example.photo.engine.ai.HighPrecisionFaceEngine.ARCFACE_EMBEDDING_DIM
        val is512Mode = validFaces.any { it.embedding.size == hpDim } &&
            existingClusters.all { it.embedding.isEmpty() || it.embedding.size == hpDim }

        val matchByIdx: Map<Int, Long?> = if (is512Mode) {
            val targets512 = existingClusters
                .filter { it.embedding.size == hpDim }
                .map {
                    com.example.photo.engine.ai.MultiAnchorPersonTarget(
                        personId = it.personId,
                        centroidEmbedding = it.embedding,
                        exemplarEmbeddings = listOf(it.embedding),
                        photoCount = it.photoCount.coerceAtLeast(1),
                        avatarScore = it.avatarScore
                    )
                }
            com.example.photo.engine.ai.HighPrecisionFaceEngine.assignFacesHighPrecision(
                faces = validFaces.mapIndexed { idx, face ->
                    FaceMatchInput(
                        index = idx,
                        embedding = face.embedding,
                        faceWidthPx = face.candidate.box.width,
                        gender = face.gender
                    )
                },
                existingPeople = targets512
            ).associate { it.faceIndex to it.matchedPersonId }
        } else {
            FaceAligner.assignFacesGreedyOneToOne(
                faces = validFaces.mapIndexed { idx, face ->
                    FaceMatchInput(
                        index = idx,
                        embedding = face.embedding,
                        faceWidthPx = face.candidate.box.width,
                        gender = face.gender
                    )
                },
                existingPeople = matchTargets.filter { it.centroidEmbedding.size == validFaces.first().embedding.size },
                similarityFn = FaceClusteringEngine::cosineSimilarity
            ).associate { it.faceIndex to it.matchedPersonId }
        }

        var anySaved = false
        for (idx in validFaces.indices) {
            val face = validFaces[idx]
            val cand = face.candidate
            val emb = face.embedding
            val avatarBmp = face.avatarBitmap
            val boundsJson = face.boundsJson
            val matchedId = matchByIdx[idx]
            val score = FaceAligner.computeAvatarQualityScore(cand.box.width, cand.box.height, cand.headEulerAngleY)
            if (matchedId != null) {
                val matched = existingClusters.find { it.personId == matchedId }
                val updatedEmb = if (matched != null && abs(cand.headEulerAngleY) <= 24f) {
                    FaceClusteringEngine.updateRunningCentroid(matched.embedding, matched.photoCount, emb)
                } else {
                    matched?.embedding ?: emb
                }
                val targetAvatar = File(avatarDir, "person_${matchedId}.webp")
                val upgradeAvatar = matched == null || score > matched.avatarScore * 1.15f || !targetAvatar.exists()
                val newAvatarPath = if (upgradeAvatar && saveAvatarWebp(avatarBmp, targetAvatar)) targetAvatar.absolutePath else null
                withContext(Dispatchers.IO) {
                    cloudMediaDao.linkCloudMediaToPerson(ownerSubId, cloudMediaId, matchedId, boundsJson)
                    cloudMediaDao.updateCloudPersonAvatarAndEmbedding(
                        ownerSubId = ownerSubId,
                        personId = matchedId,
                        embedding = updatedEmb,
                        avatarPath = newAvatarPath,
                        avatarScore = if (newAvatarPath != null) score else null
                    )
                }
                anySaved = true
            } else {
                val tmp = File(avatarDir, "tmp_${System.nanoTime()}.webp")
                val savedTmp = withContext(Dispatchers.IO) { saveAvatarWebp(avatarBmp, tmp) }
                if (savedTmp) {
                    val insertedId = withContext(Dispatchers.IO) {
                        val pid = cloudMediaDao.insertCloudPerson(
                            CloudPersonEntity(
                                ownerSubId = ownerSubId,
                                name = null,
                                avatarPath = tmp.absolutePath,
                                embeddingBlob = com.example.photo.engine.db.dao.PersonDao.floatArrayToBytes(emb),
                                avatarScore = score,
                                createdAt = System.currentTimeMillis()
                            )
                        )
                        if (pid > 0L) {
                            val finalFile = File(avatarDir, "person_${pid}.webp")
                            if (tmp.renameTo(finalFile)) {
                                cloudMediaDao.updateCloudPersonAvatarAndEmbedding(ownerSubId, pid, emb, finalFile.absolutePath, score)
                            }
                            cloudMediaDao.linkCloudMediaToPerson(ownerSubId, cloudMediaId, pid, boundsJson)
                        } else {
                            tmp.delete()
                        }
                        pid
                    }
                    if (insertedId > 0L) anySaved = true
                }
            }
            avatarBmp.recycle()
        }
        anySaved
    }

    private fun downloadCloudThumbBitmap(media: CloudMediaEntity, bearerToken: String?): Bitmap? {
        return try {
            val targetUrl = media.thumbnailUrl(512)
            val bytes = if (targetUrl.startsWith("content://") || targetUrl.startsWith("file://")) {
                appContext.contentResolver.openInputStream(android.net.Uri.parse(targetUrl))?.use { it.readBytes() }
            } else {
                val req = Request.Builder().url(targetUrl).apply {
                    if (!bearerToken.isNullOrBlank()) addHeader("Authorization", "Bearer $bearerToken")
                }.build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) null else resp.body?.bytes()
                }
            } ?: return null

            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
            var sampleSize = 1
            val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
            while (maxDim / sampleSize > 720) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize.coerceAtLeast(1)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
        } catch (_: Throwable) {
            null
        }
    }

    private fun saveAvatarWebp(bmp: Bitmap, target: File): Boolean {
        return try {
            val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
            FileOutputStream(target).use { fos ->
                bmp.compress(format, 88, fos)
            }
            true
        } catch (_: Throwable) {
            false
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

    private data class QuadCloudFace(
        val candidate: DetectedFaceCandidate,
        val embedding: FloatArray,
        val avatarBitmap: Bitmap,
        val boundsJson: String,
        val gender: FaceGender
    )

    private suspend fun detectFacesSuspend(bitmap: Bitmap): List<com.google.mlkit.vision.face.Face> {
        val safeCopy = try {
            bitmap.copy(bitmap.config ?: Bitmap.Config.ARGB_8888, false)
        } catch (_: Throwable) {
            return emptyList()
        } ?: return emptyList()
        return suspendCancellableCoroutine { cont ->
            faceDetector.process(InputImage.fromBitmap(safeCopy, 0))
                .addOnSuccessListener { faces -> if (cont.isActive) cont.resume(faces) }
                .addOnFailureListener { if (cont.isActive) cont.resume(emptyList()) }
                .addOnCompleteListener { if (!safeCopy.isRecycled) safeCopy.recycle() }
        }
    }
}
