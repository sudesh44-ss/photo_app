package com.example.photo.ui.screens.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.data.VideoMediaItem
import com.example.photo.util.AppImageLoader
import com.example.photo.util.MediaVideoThumbModel
import com.example.photo.util.PersistentThumbModel
import java.text.NumberFormat
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.data.BadgeMode
import com.example.photo.data.ExternalBackupSummary
import com.example.photo.data.GlimpseBackupManager
import com.example.photo.data.PersonCluster
import com.example.photo.data.SmartActivityBanner
import com.example.photo.engine.db.dao.NotificationEntity
import kotlinx.coroutines.delay
import com.example.photo.model.CategoryItem
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.components.AdaptiveWindowMetrics
import com.example.photo.ui.components.EmptyState
import com.example.photo.ui.components.GlassIconButton
import com.example.photo.ui.components.GlassIconRing
import com.example.photo.ui.components.GlassPrimaryButton
import com.example.photo.ui.components.GlassSecondaryButton
import com.example.photo.ui.components.GlimpseMultiSelectDock
import com.example.photo.ui.components.GridMultiSelectActions
import com.example.photo.ui.components.PastelIconRing
import com.example.photo.ui.components.ScreenshotGridItem
import com.example.photo.ui.components.SelectionTopBar
import com.example.photo.ui.components.rememberIsCompactFreeform
import com.example.photo.ui.components.toWholeDpInt
import com.example.photo.ui.theme.AmoledBackground
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.ui.theme.PastelCoralRose
import com.example.photo.ui.theme.PastelPeriwinkle
import com.example.photo.ui.theme.PastelSkyCyan
import com.example.photo.ui.theme.TextMuted
import com.example.photo.ui.theme.TextPrimary
import com.example.photo.ui.theme.TextSecondary
import com.example.photo.ui.theme.getCategoryPastelColor

/**
 * AMOLED Liquid Glass Home Screen (Intelligence).
 *
 * Implements:
 * - Top Header: #000000 background, left "Intelligence" (22.sp SemiBold #FFFFFF) + "Smart Screenshot Assistant" (12.sp #8CFFFFFF),
 *   right 22.dp thin white line icons for Search and Settings gear.
 * - Quick Access: Action cards (20.dp radius, 1.dp border) with centered 22.dp thin white line icons
 *   above 12.sp white labels.
 * - Recently Added: Section title #FFFFFF, "View all" in #FFFFFF (12.sp), horizontal row of 18.dp rounded thumbnails
 *   with 1.dp Color(0x1FFFFFFF) border.
 * - Discovered Categories: Full-width glass capsule cards (22.dp radius, 1.dp border, ~68.dp height).
 *   Left 42.dp circular outline ring (1.dp border) with 20.dp thin folder line icon;
 *   center bold title + gray item count cleanly filling width with balanced padding.
 * - Anti-overlap contentPadding: bottom = 96.dp.
 */
/**
 * Onboarding screen routing rule:
 * Render "Start Device Scan" strictly for true first-time installs before any initial scan completes.
 */
internal fun shouldShowOnboardingEmptyState(
    isInitialLoadComplete: Boolean,
    hasCompletedInitialScan: Boolean,
    totalIndexedCount: Int
): Boolean = isInitialLoadComplete && !hasCompletedInitialScan && totalIndexedCount == 0

