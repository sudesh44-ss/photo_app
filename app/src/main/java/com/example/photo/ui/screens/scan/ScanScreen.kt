package com.example.photo.ui.screens.scan

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import com.example.photo.model.ScanPhase
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.photo.data.ScanStageRates
import com.example.photo.model.FullPipelineEtaEstimator
import com.example.photo.model.FullPipelineEtaSnapshot
import com.example.photo.model.ScanEtaCalculator
import com.example.photo.model.ScanProgressInfo
import com.example.photo.model.ScanState
import com.example.photo.model.ScanTelemetryFormatter
import com.example.photo.ui.components.GlassIconRing
import com.example.photo.ui.components.GlassPrimaryButton
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.PermissionManager

/**
 * AMOLED Liquid Glass & Light Mode Scan & Library Access Screen.
 * Features live multi-folder telemetry during active scans and two uncluttered capsule quick actions below.
 */
@Composable
fun ScanScreen(
    scanProgress: ScanProgressInfo,
    onStartScan: () -> Unit,
    onPauseScan: () -> Unit,
    onResumeScan: () -> Unit,
    onCancelScan: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    libraryTotalCount: Int = 0,
    libraryAnalyzedCount: Int = 0,
    libraryPendingCount: Int = 0,
    libraryScreenshotsCount: Int = 0,
    libraryNonScreenshotsCount: Int = 0,
    duplicateCount: Int = scanProgress.duplicateImages,
    duplicateTotalBytes: Long = 0L,
    folderCount: Int = 0,
    onOpenDuplicates: () -> Unit = {},
    onOpenFoldersAndInsights: () -> Unit = {},
    hasSeenFoldersInsightsTour: Boolean? = true,
    onDismissFoldersInsightsTour: () -> Unit = {},
    persistedStageRates: ScanStageRates = ScanStageRates()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val colors = LocalAppColors.current

    val mediaPermissions = remember {
        PermissionManager.requiredMediaPermissions()
    }

    var hasPermission by remember {
        mutableStateOf(PermissionManager.hasMediaReadAccess(context))
    }

    var rootWindowOffset by remember { mutableStateOf(Offset.Zero) }
    var containerWidthPx by remember { mutableIntStateOf(0) }
    var foldersPillWindowBounds by remember { mutableStateOf<Rect?>(null) }

    val showFoldersCoachmark = hasPermission &&
        hasSeenFoldersInsightsTour == false &&
        foldersPillWindowBounds != null &&
        containerWidthPx > 0

    val foldersTargetLocalBounds = remember(foldersPillWindowBounds, rootWindowOffset) {
        foldersPillWindowBounds?.let { win ->
            Rect(
                left = win.left - rootWindowOffset.x,
                top = win.top - rootWindowOffset.y,
                right = win.right - rootWindowOffset.x,
                bottom = win.bottom - rootWindowOffset.y
            )
        }
    }

    var permissionDeniedCount by remember { mutableStateOf(0) }

    // Re-evaluate media access when returning from Android System Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasPermission = PermissionManager.hasMediaReadAccess(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = PermissionManager.hasMediaReadAccess(context) ||
            PermissionManager.isMediaAccessGranted(Build.VERSION.SDK_INT, result)
        hasPermission = granted
        if (granted) {
            permissionDeniedCount = 0
            onStartScan()
        } else {
            permissionDeniedCount++
        }
    }

    val handleStartScanWithPreFlight: () -> Unit = {
        val hasImages = PermissionManager.hasMediaReadAccess(context)
        val hasVideos = PermissionManager.hasVideoReadAccess(context)
        if (hasImages && (hasVideos || permissionDeniedCount > 0)) {
            hasPermission = true
            onStartScan()
        } else if (hasImages && !hasVideos) {
            hasPermission = true
            permissionLauncher.launch(PermissionManager.requiredVideoPermissions())
        } else {
            hasPermission = false
            if (permissionDeniedCount >= 2 && !PermissionManager.shouldShowMediaRationale(context)) {
                PermissionManager.openAppPermissionSettings(context)
            } else {
                permissionLauncher.launch(mediaPermissions)
            }
        }
    }

    val effectiveDuplicatesCount = if (scanProgress.state.isActive) {
        maxOf(scanProgress.duplicateImages, duplicateCount)
    } else {
        maxOf(duplicateCount, scanProgress.duplicateImages)
    }
    val effectiveDuplicateBytes = if (scanProgress.state.isActive) {
        maxOf(scanProgress.duplicateBytes, duplicateTotalBytes)
    } else {
        maxOf(duplicateTotalBytes, scanProgress.duplicateBytes)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .onGloballyPositioned { coords ->
                rootWindowOffset = coords.positionInWindow()
                containerWidthPx = coords.size.width
            }
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            GlassTopBar(
                title = "Scan & Library Access",
                onBackClick = onBackClick
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = AppSpacing.lg)
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(AppSpacing.md))

                if (!hasPermission) {
                    PermissionRationaleCard(
                        permissionDeniedCount = permissionDeniedCount,
                        onRequestPermission = {
                            if (permissionDeniedCount >= 2 && !PermissionManager.shouldShowMediaRationale(context)) {
                                PermissionManager.openAppPermissionSettings(context)
                            } else {
                                permissionLauncher.launch(mediaPermissions)
                            }
                        },
                        onOpenSettings = {
                            PermissionManager.openAppPermissionSettings(context)
                        }
                    )
                } else {
                    ScanDashboardCard(
                        scanProgress = scanProgress,
                        libraryTotalCount = libraryTotalCount,
                        libraryAnalyzedCount = libraryAnalyzedCount,
                        libraryPendingCount = libraryPendingCount,
                        libraryScreenshotsCount = libraryScreenshotsCount,
                        libraryNonScreenshotsCount = libraryNonScreenshotsCount,
                        effectiveDuplicatesCount = effectiveDuplicatesCount,
                        persistedStageRates = persistedStageRates,
                        onStartScan = handleStartScanWithPreFlight,
                        onPauseScan = onPauseScan,
                        onResumeScan = onResumeScan,
                        onCancelScan = onCancelScan,
                        onDoneClick = onBackClick
                    )

                    Spacer(modifier = Modifier.height(22.dp))

                    // Actionable High-Spaced Capsule 1: Duplicates
                    ScanActionCapsulePill(
                        leadingIcon = AppIcons.Copy,
                        title = "$effectiveDuplicatesCount Duplicate${if (effectiveDuplicatesCount == 1) "" else "s"} Found (${ScanTelemetryFormatter.formatBytesCompact(effectiveDuplicateBytes)})",
                        trailingActionText = "Review",
                        onClick = onOpenDuplicates
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Actionable High-Spaced Capsule 2: Folders & Insights
                    val safeFolders = folderCount.coerceAtLeast(1)
                    ScanActionCapsulePill(
                        leadingIcon = AppIcons.IntelligenceClassification,
                        title = "Folders & Insights",
                        trailingActionText = "Tweak $safeFolders folder${if (safeFolders == 1) "" else "s"} & AI analytics",
                        onClick = {
                            if (hasSeenFoldersInsightsTour == false) {
                                onDismissFoldersInsightsTour()
                            }
                            onOpenFoldersAndInsights()
                        },
                        modifier = Modifier.onGloballyPositioned { coords ->
                            foldersPillWindowBounds = coords.boundsInWindow()
                        }
                    )

                    // Optimize Background Battery helper banner when OS restricts background execution
                    val isBatteryOptimized = remember(context, scanProgress.state) {
                        val pm = context.getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager
                        pm?.isIgnoringBatteryOptimizations(context.packageName) == false
                    }
                    if (isBatteryOptimized) {
                        Spacer(modifier = Modifier.height(12.dp))
                        ScanActionCapsulePill(
                            leadingIcon = AppIcons.PerformanceBattery,
                            title = "Optimize Background Battery",
                            trailingActionText = "Allow Unrestricted",
                            onClick = {
                                val reqIntent = android.content.Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                    data = android.net.Uri.parse("package:${context.packageName}")
                                }
                                val fallbackIntent = android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                runCatching { context.startActivity(reqIntent) }
                                    .onFailure { runCatching { context.startActivity(fallbackIntent) } }
                            }
                        )
                    }

                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                        var hasManageMedia by remember(context) {
                            mutableStateOf(
                                com.example.photo.engine.storage.MediaStorageManager.canInstantManageMedia(context)
                            )
                        }
                        val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
                        androidx.compose.runtime.DisposableEffect(lifecycleOwner, context) {
                            val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                                if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                                    hasManageMedia = com.example.photo.engine.storage.MediaStorageManager.canInstantManageMedia(context)
                                }
                            }
                            lifecycleOwner.lifecycle.addObserver(observer)
                            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        ScanActionCapsulePill(
                            leadingIcon = AppIcons.Trash,
                            title = "Instant Delete Without Popups",
                            trailingActionText = if (hasManageMedia) "Enabled" else "Allow Media Access",
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        com.example.photo.engine.storage.MediaStorageManager.createManageMediaSettingsIntent(context)
                                    )
                                }
                            }
                        )
                    }
                }

                // Generous lower-canvas breathing room per minimal layout spec
                Spacer(modifier = Modifier.height(AppSpacing.subScreenBottomPadding + 56.dp))
            }
        }

        FoldersInsightsCoachmarkOverlay(
            visible = showFoldersCoachmark,
            targetBounds = foldersTargetLocalBounds,
            containerWidthPx = containerWidthPx,
            onOpenFolders = {
                onDismissFoldersInsightsTour()
                onOpenFoldersAndInsights()
            },
            onDismissTour = onDismissFoldersInsightsTour
        )
    }
}

