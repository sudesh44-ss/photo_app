package com.example.photo.ui.screens.viewer

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.util.AppImageLoader
import java.io.File
import com.example.photo.model.CategoryItem
import com.example.photo.model.CollectionItem
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.components.AppTooltipIconButton
import com.example.photo.ui.components.ConfirmationDialog
import com.example.photo.ui.components.ExpandableSection
import com.example.photo.ui.components.GlassIconRing
import com.example.photo.ui.components.GlassPill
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

    val pagerItems = remember(items, item.id) {
        if (items.any { it.id == item.id }) items else listOf(item)
    }
    val resolvedInitialIndex = remember(pagerItems, item.id, initialIndex) {
        val byId = pagerItems.indexOfFirst { it.id == item.id }
        if (byId >= 0) byId else initialIndex.coerceIn(0, (pagerItems.size - 1).coerceAtLeast(0))
    }
    val pagerState = rememberPagerState(initialPage = resolvedInitialIndex) { pagerItems.size }

    LaunchedEffect(item.id) {
        val targetIdx = pagerItems.indexOfFirst { it.id == item.id }
        if (targetIdx >= 0 && pagerState.currentPage != targetIdx) {
            pagerState.scrollToPage(targetIdx)
        }
    }

    val currentImage = pagerItems.getOrElse(pagerState.currentPage) { item }

    // Zoom, Pan & Scroll state
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var isFullScreen by remember { mutableStateOf(false) }
    val scrollState = rememberScrollState()

    LaunchedEffect(currentImage.id) {
        scale = 1f
        offset = Offset.Zero
        scrollState.scrollTo(0)
    }

    // Collapsible metadata panel states: always collapsed by default and reset per image ID
    var isInsightsExpanded by remember(currentImage.id) { mutableStateOf(false) }
    var isOcrExpanded by remember(currentImage.id) { mutableStateOf(false) }
    var isFileInfoExpanded by remember(currentImage.id) { mutableStateOf(false) }
    var isAdvancedExpanded by remember(currentImage.id) { mutableStateOf(false) }

    // Dialog States
    var showMenu by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showCategoryDialog by remember { mutableStateOf(false) }
    var showCollectionDialog by remember { mutableStateOf(false) }
    var showTagsDialog by remember { mutableStateOf(false) }
    var showFeedbackDialog by remember { mutableStateOf(false) }

    val hasOpenOverlay = scale > 1.01f || isFullScreen || showMenu || showDeleteConfirm ||
        showCategoryDialog || showCollectionDialog || showTagsDialog || showFeedbackDialog

    BackHandler(enabled = hasOpenOverlay) {
        when {
            showDeleteConfirm -> showDeleteConfirm = false
            showCategoryDialog -> showCategoryDialog = false
            showCollectionDialog -> showCollectionDialog = false
            showTagsDialog -> showTagsDialog = false
            showFeedbackDialog -> showFeedbackDialog = false
            showMenu -> showMenu = false
            scale > 1.01f -> {
                scale = 1f
                offset = Offset.Zero
            }
            isFullScreen -> isFullScreen = false
        }
    }

    val formattedDate = remember(currentImage.dateAdded) {
        val sdf = SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.getDefault())
        sdf.format(Date(currentImage.dateAdded))
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top App Bar with subtle scrim gradient for crisp contrast
            if (!isFullScreen) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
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
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = formattedDate,
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                color = colors.textSecondary
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (onFindSimilar != null) {
                                AppTooltipIconButton(
                                    onClick = { onFindSimilar(currentImage.id) },
                                    tooltipText = "Find Similar Images"
                                ) {
                                    Icon(
                                        imageVector = AppIcons.IntelligenceClassification,
                                        contentDescription = "Find Similar Images",
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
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
                            AppTooltipIconButton(
                                onClick = { showCollectionDialog = true },
                                tooltipText = "Saved Items"
                            ) {
                                Icon(
                                    imageVector = AppIcons.SavedItems,
                                    contentDescription = "Saved Items",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            AppTooltipIconButton(
                                onClick = { showMenu = true },
                                tooltipText = "More Options"
                            ) {
                                Icon(
                                    imageVector = AppIcons.MoreVert,
                                    contentDescription = "More Options",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            val menuContainerColor = if (!colors.isDark) Color(0xFFFFFFFF) else if (colors.isAmoled) Color(0xFF141416) else Color(0xFF1C1F24)

                            DropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false },
                                containerColor = menuContainerColor,
                                shape = RoundedCornerShape(AppRadii.cardLarge),
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier.background(menuContainerColor, RoundedCornerShape(AppRadii.cardLarge))
                            ) {
                                if (onFindSimilar != null) {
                                    DropdownMenuItem(
                                        text = { Text("Find Similar Images", color = colors.textPrimary) },
                                        leadingIcon = {
                                            Icon(
                                                AppIcons.IntelligenceClassification,
                                                contentDescription = null,
                                                tint = colors.textPrimary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        },
                                        colors = MenuDefaults.itemColors(
                                            textColor = colors.textPrimary,
                                            leadingIconColor = colors.textPrimary
                                        ),
                                        onClick = {
                                            showMenu = false
                                            onFindSimilar(currentImage.id)
                                        }
                                    )
                                    HorizontalDivider(color = colors.borderSubtle)
                                }
                                DropdownMenuItem(
                                    text = { Text("Share", color = colors.textPrimary) },
                                    leadingIcon = { Icon(AppIcons.Share, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(20.dp)) },
                                    colors = MenuDefaults.itemColors(
                                        textColor = colors.textPrimary,
                                        leadingIconColor = colors.textPrimary
                                    ),
                                    onClick = {
                                        showMenu = false
                                        ShareHelper.shareImages(context, listOf(currentImage))
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Assign Category", color = colors.textPrimary) },
                                    leadingIcon = { Icon(AppIcons.Categories, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(20.dp)) },
                                    colors = MenuDefaults.itemColors(
                                        textColor = colors.textPrimary,
                                        leadingIconColor = colors.textPrimary
                                    ),
                                    onClick = {
                                        showMenu = false
                                        showCategoryDialog = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Add to Collection", color = colors.textPrimary) },
                                    leadingIcon = { Icon(AppIcons.Collections, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(20.dp)) },
                                    colors = MenuDefaults.itemColors(
                                        textColor = colors.textPrimary,
                                        leadingIconColor = colors.textPrimary
                                    ),
                                    onClick = {
                                        showMenu = false
                                        showCollectionDialog = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Provide Feedback", color = colors.textPrimary) },
                                    leadingIcon = { Icon(AppIcons.AboutDiagnostics, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(20.dp)) },
                                    colors = MenuDefaults.itemColors(
                                        textColor = colors.textPrimary,
                                        leadingIconColor = colors.textPrimary
                                    ),
                                    onClick = {
                                        showMenu = false
                                        showFeedbackDialog = true
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(if (currentImage.isHidden) "Unhide Photo" else "Hide Photo", color = colors.textPrimary) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (currentImage.isHidden) AppIcons.Visibility else AppIcons.VisibilityOff,
                                            contentDescription = if (currentImage.isHidden) "Unhide Photo" else "Hide Photo",
                                            tint = colors.textPrimary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    },
                                    colors = MenuDefaults.itemColors(
                                        textColor = colors.textPrimary,
                                        leadingIconColor = colors.textPrimary
                                    ),
                                    onClick = {
                                        showMenu = false
                                        if (currentImage.isHidden) {
                                            onToggleHide?.invoke(currentImage.id, false)
                                            scope.launch {
                                                val result = snackbarHostState.showSnackbar(
                                                    message = "Photo restored from Hidden Photos",
                                                    actionLabel = "Undo",
                                                    duration = SnackbarDuration.Short
                                                )
                                                if (result == SnackbarResult.ActionPerformed) {
                                                    onToggleHide?.invoke(currentImage.id, true)
                                                }
                                            }
                                        } else {
                                            val currentIndex = pagerItems.indexOfFirst { it.id == currentImage.id }
                                            val nextItem = if (currentIndex != -1 && currentIndex + 1 < pagerItems.size) {
                                                pagerItems[currentIndex + 1]
                                            } else if (currentIndex > 0) {
                                                pagerItems[currentIndex - 1]
                                            } else {
                                                null
                                            }

                                            onToggleHide?.invoke(currentImage.id, true)

                                            if (nextItem != null && onNavigateToItem != null) {
                                                onNavigateToItem(nextItem.id)
                                                scope.launch {
                                                    val result = snackbarHostState.showSnackbar(
                                                        message = "Photo moved to Hidden Photos",
                                                        actionLabel = "Undo",
                                                        duration = SnackbarDuration.Short
                                                    )
                                                    if (result == SnackbarResult.ActionPerformed) {
                                                        onToggleHide?.invoke(currentImage.id, false)
                                                        onNavigateToItem(currentImage.id)
                                                    }
                                                }
                                            } else {
                                                onBackClick()
                                            }
                                        }
                                    }
                                )
                                HorizontalDivider(color = colors.borderSubtle)
                                DropdownMenuItem(
                                    text = { Text("Move to Recycle Bin", color = Color(0xFFEF4444)) },
                                    leadingIcon = { Icon(AppIcons.Trash, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(20.dp)) },
                                    colors = MenuDefaults.itemColors(
                                        textColor = Color(0xFFEF4444),
                                        leadingIconColor = Color(0xFFEF4444)
                                    ),
                                    onClick = {
                                        showMenu = false
                                        showDeleteConfirm = true
                                    }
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
                        .verticalScroll(scrollState)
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
                                .background(Color.Black),
                            contentAlignment = Alignment.Center
                        ) {
                            HorizontalPager(
                                state = pagerState,
                                userScrollEnabled = scale <= 1.01f,
                                key = { page -> pagerItems[page].id },
                                modifier = Modifier.fillMaxSize()
                            ) { page ->
                                val pageItem = pagerItems[page]
                                val pageModel = remember(pageItem.id, pageItem.vaultFilePath, pageItem.uri) {
                                    pageItem.vaultFilePath?.let { File(it) } ?: pageItem.uri
                                }
                                val pageRequest = remember(pageModel) {
                                    ImageRequest.Builder(context)
                                        .data(pageModel)
                                        .crossfade(150)
                                        .build()
                                }
                                val isCurrentPage = page == pagerState.currentPage
                                val pageScale = if (isCurrentPage) scale else 1f
                                val pageOffset = if (isCurrentPage) offset else Offset.Zero

                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .pointerInput(pageItem.id) {
                                            detectTapGestures(
                                                onDoubleTap = {
                                                    if (scale > 1.01f) {
                                                        scale = 1f
                                                        offset = Offset.Zero
                                                    } else {
                                                        scale = 2.5f
                                                    }
                                                }
                                            )
                                        }
                                        .pointerInput(pageItem.id) {
                                            awaitEachGesture {
                                                awaitFirstDown(requireUnconsumed = false)
                                                do {
                                                    val event = awaitPointerEvent()
                                                    val pointerCount = event.changes.count { it.pressed }
                                                    if (pointerCount >= 2 || scale > 1.01f) {
                                                        val zoomChange = event.calculateZoom()
                                                        val panChange = event.calculatePan()
                                                        if (zoomChange != 1f || panChange != Offset.Zero) {
                                                            val newScale = (scale * zoomChange).coerceIn(1f, 5f)
                                                            scale = newScale
                                                            offset = if (newScale > 1.01f) {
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
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    AsyncImage(
                                        model = pageRequest,
                                        imageLoader = AppImageLoader.get(context),
                                        contentDescription = pageItem.filename,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer(
                                                scaleX = pageScale,
                                                scaleY = pageScale,
                                                translationX = pageOffset.x,
                                                translationY = pageOffset.y
                                            )
                                    )
                                }
                            }

                            if (scale > 1.01f) {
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
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Check,
                                        contentDescription = "Reset Zoom",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else if (!isFullScreen) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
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

                            if (isFullScreen) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .statusBarsPadding()
                                        .padding(AppSpacing.md)
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xD90A0A0A))
                                        .border(1.dp, colors.border, CircleShape)
                                        .clickable { isFullScreen = false },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = AppIcons.ArrowBack,
                                        contentDescription = "Exit Full Screen",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        if (!isFullScreen) {
                            // Bottom 5 Circular Quick Action Icons Docked to Initial Viewport Bottom
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(colors.background)
                                    .navigationBarsPadding()
                                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp),
                                horizontalArrangement = Arrangement.SpaceAround,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Favorite
                                AppTooltipIconButton(
                                    onClick = { onToggleFavorite(currentImage.id) },
                                    tooltipText = if (currentImage.isFavorite) "Remove from Favorites" else "Add to Favorites"
                                ) {
                                    GlassIconRing(
                                        icon = AppIcons.Star,
                                        iconSize = 20.dp,
                                        tint = if (currentImage.isFavorite) Color(0xFFEF4444) else colors.textPrimary
                                    )
                                }

                                // Collection
                                AppTooltipIconButton(
                                    onClick = { showCollectionDialog = true },
                                    tooltipText = "Collections (Add or Move)"
                                ) {
                                    GlassIconRing(
                                        icon = AppIcons.Collections,
                                        iconSize = 20.dp,
                                        tint = colors.textPrimary
                                    )
                                }

                                // Tags
                                AppTooltipIconButton(
                                    onClick = { showTagsDialog = true },
                                    tooltipText = "Manage Tags"
                                ) {
                                    GlassIconRing(
                                        icon = AppIcons.Tag,
                                        iconSize = 20.dp,
                                        tint = colors.textPrimary
                                    )
                                }

                                // Share
                                AppTooltipIconButton(
                                    onClick = { ShareHelper.shareImages(context, listOf(currentImage)) },
                                    tooltipText = "Share Screenshot"
                                ) {
                                    GlassIconRing(
                                        icon = AppIcons.Share,
                                        iconSize = 20.dp,
                                        tint = colors.textPrimary
                                    )
                                }

                                // Feedback / Improve Analysis
                                AppTooltipIconButton(
                                    onClick = { showFeedbackDialog = true },
                                    tooltipText = "Improve Analysis"
                                ) {
                                    GlassIconRing(
                                        icon = AppIcons.ImproveAnalysis,
                                        iconSize = 20.dp,
                                        tint = colors.textPrimary
                                    )
                                }
                            }
                        }
                    }

                    // Below-the-Fold Collapsible Information Panels (Scroll/Slide Down to Reveal)
                    if (!isFullScreen) {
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
                            // Intelligence Section
                            if (currentImage.aiTitle != null || currentImage.aiDescription != null || currentImage.topic != null) {
                                ExpandableSection(
                                    title = "Intelligence & Insights",
                                    icon = AppIcons.IntelligenceClassification,
                                    expanded = isInsightsExpanded,
                                    onExpandedChange = { isInsightsExpanded = it }
                                ) {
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
                                MetaRow(label = "Filename", value = currentImage.filename)
                                MetaRow(label = "Resolution", value = currentImage.resolutionString)
                                MetaRow(label = "File Size", value = currentImage.formattedSize)
                                MetaRow(label = "Date Added", value = formattedDate)
                                MetaRow(label = "File Path", value = currentImage.filePath)
                                MetaRow(label = "Type", value = if (currentImage.isScreenshot) "Screenshot" else "Standard Image")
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
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        )
    }

    // Assign Category Dialog
    if (showCategoryDialog) {
        var selectedCategoryId by remember(currentImage.id, currentImage.categoryId) { mutableStateOf(currentImage.categoryId) }
        var newCategoryName by remember { mutableStateOf("") }
        var isCreatingNew by remember { mutableStateOf(false) }
        var categorySearchQuery by remember { mutableStateOf("") }

        AlertDialog(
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

        AlertDialog(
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

    // Collection Dialog (Add / Copy and Move)
    if (showCollectionDialog) {
        var isMoveMode by remember { mutableStateOf(false) }
        var isCreatingCol by remember { mutableStateOf(false) }
        var newColName by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showCollectionDialog = false },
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
                            imageVector = AppIcons.Collections,
                            contentDescription = null,
                            tint = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (isMoveMode) "Move to Collection" else "Add to Collection",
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
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    // Segmented Mode Selector: Add vs Move
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(if (!colors.isDark) Color(0x0F000000) else colors.cardFill)
                            .border(1.dp, if (!colors.isDark) Color(0x1F000000) else colors.border, CircleShape)
                            .padding(2.dp)
                    ) {
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { isMoveMode = false },
                            shape = CircleShape,
                            color = if (!isMoveMode) colors.primaryButtonFill else Color.Transparent
                        ) {
                            Text(
                                text = "Add / Copy",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (!isMoveMode) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (!isMoveMode) colors.primaryButtonContent else (if (!colors.isDark) Color(0xFF374151) else colors.textSecondary),
                                modifier = Modifier.padding(vertical = 8.dp),
                                textAlign = TextAlign.Center
                            )
                        }

                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { isMoveMode = true },
                            shape = CircleShape,
                            color = if (isMoveMode) colors.primaryButtonFill else Color.Transparent
                        ) {
                            Text(
                                text = "Move",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isMoveMode) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isMoveMode) colors.primaryButtonContent else (if (!colors.isDark) Color(0xFF374151) else colors.textSecondary),
                                modifier = Modifier.padding(vertical = 8.dp),
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (isMoveMode) "Transfers this image into the chosen collection." else "Keeps existing collections and adds to the chosen collection.",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(AppSpacing.md))

                    if (isCreatingCol) {
                        OutlinedTextField(
                            value = newColName,
                            onValueChange = { newColName = it },
                            label = { Text("Collection Name") },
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
                            TextButton(onClick = { isCreatingCol = false }) {
                                Text("Back to list", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textSecondary)
                            }
                            Button(
                                onClick = {
                                    val trimmed = newColName.trim()
                                    if (trimmed.isNotBlank()) {
                                        val created = onCreateCollection(trimmed)
                                        if (isMoveMode) {
                                            onMoveToCollection(currentImage.id, created.id)
                                        } else {
                                            onAddToCollection(currentImage.id, created.id)
                                        }
                                        showCollectionDialog = false
                                        Toast.makeText(context, "Saved to collection '$trimmed'", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                enabled = newColName.isNotBlank(),
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.primaryButtonFill,
                                    contentColor = colors.primaryButtonContent
                                )
                            ) {
                                Text("Create & Add")
                            }
                        }
                    } else {
                        val availableCollections = collections.filterNot { it.isFavoriteCollection || it.isTaggedCollection }
                        if (availableCollections.isNotEmpty()) {
                            availableCollections.forEach { col ->
                                val isAlreadyIn = col.id in currentImage.collectionIds
                                val rowCardBg = if (isAlreadyIn) {
                                    if (!colors.isDark) Color(0x12000000) else colors.surfaceElevated
                                } else {
                                    if (!colors.isDark) Color(0x08000000) else colors.cardFill
                                }
                                val rowBorder = if (isAlreadyIn) {
                                    if (!colors.isDark) Color(0x33000000) else colors.textPrimary.copy(alpha = 0.3f)
                                } else {
                                    if (!colors.isDark) Color(0x1A000000) else colors.border
                                }

                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (isMoveMode) {
                                                onMoveToCollection(currentImage.id, col.id)
                                                Toast.makeText(context, "Moved to ${col.name}", Toast.LENGTH_SHORT).show()
                                            } else {
                                                onAddToCollection(currentImage.id, col.id)
                                                Toast.makeText(context, "Added to ${col.name}", Toast.LENGTH_SHORT).show()
                                            }
                                            showCollectionDialog = false
                                        }
                                        .padding(vertical = 4.dp),
                                    shape = RoundedCornerShape(AppRadii.card),
                                    color = rowCardBg,
                                    border = BorderStroke(1.dp, rowBorder)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = AppIcons.Collections,
                                                contentDescription = null,
                                                tint = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(AppSpacing.sm))
                                            Column {
                                                Text(
                                                    text = col.name,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = if (isAlreadyIn) FontWeight.SemiBold else FontWeight.Normal,
                                                    color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary
                                                )
                                                if (col.description.isNotBlank()) {
                                                    Text(
                                                        text = col.description,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary
                                                    )
                                                }
                                            }
                                        }
                                        Text(
                                            text = "${col.imageCount} items",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary
                                        )
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = "No collections created yet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (!colors.isDark) Color(0xFF4B5563) else colors.textSecondary
                            )
                        }

                        Spacer(modifier = Modifier.height(AppSpacing.sm))
                        TextButton(
                            onClick = { isCreatingCol = true },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text("+ Create New Collection", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showCollectionDialog = false }) {
                    Text("Close", color = if (!colors.isDark) Color(0xFF0A0A0A) else colors.textSecondary)
                }
            }
        )
    }

    // Improve Analysis Dialog
    if (showFeedbackDialog) {
        var selectedCategoryId by remember(currentImage.id, currentImage.categoryId) { mutableStateOf(currentImage.categoryId) }
        var newCategoryName by remember { mutableStateOf("") }
        var isCreatingNew by remember { mutableStateOf(false) }
        var categorySearchQuery by remember { mutableStateOf("") }
        var notes by remember { mutableStateOf("") }

        AlertDialog(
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
}

@Composable
private fun MetaRow(label: String, value: String) {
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
            color = colors.textSecondary,
            modifier = Modifier.width(130.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
            fontWeight = FontWeight.Medium,
            color = colors.textPrimary,
            modifier = Modifier.weight(1f)
        )
    }
}
