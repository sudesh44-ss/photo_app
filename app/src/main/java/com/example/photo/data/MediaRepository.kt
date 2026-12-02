package com.example.photo.data

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.database.sqlite.SQLiteDatabase
import com.example.photo.engine.ai.AiModelManager
import com.example.photo.engine.classification.ClassificationDecision
import com.example.photo.engine.classification.ContentTypeDetector
import com.example.photo.engine.classification.IntelligenceDecisionEngine
import com.example.photo.engine.classification.PurposeDetector
import com.example.photo.engine.db.PhotoDatabaseHelper
import com.example.photo.engine.db.dao.AnalysisDao
import com.example.photo.engine.db.dao.AnalysisRecord
import com.example.photo.engine.db.dao.CategoryDao
import com.example.photo.engine.db.dao.CollectionDao
import com.example.photo.engine.db.dao.ImageEntity
import com.example.photo.engine.db.dao.ImageRecordDao
import com.example.photo.engine.db.dao.OcrDao
import com.example.photo.engine.db.dao.ProcessingStage
import com.example.photo.engine.db.dao.QueueAndCheckpointDao
import com.example.photo.engine.db.dao.QueueCounts
import com.example.photo.engine.db.dao.QueueItem
import com.example.photo.engine.db.dao.QueuePriority
import com.example.photo.engine.db.dao.QueueState
import com.example.photo.engine.db.dao.ScanCheckpoint
import com.example.photo.engine.db.dao.SearchDao
import com.example.photo.engine.discovery.DynamicCategoryDiscoveryEngine
import com.example.photo.engine.discovery.ClusteringEngine
import com.example.photo.engine.features.FeatureExtractionEngine
import com.example.photo.engine.intelligence.UnifiedImageIntelligenceEngine
import com.example.photo.engine.ingestion.DeltaSyncResult
import com.example.photo.engine.ingestion.FingerprintEngine
import com.example.photo.engine.ingestion.ImageIngestionEngine
import com.example.photo.engine.learning.AccuracyMetrics
import com.example.photo.engine.learning.AdaptiveLearningEngine
import com.example.photo.engine.learning.CategoryProvenance
import com.example.photo.engine.learning.ConfidenceLevel
import com.example.photo.engine.learning.FeedbackType
import com.example.photo.engine.learning.UserFeedbackEngine
import com.example.photo.engine.learning.UserFeedbackRecord
import com.example.photo.engine.ocr.OfflineOcrEngine
import com.example.photo.engine.ocr.OcrResult
import com.example.photo.engine.performance.PerformanceManager
import com.example.photo.engine.search.DuplicateGroup
import com.example.photo.engine.search.QueryRefinement
import com.example.photo.engine.search.SearchFilters
import com.example.photo.engine.search.SearchMatch
import com.example.photo.engine.search.SimilarImageResult
import com.example.photo.engine.search.SimilarityType
import com.example.photo.engine.search.SmartSearchEngine
import com.example.photo.engine.vault.HiddenVaultManager
import com.example.photo.engine.vault.VaultOperationResult
import com.example.photo.model.CategoryItem
import com.example.photo.model.CollectionItem
import com.example.photo.model.ScanProgressInfo
import com.example.photo.model.ScanState
import com.example.photo.model.ScreenshotItem
import com.example.photo.model.SortOrder
import com.example.photo.ui.components.ThumbnailCache
import com.example.photo.util.ThumbnailCacheManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class StorageMetrics(
    val metadataSizeBytes: Long,
    val ocrIndexSizeBytes: Long,
    val thumbnailCacheSizeBytes: Long
) {
    val formattedMetadataSize: String get() = formatBytes(metadataSizeBytes)
    val formattedOcrSize: String get() = formatBytes(ocrIndexSizeBytes)
    val formattedThumbnailSize: String get() = formatBytes(thumbnailCacheSizeBytes)

    private fun formatBytes(bytes: Long): String {
        return when {
            bytes >= 1024 * 1024 -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
            bytes >= 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            else -> "$bytes B"
        }
    }
}

data class BackupMetadata(
    val file: File,
    val sizeBytes: Long,
    val timestamp: Long,
    val formattedDate: String
)

data class AutoIndexSummary(
    val newlyIndexedImages: List<ImageEntity> = emptyList(),
    val newlyCreatedCategories: List<CategoryItem> = emptyList(),
    val updatedCategoryCounts: Map<String, Int> = emptyMap()
) {
    val hasChanges: Boolean
        get() = newlyIndexedImages.isNotEmpty() || newlyCreatedCategories.isNotEmpty()
}

data class SmartActivityBanner(
    val title: String,
    val subtitle: String,
    val categoryId: String? = null,
    val openLibrary: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
)

/**
 * Central repository providing offline screenshot intelligence, persistence via SQLite FTS5,
 * category discovery, search ranking, and settings integration.
 */
class MediaRepository(private val context: Context) {

    companion object {
        const val NEW_BADGE_DISMISS_THRESHOLD = 5

        @Volatile
        private var instance: MediaRepository? = null

        fun getInstance(context: Context): MediaRepository {
            return instance ?: synchronized(this) {
                instance ?: MediaRepository(context.applicationContext).also { instance = it }
            }
        }

        /**
         * Determines whether an image's analysis result is absent, outdated, or generated by an older engine version.
         */
        fun isAnalysisStale(dateModified: Long, analysisTimestamp: Long?, analysisVersion: String?): Boolean {
            val analysisTs = analysisTimestamp ?: return true
            if (dateModified > analysisTs) return true
            val ver = analysisVersion ?: return true
            if (!ver.contains("Unified-v2")) return true
            return false
        }

        fun isAnalysisStale(item: ScreenshotItem): Boolean =
            isAnalysisStale(item.dateModified, item.analysisTimestamp, item.analysisVersion)
    }

    // Lazy engine & DAO initializations
    val dbHelper: PhotoDatabaseHelper by lazy { PhotoDatabaseHelper.getInstance(context) }
    val db: SQLiteDatabase by lazy { dbHelper.writableDatabase }
    internal var testImageRecordDao: ImageRecordDao? = null
    internal var testCategoryDao: CategoryDao? = null
    internal var testCollectionDao: CollectionDao? = null
    private val defaultImageRecordDao: ImageRecordDao by lazy { ImageRecordDao(db) }
    private val defaultCategoryDao: CategoryDao by lazy { CategoryDao(db) }
    private val defaultCollectionDao: CollectionDao by lazy { CollectionDao(db) }

    val imageRecordDao: ImageRecordDao get() = testImageRecordDao ?: defaultImageRecordDao
    val categoryDao: CategoryDao get() = testCategoryDao ?: defaultCategoryDao
    val collectionDao: CollectionDao get() = testCollectionDao ?: defaultCollectionDao
    val ocrDao: OcrDao by lazy { OcrDao(db) }
    val queueDao: QueueAndCheckpointDao by lazy { QueueAndCheckpointDao(db) }
    val analysisDao: AnalysisDao by lazy { AnalysisDao(db) }
    val searchDao: SearchDao by lazy { SearchDao(db) }
    val userFeedbackEngine: UserFeedbackEngine by lazy { UserFeedbackEngine(db) }
    val adaptiveLearningEngine: AdaptiveLearningEngine by lazy { AdaptiveLearningEngine(db) }
    val clusteringEngine: ClusteringEngine by lazy { ClusteringEngine() }
    val smartSearchEngine: SmartSearchEngine by lazy { SmartSearchEngine(searchDao, imageRecordDao, analysisDao) }
    val dynamicCategoryDiscoveryEngine: DynamicCategoryDiscoveryEngine by lazy { DynamicCategoryDiscoveryEngine(categoryDao) }
    val featureExtractionEngine: FeatureExtractionEngine by lazy { FeatureExtractionEngine() }
    val contentTypeDetector: ContentTypeDetector by lazy { ContentTypeDetector() }
    val purposeDetector: PurposeDetector by lazy { PurposeDetector() }
    val unifiedIntelligenceEngine: UnifiedImageIntelligenceEngine by lazy { UnifiedImageIntelligenceEngine() }
    val intelligenceDecisionEngine: IntelligenceDecisionEngine by lazy { IntelligenceDecisionEngine(unifiedEngine = unifiedIntelligenceEngine) }
    val performanceManager: PerformanceManager by lazy { PerformanceManager(context) }
    val offlineOcrEngine: OfflineOcrEngine by lazy { OfflineOcrEngine(ocrDao) }
    val aiModelManager: AiModelManager by lazy { AiModelManager(context) }
    val hiddenVaultManager: HiddenVaultManager by lazy { HiddenVaultManager(context, imageRecordDao) }
    val userPreferencesRepository: UserPreferencesRepository by lazy { UserPreferencesRepository.getInstance(context) }

    private val _isInitialLoadComplete = MutableStateFlow(false)
    val isInitialLoadComplete: StateFlow<Boolean> = _isInitialLoadComplete.asStateFlow()

    private val _hasCompletedInitialScan = MutableStateFlow(false)
    val hasCompletedInitialScan: StateFlow<Boolean> = _hasCompletedInitialScan.asStateFlow()

    private val _totalIndexedCount = MutableStateFlow(0)
    val totalIndexedCount: StateFlow<Int> = _totalIndexedCount.asStateFlow()

    suspend fun markInitialScanCompleted() {
        @Suppress("SENSELESS_COMPARISON")
        if (_hasCompletedInitialScan != null) {
            _hasCompletedInitialScan.value = true
        }
        try {
            userPreferencesRepository.setHasCompletedInitialScan(true)
        } catch (_: Exception) {}
    }

    private fun markInitialScanCompletedAsync() {
        @Suppress("SENSELESS_COMPARISON")
        if (_hasCompletedInitialScan != null) {
            _hasCompletedInitialScan.value = true
        }
        CoroutineScope(Dispatchers.IO).launch {
            try {
                userPreferencesRepository.setHasCompletedInitialScan(true)
            } catch (_: Exception) {}
        }
    }

    private val _items = MutableStateFlow<List<ScreenshotItem>>(emptyList())
    val items: StateFlow<List<ScreenshotItem>> = _items.asStateFlow()

    private val _recycledItems = MutableStateFlow<List<ScreenshotItem>>(emptyList())
    val recycledItems: StateFlow<List<ScreenshotItem>> = _recycledItems.asStateFlow()

    private val _hiddenItems = MutableStateFlow<List<ScreenshotItem>>(emptyList())
    val hiddenItems: StateFlow<List<ScreenshotItem>> = _hiddenItems.asStateFlow()

    private val _categories = MutableStateFlow<List<CategoryItem>>(emptyList())
    val categories: StateFlow<List<CategoryItem>> = _categories.asStateFlow()

    private val _hiddenCategories = MutableStateFlow<List<CategoryItem>>(emptyList())
    val hiddenCategories: StateFlow<List<CategoryItem>> = _hiddenCategories.asStateFlow()

    // Optimistic instant UI update tracking flows (<16ms)
    private val _pendingHiddenIds = MutableStateFlow<Set<Long>>(emptySet())
    val pendingHiddenIds: StateFlow<Set<Long>> = _pendingHiddenIds.asStateFlow()

    private val _pendingHiddenCategoryIds = MutableStateFlow<Set<String>>(emptySet())
    val pendingHiddenCategoryIds: StateFlow<Set<String>> = _pendingHiddenCategoryIds.asStateFlow()

    private val _pendingUnhiddenIds = MutableStateFlow<Set<Long>>(emptySet())
    val pendingUnhiddenIds: StateFlow<Set<Long>> = _pendingUnhiddenIds.asStateFlow()

    private val _pendingUnhiddenCategoryIds = MutableStateFlow<Set<String>>(emptySet())
    val pendingUnhiddenCategoryIds: StateFlow<Set<String>> = _pendingUnhiddenCategoryIds.asStateFlow()

    private val _collections = MutableStateFlow<List<CollectionItem>>(listOf(
        CollectionItem(
            id = "col_favorites",
            name = "Favorites",
            description = "Your favorite screenshots",
            isAuto = true,
            isFavoriteCollection = true
        ),
        CollectionItem(
            id = "col_saved",
            name = "Saved Items",
            description = "Items bookmarked for later",
            isAuto = true,
            isSavedCollection = true
        ),
        CollectionItem(
            id = "col_tagged",
            name = "Tagged",
            description = "Photos with custom tags",
            isAuto = true,
            isTaggedCollection = true
        )
    ))
    val collections: StateFlow<List<CollectionItem>> = _collections.asStateFlow()

