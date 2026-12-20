package com.example.photo

import com.example.photo.engine.editor.CropAspectRatio
import com.example.photo.engine.editor.DoodleBrushStyle
import com.example.photo.engine.editor.DoodleMarkSubTab
import com.example.photo.engine.editor.DoodleStroke
import com.example.photo.engine.editor.EditorState
import com.example.photo.engine.editor.EditorTab
import com.example.photo.engine.editor.EditorToolId
import com.example.photo.engine.editor.MarkShapeAnnotation
import com.example.photo.engine.editor.MarkShapeType
import com.example.photo.engine.editor.NormalizedPoint
import com.example.photo.engine.viewer.ViewerExportFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DoodleAdjustFramingAndViewerTest {

    @Test
    fun testAll8DoodleBrushesAnd7MarkShapes() {
        assertEquals(2, DoodleMarkSubTab.entries.size)
        assertEquals(8, DoodleBrushStyle.entries.size)
        assertEquals(
            listOf(
                "Solid Pen",
                "Dashed Marker",
                "Highlighter",
                "Sparkle Trail",
                "Neon Glow",
                "Custom Text",
                "Pink Hearts",
                "Starry Cloud"
            ),
            DoodleBrushStyle.entries.map { it.label }
        )

        assertEquals(7, MarkShapeType.entries.size)
        assertEquals(
            listOf(
                "Line",
                "Arrow",
                "Square",
                "Rounded Rectangle",
                "Circle",
                "Triangle",
                "Star"
            ),
            MarkShapeType.entries.map { it.label }
        )

        val doodle = DoodleStroke(
            id = 1L,
            style = DoodleBrushStyle.CUSTOM_TEXT_PATH,
            colorArgb = 0xFFFFFFFF.toInt(),
            strokeWidthNorm = 0.025f,
            customText = "Summer",
            points = listOf(NormalizedPoint(0.2f, 0.4f), NormalizedPoint(0.8f, 0.5f))
        )
        val eraser = DoodleStroke(
            id = 2L,
            style = DoodleBrushStyle.SOLID_PEN,
            colorArgb = 0xFFFFFFFF.toInt(),
            strokeWidthNorm = 0.03f,
            isEraser = true,
            points = listOf(NormalizedPoint(0.5f, 0.45f))
        )
        val arrow = MarkShapeAnnotation(
            id = 3L,
            type = MarkShapeType.ARROW,
            colorArgb = 0xFFEF4444.toInt()
        )
        val state = EditorState(doodleStrokes = listOf(doodle, eraser), markShapes = listOf(arrow))
        assertTrue(state.isModified)
        assertEquals("Summer", state.doodleStrokes[0].customText)
        assertTrue(state.doodleStrokes[1].isEraser)
        assertEquals(MarkShapeType.ARROW, state.markShapes[0].type)

        assertTrue(EditorToolId.searchTools("doodle").any { it.tab == EditorTab.DOODLE })
        assertTrue(EditorToolId.searchTools("arrow").any { it.tab == EditorTab.DOODLE })
    }

    @Test
    fun testAll15PhotoAdjustControlsAndAutoAdjustToggle() {
        val coreAdjustTools = listOf(
            EditorToolId.ADJ_AUTO,
            EditorToolId.ADJ_EXPOSURE,
            EditorToolId.ADJ_BRIGHTNESS,
            EditorToolId.ADJ_CONTRAST,
            EditorToolId.ADJ_HIGHLIGHTS,
            EditorToolId.ADJ_SHADOWS,
            EditorToolId.ADJ_SATURATION,
            EditorToolId.ADJ_VIBRANCE,
            EditorToolId.ADJ_WARMTH,
            EditorToolId.ADJ_TONE,
            EditorToolId.ADJ_SHARPNESS,
            EditorToolId.ADJ_FADING,
            EditorToolId.ADJ_VIGNETTE,
            EditorToolId.ADJ_ENHANCE,
            EditorToolId.ADJ_DEHAZE
        )
        assertEquals(15, coreAdjustTools.size)
        assertEquals("Shade", EditorToolId.ADJ_SHADOWS.title)
        assertEquals("Color temp", EditorToolId.ADJ_WARMTH.title)
        assertTrue(coreAdjustTools.all { it.tab == EditorTab.ADJUST })
        assertTrue(coreAdjustTools.drop(1).all { it.isSliderControl })

        val clean = EditorState()
        assertFalse(clean.adjustAutoEnabled)
        val autoOn = clean.toggleAdjustAuto()
        assertTrue(autoOn.adjustAutoEnabled)
        assertTrue(autoOn.isModified)
        assertTrue(autoOn.vibrance > 0f)
        assertTrue(autoOn.enhanceAmount > 0f)

        val autoOff = autoOn.toggleAdjustAuto()
        assertFalse(autoOff.adjustAutoEnabled)
        assertFalse(autoOff.isModified)

        val graded = clean
            .withSliderValue(EditorToolId.ADJ_EXPOSURE, 25f)
            .withSliderValue(EditorToolId.ADJ_VIBRANCE, 40f)
            .withSliderValue(EditorToolId.ADJ_FADING, 30f)
            .withSliderValue(EditorToolId.ADJ_DEHAZE, 35f)
            .withSliderValue(EditorToolId.ADJ_ENHANCE, 45f)
            .withSliderValue(EditorToolId.ADJ_SHARPNESS, 50f)
            .withSliderValue(EditorToolId.ADJ_VIGNETTE, -40f)
        assertEquals(25f, graded.sliderValue(EditorToolId.ADJ_EXPOSURE), 0.001f)
        assertEquals(40f, graded.sliderValue(EditorToolId.ADJ_VIBRANCE), 0.001f)
        assertEquals(30f, graded.sliderValue(EditorToolId.ADJ_FADING), 0.001f)
        assertEquals(35f, graded.sliderValue(EditorToolId.ADJ_DEHAZE), 0.001f)
        assertEquals(45f, graded.sliderValue(EditorToolId.ADJ_ENHANCE), 0.001f)
        assertEquals(50f, graded.sliderValue(EditorToolId.ADJ_SHARPNESS), 0.001f)
        assertEquals(-40f, graded.sliderValue(EditorToolId.ADJ_VIGNETTE), 0.001f)
    }

    @Test
    fun testAll11FramingAspectPresetsAndViewerFormats() {
        assertEquals(11, CropAspectRatio.framingPresets.size)
        assertEquals(
            listOf(
                "Freestyle",
                "Original",
                "1:1",
                "4:3",
                "3:4",
                "16:9",
                "9:16",
                "3:2",
                "2:3",
                "7:5",
                "5:7"
            ),
            CropAspectRatio.framingPresets.map { it.label }
        )
        assertEquals(7f / 5f, CropAspectRatio.SEVEN_FIVE.ratio!!, 0.001f)
        assertEquals(5f / 7f, CropAspectRatio.FIVE_SEVEN.ratio!!, 0.001f)

        assertEquals(listOf("pdf", "pptx"), ViewerExportFormat.entries.map { it.extension })
        assertEquals("A4 PDF Document", ViewerExportFormat.PDF.label)
        assertEquals("PowerPoint Deck (.pptx)", ViewerExportFormat.PPTX.label)
    }
}
