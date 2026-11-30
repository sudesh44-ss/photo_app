package com.example.photo.engine.ingestion

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.security.MessageDigest

enum class DuplicateType {
    EXACT,
    NEAR_DUPLICATE,
    SIMILAR
}

data class DuplicateMatch(
    val canonicalId: Long,
    val duplicateId: Long,
    val distance: Int,
    val similarityScore: Float,
    val type: DuplicateType
)

/**
 * Fingerprint engine computing exact cryptographic hashes (SHA-256) and
 * perceptual hashes (dHash / Difference Hash) for near-duplicate identification.
 */
object FingerprintEngine {

    /**
     * Computes SHA-256 cryptographic hash of an image input stream.
     */
    fun computeSha256(inputStream: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(8192)
        var bytesRead: Int
        while (inputStream.read(buffer).also { bytesRead = it } != -1) {
            digest.update(buffer, 0, bytesRead)
        }
        val hashBytes = digest.digest()
        return hashBytes.joinToString("") { "%02x".format(it) }
    }

    /**
     * Computes a 64-bit Difference Hash (dHash) from a bitmap.
     * Steps:
     * 1. Scale image down to 9x8 grayscale pixels.
     * 2. Compare adjacent horizontal pixels (pixel[x] > pixel[x+1]).
     * 3. Construct 64-bit boolean bitstring and convert to 16-character hex string.
     */
    fun computeDHash(bitmap: Bitmap): String {
        val scaled = Bitmap.createScaledBitmap(bitmap, 9, 8, true)
        val bitset = StringBuilder(64)

        for (y in 0 until 8) {
            for (x in 0 until 8) {
                val left = Color.red(scaled.getPixel(x, y))
                val right = Color.red(scaled.getPixel(x + 1, y))
                bitset.append(if (left > right) '1' else '0')
            }
        }

        if (scaled != bitmap) {
            scaled.recycle()
        }

        // Convert 64-bit binary string to 16-character hexadecimal string
        val hex = StringBuilder(16)
        for (i in 0 until 64 step 4) {
            val nibble = bitset.substring(i, i + 4).toInt(2)
            hex.append(Integer.toHexString(nibble))
        }
        return hex.toString()
    }

    /**
     * Calculates the Hamming distance between two 16-character hex hashes.
     * Represents the number of differing bits (0 to 64).
     */
    fun hammingDistance(hash1: String?, hash2: String?): Int {
        if (hash1 == null || hash2 == null || hash1.length != 16 || hash2.length != 16) return 64

        var distance = 0
        for (i in hash1.indices) {
            val v1 = Character.digit(hash1[i], 16)
            val v2 = Character.digit(hash2[i], 16)
            if (v1 != -1 && v2 != -1) {
                distance += Integer.bitCount(v1 xor v2)
            } else {
                distance += 4
            }
        }
        return distance
    }

    /**
     * Compares two perceptual hashes and classifies duplicate status.
     */
    fun evaluateSimilarity(hash1: String?, hash2: String?): DuplicateMatch? {
        val dist = hammingDistance(hash1, hash2)
        val similarityScore = (64 - dist) / 64f

        return when {
            dist == 0 -> DuplicateMatch(0L, 0L, dist, 1.0f, DuplicateType.EXACT)
            dist <= 4 -> DuplicateMatch(0L, 0L, dist, similarityScore, DuplicateType.NEAR_DUPLICATE)
            dist <= 10 -> DuplicateMatch(0L, 0L, dist, similarityScore, DuplicateType.SIMILAR)
            else -> null
        }
    }
}
