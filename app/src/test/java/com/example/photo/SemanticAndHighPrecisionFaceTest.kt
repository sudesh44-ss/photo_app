package com.example.photo

import com.example.photo.data.FaceClusterRepository
import com.example.photo.data.PersonCluster
import com.example.photo.data.mergeFilteredReorderIntoAllClusters
import com.example.photo.data.reorderPersonClustersWithinSection
import com.example.photo.data.sortPersonClustersAlphabetically
import com.example.photo.util.ShakePhysics
import com.example.photo.engine.ai.ClusterGenderVoteState
import com.example.photo.engine.ai.DetectedFaceCandidate
import com.example.photo.engine.ai.FaceAligner
import com.example.photo.engine.ai.FaceGender
import com.example.photo.engine.ai.FaceGenderClassifier
import com.example.photo.engine.ai.FaceMatchInput
import com.example.photo.engine.ai.FacePoseBucket
import com.example.photo.engine.ai.HighPrecisionFaceEngine
import com.example.photo.engine.ai.MultiAnchorPersonTarget
import com.example.photo.engine.ai.OcrBoxMetrics
import com.example.photo.engine.ai.PersonMatchTarget
import com.example.photo.engine.ai.PixelBox
import com.example.photo.engine.ai.PoseAnchor
import com.example.photo.engine.ai.RealHumanFaceValidator
import com.example.photo.engine.ai.SemanticVisionEngine
import com.example.photo.ui.screens.collections.PeopleGenderFilter
import com.example.photo.ui.screens.collections.computePeopleGenderCounts
import com.example.photo.ui.screens.collections.filterPeopleByGender
import com.example.photo.engine.ai.SpmTokenizer
import com.example.photo.engine.db.dao.SemanticEmbeddingDao
import com.example.photo.engine.intelligence.VisualConceptStatus
import com.example.photo.engine.intelligence.VisualConceptValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SemanticAndHighPrecisionFaceTest {

    @Test
    fun `bundled multimodal MobileCLIP and 512D ArcFace assets are genuine TFL3 models and spm loads`() {
        val requiredTflite = listOf(
            "src/main/assets/models/mobileclip_image.tflite",
            "src/main/assets/models/mobileclip_text.tflite",
            "src/main/assets/models/arcface_512.tflite",
            "src/main/assets/models/mobilenet_v3_small.tflite"
        )
        for (path in requiredTflite) {
            val f = File(path)
            assertTrue("Missing model asset: $path", f.exists() && f.length() > 1_000_000L)
            val header = ByteArray(8)
            f.inputStream().use { it.read(header) }
            assertEquals("FlatBuffer TFL3 header expected for $path", "TFL3", String(header, 4, 4))
        }

        val spmFile = File("src/main/assets/models/spm.model")
        assertTrue("spm.model must exist", spmFile.exists() && spmFile.length() > 500_000L)
        SpmTokenizer.init(spmFile.readBytes())
        assertTrue(SpmTokenizer.isInitialized)
        assertTrue(SpmTokenizer.vocabSize >= 32000)

        val tokens = SpmTokenizer.encode("a building construction site with piles of construction sand")
        assertEquals(SpmTokenizer.CONTEXT_LENGTH, tokens.size)
        assertEquals(SpmTokenizer.bosId, tokens[0])
        assertTrue("Must include EOS token", tokens.contains(SpmTokenizer.eosId))
    }

    @Test
    fun `contrastive scene classification separates similar scenes and enforces margin`() {
        val dim = SemanticVisionEngine.EMBEDDING_DIM
        fun basis(idx: Int, w2: Int = -1, w2Val: Float = 0f): FloatArray {
            val v = FloatArray(dim)
            v[idx] = 1f
            if (w2 >= 0) v[w2] = w2Val
            return SemanticVisionEngine.l2Normalize(v)
        }

        val prompts = mapOf(
            "Birthday" to basis(0),
            "Marriage / Wedding" to basis(1),
            "Party / Nightlife" to basis(2),
            "Beach" to basis(3),
            "Construction Site" to basis(4),
            "Pots & Ceramics" to basis(5),
            "Temple" to basis(6),
            "Trekking & Mountains" to basis(7),
            "Robots & Mecha" to basis(8),
            "Pokémon" to basis(9),
            "Anime" to basis(10)
        )

        // Construction site sand photo (score ~0.85, far ahead of Beach)
        val constructionImg = basis(4, 3, 0.25f)
        val constructionRes = SemanticVisionEngine.classifyEmbedding(constructionImg, prompts)!!
        assertEquals("Construction Site", constructionRes.primaryLabel)
        assertTrue(constructionRes.margin >= SemanticVisionEngine.MIN_CLASSIFICATION_MARGIN)

        // Birthday celebration vs Marriage
        val birthdayImg = basis(0, 2, 0.20f)
        val birthdayRes = SemanticVisionEngine.classifyEmbedding(birthdayImg, prompts)!!
        assertEquals("Birthday", birthdayRes.primaryLabel)

        // Ambiguous tie (0.30 vs 0.285 -> margin 0.015 < 0.035) must reject classification
        val ambiguousVec = FloatArray(dim).apply {
            this[9] = 0.30f
            this[10] = 0.285f
            this[11] = 0.91f
        }.let { SemanticVisionEngine.l2Normalize(it) }
        val ambiguousRes = SemanticVisionEngine.classifyEmbedding(ambiguousVec, prompts)!!
        assertNull("Margin < 0.035 must not force an uncertain scene label", ambiguousRes.primaryLabel)
        assertFalse(ambiguousRes.isConfident)
    }

    @Test
    fun `high precision 512D face engine enforces pose-aware thresholds 0_70 same pose, 0_62 cross angle, 8 pose anchors, and mirror augmentation`() {
        assertEquals(8, HighPrecisionFaceEngine.TOP_EXEMPLARS_PER_PERSON)
        assertEquals(2, HighPrecisionFaceEngine.MAX_ANCHORS_PER_POSE_BUCKET)
        assertEquals(0.70f, HighPrecisionFaceEngine.SAME_POSE_COSINE_THRESHOLD, 0.001f)
        assertEquals(0.64f, HighPrecisionFaceEngine.CROSS_ANGLE_COSINE_THRESHOLD, 0.001f)
        assertEquals(0.65f, HighPrecisionFaceEngine.CONSOLIDATION_CROSS_ANGLE_THRESHOLD, 0.001f)
        assertEquals(0.06f, HighPrecisionFaceEngine.SAME_POSE_MARGIN_GAP, 0.001f)
        assertEquals(0.05f, HighPrecisionFaceEngine.CROSS_ANGLE_MARGIN_GAP, 0.001f)
        assertEquals(
            40L,
            com.example.photo.engine.performance.PerformanceManager.computeThermalYieldDelayMs(
                isCharging = false,
                isLightThermalWarm = true
            )
        )
        assertEquals(
            0L,
            com.example.photo.engine.performance.PerformanceManager.computeThermalYieldDelayMs(
                isCharging = true,
                isLightThermalWarm = true
            )
        )

        val dim = HighPrecisionFaceEngine.ARCFACE_EMBEDDING_DIM
        fun axis(idx: Int): FloatArray = FloatArray(dim).also { it[idx] = 1f }

        val personA = MultiAnchorPersonTarget(
            personId = 1L,
            centroidEmbedding = axis(0),
            exemplarEmbeddings = listOf(
                axis(0),
                HighPrecisionFaceEngine.l2Normalize(FloatArray(dim).also { it[0] = 0.99f; it[2] = 0.14f })
            ),
            photoCount = 8,
            avatarScore = 500f,
            poseAnchors = listOf(
                PoseAnchor(axis(0), FacePoseBucket.FRONT),
                PoseAnchor(HighPrecisionFaceEngine.l2Normalize(FloatArray(dim).also { it[0] = 0.99f; it[2] = 0.14f }), FacePoseBucket.FRONT)
            )
        )
        val personB = MultiAnchorPersonTarget(
            personId = 2L,
            centroidEmbedding = axis(1),
            exemplarEmbeddings = listOf(axis(1)),
            photoCount = 4,
            avatarScore = 480f,
            poseAnchors = listOf(PoseAnchor(axis(1), FacePoseBucket.FRONT))
        )

        // 1. Strict same-pose match (FRONT vs FRONT): maxSim ~0.843 >= 0.70, top2Mean ~0.80 >= 0.68 -> unified person 1
        val frontalPhoto = HighPrecisionFaceEngine.l2Normalize(FloatArray(dim).also {
            it[0] = 0.76f
            it[2] = 0.6499f
        })
        val frontalAssign = HighPrecisionFaceEngine.assignFacesHighPrecision(
            faces = listOf(FaceMatchInput(0, frontalPhoto, 140f, poseBucket = FacePoseBucket.FRONT)),
            existingPeople = listOf(personA, personB)
        ).first()
        assertEquals(1L, frontalAssign.matchedPersonId)
        assertFalse(frontalAssign.isTransitiveBridge)
        assertFalse(frontalAssign.isAmbiguousLookalike)

        // 2. Same-pose borderline similarity (FRONT vs FRONT at cos ~0.645 < 0.65/0.70) must NOT blind-merge lookalikes
        val samePoseBorderline = HighPrecisionFaceEngine.l2Normalize(FloatArray(dim).also {
            it[0] = 0.645f
            it[4] = 0.7642f
        })
        val samePoseAssign = HighPrecisionFaceEngine.assignFacesHighPrecision(
            faces = listOf(FaceMatchInput(0, samePoseBorderline, 140f, poseBucket = FacePoseBucket.FRONT)),
            existingPeople = listOf(personA, personB)
        ).first()
        assertNull("FRONT vs FRONT at 0.65 < 0.70 must NOT blind-merge", samePoseAssign.matchedPersonId)
        assertTrue(samePoseAssign.isAmbiguousLookalike)

        // 2B. Cross-angle match (LEFT_ANGLE at yaw -32 vs stored FRONT at cos ~0.65 >= 0.62, margin >= 0.05) -> UNIFIES!
        val leftProfileAssign = HighPrecisionFaceEngine.assignFacesHighPrecision(
            faces = listOf(FaceMatchInput(0, samePoseBorderline, 140f, poseBucket = FacePoseBucket.LEFT_ANGLE, headEulerAngleY = -32f)),
            existingPeople = listOf(personA, personB)
        ).first()
        assertEquals("Side profile of same person at cos 0.65 must unify with frontal cluster", 1L, leftProfileAssign.matchedPersonId)
        assertTrue(leftProfileAssign.isTransitiveBridge)

        // Pose-bucket bank accepts fresh LEFT_ANGLE (even at 0.65), caps at 2 per bucket and 8 total
        assertTrue(
            HighPrecisionFaceEngine.shouldAddPoseBucketAnchor(
                candidateEmbedding = samePoseBorderline,
                candidateBucket = FacePoseBucket.LEFT_ANGLE,
                existingPoseAnchors = personA.poseAnchors
            )
        )
        assertFalse(
            "FRONT bucket already has 2 anchors -> must reject 3rd FRONT anchor",
            HighPrecisionFaceEngine.shouldAddPoseBucketAnchor(
                candidateEmbedding = frontalPhoto,
                candidateBucket = FacePoseBucket.FRONT,
                existingPoseAnchors = personA.poseAnchors
            )
        )
        assertEquals(FacePoseBucket.LEFT_ANGLE, FacePoseBucket.fromAngles(-22f, 0f))
        assertEquals(FacePoseBucket.RIGHT_ANGLE, FacePoseBucket.fromAngles(24f, 0f))
        assertEquals(FacePoseBucket.ALT_LOOK, FacePoseBucket.fromAngles(5f, 20f))
        assertEquals(FacePoseBucket.FRONT, FacePoseBucket.fromAngles(4f, 3f))

        // Horizontal mirror flip + L2 average helper
        val flipped = HighPrecisionFaceEngine.flipHorizontalPixels(intArrayOf(1, 2, 3, 4), 2, 2)
        assertTrue(flipped.contentEquals(intArrayOf(2, 1, 4, 3)))
        val avgVec = HighPrecisionFaceEngine.averageL2Embeddings(floatArrayOf(1f, 0f), floatArrayOf(0f, 1f))
        assertEquals(0.7071f, avgVec[0], 0.001f)
        assertEquals(0.7071f, avgVec[1], 0.001f)

        // 3. Genuinely different person (cos ~0.42 < 0.60) -> separate cluster, not even ambiguous lookalike
        val strangerFace = HighPrecisionFaceEngine.l2Normalize(FloatArray(dim).also {
            it[0] = 0.42f
            it[6] = 0.907f
        })
        val strangerAssign = HighPrecisionFaceEngine.assignFacesHighPrecision(
            faces = listOf(FaceMatchInput(0, strangerFace, 140f)),
            existingPeople = listOf(personA, personB)
        ).first()
        assertNull(strangerAssign.matchedPersonId)
        assertFalse(strangerAssign.isAmbiguousLookalike)

        // 4. Same-pose rival margin guard: close to BOTH personX (0.78) and personY (0.73 -> margin 0.05 < 0.06) -> keep separate!
        val personX = MultiAnchorPersonTarget(10L, HighPrecisionFaceEngine.l2Normalize(FloatArray(dim).also { it[0] = 0.78f; it[7] = 0.6258f }), emptyList(), 2, 100f)
        val personY = MultiAnchorPersonTarget(11L, HighPrecisionFaceEngine.l2Normalize(FloatArray(dim).also { it[0] = 0.73f; it[8] = 0.6834f }), emptyList(), 2, 100f)
        val tieAssign = HighPrecisionFaceEngine.assignFacesHighPrecision(
            faces = listOf(FaceMatchInput(0, axis(0), 150f)),
            existingPeople = listOf(personX, personY)
        ).first()
        assertNull("Margin 0.05 < 0.06 same-pose must NOT blind-merge lookalikes or friends", tieAssign.matchedPersonId)
        assertTrue(tieAssign.isAmbiguousLookalike)
        assertEquals(10L, tieAssign.bestCandidatePersonId)
    }

    @Test
    fun `consolidation merges same-person cross-angle clusters at 0_63+ while blocking co-occurring people`() {
        val dim = HighPrecisionFaceEngine.ARCFACE_EMBEDDING_DIM
        val baseAngle = HighPrecisionFaceEngine.l2Normalize(FloatArray(dim).also { it[0] = 1f })
        val sideAngleLook = HighPrecisionFaceEngine.l2Normalize(FloatArray(dim).also { it[0] = 0.66f; it[2] = 0.725f; it[3] = 0.19f })
        val strictMatchLook = HighPrecisionFaceEngine.l2Normalize(FloatArray(dim).also { it[0] = 0.75f; it[3] = 0.6614f })
        val weakDriftLook = HighPrecisionFaceEngine.l2Normalize(FloatArray(dim).also { it[0] = 0.58f; it[4] = 0.8146f })
        val otherPerson = HighPrecisionFaceEngine.l2Normalize(FloatArray(dim).also { it[10] = 1f })

        val fragNamed = com.example.photo.engine.ai.ClusterMergeInput(
            personId = 1L,
            name = "Sudesh",
            photoCount = 8,
            centroidEmbedding = baseAngle,
            poseAnchors = listOf(PoseAnchor(baseAngle, FacePoseBucket.FRONT)),
            avatarScore = 800f
        )
        val fragSame = com.example.photo.engine.ai.ClusterMergeInput(
            personId = 2L,
            name = null,
            photoCount = 2,
            centroidEmbedding = strictMatchLook,
            poseAnchors = listOf(PoseAnchor(strictMatchLook, FacePoseBucket.FRONT)),
            avatarScore = 500f
        )
        val fragRightProfile = com.example.photo.engine.ai.ClusterMergeInput(
            personId = 6L,
            name = null,
            photoCount = 2,
            centroidEmbedding = sideAngleLook,
            poseAnchors = listOf(PoseAnchor(sideAngleLook, FacePoseBucket.RIGHT_ANGLE)),
            avatarScore = 450f
        )
        val fragWeak = com.example.photo.engine.ai.ClusterMergeInput(
            personId = 5L,
            name = null,
            photoCount = 2,
            centroidEmbedding = weakDriftLook,
            poseAnchors = listOf(PoseAnchor(weakDriftLook, FacePoseBucket.RIGHT_ANGLE)),
            avatarScore = 500f
        )
        val distinctPerson = com.example.photo.engine.ai.ClusterMergeInput(
            personId = 3L,
            name = "Mom",
            photoCount = 6,
            centroidEmbedding = otherPerson,
            avatarScore = 750f
        )

        // Cross-angle RIGHT_ANGLE cluster (0.66 >= 0.63) + strict same-pose cluster (0.75 >= 0.70) both unite into Sudesh (1L)
        val mergesWithAngle = HighPrecisionFaceEngine.planFragmentedClusterMerges(
            listOf(fragNamed, fragSame, fragRightProfile, fragWeak, distinctPerson)
        )
        assertTrue(mergesWithAngle.contains(2L to 1L))
        assertTrue(mergesWithAngle.contains(6L to 1L))
        assertFalse(mergesWithAngle.any { it.first == 5L })

        // Co-occurrence guard: if person 1 and person 6 appeared together in the same photo, NEVER merge!
        val mergesBlockedByCoOccurrence = HighPrecisionFaceEngine.planFragmentedClusterMerges(
            clusters = listOf(fragNamed, fragRightProfile),
            coOccurringPairs = setOf(1L to 6L)
        )
        assertTrue("Co-occurring faces in the same photo must NEVER merge", mergesBlockedByCoOccurrence.isEmpty())

        // Two differently named clusters NEVER auto-merge even above similarity
        val namedOtherSameLook = fragSame.copy(personId = 4L, name = "Twin")
        assertTrue(HighPrecisionFaceEngine.planFragmentedClusterMerges(listOf(fragNamed, namedOtherSameLook)).isEmpty())
    }

    @Test
    fun `canonical 5-point ArcFace correspondence and semantic smart folders round-trip cleanly`() {
        // ML Kit anatomical leftEye is viewer right (x = 240), rightEye is viewer left (x = 160)
        val candidate = DetectedFaceCandidate(
            box = PixelBox(100f, 50f, 300f, 290f),
            leftEyeX = 240f, leftEyeY = 120f,
            rightEyeX = 160f, rightEyeY = 120f,
            noseX = 200f, noseY = 170f,
            mouthLeftX = 230f, mouthLeftY = 220f,
            mouthRightX = 170f, mouthRightY = 220f
        )
        val corr = HighPrecisionFaceEngine.canonicalize5PointCorrespondences(candidate)
        assertNotNull(corr)
        val (src, dst) = corr!!
        // Viewer-left eye (160) must map to ref viewer-left (38.2946), not 73.5318
        assertEquals(160f, src[0].first, 0.01f)
        assertEquals(240f, src[1].first, 0.01f)
        val matrix = HighPrecisionFaceEngine.solveSimilarityMatrix(src, dst)
        assertNotNull(matrix)

        // Smart Folder validation & zero-OCR vector matching
        val sandCheck = VisualConceptValidator.validate("Construction Sand")
        assertEquals(VisualConceptStatus.VALID_VISUAL, sandCheck.status)
        assertTrue(sandCheck.isAutoDetectSupported)

        val pokemonCheck = VisualConceptValidator.validate("Pokemon")
        assertEquals(VisualConceptStatus.VALID_VISUAL, pokemonCheck.status)

        val embBytes = SemanticEmbeddingDao.floatArrayToBytes(floatArrayOf(0.6f, 0.8f))
        val decoded = SemanticEmbeddingDao.bytesToFloatArray(embBytes)
        assertEquals(2, decoded.size)
        assertEquals(0.6f, decoded[0], 0.0001f)

        val stored = mapOf(
            101L to floatArrayOf(0.8f, 0.6f),
            102L to floatArrayOf(-0.9f, 0.1f)
        )
        val matched = VisualConceptValidator.findSemanticMatchingIds(floatArrayOf(0.85f, 0.526f), stored)
        assertTrue(101L in matched)
        assertFalse(102L in matched)
    }

    @Test
    fun `empty face cluster auto recovery, schema version bumps, and progress formatting work cleanly`() {
        assertTrue(
            com.example.photo.engine.ai.FaceScanRecoveryHelper.shouldTriggerEmptyClusterRecovery(
                visiblePeopleCount = 0,
                activePhotoCount = 42
            )
        )
        assertFalse(
            com.example.photo.engine.ai.FaceScanRecoveryHelper.shouldTriggerEmptyClusterRecovery(
                visiblePeopleCount = 3,
                activePhotoCount = 42
            )
        )
        assertFalse(
            com.example.photo.engine.ai.FaceScanRecoveryHelper.shouldTriggerEmptyClusterRecovery(
                visiblePeopleCount = 0,
                activePhotoCount = 0
            )
        )

        assertEquals(
            "",
            com.example.photo.engine.ai.FaceScanRecoveryHelper.formatProgressLabel(
                com.example.photo.engine.ai.FaceScanProgressState(isScanning = false)
            )
        )
        assertEquals(
            "Scanning library for faces...",
            com.example.photo.engine.ai.FaceScanRecoveryHelper.formatProgressLabel(
                com.example.photo.engine.ai.FaceScanProgressState(isScanning = true, scannedCount = 0, totalCount = 0)
            )
        )
        assertEquals(
            "Scanning faces • 18 / 120 • 5 people",
            com.example.photo.engine.ai.FaceScanRecoveryHelper.formatProgressLabel(
                com.example.photo.engine.ai.FaceScanProgressState(
                    isScanning = true,
                    scannedCount = 18,
                    totalCount = 120,
                    peopleFound = 5
                )
            )
        )

        assertEquals(
            "Re-indexing real human faces... 24 / 120",
            com.example.photo.engine.ai.FaceScanRecoveryHelper.formatProgressLabel(
                com.example.photo.engine.ai.FaceScanProgressState(
                    isScanning = true,
                    scannedCount = 24,
                    totalCount = 120,
                    peopleFound = 3,
                    isReindexingMode = true
                )
            )
        )

        // Ensure migration & scan version bumps force stale empty/legacy face caches to re-index without FK blocks
        assertTrue(com.example.photo.engine.db.dao.PersonDao.CURRENT_FACE_SCAN_VERSION >= 9)
        assertTrue(com.example.photo.engine.db.PhotoDatabaseHelper.DATABASE_VERSION >= 32)
    }

    @Test
    fun `four layer real human face validator rejects small boxes, ocr words, anime flat shading, pokemon neon, illustration clip, and normalizes dark lighting via clahe`() {
        val validHumanBox = PixelBox(100f, 50f, 220f, 190f) // width=120, height=140 -> 0.857
        assertTrue(HighPrecisionFaceEngine.hasValidFaceAspectRatio(validHumanBox))
        assertFalse(HighPrecisionFaceEngine.hasValidFaceAspectRatio(PixelBox(0f, 0f, 220f, 90f))) // 2.44 > 1.35
        assertFalse(HighPrecisionFaceEngine.hasValidFaceAspectRatio(PixelBox(0f, 0f, 40f, 120f))) // 0.33 < 0.68

        val textBannerBox = PixelBox(110f, 90f, 210f, 160f) // 100x70 inside 120x140 (overlap = 0.416 > 0.15)
        val overlap = HighPrecisionFaceEngine.computeOcrBlockOverlapRatio(
            faceBox = validHumanBox,
            textBoxes = listOf(textBannerBox)
        )
        assertTrue("Expected overlap > 0.15, got $overlap", overlap > 0.40f)

        val realFace = DetectedFaceCandidate(
            box = validHumanBox,
            leftEyeX = 138f,
            leftEyeY = 100f,
            rightEyeX = 182f,
            rightEyeY = 100f,
            noseX = 160f,
            noseY = 128f,
            mouthLeftX = 142f,
            mouthLeftY = 156f,
            mouthRightX = 178f,
            mouthRightY = 156f
        )
        assertTrue(
            RealHumanFaceValidator.validateGeometryPoseAndOcr(
                candidate = realFace,
                ocrMetrics = OcrBoxMetrics(overlapAreaRatio = 0.05f, overlappingWordCount = 1)
            )
        )
        assertFalse(
            "Bounding box smaller than 64x64 must be rejected",
            RealHumanFaceValidator.validateGeometryPoseAndOcr(
                candidate = realFace.copy(box = PixelBox(10f, 10f, 70f, 70f))
            )
        )
        assertFalse(
            "Face box with >= 2 OCR words must be rejected",
            RealHumanFaceValidator.validateGeometryPoseAndOcr(
                candidate = realFace,
                ocrMetrics = OcrBoxMetrics(overlapAreaRatio = 0.08f, overlappingWordCount = 2)
            )
        )
        assertFalse(
            "Screenshot with >15% OCR coverage over box must be rejected",
            RealHumanFaceValidator.validateGeometryPoseAndOcr(
                candidate = realFace,
                ocrMetrics = OcrBoxMetrics(overlapAreaRatio = overlap, overlappingWordCount = 0)
            )
        )
        assertFalse(
            "Candidate missing any of 5 required landmarks must be rejected",
            RealHumanFaceValidator.validateGeometryPoseAndOcr(
                candidate = realFace.copy(noseX = null, noseY = null)
            )
        )

        // Gate 3A: Flat-shaded anime/cartoon bitmap rejection
        val w = 32
        val h = 32
        val flatCartoonPixels = IntArray(w * h) { (0xFF shl 24) or (245 shl 16) or (210 shl 8) or 175 }
        val cartoonMetrics = RealHumanFaceValidator.analyzeCropVisualRealism(flatCartoonPixels, w, h)
        assertFalse("Flat-shaded anime crop must be rejected", cartoonMetrics.isRealHuman)
        assertEquals("flat_shading_cartoon", cartoonMetrics.rejectionReason)

        // Gate 3A: High-frequency neon Pokemon sprite (e.g. bright yellow & cyan alternating stripes so flatRatio < 0.58)
        val neonPokemonPixels = IntArray(w * h) { idx ->
            if ((idx + idx / w) % 2 == 0) {
                (0xFF shl 24) or (255 shl 16) or (235 shl 8) or 0 // neon Pikachu yellow
            } else {
                (0xFF shl 24) or (0 shl 16) or (215 shl 8) or 255 // neon cyan
            }
        }
        val neonMetrics = RealHumanFaceValidator.analyzeCropVisualRealism(neonPokemonPixels, w, h)
        assertFalse("Neon saturated Pokemon/anime crop must be rejected", neonMetrics.isRealHuman)
        assertEquals("neon_saturation_anime", neonMetrics.rejectionReason)

        // Gate 3B: MobileCLIP zero-shot illustration > human check
        assertFalse(
            RealHumanFaceValidator.isSemanticRealHuman(
                imageEmbedding = floatArrayOf(0f, 1f),
                humanPromptEmbedding = floatArrayOf(1f, 0f),
                illustrationPromptEmbedding = floatArrayOf(0f, 1f)
            )
        )
        assertTrue(
            RealHumanFaceValidator.isSemanticRealHuman(
                imageEmbedding = floatArrayOf(1f, 0f),
                humanPromptEmbedding = floatArrayOf(1f, 0f),
                illustrationPromptEmbedding = floatArrayOf(0f, 1f)
            )
        )

        // Gate 4: CLAHE boosts low-light shadow detail cleanly
        val darkShadowPixels = IntArray(w * h) { idx ->
            val v = if (idx % 3 == 0) 28 else 14
            (0xFF shl 24) or (v shl 16) or ((v - 2).coerceAtLeast(8) shl 8) or (v - 4).coerceAtLeast(6)
        }
        val claheOut = RealHumanFaceValidator.applyClaheLuminancePixels(darkShadowPixels, w, h)
        val avgBefore = darkShadowPixels.map { (it shr 16) and 0xFF }.average()
        val avgAfter = claheOut.map { (it shr 16) and 0xFF }.average()
        assertTrue("CLAHE should enhance dark shadow contrast/luminance ($avgBefore -> $avgAfter)", avgAfter > avgBefore)
    }

    @Test
    fun `male vs female classifier, cluster majority vote, hard cross-gender lock, and people filter pills work cleanly`() {
        val cand = DetectedFaceCandidate(
            box = PixelBox(100f, 50f, 220f, 190f),
            leftEyeX = 138f,
            leftEyeY = 100f,
            rightEyeX = 182f,
            rightEyeY = 100f,
            noseX = 160f,
            noseY = 128f,
            mouthLeftX = 142f,
            mouthLeftY = 156f,
            mouthRightX = 178f,
            mouthRightY = 156f
        )

        val maleProto = listOf(floatArrayOf(1f, 0f, 0f))
        val femaleProto = listOf(floatArrayOf(0f, 1f, 0f))

        val maleRes = FaceGenderClassifier.classifyFromEmbeddingsAndCues(
            clipEmbedding = floatArrayOf(0.85f, 0.20f, 0.487f),
            malePrototypes = maleProto,
            femalePrototypes = femaleProto,
            candidate = cand
        )
        assertEquals(FaceGender.MALE, maleRes.gender)
        assertTrue(maleRes.maleConfidence - maleRes.femaleConfidence >= FaceGenderClassifier.GENDER_MARGIN_THRESHOLD)

        val femaleRes = FaceGenderClassifier.classifyFromEmbeddingsAndCues(
            clipEmbedding = floatArrayOf(0.20f, 0.85f, 0.487f),
            malePrototypes = maleProto,
            femalePrototypes = femaleProto,
            candidate = cand
        )
        assertEquals(FaceGender.FEMALE, femaleRes.gender)

        val lowMarginRes = FaceGenderClassifier.classifyFromEmbeddingsAndCues(
            clipEmbedding = floatArrayOf(0.60f, 0.59f, 0.54f),
            malePrototypes = maleProto,
            femalePrototypes = femaleProto,
            candidate = cand
        )
        assertEquals(FaceGender.UNKNOWN, lowMarginRes.gender)

        // Majority vote & manual override lock
        var voteState = ClusterGenderVoteState(FaceGender.UNKNOWN, 0, 0, isManualOverride = false)
        voteState = FaceGenderClassifier.resolveClusterMajorityVote(voteState, FaceGender.MALE)
        voteState = FaceGenderClassifier.resolveClusterMajorityVote(voteState, FaceGender.MALE)
        voteState = FaceGenderClassifier.resolveClusterMajorityVote(voteState, FaceGender.FEMALE)
        assertEquals(FaceGender.MALE, voteState.gender)
        assertEquals(2, voteState.maleVotes)
        assertEquals(1, voteState.femaleVotes)

        val lockedManual = ClusterGenderVoteState(FaceGender.FEMALE, 5, 1, isManualOverride = true)
        val afterMaleVote = FaceGenderClassifier.resolveClusterMajorityVote(lockedManual, FaceGender.MALE)
        assertEquals("Manual gender override must stay locked", FaceGender.FEMALE, afterMaleVote.gender)

        // Hard cross-gender lock even with identical 1.0f embeddings across both 512D and legacy matchers
        val dim = HighPrecisionFaceEngine.ARCFACE_EMBEDDING_DIM
        val identicalVec = FloatArray(dim).also { it[0] = 1f }
        val femaleCluster = MultiAnchorPersonTarget(
            personId = 100L,
            centroidEmbedding = identicalVec,
            exemplarEmbeddings = listOf(identicalVec),
            photoCount = 5,
            avatarScore = 500f,
            gender = FaceGender.FEMALE
        )
        val blockedHpMatch = HighPrecisionFaceEngine.assignFacesHighPrecision(
            faces = listOf(FaceMatchInput(0, identicalVec, 140f, gender = FaceGender.MALE)),
            existingPeople = listOf(femaleCluster)
        ).first()
        assertNull("MALE face must NEVER match FEMALE cluster even at 1.0 similarity", blockedHpMatch.matchedPersonId)

        val unknownFaceMatch = HighPrecisionFaceEngine.assignFacesHighPrecision(
            faces = listOf(FaceMatchInput(0, identicalVec, 140f, gender = FaceGender.UNKNOWN)),
            existingPeople = listOf(femaleCluster)
        ).first()
        assertEquals(100L, unknownFaceMatch.matchedPersonId)

        val blockedLegacy = FaceAligner.assignFacesGreedyOneToOne(
            faces = listOf(FaceMatchInput(0, floatArrayOf(1f, 0f), 140f, gender = FaceGender.MALE)),
            existingPeople = listOf(PersonMatchTarget(200L, floatArrayOf(1f, 0f), 3, 200f, gender = FaceGender.FEMALE)),
            similarityFn = HighPrecisionFaceEngine::cosineSimilarity
        ).first()
        assertNull(blockedLegacy.matchedPersonId)

        val blockedConsolidation = HighPrecisionFaceEngine.planFragmentedClusterMerges(
            listOf(
                com.example.photo.engine.ai.ClusterMergeInput(1L, null, 5, identicalVec, listOf(identicalVec), 500f, FaceGender.MALE),
                com.example.photo.engine.ai.ClusterMergeInput(2L, null, 3, identicalVec, listOf(identicalVec), 400f, FaceGender.FEMALE)
            )
        )
        assertTrue("Consolidation must NEVER merge MALE and FEMALE clusters", blockedConsolidation.isEmpty())

        // Filter pills count & filtering helper
        val clusters = listOf(
            PersonCluster(1L, "Sudesh", gender = FaceGender.MALE),
            PersonCluster(2L, "Friend M", gender = FaceGender.MALE),
            PersonCluster(3L, "Priya", gender = FaceGender.FEMALE),
            PersonCluster(4L, null, gender = FaceGender.UNKNOWN)
        )
        val counts = computePeopleGenderCounts(clusters)
        assertEquals(4, counts.all)
        assertEquals(2, counts.male)
        assertEquals(1, counts.female)
        assertEquals(listOf(1L, 2L), filterPeopleByGender(clusters, PeopleGenderFilter.MALE).map { it.personId })
        assertEquals(listOf(3L), filterPeopleByGender(clusters, PeopleGenderFilter.FEMALE).map { it.personId })
        assertEquals(listOf(1L, 2L, 3L, 4L), filterPeopleByGender(clusters, PeopleGenderFilter.ALL).map { it.personId })

        // Drag-to-reorder persistence helpers: named stays above unnamed, filtered subset merges cleanly, optimistic order applies immediately
        val p1 = PersonCluster(1L, "Aarav", photoCount = 10, gender = FaceGender.MALE)
        val p2 = PersonCluster(2L, "Priya", photoCount = 9, gender = FaceGender.FEMALE)
        val p3 = PersonCluster(3L, "Rahul", photoCount = 8, gender = FaceGender.MALE)
        val p4 = PersonCluster(4L, null, photoCount = 7)
        val p5 = PersonCluster(5L, null, photoCount = 6)

        val repo = FaceClusterRepository()
        repo.updateClusters(listOf(p1, p2, p3, p4, p5))
        // Swap Rahul before Aarav inside Male filter, then merge into full cluster order
        val reorderedMaleOnly = reorderPersonClustersWithinSection(listOf(p1, p3), fromIndex = 1, toIndex = 0)
        assertEquals(listOf(3L, 1L), reorderedMaleOnly.map { it.personId })
        val mergedFullIds = mergeFilteredReorderIntoAllClusters(repo.clusters.value, reorderedMaleOnly)
        assertEquals(listOf(3L, 2L, 1L, 4L, 5L), mergedFullIds)
        repo.applyCustomSortOrder(mergedFullIds)
        assertEquals(listOf(3L, 2L, 1L, 4L, 5L), repo.clusters.value.map { it.personId })

        // Unnamed drag within unnamed section keeps named section locked above
        val unnamedReordered = reorderPersonClustersWithinSection(repo.clusters.value, fromIndex = 4, toIndex = 3)
        assertEquals(listOf(3L, 2L, 1L, 5L, 4L), unnamedReordered.map { it.personId })

        assertTrue(com.example.photo.engine.db.dao.PersonDao.CURRENT_FACE_SCAN_VERSION >= 11)
        assertTrue(com.example.photo.engine.db.PhotoDatabaseHelper.DATABASE_VERSION >= 35)
    }

    @Test
    fun `shake physics debounce and alphabetical A to Z people arrangement work cleanly`() {
        // Stationary gravity ~ 1.0G must NOT trigger shake
        val restG = ShakePhysics.computeNormalizedGForce(0f, 9.81f, 0f, gravityEarth = 9.81f)
        assertEquals(1.0f, restG, 0.02f)
        assertFalse(ShakePhysics.shouldTriggerShake(restG, nowMs = 5000L, lastTriggerMs = 0L))

        // Brisk shake >= 2.35G triggers once and respects 1200ms cooldown debounce
        val shakeG = ShakePhysics.computeNormalizedGForce(21.0f, 12.0f, 6.0f, gravityEarth = 9.81f)
        assertTrue("Expected shake G-force >= 2.35f, got $shakeG", shakeG >= ShakePhysics.SHAKE_G_FORCE_THRESHOLD)
        assertTrue(ShakePhysics.shouldTriggerShake(shakeG, nowMs = 5000L, lastTriggerMs = 0L))
        assertFalse("Cooldown within 1200ms must block duplicate triggers", ShakePhysics.shouldTriggerShake(shakeG, nowMs = 5800L, lastTriggerMs = 5000L))
        assertTrue(ShakePhysics.shouldTriggerShake(shakeG, nowMs = 6200L, lastTriggerMs = 5000L))

        // Alphabetical A -> Z sort: named clusters case-insensitively sorted, followed by unnamed by photoCount DESC
        val zara = PersonCluster(1L, "Zara", photoCount = 20, customSortOrder = 0)
        val aarav = PersonCluster(2L, "aarav", photoCount = 2, customSortOrder = 1)
        val priya = PersonCluster(3L, "Priya", photoCount = 8, customSortOrder = 2)
        val unnamedHigh = PersonCluster(4L, null, photoCount = 50, customSortOrder = 3)
        val unnamedLow = PersonCluster(5L, "", photoCount = 3, customSortOrder = 4)

        val alphaSorted = sortPersonClustersAlphabetically(listOf(zara, unnamedLow, aarav, unnamedHigh, priya))
        assertEquals(listOf(2L, 3L, 1L, 4L, 5L), alphaSorted.map { it.personId })
        assertEquals(listOf(0, 1, 2, 3, 4), alphaSorted.map { it.customSortOrder })

        val repo = FaceClusterRepository()
        repo.updateClusters(listOf(zara, aarav, priya, unnamedLow, unnamedHigh))
        repo.applyCustomSortOrder(alphaSorted.map { it.personId })
        assertEquals(listOf(2L, 3L, 1L, 4L, 5L), repo.clusters.value.map { it.personId })
    }

    @Test
    fun `3-day new face green dot badge persists across renames and expires cleanly after 72 hours`() {
        val now = 1_796_800_000_000L
        val threeDaysMs = 3L * 24L * 60L * 60L * 1000L

        val unnamedNew = PersonCluster(
            personId = 10L,
            name = null,
            photoCount = 3,
            createdAt = now - 3_600_000L // 1 hour old
        )
        assertTrue(unnamedNew.isWithinThreeDays(now))

        // Renaming must NOT hide or clear the 3-day badge window
        val namedStillWithinWindow = unnamedNew.copy(name = "Rohit")
        assertTrue(namedStillWithinWindow.isWithinThreeDays(now))

        val barelyWithin = PersonCluster(
            personId = 11L,
            name = "Aditi",
            photoCount = 5,
            createdAt = now - (threeDaysMs - 1_000L)
        )
        assertTrue(barelyWithin.isWithinThreeDays(now))

        val expiredExactly72h = PersonCluster(
            personId = 12L,
            name = "Vikram",
            photoCount = 8,
            createdAt = now - threeDaysMs
        )
        assertFalse(expiredExactly72h.isWithinThreeDays(now))

        val expiredOld = PersonCluster(
            personId = 13L,
            name = null,
            photoCount = 2,
            createdAt = now - (threeDaysMs + 86_400_000L)
        )
        assertFalse(expiredOld.isWithinThreeDays(now))

        val missingCreatedAt = PersonCluster(personId = 14L, name = null, photoCount = 1, createdAt = 0L)
        assertFalse(missingCreatedAt.isWithinThreeDays(now))

        assertTrue(com.example.photo.engine.db.PhotoDatabaseHelper.DATABASE_VERSION >= 37)
    }

    @Test
    fun `RealHumanFaceValidator rejects stone statues and pencil sketches while passing real human skin texture`() {
        val w = 32
        val h = 32

        // Stone statue / pencil sketch: varied grayscale texture (low flatRatio) with zero natural skin chroma
        val statueOrSketchPixels = IntArray(w * h) { idx ->
            val v = 90 + ((idx * 17 + (idx / w) * 13) % 85)
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        val statueMetrics = RealHumanFaceValidator.analyzeCropVisualRealism(statueOrSketchPixels, w, h)
        assertFalse("Monochrome statue/sketch must be rejected", statueMetrics.isRealHuman)
        assertEquals("monochrome_statue_or_sketch", statueMetrics.rejectionReason)

        // Real human face crop: varied warm natural skin texture inside central oval (flatRatio < 0.58, skinRatio >= 0.22)
        val realHumanPixels = IntArray(w * h) { idx ->
            val baseR = 192 + ((idx * 11 + (idx / w) * 7) % 36)
            val baseG = 142 + ((idx * 11 + (idx / w) * 7) % 30)
            val baseB = 114 + ((idx * 11 + (idx / w) * 7) % 24)
            (0xFF shl 24) or (baseR shl 16) or (baseG shl 8) or baseB
        }
        val humanMetrics = RealHumanFaceValidator.analyzeCropVisualRealism(realHumanPixels, w, h)
        assertTrue("Real human skin texture must pass Gate 3A (reason=${humanMetrics.rejectionReason})", humanMetrics.isRealHuman)
        assertTrue("Skin ratio ${humanMetrics.skinToneRatio} expected >= 0.22", humanMetrics.skinToneRatio >= 0.22f)
    }

    @Test
    fun `case-insensitive trimmed duplicate person name lookup catches collisions across local and cloud clusters`() {
        val rohit = PersonCluster(personId = 1L, name = "Rohit", photoCount = 42)
        val aarav = PersonCluster(personId = 2L, name = "Aarav", photoCount = 15)
        val unnamed = PersonCluster(personId = 3L, name = null, photoCount = 6)
        val all = listOf(rohit, aarav, unnamed)

        // Naming unnamed cluster " rohit " must detect existing "Rohit"
        val collision = com.example.photo.data.findDuplicateNamedCluster(
            clusters = all,
            candidateName = "  rohit ",
            excludePersonId = 3L
        )
        assertEquals(1L, collision?.personId)

        // Re-saving same cluster's own name must NOT self-collide
        val selfEdit = com.example.photo.data.findDuplicateNamedCluster(
            clusters = all,
            candidateName = "ROHIT",
            excludePersonId = 1L
        )
        assertNull(selfEdit)

        // Distinct name allowed
        val distinct = com.example.photo.data.findDuplicateNamedCluster(
            clusters = all,
            candidateName = "Rohit Sharma",
            excludePersonId = 3L
        )
        assertNull(distinct)

        // Cloud clusters follow identical case-insensitive trimmed uniqueness
        val cloudRohit = com.example.photo.engine.db.dao.CloudPersonCluster(
            personId = 101L,
            ownerSubId = "sub_1",
            name = "Rohit",
            avatarPath = "",
            photoCount = 12,
            isHidden = false,
            items = emptyList()
        )
        val cloudSource = cloudRohit.copy(personId = 102L, name = null, photoCount = 4)
        val cloudCollision = com.example.photo.engine.db.dao.findDuplicateNamedCloudCluster(
            clusters = listOf(cloudRohit, cloudSource),
            candidateName = "rohit",
            excludePersonId = 102L
        )
        assertEquals(101L, cloudCollision?.personId)
    }

    @Test
    fun `face cluster upgrade preserver restores names custom sort memory prefs gender and createdAt cleanly`() {
        val dim = HighPrecisionFaceEngine.ARCFACE_EMBEDDING_DIM
        val embSudesh = HighPrecisionFaceEngine.l2Normalize(FloatArray(dim).also { it[0] = 1f })
        val embPriya = HighPrecisionFaceEngine.l2Normalize(FloatArray(dim).also { it[5] = 1f })

        val csv = com.example.photo.engine.ai.FaceClusterUpgradePreserver.encodeImageIdsCsv(listOf(42L, 10L, 42L, 7L))
        assertEquals("7,10,42", csv)
        assertEquals(
            setOf(7L, 10L, 42L),
            com.example.photo.engine.ai.FaceClusterUpgradePreserver.decodeImageIdsCsv(csv)
        )

        val snapSudesh = com.example.photo.engine.ai.PreservedPersonMetadata(
            snapshotId = 1L,
            name = "Sudesh",
            customSortOrder = 0,
            isHidden = false,
            customFeatureMediaUri = "content://media/external/images/media/10",
            hideFromMemories = false,
            memoryPreference = com.example.photo.engine.db.dao.MemoryPreference.SHOW_MORE,
            gender = FaceGender.MALE,
            isGenderManualOverride = true,
            createdAt = 1_700_000_000_000L,
            embedding = embSudesh,
            linkedImageIds = setOf(10L, 20L, 30L)
        )
        val snapPriya = com.example.photo.engine.ai.PreservedPersonMetadata(
            snapshotId = 2L,
            name = "Priya",
            customSortOrder = 1,
            isHidden = true,
            hideFromMemories = true,
            memoryPreference = com.example.photo.engine.db.dao.MemoryPreference.BLOCKED,
            gender = FaceGender.FEMALE,
            isGenderManualOverride = false,
            createdAt = 1_700_500_000_000L,
            embedding = embPriya,
            linkedImageIds = setOf(50L, 51L)
        )

        // 1. Direct shared imageId overlap match even when embedding differs in upgraded model space
        val candReindexedSudesh = com.example.photo.engine.ai.ClusterMatchCandidate(
            personId = 1001L,
            linkedImageIds = setOf(20L, 99L),
            embedding = FloatArray(128).also { it[0] = 1f },
            gender = FaceGender.MALE
        )
        val matchSudesh = com.example.photo.engine.ai.FaceClusterUpgradePreserver.findBestMatchingSnapshot(
            candidate = candReindexedSudesh,
            snapshots = listOf(snapSudesh, snapPriya)
        )
        assertEquals(1L, matchSudesh?.snapshotId)
        assertEquals("Sudesh", matchSudesh?.name)
        assertEquals(0, matchSudesh?.customSortOrder)
        assertEquals(1_700_000_000_000L, matchSudesh?.createdAt)

        // 2. High-confidence embedding similarity >= 0.72f matches even if image IDs changed
        val candMovedPriya = com.example.photo.engine.ai.ClusterMatchCandidate(
            personId = 1002L,
            linkedImageIds = setOf(999L),
            embedding = HighPrecisionFaceEngine.l2Normalize(FloatArray(dim).also { it[5] = 0.85f; it[6] = 0.526f }),
            gender = FaceGender.FEMALE
        )
        val matchPriya = com.example.photo.engine.ai.FaceClusterUpgradePreserver.findBestMatchingSnapshot(
            candidate = candMovedPriya,
            snapshots = listOf(snapSudesh, snapPriya)
        )
        assertEquals(2L, matchPriya?.snapshotId)

        // 3. Conflicting auto-gender with 0 shared images must NOT steal snapshot via embedding alone
        val candWrongGender = candMovedPriya.copy(personId = 1003L, gender = FaceGender.MALE)
        assertNull(
            com.example.photo.engine.ai.FaceClusterUpgradePreserver.findBestMatchingSnapshot(
                candidate = candWrongGender,
                snapshots = listOf(snapPriya)
            )
        )

        // 4. Batch 1-to-1 reconciliation prevents two clusters from stealing the same snapshot
        val duplicateSudeshCandidate = candReindexedSudesh.copy(personId = 1004L, linkedImageIds = setOf(10L, 20L, 30L))
        val batchAssignments = com.example.photo.engine.ai.FaceClusterUpgradePreserver.reconcileBatch(
            candidates = listOf(candReindexedSudesh, duplicateSudeshCandidate, candMovedPriya),
            snapshots = listOf(snapSudesh, snapPriya)
        )
        assertEquals(2, batchAssignments.size)
        // Candidate with 3/3 image overlap (1004L) wins snapSudesh over 1/3 overlap (1001L)
        assertEquals(1L, batchAssignments[1004L]?.snapshotId)
        assertNull(batchAssignments[1001L])
        assertEquals(2L, batchAssignments[1002L]?.snapshotId)
    }
}
