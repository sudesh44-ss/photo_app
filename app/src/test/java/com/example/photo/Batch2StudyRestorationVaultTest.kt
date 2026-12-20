package com.example.photo

import android.net.Uri
import com.example.photo.engine.db.PhotoDatabaseHelper
import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.engine.editor.MagicEraserProcessor
import com.example.photo.engine.editor.PhotoUnblurUpscaler
import com.example.photo.engine.editor.UnblurScaleFactor
import com.example.photo.engine.player.AbLoopRange
import com.example.photo.engine.player.AudioSpeechSegment
import com.example.photo.engine.player.LoopAndBookmarksController
import com.example.photo.engine.player.SilenceSkipProcessor
import com.example.photo.engine.player.VideoLutEffectsEngine
import com.example.photo.engine.player.VideoLutPreset
import com.example.photo.engine.vault.EncryptedVaultBackupManager
import com.example.photo.engine.vault.XChaCha20Poly1305Cipher
import com.example.photo.engine.viewer.ExifMetadataEditor
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.screens.player.PausedFrameOcrEngine
import com.example.photo.ui.screens.settings.StorageHabitAnalyzer
import com.example.photo.ui.screens.settings.StorageSourceBucket
import com.example.photo.ui.screens.viewer.LoupeMath
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import sun.misc.Unsafe
import java.security.SecureRandom

class Batch2StudyRestorationVaultTest {

    private fun makeItem(
        id: Long,
        dateAddedMs: Long = 1_700_000_000_000L,
        sizeBytes: Long = 1_500_000L,
        width: Int = 1200,
        height: Int = 1600,
        isScreenshot: Boolean = false,
        filePath: String = "/storage/emulated/0/DCIM/Camera/IMG_$id.jpg",
        categoryId: String? = null,
        ocrText: String? = null,
        sha256: String? = null
    ): ScreenshotItem {
        val unsafeField = Unsafe::class.java.getDeclaredField("theUnsafe")
        unsafeField.isAccessible = true
        val unsafe = unsafeField.get(null) as Unsafe
        val item = unsafe.allocateInstance(ScreenshotItem::class.java) as ScreenshotItem

        fun setField(name: String, value: Any?) {
            val field = ScreenshotItem::class.java.getDeclaredField(name)
            field.isAccessible = true
            field.set(item, value)
        }

        setField("id", id)
        setField("uri", Uri.EMPTY)
        setField("filePath", filePath)
        setField("filename", "IMG_$id.jpg")
        setField("dateAdded", dateAddedMs)
        setField("dateModified", dateAddedMs)
        setField("width", width)
        setField("height", height)
        setField("sizeBytes", sizeBytes)
        setField("isScreenshot", isScreenshot)
        setField("categoryId", categoryId)
        setField("ocrText", ocrText)
        setField("sha256Hash", sha256)
        setField("additionalCategoryIds", emptyList<String>())
        setField("tags", emptyList<String>())
        setField("collectionIds", emptyList<String>())
        setField("relatedConcepts", emptyList<String>())
        setField("uncertaintyReasons", emptyList<String>())
        setField("relatedImageIds", emptyList<Long>())
        return item
    }

    // Feature 1 (Part A): Smart Silence Skipper 2.5x
    @Test
    fun `SilenceSkipProcessor detects long silent stretches and speeds up to 2_5x`() {
        val speech = listOf(
            AudioSpeechSegment(startMs = 0L, endMs = 3_000L, pcm16Mono16k = ShortArray(10)),
            AudioSpeechSegment(startMs = 9_000L, endMs = 12_000L, pcm16Mono16k = ShortArray(10))
        )
        val gaps = SilenceSkipProcessor.computeSilentIntervalsFromSpeech(speech, totalDurationMs = 12_000L)
        assertEquals(1, gaps.size)
        assertTrue(gaps.first().startMs in 3_000L..3_300L)
        assertTrue(gaps.first().endMs in 8_700L..9_000L)

        val duringSpeech = SilenceSkipProcessor.evaluatePlaybackSpeed(1_500L, 1.0f, gaps, enabled = true)
        assertFalse(duringSpeech.isSkippingSilence)
        assertEquals(1.0f, duringSpeech.targetSpeed, 0.01f)

        val duringSilence = SilenceSkipProcessor.evaluatePlaybackSpeed(5_500L, 1.0f, gaps, enabled = true)
        assertTrue(duringSilence.isSkippingSilence)
        assertEquals(2.5f, duringSilence.targetSpeed, 0.01f)
    }

