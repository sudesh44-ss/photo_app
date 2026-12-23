package com.example.photo.ui.screens.viewer

import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Link
import androidx.compose.runtime.mutableStateListOf

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Cast
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Deblur
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EditCalendar
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import com.example.photo.engine.ingestion.MediaRenameRepository
import com.example.photo.engine.security.findFragmentActivity
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.example.photo.engine.ai.BurstStack
import com.example.photo.engine.ai.BurstStackManager
import com.example.photo.engine.editor.PhotoUnblurUpscaler
import com.example.photo.engine.viewer.DocumentAndSlidesExportEngine
import com.example.photo.engine.viewer.DocumentScannerProcessor
import com.example.photo.ui.screens.editor.UnblurRestoreModal
import com.example.photo.engine.viewer.GlimpseLensResult
import com.example.photo.engine.viewer.LensBarcodeKind
import com.example.photo.engine.viewer.MediaExifDetails
import com.example.photo.engine.viewer.SubjectCutoutEngine
import com.example.photo.engine.viewer.SubjectCutoutResult
import com.example.photo.engine.viewer.ViewerUtilities
import com.example.photo.data.MediaRepository
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import com.example.photo.ui.components.MediaDragAndDropHelper
import kotlinx.coroutines.withTimeoutOrNull
import com.example.photo.engine.editor.RotationGestureMath
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Scale
import com.example.photo.data.PersonCluster
import com.example.photo.data.findDuplicateNamedCluster
import com.example.photo.engine.ai.NormalizedFaceBounds
import com.example.photo.engine.db.dao.DetectedPersonInImage
import com.example.photo.engine.db.dao.LowConfidenceFaceNudge
import com.example.photo.ui.screens.collections.DuplicatePersonNameMergeDialog
import com.example.photo.ui.screens.collections.PersonCircularAvatar
import com.example.photo.util.AppImageLoader
import com.example.photo.util.PersistentThumbModel
import com.example.photo.util.ThumbnailCacheManager
import kotlin.math.roundToInt
import java.io.File
import com.example.photo.model.CategoryItem
import com.example.photo.model.CollectionItem
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.components.AppTooltipIconButton
import com.example.photo.ui.components.ConfirmationDialog
import com.example.photo.ui.components.ExpandableSection
import com.example.photo.ui.components.GlassIconRing
import com.example.photo.ui.components.GlassPill
import com.example.photo.ui.components.SwipeToDismissMediaContainer
import com.example.photo.ui.components.ThumbnailBoundsRegistry
import com.example.photo.ui.components.ThumbnailCache
import com.example.photo.ui.theme.AmoledBackground
import com.example.photo.ui.theme.GlassBorder
import com.example.photo.ui.theme.GlassBorderSubtle
import com.example.photo.ui.theme.GlassCardFill
import com.example.photo.ui.theme.GlassSurfaceElevated
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.ui.theme.TextMuted
import com.example.photo.ui.theme.TextPrimary
import com.example.photo.ui.theme.TextSecondary
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.util.ShareHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * AMOLED Pitch-Black + Monochrome Liquid Glass Screenshot Detail & Viewer Screen.
 * Features zoom & pan, OCR inspector, intelligence insights, metadata exploration,
 * and feedback controls with zero colored container bloat.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ViewerScreen(
    item: ScreenshotItem?,
    items: List<ScreenshotItem> = emptyList(),
    initialIndex: Int = 0,
    categories: List<CategoryItem>,
    collections: List<CollectionItem>,
    allExistingTags: List<String> = emptyList(),
    onBackClick: () -> Unit,
    onNavigateToItem: ((Long) -> Unit)? = null,
    onToggleFavorite: (Long) -> Unit,
    onMoveToRecycleBin: (Long) -> Unit,
    onAssignCategory: (Long, String?) -> Unit,
    onCreateAndAssignCategory: (Long, String) -> Unit = { _, _ -> },
    onAddToCollection: (Long, String) -> Unit,
    onMoveToCollection: (Long, String) -> Unit = { _, _ -> },
    onCreateCollection: (String) -> CollectionItem = { CollectionItem(it, it) },
    onUpdateTags: (Long, List<String>) -> Unit,
    onRecordFeedback: (Long, String?, Boolean, String?) -> Unit,
    onConfirmCategory: (Long) -> Unit = {},
    onRejectCategory: (Long, String) -> Unit = { _, _ -> },
    onMarkUncertain: (Long) -> Unit = {},
    onFindSimilar: ((Long) -> Unit)? = null,
    onToggleHide: ((Long, Boolean) -> Unit)? = null,
    onToggleArchive: ((Long, Boolean) -> Unit)? = null,
    onRestoreFromRecycleBin: ((Long) -> Unit)? = null,
    onPermanentlyDelete: ((Long) -> Unit)? = null,
    onLoadPeopleInImage: (suspend (Long) -> List<DetectedPersonInImage>)? = null,
    allPeople: List<PersonCluster> = emptyList(),
    onRenamePerson: ((Long, String?) -> Unit)? = null,
    onMergePeople: ((Long, Long) -> Unit)? = null,
    onPersonClick: ((Long) -> Unit)? = null,
    onAlbumClick: ((String) -> Unit)? = null,
    onLocationClick: ((placeTitle: String?, latitude: Double?, longitude: Double?) -> Unit)? = null,
    collectionCoverItems: Map<String, ScreenshotItem> = emptyMap(),
    onEditClick: ((Long) -> Unit)? = null,
    onRenameMedia: ((Long, String, Boolean) -> MediaRepository.MediaRenameResult)? = null,
    onJumpToDateInTimeline: ((ScreenshotItem) -> Unit)? = null,
    onOpenInFolder: ((ScreenshotItem) -> Unit)? = null,
    onEnsureImageAnalyzed: (suspend (ScreenshotItem) -> Unit)? = null,
    onOpenFaceFeedback: ((Long) -> Unit)? = null,
    onRescanFaces: (suspend (ScreenshotItem) -> Int)? = null,
    onSaveManualFaceRegion: (suspend (ScreenshotItem, com.example.photo.engine.ai.NormalizedFaceBounds) -> Boolean)? = null,
    onLoadLowConfidenceFace: (suspend (Long) -> LowConfidenceFaceNudge?)? = null,
    onDismissLowConfidenceNudge: ((Long) -> Unit)? = null,
    onSetAutoExpire: ((Long, Boolean) -> Unit)? = null,
    smartIntentExpiryAction: String = "RECYCLE_BIN",
    emergencyIceItems: List<ScreenshotItem> = emptyList(),
    onToggleEmergencyIce: ((Long, Boolean) -> Unit)? = null,
    onVerifyAuthenticity: (suspend (ScreenshotItem, Boolean) -> com.example.photo.engine.security.AuthenticityVerificationReport)? = null,
    onCompareAdjacent: ((Long, Long) -> Unit)? = null,
    onExtractAiPrompt: ((Long, Boolean) -> Unit)? = null,
    hasSeenPromptStudioIntro: Boolean = false,
    isTripleTapPromptEnabled: Boolean = false,
    keepScreenOnWhenViewingPhotos: Boolean = false,
    autoRotateWhenViewingPhotos: Boolean = true,
    onWatermarkCleanedSaved: ((Uri, Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    if (item == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(colors.background),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Screenshot not found",
                color = colors.textPrimary,
                style = MaterialTheme.typography.bodyLarge
            )
        }
        return
    }

    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var optimisticRemovedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var optimisticIceOverrides by remember { mutableStateOf<Map<Long, Boolean>>(emptyMap()) }

    val pagerItems = remember(items, item.id, optimisticRemovedIds) {
        val visible = items.filterNot { it.id in optimisticRemovedIds }
        when {
            visible.isNotEmpty() -> visible
            item.id !in optimisticRemovedIds -> listOf(item)
            else -> emptyList()
        }
    }
    val resolvedInitialIndex = remember(pagerItems, item.id, initialIndex) {
        val byId = pagerItems.indexOfFirst { it.id == item.id }
        if (byId >= 0) byId else initialIndex.coerceIn(0, (pagerItems.size - 1).coerceAtLeast(0))
    }
    val pagerState = rememberPagerState(initialPage = resolvedInitialIndex) { pagerItems.size.coerceAtLeast(1) }

    com.example.photo.engine.performance.ObserveUiScrollInteraction(
        isInteracting = pagerState.isScrollInProgress,
        sourceKey = "viewer_horizontal_pager"
    )

    // Pre-warm settledPage - 1 and settledPage + 1 frames on Dispatchers.IO for 0-jank 120FPS swiping
    LaunchedEffect(pagerState.settledPage, pagerItems) {
        if (pagerItems.isEmpty()) return@LaunchedEffect
        val settled = pagerState.settledPage.coerceIn(0, (pagerItems.size - 1).coerceAtLeast(0))
        val neighborModels = listOf(settled - 1, settled + 1)
            .mapNotNull { idx ->
                val neighbor = pagerItems.getOrNull(idx) ?: return@mapNotNull null
                neighbor.vaultFilePath?.let { java.io.File(it) } ?: neighbor.uri
            }
        if (neighborModels.isNotEmpty()) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                AppImageLoader.prewarmViewerModels(context, neighborModels)
            }
        }
    }

    LaunchedEffect(Unit) {
        com.example.photo.engine.cloud.ShareTargetRepository.prewarmShareTargets(context)
    }

    LaunchedEffect(item.id, pagerItems.size) {
        if (pagerItems.isEmpty()) return@LaunchedEffect
        val maxPage = (pagerItems.size - 1).coerceAtLeast(0)
        val rawTarget = pagerItems.indexOfFirst { it.id == item.id }
        val targetIdx = if (rawTarget >= 0) {
            rawTarget.coerceIn(0, maxPage)
        } else {
            pagerState.currentPage.coerceIn(0, maxPage)
        }
        if (pagerState.currentPage != targetIdx) {
            pagerState.scrollToPage(targetIdx)
        }
    }

    val safeCurrentPage = pagerState.currentPage.coerceIn(0, (pagerItems.size - 1).coerceAtLeast(0))
    val rawCurrentImage = pagerItems.getOrNull(safeCurrentPage) ?: item
    val currentImage = remember(rawCurrentImage, optimisticIceOverrides) {
        val iceOverride = optimisticIceOverrides[rawCurrentImage.id]
        if (iceOverride != null && iceOverride != rawCurrentImage.isEmergencyIce) {
            rawCurrentImage.copy(isEmergencyIce = iceOverride)
        } else {
            rawCurrentImage
        }
    }

    // Zoom, Pan, Rotate & Scroll state
    var scale by remember { mutableFloatStateOf(1f) }
    var isMomentaryZoomActive by remember { mutableStateOf(false) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var rawRotationDegrees by remember { mutableFloatStateOf(0f) }
    var rotationDegrees by remember { mutableFloatStateOf(0f) }
    var lastSnappedCardinal by remember { mutableStateOf<Float?>(null) }
    var isRotatingGesture by remember { mutableStateOf(false) }
    var isFullScreen by remember { mutableStateOf(false) }
    var detectedPeople by remember(currentImage.id) { mutableStateOf<List<DetectedPersonInImage>>(emptyList()) }
    var showFaceHighlights by remember(currentImage.id) { mutableStateOf(false) }
    var isSlideshowActive by remember { mutableStateOf(false) }
    var showAboutSheet by remember { mutableStateOf(false) }
    var exifDetails by remember(currentImage.id) { mutableStateOf<MediaExifDetails?>(null) }
    var showGlimpseLensSheet by remember { mutableStateOf(false) }
    var glimpseLensResult by remember(currentImage.id) { mutableStateOf<GlimpseLensResult?>(null) }
    var isScanningLens by remember(currentImage.id) { mutableStateOf(false) }
    var isAnalyzingIntelligence by remember(currentImage.id) { mutableStateOf(false) }
    var showMatchingVibesSheet by remember { mutableStateOf(false) }
    var showWatermarkDialog by remember { mutableStateOf(false) }
    var isApplyingWatermark by remember { mutableStateOf(false) }
    var showSuperDocumentSheet by remember { mutableStateOf(false) }
    var pendingSuperDocPdfBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var pendingPdfPptExportConfig by remember {
        mutableStateOf<Pair<com.example.photo.engine.viewer.ViewerExportFormat, String>?>(null)
    }
    var showWatermarkRemoverSheet by remember { mutableStateOf(false) }
    var detectedWatermark by remember(currentImage.id) {
        mutableStateOf<com.example.photo.engine.editor.WatermarkMaskSpec?>(null)
    }
    var sensitiveShieldStatus by remember(currentImage.id) {
        mutableStateOf<com.example.photo.engine.security.SensitiveDocScanResult?>(null)
    }
    var sensitiveBannerDismissed by remember(currentImage.id) { mutableStateOf(false) }
    var isRedactingSensitiveCopy by remember { mutableStateOf(false) }
    val safeViewLockFeatureEnabled by MediaRepository.getInstance(context)
        .userPreferencesRepository
        .safeViewLockEnabledFlow
        .collectAsState(initial = false)
    val ambientLightEffectEnabled by MediaRepository.getInstance(context)
        .userPreferencesRepository
        .ambientLightEffectEnabledFlow
        .collectAsState(initial = true)
    val neonHeartRippleEnabled by MediaRepository.getInstance(context)
        .userPreferencesRepository
        .neonHeartRippleEnabledFlow
        .collectAsState(initial = true)
    var heartBurstToken by remember { mutableIntStateOf(0) }
    var heartBurstOriginInRoot by remember { mutableStateOf<Offset?>(null) }
    val heartCollectorState = rememberHeartCollectorState()
    var rootViewerCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var favoriteButtonAnchorInRoot by remember { mutableStateOf<Offset?>(null) }
    var lastObservedFavMediaId by remember { mutableStateOf(currentImage.id) }
    var lastObservedFavState by remember { mutableStateOf(currentImage.isFavorite) }
    LaunchedEffect(currentImage.id, currentImage.isFavorite) {
        if (lastObservedFavMediaId == currentImage.id && !lastObservedFavState && currentImage.isFavorite) {
            heartBurstToken += 1
        }
        lastObservedFavMediaId = currentImage.id
        lastObservedFavState = currentImage.isFavorite
    }
    var isViewerLocked by remember { mutableStateOf(false) }
    var showEmergencyIceDialog by remember { mutableStateOf(false) }
    var lockPillRevealToken by remember { mutableStateOf(0) }
    var showLockedBackPrompt by remember { mutableStateOf(false) }
    val viewerActivity = remember(context) {
        context.findFragmentActivity() ?: (context as? Activity)
    }
    val promptKeyStore = remember(context) { com.example.photo.engine.ai.AiStudioKeyStore(context) }
    var tripleTapPulseToken by remember { mutableStateOf(0) }
    val lockConstraints = SafeViewLockPolicy.resolveLockConstraints(isViewerLocked)

    val unlockViewerSuccess: () -> Unit = {
        isViewerLocked = false
        showEmergencyIceDialog = false
        showLockedBackPrompt = false
        SafeViewLockController.stopLockTaskSafe(viewerActivity)
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        Toast.makeText(context, "Safe-View unlocked", Toast.LENGTH_SHORT).show()
    }

    val safeViewKeyguardLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            unlockViewerSuccess()
        } else {
            lockPillRevealToken += 1
        }
    }

    val requestSafeViewUnlock: () -> Unit = {
        lockPillRevealToken += 1
        com.example.photo.engine.security.BiometricUnlockHelper.requestViewerUnlock(
            context = context,
            activity = viewerActivity,
            onLaunchKeyguardCredentialIntent = { intent ->
                runCatching { safeViewKeyguardLauncher.launch(intent) }
                    .onFailure { Toast.makeText(context, "Device credential prompt unavailable", Toast.LENGTH_SHORT).show() }
            },
            onSuccess = unlockViewerSuccess,
            onFailure = { msg ->
                lockPillRevealToken += 1
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        )
    }

    LaunchedEffect(showLockedBackPrompt) {
        if (showLockedBackPrompt) {
            delay(1_800L)
            showLockedBackPrompt = false
        }
    }

    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose {
            SafeViewLockController.stopLockTaskSafe(viewerActivity)
        }
    }

    val previousActivityOrientation = remember(viewerActivity) {
        viewerActivity?.requestedOrientation ?: android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
    val isViewingActivePhoto = !currentImage.isVideo
    val shouldKeepScreenOn = com.example.photo.engine.viewer.ViewerDisplayPolicy.shouldKeepScreenOn(
        keepScreenOnEnabled = keepScreenOnWhenViewingPhotos,
        isViewingPhoto = isViewingActivePhoto
    )

    androidx.compose.runtime.DisposableEffect(viewerActivity, shouldKeepScreenOn) {
        val ownedWakeLock = com.example.photo.engine.viewer.ViewerDisplayPolicy.applyWakeLock(
            activity = viewerActivity,
            shouldKeepOn = shouldKeepScreenOn
        )
        onDispose {
            com.example.photo.engine.viewer.ViewerDisplayPolicy.releaseWakeLockIfOwned(
                activity = viewerActivity,
                ownedByViewer = ownedWakeLock
            )
        }
    }

    androidx.compose.runtime.DisposableEffect(viewerActivity, autoRotateWhenViewingPhotos, isViewingActivePhoto) {
        val targetOrientation = com.example.photo.engine.viewer.ViewerDisplayPolicy.resolveRequestedOrientation(
            autoRotateEnabled = autoRotateWhenViewingPhotos,
            isViewingPhoto = isViewingActivePhoto,
            previousOrientation = previousActivityOrientation
        )
        viewerActivity?.requestedOrientation = targetOrientation
        onDispose {
            viewerActivity?.requestedOrientation = previousActivityOrientation
        }
    }
    var activeIntrinsicImageSize by remember(currentImage.id) {
        mutableStateOf(
            if (currentImage.width > 0 && currentImage.height > 0) {
                Size(currentImage.width.toFloat(), currentImage.height.toFloat())
            } else {
                Size.Zero
            }
        )
    }
    val scrollState = rememberScrollState()

    LaunchedEffect(currentImage.id) {
        scale = 1f
        offset = Offset.Zero
        rawRotationDegrees = 0f
        rotationDegrees = 0f
        lastSnappedCardinal = null
        isRotatingGesture = false
        scrollState.scrollTo(0)
        detectedPeople = onLoadPeopleInImage?.invoke(currentImage.id).orEmpty()
        exifDetails = ViewerUtilities.readExifDetails(context, currentImage)
        detectedWatermark = if (!currentImage.isVideo && !currentImage.isRecycled) {
            com.example.photo.engine.editor.AiWatermarkDetector.detectForMedia(
                context = context,
                imageId = currentImage.id,
                uri = currentImage.uri,
                filePath = currentImage.filePath,
                naturalWidth = currentImage.width,
                naturalHeight = currentImage.height
            )
        } else {
            null
        }
        sensitiveShieldStatus = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val repo = MediaRepository.getInstance(context)
            val persisted = repo.ocrDao.getSensitiveStatus(currentImage.id)
            if (persisted != null && persisted.isSensitiveDoc) {
                persisted
            } else if (!currentImage.ocrText.isNullOrBlank()) {
                val liveScan = com.example.photo.engine.security.SensitiveDocShieldScanner.scanText(currentImage.ocrText.orEmpty())
                if (liveScan.isSensitiveDoc) {
                    repo.ocrDao.saveSensitiveStatus(currentImage.id, liveScan)
                    liveScan
                } else null
            } else {
                null
            }
        }

        val needsAnalysis = onEnsureImageAnalyzed != null && !currentImage.isVideo && (
            currentImage.analysisTimestamp == null ||
                currentImage.aiTitle == null ||
                (!currentImage.isScreenshot && currentImage.contentType in setOf("Mobile Screenshot", "Desktop/Web Capture"))
            )
        if (needsAnalysis) {
            isAnalyzingIntelligence = true
            try {
                onEnsureImageAnalyzed?.invoke(currentImage)
                detectedPeople = onLoadPeopleInImage?.invoke(currentImage.id).orEmpty()
            } finally {
                isAnalyzingIntelligence = false
            }
        }
    }

    LaunchedEffect(isSlideshowActive, pagerState.currentPage, pagerItems.size) {
        if (isSlideshowActive && pagerItems.size > 1) {
            delay(3500L)
            val nextPage = (pagerState.currentPage + 1) % pagerItems.size
            pagerState.animateScrollToPage(nextPage)
        }
    }

    LaunchedEffect(showAboutSheet, currentImage.id) {
        if (showAboutSheet && exifDetails == null) {
            exifDetails = ViewerUtilities.readExifDetails(context, currentImage)
        }
    }

    LaunchedEffect(showGlimpseLensSheet, currentImage.id) {
        if (showGlimpseLensSheet && glimpseLensResult == null) {
            isScanningLens = true
            glimpseLensResult = ViewerUtilities.runGlimpseLens(context, currentImage)
            isScanningLens = false
            if (detectedPeople.isNotEmpty()) showFaceHighlights = true
        }
    }

    // Collapsible metadata panel states: always collapsed by default and reset per image ID
    var isInsightsExpanded by remember(currentImage.id) { mutableStateOf(false) }
    var isOcrExpanded by remember(currentImage.id) { mutableStateOf(false) }
    var isFileInfoExpanded by remember(currentImage.id) { mutableStateOf(false) }
    var isAdvancedExpanded by remember(currentImage.id) { mutableStateOf(false) }

    // Dialog States
    var showMenu by remember { mutableStateOf(false) }
    var showBottomMoreMenu by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showPermanentDeleteConfirm by remember { mutableStateOf(false) }
    var showCategoryDialog by remember { mutableStateOf(false) }
    var showCollectionDialog by remember { mutableStateOf(false) }
    var initialCollectionMoveMode by remember { mutableStateOf(false) }
    var showTagsDialog by remember { mutableStateOf(false) }
    var showFeedbackDialog by remember { mutableStateOf(false) }
    var showPdfPptDialog by remember { mutableStateOf(false) }
    var isExportingDoc by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var isRescanningFaces by remember(currentImage.id) { mutableStateOf(false) }
    var isManualFaceTagMode by remember(currentImage.id) { mutableStateOf(false) }
    var manualFaceBounds by remember(currentImage.id) {
        mutableStateOf<com.example.photo.engine.ai.NormalizedFaceBounds?>(null)
    }
    var pendingRenameBaseName by remember { mutableStateOf<String?>(null) }
    var showAllFilesRenamePrompt by remember { mutableStateOf(false) }
    var pendingRenameAfterPrompt by remember { mutableStateOf<String?>(null) }
    val appPrefs = remember(context) { com.example.photo.data.AppPreferences(context) }
    var isSuperDocProcessing by remember { mutableStateOf(false) }
    var namingPersonTarget by remember { mutableStateOf<DetectedPersonInImage?>(null) }

    // Batch 1 Pro Suite states (Subject Cutout, Burst Stack Best-Shot, Document Scanner)
    var showSubjectCutoutOverlay by remember { mutableStateOf(false) }
    var isCutoutExtracting by remember { mutableStateOf(false) }
    var cutoutResult by remember { mutableStateOf<SubjectCutoutResult?>(null) }
    var showDocumentScannerModal by remember { mutableStateOf(false) }
    var activeBurstSheetStack by remember { mutableStateOf<BurstStack?>(null) }
    var shareBundleGroup by remember { mutableStateOf<Pair<String, List<ScreenshotItem>>?>(null) }
    var showUnblurRestoreModal by remember { mutableStateOf(false) }
    var showExifEditorSheet by remember { mutableStateOf(false) }
    var isLoupeActive by remember(currentImage.id) { mutableStateOf(false) }

    val activateSafeViewLock: () -> Unit = {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        showMenu = false
        showBottomMoreMenu = false
        isLoupeActive = false
        isSlideshowActive = false
        isViewerLocked = true
        lockPillRevealToken += 1
    }
    var loupeBitmap by remember(currentImage.id) { mutableStateOf<Bitmap?>(null) }
    var cachedDragPreviewBitmap by remember(currentImage.id) { mutableStateOf<Bitmap?>(null) }
    var exifRefreshToken by remember(currentImage.id) { mutableStateOf(0) }

    LaunchedEffect(currentImage.id, currentImage.isHidden, currentImage.isRecycled) {
        if (!currentImage.isHidden && !currentImage.isRecycled) {
            cachedDragPreviewBitmap = ThumbnailCache.loadThumbnail(
                context = context,
                uri = currentImage.uri,
                targetSize = 300,
                vaultFilePath = currentImage.vaultFilePath
            )
        } else {
            cachedDragPreviewBitmap = null
        }
    }

    LaunchedEffect(exifRefreshToken, currentImage.id) {
        if (exifRefreshToken > 0) {
            exifDetails = ViewerUtilities.readExifDetails(context, currentImage)
        }
    }

    LaunchedEffect(isLoupeActive, currentImage.id) {
        if (isLoupeActive && loupeBitmap == null) {
            loupeBitmap = DocumentScannerProcessor.loadSourceBitmap(context, currentImage, maxDim = 1600)
        }
    }

    val isDocumentCandidate = remember(currentImage.id, currentImage.categoryId, currentImage.contentType, currentImage.ocrText) {
        !currentImage.isRecycled && DocumentScannerProcessor.isDocumentCandidate(currentImage)
    }
    val isUnblurCandidate = remember(currentImage.id, currentImage.width, currentImage.height, currentImage.ocrQuality) {
        !currentImage.isRecycled && PhotoUnblurUpscaler.isLowResolutionOrLikelyBlurry(currentImage)
    }
    val activeBurstStack = remember(currentImage.id, pagerItems) {
        if (currentImage.isRecycled) null else BurstStackManager.findBurstStackForMedia(currentImage.id, pagerItems)
    }

    val renamePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val pending = pendingRenameBaseName
        pendingRenameBaseName = null
        if (result.resultCode == Activity.RESULT_OK && pending != null && onRenameMedia != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    onRenameMedia(currentImage.id, pending, true)
                }
                when (res) {
                    is MediaRepository.MediaRenameResult.Success -> {
                        Toast.makeText(context, "Renamed to ${res.newFilename}", Toast.LENGTH_SHORT).show()
                        snackbarHostState.showSnackbar("Renamed to ${res.newFilename}", duration = SnackbarDuration.Short)
                    }
                    is MediaRepository.MediaRenameResult.Failed -> {
                        Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                    }
                    else -> Unit
                }
            }
        }
    }

    val performRenameAsync: (String) -> Unit = { requestedBase ->
        val renFn = onRenameMedia
        if (renFn == null) {
            Toast.makeText(context, "Rename unavailable", Toast.LENGTH_SHORT).show()
        } else {
            scope.launch {
                when (val res = withContext(Dispatchers.IO) { renFn(currentImage.id, requestedBase, false) }) {
                    is MediaRepository.MediaRenameResult.Success -> {
                        Toast.makeText(context, "Renamed to ${res.newFilename}", Toast.LENGTH_SHORT).show()
                        snackbarHostState.showSnackbar("Renamed to ${res.newFilename}", duration = SnackbarDuration.Short)
                    }
                    is MediaRepository.MediaRenameResult.RequiresWritePermission -> {
                        pendingRenameBaseName = requestedBase
                        renamePermissionLauncher.launch(IntentSenderRequest.Builder(res.intentSender).build())
                    }
                    is MediaRepository.MediaRenameResult.Failed -> {
                        Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    val allFilesAccessRenameLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        val pending = pendingRenameAfterPrompt
        pendingRenameAfterPrompt = null
        if (pending != null) {
            performRenameAsync(pending)
        }
    }

    val isTransformed = scale > 1.01f || RotationGestureMath.isRotated(rotationDegrees)
    val hasOpenOverlay = isTransformed || isFullScreen || isSlideshowActive || showMenu || showBottomMoreMenu ||
        showDeleteConfirm || showPermanentDeleteConfirm || showCategoryDialog || showCollectionDialog ||
        showTagsDialog || showFeedbackDialog || showAboutSheet || showGlimpseLensSheet ||
        showPdfPptDialog || pendingPdfPptExportConfig != null || showSuperDocumentSheet ||
        pendingSuperDocPdfBitmap != null || showRenameDialog || namingPersonTarget != null ||
        showSubjectCutoutOverlay || showDocumentScannerModal || activeBurstSheetStack != null ||
        showUnblurRestoreModal || showExifEditorSheet || isLoupeActive

    BackHandler(enabled = isViewerLocked || hasOpenOverlay) {
        if (isViewerLocked) {
            lockPillRevealToken += 1
            showLockedBackPrompt = true
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            return@BackHandler
        }
        when {
            isLoupeActive -> isLoupeActive = false
            showUnblurRestoreModal -> showUnblurRestoreModal = false
            showExifEditorSheet -> showExifEditorSheet = false
            showSubjectCutoutOverlay -> {
                showSubjectCutoutOverlay = false
                cutoutResult = null
                isCutoutExtracting = false
            }
            showDocumentScannerModal -> showDocumentScannerModal = false
            pendingSuperDocPdfBitmap != null -> {
                pendingSuperDocPdfBitmap?.takeIf { !it.isRecycled }?.recycle()
                pendingSuperDocPdfBitmap = null
            }
            showSuperDocumentSheet -> showSuperDocumentSheet = false
            pendingPdfPptExportConfig != null -> pendingPdfPptExportConfig = null
            activeBurstSheetStack != null -> activeBurstSheetStack = null
            namingPersonTarget != null -> namingPersonTarget = null
            showPdfPptDialog -> if (!isExportingDoc) showPdfPptDialog = false
            showRenameDialog -> showRenameDialog = false
            showGlimpseLensSheet -> showGlimpseLensSheet = false
            showAboutSheet -> showAboutSheet = false
            showPermanentDeleteConfirm -> showPermanentDeleteConfirm = false
            showDeleteConfirm -> showDeleteConfirm = false
            showCategoryDialog -> showCategoryDialog = false
            showCollectionDialog -> showCollectionDialog = false
            showTagsDialog -> showTagsDialog = false
            showFeedbackDialog -> showFeedbackDialog = false
            showMenu -> showMenu = false
            showBottomMoreMenu -> showBottomMoreMenu = false
            isSlideshowActive -> {
                isSlideshowActive = false
                isFullScreen = false
            }
            isTransformed -> {
                scale = 1f
                offset = Offset.Zero
                rawRotationDegrees = 0f
                rotationDegrees = 0f
                lastSnappedCardinal = null
                isRotatingGesture = false
            }
            isFullScreen -> isFullScreen = false
        }
    }

    val formattedDate = remember(currentImage.dateAdded) {
        val sdf = SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.getDefault())
        sdf.format(Date(currentImage.dateAdded))
    }

    val activeModelForDismiss = remember(currentImage.id, currentImage.vaultFilePath, currentImage.uri) {
        currentImage.vaultFilePath?.let { File(it) } ?: currentImage.uri
    }

    SwipeToDismissMediaContainer(
        backdropColor = colors.background,
        isGestureAllowed = {
            lockConstraints.allowDismissGesture &&
                scale <= 1.02f &&
                !RotationGestureMath.isRotated(rotationDegrees) &&
                scrollState.value == 0 &&
                !isSlideshowActive &&
                !showMenu &&
                !showBottomMoreMenu &&
                !showDeleteConfirm &&
                !showPermanentDeleteConfirm &&
                !showCategoryDialog &&
                !showCollectionDialog &&
                !showTagsDialog &&
                !showFeedbackDialog &&
                !showAboutSheet &&
                !showGlimpseLensSheet &&
                !showPdfPptDialog &&
                !showRenameDialog &&
                !showSubjectCutoutOverlay &&
                !showDocumentScannerModal &&
                !showUnblurRestoreModal &&
                !showExifEditorSheet &&
                !isLoupeActive &&
                activeBurstSheetStack == null &&
                namingPersonTarget == null
        },
        getActiveMediaKey = { ThumbnailBoundsRegistry.localMediaKey(currentImage.id) },
        getActiveMediaModel = { activeModelForDismiss },
        getActiveMediaDescription = { currentImage.filename },
        getActiveIntrinsicSize = { activeIntrinsicImageSize },
        onDismissComplete = onBackClick,
        modifier = modifier
    ) { dismissController, dismissGestureModifier, viewportTrackerModifier ->
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { rootViewerCoordinates = it }
            .then(dismissGestureModifier)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top App Bar with subtle scrim gradient for crisp contrast
            if (!isFullScreen && lockConstraints.showStandardChrome) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer { alpha = dismissController.chromeAlpha }
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    colors.background,
                                    colors.background.copy(alpha = 0.94f),
                                    colors.background.copy(alpha = 0.86f)
                                )
                            )
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AppTooltipIconButton(onClick = onBackClick, tooltipText = "Back") {
                            Icon(
                                imageVector = AppIcons.ArrowBack,
                                contentDescription = "Back",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        val counterPrefix = if (pagerItems.size > 1) {
                            "${java.text.NumberFormat.getIntegerInstance().format(pagerState.currentPage + 1)}/${java.text.NumberFormat.getIntegerInstance().format(pagerItems.size)} · "
                        } else ""
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 8.dp)
                        ) {
                            Text(
                                text = currentImage.filename,
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(enabled = !isViewerLocked && !currentImage.isRecycled) {
                                        showRenameDialog = true
                                    }
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .heightIn(min = 28.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .combinedClickable(
                                        enabled = !isViewerLocked && !currentImage.isRecycled,
                                        onClick = {
                                            if (onJumpToDateInTimeline != null) {
                                                onJumpToDateInTimeline(currentImage)
                                            }
                                        },
                                        onLongClick = {
                                            showExifEditorSheet = true
                                        }
                                    )
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "$counterPrefix$formattedDate${if (onJumpToDateInTimeline != null) " ›" else ""}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AppTooltipIconButton(
                                onClick = { isLoupeActive = !isLoupeActive },
                                tooltipText = if (isLoupeActive) "Exit 2.5x Magnifier" else "2.5x Magnifier Loupe"
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ZoomIn,
                                    contentDescription = "2.5x Magnifier Loupe",
                                    tint = if (isLoupeActive) Color(0xFF38BDF8) else colors.textPrimary,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            AppTooltipIconButton(
                                onClick = { isFullScreen = true },
                                tooltipText = "Full Screen Preview"
                            ) {
                                Icon(
                                    imageVector = AppIcons.BigImage,
                                    contentDescription = "Full Screen Preview",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            val launchClipPin: () -> Unit = {
                                if (!isViewerLocked && !currentImage.isRecycled) {
                                    if (com.example.photo.engine.service.FloatingClipPinService.canDrawOverlay(context)) {
                                        com.example.photo.engine.service.FloatingClipPinService.pinImage(
                                            context = context,
                                            imageUri = ViewerUtilities.resolveShareableUri(context, currentImage),
                                            title = currentImage.filename
                                        )
                                        Toast.makeText(context, "Pinned floating Clip-Pin bubble", Toast.LENGTH_SHORT).show()
                                    } else {
                                        Toast.makeText(
                                            context,
                                            "Allow 'Display over other apps' to pin floating bubbles",
                                            Toast.LENGTH_LONG
                                        ).show()
                                        runCatching {
                                            context.startActivity(
                                                com.example.photo.engine.service.FloatingClipPinService.createOverlayPermissionIntent(context)
                                            )
                                        }
                                    }
                                }
                            }
                            if (!currentImage.isRecycled) {
                                AppTooltipIconButton(
                                    onClick = launchClipPin,
                                    tooltipText = "Pin Floating Bubble"
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PushPin,
                                        contentDescription = "Pin Floating Bubble",
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                            AppTooltipIconButton(
                                onClick = { showAboutSheet = true },
                                tooltipText = "Info & Details"
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Info,
                                    contentDescription = "Info & Details",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Immersive First Viewport + Below-the-Fold Scrollable Metadata Panels
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val viewportHeight = maxHeight

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState, enabled = lockConstraints.allowDetailsScroll && !dismissController.isInteractingOrDismissing && !isLoupeActive)
                ) {
                    // Full-Screen Hero Viewport (Image Canvas + Docked Bottom Action Bar)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(viewportHeight)
                    ) {
                        // Image Area with Horizontal Pager, Pinch-to-Zoom, Double-Tap Zoom & Pan
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .then(viewportTrackerModifier),
                            contentAlignment = Alignment.Center
                        ) {
                            LaunchedEffect(pagerState.currentPage, pagerItems.size) {
                                if (pagerItems.isEmpty()) return@LaunchedEffect
                                val loader = AppImageLoader.get(context)
                                val cur = pagerState.currentPage
                                for (delta in listOf(1, 2, 3, -1, -2)) {
                                    val neighbor = pagerItems.getOrNull(cur + delta) ?: continue
                                    val dataModel: Any = neighbor.vaultFilePath?.let { File(it) } ?: neighbor.uri
                                    val prewarmReq = ImageRequest.Builder(context)
                                        .data(dataModel)
                                        .memoryCacheKey("viewer_${neighbor.id}_${neighbor.dateModified}_${neighbor.sizeBytes}")
                                        .size(
                                            AppImageLoader.VIEWER_PREWARM_WIDTH,
                                            AppImageLoader.VIEWER_PREWARM_HEIGHT
                                        )
                                        .allowHardware(true)
                                        .crossfade(false)
                                        .build()
                                    loader.enqueue(prewarmReq)
                                }
                            }
                            HorizontalPager(
                                state = pagerState,
                                beyondViewportPageCount = 2,
                                userScrollEnabled = lockConstraints.allowGallerySwipe && !isTransformed && !dismissController.isInteractingOrDismissing && !isLoupeActive,
                                key = { page -> pagerItems.getOrNull(page)?.id ?: (-1L - page.toLong()) },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        alpha = if (dismissController.isInteractingOrDismissing) 0f else 1f
                                    }
                            ) { page ->
                                val pageItem = pagerItems.getOrNull(page) ?: return@HorizontalPager
                                val pageModel = remember(pageItem.id, pageItem.vaultFilePath, pageItem.uri) {
                                    pageItem.vaultFilePath?.let { File(it) } ?: pageItem.uri
                                }
                                val pageRequest = remember(pageModel, pageItem.dateModified, pageItem.sizeBytes) {
                                    ImageRequest.Builder(context)
                                        .data(pageModel)
                                        .memoryCacheKey("viewer_${pageItem.id}_${pageItem.dateModified}_${pageItem.sizeBytes}")
                                        .size(
                                            AppImageLoader.VIEWER_PREWARM_WIDTH,
                                            AppImageLoader.VIEWER_PREWARM_HEIGHT
                                        )
                                        .allowHardware(true)
                                        .crossfade(false)
                                        .build()
                                }
                                val isSettledPage = page == pagerState.settledPage && !pagerState.isScrollInProgress
                                val isCurrentPage = page == pagerState.currentPage
                                val pageScale = if (isSettledPage) scale else 1f
                                val pageOffset = if (isSettledPage) offset else Offset.Zero
                                val pageRotation = if (isSettledPage) rotationDegrees else 0f

                                val viewerCanvasView = LocalView.current
                                val hasConfiguredAiKey = remember(context, pageItem.id, isSettledPage) {
                                    promptKeyStore.hasApiKey()
                                }
                                val isTripleTapActiveForPage =
                                    com.example.photo.engine.ai.TripleTapPromptDispatcher.isTripleTapAllowed(
                                        hasSeenPromptStudioIntro = hasSeenPromptStudioIntro,
                                        isTripleTapSettingEnabled = isTripleTapPromptEnabled,
                                        hasConfiguredApiKey = hasConfiguredAiKey,
                                        isSafeViewLocked = isViewerLocked,
                                        isVideo = pageItem.isVideo,
                                        isRecycled = pageItem.isRecycled
                                    )
                                var pageCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
                                BoxWithConstraints(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .onGloballyPositioned { pageCoordinates = it }
                                        .viewerMultiTapGesture(
                                            key1 = pageItem.id,
                                            key2 = isSettledPage,
                                            isTripleTapEnabled = isTripleTapActiveForPage,
                                            onSingleTap = {
                                                if (!isSettledPage) return@viewerMultiTapGesture
                                                if (isViewerLocked) {
                                                    lockPillRevealToken += 1
                                                } else if (isSlideshowActive) {
                                                    isSlideshowActive = false
                                                } else {
                                                    isFullScreen = !isFullScreen
                                                }
                                            },
                                            onDoubleTap = { tapOffset ->
                                                if (!isSettledPage || isViewerLocked) return@viewerMultiTapGesture
                                                if (scale > 1.01f || RotationGestureMath.isRotated(rotationDegrees)) {
                                                    scale = 1f
                                                    offset = Offset.Zero
                                                    rawRotationDegrees = 0f
                                                    rotationDegrees = 0f
                                                    lastSnappedCardinal = null
                                                } else if (!pageItem.isFavorite && !pageItem.isRecycled) {
                                                    val root = rootViewerCoordinates
                                                    val pageCoords = pageCoordinates
                                                    heartBurstOriginInRoot = if (root != null && pageCoords != null && root.isAttached && pageCoords.isAttached) {
                                                        root.localPositionOf(pageCoords, tapOffset)
                                                    } else {
                                                        null
                                                    }
                                                    onToggleFavorite(pageItem.id)
                                                } else {
                                                    scale = TripleTapGestureDefaults.DOUBLE_TAP_ZOOM_SCALE
                                                }
                                            },
                                            onTripleTap = {
                                                if (!isSettledPage) return@viewerMultiTapGesture
                                                com.example.photo.engine.ai.TripleTapPromptDispatcher.evaluateAndDispatch(
                                                    hasSeenPromptStudioIntro = hasSeenPromptStudioIntro,
                                                    isTripleTapSettingEnabled = isTripleTapPromptEnabled,
                                                    keyStore = promptKeyStore,
                                                    isSafeViewLocked = isViewerLocked,
                                                    isVideo = pageItem.isVideo,
                                                    isRecycled = pageItem.isRecycled
                                                ) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    tripleTapPulseToken += 1
                                                    scope.launch {
                                                        kotlinx.coroutines.delay(140L)
                                                        onExtractAiPrompt?.invoke(pageItem.id, true)
                                                    }
                                                }
                                            },
                                            onMomentaryZoomStart = {
                                                if (isSettledPage && !isViewerLocked && !showSubjectCutoutOverlay) {
                                                    isMomentaryZoomActive = true
                                                    scale = 2.2f
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                            },
                                            onMomentaryZoomDrag = { dragDeltaY ->
                                                if (isMomentaryZoomActive) {
                                                    scale = (scale - dragDeltaY * 0.008f).coerceIn(1f, 4.5f)
                                                }
                                            },
                                            onMomentaryZoomEnd = {
                                                if (isMomentaryZoomActive) {
                                                    isMomentaryZoomActive = false
                                                    scale = 1f
                                                    offset = Offset.Zero
                                                }
                                            }
                                        )
                                        .pointerInput(pageItem.id, isSettledPage, isViewerLocked, isTransformed, isSlideshowActive, isMomentaryZoomActive) {
                                            if (!isSettledPage || isViewerLocked || isTransformed || isSlideshowActive || isMomentaryZoomActive) {
                                                return@pointerInput
                                            }
                                            if (pageItem.isHidden || pageItem.isRecycled) return@pointerInput
                                            val densityObj = androidx.compose.ui.unit.Density(density, fontScale)
                                            val maxStationaryMovePx = kotlin.math.min(
                                                viewConfiguration.touchSlop,
                                                with(densityObj) { 8.dp.toPx() }
                                            )
                                            val stationaryHoldMs = 420L

                                            awaitEachGesture {
                                                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                                val downPos = down.position
                                                var cancelledBeforeLongPress = false

                                                val deadlineMs = System.currentTimeMillis() + stationaryHoldMs
                                                while (true) {
                                                    if (isMomentaryZoomActive) {
                                                        cancelledBeforeLongPress = true
                                                        break
                                                    }
                                                    val remaining = (deadlineMs - System.currentTimeMillis()).coerceAtLeast(1L)
                                                    val event = withTimeoutOrNull(remaining) {
                                                        awaitPointerEvent(PointerEventPass.Initial)
                                                    } ?: break

                                                    val activeCount = event.changes.count { it.pressed }
                                                    val ch = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                                                    if (ch == null || !ch.pressed || activeCount >= 2) {
                                                        cancelledBeforeLongPress = true
                                                        break
                                                    }
                                                    val moveDist = kotlin.math.hypot(
                                                        (ch.position.x - downPos.x).toDouble(),
                                                        (ch.position.y - downPos.y).toDouble()
                                                    ).toFloat()
                                                    if (moveDist > maxStationaryMovePx) {
                                                        cancelledBeforeLongPress = true
                                                        break
                                                    }
                                                }
                                                if (cancelledBeforeLongPress || isMomentaryZoomActive) return@awaitEachGesture

                                                // Stationary single-finger hold (`420ms`, `< 8.dp`) -> Subject Lift / Sticker Cutout (`103444.jpg`)
                                                if (pageItem.isVideo) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    MediaDragAndDropHelper.launchSystemDrag(
                                                        view = viewerCanvasView,
                                                        context = context,
                                                        items = listOf(pageItem),
                                                        previewBitmap = cachedDragPreviewBitmap,
                                                        isViewerLocked = isViewerLocked
                                                    )
                                                    return@awaitEachGesture
                                                }

                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                showSubjectCutoutOverlay = true
                                                isCutoutExtracting = true
                                                cutoutResult = null
                                                val nx = (downPos.x / size.width.coerceAtLeast(1)).coerceIn(0.1f, 0.9f)
                                                val ny = (downPos.y / size.height.coerceAtLeast(1)).coerceIn(0.1f, 0.9f)
                                                scope.launch {
                                                    val extracted = SubjectCutoutEngine.extractSubjectCutout(
                                                        context = context,
                                                        imageUri = pageItem.uri,
                                                        filePath = pageItem.filePath,
                                                        imageId = pageItem.id,
                                                        tapNormX = nx,
                                                        tapNormY = ny
                                                    )
                                                    isCutoutExtracting = false
                                                    if (extracted != null) {
                                                        cutoutResult = extracted
                                                    } else {
                                                        showSubjectCutoutOverlay = false
                                                        Toast.makeText(
                                                            context,
                                                            "No distinct foreground subject found",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
                                                }
                                            }
                                        }
                                        .pointerInput(pageItem.id, isSettledPage) {
                                            if (!isSettledPage) return@pointerInput
                                            awaitEachGesture {
                                                awaitFirstDown(requireUnconsumed = false)
                                                do {
                                                    val event = awaitPointerEvent()
                                                    val pointerCount = event.changes.count { it.pressed }
                                                    val transformedNow = scale > 1.01f || RotationGestureMath.isRotated(rotationDegrees)
                                                    if (pointerCount >= 2 || transformedNow) {
                                                        val zoomChange = event.calculateZoom()
                                                        val panChange = event.calculatePan()
                                                        val rotChange = if (pointerCount >= 2) event.calculateRotation() else 0f
                                                        if (pointerCount >= 2 && kotlin.math.abs(rotChange) > 0.05f) {
                                                            isRotatingGesture = true
                                                        }
                                                        if (zoomChange != 1f || panChange != Offset.Zero || rotChange != 0f) {
                                                            val newScale = (scale * zoomChange).coerceIn(1f, 5f)
                                                            scale = newScale

                                                            if (pointerCount >= 2 && rotChange != 0f) {
                                                                rawRotationDegrees = RotationGestureMath.normalizeDegrees360(
                                                                    rawRotationDegrees + rotChange
                                                                )
                                                                val snap = RotationGestureMath.snapCardinalAngle(
                                                                    rawDegrees = rawRotationDegrees,
                                                                    thresholdDeg = RotationGestureMath.CARDINAL_SNAP_THRESHOLD_DEG
                                                                )
                                                                if (snap.didSnap) {
                                                                    if (lastSnappedCardinal != snap.snappedCardinalDeg) {
                                                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                        lastSnappedCardinal = snap.snappedCardinalDeg
                                                                    }
                                                                } else {
                                                                    lastSnappedCardinal = null
                                                                }
                                                                rotationDegrees = snap.angleDeg
                                                            }

                                                            val stillTransformed = newScale > 1.01f ||
                                                                RotationGestureMath.isRotated(rotationDegrees)
                                                            offset = if (stillTransformed) {
                                                                Offset(offset.x + panChange.x, offset.y + panChange.y)
                                                            } else {
                                                                Offset.Zero
                                                            }

                                                            event.changes.forEach { change ->
                                                                if (change.positionChanged()) {
                                                                    change.consume()
                                                                }
                                                            }
                                                        }
                                                    }
                                                } while (event.changes.any { it.pressed })
                                                isRotatingGesture = false
                                                lastSnappedCardinal?.let { snapped ->
                                                    rawRotationDegrees = snapped
                                                }
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    var intrinsicImageSize by remember(pageItem.id) {
                                        mutableStateOf(
                                            if (pageItem.width > 0 && pageItem.height > 0) {
                                                Size(pageItem.width.toFloat(), pageItem.height.toFloat())
                                            } else {
                                                Size.Zero
                                            }
                                        )
                                    }

                                    val boxW = constraints.maxWidth.toFloat()
                                    val boxH = constraints.maxHeight.toFloat()

                                    val kenBurnsScale = remember(pageItem.id, isSlideshowActive) { Animatable(1f) }
                                    val kenBurnsPanX = remember(pageItem.id, isSlideshowActive) { Animatable(0f) }
                                    LaunchedEffect(isSlideshowActive, isCurrentPage, pageItem.id) {
                                        if (isSlideshowActive && isCurrentPage) {
                                            kenBurnsScale.snapTo(1f)
                                            kenBurnsPanX.snapTo(if (page % 2 == 0) -14f else 14f)
                                            launch { kenBurnsScale.animateTo(1.10f, tween(3400)) }
                                            launch { kenBurnsPanX.animateTo(if (page % 2 == 0) 14f else -14f, tween(3400)) }
                                        } else {
                                            kenBurnsScale.snapTo(1f)
                                            kenBurnsPanX.snapTo(0f)
                                        }
                                    }

                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer(
                                                scaleX = pageScale * kenBurnsScale.value,
                                                scaleY = pageScale * kenBurnsScale.value,
                                                translationX = pageOffset.x + kenBurnsPanX.value,
                                                translationY = pageOffset.y,
                                                rotationZ = pageRotation
                                            )
                                    ) {
                                        AsyncImage(
                                            model = pageRequest,
                                            imageLoader = AppImageLoader.get(context),
                                            contentDescription = pageItem.filename,
                                            contentScale = ContentScale.Fit,
                                            onSuccess = { state ->
                                                val s = state.painter.intrinsicSize
                                                if (s.width > 0f && s.height > 0f) {
                                                    intrinsicImageSize = s
                                                    if (isCurrentPage) {
                                                        activeIntrinsicImageSize = s
                                                    }
                                                }
                                            },
                                            modifier = Modifier.fillMaxSize()
                                        )

                                        if (isCurrentPage && showFaceHighlights && !isManualFaceTagMode && detectedPeople.isNotEmpty() &&
                                            intrinsicImageSize.width > 0f && intrinsicImageSize.height > 0f
                                        ) {
                                            val density = LocalDensity.current
                                            val imgAspect = intrinsicImageSize.width / intrinsicImageSize.height
                                            val boxAspect = if (boxH > 0f) boxW / boxH else 1f
                                            val drawnW = if (imgAspect > boxAspect) boxW else boxH * imgAspect
                                            val drawnH = if (imgAspect > boxAspect) boxW / imgAspect else boxH
                                            val originX = (boxW - drawnW) * 0.5f
                                            val originY = (boxH - drawnH) * 0.5f

                                            detectedPeople.forEach { person ->
                                                val norm = NormalizedFaceBounds.parseJson(person.faceBounds)
                                                if (norm != null) {
                                                    val leftPx = originX + norm.left * drawnW
                                                    val topPx = originY + norm.top * drawnH
                                                    val rawFaceWPx = (norm.right - norm.left) * drawnW
                                                    val rawFaceHPx = (norm.bottom - norm.top) * drawnH
                                                    val faceWPx = rawFaceWPx.coerceAtLeast(28f)
                                                    val faceHPx = rawFaceHPx.coerceAtLeast(28f)
                                                    val adjustedLeftPx = leftPx - (faceWPx - rawFaceWPx) * 0.5f
                                                    val adjustedTopPx = topPx - (faceHPx - rawFaceHPx) * 0.5f
                                                    val faceWDp = with(density) { faceWPx.toDp() }
                                                    val faceHDp = with(density) { faceHPx.toDp() }

                                                    Box(
                                                        modifier = Modifier
                                                            .offset {
                                                                IntOffset(
                                                                    adjustedLeftPx.roundToInt(),
                                                                    adjustedTopPx.roundToInt()
                                                                )
                                                            }
                                                            .size(width = faceWDp, height = faceHDp)
                                                            .clip(RoundedCornerShape(10.dp))
                                                            .border(
                                                                width = 1.5.dp,
                                                                color = Color.White.copy(alpha = 0.92f),
                                                                shape = RoundedCornerShape(10.dp)
                                                            )
                                                            .clickable { onPersonClick?.invoke(person.personId) }
                                                    )
                                                    Box(
                                                        modifier = Modifier
                                                            .offset {
                                                                IntOffset(
                                                                    (adjustedLeftPx + faceWPx * 0.5f - with(density) { 44.dp.toPx() }).roundToInt(),
                                                                    (adjustedTopPx + faceHPx + with(density) { 4.dp.toPx() }).roundToInt()
                                                                )
                                                            }
                                                            .width(88.dp),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .clip(RoundedCornerShape(50))
                                                                .background(Color(0xCC0D0E12))
                                                                .border(
                                                                    1.dp,
                                                                    Color(0x55FFFFFF),
                                                                    RoundedCornerShape(50)
                                                                )
                                                                .clickable { onPersonClick?.invoke(person.personId) }
                                                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                                        ) {
                                                            Text(
                                                                text = person.name?.takeIf { it.isNotBlank() } ?: "Add name",
                                                                color = Color.White,
                                                                fontSize = 11.sp,
                                                                fontWeight = FontWeight.Medium,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (!isFullScreen && detectedPeople.isNotEmpty()) {
                                Column(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .graphicsLayer { alpha = dismissController.chromeAlpha }
                                        .padding(start = 12.dp, bottom = 12.dp, end = 64.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (showFaceHighlights) {
                                        LazyRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            items(detectedPeople, key = { it.personId }) { person ->
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(50))
                                                        .background(Color(0xD9141416))
                                                        .border(1.dp, Color(0x44FFFFFF), RoundedCornerShape(50))
                                                        .clickable { onPersonClick?.invoke(person.personId) }
                                                        .padding(start = 4.dp, end = 10.dp, top = 4.dp, bottom = 4.dp)
                                                ) {
                                                    PersonCircularAvatar(
                                                        avatarPath = person.avatarPath,
                                                        fallbackItem = currentImage,
                                                        sizeDp = 24
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = person.name?.takeIf { it.isNotBlank() } ?: "Add name",
                                                        color = Color.White,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Medium
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(
                                                if (showFaceHighlights) Color(0xE6FFFFFF) else Color(0x99141416)
                                            )
                                            .border(
                                                1.dp,
                                                if (showFaceHighlights) Color.White else Color(0x33FFFFFF),
                                                RoundedCornerShape(50)
                                            )
                                            .clickable { showFaceHighlights = !showFaceHighlights }
                                            .padding(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Person,
                                            contentDescription = "People in this photo",
                                            tint = if (showFaceHighlights) Color.Black else Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "People (${detectedPeople.size})",
                                            color = if (showFaceHighlights) Color.Black else Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }

                            if (isRotatingGesture || RotationGestureMath.isRotated(rotationDegrees)) {
                                val deg = RotationGestureMath.nearestWholeDegrees(rotationDegrees)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .statusBarsPadding()
                                        .padding(top = 14.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xE0111116))
                                        .border(
                                            width = 1.dp,
                                            brush = Brush.verticalGradient(
                                                colors = listOf(Color.White.copy(alpha = 0.42f), Color.White.copy(alpha = 0.14f))
                                            ),
                                            shape = CircleShape
                                        )
                                        .clickable {
                                            scale = 1f
                                            offset = Offset.Zero
                                            rawRotationDegrees = 0f
                                            rotationDegrees = 0f
                                            lastSnappedCardinal = null
                                            isRotatingGesture = false
                                        }
                                        .padding(horizontal = 14.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = "${deg}° • Reset",
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            if (isTransformed) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(12.dp)
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(Color(0x99141416))
                                        .border(1.dp, Color(0x33FFFFFF), CircleShape)
                                        .clickable {
                                            scale = 1f
                                            offset = Offset.Zero
                                            rawRotationDegrees = 0f
                                            rotationDegrees = 0f
                                            lastSnappedCardinal = null
                                            isRotatingGesture = false
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Check,
                                        contentDescription = "Reset Transform",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else if (!isFullScreen && lockConstraints.showStandardChrome) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .graphicsLayer { alpha = dismissController.chromeAlpha }
                                        .padding(12.dp)
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(Color(0x99141416))
                                        .border(1.dp, Color(0x33FFFFFF), CircleShape)
                                        .clickable { isFullScreen = true },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = AppIcons.BigImage,
                                        contentDescription = "Expand Full Screen Preview",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            if (isFullScreen && lockConstraints.showStandardChrome) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .graphicsLayer { alpha = dismissController.chromeAlpha }
                                        .statusBarsPadding()
                                        .padding(AppSpacing.md),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xD90A0A0A))
                                            .border(1.dp, colors.border, CircleShape)
                                            .clickable {
                                                isSlideshowActive = false
                                                isFullScreen = false
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.ArrowBack,
                                            contentDescription = "Exit Full Screen",
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }

                                    if (isSlideshowActive) {
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(Color(0xD90A0A0A))
                                                .border(1.dp, Color(0x44FFFFFF), CircleShape)
                                                .clickable { isSlideshowActive = false }
                                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                        ) {
                                            Text(
                                                text = "Slideshow · Tap to pause",
                                                color = Color.White,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }

                                    if (isSuperDocProcessing) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(Color(0xD90A0A0A))
                                                .border(1.dp, Color(0x44FFFFFF), CircleShape)
                                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                        ) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(14.dp),
                                                color = Color.White,
                                                strokeWidth = 2.dp
                                            )
                                            Text(
                                                text = "Enhancing Super Document...",
                                                color = Color.White,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                            }

                            if (isLoupeActive) {
                                QuickLoupeOverlay(
                                    enabled = true,
                                    sourceBitmap = loupeBitmap,
                                    onDeactivate = { isLoupeActive = false }
                                )
                            }

                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 10.dp)
                                    .graphicsLayer { alpha = dismissController.chromeAlpha },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val activeShield = sensitiveShieldStatus
                                if (!isFullScreen && lockConstraints.showStandardChrome && !isTransformed && !currentImage.isRecycled && !currentImage.isHidden &&
                                    activeShield?.isSensitiveDoc == true && !sensitiveBannerDismissed
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp)
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(Color(0xEB151218))
                                            .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.55f), RoundedCornerShape(18.dp))
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.ShieldPlus,
                                            contentDescription = "Sensitive Credential Alert",
                                            tint = Color(0xFFFBBF24),
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Sensitive ID / Credential Detected",
                                                color = Color.White,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            if (activeShield.reasonsSummary.isNotBlank()) {
                                                Text(
                                                    text = activeShield.reasonsSummary,
                                                    color = Color(0xFFFDE68A),
                                                    fontSize = 10.5.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Row(
                                                modifier = Modifier.padding(top = 6.dp),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                if (onToggleHide != null) {
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(CircleShape)
                                                            .background(Color(0xFFF59E0B).copy(alpha = 0.22f))
                                                            .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.5f), CircleShape)
                                                            .clickable {
                                                                sensitiveBannerDismissed = true
                                                                onToggleHide.invoke(currentImage.id, true)
                                                                Toast.makeText(context, "Moved sensitive photo to Hidden Vault", Toast.LENGTH_SHORT).show()
                                                                onBackClick()
                                                            }
                                                            .padding(horizontal = 9.dp, vertical = 4.dp)
                                                    ) {
                                                        Text("Move to Hidden Vault", color = Color(0xFFFEF3C7), fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                                                    }
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .clip(CircleShape)
                                                        .background(Color.White.copy(alpha = 0.12f))
                                                        .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                                                        .clickable(enabled = !isRedactingSensitiveCopy) {
                                                            isRedactingSensitiveCopy = true
                                                            scope.launch {
                                                                val savedUri = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                                    val bmp = com.example.photo.engine.editor.ImageEditorPipeline.decodeBoundedBitmap(
                                                                        context, currentImage.uri, currentImage.filePath, 2400, currentImage.id
                                                                    ) ?: return@withContext null
                                                                    val redacted = com.example.photo.engine.security.SensitiveDocShieldScanner.pixelateSensitiveRegions(
                                                                        source = bmp,
                                                                        regions = activeShield.boundingRegions,
                                                                        ocrSpaceWidth = bmp.width,
                                                                        ocrSpaceHeight = bmp.height
                                                                    )
                                                                    bmp.recycle()
                                                                    val uri = com.example.photo.engine.security.SensitiveDocShieldScanner.saveRedactedCopyToPictures(
                                                                        context, redacted, currentImage.filename
                                                                    )
                                                                    redacted.recycle()
                                                                    uri
                                                                }
                                                                isRedactingSensitiveCopy = false
                                                                if (savedUri != null) {
                                                                    sensitiveBannerDismissed = true
                                                                    Toast.makeText(context, "Saved blurred copy to Pictures/Glimpse_Protected", Toast.LENGTH_LONG).show()
                                                                } else {
                                                                    Toast.makeText(context, "Could not auto-blur sensitive digits", Toast.LENGTH_SHORT).show()
                                                                }
                                                            }
                                                        }
                                                        .padding(horizontal = 9.dp, vertical = 4.dp)
                                                ) {
                                                    Text(
                                                        text = if (isRedactingSensitiveCopy) "Blurring..." else "Auto-Blur Digits",
                                                        color = Color.White,
                                                        fontSize = 10.5.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            }
                                        }
                                        IconButton(
                                            onClick = { sensitiveBannerDismissed = true },
                                            modifier = Modifier.size(26.dp)
                                        ) {
                                            Icon(
                                                imageVector = AppIcons.Close,
                                                contentDescription = "Dismiss warning",
                                                tint = Color.White.copy(alpha = 0.7f),
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                }
                                val canShowQuickOverlayPills = !isFullScreen &&
                                    lockConstraints.showStandardChrome &&
                                    !isTransformed &&
                                    !currentImage.isRecycled &&
                                    !isLoupeActive &&
                                    !isViewerLocked

                                if (canShowQuickOverlayPills && currentImage.autoExpireEnabled && currentImage.expiresAtTimestampMs != null) {
                                    EphemeralCountdownPill(
                                        item = currentImage,
                                        expiryActionId = smartIntentExpiryAction,
                                        onKeepPermanently = {
                                            onSetAutoExpire?.invoke(currentImage.id, false)
                                            Toast.makeText(context, "Saved permanently", Toast.LENGTH_SHORT).show()
                                        }
                                    )
                                }

                                val hasWatermarkPill = detectedWatermark != null &&
                                    (detectedWatermark?.confidence ?: 0f) >= com.example.photo.engine.editor.AiWatermarkDetector.MIN_CONFIDENCE_THRESHOLD
                                if (canShowQuickOverlayPills &&
                                    (hasWatermarkPill || isDocumentCandidate || isUnblurCandidate || activeBurstStack != null)
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val wmSpec = detectedWatermark
                                        if (hasWatermarkPill && wmSpec != null) {
                                            Row(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(Color(0xDE101218))
                                                    .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.65f), CircleShape)
                                                    .clickable { showWatermarkRemoverSheet = true }
                                                    .padding(horizontal = 13.dp, vertical = 7.dp),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "✦ Remove ${wmSpec.providerLabel} Watermark",
                                                    style = MaterialTheme.typography.labelMedium.copy(
                                                        color = Color.White,
                                                        fontWeight = FontWeight.SemiBold,
                                                        fontSize = 12.sp
                                                    )
                                                )
                                            }
                                        }
                                        if (isUnblurCandidate) {
                                            Row(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(Color(0xDE101218))
                                                    .border(1.dp, Color(0xFFA78BFA).copy(alpha = 0.55f), CircleShape)
                                                    .clickable { showUnblurRestoreModal = true }
                                                    .padding(horizontal = 13.dp, vertical = 7.dp),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Deblur,
                                                    contentDescription = null,
                                                    tint = Color(0xFFC4B5FD),
                                                    modifier = Modifier.size(15.dp)
                                                )
                                                Text(
                                                    text = "Restore 2x HD",
                                                    style = MaterialTheme.typography.labelMedium.copy(
                                                        color = Color.White,
                                                        fontWeight = FontWeight.SemiBold,
                                                        fontSize = 12.sp
                                                    )
                                                )
                                            }
                                        }
                                        if (isDocumentCandidate) {
                                            Row(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(Color(0xDE101218))
                                                    .border(1.dp, Color(0xFF34D399).copy(alpha = 0.55f), CircleShape)
                                                    .clickable { showDocumentScannerModal = true }
                                                    .padding(horizontal = 13.dp, vertical = 7.dp),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.DocumentScanner,
                                                    contentDescription = null,
                                                    tint = Color(0xFF6EE7B7),
                                                    modifier = Modifier.size(15.dp)
                                                )
                                                Text(
                                                    text = "Clean Document",
                                                    style = MaterialTheme.typography.labelMedium.copy(
                                                        color = Color.White,
                                                        fontWeight = FontWeight.SemiBold,
                                                        fontSize = 12.sp
                                                    )
                                                )
                                            }
                                        }
                                        if (activeBurstStack != null) {
                                            Row(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(Color(0xDE101218))
                                                    .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.55f), CircleShape)
                                                    .clickable { activeBurstSheetStack = activeBurstStack }
                                                    .padding(horizontal = 13.dp, vertical = 7.dp),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.AutoAwesome,
                                                    contentDescription = null,
                                                    tint = Color(0xFF7DD3FC),
                                                    modifier = Modifier.size(15.dp)
                                                )
                                                Text(
                                                    text = "${activeBurstStack.count} shots • Best Shot",
                                                    style = MaterialTheme.typography.labelMedium.copy(
                                                        color = Color.White,
                                                        fontWeight = FontWeight.SemiBold,
                                                        fontSize = 12.sp
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }

                                if (!currentImage.isRecycled && !isLoupeActive) {
                                    var detectedCalendarEvent by remember(currentImage.id, currentImage.ocrText) {
                                        mutableStateOf<com.example.photo.engine.ai.DetectedCalendarEvent?>(null)
                                    }
                                    var calendarChipDismissed by remember(currentImage.id) { mutableStateOf(false) }
                                    LaunchedEffect(currentImage.id, currentImage.ocrText) {
                                        detectedCalendarEvent = if (!currentImage.ocrText.isNullOrBlank()) {
                                            withContext(Dispatchers.Default) {
                                                com.example.photo.engine.ai.EventDateExtractor.extract(
                                                    ocrText = currentImage.ocrText,
                                                    imageTitle = currentImage.aiTitle ?: currentImage.filename.substringBeforeLast('.')
                                                )
                                            }
                                        } else null
                                    }
                                    val calEvent = detectedCalendarEvent
                                    AnimatedVisibility(
                                        visible = calEvent != null &&
                                            !calendarChipDismissed &&
                                            !isFullScreen &&
                                            lockConstraints.showStandardChrome &&
                                            !isTransformed &&
                                            !isViewerLocked,
                                        enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.slideInVertically { it / 2 },
                                        exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.slideOutVertically { it / 2 }
                                    ) {
                                        if (calEvent != null) {
                                            val isDarkSurface = LocalAppColors.current.isDark
                                            Row(
                                                modifier = Modifier
                                                    .padding(bottom = 6.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (isDarkSurface) Color(0xCC18181D) else Color(0xE6FFFFFF)
                                                    )
                                                    .border(
                                                        1.dp,
                                                        if (isDarkSurface) Color(0x5538BDF8) else Color(0x660284C7),
                                                        CircleShape
                                                    )
                                                    .clickable {
                                                        com.example.photo.engine.ai.EventDateExtractor.openCalendarWithEvent(
                                                            context,
                                                            calEvent
                                                        )
                                                    }
                                                    .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.CalendarMonth,
                                                    contentDescription = null,
                                                    tint = if (isDarkSurface) Color(0xFF38BDF8) else Color(0xFF0284C7),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = "Add to Calendar • ${calEvent.shortBadgeLabel}",
                                                    color = if (isDarkSurface) Color.White else Color(0xFF0F172A),
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Icon(
                                                    imageVector = AppIcons.Close,
                                                    contentDescription = "Dismiss",
                                                    tint = if (isDarkSurface) Color.White.copy(alpha = 0.65f) else Color(0xFF64748B),
                                                    modifier = Modifier
                                                        .size(16.dp)
                                                        .clip(CircleShape)
                                                        .clickable { calendarChipDismissed = true }
                                                )
                                            }
                                        }
                                    }

                                    // Smart OCR Link pill (single link opens directly; 2+ links open anchored popup card)
                                    val detectedUrls = remember(currentImage.id, currentImage.ocrText) {
                                        com.example.photo.engine.ai.LinkExtractor.extractUrls(currentImage.ocrText)
                                    }
                                    val openedLinks = remember(currentImage.id) { mutableStateListOf<String>() }
                                    var showLinksPopup by remember(currentImage.id) { mutableStateOf(false) }
                                    val showLinkPill = detectedUrls.isNotEmpty() &&
                                        !isFullScreen &&
                                        lockConstraints.showStandardChrome &&
                                        !isTransformed &&
                                        !isViewerLocked
                                    if (showLinkPill) {
                                        val isDarkSurface = LocalAppColors.current.isDark
                                        val singleVisited = detectedUrls.size == 1 && detectedUrls.first() in openedLinks
                                        val blueAccent = if (isDarkSurface) Color(0xFF38BDF8) else Color(0xFF2563EB)
                                        val greenVisited = Color(0xFF22C55E)
                                        val pillTint = if (singleVisited) greenVisited else blueAccent

                                        Box(modifier = Modifier.padding(bottom = 6.dp)) {
                                            Row(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (isDarkSurface) Color(0xCC18181D) else Color(0xE6FFFFFF)
                                                    )
                                                    .border(
                                                        1.dp,
                                                        pillTint.copy(alpha = 0.45f),
                                                        CircleShape
                                                    )
                                                    .clickable {
                                                        if (detectedUrls.size == 1) {
                                                            val url = detectedUrls.first()
                                                            if (url !in openedLinks) openedLinks.add(url)
                                                            com.example.photo.engine.ai.LinkExtractor.openUrlInBrowser(context, url)
                                                        } else {
                                                            showLinksPopup = true
                                                        }
                                                    }
                                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Link,
                                                    contentDescription = null,
                                                    tint = pillTint,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                                Text(
                                                    text = if (detectedUrls.size == 1) "Link" else "Links (${detectedUrls.size})",
                                                    color = if (isDarkSurface) Color.White else Color(0xFF0F172A),
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1
                                                )
                                            }
                                            DropdownMenu(
                                                expanded = showLinksPopup && detectedUrls.size > 1,
                                                onDismissRequest = { showLinksPopup = false },
                                                containerColor = if (isDarkSurface) Color(0xFF18181D) else Color.White
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .width(260.dp)
                                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    detectedUrls.forEach { url ->
                                                        val isVisited = url in openedLinks
                                                        val itemColor = if (isVisited) greenVisited else blueAccent
                                                        Surface(
                                                            shape = RoundedCornerShape(12.dp),
                                                            color = itemColor.copy(alpha = 0.12f),
                                                            border = BorderStroke(1.dp, itemColor.copy(alpha = 0.35f)),
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .clip(RoundedCornerShape(12.dp))
                                                                .clickable {
                                                                    if (url !in openedLinks) openedLinks.add(url)
                                                                    com.example.photo.engine.ai.LinkExtractor.openUrlInBrowser(context, url)
                                                                }
                                                        ) {
                                                            Row(
                                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                            ) {
                                                                Text(
                                                                    text = url,
                                                                    color = itemColor,
                                                                    fontSize = 12.sp,
                                                                    fontWeight = FontWeight.Medium,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis,
                                                                    modifier = Modifier.weight(1f)
                                                                )
                                                                Icon(
                                                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                                                    contentDescription = "Open link",
                                                                    tint = itemColor,
                                                                    modifier = Modifier.size(16.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    val isCutoutEligible = !currentImage.isScreenshot &&
                                        (currentImage.isSelfie ||
                                            currentImage.contentType in setOf("Portrait", "Selfie", "People") ||
                                            detectedPeople.isNotEmpty())
                                    SmartEntityPillsBar(
                                        item = currentImage,
                                        isVisible = !isFullScreen &&
                                            lockConstraints.showStandardChrome &&
                                            !isTransformed &&
                                            !isViewerLocked,
                                        isDocumentCandidate = isDocumentCandidate,
                                        isCutoutEligible = isCutoutEligible,
                                        onCleanAndCopyText = {
                                            showDocumentScannerModal = true
                                            scope.launch {
                                                snackbarHostState.showSnackbar(
                                                    message = if (!currentImage.ocrText.isNullOrBlank()) {
                                                        "Copied document text & opening scanner"
                                                    } else {
                                                        "Opening Document Cleaner"
                                                    },
                                                    duration = SnackbarDuration.Short
                                                )
                                            }
                                        },
                                        onCutoutSticker = {
                                            if (!isViewerLocked && !showSubjectCutoutOverlay) {
                                                showSubjectCutoutOverlay = true
                                                isCutoutExtracting = true
                                                cutoutResult = null
                                                scope.launch {
                                                    val extracted = SubjectCutoutEngine.extractSubjectCutout(
                                                        context = context,
                                                        imageUri = currentImage.uri,
                                                        filePath = currentImage.filePath,
                                                        imageId = currentImage.id,
                                                        tapNormX = 0.5f,
                                                        tapNormY = 0.45f
                                                    )
                                                    isCutoutExtracting = false
                                                    if (extracted != null) {
                                                        cutoutResult = extracted
                                                    } else {
                                                        showSubjectCutoutOverlay = false
                                                        Toast.makeText(
                                                            context,
                                                            "No distinct foreground subject found",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
                                                }
                                            }
                                        },
                                        onEntityCopied = { entity ->
                                            scope.launch {
                                                snackbarHostState.showSnackbar(
                                                    message = "Copied ${entity.type.toastLabel}: ${entity.displayValue}",
                                                    duration = SnackbarDuration.Short
                                                )
                                            }
                                        }
                                    )
                                }

                                if (onLoadLowConfidenceFace != null && onOpenFaceFeedback != null && !currentImage.isRecycled && lockConstraints.showStandardChrome) {
                                    LowConfidenceDwellOverlay(
                                        currentImage = currentImage,
                                        isFullScreen = isFullScreen,
                                        isTransformed = isTransformed,
                                        isOverlayOpen = showMenu || showBottomMoreMenu || showDeleteConfirm ||
                                            showPermanentDeleteConfirm || showCategoryDialog || showCollectionDialog ||
                                            showTagsDialog || showFeedbackDialog || showAboutSheet || showGlimpseLensSheet ||
                                            showPdfPptDialog || showRenameDialog || namingPersonTarget != null ||
                                            showSubjectCutoutOverlay || showDocumentScannerModal || showWatermarkRemoverSheet ||
                                            activeBurstSheetStack != null,
                                        onLoadLowConfidenceFace = onLoadLowConfidenceFace,
                                        onDismissNudge = { imgId -> onDismissLowConfidenceNudge?.invoke(imgId) },
                                        onFixClick = { imgId -> onOpenFaceFeedback(imgId) }
                                    )
                                }
                            }
                        }

                        if (!isFullScreen && lockConstraints.showStandardChrome) {
                            if (currentImage.isRecycled) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer { alpha = dismissController.chromeAlpha }
                                        .background(colors.background)
                                        .navigationBarsPadding()
                                        .padding(horizontal = 20.dp, vertical = 14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Button(
                                        onClick = {
                                            onRestoreFromRecycleBin?.invoke(currentImage.id)
                                            onBackClick()
                                        },
                                        shape = CircleShape,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = colors.primaryButtonFill,
                                            contentColor = colors.primaryButtonContent
                                        ),
                                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(AppIcons.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Restore", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    }

                                    OutlinedButton(
                                        onClick = { showPermanentDeleteConfirm = true },
                                        shape = CircleShape,
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFF87171)),
                                        border = BorderStroke(1.dp, Color(0x4DF87171)),
                                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(AppIcons.Trash, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Delete Forever", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            } else {
                                // Clean 4-Action Single-Photo Viewer Bottom Bar (`Share`, `Edit`, `Delete`, `More ⋮` — 100546.jpg & 100547.jpg)
                                PhotoViewerBottomBar(
                                    canEdit = onEditClick != null,
                                    onShare = {
                                        val burst = activeBurstStack
                                        if (burst != null &&
                                            com.example.photo.ui.components.SmartShareBundleFormatter.shouldShowBundleChooser(burst.items)
                                        ) {
                                            shareBundleGroup = "Burst Stack" to burst.items
                                        } else {
                                            ShareHelper.shareImages(context, listOf(currentImage))
                                        }
                                    },
                                    onEdit = { onEditClick?.invoke(currentImage.id) },
                                    onDelete = { showDeleteConfirm = true },
                                    onOpenMoreMenu = { showBottomMoreMenu = true },
                                    moreMenuContent = {
                                        PhotoViewerMoreMenu(
                                            expanded = showBottomMoreMenu,
                                            item = currentImage,
                                            hasSimilarAction = onFindSimilar != null,
                                            hasArchiveAction = onToggleArchive != null,
                                            hasPermanentDeleteAction = onPermanentlyDelete != null,
                                            onDismiss = { showBottomMoreMenu = false },
                                            onSetWallpaper = {
                                                if (!ViewerUtilities.openSetAsWallpaper(context, currentImage)) {
                                                    Toast.makeText(context, "Unable to open wallpaper chooser", Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            onSetContactPicture = {
                                                if (!ViewerUtilities.openSetAsContactPicture(context, currentImage)) {
                                                    Toast.makeText(context, "Unable to set contact picture", Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            onGlimpseLens = {
                                                if (!isViewerLocked) {
                                                    showGlimpseLensSheet = true
                                                }
                                            },
                                            onGoogleLens = {
                                                if (!isViewerLocked) {
                                                    val shareUri = ViewerUtilities.resolveShareableUri(context, currentImage)
                                                    val result = com.example.photo.engine.viewer.launchGoogleLens(context, shareUri)
                                                    if (result == com.example.photo.engine.viewer.GoogleLensLaunchResult.UNAVAILABLE) {
                                                        scope.launch {
                                                            snackbarHostState.showSnackbar("Google Lens app not installed")
                                                        }
                                                    }
                                                }
                                            },
                                            onGeneratePdfOrPpt = { showPdfPptDialog = true },
                                            onSuperDocuments = {
                                                if (!isViewerLocked) {
                                                    showSuperDocumentSheet = true
                                                }
                                            },
                                            onCopyToAlbum = {
                                                initialCollectionMoveMode = false
                                                showCollectionDialog = true
                                            },
                                            onMoveToAlbum = {
                                                initialCollectionMoveMode = true
                                                showCollectionDialog = true
                                            },
                                            onToggleHide = {
                                                val targetId = currentImage.id
                                                if (currentImage.isHidden) {
                                                    optimisticRemovedIds = optimisticRemovedIds + targetId
                                                    onToggleHide?.invoke(targetId, false)
                                                    val remaining = pagerItems.filterNot { it.id == targetId }
                                                    if (remaining.isNotEmpty() && onNavigateToItem != null) {
                                                        onNavigateToItem(remaining.first().id)
                                                    } else if (remaining.isEmpty()) {
                                                        onBackClick()
                                                    }
                                                    scope.launch {
                                                        val result = snackbarHostState.showSnackbar(
                                                            message = "Photo restored from Hidden Vault",
                                                            actionLabel = "Undo",
                                                            duration = SnackbarDuration.Short
                                                        )
                                                        if (result == SnackbarResult.ActionPerformed) {
                                                            optimisticRemovedIds = optimisticRemovedIds - targetId
                                                            onToggleHide?.invoke(targetId, true)
                                                            onNavigateToItem?.invoke(targetId)
                                                        }
                                                    }
                                                } else {
                                                    val currentIndex = pagerItems.indexOfFirst { it.id == targetId }
                                                    val nextItem = if (currentIndex >= 0) {
                                                        pagerItems.getOrNull(currentIndex + 1)
                                                            ?: pagerItems.getOrNull(currentIndex - 1)
                                                    } else null

                                                    optimisticRemovedIds = optimisticRemovedIds + targetId
                                                    onToggleHide?.invoke(targetId, true)
                                                    if (nextItem != null && onNavigateToItem != null) {
                                                        onNavigateToItem(nextItem.id)
                                                        scope.launch {
                                                            val result = snackbarHostState.showSnackbar(
                                                                message = "Photo moved to Hidden Vault",
                                                                actionLabel = "Undo",
                                                                duration = SnackbarDuration.Short
                                                            )
                                                            if (result == SnackbarResult.ActionPerformed) {
                                                                optimisticRemovedIds = optimisticRemovedIds - targetId
                                                                onToggleHide?.invoke(targetId, false)
                                                                onNavigateToItem(targetId)
                                                            }
                                                        }
                                                    } else {
                                                        onBackClick()
                                                    }
                                                }
                                            },
                                            onRename = { showRenameDialog = true },
                                            onSlideshow = {
                                                isFullScreen = true
                                                isSlideshowActive = true
                                            },
                                            onFindSimilar = { onFindSimilar?.invoke(currentImage.id) },
                                            onFindMatchingVibes = { showMatchingVibesSheet = true },
                                            onExtractAiPrompt = {
                                                if (!isViewerLocked && !currentImage.isVideo) {
                                                    onExtractAiPrompt?.invoke(currentImage.id, true)
                                                }
                                            },
                                            onWatermarkStamp = { showWatermarkDialog = true },
                                            onCleanWatermark = {
                                                if (!isViewerLocked && !currentImage.isVideo) {
                                                    showWatermarkRemoverSheet = true
                                                }
                                            },
                                            onAssignCategory = { showCategoryDialog = true },
                                            onManageTags = { showTagsDialog = true },
                                            onImproveAnalysis = { showFeedbackDialog = true },
                                            onToggleArchive = {
                                                val targetId = currentImage.id
                                                val newArchived = !currentImage.isArchived
                                                val currentIndex = pagerItems.indexOfFirst { it.id == targetId }
                                                val nextItem = if (currentIndex >= 0) {
                                                    pagerItems.getOrNull(currentIndex + 1)
                                                        ?: pagerItems.getOrNull(currentIndex - 1)
                                                } else null

                                                optimisticRemovedIds = optimisticRemovedIds + targetId
                                                onToggleArchive?.invoke(targetId, newArchived)
                                                if (nextItem != null && onNavigateToItem != null) {
                                                    onNavigateToItem(nextItem.id)
                                                    scope.launch {
                                                        val action = snackbarHostState.showSnackbar(
                                                            message = if (newArchived) "Moved to Archive" else "Restored from Archive",
                                                            actionLabel = "Undo",
                                                            duration = SnackbarDuration.Short
                                                        )
                                                        if (action == SnackbarResult.ActionPerformed) {
                                                            optimisticRemovedIds = optimisticRemovedIds - targetId
                                                            onToggleArchive?.invoke(targetId, !newArchived)
                                                            onNavigateToItem(targetId)
                                                        }
                                                    }
                                                } else {
                                                    onBackClick()
                                                }
                                            },
                                            onAboutInfo = { showAboutSheet = true },
                                            onCopyImageToClipboard = {
                                                val ok = ViewerUtilities.copyImageUriToClipboard(context, currentImage)
                                                Toast.makeText(
                                                    context,
                                                    if (ok) "Image copied to clipboard" else "Could not copy image",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            },
                                            onCast = {
                                                if (!ViewerUtilities.openCastSettings(context)) {
                                                    Toast.makeText(context, "Cast settings unavailable on this device", Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            onPrint = {
                                                scope.launch {
                                                    if (!ViewerUtilities.printImage(context, currentImage)) {
                                                        Toast.makeText(context, "Unable to open print preview", Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                            },
                                            onDeleteForever = { showPermanentDeleteConfirm = true },
                                            onRestoreRecycled = {
                                                onRestoreFromRecycleBin?.invoke(currentImage.id)
                                                onBackClick()
                                            },
                                            onToggleAutoExpire = onSetAutoExpire?.let { callback ->
                                                { enabled ->
                                                    callback(currentImage.id, enabled)
                                                    Toast.makeText(
                                                        context,
                                                        if (enabled) "Auto-Expire enabled" else "Saved permanently",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            },
                                            onPinFloating = {
                                                if (!isViewerLocked && !currentImage.isRecycled) {
                                                    if (com.example.photo.engine.service.FloatingClipPinService.canDrawOverlay(context)) {
                                                        com.example.photo.engine.service.FloatingClipPinService.pinImage(
                                                            context = context,
                                                            imageUri = ViewerUtilities.resolveShareableUri(context, currentImage),
                                                            title = currentImage.filename
                                                        )
                                                        Toast.makeText(context, "Pinned floating Clip-Pin bubble", Toast.LENGTH_SHORT).show()
                                                    } else {
                                                        runCatching {
                                                            context.startActivity(
                                                                com.example.photo.engine.service.FloatingClipPinService.createOverlayPermissionIntent(context)
                                                            )
                                                        }
                                                    }
                                                }
                                            },
                                            onCompareAdjacent = if (pagerItems.size >= 2 && onCompareAdjacent != null) {
                                                {
                                                    val adj = pagerItems.getOrNull(pagerState.currentPage + 1)
                                                        ?: pagerItems.getOrNull(pagerState.currentPage - 1)
                                                    if (adj != null && adj.id != currentImage.id) {
                                                        onCompareAdjacent(currentImage.id, adj.id)
                                                    }
                                                }
                                            } else null,
                                            onSafeViewLock = if (SafeViewLockPolicy.shouldShowMoreMenuLockOption(currentImage.isRecycled, isViewerLocked)) {
                                                activateSafeViewLock
                                            } else null,
                                            onRescanFaces = if (!currentImage.isVideo && !currentImage.isRecycled && onRescanFaces != null) {
                                                {
                                                    val target = currentImage
                                                    isRescanningFaces = true
                                                    scope.launch {
                                                        val foundCount = onRescanFaces(target)
                                                        isRescanningFaces = false
                                                        if (foundCount > 0) {
                                                            val res = snackbarHostState.showSnackbar(
                                                                message = "$foundCount face(s) detected",
                                                                actionLabel = if (onOpenFaceFeedback != null) "View / Tag" else null,
                                                                duration = SnackbarDuration.Short
                                                            )
                                                            if (res == SnackbarResult.ActionPerformed) {
                                                                onOpenFaceFeedback?.invoke(target.id)
                                                            }
                                                        } else {
                                                            // Clear existing face box selection safely without touching currentImage/AsyncImage
                                                            showFaceHighlights = false
                                                            namingPersonTarget = null
                                                            manualFaceBounds = null
                                                            isManualFaceTagMode = true
                                                        }
                                                    }
                                                }
                                            } else null,
                                            onOpenInFolder = if (!currentImage.isRecycled && onOpenInFolder != null && currentImage.filePath.isNotBlank()) {
                                                { onOpenInFolder(currentImage) }
                                            } else null,
                                            onToggleEmergencyIce = onToggleEmergencyIce?.let { callback ->
                                                { ice ->
                                                    val targetId = currentImage.id
                                                    optimisticIceOverrides = optimisticIceOverrides + (targetId to ice)
                                                    callback(targetId, ice)
                                                    scope.launch {
                                                        val action = snackbarHostState.showSnackbar(
                                                            message = if (ice) "Tagged as Emergency ICE Card" else "Removed from Emergency ICE",
                                                            actionLabel = "Undo",
                                                            duration = SnackbarDuration.Short
                                                        )
                                                        if (action == SnackbarResult.ActionPerformed) {
                                                            val revert = !ice
                                                            optimisticIceOverrides = optimisticIceOverrides + (targetId to revert)
                                                            callback(targetId, revert)
                                                        }
                                                    }
                                                }
                                            }
                                        )
                                    },
                                    modifier = Modifier.graphicsLayer { alpha = dismissController.chromeAlpha }
                                )
                            }
                        }

                        // Compact progress pill during on-demand Rescan Faces
                        if (isRescanningFaces) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .statusBarsPadding()
                                    .padding(top = 64.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(Color(0xD916161A))
                                        .border(1.dp, Color(0x44FFFFFF), CircleShape)
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CircularProgressIndicator(
                                        color = Color(0xFF38BDF8),
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Scanning for faces...",
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }

                        // Manual Face Tag Mode overlay (fallback when Rescan Faces finds 0 new faces)
                        if (isManualFaceTagMode) {
                            val effectiveImgW = if (activeIntrinsicImageSize.width > 0f) activeIntrinsicImageSize.width else currentImage.width.toFloat().coerceAtLeast(1f)
                            val effectiveImgH = if (activeIntrinsicImageSize.height > 0f) activeIntrinsicImageSize.height else currentImage.height.toFloat().coerceAtLeast(1f)
                            BoxWithConstraints(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Transparent)
                                    .pointerInput(currentImage.id, effectiveImgW, effectiveImgH) {
                                        detectTapGestures { tapOffset ->
                                            val mapped = com.example.photo.engine.ai.FaceRescanHelper.mapViewTapToImageNormalized(
                                                tapX = tapOffset.x,
                                                tapY = tapOffset.y,
                                                viewWidth = size.width.toFloat(),
                                                viewHeight = size.height.toFloat(),
                                                imageWidth = effectiveImgW.toInt().coerceAtLeast(1),
                                                imageHeight = effectiveImgH.toInt().coerceAtLeast(1)
                                            )
                                            if (mapped != null) {
                                                manualFaceBounds = com.example.photo.engine.ai.FaceRescanHelper.buildClampedManualBounds(
                                                    centerX = mapped.first,
                                                    centerY = mapped.second
                                                )
                                            }
                                        }
                                    }
                            ) {
                                val vpW = constraints.maxWidth.toFloat()
                                val vpH = constraints.maxHeight.toFloat()
                                val imgAspect = if (effectiveImgH > 0f) effectiveImgW / effectiveImgH else 1f
                                val vpAspect = if (vpH > 0f) vpW / vpH else 1f
                                val (rw, rh, ox, oy) = if (imgAspect > vpAspect) {
                                    val w = vpW
                                    val h = vpW / imgAspect
                                    listOf(w, h, 0f, (vpH - h) * 0.5f)
                                } else {
                                    val h = vpH
                                    val w = vpH * imgAspect
                                    listOf(w, h, (vpW - w) * 0.5f, 0f)
                                }

                                manualFaceBounds?.let { nb ->
                                    androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                                        val left = ox + nb.left * rw
                                        val top = oy + nb.top * rh
                                        val bw = (nb.right - nb.left) * rw
                                        val bh = (nb.bottom - nb.top) * rh
                                        drawRoundRect(
                                            color = Color(0xFF38BDF8),
                                            topLeft = Offset(left, top),
                                            size = Size(bw, bh),
                                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(24f, 24f),
                                            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.dp.toPx())
                                        )
                                    }
                                }

                                // Top instruction pill with Done & Cancel
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .statusBarsPadding()
                                        .padding(top = 60.dp, start = 16.dp, end = 16.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xE6141418))
                                        .border(1.dp, Color(0x5538BDF8), CircleShape)
                                        .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "Tap on the face to mark it",
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(if (manualFaceBounds != null) Color(0xFF38BDF8) else Color(0x33FFFFFF))
                                            .clickable(enabled = manualFaceBounds != null) {
                                                val chosen = manualFaceBounds ?: return@clickable
                                                val target = currentImage
                                                isManualFaceTagMode = false
                                                manualFaceBounds = null
                                                if (detectedPeople.isNotEmpty()) showFaceHighlights = true
                                                scope.launch {
                                                    val saved = onSaveManualFaceRegion?.invoke(target, chosen) ?: false
                                                    if (saved) {
                                                        Toast.makeText(context, "Face marked — opening People tagger", Toast.LENGTH_SHORT).show()
                                                        onOpenFaceFeedback?.invoke(target.id)
                                                    } else {
                                                        Toast.makeText(context, "Could not save marked face region", Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                            }
                                            .padding(horizontal = 12.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            text = "Done",
                                            color = if (manualFaceBounds != null) Color.Black else Color.White.copy(alpha = 0.55f),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Icon(
                                        imageVector = AppIcons.Close,
                                        contentDescription = "Cancel",
                                        tint = Color.White.copy(alpha = 0.75f),
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                isManualFaceTagMode = false
                                                manualFaceBounds = null
                                                if (detectedPeople.isNotEmpty()) showFaceHighlights = true
                                            }
                                            .padding(2.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Below-the-Fold Collapsible Information Panels (Scroll/Slide Down to Reveal)
                    if (!isFullScreen && lockConstraints.showStandardChrome && !dismissController.isInteractingOrDismissing) {
                        HorizontalDivider(
                            color = colors.borderSubtle,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 28.dp),
                            verticalArrangement = Arrangement.spacedBy(AppSpacing.cardGap)
                        ) {
                            val containingAlbums = remember(
                                currentImage.id,
                                currentImage.collectionIds,
                                currentImage.isFavorite,
                                currentImage.tags,
                                collections
                            ) {
                                resolveViewerContainingAlbums(currentImage, collections)
                            }

                            // 1. Google Photos-style People Section (upright 56.dp circular face avatars -> Profile or Inline Name/Merge)
                            if (detectedPeople.isNotEmpty()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = if (detectedPeople.size > 1) "People (${detectedPeople.size})" else "People",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary
                                    )
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        items(detectedPeople, key = { it.personId }) { person ->
                                            val isUnnamed = person.name.isNullOrBlank()
                                            val displayLabel = person.name?.takeIf { it.isNotBlank() } ?: "Add name"
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                modifier = Modifier
                                                    .width(68.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .clickable {
                                                        if (isUnnamed && (onRenamePerson != null || onMergePeople != null)) {
                                                            namingPersonTarget = person
                                                        } else {
                                                            onPersonClick?.invoke(person.personId)
                                                        }
                                                    }
                                                    .padding(vertical = 2.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(56.dp)
                                                        .clip(CircleShape)
                                                        .border(
                                                            1.dp,
                                                            if (!colors.isDark) Color(0x1F000000) else Color(0x33FFFFFF),
                                                            CircleShape
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    PersonCircularAvatar(
                                                        avatarPath = person.avatarPath,
                                                        fallbackItem = currentImage,
                                                        sizeDp = 56
                                                    )
                                                }
                                                Spacer(modifier = Modifier.height(6.dp))
                                                Text(
                                                    text = displayLabel,
                                                    color = if (isUnnamed) colors.textSecondary else colors.textPrimary,
                                                    fontSize = 11.sp,
                                                    fontWeight = if (isUnnamed) FontWeight.Medium else FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    textAlign = TextAlign.Center
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // 2. Google Photos-style Albums Section (cover cards + count + Add to Album slot)
                            if (!currentImage.isVideo) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "Albums",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary
                                    )
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        items(containingAlbums, key = { it.id }) { col ->
                                            val coverItem = collectionCoverItems[col.id] ?: currentImage
                                            val itemCount = maxOf(col.imageCount, 1)
                                            Column(
                                                modifier = Modifier
                                                    .width(76.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .clickable {
                                                        if (onAlbumClick != null) {
                                                            onAlbumClick(col.id)
                                                        } else {
                                                            showCollectionDialog = true
                                                        }
                                                    }
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(72.dp)
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .background(if (!colors.isDark) Color(0xFFFFFFFF) else Color(0xFF0E0E11))
                                                        .border(
                                                            1.dp,
                                                            if (!colors.isDark) Color(0x14000000) else Color(0x28FFFFFF),
                                                            RoundedCornerShape(14.dp)
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    val thumbModel = remember(coverItem.id, coverItem.uri, coverItem.thumbnailPath) {
                                                        PersistentThumbModel(
                                                            id = coverItem.id,
                                                            uri = coverItem.uri,
                                                            filePath = coverItem.filePath,
                                                            isHidden = coverItem.isHidden,
                                                            vaultFilePath = coverItem.vaultFilePath,
                                                            thumbnailPath = coverItem.thumbnailPath
                                                        )
                                                    }
                                                    val thumbReq = remember(thumbModel, coverItem.dateModified) {
                                                        ImageRequest.Builder(context)
                                                            .data(thumbModel)
                                                            .size(ThumbnailCacheManager.THUMBNAIL_SIZE, ThumbnailCacheManager.THUMBNAIL_SIZE)
                                                            .scale(Scale.FILL)
                                                            .crossfade(false)
                                                            .build()
                                                    }
                                                    AsyncImage(
                                                        model = thumbReq,
                                                        imageLoader = AppImageLoader.get(context),
                                                        contentDescription = col.name,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                }
                                                Spacer(modifier = Modifier.height(6.dp))
                                                Text(
                                                    text = col.name,
                                                    color = colors.textPrimary,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "$itemCount ${if (itemCount == 1) "item" else "items"}",
                                                    color = colors.textSecondary,
                                                    fontSize = 11.sp,
                                                    maxLines = 1
                                                )
                                            }
                                        }

                                        item(key = "viewer_add_album_slot") {
                                            Column(
                                                modifier = Modifier
                                                    .width(76.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .clickable { showCollectionDialog = true }
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(72.dp)
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .background(if (!colors.isDark) Color(0xFFF3F4F6) else Color(0xFF141416))
                                                        .border(
                                                            1.dp,
                                                            if (!colors.isDark) Color(0x1F000000) else Color(0x33FFFFFF),
                                                            RoundedCornerShape(14.dp)
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Add,
                                                        contentDescription = "Add to album",
                                                        tint = colors.textPrimary,
                                                        modifier = Modifier.size(24.dp)
                                                    )
                                                }
                                                Spacer(modifier = Modifier.height(6.dp))
                                                Text(
                                                    text = "Add",
                                                    color = colors.textPrimary,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1
                                                )
                                                Text(
                                                    text = "To album",
                                                    color = colors.textSecondary,
                                                    fontSize = 11.sp,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (detectedPeople.isNotEmpty() || !currentImage.isVideo) {
                                HorizontalDivider(
                                    color = colors.borderSubtle,
                                    modifier = Modifier.padding(vertical = 2.dp)
                                )
                            }

                            // Intelligence & Insights Section (shown for ALL device images, never gated to screenshots only)
                            val hasIntelligenceContent = currentImage.aiTitle != null ||
                                currentImage.aiDescription != null ||
                                currentImage.topic != null
                            ExpandableSection(
                                title = "Intelligence & Insights",
                                icon = AppIcons.IntelligenceClassification,
                                expanded = isInsightsExpanded,
                                onExpandedChange = { isInsightsExpanded = it }
                            ) {
                                if (!hasIntelligenceContent) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            if (isAnalyzingIntelligence) {
                                                androidx.compose.material3.CircularProgressIndicator(
                                                    modifier = Modifier.size(16.dp),
                                                    color = colors.textPrimary,
                                                    strokeWidth = 2.dp
                                                )
                                                Text(
                                                    text = "Analyzing photo locally (OCR & AI Insights)...",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = colors.textSecondary
                                                )
                                            } else {
                                                Text(
                                                    text = "Tap Analyze to generate OCR, Topic, and Content insights.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = colors.textSecondary,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                if (onEnsureImageAnalyzed != null) {
                                                    GlassPill(
                                                        text = "Analyze",
                                                        onClick = {
                                                            scope.launch {
                                                                isAnalyzingIntelligence = true
                                                                try {
                                                                    onEnsureImageAnalyzed.invoke(currentImage)
                                                                } finally {
                                                                    isAnalyzingIntelligence = false
                                                                }
                                                            }
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                        val fallbackType = when {
                                            currentImage.isScreenshot -> "Mobile Screenshot"
                                            currentImage.filePath.contains("whatsapp", ignoreCase = true) -> "WhatsApp Media"
                                            else -> "Camera Photo"
                                        }
                                        MetaRow(label = "Content Type", value = currentImage.contentType ?: fallbackType)
                                        (currentImage.sourcePlatform ?: currentImage.bucketName)?.let { src ->
                                            MetaRow(label = "Source / Platform", value = src)
                                        }
                                    }
                                } else {
                                    // Confidence & Provenance Badges
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val confLevel = currentImage.confidenceLevel ?: "MEDIUM"
                                        Surface(
                                            shape = CircleShape,
                                            color = colors.surfaceElevated,
                                            border = BorderStroke(1.dp, colors.border)
                                        ) {
                                            Text(
                                                text = confLevel.replace("_", " "),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.textPrimary,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }

                                        val prov = currentImage.categoryProvenance ?: "AI_GENERATED"
                                        val displayProv = when (prov) {
                                            "USER_CONFIRMED" -> "User Confirmed"
                                            "USER_CORRECTED" -> "User Corrected"
                                            "USER_ASSIGNED" -> "User Assigned"
                                            "LEARNED_ASSOCIATION" -> "Learned Association"
                                            "AUTOMATIC_DISCOVERY" -> "Auto Discovered"
                                            else -> "AI Generated"
                                        }
                                        Surface(
                                            shape = CircleShape,
                                            color = colors.surfaceElevated,
                                            border = BorderStroke(1.dp, colors.border)
                                        ) {
                                            Text(
                                                text = displayProv,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.textSecondary,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                    }

                                    val currentCatName = categories.find { it.id == currentImage.categoryId }?.name ?: currentImage.categoryId
                                    if (currentCatName != null) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column {
                                                Text(
                                                    text = "Category: $currentCatName",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = colors.textPrimary
                                                )
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                val isUserConfirmed = currentImage.categoryProvenance in setOf("USER_CONFIRMED", "USER_CORRECTED", "USER_ASSIGNED")
                                                if (!isUserConfirmed) {
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = colors.surfaceElevated,
                                                        border = BorderStroke(1.dp, colors.border),
                                                        modifier = Modifier.clickable { onConfirmCategory(currentImage.id) }
                                                    ) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = AppIcons.Check,
                                                                contentDescription = "Confirm",
                                                                modifier = Modifier.size(12.dp),
                                                                tint = colors.textPrimary
                                                            )
                                                            Spacer(modifier = Modifier.width(4.dp))
                                                            Text(
                                                                text = "Confirm",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = colors.textPrimary
                                                            )
                                                        }
                                                    }
                                                }
                                                Surface(
                                                    shape = CircleShape,
                                                    color = colors.surfaceElevated,
                                                    border = BorderStroke(1.dp, colors.border),
                                                    modifier = Modifier.clickable { showCategoryDialog = true }
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = AppIcons.Change,
                                                            contentDescription = "Change",
                                                            modifier = Modifier.size(12.dp),
                                                            tint = colors.textPrimary
                                                        )
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text(
                                                            text = "Change",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = colors.textPrimary
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    if (!currentImage.explanation.isNullOrBlank()) {
                                        MetaRow(label = "Reasoning", value = currentImage.explanation)
                                    }

                                    if (currentImage.uncertaintyReasons.isNotEmpty()) {
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = colors.innerSubCardSurface,
                                            border = BorderStroke(1.dp, colors.border),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 4.dp)
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp)) {
                                                Text(
                                                    text = "Uncertainty Indicators:",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = colors.textPrimary
                                                )
                                                Spacer(modifier = Modifier.height(2.dp))
                                                currentImage.uncertaintyReasons.forEach { reason ->
                                                    Text(
                                                        text = "• $reason",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = colors.textSecondary
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    if (currentImage.aiTitle != null) {
                                        Text(
                                            text = currentImage.aiTitle,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary
                                        )
                                        Spacer(modifier = Modifier.height(2.dp))
                                    }

                                    if (currentImage.aiDescription != null) {
                                        Text(
                                            text = currentImage.aiDescription,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.textSecondary
                                        )
                                        Spacer(modifier = Modifier.height(AppSpacing.xs))
                                    }

                                    if (currentImage.topic != null) {
                                        MetaRow(label = "Topic", value = currentImage.topic)
                                    }
                                    if (currentImage.subtopic != null) {
                                        MetaRow(label = "Subtopic", value = currentImage.subtopic)
                                    }
                                    if (currentImage.contentType != null) {
                                        MetaRow(label = "Content Type", value = currentImage.contentType)
                                    }
                                    if (currentImage.purpose != null) {
                                        MetaRow(label = "Purpose", value = currentImage.purpose)
                                    }
                                    if (currentImage.sourcePlatform != null) {
                                        MetaRow(label = "Source / Platform", value = currentImage.sourcePlatform)
                                    }

                                    if (currentImage.relatedConcepts.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Concepts",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = colors.textSecondary
                                        )
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.padding(top = 4.dp)
                                        ) {
                                            currentImage.relatedConcepts.forEach { concept ->
                                                GlassPill(text = concept, onClick = {})
                                            }
                                        }
                                    }
                                }
                            }

                            // OCR Section
                            ExpandableSection(
                                title = "Extracted Text (OCR)",
                                icon = AppIcons.Ocr,
                                expanded = isOcrExpanded,
                                onExpandedChange = { isOcrExpanded = it }
                            ) {
                                if (currentImage.ocrText != null && currentImage.ocrText.isNotBlank()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = colors.surfaceElevated,
                                            border = BorderStroke(1.dp, colors.border),
                                            modifier = Modifier.clickable {
                                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                val clip = ClipData.newPlainText("Screenshot OCR", currentImage.ocrText)
                                                clipboard.setPrimaryClip(clip)
                                                Toast.makeText(context, "Copied OCR text", Toast.LENGTH_SHORT).show()
                                            }
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = AppIcons.Copy,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(12.dp),
                                                    tint = colors.textPrimary
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = "Copy All",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.textPrimary
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(colors.innerSubCardSurface, RoundedCornerShape(14.dp))
                                            .border(1.dp, colors.border, RoundedCornerShape(14.dp))
                                            .padding(12.dp)
                                    ) {
                                        SelectionContainer {
                                            Text(
                                                text = currentImage.ocrText,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.textPrimary
                                            )
                                        }
                                    }
                                } else {
                                    Text(
                                        text = "No OCR text extracted yet or text analysis pending.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                }
                            }

                            // File & Image Information Section
                            ExpandableSection(
                                title = "File & Image Information",
                                icon = AppIcons.AboutDiagnostics,
                                expanded = isFileInfoExpanded,
                                onExpandedChange = { isFileInfoExpanded = it }
                            ) {
                                val resolvedLocText = exifDetails?.gpsLocation?.takeIf { it.isNotBlank() }
                                    ?: currentImage.locationName?.takeIf { it.isNotBlank() }
                                if (resolvedLocText != null) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 8.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (!colors.isDark) Color(0xFFF3F4F6) else Color(0xFF16181E))
                                            .border(1.dp, if (!colors.isDark) Color(0x18000000) else Color(0x2EFFFFFF), RoundedCornerShape(14.dp))
                                            .clickable {
                                                val titleArg = exifDetails?.placeTitle ?: currentImage.locationName
                                                val latArg = exifDetails?.latitude
                                                val lonArg = exifDetails?.longitude
                                                if (onLocationClick != null) {
                                                    onLocationClick(titleArg, latArg, lonArg)
                                                } else if (latArg != null && lonArg != null) {
                                                    val uri = Uri.parse("geo:$latArg,$lonArg?q=$latArg,$lonArg")
                                                    runCatching {
                                                        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                                    }
                                                }
                                            }
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.LocationPin,
                                            contentDescription = "Location",
                                            tint = if (!colors.isDark) Color(0xFF0A0A0A) else Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = resolvedLocText,
                                            color = colors.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                                MetaRow(label = "Filename", value = currentImage.filename)
                                MetaRow(label = "Resolution", value = currentImage.resolutionString)
                                MetaRow(label = "File Size", value = currentImage.formattedSize)
                                MetaRow(label = "Date Added", value = exifDetails?.dateTakenExif ?: formattedDate)
                                exifDetails?.cameraModel?.let { MetaRow(label = "Camera", value = it) }
                                exifDetails?.focalLength?.let { MetaRow(label = "Focal Length", value = it) }
                                exifDetails?.aperture?.let { MetaRow(label = "Aperture", value = it) }
                                exifDetails?.isoSpeed?.let { MetaRow(label = "ISO", value = it) }
                                MetaRow(label = "File Path", value = currentImage.filePath)
                                val fallbackTypeLabel = currentImage.contentType ?: when {
                                    currentImage.isScreenshot -> "Screenshot"
                                    currentImage.filePath.contains("whatsapp", ignoreCase = true) -> "WhatsApp Media"
                                    else -> "Camera Photo"
                                }
                                MetaRow(label = "Type", value = fallbackTypeLabel)
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (!colors.isDark) Color(0xFFF3F4F6) else Color(0xFF16181E))
                                        .border(1.dp, if (!colors.isDark) Color(0x18000000) else Color(0x2EFFFFFF), RoundedCornerShape(14.dp))
                                        .clickable { showExifEditorSheet = true }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.EditCalendar,
                                        contentDescription = "Edit Date & Location",
                                        tint = Color(0xFF38BDF8),
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Text(
                                        text = "Edit Date & Location (EXIF)",
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            color = colors.textPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.sp
                                        )
                                    )
                                }
                            }

                            // Advanced Analysis Section
                            ExpandableSection(
                                title = "Advanced Analysis",
                                icon = AppIcons.AdvancedAnalysis,
                                expanded = isAdvancedExpanded,
                                onExpandedChange = { isAdvancedExpanded = it }
                            ) {
                                MetaRow(
                                    label = "Classification Confidence",
                                    value = currentImage.confidence?.let { String.format("%.1f%%", it * 100) } ?: "Not computed"
                                )
                                MetaRow(
                                    label = "OCR Quality Score",
                                    value = currentImage.ocrQuality?.let { String.format("%.1f%%", it * 100) } ?: "Not computed"
                                )
                                MetaRow(
                                    label = "Analysis Engine Version",
                                    value = currentImage.analysisVersion ?: "Local Pipeline 1.0"
                                )
                                MetaRow(
                                    label = "Analysis Timestamp",
                                    value = if (currentImage.analysisTimestamp != null) SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.getDefault()).format(Date(currentImage.analysisTimestamp)) else "Pending"
                                )
                            }

                            // 5th Frosted Liquid Glass Card: Identify & Fix (Face & Identity Feedback)
                            if (onOpenFaceFeedback != null && !currentImage.isVideo) {
                                val accentColor = if (colors.isDark) Color(0xFF60A5FA) else Color(0xFF2563EB)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(AppRadii.cardLarge))
                                        .background(colors.cardFillBrush)
                                        .border(1.dp, colors.cardBorderBrush, RoundedCornerShape(AppRadii.cardLarge))
                                        .clickable { onOpenFaceFeedback(currentImage.id) }
                                        .padding(horizontal = AppSpacing.md, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(accentColor.copy(alpha = 0.14f))
                                            .border(1.dp, accentColor.copy(alpha = 0.35f), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.FaceRetouchingNatural,
                                            contentDescription = null,
                                            tint = accentColor,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Identify & Fix",
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                color = colors.textPrimary,
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 14.5.sp
                                            )
                                        )
                                        Text(
                                            text = if (detectedPeople.isNotEmpty()) {
                                                "Review detected faces & correct mismatches"
                                            } else {
                                                "No faces detected — tap to review"
                                            },
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                color = colors.textSecondary,
                                                fontSize = 12.sp
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        imageVector = AppIcons.ChevronRight,
                                        contentDescription = "Open Identify & Fix",
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }

                            com.example.photo.ui.components.MediaAnnotationSection(
                                mediaKey = "photo_${currentImage.id}",
                                mediaId = currentImage.id,
                                isVideo = false
                            )
                        }
                    }
                }
            }
        }

        SafeViewEmergencyInfoPill(
            visible = isViewerLocked && emergencyIceItems.isNotEmpty(),
            iceCount = emergencyIceItems.size,
            onClick = { showEmergencyIceDialog = true },
            modifier = Modifier.align(Alignment.TopStart)
        )

        SafeViewLockedOverlayPill(
            visible = isViewerLocked,
            revealToken = lockPillRevealToken,
            onUnlockClick = requestSafeViewUnlock,
            modifier = Modifier.align(Alignment.TopEnd)
        )

        if (showEmergencyIceDialog && isViewerLocked && emergencyIceItems.isNotEmpty()) {
            EmergencyIceLockedViewerDialog(
                iceItems = emergencyIceItems,
                onDismiss = { showEmergencyIceDialog = false }
            )
        }

        SafeViewLockedPromptBanner(
            visible = isViewerLocked && showLockedBackPrompt,
            modifier = Modifier.align(Alignment.BottomCenter)
        )

        if (showWatermarkRemoverSheet && !currentImage.isVideo) {
            WatermarkRemoverSheet(
                item = currentImage,
                initialMaskSpec = detectedWatermark,
                onDismiss = { showWatermarkRemoverSheet = false },
                onSaveSuccess = { uri, overwroteOriginal ->
                    onWatermarkCleanedSaved?.invoke(uri, overwroteOriginal)
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            message = if (overwroteOriginal) "Watermark removed & original updated"
                            else "Saved clean copy without watermark",
                            duration = SnackbarDuration.Short
                        )
                    }
                }
            )
        }

        CornerSparklePulseOverlay(
            pulseTrigger = tripleTapPulseToken
        )

        AmbientEdgeLightOverlay(
            triggerToken = heartBurstToken,
            enabled = ambientLightEffectEnabled && !isViewerLocked,
            modifier = Modifier.zIndex(48f)
        )

        HeartBurstOverlay(
            burstToken = heartBurstToken,
            burstOriginInRoot = heartBurstOriginInRoot,
            isFavorite = currentImage.isFavorite,
            ambientLightEffectEnabled = ambientLightEffectEnabled,
            onToggleFavoriteFromPill = {
                if (!isViewerLocked) {
                    if (!currentImage.isFavorite) {
                        heartBurstOriginInRoot = favoriteButtonAnchorInRoot
                    }
                    onToggleFavorite(currentImage.id)
                }
            },
            showSettledPill = !isViewerLocked && !dismissController.isInteractingOrDismissing,
            pillBottomPaddingDp = if (!isFullScreen && lockConstraints.showStandardChrome) 88 else 28,
            modifier = Modifier.zIndex(49f)
        )

        val collectorBottomPaddingDp = if (!isFullScreen && lockConstraints.showStandardChrome) 136 else 76
        NeonHeartRippleOverlay(
            burstToken = heartBurstToken,
            burstOriginInRoot = heartBurstOriginInRoot,
            isFavorite = currentImage.isFavorite,
            enabled = neonHeartRippleEnabled && !isViewerLocked,
            onToggleFavoriteFromPill = {
                if (!isViewerLocked) {
                    if (!currentImage.isFavorite) {
                        heartBurstOriginInRoot = favoriteButtonAnchorInRoot
                    }
                    onToggleFavorite(currentImage.id)
                }
            },
            showSettledPill = !ambientLightEffectEnabled && !isViewerLocked && !dismissController.isInteractingOrDismissing,
            pillBottomPaddingDp = if (!isFullScreen && lockConstraints.showStandardChrome) 88 else 28,
            collectorState = heartCollectorState,
            collectorBottomPaddingDp = collectorBottomPaddingDp,
            modifier = Modifier.zIndex(50f)
        )

        if (!isViewerLocked && !dismissController.isInteractingOrDismissing) {
            HeartCollectorDock(
                state = heartCollectorState,
                bottomPaddingDp = collectorBottomPaddingDp,
                modifier = Modifier.zIndex(51f)
            )
        }

        if (isApplyingWatermark) {
            com.example.photo.ui.components.GlimpseProcessingStatusPill(
                label = "Applying Stamp...",
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 92.dp)
                    .zIndex(54f)
            )
        }

        com.example.photo.ui.components.GlimpseGlassToastHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 88.dp)
                .zIndex(55f)
        )
    }
    }

    // Inline Name / Merge Person Dialog for "Add name" avatars in Detail Sheet
    val targetPersonForNaming = namingPersonTarget
    if (targetPersonForNaming != null) {
        val viewerHaptic = LocalHapticFeedback.current
        val viewerCtx = LocalContext.current
        val initialDraft = targetPersonForNaming.name.orEmpty()
        var nameFieldValue by remember(targetPersonForNaming.personId) {
            mutableStateOf(TextFieldValue(initialDraft, selection = TextRange(initialDraft.length)))
        }
        var pendingDuplicateMerge by remember(targetPersonForNaming.personId) { mutableStateOf<PersonCluster?>(null) }
        val focusRequester = remember { FocusRequester() }
        val mergeCandidates = remember(allPeople, targetPersonForNaming.personId, nameFieldValue.text) {
            val q = nameFieldValue.text.trim().lowercase(Locale.ROOT)
            allPeople.filter {
                it.personId != targetPersonForNaming.personId &&
                    it.isNamed &&
                    (q.isBlank() || it.displayName.lowercase(Locale.ROOT).contains(q))
            }.take(8)
        }

        LaunchedEffect(targetPersonForNaming.personId) {
            runCatching { focusRequester.requestFocus() }
        }

        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = {
                pendingDuplicateMerge = null
                namingPersonTarget = null
            },
            containerColor = if (!colors.isDark) Color(0xFFFFFFFF) else colors.surfaceElevated,
            shape = RoundedCornerShape(AppRadii.cardLarge),
            tonalElevation = 0.dp,
            modifier = Modifier.border(
                1.dp,
                if (!colors.isDark) Color(0x1F000000) else colors.border,
                RoundedCornerShape(AppRadii.cardLarge)
            ),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .border(1.dp, colors.border, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        PersonCircularAvatar(
                            avatarPath = targetPersonForNaming.avatarPath,
                            fallbackItem = currentImage,
                            sizeDp = 44
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Who is this?",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Name or merge into an existing profile",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = nameFieldValue,
                        onValueChange = { nameFieldValue = it },
                        placeholder = { Text("Enter name...", color = colors.textMuted) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                            focusedBorderColor = colors.textPrimary,
                            unfocusedBorderColor = colors.border
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                    )

                    if (onMergePeople != null && mergeCandidates.isNotEmpty()) {
                        Text(
                            text = "Or merge with existing person",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(mergeCandidates, key = { it.personId }) { candidate ->
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .width(64.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            val srcId = targetPersonForNaming.personId
                                            val dstId = candidate.personId
                                            namingPersonTarget = null
                                            onMergePeople.invoke(srcId, dstId)
                                            scope.launch {
                                                delay(180L)
                                                detectedPeople = onLoadPeopleInImage?.invoke(currentImage.id).orEmpty()
                                            }
                                        }
                                        .padding(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .border(1.dp, colors.border, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        PersonCircularAvatar(
                                            avatarPath = candidate.effectiveAvatarPath,
                                            fallbackItem = currentImage,
                                            sizeDp = 44
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = candidate.displayName,
                                        color = colors.textPrimary,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = nameFieldValue.text.trim().isNotEmpty() && onRenamePerson != null,
                    onClick = {
                        val trimmed = nameFieldValue.text.trim()
                        val pid = targetPersonForNaming.personId
                        val duplicate = findDuplicateNamedCluster(
                            clusters = allPeople,
                            candidateName = trimmed,
                            excludePersonId = pid
                        )
                        if (duplicate != null && onMergePeople != null) {
                            pendingDuplicateMerge = duplicate
                        } else if (duplicate == null) {
                            namingPersonTarget = null
                            onRenamePerson?.invoke(pid, trimmed)
                            detectedPeople = detectedPeople.map {
                                if (it.personId == pid) it.copy(name = trimmed) else it
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primaryButtonFill,
                        contentColor = colors.primaryButtonContent
                    )
                ) { Text("Save Name") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (onPersonClick != null) {
                        TextButton(onClick = {
                            val pid = targetPersonForNaming.personId
                            pendingDuplicateMerge = null
                            namingPersonTarget = null
                            onPersonClick.invoke(pid)
                        }) {
                            Text("Open Profile", color = colors.textPrimary)
                        }
                    }
                    TextButton(onClick = {
                        pendingDuplicateMerge = null
                        namingPersonTarget = null
                    }) {
                        Text("Cancel", color = colors.textSecondary)
                    }
                }
            }
        )

        pendingDuplicateMerge?.let { existingCluster ->
            val existingLabel = existingCluster.name?.takeIf { it.isNotBlank() } ?: existingCluster.displayName
            val sourceClusterMatch = allPeople.find { it.personId == targetPersonForNaming.personId }
            val sourceCount = sourceClusterMatch?.count ?: 1
            DuplicatePersonNameMergeDialog(
                existingName = existingLabel,
                existingPhotoCount = existingCluster.count,
                sourcePhotoCount = sourceCount,
                existingAvatar = {
                    PersonCircularAvatar(
                        avatarPath = existingCluster.effectiveAvatarPath,
                        fallbackItem = existingCluster.coverItem,
                        sizeDp = 56
                    )
                },
                sourceAvatar = {
                    PersonCircularAvatar(
                        avatarPath = sourceClusterMatch?.effectiveAvatarPath ?: targetPersonForNaming.avatarPath,
                        fallbackItem = currentImage,
                        sizeDp = 56
                    )
                },
                onConfirmMerge = {
                    viewerHaptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    val srcId = targetPersonForNaming.personId
                    val dstId = existingCluster.personId
                    pendingDuplicateMerge = null
                    namingPersonTarget = null
                    onMergePeople?.invoke(srcId, dstId)
                    Toast.makeText(viewerCtx, "Merged into $existingLabel", Toast.LENGTH_SHORT).show()
                    scope.launch {
                        delay(180L)
                        detectedPeople = onLoadPeopleInImage?.invoke(currentImage.id).orEmpty()
                    }
                },
                onCancelRename = {
                    pendingDuplicateMerge = null
                    val current = nameFieldValue.text
                    nameFieldValue = TextFieldValue(current, selection = TextRange(0, current.length))
                    runCatching { focusRequester.requestFocus() }
                }
            )
        }
    }

    // Assign Category Dialog
    if (showCategoryDialog) {
        var selectedCategoryId by remember(currentImage.id, currentImage.categoryId) { mutableStateOf(currentImage.categoryId) }
        var newCategoryName by remember { mutableStateOf("") }
        var isCreatingNew by remember { mutableStateOf(false) }
        var categorySearchQuery by remember { mutableStateOf("") }

        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = {
                showCategoryDialog = false
                isCreatingNew = false
                newCategoryName = ""
            },
            containerColor = if (!colors.isDark) Color(0xFFFFFFFF) else colors.surfaceElevated,
            shape = RoundedCornerShape(AppRadii.cardLarge),
            tonalElevation = 0.dp,
            modifier = Modifier.border(1.dp, if (!colors.isDark) Color(0x1F000000) else colors.border, RoundedCornerShape(AppRadii.cardLarge)),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .background(if (!colors.isDark) Color(0x0F000000) else colors.cardFill, CircleShape)
                            .border(1.dp, if (!colors.isDark) Color(0x1F000000) else colors.border, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = AppIcons.Categories,
                            contentDescription = null,
                            tint = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (isCreatingNew) "New Category" else "Assign Category",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 400.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    if (isCreatingNew) {
                        OutlinedTextField(
                            value = newCategoryName,
                            onValueChange = { newCategoryName = it },
                            label = { Text("Category Name") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                unfocusedBorderColor = if (!colors.isDark) Color(0x1F000000) else colors.border,
                                focusedTextColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                unfocusedTextColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                focusedContainerColor = if (!colors.isDark) Color(0x0A000000) else colors.cardFill,
                                unfocusedContainerColor = if (!colors.isDark) Color(0x0A000000) else colors.cardFill,
                                focusedLabelColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                unfocusedLabelColor = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary,
                                cursorColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(AppSpacing.xs))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = { isCreatingNew = false }) {
                                Text("Back to list", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textSecondary)
                            }
                        }
                    } else {
                        // Current Category Chip
                        Text(
                            text = "Currently Assigned",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        val currentCat = categories.find { it.id == selectedCategoryId }
                        if (currentCat != null) {
                            Surface(
                                shape = CircleShape,
                                color = if (!colors.isDark) Color(0x0A000000) else colors.surfaceElevated,
                                border = BorderStroke(1.dp, if (!colors.isDark) Color(0x1F000000) else colors.border),
                                modifier = Modifier.padding(vertical = 4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                                ) {
                                    Text(
                                        text = currentCat.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    IconButton(
                                        onClick = { selectedCategoryId = null },
                                        modifier = Modifier.size(20.dp)
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.Close,
                                            contentDescription = "Remove category",
                                            modifier = Modifier.size(14.dp),
                                            tint = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary
                                        )
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = "None (Uncategorized)",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary
                            )
                        }

                        Spacer(modifier = Modifier.height(AppSpacing.md))
                        Text(
                            text = "Select Category",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))

                        if (categories.size > 5) {
                            OutlinedTextField(
                                value = categorySearchQuery,
                                onValueChange = { categorySearchQuery = it },
                                placeholder = { Text("Filter categories...", color = if (!colors.isDark) Color(0xFF6B7280) else colors.textMuted) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                    unfocusedBorderColor = if (!colors.isDark) Color(0x1F000000) else colors.border,
                                    focusedTextColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                    unfocusedTextColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                    focusedContainerColor = if (!colors.isDark) Color(0x0A000000) else colors.cardFill,
                                    unfocusedContainerColor = if (!colors.isDark) Color(0x0A000000) else colors.cardFill,
                                    cursorColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                        }

                        val filteredCategories = remember(categories, categorySearchQuery) {
                            if (categorySearchQuery.isBlank()) categories
                            else categories.filter { it.name.contains(categorySearchQuery, ignoreCase = true) }
                        }

                        if (filteredCategories.isNotEmpty()) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                filteredCategories.forEach { cat ->
                                    val isSelected = cat.id == selectedCategoryId
                                    val chipBg = if (isSelected) colors.primaryButtonFill else (if (!colors.isDark) Color(0x0A000000) else Color(0x0DFFFFFF))
                                    val chipBorder = if (isSelected) colors.primaryButtonFill else (if (!colors.isDark) Color(0x1F000000) else Color(0x24FFFFFF))
                                    val chipFg = if (isSelected) colors.primaryButtonContent else (if (!colors.isDark) Color(0xFF0A0A0A) else Color.White)

                                    Surface(
                                        shape = CircleShape,
                                        color = chipBg,
                                        border = BorderStroke(1.dp, chipBorder),
                                        modifier = Modifier.clickable {
                                            selectedCategoryId = if (isSelected) null else cat.id
                                        }
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            if (isSelected) {
                                                Icon(
                                                    imageVector = AppIcons.Check,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(12.dp),
                                                    tint = chipFg
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                            }
                                            Text(
                                                text = "${cat.name} (${cat.imageCount})",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = chipFg
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = "No categories found.",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary
                            )
                        }

                        Spacer(modifier = Modifier.height(AppSpacing.xs))
                        TextButton(
                            onClick = { isCreatingNew = true },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text("+ Create New Category", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary)
                        }
                    }
                }
            },
            confirmButton = {
                if (isCreatingNew) {
                    Button(
                        onClick = {
                            val trimmed = newCategoryName.trim()
                            if (trimmed.isNotBlank()) {
                                onCreateAndAssignCategory(currentImage.id, trimmed)
                                showCategoryDialog = false
                                isCreatingNew = false
                                newCategoryName = ""
                                Toast.makeText(context, "Created and assigned category '$trimmed'", Toast.LENGTH_SHORT).show()
                            }
                        },
                        enabled = newCategoryName.isNotBlank(),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primaryButtonFill,
                            contentColor = colors.primaryButtonContent
                        )
                    ) {
                        Text("Create & Assign")
                    }
                } else {
                    Button(
                        onClick = {
                            onAssignCategory(currentImage.id, selectedCategoryId)
                            showCategoryDialog = false
                            Toast.makeText(context, "Category updated", Toast.LENGTH_SHORT).show()
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primaryButtonFill,
                            contentColor = colors.primaryButtonContent
                        )
                    ) {
                        Text("Apply")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    if (isCreatingNew) {
                        isCreatingNew = false
                    } else {
                        showCategoryDialog = false
                    }
                }) {
                    Text(if (isCreatingNew) "Back" else "Cancel", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textSecondary)
                }
            }
        )
    }

    // Tag Management Dialog
    if (showTagsDialog) {
        var currentTags by remember(currentImage.id, currentImage.tags) { mutableStateOf(currentImage.tags) }
        var newTagInput by remember { mutableStateOf("") }

        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = { showTagsDialog = false },
            containerColor = if (!colors.isDark) Color(0xFFFFFFFF) else colors.surfaceElevated,
            shape = RoundedCornerShape(AppRadii.cardLarge),
            tonalElevation = 0.dp,
            modifier = Modifier.border(1.dp, if (!colors.isDark) Color(0x1F000000) else colors.border, RoundedCornerShape(AppRadii.cardLarge)),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .background(if (!colors.isDark) Color(0x0F000000) else colors.cardFill, CircleShape)
                            .border(1.dp, if (!colors.isDark) Color(0x1F000000) else colors.border, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = AppIcons.Tag,
                            contentDescription = null,
                            tint = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Manage Tags",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 400.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = "Assigned Tags",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(4.dp))

                    if (currentTags.isNotEmpty()) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            currentTags.forEach { tag ->
                                Surface(
                                    shape = CircleShape,
                                    color = if (!colors.isDark) Color(0x0A000000) else colors.surfaceElevated,
                                    border = BorderStroke(1.dp, if (!colors.isDark) Color(0x1F000000) else colors.border)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)
                                    ) {
                                        Text(
                                            text = tag,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(18.dp)
                                                .clip(CircleShape)
                                                .clickable {
                                                    currentTags = currentTags.filterNot { it.equals(tag, ignoreCase = true) }
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = AppIcons.Close,
                                                contentDescription = "Remove tag $tag",
                                                modifier = Modifier.size(11.dp),
                                                tint = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "No tags assigned yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary
                        )
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.md))

                    // Input field to add new tag
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newTagInput,
                            onValueChange = { newTagInput = it },
                            placeholder = { Text("Add a tag...") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                unfocusedBorderColor = if (!colors.isDark) Color(0x1F000000) else colors.border,
                                focusedTextColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                unfocusedTextColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                focusedContainerColor = if (!colors.isDark) Color(0x0A000000) else colors.cardFill,
                                unfocusedContainerColor = if (!colors.isDark) Color(0x0A000000) else colors.cardFill,
                                focusedPlaceholderColor = if (!colors.isDark) Color(0xFF6B7280) else colors.textSecondary,
                                unfocusedPlaceholderColor = if (!colors.isDark) Color(0xFF6B7280) else colors.textSecondary,
                                cursorColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(AppSpacing.xs))
                        Button(
                            onClick = {
                                val trimmed = newTagInput.trim()
                                if (trimmed.isNotBlank() && currentTags.none { it.equals(trimmed, ignoreCase = true) }) {
                                    currentTags = currentTags + trimmed
                                    newTagInput = ""
                                }
                            },
                            enabled = newTagInput.isNotBlank() && currentTags.none { it.equals(newTagInput.trim(), ignoreCase = true) },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primaryButtonFill,
                                contentColor = colors.primaryButtonContent
                            )
                        ) {
                            Text("Add")
                        }
                    }

                    // Existing Library Tags Suggestions
                    val availableSuggestions = remember(allExistingTags, currentTags) {
                        allExistingTags.filter { existing ->
                            currentTags.none { it.equals(existing, ignoreCase = true) }
                        }.take(15)
                    }

                    if (availableSuggestions.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(AppSpacing.md))
                        Text(
                            text = "Suggestions from library",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            availableSuggestions.forEach { suggestion ->
                                Surface(
                                    shape = CircleShape,
                                    color = if (!colors.isDark) Color(0x0A000000) else colors.cardFill,
                                    border = BorderStroke(1.dp, if (!colors.isDark) Color(0x1F000000) else colors.border),
                                    modifier = Modifier.clickable {
                                        if (currentTags.none { it.equals(suggestion, ignoreCase = true) }) {
                                            currentTags = currentTags + suggestion
                                        }
                                    }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.Add,
                                            contentDescription = null,
                                            modifier = Modifier.size(12.dp),
                                            tint = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = suggestion,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateTags(currentImage.id, currentTags)
                        showTagsDialog = false
                        Toast.makeText(context, "Tags updated", Toast.LENGTH_SHORT).show()
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primaryButtonFill,
                        contentColor = colors.primaryButtonContent
                    )
                ) {
                    Text("Done")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTagsDialog = false }) {
                    Text("Cancel", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textSecondary)
                }
            }
        )
    }

    // Unified Move / Copy Sheet: Collections + App Smart Categories + Full-System Folders (`103436.jpg`)
    if (showCollectionDialog) {
        MoveToCollectionAndFolderSheet(
            item = currentImage,
            initialMoveMode = initialCollectionMoveMode,
            collections = collections,
            categories = categories,
            onCreateCollection = onCreateCollection,
            onAddToCollection = onAddToCollection,
            onMoveToCollection = onMoveToCollection,
            onAssignCategory = { id, catId -> onAssignCategory(id, catId) },
            onCompletedToast = { toastMsg ->
                scope.launch {
                    snackbarHostState.showSnackbar(toastMsg, duration = SnackbarDuration.Short)
                }
            },
            onDismiss = { showCollectionDialog = false }
        )
    }

    // Improve Analysis Dialog
    if (showFeedbackDialog) {
        var selectedCategoryId by remember(currentImage.id, currentImage.categoryId) { mutableStateOf(currentImage.categoryId) }
        var newCategoryName by remember { mutableStateOf("") }
        var isCreatingNew by remember { mutableStateOf(false) }
        var categorySearchQuery by remember { mutableStateOf("") }
        var notes by remember { mutableStateOf("") }

        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = { showFeedbackDialog = false },
            containerColor = if (!colors.isDark) Color(0xFFFFFFFF) else colors.surfaceElevated,
            shape = RoundedCornerShape(AppRadii.cardLarge),
            tonalElevation = 0.dp,
            modifier = Modifier.border(1.dp, if (!colors.isDark) Color(0x1F000000) else colors.border, RoundedCornerShape(AppRadii.cardLarge)),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .background(if (!colors.isDark) Color(0x0F000000) else colors.cardFill, CircleShape)
                            .border(1.dp, if (!colors.isDark) Color(0x1F000000) else colors.border, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = AppIcons.ImproveAnalysis,
                            contentDescription = null,
                            tint = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Improve Analysis",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = "Train local classification and organize this screenshot.",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.sm))

                    // Current Category Display
                    Text(
                        text = "Assigned Category",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))

                    val selectedCat = categories.find { it.id == selectedCategoryId }
                    if (selectedCat != null) {
                        Surface(
                            shape = CircleShape,
                            color = if (!colors.isDark) Color(0x0A000000) else colors.surfaceElevated,
                            border = BorderStroke(1.dp, if (!colors.isDark) Color(0x1F000000) else colors.border),
                            modifier = Modifier.padding(vertical = 4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                            ) {
                                Text(
                                    text = selectedCat.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                IconButton(
                                    onClick = { selectedCategoryId = null },
                                    modifier = Modifier.size(22.dp)
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Close,
                                        contentDescription = "Remove category",
                                        modifier = Modifier.size(14.dp),
                                        tint = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary
                                    )
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "No category assigned (Uncategorized)",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary
                        )
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.md))

                    // Select from existing categories
                    if (!isCreatingNew) {
                        Text(
                            text = "Choose from Library Categories",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))

                        if (categories.size > 5) {
                            OutlinedTextField(
                                value = categorySearchQuery,
                                onValueChange = { categorySearchQuery = it },
                                placeholder = { Text("Filter categories...", color = if (!colors.isDark) Color(0xFF6B7280) else colors.textMuted) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                    unfocusedBorderColor = if (!colors.isDark) Color(0x1F000000) else colors.border,
                                    focusedTextColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                    unfocusedTextColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                    focusedContainerColor = if (!colors.isDark) Color(0x0A000000) else colors.cardFill,
                                    unfocusedContainerColor = if (!colors.isDark) Color(0x0A000000) else colors.cardFill,
                                    cursorColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                        }

                        val filteredCategories = remember(categories, categorySearchQuery) {
                            if (categorySearchQuery.isBlank()) categories
                            else categories.filter { it.name.contains(categorySearchQuery, ignoreCase = true) }
                        }

                        if (filteredCategories.isNotEmpty()) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                filteredCategories.forEach { cat ->
                                    val isSelected = cat.id == selectedCategoryId
                                    val chipBg = if (isSelected) colors.primaryButtonFill else (if (!colors.isDark) Color(0x0A000000) else Color(0x0DFFFFFF))
                                    val chipBorder = if (isSelected) colors.primaryButtonFill else (if (!colors.isDark) Color(0x1F000000) else Color(0x24FFFFFF))
                                    val chipFg = if (isSelected) colors.primaryButtonContent else (if (!colors.isDark) Color(0xFF0A0A0A) else Color.White)

                                    Surface(
                                        shape = CircleShape,
                                        color = chipBg,
                                        border = BorderStroke(1.dp, chipBorder),
                                        modifier = Modifier.clickable {
                                            selectedCategoryId = if (isSelected) null else cat.id
                                        }
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            if (isSelected) {
                                                Icon(
                                                    imageVector = AppIcons.Check,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(12.dp),
                                                    tint = chipFg
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                            }
                                            Text(
                                                text = "${cat.name} (${cat.imageCount})",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = chipFg
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = "No matching categories.",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary
                            )
                        }

                        Spacer(modifier = Modifier.height(AppSpacing.xs))
                        TextButton(
                            onClick = { isCreatingNew = true },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text("+ Create New Category", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary)
                        }
                    } else {
                        Text(
                            text = "Create & Assign New Category",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedTextField(
                            value = newCategoryName,
                            onValueChange = { newCategoryName = it },
                            label = { Text("Category Name") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                unfocusedBorderColor = if (!colors.isDark) Color(0x1F000000) else colors.border,
                                focusedTextColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                unfocusedTextColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                focusedContainerColor = if (!colors.isDark) Color(0x0A000000) else colors.cardFill,
                                unfocusedContainerColor = if (!colors.isDark) Color(0x0A000000) else colors.cardFill,
                                focusedLabelColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                unfocusedLabelColor = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary,
                                cursorColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = { isCreatingNew = false }) {
                                Text("Select Existing", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textSecondary)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.md))
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Feedback Notes (optional)") },
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                            unfocusedBorderColor = if (!colors.isDark) Color(0x1F000000) else colors.border,
                            focusedTextColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                            unfocusedTextColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                            focusedContainerColor = if (!colors.isDark) Color(0x0A000000) else colors.cardFill,
                            unfocusedContainerColor = if (!colors.isDark) Color(0x0A000000) else colors.cardFill,
                            focusedLabelColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                            unfocusedLabelColor = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary,
                            cursorColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (isCreatingNew && newCategoryName.trim().isNotBlank()) {
                            val trimmed = newCategoryName.trim()
                            onCreateAndAssignCategory(currentImage.id, trimmed)
                            onRecordFeedback(currentImage.id, trimmed, false, notes.takeIf { it.isNotBlank() })
                        } else {
                            val cat = categories.find { it.id == selectedCategoryId }
                            onAssignCategory(currentImage.id, selectedCategoryId)
                            onRecordFeedback(currentImage.id, cat?.name ?: "", false, notes.takeIf { it.isNotBlank() })
                        }
                        showFeedbackDialog = false
                        Toast.makeText(context, "Analysis and categorization updated", Toast.LENGTH_SHORT).show()
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primaryButtonFill,
                        contentColor = colors.primaryButtonContent
                    ),
                    enabled = !isCreatingNew || newCategoryName.isNotBlank()
                ) {
                    Text("Apply & Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showFeedbackDialog = false }) {
                    Text("Cancel", color = if (!colors.isDark) Color(0xFF0A0A0A) else Color.White)
                }
            }
        )
    }

    // Move to Recycle Bin Confirmation
    if (showDeleteConfirm) {
        ConfirmationDialog(
            title = "Move to Recycle Bin?",
            message = "This item will be kept in the Recycle Bin for 30 days before permanent deletion.",
            confirmLabel = "Move to Bin",
            isDestructive = true,
            onConfirm = {
                onMoveToRecycleBin(currentImage.id)
                showDeleteConfirm = false
                onBackClick()
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }

    // Permanent Delete Confirmation (from Recycle Bin or "Delete from device")
    if (showPermanentDeleteConfirm) {
        ConfirmationDialog(
            title = "Permanently delete from device?",
            message = "This item will be permanently erased from device storage. This action cannot be undone.",
            confirmLabel = "Delete Forever",
            isDestructive = true,
            onConfirm = {
                onPermanentlyDelete?.invoke(currentImage.id)
                showPermanentDeleteConfirm = false
                onBackClick()
            },
            onDismiss = { showPermanentDeleteConfirm = false }
        )
    }

    if (showPdfPptDialog) {
        val defaultTitle = remember(currentImage.filename) {
            currentImage.filename.substringBeforeLast('.').ifBlank { "Glimpse_Document" }
        }
        PdfOrPptxExportDialog(
            initialTitle = defaultTitle,
            isExporting = isExportingDoc,
            onExportFormat = { format, title ->
                showPdfPptDialog = false
                val cleanBase = com.example.photo.engine.viewer.SystemFolderBrowser
                    .sanitizeExportBaseName(title, format.extension)
                    .ifBlank { defaultTitle }
                pendingPdfPptExportConfig = format to cleanBase
            },
            onDismiss = { showPdfPptDialog = false }
        )
    }

    pendingPdfPptExportConfig?.let { (exportFormat, chosenBaseTitle) ->
        PdfExportLocationSheet(
            defaultBaseFileName = chosenBaseTitle,
            exportFormat = exportFormat,
            prepareBitmap = {
                DocumentScannerProcessor.loadSourceBitmap(context, currentImage, maxDim = 2048)
            },
            onExported = { res ->
                pendingPdfPptExportConfig = null
                scope.launch {
                    val action = snackbarHostState.showSnackbar(
                        message = "Saved ${res.displayName} to ${res.folderDisplay}",
                        actionLabel = "Share",
                        duration = SnackbarDuration.Long
                    )
                    if (action == SnackbarResult.ActionPerformed) {
                        runCatching {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = res.mimeType
                                putExtra(Intent.EXTRA_STREAM, res.uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Share ${res.displayName}"))
                        }
                    }
                }
            },
            onError = { msg ->
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            },
            onDismiss = { pendingPdfPptExportConfig = null }
        )
    }

    if (showRenameDialog) {
        val siblingNames = remember(currentImage.id, currentImage.filePath, currentImage.filename, pagerItems) {
            MediaRenameRepository.collectSiblingFilenames(
                targetFilePath = currentImage.filePath,
                targetFilename = currentImage.filename,
                items = pagerItems
            )
        }
        RenameMediaDialog(
            currentFilename = currentImage.filename,
            existingSiblingNames = siblingNames,
            onConfirmRename = { requestedBase ->
                showRenameDialog = false
                if (com.example.photo.engine.storage.MediaStorageManager.shouldShowOneTimeAllFilesPrompt(
                        hasPromptedBefore = appPrefs.hasPromptedAllFilesAccess(),
                        allFilesGranted = com.example.photo.engine.storage.MediaStorageManager.hasAllFilesAccess()
                    )
                ) {
                    appPrefs.setHasPromptedAllFilesAccess(true)
                    pendingRenameAfterPrompt = requestedBase
                    showAllFilesRenamePrompt = true
                } else {
                    performRenameAsync(requestedBase)
                }
            },
            onDismiss = { showRenameDialog = false }
        )
    }

    if (showAllFilesRenamePrompt) {
        com.example.photo.ui.components.AllFilesAccessOneTimePromptDialog(
            onGrantOnce = {
                showAllFilesRenamePrompt = false
                runCatching {
                    allFilesAccessRenameLauncher.launch(
                        com.example.photo.engine.storage.MediaStorageManager.createAllFilesAccessSettingsIntent(context)
                    )
                }.onFailure {
                    val pending = pendingRenameAfterPrompt
                    pendingRenameAfterPrompt = null
                    if (pending != null) performRenameAsync(pending)
                }
            },
            onContinueWithStandard = {
                showAllFilesRenamePrompt = false
                val pending = pendingRenameAfterPrompt
                pendingRenameAfterPrompt = null
                if (pending != null) performRenameAsync(pending)
            },
            onDismiss = {
                showAllFilesRenamePrompt = false
                val pending = pendingRenameAfterPrompt
                pendingRenameAfterPrompt = null
                if (pending != null) performRenameAsync(pending)
            }
        )
    }

    // About / Media Details Liquid Glass Sheet
    if (showAboutSheet) {
        val catLabel = categories.find { it.id == currentImage.categoryId }?.name ?: currentImage.categoryId ?: "Uncategorized"
        val cleanTags = remember(currentImage.id, currentImage.tags) {
            com.example.photo.engine.intelligence.OcrTagCleaner.sanitizeTags(currentImage.tags)
        }
        val aboutLabelColor = Color(0xFFA1A1AA)
        val aboutValueColor = Color(0xFFF4F4F6)
        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = { showAboutSheet = false },
            containerColor = Color(0xF018181D),
            titleContentColor = Color.White,
            textContentColor = aboutValueColor,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(24.dp)),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Info, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("About", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            MetaRow("Filename", currentImage.filename, labelColor = aboutLabelColor, valueColor = aboutValueColor)
                        }
                        if (!currentImage.isRecycled && onRenameMedia != null) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0xFF38BDF8).copy(alpha = 0.16f))
                                    .border(1.dp, Color(0xFF7DD3FC).copy(alpha = 0.35f), CircleShape)
                                    .clickable {
                                        showAboutSheet = false
                                        showRenameDialog = true
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DriveFileRenameOutline,
                                    contentDescription = "Rename",
                                    tint = Color(0xFF7DD3FC),
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Rename", color = Color(0xFF7DD3FC), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    val origDateMs = currentImage.originalDateTaken
                    val hasEditedDate = origDateMs != null && origDateMs != currentImage.dateAdded
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            MetaRow(
                                label = if (hasEditedDate) "Edited Date" else "Date",
                                value = if (hasEditedDate) formattedDate else (exifDetails?.dateTakenExif ?: formattedDate),
                                labelColor = aboutLabelColor,
                                valueColor = aboutValueColor
                            )
                        }
                        if (!currentImage.isRecycled) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0xFF38BDF8).copy(alpha = 0.16f))
                                    .border(1.dp, Color(0xFF7DD3FC).copy(alpha = 0.35f), CircleShape)
                                    .clickable {
                                        showAboutSheet = false
                                        showExifEditorSheet = true
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.EditCalendar,
                                    contentDescription = "Edit Date",
                                    tint = Color(0xFF7DD3FC),
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Edit", color = Color(0xFF7DD3FC), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    if (hasEditedDate && origDateMs != null) {
                        val origFormatted = remember(origDateMs) {
                            SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.getDefault()).format(Date(origDateMs))
                        }
                        MetaRow("Original Date", origFormatted, labelColor = aboutLabelColor, valueColor = aboutValueColor)
                    }
                    MetaRow("Resolution", currentImage.resolutionString, labelColor = aboutLabelColor, valueColor = aboutValueColor)
                    MetaRow("File Size", currentImage.formattedSize, labelColor = aboutLabelColor, valueColor = aboutValueColor)
                    MetaRow("Category", catLabel, labelColor = aboutLabelColor, valueColor = aboutValueColor)
                    MetaRow(
                        label = "Tags",
                        value = if (cleanTags.isNotEmpty()) cleanTags.joinToString(", ") else "None",
                        labelColor = aboutLabelColor,
                        valueColor = if (cleanTags.isNotEmpty()) aboutValueColor else aboutLabelColor
                    )
                    exifDetails?.cameraModel?.let { MetaRow("Camera", it, labelColor = aboutLabelColor, valueColor = aboutValueColor) }
                    exifDetails?.gpsLocation?.let { MetaRow("Location", it, labelColor = aboutLabelColor, valueColor = aboutValueColor) }
                    if (currentImage.filePath.isNotBlank()) {
                        MetaRow("Storage Path", currentImage.filePath, labelColor = aboutLabelColor, valueColor = aboutValueColor)
                    }
                    if (!currentImage.isRecycled && onSetAutoExpire != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        AutoExpireAboutToggleRow(
                            item = currentImage,
                            onToggleAutoExpire = { enabled ->
                                onSetAutoExpire(currentImage.id, enabled)
                                Toast.makeText(
                                    context,
                                    if (enabled) "Auto-Expire enabled" else "Saved permanently",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        )
                    }
                    if (!currentImage.isRecycled && onToggleEmergencyIce != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        EmergencyIceToggleRow(
                            item = currentImage,
                            onToggleIce = { ice ->
                                onToggleEmergencyIce(currentImage.id, ice)
                                Toast.makeText(
                                    context,
                                    if (ice) "Tagged as Emergency ICE Card" else "Removed from Emergency ICE",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        )
                    }
                    if (onVerifyAuthenticity != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        ProofOfAuthenticityCard(
                            item = currentImage,
                            onVerifyAuthenticity = onVerifyAuthenticity
                        )
                    }
                    if (!currentImage.ocrText.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Detected Text Summary", color = Color(0xFFA1A1AA), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF18191E))
                                .border(1.dp, Color(0x24FFFFFF), RoundedCornerShape(12.dp))
                                .padding(10.dp)
                        ) {
                            SelectionContainer {
                                Text(
                                    text = currentImage.ocrText.take(600),
                                    color = Color(0xFFE4E4E7),
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (!currentImage.ocrText.isNullOrBlank()) {
                    TextButton(onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("OCR Text", currentImage.ocrText))
                        Toast.makeText(context, "Text copied", Toast.LENGTH_SHORT).show()
                    }) {
                        Text("Copy Text", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showAboutSheet = false }) {
                    Text("Close", color = Color(0xFFD4D4D8), fontWeight = FontWeight.Medium)
                }
            }
        )
    }

    // Glimpse Lens (Offline OCR + QR/Barcode + Faces) Sheet
    if (showGlimpseLensSheet) {
        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = { showGlimpseLensSheet = false },
            containerColor = Color(0xFF101014),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(24.dp)),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.DocumentScanner, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Glimpse Lens", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isScanningLens) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(vertical = 12.dp)
                        ) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                            Text("Scanning text, QR codes & faces offline...", color = Color(0xFFD4D4D8), fontSize = 13.sp)
                        }
                    } else {
                        val lens = glimpseLensResult
                        if (detectedPeople.isNotEmpty()) {
                            Text(
                                text = "Detected People (${detectedPeople.size})",
                                color = Color(0xFFA1A1AA),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(detectedPeople, key = { it.personId }) { person ->
                                    Surface(
                                        shape = CircleShape,
                                        color = Color(0xFF1C1F24),
                                        border = BorderStroke(1.dp, Color(0x33FFFFFF)),
                                        modifier = Modifier.clickable {
                                            showGlimpseLensSheet = false
                                            onPersonClick?.invoke(person.personId)
                                        }
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp)
                                        ) {
                                            PersonCircularAvatar(
                                                avatarPath = person.avatarPath,
                                                fallbackItem = currentImage,
                                                sizeDp = 24
                                            )
                                            Text(
                                                text = person.name?.takeIf { it.isNotBlank() } ?: "Add name",
                                                color = Color.White,
                                                fontSize = 12.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (lens != null && lens.codes.isNotEmpty()) {
                            Text(
                                text = "QR & Barcodes (${lens.codes.size})",
                                color = Color(0xFFA1A1AA),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            lens.codes.forEach { code ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0xFF18191E),
                                    border = BorderStroke(1.dp, Color(0x2EFFFFFF)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (code.kind == LensBarcodeKind.URL || code.kind == LensBarcodeKind.UPI) {
                                                try {
                                                    context.startActivity(
                                                        Intent(Intent.ACTION_VIEW, Uri.parse(code.rawValue)).apply {
                                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                        }
                                                    )
                                                } catch (_: Exception) {
                                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                    cm.setPrimaryClip(ClipData.newPlainText("Code", code.rawValue))
                                                    Toast.makeText(context, "Copied code", Toast.LENGTH_SHORT).show()
                                                }
                                            } else {
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                cm.setPrimaryClip(ClipData.newPlainText("Code", code.rawValue))
                                                Toast.makeText(context, "Copied QR/Barcode text", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text(
                                            text = when (code.kind) {
                                                LensBarcodeKind.URL -> "Open Link"
                                                LensBarcodeKind.UPI -> "Open UPI Link"
                                                LensBarcodeKind.TEXT -> "Tap to Copy Code"
                                            },
                                            color = Color(0xFF93C5FD),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = code.displayLabel,
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        if (lens != null && lens.recognizedText.isNotBlank()) {
                            Text(
                                text = "Extracted Text",
                                color = Color(0xFFA1A1AA),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF18191E))
                                    .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(12.dp))
                                    .padding(10.dp)
                            ) {
                                SelectionContainer {
                                    Text(
                                        text = lens.recognizedText,
                                        color = Color.White,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        } else if ((lens == null || lens.codes.isEmpty()) && detectedPeople.isEmpty()) {
                            Text(
                                text = "No text, QR codes, or faces found in this image.",
                                color = Color(0xFFA1A1AA),
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            },
            confirmButton = {
                val text = glimpseLensResult?.recognizedText.orEmpty()
                if (text.isNotBlank()) {
                    Button(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Glimpse Lens Text", text))
                            Toast.makeText(context, "Copied extracted text", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
                    ) {
                        Text("Copy All Text", fontWeight = FontWeight.SemiBold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showGlimpseLensSheet = false }) {
                    Text("Close", color = Color(0xFFA1A1AA))
                }
            }
        )
    }

    // 1-Tap Smart Subject Cutout & Sticker Maker Overlay
    SubjectCutoutOverlay(
        visible = showSubjectCutoutOverlay,
        isExtracting = isCutoutExtracting,
        cutoutResult = cutoutResult,
        onCopySticker = { res ->
            val copied = SubjectCutoutEngine.copyStickerToClipboard(context, res)
            scope.launch {
                snackbarHostState.showSnackbar(
                    message = if (copied) "Sticker copied to clipboard" else "Could not copy sticker",
                    duration = SnackbarDuration.Short
                )
            }
        },
        onSaveSticker = { res ->
            scope.launch {
                val uri = SubjectCutoutEngine.saveStickerPngToPictures(
                    context = context,
                    cutoutBitmap = res.cutoutBitmap,
                    baseName = currentImage.filename.substringBeforeLast('.')
                )
                if (uri != null) {
                    withContext(Dispatchers.IO) {
                        MediaRepository.getInstance(context).insertOptimisticSavedCopyFromUri(uri.toString())
                    }
                    snackbarHostState.showSnackbar(
                        message = "Saved sticker to Pictures/Glimpse_Stickers",
                        duration = SnackbarDuration.Short
                    )
                } else {
                    Toast.makeText(context, "Failed to save sticker PNG", Toast.LENGTH_SHORT).show()
                }
            }
        },
        onShareSticker = { res ->
            SubjectCutoutEngine.launchShareStickerIntent(context, res.contentUri)
        },
        onDismiss = {
            showSubjectCutoutOverlay = false
            isCutoutExtracting = false
            cutoutResult = null
        }
    )

    // Interactive Auto-Perspective Document Scanner & Shadow Remover Modal
    if (showDocumentScannerModal) {
        DocumentScannerModal(
            item = currentImage,
            onExported = { exported ->
                showDocumentScannerModal = false
                scope.launch {
                    val isPdf = exported.mimeType == "application/pdf"
                    val res = snackbarHostState.showSnackbar(
                        message = "Saved ${exported.displayName} to ${exported.folderDisplay}",
                        actionLabel = if (isPdf) "Open PDF" else null,
                        duration = if (isPdf) SnackbarDuration.Long else SnackbarDuration.Short
                    )
                    if (isPdf && res == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                        val opened = com.example.photo.engine.viewer.SystemFolderBrowser.openPdfUri(context, exported.uri)
                        if (!opened) {
                            Toast.makeText(context, "No PDF viewer app found", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            },
            onError = { msg ->
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showDocumentScannerModal = false }
        )
    }

    // Burst & Near-Duplicate Stack AI Best-Shot Comparison Sheet
    activeBurstSheetStack?.let { stack ->
        BurstComparisonSheet(
            stack = stack,
            activeShotId = currentImage.id,
            onSelectShot = { shot ->
                activeBurstSheetStack = null
                if (shot.id != currentImage.id) {
                    val targetIdx = pagerItems.indexOfFirst { it.id == shot.id }
                    if (targetIdx >= 0) {
                        scope.launch { pagerState.scrollToPage(targetIdx) }
                    } else {
                        onNavigateToItem?.invoke(shot.id)
                    }
                }
            },
            onScrubToShot = { shot ->
                if (shot.id != currentImage.id) {
                    val targetIdx = pagerItems.indexOfFirst { it.id == shot.id }
                    if (targetIdx >= 0) {
                        scope.launch { pagerState.scrollToPage(targetIdx) }
                    }
                }
            },
            onKeepBestAndTrashRest = { bestId, trashIds ->
                activeBurstSheetStack = null
                trashIds.forEach { trashId ->
                    onMoveToRecycleBin(trashId)
                }
                if (bestId != currentImage.id) {
                    onNavigateToItem?.invoke(bestId)
                }
                scope.launch {
                    snackbarHostState.showSnackbar(
                        message = "Kept Best Shot & moved ${trashIds.size} duplicate shots to Recycle Bin",
                        duration = SnackbarDuration.Short
                    )
                }
            },
            onDismiss = { activeBurstSheetStack = null }
        )
    }

    shareBundleGroup?.let { (groupTitle, bundleItems) ->
        com.example.photo.ui.components.SmartShareBundleSheet(
            groupTitle = groupTitle,
            currentItem = currentImage,
            bundleItems = bundleItems,
            onShareSingle = { single -> ShareHelper.shareImages(context, listOf(single)) },
            onShareBundle = { bundle -> ShareHelper.shareImages(context, bundle) },
            onDismiss = { shareBundleGroup = null }
        )
    }

    // AI Unblur & 2x/4x Detail Restorer Split-Slider Modal
    if (showUnblurRestoreModal) {
        UnblurRestoreModal(
            item = currentImage,
            onSavedCopy = { fileName ->
                showUnblurRestoreModal = false
                Toast.makeText(context, "Saved $fileName to Pictures/Glimpse", Toast.LENGTH_SHORT).show()
            },
            onError = { msg ->
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showUnblurRestoreModal = false }
        )
    }

    // EXIF Date & GPS Location Fixer Sheet
    if (showExifEditorSheet) {
        ExifMetadataEditorSheet(
            items = listOf(currentImage),
            onUpdated = {
                showExifEditorSheet = false
                exifRefreshToken += 1
            },
            onDismiss = { showExifEditorSheet = false }
        )
    }

    if (showMatchingVibesSheet) {
        FindMatchingVibesSheet(
            anchorItem = currentImage,
            libraryItems = pagerItems,
            onSelectItem = { chosen ->
                onNavigateToItem?.invoke(chosen.id)
            },
            onDismiss = { showMatchingVibesSheet = false }
        )
    }

    if (showSuperDocumentSheet) {
        SuperDocumentStudioSheet(
            item = currentImage,
            onSavedSuperDoc = { res, newMediaId ->
                showSuperDocumentSheet = false
                if (newMediaId != null) {
                    onNavigateToItem?.invoke(newMediaId)
                }
                scope.launch {
                    val action = snackbarHostState.showSnackbar(
                        message = "Saved ${res.displayName} to ${res.folderDisplay}",
                        actionLabel = "Share",
                        duration = SnackbarDuration.Long
                    )
                    if (action == SnackbarResult.ActionPerformed) {
                        runCatching {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = res.mimeType
                                putExtra(Intent.EXTRA_STREAM, res.uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Share ${res.displayName}"))
                        }
                    }
                }
            },
            onExportPdfRequested = { enhancedCopy ->
                showSuperDocumentSheet = false
                pendingSuperDocPdfBitmap = enhancedCopy
            },
            onDismiss = { showSuperDocumentSheet = false }
        )
    }

    pendingSuperDocPdfBitmap?.let { docBmp ->
        val defaultPdfName = remember(currentImage.filename) {
            "${currentImage.filename.substringBeforeLast('.').ifBlank { "Glimpse" }}_SuperDoc"
        }
        PdfExportLocationSheet(
            defaultBaseFileName = defaultPdfName,
            exportFormat = com.example.photo.engine.viewer.ViewerExportFormat.PDF,
            prepareBitmap = { docBmp },
            onExported = { res ->
                docBmp.takeIf { !it.isRecycled }?.recycle()
                pendingSuperDocPdfBitmap = null
                scope.launch {
                    val action = snackbarHostState.showSnackbar(
                        message = "Saved ${res.displayName} to ${res.folderDisplay}",
                        actionLabel = "Share",
                        duration = SnackbarDuration.Long
                    )
                    if (action == SnackbarResult.ActionPerformed) {
                        runCatching {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = res.mimeType
                                putExtra(Intent.EXTRA_STREAM, res.uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Share ${res.displayName}"))
                        }
                    }
                }
            },
            onError = { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() },
            onDismiss = {
                docBmp.takeIf { !it.isRecycled }?.recycle()
                pendingSuperDocPdfBitmap = null
            }
        )
    }

    if (showWatermarkDialog) {
        com.example.photo.engine.editor.BatchWatermarkDialog(
            items = listOf(currentImage),
            onDismiss = { showWatermarkDialog = false },
            onCompleted = { res ->
                showWatermarkDialog = false
                scope.launch {
                    snackbarHostState.showSnackbar(
                        message = "Watermarked copy saved to ${res.folderDisplay}",
                        duration = SnackbarDuration.Long
                    )
                }
            },
            onApplyNonBlocking = { config ->
                showWatermarkDialog = false
                isApplyingWatermark = true
                val sourceItem = currentImage
                scope.launch {
                    val outUri = com.example.photo.engine.editor.BatchWatermarkStudio.applyWatermarkSingleFast(
                        context = context,
                        item = sourceItem,
                        config = config
                    )
                    if (outUri != null) {
                        val newItemId = withContext(Dispatchers.IO) {
                            MediaRepository.getInstance(context).insertOptimisticSavedCopyFromUri(outUri.toString())?.id
                        }
                        isApplyingWatermark = false
                        if (newItemId != null) {
                            onNavigateToItem?.invoke(newItemId)
                        }
                        val action = snackbarHostState.showSnackbar(
                            message = "Watermarked copy saved to Pictures/Glimpse_Watermarked",
                            actionLabel = "Share",
                            duration = SnackbarDuration.Long
                        )
                        if (action == SnackbarResult.ActionPerformed) {
                            runCatching {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "image/jpeg"
                                    putExtra(Intent.EXTRA_STREAM, outUri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share Watermarked Copy"))
                            }
                        }
                    } else {
                        isApplyingWatermark = false
                        Toast.makeText(context, "Unable to export watermarked photo", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }
}

@Composable
private fun MetaRow(
    label: String,
    value: String,
    labelColor: Color? = null,
    valueColor: Color? = null
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
            color = labelColor ?: colors.textSecondary,
            modifier = Modifier.width(126.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.5.sp),
            fontWeight = FontWeight.Medium,
            color = valueColor ?: colors.textPrimary,
            modifier = Modifier.weight(1f)
        )
    }
}

fun resolveViewerContainingAlbums(
    item: ScreenshotItem,
    collections: List<CollectionItem>
): List<CollectionItem> {
    return collections.filter { col ->
        !col.isHidden && when {
            col.isFavoriteCollection -> item.isFavorite
            col.isTaggedCollection || col.id == "col_tagged" -> item.tags.isNotEmpty()
            else -> col.id in item.collectionIds
        }
    }
}