    val taggedImages: Flow<List<ScreenshotItem>> = items.map { list ->
        list.filter { !it.isRecycled && !it.isHidden && it.tags.isNotEmpty() }
    }
    val taggedImagesCount: Flow<Int> = taggedImages.map { it.size }

    private val _allTagsCache = mutableSetOf<String>()
    private val _allExistingTags = MutableStateFlow<List<String>>(emptyList())
    val allExistingTags: StateFlow<List<String>> = _allExistingTags.asStateFlow()

    fun updateAllExistingTags() {
        val set = mutableSetOf<String>()
        _items.value.forEach { item ->
            set.addAll(item.tags)
        }
        synchronized(_allTagsCache) {
            set.addAll(_allTagsCache)
        }
        _allExistingTags.value = set.filter { it.isNotBlank() }.sorted()
    }

    private val _hiddenCollections = MutableStateFlow<List<CollectionItem>>(emptyList())
    val hiddenCollections: StateFlow<List<CollectionItem>> = _hiddenCollections.asStateFlow()

    private val _scanProgress = MutableStateFlow(ScanProgressInfo())
    val scanProgress: StateFlow<ScanProgressInfo> = _scanProgress.asStateFlow()

    private val _isPaused = MutableStateFlow(false)
    val isPaused: StateFlow<Boolean> = _isPaused.asStateFlow()

    private val _latestActivityBanner = MutableStateFlow<SmartActivityBanner?>(null)
    val latestActivityBanner: StateFlow<SmartActivityBanner?> = _latestActivityBanner.asStateFlow()

    private val autoIndexMutex = Mutex()

    fun dismissActivityBanner() {
        _latestActivityBanner.value = null
    }

    fun setScanProgress(progress: ScanProgressInfo) {
        _scanProgress.value = progress
    }

    fun reloadItemsAndRecycleBin() {
        val active = try { imageRecordDao.getAllActiveImages() } catch (_: Exception) { emptyList() }
        val recycled = try { imageRecordDao.getAllRecycledImages() } catch (_: Exception) { emptyList() }
        val hidden = try { imageRecordDao.getAllHiddenImages() } catch (_: Exception) { emptyList() }
        _items.value = active
        _recycledItems.value = recycled
        _hiddenItems.value = hidden
        @Suppress("SENSELESS_COMPARISON")
        if (_totalIndexedCount != null) {
            _totalIndexedCount.value = active.size + recycled.size + hidden.size
        }
        if (active.isNotEmpty() || recycled.isNotEmpty() || hidden.isNotEmpty()) {
            markInitialScanCompletedAsync()
        }
        recalculateCollectionCounts()
        updateAllExistingTags()
        prewarmMissingThumbnails()
    }

    @Volatile
    private var prewarmJob: Job? = null

    fun pregenerateMissingThumbnails() = prewarmMissingThumbnails()

    @Volatile
    private var ftsSyncJob: Job? = null

    fun ensureFtsIndexedAsync() {
        if (ftsSyncJob?.isActive == true) return
        ftsSyncJob = CoroutineScope(Dispatchers.IO).launch {
            try {
                searchDao.ensureFtsIndexed()
            } catch (_: Exception) {}
        }
    }

    /**
     * Background thumbnail backfill using bounded 4-thread I/O parallelism.
     * Prioritizes newest images first (`ORDER BY date_added DESC`) and commits in batches of 50.
     */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    fun prewarmMissingThumbnails() {
        if (prewarmJob?.isActive == true) return
        prewarmJob = CoroutineScope(Dispatchers.IO).launch {
            try {
                ensureFtsIndexedAsync()

                val thumbManager = ThumbnailCacheManager.getInstance(context)
                val missing = imageRecordDao.getImagesMissingThumbnails(limit = 10_000)
                android.util.Log.i("ThumbnailBackfill", "Missing persistent thumbnails query returned ${missing.size} items")
                if (missing.isEmpty()) return@launch
                val workerDispatcher = Dispatchers.IO.limitedParallelism(4)
                val startMs = System.currentTimeMillis()
                var generatedTotal = 0
                val allUpdatedMap = mutableMapOf<Long, ImageRecordDao.ThumbnailCacheUpdate>()

                for (batch in missing.chunked(50)) {
                    val batchUpdates = kotlinx.coroutines.coroutineScope {
                        batch.map { item ->
                            async(workerDispatcher) {
                                val generatedPath = thumbManager.ensureThumbnail(
                                    id = item.id,
                                    uri = item.uri,
                                    filePath = item.filePath,
                                    isHidden = item.isHidden,
                                    vaultFilePath = item.vaultFilePath,
                                    cachedSourceModified = item.cachedSourceModified,
                                    cachedSourceSize = item.cachedSourceSize,
                                    currentModified = item.dateModified,
                                    currentSize = item.sizeBytes
                                )
                                if (generatedPath != null) {
                                    ImageRecordDao.ThumbnailCacheUpdate(
                                        id = item.id,
                                        thumbnailPath = generatedPath,
                                        cachedSourceModified = item.dateModified,
                                        cachedSourceSize = item.sizeBytes
                                    )
                                } else {
                                    null
                                }
                            }
                        }.awaitAll().filterNotNull()
                    }

                    if (batchUpdates.isNotEmpty()) {
                        imageRecordDao.batchUpdateThumbnailCacheInfo(batchUpdates)
                        generatedTotal += batchUpdates.size
                        for (upd in batchUpdates) {
                            allUpdatedMap[upd.id] = upd
                        }
                    }
                }

                // Single consolidated StateFlow update once backfill finishes (prevents 120+ UI recompositions during scroll)
                if (allUpdatedMap.isNotEmpty()) {
                    _items.update { list ->
                        var changed = false
                        val mapped = list.map { existing ->
                            val upd = allUpdatedMap[existing.id]
                            if (upd != null) {
                                changed = true
                                existing.copy(
                                    thumbnailPath = upd.thumbnailPath,
                                    cachedSourceModified = upd.cachedSourceModified,
                                    cachedSourceSize = upd.cachedSourceSize
                                )
                            } else existing
                        }
                        if (changed) mapped else list
                    }
                }
                android.util.Log.i(
                    "ThumbnailBackfill",
                    "Prewarmed $generatedTotal/${missing.size} missing thumbnails in ${System.currentTimeMillis() - startMs}ms"
                )
            } catch (e: Exception) {
                android.util.Log.e("ThumbnailBackfill", "Prewarm failed", e)
            }
        }
    }

    init {
        // Two-phase startup strictly on Dispatchers.IO:
        // Phase 1 loads only Home essentials (onboarding flag, total count, categories, and newest 40 active items)
        // in parallel with DataStore so Splash -> Home transitions cleanly without flashing onboarding.
        // Phase 2 runs shortly after first frame to hydrate the full library, collections, tags, and thumbnails.
        CoroutineScope(Dispatchers.IO).launch {
            val initStartMs = System.currentTimeMillis()
            try {
                val scannedBeforeDeferred = async(Dispatchers.IO) {
                    try {
                        userPreferencesRepository.getHasCompletedInitialScan()
                    } catch (_: Exception) {
                        false
                    }
                }

                val totalCount = try { imageRecordDao.getTotalImageCount() } catch (_: Throwable) { 0 }
                val persistedCategories = try { categoryDao.getAllCategories() } catch (_: Throwable) { emptyList() }
                val initialHomeImages = if (totalCount > 0) {
                    try { imageRecordDao.getInitialHomeActiveImages(limit = 20) } catch (_: Throwable) { emptyList() }
                } else {
                    emptyList()
                }

                var scannedBefore = scannedBeforeDeferred.await()
                if (!scannedBefore && (totalCount > 0 || try {
                        AppPreferences(context).loadLastScanProgress()?.state == ScanState.COMPLETED
                    } catch (_: Throwable) { false })
                ) {
                    scannedBefore = true
                    markInitialScanCompletedAsync()
                }

                _categories.value = persistedCategories
                if (initialHomeImages.isNotEmpty()) {
                    _items.value = initialHomeImages
                }
                _hasCompletedInitialScan.value = scannedBefore
                _totalIndexedCount.value = totalCount
                _isInitialLoadComplete.value = true

                val phase1Ms = System.currentTimeMillis() - initStartMs
                android.util.Log.i(
                    "StartupPerf",
                    "Phase 1 initial snapshot ready in ${phase1Ms}ms (total=$totalCount, slice=${initialHomeImages.size}, scannedBefore=$scannedBefore)"
                )

                // Let first Compose frame & SplashScreen exit settle before heavy full-library SQLite/disk I/O
                delay(450L)

                val persistedCollections = try { collectionDao.getAllCollections() } catch (_: Throwable) { emptyList() }
                if (persistedCollections.isNotEmpty()) {
                    val hasTagged = persistedCollections.any { it.id == "col_tagged" }
                    _collections.value = if (!hasTagged) {
                        val defaultTagged = CollectionItem(
                            id = "col_tagged",
                            name = "Tagged",
                            description = "Photos with custom tags",
                            isAuto = true,
                            isTaggedCollection = true
                        )
                        persistedCollections + defaultTagged
                    } else {
                        persistedCollections
                    }
                }

                val persistedHiddenCategories = categoryDao.getHiddenCategories()
                _hiddenCategories.value = persistedHiddenCategories
                val persistedHiddenCollections = collectionDao.getHiddenCollections()
                _hiddenCollections.value = persistedHiddenCollections

                val activeImages = imageRecordDao.getAllActiveImages()
                if (activeImages.isNotEmpty() || _items.value.isNotEmpty()) {
                    _items.value = activeImages
                }
                val recycledImages = imageRecordDao.getAllRecycledImages()
                if (recycledImages.isNotEmpty()) {
                    _recycledItems.value = recycledImages
                }
                val hiddenImages = imageRecordDao.getAllHiddenImages()
                if (hiddenImages.isNotEmpty()) {
                    _hiddenItems.value = hiddenImages
                }

                _totalIndexedCount.value = maxOf(totalCount, activeImages.size + recycledImages.size + hiddenImages.size)
                if (activeImages.isNotEmpty() || recycledImages.isNotEmpty() || hiddenImages.isNotEmpty()) {
                    if (!_hasCompletedInitialScan.value) {
                        markInitialScanCompleted()
                    }
                }

                recalculateCollectionCounts()
                updateAllExistingTags()

                try {
                    val dbTags = analysisDao.getAllUniqueTags()
                    synchronized(_allTagsCache) {
                        _allTagsCache.addAll(dbTags)
                    }
                    updateAllExistingTags()
                } catch (_: Exception) {}

                val phase2Ms = System.currentTimeMillis() - initStartMs
                android.util.Log.i(
                    "StartupPerf",
                    "Phase 2 full hydrate finished in ${phase2Ms}ms (active=${activeImages.size})"
                )

                prewarmMissingThumbnails()
            } catch (t: Throwable) {
                android.util.Log.e("MediaRepository", "Background init failed", t)
            } finally {
                _isInitialLoadComplete.value = true
            }
        }
    }

    /**
     * Lightweight background MediaStore delta sync: skips unchanged images completely,
     * indexes new images, refreshes modified thumbnails, and cleans up deleted items.
     */
    suspend fun syncLibraryDelta(
        includeNonScreenshots: Boolean = false
    ): DeltaSyncResult = withContext(Dispatchers.IO) {
        try {
            val ingestionEngine = ImageIngestionEngine(
                context = context,
                imageRecordDao = imageRecordDao,
                queueDao = queueDao,
                isPausedProvider = { _isPaused.value }
            )
            val delta = ingestionEngine.syncDelta(
                includeNonScreenshots = includeNonScreenshots,
                emitProgress = false
            )
            if (delta.hasChanges) {
                reloadItemsAndRecycleBin()
                recalculateCategoryCounts()
                checkAndClearEligibleNewBadges()
            } else {
                prewarmMissingThumbnails()
            }
            delta
        } catch (_: Exception) {
            DeltaSyncResult()
        }
    }

