package com.example.photo.engine.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FaceRescanHelperTest {

    @Test
    fun mapViewTapHandlesLetterboxingProperly() {
        // 1000x500 landscape image inside 1000x1000 square viewport -> vertical letterbox top=250, renderH=500
        val center = FaceRescanHelper.mapViewTapToImageNormalized(
            tapX = 500f,
            tapY = 500f,
            viewWidth = 1000f,
            viewHeight = 1000f,
            imageWidth = 1000,
            imageHeight = 500
        )
        assertNotNull(center)
        assertEquals(0.5f, center!!.first, 1e-3f)
        assertEquals(0.5f, center.second, 1e-3f)

        val topEdge = FaceRescanHelper.mapViewTapToImageNormalized(
            tapX = 0f,
            tapY = 250f,
            viewWidth = 1000f,
            viewHeight = 1000f,
            imageWidth = 1000,
            imageHeight = 500
        )
        assertEquals(0f, topEdge!!.first, 1e-3f)
        assertEquals(0f, topEdge.second, 1e-3f)
    }

    @Test
    fun filtersOverlappingFacesAboveIouHalf() {
        val saved = listOf(NormalizedFaceBounds(0.2f, 0.2f, 0.6f, 0.6f))
        val dup = NormalizedFaceBounds(0.22f, 0.22f, 0.62f, 0.62f)
        val distinct = NormalizedFaceBounds(0.7f, 0.2f, 0.95f, 0.5f)
        val kept = FaceRescanHelper.filterNonOverlappingNewBounds(listOf(dup, distinct), saved)
        assertEquals(1, kept.size)
        assertEquals(distinct, kept.single())
    }

    @Test
    fun manualBoundsClampStrictlyInsideImage() {
        val b = FaceRescanHelper.buildClampedManualBounds(centerX = 0.01f, centerY = 0.99f)
        assertTrue(b.left >= 0f && b.top >= 0f && b.right <= 1f && b.bottom <= 1f)
    }
}
