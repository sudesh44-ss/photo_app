package com.example.photo.engine.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class AutoFaceBackupWorkerTest {

    @Test
    fun intervalMappingMatchesAllFiveChoices() {
        assertEquals(1L, AutoFaceBackupInterval.HOURLY.repeatValue)
        assertEquals(TimeUnit.HOURS, AutoFaceBackupInterval.HOURLY.unit)
        assertEquals(1L, AutoFaceBackupInterval.DAILY.repeatValue)
        assertEquals(TimeUnit.DAYS, AutoFaceBackupInterval.DAILY.unit)
        assertEquals(7L, AutoFaceBackupInterval.WEEKLY.repeatValue)
        assertEquals(30L, AutoFaceBackupInterval.MONTHLY.repeatValue)
        assertEquals(90L, AutoFaceBackupInterval.QUARTERLY.repeatValue)
        assertEquals(AutoFaceBackupInterval.WEEKLY, AutoFaceBackupInterval.fromRaw(null))
        assertEquals(AutoFaceBackupInterval.QUARTERLY, AutoFaceBackupInterval.fromRaw("QUARTERLY"))
    }

    @Test
    fun changeSignatureDetectsUpdatesAndSkipsUnchanged() {
        val h1 = AutoFaceBackupWorker.computeChangeSignature(10, 1000L, 5, 2000L)
        val h2 = AutoFaceBackupWorker.computeChangeSignature(10, 1000L, 5, 2000L)
        val h3 = AutoFaceBackupWorker.computeChangeSignature(10, 1000L, 6, 2500L)
        assertEquals(h1, h2)
        assertNotEquals(h1, h3)
    }

    @Test
    fun statusSubtitleFormatsCleanly() {
        assertEquals("Off", AutoFaceBackupWorker.formatStatusSubtitle(enabled = false, lastBackupTimeMs = 1234L))
        assertEquals(
            "Waiting for first auto-backup",
            AutoFaceBackupWorker.formatStatusSubtitle(enabled = true, lastBackupTimeMs = 0L)
        )
        assertTrue(
            AutoFaceBackupWorker.formatStatusSubtitle(enabled = true, lastBackupTimeMs = 1766200000000L)
                .startsWith("Last saved: ")
        )
    }
}
