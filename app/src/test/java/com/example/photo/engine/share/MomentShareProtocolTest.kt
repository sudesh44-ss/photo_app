package com.example.photo.engine.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MomentShareProtocolTest {

    @Test
    fun qrPayloadRoundTripsAndRejectsInvalidUris() {
        val original = MomentShareQrPayload(
            host = "192.168.43.1",
            port = 49152,
            token = "a1b2c3d4e5f6"
        )
        val uriStr = original.toUriString()
        assertTrue(uriStr.startsWith("glimpse://moment-share?"))

        val parsed = MomentShareProtocol.parseQrUri(uriStr)
        assertNotNull(parsed)
        assertEquals("192.168.43.1", parsed!!.host)
        assertEquals(49152, parsed.port)
        assertEquals("a1b2c3d4e5f6", parsed.token)

        assertNull(MomentShareProtocol.parseQrUri("https://example.com"))
        assertNull(MomentShareProtocol.parseQrUri("glimpse://moment-share?host=1.2.3.4&port=99999&token=abcdef"))
        assertNull(MomentShareProtocol.parseQrUri("glimpse://moment-share?host=1.2.3.4&port=8080&token=12"))
    }

    @Test
    fun tokenValidationAndProgressPercentWorkAccurately() {
        assertTrue(MomentShareProtocol.isTokenValid("secret123", "secret123"))
        assertFalse(MomentShareProtocol.isTokenValid("wrong", "secret123"))
        assertFalse(MomentShareProtocol.isTokenValid(null, "secret123"))

        assertEquals(0, MomentShareProtocol.computePercent(0, 10))
        assertEquals(50, MomentShareProtocol.computePercent(5, 10))
        assertEquals(100, MomentShareProtocol.computePercent(12, 10))
        assertEquals(0, MomentShareProtocol.computePercent(3, 0))
    }

    @Test
    fun appLinkAndLegacyLinksParseCorrectly() {
        val url = MomentShareProtocol.buildAppLinkUrl("abc123def456", "tok987654321")
        assertEquals("https://glimpse.app/m/abc123def456?t=tok987654321", url)

        val parsedAppLink = MomentShareProtocol.parseShareLink(url)
        assertNotNull(parsedAppLink)
        assertTrue(parsedAppLink!!.isInternetLink)
        assertEquals("abc123def456", parsedAppLink.sessionId)
        assertEquals("tok987654321", parsedAppLink.token)

        val parsedHashLink = MomentShareProtocol.parseShareLink("https://glimpse.app/m/sess42#tokhash99")
        assertNotNull(parsedHashLink)
        assertEquals("sess42", parsedHashLink!!.sessionId)
        assertEquals("tokhash99", parsedHashLink.token)

        val parsedLan = MomentShareProtocol.parseShareLink("glimpse://moment-share?host=10.0.0.5&port=8080&token=secret99")
        assertNotNull(parsedLan)
        assertFalse(parsedLan!!.isInternetLink)
        assertEquals("10.0.0.5", parsedLan.localPayload!!.host)

        assertNull(MomentShareProtocol.parseShareLink("https://glimpse.app/m/sess42?t=12"))
        assertNull(MomentShareProtocol.parseShareLink("https://other.site/m/sess42?t=tok987654321"))

        val nearbyUri = MomentShareProtocol.buildNearbyUri("EP99", "nearTok123")
        assertEquals("glimpse://nearby?endpoint=EP99&t=nearTok123", nearbyUri)
        val parsedNearby = MomentShareProtocol.parseShareLink(nearbyUri)
        assertNotNull(parsedNearby)
        assertEquals(MomentShareMode.NEARBY_OFFLINE, parsedNearby!!.mode)
        assertEquals("EP99", parsedNearby.nearbyEndpointId)
        assertEquals("nearTok123", parsedNearby.token)
        assertFalse(parsedNearby.isInternetLink)
    }

    @Test
    fun sessionManagerCountdownLockInAndExpiryWork() {
        assertEquals("05:00", MomentShareSessionManager.formatCountdown(300))
        assertEquals("04:59", MomentShareSessionManager.formatCountdown(299))
        assertEquals("00:00", MomentShareSessionManager.formatCountdown(0))
        assertEquals("00:00", MomentShareSessionManager.formatCountdown(-5))

        var expiredCalled = false
        val mgr = MomentShareSessionManager(expirySeconds = 300) { expiredCalled = true }
        val (id1, tok1) = mgr.startNewSession()
        assertEquals(MomentShareStatus.WAITING_FOR_SCAN, mgr.status.value)
        assertTrue(mgr.shareUrl.value.contains(id1))
        assertTrue(mgr.shareUrl.value.contains(tok1))

        // Lock-in prevents expiry
        assertTrue(mgr.onPeerJoined())
        assertEquals(MomentShareStatus.PEER_CONNECTED, mgr.status.value)
        mgr.markExpired()
        assertFalse(expiredCalled)
        assertEquals(MomentShareStatus.PEER_CONNECTED, mgr.status.value)

        // Fresh session expires when not locked in
        val (id2, _) = mgr.startNewSession()
        assertTrue(id1 != id2)
        mgr.markExpired()
        assertTrue(expiredCalled)
        assertEquals(MomentShareStatus.EXPIRED, mgr.status.value)
        assertEquals("", mgr.sessionToken.value)
        assertFalse(mgr.onPeerJoined())
        mgr.close()
    }

    @Test
    fun realtimeSignalingEnvelopeBuildsAndParsesCorrectly() {
        val wsUrl = WebRtcMomentTransport.buildRealtimeWebSocketUrl("https://xyz.supabase.co/", "anon123")
        assertEquals("wss://xyz.supabase.co/realtime/v1/websocket?apikey=anon123&vsn=1.0.0", wsUrl)

        val join = WebRtcMomentTransport.buildPhoenixJoinEnvelope("realtime:moment_share:s1", 1)
        assertTrue(join.contains("\"event\":\"phx_join\""))

        val frame = WebRtcMomentTransport.buildBroadcastEnvelope(
            topic = "realtime:moment_share:s1",
            eventName = SignalingEventType.PEER_JOIN.name,
            payload = org.json.JSONObject().put("token", "tok12345"),
            ref = 2
        )
        val parsed = WebRtcMomentTransport.parseBroadcastMessage(frame)
        assertNotNull(parsed)
        assertEquals(SignalingEventType.PEER_JOIN, parsed!!.event)
        assertEquals("tok12345", parsed.payload.optString("token"))
    }
}
