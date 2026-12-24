package com.example.photo

import android.Manifest
import android.accounts.AccountManager
import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import com.example.photo.engine.ingestion.InstantMediaSyncEngine
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.activity.viewModels
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.example.photo.engine.cloud.GooglePhotosBridge
import com.example.photo.engine.cloud.OAuthLaunchStep
import com.example.photo.engine.player.LocalIsInPictureInPictureMode
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.zIndex
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.photo.engine.performance.AutoIndexWorker
import com.example.photo.engine.performance.ScreenshotScanWorker
import com.example.photo.engine.service.NotificationHelper
import com.example.photo.engine.update.UpdateCheckWorker
import com.example.photo.engine.update.UpdateConfig
import com.example.photo.navigation.MainTab
import com.example.photo.navigation.Screen
import com.example.photo.ui.components.CreateNewAction
import com.example.photo.ui.components.FloatingBottomNavigation
import com.example.photo.ui.components.GlimpseNotificationBannerOverlay
import com.example.photo.ui.components.GridMultiSelectActions
import com.example.photo.ui.components.LocalThumbnailBoundsRegistry
import com.example.photo.ui.components.ThumbnailBoundsRegistry
import com.example.photo.ui.components.VaultUnlockDialog
import com.example.photo.ui.screens.backup.BackupRestoreScreen
import com.example.photo.ui.screens.categories.CategoriesScreen
import com.example.photo.ui.screens.categories.CategoryDetailScreen
import com.example.photo.ui.screens.collections.AlbumsScreen
import com.example.photo.ui.screens.collections.AllPeopleScreen
import com.example.photo.ui.screens.collections.CollectionDetailScreen
import com.example.photo.ui.screens.collections.CollectionsScreen
import com.example.photo.ui.screens.collections.CollectionsSectionSeeAllScreen
import com.example.photo.ui.screens.collections.DeviceFolderDetailScreen
import com.example.photo.ui.screens.collections.DeviceFoldersScreen
import com.example.photo.ui.screens.collections.DocumentsScreen
import com.example.photo.ui.screens.collections.DuplicatesScreen
import com.example.photo.ui.screens.collections.BlurryPhotosScreen
import com.example.photo.ui.screens.collections.FailedImagesScreen
import com.example.photo.ui.screens.collections.LargeVideosHelper
import com.example.photo.ui.screens.collections.LargeVideosScreen
import com.example.photo.ui.screens.collections.GifsCollectionHelper
import com.example.photo.ui.screens.collections.GifsScreen
import com.example.photo.ui.screens.collections.SavedNotesScreen
import com.example.photo.engine.db.dao.MediaAnnotationDao
import com.example.photo.engine.db.dao.SavedNoteEntry
import com.example.photo.ui.screens.collections.HubItemsGridScreen
import com.example.photo.ui.screens.collections.LargePhotosCompressionScreen
import com.example.photo.ui.screens.collections.MomentDetailWithSlideshowScreen
import com.example.photo.ui.screens.collections.MomentsScreen
import com.example.photo.ui.screens.collections.OldImagesScreen
import com.example.photo.ui.screens.collections.PeopleInMemoriesScreen
import com.example.photo.ui.screens.collections.PersonDetailScreen
import com.example.photo.ui.screens.viewer.FaceFeedbackScreen
import com.example.photo.ui.screens.collections.SimilarPhotosScreen
import com.example.photo.ui.screens.collections.VideoFolderDetailScreen
import com.example.photo.ui.screens.collections.VideosGridScreen
import com.example.photo.ui.screens.collections.VideosScreen
import com.example.photo.engine.cloud.B2VaultManager
import com.example.photo.engine.db.dao.CloudProvider
import com.example.photo.ui.screens.cloud.CloudAccountSwitcherSheet
import com.example.photo.ui.screens.cloud.ConnectBackblazeB2Sheet
import com.example.photo.ui.screens.cloud.GooglePhotosHubScreen
import com.example.photo.ui.screens.cloud.TakeoutExportLauncherSheet
import com.example.photo.ui.screens.creative.CollageMakerScreen
import com.example.photo.ui.screens.creative.GifAnimationMakerScreen
import com.example.photo.ui.screens.creative.HighlightReelScreen
import com.example.photo.ui.screens.creative.MoodsStudioScreen
import com.example.photo.ui.screens.creative.PromptStudioScreen
import com.example.photo.ui.screens.creative.PdfDocumentMakerScreen
import com.example.photo.ui.screens.organizer.SwipeOrganizerScreen
import com.example.photo.ui.screens.editor.ImageEditorScreen
import com.example.photo.ui.screens.home.HomeScreen
import com.example.photo.ui.screens.home.NotificationsScreen
import com.example.photo.ui.screens.library.LibraryScreen
import com.example.photo.ui.screens.player.VideoPlayerScreen
import com.example.photo.ui.screens.recyclebin.RecycleBinScreen
import com.example.photo.ui.screens.scan.ScanScreen
import com.example.photo.ui.screens.search.SearchScreen
import com.example.photo.ui.screens.settings.HiddenFoldersScreen
import com.example.photo.ui.screens.settings.HiddenPhotosScreen
import com.example.photo.ui.screens.settings.HiddenVideosScreen
import com.example.photo.ui.screens.settings.SettingsScreen
import com.example.photo.ui.screens.settings.SettingsSectionDetailScreen
import com.example.photo.ui.screens.settings.SmartSidebarSettingsScreen
import com.example.photo.ui.screens.settings.SpaceManagerScreen
import com.example.photo.ui.screens.similar.SimilarImagesScreen
import com.example.photo.ui.screens.viewer.ViewerScreen
import com.example.photo.ui.theme.PhotoTheme
import com.example.photo.ui.viewmodel.MainViewModel
import com.example.photo.util.AppImageLoader
import com.example.photo.util.PermissionManager

