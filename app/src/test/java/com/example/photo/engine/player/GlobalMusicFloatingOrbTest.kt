package com.example.photo.engine.player

import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.ui.screens.player.GlobalMusicOrbPolicy
import com.example.photo.ui.screens.player.OrbDockSide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GlobalMusicFloatingOrbTest {

    @Test
    fun `shouldShowOrb is strictly false unless MUSIC_ORB with active music mode and track`() {
        assertFalse(GlobalMusicOrbPolicy.shouldShowOrb(YtWatchMode.HIDDEN, isMusicModeActive = false, hasActiveTrack = false))
        assertFalse(GlobalMusicOrbPolicy.shouldShowOrb(YtWatchMode.HIDDEN, isMusicModeActive = true, hasActiveTrack = true))
        assertFalse(GlobalMusicOrbPolicy.shouldShowOrb(YtWatchMode.EXPANDED, isMusicModeActive = false, hasActiveTrack = true))
        assertFalse(GlobalMusicOrbPolicy.shouldShowOrb(YtWatchMode.MINI_WINDOW, isMusicModeActive = true, hasActiveTrack = true))
        assertFalse(GlobalMusicOrbPolicy.shouldShowOrb(YtWatchMode.MUSIC_ORB, isMusicModeActive = false, hasActiveTrack = true))
        assertFalse(GlobalMusicOrbPolicy.shouldShowOrb(YtWatchMode.MUSIC_ORB, isMusicModeActive = true, hasActiveTrack = false))

        assertTrue(GlobalMusicOrbPolicy.shouldShowOrb(YtWatchMode.MUSIC_ORB, isMusicModeActive = true, hasActiveTrack = true))
    }

    @Test
    fun `snapHorizontalEdge snaps to Left or Right edge based on midpoint`() {
        val leftSnap = GlobalMusicOrbPolicy.snapHorizontalEdge(
            currentX = 280f,
            currentY = 800f,
            containerWidthPx = 1080f,
            containerHeightPx = 2400f,
            orbSizePx = 138f,
            edgePaddingPx = 18f,
            topSafePx = 240f,
            bottomSafePx = 520f
        )
        assertEquals(OrbDockSide.LEFT, leftSnap.dockSide)
        assertEquals(18f, leftSnap.targetX, 0.01f)
        assertEquals(800f, leftSnap.targetY, 0.01f)

        val rightSnap = GlobalMusicOrbPolicy.snapHorizontalEdge(
            currentX = 620f,
            currentY = 800f,
            containerWidthPx = 1080f,
            containerHeightPx = 2400f,
            orbSizePx = 138f,
            edgePaddingPx = 18f,
            topSafePx = 240f,
            bottomSafePx = 520f
        )
        assertEquals(OrbDockSide.RIGHT, rightSnap.dockSide)
        assertEquals(1080f - 138f - 18f, rightSnap.targetX, 0.01f)
    }

    @Test
    fun `clampVerticalY protects top status bar and bottom nav plus FAB region`() {
        val topClamped = GlobalMusicOrbPolicy.clampVerticalY(
            yPx = 20f,
            containerHeightPx = 2400f,
            orbSizePx = 138f,
            topSafePx = 240f,
            bottomSafePx = 520f
        )
        assertEquals(240f, topClamped, 0.01f)

        val bottomClamped = GlobalMusicOrbPolicy.clampVerticalY(
            yPx = 2250f,
            containerHeightPx = 2400f,
            orbSizePx = 138f,
            topSafePx = 240f,
            bottomSafePx = 520f
        )
        assertEquals(2400f - 138f - 520f, bottomClamped, 0.01f)
    }

    @Test
    fun `idleTuckedOffsetX tucks toward docked edge only when idle`() {
        assertEquals(18f, GlobalMusicOrbPolicy.idleTuckedOffsetX(18f, OrbDockSide.LEFT, 42f, isIdle = false), 0.01f)
        assertEquals(-24f, GlobalMusicOrbPolicy.idleTuckedOffsetX(18f, OrbDockSide.LEFT, 42f, isIdle = true), 0.01f)
        assertEquals(924f, GlobalMusicOrbPolicy.idleTuckedOffsetX(924f, OrbDockSide.RIGHT, 42f, isIdle = false), 0.01f)
        assertEquals(966f, GlobalMusicOrbPolicy.idleTuckedOffsetX(924f, OrbDockSide.RIGHT, 42f, isIdle = true), 0.01f)
    }

    @Test
    fun `isInDismissZone triggers cleanly inside bottom center stop target radius`() {
        val inside = GlobalMusicOrbPolicy.isInDismissZone(
            orbCenterXPx = 540f,
            orbCenterYPx = 2250f,
            containerWidthPx = 1080f,
            containerHeightPx = 2400f,
            dismissCenterBottomOffsetPx = 150f,
            dismissRadiusPx = 160f
        )
        assertTrue(inside)

        val outside = GlobalMusicOrbPolicy.isInDismissZone(
            orbCenterXPx = 920f,
            orbCenterYPx = 1200f,
            containerWidthPx = 1080f,
            containerHeightPx = 2400f,
            dismissCenterBottomOffsetPx = 150f,
            dismissRadiusPx = 160f
        )
        assertFalse(outside)
    }

    @Test
    fun `development registry records v8_42_0 and v8_43_0 music orb entries`() {
        val v42 = DevelopmentRegistry.recentAdditions.firstOrNull { it.version == "v8.42.0" }
        assertTrue("Expected v8.42.0 entry in DevelopmentRegistry", v42 != null)
        assertTrue(v42!!.summary.contains("GlobalMusicFloatingOrb"))

        val v43 = DevelopmentRegistry.recentAdditions.firstOrNull { it.version == "v8.43.0" }
        assertTrue("Expected v8.43.0 entry in DevelopmentRegistry", v43 != null)
        assertTrue(v43!!.summary.contains("detectDragGesturesAfterLongPress"))
        assertEquals(1.18f, GlobalMusicOrbPolicy.LONG_PRESS_GRAB_SCALE, 0.001f)
    }
}
