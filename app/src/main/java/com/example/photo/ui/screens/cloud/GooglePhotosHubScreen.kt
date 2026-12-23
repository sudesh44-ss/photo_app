package com.example.photo.ui.screens.cloud

import com.example.photo.ui.components.GlimpseDatePickerDialog
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.photo.data.VideoMediaItem
import com.example.photo.engine.cloud.B2VaultAccount
import com.example.photo.engine.cloud.B2VaultHealthSummary
import com.example.photo.engine.cloud.B2VaultManager
import com.example.photo.engine.cloud.CloudImageLoader
import com.example.photo.engine.cloud.GoogleAccountTokenVault
import com.example.photo.engine.cloud.GooglePhotosBridge
import com.example.photo.engine.cloud.GooglePhotosPickerRepository
import com.example.photo.engine.db.dao.CloudAlbumSummary
import com.example.photo.engine.db.dao.CloudMediaEntity
import com.example.photo.engine.db.dao.CloudPersonCluster
import com.example.photo.engine.db.dao.CloudProvider
import com.example.photo.engine.db.dao.ConnectedGoogleAccountEntity
import com.example.photo.engine.db.dao.DetectedCloudPersonInMedia
import com.example.photo.engine.db.dao.VideoProgressEntity
import com.example.photo.engine.db.dao.findDuplicateNamedCloudCluster
import com.example.photo.engine.discovery.MomentGenerator
import com.example.photo.model.CollectionItem
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.components.EmptyState
import com.example.photo.ui.components.GooglePhotosImportProgressPill
import com.example.photo.ui.components.GridMultiSelectActions
import com.example.photo.ui.components.LocalThumbnailBoundsRegistry
import com.example.photo.ui.screens.collections.DuplicatePersonNameMergeDialog
import com.example.photo.ui.screens.collections.PersonNewGreenDotBadge
import com.example.photo.ui.screens.collections.rememberPeopleBadgeClockMillis
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.AppImageLoader
import com.example.photo.util.CloudMediaThumbModel
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class GooglePhotosFilter(val label: String) {
    ALL("All"),
    PEOPLE("People"),
    ALBUMS("Albums"),
    SCREENSHOTS("Screenshots"),
    VIDEOS("Videos"),
    DATE("Date"),
    RECENT("Recent"),
    RECYCLE_BIN("Recycle Bin")
}

internal fun isGooglePhotosItem(item: ScreenshotItem): Boolean {
    return item.tags.any { it.equals("Google Photos", ignoreCase = true) } ||
        item.filePath.contains("Glimpse/GooglePhotos", ignoreCase = true) ||
        item.originalRelativePath.orEmpty().contains("Glimpse/GooglePhotos", ignoreCase = true)
}

internal fun isGooglePhotosVideo(video: VideoMediaItem): Boolean {
    return video.filePath.contains("Glimpse/GooglePhotos", ignoreCase = true) ||
        video.bucketName.orEmpty().contains("GooglePhotos", ignoreCase = true)
}

internal fun filterGooglePhotosItems(
    allActiveItems: List<ScreenshotItem>,
    filter: GooglePhotosFilter,
    recentCutoffMs: Long
): List<ScreenshotItem> {
    val cloudItems = allActiveItems.filter(::isGooglePhotosItem)
    return when (filter) {
        GooglePhotosFilter.ALL,
        GooglePhotosFilter.PEOPLE,
        GooglePhotosFilter.ALBUMS,
        GooglePhotosFilter.VIDEOS,
        GooglePhotosFilter.DATE,
        GooglePhotosFilter.RECYCLE_BIN ->
            cloudItems.sortedByDescending { MomentGenerator.normalizeEpochMillis(it.dateAdded) }

        GooglePhotosFilter.SCREENSHOTS ->
            cloudItems.filter {
                it.isScreenshot ||
                    it.filename.contains("screenshot", ignoreCase = true) ||
                    it.aiTitle.orEmpty().contains("screenshot", ignoreCase = true)
            }.sortedByDescending { MomentGenerator.normalizeEpochMillis(it.dateAdded) }

        GooglePhotosFilter.RECENT ->
            cloudItems.filter {
                MomentGenerator.normalizeEpochMillis(it.dateAdded) >= recentCutoffMs
            }.sortedByDescending { MomentGenerator.normalizeEpochMillis(it.dateAdded) }
    }
}

internal fun filterGooglePhotosAlbums(
    collections: List<CollectionItem>,
    allActiveItems: List<ScreenshotItem>
): List<CollectionItem> {
    return collections.filter { col ->
        !col.isHidden && (
            col.name.contains("Google Photos", ignoreCase = true) ||
                col.description.contains("Google Photos", ignoreCase = true) ||
                allActiveItems.any { item -> col.id in item.collectionIds && isGooglePhotosItem(item) }
            )
    }
}

/**
 * Pure capped multi-select helper enforcing the max 10 item limit in Cloud Photos.
 * Returns `(updatedSelectionSet, wasRejectedByLimit)`.
 */
fun addCloudSelectionCapped(
    current: Set<Long>,
    itemId: Long,
    maxCap: Int = GooglePhotosPickerRepository.MAX_MULTI_SELECT_LIMIT
): Pair<Set<Long>, Boolean> {
    if (itemId in current) {
        return (current - itemId) to false
    }
    if (current.size >= maxCap) {
        return current to true
    }
    return (current + itemId) to false
}

fun filterCloudMediaForAccount(
    activeItems: List<CloudMediaEntity>,
    recycledItems: List<CloudMediaEntity>,
    filter: GooglePhotosFilter,
    selectedYearMonth: String? = null,
    selectedDayKey: String? = null,
    recentCutoffMs: Long = System.currentTimeMillis() - 14L * 24 * 60 * 60 * 1000L
): List<CloudMediaEntity> {
    return when (filter) {
        GooglePhotosFilter.RECYCLE_BIN ->
            recycledItems.sortedByDescending { it.recycledAt }

        GooglePhotosFilter.SCREENSHOTS ->
            activeItems.filter { it.isScreenshot }.sortedByDescending { it.createTimeMs }

        GooglePhotosFilter.VIDEOS ->
            activeItems.filter { it.isVideo }.sortedByDescending { it.createTimeMs }

        GooglePhotosFilter.RECENT ->
            activeItems.filter { it.createTimeMs >= recentCutoffMs }.sortedByDescending { it.createTimeMs }

        GooglePhotosFilter.DATE -> {
            val monthFmt = SimpleDateFormat("yyyy-MM", Locale.US)
            val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            activeItems.filter { item ->
                val d = Date(item.createTimeMs)
                val okDay = selectedDayKey == null || dayFmt.format(d) == selectedDayKey
                val okMonth = selectedYearMonth == null || monthFmt.format(d) == selectedYearMonth
                okDay && okMonth
            }.sortedByDescending { it.createTimeMs }
        }

        else -> activeItems.sortedByDescending { it.createTimeMs }
    }
}

fun groupCloudMediaByDateLabel(items: List<CloudMediaEntity>): List<Pair<String, List<CloudMediaEntity>>> {
    if (items.isEmpty()) return emptyList()
    val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val displayFmt = SimpleDateFormat("EEE, MMM d, yyyy", Locale.getDefault())
    val cal = Calendar.getInstance()
    val todayKey = dayFmt.format(cal.time)
    cal.add(Calendar.DAY_OF_YEAR, -1)
    val yesterdayKey = dayFmt.format(cal.time)

    return items.groupBy { item ->
        val date = Date(item.createTimeMs)
        when (dayFmt.format(date)) {
            todayKey -> "Today"
            yesterdayKey -> "Yesterday"
            else -> displayFmt.format(date)
        }
    }.entries.map { it.key to it.value }
}

