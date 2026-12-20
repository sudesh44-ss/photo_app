package com.example.photo.ui.screens.collections

import android.graphics.Bitmap
import android.net.Uri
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
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.HideImage
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.example.photo.data.PersonCluster
import com.example.photo.data.computeAppearanceSubClusters
import com.example.photo.model.ScreenshotItem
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
import com.example.photo.util.AppImageLoader
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

private data class ClusterUndoState(
    val personId: Long,
    val message: String,
    val links: List<Pair<Long, String>>
)

/**
 * Google Photos-style Person Detail Screen:
 * - Centered 96.dp circular face avatar hero header (custom feature photo or auto face crop)
 * - Interactive "Add a name" pill or editable name header with autocomplete suggestions
 * - 3-dot (⋮) Overflow Menu with all 7 Google Photos-style management actions + Merge & Hide
 * - 3-column photo grid wired to ViewerScreen + multi-select cluster removal with Undo
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonDetailScreen(
    person: PersonCluster?,
    otherPeople: List<PersonCluster>,
    existingNames: List<String>,
    onRenamePerson: (Long, String?) -> Unit,
    onHidePerson: (Long) -> Unit,
    onMergeWithPerson: (Long, Long) -> Unit,
    onRemoveImagesFromPerson: (Set<Long>, Long) -> Unit,
    onRemoveImagesWithUndo: suspend (Set<Long>, Long) -> List<Pair<Long, String>> = { ids, pid ->
        onRemoveImagesFromPerson(ids, pid)
        emptyList()
    },
    onRestoreRemovedImages: (Long, List<Pair<Long, String>>) -> Unit = { _, _ -> },
    onSetFeaturePhoto: (Long, String?) -> Unit = { _, _ -> },
    onSetHideFromMemories: (Long, Boolean) -> Unit = { _, _ -> },
    onSetPersonGender: (Long, com.example.photo.engine.ai.FaceGender) -> Unit = { _, _ -> },
    myFaceClusterId: Long? = null,
    onSetMyFaceClusterId: (Long?) -> Unit = {},
    onEnrollMyFaceFromUri: (android.net.Uri, (com.example.photo.engine.ai.FaceClusteringEngine.MyFaceEnrollmentResult) -> Unit) -> Unit = { _, _ -> },
    onEnrollMyFaceFromBitmap: (android.graphics.Bitmap, (com.example.photo.engine.ai.FaceClusteringEngine.MyFaceEnrollmentResult) -> Unit) -> Unit = { _, _ -> },
    onScanFacesNow: () -> Unit = {},
    onNavigateToHiddenFolders: () -> Unit = {},
    onLoadSimilarUnnamed: suspend (Long) -> List<Pair<PersonCluster, Float>> = { emptyList() },
    onExportFeedbackLog: suspend (Long, String) -> File? = { _, _ -> null },
    onDeleteSelected: (Set<Long>) -> Unit,
    onScreenshotWithContextClick: (ScreenshotItem, List<ScreenshotItem>) -> Unit,
    onBackClick: () -> Unit,
    multiSelectActions: GridMultiSelectActions? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalAppColors.current
    val isDark = colors.isDark
    val sheetBg = if (!isDark) Color(0xFFFFFFFF) else if (colors.isAmoled) Color(0xFF0E0E12) else colors.surfaceElevated
    val cardBg = if (!isDark) Color(0xFFF3F4F6) else Color(0xFF17181C)
    val cardBorder = if (!isDark) Color(0x18000000) else Color(0x28FFFFFF)

    var selectedIds by remember { mutableStateOf(emptySet<Long>()) }
    var isClusterRemovalMode by remember { mutableStateOf(false) }
    val isSelectionMode = selectedIds.isNotEmpty() || isClusterRemovalMode
    var showMenu by remember { mutableStateOf(false) }
    var showNameDialog by remember { mutableStateOf(false) }
    var showRemoveNameConfirm by remember { mutableStateOf(false) }
    var showFeaturePhotoSheet by remember { mutableStateOf(false) }
    var showMergeDialog by remember { mutableStateOf(false) }
    var showHideConfirm by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showMissingPhotosSheet by remember { mutableStateOf(false) }
    var showHelpFeedbackSheet by remember { mutableStateOf(false) }
    var showChangeMyFaceSheet by remember { mutableStateOf(false) }
    val isMyFace = person != null && (person.isCurrentUser || myFaceClusterId == person.personId)

    var statusBannerText by remember { mutableStateOf<String?>(null) }
    var undoBannerState by remember { mutableStateOf<ClusterUndoState?>(null) }
    var similarUnnamed by remember { mutableStateOf<List<Pair<PersonCluster, Float>>>(emptyList()) }

    LaunchedEffect(statusBannerText) {
        if (statusBannerText != null) {
            delay(2800L)
            statusBannerText = null
        }
    }
    LaunchedEffect(undoBannerState) {
        if (undoBannerState != null) {
            delay(5000L)
            undoBannerState = null
        }
    }
    LaunchedEffect(showMissingPhotosSheet, person?.personId) {
        if (showMissingPhotosSheet && person != null) {
            similarUnnamed = onLoadSimilarUnnamed(person.personId)
        }
    }

    val photos = person?.items.orEmpty()
    val lookSubClusters = remember(photos) { computeAppearanceSubClusters(photos) }
    var selectedLookId by remember(person?.personId) { mutableStateOf<String?>(null) }
    val displayedPhotos = remember(photos, lookSubClusters, selectedLookId) {
        if (selectedLookId == null || lookSubClusters.size < 2) {
            photos
        } else {
            lookSubClusters.find { it.subClusterId == selectedLookId }?.items ?: photos
        }
    }

    LaunchedEffect(lookSubClusters) {
        if (selectedLookId != null && lookSubClusters.none { it.subClusterId == selectedLookId }) {
            selectedLookId = null
        }
    }

    LaunchedEffect(displayedPhotos) {
        if (selectedIds.isNotEmpty()) {
            val valid = displayedPhotos.map { it.id }.toSet()
            selectedIds = selectedIds.intersect(valid)
        }
    }

    BackHandler(enabled = isSelectionMode) {
        selectedIds = emptySet()
        isClusterRemovalMode = false
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        FrostedHeaderGridScaffold(
            featherHeight = 34.dp,
            gridTopGap = 20.dp,
            initialHeaderHeightEstimate = when {
                person == null -> 96.dp
                lookSubClusters.size >= 2 -> 296.dp
                else -> 248.dp
            },
            surfaceBg = colors.background,
            header = {
                if (isSelectionMode) {
                    SelectionTopBar(
                        selectedCount = selectedIds.size,
                        totalCount = displayedPhotos.size,
                        onCloseSelection = {
                            selectedIds = emptySet()
                            isClusterRemovalMode = false
                        },
                        onSelectAllToggle = {
                            selectedIds = if (selectedIds.size >= displayedPhotos.size) {
                                emptySet()
                            } else {
                                displayedPhotos.map { it.id }.toSet()
                            }
                        }
                    )
                    if (isClusterRemovalMode && person != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = cardBg,
                                border = BorderStroke(1.dp, cardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Select photos to remove from ${person.displayName} (original device photos stay safe)",
                                    color = colors.textSecondary,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                } else {
                    GlassTopBar(
                        title = if (person != null) {
                            com.example.photo.data.formatPersonDisplayLabel(person.name, isMyFace)
                        } else {
                            "Person"
                        },
                        onBackClick = onBackClick,
                        actions = {
                            if (person != null) {
                                Box {
                                    IconButton(onClick = { showMenu = true }) {
                                        Icon(
                                            imageVector = AppIcons.MoreVert,
                                            contentDescription = "Person options",
                                            tint = colors.textPrimary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    val menuContainerColor = if (!colors.isDark) Color(0xFFFFFFFF) else if (colors.isAmoled) Color(0xFF141416) else Color(0xFF1C1F24)
                                    DropdownMenu(
                                        expanded = showMenu,
                                        onDismissRequest = { showMenu = false },
                                        shape = RoundedCornerShape(18.dp),
                                        containerColor = menuContainerColor,
                                        border = BorderStroke(1.dp, colors.border)
                                    ) {
                                        if (photos.isNotEmpty()) {
                                            DropdownMenuItem(
                                                text = { Text("Change feature photo...", color = colors.textPrimary) },
                                                leadingIcon = { Icon(Icons.Outlined.PhotoCamera, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(18.dp)) },
                                                onClick = {
                                                    showMenu = false
                                                    showFeaturePhotoSheet = true
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Remove photos...", color = colors.textPrimary) },
                                                leadingIcon = { Icon(Icons.Outlined.HideImage, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(18.dp)) },
                                                onClick = {
                                                    showMenu = false
                                                    selectedIds = emptySet()
                                                    isClusterRemovalMode = true
                                                }
                                            )
                                        }
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = if (person.hideFromMemories) "Show in memories" else "Stop showing more in memories",
                                                    color = colors.textPrimary
                                                )
                                            },
                                            leadingIcon = { Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(18.dp)) },
                                            onClick = {
                                                showMenu = false
                                                val nextHidden = !person.hideFromMemories
                                                onSetHideFromMemories(person.personId, nextHidden)
                                                statusBannerText = if (nextHidden) {
                                                    "${person.displayName} won't appear in Memories"
                                                } else {
                                                    "${person.displayName} will appear in Memories"
                                                }
                                            }
                                        )
                                        HorizontalDivider(color = cardBorder, modifier = Modifier.padding(vertical = 2.dp))
                                        if (isMyFace) {
                                            DropdownMenuItem(
                                                text = { Text("Change My Face", color = colors.textPrimary) },
                                                leadingIcon = { Icon(Icons.Outlined.Face, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(18.dp)) },
                                                onClick = {
                                                    showMenu = false
                                                    showChangeMyFaceSheet = true
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Unpin My Face", color = colors.textPrimary) },
                                                leadingIcon = { Icon(Icons.Outlined.Close, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(18.dp)) },
                                                onClick = {
                                                    showMenu = false
                                                    onSetMyFaceClusterId(null)
                                                    statusBannerText = "Unpinned My Face"
                                                }
                                            )
                                        } else {
                                            DropdownMenuItem(
                                                text = { Text("Set as My Face", color = colors.textPrimary) },
                                                leadingIcon = { Icon(Icons.Outlined.Face, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(18.dp)) },
                                                onClick = {
                                                    showMenu = false
                                                    onSetMyFaceClusterId(person.personId)
                                                    statusBannerText = "Pinned as My Face"
                                                }
                                            )
                                        }
                                        HorizontalDivider(color = cardBorder, modifier = Modifier.padding(vertical = 2.dp))
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = if (person.isNamed) "Edit name label" else "Add a name",
                                                    color = colors.textPrimary
                                                )
                                            },
                                            leadingIcon = { Icon(Icons.Outlined.DriveFileRenameOutline, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(18.dp)) },
                                            onClick = {
                                                showMenu = false
                                                showNameDialog = true
                                            }
                                        )
                                        if (person.isNamed) {
                                            DropdownMenuItem(
                                                text = { Text("Remove name label", color = colors.textPrimary) },
                                                leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(18.dp)) },
                                                onClick = {
                                                    showMenu = false
                                                    showRemoveNameConfirm = true
                                                }
                                            )
                                        }
                                        if (otherPeople.isNotEmpty()) {
                                            DropdownMenuItem(
                                                text = { Text("Merge with...", color = colors.textPrimary) },
                                                leadingIcon = { Icon(AppIcons.Merge, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(18.dp)) },
                                                onClick = {
                                                    showMenu = false
                                                    showMergeDialog = true
                                                }
                                            )
                                        }
                                        HorizontalDivider(color = cardBorder, modifier = Modifier.padding(vertical = 2.dp))
                                        DropdownMenuItem(
                                            text = { Text("Mark as Male", color = colors.textPrimary) },
                                            leadingIcon = { Icon(AppIcons.Person, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(18.dp)) },
                                            trailingIcon = if (person.gender == com.example.photo.engine.ai.FaceGender.MALE) {
                                                { Icon(Icons.Rounded.Check, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(16.dp)) }
                                            } else null,
                                            onClick = {
                                                showMenu = false
                                                onSetPersonGender(person.personId, com.example.photo.engine.ai.FaceGender.MALE)
                                                statusBannerText = "Tagged ${person.displayName} as Male"
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Mark as Female", color = colors.textPrimary) },
                                            leadingIcon = { Icon(AppIcons.Person, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(18.dp)) },
                                            trailingIcon = if (person.gender == com.example.photo.engine.ai.FaceGender.FEMALE) {
                                                { Icon(Icons.Rounded.Check, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(16.dp)) }
                                            } else null,
                                            onClick = {
                                                showMenu = false
                                                onSetPersonGender(person.personId, com.example.photo.engine.ai.FaceGender.FEMALE)
                                                statusBannerText = "Tagged ${person.displayName} as Female"
                                            }
                                        )
                                        HorizontalDivider(color = cardBorder, modifier = Modifier.padding(vertical = 2.dp))
                                        DropdownMenuItem(
                                            text = { Text("Can't find your photo or video?", color = colors.textPrimary) },
                                            leadingIcon = { Icon(Icons.Outlined.ImageSearch, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(18.dp)) },
                                            onClick = {
                                                showMenu = false
                                                showMissingPhotosSheet = true
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Help & feedback", color = colors.textPrimary) },
                                            leadingIcon = { Icon(Icons.AutoMirrored.Outlined.HelpOutline, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(18.dp)) },
                                            onClick = {
                                                showMenu = false
                                                showHelpFeedbackSheet = true
                                            }
                                        )
                                        HorizontalDivider(color = cardBorder, modifier = Modifier.padding(vertical = 2.dp))
                                        DropdownMenuItem(
                                            text = { Text("Hide person", color = Color(0xFFF87171)) },
                                            leadingIcon = { Icon(AppIcons.VisibilityOff, contentDescription = null, tint = Color(0xFFF87171), modifier = Modifier.size(18.dp)) },
                                            onClick = {
                                                showMenu = false
                                                showHideConfirm = true
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    )
                }

                if (person != null) {
                    // Google Photos-style Top Hero Header seamlessly blending into the photo grid below
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = AppSpacing.lg, end = AppSpacing.lg, top = 12.dp, bottom = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        PersonCircularAvatar(
                            avatarPath = person.effectiveAvatarPath,
                            fallbackItem = person.coverItem,
                            sizeDp = 96
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.cardFill)
                                .border(1.dp, colors.border, CircleShape)
                                .clickable { showNameDialog = true }
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (person.isNamed) person.name!! else "Add a name",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary
                                    )
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = AppIcons.Edit,
                                    contentDescription = "Edit name",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = "${photos.size} photo${if (photos.size == 1) "" else "s"}",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 12.sp,
                                color = colors.textSecondary
                            )
                        )

                        if (lookSubClusters.size >= 2) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val allSelected = selectedLookId == null
                                LookFilterPill(
                                    text = "All Photos (${photos.size})",
                                    selected = allSelected,
                                    onClick = { selectedLookId = null }
                                )
                                lookSubClusters.forEach { look ->
                                    LookFilterPill(
                                        text = "${look.label} (${look.count})",
                                        selected = selectedLookId == look.subClusterId,
                                        onClick = {
                                            selectedLookId = if (selectedLookId == look.subClusterId) null else look.subClusterId
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        ) { topGridPadding ->
            if (person == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = topGridPadding),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyState(
                        icon = AppIcons.Person,
                        title = "Person Not Found",
                        description = "This face cluster may have been merged or hidden."
                    )
                }
            } else if (displayedPhotos.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = topGridPadding),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyState(
                        icon = AppIcons.Person,
                        title = "No Photos Left",
                        description = "No active photos remain in this person's cluster."
                    )
                }
            } else {
                ScreenshotGrid(
                    items = displayedPhotos,
                    columns = 3,
                    selectedIds = selectedIds,
                    isSelectionMode = isSelectionMode,
                    onItemClick = { item ->
                        if (isSelectionMode) {
                            selectedIds = if (item.id in selectedIds) selectedIds - item.id else selectedIds + item.id
                        } else {
                            onScreenshotWithContextClick(item, displayedPhotos)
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

        val resolvedActions = multiSelectActions ?: GridMultiSelectActions(
            onMoveToRecycleBin = onDeleteSelected
        )

        // Dedicated Cluster Removal Mode Dock OR Standard Multi-Select Dock
        if (isClusterRemovalMode && person != null) {
            Surface(
                shape = CircleShape,
                color = if (!isDark) Color(0xFFFFFFFF) else Color(0xEE141418),
                border = BorderStroke(1.dp, cardBorder),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 18.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    TextButton(
                        onClick = {
                            selectedIds = emptySet()
                            isClusterRemovalMode = false
                        }
                    ) {
                        Text("Cancel", color = colors.textSecondary, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        enabled = selectedIds.isNotEmpty(),
                        onClick = {
                            val removedSet = selectedIds
                            val pid = person.personId
                            val label = person.displayName
                            selectedIds = emptySet()
                            isClusterRemovalMode = false
                            scope.launch {
                                val capturedLinks = onRemoveImagesWithUndo(removedSet, pid)
                                if (capturedLinks.isNotEmpty()) {
                                    undoBannerState = ClusterUndoState(
                                        personId = pid,
                                        message = "Removed ${capturedLinks.size} photo${if (capturedLinks.size == 1) "" else "s"} from $label",
                                        links = capturedLinks
                                    )
                                } else {
                                    statusBannerText = "Removed ${removedSet.size} photo${if (removedSet.size == 1) "" else "s"} from $label"
                                }
                            }
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primaryButtonFill,
                            contentColor = colors.primaryButtonContent
                        )
                    ) {
                        Text(
                            text = "Remove (${selectedIds.size})",
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        } else {
            GlimpseMultiSelectDock(
                isVisible = isSelectionMode && person != null,
                selectedItems = remember(photos, selectedIds) { photos.filter { it.id in selectedIds } },
                selectedIds = selectedIds,
                actions = resolvedActions,
                onClearSelection = { selectedIds = emptySet() },
                extraActionLabel = "Not this person",
                extraActionIcon = AppIcons.Person,
                onExtraActionClick = { ids ->
                    val currentPerson = person ?: return@GlimpseMultiSelectDock
                    selectedIds = emptySet()
                    scope.launch {
                        val capturedLinks = onRemoveImagesWithUndo(ids, currentPerson.personId)
                        if (capturedLinks.isNotEmpty()) {
                            undoBannerState = ClusterUndoState(
                                personId = currentPerson.personId,
                                message = "Removed ${capturedLinks.size} photo${if (capturedLinks.size == 1) "" else "s"} from ${currentPerson.displayName}",
                                links = capturedLinks
                            )
                        }
                    }
                },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }

        // Floating Frosted Liquid Glass Status Pill & Undo Snackbar
        AnimatedVisibility(
            visible = undoBannerState != null || statusBannerText != null,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = if (isSelectionMode) 88.dp else 22.dp, start = 20.dp, end = 20.dp)
        ) {
            val undo = undoBannerState
            val msg = undo?.message ?: statusBannerText.orEmpty()
            Surface(
                shape = CircleShape,
                color = if (!isDark) Color(0xF5111827) else Color(0xEE18181C),
                border = BorderStroke(1.dp, Color(0x33FFFFFF)),
                shadowElevation = 6.dp
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = msg,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (undo != null) {
                        Text(
                            text = "Undo",
                            color = Color(0xFF60A5FA),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    undoBannerState = null
                                    onRestoreRemovedImages(undo.personId, undo.links)
                                    statusBannerText = "Restored ${undo.links.size} photo${if (undo.links.size == 1) "" else "s"}"
                                }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }

    // 1. Choose Feature Photo Picker BottomSheet
    if (showFeaturePhotoSheet && person != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showFeaturePhotoSheet = false },
            sheetState = sheetState,
            containerColor = sheetBg,
            contentColor = colors.textPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Choose feature photo",
                            color = colors.textPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Pick any photo to represent ${person.displayName} across People & Viewer",
                            color = colors.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                    if (!person.customFeatureMediaUri.isNullOrBlank()) {
                        TextButton(
                            onClick = {
                                showFeaturePhotoSheet = false
                                onSetFeaturePhoto(person.personId, null)
                                statusBannerText = "Feature photo reset to auto face crop"
                            }
                        ) {
                            Text("Reset", color = Color(0xFF60A5FA), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 220.dp, max = 420.dp)
                ) {
                    gridItems(photos, key = { it.id }) { item ->
                        val itemUri = item.uri.toString()
                        val isCurrentFeature = person.customFeatureMediaUri == itemUri
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .border(
                                    width = if (isCurrentFeature) 2.5.dp else 1.dp,
                                    color = if (isCurrentFeature) Color(0xFF60A5FA) else cardBorder,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable {
                                    showFeaturePhotoSheet = false
                                    onSetFeaturePhoto(person.personId, itemUri)
                                    statusBannerText = "Feature photo updated"
                                }
                        ) {
                            CachedItemThumbnail(item, Modifier.fillMaxSize())
                            if (isCurrentFeature) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF60A5FA)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Selected feature photo",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }

    // 5. Remove Name Label Confirmation Dialog
    if (showRemoveNameConfirm && person != null && person.isNamed) {
        ConfirmationDialog(
            title = "Remove name label '${person.name}'?",
            message = "This will clear the name and custom sort position, returning this face cluster to 'Add a name'. No photos will be deleted.",
            confirmLabel = "Remove label",
            isDestructive = true,
            onConfirm = {
                showRemoveNameConfirm = false
                onRenamePerson(person.personId, null)
                statusBannerText = "Name label removed"
            },
            onDismiss = { showRemoveNameConfirm = false }
        )
    }

    // 6. "Can't find your photo or video?" Diagnostic BottomSheet
    if (showMissingPhotosSheet && person != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showMissingPhotosSheet = false },
            sheetState = sheetState,
            containerColor = sheetBg,
            contentColor = colors.textPrimary
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Text(
                    text = "Can't find your photo or video?",
                    color = colors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Faces are scanned 100% locally using 512D ArcFace alignment. Try these quick steps if a photo is missing from ${person.displayName}:",
                    color = colors.textSecondary,
                    fontSize = 12.sp
                )

                // Action A: Scan & Re-index Faces Now
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            showMissingPhotosSheet = false
                            onScanFacesNow()
                            statusBannerText = "Face scan started across Camera, WhatsApp & Screenshots"
                        }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(22.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Scan & Re-index Faces for this Person", color = colors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text("Runs an immediate WorkManager scan across Camera, WhatsApp & Screenshots", color = colors.textSecondary, fontSize = 11.sp)
                        }
                    }
                }

                // Action B: Check Hidden / Excluded Folders
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            showMissingPhotosSheet = false
                            onNavigateToHiddenFolders()
                        }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Icon(Icons.Outlined.FolderOff, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(22.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Check Hidden / Excluded Folders", color = colors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text("Open Vault / Hidden Folders to restore skipped albums", color = colors.textSecondary, fontSize = 11.sp)
                        }
                    }
                }

                // Action C: Review Similar Unmerged Clusters (0.65f..0.7799f)
                Text(
                    text = "Similar unmerged clusters (0.65 – 0.77 similarity)",
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 4.dp)
                )
                if (similarUnnamed.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cardBg,
                        border = BorderStroke(1.dp, cardBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No close unnamed clusters found automatically. You can still use 'Merge with...' in the ⋮ menu.",
                            color = colors.textSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                    ) {
                        items(similarUnnamed, key = { it.first.personId }) { (cand, sim) ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(cardBg)
                                    .border(1.dp, cardBorder, RoundedCornerShape(16.dp))
                                    .padding(10.dp)
                            ) {
                                PersonCircularAvatar(
                                    avatarPath = cand.effectiveAvatarPath,
                                    fallbackItem = cand.coverItem,
                                    sizeDp = 40
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(cand.displayName, color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    Text("${cand.count} photos • ${(sim * 100f).roundToInt()}% similar", color = colors.textSecondary, fontSize = 11.sp)
                                }
                                Button(
                                    onClick = {
                                        showMissingPhotosSheet = false
                                        onMergeWithPerson(cand.personId, person.personId)
                                        statusBannerText = "Merged into ${person.displayName}"
                                    },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.primaryButtonFill,
                                        contentColor = colors.primaryButtonContent
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text("Merge", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }

    // 7. "Help & feedback" People Guide & Diagnostic Log Export BottomSheet
    if (showChangeMyFaceSheet) {
        val candidatePeople = remember(person, otherPeople) {
            listOfNotNull(person) + otherPeople
        }
        MyFaceSetupSheet(
            visible = true,
            allPeople = candidatePeople,
            currentMyFaceId = myFaceClusterId ?: person?.takeIf { it.isCurrentUser }?.personId,
            onDismiss = { showChangeMyFaceSheet = false },
            onSelectExistingCluster = { selectedId ->
                onSetMyFaceClusterId(selectedId)
                statusBannerText = "Updated My Face"
            },
            onEnrollFromUri = onEnrollMyFaceFromUri,
            onEnrollFromBitmap = onEnrollMyFaceFromBitmap,
            onUnpinMyFace = {
                onSetMyFaceClusterId(null)
                statusBannerText = "Unpinned My Face"
            }
        )
    }

    if (showHelpFeedbackSheet && person != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var feedbackNote by remember { mutableStateOf("") }
        ModalBottomSheet(
            onDismissRequest = { showHelpFeedbackSheet = false },
            sheetState = sheetState,
            containerColor = sheetBg,
            contentColor = colors.textPrimary
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Text(
                    text = "Help & feedback • People Grouping",
                    color = colors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Text(
                            text = "100% On-Device Privacy",
                            color = colors.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Face detection, 5-point landmark alignment, and 512D ArcFace vectors run strictly offline on your device. No face data is ever uploaded.",
                            color = colors.textSecondary,
                            fontSize = 12.sp
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Tips: Use 'Change feature photo' for a clear profile cover, 'Remove photos' if an unrelated face was tagged, or 'Merge with...' to combine clusters.",
                            color = colors.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
                OutlinedTextField(
                    value = feedbackNote,
                    onValueChange = { feedbackNote = it },
                    label = { Text("Feedback or issue details (optional)", color = colors.textSecondary) },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedBorderColor = colors.textPrimary,
                        unfocusedBorderColor = cardBorder
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        val note = feedbackNote
                        showHelpFeedbackSheet = false
                        scope.launch {
                            val logFile = onExportFeedbackLog(person.personId, note)
                            if (logFile != null) {
                                val text = runCatching { logFile.readText() }.getOrDefault("Glimpse Diagnostic Log")
                                val shareIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(android.content.Intent.EXTRA_SUBJECT, "Glimpse People Diagnostic Report")
                                    putExtra(android.content.Intent.EXTRA_TEXT, text)
                                }
                                runCatching {
                                    context.startActivity(
                                        android.content.Intent.createChooser(shareIntent, "Send Diagnostic Log")
                                    )
                                }
                                statusBannerText = "Diagnostic log saved (${logFile.name})"
                            } else {
                                statusBannerText = "Feedback recorded locally"
                            }
                        }
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primaryButtonFill,
                        contentColor = colors.primaryButtonContent
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Send Feedback / Export Diagnostic Log", fontWeight = FontWeight.SemiBold)
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    // Add / Edit Name Dialog with auto-focus, name suggestions, and duplicate-name merge confirmation
    if (showNameDialog && person != null) {
        val haptic = LocalHapticFeedback.current
        val initialText = com.example.photo.data.stripMeSuffix(person.name)
        var nameFieldValue by remember(person.personId, person.name) {
            mutableStateOf(TextFieldValue(initialText, selection = TextRange(initialText.length)))
        }
        var pendingDuplicateMerge by remember(person.personId) { mutableStateOf<PersonCluster?>(null) }
        val focusRequester = remember { FocusRequester() }
        val filteredSuggestions = remember(nameFieldValue.text, existingNames) {
            val q = nameFieldValue.text.trim()
            existingNames.filter {
                !it.equals(person.name, ignoreCase = true) &&
                    (q.isEmpty() || it.contains(q, ignoreCase = true))
            }.take(8)
        }

        LaunchedEffect(Unit) {
            focusRequester.requestFocus()
        }

        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = {
                pendingDuplicateMerge = null
                showNameDialog = false
            },
            title = {
                Text(
                    text = if (person.isNamed) "Rename Person" else "Add a name",
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Column {
                    OutlinedTextField(
                        value = nameFieldValue,
                        onValueChange = { nameFieldValue = it },
                        placeholder = { Text("Who is this?", color = colors.textSecondary) },
                        singleLine = true,
                        shape = RoundedCornerShape(AppRadii.card),
                        colors = com.example.photo.ui.components.glimpseGlassTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                    )

                    if (filteredSuggestions.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            filteredSuggestions.forEach { suggestion ->
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(colors.cardFill)
                                        .border(1.dp, colors.border, CircleShape)
                                        .clickable {
                                            nameFieldValue = TextFieldValue(suggestion, selection = TextRange(suggestion.length))
                                        }
                                        .padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        text = suggestion,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 11.sp,
                                            color = colors.textPrimary
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleanName = com.example.photo.data.stripMeSuffix(nameFieldValue.text)
                        if (cleanName.isEmpty()) {
                            onRenamePerson(person.personId, null)
                            showNameDialog = false
                        } else {
                            val duplicate = com.example.photo.data.findDuplicateNamedCluster(
                                clusters = otherPeople,
                                candidateName = cleanName,
                                excludePersonId = person.personId
                            )
                            if (duplicate != null) {
                                pendingDuplicateMerge = duplicate
                            } else {
                                onRenamePerson(person.personId, cleanName)
                                showNameDialog = false
                            }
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
                com.example.photo.ui.components.GlimpseSecondaryDialogButton(
                    text = "Cancel",
                    onClick = {
                        pendingDuplicateMerge = null
                        showNameDialog = false
                    }
                )
            },
            shape = RoundedCornerShape(AppRadii.cardLarge)
        )

        pendingDuplicateMerge?.let { existingCluster ->
            val existingLabel = existingCluster.name?.takeIf { it.isNotBlank() } ?: existingCluster.displayName
            DuplicatePersonNameMergeDialog(
                existingName = existingLabel,
                existingPhotoCount = existingCluster.count,
                sourcePhotoCount = person.count,
                existingAvatar = {
                    PersonCircularAvatar(
                        avatarPath = existingCluster.effectiveAvatarPath,
                        fallbackItem = existingCluster.coverItem,
                        sizeDp = 56
                    )
                },
                sourceAvatar = {
                    PersonCircularAvatar(
                        avatarPath = person.effectiveAvatarPath,
                        fallbackItem = person.coverItem,
                        sizeDp = 56
                    )
                },
                onConfirmMerge = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onMergeWithPerson(person.personId, existingCluster.personId)
                    pendingDuplicateMerge = null
                    showNameDialog = false
                    statusBannerText = "Merged into $existingLabel"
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

    // Merge Person Dialog
    if (showMergeDialog && person != null) {
        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = { showMergeDialog = false },
            title = {
                Text(
                    text = "Merge with another person",
                    color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(otherPeople, key = { it.personId }) { candidate ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(AppRadii.card))
                                .background(colors.cardFill)
                                .border(1.dp, colors.border, RoundedCornerShape(AppRadii.card))
                                .clickable {
                                    showMergeDialog = false
                                    onMergeWithPerson(person.personId, candidate.personId)
                                    onBackClick()
                                }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PersonCircularAvatar(
                                avatarPath = candidate.effectiveAvatarPath,
                                fallbackItem = candidate.coverItem,
                                sizeDp = 42
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = candidate.displayName,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${candidate.count} photos",
                                    style = MaterialTheme.typography.labelSmall.copy(color = colors.textSecondary)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showMergeDialog = false }) {
                    Text("Cancel", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textSecondary)
                }
            },
            shape = RoundedCornerShape(AppRadii.cardLarge),
            containerColor = if (!colors.isDark) Color(0xFFFFFFFF) else colors.surfaceElevated,
            modifier = Modifier.border(1.dp, if (!colors.isDark) Color(0x1F000000) else colors.border, RoundedCornerShape(AppRadii.cardLarge))
        )
    }

    if (showHideConfirm && person != null) {
        ConfirmationDialog(
            title = "Hide Person?",
            message = "This person's face cluster will be hidden from People without deleting any photos.",
            confirmLabel = "Hide",
            isDestructive = true,
            onConfirm = {
                showHideConfirm = false
                onHidePerson(person.personId)
                onBackClick()
            },
            onDismiss = { showHideConfirm = false }
        )
    }

    if (showDeleteConfirm && selectedIds.isNotEmpty()) {
        ConfirmationDialog(
            title = "Move ${selectedIds.size} Items to Recycle Bin?",
            message = "Selected photos will be moved to the Recycle Bin for 30 days.",
            confirmLabel = "Move to Bin",
            isDestructive = true,
            onConfirm = {
                val ids = selectedIds
                selectedIds = emptySet()
                showDeleteConfirm = false
                onDeleteSelected(ids)
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }
}

@Composable
internal fun DuplicatePersonNameMergeDialog(
    existingName: String,
    existingPhotoCount: Int,
    sourcePhotoCount: Int,
    existingAvatar: @Composable () -> Unit,
    sourceAvatar: @Composable () -> Unit,
    onConfirmMerge: () -> Unit,
    onCancelRename: () -> Unit
) {
    val colors = LocalAppColors.current
    val containerColor = if (!colors.isDark) Color(0xFFFFFFFF) else colors.surfaceElevated
    val borderColor = if (!colors.isDark) Color(0x1F000000) else colors.border

    com.example.photo.ui.components.GlimpseAlertDialog(
        onDismissRequest = onCancelRename,
        shape = RoundedCornerShape(AppRadii.cardLarge),
        title = {
            Text(
                text = "Merge with $existingName?",
                color = colors.textPrimary,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f)
                    ) {
                        existingAvatar()
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "$existingName • $existingPhotoCount photo${if (existingPhotoCount == 1) "" else "s"}",
                            color = colors.textPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier
                            .padding(horizontal = 8.dp)
                            .size(20.dp)
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f)
                    ) {
                        sourceAvatar()
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "This profile • $sourcePhotoCount photo${if (sourcePhotoCount == 1) "" else "s"}",
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                Text(
                    text = "A profile named \"$existingName\" already exists. Duplicate names aren't allowed—would you like to merge these two profiles into one?",
                    color = colors.textSecondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmMerge,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primaryButtonFill,
                    contentColor = colors.primaryButtonContent
                )
            ) {
                Text("Merge", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            com.example.photo.ui.components.GlimpseSecondaryDialogButton(
                text = "Cancel",
                onClick = onCancelRename
            )
        }
    )
}

@Composable
internal fun rememberPeopleBadgeClockMillis(): Long {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                nowMillis = System.currentTimeMillis()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            nowMillis = System.currentTimeMillis()
        }
    }
    return nowMillis
}

@Composable
internal fun PersonNewGreenDotBadge(
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val dotColor = if (colors.isDark) Color(0xFF34D399) else Color(0xFF22C55E)
    Box(
        modifier = modifier.size(17.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(17.dp)
                .clip(CircleShape)
                .background(dotColor.copy(alpha = 0.28f))
        )
        Box(
            modifier = Modifier
                .size(14.dp)
                .clip(CircleShape)
                .background(colors.background),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
        }
    }
}

@Composable
internal fun PersonCircularAvatar(
    avatarPath: String,
    fallbackItem: ScreenshotItem?,
    sizeDp: Int = 88,
    modifier: Modifier = Modifier,
    size: Dp = sizeDp.dp,
    showNewBadge: Boolean = false
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val isUriString = remember(avatarPath) {
        avatarPath.startsWith("content://") || avatarPath.startsWith("file://")
    }
    val avatarFile = remember(avatarPath, isUriString) {
        if (!isUriString) avatarPath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() } else null
    }

    Box(modifier = modifier.size(size)) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(CircleShape)
                .background(colors.cardFillBrush)
                .border(1.5.dp, colors.cardBorderBrush, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (isUriString || avatarFile != null) {
                val request = remember(avatarPath) {
                    ImageRequest.Builder(context)
                        .data(if (isUriString) Uri.parse(avatarPath) else avatarFile)
                        .memoryCacheKey("face_avatar_${avatarPath.hashCode()}")
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .bitmapConfig(Bitmap.Config.RGB_565)
                        .allowHardware(true)
                        .size(240, 240)
                        .scale(Scale.FILL)
                        .crossfade(false)
                        .build()
                }
                AsyncImage(
                    model = request,
                    imageLoader = AppImageLoader.get(context),
                    contentDescription = "Face avatar",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (fallbackItem != null) {
                CachedItemThumbnail(fallbackItem, Modifier.fillMaxSize())
            } else {
                Icon(
                    imageVector = AppIcons.Person,
                    contentDescription = "Person",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(size * 0.42f)
                )
            }
        }
        if (showNewBadge) {
            PersonNewGreenDotBadge(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = (-3).dp, y = (-3).dp)
            )
        }
    }
}

@Composable
private fun LookFilterPill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val bg = if (selected) colors.primaryButtonFill else colors.cardFill
    val borderColor = if (selected) colors.primaryButtonFill else colors.border
    val textColor = if (selected) colors.primaryButtonContent else colors.textPrimary

    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, borderColor, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = textColor
            ),
            maxLines = 1
        )
    }
}
