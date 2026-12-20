package com.example.photo

import com.example.photo.engine.editor.BeautyParams
import com.example.photo.engine.editor.BeautyTool
import com.example.photo.engine.editor.BokehBlurEngine
import com.example.photo.engine.editor.BokehFlareMode
import com.example.photo.engine.editor.BokehParams
import com.example.photo.engine.editor.BokehShapeMode
import com.example.photo.engine.editor.EditorState
import com.example.photo.engine.editor.EditorTab
import com.example.photo.engine.editor.EditorToolId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BeautyAndBokehEngineTest {

    @Test
    fun testAll19BeautyToolsAndAutoToggleState() {
        assertEquals(19, BeautyTool.entries.size)
        val expectedLabels = listOf(
            "Auto", "Smooth", "Whitening", "Skin tone", "Trim",
            "Slimming", "Face reshaping", "Short face", "Chin", "Acne",
            "Big eyes", "Eye span", "Bright eyes", "Dark circles", "Forehead",
            "Nose reshaping", "Thin nose", "Lift nose", "Mouth"
        )
        assertEquals(expectedLabels, BeautyTool.entries.map { it.label })

        val empty = BeautyParams()
        assertFalse(empty.hasActiveEdits)
        assertFalse(empty.hasSkinOrEyeEdits)
        assertFalse(empty.hasGeometryEdits)

        // 1-tap Auto populates natural balanced skin/eye/contour sliders
        val autoOn = empty.toggleAuto()
        assertTrue(autoOn.autoEnabled)
        assertTrue(autoOn.hasActiveEdits)
        assertTrue(autoOn.hasSkinOrEyeEdits)
        assertTrue(autoOn.hasGeometryEdits)
        assertTrue(autoOn[BeautyTool.SMOOTH] > 0f)
        assertTrue(autoOn[BeautyTool.BRIGHT_EYES] > 0f)
        assertTrue(autoOn[BeautyTool.DARK_CIRCLES] > 0f)

        val autoOff = autoOn.toggleAuto()
        assertFalse(autoOff.hasActiveEdits)

        // Bipolar & zero clamping verification
        val bipolar = empty.withValue(BeautyTool.SKIN_TONE, -90f)
        assertEquals(-50f, bipolar[BeautyTool.SKIN_TONE], 0.001f)
        val cleared = bipolar.withValue(BeautyTool.SKIN_TONE, 0f)
        assertFalse(cleared.hasActiveEdits)
    }

    @Test
    fun testBokehShapeFocusWeightsScalingAndFlareCycling() {
        // Flare cycle: No flares -> Star -> Circle -> Heart -> No flares
        assertEquals(BokehFlareMode.STAR, BokehFlareMode.NONE.next())
        assertEquals(BokehFlareMode.CIRCLE_DOTS, BokehFlareMode.STAR.next())
        assertEquals(BokehFlareMode.HEART, BokehFlareMode.CIRCLE_DOTS.next())
        assertEquals(BokehFlareMode.NONE, BokehFlareMode.HEART.next())
        assertEquals("Heart", BokehFlareMode.HEART.label)

        // Pinch scale clamps cleanly
        val base = BokehParams(enabled = true, shapeMode = BokehShapeMode.CIRCLE, centerX = 0.5f, centerY = 0.5f, radiusX = 0.25f, radiusY = 0.30f)
        val zoomedIn = base.scaledBy(2.0f) // clamped factor 1.45 -> ~0.3625
        assertTrue(zoomedIn.radiusX > base.radiusX)
        val tiny = BokehParams(enabled = true, radiusX = 0.09f).scaledBy(0.2f)
        assertEquals(0.08f, tiny.radiusX, 0.001f)

        // Focus weight: center = 1f sharp, far background = 0f blurred
        val centerWeight = BokehBlurEngine.computeFocusWeight(0.5f, 0.5f, base, imageAspect = 1f)
        val edgeWeight = BokehBlurEngine.computeFocusWeight(0.98f, 0.98f, base, imageAspect = 1f)
        assertEquals(1f, centerWeight, 0.001f)
        assertEquals(0f, edgeWeight, 0.001f)

        // Linear tilt-shift horizontal focus band
        val linear = base.copy(shapeMode = BokehShapeMode.LINEAR, radiusY = 0.15f, rotationDeg = 0f)
        assertEquals(1f, BokehBlurEngine.computeFocusWeight(0.1f, 0.5f, linear, 1.33f), 0.001f)
        assertEquals(0f, BokehBlurEngine.computeFocusWeight(0.5f, 0.9f, linear, 1.33f), 0.001f)

        // Non-destructive EditorState dirty detection & Search tool discovery
        val state = EditorState(beautyParams = BeautyParams().withValue(BeautyTool.BIG_EYES, 35f))
        assertTrue(state.isModified)
        assertTrue(EditorToolId.searchTools("beauty").any { it.tab == EditorTab.BEAUTY })
        assertTrue(EditorToolId.searchTools("bokeh").any { it.tab == EditorTab.BOKEH })
    }
}
