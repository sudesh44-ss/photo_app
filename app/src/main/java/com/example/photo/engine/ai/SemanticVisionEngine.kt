package com.example.photo.engine.ai

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class ContrastivePromptDefinition(
    val label: String,
    val prompt: String,
    val relatedSynonyms: List<String> = emptyList()
)

data class SemanticSceneClassification(
    val primaryLabel: String?,
    val bestScore: Float,
    val bestCandidateLabel: String,
    val secondBestLabel: String?,
    val secondBestScore: Float,
    val margin: Float,
    val scoredCandidates: List<Pair<String, Float>>
) {
    val isConfident: Boolean get() = primaryLabel != null
}

/**
 * 100% On-Device Zero-Shot Multimodal Vision-Language Engine powered by MobileCLIP-S0 (LiteRT).
 *
 * Uses dual 512-dimensional aligned encoders (`mobileclip_image.tflite` + `mobileclip_text.tflite` +
 * `spm.model`) so Glimpse understands visual context (Birthday vs Marriage vs Party, Beach vs
 * Construction Site vs Clay Pots, Temple, Trekking, Robots, Pokémon vs Anime) with zero OCR text.
 */
class SemanticVisionEngine(private val context: Context) {

    private val appContext = context.applicationContext ?: context
    private val imageMutex = Mutex()
    private val textMutex = Mutex()

    @Volatile
    private var imageInterpreter: Interpreter? = null

    @Volatile
    private var textInterpreter: Interpreter? = null

    @Volatile
    private var imageChecked = false

    @Volatile
    private var textChecked = false

    @Volatile
    private var gpuDelegateRef: AutoCloseable? = null

    @Volatile
    var imageEmbeddingDim: Int = EMBEDDING_DIM
        private set

    @Volatile
    var textEmbeddingDim: Int = EMBEDDING_DIM
        private set

    private var imageIsNchw: Boolean = true
    private var imageInputSize: Int = IMAGE_INPUT_SIZE
    private var textIdsInputIdx: Int = 0
    private var textEosInputIdx: Int = 1

    private val textEmbeddingCache = ConcurrentHashMap<String, FloatArray>()

    // Pooled direct buffers reused under imageMutex / textMutex to avoid per-image native heap churn
    private var pooledImagePixels: IntArray? = null
    private var pooledImageInputBuffer: ByteBuffer? = null
    private var pooledTextTokenBuffer: ByteBuffer? = null
    private var pooledTextEosBuffer: ByteBuffer? = null

    @Volatile
    private var promptEmbeddingsCache: Map<String, FloatArray>? = null

    @Volatile
    private var humanIllustrationPrototypesCache: Pair<FloatArray, FloatArray>? = null

    @Volatile
    private var genderPrototypesCache: Pair<List<FloatArray>, List<FloatArray>>? = null

    @Volatile
    private var fiveAnchorHumanPrototypesCache: Pair<FloatArray, List<FloatArray>>? = null

    suspend fun getHumanVsIllustrationPrototypes(): Pair<FloatArray, FloatArray>? {
        humanIllustrationPrototypesCache?.let { return it }
        if (!ensureTextEncoder()) return null
        val human = encodeText(RealHumanFaceValidator.HUMAN_PHOTO_PROMPT)
        val nonHuman = encodeText(RealHumanFaceValidator.NON_HUMAN_ILLUSTRATION_PROMPT)
        if (human.isEmpty() || nonHuman.isEmpty()) return null
        return (human to nonHuman).also { humanIllustrationPrototypesCache = it }
    }

    /**
     * Gate 1 5-Anchor Non-Human Prototypes:
     * Returns `(RealHumanAnchorVec, [2D Anime, 3D Pixar/CGI, 3D Game Render, Statue, Pencil Sketch])`.
     */
    suspend fun getRealVsFiveNonHumanAnchors(): Pair<FloatArray, List<FloatArray>>? {
        fiveAnchorHumanPrototypesCache?.let { return it }
        if (!ensureTextEncoder()) return null
        val human = encodeText(RealHumanFaceValidator.HUMAN_PHOTO_PROMPT)
        val nonHumans = RealHumanFaceValidator.NON_HUMAN_ANCHOR_PROMPTS
            .map { encodeText(it) }
            .filter { it.isNotEmpty() }
        if (human.isEmpty() || nonHumans.isEmpty()) return null
        return (human to nonHumans).also { fiveAnchorHumanPrototypesCache = it }
    }

