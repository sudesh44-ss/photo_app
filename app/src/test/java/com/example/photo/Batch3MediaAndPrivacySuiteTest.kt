package com.example.photo

import com.example.photo.engine.db.PhotoDatabaseHelper
import com.example.photo.engine.db.dao.NotePayloadCipher
import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.engine.editor.BatchWatermarkStudio
import com.example.photo.engine.editor.WatermarkPosition
import com.example.photo.engine.player.SkipSegmentType
import com.example.photo.engine.player.SponsorSegmentDetector
import com.example.photo.engine.player.SubtitleCue
import com.example.photo.engine.player.TargetSizeVideoCompressor
import com.example.photo.engine.player.VideoChapter
import com.example.photo.engine.player.VideoSkipSegment
import com.example.photo.engine.security.DecoyVaultManager
import com.example.photo.engine.security.SensitiveCredentialCategory
import com.example.photo.engine.security.SensitiveDocShieldScanner
import com.example.photo.ui.screens.player.DualSubtitleLookup
import com.example.photo.ui.screens.player.SkipSegmentPolicy
import com.example.photo.ui.screens.player.VideoDigestSummarizer
import com.example.photo.ui.screens.player.ZoomableVideoMath
import com.example.photo.ui.screens.viewer.MatchingVibeScorer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Batch3MediaAndPrivacySuiteTest {

    @Test
    fun `feature 1 sponsor detector identifies paid promotion cues and chapter markers`() {
        val cues = listOf(
            SubtitleCue(1, 5_000L, 9_000L, "Welcome back everyone to the tutorial."),
            SubtitleCue(2, 18_000L, 24_000L, "Today's video is sponsored by NordPass password manager."),
            SubtitleCue(3, 24_500L, 31_000L, "Use code GLIMPSE20 for 30% off in the link in the description."),
            SubtitleCue(4, 90_000L, 95_000L, "Now let's write our Android Jetpack Compose layout.")
        )
        val segments = SponsorSegmentDetector.detectSponsorSegments(cues = cues, durationMs = 180_000L)
        assertTrue(segments.any { it.type == SkipSegmentType.SPONSOR && it.startMs == 18_000L && it.endMs >= 31_000L })

        val chapterSegs = SponsorSegmentDetector.detectSponsorSegments(
            cues = emptyList(),
            chapters = listOf(VideoChapter(0, "Sponsor Ad Read", 10_000L, 38_000L)),
            durationMs = 120_000L
        )
        assertEquals(1, chapterSegs.size)
        assertEquals(SkipSegmentType.SPONSOR, chapterSegs.first().type)

        val sponsorSeg = chapterSegs.first()
        assertFalse(SkipSegmentPolicy.shouldAutoSkip(sponsorSeg, autoSkipIntroOutroEnabled = true, alreadyAutoSkippedKeys = emptySet(), autoSkipSponsorsEnabled = false))
        assertTrue(SkipSegmentPolicy.shouldAutoSkip(sponsorSeg, autoSkipIntroOutroEnabled = false, alreadyAutoSkippedKeys = emptySet(), autoSkipSponsorsEnabled = true))
    }

    @Test
    fun `feature 2 quick digest extracts non redundant timestamped key takeaways`() {
        val cues = listOf(
            SubtitleCue(1, 2_000L, 6_000L, "Neural networks compute weighted linear transformations followed by non-linear activations."),
            SubtitleCue(2, 20_000L, 25_000L, "Backpropagation uses the chain rule to propagate loss gradients backward through layers."),
            SubtitleCue(3, 45_000L, 51_000L, "Gradient descent updates model weights iteratively using computed learning rates."),
            SubtitleCue(4, 70_000L, 76_000L, "Regularization and dropout layers reduce overfitting during deep model training.")
        )
        val bullets = VideoDigestSummarizer.extractKeyTakeaways(cues = cues, maxBullets = 3)
        assertEquals(3, bullets.size)
        assertTrue(bullets.zipWithNext().all { (a, b) -> a.timestampMs < b.timestampMs })
        assertTrue(bullets.all { it.summaryText.length >= 16 })
    }

    @Test
    fun `feature 3 dual subtitle lookup returns original primary and translated secondary lines`() {
        val cues = listOf(
            SubtitleCue(1, 1_000L, 4_000L, originalText = "Good morning team!", translatedText = "सुप्रभात टीम!"),
            SubtitleCue(2, 6_000L, 9_000L, originalText = "Let us review the metrics.", translatedText = "आइए मेट्रिक्स की समीक्षा करें।")
        )
        val pair = DualSubtitleLookup.findActivePair(
            primaryCues = cues,
            secondaryCues = cues,
            positionMs = 2_500L,
            subtitleDelayMs = 0L
        )
        assertEquals("Good morning team!", pair.primaryText)
        assertEquals("सुप्रभात टीम!", pair.secondaryText)
    }

    @Test
    fun `feature 4 target size compressor calculates exact bounded video bitrate and resolution`() {
        val smallPlan = TargetSizeVideoCompressor.computeCompressionPlan(
            targetMb = 15,
            durationMs = 120_000L,
            sourceWidth = 1920,
            sourceHeight = 1080
        )
        val largePlan = TargetSizeVideoCompressor.computeCompressionPlan(
            targetMb = 50,
            durationMs = 120_000L,
            sourceWidth = 1920,
            sourceHeight = 1080
        )
        assertTrue(largePlan.targetVideoBitrateBps > smallPlan.targetVideoBitrateBps)
        assertTrue(smallPlan.targetShortEdgePx in 360..1080)
        assertTrue(smallPlan.targetBytes < 15L * 1024L * 1024L)
    }

    @Test
    fun `feature 5 zoomable video math clamps zoom 1x to 5x and bounds pan`() {
        val zoomed = ZoomableVideoMath.applyPinchAndPan(
            currentZoom = 2.0f,
            currentPanX = 0f,
            currentPanY = 0f,
            zoomChange = 4.0f,
            panChangeX = 9_999f,
            panChangeY = -9_999f,
            viewportWidthPx = 1080f,
            viewportHeightPx = 1920f
        )
        assertEquals(5.0f, zoomed.zoomScale, 0.001f)
        // Max pan at 5x over 1080px is (1080 * (5 - 1) * 0.5) = 2160
        assertEquals(2160f, zoomed.panX, 0.5f)
        assertEquals(-3840f, zoomed.panY, 0.5f)
        assertEquals("2.4x • Reset", ZoomableVideoMath.formatZoomPillLabel(2.4f))
    }

    @Test
    fun `feature 6 note cipher encrypts plaintext roundtrip`() {
        val secretNote = "Flight PNR XZ94K terminal 3 boarding pass"
        val encrypted = NotePayloadCipher.encrypt(secretNote)
        assertNotEquals(secretNote, encrypted)
        assertEquals(secretNote, NotePayloadCipher.decrypt(encrypted))
    }

    @Test
    fun `feature 7 sensitive doc shield detects aadhaar pan luhn card and api secrets`() {
        assertTrue(SensitiveDocShieldScanner.passesLuhnCheck("4532015112830366"))
        assertFalse(SensitiveDocShieldScanner.passesLuhnCheck("4532015112830367"))

        val aadhaarPanScan = SensitiveDocShieldScanner.scanText(
            "UIDAI Aadhaar 3456 7890 1234 • Income Tax PAN ABCDE1234F"
        )
        assertTrue(aadhaarPanScan.isSensitiveDoc)
        assertTrue(SensitiveCredentialCategory.NATIONAL_ID_AADHAAR in aadhaarPanScan.categories)
        assertTrue(SensitiveCredentialCategory.PAN_CARD in aadhaarPanScan.categories)

        val luhnScan = SensitiveDocShieldScanner.scanText("Card: 4532-0151-1283-0366 API_KEY=sk-abcdefghijklmnopqrstuvwx")
        assertTrue(luhnScan.isSensitiveDoc)
        assertTrue(SensitiveCredentialCategory.PAYMENT_CARD in luhnScan.categories)
        assertTrue(SensitiveCredentialCategory.API_SECRET_OR_PASSWORD in luhnScan.categories)
    }

    @Test
    fun `feature 8 sensitive doc shield ignores ordinary non luhn 16 digit tracking numbers`() {
        val benign = SensitiveDocShieldScanner.scanText("Order Tracking # 4532015112830367 delivered Tuesday")
        assertFalse(benign.isSensitiveDoc)
    }

    @Test
    fun `feature 8b decoy vault rejects primary pin match and isolates decoy session`() {
        val backing = HashMap<String, Any?>()
        val fakePrefs = object : android.content.SharedPreferences {
            override fun getAll(): MutableMap<String, *> = backing
            override fun getString(key: String?, defValue: String?): String? = backing[key] as? String ?: defValue
            override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? = defValues
            override fun getInt(key: String?, defValue: Int): Int = backing[key] as? Int ?: defValue
            override fun getLong(key: String?, defValue: Long): Long = backing[key] as? Long ?: defValue
            override fun getFloat(key: String?, defValue: Float): Float = backing[key] as? Float ?: defValue
            override fun getBoolean(key: String?, defValue: Boolean): Boolean = backing[key] as? Boolean ?: defValue
            override fun contains(key: String?): Boolean = backing.containsKey(key)
            override fun registerOnSharedPreferenceChangeListener(l: android.content.SharedPreferences.OnSharedPreferenceChangeListener?) {}
            override fun unregisterOnSharedPreferenceChangeListener(l: android.content.SharedPreferences.OnSharedPreferenceChangeListener?) {}
            override fun edit(): android.content.SharedPreferences.Editor = object : android.content.SharedPreferences.Editor {
                override fun putString(k: String?, v: String?) = apply { if (k != null) backing[k] = v }
                override fun putStringSet(k: String?, v: MutableSet<String>?) = apply { if (k != null) backing[k] = v }
                override fun putInt(k: String?, v: Int) = apply { if (k != null) backing[k] = v }
                override fun putLong(k: String?, v: Long) = apply { if (k != null) backing[k] = v }
                override fun putFloat(k: String?, v: Float) = apply { if (k != null) backing[k] = v }
                override fun putBoolean(k: String?, v: Boolean) = apply { if (k != null) backing[k] = v }
                override fun remove(k: String?) = apply { if (k != null) backing.remove(k) }
                override fun clear() = apply { backing.clear() }
                override fun commit(): Boolean = true
                override fun apply() {}
            }
        }
        val decoy = DecoyVaultManager(fakePrefs)
        assertFalse(decoy.setDecoyPassword("1234") { it == "1234" })
        assertFalse(decoy.hasDecoyPassword.value)

        assertTrue(decoy.setDecoyPassword("9876") { it == "1234" })
        assertTrue(decoy.hasDecoyPassword.value)
        assertTrue(decoy.verifyDecoyPassword("9876"))
        assertFalse(decoy.verifyDecoyPassword("1234"))

        decoy.activateDecoySession()
        assertTrue(decoy.isDecoyModeActive.value)
        decoy.deactivateDecoySession()
        assertFalse(decoy.isDecoyModeActive.value)
    }

    @Test
    fun `feature 9 batch watermark placement computes clean bottom right and center coordinates`() {
        val br = BatchWatermarkStudio.computeStampOrigin(
            canvasWidth = 1000,
            canvasHeight = 800,
            stampWidth = 200f,
            stampHeight = 40f,
            marginPx = 30f,
            position = WatermarkPosition.BOTTOM_RIGHT
        )
        assertEquals(770f, br.x, 0.1f)
        assertEquals(730f, br.y, 0.1f)

        val center = BatchWatermarkStudio.computeStampOrigin(
            canvasWidth = 1000,
            canvasHeight = 800,
            stampWidth = 200f,
            stampHeight = 40f,
            marginPx = 30f,
            position = WatermarkPosition.CENTER
        )
        assertEquals(400f, center.x, 0.1f)
        assertEquals(380f, center.y, 0.1f)
    }

    @Test
    fun `feature 10 vibe matcher boosts same day matching outfit score over distant random frame`() {
        val sameDayOutfit = MatchingVibeScorer.computeVibeMatchScore(
            visualCosine = 0.84f,
            colorCosine = 0.90f,
            timestampDeltaMs = 2L * 3_600_000L
        )
        val distantUnrelated = MatchingVibeScorer.computeVibeMatchScore(
            visualCosine = 0.25f,
            colorCosine = 0.30f,
            timestampDeltaMs = 200L * 3_600_000L
        )
        assertTrue(sameDayOutfit > 0.80f)
        assertTrue(sameDayOutfit > distantUnrelated)
        assertEquals(
            "Same-Day Outfit",
            MatchingVibeScorer.buildReasonLabel(0.84f, 0.85f, 3L * 3_600_000L)
        )
    }

    @Test
    fun `database version is at least 45 and development registry documents all 10 batch 3 additions`() {
        assertTrue(PhotoDatabaseHelper.DATABASE_VERSION >= 45)
        val v6Additions = DevelopmentRegistry.recentAdditions.filter { it.version == "v6.0.0" }
        assertNotNull(v6Additions)
        assertEquals(10, v6Additions.size)
    }
}
