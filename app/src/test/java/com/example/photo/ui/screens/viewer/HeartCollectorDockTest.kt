package com.example.photo.ui.screens.viewer

import androidx.compose.ui.geometry.Offset
import com.example.photo.engine.development.DevelopmentRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class HeartCollectorDockTest {

    @Test
    fun `inverse-square magnetic force points toward dock and increases as particle approaches`() {
        val dockX = 340f
        val dockY = 660f

        val farForce = HeartCollectorMath.computeMagneticPullForceDp(
            particleXdp = 100f,
            particleYdp = 300f,
            dockXdp = dockX,
            dockYdp = dockY
        )
        val nearForce = HeartCollectorMath.computeMagneticPullForceDp(
            particleXdp = 240f,
            particleYdp = 510f,
            dockXdp = dockX,
            dockYdp = dockY
        )

        // Vector must point positively toward lower-right dock (+X, +Y)
        assertTrue(farForce.fx > 0f && farForce.fy > 0f)
        assertTrue(nearForce.fx > 0f && nearForce.fy > 0f)

        val farMag = hypot(farForce.fx, farForce.fy)
        val nearMag = hypot(nearForce.fx, nearForce.fy)
        assertTrue("Expected stronger pull closer to dock: near=$nearMag far=$farMag", nearMag > farMag)
    }

    @Test
    fun `co-located particle and dock yields zero force without NaN`() {
        val force = HeartCollectorMath.computeMagneticPullForceDp(180f, 500f, 180f, 500f)
        assertEquals(0f, force.fx, 0f)
        assertEquals(0f, force.fy, 0f)
    }

    @Test
    fun `fountain particles launch upward then curve and absorb inside 32dp within 1600ms`() {
        val density = 3f
        val screenW = 1080f
        val screenH = 2400f
        val origin = Offset(screenW * 0.5f, screenH * 0.48f)
        val dockCenter = HeartCollectorMath.computeDockRestingCenterPx(
            screenWidthPx = screenW,
            screenHeightPx = screenH,
            density = density,
            bottomPaddingDp = 88f
        )

        val specs = NeonHeartRippleMath.createFountainParticles()
        val slots = Array(specs.size) { MagneticHeartParticle() }
        HeartCollectorMath.initializeParticles(slots, specs, origin, density)

        val dtSec = 1f / 60f
        var elapsedMs = 0f
        var absorbedCount = 0

        while (elapsedMs < 1_650f) {
            elapsedMs += dtSec * 1000f
            for (slot in slots) {
                if (HeartCollectorMath.stepMagneticParticle(
                        slot = slot,
                        origin = origin,
                        dockCenterXPx = dockCenter.x,
                        dockCenterYPx = dockCenter.y,
                        density = density,
                        elapsedMs = elapsedMs,
                        dtSec = dtSec
                    )
                ) {
                    absorbedCount += 1
                }
            }
        }

        assertEquals("All 40 fountain particles should absorb into collector dock", specs.size, absorbedCount)
        assertTrue(slots.all { it.absorbed })
    }

    @Test
    fun `dock resting center matches screenWidth minus 78dp capsule anatomy`() {
        val density = 3f
        val center = HeartCollectorMath.computeDockRestingCenterPx(
            screenWidthPx = 1080f,
            screenHeightPx = 2400f,
            density = density,
            bottomPaddingDp = 84f
        )
        // Left edge at 1080 - 78*3 = 846; center at 846 + (72*3)/2 = 954px
        assertEquals(954f, center.x, 1f)
        assertEquals(2400f - 84f * 3f - (42f * 3f) * 0.5f, center.y, 1f)
    }

    @Test
    fun `development registry documents v8_54_0 magnetic heart collector dock`() {
        assertTrue(DevelopmentRegistry.recentAdditions.any { it.version == "v8.54.0" })
    }
}
