package com.example.photo

import androidx.compose.ui.geometry.Offset
import com.example.photo.engine.capture.GhostClipboardCaptureEngine
import com.example.photo.engine.db.PhotoDatabaseHelper
import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.engine.player.VideoSmartPlaybackAssist
import com.example.photo.engine.security.AuthenticityVerdict
import com.example.photo.engine.security.ProofOfAuthenticityEngine
import com.example.photo.engine.vault.ShamirSecretSharingEngine
import com.example.photo.engine.viewer.DetectedSmartEntity
import com.example.photo.engine.viewer.SmartEntityType
import com.example.photo.engine.viewer.SmartGalleryActionKind
import com.example.photo.engine.viewer.SmartGalleryActionResolver
import com.example.photo.ui.screens.viewer.CompareSplitTransformMath
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.SecureRandom

class MagicFeaturesV7Test {

    @Test
    fun shamir2of2_splitsAndRecoversExactSecretAndRejectsWrongShareB() {
        val secret = ByteArray(32) { idx -> (idx * 7 + 13).toByte() }
        val (shareA, shareB) = ShamirSecretSharingEngine.split2of2(secret, SecureRandom(ByteArray(8) { 42 }))

        assertTrue(shareA.startsWith("GLIMPSE-SS2-A:"))
        assertTrue(shareB.startsWith("GLIMPSE-SS2-B:"))

        val recovered = ShamirSecretSharingEngine.combine2of2(shareA, shareB)
        assertNotNull(recovered)
        assertArrayEquals(secret, recovered)

        // Swapping prefixes or modifying 1 character must not recover the original secret
        val mutatedShareB = shareB.dropLast(1) + if (shareB.last() == 'A') 'B' else 'A'
        val wrongRecovered = ShamirSecretSharingEngine.combine2of2(shareA, mutatedShareB)
        if (wrongRecovered != null) {
            assertFalse(wrongRecovered.contentEquals(secret))
        }
    }

    @Test
    fun proofOfAuthenticity_signsAndDetectsTamperingVersusUntouchedCapture() {
        val key = ByteArray(32) { it.toByte() }
        val originalBytes = "original camera jpeg payload bytes".toByteArray()
        val tamperedBytes = "ai-edited jpeg payload bytes!".toByteArray()

        val origSha = ProofOfAuthenticityEngine.computeSha256Hex(originalBytes)
        val tamperedSha = ProofOfAuthenticityEngine.computeSha256Hex(tamperedBytes)
        val payload = ProofOfAuthenticityEngine.buildCanonicalProvenancePayload(
            sha256Hex = origSha,
            width = 4000,
            height = 3000,
            hasCameraExif = true,
            capturedAtMs = 1_780_000_000_000L,
            sourceTag = "Camera"
        )
        val sig = ProofOfAuthenticityEngine.signPayloadWithRawKey(payload, key)
        assertTrue(ProofOfAuthenticityEngine.verifyPayloadWithRawKey(payload, sig, key))

        val cleanReport = ProofOfAuthenticityEngine.evaluatePureVerification(
            storedStatus = AuthenticityVerdict.VERIFIED_CAMERA_CAPTURE.dbStatus,
            storedSignature = sig,
            storedSha256 = origSha,
            currentSha256 = origSha,
            signatureMatches = true,
            isGlimpseEdited = false,
            sealedAtMs = 1_780_000_000_000L
        )
        assertEquals(AuthenticityVerdict.VERIFIED_CAMERA_CAPTURE, cleanReport.verdict)
        assertTrue(cleanReport.hasHardwareKeystoreSignature)

        val tamperedReport = ProofOfAuthenticityEngine.evaluatePureVerification(
            storedStatus = AuthenticityVerdict.VERIFIED_CAMERA_CAPTURE.dbStatus,
            storedSignature = sig,
            storedSha256 = origSha,
            currentSha256 = tamperedSha,
            signatureMatches = true,
            isGlimpseEdited = false,
            sealedAtMs = 1_780_000_000_000L
        )
        assertEquals(AuthenticityVerdict.TAMPERED_OR_MODIFIED, tamperedReport.verdict)
    }

