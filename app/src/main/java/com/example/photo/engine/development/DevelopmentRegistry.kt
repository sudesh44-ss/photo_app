package com.example.photo.engine.development

/**
 * Structured specification for an on-device AI model/runtime used in Glimpse.
 */
data class AiModelSpec(
    val id: String,
    val name: String,
    val runtimeTag: String,
    val summary: String,
    val technicalRole: String
)

/**
 * Structured specification explaining how Glimpse extracts intelligence on-device.
 */
data class ExtractionPipelineSpec(
    val id: String,
    val title: String,
    val pipelineChain: String,
    val explanation: String
)

/**
 * Extensible version/changelog addition rendered in the Development architecture hub.
 */
data class EngineAdditionSpec(
    val version: String,
    val title: String,
    val summary: String
)

/**
 * Result of a continuous tap on the "Build no." row card.
 */
data class BuildTapOutcome(
    val newTapCount: Int,
    val unlockedNow: Boolean,
    val feedbackMessage: String?,
    val stepsRemaining: Int
)

/**
 * Modular registry backing Settings -> Development and the 6-tap Build no. unlock.
 * Add new models, extraction pipelines, or engine updates here and DevelopmentScreen renders them automatically.
 */
object DevelopmentRegistry {
    const val ENGINE_BUILD_NUMBER = "5.6.0"
    const val REQUIRED_BUILD_TAPS = 6
    const val TAP_WINDOW_MS = 1_500L

    fun evaluateBuildTap(
        currentTapCount: Int,
        lastTapElapsedMs: Long,
        nowElapsedMs: Long,
        isAlreadyEnabled: Boolean
    ): BuildTapOutcome {
        if (isAlreadyEnabled) {
            return BuildTapOutcome(
                newTapCount = 0,
                unlockedNow = false,
                feedbackMessage = "Development mode is already enabled",
                stepsRemaining = 0
            )
        }

        val withinWindow = lastTapElapsedMs > 0L && (nowElapsedMs - lastTapElapsedMs) in 0L..TAP_WINDOW_MS
        val nextCount = if (withinWindow) currentTapCount + 1 else 1

        if (nextCount >= REQUIRED_BUILD_TAPS) {
            return BuildTapOutcome(
                newTapCount = 0,
                unlockedNow = true,
                feedbackMessage = "Development option unlocked in Settings!",
                stepsRemaining = 0
            )
        }

        val remaining = (REQUIRED_BUILD_TAPS - nextCount).coerceAtLeast(1)
        val prompt = if (nextCount >= 3) {
            "You are $remaining step${if (remaining == 1) "" else "s"} away from enabling Development"
        } else {
            null
        }
        return BuildTapOutcome(
            newTapCount = nextCount,
            unlockedNow = false,
            feedbackMessage = prompt,
            stepsRemaining = remaining
        )
    }

    val aiModels: List<AiModelSpec> = listOf(
        AiModelSpec(
            id = "ghostfacenet_v2",
            name = "GhostFaceNetV2",
            runtimeTag = "INT8 TFLite • 512D",
            summary = "512-dimensional L2-normalized facial identity embeddings with horizontal mirror-flip augmentation.",
            technicalRole = "Runs across Camera, WhatsApp, Downloads, and Screenshots with NNAPI / XNNPACK acceleration (~8–12 ms per aligned face)."
        ),
        AiModelSpec(
            id = "mobileclip",
            name = "MobileCLIP",
            runtimeTag = "On-Device Vision-Language TFLite",
            summary = "Zero-shot semantic image embeddings, category/topic classification, and facial attribute (Male vs Female) scoring.",
            technicalRole = "Powers natural-language search, visual similarity matching, and gender-consistency locks."
        ),
        AiModelSpec(
            id = "mlkit_face",
            name = "ML Kit FaceDetector",
            runtimeTag = "Accurate Mode • 5-Point",
            summary = "Extracts 5-point facial landmarks (eyes, nose, mouth corners) and 3D Euler head pose angles (Yaw, Pitch, Roll).",
            technicalRole = "Drives 112x112 affine alignment so tilted or side-angle faces align cleanly before embedding."
        ),
        AiModelSpec(
            id = "mlkit_ocr_v2",
            name = "ML Kit TextRecognition v2",
            runtimeTag = "Bundled Multi-Script OCR",
            summary = "High-speed on-device OCR for receipts, UPI IDs, notes, documents, and face-box text overlap filtering.",
            technicalRole = "Feeds SQLite FTS5 instant search, smart document verification, and text-only screenshot rejection."
        ),
        AiModelSpec(
            id = "face_gender_classifier",
            name = "FaceGenderClassifier",
            runtimeTag = "Dual-Signal Attribute Head",
            summary = "Combines MobileCLIP attribute similarity with craniofacial ratios & lower-face cues for Male/Female separation.",
            technicalRole = "Locks cluster gender identity (MALE / FEMALE) to eliminate cross-gender merging and power People filter pills."
        ),
        AiModelSpec(
            id = "real_human_validator",
            name = "RealHumanFaceValidator",
            runtimeTag = "5-Layer Anti-2D/3D/Statue Gate",
            summary = "Rejects text screenshots, 2D anime/cel art, smooth 3D CGI/Pixar renders, stone statues, and sketches.",
            technicalRole = "Evaluates 1.4x MobileCLIP 5-anchor margin, cheek micro-texture/Laplacian sharpness, FaceContour eye ratio, YCbCr+HSV melanin chroma, and EXIF strictness."
        ),
        AiModelSpec(
            id = "multimodal_concept_bank",
            name = "ConceptAnchorBank & EventBooster",
            runtimeTag = "Multi-Crop MobileCLIP + 120m Temporal",
            summary = "Pools Full/Center/Header crops, expands visual icons (GitHub, UPI, Study) & synonyms ('paise' -> 'paid'/'₹'), and propagates 120-minute event clusters.",
            technicalRole = "Powers visual-concept search without text labels and 0.50/0.30/0.20 hybrid ranking with explainable chips."
        ),
        AiModelSpec(
            id = "video_caption_translator",
            name = "SmartVocalCaptionEngine & SyncedSubtitleTranslator",
            runtimeTag = "5-Layer Vocal DSP + VAD + ML Kit Translate",
            summary = "Center-channel vocal isolation + 85Hz-3400Hz band-pass + Harmonic/Silero VAD + Whisper/STT auto-detect + repetition suppression + 56-language ML Kit translation.",
            technicalRole = "Works on any random video without pre-existing .srt tracks, rejects BGM/SFX tags, formats two-speaker dialogue turns, and locks [startMs, endMs] timestamps with +/-50ms sync."
        ),
        AiModelSpec(
            id = "live_audio_dubbing",
            name = "LiveAudioDubbingEngine & DubVoiceSynthesizer",
            runtimeTag = "Neural TTS WAV + Time-Stretch + BGM Ducking",
            summary = "Synthesizes duration-fitted (1.0x–1.35x) Male/Female TTS speech cues in 56+ languages with smooth BGM ducking (0.22x dialogue / 0.75x ambience).",
            technicalRole = "Streams live AI dubbed tracks synced to effectivePositionMs = player.currentPosition + audioDelayMs with local WAV caching and speed matching (0.5x–2.0x)."
        )
    )

    val extractionPipelines: List<ExtractionPipelineSpec> = listOf(
        ExtractionPipelineSpec(
            id = "people_clustering",
            title = "People & Multi-Angle Clustering",
            pipelineChain = "5-Point Affine (112x112) -> CLAHE -> Gender Lock -> 4-Bucket Pose Anchors -> Dual-Threshold Match",
            explanation = "Every detected human face is affinely straightened by eye/mouth landmarks, illumination-normalized via luminance CLAHE, checked against mirror symmetry, locked to Male/Female identity, and matched against FRONT / LEFT_ANGLE / RIGHT_ANGLE / ALT_LOOK pose buckets with a same-photo co-occurrence guard and Many-to-Many MediaFaceCrossRef indexing."
        ),
        ExtractionPipelineSpec(
            id = "smart_categories",
            title = "Smart Categories & Visual Topics",
            pipelineChain = "MobileCLIP Zero-Shot + OCR Density + Structural Heuristics -> Dynamic Topic Fusion",
            explanation = "Unified Intelligence fuses 512D MobileCLIP semantic vectors with OCR text blocks and structural layout signals to classify topic, subtopic, content type, and user-editable smart categories."
        ),
        ExtractionPipelineSpec(
            id = "docs_upi_entities",
            title = "Extracted Text, Receipts & Smart Folders",
            pipelineChain = "OCR Block Parser -> Entity Regex (UPI / PNR / GST) -> >= 0.72 Confidence Gate",
            explanation = "Strict multi-signal verification separates real Receipts & UPI (@okicici, UTR, INR), IDs & Cards, Bills & Invoices, Tickets & Passes, and dense Notes from casual photos or memes."
        ),
        ExtractionPipelineSpec(
            id = "exif_similarity",
            title = "EXIF, Selfies, Screenshots & Similar Photos",
            pipelineChain = "Hardware EXIF Tags + Screen Aspect Check + pHash/CLIP Similarity Matrix",
            explanation = "Reads camera make/model & front-lens EXIF metadata to separate Selfies vs Camera vs Screenshots, while scan-time perceptual hashing (pHash) + embedding similarity separates Duplicates from Similar Photos."
        ),
        ExtractionPipelineSpec(
            id = "hybrid_multimodal_search",
            title = "Unified Multimodal Hybrid Search & Event Boost",
            pipelineChain = "Multi-Crop CLIP (0.50) + OCR Header Layout (0.30, 1.35x Title) + Face & 120m Event Window (0.20)",
            explanation = "Combines 512D multi-crop concept vectors with layout-weighted OCR synonyms and 120-minute temporal event windows to rank visual icons, abstract celebrations, and people cleanly."
        ),
        ExtractionPipelineSpec(
            id = "video_auto_captions",
            title = "5-Layer Smart Vocal Captioning & Any-to-Any Translation",
            pipelineChain = "Mid-Side Vocal Isolation + 85-3400Hz DSP -> VAD (>=0.48) -> Confidence & Hallucination Filter -> Synced ML Kit Translate",
            explanation = "Suppresses stereo BGM and non-speech tags ([Music]/[Applause]), formats two-speaker alternations (- Line 1 / - Line 2), auto-detects spoken language, and caches synced .srt subtitles."
        ),
        ExtractionPipelineSpec(
            id = "live_audio_dubbing_pipeline",
            title = "Any-to-Any Live Video Audio Dubbing & BGM Ducking",
            pipelineChain = "Dialogue Cue Extraction -> ML Kit Translation -> TTS WAV Fit (1.0x–1.35x) -> Dual-Stream Ducking Mixer (0.22x/0.75x)",
            explanation = "Fits synthesized target-language speech cleanly inside original dialogue windows with Male/Female voice selection, smooth original BGM ducking (0–100%), and +/-50ms audio delay sync."
        ),
        ExtractionPipelineSpec(
            id = "fast_single_decode_fgs",
            title = "Unkillable Foreground Service & 4x Single-Decode GPU Pipeline",
            pipelineChain = "START_STICKY FGS + deleteIntent Guard + 512px Single-Decode (8-Prefetch / 4-Worker GPU/NNAPI) -> Two-Tier Pass 1/2",
            explanation = "Decodes each photo once into an ARGB_8888 512px master bitmap shared by MobileCLIP, ML Kit OCR & FaceDetector, commits checkpoints every 25 items, keeps notification pinned via deleteIntent until manual Pause/Complete, and runs Categories+OCR first followed by 5-Layer Real-Human Face clustering."
        ),
        ExtractionPipelineSpec(
            id = "identify_fix_active_learning",
            title = "Identify & Fix Active-Learning Face Feedback",
            pipelineChain = "3-Slot Feedback UI -> Runner-Up GhostFaceNetV2 Suggestion -> Priority Pose Anchor Boost (10,000x)",
            explanation = "Lets users verify detected faces, pick top cosine runner-up matches or create new People profiles, and commits verified embeddings into the 4-bucket Pose Anchor Bank with priority weight."
        ),
        ExtractionPipelineSpec(
            id = "offline_sync",
            title = "Zero-Cloud Privacy & Instant Sync",
            pipelineChain = "Process ContentObserver (120ms) + Room WAL Flow + Partial WakeLock Foreground Service",
            explanation = "All AI models, SQLite FTS5 indexes, thumbnails, and metadata stay 100% locally on your device. Camera captures finalize from IS_PENDING immediately with zero cloud uploads."
        )
    )

