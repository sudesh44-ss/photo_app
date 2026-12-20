package com.example.photo.ui.components

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.EditLocationAlt
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.NewLabel
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Share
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.creative.CreatedMediaResult
import com.example.photo.engine.creative.MediaCreationEngine
import com.example.photo.engine.ingestion.BatchDateEditMode
import com.example.photo.model.CategoryItem
import com.example.photo.model.CollectionItem
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.ShareHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Shared action callbacks for Glimpse's Local-First Multi-Select Dock & Top Action Bar across all grid screens.
 */
data class GridMultiSelectActions(
    val categories: List<CategoryItem> = emptyList(),
    val collections: List<CollectionItem> = emptyList(),
    val recentCollectionIds: List<String> = emptyList(),
    val sharedAlbums: List<SharedAlbumTarget> = emptyList(),
    val albumCoverLookup: (CollectionItem) -> ScreenshotItem? = { null },
    val existingTags: List<String> = emptyList(),
    val existingPlaces: List<String> = emptyList(),
    val isArchiveMode: Boolean = false,
    val isHiddenMode: Boolean = false,
    val onAddToCollection: (Set<Long>, String) -> Unit = { _, _ -> },
    val onMoveToCollection: (Set<Long>, String) -> Unit = { _, _ -> },
    val onCreateCollection: (String) -> CollectionItem = { CollectionItem(it, it) },
    val onCreateAlbumWithSelection: (String, Set<Long>) -> Unit = { _, _ -> },
    val onAddToSharedAlbum: (Long, Set<Long>) -> Unit = { _, _ -> },
    val onLaunchVideoMaker: (List<ScreenshotItem>) -> Unit = {},
    val onLaunchAnimation: (List<ScreenshotItem>) -> Unit = {},
    val onLaunchCollage: (List<ScreenshotItem>) -> Unit = {},
    val onLaunchPdfPpt: (List<ScreenshotItem>) -> Unit = {},
    val onCreativeSavedRefresh: () -> Unit = {},
    val onAssignCategory: (Set<Long>, String?) -> Unit = { _, _ -> },
    val onCreateAndAssignCategory: (Set<Long>, String) -> Unit = { _, _ -> },
    val onAddTags: (Set<Long>, List<String>) -> Unit = { _, _ -> },
    val onArchive: (Set<Long>) -> Unit = {},
    val onUnarchive: (Set<Long>) -> Unit = {},
    val onHideLock: (Set<Long>) -> Unit = {},
    val onUnhideUnlock: (Set<Long>) -> Unit = {},
    val onRequireVaultAuthThen: (() -> Unit) -> Unit = { onAuthorized -> onAuthorized() },
    val onSetLocation: (Set<Long>, String?) -> Unit = { _, _ -> },
    val onBatchEditLocationExif: (List<ScreenshotItem>, String?, Pair<Double, Double>?) -> Unit = { _, _, _ -> },
    val onBatchEditDateTime: (List<ScreenshotItem>, BatchDateEditMode, Long, Long) -> Unit = { _, _, _, _ -> },
    val onMoveToRecycleBin: (Set<Long>) -> Unit = {},
    val onPermanentlyDelete: (Set<Long>) -> Unit = {},
    val onQuickCompare: (Long, Long) -> Unit = { _, _ -> }
)

class MultiSelectCoordinator {
    var activeItems by mutableStateOf<List<ScreenshotItem>>(emptyList())
    var activeIds by mutableStateOf<Set<Long>>(emptySet())
    var activeActions by mutableStateOf(GridMultiSelectActions())
    var clearSelectionCallback by mutableStateOf<() -> Unit>({})

    var showCreateSheet by mutableStateOf(false)
    var showCreateAlbumDialog by mutableStateOf(false)
    var showDateTimeDialog by mutableStateOf(false)
    var showLocationDialog by mutableStateOf(false)
    var showTrashConfirm by mutableStateOf(false)
    var showWatermarkDialog by mutableStateOf(false)

    var showCinematicProgress by mutableStateOf(false)
    var cinematicWorking by mutableStateOf(false)
    var cinematicProgress by mutableFloatStateOf(0f)
    var cinematicResult by mutableStateOf<CreatedMediaResult?>(null)

