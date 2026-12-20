package com.example.photo.engine.vault

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * Pure GF(256) 2-of-2 Shamir's Secret Sharing & Zero-Trace Co-Custody Vault Engine.
 *
 * Splits a 256-bit secret into Share A (stored locally on phone) and Share B (held on a second
 * device, Windows PC, or printed QR card). Neither Share A nor Share B alone leaks ANY bit of
 * the secret. Both shares are required in memory to reconstruct and unlock Co-Custody Vault mode.
 */
object ShamirSecretSharingEngine {

    private const val SHARE_A_PREFIX = "GLIMPSE-SS2-A:"
    private const val SHARE_B_PREFIX = "GLIMPSE-SS2-B:"
    private const val PRIMITIVE_POLY = 0x11D // AES/QR GF(256) field polynomial x^8 + x^4 + x^3 + x^2 + 1

    private val GF_EXP = IntArray(512)
    private val GF_LOG = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            GF_EXP[i] = x
            GF_LOG[x] = i
            x = x shl 1
            if (x and 0x100 != 0) x = x xor PRIMITIVE_POLY
        }
        for (i in 255 until 512) {
            GF_EXP[i] = GF_EXP[i - 255]
        }
    }

    private fun gfMul(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return GF_EXP[(GF_LOG[a] + GF_LOG[b]) % 255]
    }

    private fun gfInv(a: Int): Int {
        require(a != 0) { "Zero has no multiplicative inverse in GF(256)" }
        return GF_EXP[255 - GF_LOG[a]]
    }

    /**
     * Splits [secret] across x = 1 (Share A) and x = 2 (Share B) over GF(256).
     * Each byte uses an independent linear polynomial f_i(x) = secret[i] XOR (slope_i * x).
     */
    fun split2of2(
        secret: ByteArray,
        random: SecureRandom = SecureRandom()
    ): Pair<String, String> {
        require(secret.isNotEmpty()) { "Secret must not be empty" }
        val shareABytes = ByteArray(secret.size)
        val shareBBytes = ByteArray(secret.size)
        val slopes = ByteArray(secret.size)
        random.nextBytes(slopes)

        for (i in secret.indices) {
            val s0 = secret[i].toInt() and 0xFF
            val a1 = slopes[i].toInt() and 0xFF
            // Evaluate linear polynomial at x = 1 and x = 2
            shareABytes[i] = (s0 xor gfMul(a1, 1)).toByte()
            shareBBytes[i] = (s0 xor gfMul(a1, 2)).toByte()
        }

        val tokenA = SHARE_A_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(shareABytes)
        val tokenB = SHARE_B_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(shareBBytes)
        return tokenA to tokenB
    }

    /**
     * Reconstructs exact original secret via Lagrange interpolation at x = 0 from Share A (x=1)
     * and Share B (x=2):
     * L_1(0) = 2 / (2 XOR 1), L_2(0) = 1 / (1 XOR 2) over GF(256).
     */
    fun combine2of2(shareAToken: String, shareBToken: String): ByteArray? {
        val cleanA = shareAToken.trim()
        val cleanB = shareBToken.trim()
        if (!cleanA.startsWith(SHARE_A_PREFIX) || !cleanB.startsWith(SHARE_B_PREFIX)) {
            return null
        }
        val bytesA = runCatching {
            Base64.getUrlDecoder().decode(cleanA.removePrefix(SHARE_A_PREFIX))
        }.getOrNull() ?: return null
        val bytesB = runCatching {
            Base64.getUrlDecoder().decode(cleanB.removePrefix(SHARE_B_PREFIX))
        }.getOrNull() ?: return null

        if (bytesA.isEmpty() || bytesA.size != bytesB.size) return null

        // Precompute Lagrange basis coefficients at x = 0 for points x1 = 1, x2 = 2
        val denom = 1 xor 2 // = 3
        val invDenom = gfInv(denom)
        val l1 = gfMul(2, invDenom) // (0 - 2) / (1 - 2) = 2 / 3
        val l2 = gfMul(1, invDenom) // (0 - 1) / (2 - 1) = 1 / 3

        val recovered = ByteArray(bytesA.size)
        for (i in recovered.indices) {
            val y1 = bytesA[i].toInt() and 0xFF
            val y2 = bytesB[i].toInt() and 0xFF
            recovered[i] = (gfMul(y1, l1) xor gfMul(y2, l2)).toByte()
        }
        return recovered
    }

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}

/**
 * Legacy Split-Key Co-Custody state cleanup holder.
 * Co-Custody has been replaced by Multi-Mode Vault Lock; any leftover flags are cleared cleanly
 * so hidden folders remain accessible without getting locked out.
 */
class CoCustodyVaultManager private constructor(private val prefs: SharedPreferences) {

    constructor(context: Context) : this(
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    )

    private val _isCoCustodyEnabled = MutableStateFlow(false)
    val isCoCustodyEnabled: StateFlow<Boolean> = _isCoCustodyEnabled.asStateFlow()

    private val _isCoCustodyUnlocked = MutableStateFlow(true)
    val isCoCustodyUnlocked: StateFlow<Boolean> = _isCoCustodyUnlocked.asStateFlow()

    init {
        clearLegacyFlags()
    }

    fun clearLegacyFlags() {
        if (prefs.contains(KEY_ENABLED) || prefs.contains(KEY_SHARE_A) || prefs.contains(KEY_VERIFIER_HASH)) {
            prefs.edit()
                .remove(KEY_ENABLED)
                .remove(KEY_SHARE_A)
                .remove(KEY_VERIFIER_HASH)
                .apply()
        }
        _isCoCustodyEnabled.value = false
        _isCoCustodyUnlocked.value = true
    }

    companion object {
        private const val PREFS_NAME = "glimpse_cocustody_vault_prefs"
        private const val KEY_ENABLED = "co_custody_enabled"
        private const val KEY_SHARE_A = "co_custody_share_a"
        private const val KEY_VERIFIER_HASH = "co_custody_verifier_hash"

        @Volatile
        private var instance: CoCustodyVaultManager? = null

        fun getInstance(context: Context): CoCustodyVaultManager =
            instance ?: synchronized(this) {
                instance ?: CoCustodyVaultManager(context.applicationContext).also { instance = it }
            }

        fun clearLegacySplitKeyState(context: Context) {
            getInstance(context).clearLegacyFlags()
        }
    }
}
