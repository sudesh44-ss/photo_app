package com.example.photo

import android.app.Activity
import android.database.ContentObserver
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.photo.engine.performance.ScreenshotScanWorker
import com.example.photo.navigation.MainTab
import com.example.photo.navigation.Screen
import com.example.photo.ui.components.FloatingBottomNavigation
import com.example.photo.ui.screens.backup.BackupRestoreScreen
import com.example.photo.ui.screens.categories.CategoriesScreen
import com.example.photo.ui.screens.categories.CategoryDetailScreen
import com.example.photo.ui.screens.collections.CollectionDetailScreen
import com.example.photo.ui.screens.collections.CollectionsScreen
import com.example.photo.ui.screens.home.HomeScreen
import com.example.photo.ui.screens.library.LibraryScreen
import com.example.photo.ui.screens.recyclebin.RecycleBinScreen
import com.example.photo.ui.screens.scan.ScanScreen
import com.example.photo.ui.screens.search.SearchScreen
import com.example.photo.ui.screens.settings.HiddenFoldersScreen
import com.example.photo.ui.screens.settings.HiddenPhotosScreen
import com.example.photo.ui.screens.settings.SettingsScreen
import com.example.photo.ui.screens.settings.SettingsSectionDetailScreen
import com.example.photo.ui.screens.similar.SimilarImagesScreen
import com.example.photo.ui.screens.viewer.ViewerScreen
import com.example.photo.ui.theme.PhotoTheme
import com.example.photo.ui.viewmodel.MainViewModel
import com.example.photo.util.AppImageLoader

class MainActivity : ComponentActivity() {
    private var contentObserver: ContentObserver? = null
    private var viewModelRef: MainViewModel? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        try {
            ScreenshotScanWorker.schedulePeriodicScan(applicationContext, intervalHours = 6)
        } catch (_: Exception) {}

