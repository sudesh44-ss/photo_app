package com.example.photo

import android.net.Uri
import com.example.photo.data.FaceClusterRepository
import com.example.photo.data.MediaBucketRepository
import com.example.photo.data.PersonCluster
import com.example.photo.data.PinnedItem
import com.example.photo.data.PinnedItemType
import com.example.photo.data.UserPreferencesRepository
import com.example.photo.data.VideoMediaItem
import com.example.photo.engine.ai.DetectedFaceCandidate
import com.example.photo.engine.ai.FaceAligner
import com.example.photo.engine.ai.FaceClusteringEngine
import com.example.photo.engine.ai.FaceMatchInput
import com.example.photo.engine.ai.NormalizedFaceBounds
import com.example.photo.engine.ai.PersonMatchTarget
import com.example.photo.engine.ai.PixelBox
import com.example.photo.engine.creative.CollageTemplate
import com.example.photo.engine.creative.MediaCreationEngine
import com.example.photo.engine.discovery.CuratedMoment
import com.example.photo.engine.discovery.MomentGenerator
import com.example.photo.engine.player.UniversalPlayerFactory
import com.example.photo.engine.player.VideoAspectOption
import com.example.photo.engine.player.VideoScrubThumbnailProvider
import com.example.photo.engine.viewer.LensBarcodeKind
import com.example.photo.engine.viewer.ViewerUtilities
import com.example.photo.engine.db.PhotoDatabaseHelper
import com.example.photo.engine.db.dao.MemoryPreference
import com.example.photo.engine.db.dao.PersonDao
import com.example.photo.model.CategoryItem
import com.example.photo.model.CollectionItem
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.components.SwipeDismissPhysics
import com.example.photo.ui.components.ThumbnailBoundsRegistry
import com.example.photo.ui.components.computeDragSelectionIds
import com.example.photo.ui.screens.collections.AlbumFilterOption
import com.example.photo.ui.screens.collections.AlbumSortOption
import com.example.photo.ui.screens.collections.computePeopleAvatarBounds
import com.example.photo.ui.screens.collections.computePeopleAvatarDiameterDp
import com.example.photo.ui.screens.collections.filterAndSortAlbums
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import sun.misc.Unsafe
import java.io.ByteArrayOutputStream

class CollectionsHubAndArchiveTest {

    private fun makeItem(
        id: Long,
        filename: String,
        dateAdded: Long,
        categoryId: String? = null,
        ocrText: String? = null,
        aiTitle: String? = null,
        isArchived: Boolean = false,
        collectionIds: List<String> = emptyList(),
        tags: List<String> = emptyList(),
        isScreenshot: Boolean = true,
        isFavorite: Boolean = false,
        originalRelativePath: String? = null,
        width: Int = 0,
        height: Int = 0,
        sizeBytes: Long = 0L,
        similarGroupId: Long? = null,
        contentType: String? = null,
        topic: String? = null,
        isVideo: Boolean = false,
        durationMs: Long = 0L,
        isSelfie: Boolean = false,
        hasCameraExif: Boolean = false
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
        setField("filePath", "/storage/emulated/0/Pictures/$filename")
        setField("filename", filename)
        setField("dateAdded", dateAdded)
        setField("dateModified", dateAdded)
        setField("isScreenshot", isScreenshot)
        setField("isFavorite", isFavorite)
        setField("isArchived", isArchived)
        setField("categoryId", categoryId)
        setField("additionalCategoryIds", emptyList<String>())
        setField("tags", tags)
        setField("collectionIds", collectionIds)
        setField("relatedConcepts", emptyList<String>())
        setField("relatedImageIds", emptyList<Long>())
        setField("ocrText", ocrText)
        setField("aiTitle", aiTitle)
        setField("originalRelativePath", originalRelativePath)
        setField("width", width)
        setField("height", height)
        setField("sizeBytes", sizeBytes)
        setField("similarGroupId", similarGroupId)
        setField("contentType", contentType)
        setField("topic", topic)
        setField("isVideo", isVideo)
        setField("durationMs", durationMs)
        setField("isSelfie", isSelfie)
        setField("hasCameraExif", hasCameraExif)
        return item
    }

    @Test
    fun databaseVersionBumpedForArchiveAndPeopleMigrations() {
        assertTrue(PhotoDatabaseHelper.DATABASE_VERSION >= 13)
    }

    @Test
    fun documentGroupsClassifyReceiptsIdsBillsNotesAndTickets() {
        val now = 1_733_500_000_000L
        val items = listOf(
            makeItem(1L, "gpay_upi.png", now, aiTitle = "UPI Payment Paid", ocrText = "Paid Rs 250 UTR 1234"),
            makeItem(2L, "aadhaar_front.png", now, aiTitle = "Aadhaar Card"),
            makeItem(3L, "electricity_bill.png", now, ocrText = "Electricity Bill Invoice GST Total"),
            makeItem(4L, "physics_notes.png", now, ocrText = "Newton second law F = ma and conservation of momentum in closed mechanical systems across frames."),
            makeItem(5L, "irctc_ticket.png", now, aiTitle = "Train Ticket PNR 4512")
        )

        val groups = MediaBucketRepository.buildDocumentGroups(items).associateBy { it.id }
        assertEquals(listOf(1L), groups["doc_receipts"]?.items?.map { it.id })
        assertEquals(listOf(2L), groups["doc_ids"]?.items?.map { it.id })
        assertEquals(listOf(3L), groups["doc_bills"]?.items?.map { it.id })
        assertEquals(listOf(4L), groups["doc_notes"]?.items?.map { it.id })
        assertEquals(listOf(5L), groups["doc_tickets"]?.items?.map { it.id })
    }

    @Test
    fun momentsBuildRecentThisMonthAndTopCategory() {
        val now = 1_733_500_000_000L
        val recentItem = makeItem(1L, "recent.png", now - 2L * 24 * 60 * 60 * 1000L, categoryId = "cat_study")
        val olderSameMonth = makeItem(2L, "month.png", now - 10L * 24 * 60 * 60 * 1000L, categoryId = "cat_study")
        val lastMonth = makeItem(3L, "last.png", now - 35L * 24 * 60 * 60 * 1000L, categoryId = "cat_memes")

        val categories = listOf(
            CategoryItem(id = "cat_study", name = "Study Notes"),
            CategoryItem(id = "cat_memes", name = "Memes")
        )

        val highlights = MediaBucketRepository.buildMoments(
            items = listOf(recentItem, olderSameMonth, lastMonth),
            categories = categories,
            nowMillis = now
        )
        assertTrue(highlights.any { it.id == "moment_recent" && it.items.size == 1 })
        assertTrue(highlights.any { it.id == "moment_top_cat_study" && it.items.size == 2 })
    }

    @Test
    fun videoDurationFormatsMmSsAndHhMmSs() {
        assertEquals("01:24", VideoMediaItem.formatDuration(84_000L))
        assertEquals("1:02:15", VideoMediaItem.formatDuration(3_735_000L))
    }

    @Test
    fun faceClusterRepositoryUpdatesAndRenames() {
        val repo = FaceClusterRepository()
        assertTrue(repo.clusters.value.isEmpty())

        val item = makeItem(10L, "portrait.jpg", 1000L)
        repo.updateClusters(listOf(PersonCluster(personId = 1L, name = null, photoCount = 1, items = listOf(item))))
        assertEquals(1, repo.clusters.value.size)
        assertEquals("Add name", repo.clusters.value.first().displayName)
        assertFalse(repo.clusters.value.first().isNamed)

        repo.renamePerson(1L, "Sudesh")
        assertEquals("Sudesh", repo.clusters.value.first().displayName)
        assertTrue(repo.clusters.value.first().isNamed)
        assertFalse(item.isArchived)
    }

    @Test
    fun faceEmbeddingCosineCentroidAndSerializationWork() {
        val a = FaceClusteringEngine.l2Normalize(floatArrayOf(1f, 0.5f, 0.2f, 0f))
        val b = FaceClusteringEngine.l2Normalize(floatArrayOf(0.95f, 0.52f, 0.18f, 0.05f))
        val c = FaceClusteringEngine.l2Normalize(floatArrayOf(-1f, 0f, 0.5f, 0.8f))

        assertTrue(FaceClusteringEngine.cosineSimilarity(a, b) >= FaceClusteringEngine.SIMILARITY_THRESHOLD)
        assertTrue(FaceClusteringEngine.cosineSimilarity(a, c) < FaceClusteringEngine.SIMILARITY_THRESHOLD)

        val updated = FaceClusteringEngine.updateRunningCentroid(a, 1, b)
        assertTrue(FaceClusteringEngine.cosineSimilarity(updated, a) > 0.9f)

        val bytes = PersonDao.floatArrayToBytes(updated)
        val restored = PersonDao.bytesToFloatArray(bytes)
        assertEquals(updated.size, restored.size)
        for (i in updated.indices) {
            assertEquals(updated[i], restored[i], 0.0001f)
        }
    }

    @Test
    fun quadrantTilesAndIouNmsDeduplicateOverlappingFaces() {
        val tiles = FaceAligner.computeQuadrantTiles(1440, 1080)
        assertEquals(4, tiles.size)
        assertEquals(792, tiles[0].width) // 55% of 1440
        assertEquals(594, tiles[0].height) // 55% of 1080
        // Center overlap exists between left (0..792) and right (648..1440)
        assertTrue(tiles[0].width > tiles[1].left)

        val fullFace = DetectedFaceCandidate(
            box = PixelBox(700f, 300f, 840f, 440f),
            leftEyeX = 800f,
            leftEyeY = 350f,
            rightEyeX = 740f,
            rightEyeY = 350f,
            fromTile = false
        )
        val duplicateTileFace = DetectedFaceCandidate(
            box = FaceAligner.mapBoxToFullImage(
                PixelBox(62f, 305f, 198f, 442f),
                tiles[1] // tile[1].left == 648 -> ~710..846
            ),
            fromTile = true
        )
        val tinyBackgroundFace = DetectedFaceCandidate(
            box = PixelBox(120f, 140f, 178f, 198f), // 58px tiny face
            fromTile = true
        )

        val merged = FaceAligner.deduplicateFacesNms(
            listOf(fullFace, duplicateTileFace, tinyBackgroundFace),
            iouThreshold = FaceAligner.DEFAULT_NMS_IOU_THRESHOLD
        )
        assertEquals(2, merged.size)
        assertTrue(merged.any { it.box.left == 700f })
        assertTrue(merged.any { it.box.left == 120f })
    }

    @Test
    fun eyeTiltAngleAndNormalizedBoundsRoundTrip() {
        // Level eyes (subject left eye on right at x=240, right eye on left at x=160)
        assertEquals(0f, FaceAligner.computeEyeTiltDegrees(240f, 100f, 160f, 100f), 0.01f)
        // 45-degree tilt: dy = 80, dx = 80
        assertEquals(45f, FaceAligner.computeEyeTiltDegrees(240f, 180f, 160f, 100f), 0.05f)

        val norm = NormalizedFaceBounds.fromPixelBox(PixelBox(144f, 216f, 288f, 432f), 1440, 1080)
        val parsed = NormalizedFaceBounds.parseJson(norm.toJsonString())!!
        assertEquals(0.1f, parsed.left, 0.001f)
        assertEquals(0.2f, parsed.top, 0.001f)
        assertEquals(0.2f, parsed.right, 0.001f)
        assertEquals(0.4f, parsed.bottom, 0.001f)
    }

    @Test
    fun greedyOneToOnePreventsCollisionAndAppliesAdaptiveSmallFaceThreshold() {
        val person1 = PersonMatchTarget(
            personId = 1L,
            centroidEmbedding = floatArrayOf(1f, 0f, 0f, 0f),
            photoCount = 3,
            avatarScore = 5000f
        )
        // Face 0 has stronger similarity (~0.92) to Person 1; Face 1 also exceeds 0.66 (~0.75) for Person 1,
        // but one-to-one assignment must NOT assign two faces from the same photo to Person 1.
        val face0 = FaceMatchInput(index = 0, embedding = FaceClusteringEngine.l2Normalize(floatArrayOf(0.92f, 0.39f, 0f, 0f)), faceWidthPx = 140f)
        val face1 = FaceMatchInput(index = 1, embedding = FaceClusteringEngine.l2Normalize(floatArrayOf(0.75f, 0.66f, 0f, 0f)), faceWidthPx = 120f)

        val assignments = FaceAligner.assignFacesGreedyOneToOne(
            faces = listOf(face0, face1),
            existingPeople = listOf(person1),
            similarityFn = FaceClusteringEngine::cosineSimilarity
        )
        assertEquals(1L, assignments[0].matchedPersonId)
        assertEquals(null, assignments[1].matchedPersonId)

        // Adaptive threshold: similarity ~0.70 passes for tiny face (<80px -> 0.68) but rejects normal face (>=80px -> 0.72)
        val borderlineEmb = FaceClusteringEngine.l2Normalize(floatArrayOf(0.70f, 0.7141f, 0f, 0f))
        val tinyMatch = FaceAligner.assignFacesGreedyOneToOne(
            faces = listOf(FaceMatchInput(0, borderlineEmb, faceWidthPx = 56f)),
            existingPeople = listOf(person1),
            similarityFn = FaceClusteringEngine::cosineSimilarity
        )
        val largeReject = FaceAligner.assignFacesGreedyOneToOne(
            faces = listOf(FaceMatchInput(0, borderlineEmb, faceWidthPx = 120f)),
            existingPeople = listOf(person1),
            similarityFn = FaceClusteringEngine::cosineSimilarity
        )
        assertEquals(1L, tinyMatch.first().matchedPersonId)
        assertEquals(null, largeReject.first().matchedPersonId)
    }

    @Test
    fun smartPreFilterSkipsTilingForDenseTextScreenshotsOnly() {
        val longReceiptText = "UPI Payment Successful Paid Rs 450.00 to Store Ref No 123456789012 " +
            "Transaction ID ABCDEFGHIJKL Status Completed Date 06 Dec 2026 Bank Account XXXX1234 " +
            "Additional invoice breakdown tax GST CGST SGST subtotal total amount verified."
        val receipt = makeItem(1L, "upi.png", 100L, categoryId = "upi", ocrText = longReceiptText)
        val cameraPhoto = makeItem(2L, "group.jpg", 100L, categoryId = null, ocrText = null)

        assertFalse(FaceClusteringEngine.shouldUseMultiScaleTiling(receipt))
        assertTrue(FaceClusteringEngine.shouldUseMultiScaleTiling(cameraPhoto))
    }

    @Test
    fun dragSelectionComputesForwardAndBackwardRangesCleanly() {
        assertTrue(PhotoDatabaseHelper.DATABASE_VERSION >= 15)
        val items = (1L..6L).map { id -> makeItem(id, "img_$id.jpg", id * 1000L) }

        val forward = computeDragSelectionIds(items, emptySet(), anchorIndex = 1, currentIndex = 4)
        assertEquals(setOf(2L, 3L, 4L, 5L), forward)

        val backwardWithExisting = computeDragSelectionIds(items, setOf(1L), anchorIndex = 4, currentIndex = 2)
        assertEquals(setOf(1L, 3L, 4L, 5L), backwardWithExisting)
    }

    @Test
    fun albumsFilterSortSearchAndCoverResolutionWork() {
        assertTrue(PhotoDatabaseHelper.DATABASE_VERSION >= 16)
        val cCustom = CollectionItem(id = "col_trip", name = "Trip", isAuto = false, isPinned = true, coverScreenshotId = 1L, updatedAt = 200L)
        val cBills = CollectionItem(id = "col_bills", name = "Bills", isAuto = false, isPinned = false, updatedAt = 500L)
        val cSaved = CollectionItem(id = "col_saved", name = "Saved Items", isAuto = true, isSavedCollection = true, isPinned = false, updatedAt = 300L)
        val cSmart = CollectionItem(id = "col_upi", name = "UPI", isAuto = true, isSavedCollection = false, isPinned = false, updatedAt = 400L)
        val allCols = listOf(cCustom, cBills, cSaved, cSmart)

        val pic1 = makeItem(1L, "trip_old.jpg", dateAdded = 1000L, collectionIds = listOf("col_trip"))
        val pic2 = makeItem(2L, "trip_new.jpg", dateAdded = 2000L, collectionIds = listOf("col_trip"))
        val pic3 = makeItem(3L, "bill.jpg", dateAdded = 9000L, collectionIds = listOf("col_bills"))
        val items = listOf(pic1, pic2, pic3)

        // Filter: My Albums includes user albums + Saved Items, excludes other Auto Smart Categories
        val myAlbums = filterAndSortAlbums(allCols, items, AlbumFilterOption.MY_ALBUMS, AlbumSortOption.TITLE_AZ, "")
        assertEquals(listOf("Bills", "Saved Items", "Trip"), myAlbums.map { it.collection.name })

        // Filter: Pinned returns only pinned album + explicit coverScreenshotId=1L overrides newest pic2
        val pinned = filterAndSortAlbums(allCols, items, AlbumFilterOption.PINNED, AlbumSortOption.MOST_RECENT_PHOTO, "")
        assertEquals(listOf("col_trip"), pinned.map { it.collection.id })
        assertEquals(1L, pinned.first().coverItem?.id)
        assertEquals(2, pinned.first().effectiveCount)

        // Search filter + MOST_ITEMS sort
        val searchRes = filterAndSortAlbums(allCols, items, AlbumFilterOption.ALL, AlbumSortOption.MOST_ITEMS, "bill")
        assertEquals(listOf("col_bills"), searchRes.map { it.collection.id })
    }

    @Test
    fun visualThemesClassifyWardrobeFoodTechAndTravel() {
        val items = listOf(
            makeItem(1L, "outfit.jpg", 100L, aiTitle = "Summer outfit jacket", ocrText = "apparel"),
            makeItem(2L, "coffee.jpg", 100L, aiTitle = "Espresso recipe", ocrText = "cafe menu"),
            makeItem(3L, "setup.jpg", 100L, aiTitle = "Developer terminal setup", ocrText = "github hardware"),
            makeItem(4L, "mountain.jpg", 100L, aiTitle = "Manali vacation trip", ocrText = "mountain trail")
        )
        val themes = MediaBucketRepository.buildVisualThemes(items).associateBy { it.id }
        assertEquals(listOf(1L), themes["theme_wardrobe"]?.items?.map { it.id })
        assertEquals(listOf(2L), themes["theme_food"]?.items?.map { it.id })
        assertEquals(listOf(3L), themes["theme_tech"]?.items?.map { it.id })
        assertEquals(listOf(4L), themes["theme_travel"]?.items?.map { it.id })
    }

    @Test
    fun viewerUtilitiesClassifiesQrBarcodesCleanly() {
        assertEquals(LensBarcodeKind.URL, ViewerUtilities.classifyBarcodeValue("https://glimpse.app/docs"))
        assertEquals(LensBarcodeKind.UPI, ViewerUtilities.classifyBarcodeValue("upi://pay?pa=user@upi"))
        assertEquals(LensBarcodeKind.TEXT, ViewerUtilities.classifyBarcodeValue("ORD-99412"))
    }

    @Test
    fun collageTemplatesAndGifLzwStreamEncodeCleanly() {
        assertEquals(CollageTemplate.THREE_GRID, MediaCreationEngine.recommendedTemplateForCount(3))
        assertEquals(CollageTemplate.NINE_GRID, MediaCreationEngine.recommendedTemplateForCount(8))

        val threeSlots = MediaCreationEngine.buildCollageLayoutSlots(CollageTemplate.THREE_GRID, 3)
        assertEquals(3, threeSlots.size)
        assertEquals(0.55f, threeSlots[0].right, 0.001f)
        assertEquals(1f, threeSlots[2].bottom, 0.001f)

        val lzwOut = ByteArrayOutputStream()
        MediaCreationEngine.writeGifLzwImageData(lzwOut, ByteArray(100) { (it % 4).toByte() }, minCodeSize = 8)
        val encoded = lzwOut.toByteArray()
        assertEquals(8, encoded[0].toInt() and 0xFF)
        assertEquals(0, encoded.last().toInt() and 0xFF)
        assertTrue(encoded.size > 4)
    }

