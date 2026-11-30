package com.example.photo.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.photo.data.AppPreferences
import com.example.photo.data.BackupMetadata
import com.example.photo.data.MediaRepository
import com.example.photo.data.StorageMetrics
import com.example.photo.data.VaultLockTarget
import com.example.photo.data.VaultSecurityManager
import com.example.photo.engine.learning.AccuracyMetrics
import com.example.photo.engine.search.DuplicateGroup
import com.example.photo.engine.search.QueryRefinement
import com.example.photo.engine.search.SearchMatch
import com.example.photo.engine.search.SimilarImageResult
import com.example.photo.engine.search.SimilarityType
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.FlowPreview

/**
 * Main application ViewModel orchestrating UI state, navigation, repository operations, and user preferences.
 */
class MainViewModel(application: Application) : AndroidViewModel(application) {

    val repository = MediaRepository.getInstance(application)
    val preferences = AppPreferences(application)
    val scanCoordinator = com.example.photo.engine.service.ScanCoordinator.getInstance(application)
    val vaultSecurityManager = VaultSecurityManager.getInstance(application)

    // Vault Security Preferences & State
    val vaultUseSamePassword: StateFlow<Boolean> = vaultSecurityManager.useSamePassword
    val vaultHasUnifiedPassword: StateFlow<Boolean> = vaultSecurityManager.hasUnifiedPassword
    val vaultHasFoldersPassword: StateFlow<Boolean> = vaultSecurityManager.hasFoldersPassword
    val vaultHasPhotosPassword: StateFlow<Boolean> = vaultSecurityManager.hasPhotosPassword
    val vaultStatusSummary: StateFlow<String> = vaultSecurityManager.statusSummary

    fun isVaultTargetLocked(target: VaultLockTarget): Boolean = vaultSecurityManager.isTargetLocked(target)
    fun unlockVaultTarget(target: VaultLockTarget, attempt: String): Boolean = vaultSecurityManager.unlockTarget(target, attempt)
    fun lockVault() = vaultSecurityManager.lockAll()
    fun lockVaultTarget(target: VaultLockTarget) = vaultSecurityManager.lockTarget(target)
    fun setVaultUseSamePassword(enabled: Boolean) = vaultSecurityManager.setUseSamePassword(enabled)
    fun setVaultUnifiedPassword(password: String) = vaultSecurityManager.setUnifiedPassword(password)
    fun setVaultFoldersPassword(password: String) = vaultSecurityManager.setFoldersPassword(password)
    fun setVaultPhotosPassword(password: String) = vaultSecurityManager.setPhotosPassword(password)
    fun removeVaultUnifiedPassword(current: String): Boolean = vaultSecurityManager.removeUnifiedPassword(current)
    fun removeVaultFoldersPassword(current: String): Boolean = vaultSecurityManager.removeFoldersPassword(current)
    fun removeVaultPhotosPassword(current: String): Boolean = vaultSecurityManager.removePhotosPassword(current)

    // Navigation BackStack
    private val _backStack = MutableStateFlow<List<Screen>>(listOf(Screen.TabScreen(MainTab.HOME)))
    val backStack: StateFlow<List<Screen>> = _backStack.asStateFlow()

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

    val allExistingTags: StateFlow<List<String>> = repository.allExistingTags
    val taggedImages: Flow<List<ScreenshotItem>> = repository.taggedImages
    val taggedImagesCount: Flow<Int> = repository.taggedImagesCount
    val scanProgress: StateFlow<ScanProgressInfo> = repository.scanProgress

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

