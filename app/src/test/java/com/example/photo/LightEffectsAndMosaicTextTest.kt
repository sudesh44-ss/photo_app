package com.example.photo

import com.example.photo.engine.editor.EditorState
import com.example.photo.engine.editor.EditorTab
import com.example.photo.engine.editor.EditorTextAnnotation
import com.example.photo.engine.editor.EditorToolId
import com.example.photo.engine.editor.LightEffectPreset
import com.example.photo.engine.editor.MosaicBrushStyle
import com.example.photo.engine.editor.MosaicStroke
import com.example.photo.engine.editor.NormalizedPoint
import com.example.photo.engine.editor.PhotoTextFont
import com.example.photo.engine.editor.TextBubbleStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LightEffectsAndMosaicTextTest {

    @Test
    fun testAll12LightEffectPresetsAndEditorState() {
        assertEquals(12, LightEffectPreset.entries.size)
        val expectedLabels = listOf(
            "None",
            "Blinds",
            "Window light",
            "Starry glow",
            "Sparkle",
            "Light leak",
            "Colored wind",
            "Bright",
            "Blue glow",
            "Sunny",
            "Neon",
            "Stars"
        )
        assertEquals(expectedLabels, LightEffectPreset.entries.map { it.label })

        val clean = EditorState()
        assertEquals(LightEffectPreset.NONE, clean.lightEffectPreset)
        assertFalse(clean.isModified)

        val applied = clean.copy(
            lightEffectPreset = LightEffectPreset.BLINDS,
            lightEffectIntensity = 72f
        )
        assertTrue(applied.isModified)
        assertEquals(72f, applied.lightEffectIntensity, 0.001f)
    }

    @Test
    fun testAll10MosaicBrushStylesAndSequentialEraserStrokes() {
        assertEquals(10, MosaicBrushStyle.entries.size)
        val privacy = MosaicBrushStyle.entries.filter { it.isPrivacyEffect }
        val creative = MosaicBrushStyle.entries.filterNot { it.isPrivacyEffect }
        assertEquals(4, privacy.size)
        assertEquals(6, creative.size)
        assertEquals(
            listOf(
                "Smooth Blur",
                "Pixelate",
                "Frosted",
                "Nebula Blur",
                "Newspaper",
                "Hearts",
                "Clouds",
                "Floral",
                "Starry",
                "Botanical"
            ),
            MosaicBrushStyle.entries.map { it.label }
        )

        val drawStroke = MosaicStroke(
            id = 1L,
            style = MosaicBrushStyle.SQUARE_PIXELATE,
            strokeWidthNorm = 0.07f,
            isEraser = false,
            points = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.6f, 0.4f))
        )
        val eraseStroke = MosaicStroke(
            id = 2L,
            style = MosaicBrushStyle.SQUARE_PIXELATE,
            strokeWidthNorm = 0.05f,
            isEraser = true,
            points = listOf(NormalizedPoint(0.3f, 0.3f))
        )
        val state = EditorState(mosaicStrokes = listOf(drawStroke, eraseStroke))
        assertTrue(state.isModified)
        assertFalse(state.mosaicStrokes[0].isEraser)
        assertTrue(state.mosaicStrokes[1].isEraser)
    }

    @Test
    fun testSpeechBubbleStylesFontsAndSearchEntries() {
        assertEquals(7, TextBubbleStyle.entries.size)
        assertEquals(9, PhotoTextFont.entries.size)

        val annotation = EditorTextAnnotation(
            id = 99L,
            text = "Hello Glimpse",
            xNorm = 0.5f,
            yNorm = 0.5f,
            colorArgb = 0xFFFFFFFF.toInt(),
            bubbleStyle = TextBubbleStyle.COMIC_BURST,
            fontStyle = PhotoTextFont.SCRIPT
        )
        assertEquals(TextBubbleStyle.COMIC_BURST, annotation.bubbleStyle)
        assertEquals(PhotoTextFont.SCRIPT, annotation.fontStyle)

        val lightSearch = EditorToolId.searchTools("light effects")
        assertTrue(lightSearch.any { it.tab == EditorTab.LIGHT_EFFECTS })

        val mosaicSearch = EditorToolId.searchTools("mosaic")
        assertTrue(mosaicSearch.any { it.tab == EditorTab.MOSAIC })
    }
}