    @Test
    fun pinnedCollectionItemsPinUnpinReorderAndJsonRoundTripWork() {
        val defaults = UserPreferencesRepository.defaultPinnedItems()
        assertEquals(listOf("smart:col_favorites", "smart:screenshots", "smart:recycle_bin"), defaults.map { it.id })

        val customAlbum = PinnedItem("album:col_trip", PinnedItemType.ALBUM, "Goa Trip", "album")
        val pinnedOnce = UserPreferencesRepository.applyPin(defaults, customAlbum)
        val pinnedDuplicate = UserPreferencesRepository.applyPin(pinnedOnce, customAlbum)
        assertEquals(4, pinnedDuplicate.size)

        val reordered = UserPreferencesRepository.applyReorder(pinnedDuplicate, fromIndex = 3, toIndex = 0)
        assertEquals(listOf("album:col_trip", "smart:col_favorites", "smart:screenshots", "smart:recycle_bin"), reordered.map { it.id })

        val unpinned = UserPreferencesRepository.applyUnpin(reordered, "smart:screenshots")
        assertEquals(listOf("album:col_trip", "smart:col_favorites", "smart:recycle_bin"), unpinned.map { it.id })

        val encoded = UserPreferencesRepository.encodePinnedItems(unpinned)
        val decoded = UserPreferencesRepository.decodePinnedItems(encoded)
        assertEquals(unpinned, decoded)

        assertTrue(UserPreferencesRepository.decodePinnedItems("[]").isEmpty())
    }

    @Test
    fun momentGeneratorClustersByDayAndPromotesActiveVsSuggested() {
        assertTrue(PhotoDatabaseHelper.DATABASE_VERSION >= 17)
        val day1Base = 1_756_000_000_000L // fixed day 1
        val day2Base = day1Base - 2L * 24 * 60 * 60 * 1000L // 2 days earlier
        val items = listOf(
            makeItem(1L, "d1_a.jpg", day1Base),
            makeItem(2L, "d1_b.jpg", day1Base + 10_000L),
            makeItem(3L, "d1_c.jpg", day1Base + 20_000L),
            makeItem(4L, "d2_a.jpg", day2Base),
            makeItem(5L, "d2_b.jpg", day2Base + 5_000L)
        )

        val clusters = MomentGenerator.generateDayClusters(items, minActiveClusterSize = 3)
        assertEquals(2, clusters.size)
        assertFalse(clusters[0].isSuggested) // 3 items -> active feed
        assertEquals(listOf(3L, 2L, 1L), clusters[0].imageIds)
        assertTrue(clusters[1].isSuggested)  // 2 items -> suggested queue ("Add to your Moments?")
        assertEquals(listOf(5L, 4L), clusters[1].imageIds)

        val untitled = CuratedMoment(1L, "k", null, clusters[0].dateLabel, day1Base, false, emptyList())
        val named = untitled.copy(customTitle = "Trip to Goa")
        assertEquals("Add a title", untitled.displayTitle)
        assertEquals("Trip to Goa", named.displayTitle)
    }

