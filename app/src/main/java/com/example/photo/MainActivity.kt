package com.example.photo

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.activity.ComponentActivity
import androidx.activity.viewModels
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import kotlin.math.abs
import kotlinx.coroutines.flow.drop
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.photo.engine.performance.AutoIndexWorker
import com.example.photo.engine.performance.ScreenshotScanWorker
import com.example.photo.engine.service.NotificationHelper
import com.example.photo.engine.update.UpdateCheckWorker
import com.example.photo.engine.update.UpdateConfig
import com.example.photo.navigation.MainTab
import com.example.photo.navigation.Screen
import com.example.photo.ui.components.FloatingBottomNavigation
import com.example.photo.ui.components.UpdateDialog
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
    private var isContentObserverRegistered = false
    private var viewModelRef: MainViewModel? = null
    private val mainViewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val onCreateStartMs = android.os.SystemClock.elapsedRealtime()
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        viewModelRef = mainViewModel
        splashScreen.setKeepOnScreenCondition { !mainViewModel.isInitialReady.value }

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

        // Initialize high-performance Coil ImageLoader singleton (25% RAM cache, 250MB disk cache)
        AppImageLoader.get(this)

        setContent {
            val viewModel = mainViewModel
            val themeMode by viewModel.themeMode.collectAsState()
            val homeUiState by viewModel.homeUiState.collectAsState()

            LaunchedEffect(Unit) {
                handleIntent(intent)
            }

            // Defer WorkManager scheduling, delta sync, and update check until after initial Home frame draws
            // so Splash -> Home cold start stays well below 2.0s without SQLite/WorkManager contention.
            LaunchedEffect(homeUiState.isReady) {
                if (homeUiState.isReady) {
                    kotlinx.coroutines.delay(500L)
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        try {
                            NotificationHelper.ensureAllChannels(applicationContext)
                            AutoIndexWorker.scheduleContentTrigger(applicationContext)
                            ScreenshotScanWorker.schedulePeriodicScan(applicationContext, intervalHours = 6)
                            UpdateCheckWorker.schedulePeriodicCheck(applicationContext)
                        } catch (_: Exception) {}
                    }
                    viewModel.runStartupDeltaSync()
                    viewModel.checkForAppUpdate(userInitiated = false)
                }
            }

            PhotoTheme(themeMode = themeMode) {
                PhotoAppContent(viewModel = viewModel)
            }
        }
        android.util.Log.i(
            "StartupPerf",
            "MainActivity.onCreate completed in ${android.os.SystemClock.elapsedRealtime() - onCreateStartMs}ms"
        )
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: android.content.Intent?) {
        if (intent == null) return
        if (intent.getStringExtra("navigate_to") == "scan") {
            intent.removeExtra("navigate_to")
            viewModelRef?.navigateTo(Screen.Scan)
        }
        val categoryId = intent.getStringExtra(NotificationHelper.EXTRA_OPEN_CATEGORY_ID)
        if (!categoryId.isNullOrBlank()) {
            intent.removeExtra(NotificationHelper.EXTRA_OPEN_CATEGORY_ID)
            viewModelRef?.openCategoryFromNotification(categoryId)
        }
        if (intent.getBooleanExtra(NotificationHelper.EXTRA_OPEN_RECENTLY_ADDED, false)) {
            intent.removeExtra(NotificationHelper.EXTRA_OPEN_RECENTLY_ADDED)
            viewModelRef?.openRecentlyAddedFromNotification()
        }
        if (intent.getBooleanExtra(UpdateConfig.EXTRA_OPEN_UPDATE_DIALOG, false)) {
            intent.removeExtra(UpdateConfig.EXTRA_OPEN_UPDATE_DIALOG)
            viewModelRef?.openUpdateDialogAndCheck()
        }
    }

    override fun onStart() {
        super.onStart()
        val observer = contentObserver ?: return
        if (!isContentObserverRegistered) {
            try {
                contentResolver.registerContentObserver(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    true,
                    observer
                )
                isContentObserverRegistered = true
            } catch (_: Exception) {}
        }
    }

    override fun onStop() {
        super.onStop()
        val observer = contentObserver
        if (observer != null && isContentObserverRegistered) {
            try {
                contentResolver.unregisterContentObserver(observer)
            } catch (_: Exception) {}
            isContentObserverRegistered = false
        }
        viewModelRef?.lockVault()
    }

    override fun onDestroy() {
        super.onDestroy()
        val observer = contentObserver
        if (observer != null && isContentObserverRegistered) {
            try {
                contentResolver.unregisterContentObserver(observer)
            } catch (_: Exception) {}
            isContentObserverRegistered = false
        }
    }
}