    // Feature 2 (Part A): Paused-Frame OCR URL & Phone Detection
    @Test
    fun `PausedFrameOcrEngine extracts URLs and phone numbers cleanly`() {
        assertEquals(
            "https://example.com/lecture-notes?v=2",
            PausedFrameOcrEngine.extractFirstUrl("Check notes at example.com/lecture-notes?v=2")
        )
        // Explicit https URL
        assertEquals(
            "https://github.com/glimpse",
            PausedFrameOcrEngine.extractFirstUrl("Repo: https://github.com/glimpse here")
        )
        assertEquals(
            "+919876543210",
            PausedFrameOcrEngine.extractFirstPhone("Call support +91 98765-43210 today")
        )
        assertNull(PausedFrameOcrEngine.extractFirstUrl("Just plain lecture equations y = mx + c"))
    }

    // Feature 3 (Part A): A-B Loop & Bookmark Fraction
    @Test
    fun `LoopAndBookmarksController handles A-B loop bounds and triggers seamless repeat`() {
        val range = AbLoopRange().withPointA(12_000L).withPointB(20_000L)
        assertTrue(range.isActive)
        assertFalse(LoopAndBookmarksController.shouldLoopBackToA(15_000L, range))
        assertTrue(LoopAndBookmarksController.shouldLoopBackToA(20_050L, range))

        // Out-of-order Set B < A normalizes smoothly
        val flipped = AbLoopRange().withPointA(30_000L).withPointB(10_000L)
        assertEquals(10_000L, flipped.pointAMs)
        assertEquals(30_000L, flipped.pointBMs)
        assertEquals(0.25f, LoopAndBookmarksController.computeMarkerFraction(15_000L, 60_000L), 0.001f)
    }

    // Feature 4 (Part A): Real-Time OpenGL 4x4 Color LUT Matrices
    @Test
    fun `VideoLutEffectsEngine builds valid 16-float column-major OpenGL matrices for all presets`() {
        VideoLutPreset.entries.forEach { preset ->
            val mat = VideoLutEffectsEngine.buildGlColorMatrix4x4(preset)
            assertEquals(16, mat.size)
            assertEquals(1.0f, mat[15], 0.001f)
        }
        val orig = VideoLutEffectsEngine.buildGlColorMatrix4x4(VideoLutPreset.ORIGINAL)
        val bw = VideoLutEffectsEngine.buildGlColorMatrix4x4(VideoLutPreset.CRISP_MONOCHROME)
        assertEquals(1.0f, orig[0], 0.001f)
        assertTrue(bw.any { kotlin.math.abs(it - orig[0]) > 0.05f })
    }

    // Feature 5 (Part B): Magic Eraser Patch-Exemplar Inpainting & Brush Sizing
    @Test
    fun `MagicEraserProcessor reconstructs masked pixels from surrounding background`() {
        val normSmall = MagicEraserProcessor.brushDpToNormalizedWidth(12f, 360f)
        val normLarge = MagicEraserProcessor.brushDpToNormalizedWidth(64f, 360f)
        assertTrue(normLarge > normSmall)

        val w = 24
        val h = 24
        val bg = 0xFF3388CC.toInt()
        val redBlob = 0xFFFF0000.toInt()
        val mask = BooleanArray(w * h)
        val pixels = IntArray(w * h) { idx ->
            val x = idx % w
            val y = idx / w
            if (x in 10..13 && y in 10..13) {
                mask[idx] = true
                redBlob
            } else {
                bg
            }
        }
        val repaired = MagicEraserProcessor.inpaintPixelMask(pixels, mask, w, h)
        val centerAfter = repaired[11 * w + 11]
        val redCh = (centerAfter shr 16) and 0xFF
        val blueCh = centerAfter and 0xFF
        assertTrue("Expected background blue restoration (>160), got $blueCh", blueCh > 160)
        assertTrue("Expected red blob removed (<90), got $redCh", redCh < 90)
    }