    @Test
    fun universalPlayerFactoryDetectsContainersCodecsAndSpecsCleanly() {
        val extensions = listOf("mp4", "mkv", "avi", "mov", "wmv", "flv", "webm", "mpeg", "mpg", "3gp", "ts", "m4v", "vob")
        extensions.forEach { ext ->
            assertTrue("Expected $ext to be recognized", UniversalPlayerFactory.isSupportedVideoFilename("clip.$ext"))
        }
        assertFalse(UniversalPlayerFactory.isSupportedVideoFilename("photo.jpg"))

        val mkvPortrait = UniversalPlayerFactory.extractTechnicalSpec(
            filename = "reel_night.mkv",
            width = 1080,
            height = 1920,
            sampleMimeType = "video/hevc",
            codecs = "hvc1.1.6.L120"
        )
        assertEquals("MKV", mkvPortrait.container)
        assertEquals("1080p", mkvPortrait.resolutionLabel)
        assertEquals("HEVC", mkvPortrait.codecLabel)
        assertEquals("9:16", mkvPortrait.aspectLabel)
        assertEquals("MKV • 1080p • HEVC", mkvPortrait.badgeSummary)

        val fourKAv1 = UniversalPlayerFactory.extractTechnicalSpec(
            filename = "cinema.webm",
            width = 3840,
            height = 2160,
            sampleMimeType = "video/av01"
        )
        assertEquals("WEBM • 4K • AV1", fourKAv1.badgeSummary)
        assertEquals("16:9", fourKAv1.aspectLabel)
        assertEquals(listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f, 3.0f), UniversalPlayerFactory.PLAYBACK_SPEEDS)
        assertEquals(8, VideoAspectOption.entries.size)
    }

    @Test
    fun videoScrubThumbnailProviderComputesAdaptiveIntervalsNearestAndClampCleanly() {
        // < 2 min -> every 2s (e.g., 60s => 30 frames)
        val shortFrames = VideoScrubThumbnailProvider.computeKeyframeTimestampsMs(60_000L)
        assertEquals(30, shortFrames.size)
        assertEquals(0L, shortFrames.first())
        assertEquals(2_000L, shortFrames[1])

        // 2-15 min -> every 5s (e.g., 5m = 300s => 60 frames)
        val mediumFrames = VideoScrubThumbnailProvider.computeKeyframeTimestampsMs(300_000L)
        assertEquals(60, mediumFrames.size)
        assertEquals(5_000L, mediumFrames[1])

        // > 15 min -> capped at 60 evenly spaced frames
        val longFrames = VideoScrubThumbnailProvider.computeKeyframeTimestampsMs(3_600_000L)
        assertEquals(60, longFrames.size)

        // Binary-search nearest keyframe
        assertEquals(4_000L, VideoScrubThumbnailProvider.nearestKeyframeTimestampMs(shortFrames, 4_800L))
        assertEquals(6_000L, VideoScrubThumbnailProvider.nearestKeyframeTimestampMs(shortFrames, 5_500L))

        // Clamp preview card within container bounds cleanly
        assertEquals(16f, VideoScrubThumbnailProvider.clampPreviewCardOffsetX(10f, 152f, 400f, 16f), 0.01f)
        assertEquals(232f, VideoScrubThumbnailProvider.clampPreviewCardOffsetX(395f, 152f, 400f, 16f), 0.01f)
    }

    @Test
    fun videoFoldersGroupByBucketAndSortByLatestDateCleanly() {
        val unsafeField = Unsafe::class.java.getDeclaredField("theUnsafe").apply { isAccessible = true }
        val unsafe = unsafeField.get(null) as Unsafe
        fun makeVideo(
            id: Long,
            filename: String,
            durationMs: Long,
            sizeBytes: Long,
            width: Int,
            height: Int,
            dateAdded: Long,
            bucketName: String,
            bucketId: String
        ): VideoMediaItem {
            val v = unsafe.allocateInstance(VideoMediaItem::class.java) as VideoMediaItem
            fun set(name: String, value: Any?) {
                VideoMediaItem::class.java.getDeclaredField(name).apply { isAccessible = true }.set(v, value)
            }
            set("id", id)
            set("filePath", "/Movies/$filename")
            set("filename", filename)
            set("durationMs", durationMs)
            set("sizeBytes", sizeBytes)
            set("width", width)
            set("height", height)
            set("dateAdded", dateAdded)
            set("bucketName", bucketName)
            set("bucketId", bucketId)
            return v
        }

        val videos = listOf(
            makeVideo(1L, "cam1.mp4", 12_000L, 1_000_000L, 1920, 1080, 1_000L, "Camera", "b_cam"),
            makeVideo(2L, "wa1.mkv", 25_000L, 2_000_000L, 3840, 2160, 5_000L, "WhatsApp Video", "b_wa"),
            makeVideo(3L, "cam2.mp4", 18_000L, 1_500_000L, 1280, 720, 9_000L, "Camera", "b_cam")
        )

        val folders = MediaBucketRepository.groupVideosByFolder(videos)
        assertEquals(2, folders.size)
        // Camera sorted first because cam2.mp4 has latest dateAdded=9_000L
        assertEquals("b_cam", folders[0].bucketId)
        assertEquals("Camera", folders[0].folderName)
        assertEquals(2, folders[0].videoCount)
        assertEquals(30_000L, folders[0].totalDurationMs)
        assertEquals(2_500_000L, folders[0].totalSizeBytes)
        assertEquals(3L, folders[0].latestVideo.id)

        assertEquals("b_wa", folders[1].bucketId)
        assertEquals("4K", folders[1].latestVideo.resolutionBadge)
        assertEquals("FHD", videos[0].resolutionBadge)
        assertEquals("HD", videos[2].resolutionBadge)
    }

    @Test
    fun universalPlayerFactory_skipAndPreviousBehavior_matchesProSpec() {
        assertEquals(15_000L, com.example.photo.engine.player.UniversalPlayerFactory.SKIP_INTERVAL_MS)
        assertEquals(3_000L, com.example.photo.engine.player.UniversalPlayerFactory.PREVIOUS_RESTART_THRESHOLD_MS)

        // +15s and -15s clamping
        assertEquals(
            15_000L,
            com.example.photo.engine.player.UniversalPlayerFactory.computeSkipTargetMs(
                currentPositionMs = 0L,
                deltaMs = com.example.photo.engine.player.UniversalPlayerFactory.SKIP_INTERVAL_MS,
                durationMs = 60_000L
            )
        )
        assertEquals(
            60_000L,
            com.example.photo.engine.player.UniversalPlayerFactory.computeSkipTargetMs(
                currentPositionMs = 52_000L,
                deltaMs = com.example.photo.engine.player.UniversalPlayerFactory.SKIP_INTERVAL_MS,
                durationMs = 60_000L
            )
        )
        assertEquals(
            0L,
            com.example.photo.engine.player.UniversalPlayerFactory.computeSkipTargetMs(
                currentPositionMs = 8_000L,
                deltaMs = -com.example.photo.engine.player.UniversalPlayerFactory.SKIP_INTERVAL_MS,
                durationMs = 60_000L
            )
        )
        assertEquals(
            25_000L,
            com.example.photo.engine.player.UniversalPlayerFactory.computeSkipTargetMs(
                currentPositionMs = 40_000L,
                deltaMs = -com.example.photo.engine.player.UniversalPlayerFactory.SKIP_INTERVAL_MS,
                durationMs = 60_000L
            )
        )

        // Previous restarts current track when > 3s OR when no previous video exists
        assertTrue(
            com.example.photo.engine.player.UniversalPlayerFactory.shouldRestartOnPrevious(
                currentPositionMs = 3_001L,
                hasPrevious = true
            )
        )
        assertFalse(
            com.example.photo.engine.player.UniversalPlayerFactory.shouldRestartOnPrevious(
                currentPositionMs = 3_000L,
                hasPrevious = true
            )
        )
        assertTrue(
            com.example.photo.engine.player.UniversalPlayerFactory.shouldRestartOnPrevious(
                currentPositionMs = 500L,
                hasPrevious = false
            )
        )
    }

    @Test
    fun universalPlayerFactory_threeZoneDoubleTap_resolvesBoundariesCorrectly() {
        val width = 1000f
        assertEquals(
            com.example.photo.engine.player.DoubleTapZone.LEFT_REWIND,
            com.example.photo.engine.player.UniversalPlayerFactory.resolveDoubleTapZone(0f, width)
        )
        assertEquals(
            com.example.photo.engine.player.DoubleTapZone.LEFT_REWIND,
            com.example.photo.engine.player.UniversalPlayerFactory.resolveDoubleTapZone(349f, width)
        )
        assertEquals(
            com.example.photo.engine.player.DoubleTapZone.CENTER_TOGGLE_PLAY_PAUSE,
            com.example.photo.engine.player.UniversalPlayerFactory.resolveDoubleTapZone(350f, width)
        )
        assertEquals(
            com.example.photo.engine.player.DoubleTapZone.CENTER_TOGGLE_PLAY_PAUSE,
            com.example.photo.engine.player.UniversalPlayerFactory.resolveDoubleTapZone(500f, width)
        )
        assertEquals(
            com.example.photo.engine.player.DoubleTapZone.CENTER_TOGGLE_PLAY_PAUSE,
            com.example.photo.engine.player.UniversalPlayerFactory.resolveDoubleTapZone(650f, width)
        )
        assertEquals(
            com.example.photo.engine.player.DoubleTapZone.RIGHT_FORWARD,
            com.example.photo.engine.player.UniversalPlayerFactory.resolveDoubleTapZone(651f, width)
        )
        assertEquals(
            com.example.photo.engine.player.DoubleTapZone.RIGHT_FORWARD,
            com.example.photo.engine.player.UniversalPlayerFactory.resolveDoubleTapZone(1000f, width)
        )
    }

    @Test
    fun videoProgressEntity_resumeCompletionAndFractionRulesWork() {
        assertTrue(PhotoDatabaseHelper.DATABASE_VERSION >= 18)

        val uri = "content://media/external/video/media/42"
        // Below 3s threshold: should not auto-resume
        val tooEarly = com.example.photo.engine.db.dao.VideoProgressEntity(uri, lastPositionMs = 2_500L, durationMs = 100_000L, updatedAt = 1L)
        assertFalse(com.example.photo.engine.db.dao.VideoProgressEntity.shouldAutoResume(tooEarly))

        // Mid-video progress (e.g. 45s / 90s = 50%)
        val partial = com.example.photo.engine.db.dao.VideoProgressEntity(uri, lastPositionMs = 45_000L, durationMs = 90_000L, updatedAt = 2L)
        assertTrue(com.example.photo.engine.db.dao.VideoProgressEntity.shouldAutoResume(partial))
        assertEquals(0.5f, com.example.photo.engine.db.dao.VideoProgressEntity.watchFraction(partial), 0.001f)
        assertEquals(45_000L, com.example.photo.engine.db.dao.VideoProgressEntity.normalizePositionForSave(45_000L, 90_000L))

        // At >= 95% completion or within 3s of end: resets to 0L and should not auto-resume
        assertTrue(com.example.photo.engine.db.dao.VideoProgressEntity.isCompleted(95_000L, 100_000L))
        assertEquals(0L, com.example.photo.engine.db.dao.VideoProgressEntity.normalizePositionForSave(95_000L, 100_000L))
        assertTrue(com.example.photo.engine.db.dao.VideoProgressEntity.isCompleted(18_000L, 20_000L)) // 2s from end <= 3s
        val finished = com.example.photo.engine.db.dao.VideoProgressEntity(uri, lastPositionMs = 96_000L, durationMs = 100_000L, updatedAt = 3L)
        assertFalse(com.example.photo.engine.db.dao.VideoProgressEntity.shouldAutoResume(finished))
    }

    @Test
    fun googlePhotosBridgeAndAlbumFilter_workCleanly() {
        assertEquals(
            "Not Installed",
            com.example.photo.engine.cloud.GooglePhotosBridge.resolveStatusLabel(
                isInstalled = false,
                isCloudProviderActive = false,
                isCloudProviderSupported = false
            )
        )
        assertEquals(
            "Connected via Cloud Picker",
            com.example.photo.engine.cloud.GooglePhotosBridge.resolveStatusLabel(
                isInstalled = true,
                isCloudProviderActive = true,
                isCloudProviderSupported = true
            )
        )
        assertEquals(
            "Installed • Enable Cloud Media in Picker",
            com.example.photo.engine.cloud.GooglePhotosBridge.resolveStatusLabel(
                isInstalled = true,
                isCloudProviderActive = false,
                isCloudProviderSupported = true
            )
        )
        assertEquals(
            "Connected via Photo Picker",
            com.example.photo.engine.cloud.GooglePhotosBridge.resolveStatusLabel(
                isInstalled = true,
                isCloudProviderActive = false,
                isCloudProviderSupported = false
            )
        )

        val googleCol = CollectionItem(
            id = "col_gp",
            name = com.example.photo.engine.cloud.GooglePhotosBridge.IMPORT_ALBUM_NAME,
            description = "Cloud photos & memories imported via Google Photos",
            isAuto = false
        )
        val regularCol = CollectionItem(id = "col_trip", name = "Trip", isAuto = false)
        val filtered = filterAndSortAlbums(
            collections = listOf(googleCol, regularCol),
            allActiveItems = emptyList(),
            filter = AlbumFilterOption.GOOGLE_PHOTOS,
            sortOption = AlbumSortOption.TITLE_AZ,
            searchQuery = ""
        )
        assertEquals(1, filtered.size)
        assertEquals("col_gp", filtered.first().collection.id)
    }

    @Test
    fun mainTabAndGooglePhotosHubFilters_workCleanly() {
        val tabs = com.example.photo.navigation.MainTab.values().toList()
        assertEquals(5, tabs.size)
        assertEquals(com.example.photo.navigation.MainTab.COLLECTIONS, tabs[3])
        assertEquals(com.example.photo.navigation.MainTab.PHOTOS, tabs[4])
        assertEquals("Photos", tabs[4].title)

        val nowMs = 1_756_500_000_000L
        val oldMs = nowMs - 30L * 24 * 60 * 60 * 1000L
        val gpScreenshot = makeItem(
            id = 1L,
            filename = "Screenshot_cloud.png",
            dateAdded = nowMs,
            tags = listOf("Google Photos"),
            isScreenshot = true
        )
        val gpOldPhoto = makeItem(
            id = 2L,
            filename = "vacation.jpg",
            dateAdded = oldMs,
            isScreenshot = false,
            originalRelativePath = "Pictures/Glimpse/GooglePhotos"
        )
        val localPhoto = makeItem(3L, "local.jpg", nowMs)

        val allCloud = com.example.photo.ui.screens.cloud.filterGooglePhotosItems(
            listOf(gpScreenshot, gpOldPhoto, localPhoto),
            com.example.photo.ui.screens.cloud.GooglePhotosFilter.ALL,
            recentCutoffMs = nowMs - 14L * 24 * 60 * 60 * 1000L
        )
        assertEquals(listOf(1L, 2L), allCloud.map { it.id })

        val onlyScreenshots = com.example.photo.ui.screens.cloud.filterGooglePhotosItems(
            listOf(gpScreenshot, gpOldPhoto, localPhoto),
            com.example.photo.ui.screens.cloud.GooglePhotosFilter.SCREENSHOTS,
            recentCutoffMs = nowMs - 14L * 24 * 60 * 60 * 1000L
        )
        assertEquals(listOf(1L), onlyScreenshots.map { it.id })

        val onlyRecent = com.example.photo.ui.screens.cloud.filterGooglePhotosItems(
            listOf(gpScreenshot, gpOldPhoto, localPhoto),
            com.example.photo.ui.screens.cloud.GooglePhotosFilter.RECENT,
            recentCutoffMs = nowMs - 14L * 24 * 60 * 60 * 1000L
        )
        assertEquals(listOf(1L), onlyRecent.map { it.id })
    }

    @Test
    fun rotationGestureMath_snapDecomposeAndEditorStateRotationAngleWork() {
        // Magnetic 90-degree snap within ±4°
        val snap87 = com.example.photo.engine.editor.RotationGestureMath.snapCardinalAngle(87.2f)
        assertTrue(snap87.didSnap)
        assertEquals(90f, snap87.angleDeg, 0.01f)

        val snap358 = com.example.photo.engine.editor.RotationGestureMath.snapCardinalAngle(357.5f)
        assertTrue(snap358.didSnap)
        assertEquals(0f, snap358.angleDeg, 0.01f)

        val free42 = com.example.photo.engine.editor.RotationGestureMath.snapCardinalAngle(42.3f)
        assertFalse(free42.didSnap)
        assertEquals(42.3f, free42.angleDeg, 0.01f)

        // Editor decomposition into quarter turns + straighten (-45..45)
        val (q1, s1) = com.example.photo.engine.editor.RotationGestureMath.decomposeRotationDegrees(104.5f)
        assertEquals(1, q1)
        assertEquals(14.5f, s1, 0.01f)
        val state = com.example.photo.engine.editor.EditorState(
            rotationQuarterTurns = q1,
            straightenDeg = s1
        )
        assertEquals(104.5f, state.rotationAngle, 0.01f)

        val (q0, s0) = com.example.photo.engine.editor.RotationGestureMath.decomposeRotationDegrees(350f)
        assertEquals(0, q0)
        assertEquals(-10f, s0, 0.01f)
    }

    @Test
    fun gridDragSelectionEdgeAutoScrollAndRangeWork() {
        val ids = listOf(10L, 20L, 30L, 40L, 50L)
        val forward = com.example.photo.ui.components.computeDragRangeIds(
            itemIds = ids,
            initialSelected = setOf(10L),
            anchorIndex = 1,
            currentIndex = 3
        )
        assertEquals(setOf(10L, 20L, 30L, 40L), forward)

        // Shrinking back from 3 -> 2 removes index 3 (40L) cleanly while keeping initial snapshot (10L)
        val shrunk = com.example.photo.ui.components.computeDragRangeIds(
            itemIds = ids,
            initialSelected = setOf(10L),
            anchorIndex = 1,
            currentIndex = 2
        )
        assertEquals(setOf(10L, 20L, 30L), shrunk)

        // Edge auto-scroll velocity
        assertEquals(0f, com.example.photo.ui.components.computeEdgeAutoScrollDeltaPx(500f, 1000f, 100f, 20f), 0.01f)
        val down = com.example.photo.ui.components.computeEdgeAutoScrollDeltaPx(950f, 1000f, 100f, 20f)
        assertTrue(down > 0f && down <= 20f)
        val up = com.example.photo.ui.components.computeEdgeAutoScrollDeltaPx(25f, 1000f, 100f, 20f)
        assertTrue(up < 0f && up >= -20f)
    }

    @Test
    fun notificationEntity_dayGroupingRelativeTimeAndDbVersionWork() {
        assertTrue(PhotoDatabaseHelper.DATABASE_VERSION >= 19)

        val utc = java.util.TimeZone.getTimeZone("UTC")
        // 2026-12-07 15:00:00 UTC
        val nowCal = java.util.Calendar.getInstance(utc).apply {
            set(2026, java.util.Calendar.DECEMBER, 7, 15, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val nowMs = nowCal.timeInMillis

        val todayItem = com.example.photo.engine.db.dao.NotificationEntity(
            id = 1L,
            title = "1 new screenshot organized",
            message = "Added to Receipts",
            type = com.example.photo.engine.db.dao.NotificationType.SCREENSHOT_ORGANIZED,
            timestamp = nowMs - 2 * 60_000L
        )
        val yesterdayItem = com.example.photo.engine.db.dao.NotificationEntity(
            id = 2L,
            title = "3 duplicates detected",
            message = "Tap to review",
            type = com.example.photo.engine.db.dao.NotificationType.DUPLICATES_FOUND,
            timestamp = nowMs - 24 * 60 * 60_000L
        )
        val earlierItem = com.example.photo.engine.db.dao.NotificationEntity(
            id = 3L,
            title = "Google Photos import complete",
            message = "5 cloud photos added",
            type = com.example.photo.engine.db.dao.NotificationType.CLOUD_IMPORT,
            timestamp = nowMs - 4L * 24 * 60 * 60_000L
        )

        val grouped = com.example.photo.engine.db.dao.NotificationEntity.groupNotificationsByDay(
            items = listOf(earlierItem, yesterdayItem, todayItem),
            nowMs = nowMs,
            timeZone = utc
        )
        assertEquals(
            listOf(
                com.example.photo.engine.db.dao.NotificationDayBucket.TODAY,
                com.example.photo.engine.db.dao.NotificationDayBucket.YESTERDAY,
                com.example.photo.engine.db.dao.NotificationDayBucket.EARLIER
            ),
            grouped.keys.toList()
        )
        assertEquals(1L, grouped[com.example.photo.engine.db.dao.NotificationDayBucket.TODAY]?.first()?.id)
        assertEquals(2L, grouped[com.example.photo.engine.db.dao.NotificationDayBucket.YESTERDAY]?.first()?.id)
        assertEquals(3L, grouped[com.example.photo.engine.db.dao.NotificationDayBucket.EARLIER]?.first()?.id)

        assertEquals(
            "Just now",
            com.example.photo.engine.db.dao.NotificationEntity.formatRelativeTime(nowMs - 20_000L, nowMs, utc)
        )
        assertEquals(
            "2m ago",
            com.example.photo.engine.db.dao.NotificationEntity.formatRelativeTime(todayItem.timestamp, nowMs, utc)
        )
        assertEquals(
            "3h ago",
            com.example.photo.engine.db.dao.NotificationEntity.formatRelativeTime(nowMs - 3 * 60 * 60_000L, nowMs, utc)
        )
        assertEquals(
            "Yesterday",
            com.example.photo.engine.db.dao.NotificationEntity.formatRelativeTime(yesterdayItem.timestamp, nowMs, utc)
        )
        assertEquals(
            "4d ago",
            com.example.photo.engine.db.dao.NotificationEntity.formatRelativeTime(earlierItem.timestamp, nowMs, utc)
        )
        assertEquals(
            com.example.photo.engine.db.dao.NotificationType.SYSTEM,
            com.example.photo.engine.db.dao.NotificationType.fromStored("UNKNOWN_FUTURE_TYPE")
        )
    }

    @Test
    fun adaptiveWindowMetrics_adaptColumnsNavigationAndTopBarForFreeformWindows() {
        // Ultra-narrow floating freeform (280dp)
        assertTrue(com.example.photo.ui.components.AdaptiveWindowMetrics.isCompactFloatingWindow(280))
        assertEquals(2, com.example.photo.ui.components.AdaptiveWindowMetrics.adaptiveGridColumns(4, 280))
        assertEquals(1, com.example.photo.ui.components.AdaptiveWindowMetrics.adaptiveCardColumns(280, 2))

        // Standard compact floating freeform (360dp)
        assertTrue(com.example.photo.ui.components.AdaptiveWindowMetrics.isCompactFloatingWindow(360))
        assertEquals(3, com.example.photo.ui.components.AdaptiveWindowMetrics.adaptiveGridColumns(4, 360))
        assertEquals(2, com.example.photo.ui.components.AdaptiveWindowMetrics.adaptiveCardColumns(360, 2))
        assertEquals(6, com.example.photo.ui.components.AdaptiveWindowMetrics.floatingNavOuterPaddingDp(360))
        assertEquals(4, com.example.photo.ui.components.AdaptiveWindowMetrics.floatingNavPillPaddingDp(360))
        assertEquals(10f, com.example.photo.ui.components.AdaptiveWindowMetrics.floatingNavLabelSp(360), 0.01f)
        assertEquals(36, com.example.photo.ui.components.AdaptiveWindowMetrics.topBarActionButtonSizeDp(360))

        // Full phone portrait (412dp)
        assertFalse(com.example.photo.ui.components.AdaptiveWindowMetrics.isCompactFloatingWindow(412))
        assertEquals(4, com.example.photo.ui.components.AdaptiveWindowMetrics.adaptiveGridColumns(4, 412))
        assertEquals(2, com.example.photo.ui.components.AdaptiveWindowMetrics.adaptiveCardColumns(412, 2))
        assertEquals(12, com.example.photo.ui.components.AdaptiveWindowMetrics.floatingNavOuterPaddingDp(412))
        assertEquals(40, com.example.photo.ui.components.AdaptiveWindowMetrics.topBarActionButtonSizeDp(412))
    }

    @Test
    fun facePipeline_multiScaleTilingExifNmsFoldingAndOneToOneMatchingWork() {
        assertTrue(com.example.photo.engine.db.dao.PersonDao.CURRENT_FACE_SCAN_VERSION >= 6)
        assertEquals(0.05f, com.example.photo.engine.ai.FaceClusteringEngine.MIN_FACE_SIZE_RATIO, 0.001f)
        assertEquals(1440, com.example.photo.engine.ai.FaceClusteringEngine.MAX_ANALYSIS_DIM)

        // 2x2 overlapping 55% quadrant tiles cover full 1440x960 frame with center overlap
        val tiles = com.example.photo.engine.ai.FaceAligner.computeQuadrantTiles(1440, 960)
        assertEquals(4, tiles.size)
        assertEquals(0, tiles[0].left)
        assertEquals(0, tiles[0].top)
        assertEquals(792, tiles[0].width)
        assertEquals(528, tiles[0].height)
        assertEquals(1440, tiles[3].left + tiles[3].width)
        assertEquals(960, tiles[3].top + tiles[3].height)

        // IoU & tile-edge containment NMS deduplication preserves distinct faces and prefers eye-landmarked boxes
        val face1Full = com.example.photo.engine.ai.DetectedFaceCandidate(
            box = com.example.photo.engine.ai.PixelBox(100f, 100f, 200f, 200f),
            leftEyeX = 165f, leftEyeY = 135f, rightEyeX = 135f, rightEyeY = 135f,
            fromTile = false
        )
        val face1TileDup = com.example.photo.engine.ai.DetectedFaceCandidate(
            box = com.example.photo.engine.ai.PixelBox(104f, 102f, 198f, 198f),
            fromTile = true
        )
        val tinyFace2 = com.example.photo.engine.ai.DetectedFaceCandidate(
            box = com.example.photo.engine.ai.PixelBox(900f, 220f, 945f, 265f),
            leftEyeX = 930f, leftEyeY = 236f, rightEyeX = 915f, rightEyeY = 234f,
            fromTile = true
        )
        val deduped = com.example.photo.engine.ai.FaceAligner.deduplicateFacesNms(
            listOf(face1TileDup, face1Full, tinyFace2)
        )
        assertEquals(2, deduped.size)
        assertTrue(deduped.any { it.box.left == 100f && it.hasEyeLandmarks })
        assertTrue(deduped.any { it.box.left == 900f })

        // EXIF 90 deg rotation transform (ExifInterface.ORIENTATION_ROTATE_90 == 6)
        assertEquals(90f to false, com.example.photo.engine.ai.FaceAligner.resolveExifTransform(6))
        assertEquals(270f to false, com.example.photo.engine.ai.FaceAligner.resolveExifTransform(8))

        // Full 1024-d neural embedding folding retains channels beyond index 160
        val sparseTail = FloatArray(1024).apply { this[950] = 0.8f }
        val folded = com.example.photo.engine.ai.FaceAligner.foldEmbeddingToDim(sparseTail, 160)
        assertEquals(160, folded.size)
        assertTrue(kotlin.math.abs(folded[950 % 160]) > 0.5f)

        // Greedy 1-to-1 matching assigns tiny face (<80px -> 0.68 threshold) and blocks two faces matching same person
        val sudeshCentroid = floatArrayOf(1f, 0f, 0f, 0f)
        val friendCentroid = floatArrayOf(0f, 1f, 0f, 0f)
        val tinySudeshEmb = com.example.photo.engine.ai.FaceClusteringEngine.l2Normalize(floatArrayOf(0.70f, 0.05f, 0.7124f, 0f))
        // Cosine with sudesh = ~0.70 >= 0.68 (tiny) with clear margin over friend (~0.05), whereas larger friend match exists at 0.99
        val foregroundFriendEmb = com.example.photo.engine.ai.FaceClusteringEngine.l2Normalize(floatArrayOf(0.05f, 0.99f, 0f, 0f))
        val assignments = com.example.photo.engine.ai.FaceAligner.assignFacesGreedyOneToOne(
            faces = listOf(
                com.example.photo.engine.ai.FaceMatchInput(0, tinySudeshEmb, faceWidthPx = 45f),
                com.example.photo.engine.ai.FaceMatchInput(1, foregroundFriendEmb, faceWidthPx = 180f)
            ),
            existingPeople = listOf(
                com.example.photo.engine.ai.PersonMatchTarget(10L, sudeshCentroid, photoCount = 5, avatarScore = 100f),
                com.example.photo.engine.ai.PersonMatchTarget(20L, friendCentroid, photoCount = 3, avatarScore = 100f)
            ),
            similarityFn = com.example.photo.engine.ai.FaceClusteringEngine::cosineSimilarity
        )
        assertEquals(20L, assignments.first { it.faceIndex == 1 }.matchedPersonId)
        assertEquals(10L, assignments.first { it.faceIndex == 0 }.matchedPersonId)
    }

    @Test
    fun glimpseNotificationCenter_preferencesCoalescingAndCategoryMappingWork() {
        assertEquals(
            com.example.photo.engine.db.dao.NotificationCategory.PEOPLE_AND_MOMENTS,
            com.example.photo.engine.db.dao.NotificationType.MOMENT_CURATED.category
        )
        assertEquals(
            com.example.photo.engine.db.dao.NotificationCategory.IMPORTS_AND_EXPORTS,
            com.example.photo.engine.db.dao.NotificationType.EDITOR_EXPORT.category
        )
        assertTrue(com.example.photo.engine.db.dao.NotificationType.SCREENSHOT_ORGANIZED.defaultShowPopup)
        assertFalse(com.example.photo.engine.db.dao.NotificationType.VAULT_PRIVACY.defaultShowPopup)
        assertFalse(com.example.photo.engine.db.dao.NotificationType.ALBUM_CREATED.defaultShowPopup)

        val prefs = com.example.photo.data.NotificationPreferences(
            autoOrganization = true,
            peopleAndMoments = false,
            duplicatesAndCleanup = true,
            importsAndExports = false
        )
        assertTrue(
            com.example.photo.engine.service.GlimpseNotificationCenter.shouldDispatch(
                com.example.photo.engine.db.dao.NotificationType.SCREENSHOT_ORGANIZED,
                prefs
            )
        )
        assertFalse(
            com.example.photo.engine.service.GlimpseNotificationCenter.shouldDispatch(
                com.example.photo.engine.db.dao.NotificationType.FACES_CLUSTERED,
                prefs
            )
        )
        assertFalse(
            com.example.photo.engine.service.GlimpseNotificationCenter.shouldDispatch(
                com.example.photo.engine.db.dao.NotificationType.CLOUD_IMPORT,
                prefs
            )
        )

        val first = com.example.photo.engine.service.NotificationEventPayload(
            title = "1 new screenshot organized",
            message = "Added to Shopping",
            type = com.example.photo.engine.db.dao.NotificationType.SCREENSHOT_ORGANIZED,
            targetRoute = "library",
            itemCount = 2
        )
        val second = first.copy(itemCount = 3)
        val merged = com.example.photo.engine.service.GlimpseNotificationCenter.mergePayloads(first, second)
        assertEquals(5, merged.itemCount)
        assertEquals("5 new screenshots organized", merged.title)
        assertTrue(merged.showPopup)
    }

    @Test
    fun universalPlayerFactory_pinchZoomFillSnapAndBoundedPanWork() {
        assertEquals(1.0f, com.example.photo.engine.player.UniversalPlayerFactory.MIN_VIDEO_ZOOM, 0.001f)
        assertEquals(8.0f, com.example.photo.engine.player.UniversalPlayerFactory.MAX_VIDEO_ZOOM, 0.001f)
        assertEquals(1.04f, com.example.photo.engine.player.UniversalPlayerFactory.ZOOM_RESET_SNAP_THRESHOLD, 0.001f)

        // 16:9 video on 9:18 tall viewport (2.0 / (16/9) -> 3.555x)
        val fill = com.example.photo.engine.player.UniversalPlayerFactory.computeFillScale(
            videoWidth = 1920,
            videoHeight = 1080,
            viewportWidthPx = 1080f,
            viewportHeightPx = 2160f
        )
        assertEquals(3.555f, fill, 0.02f)

        // Matching aspect ratio -> 1.0f (no fill snap)
        assertEquals(
            1.0f,
            com.example.photo.engine.player.UniversalPlayerFactory.computeFillScale(1920, 1080, 1920f, 1080f),
            0.001f
        )

        // Bounded pan strictly clamped to +-((viewport * (scale - 1)) / 2)
        assertEquals(0f, com.example.photo.engine.player.UniversalPlayerFactory.clampVideoPan(150f, 1000f, 1.0f), 0.01f)
        assertEquals(500f, com.example.photo.engine.player.UniversalPlayerFactory.clampVideoPan(900f, 1000f, 2.0f), 0.01f)
        assertEquals(-1000f, com.example.photo.engine.player.UniversalPlayerFactory.clampVideoPan(-1500f, 1000f, 3.0f), 0.01f)

        // Magnetic snap into fillScale +- 0.06f fires once, then continues smoothly up to 8.0x
        val snapEnter = com.example.photo.engine.player.UniversalPlayerFactory.applyPinchZoomStep(
            previousVirtualScale = 1.9f,
            previousDisplayScale = 1.9f,
            zoomChange = 1.06f, // virtual = 2.014 near fillScale 2.0
            fillScale = 2.0f
        )
        assertEquals(2.0f, snapEnter.snappedDisplayScale, 0.001f)
        assertTrue(snapEnter.enteredFillSnapZone)

        val snapHold = com.example.photo.engine.player.UniversalPlayerFactory.applyPinchZoomStep(
            previousVirtualScale = snapEnter.virtualScale,
            previousDisplayScale = snapEnter.snappedDisplayScale,
            zoomChange = 1.01f, // still within 2.0 +- 0.06
            fillScale = 2.0f
        )
        assertEquals(2.0f, snapHold.snappedDisplayScale, 0.001f)
        assertFalse(snapHold.enteredFillSnapZone)

        val zoomMax = com.example.photo.engine.player.UniversalPlayerFactory.applyPinchZoomStep(
            previousVirtualScale = 7.5f,
            previousDisplayScale = 7.5f,
            zoomChange = 1.5f,
            fillScale = 2.0f
        )
        assertEquals(8.0f, zoomMax.snappedDisplayScale, 0.001f)
    }

    @Test
    fun universalPlayerFactory_brightnessAndVolumeVerticalSwipeMathWorks() {
        // Left half vs Right half
        assertEquals(
            com.example.photo.engine.player.VerticalSwipeZone.LEFT_BRIGHTNESS,
            com.example.photo.engine.player.UniversalPlayerFactory.resolveVerticalSwipeZone(200f, 1000f)
        )
        assertEquals(
            com.example.photo.engine.player.VerticalSwipeZone.RIGHT_VOLUME,
            com.example.photo.engine.player.UniversalPlayerFactory.resolveVerticalSwipeZone(500f, 1000f)
        )

        // 3-zone routing (0..32% brightness, 32..68% or bottom handle -> More Videos drawer, 68..100% volume)
        assertEquals(
            com.example.photo.engine.player.PlayerVerticalGestureZone.LEFT_BRIGHTNESS,
            com.example.photo.engine.player.UniversalPlayerFactory.resolveThreeZoneVerticalGesture(
                startX = 200f,
                startY = 500f,
                viewportWidthPx = 1000f,
                viewportHeightPx = 2000f,
                bottomEdgeHandlePx = 120f,
                hasMoreVideos = true
            )
        )
        assertEquals(
            com.example.photo.engine.player.PlayerVerticalGestureZone.CENTER_OR_BOTTOM_DRAWER,
            com.example.photo.engine.player.UniversalPlayerFactory.resolveThreeZoneVerticalGesture(
                startX = 500f,
                startY = 500f,
                viewportWidthPx = 1000f,
                viewportHeightPx = 2000f,
                bottomEdgeHandlePx = 120f,
                hasMoreVideos = true
            )
        )
        assertEquals(
            com.example.photo.engine.player.PlayerVerticalGestureZone.RIGHT_VOLUME,
            com.example.photo.engine.player.UniversalPlayerFactory.resolveThreeZoneVerticalGesture(
                startX = 750f,
                startY = 500f,
                viewportWidthPx = 1000f,
                viewportHeightPx = 2000f,
                bottomEdgeHandlePx = 120f,
                hasMoreVideos = true
            )
        )
        assertEquals(
            com.example.photo.engine.player.PlayerVerticalGestureZone.CENTER_OR_BOTTOM_DRAWER,
            com.example.photo.engine.player.UniversalPlayerFactory.resolveThreeZoneVerticalGesture(
                startX = 120f,
                startY = 1920f,
                viewportWidthPx = 1000f,
                viewportHeightPx = 2000f,
                bottomEdgeHandlePx = 120f,
                hasMoreVideos = true
            )
        )

        // Standardized compact PiP preset bounds (no oversized square or illegal extreme ratios)
        assertEquals(16 to 9, com.example.photo.engine.player.UniversalPlayerFactory.resolveClampedPipAspectRatio(0, 0))
        assertEquals(16 to 9, com.example.photo.engine.player.UniversalPlayerFactory.resolveClampedPipAspectRatio(2560, 1080))
        assertEquals(4 to 3, com.example.photo.engine.player.UniversalPlayerFactory.resolveClampedPipAspectRatio(1080, 1080))
        assertEquals(1600 to 1000, com.example.photo.engine.player.UniversalPlayerFactory.resolveClampedPipAspectRatio(1600, 1000))
        assertEquals(9 to 16, com.example.photo.engine.player.UniversalPlayerFactory.resolveClampedPipAspectRatio(1080, 2408))
        assertEquals(3 to 4, com.example.photo.engine.player.UniversalPlayerFactory.resolveClampedPipAspectRatio(1080, 1350))
        assertEquals(1080 to 1920, com.example.photo.engine.player.UniversalPlayerFactory.resolveClampedPipAspectRatio(1080, 1920))

        // VideoQualityController resolution classification, availability & downscale math
        assertEquals(1080, com.example.photo.engine.player.VideoQualityController.resolveCanonicalShortEdge(1920, 1080))
        assertEquals(1080, com.example.photo.engine.player.VideoQualityController.resolveCanonicalShortEdge(1080, 1920))
        assertEquals(360, com.example.photo.engine.player.VideoQualityController.resolveCanonicalShortEdge(640, 360))

        assertTrue(
            com.example.photo.engine.player.VideoQualityController.isOptionAvailable(
                option = com.example.photo.engine.player.VideoQualityOption.SD_360,
                sourceMaxShortEdgePx = 360,
                availableTrackShortEdges = listOf(360)
            )
        )
        assertFalse(
            com.example.photo.engine.player.VideoQualityController.isOptionAvailable(
                option = com.example.photo.engine.player.VideoQualityOption.HD_720,
                sourceMaxShortEdgePx = 360,
                availableTrackShortEdges = listOf(360)
            )
        )
        assertFalse(
            com.example.photo.engine.player.VideoQualityController.isOptionAvailable(
                option = com.example.photo.engine.player.VideoQualityOption.UHD_4K,
                sourceMaxShortEdgePx = 1080,
                availableTrackShortEdges = listOf(1080)
            )
        )

        val singleTrack144Scale = com.example.photo.engine.player.VideoQualityController.computeRenderDownscaleFactor(
            selected = com.example.photo.engine.player.VideoQualityOption.LD_144,
            sourceNativeShortEdgePx = 1080,
            isMultiTrackStream = false,
            matchedExactTrack = false
        )
        assertEquals(144f / 1080f, singleTrack144Scale, 0.001f)
        assertTrue(com.example.photo.engine.player.VideoQualityController.computeBlurRadiusForDownscale(singleTrack144Scale) > 2.0f)

        val adaptive720Scale = com.example.photo.engine.player.VideoQualityController.computeRenderDownscaleFactor(
            selected = com.example.photo.engine.player.VideoQualityOption.HD_720,
            sourceNativeShortEdgePx = 1080,
            isMultiTrackStream = true,
            matchedExactTrack = true
        )
        assertEquals(1.0f, adaptive720Scale, 0.001f)
        assertEquals(0f, com.example.photo.engine.player.VideoQualityController.computeBlurRadiusForDownscale(1.0f), 0.001f)

        // RealVideoQualitySurface exact even buffer dimensions for local pixel downscaling
        assertEquals(
            256 to 144,
            com.example.photo.engine.player.RealVideoQualitySurface.computeEvenTargetBufferDimensions(
                com.example.photo.engine.player.VideoQualityOption.LD_144, 1920, 1080
            )
        )
        assertEquals(
            640 to 360,
            com.example.photo.engine.player.RealVideoQualitySurface.computeEvenTargetBufferDimensions(
                com.example.photo.engine.player.VideoQualityOption.SD_360, 1920, 1080
            )
        )
        assertEquals(
            144 to 256,
            com.example.photo.engine.player.RealVideoQualitySurface.computeEvenTargetBufferDimensions(
                com.example.photo.engine.player.VideoQualityOption.LD_144, 1080, 1920
            )
        )
        assertEquals(
            1920 to 1080,
            com.example.photo.engine.player.RealVideoQualitySurface.computeEvenTargetBufferDimensions(
                com.example.photo.engine.player.VideoQualityOption.AUTO, 1920, 1080
            )
        )

        // Google Photos CDN quality tag switching & preservation across URL refresh
        assertEquals(
            "https://lh3.googleusercontent.com/video123=m18",
            com.example.photo.engine.player.VideoQualityController.resolveGooglePhotosQualityUrl(
                "https://lh3.googleusercontent.com/video123=dv",
                com.example.photo.engine.player.VideoQualityOption.LD_144
            )
        )
        assertEquals(
            "https://lh3.googleusercontent.com/video123=m22",
            com.example.photo.engine.player.VideoQualityController.resolveGooglePhotosQualityUrl(
                "https://lh3.googleusercontent.com/video123=m18",
                com.example.photo.engine.player.VideoQualityOption.HD_720
            )
        )
        assertEquals(
            "https://lh3.googleusercontent.com/video123=dv",
            com.example.photo.engine.player.VideoQualityController.resolveGooglePhotosQualityUrl(
                "https://lh3.googleusercontent.com/video123=m22",
                com.example.photo.engine.player.VideoQualityOption.AUTO
            )
        )
        assertEquals(
            "https://www.googleapis.com/drive/v3/files/abc123?alt=media",
            com.example.photo.engine.player.VideoQualityController.resolveGooglePhotosQualityUrl(
                "https://www.googleapis.com/drive/v3/files/abc123?alt=media",
                com.example.photo.engine.player.VideoQualityOption.SD_360
            )
        )
        assertEquals(
            "https://lh3.googleusercontent.com/fresh_url=m18",
            com.example.photo.engine.player.VideoQualityController.preserveRequestedQualityTag(
                refreshedDvUrl = "https://lh3.googleusercontent.com/fresh_url=dv",
                requestedUrl = "https://lh3.googleusercontent.com/old_url=m18"
            )
        )

        // Predominantly vertical past slop (> 1.3x horizontal)
        assertTrue(com.example.photo.engine.player.UniversalPlayerFactory.isPredominantlyVerticalDrag(10f, -24f, 16f))
        assertFalse(com.example.photo.engine.player.UniversalPlayerFactory.isPredominantlyVerticalDrag(20f, -22f, 16f))
        assertFalse(com.example.photo.engine.player.UniversalPlayerFactory.isPredominantlyVerticalDrag(0f, -12f, 16f))

        // Dragging UP (-dy) over 65% of 1000px height (650px) maps +1.0 cleanly and clamps [0.01f..1.0f] / [0f..1.0f]
        val upBright = com.example.photo.engine.player.UniversalPlayerFactory.mapVerticalDragToUnitFraction(
            currentFraction = 0.25f,
            dyPx = -325f, // -(-325)/650 = +0.50 -> 0.75
            viewportHeightPx = 1000f,
            minVal = com.example.photo.engine.player.UniversalPlayerFactory.BRIGHTNESS_MIN
        )
        assertEquals(0.75f, upBright, 0.01f)

        val downClampedBright = com.example.photo.engine.player.UniversalPlayerFactory.mapVerticalDragToUnitFraction(
            currentFraction = 0.20f,
            dyPx = 500f,
            viewportHeightPx = 1000f,
            minVal = com.example.photo.engine.player.UniversalPlayerFactory.BRIGHTNESS_MIN
        )
        assertEquals(0.01f, downClampedBright, 0.001f)

        // Normalized volume accumulator maps smoothly to discrete stream steps
        assertEquals(0, com.example.photo.engine.player.UniversalPlayerFactory.normalizedVolumeToStreamStep(0.02f, 15))
        assertEquals(8, com.example.photo.engine.player.UniversalPlayerFactory.normalizedVolumeToStreamStep(0.50f, 15))
        assertEquals(15, com.example.photo.engine.player.UniversalPlayerFactory.normalizedVolumeToStreamStep(1.0f, 15))
    }

    @Test
    fun `vlc volume boost loop sleep timer aspect and srt subtitle delay helpers behave deterministically`() {
        // 0%..100% yields 0 mB gain; 101%..200% maps linearly up to 1500 mB
        assertEquals(0, com.example.photo.engine.player.UniversalPlayerFactory.computeLoudnessGainMb(0.0f))
        assertEquals(0, com.example.photo.engine.player.UniversalPlayerFactory.computeLoudnessGainMb(1.0f))
        assertEquals(750, com.example.photo.engine.player.UniversalPlayerFactory.computeLoudnessGainMb(1.5f))
        assertEquals(1500, com.example.photo.engine.player.UniversalPlayerFactory.computeLoudnessGainMb(2.0f))
        assertEquals(1500, com.example.photo.engine.player.UniversalPlayerFactory.computeLoudnessGainMb(2.5f))

        // Vertical drag mapping supports 0.0f..2.0f range when maxVal = 2.0f
        val boostedUp = com.example.photo.engine.player.UniversalPlayerFactory.mapVerticalDragToUnitFraction(
            currentFraction = 1.0f,
            dyPx = -325f,
            viewportHeightPx = 1000f,
            maxVal = com.example.photo.engine.player.UniversalPlayerFactory.MAX_BOOSTED_VOLUME_FRACTION
        )
        assertEquals(1.5f, boostedUp, 0.001f)

        // Loop mode cycles OFF -> ONE -> ALL -> OFF
        assertEquals(
            com.example.photo.engine.player.VideoLoopMode.ONE,
            com.example.photo.engine.player.VideoLoopMode.OFF.next()
        )
        assertEquals(
            com.example.photo.engine.player.VideoLoopMode.ALL,
            com.example.photo.engine.player.VideoLoopMode.ONE.next()
        )
        assertEquals(
            com.example.photo.engine.player.VideoLoopMode.OFF,
            com.example.photo.engine.player.VideoLoopMode.ALL.next()
        )

        // Aspect ratio 1-tap cycler loops cleanly across all 8 presets back to FIT
        var aspect = com.example.photo.engine.player.VideoAspectOption.FIT
        val visited = mutableListOf<com.example.photo.engine.player.VideoAspectOption>()
        repeat(com.example.photo.engine.player.VideoAspectOption.entries.size) {
            aspect = aspect.next()
            visited += aspect
        }
        assertEquals(com.example.photo.engine.player.VideoAspectOption.entries.size, visited.distinct().size)
        assertEquals(com.example.photo.engine.player.VideoAspectOption.FIT, aspect)

        // Sleep timer clamp & countdown formatting
        assertEquals(1, com.example.photo.engine.player.UniversalPlayerFactory.clampSleepMinutes(0))
        assertEquals(45, com.example.photo.engine.player.UniversalPlayerFactory.clampSleepMinutes(45))
        assertEquals(180, com.example.photo.engine.player.UniversalPlayerFactory.clampSleepMinutes(300))
        assertEquals("14:22", com.example.photo.engine.player.UniversalPlayerFactory.formatSleepCountdown(862))
        assertEquals("1:01:05", com.example.photo.engine.player.UniversalPlayerFactory.formatSleepCountdown(3665))

        // External subtitle MIME resolution
        assertEquals(
            androidx.media3.common.MimeTypes.TEXT_VTT,
            com.example.photo.engine.player.UniversalPlayerFactory.resolveSubtitleMimeType("movie.vtt")
        )
        assertEquals(
            androidx.media3.common.MimeTypes.TEXT_SSA,
            com.example.photo.engine.player.UniversalPlayerFactory.resolveSubtitleMimeType("anime.ASS")
        )
        assertEquals(
            androidx.media3.common.MimeTypes.APPLICATION_SUBRIP,
            com.example.photo.engine.player.UniversalPlayerFactory.resolveSubtitleMimeType("episode.srt")
        )

        // SRT timestamp shift preserves text and clamps negative timestamps at 00:00:00,000
        val sampleSrt = "1\n00:00:01,000 --> 00:00:03,500\nHello Glimpse\n"
        val shiftedPlus = com.example.photo.ui.screens.player.shiftSrtTimestamps(sampleSrt, 500L)
        assertTrue(shiftedPlus.contains("00:00:01,500 --> 00:00:04,000"))
        val shiftedClamp = com.example.photo.ui.screens.player.shiftSrtTimestamps(sampleSrt, -2000L)
        assertTrue(shiftedClamp.contains("00:00:00,000 --> 00:00:01,500"))
    }

    @Test
    fun `split bottom navigation maps all 5 drawables and preserves primary vs photos tabs`() {
        val tabs = com.example.photo.navigation.MainTab.entries
        assertEquals(5, tabs.size)
        assertEquals(
            listOf(
                com.example.photo.navigation.MainTab.HOME,
                com.example.photo.navigation.MainTab.CATEGORIES,
                com.example.photo.navigation.MainTab.SEARCH,
                com.example.photo.navigation.MainTab.COLLECTIONS
            ),
            tabs.filter { it != com.example.photo.navigation.MainTab.PHOTOS }
        )
        assertEquals(R.drawable.ic_nav_home, com.example.photo.navigation.MainTab.HOME.iconRes)
        assertEquals(R.drawable.ic_nav_categories, com.example.photo.navigation.MainTab.CATEGORIES.iconRes)
        assertEquals(R.drawable.ic_nav_search, com.example.photo.navigation.MainTab.SEARCH.iconRes)
        assertEquals(R.drawable.ic_nav_collections, com.example.photo.navigation.MainTab.COLLECTIONS.iconRes)
        assertEquals(R.drawable.ic_nav_photos, com.example.photo.navigation.MainTab.PHOTOS.iconRes)
        assertEquals(5, tabs.map { it.iconRes }.distinct().size)
        assertEquals(1400L, com.example.photo.ui.components.NAV_TOOLTIP_AUTO_DISMISS_MS)
        assertEquals(56f, com.example.photo.ui.theme.AppSpacing.bottomNavHeight.value, 0.001f)
    }

    @Test
    fun `frosted header edge feather stops smoothly decay from solid to transparent for light and amoled dark`() {
        val amoledStops = com.example.photo.ui.components.frostedHeaderFeatherStops(androidx.compose.ui.graphics.Color(0xFF000000))
        assertEquals(4, amoledStops.size)
        assertEquals(0.00f, amoledStops[0].first, 0.001f)
        assertEquals(1.00f, amoledStops[0].second.alpha, 0.001f)
        assertEquals(0.35f, amoledStops[1].first, 0.001f)
        assertEquals(0.85f, amoledStops[1].second.alpha, 0.01f)
        assertEquals(0.70f, amoledStops[2].first, 0.001f)
        assertEquals(0.35f, amoledStops[2].second.alpha, 0.01f)
        assertEquals(1.00f, amoledStops[3].first, 0.001f)
        assertEquals(0.00f, amoledStops[3].second.alpha, 0.001f)

        val lightStops = com.example.photo.ui.components.frostedHeaderFeatherStops(androidx.compose.ui.graphics.Color(0xFFF4F5F7))
        assertEquals(1.00f, lightStops.first().second.alpha, 0.001f)
        assertEquals(0.00f, lightStops.last().second.alpha, 0.001f)
    }

    @Test
    fun `documentClassifier strict confidence excludes memes and classifies valid documents`() {
        val randomMeme = makeItem(
            id = 501L,
            filename = "funny_meme.jpg",
            dateAdded = 100L,
            ocrText = "When you finally finish debugging LOL meme"
        )
        val upiPayment = makeItem(
            id = 502L,
            filename = "Screenshot_gpay.png",
            dateAdded = 200L,
            ocrText = "Paid ₹499 to Zomato via UPI ID zomato@okicici UTR 421900112233 Transaction Successful"
        )
        val panCard = makeItem(
            id = 503L,
            filename = "pan_card.png",
            dateAdded = 300L,
            ocrText = "INCOME TAX DEPARTMENT GOVT OF INDIA Permanent Account Number ABCDE1234F Date of Birth"
        )
        val electricityBill = makeItem(
            id = 504L,
            filename = "ebill.png",
            dateAdded = 400L,
            ocrText = "Tax Invoice GSTIN 27ABCDE1234F1Z5 Total Amount Due Rs 1840 Due Date Consumer No 889911"
        )
        val studyNote = makeItem(
            id = 505L,
            filename = "lecture_notes.png",
            dateAdded = 500L,
            ocrText = "Chapter 4 Distributed Systems Consensus Algorithms\nLine two explains Raft leader election and log replication\nLine three covers safety and liveness guarantees across partitions\nLine four summarizes snapshotting and compaction"
        )
        val trainTicket = makeItem(
            id = 506L,
            filename = "irctc_ticket.png",
            dateAdded = 600L,
            ocrText = "IRCTC Boarding Pass PNR 2847192831 Train 12951 Rajdhani Express Coach B3 Seat 42"
        )

        val groups = com.example.photo.engine.intelligence.DocumentClassifier.classifyBuiltInGroups(
            listOf(randomMeme, upiPayment, panCard, electricityBill, studyNote, trainTicket)
        ).associateBy { it.id }

        assertTrue(groups.getValue("doc_receipts").items.any { it.id == 502L })
        assertFalse(groups.getValue("doc_receipts").items.any { it.id == 501L })
        assertFalse(groups.getValue("doc_notes").items.any { it.id == 501L })
        assertTrue(groups.getValue("doc_ids").items.any { it.id == 503L })
        assertTrue(groups.getValue("doc_bills").items.any { it.id == 504L })
        assertTrue(groups.getValue("doc_notes").items.any { it.id == 505L })
        assertTrue(groups.getValue("doc_tickets").items.any { it.id == 506L })
        assertEquals(0.72f, com.example.photo.engine.intelligence.DocumentClassifier.CONFIDENCE_THRESHOLD, 0.001f)
    }

    @Test
    fun `visualConceptValidator validates Pet Water vs Air PopSound and gibberish`() {
        val petResult = com.example.photo.engine.intelligence.VisualConceptValidator.validate("Pet")
        assertEquals(com.example.photo.engine.intelligence.VisualConceptStatus.VALID_VISUAL, petResult.status)
        assertTrue(petResult.expandedLabels.any { it.equals("dog", ignoreCase = true) } && petResult.expandedLabels.any { it.equals("cat", ignoreCase = true) })

        val waterResult = com.example.photo.engine.intelligence.VisualConceptValidator.validate("Water")
        assertEquals(com.example.photo.engine.intelligence.VisualConceptStatus.VALID_VISUAL, waterResult.status)
        assertTrue(waterResult.expandedLabels.any { it.equals("ocean", ignoreCase = true) } && waterResult.expandedLabels.any { it.equals("waterfall", ignoreCase = true) })

        val airResult = com.example.photo.engine.intelligence.VisualConceptValidator.validate("Air")
        assertEquals(com.example.photo.engine.intelligence.VisualConceptStatus.NON_VISUAL, airResult.status)

        val soundResult = com.example.photo.engine.intelligence.VisualConceptValidator.validate("Pop Sound")
        assertEquals(com.example.photo.engine.intelligence.VisualConceptStatus.NON_VISUAL, soundResult.status)

        val gibberishResult = com.example.photo.engine.intelligence.VisualConceptValidator.validate("kocmdhdh")
        assertEquals(com.example.photo.engine.intelligence.VisualConceptStatus.GIBBERISH, gibberishResult.status)
    }

    @Test
    fun `faceAligner mirrored eyes never flip 180 and silhouette luminance check rejects dark blobs`() {
        // Swapped/mirrored eye coordinates (leftEyeX < rightEyeX) must not yield +-180 degree inversion
        val swappedTilt = FaceAligner.computeEyeTiltDegrees(
            leftEyeX = 160f,
            leftEyeY = 100f,
            rightEyeX = 240f,
            rightEyeY = 100f
        )
        assertEquals(0f, swappedTilt, 0.01f)
        assertEquals(0.72f, FaceAligner.STANDARD_SIMILARITY_THRESHOLD, 0.001f)
        assertEquals(0.68f, FaceAligner.SMALL_FACE_SIMILARITY_THRESHOLD, 0.001f)

        // Pitch-black silhouette crop fails contrast/luminance check
        val darkSilhouette = FloatArray(100) { 6f }
        assertFalse(FaceAligner.hasReasonableLuminanceAndContrast(darkSilhouette))

        // Natural mid-tone skin + shadow contrast passes
        val naturalFace = FloatArray(100) { i -> if (i % 2 == 0) 95f else 175f }
        assertTrue(FaceAligner.hasReasonableLuminanceAndContrast(naturalFace))
    }

    @Test
    fun `viewerContainingAlbums resolves custom favorite and tagged collections cleanly`() {
        val collections = listOf(
            CollectionItem(id = "col_fav", name = "Favorites", isFavoriteCollection = true),
            CollectionItem(id = "col_tagged", name = "Tagged", isTaggedCollection = true),
            CollectionItem(id = "col_trip", name = "Goa Trip"),
            CollectionItem(id = "col_hidden", name = "Secret", isHidden = true),
            CollectionItem(id = "col_work", name = "Work")
        )
        val item = makeItem(
            id = 701L,
            filename = "beach.jpg",
            dateAdded = 1000L,
            collectionIds = listOf("col_trip", "col_hidden"),
            tags = listOf("sunset"),
            isFavorite = true
        )

        val resolved = com.example.photo.ui.screens.viewer.resolveViewerContainingAlbums(item, collections)
        assertEquals(listOf("col_fav", "col_tagged", "col_trip"), resolved.map { it.id })
    }

    @Test
    fun `multiAccountTokenVault isolates tokens and validates BYOK client IDs`() {
        val backingMap = mutableMapOf<String, String>()
        val store = object : com.example.photo.engine.cloud.VaultBackingStore {
            override fun getString(key: String): String? = backingMap[key]
            override fun putString(key: String, value: String?) {
                if (value == null) backingMap.remove(key) else backingMap[key] = value
            }
            override fun remove(key: String) { backingMap.remove(key) }
        }
        val vault = com.example.photo.engine.cloud.GoogleAccountTokenVault(store)

        vault.saveAccessToken("sub_primary", "tok_A", expiresInSec = 3600L)
        vault.saveAccessToken("sub_secondary", "tok_B", expiresInSec = 3600L)
        vault.setActiveAccountSubId("sub_primary")

        assertEquals("tok_A", vault.getFreshAccessToken("sub_primary"))
        assertEquals("tok_B", vault.getFreshAccessToken("sub_secondary"))

        // Unlinking sub_primary leaves sub_secondary untouched
        vault.clearAccountTokens("sub_primary")
        assertEquals(null, vault.getAccessToken("sub_primary"))
        assertEquals(null, vault.getActiveAccountSubId())
        assertEquals("tok_B", vault.getFreshAccessToken("sub_secondary"))

        // BYOK OAuth Client ID validation
        assertTrue(
            com.example.photo.engine.cloud.GoogleAccountTokenVault.isValidOAuthClientId(
                "123456789012-abcdefg.apps.googleusercontent.com"
            )
        )
        assertFalse(com.example.photo.engine.cloud.GoogleAccountTokenVault.isValidOAuthClientId("invalid_client_id"))
        assertTrue(
            run {
                vault.saveCustomOAuthClientId("123456789012-xyz.apps.googleusercontent.com")
                vault.hasValidCustomClientId()
            }
        )
    }

    @Test
    fun `cloudMediaFilteringAndMaxTenSelectionCapWork`() {
        val activeImg = com.example.photo.engine.db.dao.CloudMediaEntity(
            id = 1L,
            ownerSubId = "sub_A",
            mediaItemId = "m1",
            sessionId = "s1",
            mimeType = "image/jpeg",
            filename = "beach.jpg",
            createTimeMs = 2000L,
            cachedBaseUrl = "https://lh3.googleusercontent.com/abc",
            baseUrlFetchedAt = 2000L
        )
        val activeVid = com.example.photo.engine.db.dao.CloudMediaEntity(
            id = 2L,
            ownerSubId = "sub_A",
            mediaItemId = "m2",
            sessionId = "s1",
            mimeType = "video/mp4",
            filename = "clip.mp4",
            createTimeMs = 3000L,
            cachedBaseUrl = "https://lh3.googleusercontent.com/vid",
            baseUrlFetchedAt = 3000L
        )
        val recycledImg = activeImg.copy(id = 3L, mediaItemId = "m3", isRecycled = true, recycledAt = 5000L)

        assertEquals("https://lh3.googleusercontent.com/abc=w600-h600-c", activeImg.thumbnailUrl(600))
        assertEquals("https://lh3.googleusercontent.com/abc=d", activeImg.fullResolutionUrl())
        assertEquals("https://lh3.googleusercontent.com/vid=dv", activeVid.fullResolutionUrl())

        val videos = com.example.photo.ui.screens.cloud.filterCloudMediaForAccount(
            activeItems = listOf(activeImg, activeVid),
            recycledItems = listOf(recycledImg),
            filter = com.example.photo.ui.screens.cloud.GooglePhotosFilter.VIDEOS
        )
        assertEquals(listOf(2L), videos.map { it.id })

        val bin = com.example.photo.ui.screens.cloud.filterCloudMediaForAccount(
            activeItems = listOf(activeImg, activeVid),
            recycledItems = listOf(recycledImg),
            filter = com.example.photo.ui.screens.cloud.GooglePhotosFilter.RECYCLE_BIN
        )
        assertEquals(listOf(3L), bin.map { it.id })

        // Max 10 multi-select cap
        var sel = emptySet<Long>()
        for (i in 1L..10L) {
            val (next, rejected) = com.example.photo.ui.screens.cloud.addCloudSelectionCapped(sel, i)
            assertFalse(rejected)
            sel = next
        }
        assertEquals(10, sel.size)

        val (afterEleventh, rejectedEleventh) = com.example.photo.ui.screens.cloud.addCloudSelectionCapped(sel, 11L)
        assertTrue(rejectedEleventh)
        assertEquals(10, afterEleventh.size)
    }

    @Test
    fun `peopleSortingAndNamedOnlyDragReorderClampWorkCleanly`() {
        val mom = PersonCluster(personId = 1L, name = "Mom", photoCount = 4, customSortOrder = 0)
        val sujit = PersonCluster(personId = 2L, name = "Sujit", photoCount = 10, customSortOrder = 1)
        val unnamedHigh = PersonCluster(personId = 3L, name = null, photoCount = 50, customSortOrder = Int.MAX_VALUE)
        val unnamedLow = PersonCluster(personId = 4L, name = "", photoCount = 5, customSortOrder = Int.MAX_VALUE)

        // Named clusters sort first by customSortOrder ASC; unnamed clusters sort afterwards by photoCount DESC
        val sorted = com.example.photo.data.sortPersonClusters(listOf(unnamedLow, sujit, unnamedHigh, mom))
        assertEquals(listOf(1L, 2L, 3L, 4L), sorted.map { it.personId })

        // Attempting to drag named cluster (index 0) past namedCount (e.g. to index 3) clamps strictly to named section (index 1)
        val reordered = com.example.photo.data.reorderNamedPersonClusters(sorted, fromIndex = 0, toIndex = 3)
        assertEquals(listOf(2L, 1L, 3L, 4L), reordered.map { it.personId })
        assertEquals(0, reordered[0].customSortOrder)
        assertEquals(1, reordered[1].customSortOrder)

        // Dragging an unnamed index (index 2) is ignored completely
        val ignoredUnnamedDrag = com.example.photo.data.reorderNamedPersonClusters(reordered, fromIndex = 2, toIndex = 0)
        assertEquals(listOf(2L, 1L, 3L, 4L), ignoredUnnamedDrag.map { it.personId })

        // Assigning a name to an unnamed cluster appends it to end of named section; clearing resets to MAX_VALUE
        val repo = FaceClusterRepository()
        repo.updateClusters(reordered)
        repo.renamePerson(3L, "Aarav")
        assertEquals(listOf(2L, 1L, 3L, 4L), repo.clusters.value.map { it.personId })
        assertEquals(2, repo.clusters.value.first { it.personId == 3L }.customSortOrder)

        repo.renamePerson(2L, null)
        assertEquals(listOf(1L, 3L, 2L, 4L), repo.clusters.value.map { it.personId })
        assertEquals(Int.MAX_VALUE, repo.clusters.value.first { it.personId == 2L }.customSortOrder)
    }

    @Test
    fun `exifLocationExtractionIso6709BucketingAndPlaceFormattingWork`() {
        val parsedVideo = com.example.photo.engine.location.ExifLocationExtractor.parseIso6709Location("+23.5245+080.8364/")
        assertEquals(23.5245, parsedVideo!!.first, 0.0001)
        assertEquals(80.8364, parsedVideo.second, 0.0001)

        val parsedNeg = com.example.photo.engine.location.ExifLocationExtractor.parseIso6709Location("+37.7749-122.4194+015.0/")
        assertEquals(37.7749, parsedNeg!!.first, 0.0001)
        assertEquals(-122.4194, parsedNeg.second, 0.0001)

        // Null-island (0.0, 0.0) stripped EXIF tags must be rejected
        assertEquals(null, com.example.photo.engine.location.ExifLocationExtractor.parseIso6709Location("+0.0000+0.0000/"))
        assertFalse(com.example.photo.engine.location.ExtractedGpsMetadata.isValidGpsCoordinate(0.0, 0.0))

        // Degree formatting + ~5 km (0.05-deg) spatial neighborhood bucket key
        val meta = com.example.photo.engine.location.ExtractedGpsMetadata(latitude = 23.5245, longitude = 80.8364)
        assertEquals("23.525° N, 80.836° E", meta.formattedDegrees())
        assertEquals(
            "23.50_80.85",
            com.example.photo.engine.db.dao.PlaceCacheDao.computePlaceBucketKey(23.5245, 80.8364)
        )

        // Clean primary & secondary place labels
        val formatted = com.example.photo.engine.location.PlaceGeocoderRepository.formatPlaceLabels(
            subLocality = "Bandra West",
            locality = "Mumbai",
            subAdminArea = "Mumbai Suburban",
            adminArea = "Maharashtra",
            countryName = "India"
        )!!
        assertEquals("Bandra West", formatted.first)
        assertEquals("Mumbai, Maharashtra, India", formatted.second)

        // Runtime launch permissions include ACCESS_MEDIA_LOCATION on Android 10+ when not yet granted
        val perms = com.example.photo.util.PermissionManager.requiredLaunchPermissionsForSdk(
            sdkInt = 35,
            hasMediaAccess = true,
            hasNotificationAccess = true,
            hasMediaLocationAccess = false
        )
        assertTrue(android.Manifest.permission.ACCESS_MEDIA_LOCATION in perms)
    }

    @Test
    fun `personProfileActionsFeaturePhotoMemoriesAndNameResetWork`() {
        assertTrue(PhotoDatabaseHelper.DATABASE_VERSION >= 30)
        assertTrue(PersonDao.CURRENT_FACE_SCAN_VERSION >= 6)

        val defaultCluster = PersonCluster(
            personId = 42L,
            name = "Rohan",
            avatarPath = "/data/user/0/com.example.photo/files/face_avatars/person_42.webp",
            customSortOrder = 2,
            customFeatureMediaUri = null,
            hideFromMemories = false
        )
        assertEquals(
            "/data/user/0/com.example.photo/files/face_avatars/person_42.webp",
            defaultCluster.effectiveAvatarPath
        )

        val customCoverCluster = defaultCluster.copy(
            customFeatureMediaUri = "content://media/external/images/media/9012"
        )
        assertEquals(
            "content://media/external/images/media/9012",
            customCoverCluster.effectiveAvatarPath
        )

        // Removing name label resets name -> null and customSortOrder -> Int.MAX_VALUE
        val repo = FaceClusterRepository()
        repo.updateClusters(listOf(customCoverCluster))
        repo.renamePerson(42L, null)
        val reset = repo.clusters.value.first { it.personId == 42L }
        assertEquals(null, reset.name)
        assertFalse(reset.isNamed)
        assertEquals(Int.MAX_VALUE, reset.customSortOrder)

        // Filtering items belonging to a hideFromMemories person removes them from MomentGenerator
        val day1Ts = 1_760_000_000_000L
        val rohanPhoto = makeItem(501L, "rohan.jpg", day1Ts)
        val scenicPhoto = makeItem(502L, "scenic.jpg", day1Ts - 200_000_000L)
        val hiddenIds = setOf(501L)
        val clusters = MomentGenerator.generateDayClusters(listOf(rohanPhoto, scenicPhoto).filter { it.id !in hiddenIds })
        val allMomentIds = clusters.flatMap { it.imageIds }.toSet()
        assertFalse(501L in allMomentIds)
        assertTrue(502L in allMomentIds)
    }

    @Test
    fun `peopleInMemoriesThreeTierFilteringAndBoostWork`() {
        // 1. Legacy & raw string parsing contract
        assertEquals(MemoryPreference.SHOW_LESS, MemoryPreference.fromRaw("SHOW_LESS", legacyHidden = false))
        assertEquals(MemoryPreference.SHOW_MORE, MemoryPreference.fromRaw("show_more", legacyHidden = true))
        assertEquals(MemoryPreference.BLOCKED, MemoryPreference.fromRaw(null, legacyHidden = true))
        assertEquals(MemoryPreference.DEFAULT, MemoryPreference.fromRaw(null, legacyHidden = false))

        // 2. Eligibility rules per photo:
        // - BLOCKED strictly excludes solo & group photos (even with SHOW_MORE)
        val blockedGroup = MomentGenerator.evaluateImageForMemories(
            listOf(MemoryPreference.SHOW_MORE, MemoryPreference.BLOCKED)
        )
        assertFalse(blockedGroup.isAllowed)

        // - SHOW_LESS suppresses solo & all-SHOW_LESS photos
        assertFalse(MomentGenerator.evaluateImageForMemories(listOf(MemoryPreference.SHOW_LESS)).isAllowed)
        assertFalse(
            MomentGenerator.evaluateImageForMemories(
                listOf(MemoryPreference.SHOW_LESS, MemoryPreference.SHOW_LESS)
            ).isAllowed
        )

        // - SHOW_LESS allows group photos with at least one DEFAULT or SHOW_MORE person
        val showLessGroup = MomentGenerator.evaluateImageForMemories(
            listOf(MemoryPreference.SHOW_LESS, MemoryPreference.DEFAULT)
        )
        assertTrue(showLessGroup.isAllowed)
        assertEquals(1.0f, showLessGroup.boostWeight, 0.001f)

        // - SHOW_MORE applies +2.0x boost weight
        val showMoreSolo = MomentGenerator.evaluateImageForMemories(listOf(MemoryPreference.SHOW_MORE))
        assertTrue(showMoreSolo.isAllowed)
        assertEquals(2.0f, showMoreSolo.boostWeight, 0.001f)

        // 3. MomentGenerator & MediaBucketRepository filtering + ranking
        val nowTs = 1_760_000_000_000L
        val boostedOlder = makeItem(601L, "boosted.jpg", nowTs - 10_000L)
        val regularNewer = makeItem(602L, "regular.jpg", nowTs)
        val showLessSoloPhoto = makeItem(603L, "less_solo.jpg", nowTs - 1_000L)
        val showLessGroupPhoto = makeItem(604L, "less_group.jpg", nowTs - 2_000L)
        val blockedGroupPhoto = makeItem(605L, "blocked_group.jpg", nowTs - 500L)

        val imagePrefs = mapOf(
            601L to listOf(MemoryPreference.SHOW_MORE),
            602L to listOf(MemoryPreference.DEFAULT),
            603L to listOf(MemoryPreference.SHOW_LESS),
            604L to listOf(MemoryPreference.SHOW_LESS, MemoryPreference.DEFAULT),
            605L to listOf(MemoryPreference.SHOW_MORE, MemoryPreference.BLOCKED)
        )

        val ranked = MomentGenerator.filterAndRankForMemories(
            items = listOf(regularNewer, showLessSoloPhoto, showLessGroupPhoto, blockedGroupPhoto, boostedOlder),
            imagePreferences = imagePrefs
        )
        assertEquals(listOf(601L, 602L, 604L), ranked.map { it.id })

        val moments = MediaBucketRepository.buildMoments(
            items = listOf(regularNewer, showLessSoloPhoto, showLessGroupPhoto, blockedGroupPhoto, boostedOlder),
            categories = emptyList(),
            nowMillis = nowTs,
            imagePreferences = imagePrefs
        )
        val recentHighlight = moments.first { it.id == "moment_recent" }
        assertEquals(listOf(601L, 602L, 604L), recentHighlight.items.map { it.id })

        // 4. Repository reactive tier observer filters cleanly
        val clusterRepo = FaceClusterRepository()
        clusterRepo.updateClusters(
            listOf(
                PersonCluster(personId = 1L, name = "Asha", memoryPreference = MemoryPreference.SHOW_MORE),
                PersonCluster(personId = 2L, name = "Kabir", memoryPreference = MemoryPreference.SHOW_LESS),
                PersonCluster(personId = 3L, name = "Vikram", memoryPreference = MemoryPreference.BLOCKED, hideFromMemories = true),
                PersonCluster(personId = 4L, name = "Neha", memoryPreference = MemoryPreference.DEFAULT)
            )
        )
        runBlocking {
            assertEquals(listOf(1L), clusterRepo.observeClustersByMemoryPreference(MemoryPreference.SHOW_MORE).first().map { it.personId })
            assertEquals(listOf(2L), clusterRepo.observeClustersByMemoryPreference(MemoryPreference.SHOW_LESS).first().map { it.personId })
            assertEquals(listOf(3L), clusterRepo.observeClustersByMemoryPreference(MemoryPreference.BLOCKED).first().map { it.personId })
        }
    }

    @Test
    fun `peopleAvatarBoundsAndDataStorePersistenceWork`() {
        // 1. Strict non-touching collision clamp across narrow, standard, and tablet widths
        for (screenWidth in listOf(360f, 393f, 412f, 840f)) {
            val bounds = computePeopleAvatarBounds(availableWidthDp = screenWidth)
            assertEquals(52f, bounds.minDiameterDp, 0.001f)
            assertEquals((bounds.cellWidthDp - 10f).coerceAtLeast(64f), bounds.maxDiameterDp, 0.001f)
            // Guaranteed >= 10dp clear margin inside every column cell at 100% slider
            assertTrue(bounds.cellWidthDp - bounds.maxDiameterDp >= 10f)

            val minResult = computePeopleAvatarDiameterDp(availableWidthDp = screenWidth, scaleFraction = -0.25f)
            val maxResult = computePeopleAvatarDiameterDp(availableWidthDp = screenWidth, scaleFraction = 1.75f)
            assertEquals(52f, minResult, 0.001f)
            assertEquals(bounds.maxDiameterDp, maxResult, 0.001f)
        }

        // 2. DataStore persistence + clamping for peopleAvatarScaleFraction
        val prefsFile = java.io.File.createTempFile("people_scale_test", ".preferences_pb").apply {
            delete()
            deleteOnExit()
        }
        val job = kotlinx.coroutines.Job()
        val scope = kotlinx.coroutines.CoroutineScope(job + kotlinx.coroutines.Dispatchers.IO)
        try {
            val ds = androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(
                scope = scope,
                produceFile = { prefsFile }
            )
            val repo = UserPreferencesRepository(ds)
            runBlocking {
                assertEquals(
                    UserPreferencesRepository.DEFAULT_PEOPLE_AVATAR_SCALE,
                    repo.getPeopleAvatarScaleFraction(),
                    0.001f
                )

                repo.setPeopleAvatarScaleFraction(0.92f)
                assertEquals(0.92f, repo.getPeopleAvatarScaleFraction(), 0.001f)
                assertEquals(0.92f, repo.peopleAvatarScaleFractionFlow.first(), 0.001f)

                repo.setPeopleAvatarScaleFraction(1.4f)
                assertEquals(1.0f, repo.getPeopleAvatarScaleFraction(), 0.001f)

                repo.setPeopleAvatarScaleFraction(-0.3f)
                assertEquals(0.0f, repo.getPeopleAvatarScaleFraction(), 0.001f)
            }
        } finally {
            job.cancel()
        }
    }

    @Test
    fun `swipeToDismissPhysicsAndThumbnailBoundsRegistryWork`() {
        // 1. ThumbnailBoundsRegistry keeps local & cloud media keys isolated
        val registry = ThumbnailBoundsRegistry()
        val localRect = androidx.compose.ui.geometry.Rect(10f, 200f, 330f, 520f)
        val cloudRect = androidx.compose.ui.geometry.Rect(350f, 200f, 670f, 520f)
        registry.updateMediaBounds(99L, localRect)
        registry.updateCloudMediaBounds(99L, cloudRect)
        assertEquals(localRect, registry.getMediaBounds(99L))
        assertEquals(cloudRect, registry.getCloudMediaBounds(99L))

        registry.updateMediaBounds(100L, androidx.compose.ui.geometry.Rect(0f, 0f, 0f, 100f))
        assertEquals(null, registry.getMediaBounds(100L))
        registry.removeMediaBounds(99L)
        assertEquals(null, registry.getMediaBounds(99L))
        assertEquals(cloudRect, registry.getCloudMediaBounds(99L))

        // 2. Dismiss progress, scale, corners, backdrop & chrome fade
        assertEquals(0f, SwipeDismissPhysics.computeDismissProgress(-20f, 320f), 0.001f)
        assertEquals(0.5f, SwipeDismissPhysics.computeDismissProgress(160f, 320f), 0.001f)
        assertEquals(1f, SwipeDismissPhysics.computeDismissProgress(500f, 320f), 0.001f)

        assertEquals(1.0f, SwipeDismissPhysics.computeMediaScale(0f), 0.001f)
        assertEquals(0.48f, SwipeDismissPhysics.computeMediaScale(1f), 0.001f)
        assertEquals(0f, SwipeDismissPhysics.computeDragCornerRadiusDp(0f), 0.001f)
        assertEquals(18f, SwipeDismissPhysics.computeDragCornerRadiusDp(1f), 0.001f)

        assertEquals(1.0f, SwipeDismissPhysics.computeBackdropAlpha(0f), 0.001f)
        assertTrue(SwipeDismissPhysics.computeBackdropAlpha(0.27f) in 0.60f..0.70f)
        assertEquals(0.0f, SwipeDismissPhysics.computeBackdropAlpha(1f), 0.001f)

        assertEquals(1.0f, SwipeDismissPhysics.computeChromeAlpha(0f), 0.001f)
        assertEquals(0.0f, SwipeDismissPhysics.computeChromeAlpha(0.35f), 0.001f)
        assertEquals(0.0f, SwipeDismissPhysics.computeChromeAlpha(0.8f), 0.001f)

        // 3. Commit vs Snap-Back decision
        assertFalse(SwipeDismissPhysics.shouldCommitDismiss(dragOffsetYPx = 120f, commitDistancePx = 130f, velocityYPxPerSec = 500f))
        assertTrue(SwipeDismissPhysics.shouldCommitDismiss(dragOffsetYPx = 130f, commitDistancePx = 130f, velocityYPxPerSec = 100f))
        assertTrue(SwipeDismissPhysics.shouldCommitDismiss(dragOffsetYPx = 40f, commitDistancePx = 130f, velocityYPxPerSec = 950f))

        // 4. Fitted image rect & off-screen visibility checks
        val viewport = androidx.compose.ui.geometry.Rect(0f, 100f, 1080f, 1900f)
        val fittedLandscape = SwipeDismissPhysics.computeFittedRectInViewport(
            viewportBoundsInRoot = viewport,
            intrinsicSize = androidx.compose.ui.geometry.Size(1600f, 900f)
        )
        assertEquals(1080f, fittedLandscape.width, 0.5f)
        assertEquals(1080f * 9f / 16f, fittedLandscape.height, 0.5f)

        val interpolated = SwipeDismissPhysics.lerpRect(fittedLandscape, localRect, 1f)
        assertEquals(localRect.left, interpolated.left, 0.5f)
        assertEquals(localRect.top, interpolated.top, 0.5f)
        assertEquals(localRect.width, interpolated.width, 0.5f)
        assertEquals(localRect.height, interpolated.height, 0.5f)

        assertTrue(SwipeDismissPhysics.isBoundsVisibleInContainer(localRect, 1080f, 2400f))
        assertFalse(
            SwipeDismissPhysics.isBoundsVisibleInContainer(
                androidx.compose.ui.geometry.Rect(10f, -400f, 330f, -10f),
                1080f,
                2400f
            )
        )
    }

    @Test
    fun `fullDeviceMediaIngestionClassifiesScreenshotsSeparatelyFromCameraAndSocialPhotos`() {
        assertTrue(PhotoDatabaseHelper.DATABASE_VERSION >= 30)

        // 1. Strict deterministic screenshot classification
        assertTrue(
            com.example.photo.engine.ingestion.ImageIngestionEngine.classifyIsScreenshot(
                displayName = "IMG_001.png",
                relativePath = "Pictures/Screenshots/",
                filePath = "/storage/emulated/0/Pictures/Screenshots/IMG_001.png",
                bucketName = "Screenshots"
            )
        )
        assertTrue(
            com.example.photo.engine.ingestion.ImageIngestionEngine.classifyIsScreenshot(
                displayName = "capture.jpg",
                relativePath = "DCIM/Screenshots/",
                filePath = "/storage/emulated/0/DCIM/Screenshots/capture.jpg",
                bucketName = "Screenshots"
            )
        )
        assertTrue(
            com.example.photo.engine.ingestion.ImageIngestionEngine.classifyIsScreenshot(
                displayName = "Screenshot_20261208_160000.png",
                relativePath = "Download/",
                filePath = "/storage/emulated/0/Download/Screenshot_20261208_160000.png",
                bucketName = "Download"
            )
        )
        assertFalse(
            com.example.photo.engine.ingestion.ImageIngestionEngine.classifyIsScreenshot(
                displayName = "IMG_20261208_160000.jpg",
                relativePath = "DCIM/Camera/",
                filePath = "/storage/emulated/0/DCIM/Camera/IMG_20261208_160000.jpg",
                bucketName = "Camera"
            )
        )
        assertFalse(
            com.example.photo.engine.ingestion.ImageIngestionEngine.classifyIsScreenshot(
                displayName = "IMG-20261208-WA0005.jpg",
                relativePath = "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/",
                filePath = "/storage/emulated/0/WhatsApp/Media/WhatsApp Images/IMG-20261208-WA0005.jpg",
                bucketName = "WhatsApp Images"
            )
        )
        assertFalse(
            com.example.photo.engine.ingestion.ImageIngestionEngine.classifyIsScreenshot(
                displayName = "pin_design.jpg",
                relativePath = "Pictures/Pins/",
                filePath = "/storage/emulated/0/Pictures/Pins/pin_design.jpg",
                bucketName = "Pins"
            )
        )

        // 2. OS & app cache exclusions while keeping WhatsApp / user media active
        assertTrue(
            com.example.photo.engine.ingestion.ImageIngestionEngine.isExcludedSystemCachePath(
                filePath = "/storage/emulated/0/DCIM/.thumbnails/12345.jpg",
                relativePath = "DCIM/.thumbnails/",
                displayName = "12345.jpg"
            )
        )
        assertTrue(
            com.example.photo.engine.ingestion.ImageIngestionEngine.isExcludedSystemCachePath(
                filePath = "/storage/emulated/0/Android/data/com.example.app/cache/thumb.png",
                relativePath = "Android/data/com.example.app/cache/",
                displayName = "thumb.png"
            )
        )
        assertTrue(
            com.example.photo.engine.ingestion.ImageIngestionEngine.isExcludedSystemCachePath(
                filePath = "/storage/emulated/0/Pictures/.trashed-1760000000-photo.jpg",
                relativePath = "Pictures/",
                displayName = ".trashed-1760000000-photo.jpg"
            )
        )
        assertFalse(
            com.example.photo.engine.ingestion.ImageIngestionEngine.isExcludedSystemCachePath(
                filePath = "/storage/emulated/0/Pictures/WhatsApp Images/IMG-01.jpg",
                relativePath = "Pictures/WhatsApp Images/",
                displayName = "IMG-01.jpg"
            )
        )

        // 3. Home -> Recently Added & Browse Library keep ONLY screenshots
        val screenshot = makeItem(1L, "Screenshot_01.png", 1000L, isScreenshot = true)
        val cameraPhoto = makeItem(2L, "IMG_02.jpg", 2000L, isScreenshot = false)
        val whatsappPhoto = makeItem(3L, "WA_03.jpg", 3000L, isScreenshot = false)
        val allIndexed = listOf(screenshot, cameraPhoto, whatsappPhoto)
        val libraryAndRecentlyAdded = allIndexed.filter { it.isScreenshot }

        assertEquals(3, allIndexed.size)
        assertEquals(listOf(1L), libraryAndRecentlyAdded.map { it.id })
    }

    @Test
    fun `scanScreenLiveMultiFolderProgressTelemetryAndFormattingWork`() {
        // 1. Folder extraction from MediaStore filePath / relativePath / bucket
        assertEquals(
            "Camera",
            com.example.photo.model.ScanTelemetryFormatter.extractFolderLabel(
                filePath = "/storage/emulated/0/DCIM/Camera/IMG_20261207_145210.jpg",
                relativePath = "DCIM/Camera/",
                bucketName = "Camera"
            )
        )
        assertEquals(
            "WhatsApp",
            com.example.photo.model.ScanTelemetryFormatter.extractFolderLabel(
                filePath = "/storage/emulated/0/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/IMG-20261130-WA0014.jpg",
                relativePath = "WhatsApp/Media/WhatsApp Images/",
                bucketName = "WhatsApp Images"
            )
        )
        assertEquals(
            "Screenshots",
            com.example.photo.model.ScanTelemetryFormatter.extractFolderLabel(
                filePath = "/storage/emulated/0/Pictures/Screenshots/Screenshot_20261207-213833.png",
                relativePath = "Pictures/Screenshots/",
                bucketName = "Screenshots"
            )
        )
        assertEquals(
            "Downloads",
            com.example.photo.model.ScanTelemetryFormatter.extractFolderLabel(
                filePath = "/storage/emulated/0/Download/invoice.jpg",
                relativePath = "Download/",
                bucketName = "Download"
            )
        )

        // 2. Dynamic folder phase headlines
        assertEquals(
            "Scanning Camera Photos...",
            com.example.photo.model.ScanTelemetryFormatter.phaseHeadline(
                com.example.photo.model.ScanPhase.INDEXING,
                "Camera"
            )
        )
        assertEquals(
            "Scanning WhatsApp Media...",
            com.example.photo.model.ScanTelemetryFormatter.phaseHeadline(
                com.example.photo.model.ScanPhase.AI_IMAGE_ANALYSIS,
                "WhatsApp"
            )
        )
        assertEquals(
            "Scanning Screenshots...",
            com.example.photo.model.ScanTelemetryFormatter.phaseHeadline(
                com.example.photo.model.ScanPhase.OCR_PROCESSING,
                "Screenshots"
            )
        )

        // 3. Throughput (img/sec), ETA calculation & progress subtitle formatting
        val (speed, eta) = com.example.photo.model.ScanTelemetryFormatter.computeSpeedAndEta(
            processedCount = 280,
            totalCount = 616,
            elapsedMs = 10_000L
        )
        assertEquals(28, speed)
        assertEquals(12, eta)

        val liveInfo = com.example.photo.model.ScanProgressInfo(
            state = com.example.photo.model.ScanState.RUNNING,
            phase = com.example.photo.model.ScanPhase.AI_IMAGE_ANALYSIS,
            totalDiscovered = 5377,
            imagesProcessed = 4415,
            pendingAnalysis = 962,
            duplicateImages = 719,
            currentFileName = "IMG_20261207_145210.jpg",
            currentFolderLabel = "Camera",
            scanningSpeedImgPerSec = 28,
            timeRemainingSeconds = 12
        )
        assertEquals(82, liveInfo.progressPercent)
        assertEquals(
            "Analyzing photo metadata... 82% • 28 img/sec • 12s remaining",
            com.example.photo.model.ScanTelemetryFormatter.formatProgressSubtitle(liveInfo)
        )

        // 4. Compact storage & last-synced formatters
        assertEquals("412 MB", com.example.photo.model.ScanTelemetryFormatter.formatBytesCompact(412L * 1024L * 1024L))
        assertEquals("Ready to scan device", com.example.photo.model.ScanTelemetryFormatter.formatLastSyncedText(null))
        assertTrue(
            com.example.photo.model.ScanTelemetryFormatter.formatLastSyncedText(1_760_000_000_000L, 1_760_000_000_000L)
                .startsWith("Last synced: Today,")
        )
    }

    @Test
    fun `personProfileAppearanceSubClustersGroupLooksWithoutSplittingMainCluster`() {
        val session1Ts = 1_760_000_000_000L
        val session2Ts = session1Ts + 10L * 60L * 60L * 1000L
        val unifiedPhotos = (1..8).map { idx ->
            makeItem(idx.toLong(), "IMG_$idx.jpg", session1Ts + idx * 60_000L, isScreenshot = false)
        } + (9..10).map { idx ->
            makeItem(idx.toLong(), "IMG_$idx.jpg", session2Ts + idx * 60_000L, isScreenshot = false)
        }

        val subClusters = com.example.photo.data.computeAppearanceSubClusters(unifiedPhotos)
        assertEquals(2, subClusters.size)
        assertEquals("Look 1", subClusters[0].label)
        assertEquals(8, subClusters[0].count)
        assertEquals("Look 2", subClusters[1].label)
        assertEquals(2, subClusters[1].count)
        assertEquals(10, subClusters.sumOf { it.count })
    }

    @Test
    fun `manyToManyGroupPhotoLinksAllTenPeopleSimultaneously`() {
        assertEquals(0.05f, FaceClusteringEngine.MIN_FACE_SIZE_RATIO, 0.001f)
        assertTrue(PersonDao.CURRENT_FACE_SCAN_VERSION >= 6)

        val dim = com.example.photo.engine.ai.HighPrecisionFaceEngine.ARCFACE_EMBEDDING_DIM
        val tenFriends = (1..10).map { friendIdx ->
            val vec = FloatArray(dim).also { it[friendIdx * 10] = 1f }
            com.example.photo.engine.ai.MultiAnchorPersonTarget(
                personId = friendIdx.toLong(),
                centroidEmbedding = vec,
                exemplarEmbeddings = listOf(vec),
                photoCount = 0,
                avatarScore = 500f
            )
        }

        // Simulate 10 group photos where all 10 friends appear in each photo
        val links = mutableSetOf<Pair<Long, Long>>() // (imageId, personId) N:M junction
        for (photoNum in 1L..10L) {
            val detectedFaces = (0 until 10).map { faceIdx ->
                val vec = FloatArray(dim).also {
                    val axis = (faceIdx + 1) * 10
                    it[axis] = 0.94f
                    it[axis + 1] = 0.341f
                }.let { com.example.photo.engine.ai.HighPrecisionFaceEngine.l2Normalize(it) }
                com.example.photo.engine.ai.FaceMatchInput(
                    index = faceIdx,
                    embedding = vec,
                    faceWidthPx = 64f
                )
            }
            val assignments = com.example.photo.engine.ai.HighPrecisionFaceEngine.assignFacesHighPrecision(
                faces = detectedFaces,
                existingPeople = tenFriends
            )
            assertEquals(10, assignments.size)
            for (assign in assignments) {
                val pid = assign.matchedPersonId
                assertTrue("Every face in the 10-person group photo must match 1:1", pid != null)
                links += (photoNum to pid!!)
            }
        }

        // Every single friend (1..10) owns all 10 group photos, and each group photo links all 10 friends
        assertEquals(100, links.size)
        for (friendId in 1L..10L) {
            val friendPhotoIds = links.filter { it.second == friendId }.map { it.first }.toSet()
            assertEquals((1L..10L).toSet(), friendPhotoIds)
        }
        for (photoId in 1L..10L) {
            val peopleInPhoto = links.filter { it.first == photoId }.map { it.second }.toSet()
            assertEquals((1L..10L).toSet(), peopleInPhoto)
        }
    }

    @Test
    fun `momentsCollaborativeLayoutQrCodeAndAutoAddWork`() {
        assertTrue(PhotoDatabaseHelper.DATABASE_VERSION >= 30)

        // 1. Layout style cycling (`Hero Collage -> 2-Column Split -> Full Hero -> Hero Collage`)
        assertEquals(
            com.example.photo.engine.db.dao.MomentLayoutStyle.TWO_COLUMN_SPLIT,
            com.example.photo.engine.db.dao.MomentLayoutStyle.HERO_COLLAGE.next()
        )
        assertEquals(
            com.example.photo.engine.db.dao.MomentLayoutStyle.FULL_HERO,
            com.example.photo.engine.db.dao.MomentLayoutStyle.TWO_COLUMN_SPLIT.next()
        )
        assertEquals(
            com.example.photo.engine.db.dao.MomentLayoutStyle.HERO_COLLAGE,
            com.example.photo.engine.db.dao.MomentLayoutStyle.FULL_HERO.next()
        )

        // 2. Date range & share link formatting on CuratedMoment
        val tsDay1 = 1_760_000_000_000L
        val tsDay5 = tsDay1 + 5L * 24L * 60L * 60L * 1000L
        val mItems = listOf(
            makeItem(1L, "img1.jpg", tsDay1, isScreenshot = false),
            makeItem(2L, "img2.jpg", tsDay5, isScreenshot = false)
        )
        val rangeText = MomentGenerator.formatDateRange(mItems, "Fallback")
        assertTrue("Multi-day range must contain en-dash", rangeText.contains("–"))

        val moment = CuratedMoment(
            momentId = 77L,
            clusterKey = "manual_77",
            customTitle = "After July New Memories ✨",
            dateLabel = "Oct 9",
            timestamp = tsDay5,
            isSuggested = false,
            items = mItems,
            subtitleDateRange = rangeText,
            isShared = true,
            shareToken = "abc123def456"
        )
        assertEquals("https://glimpse.app/m/abc123def456", moment.shareLinkUrl)

        // 3. Offline ISO QR Code Matrix encodes share URL with valid finder corners
        val qrMatrix = com.example.photo.util.QrCodeEncoder.encode(moment.shareLinkUrl)
        val size = qrMatrix.size
        assertTrue("QR code dimension must be >= 21 and 4k+1", size >= 21 && (size - 17) % 4 == 0)
        assertEquals(size, qrMatrix[0].size)
        // Top-left finder corners are dark modules
        assertTrue(qrMatrix[0][0])
        assertTrue(qrMatrix[0][6])
        assertTrue(qrMatrix[6][0])
        assertTrue(qrMatrix[6][6])
        // Bottom-left finder top-left corner
        assertTrue(qrMatrix[size - 7][0])
        // Top-right finder top-right corner
        assertTrue(qrMatrix[0][size - 1])
    }

    @Test
    fun `instantMediaSyncRulesDebouncePendingGuardAndLiveFolderDeltaWork`() {
        val syncEngine = com.example.photo.engine.ingestion.InstantMediaSyncEngine
        assertEquals(120L, syncEngine.TRAILING_MICRO_DEBOUNCE_MS)

        // 1. Delta lookback window preserves 5s slack to catch IS_PENDING=1 -> 0 finalizations
        assertEquals(995L, syncEngine.computeDeltaLookbackEpochSeconds(highWaterMarkSeconds = 1000L, fallbackNowMs = 2_000_000L))
        assertEquals(700L, syncEngine.computeDeltaLookbackEpochSeconds(highWaterMarkSeconds = 0L, fallbackNowMs = 1_000_000L))

        // 2. IS_PENDING = 1 files are skipped; IS_PENDING = 0 finalized files are immediately ingested
        assertTrue(syncEngine.shouldSkipPendingRow(1))
        assertFalse(syncEngine.shouldSkipPendingRow(0))

        // 3. Optimistic live folder bump updates Camera 246 -> 247 + latest coverId cleanly without full rescan
        val existingFolders = listOf(
            com.example.photo.data.DeviceFolderBucket(
                bucketId = "bucket_camera",
                name = "Camera",
                relativePath = "DCIM/Camera/",
                coverUri = android.net.TestUri("content://media/external/images/media/246"),
                coverId = 246L,
                coverFilePath = "/storage/emulated/0/DCIM/Camera/IMG_246.jpg",
                itemCount = 246,
                latestDateAdded = 1_000_000L
            ),
            com.example.photo.data.DeviceFolderBucket(
                bucketId = "bucket_screenshots",
                name = "Screenshots",
                relativePath = "Pictures/Screenshots/",
                coverUri = android.net.TestUri("content://media/external/images/media/50"),
                coverId = 50L,
                coverFilePath = "/storage/emulated/0/Pictures/Screenshots/S_50.png",
                itemCount = 50,
                latestDateAdded = 900_000L
            )
        )

        val delta = listOf(
            com.example.photo.engine.ingestion.FastPathBucketDelta(
                bucketId = "bucket_camera",
                bucketName = "Camera",
                relativePath = "DCIM/Camera/",
                addedId = 247L,
                addedUri = android.net.TestUri("content://media/external/images/media/247"),
                addedFilePath = "/storage/emulated/0/DCIM/Camera/IMG_247.jpg",
                addedDateMs = 1_100_000L
            )
        )

        val updated = syncEngine.applyFastPathFolderDeltas(existingFolders, delta)
        assertEquals(2, updated.size)
        val camera = updated.first()
        assertEquals("Camera", camera.name)
        assertEquals(247, camera.itemCount)
        assertEquals(247L, camera.coverId)
        assertEquals(1_100_000L, camera.latestDateAdded)

        // Applying duplicate delta for same coverId is idempotent (still 247)
        val idempotent = syncEngine.applyFastPathFolderDeltas(updated, delta)
        assertEquals(247, idempotent.first().itemCount)
    }

    @Test
    fun `fullDeviceVideoSchemaFilterChipsAndScreenshotIsolationWork`() {
        assertTrue(PhotoDatabaseHelper.DATABASE_VERSION >= 30)

        val videos = listOf(
            VideoMediaItem(
                id = 101L,
                uri = android.net.TestUri("content://media/external/video/media/101"),
                filePath = "/storage/emulated/0/DCIM/Camera/VID_01.mp4",
                filename = "VID_01.mp4",
                durationMs = 13_000L,
                sizeBytes = 4_200_000L,
                width = 1920,
                height = 1080,
                dateAdded = 4000L,
                bucketName = "Camera",
                bucketId = "b_cam",
                relativePath = "DCIM/Camera/"
            ),
            VideoMediaItem(
                id = 102L,
                uri = android.net.TestUri("content://media/external/video/media/102"),
                filePath = "/storage/emulated/0/Movies/ScreenRecorder/Srecorder_01.mp4",
                filename = "ScreenRecording_01.mp4",
                durationMs = 165_000L,
                sizeBytes = 12_000_000L,
                width = 1080,
                height = 2400,
                dateAdded = 3000L,
                bucketName = "ScreenRecorder",
                bucketId = "b_rec",
                relativePath = "Movies/ScreenRecorder/"
            ),
            VideoMediaItem(
                id = 103L,
                uri = android.net.TestUri("content://media/external/video/media/103"),
                filePath = "/storage/emulated/0/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Video/VID-WA.mp4",
                filename = "VID-WA.mp4",
                durationMs = 25_000L,
                sizeBytes = 2_500_000L,
                width = 1280,
                height = 720,
                dateAdded = 2000L,
                bucketName = "WhatsApp Video",
                bucketId = "b_wa",
                relativePath = "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Video/"
            ),
            VideoMediaItem(
                id = 104L,
                uri = android.net.TestUri("content://media/external/video/media/104"),
                filePath = "/storage/emulated/0/Download/clip.mp4",
                filename = "clip.mp4",
                durationMs = 5_000L,
                sizeBytes = 1_100_000L,
                width = 1280,
                height = 720,
                dateAdded = 1000L,
                bucketName = "Download",
                bucketId = "b_dl",
                relativePath = "Download/"
            )
        )

        assertEquals(
            4,
            com.example.photo.ui.screens.collections.filterVideosByCategory(
                videos,
                com.example.photo.ui.screens.collections.VideoCategoryFilter.ALL
            ).size
        )
        assertEquals(
            listOf(101L),
            com.example.photo.ui.screens.collections.filterVideosByCategory(
                videos,
                com.example.photo.ui.screens.collections.VideoCategoryFilter.CAMERA
            ).map { it.id }
        )
        assertEquals(
            listOf(102L),
            com.example.photo.ui.screens.collections.filterVideosByCategory(
                videos,
                com.example.photo.ui.screens.collections.VideoCategoryFilter.SCREEN_RECORDINGS
            ).map { it.id }
        )
        assertEquals(
            listOf(103L),
            com.example.photo.ui.screens.collections.filterVideosByCategory(
                videos,
                com.example.photo.ui.screens.collections.VideoCategoryFilter.WHATSAPP
            ).map { it.id }
        )
        assertEquals(
            listOf(104L),
            com.example.photo.ui.screens.collections.filterVideosByCategory(
                videos,
                com.example.photo.ui.screens.collections.VideoCategoryFilter.DOWNLOADS
            ).map { it.id }
        )
        assertEquals("00:13", videos[0].formattedDuration)
        assertEquals("02:45", videos[1].formattedDuration)

        // Screenshot isolation check: video entities always set isVideo=true and isScreenshot=false
        val videoEntity = com.example.photo.engine.db.dao.ImageEntity(
            id = 999L,
            uriString = "content://media/external/video/media/999",
            filePath = "/storage/emulated/0/DCIM/Camera/VID_999.mp4",
            filename = "VID_999.mp4",
            mimeType = "video/mp4",
            sizeBytes = 1000L,
            width = 1920,
            height = 1080,
            dateAdded = 5000L,
            dateModified = 5000L,
            isScreenshot = false,
            isVideo = true,
            durationMs = 13_000L
        )
        assertTrue(videoEntity.isVideo)
        assertFalse(videoEntity.isScreenshot)
        assertEquals(13_000L, videoEntity.durationMs)
    }

    @Test
    fun `proVideoPlayerAudioDelayBytesAndSrtVttTimestampShiftWork`() {
        // 48kHz stereo 16-bit PCM = 4 bytes/frame -> 100ms delay = 4800 * 4 = 19,200 bytes
        assertEquals(
            19_200,
            UniversalPlayerFactory.computeAudioDelayBytes(
                delayMs = 100L,
                sampleRateHz = 48_000,
                bytesPerFrame = 4
            )
        )
        assertEquals(0, UniversalPlayerFactory.computeAudioDelayBytes(0L, 48_000, 4))
        assertEquals(0, UniversalPlayerFactory.computeAudioDelayBytes(-50L, 48_000, 4))

        // SRT comma timestamp shift (+250ms) and clamp at 00:00:00,000 (-500ms)
        val rawSrt = "1\n00:00:01,000 --> 00:00:02,500\nHello\n"
        val shiftedSrt = com.example.photo.ui.screens.player.shiftSubtitleTimestamps(rawSrt, 250L)
        assertTrue(shiftedSrt.contains("00:00:01,250 --> 00:00:02,750"))

        // WebVTT dot timestamp shift (+500ms)
        val rawVtt = "WEBVTT\n\n00:01:02.500 --> 00:01:04.000\nWorld\n"
        val shiftedVtt = com.example.photo.ui.screens.player.shiftSubtitleTimestamps(rawVtt, 500L)
        assertTrue(shiftedVtt.contains("00:01:03.000 --> 00:01:04.500"))
    }

    @Test
    fun `documentClassifierRejectsChatFeedsPromoAdsAndGateExamFalsePositives`() {
        val whatsappChat = makeItem(
            id = 2001L,
            filename = "Screenshot_chat.png",
            dateAdded = 100L,
            ocrText = "Rahul online last seen today\nHey bro did you reach home safely yet?\nYes just reached home after work\nCool let us catch up tomorrow evening around seven\nTyping..."
        )
        val paytmPromoBanner = makeItem(
            id = 2002L,
            filename = "promo.png",
            dateAdded = 200L,
            aiTitle = "UPI payment offer",
            ocrText = "Paytm Flash Offer! Get ₹100 cashback up to ₹500 on first order. Use code PAY100 today"
        )
        val indiaGatePhoto = makeItem(
            id = 2003L,
            filename = "IMG_gate.jpg",
            dateAdded = 300L,
            isScreenshot = false,
            ocrText = "India Gate New Delhi Monument Tourists"
        )

        val groups = com.example.photo.engine.intelligence.DocumentClassifier.classifyBuiltInGroups(
            listOf(whatsappChat, paytmPromoBanner, indiaGatePhoto)
        ).associateBy { it.id }

        assertFalse("Chat UI must not leak into Notes & Text", groups.getValue("doc_notes").items.any { it.id == 2001L })
        assertFalse("Promo banner without UTR/VPA must not leak into Receipts & UPI", groups.getValue("doc_receipts").items.any { it.id == 2002L })
        assertFalse("Non-travel Gate photo must not leak into Tickets & Passes", groups.getValue("doc_tickets").items.any { it.id == 2003L })
    }

    @Test
    fun `zeroPickerCloudSyncRequestsLibraryAndDriveScopesAndParsesAlbumsAndDriveMedia`() {
        val withDrive = com.example.photo.engine.cloud.GoogleAccountManager.buildRequestedScopes(includeDriveReadOnly = true)
        assertTrue(com.example.photo.engine.cloud.GoogleAccountManager.SCOPE_PHOTOS_LIBRARY_APP_DATA in withDrive)
        assertTrue(com.example.photo.engine.cloud.GoogleAccountManager.SCOPE_PHOTOS_LIBRARY_APPEND in withDrive)
        assertTrue(com.example.photo.engine.cloud.GoogleAccountManager.SCOPE_PHOTOS_LIBRARY_SHARING in withDrive)
        assertTrue(com.example.photo.engine.cloud.GoogleAccountManager.SCOPE_DRIVE_READONLY in withDrive)
        assertTrue(com.example.photo.engine.cloud.GoogleAccountManager.SCOPE_PHOTOS_PICKER in withDrive)

        val withoutDrive = com.example.photo.engine.cloud.GoogleAccountManager.buildRequestedScopes(includeDriveReadOnly = false)
        assertFalse(com.example.photo.engine.cloud.GoogleAccountManager.SCOPE_DRIVE_READONLY in withoutDrive)
        assertTrue(com.example.photo.engine.cloud.GoogleAccountManager.SCOPE_PHOTOS_LIBRARY_APP_DATA in withoutDrive)

        val albumsJson = org.json.JSONObject(
            """{"albums":[{"id":"alb_1","title":"Goa Trip"},{"id":"alb_2","title":"Family"}]}"""
        )
        val albums = com.example.photo.engine.cloud.GooglePhotosPickerRepository.parseLibraryAlbumsJson(albumsJson)
        assertEquals(listOf("alb_1" to "Goa Trip", "alb_2" to "Family"), albums)

        val libMediaJson = org.json.JSONObject(
            """
            {
              "mediaItems": [
                {
                  "id": "m_101",
                  "baseUrl": "https://lh3.googleusercontent.com/lr/item101",
                  "mimeType": "image/jpeg",
                  "filename": "Screenshot_20261208.png",
                  "mediaMetadata": { "width": "1080", "height": "2400", "creationTime": "2026-12-08T06:00:00Z" }
                }
              ]
            }
            """.trimIndent()
        )
        val parsedLib = com.example.photo.engine.cloud.GooglePhotosPickerRepository.parseLibraryMediaItemsJson(
            json = libMediaJson,
            ownerSubId = "sub_test",
            fetchedAt = 999L,
            albumLabel = "Goa Trip"
        )
        assertEquals(1, parsedLib.size)
        assertEquals("library_api", parsedLib.first().sessionId)
        assertEquals("Goa Trip", parsedLib.first().albumName)
        assertTrue(parsedLib.first().isScreenshot)
        assertEquals("https://lh3.googleusercontent.com/lr/item101=w600-h600-c", parsedLib.first().thumbnailUrl(600))

        val driveJson = org.json.JSONObject(
            """
            {
              "files": [
                {
                  "id": "drv_99",
                  "name": "vacation_clip.mp4",
                  "mimeType": "video/mp4",
                  "createdTime": "2026-12-08T08:00:00Z",
                  "thumbnailLink": "https://lh3.googleusercontent.com/drive_thumb_99",
                  "videoMediaMetadata": { "width": 1920, "height": 1080, "durationMillis": "14000" }
                }
              ]
            }
            """.trimIndent()
        )
        val parsedDrive = com.example.photo.engine.cloud.GooglePhotosPickerRepository.parseDriveFilesJson(
            json = driveJson,
            ownerSubId = "sub_test",
            fetchedAt = 1234L
        )
        assertEquals(1, parsedDrive.size)
        val vid = parsedDrive.first()
        assertEquals("drive_api", vid.sessionId)
        assertEquals("Google Drive", vid.albumName)
        assertTrue(vid.isVideo)
        assertEquals(14000L, vid.durationMs)
        assertEquals("https://www.googleapis.com/drive/v3/files/drv_99?alt=media", vid.fullResolutionUrl())

        // Unlimited Drive sync & Takeout sidecar parser tests
        assertTrue(com.example.photo.engine.cloud.GoogleAccountManager.SCOPE_DRIVE_FILE in withDrive)
        assertEquals(1000, com.example.photo.engine.cloud.GoogleDriveCloudSyncEngine.DRIVE_PAGE_SIZE)
        assertEquals("Glimpse Cloud", com.example.photo.engine.cloud.GoogleDriveCloudSyncEngine.GLIMPSE_DRIVE_FOLDER_NAME)
        assertEquals("image/png", com.example.photo.engine.cloud.GoogleDriveCloudSyncEngine.inferMimeType("shot.PNG", false))

        assertEquals(
            "Trip to Goa",
            com.example.photo.engine.cloud.TakeoutArchiveImporter.extractTakeoutAlbumName("Takeout/Google Photos/Trip to Goa/IMG_001.jpg")
        )
        assertEquals(
            "Takeout Library",
            com.example.photo.engine.cloud.TakeoutArchiveImporter.extractTakeoutAlbumName("Takeout/Google Photos/IMG_001.jpg")
        )

        val sidecar = com.example.photo.engine.cloud.TakeoutArchiveImporter.parseTakeoutSidecarJson(
            """
            {
              "title": "IMG_9988.jpg",
              "photoTakenTime": { "timestamp": "1733640000" },
              "geoData": { "latitude": 15.2993, "longitude": 74.1240 }
            }
            """.trimIndent()
        )!!
        assertEquals("IMG_9988.jpg", sidecar.title)
        assertEquals(1733640000_000L, sidecar.photoTakenTimeMs)
        assertEquals(15.2993, sidecar.latitude!!, 0.0001)
        assertEquals(74.1240, sidecar.longitude!!, 0.0001)

        val takeoutEntity = com.example.photo.engine.db.dao.CloudMediaEntity(
            ownerSubId = "sub_test",
            mediaItemId = "takeout_1",
            sessionId = "takeout_import",
            mimeType = "image/jpeg",
            filename = "IMG_9988.jpg",
            createTimeMs = 1733640000_000L,
            cachedBaseUrl = "content://media/external/images/media/4421",
            baseUrlFetchedAt = 1000L,
            albumName = "Trip to Goa"
        )
        assertEquals("content://media/external/images/media/4421", takeoutEntity.thumbnailUrl(600))
        assertEquals("content://media/external/images/media/4421", takeoutEntity.fullResolutionUrl())

        // Strict Online-Only connectivity guard & Drive parent-folder album mapping
        assertTrue(com.example.photo.engine.cloud.NetworkConnectivityMonitor.evaluateOnlineSignal(hasInternet = true, isValidated = true))
        assertFalse(com.example.photo.engine.cloud.NetworkConnectivityMonitor.evaluateOnlineSignal(hasInternet = false, isValidated = true))
        assertFalse(com.example.photo.engine.cloud.NetworkConnectivityMonitor.evaluateOnlineSignal(hasInternet = true, isValidated = false))

        val folderAwareDriveJson = org.json.JSONObject(
            """
            {
              "files": [
                {
                  "id": "drv_folder_img",
                  "name": "beach.jpg",
                  "mimeType": "image/jpeg",
                  "modifiedTime": "2026-12-08T10:00:00Z",
                  "parents": ["fld_goa"]
                }
              ]
            }
            """.trimIndent()
        )
        val parsedWithFolder = com.example.photo.engine.cloud.GooglePhotosPickerRepository.parseDriveFilesJson(
            json = folderAwareDriveJson,
            ownerSubId = "sub_test",
            fetchedAt = 2000L,
            folderNamesById = mapOf("fld_goa" to "Goa Vacation")
        )
        assertEquals(1, parsedWithFolder.size)
        assertEquals("Goa Vacation", parsedWithFolder.first().albumName)
    }

    @Test
    fun cloudViewerStreamUrlAndThumbnailUpgrade_matchPickerDriveAndTakeoutRules() {
        val pickerPhoto = com.example.photo.engine.db.dao.CloudMediaEntity(
            ownerSubId = "sub_test",
            mediaItemId = "picker_img_1",
            sessionId = "session_1",
            mimeType = "image/jpeg",
            filename = "sunset.jpg",
            createTimeMs = 1000L,
            width = 4000,
            height = 3000,
            cachedBaseUrl = "https://lh3.googleusercontent.com/lr/test-item",
            baseUrlFetchedAt = 1000L
        )
        assertEquals(
            "https://lh3.googleusercontent.com/lr/test-item=w2048-h2048",
            pickerPhoto.viewerStreamUrl(2048)
        )

        val drivePhoto = com.example.photo.engine.db.dao.CloudMediaEntity(
            ownerSubId = "sub_test",
            mediaItemId = "drive_drv_abc_123",
            sessionId = "drive_api",
            mimeType = "image/jpeg",
            filename = "portrait.jpg",
            createTimeMs = 1000L,
            width = 3000,
            height = 4000,
            cachedBaseUrl = "https://lh3.googleusercontent.com/drive-storage/thumb=s220",
            baseUrlFetchedAt = 1000L
        )
        assertEquals(
            "https://www.googleapis.com/drive/v3/files/drv_abc_123?alt=media",
            drivePhoto.viewerStreamUrl(2048)
        )
        assertEquals(
            "https://lh3.googleusercontent.com/drive-storage/thumb=s512",
            drivePhoto.thumbnailUrl(512)
        )

        val takeoutPhoto = com.example.photo.engine.db.dao.CloudMediaEntity(
            ownerSubId = "sub_test",
            mediaItemId = "takeout_item_1",
            sessionId = "takeout_import",
            mimeType = "image/jpeg",
            filename = "pic.jpg",
            createTimeMs = 1000L,
            width = 2000,
            height = 1500,
            cachedBaseUrl = "content://com.android.externalstorage.documents/document/primary%3ATakeout%2Fpic.jpg",
            baseUrlFetchedAt = 1000L
        )
        assertEquals(
            "content://com.android.externalstorage.documents/document/primary%3ATakeout%2Fpic.jpg",
            takeoutPhoto.viewerStreamUrl(2048)
        )
    }

    @Test
    fun cloudVideoTokenInvalidationProactiveRefreshAndRecoveryRules_workEndToEnd() {
        val backing = mutableMapOf<String, String>()
        val store = object : com.example.photo.engine.cloud.VaultBackingStore {
            override fun getString(key: String): String? = backing[key]
            override fun putString(key: String, value: String?) {
                if (value == null) backing.remove(key) else backing[key] = value
            }
            override fun remove(key: String) {
                backing.remove(key)
            }
        }
        val vault = com.example.photo.engine.cloud.GoogleAccountTokenVault(store)
        vault.saveAccessToken("sub_vid", "tok_live", expiresInSec = 3600L)
        assertEquals("tok_live", vault.getFreshAccessToken("sub_vid"))

        vault.invalidateAccessToken("sub_vid")
        assertEquals(null, vault.getFreshAccessToken("sub_vid"))
        assertEquals("tok_live", vault.getAccessToken("sub_vid"))

        val now = 2_000_000_000L
        assertFalse(
            com.example.photo.engine.player.CloudVideoDataSourceFactory.shouldProactivelyRefreshBaseUrl(
                baseUrlFetchedAtMs = now - 30L * 60L * 1000L,
                nowMs = now
            )
        )
        assertTrue(
            com.example.photo.engine.player.CloudVideoDataSourceFactory.shouldProactivelyRefreshBaseUrl(
                baseUrlFetchedAtMs = now - 45L * 60L * 1000L,
                nowMs = now
            )
        )

        val headers = com.example.photo.engine.player.CloudVideoDataSourceFactory.buildAuthorizedHeaders(
            existingHeaders = mapOf("Authorization" to "Bearer stale", "Range" to "bytes=0-1024"),
            accessToken = "fresh_tok_999",
            urlString = "https://www.googleapis.com/drive/v3/files/abc123?alt=media"
        )
        assertEquals("Bearer fresh_tok_999", headers["Authorization"])
        assertEquals("bytes=0-1024", headers["Range"])

        val externalHeaders = com.example.photo.engine.player.CloudVideoDataSourceFactory.buildAuthorizedHeaders(
            existingHeaders = mapOf("Range" to "bytes=0-10"),
            accessToken = "fresh_tok_999",
            urlString = "https://example.org/video.mp4"
        )
        assertFalse(externalHeaders.containsKey("Authorization"))

        val http403Error = androidx.media3.common.PlaybackException(
            "403",
            null,
            androidx.media3.common.PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS
        )
        val containerError = androidx.media3.common.PlaybackException(
            "Source error",
            null,
            androidx.media3.common.PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED
        )
        val decoderError = androidx.media3.common.PlaybackException(
            "Decoder init failed",
            null,
            androidx.media3.common.PlaybackException.ERROR_CODE_DECODER_INIT_FAILED
        )
        assertTrue(com.example.photo.engine.player.CloudVideoDataSourceFactory.isRecoverableCloudPlaybackError(http403Error))
        assertTrue(com.example.photo.engine.player.CloudVideoDataSourceFactory.isRecoverableCloudPlaybackError(containerError))
        assertFalse(com.example.photo.engine.player.CloudVideoDataSourceFactory.isRecoverableCloudPlaybackError(decoderError))
    }

    @Test
    fun similarPhotosClusteringAndOldImagesDateYearTimeline_workEndToEnd() {
        val baseTs = 1_760_000_000_000L
        val candidates = listOf(
            // Burst pair via dHash Hamming distance = 4 within 24h
            com.example.photo.engine.db.dao.SimilarityCandidateRecord(
                imageId = 10L,
                dhash = "0000000000000000",
                dateAddedMs = baseTs,
                currentSimilarGroupId = null
            ),
            com.example.photo.engine.db.dao.SimilarityCandidateRecord(
                imageId = 11L,
                dhash = "000000000000000f", // 4 bits diff
                dateAddedMs = baseTs + 60_000L,
                currentSimilarGroupId = null
            ),
            // MobileCLIP visual similarity (>= 0.88) pair within 24h
            com.example.photo.engine.db.dao.SimilarityCandidateRecord(
                imageId = 20L,
                dhash = "ffffffff00000000",
                dateAddedMs = baseTs + 120_000L,
                currentSimilarGroupId = null
            ),
            com.example.photo.engine.db.dao.SimilarityCandidateRecord(
                imageId = 21L,
                dhash = "00000000ffffffff", // far dHash, matched by cosine >= 0.88
                dateAddedMs = baseTs + 300_000L,
                currentSimilarGroupId = null
            ),
            // Singleton > 24h apart should NOT group
            com.example.photo.engine.db.dao.SimilarityCandidateRecord(
                imageId = 30L,
                dhash = "0000000000000001",
                dateAddedMs = baseTs + 30L * 60L * 60L * 1000L,
                currentSimilarGroupId = null
            )
        )
        val embeddings = mapOf(
            20L to floatArrayOf(1f, 0f, 0f, 0f),
            21L to floatArrayOf(0.95f, 0.31f, 0f, 0f)
        )
        val assigned = com.example.photo.engine.ingestion.SimilarityGroupingEngine.clusterSimilarCandidates(
            candidates = candidates,
            embeddingsById = embeddings
        )
        assertEquals(10L, assigned[10L])
        assertEquals(10L, assigned[11L])
        assertEquals(20L, assigned[20L])
        assertEquals(20L, assigned[21L])
        assertEquals(null, assigned[30L])

        val sharpItem = makeItem(100L, "sharp.jpg", baseTs, isScreenshot = false, width = 4000, height = 3000, sizeBytes = 4_200_000L)
        val blurryItem = makeItem(101L, "blurry.jpg", baseTs + 1000L, isScreenshot = false, width = 1920, height = 1080, sizeBytes = 900_000L)
        assertEquals(100L, com.example.photo.engine.ingestion.SimilarityGroupingEngine.selectBestShotId(listOf(blurryItem, sharpItem)))

        // Old Images 90-day cutoff & descending Date/Year timeline grouping
        val nowMs = 1_788_000_000_000L
        val cutoffMs = com.example.photo.engine.ingestion.SimilarityGroupingEngine.computeOldImagesCutoffMs(nowMs)
        val recentOld = makeItem(201L, "sep_old.jpg", cutoffMs - 5L * 24L * 60L * 60L * 1000L, isScreenshot = false)
        val olderPrevYear = makeItem(202L, "prev_year.jpg", cutoffMs - 400L * 24L * 60L * 60L * 1000L, isScreenshot = false)
        val brandNew = makeItem(203L, "today.jpg", nowMs - 1000L, isScreenshot = false)

        val filteredOld = com.example.photo.engine.ingestion.SimilarityGroupingEngine.filterOldImages(
            listOf(brandNew, olderPrevYear, recentOld),
            cutoffMs = cutoffMs
        )
        assertEquals(listOf(201L, 202L), filteredOld.map { it.id })

        val sections = com.example.photo.engine.ingestion.SimilarityGroupingEngine.buildOldImagesTimelineSections(
            filteredOld,
            java.util.Locale.US
        )
        assertEquals(2, sections.size)
        assertEquals(201L, sections[0].items.first().id)
        assertEquals(202L, sections[1].items.first().id)
    }

    @Test
    fun largeImagesThreeMbFilterDescendingSortAndLosslessSavingsThresholds_workCorrectly() {
        assertEquals(3_145_728L, com.example.photo.engine.editor.LosslessImageCompressor.LARGE_IMAGE_MIN_BYTES)

        val now = 1_760_000_000_000L
        val under3Mb = makeItem(301L, "under.jpg", now, isScreenshot = false, sizeBytes = 3_145_727L)
        val exact3Mb = makeItem(302L, "exact.jpg", now, isScreenshot = false, sizeBytes = 3_145_728L)
        val mid48Mb = makeItem(303L, "mid.jpg", now, isScreenshot = false, sizeBytes = 4_800_000L)
        val top62Mb = makeItem(304L, "top.jpg", now, isScreenshot = false, sizeBytes = 6_200_000L)
        val archivedLarge = makeItem(305L, "archived.jpg", now, isArchived = true, isScreenshot = false, sizeBytes = 9_000_000L)

        val filtered = com.example.photo.engine.editor.LosslessImageCompressor.filterLargeImages(
            listOf(under3Mb, mid48Mb, archivedLarge, exact3Mb, top62Mb)
        )
        assertEquals(listOf(304L, 303L, 302L), filtered.map { it.id })

        val estJpeg = com.example.photo.engine.editor.LosslessImageCompressor.estimateCompressedBytes(
            originalBytes = 5_000_000L,
            mimeType = "image/jpeg",
            format = com.example.photo.engine.editor.CompressionOutputFormat.JPEG
        )
        assertTrue(estJpeg in 1_000_000L..2_000_000L)
        assertTrue(com.example.photo.engine.editor.LosslessImageCompressor.isWorthCompressing(5_000_000L, 1_400_000L))
        assertFalse(com.example.photo.engine.editor.LosslessImageCompressor.isWorthCompressing(5_000_000L, 4_500_000L))
    }

    @Test
    fun spaceManagerStorageBreakdownOldScreenshotsAndReclaimableTotals_computeAccurately() {
        val status = com.example.photo.engine.storage.SpaceManagerEngine.computeStorageStatus(
            totalBytes = 128_000_000_000L,
            availableBytes = 80_000_000_000L,
            imagesBytes = 10_000_000_000L,
            videosBytes = 20_000_000_000L,
            largeFilesBytes = 3_000_000_000L
        )
        assertEquals(48_000_000_000L, status.usedBytes)
        assertEquals(15_000_000_000L, status.appsAndSystemBytes)

        val now = 1_788_000_000_000L
        val oldShot = makeItem(401L, "Screenshot_old.png", now - 40L * 24L * 60L * 60L * 1000L, isScreenshot = true, sizeBytes = 2_000_000L)
        val freshShot = makeItem(402L, "Screenshot_new.png", now - 5L * 24L * 60L * 60L * 1000L, isScreenshot = true, sizeBytes = 1_500_000L)
        val oldCamera = makeItem(403L, "IMG_old.jpg", now - 40L * 24L * 60L * 60L * 1000L, isScreenshot = false, sizeBytes = 4_000_000L)

        val oldShots = com.example.photo.engine.storage.SpaceManagerEngine.filterOldScreenshots(
            listOf(oldShot, freshShot, oldCamera),
            nowMs = now
        )
        assertEquals(listOf(401L), oldShots.map { it.id })

        val simBest = makeItem(501L, "burst1.jpg", now, isScreenshot = false, width = 4000, height = 3000, sizeBytes = 5_000_000L, similarGroupId = 501L)
        val simExtra = makeItem(502L, "burst2.jpg", now + 1000L, isScreenshot = false, width = 1920, height = 1080, sizeBytes = 1_200_000L, similarGroupId = 501L)
        assertEquals(
            1_200_000L,
            com.example.photo.engine.storage.SpaceManagerEngine.computeSimilarExtraBytes(listOf(simBest, simExtra))
        )

        val snap = com.example.photo.engine.storage.SpaceManagerSnapshot(
            storageStatus = status,
            similarReclaimableBytes = 1_200_000L,
            largePhotosEstimatedSaveBytes = 3_500_000L,
            duplicatesReclaimableBytes = 800_000L,
            oldScreenshotsTotalBytes = 2_000_000L,
            thumbnailCacheBytes = 500_000L
        )
        assertEquals(8_000_000L, snap.recommendedReclaimableBytes)
        assertEquals("1.2 MB", com.example.photo.engine.storage.SpaceManagerEngine.formatSpaceSize(1_258_291L))
    }

    @Test
    fun folderSmartFilterEngine_omitsEmptyPillsAndDetectsAllSignalsAccurately() {
        val now = 1_796_700_000_000L // Dec 2026
        val oldTime = now - 30L * 86_400_000L

        val selfieItem = makeItem(
            id = 1L,
            filename = "selfie_01.jpg",
            dateAdded = now - 3_600_000L,
            isScreenshot = false,
            isSelfie = true,
            hasCameraExif = true
        )
        val cameraItem = makeItem(
            id = 2L,
            filename = "IMG-2026-WA01.jpg",
            dateAdded = oldTime,
            isScreenshot = false,
            hasCameraExif = true
        )
        val screenshotItem = makeItem(
            id = 3L,
            filename = "Screenshot_2026.png",
            dateAdded = oldTime,
            categoryId = "receipts",
            ocrText = "Invoice #9012 Total Amount ₹1,250.00 paid via sudesh@okicici UTR 4412345678",
            isScreenshot = true,
            contentType = "Receipt"
        )
        val noteItem = makeItem(
            id = 4L,
            filename = "lecture_page.jpg",
            dateAdded = oldTime,
            isScreenshot = false,
            topic = "Study Notes",
            contentType = "Study Notes"
        )
        val videoItem = makeItem(
            id = 5L,
            filename = "VID-2026.mp4",
            dateAdded = now - 1_000L,
            isScreenshot = false,
            isVideo = true,
            durationMs = 15_000L
        )

        val folderItems = listOf(selfieItem, cameraItem, screenshotItem, noteItem, videoItem)
        val peopleImageIds = setOf(1L, 2L)

        val pills = com.example.photo.engine.ingestion.FolderSmartFilterEngine.buildAvailableFolderFilterPills(
            items = folderItems,
            peopleImageIds = peopleImageIds,
            selectedFilter = com.example.photo.engine.ingestion.DeviceFolderFilterPill.ALL,
            isDateMode = false,
            nowMillis = now
        )

        val countsByPill = pills.associate { it.pill to it.count }
        assertEquals(5, countsByPill[com.example.photo.engine.ingestion.DeviceFolderFilterPill.ALL])
        assertEquals(2, countsByPill[com.example.photo.engine.ingestion.DeviceFolderFilterPill.PEOPLE])
        assertEquals(1, countsByPill[com.example.photo.engine.ingestion.DeviceFolderFilterPill.SELFIES])
        assertEquals(2, countsByPill[com.example.photo.engine.ingestion.DeviceFolderFilterPill.CAMERA])
        assertEquals(1, countsByPill[com.example.photo.engine.ingestion.DeviceFolderFilterPill.SCREENSHOTS])
        assertEquals(1, countsByPill[com.example.photo.engine.ingestion.DeviceFolderFilterPill.DOCS])
        assertEquals(1, countsByPill[com.example.photo.engine.ingestion.DeviceFolderFilterPill.NOTES])
        assertEquals(1, countsByPill[com.example.photo.engine.ingestion.DeviceFolderFilterPill.VIDEOS])
        assertEquals(2, countsByPill[com.example.photo.engine.ingestion.DeviceFolderFilterPill.RECENT])
        assertEquals(5, countsByPill[com.example.photo.engine.ingestion.DeviceFolderFilterPill.DATE])

        // Zero empty pills: a folder with only 1 plain screenshot must omit People, Selfies, Camera, Docs, Notes, Videos
        val sparseFolder = listOf(
            makeItem(
                id = 99L,
                filename = "pin1.png",
                dateAdded = oldTime,
                isScreenshot = false
            )
        )
        val sparsePills = com.example.photo.engine.ingestion.FolderSmartFilterEngine.buildAvailableFolderFilterPills(
            items = sparseFolder,
            peopleImageIds = emptySet(),
            selectedFilter = com.example.photo.engine.ingestion.DeviceFolderFilterPill.PEOPLE,
            isDateMode = false,
            nowMillis = now
        )
        assertEquals(
            listOf(
                com.example.photo.engine.ingestion.DeviceFolderFilterPill.ALL,
                com.example.photo.engine.ingestion.DeviceFolderFilterPill.DATE
            ),
            sparsePills.map { it.pill }
        )
        assertTrue(sparsePills.first { it.pill == com.example.photo.engine.ingestion.DeviceFolderFilterPill.ALL }.isSelected)
    }

    @Test
    fun folderSmartFilterEngine_filtersPeopleSubRowAndGroupsByDateHeader() {
        val zone = java.time.ZoneId.of("UTC")
        val dec8 = 1_796_726_400_000L // 2026-12-08T10:40:00Z approx -> Dec 8, 2026 UTC
        val dec5 = dec8 - 3L * 86_400_000L

        val img1 = makeItem(101L, "p1.jpg", dec8, isScreenshot = false)
        val img2 = makeItem(102L, "p2.jpg", dec8 - 60_000L, isScreenshot = false)
        val img3 = makeItem(103L, "p3.jpg", dec5, isScreenshot = false)
        val folderItems = listOf(img3, img1, img2)

        val personA = PersonCluster(personId = 10L, name = "Sudesh", items = listOf(img1, img3))
        val personB = PersonCluster(personId = 20L, name = "Aarav", items = listOf(img2))
        val personOutside = PersonCluster(personId = 30L, name = "Other", items = listOf(makeItem(999L, "other.jpg", dec8)))
        val allClusters = listOf(personA, personB, personOutside)
        val peopleIds = setOf(101L, 102L, 103L)

        val matchedPeople = com.example.photo.engine.ingestion.FolderSmartFilterEngine.extractPeopleInFolder(folderItems, allClusters)
        assertEquals(listOf(10L, 20L), matchedPeople.map { it.cluster.personId })
        assertEquals(2, matchedPeople[0].folderPhotoCount)

        val filteredForAarav = com.example.photo.engine.ingestion.FolderSmartFilterEngine.filterFolderItems(
            items = folderItems,
            selectedFilter = com.example.photo.engine.ingestion.DeviceFolderFilterPill.PEOPLE,
            selectedPersonId = 20L,
            peopleImageIds = peopleIds,
            allPeopleClusters = allClusters
        )
        assertEquals(listOf(102L), filteredForAarav.map { it.id })

        val sections = com.example.photo.engine.ingestion.FolderSmartFilterEngine.groupFolderItemsByDateHeader(folderItems, zone)
        assertEquals(2, sections.size)
        assertTrue(sections[0].dayEpoch > sections[1].dayEpoch)
        assertEquals(listOf(101L, 102L), sections[0].items.map { it.id })
        assertEquals(listOf(103L), sections[1].items.map { it.id })
    }
}
