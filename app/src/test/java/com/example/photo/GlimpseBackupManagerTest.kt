package com.example.photo

import android.net.Uri
import com.example.photo.data.BackedUpCategoryRecord
import com.example.photo.data.BackedUpCollectionRecord
import com.example.photo.data.BackedUpItemMetadataRecord
import com.example.photo.data.BackedUpPersonRecord
import com.example.photo.data.BackedUpPreferencesRecord
import com.example.photo.data.BackupSnapshot
import com.example.photo.data.ExternalBackupSummary
import com.example.photo.data.GlimpseBackupManager
import com.example.photo.data.PortableMediaKey
import com.example.photo.engine.ai.FaceGender
import com.example.photo.engine.db.dao.MemoryPreference
import com.example.photo.model.ScreenshotItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GlimpseBackupManagerTest {

    @Test
    fun `snapshot json round-trips named people sort order collections tags and preferences`() {
        val emb = floatArrayOf(0.6f, 0.8f, 0.0f)
        val snapshot = BackupSnapshot(
            schemaVersion = BackupSnapshot.CURRENT_SCHEMA_VERSION,
            timestampMs = 1_765_400_000_000L,
            appVersion = "2.0.0",
            people = listOf(
                BackedUpPersonRecord(
                    name = "Sudesh",
                    gender = FaceGender.MALE,
                    isGenderManualOverride = true,
                    customSortOrder = 0,
                    isHidden = false,
                    hideFromMemories = false,
                    memoryPreference = MemoryPreference.SHOW_MORE,
                    customFeatureMediaUri = "content://media/external/images/media/42",
                    createdAt = 1_700_000_000_000L,
                    embedding = emb,
                    mediaKeys = listOf(
                        PortableMediaKey(
                            imageId = 42L,
                            filename = "IMG_20260101_120000.jpg",
                            sizeBytes = 2_450_000L,
                            dateTakenMs = 1_760_000_000_000L
                        )
                    )
                ),
                BackedUpPersonRecord(
                    name = "Priya",
                    gender = FaceGender.FEMALE,
                    isGenderManualOverride = false,
                    customSortOrder = 1,
                    isHidden = true,
                    hideFromMemories = true,
                    memoryPreference = MemoryPreference.BLOCKED,
                    createdAt = 1_700_123_456_000L,
                    embedding = floatArrayOf(0f, 1f, 0f),
                    mediaKeys = emptyList()
                )
            ),
            categories = listOf(
                BackedUpCategoryRecord(
                    id = "cat_user_travel",
                    name = "Travel Docs",
                    iconName = "flight",
                    colorHex = "#3B82F6",
                    isUserCreated = true,
                    createdAt = 1_760_100_000_000L
                )
            ),
            collections = listOf(
                BackedUpCollectionRecord(
                    id = "col_trip",
                    name = "Goa 2026",
                    description = "Beach memories",
                    isPinned = true,
                    createdAt = 1_760_200_000_000L,
                    updatedAt = 1_760_300_000_000L,
                    mediaKeys = listOf(
                        PortableMediaKey(42L, "IMG_20260101_120000.jpg", 2_450_000L, 1_760_000_000_000L)
                    )
                )
            ),
            itemMetadata = listOf(
                BackedUpItemMetadataRecord(
                    mediaKey = PortableMediaKey(42L, "IMG_20260101_120000.jpg", 2_450_000L, 1_760_000_000_000L),
                    isFavorite = true,
                    categoryId = "cat_user_travel",
                    tags = listOf("passport", "goa")
                )
            ),
            preferences = BackedUpPreferencesRecord(
                themeMode = "AMOLED",
                gridColumns = 4,
                batterySaverMode = true,
                shakeToArrangePeople = true,
                peopleAvatarScaleFraction = 0.75f,
                videoAutoplayEnabled = false
            )
        )

        val jsonText = GlimpseBackupManager.serializeSnapshotJson(snapshot)
        val parsed = GlimpseBackupManager.parseSnapshotJson(jsonText)
        assertNotNull(parsed)
        parsed!!

        assertEquals(2, parsed.schemaVersion)
        assertEquals(1_765_400_000_000L, parsed.timestampMs)
        assertEquals(2, parsed.people.size)
        assertEquals("Sudesh", parsed.people[0].name)
        assertEquals(FaceGender.MALE, parsed.people[0].gender)
        assertTrue(parsed.people[0].isGenderManualOverride)
        assertEquals(0, parsed.people[0].customSortOrder)
        assertEquals(MemoryPreference.SHOW_MORE, parsed.people[0].memoryPreference)
        assertEquals(1_700_000_000_000L, parsed.people[0].createdAt)
        assertEquals(3, parsed.people[0].embedding.size)
        assertEquals(0.6f, parsed.people[0].embedding[0], 0.001f)
        assertEquals("IMG_20260101_120000.jpg", parsed.people[0].mediaKeys.single().filename)

        assertTrue(parsed.people[1].isHidden)
        assertEquals(MemoryPreference.BLOCKED, parsed.people[1].memoryPreference)

        assertEquals("cat_user_travel", parsed.categories.single().id)
        assertTrue(parsed.categories.single().isUserCreated)
        assertEquals("Goa 2026", parsed.collections.single().name)
        assertTrue(parsed.collections.single().isPinned)
        assertEquals(listOf("passport", "goa"), parsed.itemMetadata.single().tags)
        assertEquals("AMOLED", parsed.preferences?.themeMode)
        assertEquals(4, parsed.preferences?.gridColumns)
        assertEquals(true, parsed.preferences?.shakeToArrangePeople)
        assertEquals(0.75f, parsed.preferences?.peopleAvatarScaleFraction ?: 0f, 0.001f)
    }

    private fun allocateTestItem(
        id: Long,
        filename: String,
        sizeBytes: Long,
        dateAdded: Long
    ): ScreenshotItem {
        val unsafeField = sun.misc.Unsafe::class.java.getDeclaredField("theUnsafe")
        unsafeField.isAccessible = true
        val unsafe = unsafeField.get(null) as sun.misc.Unsafe
        val item = unsafe.allocateInstance(ScreenshotItem::class.java) as ScreenshotItem
        fun setField(name: String, value: Any?) {
            val field = ScreenshotItem::class.java.getDeclaredField(name)
            field.isAccessible = true
            field.set(item, value)
        }
        setField("id", id)
        setField("uri", Uri.EMPTY)
        setField("filePath", "/storage/emulated/0/Pictures/$filename")
        setField("filename", filename)
        setField("sizeBytes", sizeBytes)
        setField("dateAdded", dateAdded)
        setField("dateModified", dateAdded)
        return item
    }

    @Test
    fun `portable media lookup resolves shifted MediaStore ids by filename and size`() {
        val localItems = listOf(
            allocateTestItem(
                id = 9001L,
                filename = "IMG_20260101_120000.jpg",
                sizeBytes = 2_450_000L,
                dateAdded = 1_760_000_000_000L
            ),
            allocateTestItem(
                id = 9002L,
                filename = "Screenshot_unique.png",
                sizeBytes = 320_000L,
                dateAdded = 1_760_000_100_000L
            )
        )

        val index = GlimpseBackupManager.MediaLookupIndex(localItems)

        // Old uninstall had MediaStore ID 42, fresh install assigned ID 9001 -> resolves via filename + sizeBytes
        val shiftedKey = PortableMediaKey(
            imageId = 42L,
            filename = "IMG_20260101_120000.jpg",
            sizeBytes = 2_450_000L
        )
        assertEquals(9001L, index.resolve(shiftedKey)?.id)

        // Unique filename match when size is 0
        val nameOnlyKey = PortableMediaKey(
            imageId = 55L,
            filename = "Screenshot_unique.png",
            sizeBytes = 0L
        )
        assertEquals(9002L, index.resolve(nameOnlyKey)?.id)

        // Missing file returns null safely
        assertNull(index.resolve(PortableMediaKey(777L, "does_not_exist.jpg", 1234L)))
    }

    @Test
    fun `reinstall restore banner appears only before named people exist and stops after dismissal`() {
        val validSummary = ExternalBackupSummary(
            exists = true,
            sizeBytes = 64_000L,
            timestampMs = 1_765_400_000_000L,
            formattedDate = "Dec 10, 2026 · 4:50 PM",
            namedPeopleCount = 5,
            customCollectionsCount = 2
        )

        assertTrue(
            GlimpseBackupManager.shouldShowReinstallRestorePrompt(
                hasAnyNamedPeople = false,
                isDismissed = false,
                externalSummary = validSummary
            )
        )
        assertFalse(
            GlimpseBackupManager.shouldShowReinstallRestorePrompt(
                hasAnyNamedPeople = true,
                isDismissed = false,
                externalSummary = validSummary
            )
        )
        assertFalse(
            GlimpseBackupManager.shouldShowReinstallRestorePrompt(
                hasAnyNamedPeople = false,
                isDismissed = true,
                externalSummary = validSummary
            )
        )
        assertFalse(
            GlimpseBackupManager.shouldShowReinstallRestorePrompt(
                hasAnyNamedPeople = false,
                isDismissed = false,
                externalSummary = ExternalBackupSummary(exists = true, namedPeopleCount = 0, customCollectionsCount = 0)
            )
        )
    }
}