    // Feature 6 (Part B): AI Unblur 2x/4x Upscale Sizing & Deconvolution
    @Test
    fun `PhotoUnblurUpscaler flags low-res photos, bounds 2x-4x dimensions, and sharpens edges`() {
        val lowRes = makeItem(1L, width = 480, height = 640, isScreenshot = false)
        val crispHd = makeItem(2L, width = 1440, height = 1920, isScreenshot = false)
        assertTrue(PhotoUnblurUpscaler.isLowResolutionOrLikelyBlurry(lowRes))
        assertFalse(PhotoUnblurUpscaler.isLowResolutionOrLikelyBlurry(crispHd))

        assertEquals(960 to 1280, PhotoUnblurUpscaler.computeTargetDimensions(480, 640, UnblurScaleFactor.SCALE_2X))
        val (w4, h4) = PhotoUnblurUpscaler.computeTargetDimensions(1200, 1600, UnblurScaleFactor.SCALE_4X)
        assertTrue(w4 <= PhotoUnblurUpscaler.MAX_RESTORED_DIM && h4 <= PhotoUnblurUpscaler.MAX_RESTORED_DIM)

        // Step edge sharpening boosts contrast around edge boundary without clipping
        val w = 12
        val h = 12
        val edgePixels = IntArray(w * h) { idx ->
            if ((idx % w) < 6) 0xFF505050.toInt() else 0xFFB0B0B0.toInt()
        }
        val out = PhotoUnblurUpscaler.applyUnblurDeconvolutionPixels(edgePixels, w, h, strength = 0.9f)
        val leftEdgeLuma = (out[5 * w + 5] shr 16) and 0xFF
        val rightEdgeLuma = (out[5 * w + 6] shr 16) and 0xFF
        assertTrue(leftEdgeLuma < 0x50)
        assertTrue(rightEdgeLuma > 0xB0)
    }

    // Feature 7 (Part B): Smart Storage Habit Insights & 1-Tap Rules
    @Test
    fun `StorageHabitAnalyzer computes per-source growth and auto-clean rule candidates`() {
        val now = 1_750_000_000_000L
        val old45Days = now - (45L * 24L * 60L * 60L * 1000L)
        val recent2Days = now - (2L * 24L * 60L * 60L * 1000L)

        val items = listOf(
            makeItem(1L, recent2Days, sizeBytes = 2_000_000L, filePath = "/storage/emulated/0/DCIM/Camera/A.jpg"),
            makeItem(2L, old45Days, sizeBytes = 400_000L, isScreenshot = true, categoryId = "receipts_upi", ocrText = "OTP 4821 paid"),
            makeItem(3L, recent2Days, sizeBytes = 500_000L, filePath = "/storage/emulated/0/Android/media/com.whatsapp/WA1.jpg", sha256 = "samehash"),
            makeItem(4L, recent2Days, sizeBytes = 500_000L, filePath = "/storage/emulated/0/Android/media/com.whatsapp/WA2.jpg", sha256 = "samehash")
        )
        val summary = StorageHabitAnalyzer.computeHabitSummary(items, nowMillis = now)
        assertEquals(3_000_000L, summary.totalWeeklyGrowthBytes)
        assertTrue(summary.archiveOtpPaymentsIds.contains(2L))
        assertEquals(setOf(4L), summary.duplicateWhatsappIds)
        assertTrue(summary.sourceStats.first { it.source == StorageSourceBucket.CAMERA }.totalBytes == 2_000_000L)
    }

    // Feature 8 (Part B): EXIF DMS Conversion & DateTime Parsing
    @Test
    fun `ExifMetadataEditor formats decimal coordinates to EXIF DMS and parses dates`() {
        val dms = ExifMetadataEditor.decimalToExifDms(28.6139)
        assertTrue(dms.startsWith("28/1,36/1,"))
        assertEquals("N", ExifMetadataEditor.resolveLatitudeRef(28.6139))
        assertEquals("S", ExifMetadataEditor.resolveLatitudeRef(-12.5))
        assertEquals("E", ExifMetadataEditor.resolveLongitudeRef(77.2090))
        assertEquals("W", ExifMetadataEditor.resolveLongitudeRef(-73.98))

        val formatted = ExifMetadataEditor.formatExifDateTime(1_700_000_000_000L)
        val parsed = ExifMetadataEditor.parseExifDateTime(formatted)
        assertNotNull(parsed)
        assertEquals(1_700_000_000_000L, parsed)
    }