@Composable
private fun PermissionRationaleCard(
    permissionDeniedCount: Int,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(AppRadii.cardLarge)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.cardFillBrush)
            .border(1.dp, colors.cardBorderBrush, shape)
            .padding(AppSpacing.xl),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            GlassIconRing(
                icon = AppIcons.PrivacySecurity,
                size = 64.dp,
                iconSize = 30.dp
            )

            Spacer(modifier = Modifier.height(AppSpacing.lg))

            Text(
                text = "Media Access Required",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                ),
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(AppSpacing.sm))

            Text(
                text = "To organize, categorize, and extract text from your screenshots and photos locally on this device, this app requires read access to your image library.",
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 13.sp,
                    color = colors.textSecondary
                ),
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(AppSpacing.md))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(AppRadii.card))
                    .background(colors.surfaceElevated)
                    .border(1.dp, colors.border, RoundedCornerShape(AppRadii.card))
                    .padding(AppSpacing.md)
            ) {
                Text(
                    text = "• Local-only processing\n• No images uploaded to the cloud\n• Supports partial photo access on Android 14+",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = colors.textPrimary,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                )
            }

            Spacer(modifier = Modifier.height(AppSpacing.xl))

            if (permissionDeniedCount >= 2) {
                Text(
                    text = "Permission was permanently denied. Please grant photo access in Android System Settings to proceed.",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = Color(0xFFF87171),
                        fontSize = 12.sp
                    ),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(AppSpacing.md))
                GlassPrimaryButton(
                    text = "Open App Settings",
                    onClick = onOpenSettings,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                GlassPrimaryButton(
                    text = "Grant Permission",
                    onClick = onRequestPermission,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun ScanDashboardCard(
    scanProgress: ScanProgressInfo,
    libraryTotalCount: Int,
    libraryAnalyzedCount: Int,
    libraryPendingCount: Int,
    libraryScreenshotsCount: Int,
    libraryNonScreenshotsCount: Int,
    effectiveDuplicatesCount: Int,
    persistedStageRates: ScanStageRates = ScanStageRates(),
    onStartScan: () -> Unit,
    onPauseScan: () -> Unit,
    onResumeScan: () -> Unit,
    onCancelScan: () -> Unit,
    onDoneClick: () -> Unit
) {
    val colors = LocalAppColors.current
    val isRunning = scanProgress.state.isRunning
    val isPaused = scanProgress.state.isPaused
    val isScanningActive = isRunning || isPaused

    val useLiveCounts = isScanningActive || scanProgress.totalDiscovered > 0 || scanProgress.state == ScanState.COMPLETED
    var maxDiscoveredInSession by remember { mutableIntStateOf(0) }
    var maxProcessedInSession by remember { mutableIntStateOf(0) }
    var maxPercentInSession by remember { mutableIntStateOf(0) }

    val isSessionResetState = scanProgress.state == ScanState.IDLE ||
        scanProgress.state == ScanState.INITIAL ||
        scanProgress.state == ScanState.CANCELLED

    val rawDiscovered = if (useLiveCounts) scanProgress.totalDiscovered else libraryTotalCount
    val rawProcessed = if (useLiveCounts) scanProgress.imagesProcessed else libraryAnalyzedCount
    val rawPercent = scanProgress.progressPercent.coerceIn(0, 100)

    val displayDiscovered: Int
    val displayProcessed: Int
    val displayPercent: Int
    if (isSessionResetState) {
        maxDiscoveredInSession = 0
        maxProcessedInSession = 0
        maxPercentInSession = 0
        displayDiscovered = rawDiscovered
        displayProcessed = rawProcessed.coerceIn(0, displayDiscovered)
        displayPercent = rawPercent
    } else {
        val nextDiscovered = maxOf(rawDiscovered, maxDiscoveredInSession, rawProcessed)
        val nextProcessed = maxOf(rawProcessed, maxProcessedInSession).coerceIn(0, nextDiscovered)
        val nextPercent = maxOf(rawPercent, maxPercentInSession).coerceIn(0, 100)
        maxDiscoveredInSession = nextDiscovered
        maxProcessedInSession = nextProcessed
        maxPercentInSession = nextPercent
        displayDiscovered = nextDiscovered
        displayProcessed = nextProcessed
        displayPercent = nextPercent
    }
    val displayPending = if (useLiveCounts) (displayDiscovered - displayProcessed).coerceAtLeast(0) else libraryPendingCount
    val displayDuplicates = if (useLiveCounts) maxOf(scanProgress.duplicateImages, effectiveDuplicatesCount) else effectiveDuplicatesCount
    val displayScreenshots = if (scanProgress.screenshotsCount > 0) scanProgress.screenshotsCount else libraryScreenshotsCount
    val displayOtherImages = if (scanProgress.nonScreenshotsCount > 0) {
        scanProgress.nonScreenshotsCount
    } else if (libraryNonScreenshotsCount > 0) {
        libraryNonScreenshotsCount
    } else {
        (displayDiscovered - displayScreenshots).coerceAtLeast(0)
    }

    val isDoneIdle = scanProgress.state == ScanState.COMPLETED ||
        (!isScanningActive && scanProgress.state in setOf(ScanState.INITIAL, ScanState.IDLE) && displayDiscovered > 0)

    val haptic = LocalHapticFeedback.current
    val pipelineEstimator = remember { FullPipelineEtaEstimator(persistedStageRates) }
    LaunchedEffect(persistedStageRates) {
        pipelineEstimator.seedPersistedRates(persistedStageRates)
    }

    val latestProgress by rememberUpdatedState(scanProgress)
    val latestDiscovered by rememberUpdatedState(displayDiscovered)
    val latestProcessed by rememberUpdatedState(displayProcessed)
    val latestPending by rememberUpdatedState(displayPending)

    var fullEtaSnapshot by remember { mutableStateOf(FullPipelineEtaSnapshot()) }
    var displayCountdownSec by remember { mutableLongStateOf(0L) }
    var wasPaused by remember { mutableStateOf(false) }
    var wasRunningOrPaused by remember { mutableStateOf(false) }

    LaunchedEffect(
        scanProgress.state,
        scanProgress.phase,
        displayDiscovered,
        displayProcessed,
        displayPending,
        scanProgress.pendingHashCount,
        scanProgress.pendingOcrCount,
        scanProgress.pendingCategoryCount,
        scanProgress.discoveryFraction
    ) {
        val pendingCounts = FullPipelineEtaEstimator.deriveStagePendingCounts(
            info = scanProgress,
            displayDiscovered = displayDiscovered,
            displayPending = displayPending
        )
        val activeStage = FullPipelineEtaEstimator.mapScanPhaseToBenchmarkStage(scanProgress.phase)
        val isTrueCompletion = scanProgress.state == ScanState.COMPLETED &&
            displayPending == 0 &&
            pendingCounts.totalPendingAcrossStages == 0

        when {
            isTrueCompletion -> {
                if (wasRunningOrPaused) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                wasRunningOrPaused = false
                wasPaused = false
                displayCountdownSec = 0L
                fullEtaSnapshot = pipelineEstimator.update(
                    pendingCounts = pendingCounts,
                    activeStage = activeStage,
                    processedInActiveStage = displayProcessed,
                    isPaused = false,
                    isCompleted = true
                )
            }
            isPaused -> {
                wasRunningOrPaused = true
                if (!wasPaused) {
                    wasPaused = true
                    val frozen = pipelineEstimator.onPause(pendingCounts)
                    fullEtaSnapshot = frozen
                    if (frozen.totalRemainingSeconds > 0L) {
                        displayCountdownSec = frozen.totalRemainingSeconds
                    }
                }
            }
            isRunning -> {
                wasRunningOrPaused = true
                val next = if (wasPaused) {
                    wasPaused = false
                    val resumed = pipelineEstimator.onResume(
                        pendingCounts = pendingCounts,
                        processedCountInActiveStage = displayProcessed,
                        activeStage = activeStage
                    )
                    displayCountdownSec = resumed.totalRemainingSeconds
                    resumed
                } else {
                    if (displayProcessed == 0 && scanProgress.elapsedMillis < 350L && scanProgress.discoveryFraction == 0f) {
                        pipelineEstimator.resetSession()
                    }
                    pipelineEstimator.update(
                        pendingCounts = pendingCounts,
                        activeStage = activeStage,
                        processedInActiveStage = displayProcessed,
                        isPaused = false,
                        isCompleted = false
                    )
                }
                fullEtaSnapshot = next
                if (displayCountdownSec <= 0L && next.totalRemainingSeconds > 0L) {
                    displayCountdownSec = next.totalRemainingSeconds
                }
            }
            scanProgress.state in setOf(ScanState.INITIAL, ScanState.CANCELLED, ScanState.FAILED) -> {
                wasRunningOrPaused = false
                wasPaused = false
                pipelineEstimator.resetSession()
                displayCountdownSec = 0L
                fullEtaSnapshot = FullPipelineEtaSnapshot()
            }
        }
    }

    LaunchedEffect(isRunning) {
        if (isRunning) {
            while (true) {
                kotlinx.coroutines.delay(1_000L)
                val cur = latestProgress
                val pendingCounts = FullPipelineEtaEstimator.deriveStagePendingCounts(
                    info = cur,
                    displayDiscovered = latestDiscovered,
                    displayPending = latestPending
                )
                val activeStage = FullPipelineEtaEstimator.mapScanPhaseToBenchmarkStage(cur.phase)
                val sampled = pipelineEstimator.update(
                    pendingCounts = pendingCounts,
                    activeStage = activeStage,
                    processedInActiveStage = latestProcessed,
                    isPaused = false,
                    isCompleted = false
                )
                fullEtaSnapshot = sampled
                val hasWork = pendingCounts.totalPendingAcrossStages > 0 || isRunning
                displayCountdownSec = pipelineEstimator.advanceDisplayTick(
                    currentDisplayedSec = displayCountdownSec,
                    targetRemainingSec = sampled.totalRemainingSeconds,
                    hasAnyPendingWork = hasWork
                )
            }
        }
    }

    val isDarkSurface = colors.textPrimary.luminance() > 0.5f
    val timerColor = when {
        isPaused -> Color(0xFFF59E0B)
        isDarkSurface -> Color(0xFF34D399)
        else -> Color(0xFF16A34A)
    }
    val hasAnyRemainingWork = fullEtaSnapshot.pendingCounts.totalPendingAcrossStages > 0 ||
        displayPending > 0 ||
        isRunning
    val topRightTimerText = when {
        !isScanningActive && (scanProgress.state == ScanState.COMPLETED || isDoneIdle) ->
            ScanTelemetryFormatter.formatElapsedClock(scanProgress.elapsedMillis)
        isPaused -> {
            val sec = displayCountdownSec.coerceAtLeast(fullEtaSnapshot.totalRemainingSeconds)
            if (sec > 0L) "Paused · ${ScanEtaCalculator.formatCountdownClock(sec)}" else "Paused"
        }
        isRunning && scanProgress.phase == ScanPhase.CATEGORY_DISCOVERY && displayPending == 0 ->
            ScanTelemetryFormatter.formatElapsedClock(scanProgress.elapsedMillis)
        else -> {
            val sec = displayCountdownSec
                .takeIf { it > 0L }
                ?: fullEtaSnapshot.totalRemainingSeconds.takeIf { it > 0L }
                ?: if (hasAnyRemainingWork) 1L else 0L
            ScanEtaCalculator.formatCountdownClock(sec)
        }
    }

    val headlineText = when {
        isRunning -> ScanTelemetryFormatter.phaseHeadline(scanProgress.phase, scanProgress.currentFolderLabel)
        isPaused -> "Scan Paused"
        scanProgress.state == ScanState.NO_IMAGES_FOUND -> "No Images Found"
        scanProgress.state == ScanState.CANCELLED -> "Scan Cancelled"
        scanProgress.state == ScanState.FAILED -> "Scan Failed"
        isDoneIdle -> "Scan Complete"
        else -> "Ready to Scan"
    }

    val shape = RoundedCornerShape(AppRadii.cardLarge)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.cardFillBrush)
            .border(1.dp, colors.cardBorderBrush, shape)
            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xl),
        contentAlignment = Alignment.Center
    ) {
        AnimatedVisibility(
            visible = isScanningActive || (scanProgress.state == ScanState.COMPLETED && displayDiscovered > 0),
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(150)),
            modifier = Modifier.align(Alignment.TopEnd)
        ) {
            Text(
                text = topRightTimerText,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = if (isPaused) 13.sp else 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                    color = timerColor
                ),
                maxLines = 1
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (isDoneIdle && !isScanningActive) {
                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF22C55E).copy(alpha = 0.16f))
                        .border(1.5.dp, Color(0xFF34D399).copy(alpha = 0.65f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Scan Complete",
                        tint = Color(0xFF34D399),
                        modifier = Modifier.size(32.dp)
                    )
                }
            } else {
                GlassIconRing(
                    icon = AppIcons.ScanningLibrary,
                    size = 60.dp,
                    iconSize = 28.dp
                )
            }

            Spacer(modifier = Modifier.height(AppSpacing.md))

            AnimatedContent(
                targetState = headlineText,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(150)) },
                label = "scanHeadlineTransition"
            ) { title ->
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    ),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Folder • File Metadata Subtext when scanning, or Last Synced + Private badge when idle
            AnimatedContent(
                targetState = isScanningActive,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(150)) },
                label = "scanSubtextMode"
            ) { active ->
                if (active) {
                    val folderLabel = scanProgress.currentFolderLabel?.takeIf { it.isNotBlank() }
                    val fileName = scanProgress.currentFileName?.takeIf { it.isNotBlank() }
                    val activeLine = when {
                        folderLabel != null && fileName != null -> "$folderLabel • $fileName"
                        fileName != null -> fileName
                        else -> scanProgress.statusMessage
                    }
                    val folderIcon = if (folderLabel.equals("Camera", ignoreCase = true)) {
                        AppIcons.Gallery
                    } else {
                        AppIcons.Folder
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = folderIcon,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = activeLine,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.sp,
                                color = colors.textSecondary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    val syncTimeMs = scanProgress.lastCompletedTimestampMs
                        ?: if (scanProgress.state == ScanState.COMPLETED) scanProgress.timestamp else null
                    val idleSubtext = if (isDoneIdle) {
                        "All screenshots & non-screenshots are indexed and ready"
                    } else {
                        "${ScanTelemetryFormatter.formatLastSyncedText(syncTimeMs)} • 100% On-device & private"
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = AppIcons.Lock,
                            contentDescription = null,
                            tint = colors.textMuted,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = idleSubtext,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.sp,
                                color = colors.textSecondary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            if (!isScanningActive && isDoneIdle && displayDiscovered > 0) {
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.surfaceElevated)
                        .border(1.dp, colors.border, CircleShape)
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "Screenshots: $displayScreenshots • Other Images: $displayOtherImages • Duplicates: $displayDuplicates",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.textSecondary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (scanProgress.state == ScanState.FAILED && !scanProgress.errorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = scanProgress.errorMessage,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        color = Color(0xFFF87171)
                    ),
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Live 3-Step Phase Indicator + Progress Bar + Throughput/ETA Line (smoothly reveals during active scan)
            AnimatedVisibility(
                visible = isScanningActive,
                enter = fadeIn(tween(200)) + expandVertically(tween(220)),
                exit = fadeOut(tween(180)) + shrinkVertically(tween(200))
            ) {
                val animatedFraction by animateFloatAsState(
                    targetValue = scanProgress.progressFraction,
                    animationSpec = tween(durationMillis = 160),
                    label = "scanLinearProgress"
                )
                val targetBarColor = if (scanProgress.isDiscoveringPhase) {
                    if (isDarkSurface) Color(0xFF34D399) else Color(0xFF22C55E)
                } else {
                    if (isDarkSurface) Color(0xFF60A5FA) else Color(0xFF3B82F6)
                }
                val animatedBarColor by animateColorAsState(
                    targetValue = targetBarColor,
                    animationSpec = tween(durationMillis = 350),
                    label = "scanPhaseBarColor"
                )
                val curStepIdx = when (scanProgress.phase) {
                    ScanPhase.DISCOVERING_IMAGES,
                    ScanPhase.SCANNING_SCREENSHOTS,
                    ScanPhase.IDLE -> 1
                    ScanPhase.SCANNING_NON_SCREENSHOTS,
                    ScanPhase.INDEXING -> 2
                    ScanPhase.OCR_PROCESSING,
                    ScanPhase.AI_IMAGE_ANALYSIS,
                    ScanPhase.CLASSIFICATION,
                    ScanPhase.CATEGORY_DISCOVERY,
                    ScanPhase.SEARCH_INDEXING,
                    ScanPhase.FINALIZING -> 3
                }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(modifier = Modifier.height(AppSpacing.md))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ScanPhaseStepChip(
                            label = "1. Screenshots",
                            isActive = curStepIdx == 1,
                            isDone = curStepIdx > 1,
                            modifier = Modifier.weight(1f)
                        )
                        ScanPhaseStepChip(
                            label = "2. Non-Screenshots",
                            isActive = curStepIdx == 2,
                            isDone = curStepIdx > 2,
                            modifier = Modifier.weight(1.15f)
                        )
                        ScanPhaseStepChip(
                            label = "3. Categories",
                            isActive = curStepIdx == 3,
                            isDone = false,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { animatedFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape),
                        color = animatedBarColor,
                        trackColor = colors.surfaceElevated
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    val rawStatusLine = if (isPaused) {
                        "Paused at $displayPercent% ($displayPending remaining)"
                    } else {
                        ScanTelemetryFormatter.formatProgressSubtitle(
                            scanProgress.copy(
                                totalDiscovered = displayDiscovered,
                                imagesProcessed = displayProcessed,
                                pendingAnalysis = displayPending
                            )
                        )
                    }
                    val pctToken = "$displayPercent%"
                    val styledStatus = androidx.compose.ui.text.buildAnnotatedString {
                        val idx = rawStatusLine.indexOf(pctToken)
                        if (idx >= 0) {
                            append(rawStatusLine.substring(0, idx))
                            pushStyle(
                                androidx.compose.ui.text.SpanStyle(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = colors.textPrimary
                                )
                            )
                            append(pctToken)
                            pop()
                            append(rawStatusLine.substring(idx + pctToken.length))
                        } else {
                            append(rawStatusLine)
                        }
                    }
                    Text(
                        text = styledStatus,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.5.sp,
                            color = colors.textSecondary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.lg))

            // 4-Column Live Metrics Table
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                ScanStatItem(label = "Discovered", value = displayDiscovered.toString(), modifier = Modifier.weight(1f))
                ScanStatItem(label = "Processed", value = displayProcessed.toString(), modifier = Modifier.weight(1f))
                ScanStatItem(label = "Pending", value = displayPending.toString(), modifier = Modifier.weight(1f))
                ScanStatItem(label = "Duplicates", value = displayDuplicates.toString(), modifier = Modifier.weight(1f))
            }

            Spacer(modifier = Modifier.height(AppSpacing.lg))

            // Contextual Primary Call-to-Action (smooth swap between Active Pause/Cancel and Idle Rescan Device)
            AnimatedContent(
                targetState = when {
                    isRunning -> 1
                    isPaused -> 2
                    else -> 0
                },
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(150)) },
                label = "scanButtonsTransition"
            ) { mode ->
                when (mode) {
                    1 -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ScanTransparentPillButton(
                                text = "Pause",
                                onClick = onPauseScan,
                                isDestructive = false,
                                modifier = Modifier.weight(1f)
                            )
                            ScanTransparentPillButton(
                                text = "Cancel",
                                onClick = onCancelScan,
                                isDestructive = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    2 -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            GlassPrimaryButton(
                                text = "Resume",
                                onClick = onResumeScan,
                                modifier = Modifier.weight(1f)
                            )
                            ScanTransparentPillButton(
                                text = "Cancel",
                                onClick = onCancelScan,
                                isDestructive = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    else -> {
                        if (isDoneIdle || displayDiscovered > 0) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                GlassPrimaryButton(
                                    text = "Done",
                                    onClick = onDoneClick,
                                    modifier = Modifier.weight(1f)
                                )
                                ScanTransparentPillButton(
                                    text = "Rescan Library",
                                    onClick = onStartScan,
                                    isDestructive = false,
                                    modifier = Modifier.weight(1.15f)
                                )
                            }
                        } else {
                            GlassPrimaryButton(
                                text = "Start Scan",
                                icon = AppIcons.ScanningLibrary,
                                onClick = onStartScan,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanTransparentPillButton(
    text: String,
    onClick: () -> Unit,
    isDestructive: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val isDestructiveColor = if (colors.isDark) Color(0xFFF87171) else Color(0xFFDC2626)
    val strokeColor = if (isDestructive) isDestructiveColor.copy(alpha = 0.42f) else colors.border
    val textColor = if (isDestructive) isDestructiveColor else colors.textPrimary

    OutlinedButton(
        onClick = onClick,
        shape = CircleShape,
        border = androidx.compose.foundation.BorderStroke(1.dp, strokeColor),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = Color.Transparent,
            contentColor = textColor
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        modifier = modifier.height(44.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = textColor
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun ScanActionCapsulePill(
    leadingIcon: ImageVector,
    title: String,
    trailingActionText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(CircleShape)
            .background(colors.cardFillBrush)
            .border(1.dp, colors.cardBorderBrush, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = leadingIcon,
            contentDescription = null,
            tint = colors.textPrimary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = trailingActionText,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = colors.textSecondary
            ),
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
            imageVector = AppIcons.ChevronRight,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(13.dp)
        )
    }
}

@Composable
private fun ScanStatItem(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
                color = colors.textPrimary
            ),
            maxLines = 1
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                color = colors.textSecondary
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun ScanPhaseStepChip(
    label: String,
    isActive: Boolean,
    isDone: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val accent = when {
        isDone -> Color(0xFF34D399)
        isActive -> Color(0xFF60A5FA)
        else -> colors.textMuted
    }
    val bg = when {
        isDone -> Color(0xFF22C55E).copy(alpha = 0.14f)
        isActive -> Color(0xFF3B82F6).copy(alpha = 0.16f)
        else -> colors.surfaceElevated
    }
    Row(
        modifier = modifier
            .height(36.dp)
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, accent.copy(alpha = if (isActive || isDone) 0.55f else 0.25f), CircleShape)
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isDone) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 12.sp,
                letterSpacing = (-0.2).sp,
                fontWeight = FontWeight.SemiBold,
                color = if (isActive || isDone) colors.textPrimary else colors.textMuted
            ),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}
