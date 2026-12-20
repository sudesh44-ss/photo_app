package com.example.photo

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.photo.data.SidebarEdgeSide
import com.example.photo.data.SmartSidebarConfig
import com.example.photo.data.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SmartSidebarConfigTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun sidebarPreferencesPersistAndClampRanges() = runBlocking {
        val prefsFile = File(tempFolder.root, "sidebar_prefs.preferences_pb")
        val job = Job()
        val scope = CoroutineScope(job + Dispatchers.IO)
        val ds = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { prefsFile }
        )
        val repo = UserPreferencesRepository(ds)

        val defaults = repo.getSmartSidebarConfig()
        assertFalse(defaults.isEnabled)
        assertTrue(defaults.showRecentScreenshots)
        assertTrue(defaults.autoHideInFullscreen)
        assertEquals(0.45f, defaults.idleOpacity, 0.001f)
        assertEquals(SidebarEdgeSide.RIGHT, defaults.edgeSide)

        repo.setSmartSidebarEnabled(true)
        repo.setSmartSidebarShowRecents(false)
        repo.setSmartSidebarAutoHideFullscreen(false)
        repo.setSmartSidebarIdleOpacity(0.02f) // should clamp to 0.15f
        repo.setSmartSidebarEdgeSide(SidebarEdgeSide.LEFT)
        repo.setSmartSidebarVerticalPosition(0.99f) // should clamp to 0.85f

        val updated = repo.getSmartSidebarConfig()
        assertTrue(updated.isEnabled)
        assertFalse(updated.showRecentScreenshots)
        assertFalse(updated.autoHideInFullscreen)
        assertEquals(SmartSidebarConfig.MIN_IDLE_OPACITY, updated.idleOpacity, 0.001f)
        assertEquals(15, updated.idleOpacityPercent)
        assertEquals(SidebarEdgeSide.LEFT, updated.edgeSide)
        assertEquals(SmartSidebarConfig.MAX_VERTICAL_FRACTION, updated.verticalPositionFraction, 0.001f)

        repo.setSmartSidebarIdleOpacity(1.5f) // should clamp to 0.95f
        assertEquals(SmartSidebarConfig.MAX_IDLE_OPACITY, repo.getSmartSidebarConfig().idleOpacity, 0.001f)
        assertEquals(95, repo.getSmartSidebarConfig().idleOpacityPercent)

        job.cancelAndJoin()
        delay(50)
    }
}