    // Feature 9 (Part B): Floating 2.5x Quick-Loupe Offset & Crop Geometry
    @Test
    fun `LoupeMath floats lens 84dp above finger, flips near top edge, and computes accurate 2_5x crop window`() {
        assertEquals(144f, LoupeMath.LOUPE_DIAMETER_DP, 0.01f)
        assertEquals(84f, LoupeMath.LOUPE_OFFSET_ABOVE_DP, 0.01f)
        assertEquals(2.5f, LoupeMath.LOUPE_ZOOM_FACTOR, 0.01f)

        val normalCenter = LoupeMath.computeLoupeCenter(
            touchX = 500f,
            touchY = 900f,
            loupeDiameterPx = 300f,
            offsetAbovePx = 150f,
            containerWidthPx = 1080f,
            containerHeightPx = 1920f
        )
        assertEquals(500f, normalCenter.x, 0.1f)
        assertEquals(600f, normalCenter.y, 0.1f) // 900 - 150 - 150

        val topEdgeCenter = LoupeMath.computeLoupeCenter(
            touchX = 500f,
            touchY = 60f,
            loupeDiameterPx = 300f,
            offsetAbovePx = 150f,
            containerWidthPx = 1080f,
            containerHeightPx = 1920f
        )
        assertTrue(topEdgeCenter.y > 60f) // Flips cleanly below top bar

        val crop = LoupeMath.computeCropWindow(
            touchX = 540f,
            touchY = 960f,
            containerW = 1080f,
            containerH = 1920f,
            bmpWidth = 1080,
            bmpHeight = 1920,
            lensDiameterPx = 300f,
            zoomFactor = 2.5f
        )
        assertEquals(120, crop.srcSize.width)
        assertEquals(120, crop.srcSize.height)
        assertEquals(480, crop.srcOffset.x)
        assertEquals(900, crop.srcOffset.y)
    }

    // Feature 10 (Part B): XChaCha20-Poly1305 Authenticated Vault Encryption & Wrong-Password Rejection
    @Test
    fun `EncryptedVaultBackupManager encrypts, authenticates, and rejects wrong password or tampering`() {
        val secretPayload = "Glimpse Hidden Vault Payload • Secret Photo & Video Manifest".toByteArray(Charsets.UTF_8)
        val container = EncryptedVaultBackupManager.buildEncryptedContainer(
            password = "StrongVaultPassword123".toCharArray(),
            payloadBytes = secretPayload,
            random = SecureRandom()
        )
        val decrypted = EncryptedVaultBackupManager.decryptEncryptedContainer(
            password = "StrongVaultPassword123".toCharArray(),
            containerBytes = container
        )
        assertArrayEquals(secretPayload, decrypted)

        // Wrong password must fail Poly1305 authentication
        val wrongPwFailed = runCatching {
            EncryptedVaultBackupManager.decryptEncryptedContainer("WrongPassword".toCharArray(), container)
        }.isFailure
        assertTrue(wrongPwFailed)

        // Single-bit ciphertext tamper must fail Poly1305 authentication
        val tampered = container.copyOf()
        tampered[tampered.size - 20] = (tampered[tampered.size - 20].toInt() xor 0x01).toByte()
        val keySalt = tampered.copyOfRange(8, 24)
        val key = XChaCha20Poly1305Cipher.deriveKey256("StrongVaultPassword123".toCharArray(), keySalt, iterations = 1000)
        assertEquals(32, key.size)
        val tamperFailed = runCatching {
            EncryptedVaultBackupManager.decryptEncryptedContainer("StrongVaultPassword123".toCharArray(), tampered)
        }.isFailure
        assertTrue(tamperFailed)

        // DB v44 & all 10 v5.9.0 registry entries present
        assertTrue(PhotoDatabaseHelper.DATABASE_VERSION >= 44)
        assertTrue(DevelopmentRegistry.recentAdditions.count { it.version == "v5.9.0" } >= 10)
    }
}