    val recentAdditions: List<EngineAdditionSpec> = listOf(
        EngineAdditionSpec(
            version = "v5.6.0",
            title = "Developer Hub & 6-Tap Unlock",
            summary = "Added hidden Settings -> Development architecture registry unlocked via 6 continuous taps on Build no. in About & Diagnostics."
        ),
        EngineAdditionSpec(
            version = "v5.6.0",
            title = "1st-Time Folders & Insights Coachmark",
            summary = "Added spotlight frosted callout pointing to Folders & Insights on Scan & Library Access to highlight non-screenshot folder toggles."
        ),
        EngineAdditionSpec(
            version = "v5.6.0",
            title = "Lock-Step Scan Telemetry & Phase Seekbar",
            summary = "Added live green elapsed clock, Green-to-Blue Discovery-to-AI progress bar transition, Partial WakeLock retention, and atomic counter sync."
        ),
        EngineAdditionSpec(
            version = "v5.6.0",
            title = "Uninstall-Safe Backup & Upgrade Preservation",
            summary = "Added android:hasFragileUserData + external Documents backup/reinstall restore and v38 Room preserved_people_metadata protection."
        ),
        EngineAdditionSpec(
            version = "v5.7.0",
            title = "Google Photos-Grade Multimodal Concept Engine & 5-Layer Face Gate",
            summary = "Added Multi-Crop MobileCLIP pooling (0.60/0.25/0.15), ConceptAnchorBank + EventClusterBoostEngine (120m temporal propagation), 5-Layer Anti-2D/3D/Statue real-human gate, FaceClusterMatcher sharpness & 10m burst guard, and 0.50/0.30/0.20 HybridSearchRanker with non-destructive background enrichment."
        ),
        EngineAdditionSpec(
            version = "v5.7.0",
            title = "Video Auto-Generate Captions (EN/HI) & Any->Any Subtitle Translator",
            summary = "Added AudioCueExtractor (16kHz PCM VAD), VideoCaptionEngine (on-device EN/HI dialogue sync), SubtitleTranslator (55+ ML Kit offline languages with .srt caching), and live Subtitle Size & -50ms/+50ms delay controls in AudioSubtitlesSheet."
        ),
        EngineAdditionSpec(
            version = "v5.7.0",
            title = "On-Device Any-to-Any Live Video Audio Dubbing & BGM Ducking",
            summary = "Added DubVoiceSynthesizer (duration-fitted Male/Female TTS WAV synthesis 1.0x–1.35x), DubbedAudioMixer (smooth BGM ducking + speed/delay lockstep), LiveAudioDubbingEngine, and AI Dubbed Audio controls inside Audio & Subtitles."
        ),
        EngineAdditionSpec(
            version = "v5.7.0",
            title = "Unkillable Persistent Foreground Scan & 4x Single-Decode GPU Pipeline",
            summary = "Upgraded ScanForegroundService to START_STICKY with auto-resume checkpointing (25-item commits), Notification.deleteIntent swipe-repin guard, Two-Tier Pass 1/2 execution, 512px single-decode shared bitmaps (8-item prefetch / 4-worker parallelism), GPU delegate on GhostFaceNetV2, and Optimize Background Battery helper."
        ),
        EngineAdditionSpec(
            version = "v5.7.0",
            title = "Identify & Fix Active-Learning Face Feedback Screen",
            summary = "Added 5th Frosted Liquid Glass card in Media Details opening FaceFeedbackScreen (4:3 bounding-box preview + 3-slot Detected Face / Could this be? / More-or-New correction rows + PersonPickerPopup with pinned Create New Person & active-learning pose anchor reinforcement)."
        ),
        EngineAdditionSpec(
            version = "v5.7.0",
            title = "Proactive 2-Second Low-Confidence (<= 25%) Face Dwell Popup",
            summary = "Added 4-factor biometric FaceConfidenceCalibrator + Red/Orange/Yellow/Green accuracy bars, swipeable HorizontalPager batch review deck in Identify & Fix, and LowConfidenceDwellOverlay in ViewerScreen prompting 1-tap Fix when pausing > 2s on <= 25% faces with nudge_dismissed anti-spam persistence."
        ),
        EngineAdditionSpec(
            version = "v5.7.0",
            title = "Segmented Video Chapters, Loop-Chapter Mode & On-Device Auto-Chapter Generator",
            summary = "Added VideoChapterRepository (MP4 chpl + MKV/WebM EBML + ID3 ChapterFrame parser, plus 3+ min on-device AI transcript + histogram scene-cut chapter generator cached in video_chapters SQLite), ChapterSegmentedSeekBar with 2dp gaps + haptic ticks, InlineActiveChapterPill, and responsive ChaptersDrawerSheet with 16:9 frame thumbnails and Loop Chapter mode."
        ),
        EngineAdditionSpec(
            version = "v5.7.0",
            title = "Hidden Videos Vault & Private Vault Video Playback",
            summary = "Added VideoHideRepository, HiddenVideosScreen, Settings -> Privacy -> Hidden Videos behind Vault Passcode lock, MediaStore.Video restore isolation in HiddenVaultManager, Hide Video actions in VideosScreen & VideoPlayerScreen, and isPrivateVaultPlayback progress suppression."
        ),
        EngineAdditionSpec(
            version = "v5.7.0",
            title = "120FPS Smoothness Optimization & UI-Gesture Scan Throttling",
            summary = "Added UiInteractionMonitor (automatic 350ms background AI yield during active scrolls/swipes/transitions), NavigationDebounceGuard (350ms double-tap prevention), 220ms/200ms GPU-composited slide transitions, ViewerScreen HorizontalPager beyondViewportPageCount=1 with 1080x1920 neighbor pre-warming on Dispatchers.IO, 25% MemoryCache / 250MB DiskCache Coil tuning, scrollSafeGlassCard zero-blur modifiers, contentType grid keys, and hardened R8 ProGuard keep rules."
        ),
        EngineAdditionSpec(
            version = "v5.7.0",
            title = "Two-Finger Press & Hold Peek Preview (Blurred Backdrop + Slide-to-Action)",
            summary = "Added zero-conflict PeekAndPinchGestureModifier (separating 1-finger 350ms multi-select, 2-finger >24dp pinch zoom, and 2-finger 160ms stationary Peek) and TwoFingerPeekOverlay (Android 12+ RenderEffect backdrop blur, spring-scaled floating media card with live muted ExoPlayer video preview, and Instagram-style downward slide-to-action strip for Select, Share, Hide, and Delete)."
        ),
        EngineAdditionSpec(
            version = "v5.7.0",
            title = "Custom Frosted Liquid Glass Share Sheet (Direct People, EXIF Stripper, ZIP & QR)",
            summary = "Added GlimpseShareSheet (AMOLED Dark & Light Frosted Liquid Glass) with inline Quick Edit badge, ShareExportEngine (GPS/EXIF removal, 1080p Balanced compression, multi-item .zip bundling in cacheDir/shared_exports/), DirectShareTargetsEngine (AI Face-to-Contact matching + ShortcutManager direct targets), usage-ranked 5-column ShareAppDiscovery grid with multi-activity sub-target grouping, and offline LAN QrShareServerEngine."
        ),
        EngineAdditionSpec(
            version = "v5.7.0",
            title = "Play Store-Style Double-Tap Search Icon (Instant Navigation + Auto-Keyboard Focus)",
            summary = "Extended NavIconWithLongPressTooltip and FloatingBottomNavigation with combinedClickable onDoubleClick on MainTab.SEARCH; single-tap navigates normally without keyboard popup while double-tap from any tab (or already on Search) jumps to SearchScreen and invokes FocusRequester.requestFocus() + SoftwareKeyboardController.show()."
        ),
        EngineAdditionSpec(
            version = "v5.7.0",
            title = "Gemini Right-to-Left Search Focus Lighting Effect (100683-100682)",
            summary = "Added GPU-cached GeminiSearchGlowModifier (drawWithCache SweepGradient, BlurMaskFilter, and Matrix shader rotation) with 3-stage right-to-left choreography: bottom-edge 4-color aurora wash, 1.15f -> -0.15f cyan-blue-violet light beam sweep, and 2.dp + 14.dp perimeter rainbow halo with 6000ms ambient drift."
        ),
        EngineAdditionSpec(
            version = "v5.7.0",
            title = "On-Device Smart Intro, Outro & Music-Only Segment Skipper",
            summary = "Added SmartSegmentDetector (Tier 1 chapter keyword matcher + Tier 2 16kHz PCM continuous music-vs-dialogue VAD & same-folder series opening theme matcher), persistent video_skip_segments SQLite cache (DB v43), floating Frosted Liquid Glass SkipSegmentOverlay pill (6s idle fade + dismiss), and Auto-Skip Intro & Outro toggle in Audio & Subtitles / Player Settings."
        ),
        EngineAdditionSpec(
            version = "v5.8.0",
            title = "Smart Audio Enhancer (Night Mode DRC & Voice Boost 1-4kHz)",
            summary = "Added SmartAudioEnhancer binding Android DynamicsProcessing MBC compression (-24dB threshold, 4.5:1 ratio, +5.5dB dialogue post-gain) & 5-band 120Hz-4kHz vocal EQ (plus legacy Equalizer/LoudnessEnhancer fallback) directly to ExoPlayer.audioSessionId via AudioSubtitlesSheet."
        ),
        EngineAdditionSpec(
            version = "v5.8.0",
            title = "YouTube-Style Canvas Gesture Scrubbing & 10x Precision Filmstrip",
            summary = "Added canvas-wide horizontal scrub gesture detection with >48.dp upward drag entering 10x precision mode (FineScrubMath 0.10f multiplier), 7-frame FineScrubbingOverlay filmstrip preview, and MM:SS.mmm millisecond readout."
        ),
        EngineAdditionSpec(
            version = "v5.8.0",
            title = "PiP ±10s Skip Controls & Earbud Disconnect Auto-Pause",
            summary = "Added PlayerLifecycleManager providing Picture-in-Picture RemoteAction Back 10s / Play-Pause / Forward 10s controls alongside ACTION_AUDIO_BECOMING_NOISY headset/Bluetooth disconnect instant pause."
        ),
        EngineAdditionSpec(
            version = "v5.8.0",
            title = "Zero-Blur Best Frame Grab (Laplacian Sharpness ±15 Frames)",
            summary = "Added SharpFrameExtractor evaluating ±15 candidate frames around playhead via MediaMetadataRetriever & Laplacian variance sharpness on Dispatchers.Default, saving full-res JPEG to Pictures/Glimpse_Frames/."
        ),
        EngineAdditionSpec(
            version = "v5.8.0",
            title = "1-Tap Smart Subject Cutout & Sticker Maker",
            summary = "Added SubjectCutoutEngine (ML Kit SelfieSegmentation + tap-seeded color saliency fallback, transparent ARGB_8888 tight crop) & SubjectCutoutOverlay floating glass lift with Copy Sticker URI, Save PNG to Pictures/Glimpse_Stickers/, and Share."
        ),
        EngineAdditionSpec(
            version = "v5.8.0",
            title = "Burst & Near-Duplicate Stack with AI Best-Shot Selector",
            summary = "Added BurstStackManager (<=5000ms rapid-burst clustering, N shots badge on ScreenshotGridItem, eye-open + smile + Laplacian sharpness Best-Shot scoring) and BurstComparisonSheet with 1-tap Keep Best & Move Rest to Trash."
        ),
        EngineAdditionSpec(
            version = "v5.8.0",
            title = "Auto-Perspective Document Scanner & Shadow Remover",
            summary = "Added DocumentScannerProcessor (auto boundary corner detection, Matrix.setPolyToPoly perspective warp, local illumination normalization for shadow/glare removal) and interactive 4-corner DocumentScannerModal exporting Enhanced JPEG or A4 PDF."
        ),
        EngineAdditionSpec(
            version = "v5.8.0",
            title = "Smart Memory Stories Carousel & On This Day Viewer",
            summary = "Added MemoryStoriesCurator & MemoryStoriesCarousel at top of HomeScreen surfacing On This Day, Highlights with Named People (respecting memory preferences), and Trip Highlights with auto-advancing tap/hold Story Viewer."
        ),
        EngineAdditionSpec(
            version = "v5.8.0",
            title = "Interactive Offline Geo-Cluster Map View",
            summary = "Added Screen.GeoClusterMap and GeoClusterMapScreen using OfflineGeoMapProjector (Mercator projection + dynamic zoom pin clustering) over locally cached EXIF/geocoded PlaceClusters."
        ),
        EngineAdditionSpec(
            version = "v5.9.0",
            title = "Smart Silence & Boring-Part Skipper (2.5x Study Mode)",
            summary = "Added SilenceSkipProcessor using 16kHz PCM VAD lookahead paired with inter-frame visual stillness checks to accelerate >=2000ms silent/static stretches to 2.5x speed and display the floating '2.5x Skipping Silence' pill."
        ),
        EngineAdditionSpec(
            version = "v5.9.0",
            title = "Interactive Paused-Frame OCR Overlay (Copy, Translate & Open Link)",
            summary = "Added PausedFrameOcrEngine & PausedFrameOcrOverlay running ML Kit TextRecognition automatically on paused video frames with selectable text highlights for Copy, ML Kit Translation, Browser Links, and Phone dialing."
        ),
        EngineAdditionSpec(
            version = "v5.9.0",
            title = "A-B Loop & Seekbar Study Bookmark Pins (DB v44)",
            summary = "Added VideoBookmarkDao (video_bookmarks table), LoopAndBookmarksController, glowing A/B range markers + clickable gold diamond pins on ChapterSegmentedSeekBar, and persistent note annotations."
        ),
        EngineAdditionSpec(
            version = "v5.9.0",
            title = "Real-Time OpenGL ES LUT Color Filters & Transformer Export",
            summary = "Added VideoLutEffectsEngine with 5 GPU RgbMatrix shaders (Original, Cinematic Teal & Orange, HDR Vivid Boost, Warm Vintage Film, Crisp Monochrome) attached live via ExoPlayer.setVideoEffects plus Media3 Transformer MP4 export."
        ),
        EngineAdditionSpec(
            version = "v5.9.0",
            title = "On-Device AI Magic Eraser (12-64dp Red Mask + Patch-Exemplar Inpainting)",
            summary = "Upgraded MagicEraserProcessor with Criminisi patch-exemplar texture synthesis + optional LaMa TFLite delegate, translucent red mask overlay, 12-64dp continuous brush slider, and instant inpaint on finger lift with full Undo/Redo."
        ),
        EngineAdditionSpec(
            version = "v5.9.0",
            title = "AI Photo Unblur & 2x/4x Face/Detail Restorer with Split-Slider",
            summary = "Added PhotoUnblurUpscaler (tiled 2x/4x upscaling, directional deconvolution, ML Kit face sharpening) and UnblurRestoreModal interactive Before/After split-slider triggered from Editor or low-res Viewer suggestion pill."
        ),
        EngineAdditionSpec(
            version = "v5.9.0",
            title = "Smart Storage Habit Insights Card & 1-Tap Auto-Clean Rules",
            summary = "Added StorageHabitAnalyzer & StorageHabitInsightsCard inside SpaceManagerScreen surfacing Camera/WhatsApp/Instagram/Screenshots/Downloads growth and SQLite-persisted 1-Tap rules for >30d OTP screenshots and duplicate WhatsApp forwards."
        ),
        EngineAdditionSpec(
            version = "v5.9.0",
            title = "EXIF / Camera Metadata Editor & Date/Location Fixer",
            summary = "Added ExifMetadataEditor & ExifMetadataEditorSheet supporting single & batch Date Taken (EXIF DateTimeOriginal + MediaStore) correction, GPS coordinate editing/stripping, and exif_edit_history audit persistence."
        ),
        EngineAdditionSpec(
            version = "v5.9.0",
            title = "Floating 3x Quick-Loupe Magnifier Lens",
            summary = "Added QuickLoupeOverlay (136.dp circular 3.0x optical inspection glass floating 72.dp above fingertip with center reticle) toggled directly from ViewerScreen top bar."
        ),
        EngineAdditionSpec(
            version = "v5.9.0",
            title = "Encrypted .glimpsevault Backup Export & Restore (XChaCha20-Poly1305)",
            summary = "Added RFC 8439 XChaCha20-Poly1305 AEAD + PBKDF2WithHmacSHA256 (120k iterations) EncryptedVaultBackupManager in Settings -> Privacy -> Hidden Content exporting & restoring Hidden Folders, Photos & Videos."
        ),
        EngineAdditionSpec(
            version = "v6.0.0",
            title = "On-Device Sponsor & Ad-Read Segment Detector",
            summary = "Added SponsorSegmentDetector analyzing chapters and transcript cues for paid-promotion phrases into SkipSegmentType.SPONSOR with floating 'Skip Sponsor' pill and optional Auto-Skip Sponsors preference."
        ),
        EngineAdditionSpec(
            version = "v6.0.0",
            title = "Smart Video Recap & 3-Bullet Quick Digest Sheet",
            summary = "Added VideoDigestSummarizer (TF-IDF + TextRank extractive key-sentence ranker) and VideoDigestSheet inside Chapters Drawer and Player More Menu with direct seekable timestamp pills."
        ),
        EngineAdditionSpec(
            version = "v6.0.0",
            title = "Dual-Subtitle Language Learning Mode",
            summary = "Added DualSubtitleOverlay rendering primary original-language dialogue lines above secondary translated lines (via SubtitleTranslator) with toggle and language picker inside AudioSubtitlesSheet."
        ),
        EngineAdditionSpec(
            version = "v6.0.0",
            title = "Target-Size Smart Video Compressor (15/25/50/Custom MB)",
            summary = "Added TargetSizeVideoCompressor computing exact audio/video bitrates with resolution downscaling via Media3 Transformer H.265/H.264, wired into VideoEditorScreen and GlimpseShareSheet."
        ),
        EngineAdditionSpec(
            version = "v6.0.0",
            title = "Interactive Live Video 1x–5x Pinch-Zoom & Bounded Pan",
            summary = "Added ZoomableVideoMath & floating top-left ZoomableResetPill ('2.4x • Reset') with single-finger brightness/volume isolation at 1.0x and bounded pan clamping up to 5.0x."
        ),
        EngineAdditionSpec(
            version = "v6.0.0",
            title = "Encrypted Personal Notes & 10s AAC Voice Memos (DB v45)",
            summary = "Added MediaAnnotationDao (AES-GCM media_annotations table + FTS keyword indexing) and MediaAnnotationSection with MediaRecorder 10s AAC .m4a capture inside Photo Details and Video Specs."
        ),
        EngineAdditionSpec(
            version = "v6.0.0",
            title = "On-Device Sensitive Document Auto-Shield",
            summary = "Added SensitiveDocShieldScanner detecting Aadhaar 12-digit IDs, PAN codes, Luhn-validated payment cards, and API/password tokens during OfflineOcrEngine indexing, with Vault & Auto-Blur protection actions."
        ),
        EngineAdditionSpec(
            version = "v6.0.0",
            title = "Decoy Vault Passcode & Empty Stealth Session",
            summary = "Added DecoyVaultManager inside VaultSecurityManager & VaultSecurityComponents enforcing decoy != primary PIN and presenting an isolated 0-item Hidden Vault when unlocked with the Decoy PIN."
        ),
        EngineAdditionSpec(
            version = "v6.0.0",
            title = "Batch Watermark & Signature Stamp Studio",
            summary = "Added BatchWatermarkStudio & BatchWatermarkDialog stamping customizable text typography or PNG logos across up to 30 photos into Pictures/Glimpse_Watermarked/ from Multi-Select, Viewer, and Photo Editor."
        ),
        EngineAdditionSpec(
            version = "v6.0.0",
            title = "Smart Similar Aesthetic & Same Outfit Finder",
            summary = "Added MatchingVibeScorer & FindMatchingVibesSheet blending MobileCLIP visual cosine, HSV color-palette histogram similarity, and same-day temporal boost inside ViewerScreen More Menu."
        ),
        EngineAdditionSpec(
            version = "v6.1.0",
            title = "Safe-View Viewer Lock (Privacy & Security Toggle + Biometric Anti-Swipe Shield)",
            summary = "Added Privacy & Security Safe-View Screen Lock toggle (default OFF) controlling conditional Lock header button in ViewerScreen & VideoPlayerScreen, SafeViewLockController (startLockTask pinning, HorizontalPager userScrollEnabled lockdown, Back interception + shake pulse), and BiometricUnlockHelper (Fingerprint, Face & Device Credential)."
        ),
        EngineAdditionSpec(
            version = "v6.2.0",
            title = "Photo & Video Rename (MediaStore Scoped Storage + Zero-Data-Loss AI Sync)",
            summary = "Added MediaRenameRepository & Frosted Liquid Glass MediaRenameDialog (pre-selecting base filename, auto-focusing IME keyboard, locking file extension, blocking illegal chars & folder duplicates) across ViewerScreen (top header filename tap, More ⋮, About sheet) and VideoPlayerScreen (top title tap, More ⋮, Stream Info) with RecoverableSecurityException / MediaStore.createWriteRequest support and in-place SQLite/FTS sync preserving AI embeddings, face clusters, OCR, Private Notes, and custom albums."
        ),
        EngineAdditionSpec(
            version = "v6.3.0",
            title = "Hide from Recents (<activity-alias> + FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS + FLAG_SECURE Fix)",
            summary = "Added .StealthMainActivity manifest alias (excludeFromRecents=true, isolated stealth taskAffinity), RecentsStealthController (relaunch task switching with FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS + finishAndRemoveTask + synchronous backstack restoration + FLAG_SECURE window protection), Privacy & Security toggles (Hide from Recents + Auto-Hide Vault in Recents), and ON_STOP auto-lock guard."
        ),
        EngineAdditionSpec(
            version = "v6.4.0",
            title = "Silent Zero-Overlay Double-Tap Play/Pause in Video Player",
            summary = "Removed the standalone center Play/Pause pulse overlay in VideoPlayerScreen so double-tapping anywhere silently toggles playback with haptic feedback and zero HUD/icons, while single-tapping toggles the full Player HUD."
        ),
        EngineAdditionSpec(
            version = "v6.5.0",
            title = "Safe-View Tap-to-Unlock Biometric & zIndex(50f) Video Player Fix",
            summary = "Upgraded MainActivity to FragmentActivity, migrated BiometricUnlockHelper to androidx.biometric.BiometricPrompt with ContextWrapper unwrapping & Keyguard fallback, and anchored SafeViewLockedOverlayPill at top-most zIndex(50f) with always-mounted 48.dp hit-target, 0.35f..1.0f alpha dim/reveal, and Safe-View gesture blocking."
        ),
        EngineAdditionSpec(
            version = "v6.6.0",
            title = "System Cross-App Drag & Drop (DRAG_FLAG_GLOBAL Floating Thumbnail Copy)",
            summary = "Added MediaDragAndDropHelper, GlimpseDragShadowBuilder (96.dp rounded thumbnail + multi-select count badge), and Compose glimpseMediaDragSource / glimpseUriDragSource wired across ScreenshotGrid, ScreenshotGridItem, VideosScreen, SubjectCutoutOverlay stickers, and ViewerScreen (respecting Safe-View Screen Lock and Hidden Vault privacy)."
        ),
        EngineAdditionSpec(
            version = "v6.7.0",
            title = "Smart Video Auto-Rotate & Manual Orientation Lock",
            summary = "Added VideoAutoRotateController (debounced 350ms physical OrientationEventListener with ±25° angular deadzones around 0°/90°/270°), Auto-Rotate Video preference (default ON, bypassing Quick Settings lock), 3s Frosted Liquid Glass Rotate prompt when disabled, 1-tap Orientation Lock + Safe-View orientation locking, and clean SCREEN_ORIENTATION_UNSPECIFIED restore on exit."
        ),
        EngineAdditionSpec(
            version = "v6.8.0",
            title = "Direct Google Lens Launch from More ⋮ Menu",
            summary = "Added GoogleLensLauncher (targeted Intent.ACTION_SEND with PackageManager resolution prioritizing com.google.ar.lens -> com.google.android.googlequicksearchbox Search image/Lens activity, FLAG_GRANT_READ_URI_PERMISSION, chooser/unavailable fallback), wired Google Lens beside Glimpse Lens in PhotoViewerMoreMenu (hidden during Safe-View Lock) and paused-frame Video Player More sheet via FileProvider cache URI, plus AndroidManifest <queries> package visibility."
        ),
        EngineAdditionSpec(
            version = "v6.9.0",
            title = "Context-Aware Ephemeral Self-Destruct (Smart Intent Expiry)",
            summary = "Added EphemeralIntentDetector (OTPs, temporary QR/Wi-Fi passes, transit/event tickets with extracted travel-date horizon, and transient order/payment statuses), lossless DB v46 migration (ephemeral_category, auto_expire_enabled, expires_at_timestamp_ms), Privacy & Storage Smart Intent Expiry settings card (24h/3d/7d window, Recycle Bin vs. Auto-Archive, category toggles), 6-hour WorkManager EphemeralExpiryWorker, and per-photo Auto-Expire overrides in PhotoViewerMoreMenu, About sheet, and floating Keep countdown pill."
        ),
        EngineAdditionSpec(
            version = "v7.0.0",
            title = "Zero-Tap Smart Entity Auto-Detection & 1-Tap Copy Pills",
            summary = "Added SmartPhotoEntityExtractor (ConcurrentHashMap-cached DB OCR or fast on-demand ML Kit TextRecognition extraction for OTPs, Indian/Intl phones, UPI VPAs, RBI IFSC codes, PNR/Tracking/UTR IDs, emails, and links) and Frosted Liquid Glass SmartEntityPillsBar above the Viewer dock with 1.5s ✓ Copied feedback, quick phone Call intent, and Safe-View Lock privacy suppression."
        ),
        EngineAdditionSpec(
            version = "v7.1.0",
            title = "Emergency ICE Medical & Family Card on Safe-View Lock",
            summary = "Added DB is_emergency_ice column (v47), Emergency ICE toggle in PhotoViewerMoreMenu and About sheet, + Emergency Info read-only pill beside SafeViewLockedOverlayPill during Safe-View Lock, and locked EmergencyIceLockedViewerDialog showing strictly ICE-tagged cards."
        ),
        EngineAdditionSpec(
            version = "v7.2.0",
            title = "Zero-Knowledge Proof-of-Authenticity Cryptographic Seal",
            summary = "Added ProofOfAuthenticityEngine (AndroidKeyStore HmacSHA256 signing canonical SHA-256 + EXIF provenance payloads on camera capture ingest) and live Viewer Integrity Verification card in About sheet classifying Verified Camera Capture vs. Edited Export vs. Tampered vs. Unverified External."
        ),
        EngineAdditionSpec(
            version = "v7.3.0",
            title = "Zero-Trace 2-of-2 Split-Key Co-Custody Vault (Shamir GF(256))",
            summary = "Added ShamirSecretSharingEngine over GF(256) (splitting 256-bit key into phone-local Share A and exportable QR/copyable Share B via QrCodeEncoder), CoCustodyVaultManager (zero Share B persistence, ML Kit QR image decode support), and Privacy & Security Vault Lock enforcement."
        ),
        EngineAdditionSpec(
            version = "v7.4.0",
            title = "Smart Clip-Pin Floating Reference Bubble (SYSTEM_ALERT_WINDOW)",
            summary = "Added FloatingClipPinService displaying a draggable, resizable (Compact/Medium/Large), zoomable (pinch + 2x toggle), opacity-adjustable Frosted Liquid Glass photo bubble over other apps with swipe-down unpin, launched from Viewer header or More ⋮."
        ),
        EngineAdditionSpec(
            version = "v7.5.0",
            title = "Zero-Clutter Ghost Clipboard Screenshot (Copy Without Saving)",
            summary = "Added GhostClipboardCaptureEngine (cache-only FileProvider clipboard URI without MediaStore Gallery write), GhostCaptureActivity transparent MediaProjection overlay with 1-Tap Share & opt-in Save to Gallery, and Android Quick Settings Tile (GhostClipboardCaptureTileService)."
        ),
        EngineAdditionSpec(
            version = "v7.6.0",
            title = "Thumb-Zone Edge-Dial Scrubber & 3s Auto-Rewind on Resume",
            summary = "Added VideoSmartPlaybackAssist and ThumbZoneEdgeDialOverlay (haptic ±1s..±30s rotary thumb grip on right edge without volume zone conflict) plus automatic 3-second rewind upon resuming after 15+ seconds paused."
        ),
        EngineAdditionSpec(
            version = "v7.7.0",
            title = "Smart Gallery Action Pills (Context-Detected 1-Tap Hero Pill)",
            summary = "Added SmartGalleryActionResolver surfacing one priority contextual action pill (Call / Copy Number, Track / Open Link, Clean & Copy Text, or Cutout Sticker) cleanly ahead of extracted copy chips in ViewerScreen."
        ),
        EngineAdditionSpec(
            version = "v7.8.0",
            title = "Quick-Compare Split Lock (Zoom-Synced 2-Photo Inspection)",
            summary = "Added Screen.QuickCompare, CompareSplitTransformMath, and QuickCompareSplitScreen with mirrored pinch/pan/double-tap zoom lock, Side-by-Side/Stacked toggle, Best Pick ★ / Trash controls, wired to 2-item MultiSelectActionDock and Viewer More ⋮ Compare."
        ),
        EngineAdditionSpec(
            version = "v7.9.0",
            title = "6-Stage On-Device Face Pipeline (5-Point Affine + YUV CLAHE + Multi-Anchor Event Clustering)",
            summary = "Added FaceMathUtils (Laplacian variance sharpness >= 100/150 & luminance < 75.0), FaceAligner.alignFace (Matrix.setPolyToPoly onto canonical 112x112 template + 5-landmark/screenshot >= 0.85 confidence gate), FaceLightingEnhancer (4x4 YUV CLAHE clipLimit 2.5 on Y only), singleton pooled FaceEmbeddingExtractor (zero per-face ByteBuffer churn), 15-minute event-window multi-anchor boost (+0.06f), and lossless DB v48 migration (quality_score, yaw_angle, is_anchor, rejected_matches negative locks)."
        ),
        EngineAdditionSpec(
            version = "v8.0.0",
            title = "Cloud Sync Crash Shield & Google Photos Picker API Hardening",
            summary = "Added shared CoroutineExceptionHandler + structured try/catch across MainViewModel cloud sync, account refresh, Drive sync, Takeout import, and Picker flows; 401 token clear+refresh retry; safe 403 Library/Drive restriction handling; HTTPS pickerUri validation with ACTION_VIEW fallback; null-safe JSON parsing; @Keep + R8 rules; and dismissible Cloud Sync error banner with Reconnect shortcut in GooglePhotosHubScreen."
        ),
        EngineAdditionSpec(
            version = "v8.1.0",
            title = "Standardized Picture-in-Picture Preset Controller & Full-Bleed PiP Mode",
            summary = "Added PipController (clamped 4:3..16:9 landscape/square & 9:16..3:4 portrait presets within Android [100/239..239/100] bounds, rotation-aware track dimensions, tight letterbox-stripped sourceRectHint bounds, API 31+ seamless auto-enter, and Previous/Play-Pause/Next RemoteActions), CompositionLocal LocalIsInPictureInPictureMode in MainActivity, and zero-chrome full-bleed RESIZE_MODE_FIT VideoPlayerScreen PiP rendering."
        ),
        EngineAdditionSpec(
            version = "v8.2.0",
            title = "Video Editor Pro Parity: Sonic Audio Speed Sync, Lomo Vignette & Scrubbing Ruler",
            summary = "Added pitch-corrected SonicAudioProcessor speed lockstep in VideoExportEngine alongside SpeedChangeEffect, live + exported radial Lomo vignette overlays, multi-tick VideoEditorState.computeRulerTickMs with position-tracking DottedSecondScrubbingRuler pill, and full 30 Color+Monochrome Filter & 10 Effect export parity."
        ),
        EngineAdditionSpec(
            version = "v8.3.0",
            title = "Scan Pipeline Lock-Step Telemetry, Phase Bar & Seamless Discovery-to-AI Handoff",
            summary = "Added continuous Discovery-to-AI coroutine handoff in ScanCoordinator & MediaRepository (preventing premature COMPLETED state before Pass 2/2 Face Clustering and eliminating pause-flag overwrites while keeping allowAutoPause=false thermal throttling), ScanProgressInfo.withLockStepCounters invariant (processed + pending == discovered with atomic filename sync), and refined ScanScreen live timer + Emerald-to-Blue phase progress bar."
        ),
        EngineAdditionSpec(
            version = "v8.4.0",
            title = "Audio-Only Mode Deadlock Fix & Compact Landscape Bottom HUD",
            summary = "Added VideoAudioModeController toggling C.TRACK_TYPE_VIDEO with immediate clearVideoSurface() without releasing ExoPlayer, hardened GlimpsePlaybackService with instant ServiceCompat.startForeground(FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) promotion, redesigned Landscape bottom controls into centered 36.dp wrap-content horizontally scrollable pills (1.0x, Fit, CC, Tracks, Loop, Sleep, More) with displayCutoutPadding(), and hid 'Swipe up for more videos' in Landscape."
        ),
        EngineAdditionSpec(
            version = "v8.5.0",
            title = "Cinematic 2-Second Idle Pause Screen, TMDB 16/Day ClearLogo Cache & Local Metadata",
            summary = "Added CinematicIdlePauseOverlay (4-line left-vignette metadata card: uppercase studio/origin eyebrow, ClearLogo PNG or metallic gradient Theatrical Wordmark, episode/capture timestamp, specs/rating row, synopsis), MediaTitleArtResolver (local MediaMetadataRetriever + .description/.info.json sidecars + YouTube/show/camera parser), TmdbTitleLogoRepository (series-level PNG cache in cacheDir/title_logos/, 7-day negative cache, BuildConfig.TMDB_READ_TOKEN + strict 16 lookups/day quota guard), and 2000ms idle-pause state machine in VideoPlayerScreen."
        ),
        EngineAdditionSpec(
            version = "v8.6.0",
            title = "Permanently Pinned My Face (Me) Slot #1, Selfie Enrollment & Search Resolution",
            summary = "Added lossless DB v49 people.is_current_user column + atomic single-user PersonDao.setCurrentUserPerson, AppPreferences.myFaceClusterId mirror, FaceClusteringEngine.enrollMyFaceFromBitmap/Uri (cosine >= 0.68 auto-match or new cluster), MyFaceSetupSheet (Detected People picker, Gallery PickVisualMedia, Quick Selfie TakePicturePreview), permanently pinned Top-Left Slot #1 in AllPeopleScreen across All/Male/Female filters & sorts with Me badge and long-press Change/Unpin, PersonDetailScreen More menu My Face controls, and 'me'/'my photos'/'my pics'/'meri photos' search resolution."
        ),
        EngineAdditionSpec(
            version = "v8.7.0",
            title = "Share Sheet Metadata-Removal Privacy Toggle (Remove Location & EXIF)",
            summary = "Added non-destructive ShareMetadataSanitizer copying images on Dispatchers.IO to FileProvider-exposed cacheDir/shared_clean/ (24h auto-pruning), stripping GPS coordinates, device/lens/serial identifiers, notes & timestamps while preserving visual TAG_ORIENTATION, prominent Frosted Liquid Glass 'Remove Metadata' toggle card in GlimpseShareSheet with 'Share via System Sheet...', AppPreferences.defaultStripShareMetadata (default ON), and Settings -> Privacy & Security default toggle."
        ),
        EngineAdditionSpec(
            version = "v8.8.0",
            title = "On-Device AI Watermark Remover (Gemini / Meta AI / ChatGPT / Claude 1-Tap + Brush)",
            summary = "Added asynchronous AiWatermarkDetector scanning bottom-right & bottom-left 18%x12% corner ROIs on Dispatchers.Default for Gemini 4-point sparkles, Meta AI pill/ring marks, and ChatGPT/Claude stamps with 6dp-8dp padded boxes, OnDeviceWatermarkRemover performing 256x256/512x512 native-res ROI inpainting (optional LaMa/MI-GAN TFLite NnApiDelegate + Telea/Criminisi patch fallback) with 8px feathered alpha blending, ViewerScreen 'Remove <Provider> Watermark' 1-tap pill + More ⋮ Clean Watermark, Edit -> Actions -> Watermark Remover, and WatermarkRemoverSheet with 12dp-48dp manual brush, Hold-to-Compare, Save Copy, and Replace Original."
        ),
        EngineAdditionSpec(
            version = "v8.9.0",
            title = "Zero-Blur Image & Video AI Watermark Remover (Grain + Alpha-Matte + Full-Bitrate)",
            summary = "Upgraded OnDeviceWatermarkRemover to 4px tight feathering, 98% JPEG / lossless PNG export, and local border-ring sensor-noise (sigmaNoise) film-grain matching; added VideoWatermarkCleaner sampling 16 frames for static corner reverse alpha-matte extraction ((I - alpha*F)/(1 - alpha)) & 70%/30% temporal coherence blending exported via Media3 Transformer OverlayEffect locked at >= 1.05x source bitrate & native FPS/resolution; plus VideoWatermarkSheet wired to VideoPlayerScreen."
        ),
        EngineAdditionSpec(
            version = "v8.10.0",
            title = "Watermark Remover Anti-Artifact Biharmonic Solver & ML Kit Text-Protection Guard",
            summary = "Enforced <= 3px tight watermark-only corner padding + corner component separation in AiWatermarkDetector (101391.jpg fix), added smooth/gradient 4px border classifier routing dark UI cards & gradients to SOR Laplace/Biharmonic color interpolation instead of patch cloning, added ML Kit TextRecognition 256x256 ROI text-box clamping (+2px mask subtraction & donor exemplar exclusion), and tight 3px feathered GPU video patch overlay."
        ),
        EngineAdditionSpec(
            version = "v8.11.0",
            title = "Temporal Multi-Frame Video Watermark Remover (Reverse Alpha-Matte + GPU GlEffect)",
            summary = "Added TemporalWatermarkSolver sampling 16 <= 256x256 corner ROI crops (< 10 MB RAM) to isolate static corner silhouettes and pack RGBA alpha-matte + foreground color F, plus WatermarkCleanGlEffect / SingleFrameGlShaderProgram in VideoWatermarkCleaner running GPU reverse alpha blending ((I - alpha*F)/(1 - alpha)), smooth directional interpolation + grain, 70%/30% ping-pong frame N-1 coherence lock, 98%+ GPU frame pass-through, untouched audio remuxing, and >= 1.05x bitrate Media3 Transformer export."
        ),
        EngineAdditionSpec(
            version = "v8.12.0",
            title = "Thermal-Safe GPU Watermark Shader, Live Erasing Brush & < | > Split-Curtain Reveal",
            summary = "Added WatermarkRemovalGlEffect (BaseGlShaderProgram zero-copy pipeline + pre-computed <=128x128 static uWatermarkLut uniform + 98%+ GPU pass-through), ThermalSafeExportController monitoring PowerManager.OnThermalStatusChangedListener (3ms-5ms adaptive yield + cool-device status hint on MODERATE+), VideoExportForegroundService with mediaProcessing FGS type & single-active-export Mutex lock, and WatermarkEraseAnimationOverlay + BeforeAfterSplitReveal + SynchronizedSplitVideoPreview delivering a >=900ms glowing S-curve erase brush sweep crossfading (260ms) into a draggable 50% < | > split curtain with looping dual-ExoPlayer sync."
        ),
        EngineAdditionSpec(
            version = "v8.13.0",
            title = "Unified Image & Video Live Erasing Brush + Pinch-Zoom < | > Split-Curtain",
            summary = "Upgraded BeforeAfterSplitReveal with synchronized 2-finger pinch-to-zoom (1x-5x) & pan across clipped Before/After layers, zero-conflict divider-vs-pan gesture arbitration (double-tap reset), and TextureView-backed SynchronizedSplitVideoPreview (<=32ms master clock drift) so Compose clipRect slices live looping Before/After video playback cleanly on GPU in both WatermarkRemoverSheet ('Cleaning image...') and VideoWatermarkSheet ('Cleaning video...')."
        ),
        EngineAdditionSpec(
            version = "v8.14.0",
            title = "AI Studio Prompt Studio (Image-to-Exact Style-Transfer Prompt Extractor)",
            summary = "Added AiStudioKeyStore encrypting the user's Google AI Studio API key locally via AndroidKeyStore AES-256-GCM, GeminiPromptExtractorService calling gemini-2.5-flash:generateContent (1024px JPEG 85%, strict JSON schema) to extract identity-preserving Apply-Style-to-My-Photo prompts, standalone scene prompts, 5-7 visual style tags & negative exclusions, lossless DB v50 prompt_history offline cache (PromptHistoryDao), and Frosted Liquid Glass PromptStudioScreen wired into Home Quick Access, Collections Create New, and PhotoViewer More ⋮ ('Extract AI Prompt')."
        ),
        EngineAdditionSpec(
            version = "v8.15.0",
            title = "Prompt Studio Identity-Lock & Minimal-Delta Style-Transfer Guardrails",
            summary = "Upgraded GeminiPromptExtractorService with zero-subject-feature-leakage system rules, mandatory IDENTITY_LOCK_PREFIX enforcement, structured delta layers (outfitPrompt, backgroundPrompt, lightingPrompt in lossless DB v51 prompt_history), anti-bloat buzzword sanitization, mandatory Negative/Avoid exclusions ('altered face, different person, changed hairstyle...'), and live Frosted Liquid Glass 'Transfer Outfit' & 'Transfer Background' toggles on PromptStudioScreen recomposing prompts in 0ms before or after generation."
        ),
        EngineAdditionSpec(
            version = "v8.16.0",
            title = "Prompt Studio Privacy Disclosure Dialog & AI Studio Key Setup Flow",
            summary = "Added PromptStudioPrivacyDialog with Hinglish/English cloud AI warning, persistent 'Don't show this again' DataStore flag (showPromptStudioPrivacyNoticeFlow defaulting true; re-appearing every pick/extract attempt until checked), PromptStudioApiKeySheet with 2-step aistudio.google.com setup & live GET models/gemini-2.5-flash validation saving into AndroidKeyStore AES-GCM vault, and unified privacy-first -> API key -> extraction gating in PromptStudioScreen."
        ),
        EngineAdditionSpec(
            version = "v8.17.0",
            title = "Prompt Studio First-Time Welcome Intro Popup + Sequential Dialog Chain",
            summary = "Added one-time hasSeenPromptStudioIntroFlow (default false) + markPromptStudioIntroSeen() in UserPreferencesRepository, Frosted Liquid Glass PromptStudioIntroDialog (28.dp rounded card, 48.dp glowing sparkle badge, 3 identity-safe feature rows, haptic Continue CTA with fadeOut+scaleOut exit), and mutually exclusive Intro -> Privacy Notice -> AI Studio Key Sheet sequencing in PromptStudioScreen."
        ),
        EngineAdditionSpec(
            version = "v8.18.0",
            title = "Prompt Studio Minimal Full-Screen Onboarding, Persistent Privacy Guard & Identity-Safe Extractor",
            summary = "Replaced modal intro with clutter-free full-screen PromptStudioOnboardingScreen (101395-style AMOLED/Light hero portrait-to-style-tag illustration, 'Extract exact AI style prompts, from any photo' 25.sp headline, centered Continue pill crossfading smoothly, bottom disclaimer), refined PromptStudioScreen top-right 'AI Studio Ready'/'Add API Key' status pill, 'Face & Hair Locked' + 'Outfit'/'Background' pills, 'Recent Extractions' offline SQLite strip, and persistent privacy notice dialog."
        ),
        EngineAdditionSpec(
            version = "v8.19.0",
            title = "Photo Viewer Triple-Tap Quick-Send Shortcut to Prompt Studio",
            summary = "Added TripleTapPromptDispatcher and 260ms multi-tap disambiguation (viewerMultiTapGesture + CornerSparklePulseOverlay) on ViewerScreen so triple-tapping any photo haptically dispatches directly into PromptStudioScreen(autoStartExtraction = true) with zero double-tap zoom slowdown (0ms delay when disabled). Strictly gated on hasSeenPromptStudioIntro == true, AiStudioKeyStore.hasApiKey(), !isSafeViewLocked, active non-video photos, and the auto-unlocked 'Triple-Tap Image to Extract AI Prompt' toggle in Settings -> Accessibility -> Gestures & Quick Actions."
        ),
        EngineAdditionSpec(
            version = "v8.20.0",
            title = "Photo Viewer Display Settings (Settings -> Appearance & Display: Keep Screen On & Auto-Rotate)",
            summary = "Added keepScreenOnWhenViewingPhotosFlow (default false) and autoRotateWhenViewingPhotosFlow (default true) in UserPreferencesRepository, Frosted Liquid Glass 'Photo Viewer' toggle card directly below Theme Selection in Settings -> Appearance & Display (plus 'Theme: ... • Viewer display' subtitle on SettingsScreen), and ViewerDisplayPolicy lifecycle-scoped DisposableEffects in ViewerScreen adding WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON and ActivityInfo.SCREEN_ORIENTATION_SENSOR strictly during active photo viewing while restoring wake-lock and prior requestedOrientation on dispose."
        ),
        EngineAdditionSpec(
            version = "v8.21.0",
            title = "Quick Sort Shuffle Deck & Single-Tap Lightbox Preview (`101404.jpg`-`101415.jpg`)",
            summary = "Added CardDeckShuffleAnimator (staggered 55ms bottom-up deal entrance from +520.dp with shuffle tilt & spring(0.78f, 380f) deck promotion/Undo restore), UnifiedSwipeMediaCard (24.dp glass frame for Images + top-card muted ExoPlayer preview with isolated Info button), QuickSortFullScreenPreview (non-conflicting 1-tap expand in 220ms, 1x-4x pinch zoom, double-tap 2.5x, swipe-down dismiss, top-right X pill, and fullscreen video scrubber), SwipeFilterMediaScreen (101410.jpg), and SwipeDeleteQueueScreen (101411.jpg) -> MediaStore.createTrashRequest syncing live into Recycle Bin alongside Quick Sort Bento card in Archive & Locked."
        ),
        EngineAdditionSpec(
            version = "v8.22.0",
            title = "Home 'New' Section (Recent Images & Recent Videos Universal Folder Cards — `101488.jpg`)",
            summary = "Added RecentMediaRepository querying MediaStore.Images & MediaStore.Video across all device folders merged with Room metadata (excluding Locked, Archive, and Recycle Bin, sorted newest-first via DATE_ADDED/DATE_MODIFIED with a 400ms debounced ContentObserver), two side-by-side Frosted Liquid Glass Bento cards ('Recent Images' & 'Recent Videos' — 'From all folders' with micro-thumbnails, unseen New dot, and live formatted counts) under Home 'New', and dedicated RecentImagesScreen & RecentVideosScreen grids with All Folders / Today / This Week / Camera / Downloads / Screenshots chips."
        ),
        EngineAdditionSpec(
            version = "v8.23.0",
            title = "Notification Badge Style (`Dot`, `Count`, `Off` in `Settings -> Notifications`)",
            summary = "Added BadgeMode (DOT, COUNT, OFF) backed by DataStore in UserPreferencesRepository, Frosted Liquid Glass 'Badge Style' 3-option segmented selector with live Bell preview in NotificationSettingsScreen, dynamic 8.dp dot vs 16.dp numeric ('1'-'99+') pill badge on HomeScreen's top-right Bell button, and NotificationHelper / AppNotificationRouter launcher sync updating NotificationChannel.setShowBadge(...) and NotificationCompat.Builder.setNumber(...)/setBadgeIconType(...)."
        ),
        EngineAdditionSpec(
            version = "v8.24.0",
            title = "OEM System Media Discovery & Built-in Nano Music Player Glance Widget",
            summary = "Registered CATEGORY_APP_MUSIC on MainActivity, MediaSessionService + MediaBrowserService intent filters on GlimpsePlaybackService, and MediaButtonReceiver for cold-start playback resumption (onPlaybackResumption + DefaultMediaNotificationProvider MediaStyle + cached 256px album art); added Jetpack Glance 2x1/1x2 NanoMusicGlanceWidget + NanoMusicWidgetReceiver (Light #F5F5F7 & Dark #161618 stadium pill with disc tap-to-open, source cycling & glowing coral Play/Pause) plus NanoMusicWidgetPreviewScreen (Light|Dark toggle & AppWidgetManager.requestPinAppWidget())."
        ),
        EngineAdditionSpec(
            version = "v8.25.0",
            title = "Scan & Library Access Remaining Time (ETA) Countdown (`101600.jpg`)",
            summary = "Replaced the ascending stopwatch timer on ScanScreen & ScanningLibraryScreen with ScanEtaCalculator computing rolling 1-second Exponential Moving Average (EMA, alpha = 0.25f) img/sec throughput, <2s / <15-item 'Estimating...' warm-up guard, tabular ('tnum') 1000ms synchronized MM:SS countdown clamped to >= 00:01 across smart-category & finalizing stages, instant Pause freeze + Resume recalculation, and 00:00 completion haptic."
        ),
        EngineAdditionSpec(
            version = "v8.26.0",
            title = "Full-Pipeline Multi-Stage Exact ETA Countdown (`Scan & Library Access` — `101600.jpg`)",
            summary = "Added FullPipelineEtaEstimator combining pendingHash/hashRate + pendingOcr/ocrRate + pendingCategory/categoryRate with DataStore-persisted device benchmarks (UserPreferencesRepository.scanStageRatesFlow, calibrated defaults hashRate=45f, ocrRate=10f, categoryRate=6f, EMA alpha=0.25f) so totalDiscovered immediately renders end-to-end remaining time without '--:--', enforces >=00:01 across Hash, OCR, Category Discovery & Face Clustering, freezes on Pause, and reaches 00:00 strictly when all pipeline stages hit Pending == 0."
        ),
        EngineAdditionSpec(
            version = "v8.27.0",
            title = "Video Hide Undo Snackbar & Complete Vault Isolation (`100665.jpg`)",
            summary = "Added Frosted Liquid Glass Undo confirmation snackbar ('Video moved to Hidden Videos' + 1-tap Undo restoring from HiddenVaultManager) across VideoPlayerScreen (More ⋮ + Info sheet), VideosScreen, VideoFolderDetailScreen, and shared multi-select grid; enforced hidden filePath + ID exclusion inside RecentMediaRepository.mergeAndExcludeVideos alongside VideosScreen, Albums, and Search."
        ),
        EngineAdditionSpec(
            version = "v8.28.0",
            title = "Cloud DB v52 `is_favorite` Fix, Stream-Only 250 MB Cache & Multi-Account Switcher",
            summary = "Added PRAGMA table_info('cloud_media') idempotent migration + DATABASE_VERSION=52 in PhotoDatabaseHelper resolving SQLiteException: no such column: is_favorite across all upgrade paths without data loss; built dedicated 250 MB cloud_thumb_cache CloudImageLoader with =w400-h400 grid & =w2048/=dv viewer streaming (>55m URL refresh guard); upgraded FloatingBottomNavigation with Long-Press CloudAccountSwitcherSheet and Double-Tap cyclic account morphing."
        ),
        EngineAdditionSpec(
            version = "v8.29.0",
            title = "Multi-Bucket Backblaze B2 Private Vault Engine (S3 SigV4, E2EE & 800 MB Egress Guard)",
            summary = "Built B2VaultManager (Keystore-backed S3 secrets via GoogleAccountTokenVault + pure-Kotlin AWS4-HMAC-SHA256 B2S3Signer + b2_vault_accounts), ConnectBackblazeB2Sheet, B2StreamRepository (0 KB ETag HEAD catalog check on _glimpse_catalog.json.gz, 1 GB/day daily egress tracker with 800 MB Bandwidth Saver Mode, 30-day Trash soft-delete, and XChaCha20-Poly1305 B2PayloadEncryptor), and B2UploadWorker (SHA-256 dedup, 320px WebP thumbs, Storage Saver WebP vs Original, EXIF GPS strip, 5 MB S3 Multipart upload)."
        ),
        EngineAdditionSpec(
            version = "v8.30.0",
            title = "Google Takeout 1-Tap Export Launcher & Isolated `.nomedia` Private Vault",
            summary = "Fixed gallery leakage in TakeoutArchiveImporter by extracting strictly into filesDir/google_takeout_vault/<ownerSubId>/ with .nomedia, in-memory multi-part .json/.supplemental-metadata parsing, EXIF DATE_TAKEN/GPS restoration, Downloads takeout-*.zip auto-detection, chained TakeoutImportWorker -> TakeoutClassificationWorker via WorkManager, and TakeoutExportLauncherSheet."
        ),
        EngineAdditionSpec(
            version = "v8.31.0",
            title = "Non-Destructive Editor ('Always Save as New Copy' via MediaEditSaver)",
            summary = "Created MediaEditSaver ensuring zero source overwrites with collision-safe <baseName>_edited.<ext> naming and contextual destination routing across Local MediaStore (IS_PENDING 1->0 + DATE_TAKEN/orientation preservation), Takeout Private Vault, and Backblaze B2 Staging; updated ImageEditorPipeline, VideoExportEngine, ImageEditorScreen (removing destructive overwrite), and VideoEditorScreen."
        ),
        EngineAdditionSpec(
            version = "v8.32.0",
            title = "Two-Way System Recycle Bin Sync (`400` System Trash Parity) & Ghost Metadata Purge",
            summary = "Added SystemTrashRepository querying both MediaStore.Images and MediaStore.Video with QUERY_ARG_MATCH_TRASHED=MATCH_ONLY + DATE_EXPIRES (no OWNER_PACKAGE_NAME filter) alongside MATCH_EXCLUDE on active gallery queries; built TrashSyncReconciler with dual ContentObservers + ON_RESUME delta reconciliation purging orphaned SQLite metadata rows & Coil/thumbnail caches on permanent deletion and auto-restoring externally restored items."
        ),
        EngineAdditionSpec(
            version = "v8.33.0",
            title = "App-Wide Frosted Glass Dialog Readability & Backdrop Blur Fix (`102297.jpg`)",
            summary = "Created GlimpseGlassSurface (`GlimpseAlertDialog`, `GlimpseGlassTokens`, `glimpseGlassTextFieldColors`, `GlimpseSecondaryDialogButton`) enforcing >=0.94f high-contrast obsidian/alabaster frosted glass surfaces, Android 12+ (API 31+) window backdrop blur (`setBackgroundBlurRadius(48)` + `FLAG_BLUR_BEHIND`), dimmed modal scrims, imePadding keyboard safety, and tonal pill Cancel buttons globally across Person Add a Name, Rename, Delete, and Settings/Cloud dialogs."
        ),
        EngineAdditionSpec(
            version = "v8.34.0",
            title = "Places Screen GPS Extraction, Offline Clustering & Empty State Fix (`102208.jpg`)",
            summary = "Built dedicated PlacesScreen with inline ACCESS_MEDIA_LOCATION permission card, loading indicator, 2-column Bento Place cards, and 'No Location-Tagged Photos Found' empty state (eliminating blank screens); updated PlaceCacheDao to 0.05-degree (~5 km) spatial clustering, PlaceGeocoderRepository with coordinate fallback ('23.30° N, 81.36° E'), and MediaBucketRepository so misses are never permanently cached when location permission is denied."
        ),
        EngineAdditionSpec(
            version = "v8.35.0",
            title = "4-Stage Kinetic Heart Burst, Light Pink Ambient Edge Lighting & Settings Toggle (`102299.jpg`)",
            summary = "Built zero-allocation HeartBurstOverlay (Stage 1 sonar rings + bouncy glossy 3D ruby-pink heart, Stage 2 quadratic Bezier flight + pink motion trail, Stage 3 5 staggered concentric neon-pink heart outlines, Stage 4 36 pre-allocated mini hearts & sparkles fountain + settled Frosted Liquid Glass heart pill) and synchronized Vivo-style AmbientEdgeLightOverlay (light pink feathered perimeter glow + rotating radial wave); added DataStore 'ambient_light_effect_enabled' toggle in Appearance & Display -> Photo Viewer, wired ViewerScreen (non-conflicting double-tap & toolbar), VideoPlayerScreen, and CloudMediaViewerOverlay with B2 _glimpse_catalog.json.gz favorite sync."
        ),
        EngineAdditionSpec(
            version = "v8.36.0",
            title = "YouTube-Style Watch Screen, All-Videos Queue, Persistent Mini-Player & Video Thumbnail Fix (`102302.jpg`–`102305.jpg`)",
            summary = "Added 'YouTube-style video player & mini-window' DataStore toggle (default ON) in Settings -> Accessibility; built YtVideoPlaybackController, collapsible 16:9 YtStyleVideoWatchSheet with Favorite (4-Stage Heart Burst + Pink Edge Light), Edit/Trim, Share, Trash & global Up Next queue with Shuffle/Loop/auto-advance, and corner-snapping FloatingVideoMiniPlayer (168.dp x 96.dp) with exact origin-route back-navigation auto-dismiss; fixed blank black video thumbnails using Coil VideoFrameDecoder.Factory(), non-black 1000ms->0ms MediaMetadataRetriever frame extraction, and clean video_thumbs_v2 WebP caching."
        ),
        EngineAdditionSpec(
            version = "v8.37.0",
            title = "YouTube-Style Watch Screen Folder Filter Chips (`All`, `Camera`, `WhatsApp Video`, etc. — `102306.jpg`)",
            summary = "Added horizontal scrollable Frosted Liquid Glass LazyRow Folder Filter Chip Bar directly beneath the 16:9 player & metadata header in YtStyleVideoWatchSheet (All • N default selected, conditional Favorites when >= 1 favorite exists, plus dynamic non-trashed BUCKET_DISPLAY_NAME folders sorted by video count descending); tapping any chip filters both the visible suggestion queue and ExoPlayer auto-next queue while preserving selectedFolderFilterKey across Mini-Window minimize and re-expand."
        ),
        EngineAdditionSpec(
            version = "v8.38.0",
            title = "Granular App Backup & Zero-Reprocess Restore (`Settings + AI Arrangement Stats + Face Clusters`)",
            summary = "Built GlimpsePortableBackupEngine (.glimpsebackup container with GZIP + optional RFC 8439 XChaCha20-Poly1305 AEAD + PBKDF2WithHmacSHA256) and upgraded BackupRestoreScreen with 4 granular toggles & live size estimates (All DataStore + SharedPreferences Settings, People & Face Clusters, AI/OCR/Places/Duplicate Indexes, Cloud & Takeout Links), optional Backblaze B2 Vault mirror upload, SAF CreateDocument/OpenDocument pickers, preview card with selective restore checkboxes, WAL checkpointing, and SmartMediaSignatureMatcher Zero-Reprocess re-linking via (RELATIVE_PATH + DISPLAY_NAME + SIZE + DATE_TAKEN) + partial file hash."
        ),
        EngineAdditionSpec(
            version = "v8.39.0",
            title = "Backup Auto-Retention Policy (`Keep Latest 3` Local & B2 Auto-Cleanup)",
            summary = "Added 'Auto-keep recent backups' (2, 3 Recommended, 5, All) persisted DataStore preference & Frosted Glass pill selector in Settings -> Backup & Restore; built BackupRetentionCleaner verifying archive GZIP/XChaCha20 integrity locally and HeadObject + ETag match on Backblaze B2 (_app_backups/Glimpse_Backup_*.glimpsebackup) before pruning redundant older backups via MediaStore/DocumentsContract or S3 ListObjectsV2 + DeleteObject."
        ),
        EngineAdditionSpec(
            version = "v8.40.0",
            title = "Backup Ready Completion Card & 1-Tap Cloud Share (`Telegram / Google Drive`)",
            summary = "Added animated Frosted Liquid Glass 'Backup File Ready' completion card on BackupRestoreScreen immediately after verified export + retention cleanup, displaying filename pill, size, storage location, Telegram/Google Drive safety reminder, Dismiss action, and 1-Tap 'Save to Cloud / Share' powered by FileProvider shared_backups cache mirror + Intent.ACTION_SEND chooser with FLAG_GRANT_READ_URI_PERMISSION."
        ),
        EngineAdditionSpec(
            version = "v8.41.0",
            title = "6-Stage Kinetic Frosted Glass Splash Screen Animation (`Glimpse • AI Media Vault`)",
            summary = "Built zero-allocation 120fps GlimpseAnimatedSplashScreen overlay handed off cleanly from Android 12+ installSplashScreen (#000000 AMOLED backdrop, setKeepOnScreenCondition { false }) running parallel with Room warmup: Spark Ignition (sonar rings + 4-point cyan star) -> Layer Bloom -> Kinetic Glass Fan (-14/0/+14 deg translucent periwinkle-to-cobalt layers) -> Starburst Pulse + haptic tick -> Brand Reveal ('Glimpse • AI Media Vault' gradient slide-up) -> 280ms fadeOut to Home, plus 'Replay Splash Animation' button in Development."
        ),
        EngineAdditionSpec(
            version = "v8.42.0",
            title = "Global Draggable & Edge-Snapping Frosted Glass Music Floating Orb (`102353.jpg`)",
            summary = "Added 'Music Mode' (Headphones) pill in YtStyleVideoWatchSheet switching ExoPlayer cleanly into audio-only track mode via VideoAudioModeController and minimizing into a 46.dp Frosted Liquid Glass GlobalMusicFloatingOrb strictly visible ONLY during active MUSIC_ORB playback; features spring (0.75f/400f) magnetic Left/Right 6.dp edge snapping, vertical bounds clamping protecting the bottom Frosted Glass bar/Cloud/+ FAB, 4,000ms idle 14.dp edge tuck (0.80f alpha), Double-Tap Play/Pause haptic toggle, Single-Tap expandable MusicOrbPopover (title, progress bar, Prev/Play/Next, Video switch-back), and drag-to-bottom-center Drop-here-to-Stop dismiss."
        ),
        EngineAdditionSpec(
            version = "v8.43.0",
            title = "Long-Press to Move Global Music Orb & Dual-Concentric Luminous Aura (`3a546283.jpg`)",
            summary = "Upgraded GlobalMusicFloatingOrb from immediate drag to detectDragGesturesAfterLongPress (~350ms hold) with crisp LongPress grab haptic, 1.18x MediumBouncy lift scale, expanding #6B8CFF -> #FF6BA3 dual-concentric luminous audio ripple aura, smooth spring snapping back to Resting 1.0x with landing haptic tick, and 'Drop here to Stop' bottom-center target pill so normal grid/collection scrolling never accidentally moves the orb."
        ),
        EngineAdditionSpec(
            version = "v8.44.0",
            title = "ArcFace 112x112 5-Point Similarity Alignment & Two-Pass Complete-Linkage Face Clustering Overhaul",
            summary = "Fixed TFLite NHWC/NCHW tensor layout resolution & RGB [-1,1] L2-norm preprocessing with runtime synthetic collapse verification; prioritized least-squares 5-point similarity warping (zero projective distortion) onto canonical 112x112 ArcFace coordinates; added Complete-Linkage Worst-Case Member Guard (minMemberSim >= 0.52f) + Two-Pass verified-core attachment in assignFacesHighPrecision & planFragmentedClusterMerges to prevent cross-person snowball chain merges; added rejected_matches tracking + remaining-exemplar centroid recompute on 'Not this person', Intra vs Inter-Cluster diagnostics card in Development, and 'Clean rebuild face clusters' in People & Development."
        ),
        EngineAdditionSpec(
            version = "v8.45.0",
            title = "Auto-Straighten (Horizon Leveling) & Perspective Keystone Correction Tool",
            summary = "Built HorizonAndPerspectiveEngine with on-device Sobel edge-orientation histogram voting (folding horizontal & vertical structural edges mod 90 deg into [-45, +45] at 0.1 deg resolution), automatic trapezoidal keystone detection, exact inscribed edge-fill scale formula (zero black corners across all aspect ratios), 0.1 deg haptic-ticking PrecisionRulerSlider + 3x3 Rule-of-Thirds & spirit-level grid overlay, and Vertical Tilt / Horizontal Skew / 4-Corner Free Pins + 1-Tap Auto & Reset controls wired non-destructively into ImageEditorScreen."
        ),
        EngineAdditionSpec(
            version = "v8.46.0",
            title = "VLC-Grade Universal Video Formats, FFmpeg Codecs, Multi-Audio, Subtitles & Network Stream Engine",
            summary = "Upgraded UniversalPlayerFactory & YtVideoPlaybackController with Media3 HLS/DASH/RTSP modules + Jellyfin FFmpeg software fallback, DefaultExtractorsFactory CBR seeking, 23 universal containers (.mkv/.avi/.flv/.vob/.ts/.mts/.m2ts/.wmv/.rmvb/.divx/.mxf/.ogv/.asf/.nut/.dvr-ms), external ACTION_VIEW intent handling in AndroidManifest & MainActivity, Multi-Audio track switcher + Embedded/External (.srt/.ass/.vtt) Subtitles + Auto/HW/SW decoder mode toggle in YtStyleVideoWatchSheet, and Network Stream URL launcher (HTTP/HTTPS/HLS/DASH/RTSP) in VideosScreen—strictly preserving Folder Filter Chips, Music Mode Floating Orb, and Mini-Window."
        ),
        EngineAdditionSpec(
            version = "v8.47.0",
            title = "Adaptive High-Bitrate Video Engine (`MediaCodecList` Probe, Signed Audio Sync & Stats for Nerds)",
            summary = "Added DeviceCodecCapabilityProbe (MediaCodecList + display HDR capability probing for intelligent HW -> SW FFmpeg fallback & HDR->SDR awareness), upgraded DefaultLoadControl (15s/50s/1.5s/3s buffered read-ahead), upgraded AudioDelayAudioProcessor with signed [-2.0s..+2.0s] 50ms-step lip-sync adjustment (both zero-padded delay and frame-aligned PCM advance drop without restart), wired Media3 AnalyticsListener for live active decoder/FPS/bitrate/dropped-frames telemetry, and added Audio Sync Offset Slider + 'Stats for Nerds' overlay in YtStyleVideoWatchSheet."
        ),
        EngineAdditionSpec(
            version = "v8.48.0",
            title = "YouTube-Style Video Quality Selector, Hybrid Proxy Cache & Frame-Drop Lag Monitor",
            summary = "Built VideoQualityEngine (Auto, Original, 4K..144p tiers strictly guarded against upscaling; adaptive DefaultTrackSelector switching for HLS/DASH multi-rendition streams; on-demand Media3 Transformer H.264/AAC hardware proxy transcoding with Presentation.createForHeight and 500 MB LRU CacheDir/video_proxies cache), PlaybackHealthMonitor (3s sliding frame-drop detector surfacing 1-tap 'Switch to Smooth 720p' recovery banners), and Frosted Liquid Glass VideoQualitySheet + live transcode progress pill in YtStyleVideoWatchSheet."
        ),
        EngineAdditionSpec(
            version = "v8.49.0",
            title = "Cross-Folder Smart Series, Season Tabs & Slide-Over `Episodes list` Drawer (`103146.jpg`)",
            summary = "Built SeriesEpisodeIndexer (folder-agnostic filename + metadata series/season/episode parser normalizing S01E02, s1e2, 1x02, Season X Ep Y, and Episode/Part formats across Downloads, Telegram, WhatsApp Video, Movies & DCIM while stripping codec/resolution tags) and SeriesEpisodesOverlayHost (landscape ~340.dp right-aligned Frosted Liquid Glass drawer + portrait sheet with interactive Season tabs, 16:9 Coil thumbnails, duration/folder pills, conditional header & Season/Episode seekbar badge, plus seamless cross-folder & cross-season auto-next in both VideoPlayerScreen and YtStyleVideoWatchSheet)."
        ),
        EngineAdditionSpec(
            version = "v8.50.0",
            title = "5-Stage Concentric Neon Heart Ripple & Micro-Heart Burst (`Screenshot (6)`–`(16)`) + Independent Settings Toggle",
            summary = "Added NeonHeartRippleOverlay (Stage 1 0..180ms 3D glossy pink-magenta heart bounce 0.2x->1.18x->1.0x + sparkles, Stage 2 150..550ms 4 staggered 70ms concentric neon-pink heart ripples 1.0x->3.0x, Stage 3/4 320..1,350ms 40 pre-allocated upward fountain micro-hearts & drift fade, Stage 5 250ms+ settled Frosted Liquid Glass 'Liked' pill) gated independently via neonHeartRippleEnabledFlow ('Neon heart ripple effect' in Settings -> Appearance & Display -> Photo Viewer) while keeping Ambient light effect and HeartBurstOverlay 100% intact."
        ),
        EngineAdditionSpec(
            version = "v8.51.0",
            title = "Cold-Launch Crash Fix (`MainViewModel` Init Ordering & Splash Canvas Guards) + Production Release R8 Rules",
            summary = "Fixed fatal cold-start NullPointerException in MainViewModel.<init> (moved recycledItems and _recentlyTrashedIds declarations strictly before init { combine(...) }) caught via live USB adb logcat on vivo V2315; hardened GlimpseAnimatedSplashScreen Canvas with zero-size bounds/gradient-radius guards and structured choreography completion cleanup; verified 5-ABI + universal release splits, ndk.debugSymbolLevel = 'NONE', res/raw/keep.xml safelist, and full R8 ProGuard keep rules across Room, ML Kit, Media3, Coil, WorkManager, and Glance."
        ),
        EngineAdditionSpec(
            version = "v8.52.0",
            title = "Fullscreen Video Play/Pause Resume & Touch-Layer Fix",
            summary = "Fixed fullscreen pause -> wait 2-3s -> Play resume failure across YtStyleVideoWatchSheet, YtVideoPlaybackController, and VideoPlayerScreen: added UniversalPlayerFactory.togglePlayPauseDirect/isPlayerActivelyPlaying checking live Player state (handling STATE_ENDED seek-to-0, STATE_IDLE prepare, and explicit playWhenReady = true), synced Player.Listener (onIsPlayingChanged, onPlayWhenReadyChanged, onPlaybackStateChanged), reset 3,500ms HUD auto-hide timers on every tap, and enforced explicit zIndex layering (OCR 8f < IdleOverlay 9f < GestureOverlay 12f < ControlsHUD 20f) so center transport buttons never lose touch focus."
        ),
        EngineAdditionSpec(
            version = "v8.53.0",
            title = "Unified Frosted Glass VideoQualitySheet in Fullscreen Player & Edge-Slider Isolation",
            summary = "Replaced legacy plain-text VideoQualitySelectorSheet in VideoPlayerScreen with the shared Frosted Liquid Glass VideoQualitySheet (`103357.jpg`) backed by VideoQualityEngine (Auto/Original native stream or source detection + Media3 Transformer hardware proxy transcoding with 500 MB LRU VideoQualityEngine cache, live in-sheet progress, hot-swap playback preserving Play/Pause & position, and top-end progress pill); isolated ThumbZoneEdgeDialOverlay strictly to ui.activeSheet == PlayerOverlaySheet.NONE so right-edge scrubber sliders never overlap open modal sheets."
        ),
        EngineAdditionSpec(
            version = "v8.54.0",
            title = "Magnetic Heart Collector Dock & Particle Absorption (`918ab8-0-original.jpg` & `80608114f778.jpg`)",
            summary = "Built HeartCollectorDock (`~72.dp x 42.dp` Frosted Liquid Glass capsule sliding from X = screenWidth -> screenWidth - 78.dp with spring(0.65f, 300f)) and zero-allocation inverse-square magnetic vector physics (F_pull = G*M*m/(||r||^2 + eps) * r_hat) absorbing 40 micro-heart & sparkle particles within 32.dp into neon-pink radial glow ripples, 1.0x -> 1.15x -> 1.0x dock pop, animated counter roll (`❤️ 1`), TextHandleMove haptic, and 2.0s post-absorption half-tuck dismissal—integrated seamlessly into NeonHeartRippleOverlay across Photo Viewer, Cloud Viewer, YtStyleVideoWatchSheet, and VideoPlayerScreen with 100% pass-through Canvas hit-testing."
        ),
        EngineAdditionSpec(
            version = "v8.55.0",
            title = "YouTube-Style Swipe-to-Fullscreen, Aspect-Aware Orientation & Settings Toggle (`103360`–`103363.jpg`)",
            summary = "Built VideoOrientationController & seamless inline fullscreen in YtStyleVideoWatchSheet without recreating ExoPlayer: vertical 9:16 clips stay upright in SCREEN_ORIENTATION_SENSOR_PORTRAIT with transient system bar hiding, horizontal 16:9 clips switch cleanly to SCREEN_ORIENTATION_SENSOR_LANDSCAPE, Swipe Up (-48.dp) on the video surface enters Fullscreen, Swipe Down (+48.dp) exits Fullscreen back to the Watch Screen without collapsing into the mini-player, and VideoAutoRotateController syncs physical tilt when ACCELEROMETER_ROTATION is ON; also surfaced a direct 'YouTube-style video player' Frosted Glass toggle on SettingsScreen."
        ),
        EngineAdditionSpec(
            version = "v8.56.0",
            title = "Watch Screen Settings Gear (`⚙️`) -> Shared `Player Utilities` Sheet (`103364.jpg` & `103357_2.jpg`)",
            summary = "Unified top-right Settings Gear (`⚙️`) in YtStyleVideoWatchSheet (both Watch Mode and inline Fullscreen) with the shared PlayerMoreSettingsGlassSheet (`Player Utilities`: Edit Video, Clean Watermark, Rename, Video Quality -> shared VideoQualitySheet, Autoplay Next, Auto-Skip Intro & Outro, Auto-Rotate Video, Orientation Lock, Title ClearLogo, Loop Video, Sleep Timer, One-Hand Mode, Chapters, More Videos, Grab Sharp Frame, Google Lens, A-B Segment Loop, Bookmarks, OpenGL Color LUTs, Quick Digest & File Info), matching Fullscreen Player Utilities 1:1 while preserving edge-slider isolation."
        ),
        EngineAdditionSpec(
            version = "v8.57.0",
            title = "Background `MediaSessionService` & System Media Notification (`103366.jpg`) for Music Mode (`103365.jpg`)",
            summary = "Upgraded GlimpsePlaybackService & built GlimpseMediaNotificationProvider (extending DefaultMediaNotificationProvider with Stop Music CommandButton) + GlimpseSessionPlayerWrapper ForwardingPlayer bridging Notification/Lockscreen/Bluetooth Previous, Next, Play/Pause & Stop 2-way with YtVideoPlaybackController and GlobalMusicFloatingOrb; wired YtVideoPlaybackController.enterMusicMode() + track changes with C.AUDIO_CONTENT_TYPE_MUSIC AudioAttributes (handleAudioFocus=true, setHandleAudioBecomingNoisy=true), async 256px video frame MediaMetadata artwork injection without audio stutter, Android 13+ POST_NOTIFICATIONS runtime request, tap-notification return to active session in MainActivity, and clean service teardown on exit/stop."
        ),
        EngineAdditionSpec(
            version = "v8.58.0",
            title = "Automatic Picture-in-Picture (PiP) & Lock-Step Scan / Duplicate Size Telemetry (`103370.jpg` & `103369.jpg`)",
            summary = "Added Android 12+ auto-enter PiP (setAutoEnterEnabled + onUserLeaveHint fallback + ACTION_PIP_CONTROL RemoteActions + pure-video PiP chrome suppression + ON_STOP dismiss guard) into YtStyleVideoWatchSheet & MainActivity while respecting Music Mode; fixed MediaStore Discovery pre-count & cursor advancement so Discovery never stalls at 70%/Processed:0, synchronized UI & ScanNotificationHelper totals + 1000-unit progress bar, and populated live reclaimable duplicateBytes from MediaStore/File/AssetFileDescriptor & SQLite."
        ),
        EngineAdditionSpec(
            version = "v8.59.0",
            title = "Multi-Mode Vault Lock (6 Auth Methods) & Default Deep / Full-Library Out-of-Box Configuration (`103390`–`103394`)",
            summary = "Retired 2-of-2 Split-Key Co-Custody with auto-cleanup migration and built VaultLockManager + VaultMultiModeConfigSheet + VaultPatternGridCanvas + VaultNumericPinPad + VaultStrongPasswordInput supporting all 6 methods (System Screen Lock DeviceCredential, interactive 3x3 Pattern Grid with haptics, 4/6-digit Number PIN, Alphanumeric+Special Character Password with PBKDF2-HMAC-SHA256 & AndroidKeyStore sealing, Biometric Fingerprint, and Face Scan Unlock with graceful fallback); updated out-of-box AppPreferences defaults to includeNonScreenshots = true and Target Analysis Depth = 'Deep (Full concepts)' with prefix matching in PerformanceManager."
        ),
        EngineAdditionSpec(
            version = "v8.60.0",
            title = "Prompt Studio Gemini 3.5 Flash Lite Migration, Auto-Fallback & Clean Privacy Persistence (`103380` & `103378`)",
            summary = "Migrated GeminiPromptExtractorService from deprecated models/gemini-2.5-flash to models/gemini-3.5-flash-lite with resilient fallback chain (gemini-3.5-flash-lite -> gemini-3.5-flash -> gemini-2.5-flash-lite) and clean API error formatting; simplified PromptStudioPrivacyDialog to crisp single-language English copy, eliminated null DataStore race & scope cancellation so 'Don't show this again (I understand)' persists permanently on Continue, and synced the top-right 'AI Studio Ready' pill with AiStudioKeyStore.hasConfiguredKey."
        ),
        EngineAdditionSpec(
            version = "v8.61.0",
            title = "Prompt Studio API Key Prefill & Dynamic `Clear` / `Paste` Action Pill",
            summary = "Updated PromptStudioApiKeySheet to prefill any saved AI Studio API key on reopen (masked with show/hide eye toggle) and dynamically switch the trailing action between a 1-tap 'Clear' pill (when text is present) and a 'Paste' pill (when empty)."
        ),
        EngineAdditionSpec(
            version = "v8.62.0",
            title = "Redesigned Prompt Studio Welcome Visual (`Reference Photo -> Magic Wand -> Style Pills`)",
            summary = "Upgraded PromptStudioOnboardingScreen with centered Frosted Liquid Glass 'Prompt Studio' badge, warm amber/cyan radial spotlight, Reference Photo framed card with floating tooltip pill, 48.dp Magic Wand orb, 3 luminous cubic-bezier light trails with animated particles feeding into '85mm f/1.4 Portrait', 'Golden Hour Rim Light', and 'Warm Cinematic Film' pills + 'Identity-Safe Style Extract' badge, peach-gold gradient headline highlight, and preserved solid-white 52.dp pill Continue CTA."
        ),
        EngineAdditionSpec(
            version = "v8.63.0",
            title = "Photo Viewer Clean Top Bar (`103397.jpg`) & Real 2.5× Magnifier Loupe Fix (`103398.jpg`)",
            summary = "Removed top-bar Heart IconButton in ViewerScreen while preserving double-tap-to-like, Favorite DB state, Neon Heart Ripple/Ambient Light animations, and bottom-right settled Frosted Glass Heart badge; fixed QuickLoupeOverlay solid-black-circle rendering (replacing constraint-clamped translation Image with direct ARGB_8888 pixel-crop Canvas.drawImage at 2.5x magnification, 84.dp finger-offset, HorizontalPager scroll isolation while active, and Frosted Glass 'Magnifier 2.5x • Tap to Exit' pill)."
        ),
        EngineAdditionSpec(
            version = "v8.64.0",
            title = "Single Clean In-App Photo Lock & High-Contrast `themes.xml` Dialogs (`103399.jpg`)",
            summary = "Removed redundant Activity.startLockTask() / Vivo system 'Screen pinning' popup in SafeViewLockController, ViewerScreen & VideoPlayerScreen so only Glimpse's Frosted Liquid Glass 'Locked • Tap to Unlock' pill + HorizontalPager & BackHandler locks activate; added explicit AlertDialog contrast attributes in values/themes.xml & values-night/themes.xml."
        ),
        EngineAdditionSpec(
            version = "v8.65.0",
            title = "Interactive `Export PDF` Filename, System Folder Browser & `+ New Folder` Sheet (`103404.jpg`)",
            summary = "Replaced auto-save PDF export in DocumentScannerModal with spacious PdfExportLocationSheet & SystemFolderBrowser featuring editable PDF filename with 1-tap Clear, interactive internal-storage folder/subfolder browser with breadcrumbs, '+ New Folder' creator, OpenDocumentTree System Picker fallback, scoped-storage MediaStore.Files & SAF DocumentFile writes, and snackbar 'Open PDF' action."
        ),
        EngineAdditionSpec(
            version = "v8.66.0",
            title = "High-Contrast `About` Sheet Contrast (`103409.jpg`) & `OcrTagCleaner` Tag Filtering",
            summary = "Fixed dark-on-dark About dialog surface & typography (GlimpseAlertDialog luminance-aware top sheen + explicit #18181D container, #A1A1AA labels, #F4F4F6 values, cyan Rename pill, clean Close/Copy Text) and built OcrTagCleaner wired into FeatureExtractionEngine, UnifiedImageIntelligenceEngine & About Tags to drop garbled OCR fragments."
        ),
        EngineAdditionSpec(
            version = "v8.67.0",
            title = "Photo Editor `Framing` Center-Pivot `Mirror` & Zero-Clipping `Rotate` (`103410.jpg`, `103412.jpg`)",
            summary = "Built FramingTransformController (deterministic Rotate -> Straighten -> Mirror -> Crop matrix order, swapped-dimension computeFittedViewportSize, synchronized CropRect rotation/mirror transforms) wired across ImageEditorPipeline & ImageEditorScreen so Mirror flips in-place with zero upward shift or grey bottom gap, and Rotate renders centered with synchronized crop handles and -90° / angle / +90° / Reset controls."
        ),
        EngineAdditionSpec(
            version = "v8.68.0",
            title = "Photo Editor Real-Time Slider Pipeline, Tool Isolation & Ruler Scale Numbers (`103413.jpg`, `103420.jpg`)",
            summary = "Fixed PrecisionRulerSlider tool-keyed state binding (toolKey + rememberUpdatedState + cumulative delta from anchorValue so 2nd drags never snap back to 0 and Contrast/Highlights/Shade never cross-wire to Exposure/Brightness), added major-tick scale graduation labels + live floating scrub pill, and replaced cancelling delay(55) with a non-cancelling CONFLATED 640px proxy + 1600px settle render pipeline for instant drag feedback across Adjust, Unblur & Beauty."
        ),
        EngineAdditionSpec(
            version = "v8.69.0",
            title = "120fps Feathered `Bokeh` Preview (`103414.jpg`) & Zero-Black-Screen `Mosaic` Canvas (`103415.jpg`, `103416.jpg`)",
            summary = "Upgraded BokehFocusCanvasOverlay to cache one blurred copy with 5-stop feathered BlendMode.DstOut mask, live flares, non-restarting multi-touch gestures & 600ms auto-fading guides; upgraded MosaicPaintCanvasOverlay to CompositingStrategy.Offscreen per-style saveLayer + BlendMode.SrcIn + BlendMode.Clear eraser, fixed setHasAlpha(true) on fastDownscaleUpscaleBlur/MosaicEngine, and added luminance halftone dot-matrix for Newspaper."
        ),
        EngineAdditionSpec(
            version = "v8.70.0",
            title = "`Doodle / Mark` Zero-Flicker Atomic Commit, 2-Finger Zoom (`103417.jpg`) & `Mark` Shape Rotation (`103418.jpg`)",
            summary = "Eliminated ~1ms post-stroke/post-edit blink using Snapshot.withMutableSnapshot + synchronous Compose Canvas rendering over atomic bitmap swaps; added 1x-5x 2-finger pinch-to-zoom & pan inside DoodleMarkCanvasOverlay with inverse normalized coordinate mapping, and rewrote Mark shape handles with 44.dp world-space hit-testing + 2-finger twist rotation."
        ),
        EngineAdditionSpec(
            version = "v8.71.0",
            title = "Fixed `Watermark Remover` `100%` Hang, Brush Clipping & Live Wipe Reveal (`103419.jpg`)",
            summary = "Bounded manual brush ROI inpainting working resolution (<=448px) with 8s timeout & finally cleanup so WatermarkRemoverSheet never hangs at 'Cleaning image... 100%', clipped brush strokes strictly to exact ContentScale.Fit photo bounds, added 'Cleaned ✓' badge, and enabled Undo, Reset, Hold Compare, Replace Original & Save Copy immediately on completion."
        ),
        EngineAdditionSpec(
            version = "v8.72.0",
            title = "One-Time All-Files Permission (Zero Repeated Modify/Delete Popups — `103423.jpg`) & Instant `<50ms` Optimistic Rename/Edit Save",
            summary = "Declared MANAGE_EXTERNAL_STORAGE and built MediaStorageManager + AllFilesAccessOneTimePromptDialog so when All Files Access is granted once, Rename, Replace Original, Watermark Overwrite, Trash/Restore, and Delete execute directly without per-file 'Allow Glimpse to modify this photo?' dialogs (with graceful MediaStore.createWriteRequest fallback); eliminated 2-3s latency by running disk I/O + optimistic StateFlow updates in <50ms with cache-busted Coil signatures while Room/FTS/MediaScanner syncs asynchronously."
        ),
        EngineAdditionSpec(
            version = "v8.73.0",
            title = "Moved Photo Viewer Lock Action from Top Bar into `More` Popup Menu (`103424.jpg`)",
            summary = "Removed the top-right SafeViewLockHeaderButton from ViewerScreen's header bar to keep it uncluttered while preserving the active 'Locked • Tap to Unlock' pill when locked, and added a 'Safe-View Lock' entry inside PhotoViewerMoreMenu invoking Glimpse's in-app Safe-View Lock directly."
        ),
        EngineAdditionSpec(
            version = "v8.74.0",
            title = "Redesigned Glimpse Frosted Liquid Glass Floating Toast Pill & Unified `Generate PDF/PPT` Location/Rename Picker (`103427.jpg`)",
            summary = "Replaced stock dark-grey Material Snackbar rectangles app-wide with GlimpseGlassToastHost (RoundedCornerShape(24.dp), adaptive translucent Frosted Liquid Glass fill, 1.dp specular rim border, circular status badge, bold title + path subtitle, compact action pill, swipe-down dismiss, and 88.dp bottom clearance above Viewer buttons); unified More -> Generate PDF/PPT with PdfExportLocationSheet & SystemFolderBrowser.writeExportBytesToDestination for custom .pdf/.pptx filename, full-system folder browsing, and + New Folder creation."
        ),
        EngineAdditionSpec(
            version = "v8.75.0",
            title = "Non-Blocking `<200ms` Watermark Engine, Upgraded `Watermark Studio` UI & Live Progress Pill (`103431.jpg`, `103435.jpg`, `103434.jpg`)",
            summary = "Upgraded BatchWatermarkDialog with uniform #18181D Frosted Glass surface, crisp high-contrast Signature Text input with 1-tap Clear button, and real-time Live Stamp Preview strip across placement/font/opacity/PNG logo; added applyWatermarkSingleFast running bitmap decode/stamp strictly off-main-thread (Dispatchers.Default/IO), live GlimpseProcessingStatusPill ('Applying Stamp...'), <5ms optimistic saved-copy MediaRepository registration, automatic navigation onto the newly watermarked photo, and non-overlapping GlimpseGlassToastHost Share pill."
        ),
        EngineAdditionSpec(
            version = "v8.76.0",
            title = "Interactive `Super Documents` Studio Sheet with Live Enhancement Steps & Before/After Split Slider (`103430.jpg`)",
            summary = "Replaced silent background-only Super Documents save with SuperDocumentStudioSheet: live 3-step enhancement feedback (detecting page -> shadow/glare removal -> ink sharpening), interactive draggable Original vs. Super Doc split slider, 3 preset pills (Auto Crisp Scan, Color Document, High-Contrast B&W), Export PDF location flow, Save Super Doc optimistic DB registration + automatic viewer switch, and non-overlapping GlimpseGlassToastHost Share pill."
        ),
        EngineAdditionSpec(
            version = "v8.77.0",
            title = "Upgraded `Move / Copy` Destination Picker with App Smart Categories & Full-System Folders (`103436.jpg`)",
            summary = "Replaced narrow Collections-only dialog with MoveToCollectionAndFolderSheet preserving Add/Copy & Move modes while adding dual destination scopes: Collections & Categories (Saved Items + + Create New + ALL app-analyzed Smart Categories with item counts) and System Folders (SystemFolderBrowser across Internal Storage, Pictures, Screenshots, Documents, Download, DCIM, breadcrumbs, + New Folder creator, and popup-free physical Move/Copy via MediaStorageManager when All Files Access is granted)."
        ),
        EngineAdditionSpec(
            version = "v8.78.0",
            title = "Fixed Photo Hide `Allow Glimpse to delete this photo?` Popup (`103438.jpg`), Immediate Viewer Removal & Glass Toast `Undo` (`103437.jpg`)",
            summary = "Updated HiddenVaultManager to perform direct File.delete() + MediaStorageManager.scanPathsAsync when MANAGE_EXTERNAL_STORAGE is granted without ever emitting MediaStore.createDeleteRequest consent dialogs, serialized hideImages/unhideImages via vaultOpMutex in MediaRepository, immediately evicted hidden items from ViewerScreen's pagerItems via optimisticRemovedIds so hidden photos disappear on the very next frame, and wired GlimpseGlassToastHost with working Undo restore."
        ),
        EngineAdditionSpec(
            version = "v8.79.0",
            title = "Fixed `Tag as Emergency ICE` & `Archive` UI Freeze / Latency with Instant Optimistic Updates & Glass Toast `Undo` (`103439.jpg`)",
            summary = "Removed synchronous full-library reloadItemsAndRecycleBin() calls from setImageEmergencyIce & setImagesArchived in MediaRepository in favor of <5ms optimistic StateFlow mutations + async Dispatchers.IO single-row Room DAO writes, added optimisticIceOverrides & immediate Archive pager transition with GlimpseGlassToastHost Undo in ViewerScreen."
        ),
        EngineAdditionSpec(
            version = "v8.80.0",
            title = "Instant `<30ms` Share Sheet & Pre-Cached Target App Icon Pipeline",
            summary = "Created singleton ShareTargetRepository with process-wide package-change receiver, Dispatchers.IO pre-warming of image/* & video/* targets, and 128-entry ComponentName -> ImageBitmap LruCache eliminating AdaptiveIconDrawable Main-thread decoding & 'Loading share targets...' delay when opening GlimpseShareSheet."
        ),
        EngineAdditionSpec(
            version = "v8.81.0",
            title = "Resolved Long-Press Conflict Between Subject Sticker Cutout (`103444.jpg`) & Momentary Quick-Zoom (`103445.jpg`)",
            summary = "Separated Viewer gestures cleanly in PhotoViewerGestureOverlay & ViewerScreen: Stationary single-finger long-press (420ms, movement < 8.dp) triggers Subject Lift / Sticker Cutout ('Copy Sticker | Save PNG | Share | X'), while Double-Tap + Hold & Vertical Drag performs smooth momentary quick-zoom (2.2x, variable 1x-4.5x, springing back to 1x on release) without ever colliding."
        ),
        EngineAdditionSpec(
            version = "v8.82.0",
            title = "Removed Duplicate Top Bin Icon & Redesigned Multi-Select Bottom Bar into Floating Liquid Glass Pill (`103446.jpg`)",
            summary = "Removed the redundant Delete/Trash icon from SelectionTopBar (keeping Share, +, More cleanly spaced at 8.dp) and replaced the full-width bottom selection bar in GlimpseMultiSelectDock with a compact, centered Frosted Liquid Glass Floating Pill (RoundedCornerShape(36.dp), translucent frosted fill, 1.dp specular gradient rim, 12.dp shadow, and soft-red active Delete tint)."
        ),
        EngineAdditionSpec(
            version = "v8.83.0",
            title = "Fixed `Screenshots Library` Top Header Title & `Clean` Pill Overlap Bug (`103447.jpg`)",
            summary = "Replaced box-overlaid GlassTopBar collision with a collision-safe Layout in GlassComponents and a dedicated weighted Row ScreenshotsLibraryTopBar (36.dp circular back & action buttons, weighted single-line ellipsis title slot, and non-overlapping Clean pill) so 'Screenshots Library' and 'Clean' sit cleanly side-by-side at any display width."
        ),
        EngineAdditionSpec(
            version = "v8.84.0",
            title = "Fixed Transparent `Sort By` (`103449.jpg`) & `Filter Screenshots` (`103448.jpg`) Sheet Backgrounds & Purged Garbled OCR Tags",
            summary = "Replaced transparent colors.cardFill on SortSheet, FilterSheet & FolderSortSheet ModalBottomSheet with opaque Frosted Dark Liquid Glass (#14141A at 97% alpha + 1.dp specular top rim + 68% modal scrim) and high-contrast typography; strengthened OcrTagCleaner against hyphen-prefixed/gibberish OCR fragments (#--t, #-ath, #-crasen, #-derndeit, #-v585vevo), enforced read-time sanitization in OcrAndSearchDaos/MediaRepository, and added lossless DB v53 tag scrubbing migration."
        ),
        EngineAdditionSpec(
            version = "v8.85.0",
            title = "Upgraded Shuffle Swipe Cards (`Delete` / `Keep` / `Like` Glass Stamps, Bottom Directional Pill & `Like` Heart Burst — `103450.jpg`–`103452.jpg`)",
            summary = "Mapped Left -> DELETE (crimson stamp at TopEnd), Up -> LIKE (rose-pink stamp at lower-middle card clear of status bar + signature HeartBurstOverlay floating particle explosion & LongPress haptic), Right -> KEEP (emerald stamp at TopStart); removed clipped behind-card hint text; bounded glow inside safe insets; and added an interactive 3-segment '← Trash | ↑ Like | Keep →' Frosted Glass pill in the bottom dock."
        ),
        EngineAdditionSpec(
            version = "v8.86.0",
            title = "Replaced Swipe-Down Archive with Bottom System Folders Dock (`+ New Folder` & Device Directories Only — `103453.jpg`)",
            summary = "Replaced Swipe-Down Archive in SwipeOrganizerScreen with BottomSystemFolderDock strictly populated from device storage directories (MediaStore DeviceFolderBuckets + SystemFolderBrowser: Camera, Screenshots, WhatsApp, Pictures, Documents, Download + pinned '+ New Folder' creator, excluding app Collections/Smart Categories); shrinking drag preview scales card onto highlighted folder hit-targets for popup-free MANAGE_EXTERNAL_STORAGE moves + Glass Toast Undo."
        ),
        EngineAdditionSpec(
            version = "v8.87.0",
            title = "Fixed Missing Albums & Cover Previews in `Collections -> Albums` (`103456.jpg`) & Synced `Albums` Filter Chips (`103454.jpg`)",
            summary = "Included Saved Items (col_saved) alongside all custom user albums in CollectionsScreen's Albums row and AlbumsScreen's My Albums filter; upgraded CollectionsScreen Albums carousel to 136.dp square AlbumCarouselCoverCard tiles matching On this device with live cover thumbnails, bottom dark gradient scrim, item count, and always-visible View all entry."
        ),
        EngineAdditionSpec(
            version = "v8.88.0",
            title = "Removed Blue `Me` Avatar Badge & Added Inline `Name (Me)` Label Format in People & Pets",
            summary = "Removed the standalone blue Me pill/ring overlay over the self portrait avatar in AllPeopleScreen so face portraits stay 100% unobstructed; added formatPersonDisplayLabel() & stripMeSuffix() in FaceClusterRepository and synced PersonCluster.displayName, AllPeopleScreen, CollectionsScreen, and PersonDetailScreen to render 'Name (Me)' (e.g., 'Sudesh (Me)') or 'Me' cleanly while storing raw names in Room DB."
        ),
        EngineAdditionSpec(
            version = "v8.89.0",
            title = "Fixed `People` Screen Top Header Right-Edge Clipping Bug (`103461.jpg`)",
            summary = "Decluttered AllPeopleScreen's top header to Back + weighted People/clusters title + Merge pill + 40.dp Overflow (⋮) button with 16.dp horizontal padding so nothing overflows off the right screen edge, and moved 'Show Hidden Faces', 'Resize Face Circles', 'People in memories', 'Scan faces now', and 'Clean rebuild face clusters' into the Frosted Glass (⋮) menu."
        ),
        EngineAdditionSpec(
            version = "v8.90.0",
            title = "People Grid Long-Press Hold & Drag Overlay with Drop-to-Merge & Custom Reorder",
            summary = "Locked LazyVerticalGrid scrolling during drag (userScrollEnabled = draggedPersonId == null), recorded static slot bounds (itemBounds) separated from a 1.12x floating Frosted Liquid Glass avatar overlay tracking the finger at 60/120fps, added findPeopleMergeTargetId() circular hit-testing highlighting hovered targets with a luminous cyan/blue merge ring + 'Merge with <Name>' pill and Merge confirmation modal, and persisted custom slot order on gap drops while keeping stationary Rename/Hide pill intact."
        ),
        EngineAdditionSpec(
            version = "v8.91.0",
            title = "Video Decoder Rebind Fix (`Auto/HW/SW`), 3-State Settings `Loop Playback`, & Double-Tap `±15s` Seek (`103465.jpg`, `103466.jpg`)",
            summary = "Exposed Compose-observed activePlayer on YtVideoPlaybackController so toggling Auto/HW/SW atomically rebinds PlayerView & listeners while preserving playback position, playWhenReady, speed, and loopMode without black screens; wired real MediaCodecSelector filtering in UniversalPlayerFactory.resolveMediaCodecSelector; moved Loop out of Up Next into PlayerMoreSettingsGlassSheet as Off | Current Video | All Videos pills; and mapped left/right viewport double-taps to -15s/+15s with radial ripple feedback across both watch modes and VideoPlayerScreen."
        ),
        EngineAdditionSpec(
            version = "v8.92.0",
            title = "Extended Fullscreen Video HUD & Metadata Overlay Auto-Hide Timeout to 12 Seconds (`103467.jpg`)",
            summary = "Raised FULLSCREEN_HUD_AUTO_HIDE_MS from 3,500ms to 12,000ms across VideoPlayerScreen and YtStyleVideoWatchSheet and wired ThumbZoneEdgeDialOverlay onInteraction into ui.markPlayerInteraction() & ui.controlsResetToken so HUD controls and video metadata stay legible longer and reset smoothly on any interaction."
        ),
        EngineAdditionSpec(
            version = "v8.93.0",
            title = "Moved `Auto / HW / SW` Decoder Selector into Video Player `Settings (⚙️)` Menu (`103466.jpg`)",
            summary = "Removed the standalone Decoder badge pill from the horizontal Video Player action bar (Favorite, Music Mode, Audio, Subtitles, Quality, Edit/Trim, Share) and placed a Frosted Liquid Glass Decoder Mode selector (Auto | HW | SW) directly inside PlayerMoreSettingsGlassSheet alongside Loop Playback while preserving exact playback position, playWhenReady, and PlayerView binding on decoder switches."
        ),
        EngineAdditionSpec(
            version = "v8.94.0",
            title = "Unified Full-Featured `Audio & Subtitles` Sheet Across Both Compact (`103469.jpg`) & Fullscreen (`103470.jpg`) Video Player Modes",
            summary = "Replaced basic WatchAudioAndDecoderSheet & WatchSubtitlesModalSheet in YtStyleVideoWatchSheet with the complete unified AudioSubtitlesSheet (Audio Tracks, Smart Audio Enhancer DRC/Voice Boost/Skip Silences/Auto-Skip Sponsors, AI Dubbed Audio, Audio/Subtitle Delay, Dual Subtitles, External .srt/.vtt/.ass Picker, Auto-Generate Captions, ML Kit Translate Subtitles, Subtitle Size, and Auto-Skip Intro & Outro) plus initialFocusSection smart-scroll to Subtitles / Captions."
        ),
        EngineAdditionSpec(
            version = "v8.95.0",
            title = "Fixed Fullscreen Video Player Play/Pause & HUD Interaction Freeze / ANR",
            summary = "Removed per-tick RealVideoQualitySurface.applyBufferScaleToSurfaceView and setFixedTextSize mutations from AndroidView.update into dedicated LaunchedEffect blocks (preventing MediaTek Surface/RenderNode rebuild stalls on every HUD toggle), stopped 200ms timeline polling while paused, and offloaded subtitle timestamp shifting & SRT/VTT parsing in externalSubtitleLauncher / SilenceSkipProcessor onto Dispatchers.IO."
        ),
        EngineAdditionSpec(
            version = "v8.96.0",
            title = "Replaced `App Update` Popup Dialog (`103471.jpg`) with Dedicated Full-Page `App Update` Screen",
            summary = "Replaced the modal Update Check Failed dialog in Settings -> App Update with full-page AppUpdateScreen in Dark/Light Frosted Liquid Glass featuring live GitHub Releases status, download progress with real-time speed & FileProvider APK installer trigger, graceful 'No public releases published on GitHub yet' state, What's New changelog card, Auto-Check & Pre-Release Beta toggles, Last Checked timestamp, and repository link."
        ),
        EngineAdditionSpec(
            version = "v8.97.0",
            title = "Full `Edit / Trim` Video Editor Live Audit & Fixes (`103466_2.jpg`)",
            summary = "Fixed VideoFilmstripTrimmer gesture key resets (rememberUpdatedState + cumulative anchor delta) so left/right trim handles drag smoothly without cancelling mid-gesture, fixed 90/270-degree quarter-turn preview aspect clipping with requiredSize swap matching post-rotation VideoExportEngine Crop/ScaleAndRotateTransformation order, paused 65ms position polling when idle, fixed bitmap lifecycle disposal, and wired GlimpseGlassToastHost at padding(bottom = 88.dp)."
        ),
        EngineAdditionSpec(
            version = "v8.98.0",
            title = "Reels-Style Vertical Video Feed, Settings Toggle Gate & 3 Designated Entry Icons (`4db44d-4-copy.jpg`, `archive_d89b58_3.jpg`, `attachment_041c17_extra.jpg`)",
            summary = "Built ReelsFeedScreen (VerticalPager + shared Media3 ExoPlayer, PullToRefresh, floating Liquid Glass Like/Save/Share/Delete/More dock, folder/resolution metadata & progress bar) gated by 'Enable Reels-Style Video Feed' in SettingsScreen, and placed ic_reels_feed entry shortcuts left of Shuffle in Video Watch Up Next, left of Link in Videos Folders top bar, and left of View toggle in Sub-Folder Videos top bar."
        ),
        EngineAdditionSpec(
            version = "v8.99.0",
            title = "First-Time Reels Onboarding Screen with Staggered Bento Animation & Minimalist Copy (`103476.jpg`)",
            summary = "Added ReelsOnboardingOverlay gated by persisted hasSeenReelsOnboarding DataStore flag: 2-column staggered bento grid populated with local video thumbnails, smooth 450ms upward glide & continuous vertical parallax drift, dark-glass gradient vignette, finalized 'Reels, for your local videos.' headline, and pulsing glowing Frosted Glass 'Get Started' CTA dissolving cleanly into full-screen Reels playback."
        ),
        EngineAdditionSpec(
            version = "v9.0.0",
            title = "Expanded `Memories & Stories` to 8–10 Multi-Scenario Decks & Added Grayscale \"Watched\" Card State (`103494.jpg` & `103495.jpg`)",
            summary = "Upgraded MemoryStoriesCurator to generate up to 10 distinct deduplicated local story decks (Festivals/National Days, Birthdays & Celebrations, Named/Me People Clusters, On This Day throwbacks, Trip Highlights, Single-Day Burst 'A Day to Remember', Your Top Favorites, Best Video Moments, Recent Highlights, and Monthly/Lens mixes) with minimum 4 items each, persisted final-slide story completion via DataStore watchedMemoryStoryIdsFlow, converted completed cards into monochrome grayscale (ColorMatrix saturation 0f + 0.65 alpha + flat 1dp #52525B border), and sorted unwatched stories ahead of watched gray cards."
        ),
        EngineAdditionSpec(
            version = "v9.1.0",
            title = "Added Animated Demo Previews to `Smart Sidebar` (`103686.jpg`), Dedicated `YouTube-Style Player` Page (`103688.jpg`), and `Like & Heart Effects` Page (`103687.jpg`)",
            summary = "Upgraded SmartSidebarSettingsScreen with a looping inward-swipe gesture & expanding Frosted Glass 4-tile mini-panel reacting live to Left/Right Edge, Show recent screenshots, and Idle Opacity; added YouTubePlayerSettingsScreen (linked from Accessibility) with looping collapsible watch-to-mini-player & Up Next demo; and added HeartEffectsSettingsScreen (linked from Appearance & Display -> Photo Viewer) with interactive tap-to-replay & looping pink Ambient Edge Glow + 3D Neon Heart Ripple + micro-heart particle demo."
        ),
        EngineAdditionSpec(
            version = "v9.2.0",
            title = "Fixed Fullscreen Video Player `HW -> SW` Auto-Fallback, Error Card Overlap, and `Player Utilities` Bleed-Through Bugs (`103677.jpg`–`103681.jpg`)",
            summary = "Added automatic AUTO/HW -> SOFTWARE MediaCodec fallback on decode errors in both VideoPlayerScreen and YtVideoPlaybackController (preserving playback position and showing 'Switched to Software Decoder for smoother playback'), made playbackError card (zIndex 48f + solo Back button + Retry / Try SW Decoder / External App buttons) and PlayerResponsiveSheetShell (zIndex 49f + 0.72f scrim + Color(0xF5141416) solid-frosted panel + generous bottom nav padding + inset 'Done' pill) mutually exclusive with VideoPlayerControlsHudOverlay, CinematicIdlePauseOverlay, and ThumbZoneEdgeDialOverlay, and tightened VideoPlayerTopHudBar filename ellipsis & cutout insets."
        ),
        EngineAdditionSpec(
            version = "v9.3.0",
            title = "Fixed `Scan & Library Access` Stuck-at-100% Completion State & Added Separate Screenshot / Non-Screenshot Scan Phases (`103676.jpg`)",
            summary = "Added non-media extension/MIME filtering (ImageIngestionEngine.isSupportedMediaAsset) blocking files like Main.txt.cpt/.txt/.nomedia from MediaStore counters and subtitles, split MediaStore ingestion cleanly into ScanPhase.SCANNING_SCREENSHOTS -> ScanPhase.SCANNING_NON_SCREENSHOTS -> ScanPhase.CATEGORY_DISCOVERY, transitioned ScanCoordinator immediately to ScanState.COMPLETED at 0 Pending (moving face clustering to silent background updates), and upgraded ScanScreen with a 3-Step Phase Indicator Row, glowing green CheckCircle 'Scan Complete' header, live Screenshots/Other Images/Duplicates summary pill, frozen final duration, and Done / Rescan Library buttons."
        ),
        EngineAdditionSpec(
            version = "v9.4.0",
            title = "Improved Backblaze B2 S3 Input Sanitization, Endpoint Normalization & Exact 403 XML Diagnostics (`103710.jpg`)",
            summary = "Normalized keyID, applicationKey, bucketName, and case-insensitive http(s):// endpoints directly inside B2S3Signer and ConnectBackblazeB2Sheet, added HeadBucket fallback for restricted Application Keys alongside bucket-scoped ListObjectsV2, parsed Backblaze S3 XML <Code>/<Message> on 403 responses (SignatureDoesNotMatch, AccessDenied, InvalidAccessKeyId, RequestTimeTooSkewed, NoSuchBucket) into clear diagnostic alerts, and added case-sensitivity guidance under Bucket Name."
        ),
        EngineAdditionSpec(
            version = "v9.5.0",
            title = "Added Interactive 6-Step Backblaze B2 Vault Setup Guide & Field-Level Troubleshooting (`103710.jpg`)",
            summary = "Created B2SetupGuideSheet (dark & light Frosted Liquid Glass styling) with a 6-step walkthrough covering account setup, case-sensitive private buckets, S3 Endpoint copying, Read and Write Application Key permissions, keyID vs. applicationKey distinction, and client-side XChaCha20-Poly1305 encryption, plus an Open Backblaze Console browser button, per-field (?) quick-jump icons in ConnectBackblazeB2Sheet, and contextual 'View Troubleshooting Steps' routing from S3 error banners via B2SetupGuideCatalog.resolveHighlightStep."
        ),
        EngineAdditionSpec(
            version = "v9.6.0",
            title = "Fixed App-Switch State Reset & Unnecessary `ON_RESUME` Refresh Sweeps",
            summary = "Added ScreenBackStackCodec + SavedStateHandle persistence in MainViewModel so active tab, folder/viewer back stack, and navigation route survive process recreation or app switches, introduced InstantMediaSyncPolicy (60s resume sweep cooldown and zero-change event suppression so returning from Recents with 0 MediaStore deltas no longer emits _syncEvents or reloads open folders/videos), and added a 60s cooldown guard to MainViewModel.refreshCollectionsHubMedia."
        ),
        EngineAdditionSpec(
            version = "v9.7.0",
            title = "Fixed Google Photos Ghost Backdrop, Horizontal Pager Swipe, and `People & Pets` Back Navigation (`103711.jpg`)",
            summary = "Removed the redundant thumbnail backdrop AsyncImage inside CloudMediaViewerOverlay so each cloud photo renders sharply once on solid canvas background, gated Transformable pan with canPan = { scale > 1.02f } so HorizontalPager swiping left/right across active cloud photos never gets hijacked when unzoomed, and expanded GooglePhotosHubScreen BackHandler to pop People/Albums/Date/Filter sub-views strictly one step back to Google Photos before returning to Home."
        ),
        EngineAdditionSpec(
            version = "v9.8.0",
            title = "Migrated All Remaining Video Surfaces to `TextureView` & Fixed Orientation Clipping / Controls Freeze (`103693.jpg`)",
            summary = "Added shared UniversalPlayerFactory.inflateTexturePlayerView (inflating view_glimpse_player.xml with app:surface_type=texture_view) and migrated TwoFingerPeekOverlay, AddClipsPickerScreen, VideoMakerStudioScreen, QuickSortFullScreenPreview, UnifiedSwipeMediaCard, VideoPlayerScreen, and YtStyleVideoWatchSheet so zero SurfaceView-backed PlayerViews remain across the app; fixed forced aspect-ratio modifier order and orientation-change zoom/pan resets + requestLayout() calls in VideoPlayerScreen & YtStyleVideoWatchSheet; and wrapped pointerInput gestures in try/finally cleanup with stable keys to prevent mid-press control/speed-boost freezes."
        ),
        EngineAdditionSpec(
            version = "v9.9.0",
            title = "Fixed `99%` Face Clustering Notification Hang (`103713.jpg`) & Legacy `Main.txt.cpt` Queue Leak (`103676_2.jpg`)",
            summary = "Guarded FaceClusteringEngine.clusterUnscannedImages and countRemainingUnscanned with ImageIngestionEngine.isSupportedMediaAsset + non-empty file checks, added 5,000ms per-item timeouts and NonCancellable finally block marking so unreadable/corrupted bitmaps never trap Pass 2/2 in an infinite 1/1 retry loop at 99%, added zero-progress break & COMPLETED finalization to MediaRepository.runDeepFacePassForPipeline, blocked non-media files (Main.txt.cpt) in InstantMediaSyncEngine, refreshDevicePhotoCacheFromMediaStore, and existing SQLite queue batches, wrapped category discovery in a 15s timeout, and cancelled ongoing foreground notification IDs cleanly in ScanForegroundService & ScanActionReceiver."
        ),
        EngineAdditionSpec(
            version = "v10.0.0",
            title = "Fixed Duplicate Phone Icon on Smart `Copy` Chip (`103717.jpg`) & Added Interactive Scrubbing Pill to `Burst Stack` (`103722.jpg`)",
            summary = "Refactored SmartEntityPillsBar icon resolution to dispatch by action type via SmartChipActionType (Icons.Rounded.ContentCopy for Copy/Copy Phone chips, Icons.Rounded.Call exclusively for Call chips, and Icons.Rounded.Link for Copy Link chips); and added BurstScrubberPill inside BurstComparisonSheet with animated pill dots (18dp active pill + #22C55E Best Shot dot), live floating counter chip, tactile haptic ticks, pre-warmed frames, and smooth horizontal drag/tap scrubbing synced live with ViewerScreen's HorizontalPager and thumbnail strip."
        ),
        EngineAdditionSpec(
            version = "v10.1.0",
            title = "Fixed Search Image Delete UI Freeze & Queued Animation Burst (Optimistic StateFlow + Dispatchers.IO)",
            summary = "Moved MediaStorageManager direct trash/delete calls and Room DB recycle/purge operations off the Main Thread onto Dispatchers.IO in MainViewModel and MediaRepository, added instant optimistic _items/_recycledItems/_optimisticallyRemovedIds removal (<2ms) with live filtering on searchResultMatches/searchResults and SearchResultListItem Modifier.animateItem(), and ensured clean Undo/Restore re-insertion with zero UI freezes."
        ),
        EngineAdditionSpec(
            version = "v10.2.0",
            title = "Upgraded `People & Pets` Face Circle Drag-and-Drop to Launcher-Grade Reorder & Merge",
            summary = "Relocated detectDragGesturesAfterLongPress onto the LazyVerticalGrid outer container in AllPeopleScreen so live slot swaps never drop active pointer streams, added 60fps 80dp edge auto-scroll via PeopleDragMath.computeEdgeAutoScrollDeltaPx, upgraded the detached ghost avatar overlay (zIndex 100f, 1.15x scale, 18.dp shadow, 0.25f original slot fade), and separated inner-60% Merge zone (1.12x target scale + 'Merge' badge) from outer/gap live Reorder animations."
        ),
        EngineAdditionSpec(
            version = "v10.3.0",
            title = "Added Android `MANAGE_MEDIA` Permission & `Instant Delete Without Popups` Control",
            summary = "Declared MANAGE_MEDIA in AndroidManifest.xml, added MediaStorageManager.hasManageMediaAccess, canInstantManageMedia, and createManageMediaSettingsIntent (Settings.ACTION_REQUEST_MANAGE_MEDIA) alongside unified direct ContentResolver trash/delete support in MainViewModel (eliminating repetitive 'Allow Glimpse to trash this photo?' prompts when granted, with batched createTrashRequest fallback), and exposed 1-tap 'Instant Delete Without Popups' capsules inside Scan & Library Access and Settings -> Storage & Data."
        ),
        EngineAdditionSpec(
            version = "v10.4.0",
            title = "Added Like & Share to `Memories & Stories` & Built Reusable Fanned-Stack `SmartShareBundleSheet` (`103723.jpg`)",
            summary = "Added instant Like (❤️) and Share (↗️) controls to MemoryStoryViewerModal in MemoryStoriesCarousel (wired via HomeScreen -> MainViewModel.toggleFavorite with optimistic local state), built reusable Frosted Liquid Glass SmartShareBundleSheet displaying 2-column Current Photo vs. fanned-stack Full Bundle folder preview cards (rotationZ = -8f/0f/+8f + translucent folder pocket from 103723.jpg), and wired it into Stories, BurstComparisonSheet, and Photo Viewer multi-item burst shares."
        ),
        EngineAdditionSpec(
            version = "v10.5.0",
            title = "Upgraded On-Device AI Video Watermark Eraser (`Reverse-Alpha`, `AI Inpaint`, `Micro-Crop`) & Corner Presets",
            summary = "Added selectable VideoWatermarkRemovalMode (REVERSE_ALPHA, AI_INPAINT, MICRO_CROP with 2%–5% zoom ScaleAndRotateTransformation), 1-tap WatermarkCornerPreset pills (Bottom-Right, Bottom-Left, Top-Right, Top-Left, Custom), Mask Softness (2–16px), Removal Strength (50%–100%), and Crop % sliders, live Before/After split previews across all 3 modes, cancellable Media3 Transformer export with ETA, and a Saved Clean Copy completion card featuring Play Video & Share buttons."
        )
    )

    fun exportTechnicalSpec(): String = buildString {
        appendLine("Glimpse Build $ENGINE_BUILD_NUMBER — On-Device Intelligence Architecture")
        appendLine("=".repeat(60))
        appendLine()
        appendLine("1. AI Models (${aiModels.size}):")
        aiModels.forEach { m ->
            appendLine("- ${m.name} [${m.runtimeTag}]: ${m.summary}")
        }
        appendLine()
        appendLine("2. Extraction Pipelines (${extractionPipelines.size}):")
        extractionPipelines.forEach { p ->
            appendLine("- ${p.title} (${p.pipelineChain})")
            appendLine("  ${p.explanation}")
        }
        appendLine()
        appendLine("3. Recent Engine Additions (${recentAdditions.size}):")
        recentAdditions.forEach { a ->
            appendLine("- [${a.version}] ${a.title}: ${a.summary}")
        }
    }
}