    /**
     * Runs incremental delta scan + thumbnail warm + intelligence classification + category discovery diff,
     * updating [latestActivityBanner] and returning an [AutoIndexSummary] for system notification dispatch.
     */
    suspend fun runIncrementalAutoIndex(
        includeNonScreenshots: Boolean = false,
        analysisMode: String = "Balanced"
    ): AutoIndexSummary = withContext(Dispatchers.IO) {
        autoIndexMutex.withLock {
            try {
                val beforeCategoryIds = try {
                    categoryDao.getAllCategories().map { it.id }.toSet()
                } catch (_: Exception) {
                    _categories.value.map { it.id }.toSet()
                }

                val delta = syncLibraryDelta(includeNonScreenshots = includeNonScreenshots)
                if (delta.newImages.isNotEmpty() || delta.modifiedCount > 0 || queueDao.getQueueCounts().activeCount > 0) {
                    analyzePendingScreenshots(analysisMode = analysisMode)
                    if (delta.newImages.isNotEmpty()) {
                        prewarmMissingThumbnails()
                    }
                }

                val afterCategories = try {
                    categoryDao.getAllCategories()
                } catch (_: Exception) {
                    _categories.value
                }
                val categoryById = afterCategories.associateBy { it.id }
                val newlyCreatedCategories = afterCategories.filter {
                    !it.isHidden && it.id !in beforeCategoryIds && it.imageCount > 0
                }

                val newIds = delta.newImages.map { it.id }.toSet()
                val updatedCategoryCounts = linkedMapOf<String, Int>()
                if (newIds.isNotEmpty()) {
                    val newItems = _items.value.filter { it.id in newIds && !it.isHidden && !it.isRecycled }
                    for (item in newItems) {
                        val cat = item.categoryId?.let { categoryById[it] }
                        if (cat != null && !cat.isHidden) {
                            updatedCategoryCounts[cat.name] = (updatedCategoryCounts[cat.name] ?: 0) + 1
                        }
                    }
                }

                if (newlyCreatedCategories.isNotEmpty()) {
                    val topCat = newlyCreatedCategories.maxByOrNull { it.imageCount } ?: newlyCreatedCategories.first()
                    val plural = if (topCat.imageCount == 1) "" else "s"
                    _latestActivityBanner.value = SmartActivityBanner(
                        title = "New Category Discovered",
                        subtitle = "Created \"${topCat.name}\" with ${topCat.imageCount} screenshot$plural",
                        categoryId = topCat.id
                    )
                } else if (delta.newImages.isNotEmpty()) {
                    val (title, body) = com.example.photo.engine.service.NotificationHelper.formatOrganizedSummary(
                        newlyIndexedCount = delta.newImages.size,
                        updatedCategoryCounts = updatedCategoryCounts
                    )
                    _latestActivityBanner.value = SmartActivityBanner(
                        title = title,
                        subtitle = body,
                        openLibrary = true
                    )
                }

                AutoIndexSummary(
                    newlyIndexedImages = delta.newImages,
                    newlyCreatedCategories = newlyCreatedCategories,
                    updatedCategoryCounts = updatedCategoryCounts
                )
            } catch (e: Exception) {
                android.util.Log.e("MediaRepository", "runIncrementalAutoIndex failed", e)
                AutoIndexSummary()
            }
        }
    }

    /**
     * Scans real screenshots/images from the device MediaStore respecting preferences.
     */
    suspend fun scanDeviceImages(
        includeNonScreenshots: Boolean = false,
        onProgressUpdate: ((ScanProgressInfo) -> Unit)? = null
    ) = withContext(Dispatchers.IO) {
        _scanProgress.value = ScanProgressInfo(
            state = ScanState.DISCOVERING,
            phase = com.example.photo.model.ScanPhase.DISCOVERING_IMAGES,
            statusMessage = "Accessing device media store..."
        )

        try {
            val ingestionEngine = ImageIngestionEngine(
                context = context,
                imageRecordDao = imageRecordDao,
                queueDao = queueDao,
                isPausedProvider = { _isPaused.value }
            )
            val delta = ingestionEngine.syncDelta(
                includeNonScreenshots = includeNonScreenshots,
                emitProgress = true,
                onProgress = { progress ->
                    _scanProgress.value = progress
                    onProgressUpdate?.invoke(progress)
                }
            )

            // Reload only when delta sync found changes or memory list is empty
            if (delta.hasChanges || _items.value.isEmpty()) {
                reloadItemsAndRecycleBin()
                recalculateCategoryCounts()
                checkAndClearEligibleNewBadges()
            }
            val active = _items.value

            val finalState = if (active.isEmpty()) {
                ScanProgressInfo(
                    state = ScanState.NO_IMAGES_FOUND,
                    totalDiscovered = 0,
                    statusMessage = "No screenshots found in device storage"
                )
            } else {
                ScanProgressInfo(
                    state = ScanState.COMPLETED,
                    totalDiscovered = active.size,
                    imagesProcessed = active.size,
                    pendingAnalysis = active.count { it.analysisTimestamp == null },
                    statusMessage = "Scan completed (${active.size} images indexed)"
                )
            }
            if (finalState.state == ScanState.COMPLETED || finalState.state == ScanState.NO_IMAGES_FOUND) {
                markInitialScanCompleted()
            }
            _scanProgress.value = finalState
            onProgressUpdate?.invoke(finalState)
        } catch (e: SecurityException) {
            val errState = ScanProgressInfo(
                state = ScanState.PERMISSION_MISSING,
                statusMessage = "Media permission required",
                errorMessage = e.localizedMessage
            )
            _scanProgress.value = errState
            onProgressUpdate?.invoke(errState)
        } catch (e: Exception) {
            val errState = ScanProgressInfo(
                state = ScanState.FAILED,
                statusMessage = "Failed to scan device images",
                errorMessage = e.localizedMessage
            )
            _scanProgress.value = errState
            onProgressUpdate?.invoke(errState)
        }
    }

    /**
     * Determines whether an image's analysis result is absent, outdated, or generated by an older engine version.
     */
    fun isAnalysisStale(item: ScreenshotItem): Boolean = Companion.isAnalysisStale(item)

    /**
     * Executes the Phase 3 intelligence pipeline on pending screenshots using the persistent queue:
     * Validation -> OCR -> Feature Extraction -> Content Type & Purpose -> Primary Vision AI -> Multi-signal Fusion -> Category Discovery -> Search Indexing.
     */
    suspend fun analyzePendingScreenshots(
        analysisMode: String = "Balanced",
        onProgress: ((Int, Int) -> Unit)? = null
    ) = withContext(Dispatchers.IO) {
        // Step 1: Recover any stale tasks from previous crashes/interrupted runs
        queueDao.resetStaleProcessing(timeoutMs = 60_000L)

        // Step 2: Ensure any unanalyzed items in active library are enqueued
        val unanalyzedItems = _items.value.filter { isAnalysisStale(it) }
        if (unanalyzedItems.isNotEmpty()) {
            val queueItems = unanalyzedItems.map {
                QueueItem(
                    imageId = it.id,
                    uriString = it.uri.toString(),
                    priority = QueuePriority.NORMAL,
                    state = QueueState.PENDING
                )
            }
            queueDao.enqueueBatch(queueItems, forceReenqueue = false)
        }

        var counts = queueDao.getQueueCounts()
        if (counts.activeCount == 0) return@withContext

        val resourceState = performanceManager.checkResourceState()
        val initialPolicy = performanceManager.determinePolicy(
            resourceState = resourceState,
            configuredAnalysisMode = analysisMode
        )

        if (initialPolicy.shouldPauseAnalysis) {
            _scanProgress.value = _scanProgress.value.copy(
                state = ScanState.PAUSED,
                statusMessage = initialPolicy.pauseReason ?: "Analysis paused"
            )
            return@withContext
        }

        val decisions = mutableListOf<ClassificationDecision>()
        var analyzedInThisSession = 0

        while (!_isPaused.value && _scanProgress.value.state != ScanState.CANCELLED) {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()

            // Fetch next eligible batch according to priority
            val batch = queueDao.getNextPendingItems(limit = initialPolicy.batchSize.coerceAtLeast(1))
            if (batch.isEmpty()) {
                break
            }

            for (queueItem in batch) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                while (_isPaused.value) {
                    kotlinx.coroutines.delay(300)
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                }

                if (_scanProgress.value.state == ScanState.CANCELLED) {
                    queueDao.markCancelled(queueItem.imageId)
                    break
                }

                val item = _items.value.find { it.id == queueItem.imageId }
                    ?: imageRecordDao.getImageById(queueItem.imageId)

                if (item == null) {
                    queueDao.markSkipped(queueItem.imageId, "Item not found in library")
                    continue
                }

                queueDao.markProcessing(queueItem.imageId, ProcessingStage.VALIDATION)
                var bitmap: Bitmap? = null

                try {
                    bitmap = loadBitmapFromUri(item.uri)

                    // Step 1: Bundled ML Kit OCR
                    queueDao.updateStage(queueItem.imageId, ProcessingStage.OCR)
                    _scanProgress.value = _scanProgress.value.copy(
                        phase = com.example.photo.model.ScanPhase.OCR_PROCESSING,
                        currentFileName = item.filename
                    )
                    val ocrResult = if (bitmap != null) {
                        offlineOcrEngine.processImage(bitmap, item.id)
                    } else {
                        OcrResult(item.id, item.ocrText ?: "", item.ocrText ?: "", "latin", 0.5f, 0.5f, 0, 0, 0)
                    }

                    // Step 2: Feature extraction
                    val features = featureExtractionEngine.extractFeatures(
                        imageId = item.id,
                        ocrResult = ocrResult,
                        width = item.width,
                        height = item.height,
                        dateAddedTimestamp = item.dateAdded
                    )

                    // Step 3: Content Type & Purpose Detection
                    _scanProgress.value = _scanProgress.value.copy(
                        phase = com.example.photo.model.ScanPhase.CLASSIFICATION
                    )
                    val contentTypeResult = contentTypeDetector.detectContentType(features, ocrResult.rawText)
                    val purposeResult = purposeDetector.detectPurpose(features, contentTypeResult, ocrResult.rawText)

                    // Step 4: Primary Vision Model embedding (MobileCLIP TFLite / LiteRT)
                    queueDao.updateStage(queueItem.imageId, ProcessingStage.VISION_AI)
                    _scanProgress.value = _scanProgress.value.copy(
                        phase = com.example.photo.model.ScanPhase.AI_IMAGE_ANALYSIS
                    )
                    val visualEmbedding = if (bitmap != null && initialPolicy.allowDeepVisualAi) {
                        aiModelManager.generateEmbedding(bitmap)
                    } else {
                        null
                    }
                    if (visualEmbedding != null) {
                        analysisDao.saveEmbedding(item.id, visualEmbedding)
                    }

                    // Step 5: User feedback check
                    val userFeedbackCat = try {
                        userFeedbackEngine.getCorrectedCategory(item.id)
                    } catch (_: Exception) {
                        null
                    }

                    // Step 6: Unified Image Intelligence Analysis
                    queueDao.updateStage(queueItem.imageId, ProcessingStage.UNIFIED_INTELLIGENCE)
                    val activeModelVersion = if (visualEmbedding != null) {
                        "${aiModelManager.adapter.modelName}-v1"
                    } else {
                        "OCR-ONLY"
                    }

                    val learnedBoosts = try {
                        adaptiveLearningEngine.getLearnedConceptBoosts(features.keywords)
                    } catch (_: Exception) {
                        emptyMap()
                    }

                    val understanding = unifiedIntelligenceEngine.analyze(
                        imageId = item.id,
                        bitmap = bitmap,
                        ocrResult = ocrResult,
                        features = features,
                        visualEmbedding = visualEmbedding,
                        modelVersion = activeModelVersion,
                        userCorrectionCategory = userFeedbackCat,
                        existingLibraryCategories = _categories.value.map { it.name },
                        learnedConceptBoosts = learnedBoosts
                    )
                    val decision = unifiedIntelligenceEngine.toClassificationDecision(understanding)

                    // Step 7: Persist Analysis Metadata & sync SQLite FTS5 table
                    queueDao.updateStage(queueItem.imageId, ProcessingStage.SEARCH_INDEXING)
                    _scanProgress.value = _scanProgress.value.copy(
                        phase = com.example.photo.model.ScanPhase.SEARCH_INDEXING
                    )
                    val fullModelVersion = "Unified-v2:$activeModelVersion"
                    analysisDao.saveAnalysisResult(
                        AnalysisRecord(
                            imageId = item.id,
                            aiTitle = "${understanding.primaryConcept.name} • ${understanding.mainTopic}",
                            aiDescription = understanding.summary,
                            topic = understanding.mainTopic,
                            subtopic = understanding.subtopic,
                            contentType = understanding.structuralType.structuralType.displayName,
                            purpose = understanding.detectedPurpose,
                            sourcePlatform = features.entities.domains.firstOrNull(),
                            tags = understanding.tags,
                            concepts = understanding.allRankedConcepts.map { it.name },
                            confidence = understanding.confidence,
                            confidenceLevel = understanding.confidenceLevel,
                            uncertaintyReasons = understanding.uncertaintyReasons,
                            explanation = understanding.explanation,
                            modelVersion = fullModelVersion,
                            analyzedAt = System.currentTimeMillis(),
                            understandingJson = understanding.toJson()
                        )
                    )

                    // Update image status to ANALYZED in images table
                    imageRecordDao.markImageAnalyzed(item.id, fullModelVersion)

                    // Step 8: Mark completed in persistent queue
                    queueDao.markCompleted(queueItem.imageId)
                    decisions.add(decision)
                    analyzedInThisSession++
                } catch (e: kotlinx.coroutines.CancellationException) {
                    queueDao.markCancelled(queueItem.imageId)
                    throw e
                } catch (e: Exception) {
                    android.util.Log.e("MediaRepository", "Failed analyzing screenshot ${item.id}", e)
                    queueDao.markFailed(queueItem.imageId, e.localizedMessage ?: "Unknown error", canRetry = true)
                } finally {
                    try {
                        bitmap?.recycle()
                    } catch (_: Exception) {}
                }

                // Update real progress reporting
                val currentCounts = queueDao.getQueueCounts()
                val totalItems = _items.value.size
                _scanProgress.value = _scanProgress.value.copy(
                    state = ScanState.RUNNING,
                    phase = com.example.photo.model.ScanPhase.AI_IMAGE_ANALYSIS,
                    totalDiscovered = totalItems,
                    imagesProcessed = currentCounts.completed,
                    pendingAnalysis = currentCounts.activeCount,
                    failedImages = currentCounts.failed,
                    currentFileName = item.filename,
                    statusMessage = "Analyzing intelligence (${currentCounts.completed} completed, ${currentCounts.activeCount} remaining)..."
                )
                onProgress?.invoke(currentCounts.completed, totalItems)

                // Dynamic resource throttling check every 10 images
                if (analyzedInThisSession % 10 == 0) {
                    val currentResource = performanceManager.checkResourceState()
                    val dynamicPolicy = performanceManager.determinePolicy(
                        resourceState = currentResource,
                        configuredAnalysisMode = analysisMode
                    )
                    if (dynamicPolicy.shouldPauseAnalysis) {
                        _isPaused.value = true
                        _scanProgress.value = _scanProgress.value.copy(
                            state = ScanState.PAUSED,
                            statusMessage = dynamicPolicy.pauseReason ?: "Paused due to device battery/thermal conditions"
                        )
                    }
                }
            }
        }

