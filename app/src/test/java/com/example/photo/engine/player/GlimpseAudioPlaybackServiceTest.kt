package com.example.photo.engine.player

import android.os.Build
import com.example.photo.engine.development.DevelopmentRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GlimpseAudioPlaybackServiceTest {

    private val ownerA = Any()
    private val ownerB = Any()

    @After
    fun tearDown() {
        GlimpsePlaybackTransportBridge.unbindIfOwnedBy(ownerA)
        GlimpsePlaybackTransportBridge.unbindIfOwnedBy(ownerB)
    }

    @Test
    fun `artist subtitle formats folder name and music mode badge cleanly`() {
        assertEquals(
            "Downloads • Glimpse Music Mode",
            GlimpseAudioSessionPolicy.resolveArtistSubtitle("Downloads", isMusicMode = true)
        )
        assertEquals(
            "Glimpse Music Mode",
            GlimpseAudioSessionPolicy.resolveArtistSubtitle("  ", isMusicMode = true)
        )
        assertEquals(
            "Camera",
            GlimpseAudioSessionPolicy.resolveArtistSubtitle("Camera", isMusicMode = false)
        )
    }

    @Test
    fun `background service policy and Android 13 notification permission check behave accurately`() {
        assertTrue(
            GlimpseAudioSessionPolicy.shouldKeepBackgroundAudioService(
                isMusicModeActive = true,
                isAudioOnlyMode = false,
                hasActiveMedia = true
            )
        )
        assertFalse(
            GlimpseAudioSessionPolicy.shouldKeepBackgroundAudioService(
                isMusicModeActive = false,
                isAudioOnlyMode = false,
                hasActiveMedia = true
            )
        )
        assertTrue(GlimpseAudioSessionPolicy.needsNotificationRuntimePermission(Build.VERSION_CODES.TIRAMISU))
        assertFalse(GlimpseAudioSessionPolicy.needsNotificationRuntimePermission(Build.VERSION_CODES.S))
        assertTrue(
            GlimpseAudioSessionPolicy.shouldKeepServiceOnTaskRemoved(
                isMusicModeActive = true,
                isAudioOnlyMode = false,
                isPlaying = true
            )
        )
        assertFalse(
            GlimpseAudioSessionPolicy.shouldKeepServiceOnTaskRemoved(
                isMusicModeActive = false,
                isAudioOnlyMode = false,
                isPlaying = true
            )
        )
        assertFalse(
            GlimpseAudioSessionPolicy.shouldKeepServiceOnTaskRemoved(
                isMusicModeActive = true,
                isAudioOnlyMode = false,
                isPlaying = false
            )
        )
    }

    @Test
    fun `transport bridge dispatches queue skips stop and open callbacks respecting ownership`() {
        var nextCalls = 0
        var prevCalls = 0
        var stopCalls = 0
        var openCalls = 0

        GlimpsePlaybackTransportBridge.bind(
            owner = ownerA,
            hasQueueNavigation = { true },
            onSkipPrevious = {
                prevCalls += 1
                true
            },
            onSkipNext = {
                nextCalls += 1
                true
            },
            onStopMusicMode = { stopCalls += 1 },
            onOpenActiveSession = {
                openCalls += 1
                true
            }
        )

        assertTrue(GlimpsePlaybackTransportBridge.hasQueueNavigation?.invoke() == true)
        assertTrue(GlimpsePlaybackTransportBridge.onSkipPrevious?.invoke() == true)
        assertTrue(GlimpsePlaybackTransportBridge.onSkipNext?.invoke() == true)
        GlimpsePlaybackTransportBridge.onStopMusicMode?.invoke()
        assertTrue(GlimpsePlaybackTransportBridge.onOpenActiveSession?.invoke() == true)
        assertEquals(1, prevCalls)
        assertEquals(1, nextCalls)
        assertEquals(1, stopCalls)
        assertEquals(1, openCalls)

        // Unbinding with wrong owner leaves active bridge intact
        GlimpsePlaybackTransportBridge.unbindIfOwnedBy(ownerB)
        assertTrue(GlimpsePlaybackTransportBridge.hasQueueNavigation?.invoke() == true)

        // Unbinding with owning controller clears all callbacks
        GlimpsePlaybackTransportBridge.unbindIfOwnedBy(ownerA)
        assertNull(GlimpsePlaybackTransportBridge.hasQueueNavigation)
        assertNull(GlimpsePlaybackTransportBridge.onStopMusicMode)
    }

    @Test
    fun `development registry documents v8_57_0 background music mode MediaSessionService`() {
        assertTrue(DevelopmentRegistry.recentAdditions.any { it.version == "v8.57.0" })
    }
}
