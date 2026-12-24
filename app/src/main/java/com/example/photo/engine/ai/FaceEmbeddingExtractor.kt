package com.example.photo.engine.ai

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Delegate
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.Tensor
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import kotlin.math.roundToInt

data class FaceModelDiagnosticStatus(
    val loaded: Boolean,
    val modelPath: String,
    val inputShape: String,
    val inputDataType: String,
    val isChannelsFirstNchw: Boolean,
    val outputDim: Int,
    val syntheticCosine: Float,
    val collapseWarning: Boolean
)

/**
 * Hardware-Accelerated Singleton LiteRT / TFLite Face Embedding Extractor (`112x112` -> `512D`).
 *
 * - Loads quantized / float ArcFace (`arcface_512.tflite`) or MobileFaceNet once as a singleton
 *   using GPU / NNAPI / XNNPACK (4 threads) delegates.
 * - Supports both NHWC `[1, H, W, 3]` and NCHW `[1, 3, H, W]` layouts without channel swap.
 * - Reuses pre-allocated direct input `ByteBuffer` to guarantee zero per-face GC churn.
 * - Normalizes `112x112` RGB pixels into `[-1f, 1f]` (`(c - 127.5f) / 128.0f`) and L2-normalizes output.
 */
class FaceEmbeddingExtractor private constructor(context: Context) {

    private val appContext = context.applicationContext ?: context
    private val inferenceMutex = Mutex()

    init {
        AiResourceLifecycleCoordinator.registerIdleReleaser("FaceEmbeddingExtractor") {
            releaseIfIdle()
        }
    }

    @Volatile
    private var interpreter: Interpreter? = null

    @Volatile
    private var loadedModelPath: String = "none"

    @Volatile
    private var modelChecked = false

    @Volatile
    private var gpuDelegateRef: AutoCloseable? = null

    // Pre-allocated pooled input buffers for 112x112 RGB faces (reused across all inferences)
    private var pooledFloatInputBuffer: ByteBuffer? = null
    private var pooledByteInputBuffer: ByteBuffer? = null
    private var pooledPixelArray: IntArray? = null

    val isReady: Boolean
        get() = getOrLoadInterpreter() != null

    val embeddingDimension: Int
        get() = synchronized(this) {
            val interp = getOrLoadInterpreter() ?: return DEFAULT_EMBEDDING_DIM
            runCatching { interp.getOutputTensor(0).shape().lastOrNull()?.takeIf { it > 0 } }
                .getOrNull() ?: DEFAULT_EMBEDDING_DIM
        }