        // Step 8: Dynamic Category Discovery
        _scanProgress.value = _scanProgress.value.copy(
            phase = com.example.photo.model.ScanPhase.CATEGORY_DISCOVERY,
            statusMessage = "Discovering dynamic categories..."
        )
        val allDbCategories = try { categoryDao.getAllCategories() } catch (_: Exception) { _categories.value }
        val allDecisions = mutableListOf<ClassificationDecision>()
        allDecisions.addAll(decisions)
        val analyzedIds = decisions.map { it.imageId }.toSet()
        val existingAnalyzed = _items.value.filter { it.id !in analyzedIds && it.analysisTimestamp != null && !it.topic.isNullOrBlank() }
        for (existing in existingAnalyzed) {
            val catName = existing.topic ?: existing.categoryId?.removePrefix("cat_ai_")?.removePrefix("cat_user_")?.removePrefix("cat_")?.replace("_", " ")?.replaceFirstChar { if (it.isLowerCase()) it.titlecase(java.util.Locale.ROOT) else it.toString() } ?: "Unsorted"
            allDecisions.add(
                ClassificationDecision(
                    imageId = existing.id,
                    primaryCategory = catName,
                    secondaryCategories = existing.relatedConcepts,
                    mainTopic = existing.topic ?: "",
                    subtopic = existing.subtopic,
                    contentType = existing.contentType ?: "",
                    purpose = existing.purpose,
                    tags = existing.tags,
                    confidence = existing.confidence ?: 0.8f,
                    needsReview = false,
                    evidenceList = emptyList(),
                    summary = existing.aiDescription ?: ""
                )
            )
        }
        val discoveryResult = dynamicCategoryDiscoveryEngine.discoverCategories(allDecisions, allDbCategories)

        // Step 9: Finalizing - Reload data from SQLite
        _scanProgress.value = _scanProgress.value.copy(
            phase = com.example.photo.model.ScanPhase.FINALIZING,
            statusMessage = "Finalizing library index..."
        )
        _categories.value = categoryDao.getAllCategories()
        reloadItemsAndRecycleBin()
        recalculateCategoryCounts()
        checkAndClearEligibleNewBadges()
        try {
            searchDao.ensureFtsIndexed(forceRebuild = true)
        } catch (_: Exception) {}