    // Active Library Items (excluding recycled, hidden, and optimistically pending-hidden items)
    val activeItems: StateFlow<List<ScreenshotItem>> =
        combine(allItems, _filterCriteria, _sortOrder, pendingHiddenIds, pendingHiddenCategoryIds) { items, filter, sort, pendingHidden, pendingHiddenCats ->
            var result = items.filterNot {
                it.isRecycled || it.isHidden || it.id in pendingHidden ||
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

            when (sort) {
                SortOrder.RECENTLY_ADDED -> result.sortedByDescending { it.dateAdded }
                SortOrder.OLDEST -> result.sortedBy { it.dateAdded }
                SortOrder.NAME -> result.sortedBy { it.filename.lowercase() }
                SortOrder.RELEVANCE -> result
                SortOrder.RECENTLY_ANALYZED -> result.sortedByDescending { it.analysisTimestamp ?: 0L }
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // Recycled Items
    val recycledItems: StateFlow<List<ScreenshotItem>> = repository.recycledItems

    // Search Results (Connecting search query, filters, sort order, and preferences via SmartSearchEngine)
    @OptIn(FlowPreview::class)
    val searchResultMatches: StateFlow<List<SearchMatch>> =
        combine(
            _searchQuery.debounce(300L),
            ocrSearchEnabled,
            topicSearchEnabled,
            _filterCriteria,
            _sortOrder
        ) { query, ocr, topic, filter, sort ->
            if (query.isBlank() && !filter.isActive) {
                emptyList()
            } else {
                val isScreenshotOnly = when (filter.imageType) {
                    ImageTypeFilter.SCREENSHOTS -> true
                    ImageTypeFilter.PHOTOS -> false
                    else -> null
                }
                val contentType = when (filter.imageType) {
                    ImageTypeFilter.CODE -> "Code"
                    ImageTypeFilter.DOCUMENTS -> "Document"
                    else -> filter.contentType
                }
                repository.searchImageMatches(
                    query = query,
                    ocrEnabled = ocr,
                    topicEnabled = topic,
                    categoryId = filter.categoryId,
                    collectionId = filter.collectionId,
                    contentType = contentType,
                    tag = filter.tag,
                    isScreenshotOnly = isScreenshotOnly,
                    onlyFavorites = filter.onlyFavorites,
                    startDate = filter.startDate,
                    endDate = filter.endDate,
                    sortOrder = sort
                )
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val searchResults: StateFlow<List<ScreenshotItem>> =
        searchResultMatches.map { matches -> matches.map { it.image } }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // Grounded query refinement suggestions for active search results
    val queryRefinements: StateFlow<List<QueryRefinement>> =
        combine(_searchQuery, searchResultMatches) { query, matches ->
            if (query.isNotBlank() && matches.isNotEmpty()) {
                repository.getQueryRefinements(query, matches)
            } else {
                emptyList()
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // Navigation Methods
    fun navigateTo(screen: Screen) {
        if (screen is Screen.TabScreen) {
            switchTab(screen.tab)
            return
        }
        val current = _backStack.value
        if (current.lastOrNull() == screen) return
        _backStack.value = current + screen
    }

    fun replaceCurrentScreen(screen: Screen) {
        val current = _backStack.value
        if (current.isNotEmpty()) {
            _backStack.value = current.dropLast(1) + screen
        } else {
            _backStack.value = listOf(screen)
        }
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

    fun navigateBack(): Boolean {
        val current = _backStack.value
        return if (current.size > 1) {
            clearSelection()
            _backStack.value = current.dropLast(1)
            true
        } else if (current.firstOrNull() != Screen.TabScreen(MainTab.HOME)) {
            clearSelection()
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

    fun hideImages(ids: Set<Long>) {
        if (ids.isEmpty()) return
        clearSelection()
        viewModelScope.launch(Dispatchers.IO) {
            val result = repository.hideImages(ids)
            if (result.urisNeedingDeleteConsent.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                try {
                    val pi = MediaStore.createDeleteRequest(
                        getApplication<Application>().contentResolver,
                        result.urisNeedingDeleteConsent
                    )
                    pendingConsentAction = PendingConsentAction.VaultDelete(result.urisNeedingDeleteConsent)
                    _intentSenderRequest.tryEmit(IntentSenderRequest.Builder(pi.intentSender).build())
                } catch (e: Exception) {
                    android.util.Log.w("MainViewModel", "Could not request delete consent for vault originals", e)
                }
            }
        }
    }

    fun unhideImages(ids: Set<Long>) {
        if (ids.isEmpty()) return
        clearSelection()
        viewModelScope.launch(Dispatchers.IO) {
            repository.unhideImages(ids)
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

    // Scoped Storage consent coordination
    sealed class PendingConsentAction {
        data class Trash(val ids: Set<Long>) : PendingConsentAction()
        data class Restore(val ids: Set<Long>) : PendingConsentAction()
        data class Delete(val ids: Set<Long>) : PendingConsentAction()
        data class VaultDelete(val uris: List<Uri>) : PendingConsentAction()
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
                repository.moveToRecycleBin(action.ids)
                clearSelection()
            }
            is PendingConsentAction.Restore -> {
                repository.restoreFromRecycleBin(action.ids)
            }
            is PendingConsentAction.Delete -> {
                repository.permanentlyDelete(action.ids)
            }
            is PendingConsentAction.VaultDelete -> {
                repository.hiddenVaultManager.deleteOriginals(action.uris)
                repository.reloadItemsAndRecycleBin()
            }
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val uris = ids.map { ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, it) }
                val pi = MediaStore.createTrashRequest(getApplication<Application>().contentResolver, uris, true)
                pendingConsentAction = PendingConsentAction.Trash(ids)
                _intentSenderRequest.tryEmit(IntentSenderRequest.Builder(pi.intentSender).build())
                return
            } catch (e: Exception) {
                android.util.Log.w("MainViewModel", "Fallback to local recycle bin", e)
            }
        }
        repository.moveToRecycleBin(ids)
        clearSelection()
    }

    fun restoreFromRecycleBin(id: Long) {
        restoreFromRecycleBin(setOf(id))
    }

    fun restoreFromRecycleBin(ids: Set<Long>) {
        if (ids.isEmpty()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val uris = ids.map { ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, it) }
                val pi = MediaStore.createTrashRequest(getApplication<Application>().contentResolver, uris, false)
                pendingConsentAction = PendingConsentAction.Restore(ids)
                _intentSenderRequest.tryEmit(IntentSenderRequest.Builder(pi.intentSender).build())
                return
            } catch (e: Exception) {
                android.util.Log.w("MainViewModel", "Fallback to local restore", e)
            }
        }
        repository.restoreFromRecycleBin(ids)
    }

    fun permanentlyDelete(id: Long) {
        permanentlyDelete(setOf(id))
    }

    fun permanentlyDelete(ids: Set<Long>) {
        if (ids.isEmpty()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val uris = ids.map { ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, it) }
                val pi = MediaStore.createDeleteRequest(getApplication<Application>().contentResolver, uris)
                pendingConsentAction = PendingConsentAction.Delete(ids)
                _intentSenderRequest.tryEmit(IntentSenderRequest.Builder(pi.intentSender).build())
                return
            } catch (e: Exception) {
                android.util.Log.w("MainViewModel", "Fallback to local permanent delete", e)
            }
        }
        repository.permanentlyDelete(ids)
    }

    fun emptyRecycleBin() {
        val recycledIds = recycledItems.value.map { it.id }.toSet()
        if (recycledIds.isEmpty()) return
        permanentlyDelete(recycledIds)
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
    fun setThemeMode(mode: ThemeMode) = preferences.setThemeMode(mode)
    fun setGridColumns(cols: Int) = preferences.setGridColumns(cols)
    fun setAutoDetectScreenshots(enabled: Boolean) = preferences.setAutoDetectScreenshots(enabled)
    fun setIncludeNonScreenshots(enabled: Boolean) = preferences.setIncludeNonScreenshots(enabled)
    fun setOcrSearchEnabled(enabled: Boolean) = preferences.setOcrSearchEnabled(enabled)
    fun setTopicSearchEnabled(enabled: Boolean) = preferences.setTopicSearchEnabled(enabled)
    fun setAnalysisDepth(depth: String) = preferences.setAnalysisDepth(depth)
    fun setMultiCategoryEnabled(enabled: Boolean) = preferences.setMultiCategoryEnabled(enabled)
    fun setLearnFromCorrections(enabled: Boolean) = preferences.setLearnFromCorrections(enabled)
    fun setAllowSimilarityLearning(enabled: Boolean) = preferences.setAllowSimilarityLearning(enabled)
    fun setReviewUncertainClassifications(enabled: Boolean) = preferences.setReviewUncertainClassifications(enabled)
    fun setBatterySaverMode(enabled: Boolean) = preferences.setBatterySaverMode(enabled)
    fun setAnalyzeWhileChargingOnly(enabled: Boolean) = preferences.setAnalyzeWhileChargingOnly(enabled)
    fun setPauseOnLowBattery(enabled: Boolean) = preferences.setPauseOnLowBattery(enabled)
    fun setHideAppInRecents(enabled: Boolean) = preferences.setHideAppInRecents(enabled)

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

    // Backup & Restore
    fun createBackup(onComplete: (BackupMetadata) -> Unit) {
        viewModelScope.launch {
            val result = repository.createBackup()
            onComplete(result)
        }
    }

    fun restoreBackup(onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            val success = repository.restoreLatestBackup()
            onComplete(success)
        }
    }

    fun getLatestBackupMetadata(): BackupMetadata? = repository.getLatestBackupMetadata()

    fun generateDiagnosticReport(): String = repository.generateDiagnosticReport()

    // Scan & Analysis operations
    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    fun refreshLibrary() {
        if (scanCoordinator.isScanActive) return
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                repository.scanDeviceImages(includeNonScreenshots = preferences.includeNonScreenshots.value)
                if (preferences.autoDetectScreenshots.value) {
                    repository.analyzePendingScreenshots(analysisMode = preferences.analysisDepth.value)
                }
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    fun startScan() {
        scanCoordinator.startScan(
            includeNonScreenshots = preferences.includeNonScreenshots.value,
            analysisDepth = preferences.analysisDepth.value
        )
    }

    fun analyzeLibrary(onProgress: ((Int, Int) -> Unit)? = null) {
        scanCoordinator.startScan(
            includeNonScreenshots = preferences.includeNonScreenshots.value,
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
}