    suspend fun encodeQueryPrompts(prompts: List<String>): List<FloatArray> {
        if (prompts.isEmpty() || !ensureTextEncoder()) return emptyList()
        return prompts.map { encodeText(it) }.filter { it.isNotEmpty() }
    }

    suspend fun getGenderAttributePrototypes(): Pair<List<FloatArray>, List<FloatArray>>? {
        genderPrototypesCache?.let { return it }
        if (!ensureTextEncoder()) return null
        val maleVecs = FaceGenderClassifier.MALE_PROMPTS
            .map { encodeText(it) }
            .filter { it.isNotEmpty() }
        val femaleVecs = FaceGenderClassifier.FEMALE_PROMPTS
            .map { encodeText(it) }
            .filter { it.isNotEmpty() }
        if (maleVecs.isEmpty() || femaleVecs.isEmpty()) return null
        return (maleVecs to femaleVecs).also { genderPrototypesCache = it }
    }

    val isImageReady: Boolean
        get() = ensureImageEncoder()

    val isTextReady: Boolean
        get() = ensureTextEncoder()

    private fun ensureImageEncoder(): Boolean {
        if (imageInterpreter != null) return true
        if (imageChecked) return false
        synchronized(this) {
            if (imageInterpreter != null) return true
            if (imageChecked) return false
            imageChecked = true
            val buffer = loadModelBuffer(IMAGE_MODEL_CANDIDATES) ?: return false
            val interp = createAcceleratedInterpreter(buffer, preferGpu = true) ?: return false
            try {
                val inShape = interp.getInputTensor(0).shape()
                if (inShape.size == 4) {
                    if (inShape[1] == 3) {
                        imageIsNchw = true
                        imageInputSize = inShape[2].coerceAtLeast(64)
                    } else {
                        imageIsNchw = false
                        imageInputSize = inShape[1].coerceAtLeast(64)
                    }
                }
                val outShape = interp.getOutputTensor(0).shape()
                val outDim = outShape.lastOrNull()?.takeIf { it > 0 } ?: EMBEDDING_DIM
                imageEmbeddingDim = outDim
                imageInterpreter = interp
                Log.i(TAG, "MobileCLIP-S0 image encoder ready (size=$imageInputSize, nchw=$imageIsNchw, dim=$outDim)")
                return true
            } catch (e: Throwable) {
                Log.w(TAG, "Failed inspecting MobileCLIP image tensors: ${e.message}")
                try { interp.close() } catch (_: Throwable) {}
                return false
            }
        }
    }

    private fun ensureTextEncoder(): Boolean {
        if (textInterpreter != null && SpmTokenizer.isInitialized) return true
        if (textChecked) return false
        synchronized(this) {
            if (textInterpreter != null && SpmTokenizer.isInitialized) return true
            if (textChecked) return false
            textChecked = true
            if (!SpmTokenizer.init(appContext)) {
                Log.w(TAG, "Failed initializing SentencePiece vocabulary for MobileCLIP text encoder")
                return false
            }
            val buffer = loadModelBuffer(TEXT_MODEL_CANDIDATES) ?: return false
            val interp = createCpuXnnpackInterpreter(buffer) ?: return false
            try {
                val inCount = interp.inputTensorCount
                for (i in 0 until inCount) {
                    val shape = interp.getInputTensor(i).shape()
                    if (shape.size == 2) textIdsInputIdx = i else if (shape.size == 1) textEosInputIdx = i
                }
                val outShape = interp.getOutputTensor(0).shape()
                textEmbeddingDim = outShape.lastOrNull()?.takeIf { it > 0 } ?: EMBEDDING_DIM
                textInterpreter = interp
                Log.i(TAG, "MobileCLIP-S0 text encoder ready (idsIdx=$textIdsInputIdx, eosIdx=$textEosInputIdx, dim=$textEmbeddingDim)")
                return true
            } catch (e: Throwable) {
                Log.w(TAG, "Failed inspecting MobileCLIP text tensors: ${e.message}")
                try { interp.close() } catch (_: Throwable) {}
                return false
            }
        }
    }

