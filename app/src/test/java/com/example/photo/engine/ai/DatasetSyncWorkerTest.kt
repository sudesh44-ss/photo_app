package com.example.photo.engine.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class DatasetSyncWorkerTest {

    @Test
    fun whitelistGuardAllowsCleanPayloadAndBlocksEveryForbiddenKey() {
        val valid = DatasetSyncWorker.buildValidatedAnonJson(
            unsyncedPairs = listOf(
                FaceFeedbackPair(
                    id = 1L,
                    faceIdA = "img1:box",
                    faceIdB = "cluster:2",
                    clusterIdA = 1L,
                    clusterIdB = 2L,
                    label = FeedbackLabel.SAME,
                    rawCosineSimilarity = 0.67f,
                    qualityScoreA = 0.85f,
                    qualityScoreB = 0.80f,
                    reasonTag = "USER_MERGE",
                    updatedAt = 1700000000L,
                    pairHash = "abc123",
                    sourceDeviceTag = "dev_secret"
                )
            ),
            batchId = "batch-1"
        )
        assertNotNull(valid)
        assertTrue(DatasetSyncWorker.isValidAnonymousJson(valid!!))
        assertTrue(valid.contains("\"fileType\":\"GLIMPSE_ANON_FEEDBACK\""))
        assertFalse(valid.contains("dev_secret"))
        assertFalse(valid.contains("img1:box"))

        for (forbidden in DatasetSyncWorker.FORBIDDEN_KEYS) {
            val poisoned = "{\"fileType\":\"GLIMPSE_ANON_FEEDBACK\",\"$forbidden\":\"leak\"}"
            assertFalse(
                "Expected forbidden key '$forbidden' to be blocked",
                DatasetSyncWorker.isValidAnonymousJson(poisoned)
            )
        }
    }

    @Test
    fun buildValidatedAnonJsonDropsLowQualityPairsAndReturnsNullIfAllFiltered() {
        val result = DatasetSyncWorker.buildValidatedAnonJson(
            unsyncedPairs = listOf(
                FaceFeedbackPair(
                    id = 1L,
                    faceIdA = "a",
                    faceIdB = "b",
                    clusterIdA = 1L,
                    clusterIdB = 2L,
                    label = FeedbackLabel.DIFF,
                    rawCosineSimilarity = 0.4f,
                    qualityScoreA = 0.25f,
                    qualityScoreB = 0.90f
                )
            ),
            batchId = "batch-empty"
        )
        assertNull(result)
    }

    @Test
    fun deterministicFileNameMatchesSpec() {
        val name = DatasetSyncWorker.buildDeterministicFileName("a1b2c3d4", "2026-12")
        assertEquals("anon_feedback_a1b2c3d4_2026-12.json", name)
    }

    @Test
    fun monthlySlotIsAlwaysInsideWindow22To28WithPositiveDelay() {
        val now = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 10, 9, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val (delayMs, monthKey, slot) = DatasetSyncWorker.computeMonthlySlotDelayMs(
            savedMonth = null,
            savedDay = -1,
            savedHour = -1,
            savedMinute = -1,
            now = now,
            randomDay = 25,
            randomHour = 14,
            randomMinute = 30
        )
        assertEquals("2026-12", monthKey)
        assertTrue(slot.first in 22..28)
        assertEquals(25, slot.first)
        assertEquals(14, slot.second)
        assertEquals(30, slot.third)
        assertTrue(delayMs > 0L)
    }

    @Test
    fun httpStatusClassificationMatchesRetryAndLockRules() {
        assertEquals(SyncHttpOutcome.UPLOADED, DatasetSyncWorker.classifyHttpStatus(200, 0))
        assertEquals(SyncHttpOutcome.UPLOADED, DatasetSyncWorker.classifyHttpStatus(201, 1))
        assertEquals(SyncHttpOutcome.UPLOADED, DatasetSyncWorker.classifyHttpStatus(409, 2))
        assertEquals(SyncHttpOutcome.RETRY, DatasetSyncWorker.classifyHttpStatus(-1, 1))
        assertEquals(SyncHttpOutcome.RETRY, DatasetSyncWorker.classifyHttpStatus(429, 2))
        assertEquals(SyncHttpOutcome.RETRY, DatasetSyncWorker.classifyHttpStatus(503, 3))
        assertEquals(SyncHttpOutcome.FAILED_MAX_RETRIES, DatasetSyncWorker.classifyHttpStatus(503, 4))
        assertEquals(SyncHttpOutcome.FAILED_PERMANENT, DatasetSyncWorker.classifyHttpStatus(403, 0))
    }
}