private object RootTabsNavigationKey

@Composable
fun PhotoAppContent(viewModel: MainViewModel) {
    val currentScreen by viewModel.currentScreen.collectAsState()
    val backStack by viewModel.backStack.collectAsState()
    val currentTab by viewModel.currentTab.collectAsState()
    val themeMode by viewModel.themeMode.collectAsState()
    val gridColumns by viewModel.gridColumns.collectAsState()

    // Core Data
    val homeUiState by viewModel.homeUiState.collectAsState()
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

    val context = LocalContext.current

    // Scoped Storage consent request launcher
    val consentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.onConsentResult(result.resultCode == Activity.RESULT_OK)
    }

    // Install unknown apps settings launcher (resumes APK installation automatically on return)
    val installPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.onInstallPermissionSettingsReturned()
    }

    // Graceful runtime POST_NOTIFICATIONS request on Android 13+ for update & scan notifications
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* handled gracefully regardless of grant result */ }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.intentSenderRequest.collect { request ->
            consentLauncher.launch(request)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.launchApkInstallEvent.collect { installIntent ->
            try {
                context.startActivity(installIntent)
            } catch (_: Exception) {}
        }
    }

    LaunchedEffect(Unit) {
        viewModel.requestInstallPermissionEvent.collect { settingsIntent ->
            try {
                installPermissionLauncher.launch(settingsIntent)
            } catch (_: Exception) {}
        }
    }

    // App Update & Smart Activity Banner State
    val availableUpdate by viewModel.availableUpdateRelease.collectAsState()
    val updateUiState by viewModel.updateUiState.collectAsState()
    val isUpdateDialogVisible by viewModel.isUpdateDialogVisible.collectAsState()
    val latestActivityBanner by viewModel.latestActivityBanner.collectAsState()

    // Search and Filters
    val searchQuery by viewModel.searchQuery.collectAsState()
    val searchUiState by viewModel.searchUiState.collectAsState()
    val searchResults = searchUiState.searchResults
    val searchMatches = searchUiState.searchMatches
    val queryRefinements by viewModel.queryRefinements.collectAsState()
    val searchHistory by viewModel.searchHistory.collectAsState()
    val filterCriteria by viewModel.filterCriteria.collectAsState()
    val sortOrder by viewModel.sortOrder.collectAsState()

    // Multi-Selection (global item selection + tab-local folder selection)
    val selectedItemIds by viewModel.selectedItemIds.collectAsState()
    val isSelectionMode by viewModel.isSelectionMode.collectAsState()
    var isCategoriesSelectionActive by remember { mutableStateOf(false) }
    var isCollectionsSelectionActive by remember { mutableStateOf(false) }
    val isTabMultiSelectActive = isSelectionMode || isCategoriesSelectionActive || isCollectionsSelectionActive

    val saveableStateHolder = rememberSaveableStateHolder()
    val tabs = remember { MainTab.values().toList() }
    val isOnRootTabs = currentScreen is Screen.TabScreen
    val pagerState = rememberPagerState(
        initialPage = currentTab.ordinal.coerceIn(0, tabs.lastIndex),
        pageCount = { tabs.size }
    )
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    var isProgrammaticTabScroll by remember { mutableStateOf(false) }
    var preferAnimateBackToHome by remember { mutableStateOf(false) }
    var pagerOffscreenReady by remember { mutableStateOf(false) }

    // Pre-warm adjacent HorizontalPager tab only after initial Home frame renders cleanly
    LaunchedEffect(homeUiState.isReady) {
        if (homeUiState.isReady && !pagerOffscreenReady) {
            androidx.compose.runtime.withFrameNanos { }
            pagerOffscreenReady = true
        }
    }

    // Bidirectional Sync (Swipe -> ViewModel): update currentTab once HorizontalPager settles on a new page
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .drop(1)
            .collect { settledPage ->
                if (!isProgrammaticTabScroll && viewModel.currentScreen.value is Screen.TabScreen) {
                    val swipedTab = tabs.getOrNull(settledPage) ?: return@collect
                    if (viewModel.currentTab.value != swipedTab) {
                        viewModel.switchTab(swipedTab)
                    }
                }
            }
    }

    // Bidirectional Sync (Pill tap / Home Search shortcut / System Back -> HorizontalPager)
    LaunchedEffect(currentTab, isOnRootTabs) {
        if (isOnRootTabs && pagerState.currentPage != currentTab.ordinal) {
            val targetPage = currentTab.ordinal.coerceIn(0, tabs.lastIndex)
            val shouldAnimate = preferAnimateBackToHome || abs(pagerState.currentPage - targetPage) <= 1
            isProgrammaticTabScroll = true
            try {
                if (shouldAnimate) {
                    pagerState.animateScrollToPage(targetPage)
                } else {
                    pagerState.scrollToPage(targetPage)
                }
            } finally {
                preferAnimateBackToHome = false
                isProgrammaticTabScroll = false
            }
        }
    }

    // Auto-hide soft keyboard whenever swiping/navigating away from the Search tab
    LaunchedEffect(pagerState.currentPage, isOnRootTabs) {
        if (!isOnRootTabs || pagerState.currentPage != MainTab.SEARCH.ordinal) {
            focusManager.clearFocus()
            keyboardController?.hide()
        }
    }

    val activeBottomTab by remember {
        derivedStateOf {
            val pageIndex = if (pagerState.isScrollInProgress) {
                pagerState.targetPage
            } else {
                pagerState.currentPage
            }
            tabs.getOrElse(pageIndex) { currentTab }
        }
    }

    // System Back Navigation
    // Priority 1: Clear multi-selection mode if active across the app
    BackHandler(enabled = isSelectionMode) {
        viewModel.clearSelection()
    }

    // Priority 2: Step back 1 screen at a time through the LIFO back stack (animating back to Home tab first)
    val canNavigateBack = backStack.size > 1 || currentScreen != Screen.TabScreen(MainTab.HOME)
    BackHandler(enabled = !isSelectionMode && canNavigateBack) {
        if (currentScreen is Screen.HiddenFolders || currentScreen is Screen.HiddenPhotos) {
            viewModel.lockVault()
        }
        if (currentScreen is Screen.TabScreen && currentTab != MainTab.HOME) {
            preferAnimateBackToHome = true
        }
        viewModel.navigateBack()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val transitionTarget: Any = if (currentScreen is Screen.TabScreen) {
            RootTabsNavigationKey
        } else {
            currentScreen
        }

        // Screen Navigation Transition
        AnimatedContent(
            targetState = transitionTarget,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "ScreenTransition",
            modifier = Modifier.fillMaxSize()
        ) { target ->
            val saveableKey = if (target === RootTabsNavigationKey) "ROOT_TABS" else target
            saveableStateHolder.SaveableStateProvider(key = saveableKey) {
                if (target === RootTabsNavigationKey) {
                    HorizontalPager(
                        state = pagerState,
                        beyondViewportPageCount = if (pagerOffscreenReady) 1 else 0,
                        userScrollEnabled = !isTabMultiSelectActive,
                        key = { page -> tabs[page].name },
                        modifier = Modifier.fillMaxSize()
                    ) { page ->
                        when (tabs[page]) {
                            MainTab.HOME -> HomeScreen(
                                items = homeUiState.items,
                                categories = homeUiState.categories,
                                isInitialLoadComplete = homeUiState.isReady,
                                hasCompletedInitialScan = homeUiState.hasCompletedInitialScan,
                                totalIndexedCount = homeUiState.totalIndexedCount,
                                onNavigateToSearch = { viewModel.switchTab(MainTab.SEARCH) },
                                onNavigateToSettings = { viewModel.navigateTo(Screen.Settings) },
                                onNavigateToLibrary = { viewModel.navigateTo(Screen.Library) },
                                onNavigateToScan = { viewModel.navigateTo(Screen.Scan) },
                                onNavigateToRecycleBin = { viewModel.navigateTo(Screen.RecycleBin) },
                                onScreenshotClick = { item -> viewModel.openViewer(item.id, homeUiState.items.take(10)) },
                                onScreenshotWithContextClick = { item, list -> viewModel.openViewer(item.id, list) },
                                onCategoryClick = { cat -> viewModel.navigateTo(Screen.CategoryDetail(cat.id)) },
                                isScanning = scanProgress.state.isRunning,
                                latestActivityBanner = latestActivityBanner,
                                onActivityBannerClick = { banner ->
                                    if (banner.categoryId != null) {
                                        viewModel.openCategoryFromNotification(banner.categoryId)
                                    } else {
                                        viewModel.openRecentlyAddedFromNotification()
                                    }
                                },
                                onDismissActivityBanner = { viewModel.dismissActivityBanner() }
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
                                    viewModel.mergeCategories(sourceIds, targetId)
                                },
                                onMergeCategoriesToNew = { sourceIds, newName ->
                                    viewModel.mergeCategories(sourceIds, null, newName)
                                },
                                onSelectionModeChange = { isCategoriesSelectionActive = it }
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
                                isSearching = searchUiState.isSearching,
                                searchProgress = searchUiState.searchProgress,
                                columns = gridColumns,
                                onScreenshotClick = { item -> viewModel.openViewer(item.id, searchResults) },
                                onScreenshotWithContextClick = { item, list -> viewModel.openViewer(item.id, list) }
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
                                    viewModel.mergeCollections(sourceIds, targetId)
                                },
                                onMergeCollectionsToNew = { sourceIds, newName ->
                                    viewModel.mergeCollections(sourceIds, null, newName)
                                },
                                onSelectionModeChange = { isCollectionsSelectionActive = it }
                            )
                        }
                    }
                } else {
                    when (val screen = target as Screen) {
                        is Screen.TabScreen -> Unit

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
                    onScreenshotClick = { item -> viewModel.openViewer(item.id, activeItems) },
                    onScreenshotWithContextClick = { item, list -> viewModel.openViewer(item.id, list) },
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
                        onScreenshotClick = { item -> viewModel.openViewer(item.id, categoryItems) },
                        onScreenshotWithContextClick = { item, list -> viewModel.openViewer(item.id, list) },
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
                        onScreenshotClick = { item -> viewModel.openViewer(item.id, collectionItems) },
                        onScreenshotWithContextClick = { item, list -> viewModel.openViewer(item.id, list) },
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
                    val fallbackPool = when {
                        hiddenItems.any { it.id == screen.screenshotId } -> hiddenItems
                        recycledItems.any { it.id == screen.screenshotId } -> recycledItems
                        else -> activeItems
                    }
                    val itemMap = remember(allItems, hiddenItems, recycledItems) {
                        (allItems + hiddenItems + recycledItems).associateBy { it.id }
                    }
                    val contextIds = remember(screen.contextKey) {
                        viewModel.getViewerContextIds(screen.contextKey)
                    }
                    val currentItems = remember(contextIds, itemMap, fallbackPool, screen.screenshotId) {
                        val resolved = contextIds.mapNotNull { itemMap[it] }
                        if (resolved.any { it.id == screen.screenshotId }) {
                            resolved
                        } else {
                            fallbackPool
                        }
                    }
                    val initialIndex = remember(currentItems, screen.screenshotId) {
                        currentItems.indexOfFirst { it.id == screen.screenshotId }.coerceAtLeast(0)
                    }
                    ViewerScreen(
                        item = item,
                        items = currentItems,
                        initialIndex = initialIndex,
                        categories = categories,
                        collections = collections,
                        allExistingTags = allExistingTags,
                        onBackClick = { viewModel.navigateBack() },
                        onNavigateToItem = { newId ->
                            viewModel.replaceCurrentScreen(Screen.Viewer(newId, screen.contextKey))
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
                        onScreenshotClick = { item -> viewModel.openViewer(item.id, similarResults.map { it.image }) },
                        onScreenshotWithContextClick = { item, list -> viewModel.openViewer(item.id, list) },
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
                    onBackClick = { viewModel.navigateBack() },
                    onScreenshotWithContextClick = { item, list -> viewModel.openViewer(item.id, list) }
                )

                is Screen.Settings -> SettingsScreen(
                    currentThemeMode = themeMode,
                    availableUpdate = availableUpdate,
                    updateUiState = updateUiState,
                    onSectionClick = { key -> viewModel.navigateTo(Screen.SettingsSectionDetail(key)) },
                    onAppUpdateClick = { viewModel.openUpdateDialogAndCheck() },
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
                    onScreenshotClick = { item -> viewModel.openViewer(item.id, hiddenItems) },
                    onScreenshotWithContextClick = { item, list -> viewModel.openViewer(item.id, list) },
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
        }

        // Floating Bottom Navigation (Only visible on top-level tabs and when not in selection mode)
        if (currentScreen is Screen.TabScreen && !isSelectionMode) {
            FloatingBottomNavigation(
                selectedTab = activeBottomTab,
                onTabSelected = { tab ->
                    preferAnimateBackToHome = false
                    viewModel.switchTab(tab)
                },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }

        // In-App GitHub Releases Update Modal
        if (isUpdateDialogVisible) {
            UpdateDialog(
                uiState = updateUiState,
                onUpdateNowClick = { viewModel.startUpdateDownloadAndInstall() },
                onInstallApkClick = { viewModel.triggerPendingApkInstallOrPermission() },
                onRequestInstallPermissionClick = { viewModel.requestInstallUnknownAppsPermission() },
                onRetryCheckClick = { viewModel.checkForAppUpdate(userInitiated = true) },
                onCancelDownloadClick = { viewModel.cancelUpdateDownload() },
                onDismissClick = { viewModel.dismissUpdateDialog() }
            )
        }
    }
}
