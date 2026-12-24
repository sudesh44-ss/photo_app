package com.example.photo.ui.screens.collections

import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.GifBox
import androidx.compose.material.icons.rounded.StickyNote2

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.example.photo.data.DeviceFolderBucket
import com.example.photo.data.DocumentGroup
import com.example.photo.data.MomentHighlight
import com.example.photo.data.PersonCluster
import com.example.photo.data.PinnedItem
import com.example.photo.data.PinnedItemType
import com.example.photo.data.PlaceCluster
import com.example.photo.data.UserPreferencesRepository
import com.example.photo.data.VideoFolderBucket
import com.example.photo.data.VideoMediaItem
import com.example.photo.data.mergeFilteredReorderIntoAllClusters
import com.example.photo.data.reorderPersonClustersWithinSection
import com.example.photo.data.sortPersonClusters
import com.example.photo.engine.db.dao.VideoProgressEntity
import com.example.photo.model.CollectionItem
import com.example.photo.model.FolderSortOrder
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.components.CollectionCard
import com.example.photo.ui.components.ConfirmationDialog
import com.example.photo.ui.components.CreateAlbumWithPickerDialog
import com.example.photo.ui.components.CreateNewAction
import com.example.photo.ui.components.CreateNewSheet
import com.example.photo.ui.components.CustomizeCollectionsSheet
import com.example.photo.ui.components.FolderOption
import com.example.photo.ui.components.FolderSelectionToolbar
import com.example.photo.ui.components.FolderSortSheet
import com.example.photo.ui.components.GooglePhotosImportProgressPill
import com.example.photo.ui.components.MergeFoldersDialog
import com.example.photo.ui.components.resolvePinnedIcon
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.ui.theme.PastelCoralRose
import com.example.photo.ui.theme.PastelMintEmerald
import com.example.photo.ui.theme.PastelSkyCyan
import com.example.photo.ui.theme.PastelLavenderViolet
import com.example.photo.ui.theme.PastelWarmAmber
import com.example.photo.util.AppImageLoader
import com.example.photo.util.PersistentThumbModel
import kotlinx.coroutines.launch

/**
 * AMOLED Liquid Glass Collections Hub:
 * Vertically scrollable hub of 9 horizontal side-by-side (LazyRow) carousels:
 * Smart Collections, Albums, People, Places, Documents, Videos, Moments, Archive & Locked,
 * and Device Folders.
 */
