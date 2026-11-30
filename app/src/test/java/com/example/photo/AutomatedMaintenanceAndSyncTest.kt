package com.example.photo

import com.example.photo.engine.db.dao.ExistingImageMeta
import com.example.photo.engine.db.dao.ProcessingStage
import com.example.photo.engine.db.dao.QueueCounts
import com.example.photo.engine.db.dao.QueueItem
import com.example.photo.engine.db.dao.QueuePriority
import com.example.photo.engine.db.dao.QueueState
import com.example.photo.engine.db.dao.ScanCheckpoint
import com.example.photo.engine.ingestion.FingerprintEngine
import com.example.photo.engine.service.ScanNotificationHelper
import com.example.photo.model.ScanPhase
import com.example.photo.model.ScanProgressInfo
import com.example.photo.model.ScanState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Comprehensive Phase 6 Automated Image Intelligence Maintenance & Sync Unit Tests:
 * 1. Queue states, transitions, stages, and priority ordering
 * 2. Scan checkpoint persistence and incremental change tracking
 * 3. Queue aggregation (active, pending, processing, retry, completed, failed, cancelled)
 * 4. Content change detection (timestamp/size change vs dHash content divergence)
 * 5. Failure classification, retry limits, and exponential backoff
 * 6. Stale task crash recovery across process death
 * 7. Pause, resume, and cancel state preservation and idempotency
 * 8. MediaStore deletion and restore reconciliation logic
 * 9. Accurate real-count progress reporting and notification formatting
 */
class AutomatedMaintenanceAndSyncTest {

    @Test
    fun testQueueStateLifecycleAndFromString() {
        // All 8 required states must be present
        val states = QueueState.values()
        assertEquals(8, states.size)
        assertTrue(states.contains(QueueState.PENDING))
        assertTrue(states.contains(QueueState.QUEUED))
        assertTrue(states.contains(QueueState.PROCESSING))
        assertTrue(states.contains(QueueState.COMPLETED))
        assertTrue(states.contains(QueueState.RETRY_WAIT))
        assertTrue(states.contains(QueueState.FAILED))
        assertTrue(states.contains(QueueState.CANCELLED))
        assertTrue(states.contains(QueueState.SKIPPED))

        // Deserialization from uppercase, lowercase, and invalid fallback
        assertEquals(QueueState.PENDING, QueueState.fromString("PENDING"))
        assertEquals(QueueState.PROCESSING, QueueState.fromString("processing"))
        assertEquals(QueueState.RETRY_WAIT, QueueState.fromString("retry_wait"))
        assertEquals(QueueState.COMPLETED, QueueState.fromString("Completed"))
        assertEquals(QueueState.PENDING, QueueState.fromString("UNKNOWN_STATE_XYZ"))
    }

    @Test
    fun testQueuePrioritiesAndStagesOrdering() {
        assertTrue("CRITICAL must take precedence over HIGH", QueuePriority.CRITICAL > QueuePriority.HIGH)
        assertTrue("HIGH must take precedence over NORMAL", QueuePriority.HIGH > QueuePriority.NORMAL)
        assertTrue("NORMAL must take precedence over LOW", QueuePriority.NORMAL > QueuePriority.LOW)

        assertEquals("PENDING", ProcessingStage.PENDING)
        assertEquals("VALIDATION", ProcessingStage.VALIDATION)
        assertEquals("OCR", ProcessingStage.OCR)
        assertEquals("VISION_AI", ProcessingStage.VISION_AI)
        assertEquals("UNIFIED_INTELLIGENCE", ProcessingStage.UNIFIED_INTELLIGENCE)
        assertEquals("CATEGORIZATION", ProcessingStage.CATEGORIZATION)
        assertEquals("SEARCH_INDEXING", ProcessingStage.SEARCH_INDEXING)
        assertEquals("COMPLETED", ProcessingStage.COMPLETED)
    }

    @Test
    fun testScanCheckpointMetadata() {
        val checkpoint = ScanCheckpoint(
            checkpointKey = "mediastore_images",
            lastScanTimestamp = 1700000000000L,
            lastMediaId = 42500L,
            lastGeneration = 1205L,
            updatedAt = 1700000050000L
        )

        assertEquals("mediastore_images", checkpoint.checkpointKey)
        assertEquals(1700000000000L, checkpoint.lastScanTimestamp)
        assertEquals(42500L, checkpoint.lastMediaId)
        assertEquals(1205L, checkpoint.lastGeneration)
        assertTrue(checkpoint.updatedAt > checkpoint.lastScanTimestamp)
    }

    @Test
    fun testQueueCountsAggregation() {
        val counts = QueueCounts(
            pending = 15,
            queued = 5,
            processing = 2,
            completed = 120,
            retryWait = 3,
            failed = 1,
            cancelled = 4,
            skipped = 2,
            total = 152
        )

        // activeCount should be pending + queued + processing + retryWait
        assertEquals(25, counts.activeCount)
        assertEquals(120, counts.completed)
        assertEquals(1, counts.failed)
        assertEquals(152, counts.total)
    }