/**
 * 5th Bottom Navigation Tab (`Photos`): Multi-Account Isolated Google Photos Cloud Hub
 * supporting BYOK Custom OAuth Client ID + Built-In Guide, Inline Gmail Switcher Pills,
 * On-Device Upright Cloud People Clustering, Albums, Videos, Date Filter, Isolated Cloud Recycle Bin,
 * and Capped Max-10 Multi-Select Download & Delete.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun GooglePhotosHubScreen(
    isConnected: Boolean,
    connectedAccounts: List<ConnectedGoogleAccountEntity>,
    activeAccount: ConnectedGoogleAccountEntity?,
    cloudMedia: List<CloudMediaEntity>,
    recycledCloudMedia: List<CloudMediaEntity>,
    cloudAlbums: List<CloudAlbumSummary>,
    cloudPeople: List<CloudPersonCluster>,
    customClientId: String?,
    isOnline: Boolean = true,
    driveSyncEnabled: Boolean = true,
    driveAutoBackupEnabled: Boolean = false,
    showZeroItems2025Banner: Boolean = false,
    allActiveItems: List<ScreenshotItem>,
    collections: List<CollectionItem>,
    allVideos: List<VideoMediaItem>,
    videoProgressMap: Map<String, VideoProgressEntity>,
    googlePhotosImportMessage: String?,
    cloudSyncErrorMessage: String? = null,
    columns: Int = 4,
    multiSelectActions: GridMultiSelectActions,
    onSetConnected: (Boolean) -> Unit,
    onRetryConnectivityClick: () -> Unit = {},
    onBrowseCloudClick: () -> Unit,
    onRefreshCloudSyncClick: () -> Unit = {},
    onDismissCloudSyncError: () -> Unit = {},
    onReconnectCloudAccountClick: () -> Unit = {},
    onImportTakeoutClick: () -> Unit = {},
    onImportTakeoutFolderClick: () -> Unit = {},
    onToggleDriveSync: (Boolean) -> Unit = {},
    onToggleDriveAutoBackup: (Boolean) -> Unit = {},
    onDismissZeroItems2025Banner: () -> Unit = {},
    onAddGoogleAccountClick: () -> Unit,
    onSwitchGoogleAccount: (String) -> Unit,
    onRemoveGoogleAccount: (String) -> Unit,
    onSaveCustomCredentials: (String) -> Boolean,
    onClearCustomCredentials: () -> Unit,
    onDownloadCloudMedia: (List<CloudMediaEntity>) -> Unit,
    onMoveCloudToRecycleBin: (Set<Long>) -> Unit,
    onRestoreCloudFromRecycleBin: (Set<Long>) -> Unit,
    onPermanentlyDeleteCloudMedia: (Set<Long>) -> Unit,
    onRenameCloudPerson: (Long, String?) -> Unit,
    onMergeCloudPeople: (Long, Long) -> Unit = { _, _ -> },
    onToggleCloudFavorite: (Set<Long>, Boolean) -> Unit = { _, _ -> },
    onCreateCloudAlbum: (String, Set<Long>) -> Unit = { _, _ -> },
    onShareCloudMedia: (CloudMediaEntity) -> Unit = {},
    onRefreshMediaUrl: suspend (CloudMediaEntity) -> String? = { null },
    onLoadPeopleInCloudMedia: suspend (Long) -> List<DetectedCloudPersonInMedia>,
    onLoadAlbumsForCloudMedia: suspend (CloudMediaEntity) -> List<CloudAlbumSummary>,
    onPlayCloudVideo: (CloudMediaEntity) -> Unit,
    onScreenshotWithContextClick: (ScreenshotItem, List<ScreenshotItem>) -> Unit,
    onAlbumClick: (CollectionItem) -> Unit,
    onVideoClick: (VideoMediaItem) -> Unit,
    onSelectionModeChange: (Boolean) -> Unit = {},
    activeCloudProvider: CloudProvider = CloudProvider.GOOGLE_PHOTOS,
    activeB2Bucket: B2VaultAccount? = null,
    b2HealthSummary: B2VaultHealthSummary? = null,
    onOpenAccountSwitcher: () -> Unit = {},
    onAddBackblazeB2Click: () -> Unit = {},
    onSyncB2CatalogClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val isDark = colors.isDark
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val badgeClockMillis = rememberPeopleBadgeClockMillis()

    var providerStatus by remember { mutableStateOf(GooglePhotosBridge.inspectStatus(context)) }
    var activeFilter by rememberSaveable { mutableStateOf(GooglePhotosFilter.ALL) }
    var showFavoritesOnly by rememberSaveable(activeAccount?.subId) { mutableStateOf(false) }
    var sortOldestFirst by rememberSaveable { mutableStateOf(false) }
    var showAccountSheet by remember { mutableStateOf(false) }
    var showAddPhotosSheet by remember { mutableStateOf(false) }
    var showCredentialsSheet by remember { mutableStateOf(false) }
    var showNewAlbumDialog by remember { mutableStateOf(false) }
    var accountPendingDisconnect by remember { mutableStateOf<ConnectedGoogleAccountEntity?>(null) }

    // Sub-views & Overlays
    var selectedPersonCluster by remember(activeAccount?.subId) { mutableStateOf<CloudPersonCluster?>(null) }
    var selectedAlbumName by remember(activeAccount?.subId) { mutableStateOf<String?>(null) }
    var openCloudViewerMediaId by remember(activeAccount?.subId) { mutableStateOf<Long?>(null) }
    var openCloudViewerList by remember(activeAccount?.subId) { mutableStateOf<List<CloudMediaEntity>>(emptyList()) }
    var personPendingRename by remember { mutableStateOf<CloudPersonCluster?>(null) }

    // Date filter state
    var selectedYearMonth by remember(activeAccount?.subId) { mutableStateOf<String?>(null) }
    var selectedDayKey by remember(activeAccount?.subId) { mutableStateOf<String?>(null) }

    // Capped Multi-Select (Max 10 at once)
    var selectedIds by remember(activeAccount?.subId, activeFilter) { mutableStateOf(emptySet<Long>()) }
    val isCloudMultiSelectMode = selectedIds.isNotEmpty()

    val hasAnyCloudProfile = connectedAccounts.isNotEmpty() || activeB2Bucket != null
    val hasLegacyOfflineCloud = isConnected && allActiveItems.any(::isGooglePhotosItem)
    val showConnectedHub = hasAnyCloudProfile || isConnected || activeCloudProvider == CloudProvider.BACKBLAZE_B2

    LaunchedEffect(isCloudMultiSelectMode, openCloudViewerMediaId) {
        onSelectionModeChange(isCloudMultiSelectMode || openCloudViewerMediaId != null)
    }

    LaunchedEffect(cloudMedia, recycledCloudMedia, activeFilter) {
        if (selectedIds.isNotEmpty()) {
            val validPool = if (activeFilter == GooglePhotosFilter.RECYCLE_BIN) recycledCloudMedia else cloudMedia
            val valid = validPool.map { it.id }.toSet()
            selectedIds = selectedIds.intersect(valid)
        }
    }

    // Keep Person detail synced after rename
    LaunchedEffect(cloudPeople) {
        selectedPersonCluster?.let { current ->
            selectedPersonCluster = cloudPeople.find { it.personId == current.personId }
        }
    }

    LaunchedEffect(isOnline) {
        if (!isOnline) {
            openCloudViewerMediaId = null
            selectedIds = emptySet()
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                providerStatus = GooglePhotosBridge.inspectStatus(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(
        enabled = isCloudMultiSelectMode ||
            selectedPersonCluster != null ||
            selectedAlbumName != null ||
            showFavoritesOnly ||
            selectedDayKey != null ||
            selectedYearMonth != null ||
            activeFilter != GooglePhotosFilter.ALL
    ) {
        when {
            isCloudMultiSelectMode -> selectedIds = emptySet()
            selectedPersonCluster != null -> selectedPersonCluster = null
            selectedAlbumName != null -> selectedAlbumName = null
            showFavoritesOnly -> showFavoritesOnly = false
            selectedDayKey != null -> selectedDayKey = null
            selectedYearMonth != null -> selectedYearMonth = null
            activeFilter != GooglePhotosFilter.ALL -> activeFilter = GooglePhotosFilter.ALL
        }
    }

    fun toggleCappedSelection(mediaId: Long) {
        val (updated, rejected) = addCloudSelectionCapped(selectedIds, mediaId)
        if (rejected) {
            Toast.makeText(context, "Maximum 10 items can be selected at once", Toast.LENGTH_SHORT).show()
        } else {
            selectedIds = updated
        }
    }

    val screenBg = if (!isDark) Color(0xFFF4F5F7) else colors.background
    val pillBg = if (!isDark) Color(0xFFFFFFFF) else Color(0xFF141418)
    val pillBorder = if (!isDark) Color(0x1F000000) else Color(0x2EFFFFFF)

    val cloudScreenshotsCount = remember(cloudMedia) { cloudMedia.count { it.isScreenshot } }
    val cloudFavorites = remember(cloudMedia) {
        cloudMedia.filter { it.isFavorite }.sortedByDescending { it.createTimeMs }
    }
    val filteredCloudMedia = remember(
        cloudMedia,
        recycledCloudMedia,
        activeFilter,
        selectedYearMonth,
        selectedDayKey,
        sortOldestFirst
    ) {
        val base = filterCloudMediaForAccount(
            activeItems = cloudMedia,
            recycledItems = recycledCloudMedia,
            filter = activeFilter,
            selectedYearMonth = selectedYearMonth,
            selectedDayKey = selectedDayKey
        )
        if (sortOldestFirst && activeFilter != GooglePhotosFilter.RECYCLE_BIN) base.reversed() else base
    }
    val visibleFilters = remember {
        listOf(
            GooglePhotosFilter.ALL,
            GooglePhotosFilter.PEOPLE,
            GooglePhotosFilter.ALBUMS,
            GooglePhotosFilter.VIDEOS,
            GooglePhotosFilter.SCREENSHOTS,
            GooglePhotosFilter.DATE
        )
    }
    val availableMonths = remember(cloudMedia) {
        val keyFmt = SimpleDateFormat("yyyy-MM", Locale.US)
        val lblFmt = SimpleDateFormat("MMM yyyy", Locale.getDefault())
        cloudMedia
            .map { Date(it.createTimeMs) }
            .distinctBy { keyFmt.format(it) }
            .sortedByDescending { it.time }
            .map { keyFmt.format(it) to lblFmt.format(it) }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(screenBg)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (!showConnectedHub) {
                // Disconnected Header + Frosted Liquid Glass Hero Card
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Photos",
                        color = colors.textPrimary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(pillBg)
                            .border(1.dp, pillBorder, CircleShape)
                            .clickable { showCredentialsSheet = true }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(Icons.Outlined.Key, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(15.dp))
                        Text("API / OAuth", color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 16.dp)
                        .padding(bottom = 84.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val cardShape = RoundedCornerShape(24.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(cardShape)
                            .background(if (isDark) Color(0xEB0E0E11) else Color.White)
                            .border(1.dp, colors.border, cardShape)
                            .padding(horizontal = 24.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(CircleShape)
                                .background(if (isDark) Color(0x18FFFFFF) else Color(0xFFF3F4F6))
                                .border(1.dp, pillBorder, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(AppIcons.CloudPhotos, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(28.dp))
                        }
                        Text(
                            text = "Connect Google Photos",
                            color = colors.textPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Stream cloud photos, videos, albums, and AI People clusters from multiple Gmail accounts with 0 MB local storage.",
                            color = colors.textSecondary,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Button(
                            onClick = onAddGoogleAccountClick,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primaryButtonFill,
                                contentColor = colors.primaryButtonContent
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Connect Gmail Account", fontWeight = FontWeight.SemiBold)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        androidx.compose.material3.OutlinedButton(
                            onClick = onAddBackblazeB2Click,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, Color(0xFF0EA5E9).copy(alpha = 0.65f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.CloudDone, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Connect Backblaze B2 (10 GB Vault)", color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                        }
                        TextButton(onClick = { showCredentialsSheet = true }) {
                            Text(
                                text = if (GoogleAccountTokenVault.isValidOAuthClientId(customClientId)) {
                                    "Cloud API & OAuth Key Active"
                                } else {
                                    "Setup Cloud API & OAuth Credentials"
                                },
                                color = colors.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            } else {
                // Connected Hub Top Bar (or Multi-Select Counter Top Bar)
                if (isCloudMultiSelectMode) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            IconButton(
                                onClick = { selectedIds = emptySet() },
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(pillBg)
                                    .border(1.dp, pillBorder, CircleShape)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear selection", tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                            }
                            Text(
                                text = "${selectedIds.size} / ${GooglePhotosPickerRepository.MAX_MULTI_SELECT_LIMIT} selected",
                                color = colors.textPrimary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = if (activeCloudProvider == CloudProvider.BACKBLAZE_B2) {
                                    activeB2Bucket?.label ?: "Backblaze B2 Vault"
                                } else {
                                    "Photos"
                                },
                                color = colors.textPrimary,
                                fontSize = if (activeCloudProvider == CloudProvider.BACKBLAZE_B2) 20.sp else 23.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                !isOnline -> Color(0xFFEF4444)
                                                activeCloudProvider == CloudProvider.BACKBLAZE_B2 -> Color(0xFF38BDF8)
                                                activeAccount != null -> Color(0xFF4ADE80)
                                                else -> Color(0xFFF59E0B)
                                            }
                                        )
                                )
                                Text(
                                    text = if (!isOnline) {
                                        "Offline • Connect Internet for Cloud Media"
                                    } else if (activeCloudProvider == CloudProvider.BACKBLAZE_B2) {
                                        activeB2Bucket?.let { "${it.bucketName} • ${B2VaultManager.formatCompactBytes(it.storageUsedBytes)} / 10 GB" }
                                            ?: "Backblaze B2 Vault"
                                    } else {
                                        activeAccount?.let { "${it.email} • Connected" } ?: providerStatus.statusLabel
                                    },
                                    color = colors.textSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(pillBg)
                                    .border(1.dp, pillBorder, CircleShape)
                                    .clickable {
                                        if (activeCloudProvider == CloudProvider.BACKBLAZE_B2) {
                                            onBrowseCloudClick()
                                        } else {
                                            showAddPhotosSheet = true
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(16.dp))
                                Text(
                                    text = if (activeCloudProvider == CloudProvider.BACKBLAZE_B2) "Upload" else "Add Photos",
                                    color = colors.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            // Circular Cloud Account Avatar Switcher Button (Tap: Account Sheet, Long-Press: Fast Switcher)
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            activeCloudProvider == CloudProvider.BACKBLAZE_B2 -> Color(0xFF0EA5E9).copy(alpha = 0.22f)
                                            activeAccount != null -> colors.primaryButtonFill
                                            else -> pillBg
                                        }
                                    )
                                    .border(
                                        1.dp,
                                        if (activeCloudProvider == CloudProvider.BACKBLAZE_B2) Color(0xFF38BDF8) else pillBorder,
                                        CircleShape
                                    )
                                    .combinedClickable(
                                        onClick = { showAccountSheet = true },
                                        onLongClick = onOpenAccountSwitcher
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (activeCloudProvider == CloudProvider.BACKBLAZE_B2) {
                                    androidx.compose.foundation.Image(
                                        painter = androidx.compose.ui.res.painterResource(
                                            id = com.example.photo.R.drawable.ic_provider_backblaze_b2
                                        ),
                                        contentDescription = "Backblaze B2 Vault",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.size(20.dp)
                                    )
                                } else {
                                    AccountAvatarContent(
                                        account = activeAccount,
                                        textColor = if (activeAccount != null) colors.primaryButtonContent else colors.textPrimary
                                    )
                                }
                            }
                        }
                    }
                }

                // Row 1: Direct Inline Gmail Account Switcher Bar
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(connectedAccounts, key = { it.subId }) { acc ->
                        val isActiveAcc = acc.subId == activeAccount?.subId
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (isActiveAcc) colors.primaryButtonFill else pillBg)
                                .border(1.dp, if (isActiveAcc) colors.primaryButtonFill else pillBorder, CircleShape)
                                .combinedClickable(
                                    onClick = { onSwitchGoogleAccount(acc.subId) },
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        accountPendingDisconnect = acc
                                    }
                                )
                                .padding(start = 6.dp, end = 12.dp, top = 5.dp, bottom = 5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(if (isActiveAcc) colors.primaryButtonContent.copy(alpha = 0.16f) else Color(0xFF27272A)),
                                contentAlignment = Alignment.Center
                            ) {
                                AccountAvatarContent(
                                    account = acc,
                                    textColor = if (isActiveAcc) colors.primaryButtonContent else Color.White,
                                    fontSizeSp = 10
                                )
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(if (isActiveAcc) Color(0xFF4ADE80) else colors.textSecondary.copy(alpha = 0.45f))
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = acc.email,
                                color = if (isActiveAcc) colors.primaryButtonContent else colors.textPrimary,
                                fontSize = 11.sp,
                                fontWeight = if (isActiveAcc) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }

                    item(key = "add_gmail_inline_pill") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(pillBg)
                                .border(1.dp, pillBorder, CircleShape)
                                .clickable(onClick = onAddGoogleAccountClick)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add Gmail", color = colors.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    item(key = "switch_or_add_b2_pill") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0xFF0EA5E9).copy(alpha = 0.14f))
                                .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.45f), CircleShape)
                                .clickable(onClick = onOpenAccountSwitcher)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            androidx.compose.foundation.Image(
                                painter = androidx.compose.ui.res.painterResource(
                                    id = com.example.photo.R.drawable.ic_provider_backblaze_b2
                                ),
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = activeB2Bucket?.label ?: "B2 Vaults",
                                color = colors.textPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                // State A: Dedicated Backblaze B2 Setup Card when no B2 bucket is connected yet
                if (activeCloudProvider == CloudProvider.BACKBLAZE_B2 && activeB2Bucket == null) {
                    var showB2GuideInHub by rememberSaveable { mutableStateOf(false) }
                    if (showB2GuideInHub) {
                        B2SetupGuideSheet(
                            onBackToForm = {
                                showB2GuideInHub = false
                                onAddBackblazeB2Click()
                            },
                            onDismiss = { showB2GuideInHub = false }
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(horizontal = 24.dp, vertical = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        androidx.compose.material3.Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(26.dp),
                            color = if (colors.isDark) Color(0xFF14161B) else Color.White,
                            border = BorderStroke(1.dp, colors.border.copy(alpha = 0.8f)),
                            shadowElevation = 6.dp
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (colors.isDark) Color.White.copy(alpha = 0.94f)
                                            else colors.surfaceElevated
                                        )
                                        .border(1.dp, colors.border.copy(alpha = 0.6f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    androidx.compose.foundation.Image(
                                        painter = androidx.compose.ui.res.painterResource(
                                            id = com.example.photo.R.drawable.ic_provider_backblaze_b2
                                        ),
                                        contentDescription = "Backblaze B2",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.size(36.dp)
                                    )
                                }
                                Text(
                                    text = "Connect your Backblaze B2 Vault",
                                    color = colors.textPrimary,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "Link a free 10 GB private S3-compatible bucket with optional XChaCha20-Poly1305 client-side encryption",
                                    color = colors.textSecondary,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Button(
                                    onClick = onAddBackblazeB2Click,
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.primaryButtonFill,
                                        contentColor = colors.primaryButtonContent
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                ) {
                                    Icon(
                                        Icons.Outlined.Add,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Connect B2 Vault",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                TextButton(onClick = { showB2GuideInHub = true }) {
                                    Text(
                                        text = "How to get these keys? (Step-by-Step Guide)",
                                        color = Color(0xFF38BDF8),
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                    return@Column
                }

                // B2 Vault Health Telemetry Card (when Backblaze B2 vault is active)
                if (activeCloudProvider == CloudProvider.BACKBLAZE_B2 && b2HealthSummary != null) {
                    val usedPct = (b2HealthSummary.storageUsedBytes.toFloat() / b2HealthSummary.quotaBytes.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                    val egressPct = (b2HealthSummary.dailyEgressBytes.toFloat() / b2HealthSummary.dailyEgressCapBytes.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                    androidx.compose.material3.Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isDark) Color(0xFF101319) else Color.White,
                        border = BorderStroke(
                            1.dp,
                            if (b2HealthSummary.isBandwidthSaverActive || b2HealthSummary.isNearQuotaWarning) {
                                Color(0xFFF59E0B).copy(alpha = 0.55f)
                            } else {
                                Color(0xFF0EA5E9).copy(alpha = 0.35f)
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${b2HealthSummary.label} • ${B2VaultManager.formatCompactBytes(b2HealthSummary.storageUsedBytes)} / 10 GB",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(Color(0xFF0EA5E9).copy(alpha = 0.16f))
                                        .clickable(onClick = onSyncB2CatalogClick)
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "Sync Catalog", tint = Color(0xFF38BDF8), modifier = Modifier.size(13.dp))
                                    Text("Sync Catalog", fontSize = 10.5.sp, color = Color(0xFF38BDF8), fontWeight = FontWeight.Medium)
                                }
                            }
                            LinearProgressIndicator(
                                progress = { usedPct },
                                modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                                color = if (b2HealthSummary.isNearQuotaWarning) Color(0xFFF59E0B) else Color(0xFF38BDF8),
                                trackColor = colors.borderSubtle
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (b2HealthSummary.isBandwidthSaverActive) {
                                        "Bandwidth Saver Active (${B2VaultManager.formatCompactBytes(b2HealthSummary.dailyEgressBytes)} / 1 GB)"
                                    } else {
                                        "Today's Egress: ${B2VaultManager.formatCompactBytes(b2HealthSummary.dailyEgressBytes)} / 1 GB"
                                    },
                                    fontSize = 10.5.sp,
                                    color = if (b2HealthSummary.isBandwidthSaverActive) Color(0xFFF59E0B) else colors.textSecondary
                                )
                                if (b2HealthSummary.spaceSavedViaWebpBytes > 0L) {
                                    Text(
                                        text = "WebP Saved ${B2VaultManager.formatCompactBytes(b2HealthSummary.spaceSavedViaWebpBytes)}",
                                        fontSize = 10.5.sp,
                                        color = Color(0xFF4ADE80)
                                    )
                                }
                            }
                        }
                    }
                }

                // Row 2: Clean Filter Pills (All, People, Albums, Videos, Screenshots, Date)
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(visibleFilters) { filter ->
                        val selected = !showFavoritesOnly && selectedPersonCluster == null && selectedAlbumName == null && activeFilter == filter
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (selected) colors.primaryButtonFill else pillBg)
                                .border(1.dp, if (selected) colors.primaryButtonFill else pillBorder, CircleShape)
                                .clickable {
                                    activeFilter = filter
                                    showFavoritesOnly = false
                                    selectedPersonCluster = null
                                    selectedAlbumName = null
                                    selectedIds = emptySet()
                                }
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            if (selected) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = colors.primaryButtonContent, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                            }
                            Text(
                                text = filter.label,
                                color = if (selected) colors.primaryButtonContent else colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            )
                        }
                    }
                }

                if (!cloudSyncErrorMessage.isNullOrBlank()) {
                    val errShape = RoundedCornerShape(16.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .clip(errShape)
                            .background(if (isDark) Color(0xCC221216) else Color(0xFFFEF2F2))
                            .border(1.dp, Color(0x66EF4444), errShape)
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = cloudSyncErrorMessage,
                            color = if (isDark) Color(0xFFFCA5A5) else Color(0xFFB91C1C),
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            modifier = Modifier.weight(1f)
                        )
                        val needsReconnect = cloudSyncErrorMessage.contains("expired", ignoreCase = true) ||
                            cloudSyncErrorMessage.contains("Reconnect", ignoreCase = true) ||
                            cloudSyncErrorMessage.contains("authorization", ignoreCase = true)
                        if (needsReconnect) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0xFFEF4444))
                                    .clickable {
                                        onDismissCloudSyncError()
                                        onReconnectCloudAccountClick()
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text("Reconnect", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        IconButton(
                            onClick = onDismissCloudSyncError,
                            modifier = Modifier.size(22.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Dismiss sync notice",
                                tint = if (isDark) Color(0xFFFCA5A5) else Color(0xFFB91C1C),
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }

                // Active Sub-View (Strict Online-Only Guard: hide all cloud media & avatars when offline)
                when {
                    !isOnline -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 24.dp, vertical = 16.dp)
                                .padding(bottom = 84.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            val cardShape = RoundedCornerShape(24.dp)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(cardShape)
                                    .background(if (isDark) Color(0xEB0E0E11) else Color.White)
                                    .border(1.dp, colors.border, cardShape)
                                    .padding(horizontal = 24.dp, vertical = 28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(60.dp)
                                        .clip(CircleShape)
                                        .background(if (isDark) Color(0x18FFFFFF) else Color(0xFFF3F4F6))
                                        .border(1.dp, pillBorder, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CloudOff,
                                        contentDescription = null,
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                                Text(
                                    text = "You're Offline",
                                    color = colors.textPrimary,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "Turn on Mobile Data or Wi-Fi to load your Gmail cloud photos & albums",
                                    color = colors.textSecondary,
                                    fontSize = 13.sp,
                                    lineHeight = 19.sp,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Button(
                                    onClick = onRetryConnectivityClick,
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.primaryButtonFill,
                                        contentColor = colors.primaryButtonContent
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Retry", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    selectedPersonCluster != null -> {
                        val person = selectedPersonCluster!!
                        Column(modifier = Modifier.fillMaxSize()) {
                            CloudCenteredSubHeader(
                                title = person.displayName,
                                subtitle = "${person.photoCount} items",
                                pillBg = pillBg,
                                pillBorder = pillBorder,
                                onBackClick = { selectedPersonCluster = null },
                                trailingAction = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(pillBg)
                                                .border(1.dp, pillBorder, CircleShape)
                                                .clickable { personPendingRename = person }
                                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                text = if (person.isNamed) "Rename" else "Add name",
                                                color = colors.textPrimary,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(if (isCloudMultiSelectMode) colors.primaryButtonFill else pillBg)
                                                .border(1.dp, pillBorder, CircleShape)
                                                .clickable {
                                                    if (isCloudMultiSelectMode) {
                                                        selectedIds = emptySet()
                                                    } else {
                                                        person.items.firstOrNull()?.let { toggleCappedSelection(it.id) }
                                                    }
                                                }
                                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                text = if (isCloudMultiSelectMode) "Done" else "Select",
                                                color = if (isCloudMultiSelectMode) colors.primaryButtonContent else colors.textPrimary,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            )
                            CloudThreeColGrid(
                                items = person.items,
                                selectedIds = selectedIds,
                                isSelectionMode = isCloudMultiSelectMode,
                                onItemTap = { media ->
                                    if (isCloudMultiSelectMode) toggleCappedSelection(media.id)
                                    else if (media.isVideo) onPlayCloudVideo(media)
                                    else {
                                        openCloudViewerList = person.items
                                        openCloudViewerMediaId = media.id
                                    }
                                },
                                onItemLongPress = { media ->
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    toggleCappedSelection(media.id)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    selectedAlbumName != null -> {
                        val albumTitle = selectedAlbumName!!
                        val albumItems = remember(cloudMedia, albumTitle) {
                            cloudMedia.filter {
                                (it.albumName?.takeIf { n -> n.isNotBlank() } ?: "Google Photos Library") == albumTitle
                            }.sortedByDescending { it.createTimeMs }
                        }
                        Column(modifier = Modifier.fillMaxSize()) {
                            CloudCenteredSubHeader(
                                title = albumTitle,
                                subtitle = "${albumItems.size} items",
                                pillBg = pillBg,
                                pillBorder = pillBorder,
                                onBackClick = { selectedAlbumName = null },
                                trailingAction = {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(if (isCloudMultiSelectMode) colors.primaryButtonFill else pillBg)
                                            .border(1.dp, pillBorder, CircleShape)
                                            .clickable {
                                                if (isCloudMultiSelectMode) selectedIds = emptySet()
                                                else albumItems.firstOrNull()?.let { toggleCappedSelection(it.id) }
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = if (isCloudMultiSelectMode) "Done" else "Select",
                                            color = if (isCloudMultiSelectMode) colors.primaryButtonContent else colors.textPrimary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            )
                            CloudThreeColGrid(
                                items = albumItems,
                                selectedIds = selectedIds,
                                isSelectionMode = isCloudMultiSelectMode,
                                onItemTap = { media ->
                                    if (isCloudMultiSelectMode) toggleCappedSelection(media.id)
                                    else if (media.isVideo) onPlayCloudVideo(media)
                                    else {
                                        openCloudViewerList = albumItems
                                        openCloudViewerMediaId = media.id
                                    }
                                },
                                onItemLongPress = { media ->
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    toggleCappedSelection(media.id)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    showFavoritesOnly -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            CloudCenteredSubHeader(
                                title = "Favorites",
                                subtitle = "${cloudFavorites.size} cloud items",
                                pillBg = pillBg,
                                pillBorder = pillBorder,
                                onBackClick = { showFavoritesOnly = false }
                            )
                            if (cloudFavorites.isEmpty()) {
                                Box(modifier = Modifier.fillMaxSize().padding(bottom = 84.dp), contentAlignment = Alignment.Center) {
                                    EmptyState(
                                        icon = Icons.Outlined.FavoriteBorder,
                                        title = "No Cloud Favorites Yet",
                                        description = "Long-press any cloud photo or video and tap Favorite to bookmark it here."
                                    )
                                }
                            } else {
                                CloudThreeColGrid(
                                    items = cloudFavorites,
                                    selectedIds = selectedIds,
                                    isSelectionMode = isCloudMultiSelectMode,
                                    onItemTap = { media ->
                                        if (isCloudMultiSelectMode) toggleCappedSelection(media.id)
                                        else if (media.isVideo) onPlayCloudVideo(media)
                                        else {
                                            openCloudViewerList = cloudFavorites
                                            openCloudViewerMediaId = media.id
                                        }
                                    },
                                    onItemLongPress = { media ->
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        toggleCappedSelection(media.id)
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    else -> when (activeFilter) {
                        GooglePhotosFilter.ALL -> {
                            if (cloudMedia.isEmpty() && !hasLegacyOfflineCloud) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 20.dp)
                                        .padding(top = 8.dp, bottom = 84.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    if (showZeroItems2025Banner) {
                                        val bannerShape = RoundedCornerShape(18.dp)
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(bannerShape)
                                                .background(if (isDark) Color(0xCC131318) else Color(0xF5FFFFFF))
                                                .border(1.dp, pillBorder, bannerShape)
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.Top
                                            ) {
                                                Text(
                                                    text = "Google's 2025 privacy rules hide older external uploads until linked. Tap + Add Photos to import existing Google Photos in bulk, or upload directly here.",
                                                    color = colors.textSecondary,
                                                    fontSize = 12.sp,
                                                    lineHeight = 17.sp,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                IconButton(
                                                    onClick = onDismissZeroItems2025Banner,
                                                    modifier = Modifier.size(24.dp)
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.Close,
                                                        contentDescription = "Dismiss",
                                                        tint = colors.textSecondary,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(CircleShape)
                                                        .background(colors.primaryButtonFill)
                                                        .clickable(onClick = onBrowseCloudClick)
                                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                                ) {
                                                    Text(
                                                        text = "+ Add Photos",
                                                        color = colors.primaryButtonContent,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .clip(CircleShape)
                                                        .background(pillBg)
                                                        .border(1.dp, pillBorder, CircleShape)
                                                        .clickable(onClick = onImportTakeoutClick)
                                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                                ) {
                                                    Text(
                                                        text = "Import Takeout ZIP",
                                                        color = colors.textPrimary,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Box(
                                        modifier = Modifier.weight(1f).fillMaxWidth(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            EmptyState(
                                                icon = AppIcons.CloudPhotos,
                                                title = activeAccount?.let { "No Cloud Items Synced for ${it.email}" } ?: "No Cloud Photos Yet",
                                                description = "Auto-sync checked accessible Photos Library & Drive media. Use + Add Photos to link older Google Photos or import a Takeout archive."
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                Button(
                                                    onClick = onRefreshCloudSyncClick,
                                                    shape = CircleShape,
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = pillBg,
                                                        contentColor = colors.textPrimary
                                                    ),
                                                    border = BorderStroke(1.dp, pillBorder)
                                                ) {
                                                    Text("Sync Now", fontWeight = FontWeight.SemiBold)
                                                }
                                                Button(
                                                    onClick = onBrowseCloudClick,
                                                    shape = CircleShape,
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = colors.primaryButtonFill,
                                                        contentColor = colors.primaryButtonContent
                                                    )
                                                ) {
                                                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(17.dp))
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text("Add Photos", fontWeight = FontWeight.SemiBold)
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                // Collections-Style Liquid Glass Architecture + Clean 3-Column Library Grid
                                val libraryChunks = remember(filteredCloudMedia) { filteredCloudMedia.chunked(3) }
                                LazyColumn(
                                    contentPadding = PaddingValues(
                                        top = 6.dp,
                                        bottom = if (isCloudMultiSelectMode) 128.dp else AppSpacing.bottomScrollPadding
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(20.dp),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    // Section 1: Pinned (Favorites, Screenshots, Recycle Bin)
                                    item(key = "hub_pinned_section") {
                                        Column {
                                            CloudSectionHeader(title = "Pinned")
                                            LazyRow(
                                                contentPadding = PaddingValues(horizontal = 16.dp),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                item(key = "pin_favorites") {
                                                    CloudPinnedChip(
                                                        title = "Favorites",
                                                        count = cloudFavorites.size,
                                                        icon = AppIcons.Heart,
                                                        accentColor = Color(0xFFD81B60),
                                                        accentBgAlpha = 0.12f,
                                                        onClick = { showFavoritesOnly = true }
                                                    )
                                                }
                                                item(key = "pin_screenshots") {
                                                    CloudPinnedChip(
                                                        title = "Screenshots",
                                                        count = cloudScreenshotsCount,
                                                        icon = AppIcons.ScanningLibrary,
                                                        accentColor = Color(0xFF29B6F6),
                                                        accentBgAlpha = 0.14f,
                                                        onClick = { activeFilter = GooglePhotosFilter.SCREENSHOTS }
                                                    )
                                                }
                                                item(key = "pin_recycle_bin") {
                                                    CloudPinnedChip(
                                                        title = "Recycle Bin",
                                                        count = recycledCloudMedia.size,
                                                        icon = AppIcons.Trash,
                                                        accentColor = Color(0xFFE53935),
                                                        accentBgAlpha = 0.12f,
                                                        onClick = { activeFilter = GooglePhotosFilter.RECYCLE_BIN }
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // Section 2: People (Upright 76dp circles + dark View all circle)
                                    item(key = "hub_people_section") {
                                        Column {
                                            CloudSectionHeader(
                                                title = "People",
                                                actionText = "View all",
                                                onSeeAll = { activeFilter = GooglePhotosFilter.PEOPLE }
                                            )
                                            LazyRow(
                                                contentPadding = PaddingValues(horizontal = 16.dp),
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                if (cloudPeople.isEmpty()) {
                                                    item(key = "cloud_people_empty") {
                                                        CloudPersonPlaceholderCard(
                                                            onClick = { activeFilter = GooglePhotosFilter.PEOPLE }
                                                        )
                                                    }
                                                } else {
                                                    items(cloudPeople.take(15), key = { it.personId }) { person ->
                                                        CloudPersonAvatarCard(
                                                            person = person,
                                                            avatarSizeDp = 76,
                                                            showNewBadge = person.isWithinThreeDays(badgeClockMillis),
                                                            onClick = { selectedPersonCluster = person },
                                                            onNameClick = { personPendingRename = person }
                                                        )
                                                    }
                                                    item(key = "cloud_people_view_all") {
                                                        CloudViewAllCard(
                                                            label = "View all",
                                                            isCircular = true,
                                                            onClick = { activeFilter = GooglePhotosFilter.PEOPLE },
                                                            modifier = Modifier.size(84.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Section 3: Albums (+ New Album + 136x164 cards + dark View all card)
                                    item(key = "hub_albums_section") {
                                        Column {
                                            CloudSectionHeader(
                                                title = "Albums",
                                                actionText = "View all",
                                                onSeeAll = { activeFilter = GooglePhotosFilter.ALBUMS }
                                            )
                                            LazyRow(
                                                contentPadding = PaddingValues(horizontal = 16.dp),
                                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                item(key = "cloud_new_album_card") {
                                                    CloudNewAlbumActionCard(
                                                        onClick = { showNewAlbumDialog = true },
                                                        modifier = Modifier.width(136.dp).height(164.dp)
                                                    )
                                                }
                                                items(cloudAlbums.take(12), key = { it.albumName }) { album ->
                                                    CloudAlbumCarouselCard(
                                                        album = album,
                                                        onClick = { selectedAlbumName = album.albumName },
                                                        modifier = Modifier.width(136.dp).height(164.dp)
                                                    )
                                                }
                                                if (cloudAlbums.isNotEmpty()) {
                                                    item(key = "cloud_albums_view_all") {
                                                        CloudViewAllCard(
                                                            label = "View all",
                                                            isCircular = false,
                                                            onClick = { activeFilter = GooglePhotosFilter.ALBUMS },
                                                            modifier = Modifier.width(136.dp).height(164.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Section 4: All Cloud Media (Clean 3-Column Rounded-Square Grid without Date Headers)
                                    if (libraryChunks.isNotEmpty()) {
                                        item(key = "hub_library_header") {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 16.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Text(
                                                        text = "Library",
                                                        color = colors.textPrimary,
                                                        fontSize = 17.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(CircleShape)
                                                            .background(pillBg)
                                                            .border(1.dp, pillBorder, CircleShape)
                                                            .padding(horizontal = 9.dp, vertical = 3.dp)
                                                    ) {
                                                        Text(
                                                            text = "${filteredCloudMedia.size} items",
                                                            color = colors.textSecondary,
                                                            fontSize = 11.sp,
                                                            fontWeight = FontWeight.Medium
                                                        )
                                                    }
                                                }

                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier
                                                            .clip(CircleShape)
                                                            .background(pillBg)
                                                            .border(1.dp, pillBorder, CircleShape)
                                                            .clickable { sortOldestFirst = !sortOldestFirst }
                                                            .padding(horizontal = 10.dp, vertical = 5.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        Icon(Icons.Outlined.SwapVert, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(13.dp))
                                                        Text(
                                                            text = if (sortOldestFirst) "Oldest" else "Newest",
                                                            color = colors.textPrimary,
                                                            fontSize = 11.sp,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                    }
                                                    Box(
                                                        modifier = Modifier
                                                            .clip(CircleShape)
                                                            .background(if (isCloudMultiSelectMode) colors.primaryButtonFill else pillBg)
                                                            .border(1.dp, pillBorder, CircleShape)
                                                            .clickable {
                                                                if (isCloudMultiSelectMode) selectedIds = emptySet()
                                                                else filteredCloudMedia.firstOrNull()?.let { toggleCappedSelection(it.id) }
                                                            }
                                                            .padding(horizontal = 10.dp, vertical = 5.dp)
                                                    ) {
                                                        Text(
                                                            text = if (isCloudMultiSelectMode) "Done" else "Select",
                                                            color = if (isCloudMultiSelectMode) colors.primaryButtonContent else colors.textPrimary,
                                                            fontSize = 11.sp,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        item(key = "hub_library_grid") {
                                            Column(
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 4.dp)
                                            ) {
                                                libraryChunks.forEach { rowItems ->
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        rowItems.forEach { media ->
                                                            CloudGridCell(
                                                                media = media,
                                                                isSelected = media.id in selectedIds,
                                                                isSelectionMode = isCloudMultiSelectMode,
                                                                cornerRadiusDp = 10,
                                                                onClick = {
                                                                    if (isCloudMultiSelectMode) toggleCappedSelection(media.id)
                                                                    else if (media.isVideo) onPlayCloudVideo(media)
                                                                    else {
                                                                        openCloudViewerList = filteredCloudMedia
                                                                        openCloudViewerMediaId = media.id
                                                                    }
                                                                },
                                                                onLongClick = {
                                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                    toggleCappedSelection(media.id)
                                                                },
                                                                modifier = Modifier.weight(1f)
                                                            )
                                                        }
                                                        repeat(3 - rowItems.size) {
                                                            Spacer(modifier = Modifier.weight(1f))
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        GooglePhotosFilter.PEOPLE -> {
                            if (cloudPeople.isEmpty()) {
                                Box(modifier = Modifier.fillMaxSize().padding(bottom = 84.dp), contentAlignment = Alignment.Center) {
                                    EmptyState(
                                        icon = Icons.Outlined.Person,
                                        title = "No Cloud Faces Yet",
                                        description = "Add photos with people for ${activeAccount?.email ?: "this account"} to cluster upright faces on-device."
                                    )
                                }
                            } else {
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(3),
                                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = AppSpacing.bottomScrollPadding),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(18.dp),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    items(cloudPeople, key = { it.personId }) { person ->
                                        CloudPersonAvatarCard(
                                            person = person,
                                            avatarSizeDp = 88,
                                            showNewBadge = person.isWithinThreeDays(badgeClockMillis),
                                            onClick = { selectedPersonCluster = person },
                                            onNameClick = { personPendingRename = person }
                                        )
                                    }
                                }
                            }
                        }

                        GooglePhotosFilter.ALBUMS -> {
                            if (cloudAlbums.isEmpty()) {
                                Box(modifier = Modifier.fillMaxSize().padding(bottom = 84.dp), contentAlignment = Alignment.Center) {
                                    EmptyState(
                                        icon = Icons.Outlined.PhotoLibrary,
                                        title = "No Cloud Albums Yet",
                                        description = "Add photos via Google Photos Picker to organize them cleanly per Gmail account."
                                    )
                                }
                            } else {
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(2),
                                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = AppSpacing.bottomScrollPadding),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    items(cloudAlbums, key = { it.albumName }) { album ->
                                        CloudAlbumCarouselCard(
                                            album = album,
                                            modifier = Modifier.fillMaxWidth(),
                                            onClick = { selectedAlbumName = album.albumName }
                                        )
                                    }
                                }
                            }
                        }

                        GooglePhotosFilter.DATE -> {
                            Column(modifier = Modifier.fillMaxSize()) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    item(key = "pick_exact_date") {
                                        var showCloudDatePicker by remember { mutableStateOf(false) }
                                        if (showCloudDatePicker) {
                                            val cal = Calendar.getInstance()
                                            GlimpseDatePickerDialog(
                                                initialYear = cal.get(Calendar.YEAR),
                                                initialMonthZeroBased = cal.get(Calendar.MONTH),
                                                initialDayOfMonth = cal.get(Calendar.DAY_OF_MONTH),
                                                confirmLabel = "Done",
                                                onDismiss = { showCloudDatePicker = false },
                                                onDateSelected = { y, m, d ->
                                                    selectedYearMonth = null
                                                    selectedDayKey = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d)
                                                    showCloudDatePicker = false
                                                }
                                            )
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(if (selectedDayKey != null) colors.primaryButtonFill else pillBg)
                                                .border(1.dp, pillBorder, CircleShape)
                                                .clickable { showCloudDatePicker = true }
                                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                        ) {
                                            Icon(
                                                Icons.Outlined.CalendarMonth,
                                                contentDescription = null,
                                                tint = if (selectedDayKey != null) colors.primaryButtonContent else colors.textPrimary,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text(
                                                text = selectedDayKey ?: "Pick Date",
                                                color = if (selectedDayKey != null) colors.primaryButtonContent else colors.textPrimary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }

                                    item(key = "all_dates_chip") {
                                        val isAll = selectedYearMonth == null && selectedDayKey == null
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(if (isAll) colors.primaryButtonFill else pillBg)
                                                .border(1.dp, pillBorder, CircleShape)
                                                .clickable {
                                                    selectedYearMonth = null
                                                    selectedDayKey = null
                                                }
                                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                        ) {
                                            Text(
                                                "All Dates",
                                                color = if (isAll) colors.primaryButtonContent else colors.textPrimary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }

                                    items(availableMonths, key = { it.first }) { (key, label) ->
                                        val isSel = selectedYearMonth == key && selectedDayKey == null
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(if (isSel) colors.primaryButtonFill else pillBg)
                                                .border(1.dp, pillBorder, CircleShape)
                                                .clickable {
                                                    selectedDayKey = null
                                                    selectedYearMonth = key
                                                }
                                                .padding(horizontal = 12.dp, vertical = 7.dp)
                                        ) {
                                            Text(
                                                label,
                                                color = if (isSel) colors.primaryButtonContent else colors.textPrimary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                }

                                CloudThreeColGrid(
                                    items = filteredCloudMedia,
                                    selectedIds = selectedIds,
                                    isSelectionMode = isCloudMultiSelectMode,
                                    onItemTap = { media ->
                                        if (isCloudMultiSelectMode) toggleCappedSelection(media.id)
                                        else if (media.isVideo) onPlayCloudVideo(media)
                                        else {
                                            openCloudViewerList = filteredCloudMedia
                                            openCloudViewerMediaId = media.id
                                        }
                                    },
                                    onItemLongPress = { media ->
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        toggleCappedSelection(media.id)
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        GooglePhotosFilter.RECYCLE_BIN -> {
                            if (filteredCloudMedia.isEmpty()) {
                                Box(modifier = Modifier.fillMaxSize().padding(bottom = 84.dp), contentAlignment = Alignment.Center) {
                                    EmptyState(
                                        icon = Icons.Outlined.DeleteOutline,
                                        title = "Cloud Recycle Bin Empty",
                                        description = "Deleted items from ${activeAccount?.email ?: "this Gmail account"} stay isolated here for easy restore."
                                    )
                                }
                            } else {
                                CloudThreeColGrid(
                                    items = filteredCloudMedia,
                                    selectedIds = selectedIds,
                                    isSelectionMode = isCloudMultiSelectMode,
                                    onItemTap = { media -> toggleCappedSelection(media.id) },
                                    onItemLongPress = { media ->
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        toggleCappedSelection(media.id)
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        else -> {
                            if (filteredCloudMedia.isEmpty()) {
                                Box(modifier = Modifier.fillMaxSize().padding(bottom = 84.dp), contentAlignment = Alignment.Center) {
                                    EmptyState(
                                        icon = AppIcons.CloudPhotos,
                                        title = "No ${activeFilter.label} Found",
                                        description = "Add more cloud media or switch Gmail accounts above."
                                    )
                                }
                            } else {
                                CloudThreeColGrid(
                                    items = filteredCloudMedia,
                                    selectedIds = selectedIds,
                                    isSelectionMode = isCloudMultiSelectMode,
                                    onItemTap = { media ->
                                        if (isCloudMultiSelectMode) toggleCappedSelection(media.id)
                                        else if (media.isVideo) onPlayCloudVideo(media)
                                        else {
                                            openCloudViewerList = filteredCloudMedia
                                            openCloudViewerMediaId = media.id
                                        }
                                    },
                                    onItemLongPress = { media ->
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        toggleCappedSelection(media.id)
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }
            }
        }

        if (!googlePhotosImportMessage.isNullOrBlank()) {
            GooglePhotosImportProgressPill(
                message = googlePhotosImportMessage,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 104.dp, start = 16.dp, end = 16.dp)
            )
        }

        // Frosted Liquid Glass Multi-Select Dock (Max 10 at once): Download & Delete / Restore
        if (isCloudMultiSelectMode) {
            val pool = if (activeFilter == GooglePhotosFilter.RECYCLE_BIN) recycledCloudMedia else cloudMedia
            val chosenItems = remember(pool, selectedIds) { pool.filter { it.id in selectedIds } }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 18.dp)
                    .clip(CircleShape)
                    .background(if (isDark) Color(0xF0121216) else Color(0xF5FFFFFF))
                    .border(1.dp, pillBorder, CircleShape)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (activeFilter == GooglePhotosFilter.RECYCLE_BIN) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.primaryButtonFill)
                            .clickable {
                                onRestoreCloudFromRecycleBin(selectedIds)
                                selectedIds = emptySet()
                            }
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Outlined.RestoreFromTrash, contentDescription = null, tint = colors.primaryButtonContent, modifier = Modifier.size(17.dp))
                        Text("Restore (${chosenItems.size})", color = colors.primaryButtonContent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }

                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0x22FF453A))
                            .clickable {
                                onPermanentlyDeleteCloudMedia(selectedIds)
                                selectedIds = emptySet()
                            }
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = Color(0xFFFF6B6B), modifier = Modifier.size(17.dp))
                        Text("Delete (${chosenItems.size})", color = Color(0xFFFF6B6B), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    val allChosenFav = chosenItems.isNotEmpty() && chosenItems.all { it.isFavorite }
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(pillBg)
                            .border(1.dp, pillBorder, CircleShape)
                            .clickable {
                                onToggleCloudFavorite(selectedIds, !allChosenFav)
                                selectedIds = emptySet()
                            }
                            .padding(horizontal = 13.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = if (allChosenFav) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = null,
                            tint = if (allChosenFav) Color(0xFFFF4D6D) else colors.textPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (allChosenFav) "Unfavorite" else "Favorite",
                            color = colors.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.primaryButtonFill)
                            .clickable {
                                onDownloadCloudMedia(chosenItems)
                                selectedIds = emptySet()
                            }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(Icons.Outlined.CloudDownload, contentDescription = null, tint = colors.primaryButtonContent, modifier = Modifier.size(16.dp))
                        Text("Download (${chosenItems.size})", color = colors.primaryButtonContent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }

                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0x22FF453A))
                            .clickable {
                                onMoveCloudToRecycleBin(selectedIds)
                                selectedIds = emptySet()
                            }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = Color(0xFFFF6B6B), modifier = Modifier.size(16.dp))
                        Text("Delete", color = Color(0xFFFF6B6B), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        // Solo Cloud Stream Full-Screen Viewer + Info Sheet (mounted INSIDE root Box so Z-order & touch dispatch overlay cleanly)
        openCloudViewerMediaId?.let { viewerId ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(80f)
            ) {
                CloudMediaViewerOverlay(
                    items = openCloudViewerList,
                    initialMediaId = viewerId,
                    accountEmail = activeAccount?.email ?: "Google Photos",
                    onLoadPeopleInMedia = onLoadPeopleInCloudMedia,
                    onLoadAlbumsForMedia = onLoadAlbumsForCloudMedia,
                    onDownloadClick = { onDownloadCloudMedia(listOf(it)) },
                    onShareClick = { onShareCloudMedia(it) },
                    onRefreshMediaUrl = onRefreshMediaUrl,
                    onMoveToRecycleBinClick = { onMoveCloudToRecycleBin(setOf(it.id)) },
                    onToggleFavorite = { media, fav -> onToggleCloudFavorite(setOf(media.id), fav) },
                    onPlayCloudVideo = {
                        openCloudViewerMediaId = null
                        onPlayCloudVideo(it)
                    },
                    onPersonClick = { pid ->
                        openCloudViewerMediaId = null
                        selectedPersonCluster = cloudPeople.find { it.personId == pid }
                    },
                    onAlbumClick = { albName ->
                        openCloudViewerMediaId = null
                        selectedAlbumName = albName
                    },
                    onClose = { openCloudViewerMediaId = null }
                )
            }
        }
    }

    // Multi-Account Switcher + Connection & BYOK Sheet (`99896.jpg`)
    if (showAccountSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        val hasCustomClientId = GoogleAccountTokenVault.isValidOAuthClientId(customClientId)
        ModalBottomSheet(
            onDismissRequest = { showAccountSheet = false },
            sheetState = sheetState,
            shape = sheetShape,
            containerColor = Color.Transparent,
            scrimColor = Color.Black.copy(alpha = 0.62f),
            dragHandle = null
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(sheetShape)
                    .background(if (isDark) Color(0xF50B0B0E) else Color.White)
                    .border(1.dp, colors.border, sheetShape)
                    .imePadding()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(38.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(colors.textSecondary.copy(alpha = 0.35f))
                )
                Text(
                    text = "Google Photos Connection",
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Bold
                    )
                )

                if (connectedAccounts.isNotEmpty()) {
                    connectedAccounts.forEach { acc ->
                        val isActiveAcc = acc.subId == activeAccount?.subId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isActiveAcc) pillBg else Color.Transparent)
                                .border(1.dp, if (isActiveAcc) pillBorder else Color.Transparent, RoundedCornerShape(14.dp))
                                .clickable {
                                    onSwitchGoogleAccount(acc.subId)
                                    showAccountSheet = false
                                }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(colors.primaryButtonFill),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AccountAvatarContent(account = acc, textColor = colors.primaryButtonContent)
                                }
                                Column {
                                    Text(acc.displayName, color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(acc.email, color = colors.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (isActiveAcc) {
                                    Icon(Icons.Rounded.Check, contentDescription = "Active", tint = Color(0xFF4ADE80), modifier = Modifier.size(18.dp))
                                }
                                TextButton(onClick = { accountPendingDisconnect = acc }) {
                                    Text("Remove", color = Color(0xFFFF6B6B), fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                AccountSheetActionRow(
                    icon = Icons.Outlined.Add,
                    label = "Connect Another Google Account",
                    onClick = {
                        showAccountSheet = false
                        onAddGoogleAccountClick()
                    }
                )
                HorizontalDivider(color = colors.borderSubtle)
                AccountSheetActionRow(
                    icon = Icons.Outlined.Key,
                    label = "Cloud API & OAuth Credentials",
                    badgeText = if (hasCustomClientId) "Configured • Ready" else "Setup Required",
                    badgeColor = if (hasCustomClientId) Color(0xFF22C55E) else Color(0xFFF59E0B),
                    onClick = {
                        showAccountSheet = false
                        showCredentialsSheet = true
                    }
                )
                AccountSheetActionRow(
                    icon = Icons.Outlined.CloudDownload,
                    label = "Sync Library & Drive Automatically",
                    onClick = {
                        showAccountSheet = false
                        onRefreshCloudSyncClick()
                    }
                )
                AccountSheetActionRow(
                    icon = Icons.Outlined.Add,
                    label = "Pick Specific Photos (+ Add Photos)",
                    onClick = {
                        showAccountSheet = false
                        onBrowseCloudClick()
                    }
                )
                AccountSheetActionRow(
                    icon = Icons.Outlined.PhotoLibrary,
                    label = "Import Takeout Archive (.zip)",
                    badgeText = "Unlimited",
                    badgeColor = Color(0xFF22C55E),
                    onClick = {
                        showAccountSheet = false
                        onImportTakeoutClick()
                    }
                )
                AccountSheetActionRow(
                    icon = Icons.Outlined.PhotoLibrary,
                    label = "Import Extracted Takeout Folder",
                    badgeText = "Unlimited",
                    badgeColor = Color(0xFF22C55E),
                    onClick = {
                        showAccountSheet = false
                        onImportTakeoutFolderClick()
                    }
                )
                AccountSheetActionRow(
                    icon = Icons.Outlined.Settings,
                    label = "Cloud Media Settings",
                    onClick = {
                        showAccountSheet = false
                        if (!GooglePhotosBridge.openCloudMediaSettings(context)) {
                            Toast.makeText(context, "Cloud Media settings not available", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
                if (activeAccount != null) {
                    AccountSheetActionRow(
                        icon = Icons.Outlined.CloudOff,
                        label = "Disconnect ${activeAccount.email}",
                        tint = Color(0xFFFF6B6B),
                        onClick = {
                            showAccountSheet = false
                            selectedIds = emptySet()
                            onRemoveGoogleAccount(activeAccount.subId)
                        }
                    )
                } else {
                    AccountSheetActionRow(
                        icon = Icons.Outlined.CloudOff,
                        label = "Disconnect Google Photos",
                        tint = Color(0xFFFF6B6B),
                        onClick = {
                            showAccountSheet = false
                            selectedIds = emptySet()
                            onSetConnected(false)
                        }
                    )
                }
            }
        }
    }

    if (showAddPhotosSheet) {
        val addSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val addSheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        val nextBatchStart = cloudMedia.size + 1
        val nextBatchEnd = cloudMedia.size + 2000
        ModalBottomSheet(
            onDismissRequest = { showAddPhotosSheet = false },
            sheetState = addSheetState,
            shape = addSheetShape,
            containerColor = Color.Transparent,
            scrimColor = Color.Black.copy(alpha = 0.62f),
            dragHandle = null
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(addSheetShape)
                    .background(if (isDark) Color(0xF50B0B0E) else Color.White)
                    .border(1.dp, colors.border, addSheetShape)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(38.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(colors.textSecondary.copy(alpha = 0.35f))
                )
                Text(
                    text = "Add & Sync Cloud Photos",
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Bold
                    )
                )
                Text(
                    text = "Load 10,000+ photos automatically via Google Drive or Takeout without any 2,000-photo manual picker cap.",
                    color = colors.textSecondary,
                    fontSize = 12.sp
                )
                AccountSheetActionRow(
                    icon = Icons.Outlined.CloudDownload,
                    label = "Sync Google Drive & Library (Zero-Picker)",
                    badgeText = "Unlimited",
                    badgeColor = Color(0xFF22C55E),
                    onClick = {
                        showAddPhotosSheet = false
                        onRefreshCloudSyncClick()
                    }
                )
                AccountSheetActionRow(
                    icon = Icons.Outlined.PhotoLibrary,
                    label = "Import Full Google Photos Archive (.zip)",
                    badgeText = "Unlimited",
                    badgeColor = Color(0xFF22C55E),
                    onClick = {
                        showAddPhotosSheet = false
                        onImportTakeoutClick()
                    }
                )
                AccountSheetActionRow(
                    icon = Icons.Outlined.PhotoLibrary,
                    label = "Import Extracted Takeout Folder",
                    badgeText = "Unlimited",
                    badgeColor = Color(0xFF22C55E),
                    onClick = {
                        showAddPhotosSheet = false
                        onImportTakeoutFolderClick()
                    }
                )
                AccountSheetActionRow(
                    icon = Icons.Outlined.Add,
                    label = if (cloudMedia.isEmpty()) "Pick from Google Photos" else "Import Next Batch ($nextBatchStart – $nextBatchEnd)",
                    badgeText = "Append",
                    badgeColor = Color(0xFF60A5FA),
                    onClick = {
                        showAddPhotosSheet = false
                        onBrowseCloudClick()
                    }
                )
            }
        }
    }

    if (showCredentialsSheet) {
        CloudCredentialsSheet(
            initialClientId = customClientId,
            driveSyncEnabled = driveSyncEnabled,
            onToggleDriveSync = onToggleDriveSync,
            driveAutoBackupEnabled = driveAutoBackupEnabled,
            onToggleDriveAutoBackup = onToggleDriveAutoBackup,
            onSaveCredentials = onSaveCustomCredentials,
            onClearCredentials = onClearCustomCredentials,
            onDismiss = { showCredentialsSheet = false }
        )
    }

    accountPendingDisconnect?.let { target ->
        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = { accountPendingDisconnect = null },
            containerColor = if (isDark) Color(0xFF141416) else Color.White,
            title = { Text("Disconnect ${target.email}?", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Only this Gmail account's OAuth tokens, cloud cache, face clusters, and Cloud Recycle Bin will be cleared. Other accounts and your phone's local gallery stay untouched.",
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRemoveGoogleAccount(target.subId)
                        accountPendingDisconnect = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444), contentColor = Color.White)
                ) { Text("Disconnect") }
            },
            dismissButton = {
                TextButton(onClick = { accountPendingDisconnect = null }) { Text("Cancel", color = colors.textSecondary) }
            }
        )
    }

    personPendingRename?.let { target ->
        val initialText = target.name.orEmpty()
        var nameFieldValue by remember(target.personId) {
            mutableStateOf(TextFieldValue(initialText, selection = TextRange(initialText.length)))
        }
        var pendingDuplicateMerge by remember(target.personId) { mutableStateOf<CloudPersonCluster?>(null) }
        val focusRequester = remember { FocusRequester() }

        LaunchedEffect(target.personId) {
            runCatching { focusRequester.requestFocus() }
        }

        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = {
                pendingDuplicateMerge = null
                personPendingRename = null
            },
            containerColor = if (isDark) Color(0xFF141416) else Color.White,
            title = { Text("Name Cloud Person", color = colors.textPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(
                    value = nameFieldValue,
                    onValueChange = { nameFieldValue = it },
                    placeholder = { Text("Enter name", color = colors.textSecondary) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                )
            },
            confirmButton = {
                Button(
                    enabled = nameFieldValue.text.isNotBlank(),
                    onClick = {
                        val cleanName = nameFieldValue.text.trim()
                        val duplicate = findDuplicateNamedCloudCluster(
                            clusters = cloudPeople,
                            candidateName = cleanName,
                            excludePersonId = target.personId
                        )
                        if (duplicate != null) {
                            pendingDuplicateMerge = duplicate
                        } else {
                            onRenameCloudPerson(target.personId, cleanName)
                            personPendingRename = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primaryButtonFill,
                        contentColor = colors.primaryButtonContent
                    )
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = {
                    pendingDuplicateMerge = null
                    personPendingRename = null
                }) { Text("Cancel", color = colors.textSecondary) }
            }
        )

        pendingDuplicateMerge?.let { existingCluster ->
            val existingLabel = existingCluster.name?.takeIf { it.isNotBlank() } ?: existingCluster.displayName
            DuplicatePersonNameMergeDialog(
                existingName = existingLabel,
                existingPhotoCount = existingCluster.photoCount,
                sourcePhotoCount = target.photoCount,
                existingAvatar = {
                    CloudPersonAvatarCircle(avatarPath = existingCluster.avatarPath, sizeDp = 56)
                },
                sourceAvatar = {
                    CloudPersonAvatarCircle(avatarPath = target.avatarPath, sizeDp = 56)
                },
                onConfirmMerge = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onMergeCloudPeople(target.personId, existingCluster.personId)
                    if (selectedPersonCluster?.personId == target.personId) {
                        selectedPersonCluster = null
                    }
                    pendingDuplicateMerge = null
                    personPendingRename = null
                    Toast.makeText(context, "Merged into $existingLabel", Toast.LENGTH_SHORT).show()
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

    if (showNewAlbumDialog) {
        var albumTitleInput by remember { mutableStateOf("") }
        var albumPickedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = { showNewAlbumDialog = false },
            containerColor = if (isDark) Color(0xFF141416) else Color.White,
            title = { Text("New Cloud Album", color = colors.textPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = albumTitleInput,
                        onValueChange = { albumTitleInput = it },
                        placeholder = { Text("Album name", color = colors.textSecondary) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = if (cloudMedia.isEmpty()) {
                            "Pick cloud photos first via + Add Photos"
                        } else {
                            "Tap photos below (${albumPickedIds.size} selected)"
                        },
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                    if (cloudMedia.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(cloudMedia.take(20), key = { it.id }) { media ->
                                val picked = media.id in albumPickedIds
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(
                                            width = if (picked) 2.dp else 1.dp,
                                            color = if (picked) colors.primaryButtonFill else pillBorder,
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        .clickable {
                                            albumPickedIds = if (picked) albumPickedIds - media.id else albumPickedIds + media.id
                                        }
                                ) {
                                    val thumb = remember(media.ownerSubId, media.mediaItemId, media.cachedBaseUrl) {
                                        CloudMediaThumbModel(media.ownerSubId, media.mediaItemId, CloudImageLoader.buildStreamGridUrl(media))
                                    }
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(thumb)
                                            .diskCachePolicy(CachePolicy.ENABLED)
                                            .memoryCachePolicy(CachePolicy.ENABLED)
                                            .build(),
                                        imageLoader = CloudImageLoader.get(context),
                                        contentDescription = media.filename,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    if (picked) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(3.dp)
                                                .size(16.dp)
                                                .clip(CircleShape)
                                                .background(colors.primaryButtonFill),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Rounded.Check, contentDescription = null, tint = colors.primaryButtonContent, modifier = Modifier.size(11.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = albumTitleInput.isNotBlank() && albumPickedIds.isNotEmpty(),
                    onClick = {
                        onCreateCloudAlbum(albumTitleInput.trim(), albumPickedIds)
                        showNewAlbumDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primaryButtonFill,
                        contentColor = colors.primaryButtonContent
                    )
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewAlbumDialog = false }) { Text("Cancel", color = colors.textSecondary) }
            }
        )
    }
}

@Composable
private fun AccountAvatarContent(
    account: ConnectedGoogleAccountEntity?,
    textColor: Color,
    fontSizeSp: Int = 14
) {
    val context = LocalContext.current
    if (account != null && !account.avatarUrl.isNullOrBlank()) {
        AsyncImage(
            model = ImageRequest.Builder(context).data(account.avatarUrl).build(),
            imageLoader = AppImageLoader.get(context),
            contentDescription = account.email,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().clip(CircleShape)
        )
    } else {
        val letter = account?.email?.firstOrNull()?.uppercaseChar()?.toString() ?: "G"
        Text(
            text = letter,
            color = textColor,
            fontSize = fontSizeSp.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun CloudPersonAvatarCircle(
    avatarPath: String,
    sizeDp: Int
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(if (colors.isDark) Color(0xFF141418) else Color(0xFFE5E7EB))
            .border(1.dp, colors.border, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        val avFile = File(avatarPath)
        if (avFile.exists()) {
            AsyncImage(
                model = avFile,
                imageLoader = AppImageLoader.get(context),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(Icons.Outlined.Person, contentDescription = null, tint = colors.textSecondary)
        }
    }
}

@Composable
private fun CloudPersonAvatarCard(
    person: CloudPersonCluster,
    avatarSizeDp: Int = 58,
    showNewBadge: Boolean = false,
    onClick: () -> Unit,
    onNameClick: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width((avatarSizeDp + 16).dp)
            .clickable(onClick = onClick)
    ) {
        Box(modifier = Modifier.size(avatarSizeDp.dp)) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(CircleShape)
                    .background(if (colors.isDark) Color(0xFF141418) else Color(0xFFE5E7EB))
                    .border(1.dp, colors.border, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                val avFile = File(person.avatarPath)
                if (avFile.exists()) {
                    AsyncImage(
                        model = avFile,
                        imageLoader = AppImageLoader.get(context),
                        contentDescription = person.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(Icons.Outlined.Person, contentDescription = null, tint = colors.textSecondary)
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
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = person.displayName,
            color = if (person.isNamed) colors.textPrimary else colors.textSecondary,
            fontSize = 11.sp,
            fontWeight = if (person.isNamed) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = if (!person.isNamed) Modifier.clickable(onClick = onNameClick) else Modifier
        )
    }
}

@Composable
private fun CloudSectionHeader(
    title: String,
    actionText: String? = null,
    onSeeAll: (() -> Unit)? = null
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = colors.textPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold
        )
        if (!actionText.isNullOrBlank() && onSeeAll != null) {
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
                    color = colors.textSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun CloudPinnedChip(
    title: String,
    count: Int,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accentColor: Color? = null,
    accentBgAlpha: Float = 0.12f,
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
                .background(
                    accentColor?.copy(alpha = accentBgAlpha)
                        ?: if (colors.isDark) Color(0x16FFFFFF) else Color(0x0A000000)
                )
                .border(1.dp, accentColor?.copy(alpha = 0.28f) ?: colors.border, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor ?: colors.textPrimary,
                modifier = Modifier.size(17.dp)
            )
        }
        Column {
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
            Text(
                text = "$count items",
                color = colors.textSecondary,
                fontSize = 10.sp
            )
        }
    }
}

@Composable
private fun CloudPersonPlaceholderCard(onClick: () -> Unit) {
    val colors = LocalAppColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(88.dp)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .clip(CircleShape)
                .background(colors.cardFillBrush)
                .border(1.5.dp, colors.cardBorderBrush, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Outlined.Person, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(28.dp))
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text("No faces yet", color = colors.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun CloudNewAlbumActionCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(colors.cardFillBrush)
            .border(1.dp, colors.cardBorderBrush, shape)
            .clickable(onClick = onClick)
            .padding(14.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceElevated)
                    .border(1.dp, colors.border, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.Add, contentDescription = "New Album", tint = colors.textPrimary, modifier = Modifier.size(22.dp))
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "New Album",
                color = colors.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun CloudViewAllCard(
    label: String,
    isCircular: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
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
private fun CloudCenteredSubHeader(
    title: String,
    subtitle: String,
    pillBg: Color,
    pillBorder: Color,
    onBackClick: () -> Unit,
    trailingAction: (@Composable () -> Unit)? = null
) {
    val colors = LocalAppColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        IconButton(
            onClick = onBackClick,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .size(36.dp)
                .clip(CircleShape)
                .background(pillBg)
                .border(1.dp, pillBorder, CircleShape)
        ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = colors.textPrimary, modifier = Modifier.size(18.dp))
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 88.dp)
        ) {
            Text(
                text = title,
                color = colors.textPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = colors.textSecondary,
                fontSize = 11.sp
            )
        }
        if (trailingAction != null) {
            Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                trailingAction()
            }
        }
    }
}

@Composable
private fun CloudAlbumCarouselCard(
    album: CloudAlbumSummary,
    modifier: Modifier = Modifier.width(136.dp).height(164.dp),
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (colors.isDark) Color(0xFF101014) else Color(0xFFE5E7EB))
            .border(BorderStroke(1.dp, colors.border), shape)
            .clickable(onClick = onClick)
    ) {
        val coverModel = remember(album.coverMedia.ownerSubId, album.coverMedia.mediaItemId, album.coverMedia.cachedBaseUrl) {
            CloudMediaThumbModel(
                ownerSubId = album.coverMedia.ownerSubId,
                mediaItemId = album.coverMedia.mediaItemId,
                imageUrl = CloudImageLoader.buildStreamGridUrl(album.coverMedia)
            )
        }
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(coverModel)
                .size(360, 360)
                .crossfade(false)
                .diskCachePolicy(CachePolicy.ENABLED)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .build(),
            imageLoader = CloudImageLoader.get(context),
            contentDescription = album.albumName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
                .padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            Column {
                Text(
                    text = album.albumName,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${album.itemCount} items",
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 10.sp
                )
            }
        }
    }
}

@Composable
private fun CloudThreeColGrid(
    items: List<CloudMediaEntity>,
    selectedIds: Set<Long>,
    isSelectionMode: Boolean,
    onItemTap: (CloudMediaEntity) -> Unit,
    onItemLongPress: (CloudMediaEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        contentPadding = PaddingValues(start = 4.dp, end = 4.dp, top = 4.dp, bottom = if (isSelectionMode) 128.dp else AppSpacing.bottomScrollPadding),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
    ) {
        items(items, key = { it.id }) { media ->
            CloudGridCell(
                media = media,
                isSelected = media.id in selectedIds,
                isSelectionMode = isSelectionMode,
                cornerRadiusDp = 10,
                onClick = { onItemTap(media) },
                onLongClick = { onItemLongPress(media) }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CloudGridCell(
    media: CloudMediaEntity,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    cornerRadiusDp: Int = 10
) {
    val context = LocalContext.current
    val boundsRegistry = LocalThumbnailBoundsRegistry.current
    if (boundsRegistry != null) {
        DisposableEffect(media.id, boundsRegistry) {
            onDispose { boundsRegistry.removeCloudMediaBounds(media.id) }
        }
    }
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    boundsRegistry?.updateCloudMediaBounds(media.id, coords.boundsInRoot())
                }
            }
            .clip(RoundedCornerShape(cornerRadiusDp.dp))
            .background(Color(0xFF101014))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        val model = remember(media.ownerSubId, media.mediaItemId, media.cachedBaseUrl) {
            CloudMediaThumbModel(media.ownerSubId, media.mediaItemId, CloudImageLoader.buildStreamGridUrl(media))
        }
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(model)
                .size(360, 360)
                .crossfade(false)
                .diskCachePolicy(CachePolicy.ENABLED)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .build(),
            imageLoader = CloudImageLoader.get(context),
            contentDescription = media.filename,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        if (media.isFavorite && !isSelectionMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.56f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Favorite, contentDescription = null, tint = Color(0xFFFF4D6D), modifier = Modifier.size(12.dp))
            }
        }
        if (media.isVideo) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(5.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                if (media.durationMs > 0L) {
                    Text(
                        text = VideoMediaItem.formatDuration(media.durationMs),
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(11.dp))
            }
        }
        if (isSelectionMode || isSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) Color.White else Color.Black.copy(alpha = 0.55f))
                    .border(1.5.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(14.dp))
                }
            }
        }
    }
}

@Composable
private fun AccountSheetActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = LocalAppColors.current.textPrimary,
    badgeText: String? = null,
    badgeColor: Color = Color(0xFF22C55E),
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = tint,
                    fontWeight = FontWeight.Medium
                )
            )
        }
        if (!badgeText.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(badgeColor.copy(alpha = 0.16f))
                    .padding(horizontal = 9.dp, vertical = 3.dp)
            ) {
                Text(badgeText, color = badgeColor, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
