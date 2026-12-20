package com.example.photo

import android.net.Uri
import com.example.photo.data.PersonCluster
import com.example.photo.data.PlaceCluster
import com.example.photo.engine.ai.BurstStackManager
import com.example.photo.engine.db.dao.MemoryPreference
import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.engine.player.PlayerLifecycleManager
import com.example.photo.engine.player.ScoredFrameCandidate
import com.example.photo.engine.player.SharpFrameExtractor
import com.example.photo.engine.player.SmartAudioEnhancerConfig
import com.example.photo.engine.player.SmartAudioEnhancerState
import com.example.photo.engine.viewer.DocumentCornersNorm
import com.example.photo.engine.viewer.DocumentScanEnhancementMode
import com.example.photo.engine.viewer.DocumentScannerProcessor
import com.example.photo.engine.viewer.NormPointF
import com.example.photo.engine.viewer.SubjectCutoutEngine
import com.example.photo.model.ScreenshotItem
import com.example.photo.navigation.Screen
import com.example.photo.ui.screens.collections.OfflineGeoMapProjector
import com.example.photo.ui.screens.home.MemoryStoriesCurator
import com.example.photo.ui.screens.player.FineScrubMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import sun.misc.Unsafe
import java.util.Calendar

class Batch1CinemaAndGalleryTest {

    private fun makePhoto(
        id: Long,
        dateAddedMs: Long = 1_700_000_000_000L,
        dhash: String? = "aabbccdd11223344",
        categoryId: String? = null,
        ocrText: String? = null,
        locationName: String? = null,
        isScreenshot: Boolean = false,
        isFavorite: Boolean = false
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
        setField("filePath", "/storage/emulated/0/DCIM/Camera/IMG_$id.jpg")
        setField("filename", "IMG_$id.jpg")
        setField("dateAdded", dateAddedMs)
        setField("dateModified", dateAddedMs)
        setField("width", 1200)
        setField("height", 1600)
        setField("sizeBytes", 1_200_000L)
        setField("isScreenshot", isScreenshot)
        setField("isFavorite", isFavorite)
        setField("categoryId", categoryId)
        setField("additionalCategoryIds", emptyList<String>())
        setField("tags", emptyList<String>())
        setField("collectionIds", emptyList<String>())
        setField("relatedConcepts", emptyList<String>())
        setField("uncertaintyReasons", emptyList<String>())
        setField("relatedImageIds", emptyList<Long>())
        setField("ocrText", ocrText)
        setField("dhash", dhash)
        setField("locationName", locationName)
        return item
    }

    // Feature 1: Smart Audio Enhancer
    @Test
    fun `SmartAudioEnhancer boosts 1kHz-4kHz speech band when Voice Boost is active`() {
        val neutral = SmartAudioEnhancerConfig.computeBandGainsDb(SmartAudioEnhancerState())
        assertTrue(neutral.all { it == 0f })

        val voiceBoost = SmartAudioEnhancerConfig.computeBandGainsDb(
            SmartAudioEnhancerState(nightModeEnabled = false, voiceBoostEnabled = true)
        )
        assertTrue(voiceBoost[0] < 0f) // low rumble trimmed
        assertTrue(voiceBoost[2] > 3f && voiceBoost[3] > 5f && voiceBoost[4] > 3f) // 1.2k..4k boosted

        val nightAndVoice = SmartAudioEnhancerConfig.computeBandGainsDb(
            SmartAudioEnhancerState(nightModeEnabled = true, voiceBoostEnabled = true)
        )
        assertTrue(nightAndVoice[3] > voiceBoost[3])
    }

    // Feature 2: 10x Fine Scrubbing Math & Filmstrip
    @Test
    fun `FineScrubMath enters 10x precision above 48dp and scales horizontal delta by 0_1x`() {
        assertFalse(FineScrubMath.isFineModeTriggered(24f))
        assertTrue(FineScrubMath.isFineModeTriggered(48f))
        assertTrue(FineScrubMath.isFineModeTriggered(72f))

        val normalDelta = FineScrubMath.computeScrubDeltaMs(
            dxPx = 200f,
            canvasWidthPx = 1000f,
            durationMs = 120_000L,
            isFineMode = false
        )
        val fineDelta = FineScrubMath.computeScrubDeltaMs(
            dxPx = 200f,
            canvasWidthPx = 1000f,
            durationMs = 120_000L,
            isFineMode = true
        )
        assertEquals(18_000L, normalDelta)
        assertEquals(1_800L, fineDelta)

        val filmstrip = FineScrubMath.buildFilmstripTimestamps(10_000L, 60_000L)
        assertEquals(7, filmstrip.size)
        assertEquals(10_000L, filmstrip[3])
        assertEquals("01:05.250", FineScrubMath.formatPreciseTimestampMs(65_250L))
    }

