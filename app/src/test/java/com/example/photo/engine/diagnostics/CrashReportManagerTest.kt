package com.example.photo.engine.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class CrashReportManagerTest {

    @Test
    fun `CrashReasonExplainer maps known exceptions to clear plain English`() {
        assertTrue(
            CrashReasonExplainer.explain("NullPointerException", null)
                .contains("missing or not loaded", ignoreCase = true)
        )
        assertTrue(
            CrashReasonExplainer.explain("OutOfMemoryError", "heap exhausted")
                .contains("low on memory", ignoreCase = true)
        )
        assertTrue(
            CrashReasonExplainer.explain("SecurityException", "Permission Denial")
                .contains("permission", ignoreCase = true)
        )
        assertTrue(
            CrashReasonExplainer.explain("ExoPlaybackException", "MediaCodecVideoRenderer error")
                .contains("decoding or format issue", ignoreCase = true)
        )
        assertTrue(
            CrashReasonExplainer.explain("SQLiteConstraintException", "UNIQUE failed")
                .contains("local database", ignoreCase = true)
        )
        assertTrue(
            CrashReasonExplainer.explain("FileNotFoundException", "/storage/emulated/0/a.jpg")
                .contains("moved or deleted", ignoreCase = true)
        )
        assertTrue(
            CrashReasonExplainer.explain("ActivityNotFoundException", "No Activity found")
                .contains("No installed app", ignoreCase = true)
        )

        val fallback = CrashReasonExplainer.explain("com.example.CustomBoomException", "Bad state xyz")
        assertTrue(fallback.contains("CustomBoomException"))
        assertTrue(fallback.contains("Bad state xyz"))
    }

    @Test
    fun `CrashReportManager persists newest-first, round-trips JSON, and trims to 30 reports`() {
        val tempDir = Files.createTempDirectory("crash_reports_test").toFile()
        try {
            for (i in 1..35) {
                val ts = 1_700_000_000_000L + i * 1000L
                val entry = CrashReportEntry(
                    id = "rep_$i",
                    timestamp = ts,
                    type = if (i % 2 == 0) CrashReportType.CRASH else CrashReportType.ISSUE,
                    screenName = "Screen_$i",
                    appVersion = "2.0.0 (2)",
                    deviceModel = "vivo Y28 5G",
                    androidVersion = "14 (API 34)",
                    exceptionName = "IllegalStateException",
                    message = "Boom $i",
                    plainEnglishSummary = CrashReasonExplainer.explain("IllegalStateException", "Boom $i"),
                    fullStackTrace = "java.lang.IllegalStateException: Boom $i"
                )
                CrashReportManager.saveReportToDir(tempDir, entry, maxReports = CrashReportManager.MAX_REPORTS)
            }

            val loaded = CrashReportManager.loadReportsFromDir(tempDir)
            assertEquals(30, loaded.size)
            assertEquals("rep_35", loaded.first().id)
            assertEquals("rep_6", loaded.last().id)

            val roundTripped = CrashReportEntry.fromJson(loaded.first().toJson())
            assertNotNull(roundTripped)
            assertEquals("vivo Y28 5G", roundTripped?.deviceModel)
            assertEquals(CrashReportType.ISSUE, roundTripped?.type)

            CrashReportManager.clearReportsInDir(tempDir)
            assertEquals(0, CrashReportManager.loadReportsFromDir(tempDir).size)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
