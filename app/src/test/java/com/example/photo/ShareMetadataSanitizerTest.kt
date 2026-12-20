package com.example.photo

import android.media.ExifInterface
import com.example.photo.data.AppPreferences
import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.util.ShareMetadataSanitizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ShareMetadataSanitizerTest {

    @Test
    fun `sensitive EXIF tag list covers GPS, camera identifiers, and capture timestamps`() {
        val tags = ShareMetadataSanitizer.SENSITIVE_EXIF_TAGS
        // GPS tags
        assertTrue(ExifInterface.TAG_GPS_LATITUDE in tags)
        assertTrue(ExifInterface.TAG_GPS_LONGITUDE in tags)
        assertTrue(ExifInterface.TAG_GPS_ALTITUDE in tags)
        assertTrue(ExifInterface.TAG_GPS_TIMESTAMP in tags)
        assertTrue(ExifInterface.TAG_GPS_DATESTAMP in tags)
        assertTrue(ExifInterface.TAG_GPS_PROCESSING_METHOD in tags)

        // Device / Lens / Notes identifiers
        assertTrue(ExifInterface.TAG_MAKE in tags)
        assertTrue(ExifInterface.TAG_MODEL in tags)
        assertTrue("LensMake" in tags)
        assertTrue("LensModel" in tags)
        assertTrue("BodySerialNumber" in tags)
        assertTrue(ExifInterface.TAG_SOFTWARE in tags)
        assertTrue("UserComment" in tags)
        assertTrue(ExifInterface.TAG_IMAGE_DESCRIPTION in tags)

        // Timestamps
        assertTrue(ExifInterface.TAG_DATETIME in tags)
        assertTrue(ExifInterface.TAG_DATETIME_ORIGINAL in tags)
        assertTrue(ExifInterface.TAG_DATETIME_DIGITIZED in tags)
        assertTrue(ExifInterface.TAG_SUBSEC_TIME in tags)
        assertTrue("SubSecTimeOriginal" in tags)
        assertTrue("SubSecTimeDigitized" in tags)
        assertFalse(ExifInterface.TAG_ORIENTATION in tags)
    }

    @Test
    fun `pruneExpiredCacheFiles deletes files older than 24h while keeping recent shares`() {
        val tempDir = Files.createTempDirectory("glimpse_shared_clean_test").toFile()
        try {
            val nowMs = 2_000_000_000_000L
            val staleFile = File(tempDir, "old_clean.jpg").apply {
                writeText("old")
                setLastModified(nowMs - ShareMetadataSanitizer.CACHE_RETENTION_MS - 1_000L)
            }
            val freshFile = File(tempDir, "fresh_clean.jpg").apply {
                writeText("fresh")
                setLastModified(nowMs - 60_000L)
            }

            val deleted = ShareMetadataSanitizer.pruneExpiredCacheFiles(tempDir, nowMs = nowMs)
            assertEquals(1, deleted)
            assertFalse(staleFile.exists())
            assertTrue(freshFile.exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `buildCleanFilename preserves extension and sanitizes unsafe characters`() {
        val cleanName = ShareMetadataSanitizer.buildCleanFilename(
            filename = "IMG 2026:12:12 (GPS).jpg",
            itemId = 42L,
            timestampMs = 123456L
        )
        assertTrue(cleanName.endsWith("_clean_123456.jpg"))
        assertFalse(cleanName.contains(" "))
        assertFalse(cleanName.contains(":"))
    }

    @Test
    fun `defaultStripShareMetadata defaults true and persists toggles cleanly`() {
        val fakePrefs = FakeSharedPreferences()
        val prefs = AppPreferences(fakePrefs)
        assertTrue(prefs.defaultStripShareMetadata.value)

        prefs.setDefaultStripShareMetadata(false)
        assertFalse(prefs.defaultStripShareMetadata.value)

        val reloaded = AppPreferences(fakePrefs)
        assertFalse(reloaded.defaultStripShareMetadata.value)
    }

    @Test
    fun `development registry records v8_7_0 share metadata privacy entry`() {
        val entry = DevelopmentRegistry.recentAdditions.firstOrNull { it.version == "v8.7.0" }
        assertNotNull(entry)
    }
}