@Composable
fun HomeScreen(
    items: List<ScreenshotItem>,
    categories: List<CategoryItem>,
    isInitialLoadComplete: Boolean = true,
    hasCompletedInitialScan: Boolean = items.isNotEmpty(),
    totalIndexedCount: Int = items.size,
    onNavigateToSearch: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToLibrary: () -> Unit,
    onNavigateToPromptStudio: () -> Unit = {},
    onNavigateToSwipeOrganizer: () -> Unit = {},
    recentAllImages: List<ScreenshotItem> = items,
    recentAllVideos: List<VideoMediaItem> = emptyList(),
    hasUnseenRecentImages: Boolean = false,
    onNavigateToRecentImages: () -> Unit = {},
    onNavigateToRecentVideos: () -> Unit = {},
    onNavigateToScan: () -> Unit,
    onStartDeviceScan: () -> Unit = onNavigateToScan,
    onNavigateToRecycleBin: () -> Unit = {},
    onScreenshotClick: (ScreenshotItem) -> Unit,
    onScreenshotWithContextClick: ((ScreenshotItem, List<ScreenshotItem>) -> Unit)? = null,
    onCategoryClick: (CategoryItem) -> Unit,
    onNavigateToCategories: () -> Unit = {},
    isScanning: Boolean = false,
    isUpdateAvailable: Boolean = false,
    onNavigateToNotifications: () -> Unit = {},
    unreadNotificationCount: Int = 0,
    showBellBadgeDot: Boolean = true,
    notificationBadgeMode: BadgeMode = if (showBellBadgeDot) BadgeMode.DOT else BadgeMode.OFF,
    bellPulseTrigger: Int = 0,
    onBellPositioned: (Offset) -> Unit = {},
    latestPopupNotification: NotificationEntity? = null,
    onPopupNotificationClick: (NotificationEntity) -> Unit = {},
    onDismissPopupNotification: () -> Unit = {},
    latestActivityBanner: SmartActivityBanner? = null,
    onActivityBannerClick: (SmartActivityBanner) -> Unit = {},
    onDismissActivityBanner: () -> Unit = {},
    multiSelectActions: GridMultiSelectActions = GridMultiSelectActions(),
    onSelectionModeChange: (Boolean) -> Unit = {},
    reinstallBackupBanner: ExternalBackupSummary? = null,
    isRestoringExternalBackup: Boolean = false,
    onRestoreExternalBackup: () -> Unit = {},
    onDismissExternalBackupBanner: () -> Unit = {},
    storySourceItems: List<ScreenshotItem> = items,
    personClusters: List<PersonCluster> = emptyList(),
    storyVideos: List<com.example.photo.data.VideoMediaItem> = emptyList(),
    watchedMemoryStoryIds: Set<String> = emptySet(),
    onMarkMemoryStoryWatched: (String) -> Unit = {},
    onToggleFavoriteItem: (Long) -> Unit = {},
    onOpenVideoStoryItem: ((ScreenshotItem) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val visibleCategories = remember(categories) {
        val nonHidden = categories.filter { !it.isHidden }
        val (newFolders, otherFolders) = nonHidden.partition { it.isNew }
        val sortedNew = newFolders.sortedByDescending { it.createdAt }
        val sortedOthers = otherFolders.sortedWith(
            compareByDescending<CategoryItem> { it.imageCount }.thenBy { it.name.lowercase() }
        )
        sortedNew + sortedOthers
    }

    val colors = LocalAppColors.current
    val recentItems = remember(items) {
        items.filter { it.isScreenshot && !it.isVideo }.take(10)
    }
    var selectedIds by remember { mutableStateOf(emptySet<Long>()) }
    val isSelectionMode = selectedIds.isNotEmpty()

    LaunchedEffect(items) {
        if (selectedIds.isNotEmpty()) {
            val valid = items.map { it.id }.toSet()
            selectedIds = selectedIds.intersect(valid)
        }
    }

    LaunchedEffect(isSelectionMode) {
        onSelectionModeChange(isSelectionMode)
    }

    BackHandler(enabled = isSelectionMode) {
        selectedIds = emptySet()
    }

    Box(modifier = modifier.fillMaxSize().background(colors.background)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
        ) {
            if (isSelectionMode) {
                SelectionTopBar(
                    selectedCount = selectedIds.size,
                    totalCount = recentItems.size,
                    onCloseSelection = { selectedIds = emptySet() },
                    onSelectAllToggle = {
                        selectedIds = if (selectedIds.size >= recentItems.size) {
                            emptySet()
                        } else {
                            recentItems.map { it.id }.toSet()
                        }
                    }
                )
            } else {
                // Top Header (floating notifications are hosted globally at the app root overlay)
                Box(modifier = Modifier.statusBarsPadding()) {
                    HomeTopBar(
                        onCleanClick = onNavigateToSwipeOrganizer,
                        onNotificationsClick = onNavigateToNotifications,
                        unreadNotificationCount = unreadNotificationCount,
                        showBellBadgeDot = showBellBadgeDot,
                        notificationBadgeMode = notificationBadgeMode,
                        bellPulseTrigger = bellPulseTrigger,
                        onBellPositioned = onBellPositioned,
                        onScanClick = onNavigateToScan,
                        onSearchClick = onNavigateToSearch,
                        onSettingsClick = onNavigateToSettings,
                        isScanning = isScanning,
                        isUpdateAvailable = isUpdateAvailable
                    )
                }
            }

        if (!isInitialLoadComplete) {
            // While initial DB snapshot resolves under SplashScreen, never compose or flash empty onboarding
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.background)
            )
        } else if (shouldShowOnboardingEmptyState(isInitialLoadComplete, hasCompletedInitialScan, totalIndexedCount)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = AppSpacing.lg),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (reinstallBackupBanner != null) {
                    PreviousBackupFoundBannerCard(
                        summary = reinstallBackupBanner,
                        isRestoring = isRestoringExternalBackup,
                        onRestoreNow = onRestoreExternalBackup,
                        onDismiss = onDismissExternalBackupBanner,
                        modifier = Modifier.padding(bottom = 18.dp)
                    )
                }
                EmptyState(
                    icon = AppIcons.ScanningLibrary,
                    title = "Glimpse",
                    description = "Scan your device screenshots to organize them automatically, search extracted text, and discover topics locally.",
                    actionLabel = "Start Device Scan",
                    onActionClick = onStartDeviceScan
                )
            }
        } else {
            val homeContext = androidx.compose.ui.platform.LocalContext.current
            val homeLifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
            var hasCompletedGreetingOnboarding by remember {
                mutableStateOf(GreetingProvider.hasCompletedOnboarding(homeContext))
            }
            var greetingUserName by remember {
                mutableStateOf(GreetingProvider.getUserName(homeContext))
            }
            var greetingEmojiMode by remember {
                mutableStateOf(GreetingProvider.getGreetingEmojiMode(homeContext))
            }
            var greetingCustomEmoji by remember {
                mutableStateOf(GreetingProvider.getCustomGreetingEmoji(homeContext))
            }
            androidx.compose.runtime.DisposableEffect(homeLifecycleOwner, homeContext) {
                val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                    if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                        hasCompletedGreetingOnboarding = GreetingProvider.hasCompletedOnboarding(homeContext)
                        greetingUserName = GreetingProvider.getUserName(homeContext)
                        greetingEmojiMode = GreetingProvider.getGreetingEmojiMode(homeContext)
                        greetingCustomEmoji = GreetingProvider.getCustomGreetingEmoji(homeContext)
                    }
                }
                homeLifecycleOwner.lifecycle.addObserver(observer)
                onDispose { homeLifecycleOwner.lifecycle.removeObserver(observer) }
            }

            val homeListState = androidx.compose.foundation.lazy.rememberLazyListState()
            val sessionGreeting = remember(greetingUserName) {
                GreetingProvider.nextGreetingForSession(
                    context = homeContext,
                    state = GreetingContextState(
                        userName = greetingUserName.ifBlank { "Friend" },
                        newScreenshotsCount = 0,
                        uncertainItemsCount = 0,
                        freeableMb = 0L,
                        isGalleryClean = false,
                        hasNewStoryReady = storySourceItems.isNotEmpty()
                    )
                )
            }
            LazyColumn(
                state = homeListState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = 4.dp,
                    bottom = AppSpacing.bottomScrollPadding
                )
            ) {
                item(key = "home_smart_greeting") {
                    HomeGreetingHeader(
                        greeting = sessionGreeting,
                        listState = homeListState,
                        userName = greetingUserName,
                        emojiMode = greetingEmojiMode,
                        customEmoji = greetingCustomEmoji
                    )
                }
                if (reinstallBackupBanner != null) {
                    item {
                        PreviousBackupFoundBannerCard(
                            summary = reinstallBackupBanner,
                            isRestoring = isRestoringExternalBackup,
                            onRestoreNow = onRestoreExternalBackup,
                            onDismiss = onDismissExternalBackupBanner,
                            modifier = Modifier.padding(horizontal = AppSpacing.lg, vertical = 4.dp)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                    }
                }
                // Smart Memory Stories ("On This Day", Festivals, People, Days, Favorites, Videos, Monthly Mix)
                item {
                    MemoryStoriesCarousel(
                        items = storySourceItems,
                        people = personClusters,
                        videos = storyVideos,
                        watchedStoryIds = watchedMemoryStoryIds,
                        onMarkStoryWatched = onMarkMemoryStoryWatched,
                        onToggleFavorite = onToggleFavoriteItem,
                        onOpenVideo = onOpenVideoStoryItem,
                        onOpenInViewer = { photo, storyList ->
                            if (onScreenshotWithContextClick != null) {
                                onScreenshotWithContextClick(photo, storyList)
                            } else {
                                onScreenshotClick(photo)
                            }
                        }
                    )
                }

                // Quick Access — 2x2 Grid (Browse Library, Prompt Studio, Recent Images, Recent Videos)
                item(key = "section_quick_access") {
                    Text(
                        text = "Quick Access",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        ),
                        modifier = Modifier.padding(horizontal = AppSpacing.lg)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.lg),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QuickActionCard(
                            icon = AppIcons.Gallery,
                            title = "Browse Library",
                            accentColor = PastelSkyCyan,
                            onClick = onNavigateToLibrary,
                            modifier = Modifier.weight(1f)
                        )
                        QuickActionCard(
                            icon = Icons.Outlined.AutoAwesome,
                            title = "Prompt Studio",
                            accentColor = Color(0xFF38BDF8),
                            onClick = onNavigateToPromptStudio,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.lg),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val latestImage = recentAllImages.firstOrNull()
                        val latestImageThumb: Any? = remember(latestImage?.id) {
                            latestImage?.let {
                                PersistentThumbModel(
                                    id = it.id,
                                    uri = it.uri,
                                    filePath = it.filePath,
                                    isHidden = it.isHidden,
                                    vaultFilePath = it.vaultFilePath,
                                    thumbnailPath = it.thumbnailPath
                                )
                            }
                        }
                        RecentMediaBentoCard(
                            title = "Recent Images",
                            subtitle = "From all folders",
                            itemCount = recentAllImages.size,
                            icon = AppIcons.Gallery,
                            accentColor = if (colors.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7),
                            previewModel = latestImageThumb,
                            showNewDot = hasUnseenRecentImages,
                            onClick = onNavigateToRecentImages,
                            modifier = Modifier.weight(1f)
                        )

                        val latestVideo = recentAllVideos.firstOrNull()
                        val latestVideoThumb: Any? = remember(latestVideo?.id) {
                            latestVideo?.let {
                                MediaVideoThumbModel(
                                    id = it.id,
                                    uri = it.uri,
                                    filePath = it.filePath
                                )
                            }
                        }
                        RecentMediaBentoCard(
                            title = "Recent Videos",
                            subtitle = "From all folders",
                            itemCount = recentAllVideos.size,
                            icon = Icons.Outlined.PlayCircleOutline,
                            accentColor = if (colors.isDark) Color(0xFFA855F7) else Color(0xFF7C3AED),
                            previewModel = latestVideoThumb,
                            showNewDot = false,
                            onClick = onNavigateToRecentVideos,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(AppSpacing.xl))
                }

                // Recently Added Screenshots
                if (recentItems.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = AppSpacing.lg),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Recently Added Screenshot",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                )
                            )
                            Text(
                                text = "View all",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.textPrimary
                                ),
                                modifier = Modifier.clickable(onClick = onNavigateToLibrary)
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        androidx.compose.foundation.layout.BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val horizontalPad = AppSpacing.lg
                            val gap = 8.dp
                            val cardWidth = ((maxWidth - horizontalPad - gap * 3) / 3.5f).coerceAtLeast(88.dp)
                            val cardHeight = (110.dp * 1.3f) // +30% height
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = horizontalPad),
                                horizontalArrangement = Arrangement.spacedBy(gap)
                            ) {
                                items(recentItems, key = { it.id }) { item ->
                                    Box(
                                        modifier = Modifier
                                            .width(cardWidth)
                                            .height(cardHeight)
                                            .clip(RoundedCornerShape(18.dp))
                                            .border(1.dp, colors.border, RoundedCornerShape(18.dp))
                                    ) {
                                        ScreenshotGridItem(
                                            item = item,
                                            isSelected = item.id in selectedIds,
                                            isSelectionMode = isSelectionMode,
                                            onClick = {
                                                if (isSelectionMode) {
                                                    selectedIds = if (item.id in selectedIds) {
                                                        selectedIds - item.id
                                                    } else {
                                                        selectedIds + item.id
                                                    }
                                                } else if (onScreenshotWithContextClick != null) {
                                                    onScreenshotWithContextClick(item, recentItems)
                                                } else {
                                                    onScreenshotClick(item)
                                                }
                                            },
                                            onLongClick = {
                                                selectedIds = if (item.id in selectedIds) {
                                                    selectedIds - item.id
                                                } else {
                                                    selectedIds + item.id
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(AppSpacing.xl))
                    }
                }

                // Discovered Categories (Side-by-side Wardrobe & Objects card style)
                if (visibleCategories.isNotEmpty()) {
                    item(key = "section_discovered_categories") {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = AppSpacing.lg, vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Discovered Categories",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary
                                    )
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(colors.cardFill)
                                        .border(1.dp, colors.border, CircleShape)
                                        .clickable(onClick = onNavigateToCategories)
                                        .padding(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "View all",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.textSecondary
                                        )
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = AppSpacing.lg),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                items(visibleCategories, key = { it.id }) { category ->
                                    DiscoveredCategoryCard(
                                        category = category,
                                        onClick = { onCategoryClick(category) }
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(20.dp))
                        }
                    }
                }
            }

            if (!hasCompletedGreetingOnboarding) {
                OnboardingGreetingDialog(
                    initialName = greetingUserName,
                    initialEmojiMode = greetingEmojiMode,
                    initialCustomEmoji = greetingCustomEmoji,
                    onComplete = { chosenName, chosenMode, chosenEmoji ->
                        GreetingProvider.setUserName(homeContext, chosenName)
                        GreetingProvider.setGreetingEmojiMode(homeContext, chosenMode)
                        GreetingProvider.setCustomGreetingEmoji(homeContext, chosenEmoji)
                        GreetingProvider.setHasCompletedOnboarding(homeContext, true)
                        greetingUserName = chosenName
                        greetingEmojiMode = chosenMode
                        greetingCustomEmoji = chosenEmoji
                        hasCompletedGreetingOnboarding = true
                    }
                )
            }
        }
    }

        GlimpseMultiSelectDock(
            isVisible = isSelectionMode,
            selectedItems = remember(recentItems, selectedIds) { recentItems.filter { it.id in selectedIds } },
            selectedIds = selectedIds,
            actions = multiSelectActions,
            onClearSelection = { selectedIds = emptySet() },
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

@Composable
private fun SmartActivityBannerCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    badgeText: String? = null,
    onClick: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(AppRadii.card)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.lg)
            .clip(shape)
            .background(colors.cardFillBrush)
            .border(1.dp, colors.cardBorderBrush, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PastelIconRing(
            icon = icon,
            accentColor = accentColor,
            size = 36.dp,
            iconSize = 18.dp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (!badgeText.isNullOrBlank()) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(accentColor.copy(alpha = 0.18f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = accentColor
                            )
                        )
                    }
                }
            }
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        color = colors.textSecondary
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        IconButton(
            onClick = onDismiss,
            modifier = Modifier.size(32.dp)
        ) {
            Icon(
                imageVector = AppIcons.Close,
                contentDescription = "Dismiss notification banner",
                tint = colors.textSecondary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

/**
 * Top App Header for Home Screen:
 * Left: "Glimpse" (22.sp, SemiBold, #FFFFFF) + "Smart Screenshot Assistant" (12.sp, 55% White)
 * Right: 22.dp thin white line icons for Search and Settings gear.
 */
@Composable
private fun PulsingIndicatorDot(
    color: Color,
    label: String,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = label)
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "${label}Alpha"
    )
    Box(
        modifier = modifier
            .padding(top = 2.dp, end = 2.dp)
            .size(8.dp)
            .clip(CircleShape)
            .background(color.copy(alpha = alpha))
    )
}

