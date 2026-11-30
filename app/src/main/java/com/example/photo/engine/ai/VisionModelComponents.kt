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

private const val TAG = "VisionModel"

/**
 * Adapter interface decoupling vision model inference from engine classification logic.
 */
interface VisionModelAdapter {
    val modelName: String
    val embeddingDimension: Int
    val isReady: Boolean

    fun initialize(): Boolean
    fun extractEmbedding(bitmap: Bitmap): FloatArray
    fun calculateSimilarity(emb1: FloatArray, emb2: FloatArray): Float
    fun close()
}

/**
 * LiteRT Vision Model Adapter.
 *
 * Implements lightweight on-device neural vision embeddings using Google LiteRT / TensorFlow Lite.
 * Bundled model: MobileNetV3-Small Image Embedder (4.1 MB, Apache 2.0).
 * Input tensor: 1x224x224x3 Float32 [0.0, 1.0].
 * Output tensor: 1x1024 Float32 L2-normalized embedding vector.
 */
open class LiteRtVisionModelAdapter(
    private val context: Context,
    private val preferredModelPath: String = "models/mobilenet_v3_small.tflite"
) : VisionModelAdapter {

    override val modelName: String = "MobileNetV3-Small-LiteRT"
    override var embeddingDimension: Int = 1024
        protected set
    override var isReady: Boolean = false
        protected set

    private var interpreter: Interpreter? = null
    private val inputSize = 224

    override fun initialize(): Boolean {
        if (isReady && interpreter != null) return true

        val candidatePaths = listOf(
            preferredModelPath,
            "models/mobilenet_v3_small.tflite",
            "models/mobileclip_s0.tflite"
        ).distinct()

        var modelBuffer: ByteBuffer? = null
        var loadedPath: String? = null

        for (path in candidatePaths) {
            // Method 1: Try memory-mapping via AssetFileDescriptor (fastest, zero-copy)
            try {
                val assetFd = context.assets.openFd(path)
                val inputStream = FileInputStream(assetFd.fileDescriptor)
                val fileChannel = inputStream.channel
                modelBuffer = fileChannel.map(
                    FileChannel.MapMode.READ_ONLY,
                    assetFd.startOffset,
                    assetFd.declaredLength
                )
                loadedPath = path
                Log.i(TAG, "Successfully memory-mapped model asset: $path (${assetFd.declaredLength} bytes)")
                break
            } catch (e: Exception) {
                Log.d(TAG, "AssetFileDescriptor mapping unavailable for $path (compressed or testing): ${e.message}")
            }

            // Method 2: Stream reading into direct ByteBuffer (handles compressed APK assets)
            try {
                val bytes = context.assets.open(path).use { it.readBytes() }
                val directBuf = ByteBuffer.allocateDirect(bytes.size).apply {
                    order(ByteOrder.nativeOrder())
                    put(bytes)
                    rewind()
                }
                modelBuffer = directBuf
                loadedPath = path
                Log.i(TAG, "Successfully loaded model asset via stream: $path (${bytes.size} bytes)")
                break
            } catch (e: Exception) {
                Log.d(TAG, "Stream loading unavailable for $path: ${e.message}")
            }
        }

        if (modelBuffer == null) {
            Log.e(TAG, "Failed to initialize vision model: No valid neural network model found in assets. Tried: $candidatePaths")
            isReady = false
            return false
        }

        try {
            val options = Interpreter.Options().apply {
                setNumThreads(2) // 2 CPU threads for optimal thermal stability and latency on arm64-v8a
            }
            val interp = Interpreter(modelBuffer, options)
            interpreter = interp

            // Dynamically inspect output tensor shape
            try {
                val outputTensor = interp.getOutputTensor(0)
                val shape = outputTensor.shape()
                if (shape.size >= 2 && shape[1] > 0) {
                    embeddingDimension = shape[1]
                }
            } catch (e: Exception) {
                Log.w(TAG, "Could not dynamically read output tensor shape, using default $embeddingDimension", e)
            }

            isReady = true
            Log.i(TAG, "Vision model initialized successfully from $loadedPath. Output dimension: $embeddingDimension")
            return true
        } catch (e: Throwable) {
            Log.e(TAG, "Failed creating LiteRT Interpreter: ${e.message}", e)
            isReady = false
            interpreter = null
            return false
        }
    }

    override fun extractEmbedding(bitmap: Bitmap): FloatArray {
        if (!isReady || interpreter == null) {
            val initialized = initialize()
            if (!initialized || interpreter == null) {
                Log.e(TAG, "Neural visual inference aborted: Interpreter is not ready.")
                return FloatArray(0)
            }
        }

        val interp = interpreter ?: return FloatArray(0)
        return try {
            runInference(interp, bitmap)
        } catch (e: Throwable) {
            Log.e(TAG, "Neural inference execution error", e)
            FloatArray(0)
        }
    }

    override fun calculateSimilarity(emb1: FloatArray, emb2: FloatArray): Float {
        if (emb1.size != emb2.size || emb1.isEmpty()) return 0f
        var dotProduct = 0f
        for (i in emb1.indices) {
            dotProduct += emb1[i] * emb2[i]
        }
        return dotProduct.coerceIn(0f, 1f)
    }

    private fun runInference(interp: Interpreter, bitmap: Bitmap): FloatArray {
        val scaled = if (bitmap.width == inputSize && bitmap.height == inputSize) {
            bitmap
        } else {
            Bitmap.createScaledBitmap(bitmap, inputSize, inputSize, true)
        }

        val inputBuffer = ByteBuffer.allocateDirect(4 * inputSize * inputSize * 3).apply {
            order(ByteOrder.nativeOrder())
        }

        val pixels = IntArray(inputSize * inputSize)
        scaled.getPixels(pixels, 0, inputSize, 0, 0, inputSize, inputSize)

        // Preprocess: RGB normalized to [0.0f, 1.0f] as required by MediaPipe MobileNetV3 ImageEmbedder
        for (pixel in pixels) {
            val r = ((pixel shr 16) and 0xFF) / 255.0f
            val g = ((pixel shr 8) and 0xFF) / 255.0f
            val b = (pixel and 0xFF) / 255.0f
            inputBuffer.putFloat(r)
            inputBuffer.putFloat(g)
            inputBuffer.putFloat(b)
        }

        val outputBuffer = Array(1) { FloatArray(embeddingDimension) }
        val startTime = System.currentTimeMillis()
        interp.run(inputBuffer, outputBuffer)
        val durationMs = System.currentTimeMillis() - startTime

        Log.d(TAG, "Executed genuine neural inference in ${durationMs}ms (embedding dim: $embeddingDimension)")

        if (scaled != bitmap) {
            scaled.recycle()
        }

        return normalizeL2(outputBuffer[0])
    }

    private fun normalizeL2(vector: FloatArray): FloatArray {
        var sumSquares = 0.0
        for (v in vector) {
            sumSquares += (v * v)
        }
        val norm = Math.sqrt(sumSquares).toFloat()
        if (norm > 1e-6f) {
            for (i in vector.indices) {
                vector[i] /= norm
            }
        }
        return vector
    }

    override fun close() {
        try {
            interpreter?.close()
        } catch (_: Exception) {}
        interpreter = null
        isReady = false
    }
}