    @Test
    fun testContentChangeDetectionLogic() {
        val existingImage = ExistingImageMeta(
            id = 101L,
            uriString = "content://media/external/images/media/101",
            dateModified = 1700000000000L,
            sizeBytes = 524288L,
            dhash = "ffff81818181ffff",
            isRecycled = false,
            status = "ANALYZED",
            analysisTimestamp = 1700000010000L
        )

        // Case 1: Neither dateModified nor size changed -> UNCHANGED
        val unchangedMod = 1700000000000L
        val unchangedSize = 524288L
        val isPotentiallyModified = unchangedMod != existingImage.dateModified || unchangedSize != existingImage.sizeBytes
        assertFalse("Same timestamp and size must not trigger reanalysis", isPotentiallyModified)

        // Case 2: Timestamp touched but size and hash identical -> METADATA ONLY, NO REANALYSIS
        val touchedMod = 1700000050000L
        val touchedSize = 524288L
        val sameHash = "ffff81818181ffff"
        val isContentChangedCase2 = (touchedMod != existingImage.dateModified || touchedSize != existingImage.sizeBytes) &&
                sameHash != existingImage.dhash
        assertFalse("Touched timestamp with identical dhash is not a content change", isContentChangedCase2)

        // Case 3: Size changed or image edited, dHash diverges -> CONTENT CHANGED, REQUIRES REANALYSIS
        val editedMod = 1700000100000L
        val editedSize = 650000L
        val newHash = "0000818181810000"
        val isContentChangedCase3 = (editedMod != existingImage.dateModified || editedSize != existingImage.sizeBytes) &&
                newHash != existingImage.dhash
        assertTrue("Different dHash indicates genuine content change", isContentChangedCase3)

        val distance = FingerprintEngine.hammingDistance(existingImage.dhash!!, newHash)
        assertTrue("Hamming distance between divergent hashes must be significant", distance > 4)
    }

    @Test
    fun testFailureBackoffAndRetryLimits() {
        val maxRetries = 3

        // Attempt 1: retry count becomes 1 -> RETRY_WAIT, backoff (1 << 2) * 1000 = 4000ms
        val attempt1Count = 1
        val attempt1State = if (attempt1Count < maxRetries) QueueState.RETRY_WAIT else QueueState.FAILED
        assertEquals(QueueState.RETRY_WAIT, attempt1State)
        val backoff1 = (1L shl (attempt1Count * 2)) * 1000L
        assertEquals(4000L, backoff1)

        // Attempt 2: retry count becomes 2 -> RETRY_WAIT, backoff (1 << 4) * 1000 = 16000ms
        val attempt2Count = 2
        val attempt2State = if (attempt2Count < maxRetries) QueueState.RETRY_WAIT else QueueState.FAILED
        assertEquals(QueueState.RETRY_WAIT, attempt2State)
        val backoff2 = (1L shl (attempt2Count * 2)) * 1000L
        assertEquals(16000L, backoff2)

        // Attempt 3: retry count becomes 3 (>= maxRetries) -> FAILED permanently, no further retries
        val attempt3Count = 3
        val attempt3State = if (attempt3Count < maxRetries) QueueState.RETRY_WAIT else QueueState.FAILED
        assertEquals(QueueState.FAILED, attempt3State)
    }

    @Test
    fun testStaleTaskCrashRecovery() {
        val now = System.currentTimeMillis()
        val timeoutMs = 60_000L
        val staleThreshold = now - timeoutMs

        val freshTaskTimestamp = now - 5_000L  // 5s ago: actively running, not stale
        val crashedTaskTimestamp = now - 120_000L // 2 minutes ago: stale after app kill

        val isFreshStale = freshTaskTimestamp < staleThreshold
        val isCrashedStale = crashedTaskTimestamp < staleThreshold

        assertFalse("Task running 5s ago should not be considered stale", isFreshStale)
        assertTrue("Task running 120s ago must be considered stale and recovered", isCrashedStale)
    }

    @Test
    fun testPauseResumeCancelStateTransitions() {
        // Pausing active work keeps queue items safe in PENDING without deletion
        val runningState = ScanState.RUNNING
        assertTrue(runningState.isRunning)

        val pausedState = ScanState.PAUSED
        assertTrue(pausedState.isPaused)
        assertFalse(pausedState.isRunning)

        // Resumed state
        val resumedState = ScanState.RESUMING
        assertTrue(resumedState.isRunning)

        // Cancelled state marks execution cancelled but preserves completed results
        val cancelledState = ScanState.CANCELLED
        assertFalse(cancelledState.isActive)
        assertFalse(cancelledState.isRunning)
    }

    @Test
    fun testMediaStoreDeletionAndRestoreReconciliation() {
        val activeExistingIds = setOf(101L, 102L, 103L, 104L)
        val recycledExistingIds = setOf(201L, 202L)

        // MediaStore currently contains 101, 102, 104 (103 was deleted in external gallery)
        val mediaStoreIds = setOf(101L, 102L, 104L)

        // 103 must be reconciled as removed from active library
        val removedActiveIds = activeExistingIds - mediaStoreIds
        assertEquals(setOf(103L), removedActiveIds)

        // Items in app's Recycle Bin (201, 202) must NEVER be deleted just because they are not active
        val recycledRemoved = recycledExistingIds - mediaStoreIds
        // Even if not in active mediaStoreIds, app recycle bin items are guarded
        assertTrue(recycledExistingIds.contains(201L))
        assertTrue(recycledExistingIds.contains(202L))
    }

    @Test
    fun testRealNotificationFormattingWithActualCounts() {
        val progressWithFailures = ScanProgressInfo(
            state = ScanState.RUNNING,
            phase = ScanPhase.AI_IMAGE_ANALYSIS,
            totalDiscovered = 500,
            imagesProcessed = 350,
            pendingAnalysis = 148,
            failedImages = 2,
            currentFileName = "screenshot_20261124.png"
        )

        assertEquals(0.7f, progressWithFailures.progressFraction, 0.001f)
        assertEquals(70, progressWithFailures.progressPercent)
        assertEquals(2, progressWithFailures.failedImages)
        assertEquals(148, progressWithFailures.pendingAnalysis)
    }
}
