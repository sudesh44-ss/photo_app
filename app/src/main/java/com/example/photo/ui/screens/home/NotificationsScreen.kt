package com.example.photo.ui.screens.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay
import com.example.photo.data.NotificationPreferences
import com.example.photo.engine.db.dao.NotificationCategory
import com.example.photo.engine.db.dao.NotificationEntity
import com.example.photo.engine.db.dao.NotificationType
import com.example.photo.ui.components.EmptyState
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.components.PastelIconRing
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.ui.theme.PastelCoralRose
import com.example.photo.ui.theme.PastelPeriwinkle
import com.example.photo.ui.theme.PastelSkyCyan
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Shared visual mapping (monochrome 1.5.dp line icon + pastel glass tint) for popups and inbox rows.
 */
internal fun notificationVisualStyle(type: NotificationType): Pair<ImageVector, Color> = when (type) {
    NotificationType.SCREENSHOT_ORGANIZED -> AppIcons.Sparkles to PastelPeriwinkle
    NotificationType.CATEGORY_CREATED -> AppIcons.Categories to PastelSkyCyan
    NotificationType.SCAN_COMPLETE -> AppIcons.ScanningLibrary to Color(0xFF34D399)
    NotificationType.SCAN_FAILED -> AppIcons.AlertCircle to PastelCoralRose
    NotificationType.FACES_CLUSTERED -> AppIcons.Person to PastelSkyCyan
    NotificationType.MOMENT_CURATED -> AppIcons.Sparkle to PastelPeriwinkle
    NotificationType.DUPLICATES_FOUND -> AppIcons.Copy to PastelCoralRose
    NotificationType.VAULT_PRIVACY -> AppIcons.Lock to PastelPeriwinkle
    NotificationType.RECYCLE_CLEANUP -> AppIcons.Trash to PastelCoralRose
    NotificationType.CLOUD_IMPORT -> AppIcons.CloudPhotos to PastelSkyCyan
    NotificationType.EDITOR_EXPORT -> AppIcons.Edit to Color(0xFF34D399)
    NotificationType.CREATIVE_EXPORT -> AppIcons.Brush to PastelPeriwinkle
    NotificationType.ALBUM_CREATED -> AppIcons.FolderPlus to PastelSkyCyan
    NotificationType.APP_UPDATE -> AppIcons.PhoneUpdate to Color(0xFF34D399)
    NotificationType.SYSTEM -> AppIcons.Bell to PastelPeriwinkle
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
    notifications: List<NotificationEntity>,
    unreadCount: Int,
    notificationPreferences: NotificationPreferences = NotificationPreferences(),
    onToggleCategoryPreference: (NotificationCategory, Boolean) -> Unit = { _, _ -> },
    onNotificationClick: (NotificationEntity) -> Unit,
    onDismissNotification: (Long) -> Unit,
    onMarkAllRead: () -> Unit,
    onClearAll: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val scope = rememberCoroutineScope()
    val grouped = remember(notifications) {
        NotificationEntity.groupNotificationsByDay(notifications)
    }
    var showPrefsSheet by remember { mutableStateOf(false) }
    var isClearingAll by remember { mutableStateOf(false) }
    val dismissingIds = remember { mutableStateListOf<Long>() }

    LaunchedEffect(notifications.isEmpty()) {
        if (notifications.isEmpty()) {
            dismissingIds.clear()
            isClearingAll = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .navigationBarsPadding()
    ) {
        GlassTopBar(
            title = "Notifications",
            onBackClick = onBackClick,
            actions = {
                IconButton(onClick = { showPrefsSheet = true }) {
                    Icon(
                        imageVector = AppIcons.Settings,
                        contentDescription = "Notification Preferences",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        )

        AnimatedVisibility(
            visible = notifications.isEmpty(),
            enter = fadeIn(tween(220))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(AppSpacing.xl),
                contentAlignment = Alignment.Center
            ) {
                EmptyState(
                    icon = AppIcons.Bell,
                    title = "No notifications yet",
                    description = "Organized screenshots, newly discovered categories, people clusters, Moments, duplicate alerts, exports, and cloud imports will appear here."
                )
            }
        }
        if (notifications.isNotEmpty()) {
            // Summary & Quick Inbox Actions strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.lg, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (unreadCount > 0) {
                        "$unreadCount unread • ${notifications.size} total"
                    } else {
                        "${notifications.size} notification${if (notifications.size == 1) "" else "s"}"
                    },
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        color = colors.textSecondary
                    )
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (unreadCount > 0) {
                        NotificationCircleAction(
                            icon = Icons.Rounded.DoneAll,
                            contentDescription = "Mark all read",
                            tooltipLabel = "Mark all read",
                            fill = if (colors.isDark) Color(0xFF10B981).copy(alpha = 0.18f) else Color(0xFFE7F8ED),
                            border = if (colors.isDark) Color(0xFF34D399).copy(alpha = 0.28f) else Color(0xFF16A34A).copy(alpha = 0.22f),
                            tint = if (colors.isDark) Color(0xFF34D399) else Color(0xFF16A34A),
                            onClick = onMarkAllRead
                        )
                    }
                    NotificationCircleAction(
                        icon = Icons.Rounded.CleaningServices,
                        contentDescription = "Clear notifications",
                        tooltipLabel = "Clear all notifications",
                        fill = if (colors.isDark) Color(0xFFEF4444).copy(alpha = 0.18f) else Color(0xFFFEECEB),
                        border = if (colors.isDark) Color(0xFFF87171).copy(alpha = 0.28f) else Color(0xFFDC2626).copy(alpha = 0.22f),
                        tint = if (colors.isDark) Color(0xFFF87171) else Color(0xFFDC2626),
                        enabled = !isClearingAll,
                        onClick = {
                            if (isClearingAll || notifications.isEmpty()) return@NotificationCircleAction
                            isClearingAll = true
                            val orderedIdsBottomToTop = grouped.values
                                .flatten()
                                .map { it.id }
                                .asReversed()
                            val perItemDelayMs = if (orderedIdsBottomToTop.size <= 1) {
                                0L
                            } else {
                                (1200L / orderedIdsBottomToTop.size).coerceIn(45L, 70L)
                            }
                            scope.launch {
                                for (id in orderedIdsBottomToTop) {
                                    if (id !in dismissingIds) {
                                        dismissingIds.add(id)
                                    }
                                    if (perItemDelayMs > 0L) {
                                        delay(perItemDelayMs)
                                    }
                                }
                                delay(220L)
                                onClearAll()
                            }
                        }
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = AppSpacing.lg,
                    end = AppSpacing.lg,
                    top = 4.dp,
                    bottom = 32.dp
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                grouped.forEach { (bucket, entries) ->
                    item(key = "header_${bucket.name}") {
                        Text(
                            text = bucket.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textSecondary
                            ),
                            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp, start = 4.dp)
                        )
                    }

                    items(
                        items = entries,
                        key = { it.id }
                    ) { entity ->
                        val isDismissing = entity.id in dismissingIds
                        AnimatedVisibility(
                            visible = !isDismissing,
                            exit = slideOutHorizontally(
                                animationSpec = tween(durationMillis = 180),
                                targetOffsetX = { width -> width / 2 }
                            ) + fadeOut(tween(durationMillis = 180)) + shrinkVertically(
                                animationSpec = tween(durationMillis = 160)
                            )
                        ) {
                            NotificationInboxCard(
                                entity = entity,
                                onClick = { if (!isClearingAll) onNotificationClick(entity) },
                                onDismiss = { if (!isClearingAll) onDismissNotification(entity.id) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showPrefsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        val sheetFill = if (colors.isDark) Color(0xF50B0B0E) else Color.White
        ModalBottomSheet(
            onDismissRequest = { showPrefsSheet = false },
            sheetState = sheetState,
            shape = sheetShape,
            containerColor = Color.Transparent,
            scrimColor = Color.Black.copy(alpha = 0.65f),
            dragHandle = null
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(sheetShape)
                    .background(sheetFill)
                    .border(1.dp, colors.border, sheetShape)
                    .imePadding()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    .padding(horizontal = 20.dp, vertical = 14.dp),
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
                    text = "Notification Preferences",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                )
                Text(
                    text = "Choose which activity updates appear in your Bell Inbox and Home banners.",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        color = colors.textSecondary
                    )
                )
                Spacer(modifier = Modifier.height(2.dp))

                NotificationCategory.entries.forEach { category ->
                    val enabled = notificationPreferences.isEnabled(category)
                    val rowShape = RoundedCornerShape(AppRadii.card)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(rowShape)
                            .background(colors.cardFillBrush)
                            .border(1.dp, colors.cardBorderBrush, rowShape)
                            .clickable { onToggleCategoryPreference(category, !enabled) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = category.title,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                )
                            )
                            Text(
                                text = category.subtitle,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 11.5.sp,
                                    color = colors.textSecondary
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Switch(
                            checked = enabled,
                            onCheckedChange = { checked -> onToggleCategoryPreference(category, checked) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.Black,
                                checkedTrackColor = Color(0xFF38BDF8)
                            )
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NotificationCircleAction(
    icon: ImageVector,
    contentDescription: String,
    tooltipLabel: String,
    fill: Color,
    border: Color,
    tint: Color,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    val haptics = LocalHapticFeedback.current
    var showTooltip by remember { mutableStateOf(false) }

    LaunchedEffect(showTooltip) {
        if (showTooltip) {
            delay(1600L)
            showTooltip = false
        }
    }

    Box(contentAlignment = Alignment.Center) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(fill)
                .border(1.dp, border, CircleShape)
                .combinedClickable(
                    enabled = enabled,
                    onClickLabel = contentDescription,
                    onClick = {
                        showTooltip = false
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onClick()
                    },
                    onLongClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        showTooltip = true
                    }
                )
                .alpha(if (enabled) 1f else 0.5f)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(19.dp)
            )
        }

        if (showTooltip) {
            Popup(
                alignment = Alignment.TopCenter,
                offset = IntOffset(0, -110),
                onDismissRequest = { showTooltip = false },
                properties = PopupProperties(focusable = false)
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (colors.isDark) Color(0xF216181D) else Color(0xF5FFFFFF),
                    border = BorderStroke(1.dp, colors.border),
                    shadowElevation = if (colors.isDark) 0.dp else 6.dp
                ) {
                    Text(
                        text = tooltipLabel,
                        color = colors.textPrimary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun NotificationInboxCard(
    entity: NotificationEntity,
    onClick: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(AppRadii.card)
    val (icon, accentColor) = notificationVisualStyle(entity.type)
    val relativeTime = remember(entity.timestamp) {
        NotificationEntity.formatRelativeTime(entity.timestamp)
    }

    var dragOffsetX by remember(entity.id) { mutableFloatStateOf(0f) }
    val animatedOffsetX by animateFloatAsState(
        targetValue = dragOffsetX,
        animationSpec = spring(),
        label = "notifSwipeX"
    )
    val swipeAlpha = (1f - (abs(animatedOffsetX) / 280f)).coerceIn(0.25f, 1f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .offset { IntOffset(animatedOffsetX.roundToInt(), 0) }
            .alpha(swipeAlpha)
            .pointerInput(entity.id) {
                detectHorizontalDragGestures(
                    onHorizontalDrag = { _, dragAmount ->
                        dragOffsetX += dragAmount
                    },
                    onDragEnd = {
                        if (abs(dragOffsetX) >= 140f) {
                            onDismiss()
                        } else {
                            dragOffsetX = 0f
                        }
                    },
                    onDragCancel = {
                        dragOffsetX = 0f
                    }
                )
            }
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
            size = 40.dp,
            iconSize = 18.dp
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!entity.isRead) {
                    val dotColor = if (!colors.isDark) Color(0xFF0284C7) else Color(0xFF38BDF8)
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = entity.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 14.sp,
                        fontWeight = if (!entity.isRead) FontWeight.SemiBold else FontWeight.Medium,
                        color = colors.textPrimary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = relativeTime,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 11.sp,
                        color = colors.textMuted
                    )
                )
            }

            if (entity.message.isNotBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = entity.message,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        color = colors.textSecondary
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(4.dp))

        IconButton(
            onClick = onDismiss,
            modifier = Modifier.size(30.dp)
        ) {
            Icon(
                imageVector = AppIcons.Close,
                contentDescription = "Remove notification",
                tint = colors.textMuted,
                modifier = Modifier.size(15.dp)
            )
        }
    }
}
