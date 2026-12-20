package com.example.photo

import android.os.Build
import com.example.photo.engine.cloud.ShareTargetRepository
import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.engine.storage.MediaStorageManager
import com.example.photo.engine.viewer.SuperDocPreset
import com.example.photo.engine.viewer.SystemFolderBrowser
import com.example.photo.ui.components.parseGlassToastParts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaStoragePermissionAndLatencyTest {

    @Test
    fun `one time all files prompt shows only once on Android 11 plus when not yet granted`() {
        assertTrue(
            MediaStorageManager.shouldShowOneTimeAllFilesPrompt(
                hasPromptedBefore = false,
                allFilesGranted = false,
                sdkInt = Build.VERSION_CODES.R
            )
        )
        assertFalse(
            MediaStorageManager.shouldShowOneTimeAllFilesPrompt(
                hasPromptedBefore = true,
                allFilesGranted = false,
                sdkInt = Build.VERSION_CODES.R
            )
        )
        assertFalse(
            MediaStorageManager.shouldShowOneTimeAllFilesPrompt(
                hasPromptedBefore = false,
                allFilesGranted = true,
                sdkInt = Build.VERSION_CODES.R
            )
        )
        assertFalse(
            MediaStorageManager.shouldShowOneTimeAllFilesPrompt(
                hasPromptedBefore = false,
                allFilesGranted = false,
                sdkInt = Build.VERSION_CODES.Q
            )
        )
    }

    @Test
    fun `hasAllFilesAccess respects SDK gate and injected manager state`() {
        assertTrue(MediaStorageManager.hasAllFilesAccess(sdkInt = Build.VERSION_CODES.Q) { false })
        assertFalse(MediaStorageManager.hasAllFilesAccess(sdkInt = Build.VERSION_CODES.R) { false })
        assertTrue(MediaStorageManager.hasAllFilesAccess(sdkInt = Build.VERSION_CODES.R) { true })
    }

    @Test
    fun `glass toast parser splits title and path subtitle cleanly`() {
        assertEquals(
            "Saved PDF" to "Documents/Glimpse_Exports/akp_123.pdf",
            parseGlassToastParts("Saved akp_123.pdf to Documents/Glimpse_Exports")
        )
        assertEquals(
            "Saved PPTX" to "Download/Slides/deck.pptx",
            parseGlassToastParts("Saved deck.pptx to Download/Slides")
        )
        assertEquals(
            "Watermark Applied" to "Pictures/Glimpse_Watermarked",
            parseGlassToastParts("Watermarked copy saved to Pictures/Glimpse_Watermarked")
        )
        assertEquals(
            "Renamed" to "akp_clean.jpg",
            parseGlassToastParts("Renamed to akp_clean.jpg")
        )
        assertEquals(
            "Moved to Hidden Vault" to "Secured out of public gallery",
            parseGlassToastParts("Photo moved to Hidden Vault")
        )
        assertEquals(
            "Moved to Archive" to "Hidden from main timeline",
            parseGlassToastParts("Moved to Archive")
        )
        assertEquals(
            "Emergency ICE Tagged" to "Accessible while Safe-View locked",
            parseGlassToastParts("Tagged as Emergency ICE Card")
        )
    }

    @Test
    fun `export filename helper supports both pdf and pptx cleanly`() {
        assertEquals("akp_deck", SystemFolderBrowser.sanitizeExportBaseName("akp_deck.PPTX", "pptx"))
        assertEquals("akp_deck.pptx", SystemFolderBrowser.ensureExportFileName("akp_deck.pptx", "pptx"))
        assertEquals("akp_doc.pdf", SystemFolderBrowser.ensureExportFileName("akp_doc", "pdf"))
    }

    @Test
    fun `development registry documents v8_72 through v8_75 additions`() {
        assertTrue(
            DevelopmentRegistry.recentAdditions.any {
                it.version == "v8.72.0" && it.title.contains("One-Time All-Files Permission", ignoreCase = true)
            }
        )
        assertTrue(
            DevelopmentRegistry.recentAdditions.any {
                it.version == "v8.73.0" && it.title.contains("Moved Photo Viewer Lock Action", ignoreCase = true)
            }
        )
        assertTrue(
            DevelopmentRegistry.recentAdditions.any {
                it.version == "v8.74.0" && it.title.contains("Floating Toast Pill", ignoreCase = true)
            }
        )
        assertTrue(
            DevelopmentRegistry.recentAdditions.any {
                it.version == "v8.75.0" && it.title.contains("Watermark Studio", ignoreCase = true)
            }
        )
        assertTrue(
            DevelopmentRegistry.recentAdditions.any {
                it.version == "v8.76.0" && it.title.contains("Super Documents", ignoreCase = true)
            }
        )
        assertTrue(
            DevelopmentRegistry.recentAdditions.any {
                it.version == "v8.77.0" && it.title.contains("Smart Categories", ignoreCase = true)
            }
        )
        assertTrue(
            DevelopmentRegistry.recentAdditions.any {
                it.version == "v8.78.0" && it.title.contains("Photo Hide", ignoreCase = true)
            }
        )
        assertTrue(
            DevelopmentRegistry.recentAdditions.any {
                it.version == "v8.79.0" && it.title.contains("Emergency ICE", ignoreCase = true)
            }
        )
        assertTrue(
            DevelopmentRegistry.recentAdditions.any {
                it.version == "v8.80.0" && it.title.contains("Share Sheet", ignoreCase = true)
            }
        )
        assertTrue(
            DevelopmentRegistry.recentAdditions.any {
                it.version == "v8.81.0" && it.title.contains("Momentary Quick-Zoom", ignoreCase = true)
            }
        )
        assertEquals("image/*_false", ShareTargetRepository.cacheKey("image/jpeg", isMultiple = false))
        assertEquals("video/*_true", ShareTargetRepository.cacheKey("video/mp4", isMultiple = true))
        assertEquals(3, SuperDocPreset.entries.size)
    }
}