    fun getOrLoadInterpreter(): Interpreter? {
        if (interpreter != null) return interpreter
        if (modelChecked) return null
        synchronized(this) {
            if (interpreter != null) return interpreter
            if (modelChecked) return null
            modelChecked = true

            val loadedPair = loadModelBuffer(MODEL_CANDIDATES) ?: return null
            val buffer = loadedPair.second
            val loaded = try {
                val gpuClass = Class.forName("org.tensorflow.lite.gpu.GpuDelegate")
                val gpuInstance = gpuClass.getDeclaredConstructor().newInstance()
                val opts = Interpreter.Options().apply {
                    setNumThreads(4)
                    addDelegate(gpuInstance as Delegate)
                }
                buffer.rewind()
                Interpreter(buffer, opts).also { gpuDelegateRef = gpuInstance as? AutoCloseable }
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
                            Log.w(TAG, "Failed loading face recognition model: ${e.message}")
                            null
                        }
                    }
                }
            }
            if (loaded != null) {
                loadedModelPath = loadedPair.first
            }
            interpreter = loaded
            return loaded
        }
    }

    /**
     * Safely releases the LiteRT Interpreter, GPU delegate, and pooled input buffers ONLY if no
     * inference is currently running. Closes Interpreter before its associated GPU delegate.
     * Resets [modelChecked] so the engine lazily recreates on the next AI request.
     */
    fun releaseIfIdle(): Boolean {
        if (!inferenceMutex.tryLock()) return false
        return try {
            synchronized(this) {
                val hadResources = interpreter != null || gpuDelegateRef != null ||
                    pooledFloatInputBuffer != null || pooledByteInputBuffer != null
                if (!hadResources) return false
                val interp = interpreter
                val delegate = gpuDelegateRef
                interpreter = null
                gpuDelegateRef = null
                pooledFloatInputBuffer = null
                pooledByteInputBuffer = null
                pooledPixelArray = null
                loadedModelPath = "none"
                modelChecked = false
                runCatching { interp?.close() }
                runCatching { delegate?.close() }
                true
            }
        } finally {
            inferenceMutex.unlock()
        }
    }

    suspend fun extractEmbedding(alignedBitmap: Bitmap): FloatArray = inferenceMutex.withLock {
        if (alignedBitmap.isRecycled) return@withLock FloatArray(0)
        val model = getOrLoadInterpreter() ?: return@withLock FloatArray(0)
        val inputTensor = model.getInputTensor(0)
        val inShape = inputTensor.shape()
        val layout = resolveInputLayout(inShape)
        val inputSize = layout.inputSize
        val scaled = if (alignedBitmap.width == inputSize && alignedBitmap.height == inputSize) {
            alignedBitmap
        } else {
            Bitmap.createScaledBitmap(alignedBitmap, inputSize, inputSize, true)
        }
        try {
            val pxCount = inputSize * inputSize
            val pixels = ensurePixelArray(pxCount)
            scaled.getPixels(pixels, 0, inputSize, 0, 0, inputSize, inputSize)
            runInferenceLocked(model, inputTensor, pixels, inputSize, layout.isChannelsFirstNchw)
        } catch (e: Throwable) {
            Log.w(TAG, "Face embedding inference failed: ${e.message}")
            FloatArray(0)
        } finally {
            if (scaled !== alignedBitmap && !scaled.isRecycled) {
                scaled.recycle()
            }
        }
    }

    suspend fun getInputLayoutSafe(): FaceModelInputLayout? = inferenceMutex.withLock {
        val model = getOrLoadInterpreter() ?: return@withLock null
        runCatching { resolveInputLayout(model.getInputTensor(0).shape()) }.getOrNull()
    }

    /**
     * Releases pooled scratch buffers on memory pressure (`onTrimMemory` / `onLowMemory`).
     * Uses `tryLock()` so it never blocks active inference or touches in-flight buffers.
     */
    fun releaseTempBuffers() {
        if (!inferenceMutex.tryLock()) return
        try {
            pooledFloatInputBuffer = null
            pooledByteInputBuffer = null
            pooledPixelArray = null
        } finally {
            inferenceMutex.unlock()
        }
    }

    suspend fun extractEmbeddingFromPixels(pixels: IntArray, inputSize: Int = MODEL_INPUT_SIZE): FloatArray =
        inferenceMutex.withLock {
            val model = getOrLoadInterpreter() ?: return@withLock FloatArray(0)
            val inputTensor = model.getInputTensor(0)
            val layout = resolveInputLayout(inputTensor.shape())
            val resolvedSize = layout.inputSize
            if (pixels.size < resolvedSize * resolvedSize) return@withLock FloatArray(0)
            runInferenceLocked(model, inputTensor, pixels, resolvedSize, layout.isChannelsFirstNchw)
        }

    suspend fun inspectModelDiagnostics(): FaceModelDiagnosticStatus = inferenceMutex.withLock {
        val model = getOrLoadInterpreter()
            ?: return@withLock FaceModelDiagnosticStatus(
                loaded = false,
                modelPath = "not_loaded",
                inputShape = "N/A",
                inputDataType = "N/A",
                isChannelsFirstNchw = false,
                outputDim = 0,
                syntheticCosine = 0f,
                collapseWarning = true
            )
        val inTensor = model.getInputTensor(0)
        val outTensor = model.getOutputTensor(0)
        val inShape = inTensor.shape()
        val layout = resolveInputLayout(inShape)
        val dim = outTensor.shape().lastOrNull()?.takeIf { it > 0 } ?: DEFAULT_EMBEDDING_DIM

        // Run a fast deterministic 2-pattern sanity check to detect NaN or collapsed constant outputs
        val n = layout.inputSize * layout.inputSize
        val patternA = IntArray(n) { i ->
            val v = ((i * 7) and 0xFF)
            (0xFF shl 24) or (v shl 16) or ((255 - v) shl 8) or ((i / layout.inputSize) and 0xFF)
        }
        val patternB = IntArray(n) { i ->
            val x = i % layout.inputSize
            val y = i / layout.inputSize
            val r = ((x * 5 + y * 3) and 0xFF)
            val g = ((x * 2) and 0xFF)
            val b = ((255 - y * 2) and 0xFF)
            (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        val embA = runInferenceLocked(model, inTensor, patternA, layout.inputSize, layout.isChannelsFirstNchw)
        val embB = runInferenceLocked(model, inTensor, patternB, layout.inputSize, layout.isChannelsFirstNchw)
        val sim = if (embA.isNotEmpty() && embA.size == embB.size) {
            FaceMathUtils.cosineSimilarity(embA, embB)
        } else {
            1f
        }
        val hasBadValues = embA.any { it.isNaN() || it.isInfinite() } || embB.any { it.isNaN() || it.isInfinite() }
        FaceModelDiagnosticStatus(
            loaded = true,
            modelPath = loadedModelPath,
            inputShape = inShape.joinToString(prefix = "[", postfix = "]"),
            inputDataType = inTensor.dataType().name,
            isChannelsFirstNchw = layout.isChannelsFirstNchw,
            outputDim = dim,
            syntheticCosine = sim,
            collapseWarning = hasBadValues || sim > 0.92f
        )
    }

    private fun ensurePixelArray(size: Int): IntArray {
        val existing = pooledPixelArray
        if (existing != null && existing.size == size) return existing
        return IntArray(size).also { pooledPixelArray = it }
    }

    private fun ensureFloatInputBuffer(capacityBytes: Int): ByteBuffer {
        val existing = pooledFloatInputBuffer
        if (existing != null && existing.capacity() == capacityBytes) {
            existing.clear()
            return existing
        }
        return ByteBuffer.allocateDirect(capacityBytes).order(ByteOrder.nativeOrder()).also {
            pooledFloatInputBuffer = it
        }
    }

    private fun ensureByteInputBuffer(capacityBytes: Int): ByteBuffer {
        val existing = pooledByteInputBuffer
        if (existing != null && existing.capacity() == capacityBytes) {
            existing.clear()
            return existing
        }
        return ByteBuffer.allocateDirect(capacityBytes).order(ByteOrder.nativeOrder()).also {
            pooledByteInputBuffer = it
        }
    }

    private fun runInferenceLocked(
        model: Interpreter,
        inputTensor: Tensor,
        pixels: IntArray,
        inputSize: Int,
        isChannelsFirstNchw: Boolean
    ): FloatArray {
        val pixelCount = inputSize * inputSize
        val inputBuf = when (inputTensor.dataType()) {
            DataType.INT8 -> {
                val q = inputTensor.quantizationParams()
                val buf = ensureByteInputBuffer(pixelCount * 3)
                if (isChannelsFirstNchw) {
                    for (channelShift in intArrayOf(16, 8, 0)) {
                        for (i in 0 until pixelCount) {
                            val norm = (((pixels[i] shr channelShift) and 0xFF) - 127.5f) / 128.0f
                            buf.put(((norm / q.scale) + q.zeroPoint).roundToInt().coerceIn(-128, 127).toByte())
                        }
                    }
                } else {
                    for (i in 0 until pixelCount) {
                        val px = pixels[i]
                        buf.put((((((px shr 16) and 0xFF) - 127.5f) / 128.0f) / q.scale + q.zeroPoint).roundToInt().coerceIn(-128, 127).toByte())
                        buf.put((((((px shr 8) and 0xFF) - 127.5f) / 128.0f) / q.scale + q.zeroPoint).roundToInt().coerceIn(-128, 127).toByte())
                        buf.put(((((px and 0xFF) - 127.5f) / 128.0f) / q.scale + q.zeroPoint).roundToInt().coerceIn(-128, 127).toByte())
                    }
                }
                buf.rewind()
                buf
            }
            DataType.UINT8 -> {
                val q = inputTensor.quantizationParams()
                val buf = ensureByteInputBuffer(pixelCount * 3)
                if (isChannelsFirstNchw) {
                    for (channelShift in intArrayOf(16, 8, 0)) {
                        for (i in 0 until pixelCount) {
                            val norm = (((pixels[i] shr channelShift) and 0xFF) - 127.5f) / 128.0f
                            buf.put(((norm / q.scale) + q.zeroPoint).roundToInt().coerceIn(0, 255).toByte())
                        }
                    }
                } else {
                    for (i in 0 until pixelCount) {
                        val px = pixels[i]
                        buf.put((((((px shr 16) and 0xFF) - 127.5f) / 128.0f) / q.scale + q.zeroPoint).roundToInt().coerceIn(0, 255).toByte())
                        buf.put((((((px shr 8) and 0xFF) - 127.5f) / 128.0f) / q.scale + q.zeroPoint).roundToInt().coerceIn(0, 255).toByte())
                        buf.put(((((px and 0xFF) - 127.5f) / 128.0f) / q.scale + q.zeroPoint).roundToInt().coerceIn(0, 255).toByte())
                    }
                }
                buf.rewind()
                buf
            }
            else -> {
                val buf = ensureFloatInputBuffer(4 * pixelCount * 3)
                if (isChannelsFirstNchw) {
                    for (channelShift in intArrayOf(16, 8, 0)) {
                        for (i in 0 until pixelCount) {
                            buf.putFloat((((pixels[i] shr channelShift) and 0xFF) - 127.5f) / 128.0f)
                        }
                    }
                } else {
                    for (i in 0 until pixelCount) {
                        val px = pixels[i]
                        buf.putFloat((((px shr 16) and 0xFF) - 127.5f) / 128.0f)
                        buf.putFloat((((px shr 8) and 0xFF) - 127.5f) / 128.0f)
                        buf.putFloat(((px and 0xFF) - 127.5f) / 128.0f)
                    }
                }
                buf.rewind()
                buf
            }
        }

        val outTensor = model.getOutputTensor(0)
        val dim = outTensor.shape().lastOrNull()?.takeIf { it > 0 } ?: DEFAULT_EMBEDDING_DIM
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
        for (i in rawFloatOut.indices) {
            if (rawFloatOut[i].isNaN() || rawFloatOut[i].isInfinite()) rawFloatOut[i] = 0f
        }
        return FaceMathUtils.l2Normalize(rawFloatOut)
    }

    private fun loadModelBuffer(candidates: List<String>): Pair<String, ByteBuffer>? {
        for (path in candidates) {
            try {
                appContext.assets.openFd(path).use { afd ->
                    FileInputStream(afd.fileDescriptor).use { fis ->
                        val mapped = fis.channel.map(
                            FileChannel.MapMode.READ_ONLY,
                            afd.startOffset,
                            afd.declaredLength
                        )
                        return path to mapped
                    }
                }
            } catch (_: Exception) {}
            try {
                val bytes = appContext.assets.open(path).use { it.readBytes() }
                val direct = ByteBuffer.allocateDirect(bytes.size).apply {
                    order(ByteOrder.nativeOrder())
                    put(bytes)
                    rewind()
                }
                return path to direct
            } catch (_: Exception) {}
        }
        return null
    }

    data class FaceModelInputLayout(
        val inputSize: Int,
        val isChannelsFirstNchw: Boolean
    )

    companion object {
        private const val TAG = "FaceEmbeddingExtractor"
        const val MODEL_INPUT_SIZE = 112
        const val DEFAULT_EMBEDDING_DIM = 512

        val MODEL_CANDIDATES = listOf(
            "models/arcface_512.tflite",
            "models/mobilefacenet_int8.tflite",
            "models/mobilefacenet.tflite",
            "arcface_512.tflite"
        )

        fun resolveInputLayout(shape: IntArray): FaceModelInputLayout {
            if (shape.size == 4 && shape[1] == 3 && shape[2] > 16) {
                return FaceModelInputLayout(inputSize = shape[2], isChannelsFirstNchw = true)
            }
            val size = if (shape.size >= 3 && shape[1] > 16) shape[1] else MODEL_INPUT_SIZE
            return FaceModelInputLayout(inputSize = size, isChannelsFirstNchw = false)
        }

        @Volatile
        private var instance: FaceEmbeddingExtractor? = null

        fun getInstance(context: Context): FaceEmbeddingExtractor =
            instance ?: synchronized(this) {
                instance ?: FaceEmbeddingExtractor(context.applicationContext).also { instance = it }
            }
    }
}