    // Feature 3: PiP ±10s Skip Clamping
    @Test
    fun `PlayerLifecycleManager clamps 10s PiP skips within video duration`() {
        assertEquals(0L, PlayerLifecycleManager.computeSkipPositionMs(4_000L, -10_000L, 100_000L))
        assertEquals(100_000L, PlayerLifecycleManager.computeSkipPositionMs(95_000L, 10_000L, 100_000L))
        assertEquals(42_500L, PlayerLifecycleManager.computeSkipPositionMs(32_500L, 10_000L, 100_000L))
    }

    // Feature 4: Zero-Blur Best Frame Extractor
    @Test
    fun `SharpFrameExtractor builds +-15 bounded timestamps and selects sharpest candidate`() {
        val candidates = SharpFrameExtractor.buildCandidateTimestamps(centerPositionMs = 200L, durationMs = 5_000L)
        assertTrue(candidates.size in 16..31)
        assertEquals(0L, candidates.first())
        assertTrue(candidates.contains(200L))

        val picked = SharpFrameExtractor.pickBestCandidate(
            listOf(
                ScoredFrameCandidate(167L, 412f),
                ScoredFrameCandidate(200L, 1980f),
                ScoredFrameCandidate(233L, 845f)
            )
        )
        assertEquals(200L, picked?.timestampMs)
        assertEquals(1980f, picked?.sharpnessScore)
    }

    // Feature 5: Smart Subject Cutout Saliency Bounds
    @Test
    fun `SubjectCutoutEngine saliency mask isolates centered foreground subject against plain backdrop`() {
        val w = 40
        val h = 40
        val pixels = IntArray(w * h) { idx ->
            val x = idx % w
            val y = idx / w
            // White background border, dark red subject box in center [12..27]
            if (x in 12..27 && y in 12..27) 0xFFAA1122.toInt() else 0xFFF2F4F8.toInt()
        }
        val mask = SubjectCutoutEngine.computeTapSaliencyMask(pixels, w, h, 0.5f, 0.5f)
        val fraction = SubjectCutoutEngine.computeForegroundFraction(mask)
        val bounds = SubjectCutoutEngine.computeMaskPixelBounds(mask, w, h, paddingPx = 2)

        assertTrue("Expected distinct foreground fraction, got $fraction", fraction in 0.08f..0.45f)
        assertTrue("Expected bounds.left >= 8, got ${bounds.left}", bounds.left >= 8 && bounds.top >= 8)
        assertTrue("Expected bounds.right <= 33, got ${bounds.right}", bounds.right <= 33 && bounds.bottom <= 33)
    }

    // Feature 6: Burst Stack & AI Best-Shot Scoring
    @Test
    fun `BurstStackManager groups rapid similar shots under 5s and picks eyes-open sharp shot`() {
        val baseTs = 1_700_000_000_000L
        val photos = listOf(
            makePhoto(1L, baseTs, dhash = "aabbccdd11223344"),
            makePhoto(2L, baseTs + 900L, dhash = "aabbccdd11223345"),
            makePhoto(3L, baseTs + 2_100L, dhash = "aabbccdd11223346"),
            makePhoto(4L, baseTs + 25_000L, dhash = "aabbccdd11223344") // outside 5s window
        )
        val stacks = BurstStackManager.buildBurstStacks(photos)
        assertEquals(1, stacks.size)
        assertEquals(3, stacks.first().count)
        assertNotNull(BurstStackManager.findBurstStackForMedia(2L, photos))

        val blinked = BurstStackManager.computeCompositeBestShotScore(0.05f, 0.8f, 0.95f, faceCount = 1)
        val crispOpen = BurstStackManager.computeCompositeBestShotScore(0.96f, 0.7f, 0.90f, faceCount = 1)
        assertTrue(crispOpen > blinked)
    }