    var undoBannerMessage by mutableStateOf<String?>(null)
    var undoBannerAction by mutableStateOf<(() -> Unit)?>(null)
}

val LocalMultiSelectCoordinator = compositionLocalOf<MultiSelectCoordinator?> { null }

@Composable
fun MultiSelectCoordinatorHost(
    coordinator: MultiSelectCoordinator,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val scope = rememberCoroutineScope()

    val selectedItems = coordinator.activeItems
    val selectedIds = coordinator.activeIds
    val actions = coordinator.activeActions

    if (coordinator.showCreateSheet && selectedIds.isNotEmpty()) {
        MultiSelectCreateSheet(
            selectedCount = selectedIds.size,
            collections = actions.collections,
            recentCollectionIds = actions.recentCollectionIds,
            sharedAlbums = actions.sharedAlbums,
            albumCoverLookup = actions.albumCoverLookup,
            onCreateSelected = { option ->
                when (option) {
                    MultiSelectCreateOption.ALBUM -> {
                        coordinator.showCreateAlbumDialog = true
                    }
                    MultiSelectCreateOption.VIDEO_MAKER -> {
                        if (selectedItems.isNotEmpty()) {
                            actions.onLaunchVideoMaker(selectedItems)
                            coordinator.clearSelectionCallback()
                        }
                    }
                    MultiSelectCreateOption.ANIMATION -> {
                        if (selectedItems.size >= 2) {
                            actions.onLaunchAnimation(selectedItems)
                            coordinator.clearSelectionCallback()
                        } else {
                            Toast.makeText(context, "Select at least 2 photos for Animation", Toast.LENGTH_SHORT).show()
                        }
                    }
                    MultiSelectCreateOption.COLLAGE -> {
                        if (selectedItems.size >= 2) {
                            actions.onLaunchCollage(selectedItems.take(9))
                            coordinator.clearSelectionCallback()
                        } else {
                            Toast.makeText(context, "Select 2 to 9 photos for Collage", Toast.LENGTH_SHORT).show()
                        }
                    }
                    MultiSelectCreateOption.CINEMATIC_PHOTO -> {
                        val target = selectedItems.firstOrNull { !it.isVideo } ?: selectedItems.firstOrNull()
                        if (target == null) {
                            Toast.makeText(context, "Select a photo for Cinematic motion", Toast.LENGTH_SHORT).show()
                        } else {
                            coordinator.cinematicWorking = true
                            coordinator.cinematicProgress = 0.05f
                            coordinator.cinematicResult = null
                            coordinator.showCinematicProgress = true
                            coordinator.clearSelectionCallback()
                            scope.launch {
                                val res = runCatching {
                                    MediaCreationEngine.createCinematicParallaxVideo(
                                        context = context,
                                        item = target,
                                        onProgress = { p -> coordinator.cinematicProgress = p }
                                    )
                                }.getOrNull()
                                coordinator.cinematicWorking = false
                                coordinator.cinematicResult = res
                                if (res != null) {
                                    actions.onCreativeSavedRefresh()
                                }
                            }
                        }
                    }
                }
            },
            onAddToCollection = { colId ->
                actions.onAddToCollection(selectedIds, colId)
                Toast.makeText(context, "Added ${selectedIds.size} items to album", Toast.LENGTH_SHORT).show()
                coordinator.clearSelectionCallback()
            },
            onAddToSharedAlbum = { momentId ->
                actions.onAddToSharedAlbum(momentId, selectedIds)
                Toast.makeText(context, "Added ${selectedIds.size} items to shared album", Toast.LENGTH_SHORT).show()
                coordinator.clearSelectionCallback()
            },
            onDismiss = { coordinator.showCreateSheet = false }
        )
    }

    if (coordinator.showCreateAlbumDialog && selectedIds.isNotEmpty()) {
        CreateAlbumFromSelectionDialog(
            selectedCount = selectedIds.size,
            onConfirmCreate = { title ->
                val targetIds = selectedIds
                coordinator.showCreateAlbumDialog = false
                actions.onCreateAlbumWithSelection(title, targetIds)
                Toast.makeText(context, "Created '$title' with ${targetIds.size} items", Toast.LENGTH_SHORT).show()
                coordinator.clearSelectionCallback()
            },
            onDismiss = { coordinator.showCreateAlbumDialog = false }
        )
    }

    if (coordinator.showCinematicProgress) {
        CinematicPhotoProgressDialog(
            isWorking = coordinator.cinematicWorking,
            progress = coordinator.cinematicProgress,
            result = coordinator.cinematicResult,
            onOpenResult = { MediaCreationEngine.openResultIntent(context, it) },
            onShareResult = { MediaCreationEngine.shareResultIntent(context, it) },
            onDismiss = { coordinator.showCinematicProgress = false }
        )
    }

    if (coordinator.showDateTimeDialog && selectedItems.isNotEmpty()) {
        BatchDateTimeDialog(
            selectedItems = selectedItems,
            onApply = { mode, exactMs, shiftMs ->
                coordinator.showDateTimeDialog = false
                actions.onBatchEditDateTime(selectedItems, mode, exactMs, shiftMs)
                Toast.makeText(context, "Updated date & time for ${selectedItems.size} items", Toast.LENGTH_SHORT).show()
                coordinator.clearSelectionCallback()
            },
            onDismiss = { coordinator.showDateTimeDialog = false }
        )
    }

    if (coordinator.showLocationDialog && selectedItems.isNotEmpty()) {
        BatchLocationExifDialog(
            selectedCount = selectedItems.size,
            existingPlaces = actions.existingPlaces,
            onApplyLocation = { placeName, latLng ->
                coordinator.showLocationDialog = false
                actions.onBatchEditLocationExif(selectedItems, placeName, latLng)
                val msg = if (placeName.isNullOrBlank()) {
                    "Cleared location for ${selectedItems.size} items"
                } else {
                    "Updated location '$placeName' for ${selectedItems.size} items"
                }
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                coordinator.clearSelectionCallback()
            },
            onDismiss = { coordinator.showLocationDialog = false }
        )
    }

    if (coordinator.showTrashConfirm && selectedIds.isNotEmpty()) {
        ConfirmationDialog(
            title = "Move ${selectedIds.size} items to Trash?",
            message = "Selected items will be kept in the Recycle Bin for 30 days before permanent removal.",
            confirmLabel = "Move to Trash",
            onConfirm = {
                val target = selectedIds
                coordinator.showTrashConfirm = false
                actions.onMoveToRecycleBin(target)
                Toast.makeText(context, "Moved ${target.size} items to Trash", Toast.LENGTH_SHORT).show()
                coordinator.clearSelectionCallback()
            },
            onDismiss = { coordinator.showTrashConfirm = false },
            isDestructive = true
        )
    }

    if (coordinator.showWatermarkDialog && selectedItems.isNotEmpty()) {
        com.example.photo.engine.editor.BatchWatermarkDialog(
            items = selectedItems,
            onDismiss = { coordinator.showWatermarkDialog = false },
            onCompleted = { res ->
                coordinator.showWatermarkDialog = false
                Toast.makeText(
                    context,
                    "Stamped ${res.exportedCount} photo(s) to ${res.folderDisplay}",
                    Toast.LENGTH_LONG
                ).show()
                actions.onCreativeSavedRefresh()
                coordinator.clearSelectionCallback()
            }
        )
    }

    // Floating Frosted Undo Snackbar after Move to Archive (100518.jpg)
    val undoMsg = coordinator.undoBannerMessage
    if (undoMsg != null) {
        androidx.compose.runtime.LaunchedEffect(undoMsg) {
            delay(4000L)
            coordinator.undoBannerMessage = null
            coordinator.undoBannerAction = null
        }
        Box(
            modifier = modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 22.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                shape = CircleShape,
                color = if (colors.isDark) Color(0xF214161C) else colors.surfaceElevated,
                border = BorderStroke(1.dp, colors.border),
                shadowElevation = 8.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = undoMsg,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Medium
                        )
                    )
                    Text(
                        text = "Undo",
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = Color(0xFF3B82F6),
                            fontWeight = FontWeight.Bold
                        ),
                        modifier = Modifier.clickable {
                            val act = coordinator.undoBannerAction
                            coordinator.undoBannerMessage = null
                            coordinator.undoBannerAction = null
                            act?.invoke()
                        }
                    )
                }
            }
        }
    }
}

