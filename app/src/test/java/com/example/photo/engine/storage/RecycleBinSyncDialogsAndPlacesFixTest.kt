package com.example.photo.engine.storage

import androidx.compose.ui.graphics.Color
import com.example.photo.engine.db.dao.PlaceCacheDao
import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.engine.location.ExtractedGpsMetadata
import com.example.photo.engine.location.PlaceGeocoderRepository
import com.example.photo.ui.components.GlimpseGlassTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecycleBinSyncDialogsAndPlacesFixTest {

    @Test
    fun systemTrashRepository_reconciliationPlanDetectsOrphansExternalTrashAndRestore() {
        val plan = SystemTrashRepository.computeReconciliationPlan(
            localActiveIds = setOf(1L, 2L, 3L, 4L),
            localRecycledIds = setOf(10L, 11L, 12L),
            localHiddenOrVaultIds = setOf(4L), // private vault files removed from MediaStore are excluded
            liveAllIds = setOf(1L, 2L, 10L, 12L, 500L), // 3L & 11L permanently deleted externally; 500L trashed by Vivo
            liveActiveIds = setOf(1L, 10L), // 10L restored externally in Vivo Gallery
            liveTrashedIds = setOf(2L, 12L, 500L) // 2L trashed externally in Vivo Gallery
        )

        assertEquals(setOf(3L, 11L), plan.orphanedIdsToPurge)
        assertEquals(setOf(2L), plan.externallyTrashedIds)
        assertEquals(setOf(10L), plan.externallyRestoredIds)
        assertTrue(plan.hasChanges)
    }

    @Test
    fun systemTrashRepository_computesDaysRemainingFromOsDateExpires() {
        val now = 1_760_000_000_000L
        val fifteenDaysLater = now + 15L * SystemTrashRepository.ONE_DAY_MS
        assertEquals(15, SystemTrashRepository.computeDaysRemaining(fifteenDaysLater, null, now))

        val expired = now - 10_000L
        assertEquals(0, SystemTrashRepository.computeDaysRemaining(expired, null, now))
    }

    @Test
    fun glimpseGlassTokens_enforcesHighContrastDialogBackingAndScrims() {
        assertTrue(GlimpseGlassTokens.dialogContainerColor(isDark = true).alpha >= 0.94f)
        assertTrue(GlimpseGlassTokens.dialogContainerColor(isDark = false).alpha >= 0.95f)
        assertEquals(48, GlimpseGlassTokens.WINDOW_BLUR_RADIUS_PX)
        assertTrue(GlimpseGlassTokens.dialogScrimColor(isDark = true).alpha >= 0.70f)
        assertTrue(GlimpseGlassTokens.dialogScrimColor(isDark = false).alpha >= 0.45f)
        assertEquals(Color.White.copy(alpha = 0.07f), GlimpseGlassTokens.DarkInputContainer)
    }

    @Test
    fun placesSpatialBucketing_groupsNearbyCoordsAndRejectsNullIsland() {
        val bucketA = PlaceCacheDao.computePlaceBucketKey(23.301, 81.362)
        val bucketB = PlaceCacheDao.computePlaceBucketKey(23.314, 81.369)
        assertEquals(bucketA, bucketB) // ~1.5 km apart snaps inside the 0.05-deg (~5 km) grid cell

        val formatted = PlaceGeocoderRepository.formatCoordinateClusterLabel(23.304, 81.362)
        assertEquals("23.30° N, 81.36° E", formatted)

        assertFalse(ExtractedGpsMetadata.isValidGpsCoordinate(0.0, 0.0))
        assertTrue(ExtractedGpsMetadata.isValidGpsCoordinate(23.30, 81.36))
    }

    @Test
    fun developmentRegistry_containsLatestRecycleBinDialogAndPlacesEntries() {
        val versions = DevelopmentRegistry.recentAdditions.map { it.version }.toSet()
        assertTrue(versions.containsAll(listOf("v8.32.0", "v8.33.0", "v8.34.0")))
    }
}
