package com.example.photo

import com.example.photo.engine.performance.UiInteractionMonitor
import com.example.photo.navigation.NavigationDebounceGuard
import com.example.photo.navigation.Screen
import com.example.photo.ui.components.FrostedGlassStyleConfig
import com.example.photo.util.AppImageLoader
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PerformanceOptimizationTest {

    @Before
    fun setUp() {
        UiInteractionMonitor.clearAll()
    }

    @After
    fun tearDown() {
        UiInteractionMonitor.clearAll()
    }

    @Test
    fun `UiInteractionMonitor tracks concurrent scroll sources safely and yields when active`() = runBlocking {
        assertFalse(UiInteractionMonitor.isUserInteracting.value)

        UiInteractionMonitor.setSourceActive("screenshot_grid", true)
        UiInteractionMonitor.setSourceActive("viewer_horizontal_pager", true)
        assertTrue(UiInteractionMonitor.isUserInteracting.value)

        UiInteractionMonitor.setSourceActive("screenshot_grid", false)
        assertTrue(UiInteractionMonitor.isUserInteracting.value)

        val yieldJob = async {
            UiInteractionMonitor.throttleIfUserInteracting(yieldDelayMs = 40L)
        }
        delay(25L)
        UiInteractionMonitor.setSourceActive("viewer_horizontal_pager", false)
        val yieldedMs = yieldJob.await()

        assertFalse(UiInteractionMonitor.isUserInteracting.value)
        assertTrue(yieldedMs >= 40L)
        assertEquals(0L, UiInteractionMonitor.throttleIfUserInteracting(yieldDelayMs = 40L))
    }

    @Test
    fun `NavigationDebounceGuard blocks rapid double taps within 350ms and allows after cooldown`() {
        var now = 1_000L
        val guard = NavigationDebounceGuard(
            debounceWindowMs = 350L,
            clockMs = { now }
        )

        val target = Screen.HiddenVideos
        assertTrue(guard.shouldAllowNavigation(target))

        now += 120L
        assertFalse(guard.shouldAllowNavigation(target))
        assertFalse(guard.shouldAllowNavigation(Screen.Settings))

        now += 120L
        assertFalse(guard.shouldAllowNavigation(target))
        assertTrue(guard.shouldAllowNavigation(Screen.Settings))

        now += 400L
        assertTrue(guard.shouldAllowNavigation(target))

        guard.reset()
        assertTrue(guard.shouldAllowNavigation(target))
    }

    @Test
    fun `AppImageLoader and FrostedGlassStyleConfig enforce 120FPS cache and zero-blur budgets`() {
        assertEquals(0.25, AppImageLoader.MEMORY_CACHE_MAX_PERCENT, 0.0001)
        assertEquals(250L * 1024L * 1024L, AppImageLoader.DISK_CACHE_MAX_BYTES)
        assertEquals(360, AppImageLoader.GRID_THUMB_SIZE)
        assertEquals(1080, AppImageLoader.VIEWER_PREWARM_WIDTH)
        assertEquals(1920, AppImageLoader.VIEWER_PREWARM_HEIGHT)
        assertFalse(FrostedGlassStyleConfig.USES_LIVE_BLUR_IN_SCROLL_CARDS)
    }
}