/**
 * Contextual Multi-Select Top Action Bar (`100516.jpg` & `103446.jpg`) across all grid screens:
 * - Left: `✕` (clear selection) + live count (`"9 selected"`)
 * - Right: `Share`, `+` (Create / Add to Album sheet), `⋮` (Batch Metadata & Vault menu)
 *   (No duplicate Delete/Bin icon in the top bar — Delete stays cleanly in the bottom floating pill.)
 */
@Composable
fun SelectionTopBar(
    selectedCount: Int,
    totalCount: Int,
    onCloseSelection: () -> Unit,
    onSelectAllToggle: () -> Unit,
    modifier: Modifier = Modifier,
    overrideSelectedItems: List<ScreenshotItem>? = null,
    onShareOverride: (() -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER")
    onTrashOverride: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val coordinator = LocalMultiSelectCoordinator.current
    val allSelected = totalCount > 0 && selectedCount >= totalCount
    var showOverflowMenu by remember { mutableStateOf(false) }

    val barBg = if (colors.isDark) Color(0xF5000000) else colors.background
    val iconSurfaceBg = if (colors.isDark) Color(0xFF141519) else colors.cardFill

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(barBg)
            .statusBarsPadding()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onCloseSelection,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(iconSurfaceBg)
                    .border(1.dp, colors.border, CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Clear selection",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(19.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "$selectedCount selected",
                color = colors.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (selectedCount == 2 && coordinator != null && coordinator.activeItems.size == 2) {
                IconButton(
                    onClick = {
                        val first = coordinator.activeItems[0]
                        val second = coordinator.activeItems[1]
                        coordinator.clearSelectionCallback()
                        coordinator.activeActions.onQuickCompare(first.id, second.id)
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Compare,
                        contentDescription = "Quick-Compare Split",
                        tint = Color(0xFF38BDF8),
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
            IconButton(
                onClick = {
                    if (onShareOverride != null) {
                        onShareOverride()
                    } else if (coordinator != null && coordinator.activeItems.isNotEmpty()) {
                        ShareHelper.shareImages(context, coordinator.activeItems)
                        coordinator.clearSelectionCallback()
                    } else if (!overrideSelectedItems.isNullOrEmpty()) {
                        ShareHelper.shareImages(context, overrideSelectedItems)
                        onCloseSelection()
                    }
                }
            ) {
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = "Share selected",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(21.dp)
                )
            }

            IconButton(
                onClick = {
                    if (coordinator != null && coordinator.activeIds.isNotEmpty()) {
                        coordinator.showCreateSheet = true
                    } else {
                        Toast.makeText(context, "Select items first", Toast.LENGTH_SHORT).show()
                    }
                }
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Add to or create",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(24.dp)
                )
            }

            Box {
                IconButton(onClick = { showOverflowMenu = true }) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "More batch actions",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(21.dp)
                    )
                }

                MultiSelectOverflowMenu(
                    expanded = showOverflowMenu,
                    onDismiss = { showOverflowMenu = false },
                    isArchiveMode = coordinator?.activeActions?.isArchiveMode == true,
                    isHiddenMode = coordinator?.activeActions?.isHiddenMode == true,
                    allSelected = allSelected,
                    onEditDateTimeClick = {
                        if (coordinator != null && coordinator.activeItems.isNotEmpty()) {
                            coordinator.showDateTimeDialog = true
                        }
                    },
                    onEditLocationClick = {
                        if (coordinator != null && coordinator.activeItems.isNotEmpty()) {
                            coordinator.showLocationDialog = true
                        }
                    },
                    onArchiveClick = {
                        val c = coordinator ?: return@MultiSelectOverflowMenu
                        val targetIds = c.activeIds
                        if (targetIds.isEmpty()) return@MultiSelectOverflowMenu
                        val act = c.activeActions
                        if (act.isArchiveMode) {
                            act.onUnarchive(targetIds)
                            c.clearSelectionCallback()
                            c.undoBannerMessage = "Restored ${targetIds.size} from Archive"
                            c.undoBannerAction = { act.onArchive(targetIds) }
                        } else {
                            act.onArchive(targetIds)
                            c.clearSelectionCallback()
                            c.undoBannerMessage = "${targetIds.size} moved to Archive"
                            c.undoBannerAction = { act.onUnarchive(targetIds) }
                        }
                    },
                    onLockedFolderClick = {
                        val c = coordinator ?: return@MultiSelectOverflowMenu
                        val targetIds = c.activeIds
                        if (targetIds.isEmpty()) return@MultiSelectOverflowMenu
                        val act = c.activeActions
                        if (act.isHiddenMode) {
                            act.onUnhideUnlock(targetIds)
                            Toast.makeText(context, "Restored ${targetIds.size} from Locked Folder", Toast.LENGTH_SHORT).show()
                            c.clearSelectionCallback()
                        } else {
                            act.onRequireVaultAuthThen {
                                act.onHideLock(targetIds)
                                Toast.makeText(context, "Moved ${targetIds.size} to Locked Folder", Toast.LENGTH_SHORT).show()
                                c.clearSelectionCallback()
                            }
                        }
                    },
                    onWatermarkClick = {
                        if (coordinator != null && coordinator.activeItems.isNotEmpty()) {
                            coordinator.showWatermarkDialog = true
                        }
                    },
                    onSelectAllToggle = onSelectAllToggle
                )
            }
        }
    }
}

