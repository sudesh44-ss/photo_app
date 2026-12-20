package com.example.photo.engine.editor

import com.example.photo.engine.development.DevelopmentRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class HorizonAndPerspectiveEngineTest {

    @Test
    fun `inscribed rotation scale prevents black corners for any angle and aspect ratio`() {
        assertEquals(1f, HorizonAndPerspectiveEngine.computeInscribedRotationScale(1920, 1080, 0f), 0.001f)

        val scaleWide = HorizonAndPerspectiveEngine.computeInscribedRotationScale(1920, 1080, 12f)
        val rad12 = 12.0 * PI / 180.0
        val expectedWide = (cos(rad12) + (1920.0 / 1080.0) * sin(rad12)).toFloat()
        assertEquals(expectedWide, scaleWide, 0.002f)
        assertTrue(scaleWide > 1.30f)

        val scalePortrait = HorizonAndPerspectiveEngine.computeInscribedRotationScale(1080, 1920, -15f)
        assertEquals(
            HorizonAndPerspectiveEngine.computeInscribedRotationScale(1920, 1080, 15f),
            scalePortrait,
            0.001f
        )
    }

    @Test
    fun `sobel gradient voting recovers exact slanted horizon angle within 0_5 degrees`() {
        // Synthetic lines tilted at +8.5 deg -> tangentAngle = +8.5, so correction should be ~ -8.5 deg
        val tiltRad = 8.5 * PI / 180.0
        val gx = FloatArray(120)
        val gy = FloatArray(120)
        for (i in 0 until 120) {
            // Gradient perpendicular to tangent at angle +8.5 deg:
            // tangent = (cos 8.5, sin 8.5) => gradient = (-sin 8.5, cos 8.5) * magnitude
            val mag = 120f + (i % 40)
            gx[i] = (-sin(tiltRad) * mag).toFloat()
            gy[i] = (cos(tiltRad) * mag).toFloat()
        }
        val detected = HorizonAndPerspectiveEngine.estimateStraightenAngleFromGradients(gx, gy)
        assertTrue(detected.appliedAutoCorrection)
        assertEquals(-8.5f, detected.straightenDegrees, 0.5f)
        assertTrue(detected.confidence > 0.7f)
    }

    @Test
    fun `quadFromTiltAndSkew produces symmetric keystone and composes with manual pins`() {
        val verticalOnly = HorizonAndPerspectiveEngine.quadFromTiltAndSkew(verticalTilt = 22.5f, horizontalSkew = 0f)
        assertFalse(verticalOnly.isIdentity)
        assertTrue(verticalOnly.tl.x > 0.08f)
        assertEquals(1f - verticalOnly.tl.x, verticalOnly.tr.x, 0.001f)
        assertEquals(0f, verticalOnly.bl.x, 0.001f)
        assertEquals(1f, verticalOnly.br.x, 0.001f)

        val composed = HorizonAndPerspectiveEngine.resolveEffectivePerspectiveQuad(
            manualPinQuad = PerspectiveQuad(tl = NormalizedPoint(0.05f, 0.02f)),
            verticalTilt = 22.5f,
            horizontalSkew = 0f
        )
        assertTrue(composed.tl.x > verticalOnly.tl.x)
        assertTrue(abs(composed.tl.y - 0.02f) < 0.001f)
    }

    @Test
    fun `development registry records v8_45_0 straighten and perspective overhaul`() {
        val entry = DevelopmentRegistry.recentAdditions.firstOrNull { it.version == "v8.45.0" }
        assertTrue("Expected v8.45.0 entry in DevelopmentRegistry", entry != null)
        assertTrue(entry!!.summary.contains("HorizonAndPerspectiveEngine"))
    }
}