/**
 * Backward compatibility class for MobileClipModelAdapter.
 * Automatically delegates to LiteRtVisionModelAdapter with MobileCLIP fallback support.
 */
class MobileClipModelAdapter(context: Context) : LiteRtVisionModelAdapter(
    context = context,
    preferredModelPath = "models/mobilenet_v3_small.tflite"
)

enum class ModelReadinessState {
    UNINITIALIZED,
    INITIALIZING,
    READY,
    FAILED
}

/**
 * AI Model Manager managing lifecycle, warmup, inference queuing, and memory release.
 */
class AiModelManager(private val context: Context) {

    val adapter: VisionModelAdapter = LiteRtVisionModelAdapter(context)
    private val mutex = Mutex()

    var readinessState: ModelReadinessState = ModelReadinessState.UNINITIALIZED
        private set

    suspend fun ensureInitialized(): Boolean = withContext(Dispatchers.Default) {
        if (readinessState == ModelReadinessState.READY) return@withContext true

        mutex.withLock {
            if (readinessState == ModelReadinessState.READY) return@withLock true

            readinessState = ModelReadinessState.INITIALIZING
            val success = adapter.initialize()
            readinessState = if (success) {
                warmup()
                ModelReadinessState.READY
            } else {
                ModelReadinessState.FAILED
            }
            return@withLock success
        }
    }

    suspend fun getEmbedding(bitmap: Bitmap): FloatArray? = withContext(Dispatchers.Default) {
        val ready = ensureInitialized()
        if (!ready) {
            Log.e("AiModelManager", "Vision model initialization failed. Skipping neural embedding.")
            return@withContext null
        }
        mutex.withLock {
            val emb = adapter.extractEmbedding(bitmap)
            if (emb.isNotEmpty()) emb else null
        }
    }

    suspend fun generateEmbedding(bitmap: Bitmap): FloatArray? = getEmbedding(bitmap)

    private fun warmup() {
        try {
            val warmupBitmap = Bitmap.createBitmap(224, 224, Bitmap.Config.ARGB_8888)
            val warmupEmbedding = adapter.extractEmbedding(warmupBitmap)
            warmupBitmap.recycle()
            if (warmupEmbedding.isNotEmpty()) {
                Log.i("AiModelManager", "Warmup inference completed successfully (${warmupEmbedding.size} dims).")
            } else {
                Log.w("AiModelManager", "Warmup inference returned empty embedding.")
            }
        } catch (e: Exception) {
            Log.w("AiModelManager", "Warmup inference failed: ${e.message}")
        }
    }

    fun unload() {
        adapter.close()
        readinessState = ModelReadinessState.UNINITIALIZED
    }
}
