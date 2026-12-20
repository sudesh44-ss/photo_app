package com.example.photo.engine.splash

import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.ui.screens.splash.GlimpseSplashChoreography
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlimpseSplashChoreographyTest {

    @Test
    fun splashChoreography_matchesExact2000MsTimingsAndDiamondFanAngles() {
        assertEquals(2000, GlimpseSplashChoreography.TOTAL_CHOREOGRAPHY_MS)
        assertEquals(280, GlimpseSplashChoreography.FADE_OUT_MS)
        assertEquals(1200L, GlimpseSplashChoreography.HAPTIC_STARBURST_DELAY_MS)

        // Stage 2 bloom ramps smoothly between t=0.20 (0.4s) and t=0.40 (0.8s)
        assertEquals(0f, GlimpseSplashChoreography.layerBloomFraction(0.10f), 0.0001f)
        assertTrue(GlimpseSplashChoreography.layerBloomFraction(0.30f) in 0.5f..0.99f)
        assertEquals(1f, GlimpseSplashChoreography.layerBloomFraction(0.45f), 0.0001f)

        // Stage 3 fan lands at -14, 0, +14 deg
        assertEquals(-14f, GlimpseSplashChoreography.layerFanRotationDeg(0, 0.70f), 0.001f)
        assertEquals(0f, GlimpseSplashChoreography.layerFanRotationDeg(1, 0.70f), 0.001f)
        assertEquals(14f, GlimpseSplashChoreography.layerFanRotationDeg(2, 0.70f), 0.001f)

        // Stage 4 starburst peaks inside [0.60, 0.84]
        assertEquals(0f, GlimpseSplashChoreography.starburstPulseIntensity(0.40f), 0.0001f)
        assertTrue(GlimpseSplashChoreography.starburstPulseIntensity(0.72f) > 0.9f)

        // Stage 5 brand typography slides up cleanly after 1.6s (t=0.80)
        assertEquals(0f, GlimpseSplashChoreography.brandRevealFraction(0.75f), 0.0001f)
        assertEquals(1f, GlimpseSplashChoreography.brandRevealFraction(0.98f), 0.0001f)
    }

    @Test
    fun splashChoreography_microSparklesDeterministicAndRegistryV8410Present() {
        val a = GlimpseSplashChoreography.createMicroSparkles(16)
        val b = GlimpseSplashChoreography.createMicroSparkles(16)
        assertEquals(16, a.size)
        assertEquals(a, b)

        val versions = DevelopmentRegistry.recentAdditions.map { it.version }.toSet()
        assertTrue("v8.41.0" in versions)
        assertTrue("v8.51.0" in versions)
    }
}
