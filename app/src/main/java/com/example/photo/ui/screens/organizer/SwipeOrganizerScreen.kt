package com.example.photo.ui.screens.organizer

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.data.DeviceFolderBucket
import com.example.photo.engine.organizer.SwipeDirection
import com.example.photo.engine.organizer.SwipeFilterSpec
import com.example.photo.engine.organizer.SwipeOrganizerEngine
import com.example.photo.engine.organizer.SwipeSystemFolderTarget
import com.example.photo.engine.organizer.SwipeUndoEntry
import com.example.photo.engine.viewer.SystemFolderBrowser
import com.example.photo.engine.viewer.SystemFolderNode
import com.example.photo.model.CollectionItem
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.components.GlimpseGlassToastHost
import com.example.photo.ui.screens.viewer.HeartBurstOverlay
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.AppImageLoader
import com.example.photo.util.PersistentThumbModel
import com.example.photo.util.ShareHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private data class DropIntoFolderAnim(
    val item: ScreenshotItem,
    val startRoot: Offset,
    val targetRoot: Offset,
    val folder: SwipeSystemFolderTarget
)

/**
 * Dedicated 4-Way Swipe Card Stack Photo Organizer (`SwipeOrganizerScreen`):
 * - Left (`offsetX < -120.dp`): **DELETE / Trash** -> Add to Trash Queue + crimson edge glow
 * - Up (`offsetY < -120.dp`): **LIKE** -> Favorite + Heart Burst animation + rose-pink edge glow
 * - Right (`offsetX > 120.dp`): **KEEP** -> Keep & advance + emerald-teal edge glow
 * - Down (`offsetY > 120.dp`): **MOVE TO SYSTEM FOLDER** -> Reveals horizontal System Folders Dock
 *   (`+ New Folder`, `Camera`, `WhatsApp`, `Pictures`, `Download`, etc. — System directories only)
 *   for drag-and-drop or tap-to-move execution without repeated OS popups.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeOrganizerScreen(
    allItems: List<ScreenshotItem>,
    collections: List<CollectionItem>,
    deviceFolders: List<DeviceFolderBucket> = emptyList(),
    hiddenFolderCount: Int = 0,
    recycledIds: Set<Long> = emptySet(),
    onBackClick: () -> Unit,
    onSetFavorite: (Long, Boolean) -> Unit,
    onMoveBatchToRecycleBin: (Set<Long>) -> Unit,
    onArchivePhoto: (Long) -> Unit = {},
    onUnarchivePhoto: (Long) -> Unit = {},
    onAddToCollection: (Set<Long>, String) -> Unit,
    onMoveToSystemFolder: suspend (ScreenshotItem, String) -> Boolean = { _, _ -> false },
    onOpenInViewer: (Long) -> Unit,
    onOpenVideo: ((ScreenshotItem) -> Unit)? = null,
    onOpenRecycleBin: () -> Unit = {},
    onOpenHiddenFolders: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val isDark = colors.isDark
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    var filterSpec by remember { mutableStateOf(SwipeFilterSpec()) }
    var batchEpoch by remember { mutableIntStateOf(0) }
    var lastUndoneItemId by remember { mutableStateOf<Long?>(null) }
    var heartBurstToken by remember { mutableIntStateOf(0) }
    var programmaticSwipeRequest by remember { mutableStateOf<Pair<Long, SwipeDirection>?>(null) }

    // Session state
    val sessionReviewedIds = remember { mutableStateListOf<Long>() }
    val trashQueue = remember { mutableStateListOf<ScreenshotItem>() }
    val undoStack = remember { mutableStateListOf<SwipeUndoEntry>() }
    var likedCount by remember { mutableIntStateOf(0) }
    var keptCount by remember { mutableIntStateOf(0) }
    var movedToFolderCount by remember { mutableIntStateOf(0) }

    // Bottom System Folders Dock (`103453.jpg`: Strictly device storage directories only — zero Collections/Smart Categories)
    val snackbarHostState = remember { SnackbarHostState() }
    var isFolderDockPinnedOpen by remember { mutableStateOf(false) }
    var hoveredDockFolderKey by remember { mutableStateOf<String?>(null) }
    var showNewSystemFolderDialog by remember { mutableStateOf(false) }
    var pendingNewFolderItem by remember { mutableStateOf<ScreenshotItem?>(null) }
    var newSystemFolderDraft by remember { mutableStateOf("") }
    var sessionCreatedFolderNodes by remember { mutableStateOf<List<SystemFolderNode>>(emptyList()) }
    var discoveredSystemNodes by remember { mutableStateOf<List<SystemFolderNode>>(emptyList()) }
    var folderRefreshToken by remember { mutableIntStateOf(0) }
    val dockFolderBounds = remember { mutableStateMapOf<String, Rect>() }
    var dockTopInRoot by remember { mutableStateOf<Float?>(null) }
    var rootOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    var rootWidthPx by remember { mutableStateOf(0f) }
    var activeDragPointerRoot by remember { mutableStateOf<Offset?>(null) }
    var pendingDropAnim by remember { mutableStateOf<DropIntoFolderAnim?>(null) }
    val dropAnimProgress = remember { Animatable(0f) }

    LaunchedEffect(folderRefreshToken) {
        val loaded = withContext(Dispatchers.IO) {
            val roots = SystemFolderBrowser.listChildFolders(context, "")
            val pics = SystemFolderBrowser.listChildFolders(context, "Pictures")
            val dcim = SystemFolderBrowser.listChildFolders(context, "DCIM")
            (roots + pics + dcim + sessionCreatedFolderNodes).distinctBy { it.relativePath.lowercase() }
        }
        discoveredSystemNodes = loaded
    }

    val systemFolderDockTargets = remember(deviceFolders, discoveredSystemNodes, sessionCreatedFolderNodes) {
        SwipeOrganizerEngine.buildSystemFolderDockTargets(
            deviceFolders = deviceFolders,
            discoveredNodes = (discoveredSystemNodes + sessionCreatedFolderNodes).distinctBy { it.relativePath.lowercase() }
        )
    }

    // Freeze the current 25-card batch IDs for this batchEpoch/filterSpec so live Favorite/Archive
    // DB updates advance progress (`0 / 25` -> `1 / 25` -> `25 / 25`) without resetting the batch.
    val hasLoadedItems = allItems.isNotEmpty()
    val frozenBatch = remember(filterSpec, batchEpoch, hasLoadedItems) {
        val result = SwipeOrganizerEngine.buildBatchQueue(
            allItems = allItems,
            spec = filterSpec,
            excludedIds = sessionReviewedIds.toSet(),
            batchSize = SwipeOrganizerEngine.DEFAULT_BATCH_SIZE
        )
        result.items.map { it.id } to result.totalCandidateCount
    }
    val batchIds = frozenBatch.first
    val itemById = remember(allItems) { allItems.associateBy { it.id } }

    // Remaining cards in current batch
    val reviewedInCurrentBatch = remember(batchIds, sessionReviewedIds.size) {
        val idSet = sessionReviewedIds.toSet()
        batchIds.count { it in idSet }
    }
    val remainingDeck = remember(batchIds, sessionReviewedIds.size, itemById) {
        val idSet = sessionReviewedIds.toSet()
        batchIds
            .filter { it !in idSet }
            .mapNotNull { id -> itemById[id]?.takeIf { !it.isRecycled && !it.isArchived } }
    }
    val remainingPoolCount = remember(allItems, filterSpec, sessionReviewedIds.size) {
        SwipeOrganizerEngine.buildBatchQueue(
            allItems = allItems,
            spec = filterSpec,
            excludedIds = sessionReviewedIds.toSet(),
            batchSize = SwipeOrganizerEngine.DEFAULT_BATCH_SIZE
        ).totalCandidateCount
    }
    val batchTotal = batchIds.size
    val topCard = remainingDeck.firstOrNull()

    // Full-screen child destinations (Filter Media `101410.jpg` & Delete Queue `101411.jpg`) + Modals
    var showFilterMediaScreen by remember { mutableStateOf(false) }
    var showDeleteQueueScreen by remember { mutableStateOf(false) }
    var fullScreenPreviewItem by remember { mutableStateOf<ScreenshotItem?>(null) }
    var showInfoItem by remember { mutableStateOf<ScreenshotItem?>(null) }
    var showExitWithTrashDialog by remember { mutableStateOf(false) }

    // Clear items from Delete Queue automatically once Android Trash confirmation / local recycle succeeds
    LaunchedEffect(recycledIds) {
        if (recycledIds.isNotEmpty() && trashQueue.any { it.id in recycledIds }) {
            val movedCount = trashQueue.count { it.id in recycledIds }
            trashQueue.removeAll { it.id in recycledIds }
            undoStack.removeAll { it.item.id in recycledIds && it.direction == SwipeDirection.LEFT_DELETE }
            if (showDeleteQueueScreen && trashQueue.isEmpty()) {
                showDeleteQueueScreen = false
            }
            Toast.makeText(context, "Moved $movedCount item(s) to Recycle Bin", Toast.LENGTH_SHORT).show()
        }
    }

    // Live drag gesture state for top card (drives depth stack interpolation & edge glow)
    var activeDragX by remember(topCard?.id) { mutableStateOf(0f) }
    var activeDragY by remember(topCard?.id) { mutableStateOf(0f) }

    val thresholdPx = with(density) { SwipeOrganizerEngine.COMMIT_THRESHOLD_DP.dp.toPx() }
    val activationPx = with(density) { 24.dp.toPx() }

    val previewDirection = remember(activeDragX, activeDragY, activationPx) {
        SwipeOrganizerEngine.resolveActivePreviewDirection(activeDragX, activeDragY, activationPx)
    }
    val glowFraction = remember(activeDragX, activeDragY, previewDirection, thresholdPx) {
        SwipeOrganizerEngine.computeGlowFraction(activeDragX, activeDragY, previewDirection, thresholdPx)
    }

    val handleExit: () -> Unit = {
        if (trashQueue.isNotEmpty()) {
            showExitWithTrashDialog = true
        } else {
            onBackClick()
        }
    }

    BackHandler {
        handleExit()
    }

    val performMoveToSystemFolder: (ScreenshotItem, SwipeSystemFolderTarget) -> Unit = { item, folder ->
        val previousRel = SwipeOrganizerEngine.extractRelativeFolderPath(item.filePath) ?: "Pictures"
        hoveredDockFolderKey = null
        isFolderDockPinnedOpen = false
        programmaticSwipeRequest = null
        undoStack.add(
            SwipeUndoEntry(
                item = item,
                direction = SwipeDirection.DOWN_MOVE_FOLDER,
                previousFavorite = item.isFavorite,
                movedToRelativeFolder = folder.relativeDestFolder,
                previousRelativeFolder = previousRel
            )
        )
        movedToFolderCount += 1
        sessionReviewedIds.add(item.id)
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            val ok = onMoveToSystemFolder(item, folder.relativeDestFolder)
            if (ok) {
                folderRefreshToken += 1
                val res = snackbarHostState.showSnackbar(
                    message = "Moved to ${folder.displayName} • ${folder.relativeDestFolder}",
                    actionLabel = "Undo",
                    duration = SnackbarDuration.Short
                )
                if (res == SnackbarResult.ActionPerformed) {
                    val undoEntry = undoStack.lastOrNull { it.item.id == item.id && it.direction == SwipeDirection.DOWN_MOVE_FOLDER }
                    if (undoEntry != null) {
                        undoStack.remove(undoEntry)
                    }
                    sessionReviewedIds.remove(item.id)
                    movedToFolderCount = (movedToFolderCount - 1).coerceAtLeast(0)
                    onMoveToSystemFolder(item, previousRel)
                }
            } else {
                sessionReviewedIds.remove(item.id)
                movedToFolderCount = (movedToFolderCount - 1).coerceAtLeast(0)
                Toast.makeText(context, "Could not move to ${folder.displayName}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val commitSwipeDecision: (ScreenshotItem, SwipeDirection) -> Unit = { item, direction ->
        lastUndoneItemId = null
        programmaticSwipeRequest = null
        when (direction) {
            SwipeDirection.UP_LIKE -> {
                undoStack.add(
                    SwipeUndoEntry(
                        item = item,
                        direction = direction,
                        previousFavorite = item.isFavorite
                    )
                )
                onSetFavorite(item.id, true)
                likedCount += 1
                heartBurstToken += 1
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                sessionReviewedIds.add(item.id)
            }
            SwipeDirection.LEFT_DELETE -> {
                undoStack.add(
                    SwipeUndoEntry(
                        item = item,
                        direction = direction,
                        previousFavorite = item.isFavorite
                    )
                )
                if (trashQueue.none { it.id == item.id }) {
                    trashQueue.add(item)
                }
                sessionReviewedIds.add(item.id)
            }
            SwipeDirection.RIGHT_KEEP -> {
                undoStack.add(
                    SwipeUndoEntry(
                        item = item,
                        direction = direction,
                        previousFavorite = item.isFavorite
                    )
                )
                keptCount += 1
                sessionReviewedIds.add(item.id)
            }
            SwipeDirection.DOWN_MOVE_FOLDER -> {
                isFolderDockPinnedOpen = true
            }
        }
    }

    val performUndoLastSwipe: () -> Unit = {
        val last = undoStack.lastOrNull()
        if (last != null) {
            lastUndoneItemId = last.item.id
            programmaticSwipeRequest = null
            undoStack.removeAt(undoStack.lastIndex)
            sessionReviewedIds.remove(last.item.id)
            when (last.direction) {
                SwipeDirection.UP_LIKE -> {
                    onSetFavorite(last.item.id, last.previousFavorite)
                    likedCount = (likedCount - 1).coerceAtLeast(0)
                }
                SwipeDirection.LEFT_DELETE -> {
                    trashQueue.removeAll { it.id == last.item.id }
                }
                SwipeDirection.RIGHT_KEEP -> {
                    keptCount = (keptCount - 1).coerceAtLeast(0)
                }
                SwipeDirection.DOWN_MOVE_FOLDER -> {
                    movedToFolderCount = (movedToFolderCount - 1).coerceAtLeast(0)
                    val prevRel = last.previousRelativeFolder
                    if (!prevRel.isNullOrBlank()) {
                        scope.launch {
                            onMoveToSystemFolder(last.item, prevRel)
                        }
                    }
                }
            }
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    LaunchedEffect(pendingDropAnim) {
        val anim = pendingDropAnim ?: return@LaunchedEffect
        dropAnimProgress.snapTo(0f)
        dropAnimProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
        )
        pendingDropAnim = null
        performMoveToSystemFolder(anim.item, anim.folder)
    }

    val backgroundColor = if (colors.isAmoled) Color(0xFF000000) else colors.background
    val frostedPillBg = if (isDark) Color(0xD916181F) else Color(0xF0FFFFFF)
    val frostedBorder = if (isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.12f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor)
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    rootOriginInRoot = coords.positionInRoot()
                    rootWidthPx = coords.size.width.toFloat()
                }
            }
    ) {
        // 4-Directional Screen-Edge Radial Glow Overlay (bounded strictly inside safe insets so status bar never tints)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            SwipeEdgeGlowOverlay(
                direction = previewDirection,
                intensity = glowFraction
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // 1. TOP HUD BAR (Back | Counter + Date/Filter Pill | Red Trash Queue Pill)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(12f)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Circular Back Button
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(frostedPillBg)
                        .border(1.dp, frostedBorder, CircleShape)
                        .clickable { handleExit() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = AppIcons.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Center Progress Counter + Removable Date/Folder Filter Pill
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = "$reviewedInCurrentBatch / $batchTotal",
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            fontFeatureSettings = "tnum"
                        )
                    )

                    val hasRemovableFilter = filterSpec.hasActiveDateOrFolder
                    val filterLabel = filterSpec.summaryChipLabel()
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(frostedPillBg)
                            .border(1.dp, frostedBorder, CircleShape)
                            .clickable { showFilterMediaScreen = true }
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = filterLabel,
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = colors.textSecondary,
                                fontWeight = FontWeight.Medium,
                                fontSize = 12.sp
                            )
                        )
                        if (hasRemovableFilter) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Clear Filter",
                                tint = colors.textSecondary,
                                modifier = Modifier
                                    .size(14.dp)
                                    .clickable {
                                        filterSpec = SwipeFilterSpec()
                                        batchEpoch += 1
                                    }
                            )
                        }
                    }
                }

                // Red-Tinted Trash Counter Pill
                val trashCount = trashQueue.size
                val trashRedBg = if (trashCount > 0) Color(0x38EF4444) else frostedPillBg
                val trashRedBorder = if (trashCount > 0) Color(0x99EF4444) else frostedBorder
                val trashFg = if (trashCount > 0) Color(0xFFEF4444) else colors.textSecondary

                Row(
                    modifier = Modifier
                        .height(42.dp)
                        .clip(CircleShape)
                        .background(trashRedBg)
                        .border(1.dp, trashRedBorder, CircleShape)
                        .clickable {
                            if (trashCount > 0) {
                                showDeleteQueueScreen = true
                            } else {
                                Toast.makeText(context, "Swipe left to queue photos for trash", Toast.LENGTH_SHORT).show()
                            }
                        }
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Queued Trash",
                        tint = trashFg,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "$trashCount",
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = trashFg,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        )
                    )
                }
            }

            // 2. 3-CARD DEPTH STACK CENTER STAGE
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .zIndex(2f)
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                if (remainingDeck.isEmpty()) {
                    SwipeBatchCompleteCard(
                        likedCount = likedCount,
                        keptCount = keptCount,
                        movedCount = movedToFolderCount,
                        trashCount = trashQueue.size,
                        remainingPoolCount = remainingPoolCount,
                        isDark = isDark,
                        onLoadNextBatch = {
                            batchEpoch += 1
                        },
                        onChangeFilter = { showFilterMediaScreen = true },
                        onOpenTrashQueue = { showDeleteQueueScreen = true }
                    )
                } else {
                    val topDeck = remainingDeck.take(CardDeckShuffleSpec.VISIBLE_DECK_DEPTH)
                    // Draw bottom cards first so index 0 sits cleanly on top
                    for (stackIdx in topDeck.indices.reversed()) {
                        val cardItem = topDeck[stackIdx]
                        val isTop = stackIdx == 0
                        androidx.compose.runtime.key(cardItem.id) {
                            UnifiedSwipeMediaCard(
                                item = cardItem,
                                stackIndex = stackIdx,
                                dealEpoch = batchEpoch,
                                isUndoRestore = lastUndoneItemId == cardItem.id,
                                isFullScreenPreviewActive = fullScreenPreviewItem != null,
                                dragProgressFraction = glowFraction,
                                thresholdPx = thresholdPx,
                                activationPx = activationPx,
                                programmaticSwipeRequest = programmaticSwipeRequest,
                                onDragDeltaChanged = { dx, dy ->
                                    if (isTop) {
                                        activeDragX = dx
                                        activeDragY = dy
                                        if (dx == 0f && dy == 0f) {
                                            hoveredDockFolderKey = null
                                            activeDragPointerRoot = null
                                        }
                                    }
                                },
                                onDragPointerRootMoved = { rootPt ->
                                    if (isTop) {
                                        if (previewDirection == SwipeDirection.DOWN_MOVE_FOLDER) {
                                            activeDragPointerRoot = rootPt
                                        } else {
                                            activeDragPointerRoot = null
                                        }
                                        if (previewDirection == SwipeDirection.DOWN_MOVE_FOLDER || isFolderDockPinnedOpen) {
                                            val hit = dockFolderBounds.entries.firstOrNull { (_, rect) ->
                                                rect.contains(rootPt)
                                            }?.key
                                            if (hit != hoveredDockFolderKey) {
                                                hoveredDockFolderKey = hit
                                                if (hit != null) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                            }
                                        }
                                    }
                                },
                                onDragReleasedOnDockTarget = { releasePt ->
                                    if (!isTop) false
                                    else {
                                        activeDragPointerRoot = null
                                        val targetKey = hoveredDockFolderKey ?: dockFolderBounds.entries.firstOrNull { (_, rect) ->
                                            rect.contains(releasePt)
                                        }?.key
                                        if (targetKey == "__NEW_FOLDER__") {
                                            pendingNewFolderItem = cardItem
                                            showNewSystemFolderDialog = true
                                            hoveredDockFolderKey = null
                                            true
                                        } else if (targetKey != null) {
                                            val target = systemFolderDockTargets.firstOrNull { it.relativeDestFolder == targetKey }
                                            if (target != null) {
                                                val targetCenter = dockFolderBounds[targetKey]?.center ?: releasePt
                                                hoveredDockFolderKey = null
                                                pendingDropAnim = DropIntoFolderAnim(
                                                    item = cardItem,
                                                    startRoot = releasePt,
                                                    targetRoot = targetCenter,
                                                    folder = target
                                                )
                                                true
                                            } else {
                                                hoveredDockFolderKey = null
                                                false
                                            }
                                        } else {
                                            false
                                        }
                                    }
                                },
                                onSwipeThresholdCrossed = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                },
                                onCommitDirection = { dir ->
                                    activeDragX = 0f
                                    activeDragY = 0f
                                    commitSwipeDecision(cardItem, dir)
                                },
                                onInfoClick = { showInfoItem = cardItem },
                                onTapMedia = {
                                    if (isFolderDockPinnedOpen) {
                                        isFolderDockPinnedOpen = false
                                    } else {
                                        fullScreenPreviewItem = cardItem
                                    }
                                },
                                modifier = Modifier.zIndex((CardDeckShuffleSpec.VISIBLE_DECK_DEPTH - stackIdx).toFloat())
                            )
                        }
                    }
                }
            }

            val showSystemFoldersDock =
                topCard != null && (previewDirection == SwipeDirection.DOWN_MOVE_FOLDER || isFolderDockPinnedOpen)

            // 3. BOTTOM SYSTEM FOLDERS DOCK (`103453.jpg`: Device Directories Only) vs STANDARD ACTION BAR
            AnimatedVisibility(
                visible = showSystemFoldersDock,
                enter = slideInVertically { it } + fadeIn(),
                exit = slideOutVertically { it } + fadeOut(),
                modifier = Modifier.zIndex(14f)
            ) {
                BottomSystemFolderDock(
                    folders = systemFolderDockTargets,
                    hoveredKey = hoveredDockFolderKey,
                    isPinnedOpen = isFolderDockPinnedOpen,
                    isDark = isDark,
                    onDockTopPositioned = { topY -> dockTopInRoot = topY },
                    onFolderPositioned = { key, rect -> dockFolderBounds[key] = rect },
                    onNewFolderClick = {
                        pendingNewFolderItem = topCard
                        showNewSystemFolderDialog = true
                    },
                    onFolderClick = { folder ->
                        topCard?.let { card ->
                            performMoveToSystemFolder(card, folder)
                        }
                    },
                    onCloseDock = { isFolderDockPinnedOpen = false }
                )
            }

            if (!showSystemFoldersDock) {
                // 3b. BOTTOM FLOATING DOCK (Share | Interactive 3-Direction Legend Pill | Undo + Filter)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .zIndex(12f)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Bottom-Left: Circular Share Button for Active Card
                    val canShare = topCard != null
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(frostedPillBg)
                            .border(1.dp, frostedBorder, CircleShape)
                            .clickable(enabled = canShare) {
                                topCard?.let { ShareHelper.shareImages(context, listOf(it)) }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = "Share Active Photo",
                            tint = if (canShare) colors.textPrimary else colors.textSecondary.copy(alpha = 0.4f),
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    // Center: Interactive Frosted Liquid Glass 3-Direction Pill (`← Trash` | `↑ Like` | `Keep →`)
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(CircleShape)
                            .background(frostedPillBg)
                            .border(1.dp, frostedBorder, CircleShape)
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        val activeCard = topCard
                        SwipeDirectionPillSegment(
                            label = "← Trash",
                            isActive = previewDirection == SwipeDirection.LEFT_DELETE,
                            activeColor = Color(0xFFEF4444),
                            enabled = activeCard != null && programmaticSwipeRequest == null,
                            onClick = {
                                if (activeCard != null && programmaticSwipeRequest == null) {
                                    programmaticSwipeRequest = activeCard.id to SwipeDirection.LEFT_DELETE
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        SwipeDirectionPillSegment(
                            label = "↑ Like",
                            isActive = previewDirection == SwipeDirection.UP_LIKE,
                            activeColor = Color(0xFFFF3B6B),
                            enabled = activeCard != null && programmaticSwipeRequest == null,
                            onClick = {
                                if (activeCard != null && programmaticSwipeRequest == null) {
                                    programmaticSwipeRequest = activeCard.id to SwipeDirection.UP_LIKE
                                }
                            },
                            modifier = Modifier.weight(0.9f)
                        )
                        SwipeDirectionPillSegment(
                            label = "Keep →",
                            isActive = previewDirection == SwipeDirection.RIGHT_KEEP,
                            activeColor = Color(0xFF10B981),
                            enabled = activeCard != null && programmaticSwipeRequest == null,
                            onClick = {
                                if (activeCard != null && programmaticSwipeRequest == null) {
                                    programmaticSwipeRequest = activeCard.id to SwipeDirection.RIGHT_KEEP
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Bottom-Right: Undo + Filter Quick Action Pills
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val canUndo = undoStack.isNotEmpty()
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(frostedPillBg)
                                .border(1.dp, frostedBorder, CircleShape)
                                .clickable {
                                    if (canUndo) {
                                        performUndoLastSwipe()
                                    } else {
                                        showFilterMediaScreen = true
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Undo,
                                contentDescription = "Undo Last Swipe",
                                tint = if (canUndo) colors.textPrimary else colors.textSecondary.copy(alpha = 0.42f),
                                modifier = Modifier.size(19.dp)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(frostedPillBg)
                                .border(1.dp, frostedBorder, CircleShape)
                                .clickable { showFilterMediaScreen = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Tune,
                                contentDescription = "Batch Filter",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }
        }

        // Floating Compact Drag-to-Folder Preview Overlay (`zIndex(30f)` — ALWAYS above BottomSystemFolderDock)
        val dropAnim = pendingDropAnim
        val floatingItem = dropAnim?.item ?: if (
            previewDirection == SwipeDirection.DOWN_MOVE_FOLDER &&
            activeDragPointerRoot != null &&
            activeDragY > activationPx
        ) {
            topCard
        } else {
            null
        }
        val floatingCenterRoot = if (dropAnim != null) {
            val t = dropAnimProgress.value
            Offset(
                x = dropAnim.startRoot.x + (dropAnim.targetRoot.x - dropAnim.startRoot.x) * t,
                y = dropAnim.startRoot.y + (dropAnim.targetRoot.y - dropAnim.startRoot.y) * t
            )
        } else {
            activeDragPointerRoot
        }
        if (floatingItem != null && floatingCenterRoot != null) {
            val cardW = 76.dp
            val cardH = 96.dp
            val totalOverlayH = 128.dp // badge + spacer + preview thumbnail
            val cardWPx = with(density) { cardW.toPx() }
            val totalOverlayHPx = with(density) { totalOverlayH.toPx() }
            val edgeMarginPx = with(density) { 12.dp.toPx() }
            val dockClearancePx = with(density) { 10.dp.toPx() }
            val localCenter = floatingCenterRoot - rootOriginInRoot
            val downFraction = ((activeDragY - activationPx) / (thresholdPx - activationPx).coerceAtLeast(1f)).coerceIn(0f, 1f)
            val animScale = if (dropAnim != null) {
                (1f - 0.85f * dropAnimProgress.value).coerceIn(0.15f, 1f)
            } else {
                (0.75f + 0.25f * downFraction).coerceIn(0.75f, 1f)
            }
            val animAlpha = if (dropAnim != null) {
                (1f - dropAnimProgress.value).coerceIn(0f, 1f)
            } else {
                ((downFraction - 0.08f) / 0.25f).coerceIn(0f, 1f)
            }
            val hoveredFolderName = hoveredDockFolderKey?.let { key ->
                if (key == "__NEW_FOLDER__") "New Folder"
                else systemFolderDockTargets.firstOrNull { it.relativeDestFolder == key }?.displayName
            }
            val badgeLabel = when {
                dropAnim != null -> "Moved to ${dropAnim.folder.displayName}"
                hoveredFolderName != null -> "Move to $hoveredFolderName"
                else -> "Move to Folder"
            }
            val accentRingColor = if (hoveredDockFolderKey != null || dropAnim != null) {
                Color(0xFFA855F7)
            } else {
                Color.White.copy(alpha = 0.72f)
            }
            val desiredX = localCenter.x - cardWPx * 0.5f
            val clampedX = if (rootWidthPx > cardWPx + edgeMarginPx * 2f) {
                desiredX.coerceIn(edgeMarginPx, rootWidthPx - cardWPx - edgeMarginPx)
            } else {
                desiredX
            }
            // While actively dragging, keep the preview cleanly ABOVE the bottom folder dock so
            // folder icons, labels & counts are never covered or clipped near the bottom edge.
            val desiredY = localCenter.y - totalOverlayHPx - with(density) { 18.dp.toPx() }
            val dockTopLocal = dockTopInRoot?.let { it - rootOriginInRoot.y }
            val overlayY = if (dropAnim == null && dockTopLocal != null) {
                desiredY.coerceAtMost(dockTopLocal - totalOverlayHPx - dockClearancePx)
            } else {
                localCenter.y - totalOverlayHPx * 0.55f
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .zIndex(30f)
                    .offset {
                        IntOffset(
                            x = clampedX.roundToInt(),
                            y = overlayY.roundToInt()
                        )
                    }
                    .graphicsLayer {
                        scaleX = animScale
                        scaleY = animScale
                        alpha = animAlpha
                    }
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isDark) Color(0xEE14141C) else Color(0xF5FFFFFF))
                        .border(1.dp, accentRingColor, CircleShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (isDark) Color.White else Color(0xFF111827),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.5.sp
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                val previewModel = remember(floatingItem.id, floatingItem.uri, floatingItem.vaultFilePath) {
                    floatingItem.vaultFilePath?.let { File(it) } ?: PersistentThumbModel(
                        id = floatingItem.id,
                        uri = floatingItem.uri,
                        filePath = floatingItem.filePath,
                        isHidden = floatingItem.isHidden,
                        vaultFilePath = floatingItem.vaultFilePath,
                        thumbnailPath = floatingItem.thumbnailPath
                    )
                }
                Box(
                    modifier = Modifier
                        .size(width = cardW, height = cardH)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF14141C))
                        .border(1.5.dp, accentRingColor, RoundedCornerShape(16.dp))
                ) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(previewModel)
                            .size(320)
                            .crossfade(false)
                            .build(),
                        imageLoader = AppImageLoader.get(context),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        // Signature Floating Heart Burst Animation triggered on Swipe Up (`Like`)
        HeartBurstOverlay(
            burstToken = heartBurstToken,
            burstOriginInRoot = null,
            isFavorite = true,
            ambientLightEffectEnabled = true,
            onToggleFavoriteFromPill = {},
            showSettledPill = false,
            modifier = Modifier.zIndex(40f)
        )

        GlimpseGlassToastHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 76.dp)
                .zIndex(45f)
        )
    }

    // Create New System Folder & Move Card Dialog (`+ New Folder` in System Folders Dock)
    if (showNewSystemFolderDialog) {
        val targetCard = pendingNewFolderItem ?: topCard
        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = {
                showNewSystemFolderDialog = false
                pendingNewFolderItem = null
                newSystemFolderDraft = ""
            },
            title = {
                Text(
                    text = "New System Folder",
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Creates a folder under Pictures/ and moves the active photo there.",
                        style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
                    )
                    OutlinedTextField(
                        value = newSystemFolderDraft,
                        onValueChange = { newSystemFolderDraft = it },
                        placeholder = { Text("Folder name (e.g., Trip 2026)") },
                        singleLine = true,
                        colors = com.example.photo.ui.components.glimpseGlassTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = newSystemFolderDraft.isNotBlank(),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primaryButtonFill,
                        contentColor = colors.primaryButtonContent
                    ),
                    onClick = {
                        val folderTitle = newSystemFolderDraft.trim()
                        val res = SystemFolderBrowser.createSubfolder(
                            context = context,
                            parentRelativePath = "Pictures",
                            parentSafNode = null,
                            rawFolderName = folderTitle
                        )
                        if (res.success && res.createdNode != null) {
                            val node = res.createdNode
                            sessionCreatedFolderNodes = (sessionCreatedFolderNodes + node)
                                .distinctBy { it.relativePath.lowercase() }
                            folderRefreshToken += 1
                            showNewSystemFolderDialog = false
                            pendingNewFolderItem = null
                            newSystemFolderDraft = ""
                            if (targetCard != null) {
                                performMoveToSystemFolder(
                                    targetCard,
                                    SwipeSystemFolderTarget(
                                        id = "sys_${node.relativePath.lowercase()}",
                                        displayName = node.name,
                                        relativeDestFolder = node.relativePath,
                                        itemCount = 0
                                    )
                                )
                            }
                        } else {
                            Toast.makeText(
                                context,
                                res.errorMessage ?: "Could not create folder",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                ) {
                    Text("Create & Move", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                com.example.photo.ui.components.GlimpseSecondaryDialogButton(
                    text = "Cancel",
                    onClick = {
                        showNewSystemFolderDialog = false
                        pendingNewFolderItem = null
                        newSystemFolderDraft = ""
                    }
                )
            }
        )
    }

    // Single-Tap Full-Screen Zoomable Lightbox Preview (`101415.jpg` & `101413.jpg`)
    val activeLightboxItem = fullScreenPreviewItem
    if (activeLightboxItem != null) {
        QuickSortFullScreenPreview(
            item = activeLightboxItem,
            onDismiss = { fullScreenPreviewItem = null },
            modifier = Modifier.zIndex(50f)
        )
    }

    // Full-Screen `Filter Media` (`101410.jpg`)
    if (showFilterMediaScreen) {
        SwipeFilterMediaScreen(
            allItems = allItems,
            initialSpec = filterSpec,
            hiddenFolderCount = hiddenFolderCount,
            onDismiss = { showFilterMediaScreen = false },
            onApply = { updatedSpec ->
                filterSpec = updatedSpec
                batchEpoch += 1
                showFilterMediaScreen = false
            },
            onOpenHiddenFolders = {
                showFilterMediaScreen = false
                onOpenHiddenFolders()
            }
        )
    }

    // Full-Screen `Delete Queue` (`101411.jpg`)
    if (showDeleteQueueScreen) {
        SwipeDeleteQueueScreen(
            queuedItems = trashQueue.toList(),
            onDismiss = { showDeleteQueueScreen = false },
            onRemoveFromQueue = { removeIds ->
                trashQueue.removeAll { it.id in removeIds }
                sessionReviewedIds.removeAll { it in removeIds }
                undoStack.removeAll { it.item.id in removeIds && it.direction == SwipeDirection.LEFT_DELETE }
                if (trashQueue.isEmpty()) {
                    showDeleteQueueScreen = false
                }
            },
            onConfirmDelete = { selectedIdsToTrash ->
                if (selectedIdsToTrash.isNotEmpty()) {
                    onMoveBatchToRecycleBin(selectedIdsToTrash)
                }
            },
            onOpenRecycleBin = {
                showDeleteQueueScreen = false
                onOpenRecycleBin()
            },
            onOpenSettings = {
                showDeleteQueueScreen = false
                onOpenSettings()
            }
        )
    }

    // Quick Card Info Modal
    val activeInfo = showInfoItem
    if (activeInfo != null) {
        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = { showInfoItem = null },
            title = {
                Text(
                    text = activeInfo.filename.ifBlank { "Photo Info" },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val dateText = SwipeOrganizerEngine.formatIsoDayKey(activeInfo.dateAdded)
                    Text("Date: $dateText", style = MaterialTheme.typography.bodyMedium)
                    if (activeInfo.width > 0 && activeInfo.height > 0) {
                        Text(
                            "Resolution: ${activeInfo.width} × ${activeInfo.height}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    if (!activeInfo.bucketName.isNullOrBlank()) {
                        Text("Folder: ${activeInfo.bucketName}", style = MaterialTheme.typography.bodyMedium)
                    }
                    if (activeInfo.filePath.isNotBlank()) {
                        Text(
                            text = activeInfo.filePath,
                            style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showInfoItem = null
                        if (activeInfo.isVideo && onOpenVideo != null) {
                            onOpenVideo(activeInfo)
                        } else {
                            onOpenInViewer(activeInfo.id)
                        }
                    }
                ) {
                    Text(if (activeInfo.isVideo) "Play Video" else "Open Viewer")
                }
            },
            dismissButton = {
                TextButton(onClick = { showInfoItem = null }) {
                    Text("Close")
                }
            }
        )
    }

    // Exit Confirmation when Deletions Are Queued
    if (showExitWithTrashDialog) {
        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = { showExitWithTrashDialog = false },
            title = { Text("Queued Deletions (${trashQueue.size})") },
            text = {
                Text("You have ${trashQueue.size} photo(s) queued for Recycle Bin. Move them now before exiting?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        val ids = trashQueue.map { it.id }.toSet()
                        showExitWithTrashDialog = false
                        trashQueue.clear()
                        if (ids.isNotEmpty()) {
                            onMoveBatchToRecycleBin(ids)
                        }
                        onBackClick()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) {
                    Text("Move & Exit", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showExitWithTrashDialog = false
                        onBackClick()
                    }
                ) {
                    Text("Discard Queue")
                }
            }
        )
    }
}


@Composable
private fun SwipeDirectionPillSegment(
    label: String,
    isActive: Boolean,
    activeColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val segBg = if (isActive) activeColor.copy(alpha = 0.24f) else Color.Transparent
    val segText = if (isActive) activeColor else colors.textSecondary
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(segBg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                color = segText,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                fontSize = 11.sp
            ),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip
        )
    }
}

@Composable
private fun BottomSystemFolderDock(
    folders: List<SwipeSystemFolderTarget>,
    hoveredKey: String?,
    isPinnedOpen: Boolean,
    isDark: Boolean,
    onDockTopPositioned: (Float) -> Unit,
    onFolderPositioned: (String, Rect) -> Unit,
    onNewFolderClick: () -> Unit,
    onFolderClick: (SwipeSystemFolderTarget) -> Unit,
    onCloseDock: () -> Unit
) {
    val colors = LocalAppColors.current
    val dockBg = if (isDark) Color(0xEB12141B) else Color(0xF8FFFFFF)
    val dockBorder = if (isDark) Color.White.copy(alpha = 0.16f) else Color(0x1F000000)
    val goldAccent = Color(0xFFF59E0B)
    val activeHighlight = Color(0xFF38BDF8)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    onDockTopPositioned(coords.positionInRoot().y)
                }
            }
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(dockBg)
            .border(1.dp, dockBorder, RoundedCornerShape(24.dp))
            .padding(top = 10.dp, bottom = 10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Move to System Folder",
                style = MaterialTheme.typography.labelMedium.copy(
                    color = colors.textSecondary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.5.sp
                )
            )
            if (isPinnedOpen) {
                Text(
                    text = "Done",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = activeHighlight,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    ),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { onCloseDock() }
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Item #1 (Pinned Left): `+ New Folder`
            item(key = "sys_new_folder") {
                val isHovered = hoveredKey == "__NEW_FOLDER__"
                val purpleGlow = Color(0xFFA855F7)
                val scale by animateFloatAsState(
                    targetValue = if (isHovered) 1.22f else 1f,
                    animationSpec = spring(
                        dampingRatio = 0.65f,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "newFolderDockScale"
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .zIndex(if (isHovered) 2f else 0f)
                        .width(68.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .onGloballyPositioned { coords ->
                            if (coords.isAttached) {
                                onFolderPositioned("__NEW_FOLDER__", coords.boundsInRoot())
                            }
                        }
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onNewFolderClick() }
                        .padding(vertical = 6.dp, horizontal = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isHovered) Color.White else colors.surfaceElevated)
                            .border(
                                width = if (isHovered) 3.dp else 1.dp,
                                color = if (isHovered) purpleGlow else dockBorder,
                                shape = RoundedCornerShape(14.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CreateNewFolder,
                            contentDescription = "New Folder",
                            tint = purpleGlow,
                            modifier = Modifier.size(if (isHovered) 24.dp else 21.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(5.dp))
                    Text(
                        text = "New Folder",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (isHovered) purpleGlow else colors.textPrimary,
                            fontWeight = if (isHovered) FontWeight.Bold else FontWeight.SemiBold,
                            fontSize = 11.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Create",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = colors.textSecondary,
                            fontSize = 10.sp
                        ),
                        maxLines = 1
                    )
                }
            }

            // Device System Folders ONLY (`Camera`, `Screenshots`, `WhatsApp`, `Pictures`, etc.)
            items(folders, key = { it.id }) { folder ->
                val isHovered = hoveredKey == folder.relativeDestFolder
                val purpleGlow = Color(0xFFA855F7)
                val scale by animateFloatAsState(
                    targetValue = if (isHovered) 1.22f else 1f,
                    animationSpec = spring(
                        dampingRatio = 0.65f,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "folderDockScale"
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .zIndex(if (isHovered) 2f else 0f)
                        .width(68.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .onGloballyPositioned { coords ->
                            if (coords.isAttached) {
                                onFolderPositioned(folder.relativeDestFolder, coords.boundsInRoot())
                            }
                        }
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onFolderClick(folder) }
                        .padding(vertical = 6.dp, horizontal = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isHovered) Color.White else colors.surfaceElevated)
                            .border(
                                width = if (isHovered) 3.dp else 1.dp,
                                color = if (isHovered) purpleGlow else dockBorder,
                                shape = RoundedCornerShape(14.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Folder,
                            contentDescription = folder.displayName,
                            tint = if (isHovered) purpleGlow else goldAccent,
                            modifier = Modifier.size(if (isHovered) 24.dp else 21.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(5.dp))
                    Text(
                        text = folder.displayName,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (isHovered) purpleGlow else colors.textPrimary,
                            fontWeight = if (isHovered) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 11.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = if (folder.itemCount > 0) "${folder.itemCount}" else "Folder",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = colors.textSecondary,
                            fontSize = 10.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun SwipeEdgeGlowOverlay(
    direction: SwipeDirection?,
    intensity: Float
) {
    if (direction == null || intensity <= 0.02f) return
    val clamped = intensity.coerceIn(0f, 1f)
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val glowAlpha = 0.42f * clamped
        when (direction) {
            SwipeDirection.RIGHT_KEEP -> {
                val color = Color(0xFF10B981)
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, color.copy(alpha = glowAlpha)),
                        startX = w * 0.65f,
                        endX = w
                    )
                )
            }
            SwipeDirection.LEFT_DELETE -> {
                val color = Color(0xFFEF4444)
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(color.copy(alpha = glowAlpha), Color.Transparent),
                        startX = 0f,
                        endX = w * 0.35f
                    )
                )
            }
            SwipeDirection.UP_LIKE -> {
                val color = Color(0xFFFF3B6B)
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(color.copy(alpha = glowAlpha), Color.Transparent),
                        startY = 0f,
                        endY = h * 0.28f
                    )
                )
            }
            SwipeDirection.DOWN_MOVE_FOLDER -> {
                val color = Color(0xFF38BDF8)
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.Transparent, color.copy(alpha = glowAlpha)),
                        startY = h * 0.72f,
                        endY = h
                    )
                )
            }
        }
    }
}

@Composable
private fun SwipeBatchCompleteCard(
    likedCount: Int,
    keptCount: Int,
    movedCount: Int,
    trashCount: Int,
    remainingPoolCount: Int,
    isDark: Boolean,
    onLoadNextBatch: () -> Unit,
    onChangeFilter: () -> Unit,
    onOpenTrashQueue: () -> Unit
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(26.dp)
    val fill = if (isDark) Color(0xFF101218) else Color(0xFFFFFFFF)
    val border = if (isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.10f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(fill)
            .border(1.dp, border, shape)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            imageVector = Icons.Outlined.CheckCircle,
            contentDescription = null,
            tint = Color(0xFF22C55E),
            modifier = Modifier.size(44.dp)
        )
        Text(
            text = if (remainingPoolCount > 0) "Batch Complete!" else "All Caught Up!",
            style = MaterialTheme.typography.headlineSmall.copy(
                color = colors.textPrimary,
                fontWeight = FontWeight.Bold
            )
        )
        Text(
            text = "$likedCount liked  •  $keptCount kept  •  $movedCount moved  •  $trashCount trash",
            style = MaterialTheme.typography.bodyMedium.copy(color = colors.textSecondary),
            textAlign = TextAlign.Center
        )

        if (trashCount > 0) {
            Button(
                onClick = onOpenTrashQueue,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Review & Empty Trash ($trashCount)", color = Color.White)
            }
        }

        if (remainingPoolCount > 0) {
            Button(
                onClick = onLoadNextBatch,
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Load Next ${remainingPoolCount.coerceAtMost(25)} Photos")
            }
        }

        OutlinedButton(
            onClick = onChangeFilter,
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Switch Filter Media")
        }
    }
}