        val handler = Handler(Looper.getMainLooper())
        var syncRunnable: Runnable? = null
        contentObserver = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                super.onChange(selfChange, uri)
                syncRunnable?.let { handler.removeCallbacks(it) }
                syncRunnable = Runnable {
                    viewModelRef?.let { vm ->
                        if (vm.autoDetectScreenshots.value) {
                            vm.refreshLibrary()
                        }
                    }
                }
                handler.postDelayed(syncRunnable!!, 1500L)
            }
        }
        contentResolver.registerContentObserver(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            true,
            contentObserver!!
        )

        // Initialize high-performance Coil ImageLoader singleton (25% RAM cache, 250MB disk cache)
        AppImageLoader.get(this)

        setContent {
            val viewModel: MainViewModel = viewModel()
            viewModelRef = viewModel
            val themeMode by viewModel.themeMode.collectAsState()

            LaunchedEffect(Unit) {
                handleIntent(intent)
            }

            PhotoTheme(themeMode = themeMode) {
                PhotoAppContent(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: android.content.Intent?) {
        if (intent?.getStringExtra("navigate_to") == "scan") {
            viewModelRef?.navigateTo(Screen.Scan)
        }
    }

    override fun onStop() {
        super.onStop()
        viewModelRef?.lockVault()
    }

    override fun onDestroy() {
        super.onDestroy()
        contentObserver?.let {
            contentResolver.unregisterContentObserver(it)
        }
    }
}

@Composable
fun PhotoAppContent(viewModel: MainViewModel) {
    val currentScreen by viewModel.currentScreen.collectAsState()
    val backStack by viewModel.backStack.collectAsState()
    val currentTab by viewModel.currentTab.collectAsState()
    val themeMode by viewModel.themeMode.collectAsState()
    val gridColumns by viewModel.gridColumns.collectAsState()

    // Core Data
    val activeItems by viewModel.activeItems.collectAsState()
    val allItems by viewModel.allItems.collectAsState()
    val categories by viewModel.categories.collectAsState()
    val collections by viewModel.collections.collectAsState()
    val hiddenCategories by viewModel.hiddenCategories.collectAsState()
    val hiddenCollections by viewModel.hiddenCollections.collectAsState()
    val hiddenItems by viewModel.hiddenItems.collectAsState()
    val scanProgress by viewModel.scanProgress.collectAsState()
    val recycledItems by viewModel.recycledItems.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val allExistingTags by viewModel.allExistingTags.collectAsState()

    // Scoped Storage consent request launcher
    val consentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.onConsentResult(result.resultCode == Activity.RESULT_OK)
    }

    LaunchedEffect(Unit) {
        viewModel.intentSenderRequest.collect { request ->
            consentLauncher.launch(request)
        }
    }

    // Search and Filters
    val searchQuery by viewModel.searchQuery.collectAsState()
    val searchResults by viewModel.searchResults.collectAsState()
    val searchMatches by viewModel.searchResultMatches.collectAsState()
    val queryRefinements by viewModel.queryRefinements.collectAsState()
    val searchHistory by viewModel.searchHistory.collectAsState()
    val filterCriteria by viewModel.filterCriteria.collectAsState()
    val sortOrder by viewModel.sortOrder.collectAsState()

    // Multi-Selection
    val selectedItemIds by viewModel.selectedItemIds.collectAsState()
    val isSelectionMode by viewModel.isSelectionMode.collectAsState()

    val saveableStateHolder = rememberSaveableStateHolder()

    // System Back Navigation
    // Priority 1: Clear multi-selection mode if active across the app
    BackHandler(enabled = isSelectionMode) {
        viewModel.clearSelection()
    }

    // Priority 2: Step back 1 screen at a time through the LIFO back stack
    val canNavigateBack = backStack.size > 1 || currentScreen != Screen.TabScreen(MainTab.HOME)
    BackHandler(enabled = !isSelectionMode && canNavigateBack) {
        if (currentScreen is Screen.HiddenFolders || currentScreen is Screen.HiddenPhotos) {
            viewModel.lockVault()
        }
        viewModel.navigateBack()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Screen Navigation Transition
        AnimatedContent(
            targetState = currentScreen,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "ScreenTransition",
            modifier = Modifier.fillMaxSize()
        ) { screen ->
            saveableStateHolder.SaveableStateProvider(key = screen) {
                when (screen) {
                is Screen.TabScreen -> {
                    when (screen.tab) {
                        MainTab.HOME -> HomeScreen(
                            items = activeItems,
                            categories = categories,
                            onNavigateToSearch = { viewModel.switchTab(MainTab.SEARCH) },
                            onNavigateToSettings = { viewModel.navigateTo(Screen.Settings) },
                            onNavigateToLibrary = { viewModel.navigateTo(Screen.Library) },
                            onNavigateToScan = { viewModel.navigateTo(Screen.Scan) },
                            onNavigateToRecycleBin = { viewModel.navigateTo(Screen.RecycleBin) },
                            onScreenshotClick = { item -> viewModel.navigateTo(Screen.Viewer(item.id)) },
                            onCategoryClick = { cat -> viewModel.navigateTo(Screen.CategoryDetail(cat.id)) },
                            isScanning = scanProgress.state.isRunning
                        )

                        MainTab.CATEGORIES -> CategoriesScreen(
                            categories = categories,
                            onCategoryClick = { cat -> viewModel.navigateTo(Screen.CategoryDetail(cat.id)) },
                            onCreateCategory = { name -> viewModel.repository.createCategory(name) },
                            onRenameCategory = { id, name -> viewModel.repository.renameCategory(id, name) },
                            onDeleteCategory = { id -> viewModel.repository.deleteCategory(id) },
                            onHideCategory = { id, hide -> if (hide) viewModel.hideCategory(id) else viewModel.unhideCategory(id) },
                            onHideCategories = { ids, hide -> if (hide) viewModel.hideCategories(ids.toList()) else viewModel.unhideCategories(ids.toList()) },
                            onMergeCategories = { sourceIds, targetId ->
                                sourceIds.filter { it != targetId }.forEach { sourceId ->
                                    viewModel.repository.mergeCategories(sourceId, targetId)
                                }
                            }
                        )

                        MainTab.SEARCH -> SearchScreen(
                            query = searchQuery,
                            onQueryChange = { viewModel.setSearchQuery(it) },
                            onSubmitSearch = { viewModel.submitSearch(it) },
                            results = searchResults,
                            searchMatches = searchMatches,
                            queryRefinements = queryRefinements,
                            searchHistory = searchHistory,
                            onClearHistory = { viewModel.clearSearchHistory() },
                            onRemoveHistoryItem = { viewModel.removeSearchHistoryItem(it) },
                            categories = categories,
                            collections = collections,
                            availableTags = allExistingTags,
                            filterCriteria = filterCriteria,
                            onApplyFilter = { viewModel.setFilter(it) },
                            onClearAllFilters = { viewModel.clearAllFilters() },
                            onRemoveCategoryFilter = { viewModel.removeCategoryFilter() },
                            onRemoveCollectionFilter = { viewModel.removeCollectionFilter() },
                            onRemoveFavoriteFilter = { viewModel.removeFavoriteFilter() },
                            onRemoveDateFilter = { viewModel.removeDateFilter() },
                            onRemoveImageTypeFilter = { viewModel.removeImageTypeFilter() },
                            onRemoveTagFilter = { viewModel.removeTagFilter() },
                            sortOrder = sortOrder,
                            onSelectSort = { viewModel.setSort(it) },
                            columns = gridColumns,
                            onScreenshotClick = { item -> viewModel.navigateTo(Screen.Viewer(item.id)) }
                        )

                        MainTab.COLLECTIONS -> CollectionsScreen(
                            collections = collections,
                            deletedCount = recycledItems.size,
                            onCollectionClick = { col -> viewModel.navigateTo(Screen.CollectionDetail(col.id)) },
                            onNavigateToRecycleBin = { viewModel.navigateTo(Screen.RecycleBin) },
                            onCreateCollection = { name, desc -> viewModel.repository.createCollection(name, desc) },
                            onRenameCollection = { id, name, desc -> viewModel.repository.renameCollection(id, name, desc) },
                            onDeleteCollection = { id -> viewModel.repository.deleteCollection(id) },
                            onHideCollection = { id, hide -> if (hide) viewModel.hideCollection(id) else viewModel.unhideCollection(id) },
                            onHideCollections = { ids, hide -> if (hide) viewModel.hideCollections(ids.toList()) else viewModel.unhideCollections(ids.toList()) },
                            onMergeCollections = { sourceIds, targetId ->
                                sourceIds.filter { it != targetId }.forEach { sourceId ->
                                    viewModel.repository.mergeCollections(sourceId, targetId)
                                }
                            }
                        )
                    }
                }

                is Screen.Library -> LibraryScreen(
                    items = activeItems,
                    categories = categories,
                    collections = collections,
                    allExistingTags = allExistingTags,
                    columns = gridColumns,
                    filterCriteria = filterCriteria,
                    onApplyFilter = { viewModel.setFilter(it) },
                    sortOrder = sortOrder,
                    onSelectSort = { viewModel.setSort(it) },
                    selectedIds = selectedItemIds,
                    isSelectionMode = isSelectionMode,
                    onToggleSelect = { id -> viewModel.toggleItemSelection(id) },
                    onSelectAllToggle = { items -> viewModel.selectAll(items) },
                    onCloseSelection = { viewModel.clearSelection() },
                    onFavoriteSelected = { viewModel.favoriteSelectedItems() },
                    onAddToCollectionSelected = { ids, colId -> viewModel.addToCollection(ids, colId) },
                    onMoveToCollectionSelected = { ids, colId -> viewModel.moveImagesToCollection(ids, null, colId) },
                    onCreateCollection = { name -> viewModel.repository.createCollection(name) },
                    onAssignCategorySelected = { ids, catId -> viewModel.assignCategory(ids, catId) },
                    onCreateAndAssignCategorySelected = { ids, catName -> viewModel.createAndAssignCategory(ids, catName) },
                    onAddTagsSelected = { ids, tags -> viewModel.addTagsToImages(ids, tags) },
                    onHideSelected = { ids -> viewModel.hideImages(ids) },
                    onUnhideSelected = { ids -> viewModel.unhideImages(ids) },
                    onDeleteSelected = { viewModel.moveSelectedToRecycleBin() },
                    onScreenshotClick = { item -> viewModel.navigateTo(Screen.Viewer(item.id)) },
                    onBackClick = { viewModel.navigateBack() },
                    isRefreshing = isRefreshing,
                    onRefresh = { viewModel.refreshLibrary() }
                )

                is Screen.CategoryDetail -> {
                    val category = categories.find { it.id == screen.categoryId }
                        ?: hiddenCategories.find { it.id == screen.categoryId }
                    val categoryItems = if (category?.isHidden == true) {
                        hiddenItems.filter {
                            it.categoryId == screen.categoryId ||
                            screen.categoryId in it.additionalCategoryIds ||
                            it.hiddenByFolderId == screen.categoryId
                        }
                    } else {
                        activeItems.filter {
                            it.categoryId == screen.categoryId ||
                            screen.categoryId in it.additionalCategoryIds
                        }
                    }
                    CategoryDetailScreen(
                        category = category,
                        items = categoryItems,
                        categories = categories,
                        collections = collections,
                        allExistingTags = allExistingTags,
                        columns = gridColumns,
                        onBackClick = { viewModel.navigateBack() },
                        onScreenshotClick = { item -> viewModel.navigateTo(Screen.Viewer(item.id)) },
                        onDeleteCategory = { id -> viewModel.repository.deleteCategory(id) },
                        onFavoriteSelected = { ids -> ids.forEach { viewModel.toggleFavorite(it) } },
                        onAddToCollectionSelected = { ids, colId -> viewModel.addToCollection(ids, colId) },
                        onMoveToCollectionSelected = { ids, colId -> viewModel.moveImagesToCollection(ids, null, colId) },
                        onCreateCollection = { name -> viewModel.repository.createCollection(name) },
                        onAssignCategorySelected = { ids, catId -> viewModel.assignCategory(ids, catId) },
                        onCreateAndAssignCategorySelected = { ids, catName -> viewModel.createAndAssignCategory(ids, catName) },
                        onAddTagsSelected = { ids, tags -> viewModel.addTagsToImages(ids, tags) },
                        onHideSelected = { ids -> viewModel.hideImages(ids) },
                        onUnhideSelected = { ids -> viewModel.unhideImages(ids) },
                        onRemoveFromCategorySelected = { ids ->
                            category?.id?.let { catId -> viewModel.removeCategoryFromImages(ids, catId) }
                        },
                        onDeleteSelected = { ids -> viewModel.moveToRecycleBin(ids) }
                    )
                }

                is Screen.CollectionDetail -> {
                    val collection = collections.find { it.id == screen.collectionId }
                        ?: hiddenCollections.find { it.id == screen.collectionId }
                    val collectionItems = if (collection?.isHidden == true) {
                        hiddenItems.filter {
                            when {
                                collection.isFavoriteCollection -> it.isFavorite
                                collection.isTaggedCollection || screen.collectionId == "col_tagged" -> it.tags.isNotEmpty()
                                else -> screen.collectionId in it.collectionIds || it.hiddenByFolderId == screen.collectionId
                            }
                        }
                    } else {
                        activeItems.filter {
                            when {
                                collection?.isFavoriteCollection == true -> it.isFavorite
                                collection?.isTaggedCollection == true || screen.collectionId == "col_tagged" -> it.tags.isNotEmpty()
                                else -> screen.collectionId in it.collectionIds
                            }
                        }
                    }
                    CollectionDetailScreen(
                        collection = collection,
                        items = collectionItems,
                        categories = categories,
                        collections = collections,
                        allExistingTags = allExistingTags,
                        columns = gridColumns,
                        onBackClick = { viewModel.navigateBack() },
                        onScreenshotClick = { item -> viewModel.navigateTo(Screen.Viewer(item.id)) },
                        onDeleteCollection = { id -> viewModel.repository.deleteCollection(id) },
                        onFavoriteSelected = { ids -> ids.forEach { viewModel.toggleFavorite(it) } },
                        onAddToCollectionSelected = { ids, colId -> viewModel.addToCollection(ids, colId) },
                        onMoveToCollectionSelected = { ids, targetColId ->
                            viewModel.moveImagesToCollection(ids, screen.collectionId, targetColId)
                        },
                        onCreateCollection = { name -> viewModel.repository.createCollection(name) },
                        onAssignCategorySelected = { ids, catId -> viewModel.assignCategory(ids, catId) },
                        onCreateAndAssignCategorySelected = { ids, catName -> viewModel.createAndAssignCategory(ids, catName) },
                        onAddTagsSelected = { ids, tags -> viewModel.addTagsToImages(ids, tags) },
                        onHideSelected = { ids -> viewModel.hideImages(ids) },
                        onUnhideSelected = { ids -> viewModel.unhideImages(ids) },
                        onRemoveFromCollectionSelected = { ids, colId ->
                            if (collection?.isTaggedCollection == true || screen.collectionId == "col_tagged") {
                                ids.forEach { viewModel.updateItemTags(it, emptyList()) }
                            } else {
                                viewModel.removeFromCollection(ids, colId)
                            }
                        },
                        onDeleteSelected = { ids -> viewModel.moveToRecycleBin(ids) }
                    )
                }

                is Screen.Viewer -> {
                    val item = allItems.find { it.id == screen.screenshotId }
                        ?: hiddenItems.find { it.id == screen.screenshotId }
                        ?: recycledItems.find { it.id == screen.screenshotId }
                    val currentItems = when {
                        hiddenItems.any { it.id == screen.screenshotId } -> hiddenItems
                        recycledItems.any { it.id == screen.screenshotId } -> recycledItems
                        else -> activeItems
                    }
                    ViewerScreen(
                        item = item,
                        items = currentItems,
                        categories = categories,
                        collections = collections,
                        allExistingTags = allExistingTags,
                        onBackClick = { viewModel.navigateBack() },
                        onNavigateToItem = { newId ->
                            viewModel.replaceCurrentScreen(Screen.Viewer(newId))
                        },
                        onToggleFavorite = { id -> viewModel.toggleFavorite(id) },
                        onMoveToRecycleBin = { id -> viewModel.moveToRecycleBin(id) },
                        onAssignCategory = { id, catId -> viewModel.repository.assignCategory(setOf(id), catId) },
                        onCreateAndAssignCategory = { id, catName -> viewModel.repository.createAndAssignCategory(id, catName) },
                        onAddToCollection = { id, colId -> viewModel.repository.addToCollection(setOf(id), colId) },
                        onMoveToCollection = { id, colId -> viewModel.repository.moveImagesToCollection(setOf(id), null, colId) },
                        onCreateCollection = { name -> viewModel.repository.createCollection(name) },
                        onUpdateTags = { id, tags -> viewModel.updateItemTags(id, tags) },
                        onRecordFeedback = { id, cat, top, notes -> viewModel.recordFeedback(id, cat, top, notes) },
                        onConfirmCategory = { id -> viewModel.confirmCategory(id) },
                        onRejectCategory = { id, catId -> viewModel.rejectCategory(id, catId) },
                        onMarkUncertain = { id -> viewModel.markClassificationUncertain(id) },
                        onFindSimilar = { id -> viewModel.navigateTo(Screen.SimilarImages(id)) },
                        onToggleHide = { id, hide ->
                            if (hide) viewModel.hideImages(setOf(id)) else viewModel.unhideImages(setOf(id))
                        }
                    )
                }

                is Screen.SimilarImages -> {
                    val targetItem = allItems.find { it.id == screen.targetImageId }
                    val similarResults = remember(screen.targetImageId) {
                        viewModel.getSimilarImagesDetailed(screen.targetImageId)
                    }
                    SimilarImagesScreen(
                        sourceItem = targetItem,
                        allSimilarResults = similarResults,
                        onBackClick = { viewModel.navigateBack() },
                        onScreenshotClick = { item -> viewModel.navigateTo(Screen.Viewer(item.id)) },
                        columns = gridColumns
                    )
                }

                is Screen.Scan -> ScanScreen(
                    scanProgress = scanProgress,
                    onStartScan = { viewModel.startScan() },
                    onPauseScan = { viewModel.pauseScan() },
                    onResumeScan = { viewModel.resumeScan() },
                    onCancelScan = { viewModel.cancelScan() },
                    onBackClick = { viewModel.navigateBack() }
                )

                is Screen.RecycleBin -> RecycleBinScreen(
                    items = recycledItems,
                    onRestoreItem = { id -> viewModel.restoreFromRecycleBin(id) },
                    onPermanentlyDeleteItem = { id -> viewModel.permanentlyDelete(id) },
                    onEmptyRecycleBin = { viewModel.emptyRecycleBin() },
                    onBackClick = { viewModel.navigateBack() }
                )

                is Screen.Settings -> SettingsScreen(
                    currentThemeMode = themeMode,
                    onSectionClick = { key -> viewModel.navigateTo(Screen.SettingsSectionDetail(key)) },
                    onBackClick = { viewModel.navigateBack() }
                )

                is Screen.SettingsSectionDetail -> SettingsSectionDetailScreen(
                    sectionKey = screen.sectionKey,
                    viewModel = viewModel,
                    onNavigateToBackup = { viewModel.navigateTo(Screen.BackupRestore) },
                    onNavigateToHiddenFolders = { viewModel.navigateTo(Screen.HiddenFolders) },
                    onNavigateToHiddenPhotos = { viewModel.navigateTo(Screen.HiddenPhotos) },
                    onBackClick = { viewModel.navigateBack() }
                )

                is Screen.HiddenFolders -> HiddenFoldersScreen(
                    hiddenCategories = hiddenCategories,
                    hiddenCollections = hiddenCollections,
                    onCategoryClick = { cat -> viewModel.navigateTo(Screen.CategoryDetail(cat.id)) },
                    onCollectionClick = { col -> viewModel.navigateTo(Screen.CollectionDetail(col.id)) },
                    onUnhideCategory = { id -> viewModel.unhideCategory(id) },
                    onUnhideCollection = { id -> viewModel.unhideCollection(id) },
                    onDeleteCategory = { id -> viewModel.repository.deleteCategory(id) },
                    onDeleteCollection = { id -> viewModel.repository.deleteCollection(id) },
                    onBackClick = {
                        viewModel.lockVault()
                        viewModel.navigateBack()
                    }
                )

                is Screen.HiddenPhotos -> HiddenPhotosScreen(
                    items = hiddenItems,
                    columns = gridColumns,
                    onBackClick = {
                        viewModel.lockVault()
                        viewModel.navigateBack()
                    },
                    onScreenshotClick = { item -> viewModel.navigateTo(Screen.Viewer(item.id)) },
                    onUnhideSelected = { ids -> viewModel.unhideImages(ids) },
                    onDeleteSelected = { ids -> viewModel.moveToRecycleBin(ids) }
                )

                is Screen.BackupRestore -> BackupRestoreScreen(
                    viewModel = viewModel,
                    onBackClick = { viewModel.navigateBack() }
                )
            }
        }
    }

        // Floating Bottom Navigation (Only visible on top-level tabs and when not in selection mode)
        if (currentScreen is Screen.TabScreen && !isSelectionMode) {
            FloatingBottomNavigation(
                selectedTab = currentTab,
                onTabSelected = { tab -> viewModel.switchTab(tab) },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}
