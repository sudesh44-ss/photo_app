package com.example.photo

import com.example.photo.engine.editor.NormalizedCropRect
import com.example.photo.engine.editor.VideoAdjustParams
import com.example.photo.engine.editor.VideoCropAspectRatio
import com.example.photo.engine.editor.VideoEditorState
import com.example.photo.engine.editor.VideoEffectPreset
import com.example.photo.engine.editor.VideoFilterPreset
import com.example.photo.engine.editor.VideoFontStyle
import com.example.photo.engine.editor.VideoMotionPreset
import com.example.photo.engine.editor.VideoTextAlign
import com.example.photo.engine.editor.VideoTextBackdropMode
import com.example.photo.engine.editor.VideoTextOverlaySpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoEditorEngineTest {

    @Test
    fun testUnsavedChangesDetectionAndTrimMinimumGuard() {
        val base = VideoEditorState(
            sourceUriString = "content://media/external/video/media/42",
            sourceTitle = "sample_clip.mp4",
            durationMs = 20_000L,
            trimStartMs = 0L,
            trimEndMs = 20_000L
        )
        assertFalse(base.hasUnsavedChanges)

        assertTrue(base.copy(isEnhanced = true).hasUnsavedChanges)
        assertTrue(base.copy(isStabilized = true).hasUnsavedChanges)
        assertTrue(base.copy(isMirroredHorizontally = true).hasUnsavedChanges)
        assertTrue(base.copy(selectedFilter = VideoFilterPreset.VIVID).hasUnsavedChanges)
        assertTrue(base.copy(speedMultiplier = 1.5f).hasUnsavedChanges)
        assertTrue(base.copy(textOverlays = listOf(VideoTextOverlaySpec(1L, "Hello"))).hasUnsavedChanges)

        // Trim enforcement: minimum 500ms clip duration
        val (s1, e1) = VideoEditorState.normalizeTrimRange(
            startMs = 9_800L,
            endMs = 10_000L,
            durationMs = 20_000L
        )
        assertEquals(500L, e1 - s1)
        assertTrue(base.copy(trimStartMs = 2_000L, trimEndMs = 18_000L).hasUnsavedChanges)
    }

    @Test
    fun testAspectRatioCropFittingAndMedia3NdcConversion() {
        // 16:9 landscape video cropped to 1:1 square should narrow left/right evenly
        val squareCrop = NormalizedCropRect.fittedForAspectRatio(
            targetRatio = VideoCropAspectRatio.SQUARE.ratio,
            sourceAspect = 16f / 9f
        )
        assertEquals(0f, squareCrop.top, 0.001f)
        assertEquals(1f, squareCrop.bottom, 0.001f)
        assertTrue(squareCrop.left > 0.20f)
        assertTrue(squareCrop.right < 0.80f)
        assertEquals(squareCrop.left, 1f - squareCrop.right, 0.001f)

        // Full-frame top-left [0..1] -> NDC [-1, 1, -1, 1]
        val fullNdc = VideoEditorState.toMedia3NdcBounds(NormalizedCropRect())
        assertEquals(-1f, fullNdc[0], 0.001f) // left
        assertEquals(1f, fullNdc[1], 0.001f)  // right
        assertEquals(-1f, fullNdc[2], 0.001f) // bottom
        assertEquals(1f, fullNdc[3], 0.001f)  // top

        // Top half [0, 0, 1, 0.5] -> bottomNdc = 0f, topNdc = 1f
        val topHalf = VideoEditorState.toMedia3NdcBounds(NormalizedCropRect(0f, 0f, 1f, 0.5f))
        assertEquals(0f, topHalf[2], 0.001f)
        assertEquals(1f, topHalf[3], 0.001f)
    }

    @Test
    fun testColorMatrixPresetsAndGl4x4Conversion() {
        val neutral = VideoEditorState.buildComposeColorMatrix(
            adjust = VideoAdjustParams(),
            filter = VideoFilterPreset.NONE,
            isEnhanced = false
        )
        assertEquals(1f, neutral[0], 0.001f)
        assertEquals(1f, neutral[6], 0.001f)
        assertEquals(1f, neutral[12], 0.001f)

        val bw = VideoEditorState.buildComposeColorMatrix(
            adjust = VideoAdjustParams(saturation = -1.0f),
            filter = VideoFilterPreset.NONE,
            isEnhanced = false
        )
        // Desaturated (-100) equalizes R/G/B coefficients across each row
        assertEquals(bw[0], bw[5], 0.001f)
        assertEquals(bw[1], bw[6], 0.001f)
        assertEquals(bw[2], bw[7], 0.001f)

        val gl4x4 = VideoEditorState.toGlColorMatrix4x4(bw)
        assertEquals(16, gl4x4.size)
        assertEquals(1f, gl4x4[15], 0.001f)

        // Verify all 30 filter presets (24 color + 6 monochrome) & 9 camera motion presets
        assertEquals(30, VideoFilterPreset.entries.size)
        assertEquals(24, VideoFilterPreset.entries.count { !it.isMonochrome })
        assertEquals(6, VideoFilterPreset.entries.count { it.isMonochrome })
        assertEquals(
            listOf(
                "None", "Honey", "Aura", "Vivid", "Linen", "Amber", "Playa", "Isla",
                "Thrift", "Clay", "Glow", "Palma", "Candy", "Bazaar", "Desert", "Blush",
                "Pacific", "Alpaca", "Metro", "Reel", "Modena", "Ollie", "Petal", "Warm",
                "West", "Silver", "Onyx", "Vogue", "Eiffel", "Vista"
            ),
            VideoFilterPreset.entries.map { it.label }
        )

        val westBw = VideoEditorState.buildComposeColorMatrix(
            adjust = VideoAdjustParams(),
            filter = VideoFilterPreset.WEST,
            isEnhanced = false
        )
        assertEquals(westBw[0], westBw[5], 0.001f)
        assertEquals(westBw[1], westBw[6], 0.001f)
        assertEquals(westBw[2], westBw[7], 0.001f)

        // Verify all 10 visual effect presets & 5 speed tiers
        assertEquals(10, VideoEffectPreset.entries.size)
        assertEquals(
            listOf(
                "None", "Dust mix", "Paper tear", "B&W film", "Lomo",
                "Light leak", "Chromatic", "Framed", "Layouts", "Poster"
            ),
            VideoEffectPreset.entries.map { it.label }
        )
        assertEquals(5, VideoEditorState.speedPresetTiers.size)
        assertEquals(listOf("¼X", "½X", "1X", "2X", "4X"), VideoEditorState.speedPresetTiers.map { it.first })
        assertEquals("0:17", VideoEditorState.formatClockShort(17_000L))
        assertEquals(
            listOf(0L, 5_000L, 10_000L, 15_000L, 20_000L),
            VideoEditorState.computeRulerTickMs(21_000L)
        )
        assertEquals(
            listOf(0L, 15_000L, 30_000L, 45_000L, 60_000L),
            VideoEditorState.computeRulerTickMs(60_000L)
        )

        assertEquals(9, VideoMotionPreset.entries.size)
        val zoomInStart = VideoEditorState.evaluateMotionTransform(VideoMotionPreset.ZOOM_IN, 0f)
        val zoomInEnd = VideoEditorState.evaluateMotionTransform(VideoMotionPreset.ZOOM_IN, 1f)
        assertEquals(1.0f, zoomInStart.scaleX, 0.01f)
        assertTrue(zoomInEnd.scaleX > 1.2f)

        val panLeftStart = VideoEditorState.evaluateMotionTransform(VideoMotionPreset.PAN_LEFT, 0f)
        val panLeftEnd = VideoEditorState.evaluateMotionTransform(VideoMotionPreset.PAN_LEFT, 1f)
        assertTrue(panLeftStart.translateXFraction > panLeftEnd.translateXFraction)
    }

    @Test
    fun testSynthesizeMoodWavProducesValidPcmHeader() {
        val wav = VideoEditorState.synthesizeMoodWavBytes("bright_sun", durationSec = 2, sampleRate = 8000)
        assertEquals(44 + 2 * 8000 * 2, wav.size)
        assertEquals("RIFF", String(wav, 0, 4))
        assertEquals("WAVE", String(wav, 8, 4))
        assertEquals("fmt ", String(wav, 12, 4))
        assertEquals("data", String(wav, 36, 4))

        assertEquals("00:00", VideoEditorState.formatClockMs(0L))
        assertEquals("00:21", VideoEditorState.formatClockMs(21_000L))
        assertEquals("1:01:05", VideoEditorState.formatClockMs(3_665_000L))
    }

    @Test
    fun testAllTypographyFontsAlignmentBackdropAndTrackFormatting() {
        assertEquals(17, VideoFontStyle.entries.size)
        val expectedLabels = listOf(
            "Classic", "Elegant", "Casual", "Bold", "Vintage",
            "Meme", "Script", "Modern", "Playful", "Type",
            "Serif", "Gothic", "Loud", "Fancy", "Tech", "Narrow", "Bob"
        )
        assertEquals(expectedLabels, VideoFontStyle.entries.map { it.label })

        assertEquals(VideoTextAlign.LEFT, VideoTextAlign.CENTER.next())
        assertEquals(VideoTextAlign.RIGHT, VideoTextAlign.LEFT.next())
        assertEquals(VideoTextAlign.CENTER, VideoTextAlign.RIGHT.next())

        assertEquals(VideoTextBackdropMode.SOLID_PILL, VideoTextBackdropMode.FROSTED_PILL.next())
        assertEquals(VideoTextBackdropMode.OUTLINE, VideoTextBackdropMode.SOLID_PILL.next())
        assertEquals(VideoTextBackdropMode.NONE, VideoTextBackdropMode.OUTLINE.next())
        assertEquals(VideoTextBackdropMode.FROSTED_PILL, VideoTextBackdropMode.NONE.next())

        val bloom = VideoEditorState.builtInMoodTracks.first { it.title == "Bloom" }
        assertEquals("3:30", bloom.formattedDuration)

        // Verify 19 primary + pastel color swatches & Brilliance / WhitePoint / BlackPoint grading
        assertEquals(19, VideoEditorState.textColorSwatches.size)
        assertTrue(0xFFFFFFFFL in VideoEditorState.textColorSwatches)
        assertTrue(0xFF1D4ED8L in VideoEditorState.textColorSwatches)

        val neutral = VideoEditorState.buildComposeColorMatrix(
            adjust = VideoAdjustParams(),
            filter = VideoFilterPreset.NONE,
            isEnhanced = false
        )
        val brillianceBoost = VideoEditorState.buildComposeColorMatrix(
            adjust = VideoAdjustParams(
                brilliance = 0.5f,
                whitePoint = 0.3f,
                blackPoint = -0.2f,
                tint = 0.4f,
                skinTone = 0.3f,
                blueTone = 0.25f
            ),
            filter = VideoFilterPreset.NONE,
            isEnhanced = false
        )
        assertTrue(brillianceBoost[0] != neutral[0] || brillianceBoost[4] != neutral[4])
    }
}
