package com.example.photo.ui.screens.collections

import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.GifBox
import androidx.compose.material.icons.rounded.StickyNote2

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.example.photo.data.DeviceFolderBucket
import com.example.photo.data.DocumentGroup
import com.example.photo.data.MomentHighlight
import com.example.photo.data.PersonCluster
import com.example.photo.data.PlaceCluster
import com.example.photo.data.VideoMediaItem
import com.example.photo.model.CollectionItem
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.components.CollectionCard
import com.example.photo.ui.components.ConfirmationDialog
import com.example.photo.ui.components.EmptyState
import com.example.photo.ui.components.FrostedHeaderGridScaffold
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.components.GlimpseMultiSelectDock
import com.example.photo.ui.components.GridMultiSelectActions
import com.example.photo.ui.components.ScreenshotGrid
import com.example.photo.ui.components.SelectionTopBar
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
import com.example.photo.util.MediaVideoThumbModel
import com.example.photo.util.PersistentThumbModel

/**
 * Reusable 3-column Screenshot Grid screen for Device Folders, Documents, Moments,
 * Places, People, and Archive, wired directly to ViewerScreen.
 */
@Composable
fun HubItemsGridScreen(
    title: String,
    items: List<ScreenshotItem>,
    emptyIcon: ImageVector = AppIcons.Collections,
    emptyTitle: String = "Nothing Here Yet",
    emptyDescription: String = "Matching screenshots and media will appear here.",
    columns: Int = 3,
    isArchiveMode: Boolean = false,
    onUnarchiveSelected: ((Set<Long>) -> Unit)? = null,
    onDeleteSelected: ((Set<Long>) -> Unit)? = null,
    extraActionLabel: String? = null,
    extraActionIcon: ImageVector? = null,
    onExtraActionClick: ((Set<Long>) -> Unit)? = null,
    multiSelectActions: GridMultiSelectActions? = null,
    onBackClick: () -> Unit,
    onScreenshotClick: (ScreenshotItem) -> Unit,
    onScreenshotWithContextClick: ((ScreenshotItem, List<ScreenshotItem>) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    var selectedIds by remember { mutableStateOf(emptySet<Long>()) }
    val isSelectionMode = selectedIds.isNotEmpty()
    var showDeleteConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(items) {
        if (selectedIds.isNotEmpty()) {
            val valid = items.map { it.id }.toSet()
            selectedIds = selectedIds.intersect(valid)
        }
    }

    BackHandler(enabled = isSelectionMode) {
        selectedIds = emptySet()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        FrostedHeaderGridScaffold(
            featherHeight = 28.dp,
            gridTopGap = 14.dp,
            surfaceBg = if (isSelectionMode) Color(0xF2000000) else colors.background,
            header = {
                if (isSelectionMode) {
                    SelectionTopBar(
                        selectedCount = selectedIds.size,
                        totalCount = items.size,
                        onCloseSelection = { selectedIds = emptySet() },
                        onSelectAllToggle = {
                            selectedIds = if (selectedIds.size >= items.size) {
                                emptySet()
                            } else {
                                items.map { it.id }.toSet()
                            }
                        }
                    )
                } else {
                    GlassTopBar(
                        title = title,
                        onBackClick = onBackClick,
                        actions = {
                            if (items.isNotEmpty()) {
                                IconButton(
                                    onClick = { selectedIds = items.map { it.id }.toSet() }
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Check,
                                        contentDescription = "Select all",
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    )
                }
            }
        ) { topGridPadding ->
            if (items.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = topGridPadding),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyState(icon = emptyIcon, title = emptyTitle, description = emptyDescription)
                }
            } else {
                ScreenshotGrid(
                    items = items,
                    columns = columns.coerceAtLeast(3),
                    selectedIds = selectedIds,
                    isSelectionMode = isSelectionMode,
                    onItemClick = { item ->
                        if (isSelectionMode) {
                            selectedIds = if (item.id in selectedIds) selectedIds - item.id else selectedIds + item.id
                        } else if (onScreenshotWithContextClick != null) {
                            onScreenshotWithContextClick(item, items)
                        } else {
                            onScreenshotClick(item)
                        }
                    },
                    onItemLongClick = { item ->
                        selectedIds = if (item.id in selectedIds) selectedIds - item.id else selectedIds + item.id
                    },
                    onDragSelectChange = { selectedIds = it },
                    fastScrollTopPadding = topGridPadding,
                    contentPadding = PaddingValues(
                        start = AppSpacing.sm,
                        end = AppSpacing.sm,
                        top = topGridPadding,
                        bottom = if (isSelectionMode) 116.dp else AppSpacing.subScreenBottomPadding
                    )
                )
            }
        }

        val resolvedActions = (multiSelectActions ?: GridMultiSelectActions(
            onMoveToRecycleBin = { ids -> onDeleteSelected?.invoke(ids) },
            onUnarchive = { ids -> onUnarchiveSelected?.invoke(ids) }
        )).copy(
            isArchiveMode = isArchiveMode
        )

        GlimpseMultiSelectDock(
            isVisible = isSelectionMode,
            selectedItems = remember(items, selectedIds) { items.filter { it.id in selectedIds } },
            selectedIds = selectedIds,
            actions = resolvedActions,
            onClearSelection = { selectedIds = emptySet() },
            extraActionLabel = extraActionLabel,
            extraActionIcon = extraActionIcon,
            onExtraActionClick = { ids ->
                onExtraActionClick?.invoke(ids)
                selectedIds = emptySet()
            },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

@Composable
fun VideosGridScreen(
    videos: List<VideoMediaItem>,
    hasVideoPermission: Boolean,
    onRequestVideoPermission: () -> Unit,
    onVideoClick: (VideoMediaItem) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        GlassTopBar(title = "Videos", onBackClick = onBackClick)

        if (!hasVideoPermission) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp)
                ) {
                    EmptyState(
                        icon = AppIcons.VideoPlay,
                        title = "Video Permission Needed",
                        description = "Allow access to videos to view screen recordings and device videos."
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onRequestVideoPermission,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primaryButtonFill,
                            contentColor = colors.primaryButtonContent
                        )
                    ) {
                        Text("Allow Video Access", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        } else if (videos.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState(
                    icon = AppIcons.VideoPlay,
                    title = "No Videos Found",
                    description = "Screen recordings and videos on your device will appear here."
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(
                    start = AppSpacing.sm,
                    end = AppSpacing.sm,
                    top = AppSpacing.sm,
                    bottom = AppSpacing.subScreenBottomPadding
                ),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(videos, key = { it.id }) { video ->
                    VideoThumbnailTile(
                        video = video,
                        onClick = { onVideoClick(video) },
                        modifier = Modifier.aspectRatio(1f)
                    )
                }
            }
        }
    }
}

@Composable
fun DeviceFoldersGridScreen(
    folders: List<DeviceFolderBucket>,
    onFolderClick: (DeviceFolderBucket) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        GlassTopBar(title = "Device Folders", onBackClick = onBackClick)
        if (folders.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState(
                    icon = AppIcons.Folder,
                    title = "No Device Folders",
                    description = "Internal storage folders with images will appear here."
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(
                    start = AppSpacing.lg,
                    end = AppSpacing.lg,
                    top = AppSpacing.sm,
                    bottom = AppSpacing.subScreenBottomPadding
                ),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(folders, key = { it.bucketId }) { folder ->
                    DeviceFolderCard(
                        folder = folder,
                        onClick = { onFolderClick(folder) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
fun CollectionsSectionSeeAllScreen(
    sectionKey: String,
    autoCollections: List<CollectionItem>,
    userCollections: List<CollectionItem>,
    allActiveItems: List<ScreenshotItem>,
    deletedCount: Int,
    duplicateCount: Int,
    similarCount: Int = 0,
    oldImagesCount: Int = 0,
    largeImagesCount: Int = 0,
    largeImagesTotalBytes: Long = 0L,
    failedCount: Int,
    people: List<PersonCluster>,
    places: List<PlaceCluster>,
    documents: List<DocumentGroup>,
    moments: List<MomentHighlight>,
    hiddenCount: Int,
    archivedCount: Int,
    onCollectionClick: (CollectionItem) -> Unit,
    onNavigateToRecycleBin: () -> Unit,
    onNavigateToDuplicates: () -> Unit,
    onNavigateToSimilarPhotos: () -> Unit = {},
    onNavigateToOldImages: () -> Unit = {},
    onNavigateToCompressPhotos: () -> Unit = {},
    onNavigateToFailed: () -> Unit,
    onNavigateToBlurryPhotos: () -> Unit = {},
    blurryCount: Int = 0,
    onNavigateToLargeVideos: () -> Unit = {},
    largeVideosCount: Int = 0,
    largeVideosTotalBytes: Long = 0L,
    onNavigateToSavedNotes: () -> Unit = {},
    savedNotesCount: Int = 0,
    onNavigateToGifs: () -> Unit = {},
    gifsCount: Int = 0,
    onPersonClick: (PersonCluster) -> Unit,
    onPlaceClick: (PlaceCluster) -> Unit,
    onDocumentClick: (DocumentGroup) -> Unit,
    onMomentClick: (MomentHighlight) -> Unit,
    onOpenLocked: () -> Unit,
    onOpenArchive: () -> Unit,
    onOpenQuickSort: () -> Unit = {},
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val title = when (sectionKey) {
        "smart" -> "Smart Collections"
        "albums" -> "Albums"
        "people" -> "People"
        "places" -> "Places"
        "documents" -> "Documents"
        "themes" -> "Wardrobe & Objects"
        "moments" -> "Moments"
        "utilities" -> "Archive & Locked"
        else -> "Collections"
    }

    val themes = remember(allActiveItems) {
        com.example.photo.data.MediaBucketRepository.buildVisualThemes(allActiveItems)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        GlassTopBar(title = title, onBackClick = onBackClick)

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(
                start = AppSpacing.lg,
                end = AppSpacing.lg,
                top = AppSpacing.sm,
                bottom = AppSpacing.subScreenBottomPadding
            ),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            when (sectionKey) {
                "smart" -> {
                    items(autoCollections, key = { it.id }) { col ->
                        CollectionCard(collection = col, onClick = { onCollectionClick(col) })
                    }
                    item(key = "see_all_bin") {
                        SmartSystemCollectionCard(
                            title = "Recycle Bin",
                            subtitle = "Deleted screenshots",
                            itemCount = deletedCount,
                            icon = AppIcons.Trash,
                            accentColor = PastelCoralRose,
                            lightIconTint = Color(0xFFE11D48),
                            onClick = onNavigateToRecycleBin
                        )
                    }
                    item(key = "see_all_dup") {
                        SmartSystemCollectionCard(
                            title = "Duplicates",
                            subtitle = "Duplicate screenshots",
                            itemCount = duplicateCount,
                            icon = AppIcons.Copy,
                            accentColor = PastelWarmAmber,
                            lightIconTint = Color(0xFFD97706),
                            onClick = onNavigateToDuplicates
                        )
                    }
                    item(key = "see_all_similar") {
                        SmartSystemCollectionCard(
                            title = "Similar Photos",
                            subtitle = "Visually similar shots",
                            itemCount = similarCount,
                            icon = AppIcons.Sparkles,
                            accentColor = PastelSkyCyan,
                            lightIconTint = Color(0xFF0284C7),
                            onClick = onNavigateToSimilarPhotos
                        )
                    }
                    item(key = "see_all_old_images") {
                        SmartSystemCollectionCard(
                            title = "Old Images",
                            subtitle = "Older than 3 months",
                            itemCount = oldImagesCount,
                            icon = AppIcons.History,
                            accentColor = PastelLavenderViolet,
                            lightIconTint = Color(0xFF7C3AED),
                            onClick = onNavigateToOldImages
                        )
                    }
                    item(key = "see_all_compress_photos") {
                        val sizeSub = if (largeImagesTotalBytes > 0L) {
                            val mb = largeImagesTotalBytes / (1024.0 * 1024.0)
                            String.format(java.util.Locale.US, "Over 3 MB • %.0f MB", mb)
                        } else {
                            "Images over 3 MB • Save space"
                        }
                        SmartSystemCollectionCard(
                            title = "Compress Photos",
                            subtitle = sizeSub,
                            itemCount = largeImagesCount,
                            icon = AppIcons.Sparkle,
                            accentColor = PastelMintEmerald,
                            lightIconTint = Color(0xFF059669),
                            onClick = onNavigateToCompressPhotos
                        )
                    }
                    item(key = "see_all_fail") {
                        SmartSystemCollectionCard(
                            title = "Failed",
                            subtitle = "Failed scans",
                            itemCount = failedCount,
                            icon = AppIcons.AlertCircle,
                            accentColor = PastelCoralRose,
                            lightIconTint = Color(0xFFE11D48),
                            onClick = onNavigateToFailed
                        )
                    }
                    item(key = "see_all_blurry") {
                        SmartSystemCollectionCard(
                            title = "Blurry Photos",
                            subtitle = "Out-of-focus shots",
                            itemCount = blurryCount,
                            icon = AppIcons.Sparkle,
                            accentColor = Color(0xFF818CF8),
                            lightIconTint = Color(0xFF4F46E5),
                            onClick = onNavigateToBlurryPhotos
                        )
                    }
                    item(key = "see_all_large_videos") {
                        SmartSystemCollectionCard(
                            title = "Large Videos",
                            subtitle = LargeVideosHelper.cardSubtitle(largeVideosTotalBytes),
                            itemCount = largeVideosCount,
                            icon = Icons.Rounded.VideoLibrary,
                            accentColor = Color(0xFF38BDF8),
                            lightIconTint = Color(0xFF0284C7),
                            onClick = onNavigateToLargeVideos
                        )
                    }
                    item(key = "see_all_saved_notes") {
                        SmartSystemCollectionCard(
                            title = "Saved Notes",
                            subtitle = "Photos with notes or voice memos",
                            itemCount = savedNotesCount,
                            icon = Icons.Rounded.StickyNote2,
                            accentColor = Color(0xFF2DD4BF),
                            lightIconTint = Color(0xFF0D9488),
                            onClick = onNavigateToSavedNotes
                        )
                    }
                    item(key = "see_all_gifs") {
                        SmartSystemCollectionCard(
                            title = "GIFs",
                            subtitle = "Animated GIF images",
                            itemCount = gifsCount,
                            icon = Icons.Rounded.GifBox,
                            accentColor = Color(0xFFF472B6),
                            lightIconTint = Color(0xFFDB2777),
                            onClick = onNavigateToGifs
                        )
                    }
                }
                "albums" -> {
                    items(userCollections, key = { it.id }) { col ->
                        val previews = remember(allActiveItems, col.id) {
                            allActiveItems.filter { col.id in it.collectionIds }.take(4)
                        }
                        AlbumCollageCard(
                            collection = col,
                            previewItems = previews,
                            onClick = { onCollectionClick(col) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                "people" -> {
                    items(people, key = { it.id }) { person ->
                        PersonClusterCard(
                            person = person,
                            onClick = { onPersonClick(person) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                "places" -> {
                    if (places.isEmpty()) {
                        item(key = "see_all_places_empty") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "No Location-Tagged Photos Found",
                                    color = LocalAppColors.current.textSecondary,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    } else {
                        items(places, key = { it.id }) { place ->
                            PlaceClusterCard(
                                place = place,
                                onClick = { onPlaceClick(place) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
                "documents" -> {
                    items(documents, key = { it.id }) { doc ->
                        DocumentCategoryCard(
                            group = doc,
                            onClick = { onDocumentClick(doc) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                "themes" -> {
                    items(themes, key = { it.id }) { themeGroup ->
                        DocumentCategoryCard(
                            group = themeGroup,
                            onClick = { onDocumentClick(themeGroup) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                "moments" -> {
                    items(moments, key = { it.id }) { moment ->
                        MomentHighlightCard(
                            moment = moment,
                            onClick = { onMomentClick(moment) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                "utilities" -> {
                    item(key = "see_all_locked") {
                        SmartSystemCollectionCard(
                            title = "Locked",
                            subtitle = "Hidden & protected",
                            itemCount = hiddenCount,
                            icon = AppIcons.Lock,
                            accentColor = PastelLavenderViolet,
                            lightIconTint = Color(0xFF7C3AED),
                            onClick = onOpenLocked
                        )
                    }
                    item(key = "see_all_archive") {
                        SmartSystemCollectionCard(
                            title = "Archive",
                            subtitle = "Out of main feed",
                            itemCount = archivedCount,
                            icon = AppIcons.Archive,
                            accentColor = PastelMintEmerald,
                            lightIconTint = Color(0xFF059669),
                            onClick = onOpenArchive
                        )
                    }
                    item(key = "see_all_quick_sort") {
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
                            onClick = onOpenQuickSort
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun CachedItemThumbnail(
    item: ScreenshotItem,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val thumbModel = remember(item.id, item.isHidden, item.thumbnailPath, item.vaultFilePath, item.uri) {
        PersistentThumbModel(
            id = item.id,
            uri = item.uri,
            filePath = item.filePath,
            isHidden = item.isHidden,
            vaultFilePath = item.vaultFilePath,
            thumbnailPath = item.thumbnailPath
        )
    }
    val cacheKey = "hub_thumb_${item.id}_${item.dateModified}_${item.sizeBytes}"
    val request = remember(thumbModel, cacheKey) {
        ImageRequest.Builder(context)
            .data(thumbModel)
            .memoryCacheKey(cacheKey)
            .diskCacheKey(cacheKey)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .bitmapConfig(Bitmap.Config.RGB_565)
            .allowHardware(true)
            .size(300, 300)
            .scale(Scale.FILL)
            .crossfade(false)
            .build()
    }
    AsyncImage(
        model = request,
        imageLoader = AppImageLoader.get(context),
        contentDescription = item.filename,
        contentScale = ContentScale.Crop,
        modifier = modifier
    )
}

@Composable
internal fun VideoThumbnailTile(
    video: VideoMediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(14.dp)
    val thumbModel = remember(video.id, video.uri, video.filePath) {
        MediaVideoThumbModel(video.id, video.uri, video.filePath)
    }
    val request = remember(thumbModel) {
        ImageRequest.Builder(context)
            .data(thumbModel)
            .memoryCacheKey("video_thumb_${video.id}")
            .diskCacheKey("video_thumb_${video.id}")
            .bitmapConfig(Bitmap.Config.RGB_565)
            .allowHardware(true)
            .size(300, 300)
            .scale(Scale.FILL)
            .crossfade(false)
            .build()
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(colors.cardFill)
            .border(1.dp, colors.border, shape)
            .clickable(onClick = onClick)
    ) {
        AsyncImage(
            model = request,
            imageLoader = AppImageLoader.get(context),
            contentDescription = video.filename,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(34.dp)
                .clip(CircleShape)
                .background(Color(0x99000000))
                .border(1.dp, Color(0x4DFFFFFF), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = AppIcons.VideoPlay,
                contentDescription = "Play video",
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(6.dp)
                .clip(CircleShape)
                .background(Color(0xB3000000))
                .padding(horizontal = 7.dp, vertical = 2.dp)
        ) {
            Text(
                text = video.formattedDuration,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
            )
        }
    }
}
