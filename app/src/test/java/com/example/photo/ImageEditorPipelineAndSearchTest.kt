package com.example.photo

import android.media.ExifInterface
import com.example.photo.engine.editor.AskCommandInterpreter
import com.example.photo.engine.editor.AutoEnhancePreset
import com.example.photo.engine.editor.CropAspectRatio
import com.example.photo.engine.editor.CropHandle
import com.example.photo.engine.editor.CropRectNorm
import com.example.photo.engine.editor.EditorState
import com.example.photo.engine.editor.EditorStroke
import com.example.photo.engine.editor.EditorTab
import com.example.photo.engine.editor.EditorTextAnnotation
import com.example.photo.engine.editor.EditorToolId
import com.example.photo.engine.editor.FilterPreset
import com.example.photo.engine.editor.ImageEditorPipeline
import com.example.photo.engine.editor.NormalizedPoint
import com.example.photo.engine.editor.PerspectiveQuad
import com.example.photo.engine.editor.StrokeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageEditorPipelineAndSearchTest {

    @Test
    fun all21FilterPresetsProduceValid20ElementMatricesAndBlend() {
        assertEquals(21, FilterPreset.entries.size)
        val original = FilterPreset.ORIGINAL.colorMatrix20()
        assertEquals(20, original.size)
        assertEquals(1f, original[0], 0.001f)
        assertEquals(0f, original[1], 0.001f)

        val astroZero = FilterPreset.ASTRO.blendedMatrix20(0f)
        assertEquals(1f, astroZero[0], 0.001f)
        val astroFull = FilterPreset.ASTRO.blendedMatrix20(1f)
        assertTrue(astroFull[14] > astroFull[4]) // cool astro blue channel exceeds red shift
    }

    @Test
    fun toolSearchFindsAllCategoriesAndFiltersRankedByRelevance() {
        val perspective = EditorToolId.searchTools("perspective")
        assertTrue(perspective.isNotEmpty())
        assertEquals(EditorToolId.CROP_PERSPECTIVE, perspective.first().toolId)

        val eraser = EditorToolId.searchTools("magic eraser")
        assertEquals(EditorToolId.ACT_MAGIC_ERASER, eraser.first().toolId)

        val skinTone = EditorToolId.searchTools("skin")
        assertEquals(EditorToolId.ADJ_SKIN_TONE, skinTone.first().toolId)

        val astro = EditorToolId.searchTools("astro")
        assertEquals(FilterPreset.ASTRO, astro.first().filterPreset)
        assertEquals(EditorTab.FILTERS, astro.first().tab)

        // All 19 Adjust + 6 Crop + 8 Actions + 4 Markup + 3 Auto + 20 non-Original filters + Filters shortcut
        assertTrue(EditorToolId.searchTools("").size >= 55)
    }

    @Test
    fun askCommandInterpreterMapsNaturalCommandsCleanly() {
        val base = EditorState()

        val blurRes = AskCommandInterpreter.interpret("Blur background please", base)
        assertEquals(EditorTab.ACTIONS, blurRes.targetTab)
        assertEquals(EditorToolId.ACT_PORTRAIT_BLUR, blurRes.targetTool)
        assertTrue(blurRes.updatedState.portraitBlurAmount > 50f)

        val redactRes = AskCommandInterpreter.interpret("Redact sensitive numbers", base)
        assertEquals(EditorTab.MARKUP, redactRes.targetTab)
        assertEquals(EditorToolId.MK_REDACT, redactRes.targetTool)

        val docRes = AskCommandInterpreter.interpret("Straighten document perspective", base)
        assertEquals(EditorTab.CROP, docRes.targetTab)
        assertEquals(EditorToolId.CROP_PERSPECTIVE, docRes.targetTool)
        assertTrue(docRes.updatedState.contrast > 0f)

        val lowLightRes = AskCommandInterpreter.interpret("Fix low light shot", base)
        assertEquals(EditorTab.ADJUST, lowLightRes.targetTab)
        assertTrue(lowLightRes.updatedState.shadows > 30f && lowLightRes.updatedState.denoiseAmount > 20f)
    }

    @Test
    fun editorStateSliderClampingCropAspectAndPerspectiveIdentityWork() {
        var state = EditorState()
        assertFalse(state.isModified)
        assertTrue(state.perspectiveQuad.isIdentity)

        state = state.withSliderValue(EditorToolId.CROP_STRAIGHTEN, 99f)
        assertEquals(45f, state.straightenDeg, 0.01f)
        assertTrue(state.isModified)

        state = state.withAutoPreset(AutoEnhancePreset.DYNAMIC)
        assertEquals(AutoEnhancePreset.DYNAMIC, state.autoPreset)
        assertTrue(state.popAmount > 0f)

        val square = CropRectNorm(0f, 0f, 1f, 0.5f).constrainedToRatio(CropAspectRatio.SQUARE.ratio)
        assertEquals(square.width, square.height, 0.01f)

        val warped = PerspectiveQuad(tl = NormalizedPoint(0.15f, 0.08f))
        assertFalse(warped.isIdentity)

        val flippedV = EditorState(mirrorVertical = true)
        assertTrue(flippedV.isModified)

        val rotatedText = EditorTextAnnotation(id = 1L, text = "Hello", rotationDeg = 15f, hasBackdrop = false)
        assertEquals(15f, rotatedText.rotationDeg, 0.01f)
        assertFalse(rotatedText.hasBackdrop)
    }

    @Test
    fun eightHandleCropDetectDragMoveAndFilterAskCommandsWork() {
        val box = CropRectNorm(0.2f, 0.2f, 0.8f, 0.8f)
        // Corner, edge midpoints, and inside MOVE detection
        assertEquals(CropHandle.TL, CropRectNorm.detectHandle(box, 0.2f, 0.2f))
        assertEquals(CropHandle.TOP, CropRectNorm.detectHandle(box, 0.5f, 0.2f))
        assertEquals(CropHandle.RIGHT, CropRectNorm.detectHandle(box, 0.8f, 0.5f))
        assertEquals(CropHandle.BOTTOM, CropRectNorm.detectHandle(box, 0.5f, 0.8f))
        assertEquals(CropHandle.LEFT, CropRectNorm.detectHandle(box, 0.2f, 0.5f))
        assertEquals(CropHandle.MOVE, CropRectNorm.detectHandle(box, 0.5f, 0.5f))

        // Edge drag updates only the targeted edge in Freeform mode
        val topPulled = CropRectNorm.applyDrag(box, CropHandle.TOP, 0f, -0.1f, null)
        assertEquals(0.1f, topPulled.top, 0.001f)
        assertEquals(0.8f, topPulled.bottom, 0.001f)

        // Move drag preserves size and clamps within image bounds
        val moved = CropRectNorm.applyDrag(box, CropHandle.MOVE, 0.5f, -0.5f, 1f)
        assertEquals(0.6f, moved.width, 0.001f)
        assertEquals(0.6f, moved.height, 0.001f)
        assertEquals(1f, moved.right, 0.001f)
        assertEquals(0f, moved.top, 0.001f)

        // Ask quick prompts
        val cropRes = AskCommandInterpreter.interpret("Crop 1:1", EditorState())
        assertEquals(CropAspectRatio.SQUARE, cropRes.updatedState.aspectRatio)
        assertEquals(EditorTab.CROP, cropRes.targetTab)

        val sunsetRes = AskCommandInterpreter.interpret("Warm sunset", EditorState())
        assertEquals(FilterPreset.HONEY, sunsetRes.updatedState.filterPreset)

        val noirRes = AskCommandInterpreter.interpret("B&W Noir", EditorState())
        assertEquals(FilterPreset.ONYX, noirRes.updatedState.filterPreset)
    }

    @Test
    fun exifOrientationTransformAndMarkupEraserStrokeHitTestWork() {
        assertEquals(90f to false, ImageEditorPipeline.buildExifTransformSpec(ExifInterface.ORIENTATION_ROTATE_90))
        assertEquals(180f to false, ImageEditorPipeline.buildExifTransformSpec(ExifInterface.ORIENTATION_ROTATE_180))
        assertEquals(270f to false, ImageEditorPipeline.buildExifTransformSpec(ExifInterface.ORIENTATION_ROTATE_270))
        assertEquals(0f to true, ImageEditorPipeline.buildExifTransformSpec(ExifInterface.ORIENTATION_FLIP_HORIZONTAL))

        val s1 = EditorStroke(
            id = 1L,
            mode = StrokeMode.PEN,
            colorArgb = 0xFFFFFFFF.toInt(),
            strokeWidthNorm = 0.03f,
            points = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.3f, 0.3f))
        )
        val s2 = EditorStroke(
            id = 2L,
            mode = StrokeMode.HIGHLIGHTER,
            colorArgb = 0xFFFACC15.toInt(),
            strokeWidthNorm = 0.03f,
            points = listOf(NormalizedPoint(0.8f, 0.8f), NormalizedPoint(0.9f, 0.9f))
        )
        val remaining = EditorStroke.eraseStrokesNear(
            strokes = listOf(s1, s2),
            eraserPath = listOf(NormalizedPoint(0.21f, 0.21f)),
            hitRadiusNorm = 0.04f
        )
        assertEquals(1, remaining.size)
        assertEquals(2L, remaining.first().id)
    }

    @Test
    fun normalizedCropAspectMaintainsPixelProportionsOnPortraitCameraPhotos() {
        // Portrait 3:4 Camera photo (e.g., 3000 x 4000 px, sourceAspect = 0.75)
        val portraitAspect = 0.75f
        val squareNormRatio = CropAspectRatio.SQUARE.normalizedRatioForImage(portraitAspect)!!
        val squareBox = CropRectNorm(0f, 0f, 1f, 1f).constrainedToRatio(squareNormRatio)
        val pixelW = squareBox.width * 3000f
        val pixelH = squareBox.height * 4000f
        assertEquals(pixelW, pixelH, 2f)

        val origNormRatio = CropAspectRatio.ORIGINAL.normalizedRatioForImage(portraitAspect)!!
        assertEquals(1f, origNormRatio, 0.001f)
    }
}
