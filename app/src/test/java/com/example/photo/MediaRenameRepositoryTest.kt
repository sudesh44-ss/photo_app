package com.example.photo

import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.engine.ingestion.MediaRenameRepository
import com.example.photo.engine.ingestion.RenameValidationResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaRenameRepositoryTest {

    @Test
    fun splitFilename_handlesExtensionStemAndExtensionlessNames() {
        val jpg = MediaRenameRepository.splitFilename("IMG_20260913.jpg")
        assertEquals("IMG_20260913", jpg.baseName)
        assertEquals(".jpg", jpg.extensionWithDot)
        assertEquals("jpg", jpg.extensionWithoutDot)

        val mp4 = MediaRenameRepository.splitFilename("clip.backup.final.mp4")
        assertEquals("clip.backup.final", mp4.baseName)
        assertEquals(".mp4", mp4.extensionWithDot)

        val noExt = MediaRenameRepository.splitFilename("README")
        assertEquals("README", noExt.baseName)
        assertEquals("", noExt.extensionWithDot)
    }

    @Test
    fun validateRenameInput_rejectsBlankAndIllegalCharacters() {
        val blank = MediaRenameRepository.validateRenameInput(
            currentFilename = "IMG_01.jpg",
            draftBaseName = "   "
        )
        assertTrue(blank is RenameValidationResult.Invalid)

        listOf("a/b", "a\\b", "a:b", "a*b", "a?b", "a\"b", "a<b", "a>b", "a|b").forEach { bad ->
            assertTrue(MediaRenameRepository.containsIllegalCharacters(bad))
            val res = MediaRenameRepository.validateRenameInput(
                currentFilename = "video_01.mp4",
                draftBaseName = bad
            )
            assertTrue("Expected Invalid for $bad", res is RenameValidationResult.Invalid)
        }
    }

    @Test
    fun validateRenameInput_blocksCaseInsensitiveSiblingDuplicateInSameFolder() {
        val siblings = setOf("Vacation_Cover.jpg", "IMG_02.jpg", "Notes.txt")
        val conflict = MediaRenameRepository.validateRenameInput(
            currentFilename = "IMG_01.jpg",
            draftBaseName = "vacation_cover",
            existingSiblingNamesInFolder = siblings
        )
        assertTrue(conflict is RenameValidationResult.Invalid)
        assertTrue(
            (conflict as RenameValidationResult.Invalid).errorMessage.contains("already exists", ignoreCase = true)
        )
    }

    @Test
    fun validateRenameInput_preservesOriginalExtensionWithoutDoubling() {
        val normal = MediaRenameRepository.validateRenameInput(
            currentFilename = "receipt_2026.png",
            draftBaseName = "Tax_Receipt_March",
            existingSiblingNamesInFolder = setOf("other.png")
        )
        assertTrue(normal is RenameValidationResult.Valid)
        val valid = normal as RenameValidationResult.Valid
        assertEquals("Tax_Receipt_March", valid.cleanedBaseName)
        assertEquals("Tax_Receipt_March.png", valid.newFullFilename)

        val typedExt = MediaRenameRepository.validateRenameInput(
            currentFilename = "movie.mp4",
            draftBaseName = "Goa_Trip.MP4"
        )
        assertTrue(typedExt is RenameValidationResult.Valid)
        assertEquals("Goa_Trip", (typedExt as RenameValidationResult.Valid).cleanedBaseName)
        assertEquals("Goa_Trip.mp4", typedExt.newFullFilename)
    }

    @Test
    fun computeUpdatedFilePath_swapsOnlyFilenameSegment() {
        val updated = MediaRenameRepository.computeUpdatedFilePath(
            oldFilePath = "/storage/emulated/0/DCIM/Camera/VID_001.mp4",
            oldFilename = "VID_001.mp4",
            newFilename = "Birthday_Clip.mp4"
        )
        assertFalse(updated.isNullOrBlank())
        assertTrue(updated!!.endsWith("Birthday_Clip.mp4"))
        assertTrue(updated.contains("Camera"))
    }

    @Test
    fun developmentRegistry_registersPhotoAndVideoRenameAddition() {
        assertTrue(
            DevelopmentRegistry.recentAdditions.any {
                it.version == "v6.2.0" && it.title.contains("Photo & Video Rename", ignoreCase = true)
            }
        )
    }
}
