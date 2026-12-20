package com.example.photo

import android.media.ExifInterface
import com.example.photo.engine.cloud.ContactLookupEntry
import com.example.photo.engine.cloud.DirectShareTargetsEngine
import com.example.photo.engine.cloud.ShareActivityTarget
import com.example.photo.engine.cloud.ShareAppDiscovery
import com.example.photo.engine.cloud.ShareFrequencyStore
import com.example.photo.engine.db.dao.DetectedPersonInImage
import com.example.photo.util.QrMatrixEncoder
import com.example.photo.util.ShareExportEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlimpseShareEngineTest {

    @Test
    fun `ShareExportEngine deduplicates zip names, formats sizes, and covers GPS EXIF tags`() {
        val used = mutableSetOf<String>()
        assertEquals("IMG_01.jpg", ShareExportEngine.deduplicateEntryName("IMG_01.jpg", used))
        assertEquals("IMG_01_2.jpg", ShareExportEngine.deduplicateEntryName("IMG_01.jpg", used))
        assertEquals("IMG_01_3.jpg", ShareExportEngine.deduplicateEntryName("IMG_01.jpg", used))

        assertEquals("512 KB", ShareExportEngine.formatTotalBytes(512L * 1024L))
        assertEquals("14.2 MB", ShareExportEngine.formatTotalBytes((14.2 * 1024.0 * 1024.0).toLong()))

        assertTrue(ShareExportEngine.STRIPPED_EXIF_TAGS.contains(ExifInterface.TAG_GPS_LATITUDE))
        assertTrue(ShareExportEngine.STRIPPED_EXIF_TAGS.contains(ExifInterface.TAG_GPS_LONGITUDE))
        assertTrue(ShareExportEngine.STRIPPED_EXIF_TAGS.contains(ExifInterface.TAG_MODEL))
    }

    @Test
    fun `ShareAppDiscovery groups multi-activity apps and ranks by usage count and priority`() {
        val targets = listOf(
            ShareActivityTarget("com.instagram.android", "com.instagram.share.Chats", "Chats", "Instagram"),
            ShareActivityTarget("com.instagram.android", "com.instagram.share.Stories", "Stories", "Instagram"),
            ShareActivityTarget("com.whatsapp", "com.whatsapp.ContactPicker", "WhatsApp", "WhatsApp"),
            ShareActivityTarget("com.example.nexa", "com.example.nexa.ShareActivity", "NEXA", "NEXA"),
            ShareActivityTarget("org.example.notes", "org.example.notes.Save", "Notes", "Notes")
        )

        val freq = ShareFrequencyStore(FakeSharedPreferences())
        freq.recordShare("com.example.nexa")
        freq.recordShare("com.example.nexa")
        freq.recordShare("org.example.notes")

        val ranked = ShareAppDiscovery.groupAndRankTargets(
            rawTargets = targets,
            usageCounts = freq.snapshotAll(targets.map { it.packageName }.distinct())
        )

        assertEquals(4, ranked.size)
        // Highest usage score (2) first
        assertEquals("com.example.nexa", ranked[0].packageName)
        assertEquals("org.example.notes", ranked[1].packageName)
        // Remaining 0-usage sorted by priority (WhatsApp 95 > Instagram 85)
        assertEquals("com.whatsapp", ranked[2].packageName)
        assertFalse(ranked[2].hasMultipleSubTargets)
        assertEquals("com.instagram.android", ranked[3].packageName)
        assertTrue(ranked[3].hasMultipleSubTargets)
        assertEquals(listOf("Chats", "Stories"), ranked[3].targets.map { it.activityLabel })
    }

    @Test
    fun `DirectShareTargetsEngine matches AI faces to ContactsContract entries`() {
        val appGroup = ShareAppDiscovery.groupAndRankTargets(
            listOf(ShareActivityTarget("com.whatsapp", "com.whatsapp.Picker", "WhatsApp", "WhatsApp"))
        ).first()

        val detected = listOf(
            DetectedPersonInImage(10L, "Gudiya", "/cache/gudiya.jpg", "{}"),
            DetectedPersonInImage(11L, "Monika", "/cache/monika.jpg", "{}"),
            DetectedPersonInImage(12L, null, "/cache/unknown.jpg", "{}")
        )
        val contacts = listOf(
            ContactLookupEntry("Gudiya Sharma", "content://contacts/photos/10")
        )

        val targets = DirectShareTargetsEngine.matchAiFaceNamesToContacts(detected, contacts, appGroup)
        assertEquals(2, targets.size)
        assertEquals("Gudiya Sharma", targets[0].displayName)
        assertEquals("content://contacts/photos/10", targets[0].contactPhotoUri)
        assertTrue(targets[0].isAiFaceMatch)
        assertEquals("Monika", targets[1].displayName)
        assertEquals("/cache/monika.jpg", targets[1].faceAvatarPath)
    }

    @Test
    fun `QrMatrixEncoder produces valid ISO-18004 matrices with corner finder patterns`() {
        val shortQr = QrMatrixEncoder.encode("http://192.168.1.5:8080/a.jpg")
        assertEquals(25, shortQr.size)
        assertTrue(shortQr[0, 0])
        assertTrue(shortQr[6, 0])
        assertTrue(shortQr[3, 3])
        assertFalse(shortQr[1, 1])

        // Top-right and bottom-left finders also intact
        assertTrue(shortQr[shortQr.size - 1, 0])
        assertTrue(shortQr[0, shortQr.size - 1])

        val longerQr = QrMatrixEncoder.encode("http://192.168.43.100:54321/Glimpse_Share_20261209_1315.zip")
        assertTrue(longerQr.size in setOf(29, 33, 37))
    }
}
