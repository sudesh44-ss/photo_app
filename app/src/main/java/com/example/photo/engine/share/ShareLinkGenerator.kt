package com.example.photo.engine.share

import android.net.Uri
import android.util.Base64
import java.security.SecureRandom

data class EphemeralShareLink(
    val sessionId: String,
    val secretToken: String,
    val expiresAtEpochSec: Long,
    val url: String
)

sealed class ShareLinkParseResult {
    data class Valid(
        val sessionId: String,
        val secretToken: String,
        val expiresAtEpochSec: Long,
        val remainingSeconds: Long
    ) : ShareLinkParseResult()

    data class Expired(val sessionId: String) : ShareLinkParseResult()
    data class Invalid(val reason: String) : ShareLinkParseResult()
}

/**
 * Single centralized generator & parser for unique, ephemeral, recipient-only
 * HTTPS App Links hosted on `https://glimpse.sudeshcreation.shop/s/`.
 *
 * The `#k=<secretToken>` stays strictly in the URL fragment so it is never sent to web server logs.
 */
object ShareLinkGenerator {

    const val APP_LINK_SCHEME = "https"
    const val APP_LINK_HOST = "glimpse.sudeshcreation.shop"
    const val APP_LINK_PATH_PREFIX = "/s/"
    const val DEFAULT_TTL_SECONDS = 300L

    private val secureRandom = SecureRandom()

    fun createEphemeralLink(ttlSeconds: Long = DEFAULT_TTL_SECONDS): EphemeralShareLink {
        val safeTtl = ttlSeconds.coerceAtLeast(30L)
        val sessionId = randomBase64Url(16)   // 128-bit unique session ID
        val secretToken = randomBase64Url(32) // 256-bit fragment secret token
        val expiresAtEpochSec = (System.currentTimeMillis() / 1000L) + safeTtl
        val url = "$APP_LINK_SCHEME://$APP_LINK_HOST$APP_LINK_PATH_PREFIX$sessionId?exp=$expiresAtEpochSec#k=$secretToken"
        return EphemeralShareLink(
            sessionId = sessionId,
            secretToken = secretToken,
            expiresAtEpochSec = expiresAtEpochSec,
            url = url
        )
    }

    fun parseIncomingAppLink(uri: Uri): ShareLinkParseResult {
        val isHttpsAppLink = uri.scheme.equals(APP_LINK_SCHEME, ignoreCase = true) &&
            uri.host.equals(APP_LINK_HOST, ignoreCase = true) &&
            (uri.path?.startsWith(APP_LINK_PATH_PREFIX) == true)
        if (!isHttpsAppLink) {
            return ShareLinkParseResult.Invalid("Unsupported link host or path.")
        }

        val sessionId = uri.path
            ?.removePrefix(APP_LINK_PATH_PREFIX)
            ?.trim('/')
            ?.takeIf { it.isNotBlank() }
            ?: return ShareLinkParseResult.Invalid("Missing session ID.")

        val expSec = uri.getQueryParameter("exp")?.toLongOrNull()
            ?: return ShareLinkParseResult.Invalid("Missing expiry timestamp.")

        val fragment = uri.fragment.orEmpty()
        val secretToken = extractFragmentParam(fragment, "k")
            ?: return ShareLinkParseResult.Invalid("Missing secret key fragment (#k=).")

        val nowSec = System.currentTimeMillis() / 1000L
        val remaining = expSec - nowSec
        if (remaining <= 0L) {
            return ShareLinkParseResult.Expired(sessionId)
        }

        return ShareLinkParseResult.Valid(
            sessionId = sessionId,
            secretToken = secretToken,
            expiresAtEpochSec = expSec,
            remainingSeconds = remaining
        )
    }

    private fun extractFragmentParam(fragment: String, key: String): String? {
        if (fragment.isBlank()) return null
        return fragment.split('&')
            .firstOrNull { it.startsWith("$key=") }
            ?.substringAfter('=')
            ?.trim()
            ?.takeIf { it.isNotBlank() }
    }

    private fun randomBase64Url(byteCount: Int): String {
        val bytes = ByteArray(byteCount)
        secureRandom.nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }
}