internal fun formatBellBadgeCount(count: Int): String =
    if (count > 99) "99+" else count.toString()

@Composable
private fun HomeTopBar(
    onCleanClick: () -> Unit = {},
    onNotificationsClick: () -> Unit = {},
    unreadNotificationCount: Int = 0,
    showBellBadgeDot: Boolean = true,
    notificationBadgeMode: BadgeMode = if (showBellBadgeDot) BadgeMode.DOT else BadgeMode.OFF,
    bellPulseTrigger: Int = 0,
    onBellPositioned: (Offset) -> Unit = {},
    onScanClick: () -> Unit,
    onSearchClick: () -> Unit,
    onSettingsClick: () -> Unit,
    isScanning: Boolean = false,
    isUpdateAvailable: Boolean = false
) {
    val colors = LocalAppColors.current
    val bellPulseScale = remember { Animatable(1f) }
    LaunchedEffect(bellPulseTrigger) {
        if (bellPulseTrigger > 0) {
            bellPulseScale.snapTo(1f)
            bellPulseScale.animateTo(
                targetValue = com.example.photo.ui.components.NotificationBannerAnimationSpec.BELL_PULSE_PEAK_SCALE,
                animationSpec = tween(durationMillis = 110)
            )
            bellPulseScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.55f,
                    stiffness = Spring.StiffnessMedium
                )
            )
        }
    }
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val widthDp = maxWidth.toWholeDpInt()
        val isCompact = AdaptiveWindowMetrics.isCompactFloatingWindow(widthDp)
        val horizontalPad = AdaptiveWindowMetrics.topBarHorizontalPaddingDp(widthDp).dp
        val buttonSize = AdaptiveWindowMetrics.topBarActionButtonSizeDp(widthDp).dp
        val iconSize = AdaptiveWindowMetrics.topBarActionIconSizeDp(widthDp).dp
        val buttonSpacing = AdaptiveWindowMetrics.topBarActionSpacingDp(widthDp).dp

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPad, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = "Glimpse",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontSize = if (isCompact) 20.sp else 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Smart Screenshot Assistant",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = if (isCompact) 11.sp else 12.sp,
                        fontWeight = FontWeight.Normal,
                        color = colors.textSecondary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(buttonSpacing),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val quickSortBg = if (colors.isDark) Color(0xFFDB2777).copy(alpha = 0.20f) else Color(0xFFFCE7F3)
                val quickSortBorder = if (colors.isDark) Color(0xFFF472B6).copy(alpha = 0.45f) else Color(0xFFF9A8D4)
                val quickSortTint = if (colors.isDark) Color(0xFFF472B6) else Color(0xFFDB2777)
                Row(
                    modifier = Modifier
                        .height(buttonSize)
                        .clip(CircleShape)
                        .background(quickSortBg)
                        .border(1.dp, quickSortBorder, CircleShape)
                        .clickable { onCleanClick() }
                        .padding(horizontal = if (isCompact) 8.dp else 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Layers,
                        contentDescription = "Quick Sort",
                        tint = quickSortTint,
                        modifier = Modifier.size(16.dp)
                    )
                    if (!isCompact) {
                        Text(
                            text = "Quick Sort",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = quickSortTint,
                                fontWeight = FontWeight.Medium,
                                fontSize = 12.sp
                            )
                        )
                    }
                }
                Box(
                    contentAlignment = Alignment.TopEnd,
                    modifier = Modifier
                        .onGloballyPositioned { coords ->
                            if (coords.isAttached) {
                                onBellPositioned(coords.boundsInRoot().center)
                            }
                        }
                        .graphicsLayer {
                            scaleX = bellPulseScale.value
                            scaleY = bellPulseScale.value
                        }
                ) {
                    GlassIconButton(
                        icon = AppIcons.Bell,
                        onClick = onNotificationsClick,
                        size = buttonSize,
                        iconSize = iconSize,
                        contentDescription = "Notifications"
                    )
                    if (unreadNotificationCount > 0 && showBellBadgeDot) {
                        val badgeColor = if (!colors.isDark) Color(0xFF0284C7) else Color(0xFF38BDF8)
                        when (notificationBadgeMode) {
                            BadgeMode.DOT -> PulsingIndicatorDot(color = badgeColor, label = "unreadBell")
                            BadgeMode.COUNT -> {
                                Box(
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 16.dp)
                                        .height(16.dp)
                                        .clip(CircleShape)
                                        .background(badgeColor)
                                        .border(1.dp, Color.White, CircleShape)
                                        .padding(horizontal = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = formatBellBadgeCount(unreadNotificationCount),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = Color.White,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        maxLines = 1
                                    )
                                }
                            }
                            BadgeMode.OFF -> Unit
                        }
                    }
                }
                Box(contentAlignment = Alignment.TopEnd) {
                    GlassIconButton(
                        icon = AppIcons.ScanningLibrary,
                        onClick = onScanClick,
                        size = buttonSize,
                        iconSize = iconSize,
                        contentDescription = "Scan Device"
                    )
                    if (isScanning) {
                        val indicatorColor = if (!colors.isDark) Color(0xFF059669) else Color(0xFF34D399)
                        PulsingIndicatorDot(color = indicatorColor, label = "scanPulse")
                    }
                }
                GlassIconButton(
                    icon = AppIcons.Search,
                    onClick = onSearchClick,
                    size = buttonSize,
                    iconSize = iconSize,
                    contentDescription = "Search"
                )
                Box(contentAlignment = Alignment.TopEnd) {
                    GlassIconButton(
                        icon = AppIcons.Settings,
                        onClick = onSettingsClick,
                        size = buttonSize,
                        iconSize = iconSize,
                        contentDescription = "Settings"
                    )
                    if (isUpdateAvailable) {
                        Box(
                            modifier = Modifier
                                .padding(top = 1.dp, end = 1.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFFF3B30))
                                .border(1.dp, colors.surfaceElevated, CircleShape)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Quick Action Card:
 * RoundedCornerShape(20.dp), neutral frosted fill, 1.dp specular rim border.
 * Centered 42.dp flat translucent pastel icon circle badge above 12.sp label.
 */
@Composable
private fun QuickActionCard(
    icon: ImageVector,
    title: String,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(AppRadii.card)
    Box(
        modifier = modifier
            .clip(shape)
            .background(colors.cardFillBrush)
            .border(1.dp, colors.cardBorderBrush, shape)
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp, horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            PastelIconRing(
                icon = icon,
                accentColor = accentColor,
                size = 42.dp,
                iconSize = 20.dp
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.textPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RecentMediaBentoCard(
    title: String,
    subtitle: String,
    itemCount: Int,
    icon: ImageVector,
    accentColor: Color,
    previewModel: Any?,
    showNewDot: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(20.dp)
    val cardFill = if (colors.isDark) Color(0xFF121212) else colors.cardFill
    val borderColor = if (colors.isDark) Color.White.copy(alpha = 0.08f) else colors.border
    val formattedCount = remember(itemCount) { NumberFormat.getIntegerInstance().format(itemCount) }

    Box(
        modifier = modifier
            .height(132.dp)
            .clip(shape)
            .background(cardFill)
            .border(1.dp, borderColor, shape)
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.14f))
                        .border(1.dp, accentColor.copy(alpha = 0.32f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = if (colors.isDark) accentColor.copy(alpha = 0.92f) else accentColor,
                        modifier = Modifier.size(17.dp)
                    )
                }

                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 13.sp,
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
                            fontSize = 10.5.sp,
                            color = colors.textSecondary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = "$formattedCount item${if (itemCount == 1) "" else "s"}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.textSecondary,
                        fontFeatureSettings = "tnum"
                    ),
                    maxLines = 1
                )
            }

            // Enlarged portrait preview thumbnail (2x width = 64.dp, 3x height = 96.dp)
            Box(contentAlignment = Alignment.TopEnd) {
                if (previewModel != null) {
                    val thumbReq = remember(previewModel) {
                        ImageRequest.Builder(context)
                            .data(previewModel)
                            .size(256)
                            .crossfade(false)
                            .build()
                    }
                    AsyncImage(
                        model = thumbReq,
                        imageLoader = AppImageLoader.get(context),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .width(64.dp)
                            .height(96.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
                    )
                }
                if (showNewDot) {
                    Box(
                        modifier = Modifier
                            .padding(4.dp)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (colors.isDark) Color(0xFF34D399) else Color(0xFF059669))
                    )
                }
            }
        }
    }
}