@Composable
private fun MultiSelectBarActionButton(
    label: String,
    icon: ImageVector,
    tint: Color,
    pressedTint: Color = tint,
    labelColor: Color? = null,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val effectiveTint = if (isPressed) pressedTint else tint
    val pillHighlight = if (isPressed) {
        if (pressedTint != tint) pressedTint.copy(alpha = 0.14f)
        else if (colors.isDark) Color.White.copy(alpha = 0.10f)
        else Color.Black.copy(alpha = 0.06f)
    } else {
        Color.Transparent
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(pillHighlight)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = effectiveTint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            color = if (isPressed) effectiveTint else (labelColor ?: colors.textSecondary),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * Compact floating Frosted Liquid Glass Pill bottom action bar for Multi-Select Mode (`103446.jpg`).
 */
@Composable
fun GlimpseMultiSelectDock(
    isVisible: Boolean,
    selectedItems: List<ScreenshotItem>,
    selectedIds: Set<Long>,
    actions: GridMultiSelectActions,
    onClearSelection: () -> Unit,
    extraActionLabel: String? = null,
    extraActionIcon: ImageVector? = null,
    onExtraActionClick: ((Set<Long>) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coordinator = LocalMultiSelectCoordinator.current
    if (isVisible && selectedIds.isNotEmpty()) {
        SideEffect {
            coordinator?.activeItems = selectedItems
            coordinator?.activeIds = selectedIds
            coordinator?.activeActions = actions
            coordinator?.clearSelectionCallback = onClearSelection
        }
    }
    DisposableEffect(isVisible) {
        onDispose {
            if (coordinator != null && !isVisible) {
                coordinator.activeIds = emptySet()
                coordinator.activeItems = emptyList()
            }
        }
    }
    var showAlbumDialog by remember { mutableStateOf(false) }
    var initialAlbumMoveMode by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showTagCategoryDialog by remember { mutableStateOf(false) }
    var showLocationDialog by remember { mutableStateOf(false) }
    var showBinConfirm by remember { mutableStateOf(false) }
    var showDeleteForeverConfirm by remember { mutableStateOf(false) }

    AnimatedVisibility(
        visible = isVisible && selectedIds.isNotEmpty(),
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
        modifier = modifier
    ) {
        val colors = LocalAppColors.current
        val dockBg = if (colors.isDark) Color(0xFF141418).copy(alpha = 0.86f) else Color(0xFFFDFDFE).copy(alpha = 0.94f)
        val topLitBorder = Brush.verticalGradient(
            colors = if (colors.isDark) {
                listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.06f))
            } else {
                listOf(Color(0x28000000), Color(0x0E000000))
            }
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .then(
                        if (extraActionLabel != null && extraActionIcon != null && onExtraActionClick != null) {
                            Modifier
                                .fillMaxWidth(0.94f)
                                .widthIn(min = 280.dp, max = 380.dp)
                        } else {
                            Modifier
                                .fillMaxWidth(0.84f)
                                .widthIn(min = 248.dp, max = 340.dp)
                        }
                    ),
                color = dockBg,
                shape = RoundedCornerShape(36.dp),
                border = BorderStroke(1.dp, topLitBorder),
                shadowElevation = 12.dp
            ) {
                // Compact 3-Action Floating Pill (`Share`, `Delete`, `More ⋮` — 103446.jpg)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (extraActionLabel != null && extraActionIcon != null && onExtraActionClick != null) {
                        MultiSelectBarActionButton(
                            label = extraActionLabel,
                            icon = extraActionIcon,
                            tint = colors.textPrimary,
                            onClick = {
                                onExtraActionClick(selectedIds)
                                onClearSelection()
                            }
                        )
                    }

                    MultiSelectBarActionButton(
                        label = "Share",
                        icon = Icons.Outlined.Share,
                        tint = colors.textPrimary,
                        onClick = {
                            if (selectedItems.isNotEmpty()) {
                                ShareHelper.shareImages(context, selectedItems)
                            }
                            onClearSelection()
                        }
                    )

                    MultiSelectBarActionButton(
                        label = "Delete",
                        icon = Icons.Outlined.Delete,
                        tint = if (colors.isDark) Color(0xFFFCA5A5) else Color(0xFFDC2626),
                        pressedTint = Color(0xFFF87171),
                        labelColor = if (colors.isDark) Color(0xFFFCA5A5).copy(alpha = 0.88f) else Color(0xFFDC2626),
                        onClick = { showBinConfirm = true }
                    )

                    Box {
                        MultiSelectBarActionButton(
                            label = "More",
                            icon = Icons.Rounded.MoreVert,
                            tint = colors.textPrimary,
                            onClick = { showMoreMenu = true }
                        )

                    val menuBg = if (colors.isDark) Color(0xF5121318) else Color(0xFFFDFDFE)
                    DropdownMenu(
                        expanded = showMoreMenu,
                        onDismissRequest = { showMoreMenu = false },
                        containerColor = menuBg,
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.background(menuBg, RoundedCornerShape(20.dp))
                    ) {
                        DropdownMenuItem(
                            text = { Text("Collage", color = colors.textPrimary, fontWeight = FontWeight.Medium) },
                            leadingIcon = { Icon(Icons.Outlined.GridView, null, tint = colors.textPrimary, modifier = Modifier.size(19.dp)) },
                            colors = MenuDefaults.itemColors(textColor = colors.textPrimary),
                            onClick = {
                                showMoreMenu = false
                                val photosOnly = selectedItems.filterNot { it.isVideo }
                                if (photosOnly.size >= 2) {
                                    actions.onLaunchCollage(photosOnly.take(9))
                                    onClearSelection()
                                } else {
                                    Toast.makeText(context, "Select 2 to 9 photos for Collage", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Generate PDF/PPT", color = colors.textPrimary, fontWeight = FontWeight.Medium) },
                            leadingIcon = { Icon(Icons.Outlined.Description, null, tint = colors.textPrimary, modifier = Modifier.size(19.dp)) },
                            colors = MenuDefaults.itemColors(textColor = colors.textPrimary),
                            onClick = {
                                showMoreMenu = false
                                val photosOnly = selectedItems.filterNot { it.isVideo }
                                if (photosOnly.isNotEmpty()) {
                                    actions.onLaunchPdfPpt(photosOnly.take(40))
                                    onClearSelection()
                                } else {
                                    Toast.makeText(context, "Select at least 1 photo", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Video clips", color = colors.textPrimary, fontWeight = FontWeight.Medium) },
                            leadingIcon = { Icon(Icons.Outlined.Movie, null, tint = colors.textPrimary, modifier = Modifier.size(19.dp)) },
                            colors = MenuDefaults.itemColors(textColor = colors.textPrimary),
                            onClick = {
                                showMoreMenu = false
                                if (selectedItems.isNotEmpty()) {
                                    actions.onLaunchVideoMaker(selectedItems)
                                    onClearSelection()
                                }
                            }
                        )
                        HorizontalDivider(color = colors.borderSubtle)
                        DropdownMenuItem(
                            text = { Text("Copy to album", color = colors.textPrimary, fontWeight = FontWeight.Medium) },
                            leadingIcon = { Icon(Icons.Outlined.LibraryAdd, null, tint = colors.textPrimary, modifier = Modifier.size(19.dp)) },
                            colors = MenuDefaults.itemColors(textColor = colors.textPrimary),
                            onClick = {
                                showMoreMenu = false
                                initialAlbumMoveMode = false
                                showAlbumDialog = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Move to album", color = colors.textPrimary, fontWeight = FontWeight.Medium) },
                            leadingIcon = { Icon(Icons.Outlined.Folder, null, tint = colors.textPrimary, modifier = Modifier.size(19.dp)) },
                            colors = MenuDefaults.itemColors(textColor = colors.textPrimary),
                            onClick = {
                                showMoreMenu = false
                                initialAlbumMoveMode = true
                                showAlbumDialog = true
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (actions.isHiddenMode) "Unhide" else "Hide",
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (actions.isHiddenMode) Icons.Outlined.LockOpen else Icons.Outlined.Lock,
                                    contentDescription = null,
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(19.dp)
                                )
                            },
                            colors = MenuDefaults.itemColors(textColor = colors.textPrimary),
                            onClick = {
                                showMoreMenu = false
                                val target = selectedIds
                                if (actions.isHiddenMode) {
                                    actions.onUnhideUnlock(target)
                                    Toast.makeText(context, "Unhidden ${target.size} items", Toast.LENGTH_SHORT).show()
                                    onClearSelection()
                                } else {
                                    actions.onRequireVaultAuthThen {
                                        actions.onHideLock(target)
                                        Toast.makeText(context, "Moved ${target.size} items to Locked Vault", Toast.LENGTH_SHORT).show()
                                        onClearSelection()
                                    }
                                }
                            }
                        )
                        HorizontalDivider(color = colors.borderSubtle)
                        DropdownMenuItem(
                            text = { Text("Tag & Category", color = colors.textSecondary) },
                            leadingIcon = { Icon(Icons.Outlined.NewLabel, null, tint = colors.textSecondary, modifier = Modifier.size(19.dp)) },
                            onClick = {
                                showMoreMenu = false
                                showTagCategoryDialog = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(if (actions.isArchiveMode) "Unarchive" else "Archive", color = colors.textSecondary) },
                            leadingIcon = {
                                Icon(
                                    if (actions.isArchiveMode) Icons.Outlined.Unarchive else Icons.Outlined.Archive,
                                    null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(19.dp)
                                )
                            },
                            onClick = {
                                showMoreMenu = false
                                val target = selectedIds
                                if (actions.isArchiveMode) {
                                    actions.onUnarchive(target)
                                    Toast.makeText(context, "Restored ${target.size} from Archive", Toast.LENGTH_SHORT).show()
                                } else {
                                    actions.onArchive(target)
                                    if (coordinator != null) {
                                        coordinator.undoBannerMessage = "${target.size} moved to Archive"
                                        coordinator.undoBannerAction = { actions.onUnarchive(target) }
                                    }
                                }
                                onClearSelection()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Edit Location", color = colors.textSecondary) },
                            leadingIcon = { Icon(Icons.Outlined.EditLocationAlt, null, tint = colors.textSecondary, modifier = Modifier.size(19.dp)) },
                            onClick = {
                                showMoreMenu = false
                                showLocationDialog = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Delete Forever", color = Color(0xFFEF4444)) },
                            leadingIcon = { Icon(Icons.Outlined.DeleteForever, null, tint = Color(0xFFEF4444), modifier = Modifier.size(19.dp)) },
                            onClick = {
                                showMoreMenu = false
                                showDeleteForeverConfirm = true
                            }
                        )
                    }
                }
            }
        }
    }
    }

    if (showAlbumDialog && selectedIds.isNotEmpty()) {
        BulkCollectionDialog(
            selectedCount = selectedIds.size,
            collections = actions.collections,
            initialMoveMode = initialAlbumMoveMode,
            onAddToCollection = { colId ->
                actions.onAddToCollection(selectedIds, colId)
                onClearSelection()
            },
            onMoveToCollection = { colId ->
                actions.onMoveToCollection(selectedIds, colId)
                onClearSelection()
            },
            onCreateCollection = actions.onCreateCollection,
            onDismiss = { showAlbumDialog = false }
        )
    }

    if (showTagCategoryDialog && selectedIds.isNotEmpty()) {
        BulkCategoryTagDialog(
            selectedCount = selectedIds.size,
            categories = actions.categories,
            allExistingTags = actions.existingTags,
            onAssignCategory = { catId ->
                actions.onAssignCategory(selectedIds, catId)
                onClearSelection()
            },
            onCreateAndAssignCategory = { catName ->
                actions.onCreateAndAssignCategory(selectedIds, catName)
                onClearSelection()
            },
            onAddTags = { tags ->
                actions.onAddTags(selectedIds, tags)
                onClearSelection()
            },
            onDismiss = { showTagCategoryDialog = false }
        )
    }

    if (showLocationDialog && selectedIds.isNotEmpty()) {
        EditLocationDialog(
            selectedCount = selectedIds.size,
            existingPlaces = actions.existingPlaces,
            onApplyLocation = { placeName ->
                actions.onSetLocation(selectedIds, placeName)
                val msg = if (placeName.isNullOrBlank()) {
                    "Cleared place tag for ${selectedIds.size} items"
                } else {
                    "Assigned place '$placeName' to ${selectedIds.size} items"
                }
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                showLocationDialog = false
                onClearSelection()
            },
            onDismiss = { showLocationDialog = false }
        )
    }

    if (showBinConfirm && selectedIds.isNotEmpty()) {
        ConfirmationDialog(
            title = "Move ${selectedIds.size} items to Recycle Bin?",
            message = "Selected screenshots and photos will be kept in the Recycle Bin for 30 days before permanent removal.",
            confirmLabel = "Move to Bin",
            onConfirm = {
                val target = selectedIds
                showBinConfirm = false
                actions.onMoveToRecycleBin(target)
                Toast.makeText(context, "Moved ${target.size} items to Recycle Bin", Toast.LENGTH_SHORT).show()
                onClearSelection()
            },
            onDismiss = { showBinConfirm = false },
            isDestructive = true
        )
    }

    if (showDeleteForeverConfirm && selectedIds.isNotEmpty()) {
        ConfirmationDialog(
            title = "Delete ${selectedIds.size} items forever?",
            message = "This will permanently delete the selected media from device storage. This action cannot be undone.",
            confirmLabel = "Delete Forever",
            onConfirm = {
                val target = selectedIds
                showDeleteForeverConfirm = false
                actions.onPermanentlyDelete(target)
                onClearSelection()
            },
            onDismiss = { showDeleteForeverConfirm = false },
            isDestructive = true
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditLocationDialog(
    selectedCount: Int,
    existingPlaces: List<String>,
    onApplyLocation: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    var locationInput by remember { mutableStateOf("") }
    val suggestedPlaces = remember(existingPlaces) {
        (existingPlaces + listOf("Home", "Work", "Travel")).distinct().take(10)
    }
    val colors = LocalAppColors.current

    com.example.photo.ui.components.GlimpseAlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF141416),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.EditLocationAlt, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Edit Location ($selectedCount)", color = Color.White, fontWeight = FontWeight.SemiBold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = locationInput,
                    onValueChange = { locationInput = it },
                    label = { Text("City, Place or Tag", color = Color(0xFFA1A1AA)) },
                    placeholder = { Text("e.g., Shahdol, Rewa, Campus", color = Color(0xFF71717A)) },
                    singleLine = true,
                    shape = RoundedCornerShape(AppRadii.card),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Color.White,
                        unfocusedBorderColor = Color(0x33FFFFFF),
                        cursorColor = Color.White
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                if (suggestedPlaces.isNotEmpty()) {
                    Text("Places & Quick Tags", color = Color(0xFFA1A1AA), fontSize = 12.sp)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        suggestedPlaces.forEach { place ->
                            val selected = locationInput.equals(place, ignoreCase = true)
                            Surface(
                                shape = CircleShape,
                                color = if (selected) Color.White else Color(0xFF1F2024),
                                border = BorderStroke(1.dp, if (selected) Color.White else Color(0x33FFFFFF)),
                                modifier = Modifier.clickable { locationInput = place }
                            ) {
                                Text(
                                    text = place,
                                    color = if (selected) Color.Black else Color.White,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = locationInput.isNotBlank(),
                onClick = { onApplyLocation(locationInput.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = colors.primaryButtonFill, contentColor = colors.primaryButtonContent)
            ) {
                Text("Save Place", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { onApplyLocation(null) }) {
                    Text("Clear Place", color = Color(0xFFF87171))
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = Color(0xFFA1A1AA))
                }
            }
        }
    )
}
