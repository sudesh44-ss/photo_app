package com.example.photo.engine.share

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URLDecoder
import java.net.URLEncoder

enum class MomentShareMode {
    NEARBY_OFFLINE,
    ONLINE_ANY_DISTANCE
}

enum class MomentShareStatus {
    IDLE,
    WAITING_FOR_SCAN,
    PEER_CONNECTED,
    PREVIEW_READY,
    TRANSFERRING,
    COMPLETED,
    REJECTED,
    EXPIRED,
    ERROR
}

data class MomentShareProgress(
    val status: MomentShareStatus = MomentShareStatus.IDLE,
    val momentTitle: String = "",
    val currentIndex: Int = 0,
    val totalCount: Int = 0,
    val percent: Int = 0,
    val isSender: Boolean = false,
    val errorMessage: String? = null,
    val sessionId: String = "",
    val shareUrl: String = "",
    val secondsRemaining: Int = MomentShareProtocol.DEFAULT_EXPIRY_SECONDS
)

data class MomentShareLink(
    val sessionId: String,
    val token: String,
    val localPayload: MomentShareQrPayload? = null,
    val nearbyEndpointId: String? = null,
    val mode: MomentShareMode = if (localPayload != null || nearbyEndpointId != null) {
        MomentShareMode.NEARBY_OFFLINE
    } else {
        MomentShareMode.ONLINE_ANY_DISTANCE
    }
) {
    val isInternetLink: Boolean get() = mode == MomentShareMode.ONLINE_ANY_DISTANCE
}

data class MomentShareQrPayload(
    val host: String,
    val port: Int,
    val token: String
) {
    fun toUriString(): String {
        val encHost = URLEncoder.encode(host, "UTF-8")
        val encToken = URLEncoder.encode(token, "UTF-8")
        return "${MomentShareProtocol.SCHEME}://${MomentShareProtocol.HOST}?host=$encHost&port=$port&token=$encToken"
    }

    fun baseUrl(): String = "http://$host:$port"
}

data class MomentShareManifest(
    val title: String,
    val totalCount: Int,
    val totalBytes: Long,
    val sampleThumbnailsBase64: List<String> = emptyList(),
    val filenames: List<String> = emptyList()
)

object MomentShareProtocol {
    const val SCHEME = "glimpse"
    const val HOST = "moment-share"
    const val NEARBY_HOST = "nearby"
    const val APP_LINK_SCHEME = "https"
    const val APP_LINK_HOST = "glimpse.sudeshcreation.shop"
    const val APP_LINK_PATH_PREFIX = "/s/"
    const val DEFAULT_EXPIRY_SECONDS = 300
    const val ICE_TIMEOUT_MS = 10_000L
    const val CHUNK_SIZE_BYTES = 64 * 1024

    val FREE_STUN_SERVERS: List<String> = listOf(
        "stun:stun.l.google.com:19302",
        "stun:stun1.l.google.com:19302"
    )

    const val NETWORK_BLOCKED_MESSAGE =
        "Network blocked direct P2P transfer. Connect both phones to the same Wi-Fi/Hotspot and retry."

    fun buildAppLinkUrl(sessionId: String, token: String): String {
        val encSession = URLEncoder.encode(sessionId, "UTF-8")
        val encToken = URLEncoder.encode(token, "UTF-8")
        return "$APP_LINK_SCHEME://$APP_LINK_HOST$APP_LINK_PATH_PREFIX$encSession#k=$encToken"
    }

    fun buildNearbyUri(endpointId: String, token: String): String {
        val encEndpoint = URLEncoder.encode(endpointId, "UTF-8")
        val encToken = URLEncoder.encode(token, "UTF-8")
        return "$SCHEME://$NEARBY_HOST?endpoint=$encEndpoint&t=$encToken"
    }

    fun parseShareLink(raw: String?): MomentShareLink? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null

        // Nearby (Offline) QR URI: glimpse://nearby?endpoint=<id>&t=<token>
        val nearbyPrefix = "$SCHEME://$NEARBY_HOST?"
        if (text.startsWith(nearbyPrefix, ignoreCase = true)) {
            val params = parseQueryMap(text.substring(nearbyPrefix.length))
            val endpoint = params["endpoint"]?.takeIf { it.isNotBlank() }
                ?: params["id"]?.takeIf { it.isNotBlank() }
                ?: return null
            val token = params["t"]?.takeIf { it.length >= 6 }
                ?: params["token"]?.takeIf { it.length >= 6 }
                ?: return null
            return MomentShareLink(
                sessionId = endpoint,
                token = token,
                nearbyEndpointId = endpoint,
                mode = MomentShareMode.NEARBY_OFFLINE
            )
        }