class MainActivity : FragmentActivity() {
    private var viewModelRef: MainViewModel? = null
    private val mainViewModel: MainViewModel by viewModels()
    internal var shouldAutoEnterPip: Boolean = false
    internal var activePipParamsProvider: (() -> android.app.PictureInPictureParams)? = null
    private var lastAppliedPipSignature: String? = null

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level == android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
            level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
        ) {
            runCatching { AppImageLoader.get(this).memoryCache?.clear() }
            runCatching { com.example.photo.engine.cloud.CloudImageLoader.get(this).memoryCache?.clear() }
            runCatching { com.example.photo.engine.ai.AiResourceLifecycleCoordinator.onTrimMemory(level) }
        }
    }

    internal fun updateAutoPipConfig(
        autoEnter: Boolean,
        paramsProvider: (() -> android.app.PictureInPictureParams)?,
        forceActionUpdate: Boolean = false
    ) {
        shouldAutoEnterPip = autoEnter
        activePipParamsProvider = paramsProvider
        val inPipNow = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode
        val builtParams = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            paramsProvider?.invoke()
        } else null
        val ratioKey = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && builtParams != null) {
            // Read aspect ratio from provider params if available via string hash of core values
            builtParams.toString()
        } else "none"
        val signature = "$autoEnter|$ratioKey"
        // Skip redundant calls when nothing changed, and skip non-action updates while already in PiP
        // unless the aspect ratio itself changed (e.g., switching portrait <-> landscape video).
        if (!forceActionUpdate && signature == lastAppliedPipSignature) {
            return
        }
        val aspectToken = ratioKey.substringAfter("aspectRatio=", "").substringBefore(" ")
        val lastAspectToken = lastAppliedPipSignature
            ?.substringAfter("aspectRatio=", "")
            ?.substringBefore(" ")
        val aspectChanged = aspectToken != lastAspectToken
        if (inPipNow && !forceActionUpdate && !aspectChanged) {
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val params = builtParams
                ?: android.app.PictureInPictureParams.Builder()
                    .setAutoEnterEnabled(false)
                    .build()
            try {
                setPictureInPictureParams(params)
                lastAppliedPipSignature = signature
                android.util.Log.i("GlimpsePip", "setPictureInPictureParams autoEnter=$autoEnter inPip=$inPipNow force=$forceActionUpdate")
            } catch (t: Throwable) {
                android.util.Log.e("GlimpsePip", "setPictureInPictureParams failed (autoEnter=$autoEnter)", t)
                runCatching {
                    setPictureInPictureParams(
                        android.app.PictureInPictureParams.Builder()
                            .setAutoEnterEnabled(autoEnter)
                            .build()
                    )
                }
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && builtParams != null) {
            try {
                setPictureInPictureParams(builtParams)
                lastAppliedPipSignature = signature
            } catch (t: Throwable) {
                android.util.Log.e("GlimpsePip", "setPictureInPictureParams(O) failed", t)
            }
        }
    }

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.example.photo.ui.theme.AppLanguageManager.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val onCreateStartMs = android.os.SystemClock.elapsedRealtime()
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        viewModelRef = mainViewModel
        val pendingStealthStack = com.example.photo.engine.security.RecentsStealthController.consumePendingBackStack()
        if (savedInstanceState != null || !pendingStealthStack.isNullOrEmpty()) {
            // Skip custom animated splash on Activity recreation, rotation, theme change, or Recents restore
            mainViewModel.markSplashCompleted()
        }
        if (!pendingStealthStack.isNullOrEmpty()) {
            mainViewModel.restoreBackStack(pendingStealthStack)
        } else {
            val stealthRoute = intent?.getStringExtra(
                com.example.photo.engine.security.RecentsStealthController.EXTRA_STEALTH_ROUTE
            )
            if (!stealthRoute.isNullOrBlank()) {
                intent?.removeExtra(
                    com.example.photo.engine.security.RecentsStealthController.EXTRA_STEALTH_ROUTE
                )
                mainViewModel.restoreStealthRoute(stealthRoute)
            }
        }
        val initialVaultActive = com.example.photo.engine.security.RecentsStealthController.isVaultSessionActive(
            mainViewModel.backStack.value,
            mainViewModel.currentScreen.value
        )
        val initialExclude = com.example.photo.engine.security.RecentsStealthController.shouldStealthExcludeFromRecents(
            hideFromRecentsEnabled = mainViewModel.hideAppInRecents.value,
            autoHideVaultInRecents = mainViewModel.autoHideVaultInRecents.value,
            isInVaultSession = initialVaultActive
        )
        com.example.photo.engine.security.RecentsStealthController.applyWindowSecureFlag(
            activity = this,
            enableSecure = com.example.photo.engine.security.RecentsStealthController.shouldApplyFlagSecure(
                shouldExcludeFromRecents = initialExclude,
                isInVaultSession = initialVaultActive
            )
        )
        splashScreen.setKeepOnScreenCondition { false }
        splashScreen.setOnExitAnimationListener { splashScreenView ->
            splashScreenView.remove()
        }

        // Initialize high-performance Coil ImageLoader singleton (25% RAM cache, 250MB disk cache)
        AppImageLoader.get(this)

        setContent {
            val viewModel = mainViewModel
            val themeMode by viewModel.themeMode.collectAsState()
            val homeUiState by viewModel.homeUiState.collectAsState()
            val hideFromRecents by viewModel.hideAppInRecents.collectAsState()
            val autoHideVaultInRecents by viewModel.autoHideVaultInRecents.collectAsState()
            val liveScreen by viewModel.currentScreen.collectAsState()
            val liveBackStack by viewModel.backStack.collectAsState()

            LaunchedEffect(hideFromRecents, autoHideVaultInRecents, liveScreen, liveBackStack) {
                com.example.photo.engine.security.RecentsStealthController.syncActivityStealthState(
                    activity = this@MainActivity,
                    hideFromRecentsEnabled = hideFromRecents,
                    autoHideVaultInRecents = autoHideVaultInRecents,
                    backStack = liveBackStack,
                    currentScreen = liveScreen
                )
            }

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
                    val sidebarCfg = viewModel.smartSidebarConfig.value
                    if (sidebarCfg.isEnabled && android.provider.Settings.canDrawOverlays(applicationContext)) {
                        com.example.photo.engine.service.SmartSidebarService.start(applicationContext)
                    }
                }
            }

            var isInPipMode by remember {
                mutableStateOf(
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode
                )
            }
            DisposableEffect(this@MainActivity) {
                val pipListener = androidx.core.util.Consumer<androidx.core.app.PictureInPictureModeChangedInfo> { info ->
                    isInPipMode = info.isInPictureInPictureMode
                }
                addOnPictureInPictureModeChangedListener(pipListener)
                onDispose {
                    removeOnPictureInPictureModeChangedListener(pipListener)
                }
            }

            val splashVisible by viewModel.splashOverlayVisible.collectAsState()
            val splashReplayToken by viewModel.splashReplayToken.collectAsState()

            CompositionLocalProvider(LocalIsInPictureInPictureMode provides isInPipMode) {
                PhotoTheme(themeMode = themeMode) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        PhotoAppContent(viewModel = viewModel)
                        com.example.photo.ui.screens.splash.GlimpseAnimatedSplashScreen(
                            visible = splashVisible,
                            replayTrigger = splashReplayToken,
                            onAnimationFinished = { viewModel.markSplashCompleted() },
                            modifier = Modifier
                                .fillMaxSize()
                                .zIndex(99f)
                        )
                    }
                }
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

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // On API 31+ (Android 12+), setAutoEnterEnabled(true) handles entering PiP automatically
        // during the Home transition. Calling enterPictureInPictureMode() again here double-enters
        // PiP and glitches the SystemUI window sizing/expand state on Android 15.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            android.util.Log.i(
                "GlimpsePip",
                "onUserLeaveHint skipped on API 31+ (handled by autoEnterEnabled=$shouldAutoEnterPip)"
            )
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && shouldAutoEnterPip) {
            val provider = activePipParamsProvider ?: return
            try {
                val entered = enterPictureInPictureMode(provider())
                android.util.Log.i("GlimpsePip", "enterPictureInPictureMode returned=$entered")
            } catch (t: Throwable) {
                android.util.Log.e("GlimpsePip", "enterPictureInPictureMode failed, retrying minimal params", t)
                runCatching {
                    val minimal = android.app.PictureInPictureParams.Builder()
                        .setAspectRatio(android.util.Rational(16, 9))
                        .build()
                    enterPictureInPictureMode(minimal)
                }.onFailure { retryErr ->
                    android.util.Log.e("GlimpsePip", "Minimal enterPictureInPictureMode retry failed", retryErr)
                }
            }
        }
    }

    private fun handleIntent(intent: android.content.Intent?) {
        if (intent == null) return
        val incomingUri = intent.data
        if (incomingUri != null &&
            incomingUri.scheme.equals(com.example.photo.engine.share.ShareLinkGenerator.APP_LINK_SCHEME, ignoreCase = true) &&
            incomingUri.host.equals(com.example.photo.engine.share.ShareLinkGenerator.APP_LINK_HOST, ignoreCase = true) &&
            incomingUri.path?.startsWith(com.example.photo.engine.share.ShareLinkGenerator.APP_LINK_PATH_PREFIX) == true
        ) {
            intent.data = null
            when (val parsed = com.example.photo.engine.share.ShareLinkGenerator.parseIncomingAppLink(incomingUri)) {
                is com.example.photo.engine.share.ShareLinkParseResult.Valid -> {
                    android.widget.Toast.makeText(
                        this,
                        "Opening private share session (${parsed.sessionId.take(10)}…). Expires in ${parsed.remainingSeconds}s.",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
                is com.example.photo.engine.share.ShareLinkParseResult.Expired -> {
                    android.widget.Toast.makeText(
                        this,
                        "This private share link has expired.",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
                is com.example.photo.engine.share.ShareLinkParseResult.Invalid -> {
                    android.widget.Toast.makeText(
                        this,
                        "Invalid or incomplete share link: ${parsed.reason}",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
            }
            return
        }
        if (incomingUri != null &&
            incomingUri.scheme.equals("glimpse", ignoreCase = true) &&
            incomingUri.host.equals("nearby", ignoreCase = true)
        ) {
            val sessionId = incomingUri.getQueryParameter("id")?.trim().orEmpty()
            val expSec = incomingUri.getQueryParameter("exp")?.toLongOrNull()
            val hasSecretKey = !incomingUri.fragment.isNullOrBlank()
            intent.data = null
            val message = when {
                sessionId.isEmpty() -> "Invalid Nearby Share link."
                expSec != null && expSec <= (System.currentTimeMillis() / 1000L) -> "This private share link has expired."
                !hasSecretKey -> "Opening Nearby Share session ($sessionId)…"
                else -> "Opening private Nearby Share session (${sessionId.take(10)}…)."
            }
            android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_LONG).show()
            return
        }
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
        com.example.photo.engine.security.MediaSecurityScanner.alertFromIntent(intent)?.let { alert ->
            intent.removeExtra(com.example.photo.engine.security.MediaSecurityScanner.EXTRA_SECURITY_ALERT_PATH)
            viewModelRef?.showSecurityAlert(alert)
        }
        val shouldOpenNotifications = intent.getBooleanExtra(
            com.example.photo.engine.service.AppNotificationRouter.EXTRA_OPEN_NOTIFICATIONS,
            false
        )
        if (shouldOpenNotifications) {
            intent.removeExtra(com.example.photo.engine.service.AppNotificationRouter.EXTRA_OPEN_NOTIFICATIONS)
            val notifId = intent.getLongExtra(
                com.example.photo.engine.service.AppNotificationRouter.EXTRA_NOTIFICATION_ID,
                -1L
            )
            val targetRoute = intent.getStringExtra(
                com.example.photo.engine.service.AppNotificationRouter.EXTRA_TARGET_ROUTE
            )
            intent.removeExtra(com.example.photo.engine.service.AppNotificationRouter.EXTRA_NOTIFICATION_ID)
            intent.removeExtra(com.example.photo.engine.service.AppNotificationRouter.EXTRA_TARGET_ROUTE)
            viewModelRef?.openNotificationFromSystemTap(notifId, targetRoute)
        }
        val sidebarDest = intent.getStringExtra(com.example.photo.engine.service.SmartSidebarService.EXTRA_SIDEBAR_DESTINATION)
        if (!sidebarDest.isNullOrBlank()) {
            intent.removeExtra(com.example.photo.engine.service.SmartSidebarService.EXTRA_SIDEBAR_DESTINATION)
            val targetId = if (intent.hasExtra(com.example.photo.engine.service.SmartSidebarService.EXTRA_SIDEBAR_SCREENSHOT_ID)) {
                intent.getLongExtra(com.example.photo.engine.service.SmartSidebarService.EXTRA_SIDEBAR_SCREENSHOT_ID, -1L)
                    .takeIf { it > 0L }
            } else null
            intent.removeExtra(com.example.photo.engine.service.SmartSidebarService.EXTRA_SIDEBAR_SCREENSHOT_ID)
            viewModelRef?.openSidebarDestination(sidebarDest, targetId)
        }
        val openNanoPlayer = intent.getBooleanExtra(
            com.example.photo.engine.player.GlimpsePlaybackService.EXTRA_OPEN_NANO_PLAYER,
            false
        )
        if (openNanoPlayer) {
            intent.removeExtra(com.example.photo.engine.player.GlimpsePlaybackService.EXTRA_OPEN_NANO_PLAYER)
            val reqUri = intent.getStringExtra(com.example.photo.engine.player.GlimpsePlaybackService.EXTRA_NANO_URI).orEmpty()
            val reqTitle = intent.getStringExtra(com.example.photo.engine.player.GlimpsePlaybackService.EXTRA_NANO_TITLE).orEmpty()
            val reqDur = intent.getLongExtra(com.example.photo.engine.player.GlimpsePlaybackService.EXTRA_NANO_DURATION_MS, 0L)
            intent.removeExtra(com.example.photo.engine.player.GlimpsePlaybackService.EXTRA_NANO_URI)
            intent.removeExtra(com.example.photo.engine.player.GlimpsePlaybackService.EXTRA_NANO_TITLE)
            intent.removeExtra(com.example.photo.engine.player.GlimpsePlaybackService.EXTRA_NANO_DURATION_MS)
            val handledActiveSession = com.example.photo.engine.player.GlimpsePlaybackService
                .onOpenActiveSessionFromNotification()
            if (!handledActiveSession) {
                val fallback = com.example.photo.engine.player.NanoPlaybackStateStore.resolveResumptionCandidate(this)
                val finalUri = reqUri.ifBlank { fallback?.uri?.toString().orEmpty() }
                if (finalUri.isNotBlank()) {
                    val finalTitle = reqTitle.ifBlank { fallback?.title ?: "Glimpse Audio" }
                    val finalDur = if (reqDur > 0L) reqDur else (fallback?.durationMs ?: 0L)
                    viewModelRef?.navigateTo(
                        Screen.VideoPlayer(
                            uriString = finalUri,
                            title = finalTitle,
                            durationMs = finalDur
                        )
                    )
                } else {
                    viewModelRef?.navigateTo(Screen.Videos)
                }
            }
        }
        if (intent.action == android.content.Intent.ACTION_VIEW) {
            val dataUri = intent.data
            val mime = intent.type
            if (dataUri != null) {
                val uriStr = dataUri.toString()
                val incomingShareLink = com.example.photo.engine.share.MomentShareProtocol.parseShareLink(uriStr)
                if (incomingShareLink != null) {
                    com.example.photo.engine.share.MomentShareProtocol.emitIncomingLink(incomingShareLink)
                    viewModelRef?.navigateTo(Screen.Moments)
                    return
                }
                val looksLikeStream = uriStr.startsWith("rtsp://", ignoreCase = true) ||
                    uriStr.contains(".m3u8", ignoreCase = true) ||
                    uriStr.contains(".mpd", ignoreCase = true)
                val looksLikeVideo = mime?.startsWith("video/", ignoreCase = true) == true ||
                    looksLikeStream ||
                    com.example.photo.engine.player.UniversalPlayerFactory.isSupportedVideoFilename(
                        dataUri.lastPathSegment ?: uriStr,
                        mime
                    )
                if (looksLikeVideo) {
                    val title = dataUri.lastPathSegment
                        ?.substringAfterLast('/')
                        ?.takeIf { it.isNotBlank() }
                        ?: "Video"
                    viewModelRef?.navigateTo(
                        Screen.VideoPlayer(
                            uriString = uriStr,
                            title = title
                        )
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        InstantMediaSyncEngine.requestResumeSweepIfDue()
    }

    override fun onStop() {
        super.onStop()
        com.example.photo.ui.screens.home.GreetingAnimationSession.hasPlayedSinceForeground = false
        if (!com.example.photo.engine.security.RecentsStealthController.isIntentionalRelaunchInProgress() &&
            !isChangingConfigurations
        ) {
            viewModelRef?.lockVault()
        }
    }
}

private object RootTabsNavigationKey

private data class PendingHideUndo(
    val ids: Set<Long>,
    val message: String,
    val token: Long = System.nanoTime()
)

@Composable
fun PhotoAppContent(viewModel: MainViewModel) {
    val currentScreen by viewModel.currentScreen.collectAsState()
    LaunchedEffect(currentScreen) {
        com.example.photo.engine.diagnostics.CrashReportManager.updateCurrentScreen(
            currentScreen::class.simpleName ?: "Unknown"
        )
    }
    val backStack by viewModel.backStack.collectAsState()
    val currentTab by viewModel.currentTab.collectAsState()
    val themeMode by viewModel.themeMode.collectAsState()
    val preferredGridColumns by viewModel.gridColumns.collectAsState()
    val gridColumns = com.example.photo.ui.components.rememberAdaptiveGridColumns(preferredGridColumns)
    val isRecycleBinGridView by viewModel.isRecycleBinGridView.collectAsState()
    val isAlbumsGridView by viewModel.isAlbumsGridView.collectAsState()
    val pinnedCollectionItems by viewModel.pinnedCollectionItems.collectAsState()

    // Core Data
    val homeUiState by viewModel.homeUiState.collectAsState()
    val activeItems by viewModel.activeItems.collectAsState()
    val screenshotItems by viewModel.screenshotItems.collectAsState()
    val allItems by viewModel.allItems.collectAsState()
    val categories by viewModel.categories.collectAsState()
    val collections by viewModel.collections.collectAsState()
    val hiddenCategories by viewModel.hiddenCategories.collectAsState()
    val hiddenCollections by viewModel.hiddenCollections.collectAsState()
    val hiddenItems by viewModel.hiddenItems.collectAsState()
    val isDecoyVaultMode by viewModel.isDecoyVaultMode.collectAsState()
    val archivedItems by viewModel.archivedItems.collectAsState()
    val scanProgress by viewModel.scanProgress.collectAsState()
    val recycledItems by viewModel.recycledItems.collectAsState()
    val duplicateItems by viewModel.duplicateItems.collectAsState()
    val duplicateCount by viewModel.duplicateCount.collectAsState()
    val similarItems by viewModel.similarItems.collectAsState()
    val similarCount by viewModel.similarCount.collectAsState()
    val oldImageItems by viewModel.oldImageItems.collectAsState()
    val oldImagesCount by viewModel.oldImagesCount.collectAsState()
    val largeImageItems by viewModel.largeImageItems.collectAsState()
    val largeImagesCount by viewModel.largeImagesCount.collectAsState()
    val batchCompressionProgress by viewModel.batchCompressionProgress.collectAsState()
    val largeImagesTotalBytes = remember(largeImageItems) { largeImageItems.sumOf { it.sizeBytes } }
    val failedItems by viewModel.failedItems.collectAsState()
    val failedCount by viewModel.failedCount.collectAsState()
    val blurryCount by viewModel.blurryCount.collectAsState(initial = 0)
    var savedNotesVersion by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) {
        val listener: () -> Unit = { savedNotesVersion++ }
        MediaAnnotationDao.addChangeListener(listener)
        onDispose { MediaAnnotationDao.removeChangeListener(listener) }
    }
    val savedNotesEntries by androidx.compose.runtime.produceState<List<SavedNoteEntry>>(initialValue = emptyList(), key1 = savedNotesVersion) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { viewModel.repository.mediaAnnotationDao.getAllSavedNotes() }.getOrDefault(emptyList())
        }
    }
    val savedNotesCount = savedNotesEntries.size
    val isRetryingFailed by viewModel.isRetryingFailed.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val allExistingTags by viewModel.allExistingTags.collectAsState()
    val deviceFolders by viewModel.deviceFolders.collectAsState()
    val videos by viewModel.videos.collectAsState()
    val recentAllImages by viewModel.recentAllImages.collectAsState()
    val recentAllVideos by viewModel.recentAllVideos.collectAsState()
    val hasUnseenRecentImages by viewModel.hasUnseenRecentImages.collectAsState()
    val activeVideoItems by viewModel.activeVideoItems.collectAsState()
    val videoFolders by viewModel.videoFolders.collectAsState()
    val videoProgressMap by viewModel.videoProgressMap.collectAsState()
    val googlePhotosImportMessage by viewModel.googlePhotosImportMessage.collectAsState()
    val cloudSyncErrorMessage by viewModel.cloudSyncErrorMessage.collectAsState()
    val isGooglePhotosConnected by viewModel.isGooglePhotosConnected.collectAsState()
    val connectedGoogleAccounts by viewModel.connectedGoogleAccounts.collectAsState()
    val activeGoogleAccount by viewModel.activeGoogleAccount.collectAsState()
    val activeCloudProvider by viewModel.activeCloudProvider.collectAsState()
    val b2Buckets by viewModel.b2Buckets.collectAsState()
    val activeB2Bucket by viewModel.activeB2Bucket.collectAsState()
    val b2HealthSummary by viewModel.b2HealthSummary.collectAsState()
    val isConnectingB2Bucket by viewModel.isConnectingB2Bucket.collectAsState()
    val b2ConnectError by viewModel.b2ConnectError.collectAsState()
    val detectedTakeoutZips by viewModel.detectedTakeoutZips.collectAsState()
    val lastTakeoutSummary by viewModel.lastTakeoutSummary.collectAsState()
    val isTakeoutImporting by viewModel.isTakeoutImporting.collectAsState()

    var showCloudSwitcherSheet by remember { mutableStateOf(false) }
    var showConnectB2Sheet by remember { mutableStateOf(false) }
    var showTakeoutLauncherSheet by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.reloadB2BucketsState()
    }
    val appLifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(appLifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                viewModel.reconcileSystemRecycleBinNow()
            }
        }
        appLifecycleOwner.lifecycle.addObserver(observer)
        onDispose { appLifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val activeCloudMedia by viewModel.activeCloudMedia.collectAsState()
    val recycledCloudMedia by viewModel.recycledCloudMedia.collectAsState()
    val cloudAlbums by viewModel.cloudAlbums.collectAsState()
    val cloudPeople by viewModel.cloudPeople.collectAsState()
    val customCloudClientId by viewModel.customCloudClientId.collectAsState()
    val showCloudZeroItems2025Banner by viewModel.showCloudZeroItems2025Banner.collectAsState()
    val isOnline by viewModel.isOnline.collectAsState()
    var driveSyncEnabled by remember { mutableStateOf(viewModel.isDriveSyncEnabled()) }
    var driveAutoBackupEnabled by remember { mutableStateOf(viewModel.isDriveAutoBackupEnabled()) }
    val placeClusters by viewModel.placeClusters.collectAsState()
    val personClusters by viewModel.personClusters.collectAsState()
    val isScanningFaces by viewModel.isScanningFaces.collectAsState()
    val isIndexingPlaces by viewModel.isIndexingPlaces.collectAsState()
    val faceScanProgress by viewModel.faceScanProgress.collectAsState()
    val matchingSearchPeople by viewModel.matchingSearchPeople.collectAsState()
    val documentGroups by viewModel.documentGroups.collectAsState()
    val documentsSortOption by viewModel.documentsSortOption.collectAsState()
    val documentsFilterOption by viewModel.documentsFilterOption.collectAsState()
    val documentsLayoutMode by viewModel.documentsLayoutMode.collectAsState()
    val moments by viewModel.moments.collectAsState()
    val curatedMoments by viewModel.curatedMoments.collectAsState()
    val selectedFolderImages by viewModel.selectedFolderImages.collectAsState()

    val context = LocalContext.current
    val mainScope = rememberCoroutineScope()
    val ytVideoExperienceEnabled by viewModel.ytVideoExperienceEnabled.collectAsState()
    val isReelsFeedEnabled by viewModel.isReelsFeedEnabled.collectAsState()
    val ytVideoController = remember(context) {
        com.example.photo.engine.player.GlimpseMusicSessionHost.obtainController(
            context = context.applicationContext,
            fallbackScope = mainScope,
            videoProgressDao = viewModel.repository.videoProgressDao
        )
    }
    DisposableEffect(ytVideoController) {
        onDispose { ytVideoController.detachUiLifecycle() }
    }
    LaunchedEffect(ytVideoExperienceEnabled) {
        if (!ytVideoExperienceEnabled && ytVideoController.mode != com.example.photo.engine.player.YtWatchMode.HIDDEN) {
            ytVideoController.closeAndRelease()
        }
    }
    LaunchedEffect(videos) {
        ytVideoController.syncAvailableVideos(videos)
    }
    var hasVideoPermission by remember { mutableStateOf(PermissionManager.hasVideoReadAccess(context)) }
    var showLockedVaultDialog by remember { mutableStateOf(false) }
    var pendingHideUndo by remember { mutableStateOf<PendingHideUndo?>(null) }

    LaunchedEffect(pendingHideUndo?.token) {
        val currentToken = pendingHideUndo?.token ?: return@LaunchedEffect
        kotlinx.coroutines.delay(4_500L)
        if (pendingHideUndo?.token == currentToken) {
            pendingHideUndo = null
        }
    }

    val importDocumentsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            Toast.makeText(context, "Importing ${uris.size} item(s)...", Toast.LENGTH_SHORT).show()
            mainScope.launch {
                val summary = viewModel.importFromExternalUris(uris)
                val totalImported = summary.importedImages + summary.importedVideos
                val msg = if (totalImported > 0) {
                    "Imported ${summary.importedImages} photos, ${summary.importedVideos} videos"
                } else {
                    "No items could be imported"
                }
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
        }
    }

    val googlePhotosPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(GooglePhotosBridge.maxPickerSelectionLimit())
    ) { uris ->
        if (uris.isNotEmpty()) {
            mainScope.launch {
                val summary = viewModel.importFromGooglePhotosUris(uris)
                val totalImported = summary.importedImages + summary.importedVideos
                val msg = if (totalImported > 0) {
                    "Saved ${summary.importedImages} photo(s), ${summary.importedVideos} video(s) from Google Photos"
                } else {
                    "No cloud items could be imported"
                }
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
        }
    }

    val launchGooglePhotosCloudPicker = {
        if (activeGoogleAccount != null) {
            viewModel.launchCloudPickerSessionForActiveAccount(
                context = context,
                onFallbackLocalPicker = {
                    runCatching {
                        googlePhotosPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                        )
                    }.onFailure {
                        importDocumentsLauncher.launch(arrayOf("image/*", "video/*"))
                    }
                }
            )
        } else {
            runCatching {
                googlePhotosPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                )
            }.onFailure {
                importDocumentsLauncher.launch(arrayOf("image/*", "video/*"))
            }
        }
        Unit
    }

    val takeoutArchiveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importGoogleTakeoutArchive(uri) { msg ->
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
        }
    }

    val takeoutMultiZipLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.startTakeoutMultiZipVaultImport(uris)
        }
    }

    val b2UploadPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(25)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.uploadPhotosToActiveB2(uris)
        }
    }

    val takeoutFolderTreeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            viewModel.importGoogleTakeoutFolderTree(treeUri) { msg ->
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
        }
    }

    var pendingGoogleAuthEmail by remember { mutableStateOf<String?>(null) }

    val googleAuthResolutionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { res ->
        val act = context as? Activity ?: return@rememberLauncherForActivityResult
        mainScope.launch {
            when (val step = viewModel.finishGoogleAccountAuth(act, res.data, pendingGoogleAuthEmail)) {
                is OAuthLaunchStep.Authorized -> {
                    viewModel.switchTab(MainTab.PHOTOS)
                    Toast.makeText(context, "Connected ${step.account.email} • Syncing cloud library...", Toast.LENGTH_SHORT).show()
                }
                is OAuthLaunchStep.Error -> {
                    Toast.makeText(context, step.message, Toast.LENGTH_LONG).show()
                }
                else -> Unit
            }
        }
    }

    val googleAccountChooserLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        val act = context as? Activity ?: return@rememberLauncherForActivityResult
        val email = res.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
        if (email.isNullOrBlank()) return@rememberLauncherForActivityResult
        pendingGoogleAuthEmail = email
        mainScope.launch {
            when (val step = viewModel.beginGoogleAccountAuth(act, email)) {
                is OAuthLaunchStep.NeedResolution -> {
                    googleAuthResolutionLauncher.launch(step.intentSenderRequest)
                }
                is OAuthLaunchStep.Authorized -> {
                    viewModel.switchTab(MainTab.PHOTOS)
                    Toast.makeText(context, "Connected ${step.account.email} • Syncing cloud library...", Toast.LENGTH_SHORT).show()
                }
                is OAuthLaunchStep.Error -> {
                    Toast.makeText(context, step.message, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val launchAddGoogleAccountFlow = {
        runCatching {
            googleAccountChooserLauncher.launch(viewModel.repository.googleAccountManager.buildGoogleAccountChooserIntent())
        }.onFailure {
            val act = context as? Activity
            if (act != null) {
                mainScope.launch {
                    when (val step = viewModel.beginGoogleAccountAuth(act, null)) {
                        is OAuthLaunchStep.NeedResolution -> googleAuthResolutionLauncher.launch(step.intentSenderRequest)
                        is OAuthLaunchStep.Authorized -> {
                            viewModel.switchTab(MainTab.PHOTOS)
                            Toast.makeText(context, "Connected ${step.account.email} • Syncing cloud library...", Toast.LENGTH_SHORT).show()
                        }
                        is OAuthLaunchStep.Error -> Toast.makeText(context, step.message, Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
        Unit
    }

    var showSpecialModePopup by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        com.example.photo.engine.notifications.PlayfulNotificationPrefs.recordAppOpen(context)
        if (com.example.photo.engine.notifications.PlayfulNotificationPrefs.isPlayfulEnabled(context)) {
            com.example.photo.engine.notifications.PlayfulReminderWorker.schedule(context)
        }
        if (com.example.photo.engine.notifications.PlayfulNotificationPrefs.shouldShowSpecialModePopup(context)) {
            showSpecialModePopup = true
        }
    }
    if (showSpecialModePopup) {
        com.example.photo.engine.notifications.SpecialModeOptInDialog(
            onTurnOn = {
                com.example.photo.engine.notifications.PlayfulNotificationPrefs.onSpecialPopupAccepted(context)
                showSpecialModePopup = false
            },
            onMaybeLater = {
                com.example.photo.engine.notifications.PlayfulNotificationPrefs.onSpecialPopupDismissed(context)
                showSpecialModePopup = false
            }
        )
    }

    LaunchedEffect(currentTab, activeGoogleAccount?.subId, isOnline) {
        if (currentTab == MainTab.PHOTOS && isOnline) {
            viewModel.refreshActiveCloudAccount(refreshUrls = true)
        }
    }

    val videoPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        hasVideoPermission = PermissionManager.hasVideoReadAccess(context)
        InstantMediaSyncEngine.requestSync(debounceMs = 0L, isVideo = true, isResumeSweep = false)
        viewModel.refreshCollectionsHubMedia(force = true)
    }

    val deviceCredentialLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.navigateTo(Screen.HiddenPhotos)
        }
    }

    val openLockedVault: () -> Unit = {
        when {
            viewModel.isVaultTargetLocked(com.example.photo.data.VaultLockTarget.PHOTOS) -> {
                showLockedVaultDialog = true
            }
            else -> {
                val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                @Suppress("DEPRECATION")
                val credentialIntent = if (km?.isDeviceSecure == true) {
                    km.createConfirmDeviceCredentialIntent("Locked Vault", "Authenticate to access hidden items")
                } else null
                if (credentialIntent != null) {
                    try {
                        deviceCredentialLauncher.launch(credentialIntent)
                    } catch (_: Exception) {
                        viewModel.navigateTo(Screen.HiddenPhotos)
                    }
                } else {
                    viewModel.navigateTo(Screen.HiddenPhotos)
                }
            }
        }
    }

    val launchVideoExperience: (com.example.photo.data.VideoMediaItem, String?) -> Unit = { video, folderBucketId ->
        if (ytVideoExperienceEnabled) {
            ytVideoController.openVideo(
                video = video,
                allDeviceVideos = videos,
                originScreen = currentScreen
            )
        } else {
            viewModel.navigateTo(
                Screen.VideoPlayer(
                    uriString = video.uri.toString(),
                    title = video.filename,
                    filePath = video.filePath,
                    durationMs = video.durationMs,
                    sizeBytes = video.sizeBytes,
                    folderBucketId = folderBucketId
                )
            )
        }
    }

    val openVideoItem: (com.example.photo.data.VideoMediaItem) -> Unit = { video ->
        launchVideoExperience(video, video.bucketId)
    }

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

    // Batched startup permissions launcher: requests Media (Full + Android 14+ Partial) & Notifications
    // in a single RequestMultiplePermissions call so Android never drops the second system dialog.
    var hasPromptedLaunchPermissions by remember { mutableStateOf(false) }
    var homeScanDeniedCount by remember { mutableStateOf(0) }
    var showManageMediaOnboardingDialog by remember { mutableStateOf(false) }

    val launchPrefs = remember(context) {
        context.getSharedPreferences("photo_app_preferences", android.content.Context.MODE_PRIVATE)
    }

    val maybeShowManageMediaPrompt = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            !launchPrefs.getBoolean("has_prompted_manage_media_onboarding", false) &&
            !com.example.photo.engine.storage.MediaStorageManager.hasManageMediaAccess(context)
        ) {
            launchPrefs.edit().putBoolean("has_prompted_manage_media_onboarding", true).apply()
            showManageMediaOnboardingDialog = true
        }
    }

    val launchPermissionsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        hasVideoPermission = PermissionManager.hasVideoReadAccess(context)
        if (hasVideoPermission) {
            InstantMediaSyncEngine.requestSync(debounceMs = 0L, isVideo = true, isResumeSweep = false)
            viewModel.refreshCollectionsHubMedia(force = true)
        }
        if (PermissionManager.hasMediaReadAccess(context) &&
            viewModel.autoDetectScreenshots.value &&
            homeUiState.totalIndexedCount == 0
        ) {
            viewModel.refreshLibrary()
        }
        maybeShowManageMediaPrompt()
    }

    // Dedicated pre-flight media permission launcher for Home "Start Device Scan" CTA
    val homeScanPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        hasVideoPermission = PermissionManager.hasVideoReadAccess(context)
        if (PermissionManager.hasMediaReadAccess(context)) {
            homeScanDeniedCount = 0
            viewModel.navigateTo(Screen.Scan)
            viewModel.startScan()
        } else {
            homeScanDeniedCount++
            viewModel.navigateTo(Screen.Scan)
        }
    }

    LaunchedEffect(currentScreen) {
        ytVideoController.onNavigationScreenChanged(currentScreen)
        if (currentScreen is Screen.Videos || currentScreen is Screen.VideoFolderDetail) {
            hasVideoPermission = PermissionManager.hasVideoReadAccess(context)
            InstantMediaSyncEngine.requestSync(debounceMs = 0L, isVideo = true, isResumeSweep = false)
        }
    }

    LaunchedEffect(homeUiState.isReady) {
        if (homeUiState.isReady && !hasPromptedLaunchPermissions) {
            hasPromptedLaunchPermissions = true
            val missingPermissions = PermissionManager.requiredLaunchPermissions(context)
            if (missingPermissions.isNotEmpty()) {
                launchPermissionsLauncher.launch(missingPermissions)
            } else {
                maybeShowManageMediaPrompt()
            }
        }
    }

    if (showManageMediaOnboardingDialog) {
        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = { showManageMediaOnboardingDialog = false },
            title = {
                androidx.compose.material3.Text("Allow app to manage media")
            },
            text = {
                androidx.compose.material3.Text(
                    "Lets Glimpse delete or organize photos instantly without repeated popups."
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        showManageMediaOnboardingDialog = false
                        val intent = com.example.photo.engine.storage.MediaStorageManager
                            .createManageMediaSettingsIntent(context)
                        runCatching { context.startActivity(intent) }
                    }
                ) {
                    androidx.compose.material3.Text("Allow")
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(
                    onClick = { showManageMediaOnboardingDialog = false }
                ) {
                    androidx.compose.material3.Text("Skip for now")
                }
            }
        )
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
    var dismissedUpdatePopupThisSession by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val latestActivityBanner by viewModel.latestActivityBanner.collectAsState()
    val appNotifications by viewModel.notifications.collectAsState()
    val unreadNotificationCount by viewModel.unreadNotificationCount.collectAsState()
    val latestPopupNotification by viewModel.latestPopupNotification.collectAsState()
    val notificationPreferences by viewModel.notificationPreferences.collectAsState()

    // Search and Filters
    val searchQuery by viewModel.searchQuery.collectAsState()
    val searchFocusTrigger by viewModel.searchFocusTrigger.collectAsState()
    val searchUiState by viewModel.searchUiState.collectAsState()
    val searchResults = searchUiState.searchResults
    val searchMatches = searchUiState.searchMatches
    val queryRefinements by viewModel.queryRefinements.collectAsState()
    val searchHistory by viewModel.searchHistory.collectAsState()
    val filterCriteria by viewModel.filterCriteria.collectAsState()
    val sortOrder by viewModel.sortOrder.collectAsState()

    // Multi-Selection (global item selection + tab-local folder/home selection)
    val selectedItemIds by viewModel.selectedItemIds.collectAsState()
    val isSelectionMode by viewModel.isSelectionMode.collectAsState()
    var isHomeSelectionActive by remember { mutableStateOf(false) }
    var isCategoriesSelectionActive by remember { mutableStateOf(false) }
    var isCollectionsSelectionActive by remember { mutableStateOf(false) }
    var isPhotosSelectionActive by remember { mutableStateOf(false) }
    val isTabMultiSelectActive = isSelectionMode ||
        isHomeSelectionActive ||
        isCategoriesSelectionActive ||
        isCollectionsSelectionActive ||
        isPhotosSelectionActive

    val recentCollectionIds by viewModel.recentCollectionIds.collectAsState()
    val preselectedCreativeItems by viewModel.preselectedCreativeItems.collectAsState()
    val multiSelectCoordinator = remember { com.example.photo.ui.components.MultiSelectCoordinator() }

    var pendingVaultAuthorizedCallback by remember { mutableStateOf<(() -> Unit)?>(null) }
    var showBatchVaultPinDialog by remember { mutableStateOf(false) }
    val batchVaultCredentialLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val cb = pendingVaultAuthorizedCallback
        pendingVaultAuthorizedCallback = null
        if (result.resultCode == Activity.RESULT_OK) {
            cb?.invoke()
        }
    }
    val runWithVaultAuthentication: (() -> Unit) -> Unit = { onAuthorized ->
        when {
            viewModel.isVaultTargetLocked(com.example.photo.data.VaultLockTarget.PHOTOS) -> {
                pendingVaultAuthorizedCallback = onAuthorized
                showBatchVaultPinDialog = true
            }
            else -> {
                val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                @Suppress("DEPRECATION")
                val credIntent = if (km?.isDeviceSecure == true) {
                    km.createConfirmDeviceCredentialIntent("Move to Locked Folder", "Authenticate to move items into Locked Folder")
                } else null
                if (credIntent != null) {
                    pendingVaultAuthorizedCallback = onAuthorized
                    try {
                        batchVaultCredentialLauncher.launch(credIntent)
                    } catch (_: Exception) {
                        pendingVaultAuthorizedCallback = null
                        onAuthorized()
                    }
                } else {
                    onAuthorized()
                }
            }
        }
    }

    val existingPlaceNames = remember(placeClusters) { placeClusters.map { it.name } }
    val activeItemLookup = remember(activeItems) { activeItems.associateBy { it.id } }
    val sharedMomentTargets = remember(curatedMoments) {
        curatedMoments
            .filter { !it.isSuggested && (it.isShared || it.members.size > 1) }
            .map { moment ->
                com.example.photo.ui.components.SharedAlbumTarget(
                    momentId = moment.momentId,
                    title = moment.displayTitle,
                    itemCount = moment.items.size,
                    coverItem = moment.items.firstOrNull()
                )
            }
    }
    val sharedMultiSelectActions = remember(
        categories,
        collections,
        recentCollectionIds,
        sharedMomentTargets,
        activeItemLookup,
        allExistingTags,
        existingPlaceNames
    ) {
        GridMultiSelectActions(
            categories = categories,
            collections = collections,
            recentCollectionIds = recentCollectionIds,
            sharedAlbums = sharedMomentTargets,
            albumCoverLookup = { col ->
                col.coverScreenshotId?.let { activeItemLookup[it] }
                    ?: activeItems.firstOrNull { col.id in it.collectionIds }
            },
            existingTags = allExistingTags,
            existingPlaces = existingPlaceNames,
            onAddToCollection = { ids, colId -> viewModel.addToCollection(ids, colId) },
            onMoveToCollection = { ids, colId -> viewModel.moveImagesToCollection(ids, null, colId) },
            onCreateCollection = { name -> viewModel.repository.createCollection(name) },
            onCreateAlbumWithSelection = { title, ids -> viewModel.createCollectionWithItems(title, "", ids) },
            onAddToSharedAlbum = { momentId, ids -> viewModel.addItemsToMoment(momentId, ids) },
            onLaunchVideoMaker = { items -> viewModel.launchCreativeStudioWithItems(Screen.HighlightReel, items) },
            onLaunchAnimation = { items -> viewModel.launchCreativeStudioWithItems(Screen.GifMaker, items) },
            onLaunchCollage = { items -> viewModel.launchCreativeStudioWithItems(Screen.CollageMaker, items) },
            onLaunchPdfPpt = { items -> viewModel.launchCreativeStudioWithItems(Screen.PdfDocumentMaker, items) },
            onCreativeSavedRefresh = {
                viewModel.refreshLibrary()
                viewModel.refreshCollectionsHubMedia()
            },
            onAssignCategory = { ids, catId -> viewModel.assignCategory(ids, catId) },
            onCreateAndAssignCategory = { ids, catName -> viewModel.createAndAssignCategory(ids, catName) },
            onAddTags = { ids, tags -> viewModel.addTagsToImages(ids, tags) },
            onArchive = { ids -> viewModel.archiveImages(ids) },
            onUnarchive = { ids -> viewModel.unarchiveImages(ids) },
            onHideLock = { ids ->
                viewModel.hideImages(ids)
                if (ids.isNotEmpty()) {
                    pendingHideUndo = PendingHideUndo(
                        ids = ids,
                        message = com.example.photo.engine.vault.VideoHideRepository.formatHideUndoMessage(
                            hiddenCount = ids.size,
                            videosOnly = false
                        )
                    )
                }
            },
            onUnhideUnlock = { ids -> viewModel.unhideImages(ids) },
            onRequireVaultAuthThen = runWithVaultAuthentication,
            onSetLocation = { ids, locationName -> viewModel.setImagesLocation(ids, locationName) },
            onBatchEditLocationExif = { items, place, latLng ->
                viewModel.batchEditLocationWithExif(items, place, latLng)
            },
            onBatchEditDateTime = { items, mode, exactMs, shiftMs ->
                viewModel.batchEditDateTime(items, mode, exactMs, shiftMs)
            },
            onMoveToRecycleBin = { ids -> viewModel.moveToRecycleBin(ids) },
            onPermanentlyDelete = { ids -> viewModel.permanentlyDelete(ids) },
            onQuickCompare = { id1, id2 -> viewModel.navigateTo(Screen.QuickCompare(id1, id2)) }
        )
    }

    val saveableStateHolder = rememberSaveableStateHolder()
    val tabs = remember { MainTab.values().toList() }
    val activeViewerScreen = currentScreen as? Screen.Viewer
    val baseScreen = remember(backStack) {
        backStack.lastOrNull { it !is Screen.Viewer } ?: Screen.TabScreen(MainTab.HOME)
    }
    val isOnRootTabs = baseScreen is Screen.TabScreen
    val thumbnailBoundsRegistry = remember { ThumbnailBoundsRegistry() }
    var bellCenterInRoot by remember { mutableStateOf<Offset?>(null) }
    var bellPulseTrigger by remember { mutableIntStateOf(0) }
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
        if (currentScreen is Screen.HiddenFolders ||
            currentScreen is Screen.HiddenPhotos ||
            currentScreen is Screen.HiddenVideos
        ) {
            viewModel.lockVault()
        }
        if (currentScreen is Screen.TabScreen && currentTab != MainTab.HOME) {
            preferAnimateBackToHome = true
        }
        viewModel.navigateBack()
    }

    val twoFingerPeekController = remember { com.example.photo.ui.components.TwoFingerPeekController() }
    val glimpseShareCoordinator = remember { com.example.photo.ui.components.GlimpseShareCoordinator() }
    var pendingTimelineJumpItemId by remember { mutableStateOf<Long?>(null) }
    var pendingTimelineJumpDateMillis by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(sharedMultiSelectActions) {
        multiSelectCoordinator.activeActions = sharedMultiSelectActions
    }
    androidx.compose.runtime.DisposableEffect(glimpseShareCoordinator) {
        com.example.photo.util.ShareHelper.customShareSheetHandler = { items ->
            glimpseShareCoordinator.openShare(items)
        }
        onDispose {
            if (com.example.photo.util.ShareHelper.customShareSheetHandler != null) {
                com.example.photo.util.ShareHelper.customShareSheetHandler = null
            }
        }
    }

    CompositionLocalProvider(
        LocalThumbnailBoundsRegistry provides thumbnailBoundsRegistry,
        com.example.photo.ui.components.LocalMultiSelectCoordinator provides multiSelectCoordinator,
        com.example.photo.ui.components.LocalTwoFingerPeekController provides twoFingerPeekController,
        com.example.photo.ui.components.LocalShareCoordinator provides glimpseShareCoordinator
    ) {
    com.example.photo.engine.performance.ObserveUiScrollInteraction(
        isInteracting = twoFingerPeekController.isPeeking,
        sourceKey = "two_finger_peek"
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
    val contentBlurModifier = if (twoFingerPeekController.isPeeking && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Modifier.blur(20.dp)
    } else {
        Modifier
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(contentBlurModifier)
    ) {
        val transitionTarget: Any = if (baseScreen is Screen.TabScreen) {
            RootTabsNavigationKey
        } else {
            baseScreen
        }
        val nonViewerDepth = remember(backStack) { backStack.count { it !is Screen.Viewer } }
        var previousNonViewerDepth by remember { mutableIntStateOf(nonViewerDepth) }
        val isPoppingBack = nonViewerDepth < previousNonViewerDepth
        androidx.compose.runtime.SideEffect {
            previousNonViewerDepth = nonViewerDepth
        }

        // Screen Navigation Transition (GPU-composited 220ms/200ms directional slide + fade)
        AnimatedContent(
            targetState = transitionTarget,
            transitionSpec = {
                val enteringRoot = targetState === RootTabsNavigationKey
                val exitingRoot = initialState === RootTabsNavigationKey
                val forward = (!enteringRoot && exitingRoot) || (!enteringRoot && !exitingRoot && !isPoppingBack)
                if (forward) {
                    (slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 6 } +
                        fadeIn(tween(220, easing = FastOutSlowInEasing))) togetherWith
                        (slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { -it / 12 } +
                            fadeOut(tween(200, easing = FastOutSlowInEasing)))
                } else {
                    (slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 12 } +
                        fadeIn(tween(220, easing = FastOutSlowInEasing))) togetherWith
                        (slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { it / 6 } +
                            fadeOut(tween(200, easing = FastOutSlowInEasing)))
                }
            },
            label = "ScreenTransition",
            modifier = Modifier.fillMaxSize()
        ) { target ->
            val saveableKey = if (target === RootTabsNavigationKey) "ROOT_TABS" else target
            saveableStateHolder.SaveableStateProvider(key = saveableKey) {
                if (target === RootTabsNavigationKey) {
                    com.example.photo.engine.performance.ObserveUiScrollInteraction(
                        isInteracting = pagerState.isScrollInProgress,
                        sourceKey = "root_tabs_pager"
                    )
                    HorizontalPager(
                        state = pagerState,
                        beyondViewportPageCount = if (pagerOffscreenReady) 1 else 0,
                        userScrollEnabled = !isTabMultiSelectActive,
                        key = { page -> tabs[page].name },
                        modifier = Modifier.fillMaxSize()
                    ) { page ->
                        when (tabs[page]) {
                            MainTab.HOME -> {
                                val reinstallBanner by viewModel.reinstallBackupBanner.collectAsState()
                                val watchedMemoryStoryIds by viewModel.watchedMemoryStoryIds.collectAsState()
                                var isRestoringExternalBackup by remember { mutableStateOf(false) }
                                HomeScreen(
                                    items = homeUiState.items,
                                    categories = homeUiState.categories,
                                    storySourceItems = allItems,
                                    personClusters = personClusters,
                                    storyVideos = videos,
                                    watchedMemoryStoryIds = watchedMemoryStoryIds,
                                    onMarkMemoryStoryWatched = { viewModel.markMemoryStoryWatched(it) },
                                    onOpenVideoStoryItem = { videoItem ->
                                        launchVideoExperience(
                                            com.example.photo.data.VideoMediaItem(
                                                id = videoItem.id,
                                                uri = videoItem.uri,
                                                filePath = videoItem.filePath,
                                                filename = videoItem.filename,
                                                durationMs = videoItem.durationMs,
                                                sizeBytes = videoItem.sizeBytes,
                                                width = videoItem.width,
                                                height = videoItem.height,
                                                dateAdded = videoItem.dateAdded,
                                                bucketName = videoItem.bucketName,
                                                bucketId = videoItem.bucketId.orEmpty()
                                            ),
                                            videoItem.bucketId
                                        )
                                    },
                                    isInitialLoadComplete = homeUiState.isReady,
                                    hasCompletedInitialScan = homeUiState.hasCompletedInitialScan,
                                    isUpdateAvailable = updateUiState is com.example.photo.engine.update.UpdateUiState.UpdateAvailable,
                                    totalIndexedCount = homeUiState.totalIndexedCount,
                                    onNavigateToSearch = { viewModel.switchTab(MainTab.SEARCH) },
                                    onNavigateToSettings = { viewModel.navigateTo(Screen.Settings) },
                                    onNavigateToLibrary = { viewModel.navigateTo(Screen.Library) },
                                    onNavigateToPromptStudio = { viewModel.navigateTo(Screen.PromptStudio()) },
                                    onNavigateToSwipeOrganizer = { viewModel.navigateTo(Screen.SwipeOrganizer) },
                                    recentAllImages = recentAllImages,
                                    recentAllVideos = recentAllVideos,
                                    hasUnseenRecentImages = hasUnseenRecentImages,
                                    onNavigateToRecentImages = { viewModel.navigateTo(Screen.RecentImages) },
                                    onNavigateToRecentVideos = { viewModel.navigateTo(Screen.RecentVideos) },
                                    onNavigateToScan = { viewModel.navigateTo(Screen.Scan) },
                                    onStartDeviceScan = {
                                        if (PermissionManager.hasMediaReadAccess(context)) {
                                            viewModel.navigateTo(Screen.Scan)
                                            viewModel.startScan()
                                        } else if (homeScanDeniedCount >= 2 && !PermissionManager.shouldShowMediaRationale(context)) {
                                            PermissionManager.openAppPermissionSettings(context)
                                        } else {
                                            homeScanPermissionLauncher.launch(PermissionManager.requiredMediaPermissions())
                                        }
                                    },
                                    onNavigateToRecycleBin = { viewModel.navigateTo(Screen.RecycleBin) },
                                    onScreenshotClick = { item -> viewModel.openViewer(item.id, homeUiState.items.take(10)) },
                                    onScreenshotWithContextClick = { item, list -> viewModel.openViewer(item.id, list) },
                                    onCategoryClick = { cat -> viewModel.navigateTo(Screen.CategoryDetail(cat.id)) },
                                    onNavigateToCategories = { viewModel.switchTab(MainTab.CATEGORIES) },
                                    isScanning = scanProgress.state.isRunning,
                                    onNavigateToNotifications = { viewModel.navigateTo(Screen.Notifications) },
                                    unreadNotificationCount = unreadNotificationCount,
                                    showBellBadgeDot = notificationPreferences.badgeMode != com.example.photo.data.BadgeMode.OFF && notificationPreferences.masterEnabled,
                                    notificationBadgeMode = if (notificationPreferences.masterEnabled) notificationPreferences.badgeMode else com.example.photo.data.BadgeMode.OFF,
                                    bellPulseTrigger = bellPulseTrigger,
                                    onBellPositioned = { bellCenterInRoot = it },
                                    latestPopupNotification = latestPopupNotification,
                                    onPopupNotificationClick = { entity -> viewModel.openNotification(entity) },
                                    onDismissPopupNotification = { viewModel.dismissPopupNotification() },
                                    latestActivityBanner = latestActivityBanner,
                                    onActivityBannerClick = { banner ->
                                        if (banner.categoryId != null) {
                                            viewModel.openCategoryFromNotification(banner.categoryId)
                                        } else {
                                            viewModel.openRecentlyAddedFromNotification()
                                        }
                                    },
                                    onDismissActivityBanner = { viewModel.dismissActivityBanner() },
                                    multiSelectActions = sharedMultiSelectActions,
                                    onSelectionModeChange = { isHomeSelectionActive = it },
                                    reinstallBackupBanner = reinstallBanner,
                                    isRestoringExternalBackup = isRestoringExternalBackup,
                                    onRestoreExternalBackup = {
                                        isRestoringExternalBackup = true
                                        viewModel.restoreBackupFromSource(reinstallBanner?.sourceUriString) { success ->
                                            isRestoringExternalBackup = false
                                            android.widget.Toast.makeText(
                                                context,
                                                if (success) "Backup restored (People, albums & settings)"
                                                else "Could not restore backup file",
                                                android.widget.Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    },
                                    onDismissExternalBackupBanner = { viewModel.dismissReinstallBackupPrompt() },
                                    onToggleFavoriteItem = { id -> viewModel.toggleFavorite(id) }
                                )
                            }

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
                                matchingPeople = matchingSearchPeople,
                                onPersonClick = { person -> viewModel.navigateTo(Screen.PersonDetail(person.personId)) },
                                onScreenshotClick = { item -> viewModel.openViewer(item.id, searchResults) },
                                onScreenshotWithContextClick = { item, list -> viewModel.openViewer(item.id, list) },
                                autoFocusTrigger = searchFocusTrigger,
                                isSearchTabActive = isOnRootTabs &&
                                    pagerState.currentPage == MainTab.SEARCH.ordinal &&
                                    !pagerState.isScrollInProgress
                            )

                            MainTab.COLLECTIONS -> CollectionsScreen(
                                collections = collections,
                                deletedCount = recycledItems.size,
                                duplicateCount = duplicateCount,
                                similarCount = similarCount,
                                oldImagesCount = oldImagesCount,
                                largeImagesCount = largeImagesCount,
                                largeImagesTotalBytes = largeImagesTotalBytes,
                                failedCount = failedCount,
                                allActiveItems = activeItems,
                                personClusters = personClusters,
                                isScanningFaces = isScanningFaces,
                                placeClusters = placeClusters,
                                documentGroups = documentGroups,
                                videos = videos,
                                videoFolders = videoFolders,
                                videoProgressMap = videoProgressMap,
                                googlePhotosImportMessage = googlePhotosImportMessage,
                                hasVideoPermission = hasVideoPermission,
                                moments = moments,
                                hiddenCount = hiddenItems.size,
                                archivedCount = archivedItems.size,
                                deviceFolders = deviceFolders,
                                onCollectionClick = { col -> viewModel.navigateTo(Screen.CollectionDetail(col.id)) },
                                onNavigateToRecycleBin = { viewModel.navigateTo(Screen.RecycleBin) },
                                onNavigateToDuplicates = { viewModel.navigateTo(Screen.Duplicates) },
                                onNavigateToSimilarPhotos = { viewModel.navigateTo(Screen.SimilarPhotos) },
                                onNavigateToOldImages = { viewModel.navigateTo(Screen.OldImages) },
                                onNavigateToCompressPhotos = { viewModel.navigateTo(Screen.CompressPhotos) },
                                onNavigateToFailed = { viewModel.navigateTo(Screen.FailedImages) },
                                onNavigateToBlurryPhotos = { viewModel.navigateTo(Screen.BlurryPhotos) },
                                blurryCount = blurryCount,
                                onNavigateToLargeVideos = { viewModel.navigateTo(Screen.LargeVideos) },
                                largeVideosCount = videos.count { it.sizeBytes >= LargeVideosHelper.DEFAULT_CARD_THRESHOLD_BYTES },
                                largeVideosTotalBytes = videos.filter { it.sizeBytes >= LargeVideosHelper.DEFAULT_CARD_THRESHOLD_BYTES }.sumOf { it.sizeBytes },
                                onNavigateToSavedNotes = { viewModel.navigateTo(Screen.SavedNotes) },
                                savedNotesCount = savedNotesCount,
                                onNavigateToGifs = { viewModel.navigateTo(Screen.Gifs) },
                                gifsCount = remember(allItems) { GifsCollectionHelper.filterGifItems(allItems).size },
                                onCreateCollection = { name, desc -> viewModel.repository.createCollection(name, desc) },
                                onCreateCollectionWithItems = { name, desc, ids ->
                                    viewModel.createCollectionWithItems(name, desc, ids)
                                },
                                onCreateNewAction = { action ->
                                    when (action) {
                                        CreateNewAction.COLLAGE -> viewModel.navigateTo(Screen.CollageMaker)
                                        CreateNewAction.VIDEO_MAKER -> viewModel.navigateTo(Screen.HighlightReel)
                                        CreateNewAction.ANIMATION_GIF -> viewModel.navigateTo(Screen.GifMaker)
                                        CreateNewAction.PDF_DOCUMENT -> viewModel.navigateTo(Screen.PdfDocumentMaker)
                                        CreateNewAction.MOODS -> viewModel.navigateTo(Screen.MoodsStudio)
                                        CreateNewAction.PROMPT_STUDIO -> viewModel.navigateTo(Screen.PromptStudio())
                                        CreateNewAction.SWIPE_ORGANIZER -> viewModel.navigateTo(Screen.SwipeOrganizer)
                                        CreateNewAction.IMPORT_GOOGLE_PHOTOS -> {
                                            launchGooglePhotosCloudPicker()
                                        }
                                        CreateNewAction.IMPORT_OTHER -> {
                                            importDocumentsLauncher.launch(arrayOf("image/*", "video/*"))
                                        }
                                        CreateNewAction.ALBUM -> Unit
                                    }
                                },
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
                                onSelectionModeChange = { isCollectionsSelectionActive = it },
                                onRefreshHubMedia = {
                                    hasVideoPermission = PermissionManager.hasVideoReadAccess(context)
                                    viewModel.refreshCollectionsHubMedia()
                                },
                                onSeeAllSection = { sectionKey ->
                                    when (sectionKey) {
                                        "albums" -> viewModel.navigateTo(Screen.Albums)
                                        "device_folders" -> viewModel.navigateTo(Screen.DeviceFolders)
                                        "people" -> viewModel.navigateTo(Screen.AllPeople)
                                        "videos" -> viewModel.navigateTo(Screen.Videos)
                                        "moments" -> viewModel.navigateTo(Screen.Moments)
                                        "places_map" -> viewModel.navigateTo(Screen.GeoClusterMap)
                                        else -> viewModel.navigateTo(Screen.CollectionsSeeAll(sectionKey))
                                    }
                                },
                                onPersonClick = { person -> viewModel.navigateTo(Screen.PersonDetail(person.personId)) },
                                onReorderPeople = { orderedIds -> viewModel.reorderNamedPeople(orderedIds) },
                                onPlaceClick = { place -> viewModel.navigateTo(Screen.PlaceDetail(place.id, place.name)) },
                                onDocumentClick = { doc -> viewModel.navigateTo(Screen.DocumentDetail(doc.id, doc.title)) },
                                onVideoClick = openVideoItem,
                                onVideoFolderClick = { folder ->
                                    viewModel.navigateTo(Screen.VideoFolderDetail(folder.bucketId, folder.folderName))
                                },
                                onRequestVideoPermission = {
                                    videoPermissionLauncher.launch(PermissionManager.requiredVideoPermissions())
                                },
                                onMomentClick = { moment -> viewModel.navigateTo(Screen.MomentDetail(moment.id, moment.title)) },
                                onOpenLocked = openLockedVault,
                                onOpenArchive = { viewModel.navigateTo(Screen.Archive) },
                                onOpenQuickSort = { viewModel.navigateTo(Screen.SwipeOrganizer) },
                                onDeviceFolderClick = { bucket -> viewModel.openDeviceFolder(bucket) },
                                pinnedItems = pinnedCollectionItems,
                                onPinItem = { viewModel.pinCollectionHubItem(it) },
                                onUnpinItem = { viewModel.unpinCollectionHubItem(it) },
                                onReorderPinnedItems = { from, to ->
                                    viewModel.reorderPinnedCollectionHubItems(from, to)
                                }
                            )

                            MainTab.PHOTOS -> GooglePhotosHubScreen(
                                isConnected = isGooglePhotosConnected,
                                connectedAccounts = connectedGoogleAccounts,
                                activeAccount = activeGoogleAccount,
                                cloudMedia = activeCloudMedia,
                                recycledCloudMedia = recycledCloudMedia,
                                cloudAlbums = cloudAlbums,
                                cloudPeople = cloudPeople,
                                customClientId = customCloudClientId,
                                isOnline = isOnline,
                                driveSyncEnabled = driveSyncEnabled,
                                driveAutoBackupEnabled = driveAutoBackupEnabled,
                                showZeroItems2025Banner = showCloudZeroItems2025Banner,
                                allActiveItems = activeItems,
                                collections = collections,
                                allVideos = videos,
                                videoProgressMap = videoProgressMap,
                                googlePhotosImportMessage = googlePhotosImportMessage,
                                cloudSyncErrorMessage = cloudSyncErrorMessage,
                                columns = gridColumns.coerceAtLeast(4),
                                multiSelectActions = sharedMultiSelectActions,
                                onSetConnected = { viewModel.setGooglePhotosConnected(it) },
                                onRetryConnectivityClick = {
                                    if (!viewModel.retryCloudConnectivityAndRefresh()) {
                                        Toast.makeText(context, "Still offline. Turn on Wi-Fi or Mobile Data.", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onBrowseCloudClick = {
                                    if (activeCloudProvider == CloudProvider.BACKBLAZE_B2) {
                                        runCatching {
                                            b2UploadPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                            )
                                        }.onFailure {
                                            takeoutMultiZipLauncher.launch(arrayOf("image/*", "video/*"))
                                        }
                                    } else {
                                        launchGooglePhotosCloudPicker()
                                    }
                                },
                                onRefreshCloudSyncClick = {
                                    if (activeCloudProvider == CloudProvider.BACKBLAZE_B2) {
                                        viewModel.refreshActiveB2Vault(forceDownload = true)
                                    } else {
                                        viewModel.syncActiveCloudLibraryAuto(forceSync = true)
                                    }
                                },
                                activeCloudProvider = activeCloudProvider,
                                activeB2Bucket = activeB2Bucket,
                                b2HealthSummary = b2HealthSummary,
                                onOpenAccountSwitcher = { showCloudSwitcherSheet = true },
                                onAddBackblazeB2Click = { showConnectB2Sheet = true },
                                onSyncB2CatalogClick = { viewModel.refreshActiveB2Vault(forceDownload = false) },
                                onDismissCloudSyncError = { viewModel.clearCloudSyncError() },
                                onReconnectCloudAccountClick = {
                                    val act = context as? Activity
                                    val email = activeGoogleAccount?.email
                                    if (act != null && !email.isNullOrBlank()) {
                                        mainScope.launch {
                                            when (val step = viewModel.beginGoogleAccountAuth(act, email)) {
                                                is OAuthLaunchStep.NeedResolution -> {
                                                    pendingGoogleAuthEmail = email
                                                    googleAuthResolutionLauncher.launch(step.intentSenderRequest)
                                                }
                                                is OAuthLaunchStep.Authorized -> {
                                                    Toast.makeText(context, "Reconnected ${step.account.email}", Toast.LENGTH_SHORT).show()
                                                }
                                                is OAuthLaunchStep.Error -> {
                                                    Toast.makeText(context, step.message, Toast.LENGTH_LONG).show()
                                                }
                                            }
                                        }
                                    } else {
                                        launchAddGoogleAccountFlow()
                                    }
                                },
                                onImportTakeoutClick = {
                                    viewModel.scanTakeoutDownloads()
                                    showTakeoutLauncherSheet = true
                                },
                                onImportTakeoutFolderClick = {
                                    takeoutFolderTreeLauncher.launch(null)
                                },
                                onToggleDriveSync = { enabled ->
                                    driveSyncEnabled = enabled
                                    viewModel.setDriveSyncEnabled(enabled)
                                },
                                onToggleDriveAutoBackup = { enabled ->
                                    driveAutoBackupEnabled = enabled
                                    viewModel.setDriveAutoBackupEnabled(enabled)
                                },
                                onDismissZeroItems2025Banner = { viewModel.dismissCloudZeroItems2025Banner() },
                                onAddGoogleAccountClick = { launchAddGoogleAccountFlow() },
                                onSwitchGoogleAccount = { subId -> viewModel.switchGoogleAccount(subId) },
                                onRemoveGoogleAccount = { subId -> viewModel.removeGoogleAccount(subId) },
                                onSaveCustomCredentials = { clientId ->
                                    viewModel.saveCustomCloudCredentials(clientId)
                                },
                                onClearCustomCredentials = { viewModel.clearCustomCloudCredentials() },
                                onDownloadCloudMedia = { items ->
                                    viewModel.downloadCloudMediaItems(items) { msg ->
                                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                    }
                                },
                                onMoveCloudToRecycleBin = { ids -> viewModel.moveCloudMediaToRecycleBin(ids) },
                                onRestoreCloudFromRecycleBin = { ids -> viewModel.restoreCloudMediaFromRecycleBin(ids) },
                                onPermanentlyDeleteCloudMedia = { ids -> viewModel.permanentlyDeleteCloudMedia(ids) },
                                onRenameCloudPerson = { pid, newName -> viewModel.renameCloudPerson(pid, newName) },
                                onMergeCloudPeople = { srcId, dstId -> viewModel.mergeCloudPeople(srcId, dstId) },
                                onToggleCloudFavorite = { ids, fav -> viewModel.toggleCloudMediaFavorite(ids, fav) },
                                onCreateCloudAlbum = { albumName, ids -> viewModel.createCloudAlbumFromMedia(albumName, ids) },
                                onShareCloudMedia = { media -> viewModel.shareCloudMedia(context, media) },
                                onRefreshMediaUrl = { media -> viewModel.refreshCloudMediaUrl(media) },
                                onLoadPeopleInCloudMedia = { cid -> viewModel.getPeopleInCloudMedia(cid) },
                                onLoadAlbumsForCloudMedia = { item -> viewModel.getAlbumsContainingCloudMedia(item) },
                                onPlayCloudVideo = { media ->
                                    viewModel.navigateTo(
                                        Screen.VideoPlayer(
                                            uriString = media.fullResolutionUrl(),
                                            title = media.filename,
                                            filePath = "",
                                            durationMs = media.durationMs,
                                            sizeBytes = 0L,
                                            cloudOwnerSubId = media.ownerSubId,
                                            cloudMediaId = media.id
                                        )
                                    )
                                },
                                onScreenshotWithContextClick = { item, list -> viewModel.openViewer(item.id, list) },
                                onAlbumClick = { col -> viewModel.navigateTo(Screen.CollectionDetail(col.id)) },
                                onVideoClick = openVideoItem,
                                onSelectionModeChange = { isPhotosSelectionActive = it }
                            )
                        }
                    }
                } else {
                    when (val screen = target as Screen) {
                        is Screen.TabScreen -> Unit

                is Screen.Library -> LibraryScreen(
                    items = screenshotItems,
                    jumpToItemId = pendingTimelineJumpItemId,
                    jumpToDateMillis = pendingTimelineJumpDateMillis,
                    onConsumeJumpToItem = {
                        pendingTimelineJumpItemId = null
                        pendingTimelineJumpDateMillis = null
                    },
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
                    onArchiveSelected = { ids -> viewModel.archiveImages(ids) },
                    onUnarchiveSelected = { ids -> viewModel.unarchiveImages(ids) },
                    onDeleteSelected = { viewModel.moveSelectedToRecycleBin() },
                    multiSelectActions = sharedMultiSelectActions,
                    onSetSelectedIds = { ids -> viewModel.setSelection(ids) },
                    onScreenshotClick = { item -> viewModel.openViewer(item.id, screenshotItems) },
                    onScreenshotWithContextClick = { item, list -> viewModel.openViewer(item.id, list) },
                    onNavigateToSwipeOrganizer = { viewModel.navigateTo(Screen.SwipeOrganizer) },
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
                        onDeleteSelected = { ids -> viewModel.moveToRecycleBin(ids) },
                        multiSelectActions = sharedMultiSelectActions
                    )
                }

                is Screen.CollectionDetail -> CollectionDetailRoute(
                    collectionId = screen.collectionId,
                    viewModel = viewModel,
                    activeItems = activeItems,
                    activeVideoItems = activeVideoItems,
                    hiddenItems = hiddenItems,
                    collections = collections,
                    hiddenCollections = hiddenCollections,
                    categories = categories,
                    allExistingTags = allExistingTags,
                    gridColumns = gridColumns,
                    sharedMultiSelectActions = sharedMultiSelectActions,
                    openVideoItem = openVideoItem
                )

                is Screen.Viewer -> Unit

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

                is Screen.QuickCompare -> {
                    val firstItem = remember(allItems, screen.firstId) { allItems.find { it.id == screen.firstId } }
                    val secondItem = remember(allItems, screen.secondId) { allItems.find { it.id == screen.secondId } }
                    com.example.photo.ui.screens.viewer.QuickCompareSplitScreen(
                        firstItem = firstItem,
                        secondItem = secondItem,
                        onToggleFavorite = { id -> viewModel.toggleFavorite(id) },
                        onTrashItem = { id ->
                            viewModel.moveToRecycleBin(id)
                            viewModel.navigateBack()
                        },
                        onBackClick = { viewModel.navigateBack() }
                    )
                }

                is Screen.Scan -> {
                    val hasSeenFoldersInsightsTour by viewModel.hasSeenFoldersInsightsTour.collectAsState()
                    val scanStageRates by viewModel.scanStageRates.collectAsState()
                    val scanStats = remember(activeItems, duplicateItems, deviceFolders) {
                        val analyzed = activeItems.count { it.analysisTimestamp != null }
                        val pending = activeItems.size - analyzed
                        val scCount = activeItems.count { it.isScreenshot }
                        val nonScCount = activeItems.size - scCount
                        val dupBytes = duplicateItems.sumOf { it.sizeBytes.coerceAtLeast(0L) }
                        val foldersCount = deviceFolders.size.coerceAtLeast(
                            activeItems.map {
                                com.example.photo.model.ScanTelemetryFormatter.extractFolderLabel(
                                    it.filePath,
                                    it.originalRelativePath
                                )
                            }.distinct().size
                        )
                        Triple(Triple(analyzed, pending, dupBytes), Pair(foldersCount, scCount to nonScCount), duplicateItems.size)
                    }
                    ScanScreen(
                        scanProgress = scanProgress,
                        onStartScan = { viewModel.startScan() },
                        onPauseScan = { viewModel.pauseScan() },
                        onResumeScan = { viewModel.resumeScan() },
                        onCancelScan = { viewModel.cancelScan() },
                        onBackClick = { viewModel.navigateBack() },
                        libraryTotalCount = activeItems.size,
                        libraryAnalyzedCount = scanStats.first.first,
                        libraryPendingCount = scanStats.first.second,
                        libraryScreenshotsCount = scanStats.second.second.first,
                        libraryNonScreenshotsCount = scanStats.second.second.second,
                        duplicateCount = scanStats.third,
                        duplicateTotalBytes = scanStats.first.third,
                        folderCount = scanStats.second.first,
                        onOpenDuplicates = { viewModel.navigateTo(Screen.Duplicates) },
                        onOpenFoldersAndInsights = {
                            viewModel.navigateTo(Screen.SettingsSectionDetail("scanning"))
                        },
                        hasSeenFoldersInsightsTour = hasSeenFoldersInsightsTour,
                        onDismissFoldersInsightsTour = { viewModel.markFoldersInsightsTourSeen() },
                        persistedStageRates = scanStageRates
                    )
                }

                is Screen.RecycleBin -> RecycleBinScreen(
                    items = recycledItems,
                    onRestoreItem = { id -> viewModel.restoreFromRecycleBin(id) },
                    onPermanentlyDeleteItem = { id -> viewModel.permanentlyDelete(id) },
                    onEmptyRecycleBin = { viewModel.emptyRecycleBin() },
                    onBackClick = { viewModel.navigateBack() },
                    onScreenshotWithContextClick = { item, list -> viewModel.openViewer(item.id, list) },
                    isGridView = isRecycleBinGridView,
                    onToggleGridView = { viewModel.setRecycleBinGridView(!isRecycleBinGridView) },
                    onRestoreItems = { ids -> viewModel.restoreFromRecycleBin(ids) },
                    onPermanentlyDeleteItems = { ids -> viewModel.permanentlyDelete(ids) }
                )

                is Screen.Duplicates -> DuplicatesScreen(
                    items = duplicateItems,
                    categories = categories,
                    collections = collections,
                    allExistingTags = allExistingTags,
                    columns = gridColumns,
                    onBackClick = { viewModel.navigateBack() },
                    onScreenshotClick = { item -> viewModel.openViewer(item.id, duplicateItems) },
                    onScreenshotWithContextClick = { item, list -> viewModel.openViewer(item.id, list) },
                    onFavoriteSelected = { ids -> ids.forEach { viewModel.toggleFavorite(it) } },
                    onAddToCollectionSelected = { ids, colId -> viewModel.addToCollection(ids, colId) },
                    onMoveToCollectionSelected = { ids, colId -> viewModel.moveImagesToCollection(ids, null, colId) },
                    onCreateCollection = { name -> viewModel.repository.createCollection(name) },
                    onAssignCategorySelected = { ids, catId -> viewModel.assignCategory(ids, catId) },
                    onCreateAndAssignCategorySelected = { ids, catName -> viewModel.createAndAssignCategory(ids, catName) },
                    onAddTagsSelected = { ids, tags -> viewModel.addTagsToImages(ids, tags) },
                    onHideSelected = { ids -> viewModel.hideImages(ids) },
                    onUnhideSelected = { ids -> viewModel.unhideImages(ids) },
                    onDeleteSelected = { ids -> viewModel.moveToRecycleBin(ids) }
                )

                is Screen.SimilarPhotos -> SimilarPhotosScreen(
                    items = similarItems,
                    categories = categories,
                    collections = collections,
                    allExistingTags = allExistingTags,
                    columns = gridColumns,
                    onBackClick = { viewModel.navigateBack() },
                    onScreenshotClick = { item -> viewModel.openViewer(item.id, similarItems) },
                    onScreenshotWithContextClick = { item, list -> viewModel.openViewer(item.id, list) },
                    onFavoriteSelected = { ids -> ids.forEach { viewModel.toggleFavorite(it) } },
                    onAddToCollectionSelected = { ids, colId -> viewModel.addToCollection(ids, colId) },
                    onMoveToCollectionSelected = { ids, colId -> viewModel.moveImagesToCollection(ids, null, colId) },
                    onCreateCollection = { name -> viewModel.repository.createCollection(name) },
                    onAssignCategorySelected = { ids, catId -> viewModel.assignCategory(ids, catId) },
                    onCreateAndAssignCategorySelected = { ids, catName -> viewModel.createAndAssignCategory(ids, catName) },
                    onAddTagsSelected = { ids, tags -> viewModel.addTagsToImages(ids, tags) },
                    onHideSelected = { ids -> viewModel.hideImages(ids) },
                    onUnhideSelected = { ids -> viewModel.unhideImages(ids) },
                    onDeleteSelected = { ids -> viewModel.moveToRecycleBin(ids) }
                )

                is Screen.OldImages -> OldImagesScreen(
                    items = oldImageItems,
                    categories = categories,
                    collections = collections,
                    allExistingTags = allExistingTags,
                    columns = gridColumns,
                    onBackClick = { viewModel.navigateBack() },
                    onScreenshotClick = { item -> viewModel.openViewer(item.id, oldImageItems) },
                    onScreenshotWithContextClick = { item, list -> viewModel.openViewer(item.id, list) },
                    onFavoriteSelected = { ids -> ids.forEach { viewModel.toggleFavorite(it) } },
                    onAddToCollectionSelected = { ids, colId -> viewModel.addToCollection(ids, colId) },
                    onMoveToCollectionSelected = { ids, colId -> viewModel.moveImagesToCollection(ids, null, colId) },
                    onCreateCollection = { name -> viewModel.repository.createCollection(name) },
                    onAssignCategorySelected = { ids, catId -> viewModel.assignCategory(ids, catId) },
                    onCreateAndAssignCategorySelected = { ids, catName -> viewModel.createAndAssignCategory(ids, catName) },
                    onAddTagsSelected = { ids, tags -> viewModel.addTagsToImages(ids, tags) },
                    onHideSelected = { ids -> viewModel.hideImages(ids) },
                    onUnhideSelected = { ids -> viewModel.unhideImages(ids) },
                    onDeleteSelected = { ids -> viewModel.moveToRecycleBin(ids) }
                )

                is Screen.CompressPhotos -> LargePhotosCompressionScreen(
                    items = largeImageItems,
                    batchProgress = batchCompressionProgress,
                    columns = gridColumns,
                    onBackClick = { viewModel.navigateBack() },
                    onOpenFullViewer = { item, list -> viewModel.openViewer(item.id, list) },
                    onStartCompression = { targetItems, replaceOriginals, format, onPermRequired ->
                        viewModel.startImageCompression(
                            context = context,
                            items = targetItems,
                            replaceOriginals = replaceOriginals,
                            format = format,
                            onPermissionRequired = onPermRequired
                        )
                    },
                    onDismissBatchProgress = { viewModel.dismissBatchCompressionProgress() }
                )

                is Screen.BlurryPhotos -> BlurryPhotosRoute(
                    viewModel = viewModel,
                    categories = categories,
                    collections = collections,
                    allExistingTags = allExistingTags,
                    gridColumns = gridColumns
                )

                is Screen.LargeVideos -> LargeVideosRoute(
                    allVideos = videos,
                    onBackClick = { viewModel.navigateBack() },
                    onVideoClick = openVideoItem,
                    onDeleteVideos = { targets -> viewModel.deleteVideos(targets.map { it.uri }) }
                )

                is Screen.SavedNotes -> SavedNotesScreen(
                    entries = savedNotesEntries,
                    allImages = allItems,
                    allVideos = videos,
                    onBackClick = { viewModel.navigateBack() },
                    onImageClick = { img, ctx ->
                        viewModel.openViewer(img.id, ctx)
                    },
                    onVideoClick = openVideoItem
                )

                is Screen.Gifs -> GifsScreen(
                    allImages = allItems,
                    onBackClick = { viewModel.navigateBack() },
                    onImageClick = { img, ctx ->
                        viewModel.openViewer(img.id, ctx)
                    }
                )

                is Screen.PhotosViewSettings,
                is Screen.PhotoGridPlaybackSettings,
                is Screen.MemoriesSettings,
                is Screen.MemoryTypesSettings,
                is Screen.CreationsSettings,
                is Screen.OrganizeOutfitsSettings -> GallerySettingsRoute(
                    screen = screen,
                    viewModel = viewModel
                )
                is Screen.PermissionsSettings -> GallerySettingsRoute(
                    screen = screen,
                    viewModel = viewModel
                )

                is Screen.FailedImages -> FailedImagesScreen(
                    items = failedItems,
                    isRetrying = isRetryingFailed,
                    categories = categories,
                    collections = collections,
                    allExistingTags = allExistingTags,
                    columns = gridColumns,
                    onBackClick = { viewModel.navigateBack() },
                    onRetryAnalysis = { ids, onComplete -> viewModel.retryFailedImages(ids, onComplete) },
                    onScreenshotClick = { item -> viewModel.openViewer(item.id, failedItems) },
                    onScreenshotWithContextClick = { item, list -> viewModel.openViewer(item.id, list) },
                    onFavoriteSelected = { ids -> ids.forEach { viewModel.toggleFavorite(it) } },
                    onAddToCollectionSelected = { ids, colId -> viewModel.addToCollection(ids, colId) },
                    onMoveToCollectionSelected = { ids, colId -> viewModel.moveImagesToCollection(ids, null, colId) },
                    onCreateCollection = { name -> viewModel.repository.createCollection(name) },
                    onAssignCategorySelected = { ids, catId -> viewModel.assignCategory(ids, catId) },
                    onCreateAndAssignCategorySelected = { ids, catName -> viewModel.createAndAssignCategory(ids, catName) },
                    onAddTagsSelected = { ids, tags -> viewModel.addTagsToImages(ids, tags) },
                    onHideSelected = { ids -> viewModel.hideImages(ids) },
                    onUnhideSelected = { ids -> viewModel.unhideImages(ids) },
                    onDeleteSelected = { ids -> viewModel.moveToRecycleBin(ids) }
                )

                is Screen.Settings -> PhotoSettingsRoute(
                    viewModel = viewModel,
                    themeMode = themeMode,
                    googlePhotosImportMessage = googlePhotosImportMessage,
                    availableUpdate = availableUpdate,
                    updateUiState = updateUiState,
                    notificationsSummary = notificationPreferences.settingsSummary(),
                    onImportGooglePhotosClick = { launchGooglePhotosCloudPicker() }
                )

                is Screen.Extensions -> com.example.photo.ui.screens.settings.ExtensionsScreen(
                    onBackClick = { viewModel.navigateBack() }
                )

                is Screen.FontStyle -> com.example.photo.ui.screens.settings.FontStyleScreen(
                    onBackClick = { viewModel.navigateBack() }
                )

                is Screen.Language -> com.example.photo.ui.screens.settings.LanguageScreen(
                    onBackClick = { viewModel.navigateBack() }
                )

                is Screen.AppUpdate -> AppUpdateRoute(
                    viewModel = viewModel,
                    updateUiState = updateUiState,
                    availableUpdate = availableUpdate
                )

                is Screen.BugReport -> com.example.photo.ui.screens.settings.BugReportScreen(
                    onBackClick = { viewModel.navigateBack() }
                )

                is Screen.NotificationSettings -> com.example.photo.ui.screens.settings.NotificationSettingsScreen(
                    preferences = notificationPreferences,
                    onToggleChange = { toggleKey, enabled ->
                        viewModel.setNotificationToggle(toggleKey, enabled)
                    },
                    onBadgeModeChange = { mode ->
                        viewModel.setNotificationBadgeMode(mode)
                    },
                    onBackClick = { viewModel.navigateBack() }
                )

                is Screen.NanoMusicWidgetPreview -> com.example.photo.ui.screens.settings.NanoMusicWidgetPreviewScreen(
                    onBackClick = { viewModel.navigateBack() }
                )

                is Screen.YouTubePlayerSettings -> YouTubePlayerSettingsRoute(viewModel = viewModel)

                is Screen.HeartEffectsSettings -> HeartEffectsSettingsRoute(viewModel = viewModel)

                is Screen.Development -> {
                    val advanceFeaturesEnabled by viewModel.advanceFeaturesEnabled.collectAsState()
                    com.example.photo.ui.screens.settings.DevelopmentScreen(
                        onBackClick = { viewModel.navigateBack() },
                        onReplaySplashClick = { viewModel.replaySplashAnimation() },
                        advanceFeaturesEnabled = advanceFeaturesEnabled,
                        onAdvanceFeaturesToggle = { viewModel.setAdvanceFeaturesEnabled(it) },
                        isScanningFaces = isScanningFaces,
                        onLoadFaceDiagnostics = { viewModel.loadFaceDiagnosticsSnapshot() },
                        onCleanRebuildFaceClusters = { viewModel.cleanRebuildFaceClusters() },
                        onHideDevelopmentOptions = {
                            viewModel.setDevelopmentEnabled(false)
                            viewModel.navigateBack()
                        }
                    )
                }

                is Screen.SmartSidebarSettings -> SmartSidebarSettingsScreen(
                    viewModel = viewModel,
                    onBackClick = { viewModel.navigateBack() }
                )

                is Screen.SettingsSectionDetail -> SettingsSectionDetailScreen(
                    sectionKey = screen.sectionKey,
                    viewModel = viewModel,
                    onNavigateToBackup = { viewModel.navigateTo(Screen.BackupRestore) },
                    onNavigateToHiddenFolders = { viewModel.navigateTo(Screen.HiddenFolders) },
                    onNavigateToHiddenPhotos = { viewModel.navigateTo(Screen.HiddenPhotos) },
                    onNavigateToHiddenVideos = { viewModel.navigateTo(Screen.HiddenVideos) },
                    onNavigateToSpaceManager = { viewModel.navigateTo(Screen.SpaceManager) },
                    onOpenNanoMusicWidgetPreview = { viewModel.navigateTo(Screen.NanoMusicWidgetPreview) },
                    onOpenYouTubePlayerSettings = { viewModel.navigateTo(Screen.YouTubePlayerSettings) },
                    onOpenHeartEffectsSettings = { viewModel.navigateTo(Screen.HeartEffectsSettings) },
                    onOpenFontStyleSettings = { viewModel.navigateTo(Screen.FontStyle) },
                    onOpenLanguageSettings = { viewModel.navigateTo(Screen.Language) },
                    onBackClick = { viewModel.navigateBack() }
                )

                is Screen.SpaceManager -> {
                    val spaceSnapshot by viewModel.spaceManagerSnapshot.collectAsState()
                    val isAnalyzingSpace by viewModel.isAnalyzingSpace.collectAsState()
                    SpaceManagerScreen(
                        snapshot = spaceSnapshot,
                        duplicateItems = duplicateItems,
                        similarItems = similarItems,
                        isAnalyzing = isAnalyzingSpace,
                        onRefreshMetrics = { viewModel.refreshSpaceManagerSnapshot() },
                        onOpenSimilarPhotos = { viewModel.navigateTo(Screen.SimilarPhotos) },
                        onOpenCompressPhotos = { viewModel.navigateTo(Screen.CompressPhotos) },
                        onOpenOldMedia = { viewModel.navigateTo(Screen.OldImages) },
                        onOpenDuplicates = { viewModel.navigateTo(Screen.Duplicates) },
                        onPlayLargeVideo = { item ->
                            openVideoItem(
                                com.example.photo.data.VideoMediaItem(
                                    id = item.id,
                                    uri = item.uri,
                                    filePath = "",
                                    filename = item.displayName,
                                    durationMs = item.durationMs,
                                    sizeBytes = item.sizeBytes,
                                    width = 0,
                                    height = 0,
                                    dateAdded = 0L,
                                    bucketName = null
                                )
                            )
                        },
                        onClearThumbnailCache = { viewModel.clearThumbnailCache() },
                        onMoveScreenshotsToRecycleBin = { ids -> viewModel.moveToRecycleBin(ids) },
                        onMediaStoreDeletedOrTrashed = { viewModel.refreshLibrary() },
                        onBackClick = { viewModel.navigateBack() },
                        allMediaItems = allItems,
                        onArchiveItems = { ids -> viewModel.archiveImages(ids) }
                    )
                }

                is Screen.HiddenFolders -> HiddenFoldersScreen(
                    hiddenCategories = if (isDecoyVaultMode) emptyList() else hiddenCategories,
                    hiddenCollections = if (isDecoyVaultMode) emptyList() else hiddenCollections,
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

                is Screen.HiddenPhotos -> {
                    val onlyHiddenPhotos = remember(hiddenItems, isDecoyVaultMode) {
                        if (isDecoyVaultMode) emptyList() else hiddenItems.filter { !it.isVideo }
                    }
                    HiddenPhotosScreen(
                        items = onlyHiddenPhotos,
                        columns = gridColumns,
                        onBackClick = {
                            viewModel.lockVault()
                            viewModel.navigateBack()
                        },
                        onScreenshotClick = { item -> viewModel.openViewer(item.id, onlyHiddenPhotos) },
                        onScreenshotWithContextClick = { item, list -> viewModel.openViewer(item.id, list) },
                        onUnhideSelected = { ids -> viewModel.unhideImages(ids) },
                        onDeleteSelected = { ids -> viewModel.moveToRecycleBin(ids) }
                    )
                }

                is Screen.HiddenVideos -> {
                    val onlyHiddenVideos = remember(hiddenItems, isDecoyVaultMode) {
                        if (isDecoyVaultMode) emptyList() else hiddenItems.filter { it.isVideo }
                    }
                    HiddenVideosScreen(
                        items = onlyHiddenVideos,
                        columns = gridColumns,
                        onBackClick = {
                            viewModel.lockVault()
                            viewModel.navigateBack()
                        },
                        onVideoClick = { item ->
                            viewModel.navigateTo(
                                Screen.VideoPlayer(
                                    uriString = item.uri.toString(),
                                    title = item.filename,
                                    filePath = item.filePath,
                                    durationMs = item.durationMs,
                                    sizeBytes = item.sizeBytes,
                                    isPrivateVaultPlayback = true
                                )
                            )
                        },
                        onUnhideSelected = { ids -> viewModel.unhideImages(ids) },
                        onDeleteSelected = { ids -> viewModel.moveToRecycleBin(ids) }
                    )
                }

                is Screen.BackupRestore -> BackupRestoreScreen(
                    viewModel = viewModel,
                    onBackClick = { viewModel.navigateBack() }
                )

                is Screen.Videos -> VideosScreen(
                    videoFolders = videoFolders,
                    allVideos = videos,
                    videoProgressMap = videoProgressMap,
                    hasVideoPermission = hasVideoPermission,
                    hasFullVideoPermission = PermissionManager.hasFullVideoReadAccess(context),
                    onRequestVideoPermission = {
                        videoPermissionLauncher.launch(PermissionManager.requiredVideoPermissions())
                    },
                    onVideoFolderClick = { folder ->
                        viewModel.navigateTo(Screen.VideoFolderDetail(folder.bucketId, folder.folderName))
                    },
                    onVideoClick = openVideoItem,
                    onHideVideos = { targets ->
                        viewModel.hideVideos(targets) { count ->
                            if (count > 0) {
                                pendingHideUndo = PendingHideUndo(
                                    ids = targets.map { it.id }.toSet(),
                                    message = com.example.photo.engine.vault.VideoHideRepository.formatHideUndoMessage(
                                        hiddenCount = count,
                                        videosOnly = true
                                    )
                                )
                            }
                        }
                    },
                    onDeleteVideos = { targets -> viewModel.deleteVideos(targets.map { it.uri }) },
                    onOpenNanoWidgetClick = { viewModel.navigateTo(Screen.NanoMusicWidgetPreview) },
                    isReelsFeedEnabled = isReelsFeedEnabled,
                    onOpenReelsFeed = { viewModel.navigateTo(Screen.ReelsFeed()) },
                    onPlayNetworkStream = { streamUrl ->
                        if (ytVideoExperienceEnabled) {
                            ytVideoController.openNetworkStream(streamUrl, originScreen = currentScreen)
                        } else {
                            val title = streamUrl.substringAfterLast('/').ifBlank { "Network Stream" }
                            viewModel.navigateTo(Screen.VideoPlayer(uriString = streamUrl, title = title))
                        }
                    },
                    onBackClick = { viewModel.navigateBack() }
                )

                is Screen.VideoFolderDetail -> {
                    val folderVideos = remember(videoFolders, screen.bucketId) {
                        videoFolders.find { it.bucketId == screen.bucketId }?.videos.orEmpty()
                    }
                    VideoFolderDetailScreen(
                        folderName = screen.folderName,
                        videos = folderVideos,
                        videoProgressMap = videoProgressMap,
                        onVideoClick = { video ->
                            launchVideoExperience(video, screen.bucketId)
                        },
                        onDeleteVideos = { targets -> viewModel.deleteVideos(targets.map { it.uri }) },
                        isReelsFeedEnabled = isReelsFeedEnabled,
                        onOpenReelsFeed = {
                            viewModel.navigateTo(Screen.ReelsFeed(folderBucketId = screen.bucketId))
                        },
                        onHideVideos = { targets ->
                            viewModel.hideVideos(targets) { count ->
                                if (count > 0) {
                                    pendingHideUndo = PendingHideUndo(
                                        ids = targets.map { it.id }.toSet(),
                                        message = com.example.photo.engine.vault.VideoHideRepository.formatHideUndoMessage(
                                            hiddenCount = count,
                                            videosOnly = true
                                        )
                                    )
                                }
                            }
                        },
                        onBackClick = { viewModel.navigateBack() }
                    )
                }

                is Screen.Archive -> HubItemsGridScreen(
                    title = "Archive",
                    items = archivedItems,
                    emptyIcon = com.example.photo.ui.theme.AppIcons.Archive,
                    emptyTitle = "Archive is Empty",
                    emptyDescription = "Archived screenshots stay out of your main feed and appear here.",
                    columns = gridColumns,
                    isArchiveMode = true,
                    onUnarchiveSelected = { ids -> viewModel.unarchiveImages(ids) },
                    onDeleteSelected = { ids -> viewModel.moveToRecycleBin(ids) },
                    multiSelectActions = sharedMultiSelectActions,
                    onBackClick = { viewModel.navigateBack() },
                    onScreenshotClick = { item -> viewModel.openViewer(item.id, archivedItems) },
                    onScreenshotWithContextClick = { item, list -> viewModel.openViewer(item.id, list) }
                )

                is Screen.DeviceFolderDetail -> DeviceFolderDetailScreen(
                    folderName = screen.folderName,
                    bucketId = screen.bucketId,
                    items = selectedFolderImages,
                    allPeopleClusters = personClusters,
                    columns = gridColumns,
                    onDeleteSelected = { ids -> viewModel.moveToRecycleBin(ids) },
                    multiSelectActions = sharedMultiSelectActions,
                    onBackClick = { viewModel.navigateBack() },
                    onScreenshotClick = { item ->
                        if (item.isVideo) {
                            launchVideoExperience(
                                com.example.photo.data.VideoMediaItem(
                                    id = item.id,
                                    uri = item.uri,
                                    filePath = item.filePath,
                                    filename = item.filename,
                                    durationMs = item.durationMs,
                                    sizeBytes = item.sizeBytes,
                                    width = item.width,
                                    height = item.height,
                                    dateAdded = item.dateAdded,
                                    bucketName = item.bucketName,
                                    bucketId = screen.bucketId,
                                    relativePath = item.originalRelativePath
                                ),
                                screen.bucketId
                            )
                        } else {
                            viewModel.openViewer(item.id, selectedFolderImages)
                        }
                    },
                    onScreenshotWithContextClick = { item, list ->
                        if (item.isVideo) {
                            launchVideoExperience(
                                com.example.photo.data.VideoMediaItem(
                                    id = item.id,
                                    uri = item.uri,
                                    filePath = item.filePath,
                                    filename = item.filename,
                                    durationMs = item.durationMs,
                                    sizeBytes = item.sizeBytes,
                                    width = item.width,
                                    height = item.height,
                                    dateAdded = item.dateAdded,
                                    bucketName = item.bucketName,
                                    bucketId = screen.bucketId,
                                    relativePath = item.originalRelativePath
                                ),
                                screen.bucketId
                            )
                        } else {
                            viewModel.openViewer(item.id, list)
                        }
                    }
                )

                is Screen.DocumentDetail -> {
                    val matchedGroup = remember(documentGroups, screen.docId) {
                        documentGroups.find { it.id == screen.docId }
                    }
                    val items = remember(matchedGroup, activeItems, screen.docId) {
                        matchedGroup?.items
                            ?: com.example.photo.data.MediaBucketRepository.buildVisualThemes(activeItems)
                                .find { it.id == screen.docId }?.items
                                .orEmpty()
                    }
                    HubItemsGridScreen(
                        title = matchedGroup?.title ?: screen.title,
                        items = items,
                        emptyIcon = com.example.photo.ui.theme.AppIcons.Document,
                        emptyTitle = "No ${matchedGroup?.title ?: screen.title} Yet",
                        emptyDescription = if (matchedGroup?.isAutoDetectEnabled == false) {
                            "Manual folder — add photos using collection actions."
                        } else {
                            "Matching receipts, IDs, bills, or notes will appear here after OCR & AI analysis."
                        },
                        columns = gridColumns,
                        onDeleteSelected = { ids -> viewModel.moveToRecycleBin(ids) },
                        extraActionLabel = if (matchedGroup?.isSystemFolder == false) "Remove" else null,
                        extraActionIcon = if (matchedGroup?.isSystemFolder == false) com.example.photo.ui.theme.AppIcons.Close else null,
                        onExtraActionClick = if (matchedGroup?.isSystemFolder == false) {
                            { ids -> viewModel.removeItemsFromSmartFolder(matchedGroup.id, ids) }
                        } else null,
                        multiSelectActions = sharedMultiSelectActions,
                        onBackClick = { viewModel.navigateBack() },
                        onScreenshotClick = { item -> viewModel.openViewer(item.id, items) },
                        onScreenshotWithContextClick = { item, list -> viewModel.openViewer(item.id, list) }
                    )
                }

                is Screen.Moments -> MomentsScreen(
                    moments = curatedMoments,
                    allActiveItems = activeItems,
                    onBackClick = { viewModel.navigateBack() },
                    onRefreshMoments = { viewModel.refreshCuratedMoments() },
                    onCreateMoment = { title, ids -> viewModel.createCustomMoment(title, ids) },
                    onRenameMoment = { momentId, newTitle -> viewModel.renameMoment(momentId, newTitle) },
                    onUpdateMomentItems = { momentId, ids -> viewModel.updateMomentItems(momentId, ids) },
                    onPromoteSuggestion = { momentId -> viewModel.promoteMomentSuggestion(momentId) },
                    onDismissMoment = { momentId -> viewModel.hideOrDismissMoment(momentId) },
                    onOpenMomentDetail = { curated, startSlideshow ->
                        viewModel.navigateTo(
                            Screen.MomentDetail(
                                momentId = "db:${curated.momentId}",
                                title = curated.customTitle?.takeIf { it.isNotBlank() } ?: curated.dateLabel,
                                startSlideshow = startSlideshow
                            )
                        )
                    },
                    onCycleLayout = { momentId -> viewModel.cycleMomentLayout(momentId) }
                )

                is Screen.MomentDetail -> {
                    val curated = remember(curatedMoments, screen.momentId) {
                        if (screen.momentId.startsWith("db:")) {
                            val id = screen.momentId.removePrefix("db:").toLongOrNull()
                            curatedMoments.find { it.momentId == id }
                        } else {
                            curatedMoments.find { it.clusterKey == screen.momentId }
                        }
                    }
                    val items = remember(moments, curated, screen.momentId) {
                        curated?.items ?: moments.find { it.id == screen.momentId }?.items.orEmpty()
                    }
                    MomentDetailWithSlideshowScreen(
                        title = curated?.customTitle?.takeIf { it.isNotBlank() } ?: screen.title,
                        items = items,
                        initialSlideshow = screen.startSlideshow,
                        columns = gridColumns,
                        onDeleteSelected = { ids -> viewModel.moveToRecycleBin(ids) },
                        multiSelectActions = sharedMultiSelectActions,
                        onBackClick = { viewModel.navigateBack() },
                        onScreenshotClick = { item -> viewModel.openViewer(item.id, items) },
                        onScreenshotWithContextClick = { item, list -> viewModel.openViewer(item.id, list) },
                        curatedMoment = curated,
                        allActiveItems = activeItems,
                        allPeople = personClusters,
                        onRenameMoment = { momentId, nextTitle -> viewModel.renameMoment(momentId, nextTitle) },
                        onUpdateMomentItems = { momentId, ids -> viewModel.updateMomentItems(momentId, ids) },
                        onToggleShare = { momentId, shared -> viewModel.setMomentSharedState(momentId, shared) },
                        onSetAutoAddClusters = { momentId, faceIds -> viewModel.setMomentAutoAddClusters(momentId, faceIds) },
                        onToggleNotifyActivity = { momentId, enabled -> viewModel.setMomentNotifyActivity(momentId, enabled) },
                        onDismissActivityBanner = { momentId -> viewModel.dismissMomentActivityBanner(momentId) },
                        onUpdateMembers = { momentId, members -> viewModel.updateMomentMembers(momentId, members) },
                        onAddComment = { momentId, author, msg -> viewModel.addMomentComment(momentId, author, msg) },
                        onLoadActivities = { momentId -> viewModel.getMomentActivities(momentId) },
                        onLeaveAlbum = { momentId -> viewModel.hideOrDismissMoment(momentId) }
                    )
                }

                is Screen.GeoClusterMap -> {
                    com.example.photo.ui.screens.collections.GeoClusterMapScreen(
                        placeClusters = placeClusters,
                        onPlaceClick = { place -> viewModel.navigateTo(Screen.PlaceDetail(place.id, place.name)) },
                        onBackClick = { viewModel.navigateBack() }
                    )
                }

                is Screen.PlaceDetail -> {
                    val items = remember(placeClusters, screen.placeId) {
                        placeClusters.find { it.id == screen.placeId }?.items.orEmpty()
                    }
                    HubItemsGridScreen(
                        title = screen.title,
                        items = items,
                        emptyIcon = com.example.photo.ui.theme.AppIcons.LocationPin,
                        emptyTitle = "No Location Photos",
                        emptyDescription = "Photos with GPS tags for this place will appear here.",
                        columns = gridColumns,
                        onDeleteSelected = { ids -> viewModel.moveToRecycleBin(ids) },
                        multiSelectActions = sharedMultiSelectActions,
                        onBackClick = { viewModel.navigateBack() },
                        onScreenshotClick = { item -> viewModel.openViewer(item.id, items) },
                        onScreenshotWithContextClick = { item, list -> viewModel.openViewer(item.id, list) }
                    )
                }

                is Screen.PersonDetail -> {
                    val person = remember(personClusters, screen.personId) {
                        personClusters.find { it.personId == screen.personId }
                    }
                    val myFaceId by viewModel.myFaceClusterId.collectAsState()
                    val otherPeople = remember(personClusters, screen.personId) {
                        personClusters.filter { it.personId != screen.personId }
                    }
                    val existingNames = remember(personClusters) {
                        personClusters.mapNotNull { it.name?.takeIf { n -> n.isNotBlank() } }.distinct().sorted()
                    }
                    PersonDetailScreen(
                        person = person,
                        otherPeople = otherPeople,
                        existingNames = existingNames,
                        onRenamePerson = { personId, newName -> viewModel.renamePerson(personId, newName) },
                        onHidePerson = { personId -> viewModel.hidePerson(personId) },
                        onMergeWithPerson = { sourceId, targetId ->
                            viewModel.mergePeople(sourceId, targetId)
                            viewModel.replaceCurrentScreen(Screen.PersonDetail(targetId))
                        },
                        onRemoveImagesFromPerson = { imageIds, personId ->
                            imageIds.forEach { imgId -> viewModel.removeImageFromPerson(imgId, personId) }
                        },
                        onRemoveImagesWithUndo = { imageIds, personId ->
                            viewModel.removeImagesFromPersonWithUndo(imageIds, personId)
                        },
                        onRestoreRemovedImages = { personId, links ->
                            viewModel.restoreImagesToPerson(personId, links)
                        },
                        onSetFeaturePhoto = { personId, mediaUri ->
                            viewModel.updatePersonFeaturePhoto(personId, mediaUri)
                        },
                        onSetHideFromMemories = { personId, hidden ->
                            viewModel.setPersonHideFromMemories(personId, hidden)
                        },
                        onSetPersonGender = { personId, gender ->
                            viewModel.setPersonGender(personId, gender)
                        },
                        myFaceClusterId = myFaceId,
                        onSetMyFaceClusterId = { pid -> viewModel.setMyFaceClusterId(pid) },
                        onEnrollMyFaceFromUri = { uri, cb -> viewModel.enrollMyFaceFromUri(uri, cb) },
                        onEnrollMyFaceFromBitmap = { bmp, cb -> viewModel.enrollMyFaceFromBitmap(bmp, cb) },
                        onScanFacesNow = { viewModel.triggerImmediateFaceRescan() },
                        onNavigateToHiddenFolders = { viewModel.navigateTo(Screen.HiddenFolders) },
                        onLoadSimilarUnnamed = { personId ->
                            viewModel.findSimilarUnnamedCandidates(personId)
                        },
                        onExportFeedbackLog = { personId, note ->
                            viewModel.createPeopleDiagnosticFeedbackFile(personId, note)
                        },
                        onDeleteSelected = { ids -> viewModel.moveToRecycleBin(ids) },
                        onScreenshotWithContextClick = { item, list -> viewModel.openViewer(item.id, list) },
                        onBackClick = { viewModel.navigateBack() },
                        multiSelectActions = sharedMultiSelectActions
                    )
                }

                is Screen.FaceFeedback -> {
                    val feedbackItem = remember(activeItems, recycledItems, hiddenItems, archivedItems, screen.imageId) {
                        viewModel.findImmediateEditorItem(screen.imageId)
                    }
                    FaceFeedbackScreen(
                        initialImageItem = feedbackItem,
                        allPeople = personClusters,
                        onLoadReviewQueue = { viewModel.loadFaceReviewQueue(screen.imageId) },
                        onLoadFaceSlots = { item -> viewModel.loadFaceCorrectionSlots(item.id, item) },
                        onCommitBatchCorrections = { batch -> viewModel.commitBatchFaceCorrections(batch) },
                        onBackClick = { viewModel.navigateBack() },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                is Screen.Albums -> AlbumsScreen(
                    collections = collections,
                    allActiveItems = activeItems,
                    isGridView = isAlbumsGridView,
                    onToggleGridView = { viewModel.setAlbumsGridView(it) },
                    onAlbumClick = { col -> viewModel.navigateTo(Screen.CollectionDetail(col.id)) },
                    onCreateAlbum = { name -> viewModel.repository.createCollection(name) },
                    onRenameAlbum = { id, newName -> viewModel.repository.renameCollection(id, newName) },
                    onSetAlbumPinned = { id, pinned -> viewModel.setCollectionPinned(id, pinned) },
                    onSetAlbumCover = { id, coverId -> viewModel.setCollectionCover(id, coverId) },
                    onDeleteAlbum = { id -> viewModel.repository.deleteCollection(id) },
                    onBackClick = { viewModel.navigateBack() }
                )

                is Screen.DeviceFolders -> DeviceFoldersScreen(
                    folders = deviceFolders,
                    onFolderClick = { bucket -> viewModel.openDeviceFolder(bucket) },
                    onBackClick = { viewModel.navigateBack() }
                )

                is Screen.AllPeople -> {
                    val hiddenPeople by viewModel.hiddenPersonClusters.collectAsState()
                    val faceReviews by viewModel.faceReviewSuggestions.collectAsState()
                    val peopleAvatarScale by viewModel.peopleAvatarScaleFraction.collectAsState()
                    val shakeToArrangeEnabled by viewModel.shakeToArrangePeople.collectAsState()
                    val myFaceId by viewModel.myFaceClusterId.collectAsState()
                    AllPeopleScreen(
                        visiblePeople = personClusters,
                        hiddenPeople = hiddenPeople,
                        reviewSuggestions = faceReviews,
                        isScanningFaces = isScanningFaces,
                        faceScanProgress = faceScanProgress,
                        avatarScaleFraction = peopleAvatarScale,
                        shakeToArrangeEnabled = shakeToArrangeEnabled,
                        myFaceClusterId = myFaceId,
                        onSetMyFaceClusterId = { pid -> viewModel.setMyFaceClusterId(pid) },
                        onEnrollMyFaceFromUri = { uri, cb -> viewModel.enrollMyFaceFromUri(uri, cb) },
                        onEnrollMyFaceFromBitmap = { bmp, cb -> viewModel.enrollMyFaceFromBitmap(bmp, cb) },
                        onAvatarScaleChange = { fraction -> viewModel.setPeopleAvatarScaleFraction(fraction) },
                        onLoadHiddenPeople = { viewModel.loadHiddenPeople() },
                        onPersonClick = { person -> viewModel.navigateTo(Screen.PersonDetail(person.personId)) },
                        onRenamePerson = { personId, name -> viewModel.renamePerson(personId, name) },
                        onHidePerson = { personId -> viewModel.hidePerson(personId) },
                        onReorderNamedPeople = { orderedIds -> viewModel.reorderNamedPeople(orderedIds) },
                        onShakeArrangeAlphabetically = { viewModel.arrangePeopleAlphabetically() },
                        onMergePeople = { srcId, dstId -> viewModel.mergePeople(srcId, dstId) },
                        onResolveFaceReview = { suggestionId, accepted -> viewModel.resolveFaceReview(suggestionId, accepted) },
                        onOpenPeopleInMemories = { viewModel.navigateTo(Screen.PeopleInMemories) },
                        onScanFacesNow = { viewModel.triggerImmediateFaceRescan(forceClearIfEmpty = personClusters.isEmpty()) },
                        onCleanRebuildFaceClusters = { viewModel.cleanRebuildFaceClusters() },
                        onUnhidePerson = { personId -> viewModel.unhidePerson(personId) },
                        onBackClick = { viewModel.navigateBack() }
                    )
                }

                is Screen.PeopleInMemories -> {
                    val showMore by viewModel.showMorePeople.collectAsState()
                    val showLess by viewModel.showLessPeople.collectAsState()
                    val blocked by viewModel.blockedMemoryPeople.collectAsState()
                    PeopleInMemoriesScreen(
                        allPeople = personClusters,
                        showMorePeople = showMore,
                        showLessPeople = showLess,
                        blockedPeople = blocked,
                        onAssignPreference = { ids, pref -> viewModel.updatePeopleMemoryPreference(ids, pref) },
                        onBackClick = { viewModel.navigateBack() }
                    )
                }

                is Screen.CollectionsSeeAll -> {
                    if (screen.sectionKey == "places") {
                        com.example.photo.ui.screens.collections.PlacesScreen(
                            places = placeClusters,
                            isIndexing = isIndexingPlaces,
                            onPlaceClick = { place -> viewModel.navigateTo(Screen.PlaceDetail(place.id, place.name)) },
                            onOpenMapView = { viewModel.navigateTo(Screen.GeoClusterMap) },
                            onRescanLocations = { viewModel.rescanPlacesWithExif() },
                            onBackClick = { viewModel.navigateBack() }
                        )
                    } else if (screen.sectionKey == "device_folders") {
                        DeviceFoldersScreen(
                            folders = deviceFolders,
                            onFolderClick = { bucket -> viewModel.openDeviceFolder(bucket) },
                            onBackClick = { viewModel.navigateBack() }
                        )
                    } else if (screen.sectionKey == "documents") {
                        DocumentsScreen(
                            documents = documentGroups,
                            allActiveItems = activeItems,
                            sortOption = documentsSortOption,
                            filterOption = documentsFilterOption,
                            layoutMode = documentsLayoutMode,
                            onSelectSortOption = { viewModel.setDocumentsSortOption(it) },
                            onSelectFilterOption = { viewModel.setDocumentsFilterOption(it) },
                            onToggleLayoutMode = { viewModel.toggleDocumentsLayoutMode() },
                            onCreateCustomFolder = { name, subtitle, iconKey, accentKey, autoDetect, labels ->
                                viewModel.createCustomSmartFolder(name, subtitle, iconKey, accentKey, autoDetect, labels)
                            },
                            onUpdateCustomFolder = { id, name, subtitle, iconKey, accentKey, autoDetect, labels ->
                                viewModel.updateCustomSmartFolder(id, name, subtitle, iconKey, accentKey, autoDetect, labels)
                            },
                            onDeleteCustomFolder = { id -> viewModel.deleteCustomSmartFolder(id) },
                            onReorderFolders = { ids -> viewModel.reorderSmartFolders(ids) },
                            onDocumentClick = { doc -> viewModel.navigateTo(Screen.DocumentDetail(doc.id, doc.title)) },
                            onBackClick = { viewModel.navigateBack() }
                        )
                    } else {
                        val autoCols = remember(collections) { collections.filter { it.isAuto && !it.isHidden } }
                        val userCols = remember(collections) { collections.filter { !it.isAuto && !it.isHidden } }
                        CollectionsSectionSeeAllScreen(
                            sectionKey = screen.sectionKey,
                            autoCollections = autoCols,
                            userCollections = userCols,
                            allActiveItems = activeItems,
                            deletedCount = recycledItems.size,
                            duplicateCount = duplicateCount,
                            similarCount = similarCount,
                            oldImagesCount = oldImagesCount,
                            largeImagesCount = largeImagesCount,
                            largeImagesTotalBytes = largeImagesTotalBytes,
                            failedCount = failedCount,
                            people = personClusters,
                            places = placeClusters,
                            documents = documentGroups,
                            moments = moments,
                            hiddenCount = hiddenItems.size,
                            archivedCount = archivedItems.size,
                            onCollectionClick = { col -> viewModel.navigateTo(Screen.CollectionDetail(col.id)) },
                            onNavigateToRecycleBin = { viewModel.navigateTo(Screen.RecycleBin) },
                            onNavigateToDuplicates = { viewModel.navigateTo(Screen.Duplicates) },
                            onNavigateToSimilarPhotos = { viewModel.navigateTo(Screen.SimilarPhotos) },
                            onNavigateToOldImages = { viewModel.navigateTo(Screen.OldImages) },
                            onNavigateToCompressPhotos = { viewModel.navigateTo(Screen.CompressPhotos) },
                            onNavigateToFailed = { viewModel.navigateTo(Screen.FailedImages) },
                            onNavigateToBlurryPhotos = { viewModel.navigateTo(Screen.BlurryPhotos) },
                            blurryCount = blurryCount,
                            onNavigateToLargeVideos = { viewModel.navigateTo(Screen.LargeVideos) },
                            largeVideosCount = videos.count { it.sizeBytes >= LargeVideosHelper.DEFAULT_CARD_THRESHOLD_BYTES },
                            largeVideosTotalBytes = videos.filter { it.sizeBytes >= LargeVideosHelper.DEFAULT_CARD_THRESHOLD_BYTES }.sumOf { it.sizeBytes },
                            onNavigateToSavedNotes = { viewModel.navigateTo(Screen.SavedNotes) },
                            savedNotesCount = savedNotesCount,
                            onNavigateToGifs = { viewModel.navigateTo(Screen.Gifs) },
                            gifsCount = remember(allItems) { GifsCollectionHelper.filterGifItems(allItems).size },
                            onPersonClick = { person -> viewModel.navigateTo(Screen.PersonDetail(person.personId)) },
                            onPlaceClick = { place -> viewModel.navigateTo(Screen.PlaceDetail(place.id, place.name)) },
                            onDocumentClick = { doc -> viewModel.navigateTo(Screen.DocumentDetail(doc.id, doc.title)) },
                            onMomentClick = { moment -> viewModel.navigateTo(Screen.MomentDetail(moment.id, moment.title)) },
                            onOpenLocked = openLockedVault,
                            onOpenArchive = { viewModel.navigateTo(Screen.Archive) },
                            onOpenQuickSort = { viewModel.navigateTo(Screen.SwipeOrganizer) },
                            onBackClick = { viewModel.navigateBack() }
                        )
                    }
                }

                is Screen.ImageEditor -> {
                    val immediateItem = remember(
                        screen.screenshotId,
                        selectedFolderImages,
                        allItems,
                        duplicateItems,
                        failedItems,
                        recycledItems,
                        hiddenItems,
                        archivedItems
                    ) {
                        viewModel.findImmediateEditorItem(screen.screenshotId)
                    }
                    var resolvedItem by remember(screen.screenshotId, immediateItem) {
                        mutableStateOf(immediateItem)
                    }
                    var isResolvingItem by remember(screen.screenshotId) {
                        mutableStateOf(immediateItem == null)
                    }
                    LaunchedEffect(screen.screenshotId, immediateItem) {
                        if (immediateItem != null) {
                            resolvedItem = immediateItem
                            isResolvingItem = false
                        } else {
                            isResolvingItem = true
                            resolvedItem = viewModel.resolveImageItemForEditor(screen.screenshotId)
                            isResolvingItem = false
                        }
                    }
                    ImageEditorScreen(
                        item = resolvedItem,
                        isResolvingItem = isResolvingItem,
                        onBackClick = { viewModel.navigateBack() },
                        onSavedCopy = { savedUri ->
                            viewModel.notifyEditorSaved(savedUri.toString())
                            viewModel.navigateBack()
                        },
                        onOverwroteOriginal = { savedUri ->
                            viewModel.notifyEditorSaved(savedUri.toString(), overwroteOriginal = true)
                            viewModel.navigateBack()
                        }
                    )
                }

                is Screen.CollageMaker -> CollageMakerScreen(
                    availableItems = activeItems,
                    initialSelectedItems = preselectedCreativeItems.takeIf { it.size >= 2 },
                    onBackClick = {
                        viewModel.consumePreselectedCreativeItems()
                        viewModel.navigateBack()
                    },
                    onSavedMedia = {
                        viewModel.consumePreselectedCreativeItems()
                        viewModel.refreshLibrary()
                        viewModel.notifyCreativeExportSaved(
                            title = "Collage saved to Glimpse",
                            message = "Saved to Pictures/Glimpse/Collages",
                            targetRoute = "library"
                        )
                    }
                )

                is Screen.HighlightReel -> HighlightReelScreen(
                    availableItems = remember(activeItems, activeVideoItems) {
                        (activeItems + activeVideoItems).distinctBy { it.id }.sortedByDescending { it.dateAdded }
                    },
                    initialSelectedItems = preselectedCreativeItems.takeIf { it.isNotEmpty() },
                    onBackClick = {
                        viewModel.consumePreselectedCreativeItems()
                        viewModel.navigateBack()
                    },
                    onSavedMedia = {
                        viewModel.consumePreselectedCreativeItems()
                        viewModel.refreshCollectionsHubMedia()
                        viewModel.notifyCreativeExportSaved(
                            title = "Highlight Reel exported",
                            message = "Saved cleanly to Movies/Glimpse",
                            targetRoute = "collections"
                        )
                    }
                )

                is Screen.GifMaker -> GifAnimationMakerScreen(
                    availableItems = activeItems,
                    initialSelectedItems = preselectedCreativeItems.takeIf { it.size >= 2 },
                    onBackClick = {
                        viewModel.consumePreselectedCreativeItems()
                        viewModel.navigateBack()
                    },
                    onSavedMedia = {
                        viewModel.consumePreselectedCreativeItems()
                        viewModel.refreshLibrary()
                        viewModel.notifyCreativeExportSaved(
                            title = "Animated GIF saved",
                            message = "Saved to Pictures/Glimpse/GIFs",
                            targetRoute = "library"
                        )
                    }
                )

                is Screen.PdfDocumentMaker -> PdfDocumentMakerScreen(
                    availableItems = activeItems,
                    initialSelectedItems = preselectedCreativeItems.takeIf { it.isNotEmpty() },
                    onBackClick = {
                        viewModel.consumePreselectedCreativeItems()
                        viewModel.navigateBack()
                    },
                    onSavedPdf = { docName ->
                        viewModel.consumePreselectedCreativeItems()
                        viewModel.notifyCreativeExportSaved(
                            title = "PDF document exported",
                            message = "$docName saved to Documents/Glimpse",
                            targetRoute = "documents"
                        )
                    }
                )

                is Screen.MoodsStudio -> MoodsStudioScreen(
                    availableItems = activeItems,
                    onBackClick = { viewModel.navigateBack() },
                    onCreateMoodAlbum = { albumName, savedNames ->
                        viewModel.syncNewMoodAlbum(albumName, savedNames)
                    }
                )

                is Screen.PromptStudio -> {
                    val initialPromptItem = remember(screen.initialImageId, allItems, hiddenItems, archivedItems) {
                        if (screen.initialImageId > 0L) {
                            (allItems + hiddenItems + archivedItems).firstOrNull { it.id == screen.initialImageId }
                        } else {
                            null
                        }
                    }
                    PromptStudioScreen(
                        promptHistoryDao = viewModel.repository.promptHistoryDao,
                        userPrefs = viewModel.repository.userPreferencesRepository,
                        initialItem = initialPromptItem,
                        autoStartExtraction = screen.autoStartExtraction,
                        onBackClick = { viewModel.navigateBack() }
                    )
                }

                is Screen.SwipeOrganizer -> SwipeOrganizerRoute(
                    viewModel = viewModel,
                    activeItems = activeItems,
                    videos = videos,
                    collections = collections,
                    deviceFolders = deviceFolders,
                    recycledItems = recycledItems,
                    hiddenFolderCount = if (isDecoyVaultMode) 0 else hiddenCategories.size,
                    onOpenVideo = launchVideoExperience
                )

                is Screen.RecentImages -> com.example.photo.ui.screens.home.RecentImagesScreen(
                    allRecentImages = recentAllImages,
                    onBackClick = { viewModel.navigateBack() },
                    onImageClick = { item, list -> viewModel.openViewer(item.id, list) },
                    onMarkSeen = { viewModel.markRecentImagesSeen() }
                )

                is Screen.RecentVideos -> com.example.photo.ui.screens.home.RecentVideosScreen(
                    allRecentVideos = recentAllVideos,
                    onBackClick = { viewModel.navigateBack() },
                    onVideoClick = openVideoItem
                )

                is Screen.Notifications -> NotificationsScreen(
                    notifications = appNotifications,
                    unreadCount = unreadNotificationCount,
                    notificationPreferences = notificationPreferences,
                    onToggleCategoryPreference = { cat, enabled ->
                        viewModel.setNotificationCategoryEnabled(cat, enabled)
                    },
                    onNotificationClick = { entity -> viewModel.openNotification(entity) },
                    onDismissNotification = { id -> viewModel.deleteNotification(id) },
                    onMarkAllRead = { viewModel.markAllNotificationsRead() },
                    onClearAll = { viewModel.clearAllNotifications() },
                    onBackClick = { viewModel.navigateBack() }
                )

                is Screen.VideoPlayer -> {
                    val activePlaylist = remember(videos, videoFolders, screen.folderBucketId, screen.cloudOwnerSubId, screen.isPrivateVaultPlayback) {
                        when {
                            screen.isPrivateVaultPlayback -> emptyList()
                            !screen.cloudOwnerSubId.isNullOrBlank() -> emptyList()
                            !screen.folderBucketId.isNullOrBlank() ->
                                videoFolders.find { it.bucketId == screen.folderBucketId }?.videos.orEmpty()
                            videos.any { it.uri.toString() == screen.uriString } -> videos
                            else -> emptyList()
                        }
                    }
                    VideoPlayerScreen(
                        videoUriString = screen.uriString,
                        title = screen.title,
                        filePath = screen.filePath,
                        initialDurationMs = screen.durationMs,
                        sizeBytes = screen.sizeBytes,
                        playlist = activePlaylist,
                        cloudOwnerSubId = screen.cloudOwnerSubId,
                        cloudMediaId = screen.cloudMediaId,
                        isPrivateVaultPlayback = screen.isPrivateVaultPlayback,
                        videoProgressDao = viewModel.repository.videoProgressDao,
                        onPipHostStateChanged = { autoEnter, provider ->
                            val host = context as? MainActivity
                            host?.updateAutoPipConfig(autoEnter, provider)
                        },
                        onEditVideoClick = { uriStr, vidTitle, posMs, durMs ->
                            viewModel.navigateTo(
                                Screen.VideoEditor(
                                    uriString = uriStr,
                                    title = vidTitle,
                                    initialPositionMs = posMs,
                                    durationMs = durMs
                                )
                            )
                        },
                        onWatermarkSaved = { uri, overwrote ->
                            com.example.photo.engine.ingestion.InstantMediaSyncEngine.requestSync(
                                debounceMs = 0L,
                                isVideo = true,
                                isResumeSweep = false
                            )
                            viewModel.refreshLibrary()
                        },
                        onHideVideo = { uriStr, vidTitle, fp, durMs, szBytes ->
                            viewModel.hideVideoFromPlayer(uriStr, vidTitle, fp, durMs, szBytes) { hiddenId ->
                                if (hiddenId != null) {
                                    pendingHideUndo = PendingHideUndo(
                                        ids = setOf(hiddenId),
                                        message = com.example.photo.engine.vault.VideoHideRepository.formatHideUndoMessage(
                                            hiddenCount = 1,
                                            videosOnly = true
                                        )
                                    )
                                }
                                viewModel.navigateBack()
                            }
                        },
                        onBackClick = { viewModel.navigateBack() }
                    )
                }

                is Screen.VideoEditor -> com.example.photo.ui.screens.editor.VideoEditorScreen(
                    videoUriString = screen.uriString,
                    title = screen.title,
                    initialPositionMs = screen.initialPositionMs,
                    initialDurationMs = screen.durationMs,
                    onSavedVideo = { exportRes ->
                        com.example.photo.engine.ingestion.InstantMediaSyncEngine.requestSync(
                            debounceMs = 0L,
                            isVideo = true,
                            isResumeSweep = false
                        )
                        viewModel.refreshLibrary()
                        viewModel.navigateBack()
                        viewModel.navigateTo(
                            Screen.VideoPlayer(
                                uriString = exportRes.savedUri.toString(),
                                title = exportRes.displayName,
                                durationMs = exportRes.durationMs,
                                sizeBytes = exportRes.sizeBytes
                            )
                        )
                    },
                    onCloseClick = { viewModel.navigateBack() }
                )

                is Screen.ReelsFeed -> ReelsFeedRoute(
                    viewModel = viewModel,
                    folderBucketId = screen.folderBucketId,
                    initialVideoUri = screen.initialVideoUri,
                    videos = videos,
                    videoFolders = videoFolders,
                    mainScope = mainScope
                )
                    }
                }
            }
        }

        if (showLockedVaultDialog) {
            VaultUnlockDialog(
                target = com.example.photo.data.VaultLockTarget.PHOTOS,
                onUnlockAttempt = { attempt ->
                    viewModel.unlockVaultTarget(com.example.photo.data.VaultLockTarget.PHOTOS, attempt)
                },
                onUnlockSuccess = {
                    showLockedVaultDialog = false
                    viewModel.navigateTo(Screen.HiddenPhotos)
                },
                onDismiss = { showLockedVaultDialog = false }
            )
        }

        if (showBatchVaultPinDialog) {
            VaultUnlockDialog(
                target = com.example.photo.data.VaultLockTarget.PHOTOS,
                onUnlockAttempt = { attempt ->
                    viewModel.unlockVaultTarget(com.example.photo.data.VaultLockTarget.PHOTOS, attempt)
                },
                onUnlockSuccess = {
                    showBatchVaultPinDialog = false
                    val cb = pendingVaultAuthorizedCallback
                    pendingVaultAuthorizedCallback = null
                    cb?.invoke()
                },
                onDismiss = {
                    showBatchVaultPinDialog = false
                    pendingVaultAuthorizedCallback = null
                }
            )
        }

        com.example.photo.ui.components.MultiSelectCoordinatorHost(
            coordinator = multiSelectCoordinator,
            modifier = Modifier.align(Alignment.BottomCenter)
        )

        // Floating Bottom Navigation (Remains mounted underneath overlay Viewer so swipe-down reveals it smoothly)
        if (baseScreen is Screen.TabScreen && !isTabMultiSelectActive) {
            FloatingBottomNavigation(
                selectedTab = activeBottomTab,
                onTabSelected = { tab ->
                    preferAnimateBackToHome = false
                    viewModel.switchTab(tab)
                },
                onSearchDoubleTap = {
                    preferAnimateBackToHome = false
                    viewModel.onSearchTabDoubleTap()
                },
                activeCloudProvider = activeCloudProvider,
                hasConnectedCloudAccount = connectedGoogleAccounts.isNotEmpty() || b2Buckets.isNotEmpty(),
                onPhotosLongPress = { showCloudSwitcherSheet = true },
                onPhotosDoubleTap = {
                    val switched = viewModel.cycleNextCloudAccount()
                    if (switched != null) {
                        Toast.makeText(
                            context,
                            "Switched to ${switched.primaryTitle} (${switched.badgeLabel})",
                            Toast.LENGTH_SHORT
                        ).show()
                        viewModel.switchTab(MainTab.PHOTOS)
                    } else {
                        showCloudSwitcherSheet = true
                    }
                },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }

        if (showCloudSwitcherSheet) {
            val unifiedOptions = remember(
                connectedGoogleAccounts,
                b2Buckets,
                activeCloudProvider,
                activeGoogleAccount,
                activeB2Bucket
            ) {
                B2VaultManager.buildUnifiedCloudAccounts(
                    googleAccounts = connectedGoogleAccounts,
                    b2Buckets = b2Buckets,
                    activeProvider = activeCloudProvider,
                    activeGoogleSubId = activeGoogleAccount?.subId,
                    activeB2BucketId = activeB2Bucket?.bucketId
                )
            }
            CloudAccountSwitcherSheet(
                accounts = unifiedOptions,
                b2Buckets = b2Buckets,
                onSelectAccount = { option ->
                    viewModel.selectCloudAccountOption(option)
                    viewModel.switchTab(MainTab.PHOTOS)
                },
                onAddGoogleAccount = { launchAddGoogleAccountFlow() },
                onAddBackblazeB2 = {
                    viewModel.switchToBackblazeB2Space()
                    viewModel.switchTab(MainTab.PHOTOS)
                },
                onRemoveB2Bucket = { bucketId -> viewModel.removeB2Bucket(bucketId) },
                onDismiss = { showCloudSwitcherSheet = false }
            )
        }

        if (showConnectB2Sheet) {
            ConnectBackblazeB2Sheet(
                isConnecting = isConnectingB2Bucket,
                errorMessage = b2ConnectError,
                onConnect = { label, keyId, appKey, bucketName, endpoint, encryptionEnabled, passphrase ->
                    viewModel.connectBackblazeB2Bucket(
                        label = label,
                        keyId = keyId,
                        applicationKey = appKey,
                        bucketName = bucketName,
                        s3Endpoint = endpoint,
                        encryptionEnabled = encryptionEnabled,
                        passphrase = passphrase,
                        onSuccess = { acc ->
                            showConnectB2Sheet = false
                            viewModel.switchTab(MainTab.PHOTOS)
                            Toast.makeText(context, "Connected ${acc.label} (${acc.bucketName})", Toast.LENGTH_SHORT).show()
                        }
                    )
                },
                onDismiss = { showConnectB2Sheet = false }
            )
        }

        if (showTakeoutLauncherSheet) {
            TakeoutExportLauncherSheet(
                detectedZips = detectedTakeoutZips,
                isImporting = isTakeoutImporting,
                importProgressText = googlePhotosImportMessage,
                lastSummary = lastTakeoutSummary,
                onScanDownloads = { viewModel.scanTakeoutDownloads() },
                onImportDetectedZips = { uris -> viewModel.startTakeoutMultiZipVaultImport(uris) },
                onPickZipManual = {
                    takeoutMultiZipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed"))
                },
                onDeleteSourceZips = { uris ->
                    viewModel.deleteTakeoutSourceZips(uris) { deleted ->
                        Toast.makeText(context, "Removed $deleted source Takeout ZIP(s)", Toast.LENGTH_SHORT).show()
                    }
                },
                onDismiss = { showTakeoutLauncherSheet = false }
            )
        }

        // Global Floating Liquid Glass Notification Pill Banner (5s timer + fly-into-Bell animation)
        val activeSecurityAlert by viewModel.activeSecurityAlert.collectAsState()
        activeSecurityAlert?.let { alert ->
            val alertClipboard = androidx.compose.ui.platform.LocalClipboardManager.current
            com.example.photo.ui.components.SecurityAlertDetailDialog(
                alert = alert,
                onViewLocation = {
                    val target = alert.folderPath.ifBlank { alert.filePath }
                    alertClipboard.setText(androidx.compose.ui.text.AnnotatedString(target))
                    android.widget.Toast.makeText(
                        context,
                        "Location copied: $target",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                },
                onIgnoreFile = { viewModel.trustSecurityAlert(alert) },
                onMoveToRecycleBin = { viewModel.trashSecurityAlert(alert) },
                onDismiss = { viewModel.dismissSecurityAlert() }
            )
        }

        val availableUpdateState = updateUiState as? com.example.photo.engine.update.UpdateUiState.UpdateAvailable
        if (availableUpdateState != null &&
            !dismissedUpdatePopupThisSession &&
            currentScreen !is Screen.AppUpdate
        ) {
            com.example.photo.ui.components.UpdateAvailablePopup(
                release = availableUpdateState.release,
                onDismiss = {
                    dismissedUpdatePopupThisSession = true
                },
                onUpdateClick = {
                    dismissedUpdatePopupThisSession = true
                    viewModel.startUpdateDownloadAndInstall()
                    viewModel.navigateTo(Screen.AppUpdate)
                }
            )
        }

        GlimpseNotificationBannerOverlay(
            bannerEvents = viewModel.bannerNotificationEvents,
            latestPopupNotification = latestPopupNotification,
            bellCenterInRoot = bellCenterInRoot,
            suppressOverlay = activeViewerScreen != null ||
                currentScreen is Screen.Notifications ||
                currentScreen is Screen.VideoPlayer ||
                currentScreen is Screen.VideoEditor ||
                currentScreen is Screen.ReelsFeed,
            onOpenNotification = { entity ->
                viewModel.openNotification(entity)
            },
            onBannerSettledInBell = {
                viewModel.dismissPopupNotification()
                viewModel.dismissActivityBanner()
                bellPulseTrigger++
            }
        )

        // Top-Level Transparent Overlay Hosting for Interactive Swipe-Down-to-Minimize Viewer
        activeViewerScreen?.let { screen ->
            val contextItems = remember(screen.contextKey) {
                viewModel.getViewerContextItems(screen.contextKey)
            }
            val itemMap = remember(allItems, duplicateItems, failedItems, hiddenItems, archivedItems, recycledItems, contextItems) {
                (contextItems + allItems + duplicateItems + failedItems + hiddenItems + archivedItems + recycledItems)
                    .associateBy { it.id }
            }
            val item = itemMap[screen.screenshotId]
            val fallbackPool = when {
                hiddenItems.any { it.id == screen.screenshotId } -> hiddenItems
                archivedItems.any { it.id == screen.screenshotId } -> archivedItems
                recycledItems.any { it.id == screen.screenshotId } -> recycledItems
                else -> activeItems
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
            val collectionCoverItems = remember(collections, activeItems) {
                val activeById = activeItems.associateBy { it.id }
                collections.mapNotNull { col ->
                    val explicit = col.coverScreenshotId?.let { activeById[it] }
                    val fallback = when {
                        col.isFavoriteCollection -> activeItems.firstOrNull { it.isFavorite }
                        col.isTaggedCollection || col.id == "col_tagged" -> activeItems.firstOrNull { it.tags.isNotEmpty() }
                        else -> activeItems.firstOrNull { col.id in it.collectionIds }
                    }
                    (explicit ?: fallback)?.let { col.id to it }
                }.toMap()
            }
            val smartIntentExpiryAction by viewModel.smartIntentExpiryAction.collectAsState()
            val hasSeenPromptStudioIntro by viewModel.hasSeenPromptStudioIntro.collectAsState()
            val tripleTapPromptStudioEnabled by viewModel.tripleTapPromptStudioEnabled.collectAsState()
            val keepScreenOnWhenViewingPhotos by viewModel.keepScreenOnWhenViewingPhotos.collectAsState()
            val autoRotateWhenViewingPhotos by viewModel.autoRotateWhenViewingPhotos.collectAsState()
            val emergencyIceItems = remember(allItems) {
                allItems.filter { it.isEmergencyIce && !it.isRecycled && !it.isHidden }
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
                },
                onToggleArchive = { id, archived ->
                    if (archived) viewModel.archiveImages(setOf(id)) else viewModel.unarchiveImages(setOf(id))
                },
                onRestoreFromRecycleBin = { id -> viewModel.restoreFromRecycleBin(id) },
                onPermanentlyDelete = { id -> viewModel.permanentlyDelete(id) },
                onLoadPeopleInImage = { id -> viewModel.getPeopleInImage(id) },
                allPeople = personClusters,
                onRenamePerson = { personId, newName -> viewModel.renamePerson(personId, newName) },
                onMergePeople = { sourceId, targetId -> viewModel.mergePeople(sourceId, targetId) },
                onPersonClick = { personId -> viewModel.navigateTo(Screen.PersonDetail(personId)) },
                onAlbumClick = { colId -> viewModel.navigateTo(Screen.CollectionDetail(colId)) },
                onLocationClick = { placeTitle, lat, lon ->
                    val matchedPlace = placeTitle?.let { t ->
                        placeClusters.find { it.name.equals(t, ignoreCase = true) }
                    }
                    if (matchedPlace != null) {
                        viewModel.navigateTo(Screen.PlaceDetail(matchedPlace.id, matchedPlace.name))
                    } else if (lat != null && lon != null) {
                        val geoUri = Uri.parse("geo:$lat,$lon?q=$lat,$lon(${Uri.encode(placeTitle ?: "Photo Location")})")
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, geoUri))
                        }
                    }
                },
                collectionCoverItems = collectionCoverItems,
                onEditClick = { id -> viewModel.navigateTo(Screen.ImageEditor(id)) },
                onRenameMedia = { id, newBaseName, afterPerm ->
                    viewModel.repository.renameMediaItem(id, newBaseName, afterPerm)
                },
                onJumpToDateInTimeline = { item ->
                    val rawTs = if (item.dateAdded > 0L) item.dateAdded else item.dateModified
                    val normalizedMs = if (rawTs in 1L..99_999_999_999L) rawTs * 1000L else rawTs
                    pendingTimelineJumpItemId = item.id
                    pendingTimelineJumpDateMillis = normalizedMs.takeIf { it > 0L }
                    viewModel.navigateBack()
                    viewModel.navigateTo(Screen.Library)
                },
                onOpenInFolder = { item ->
                    val parentName = runCatching {
                        java.io.File(item.filePath).parentFile?.name
                    }.getOrNull()
                    val matchedFolder = deviceFolders.firstOrNull { f ->
                        !parentName.isNullOrBlank() && f.name.equals(parentName, ignoreCase = true)
                    } ?: deviceFolders.firstOrNull { f ->
                        !parentName.isNullOrBlank() && f.name.contains(parentName, ignoreCase = true)
                    }
                    if (matchedFolder != null) {
                        viewModel.navigateTo(Screen.DeviceFolderDetail(matchedFolder.bucketId, matchedFolder.name))
                    } else {
                        viewModel.navigateTo(Screen.TabScreen(com.example.photo.navigation.MainTab.COLLECTIONS))
                    }
                },
                onEnsureImageAnalyzed = { img -> viewModel.ensureImageAnalyzed(img) },
                onOpenFaceFeedback = { id -> viewModel.navigateTo(Screen.FaceFeedback(id)) },
                onRescanFaces = { item -> viewModel.rescanSingleImageForFaces(item) },
                onSaveManualFaceRegion = { item, bounds -> viewModel.saveManualFaceRegion(item, bounds) },
                onLoadLowConfidenceFace = { id -> viewModel.getLowestConfidenceUnverifiedFace(id) },
                onDismissLowConfidenceNudge = { id -> viewModel.dismissLowConfidenceNudge(id) },
                onSetAutoExpire = { id, enabled -> viewModel.setImageAutoExpire(id, enabled) },
                smartIntentExpiryAction = smartIntentExpiryAction,
                emergencyIceItems = emergencyIceItems,
                onToggleEmergencyIce = { id, ice -> viewModel.setImageEmergencyIce(id, ice) },
                onVerifyAuthenticity = { img, sealIfMissing ->
                    viewModel.sealAndVerifyAuthenticity(img, sealIfMissing)
                },
                onCompareAdjacent = { id1, id2 -> viewModel.navigateTo(Screen.QuickCompare(id1, id2)) },
                onExtractAiPrompt = { id, autoStart ->
                    viewModel.navigateTo(Screen.PromptStudio(id, autoStartExtraction = autoStart))
                },
                hasSeenPromptStudioIntro = hasSeenPromptStudioIntro,
                isTripleTapPromptEnabled = tripleTapPromptStudioEnabled,
                keepScreenOnWhenViewingPhotos = keepScreenOnWhenViewingPhotos,
                autoRotateWhenViewingPhotos = autoRotateWhenViewingPhotos,
                onWatermarkCleanedSaved = { uri, overwrote ->
                    viewModel.notifyEditorSaved(uri.toString(), overwrote)
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Confirmation Snackbar with Undo after moving videos/media into Hidden Vault
        AnimatedVisibility(
            visible = pendingHideUndo != null,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(160)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(
                    start = 18.dp,
                    end = 18.dp,
                    bottom = if (isOnRootTabs && !isTabMultiSelectActive) 98.dp else 28.dp
                )
        ) {
            pendingHideUndo?.let { undoState ->
                val colors = com.example.photo.ui.theme.LocalAppColors.current
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (colors.isDark) Color(0xF215151A) else Color(0xF5FFFFFF))
                        .border(BorderStroke(1.dp, colors.cardBorderBrush), CircleShape)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VisibilityOff,
                        contentDescription = null,
                        tint = colors.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = undoState.message,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Medium
                        ),
                        maxLines = 1,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    TextButton(
                        onClick = {
                            val restoreIds = undoState.ids
                            pendingHideUndo = null
                            viewModel.unhideImages(restoreIds)
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "Undo",
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = Color(0xFF60A5FA),
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }
            }
        }
    }
    com.example.photo.ui.components.TwoFingerPeekOverlay(
        controller = twoFingerPeekController,
        modifier = Modifier.fillMaxSize()
    )
    val isInPipNow = com.example.photo.engine.player.LocalIsInPictureInPictureMode.current
    val suppressMiniWindow = currentScreen is Screen.VideoPlayer ||
        currentScreen is Screen.VideoEditor ||
        currentScreen is Screen.ReelsFeed ||
        activeViewerScreen != null
    // Guarantee zero double-audio when entering dedicated VideoPlayer or ReelsFeed while YT/Music Orb is active
    LaunchedEffect(currentScreen) {
        if ((currentScreen is Screen.VideoPlayer || currentScreen is Screen.ReelsFeed) &&
            ytVideoController.currentVideo != null
        ) {
            ytVideoController.closeAndRelease()
        }
    }
    if (ytVideoExperienceEnabled && !suppressMiniWindow) {
        when (ytVideoController.mode) {
            com.example.photo.engine.player.YtWatchMode.EXPANDED,
            com.example.photo.engine.player.YtWatchMode.MINI_WINDOW -> {
                com.example.photo.ui.screens.player.YtStyleVideoWatchSheet(
                    controller = ytVideoController,
                    allDeviceVideos = videos,
                    videoProgressMap = videoProgressMap,
                    isReelsFeedEnabled = isReelsFeedEnabled,
                    onOpenReelsFeed = { vid ->
                        ytVideoController.closeAndRelease()
                        viewModel.navigateTo(Screen.ReelsFeed(initialVideoUri = vid.uri.toString()))
                    },
                    onExpandToFullscreenPlayer = { vid, _ ->
                        viewModel.navigateTo(
                            Screen.VideoPlayer(
                                uriString = vid.uri.toString(),
                                title = vid.filename,
                                filePath = vid.filePath,
                                durationMs = vid.durationMs,
                                sizeBytes = vid.sizeBytes,
                                folderBucketId = vid.bucketId
                            )
                        )
                    },
                    onEditVideoClick = { vid, posMs, durMs ->
                        viewModel.navigateTo(
                            Screen.VideoEditor(
                                uriString = vid.uri.toString(),
                                title = vid.filename,
                                initialPositionMs = posMs,
                                durationMs = durMs
                            )
                        )
                    },
                    onMoveVideoToTrash = { vid ->
                        viewModel.deleteVideos(listOf(vid.uri))
                        if (ytVideoController.queue.size > 1) {
                            ytVideoController.playNext()
                        } else {
                            ytVideoController.closeAndRelease()
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(72f)
                )
            }
            com.example.photo.engine.player.YtWatchMode.MUSIC_ORB -> Unit
            com.example.photo.engine.player.YtWatchMode.HIDDEN -> Unit
        }
    }
    if (!suppressMiniWindow &&
        !isInPipNow &&
        com.example.photo.ui.screens.player.GlobalMusicOrbPolicy.shouldShowOrb(
            mode = ytVideoController.mode,
            isMusicModeActive = ytVideoController.isMusicModeActive,
            hasActiveTrack = ytVideoController.currentVideo != null
        )
    ) {
        com.example.photo.ui.screens.player.GlobalMusicFloatingOrb(
            controller = ytVideoController,
            modifier = Modifier
                .fillMaxSize()
                .zIndex(73f)
        )
    }
    LaunchedEffect(Unit) {
        com.example.photo.engine.cloud.ShareTargetRepository.prewarmShareTargets(context)
    }
    glimpseShareCoordinator.stagedItems?.let { stagedShareItems ->
        val defaultStripMetadata by viewModel.defaultStripShareMetadata.collectAsState()
        com.example.photo.ui.components.GlimpseShareSheet(
            items = stagedShareItems,
            personDao = viewModel.repository.personDao,
            defaultStripMetadata = defaultStripMetadata,
            onQuickEdit = { target ->
                if (target.isVideo) {
                    viewModel.navigateTo(
                        Screen.VideoEditor(
                            uriString = target.uri.toString(),
                            title = target.filename,
                            initialPositionMs = 0L,
                            durationMs = target.durationMs
                        )
                    )
                } else {
                    viewModel.navigateTo(Screen.ImageEditor(target.id))
                }
            },
            onCreateCollage = { items ->
                viewModel.launchCreativeStudioWithItems(Screen.CollageMaker, items)
            },
            onHideInVault = { items ->
                val imgIds = items.filter { !it.isVideo }.map { it.id }.toSet()
                val vidItems = items.filter { it.isVideo }
                if (imgIds.isNotEmpty()) {
                    viewModel.hideImages(imgIds)
                }
                vidItems.forEach { v ->
                    viewModel.hideVideoFromPlayer(
                        uriString = v.uri.toString(),
                        title = v.filename,
                        filePath = v.filePath,
                        durationMs = v.durationMs,
                        sizeBytes = v.sizeBytes
                    ) { hiddenId ->
                        if (hiddenId != null) {
                            Toast.makeText(context, "Moved video to Hidden Videos Vault", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            },
            onDismiss = { glimpseShareCoordinator.dismiss() }
        )
    }
    }
    }
}

@Composable
private fun PhotoSettingsRoute(
    viewModel: MainViewModel,
    themeMode: com.example.photo.model.ThemeMode,
    googlePhotosImportMessage: String?,
    availableUpdate: com.example.photo.engine.update.GitHubReleaseInfo?,
    updateUiState: com.example.photo.engine.update.UpdateUiState,
    notificationsSummary: String,
    onImportGooglePhotosClick: () -> Unit
) {
    val sidebarCfg by viewModel.smartSidebarConfig.collectAsState()
    val isDevelopmentEnabled by viewModel.isDevelopmentEnabled.collectAsState()
    val ytVideoExperienceEnabled by viewModel.ytVideoExperienceEnabled.collectAsState()
    val isReelsFeedEnabled by viewModel.isReelsFeedEnabled.collectAsState()
    SettingsScreen(
        currentThemeMode = themeMode,
        isSmartSidebarEnabled = sidebarCfg.isEnabled,
        ytVideoExperienceEnabled = ytVideoExperienceEnabled,
        onToggleYtVideoExperience = { viewModel.setYtVideoExperienceEnabled(it) },
        isReelsFeedEnabled = isReelsFeedEnabled,
        onToggleReelsFeed = { viewModel.setReelsFeedEnabled(it) },
        googlePhotosImportMessage = googlePhotosImportMessage,
        availableUpdate = availableUpdate,
        updateUiState = updateUiState,
        onSectionClick = { key ->
            when (key) {
                "backup" -> viewModel.navigateTo(Screen.BackupRestore)
                "photos_view" -> viewModel.navigateTo(Screen.PhotosViewSettings)
                "photo_grid_playback" -> viewModel.navigateTo(Screen.PhotoGridPlaybackSettings)
                "memories" -> viewModel.navigateTo(Screen.MemoriesSettings)
                "organize_outfits" -> viewModel.navigateTo(Screen.OrganizeOutfitsSettings)
                "permissions" -> viewModel.navigateTo(Screen.PermissionsSettings)
                "extensions" -> viewModel.navigateTo(Screen.Extensions)
                "youtube_player_settings" -> viewModel.navigateTo(Screen.YouTubePlayerSettings)
                else -> viewModel.navigateTo(Screen.SettingsSectionDetail(key))
            }
        },
        onSmartSidebarClick = { viewModel.navigateTo(Screen.SmartSidebarSettings) },
        onImportGooglePhotosClick = onImportGooglePhotosClick,
        onAppUpdateClick = { viewModel.openAppUpdateScreenAndCheck() },
        onBugReportClick = { viewModel.navigateTo(Screen.BugReport) },
        notificationsSummary = notificationsSummary,
        onNotificationsClick = { viewModel.navigateTo(Screen.NotificationSettings) },
        isDevelopmentEnabled = isDevelopmentEnabled,
        onDevelopmentClick = { viewModel.navigateTo(Screen.Development) },
        onBackClick = { viewModel.navigateBack() }
    )
}

@Composable
private fun AppUpdateRoute(
    viewModel: MainViewModel,
    updateUiState: com.example.photo.engine.update.UpdateUiState,
    availableUpdate: com.example.photo.engine.update.GitHubReleaseInfo?
) {
    val autoCheckUpdates by viewModel.autoCheckUpdatesEnabled.collectAsState()
    val includePreRelease by viewModel.includePreReleaseUpdates.collectAsState()
    val lastUpdateCheckAt by viewModel.lastUpdateCheckAtMs.collectAsState()
    com.example.photo.ui.screens.settings.AppUpdateScreen(
        uiState = updateUiState,
        availableUpdate = availableUpdate,
        autoCheckEnabled = autoCheckUpdates,
        includePreReleaseEnabled = includePreRelease,
        lastCheckedAtMs = lastUpdateCheckAt,
        onToggleAutoCheck = { viewModel.setAutoCheckUpdatesEnabled(it) },
        onToggleIncludePreRelease = { viewModel.setIncludePreReleaseUpdates(it) },
        onCheckForUpdatesClick = {
            viewModel.checkForAppUpdate(userInitiated = true, showDialogPopup = false)
        },
        onDownloadAndInstallClick = { viewModel.startUpdateDownloadAndInstall() },
        onInstallApkClick = { viewModel.triggerPendingApkInstallOrPermission() },
        onRequestInstallPermissionClick = { viewModel.requestInstallUnknownAppsPermission() },
        onCancelDownloadClick = { viewModel.cancelUpdateDownload() },
        onBackClick = { viewModel.navigateBack() }
    )
}

@Composable
private fun SwipeOrganizerRoute(
    viewModel: MainViewModel,
    activeItems: List<com.example.photo.model.ScreenshotItem>,
    videos: List<com.example.photo.data.VideoMediaItem>,
    collections: List<com.example.photo.model.CollectionItem>,
    deviceFolders: List<com.example.photo.data.DeviceFolderBucket>,
    recycledItems: List<com.example.photo.model.ScreenshotItem>,
    hiddenFolderCount: Int,
    onOpenVideo: (com.example.photo.data.VideoMediaItem, String?) -> Unit
) {
    val recentlyTrashedIds by viewModel.recentlyTrashedIds.collectAsState()
    val combinedQuickSortMedia = remember(activeItems, videos) {
        val imageIds = activeItems.map { it.id }.toSet()
        val videoEntries = videos
            .filter { it.id !in imageIds }
            .map { v ->
                com.example.photo.model.ScreenshotItem(
                    id = v.id,
                    uri = v.uri,
                    filePath = v.filePath,
                    filename = v.filename,
                    dateAdded = v.dateAdded,
                    dateModified = v.dateAdded,
                    width = v.width,
                    height = v.height,
                    sizeBytes = v.sizeBytes,
                    isScreenshot = false,
                    isVideo = true,
                    durationMs = v.durationMs,
                    bucketId = v.bucketId,
                    bucketName = v.bucketName
                )
            }
        activeItems + videoEntries
    }
    LaunchedEffect(Unit) {
        viewModel.refreshCollectionsHubMedia()
    }
    SwipeOrganizerScreen(
        allItems = combinedQuickSortMedia,
        collections = collections,
        deviceFolders = deviceFolders,
        hiddenFolderCount = hiddenFolderCount,
        recycledIds = remember(recycledItems, recentlyTrashedIds) {
            recycledItems.map { it.id }.toSet() + recentlyTrashedIds
        },
        onBackClick = { viewModel.navigateBack() },
        onSetFavorite = { id, fav -> viewModel.setFavorite(id, fav) },
        onMoveBatchToRecycleBin = { ids -> viewModel.moveToRecycleBin(ids) },
        onArchivePhoto = { id -> viewModel.archiveImages(setOf(id)) },
        onUnarchivePhoto = { id -> viewModel.unarchiveImages(setOf(id)) },
        onAddToCollection = { ids, colId -> viewModel.addToCollection(ids, colId) },
        onMoveToSystemFolder = { item, relativeDestFolder ->
            val transfer = viewModel.repository.moveOrCopyItemToSystemFolder(
                item = item,
                relativeDestFolder = relativeDestFolder,
                isMove = true
            )
            if (transfer.success) {
                viewModel.refreshCollectionsHubMedia()
            }
            transfer.success
        },
        onOpenInViewer = { id -> viewModel.openViewer(id, activeItems) },
        onOpenVideo = { videoEntry ->
            onOpenVideo(
                com.example.photo.data.VideoMediaItem(
                    id = videoEntry.id,
                    uri = videoEntry.uri,
                    filePath = videoEntry.filePath,
                    filename = videoEntry.filename,
                    durationMs = videoEntry.durationMs,
                    sizeBytes = videoEntry.sizeBytes,
                    width = videoEntry.width,
                    height = videoEntry.height,
                    dateAdded = videoEntry.dateAdded,
                    bucketName = videoEntry.bucketName,
                    bucketId = videoEntry.bucketId.orEmpty()
                ),
                videoEntry.bucketId
            )
        },
        onOpenRecycleBin = { viewModel.navigateTo(Screen.RecycleBin) },
        onOpenHiddenFolders = { viewModel.navigateTo(Screen.HiddenFolders) },
        onOpenSettings = { viewModel.navigateTo(Screen.Settings) }
    )
}

@Composable
private fun ReelsFeedRoute(
    viewModel: MainViewModel,
    folderBucketId: String?,
    initialVideoUri: String?,
    videos: List<com.example.photo.data.VideoMediaItem>,
    videoFolders: List<com.example.photo.data.VideoFolderBucket>,
    mainScope: kotlinx.coroutines.CoroutineScope
) {
    val hasSeenReelsOnboarding by viewModel.hasSeenReelsOnboarding.collectAsState()
    val reelsVideos = remember(videos, videoFolders, folderBucketId) {
        if (folderBucketId != null) {
            videoFolders.find { it.bucketId == folderBucketId }?.videos.orEmpty()
        } else {
            videos
        }
    }
    val reelsFavorites by viewModel.repository.userPreferencesRepository.favoriteVideoUrisFlow
        .collectAsState(initial = emptySet())
    val reelsSaved by viewModel.repository.userPreferencesRepository.savedVideoUrisFlow
        .collectAsState(initial = emptySet())
    com.example.photo.ui.screens.player.ReelsFeedScreen(
        videos = reelsVideos,
        initialVideoUri = initialVideoUri,
        hasSeenOnboarding = hasSeenReelsOnboarding,
        favoriteVideoUris = reelsFavorites,
        savedVideoUris = reelsSaved,
        onMarkOnboardingSeen = { viewModel.markReelsOnboardingSeen() },
        onToggleFavorite = { vid ->
            mainScope.launch {
                viewModel.repository.userPreferencesRepository.toggleFavoriteVideoUri(vid.uri.toString())
            }
        },
        onToggleSave = { vid ->
            mainScope.launch {
                viewModel.repository.userPreferencesRepository.toggleSavedVideoUri(vid.uri.toString())
            }
        },
        onDeleteVideo = { vid -> viewModel.deleteVideos(listOf(vid.uri)) },
        onOpenInFullPlayer = { vid, _ ->
            viewModel.navigateTo(
                Screen.VideoPlayer(
                    uriString = vid.uri.toString(),
                    title = vid.filename,
                    filePath = vid.filePath,
                    durationMs = vid.durationMs,
                    sizeBytes = vid.sizeBytes,
                    folderBucketId = vid.bucketId
                )
            )
        },
        onOpenInEditor = { vid, posMs ->
            viewModel.navigateTo(
                Screen.VideoEditor(
                    uriString = vid.uri.toString(),
                    title = vid.filename,
                    initialPositionMs = posMs,
                    durationMs = vid.durationMs
                )
            )
        },
        onRefreshFeed = { viewModel.refreshLibrary() },
        onBackClick = { viewModel.navigateBack() }
    )
}

@Composable
private fun YouTubePlayerSettingsRoute(viewModel: MainViewModel) {
    val ytEnabled by viewModel.ytVideoExperienceEnabled.collectAsState()
    com.example.photo.ui.screens.settings.YouTubePlayerSettingsScreen(
        ytVideoExperienceEnabled = ytEnabled,
        onToggleYtVideoExperience = { viewModel.setYtVideoExperienceEnabled(it) },
        onBackClick = { viewModel.navigateBack() }
    )
}

@Composable
private fun HeartEffectsSettingsRoute(viewModel: MainViewModel) {
    val ambientEnabled by viewModel.ambientLightEffectEnabled.collectAsState()
    val neonEnabled by viewModel.neonHeartRippleEnabled.collectAsState()
    com.example.photo.ui.screens.settings.HeartEffectsSettingsScreen(
        ambientLightEffectEnabled = ambientEnabled,
        neonHeartRippleEnabled = neonEnabled,
        onToggleAmbientLight = { viewModel.setAmbientLightEffectEnabled(it) },
        onToggleNeonHeartRipple = { viewModel.setNeonHeartRippleEnabled(it) },
        onBackClick = { viewModel.navigateBack() }
    )
}

@Composable
private fun BlurryPhotosRoute(
    viewModel: MainViewModel,
    categories: List<com.example.photo.model.CategoryItem>,
    collections: List<com.example.photo.model.CollectionItem>,
    allExistingTags: List<String>,
    gridColumns: Int
) {
    val blurryItems by viewModel.blurryItems.collectAsState()
    BlurryPhotosScreen(
        items = blurryItems,
        categories = categories,
        collections = collections,
        allExistingTags = allExistingTags,
        columns = gridColumns,
        onBackClick = { viewModel.navigateBack() },
        onMarkNotBlurry = { ids -> viewModel.markImagesNotBlurry(ids) },
        onScreenshotClick = { item -> viewModel.openViewer(item.id, blurryItems) },
        onScreenshotWithContextClick = { item, list -> viewModel.openViewer(item.id, list) },
        onFavoriteSelected = { ids -> ids.forEach { viewModel.toggleFavorite(it) } },
        onAddToCollectionSelected = { ids, colId -> viewModel.addToCollection(ids, colId) },
        onMoveToCollectionSelected = { ids, colId -> viewModel.moveImagesToCollection(ids, null, colId) },
        onCreateCollection = { name -> viewModel.repository.createCollection(name) },
        onAssignCategorySelected = { ids, catId -> viewModel.assignCategory(ids, catId) },
        onCreateAndAssignCategorySelected = { ids, catName -> viewModel.createAndAssignCategory(ids, catName) },
        onAddTagsSelected = { ids, tags -> viewModel.addTagsToImages(ids, tags) },
        onHideSelected = { ids -> viewModel.hideImages(ids) },
        onUnhideSelected = { ids -> viewModel.unhideImages(ids) },
        onDeleteSelected = { ids -> viewModel.moveToRecycleBin(ids) }
    )
}

@Composable
private fun LargeVideosRoute(
    allVideos: List<com.example.photo.data.VideoMediaItem>,
    onBackClick: () -> Unit,
    onVideoClick: (com.example.photo.data.VideoMediaItem) -> Unit,
    onDeleteVideos: (List<com.example.photo.data.VideoMediaItem>) -> Unit
) {
    LargeVideosScreen(
        allVideos = allVideos,
        onBackClick = onBackClick,
        onVideoClick = onVideoClick,
        onDeleteVideos = onDeleteVideos
    )
}

@Composable
private fun GallerySettingsRoute(
    screen: Screen,
    viewModel: MainViewModel
) {
    val context = LocalContext.current
    val repo = remember(context) { com.example.photo.data.GalleryPreferencesRepository.getInstance(context) }
    val settings by repo.settings.collectAsState()
    when (screen) {
        is Screen.PhotosViewSettings -> com.example.photo.ui.screens.settings.PhotosViewSettingsScreen(
            settings = settings,
            onToggle = { key, value -> repo.setBoolean(key, value) },
            onToggleOtherAppFolder = { folder, enabled -> repo.toggleOtherAppFolder(folder, enabled) },
            onBackClick = { viewModel.navigateBack() }
        )
        is Screen.PhotoGridPlaybackSettings -> com.example.photo.ui.screens.settings.PhotoGridPlaybackSettingsScreen(
            settings = settings,
            onToggle = { key, value -> repo.setBoolean(key, value) },
            onBackClick = { viewModel.navigateBack() }
        )
        is Screen.MemoriesSettings -> com.example.photo.ui.screens.settings.MemoriesSettingsScreen(
            settings = settings,
            onToggle = { key, value -> repo.setBoolean(key, value) },
            onAddHiddenDateRange = { repo.addHiddenDateRange(it) },
            onRemoveHiddenDateRange = { repo.removeHiddenDateRange(it) },
            onOpenHidePeople = { viewModel.navigateTo(Screen.PeopleInMemories) },
            onOpenMemoryTypes = { viewModel.navigateTo(Screen.MemoryTypesSettings) },
            onOpenNotifications = { viewModel.navigateTo(Screen.NotificationSettings) },
            onBackClick = { viewModel.navigateBack() }
        )
        is Screen.MemoryTypesSettings -> com.example.photo.ui.screens.settings.MemoryTypesSettingsScreen(
            settings = settings,
            onToggle = { key, value -> repo.setBoolean(key, value) },
            onOpenCreations = { viewModel.navigateTo(Screen.CreationsSettings) },
            onBackClick = { viewModel.navigateBack() }
        )
        is Screen.CreationsSettings -> com.example.photo.ui.screens.settings.CreationsSettingsScreen(
            settings = settings,
            onToggle = { key, value -> repo.setBoolean(key, value) },
            onBackClick = { viewModel.navigateBack() }
        )
        is Screen.OrganizeOutfitsSettings -> com.example.photo.ui.screens.settings.OrganizeOutfitsSettingsScreen(
            settings = settings,
            onToggle = { key, value -> repo.setBoolean(key, value) },
            onBackClick = { viewModel.navigateBack() }
        )
        is Screen.PermissionsSettings -> com.example.photo.ui.screens.settings.PermissionsSettingsScreen(
            onBackClick = { viewModel.navigateBack() }
        )
        else -> Unit
    }
}

@Composable
private fun CollectionDetailRoute(
    collectionId: String,
    viewModel: MainViewModel,
    activeItems: List<com.example.photo.model.ScreenshotItem>,
    activeVideoItems: List<com.example.photo.model.ScreenshotItem>,
    hiddenItems: List<com.example.photo.model.ScreenshotItem>,
    collections: List<com.example.photo.model.CollectionItem>,
    hiddenCollections: List<com.example.photo.model.CollectionItem>,
    categories: List<com.example.photo.model.CategoryItem>,
    allExistingTags: List<String>,
    gridColumns: Int,
    sharedMultiSelectActions: com.example.photo.ui.components.GridMultiSelectActions,
    openVideoItem: (com.example.photo.data.VideoMediaItem) -> Unit
) {
    val collection = collections.find { it.id == collectionId }
        ?: hiddenCollections.find { it.id == collectionId }
    val allCombinedMedia = remember(activeItems, activeVideoItems) {
        (activeItems + activeVideoItems).distinctBy { it.id }.sortedByDescending { it.dateAdded }
    }
    val collectionItems = if (collection?.isHidden == true) {
        hiddenItems.filter {
            when {
                collection.isFavoriteCollection -> it.isFavorite
                collection.isTaggedCollection || collectionId == "col_tagged" -> it.tags.isNotEmpty()
                else -> collectionId in it.collectionIds || it.hiddenByFolderId == collectionId
            }
        }
    } else {
        val pool = if (collectionId == "col_favorites" || collectionId == "col_saved" || collection?.isFavoriteCollection == true) {
            allCombinedMedia
        } else {
            activeItems
        }
        pool.filter {
            when {
                collection?.isFavoriteCollection == true -> it.isFavorite
                collection?.isTaggedCollection == true || collectionId == "col_tagged" -> it.tags.isNotEmpty()
                else -> collectionId in it.collectionIds
            }
        }
    }
    CollectionDetailScreen(
        collection = collection,
        items = collectionItems,
        allMediaItems = allCombinedMedia,
        categories = categories,
        collections = collections,
        allExistingTags = allExistingTags,
        columns = gridColumns,
        onBackClick = { viewModel.navigateBack() },
        onScreenshotClick = { item ->
            if (item.isVideo) {
                openVideoItem(
                    com.example.photo.data.VideoMediaItem(
                        id = item.id,
                        uri = item.uri,
                        filePath = item.filePath,
                        filename = item.filename,
                        durationMs = item.durationMs,
                        sizeBytes = item.sizeBytes,
                        width = item.width,
                        height = item.height,
                        dateAdded = item.dateAdded,
                        bucketName = item.bucketName,
                        bucketId = item.bucketId.orEmpty(),
                        relativePath = item.originalRelativePath
                    )
                )
            } else {
                viewModel.openViewer(item.id, collectionItems)
            }
        },
        onScreenshotWithContextClick = { item, list ->
            if (item.isVideo) {
                openVideoItem(
                    com.example.photo.data.VideoMediaItem(
                        id = item.id,
                        uri = item.uri,
                        filePath = item.filePath,
                        filename = item.filename,
                        durationMs = item.durationMs,
                        sizeBytes = item.sizeBytes,
                        width = item.width,
                        height = item.height,
                        dateAdded = item.dateAdded,
                        bucketName = item.bucketName,
                        bucketId = item.bucketId.orEmpty(),
                        relativePath = item.originalRelativePath
                    )
                )
            } else {
                viewModel.openViewer(item.id, list)
            }
        },
        onDeleteCollection = { id -> viewModel.repository.deleteCollection(id) },
        onFavoriteSelected = { ids -> ids.forEach { viewModel.toggleFavorite(it) } },
        onAddToCollectionSelected = { ids, colId -> viewModel.addToCollection(ids, colId) },
        onMoveToCollectionSelected = { ids, targetColId ->
            viewModel.moveImagesToCollection(ids, collectionId, targetColId)
        },
        onCreateCollection = { name -> viewModel.repository.createCollection(name) },
        onAssignCategorySelected = { ids, catId -> viewModel.assignCategory(ids, catId) },
        onCreateAndAssignCategorySelected = { ids, catName -> viewModel.createAndAssignCategory(ids, catName) },
        onAddTagsSelected = { ids, tags -> viewModel.addTagsToImages(ids, tags) },
        onHideSelected = { ids -> viewModel.hideImages(ids) },
        onUnhideSelected = { ids -> viewModel.unhideImages(ids) },
        onRemoveFromCollectionSelected = { ids, colId ->
            if (collection?.isTaggedCollection == true || collectionId == "col_tagged") {
                ids.forEach { viewModel.updateItemTags(it, emptyList()) }
            } else {
                viewModel.removeFromCollection(ids, colId)
            }
        },
        onDeleteSelected = { ids -> viewModel.moveToRecycleBin(ids) },
        multiSelectActions = sharedMultiSelectActions
    )
}