        val finalCounts = queueDao.getQueueCounts()
        _scanProgress.value = ScanProgressInfo(
            state = ScanState.COMPLETED,
            phase = com.example.photo.model.ScanPhase.IDLE,
            totalDiscovered = _items.value.size,
            imagesProcessed = finalCounts.completed,
            pendingAnalysis = finalCounts.activeCount,
            failedImages = finalCounts.failed,
            statusMessage = "Analysis complete (${discoveryResult.discoveredCategories.size} categories active, ${finalCounts.completed} analyzed)"
        )
    }

    private fun loadBitmapFromUri(uri: Uri, maxWidth: Int = 1080): Bitmap? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeStream(stream, null, options)
                var sampleSize = 1
                while (options.outWidth / sampleSize > maxWidth || options.outHeight / sampleSize > maxWidth) {
                    sampleSize *= 2
                }
                context.contentResolver.openInputStream(uri)?.use { secondStream ->
                    val decodeOptions = BitmapFactory.Options().apply {
                        inSampleSize = sampleSize
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    BitmapFactory.decodeStream(secondStream, null, decodeOptions)
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    fun pauseScan() {
        _isPaused.value = true
        try {
            queueDao.pauseAllActive()
        } catch (_: Exception) {}
        _scanProgress.value = _scanProgress.value.copy(
            state = ScanState.PAUSED,
            statusMessage = "Scan paused"
        )
    }

    fun resumeScan() {
        _isPaused.value = false
        _scanProgress.value = _scanProgress.value.copy(
            state = ScanState.RUNNING,
            statusMessage = "Resuming scan..."
        )
    }

    fun cancelScan() {
        _isPaused.value = false
        try {
            queueDao.cancelAllActive()
        } catch (_: Exception) {}
        val counts = try { queueDao.getQueueCounts() } catch (_: Exception) { null }
        _scanProgress.value = ScanProgressInfo(
            state = ScanState.CANCELLED,
            phase = com.example.photo.model.ScanPhase.IDLE,
            totalDiscovered = _items.value.size,
            imagesProcessed = counts?.completed ?: _items.value.count { it.analysisTimestamp != null },
            pendingAnalysis = 0,
            failedImages = counts?.failed ?: 0,
            statusMessage = "Scan cancelled"
        )
    }

    fun toggleFavorite(id: Long) {
        val current = _items.value.find { it.id == id }?.isFavorite ?: false
        val newFav = !current
        try {
            imageRecordDao.setFavorite(id, newFav)
        } catch (_: Exception) {}

        _items.value = _items.value.map { item ->
            if (item.id == id) item.copy(isFavorite = newFav) else item
        }
    }

    fun setFavorite(id: Long, favorite: Boolean) {
        try {
            imageRecordDao.setFavorite(id, favorite)
        } catch (_: Exception) {}

        _items.value = _items.value.map { item ->
            if (item.id == id) item.copy(isFavorite = favorite) else item
        }
    }

    fun moveToRecycleBin(ids: Set<Long>) {
        try {
            imageRecordDao.moveToRecycleBin(ids)
        } catch (_: Exception) {}

        reloadItemsAndRecycleBin()
    }

    fun restoreFromRecycleBin(ids: Set<Long>) {
        try {
            imageRecordDao.restoreFromRecycleBin(ids)
        } catch (_: Exception) {}

        reloadItemsAndRecycleBin()
        recalculateCategoryCounts()
        checkAndClearEligibleNewBadges()
    }

    fun permanentlyDelete(ids: Set<Long>) {
        try {
            imageRecordDao.permanentlyDelete(ids)
            ThumbnailCacheManager.getInstance(context).onImagesDeleted(ids)
        } catch (_: Exception) {}

        reloadItemsAndRecycleBin()
    }

    fun emptyRecycleBin() {
        try {
            val recycledIds = try {
                imageRecordDao.getRecycledExistingIds()
            } catch (_: Exception) {
                _recycledItems.value.map { it.id }.toSet()
            }
            imageRecordDao.emptyRecycleBin()
            ThumbnailCacheManager.getInstance(context).onImagesDeleted(recycledIds)
        } catch (_: Exception) {}

        reloadItemsAndRecycleBin()
    }

    fun assignCategory(
        ids: Set<Long>, 
        categoryId: String?, 
        provenance: CategoryProvenance = CategoryProvenance.USER_ASSIGNED
    ) {
        try {
            ids.forEach { id ->
                categoryDao.assignCategory(
                    imageId = id, 
                    categoryId = categoryId, 
                    isPrimary = true, 
                    provenance = provenance
                )
            }
        } catch (_: Exception) {}

        _items.value = _items.value.map { item ->
            if (item.id in ids) item.copy(
                categoryId = categoryId,
                categoryProvenance = if (categoryId != null) provenance.name else null
            ) else item
        }
        recalculateCategoryCounts()
        if (categoryId != null) {
            checkAndClearNewCategoryBadge(categoryId)
        }
        CoroutineScope(Dispatchers.IO).launch {
            ids.forEach { searchDao.syncImageToFts(it) }
        }
    }

    fun removeCategoryFromImages(ids: Set<Long>, categoryId: String) {
        try {
            ids.forEach { id ->
                categoryDao.removeCategory(id, categoryId)
            }
        } catch (_: Exception) {}

        _items.value = _items.value.map { item ->
            if (item.id in ids) {
                val isPrimary = item.categoryId == categoryId
                val newAdditional = item.additionalCategoryIds.filterNot { it == categoryId }
                val newPrimary = if (isPrimary) newAdditional.firstOrNull() else item.categoryId
                val remainingAdditional = if (isPrimary) newAdditional.drop(1) else newAdditional
                item.copy(
                    categoryId = newPrimary, 
                    additionalCategoryIds = remainingAdditional,
                    categoryProvenance = if (newPrimary != null) item.categoryProvenance else null
                )
            } else item
        }
        recalculateCategoryCounts()
        CoroutineScope(Dispatchers.IO).launch {
            ids.forEach { searchDao.syncImageToFts(it) }
        }
    }

    fun addCategoryToImages(
        ids: Set<Long>, 
        categoryId: String, 
        isPrimary: Boolean = false,
        provenance: CategoryProvenance = CategoryProvenance.USER_ASSIGNED
    ) {
        try {
            ids.forEach { id ->
                categoryDao.assignCategory(id, categoryId, isPrimary = isPrimary, provenance = provenance)
            }
        } catch (_: Exception) {}

        _items.value = _items.value.map { item ->
            if (item.id in ids) {
                if (isPrimary) {
                    val existingPrimary = item.categoryId
                    val newAdditional = (item.additionalCategoryIds + listOfNotNull(existingPrimary))
                        .filterNot { it == categoryId }.distinct()
                    item.copy(
                        categoryId = categoryId, 
                        additionalCategoryIds = newAdditional,
                        categoryProvenance = provenance.name
                    )
                } else {
                    if (item.categoryId == null) {
                        item.copy(
                            categoryId = categoryId,
                            categoryProvenance = provenance.name
                        )
                    } else if (item.categoryId != categoryId && categoryId !in item.additionalCategoryIds) {
                        item.copy(additionalCategoryIds = item.additionalCategoryIds + categoryId)
                    } else item
                }
            } else item
        }
        recalculateCategoryCounts()
        checkAndClearNewCategoryBadge(categoryId)
    }

    fun addToCollection(ids: Set<Long>, collectionId: String) {
        try {
            ids.forEach { id ->
                collectionDao.addImageToCollection(collectionId, id)
            }
        } catch (_: Exception) {}

        _items.value = _items.value.map { item ->
            if (item.id in ids && collectionId !in item.collectionIds) {
                item.copy(collectionIds = item.collectionIds + collectionId)
            } else item
        }
        recalculateCollectionCounts()
        checkAndClearNewCollectionBadge(collectionId)
    }

    fun moveImagesToCollection(ids: Set<Long>, sourceCollectionId: String?, targetCollectionId: String) {
        try {
            ids.forEach { id ->
                if (sourceCollectionId != null) {
                    collectionDao.removeImageFromCollection(sourceCollectionId, id)
                } else {
                    _collections.value.filterNot { it.isFavoriteCollection || it.isTaggedCollection || it.id == "col_saved" }.forEach { col ->
                        collectionDao.removeImageFromCollection(col.id, id)
                    }
                }
                collectionDao.addImageToCollection(targetCollectionId, id)
            }
        } catch (_: Exception) {}

        _items.value = _items.value.map { item ->
            if (item.id in ids) {
                val updatedCollections = if (sourceCollectionId != null) {
                    (item.collectionIds.filterNot { it == sourceCollectionId } + targetCollectionId).distinct()
                } else {
                    val nonCustom = item.collectionIds.filter { it == "col_saved" || it == "col_tagged" }
                    (nonCustom + targetCollectionId).distinct()
                }
                item.copy(collectionIds = updatedCollections)
            } else item
        }
        recalculateCollectionCounts()
        checkAndClearNewCollectionBadge(targetCollectionId)
    }

    fun removeFromCollection(ids: Set<Long>, collectionId: String) {
        try {
            ids.forEach { id ->
                collectionDao.removeImageFromCollection(collectionId, id)
            }
        } catch (_: Exception) {}

        _items.value = _items.value.map { item ->
            if (item.id in ids) {
                item.copy(collectionIds = item.collectionIds - collectionId)
            } else item
        }
        recalculateCollectionCounts()
    }

    // Category Management
    private fun nextUniqueFolderId(prefix: String, existingIds: Set<String>): String {
        val now = System.currentTimeMillis()
        var candidate = "${prefix}$now"
        var suffix = 1
        while (candidate in existingIds) {
            candidate = "${prefix}${now}_$suffix"
            suffix++
        }
        return candidate
    }

    fun createCategory(name: String, iconName: String = "folder", colorHex: String? = null): CategoryItem {
        val now = System.currentTimeMillis()
        val existingIds = (_categories.value + _hiddenCategories.value).map { it.id }.toSet()
        val newCategory = CategoryItem(
            id = nextUniqueFolderId("cat_user_", existingIds),
            name = name.trim(),
            iconName = iconName,
            colorHex = colorHex,
            isUserCreated = true,
            createdAt = now,
            updatedAt = now,
            isNew = true
        )
        try {
            categoryDao.insertOrUpdate(newCategory, isUserCreated = true)
        } catch (_: Exception) {}

        _categories.update { list -> listOf(newCategory) + list.filter { it.id != newCategory.id } }
        return newCategory
    }

    fun createAndAssignCategory(imageId: Long, categoryName: String): CategoryItem {
        return createAndAssignCategory(setOf(imageId), categoryName)
    }

    fun createAndAssignCategory(ids: Set<Long>, categoryName: String): CategoryItem {
        val trimmed = categoryName.trim()
        val cat = _categories.value.find { it.name.equals(trimmed, ignoreCase = true) }
            ?: createCategory(trimmed)
        assignCategory(ids, cat.id, provenance = CategoryProvenance.USER_ASSIGNED)
        return _categories.value.find { it.id == cat.id } ?: cat
    }

    fun renameCategory(id: String, newName: String) {
        try {
            categoryDao.renameCategory(id, newName)
        } catch (_: Exception) {}

        _categories.value = _categories.value.map {
            if (it.id == id) it.copy(name = newName.trim(), updatedAt = System.currentTimeMillis()) else it
        }
        ensureFtsIndexedAsync()
    }

    fun mergeCategories(sourceId: String, targetId: String) {
        if (sourceId == targetId) return
        try {
            categoryDao.mergeCategories(sourceId, targetId)
        } catch (_: Exception) {}

        _items.value = _items.value.map { item ->
            val hasPrimary = item.categoryId == sourceId
            val hasAdditional = sourceId in item.additionalCategoryIds
            if (!hasPrimary && !hasAdditional) {
                item
            } else {
                val newPrimary = if (hasPrimary) targetId else item.categoryId
                val newAdditional = item.additionalCategoryIds
                    .map { if (it == sourceId) targetId else it }
                    .filter { it != newPrimary }
                    .distinct()
                item.copy(categoryId = newPrimary, additionalCategoryIds = newAdditional)
            }
        }
        deleteCategory(sourceId)
        recalculateCategoryCounts()
        checkAndClearNewCategoryBadge(targetId)
        ensureFtsIndexedAsync()
    }

    suspend fun hideCategories(categoryIds: List<String>): VaultOperationResult = withContext(Dispatchers.IO) {
        if (categoryIds.isEmpty()) return@withContext VaultOperationResult()
        val catSet = categoryIds.toSet()
        _pendingHiddenCategoryIds.value = _pendingHiddenCategoryIds.value + catSet
        _pendingUnhiddenCategoryIds.value = _pendingUnhiddenCategoryIds.value - catSet

        val containedImageIds = _items.value
            .filter { it.categoryId in catSet || it.additionalCategoryIds.any { c -> c in catSet } }
            .map { it.id }
            .toSet()
        if (containedImageIds.isNotEmpty()) {
            _pendingHiddenIds.value = _pendingHiddenIds.value + containedImageIds
            _pendingUnhiddenIds.value = _pendingUnhiddenIds.value - containedImageIds
            ThumbnailCacheManager.getInstance(context).onImagesHidden(containedImageIds)
        }

        try {
            val allUrisNeedingConsent = mutableListOf<Uri>()
            var totalSuccess = 0
            var totalFailure = 0

            for (catId in categoryIds) {
                val fromDb = categoryDao.getImagesForCategory(catId)
                val fromMemory = _items.value.filter {
                    !it.isRecycled && !it.isHidden && (it.categoryId == catId || catId in it.additionalCategoryIds)
                }.map { it.id }
                val allImageIds = (fromDb + fromMemory).distinct()

                if (allImageIds.isNotEmpty()) {
                    val result = hiddenVaultManager.hideImages(allImageIds.toSet(), hiddenByFolderId = catId)
                    totalSuccess += result.successCount
                    totalFailure += result.failureCount
                    allUrisNeedingConsent.addAll(result.urisNeedingDeleteConsent)
                }
                categoryDao.hideCategory(catId, true)
            }

            _categories.value = categoryDao.getAllCategories()
            _hiddenCategories.value = categoryDao.getHiddenCategories()
            reloadItemsAndRecycleBin()
            recalculateCategoryCounts()

            VaultOperationResult(
                successCount = totalSuccess,
                failureCount = totalFailure,
                urisNeedingDeleteConsent = allUrisNeedingConsent
            )
        } finally {
            _pendingHiddenCategoryIds.value = _pendingHiddenCategoryIds.value - catSet
            if (containedImageIds.isNotEmpty()) {
                _pendingHiddenIds.value = _pendingHiddenIds.value - containedImageIds
            }
        }
    }

    suspend fun unhideCategories(categoryIds: List<String>): Boolean = withContext(Dispatchers.IO) {
        if (categoryIds.isEmpty()) return@withContext true
        val catSet = categoryIds.toSet()
        _pendingUnhiddenCategoryIds.value = _pendingUnhiddenCategoryIds.value + catSet
        _pendingHiddenCategoryIds.value = _pendingHiddenCategoryIds.value - catSet

        val containedImageIds = _hiddenItems.value
            .filter { it.hiddenByFolderId in catSet || it.categoryId in catSet || it.additionalCategoryIds.any { c -> c in catSet } }
            .map { it.id }
            .toSet()
        if (containedImageIds.isNotEmpty()) {
            _pendingUnhiddenIds.value = _pendingUnhiddenIds.value + containedImageIds
            _pendingHiddenIds.value = _pendingHiddenIds.value - containedImageIds
            ThumbnailCacheManager.getInstance(context).onImagesUnhidden(containedImageIds)
        }

        try {
            var allOk = true
            for (catId in categoryIds) {
                val fromDb = imageRecordDao.getHiddenImageIdsForCategory(catId)
                val fromMemory = _hiddenItems.value.filter {
                    it.isHidden && (it.hiddenByFolderId == catId || it.categoryId == catId || catId in it.additionalCategoryIds)
                }.map { it.id }
                val allImageIds = (fromDb + fromMemory).distinct()

                if (allImageIds.isNotEmpty()) {
                    val ok = hiddenVaultManager.unhideImages(allImageIds.toSet())
                    if (!ok) allOk = false
                }
                categoryDao.hideCategory(catId, false)
            }

            _categories.value = categoryDao.getAllCategories()
            _hiddenCategories.value = categoryDao.getHiddenCategories()
            reloadItemsAndRecycleBin()
            recalculateCategoryCounts()
            checkAndClearEligibleNewBadges()
            allOk
        } finally {
            _pendingUnhiddenCategoryIds.value = _pendingUnhiddenCategoryIds.value - catSet
            if (containedImageIds.isNotEmpty()) {
                _pendingUnhiddenIds.value = _pendingUnhiddenIds.value - containedImageIds
            }
        }
    }

    fun hideCategory(id: String, hide: Boolean = true) {
        CoroutineScope(Dispatchers.IO).launch {
            if (hide) {
                hideCategories(listOf(id))
            } else {
                unhideCategories(listOf(id))
            }
        }
    }

    suspend fun hideCollections(collectionIds: List<String>): VaultOperationResult = withContext(Dispatchers.IO) {
        if (collectionIds.isEmpty()) return@withContext VaultOperationResult()
        val colSet = collectionIds.toSet()
        val containedImageIds = _items.value
            .filter { !it.isRecycled && !it.isHidden && it.collectionIds.any { c -> c in colSet } }
            .map { it.id }
            .toSet()
        if (containedImageIds.isNotEmpty()) {
            _pendingHiddenIds.value = _pendingHiddenIds.value + containedImageIds
            _pendingUnhiddenIds.value = _pendingUnhiddenIds.value - containedImageIds
            ThumbnailCacheManager.getInstance(context).onImagesHidden(containedImageIds)
        }

        try {
            val allUrisNeedingConsent = mutableListOf<Uri>()
            var totalSuccess = 0
            var totalFailure = 0

            for (colId in collectionIds) {
                val fromDb = collectionDao.getImagesForCollection(colId)
                val fromMemory = _items.value.filter {
                    !it.isRecycled && !it.isHidden && colId in it.collectionIds
                }.map { it.id }
                val allImageIds = (fromDb + fromMemory).distinct()

                if (allImageIds.isNotEmpty()) {
                    val result = hiddenVaultManager.hideImages(allImageIds.toSet(), hiddenByFolderId = colId)
                    totalSuccess += result.successCount
                    totalFailure += result.failureCount
                    allUrisNeedingConsent.addAll(result.urisNeedingDeleteConsent)
                }
                collectionDao.hideCollection(colId, true)
            }

            _collections.value = collectionDao.getAllCollections()
            _hiddenCollections.value = collectionDao.getHiddenCollections()
            reloadItemsAndRecycleBin()
            recalculateCollectionCounts()

            VaultOperationResult(
                successCount = totalSuccess,
                failureCount = totalFailure,
                urisNeedingDeleteConsent = allUrisNeedingConsent
            )
        } finally {
            if (containedImageIds.isNotEmpty()) {
                _pendingHiddenIds.value = _pendingHiddenIds.value - containedImageIds
            }
        }
    }

    suspend fun unhideCollections(collectionIds: List<String>): Boolean = withContext(Dispatchers.IO) {
        if (collectionIds.isEmpty()) return@withContext true
        val colSet = collectionIds.toSet()
        val containedImageIds = _hiddenItems.value
            .filter { it.isHidden && (it.hiddenByFolderId in colSet || it.collectionIds.any { c -> c in colSet }) }
            .map { it.id }
            .toSet()
        if (containedImageIds.isNotEmpty()) {
            _pendingUnhiddenIds.value = _pendingUnhiddenIds.value + containedImageIds
            _pendingHiddenIds.value = _pendingHiddenIds.value - containedImageIds
            ThumbnailCacheManager.getInstance(context).onImagesUnhidden(containedImageIds)
        }

        try {
            var allOk = true
            for (colId in collectionIds) {
                val fromDb = imageRecordDao.getHiddenImageIdsForCollection(colId)
                val fromMemory = _hiddenItems.value.filter {
                    it.isHidden && (it.hiddenByFolderId == colId || colId in it.collectionIds)
                }.map { it.id }
                val allImageIds = (fromDb + fromMemory).distinct()

                if (allImageIds.isNotEmpty()) {
                    val ok = hiddenVaultManager.unhideImages(allImageIds.toSet())
                    if (!ok) allOk = false
                }
                collectionDao.hideCollection(colId, false)
            }

            _collections.value = collectionDao.getAllCollections()
            _hiddenCollections.value = collectionDao.getHiddenCollections()
            reloadItemsAndRecycleBin()
            recalculateCollectionCounts()
            checkAndClearEligibleNewBadges()
            allOk
        } finally {
            if (containedImageIds.isNotEmpty()) {
                _pendingUnhiddenIds.value = _pendingUnhiddenIds.value - containedImageIds
            }
        }
    }

    fun hideCollection(id: String, hide: Boolean = true) {
        CoroutineScope(Dispatchers.IO).launch {
            if (hide) {
                hideCollections(listOf(id))
            } else {
                unhideCollections(listOf(id))
            }
        }
    }

    suspend fun hideImages(ids: Set<Long>): VaultOperationResult = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext VaultOperationResult()
        _pendingHiddenIds.value = _pendingHiddenIds.value + ids
        _pendingUnhiddenIds.value = _pendingUnhiddenIds.value - ids
        try {
            ThumbnailCacheManager.getInstance(context).onImagesHidden(ids)
            val result = hiddenVaultManager.hideImages(ids)
            reloadItemsAndRecycleBin()
            recalculateCategoryCounts()
            result
        } finally {
            _pendingHiddenIds.value = _pendingHiddenIds.value - ids
        }
    }

    suspend fun unhideImages(ids: Set<Long>): Boolean = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext true
        _pendingUnhiddenIds.value = _pendingUnhiddenIds.value + ids
        _pendingHiddenIds.value = _pendingHiddenIds.value - ids
        try {
            ThumbnailCacheManager.getInstance(context).onImagesUnhidden(ids)
            val ok = hiddenVaultManager.unhideImages(ids)
            reloadItemsAndRecycleBin()
            recalculateCategoryCounts()
            checkAndClearEligibleNewBadges()
            ok
        } finally {
            _pendingUnhiddenIds.value = _pendingUnhiddenIds.value - ids
        }
    }

    fun setImagesHidden(ids: Set<Long>, isHidden: Boolean) {
        CoroutineScope(Dispatchers.IO).launch {
            if (isHidden) {
                hideImages(ids)
            } else {
                unhideImages(ids)
            }
        }
    }

    fun deleteCategory(id: String) {
        try {
            categoryDao.deleteCategory(id)
        } catch (_: Exception) {}

        _items.value = _items.value.map { item ->
            if (item.categoryId == id) item.copy(categoryId = null) else item
        }
        _categories.value = _categories.value.filterNot { it.id == id }
    }

    // Collection Management
    fun createCollection(name: String, description: String = ""): CollectionItem {
        val now = System.currentTimeMillis()
        val existingIds = (_collections.value + _hiddenCollections.value).map { it.id }.toSet()
        val newCollection = CollectionItem(
            id = nextUniqueFolderId("col_", existingIds),
            name = name.trim(),
            description = description.trim(),
            isAuto = false,
            createdAt = now,
            updatedAt = now,
            isNew = true
        )
        try {
            collectionDao.insertOrUpdate(newCollection)
        } catch (_: Exception) {}

        _collections.update { list -> listOf(newCollection) + list.filter { it.id != newCollection.id } }
        return newCollection
    }

    fun renameCollection(id: String, newName: String, newDescription: String? = null) {
        try {
            collectionDao.renameCollection(id, newName)
        } catch (_: Exception) {}

        _collections.value = _collections.value.map {
            if (it.id == id) it.copy(
                name = newName.trim(),
                description = newDescription?.trim() ?: it.description,
                updatedAt = System.currentTimeMillis()
            ) else it
        }
    }

    fun deleteCollection(id: String) {
        try {
            collectionDao.deleteCollection(id)
        } catch (_: Exception) {}

        _items.value = _items.value.map { item ->
            if (id in item.collectionIds) {
                item.copy(collectionIds = item.collectionIds - id)
            } else item
        }
        _collections.value = _collections.value.filterNot { it.id == id }
        recalculateCollectionCounts()
    }

    fun mergeCollections(sourceId: String, targetId: String) {
        if (sourceId == targetId) return
        try {
            collectionDao.mergeCollections(sourceId, targetId)
        } catch (_: Exception) {}

        _items.value = _items.value.map { item ->
            if (sourceId in item.collectionIds) {
                item.copy(collectionIds = (item.collectionIds - sourceId + targetId).distinct())
            } else item
        }
        _collections.update { list -> list.filterNot { it.id == sourceId } }
        recalculateCollectionCounts()
        checkAndClearNewCollectionBadge(targetId)
    }

    fun updateItemTags(id: Long, tags: List<String>) {
        val cleanTags = tags.map { it.trim() }.filter { it.isNotBlank() }.distinctBy { it.lowercase(Locale.ROOT) }
        CoroutineScope(Dispatchers.IO).launch {
            try {
                analysisDao.updateTags(id, cleanTags)
            } catch (_: Exception) {}
        }
        synchronized(_allTagsCache) {
            _allTagsCache.addAll(cleanTags)
        }
        _items.value = _items.value.map {
            if (it.id == id) it.copy(tags = cleanTags) else it
        }
        recalculateCollectionCounts()
        updateAllExistingTags()
    }

    fun addTagsToImages(ids: Set<Long>, newTags: List<String>) {
        if (ids.isEmpty() || newTags.isEmpty()) return
        val cleanNewTags = newTags.map { it.trim() }.filter { it.isNotBlank() }
        CoroutineScope(Dispatchers.IO).launch {
            ids.forEach { id ->
                val currentItem = _items.value.find { it.id == id }
                val currentTags = currentItem?.tags ?: emptyList()
                val combined = (currentTags + cleanNewTags).distinctBy { it.lowercase(Locale.ROOT) }
                try {
                    analysisDao.updateTags(id, combined)
                } catch (_: Exception) {}
            }
        }
        synchronized(_allTagsCache) {
            _allTagsCache.addAll(cleanNewTags)
        }
        _items.value = _items.value.map { item ->
            if (item.id in ids) {
                val combined = (item.tags + cleanNewTags).distinctBy { it.lowercase(Locale.ROOT) }
                item.copy(tags = combined)
            } else item
        }
        recalculateCollectionCounts()
        updateAllExistingTags()
    }

    fun removeTagFromImages(ids: Set<Long>, tagToRemove: String) {
        if (ids.isEmpty()) return
        CoroutineScope(Dispatchers.IO).launch {
            ids.forEach { id ->
                val currentItem = _items.value.find { it.id == id }
                val currentTags = currentItem?.tags ?: emptyList()
                val filtered = currentTags.filterNot { it.equals(tagToRemove, ignoreCase = true) }
                try {
                    analysisDao.updateTags(id, filtered)
                } catch (_: Exception) {}
            }
        }
        _items.value = _items.value.map { item ->
            if (item.id in ids) {
                val filtered = item.tags.filterNot { it.equals(tagToRemove, ignoreCase = true) }
                item.copy(tags = filtered)
            } else item
        }
        recalculateCollectionCounts()
        updateAllExistingTags()
    }

    fun getAllExistingTags(): List<String> {
        return _allExistingTags.value
    }

    fun recordFeedback(id: Long, correctedCategory: String?, incorrectTopic: Boolean, notes: String?) {
        val currentItem = _items.value.find { it.id == id } ?: imageRecordDao.getImageById(id)
        val oldCatId = currentItem?.categoryId
        val oldCatName = _categories.value.find { it.id == oldCatId }?.name

        if (correctedCategory != null) {
            if (correctedCategory.isBlank()) {
                // Category removal/rejection
                if (!oldCatId.isNullOrBlank() && !oldCatName.isNullOrBlank()) {
                    adaptiveLearningEngine.recordCategoryRejected(id, oldCatId, oldCatName)
                }
                assignCategory(setOf(id), null, provenance = CategoryProvenance.USER_CORRECTED)
            } else {
                val trimmed = correctedCategory.trim()
                val cat = _categories.value.find { it.name.equals(trimmed, ignoreCase = true) }
                    ?: createCategory(trimmed)

                assignCategory(setOf(id), cat.id, provenance = CategoryProvenance.USER_CORRECTED)

                try {
                    val concepts = (currentItem?.relatedConcepts ?: emptyList()) + (currentItem?.tags ?: emptyList())
                    adaptiveLearningEngine.recordCategoryCorrected(
                        imageId = id,
                        oldCategoryId = oldCatId,
                        oldCategoryName = oldCatName,
                        newCategoryId = cat.id,
                        newCategoryName = cat.name,
                        extractedConcepts = concepts,
                        notes = notes
                    )

                    // Propagate to near-duplicates and high-similarity images
                    propagateCorrectionToSimilar(id, cat.id, cat.name)
                } catch (_: Exception) {}
            }

            try {
                userFeedbackEngine.recordCorrection(
                    imageId = id,
                    fieldName = "category",
                    originalValue = oldCatName,
                    correctedValue = correctedCategory
                )
            } catch (_: Exception) {}
        }
    }

    fun confirmCategory(id: Long, notes: String? = null) {
        val item = _items.value.find { it.id == id } ?: imageRecordDao.getImageById(id) ?: return
        val catId = item.categoryId ?: return
        val catName = _categories.value.find { it.id == catId }?.name ?: catId

        categoryDao.assignCategory(
            imageId = id,
            categoryId = catId,
            isPrimary = true,
            confidence = 1.0f,
            provenance = CategoryProvenance.USER_CONFIRMED
        )
        adaptiveLearningEngine.recordCategoryConfirmed(id, catId, catName, notes)

        _items.value = _items.value.map {
            if (it.id == id) it.copy(
                categoryProvenance = CategoryProvenance.USER_CONFIRMED.name,
                confidenceLevel = ConfidenceLevel.HIGH.name
            ) else it
        }
    }

    fun rejectCategory(id: Long, categoryId: String, notes: String? = null) {
        val item = _items.value.find { it.id == id } ?: imageRecordDao.getImageById(id)
        val catName = _categories.value.find { it.id == categoryId }?.name ?: categoryId

        adaptiveLearningEngine.recordCategoryRejected(id, categoryId, catName)
        categoryDao.removeCategory(id, categoryId)

        _items.value = _items.value.map {
            if (it.id == id) {
                val isPrimary = it.categoryId == categoryId
                val newAdditional = it.additionalCategoryIds.filterNot { cat -> cat == categoryId }
                val newPrimary = if (isPrimary) newAdditional.firstOrNull() else it.categoryId
                val remainingAdditional = if (isPrimary) newAdditional.drop(1) else newAdditional
                it.copy(
                    categoryId = newPrimary,
                    additionalCategoryIds = remainingAdditional,
                    categoryProvenance = if (newPrimary != null) it.categoryProvenance else null
                )
            } else it
        }
        recalculateCategoryCounts()
    }

    fun markClassificationUncertain(id: Long, notes: String? = null) {
        val item = _items.value.find { it.id == id } ?: imageRecordDao.getImageById(id) ?: return
        val catName = _categories.value.find { it.id == item.categoryId }?.name ?: (item.categoryId ?: "Unsorted")
        adaptiveLearningEngine.recordFeedback(
            UserFeedbackRecord(
                imageId = id,
                categoryId = item.categoryId,
                categoryName = catName,
                feedbackType = FeedbackType.MARKED_UNCERTAIN,
                notes = notes
            )
        )
        _items.value = _items.value.map {
            if (it.id == id) it.copy(confidenceLevel = ConfidenceLevel.UNCERTAIN.name) else it
        }
    }

    fun propagateCorrectionToSimilar(sourceId: Long, newCategoryId: String, newCategoryName: String): Int {
        val sourceItem = _items.value.find { it.id == sourceId } ?: imageRecordDao.getImageById(sourceId) ?: return 0
        val allEmbeddings = try { analysisDao.getAllEmbeddings() } catch (_: Exception) { emptyList() }
        val sourceEmbedding = allEmbeddings.firstOrNull { it.first == sourceId }?.second

        var count = 0
        val updatedIds = mutableSetOf<Long>()

        for (target in _items.value) {
            if (target.id == sourceId || target.isRecycled) continue
            // Absolute rule: Never override existing user-confirmed, user-assigned, or user-corrected classifications
            if (categoryDao.isImageUserProtected(target.id)) continue

            var isSimilar = false
            // Check 1: dHash difference <= 4
            if (!sourceItem.dhash.isNullOrBlank() && !target.dhash.isNullOrBlank()) {
                val dist = FingerprintEngine.hammingDistance(sourceItem.dhash, target.dhash)
                if (dist <= 4) {
                    isSimilar = true
                }
            }

            // Check 2: Visual cosine similarity >= 0.88
            if (!isSimilar && sourceEmbedding != null) {
                val targetEmbedding = allEmbeddings.firstOrNull { it.first == target.id }?.second
                if (targetEmbedding != null) {
                    val sim = clusteringEngine.cosineSimilarity(sourceEmbedding, targetEmbedding)
                    if (sim >= 0.88f) {
                        isSimilar = true
                    }
                }
            }

            if (isSimilar) {
                categoryDao.assignCategory(
                    imageId = target.id,
                    categoryId = newCategoryId,
                    isPrimary = true,
                    confidence = 0.88f,
                    provenance = CategoryProvenance.LEARNED_ASSOCIATION
                )
                updatedIds.add(target.id)
                count++
            }
        }

        if (updatedIds.isNotEmpty()) {
            _items.value = _items.value.map {
                if (it.id in updatedIds) {
                    it.copy(
                        categoryId = newCategoryId,
                        categoryProvenance = CategoryProvenance.LEARNED_ASSOCIATION.name
                    )
                } else it
            }
            recalculateCategoryCounts()
            checkAndClearNewCategoryBadge(newCategoryId)
        }
        return count
    }

    fun getAccuracyMetrics(): AccuracyMetrics {
        return adaptiveLearningEngine.evaluateAccuracyMetrics()
    }

    fun reEvaluateClassifications(batchSize: Int = 10, forceAll: Boolean = false): Int {
        val candidates = _items.value.filter { item ->
            !item.isRecycled &&
            !categoryDao.isImageUserProtected(item.id) &&
            (forceAll || item.confidenceLevel in setOf("LOW", "UNCERTAIN", "CONFLICTING", "NEEDS_REVIEW") || (item.confidence ?: 1.0f) < 0.60f)
        }.take(batchSize)

        if (candidates.isEmpty()) return 0
        var reEvaluated = 0
        val affectedCategoryIds = mutableSetOf<String>()

        for (item in candidates) {
            val analysis = analysisDao.getAnalysisResult(item.id) ?: continue
            val learnedBoosts = adaptiveLearningEngine.getLearnedConceptBoosts(analysis.concepts + analysis.tags)
            if (learnedBoosts.isEmpty() && !forceAll) continue

            val bestBoosted = learnedBoosts.maxByOrNull { it.value }
            if (bestBoosted != null && bestBoosted.value >= 0.15f) {
                val matchingCat = _categories.value.find { it.name.equals(bestBoosted.key, ignoreCase = true) }
                if (matchingCat != null && matchingCat.id != item.categoryId) {
                    categoryDao.assignCategory(
                        imageId = item.id,
                        categoryId = matchingCat.id,
                        isPrimary = true,
                        confidence = ((item.confidence ?: 0.5f) + bestBoosted.value).coerceAtMost(0.95f),
                        provenance = CategoryProvenance.LEARNED_ASSOCIATION
                    )
                    affectedCategoryIds.add(matchingCat.id)
                    reEvaluated++
                }
            }
        }

        if (reEvaluated > 0) {
            reloadItemsAndRecycleBin()
            recalculateCategoryCounts()
            affectedCategoryIds.forEach { checkAndClearNewCategoryBadge(it) }
        }
        return reEvaluated
    }

    /**
     * Executes intelligent search via FTS5 and semantic ranking, returning rich SearchMatch items.
     */
    fun searchImageMatches(
        query: String,
        ocrEnabled: Boolean = true,
        topicEnabled: Boolean = true,
        categoryId: String? = null,
        collectionId: String? = null,
        contentType: String? = null,
        tag: String? = null,
        isScreenshotOnly: Boolean? = null,
        onlyFavorites: Boolean = false,
        startDate: Long? = null,
        endDate: Long? = null,
        sortOrder: SortOrder = SortOrder.RELEVANCE,
        onProgress: (Int) -> Unit = {}
    ): List<SearchMatch> {
        return try {
            smartSearchEngine.search(
                query = query,
                filters = SearchFilters(
                    categoryId = categoryId,
                    collectionId = collectionId,
                    contentType = contentType,
                    tag = tag,
                    isScreenshotOnly = isScreenshotOnly,
                    onlyFavorites = onlyFavorites,
                    dateStartMs = startDate,
                    dateEndMs = endDate,
                    ocrEnabled = ocrEnabled,
                    topicEnabled = topicEnabled
                ),
                sortOrder = sortOrder,
                existingCategories = _categories.value,
                onProgress = onProgress
            )
        } catch (e: Exception) {
            android.util.Log.e("MediaRepository", "searchImageMatches failed for '$query'", e)
            emptyList()
        }
    }

    /**
     * Executes intelligent search via FTS5 and semantic ranking.
     */
    fun searchImages(
        query: String,
        ocrEnabled: Boolean = true,
        topicEnabled: Boolean = true,
        categoryId: String? = null,
        collectionId: String? = null,
        contentType: String? = null,
        tag: String? = null,
        isScreenshotOnly: Boolean? = null,
        onlyFavorites: Boolean = false,
        startDate: Long? = null,
        endDate: Long? = null,
        sortOrder: SortOrder = SortOrder.RELEVANCE
    ): List<ScreenshotItem> {
        val matches = searchImageMatches(
            query = query,
            ocrEnabled = ocrEnabled,
            topicEnabled = topicEnabled,
            categoryId = categoryId,
            collectionId = collectionId,
            contentType = contentType,
            tag = tag,
            isScreenshotOnly = isScreenshotOnly,
            onlyFavorites = onlyFavorites,
            startDate = startDate,
            endDate = endDate,
            sortOrder = sortOrder
        )
        if (matches.isNotEmpty()) return matches.map { it.image }

        // Fallback in case SQLite is unavailable
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isBlank()) return emptyList()
        val catNamesById = _categories.value.filterNot { it.isHidden }.associate { it.id to it.name.lowercase(Locale.ROOT) }
        val qTokens = q.split(Regex("\\s+")).filter { it.isNotBlank() }
        return _items.value.filter { item ->
            if (item.isRecycled || item.isHidden) return@filter false
            val categoryNames = (listOfNotNull(item.categoryId) + item.additionalCategoryIds).mapNotNull { catNamesById[it] }
            val combined = buildString {
                append(item.filename.lowercase(Locale.ROOT)).append(' ')
                categoryNames.forEach { append(it).append(' ') }
                item.tags.forEach { append(it.lowercase(Locale.ROOT)).append(' ') }
                if (ocrEnabled) item.ocrText?.lowercase(Locale.ROOT)?.let { append(it).append(' ') }
                if (topicEnabled) {
                    item.topic?.lowercase(Locale.ROOT)?.let { append(it).append(' ') }
                    item.subtopic?.lowercase(Locale.ROOT)?.let { append(it).append(' ') }
                    item.aiTitle?.lowercase(Locale.ROOT)?.let { append(it).append(' ') }
                    item.aiDescription?.lowercase(Locale.ROOT)?.let { append(it).append(' ') }
                    item.explanation?.lowercase(Locale.ROOT)?.let { append(it).append(' ') }
                    item.relatedConcepts.forEach { append(it.lowercase(Locale.ROOT)).append(' ') }
                }
            }
            qTokens.all { tok ->
                combined.contains(tok) ||
                    com.example.photo.engine.intelligence.ConceptTaxonomy.getQuerySynonymExpansions(tok).any { syn ->
                        combined.contains(syn)
                    }
            }
        }
    }

    /**
     * Generates query refinement suggestions grounded in actual retrieved search matches.
     */
    fun getQueryRefinements(query: String, currentMatches: List<SearchMatch>): List<QueryRefinement> {
        return try {
            smartSearchEngine.getQueryRefinements(
                query = query,
                currentMatches = currentMatches,
                existingCategories = _categories.value
            )
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Detailed multi-faceted similar image retrieval.
     */
    fun findSimilarImagesDetailed(
        targetImageId: Long,
        filterType: SimilarityType = SimilarityType.ALL,
        topK: Int = 20
    ): List<SimilarImageResult> {
        return try {
            smartSearchEngine.findSimilarImagesDetailed(
                targetImageId = targetImageId,
                filterType = filterType,
                topK = topK
            )
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Discovers all exact and near-duplicate groups across the active library.
     */
    fun findLibraryDuplicates(): List<DuplicateGroup> {
        return try {
            smartSearchEngine.findLibraryDuplicates()
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Returns dynamic suggestions generated exclusively from user library content.
     */
    fun getDynamicSearchSuggestions(recentSearches: List<String> = emptyList(), prefix: String = ""): List<String> {
        return try {
            smartSearchEngine.getDynamicSearchSuggestions(
                existingCategories = _categories.value,
                recentSearches = recentSearches,
                queryPrefix = prefix
            )
        } catch (_: Exception) {
            _categories.value.map { it.name }.take(6)
        }
    }

    /**
     * Retrieves similar images based on 512-dim visual embeddings.
     */
    fun findSimilarImages(targetImageId: Long, topK: Int = 10): List<ScreenshotItem> {
        return try {
            smartSearchEngine.findSimilarImages(targetImageId, topK).map { it.first }
        } catch (_: Exception) {
            emptyList()
        }
    }

    // Data & Storage Actions
    fun clearThumbnailCache() {
        ThumbnailCache.cache.evictAll()
        ThumbnailCacheManager.getInstance(context).clearPublicCache()
        com.example.photo.util.AppImageLoader.get(context).memoryCache?.clear()
    }

    fun clearAnalysisAndOcrData() {
        try {
            analysisDao.clearAllAnalysisData()
            ocrDao.clearAllOcrData()
        } catch (_: Exception) {}

        _items.value = _items.value.map {
            it.copy(
                aiTitle = null,
                aiDescription = null,
                topic = null,
                subtopic = null,
                contentType = null,
                purpose = null,
                sourcePlatform = null,
                relatedConcepts = emptyList(),
                ocrText = null,
                confidence = null,
                ocrQuality = null,
                analysisVersion = null,
                analysisTimestamp = null
            )
        }
    }

    fun getStorageMetrics(): StorageMetrics {
        val prefsFile = File(context.applicationInfo.dataDir, "shared_prefs/photo_app_preferences.xml")
        val prefsSize = if (prefsFile.exists()) prefsFile.length() else 4096L

        val ocrBytes = _items.value.sumOf { (it.ocrText?.toByteArray()?.size ?: 0).toLong() }
        val diskThumbBytes = ThumbnailCacheManager.getInstance(context).getDiskCacheSizeBytes()
        val memThumbBytes = (ThumbnailCache.cache.size() * 1024).toLong()
        val thumbnailBytes = diskThumbBytes + memThumbBytes

        return StorageMetrics(
            metadataSizeBytes = prefsSize + (_items.value.size * 128L),
            ocrIndexSizeBytes = ocrBytes,
            thumbnailCacheSizeBytes = thumbnailBytes
        )
    }

    // Backup & Restore Actions
    suspend fun createBackup(): BackupMetadata = withContext(Dispatchers.IO) {
        val backupDir = File(context.filesDir, "backups").apply { if (!exists()) mkdirs() }
        val timestamp = System.currentTimeMillis()
        val backupFile = File(backupDir, "screenshot_metadata_backup_$timestamp.json")

        val rootJson = JSONObject().apply {
            put("version", 1)
            put("timestamp", timestamp)
            put("appVersion", "1.0.0")

            val catArray = JSONArray()
            _categories.value.forEach { cat ->
                catArray.put(JSONObject().apply {
                    put("id", cat.id)
                    put("name", cat.name)
                    put("iconName", cat.iconName)
                    put("colorHex", cat.colorHex)
                    put("isHidden", cat.isHidden)
                    put("isNew", cat.isNew)
                    put("createdAt", cat.createdAt)
                })
            }
            put("categories", catArray)

            val colArray = JSONArray()
            _collections.value.filter { !it.isAuto }.forEach { col ->
                colArray.put(JSONObject().apply {
                    put("id", col.id)
                    put("name", col.name)
                    put("description", col.description)
                    put("isNew", col.isNew)
                    put("createdAt", col.createdAt)
                })
            }
            put("collections", colArray)

            val itemsArray = JSONArray()
            _items.value.forEach { item ->
                if (item.isFavorite || item.tags.isNotEmpty() || item.categoryId != null) {
                    itemsArray.put(JSONObject().apply {
                        put("filename", item.filename)
                        put("isFavorite", item.isFavorite)
                        put("categoryId", item.categoryId)
                        put("tags", JSONArray(item.tags))
                    })
                }
            }
            put("itemMetadata", itemsArray)
        }

        FileOutputStream(backupFile).use { fos ->
            fos.write(rootJson.toString(2).toByteArray(Charsets.UTF_8))
        }

        val sdf = SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.getDefault())
        BackupMetadata(
            file = backupFile,
            sizeBytes = backupFile.length(),
            timestamp = timestamp,
            formattedDate = sdf.format(Date(timestamp))
        )
    }

    suspend fun restoreLatestBackup(): Boolean = withContext(Dispatchers.IO) {
        val backupDir = File(context.filesDir, "backups")
        if (!backupDir.exists()) return@withContext false

        val latestFile = backupDir.listFiles { _, name -> name.endsWith(".json") }
            ?.maxByOrNull { it.lastModified() } ?: return@withContext false

        try {
            val jsonStr = latestFile.readText(Charsets.UTF_8)
            val root = JSONObject(jsonStr)

            // Validate schema version
            if (!root.has("version")) return@withContext false

            // Restore Categories to DB & Memory
            if (root.has("categories")) {
                val catArray = root.getJSONArray("categories")
                val restoredCats = mutableListOf<CategoryItem>()
                for (i in 0 until catArray.length()) {
                    val c = catArray.getJSONObject(i)
                    val cat = CategoryItem(
                        id = c.getString("id"),
                        name = c.getString("name"),
                        iconName = c.optString("iconName", "folder"),
                        colorHex = if (c.has("colorHex") && !c.isNull("colorHex")) c.getString("colorHex") else null,
                        isHidden = c.optBoolean("isHidden", false),
                        createdAt = c.optLong("createdAt", System.currentTimeMillis()),
                        isNew = c.optBoolean("isNew", false)
                    )
                    restoredCats.add(cat)
                    try {
                        categoryDao.insertOrUpdate(cat, isUserCreated = cat.id.startsWith("cat_user_"))
                    } catch (_: Exception) {}
                }
                _categories.value = restoredCats
            }

            // Restore Collections to DB & Memory
            if (root.has("collections")) {
                val colArray = root.getJSONArray("collections")
                val restoredCols = mutableListOf<CollectionItem>()
                for (i in 0 until colArray.length()) {
                    val colObj = colArray.getJSONObject(i)
                    val col = CollectionItem(
                        id = colObj.getString("id"),
                        name = colObj.getString("name"),
                        description = colObj.optString("description", ""),
                        isAuto = false,
                        createdAt = colObj.optLong("createdAt", System.currentTimeMillis()),
                        isNew = colObj.optBoolean("isNew", false)
                    )
                    restoredCols.add(col)
                    try {
                        collectionDao.insertOrUpdate(col)
                    } catch (_: Exception) {}
                }
                _collections.value = _collections.value.filter { it.isAuto } + restoredCols
            }

            // Restore Item Metadata (Favorites, Category mapping, Tags)
            if (root.has("itemMetadata")) {
                val itemsArray = root.getJSONArray("itemMetadata")
                val metaByFilename = mutableMapOf<String, Triple<Boolean, String?, List<String>>>()
                for (i in 0 until itemsArray.length()) {
                    val itObj = itemsArray.getJSONObject(i)
                    val fname = itObj.getString("filename")
                    val fav = itObj.optBoolean("isFavorite", false)
                    val catId = if (itObj.has("categoryId") && !itObj.isNull("categoryId")) itObj.getString("categoryId") else null
                    val tagsList = mutableListOf<String>()
                    if (itObj.has("tags")) {
                        val tArr = itObj.getJSONArray("tags")
                        for (j in 0 until tArr.length()) {
                            tagsList.add(tArr.getString(j))
                        }
                    }
                    metaByFilename[fname] = Triple(fav, catId, tagsList)
                }

                _items.value = _items.value.map { item ->
                    val meta = metaByFilename[item.filename]
                    if (meta != null) {
                        try {
                            imageRecordDao.setFavorite(item.id, meta.first)
                            if (meta.second != null) {
                                categoryDao.assignCategory(item.id, meta.second)
                            }
                        } catch (_: Exception) {}
                        item.copy(isFavorite = meta.first, categoryId = meta.second ?: item.categoryId, tags = meta.third)
                    } else item
                }
            }

            recalculateCategoryCounts()
            recalculateCollectionCounts()
            checkAndClearEligibleNewBadges()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun getLatestBackupMetadata(): BackupMetadata? {
        val backupDir = File(context.filesDir, "backups")
        if (!backupDir.exists()) return null
        val latest = backupDir.listFiles { _, name -> name.endsWith(".json") }
            ?.maxByOrNull { it.lastModified() } ?: return null

        val sdf = SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.getDefault())
        return BackupMetadata(
            file = latest,
            sizeBytes = latest.length(),
            timestamp = latest.lastModified(),
            formattedDate = sdf.format(Date(latest.lastModified()))
        )
    }

    fun generateDiagnosticReport(): String {
        val itemsCount = _items.value.size
        val screenshotsCount = _items.value.count { it.isScreenshot }
        val categoriesCount = _categories.value.size
        val collectionsCount = _collections.value.size
        val recycledCount = _items.value.count { it.isRecycled }

        return buildString {
            appendLine("=== SMART SCREENSHOT ASSISTANT DIAGNOSTIC REPORT ===")
            appendLine("Generated At: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())}")
            appendLine("App Version: 1.0.0")
            appendLine("OS Version: Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Device Model: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("--- LIBRARY METRICS ---")
            appendLine("Total Indexed Items: $itemsCount")
            appendLine("Screenshots Detected: $screenshotsCount")
            appendLine("Active Categories: $categoriesCount")
            appendLine("Active Collections: $collectionsCount")
            appendLine("Recycled Items: $recycledCount")
            appendLine("Scan State: ${_scanProgress.value.state.name}")
            appendLine("--- PRIVACY NOTE ---")
            appendLine("Zero image file paths, personal image names, or extracted OCR text strings are included in this report.")
            appendLine("====================================================")
        }
    }

    private val badgeScope = CoroutineScope(Dispatchers.IO)

    private fun isOnMainThread(): Boolean {
        return try {
            val mainLooper = android.os.Looper.getMainLooper()
            mainLooper != null && android.os.Looper.myLooper() == mainLooper
        } catch (_: Exception) {
            false
        }
    }

    /**
     * One-way latch check for categories: permanently clears `isNew` once the folder
     * reaches [NEW_BADGE_DISMISS_THRESHOLD] non-hidden, non-recycled images.
     */
    fun checkAndClearNewCategoryBadge(categoryId: String) {
        val cached = _categories.value.find { it.id == categoryId }
            ?: _hiddenCategories.value.find { it.id == categoryId }
        if (cached != null && !cached.isNew) return

        val runCheck: () -> Unit = {
            try {
                if (categoryDao.isCategoryNew(categoryId)) {
                    val updatedItemCount = categoryDao.getNonHiddenImageCountForCategory(categoryId)
                    if (updatedItemCount >= NEW_BADGE_DISMISS_THRESHOLD) {
                        categoryDao.clearNewBadge(categoryId)
                        _categories.update { list ->
                            list.map { if (it.id == categoryId) it.copy(isNew = false) else it }
                        }
                        _hiddenCategories.update { list ->
                            list.map { if (it.id == categoryId) it.copy(isNew = false) else it }
                        }
                    }
                }
            } catch (_: Exception) {}
        }

        if (isOnMainThread()) {
            badgeScope.launch { runCheck() }
        } else {
            runCheck()
        }
    }

    /**
     * One-way latch check for collections: permanently clears `isNew` once the collection
     * reaches [NEW_BADGE_DISMISS_THRESHOLD] non-hidden, non-recycled images.
     */
    fun checkAndClearNewCollectionBadge(collectionId: String) {
        val cached = _collections.value.find { it.id == collectionId }
            ?: _hiddenCollections.value.find { it.id == collectionId }
        if (cached != null && !cached.isNew) return

        val runCheck: () -> Unit = {
            try {
                if (collectionDao.isCollectionNew(collectionId)) {
                    val updatedItemCount = collectionDao.getNonHiddenImageCountForCollection(collectionId)
                    if (updatedItemCount >= NEW_BADGE_DISMISS_THRESHOLD) {
                        collectionDao.clearNewBadge(collectionId)
                        _collections.update { list ->
                            list.map { if (it.id == collectionId) it.copy(isNew = false) else it }
                        }
                        _hiddenCollections.update { list ->
                            list.map { if (it.id == collectionId) it.copy(isNew = false) else it }
                        }
                    }
                }
            } catch (_: Exception) {}
        }

        if (isOnMainThread()) {
            badgeScope.launch { runCheck() }
        } else {
            runCheck()
        }
    }

    private fun checkAndClearEligibleNewBadges() {
        _categories.value.filter { it.isNew }.forEach { checkAndClearNewCategoryBadge(it.id) }
        _collections.value.filter { it.isNew }.forEach { checkAndClearNewCollectionBadge(it.id) }
    }

    private fun recalculateCategoryCounts() {
        val currentItems = _items.value.filterNot { it.isRecycled || it.isHidden }
        _categories.update { list ->
            list.map { cat ->
                val count = currentItems.count { it.categoryId == cat.id || cat.id in it.additionalCategoryIds }
                cat.copy(imageCount = count)
            }
        }
        val allHiddenItems = _hiddenItems.value
        _hiddenCategories.update { list ->
            list.map { cat ->
                val count = allHiddenItems.count { it.categoryId == cat.id || cat.id in it.additionalCategoryIds }
                cat.copy(imageCount = count)
            }
        }
    }

    private fun recalculateCollectionCounts() {
        val currentItems = _items.value.filterNot { it.isRecycled || it.isHidden }
        _collections.update { list ->
            list.map { col ->
                val count = when {
                    col.isFavoriteCollection -> currentItems.count { it.isFavorite }
                    col.isTaggedCollection || col.id == "col_tagged" -> currentItems.count { it.tags.isNotEmpty() }
                    else -> currentItems.count { col.id in it.collectionIds }
                }
                col.copy(imageCount = count)
            }
        }
        val allHiddenItems = _hiddenItems.value
        _hiddenCollections.update { list ->
            list.map { col ->
                val count = when {
                    col.isFavoriteCollection -> allHiddenItems.count { it.isFavorite }
                    col.isTaggedCollection || col.id == "col_tagged" -> allHiddenItems.count { it.tags.isNotEmpty() }
                    else -> allHiddenItems.count { col.id in it.collectionIds }
                }
                col.copy(imageCount = count)
            }
        }
    }
}
