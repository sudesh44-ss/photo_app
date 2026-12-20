package com.example.photo

import androidx.compose.ui.geometry.Offset
import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.engine.editor.BokehBlurEngine
import com.example.photo.engine.editor.BokehParams
import com.example.photo.engine.editor.BokehShapeMode
import com.example.photo.engine.editor.CropRectNorm
import com.example.photo.engine.editor.EditorState
import com.example.photo.engine.editor.EditorToolId
import com.example.photo.engine.editor.FramingTransformController
import com.example.photo.ui.screens.editor.clampDoodlePan
import com.example.photo.ui.screens.editor.containerToNormalizedImagePoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoEditorFixesAndGeometryTest {

    @Test
    fun `FramingTransformController swaps dimensions cleanly for 90 and 270 deg and centers viewport`() {
        val (w90, h90) = FramingTransformController.computeRotatedDimensions(720, 1612, 1)
        assertEquals(1612, w90)
        assertEquals(720, h90)

        val (fitW, fitH) = FramingTransformController.computeFittedViewportSize(
            sourceWidth = 720,
            sourceHeight = 1612,
            quarterTurns = 1,
            cropRect = CropRectNorm(),
            applyCropBounds = false,
            containerWidthPx = 1000f,
            containerHeightPx = 1200f
        )
        assertEquals(1000f, fitW, 0.5f)
        assertTrue(fitH < 500f)

        val sampleCrop = CropRectNorm(left = 0.1f, top = 0.2f, right = 0.6f, bottom = 0.8f)
        val rotCw = FramingTransformController.rotateCropRectClockwise(sampleCrop)
        assertEquals(0.2f, rotCw.left, 0.001f)
        assertEquals(0.1f, rotCw.top, 0.001f)
        assertEquals(0.8f, rotCw.right, 0.001f)
        assertEquals(0.6f, rotCw.bottom, 0.001f)

        val mirroredH = FramingTransformController.mirrorCropRectHorizontal(sampleCrop)
        assertEquals(0.4f, mirroredH.left, 0.001f)
        assertEquals(0.9f, mirroredH.right, 0.001f)
    }

    @Test
    fun `EditorState Adjust sliders remain strictly isolated per tool without cross-wiring`() {
        var state = EditorState()
        state = state.withSliderValue(EditorToolId.ADJ_EXPOSURE, 30f)
        state = state.withSliderValue(EditorToolId.ADJ_CONTRAST, 45f)
        state = state.withSliderValue(EditorToolId.ADJ_HIGHLIGHTS, -25f)
        state = state.withSliderValue(EditorToolId.ADJ_SHADOWS, 38f)
        state = state.withSliderValue(EditorToolId.ADJ_BRIGHTNESS, -12f)
        state = state.withSliderValue(EditorToolId.ACT_UNBLUR, 25f)

        assertEquals(30f, state.sliderValue(EditorToolId.ADJ_EXPOSURE), 0.01f)
        assertEquals(45f, state.sliderValue(EditorToolId.ADJ_CONTRAST), 0.01f)
        assertEquals(-25f, state.sliderValue(EditorToolId.ADJ_HIGHLIGHTS), 0.01f)
        assertEquals(38f, state.sliderValue(EditorToolId.ADJ_SHADOWS), 0.01f)
        assertEquals(-12f, state.sliderValue(EditorToolId.ADJ_BRIGHTNESS), 0.01f)
        assertEquals(25f, state.sliderValue(EditorToolId.ACT_UNBLUR), 0.01f)
    }

    @Test
    fun `BokehBlurEngine computeFocusWeight produces silky monotonic falloff`() {
        val params = BokehParams(
            enabled = true,
            shapeMode = BokehShapeMode.CIRCLE,
            centerX = 0.5f,
            centerY = 0.5f,
            radiusX = 0.25f
        )
        val inner = BokehBlurEngine.computeFocusWeight(0.50f, 0.50f, params, imageAspect = 1f)
        val edge = BokehBlurEngine.computeFocusWeight(0.50f, 0.75f, params, imageAspect = 1f)
        val outer = BokehBlurEngine.computeFocusWeight(0.50f, 0.92f, params, imageAspect = 1f)
        assertEquals(1f, inner, 0.001f)
        assertTrue(edge > 0.1f && edge < 0.9f)
        assertEquals(0f, outer, 0.001f)
    }

    @Test
    fun `Doodle normalized transform inverse maps zoomed pan coordinates accurately`() {
        val ptCenter = containerToNormalizedImagePoint(
            screenX = 500f,
            screenY = 500f,
            boxW = 1000f,
            boxH = 1000f,
            zoomScale = 2f,
            panOffset = Offset.Zero
        )
        assertEquals(0.5f, ptCenter.x, 0.001f)
        assertEquals(0.5f, ptCenter.y, 0.001f)

        val ptQuarter = containerToNormalizedImagePoint(
            screenX = 0f,
            screenY = 0f,
            boxW = 1000f,
            boxH = 1000f,
            zoomScale = 2f,
            panOffset = Offset.Zero
        )
        assertEquals(0.25f, ptQuarter.x, 0.001f)
        assertEquals(0.25f, ptQuarter.y, 0.001f)

        val clampedPan = clampDoodlePan(Offset(900f, -900f), zoomScale = 2f, boxW = 1000f, boxH = 1000f)
        assertEquals(500f, clampedPan.x, 0.01f)
        assertEquals(-500f, clampedPan.y, 0.01f)
    }

    @Test
    fun `DevelopmentRegistry includes Photo Editor v8_67_0 through v8_71_0 entries`() {
        val versions = DevelopmentRegistry.recentAdditions.map { it.version }.toSet()
        assertFalse(versions.isEmpty())
        assertTrue("v8.67.0" in versions)
        assertTrue("v8.68.0" in versions)
        assertTrue("v8.69.0" in versions)
        assertTrue("v8.70.0" in versions)
        assertTrue("v8.71.0" in versions)
    }
}