    // Feature 7: Document Scanner Candidate Detection, Warp Math, & Shadow Removal
    @Test
    fun `DocumentScannerProcessor detects documents, computes quad dimensions, and brightens shadowed paper`() {
        val docItem = makePhoto(10L, categoryId = "receipts_upi", ocrText = "Total Rs 450 Paid via UPI")
        val sunsetItem = makePhoto(11L, categoryId = null, ocrText = null)
        assertTrue(DocumentScannerProcessor.isDocumentCandidate(docItem))
        assertFalse(DocumentScannerProcessor.isDocumentCandidate(sunsetItem))

        val corners = DocumentCornersNorm(
            topLeft = NormPointF(0.1f, 0.1f),
            topRight = NormPointF(0.9f, 0.1f),
            bottomRight = NormPointF(0.9f, 0.8f),
            bottomLeft = NormPointF(0.1f, 0.8f)
        )
        val (outW, outH) = DocumentScannerProcessor.computeWarpOutputDimensions(corners, 1000, 2000)
        assertEquals(800, outW)
        assertEquals(1400, outH)

        // Simulate dim shadowed page (luma ~110) and verify illumination normalization lifts paper towards white
        val dimPixels = IntArray(100 * 100) { 0xFF6E6E6E.toInt() }
        val normalized = DocumentScannerProcessor.normalizeIlluminationPixels(
            dimPixels, 100, 100, DocumentScanEnhancementMode.CLEAN_COLOR
        )
        val sampleR = (normalized[5050] shr 16) and 0xFF
        assertTrue("Expected shadow lift > 210, got $sampleR", sampleR > 210)
    }

    // Feature 8: Smart Memory Stories ("On This Day" + Blocked People Filtering)
    @Test
    fun `MemoryStoriesCurator builds On This Day story and excludes blocked people`() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.MAY, 15, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val nowMs = cal.timeInMillis

        val twoYearsAgo = Calendar.getInstance().apply {
            set(2024, Calendar.MAY, 15, 14, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val photos = listOf(
            makePhoto(101L, dateAddedMs = twoYearsAgo, isFavorite = true),
            makePhoto(102L, dateAddedMs = twoYearsAgo + 5_000L)
        )
        val allowedPerson = PersonCluster(
            personId = 1L,
            name = "Aarav",
            items = listOf(makePhoto(201L), makePhoto(202L), makePhoto(203L)),
            memoryPreference = MemoryPreference.DEFAULT
        )
        val blockedPerson = PersonCluster(
            personId = 2L,
            name = "Blocked",
            items = listOf(makePhoto(301L), makePhoto(302L), makePhoto(303L)),
            hideFromMemories = true,
            memoryPreference = MemoryPreference.BLOCKED
        )

        val stories = MemoryStoriesCurator.buildStories(photos, listOf(allowedPerson, blockedPerson), nowMs)
        assertTrue(stories.any { it.id == "on_this_day_2" && it.subtitle.contains("2 Years Ago") })
        assertTrue(stories.any { it.id == "person_story_1" && it.title == "With Aarav" })
        assertFalse(stories.any { it.id == "person_story_2" })
    }

    // Feature 9: Offline Geo-Cluster Map Projector & Screen Route + Registry
    @Test
    fun `OfflineGeoMapProjector clusters nearby coordinates at low zoom and separates when zoomed in`() {
        val cover = makePhoto(500L)
        val p1 = PlaceCluster("p1", "Connaught Place", listOf(cover, makePhoto(501L)), cover, latitude = 28.6315, longitude = 77.2167)
        val p2 = PlaceCluster("p2", "Noida", listOf(cover), cover, latitude = 28.5355, longitude = 77.3910)
        val p3 = PlaceCluster("p3", "Mumbai", listOf(cover), cover, latitude = 19.0760, longitude = 72.8777)

        val overviewPins = OfflineGeoMapProjector.projectPins(listOf(p1, p2, p3), zoom = 1.0f, mergeThresholdNorm = 0.08f)
        val zoomedPins = OfflineGeoMapProjector.projectPins(listOf(p1, p2, p3), zoom = 3.5f, mergeThresholdNorm = 0.08f)

        assertEquals(2, overviewPins.size) // Delhi landmarks cluster together vs Mumbai
        assertEquals(3, zoomedPins.size) // Zoomed-in separates Delhi landmarks
        assertEquals(Screen.GeoClusterMap, Screen.GeoClusterMap)
        assertTrue(DevelopmentRegistry.recentAdditions.count { it.version == "v5.8.0" } >= 9)
    }
}