    suspend fun encodeImage(bitmap: Bitmap): FloatArray = withContext(Dispatchers.Default) {
        if (bitmap.isRecycled) return@withContext FloatArray(0)
        if (!ensureImageEncoder()) return@withContext FloatArray(0)
        imageMutex.withLock {
            if (bitmap.isRecycled) return@withLock FloatArray(0)
            val interp = imageInterpreter ?: return@withLock FloatArray(0)
            val cropped = centerCropAndScale(bitmap, imageInputSize)
            try {
                if (cropped.isRecycled) return@withLock FloatArray(0)
                val pixelCount = imageInputSize * imageInputSize
                val pixels = pooledImagePixels?.takeIf { it.size == pixelCount }
                    ?: IntArray(pixelCount).also { pooledImagePixels = it }
                cropped.getPixels(pixels, 0, imageInputSize, 0, 0, imageInputSize, imageInputSize)
                val neededBytes = 4 * 3 * pixelCount
                val inputBuf = pooledImageInputBuffer?.takeIf { it.capacity() == neededBytes }?.apply { clear() }
                    ?: ByteBuffer.allocateDirect(neededBytes).order(ByteOrder.nativeOrder()).also {
                        pooledImageInputBuffer = it
                    }
                if (imageIsNchw) {
                    for (px in pixels) inputBuf.putFloat(((px shr 16) and 0xFF) / 255f)
                    for (px in pixels) inputBuf.putFloat(((px shr 8) and 0xFF) / 255f)
                    for (px in pixels) inputBuf.putFloat((px and 0xFF) / 255f)
                } else {
                    for (px in pixels) {
                        inputBuf.putFloat(((px shr 16) and 0xFF) / 255f)
                        inputBuf.putFloat(((px shr 8) and 0xFF) / 255f)
                        inputBuf.putFloat((px and 0xFF) / 255f)
                    }
                }
                inputBuf.rewind()
                val out = Array(1) { FloatArray(imageEmbeddingDim) }
                interp.run(inputBuf, out)
                l2Normalize(out[0])
            } catch (e: Throwable) {
                Log.w(TAG, "MobileCLIP image inference failed: ${e.message}")
                FloatArray(0)
            } finally {
                if (cropped !== bitmap && !cropped.isRecycled) cropped.recycle()
            }
        }
    }

