package com.example.photo.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GalleryPreferencesRepositoryTest {

    @Test
    fun defaultValuesMatchAllSixScreensSpec() {
        val defaults = GalleryDisplaySettings()
        // 1. Photos view
        assertTrue(defaults.stackSimilarPhotos)
        assertTrue(defaults.showDatesInGrid)
        assertTrue(defaults.featurePhotos)
        assertTrue(defaults.showShimmer)
        assertTrue(defaults.showMotionPreview)
        assertTrue(defaults.showContentFromOtherApps)
        assertFalse(defaults.onlyShowBackedUpContent)
        assertFalse(defaults.hideClutterFromOtherApps)
        assertTrue(defaults.disabledOtherAppFolders.isEmpty())
        // 2. Photo grid playback
        assertTrue(defaults.gridAutoPlayVideos)
        assertTrue(defaults.gridAutoPlayMotionPhotos)
        // 3. Memories
        assertTrue(defaults.memoriesBackgroundMusic)
        assertTrue(defaults.hiddenMemoryDateRanges.isEmpty())
        // 4. Memory types
        assertTrue(defaults.memoryTypeTimeBased)
        assertTrue(defaults.memoryTypeThemed)
        assertTrue(defaults.memoryTypeInteractive)
        // 5. Creations
        assertTrue(defaults.creationAnimations)
        assertTrue(defaults.creationCinematics)
        assertTrue(defaults.creationCollages)
        assertTrue(defaults.creationColorPops)
        assertTrue(defaults.creationRemix)
        assertTrue(defaults.creationStylizedPhotos)
        // 6. Organize your outfits (default false)
        assertFalse(defaults.organizeOutfitsEnabled)
        assertEquals("glimpse_gallery_display_prefs", GalleryPreferencesRepository.PREFS_NAME)
    }
}