/**
 * Discovered Category Horizontal Card (matches Collections -> Wardrobe & Objects 100221.jpg):
 * - 136.dp width, 132.dp height, 20.dp rounded corners, subtle hairline border
 * - Top soft pastel circular icon badge + optional New pill
 * - Middle bold category title + compact 1-line descriptor
 * - Bottom item count ("321 items")
 */
@Composable
private fun DiscoveredCategoryCard(
    category: CategoryItem,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(20.dp)
    val pastelColor = getCategoryPastelColor(category.name)
    val cardFill = if (colors.isDark) Color(0xFF121212) else colors.cardFill
    val borderColor = if (colors.isDark) Color.White.copy(alpha = 0.08f) else colors.border

    Box(
        modifier = Modifier
            .width(136.dp)
            .height(132.dp)
            .clip(shape)
            .background(cardFill)
            .border(1.dp, borderColor, shape)
            .clickable(onClick = onClick)
            .padding(14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(pastelColor.copy(alpha = 0.14f))
                        .border(1.dp, pastelColor.copy(alpha = 0.32f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = AppIcons.Folder,
                        contentDescription = category.name,
                        tint = if (colors.isDark) pastelColor.copy(alpha = 0.92f) else pastelColor,
                        modifier = Modifier.size(17.dp)
                    )
                }

                if (category.isNew) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (!colors.isDark) Color(0x2210B981) else Color(0x2634D399))
                            .border(1.dp, if (!colors.isDark) Color(0x5910B981) else Color(0x4D34D399), CircleShape)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "New",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (!colors.isDark) Color(0xFF059669) else Color(0xFF34D399)
                            )
                        )
                    }
                }
            }

            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = category.name,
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
                    text = if (category.isNew) "New category" else "Smart category",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 11.sp,
                        color = colors.textSecondary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Text(
                text = "${category.imageCount} item${if (category.imageCount == 1) "" else "s"}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.textSecondary
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun PreviousBackupFoundBannerCard(
    summary: ExternalBackupSummary,
    isRestoring: Boolean,
    onRestoreNow: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(22.dp)
    val accentColor = if (colors.isDark) Color(0xFF60A5FA) else Color(0xFF2563EB)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.cardFillBrush)
            .border(1.dp, colors.cardBorderBrush, shape)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppIcons.BackupRestore,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Previous Backup Found",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Restore your saved People names, custom order, albums & settings?",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = colors.textSecondary,
                        lineHeight = 17.sp
                    )
                )
            }
        }

        if (summary.timestampMs > 0L) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Saved ${summary.formattedDate} • ${GlimpseBackupManager.formatByteSize(summary.sizeBytes)} • ${summary.namedPeopleCount} people",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = colors.textSecondary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GlassPrimaryButton(
                text = if (isRestoring) "Restoring..." else "Restore Now",
                icon = AppIcons.BackupRestore,
                enabled = !isRestoring,
                onClick = onRestoreNow,
                modifier = Modifier.weight(1f)
            )
            GlassSecondaryButton(
                text = "Dismiss",
                enabled = !isRestoring,
                onClick = onDismiss,
                modifier = Modifier.weight(0.75f)
            )
        }
    }
}
