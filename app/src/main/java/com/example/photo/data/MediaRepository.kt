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
import com.example.photo.engine.ai.FaceClusteringEngine
import com.example.photo.engine.ai.PreservedPersonMetadata
import com.example.photo.engine.ai.SemanticSceneClassification
import com.example.photo.engine.ai.SemanticVisionEngine
import com.example.photo.engine.cloud.CloudFaceClusteringEngine
import com.example.photo.engine.cloud.GoogleAccountManager
import com.example.photo.engine.cloud.GooglePhotosPickerRepository
import com.example.photo.engine.classification.ClassificationDecision
import com.example.photo.engine.classification.ContentTypeDetector
import com.example.photo.engine.classification.IntelligenceDecisionEngine
import com.example.photo.engine.classification.PurposeDetector
import com.example.photo.engine.db.PhotoDatabaseHelper
import com.example.photo.engine.db.dao.AnalysisDao
import com.example.photo.engine.db.dao.AnalysisRecord
import com.example.photo.engine.db.dao.CategoryDao
import com.example.photo.engine.db.dao.CloudMediaDao
import com.example.photo.engine.db.dao.CollectionDao
import com.example.photo.engine.db.dao.DetectedPersonInImage
import com.example.photo.engine.db.dao.GoogleCloudAccountDao
import com.example.photo.engine.db.dao.ImageEntity
import com.example.photo.engine.db.dao.ImageRecordDao
import com.example.photo.engine.db.dao.MemoryPreference
import com.example.photo.engine.db.dao.MomentDao
import com.example.photo.engine.db.dao.NotificationCategory
import com.example.photo.engine.db.dao.NotificationDao
import com.example.photo.engine.db.dao.NotificationEntity
import com.example.photo.engine.db.dao.NotificationType
import com.example.photo.engine.db.dao.OcrDao
import com.example.photo.engine.db.dao.PersonDao
import com.example.photo.engine.db.dao.PlaceCacheDao
import com.example.photo.engine.db.dao.VideoChapterDao
import com.example.photo.engine.db.dao.VideoProgressDao
import com.example.photo.engine.location.ExifLocationExtractor
import com.example.photo.engine.location.PlaceGeocoderRepository
import com.example.photo.engine.performance.ReindexLocationsWorker
import com.example.photo.engine.db.dao.VideoProgressEntity
import com.example.photo.engine.db.dao.ProcessingStage
import com.example.photo.engine.db.dao.QueueAndCheckpointDao
import com.example.photo.engine.db.dao.QueueCounts
import com.example.photo.engine.db.dao.QueueItem
import com.example.photo.engine.db.dao.QueuePriority
import com.example.photo.engine.db.dao.QueueState
import com.example.photo.engine.db.dao.ScanCheckpoint
import com.example.photo.engine.db.dao.SearchDao
import com.example.photo.engine.db.dao.ImageEmbeddingEntity
import com.example.photo.engine.db.dao.SemanticEmbeddingDao
import com.example.photo.engine.db.dao.SmartFolderDao
import com.example.photo.engine.db.dao.SmartFolderEntity
import com.example.photo.engine.performance.VisionIndexingWorker
import com.example.photo.engine.discovery.CuratedMoment
import com.example.photo.engine.discovery.DynamicCategoryDiscoveryEngine
import com.example.photo.engine.discovery.ClusteringEngine
import com.example.photo.engine.discovery.MomentGenerator
import com.example.photo.engine.features.FeatureExtractionEngine
import com.example.photo.engine.ingestion.MediaRenameRepository
import com.example.photo.engine.intelligence.DocumentClassifier
import com.example.photo.engine.intelligence.UnifiedImageIntelligenceEngine
import com.example.photo.engine.intelligence.VisualConceptValidator
import com.example.photo.engine.ingestion.DeltaSyncResult
import com.example.photo.engine.ingestion.FingerprintEngine
import com.example.photo.engine.ingestion.ImageIngestionEngine
import com.example.photo.engine.ingestion.SimilarityGroupingEngine
import com.example.photo.engine.learning.AccuracyMetrics
import com.example.photo.engine.learning.AdaptiveLearningEngine
import com.example.photo.engine.learning.CategoryProvenance
import com.example.photo.engine.learning.ConfidenceLevel
import com.example.photo.engine.learning.FeedbackType
import com.example.photo.engine.learning.UserFeedbackEngine
import com.example.photo.engine.learning.UserFeedbackRecord
import com.example.photo.engine.ocr.OfflineOcrEngine
import com.example.photo.engine.ocr.OcrResult
import com.example.photo.engine.performance.FaceIndexWorker
import com.example.photo.engine.performance.PerformanceManager
import com.example.photo.engine.performance.ReclassifyDocumentsWorker
import com.example.photo.engine.search.DuplicateGroup
import com.example.photo.engine.search.QueryRefinement
import com.example.photo.engine.search.SearchFilters
import com.example.photo.engine.search.SearchMatch
import com.example.photo.engine.search.SimilarImageResult
import com.example.photo.engine.search.SimilarityType
import com.example.photo.engine.search.SmartSearchEngine
import com.example.photo.engine.service.GlimpseNotificationCenter
import com.example.photo.engine.vault.HiddenVaultManager
import com.example.photo.engine.vault.VaultOperationResult
import com.example.photo.model.CategoryItem
import com.example.photo.model.CollectionItem
import com.example.photo.model.ScanProgressInfo
import com.example.photo.model.ScanState
import com.example.photo.model.ScreenshotItem
import com.example.photo.model.SortOrder
import com.example.photo.ui.components.ThumbnailCache
import com.example.photo.util.PermissionManager
import com.example.photo.util.ThumbnailCacheManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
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

        fun needsContentTypeRefresh(item: ScreenshotItem): Boolean =
            !item.isScreenshot && item.contentType in setOf("Mobile Screenshot", "Desktop/Web Capture")

        fun isAnalysisStale(item: ScreenshotItem): Boolean =
            isAnalysisStale(item.dateModified, item.analysisTimestamp, item.analysisVersion) ||
                needsContentTypeRefresh(item)

        fun inferSourcePlatformLabel(item: ScreenshotItem): String? {
            val combined = "${item.bucketName.orEmpty()} ${item.originalRelativePath.orEmpty()} ${item.filePath}".lowercase(Locale.ROOT)
            return when {
                combined.contains("whatsapp") -> "WhatsApp"
                combined.contains("instagram") -> "Instagram"
                combined.contains("pinterest") || combined.contains("pins") -> "Pinterest"
                combined.contains("telegram") -> "Telegram"
                combined.contains("dcim/camera") || item.bucketName.equals("Camera", ignoreCase = true) -> "Camera"
                combined.contains("download") -> "Downloads"
                item.isScreenshot -> "Device Screen"
                else -> item.bucketName?.takeIf { it.isNotBlank() }
            }
        }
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
    val personDao: PersonDao by lazy { PersonDao(db) }
    val momentDao: MomentDao by lazy { MomentDao(db) }
    val smartFolderDao: SmartFolderDao by lazy { SmartFolderDao(db) }
    val videoProgressDao: VideoProgressDao by lazy { VideoProgressDao(db) }
    val videoChapterDao: VideoChapterDao by lazy { VideoChapterDao(db) }
    val videoSkipSegmentDao: com.example.photo.engine.db.dao.VideoSkipSegmentDao by lazy {
        com.example.photo.engine.db.dao.VideoSkipSegmentDao(db)
    }
    val mediaAnnotationDao: com.example.photo.engine.db.dao.MediaAnnotationDao by lazy {
        com.example.photo.engine.db.dao.MediaAnnotationDao(db)
    }
    val notificationDao: NotificationDao by lazy { NotificationDao(db) }
    val placeCacheDao: PlaceCacheDao by lazy { PlaceCacheDao(db) }
    val semanticEmbeddingDao: SemanticEmbeddingDao by lazy { SemanticEmbeddingDao(db) }
    val promptHistoryDao: com.example.photo.engine.db.dao.PromptHistoryDao by lazy {
        com.example.photo.engine.db.dao.PromptHistoryDao(db)
    }
    val semanticVisionEngine: SemanticVisionEngine by lazy { SemanticVisionEngine(context) }
    val placeGeocoderRepository: PlaceGeocoderRepository by lazy {
        PlaceGeocoderRepository(context, placeCacheDao)
    }
    val googleCloudAccountDao: GoogleCloudAccountDao by lazy { GoogleCloudAccountDao(db) }
    val cloudMediaDao: CloudMediaDao by lazy { CloudMediaDao(db) }
    val googleAccountManager: GoogleAccountManager by lazy {
        GoogleAccountManager(context, googleCloudAccountDao, cloudMediaDao)
    }
    val googlePhotosPickerRepository: GooglePhotosPickerRepository by lazy {
        GooglePhotosPickerRepository(context, googleAccountManager, googleCloudAccountDao, cloudMediaDao)
    }
    val googleDriveCloudSyncEngine: com.example.photo.engine.cloud.GoogleDriveCloudSyncEngine by lazy {
        com.example.photo.engine.cloud.GoogleDriveCloudSyncEngine(
            context,
            googleAccountManager,
            googleCloudAccountDao,
            cloudMediaDao
        )
    }
    val takeoutArchiveImporter: com.example.photo.engine.cloud.TakeoutArchiveImporter by lazy {
        com.example.photo.engine.cloud.TakeoutArchiveImporter(context, cloudMediaDao)
    }
    val b2VaultManager: com.example.photo.engine.cloud.B2VaultManager by lazy {
        com.example.photo.engine.cloud.B2VaultManager(db, googleAccountManager.tokenVault)
    }
    val b2StreamRepository: com.example.photo.engine.cloud.B2StreamRepository by lazy {
        com.example.photo.engine.cloud.B2StreamRepository(
            context,
            b2VaultManager,
            cloudMediaDao,
            googleAccountManager.tokenVault
        )
    }
    val trashSyncReconciler: com.example.photo.engine.storage.TrashSyncReconciler by lazy {
        com.example.photo.engine.storage.TrashSyncReconciler(
            context = context,
            db = db,
            imageRecordDao = imageRecordDao,
            onReconciled = { systemTrash, dbMutated ->
                _systemTrashedItemsCache.value = systemTrash
                if (dbMutated) {
                    reloadItemsAndRecycleBin(useCachedSystemTrash = true)
                } else {
                    _recycledItems.value = mergeSystemAndDbRecycleBin(
                        systemTrash = systemTrash,
                        dbRecycled = runCatching { imageRecordDao.getAllRecycledImages() }.getOrDefault(emptyList())
                    )
                }
            }
        )
    }

    private val _systemTrashedItemsCache = MutableStateFlow<List<ScreenshotItem>?>(null)

    private fun mergeSystemAndDbRecycleBin(
        systemTrash: List<ScreenshotItem>,
        dbRecycled: List<ScreenshotItem>
    ): List<ScreenshotItem> {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            val dbById = dbRecycled.associateBy { it.id }
            return systemTrash.map { sysItem ->
                val rich = dbById[sysItem.id]
                if (rich != null) {
                    rich.copy(
                        uri = sysItem.uri,
                        isRecycled = true,
                        recycledAt = sysItem.recycledAt ?: rich.recycledAt,
                        expiresAtTimestampMs = sysItem.expiresAtTimestampMs ?: rich.expiresAtTimestampMs
                    )
                } else {
                    sysItem
                }
            }
        }
        return dbRecycled
    }

    suspend fun reconcileSystemRecycleBinNow(): List<ScreenshotItem> =
        trashSyncReconciler.reconcileNow("lifecycle_or_action")
    val networkConnectivityMonitor: com.example.photo.engine.cloud.NetworkConnectivityMonitor by lazy {
        com.example.photo.engine.cloud.NetworkConnectivityMonitor(context)
    }
    val isOnline: StateFlow<Boolean> get() = networkConnectivityMonitor.isOnline
    val cloudFaceClusteringEngine: CloudFaceClusteringEngine by lazy {
        CloudFaceClusteringEngine(context, cloudMediaDao)
    }
    @Volatile
    private var cachedNotificationPrefs: NotificationPreferences = NotificationPreferences()
    private val notificationPrefsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile
    private var hasStartedNotificationPrefsSync = false

    private val externalBackupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val externalBackupWriteMutex = Mutex()
    private val vaultOpMutex = Mutex()
    @Volatile
    private var autoExternalBackupJob: Job? = null
    private val _externalBackupSummary = MutableStateFlow<ExternalBackupSummary?>(null)
    val externalBackupSummary: StateFlow<ExternalBackupSummary?> = _externalBackupSummary.asStateFlow()

    val notificationCenter: GlimpseNotificationCenter by lazy {
        startNotificationPrefsSyncIfNeeded()
        GlimpseNotificationCenter(
            dao = notificationDao,
            appContext = context,
            preferencesProvider = { cachedNotificationPrefs }
        )
    }

    private fun startNotificationPrefsSyncIfNeeded() {
        if (hasStartedNotificationPrefsSync) return
        hasStartedNotificationPrefsSync = true
        notificationPrefsScope.launch {
            try {
                userPreferencesRepository.notificationPreferencesFlow.collect { prefs ->
                    cachedNotificationPrefs = prefs
                    com.example.photo.engine.service.NotificationHelper.syncChannelBadges(context, prefs.badgeMode)
                }
            } catch (_: Throwable) {}
        }
    }
    val faceClusteringEngine: FaceClusteringEngine by lazy { FaceClusteringEngine(context, personDao) }
    val faceClusterRepository: FaceClusterRepository by lazy { FaceClusterRepository() }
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
    private val appPreferences: AppPreferences by lazy { AppPreferences(context) }
    val myFaceClusterId: StateFlow<Long?> get() = appPreferences.myFaceClusterId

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

    private val _activeScreenshots = MutableStateFlow<List<ScreenshotItem>>(emptyList())
    val activeScreenshots: StateFlow<List<ScreenshotItem>> = _activeScreenshots.asStateFlow()

    private val _activeVideos = MutableStateFlow<List<VideoMediaItem>>(emptyList())
    val activeVideos: StateFlow<List<VideoMediaItem>> = _activeVideos.asStateFlow()

    private val _activeVideoItems = MutableStateFlow<List<ScreenshotItem>>(emptyList())
    val activeVideoItems: StateFlow<List<ScreenshotItem>> = _activeVideoItems.asStateFlow()

    private val _recycledItems = MutableStateFlow<List<ScreenshotItem>>(emptyList())
    val recycledItems: StateFlow<List<ScreenshotItem>> = _recycledItems.asStateFlow()

    private val _hiddenItems = MutableStateFlow<List<ScreenshotItem>>(emptyList())
    val hiddenItems: StateFlow<List<ScreenshotItem>> = _hiddenItems.asStateFlow()

    private val _archivedItems = MutableStateFlow<List<ScreenshotItem>>(emptyList())
    val archivedItems: StateFlow<List<ScreenshotItem>> = _archivedItems.asStateFlow()

    private val _duplicateItems = MutableStateFlow<List<ScreenshotItem>>(emptyList())
    val duplicateItems: StateFlow<List<ScreenshotItem>> = _duplicateItems.asStateFlow()
    val duplicateCount: Flow<Int> = _duplicateItems.map { it.size }

    private val _similarItems = MutableStateFlow<List<ScreenshotItem>>(emptyList())
    val similarItems: StateFlow<List<ScreenshotItem>> = _similarItems.asStateFlow()
    val similarCount: Flow<Int> = _similarItems.map { it.size }

    val oldImageItems: Flow<List<ScreenshotItem>> = items.map { list ->
        val cutoffMs = SimilarityGroupingEngine.computeOldImagesCutoffMs()
        SimilarityGroupingEngine.filterOldImages(list, cutoffMs)
    }
    val oldImagesCount: Flow<Int> = oldImageItems.map { it.size }

    val largeImageItems: Flow<List<ScreenshotItem>> = items.map { list ->
        com.example.photo.engine.editor.LosslessImageCompressor.filterLargeImages(list)
    }
    val largeImagesCount: Flow<Int> = largeImageItems.map { it.size }

    fun applyCompressedReplacements(replacedIdsToNewSizes: Map<Long, Long>) {
        if (replacedIdsToNewSizes.isEmpty()) return
        val nowMs = System.currentTimeMillis()
        replacedIdsToNewSizes.forEach { (id, newSize) ->
            val existing = _items.value.find { it.id == id }
            if (existing != null) {
                try {
                    imageRecordDao.updateMetadata(
                        id = id,
                        dateModified = nowMs,
                        sizeBytes = newSize,
                        width = existing.width,
                        height = existing.height
                    )
                } catch (_: Throwable) {}
            }
        }
        _items.value = _items.value.map { item ->
            val newSize = replacedIdsToNewSizes[item.id]
            if (newSize != null) item.copy(sizeBytes = newSize, dateModified = nowMs) else item
        }
    }

    private val _failedItems = MutableStateFlow<List<ScreenshotItem>>(emptyList())
    val failedItems: StateFlow<List<ScreenshotItem>> = _failedItems.asStateFlow()
    val failedCount: Flow<Int> = _failedItems.map { it.size }

    private val _blurryItems = MutableStateFlow<List<ScreenshotItem>>(emptyList())
    val blurryItems: StateFlow<List<ScreenshotItem>> = _blurryItems.asStateFlow()
    val blurryCount: Flow<Int> = _blurryItems.map { it.size }

    fun markImagesNotBlurry(ids: Set<Long>) {
        if (ids.isEmpty()) return
        try {
            imageRecordDao.clearBlurryFlag(ids)
            _blurryItems.value = _blurryItems.value.filterNot { it.id in ids }
        } catch (_: Exception) {}
    }

    suspend fun runBlurBackfillBatch(limit: Int = 150): Int = withContext(Dispatchers.Default) {
        val candidates = try {
            imageRecordDao.getUnscannedBlurCandidates(limit)
        } catch (_: Exception) {
            return@withContext 0
        }
        var evaluated = 0
        for ((id, uri) in candidates) {
            val bmp = try {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 }
                    android.graphics.BitmapFactory.decodeStream(stream, null, opts)
                }
            } catch (_: Exception) {
                null
            } ?: continue
            try {
                val res = com.example.photo.engine.ai.BlurDetector.evaluateBitmap(bmp, isScreenshot = false)
                imageRecordDao.updateBlurScore(id, res.sharpnessScore, res.isBlurry)
                evaluated++
            } finally {
                if (!bmp.isRecycled) bmp.recycle()
            }
        }
        if (evaluated > 0) {
            try {
                _blurryItems.value = imageRecordDao.getBlurryImages()
            } catch (_: Exception) {}
        }
        evaluated
    }

    private val _isRetryingFailed = MutableStateFlow(false)
    val isRetryingFailed: StateFlow<Boolean> = _isRetryingFailed.asStateFlow()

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

    private val _recentCollectionIds = MutableStateFlow<List<String>>(
        runCatching {
            context.getSharedPreferences("glimpse_prefs", Context.MODE_PRIVATE)
                .getString("recent_album_ids_csv", "")
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?: emptyList()
        }.getOrDefault(emptyList())
    )
    val recentCollectionIds: StateFlow<List<String>> = _recentCollectionIds.asStateFlow()

    private fun recordRecentCollection(collectionId: String) {
        @Suppress("SENSELESS_COMPARISON")
        if (_recentCollectionIds == null || context == null || collectionId.isBlank()) return
        val updated = (listOf(collectionId) + _recentCollectionIds.value.filterNot { it == collectionId }).take(8)
        _recentCollectionIds.value = updated
        runCatching {
            context.getSharedPreferences("glimpse_prefs", Context.MODE_PRIVATE)
                .edit()
                .putString("recent_album_ids_csv", updated.joinToString(","))
                .apply()
        }
    }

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
        _allExistingTags.value = com.example.photo.engine.intelligence.OcrTagCleaner
            .sanitizeTags(set.toList(), limit = 250)
            .sorted()
    }

    private val _hiddenCollections = MutableStateFlow<List<CollectionItem>>(emptyList())
    val hiddenCollections: StateFlow<List<CollectionItem>> = _hiddenCollections.asStateFlow()

    private val _scanProgress = MutableStateFlow(ScanProgressInfo())
    val scanProgress: StateFlow<ScanProgressInfo> = _scanProgress.asStateFlow()

    private val scanEtaCalculator = com.example.photo.model.ScanEtaCalculator()
    private val fullPipelineEtaEstimator = com.example.photo.model.FullPipelineEtaEstimator()

    @Volatile
    private var lastScanProgressEmitMs: Long = 0L

    private val _isPaused = MutableStateFlow(false)
    val isPaused: StateFlow<Boolean> = _isPaused.asStateFlow()

    private val _isScanningFaces = MutableStateFlow(false)
    val isScanningFaces: StateFlow<Boolean> = _isScanningFaces.asStateFlow()

    private val _faceScanProgress = MutableStateFlow(com.example.photo.engine.ai.FaceScanProgressState())
    val faceScanProgress: StateFlow<com.example.photo.engine.ai.FaceScanProgressState> = _faceScanProgress.asStateFlow()

    @Volatile
    private var hasTriggeredEmptyPeopleRecovery = false

    @Volatile
    private var faceScanJob: Job? = null

    private val _latestActivityBanner = MutableStateFlow<SmartActivityBanner?>(null)
    val latestActivityBanner: StateFlow<SmartActivityBanner?> = _latestActivityBanner.asStateFlow()

    val notifications: StateFlow<List<NotificationEntity>> get() = notificationCenter.notifications
    val unreadNotificationCount: Flow<Int> get() = notificationCenter.unreadCount
    val latestPopupNotification: StateFlow<NotificationEntity?> get() = notificationCenter.latestPopupNotification
    val bannerNotificationEvents: SharedFlow<NotificationEntity> get() = notificationCenter.bannerEvents
    val notificationPreferences: Flow<NotificationPreferences> get() = userPreferencesRepository.notificationPreferencesFlow

    private val _curatedMoments = MutableStateFlow<List<CuratedMoment>>(emptyList())
    val curatedMoments: StateFlow<List<CuratedMoment>> = _curatedMoments.asStateFlow()

    private val _imageFaceMemoryPrefs = MutableStateFlow<Map<Long, List<com.example.photo.engine.db.dao.MemoryPreference>>>(emptyMap())
    val imageFaceMemoryPrefs: StateFlow<Map<Long, List<com.example.photo.engine.db.dao.MemoryPreference>>> = _imageFaceMemoryPrefs.asStateFlow()
    @Volatile
    private var hasLoadedMomentsOnce = false

    private val autoIndexMutex = Mutex()

    fun dismissActivityBanner() {
        _latestActivityBanner.value = null
        notificationCenter.dismissPopup()
    }

    private fun currentNotificationPrefs(): NotificationPreferences {
        @Suppress("SENSELESS_COMPARISON")
        return if (cachedNotificationPrefs != null) cachedNotificationPrefs else NotificationPreferences()
    }

    fun logActivityNotification(
        title: String,
        message: String,
        type: NotificationType,
        targetRoute: String? = null,
        itemCount: Int = 1,
        showPopup: Boolean = type.defaultShowPopup,
        coalesceKey: String? = GlimpseNotificationCenter.defaultCoalesceKey(type, targetRoute)
    ) {
        try {
            @Suppress("SENSELESS_COMPARISON")
            if (context == null) return
            notificationCenter.emit(
                title = title,
                message = message,
                type = type,
                targetRoute = targetRoute,
                itemCount = itemCount,
                showPopup = showPopup,
                coalesceKey = coalesceKey
            )
        } catch (_: Throwable) {}
    }

    suspend fun setNotificationCategoryEnabled(category: NotificationCategory, enabled: Boolean) {
        userPreferencesRepository.setNotificationCategoryEnabled(category, enabled)
    }

    suspend fun setNotificationToggle(toggle: NotificationToggleKey, enabled: Boolean) {
        userPreferencesRepository.setNotificationToggle(toggle, enabled)
    }

    fun isScanCompletionNotificationAllowed(): Boolean =
        currentNotificationPrefs().isTypeEnabled(NotificationType.SCAN_COMPLETE)

    fun dismissPopupNotification() = notificationCenter.dismissPopup()

    fun markNotificationRead(id: Long) = notificationCenter.markRead(id)

    fun markAllNotificationsRead() = notificationCenter.markAllRead()

    fun deleteNotification(id: Long) = notificationCenter.deleteById(id)

    fun clearAllNotifications() = notificationCenter.clearAll()

    fun setScanProgress(progress: ScanProgressInfo) {
        _scanProgress.value = progress
    }

    fun reloadItemsAndRecycleBin(useCachedSystemTrash: Boolean = false) {
        try { imageRecordDao.reconcileDuplicateFlags() } catch (_: Exception) {}
        try { SimilarityGroupingEngine.reconcile(imageRecordDao, semanticEmbeddingDao) } catch (_: Exception) {}
        val active = try { imageRecordDao.getAllActiveImages() } catch (_: Exception) { emptyList() }
        val dbVideoItems = try {
            imageRecordDao.getActiveVideos()
        } catch (_: Exception) { emptyList() }
        val dbVideos = dbVideoItems.map { item ->
            val resolvedFolder = item.bucketName?.takeIf { it.isNotBlank() }
                ?: File(item.filePath).parentFile?.name
                ?: "Videos"
            val resolvedBucketId = item.bucketId?.takeIf { it.isNotBlank() }
                ?: resolvedFolder.lowercase(Locale.ROOT)
            VideoMediaItem(
                id = item.id,
                uri = item.uri,
                filePath = item.filePath,
                filename = item.filename,
                durationMs = item.durationMs,
                sizeBytes = item.sizeBytes,
                width = item.width,
                height = item.height,
                dateAdded = item.dateAdded,
                bucketName = resolvedFolder,
                bucketId = resolvedBucketId,
                relativePath = item.originalRelativePath
            )
        }
        val screenshots = try {
            imageRecordDao.getActiveScreenshots().let { queried ->
                if (queried.isEmpty() && active.any { it.isScreenshot && !it.isVideo }) {
                    active.filter { it.isScreenshot && !it.isVideo }
                } else queried
            }
        } catch (_: Exception) {
            active.filter { it.isScreenshot && !it.isVideo }
        }
        val recycledDb = try { imageRecordDao.getAllRecycledImages() } catch (_: Exception) { emptyList() }
        @Suppress("SENSELESS_COMPARISON")
        val cachedSystemTrash = if (_systemTrashedItemsCache != null) _systemTrashedItemsCache.value else null
        val recycled = if (cachedSystemTrash != null) {
            mergeSystemAndDbRecycleBin(cachedSystemTrash, recycledDb)
        } else {
            recycledDb
        }
        val hidden = try { imageRecordDao.getAllHiddenImages() } catch (_: Exception) { emptyList() }
        val archived = try { imageRecordDao.getAllArchivedImages() } catch (_: Exception) { emptyList() }
        val duplicatesRaw = try { imageRecordDao.getDuplicateImages() } catch (_: Exception) { emptyList() }
        val duplicates = if (duplicatesRaw.any { it.sizeBytes <= 0L }) {
            duplicatesRaw.map { item ->
                if (item.sizeBytes > 0L) item else {
                    val resolvedSize = resolveItemByteSizeFallback(item)
                    if (resolvedSize > 0L) {
                        runCatching {
                            imageRecordDao.updateMetadata(item.id, item.dateModified, resolvedSize, item.width, item.height)
                        }
                        item.copy(sizeBytes = resolvedSize)
                    } else item
                }
            }
        } else duplicatesRaw
        val similar = try { imageRecordDao.getSimilarPhotoItems() } catch (_: Exception) { emptyList() }
        val failed = try { imageRecordDao.getFailedImages() } catch (_: Exception) { emptyList() }
        _items.value = active
        @Suppress("SENSELESS_COMPARISON")
        if (_activeScreenshots != null) {
            _activeScreenshots.value = screenshots
        }
        @Suppress("SENSELESS_COMPARISON")
        if (_activeVideos != null) {
            _activeVideos.value = dbVideos
        }
        @Suppress("SENSELESS_COMPARISON")
        if (_activeVideoItems != null) {
            _activeVideoItems.value = dbVideoItems
        }
        _recycledItems.value = recycled
        _hiddenItems.value = hidden
        @Suppress("SENSELESS_COMPARISON")
        if (_archivedItems != null) {
            _archivedItems.value = archived
        }
        @Suppress("SENSELESS_COMPARISON")
        if (_duplicateItems != null) {
            _duplicateItems.value = duplicates
        }
        @Suppress("SENSELESS_COMPARISON")
        if (_similarItems != null) {
            _similarItems.value = similar
        }
        @Suppress("SENSELESS_COMPARISON")
        if (_failedItems != null) {
            _failedItems.value = failed
        }
        @Suppress("SENSELESS_COMPARISON")
        if (_blurryItems != null) {
            _blurryItems.value = active.filter { it.isBlurry && !it.isVideo }
        }
        @Suppress("SENSELESS_COMPARISON")
        if (_totalIndexedCount != null) {
            _totalIndexedCount.value = active.size + recycled.size + hidden.size
        }
        if (active.isNotEmpty() || recycled.isNotEmpty() || hidden.isNotEmpty()) {
            markInitialScanCompletedAsync()
        }
        recalculateCollectionCounts()
        updateAllExistingTags()
        reloadPeopleClusters()
        reloadCuratedMoments()
        prewarmMissingThumbnails()
    }

    fun reloadCuratedMoments() {
        try {
            @Suppress("SENSELESS_COMPARISON")
            if (_curatedMoments == null) return
            val prevActiveKeys = _curatedMoments.value
                .filter { !it.isSuggested }
                .map { it.clusterKey }
                .toSet()
            val faceMemoryPrefs = try {
                personDao.getImageFaceMemoryPreferences()
            } catch (_: Throwable) {
                emptyMap()
            }
            _imageFaceMemoryPrefs.value = faceMemoryPrefs
            val synced = MomentGenerator.syncAndLoadCuratedMoments(
                dao = momentDao,
                activeItems = _items.value,
                imagePreferences = faceMemoryPrefs,
                personImageIdsProvider = { pid ->
                    try {
                        personDao.getImageIdsForPerson(pid)
                    } catch (_: Throwable) {
                        emptyList()
                    }
                }
            )
            _curatedMoments.value = synced
            if (hasLoadedMomentsOnce) {
                val newlyCurated = synced.filter { !it.isSuggested && it.clusterKey !in prevActiveKeys }
                val latest = newlyCurated.firstOrNull()
                if (latest != null) {
                    val count = latest.items.size
                    val subtitleTitle = latest.customTitle?.takeIf { it.isNotBlank() } ?: latest.dateLabel
                    logActivityNotification(
                        title = "New Moment ready: ${latest.dateLabel}",
                        message = "$subtitleTitle ($count items)",
                        type = NotificationType.MOMENT_CURATED,
                        targetRoute = "moment:${latest.clusterKey}",
                        itemCount = count
                    )
                }
            }
            hasLoadedMomentsOnce = true
        } catch (_: Exception) {}
    }

    fun createCustomMoment(title: String?, imageIds: Set<Long>): Long {
        if (imageIds.isEmpty()) return -1L
        val selected = _items.value.filter { it.id in imageIds }
        val latestTs = selected.maxOfOrNull { MomentGenerator.normalizeEpochMillis(it.dateAdded) }
            ?: System.currentTimeMillis()
        val dateLabel = MomentGenerator.formatDateLabel(latestTs)
        val dateRange = MomentGenerator.formatDateRange(selected, dateLabel)
        val id = momentDao.createCustomMoment(
            title = title,
            dateLabel = dateLabel,
            timestamp = latestTs,
            imageIds = imageIds.toList(),
            subtitleDateRange = dateRange
        )
        reloadCuratedMoments()
        if (id > 0L) {
            val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() } ?: dateLabel
            logActivityNotification(
                title = "Moment created: $cleanTitle",
                message = "${imageIds.size} item${if (imageIds.size == 1) "" else "s"} added to Moments",
                type = NotificationType.MOMENT_CURATED,
                targetRoute = "moments",
                itemCount = imageIds.size,
                showPopup = false
            )
        }
        return id
    }

    fun renameMoment(momentId: Long, newTitle: String?) {
        momentDao.updateTitle(momentId, newTitle)
        reloadCuratedMoments()
    }

    fun cycleMomentLayout(momentId: Long) {
        val current = _curatedMoments.value.find { it.momentId == momentId }?.layoutStyle
            ?: com.example.photo.engine.db.dao.MomentLayoutStyle.HERO_COLLAGE
        momentDao.updateLayoutStyle(momentId, current.next())
        reloadCuratedMoments()
    }

    fun setMomentSharedState(momentId: Long, isShared: Boolean) {
        val existingToken = _curatedMoments.value.find { it.momentId == momentId }?.shareToken
        momentDao.setSharedState(momentId, isShared, existingToken)
        reloadCuratedMoments()
    }

    fun setMomentAutoAddClusters(momentId: Long, clusterIds: Set<Long>) {
        momentDao.setAutoAddClusterIds(momentId, clusterIds)
        reloadCuratedMoments()
    }

    fun setMomentNotifyActivity(momentId: Long, enabled: Boolean) {
        momentDao.setNotifyNewActivity(momentId, enabled)
        reloadCuratedMoments()
    }

    fun dismissMomentActivityBanner(momentId: Long) {
        momentDao.dismissActivityBanner(momentId)
        reloadCuratedMoments()
    }

    fun updateMomentMembers(momentId: Long, members: List<String>) {
        momentDao.updateMembers(momentId, members)
        reloadCuratedMoments()
    }

    fun addMomentComment(momentId: Long, authorLabel: String, message: String) {
        if (message.isBlank()) return
        momentDao.addMomentActivity(momentId, authorLabel, message)
    }

    fun getMomentActivities(momentId: Long): List<com.example.photo.engine.db.dao.MomentActivityRecord> {
        return try {
            momentDao.getMomentActivities(momentId)
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun updateMomentItems(momentId: Long, imageIds: Set<Long>) {
        if (imageIds.isEmpty()) {
            momentDao.hideMoment(momentId)
        } else {
            momentDao.setMomentImages(momentId, imageIds.toList())
        }
        reloadCuratedMoments()
    }

    fun promoteMomentSuggestion(momentId: Long) {
        momentDao.promoteSuggestion(momentId)
        reloadCuratedMoments()
    }

    fun hideOrDismissMoment(momentId: Long) {
        momentDao.hideMoment(momentId)
        reloadCuratedMoments()
    }

    suspend fun reclassifySmartDocuments() = withContext(Dispatchers.Default) {
        val active = _items.value.ifEmpty {
            try { imageRecordDao.getAllActiveImages() } catch (_: Throwable) { emptyList() }
        }.filter { !it.isHidden && !it.isRecycled && !it.isArchived }

        val builtInGroups = DocumentClassifier.classifyBuiltInGroups(active)
        for (group in builtInGroups) {
            smartFolderDao.replaceAutoMemberships(group.id, group.items.map { it.id }.toSet())
        }

        val customFolders = smartFolderDao.getFoldersSnapshot()
            .filter { !it.isSystemFolder && it.isAutoDetectEnabled && it.matchLabels.isNotEmpty() }
        val storedSemanticEmbeddings = try {
            semanticEmbeddingDao.getAllEmbeddings(SemanticVisionEngine.EMBEDDING_DIM)
        } catch (_: Throwable) {
            emptyMap()
        }
        for (folder in customFolders) {
            val keywordIds = VisualConceptValidator.findMatchingItems(active, folder.matchLabels)
                .map { it.id }
                .toSet()
            val semanticIds = if (storedSemanticEmbeddings.isNotEmpty()) {
                val qVec = try {
                    semanticVisionEngine.encodeText(folder.name)
                } catch (_: Throwable) {
                    FloatArray(0)
                }
                if (qVec.isNotEmpty()) {
                    VisualConceptValidator.findSemanticMatchingIds(qVec, storedSemanticEmbeddings)
                } else {
                    emptySet()
                }
            } else {
                emptySet()
            }
            smartFolderDao.replaceAutoMemberships(folder.id, keywordIds + semanticIds)
        }
    }

    suspend fun matchSmartFolderSemantically(folderName: String, labels: List<String>): Set<Long> =
        withContext(Dispatchers.Default) {
            val stored = try {
                semanticEmbeddingDao.getAllEmbeddings(SemanticVisionEngine.EMBEDDING_DIM)
            } catch (_: Throwable) {
                emptyMap()
            }
            if (stored.isEmpty()) return@withContext emptySet()
            val queryText = folderName.trim().ifBlank { labels.firstOrNull().orEmpty() }
            if (queryText.isBlank()) return@withContext emptySet()
            val qVec = semanticVisionEngine.encodeText(queryText)
            if (qVec.isEmpty()) return@withContext emptySet()
            VisualConceptValidator.findSemanticMatchingIds(qVec, stored)
        }

    suspend fun processNextVisionBatch(batchLimit: Int = VisionIndexingWorker.DEFAULT_BATCH_SIZE): Boolean {
        return try {
            val policy = performanceManager.determinePolicy(
                resourceState = performanceManager.checkResourceState()
            )
            if (policy.shouldPauseAnalysis) return false
            if (!semanticVisionEngine.isImageReady) return false
            val active = withContext(Dispatchers.IO) {
                val base = _items.value.ifEmpty { imageRecordDao.getAllActiveImages() }
                val device = try { getAllDevicePhotosSnapshotForFaces(forceMediaStoreRefresh = false) } catch (_: Throwable) { emptyList() }
                (base + device).distinctBy { it.id }.filter { !it.isRecycled && !it.isHidden && !it.isArchived }
            }
            val alreadyIndexed = withContext(Dispatchers.IO) {
                semanticEmbeddingDao.getIndexedImageIds(SemanticVisionEngine.MULTIMODAL_MODEL_VERSION)
            }
            val pending = active.filter { it.id !in alreadyIndexed }
            val effectiveLimit = minOf(batchLimit, policy.batchSize.coerceAtLeast(1) * 2)
            val batch = pending.take(effectiveLimit)
            if (batch.isEmpty()) {
                if (appPreferences.getIntelligenceEngineVersion() < AppPreferences.CURRENT_INTELLIGENCE_ENGINE_VERSION) {
                    appPreferences.setIntelligenceEngineVersion(AppPreferences.CURRENT_INTELLIGENCE_ENGINE_VERSION)
                }
                return false
            }

            var indexedCount = 0
            val yieldDelayMs = policy.thermalYieldDelayMs.coerceAtLeast(120L)
            for (item in batch) {
                val bmp = withContext(Dispatchers.IO) { loadBitmapFromUri(item.uri) } ?: continue
                try {
                    val vec = semanticVisionEngine.encodeImageMultiCrop(bmp)
                    if (vec.isNotEmpty()) {
                        val scene = semanticVisionEngine.classifySceneEmbedding(vec)
                        withContext(Dispatchers.IO) {
                            semanticEmbeddingDao.upsertEmbedding(
                                ImageEmbeddingEntity(
                                    imageId = item.id,
                                    dimension = vec.size,
                                    embeddingBlob = SemanticEmbeddingDao.floatArrayToBytes(vec),
                                    topSceneLabel = scene?.primaryLabel,
                                    topSceneScore = scene?.bestScore ?: 0f,
                                    secondSceneScore = scene?.secondBestScore ?: 0f,
                                    sceneMargin = scene?.margin ?: 0f,
                                    modelVersion = SemanticVisionEngine.MULTIMODAL_MODEL_VERSION
                                )
                            )
                            analysisDao.saveEmbedding(item.id, vec)
                        }
                        indexedCount++
                    }
                } catch (_: Throwable) {
                } finally {
                    if (!bmp.isRecycled) bmp.recycle()
                }
                com.example.photo.engine.performance.UiInteractionMonitor.throttleIfUserInteracting()
                kotlinx.coroutines.delay(yieldDelayMs)
            }
            if (indexedCount > 0) {
                try { reclassifySmartDocuments() } catch (_: Throwable) {}
                try {
                    SimilarityGroupingEngine.reconcile(imageRecordDao, semanticEmbeddingDao)
                    @Suppress("SENSELESS_COMPARISON")
                    if (_similarItems != null) {
                        _similarItems.value = imageRecordDao.getSimilarPhotoItems()
                    }
                } catch (_: Throwable) {}
            }
            val remaining = (pending.size - batch.size).coerceAtLeast(0)
            if (remaining == 0) {
                if (appPreferences.getIntelligenceEngineVersion() < AppPreferences.CURRENT_INTELLIGENCE_ENGINE_VERSION) {
                    appPreferences.setIntelligenceEngineVersion(AppPreferences.CURRENT_INTELLIGENCE_ENGINE_VERSION)
                }
            }
            if (remaining == 0 && indexedCount > 0) {
                logActivityNotification(
                    title = "Visual AI index ready",
                    message = "MobileCLIP scene recognition & natural-language search updated",
                    type = NotificationType.SCAN_COMPLETE,
                    targetRoute = "search",
                    itemCount = indexedCount
                )
            }
            // Stop chaining if this batch made zero forward progress (e.g., unreadable files)
            indexedCount > 0 && remaining > 0
        } catch (e: Throwable) {
            android.util.Log.w("MediaRepository", "Vision indexing batch failed: ${e.message}")
            false
        }
    }

    private val devicePhotoCache = java.util.concurrent.ConcurrentHashMap<Long, ScreenshotItem>()

    private fun refreshDevicePhotoCacheFromMediaStore(): List<ScreenshotItem> {
        if (!PermissionManager.hasMediaReadAccess(context)) return emptyList()
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATA,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.DATE_MODIFIED,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.MIME_TYPE
        )
        val discovered = ArrayList<ScreenshotItem>()
        try {
            val cursor = context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                "${MediaStore.Images.Media.MIME_TYPE} LIKE ?",
                arrayOf("image/%"),
                "${MediaStore.Images.Media.DATE_ADDED} DESC"
            )
            cursor?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = c.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
                val dataCol = c.getColumnIndex(MediaStore.Images.Media.DATA)
                val addedCol = c.getColumnIndex(MediaStore.Images.Media.DATE_ADDED)
                val modCol = c.getColumnIndex(MediaStore.Images.Media.DATE_MODIFIED)
                val widthCol = c.getColumnIndex(MediaStore.Images.Media.WIDTH)
                val heightCol = c.getColumnIndex(MediaStore.Images.Media.HEIGHT)
                val sizeCol = c.getColumnIndex(MediaStore.Images.Media.SIZE)
                val mimeCol = c.getColumnIndex(MediaStore.Images.Media.MIME_TYPE)

                while (c.moveToNext()) {
                    val id = c.getLong(idCol)
                    val filePath = if (dataCol != -1 && !c.isNull(dataCol)) c.getString(dataCol).orEmpty() else ""
                    val filename = if (nameCol != -1 && !c.isNull(nameCol)) c.getString(nameCol).orEmpty() else "IMG_$id"
                    val mime = if (mimeCol != -1 && !c.isNull(mimeCol)) c.getString(mimeCol) else null
                    val sizeBytes = if (sizeCol != -1 && !c.isNull(sizeCol)) c.getLong(sizeCol) else 0L
                    val width = if (widthCol != -1 && !c.isNull(widthCol)) c.getInt(widthCol) else 0
                    val lowerPath = filePath.lowercase(Locale.ROOT)
                    if (filename.startsWith(".") ||
                        lowerPath.contains("/.") ||
                        lowerPath.contains(".thumbnails") ||
                        lowerPath.contains(".glimpse_vault") ||
                        lowerPath.contains("/.trash") ||
                        !ImageIngestionEngine.isSupportedMediaAsset(mime, filename, filePath) ||
                        (sizeBytes <= 0L && width <= 0)
                    ) {
                        continue
                    }
                    val addedMs = if (addedCol != -1 && !c.isNull(addedCol)) c.getLong(addedCol) * 1000L else 0L
                    val modMs = if (modCol != -1 && !c.isNull(modCol)) c.getLong(modCol) * 1000L else addedMs
                    val item = ScreenshotItem(
                        id = id,
                        uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id),
                        filePath = filePath,
                        filename = filename,
                        dateAdded = addedMs,
                        dateModified = modMs,
                        width = width,
                        height = if (heightCol != -1 && !c.isNull(heightCol)) c.getInt(heightCol) else 0,
                        sizeBytes = sizeBytes,
                        originalMimeType = mime,
                        isScreenshot = ImageIngestionEngine.classifyIsScreenshot(
                            displayName = filename,
                            relativePath = "",
                            filePath = filePath,
                            bucketName = ""
                        )
                    )
                    devicePhotoCache[id] = item
                    discovered.add(item)
                }
            }
        } catch (_: Throwable) {}
        return discovered
    }

    private fun getAllDevicePhotosSnapshotForFaces(forceMediaStoreRefresh: Boolean = true): List<ScreenshotItem> {
        val excludedIds = HashSet<Long>().apply {
            _recycledItems.value.forEach { add(it.id) }
            _hiddenItems.value.forEach { add(it.id) }
            _archivedItems.value.forEach { add(it.id) }
        }
        val combined = LinkedHashMap<Long, ScreenshotItem>()
        for (item in _items.value) {
            if (!item.isRecycled && !item.isHidden && !item.isArchived) {
                combined[item.id] = item
                devicePhotoCache[item.id] = item
            }
        }
        val mediaStorePhotos = if (forceMediaStoreRefresh || devicePhotoCache.isEmpty()) {
            refreshDevicePhotoCacheFromMediaStore()
        } else {
            devicePhotoCache.values.toList()
        }
        for (photo in mediaStorePhotos) {
            if (photo.id !in excludedIds && photo.id !in combined) {
                combined[photo.id] = photo
            }
        }
        return combined.values.sortedByDescending { it.dateAdded }
    }

    fun getAllDevicePhotosForLocations(): List<ScreenshotItem> =
        getAllDevicePhotosSnapshotForFaces(forceMediaStoreRefresh = true)

    suspend fun backfillMediaLocationsAndPlaces(batchLimit: Int = 250): Boolean = withContext(Dispatchers.IO) {
        if (!PermissionManager.hasMediaReadAccess(context)) return@withContext false
        var anyAdded = false
        val indexedImages = placeCacheDao.getIndexedLocationIds("IMAGE")
        val photos = getAllDevicePhotosSnapshotForFaces(forceMediaStoreRefresh = true)
            .filter { it.id !in indexedImages }
            .take(batchLimit)
        for (item in photos) {
            val exif = ExifLocationExtractor.extractImageExif(context, item.uri, item.filePath)
            val lat = exif.latitude ?: continue
            val lon = exif.longitude ?: continue
            placeGeocoderRepository.resolveOrQueueCoordinate(item.id, "IMAGE", lat, lon)
            anyAdded = true
        }

        if (PermissionManager.hasVideoReadAccess(context)) {
            val indexedVideos = placeCacheDao.getIndexedLocationIds("VIDEO")
            val videos = MediaBucketRepository(context).loadVideos()
                .filter { it.id !in indexedVideos }
                .take(batchLimit / 2)
            for (vid in videos) {
                val loc = ExifLocationExtractor.extractVideoLocation(context, vid.uri, vid.filePath)
                val lat = loc.latitude ?: continue
                val lon = loc.longitude ?: continue
                placeGeocoderRepository.resolveOrQueueCoordinate(vid.id, "VIDEO", lat, lon)
                anyAdded = true
            }
        }
        anyAdded
    }

    fun reloadPeopleClusters() {
        try {
            @Suppress("SENSELESS_COMPARISON")
            if (faceClusterRepository == null) return
            val people = personDao.getAllVisiblePeople()
            val itemById = _items.value.associateBy { it.id }
            val personIdsMap = linkedMapOf<Long, List<Long>>()
            var needsMediaStoreHydrate = false
            for (person in people) {
                val ids = personDao.getImageIdsForPerson(person.personId)
                personIdsMap[person.personId] = ids
                if (ids.any { it !in itemById && !devicePhotoCache.containsKey(it) }) {
                    needsMediaStoreHydrate = true
                }
            }
            if (needsMediaStoreHydrate) {
                refreshDevicePhotoCacheFromMediaStore()
            }
            val mapped = people.mapNotNull { person ->
                val ids = personIdsMap[person.personId].orEmpty()
                val photos = ids.mapNotNull { itemById[it] ?: devicePhotoCache[it] }
                if (photos.isEmpty() && !person.isCurrentUser) return@mapNotNull null
                PersonCluster(
                    personId = person.personId,
                    name = person.name,
                    avatarPath = person.avatarPath,
                    photoCount = photos.size,
                    items = photos,
                    customSortOrder = person.customSortOrder,
                    customFeatureMediaUri = person.customFeatureMediaUri,
                    hideFromMemories = person.hideFromMemories,
                    memoryPreference = person.memoryPreference,
                    gender = person.gender,
                    maleVotes = person.maleVotes,
                    femaleVotes = person.femaleVotes,
                    createdAt = person.createdAt,
                    isCurrentUser = person.isCurrentUser
                )
            }
            val dbCurrentUserId = mapped.firstOrNull { it.isCurrentUser }?.personId
            if (dbCurrentUserId != appPreferences.myFaceClusterId.value) {
                appPreferences.setMyFaceClusterId(dbCurrentUserId)
            }
            faceClusterRepository.updateClusters(mapped)
            if (com.example.photo.engine.ai.FaceScanRecoveryHelper.shouldTriggerEmptyClusterRecovery(
                    visiblePeopleCount = mapped.size,
                    activePhotoCount = maxOf(_items.value.size, devicePhotoCache.size)
                ) &&
                !hasTriggeredEmptyPeopleRecovery &&
                !_isScanningFaces.value &&
                PermissionManager.hasMediaReadAccess(context)
            ) {
                hasTriggeredEmptyPeopleRecovery = true
                runFaceClusteringAsync(batchLimit = 180, forceClearIfEmpty = false)
            }
            try { _imageFaceMemoryPrefs.value = personDao.getImageFaceMemoryPreferences() } catch (_: Throwable) {}
            val clusterById = mapped.associateBy { it.personId }
            val pendingReviews = personDao.getPendingFaceReviewSuggestions().mapNotNull { rec ->
                val src = clusterById[rec.sourcePersonId] ?: return@mapNotNull null
                val dst = clusterById[rec.targetPersonId] ?: return@mapNotNull null
                FaceReviewSuggestionUi(
                    suggestionId = rec.id,
                    sourcePerson = src,
                    targetPerson = dst,
                    similarity = rec.similarity,
                    margin = rec.margin
                )
            }
            faceClusterRepository.updateReviewSuggestions(pendingReviews)
        } catch (_: Throwable) {}
    }

    fun resolveFaceReviewSuggestion(suggestionId: Long, acceptedMerge: Boolean) {
        try {
            personDao.resolveFaceReviewSuggestion(suggestionId, acceptedMerge)
            reloadPeopleClusters()
        } catch (_: Throwable) {}
    }

    suspend fun processNextFaceBatch(batchLimit: Int = FaceIndexWorker.DEFAULT_BATCH_SIZE): Boolean {
        return try {
            val policy = performanceManager.determinePolicy(
                resourceState = performanceManager.checkResourceState()
            )
            if (policy.shouldPauseAnalysis) return false
            val snapshot = withContext(Dispatchers.IO) {
                getAllDevicePhotosSnapshotForFaces(forceMediaStoreRefresh = false)
            }
            val remainingBefore = faceClusteringEngine.countRemainingUnscanned(snapshot)
            val beforeClusterCount = faceClusterRepository.clusters.value.size
            val changed = faceClusteringEngine.clusterUnscannedImages(
                items = snapshot,
                batchLimit = batchLimit,
                cooperativeYieldDelayMs = policy.thermalYieldDelayMs.coerceAtLeast(100L)
            )
            val consolidatedCount = withContext(Dispatchers.IO) {
                personDao.consolidateFragmentedClusters()
            }
            if (changed || consolidatedCount > 0 || beforeClusterCount == 0) {
                reloadPeopleClusters()
                val afterClusterCount = faceClusterRepository.clusters.value.size
                if (changed && afterClusterCount > beforeClusterCount) {
                    val newFaces = (afterClusterCount - beforeClusterCount).coerceAtLeast(1)
                    logActivityNotification(
                        title = if (newFaces == 1) "New person detected" else "$newFaces new people detected",
                        message = "$newFaces face cluster${if (newFaces == 1) "" else "s"} ready • Tap to add name",
                        type = NotificationType.FACES_CLUSTERED,
                        targetRoute = "people",
                        itemCount = newFaces
                    )
                }
            }
            val remainingAfter = faceClusteringEngine.countRemainingUnscanned(snapshot)
            val madeProgress = changed || (remainingAfter < remainingBefore)
            // Keep advancing on valid non-face batches, stop only if zero progress (prevents infinite loops)
            madeProgress && remainingAfter > 0
        } catch (e: Throwable) {
            android.util.Log.w("MediaRepository", "Incremental face batch error: ${e.message}")
            false
        }
    }

    fun getPeopleInImage(imageId: Long): List<DetectedPersonInImage> {
        return try {
            personDao.getPeopleInImage(imageId)
        } catch (_: Throwable) {
            emptyList()
        }
    }

    suspend fun ensureImageFaceScannedNow(
        imageId: Long,
        fallbackItem: ScreenshotItem? = null
    ): List<DetectedPersonInImage> = withContext(Dispatchers.IO) {
        val existing = getPeopleInImage(imageId)
        if (existing.isNotEmpty()) return@withContext existing

        val candidate = _items.value.find { it.id == imageId }
            ?: try { imageRecordDao.getImageById(imageId) } catch (_: Exception) { null }
            ?: fallbackItem
            ?: return@withContext emptyList()
        if (candidate.isVideo) return@withContext emptyList()

        try {
            if (faceClusteringEngine.countRemainingUnscanned(listOf(candidate)) > 0) {
                val changed = faceClusteringEngine.clusterUnscannedImages(
                    items = listOf(candidate),
                    batchLimit = 1,
                    cooperativeYieldDelayMs = 0L
                )
                if (changed) {
                    personDao.consolidateFragmentedClusters()
                    reloadPeopleClusters()
                }
            }
        } catch (_: Throwable) {}
        getPeopleInImage(imageId)
    }

    fun runFaceClusteringAsync(
        batchLimit: Int = 120,
        forceClearIfEmpty: Boolean = false
    ) {
        if (faceScanJob?.isActive == true) return
        faceScanJob = CoroutineScope(Dispatchers.IO).launch {
            _isScanningFaces.value = true
            _faceScanProgress.value = com.example.photo.engine.ai.FaceScanProgressState(
                isScanning = true,
                scannedCount = 0,
                totalCount = 0,
                peopleFound = faceClusterRepository.clusters.value.size
            )
            try {
                val policy = performanceManager.determinePolicy(
                    resourceState = performanceManager.checkResourceState()
                )
                if (policy.shouldPauseAnalysis && !forceClearIfEmpty) return@launch
                val snapshot = getAllDevicePhotosSnapshotForFaces(forceMediaStoreRefresh = true)

                val savedFaceEngineVersion = appPreferences.getFaceEngineVersion()
                val needsEnginePurge = savedFaceEngineVersion < PersonDao.CURRENT_FACE_SCAN_VERSION &&
                    (personDao.getAllPeopleForMatching().isNotEmpty() ||
                        personDao.hasUnupgradedFaceScanHistory(PersonDao.CURRENT_FACE_SCAN_VERSION))
                if (needsEnginePurge) {
                    personDao.purgeAllFaceClustersForCleanReindex()
                    File(context.filesDir, "face_avatars").listFiles()?.forEach { file ->
                        if (file.isFile && (file.name.startsWith("person_") || file.name.startsWith("tmp_"))) {
                            file.delete()
                        }
                    }
                    appPreferences.setFaceReindexInProgress(true)
                    reloadPeopleClusters()
                }
                if (savedFaceEngineVersion < PersonDao.CURRENT_FACE_SCAN_VERSION) {
                    appPreferences.setFaceEngineVersion(PersonDao.CURRENT_FACE_SCAN_VERSION)
                }
                val isReindexingMode = needsEnginePurge || appPreferences.isFaceReindexInProgress()

                personDao.pruneOrphanPeopleWithoutLinks()
                val purgedTextClusters = faceClusteringEngine.purgeInvalidTextScreenshotPeople()
                if (purgedTextClusters > 0) {
                    reloadPeopleClusters()
                }
                val visiblePeopleBefore = personDao.getAllVisiblePeople()
                val remainingBefore = faceClusteringEngine.countRemainingUnscanned(snapshot)
                if ((forceClearIfEmpty && visiblePeopleBefore.isEmpty()) ||
                    (visiblePeopleBefore.isEmpty() && snapshot.isNotEmpty() && remainingBefore == 0)
                ) {
                    personDao.clearFaceScanHistory()
                }

                val totalToScan = faceClusteringEngine.countRemainingUnscanned(snapshot).coerceAtMost(batchLimit)
                _faceScanProgress.value = com.example.photo.engine.ai.FaceScanProgressState(
                    isScanning = true,
                    scannedCount = 0,
                    totalCount = totalToScan,
                    peopleFound = faceClusterRepository.clusters.value.size,
                    isReindexingMode = isReindexingMode
                )

                val changed = faceClusteringEngine.clusterUnscannedImages(
                    items = snapshot,
                    batchLimit = batchLimit,
                    cooperativeYieldDelayMs = if (forceClearIfEmpty || isReindexingMode) 0L else policy.thermalYieldDelayMs,
                    onItemProcessed = { processed, total, itemChanged ->
                        if (itemChanged && (processed == total || processed % 6 == 0)) {
                            reloadPeopleClusters()
                        }
                        _faceScanProgress.value = com.example.photo.engine.ai.FaceScanProgressState(
                            isScanning = true,
                            scannedCount = processed,
                            totalCount = total,
                            peopleFound = faceClusterRepository.clusters.value.size,
                            isReindexingMode = isReindexingMode
                        )
                    }
                )
                val consolidatedCount = personDao.consolidateFragmentedClusters()
                val restoredMetaCount = personDao.reconcileRemainingPreservedMetadata()
                if (changed || consolidatedCount > 0 || restoredMetaCount > 0 || faceClusterRepository.clusters.value.isEmpty()) {
                    reloadPeopleClusters()
                }
                val remainingAfter = faceClusteringEngine.countRemainingUnscanned(snapshot)
                if (remainingAfter > 0) {
                    try {
                        FaceIndexWorker.enqueue(
                            context = context.applicationContext,
                            initialDelayMinutes = 15L
                        )
                    } catch (_: Throwable) {}
                } else {
                    personDao.clearRestoredPreservedMetadata()
                    if (appPreferences.isFaceReindexInProgress()) {
                        appPreferences.setFaceReindexInProgress(false)
                    }
                }
            } catch (e: Throwable) {
                android.util.Log.w("MediaRepository", "Background face clustering error: ${e.message}")
            } finally {
                _isScanningFaces.value = false
                _faceScanProgress.value = com.example.photo.engine.ai.FaceScanProgressState(
                    isScanning = false,
                    scannedCount = 0,
                    totalCount = 0,
                    peopleFound = faceClusterRepository.clusters.value.size
                )
            }
        }
    }

    fun renamePerson(personId: Long, newName: String?) {
        try {
            personDao.updatePersonName(personId, newName)
        } catch (_: Exception) {}
        reloadPeopleClusters()
        scheduleAutoExternalBackup()
    }

    fun reorderNamedPeople(orderedNamedPersonIds: List<Long>) {
        if (orderedNamedPersonIds.isEmpty()) return
        faceClusterRepository.applyCustomSortOrder(orderedNamedPersonIds)
        try {
            personDao.updateSortOrders(orderedNamedPersonIds)
        } catch (_: Exception) {}
        reloadPeopleClusters()
        scheduleAutoExternalBackup()
    }

    fun hidePerson(personId: Long) {
        try {
            personDao.setPersonHidden(personId, true)
        } catch (_: Exception) {}
        reloadPeopleClusters()
        scheduleAutoExternalBackup()
    }

    fun unhidePerson(personId: Long) {
        try {
            personDao.setPersonHidden(personId, false)
        } catch (_: Exception) {}
        reloadPeopleClusters()
        scheduleAutoExternalBackup()
    }

    fun setPersonGender(personId: Long, gender: com.example.photo.engine.ai.FaceGender) {
        try {
            personDao.setPersonGenderManual(personId, gender)
        } catch (_: Exception) {}
        reloadPeopleClusters()
        scheduleAutoExternalBackup()
    }

    fun getHiddenPeopleClusters(): List<PersonCluster> {
        return try {
            val itemById = _items.value.associateBy { it.id }
            personDao.getAllPeopleForMatching()
                .filter { it.isHidden }
                .mapNotNull { person ->
                    val ids = personDao.getImageIdsForPerson(person.personId)
                    if (ids.any { it !in itemById && !devicePhotoCache.containsKey(it) }) {
                        refreshDevicePhotoCacheFromMediaStore()
                    }
                    val photos = ids.mapNotNull { itemById[it] ?: devicePhotoCache[it] }
                    if (photos.isEmpty()) return@mapNotNull null
                    PersonCluster(
                        personId = person.personId,
                        name = person.name,
                        avatarPath = person.avatarPath,
                        photoCount = photos.size,
                        items = photos,
                        customSortOrder = person.customSortOrder,
                        customFeatureMediaUri = person.customFeatureMediaUri,
                        hideFromMemories = person.hideFromMemories,
                        memoryPreference = person.memoryPreference,
                        gender = person.gender,
                        maleVotes = person.maleVotes,
                        femaleVotes = person.femaleVotes,
                        createdAt = person.createdAt,
                        isCurrentUser = person.isCurrentUser
                    )
                }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun removeImageFromPerson(imageId: Long, personId: Long) {
        try {
            personDao.removeImageFromPerson(imageId, personId)
        } catch (_: Exception) {}
        reloadPeopleClusters()
    }

    fun removeImagesFromPersonWithUndo(imageIds: Set<Long>, personId: Long): List<Pair<Long, String>> {
        if (imageIds.isEmpty()) return emptyList()
        val removed = try {
            personDao.removeMediaFromCluster(personId, imageIds.toList())
        } catch (_: Exception) {
            emptyList()
        }
        reloadPeopleClusters()
        return removed
    }

    fun getFaceClusterSimilarityDiagnostics(): com.example.photo.engine.db.dao.FaceClusterSimilarityDiagnostics {
        return try {
            personDao.computeClusterSimilarityDiagnostics()
        } catch (_: Exception) {
            com.example.photo.engine.db.dao.FaceClusterSimilarityDiagnostics()
        }
    }

    suspend fun inspectFaceModelDiagnostics(): com.example.photo.engine.ai.FaceModelDiagnosticStatus {
        return com.example.photo.engine.ai.FaceEmbeddingExtractor.getInstance(context).inspectModelDiagnostics()
    }

    fun cleanRebuildFaceClusters(batchLimit: Int = 5000) {
        faceScanJob?.cancel()
        faceScanJob = null
        try {
            personDao.purgeAllFaceClustersForCleanReindex()
            File(context.filesDir, "face_avatars").listFiles()?.forEach { file ->
                if (file.isFile && (file.name.startsWith("person_") || file.name.startsWith("tmp_"))) {
                    file.delete()
                }
            }
            appPreferences.setFaceReindexInProgress(true)
        } catch (_: Exception) {}
        reloadPeopleClusters()
        runFaceClusteringAsync(batchLimit = batchLimit, forceClearIfEmpty = true)
    }

    fun restoreImagesToPerson(personId: Long, links: List<Pair<Long, String>>) {
        if (links.isEmpty()) return
        try {
            personDao.restoreMediaToCluster(personId, links)
        } catch (_: Exception) {}
        reloadPeopleClusters()
    }

    fun updatePersonFeaturePhoto(personId: Long, mediaUri: String?) {
        try {
            personDao.updateFeaturePhoto(personId, mediaUri)
        } catch (_: Exception) {}
        reloadPeopleClusters()
        scheduleAutoExternalBackup()
    }

    fun setPersonHideFromMemories(personId: Long, hidden: Boolean) {
        try {
            personDao.setHideFromMemories(personId, hidden)
        } catch (_: Exception) {}
        reloadPeopleClusters()
        reloadCuratedMoments()
        scheduleAutoExternalBackup()
    }

    fun updatePeopleMemoryPreference(
        clusterIds: List<Long>,
        pref: com.example.photo.engine.db.dao.MemoryPreference
    ) {
        if (clusterIds.isEmpty()) return
        try {
            personDao.updateMemoryPreference(clusterIds, pref)
        } catch (_: Exception) {}
        reloadPeopleClusters()
        reloadCuratedMoments()
        scheduleAutoExternalBackup()
    }

    fun triggerImmediateFaceRescan(forceClearIfEmpty: Boolean = false) {
        try {
            FaceIndexWorker.enqueue(
                context = context.applicationContext,
                policy = androidx.work.ExistingWorkPolicy.REPLACE
            )
        } catch (_: Throwable) {}
        runFaceClusteringAsync(
            batchLimit = if (forceClearIfEmpty) 600 else 180,
            forceClearIfEmpty = forceClearIfEmpty
        )
    }

    fun findSimilarUnnamedCandidates(targetPersonId: Long): List<Pair<PersonCluster, Float>> {
        return try {
            val matches = personDao.findSimilarUnnamedClusters(
                targetPersonId = targetPersonId,
                minSimilarity = 0.50f,
                maxSimilarity = 0.6499f
            )
            val byId = faceClusterRepository.clusters.value.associateBy { it.personId }
            matches.mapNotNull { (pid, sim) ->
                byId[pid]?.let { it to sim }
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun createPeopleDiagnosticFeedbackFile(personId: Long, userNote: String): java.io.File? {
        return try {
            val dir = java.io.File(context.filesDir, "diagnostics").apply { if (!exists()) mkdirs() }
            val out = java.io.File(dir, "glimpse_people_feedback_${System.currentTimeMillis()}.txt")
            val cluster = faceClusterRepository.clusters.value.find { it.personId == personId }
            val semanticCount = try { semanticEmbeddingDao.countIndexedEmbeddings() } catch (_: Throwable) { 0 }
            val faceScanDone = try { personDao.getFaceScannedImageIds().size } catch (_: Throwable) { 0 }
            val body = buildString {
                appendLine("=== Glimpse On-Device Face Grouping Diagnostic ===")
                appendLine("Timestamp: ${java.util.Date()}")
                appendLine("Android SDK: ${Build.VERSION.SDK_INT} (${Build.MODEL})")
                appendLine("Target Cluster ID: $personId (${cluster?.displayName ?: "Unknown"}, photos=${cluster?.count ?: 0})")
                appendLine("Hide from Memories: ${cluster?.hideFromMemories ?: false}")
                appendLine("Total Visible Clusters: ${faceClusterRepository.clusters.value.size}")
                appendLine("Scanned Face Images (v${PersonDao.CURRENT_FACE_SCAN_VERSION}): $faceScanDone")
                appendLine("Semantic MobileCLIP Vectors Indexed: $semanticCount")
                appendLine("Active Device Images Indexed: ${_items.value.size}")
                if (userNote.isNotBlank()) {
                    appendLine()
                    appendLine("User Note:")
                    appendLine(userNote.trim())
                }
            }
            out.writeText(body)
            out
        } catch (_: Throwable) {
            null
        }
    }

    val helpImproveFaceAccuracy: StateFlow<Boolean> = appPreferences.helpImproveFaceAccuracy

    fun setHelpImproveFaceAccuracy(enabled: Boolean) {
        appPreferences.setHelpImproveFaceAccuracy(enabled)
        if (enabled) {
            com.example.photo.engine.ai.DatasetSyncWorker.enqueueMonthlySync(context)
        } else {
            com.example.photo.engine.ai.DatasetSyncWorker.cancelMonthlySync(context)
        }
    }

    suspend fun exportFaceLearningBackup(uri: Uri): Boolean =
        com.example.photo.engine.ai.FaceBackupManager.exportLocalBackup(context, uri, personDao)

    suspend fun importFaceLearningBackup(uri: Uri): com.example.photo.engine.ai.FaceBackupRestoreSummary {
        val summary = com.example.photo.engine.ai.FaceBackupManager.importLocalBackup(context, uri, personDao)
        if (summary.success) {
            reloadPeopleClusters()
        }
        return summary
    }

    suspend fun exportAnonymizedFaceDataset(uri: Uri): Int =
        com.example.photo.engine.ai.FaceBackupManager.exportAnonymizedDataset(context, uri, personDao)

    fun mergePeople(sourcePersonId: Long, targetPersonId: Long) {
        try {
            personDao.recordMergeFeedbackAndUpdateProfile(sourcePersonId, targetPersonId)
            personDao.mergePeople(sourcePersonId, targetPersonId)
        } catch (_: Exception) {}
        reloadPeopleClusters()
        scheduleAutoExternalBackup()
    }

    fun setMyFaceClusterId(personId: Long?) {
        try {
            val updated = personDao.setCurrentUserPerson(personId)
            if (updated || personId == null) {
                appPreferences.setMyFaceClusterId(personId?.takeIf { it > 0L })
            }
        } catch (_: Exception) {}
        reloadPeopleClusters()
        scheduleAutoExternalBackup()
    }

    suspend fun enrollMyFaceFromBitmap(
        bitmap: android.graphics.Bitmap
    ): com.example.photo.engine.ai.FaceClusteringEngine.MyFaceEnrollmentResult {
        val result = faceClusteringEngine.enrollMyFaceFromBitmap(bitmap)
        when (result) {
            is com.example.photo.engine.ai.FaceClusteringEngine.MyFaceEnrollmentResult.MatchedExisting -> {
                appPreferences.setMyFaceClusterId(result.personId)
                reloadPeopleClusters()
                scheduleAutoExternalBackup()
            }
            is com.example.photo.engine.ai.FaceClusteringEngine.MyFaceEnrollmentResult.CreatedNew -> {
                appPreferences.setMyFaceClusterId(result.personId)
                reloadPeopleClusters()
                scheduleAutoExternalBackup()
            }
            com.example.photo.engine.ai.FaceClusteringEngine.MyFaceEnrollmentResult.NoFaceDetected -> Unit
        }
        return result
    }

    suspend fun enrollMyFaceFromUri(
        uri: android.net.Uri
    ): com.example.photo.engine.ai.FaceClusteringEngine.MyFaceEnrollmentResult {
        val matchedItem = _items.value.firstOrNull {
            it.uri == uri || it.uri.toString() == uri.toString() || it.filePath == uri.path
        }
        val result = faceClusteringEngine.enrollMyFaceFromUri(uri, matchedImageId = matchedItem?.id)
        when (result) {
            is com.example.photo.engine.ai.FaceClusteringEngine.MyFaceEnrollmentResult.MatchedExisting -> {
                appPreferences.setMyFaceClusterId(result.personId)
                reloadPeopleClusters()
                scheduleAutoExternalBackup()
            }
            is com.example.photo.engine.ai.FaceClusteringEngine.MyFaceEnrollmentResult.CreatedNew -> {
                appPreferences.setMyFaceClusterId(result.personId)
                reloadPeopleClusters()
                scheduleAutoExternalBackup()
            }
            com.example.photo.engine.ai.FaceClusteringEngine.MyFaceEnrollmentResult.NoFaceDetected -> Unit
        }
        return result
    }

    suspend fun loadFaceCorrectionSlots(
        imageId: Long,
        fallbackItem: ScreenshotItem? = null
    ): List<com.example.photo.engine.ai.FaceCorrectionSlot> = withContext(Dispatchers.IO) {
        val target = _items.value.find { it.id == imageId }
            ?: try { imageRecordDao.getImageById(imageId) } catch (_: Exception) { null }
            ?: fallbackItem
            ?: return@withContext emptyList()
        if (target.isVideo) return@withContext emptyList()
        try {
            faceClusteringEngine.extractFaceCorrectionSlots(target)
        } catch (_: Throwable) {
            emptyList()
        }
    }

    suspend fun rescanSingleImageForFaces(item: ScreenshotItem): Int = withContext(Dispatchers.Default) {
        val count = try {
            faceClusteringEngine.rescanSingleImageForFaces(item)
        } catch (_: Throwable) {
            0
        }
        if (count > 0) {
            reloadPeopleClusters()
        }
        count
    }

    suspend fun saveManualFaceRegion(
        item: ScreenshotItem,
        bounds: com.example.photo.engine.ai.NormalizedFaceBounds
    ): Boolean = withContext(Dispatchers.Default) {
        val saved = try {
            faceClusteringEngine.saveManualFaceRegion(item, bounds)
        } catch (_: Throwable) {
            false
        }
        if (saved) {
            reloadPeopleClusters()
        }
        saved
    }

    suspend fun commitFaceCorrections(
        imageId: Long,
        corrections: List<com.example.photo.engine.ai.FaceCorrectionCommit>
    ): Boolean = withContext(Dispatchers.IO) {
        val committed = try {
            faceClusteringEngine.commitFaceCorrections(imageId, corrections)
        } catch (_: Throwable) {
            false
        }
        if (committed) {
            faceClusteringEngine.invalidatePeopleCache()
            reloadPeopleClusters()
            reloadItemsAndRecycleBin()
            scheduleAutoExternalBackup()
        }
        committed
    }

    suspend fun getUncertainFaceImageIds(
        confidenceThreshold: Int = 90,
        limit: Int = 80
    ): List<Pair<Long, Int>> = withContext(Dispatchers.IO) {
        try {
            personDao.getUncertainFaceImageIds(confidenceThreshold, limit)
        } catch (_: Throwable) {
            emptyList()
        }
    }

    suspend fun commitBatchFaceCorrections(
        batch: Map<Long, List<com.example.photo.engine.ai.FaceCorrectionCommit>>
    ): Boolean = withContext(Dispatchers.IO) {
        val committed = try {
            faceClusteringEngine.commitBatchFaceCorrections(batch)
        } catch (_: Throwable) {
            false
        }
        if (committed) {
            faceClusteringEngine.invalidatePeopleCache()
            reloadPeopleClusters()
            reloadItemsAndRecycleBin()
            scheduleAutoExternalBackup()
        }
        committed
    }

    suspend fun getLowestConfidenceUnverifiedFace(
        imageId: Long,
        maxConfidenceInclusive: Int = 25
    ): com.example.photo.engine.db.dao.LowConfidenceFaceNudge? = withContext(Dispatchers.IO) {
        try {
            personDao.getLowestConfidenceUnverifiedFace(imageId, maxConfidenceInclusive)
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun dismissLowConfidenceNudge(imageId: Long) = withContext(Dispatchers.IO) {
        try {
            personDao.markLowConfidenceNudgeDismissed(imageId)
        } catch (_: Throwable) {}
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
                    try {
                        val activeSlice = imageRecordDao.getInitialHomeActiveImages(limit = 20)
                        val screenshotSlice = imageRecordDao.getActiveScreenshots(limit = 20)
                        (screenshotSlice + activeSlice).distinctBy { it.id }
                    } catch (_: Throwable) {
                        emptyList()
                    }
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

                try { imageRecordDao.reconcileDuplicateFlags() } catch (_: Throwable) {}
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
                @Suppress("SENSELESS_COMPARISON")
                if (_archivedItems != null) {
                    _archivedItems.value = try { imageRecordDao.getAllArchivedImages() } catch (_: Throwable) { emptyList() }
                }
                _duplicateItems.value = try { imageRecordDao.getDuplicateImages() } catch (_: Throwable) { emptyList() }
                _failedItems.value = try { imageRecordDao.getFailedImages() } catch (_: Throwable) { emptyList() }

                _totalIndexedCount.value = maxOf(totalCount, activeImages.size + recycledImages.size + hiddenImages.size)
                if (activeImages.isNotEmpty() || recycledImages.isNotEmpty() || hiddenImages.isNotEmpty()) {
                    if (!_hasCompletedInitialScan.value) {
                        markInitialScanCompleted()
                    }
                }

                recalculateCollectionCounts()
                updateAllExistingTags()
                reloadPeopleClusters()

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
                runFaceClusteringAsync()
                try {
                    ReclassifyDocumentsWorker.enqueue(context.applicationContext)
                } catch (_: Throwable) {}
                try {
                    ReindexLocationsWorker.enqueueBackfill(context.applicationContext)
                } catch (_: Throwable) {}
                try {
                    VisionIndexingWorker.enqueue(
                        context = context.applicationContext,
                        initialDelayMinutes = 10L
                    )
                } catch (_: Throwable) {}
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
        includeNonScreenshots: Boolean = true
    ): DeltaSyncResult = withContext(Dispatchers.IO) {
        if (!PermissionManager.hasMediaReadAccess(context)) {
            return@withContext DeltaSyncResult()
        }
        try {
            val ingestionEngine = ImageIngestionEngine(
                context = context,
                imageRecordDao = imageRecordDao,
                queueDao = queueDao,
                isPausedProvider = { _isPaused.value },
                semanticEmbeddingDao = semanticEmbeddingDao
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
        includeNonScreenshots: Boolean = true,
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
                val pendingQueueCount = queueDao.getQueueCounts().activeCount
                if (delta.newImages.isEmpty() && delta.modifiedCount == 0 && pendingQueueCount == 0) {
                    android.util.Log.d("GlimpseScanner", "0 new items to scan — skipping")
                    return@withLock AutoIndexSummary()
                }
                android.util.Log.d(
                    "GlimpseScanner",
                    "Processing ${delta.newImages.size} new item(s) (modified=${delta.modifiedCount}, queued=$pendingQueueCount)"
                )
                if (delta.newImages.isNotEmpty() || delta.modifiedCount > 0 || pendingQueueCount > 0) {
                    analyzePendingScreenshots(analysisMode = analysisMode)
                    if (delta.newImages.isNotEmpty()) {
                        prewarmMissingThumbnails()
                    }
                }
                if (delta.newImages.isNotEmpty() || delta.modifiedCount > 0) {
                    runFaceClusteringAsync()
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
                    val subtitle = "Created \"${topCat.name}\" (${topCat.imageCount} item$plural)"
                    if (com.example.photo.engine.service.AppForegroundTracker.isAppInForeground.value &&
                        GlimpseNotificationCenter.shouldDispatch(NotificationType.CATEGORY_CREATED, currentNotificationPrefs())
                    ) {
                        _latestActivityBanner.value = SmartActivityBanner(
                            title = "New category discovered: ${topCat.name}",
                            subtitle = subtitle,
                            categoryId = topCat.id
                        )
                    }
                    logActivityNotification(
                        title = "New category discovered: ${topCat.name}",
                        message = subtitle,
                        type = NotificationType.CATEGORY_CREATED,
                        targetRoute = "category:${topCat.id}",
                        itemCount = topCat.imageCount
                    )
                } else if (delta.newImages.isNotEmpty()) {
                    val screenshotCount = delta.newImages.count { it.isScreenshot }
                    val (title, body) = com.example.photo.engine.service.NotificationHelper.formatOrganizedSummary(
                        newlyIndexedCount = delta.newImages.size,
                        updatedCategoryCounts = updatedCategoryCounts,
                        screenshotCount = screenshotCount
                    )
                    if (com.example.photo.engine.service.AppForegroundTracker.isAppInForeground.value &&
                        GlimpseNotificationCenter.shouldDispatch(NotificationType.SCREENSHOT_ORGANIZED, currentNotificationPrefs())
                    ) {
                        _latestActivityBanner.value = SmartActivityBanner(
                            title = title,
                            subtitle = body,
                            openLibrary = true
                        )
                    }
                    logActivityNotification(
                        title = title,
                        message = body,
                        type = NotificationType.SCREENSHOT_ORGANIZED,
                        targetRoute = "library",
                        itemCount = delta.newImages.size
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

    private fun resolveItemByteSizeFallback(item: ScreenshotItem): Long {
        if (item.sizeBytes > 0L) return item.sizeBytes
        val fileLen = if (item.filePath.isNotBlank()) {
            runCatching { java.io.File(item.filePath).takeIf { it.isFile }?.length() ?: 0L }.getOrDefault(0L)
        } else 0L
        if (fileLen > 0L) return fileLen
        return runCatching {
            context.contentResolver.openAssetFileDescriptor(item.uri, "r")?.use { it.length.coerceAtLeast(0L) } ?: 0L
        }.getOrDefault(0L)
    }

    private fun currentDuplicateBytes(): Long {
        val memBytes = _duplicateItems.value.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        if (memBytes > 0L || _duplicateItems.value.isNotEmpty()) return memBytes
        return runCatching { imageRecordDao.getDuplicateTotalBytes() }.getOrDefault(0L)
    }

    /**
     * Scans real screenshots/images from the device MediaStore respecting preferences.
     */
    suspend fun scanDeviceImages(
        includeNonScreenshots: Boolean = true,
        emitCompletionOnFinish: Boolean = true,
        elapsedMillisProvider: () -> Long = { _scanProgress.value.elapsedMillis },
        onProgressUpdate: ((ScanProgressInfo) -> Unit)? = null
    ) = withContext(Dispatchers.IO) {
        if (!PermissionManager.hasMediaReadAccess(context)) {
            val missingState = ScanProgressInfo(
                state = ScanState.PERMISSION_MISSING,
                statusMessage = "Media permission required"
            )
            _scanProgress.value = missingState
            onProgressUpdate?.invoke(missingState)
            return@withContext
        }

        _scanProgress.value = ScanProgressInfo(
            state = ScanState.DISCOVERING,
            phase = com.example.photo.model.ScanPhase.DISCOVERING_IMAGES,
            discoveryFraction = 0f,
            elapsedMillis = elapsedMillisProvider(),
            statusMessage = "Accessing device media store..."
        )

        try {
            runCatching {
                fullPipelineEtaEstimator.seedPersistedRates(userPreferencesRepository.getScanStageRates())
            }
            fullPipelineEtaEstimator.resetSession()
            val discoveryStartMs = System.currentTimeMillis()
            val ingestionEngine = ImageIngestionEngine(
                context = context,
                imageRecordDao = imageRecordDao,
                queueDao = queueDao,
                isPausedProvider = { _isPaused.value },
                semanticEmbeddingDao = semanticEmbeddingDao
            )
            val existingDupes = _duplicateItems.value.size
            val existingDupBytes = currentDuplicateBytes()
            val delta = ingestionEngine.syncDelta(
                includeNonScreenshots = includeNonScreenshots,
                emitProgress = true,
                emitCompletionState = emitCompletionOnFinish,
                elapsedMillisProvider = elapsedMillisProvider,
                onProgress = { progress ->
                    val pendingCounts = com.example.photo.model.FullPipelineEtaEstimator.deriveStagePendingCounts(
                        info = progress,
                        displayDiscovered = progress.totalDiscovered,
                        displayPending = progress.pendingAnalysis
                    )
                    val fullSnap = fullPipelineEtaEstimator.update(
                        pendingCounts = pendingCounts,
                        activeStage = com.example.photo.model.PipelineBenchmarkStage.HASH,
                        processedInActiveStage = progress.totalDiscovered,
                        isPaused = _isPaused.value,
                        isCompleted = false
                    )
                    val mergedProgress = progress.copy(
                        duplicateImages = maxOf(progress.duplicateImages, existingDupes),
                        duplicateBytes = maxOf(progress.duplicateBytes, existingDupBytes),
                        elapsedMillis = elapsedMillisProvider().let { if (it > 0L) it else progress.elapsedMillis },
                        timeRemainingSeconds = fullSnap.totalRemainingSeconds.toInt(),
                        pendingHashCount = pendingCounts.pendingHash,
                        pendingOcrCount = pendingCounts.pendingOcr,
                        pendingCategoryCount = pendingCounts.pendingCategory
                    )
                    _scanProgress.value = mergedProgress
                    onProgressUpdate?.invoke(mergedProgress)
                }
            )
            val discoveryDurMs = (System.currentTimeMillis() - discoveryStartMs).coerceAtLeast(1L)
            if (_items.value.isNotEmpty() || delta.newImages.isNotEmpty()) {
                val hashItemsCount = maxOf(_scanProgress.value.totalDiscovered, delta.newImages.size)
                if (hashItemsCount > 0) {
                    val updatedRates = fullPipelineEtaEstimator.recordBatchCompletion(
                        stage = com.example.photo.model.PipelineBenchmarkStage.HASH,
                        itemsProcessedInBatch = hashItemsCount,
                        batchDurationMs = discoveryDurMs
                    )
                    runCatching { userPreferencesRepository.saveScanStageRates(updatedRates) }
                }
            }

            val previousDuplicates = _duplicateItems.value.size
            val previousFailed = _failedItems.value.size
            // Reload only when delta sync found changes or memory list is empty
            if (delta.hasChanges || _items.value.isEmpty()) {
                reloadItemsAndRecycleBin()
                recalculateCategoryCounts()
                checkAndClearEligibleNewBadges()
                val newDuplicates = _duplicateItems.value.size
                if (newDuplicates > previousDuplicates) {
                    val deltaDupes = (newDuplicates - previousDuplicates).coerceAtLeast(1)
                    logActivityNotification(
                        title = "$deltaDupes duplicate${if (deltaDupes == 1) "" else "s"} detected",
                        message = "Tap to review & clean up storage",
                        type = NotificationType.DUPLICATES_FOUND,
                        targetRoute = "duplicates",
                        itemCount = deltaDupes
                    )
                }
                val newFailed = _failedItems.value.size
                if (newFailed > previousFailed) {
                    val deltaFailed = (newFailed - previousFailed).coerceAtLeast(1)
                    logActivityNotification(
                        title = "$deltaFailed item${if (deltaFailed == 1) "" else "s"} couldn't be processed",
                        message = "Tap to inspect in Failed folder",
                        type = NotificationType.SCAN_FAILED,
                        targetRoute = "failed",
                        itemCount = deltaFailed
                    )
                }
            }
            val active = _items.value
            val pendingCount = maxOf(
                active.count { isAnalysisStale(it) },
                queueDao.getQueueCounts().activeCount
            )

            val scCount = active.count { it.isScreenshot }
            val nonScCount = (active.size - scCount).coerceAtLeast(0)
            val finalState = when {
                active.isEmpty() -> ScanProgressInfo(
                    state = ScanState.NO_IMAGES_FOUND,
                    totalDiscovered = 0,
                    elapsedMillis = elapsedMillisProvider(),
                    statusMessage = "No images found in device storage"
                )
                !emitCompletionOnFinish && pendingCount > 0 -> ScanProgressInfo(
                    state = ScanState.RUNNING,
                    phase = com.example.photo.model.ScanPhase.OCR_PROCESSING,
                    totalDiscovered = active.size,
                    imagesProcessed = (active.size - pendingCount).coerceIn(0, active.size),
                    pendingAnalysis = pendingCount.coerceIn(0, active.size),
                    duplicateImages = _duplicateItems.value.size,
                    duplicateBytes = currentDuplicateBytes(),
                    failedImages = _failedItems.value.size,
                    screenshotsCount = scCount,
                    nonScreenshotsCount = nonScCount,
                    discoveryFraction = null,
                    elapsedMillis = elapsedMillisProvider(),
                    statusMessage = "Starting AI analysis ($pendingCount items queued)..."
                )
                else -> ScanProgressInfo(
                    state = ScanState.COMPLETED,
                    phase = com.example.photo.model.ScanPhase.IDLE,
                    totalDiscovered = active.size,
                    imagesProcessed = active.size,
                    pendingAnalysis = 0,
                    duplicateImages = _duplicateItems.value.size,
                    duplicateBytes = currentDuplicateBytes(),
                    failedImages = _failedItems.value.size,
                    screenshotsCount = scCount,
                    nonScreenshotsCount = nonScCount,
                    discoveryFraction = null,
                    elapsedMillis = elapsedMillisProvider(),
                    statusMessage = "All screenshots & non-screenshots are indexed and ready",
                    lastCompletedTimestampMs = System.currentTimeMillis()
                )
            }
            if (active.isNotEmpty() || finalState.state == ScanState.NO_IMAGES_FOUND) {
                markInitialScanCompleted()
            }
            if (finalState.state == ScanState.COMPLETED && delta.hasChanges && active.isNotEmpty()) {
                logActivityNotification(
                    title = "Library scan complete",
                    message = "${active.size} items indexed across device library",
                    type = NotificationType.SCAN_COMPLETE,
                    targetRoute = "library",
                    itemCount = active.size
                )
            }
            _scanProgress.value = finalState
            onProgressUpdate?.invoke(finalState)
        } catch (e: kotlinx.coroutines.CancellationException) {
            val idleState = _scanProgress.value.copy(
                state = ScanState.INITIAL,
                statusMessage = "Ready to scan device • 100% On-device & private",
                errorMessage = null
            )
            _scanProgress.value = idleState
            onProgressUpdate?.invoke(idleState)
            throw e
        } catch (e: SecurityException) {
            android.util.Log.e("DeviceScan", "Media permission denied during scan", e)
            val errState = ScanProgressInfo(
                state = ScanState.PERMISSION_MISSING,
                statusMessage = "Media permission required",
                errorMessage = e.localizedMessage
            )
            _scanProgress.value = errState
            onProgressUpdate?.invoke(errState)
        } catch (e: Exception) {
            android.util.Log.e("DeviceScan", "Scan failed", e)
            val errState = ScanProgressInfo(
                state = ScanState.FAILED,
                statusMessage = "Failed to scan device images",
                errorMessage = e.localizedMessage ?: e.javaClass.simpleName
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
        elapsedMillisProvider: () -> Long = { _scanProgress.value.elapsedMillis },
        emitCompletionOnFinish: Boolean = true,
        onProgress: ((Int, Int) -> Unit)? = null
    ) = withContext(Dispatchers.IO) {
        // Step 1: Recover any stale tasks from previous crashes/interrupted runs
        queueDao.resetStaleProcessing(timeoutMs = 60_000L)

        // Step 2: Ensure any unanalyzed or misclassified non-screenshot items in active library are enqueued
        val unanalyzedItems = _items.value.filter { !it.isVideo && (isAnalysisStale(it) || needsContentTypeRefresh(it)) }
        if (unanalyzedItems.isNotEmpty()) {
            val refreshIds = unanalyzedItems.filter { needsContentTypeRefresh(it) }
            val normalIds = unanalyzedItems.filterNot { needsContentTypeRefresh(it) }
            if (normalIds.isNotEmpty()) {
                queueDao.enqueueBatch(
                    normalIds.map {
                        QueueItem(
                            imageId = it.id,
                            uriString = it.uri.toString(),
                            priority = QueuePriority.NORMAL,
                            state = QueueState.PENDING
                        )
                    },
                    forceReenqueue = false
                )
            }
            if (refreshIds.isNotEmpty()) {
                queueDao.enqueueBatch(
                    refreshIds.map {
                        QueueItem(
                            imageId = it.id,
                            uriString = it.uri.toString(),
                            priority = QueuePriority.LOW,
                            state = QueueState.PENDING
                        )
                    },
                    forceReenqueue = true
                )
            }
        }

        var counts = queueDao.getQueueCounts()
        if (counts.activeCount == 0) return@withContext

        var currentPolicy = performanceManager.determinePolicy(
            resourceState = performanceManager.checkResourceState(),
            chargingOnlyPreference = appPreferences.analyzeWhileChargingOnly.value,
            batterySaverPreference = appPreferences.pauseOnLowBattery.value,
            thermalRestrictionPreference = true,
            configuredAnalysisMode = analysisMode,
            allowAutoPause = false
        )

        if (_isPaused.value || _scanProgress.value.state == ScanState.CANCELLED) {
            return@withContext
        }
        if (currentPolicy.thermalYieldDelayMs > 0L) {
            kotlinx.coroutines.delay(currentPolicy.thermalYieldDelayMs)
        }

        val previousDuplicates = _duplicateItems.value.size
        val previousFailed = _failedItems.value.size
        val decisions = mutableListOf<ClassificationDecision>()
        var analyzedInThisSession = 0
        var handledInThisSession = 0
        val analysisStartMs = System.currentTimeMillis()
        val totalItems = _items.value.size.coerceAtLeast(counts.activeCount)
        val initialPendingTotal = counts.activeCount.coerceAtLeast(1)
        val processedBase = (totalItems - counts.activeCount).coerceIn(0, totalItems)
        scanEtaCalculator.reset()
        runCatching {
            fullPipelineEtaEstimator.seedPersistedRates(userPreferencesRepository.getScanStageRates())
        }

        val emitAtomicPhase2: (com.example.photo.model.ScanPhase, ScreenshotItem, Boolean) -> Unit = { phase, targetItem, force ->
            val nowMs = System.currentTimeMillis()
            val processedNow = if (handledInThisSession >= initialPendingTotal) {
                totalItems
            } else {
                (processedBase + handledInThisSession).coerceIn(0, totalItems)
            }
            val pendingNow = (totalItems - processedNow).coerceAtLeast(0)
            if (force || (nowMs - lastScanProgressEmitMs) >= 85L) {
                lastScanProgressEmitMs = nowMs
                val folderLabel = com.example.photo.model.ScanTelemetryFormatter.extractFolderLabel(
                    filePath = targetItem.filePath,
                    relativePath = targetItem.originalRelativePath
                )
                val sessionElapsedMs = (nowMs - analysisStartMs).coerceAtLeast(1L)
                val etaSnap = scanEtaCalculator.update(
                    processedCount = handledInThisSession,
                    pendingCount = pendingNow,
                    activeElapsedMs = sessionElapsedMs,
                    phase = phase,
                    discoveryFraction = null,
                    isPaused = _isPaused.value,
                    isCompleted = false,
                    nowMs = nowMs
                )
                val stagePending = com.example.photo.model.FullPipelinePendingCounts(
                    pendingHash = 0,
                    pendingOcr = pendingNow,
                    pendingCategory = maxOf(pendingNow / 3, 1)
                )
                val fullEta = fullPipelineEtaEstimator.update(
                    pendingCounts = stagePending,
                    activeStage = com.example.photo.model.PipelineBenchmarkStage.OCR,
                    processedInActiveStage = handledInThisSession,
                    isPaused = _isPaused.value,
                    isCompleted = false,
                    nowMs = nowMs
                )
                val speed = if (etaSnap.smoothedItemsPerSec > 0f) {
                    kotlin.math.round(etaSnap.smoothedItemsPerSec).toInt().coerceAtLeast(1)
                } else {
                    kotlin.math.round(fullEta.stageRates.ocrRate).toInt().coerceAtLeast(1)
                }
                val etaSec = fullEta.totalRemainingSeconds.toInt().coerceAtLeast(1)
                _scanProgress.value = _scanProgress.value.copy(
                    state = ScanState.RUNNING,
                    phase = phase,
                    totalDiscovered = totalItems,
                    imagesProcessed = processedNow,
                    pendingAnalysis = pendingNow,
                    duplicateImages = _duplicateItems.value.size,
                    duplicateBytes = currentDuplicateBytes(),
                    failedImages = _failedItems.value.size,
                    currentFileName = targetItem.filename,
                    currentFolderLabel = folderLabel,
                    discoveryFraction = null,
                    elapsedMillis = elapsedMillisProvider(),
                    scanningSpeedImgPerSec = speed,
                    timeRemainingSeconds = etaSec,
                    pendingHashCount = stagePending.pendingHash,
                    pendingOcrCount = stagePending.pendingOcr,
                    pendingCategoryCount = stagePending.pendingCategory,
                    statusMessage = "$folderLabel • ${targetItem.filename}"
                )
                onProgress?.invoke(processedNow, totalItems)
            }
        }

        while (!_isPaused.value && _scanProgress.value.state != ScanState.CANCELLED) {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()

            // Fetch next eligible micro-batch (8-item producer prefetch + bounded 4-worker inference)
            val batch = queueDao.getNextPendingItems(limit = currentPolicy.batchSize.coerceIn(1, com.example.photo.engine.performance.FastSingleDecodePipeline.PRODUCER_PREFETCH_BATCH_SIZE))
            if (batch.isEmpty()) {
                break
            }

            val resolvedItems = batch.associateBy(
                keySelector = { it.imageId },
                valueTransform = { q -> _items.value.find { it.id == q.imageId } ?: imageRecordDao.getImageById(q.imageId) }
            )
            val validPrefetchTargets = batch.mapNotNull { resolvedItems[it.imageId] }
            val prefetchedBitmaps = try {
                com.example.photo.engine.performance.FastSingleDecodePipeline.prefetchSharedBitmaps(
                    context = context,
                    items = validPrefetchTargets
                ).associateBy({ it.item.id }, { it.bitmap })
            } catch (_: Throwable) {
                emptyMap()
            }

            for (queueItem in batch) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                com.example.photo.engine.performance.UiInteractionMonitor.throttleIfUserInteracting()
                while (_isPaused.value) {
                    kotlinx.coroutines.delay(300)
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                }

                if (_scanProgress.value.state == ScanState.CANCELLED) {
                    prefetchedBitmaps[queueItem.imageId]?.let { bmp -> if (!bmp.isRecycled) bmp.recycle() }
                    queueDao.markCancelled(queueItem.imageId)
                    break
                }

                val item = resolvedItems[queueItem.imageId]
                val prefetchedBmp = prefetchedBitmaps[queueItem.imageId]

                if (item == null ||
                    !ImageIngestionEngine.isSupportedMediaAsset(item.originalMimeType, item.filename, item.filePath) ||
                    (item.sizeBytes <= 0L && item.width <= 0)
                ) {
                    prefetchedBmp?.let { if (!it.isRecycled) it.recycle() }
                    queueDao.markSkipped(queueItem.imageId, "Non-media or empty asset skipped")
                    handledInThisSession++
                    continue
                }

                queueDao.markProcessing(queueItem.imageId, ProcessingStage.VALIDATION)
                emitAtomicPhase2(com.example.photo.model.ScanPhase.OCR_PROCESSING, item, handledInThisSession == 0)
                val decision = runSingleItemIntelligence(
                    item = item,
                    queueImageId = queueItem.imageId,
                    allowDeepVisualAi = currentPolicy.allowDeepVisualAi,
                    emitScanPhases = false,
                    onPhaseUpdate = { stagePhase ->
                        emitAtomicPhase2(stagePhase, item, false)
                    },
                    predecodedSharedBitmap = prefetchedBmp
                )
                handledInThisSession++
                if (decision != null) {
                    decisions.add(decision)
                    analyzedInThisSession++
                }

                val forceDoneEmit = handledInThisSession <= 5 ||
                    handledInThisSession >= initialPendingTotal ||
                    com.example.photo.engine.performance.FastSingleDecodePipeline.shouldCommitCheckpoint(handledInThisSession)
                emitAtomicPhase2(
                    com.example.photo.model.ScanPhase.AI_IMAGE_ANALYSIS,
                    item,
                    forceDoneEmit
                )

                // Adaptive thermal/battery check every 5 images — throttle via micro-batch pause without auto-pausing
                if (handledInThisSession % 5 == 0) {
                    currentPolicy = performanceManager.determinePolicy(
                        resourceState = performanceManager.checkResourceState(),
                        chargingOnlyPreference = appPreferences.analyzeWhileChargingOnly.value,
                        batterySaverPreference = appPreferences.pauseOnLowBattery.value,
                        thermalRestrictionPreference = true,
                        configuredAnalysisMode = analysisMode,
                        allowAutoPause = false
                    )
                    if (currentPolicy.thermalYieldDelayMs > 0L) {
                        kotlinx.coroutines.delay(currentPolicy.thermalYieldDelayMs)
                    }
                }
            }

            if (_isPaused.value || _scanProgress.value.state == ScanState.CANCELLED) {
                break
            }

            // Cooperative breathing window between micro-batches so UI & MediaTek NPU stay responsive
            com.example.photo.engine.performance.UiInteractionMonitor.throttleIfUserInteracting()
            kotlinx.coroutines.delay(currentPolicy.thermalYieldDelayMs.coerceAtLeast(35L))
            kotlinx.coroutines.yield()
        }

        if (_isPaused.value || _scanProgress.value.state == ScanState.CANCELLED) {
            return@withContext
        }

        // Persist updated OCR stage EMA benchmark before moving into Dynamic Category Discovery
        val ocrDurationMs = (System.currentTimeMillis() - analysisStartMs).coerceAtLeast(1L)
        if (handledInThisSession > 0) {
            val updatedOcrRates = fullPipelineEtaEstimator.recordBatchCompletion(
                stage = com.example.photo.model.PipelineBenchmarkStage.OCR,
                itemsProcessedInBatch = handledInThisSession,
                batchDurationMs = ocrDurationMs
            )
            runCatching { userPreferencesRepository.saveScanStageRates(updatedOcrRates) }
        }

        // Step 8: Dynamic Category Discovery
        val categoryStagePending = maxOf(decisions.size, 1)
        val catEta = fullPipelineEtaEstimator.update(
            pendingCounts = com.example.photo.model.FullPipelinePendingCounts(
                pendingHash = 0,
                pendingOcr = 0,
                pendingCategory = categoryStagePending
            ),
            activeStage = com.example.photo.model.PipelineBenchmarkStage.CATEGORY,
            processedInActiveStage = 0,
            isPaused = _isPaused.value,
            isCompleted = false
        )
        _scanProgress.value = _scanProgress.value.copy(
            state = ScanState.RUNNING,
            phase = com.example.photo.model.ScanPhase.CATEGORY_DISCOVERY,
            discoveryFraction = null,
            elapsedMillis = elapsedMillisProvider(),
            timeRemainingSeconds = if (_scanProgress.value.pendingAnalysis > 0) catEta.totalRemainingSeconds.toInt().coerceAtLeast(1) else 0,
            pendingHashCount = 0,
            pendingOcrCount = 0,
            pendingCategoryCount = categoryStagePending,
            statusMessage = "Organizing smart categories..."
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
        val discoveryResult = kotlinx.coroutines.withTimeoutOrNull(15_000L) {
            runCatching {
                dynamicCategoryDiscoveryEngine.discoverCategories(allDecisions, allDbCategories)
            }.getOrNull()
        }

        // Step 9: Finalizing - Reload data from SQLite
        _scanProgress.value = _scanProgress.value.copy(
            phase = com.example.photo.model.ScanPhase.FINALIZING,
            discoveryFraction = null,
            elapsedMillis = elapsedMillisProvider(),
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
        val finalTotal = _items.value.size
        val finalProcessed = if (finalCounts.activeCount == 0) {
            finalTotal
        } else {
            (finalTotal - finalCounts.activeCount).coerceIn(0, finalTotal)
        }
        val finalPending = (finalTotal - finalProcessed).coerceAtLeast(0)
        if (_isPaused.value) {
            _scanProgress.value = _scanProgress.value.copy(
                state = ScanState.PAUSED,
                totalDiscovered = finalTotal,
                imagesProcessed = finalProcessed,
                pendingAnalysis = finalPending,
                duplicateImages = _duplicateItems.value.size,
                duplicateBytes = currentDuplicateBytes(),
                failedImages = maxOf(finalCounts.failed, _failedItems.value.size),
                discoveryFraction = null,
                elapsedMillis = elapsedMillisProvider(),
                statusMessage = "Scan paused"
            )
            onProgress?.invoke(finalProcessed, finalTotal)
            return@withContext
        }
        if (_scanProgress.value.state == ScanState.CANCELLED) {
            onProgress?.invoke(finalProcessed, finalTotal)
            return@withContext
        }
        val finalSc = _items.value.count { it.isScreenshot }
        val finalNonSc = (_items.value.size - finalSc).coerceAtLeast(0)
        _scanProgress.value = if (emitCompletionOnFinish) {
            ScanProgressInfo(
                state = ScanState.COMPLETED,
                phase = com.example.photo.model.ScanPhase.IDLE,
                totalDiscovered = finalTotal,
                imagesProcessed = finalProcessed,
                pendingAnalysis = finalPending,
                duplicateImages = _duplicateItems.value.size,
                duplicateBytes = currentDuplicateBytes(),
                failedImages = maxOf(finalCounts.failed, _failedItems.value.size),
                screenshotsCount = finalSc,
                nonScreenshotsCount = finalNonSc,
                discoveryFraction = null,
                elapsedMillis = elapsedMillisProvider(),
                timeRemainingSeconds = 0,
                statusMessage = "All screenshots & non-screenshots are indexed and ready",
                lastCompletedTimestampMs = System.currentTimeMillis()
            )
        } else {
            _scanProgress.value.copy(
                state = ScanState.RUNNING,
                phase = com.example.photo.model.ScanPhase.FINALIZING,
                totalDiscovered = finalTotal,
                imagesProcessed = finalProcessed,
                pendingAnalysis = finalPending,
                duplicateImages = _duplicateItems.value.size,
                duplicateBytes = currentDuplicateBytes(),
                failedImages = maxOf(finalCounts.failed, _failedItems.value.size),
                screenshotsCount = finalSc,
                nonScreenshotsCount = finalNonSc,
                discoveryFraction = null,
                timeRemainingSeconds = 0,
                elapsedMillis = elapsedMillisProvider(),
                statusMessage = "Finalizing library index..."
            )
        }
        onProgress?.invoke(finalProcessed, finalTotal)
        if (analyzedInThisSession > 0) {
            logActivityNotification(
                title = "Library scan complete • $analyzedInThisSession item${if (analyzedInThisSession == 1) "" else "s"} analyzed",
                message = "Updated across ${discoveryResult?.discoveredCategories?.size ?: _categories.value.size} categories",
                type = NotificationType.SCAN_COMPLETE,
                targetRoute = "library",
                itemCount = analyzedInThisSession
            )
        }
        val afterDuplicates = _duplicateItems.value.size
        if (afterDuplicates > previousDuplicates) {
            val newDupes = (afterDuplicates - previousDuplicates).coerceAtLeast(1)
            logActivityNotification(
                title = "$newDupes duplicate${if (newDupes == 1) "" else "s"} found • Free up space",
                message = "Tap to review & remove duplicate copies",
                type = NotificationType.DUPLICATES_FOUND,
                targetRoute = "duplicates",
                itemCount = newDupes
            )
        }
        val afterFailed = _failedItems.value.size
        if (afterFailed > previousFailed) {
            val newFailed = (afterFailed - previousFailed).coerceAtLeast(1)
            logActivityNotification(
                title = "$newFailed item${if (newFailed == 1) "" else "s"} couldn't be processed",
                message = "Tap to inspect in Failed folder",
                type = NotificationType.SCAN_FAILED,
                targetRoute = "failed",
                itemCount = newFailed
            )
        }
    }

    private suspend fun runSingleItemIntelligence(
        item: ScreenshotItem,
        queueImageId: Long,
        allowDeepVisualAi: Boolean,
        emitScanPhases: Boolean = false,
        onPhaseUpdate: ((com.example.photo.model.ScanPhase) -> Unit)? = null,
        predecodedSharedBitmap: Bitmap? = null
    ): ClassificationDecision? {
        var bitmap: Bitmap? = null
        return try {
            bitmap = predecodedSharedBitmap
                ?: com.example.photo.engine.performance.FastSingleDecodePipeline.decodeSharedMasterBitmap(
                    context = context,
                    uri = item.uri,
                    filePath = item.filePath
                )
                ?: loadBitmapFromUri(item.uri)
            if (bitmap == null) {
                throw IllegalStateException("Corrupt or unreadable image bitmap for ${item.filename}")
            }

            // Step 1: Bundled ML Kit OCR
            queueDao.updateStage(queueImageId, ProcessingStage.OCR)
            if (onPhaseUpdate != null) {
                onPhaseUpdate(com.example.photo.model.ScanPhase.OCR_PROCESSING)
            } else if (emitScanPhases) {
                val nowMs = System.currentTimeMillis()
                if ((nowMs - lastScanProgressEmitMs) >= 85L) {
                    lastScanProgressEmitMs = nowMs
                    val folderLabel = com.example.photo.model.ScanTelemetryFormatter.extractFolderLabel(
                        filePath = item.filePath,
                        relativePath = item.originalRelativePath
                    )
                    _scanProgress.value = _scanProgress.value.copy(
                        state = ScanState.RUNNING,
                        phase = com.example.photo.model.ScanPhase.OCR_PROCESSING,
                        currentFileName = item.filename,
                        currentFolderLabel = folderLabel,
                        statusMessage = "$folderLabel • ${item.filename}"
                    )
                }
            }
            val ocrResult = offlineOcrEngine.processImage(bitmap, item.id)

            // Step 2: Feature extraction
            val features = featureExtractionEngine.extractFeatures(
                imageId = item.id,
                ocrResult = ocrResult,
                width = item.width,
                height = item.height,
                dateAddedTimestamp = item.dateAdded
            )

            // Step 3: Content Type & Purpose Detection
            if (onPhaseUpdate != null) {
                onPhaseUpdate(com.example.photo.model.ScanPhase.CLASSIFICATION)
            } else if (emitScanPhases && (System.currentTimeMillis() - lastScanProgressEmitMs) >= 85L) {
                lastScanProgressEmitMs = System.currentTimeMillis()
                _scanProgress.value = _scanProgress.value.copy(
                    phase = com.example.photo.model.ScanPhase.CLASSIFICATION
                )
            }
            val contentTypeResult = contentTypeDetector.detectContentType(features, ocrResult.rawText)
            purposeDetector.detectPurpose(features, contentTypeResult, ocrResult.rawText)

            // Step 4: Primary Vision Model embedding (512D MobileCLIP-S0 LiteRT + MobileNetV3 fallback)
            queueDao.updateStage(queueImageId, ProcessingStage.VISION_AI)
            if (onPhaseUpdate != null) {
                onPhaseUpdate(com.example.photo.model.ScanPhase.AI_IMAGE_ANALYSIS)
            } else if (emitScanPhases && (System.currentTimeMillis() - lastScanProgressEmitMs) >= 85L) {
                lastScanProgressEmitMs = System.currentTimeMillis()
                _scanProgress.value = _scanProgress.value.copy(
                    phase = com.example.photo.model.ScanPhase.AI_IMAGE_ANALYSIS
                )
            }
            val clipVec = if (allowDeepVisualAi) {
                try {
                    semanticVisionEngine.encodeImageMultiCrop(bitmap)
                } catch (_: Throwable) {
                    FloatArray(0)
                }
            } else {
                FloatArray(0)
            }
            val semanticClassification = if (clipVec.isNotEmpty()) {
                try {
                    semanticVisionEngine.classifySceneEmbedding(clipVec)
                } catch (_: Throwable) {
                    null
                }
            } else {
                null
            }
            if (clipVec.isNotEmpty()) {
                semanticEmbeddingDao.upsertEmbedding(
                    ImageEmbeddingEntity(
                        imageId = item.id,
                        dimension = clipVec.size,
                        embeddingBlob = SemanticEmbeddingDao.floatArrayToBytes(clipVec),
                        topSceneLabel = semanticClassification?.primaryLabel,
                        topSceneScore = semanticClassification?.bestScore ?: 0f,
                        secondSceneScore = semanticClassification?.secondBestScore ?: 0f,
                        sceneMargin = semanticClassification?.margin ?: 0f,
                        modelVersion = SemanticVisionEngine.MULTIMODAL_MODEL_VERSION
                    )
                )
            }
            val visualEmbedding = if (clipVec.isNotEmpty()) {
                clipVec
            } else if (allowDeepVisualAi) {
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
            queueDao.updateStage(queueImageId, ProcessingStage.UNIFIED_INTELLIGENCE)
            val activeModelVersion = when {
                clipVec.isNotEmpty() -> SemanticVisionEngine.MULTIMODAL_MODEL_VERSION
                visualEmbedding != null -> "${aiModelManager.adapter.modelName}-v1"
                else -> "OCR-ONLY"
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
                learnedConceptBoosts = learnedBoosts,
                semanticClassification = semanticClassification,
                isScreenshot = item.isScreenshot,
                folderHint = item.bucketName ?: item.originalRelativePath ?: item.filePath
            )
            val decision = unifiedIntelligenceEngine.toClassificationDecision(understanding)

            // Step 7: Persist Analysis Metadata & sync SQLite FTS5 table
            queueDao.updateStage(queueImageId, ProcessingStage.SEARCH_INDEXING)
            if (onPhaseUpdate != null) {
                onPhaseUpdate(com.example.photo.model.ScanPhase.SEARCH_INDEXING)
            } else if (emitScanPhases) {
                _scanProgress.value = _scanProgress.value.copy(
                    phase = com.example.photo.model.ScanPhase.SEARCH_INDEXING
                )
            }
            val fullModelVersion = "Unified-v2:$activeModelVersion"
            val resolvedSourcePlatform = features.entities.domains.firstOrNull()
                ?: inferSourcePlatformLabel(item)
            analysisDao.saveAnalysisResult(
                AnalysisRecord(
                    imageId = item.id,
                    aiTitle = "${understanding.primaryConcept.name} • ${understanding.mainTopic}",
                    aiDescription = understanding.summary,
                    topic = understanding.mainTopic,
                    subtopic = understanding.subtopic,
                    contentType = understanding.structuralType.structuralType.displayName,
                    purpose = understanding.detectedPurpose,
                    sourcePlatform = resolvedSourcePlatform,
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

            // Clear failure state & mark analyzed in images table
            imageRecordDao.markImageAnalyzed(item.id, fullModelVersion)
            evaluateAndPersistEphemeralExpiry(
                item = item,
                ocrText = ocrResult.fullText,
                semanticLabel = semanticClassification?.primaryLabel,
                detectedConcepts = understanding.allRankedConcepts.map { it.name }
            )
            sealCameraCaptureIfEligible(item)
            if (!item.isVideo && !item.isRecycled && !item.isHidden) {
                runCatching {
                    faceClusteringEngine.clusterDecodedImageIfUnscanned(
                        item = item,
                        sharedBitmap = bitmap
                    )
                }
            }
            if (!item.isVideo && !item.isScreenshot) {
                val cameraSignals = com.example.photo.engine.location.ExifLocationExtractor.extractCameraAndSelfieFlags(
                    context = context,
                    uri = item.uri,
                    filePath = item.filePath,
                    filename = item.filename
                )
                if (cameraSignals.isSelfie || cameraSignals.hasCameraExif) {
                    imageRecordDao.updateCameraAndSelfieFlags(
                        id = item.id,
                        isSelfie = cameraSignals.isSelfie,
                        hasCameraExif = cameraSignals.hasCameraExif
                    )
                }
            }
            queueDao.markCompleted(queueImageId)
            decision
        } catch (e: kotlinx.coroutines.CancellationException) {
            queueDao.markCancelled(queueImageId)
            throw e
        } catch (e: Exception) {
            android.util.Log.e("MediaRepository", "Failed analyzing screenshot ${item.id}", e)
            try {
                imageRecordDao.markImageFailed(item.id)
            } catch (_: Exception) {}
            queueDao.markFailed(queueImageId, e.localizedMessage ?: "Unknown error", canRetry = true)
            null
        } finally {
            try {
                bitmap?.recycle()
            } catch (_: Exception) {}
        }
    }

    /**
     * Immediately runs or retrieves the full on-device intelligence pipeline (OCR, MobileCLIP vision,
     * topic/subtopic/reasoning, and SQLite indexing) for a single image opened in the viewer.
     */
    suspend fun ensureImageAnalyzedNow(fallbackItem: ScreenshotItem): ScreenshotItem? = withContext(Dispatchers.IO) {
        if (fallbackItem.isVideo) return@withContext fallbackItem
        try {
            val dbExisting = try { imageRecordDao.getImageById(fallbackItem.id) } catch (_: Exception) { null }
            val candidate = dbExisting ?: fallbackItem
            if (dbExisting != null && !isAnalysisStale(dbExisting) && !dbExisting.aiTitle.isNullOrBlank()) {
                return@withContext dbExisting
            }

            if (dbExisting == null) {
                imageRecordDao.insertOrUpdate(
                    ImageEntity(
                        id = fallbackItem.id,
                        uriString = fallbackItem.uri.toString(),
                        filePath = fallbackItem.filePath,
                        filename = fallbackItem.filename,
                        mimeType = fallbackItem.originalMimeType ?: "image/*",
                        sizeBytes = fallbackItem.sizeBytes,
                        width = fallbackItem.width,
                        height = fallbackItem.height,
                        dateAdded = fallbackItem.dateAdded,
                        dateModified = fallbackItem.dateModified,
                        isScreenshot = fallbackItem.isScreenshot,
                        originalRelativePath = fallbackItem.originalRelativePath,
                        originalDisplayName = fallbackItem.originalDisplayName ?: fallbackItem.filename,
                        originalMimeType = fallbackItem.originalMimeType,
                        originalDateTaken = fallbackItem.originalDateTaken,
                        thumbnailPath = fallbackItem.thumbnailPath,
                        isVideo = false,
                        bucketId = fallbackItem.bucketId,
                        bucketName = fallbackItem.bucketName
                    )
                )
            }

            queueDao.enqueueBatch(
                listOf(
                    QueueItem(
                        imageId = candidate.id,
                        uriString = candidate.uri.toString(),
                        priority = QueuePriority.CRITICAL,
                        state = QueueState.PENDING
                    )
                ),
                forceReenqueue = true
            )
            queueDao.markProcessing(candidate.id, ProcessingStage.VALIDATION)
            val decision = runSingleItemIntelligence(
                item = candidate,
                queueImageId = candidate.id,
                allowDeepVisualAi = true,
                emitScanPhases = false
            )
            ensureImageFaceScannedNow(candidate.id, candidate)
            if (decision != null) {
                val allDbCats = try { categoryDao.getAllCategories() } catch (_: Exception) { _categories.value }
                dynamicCategoryDiscoveryEngine.discoverCategories(listOf(decision), allDbCats)
                _categories.value = categoryDao.getAllCategories()
                reloadItemsAndRecycleBin()
                recalculateCategoryCounts()
                try { searchDao.ensureFtsIndexed(forceRebuild = false) } catch (_: Exception) {}
            }
            try { imageRecordDao.getImageById(candidate.id) } catch (_: Exception) { candidate }
        } catch (e: Exception) {
            android.util.Log.w("MediaRepository", "ensureImageAnalyzedNow failed for ${fallbackItem.id}: ${e.message}")
            null
        }
    }

    /**
     * Retries OCR and intelligence analysis on failed images, clearing `isFailed` on success.
     * Returns the number of images that recovered successfully.
     */
    suspend fun retryFailedImages(
        ids: Set<Long>? = null,
        analysisMode: String = "Balanced"
    ): Int = withContext(Dispatchers.IO) {
        if (_isRetryingFailed.value) return@withContext 0
        _isRetryingFailed.value = true
        try {
            val failedPool = try { imageRecordDao.getFailedImages() } catch (_: Exception) { _failedItems.value }
            val targets = if (ids != null) failedPool.filter { it.id in ids } else failedPool
            if (targets.isEmpty()) return@withContext 0

            val queueItems = targets.map {
                QueueItem(
                    imageId = it.id,
                    uriString = it.uri.toString(),
                    priority = QueuePriority.CRITICAL,
                    state = QueueState.PENDING
                )
            }
            queueDao.enqueueBatch(queueItems, forceReenqueue = true)

            val policy = performanceManager.determinePolicy(
                resourceState = performanceManager.checkResourceState(),
                configuredAnalysisMode = analysisMode
            )

            val decisions = mutableListOf<ClassificationDecision>()
            for (item in targets) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                queueDao.markProcessing(item.id, ProcessingStage.VALIDATION)
                val decision = runSingleItemIntelligence(
                    item = item,
                    queueImageId = item.id,
                    allowDeepVisualAi = policy.allowDeepVisualAi,
                    emitScanPhases = false
                )
                if (decision != null) {
                    decisions.add(decision)
                }
            }

            if (decisions.isNotEmpty()) {
                val allDbCategories = try { categoryDao.getAllCategories() } catch (_: Exception) { _categories.value }
                dynamicCategoryDiscoveryEngine.discoverCategories(decisions, allDbCategories)
                _categories.value = categoryDao.getAllCategories()
                try {
                    searchDao.ensureFtsIndexed(forceRebuild = true)
                } catch (_: Exception) {}
            }

            reloadItemsAndRecycleBin()
            recalculateCategoryCounts()
            checkAndClearEligibleNewBadges()
            decisions.size
        } finally {
            _isRetryingFailed.value = false
        }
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

    suspend fun runDeepFacePassForPipeline(
        elapsedMillisProvider: () -> Long = { _scanProgress.value.elapsedMillis },
        onCheckpoint: (() -> Unit)? = null,
        updateScanProgress: Boolean = true
    ) = withContext(Dispatchers.IO) {
        try {
            val snapshot = getAllDevicePhotosSnapshotForFaces(forceMediaStoreRefresh = false)
            if (snapshot.isEmpty()) return@withContext
            val totalFacesQueue = faceClusteringEngine.countRemainingUnscanned(snapshot)
            if (totalFacesQueue <= 0) return@withContext

            _isScanningFaces.value = true
            val libraryTotal = maxOf(_scanProgress.value.totalDiscovered, _items.value.size)
            val baseProcessed = _scanProgress.value.imagesProcessed.coerceIn(0, libraryTotal)
            var sessionFacesDone = 0
            val facePassStartMs = System.currentTimeMillis()
            while (!_isPaused.value && _scanProgress.value.state != ScanState.CANCELLED) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                val remaining = faceClusteringEngine.countRemainingUnscanned(snapshot)
                if (remaining <= 0) break

                val batchSize = 25
                var batchProcessedCount = 0
                val changed = faceClusteringEngine.clusterUnscannedImages(
                    items = snapshot,
                    batchLimit = batchSize,
                    cooperativeYieldDelayMs = 0L,
                    onItemProcessed = { processed, _, itemChanged ->
                        batchProcessedCount = processed
                        val curTotalDone = (sessionFacesDone + processed).coerceIn(0, totalFacesQueue)
                        val preservedPending = (libraryTotal - baseProcessed).coerceAtLeast(0)
                        val remFaces = (totalFacesQueue - curTotalDone).coerceAtLeast(0)
                        val catSnap = fullPipelineEtaEstimator.update(
                            pendingCounts = com.example.photo.model.FullPipelinePendingCounts(
                                pendingHash = 0,
                                pendingOcr = 0,
                                pendingCategory = remFaces
                            ),
                            activeStage = com.example.photo.model.PipelineBenchmarkStage.CATEGORY,
                            processedInActiveStage = curTotalDone,
                            isPaused = _isPaused.value,
                            isCompleted = false
                        )
                        if (updateScanProgress) {
                            _scanProgress.value = _scanProgress.value.copy(
                                state = if (_isPaused.value) ScanState.PAUSED else ScanState.RUNNING,
                                phase = com.example.photo.model.ScanPhase.FINALIZING,
                                totalDiscovered = libraryTotal,
                                imagesProcessed = baseProcessed,
                                pendingAnalysis = preservedPending,
                                currentFolderLabel = "People & Faces",
                                currentFileName = "Clustering faces ($curTotalDone/$totalFacesQueue)",
                                discoveryFraction = null,
                                timeRemainingSeconds = if (remFaces > 0) catSnap.totalRemainingSeconds.toInt().coerceAtLeast(1) else 0,
                                pendingHashCount = 0,
                                pendingOcrCount = 0,
                                pendingCategoryCount = remFaces,
                                elapsedMillis = elapsedMillisProvider(),
                                statusMessage = "Pass 2/2: Real-Human Face Clustering ($curTotalDone/$totalFacesQueue)"
                            )
                        }
                        if (itemChanged && processed % 6 == 0) {
                            reloadPeopleClusters()
                        }
                    }
                )
                if (batchProcessedCount <= 0) {
                    break
                }
                sessionFacesDone = (sessionFacesDone + batchProcessedCount).coerceAtMost(totalFacesQueue)
                if (changed) {
                    personDao.consolidateFragmentedClusters()
                    reloadPeopleClusters()
                }
                onCheckpoint?.invoke()
            }
            if (updateScanProgress && !_isPaused.value && _scanProgress.value.state != ScanState.CANCELLED) {
                _scanProgress.value = _scanProgress.value.copy(
                    state = ScanState.COMPLETED,
                    phase = com.example.photo.model.ScanPhase.IDLE,
                    totalDiscovered = libraryTotal,
                    imagesProcessed = libraryTotal,
                    pendingAnalysis = 0,
                    pendingHashCount = 0,
                    pendingOcrCount = 0,
                    pendingCategoryCount = 0,
                    currentFileName = null,
                    currentFolderLabel = null,
                    timeRemainingSeconds = 0,
                    elapsedMillis = elapsedMillisProvider(),
                    statusMessage = "Scan Complete",
                    lastCompletedTimestampMs = System.currentTimeMillis()
                )
            }
            val facePassDurMs = (System.currentTimeMillis() - facePassStartMs).coerceAtLeast(1L)
            if (sessionFacesDone > 0) {
                val updatedCatRates = fullPipelineEtaEstimator.recordBatchCompletion(
                    stage = com.example.photo.model.PipelineBenchmarkStage.CATEGORY,
                    itemsProcessedInBatch = sessionFacesDone,
                    batchDurationMs = facePassDurMs
                )
                runCatching { userPreferencesRepository.saveScanStageRates(updatedCatRates) }
            }
        } catch (_: kotlinx.coroutines.CancellationException) {
            throw kotlinx.coroutines.CancellationException()
        } catch (e: Throwable) {
            android.util.Log.w("MediaRepository", "Deep face pass in pipeline failed: ${e.message}")
        } finally {
            _isScanningFaces.value = false
        }
    }

    fun clearPauseForNewScan() {
        _isPaused.value = false
    }

    fun pauseScan(elapsedMillis: Long = _scanProgress.value.elapsedMillis) {
        _isPaused.value = true
        val current = _scanProgress.value
        scanEtaCalculator.onPause(current.pendingAnalysis)
        val pendingCounts = com.example.photo.model.FullPipelineEtaEstimator.deriveStagePendingCounts(current)
        fullPipelineEtaEstimator.onPause(pendingCounts)
        try {
            queueDao.pauseAllActive()
        } catch (_: Exception) {}
        _scanProgress.value = current.copy(
            state = ScanState.PAUSED,
            elapsedMillis = elapsedMillis,
            statusMessage = "Scan paused"
        )
    }

    fun resumeScan(elapsedMillis: Long = _scanProgress.value.elapsedMillis) {
        _isPaused.value = false
        val current = _scanProgress.value
        val resumedEta = scanEtaCalculator.onResume(
            processedCount = current.imagesProcessed,
            pendingCount = current.pendingAnalysis,
            activeElapsedMs = elapsedMillis
        )
        val pendingCounts = com.example.photo.model.FullPipelineEtaEstimator.deriveStagePendingCounts(current)
        val fullResumed = fullPipelineEtaEstimator.onResume(
            pendingCounts = pendingCounts,
            processedCountInActiveStage = current.imagesProcessed,
            activeStage = com.example.photo.model.FullPipelineEtaEstimator.mapScanPhaseToBenchmarkStage(current.phase)
        )
        val resumedState = if (current.isDiscoveringPhase) ScanState.DISCOVERING else ScanState.RUNNING
        _scanProgress.value = current.copy(
            state = resumedState,
            elapsedMillis = elapsedMillis,
            timeRemainingSeconds = maxOf(
                fullResumed.totalRemainingSeconds.toInt(),
                if (resumedEta.isWarmingUp) 0 else resumedEta.remainingSeconds.toInt()
            ),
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
            duplicateImages = _duplicateItems.value.size,
            duplicateBytes = currentDuplicateBytes(),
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
        scheduleAutoExternalBackup()
    }

    fun setFavorite(id: Long, favorite: Boolean) {
        try {
            imageRecordDao.setFavorite(id, favorite)
        } catch (_: Exception) {}

        _items.value = _items.value.map { item ->
            if (item.id == id) item.copy(isFavorite = favorite) else item
        }
    }

    fun extractFastBucketExifSignals(
        item: ScreenshotItem
    ): com.example.photo.engine.location.CameraExifSignals {
        return com.example.photo.engine.location.ExifLocationExtractor.extractCameraAndSelfieFlags(
            context = context,
            uri = item.uri,
            filePath = item.filePath,
            filename = item.filename
        )
    }

    private fun ensureVideoRecordExists(video: VideoMediaItem) {
        try {
            if (imageRecordDao.getImagesByIds(listOf(video.id)).isEmpty()) {
                imageRecordDao.insertOrUpdate(
                    ImageEntity(
                        id = video.id,
                        uriString = video.uri.toString(),
                        filePath = video.filePath,
                        filename = video.filename,
                        mimeType = "video/mp4",
                        sizeBytes = video.sizeBytes,
                        width = video.width,
                        height = video.height,
                        dateAdded = video.dateAdded,
                        dateModified = video.dateAdded,
                        isScreenshot = false,
                        isVideo = true,
                        durationMs = video.durationMs,
                        bucketId = video.bucketId,
                        bucketName = video.bucketName,
                        status = "ANALYZED",
                        originalRelativePath = video.relativePath
                    )
                )
            }
        } catch (_: Exception) {}
    }

    fun syncVideoFavoriteState(video: VideoMediaItem, favorite: Boolean) {
        ensureVideoRecordExists(video)
        setFavorite(video.id, favorite)
        recalculateCollectionCounts()
        reloadItemsAndRecycleBin()
    }

    fun syncVideoSavedState(video: VideoMediaItem, saved: Boolean) {
        ensureVideoRecordExists(video)
        if (saved) {
            addToCollection(setOf(video.id), "col_saved")
        } else {
            removeFromCollection(setOf(video.id), "col_saved")
        }
        reloadItemsAndRecycleBin()
    }

    fun applyOptimisticMoveToRecycleBin(ids: Set<Long>) {
        if (ids.isEmpty()) return
        @Suppress("SENSELESS_COMPARISON")
        val existingItems = if (_items != null) _items.value else emptyList()
        val movedToTrash = existingItems.filter { it.id in ids }.map { it.copy(isRecycled = true) }
        if (existingItems.isNotEmpty()) {
            _items.value = existingItems.filterNot { it.id in ids }
        }
        @Suppress("SENSELESS_COMPARISON")
        if (_recycledItems != null && movedToTrash.isNotEmpty()) {
            val existingRecycled = _recycledItems.value.filterNot { it.id in ids }
            _recycledItems.value = movedToTrash + existingRecycled
        }
    }

    fun moveToRecycleBin(ids: Set<Long>) {
        if (ids.isEmpty()) return
        applyOptimisticMoveToRecycleBin(ids)
        try {
            imageRecordDao.moveToRecycleBin(ids)
            logActivityNotification(
                title = "${ids.size} item${if (ids.size == 1) "" else "s"} moved to Recycle Bin",
                message = "Tap to review or restore deleted items",
                type = NotificationType.RECYCLE_CLEANUP,
                targetRoute = "recycle_bin",
                itemCount = ids.size,
                showPopup = false
            )
            recalculateCategoryCounts()
            checkAndClearEligibleNewBadges()
        } catch (_: Exception) {}
    }

    fun setImagesArchived(ids: Set<Long>, archived: Boolean) {
        if (ids.isEmpty()) return
        // Instant optimistic StateFlow emission (<5ms, zero 6,000+ row DB reload blocking UI)
        val toggledItems = mutableListOf<ScreenshotItem>()
        _items.value = _items.value.map { cur ->
            if (cur.id in ids) {
                cur.copy(isArchived = archived).also { toggledItems.add(it) }
            } else cur
        }
        if (_archivedItems != null) {
            _archivedItems.value = if (archived) {
                val existingIds = _archivedItems.value.map { it.id }.toSet()
                toggledItems.filterNot { it.id in existingIds } + _archivedItems.value
            } else {
                _archivedItems.value.filterNot { it.id in ids }
            }
        }
        notificationPrefsScope.launch {
            try {
                imageRecordDao.setImagesArchived(ids, archived)
                if (archived) {
                    logActivityNotification(
                        title = "${ids.size} item${if (ids.size == 1) "" else "s"} archived",
                        message = "Kept safely out of main timeline",
                        type = NotificationType.VAULT_PRIVACY,
                        targetRoute = "archive",
                        itemCount = ids.size,
                        showPopup = false
                    )
                }
            } catch (_: Exception) {}
        }
    }

    fun setImagesLocation(ids: Set<Long>, locationName: String?) {
        if (ids.isEmpty()) return
        try {
            imageRecordDao.setImagesLocation(ids, locationName)
        } catch (_: Exception) {}

        reloadItemsAndRecycleBin()
    }

    private fun evaluateAndPersistEphemeralExpiry(
        item: ScreenshotItem,
        ocrText: String?,
        semanticLabel: String?,
        detectedConcepts: List<String>
    ) {
        if (item.isVideo || item.isHidden || item.isRecycled || item.isArchived) return
        val prefs = AppPreferences(context)
        val result = com.example.photo.engine.intelligence.EphemeralIntentDetector.classify(
            ocrText = ocrText,
            semanticLabel = semanticLabel,
            detectedConcepts = detectedConcepts,
            folderHint = item.bucketName ?: item.originalRelativePath ?: item.filePath,
            isScreenshot = item.isScreenshot,
            captureTimestampMs = if (item.dateAdded > 0L) item.dateAdded else item.dateModified,
            defaultWindowHours = prefs.smartIntentExpiryWindowHours.value
        ) ?: return

        try {
            val (existingCategory, currentlyEnabled) = imageRecordDao.isAutoExpireExplicitlyDisabledOrActive(item.id)
            // Preserve prior user decision (e.g. "Keep" -> ephemeral_category set, auto_expire_enabled = 0)
            if (existingCategory != null) {
                return
            }
            val shouldArm = prefs.smartIntentExpiryEnabled.value &&
                result.category.id in prefs.smartIntentEnabledCategories.value &&
                !currentlyEnabled
            imageRecordDao.updateEphemeralExpiryState(
                id = item.id,
                ephemeralCategory = result.category.id,
                autoExpireEnabled = shouldArm,
                expiresAtTimestampMs = if (shouldArm) result.suggestedExpiresAtMs else null
            )
        } catch (_: Exception) {}
    }

    fun setImageAutoExpire(imageId: Long, enabled: Boolean) {
        try {
            val prefs = AppPreferences(context)
            val (existingCategory, _) = imageRecordDao.isAutoExpireExplicitlyDisabledOrActive(imageId)
            val resolvedCategory = existingCategory?.takeIf { it.isNotBlank() } ?: "MANUAL"
            val expiresAt = if (enabled) {
                com.example.photo.engine.intelligence.EphemeralIntentDetector.computeManualExpiryTimestamp(
                    windowHours = prefs.smartIntentExpiryWindowHours.value
                )
            } else {
                null
            }
            imageRecordDao.updateEphemeralExpiryState(
                id = imageId,
                ephemeralCategory = resolvedCategory,
                autoExpireEnabled = enabled,
                expiresAtTimestampMs = expiresAt
            )
            reloadItemsAndRecycleBin()
        } catch (e: Exception) {
            android.util.Log.e("MediaRepository", "Failed updating auto-expire for $imageId", e)
        }
    }

    fun applySmartIntentRulesToIndexedItems(): Int {
        val prefs = AppPreferences(context)
        if (!prefs.smartIntentExpiryEnabled.value) return 0
        val windowHours = prefs.smartIntentExpiryWindowHours.value
        val enabledCategories = prefs.smartIntentEnabledCategories.value
        val nowMs = System.currentTimeMillis()
        var updatedCount = 0
        try {
            val snapshot = _items.value
            for (item in snapshot) {
                if (item.isVideo || item.isHidden || item.isRecycled || item.isArchived) continue
                if (item.ephemeralCategory != null || item.autoExpireEnabled) continue
                if (item.ocrText.isNullOrBlank()) continue
                val classified = com.example.photo.engine.intelligence.EphemeralIntentDetector.classify(
                    ocrText = item.ocrText,
                    semanticLabel = item.aiTitle ?: item.topic,
                    detectedConcepts = item.relatedConcepts,
                    folderHint = item.bucketName ?: item.originalRelativePath ?: item.filePath,
                    isScreenshot = item.isScreenshot,
                    captureTimestampMs = if (item.dateAdded > 0L) item.dateAdded else item.dateModified,
                    defaultWindowHours = windowHours,
                    nowMs = nowMs
                ) ?: continue
                val shouldArm = classified.category.id in enabledCategories
                imageRecordDao.updateEphemeralExpiryState(
                    id = item.id,
                    ephemeralCategory = classified.category.id,
                    autoExpireEnabled = shouldArm,
                    expiresAtTimestampMs = if (shouldArm) classified.suggestedExpiresAtMs else null
                )
                updatedCount++
            }
            if (updatedCount > 0) {
                reloadItemsAndRecycleBin()
            }
        } catch (_: Exception) {}
        return updatedCount
    }

    fun processDueEphemeralExpiries(nowMs: Long = System.currentTimeMillis()): Int {
        val prefs = AppPreferences(context)
        val dueIds = try {
            imageRecordDao.getDueExpiredImageIds(nowMs).toSet()
        } catch (_: Exception) {
            emptySet()
        }
        if (dueIds.isEmpty()) return 0

        val action = com.example.photo.engine.intelligence.EphemeralExpiryAction.fromId(
            prefs.smartIntentExpiryAction.value
        )
        try {
            when (action) {
                com.example.photo.engine.intelligence.EphemeralExpiryAction.AUTO_ARCHIVE -> {
                    imageRecordDao.setImagesArchived(dueIds, true)
                    imageRecordDao.clearAutoExpireFlags(dueIds)
                    logActivityNotification(
                        title = "${dueIds.size} temporary capture${if (dueIds.size == 1) "" else "s"} auto-archived",
                        message = "Expired Smart Intent captures archived safely",
                        type = NotificationType.RECYCLE_CLEANUP,
                        targetRoute = "archive",
                        itemCount = dueIds.size,
                        showPopup = false
                    )
                }
                com.example.photo.engine.intelligence.EphemeralExpiryAction.RECYCLE_BIN -> {
                    imageRecordDao.moveToRecycleBin(dueIds)
                    imageRecordDao.clearAutoExpireFlags(dueIds)
                    logActivityNotification(
                        title = "${dueIds.size} temporary capture${if (dueIds.size == 1) "" else "s"} expired",
                        message = "Moved to Recycle Bin by Smart Intent Expiry",
                        type = NotificationType.RECYCLE_CLEANUP,
                        targetRoute = "recycle_bin",
                        itemCount = dueIds.size,
                        showPopup = false
                    )
                }
            }
            reloadItemsAndRecycleBin()
        } catch (e: Exception) {
            android.util.Log.e("MediaRepository", "Failed processing due ephemeral expiries", e)
        }
        return dueIds.size
    }

    private suspend fun sealCameraCaptureIfEligible(item: ScreenshotItem) {
        if (!item.authenticitySealStatus.isNullOrBlank()) return
        if (!com.example.photo.engine.security.ProofOfAuthenticityEngine.isEligibleCameraCapture(item)) return
        try {
            val seal = com.example.photo.engine.security.ProofOfAuthenticityEngine.sealCapturedMedia(
                context = context,
                item = item,
                markAsEdited = false
            ) ?: return
            imageRecordDao.updateAuthenticitySeal(
                id = item.id,
                status = seal.status,
                signature = seal.signatureBase64,
                sealedSha256 = seal.sealedSha256,
                sealedAtMs = seal.sealedAtMs
            )
        } catch (_: Exception) {}
    }

    fun setImageEmergencyIce(imageId: Long, isEmergencyIce: Boolean) {
        // Instant optimistic StateFlow emission (<5ms) + single-row DAO update on Dispatchers.IO (`103439.jpg`)
        _items.value = _items.value.map { cur ->
            if (cur.id == imageId) cur.copy(isEmergencyIce = isEmergencyIce) else cur
        }
        notificationPrefsScope.launch {
            try {
                imageRecordDao.setEmergencyIce(imageId, isEmergencyIce)
            } catch (e: Exception) {
                android.util.Log.e("MediaRepository", "Failed updating Emergency ICE flag for $imageId", e)
            }
        }
    }

    suspend fun sealAndVerifyAuthenticity(
        item: ScreenshotItem,
        forceCreateSealIfMissing: Boolean = false
    ): com.example.photo.engine.security.AuthenticityVerificationReport {
        val currentItem = if (forceCreateSealIfMissing && item.authenticitySealStatus.isNullOrBlank()) {
            val isEdited = item.filename.contains("_edit", ignoreCase = true) ||
                item.filename.contains("Collage_", ignoreCase = true)
            val created = com.example.photo.engine.security.ProofOfAuthenticityEngine.sealCapturedMedia(
                context = context,
                item = item,
                markAsEdited = isEdited
            )
            if (created != null) {
                imageRecordDao.updateAuthenticitySeal(
                    id = item.id,
                    status = created.status,
                    signature = created.signatureBase64,
                    sealedSha256 = created.sealedSha256,
                    sealedAtMs = created.sealedAtMs
                )
                reloadItemsAndRecycleBin()
                item.copy(
                    authenticitySealStatus = created.status,
                    authenticitySealSignature = created.signatureBase64,
                    authenticitySealedSha256 = created.sealedSha256,
                    authenticitySealedAtMs = created.sealedAtMs
                )
            } else {
                item
            }
        } else {
            item
        }
        return com.example.photo.engine.security.ProofOfAuthenticityEngine.verifyMediaIntegrity(
            context = context,
            item = currentItem
        )
    }

    fun updateImagesTimestamp(updates: Map<Long, Pair<Long, Long>>) {
        if (updates.isEmpty()) return
        try {
            imageRecordDao.updateImagesTimestamp(updates)
        } catch (_: Exception) {}
        _items.value = _items.value.map { item ->
            val upd = updates[item.id]
            if (upd != null) {
                item.copy(
                    dateAdded = upd.first,
                    dateModified = upd.second,
                    originalDateTaken = upd.first
                )
            } else item
        }
        reloadItemsAndRecycleBin()
    }

    fun addItemsToMoment(momentId: Long, imageIds: Set<Long>) {
        if (imageIds.isEmpty()) return
        val existing = _curatedMoments.value.find { it.momentId == momentId }?.items?.map { it.id }.orEmpty()
        val combined = (existing + imageIds.toList()).distinct()
        momentDao.setMomentImages(momentId, combined)
        reloadCuratedMoments()
    }

    fun restoreFromRecycleBin(ids: Set<Long>) {
        try {
            imageRecordDao.restoreFromRecycleBin(ids)
        } catch (_: Exception) {}

        reloadItemsAndRecycleBin()
        recalculateCategoryCounts()
        checkAndClearEligibleNewBadges()
    }

    fun applyOptimisticPermanentDelete(ids: Set<Long>): Long {
        if (ids.isEmpty()) return 0L
        @Suppress("SENSELESS_COMPARISON")
        val pool = (if (_recycledItems != null) _recycledItems.value else emptyList()) +
            (if (_items != null) _items.value else emptyList()) +
            (if (_archivedItems != null) _archivedItems.value else emptyList())
        val freedBytes = pool.filter { it.id in ids }.sumOf { it.sizeBytes.coerceAtLeast(0L) }

        @Suppress("SENSELESS_COMPARISON")
        if (_recycledItems != null) {
            _recycledItems.value = _recycledItems.value.filterNot { it.id in ids }
        }
        @Suppress("SENSELESS_COMPARISON")
        if (_items != null) {
            _items.value = _items.value.filterNot { it.id in ids }
        }
        @Suppress("SENSELESS_COMPARISON")
        if (_archivedItems != null) {
            _archivedItems.value = _archivedItems.value.filterNot { it.id in ids }
        }
        return freedBytes
    }

    fun permanentlyDelete(ids: Set<Long>) {
        if (ids.isEmpty()) return
        val freedBytes = applyOptimisticPermanentDelete(ids)
        try {
            com.example.photo.engine.storage.TrashSyncReconciler.purgeGhostMetadataAndCaches(
                context = context,
                db = runCatching { db }.getOrNull(),
                imageRecordDao = imageRecordDao,
                idsToPurge = ids
            )
            val freedMb = String.format(Locale.getDefault(), "%.1f MB", freedBytes / (1024.0 * 1024.0))
            logActivityNotification(
                title = "Recycle Bin cleaned • $freedMb freed",
                message = "Permanently removed ${ids.size} item${if (ids.size == 1) "" else "s"}",
                type = NotificationType.RECYCLE_CLEANUP,
                targetRoute = "recycle_bin",
                itemCount = ids.size,
                showPopup = ids.size >= 3
            )
            recalculateCategoryCounts()
        } catch (_: Exception) {}
    }

    fun emptyRecycleBin() {
        try {
            @Suppress("SENSELESS_COMPARISON")
            val recycledSnapshot = if (_recycledItems != null) _recycledItems.value else emptyList()
            val recycledIds = try {
                imageRecordDao.getRecycledExistingIds()
            } catch (_: Exception) {
                recycledSnapshot.map { it.id }.toSet()
            }
            val freedBytes = recycledSnapshot.sumOf { it.sizeBytes.coerceAtLeast(0L) }
            val deleteSet = (recycledIds + recycledSnapshot.map { it.id }).toSet()
            if (deleteSet.isNotEmpty()) {
                com.example.photo.engine.storage.TrashSyncReconciler.purgeGhostMetadataAndCaches(
                    context = context,
                    db = runCatching { db }.getOrNull(),
                    imageRecordDao = imageRecordDao,
                    idsToPurge = deleteSet
                )
            }
            imageRecordDao.emptyRecycleBin()
            if (recycledIds.isNotEmpty()) {
                val freedMb = String.format(Locale.getDefault(), "%.1f MB", freedBytes / (1024.0 * 1024.0))
                logActivityNotification(
                    title = "Recycle Bin cleaned • $freedMb freed",
                    message = "Emptied ${recycledIds.size} item${if (recycledIds.size == 1) "" else "s"}",
                    type = NotificationType.RECYCLE_CLEANUP,
                    targetRoute = "recycle_bin",
                    itemCount = recycledIds.size,
                    showPopup = true
                )
            }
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
        recordRecentCollection(collectionId)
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

    sealed class MediaRenameResult {
        data class Success(val newFilename: String) : MediaRenameResult()
        data class RequiresWritePermission(val intentSender: android.content.IntentSender) : MediaRenameResult()
        data class Failed(val message: String) : MediaRenameResult()
    }

    fun renameMediaItem(imageId: Long, requestedBaseName: String, commitAfterPermission: Boolean = false): MediaRenameResult {
        val item = _items.value.find { it.id == imageId }
            ?: _activeVideoItems.value.find { it.id == imageId }
            ?: return MediaRenameResult.Failed("Media item not found")
        val siblings = MediaRenameRepository.collectSiblingFilenames(
            targetFilePath = item.filePath,
            targetFilename = item.filename,
            items = _items.value + _activeVideoItems.value
        )
        val nowMs = System.currentTimeMillis()
        val (result, updatedFilePath) = MediaRenameRepository.renameMediaStoreEntry(
            context = context,
            uri = item.uri,
            currentFilename = item.filename,
            filePath = item.filePath,
            requestedBaseName = requestedBaseName,
            siblingFilenamesInFolder = siblings,
            commitAfterPermission = commitAfterPermission,
            onMediaUriScanned = { scannedUri ->
                _items.value = _items.value.map { cur ->
                    if (cur.id == imageId) cur.copy(uri = scannedUri) else cur
                }
            }
        )
        if (result is MediaRenameResult.Success) {
            val newFullName = result.newFilename
            // Optimistic immediate UI emission (<16ms), non-blocking Room/FTS sync in background
            _items.value = _items.value.map { cur ->
                if (cur.id == imageId) {
                    cur.copy(
                        filename = newFullName,
                        filePath = updatedFilePath ?: cur.filePath,
                        dateModified = nowMs
                    )
                } else cur
            }
            _activeVideoItems.value = _activeVideoItems.value.map { cur ->
                if (cur.id == imageId) {
                    cur.copy(
                        filename = newFullName,
                        filePath = updatedFilePath ?: cur.filePath,
                        dateModified = nowMs
                    )
                } else cur
            }
            notificationPrefsScope.launch {
                try {
                    imageRecordDao.updateFilenameAndPath(imageId, newFullName, updatedFilePath)
                    searchDao.syncImageToFts(imageId)
                } catch (_: Exception) {
                }
            }
        }
        return result
    }

    fun renameVideoItem(
        videoUri: Uri,
        currentFilename: String,
        filePath: String,
        requestedBaseName: String,
        commitAfterPermission: Boolean = false
    ): MediaRenameResult {
        val uriKey = videoUri.toString()
        val matchedItem = _activeVideoItems.value.find { it.uri.toString() == uriKey }
            ?: _items.value.find { it.uri.toString() == uriKey }
        val resolvedFilename = matchedItem?.filename ?: currentFilename
        val resolvedFilePath = matchedItem?.filePath?.ifBlank { filePath } ?: filePath
        val siblings = MediaRenameRepository.collectSiblingFilenames(
            targetFilePath = resolvedFilePath,
            targetFilename = resolvedFilename,
            items = _items.value + _activeVideoItems.value
        )
        val nowMs = System.currentTimeMillis()
        val (result, updatedFilePath) = MediaRenameRepository.renameMediaStoreEntry(
            context = context,
            uri = videoUri,
            currentFilename = resolvedFilename,
            filePath = resolvedFilePath,
            requestedBaseName = requestedBaseName,
            siblingFilenamesInFolder = siblings,
            commitAfterPermission = commitAfterPermission,
            onMediaUriScanned = { scannedUri ->
                val matchedId = matchedItem?.id
                _activeVideoItems.value = _activeVideoItems.value.map { cur ->
                    if (cur.uri.toString() == uriKey || (matchedId != null && cur.id == matchedId)) cur.copy(uri = scannedUri) else cur
                }
            }
        )
        if (result is MediaRenameResult.Success) {
            val newFullName = result.newFilename
            val matchedId = matchedItem?.id
            _items.value = _items.value.map { cur ->
                if (cur.uri.toString() == uriKey || (matchedId != null && cur.id == matchedId)) {
                    cur.copy(
                        filename = newFullName,
                        filePath = updatedFilePath ?: cur.filePath,
                        dateModified = nowMs
                    )
                } else cur
            }
            _activeVideoItems.value = _activeVideoItems.value.map { cur ->
                if (cur.uri.toString() == uriKey || (matchedId != null && cur.id == matchedId)) {
                    cur.copy(
                        filename = newFullName,
                        filePath = updatedFilePath ?: cur.filePath,
                        dateModified = nowMs
                    )
                } else cur
            }
            if (matchedId != null && matchedId > 0L) {
                notificationPrefsScope.launch {
                    try {
                        imageRecordDao.updateFilenameAndPath(matchedId, newFullName, updatedFilePath)
                        searchDao.syncImageToFts(matchedId)
                    } catch (_: Exception) {
                    }
                }
            }
        }
        return result
    }

    /**
     * Immediately updates `_items` & Room metadata in <50ms after saving/overwriting an edited image
     * without waiting for a full 2-3s library rescan (`103423.jpg`).
     */
    fun applyOptimisticEditorSave(savedUriString: String?, overwroteOriginal: Boolean): Long? {
        if (savedUriString.isNullOrBlank()) return null
        val matched = _items.value.find { it.uri.toString() == savedUriString }
        val nowMs = System.currentTimeMillis()
        if (overwroteOriginal && matched != null) {
            var newW = matched.width
            var newH = matched.height
            var newSize = matched.sizeBytes
            if (matched.filePath.isNotBlank()) {
                val f = java.io.File(matched.filePath)
                if (f.exists()) {
                    newSize = f.length().coerceAtLeast(1L)
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(f.absolutePath, opts)
                    if (opts.outWidth > 0 && opts.outHeight > 0) {
                        newW = opts.outWidth
                        newH = opts.outHeight
                    }
                }
            }
            _items.value = _items.value.map { cur ->
                if (cur.id == matched.id) {
                    cur.copy(
                        dateModified = nowMs,
                        width = newW,
                        height = newH,
                        sizeBytes = newSize
                    )
                } else cur
            }
            notificationPrefsScope.launch {
                runCatching {
                    imageRecordDao.updateMetadata(matched.id, nowMs, newSize, newW, newH)
                }
            }
            return matched.id
        }
        if (!overwroteOriginal) {
            return insertOptimisticSavedCopyFromUri(savedUriString)?.id
        }
        return matched?.id
    }

    /**
     * Queries a single newly inserted MediaStore URI in <5ms and prepends it to `_items`
     * + Room DB without triggering a multi-second full gallery rescan (`103434.jpg`).
     */
    fun insertOptimisticSavedCopyFromUri(savedUriString: String): ScreenshotItem? {
        if (savedUriString.isBlank()) return null
        val uri = runCatching { Uri.parse(savedUriString) }.getOrNull() ?: return null
        val existing = _items.value.find { it.uri == uri }
        if (existing != null) return existing
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATA,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.DATE_MODIFIED,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.BUCKET_ID,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Images.Media.MIME_TYPE
        )
        val built: ScreenshotItem = runCatching {
            context.contentResolver.query(uri, projection, null, null, null)?.use { c ->
                if (!c.moveToFirst()) return@use null
                val rowId = c.getLong(0).takeIf { it > 0L }
                    ?: runCatching { ContentUris.parseId(uri) }.getOrDefault(System.currentTimeMillis())
                val filename = c.getString(1)?.takeIf { it.isNotBlank() } ?: "Glimpse_${rowId}.jpg"
                val filePath = c.getString(2).orEmpty()
                val addedSec = c.getLong(3)
                val modSec = c.getLong(4)
                val width = c.getInt(5)
                val height = c.getInt(6)
                val sizeBytes = c.getLong(7)
                val bucketId = c.getString(8)
                val bucketName = c.getString(9)
                val mimeType = c.getString(10)
                val now = System.currentTimeMillis()
                ScreenshotItem(
                    id = rowId,
                    uri = uri,
                    filePath = filePath,
                    filename = filename,
                    dateAdded = if (addedSec > 0L) addedSec * 1000L else now,
                    dateModified = if (modSec > 0L) modSec * 1000L else now,
                    width = width,
                    height = height,
                    sizeBytes = sizeBytes,
                    isScreenshot = false,
                    bucketId = bucketId,
                    bucketName = bucketName,
                    originalDisplayName = filename,
                    originalMimeType = mimeType ?: "image/jpeg"
                )
            }
        }.getOrNull() ?: return null

        _items.value = listOf(built) + _items.value.filterNot { it.id == built.id }
        notificationPrefsScope.launch {
            runCatching {
                imageRecordDao.insertOrUpdate(
                    ImageEntity(
                        id = built.id,
                        uriString = built.uri.toString(),
                        filePath = built.filePath,
                        filename = built.filename,
                        mimeType = built.originalMimeType ?: "image/jpeg",
                        sizeBytes = built.sizeBytes,
                        width = built.width,
                        height = built.height,
                        dateAdded = built.dateAdded,
                        dateModified = built.dateModified,
                        isScreenshot = false,
                        originalDisplayName = built.filename,
                        originalMimeType = built.originalMimeType,
                        isVideo = false,
                        bucketId = built.bucketId,
                        bucketName = built.bucketName
                    )
                )
            }
        }
        return built
    }

    suspend fun moveOrCopyItemToSystemFolder(
        item: ScreenshotItem,
        relativeDestFolder: String,
        isMove: Boolean
    ): com.example.photo.engine.storage.SystemFolderTransferResult = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val res = com.example.photo.engine.storage.MediaStorageManager.copyOrMoveImageToSystemFolder(
            context = context,
            sourceUri = item.uri,
            sourcePath = item.filePath,
            filename = item.filename,
            relativeDestFolder = relativeDestFolder,
            isMove = isMove
        )
        if (res.success) {
            val nowMs = System.currentTimeMillis()
            val bucketLabel = relativeDestFolder.trim('/').substringAfterLast('/').ifBlank { "Internal Storage" }
            if (isMove) {
                val updatedPath = res.destPath ?: item.filePath
                val updatedName = res.destFilename ?: item.filename
                _items.value = _items.value.map { cur ->
                    if (cur.id == item.id) {
                        cur.copy(
                            filename = updatedName,
                            filePath = updatedPath,
                            bucketName = bucketLabel,
                            dateModified = nowMs
                        )
                    } else cur
                }
                notificationPrefsScope.launch {
                    runCatching {
                        imageRecordDao.updateFilenameAndPath(item.id, updatedName, updatedPath)
                        searchDao.syncImageToFts(item.id)
                    }
                }
            } else if (res.destUri != null && res.destUri.scheme == "content") {
                insertOptimisticSavedCopyFromUri(res.destUri.toString())
            } else if (res.destPath != null) {
                val f = java.io.File(res.destPath)
                if (f.exists()) {
                    val syntheticId = -(System.currentTimeMillis() and 0x7FFFFFFFL)
                    val copiedItem = item.copy(
                        id = syntheticId,
                        uri = android.net.Uri.fromFile(f),
                        filePath = f.absolutePath,
                        filename = f.name,
                        bucketName = bucketLabel,
                        dateAdded = nowMs,
                        dateModified = nowMs,
                        sizeBytes = f.length()
                    )
                    _items.value = listOf(copiedItem) + _items.value
                }
            }
        }
        res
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
        // Immediately drop from active non-hidden gallery items so viewer/grids update cleanly
        _items.value = _items.value.map { cur ->
            if (cur.id in ids) cur.copy(isHidden = true) else cur
        }
        try {
            vaultOpMutex.withLock {
                ensureMediaStoreVideosPresentInDb(ids)
                ThumbnailCacheManager.getInstance(context).onImagesHidden(ids)
                val result = hiddenVaultManager.hideImages(ids)
                reloadItemsAndRecycleBin()
                recalculateCategoryCounts()
                if (result.successCount > 0) {
                    logActivityNotification(
                        title = "${result.successCount} item${if (result.successCount == 1) "" else "s"} moved to Locked Vault",
                        message = "Stored in encrypted private vault",
                        type = NotificationType.VAULT_PRIVACY,
                        targetRoute = "hidden",
                        itemCount = result.successCount,
                        showPopup = false
                    )
                }
                result
            }
        } finally {
            _pendingHiddenIds.value = _pendingHiddenIds.value - ids
        }
    }

    suspend fun hideVideos(videos: List<VideoMediaItem>): VaultOperationResult = withContext(Dispatchers.IO) {
        if (videos.isEmpty()) return@withContext VaultOperationResult()
        for (v in videos) {
            if (imageRecordDao.getImageEntityById(v.id) == null) {
                imageRecordDao.insertOrUpdate(com.example.photo.engine.vault.VideoHideRepository.toHiddenVideoImageEntity(v))
            }
        }
        hideImages(videos.map { it.id }.toSet())
    }

    suspend fun hideVideoByDetails(
        uriString: String,
        title: String,
        filePath: String,
        durationMs: Long,
        sizeBytes: Long
    ): Pair<Long?, VaultOperationResult> = withContext(Dispatchers.IO) {
        val parsedUri = Uri.parse(uriString)
        val parsedId = runCatching { android.content.ContentUris.parseId(parsedUri) }
            .getOrNull()?.takeIf { it > 0L }
            ?: uriString.hashCode().toLong()
        if (imageRecordDao.getImageEntityById(parsedId) == null) {
            val folderName = filePath.takeIf { it.isNotBlank() }?.let { File(it).parentFile?.name } ?: "Videos"
            val item = VideoMediaItem(
                id = parsedId,
                uri = parsedUri,
                filePath = filePath,
                filename = title,
                durationMs = durationMs,
                sizeBytes = sizeBytes,
                width = 0,
                height = 0,
                dateAdded = System.currentTimeMillis(),
                bucketName = folderName,
                bucketId = folderName.lowercase()
            )
            imageRecordDao.insertOrUpdate(com.example.photo.engine.vault.VideoHideRepository.toHiddenVideoImageEntity(item))
        }
        parsedId to hideImages(setOf(parsedId))
    }

    private fun ensureMediaStoreVideosPresentInDb(ids: Set<Long>) {
        val missing = ids.filter { imageRecordDao.getImageEntityById(it) == null }
        if (missing.isEmpty()) return
        try {
            val placeholders = missing.joinToString(",") { "?" }
            val proj = arrayOf(
                android.provider.MediaStore.Video.Media._ID,
                android.provider.MediaStore.Video.Media.DISPLAY_NAME,
                android.provider.MediaStore.Video.Media.DATA,
                android.provider.MediaStore.Video.Media.MIME_TYPE,
                android.provider.MediaStore.Video.Media.DURATION,
                android.provider.MediaStore.Video.Media.SIZE,
                android.provider.MediaStore.Video.Media.WIDTH,
                android.provider.MediaStore.Video.Media.HEIGHT,
                android.provider.MediaStore.Video.Media.DATE_ADDED,
                android.provider.MediaStore.Video.Media.BUCKET_ID,
                android.provider.MediaStore.Video.Media.BUCKET_DISPLAY_NAME
            )
            context.contentResolver.query(
                android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                proj,
                "${android.provider.MediaStore.Video.Media._ID} IN ($placeholders)",
                missing.map { it.toString() }.toTypedArray(),
                null
            )?.use { c ->
                val idCol = c.getColumnIndexOrThrow(android.provider.MediaStore.Video.Media._ID)
                val nameCol = c.getColumnIndex(android.provider.MediaStore.Video.Media.DISPLAY_NAME)
                val dataCol = c.getColumnIndex(android.provider.MediaStore.Video.Media.DATA)
                val mimeCol = c.getColumnIndex(android.provider.MediaStore.Video.Media.MIME_TYPE)
                val durCol = c.getColumnIndex(android.provider.MediaStore.Video.Media.DURATION)
                val sizeCol = c.getColumnIndex(android.provider.MediaStore.Video.Media.SIZE)
                val wCol = c.getColumnIndex(android.provider.MediaStore.Video.Media.WIDTH)
                val hCol = c.getColumnIndex(android.provider.MediaStore.Video.Media.HEIGHT)
                val addedCol = c.getColumnIndex(android.provider.MediaStore.Video.Media.DATE_ADDED)
                val bIdCol = c.getColumnIndex(android.provider.MediaStore.Video.Media.BUCKET_ID)
                val bNameCol = c.getColumnIndex(android.provider.MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                while (c.moveToNext()) {
                    val vid = c.getLong(idCol)
                    val fp = if (dataCol != -1 && !c.isNull(dataCol)) c.getString(dataCol).orEmpty() else ""
                    val fname = if (nameCol != -1 && !c.isNull(nameCol)) c.getString(nameCol).orEmpty() else "video_$vid"
                    val mime = if (mimeCol != -1 && !c.isNull(mimeCol)) c.getString(mimeCol) ?: "video/mp4" else "video/mp4"
                    val vm = VideoMediaItem(
                        id = vid,
                        uri = android.content.ContentUris.withAppendedId(android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI, vid),
                        filePath = fp,
                        filename = fname,
                        durationMs = if (durCol != -1 && !c.isNull(durCol)) c.getLong(durCol) else 0L,
                        sizeBytes = if (sizeCol != -1 && !c.isNull(sizeCol)) c.getLong(sizeCol) else 0L,
                        width = if (wCol != -1 && !c.isNull(wCol)) c.getInt(wCol) else 0,
                        height = if (hCol != -1 && !c.isNull(hCol)) c.getInt(hCol) else 0,
                        dateAdded = if (addedCol != -1 && !c.isNull(addedCol)) c.getLong(addedCol) * 1000L else System.currentTimeMillis(),
                        bucketName = if (bNameCol != -1 && !c.isNull(bNameCol)) c.getString(bNameCol) else "Videos",
                        bucketId = if (bIdCol != -1 && !c.isNull(bIdCol)) c.getString(bIdCol) ?: "videos" else "videos"
                    )
                    imageRecordDao.insertOrUpdate(
                        com.example.photo.engine.vault.VideoHideRepository.toHiddenVideoImageEntity(vm, mime)
                    )
                }
            }
        } catch (_: Throwable) {}
    }

    suspend fun unhideImages(ids: Set<Long>): Boolean = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext true
        _pendingUnhiddenIds.value = _pendingUnhiddenIds.value + ids
        _pendingHiddenIds.value = _pendingHiddenIds.value - ids
        try {
            vaultOpMutex.withLock {
                ThumbnailCacheManager.getInstance(context).onImagesUnhidden(ids)
                val ok = hiddenVaultManager.unhideImages(ids)
                reloadItemsAndRecycleBin()
                recalculateCategoryCounts()
                checkAndClearEligibleNewBadges()
                ok
            }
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
    fun createCollection(
        name: String,
        description: String = "",
        emitNotification: Boolean = true
    ): CollectionItem {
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
        recordRecentCollection(newCollection.id)
        if (emitNotification && newCollection.name.isNotBlank() && !newCollection.name.equals("Google Photos", ignoreCase = true)) {
            logActivityNotification(
                title = "Album '${newCollection.name}' created",
                message = "Tap to open & organize photos inside",
                type = NotificationType.ALBUM_CREATED,
                targetRoute = "collection:${newCollection.id}",
                itemCount = 1,
                showPopup = false
            )
        }
        scheduleAutoExternalBackup()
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
        scheduleAutoExternalBackup()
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

    fun setCollectionPinned(id: String, isPinned: Boolean) {
        try {
            collectionDao.setCollectionPinned(id, isPinned)
        } catch (_: Exception) {}
        _collections.value = _collections.value.map {
            if (it.id == id) it.copy(isPinned = isPinned, updatedAt = System.currentTimeMillis()) else it
        }
    }

    fun setCollectionCover(id: String, coverScreenshotId: Long?) {
        try {
            collectionDao.setCollectionCover(id, coverScreenshotId)
        } catch (_: Exception) {}
        _collections.value = _collections.value.map {
            if (it.id == id) it.copy(coverScreenshotId = coverScreenshotId, updatedAt = System.currentTimeMillis()) else it
        }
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
        scheduleAutoExternalBackup()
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
        scheduleAutoExternalBackup()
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
        scheduleAutoExternalBackup()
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
            val baseMatches = smartSearchEngine.search(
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
            if (query.isBlank()) return baseMatches

            val basePersonMatchedIds = try {
                personDao.getImageIdsMatchingPersonName(query)
            } catch (_: Exception) {
                emptyMap()
            }
            val personMatchedIds = if (isSelfieMyFaceSearchQuery(query)) {
                val myFaceCluster = resolveMyFaceCluster(
                    clusters = faceClusterRepository.clusters.value,
                    myFaceClusterId = appPreferences.myFaceClusterId.value
                )
                if (myFaceCluster != null) {
                    val myIds = try {
                        personDao.getImageIdsForPerson(myFaceCluster.personId)
                    } catch (_: Exception) {
                        emptyList()
                    }
                    if (myIds.isNotEmpty()) {
                        val mergedMap = linkedMapOf<Long, List<String>>()
                        mergedMap.putAll(basePersonMatchedIds)
                        val label = myFaceCluster.name?.takeIf { it.isNotBlank() } ?: "Me"
                        for (id in myIds) {
                            val existingNames = mergedMap[id].orEmpty()
                            if (label !in existingNames) {
                                mergedMap[id] = existingNames + label
                            }
                        }
                        mergedMap
                    } else {
                        basePersonMatchedIds
                    }
                } else {
                    basePersonMatchedIds
                }
            } else {
                basePersonMatchedIds
            }
            val noteMatchedIds = try {
                mediaAnnotationDao.searchNoteMediaIds(query)
            } catch (_: Exception) {
                emptyMap()
            }
            val expandedVisualPrompts = com.example.photo.engine.ai.ConceptAnchorBank.expandVisualQueryPrompts(query)
            val expandedOcrSynonyms = com.example.photo.engine.ai.ConceptAnchorBank.expandOcrSynonyms(query)
            val queryTokens = query.trim().lowercase(Locale.ROOT).split(Regex("\\s+")).filter { it.isNotBlank() }

            val rawSemanticScores: Map<Long, Float> = try {
                val queryVec = kotlinx.coroutines.runBlocking(Dispatchers.Default) {
                    semanticVisionEngine.encodeText(query)
                }
                val protoVecs = if (expandedVisualPrompts.size > 1) {
                    kotlinx.coroutines.runBlocking(Dispatchers.Default) {
                        semanticVisionEngine.encodeQueryPrompts(expandedVisualPrompts)
                    }
                } else {
                    emptyList()
                }
                if (queryVec.isNotEmpty() || protoVecs.isNotEmpty()) {
                    val stored = semanticEmbeddingDao.getAllEmbeddings(SemanticVisionEngine.EMBEDDING_DIM)
                    if (stored.isNotEmpty()) {
                        stored.entries
                            .mapNotNull { (id, vec) ->
                                val sim = com.example.photo.engine.ai.ConceptAnchorBank.scoreConceptPrototypes(
                                    imageEmbedding = vec,
                                    prototypeEmbeddings = protoVecs,
                                    directTextEmbedding = queryVec
                                )
                                if (sim >= SemanticVisionEngine.DEFAULT_SEMANTIC_SEARCH_THRESHOLD) id to sim else null
                            }
                            .sortedByDescending { it.second }
                            .take(60)
                            .toMap()
                    } else {
                        emptyMap()
                    }
                } else {
                    emptyMap()
                }
            } catch (_: Throwable) {
                emptyMap()
            }

            // Apply 120-minute Temporal Event Window Propagation on visual scores
            val itemsById = _items.value.associateBy { it.id }
            val propagatedEventScores = if (rawSemanticScores.isNotEmpty()) {
                val eventItems = rawSemanticScores.mapNotNull { (id, score) ->
                    val item = itemsById[id] ?: return@mapNotNull null
                    com.example.photo.engine.ai.TemporalEventItem(
                        imageId = id,
                        timestampMs = item.dateAdded,
                        baseEventScore = score
                    )
                }
                com.example.photo.engine.ai.EventClusterBoostEngine.propagateTemporalEventBoost(eventItems)
            } else {
                emptyMap()
            }
            val semanticMatchedScores = rawSemanticScores.mapValues { (id, base) ->
                maxOf(base, propagatedEventScores[id] ?: base)
            }

            if (personMatchedIds.isEmpty() && noteMatchedIds.isEmpty() && semanticMatchedScores.isEmpty()) return baseMatches

            val merged = baseMatches.toMutableList()
            val seenIds = merged.map { it.image.id }.toHashSet()

            for ((imgId, noteSnippet) in noteMatchedIds) {
                val existingIdx = merged.indexOfFirst { it.image.id == imgId }
                if (existingIdx >= 0) {
                    val cur = merged[existingIdx]
                    merged[existingIdx] = cur.copy(
                        relevanceScore = cur.relevanceScore + 85f,
                        matchReasons = (listOf("Private Note: \"${noteSnippet.take(48)}\"") + cur.matchReasons).distinct()
                    )
                } else {
                    val img = itemsById[imgId] ?: try { imageRecordDao.getImageById(imgId) } catch (_: Exception) { null }
                    if (img != null && !img.isRecycled && !img.isHidden && !img.isArchived) {
                        if (categoryId == null || img.categoryId == categoryId || categoryId in img.additionalCategoryIds) {
                            seenIds.add(imgId)
                            merged.add(
                                0,
                                SearchMatch(
                                    image = img,
                                    relevanceScore = 92f,
                                    matchedField = "Private Note",
                                    matchReasons = listOf("Private Note: \"${noteSnippet.take(48)}\""),
                                    confidence = 1.0f
                                )
                            )
                        }
                    }
                }
            }

            for (i in merged.indices) {
                val existing = merged[i]
                val matchedNames = personMatchedIds[existing.image.id]
                val rawSemScore = rawSemanticScores[existing.image.id]
                val semScore = semanticMatchedScores[existing.image.id]
                val ocrLayoutScore = com.example.photo.engine.search.HybridSearchRanker.scoreOcrWithLayoutHierarchy(
                    queryTokens = queryTokens,
                    synonymTokens = expandedOcrSynonyms,
                    fullOcrText = existing.image.ocrText
                )
                val eventBoosted = semScore != null && rawSemScore != null && semScore > rawSemScore + 0.05f
                if (!matchedNames.isNullOrEmpty() || semScore != null || ocrLayoutScore > 0f) {
                    val hybrid = com.example.photo.engine.search.HybridSearchRanker.rankHybridMatch(
                        com.example.photo.engine.search.HybridRankInput(
                            imageId = existing.image.id,
                            visualConceptScore = semScore ?: 0f,
                            ocrLayoutScore = ocrLayoutScore,
                            faceOrEventScore = when {
                                !matchedNames.isNullOrEmpty() -> 1.0f
                                eventBoosted -> 0.85f
                                else -> 0f
                            },
                            matchedVisualIcon = (semScore ?: 0f) >= SemanticVisionEngine.MIN_CLASSIFICATION_SCORE,
                            matchedEventWindow = eventBoosted,
                            matchedOcrText = ocrLayoutScore > 0f,
                            matchedPersonNames = matchedNames.orEmpty()
                        )
                    )
                    merged[i] = existing.copy(
                        relevanceScore = existing.relevanceScore + (hybrid.finalScore * 120f),
                        matchReasons = (hybrid.matchReasons + existing.matchReasons).distinct()
                    )
                }
            }

            for ((imgId, names) in personMatchedIds) {
                if (imgId in seenIds) continue
                val img = itemsById[imgId] ?: try { imageRecordDao.getImageById(imgId) } catch (_: Exception) { null }
                if (img == null || img.isRecycled || img.isHidden || img.isArchived) continue
                if (categoryId != null && img.categoryId != categoryId && categoryId !in img.additionalCategoryIds) continue
                if (collectionId != null && collectionId !in img.collectionIds) continue
                if (tag != null && tag !in img.tags) continue
                if (isScreenshotOnly != null && img.isScreenshot != isScreenshotOnly) continue
                if (onlyFavorites && !img.isFavorite) continue
                val reason = "Person: ${names.distinct().joinToString(", ")}"
                seenIds.add(imgId)
                merged.add(
                    0,
                    SearchMatch(
                        image = img,
                        relevanceScore = 95f,
                        matchedField = "People",
                        matchReasons = listOf(reason),
                        confidence = 1.0f
                    )
                )
            }

            for ((imgId, semScore) in semanticMatchedScores) {
                if (imgId in seenIds) continue
                val img = itemsById[imgId] ?: try { imageRecordDao.getImageById(imgId) } catch (_: Exception) { null }
                if (img == null || img.isRecycled || img.isHidden || img.isArchived) continue
                if (categoryId != null && img.categoryId != categoryId && categoryId !in img.additionalCategoryIds) continue
                if (collectionId != null && collectionId !in img.collectionIds) continue
                if (tag != null && tag !in img.tags) continue
                if (isScreenshotOnly != null && img.isScreenshot != isScreenshotOnly) continue
                if (onlyFavorites && !img.isFavorite) continue
                if (startDate != null && img.dateAdded < startDate) continue
                if (endDate != null && img.dateAdded > endDate) continue
                val pct = (semScore * 100f).toInt().coerceIn(24, 99)
                seenIds.add(imgId)
                merged.add(
                    SearchMatch(
                        image = img,
                        relevanceScore = 50f + (semScore * 90f),
                        matchedField = "Visual Scene",
                        matchReasons = listOf("Visual Scene (MobileCLIP • $pct%)"),
                        confidence = semScore.coerceIn(0f, 1f)
                    )
                )
            }
            if (sortOrder == SortOrder.RELEVANCE) {
                merged.sortByDescending { it.relevanceScore }
            }
            merged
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

    // Backup & Restore Actions (Internal + Uninstall-Surviving Documents/Glimpse_Backup/)
    fun scheduleAutoExternalBackup(delayMs: Long = 5_000L) {
        runCatching {
            autoExternalBackupJob?.cancel()
            autoExternalBackupJob = externalBackupScope.launch {
                delay(delayMs)
                runCatching {
                    createExternalBackupSnapshot(
                        emitNotification = false,
                        writeTimestampedInternalCopy = false
                    )
                }
            }
        }
    }

    suspend fun inspectExternalBackupSummary(): ExternalBackupSummary = withContext(Dispatchers.IO) {
        val summary = GlimpseBackupManager.inspectExternalBackupStatus(
            context = context,
            appPreferences = appPreferences
        )
        _externalBackupSummary.value = summary
        summary
    }

    suspend fun createExternalBackupSnapshot(
        emitNotification: Boolean = true,
        writeTimestampedInternalCopy: Boolean = false
    ): ExternalBackupWriteResult = withContext(Dispatchers.IO) {
        externalBackupWriteMutex.withLock {
            val timestamp = System.currentTimeMillis()
            val itemsSnapshot = _items.value
            val itemById = itemsSnapshot.associateBy { it.id }

            val peopleRecords = runCatching {
                personDao.getAllPeopleForMatching()
                    .filter { p ->
                        !p.name.isNullOrBlank() ||
                            p.isHidden ||
                            p.customSortOrder != Int.MAX_VALUE ||
                            !p.customFeatureMediaUri.isNullOrBlank() ||
                            p.hideFromMemories ||
                            p.memoryPreference != MemoryPreference.DEFAULT ||
                            p.isGenderManualOverride
                    }
                    .map { p ->
                        val imageIds = personDao.getImageIdsForPerson(p.personId)
                        if (imageIds.any { it !in itemById && !devicePhotoCache.containsKey(it) }) {
                            refreshDevicePhotoCacheFromMediaStore()
                        }
                        val keys = imageIds.mapNotNull { id ->
                            val item = itemById[id] ?: devicePhotoCache[id]
                            if (item != null) {
                                GlimpseBackupManager.buildPortableKey(item)
                            } else {
                                PortableMediaKey(imageId = id, filename = "")
                            }
                        }
                        BackedUpPersonRecord(
                            name = p.name,
                            gender = p.gender,
                            isGenderManualOverride = p.isGenderManualOverride,
                            customSortOrder = p.customSortOrder,
                            isHidden = p.isHidden,
                            hideFromMemories = p.hideFromMemories,
                            memoryPreference = p.memoryPreference,
                            customFeatureMediaUri = p.customFeatureMediaUri,
                            createdAt = p.createdAt,
                            embedding = p.embedding,
                            mediaKeys = keys
                        )
                    }
            }.getOrDefault(emptyList())

            val categoriesList = (_categories.value + _hiddenCategories.value)
                .distinctBy { it.id }
                .map { cat ->
                    val userCreated = cat.isUserCreated ||
                        cat.id.startsWith("cat_user_") ||
                        runCatching { categoryDao.isCategoryUserCreatedInDb(cat.id) }.getOrDefault(false)
                    BackedUpCategoryRecord(
                        id = cat.id,
                        name = cat.name,
                        iconName = cat.iconName,
                        colorHex = cat.colorHex,
                        isHidden = cat.isHidden,
                        isNew = cat.isNew,
                        isUserCreated = userCreated,
                        createdAt = cat.createdAt
                    )
                }

            val collectionsList = (_collections.value + _hiddenCollections.value)
                .distinctBy { it.id }
                .filter { !it.isAuto }
                .map { col ->
                    val imageIds = runCatching { collectionDao.getImagesForCollection(col.id) }.getOrDefault(emptyList())
                    val keys = imageIds.mapNotNull { id ->
                        (itemById[id] ?: devicePhotoCache[id])?.let { GlimpseBackupManager.buildPortableKey(it) }
                    }
                    BackedUpCollectionRecord(
                        id = col.id,
                        name = col.name,
                        description = col.description,
                        isHidden = col.isHidden,
                        isPinned = col.isPinned,
                        isNew = col.isNew,
                        createdAt = col.createdAt,
                        updatedAt = col.updatedAt,
                        mediaKeys = keys
                    )
                }

            val itemMetaList = itemsSnapshot.mapNotNull { item ->
                if (!item.isFavorite && item.tags.isEmpty() && item.categoryId == null) {
                    null
                } else {
                    BackedUpItemMetadataRecord(
                        mediaKey = GlimpseBackupManager.buildPortableKey(item),
                        isFavorite = item.isFavorite,
                        categoryId = item.categoryId,
                        tags = item.tags
                    )
                }
            }

            val prefsSnapshot = BackedUpPreferencesRecord(
                themeMode = appPreferences.themeMode.value.name,
                gridColumns = appPreferences.gridColumns.value,
                autoDetectScreenshots = appPreferences.autoDetectScreenshots.value,
                includeNonScreenshots = appPreferences.includeNonScreenshots.value,
                autoIndexNotifications = appPreferences.autoIndexNotifications.value,
                notifyOnNewCategories = appPreferences.notifyOnNewCategories.value,
                notifyOnNewScreenshots = appPreferences.notifyOnNewScreenshots.value,
                searchHistoryEnabled = appPreferences.searchHistoryEnabled.value,
                ocrSearchEnabled = appPreferences.ocrSearchEnabled.value,
                topicSearchEnabled = appPreferences.topicSearchEnabled.value,
                analysisDepth = appPreferences.analysisDepth.value,
                multiCategoryEnabled = appPreferences.multiCategoryEnabled.value,
                learnFromCorrections = appPreferences.learnFromCorrections.value,
                allowSimilarityLearning = appPreferences.allowSimilarityLearning.value,
                reviewUncertainClassifications = appPreferences.reviewUncertainClassifications.value,
                batterySaverMode = appPreferences.batterySaverMode.value,
                analyzeWhileChargingOnly = appPreferences.analyzeWhileChargingOnly.value,
                pauseOnLowBattery = appPreferences.pauseOnLowBattery.value,
                hideAppInRecents = appPreferences.hideAppInRecents.value,
                shakeToArrangePeople = runCatching { userPreferencesRepository.shakeToArrangePeopleFlow.first() }.getOrNull(),
                peopleAvatarScaleFraction = runCatching { userPreferencesRepository.getPeopleAvatarScaleFraction() }.getOrNull(),
                videoAutoplayEnabled = runCatching { userPreferencesRepository.videoAutoplayEnabledFlow.first() }.getOrNull(),
                pinnedCollectionItemsJson = runCatching { userPreferencesRepository.getPinnedItemsRawJson() }.getOrNull()
            )

            val snapshot = BackupSnapshot(
                schemaVersion = BackupSnapshot.CURRENT_SCHEMA_VERSION,
                timestampMs = timestamp,
                appVersion = com.example.photo.BuildConfig.VERSION_NAME,
                people = peopleRecords,
                categories = categoriesList,
                collections = collectionsList,
                itemMetadata = itemMetaList,
                preferences = prefsSnapshot
            )

            val jsonText = GlimpseBackupManager.serializeSnapshotJson(snapshot)
            val writeResult = GlimpseBackupManager.writeExternalBackupJson(
                context = context,
                jsonText = jsonText,
                timestampMs = timestamp,
                writeTimestampedInternalCopy = writeTimestampedInternalCopy
            )

            if (writeResult.success) {
                appPreferences.setLastExternalBackupInfo(timestamp, writeResult.sizeBytes)
                if (!writeResult.uriString.isNullOrBlank()) {
                    appPreferences.setExternalBackupDocumentUri(writeResult.uriString)
                }
                _externalBackupSummary.value = ExternalBackupSummary(
                    exists = true,
                    displayPath = writeResult.displayPath,
                    sizeBytes = writeResult.sizeBytes,
                    timestampMs = timestamp,
                    formattedDate = writeResult.formattedDate,
                    sourceUriString = writeResult.uriString,
                    namedPeopleCount = peopleRecords.count { !it.name.isNullOrBlank() },
                    customCollectionsCount = collectionsList.size,
                    categoriesCount = categoriesList.count { it.isUserCreated },
                    itemMetadataCount = itemMetaList.size
                )
            }

            if (emitNotification && writeResult.success) {
                val sizeLabel = GlimpseBackupManager.formatByteSize(writeResult.sizeBytes)
                logActivityNotification(
                    title = "Glimpse backup saved",
                    message = "${writeResult.displayPath} • $sizeLabel",
                    type = NotificationType.VAULT_PRIVACY,
                    targetRoute = "backup",
                    itemCount = 1,
                    showPopup = false
                )
            }
            writeResult
        }
    }

    suspend fun createBackup(): BackupMetadata = withContext(Dispatchers.IO) {
        val result = createExternalBackupSnapshot(
            emitNotification = true,
            writeTimestampedInternalCopy = true
        )
        val fallbackFile = result.internalMirrorFile
            ?: File(File(context.filesDir, "backups").apply { if (!exists()) mkdirs() }, GlimpseBackupManager.EXTERNAL_BACKUP_FILENAME)
        BackupMetadata(
            file = fallbackFile,
            sizeBytes = result.sizeBytes,
            timestamp = result.timestampMs,
            formattedDate = result.formattedDate
        )
    }

    suspend fun restoreBackupFromSource(overrideUriString: String? = null): Boolean = withContext(Dispatchers.IO) {
        val loaded = GlimpseBackupManager.readBackupJsonText(
            context = context,
            overrideUriString = overrideUriString,
            appPreferences = appPreferences
        ) ?: return@withContext false

        val (jsonStr, resolvedUri, _) = loaded
        val snapshot = GlimpseBackupManager.parseSnapshotJson(jsonStr) ?: return@withContext false
        if (!resolvedUri.isNullOrBlank() && resolvedUri.startsWith("content://")) {
            appPreferences.setExternalBackupDocumentUri(resolvedUri)
        }

        // 1. Restore Preferences
        snapshot.preferences?.let { prefs ->
            GlimpseBackupManager.applyPreferencesSnapshot(appPreferences, prefs)
            runCatching {
                userPreferencesRepository.restorePortableSettings(
                    shakeToArrangePeople = prefs.shakeToArrangePeople,
                    peopleAvatarScaleFraction = prefs.peopleAvatarScaleFraction,
                    videoAutoplayEnabled = prefs.videoAutoplayEnabled,
                    pinnedCollectionItemsJson = prefs.pinnedCollectionItemsJson
                )
            }
        }

        // Build lookup index combining screenshot items & all device photos for portable media key resolution
        if (devicePhotoCache.isEmpty()) {
            refreshDevicePhotoCacheFromMediaStore()
        }
        val combinedMedia = (_items.value + devicePhotoCache.values).distinctBy { it.id }
        val mediaLookup = GlimpseBackupManager.MediaLookupIndex(combinedMedia)

        // 2. Restore Categories
        if (snapshot.categories.isNotEmpty()) {
            val restoredCats = mutableListOf<CategoryItem>()
            for (c in snapshot.categories) {
                val cat = CategoryItem(
                    id = c.id,
                    name = c.name,
                    iconName = c.iconName,
                    colorHex = c.colorHex,
                    isHidden = c.isHidden,
                    createdAt = if (c.createdAt > 0L) c.createdAt else System.currentTimeMillis(),
                    isNew = c.isNew,
                    isUserCreated = c.isUserCreated
                )
                restoredCats += cat
                runCatching {
                    categoryDao.insertOrUpdate(cat, isUserCreated = c.isUserCreated)
                }
            }
            val merged = (restoredCats + _categories.value).distinctBy { it.id }
            _categories.value = merged.filterNot { it.isHidden }
            _hiddenCategories.value = merged.filter { it.isHidden }
        }

        // 3. Restore Custom Collections & Item Memberships
        if (snapshot.collections.isNotEmpty()) {
            val restoredCols = mutableListOf<CollectionItem>()
            for (c in snapshot.collections) {
                val col = CollectionItem(
                    id = c.id,
                    name = c.name,
                    description = c.description,
                    isAuto = false,
                    isHidden = c.isHidden,
                    isPinned = c.isPinned,
                    createdAt = if (c.createdAt > 0L) c.createdAt else System.currentTimeMillis(),
                    updatedAt = if (c.updatedAt > 0L) c.updatedAt else System.currentTimeMillis(),
                    isNew = c.isNew
                )
                restoredCols += col
                runCatching {
                    collectionDao.insertOrUpdate(col)
                    for (key in c.mediaKeys) {
                        val resolved = mediaLookup.resolve(key)
                        if (resolved != null) {
                            collectionDao.addImageToCollection(col.id, resolved.id)
                        }
                    }
                }
            }
            val mergedVisible = (_collections.value.filter { it.isAuto } + restoredCols.filterNot { it.isHidden } + _collections.value.filter { !it.isAuto })
                .distinctBy { it.id }
            _collections.value = mergedVisible
            _hiddenCollections.value = (restoredCols.filter { it.isHidden } + _hiddenCollections.value).distinctBy { it.id }
        }

        // 4. Restore Item Metadata (Favorites, Categories, Tags)
        if (snapshot.itemMetadata.isNotEmpty()) {
            val resolvedUpdates = HashMap<Long, BackedUpItemMetadataRecord>()
            for (meta in snapshot.itemMetadata) {
                val resolvedItem = mediaLookup.resolve(meta.mediaKey) ?: continue
                resolvedUpdates[resolvedItem.id] = meta
                runCatching {
                    imageRecordDao.setFavorite(resolvedItem.id, meta.isFavorite)
                    if (!meta.categoryId.isNullOrBlank()) {
                        categoryDao.assignCategory(resolvedItem.id, meta.categoryId)
                    }
                    if (meta.tags.isNotEmpty()) {
                        analysisDao.updateTags(resolvedItem.id, meta.tags)
                    }
                }
            }
            if (resolvedUpdates.isNotEmpty()) {
                _items.value = _items.value.map { item ->
                    val meta = resolvedUpdates[item.id]
                    if (meta != null) {
                        val mergedTags = (item.tags + meta.tags).distinctBy { it.lowercase(Locale.ROOT) }
                        item.copy(
                            isFavorite = meta.isFavorite || item.isFavorite,
                            categoryId = meta.categoryId ?: item.categoryId,
                            tags = mergedTags
                        )
                    } else item
                }
                updateAllExistingTags()
            }
        }

        // 5. Restore & Stage People Names, Custom Sort Orders, Hidden/Memory Prefs & CreatedAt
        if (snapshot.people.isNotEmpty()) {
            val preservedSnapshots = snapshot.people.map { p ->
                val resolvedIds = p.mediaKeys.mapNotNull { key ->
                    mediaLookup.resolve(key)?.id ?: key.imageId.takeIf { it > 0L }
                }.toSet()
                PreservedPersonMetadata(
                    name = p.name,
                    customSortOrder = p.customSortOrder,
                    isHidden = p.isHidden,
                    customFeatureMediaUri = p.customFeatureMediaUri,
                    hideFromMemories = p.hideFromMemories,
                    memoryPreference = p.memoryPreference,
                    gender = p.gender,
                    isGenderManualOverride = p.isGenderManualOverride,
                    createdAt = p.createdAt,
                    embedding = p.embedding,
                    linkedImageIds = resolvedIds
                )
            }
            runCatching {
                personDao.restoreAndStageExternalBackupPeople(preservedSnapshots)
                reloadPeopleClusters()
            }
        }

        appPreferences.setReinstallBackupPromptDismissed(true)
        recalculateCategoryCounts()
        recalculateCollectionCounts()
        checkAndClearEligibleNewBadges()
        inspectExternalBackupSummary()
        true
    }

    suspend fun restoreLatestBackup(): Boolean = restoreBackupFromSource(overrideUriString = null)

    /**
     * Refreshes all in-memory UI StateFlows straight from restored SQLite tables & DataStore
     * without kicking off a fresh full gallery AI/OCR scan (Zero-Reprocess Restore).
     */
    suspend fun reloadAfterPortableBackupRestore() = withContext(Dispatchers.IO) {
        runCatching {
            _categories.value = categoryDao.getAllCategories()
            _hiddenCategories.value = categoryDao.getHiddenCategories()
            _collections.value = collectionDao.getAllCollections()
            _hiddenCollections.value = collectionDao.getHiddenCollections()
        }
        reloadItemsAndRecycleBin()
        reloadPeopleClusters()
        runCatching { reloadCuratedMoments() }
        updateAllExistingTags()
        recalculateCategoryCounts()
        recalculateCollectionCounts()
        appPreferences.setReinstallBackupPromptDismissed(true)
        inspectExternalBackupSummary()
    }

    fun getLatestBackupMetadata(): BackupMetadata? {
        val backupDir = File(context.filesDir, "backups")
        val latest = if (backupDir.exists()) {
            backupDir.listFiles { _, name -> name.endsWith(".json") }
                ?.maxByOrNull { it.lastModified() }
        } else null

        if (latest != null) {
            val ts = latest.lastModified()
            return BackupMetadata(
                file = latest,
                sizeBytes = latest.length(),
                timestamp = ts,
                formattedDate = GlimpseBackupManager.formatBackupTimestamp(ts)
            )
        }

        val summary = GlimpseBackupManager.inspectExternalBackupStatus(context, appPreferences)
        if (!summary.exists) return null
        return BackupMetadata(
            file = File(File(context.filesDir, "backups"), GlimpseBackupManager.EXTERNAL_BACKUP_FILENAME),
            sizeBytes = summary.sizeBytes,
            timestamp = summary.timestampMs,
            formattedDate = summary.formattedDate
        )
    }

    fun generateDiagnosticReport(): String {
        val itemsCount = _items.value.size
        val screenshotsCount = _items.value.count { it.isScreenshot }
        val categoriesCount = _categories.value.size
        val collectionsCount = _collections.value.size
        val recycledCount = _items.value.count { it.isRecycled }

        return buildString {
            appendLine("=== GLIMPSE DIAGNOSTIC REPORT ===")
            appendLine("Generated At: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())}")
            appendLine("App Version: ${com.example.photo.BuildConfig.VERSION_NAME} (Build ${com.example.photo.BuildConfig.VERSION_CODE})")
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
