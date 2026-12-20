package com.example.photo.engine.share

import android.content.Context
import com.example.photo.engine.ai.DatasetSyncWorker
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

enum class SignalingEventType {
    PEER_JOIN,
    MANIFEST,
    DECISION,
    SDP_OFFER,
    SDP_ANSWER,
    ICE_CANDIDATE,
    PROGRESS,
    COMPLETE
}

data class SignalingMessage(
    val event: SignalingEventType,
    val payload: JSONObject
)

/**
 * Ephemeral, zero-cost **Supabase Realtime Broadcast** signaling transport built on OkHttp
 * WebSockets (no Postgres table writes, no cloud media storage).
 *
 * Uses free public Google STUN servers only (`MomentShareProtocol.FREE_STUN_SERVERS`).
 * If direct P2P fails under a strict NAT, surfaces [MomentShareProtocol.NETWORK_BLOCKED_MESSAGE]
 * instead of routing through any paid TURN relay.
 */
class WebRtcMomentTransport(
    private val context: Context,
    private val sessionId: String,
    private val sessionToken: String,
    private val onMessage: (SignalingMessage) -> Unit
) {
    private val httpClient = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .build()

    private val refCounter = AtomicInteger(1)
    private var webSocket: WebSocket? = null

    val topic: String get() = "realtime:moment_share:$sessionId"

    fun isConfigured(): Boolean {
        val (url, key) = readSupabaseCredentials()
        return url.isNotBlank() && key.isNotBlank()
    }

    fun connect(): Boolean {
        val (supabaseUrl, anonKey) = readSupabaseCredentials()
        if (supabaseUrl.isBlank() || anonKey.isBlank()) return false

        disconnect()
        val wsUrl = buildRealtimeWebSocketUrl(supabaseUrl, anonKey)
        val request = Request.Builder().url(wsUrl).build()
        webSocket = httpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(ws: WebSocket, response: Response) {
                ws.send(buildPhoenixJoinEnvelope(topic, refCounter.getAndIncrement()))
            }

            override fun onMessage(ws: WebSocket, text: String) {
                parseBroadcastMessage(text)?.let(onMessage)
            }
        })
        return true
    }

    fun sendEvent(event: SignalingEventType, body: JSONObject = JSONObject()): Boolean {
        val ws = webSocket ?: return false
        val enriched = JSONObject(body.toString()).put("token", sessionToken)
        val frame = buildBroadcastEnvelope(
            topic = topic,
            eventName = event.name,
            payload = enriched,
            ref = refCounter.getAndIncrement()
        )
        return ws.send(frame)
    }

    fun disconnect() {
        val ws = webSocket
        webSocket = null
        if (ws != null) {
            runCatching {
                ws.send(
                    JSONObject()
                        .put("topic", topic)
                        .put("event", "phx_leave")
                        .put("payload", JSONObject())
                        .put("ref", refCounter.getAndIncrement().toString())
                        .toString()
                )
            }
            runCatching { ws.close(1000, "session_closed") }
        }
    }

    private fun readSupabaseCredentials(): Pair<String, String> {
        val prefs = context.getSharedPreferences(DatasetSyncWorker.SYNC_PREFS_NAME, Context.MODE_PRIVATE)
        val url = prefs.getString(DatasetSyncWorker.KEY_SUPABASE_URL, "").orEmpty().trim()
        val key = prefs.getString(DatasetSyncWorker.KEY_SUPABASE_ANON_KEY, "").orEmpty().trim()
        return url to key
    }

    companion object {
        fun buildRealtimeWebSocketUrl(supabaseUrl: String, anonKey: String): String {
            val clean = supabaseUrl.trim().trimEnd('/')
            val wsBase = when {
                clean.startsWith("https://", ignoreCase = true) -> "wss://" + clean.removePrefix("https://")
                clean.startsWith("http://", ignoreCase = true) -> "ws://" + clean.removePrefix("http://")
                else -> "wss://$clean"
            }
            return "$wsBase/realtime/v1/websocket?apikey=$anonKey&vsn=1.0.0"
        }

        fun buildPhoenixJoinEnvelope(topic: String, ref: Int): String =
            JSONObject()
                .put("topic", topic)
                .put("event", "phx_join")
                .put("payload", JSONObject().put("config", JSONObject().put("broadcast", JSONObject().put("self", false))))
                .put("ref", ref.toString())
                .toString()

        fun buildBroadcastEnvelope(
            topic: String,
            eventName: String,
            payload: JSONObject,
            ref: Int
        ): String =
            JSONObject()
                .put("topic", topic)
                .put("event", "broadcast")
                .put(
                    "payload",
                    JSONObject()
                        .put("type", "broadcast")
                        .put("event", eventName)
                        .put("payload", payload)
                )
                .put("ref", ref.toString())
                .toString()

        fun parseBroadcastMessage(rawJson: String): SignalingMessage? {
            return runCatching {
                val root = JSONObject(rawJson)
                if (root.optString("event") != "broadcast") return null
                val outerPayload = root.optJSONObject("payload") ?: return null
                val eventName = outerPayload.optString("event")
                val eventType = SignalingEventType.values().firstOrNull { it.name == eventName } ?: return null
                val inner = outerPayload.optJSONObject("payload") ?: JSONObject()
                SignalingMessage(event = eventType, payload = inner)
            }.getOrNull()
        }
    }
}