@Composable
fun CollectionsScreen(
    collections: List<CollectionItem>,
    deletedCount: Int = 0,
    duplicateCount: Int = 0,
    similarCount: Int = 0,
    oldImagesCount: Int = 0,
    largeImagesCount: Int = 0,
    largeImagesTotalBytes: Long = 0L,
    failedCount: Int = 0,
    allActiveItems: List<ScreenshotItem> = emptyList(),
    personClusters: List<PersonCluster> = emptyList(),
    isScanningFaces: Boolean = false,
    placeClusters: List<PlaceCluster> = emptyList(),
    documentGroups: List<DocumentGroup> = emptyList(),
    videos: List<VideoMediaItem> = emptyList(),
    videoFolders: List<VideoFolderBucket> = emptyList(),
    videoProgressMap: Map<String, VideoProgressEntity> = emptyMap(),
    googlePhotosImportMessage: String? = null,
    hasVideoPermission: Boolean = true,
    moments: List<MomentHighlight> = emptyList(),
    hiddenCount: Int = 0,
    archivedCount: Int = 0,
    deviceFolders: List<DeviceFolderBucket> = emptyList(),
    onCollectionClick: (CollectionItem) -> Unit,
    onNavigateToRecycleBin: () -> Unit = {},
    onNavigateToDuplicates: () -> Unit = {},
    onNavigateToSimilarPhotos: () -> Unit = {},
    onNavigateToOldImages: () -> Unit = {},
    onNavigateToCompressPhotos: () -> Unit = {},
    onNavigateToFailed: () -> Unit = {},
    onNavigateToBlurryPhotos: () -> Unit = {},
    blurryCount: Int = 0,
    onNavigateToLargeVideos: () -> Unit = {},
    largeVideosCount: Int = 0,
    largeVideosTotalBytes: Long = 0L,
    onNavigateToSavedNotes: () -> Unit = {},
    savedNotesCount: Int = 0,
    onNavigateToGifs: () -> Unit = {},
    gifsCount: Int = 0,
    onCreateCollection: (String, String) -> Unit,
    onCreateCollectionWithItems: (String, String, Set<Long>) -> Unit = { name, desc, _ ->
        onCreateCollection(name, desc)
    },
    onCreateNewAction: (CreateNewAction) -> Unit = {},
    onRenameCollection: (String, String, String?) -> Unit,
    onDeleteCollection: (String) -> Unit,
    onHideCollection: (String, Boolean) -> Unit = { _, _ -> },
    onHideCollections: ((Set<String>, Boolean) -> Unit)? = null,
    onMergeCollections: ((Set<String>, String) -> Unit)? = null,
    onMergeCollectionsToNew: ((Set<String>, String) -> Unit)? = null,
    onSelectionModeChange: (Boolean) -> Unit = {},
    onRefreshHubMedia: () -> Unit = {},
    onSeeAllSection: (String) -> Unit = {},
    onPersonClick: (PersonCluster) -> Unit = {},
    onReorderPeople: (List<Long>) -> Unit = {},
    onPlaceClick: (PlaceCluster) -> Unit = {},
    onDocumentClick: (DocumentGroup) -> Unit = {},
    onVideoClick: (VideoMediaItem) -> Unit = {},
    onVideoFolderClick: (VideoFolderBucket) -> Unit = {},
    onRequestVideoPermission: () -> Unit = {},
    onMomentClick: (MomentHighlight) -> Unit = {},
    onOpenLocked: () -> Unit = {},
    onOpenArchive: () -> Unit = {},
    onOpenQuickSort: () -> Unit = {},
    onDeviceFolderClick: (DeviceFolderBucket) -> Unit = {},
    pinnedItems: List<PinnedItem> = UserPreferencesRepository.defaultPinnedItems(),
    onPinItem: (PinnedItem) -> Unit = {},
    onUnpinItem: (String) -> Unit = {},
    onReorderPinnedItems: (Int, Int) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    var selectedFolderIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    val isSelectionMode = selectedFolderIds.isNotEmpty()
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(Unit) {
        onRefreshHubMedia()
    }
    LaunchedEffect(isSelectionMode) {
        onSelectionModeChange(isSelectionMode)
    }
    DisposableEffect(Unit) {
        onDispose { onSelectionModeChange(false) }
    }

    BackHandler(enabled = isSelectionMode) {
        selectedFolderIds = emptySet()
    }

    var showCreateDialog by remember { mutableStateOf(false) }
    var showCreateNewSheet by remember { mutableStateOf(false) }
    var showMergeDialog by remember { mutableStateOf(false) }
    var showDeleteBatchConfirm by remember { mutableStateOf(false) }
    var showPeopleInfoDialog by remember { mutableStateOf(false) }
    var collectionToRename by remember { mutableStateOf<CollectionItem?>(null) }
    var collectionToDelete by remember { mutableStateOf<CollectionItem?>(null) }
    var activeMenuCollectionId by remember { mutableStateOf<String?>(null) }
    var sortOrder by rememberSaveable { mutableStateOf(FolderSortOrder.DEFAULT) }
    var showSortSheet by remember { mutableStateOf(false) }
    var showCustomizeSheet by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var horizontalPeopleOrder by remember { mutableStateOf(personClusters.take(15)) }
    var draggedHorizontalPersonId by remember { mutableStateOf<Long?>(null) }
    var horizontalDragOffsetX by remember { mutableStateOf(0f) }
    var pendingHorizontalPeopleIds by remember { mutableStateOf<List<Long>?>(null) }
    val horizontalPeopleBounds = remember { mutableStateMapOf<Long, Rect>() }

    LaunchedEffect(pendingHorizontalPeopleIds) {
        if (pendingHorizontalPeopleIds != null) {
            kotlinx.coroutines.delay(1500L)
            pendingHorizontalPeopleIds = null
        }
    }
    LaunchedEffect(personClusters, draggedHorizontalPersonId, pendingHorizontalPeopleIds) {
        if (draggedHorizontalPersonId != null) return@LaunchedEffect
        val latest = personClusters.take(15)
        val pending = pendingHorizontalPeopleIds
        if (pending != null) {
            if (latest.map { it.personId } == pending) {
                pendingHorizontalPeopleIds = null
                horizontalPeopleOrder = latest
            }
        } else {
            horizontalPeopleOrder = latest
        }
    }

    val autoCollections = remember(collections) {
        collections.filter { it.isAuto && !it.isHidden }
    }
    val userCollections = remember(collections, allActiveItems, sortOrder) {
        val nonHidden = collections.filter { (!it.isAuto || it.isSavedCollection || it.id == "col_saved") && !it.isHidden }
        fun effectiveCount(col: CollectionItem): Int {
            val matched = allActiveItems.count { col.id in it.collectionIds }
            return if (matched > 0) matched else col.imageCount
        }
        when (sortOrder) {
            FolderSortOrder.DEFAULT -> {
                val (newFolders, otherFolders) = nonHidden.partition { it.isNew }
                val sortedNew = newFolders.sortedByDescending { it.createdAt }
                val sortedOthers = otherFolders.sortedWith(
                    compareByDescending<CollectionItem> { it.isPinned }
                        .thenByDescending { effectiveCount(it) }
                        .thenBy { it.name.lowercase() }
                )
                sortedNew + sortedOthers
            }
            FolderSortOrder.NEWEST_FIRST -> nonHidden.sortedByDescending { it.createdAt }
            FolderSortOrder.MOST_ITEMS -> nonHidden.sortedWith(
                compareByDescending<CollectionItem> { effectiveCount(it) }.thenBy { it.name.lowercase() }
            )
            FolderSortOrder.NAME_ASC -> nonHidden.sortedBy { it.name.lowercase() }
            FolderSortOrder.NAME_DESC -> nonHidden.sortedByDescending { it.name.lowercase() }
        }
    }

    val colors = LocalAppColors.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.lg, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Collections",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 22.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Smart groups, albums & device folders",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            color = colors.textSecondary
                        )
                    )
                }

                IconButton(onClick = { showCustomizeSheet = true }) {
                    Icon(
                        imageVector = AppIcons.Sort,
                        contentDescription = "Customize Collections",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    top = AppSpacing.xs,
                    bottom = if (isSelectionMode) 164.dp else 104.dp
                ),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (pinnedItems.isNotEmpty()) {
                    item(key = "section_pinned") {
                        Column {
                            CarouselSectionHeader(
                                title = "Pinned",
                                actionText = "Customize",
                                onSeeAll = { showCustomizeSheet = true }
                            )
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = AppSpacing.lg),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(pinnedItems, key = { it.id }) { pinned ->
                                    val resolvedCount = remember(
                                        pinned.id,
                                        collections,
                                        deletedCount,
                                        duplicateCount,
                                        similarCount,
                                        oldImagesCount,
                                        largeImagesCount,
                                        failedCount,
                                        deviceFolders,
                                        personClusters,
                                        placeClusters,
                                        documentGroups,
                                        videos,
                                        moments,
                                        archivedCount,
                                        hiddenCount
                                    ) {
                                        resolvePinnedCount(
                                            pinned = pinned,
                                            collections = collections,
                                            deletedCount = deletedCount,
                                            duplicateCount = duplicateCount,
                                            similarCount = similarCount,
                                            oldImagesCount = oldImagesCount,
                                            largeImagesCount = largeImagesCount,
                                            failedCount = failedCount,
                                            deviceFolders = deviceFolders,
                                            people = personClusters,
                                            places = placeClusters,
                                            documents = documentGroups,
                                            videoCount = videos.size,
                                            momentCount = moments.size,
                                            archivedCount = archivedCount,
                                            hiddenCount = hiddenCount
                                        )
                                    }
                                    PinnedQuickAccessChip(
                                        item = pinned,
                                        count = resolvedCount,
                                        onClick = {
                                            openPinnedTarget(
                                                pinned = pinned,
                                                collections = collections,
                                                deviceFolders = deviceFolders,
                                                people = personClusters,
                                                places = placeClusters,
                                                documents = documentGroups,
                                                onCollectionClick = onCollectionClick,
                                                onNavigateToRecycleBin = onNavigateToRecycleBin,
                                                onNavigateToDuplicates = onNavigateToDuplicates,
                                                onNavigateToSimilarPhotos = onNavigateToSimilarPhotos,
                                                onNavigateToOldImages = onNavigateToOldImages,
                                                onNavigateToCompressPhotos = onNavigateToCompressPhotos,
                                                onNavigateToFailed = onNavigateToFailed,
                                                onDeviceFolderClick = onDeviceFolderClick,
                                                onPersonClick = onPersonClick,
                                                onPlaceClick = onPlaceClick,
                                                onDocumentClick = onDocumentClick,
                                                onSeeAllSection = onSeeAllSection,
                                                onOpenLocked = onOpenLocked,
                                                onOpenArchive = onOpenArchive
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. On this device (Real MediaStore internal storage folders — 136.dp squircle cards)
                item(key = "section_device_folders") {
                    Column {
                        CarouselSectionHeader(
                            title = "On this device",
                            onSeeAll = { onSeeAllSection("device_folders") }
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = AppSpacing.lg),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (deviceFolders.isEmpty()) {
                                item(key = "folders_empty") {
                                    HubEmptyHintCard(
                                        icon = AppIcons.Folder,
                                        title = "No device folders",
                                        subtitle = "Storage buckets appear here",
                                        modifier = Modifier.width(180.dp)
                                    )
                                }
                            } else {
                                items(deviceFolders.take(12), key = { it.bucketId }) { folder ->
                                    DeviceFolderCard(
                                        folder = folder,
                                        onClick = { onDeviceFolderClick(folder) },
                                        modifier = Modifier.size(136.dp)
                                    )
                                }
                                item(key = "folders_view_all") {
                                    ViewAllEndCapCard(
                                        label = "View all",
                                        onClick = { onSeeAllSection("device_folders") },
                                        modifier = Modifier.size(136.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 4. People (On-Device Face Clusters, 96.dp circular avatars + View all circle)
                item(key = "section_people") {
                    val badgeClockMillis = rememberPeopleBadgeClockMillis()
                    Column {
                        CarouselSectionHeader(
                            title = "People",
                            statusBadge = if (isScanningFaces) "Scanning faces..." else null,
                            onSeeAll = { onSeeAllSection("people") }
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = AppSpacing.lg),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (personClusters.isEmpty()) {
                                item(key = "people_placeholder_add") {
                                    PeoplePlaceholderCard(
                                        label = "Add name",
                                        subtitle = if (isScanningFaces) "Scanning faces..." else "Detecting faces...",
                                        onClick = { showPeopleInfoDialog = true }
                                    )
                                }
                            } else {
                                val rowSlopPx = with(density) { 10.dp.toPx() }
                                items(horizontalPeopleOrder, key = { it.personId }) { person ->
                                    val isDragged = draggedHorizontalPersonId == person.personId
                                    val dragScale by animateFloatAsState(
                                        targetValue = if (isDragged) 1.08f else 1f,
                                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                        label = "horizontalPersonDragScale"
                                    )
                                    PersonClusterCard(
                                        person = person,
                                        badgeClockMillis = badgeClockMillis,
                                        onClick = { onPersonClick(person) },
                                        modifier = Modifier
                                            .then(
                                                if (isDragged) Modifier else Modifier.animateItem(
                                                    placementSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                                )
                                            )
                                            .zIndex(if (isDragged) 10f else 0f)
                                            .onGloballyPositioned { coords ->
                                                horizontalPeopleBounds[person.personId] = coords.boundsInRoot()
                                            }
                                            .graphicsLayer {
                                                if (isDragged) {
                                                    translationX = horizontalDragOffsetX
                                                }
                                                scaleX = dragScale
                                                scaleY = dragScale
                                            }
                                            .pointerInput(person.personId) {
                                                detectDragGesturesAfterLongPress(
                                                    onDragStart = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        pendingHorizontalPeopleIds = null
                                                        draggedHorizontalPersonId = person.personId
                                                        horizontalDragOffsetX = 0f
                                                    },
                                                    onDrag = { change, dragAmount ->
                                                        change.consume()
                                                        horizontalDragOffsetX += dragAmount.x
                                                        val curIdx = horizontalPeopleOrder.indexOfFirst {
                                                            it.personId == person.personId
                                                        }
                                                        val selfRect = horizontalPeopleBounds[person.personId]
                                                        if (curIdx >= 0 && selfRect != null && horizontalPeopleOrder.size > 1) {
                                                            val pointerX = selfRect.center.x + horizontalDragOffsetX
                                                            var hitIdx = -1
                                                            for (idx in horizontalPeopleOrder.indices) {
                                                                if (idx == curIdx) continue
                                                                val cand = horizontalPeopleOrder[idx]
                                                                if (cand.isNamed != person.isNamed) continue
                                                                val candRect = horizontalPeopleBounds[cand.personId] ?: continue
                                                                if (pointerX in (candRect.left - rowSlopPx)..(candRect.right + rowSlopPx)) {
                                                                    hitIdx = idx
                                                                    break
                                                                }
                                                            }
                                                            if (hitIdx >= 0 && hitIdx != curIdx) {
                                                                val targetRect = horizontalPeopleBounds[horizontalPeopleOrder[hitIdx].personId]
                                                                horizontalPeopleOrder = reorderPersonClustersWithinSection(
                                                                    clusters = horizontalPeopleOrder,
                                                                    fromIndex = curIdx,
                                                                    toIndex = hitIdx
                                                                )
                                                                if (targetRect != null) {
                                                                    horizontalDragOffsetX += (selfRect.center.x - targetRect.center.x)
                                                                }
                                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            }
                                                        }
                                                    },
                                                    onDragEnd = {
                                                        horizontalDragOffsetX = 0f
                                                        val subsetIds = horizontalPeopleOrder.map { it.personId }
                                                        val fullOrderedIds = mergeFilteredReorderIntoAllClusters(
                                                            allSortedClusters = sortPersonClusters(personClusters),
                                                            reorderedSubset = horizontalPeopleOrder
                                                        )
                                                        pendingHorizontalPeopleIds = subsetIds
                                                        draggedHorizontalPersonId = null
                                                        if (fullOrderedIds.isNotEmpty()) {
                                                            onReorderPeople(fullOrderedIds)
                                                        }
                                                    },
                                                    onDragCancel = {
                                                        draggedHorizontalPersonId = null
                                                        horizontalDragOffsetX = 0f
                                                    }
                                                )
                                            }
                                    )
                                }
                                item(key = "people_view_all") {
                                    ViewAllEndCapCard(
                                        label = "View all",
                                        isCircular = true,
                                        onClick = { onSeeAllSection("people") },
                                        modifier = Modifier.size(88.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 7. Videos (Strictly Video Folders side-by-side, 148.dp × 148.dp cards)
                item(key = "section_videos") {
                    val effectiveVideoFolders = remember(videoFolders, videos) {
                        if (videoFolders.isNotEmpty()) videoFolders
                        else com.example.photo.data.MediaBucketRepository.groupVideosByFolder(videos)
                    }
                    Column {
                        CarouselSectionHeader(
                            title = "Videos",
                            onSeeAll = { onSeeAllSection("videos") }
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = AppSpacing.lg),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (!hasVideoPermission) {
                                item(key = "videos_perm_prompt") {
                                    HubActionHintCard(
                                        icon = AppIcons.VideoPlay,
                                        title = "Allow Video Access",
                                        subtitle = "Tap to load video folders",
                                        onClick = onRequestVideoPermission,
                                        modifier = Modifier.width(180.dp)
                                    )
                                }
                            } else if (effectiveVideoFolders.isEmpty()) {
                                item(key = "videos_empty") {
                                    HubEmptyHintCard(
                                        icon = AppIcons.VideoPlay,
                                        title = "No videos yet",
                                        subtitle = "Video folders appear here",
                                        modifier = Modifier.width(180.dp)
                                    )
                                }
                            } else {
                                items(effectiveVideoFolders.take(15), key = { it.bucketId }) { folder ->
                                    VideoFolderGlassCard(
                                        folder = folder,
                                        watchProgressFraction = VideoProgressEntity.watchFraction(
                                            videoProgressMap[folder.latestVideo.uri.toString()]
                                        ),
                                        onClick = { onVideoFolderClick(folder) },
                                        modifier = Modifier.size(148.dp)
                                    )
                                }
                                item(key = "videos_view_all") {
                                    ViewAllEndCapCard(
                                        label = "View all",
                                        onClick = { onSeeAllSection("videos") },
                                        modifier = Modifier.size(148.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. Albums / My Collections (Horizontal Row, 136.dp cards)
                item(key = "section_albums") {
                    val recentAlbums = remember(collections, allActiveItems) {
                        collections
                            .filter { !it.isHidden }
                            .sortedByDescending { col ->
                                val latestMedia = allActiveItems
                                    .asSequence()
                                    .filter { col.id in it.collectionIds }
                                    .maxOfOrNull { it.dateAdded } ?: 0L
                                maxOf(col.createdAt, latestMedia)
                            }
                            .take(5)
                    }
                    Column {
                        CarouselSectionHeader(
                            title = "Albums",
                            onSeeAll = { onSeeAllSection("albums") }
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = AppSpacing.lg),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item(key = "new_album_action") {
                                NewAlbumActionCard(
                                    onClick = { showCreateDialog = true },
                                    modifier = Modifier.size(136.dp)
                                )
                            }
                            items(recentAlbums, key = { it.id }) { collection ->
                                val isSelected = collection.id in selectedFolderIds
                                val albumItems = remember(allActiveItems, collection.id) {
                                    allActiveItems
                                        .filter { collection.id in it.collectionIds }
                                        .sortedByDescending { it.dateAdded }
                                }
                                val explicitCover = remember(collection.coverScreenshotId, albumItems) {
                                    collection.coverScreenshotId?.let { covId -> albumItems.find { it.id == covId } }
                                }
                                val coverItem = explicitCover ?: albumItems.firstOrNull()
                                val liveCount = if (albumItems.isNotEmpty()) albumItems.size else collection.imageCount

                                AlbumCarouselCoverCard(
                                    collection = collection,
                                    coverItem = coverItem,
                                    liveCount = liveCount,
                                    isSelected = isSelected,
                                    isSelectionMode = isSelectionMode,
                                    onClick = {
                                        if (isSelectionMode) {
                                            selectedFolderIds = if (isSelected) {
                                                selectedFolderIds - collection.id
                                            } else {
                                                selectedFolderIds + collection.id
                                            }
                                        } else {
                                            onCollectionClick(collection)
                                        }
                                    },
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        selectedFolderIds = if (isSelected) {
                                            selectedFolderIds - collection.id
                                        } else {
                                            selectedFolderIds + collection.id
                                        }
                                    },
                                    onMenuClick = { activeMenuCollectionId = collection.id },
                                    menuExpanded = activeMenuCollectionId == collection.id,
                                    onDismissMenu = { activeMenuCollectionId = null },
                                    menuContent = {
                                        DropdownMenuItem(
                                            text = { Text("Rename", color = colors.textPrimary) },
                                            onClick = {
                                                activeMenuCollectionId = null
                                                collectionToRename = collection
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Hide", color = colors.textPrimary) },
                                            onClick = {
                                                activeMenuCollectionId = null
                                                onHideCollection(collection.id, true)
                                                scope.launch {
                                                    val result = snackbarHostState.showSnackbar(
                                                        message = "Folder moved to Hidden Folders",
                                                        actionLabel = "Undo",
                                                        duration = SnackbarDuration.Short
                                                    )
                                                    if (result == SnackbarResult.ActionPerformed) {
                                                        onHideCollection(collection.id, false)
                                                    }
                                                }
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Delete Collection", color = Color(0xFFF87171)) },
                                            onClick = {
                                                activeMenuCollectionId = null
                                                collectionToDelete = collection
                                            }
                                        )
                                    },
                                    modifier = Modifier.size(136.dp)
                                )
                            }
                            if (collections.any { !it.isHidden }) {
                                item(key = "albums_view_all") {
                                    ViewAllEndCapCard(
                                        label = "View all",
                                        onClick = { onSeeAllSection("albums") },
                                        modifier = Modifier.size(136.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 8. Moments & Wardrobe / Objects (Curated highlights & AI-detected visual categories)
                item(key = "section_moments") {
                    Column {
                        CarouselSectionHeader(
                            title = "Moments",
                            onSeeAll = { onSeeAllSection("moments") }
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = AppSpacing.lg),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (moments.isEmpty()) {
                                item(key = "moments_empty") {
                                    HubEmptyHintCard(
                                        icon = AppIcons.Sparkles,
                                        title = "No highlights yet",
                                        subtitle = "Curated memories appear here",
                                        modifier = Modifier.width(180.dp)
                                    )
                                }
                            } else {
                                items(moments, key = { it.id }) { moment ->
                                    MomentHighlightCard(
                                        moment = moment,
                                        onClick = { onMomentClick(moment) },
                                        modifier = Modifier.width(168.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 6. Documents (Smart Document & Receipt Hub, 136.dp cards)
                item(key = "section_documents") {
                    Column {
                        CarouselSectionHeader(
                            title = "Documents",
                            onSeeAll = { onSeeAllSection("documents") }
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = AppSpacing.lg),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(documentGroups, key = { it.id }) { group ->
                                DocumentCategoryCard(
                                    group = group,
                                    onClick = { onDocumentClick(group) },
                                    modifier = Modifier.width(136.dp)
                                )
                            }
                        }
                    }
                }

                // 1. Smart Collections (Horizontal Row, 168.dp cards)
                item(key = "section_smart") {
                    Column {
                        CarouselSectionHeader(
                            title = "Smart Collections",
                            onSeeAll = { onSeeAllSection("smart") }
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = AppSpacing.lg),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(autoCollections, key = { it.id }) { collection ->
                                CollectionCard(
                                    collection = collection,
                                    onClick = { onCollectionClick(collection) },
                                    modifier = Modifier.width(168.dp)
                                )
                            }
                            item(key = "col_recycle_bin") {
                                SmartSystemCollectionCard(
                                    title = "Recycle Bin",
                                    subtitle = "Deleted screenshots",
                                    itemCount = deletedCount,
                                    icon = AppIcons.Trash,
                                    accentColor = PastelCoralRose,
                                    lightIconTint = Color(0xFFE11D48),
                                    onClick = onNavigateToRecycleBin,
                                    modifier = Modifier.width(168.dp)
                                )
                            }
                            item(key = "col_duplicates") {
                                SmartSystemCollectionCard(
                                    title = "Duplicates",
                                    subtitle = "Duplicate screenshots",
                                    itemCount = duplicateCount,
                                    icon = AppIcons.Copy,
                                    accentColor = PastelWarmAmber,
                                    lightIconTint = Color(0xFFD97706),
                                    onClick = onNavigateToDuplicates,
                                    modifier = Modifier.width(168.dp)
                                )
                            }
                            item(key = "col_similar_photos") {
                                SmartSystemCollectionCard(
                                    title = "Similar Photos",
                                    subtitle = "Visually similar shots",
                                    itemCount = similarCount,
                                    icon = AppIcons.Sparkles,
                                    accentColor = PastelSkyCyan,
                                    lightIconTint = Color(0xFF0284C7),
                                    onClick = onNavigateToSimilarPhotos,
                                    modifier = Modifier.width(168.dp)
                                )
                            }
                            item(key = "col_old_images") {
                                SmartSystemCollectionCard(
                                    title = "Old Images",
                                    subtitle = "Older than 3 months",
                                    itemCount = oldImagesCount,
                                    icon = AppIcons.History,
                                    accentColor = PastelLavenderViolet,
                                    lightIconTint = Color(0xFF7C3AED),
                                    onClick = onNavigateToOldImages,
                                    modifier = Modifier.width(168.dp)
                                )
                            }
                            item(key = "col_compress_photos") {
                                val compressSubtitle = if (largeImagesTotalBytes > 0L) {
                                    val mb = largeImagesTotalBytes / (1024.0 * 1024.0)
                                    String.format(java.util.Locale.US, "Over 3 MB • %.0f MB", mb)
                                } else {
                                    "Images over 3 MB • Save space"
                                }
                                SmartSystemCollectionCard(
                                    title = "Compress Photos",
                                    subtitle = compressSubtitle,
                                    itemCount = largeImagesCount,
                                    icon = AppIcons.Sparkle,
                                    accentColor = PastelMintEmerald,
                                    lightIconTint = Color(0xFF059669),
                                    onClick = onNavigateToCompressPhotos,
                                    modifier = Modifier.width(168.dp)
                                )
                            }
                            item(key = "col_failed") {
                                SmartSystemCollectionCard(
                                    title = "Failed",
                                    subtitle = "Unprocessed scans",
                                    itemCount = failedCount,
                                    icon = AppIcons.AlertCircle,
                                    accentColor = PastelCoralRose,
                                    lightIconTint = Color(0xFFE11D48),
                                    onClick = onNavigateToFailed,
                                    modifier = Modifier.width(168.dp)
                                )
                            }
                            item(key = "col_blurry_photos") {
                                SmartSystemCollectionCard(
                                    title = "Blurry Photos",
                                    subtitle = "Out-of-focus shots",
                                    itemCount = blurryCount,
                                    icon = AppIcons.Sparkle,
                                    accentColor = Color(0xFF818CF8),
                                    lightIconTint = Color(0xFF4F46E5),
                                    onClick = onNavigateToBlurryPhotos,
                                    modifier = Modifier.width(168.dp)
                                )
                            }
                            item(key = "col_large_videos") {
                                SmartSystemCollectionCard(
                                    title = "Large Videos",
                                    subtitle = LargeVideosHelper.cardSubtitle(largeVideosTotalBytes),
                                    itemCount = largeVideosCount,
                                    icon = Icons.Rounded.VideoLibrary,
                                    accentColor = Color(0xFF38BDF8),
                                    lightIconTint = Color(0xFF0284C7),
                                    onClick = onNavigateToLargeVideos,
                                    modifier = Modifier.width(168.dp)
                                )
                            }
                            item(key = "col_saved_notes") {
                                SmartSystemCollectionCard(
                                    title = "Saved Notes",
                                    subtitle = "Photos with notes or voice memos",
                                    itemCount = savedNotesCount,
                                    icon = Icons.Rounded.StickyNote2,
                                    accentColor = Color(0xFF2DD4BF),
                                    lightIconTint = Color(0xFF0D9488),
                                    onClick = onNavigateToSavedNotes,
                                    modifier = Modifier.width(168.dp)
                                )
                            }
                            item(key = "col_gifs") {
                                SmartSystemCollectionCard(
                                    title = "GIFs",
                                    subtitle = "Animated GIF images",
                                    itemCount = gifsCount,
                                    icon = Icons.Rounded.GifBox,
                                    accentColor = Color(0xFFF472B6),
                                    lightIconTint = Color(0xFFDB2777),
                                    onClick = onNavigateToGifs,
                                    modifier = Modifier.width(168.dp)
                                )
                            }
                        }
                    }
                }

                // 5. Places (EXIF GPS & City Clusters, 136.dp cards)
                item(key = "section_places") {
                    Column {
                        CarouselSectionHeader(
                            title = "Places",
                            secondaryActionText = "Map View",
                            onSecondaryAction = { onSeeAllSection("places_map") },
                            onSeeAll = { onSeeAllSection("places") }
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = AppSpacing.lg),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (placeClusters.isEmpty()) {
                                item(key = "places_empty") {
                                    HubEmptyHintCard(
                                        icon = AppIcons.LocationPin,
                                        title = "No location tags yet",
                                        subtitle = "GPS & edited places appear here",
                                        modifier = Modifier.width(200.dp)
                                    )
                                }
                            } else {
                                items(placeClusters.take(12), key = { it.id }) { place ->
                                    PlaceClusterCard(
                                        place = place,
                                        onClick = { onPlaceClick(place) },
                                        modifier = Modifier.width(136.dp)
                                    )
                                }
                                item(key = "places_view_all") {
                                    ViewAllEndCapCard(
                                        label = "View all",
                                        onClick = { onSeeAllSection("places") },
                                        modifier = Modifier.size(136.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "section_wardrobe_themes") {
                    val visualThemes = remember(allActiveItems) {
                        com.example.photo.data.MediaBucketRepository.buildVisualThemes(allActiveItems)
                    }
                    Column {
                        CarouselSectionHeader(
                            title = "Wardrobe & Objects",
                            onSeeAll = { onSeeAllSection("themes") }
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = AppSpacing.lg),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(visualThemes, key = { it.id }) { themeGroup ->
                                DocumentCategoryCard(
                                    group = themeGroup,
                                    onClick = { onDocumentClick(themeGroup) },
                                    modifier = Modifier.width(136.dp)
                                )
                            }
                        }
                    }
                }

                // 9. Archive & Locked (Privacy & Utilities Row, 168.dp cards)
                item(key = "section_utilities") {
                    Column {
                        CarouselSectionHeader(
                            title = "Archive & Locked",
                            onSeeAll = { onSeeAllSection("utilities") }
                        )
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = AppSpacing.lg),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item(key = "utility_locked") {
                                SmartSystemCollectionCard(
                                    title = "Locked",
                                    subtitle = "Protected vault",
                                    itemCount = hiddenCount,
                                    icon = AppIcons.Lock,
                                    accentColor = PastelLavenderViolet,
                                    lightIconTint = Color(0xFF7C3AED),
                                    badgeText = "Private",
                                    onClick = onOpenLocked,
                                    modifier = Modifier.width(168.dp)
                                )
                            }
                            item(key = "utility_archive") {
                                SmartSystemCollectionCard(
                                    title = "Archive",
                                    subtitle = "Out of main feed",
                                    itemCount = archivedCount,
                                    icon = AppIcons.Archive,
                                    accentColor = PastelMintEmerald,
                                    lightIconTint = Color(0xFF059669),
                                    badgeText = "Saved",
                                    onClick = onOpenArchive,
                                    modifier = Modifier.width(168.dp)
                                )
                            }
                            item(key = "utility_quick_sort") {
                                val quickSortReadyCount = remember(allActiveItems) {
                                    com.example.photo.engine.organizer.SwipeOrganizerEngine
                                        .filterEligiblePhotos(
                                            allItems = allActiveItems,
                                            filter = com.example.photo.engine.organizer.SwipeBatchFilter.ALL_PHOTOS
                                        )
                                        .size
                                }
                                SmartSystemCollectionCard(
                                    title = "Quick Sort",
                                    subtitle = "Swipe cards to keep, delete & organize",
                                    itemCount = quickSortReadyCount,
                                    countLabel = "$quickSortReadyCount ready",
                                    icon = Icons.Outlined.Layers,
                                    accentColor = PastelWarmAmber,
                                    lightIconTint = Color(0xFFD97706),
                                    badgeText = "Swipe",
                                    onClick = onOpenQuickSort,
                                    modifier = Modifier.width(168.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Floating Folder Selection Action Toolbar
        FolderSelectionToolbar(
            selectedCount = selectedFolderIds.size,
            totalCount = userCollections.size,
            isVisible = isSelectionMode,
            onCloseSelection = { selectedFolderIds = emptySet() },
            onSelectAllToggle = {
                selectedFolderIds = if (selectedFolderIds.size == userCollections.size) {
                    emptySet()
                } else {
                    userCollections.map { it.id }.toSet()
                }
            },
            onMergeClick = { showMergeDialog = true },
            onHideClick = {
                val targetIds = selectedFolderIds
                val count = targetIds.size
                if (onHideCollections != null) {
                    onHideCollections(targetIds, true)
                } else {
                    targetIds.forEach { onHideCollection(it, true) }
                }
                selectedFolderIds = emptySet()
                scope.launch {
                    val result = snackbarHostState.showSnackbar(
                        message = "$count collection${if (count > 1) "s" else ""} and contained photos moved to Hidden Vault",
                        actionLabel = "Undo",
                        duration = SnackbarDuration.Short
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        if (onHideCollections != null) {
                            onHideCollections(targetIds, false)
                        } else {
                            targetIds.forEach { onHideCollection(it, false) }
                        }
                    }
                }
            },
            onDeleteClick = { showDeleteBatchConfirm = true },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .zIndex(20f)
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 92.dp)
        )

        com.example.photo.ui.components.GlimpseGlassToastHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = if (isSelectionMode) 156.dp else 96.dp)
        )

        if (!googlePhotosImportMessage.isNullOrBlank()) {
            GooglePhotosImportProgressPill(
                message = googlePhotosImportMessage,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(21f)
                    .navigationBarsPadding()
                    .padding(bottom = if (isSelectionMode) 160.dp else 100.dp, start = 16.dp, end = 16.dp)
            )
        }

        if (!isSelectionMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 16.dp, bottom = 92.dp)
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(colors.primaryButtonFill)
                    .clickable { showCreateNewSheet = true },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppIcons.Add,
                    contentDescription = "Create New",
                    tint = colors.primaryButtonContent,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }

    if (showCreateNewSheet) {
        CreateNewSheet(
            onDismiss = { showCreateNewSheet = false },
            onActionSelected = { action ->
                when (action) {
                    CreateNewAction.ALBUM -> showCreateDialog = true
                    else -> onCreateNewAction(action)
                }
            }
        )
    }

    if (showPeopleInfoDialog) {
        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = { showPeopleInfoDialog = false },
            title = {
                Text(
                    "On-Device People Clustering",
                    color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Text(
                    "Face clusters appear here automatically as on-device face recognition indexes portraits and people in your library. All clustering runs 100% offline.",
                    color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary
                )
            },
            confirmButton = {
                TextButton(onClick = { showPeopleInfoDialog = false }) {
                    Text("Got it", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary)
                }
            },
            shape = RoundedCornerShape(AppRadii.cardLarge),
            containerColor = if (!colors.isDark) Color(0xFFFFFFFF) else colors.surfaceElevated,
            modifier = Modifier.border(1.dp, if (!colors.isDark) Color(0x1F000000) else colors.border, RoundedCornerShape(AppRadii.cardLarge))
        )
    }

    // New Album / Collection Dialog with optional inline multi-photo picker
    if (showCreateDialog) {
        CreateAlbumWithPickerDialog(
            availableItems = allActiveItems,
            onDismiss = { showCreateDialog = false },
            onCreate = { name, description, selectedIds ->
                onCreateCollectionWithItems(name, description, selectedIds)
                showCreateDialog = false
            }
        )
    }

    // Rename Collection Dialog
    collectionToRename?.let { col ->
        var renameName by remember { mutableStateOf(col.name) }
        var renameDesc by remember { mutableStateOf(col.description) }

        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = { collectionToRename = null },
            title = { Text("Edit Collection", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                Column {
                    OutlinedTextField(
                        value = renameName,
                        onValueChange = { renameName = it },
                        label = { Text("Collection Name", color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary) },
                        singleLine = true,
                        shape = RoundedCornerShape(AppRadii.card),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                            unfocusedTextColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                            focusedBorderColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                            unfocusedBorderColor = if (!colors.isDark) Color(0x1F000000) else colors.border,
                            focusedContainerColor = if (!colors.isDark) Color(0x0A000000) else colors.cardFill,
                            unfocusedContainerColor = if (!colors.isDark) Color(0x0A000000) else colors.cardFill,
                            cursorColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.sm))
                    OutlinedTextField(
                        value = renameDesc,
                        onValueChange = { renameDesc = it },
                        label = { Text("Description", color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary) },
                        shape = RoundedCornerShape(AppRadii.card),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                            unfocusedTextColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                            focusedBorderColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                            unfocusedBorderColor = if (!colors.isDark) Color(0x1F000000) else colors.border,
                            focusedContainerColor = if (!colors.isDark) Color(0x0A000000) else colors.cardFill,
                            unfocusedContainerColor = if (!colors.isDark) Color(0x0A000000) else colors.cardFill,
                            cursorColor = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (renameName.isNotBlank()) {
                            onRenameCollection(col.id, renameName, renameDesc)
                            collectionToRename = null
                        }
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primaryButtonFill,
                        contentColor = colors.primaryButtonContent
                    )
                ) {
                    Text("Save", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { collectionToRename = null }) {
                    Text("Cancel", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textSecondary)
                }
            },
            shape = RoundedCornerShape(AppRadii.cardLarge),
            containerColor = if (!colors.isDark) Color(0xFFFFFFFF) else colors.surfaceElevated,
            modifier = Modifier.border(1.dp, if (!colors.isDark) Color(0x1F000000) else colors.border, RoundedCornerShape(AppRadii.cardLarge))
        )
    }

    // Delete Collection Dialog
    collectionToDelete?.let { col ->
        ConfirmationDialog(
            title = "Delete Collection?",
            message = "Deleting \"${col.name}\" will NOT delete the original screenshots. It will only remove the collection grouping.",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                onDeleteCollection(col.id)
                collectionToDelete = null
            },
            onDismiss = { collectionToDelete = null }
        )
    }

    if (showSortSheet) {
        FolderSortSheet(
            title = "Sort Albums",
            currentSort = sortOrder,
            onSelectSort = { selected -> sortOrder = selected },
            onDismiss = { showSortSheet = false }
        )
    }

    if (showCustomizeSheet) {
        CustomizeCollectionsSheet(
            pinnedItems = pinnedItems,
            autoCollections = autoCollections,
            userAlbums = userCollections,
            deviceFolders = deviceFolders,
            people = personClusters,
            places = placeClusters,
            documents = documentGroups,
            onPinItem = onPinItem,
            onUnpinItem = onUnpinItem,
            onReorderItems = onReorderPinnedItems,
            onOpenSortAlbums = { showSortSheet = true },
            onDismiss = { showCustomizeSheet = false }
        )
    }

    if (showMergeDialog && selectedFolderIds.size >= 2) {
        val selectedFoldersList = userCollections
            .filter { it.id in selectedFolderIds }
            .map { FolderOption(id = it.id, name = it.name, itemCount = it.imageCount) }

        MergeFoldersDialog(
            selectedFolders = selectedFoldersList,
            onConfirmMerge = { targetId, newFolderName ->
                showMergeDialog = false
                val sourceIds = selectedFolderIds
                selectedFolderIds = emptySet()

                if (!newFolderName.isNullOrBlank()) {
                    val trimmedName = newFolderName.trim()
                    if (onMergeCollectionsToNew != null) {
                        onMergeCollectionsToNew(sourceIds, trimmedName)
                    } else {
                        onCreateCollection(trimmedName, "")
                        val resolvedTargetId = userCollections.find { it.name.equals(trimmedName, ignoreCase = true) }?.id ?: targetId
                        if (resolvedTargetId != null) {
                            onMergeCollections?.invoke(sourceIds, resolvedTargetId)
                        }
                    }
                } else if (targetId != null) {
                    onMergeCollections?.invoke(sourceIds, targetId)
                }
                scope.launch {
                    snackbarHostState.showSnackbar(
                        message = "${sourceIds.size} collections merged",
                        duration = SnackbarDuration.Short
                    )
                }
            },
            onDismiss = { showMergeDialog = false }
        )
    }

    if (showDeleteBatchConfirm && selectedFolderIds.isNotEmpty()) {
        val count = selectedFolderIds.size
        ConfirmationDialog(
            title = "Delete $count Collections?",
            message = "Deleting $count selected collections will NOT delete original screenshots. They will remain in your library.",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                val targetIds = selectedFolderIds
                selectedFolderIds = emptySet()
                targetIds.forEach { onDeleteCollection(it) }
                showDeleteBatchConfirm = false
                scope.launch {
                    snackbarHostState.showSnackbar(
                        message = "$count collection${if (count > 1) "s" else ""} deleted",
                        duration = SnackbarDuration.Short
                    )
                }
            },
            onDismiss = { showDeleteBatchConfirm = false }
        )
    }
}

@Composable
private fun PinnedQuickAccessChip(
    item: PinnedItem,
    count: Int?,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    val pillShape = RoundedCornerShape(24.dp)
    val pillFill = if (colors.isDark) Color(0xFF111116) else Color(0xFFF5F6F8)
    val topLitBorder = BorderStroke(
        1.dp,
        Brush.verticalGradient(
            listOf(
                if (colors.isDark) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.12f),
                if (colors.isDark) Color.White.copy(alpha = 0.04f) else Color.Black.copy(alpha = 0.04f)
            )
        )
    )

    val accentTint: Color? = when {
        item.title.equals("Favorites", ignoreCase = true) || item.iconKey.equals("heart", ignoreCase = true) -> Color(0xFFD81B60)
        item.title.equals("Screenshots", ignoreCase = true) || item.iconKey.equals("scan", ignoreCase = true) -> Color(0xFF29B6F6)
        item.title.equals("Recycle Bin", ignoreCase = true) || item.title.equals("Trash", ignoreCase = true) || item.iconKey.equals("trash", ignoreCase = true) -> Color(0xFFE53935)
        else -> null
    }
    val iconBgColor = when (accentTint) {
        Color(0xFF29B6F6) -> accentTint.copy(alpha = 0.14f)
        null -> if (colors.isDark) Color(0x16FFFFFF) else Color(0x0A000000)
        else -> accentTint.copy(alpha = 0.12f)
    }

    Row(
        modifier = Modifier
            .clip(pillShape)
            .background(pillFill)
            .border(topLitBorder, pillShape)
            .clickable(onClick = onClick)
            .padding(start = 8.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(iconBgColor)
                .border(1.dp, accentTint?.copy(alpha = 0.28f) ?: colors.border, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = resolvePinnedIcon(item.iconKey, item.type),
                contentDescription = null,
                tint = accentTint ?: colors.textPrimary,
                modifier = Modifier.size(17.dp)
            )
        }
        Column {
            Text(
                text = item.title,
                style = MaterialTheme.typography.labelLarge.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (count != null) {
                Text(
                    text = "$count items",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = colors.textSecondary,
                        fontSize = 10.sp
                    )
                )
            }
        }
    }
}

private fun resolvePinnedCount(
    pinned: PinnedItem,
    collections: List<CollectionItem>,
    deletedCount: Int,
    duplicateCount: Int,
    similarCount: Int = 0,
    oldImagesCount: Int = 0,
    largeImagesCount: Int = 0,
    failedCount: Int,
    deviceFolders: List<DeviceFolderBucket>,
    people: List<PersonCluster>,
    places: List<PlaceCluster>,
    documents: List<DocumentGroup>,
    videoCount: Int,
    momentCount: Int,
    archivedCount: Int,
    hiddenCount: Int
): Int? = when (pinned.type) {
    PinnedItemType.SMART -> when (pinned.id) {
        "smart:recycle_bin" -> deletedCount
        "smart:duplicates" -> duplicateCount
        "smart:similar_photos" -> similarCount
        "smart:old_images" -> oldImagesCount
        "smart:compress_photos" -> largeImagesCount
        "smart:failed" -> failedCount
        "smart:screenshots" -> deviceFolders.find { it.name.equals("Screenshots", true) }?.itemCount
        else -> collections.find { it.id == pinned.id.removePrefix("smart:") }?.imageCount
    }
    PinnedItemType.ALBUM -> collections.find { it.id == pinned.id.removePrefix("album:") }?.imageCount
    PinnedItemType.DEVICE_FOLDER -> deviceFolders.find { it.bucketId == pinned.id.removePrefix("device:") }?.itemCount
    PinnedItemType.PERSON -> people.find { it.personId.toString() == pinned.id.removePrefix("person:") }?.photoCount
    PinnedItemType.PLACE -> places.find { it.id == pinned.id.removePrefix("place:") }?.items?.size
    PinnedItemType.DOCUMENT -> documents.find { it.id == pinned.id.removePrefix("doc:") }?.items?.size
    PinnedItemType.UTILITY -> when (pinned.id) {
        "utility:videos" -> videoCount
        "utility:moments" -> momentCount
        "utility:archive" -> archivedCount
        "utility:locked" -> hiddenCount
        else -> null
    }
}

private fun openPinnedTarget(
    pinned: PinnedItem,
    collections: List<CollectionItem>,
    deviceFolders: List<DeviceFolderBucket>,
    people: List<PersonCluster>,
    places: List<PlaceCluster>,
    documents: List<DocumentGroup>,
    onCollectionClick: (CollectionItem) -> Unit,
    onNavigateToRecycleBin: () -> Unit,
    onNavigateToDuplicates: () -> Unit,
    onNavigateToSimilarPhotos: () -> Unit = {},
    onNavigateToOldImages: () -> Unit = {},
    onNavigateToCompressPhotos: () -> Unit = {},
    onNavigateToFailed: () -> Unit,
    onDeviceFolderClick: (DeviceFolderBucket) -> Unit,
    onPersonClick: (PersonCluster) -> Unit,
    onPlaceClick: (PlaceCluster) -> Unit,
    onDocumentClick: (DocumentGroup) -> Unit,
    onSeeAllSection: (String) -> Unit,
    onOpenLocked: () -> Unit,
    onOpenArchive: () -> Unit
) {
    when (pinned.type) {
        PinnedItemType.SMART -> when (pinned.id) {
            "smart:recycle_bin" -> onNavigateToRecycleBin()
            "smart:duplicates" -> onNavigateToDuplicates()
            "smart:similar_photos" -> onNavigateToSimilarPhotos()
            "smart:old_images" -> onNavigateToOldImages()
            "smart:compress_photos" -> onNavigateToCompressPhotos()
            "smart:failed" -> onNavigateToFailed()
            "smart:screenshots" -> {
                val bucket = deviceFolders.find { it.name.equals("Screenshots", true) }
                if (bucket != null) onDeviceFolderClick(bucket) else onSeeAllSection("device_folders")
            }
            else -> collections.find { it.id == pinned.id.removePrefix("smart:") }?.let(onCollectionClick)
        }
        PinnedItemType.ALBUM -> collections.find { it.id == pinned.id.removePrefix("album:") }?.let(onCollectionClick)
        PinnedItemType.DEVICE_FOLDER -> {
            val bucket = deviceFolders.find { it.bucketId == pinned.id.removePrefix("device:") }
            if (bucket != null) onDeviceFolderClick(bucket) else onSeeAllSection("device_folders")
        }
        PinnedItemType.PERSON -> people.find { it.personId.toString() == pinned.id.removePrefix("person:") }?.let(onPersonClick)
        PinnedItemType.PLACE -> places.find { it.id == pinned.id.removePrefix("place:") }?.let(onPlaceClick)
        PinnedItemType.DOCUMENT -> documents.find { it.id == pinned.id.removePrefix("doc:") }?.let(onDocumentClick)
        PinnedItemType.UTILITY -> when (pinned.id) {
            "utility:videos" -> onSeeAllSection("videos")
            "utility:moments" -> onSeeAllSection("moments")
            "utility:archive" -> onOpenArchive()
            "utility:locked" -> onOpenLocked()
        }
    }
}

@Composable
private fun CarouselSectionHeader(
    title: String,
    statusBadge: String? = null,
    actionText: String = "View all",
    secondaryActionText: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
    onSeeAll: () -> Unit
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.lg, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onSeeAll)
                .padding(vertical = 2.dp, horizontal = 2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
            )
            if (statusBadge != null) {
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.cardFill)
                        .border(1.dp, colors.border, CircleShape)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = statusBadge,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            color = colors.textSecondary
                        )
                    )
                }
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (secondaryActionText != null && onSecondaryAction != null) {
                val secondaryTint = if (colors.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(secondaryTint.copy(alpha = 0.14f))
                        .border(1.dp, secondaryTint.copy(alpha = 0.38f), CircleShape)
                        .clickable(onClick = onSecondaryAction)
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = secondaryActionText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = secondaryTint
                        )
                    )
                }
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.cardFill)
                    .border(1.dp, colors.border, CircleShape)
                    .clickable(onClick = onSeeAll)
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(
                    text = actionText,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textSecondary
                    )
                )
            }
        }
    }
}

@Composable
internal fun SmartSystemCollectionCard(
    title: String,
    subtitle: String,
    itemCount: Int,
    icon: ImageVector,
    accentColor: Color,
    lightIconTint: Color,
    onClick: () -> Unit,
    badgeText: String = "Auto",
    countLabel: String = "$itemCount items",
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(AppRadii.cardLarge)
    val cardBorder = BorderStroke(1.dp, colors.cardBorderBrush)
    val iconTint = if (colors.isDark) accentColor.copy(alpha = 0.90f) else lightIconTint

    Box(
        modifier = modifier
            .clip(shape)
            .background(colors.cardFillBrush)
            .border(cardBorder, shape)
            .clickable(onClick = onClick)
            .padding(14.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.14f))
                    .border(1.dp, accentColor.copy(alpha = 0.32f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.sp,
                    color = colors.textSecondary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = countLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.textSecondary
                    )
                )

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.surfaceElevated)
                        .border(1.dp, colors.border, CircleShape)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun NewAlbumActionCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(colors.cardFillBrush)
            .border(1.dp, colors.cardBorderBrush, shape)
            .clickable(onClick = onClick)
            .padding(12.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceElevated)
                    .border(1.dp, colors.border, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppIcons.Add,
                    contentDescription = "New Album",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "+ New Album",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Custom group",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 11.sp,
                    color = colors.textSecondary
                ),
                maxLines = 1
            )
        }
    }
}

/**
 * Matches the visual card proportions & bottom scrim anatomy of [DeviceFolderCard] (`103456.jpg`)
 * directly above it in the Collections Hub: full-bleed cover thumbnail (or frosted folder icon placeholder),
 * bottom gradient scrim, album title, and live item count.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumCarouselCoverCard(
    collection: CollectionItem,
    coverItem: ScreenshotItem?,
    liveCount: Int,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    onMenuClick: (() -> Unit)? = null,
    menuExpanded: Boolean = false,
    onDismissMenu: () -> Unit = {},
    menuContent: (@Composable ColumnScope.() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(20.dp)
    val cardBorder = if (isSelectionMode && isSelected) {
        BorderStroke(1.5.dp, colors.textPrimary)
    } else {
        BorderStroke(1.dp, colors.cardBorderBrush)
    }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(if (coverItem != null) Color(0xFF121216) else colors.cardFill)
            .border(cardBorder, shape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick ?: onMenuClick
            )
    ) {
        if (coverItem != null) {
            CachedItemThumbnail(coverItem, Modifier.fillMaxSize())
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppIcons.Collections,
                    contentDescription = null,
                    tint = colors.textSecondary.copy(alpha = 0.72f),
                    modifier = Modifier
                        .padding(bottom = 26.dp)
                        .size(30.dp)
                )
            }
        }

        // Crisp bottom gradient scrim with Album Name & live item count (`103456.jpg`)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color(0xCC000000))
                    )
                )
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Column {
                Text(
                    text = collection.name,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$liveCount ${if (liveCount == 1) "item" else "items"}",
                    color = Color(0xFFD4D4D8),
                    fontSize = 11.sp
                )
            }
        }

        if (isSelectionMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) colors.textPrimary else colors.background.copy(alpha = 0.7f))
                    .border(1.dp, colors.textPrimary, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(AppIcons.Check, contentDescription = "Selected", tint = colors.background, modifier = Modifier.size(13.dp))
                }
            }
        } else if (menuContent != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color(0x99000000))
                        .clickable { onMenuClick?.invoke() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = AppIcons.MoreVert,
                        contentDescription = "Album options",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
                val menuContainerColor = if (!colors.isDark) Color(0xFFFFFFFF) else if (colors.isAmoled) Color(0xFF141416) else Color(0xFF1C1F24)
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = onDismissMenu,
                    offset = DpOffset(x = (-8).dp, y = 4.dp),
                    shape = RoundedCornerShape(16.dp),
                    containerColor = menuContainerColor,
                    border = BorderStroke(1.dp, colors.border)
                ) {
                    menuContent()
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AlbumCollageCard(
    collection: CollectionItem,
    previewItems: List<ScreenshotItem>,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    isSelected: Boolean = false,
    isSelectionMode: Boolean = false,
    onMenuClick: (() -> Unit)? = null,
    menuExpanded: Boolean = false,
    onDismissMenu: () -> Unit = {},
    menuContent: (@Composable ColumnScope.() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(AppRadii.cardLarge)
    val cardBorder = if (isSelectionMode && isSelected) {
        BorderStroke(1.5.dp, colors.textPrimary)
    } else {
        BorderStroke(1.dp, colors.cardBorderBrush)
    }

    Box(
        modifier = modifier
            .height(176.dp)
            .clip(shape)
            .background(colors.cardFillBrush)
            .border(cardBorder, shape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick ?: onMenuClick
            )
            .padding(10.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 2x2 Cover Thumbnail Collage
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceElevated)
                    .border(1.dp, colors.border, RoundedCornerShape(12.dp))
            ) {
                if (previewItems.isEmpty()) {
                    Icon(
                        imageVector = AppIcons.Collections,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(28.dp)
                    )
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                                CachedItemThumbnail(previewItems[0], Modifier.fillMaxSize())
                            }
                            Box(modifier = Modifier.weight(1f).fillMaxSize().background(colors.cardFill)) {
                                if (previewItems.size > 1) CachedItemThumbnail(previewItems[1], Modifier.fillMaxSize())
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Box(modifier = Modifier.weight(1f).fillMaxSize().background(colors.cardFill)) {
                                if (previewItems.size > 2) CachedItemThumbnail(previewItems[2], Modifier.fillMaxSize())
                            }
                            Box(modifier = Modifier.weight(1f).fillMaxSize().background(colors.cardFill)) {
                                if (previewItems.size > 3) CachedItemThumbnail(previewItems[3], Modifier.fillMaxSize())
                            }
                        }
                    }
                }

                if (isSelectionMode) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) colors.textPrimary else colors.background.copy(alpha = 0.7f))
                            .border(1.dp, colors.textPrimary, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected) {
                            Icon(AppIcons.Check, contentDescription = "Selected", tint = colors.background, modifier = Modifier.size(13.dp))
                        }
                    }
                } else if (menuContent != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(Color(0x99000000))
                                .clickable { onMenuClick?.invoke() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = AppIcons.MoreVert,
                                contentDescription = "Album options",
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        val menuContainerColor = if (!colors.isDark) Color(0xFFFFFFFF) else if (colors.isAmoled) Color(0xFF141416) else Color(0xFF1C1F24)
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = onDismissMenu,
                            offset = DpOffset(x = (-8).dp, y = 4.dp),
                            shape = RoundedCornerShape(16.dp),
                            containerColor = menuContainerColor,
                            border = BorderStroke(1.dp, colors.border)
                        ) {
                            menuContent()
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = collection.name,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${collection.imageCount} items",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    color = colors.textSecondary
                )
            )
        }
    }
}

@Composable
private fun PeoplePlaceholderCard(
    label: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(88.dp)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(80.dp)
                .clip(CircleShape)
                .background(colors.cardFillBrush)
                .border(1.5.dp, colors.cardBorderBrush, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = AppIcons.Person,
                contentDescription = label,
                tint = colors.textPrimary,
                modifier = Modifier.size(28.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = colors.textSecondary
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                color = colors.textSecondary
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
internal fun PersonClusterCard(
    person: PersonCluster,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeClockMillis: Long = System.currentTimeMillis()
) {
    val colors = LocalAppColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .width(88.dp)
            .clickable(onClick = onClick)
    ) {
        PersonCircularAvatar(
            avatarPath = person.effectiveAvatarPath,
            fallbackItem = person.coverItem,
            sizeDp = 80,
            showNewBadge = person.isWithinThreeDays(badgeClockMillis)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = person.displayName,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = if (person.isNamed || person.isCurrentUser) FontWeight.Medium else FontWeight.Normal,
                color = if (person.isNamed || person.isCurrentUser) colors.textPrimary else colors.textSecondary
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
internal fun PlaceClusterCard(
    place: PlaceCluster,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier = modifier
            .height(166.dp)
            .clip(shape)
            .background(colors.cardFillBrush)
            .border(1.dp, colors.cardBorderBrush, shape)
            .clickable(onClick = onClick)
            .padding(10.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.dp, colors.border, RoundedCornerShape(16.dp))
            ) {
                CachedItemThumbnail(place.coverItem, Modifier.fillMaxSize())
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color(0xA6000000)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = AppIcons.LocationPin,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = place.name,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (place.subtitle.isNotBlank() && place.subtitle != place.name) {
                Text(
                    text = place.subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, color = colors.textSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "${place.count} ${if (place.count == 1) "item" else "items"}",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, color = colors.textSecondary)
            )
        }
    }
}

@Composable
internal fun DocumentCategoryCard(
    group: DocumentGroup,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(AppRadii.cardLarge)
    val style = resolveSmartFolderAccent(group)
    val icon = resolveSmartFolderIcon(group.iconKey)
    val accent = style.pastelTint
    val lightTint = style.lightTint
    Box(
        modifier = modifier
            .clip(shape)
            .background(colors.cardFillBrush)
            .border(1.dp, colors.cardBorderBrush, shape)
            .clickable(onClick = onClick)
            .padding(14.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f))
                    .border(1.dp, accent.copy(alpha = 0.32f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = group.title,
                    tint = if (colors.isDark) accent.copy(alpha = 0.90f) else lightTint,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = group.title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = group.subtitle,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, color = colors.textSecondary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "${group.items.size} items",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.textSecondary
                )
            )
        }
    }
}

@Composable
private fun VideoCarouselCard(
    video: VideoMediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Column(modifier = modifier.clickable(onClick = onClick)) {
        VideoThumbnailTile(
            video = video,
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = video.filename,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = video.bucketName ?: "Video",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, color = colors.textSecondary),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun MomentHighlightCard(
    moment: MomentHighlight,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(AppRadii.cardLarge)
    val cover = moment.items.firstOrNull()
    Box(
        modifier = modifier
            .height(172.dp)
            .clip(shape)
            .background(colors.cardFillBrush)
            .border(1.dp, colors.cardBorderBrush, shape)
            .clickable(onClick = onClick)
            .padding(10.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceElevated)
                    .border(1.dp, colors.border, RoundedCornerShape(12.dp))
            ) {
                if (cover != null) {
                    CachedItemThumbnail(cover, Modifier.fillMaxSize())
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(CircleShape)
                        .background(Color(0xA6000000))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "${moment.items.size}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = moment.title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = moment.subtitle,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, color = colors.textSecondary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun DeviceFolderCard(
    folder: DeviceFolderBucket,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(20.dp)
    val thumbModel = remember(folder.coverId, folder.coverUri, folder.coverFilePath) {
        PersistentThumbModel(
            id = folder.coverId,
            uri = folder.coverUri,
            filePath = folder.coverFilePath,
            isHidden = false,
            vaultFilePath = null,
            thumbnailPath = null
        )
    }
    val request = remember(thumbModel) {
        ImageRequest.Builder(context)
            .data(thumbModel)
            .memoryCacheKey("bucket_cover_${folder.coverId}")
            .diskCacheKey("bucket_cover_${folder.coverId}")
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .bitmapConfig(Bitmap.Config.RGB_565)
            .allowHardware(true)
            .size(300, 300)
            .scale(Scale.FILL)
            .crossfade(false)
            .build()
    }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(Color(0xFF121216))
            .border(1.dp, colors.cardBorderBrush, shape)
            .clickable(onClick = onClick)
    ) {
        AsyncImage(
            model = request,
            imageLoader = AppImageLoader.get(context),
            contentDescription = folder.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color(0xCC000000))
                    )
                )
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Column {
                Text(
                    text = folder.name,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${folder.itemCount} items",
                    color = Color(0xFFD4D4D8),
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
internal fun ViewAllEndCapCard(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isCircular: Boolean = false
) {
    val shape = if (isCircular) CircleShape else RoundedCornerShape(20.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(Color(0xFF0E0E11))
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(listOf(Color(0x4DFFFFFF), Color(0x16FFFFFF))),
                shape = shape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(0x18FFFFFF)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = label,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = label,
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun HubEmptyHintCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(AppRadii.cardLarge)
    Box(
        modifier = modifier
            .clip(shape)
            .background(colors.cardFillBrush)
            .border(1.dp, colors.cardBorderBrush, shape)
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceElevated)
                    .border(1.dp, colors.border, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, color = colors.textSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun HubActionHintCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(AppRadii.cardLarge)
    Box(
        modifier = modifier
            .clip(shape)
            .background(colors.cardFillBrush)
            .border(1.dp, colors.cardBorderBrush, shape)
            .clickable(onClick = onClick)
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(PastelSkyCyan.copy(alpha = 0.14f))
                    .border(1.dp, PastelSkyCyan.copy(alpha = 0.32f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, color = colors.textSecondary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
