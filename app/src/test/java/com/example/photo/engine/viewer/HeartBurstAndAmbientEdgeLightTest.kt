package com.example.photo.engine.viewer

import androidx.compose.ui.geometry.Offset
import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.ui.screens.viewer.AmbientEdgeLightMath
import com.example.photo.ui.screens.viewer.HeartBurstMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HeartBurstAndAmbientEdgeLightTest {

    @Test
    fun heartBurstMath_stageTimingsAlignWith1350MsChoreography() {
        assertEquals(1350, HeartBurstMath.TOTAL_DURATION_MS)
        assertEquals(220f / 1350f, HeartBurstMath.STAGE_1_END, 0.0001f)
        assertEquals(480f / 1350f, HeartBurstMath.STAGE_2_END, 0.0001f)
        assertEquals(460f / 1350f, HeartBurstMath.STAGE_3_START, 0.0001f)
        assertEquals(820f / 1350f, HeartBurstMath.STAGE_3_END, 0.0001f)
        assertEquals(500f / 1350f, HeartBurstMath.STAGE_4_START, 0.0001f)
        assertEquals(450L, HeartBurstMath.LANDING_HAPTIC_DELAY_MS)
    }

    @Test
    fun heartBurstMath_stage1PopOvershootsTo125ThenSettles() {
        assertEquals(0f, HeartBurstMath.computeStage1PopScale(0f), 0.0001f)
        assertEquals(1.25f, HeartBurstMath.computeStage1PopScale(0.65f), 0.001f)
        assertEquals(1.0f, HeartBurstMath.computeStage1PopScale(1f), 0.0001f)
    }

    @Test
    fun heartBurstMath_quadraticBezierStartsAtOriginAndLandsAtAnchor() {
        val origin = Offset(240f, 520f)
        val control = Offset(820f, 180f)
        val anchor = Offset(980f, 1720f)

        val start = HeartBurstMath.evaluateQuadraticBezier(origin, control, anchor, 0f)
        val mid = HeartBurstMath.evaluateQuadraticBezier(origin, control, anchor, 0.5f)
        val end = HeartBurstMath.evaluateQuadraticBezier(origin, control, anchor, 1f)

        assertEquals(origin.x, start.x, 0.001f)
        assertEquals(origin.y, start.y, 0.001f)
        assertEquals(715f, mid.x, 0.001f)
        assertEquals(650f, mid.y, 0.001f)
        assertEquals(anchor.x, end.x, 0.001f)
        assertEquals(anchor.y, end.y, 0.001f)
    }

    @Test
    fun heartBurstMath_createPreallocatedParticlesIsDeterministicWith36Items() {
        val first = HeartBurstMath.createPreallocatedParticles(36)
        val second = HeartBurstMath.createPreallocatedParticles(36)

        assertEquals(36, first.size)
        assertEquals(first, second)
        assertTrue(first.any { it.isHeart })
        assertTrue(first.any { !it.isHeart })
        assertTrue(first.all { it.speedPxPerSec in 260f..640f })
        assertTrue(first.all { it.spawnDelayNorm in 0f..0.14f })
    }

    @Test
    fun ambientEdgeLightMath_envelopeAndSweepSynchronizeOver1350Ms() {
        assertEquals(1350, AmbientEdgeLightMath.TOTAL_DURATION_MS)
        assertEquals(0f, AmbientEdgeLightMath.edgeIntensityEnvelope(0f), 0.0001f)
        assertEquals(0.72f, AmbientEdgeLightMath.edgeIntensityEnvelope(0.163f), 0.001f)
        assertEquals(1.0f, AmbientEdgeLightMath.edgeIntensityEnvelope(0.356f), 0.001f)
        assertEquals(0f, AmbientEdgeLightMath.edgeIntensityEnvelope(1f), 0.0001f)

        assertEquals(0f, AmbientEdgeLightMath.sweepAngleDeg(0f), 0.001f)
        assertEquals(540f, AmbientEdgeLightMath.sweepAngleDeg(0.667f), 0.5f)
        assertEquals(540f, AmbientEdgeLightMath.sweepAngleDeg(1f), 0.5f)
    }

    @Test
    fun developmentRegistry_containsV8350Addition() {
        val versions = DevelopmentRegistry.recentAdditions.map { it.version }.toSet()
        assertTrue("v8.35.0" in versions)
    }
}
