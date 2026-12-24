package com.example.photo.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.example.photo.navigation.ScreenBackStackCodec
import com.example.photo.data.AppPreferences
import com.example.photo.data.BackupMetadata
import com.example.photo.data.BadgeMode
import com.example.photo.data.DeviceFolderBucket
import com.example.photo.data.DocumentGroup
import com.example.photo.data.ExternalBackupSummary
import com.example.photo.data.ExternalBackupWriteResult
import com.example.photo.data.FaceClusterRepository
import com.example.photo.data.FaceReviewSuggestionUi
import com.example.photo.data.GlimpseBackupManager
import com.example.photo.data.MediaBucketRepository
import com.example.photo.data.MediaRepository
import com.example.photo.data.MomentHighlight
import com.example.photo.data.NotificationPreferences
import com.example.photo.data.NotificationToggleKey
import com.example.photo.data.PersonCluster
import com.example.photo.data.PinnedItem
import com.example.photo.data.PlaceCluster
import com.example.photo.data.ScanStageRates
import com.example.photo.data.SidebarEdgeSide
import com.example.photo.data.SmartActivityBanner
import com.example.photo.data.SmartSidebarConfig
import com.example.photo.data.StorageMetrics
import com.example.photo.data.UserPreferencesRepository
import com.example.photo.data.VaultLockTarget
import com.example.photo.data.VaultSecurityManager
import com.example.photo.data.VideoFolderBucket
import com.example.photo.data.VideoMediaItem
import com.example.photo.engine.cloud.B2ConnectionTestResult
import com.example.photo.engine.cloud.B2UploadQualityMode
import com.example.photo.engine.cloud.B2UploadWorker
import com.example.photo.engine.cloud.B2VaultAccount
import com.example.photo.engine.cloud.B2VaultHealthSummary
import com.example.photo.engine.cloud.B2VaultManager
import com.example.photo.engine.cloud.CloudAccountOption
import com.example.photo.engine.cloud.DetectedTakeoutZip
import com.example.photo.engine.cloud.GooglePhotosBridge
import com.example.photo.engine.cloud.OAuthLaunchStep
import com.example.photo.engine.cloud.PickerSessionCreationResult
import com.example.photo.engine.cloud.TakeoutArchiveImportSummary
import com.example.photo.engine.cloud.TakeoutArchiveImporter
import com.example.photo.engine.cloud.TakeoutClassificationWorker
import com.example.photo.engine.cloud.TakeoutImportWorker
import com.example.photo.engine.db.dao.CloudProvider
import com.example.photo.engine.creative.ImportMediaSummary
import com.example.photo.engine.creative.MediaCreationEngine
import com.example.photo.engine.db.dao.CloudAlbumSummary
import com.example.photo.engine.db.dao.CloudMediaEntity
import com.example.photo.engine.db.dao.CloudPersonCluster
import com.example.photo.engine.db.dao.ConnectedGoogleAccountEntity
import com.example.photo.engine.db.dao.DetectedCloudPersonInMedia
import com.example.photo.engine.db.dao.DetectedPersonInImage
import com.example.photo.engine.db.dao.NotificationCategory
import com.example.photo.engine.db.dao.NotificationEntity
import com.example.photo.engine.db.dao.NotificationType
import com.example.photo.engine.db.dao.SmartFolderEntity
import com.example.photo.engine.db.dao.SmartFolderFilterOption
import com.example.photo.engine.db.dao.SmartFolderLayoutMode
import com.example.photo.engine.db.dao.SmartFolderSortOption
import com.example.photo.engine.discovery.CuratedMoment
import com.example.photo.engine.ingestion.BatchDateEditMode
import com.example.photo.engine.ingestion.BatchMetadataEngine
import com.example.photo.engine.ingestion.InstantMediaSyncEngine
import com.example.photo.engine.intelligence.DocumentClassifier
import com.example.photo.engine.intelligence.VisualConceptValidator
import com.example.photo.engine.player.UniversalPlayerFactory
import com.example.photo.engine.learning.AccuracyMetrics
import com.example.photo.engine.performance.AutoIndexWorker
import com.example.photo.engine.search.DuplicateGroup
import com.example.photo.engine.search.QueryRefinement
import com.example.photo.engine.search.SearchMatch
import com.example.photo.engine.search.SimilarImageResult
import com.example.photo.engine.search.SimilarityType
import com.example.photo.engine.update.GitHubReleaseInfo
import com.example.photo.engine.update.GitHubUpdateManager
import com.example.photo.engine.update.UpdateCheckWorker
import com.example.photo.engine.update.UpdateConfig
import com.example.photo.engine.update.UpdatePopupDataStore
import com.example.photo.engine.update.UpdateSessionTracker
import com.example.photo.engine.update.UpdateUiState
import java.io.File
import com.example.photo.model.CategoryItem
import com.example.photo.model.CollectionItem
import com.example.photo.model.DatePreset
import com.example.photo.model.FilterCriteria
import com.example.photo.model.ImageTypeFilter
import com.example.photo.model.ScanProgressInfo
import com.example.photo.model.ScreenshotItem
import com.example.photo.model.SortOrder
import com.example.photo.model.ThemeMode
import com.example.photo.navigation.MainTab
import com.example.photo.navigation.Screen
import android.content.ContentUris
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.result.IntentSenderRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.FlowPreview

data class SearchUiState(
    val isSearching: Boolean = false,
    val searchProgress: Int = 0,
    val searchMatches: List<SearchMatch> = emptyList(),
    val searchResults: List<ScreenshotItem> = emptyList()
)

data class HomeUiState(
    val items: List<ScreenshotItem> = emptyList(),
    val categories: List<CategoryItem> = emptyList(),
    val isReady: Boolean = false,
    val hasCompletedInitialScan: Boolean = false,
    val totalIndexedCount: Int = 0
)

/**
 * Main application ViewModel orchestrating UI state, navigation, repository operations, and user preferences.
 */
