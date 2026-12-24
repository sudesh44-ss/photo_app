package com.example.photo.engine.share

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

/**
 * Manages a temporary Moment share session's identity (`sessionId` + one-time `sessionToken`),
 * share URL (`https://glimpse.sudeshcreation.shop/s/<sessionId>#k=<token>`), and the **5-minute (300s) expiry timer**.
 *
 * Rules:
 * - While status is `WAITING_FOR_SCAN`, the countdown ticks from `300 -> 0`.
 * - If it hits `0`, the session transitions to `EXPIRED` and fires [onExpired].
 * - The instant a peer joins (`onPeerJoined()`), the 5-minute timer is cancelled and status
 *   becomes `PEER_CONNECTED` so the session stays valid until `COMPLETED`, `REJECTED`, or `CANCELLED`.
 */
class MomentShareSessionManager(
    private val expirySeconds: Int = MomentShareProtocol.DEFAULT_EXPIRY_SECONDS,
    private val onExpired: (() -> Unit)? = null
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var timerJob: Job? = null

    private val _sessionId = MutableStateFlow("")
    val sessionId: StateFlow<String> = _sessionId.asStateFlow()

    private val _sessionToken = MutableStateFlow("")
    val sessionToken: StateFlow<String> = _sessionToken.asStateFlow()

    private val _shareUrl = MutableStateFlow("")
    val shareUrl: StateFlow<String> = _shareUrl.asStateFlow()

    private val _secondsRemaining = MutableStateFlow(expirySeconds)
    val secondsRemaining: StateFlow<Int> = _secondsRemaining.asStateFlow()

    private val _status = MutableStateFlow(MomentShareStatus.IDLE)
    val status: StateFlow<MomentShareStatus> = _status.asStateFlow()

    @Volatile
    private var peerLockedIn: Boolean = false

    fun startNewSession(): Pair<String, String> {
        cancelTimer()
        peerLockedIn = false
        val newId = UUID.randomUUID().toString().replace("-", "").take(12)
        val newToken = UUID.randomUUID().toString().replace("-", "").take(16)
        _sessionId.value = newId
        _sessionToken.value = newToken
        _shareUrl.value = MomentShareProtocol.buildAppLinkUrl(newId, newToken)
        _secondsRemaining.value = expirySeconds
        _status.value = MomentShareStatus.WAITING_FOR_SCAN

        timerJob = scope.launch {
            var remaining = expirySeconds
            while (isActive && remaining > 0 && !peerLockedIn) {
                delay(1_000L)
                if (peerLockedIn || _status.value != MomentShareStatus.WAITING_FOR_SCAN) break
                remaining--
                _secondsRemaining.value = remaining
            }
            if (!peerLockedIn && remaining <= 0 && _status.value == MomentShareStatus.WAITING_FOR_SCAN) {
                _status.value = MomentShareStatus.EXPIRED
                _sessionToken.value = ""
                onExpired?.invoke()
            }
        }
        return newId to newToken
    }

    /**
     * Cancels the 5-minute expiry timer as soon as the receiver scans the QR or opens the link.
     */
    fun onPeerJoined(): Boolean {
        if (_status.value == MomentShareStatus.EXPIRED) return false
        peerLockedIn = true
        cancelTimer()
        _status.value = MomentShareStatus.PEER_CONNECTED
        return true
    }

    /**
     * Immediately triggers expiry (used by unit tests and timeout handlers).
     */
    fun markExpired() {
        if (peerLockedIn) return
        cancelTimer()
        _secondsRemaining.value = 0
        _status.value = MomentShareStatus.EXPIRED
        _sessionToken.value = ""
        onExpired?.invoke()
    }

    fun close() {
        cancelTimer()
        peerLockedIn = false
        _sessionToken.value = ""
        _status.value = MomentShareStatus.IDLE
    }

    private fun cancelTimer() {
        runCatching { timerJob?.cancel() }
        timerJob = null
    }

    companion object {
        fun formatCountdown(seconds: Int): String {
            val safe = seconds.coerceAtLeast(0)
            val m = safe / 60
            val s = safe % 60
            return String.format(Locale.US, "%02d:%02d", m, s)
        }
    }
}
