package com.example.photo

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.media3.common.Player
import com.example.photo.data.PersonCluster
import com.example.photo.data.VideoMediaItem
import com.example.photo.engine.development.DevelopmentRegistry
import com.example.photo.engine.editor.VideoEditorState
import com.example.photo.engine.intelligence.OcrTagCleaner
import com.example.photo.engine.player.UniversalPlayerFactory
import com.example.photo.engine.player.VideoDecoderMode
import com.example.photo.engine.player.VideoLoopMode
import com.example.photo.engine.update.GitHubUpdateManager
import com.example.photo.engine.viewer.SystemFolderBrowser
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.screens.collections.findPeopleMergeTargetId
import com.example.photo.ui.screens.home.MemoryStoriesCurator
import com.example.photo.ui.screens.player.AudioSubtitlesFocusSection
import com.example.photo.ui.screens.settings.formatDownloadSpeedLabel
import com.example.photo.ui.screens.settings.formatLastCheckedLabel
import com.example.photo.ui.screens.settings.formatPublishedDateLabel
import com.example.photo.ui.screens.viewer.SafeViewLockController
import com.example.photo.ui.screens.viewer.SafeViewLockPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ViewerPinPdfAndAboutFixTest {

    @Test
    fun `SafeViewLockController disables OS startLockTask screen pinning while preserving in-app lock policy`() {
        assertFalse(SafeViewLockController.startLockTaskSafe(null))
        val locked = SafeViewLockPolicy.resolveLockConstraints(isViewerLocked = true)
        assertFalse(locked.allowGallerySwipe)
        assertFalse(locked.allowDismissGesture)
        assertFalse(locked.allowDetailsScroll)
        assertFalse(locked.allowBackExit)
        assertTrue(locked.allowPinchZoomAndPan)
    }

    @Test
    fun `SystemFolderBrowser sanitizes PDF filenames, folder names, breadcrumbs, and writable paths`() {
        assertEquals(
            "Exam Notes 2026",
            SystemFolderBrowser.sanitizePdfBaseName("  Exam/Notes:2026*.pdf ")
        )
        assertEquals("Invoice_May.pdf", SystemFolderBrowser.ensurePdfFileName("Invoice_May.pdf"))
        assertEquals("Invoice_May.pdf", SystemFolderBrowser.ensurePdfFileName("Invoice_May"))
        assertEquals("Glimpse_Document.pdf", SystemFolderBrowser.ensurePdfFileName("///"))

        assertEquals("MCom_Notes", SystemFolderBrowser.sanitizeFolderName("..MCom_Notes/*"))
        assertTrue(SystemFolderBrowser.isMediaStorePdfWritableRelativePath("Documents"))
        assertTrue(SystemFolderBrowser.isMediaStorePdfWritableRelativePath("Documents/Glimpse_Exports/Notes"))
        assertTrue(SystemFolderBrowser.isMediaStorePdfWritableRelativePath("Download/Bills"))
        assertFalse(SystemFolderBrowser.isMediaStorePdfWritableRelativePath("Pictures"))

        val crumbs = SystemFolderBrowser.parseBreadcrumbs("Documents/College/Sem1")
        assertEquals(
            listOf(
                "Internal Storage" to "",
                "Documents" to "Documents",
                "College" to "Documents/College",
                "Sem1" to "Documents/College/Sem1"
            ),
            crumbs
        )
        assertEquals("Documents/College", SystemFolderBrowser.parentRelativePath("Documents/College/Sem1"))
        assertEquals("", SystemFolderBrowser.parentRelativePath("Documents"))
    }

    @Test
    fun `OcrTagCleaner drops garbled OCR noise and preserves real words, acronyms, domains, and Hindi tags`() {
        val mixed = listOf(
            "setes",
            "teiiwa",
            "aatw",
            "sretrifeise",
            "scarrirg",
            "lterary",
            "#--t",
            "#-ath",
            "#-crasen",
            "#-derndeit",
            "#-dprompts",
            "#-hixawm",
            "#-iscering",
            "#-rhwsttdere",
            "#-v585vevo",
            "receipt",
            "invoice",
            "OTP",
            "UPI",
            "PDF",
            "study-notes",
            "amazon.in",
            "Study & Notes",
            "2026",
            "रसीद"
        )
        val cleaned = OcrTagCleaner.sanitizeTags(mixed, limit = 25)
        assertFalse(cleaned.contains("setes"))
        assertFalse(cleaned.contains("teiiwa"))
        assertFalse(cleaned.contains("aatw"))
        assertFalse(cleaned.contains("sretrifeise"))
        assertFalse(cleaned.contains("scarrirg"))
        assertFalse(cleaned.contains("lterary"))
        assertFalse(cleaned.any { it.contains("crasen") || it.contains("derndeit") || it.contains("v585vevo") || it.startsWith("-") })

        assertTrue(cleaned.containsAll(listOf("receipt", "invoice", "OTP", "UPI", "PDF", "study-notes", "amazon.in", "Study & Notes", "2026", "रसीद")))
    }

    @Test
    fun `DevelopmentRegistry records v8_64_0 through v8_66_0 fixes`() {
        val versions = DevelopmentRegistry.recentAdditions.map { it.version }.toSet()
        assertTrue("v8.64.0" in versions)
        assertTrue("v8.65.0" in versions)
        assertTrue("v8.66.0" in versions)
    }

    @Test
    fun `formatPersonDisplayLabel formats inline Name (Me) without duplicating suffix`() {
        assertEquals(
            "Sudesh (Me)",
            com.example.photo.data.formatPersonDisplayLabel("Sudesh", isCurrentUser = true)
        )
        assertEquals(
            "Sudesh (Me)",
            com.example.photo.data.formatPersonDisplayLabel("Sudesh (Me)", isCurrentUser = true)
        )
        assertEquals(
            "Me",
            com.example.photo.data.formatPersonDisplayLabel("", isCurrentUser = true)
        )
        assertEquals(
            "Me",
            com.example.photo.data.formatPersonDisplayLabel("Me", isCurrentUser = true)
        )
        assertEquals(
            "Ananya",
            com.example.photo.data.formatPersonDisplayLabel("Ananya", isCurrentUser = false)
        )
        assertEquals(
            "Add name",
            com.example.photo.data.formatPersonDisplayLabel(null, isCurrentUser = false)
        )
    }

    @Test
    fun `findPeopleMergeTargetId selects nearest non-self face inside merge radius`() {
        val slots = mapOf(
            1L to Rect(0f, 0f, 100f, 100f),
            2L to Rect(120f, 0f, 220f, 100f),
            3L to Rect(240f, 0f, 340f, 100f)
        )
        assertEquals(
            2L,
            findPeopleMergeTargetId(
                draggedId = 1L,
                pointerRoot = Offset(168f, 48f),
                slotBounds = slots,
                mergeCoreRadiusPx = 40f
            )
        )
        // Hovering own slot or empty gap between slots must not trigger accidental merge
        assertNull(
            findPeopleMergeTargetId(
                draggedId = 1L,
                pointerRoot = Offset(50f, 50f),
                slotBounds = slots,
                mergeCoreRadiusPx = 40f
            )
        )
        assertNull(
            findPeopleMergeTargetId(
                draggedId = 1L,
                pointerRoot = Offset(110f, 140f),
                slotBounds = slots,
                mergeCoreRadiusPx = 30f
            )
        )
    }

    @Test
    fun `video double tap seek, 12s HUD timeout, repeat mode, and codec selector policies hold`() {
        assertEquals(12_000L, UniversalPlayerFactory.FULLSCREEN_HUD_AUTO_HIDE_MS)
        assertEquals(-15_000L, UniversalPlayerFactory.resolveDoubleTapSeekDeltaMs(tapX = 200f, containerWidth = 1080f))
        assertEquals(15_000L, UniversalPlayerFactory.resolveDoubleTapSeekDeltaMs(tapX = 800f, containerWidth = 1080f))
        assertEquals(Player.REPEAT_MODE_OFF, UniversalPlayerFactory.resolveExoRepeatMode(VideoLoopMode.OFF))
        assertEquals(Player.REPEAT_MODE_ONE, UniversalPlayerFactory.resolveExoRepeatMode(VideoLoopMode.ONE))
        assertEquals(Player.REPEAT_MODE_OFF, UniversalPlayerFactory.resolveExoRepeatMode(VideoLoopMode.ALL))
        assertNotNull(UniversalPlayerFactory.resolveMediaCodecSelector(VideoDecoderMode.AUTO))
        assertNotNull(UniversalPlayerFactory.resolveMediaCodecSelector(VideoDecoderMode.HARDWARE))
        assertNotNull(UniversalPlayerFactory.resolveMediaCodecSelector(VideoDecoderMode.SOFTWARE))

        val versions = DevelopmentRegistry.recentAdditions.map { it.version }.toSet()
        assertTrue("v8.90.0" in versions)
        assertTrue("v8.91.0" in versions)
        assertTrue("v8.92.0" in versions)
        assertTrue("v8.93.0" in versions)
        assertTrue("v8.94.0" in versions)
        assertTrue("v8.95.0" in versions)
        assertTrue("v8.96.0" in versions)
        assertTrue("v8.97.0" in versions)
        assertTrue("v8.98.0" in versions)
        assertTrue("v8.99.0" in versions)
        assertTrue("v9.0.0" in versions)
        assertTrue("v9.1.0" in versions)
        assertTrue("v9.2.0" in versions)
        assertTrue("v9.3.0" in versions)
        assertTrue("v9.4.0" in versions)
        assertTrue("v9.5.0" in versions)
        assertTrue("v9.6.0" in versions)
        assertTrue("v9.7.0" in versions)
        assertTrue("v9.8.0" in versions)
        assertTrue("v9.9.0" in versions)
        assertTrue("v10.0.0" in versions)
        assertTrue("v10.1.0" in versions)
        assertTrue("v10.2.0" in versions)
        assertTrue("v10.3.0" in versions)
        assertTrue("v10.4.0" in versions)
        assertTrue("v10.5.0" in versions)
        assertEquals(2, AudioSubtitlesFocusSection.entries.size)
        assertEquals(AudioSubtitlesFocusSection.AUDIO, AudioSubtitlesFocusSection.valueOf("AUDIO"))
        assertEquals(AudioSubtitlesFocusSection.SUBTITLES, AudioSubtitlesFocusSection.valueOf("SUBTITLES"))
    }

    @Test
    fun `app update helpers parse pre-releases and format status labels cleanly`() {
        val jsonArr = """
            [
              {"tag_name":"v2.1.0-beta1","prerelease":true,"draft":false,"name":"Beta 1","body":"Test beta","assets":[]},
              {"tag_name":"v2.0.5","prerelease":false,"draft":false,"name":"Stable 2.0.5","body":"Fixes","assets":[]}
            ]
        """.trimIndent()
        val stableOnly = GitHubUpdateManager.parseFirstEligibleReleaseFromList(jsonArr, includePreRelease = false)
        assertEquals("2.0.5", stableOnly?.versionName)
        val withBeta = GitHubUpdateManager.parseFirstEligibleReleaseFromList(jsonArr, includePreRelease = true)
        assertEquals("2.1.0-beta1", withBeta?.versionName)
        assertTrue(withBeta?.isPreRelease == true)

        assertEquals("Never checked", formatLastCheckedLabel(0L, 1_000_000L))
        assertEquals("Just now", formatLastCheckedLabel(990_000L, 1_000_000L))
        assertEquals("5 minutes ago", formatLastCheckedLabel(700_000L, 1_000_000L))
        assertEquals("2.0 MB/s", formatDownloadSpeedLabel(2L * 1024L * 1024L))
        assertEquals("Dec 18, 2026", formatPublishedDateLabel("2026-12-18T10:00:00Z"))

        val (normStart, normEnd) = VideoEditorState.normalizeTrimRange(
            startMs = 2_000L,
            endMs = 2_100L,
            durationMs = 10_000L
        )
        assertTrue(normEnd >= normStart + VideoEditorState.MIN_TRIM_DURATION_MS)
    }

    private fun storyTestPhoto(
        id: Long,
        dateAddedMs: Long,
        filename: String = "IMG_$id.jpg",
        isFavorite: Boolean = false,
        locationName: String? = null,
        bucketName: String? = "Camera",
        tags: List<String> = emptyList(),
        ocrText: String? = null,
        hasCameraExif: Boolean = true
    ): ScreenshotItem = ScreenshotItem(
        id = id,
        uri = android.net.TestUri("content://media/external/images/media/$id"),
        filePath = "/storage/emulated/0/DCIM/Camera/$filename",
        filename = filename,
        dateAdded = dateAddedMs / 1000L,
        dateModified = dateAddedMs / 1000L,
        originalDateTaken = dateAddedMs,
        isScreenshot = false,
        isFavorite = isFavorite,
        tags = tags,
        locationName = locationName,
        bucketName = bucketName,
        ocrText = ocrText,
        hasCameraExif = hasCameraExif
    )

    private fun storyTestVideo(id: Long, dateAddedSec: Long): VideoMediaItem = VideoMediaItem(
        id = id,
        uri = android.net.TestUri("content://media/external/video/media/$id"),
        filePath = "/storage/emulated/0/DCIM/Camera/VID_$id.mp4",
        filename = "VID_$id.mp4",
        durationMs = 15_000L,
        sizeBytes = 5_000_000L,
        width = 1080,
        height = 1920,
        dateAdded = dateAddedSec,
        bucketName = "Camera",
        bucketId = "cam"
    )

    @Test
    fun `MemoryStoriesCurator builds up to 10 diverse decks and sorts watched stories gray to trailing end`() {
        val nowMs = 1797600000_000L // ~Dec 2026
        val dayMs = 24L * 60L * 60L * 1000L
        val items = mutableListOf<ScreenshotItem>()
        var nextId = 1L

        // Diwali festival photos (5 items)
        repeat(5) {
            items += storyTestPhoto(nextId++, nowMs - 40 * dayMs, tags = listOf("diwali", "lights"))
        }
        // Celebration / Birthday (5 items)
        repeat(5) {
            items += storyTestPhoto(nextId++, nowMs - 55 * dayMs, ocrText = "Happy Birthday Party")
        }
        // Trip location (5 items)
        repeat(5) {
            items += storyTestPhoto(nextId++, nowMs - 70 * dayMs, locationName = "Jaipur")
        }
        // Single-day burst (14 items on one day)
        val burstDay = nowMs - 18 * dayMs
        repeat(14) { idx ->
            items += storyTestPhoto(nextId++, burstDay + idx * 60_000L, bucketName = "Camera")
        }
        // Favorites (6 items)
        repeat(6) {
            items += storyTestPhoto(nextId++, nowMs - 8 * dayMs, isFavorite = true)
        }
        // Recent month photos (8 items)
        repeat(8) {
            items += storyTestPhoto(nextId++, nowMs - 3 * dayMs)
        }
        // Distinct previous months to ensure 8-10 total stories
        repeat(5) {
            items += storyTestPhoto(nextId++, nowMs - 110 * dayMs)
        }
        repeat(5) {
            items += storyTestPhoto(nextId++, nowMs - 150 * dayMs)
        }
        repeat(5) {
            items += storyTestPhoto(nextId++, nowMs - 190 * dayMs)
        }

        val momItems = (1..5).map { storyTestPhoto(nextId++, nowMs - 25 * dayMs) }
        items.addAll(momItems)
        val momCluster = PersonCluster(personId = 10L, name = "Mom", photoCount = momItems.size, items = momItems)
        val videos = (1L..5L).map { storyTestVideo(9000L + it, nowMs / 1000L - it * 3600L) }

        val curated = MemoryStoriesCurator.buildStories(
            items = items,
            people = listOf(momCluster),
            videos = videos,
            nowMillis = nowMs
        )
        assertTrue("Expected 8-10 stories, got ${curated.size}", curated.size in 8..10)
        assertTrue(curated.all { it.items.size >= MemoryStoriesCurator.MIN_ITEMS_PER_STORY })
        assertTrue(curated.any { it.id == "festival_diwali" })
        assertTrue(curated.any { it.id == "celebration_moments" })
        assertTrue(curated.any { it.id == "person_story_10" && it.title == "Moments with Mom" })
        assertTrue(curated.any { it.id == "best_video_moments" })
        assertTrue(curated.any { it.id == "top_favorites" })

        val firstId = curated.first().id
        val resorted = MemoryStoriesCurator.applyWatchedStateAndSort(curated, setOf(firstId))
        assertFalse(resorted.first().isWatched)
        assertTrue(resorted.last().isWatched)
        assertEquals(firstId, resorted.last().id)
    }

    @Test
    fun `animated settings routes and HeartEffects summary formatters work cleanly`() {
        assertEquals(
            "Ambient glow & Neon ripples active",
            com.example.photo.ui.screens.settings.formatHeartEffectsSummary(true, true)
        )
        assertEquals(
            "Ambient light effect: On",
            com.example.photo.ui.screens.settings.formatHeartEffectsSummary(true, false)
        )
        assertEquals(
            "Neon heart ripple: On",
            com.example.photo.ui.screens.settings.formatHeartEffectsSummary(false, true)
        )
        assertEquals(
            "Both animations paused",
            com.example.photo.ui.screens.settings.formatHeartEffectsSummary(false, false)
        )
        assertNotNull(com.example.photo.navigation.Screen.YouTubePlayerSettings)
        assertNotNull(com.example.photo.navigation.Screen.HeartEffectsSettings)
        assertTrue(UniversalPlayerFactory.shouldTriggerAutoSoftwareDecoderFallback(VideoDecoderMode.AUTO, false))
        assertTrue(UniversalPlayerFactory.shouldTriggerAutoSoftwareDecoderFallback(VideoDecoderMode.HARDWARE, false))
        assertFalse(UniversalPlayerFactory.shouldTriggerAutoSoftwareDecoderFallback(VideoDecoderMode.SOFTWARE, false))
        assertFalse(UniversalPlayerFactory.shouldTriggerAutoSoftwareDecoderFallback(VideoDecoderMode.AUTO, true))

        assertFalse(com.example.photo.engine.ingestion.ImageIngestionEngine.isSupportedMediaAsset("application/octet-stream", "Main.txt.cpt", "/WhatsApp/Main.txt.cpt"))
        assertFalse(com.example.photo.engine.ingestion.ImageIngestionEngine.isSupportedMediaAsset("image/png", "Main.txt.cpt", "/WhatsApp/Databases/Main.txt.cpt"))
        assertFalse(com.example.photo.engine.ingestion.ImageIngestionEngine.isSupportedMediaAsset("text/plain", "notes.txt", "/Downloads/notes.txt"))
        assertTrue(com.example.photo.engine.ingestion.ImageIngestionEngine.isSupportedMediaAsset("image/jpeg", "IMG_2026.jpg", "/DCIM/Camera/IMG_2026.jpg"))
        assertTrue(com.example.photo.engine.ingestion.ImageIngestionEngine.isSupportedMediaAsset("image/webp", "Screenshot_1.webp", "/Pictures/Screenshots/Screenshot_1.webp"))
        assertEquals("Scanning Screenshots...", com.example.photo.model.ScanTelemetryFormatter.phaseHeadline(com.example.photo.model.ScanPhase.SCANNING_SCREENSHOTS, "Screenshots"))
        assertEquals("Scanning Non-Screenshots...", com.example.photo.model.ScanTelemetryFormatter.phaseHeadline(com.example.photo.model.ScanPhase.SCANNING_NON_SCREENSHOTS, "Camera"))

        assertEquals(
            "s3.us-west-004.backblazeb2.com",
            com.example.photo.engine.cloud.B2S3Signer.cleanEndpointHost(" HTTPS://S3.US-WEST-004.backblazeb2.com/ ")
        )
        val xml403 = "<Error><Code>AccessDenied</Code><Message>Access Denied for bucket</Message></Error>"
        val parsedXml = com.example.photo.engine.cloud.B2VaultManager.parseS3ErrorXml(xml403)
        assertEquals("AccessDenied", parsedXml.first)
        assertEquals("Access Denied for bucket", parsedXml.second)
        val msg403 = com.example.photo.engine.cloud.B2VaultManager.formatB2HttpError(
            httpCode = 403,
            bucketName = "Glimpse",
            endpoint = "s3.us-west-004.backblazeb2.com",
            errorBody = xml403
        )
        assertTrue(msg403.contains("AccessDenied"))
        assertTrue(msg403.contains("case-sensitive"))

        // v9.5.0 B2 6-Step Guide catalog & diagnostic step mapping
        assertEquals(6, com.example.photo.ui.screens.cloud.B2SetupGuideCatalog.steps.size)
        assertEquals(2, com.example.photo.ui.screens.cloud.B2SetupGuideCatalog.resolveHighlightStep("NoSuchBucket: Glimpse"))
        assertEquals(3, com.example.photo.ui.screens.cloud.B2SetupGuideCatalog.resolveHighlightStep("UnknownHostException for S3 endpoint"))
        assertEquals(4, com.example.photo.ui.screens.cloud.B2SetupGuideCatalog.resolveHighlightStep("403 Forbidden AccessDenied"))
        assertEquals(5, com.example.photo.ui.screens.cloud.B2SetupGuideCatalog.resolveHighlightStep("Do not swap keyID and applicationKey"))
        assertEquals(6, com.example.photo.ui.screens.cloud.B2SetupGuideCatalog.resolveHighlightStep("Invalid encryption passphrase"))

        // v9.6.0 SavedStateHandle ScreenBackStackCodec & InstantMediaSyncPolicy guards
        val originalStack = listOf(
            com.example.photo.navigation.Screen.TabScreen(com.example.photo.navigation.MainTab.HOME),
            com.example.photo.navigation.Screen.TabScreen(com.example.photo.navigation.MainTab.COLLECTIONS),
            com.example.photo.navigation.Screen.DeviceFolderDetail("bucket|123", "My Folder & Clips"),
            com.example.photo.navigation.Screen.VideoPlayer(
                uriString = "content://media/external/video/99",
                title = "Ep 1 | Special.mkv",
                filePath = "/storage/emulated/0/Movies/Ep 1 | Special.mkv",
                durationMs = 123_456L,
                sizeBytes = 789_000L,
                folderBucketId = "bucket|123",
                cloudOwnerSubId = null,
                cloudMediaId = 0L,
                isPrivateVaultPlayback = false
            )
        )
        val encoded = com.example.photo.navigation.ScreenBackStackCodec.encode(originalStack)
        val decoded = com.example.photo.navigation.ScreenBackStackCodec.decode(encoded)
        assertEquals(originalStack, decoded)
        assertEquals(
            listOf(com.example.photo.navigation.Screen.TabScreen(com.example.photo.navigation.MainTab.HOME)),
            com.example.photo.navigation.ScreenBackStackCodec.decode(emptyList())
        )
        assertFalse(
            com.example.photo.engine.ingestion.InstantMediaSyncPolicy.shouldRunResumeSweep(
                nowMs = 105_000L,
                lastSweepMs = 100_000L
            )
        )
        assertTrue(
            com.example.photo.engine.ingestion.InstantMediaSyncPolicy.shouldRunResumeSweep(
                nowMs = 165_000L,
                lastSweepMs = 100_000L
            )
        )
        assertFalse(
            com.example.photo.engine.ingestion.InstantMediaSyncPolicy.shouldEmitSyncEvent(
                upsertedCount = 0,
                modifiedCount = 0,
                syncVideosRequested = true,
                isResumeSweep = true
            )
        )
        assertTrue(
            com.example.photo.engine.ingestion.InstantMediaSyncPolicy.shouldEmitSyncEvent(
                upsertedCount = 1,
                modifiedCount = 0,
                syncVideosRequested = true,
                isResumeSweep = true
            )
        )

        // v9.9.0 Face clustering non-media / zero-byte filtering
        val validPhoto = storyTestPhoto(id = 701L, dateAddedMs = 1_700_000_000_000L, filename = "IMG_701.jpg")
            .copy(sizeBytes = 2048L, width = 1080)
        val cryptBackup = storyTestPhoto(id = 702L, dateAddedMs = 1_700_000_000_000L, filename = "Main.txt.cpt")
            .copy(filePath = "/WhatsApp/Databases/Main.txt.cpt", sizeBytes = 4096L)
        val emptyFile = storyTestPhoto(id = 703L, dateAddedMs = 1_700_000_000_000L, filename = "IMG_empty.jpg")
            .copy(sizeBytes = 0L, width = 0)
        val filteredFaces = com.example.photo.engine.ai.FaceScanRecoveryHelper.filterEligibleCandidates(
            items = listOf(validPhoto, cryptBackup, emptyFile),
            alreadyScanned = emptySet()
        )
        assertEquals(listOf(701L), filteredFaces.map { it.id })

        // v10.0.0 Smart chip icon action mapping & BurstScrubberPill math
        assertEquals(
            com.example.photo.ui.screens.viewer.SmartChipActionType.COPY_PHONE,
            com.example.photo.ui.screens.viewer.resolveSmartChipActionType(
                com.example.photo.engine.viewer.SmartEntityType.PHONE,
                isCallChip = false
            )
        )
        assertEquals(
            com.example.photo.ui.screens.viewer.SmartChipActionType.CALL,
            com.example.photo.ui.screens.viewer.resolveSmartChipActionType(
                com.example.photo.engine.viewer.SmartEntityType.PHONE,
                isCallChip = true
            )
        )
        assertEquals(
            Icons.Rounded.ContentCopy,
            com.example.photo.ui.screens.viewer.iconForSmartChipAction(
                com.example.photo.ui.screens.viewer.SmartChipActionType.COPY_PHONE
            )
        )
        assertEquals(
            Icons.Rounded.Call,
            com.example.photo.ui.screens.viewer.iconForSmartChipAction(
                com.example.photo.ui.screens.viewer.SmartChipActionType.CALL
            )
        )
        assertEquals(0, com.example.photo.ui.screens.viewer.BurstScrubberMath.resolveIndexForX(-10f, 200f, 5))
        assertEquals(2, com.example.photo.ui.screens.viewer.BurstScrubberMath.resolveIndexForX(100f, 200f, 5))
        assertEquals(4, com.example.photo.ui.screens.viewer.BurstScrubberMath.resolveIndexForX(250f, 200f, 5))
        assertEquals("2 / 5 • ★ Best Shot", com.example.photo.ui.screens.viewer.BurstScrubberMath.formatScrubBadgeText(1, 5, true))
        assertEquals("4 / 5", com.example.photo.ui.screens.viewer.BurstScrubberMath.formatScrubBadgeText(3, 5, false))

        // v10.2.0 PeopleDragMath edge auto-scroll & container hit-testing
        assertTrue(
            com.example.photo.ui.screens.collections.PeopleDragMath.computeEdgeAutoScrollDeltaPx(
                pointerRootY = 120f,
                containerTopY = 100f,
                containerBottomY = 1200f,
                edgeZonePx = 80f
            ) < 0f
        )
        assertTrue(
            com.example.photo.ui.screens.collections.PeopleDragMath.computeEdgeAutoScrollDeltaPx(
                pointerRootY = 1170f,
                containerTopY = 100f,
                containerBottomY = 1200f,
                edgeZonePx = 80f
            ) > 0f
        )
        assertEquals(
            0f,
            com.example.photo.ui.screens.collections.PeopleDragMath.computeEdgeAutoScrollDeltaPx(
                pointerRootY = 600f,
                containerTopY = 100f,
                containerBottomY = 1200f,
                edgeZonePx = 80f
            )
        )
        val slotMap = mapOf(
            1L to Rect(0f, 0f, 100f, 100f),
            2L to Rect(120f, 0f, 220f, 100f)
        )
        assertEquals(
            2L,
            com.example.photo.ui.screens.collections.PeopleDragMath.findHitDraggedPersonId(
                pointerRoot = Offset(160f, 40f),
                slotBounds = slotMap,
                eligibleIds = setOf(1L, 2L)
            )
        )

        // v10.3.0 MANAGE_MEDIA instant management helper
        assertFalse(
            com.example.photo.engine.storage.MediaStorageManager.hasManageMediaAccess(
                context = com.example.photo.engine.storage.MediaStorageManager::class.java.let {
                    // safe context-free overload verified via provider lambda
                    android.app.Application()
                },
                sdkInt = android.os.Build.VERSION_CODES.R,
                canManageMediaProvider = { true }
            )
        )
        assertTrue(
            com.example.photo.engine.storage.MediaStorageManager.hasManageMediaAccess(
                context = android.app.Application(),
                sdkInt = android.os.Build.VERSION_CODES.S,
                canManageMediaProvider = { true }
            )
        )

        // v10.4.0 SmartShareBundleFormatter formatting & multi-item gating
        val s1 = storyTestPhoto(id = 801L, dateAddedMs = 1_700_000_000_000L).copy(sizeBytes = 1_572_864L)
        val s2 = storyTestPhoto(id = 802L, dateAddedMs = 1_700_000_000_000L).copy(sizeBytes = 524_288L)
        assertFalse(com.example.photo.ui.components.SmartShareBundleFormatter.shouldShowBundleChooser(listOf(s1)))
        assertTrue(com.example.photo.ui.components.SmartShareBundleFormatter.shouldShowBundleChooser(listOf(s1, s2)))
        assertEquals(
            "Recent Highlights • 2 items",
            com.example.photo.ui.components.SmartShareBundleFormatter.formatHeaderSubtitle("Recent Highlights", listOf(s1, s2))
        )
        assertEquals(
            "2 items • 2.0 MB",
            com.example.photo.ui.components.SmartShareBundleFormatter.formatFullBundleSubtitle(listOf(s1, s2))
        )

        // v10.5.0 Video Watermark Removal modes, corner presets & micro-crop math
        assertEquals(3, com.example.photo.engine.editor.VideoWatermarkRemovalMode.entries.size)
        assertEquals(5, com.example.photo.engine.editor.WatermarkCornerPreset.entries.size)
        val br = com.example.photo.engine.editor.VideoWatermarkCleaner.computePresetNormalizedBox(
            com.example.photo.engine.editor.WatermarkCornerPreset.BOTTOM_RIGHT
        )
        assertNotNull(br)
        assertEquals(
            com.example.photo.engine.editor.WatermarkCornerPreset.BOTTOM_RIGHT,
            com.example.photo.engine.editor.VideoWatermarkCleaner.inferCornerPreset(br)
        )
        val tl = com.example.photo.engine.editor.VideoWatermarkCleaner.computePresetNormalizedBox(
            com.example.photo.engine.editor.WatermarkCornerPreset.TOP_LEFT
        )
        assertEquals(
            com.example.photo.engine.editor.WatermarkCornerPreset.TOP_LEFT,
            com.example.photo.engine.editor.VideoWatermarkCleaner.inferCornerPreset(tl)
        )
        val cropScale = com.example.photo.engine.editor.VideoWatermarkCleaner.buildMicroCropScale(4.0f)
        assertTrue(cropScale in 1.08f..1.10f)
    }
}