        // Legacy / LAN direct QR URI: glimpse://moment-share?host=...&port=...&token=...
        parseQrUri(text)?.let { local ->
            return MomentShareLink(
                sessionId = "${local.host}:${local.port}",
                token = local.token,
                localPayload = local,
                mode = MomentShareMode.NEARBY_OFFLINE
            )
        }

        // Internet App Link: https://glimpse.sudeshcreation.shop/s/<sessionId>#k=<token> (or legacy ?t=<token>)
        val prefix = "$APP_LINK_SCHEME://$APP_LINK_HOST$APP_LINK_PATH_PREFIX"
        if (text.startsWith(prefix, ignoreCase = true)) {
            val rest = text.substring(prefix.length)
            val hashPart = rest.substringAfter('#', "")
            val hashParams = parseQueryMap(hashPart)
            val beforeHash = rest.substringBefore('#')
            val rawSessionId = beforeHash.substringBefore('?').trim('/')
            val query = beforeHash.substringAfter('?', "")
            val params = parseQueryMap(query)
            val token = hashParams["k"]?.takeIf { it.length >= 6 }
                ?: params["t"]?.takeIf { it.length >= 6 }
                ?: params["token"]?.takeIf { it.length >= 6 }
                ?: hashPart.takeIf { it.length >= 6 && !it.contains('=') }
                ?: return null
            val sessionId = runCatching { URLDecoder.decode(rawSessionId, "UTF-8") }
                .getOrDefault(rawSessionId)
                .takeIf { it.isNotBlank() } ?: return null
            return MomentShareLink(
                sessionId = sessionId,
                token = token,
                localPayload = null,
                mode = MomentShareMode.ONLINE_ANY_DISTANCE
            )
        }

        return null
    }

    fun parseQrUri(raw: String?): MomentShareQrPayload? {
        val text = raw?.trim().orEmpty()
        if (!text.startsWith("$SCHEME://$HOST?", ignoreCase = true)) return null
        val query = text.substringAfter('?', "")
        if (query.isBlank()) return null

        val params = parseQueryMap(query)
        val host = params["host"]?.takeIf { it.isNotBlank() } ?: return null
        val port = params["port"]?.toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
        val token = params["token"]?.takeIf { it.length >= 6 } ?: return null
        return MomentShareQrPayload(host = host, port = port, token = token)
    }

    private fun parseQueryMap(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        val params = LinkedHashMap<String, String>()
        for (part in query.split('&')) {
            val idx = part.indexOf('=')
            if (idx <= 0) continue
            val k = part.substring(0, idx)
            val v = runCatching { URLDecoder.decode(part.substring(idx + 1), "UTF-8") }
                .getOrDefault(part.substring(idx + 1))
            params[k] = v
        }
        return params
    }

    fun isTokenValid(provided: String?, expected: String): Boolean {
        if (expected.isBlank() || provided.isNullOrBlank()) return false
        return provided == expected
    }

    fun computePercent(completed: Int, total: Int): Int {
        if (total <= 0) return 0
        return ((completed.toLong() * 100L) / total.toLong()).toInt().coerceIn(0, 100)
    }

    private val _activeProgress = MutableStateFlow(MomentShareProgress())
    val activeProgress: StateFlow<MomentShareProgress> = _activeProgress.asStateFlow()

    private val _pendingIncomingLink = MutableStateFlow<MomentShareLink?>(null)
    val pendingIncomingLink: StateFlow<MomentShareLink?> = _pendingIncomingLink.asStateFlow()

    fun emitIncomingLink(link: MomentShareLink) {
        _pendingIncomingLink.value = link
    }

    fun consumeIncomingLink(): MomentShareLink? {
        val current = _pendingIncomingLink.value
        _pendingIncomingLink.value = null
        return current
    }

    fun updateProgress(progress: MomentShareProgress) {
        _activeProgress.value = progress
    }

    fun resetProgress() {
        _activeProgress.value = MomentShareProgress()
    }
}
