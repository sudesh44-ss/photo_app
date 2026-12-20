package com.example.photo.engine.ai

import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.ui.screens.viewer.TripleTapGestureDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TripleTapPromptDispatcherTest {

    @Test
    fun `isTripleTapAllowed enforces visited-once intro, toggle, API key, unlock, and media type gates`() {
        // Never opened Prompt Studio -> blocked even if everything else is true
        assertFalse(
            TripleTapPromptDispatcher.isTripleTapAllowed(
                hasSeenPromptStudioIntro = false,
                isTripleTapSettingEnabled = true,
                hasConfiguredApiKey = true,
                isSafeViewLocked = false
            )
        )
        // Setting disabled -> blocked
        assertFalse(
            TripleTapPromptDispatcher.isTripleTapAllowed(
                hasSeenPromptStudioIntro = true,
                isTripleTapSettingEnabled = false,
                hasConfiguredApiKey = true,
                isSafeViewLocked = false
            )
        )
        // Missing API key -> blocked
        assertFalse(
            TripleTapPromptDispatcher.isTripleTapAllowed(
                hasSeenPromptStudioIntro = true,
                isTripleTapSettingEnabled = true,
                hasConfiguredApiKey = false,
                isSafeViewLocked = false
            )
        )
        // Safe-View lock active -> blocked
        assertFalse(
            TripleTapPromptDispatcher.isTripleTapAllowed(
                hasSeenPromptStudioIntro = true,
                isTripleTapSettingEnabled = true,
                hasConfiguredApiKey = true,
                isSafeViewLocked = true
            )
        )
        // Video or Recycled -> blocked
        assertFalse(
            TripleTapPromptDispatcher.isTripleTapAllowed(
                hasSeenPromptStudioIntro = true,
                isTripleTapSettingEnabled = true,
                hasConfiguredApiKey = true,
                isSafeViewLocked = false,
                isVideo = true
            )
        )
        assertFalse(
            TripleTapPromptDispatcher.isTripleTapAllowed(
                hasSeenPromptStudioIntro = true,
                isTripleTapSettingEnabled = true,
                hasConfiguredApiKey = true,
                isSafeViewLocked = false,
                isRecycled = true
            )
        )

        // All gates satisfied -> allowed
        assertTrue(
            TripleTapPromptDispatcher.isTripleTapAllowed(
                hasSeenPromptStudioIntro = true,
                isTripleTapSettingEnabled = true,
                hasConfiguredApiKey = true,
                isSafeViewLocked = false
            )
        )
    }

    @Test
    fun `gesture constants match 260ms multi-tap disambiguation and registry documents shortcut`() {
        assertEquals(260L, TripleTapGestureDefaults.MULTI_TAP_WINDOW_MS)
        val hasEntry = DevelopmentRegistry.recentAdditions.any {
            it.title.contains("Triple-Tap Quick-Send", ignoreCase = true)
        }
        assertTrue(hasEntry)
    }
}
