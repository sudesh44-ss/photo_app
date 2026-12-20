package com.example.photo.engine.backup

import android.content.Intent
import android.net.TestUri
import com.example.photo.engine.development.DevelopmentRegistry
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PortableBackupAndRestoreTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun archiveContainerCodec_roundTripsPlaintextAndEncryptedWithWrongPasswordProtection() {
        val sampleJson = """{"schema_version":3,"settings":{"theme":"AMOLED"},"people_count":14}"""
            .toByteArray(Charsets.UTF_8)

        // Plaintext compressed container
        val plainContainer = ArchiveContainerCodec.packContainer(sampleJson, password = null)
        assertTrue(!ArchiveContainerCodec.isEncryptedContainer(plainContainer))
        val (unpackedPlain, wasEncPlain) = ArchiveContainerCodec.unpackContainer(plainContainer, password = null)
        assertTrue(!wasEncPlain)
        assertArrayEquals(sampleJson, unpackedPlain)

        // Encrypted XChaCha20-Poly1305 container
        val encContainer = ArchiveContainerCodec.packContainer(sampleJson, password = "glimpse-secret".toCharArray())
        assertTrue(ArchiveContainerCodec.isEncryptedContainer(encContainer))

        // Missing password must throw ArchivePasswordRequiredException
        try {
            ArchiveContainerCodec.unpackContainer(encContainer, password = null)
            fail("Expected ArchivePasswordRequiredException")
        } catch (_: ArchivePasswordRequiredException) {}

        // Wrong password must throw ArchiveInvalidPasswordException
        try {
            ArchiveContainerCodec.unpackContainer(encContainer, password = "wrong-password".toCharArray())
            fail("Expected ArchiveInvalidPasswordException")
        } catch (_: ArchiveInvalidPasswordException) {}

        // Corrupted header must throw ArchiveCorruptedException
        try {
            ArchiveContainerCodec.unpackContainer("BADHEADER12345".toByteArray(), password = null)
            fail("Expected ArchiveCorruptedException")
        } catch (_: ArchiveCorruptedException) {}

        // Correct password restores byte-identical JSON payload
        val (decrypted, wasEnc) = ArchiveContainerCodec.unpackContainer(encContainer, password = "glimpse-secret".toCharArray())
        assertTrue(wasEnc)
        assertArrayEquals(sampleJson, decrypted)
    }

    @Test
    fun backupCategoryStats_updatesEstimatedBytesDynamicallyWithSelectionToggles() {
        val stats = BackupCategoryStats(
            settingsKeysCount = 42,
            peopleCount = 12,
            faceLinksCount = 85,
            analyzedMediaCount = 1200,
            ocrCount = 480,
            placesCount = 210,
            cloudLinksCount = 5,
            settingsEstimatedBytes = 15_000L,
            peopleEstimatedBytes = 250_000L,
            aiEstimatedBytes = 600_000L,
            cloudEstimatedBytes = 12_000L
        )

        val allSelected = stats.totalEstimatedBytes(GlimpseBackupSelection())
        val settingsOnly = stats.totalEstimatedBytes(
            GlimpseBackupSelection(
                includeSettings = true,
                includePeopleAndFaces = false,
                includeAiAndPlacesIndex = false,
                includeCloudAndTakeoutLinks = false
            )
        )
        assertTrue(allSelected > settingsOnly)
        assertEquals(1024L + 15_000L, settingsOnly)
    }

    @Test
    fun smartMediaSignatureMatcher_relinksByCompositeKeyAndMovedPartialHashFallback() {
        val movedFile = tempFolder.newFile("IMG_9981.jpg").apply {
            writeBytes(ByteArray(12_000) { idx -> (idx * 31 % 251).toByte() })
        }
        val movedPartialHash = SmartMediaSignatureMatcher.computePartialFileSignature(movedFile.absolutePath)
        assertNotNull(movedPartialHash)

        val candidates = listOf(
            MediaSignatureCandidate(
                id = 501L,
                relativePath = "DCIM/Camera/",
                displayName = "IMG_20261215.jpg",
                filePath = "",
                sizeBytes = 2_450_112L,
                dateTakenMs = 1_765_000_000_000L
            ),
            MediaSignatureCandidate(
                id = 777L,
                relativePath = "Pictures/MovedTrip/",
                displayName = "RENAMED_AFTER_MOVE.jpg",
                filePath = movedFile.absolutePath,
                sizeBytes = movedFile.length(),
                dateTakenMs = 1_765_100_000_000L
            )
        )
        val matcher = SmartMediaSignatureMatcher(candidates)

        // Exact (RELATIVE_PATH + DISPLAY_NAME + SIZE + DATE_TAKEN) match
        val exactMatch = matcher.resolve(
            relativePath = "DCIM/Camera",
            displayName = "img_20261215.jpg",
            sizeBytes = 2_450_112L,
            dateTakenMs = 1_765_000_000_000L
        )
        assertEquals(501L, exactMatch?.id)

        // Moved & renamed file matched cleanly via partial 4KB head+tail hash fallback
        val movedMatch = matcher.resolve(
            relativePath = "DCIM/OldFolder/",
            displayName = "IMG_9981_OLD.jpg",
            sizeBytes = movedFile.length(),
            dateTakenMs = 1_760_000_000_000L,
            partialHash = movedPartialHash
        )
        assertEquals(777L, movedMatch?.id)

        // Unmatched unknown item returns null
        assertNull(
            matcher.resolve(
                relativePath = "Download/",
                displayName = "missing.png",
                sizeBytes = 999L,
                dateTakenMs = 1234L
            )
        )
    }

    @Test
    fun defaultBackupFilename_matchesGlimpseBackupPattern() {
        val name = ArchiveContainerCodec.defaultBackupFilename(1_765_800_000_000L)
        assertTrue(name.startsWith("Glimpse_Backup_"))
        assertTrue(name.endsWith(".glimpsebackup"))
    }

    @Test
    fun backupShareHelper_buildsSendIntentWithStreamAndReadGrant() {
        val mockUri = TestUri("content://com.example.photo.fileprovider/shared_backups/Glimpse_Backup_20261216.glimpsebackup")
        val spec = BackupShareHelper.buildShareBackupIntentSpec(
            shareUri = mockUri,
            fileName = "Glimpse_Backup_20261216.glimpsebackup"
        )
        assertEquals(Intent.ACTION_SEND, spec.action)
        assertEquals(BackupShareHelper.BACKUP_MIME_TYPE, spec.mimeType)
        assertEquals("Glimpse_Backup_20261216.glimpsebackup", spec.fileName)
        assertTrue((spec.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
        assertNotNull(BackupShareHelper.buildShareBackupSendIntent(mockUri, "Glimpse_Backup_20261216.glimpsebackup"))
    }

    @Test
    fun developmentRegistry_containsV8380AndV8400Additions() {
        val versions = DevelopmentRegistry.recentAdditions.map { it.version }.toSet()
        assertTrue("v8.38.0" in versions)
        assertTrue("v8.40.0" in versions)
    }
}