    @Test
    fun videoSmartPlaybackAssist_autoRewindsOnlyAfter15sPauseAndMapsEdgeWheelBounds() {
        // Short pause (8s) -> no rewind
        assertNull(VideoSmartPlaybackAssist.computeResumeRewindTargetMs(45_000L, 8_000L))
        // 20s pause at 45s -> rewinds 3s to 42s
        assertEquals(42_000L, VideoSmartPlaybackAssist.computeResumeRewindTargetMs(45_000L, 20_000L))
        // Clamped at 0ms near start
        assertEquals(0L, VideoSmartPlaybackAssist.computeResumeRewindTargetMs(2_000L, 25_000L))

        // Edge wheel drag upward (negative dy) seeks forward capped at +30s
        assertEquals(30_000L, VideoSmartPlaybackAssist.mapWheelDragToSeekDeltaMs(-1_200f))
        // Drag downward seeks backward capped at -30s
        assertEquals(-30_000L, VideoSmartPlaybackAssist.mapWheelDragToSeekDeltaMs(1_200f))
        assertEquals("+5s", VideoSmartPlaybackAssist.formatSeekDeltaLabel(5_000L))
        assertEquals("-4s", VideoSmartPlaybackAssist.formatSeekDeltaLabel(-4_000L))
    }

    @Test
    fun smartGalleryActionResolver_resolvesSingleBestContextualAction() {
        val phoneAction = SmartGalleryActionResolver.resolvePrimaryActionFromSignals(
            ocrText = null,
            isScreenshot = true,
            isSelfie = false,
            entities = listOf(
                DetectedSmartEntity(SmartEntityType.PHONE, "+919876543210", "+91 98765 43210", "Copy • +91 98765 43210")
            ),
            isDocumentCandidate = false,
            isCutoutEligible = false
        )
        assertEquals(SmartGalleryActionKind.CALL_OR_COPY_PHONE, phoneAction?.kind)

        val linkAction = SmartGalleryActionResolver.resolvePrimaryActionFromSignals(
            ocrText = null,
            isScreenshot = true,
            isSelfie = false,
            entities = listOf(
                DetectedSmartEntity(SmartEntityType.URL, "https://example.com", "example.com", "Copy Link • example.com")
            ),
            isDocumentCandidate = false,
            isCutoutEligible = false
        )
        assertEquals(SmartGalleryActionKind.TRACK_OR_OPEN_LINK, linkAction?.kind)

        val docAction = SmartGalleryActionResolver.resolvePrimaryActionFromSignals(
            ocrText = "Lecture Notes on Distributed Systems and Quorum Protocols",
            isScreenshot = true,
            isSelfie = false,
            entities = emptyList(),
            isDocumentCandidate = true,
            isCutoutEligible = false
        )
        assertEquals(SmartGalleryActionKind.CLEAN_AND_COPY_TEXT, docAction?.kind)

        val selfieAction = SmartGalleryActionResolver.resolvePrimaryActionFromSignals(
            ocrText = null,
            isScreenshot = false,
            isSelfie = true,
            entities = emptyList(),
            isDocumentCandidate = false,
            isCutoutEligible = true
        )
        assertEquals(SmartGalleryActionKind.CUTOUT_STICKER, selfieAction?.kind)
    }

    @Test
    fun compareSplitTransformMath_andGhostCacheAndRegistryV780() {
        assertEquals(6f, CompareSplitTransformMath.calculateNextScale(4f, 2f), 0.001f)
        assertEquals(Offset.Zero, CompareSplitTransformMath.calculateNextOffset(Offset(40f, 40f), Offset(10f, 10f), 1.0f))
        assertEquals(2.5f, CompareSplitTransformMath.toggleDoubleTapScale(1.0f), 0.001f)
        assertEquals(1.0f, CompareSplitTransformMath.toggleDoubleTapScale(2.5f), 0.001f)

        val tempDir = File(System.getProperty("java.io.tmpdir"), "ghost_clip_test_${System.nanoTime()}").apply { mkdirs() }
        val oldFile = File(tempDir, GhostClipboardCaptureEngine.buildGhostCacheFilename(1000L)).apply {
            writeText("old")
            setLastModified(1000L)
        }
        val freshFile = File(tempDir, GhostClipboardCaptureEngine.buildGhostCacheFilename(5_000_000L)).apply {
            writeText("new")
            setLastModified(5_000_000L)
        }
        val deleted = GhostClipboardCaptureEngine.pruneExpiredGhostFiles(tempDir, nowMs = 5_000_100L)
        assertEquals(1, deleted)
        assertFalse(oldFile.exists())
        assertTrue(freshFile.exists())
        tempDir.deleteRecursively()

        assertTrue(PhotoDatabaseHelper.DATABASE_VERSION >= 47)
        val versions = DevelopmentRegistry.recentAdditions.map { it.version }.toSet()
        listOf("v7.1.0", "v7.2.0", "v7.3.0", "v7.4.0", "v7.5.0", "v7.6.0", "v7.7.0", "v7.8.0").forEach { v ->
            assertTrue("Missing registry version $v", v in versions)
        }
    }
}