    suspend fun encodeText(query: String): FloatArray = withContext(Dispatchers.Default) {
        val clean = query.trim()
        if (clean.isEmpty()) return@withContext FloatArray(0)
        textEmbeddingCache[clean.lowercase()]?.let { return@withContext it }
        if (!ensureTextEncoder()) return@withContext FloatArray(0)

        textMutex.withLock {
            textEmbeddingCache[clean.lowercase()]?.let { return@withLock it }
            val interp = textInterpreter ?: return@withLock FloatArray(0)
            try {
                val tokens = SpmTokenizer.encode(clean)
                val eosPos = tokens.indexOf(SpmTokenizer.eosId).coerceIn(0, SpmTokenizer.CONTEXT_LENGTH - 1)
                val neededTokenBytes = SpmTokenizer.CONTEXT_LENGTH * 4
                val tokenBuf = pooledTextTokenBuffer?.takeIf { it.capacity() == neededTokenBytes }?.apply { clear() }
                    ?: ByteBuffer.allocateDirect(neededTokenBytes).order(ByteOrder.nativeOrder()).also {
                        pooledTextTokenBuffer = it
                    }
                for (i in 0 until SpmTokenizer.CONTEXT_LENGTH) tokenBuf.putInt(tokens[i])
                tokenBuf.rewind()

                val eosBuf = pooledTextEosBuffer?.apply { clear() }
                    ?: ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder()).also {
                        pooledTextEosBuffer = it
                    }
                eosBuf.putInt(eosPos)
                eosBuf.rewind()
                val inputs = arrayOfNulls<Any>(2)
                inputs[textIdsInputIdx] = tokenBuf
                inputs[textEosInputIdx] = eosBuf
                val out = Array(1) { FloatArray(textEmbeddingDim) }
                interp.runForMultipleInputsOutputs(inputs, mutableMapOf<Int, Any>(0 to out))
                val normalized = l2Normalize(out[0])
                textEmbeddingCache[clean.lowercase()] = normalized
                normalized
            } catch (e: Throwable) {
                Log.w(TAG, "MobileCLIP text inference failed: ${e.message}")
                FloatArray(0)
            }
        }
    }

    suspend fun getContrastivePromptEmbeddings(): Map<String, FloatArray> {
        promptEmbeddingsCache?.let { return it }
        if (!ensureTextEncoder()) return emptyMap()
        val computed = LinkedHashMap<String, FloatArray>(CONTRASTIVE_SCENE_PROMPTS.size)
        for (def in CONTRASTIVE_SCENE_PROMPTS) {
            val vec = encodeText(def.prompt)
            if (vec.isNotEmpty()) {
                computed[def.label] = vec
            }
        }
        if (computed.isNotEmpty()) {
            promptEmbeddingsCache = computed
        }
        return computed
    }

    suspend fun classifySceneBitmap(bitmap: Bitmap): SemanticSceneClassification? {
        val imageVec = encodeImageMultiCrop(bitmap)
        if (imageVec.isEmpty()) return null
        val promptVecs = getContrastivePromptEmbeddings()
        if (promptVecs.isEmpty()) return null
        return classifyEmbedding(imageVec, promptVecs)
    }

    /**
     * Multi-Crop Visual Concept & Icon Pooling:
     * Combines Full Image (`0.60`), Central Logo/Subject Crop (`0.25`), and
     * Top/Bottom UI Header Crop (`0.15`) into a single L2-normalized 512-D embedding.
     */
    suspend fun encodeImageMultiCrop(bitmap: Bitmap): FloatArray = withContext(Dispatchers.Default) {
        val fullVec = encodeImage(bitmap)
        if (fullVec.isEmpty() || bitmap.isRecycled || bitmap.width < 64 || bitmap.height < 64) {
            return@withContext fullVec
        }

        val w = bitmap.width
        val h = bitmap.height

        val centerBitmap = try {
            val cropW = (w * 0.56f).roundToInt().coerceIn(32, w)
            val cropH = (h * 0.56f).roundToInt().coerceIn(32, h)
            val xOff = ((w - cropW) / 2).coerceIn(0, w - cropW)
            val yOff = ((h - cropH) / 2).coerceIn(0, h - cropH)
            Bitmap.createBitmap(bitmap, xOff, yOff, cropW, cropH)
        } catch (_: Throwable) {
            null
        }
        val headerBitmap = try {
            val stripH = (h * 0.28f).roundToInt().coerceIn(24, h)
            Bitmap.createBitmap(bitmap, 0, 0, w, stripH)
        } catch (_: Throwable) {
            null
        }

        val centerVec = if (centerBitmap != null) {
            try { encodeImage(centerBitmap) } finally {
                if (centerBitmap !== bitmap && !centerBitmap.isRecycled) centerBitmap.recycle()
            }
        } else FloatArray(0)

        val headerVec = if (headerBitmap != null) {
            try { encodeImage(headerBitmap) } finally {
                if (headerBitmap !== bitmap && !headerBitmap.isRecycled) headerBitmap.recycle()
            }
        } else FloatArray(0)

        poolMultiCropEmbeddings(fullVec = fullVec, centerVec = centerVec, headerVec = headerVec)
    }

    suspend fun classifySceneEmbedding(imageEmbedding: FloatArray): SemanticSceneClassification? {
        if (imageEmbedding.size != EMBEDDING_DIM) return null
        val promptVecs = getContrastivePromptEmbeddings()
        if (promptVecs.isEmpty()) return null
        return classifyEmbedding(imageEmbedding, promptVecs)
    }

    fun close() {
        try { imageInterpreter?.close() } catch (_: Throwable) {}
        try { textInterpreter?.close() } catch (_: Throwable) {}
        try { gpuDelegateRef?.close() } catch (_: Throwable) {}
        imageInterpreter = null
        textInterpreter = null
        gpuDelegateRef = null
    }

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

    private fun createAcceleratedInterpreter(buffer: ByteBuffer, preferGpu: Boolean): Interpreter? {
        if (preferGpu) {
            try {
                val gpuClass = Class.forName("org.tensorflow.lite.gpu.GpuDelegate")
                val gpuInstance = gpuClass.getDeclaredConstructor().newInstance()
                val delegate = gpuInstance as? AutoCloseable
                val opts = Interpreter.Options().apply {
                    numThreads = 4
                    addDelegate(gpuInstance as org.tensorflow.lite.Delegate)
                }
                buffer.rewind()
                val interp = Interpreter(buffer, opts)
                gpuDelegateRef = delegate
                return interp
            } catch (_: Throwable) {
            }
        }
        try {
            buffer.rewind()
            val nnOpts = Interpreter.Options().apply {
                numThreads = 4
                setUseNNAPI(true)
            }
            return Interpreter(buffer, nnOpts)
        } catch (_: Throwable) {
        }
        return createCpuXnnpackInterpreter(buffer)
    }

    private fun createCpuXnnpackInterpreter(buffer: ByteBuffer): Interpreter? {
        return try {
            buffer.rewind()
            val cpuOpts = Interpreter.Options().apply {
                numThreads = 4
                setUseXNNPACK(true)
            }
            Interpreter(buffer, cpuOpts)
        } catch (_: Throwable) {
            try {
                buffer.rewind()
                Interpreter(buffer, Interpreter.Options().setNumThreads(4))
            } catch (e: Throwable) {
                Log.w(TAG, "CPU interpreter initialization failed: ${e.message}")
                null
            }
        }
    }

    private fun centerCropAndScale(bitmap: Bitmap, targetSize: Int): Bitmap {
        val w = bitmap.width.coerceAtLeast(1)
        val h = bitmap.height.coerceAtLeast(1)
        val scale = if (w < h) targetSize.toFloat() / w else targetSize.toFloat() / h
        val scaledW = (w * scale).roundToInt().coerceAtLeast(targetSize)
        val scaledH = (h * scale).roundToInt().coerceAtLeast(targetSize)
        val scaled = Bitmap.createScaledBitmap(bitmap, scaledW, scaledH, true)
        val xOff = ((scaledW - targetSize) / 2).coerceAtLeast(0)
        val yOff = ((scaledH - targetSize) / 2).coerceAtLeast(0)
        val cropped = Bitmap.createBitmap(scaled, xOff, yOff, targetSize, targetSize)
        if (scaled !== bitmap && scaled !== cropped && !scaled.isRecycled) {
            scaled.recycle()
        }
        return cropped
    }

    companion object {
        private const val TAG = "SemanticVisionEngine"
        const val EMBEDDING_DIM = 512
        const val IMAGE_INPUT_SIZE = 256
        const val MODEL_VERSION = "MobileCLIP-S0-INT8"
        const val MULTIMODAL_MODEL_VERSION = "MobileCLIP-S0-INT8-mc2"
        const val WEIGHT_FULL_CROP = 0.60f
        const val WEIGHT_CENTER_CROP = 0.25f
        const val WEIGHT_HEADER_CROP = 0.15f
        const val MIN_CLASSIFICATION_SCORE = 0.26f
        const val MIN_CLASSIFICATION_MARGIN = 0.035f
        const val DEFAULT_SEMANTIC_SEARCH_THRESHOLD = 0.24f

        val IMAGE_MODEL_CANDIDATES = listOf(
            "models/mobileclip_s0_image_int8.tflite",
            "models/mobileclip_image.tflite",
            "mobileclip_image.tflite"
        )
        val TEXT_MODEL_CANDIDATES = listOf("models/mobileclip_text.tflite", "mobileclip_text.tflite")

        val CONTRASTIVE_SCENE_PROMPTS = listOf(
            ContrastivePromptDefinition(
                label = "Birthday",
                prompt = "a birthday party celebration with a birthday cake, lit candles, balloons, and gifts",
                relatedSynonyms = listOf("birthday", "birthday cake", "candles", "balloons")
            ),
            ContrastivePromptDefinition(
                label = "Marriage / Wedding",
                prompt = "a traditional wedding ceremony with bride and groom, marriage mandap, floral garlands, and wedding attire",
                relatedSynonyms = listOf("marriage", "wedding", "bride", "groom", "mandap", "varmala")
            ),
            ContrastivePromptDefinition(
                label = "Party / Nightlife",
                prompt = "people celebrating at a party with disco lights, music, drinks, and dancing",
                relatedSynonyms = listOf("party", "nightlife", "club", "disco", "dj")
            ),
            ContrastivePromptDefinition(
                label = "Beach",
                prompt = "a sandy sea beach with ocean waves, coastline, water, and open sky",
                relatedSynonyms = listOf("beach", "sea", "ocean", "waves", "coast", "beach sand")
            ),
            ContrastivePromptDefinition(
                label = "Construction Site",
                prompt = "a building construction site with piles of construction sand, bricks, cement bags, concrete, and scaffolding",
                relatedSynonyms = listOf("construction", "construction sand", "cement", "bricks", "building site")
            ),
            ContrastivePromptDefinition(
                label = "Pots & Ceramics",
                prompt = "earthen clay pots, terracotta vessels, ceramic pottery, and planters",
                relatedSynonyms = listOf("pot", "pots", "clay pot", "terracotta", "ceramic", "pottery")
            ),
            ContrastivePromptDefinition(
                label = "Temple",
                prompt = "a sacred temple building with temple spire, shrine architecture, diyas, and religious worship",
                relatedSynonyms = listOf("temple", "mandir", "shrine", "worship", "deity")
            ),
            ContrastivePromptDefinition(
                label = "Trekking & Mountains",
                prompt = "mountain trekking trail, hikers with backpacks, rocky peaks, and nature landscape",
                relatedSynonyms = listOf("trekking", "trek", "hiking", "mountain", "mountains", "hills")
            ),
            ContrastivePromptDefinition(
                label = "Robots & Mecha",
                prompt = "a futuristic robot, humanoid android, robotic machine, or mechanical sci-fi bot",
                relatedSynonyms = listOf("robot", "robots", "android", "mecha", "cyborg")
            ),
            ContrastivePromptDefinition(
                label = "Pokémon",
                prompt = "a Pokemon character, Pikachu, Poke Ball, or Pokemon anime and game artwork",
                relatedSynonyms = listOf("pokemon", "pokémon", "pikachu", "pokeball")
            ),
            ContrastivePromptDefinition(
                label = "Anime",
                prompt = "Japanese anime character illustration, anime scene, or manga art style",
                relatedSynonyms = listOf("anime", "manga", "otaku", "cartoon illustration")
            )
        )

        /**
         * Pure margin-based top-1 classification:
         * Assigns [SemanticSceneClassification.primaryLabel] ONLY when
         * `bestScore >= minScore` (`0.26f`) AND `(bestScore - secondBestScore) >= minMargin` (`0.035f`).
         */
        fun classifyEmbedding(
            imageEmbedding: FloatArray,
            promptEmbeddings: Map<String, FloatArray>,
            minScore: Float = MIN_CLASSIFICATION_SCORE,
            minMargin: Float = MIN_CLASSIFICATION_MARGIN
        ): SemanticSceneClassification? {
            if (imageEmbedding.isEmpty() || promptEmbeddings.isEmpty()) return null
            val scored = promptEmbeddings.entries
                .filter { it.value.size == imageEmbedding.size }
                .map { (label, vec) -> label to cosineSimilarity(imageEmbedding, vec) }
                .sortedByDescending { it.second }

            val best = scored.firstOrNull() ?: return null
            val second = scored.getOrNull(1)
            val margin = if (second != null) best.second - second.second else best.second
            val acceptedLabel = if (best.second >= minScore && margin >= minMargin) {
                best.first
            } else {
                null
            }
            return SemanticSceneClassification(
                primaryLabel = acceptedLabel,
                bestScore = best.second,
                bestCandidateLabel = best.first,
                secondBestLabel = second?.first,
                secondBestScore = second?.second ?: 0f,
                margin = margin,
                scoredCandidates = scored
            )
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

        /**
         * Pools Full (`0.60`), Center (`0.25`), and Top/Bottom UI Header (`0.15`) crop embeddings
         * and returns an L2-normalized multimodal vector.
         */
        fun poolMultiCropEmbeddings(
            fullVec: FloatArray,
            centerVec: FloatArray = FloatArray(0),
            headerVec: FloatArray = FloatArray(0)
        ): FloatArray {
            if (fullVec.isEmpty()) return FloatArray(0)
            val dim = fullVec.size
            val pooled = FloatArray(dim) { i -> fullVec[i] * WEIGHT_FULL_CROP }
            var totalWeight = WEIGHT_FULL_CROP

            if (centerVec.size == dim) {
                for (i in 0 until dim) pooled[i] += centerVec[i] * WEIGHT_CENTER_CROP
                totalWeight += WEIGHT_CENTER_CROP
            }
            if (headerVec.size == dim) {
                for (i in 0 until dim) pooled[i] += headerVec[i] * WEIGHT_HEADER_CROP
                totalWeight += WEIGHT_HEADER_CROP
            }
            if (totalWeight > 0f && totalWeight < 0.99f) {
                val inv = 1f / totalWeight
                for (i in 0 until dim) pooled[i] *= inv
            }
            return l2Normalize(pooled)
        }
    }
}
