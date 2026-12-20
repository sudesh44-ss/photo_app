package com.example.photo

import com.example.photo.data.AppPreferences
import com.example.photo.engine.service.ScanNotificationHelper
import com.example.photo.model.ScanPhase
import com.example.photo.model.ScanProgressInfo
import com.example.photo.model.ScanState
import com.example.photo.model.ScanTelemetryFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanProgressAndDuplicateSizeTest {

    @Test
    fun `notification throttle emits immediately after interval when totalDiscovered changes`() {
        ScanNotificationHelper.resetThrottle()
        val first = ScanProgressInfo(
            state = ScanState.DISCOVERING,
            phase = ScanPhase.DISCOVERING_IMAGES,
            totalDiscovered = 5_290,
            imagesProcessed = 3_703,
            pendingAnalysis = 1_587,
            discoveryFraction = 0.70f,
            currentFileName = "IMG_5290.jpg"
        )
        assertTrue(ScanNotificationHelper.shouldUpdateNotification(first, nowMs = 1_000L))

        // Inside 500ms with small delta -> still throttled
        val innerTick = first.copy(totalDiscovered = 5_295, imagesProcessed = 3_705)
        assertFalse(ScanNotificationHelper.shouldUpdateNotification(innerTick, nowMs = 1_150L))

        // Even if imagesProcessed and % happened to remain equal, a discovered-total jump after 500ms dispatches
        val reconciledTotal = first.copy(totalDiscovered = 5_358, imagesProcessed = 3_703)
        assertTrue(ScanNotificationHelper.shouldUpdateNotification(reconciledTotal, nowMs = 1_650L))
    }

    @Test
    fun `notification subtext labels discovery phase cleanly before Pass 1 and Pass 2`() {
        val discovering = ScanProgressInfo(
            state = ScanState.DISCOVERING,
            phase = ScanPhase.DISCOVERING_IMAGES,
            totalDiscovered = 5_358,
            imagesProcessed = 3_751,
            pendingAnalysis = 1_607,
            discoveryFraction = 0.70f
        )
        val discSubtext = ScanNotificationHelper.formatPassSubtext(discovering)
        assertNotNull(discSubtext)
        assertTrue(discSubtext!!.contains("Scanning Device Library"))
        assertTrue(discSubtext.contains("3,751 / 5,358"))
        assertTrue(discSubtext.contains("70%"))
        assertEquals(70, discovering.progressPercent)

        val aiPass = ScanProgressInfo(
            state = ScanState.RUNNING,
            phase = ScanPhase.OCR_PROCESSING,
            totalDiscovered = 5_358,
            imagesProcessed = 2_679,
            pendingAnalysis = 2_679
        )
        val aiSubtext = ScanNotificationHelper.formatPassSubtext(aiPass)
        assertNotNull(aiSubtext)
        assertTrue(aiSubtext!!.contains("Pass 1/2: Smart Categories & OCR"))
    }

    @Test
    fun `duplicateBytes persists in AppPreferences and formats reclaimable sizes cleanly`() {
        val prefs = AppPreferences(FakeSharedPreferences())
        val progress = ScanProgressInfo(
            state = ScanState.RUNNING,
            phase = ScanPhase.OCR_PROCESSING,
            totalDiscovered = 5_358,
            imagesProcessed = 1_200,
            pendingAnalysis = 4_158,
            duplicateImages = 820,
            duplicateBytes = 425L * 1024L * 1024L
        )
        prefs.saveScanProgress(progress)

        val restored = prefs.loadLastScanProgress()
        assertNotNull(restored)
        assertEquals(820, restored!!.duplicateImages)
        assertEquals(425L * 1024L * 1024L, restored.duplicateBytes)
        assertEquals("425 MB", ScanTelemetryFormatter.formatBytesCompact(restored.duplicateBytes))
        assertEquals("0 MB", ScanTelemetryFormatter.formatBytesCompact(0L))
        assertEquals("1.5 GB", ScanTelemetryFormatter.formatBytesCompact((1.5 * 1024 * 1024 * 1024).toLong()))

        prefs.clearScanProgress()
    }
}
