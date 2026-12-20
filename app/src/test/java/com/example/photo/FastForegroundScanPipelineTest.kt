package com.example.photo

import com.example.photo.data.AppPreferences
import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.engine.performance.DeltaMediaSignature
import com.example.photo.engine.performance.FastSingleDecodePipeline
import com.example.photo.engine.service.ScanActionReceiver
import com.example.photo.engine.service.ScanNotificationHelper
import com.example.photo.model.ScanPhase
import com.example.photo.model.ScanProgressInfo
import com.example.photo.model.ScanState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FastForegroundScanPipelineTest {

    @Test
    fun `FastSingleDecodePipeline enforces 512px decode, 8-item prefetch, 4-worker parallelism, and 25-item checkpoints`() {
        assertEquals(512, FastSingleDecodePipeline.DEFAULT_MASTER_EDGE_PX)
        assertEquals(8, FastSingleDecodePipeline.PRODUCER_PREFETCH_BATCH_SIZE)
        assertEquals(4, FastSingleDecodePipeline.BOUNDED_INFERENCE_PARALLELISM)
        assertEquals(25, FastSingleDecodePipeline.CHECKPOINT_COMMIT_INTERVAL)

        assertFalse(FastSingleDecodePipeline.shouldCommitCheckpoint(0))
        assertFalse(FastSingleDecodePipeline.shouldCommitCheckpoint(24))
        assertTrue(FastSingleDecodePipeline.shouldCommitCheckpoint(25))
        assertTrue(FastSingleDecodePipeline.shouldCommitCheckpoint(50))
    }

    @Test
    fun `Smart pre-filter skips screen-aspect screenshots without faces while enabling face pass when faces exist`() {
        assertTrue(FastSingleDecodePipeline.isCommonDeviceScreenAspect(1612, 720))
        assertTrue(FastSingleDecodePipeline.isCommonDeviceScreenAspect(2400, 1080))
        assertFalse(FastSingleDecodePipeline.isCommonDeviceScreenAspect(1080, 1080))

        assertFalse(
            FastSingleDecodePipeline.shouldRunHeavyFaceAlignment(
                isScreenshot = true,
                hasCameraExif = false,
                width = 720,
                height = 1612,
                detectedFaceCount = 0
            )
        )
        assertTrue(
            FastSingleDecodePipeline.shouldRunHeavyFaceAlignment(
                isScreenshot = true,
                hasCameraExif = false,
                width = 720,
                height = 1612,
                detectedFaceCount = 1
            )
        )
    }

    @Test
    fun `Delta filter queues only new or modified media signatures`() {
        val existing = mapOf(
            10L to DeltaMediaSignature(10L, 1_700_000_000L, 250_000L),
            20L to DeltaMediaSignature(20L, 1_700_000_100L, 500_000L)
        )
        val incoming = listOf(
            DeltaMediaSignature(10L, 1_700_000_000L, 250_000L), // unchanged -> skipped
            DeltaMediaSignature(20L, 1_700_000_250L, 500_000L), // modified timestamp -> included
            DeltaMediaSignature(30L, 1_700_000_300L, 120_000L)  // new -> included
        )

        val delta = FastSingleDecodePipeline.filterDeltaMediaItems(incoming, existing)
        assertEquals(listOf(20L, 30L), delta.map { it.id })
    }

    @Test
    fun `ScanNotificationHelper formats Pass 1 and Pass 2 subtext cleanly and exposes REPIN guard action`() {
        val pass1 = ScanProgressInfo(
            state = ScanState.RUNNING,
            phase = ScanPhase.OCR_PROCESSING,
            totalDiscovered = 6_760,
            imagesProcessed = 2_410
        )
        val sub1 = ScanNotificationHelper.formatPassSubtext(pass1)
        assertNotNull(sub1)
        assertTrue(sub1!!.contains("Pass 1/2: Smart Categories & OCR"))
        assertTrue(sub1.contains("2,410 / 6,760"))

        val pass2 = ScanProgressInfo(
            state = ScanState.RUNNING,
            phase = ScanPhase.FINALIZING,
            totalDiscovered = 6_760,
            imagesProcessed = 4_120
        )
        val sub2 = ScanNotificationHelper.formatPassSubtext(pass2)
        assertNotNull(sub2)
        assertTrue(sub2!!.contains("Pass 2/2: Real-Human Face Clustering"))
        assertTrue(sub2.contains("4,120 / 6,760"))

        assertEquals("com.example.photo.action.SCAN_REPIN", ScanActionReceiver.ACTION_REPIN)
    }

    @Test
    fun `AppPreferences tracks explicit manual user pause separately for sticky auto-resume`() {
        val prefs = AppPreferences(FakeSharedPreferences())
        assertFalse(prefs.isScanPausedByUser())
        prefs.setScanPausedByUser(true)
        assertTrue(prefs.isScanPausedByUser())
        prefs.setScanPausedByUser(false)
        assertFalse(prefs.isScanPausedByUser())

        assertNotNull(DevelopmentRegistry.extractionPipelines.firstOrNull { it.id == "fast_single_decode_fgs" })
    }
}