class MainViewModel(
    application: Application,
    private val savedStateHandle: SavedStateHandle
) : AndroidViewModel(application) {

    constructor(application: Application) : this(application, SavedStateHandle())

    companion object {
        internal const val KEY_BACKSTACK_ROUTES = "glimpse_backstack_v1"
        private const val COLLECTIONS_HUB_COOLDOWN_MS = 60_000L
    }

    val repository = MediaRepository.getInstance(application)
    val preferences = AppPreferences(application)
    val scanCoordinator = com.example.photo.engine.service.ScanCoordinator.getInstance(application)
    val vaultSecurityManager = VaultSecurityManager.getInstance(application)
    val mediaBucketRepository = MediaBucketRepository(application)

    // Vault Security Preferences & Multi-Mode Lock State (2-of-2 Split-Key Co-Custody retired)
    val vaultPrimaryAuthMode: StateFlow<com.example.photo.engine.security.VaultAuthMode> = vaultSecurityManager.primaryAuthMode
    val vaultPinLengthPreference: StateFlow<Int> = vaultSecurityManager.pinLengthPreference
    val vaultFingerprintEnabled: StateFlow<Boolean> = vaultSecurityManager.fingerprintUnlockEnabled
    val vaultFaceScanEnabled: StateFlow<Boolean> = vaultSecurityManager.faceScanUnlockEnabled
    val vaultUseSamePassword: StateFlow<Boolean> = vaultSecurityManager.useSamePassword
    val vaultHasUnifiedPassword: StateFlow<Boolean> = vaultSecurityManager.hasUnifiedPassword
    val vaultHasFoldersPassword: StateFlow<Boolean> = vaultSecurityManager.hasFoldersPassword
    val vaultHasPhotosPassword: StateFlow<Boolean> = vaultSecurityManager.hasPhotosPassword
    val vaultHasDecoyPassword: StateFlow<Boolean> = vaultSecurityManager.hasDecoyPassword
    val isDecoyVaultMode: StateFlow<Boolean> = vaultSecurityManager.isDecoyModeActive
    val vaultStatusSummary: StateFlow<String> = vaultSecurityManager.statusSummary

    init {
        com.example.photo.engine.vault.CoCustodyVaultManager.clearLegacySplitKeyState(application)
    }

    fun isVaultTargetLocked(target: VaultLockTarget): Boolean =
        vaultSecurityManager.isTargetLocked(target)

    fun unlockVaultTarget(target: VaultLockTarget, attempt: String): Boolean = vaultSecurityManager.unlockTarget(target, attempt)
    fun unlockVaultTargetWithSystemAuth(target: VaultLockTarget) = vaultSecurityManager.unlockTargetWithVerifiedSystemAuth(target)
    fun lockVault() {
        vaultSecurityManager.lockAll()
    }
    fun lockVaultTarget(target: VaultLockTarget) = vaultSecurityManager.lockTarget(target)
    fun setVaultUseSamePassword(enabled: Boolean) = vaultSecurityManager.setUseSamePassword(enabled)
    fun enableVaultScreenLock() = vaultSecurityManager.enableScreenLockMode()
    fun setVaultCredential(secret: String, mode: com.example.photo.engine.security.VaultAuthMode) =
        vaultSecurityManager.setUnifiedPassword(secret, mode)
    fun setVaultFingerprintEnabled(enabled: Boolean) = vaultSecurityManager.setFingerprintUnlockEnabled(enabled)
    fun setVaultFaceScanEnabled(enabled: Boolean) = vaultSecurityManager.setFaceScanUnlockEnabled(enabled)
    fun disableAllVaultLocks() = vaultSecurityManager.disableAllVaultLocks()
    fun setVaultUnifiedPassword(password: String) = vaultSecurityManager.setUnifiedPassword(password)
    fun setVaultFoldersPassword(password: String) = vaultSecurityManager.setFoldersPassword(password)
    fun setVaultPhotosPassword(password: String) = vaultSecurityManager.setPhotosPassword(password)
    fun setVaultDecoyPassword(password: String): Boolean = vaultSecurityManager.setDecoyPassword(password)
    fun matchesAnyPrimaryVaultPassword(candidate: String): Boolean = vaultSecurityManager.matchesAnyPrimaryPassword(candidate)
    fun removeVaultUnifiedPassword(current: String): Boolean = vaultSecurityManager.removeUnifiedPassword(current)
    fun removeVaultFoldersPassword(current: String): Boolean = vaultSecurityManager.removeFoldersPassword(current)
    fun removeVaultPhotosPassword(current: String): Boolean = vaultSecurityManager.removePhotosPassword(current)
    fun removeVaultDecoyPassword(current: String): Boolean = vaultSecurityManager.removeDecoyPassword(current)

    // Navigation BackStack (restored across process death / app switches via SavedStateHandle)
    private val _backStack = MutableStateFlow<List<Screen>>(
        ScreenBackStackCodec.decode(savedStateHandle.get<ArrayList<String>>(KEY_BACKSTACK_ROUTES))
    )
    val backStack: StateFlow<List<Screen>> = _backStack.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.Main.immediate) {
            _backStack.collect { stack ->
                savedStateHandle[KEY_BACKSTACK_ROUTES] = ScreenBackStackCodec.encode(stack)
            }
        }
    }

    private val _preselectedCreativeItems = MutableStateFlow<List<ScreenshotItem>>(emptyList())
    val preselectedCreativeItems: StateFlow<List<ScreenshotItem>> = _preselectedCreativeItems.asStateFlow()

    fun launchCreativeStudioWithItems(targetScreen: Screen, items: List<ScreenshotItem>) {
        _preselectedCreativeItems.value = items
        clearSelection()
        navigateTo(targetScreen)
    }

    fun consumePreselectedCreativeItems(): List<ScreenshotItem> {
        val current = _preselectedCreativeItems.value
        _preselectedCreativeItems.value = emptyList()
        return current
    }

    fun addItemsToMoment(momentId: Long, ids: Set<Long>) {
        if (ids.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            repository.addItemsToMoment(momentId, ids)
        }
    }

    val recentCollectionIds: StateFlow<List<String>> = repository.recentCollectionIds

    // Scoped ordered image IDs per Viewer session so horizontal swiping matches the exact source list
    private val viewerContexts = mutableMapOf<String, List<Long>>()
    private val viewerContextItems = mutableMapOf<String, List<ScreenshotItem>>()

    fun openViewer(screenshotId: Long, contextItems: List<ScreenshotItem>) {
        val target = contextItems.find { it.id == screenshotId }
            ?: repository.items.value.find { it.id == screenshotId }
        if (target != null && UniversalPlayerFactory.isSupportedVideoFilename(target.filename, target.originalMimeType)) {
            navigateTo(
                Screen.VideoPlayer(
                    uriString = target.uri.toString(),
                    title = target.filename,
                    filePath = target.filePath,
                    sizeBytes = target.sizeBytes
                )
            )
            return
        }
        val key = "viewer_ctx_${System.nanoTime()}"
        viewerContexts[key] = contextItems.map { it.id }
        viewerContextItems[key] = contextItems
        navigateTo(Screen.Viewer(screenshotId, key))
    }

    fun getViewerContextIds(contextKey: String?): List<Long> {
        return if (contextKey != null) viewerContexts[contextKey].orEmpty() else emptyList()
    }

    fun getViewerContextItems(contextKey: String?): List<ScreenshotItem> {
        return if (contextKey != null) viewerContextItems[contextKey].orEmpty() else emptyList()
    }

    val currentScreen: StateFlow<Screen> = _backStack.map { stack ->
        stack.lastOrNull() ?: Screen.TabScreen(MainTab.HOME)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, Screen.TabScreen(MainTab.HOME))

    val currentTab: StateFlow<MainTab> = _backStack.map { stack ->
        stack.filterIsInstance<Screen.TabScreen>().lastOrNull()?.tab ?: MainTab.HOME
    }.stateIn(viewModelScope, SharingStarted.Eagerly, MainTab.HOME)

    // Appearance & Display Preferences
    val themeMode: StateFlow<ThemeMode> = preferences.themeMode
    val gridColumns: StateFlow<Int> = preferences.gridColumns

    // Scanning & Library Preferences
    val autoDetectScreenshots: StateFlow<Boolean> = preferences.autoDetectScreenshots
    val includeNonScreenshots: StateFlow<Boolean> = preferences.includeNonScreenshots

    // Smart Notifications & In-App Activity Banner
    val autoIndexNotifications: StateFlow<Boolean> = preferences.autoIndexNotifications
    val notifyOnNewCategories: StateFlow<Boolean> = preferences.notifyOnNewCategories
    val notifyOnNewScreenshots: StateFlow<Boolean> = preferences.notifyOnNewScreenshots
    val latestActivityBanner: StateFlow<SmartActivityBanner?> = repository.latestActivityBanner
    val notifications: StateFlow<List<NotificationEntity>> = repository.notifications
    val unreadNotificationCount: StateFlow<Int> = repository.unreadNotificationCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    val latestPopupNotification: StateFlow<NotificationEntity?> = repository.latestPopupNotification
    val bannerNotificationEvents: SharedFlow<NotificationEntity> = repository.bannerNotificationEvents
    val notificationPreferences: StateFlow<NotificationPreferences> =
        repository.notificationPreferences.stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            NotificationPreferences()
        )

    fun dismissActivityBanner() = repository.dismissActivityBanner()
    fun dismissPopupNotification() = repository.dismissPopupNotification()
    fun markNotificationRead(id: Long) = repository.markNotificationRead(id)
    fun markAllNotificationsRead() = repository.markAllNotificationsRead()
    fun deleteNotification(id: Long) = repository.deleteNotification(id)
    fun clearAllNotifications() = repository.clearAllNotifications()
    fun setNotificationCategoryEnabled(category: NotificationCategory, enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.setNotificationCategoryEnabled(category, enabled)
        }
    }

    fun setNotificationToggle(toggle: NotificationToggleKey, enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.setNotificationToggle(toggle, enabled)
            if (toggle == NotificationToggleKey.BADGE_DOT) {
                com.example.photo.engine.service.NotificationHelper.syncChannelBadges(
                    context = getApplication(),
                    badgeMode = if (enabled) BadgeMode.DOT else BadgeMode.OFF
                )
            }
        }
    }

    val notificationBadgeMode: StateFlow<BadgeMode> =
        repository.userPreferencesRepository.notificationBadgeModeFlow
            .stateIn(viewModelScope, SharingStarted.Eagerly, BadgeMode.DOT)

    fun setNotificationBadgeMode(mode: BadgeMode) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.userPreferencesRepository.setNotificationBadgeMode(mode)
            com.example.photo.engine.service.NotificationHelper.syncChannelBadges(
                context = getApplication(),
                badgeMode = mode
            )
        }
    }

    fun notifyEditorSaved(savedUriString: String?, overwroteOriginal: Boolean = false) {
        val optimisticId = repository.applyOptimisticEditorSave(savedUriString, overwroteOriginal)
        viewModelScope.launch(Dispatchers.IO) {
            InstantMediaSyncEngine.requestSync(
                debounceMs = 250L,
                isVideo = false,
                isResumeSweep = false
            )
            if (!overwroteOriginal) {
                refreshDeviceFoldersAndOpenBucket(includeVideos = false)
            }
            val savedId = optimisticId ?: if (!savedUriString.isNullOrBlank()) {
                repository.items.value.find { it.uri.toString() == savedUriString }?.id
            } else null
            repository.logActivityNotification(
                title = if (overwroteOriginal) "Original photo updated" else "Edited copy saved to Glimpse",
                message = if (overwroteOriginal) "Changes saved to original file" else "Saved cleanly to Pictures/Glimpse",
                type = NotificationType.EDITOR_EXPORT,
                targetRoute = if (savedId != null) "viewer:$savedId" else "library",
                itemCount = 1
            )
        }
    }

    fun notifyCreativeExportSaved(title: String, message: String, targetRoute: String = "library") {
        repository.logActivityNotification(
            title = title,
            message = message,
            type = NotificationType.CREATIVE_EXPORT,
            targetRoute = targetRoute,
            itemCount = 1
        )
    }

    // Search Preferences
    val searchHistory: StateFlow<List<String>> = preferences.searchHistory
    val searchHistoryEnabled: StateFlow<Boolean> = preferences.searchHistoryEnabled
    val ocrSearchEnabled: StateFlow<Boolean> = preferences.ocrSearchEnabled
    val topicSearchEnabled: StateFlow<Boolean> = preferences.topicSearchEnabled

    // Intelligence Preferences
    val analysisDepth: StateFlow<String> = preferences.analysisDepth
    val multiCategoryEnabled: StateFlow<Boolean> = preferences.multiCategoryEnabled
    val learnFromCorrections: StateFlow<Boolean> = preferences.learnFromCorrections
    val allowSimilarityLearning: StateFlow<Boolean> = preferences.allowSimilarityLearning
    val reviewUncertainClassifications: StateFlow<Boolean> = preferences.reviewUncertainClassifications

    // Performance & Battery Preferences
    val batterySaverMode: StateFlow<Boolean> = preferences.batterySaverMode
    val analyzeWhileChargingOnly: StateFlow<Boolean> = preferences.analyzeWhileChargingOnly
    val pauseOnLowBattery: StateFlow<Boolean> = preferences.pauseOnLowBattery

    // Privacy Preferences
    val hideAppInRecents: StateFlow<Boolean> = preferences.hideAppInRecents
    val autoHideVaultInRecents: StateFlow<Boolean> = preferences.autoHideVaultInRecents
    val defaultStripShareMetadata: StateFlow<Boolean> = preferences.defaultStripShareMetadata

    // Smart Intent Expiry (Ephemeral Self-Destruct) Preferences
    val smartIntentExpiryEnabled: StateFlow<Boolean> = preferences.smartIntentExpiryEnabled
    val smartIntentExpiryWindowHours: StateFlow<Int> = preferences.smartIntentExpiryWindowHours
    val smartIntentExpiryAction: StateFlow<String> = preferences.smartIntentExpiryAction
    val smartIntentEnabledCategories: StateFlow<Set<String>> = preferences.smartIntentEnabledCategories

    // Core Data
    val allItems: StateFlow<List<ScreenshotItem>> = repository.items

    val pendingHiddenIds = repository.pendingHiddenIds
    val pendingHiddenCategoryIds = repository.pendingHiddenCategoryIds
    val pendingUnhiddenIds = repository.pendingUnhiddenIds
    val pendingUnhiddenCategoryIds = repository.pendingUnhiddenCategoryIds

    // Optimistic Categories & Collections (<16ms instant UI updates)
    val categories: StateFlow<List<CategoryItem>> =
        combine(repository.categories, pendingHiddenCategoryIds) { cats, pendingHiddenCats ->
            cats.filterNot { it.id in pendingHiddenCats }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val hiddenCategories: StateFlow<List<CategoryItem>> =
        combine(repository.hiddenCategories, pendingUnhiddenCategoryIds) { cats, pendingUnhiddenCats ->
            cats.filterNot { it.id in pendingUnhiddenCats }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val collections: StateFlow<List<CollectionItem>> = repository.collections
    val hiddenCollections: StateFlow<List<CollectionItem>> = repository.hiddenCollections

    val hiddenItems: StateFlow<List<ScreenshotItem>> =
        combine(repository.hiddenItems, pendingUnhiddenIds) { items, pendingUnhidden ->
            items.filterNot { it.id in pendingUnhidden }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val archivedItems: StateFlow<List<ScreenshotItem>> = repository.archivedItems

    // Collections Hub Media Carousels
    private val _deviceFolders = MutableStateFlow<List<DeviceFolderBucket>>(emptyList())
    val deviceFolders: StateFlow<List<DeviceFolderBucket>> = _deviceFolders.asStateFlow()

    private val _videos = MutableStateFlow<List<VideoMediaItem>>(emptyList())
    val videos: StateFlow<List<VideoMediaItem>> =
        combine(_videos, hiddenItems, pendingHiddenIds) { vids, hidden, pendingHidden ->
            com.example.photo.engine.vault.VideoHideRepository.filterVisibleVideos(
                videos = vids,
                hiddenItems = hidden,
                pendingHiddenIds = pendingHidden
            )
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val activeVideoItems: StateFlow<List<ScreenshotItem>> = repository.activeVideoItems

    val videoFolders: StateFlow<List<VideoFolderBucket>> =
        videos.map { MediaBucketRepository.groupVideosByFolder(it) }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val videoProgressMap: StateFlow<Map<String, com.example.photo.engine.db.dao.VideoProgressEntity>> =
        repository.videoProgressDao.observeProgressMap()

    private val _googlePhotosImportMessage = MutableStateFlow<String?>(null)
    val googlePhotosImportMessage: StateFlow<String?> = _googlePhotosImportMessage.asStateFlow()

    // Multi-Account Isolated Google Photos Cloud Streams
    val connectedGoogleAccounts: StateFlow<List<ConnectedGoogleAccountEntity>> =
        repository.googleAccountManager.accounts
    val activeGoogleAccount: StateFlow<ConnectedGoogleAccountEntity?> =
        repository.googleAccountManager.activeAccount
    val customCloudClientId: StateFlow<String?> =
        repository.googleAccountManager.customClientId

    private val _activeCloudMedia = MutableStateFlow<List<CloudMediaEntity>>(emptyList())
    val activeCloudMedia: StateFlow<List<CloudMediaEntity>> = _activeCloudMedia.asStateFlow()

    private val _recycledCloudMedia = MutableStateFlow<List<CloudMediaEntity>>(emptyList())
    val recycledCloudMedia: StateFlow<List<CloudMediaEntity>> = _recycledCloudMedia.asStateFlow()

    private val _cloudAlbums = MutableStateFlow<List<CloudAlbumSummary>>(emptyList())
    val cloudAlbums: StateFlow<List<CloudAlbumSummary>> = _cloudAlbums.asStateFlow()

    private val _cloudPeople = MutableStateFlow<List<CloudPersonCluster>>(emptyList())
    val cloudPeople: StateFlow<List<CloudPersonCluster>> = _cloudPeople.asStateFlow()

    private val _isCloudPickerActive = MutableStateFlow(false)
    val isCloudPickerActive: StateFlow<Boolean> = _isCloudPickerActive.asStateFlow()

    private val _showCloudZeroItems2025Banner = MutableStateFlow(false)
    val showCloudZeroItems2025Banner: StateFlow<Boolean> = _showCloudZeroItems2025Banner.asStateFlow()

    private val _cloudSyncErrorMessage = MutableStateFlow<String?>(null)
    val cloudSyncErrorMessage: StateFlow<String?> = _cloudSyncErrorMessage.asStateFlow()

    // Multi-Provider Cloud State (Google Photos + Backblaze B2 Private Vaults + Takeout Vault)
    private val _activeCloudProvider = MutableStateFlow(
        runCatching {
            CloudProvider.valueOf(repository.googleAccountManager.tokenVault.getActiveCloudProvider())
        }.getOrDefault(CloudProvider.GOOGLE_PHOTOS)
    )
    val activeCloudProvider: StateFlow<CloudProvider> = _activeCloudProvider.asStateFlow()

    private val _b2Buckets = MutableStateFlow<List<B2VaultAccount>>(emptyList())
    val b2Buckets: StateFlow<List<B2VaultAccount>> = _b2Buckets.asStateFlow()

    private val _activeB2Bucket = MutableStateFlow<B2VaultAccount?>(null)
    val activeB2Bucket: StateFlow<B2VaultAccount?> = _activeB2Bucket.asStateFlow()

    private val _b2HealthSummary = MutableStateFlow<B2VaultHealthSummary?>(null)
    val b2HealthSummary: StateFlow<B2VaultHealthSummary?> = _b2HealthSummary.asStateFlow()

    private val _isConnectingB2Bucket = MutableStateFlow(false)
    val isConnectingB2Bucket: StateFlow<Boolean> = _isConnectingB2Bucket.asStateFlow()

    private val _b2ConnectError = MutableStateFlow<String?>(null)
    val b2ConnectError: StateFlow<String?> = _b2ConnectError.asStateFlow()

    private val _detectedTakeoutZips = MutableStateFlow<List<DetectedTakeoutZip>>(emptyList())
    val detectedTakeoutZips: StateFlow<List<DetectedTakeoutZip>> = _detectedTakeoutZips.asStateFlow()

    private val _lastTakeoutSummary = MutableStateFlow<TakeoutArchiveImportSummary?>(null)
    val lastTakeoutSummary: StateFlow<TakeoutArchiveImportSummary?> = _lastTakeoutSummary.asStateFlow()

    private val _isTakeoutImporting = MutableStateFlow(false)
    val isTakeoutImporting: StateFlow<Boolean> = _isTakeoutImporting.asStateFlow()

    private val cloudCoroutineExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        android.util.Log.e("MainViewModelCloud", "Cloud coroutine error: ${throwable.message}", throwable)
        _googlePhotosImportMessage.value = null
        _isCloudPickerActive.value = false
        _cloudSyncErrorMessage.value = throwable.localizedMessage?.takeIf { it.isNotBlank() }
            ?: "Cloud sync failed. Please try again or reconnect your Gmail account."
    }

    val isOnline: StateFlow<Boolean> = repository.isOnline

    private val _placeClusters = MutableStateFlow<List<PlaceCluster>>(emptyList())
    val placeClusters: StateFlow<List<PlaceCluster>> = _placeClusters.asStateFlow()

    private val _isIndexingPlaces = MutableStateFlow(false)
    val isIndexingPlaces: StateFlow<Boolean> = _isIndexingPlaces.asStateFlow()

    fun rescanPlacesWithExif() {
        if (_isIndexingPlaces.value) return
        viewModelScope.launch(Dispatchers.IO) {
            _isIndexingPlaces.value = true
            try {
                mediaBucketRepository.clearLocationScanCache()
                runCatching { repository.placeGeocoderRepository.retryPendingBuckets() }
                val candidates = (activeItems.value + repository.getAllDevicePhotosForLocations())
                    .distinctBy { it.id }
                _placeClusters.value = mediaBucketRepository.extractPlaceClusters(
                    items = candidates,
                    scanLimit = 1200,
                    geocoderRepo = repository.placeGeocoderRepository
                )
            } finally {
                _isIndexingPlaces.value = false
            }
        }
    }

    val personClusters: StateFlow<List<PersonCluster>> = repository.faceClusterRepository.clusters
    val myFaceClusterId: StateFlow<Long?> = repository.myFaceClusterId
    val helpImproveFaceAccuracy: StateFlow<Boolean> = repository.helpImproveFaceAccuracy
    val blurryItems: StateFlow<List<ScreenshotItem>> = repository.blurryItems
    val blurryCount: Flow<Int> = repository.blurryCount

    fun markImagesNotBlurry(ids: Set<Long>) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.markImagesNotBlurry(ids)
        }
    }

    suspend fun rescanSingleImageForFaces(item: ScreenshotItem): Int =
        repository.rescanSingleImageForFaces(item)

    suspend fun saveManualFaceRegion(
        item: ScreenshotItem,
        bounds: com.example.photo.engine.ai.NormalizedFaceBounds
    ): Boolean = repository.saveManualFaceRegion(item, bounds)

    fun setHelpImproveFaceAccuracy(enabled: Boolean) {
        repository.setHelpImproveFaceAccuracy(enabled)
    }

    fun exportFaceLearningBackup(uri: Uri, onComplete: (Boolean) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val ok = repository.exportFaceLearningBackup(uri)
            withContext(Dispatchers.Main) { onComplete(ok) }
        }
    }

    fun importFaceLearningBackup(
        uri: Uri,
        onComplete: (com.example.photo.engine.ai.FaceBackupRestoreSummary) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val summary = repository.importFaceLearningBackup(uri)
            withContext(Dispatchers.Main) { onComplete(summary) }
        }
    }

    fun exportAnonymizedFaceDataset(uri: Uri, onComplete: (Int) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val count = repository.exportAnonymizedFaceDataset(uri)
            withContext(Dispatchers.Main) { onComplete(count) }
        }
    }
    val faceReviewSuggestions: StateFlow<List<FaceReviewSuggestionUi>> =
        repository.faceClusterRepository.reviewSuggestions
    val isScanningFaces: StateFlow<Boolean> = repository.isScanningFaces
    val faceScanProgress: StateFlow<com.example.photo.engine.ai.FaceScanProgressState> = repository.faceScanProgress

    private val _selectedFolderImages = MutableStateFlow<List<ScreenshotItem>>(emptyList())
    val selectedFolderImages: StateFlow<List<ScreenshotItem>> = _selectedFolderImages.asStateFlow()

    val allExistingTags: StateFlow<List<String>> = repository.allExistingTags
    val taggedImages: Flow<List<ScreenshotItem>> = repository.taggedImages
    val taggedImagesCount: Flow<Int> = repository.taggedImagesCount
    val duplicateItems: StateFlow<List<ScreenshotItem>> = repository.duplicateItems
    val duplicateCount: StateFlow<Int> = repository.duplicateCount
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)
    val similarItems: StateFlow<List<ScreenshotItem>> = repository.similarItems
    val similarCount: StateFlow<Int> = repository.similarCount
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)
    val oldImageItems: StateFlow<List<ScreenshotItem>> = repository.oldImageItems
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val oldImagesCount: StateFlow<Int> = repository.oldImagesCount
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)
    val largeImageItems: StateFlow<List<ScreenshotItem>> = repository.largeImageItems
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val largeImagesCount: StateFlow<Int> = repository.largeImagesCount
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    private val _batchCompressionProgress = MutableStateFlow(
        com.example.photo.engine.editor.BatchCompressionProgress()
    )
    val batchCompressionProgress: StateFlow<com.example.photo.engine.editor.BatchCompressionProgress> =
        _batchCompressionProgress.asStateFlow()

    private val _spaceManagerSnapshot = MutableStateFlow(
        com.example.photo.engine.storage.SpaceManagerSnapshot()
    )
    val spaceManagerSnapshot: StateFlow<com.example.photo.engine.storage.SpaceManagerSnapshot> =
        _spaceManagerSnapshot.asStateFlow()

    private val _isAnalyzingSpace = MutableStateFlow(false)
    val isAnalyzingSpace: StateFlow<Boolean> = _isAnalyzingSpace.asStateFlow()

    fun refreshSpaceManagerSnapshot() {
        viewModelScope.launch {
            _isAnalyzingSpace.value = true
            try {
                val snap = com.example.photo.engine.storage.SpaceManagerEngine.analyzeDeviceSpace(
                    context = getApplication(),
                    activeImages = allItems.value,
                    duplicateItems = duplicateItems.value,
                    similarItems = similarItems.value,
                    largeImages = largeImageItems.value,
                    oldImages = oldImageItems.value,
                    thumbnailCacheBytes = getStorageMetrics().thumbnailCacheSizeBytes
                )
                _spaceManagerSnapshot.value = snap
            } finally {
                _isAnalyzingSpace.value = false
            }
        }
    }

    fun dismissBatchCompressionProgress() {
        _batchCompressionProgress.value = com.example.photo.engine.editor.BatchCompressionProgress()
    }

    fun startImageCompression(
        context: android.content.Context,
        items: List<ScreenshotItem>,
        replaceOriginals: Boolean,
        format: com.example.photo.engine.editor.CompressionOutputFormat,
        onPermissionRequired: (android.content.IntentSender) -> Unit
    ) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            _batchCompressionProgress.value = com.example.photo.engine.editor.BatchCompressionProgress(
                isRunning = true,
                currentIndex = 0,
                totalCount = items.size,
                currentFilename = items.first().filename
            )
            when (
                val result = com.example.photo.engine.editor.LosslessImageCompressor.executeBatchCompression(
                    context = context,
                    items = items,
                    replaceOriginals = replaceOriginals,
                    format = format,
                    onProgress = { idx, total, savedSoFar, fname ->
                        _batchCompressionProgress.value = com.example.photo.engine.editor.BatchCompressionProgress(
                            isRunning = true,
                            currentIndex = idx,
                            totalCount = total,
                            savedBytesSoFar = savedSoFar,
                            currentFilename = fname
                        )
                    }
                )
            ) {
                is com.example.photo.engine.editor.CompressionExecutionResult.RequiresWritePermission -> {
                    _batchCompressionProgress.value = com.example.photo.engine.editor.BatchCompressionProgress()
                    onPermissionRequired(result.intentSender)
                }
                is com.example.photo.engine.editor.CompressionExecutionResult.Error -> {
                    _batchCompressionProgress.value = com.example.photo.engine.editor.BatchCompressionProgress(
                        isRunning = false,
                        isCompleted = true,
                        totalCount = items.size,
                        errorMessage = result.message
                    )
                }
                is com.example.photo.engine.editor.CompressionExecutionResult.Success -> {
                    if (result.replacedIdsToNewSizes.isNotEmpty()) {
                        repository.applyCompressedReplacements(result.replacedIdsToNewSizes)
                    }
                    _batchCompressionProgress.value = com.example.photo.engine.editor.BatchCompressionProgress(
                        isRunning = false,
                        currentIndex = items.size,
                        totalCount = items.size,
                        savedBytesSoFar = result.totalBytesSaved,
                        isCompleted = true,
                        completedCount = result.processedCount,
                        skippedCount = result.skippedCount
                    )
                    if (!replaceOriginals && result.processedCount > 0) {
                        kotlinx.coroutines.withContext(Dispatchers.IO) {
                            repository.syncLibraryDelta(includeNonScreenshots = true)
                        }
                    }
                }
            }
        }
    }
    val failedItems: StateFlow<List<ScreenshotItem>> = repository.failedItems
    val failedCount: StateFlow<Int> = repository.failedCount
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)
    val isRetryingFailed: StateFlow<Boolean> = repository.isRetryingFailed
    val scanProgress: StateFlow<ScanProgressInfo> = repository.scanProgress
    val scanStageRates: StateFlow<ScanStageRates> = repository.userPreferencesRepository.scanStageRatesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, ScanStageRates())

    // Filter & Sort state
    private val _filterCriteria = MutableStateFlow(FilterCriteria())
    val filterCriteria: StateFlow<FilterCriteria> = _filterCriteria.asStateFlow()

    private val _sortOrder = MutableStateFlow(SortOrder.RECENTLY_ADDED)
    val sortOrder: StateFlow<SortOrder> = _sortOrder.asStateFlow()

    // Search Query State
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    // Multi-selection state
    private val _selectedItemIds = MutableStateFlow<Set<Long>>(emptySet())
    val selectedItemIds: StateFlow<Set<Long>> = _selectedItemIds.asStateFlow()

    val isSelectionMode: StateFlow<Boolean> = _selectedItemIds.combine(_selectedItemIds) { ids, _ ->
        ids.isNotEmpty()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private data class ActiveItemsSnapshot(
        val items: List<ScreenshotItem> = emptyList(),
        val isReady: Boolean = false
    )

    private val _activeItemsSnapshot: StateFlow<ActiveItemsSnapshot> =
        combine(
            combine(allItems, repository.isInitialLoadComplete) { items, isLoaded -> items to isLoaded },
            _filterCriteria,
            _sortOrder,
            pendingHiddenIds,
            pendingHiddenCategoryIds
        ) { (items, isLoaded), filter, sort, pendingHidden, pendingHiddenCats ->
            var result = items.filterNot {
                it.isRecycled || it.isHidden || it.isArchived || it.id in pendingHidden ||
                (it.categoryId != null && it.categoryId in pendingHiddenCats) ||
                it.additionalCategoryIds.any { c -> c in pendingHiddenCats }
            }

            if (filter.onlyFavorites) {
                result = result.filter { it.isFavorite }
            }
            if (filter.categoryId != null) {
                result = result.filter { it.categoryId == filter.categoryId }
            }
            if (filter.collectionId != null) {
                result = result.filter { filter.collectionId in it.collectionIds }
            }

            val sorted = when (sort) {
                SortOrder.RECENTLY_ADDED -> result.sortedByDescending { it.dateAdded }
                SortOrder.OLDEST -> result.sortedBy { it.dateAdded }
                SortOrder.NAME -> result.sortedBy { it.filename.lowercase() }
                SortOrder.RELEVANCE -> result
                SortOrder.RECENTLY_ANALYZED -> result.sortedByDescending { it.analysisTimestamp ?: 0L }
            }
            ActiveItemsSnapshot(items = sorted, isReady = isLoaded)
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.Eagerly, ActiveItemsSnapshot())

    // Active Library Items (excluding recycled, hidden, and optimistically pending-hidden items)
    val activeItems: StateFlow<List<ScreenshotItem>> =
        _activeItemsSnapshot.map { it.items }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // Strictly-separated active screenshots only (for Home -> Recently Added & Browse Library)
    val screenshotItems: StateFlow<List<ScreenshotItem>> =
        activeItems.map { items -> items.filter { it.isScreenshot } }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val documentsSortOption: StateFlow<SmartFolderSortOption> =
        repository.userPreferencesRepository.documentsSortOptionFlow
            .stateIn(viewModelScope, SharingStarted.Eagerly, SmartFolderSortOption.CUSTOM_ORDER)

    val documentsFilterOption: StateFlow<SmartFolderFilterOption> =
        repository.userPreferencesRepository.documentsFilterOptionFlow
            .stateIn(viewModelScope, SharingStarted.Eagerly, SmartFolderFilterOption.ALL)

    val documentsLayoutMode: StateFlow<SmartFolderLayoutMode> =
        repository.userPreferencesRepository.documentsLayoutModeFlow
            .stateIn(viewModelScope, SharingStarted.Eagerly, SmartFolderLayoutMode.GRID_2_COL)

    val documentGroups: StateFlow<List<DocumentGroup>> =
        combine(
            activeItems,
            repository.smartFolderDao.foldersFlow,
            repository.smartFolderDao.folderItemIdsFlow,
            repository.smartFolderDao.manualItemIdsFlow,
            documentsSortOption
        ) { items, dbFolders, allMemberIds, manualIds, sortOption ->
            val builtInById = DocumentClassifier.classifyBuiltInGroups(items).associateBy { it.id }
            val itemById = items.associateBy { it.id }

            val seededFolders = dbFolders.ifEmpty {
                builtInById.values.mapIndexed { idx, group ->
                    SmartFolderEntity(
                        id = group.id,
                        name = group.title,
                        subtitle = group.subtitle,
                        iconKey = group.iconKey,
                        accentKey = group.accentKey,
                        isSystemFolder = true,
                        isAutoDetectEnabled = true,
                        sortOrder = idx
                    )
                }
            }

            val resolvedGroups = seededFolders.map { folder ->
                val resolvedItems = if (folder.isSystemFolder) {
                    val strictMatches = builtInById[folder.id]?.items.orEmpty()
                    val manualExtras = manualIds[folder.id].orEmpty().mapNotNull { itemById[it] }
                    (strictMatches + manualExtras).distinctBy { it.id }.sortedByDescending { it.dateAdded }
                } else {
                    val autoMatched = if (folder.isAutoDetectEnabled && folder.matchLabels.isNotEmpty()) {
                        VisualConceptValidator.findMatchingItems(items, folder.matchLabels)
                    } else {
                        emptyList()
                    }
                    val persisted = allMemberIds[folder.id].orEmpty().mapNotNull { itemById[it] }
                    (autoMatched + persisted).distinctBy { it.id }.sortedByDescending { it.dateAdded }
                }

                DocumentGroup(
                    id = folder.id,
                    title = folder.name,
                    subtitle = folder.subtitle.ifBlank {
                        builtInById[folder.id]?.subtitle ?: if (folder.isAutoDetectEnabled) "Auto smart folder" else "Manual folder"
                    },
                    items = resolvedItems,
                    isSystemFolder = folder.isSystemFolder,
                    iconKey = folder.iconKey,
                    accentKey = folder.accentKey,
                    isAutoDetectEnabled = folder.isAutoDetectEnabled,
                    matchLabels = folder.matchLabels,
                    sortOrder = folder.sortOrder,
                    updatedAt = folder.updatedAt
                )
            }

            when (sortOption) {
                SmartFolderSortOption.CUSTOM_ORDER -> resolvedGroups.sortedBy { it.sortOrder }
                SmartFolderSortOption.ITEM_COUNT_DESC -> resolvedGroups.sortedByDescending { it.items.size }
                SmartFolderSortOption.NAME_ASC -> resolvedGroups.sortedBy { it.title.lowercase(java.util.Locale.ROOT) }
                SmartFolderSortOption.RECENTLY_UPDATED -> resolvedGroups.sortedByDescending {
                    maxOf(it.updatedAt, it.items.maxOfOrNull { item -> item.dateAdded } ?: 0L)
                }
            }
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun setDocumentsSortOption(option: SmartFolderSortOption) {
        viewModelScope.launch {
            repository.userPreferencesRepository.setDocumentsSortOption(option)
        }
    }

    fun setDocumentsFilterOption(option: SmartFolderFilterOption) {
        viewModelScope.launch {
            repository.userPreferencesRepository.setDocumentsFilterOption(option)
        }
    }

    fun toggleDocumentsLayoutMode() {
        val next = if (documentsLayoutMode.value == SmartFolderLayoutMode.GRID_2_COL) {
            SmartFolderLayoutMode.LIST_1_COL
        } else {
            SmartFolderLayoutMode.GRID_2_COL
        }
        viewModelScope.launch {
            repository.userPreferencesRepository.setDocumentsLayoutMode(next)
        }
    }

    fun createCustomSmartFolder(
        name: String,
        subtitle: String,
        iconKey: String,
        accentKey: String,
        isAutoDetectEnabled: Boolean,
        matchLabels: List<String>
    ) {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val folderId = "doc_custom_${java.util.UUID.randomUUID().toString().take(8)}"
            val keywordIds = if (isAutoDetectEnabled && matchLabels.isNotEmpty()) {
                VisualConceptValidator.findMatchingItems(activeItems.value, matchLabels)
                    .map { it.id }
                    .toSet()
            } else {
                emptySet()
            }
            val semanticIds = if (isAutoDetectEnabled) {
                try {
                    repository.matchSmartFolderSemantically(cleanName, matchLabels)
                } catch (_: Throwable) {
                    emptySet()
                }
            } else {
                emptySet()
            }
            val autoIds = keywordIds + semanticIds
            val cleanSubtitle = subtitle.trim().ifBlank {
                if (isAutoDetectEnabled) "Auto smart folder" else "Manual folder"
            }
            repository.smartFolderDao.createCustomFolder(
                entity = SmartFolderEntity(
                    id = folderId,
                    name = cleanName,
                    subtitle = cleanSubtitle,
                    iconKey = iconKey,
                    accentKey = accentKey,
                    isSystemFolder = false,
                    isAutoDetectEnabled = isAutoDetectEnabled,
                    matchLabels = if (isAutoDetectEnabled) matchLabels else emptyList(),
                    createdAt = now,
                    updatedAt = now
                ),
                initialAutoItemIds = autoIds
            )
        }
    }

    fun updateCustomSmartFolder(
        folderId: String,
        name: String,
        subtitle: String,
        iconKey: String,
        accentKey: String,
        isAutoDetectEnabled: Boolean,
        matchLabels: List<String>
    ) {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val keywordIds = if (isAutoDetectEnabled && matchLabels.isNotEmpty()) {
                VisualConceptValidator.findMatchingItems(activeItems.value, matchLabels)
                    .map { it.id }
                    .toSet()
            } else {
                emptySet()
            }
            val semanticIds = if (isAutoDetectEnabled) {
                try {
                    repository.matchSmartFolderSemantically(cleanName, matchLabels)
                } catch (_: Throwable) {
                    emptySet()
                }
            } else {
                emptySet()
            }
            val autoIds = keywordIds + semanticIds
            val existing = repository.smartFolderDao.getFoldersSnapshot().find { it.id == folderId } ?: return@launch
            if (existing.isSystemFolder) return@launch
            repository.smartFolderDao.updateCustomFolder(
                entity = existing.copy(
                    name = cleanName,
                    subtitle = subtitle.trim().ifBlank { existing.subtitle },
                    iconKey = iconKey,
                    accentKey = accentKey,
                    isAutoDetectEnabled = isAutoDetectEnabled,
                    matchLabels = if (isAutoDetectEnabled) matchLabels else emptyList()
                ),
                updatedAutoItemIds = autoIds
            )
        }
    }

    fun deleteCustomSmartFolder(folderId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.smartFolderDao.deleteCustomFolder(folderId)
        }
    }

    fun reorderSmartFolders(orderedIds: List<String>) {
        if (orderedIds.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            repository.smartFolderDao.updateSortOrders(orderedIds)
            repository.userPreferencesRepository.setDocumentsSortOption(SmartFolderSortOption.CUSTOM_ORDER)
        }
    }

    fun removeItemsFromSmartFolder(folderId: String, imageIds: Set<Long>) {
        if (imageIds.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            repository.smartFolderDao.removeItemsFromFolder(folderId, imageIds)
        }
    }

    fun addItemsToSmartFolder(folderId: String, imageIds: Set<Long>) {
        if (imageIds.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            repository.smartFolderDao.addManualItems(folderId, imageIds)
        }
    }

    val moments: StateFlow<List<MomentHighlight>> =
        combine(activeItems, categories, repository.imageFaceMemoryPrefs) { items, cats, facePrefs ->
            MediaBucketRepository.buildMoments(items, cats, imagePreferences = facePrefs)
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val curatedMoments: StateFlow<List<CuratedMoment>> = repository.curatedMoments

    fun refreshCuratedMoments() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.reloadCuratedMoments()
        }
    }

    fun createCustomMoment(title: String?, imageIds: Set<Long>) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.createCustomMoment(title, imageIds)
        }
    }

    fun renameMoment(momentId: Long, newTitle: String?) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.renameMoment(momentId, newTitle)
        }
    }

    fun cycleMomentLayout(momentId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.cycleMomentLayout(momentId)
        }
    }

    fun setMomentSharedState(momentId: Long, isShared: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.setMomentSharedState(momentId, isShared)
        }
    }

    fun setMomentAutoAddClusters(momentId: Long, clusterIds: Set<Long>) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.setMomentAutoAddClusters(momentId, clusterIds)
        }
    }

    fun setMomentNotifyActivity(momentId: Long, enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.setMomentNotifyActivity(momentId, enabled)
        }
    }

    fun dismissMomentActivityBanner(momentId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.dismissMomentActivityBanner(momentId)
        }
    }

    fun updateMomentMembers(momentId: Long, members: List<String>) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateMomentMembers(momentId, members)
        }
    }

    suspend fun addMomentComment(momentId: Long, authorLabel: String, message: String) {
        withContext(Dispatchers.IO) {
            repository.addMomentComment(momentId, authorLabel, message)
        }
    }

    suspend fun getMomentActivities(momentId: Long): List<com.example.photo.engine.db.dao.MomentActivityRecord> =
        withContext(Dispatchers.IO) {
            repository.getMomentActivities(momentId)
        }

    fun updateMomentItems(momentId: Long, imageIds: Set<Long>) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateMomentItems(momentId, imageIds)
        }
    }

    fun promoteMomentSuggestion(momentId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.promoteMomentSuggestion(momentId)
        }
    }

    fun hideOrDismissMoment(momentId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.hideOrDismissMoment(momentId)
        }
    }

    private var collectionsHubRefreshJob: Job? = null
    private var lastCollectionsHubRefreshAtMs: Long = 0L

    fun refreshCollectionsHubMedia(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force &&
            _deviceFolders.value.isNotEmpty() &&
            !com.example.photo.engine.ingestion.InstantMediaSyncPolicy.shouldRunResumeSweep(
                nowMs = now,
                lastSweepMs = lastCollectionsHubRefreshAtMs,
                cooldownMs = COLLECTIONS_HUB_COOLDOWN_MS
            )
        ) {
            return
        }
        if (collectionsHubRefreshJob?.isActive == true) return
        lastCollectionsHubRefreshAtMs = now
        collectionsHubRefreshJob = viewModelScope.launch(Dispatchers.IO) {
            val folders = mediaBucketRepository.loadDeviceFolders()
            _deviceFolders.value = folders
            val vids = mediaBucketRepository.loadVideos()
            _videos.value = vids
            // Include all Camera/Gallery device photos alongside active items so Places finds Camera GPS photos cleanly
            val allLocationCandidates = (activeItems.value + repository.getAllDevicePhotosForLocations())
                .distinctBy { it.id }
            repository.placeGeocoderRepository.retryPendingBuckets()
            val places = mediaBucketRepository.extractPlaceClusters(
                items = allLocationCandidates,
                scanLimit = 350,
                geocoderRepo = repository.placeGeocoderRepository
            )
            _placeClusters.value = places
            repository.reloadCuratedMoments()
            repository.runFaceClusteringAsync()
            runCatching {
                com.example.photo.engine.performance.ReindexLocationsWorker.enqueueBackfill(getApplication())
            }
        }
    }

    fun renamePerson(personId: Long, newName: String?) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.renamePerson(personId, newName)
        }
    }

    fun cleanRebuildFaceClusters() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.cleanRebuildFaceClusters()
        }
    }

    suspend fun loadFaceDiagnosticsSnapshot(): Pair<
        com.example.photo.engine.db.dao.FaceClusterSimilarityDiagnostics,
        com.example.photo.engine.ai.FaceModelDiagnosticStatus
        > = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val clusterDiag = repository.getFaceClusterSimilarityDiagnostics()
        val modelDiag = repository.inspectFaceModelDiagnostics()
        clusterDiag to modelDiag
    }

    fun reorderNamedPeople(orderedNamedPersonIds: List<Long>) {
        if (orderedNamedPersonIds.isEmpty()) return
        repository.faceClusterRepository.applyCustomSortOrder(orderedNamedPersonIds)
        viewModelScope.launch(Dispatchers.IO) {
            repository.reorderNamedPeople(orderedNamedPersonIds)
        }
    }

    fun arrangePeopleAlphabetically() {
        val current = repository.faceClusterRepository.clusters.value
        if (current.isEmpty()) return
        val sortedIds = com.example.photo.data.sortPersonClustersAlphabetically(current).map { it.personId }
        reorderNamedPeople(sortedIds)
    }

    fun setMyFaceClusterId(personId: Long?) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.setMyFaceClusterId(personId)
        }
    }

    fun unpinMyFace() {
        setMyFaceClusterId(null)
    }

    fun enrollMyFaceFromBitmap(
        bitmap: android.graphics.Bitmap,
        onResult: (com.example.photo.engine.ai.FaceClusteringEngine.MyFaceEnrollmentResult) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { repository.enrollMyFaceFromBitmap(bitmap) }
            onResult(result)
        }
    }

    fun enrollMyFaceFromUri(
        uri: android.net.Uri,
        onResult: (com.example.photo.engine.ai.FaceClusteringEngine.MyFaceEnrollmentResult) -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { repository.enrollMyFaceFromUri(uri) }
            onResult(result)
        }
    }

    fun hidePerson(personId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.hidePerson(personId)
            _hiddenPersonClusters.value = repository.getHiddenPeopleClusters()
        }
    }

    private val _hiddenPersonClusters = MutableStateFlow<List<PersonCluster>>(emptyList())
    val hiddenPersonClusters: StateFlow<List<PersonCluster>> = _hiddenPersonClusters.asStateFlow()

    fun loadHiddenPeople() {
        viewModelScope.launch(Dispatchers.IO) {
            _hiddenPersonClusters.value = repository.getHiddenPeopleClusters()
        }
    }

    fun unhidePerson(personId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.unhidePerson(personId)
            _hiddenPersonClusters.value = repository.getHiddenPeopleClusters()
        }
    }

    fun removeImageFromPerson(imageId: Long, personId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.removeImageFromPerson(imageId, personId)
        }
    }

    suspend fun removeImagesFromPersonWithUndo(imageIds: Set<Long>, personId: Long): List<Pair<Long, String>> =
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            repository.removeImagesFromPersonWithUndo(imageIds, personId)
        }

    fun restoreImagesToPerson(personId: Long, links: List<Pair<Long, String>>) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.restoreImagesToPerson(personId, links)
        }
    }

    fun updatePersonFeaturePhoto(personId: Long, mediaUri: String?) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updatePersonFeaturePhoto(personId, mediaUri)
        }
    }

    val showMorePeople: StateFlow<List<PersonCluster>> = repository.faceClusterRepository
        .observeClustersByMemoryPreference(com.example.photo.engine.db.dao.MemoryPreference.SHOW_MORE)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val showLessPeople: StateFlow<List<PersonCluster>> = repository.faceClusterRepository
        .observeClustersByMemoryPreference(com.example.photo.engine.db.dao.MemoryPreference.SHOW_LESS)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val blockedMemoryPeople: StateFlow<List<PersonCluster>> = repository.faceClusterRepository
        .observeClustersByMemoryPreference(com.example.photo.engine.db.dao.MemoryPreference.BLOCKED)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun updatePeopleMemoryPreference(
        clusterIds: List<Long>,
        pref: com.example.photo.engine.db.dao.MemoryPreference
    ) {
        if (clusterIds.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            repository.updatePeopleMemoryPreference(clusterIds, pref)
        }
    }

    fun setPersonHideFromMemories(personId: Long, hidden: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.setPersonHideFromMemories(personId, hidden)
        }
    }

    fun setPersonGender(personId: Long, gender: com.example.photo.engine.ai.FaceGender) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.setPersonGender(personId, gender)
        }
    }

    fun triggerImmediateFaceRescan(forceClearIfEmpty: Boolean = personClusters.value.isEmpty()) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.triggerImmediateFaceRescan(forceClearIfEmpty = forceClearIfEmpty)
        }
    }

    suspend fun findSimilarUnnamedCandidates(personId: Long): List<Pair<PersonCluster, Float>> =
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            repository.findSimilarUnnamedCandidates(personId)
        }

    suspend fun createPeopleDiagnosticFeedbackFile(personId: Long, note: String): java.io.File? =
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            repository.createPeopleDiagnosticFeedbackFile(personId, note)
        }

    fun mergePeople(sourcePersonId: Long, targetPersonId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.mergePeople(sourcePersonId, targetPersonId)
        }
    }

    fun resolveFaceReview(suggestionId: Long, acceptedMerge: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.resolveFaceReviewSuggestion(suggestionId, acceptedMerge)
        }
    }

    suspend fun getPeopleInImage(imageId: Long): List<DetectedPersonInImage> =
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            val fallback = _selectedFolderImages.value.find { it.id == imageId }
                ?: repository.items.value.find { it.id == imageId }
            repository.ensureImageFaceScannedNow(imageId, fallback)
        }

    suspend fun loadFaceCorrectionSlots(
        imageId: Long,
        fallbackItem: ScreenshotItem? = null
    ): List<com.example.photo.engine.ai.FaceCorrectionSlot> =
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            val resolvedFallback = fallbackItem ?: findImmediateEditorItem(imageId)
            repository.loadFaceCorrectionSlots(imageId, resolvedFallback)
        }

    suspend fun loadFaceReviewQueue(anchorImageId: Long): com.example.photo.engine.ai.FaceReviewQueueState =
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            val uncertain = repository.getUncertainFaceImageIds(confidenceThreshold = 90, limit = 80)
            val orderedIds = buildList<Long> {
                val seen = HashSet<Long>()
                // Always pin the source image tapped by the user to index 0 (1 / N)
                if (anchorImageId > 0L && seen.add(anchorImageId)) {
                    add(anchorImageId)
                }
                for ((imgId, _) in uncertain) {
                    if (seen.add(imgId)) add(imgId)
                }
            }
            val resolvedItems = orderedIds.mapNotNull { id -> resolveImageItemForEditor(id) }
            com.example.photo.engine.ai.FaceReviewQueueState(
                items = resolvedItems,
                startIndex = 0
            )
        }

    suspend fun commitFaceCorrections(
        imageId: Long,
        corrections: List<com.example.photo.engine.ai.FaceCorrectionCommit>
    ): Boolean = repository.commitFaceCorrections(imageId, corrections)

    suspend fun commitBatchFaceCorrections(
        batch: Map<Long, List<com.example.photo.engine.ai.FaceCorrectionCommit>>
    ): Boolean = repository.commitBatchFaceCorrections(batch)

    suspend fun getLowestConfidenceUnverifiedFace(
        imageId: Long
    ): com.example.photo.engine.db.dao.LowConfidenceFaceNudge? =
        repository.getLowestConfidenceUnverifiedFace(imageId)

    fun dismissLowConfidenceNudge(imageId: Long) {
        viewModelScope.launch {
            repository.dismissLowConfidenceNudge(imageId)
        }
    }

    fun findImmediateEditorItem(imageId: Long): ScreenshotItem? {
        (selectedFolderImages.value +
            repository.items.value +
            duplicateItems.value +
            failedItems.value +
            recycledItems.value +
            hiddenItems.value +
            archivedItems.value
        ).find { it.id == imageId }?.let { return it }

        viewerContextItems.values.forEach { list ->
            list.find { it.id == imageId }?.let { return it }
        }
        repository.faceClusterRepository.clusters.value.forEach { cluster ->
            cluster.items.find { it.id == imageId }?.let { return it }
        }
        return null
    }

    /**
     * Resolves any media ID for Photo Editor across library items, open device folders,
     * viewer contexts, People clusters, Room/SQLite DAO, or MediaStore lookup so
     * non-screenshot folders (Camera, WhatsApp, Instagram, Pins, Downloads) never show "Image not found".
     */
    suspend fun resolveImageItemForEditor(imageId: Long): ScreenshotItem? = withContext(Dispatchers.IO) {
        findImmediateEditorItem(imageId)?.let { return@withContext it }

        runCatching { repository.imageRecordDao.getImageById(imageId) }
            .getOrNull()?.let { return@withContext it }

        val ctx = getApplication<Application>()
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DATA,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.DATE_MODIFIED,
            MediaStore.Images.Media.BUCKET_ID,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME
        )
        val tableUris = buildList {
            add(MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                add(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL))
            }
        }.distinct()

        for (tableUri in tableUris) {
            val found = runCatching {
                ctx.contentResolver.query(
                    tableUri,
                    projection,
                    "${MediaStore.Images.Media._ID} = ?",
                    arrayOf(imageId.toString()),
                    null
                )?.use { c ->
                    if (!c.moveToFirst()) return@use null
                    val dataCol = c.getColumnIndex(MediaStore.Images.Media.DATA)
                    val nameCol = c.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
                    val sizeCol = c.getColumnIndex(MediaStore.Images.Media.SIZE)
                    val widthCol = c.getColumnIndex(MediaStore.Images.Media.WIDTH)
                    val heightCol = c.getColumnIndex(MediaStore.Images.Media.HEIGHT)
                    val addedCol = c.getColumnIndex(MediaStore.Images.Media.DATE_ADDED)
                    val modCol = c.getColumnIndex(MediaStore.Images.Media.DATE_MODIFIED)
                    val bucketIdCol = c.getColumnIndex(MediaStore.Images.Media.BUCKET_ID)
                    val bucketNameCol = c.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                    val filePath = if (dataCol != -1 && !c.isNull(dataCol)) c.getString(dataCol).orEmpty() else ""
                    val filename = if (nameCol != -1 && !c.isNull(nameCol)) c.getString(nameCol).orEmpty() else "image_$imageId"
                    ScreenshotItem(
                        id = imageId,
                        uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, imageId),
                        filePath = filePath,
                        filename = filename,
                        dateAdded = if (addedCol != -1 && !c.isNull(addedCol)) c.getLong(addedCol) * 1000L else 0L,
                        dateModified = if (modCol != -1 && !c.isNull(modCol)) c.getLong(modCol) * 1000L else 0L,
                        width = if (widthCol != -1 && !c.isNull(widthCol)) c.getInt(widthCol) else 0,
                        height = if (heightCol != -1 && !c.isNull(heightCol)) c.getInt(heightCol) else 0,
                        sizeBytes = if (sizeCol != -1 && !c.isNull(sizeCol)) c.getLong(sizeCol) else 0L,
                        isScreenshot = filePath.contains("screenshot", ignoreCase = true),
                        bucketId = if (bucketIdCol != -1 && !c.isNull(bucketIdCol)) c.getString(bucketIdCol) else null,
                        bucketName = if (bucketNameCol != -1 && !c.isNull(bucketNameCol)) c.getString(bucketNameCol) else null
                    )
                }
            }.getOrNull()
            if (found != null) return@withContext found
        }

        // Scoped-storage fallback: test direct MediaStore item URI stream readability
        if (imageId > 0L) {
            val directUri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, imageId)
            val isReadable = runCatching {
                ctx.contentResolver.openInputStream(directUri)?.use { true } ?: false
            }.getOrDefault(false) || runCatching {
                ctx.contentResolver.openFileDescriptor(directUri, "r")?.use { true } ?: false
            }.getOrDefault(false)
            if (isReadable) {
                return@withContext ScreenshotItem(
                    id = imageId,
                    uri = directUri,
                    filePath = "",
                    filename = "Photo_$imageId.jpg",
                    dateAdded = System.currentTimeMillis(),
                    dateModified = System.currentTimeMillis(),
                    isScreenshot = false
                )
            }
        }
        null
    }

    private val bucketExifCache = java.util.concurrent.ConcurrentHashMap<Long, com.example.photo.engine.location.CameraExifSignals>()

    private fun enrichBucketItemsFromRepository(
        bucketItems: List<ScreenshotItem>,
        extractMissingExif: Boolean = true
    ): List<ScreenshotItem> {
        if (bucketItems.isEmpty()) return bucketItems
        val indexedById = repository.items.value.associateBy { it.id }
        var exifReadsRemaining = 240
        return bucketItems.map { fresh ->
            val indexed = indexedById[fresh.id]
            val merged = if (indexed != null) {
                indexed.copy(
                    bucketId = indexed.bucketId ?: fresh.bucketId,
                    bucketName = indexed.bucketName ?: fresh.bucketName
                )
            } else {
                fresh
            }
            if (merged.isVideo || merged.isScreenshot || merged.hasCameraExif || merged.isSelfie) {
                merged
            } else {
                val cached = bucketExifCache[merged.id]
                val resolved = if (cached != null) {
                    cached
                } else if (extractMissingExif && exifReadsRemaining > 0) {
                    exifReadsRemaining--
                    repository.extractFastBucketExifSignals(merged).also { bucketExifCache[merged.id] = it }
                } else {
                    null
                }
                if (resolved != null && (resolved.isSelfie || resolved.hasCameraExif)) {
                    merged.copy(
                        isSelfie = merged.isSelfie || resolved.isSelfie,
                        hasCameraExif = merged.hasCameraExif || resolved.hasCameraExif
                    )
                } else {
                    merged
                }
            }
        }
    }

    suspend fun ensureImageAnalyzed(fallbackItem: ScreenshotItem) {
        val updated = repository.ensureImageAnalyzedNow(fallbackItem) ?: return
        val currentFolder = _selectedFolderImages.value
        if (currentFolder.any { it.id == updated.id }) {
            _selectedFolderImages.value = currentFolder.map { existing ->
                if (existing.id == updated.id) {
                    updated.copy(
                        bucketId = updated.bucketId ?: existing.bucketId,
                        bucketName = updated.bucketName ?: existing.bucketName
                    )
                } else existing
            }
        }
    }

    fun openDeviceFolder(bucket: DeviceFolderBucket) {
        _selectedFolderImages.value = emptyList()
        navigateTo(Screen.DeviceFolderDetail(bucket.bucketId, bucket.name))
        viewModelScope.launch(Dispatchers.IO) {
            val loaded = mediaBucketRepository.loadBucketImages(bucket.bucketId)
            _selectedFolderImages.value = enrichBucketItemsFromRepository(loaded)
        }
    }

    private val _forceInitialReady = MutableStateFlow(false)
    private var fastDeviceBucketsJob: Job? = null

    private fun refreshDeviceFoldersAndOpenBucket(includeVideos: Boolean = false) {
        fastDeviceBucketsJob?.cancel()
        fastDeviceBucketsJob = viewModelScope.launch(Dispatchers.IO) {
            val freshFolders = mediaBucketRepository.loadDeviceFolders()
            _deviceFolders.value = freshFolders
            if (includeVideos) {
                _videos.value = mediaBucketRepository.loadVideos()
            }
            val activeScreen = currentScreen.value
            if (activeScreen is Screen.DeviceFolderDetail) {
                val loaded = mediaBucketRepository.loadBucketImages(activeScreen.bucketId)
                _selectedFolderImages.value = enrichBucketItemsFromRepository(loaded)
            }
        }
    }

    private val recentMediaRepository = com.example.photo.data.RecentMediaRepository(
        context = application,
        scope = viewModelScope
    )

    val recentAllImages: StateFlow<List<ScreenshotItem>> = recentMediaRepository.recentImages
    val recentAllVideos: StateFlow<List<VideoMediaItem>> = recentMediaRepository.recentVideos

    // Declared strictly before init{} so combine(...) never observes null Flow fields at cold start
    val recycledItems: StateFlow<List<ScreenshotItem>> = repository.recycledItems

    private val _recentlyTrashedIds = MutableStateFlow<Set<Long>>(emptySet())
    val recentlyTrashedIds: StateFlow<Set<Long>> = _recentlyTrashedIds.asStateFlow()

    private val _lastSeenRecentImagesTopId = MutableStateFlow<Long?>(null)
    val hasUnseenRecentImages: StateFlow<Boolean> =
        combine(recentAllImages, _lastSeenRecentImagesTopId) { imgs, lastSeenId ->
            val latestId = imgs.firstOrNull()?.id ?: return@combine false
            lastSeenId != null && latestId != lastSeenId
        }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun markRecentImagesSeen() {
        _lastSeenRecentImagesTopId.value = recentAllImages.value.firstOrNull()?.id
    }

    init {
        recentMediaRepository.startObserving()
        viewModelScope.launch {
            combine(activeItems, hiddenItems, archivedItems, recycledItems, _recentlyTrashedIds) {
                active, hidden, archived, recycled, trashed ->
                recentMediaRepository.updateRoomSnapshot(
                    roomActiveImages = active,
                    hiddenItems = hidden,
                    archivedItems = archived,
                    recycledItems = recycled,
                    recentlyTrashedIds = trashed
                )
                if (_lastSeenRecentImagesTopId.value == null) {
                    recentMediaRepository.recentImages.value.firstOrNull()?.id?.let { topId ->
                        _lastSeenRecentImagesTopId.value = topId
                    }
                }
            }.collect {}
        }

        // Hard 1200ms fail-safe ceiling so native Splash Screen NEVER stays locked if storage or DB stalls
        viewModelScope.launch {
            kotlinx.coroutines.delay(1200L)
            _forceInitialReady.value = true
        }

        // Purge legacy loose smart-folder cache rows on startup using strict multi-signal DocumentClassifier
        viewModelScope.launch(Dispatchers.IO) {
            kotlinx.coroutines.delay(1500L)
            runCatching {
                com.example.photo.engine.performance.ReclassifyDocumentsWorker.enqueue(
                    context = getApplication(),
                    policy = androidx.work.ExistingWorkPolicy.REPLACE
                )
            }
        }

        // Start live bidirectional system MediaStore Recycle Bin & ghost-metadata observer
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                repository.trashSyncReconciler.startObserving()
                repository.reconcileSystemRecycleBinNow()
            }
        }

        // Instant zero-latency reactive listener for external MediaStore changes (Camera/WhatsApp/Downloads) & ON_RESUME
        viewModelScope.launch(Dispatchers.IO) {
            InstantMediaSyncEngine.syncEvents.collect { event ->
                refreshDeviceFoldersAndOpenBucket(includeVideos = event.refreshVideos)
                if ((event.upsertedCount > 0 || event.needsBackgroundReconcile) && !scanCoordinator.isScanActive) {
                    launch {
                        runCatching {
                            if (event.needsBackgroundReconcile) {
                                repository.syncLibraryDelta(includeNonScreenshots = true)
                            }
                            if (preferences.autoDetectScreenshots.value && event.upsertedCount > 0) {
                                repository.runIncrementalAutoIndex(
                                    includeNonScreenshots = true,
                                    analysisMode = preferences.analysisDepth.value
                                )
                            }
                            val allLocationCandidates = (activeItems.value + repository.getAllDevicePhotosForLocations())
                                .distinctBy { it.id }
                            _placeClusters.value = mediaBucketRepository.extractPlaceClusters(
                                items = allLocationCandidates,
                                scanLimit = 350,
                                geocoderRepo = repository.placeGeocoderRepository
                            )
                        }
                    }
                }
            }
        }

        // Hydrate Videos Hub instantly from SQLite video cache so UI never stalls while MediaStore refreshes
        viewModelScope.launch(Dispatchers.IO) {
            repository.activeVideos.collect { dbVideos ->
                if (_videos.value.isEmpty() && dbVideos.isNotEmpty()) {
                    _videos.value = dbVideos
                }
            }
        }

        // Keep "On this device" and open folder detail live whenever internal actions (delete/restore/import) mutate library
        viewModelScope.launch(Dispatchers.IO) {
            var initialized = false
            var prevCount = -1
            var prevTopId = -1L
            repository.items.collect { items ->
                val topId = items.firstOrNull()?.id ?: -1L
                if (!initialized) {
                    initialized = true
                    prevCount = items.size
                    prevTopId = topId
                    return@collect
                }
                if (items.size != prevCount || topId != prevTopId) {
                    prevCount = items.size
                    prevTopId = topId
                    refreshDeviceFoldersAndOpenBucket(includeVideos = false)
                }
            }
        }
    }

    // Atomic Home UI State for splash dismissal & zero-flash initial Home rendering
    val homeUiState: StateFlow<HomeUiState> =
        combine(
            _activeItemsSnapshot,
            categories,
            repository.hasCompletedInitialScan,
            repository.totalIndexedCount,
            _forceInitialReady
        ) { snapshot, cats, hasCompletedScan, totalCount, forcedReady ->
            HomeUiState(
                items = snapshot.items.filter { it.isScreenshot },
                categories = cats,
                isReady = snapshot.isReady || forcedReady,
                hasCompletedInitialScan = hasCompletedScan,
                totalIndexedCount = totalCount
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, HomeUiState())

    val isInitialReady: StateFlow<Boolean> =
        combine(homeUiState, _forceInitialReady) { state, forcedReady ->
            state.isReady || forcedReady
        }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    // Cold-start 6-Stage Animated Splash state (survives config changes; never re-triggers unless explicitly replayed)
    private val _splashOverlayVisible = MutableStateFlow(true)
    val splashOverlayVisible: StateFlow<Boolean> = _splashOverlayVisible.asStateFlow()

    private val _splashReplayToken = MutableStateFlow(0)
    val splashReplayToken: StateFlow<Int> = _splashReplayToken.asStateFlow()

    fun markSplashCompleted() {
        _splashOverlayVisible.value = false
    }

    fun replaySplashAnimation() {
        _splashReplayToken.value += 1
        _splashOverlayVisible.value = true
    }

    private data class SearchRequestParams(
        val query: String,
        val ocrEnabled: Boolean,
        val topicEnabled: Boolean,
        val filter: FilterCriteria,
        val sort: SortOrder
    )

    // Search UI State (300ms debounce + staged progress milestones + flatMapLatest cancellation on Dispatchers.IO)
    @OptIn(ExperimentalCoroutinesApi::class)
    val searchUiState: StateFlow<SearchUiState> =
        combine(
            _searchQuery,
            ocrSearchEnabled,
            topicSearchEnabled,
            _filterCriteria,
            _sortOrder
        ) { query, ocr, topic, filter, sort ->
            SearchRequestParams(query.trim(), ocr, topic, filter, sort)
        }
            .distinctUntilChanged()
            .flatMapLatest { params ->
                channelFlow {
                    if (params.query.isBlank() && !params.filter.isActive) {
                        send(SearchUiState(isSearching = false, searchProgress = 0))
                        return@channelFlow
                    }

                    // Show initial 12% loading state immediately during debounce so empty-state never flickers
                    send(SearchUiState(isSearching = true, searchProgress = 12))
                    kotlinx.coroutines.delay(300L)

                    val matches = withContext(Dispatchers.IO) {
                        val isScreenshotOnly = when (params.filter.imageType) {
                            ImageTypeFilter.SCREENSHOTS -> true
                            ImageTypeFilter.PHOTOS -> false
                            else -> null
                        }
                        val contentType = when (params.filter.imageType) {
                            ImageTypeFilter.CODE -> "Code"
                            ImageTypeFilter.DOCUMENTS -> "Document"
                            else -> params.filter.contentType
                        }
                        repository.searchImageMatches(
                            query = params.query,
                            ocrEnabled = params.ocrEnabled,
                            topicEnabled = params.topicEnabled,
                            categoryId = params.filter.categoryId,
                            collectionId = params.filter.collectionId,
                            contentType = contentType,
                            tag = params.filter.tag,
                            isScreenshotOnly = isScreenshotOnly,
                            onlyFavorites = params.filter.onlyFavorites,
                            startDate = params.filter.startDate,
                            endDate = params.filter.endDate,
                            sortOrder = params.sort,
                            onProgress = { pct ->
                                if (pct in 1..99) {
                                    trySend(SearchUiState(isSearching = true, searchProgress = pct))
                                }
                            }
                        )
                    }

                    send(
                        SearchUiState(
                            isSearching = false,
                            searchProgress = 100,
                            searchMatches = matches,
                            searchResults = matches.map { it.image }
                        )
                    )
                }
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, SearchUiState())

    private val _optimisticallyRemovedIds = MutableStateFlow<Set<Long>>(emptySet())

    val searchResultMatches: StateFlow<List<SearchMatch>> =
        combine(searchUiState, _optimisticallyRemovedIds, _recentlyTrashedIds) { uiState, removed, trashed ->
            val excluded = removed + trashed
            if (excluded.isEmpty()) uiState.searchMatches
            else uiState.searchMatches.filterNot { it.image.id in excluded }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val searchResults: StateFlow<List<ScreenshotItem>> =
        searchResultMatches.map { matches -> matches.map { it.image } }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val matchingSearchPeople: StateFlow<List<PersonCluster>> =
        combine(_searchQuery, personClusters, myFaceClusterId) { query, people, myFaceId ->
            com.example.photo.data.resolveSearchMatchingPeople(
                query = query,
                clusters = people,
                myFaceClusterId = myFaceId
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // Grounded query refinement suggestions computed strictly off Main thread
    @OptIn(ExperimentalCoroutinesApi::class)
    val queryRefinements: StateFlow<List<QueryRefinement>> =
        combine(_searchQuery, searchResultMatches) { query, matches -> query to matches }
            .flatMapLatest { (query, matches) ->
                flow {
                    val refinements = if (query.isNotBlank() && matches.isNotEmpty()) {
                        repository.getQueryRefinements(query, matches)
                    } else {
                        emptyList()
                    }
                    emit(refinements)
                }.flowOn(Dispatchers.IO)
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val navigationDebounceGuard = com.example.photo.navigation.NavigationDebounceGuard()

    // Navigation Methods
    fun navigateTo(screen: Screen) {
        if (screen is Screen.TabScreen) {
            switchTab(screen.tab)
            return
        }
        val current = _backStack.value
        if (current.lastOrNull() == screen) return
        if (!navigationDebounceGuard.shouldAllowNavigation(screen)) return
        _backStack.value = current + screen
        if (screen is Screen.DeviceFolders) {
            refreshDeviceFoldersAndOpenBucket(includeVideos = true)
            InstantMediaSyncEngine.requestSync(debounceMs = 0L, isVideo = true, isResumeSweep = false)
        } else if (screen is Screen.Videos || screen is Screen.VideoFolderDetail) {
            refreshDeviceFoldersAndOpenBucket(includeVideos = true)
            InstantMediaSyncEngine.requestSync(debounceMs = 0L, isVideo = true, isResumeSweep = false)
        }
    }

    fun replaceCurrentScreen(screen: Screen) {
        val current = _backStack.value
        if (current.isNotEmpty()) {
            _backStack.value = current.dropLast(1) + screen
        } else {
            _backStack.value = listOf(screen)
        }
    }

    fun restoreBackStack(screens: List<Screen>) {
        if (screens.isNotEmpty()) {
            _backStack.value = screens
        }
    }

    fun restoreStealthRoute(route: String?) {
        when (route) {
            com.example.photo.engine.security.RecentsStealthController.ROUTE_PRIVACY_SETTINGS -> {
                _backStack.value = listOf(
                    Screen.TabScreen(MainTab.HOME),
                    Screen.Settings,
                    Screen.SettingsSectionDetail("privacy")
                )
            }
            com.example.photo.engine.security.RecentsStealthController.ROUTE_HIDDEN_FOLDERS -> {
                _backStack.value = listOf(
                    Screen.TabScreen(MainTab.HOME),
                    Screen.Settings,
                    Screen.SettingsSectionDetail("privacy"),
                    Screen.HiddenFolders
                )
            }
            com.example.photo.engine.security.RecentsStealthController.ROUTE_HIDDEN_PHOTOS -> {
                _backStack.value = listOf(
                    Screen.TabScreen(MainTab.HOME),
                    Screen.Settings,
                    Screen.SettingsSectionDetail("privacy"),
                    Screen.HiddenPhotos
                )
            }
            com.example.photo.engine.security.RecentsStealthController.ROUTE_HIDDEN_VIDEOS -> {
                _backStack.value = listOf(
                    Screen.TabScreen(MainTab.HOME),
                    Screen.Settings,
                    Screen.SettingsSectionDetail("privacy"),
                    Screen.HiddenVideos
                )
            }
        }
    }

    private val _searchFocusTrigger = MutableStateFlow(0L)
    val searchFocusTrigger: StateFlow<Long> = _searchFocusTrigger.asStateFlow()

    fun triggerSearchKeyboardFocus() {
        _searchFocusTrigger.value = SearchFocusTriggerLogic.nextTriggerTimestamp(_searchFocusTrigger.value)
    }

    fun onSearchTabDoubleTap() {
        switchTab(MainTab.SEARCH)
        triggerSearchKeyboardFocus()
    }

    fun switchTab(tab: MainTab) {
        clearSelection()
        val current = _backStack.value
        if (current.lastOrNull() == Screen.TabScreen(tab)) return

        _backStack.value = if (tab == MainTab.HOME) {
            listOf(Screen.TabScreen(MainTab.HOME))
        } else {
            listOf(Screen.TabScreen(MainTab.HOME), Screen.TabScreen(tab))
        }
    }

    fun openCategoryFromNotification(categoryId: String) {
        if (categoryId.isBlank()) return
        clearSelection()
        dismissActivityBanner()
        _backStack.value = listOf(
            Screen.TabScreen(MainTab.HOME),
            Screen.TabScreen(MainTab.CATEGORIES),
            Screen.CategoryDetail(categoryId)
        )
    }

    fun openRecentlyAddedFromNotification() {
        clearSelection()
        dismissActivityBanner()
        _filterCriteria.value = FilterCriteria()
        _sortOrder.value = SortOrder.RECENTLY_ADDED
        _backStack.value = listOf(
            Screen.TabScreen(MainTab.HOME),
            Screen.Library
        )
    }

    fun openNotificationFromSystemTap(notificationId: Long, targetRoute: String?) {
        openNotification(
            NotificationEntity(
                id = notificationId,
                title = "",
                message = "",
                targetRoute = targetRoute
            )
        )
    }

    fun openNotification(notification: NotificationEntity) {
        clearSelection()
        repository.markNotificationRead(notification.id)
        repository.dismissActivityBanner()
        val route = notification.targetRoute.orEmpty()
        when {
            route.startsWith("category:") -> {
                val categoryId = route.removePrefix("category:")
                if (categoryId.isNotBlank()) {
                    openCategoryFromNotification(categoryId)
                } else {
                    openRecentlyAddedFromNotification()
                }
            }
            route.startsWith("viewer:") -> {
                val itemId = route.removePrefix("viewer:").toLongOrNull()
                if (itemId != null && repository.items.value.any { it.id == itemId }) {
                    openViewer(itemId, repository.items.value)
                } else {
                    openRecentlyAddedFromNotification()
                }
            }
            route.startsWith("moment:") -> {
                val momentKey = route.removePrefix("moment:")
                val matchedCurated = curatedMoments.value.find { it.clusterKey == momentKey }
                val matchedHighlight = moments.value.find { it.id == momentKey }
                when {
                    matchedCurated != null -> {
                        _backStack.value = listOf(
                            Screen.TabScreen(MainTab.HOME),
                            Screen.Moments,
                            Screen.MomentDetail(
                                momentId = "db:${matchedCurated.momentId}",
                                title = matchedCurated.customTitle?.takeIf { it.isNotBlank() } ?: matchedCurated.dateLabel
                            )
                        )
                    }
                    matchedHighlight != null -> {
                        _backStack.value = listOf(
                            Screen.TabScreen(MainTab.HOME),
                            Screen.Moments,
                            Screen.MomentDetail(matchedHighlight.id, matchedHighlight.title)
                        )
                    }
                    else -> {
                        _backStack.value = listOf(Screen.TabScreen(MainTab.HOME), Screen.Moments)
                    }
                }
            }
            route == "moments" -> {
                _backStack.value = listOf(Screen.TabScreen(MainTab.HOME), Screen.Moments)
            }
            route.startsWith("collection:") -> {
                val colId = route.removePrefix("collection:")
                if (colId.isNotBlank()) {
                    _backStack.value = listOf(
                        Screen.TabScreen(MainTab.HOME),
                        Screen.TabScreen(MainTab.COLLECTIONS),
                        Screen.CollectionDetail(colId)
                    )
                } else {
                    switchTab(MainTab.COLLECTIONS)
                }
            }
            route == "duplicates" -> {
                _backStack.value = listOf(Screen.TabScreen(MainTab.HOME), Screen.Duplicates)
            }
            route == "failed" -> {
                _backStack.value = listOf(Screen.TabScreen(MainTab.HOME), Screen.FailedImages)
            }
            route == "people" -> {
                _backStack.value = listOf(Screen.TabScreen(MainTab.HOME), Screen.AllPeople)
            }
            route == "photos" -> {
                switchTab(MainTab.PHOTOS)
            }
            route == "collections" -> {
                switchTab(MainTab.COLLECTIONS)
            }
            route == "albums" -> {
                _backStack.value = listOf(Screen.TabScreen(MainTab.HOME), Screen.Albums)
            }
            route == "archive" -> {
                _backStack.value = listOf(Screen.TabScreen(MainTab.HOME), Screen.Archive)
            }
            route == "recycle_bin" -> {
                _backStack.value = listOf(Screen.TabScreen(MainTab.HOME), Screen.RecycleBin)
            }
            route == "hidden" -> {
                if (!isVaultTargetLocked(VaultLockTarget.PHOTOS)) {
                    _backStack.value = listOf(Screen.TabScreen(MainTab.HOME), Screen.HiddenPhotos)
                } else {
                    switchTab(MainTab.COLLECTIONS)
                }
            }
            route == "backup" -> {
                _backStack.value = listOf(Screen.TabScreen(MainTab.HOME), Screen.BackupRestore)
            }
            route == "documents" -> {
                _backStack.value = listOf(
                    Screen.TabScreen(MainTab.HOME),
                    Screen.CollectionsSeeAll("documents")
                )
            }
            route == "update" -> {
                openUpdateDialogAndCheck()
            }
            route == "library" -> {
                openRecentlyAddedFromNotification()
            }
            route.isBlank() || route == "notifications" -> {
                navigateTo(Screen.Notifications)
            }
            else -> {
                openRecentlyAddedFromNotification()
            }
        }
    }

    fun navigateBack(): Boolean {
        navigationDebounceGuard.reset()
        val current = _backStack.value
        return if (current.size > 1) {
            clearSelection()
            val popped = current.lastOrNull()
            val remaining = current.dropLast(1)
            if (popped is Screen.Viewer && popped.contextKey != null && remaining.none { it is Screen.Viewer && it.contextKey == popped.contextKey }) {
                viewerContexts.remove(popped.contextKey)
            }
            _backStack.value = remaining
            true
        } else if (current.firstOrNull() != Screen.TabScreen(MainTab.HOME)) {
            clearSelection()
            viewerContexts.clear()
            _backStack.value = listOf(Screen.TabScreen(MainTab.HOME))
            true
        } else {
            false
        }
    }

    // Selection Handling
    fun toggleItemSelection(id: Long) {
        val current = _selectedItemIds.value
        _selectedItemIds.value = if (id in current) current - id else current + id
    }

    fun selectAll(items: List<ScreenshotItem>) {
        val allIds = items.map { it.id }.toSet()
        _selectedItemIds.value = if (_selectedItemIds.value.size == allIds.size) emptySet() else allIds
    }

    fun clearSelection() {
        _selectedItemIds.value = emptySet()
    }

    fun setSelection(ids: Set<Long>) {
        _selectedItemIds.value = ids
    }

    fun hideImages(ids: Set<Long>) {
        if (ids.isEmpty()) return
        clearSelection()
        viewModelScope.launch(Dispatchers.IO) {
            val result = repository.hideImages(ids)
            _videos.value = mediaBucketRepository.loadVideos()
            emitVaultDeleteConsentIfNeeded(result.urisNeedingDeleteConsent)
        }
    }

    fun hideVideos(videosToHide: List<VideoMediaItem>, onDone: (Int) -> Unit = {}) {
        if (videosToHide.isEmpty()) return
        clearSelection()
        viewModelScope.launch(Dispatchers.IO) {
            val result = repository.hideVideos(videosToHide)
            _videos.value = mediaBucketRepository.loadVideos()
            emitVaultDeleteConsentIfNeeded(result.urisNeedingDeleteConsent)
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                onDone(result.successCount)
            }
        }
    }

    fun hideVideoFromPlayer(
        uriString: String,
        title: String,
        filePath: String,
        durationMs: Long,
        sizeBytes: Long,
        onHidden: (Long?) -> Unit = {}
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val (videoId, result) = repository.hideVideoByDetails(
                uriString = uriString,
                title = title,
                filePath = filePath,
                durationMs = durationMs,
                sizeBytes = sizeBytes
            )
            _videos.value = mediaBucketRepository.loadVideos()
            emitVaultDeleteConsentIfNeeded(result.urisNeedingDeleteConsent)
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                onHidden(if (result.successCount > 0) videoId else null)
            }
        }
    }

    private fun emitVaultDeleteConsentIfNeeded(urisNeedingConsent: List<android.net.Uri>) {
        if (urisNeedingConsent.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val pi = MediaStore.createDeleteRequest(
                    getApplication<Application>().contentResolver,
                    urisNeedingConsent
                )
                pendingConsentAction = PendingConsentAction.VaultDelete(urisNeedingConsent)
                _intentSenderRequest.tryEmit(IntentSenderRequest.Builder(pi.intentSender).build())
            } catch (e: Exception) {
                android.util.Log.w("MainViewModel", "Could not request delete consent for vault originals", e)
            }
        }
    }

    fun unhideImages(ids: Set<Long>) {
        if (ids.isEmpty()) return
        clearSelection()
        viewModelScope.launch(Dispatchers.IO) {
            repository.unhideImages(ids)
            _videos.value = mediaBucketRepository.loadVideos()
        }
    }

    fun hideCategories(categoryIds: List<String>) {
        if (categoryIds.isEmpty()) return
        clearSelection()
        viewModelScope.launch(Dispatchers.IO) {
            val result = repository.hideCategories(categoryIds)
            if (result.urisNeedingDeleteConsent.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                try {
                    val pi = MediaStore.createDeleteRequest(
                        getApplication<Application>().contentResolver,
                        result.urisNeedingDeleteConsent
                    )
                    pendingConsentAction = PendingConsentAction.VaultDelete(result.urisNeedingDeleteConsent)
                    _intentSenderRequest.tryEmit(IntentSenderRequest.Builder(pi.intentSender).build())
                } catch (e: Exception) {
                    android.util.Log.w("MainViewModel", "Could not request delete consent for vault category originals", e)
                }
            }
        }
    }

    fun unhideCategories(categoryIds: List<String>) {
        if (categoryIds.isEmpty()) return
        clearSelection()
        viewModelScope.launch(Dispatchers.IO) {
            repository.unhideCategories(categoryIds)
        }
    }

    fun hideCategory(categoryId: String) {
        hideCategories(listOf(categoryId))
    }

    fun unhideCategory(categoryId: String) {
        unhideCategories(listOf(categoryId))
    }

    fun hideCollections(collectionIds: List<String>) {
        if (collectionIds.isEmpty()) return
        clearSelection()
        viewModelScope.launch(Dispatchers.IO) {
            val result = repository.hideCollections(collectionIds)
            if (result.urisNeedingDeleteConsent.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                try {
                    val pi = MediaStore.createDeleteRequest(
                        getApplication<Application>().contentResolver,
                        result.urisNeedingDeleteConsent
                    )
                    pendingConsentAction = PendingConsentAction.VaultDelete(result.urisNeedingDeleteConsent)
                    _intentSenderRequest.tryEmit(IntentSenderRequest.Builder(pi.intentSender).build())
                } catch (e: Exception) {
                    android.util.Log.w("MainViewModel", "Could not request delete consent for vault collection originals", e)
                }
            }
        }
    }

    fun unhideCollections(collectionIds: List<String>) {
        if (collectionIds.isEmpty()) return
        clearSelection()
        viewModelScope.launch(Dispatchers.IO) {
            repository.unhideCollections(collectionIds)
        }
    }

    fun hideCollection(collectionId: String) {
        hideCollections(listOf(collectionId))
    }

    fun unhideCollection(collectionId: String) {
        unhideCollections(listOf(collectionId))
    }

    // Data Operations
    fun toggleFavorite(id: Long) {
        repository.toggleFavorite(id)
    }

    fun setFavorite(id: Long, favorite: Boolean) {
        repository.setFavorite(id, favorite)
    }

    fun favoriteSelectedItems() {
        val ids = _selectedItemIds.value
        ids.forEach { repository.setFavorite(it, true) }
        clearSelection()
    }

    // Category and Tag operations
    fun assignCategory(ids: Set<Long>, categoryId: String?) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.assignCategory(ids, categoryId)
        }
    }

    fun removeCategoryFromImages(ids: Set<Long>, categoryId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.removeCategoryFromImages(ids, categoryId)
        }
    }

    fun addCategoryToImages(ids: Set<Long>, categoryId: String, isPrimary: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.addCategoryToImages(ids, categoryId, isPrimary)
        }
    }

    fun createAndAssignCategory(ids: Set<Long>, categoryName: String): CategoryItem {
        return repository.createAndAssignCategory(ids, categoryName)
    }

    fun mergeCategories(sourceIds: Set<String>, targetId: String?, newFolderName: String? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            val resolvedTargetId = if (!newFolderName.isNullOrBlank()) {
                val trimmed = newFolderName.trim()
                val existing = repository.categories.value.find { it.name.equals(trimmed, ignoreCase = true) }
                existing?.id ?: repository.createCategory(trimmed).id
            } else {
                targetId
            }
            if (resolvedTargetId != null) {
                sourceIds.filter { it != resolvedTargetId }.forEach { sourceId ->
                    repository.mergeCategories(sourceId, resolvedTargetId)
                }
            }
        }
    }

    fun updateItemTags(id: Long, tags: List<String>) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateItemTags(id, tags)
        }
    }

    fun addTagsToImages(ids: Set<Long>, tags: List<String>) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.addTagsToImages(ids, tags)
        }
    }

    fun removeTagFromImages(ids: Set<Long>, tag: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.removeTagFromImages(ids, tag)
        }
    }

    fun getAllExistingTags(): List<String> {
        return repository.getAllExistingTags()
    }

    // Collection Operations
    fun addToCollection(ids: Set<Long>, collectionId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.addToCollection(ids, collectionId)
        }
    }

    fun createCollectionWithItems(name: String, description: String = "", initialIds: Set<Long> = emptySet()) {
        viewModelScope.launch(Dispatchers.IO) {
            val col = repository.createCollection(name, description)
            if (initialIds.isNotEmpty()) {
                repository.addToCollection(initialIds, col.id)
            }
        }
    }

    suspend fun syncNewMoodAlbum(albumName: String, savedDisplayNames: Set<String>) {
        repository.syncLibraryDelta(includeNonScreenshots = true)
        val matchedIds = repository.items.value
            .filter { it.filename in savedDisplayNames || it.originalDisplayName in savedDisplayNames }
            .map { it.id }
            .toSet()
        val col = repository.createCollection(albumName, "Moods styled album")
        if (matchedIds.isNotEmpty()) {
            repository.addToCollection(matchedIds, col.id)
        }
        repository.runIncrementalAutoIndex(
            includeNonScreenshots = true,
            analysisMode = preferences.analysisDepth.value
        )
        refreshCollectionsHubMedia()
        if (matchedIds.isNotEmpty()) {
            notifyCreativeExportSaved(
                title = "Mood album '$albumName' created",
                message = "${matchedIds.size} styled photo${if (matchedIds.size == 1) "" else "s"} saved",
                targetRoute = "collection:${col.id}"
            )
        }
    }

    suspend fun importFromExternalUris(uris: List<Uri>): ImportMediaSummary {
        val summary = MediaCreationEngine.importDocumentsFromUris(getApplication(), uris)
        if (summary.importedImages > 0) {
            repository.runIncrementalAutoIndex(
                includeNonScreenshots = true,
                analysisMode = preferences.analysisDepth.value
            )
        }
        refreshCollectionsHubMedia()
        return summary
    }

    suspend fun importFromGooglePhotosUris(uris: List<Uri>): ImportMediaSummary {
        if (uris.isEmpty()) return ImportMediaSummary(0, 0, 0)
        repository.userPreferencesRepository.setGooglePhotosConnected(true)
        _googlePhotosImportMessage.value = "Importing ${uris.size} photo${if (uris.size == 1) "" else "s"} from Google Photos..."
        return try {
            val summary = MediaCreationEngine.importDocumentsFromUris(
                context = getApplication(),
                uris = uris,
                targetSubFolder = "GooglePhotos"
            )
            if (summary.importedImages > 0) {
                repository.syncLibraryDelta(includeNonScreenshots = true)
                val savedNames = summary.savedDisplayNames.toSet()
                val matchedIds = repository.items.value
                    .filter {
                        it.filename in savedNames ||
                            it.originalDisplayName in savedNames ||
                            it.originalRelativePath.orEmpty().contains("Glimpse/GooglePhotos", ignoreCase = true) ||
                            it.filePath.contains("Glimpse/GooglePhotos", ignoreCase = true)
                    }
                    .map { it.id }
                    .toSet()
                if (matchedIds.isNotEmpty()) {
                    val col = repository.collections.value.find {
                        it.name.equals(GooglePhotosBridge.IMPORT_ALBUM_NAME, ignoreCase = true) && !it.isHidden
                    } ?: repository.createCollection(
                        name = GooglePhotosBridge.IMPORT_ALBUM_NAME,
                        description = "Cloud photos & memories imported via Google Photos",
                        emitNotification = false
                    )
                    repository.addToCollection(matchedIds, col.id)
                    repository.addTagsToImages(matchedIds, listOf("Google Photos"))
                }
                repository.runIncrementalAutoIndex(
                    includeNonScreenshots = true,
                    analysisMode = preferences.analysisDepth.value
                )
                repository.logActivityNotification(
                    title = "Imported ${summary.importedImages} photo${if (summary.importedImages == 1) "" else "s"} from Google Photos",
                    message = "Added to ${GooglePhotosBridge.IMPORT_ALBUM_NAME} album",
                    type = NotificationType.CLOUD_IMPORT,
                    targetRoute = "photos",
                    itemCount = summary.importedImages
                )
            }
            refreshCollectionsHubMedia()
            summary
        } finally {
            _googlePhotosImportMessage.value = null
        }
    }

    fun moveImagesToCollection(ids: Set<Long>, sourceCollectionId: String?, targetCollectionId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.moveImagesToCollection(ids, sourceCollectionId, targetCollectionId)
        }
    }

    fun removeFromCollection(ids: Set<Long>, collectionId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.removeFromCollection(ids, collectionId)
        }
    }

    fun mergeCollections(sourceIds: Set<String>, targetId: String?, newFolderName: String? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            val resolvedTargetId = if (!newFolderName.isNullOrBlank()) {
                val trimmed = newFolderName.trim()
                val existing = repository.collections.value.find { !it.isAuto && it.name.equals(trimmed, ignoreCase = true) }
                existing?.id ?: repository.createCollection(trimmed).id
            } else {
                targetId
            }
            if (resolvedTargetId != null) {
                sourceIds.filter { it != resolvedTargetId }.forEach { sourceId ->
                    repository.mergeCollections(sourceId, resolvedTargetId)
                }
            }
        }
    }

    // Scoped Storage consent coordination
    sealed class PendingConsentAction {
        data class Trash(val ids: Set<Long>) : PendingConsentAction()
        data class Restore(val ids: Set<Long>) : PendingConsentAction()
        data class Delete(val ids: Set<Long>) : PendingConsentAction()
        data class VaultDelete(val uris: List<Uri>) : PendingConsentAction()
        data class VideoDelete(val uris: List<Uri>) : PendingConsentAction()
        data class BatchDateWrite(
            val items: List<ScreenshotItem>,
            val mode: BatchDateEditMode,
            val exactEpochMs: Long,
            val shiftOffsetMs: Long
        ) : PendingConsentAction()
        data class BatchLocationWrite(
            val items: List<ScreenshotItem>,
            val locationName: String?,
            val latLng: Pair<Double, Double>?
        ) : PendingConsentAction()
    }

    private var pendingConsentAction: PendingConsentAction? = null

    private val _intentSenderRequest = MutableSharedFlow<IntentSenderRequest>(extraBufferCapacity = 1)
    val intentSenderRequest: SharedFlow<IntentSenderRequest> = _intentSenderRequest.asSharedFlow()

    fun onConsentResult(granted: Boolean) {
        val action = pendingConsentAction
        pendingConsentAction = null
        if (!granted || action == null) return

        when (action) {
            is PendingConsentAction.Trash -> {
                _recentlyTrashedIds.value = _recentlyTrashedIds.value + action.ids
                _optimisticallyRemovedIds.value = _optimisticallyRemovedIds.value + action.ids
                repository.moveToRecycleBin(action.ids)
                clearSelection()
                viewModelScope.launch(Dispatchers.IO) {
                    val videoIds = _videos.value.map { it.id }.toSet()
                    if (action.ids.any { it in videoIds }) {
                        refreshCollectionsHubMedia()
                    }
                    reconcileSystemRecycleBinNow()
                }
            }
            is PendingConsentAction.Restore -> {
                _recentlyTrashedIds.value = _recentlyTrashedIds.value - action.ids
                _optimisticallyRemovedIds.value = _optimisticallyRemovedIds.value - action.ids
                viewModelScope.launch(Dispatchers.IO) {
                    repository.restoreFromRecycleBin(action.ids)
                    reconcileSystemRecycleBinNow()
                }
            }
            is PendingConsentAction.Delete -> {
                _optimisticallyRemovedIds.value = _optimisticallyRemovedIds.value + action.ids
                repository.permanentlyDelete(action.ids)
                clearSelection()
                reconcileSystemRecycleBinNow()
            }
            is PendingConsentAction.VaultDelete -> {
                repository.hiddenVaultManager.deleteOriginals(action.uris)
                repository.reloadItemsAndRecycleBin()
            }
            is PendingConsentAction.VideoDelete -> {
                refreshCollectionsHubMedia()
            }
            is PendingConsentAction.BatchDateWrite -> {
                viewModelScope.launch(Dispatchers.IO) {
                    val res = BatchMetadataEngine.applyBatchDateTime(
                        context = getApplication(),
                        items = action.items,
                        mode = action.mode,
                        exactEpochMs = action.exactEpochMs,
                        shiftOffsetMs = action.shiftOffsetMs
                    )
                    if (res.computedTimestamps.isNotEmpty()) {
                        repository.updateImagesTimestamp(res.computedTimestamps)
                    }
                }
            }
            is PendingConsentAction.BatchLocationWrite -> {
                viewModelScope.launch(Dispatchers.IO) {
                    BatchMetadataEngine.applyBatchLocation(
                        context = getApplication(),
                        items = action.items,
                        latLng = action.latLng,
                        clearGpsWhenNull = action.locationName.isNullOrBlank()
                    )
                    val ids = action.items.map { it.id }.toSet()
                    repository.setImagesLocation(ids, action.locationName)
                    _placeClusters.value = mediaBucketRepository.extractPlaceClusters(activeItems.value)
                }
            }
        }
    }

    fun deleteVideos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val app = getApplication<Application>()
        val videoIds = uris.mapNotNull { runCatching { ContentUris.parseId(it) }.getOrNull() }.toSet()
        // Move videos to Recycle Bin (soft delete / MediaStore trash) instead of permanent delete.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (com.example.photo.engine.storage.MediaStorageManager.canInstantManageMedia(app)) {
                viewModelScope.launch(Dispatchers.IO) {
                    val trashedDirect = com.example.photo.engine.storage.MediaStorageManager.trashMediaDirectlyIfPermitted(
                        context = app,
                        uris = uris,
                        isTrashed = true
                    )
                    if (trashedDirect) {
                        if (videoIds.isNotEmpty()) {
                            _recentlyTrashedIds.value = _recentlyTrashedIds.value + videoIds
                            repository.moveToRecycleBin(videoIds)
                        }
                        refreshCollectionsHubMedia()
                        reconcileSystemRecycleBinNow()
                    } else {
                        runCatching {
                            val pi = MediaStore.createTrashRequest(app.contentResolver, uris, true)
                            pendingConsentAction = PendingConsentAction.Trash(videoIds)
                            _intentSenderRequest.tryEmit(IntentSenderRequest.Builder(pi.intentSender).build())
                        }
                    }
                }
                return
            }
            val requested = runCatching {
                val pi = MediaStore.createTrashRequest(app.contentResolver, uris, true)
                pendingConsentAction = PendingConsentAction.Trash(videoIds)
                _intentSenderRequest.tryEmit(IntentSenderRequest.Builder(pi.intentSender).build())
                true
            }.getOrDefault(false)
            if (requested) return
        }
        viewModelScope.launch(Dispatchers.IO) {
            if (videoIds.isNotEmpty()) {
                _recentlyTrashedIds.value = _recentlyTrashedIds.value + videoIds
                repository.moveToRecycleBin(videoIds)
            }
            refreshCollectionsHubMedia()
            reconcileSystemRecycleBinNow()
        }
    }

    fun moveSelectedToRecycleBin() {
        val ids = _selectedItemIds.value
        if (ids.isEmpty()) return
        moveToRecycleBin(ids)
    }

    fun moveToRecycleBin(id: Long) {
        moveToRecycleBin(setOf(id))
    }

    fun moveToRecycleBin(ids: Set<Long>) {
        if (ids.isEmpty()) return
        val app = getApplication<Application>()
        val videoIdSet = _videos.value.map { it.id }.toSet()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            !com.example.photo.engine.storage.MediaStorageManager.canInstantManageMedia(app)
        ) {
            viewModelScope.launch(Dispatchers.IO) {
                val uris = ids.map { id ->
                    val baseUri = if (id in videoIdSet) {
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                    } else {
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                    }
                    ContentUris.withAppendedId(baseUri, id)
                }
                val sentConsent = runCatching {
                    val pi = MediaStore.createTrashRequest(app.contentResolver, uris, true)
                    pendingConsentAction = PendingConsentAction.Trash(ids)
                    _intentSenderRequest.tryEmit(IntentSenderRequest.Builder(pi.intentSender).build())
                    true
                }.getOrDefault(false)
                if (!sentConsent) {
                    _recentlyTrashedIds.value = _recentlyTrashedIds.value + ids
                    _optimisticallyRemovedIds.value = _optimisticallyRemovedIds.value + ids
                    repository.moveToRecycleBin(ids)
                    clearSelection()
                }
            }
            return
        }

        // Optimistic immediate UI/Search removal (<1ms) so LazyVerticalGrid animates on next frame
        _recentlyTrashedIds.value = _recentlyTrashedIds.value + ids
        _optimisticallyRemovedIds.value = _optimisticallyRemovedIds.value + ids
        repository.applyOptimisticMoveToRecycleBin(ids)
        clearSelection()

        viewModelScope.launch(Dispatchers.IO) {
            repository.moveToRecycleBin(ids)
            val uris = ids.map { id ->
                val baseUri = if (id in videoIdSet) {
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                } else {
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                }
                ContentUris.withAppendedId(baseUri, id)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                com.example.photo.engine.storage.MediaStorageManager.canInstantManageMedia(app)
            ) {
                val trashedOk = com.example.photo.engine.storage.MediaStorageManager.trashMediaDirectlyIfPermitted(
                    app,
                    uris,
                    isTrashed = true
                )
                if (!trashedOk) {
                    runCatching {
                        val pi = MediaStore.createTrashRequest(app.contentResolver, uris, true)
                        pendingConsentAction = PendingConsentAction.Trash(ids)
                        _intentSenderRequest.tryEmit(IntentSenderRequest.Builder(pi.intentSender).build())
                    }
                }
            }
        }
    }

    fun reconcileSystemRecycleBinNow() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { repository.reconcileSystemRecycleBinNow() }
        }
    }

    private fun resolveMediaStoreUrisForIds(ids: Set<Long>): List<Uri> {
        val videoIdSet = buildSet {
            videos.value.forEach { add(it.id) }
            recycledItems.value.filter { it.isVideo }.forEach { add(it.id) }
            allItems.value.filter { it.isVideo }.forEach { add(it.id) }
        }
        val recycledUriById = recycledItems.value.associate { it.id to it.uri }
        return ids.map { id ->
            recycledUriById[id]?.takeIf { it.scheme == "content" } ?: ContentUris.withAppendedId(
                if (id in videoIdSet) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                id
            )
        }
    }

    fun restoreFromRecycleBin(id: Long) {
        restoreFromRecycleBin(setOf(id))
    }

    fun restoreFromRecycleBin(ids: Set<Long>) {
        if (ids.isEmpty()) return
        _recentlyTrashedIds.value = _recentlyTrashedIds.value - ids
        _optimisticallyRemovedIds.value = _optimisticallyRemovedIds.value - ids
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val uris = resolveMediaStoreUrisForIds(ids)
                if (com.example.photo.engine.storage.MediaStorageManager.canInstantManageMedia(app) &&
                    com.example.photo.engine.storage.MediaStorageManager.trashMediaDirectlyIfPermitted(app, uris, isTrashed = false)
                ) {
                    repository.restoreFromRecycleBin(ids)
                    reconcileSystemRecycleBinNow()
                    return@launch
                }
                val requested = runCatching {
                    val pi = MediaStore.createTrashRequest(app.contentResolver, uris, false)
                    pendingConsentAction = PendingConsentAction.Restore(ids)
                    _intentSenderRequest.tryEmit(IntentSenderRequest.Builder(pi.intentSender).build())
                    true
                }.getOrDefault(false)
                if (requested) return@launch
            }
            repository.restoreFromRecycleBin(ids)
        }
    }

    fun permanentlyDelete(id: Long) {
        permanentlyDelete(setOf(id))
    }

    fun permanentlyDelete(ids: Set<Long>) {
        if (ids.isEmpty()) return
        val app = getApplication<Application>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            !com.example.photo.engine.storage.MediaStorageManager.canInstantManageMedia(app)
        ) {
            viewModelScope.launch(Dispatchers.IO) {
                val uris = resolveMediaStoreUrisForIds(ids)
                val requested = runCatching {
                    val pi = MediaStore.createDeleteRequest(app.contentResolver, uris)
                    pendingConsentAction = PendingConsentAction.Delete(ids)
                    _intentSenderRequest.tryEmit(IntentSenderRequest.Builder(pi.intentSender).build())
                    true
                }.getOrDefault(false)
                if (!requested) {
                    _optimisticallyRemovedIds.value = _optimisticallyRemovedIds.value + ids
                    repository.permanentlyDelete(ids)
                    clearSelection()
                }
            }
            return
        }

        // Capture URIs & paths BEFORE optimistic removal / Room deletion so MediaStore & disk deletion always have valid targets.
        val preDeletePaths = (allItems.value + recycledItems.value + hiddenItems.value)
            .filter { it.id in ids }
            .mapNotNull { it.filePath.takeIf(String::isNotBlank) }
            .distinct()
        clearSelection()
        viewModelScope.launch(Dispatchers.IO) {
            val preDeleteUris = resolveMediaStoreUrisForIds(ids)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                com.example.photo.engine.storage.MediaStorageManager.canInstantManageMedia(app)
            ) {
                val deleted = com.example.photo.engine.storage.MediaStorageManager.deleteMediaDirectlyIfPermitted(
                    app,
                    preDeleteUris,
                    preDeletePaths
                )
                if (deleted) {
                    _optimisticallyRemovedIds.value = _optimisticallyRemovedIds.value + ids
                    repository.applyOptimisticPermanentDelete(ids)
                    repository.permanentlyDelete(ids)
                    reconcileSystemRecycleBinNow()
                } else {
                    runCatching {
                        val pi = MediaStore.createDeleteRequest(app.contentResolver, preDeleteUris)
                        pendingConsentAction = PendingConsentAction.Delete(ids)
                        _intentSenderRequest.tryEmit(IntentSenderRequest.Builder(pi.intentSender).build())
                    }
                }
            } else {
                _optimisticallyRemovedIds.value = _optimisticallyRemovedIds.value + ids
                repository.applyOptimisticPermanentDelete(ids)
                repository.permanentlyDelete(ids)
                reconcileSystemRecycleBinNow()
            }
        }
    }

    fun emptyRecycleBin() {
        val recycledIds = recycledItems.value.map { it.id }.toSet()
        if (recycledIds.isEmpty()) return
        permanentlyDelete(recycledIds)
    }

    fun archiveImages(ids: Set<Long>) {
        if (ids.isEmpty()) return
        repository.setImagesArchived(ids, true)
        clearSelection()
    }

    fun unarchiveImages(ids: Set<Long>) {
        if (ids.isEmpty()) return
        repository.setImagesArchived(ids, false)
        clearSelection()
    }

    fun setImagesLocation(ids: Set<Long>, locationName: String?) {
        if (ids.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            repository.setImagesLocation(ids, locationName)
            _placeClusters.value = mediaBucketRepository.extractPlaceClusters(activeItems.value)
        }
        clearSelection()
    }

    fun batchEditDateTime(
        items: List<ScreenshotItem>,
        mode: BatchDateEditMode,
        exactEpochMs: Long,
        shiftOffsetMs: Long
    ) {
        if (items.isEmpty()) return
        clearSelection()
        viewModelScope.launch(Dispatchers.IO) {
            val result = BatchMetadataEngine.applyBatchDateTime(
                context = getApplication(),
                items = items,
                mode = mode,
                exactEpochMs = exactEpochMs,
                shiftOffsetMs = shiftOffsetMs
            )
            if (result.computedTimestamps.isNotEmpty()) {
                repository.updateImagesTimestamp(result.computedTimestamps)
            }
            if (result.urisNeedingWriteConsent.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                runCatching {
                    val pi = MediaStore.createWriteRequest(
                        getApplication<Application>().contentResolver,
                        result.urisNeedingWriteConsent
                    )
                    pendingConsentAction = PendingConsentAction.BatchDateWrite(items, mode, exactEpochMs, shiftOffsetMs)
                    _intentSenderRequest.tryEmit(IntentSenderRequest.Builder(pi.intentSender).build())
                }
            }
        }
    }

    fun batchEditLocationWithExif(
        items: List<ScreenshotItem>,
        locationName: String?,
        latLng: Pair<Double, Double>?
    ) {
        if (items.isEmpty()) return
        val ids = items.map { it.id }.toSet()
        clearSelection()
        viewModelScope.launch(Dispatchers.IO) {
            val result = BatchMetadataEngine.applyBatchLocation(
                context = getApplication(),
                items = items,
                latLng = latLng,
                clearGpsWhenNull = locationName.isNullOrBlank()
            )
            repository.setImagesLocation(ids, locationName)
            _placeClusters.value = mediaBucketRepository.extractPlaceClusters(activeItems.value)
            if (result.urisNeedingWriteConsent.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                runCatching {
                    val pi = MediaStore.createWriteRequest(
                        getApplication<Application>().contentResolver,
                        result.urisNeedingWriteConsent
                    )
                    pendingConsentAction = PendingConsentAction.BatchLocationWrite(items, locationName, latLng)
                    _intentSenderRequest.tryEmit(IntentSenderRequest.Builder(pi.intentSender).build())
                }
            }
        }
    }

    fun setFilter(filter: FilterCriteria) {
        _filterCriteria.value = filter
    }

    fun setSort(sort: SortOrder) {
        _sortOrder.value = sort
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun submitSearch(query: String) {
        val trimmed = query.trim()
        _searchQuery.value = trimmed
        if (trimmed.isNotBlank()) {
            preferences.addSearchQuery(trimmed)
        }
    }

    fun clearSearchHistory() {
        preferences.clearSearchHistory()
    }

    // Individual Filter Controls
    fun clearAllFilters() {
        _filterCriteria.value = FilterCriteria()
    }

    fun removeCategoryFilter() {
        _filterCriteria.value = _filterCriteria.value.copy(categoryId = null)
    }

    fun removeCollectionFilter() {
        _filterCriteria.value = _filterCriteria.value.copy(collectionId = null)
    }

    fun removeFavoriteFilter() {
        _filterCriteria.value = _filterCriteria.value.copy(onlyFavorites = false)
    }

    fun removeDateFilter() {
        _filterCriteria.value = _filterCriteria.value.copy(startDate = null, endDate = null, datePreset = DatePreset.ALL)
    }

    fun removeImageTypeFilter() {
        _filterCriteria.value = _filterCriteria.value.copy(imageType = ImageTypeFilter.ALL, contentType = null)
    }

    fun removeTagFilter() {
        _filterCriteria.value = _filterCriteria.value.copy(tag = null)
    }

    // Similar Images and Duplicate Discovery
    fun getSimilarImagesDetailed(targetImageId: Long, filterType: SimilarityType = SimilarityType.ALL): List<SimilarImageResult> {
        return repository.findSimilarImagesDetailed(targetImageId, filterType)
    }

    fun getLibraryDuplicates(): List<DuplicateGroup> {
        return repository.findLibraryDuplicates()
    }

    // Setting Mutators
    fun setThemeMode(mode: ThemeMode) {
        preferences.setThemeMode(mode)
        repository.scheduleAutoExternalBackup()
    }
    fun setGridColumns(cols: Int) {
        preferences.setGridColumns(cols)
        repository.scheduleAutoExternalBackup()
    }
    fun setAutoDetectScreenshots(enabled: Boolean) {
        preferences.setAutoDetectScreenshots(enabled)
        if (enabled) {
            AutoIndexWorker.scheduleContentTrigger(getApplication())
        } else {
            AutoIndexWorker.cancelContentTrigger(getApplication())
        }
        repository.scheduleAutoExternalBackup()
    }
    fun setIncludeNonScreenshots(enabled: Boolean) {
        preferences.setIncludeNonScreenshots(enabled)
        repository.scheduleAutoExternalBackup()
    }
    fun setAutoIndexNotifications(enabled: Boolean) {
        preferences.setAutoIndexNotifications(enabled)
        repository.scheduleAutoExternalBackup()
    }
    fun setNotifyOnNewCategories(enabled: Boolean) {
        preferences.setNotifyOnNewCategories(enabled)
        repository.scheduleAutoExternalBackup()
    }
    fun setNotifyOnNewScreenshots(enabled: Boolean) {
        preferences.setNotifyOnNewScreenshots(enabled)
        repository.scheduleAutoExternalBackup()
    }
    fun setOcrSearchEnabled(enabled: Boolean) {
        preferences.setOcrSearchEnabled(enabled)
        repository.scheduleAutoExternalBackup()
    }
    fun setTopicSearchEnabled(enabled: Boolean) {
        preferences.setTopicSearchEnabled(enabled)
        repository.scheduleAutoExternalBackup()
    }
    fun setAnalysisDepth(depth: String) {
        preferences.setAnalysisDepth(depth)
        repository.scheduleAutoExternalBackup()
    }
    fun setMultiCategoryEnabled(enabled: Boolean) {
        preferences.setMultiCategoryEnabled(enabled)
        repository.scheduleAutoExternalBackup()
    }
    fun setLearnFromCorrections(enabled: Boolean) {
        preferences.setLearnFromCorrections(enabled)
        repository.scheduleAutoExternalBackup()
    }
    fun setAllowSimilarityLearning(enabled: Boolean) {
        preferences.setAllowSimilarityLearning(enabled)
        repository.scheduleAutoExternalBackup()
    }
    fun setReviewUncertainClassifications(enabled: Boolean) {
        preferences.setReviewUncertainClassifications(enabled)
        repository.scheduleAutoExternalBackup()
    }
    fun setBatterySaverMode(enabled: Boolean) {
        preferences.setBatterySaverMode(enabled)
        repository.scheduleAutoExternalBackup()
    }
    fun setAnalyzeWhileChargingOnly(enabled: Boolean) {
        preferences.setAnalyzeWhileChargingOnly(enabled)
        repository.scheduleAutoExternalBackup()
    }
    fun setPauseOnLowBattery(enabled: Boolean) {
        preferences.setPauseOnLowBattery(enabled)
        repository.scheduleAutoExternalBackup()
    }
    fun setHideAppInRecents(enabled: Boolean) {
        preferences.setHideAppInRecents(enabled)
        repository.scheduleAutoExternalBackup()
    }
    fun setAutoHideVaultInRecents(enabled: Boolean) {
        preferences.setAutoHideVaultInRecents(enabled)
        repository.scheduleAutoExternalBackup()
    }
    fun setDefaultStripShareMetadata(enabled: Boolean) {
        preferences.setDefaultStripShareMetadata(enabled)
        repository.scheduleAutoExternalBackup()
    }

    fun setSmartIntentExpiryEnabled(enabled: Boolean) {
        preferences.setSmartIntentExpiryEnabled(enabled)
        if (enabled) {
            viewModelScope.launch(Dispatchers.IO) {
                repository.applySmartIntentRulesToIndexedItems()
            }
        }
        repository.scheduleAutoExternalBackup()
    }

    fun setSmartIntentExpiryWindowHours(hours: Int) {
        preferences.setSmartIntentExpiryWindowHours(hours)
        repository.scheduleAutoExternalBackup()
    }

    fun setSmartIntentExpiryAction(action: String) {
        preferences.setSmartIntentExpiryAction(action)
        repository.scheduleAutoExternalBackup()
    }

    fun setSmartIntentCategoryEnabled(categoryId: String, enabled: Boolean) {
        preferences.setSmartIntentCategoryEnabled(categoryId, enabled)
        if (enabled && preferences.smartIntentExpiryEnabled.value) {
            viewModelScope.launch(Dispatchers.IO) {
                repository.applySmartIntentRulesToIndexedItems()
            }
        }
        repository.scheduleAutoExternalBackup()
    }

    fun setImageAutoExpire(imageId: Long, enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.setImageAutoExpire(imageId, enabled)
        }
    }

    fun setImageEmergencyIce(imageId: Long, isEmergencyIce: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.setImageEmergencyIce(imageId, isEmergencyIce)
        }
    }

    suspend fun sealAndVerifyAuthenticity(
        item: ScreenshotItem,
        sealIfMissing: Boolean = false
    ): com.example.photo.engine.security.AuthenticityVerificationReport {
        return repository.sealAndVerifyAuthenticity(item, sealIfMissing)
    }

    // Smart Sidebar Configuration (DataStore-backed)
    val smartSidebarConfig: StateFlow<SmartSidebarConfig> =
        repository.userPreferencesRepository.smartSidebarConfigFlow
            .stateIn(viewModelScope, SharingStarted.Eagerly, SmartSidebarConfig())

    val isRecycleBinGridView: StateFlow<Boolean> =
        repository.userPreferencesRepository.isRecycleBinGridViewFlow
            .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setRecycleBinGridView(isGridView: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.userPreferencesRepository.setIsRecycleBinGridView(isGridView)
        }
    }

    val isAlbumsGridView: StateFlow<Boolean> =
        repository.userPreferencesRepository.isAlbumsGridViewFlow
            .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setAlbumsGridView(isGridView: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.userPreferencesRepository.setIsAlbumsGridView(isGridView)
        }
    }

    val shakeToArrangePeople: StateFlow<Boolean> =
        repository.userPreferencesRepository.shakeToArrangePeopleFlow
            .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val safeViewLockEnabled: StateFlow<Boolean> =
        repository.userPreferencesRepository.safeViewLockEnabledFlow
            .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setSafeViewLockEnabled(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.userPreferencesRepository.setSafeViewLockEnabled(enabled)
        }
    }

    val hasSeenFoldersInsightsTour: StateFlow<Boolean?> =
        repository.userPreferencesRepository.hasSeenFoldersInsightsTourFlow
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun markFoldersInsightsTourSeen() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.userPreferencesRepository.setFoldersInsightsTourSeen()
        }
    }

    val isDevelopmentEnabled: StateFlow<Boolean> =
        repository.userPreferencesRepository.isDevelopmentEnabledFlow
            .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setDevelopmentEnabled(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.userPreferencesRepository.setDevelopmentEnabled(enabled)
        }
    }

    val advanceFeaturesEnabled: StateFlow<Boolean> =
        repository.userPreferencesRepository.advanceFeaturesEnabledFlow
            .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setAdvanceFeaturesEnabled(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.userPreferencesRepository.setAdvanceFeaturesEnabled(enabled)
        }
    }

    val suspiciousModeEnabled: StateFlow<Boolean> =
        repository.userPreferencesRepository.suspiciousModeEnabledFlow
            .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _activeSecurityAlert = MutableStateFlow<com.example.photo.engine.security.SecurityAlertItem?>(null)
    val activeSecurityAlert: StateFlow<com.example.photo.engine.security.SecurityAlertItem?> =
        _activeSecurityAlert.asStateFlow()

    fun setSuspiciousModeEnabled(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.userPreferencesRepository.setSuspiciousModeEnabled(enabled)
            if (enabled) {
                runMediaSecurityScan(deep = true)
            }
        }
    }

    fun showSecurityAlert(alert: com.example.photo.engine.security.SecurityAlertItem) {
        _activeSecurityAlert.value = alert
    }

    fun dismissSecurityAlert() {
        _activeSecurityAlert.value = null
    }

    fun trustSecurityAlert(alert: com.example.photo.engine.security.SecurityAlertItem) {
        val appCtx = getApplication<Application>()
        com.example.photo.engine.security.MediaSecurityScanner.trustFile(appCtx, alert)
        _activeSecurityAlert.value = null
        android.widget.Toast.makeText(appCtx, "Trusted ${alert.fileName}", android.widget.Toast.LENGTH_SHORT).show()
    }

    fun trashSecurityAlert(alert: com.example.photo.engine.security.SecurityAlertItem) {
        viewModelScope.launch(Dispatchers.IO) {
            val appCtx = getApplication<Application>()
            val matchedItem = allItems.value.firstOrNull { it.filePath == alert.filePath }
            if (matchedItem != null) {
                withContext(Dispatchers.Main) {
                    moveToRecycleBin(matchedItem.id)
                }
            } else {
                val moved = runCatching {
                    val file = java.io.File(alert.filePath)
                    file.exists() && file.delete()
                }.getOrDefault(false)
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(
                        appCtx,
                        if (moved) "Removed ${alert.fileName}" else "Could not remove ${alert.fileName} — please review in file manager",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            }
            _activeSecurityAlert.value = null
        }
    }

    fun runMediaSecurityScan(deep: Boolean = suspiciousModeEnabled.value) {
        viewModelScope.launch(Dispatchers.IO) {
            val appCtx = getApplication<Application>()
            val candidates = allItems.value
                .asSequence()
                .map { it.filePath }
                .filter { it.isNotBlank() }
                .distinct()
                .take(400)
                .toList()
            var flaggedCount = 0
            for (path in candidates) {
                val alert = com.example.photo.engine.security.MediaSecurityScanner.scanFile(
                    file = java.io.File(path),
                    suspiciousMode = deep
                ) ?: continue
                if (com.example.photo.engine.security.MediaSecurityScanner.postAlertNotification(appCtx, alert)) {
                    flaggedCount++
                }
            }
            if (deep) {
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(
                        appCtx,
                        if (flaggedCount > 0) "Security scan found $flaggedCount suspicious file(s)"
                        else "Security scan complete — no suspicious files found",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    fun setShakeToArrangePeople(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.userPreferencesRepository.setShakeToArrangePeople(enabled)
            repository.scheduleAutoExternalBackup()
        }
    }

    val hasSeenPromptStudioIntro: StateFlow<Boolean> =
        repository.userPreferencesRepository.hasSeenPromptStudioIntroFlow
            .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val tripleTapPromptStudioEnabled: StateFlow<Boolean> =
        repository.userPreferencesRepository.tripleTapPromptStudioEnabledFlow
            .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setTripleTapPromptStudioEnabled(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.userPreferencesRepository.setTripleTapPromptStudioEnabled(enabled)
        }
    }

    val keepScreenOnWhenViewingPhotos: StateFlow<Boolean> =
        repository.userPreferencesRepository.keepScreenOnWhenViewingPhotosFlow
            .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setKeepScreenOnWhenViewingPhotos(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.userPreferencesRepository.setKeepScreenOnWhenViewingPhotos(enabled)
        }
    }

    val autoRotateWhenViewingPhotos: StateFlow<Boolean> =
        repository.userPreferencesRepository.autoRotateWhenViewingPhotosFlow
            .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setAutoRotateWhenViewingPhotos(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.userPreferencesRepository.setAutoRotateWhenViewingPhotos(enabled)
        }
    }

    val ambientLightEffectEnabled: StateFlow<Boolean> =
        repository.userPreferencesRepository.ambientLightEffectEnabledFlow
            .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setAmbientLightEffectEnabled(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.userPreferencesRepository.setAmbientLightEffectEnabled(enabled)
        }
    }

    val neonHeartRippleEnabled: StateFlow<Boolean> =
        repository.userPreferencesRepository.neonHeartRippleEnabledFlow
            .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setNeonHeartRippleEnabled(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.userPreferencesRepository.setNeonHeartRippleEnabled(enabled)
        }
    }

    val ytVideoExperienceEnabled: StateFlow<Boolean> =
        repository.userPreferencesRepository.ytVideoExperienceEnabledFlow
            .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setYtVideoExperienceEnabled(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.userPreferencesRepository.setYtVideoExperienceEnabled(enabled)
        }
    }

    val isReelsFeedEnabled: StateFlow<Boolean> =
        repository.userPreferencesRepository.isReelsFeedEnabledFlow
            .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setReelsFeedEnabled(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.userPreferencesRepository.setReelsFeedEnabled(enabled)
        }
    }

    val hasSeenReelsOnboarding: StateFlow<Boolean> =
        repository.userPreferencesRepository.hasSeenReelsOnboardingFlow
            .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun markReelsOnboardingSeen() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.userPreferencesRepository.markReelsOnboardingSeen()
        }
    }

    val watchedMemoryStoryIds: StateFlow<Set<String>> =
        repository.userPreferencesRepository.watchedMemoryStoryIdsFlow
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    fun markMemoryStoryWatched(storyId: String) {
        if (storyId.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            repository.userPreferencesRepository.markMemoryStoryWatched(storyId)
        }
    }

    val backupRetentionLimit: StateFlow<Int> =
        repository.userPreferencesRepository.backupRetentionLimitFlow
            .stateIn(viewModelScope, SharingStarted.Eagerly, 3)

    fun setBackupRetentionLimit(limit: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.userPreferencesRepository.setBackupRetentionLimit(limit)
        }
    }

    val peopleAvatarScaleFraction: StateFlow<Float> =
        repository.userPreferencesRepository.peopleAvatarScaleFractionFlow
            .stateIn(
                viewModelScope,
                SharingStarted.Eagerly,
                UserPreferencesRepository.DEFAULT_PEOPLE_AVATAR_SCALE
            )

    fun setPeopleAvatarScaleFraction(fraction: Float) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.userPreferencesRepository.setPeopleAvatarScaleFraction(fraction)
        }
    }

    val isGooglePhotosConnected: StateFlow<Boolean> =
        repository.userPreferencesRepository.isGooglePhotosConnectedFlow
            .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun setGooglePhotosConnected(connected: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.userPreferencesRepository.setGooglePhotosConnected(connected)
        }
    }

    fun refreshActiveCloudAccount(refreshUrls: Boolean = true) {
        viewModelScope.launch(Dispatchers.IO + cloudCoroutineExceptionHandler) {
            try {
                if (_b2Buckets.value.isEmpty()) {
                    _b2Buckets.value = repository.b2VaultManager.getAllBuckets()
                    _activeB2Bucket.value = repository.b2VaultManager.getActiveBucket()
                }
                if (_activeCloudProvider.value == CloudProvider.BACKBLAZE_B2) {
                    refreshActiveB2Vault(forceDownload = false)
                    return@launch
                }
                val active = activeGoogleAccount.value
                if (active == null) {
                    _activeCloudMedia.value = emptyList()
                    _recycledCloudMedia.value = emptyList()
                    _cloudAlbums.value = emptyList()
                    _cloudPeople.value = emptyList()
                    return@launch
                }
                val subId = active.subId
                _activeCloudMedia.value = repository.cloudMediaDao.getActiveMediaForAccount(subId)
                _recycledCloudMedia.value = repository.cloudMediaDao.getRecycledMediaForAccount(subId)
                _cloudAlbums.value = repository.cloudMediaDao.getAlbumsForAccount(subId)
                _cloudPeople.value = repository.cloudMediaDao.getAllPeopleForAccount(subId)

                if (!repository.isOnline.value) return@launch

                if (refreshUrls) {
                    val refreshed = repository.googlePhotosPickerRepository.refreshExpiredBaseUrls(subId)
                    if (refreshed > 0) {
                        _activeCloudMedia.value = repository.cloudMediaDao.getActiveMediaForAccount(subId)
                        _cloudAlbums.value = repository.cloudMediaDao.getAlbumsForAccount(subId)
                    }
                }
                val token = repository.googleAccountManager.getValidAccessToken(subId)
                if (_activeCloudMedia.value.isNotEmpty() && _cloudPeople.value.isEmpty()) {
                    repository.cloudMediaDao.clearFaceScanMarksIfNoPeople(subId)
                }
                for (pass in 0 until 4) {
                    if (!repository.isOnline.value) break
                    val faceChanged = repository.cloudFaceClusteringEngine.clusterUnscannedCloudMedia(
                        ownerSubId = subId,
                        bearerToken = token,
                        batchLimit = 40
                    )
                    if (faceChanged) {
                        _cloudPeople.value = repository.cloudMediaDao.getAllPeopleForAccount(subId)
                    } else {
                        break
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                android.util.Log.w("MainViewModelCloud", "refreshActiveCloudAccount failed: ${t.message}")
            }
        }
    }

    fun clearCloudSyncError() {
        _cloudSyncErrorMessage.value = null
    }

    fun switchGoogleAccount(subId: String) {
        _activeCloudProvider.value = CloudProvider.GOOGLE_PHOTOS
        repository.googleAccountManager.tokenVault.setActiveCloudProvider(CloudProvider.GOOGLE_PHOTOS.name)
        repository.googleAccountManager.switchActiveAccount(subId)
        refreshActiveCloudAccount(refreshUrls = true)
    }

    fun reloadB2BucketsState() {
        viewModelScope.launch(Dispatchers.IO) {
            val all = repository.b2VaultManager.getAllBuckets()
            val active = repository.b2VaultManager.getActiveBucket()
            _b2Buckets.value = all
            _activeB2Bucket.value = active
            _b2HealthSummary.value = active?.let { repository.b2StreamRepository.getHealthSummary(it.bucketId) }
        }
    }

    fun selectCloudAccountOption(option: CloudAccountOption) {
        when (option.provider) {
            CloudProvider.GOOGLE_PHOTOS -> {
                switchGoogleAccount(option.id)
            }
            CloudProvider.BACKBLAZE_B2 -> {
                viewModelScope.launch(Dispatchers.IO) {
                    repository.b2VaultManager.setActiveBucket(option.id)
                    _activeCloudProvider.value = CloudProvider.BACKBLAZE_B2
                    val all = repository.b2VaultManager.getAllBuckets()
                    val active = repository.b2VaultManager.getActiveBucket()
                    _b2Buckets.value = all
                    _activeB2Bucket.value = active
                    refreshActiveB2Vault(forceDownload = false)
                }
            }
        }
    }

    /**
     * Immediately switches the active cloud space to Backblaze B2 so the user lands directly on
     * the dedicated B2 page (showing the setup card when no bucket is linked yet, or the active
     * vault when one is already connected).
     */
    fun switchToBackblazeB2Space() {
        _activeCloudProvider.value = CloudProvider.BACKBLAZE_B2
        viewModelScope.launch(Dispatchers.IO) {
            val all = repository.b2VaultManager.getAllBuckets()
            val active = repository.b2VaultManager.getActiveBucket() ?: all.firstOrNull()
            if (active != null && repository.b2VaultManager.getActiveBucket() == null) {
                repository.b2VaultManager.setActiveBucket(active.bucketId)
            }
            _b2Buckets.value = all
            _activeB2Bucket.value = active
            if (active != null) {
                refreshActiveB2Vault(forceDownload = false)
            }
        }
    }

    fun cycleNextCloudAccount(): CloudAccountOption? {
        val options = B2VaultManager.buildUnifiedCloudAccounts(
            googleAccounts = connectedGoogleAccounts.value,
            b2Buckets = _b2Buckets.value,
            activeProvider = _activeCloudProvider.value,
            activeGoogleSubId = activeGoogleAccount.value?.subId,
            activeB2BucketId = _activeB2Bucket.value?.bucketId
        )
        val activeId = if (_activeCloudProvider.value == CloudProvider.BACKBLAZE_B2) {
            _activeB2Bucket.value?.bucketId
        } else {
            activeGoogleAccount.value?.subId
        }
        val next = B2VaultManager.computeNextCycleAccount(options, _activeCloudProvider.value, activeId)
            ?: return null
        selectCloudAccountOption(next)
        return next
    }

    fun connectBackblazeB2Bucket(
        label: String,
        keyId: String,
        applicationKey: String,
        bucketName: String,
        s3Endpoint: String,
        encryptionEnabled: Boolean,
        passphrase: String,
        onSuccess: (B2VaultAccount) -> Unit = {}
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            _isConnectingB2Bucket.value = true
            _b2ConnectError.value = null
            when (val res = repository.b2VaultManager.testAndConnectBucket(
                label = label,
                keyId = keyId,
                applicationKey = applicationKey,
                bucketName = bucketName,
                s3Endpoint = s3Endpoint,
                encryptionEnabled = encryptionEnabled,
                passphrase = passphrase
            )) {
                is B2ConnectionTestResult.Success -> {
                    _activeCloudProvider.value = CloudProvider.BACKBLAZE_B2
                    _b2Buckets.value = repository.b2VaultManager.getAllBuckets()
                    _activeB2Bucket.value = res.account
                    repository.b2StreamRepository.registerRuntimeBridge()
                    repository.b2StreamRepository.syncBucketCatalog(res.account.bucketId, forceDownload = false)
                    refreshActiveB2Vault(forceDownload = false)
                    _isConnectingB2Bucket.value = false
                    withContext(Dispatchers.Main) { onSuccess(res.account) }
                }
                is B2ConnectionTestResult.Error -> {
                    _b2ConnectError.value = res.message
                    _isConnectingB2Bucket.value = false
                }
            }
        }
    }

    fun removeB2Bucket(bucketId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.b2VaultManager.removeBucket(bucketId)
            val all = repository.b2VaultManager.getAllBuckets()
            val active = repository.b2VaultManager.getActiveBucket()
            _b2Buckets.value = all
            _activeB2Bucket.value = active
            if (active == null) {
                _activeCloudProvider.value = CloudProvider.GOOGLE_PHOTOS
                refreshActiveCloudAccount(refreshUrls = false)
            } else {
                refreshActiveB2Vault(forceDownload = false)
            }
        }
    }

    fun refreshActiveB2Vault(forceDownload: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO + cloudCoroutineExceptionHandler) {
            val bucket = repository.b2VaultManager.getActiveBucket()
            if (bucket == null) {
                _activeB2Bucket.value = null
                _b2HealthSummary.value = null
                _activeCloudMedia.value = emptyList()
                _recycledCloudMedia.value = emptyList()
                return@launch
            }
            repository.b2StreamRepository.registerRuntimeBridge()
            if (repository.isOnline.value) {
                repository.b2StreamRepository.syncBucketCatalog(bucket.bucketId, forceDownload = forceDownload)
            }
            _activeB2Bucket.value = repository.b2VaultManager.getBucket(bucket.bucketId)
            _activeCloudMedia.value = repository.cloudMediaDao.getActiveMediaForAccount(bucket.bucketId)
            _recycledCloudMedia.value = repository.cloudMediaDao.getRecycledMediaForAccount(bucket.bucketId)
            _cloudAlbums.value = repository.cloudMediaDao.getAlbumsForAccount(bucket.bucketId)
            _b2HealthSummary.value = repository.b2StreamRepository.getHealthSummary(bucket.bucketId)
        }
    }

    fun scanTakeoutDownloads() {
        viewModelScope.launch(Dispatchers.IO) {
            _detectedTakeoutZips.value = TakeoutArchiveImporter.detectTakeoutZipsInDownloads(getApplication())
        }
    }

    fun startTakeoutMultiZipVaultImport(zipUris: List<android.net.Uri>) {
        if (zipUris.isEmpty()) return
        val owner = activeGoogleAccount.value?.subId ?: TakeoutArchiveImporter.DEFAULT_TAKEOUT_OWNER
        viewModelScope.launch(Dispatchers.IO) {
            _isTakeoutImporting.value = true
            _googlePhotosImportMessage.value = "Extracting into isolated Private Vault (.nomedia)..."
            try {
                val summary = repository.takeoutArchiveImporter.importMultiPartZipArchives(
                    zipUris = zipUris,
                    ownerSubId = owner,
                    onProgress = { imported ->
                        _googlePhotosImportMessage.value = "Extracted $imported items into Private Vault..."
                    }
                )
                _lastTakeoutSummary.value = summary
                _googlePhotosImportMessage.value = "Private Vault ready (${summary.importedCount} items). Starting AI clustering..."
                _activeCloudMedia.value = repository.cloudMediaDao.getActiveMediaForAccount(owner)
                _cloudAlbums.value = repository.cloudMediaDao.getAlbumsForAccount(owner)

                val classifyReq = androidx.work.OneTimeWorkRequestBuilder<TakeoutClassificationWorker>()
                    .setInputData(
                        androidx.work.workDataOf(
                            TakeoutImportWorker.KEY_OWNER_SUB_ID to owner,
                            TakeoutImportWorker.KEY_EXTRACTED_COUNT to summary.importedCount
                        )
                    )
                    .build()
                androidx.work.WorkManager.getInstance(getApplication()).enqueueUniqueWork(
                    "${TakeoutImportWorker.UNIQUE_WORK_NAME}_classify",
                    androidx.work.ExistingWorkPolicy.REPLACE,
                    classifyReq
                )
            } catch (t: Throwable) {
                _googlePhotosImportMessage.value = t.localizedMessage ?: "Takeout extraction failed"
            } finally {
                _isTakeoutImporting.value = false
            }
        }
    }

    fun uploadPhotosToActiveB2(
        uris: List<android.net.Uri>,
        qualityMode: B2UploadQualityMode = B2UploadQualityMode.STORAGE_SAVER,
        stripExifLocation: Boolean = true
    ) {
        if (uris.isEmpty()) return
        val bucket = _activeB2Bucket.value ?: repository.b2VaultManager.getActiveBucket() ?: return
        viewModelScope.launch(Dispatchers.IO) {
            _googlePhotosImportMessage.value = "Uploading ${uris.size} item(s) to ${bucket.label}..."
            val result = B2UploadWorker.executeBatchUpload(
                context = getApplication(),
                bucketId = bucket.bucketId,
                mediaUris = uris,
                qualityMode = qualityMode,
                stripExifLocation = stripExifLocation,
                encryptionPassphrase = null,
                b2Manager = repository.b2VaultManager,
                cloudMediaDao = repository.cloudMediaDao,
                streamRepository = repository.b2StreamRepository
            )
            _activeCloudMedia.value = repository.cloudMediaDao.getActiveMediaForAccount(bucket.bucketId)
            _cloudAlbums.value = repository.cloudMediaDao.getAlbumsForAccount(bucket.bucketId)
            _b2HealthSummary.value = repository.b2StreamRepository.getHealthSummary(bucket.bucketId)
            _googlePhotosImportMessage.value = "Uploaded ${result.uploadedCount} (${result.deduplicatedCount} deduped) to B2"
        }
    }

    fun deleteTakeoutSourceZips(uris: List<android.net.Uri>, onComplete: (Int) -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            var deleted = 0
            uris.forEach { uri ->
                if (TakeoutArchiveImporter.deleteSourceZipIfPermitted(getApplication(), uri)) {
                    deleted++
                }
            }
            _detectedTakeoutZips.value = TakeoutArchiveImporter.detectTakeoutZipsInDownloads(getApplication())
            withContext(Dispatchers.Main) { onComplete(deleted) }
        }
    }

    fun removeGoogleAccount(subId: String) {
        viewModelScope.launch(Dispatchers.IO + cloudCoroutineExceptionHandler) {
            repository.googleAccountManager.removeAccount(subId)
            val remaining = repository.googleAccountManager.accounts.value
            if (remaining.isEmpty()) {
                repository.userPreferencesRepository.setGooglePhotosConnected(false)
            }
            refreshActiveCloudAccount(refreshUrls = false)
        }
    }

    fun saveCustomCloudCredentials(clientId: String): Boolean {
        return repository.googleAccountManager.saveCustomCredentials(clientId)
    }

    fun clearCustomCloudCredentials() {
        repository.googleAccountManager.clearCustomCredentials()
    }

    fun isDriveSyncEnabled(): Boolean =
        repository.googleAccountManager.tokenVault.isDriveSyncEnabled()

    fun setDriveSyncEnabled(enabled: Boolean) {
        repository.googleAccountManager.tokenVault.setDriveSyncEnabled(enabled)
    }

    fun isDriveAutoBackupEnabled(): Boolean =
        repository.googleAccountManager.tokenVault.isDriveAutoBackupEnabled()

    fun setDriveAutoBackupEnabled(enabled: Boolean) {
        repository.googleAccountManager.tokenVault.setDriveAutoBackupEnabled(enabled)
        if (enabled) {
            syncActiveCloudLibraryAuto(forceSync = true)
        }
    }

    fun dismissCloudZeroItems2025Banner() {
        _showCloudZeroItems2025Banner.value = false
    }

    fun retryCloudConnectivityAndRefresh(): Boolean {
        val online = repository.networkConnectivityMonitor.refreshConnectivity()
        if (online) {
            refreshActiveCloudAccount(refreshUrls = true)
            syncActiveCloudLibraryAuto(forceSync = true)
        }
        return online
    }

    /**
     * Triggers zero-picker unlimited Drive (`pageSize = 1000`) & Cloud Library API sync
     * plus optional `Glimpse Cloud` auto-backup without launching any browser/CustomTab selector.
     */
    fun syncActiveCloudLibraryAuto(forceSync: Boolean = true) {
        val active = activeGoogleAccount.value ?: run {
            _cloudSyncErrorMessage.value = "Connect a Gmail account first to sync cloud media."
            return
        }
        viewModelScope.launch(Dispatchers.IO + cloudCoroutineExceptionHandler) {
            val subId = active.subId
            runCatching {
                com.example.photo.engine.performance.DriveMediaSyncWorker.enqueue(
                    context = getApplication(),
                    ownerSubId = subId
                )
            }
            if (!forceSync) return@launch
            if (!repository.isOnline.value) {
                _cloudSyncErrorMessage.value = "You are offline. Turn on Wi-Fi or Mobile Data to sync."
                return@launch
            }
            _cloudSyncErrorMessage.value = null
            _googlePhotosImportMessage.value = "Syncing ${active.email} cloud library..."
            try {
                val includeDrive = repository.googleAccountManager.tokenVault.isDriveSyncEnabled()
                val driveResult = if (includeDrive) {
                    repository.googleDriveCloudSyncEngine.syncAllDriveMediaWithStatus(subId)
                } else {
                    com.example.photo.engine.cloud.DriveSyncStatusResult()
                }
                if (repository.googleAccountManager.tokenVault.isDriveAutoBackupEnabled()) {
                    runCatching {
                        val candidates = (activeItems.value + repository.getAllDevicePhotosForLocations()).distinctBy { it.id }
                        repository.googleDriveCloudSyncEngine.backupDeviceMediaToDriveFolder(subId, candidates)
                    }
                }
                val res = repository.googlePhotosPickerRepository.syncCloudLibraryAndDriveForAccount(
                    ownerSubId = subId,
                    includeDrive = false
                )
                _showCloudZeroItems2025Banner.value = res.completedZeroExternalItems

                if (driveResult.authExpired || res.authExpired) {
                    _cloudSyncErrorMessage.value =
                        res.errorMessage ?: driveResult.errorMessage
                        ?: "Google session expired for ${active.email}. Tap Reconnect to authorize."
                } else if (!res.errorMessage.isNullOrBlank()) {
                    _cloudSyncErrorMessage.value = res.errorMessage
                } else if (res.libraryPermissionDenied && res.totalSynced == 0 && driveResult.syncedCount == 0 && res.completedZeroExternalItems) {
                    _cloudSyncErrorMessage.value = if (driveResult.permissionDenied) {
                        "Google Photos Library API is restricted for older external media and Drive API access was denied. Tap + Add Photos to pick items via Google Photos Picker."
                    } else {
                        "Tap + Add Photos to pick photos & videos from Google Photos Picker."
                    }
                }
                refreshActiveCloudAccount(refreshUrls = false)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                android.util.Log.e("MainViewModelCloud", "syncActiveCloudLibraryAuto failed", t)
                _cloudSyncErrorMessage.value = t.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Cloud sync failed. Check your connection or reconnect Gmail."
            } finally {
                _googlePhotosImportMessage.value = null
            }
        }
    }

    fun importGoogleTakeoutArchive(
        zipUri: Uri,
        onFinished: (String) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO + cloudCoroutineExceptionHandler) {
            val activeSub = activeGoogleAccount.value?.subId
            _googlePhotosImportMessage.value = "Importing Google Takeout ZIP (unlimited)..."
            try {
                val summary = repository.takeoutArchiveImporter.importZipArchive(
                    zipUri = zipUri,
                    ownerSubId = activeSub,
                    onProgress = { imported ->
                        _googlePhotosImportMessage.value = "Imported $imported items from Takeout..."
                    }
                )
                if (summary.importedCount > 0) {
                    InstantMediaSyncEngine.requestSync(debounceMs = 0L, isVideo = true, isResumeSweep = true)
                    refreshCollectionsHubMedia()
                    refreshActiveCloudAccount(refreshUrls = false)
                }
                val msg = if (summary.importedCount > 0) {
                    "Imported ${summary.importedCount} media items across ${summary.albumCount} albums"
                } else {
                    "No supported photos or videos found inside ZIP archive"
                }
                kotlinx.coroutines.withContext(Dispatchers.Main) { onFinished(msg) }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                val msg = t.localizedMessage ?: "Takeout ZIP import failed"
                _cloudSyncErrorMessage.value = msg
                kotlinx.coroutines.withContext(Dispatchers.Main) { onFinished(msg) }
            } finally {
                _googlePhotosImportMessage.value = null
            }
        }
    }

    fun importGoogleTakeoutFolderTree(
        treeUri: Uri,
        onFinished: (String) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO + cloudCoroutineExceptionHandler) {
            val activeSub = activeGoogleAccount.value?.subId
            _googlePhotosImportMessage.value = "Scanning Takeout folder (unlimited)..."
            try {
                val summary = repository.takeoutArchiveImporter.importDirectoryTree(
                    treeUri = treeUri,
                    ownerSubId = activeSub,
                    onProgress = { imported ->
                        _googlePhotosImportMessage.value = "Imported $imported items from Takeout folder..."
                    }
                )
                if (summary.importedCount > 0) {
                    InstantMediaSyncEngine.requestSync(debounceMs = 0L, isVideo = true, isResumeSweep = true)
                    refreshCollectionsHubMedia()
                    refreshActiveCloudAccount(refreshUrls = false)
                }
                val msg = if (summary.importedCount > 0) {
                    "Imported ${summary.importedCount} media items across ${summary.albumCount} albums"
                } else {
                    "No supported photos or videos found in selected folder"
                }
                kotlinx.coroutines.withContext(Dispatchers.Main) { onFinished(msg) }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                val msg = t.localizedMessage ?: "Takeout folder import failed"
                _cloudSyncErrorMessage.value = msg
                kotlinx.coroutines.withContext(Dispatchers.Main) { onFinished(msg) }
            } finally {
                _googlePhotosImportMessage.value = null
            }
        }
    }

    suspend fun beginGoogleAccountAuth(
        activity: android.app.Activity,
        email: String?
    ): OAuthLaunchStep {
        val res = runCatching {
            repository.googleAccountManager.beginAuthorizationForEmail(activity, email)
        }.getOrElse { t ->
            OAuthLaunchStep.Error(t.localizedMessage ?: "Google sign-in failed.")
        }
        if (res is OAuthLaunchStep.Authorized) {
            runCatching { repository.userPreferencesRepository.setGooglePhotosConnected(true) }
            syncActiveCloudLibraryAuto(forceSync = true)
        }
        return res
    }

    suspend fun finishGoogleAccountAuth(
        activity: android.app.Activity,
        data: android.content.Intent?,
        fallbackEmail: String?
    ): OAuthLaunchStep {
        val res = runCatching {
            repository.googleAccountManager.finishAuthorizationFromIntent(activity, data, fallbackEmail)
        }.getOrElse { t ->
            OAuthLaunchStep.Error(t.localizedMessage ?: "Google sign-in failed.")
        }
        if (res is OAuthLaunchStep.Authorized) {
            runCatching { repository.userPreferencesRepository.setGooglePhotosConnected(true) }
            syncActiveCloudLibraryAuto(forceSync = true)
        }
        return res
    }

    fun launchCloudPickerSessionForActiveAccount(
        context: android.content.Context,
        onFallbackLocalPicker: () -> Unit
    ) {
        val active = activeGoogleAccount.value
        if (active == null) {
            onFallbackLocalPicker()
            return
        }
        viewModelScope.launch(Dispatchers.IO + cloudCoroutineExceptionHandler) {
            _cloudSyncErrorMessage.value = null
            _isCloudPickerActive.value = true
            _googlePhotosImportMessage.value = "Creating Google Photos session for ${active.email}..."
            try {
                when (val sessionOutcome = repository.googlePhotosPickerRepository.createPickerSessionDetailed(active.subId)) {
                    is PickerSessionCreationResult.Failure -> {
                        _googlePhotosImportMessage.value = null
                        if (sessionOutcome.authExpired || sessionOutcome.apiDisabled) {
                            _cloudSyncErrorMessage.value = sessionOutcome.message
                        } else {
                            kotlinx.coroutines.withContext(Dispatchers.Main) {
                                onFallbackLocalPicker()
                            }
                        }
                        return@launch
                    }
                    is PickerSessionCreationResult.Created -> {
                        val session = sessionOutcome.session
                        val launched = kotlinx.coroutines.withContext(Dispatchers.Main) {
                            repository.googlePhotosPickerRepository.launchPickerCustomTab(context, session.pickerUri)
                        }
                        if (!launched) {
                            _googlePhotosImportMessage.value = null
                            _cloudSyncErrorMessage.value = "No browser or Chrome Custom Tabs app available to open Google Photos Picker."
                            kotlinx.coroutines.withContext(Dispatchers.Main) {
                                onFallbackLocalPicker()
                            }
                            return@launch
                        }
                        _googlePhotosImportMessage.value = "Waiting for selection in Google Photos (${active.email})..."
                        val ready = repository.googlePhotosPickerRepository.pollSessionUntilReady(
                            ownerSubId = active.subId,
                            sessionId = session.sessionId,
                            pollIntervalMs = session.pollingIntervalMs
                        )
                        if (ready) {
                            _googlePhotosImportMessage.value = "Syncing selected cloud items..."
                            repository.googlePhotosPickerRepository.fetchAndPersistSessionMedia(
                                ownerSubId = active.subId,
                                sessionId = session.sessionId
                            )
                            refreshActiveCloudAccount(refreshUrls = false)
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                android.util.Log.e("MainViewModelCloud", "launchCloudPickerSession failed", t)
                _cloudSyncErrorMessage.value = t.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Failed to launch Google Photos Picker."
            } finally {
                _isCloudPickerActive.value = false
                _googlePhotosImportMessage.value = null
            }
        }
    }

    fun downloadCloudMediaItems(
        items: List<CloudMediaEntity>,
        onFinished: (String) -> Unit
    ) {
        val active = activeGoogleAccount.value ?: return
        if (items.isEmpty()) return
        val capped = items.take(com.example.photo.engine.cloud.GooglePhotosPickerRepository.MAX_MULTI_SELECT_LIMIT)
        viewModelScope.launch(Dispatchers.IO + cloudCoroutineExceptionHandler) {
            _googlePhotosImportMessage.value = "Downloading ${capped.size} item(s)..."
            try {
                val summary = repository.googlePhotosPickerRepository.downloadCloudMediaToDevice(
                    ownerSubId = active.subId,
                    accountEmail = active.email,
                    items = capped,
                    onProgress = { done, total ->
                        _googlePhotosImportMessage.value = "Downloading $done / $total to ${active.email}..."
                    }
                )
                refreshCollectionsHubMedia()
                val msg = if (summary.savedCount > 0) {
                    "Saved ${summary.savedCount} item(s) to ${summary.targetFolder}"
                } else {
                    "Download failed (${summary.failedCount})"
                }
                kotlinx.coroutines.withContext(Dispatchers.Main) { onFinished(msg) }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                val msg = t.localizedMessage ?: "Cloud download failed"
                _cloudSyncErrorMessage.value = msg
                kotlinx.coroutines.withContext(Dispatchers.Main) { onFinished(msg) }
            } finally {
                _googlePhotosImportMessage.value = null
            }
        }
    }

    fun moveCloudMediaToRecycleBin(ids: Set<Long>) {
        val subId = activeGoogleAccount.value?.subId ?: return
        if (ids.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            repository.cloudMediaDao.moveToCloudRecycleBin(subId, ids)
            _activeCloudMedia.value = repository.cloudMediaDao.getActiveMediaForAccount(subId)
            _recycledCloudMedia.value = repository.cloudMediaDao.getRecycledMediaForAccount(subId)
            _cloudAlbums.value = repository.cloudMediaDao.getAlbumsForAccount(subId)
            _cloudPeople.value = repository.cloudMediaDao.getAllPeopleForAccount(subId)
        }
    }

    fun restoreCloudMediaFromRecycleBin(ids: Set<Long>) {
        val subId = activeGoogleAccount.value?.subId ?: return
        if (ids.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            repository.cloudMediaDao.restoreFromCloudRecycleBin(subId, ids)
            _activeCloudMedia.value = repository.cloudMediaDao.getActiveMediaForAccount(subId)
            _recycledCloudMedia.value = repository.cloudMediaDao.getRecycledMediaForAccount(subId)
            _cloudAlbums.value = repository.cloudMediaDao.getAlbumsForAccount(subId)
            _cloudPeople.value = repository.cloudMediaDao.getAllPeopleForAccount(subId)
        }
    }

    fun permanentlyDeleteCloudMedia(ids: Set<Long>) {
        val subId = activeGoogleAccount.value?.subId ?: return
        if (ids.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            repository.cloudMediaDao.permanentlyDeleteFromCloud(subId, ids)
            _activeCloudMedia.value = repository.cloudMediaDao.getActiveMediaForAccount(subId)
            _recycledCloudMedia.value = repository.cloudMediaDao.getRecycledMediaForAccount(subId)
            _cloudAlbums.value = repository.cloudMediaDao.getAlbumsForAccount(subId)
            _cloudPeople.value = repository.cloudMediaDao.getAllPeopleForAccount(subId)
        }
    }

    fun renameCloudPerson(personId: Long, newName: String?) {
        val subId = activeGoogleAccount.value?.subId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repository.cloudMediaDao.renameCloudPerson(subId, personId, newName)
            _cloudPeople.value = repository.cloudMediaDao.getAllPeopleForAccount(subId)
        }
    }

    fun toggleCloudMediaFavorite(ids: Set<Long>, isFavorite: Boolean) {
        if (ids.isEmpty()) return
        val provider = _activeCloudProvider.value
        val subId = when (provider) {
            CloudProvider.BACKBLAZE_B2 -> _activeB2Bucket.value?.bucketId
                ?: repository.b2VaultManager.getActiveBucket()?.bucketId
            CloudProvider.GOOGLE_PHOTOS -> activeGoogleAccount.value?.subId
        } ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repository.cloudMediaDao.setCloudFavorites(subId, ids, isFavorite)
            _activeCloudMedia.value = repository.cloudMediaDao.getActiveMediaForAccount(subId)
            _cloudAlbums.value = repository.cloudMediaDao.getAlbumsForAccount(subId)
            _cloudPeople.value = repository.cloudMediaDao.getAllPeopleForAccount(subId)
            if (provider == CloudProvider.BACKBLAZE_B2) {
                repository.b2VaultManager.getBucket(subId)?.let { bucket ->
                    repository.b2StreamRepository.pushCatalogToB2(bucket)
                    _activeB2Bucket.value = repository.b2VaultManager.getBucket(bucket.bucketId)
                }
            }
        }
    }

    fun createCloudAlbumFromMedia(albumName: String, ids: Set<Long>) {
        val subId = activeGoogleAccount.value?.subId ?: return
        val clean = albumName.trim()
        if (clean.isEmpty() || ids.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            repository.cloudMediaDao.assignCloudMediaToAlbum(subId, ids, clean)
            _activeCloudMedia.value = repository.cloudMediaDao.getActiveMediaForAccount(subId)
            _cloudAlbums.value = repository.cloudMediaDao.getAlbumsForAccount(subId)
            _cloudPeople.value = repository.cloudMediaDao.getAllPeopleForAccount(subId)
        }
    }

    fun mergeCloudPeople(sourcePersonId: Long, targetPersonId: Long) {
        val subId = activeGoogleAccount.value?.subId ?: return
        viewModelScope.launch(Dispatchers.IO) {
            repository.cloudMediaDao.mergeCloudPeople(subId, sourcePersonId, targetPersonId)
            _cloudPeople.value = repository.cloudMediaDao.getAllPeopleForAccount(subId)
        }
    }

    suspend fun getPeopleInCloudMedia(cloudMediaId: Long): List<DetectedCloudPersonInMedia> {
        val subId = activeGoogleAccount.value?.subId ?: return emptyList()
        return kotlinx.coroutines.withContext(Dispatchers.IO) {
            repository.cloudMediaDao.getPeopleInCloudMedia(subId, cloudMediaId)
        }
    }

    suspend fun getAlbumsContainingCloudMedia(item: CloudMediaEntity): List<CloudAlbumSummary> {
        val subId = activeGoogleAccount.value?.subId ?: return emptyList()
        return kotlinx.coroutines.withContext(Dispatchers.IO) {
            repository.cloudMediaDao.getAlbumsContainingMedia(subId, item)
        }
    }

    suspend fun refreshCloudMediaUrl(media: CloudMediaEntity): String? {
        return kotlinx.coroutines.withContext(Dispatchers.IO) {
            val fresh = repository.googlePhotosPickerRepository.refreshSingleMediaUrl(media)
            if (!fresh.isNullOrBlank()) {
                val subId = activeGoogleAccount.value?.subId
                if (subId == media.ownerSubId) {
                    _activeCloudMedia.value = repository.cloudMediaDao.getActiveMediaForAccount(subId)
                }
            }
            fresh
        }
    }

    fun shareCloudMedia(context: android.content.Context, media: CloudMediaEntity) {
        viewModelScope.launch(Dispatchers.IO + cloudCoroutineExceptionHandler) {
            if (media.cachedBaseUrl.startsWith("content://") || media.cachedBaseUrl.startsWith("file://")) {
                val uri = Uri.parse(media.cachedBaseUrl)
                kotlinx.coroutines.withContext(Dispatchers.Main) {
                    val shareIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                        type = media.mimeType.ifBlank { "image/*" }
                        putExtra(android.content.Intent.EXTRA_STREAM, uri)
                        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    val chooser = android.content.Intent.createChooser(shareIntent, "Share Cloud Media").apply {
                        if (context !is android.app.Activity) {
                            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    }
                    runCatching { context.startActivity(chooser) }
                }
                return@launch
            }
            _googlePhotosImportMessage.value = "Preparing cloud media to share..."
            try {
                val file = repository.googlePhotosPickerRepository.prepareShareTempFile(media)
                kotlinx.coroutines.withContext(Dispatchers.Main) {
                    if (file != null && file.exists()) {
                        val contentUri = androidx.core.content.FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            file
                        )
                        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                            type = media.mimeType.ifBlank { if (media.isVideo) "video/*" else "image/*" }
                            putExtra(android.content.Intent.EXTRA_STREAM, contentUri)
                            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        val chooser = android.content.Intent.createChooser(intent, "Share Cloud Media").apply {
                            if (context !is android.app.Activity) {
                                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                        }
                        runCatching { context.startActivity(chooser) }
                    } else {
                        android.widget.Toast.makeText(context, "Unable to stream cloud file for sharing", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _cloudSyncErrorMessage.value = t.localizedMessage ?: "Failed to share cloud media."
            } finally {
                _googlePhotosImportMessage.value = null
            }
        }
    }

    val pinnedCollectionItems: StateFlow<List<PinnedItem>> =
        repository.userPreferencesRepository.pinnedCollectionItemsFlow
            .stateIn(
                viewModelScope,
                SharingStarted.Eagerly,
                UserPreferencesRepository.defaultPinnedItems()
            )

    fun pinCollectionHubItem(item: PinnedItem) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.userPreferencesRepository.pinItem(item)
        }
    }

    fun unpinCollectionHubItem(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.userPreferencesRepository.unpinItem(id)
        }
    }

    fun reorderPinnedCollectionHubItems(fromIndex: Int, toIndex: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.userPreferencesRepository.reorderPinnedItems(fromIndex, toIndex)
        }
    }

    fun setCollectionPinned(id: String, isPinned: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.setCollectionPinned(id, isPinned)
        }
    }

    fun setCollectionCover(id: String, coverScreenshotId: Long?) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.setCollectionCover(id, coverScreenshotId)
        }
    }

    fun setSmartSidebarEnabled(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.userPreferencesRepository.setSmartSidebarEnabled(enabled)
        }
    }

    fun setSmartSidebarShowRecents(show: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.userPreferencesRepository.setSmartSidebarShowRecents(show)
        }
    }

    fun setSmartSidebarAutoHideFullscreen(autoHide: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.userPreferencesRepository.setSmartSidebarAutoHideFullscreen(autoHide)
        }
    }

    fun setSmartSidebarIdleOpacity(opacity: Float) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.userPreferencesRepository.setSmartSidebarIdleOpacity(opacity)
        }
    }

    fun setSmartSidebarEdgeSide(side: SidebarEdgeSide) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.userPreferencesRepository.setSmartSidebarEdgeSide(side)
        }
    }

    fun openSidebarDestination(destination: String, screenshotId: Long? = null) {
        when (destination) {
            com.example.photo.engine.service.SmartSidebarService.DEST_LIBRARY -> {
                _filterCriteria.value = FilterCriteria()
                navigateTo(Screen.Library)
            }
            com.example.photo.engine.service.SmartSidebarService.DEST_CATEGORIES -> {
                switchTab(MainTab.CATEGORIES)
            }
            com.example.photo.engine.service.SmartSidebarService.DEST_VAULT -> {
                navigateTo(Screen.SettingsSectionDetail("privacy"))
            }
            com.example.photo.engine.service.SmartSidebarService.DEST_SCAN -> {
                navigateTo(Screen.Scan)
                if (com.example.photo.util.PermissionManager.hasMediaReadAccess(getApplication())) {
                    startScan()
                }
            }
            com.example.photo.engine.service.SmartSidebarService.DEST_VIEWER -> {
                val targetId = screenshotId ?: activeItems.value.firstOrNull()?.id
                if (targetId != null) {
                    openViewer(targetId, activeItems.value)
                } else {
                    switchTab(MainTab.HOME)
                }
            }
            com.example.photo.engine.service.SmartSidebarService.DEST_SIDEBAR_SETTINGS -> {
                navigateTo(Screen.SmartSidebarSettings)
            }
            else -> switchTab(MainTab.HOME)
        }
    }

    // Phase 7: AI Accuracy & Adaptive Learning
    fun recordFeedback(id: Long, correctedCategory: String?, incorrectTopic: Boolean = false, notes: String? = null) {
        repository.recordFeedback(id, correctedCategory, incorrectTopic, notes)
    }

    fun confirmCategory(id: Long, notes: String? = null) {
        repository.confirmCategory(id, notes)
    }

    fun rejectCategory(id: Long, categoryId: String, notes: String? = null) {
        repository.rejectCategory(id, categoryId, notes)
    }

    fun markClassificationUncertain(id: Long, notes: String? = null) {
        repository.markClassificationUncertain(id, notes)
    }

    fun getAccuracyMetrics(): AccuracyMetrics {
        return repository.getAccuracyMetrics()
    }

    fun reEvaluateClassifications(batchSize: Int = 10, forceAll: Boolean = false): Int {
        return repository.reEvaluateClassifications(batchSize, forceAll)
    }

    // Storage and Cache Actions
    fun clearThumbnailCache() = repository.clearThumbnailCache()
    fun clearAnalysisAndOcrData() = repository.clearAnalysisAndOcrData()
    fun getStorageMetrics(): StorageMetrics = repository.getStorageMetrics()

    // Backup & Restore (Internal + Uninstall-Surviving Documents/Glimpse_Backup/)
    val externalBackupSummary: StateFlow<ExternalBackupSummary?> = repository.externalBackupSummary

    private val _reinstallBackupPromptDismissed = MutableStateFlow(
        preferences.isReinstallBackupPromptDismissed()
    )

    val reinstallBackupBanner: StateFlow<ExternalBackupSummary?> =
        combine(
            personClusters,
            externalBackupSummary,
            _reinstallBackupPromptDismissed
        ) { clusters, summary, dismissed ->
            val hasNamed = clusters.any { !it.name.isNullOrBlank() }
            if (GlimpseBackupManager.shouldShowReinstallRestorePrompt(
                    hasAnyNamedPeople = hasNamed,
                    isDismissed = dismissed,
                    externalSummary = summary
                )
            ) {
                summary
            } else {
                null
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun refreshExternalBackupSummary() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { repository.inspectExternalBackupSummary() }
        }
    }

    fun dismissReinstallBackupPrompt() {
        preferences.setReinstallBackupPromptDismissed(true)
        _reinstallBackupPromptDismissed.value = true
    }

    fun createBackup(onComplete: (BackupMetadata) -> Unit) {
        viewModelScope.launch {
            val result = repository.createBackup()
            onComplete(result)
        }
    }

    fun createExternalBackupNow(onComplete: (ExternalBackupWriteResult) -> Unit) {
        viewModelScope.launch {
            val result = repository.createExternalBackupSnapshot(
                emitNotification = true,
                writeTimestampedInternalCopy = true
            )
            onComplete(result)
        }
    }

    fun restoreBackup(onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            val success = repository.restoreLatestBackup()
            if (success) _reinstallBackupPromptDismissed.value = true
            onComplete(success)
        }
    }

    fun restoreBackupFromSource(uriString: String? = null, onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            val success = repository.restoreBackupFromSource(overrideUriString = uriString)
            if (success) _reinstallBackupPromptDismissed.value = true
            onComplete(success)
        }
    }

    fun getLatestBackupMetadata(): BackupMetadata? = repository.getLatestBackupMetadata()

    suspend fun loadPortableBackupStats(context: android.content.Context): com.example.photo.engine.backup.BackupCategoryStats =
        com.example.photo.engine.backup.GlimpsePortableBackupEngine.computeCategoryStats(
            context = context,
            userPreferencesRepository = repository.userPreferencesRepository,
            appPreferences = preferences
        )

    suspend fun loadBackupRetentionStatus(context: android.content.Context): com.example.photo.engine.backup.BackupRetentionStatus =
        com.example.photo.engine.backup.GlimpsePortableBackupEngine.loadRetentionStatus(context)

    fun exportPortableBackupArchive(
        context: android.content.Context,
        destinationUri: android.net.Uri,
        selection: com.example.photo.engine.backup.GlimpseBackupSelection,
        password: String?,
        alsoUploadToB2: Boolean,
        onComplete: (com.example.photo.engine.backup.GlimpsePortableBackupExportResult) -> Unit
    ) {
        viewModelScope.launch {
            val result = com.example.photo.engine.backup.GlimpsePortableBackupEngine.exportPortableArchive(
                context = context,
                destinationUri = destinationUri,
                selection = selection,
                userPreferencesRepository = repository.userPreferencesRepository,
                appPreferences = preferences,
                b2VaultManager = repository.b2VaultManager,
                password = password,
                alsoUploadToB2 = alsoUploadToB2,
                retentionLimit = backupRetentionLimit.value
            )
            onComplete(result)
        }
    }

    fun inspectPortableBackupArchive(
        context: android.content.Context,
        sourceUri: android.net.Uri,
        password: String? = null,
        onComplete: (com.example.photo.engine.backup.GlimpseBackupPreview) -> Unit
    ) {
        viewModelScope.launch {
            val preview = com.example.photo.engine.backup.GlimpsePortableBackupEngine.inspectPortableArchive(
                context = context,
                sourceUri = sourceUri,
                password = password
            )
            onComplete(preview)
        }
    }

    fun restorePortableBackupArchive(
        context: android.content.Context,
        sourceUri: android.net.Uri,
        selection: com.example.photo.engine.backup.GlimpseBackupSelection,
        password: String? = null,
        onComplete: (com.example.photo.engine.backup.GlimpsePortableRestoreResult) -> Unit
    ) {
        viewModelScope.launch {
            val result = com.example.photo.engine.backup.GlimpsePortableBackupEngine.restorePortableArchive(
                context = context,
                sourceUri = sourceUri,
                selection = selection,
                userPreferencesRepository = repository.userPreferencesRepository,
                appPreferences = preferences,
                password = password
            )
            if (result.success) {
                _reinstallBackupPromptDismissed.value = true
                repository.reloadAfterPortableBackupRestore()
                reloadB2BucketsState()
                refreshPlacesFromRestoredLocations()
            }
            onComplete(result)
        }
    }

    private fun refreshPlacesFromRestoredLocations() {
        viewModelScope.launch(Dispatchers.IO) {
            val candidates = (activeItems.value + repository.getAllDevicePhotosForLocations()).distinctBy { it.id }
            val places = mediaBucketRepository.extractPlaceClusters(
                items = candidates,
                scanLimit = 350,
                geocoderRepo = repository.placeGeocoderRepository
            )
            _placeClusters.value = places
        }
    }

    fun generateDiagnosticReport(): String = repository.generateDiagnosticReport()

    // Scan & Analysis operations
    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    @Volatile
    private var startupDeltaSyncTriggered = false

    fun runStartupDeltaSync() {
        if (startupDeltaSyncTriggered || scanCoordinator.isScanActive) return
        startupDeltaSyncTriggered = true
        refreshExternalBackupSummary()
        // Immediately backfill missing persistent_thumbs + search_fts before waiting on MediaStore scan
        repository.prewarmMissingThumbnails()
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (preferences.autoDetectScreenshots.value) {
                    repository.runIncrementalAutoIndex(
                        includeNonScreenshots = true,
                        analysisMode = preferences.analysisDepth.value
                    )
                } else {
                    repository.syncLibraryDelta(
                        includeNonScreenshots = true
                    )
                }
            } catch (_: Exception) {}
        }
    }

    fun refreshLibrary() {
        if (scanCoordinator.isScanActive) return
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                if (preferences.autoDetectScreenshots.value) {
                    repository.runIncrementalAutoIndex(
                        includeNonScreenshots = true,
                        analysisMode = preferences.analysisDepth.value
                    )
                } else {
                    repository.syncLibraryDelta(
                        includeNonScreenshots = true
                    )
                }
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    fun startScan() {
        scanCoordinator.startScan(
            includeNonScreenshots = true,
            analysisDepth = preferences.analysisDepth.value
        )
    }

    fun analyzeLibrary(onProgress: ((Int, Int) -> Unit)? = null) {
        scanCoordinator.startScan(
            includeNonScreenshots = true,
            analysisDepth = preferences.analysisDepth.value
        )
    }

    fun setSearchHistoryEnabled(enabled: Boolean) = preferences.setSearchHistoryEnabled(enabled)
    fun removeSearchHistoryItem(query: String) = preferences.removeSearchQuery(query)

    fun getSearchSuggestions(prefix: String = ""): List<String> {
        return repository.getDynamicSearchSuggestions(preferences.searchHistory.value.take(10), prefix)
    }

    fun findSimilarImages(id: Long): List<ScreenshotItem> {
        return repository.findSimilarImages(id)
    }

    fun pauseScan() = scanCoordinator.pauseScan()
    fun resumeScan() = scanCoordinator.resumeScan()
    fun cancelScan() = scanCoordinator.cancelScan()

    fun retryFailedImages(ids: Set<Long>? = null, onComplete: ((Int) -> Unit)? = null) {
        viewModelScope.launch {
            val recovered = repository.retryFailedImages(
                ids = ids,
                analysisMode = preferences.analysisDepth.value
            )
            onComplete?.invoke(recovered)
        }
    }

    // GitHub Releases In-App Auto-Update State & Controls
    private val _updateUiState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val updateUiState: StateFlow<UpdateUiState> = _updateUiState.asStateFlow()

    private val _availableUpdateRelease = MutableStateFlow<GitHubReleaseInfo?>(null)
    val availableUpdateRelease: StateFlow<GitHubReleaseInfo?> = _availableUpdateRelease.asStateFlow()

    private val _isUpdateDialogVisible = MutableStateFlow(false)
    val isUpdateDialogVisible: StateFlow<Boolean> = _isUpdateDialogVisible.asStateFlow()

    private val _autoCheckUpdatesEnabled = MutableStateFlow(preferences.isAutoCheckUpdatesEnabled())
    val autoCheckUpdatesEnabled: StateFlow<Boolean> = _autoCheckUpdatesEnabled.asStateFlow()

    private val _includePreReleaseUpdates = MutableStateFlow(preferences.isIncludePreReleaseUpdatesEnabled())
    val includePreReleaseUpdates: StateFlow<Boolean> = _includePreReleaseUpdates.asStateFlow()

    private val _lastUpdateCheckAtMs = MutableStateFlow(preferences.getLastUpdateCheckAt())
    val lastUpdateCheckAtMs: StateFlow<Long> = _lastUpdateCheckAtMs.asStateFlow()

    private val _launchApkInstallEvent = MutableSharedFlow<android.content.Intent>(extraBufferCapacity = 1)
    val launchApkInstallEvent: SharedFlow<android.content.Intent> = _launchApkInstallEvent.asSharedFlow()

    private val _requestInstallPermissionEvent = MutableSharedFlow<android.content.Intent>(extraBufferCapacity = 1)
    val requestInstallPermissionEvent: SharedFlow<android.content.Intent> = _requestInstallPermissionEvent.asSharedFlow()

    @Volatile
    private var startupUpdateCheckTriggered = false
    private val updatePopupStore = UpdatePopupDataStore(application)
    private var updateCheckJob: Job? = null
    private var apkDownloadJob: Job? = null
    private var pendingApkFile: File? = null

    fun setAutoCheckUpdatesEnabled(enabled: Boolean) {
        preferences.setAutoCheckUpdatesEnabled(enabled)
        _autoCheckUpdatesEnabled.value = enabled
    }

    fun setIncludePreReleaseUpdates(enabled: Boolean) {
        preferences.setIncludePreReleaseUpdatesEnabled(enabled)
        _includePreReleaseUpdates.value = enabled
        checkForAppUpdate(userInitiated = true, showDialogPopup = false)
    }

    fun checkForAppUpdate(userInitiated: Boolean = false, showDialogPopup: Boolean = false) {
        if (!userInitiated && !preferences.isAutoCheckUpdatesEnabled()) return
        if (!userInitiated && startupUpdateCheckTriggered) return
        startupUpdateCheckTriggered = true

        if (apkDownloadJob?.isActive == true) {
            return
        }

        updateCheckJob?.cancel()
        if (userInitiated) {
            _updateUiState.value = UpdateUiState.Checking(UpdateConfig.currentVersionName)
        }

        val includePre = preferences.isIncludePreReleaseUpdatesEnabled()
        updateCheckJob = viewModelScope.launch(Dispatchers.IO) {
            val result = GitHubUpdateManager.checkLatestRelease(
                currentVersion = UpdateConfig.currentVersionName,
                includePreRelease = includePre
            )
            val checkedAt = System.currentTimeMillis()
            preferences.setLastUpdateCheckAt(checkedAt)
            _lastUpdateCheckAtMs.value = checkedAt

            val release = result.release
            if (result.hasUpdate && release != null) {
                _availableUpdateRelease.value = release
                _updateUiState.value = UpdateUiState.UpdateAvailable(result.currentVersion, release)

                val lastNotified = preferences.getLastNotifiedUpdateVersion()
                if (!release.versionName.equals(lastNotified, ignoreCase = true)) {
                    UpdateCheckWorker.postUpdateNotification(getApplication(), release)
                    preferences.setLastNotifiedUpdateVersion(release.versionName)
                }

                if (showDialogPopup) {
                    if (userInitiated || updatePopupStore.evaluateAndConsumeAutoPopupIfAllowed(latestVersion = release.versionName)) {
                        _isUpdateDialogVisible.value = true
                    }
                }
            } else if (result.noPublishedReleases) {
                _availableUpdateRelease.value = null
                if (userInitiated) {
                    _updateUiState.value = UpdateUiState.UpToDate(
                        currentVersion = result.currentVersion,
                        release = null,
                        noPublishedReleases = true
                    )
                }
            } else if (result.errorMessage != null) {
                if (userInitiated) {
                    _updateUiState.value = UpdateUiState.Error(
                        currentVersion = result.currentVersion,
                        message = result.errorMessage,
                        release = release
                    )
                }
            } else {
                _availableUpdateRelease.value = null
                if (userInitiated) {
                    _updateUiState.value = UpdateUiState.UpToDate(
                        currentVersion = result.currentVersion,
                        release = release,
                        noPublishedReleases = false
                    )
                }
            }
        }
    }

    fun openAppUpdateScreenAndCheck() {
        _isUpdateDialogVisible.value = false
        if (currentScreen.value != Screen.AppUpdate) {
            navigateTo(Screen.AppUpdate)
        }
        when (_updateUiState.value) {
            is UpdateUiState.Downloading,
            is UpdateUiState.ReadyToInstall -> Unit
            else -> checkForAppUpdate(userInitiated = true, showDialogPopup = false)
        }
    }

    fun openUpdateDialogAndCheck() {
        openAppUpdateScreenAndCheck()
    }

    fun dismissUpdateDialog() {
        UpdateSessionTracker.dismissedInCurrentProcess = true
        _isUpdateDialogVisible.value = false
    }

    fun startUpdateDownloadAndInstall() {
        val release = _availableUpdateRelease.value ?: return
        if (apkDownloadJob?.isActive == true) return
        val currentVer = UpdateConfig.currentVersionName

        apkDownloadJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                _updateUiState.value = UpdateUiState.Downloading(
                    currentVersion = currentVer,
                    release = release,
                    progressPercent = 0,
                    downloadedBytes = 0L,
                    totalBytes = release.apkSizeBytes
                )

                val apkFile = GitHubUpdateManager.downloadApk(
                    context = getApplication(),
                    release = release
                ) { percent, downloaded, total, speedBytesPerSec ->
                    _updateUiState.value = UpdateUiState.Downloading(
                        currentVersion = currentVer,
                        release = release,
                        progressPercent = percent,
                        downloadedBytes = downloaded,
                        totalBytes = total,
                        speedBytesPerSec = speedBytesPerSec
                    )
                }

                pendingApkFile = apkFile
                val canInstall = GitHubUpdateManager.canInstallPackages(getApplication())
                _updateUiState.value = UpdateUiState.ReadyToInstall(
                    currentVersion = currentVer,
                    release = release,
                    apkFile = apkFile,
                    needsInstallPermission = !canInstall
                )

                if (canInstall) {
                    _launchApkInstallEvent.tryEmit(
                        GitHubUpdateManager.createInstallApkIntent(getApplication(), apkFile)
                    )
                } else {
                    _requestInstallPermissionEvent.tryEmit(
                        GitHubUpdateManager.createUnknownSourcesSettingsIntent(getApplication())
                    )
                }
            } catch (_: kotlinx.coroutines.CancellationException) {
                _updateUiState.value = UpdateUiState.UpdateAvailable(currentVer, release)
            } catch (e: Exception) {
                _updateUiState.value = UpdateUiState.Error(
                    currentVersion = currentVer,
                    message = e.localizedMessage ?: "Failed to download APK update.",
                    release = release
                )
            }
        }
    }

    fun cancelUpdateDownload() {
        apkDownloadJob?.cancel()
        val release = _availableUpdateRelease.value
        if (release != null) {
            _updateUiState.value = UpdateUiState.UpdateAvailable(UpdateConfig.currentVersionName, release)
        } else {
            _updateUiState.value = UpdateUiState.Idle
        }
    }

    fun triggerPendingApkInstallOrPermission() {
        val apkFile = pendingApkFile
        val release = _availableUpdateRelease.value ?: return
        val currentVer = UpdateConfig.currentVersionName
        if (apkFile == null || !apkFile.exists()) {
            startUpdateDownloadAndInstall()
            return
        }
        val app = getApplication<Application>()
        if (GitHubUpdateManager.canInstallPackages(app)) {
            _updateUiState.value = UpdateUiState.ReadyToInstall(
                currentVersion = currentVer,
                release = release,
                apkFile = apkFile,
                needsInstallPermission = false
            )
            _launchApkInstallEvent.tryEmit(GitHubUpdateManager.createInstallApkIntent(app, apkFile))
        } else {
            _updateUiState.value = UpdateUiState.ReadyToInstall(
                currentVersion = currentVer,
                release = release,
                apkFile = apkFile,
                needsInstallPermission = true
            )
            _requestInstallPermissionEvent.tryEmit(GitHubUpdateManager.createUnknownSourcesSettingsIntent(app))
        }
    }

    fun requestInstallUnknownAppsPermission() {
        _requestInstallPermissionEvent.tryEmit(
            GitHubUpdateManager.createUnknownSourcesSettingsIntent(getApplication())
        )
    }

    fun onInstallPermissionSettingsReturned() {
        val apkFile = pendingApkFile ?: return
        val release = _availableUpdateRelease.value ?: return
        val app = getApplication<Application>()
        if (apkFile.exists() && GitHubUpdateManager.canInstallPackages(app)) {
            _updateUiState.value = UpdateUiState.ReadyToInstall(
                currentVersion = UpdateConfig.currentVersionName,
                release = release,
                apkFile = apkFile,
                needsInstallPermission = false
            )
            _launchApkInstallEvent.tryEmit(GitHubUpdateManager.createInstallApkIntent(app, apkFile))
        }
    }

    override fun onCleared() {
        recentMediaRepository.stopObserving()
        super.onCleared()
    }
}

object SearchFocusTriggerLogic {
    fun nextTriggerTimestamp(
        currentTrigger: Long,
        clockMs: Long = System.currentTimeMillis()
    ): Long = maxOf(currentTrigger + 1L, clockMs.coerceAtLeast(1L))
}
