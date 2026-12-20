package com.example.photo.engine.player

import com.example.photo.engine.development.DevelopmentRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class VideoQualityEngineAndLagMonitorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `720p local video never exposes upscaled 1080p or 4K options`() {
        val choices = VideoQualityEngine.availableChoicesForVideo(
            nativeWidthPx = 1280,
            nativeHeightPx = 720,
            isAdaptiveStream = false
        )

        assertTrue(choices.contains(WatchQualityChoice.AUTO))
        assertTrue(choices.contains(WatchQualityChoice.ORIGINAL))
        assertTrue(choices.contains(WatchQualityChoice.HD_720))
        assertTrue(choices.contains(WatchQualityChoice.SD_480))
        assertFalse(choices.contains(WatchQualityChoice.FHD_1080))
        assertFalse(choices.contains(WatchQualityChoice.QHD_2K))
        assertFalse(choices.contains(WatchQualityChoice.UHD_4K))
    }

    @Test
    fun `4K local video exposes full downscale resolution ladder`() {
        val choices = VideoQualityEngine.availableChoicesForVideo(
            nativeWidthPx = 3840,
            nativeHeightPx = 2160,
            isAdaptiveStream = false
        )

        assertEquals(WatchQualityChoice.entries.toList(), choices)
    }

    @Test
    fun `adaptive multi-rendition stream labels Native Stream and filters by track ceiling`() {
        val choices = VideoQualityEngine.availableChoicesForVideo(
            nativeWidthPx = 1920,
            nativeHeightPx = 1080,
            availableTrackShortEdges = listOf(360, 720, 1080),
            isAdaptiveStream = true
        )
        assertTrue(choices.contains(WatchQualityChoice.FHD_1080))
        assertTrue(choices.contains(WatchQualityChoice.HD_720))
        assertFalse(choices.contains(WatchQualityChoice.QHD_2K))
        assertFalse(choices.contains(WatchQualityChoice.UHD_4K))

        val entries = VideoQualityEngine.buildQualityEntries(
            choices = choices,
            isAdaptiveStream = true,
            mediaSignature = "stream_sig",
            proxyCacheDirectory = tempFolder.root
        )
        val hdEntry = entries.first { it.choice == WatchQualityChoice.HD_720 }
        assertEquals(QualityDeliveryMode.NATIVE_STREAM, hdEntry.deliveryMode)
        assertEquals("Native Stream", hdEntry.badgeText)
    }

    @Test
    fun `local proxy cache marks cached file as Cached Ready and enforces LRU size limit`() {
        val proxyDir = File(tempFolder.root, VideoQualityEngine.PROXY_CACHE_FOLDER).apply { mkdirs() }
        val oldestFile = VideoQualityEngine.buildProxyFile(proxyDir, "old_sig", 720).apply {
            writeBytes(ByteArray(12_000))
            setLastModified(1_000L)
        }
        val middleFile = VideoQualityEngine.buildProxyFile(proxyDir, "mid_sig", 720).apply {
            writeBytes(ByteArray(12_000))
            setLastModified(5_000L)
        }
        val newestFile = VideoQualityEngine.buildProxyFile(proxyDir, "new_sig", 720).apply {
            writeBytes(ByteArray(12_000))
            setLastModified(10_000L)
        }

        // Unpruned check: buildQualityEntries sees new_sig 720p as Cached Ready
        val entries = VideoQualityEngine.buildQualityEntries(
            choices = listOf(WatchQualityChoice.AUTO, WatchQualityChoice.ORIGINAL, WatchQualityChoice.HD_720, WatchQualityChoice.SD_480),
            isAdaptiveStream = false,
            mediaSignature = "new_sig",
            proxyCacheDirectory = proxyDir
        )
        assertEquals(QualityDeliveryMode.CACHED_PROXY, entries.first { it.choice == WatchQualityChoice.HD_720 }.deliveryMode)
        assertEquals(QualityDeliveryMode.ON_DEMAND_PROXY, entries.first { it.choice == WatchQualityChoice.SD_480 }.deliveryMode)

        // Enforce 25_000 byte limit -> oldestFile (12KB) evicted, leaving 24KB <= 25KB
        val reclaimed = VideoQualityEngine.pruneProxyCacheToLimit(
            proxyDir = proxyDir,
            maxBytes = 25_000L
        )
        assertEquals(12_000L, reclaimed)
        assertFalse(oldestFile.exists())
        assertTrue(middleFile.exists())
        assertTrue(newestFile.exists())
    }

    @Test
    fun `lag monitor triggers Smooth 720p suggestion above 20 percent drops in 3s and respects dismiss`() {
        val monitor = PlaybackHealthMonitor()
        monitor.startSession(
            mediaKey = "vid_4k",
            effectiveHeightPx = 2160,
            sourceFps = 30f,
            isProxyActive = false
        )

        // 10 dropped frames in 3s on 30fps (90 expected -> 20% threshold = 18) should not trigger
        assertNull(monitor.recordDroppedFrames(10, nowMs = 1_000L))

        // Another 10 frames within 3s -> total 20 >= 18 -> triggers 720p suggestion
        val triggered = monitor.recordDroppedFrames(10, nowMs = 2_500L)
        assertNotNull(triggered)
        assertEquals(720, triggered?.targetHeight)
        assertTrue(triggered?.message?.contains("Smooth 720p") == true)

        // Dismiss stops re-triggering for same media
        monitor.dismissSuggestion("vid_4k")
        assertNull(monitor.recordDroppedFrames(40, nowMs = 3_000L))

        // Proxy mode or 720p source never triggers 720p lag banner
        monitor.startSession(mediaKey = "vid_720", effectiveHeightPx = 720, sourceFps = 30f, isProxyActive = false)
        assertNull(monitor.recordDroppedFrames(50, nowMs = 4_000L))
        monitor.startSession(mediaKey = "vid_proxy", effectiveHeightPx = 2160, sourceFps = 30f, isProxyActive = true)
        assertNull(monitor.recordDroppedFrames(50, nowMs = 5_000L))
    }

    @Test
    fun `development registry documents v8_48_0 hybrid video quality release`() {
        assertTrue(DevelopmentRegistry.recentAdditions.any { it.version == "v8.48.0" })
        assertTrue(DevelopmentRegistry.recentAdditions.any { it.version == "v8.53.0" })
        assertTrue(DevelopmentRegistry.recentAdditions.any { it.version == "v8.56.0" })
    }
}
