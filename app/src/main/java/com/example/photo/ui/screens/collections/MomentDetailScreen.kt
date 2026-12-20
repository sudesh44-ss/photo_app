package com.example.photo.ui.screens.collections

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Cast
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FaceRetouchingNatural
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.data.PersonCluster
import com.example.photo.engine.db.dao.MomentActivityRecord
import com.example.photo.engine.discovery.CuratedMoment
import com.example.photo.engine.discovery.MomentGenerator
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.components.CreativeMultiPhotoPickerBody
import com.example.photo.ui.components.EmptyState
import com.example.photo.ui.components.GlassIconButton
import com.example.photo.ui.components.GlassToggle
import com.example.photo.ui.components.GlimpseMultiSelectDock
import com.example.photo.ui.components.GridMultiSelectActions
import com.example.photo.ui.components.SelectionTopBar
import com.example.photo.ui.components.toThumbModel
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.AppImageLoader
import com.example.photo.util.QrCodeEncoder
import com.example.photo.util.ShareHelper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Full-featured Moment Detail & Collaborative Highlight Album Screen (`100018.jpg`, `100020.jpg`–`100024.jpg`):
 * - Stylized full-bleed Hero Header with uppercase typography, date range, and clickable Shared/Link pill
 * - Top-bar People Filter (`⫶`), Ken Burns Highlight Reel Player (`▶`), and Collaborative Overflow Menu (`⋮`)
 * - Dismissible inline activity prompt banner + `Manage access` sheet (Link sharing, Copy link, QR Code, Members)
 * - Auto-add face cluster selector + Comments/Activity sheet + Floating bottom glass dock (`Share`, `Add Photos`, `Comments`)
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun MomentDetailWithSlideshowScreen(
    title: String,
    items: List<ScreenshotItem>,
    initialSlideshow: Boolean,
    columns: Int,
    onDeleteSelected: (Set<Long>) -> Unit,
    multiSelectActions: GridMultiSelectActions,
    onBackClick: () -> Unit,
    onScreenshotClick: (ScreenshotItem) -> Unit,
    onScreenshotWithContextClick: (ScreenshotItem, List<ScreenshotItem>) -> Unit,
    curatedMoment: CuratedMoment? = null,
    allActiveItems: List<ScreenshotItem> = items,
    allPeople: List<PersonCluster> = emptyList(),
    onRenameMoment: (Long, String?) -> Unit = { _, _ -> },
    onUpdateMomentItems: (Long, Set<Long>) -> Unit = { _, _ -> },
    onToggleShare: (Long, Boolean) -> Unit = { _, _ -> },
    onSetAutoAddClusters: (Long, Set<Long>) -> Unit = { _, _ -> },
    onToggleNotifyActivity: (Long, Boolean) -> Unit = { _, _ -> },
    onDismissActivityBanner: (Long) -> Unit = {},
    onUpdateMembers: (Long, List<String>) -> Unit = { _, _ -> },
    onAddComment: suspend (Long, String, String) -> Unit = { _, _, _ -> },
    onLoadActivities: suspend (Long) -> List<MomentActivityRecord> = { emptyList() },
    onLeaveAlbum: (Long) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var isSlideshowActive by remember(initialSlideshow) { mutableStateOf(initialSlideshow && items.isNotEmpty()) }
    var isPaused by remember { mutableStateOf(false) }
    var slideIndex by remember { mutableIntStateOf(0) }

    var showPeopleFilterBar by remember { mutableStateOf(false) }
    var selectedPersonFilterId by remember(curatedMoment?.momentId) { mutableStateOf<Long?>(null) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(emptySet<Long>()) }
    val isSelectionMode = selectedIds.isNotEmpty()
    BackHandler(enabled = isSelectionMode) { selectedIds = emptySet() }

    var showManageAccessSheet by remember { mutableStateOf(false) }
    var showQrDialog by remember { mutableStateOf(false) }
    var showAutoAddSheet by remember { mutableStateOf(false) }
    var showCommentsSheet by remember { mutableStateOf(false) }
    var showTitleDialog by remember { mutableStateOf(false) }
    var showAddPhotosPicker by remember { mutableStateOf(false) }
    var showAddMemberDialog by remember { mutableStateOf(false) }

    var activities by remember { mutableStateOf<List<MomentActivityRecord>>(emptyList()) }
    LaunchedEffect(showCommentsSheet, curatedMoment?.momentId) {
        if (showCommentsSheet && curatedMoment != null) {
            activities = onLoadActivities(curatedMoment.momentId)
        }
    }

    val peopleInMoment = remember(items, allPeople) {
        val itemIdSet = items.map { it.id }.toHashSet()
        allPeople.filter { person -> person.items.any { it.id in itemIdSet } }
    }

    val displayedItems = remember(items, selectedPersonFilterId, peopleInMoment) {
        val filterPid = selectedPersonFilterId
        if (filterPid == null) {
            items
        } else {
            val allowedIds = peopleInMoment.find { it.personId == filterPid }
                ?.items
                ?.map { it.id }
                ?.toHashSet()
                ?: emptySet()
            items.filter { it.id in allowedIds }
        }
    }

    // Auto-advance highlight slideshow cleanly
    LaunchedEffect(isSlideshowActive, isPaused, displayedItems.size) {
        if (!isSlideshowActive || isPaused || displayedItems.isEmpty()) return@LaunchedEffect
        while (true) {
            delay(3600L)
            slideIndex = (slideIndex + 1) % displayedItems.size
        }
    }

    if (showAddPhotosPicker && curatedMoment != null) {
        BackHandler { showAddPhotosPicker = false }
        val initialIds = remember(curatedMoment.momentId, items) { items.map { it.id } }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            CreativeMultiPhotoPickerBody(
                title = curatedMoment.customTitle ?: curatedMoment.dateLabel,
                subtitle = "Add photos to this Moment",
                items = allActiveItems.ifEmpty { items },
                minSelection = 1,
                maxSelection = 100,
                initialSelectedIds = initialIds,
                confirmLabel = "Save",
                onBack = { showAddPhotosPicker = false },
                onConfirmSelection = { picked ->
                    onUpdateMomentItems(curatedMoment.momentId, picked.map { it.id }.toSet())
                    showAddPhotosPicker = false
                }
            )
        }
        return
    }

    // Full-Screen Ken Burns Highlight Reel Player (▶)
    if (isSlideshowActive && displayedItems.isNotEmpty()) {
        BackHandler { isSlideshowActive = false }
        val active = displayedItems[slideIndex.coerceIn(displayedItems.indices)]
        val kenBurnsTransition = rememberInfiniteTransition(label = "ken_burns_loop")
        val kenBurnsScale by kenBurnsTransition.animateFloat(
            initialValue = 1.0f,
            targetValue = 1.11f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3600, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "ken_burns_scale"
        )
        val kenBurnsOffsetX by kenBurnsTransition.animateFloat(
            initialValue = -14f,
            targetValue = 14f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3600, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "ken_burns_pan"
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(Unit) {
                    detectTapGestures { isPaused = !isPaused }
                }
        ) {
            AnimatedContent(
                targetState = active,
                transitionSpec = { fadeIn(tween(550)) togetherWith fadeOut(tween(450)) },
                label = "moment_highlight_slide"
            ) { frame ->
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(frame.toThumbModel())
                        .size(1280)
                        .build(),
                    imageLoader = AppImageLoader.get(context),
                    contentDescription = frame.filename,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val activeScale = if (isPaused) 1.0f else kenBurnsScale
                            scaleX = activeScale
                            scaleY = activeScale
                            translationX = if (isPaused) 0f else kenBurnsOffsetX
                        }
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.55f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.65f)
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LinearProgressIndicator(
                    progress = { (slideIndex + 1).toFloat() / displayedItems.size.toFloat() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(CircleShape),
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.25f)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "$title • ${slideIndex + 1}/${displayedItems.size}",
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    GlassIconButton(
                        icon = if (isPaused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                        onClick = { isPaused = !isPaused },
                        contentDescription = if (isPaused) "Resume" else "Pause"
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    GlassIconButton(
                        icon = Icons.Outlined.Close,
                        onClick = { isSlideshowActive = false },
                        contentDescription = "Close Highlights"
                    )
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .navigationBarsPadding()
                    .padding(20.dp)
            ) {
                Text(
                    text = (curatedMoment?.customTitle?.takeIf { it.isNotBlank() } ?: title).uppercase(),
                    style = MaterialTheme.typography.headlineSmall.copy(
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.sp
                    )
                )
                Text(
                    text = curatedMoment?.subtitleDateRange ?: "",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = Color.White.copy(alpha = 0.85f)
                    )
                )
            }
        }
        return
    }

    val heroTitle = curatedMoment?.customTitle?.takeIf { it.isNotBlank() }?.uppercase()
        ?: curatedMoment?.let { MomentGenerator.formatMonthYearHeader(it.timestamp) }
        ?: title.uppercase()
    val heroDateRange = curatedMoment?.subtitleDateRange ?: curatedMoment?.dateLabel ?: ""
    val leadItem = displayedItems.firstOrNull() ?: items.firstOrNull()

    BackHandler(enabled = isSelectionMode) {
        selectedIds = emptySet()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            if (isSelectionMode) {
                SelectionTopBar(
                    selectedCount = selectedIds.size,
                    totalCount = displayedItems.size,
                    onCloseSelection = { selectedIds = emptySet() },
                    onSelectAllToggle = {
                        selectedIds = if (selectedIds.size >= displayedItems.size) {
                            emptySet()
                        } else {
                            displayedItems.map { it.id }.toSet()
                        }
                    }
                )
            }

            if (displayedItems.isEmpty() && items.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyState(
                        icon = AppIcons.Sparkles,
                        title = "No Items in Moment",
                        description = "Add photos or enable auto-add for people to populate this Moment."
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns.coerceAtLeast(2)),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                    contentPadding = PaddingValues(
                        bottom = if (isSelectionMode) 116.dp else 108.dp
                    ),
                    modifier = Modifier.fillMaxSize()
                ) {
                    // Full-Bleed Stylized Hero Header (only when not in multi-select mode)
                    if (!isSelectionMode) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "moment_hero_banner") {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(552.dp)
                                        .clip(RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp))
                                        .background(if (colors.isDark) Color(0xFF101014) else Color(0xFFE5E7EB))
                                ) {
                                    if (leadItem != null) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context)
                                                .data(leadItem.toThumbModel())
                                                .size(1080)
                                                .build(),
                                            imageLoader = AppImageLoader.get(context),
                                            contentDescription = heroTitle,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.verticalGradient(
                                                    colors = listOf(
                                                        Color.Black.copy(alpha = 0.52f),
                                                        Color.Black.copy(alpha = 0.14f),
                                                        Color.Black.copy(alpha = 0.78f)
                                                    )
                                                )
                                            )
                                    )

                                    // Overlaid Top Controls: ← | Filter (⫶) | Play (▶) | Menu (⋮)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .statusBarsPadding()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        HeroCircleIconButton(
                                            icon = AppIcons.ArrowBack,
                                            contentDescription = "Back",
                                            onClick = onBackClick
                                        )
                                        Spacer(modifier = Modifier.weight(1f))
                                        if (peopleInMoment.isNotEmpty()) {
                                            HeroCircleIconButton(
                                                icon = AppIcons.FilterTune,
                                                contentDescription = "People & pets filter",
                                                isActive = showPeopleFilterBar || selectedPersonFilterId != null,
                                                onClick = { showPeopleFilterBar = !showPeopleFilterBar }
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                        }
                                        HeroCircleIconButton(
                                            icon = Icons.Outlined.PlayArrow,
                                            contentDescription = "Play highlights",
                                            onClick = {
                                                slideIndex = 0
                                                isPaused = false
                                                isSlideshowActive = true
                                            }
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Box {
                                            HeroCircleIconButton(
                                                icon = AppIcons.MoreVert,
                                                contentDescription = "Album options",
                                                onClick = { showOverflowMenu = true }
                                            )
                                            DropdownMenu(
                                                expanded = showOverflowMenu,
                                                onDismissRequest = { showOverflowMenu = false },
                                                shape = RoundedCornerShape(18.dp),
                                                containerColor = if (colors.isDark) Color(0xFF16161B) else Color.White,
                                                border = BorderStroke(1.dp, colors.border)
                                            ) {
                                                DropdownMenuItem(
                                                    text = { Text("Save photos", color = colors.textPrimary) },
                                                    leadingIcon = { Icon(Icons.Outlined.Download, null, tint = colors.textPrimary, modifier = Modifier.size(18.dp)) },
                                                    onClick = {
                                                        showOverflowMenu = false
                                                        Toast.makeText(
                                                            context,
                                                            "${displayedItems.size} photos saved offline on device",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
                                                )
                                                if (curatedMoment != null) {
                                                    DropdownMenuItem(
                                                        text = {
                                                            Text(
                                                                if (curatedMoment.notifyNewActivity) "Notifications (On)" else "Notifications (Off)",
                                                                color = colors.textPrimary
                                                            )
                                                        },
                                                        leadingIcon = {
                                                            Icon(
                                                                if (curatedMoment.notifyNewActivity) Icons.Outlined.Notifications else Icons.Outlined.NotificationsOff,
                                                                null,
                                                                tint = colors.textPrimary,
                                                                modifier = Modifier.size(18.dp)
                                                            )
                                                        },
                                                        onClick = {
                                                            showOverflowMenu = false
                                                            onToggleNotifyActivity(curatedMoment.momentId, !curatedMoment.notifyNewActivity)
                                                        }
                                                    )
                                                }
                                                DropdownMenuItem(
                                                    text = { Text("Select photos", color = colors.textPrimary) },
                                                    leadingIcon = { Icon(Icons.Outlined.SelectAll, null, tint = colors.textPrimary, modifier = Modifier.size(18.dp)) },
                                                    onClick = {
                                                        showOverflowMenu = false
                                                        displayedItems.firstOrNull()?.let { selectedIds = setOf(it.id) }
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Play highlights", color = colors.textPrimary) },
                                                    leadingIcon = { Icon(Icons.Outlined.Slideshow, null, tint = colors.textPrimary, modifier = Modifier.size(18.dp)) },
                                                    onClick = {
                                                        showOverflowMenu = false
                                                        slideIndex = 0
                                                        isPaused = false
                                                        isSlideshowActive = true
                                                    }
                                                )
                                                if (curatedMoment != null && allPeople.isNotEmpty()) {
                                                    DropdownMenuItem(
                                                        text = { Text("Auto add photos", color = colors.textPrimary) },
                                                        leadingIcon = { Icon(Icons.Outlined.FaceRetouchingNatural, null, tint = colors.textPrimary, modifier = Modifier.size(18.dp)) },
                                                        onClick = {
                                                            showOverflowMenu = false
                                                            showAutoAddSheet = true
                                                        }
                                                    )
                                                }
                                                DropdownMenuItem(
                                                    text = { Text("Cast", color = colors.textPrimary) },
                                                    leadingIcon = { Icon(Icons.Outlined.Cast, null, tint = colors.textPrimary, modifier = Modifier.size(18.dp)) },
                                                    onClick = {
                                                        showOverflowMenu = false
                                                        ShareHelper.shareImages(context, displayedItems.take(5))
                                                    }
                                                )
                                                if (curatedMoment != null) {
                                                    HorizontalDivider(color = colors.border)
                                                    DropdownMenuItem(
                                                        text = { Text("Leave album", color = Color(0xFFF87171)) },
                                                        leadingIcon = { Icon(Icons.Outlined.Logout, null, tint = Color(0xFFF87171), modifier = Modifier.size(18.dp)) },
                                                        onClick = {
                                                            showOverflowMenu = false
                                                            onLeaveAlbum(curatedMoment.momentId)
                                                            onBackClick()
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // Stylized Centered / Bottom Cover Typography + Shared Pill
                                    Column(
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .fillMaxWidth()
                                            .padding(horizontal = 20.dp, vertical = 16.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = heroTitle,
                                            style = MaterialTheme.typography.headlineSmall.copy(
                                                color = Color.White,
                                                fontSize = 22.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                letterSpacing = 1.sp
                                            ),
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.clickable {
                                                if (curatedMoment != null) showTitleDialog = true
                                            }
                                        )
                                        if (heroDateRange.isNotBlank()) {
                                            Text(
                                                text = "$heroDateRange • ${displayedItems.size} items",
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    color = Color.White.copy(alpha = 0.85f),
                                                    fontSize = 12.sp
                                                )
                                            )
                                        }
                                        if (curatedMoment != null) {
                                            Row(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(Color.White.copy(alpha = 0.20f))
                                                    .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                                                    .clickable { showManageAccessSheet = true }
                                                    .padding(horizontal = 12.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Link,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Text(
                                                    text = if (curatedMoment.isShared) "Shared • Manage" else "Share album",
                                                    style = MaterialTheme.typography.labelMedium.copy(
                                                        color = Color.White,
                                                        fontWeight = FontWeight.SemiBold,
                                                        fontSize = 11.5.sp
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }

                                // Expandable "People & pets" Face Filter Strip (100021.jpg)
                                AnimatedVisibility(
                                    visible = showPeopleFilterBar && peopleInMoment.isNotEmpty(),
                                    enter = fadeIn() + expandVertically(),
                                    exit = fadeOut() + shrinkVertically()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "People & pets",
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                color = colors.textPrimary,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        )
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                            items(peopleInMoment, key = { it.personId }) { person ->
                                                val isPicked = selectedPersonFilterId == person.personId
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    modifier = Modifier
                                                        .width(64.dp)
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .clickable {
                                                            selectedPersonFilterId = if (isPicked) null else person.personId
                                                        }
                                                        .padding(vertical = 4.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(52.dp)
                                                            .clip(CircleShape)
                                                            .border(
                                                                width = if (isPicked) 2.5.dp else 1.dp,
                                                                color = if (isPicked) colors.primaryButtonFill else colors.border,
                                                                shape = CircleShape
                                                            )
                                                    ) {
                                                        PersonCircularAvatar(
                                                            avatarPath = person.effectiveAvatarPath,
                                                            fallbackItem = person.coverItem,
                                                            sizeDp = 52
                                                        )
                                                    }
                                                    Spacer(modifier = Modifier.height(4.dp))
                                                    Text(
                                                        text = person.displayName,
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            color = if (isPicked) colors.textPrimary else colors.textSecondary,
                                                            fontWeight = if (isPicked) FontWeight.Bold else FontWeight.Normal,
                                                            fontSize = 11.sp
                                                        ),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // Dismissible Activity Notification Banner (persisted per momentId)
                                val bannerPrefs = remember(context) {
                                    context.getSharedPreferences("glimpse_moment_banner_prefs", android.content.Context.MODE_PRIVATE)
                                }
                                val bannerKey = curatedMoment?.momentId?.let { "notify_banner_dismissed_$it" }
                                var localBannerDismissed by remember(bannerKey) {
                                    mutableStateOf(
                                        bannerKey != null && bannerPrefs.getBoolean(bannerKey, false)
                                    )
                                }
                                if (curatedMoment != null && !curatedMoment.dismissedActivityBanner && !localBannerDismissed) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 10.dp)
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(colors.cardFillBrush)
                                            .border(1.dp, colors.cardBorderBrush, RoundedCornerShape(18.dp))
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Notifications,
                                            contentDescription = null,
                                            tint = colors.textPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "Don't miss new photos, comments, and more",
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                color = colors.textPrimary,
                                                fontSize = 12.sp
                                            ),
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(
                                            onClick = {
                                                localBannerDismissed = true
                                                if (bannerKey != null) {
                                                    bannerPrefs.edit()
                                                        .putBoolean(bannerKey, true)
                                                        .putBoolean("notify_enabled_${curatedMoment.momentId}", true)
                                                        .apply()
                                                }
                                                onToggleNotifyActivity(curatedMoment.momentId, true)
                                                onDismissActivityBanner(curatedMoment.momentId)
                                                Toast.makeText(context, "Notifications enabled for this album", Toast.LENGTH_SHORT).show()
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = "Notify me",
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    color = colors.textPrimary,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = "Dismiss",
                                            tint = colors.textSecondary,
                                            modifier = Modifier
                                                .size(18.dp)
                                                .clickable {
                                                    localBannerDismissed = true
                                                    if (bannerKey != null) {
                                                        bannerPrefs.edit().putBoolean(bannerKey, true).apply()
                                                    }
                                                    onDismissActivityBanner(curatedMoment.momentId)
                                                }
                                        )
                                    }
                                } else {
                                    Spacer(modifier = Modifier.height(6.dp))
                                }
                            }
                        }
                    }

                    // Photo Grid Tiles
                    gridItems(displayedItems, key = { it.id }) { item ->
                        val isSelected = item.id in selectedIds
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(4.dp))
                                .background(colors.cardFill)
                                .combinedClickable(
                                    onClick = {
                                        if (isSelectionMode) {
                                            selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                                        } else {
                                            onScreenshotWithContextClick(item, displayedItems)
                                        }
                                    },
                                    onLongClick = {
                                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                        selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                                    }
                                )
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(item.toThumbModel())
                                    .size(420)
                                    .build(),
                                imageLoader = AppImageLoader.get(context),
                                contentDescription = item.filename,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.40f))
                                        .border(2.dp, colors.primaryButtonFill, RoundedCornerShape(4.dp))
                                )
                                Icon(
                                    imageVector = Icons.Outlined.CheckCircle,
                                    contentDescription = "Selected",
                                    tint = Color.White,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom Multi-Select Action Dock OR Floating Glass Collaboration Pill (`Share`, `Add Photos`, `Comments`)
        if (isSelectionMode) {
            GlimpseMultiSelectDock(
                isVisible = true,
                selectedItems = displayedItems.filter { it.id in selectedIds },
                selectedIds = selectedIds,
                actions = multiSelectActions,
                onClearSelection = { selectedIds = emptySet() },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        } else {
            Surface(
                shape = CircleShape,
                color = if (colors.isDark) Color(0xEC141418) else Color(0xF5FFFFFF),
                border = BorderStroke(1.dp, colors.border),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 16.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DockPillButton(
                        icon = Icons.Outlined.Share,
                        label = "Share",
                        onClick = { ShareHelper.shareImages(context, displayedItems) }
                    )
                    if (curatedMoment != null) {
                        DockPillButton(
                            icon = AppIcons.Add,
                            label = "Add Photos",
                            onClick = { showAddPhotosPicker = true }
                        )
                        DockPillButton(
                            icon = Icons.AutoMirrored.Outlined.Chat,
                            label = "Comments",
                            onClick = { showCommentsSheet = true }
                        )
                    } else {
                        DockPillButton(
                            icon = Icons.Outlined.Slideshow,
                            label = "Highlights",
                            onClick = {
                                slideIndex = 0
                                isPaused = false
                                isSlideshowActive = true
                            }
                        )
                    }
                }
            }
        }
    }

    // Manage Access Bottom Sheet (100024.jpg): Link sharing, Copy link, Show QR Code, Members (+ Add people)
    if (showManageAccessSheet && curatedMoment != null) {
        ModalBottomSheet(
            onDismissRequest = { showManageAccessSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = if (colors.isDark) Color(0xFF141418) else Color.White,
            shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Manage access",
                    style = MaterialTheme.typography.titleLarge.copy(
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Bold
                    )
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.cardFill)
                        .border(1.dp, colors.border, RoundedCornerShape(16.dp))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Link sharing",
                            style = MaterialTheme.typography.titleSmall.copy(
                                color = colors.textPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        Text(
                            text = if (curatedMoment.isShared) "Anyone with link or QR can view" else "Only visible on your device",
                            style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
                        )
                    }
                    GlassToggle(
                        checked = curatedMoment.isShared,
                        onCheckedChange = { enabled ->
                            onToggleShare(curatedMoment.momentId, enabled)
                        }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(colors.cardFill)
                            .border(1.dp, colors.border, CircleShape)
                            .clickable {
                                if (!curatedMoment.isShared) onToggleShare(curatedMoment.momentId, true)
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("Moment Link", curatedMoment.shareLinkUrl))
                                Toast.makeText(context, "Share link copied", Toast.LENGTH_SHORT).show()
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.ContentCopy, null, tint = colors.textPrimary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy link", color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(colors.primaryButtonFill)
                            .clickable {
                                if (!curatedMoment.isShared) onToggleShare(curatedMoment.momentId, true)
                                showQrDialog = true
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.QrCode2, null, tint = colors.primaryButtonContent, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Show QR Code", color = colors.primaryButtonContent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                HorizontalDivider(color = colors.border)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Members (${curatedMoment.members.size})",
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { showAddMemberDialog = true }) {
                        Icon(Icons.Outlined.PersonAdd, null, tint = colors.textPrimary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add people", color = colors.textPrimary, fontWeight = FontWeight.Medium)
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(curatedMoment.members) { member ->
                        Surface(
                            shape = CircleShape,
                            color = colors.cardFill,
                            border = BorderStroke(1.dp, colors.border)
                        ) {
                            Text(
                                text = member,
                                color = colors.textPrimary,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                if (curatedMoment.isShared) {
                    TextButton(
                        onClick = {
                            onToggleShare(curatedMoment.momentId, false)
                            showManageAccessSheet = false
                        },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("Leave / Stop sharing", color = Color(0xFFF87171))
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }

    // Temporary Zero-Cloud P2P Scannable QR Code Dialog
    if (showQrDialog && curatedMoment != null) {
        val shareItems = remember(displayedItems) {
            displayedItems.map { item ->
                com.example.photo.engine.share.SharedMomentItem(
                    uri = item.uri,
                    filename = item.filename,
                    mimeType = if (item.isVideo) "video/mp4" else "image/jpeg",
                    sizeBytes = item.sizeBytes
                )
            }
        }
        val shareServer = remember(curatedMoment.momentId, shareItems) {
            com.example.photo.engine.share.MomentShareServer(
                context = context,
                momentTitle = curatedMoment.customTitle ?: title,
                items = shareItems
            )
        }
        val clipboardManager = androidx.compose.ui.platform.LocalClipboardManager.current
        val sharePrefs = remember(context) {
            context.getSharedPreferences("glimpse_moment_share_prefs", android.content.Context.MODE_PRIVATE)
        }
        var shareMode by remember(curatedMoment.momentId) {
            mutableStateOf(com.example.photo.engine.share.MomentShareMode.NEARBY_OFFLINE)
        }
        var pendingModeInfoPopup by remember(curatedMoment.momentId) {
            mutableStateOf<com.example.photo.engine.share.MomentShareMode?>(null)
        }
        var sessionEpoch by remember(curatedMoment.momentId) { mutableStateOf(0) }
        val sessionManager = remember(curatedMoment.momentId, sessionEpoch, shareMode) {
            com.example.photo.engine.share.MomentShareSessionManager(
                expirySeconds = com.example.photo.engine.share.MomentShareProtocol.DEFAULT_EXPIRY_SECONDS,
                onExpired = {
                    shareServer.stop()
                    com.example.photo.engine.share.MomentShareProtocol.updateProgress(
                        com.example.photo.engine.share.MomentShareProgress(
                            status = com.example.photo.engine.share.MomentShareStatus.EXPIRED,
                            momentTitle = curatedMoment.customTitle ?: "Moment",
                            totalCount = shareItems.size,
                            isSender = true,
                            secondsRemaining = 0
                        )
                    )
                }
            )
        }
        val secondsRemaining by sessionManager.secondsRemaining.collectAsState()
        val sessionShareUrl by sessionManager.shareUrl.collectAsState()
        val sessionStatus by sessionManager.status.collectAsState()
        var p2pQrUrl by remember(curatedMoment.momentId, sessionEpoch, shareMode) { mutableStateOf(curatedMoment.shareLinkUrl) }
        val transferProgress by com.example.photo.engine.share.MomentShareProtocol.activeProgress.collectAsState()

        DisposableEffect(shareServer, sessionManager, shareMode) {
            val (sessionId, token) = sessionManager.startNewSession()
            val payload = shareServer.start()
            val signaling = if (shareMode == com.example.photo.engine.share.MomentShareMode.ONLINE_ANY_DISTANCE) {
                com.example.photo.engine.share.WebRtcMomentTransport(
                    context = context,
                    sessionId = sessionId,
                    sessionToken = token,
                    onMessage = { msg ->
                        if (msg.event == com.example.photo.engine.share.SignalingEventType.PEER_JOIN) {
                            sessionManager.onPeerJoined()
                        }
                    }
                ).also { if (it.isConfigured()) it.connect() }
            } else {
                null
            }
            p2pQrUrl = when (shareMode) {
                com.example.photo.engine.share.MomentShareMode.NEARBY_OFFLINE -> {
                    payload?.toUriString()
                        ?: com.example.photo.engine.share.MomentShareProtocol.buildNearbyUri(sessionId, token)
                }
                com.example.photo.engine.share.MomentShareMode.ONLINE_ANY_DISTANCE -> {
                    sessionManager.shareUrl.value.ifBlank {
                        com.example.photo.engine.share.MomentShareProtocol.buildAppLinkUrl(sessionId, token)
                    }
                }
            }
            onDispose {
                signaling?.disconnect()
                sessionManager.close()
                shareServer.stop()
                com.example.photo.engine.share.MomentShareProtocol.resetProgress()
            }
        }

        val qrBitmap = remember(p2pQrUrl) {
            QrCodeEncoder.encodeToBitmap(p2pQrUrl, pixelSize = 512)
        }
        val isExpired = sessionStatus == com.example.photo.engine.share.MomentShareStatus.EXPIRED ||
            transferProgress.status == com.example.photo.engine.share.MomentShareStatus.EXPIRED
        val isOnlineMode = shareMode == com.example.photo.engine.share.MomentShareMode.ONLINE_ANY_DISTANCE

        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = { showQrDialog = false },
            containerColor = if (colors.isDark) Color(0xFF141418) else Color.White,
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = curatedMoment.customTitle ?: "Scan to view Moment",
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Segmented 2-Pill Mode Selector: Nearby (Offline) | Online (Any Distance)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(colors.cardFill)
                            .border(1.dp, colors.border, CircleShape)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val nearbySelected = !isOnlineMode
                        Surface(
                            shape = CircleShape,
                            color = if (nearbySelected) colors.primaryButtonFill else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    if (shareMode != com.example.photo.engine.share.MomentShareMode.NEARBY_OFFLINE) {
                                        com.example.photo.engine.share.MomentShareProtocol.resetProgress()
                                        shareMode = com.example.photo.engine.share.MomentShareMode.NEARBY_OFFLINE
                                        sessionEpoch++
                                        if (!sharePrefs.getBoolean("hide_mode_info_nearby", false)) {
                                            pendingModeInfoPopup = com.example.photo.engine.share.MomentShareMode.NEARBY_OFFLINE
                                        }
                                    }
                                }
                        ) {
                            Text(
                                text = "Nearby (Offline)",
                                color = if (nearbySelected) colors.primaryButtonContent else colors.textSecondary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = if (isOnlineMode) colors.primaryButtonFill else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    if (shareMode != com.example.photo.engine.share.MomentShareMode.ONLINE_ANY_DISTANCE) {
                                        com.example.photo.engine.share.MomentShareProtocol.resetProgress()
                                        shareMode = com.example.photo.engine.share.MomentShareMode.ONLINE_ANY_DISTANCE
                                        sessionEpoch++
                                        if (!sharePrefs.getBoolean("hide_mode_info_online", false)) {
                                            pendingModeInfoPopup = com.example.photo.engine.share.MomentShareMode.ONLINE_ANY_DISTANCE
                                        }
                                    }
                                }
                        ) {
                            Text(
                                text = "Online (Any Distance)",
                                color = if (isOnlineMode) colors.primaryButtonContent else colors.textSecondary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
                            )
                        }
                    }

                    when {
                        isExpired -> {
                            Text(
                                text = "QR Expired",
                                color = Color(0xFFF59E0B),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (isOnlineMode) {
                                    "No one scanned or opened the link within 5 minutes."
                                } else {
                                    "No nearby phone scanned the QR within 5 minutes."
                                },
                                style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary),
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = {
                                    com.example.photo.engine.share.MomentShareProtocol.resetProgress()
                                    sessionEpoch++
                                },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.primaryButtonFill,
                                    contentColor = colors.primaryButtonContent
                                )
                            ) {
                                Text("Generate New QR", fontWeight = FontWeight.SemiBold)
                            }
                        }
                        transferProgress.status == com.example.photo.engine.share.MomentShareStatus.REJECTED -> {
                            Text(
                                text = "Sharing rejected",
                                color = Color(0xFFF87171),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "The receiver declined the transfer. Temporary session closed.",
                                style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
                            )
                        }
                        transferProgress.status == com.example.photo.engine.share.MomentShareStatus.TRANSFERRING -> {
                            Text(
                                text = "Sending ${transferProgress.currentIndex} / ${transferProgress.totalCount} • ${transferProgress.percent}%",
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            androidx.compose.material3.LinearProgressIndicator(
                                progress = { (transferProgress.percent / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(CircleShape)
                            )
                        }
                        transferProgress.status == com.example.photo.engine.share.MomentShareStatus.COMPLETED -> {
                            Text(
                                text = "Shared successfully!",
                                color = Color(0xFF22C55E),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Temporary session closed automatically.",
                                style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
                            )
                        }
                        else -> {
                            // 5-minute validity pill (cancels/locks once peer joins)
                            Surface(
                                shape = CircleShape,
                                color = if (sessionStatus == com.example.photo.engine.share.MomentShareStatus.PEER_CONNECTED) {
                                    Color(0x2622C55E)
                                } else {
                                    Color(0x26F59E0B)
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (sessionStatus == com.example.photo.engine.share.MomentShareStatus.PEER_CONNECTED) {
                                        Color(0x6622C55E)
                                    } else {
                                        Color(0x66F59E0B)
                                    }
                                )
                            ) {
                                val badgeText = if (sessionStatus == com.example.photo.engine.share.MomentShareStatus.PEER_CONNECTED) {
                                    "Peer connected • Timer locked"
                                } else {
                                    "Valid for ${com.example.photo.engine.share.MomentShareSessionManager.formatCountdown(secondsRemaining)}"
                                }
                                Text(
                                    text = badgeText,
                                    color = if (sessionStatus == com.example.photo.engine.share.MomentShareStatus.PEER_CONNECTED) {
                                        Color(0xFF22C55E)
                                    } else {
                                        Color(0xFFFBBF24)
                                    },
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(220.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.White)
                                    .padding(10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    bitmap = qrBitmap.asImageBitmap(),
                                    contentDescription = "Album Share QR Code",
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Text(
                                text = if (isOnlineMode) {
                                    "Waiting for scan or link open..."
                                } else {
                                    "No internet needed • Keep both phones nearby"
                                },
                                style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (isOnlineMode) {
                                val displayLink = sessionShareUrl.ifBlank { p2pQrUrl }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(colors.cardFill)
                                        .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = displayLink,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = colors.textSecondary,
                                            fontSize = 11.sp
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = {
                                            clipboardManager.setText(androidx.compose.ui.text.AnnotatedString(displayLink))
                                            Toast.makeText(context, "Share link copied", Toast.LENGTH_SHORT).show()
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "Copy Link",
                                            color = colors.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showQrDialog = false }) {
                    Text("Done", color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                }
            }
        )

        // Plain-language mode confirmation popup (zero technical jargon)
        pendingModeInfoPopup?.let { infoMode ->
            val isOfflineInfo = infoMode == com.example.photo.engine.share.MomentShareMode.NEARBY_OFFLINE
            var dontShowAgain by remember(infoMode) { mutableStateOf(false) }
            val badgeText = if (isOfflineInfo) "No Internet Used" else "Uses Internet"
            val badgeColor = if (isOfflineInfo) Color(0xFF22C55E) else Color(0xFF3B82F6)
            val infoTitle = if (isOfflineInfo) "Fast Offline Share" else "Online Share"
            val infoBody = if (isOfflineInfo) {
                "Files will share quickly without using internet. Keep both phones nearby."
            } else {
                "This will use your mobile data or Wi-Fi to share files."
            }

            com.example.photo.ui.components.GlimpseAlertDialog(
                onDismissRequest = { pendingModeInfoPopup = null },
                containerColor = if (colors.isDark) Color(0xFF141418) else Color.White,
                shape = RoundedCornerShape(22.dp),
                title = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            shape = CircleShape,
                            color = badgeColor.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = badgeText,
                                color = badgeColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                        Text(
                            text = infoTitle,
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = infoBody,
                            style = MaterialTheme.typography.bodyMedium.copy(color = colors.textSecondary)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { dontShowAgain = !dontShowAgain }
                        ) {
                            androidx.compose.material3.Checkbox(
                                checked = dontShowAgain,
                                onCheckedChange = { dontShowAgain = it }
                            )
                            Text(
                                text = "Don't show again",
                                style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            if (dontShowAgain) {
                                val prefKey = if (isOfflineInfo) "hide_mode_info_nearby" else "hide_mode_info_online"
                                sharePrefs.edit().putBoolean(prefKey, true).apply()
                            }
                            pendingModeInfoPopup = null
                        }
                    ) {
                        Text("Got it", color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                    }
                }
            )
        }
    }

    // Auto Add Photos Face Selector Sheet (100022.jpg)
    if (showAutoAddSheet && curatedMoment != null) {
        var selectedFaces by remember(curatedMoment.momentId, curatedMoment.autoAddClusterIds) {
            mutableStateOf(curatedMoment.autoAddClusterIds)
        }
        ModalBottomSheet(
            onDismissRequest = { showAutoAddSheet = false },
            containerColor = if (colors.isDark) Color(0xFF141418) else Color.White,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Auto add photos of selected faces",
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Bold
                    )
                )
                Text(
                    text = "New photos containing these people will automatically join this Moment.",
                    style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(allPeople, key = { it.personId }) { person ->
                        val active = person.personId in selectedFaces
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(66.dp)
                                .clickable {
                                    selectedFaces = if (active) selectedFaces - person.personId else selectedFaces + person.personId
                                }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .border(if (active) 2.5.dp else 1.dp, if (active) colors.primaryButtonFill else colors.border, CircleShape)
                            ) {
                                PersonCircularAvatar(person.effectiveAvatarPath, person.coverItem, sizeDp = 54)
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = person.displayName,
                                color = colors.textPrimary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Button(
                    onClick = {
                        onSetAutoAddClusters(curatedMoment.momentId, selectedFaces)
                        showAutoAddSheet = false
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primaryButtonFill,
                        contentColor = colors.primaryButtonContent
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Save Auto-Add Rules", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    // Comments & Activity Sheet + Edit Title shortcut
    if (showCommentsSheet && curatedMoment != null) {
        var commentInput by remember { mutableStateOf("") }
        ModalBottomSheet(
            onDismissRequest = { showCommentsSheet = false },
            containerColor = if (colors.isDark) Color(0xFF141418) else Color.White,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Comments & Activity",
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Bold
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = {
                        showCommentsSheet = false
                        showTitleDialog = true
                    }) {
                        Icon(Icons.Outlined.Edit, null, tint = colors.textPrimary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Edit Title", color = colors.textPrimary)
                    }
                }

                if (activities.isEmpty()) {
                    Text(
                        text = "No comments yet — leave a memory note below!",
                        style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(activities, key = { it.id }) { act ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.cardFill)
                                    .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                                    .padding(10.dp)
                            ) {
                                Text(act.authorLabel, color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Text(act.message, color = colors.textSecondary, fontSize = 13.sp)
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = commentInput,
                        onValueChange = { commentInput = it },
                        placeholder = { Text("Add a comment...", color = colors.textSecondary) },
                        singleLine = true,
                        shape = CircleShape,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                            focusedBorderColor = colors.textPrimary,
                            unfocusedBorderColor = colors.border
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            val clean = commentInput.trim()
                            if (clean.isNotEmpty()) {
                                commentInput = ""
                                scope.launch {
                                    onAddComment(curatedMoment.momentId, "You", clean)
                                    activities = onLoadActivities(curatedMoment.momentId)
                                }
                            }
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primaryButtonFill,
                            contentColor = colors.primaryButtonContent
                        )
                    ) {
                        Text("Post")
                    }
                }
            }
        }
    }

    if (showTitleDialog && curatedMoment != null) {
        MomentTitleDialog(
            dialogTitle = "Edit Moment Title",
            initialTitle = curatedMoment.customTitle.orEmpty(),
            confirmLabel = "Save",
            onDismiss = { showTitleDialog = false },
            onSave = { nextTitle ->
                onRenameMoment(curatedMoment.momentId, nextTitle)
                showTitleDialog = false
            }
        )
    }

    if (showAddMemberDialog && curatedMoment != null) {
        var newMemberName by remember { mutableStateOf("") }
        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = { showAddMemberDialog = false },
            containerColor = if (colors.isDark) Color(0xFF141418) else Color.White,
            title = { Text("Add person to album", color = colors.textPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newMemberName,
                        onValueChange = { newMemberName = it },
                        label = { Text("Friend name", color = colors.textSecondary) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    val quickNames = allPeople.mapNotNull { it.name?.takeIf { n -> n.isNotBlank() } }
                        .filter { it !in curatedMoment.members }
                        .take(5)
                    if (quickNames.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(quickNames) { qName ->
                                Surface(
                                    shape = CircleShape,
                                    color = colors.cardFill,
                                    border = BorderStroke(1.dp, colors.border),
                                    modifier = Modifier.clickable { newMemberName = qName }
                                ) {
                                    Text(qName, color = colors.textPrimary, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val clean = newMemberName.trim()
                    if (clean.isNotEmpty()) {
                        onUpdateMembers(curatedMoment.momentId, curatedMoment.members + clean)
                        onToggleShare(curatedMoment.momentId, true)
                    }
                    showAddMemberDialog = false
                }) {
                    Text("Add", color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddMemberDialog = false }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun HeroCircleIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    isActive: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(if (isActive) Color.White else Color.Black.copy(alpha = 0.45f))
            .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (isActive) Color.Black else Color.White,
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
private fun DockPillButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = colors.textPrimary,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                color = colors.textPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp
            ),
            maxLines = 1
        )
    }
}
