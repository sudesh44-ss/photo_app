package com.example.photo.ui.screens.viewer

import com.example.photo.engine.development.DevelopmentRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NeonHeartRippleOverlayTest {

    @Test
    fun `stage 1 center heart bounces from 0_2x past 1_18x back to 1_0x`() {
        val start = NeonHeartRippleMath.evaluateCenterHeartScale(0f)
        val peak = NeonHeartRippleMath.evaluateCenterHeartScale(NeonHeartRippleMath.STAGE_1_END_MS * 0.62f)
        val settled = NeonHeartRippleMath.evaluateCenterHeartScale(NeonHeartRippleMath.STAGE_1_END_MS)

        assertEquals(0.2f, start, 0.02f)
        assertEquals(1.18f, peak, 0.04f)
        assertEquals(1.0f, settled, 0.02f)
    }

    @Test
    fun `stage 2 staggers 4 concentric ripples by 70ms each within 150ms to 550ms`() {
        // Before 150ms none are active
        assertNull(NeonHeartRippleMath.evaluateRippleProgress(120f, 0))
        // At 180ms ripple 0 is active while ripple 1 (starts at 220ms) is not yet active
        assertNotNull(NeonHeartRippleMath.evaluateRippleProgress(180f, 0))
        assertNull(NeonHeartRippleMath.evaluateRippleProgress(180f, 1))
        // Ripple 3 starts at 150 + 3*70 = 360ms -> active at 400ms
        assertNotNull(NeonHeartRippleMath.evaluateRippleProgress(400f, 3))
    }

    @Test
    fun `stage 3 pre-allocates 40 upward fountain particles within 6dp to 14dp range`() {
        val particles = NeonHeartRippleMath.createFountainParticles()
        assertEquals(40, particles.size)
        assertTrue(particles.all { it.angleRad < 0f && it.upwardSpeedPxPerSec > 0f })
        assertTrue(particles.filter { it.isHeart }.all { it.sizeDp in 6f..14f })
        assertTrue(particles.all { it.spawnTimeMs >= NeonHeartRippleMath.STAGE_3_START_MS })
    }

    @Test
    fun `development registry documents v8_50_0 neon heart ripple release`() {
        assertTrue(DevelopmentRegistry.recentAdditions.any { it.version == "v8.50.0" })
    }
}
