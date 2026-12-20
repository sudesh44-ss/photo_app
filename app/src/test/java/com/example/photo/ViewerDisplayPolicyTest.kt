package com.example.photo

import android.content.pm.ActivityInfo
import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.engine.viewer.ViewerDisplayPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ViewerDisplayPolicyTest {

    @Test
    fun `keep screen on applies strictly when toggle enabled and active item is a photo`() {
        assertTrue(
            ViewerDisplayPolicy.shouldKeepScreenOn(
                keepScreenOnEnabled = true,
                isViewingPhoto = true
            )
        )
        assertFalse(
            ViewerDisplayPolicy.shouldKeepScreenOn(
                keepScreenOnEnabled = false,
                isViewingPhoto = true
            )
        )
        assertFalse(
            ViewerDisplayPolicy.shouldKeepScreenOn(
                keepScreenOnEnabled = true,
                isViewingPhoto = false
            )
        )
        assertFalse(ViewerDisplayPolicy.applyWakeLock(activity = null, shouldKeepOn = true))
    }

    @Test
    fun `auto-rotate resolves sensor orientation for photos and preserves host orientation otherwise`() {
        val portrait = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT

        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_SENSOR,
            ViewerDisplayPolicy.resolveRequestedOrientation(
                autoRotateEnabled = true,
                isViewingPhoto = true,
                previousOrientation = portrait
            )
        )
        assertEquals(
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED,
            ViewerDisplayPolicy.resolveRequestedOrientation(
                autoRotateEnabled = false,
                isViewingPhoto = true,
                previousOrientation = portrait
            )
        )
        assertEquals(
            portrait,
            ViewerDisplayPolicy.resolveRequestedOrientation(
                autoRotateEnabled = true,
                isViewingPhoto = false,
                previousOrientation = portrait
            )
        )
    }

    @Test
    fun `development registry includes viewer display controls entry`() {
        val entry = DevelopmentRegistry.recentAdditions.firstOrNull { it.version == "v8.20.0" }
        assertNotNull(entry)
        assertTrue(entry!!.title.contains("Keep Screen On"))
        assertTrue(entry.title.contains("Auto-Rotate"))
    }
}
