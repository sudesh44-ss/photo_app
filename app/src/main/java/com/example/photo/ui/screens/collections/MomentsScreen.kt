package com.example.photo.ui.screens.collections

import android.widget.Toast
import androidx.compose.material.icons.rounded.QrCodeScanner

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.engine.db.dao.MomentLayoutStyle
import com.example.photo.engine.discovery.CuratedMoment
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.components.CreativeMultiPhotoPickerBody
import com.example.photo.ui.components.GlassIconButton
import com.example.photo.ui.components.toThumbModel
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.AppImageLoader
import com.example.photo.util.ShareHelper
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Moments Feed Screen (`100015.jpg`–`100019.jpg`):
 * - Top `← Moments` + `+` Create button
 * - Top `"Add to your Moments?"` suggestion carousel (`+` / `×`) + wavy scalloped divider
 * - Chronological Moment cards with adaptive layouts (`HERO_COLLAGE`, `TWO_COLUMN_SPLIT`, `FULL_HERO`)
 * - Per-card `⋮` menu (`Edit Title`, `Share`, `Change layout`, `Add missing days`, `Remove`)
 * - Floating vertical quick-scroll date scrubber (`↕`)
 */
@Composable
fun MomentsScreen(
    moments: List<CuratedMoment>,
    allActiveItems: List<ScreenshotItem>,
    onBackClick: () -> Unit,
    onRefreshMoments: () -> Unit,
    onCreateMoment: (title: String?, imageIds: Set<Long>) -> Unit,
    onRenameMoment: (momentId: Long, newTitle: String?) -> Unit,
    onUpdateMomentItems: (momentId: Long, imageIds: Set<Long>) -> Unit,
    onPromoteSuggestion: (momentId: Long) -> Unit,
    onDismissMoment: (momentId: Long) -> Unit,
    onOpenMomentDetail: (moment: CuratedMoment, startSlideshow: Boolean) -> Unit,
    onCycleLayout: (momentId: Long) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val scope = rememberCoroutineScope()

    var showCreatePicker by remember { mutableStateOf(false) }
    var pendingCreateItems by remember { mutableStateOf<List<ScreenshotItem>?>(null) }
    var editingItemsMoment by remember { mutableStateOf<CuratedMoment?>(null) }
    var renamingMoment by remember { mutableStateOf<CuratedMoment?>(null) }
    var activeMenuMomentId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(Unit) {
        onRefreshMoments()
    }

    if (showCreatePicker) {
        BackHandler { showCreatePicker = false }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            CreativeMultiPhotoPickerBody(
                title = "New Moment",
                subtitle = "Select photos or screenshots",
                items = allActiveItems,
                minSelection = 1,
                maxSelection = 60,
                confirmLabel = "Create",
                onBack = { showCreatePicker = false },
                onConfirmSelection = { picked ->
                    showCreatePicker = false
                    pendingCreateItems = picked
                }
            )
        }
        return
    }

    editingItemsMoment?.let { target ->
        BackHandler { editingItemsMoment = null }
        // Prioritize photos from adjacent days (+/- 3 days) at the top for "Add missing days"
        val orderedCandidates = remember(target.momentId, target.timestamp, allActiveItems) {
            val threeDaysMs = 3L * 24L * 60L * 60L * 1000L
            val existingIds = target.items.map { it.id }.toHashSet()
            allActiveItems.sortedWith(
                compareByDescending<ScreenshotItem> { it.id in existingIds }
                    .thenByDescending { item ->
                        val ts = item.dateAdded.takeIf { it > 0L } ?: item.dateModified
                        kotlin.math.abs(ts - target.timestamp) <= threeDaysMs
                    }
                    .thenByDescending { it.dateAdded }
            )
        }
        val initialIds = remember(target.momentId, target.items) { target.items.map { it.id } }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            CreativeMultiPhotoPickerBody(
                title = target.customTitle ?: target.dateLabel,
                subtitle = "Add missing days or update photos",
                items = orderedCandidates,
                minSelection = 1,
                maxSelection = 80,
                initialSelectedIds = initialIds,
                confirmLabel = "Save",
                onBack = { editingItemsMoment = null },
                onConfirmSelection = { chosen ->
                    onUpdateMomentItems(target.momentId, chosen.map { it.id }.toSet())
                    editingItemsMoment = null
                }
            )
        }
        return
    }

    val activeMoments = remember(moments) { moments.filter { !it.isSuggested } }
    val suggestedMoments = remember(moments) { moments.filter { it.isSuggested } }
    val lazyListState = rememberLazyListState()

    var railHeightPx by remember { mutableIntStateOf(1) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Action Bar: `← Moments` on left, circular glass `+` on right
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassIconButton(
                icon = AppIcons.ArrowBack,
                onClick = onBackClick,
                contentDescription = "Back"
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "Moments",
                style = MaterialTheme.typography.headlineSmall.copy(
                    color = colors.textPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                ),
                modifier = Modifier.weight(1f)
            )
            GlassIconButton(
                icon = Icons.Rounded.QrCodeScanner,
                onClick = {
                    val scanIntent = android.content.Intent("com.google.zxing.client.android.SCAN")
                    try {
                        context.startActivity(scanIntent)
                    } catch (_: Exception) {
                        Toast.makeText(context, "Point your camera at a Glimpse Moment QR (glimpse.sudeshcreation.shop/s/...)", Toast.LENGTH_SHORT).show()
                    }
                },
                contentDescription = "Scan Moment QR"
            )
            Spacer(modifier = Modifier.width(8.dp))
            GlassIconButton(
                icon = AppIcons.Add,
                onClick = { showCreatePicker = true },
                contentDescription = "Create Moment"
            )
        }

        if (activeMoments.isEmpty() && suggestedMoments.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.Sparkles,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = "No Moments yet",
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                    Text(
                        text = "Day highlights are grouped automatically or tap + to craft one now.",
                        style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
                    )
                }
            }
        } else {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                LazyColumn(
                    state = lazyListState,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 36.dp),
                    verticalArrangement = Arrangement.spacedBy(22.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    // 1. Top "Add to your Moments?" Carousel + Wavy Scalloped Divider
                    if (suggestedMoments.isNotEmpty()) {
                        item(key = "moments_suggestions_carousel") {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Add to your Moments?",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary
                                    )
                                )
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(suggestedMoments, key = { "suggested_${it.momentId}" }) { suggestion ->
                                        SuggestionCarouselCard(
                                            suggestion = suggestion,
                                            onAccept = { onPromoteSuggestion(suggestion.momentId) },
                                            onDismiss = { onDismissMoment(suggestion.momentId) },
                                            onOpen = { onOpenMomentDetail(suggestion, false) }
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                WavyScallopedDivider(
                                    color = if (colors.isDark) Color(0x38FFFFFF) else Color(0x28000000),
                                    modifier = Modifier.fillMaxWidth().height(12.dp)
                                )
                            }
                        }
                    }

                    // 2. Main Timeline Moment Cards
                    items(activeMoments, key = { "active_${it.momentId}" }) { moment ->
                        val countLabel = if (moment.items.size == 1) "1 item" else "${moment.items.size} items"
                        val hasCustomTitle = !moment.customTitle.isNullOrBlank()

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "${moment.dateLabel} • $countLabel",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 12.sp,
                                        color = colors.textSecondary
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                                if (moment.isShared) {
                                    Row(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(colors.cardFill)
                                            .border(1.dp, colors.border, CircleShape)
                                            .padding(horizontal = 8.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Link,
                                            contentDescription = null,
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(11.dp)
                                        )
                                        Text(
                                            text = "Shared",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 10.sp,
                                                color = colors.textSecondary,
                                                fontWeight = FontWeight.Medium
                                            )
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = moment.customTitle?.takeIf { it.isNotBlank() } ?: "Add a title",
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (hasCustomTitle) colors.textPrimary else Color(0xFF8E8E93)
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { renamingMoment = moment }
                                        .padding(vertical = 2.dp)
                                )

                                Box {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(if (colors.isDark) Color(0x16FFFFFF) else Color(0x0D000000))
                                            .border(1.dp, colors.border, CircleShape)
                                            .clickable { activeMenuMomentId = moment.momentId },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.MoreVert,
                                            contentDescription = "Moment Options",
                                            tint = colors.textPrimary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }

                                    DropdownMenu(
                                        expanded = activeMenuMomentId == moment.momentId,
                                        onDismissRequest = { activeMenuMomentId = null },
                                        offset = DpOffset(0.dp, 6.dp),
                                        shape = RoundedCornerShape(18.dp),
                                        containerColor = if (colors.isDark) Color(0xEB0E0E11) else Color.White,
                                        border = BorderStroke(1.dp, colors.border)
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Edit Title", color = colors.textPrimary) },
                                            leadingIcon = { Icon(Icons.Outlined.Edit, null, tint = colors.textPrimary, modifier = Modifier.size(18.dp)) },
                                            onClick = {
                                                activeMenuMomentId = null
                                                renamingMoment = moment
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Share", color = colors.textPrimary) },
                                            leadingIcon = { Icon(Icons.Outlined.Share, null, tint = colors.textPrimary, modifier = Modifier.size(18.dp)) },
                                            onClick = {
                                                activeMenuMomentId = null
                                                ShareHelper.shareImages(context, moment.items)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Change layout", color = colors.textPrimary) },
                                            leadingIcon = { Icon(Icons.Outlined.DashboardCustomize, null, tint = colors.textPrimary, modifier = Modifier.size(18.dp)) },
                                            onClick = {
                                                activeMenuMomentId = null
                                                onCycleLayout(moment.momentId)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Add missing days", color = colors.textPrimary) },
                                            leadingIcon = { Icon(Icons.Outlined.CalendarMonth, null, tint = colors.textPrimary, modifier = Modifier.size(18.dp)) },
                                            onClick = {
                                                activeMenuMomentId = null
                                                editingItemsMoment = moment
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Remove", color = Color(0xFFFF6B6B)) },
                                            leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null, tint = Color(0xFFFF6B6B), modifier = Modifier.size(18.dp)) },
                                            onClick = {
                                                activeMenuMomentId = null
                                                onDismissMoment(moment.momentId)
                                            }
                                        )
                                    }
                                }
                            }

                            MomentAdaptiveCollageCard(
                                moment = moment,
                                onClick = { onOpenMomentDetail(moment, false) }
                            )
                        }
                    }

                    item(key = "moments_bottom_spacer") {
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }

                // Floating Right-Edge Vertical Date Scrubber (↕)
                if (activeMoments.size >= 3) {
                    val hasSuggestionsOffset = if (suggestedMoments.isNotEmpty()) 1 else 0
                    val activeIdx = (scrubFraction * (activeMoments.size - 1)).roundToInt().coerceIn(0, activeMoments.lastIndex)
                    val scrubDateLabel = activeMoments[activeIdx].dateLabel

                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight(0.68f)
                            .padding(end = 4.dp)
                            .onSizeChanged { railHeightPx = it.height.coerceAtLeast(1) }
                    ) {
                        val knobSizePx = 120
                        val travelPx = (railHeightPx - knobSizePx).coerceAtLeast(1)
                        val offsetY = (scrubFraction * travelPx).roundToInt()

                        if (isScrubbing) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset { IntOffset(-110, offsetY) }
                                    .clip(CircleShape)
                                    .background(colors.primaryButtonFill)
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = scrubDateLabel,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = colors.primaryButtonContent,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    maxLines = 1
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset { IntOffset(0, offsetY) }
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(if (colors.isDark) Color(0xCC141418) else Color(0xE6FFFFFF))
                                .border(1.dp, colors.border, CircleShape)
                                .pointerInput(activeMoments.size, hasSuggestionsOffset) {
                                    detectVerticalDragGestures(
                                        onDragStart = { isScrubbing = true },
                                        onDragEnd = { isScrubbing = false },
                                        onDragCancel = { isScrubbing = false },
                                        onVerticalDrag = { change, dragAmount ->
                                            change.consume()
                                            val delta = dragAmount / travelPx.toFloat()
                                            scrubFraction = (scrubFraction + delta).coerceIn(0f, 1f)
                                            val idx = (scrubFraction * (activeMoments.size - 1)).roundToInt()
                                                .coerceIn(0, activeMoments.lastIndex)
                                            scope.launch {
                                                lazyListState.scrollToItem(idx + hasSuggestionsOffset)
                                            }
                                        }
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.UnfoldMore,
                                contentDescription = "Scrub timeline",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    pendingCreateItems?.let { picked ->
        MomentTitleDialog(
            dialogTitle = "Name this Moment",
            initialTitle = "",
            confirmLabel = "Create",
            onDismiss = { pendingCreateItems = null },
            onSave = { title ->
                onCreateMoment(title, picked.map { it.id }.toSet())
                pendingCreateItems = null
            }
        )
    }

    renamingMoment?.let { target ->
        MomentTitleDialog(
            dialogTitle = "Edit Moment Title",
            initialTitle = target.customTitle.orEmpty(),
            confirmLabel = "Save",
            onDismiss = { renamingMoment = null },
            onSave = { title ->
                onRenameMoment(target.momentId, title)
                renamingMoment = null
            }
        )
    }
}

@Composable
private fun SuggestionCarouselCard(
    suggestion: CuratedMoment,
    onAccept: () -> Unit,
    onDismiss: () -> Unit,
    onOpen: () -> Unit
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val countLabel = if (suggestion.items.size == 1) "1 item" else "${suggestion.items.size} items"
    val cardShape = RoundedCornerShape(18.dp)
    val cardFill = if (colors.isDark) Color(0xFF101014) else Color(0xFFF6F7F9)
    val lead = suggestion.items.firstOrNull()

    Box(
        modifier = Modifier
            .width(176.dp)
            .height(216.dp)
            .clip(cardShape)
            .background(cardFill)
            .border(1.dp, colors.border, cardShape)
            .clickable(onClick = onOpen)
    ) {
        if (lead != null) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(lead.toThumbModel()).size(540).build(),
                imageLoader = AppImageLoader.get(context),
                contentDescription = suggestion.dateLabel,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.25f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.72f)
                            )
                        )
                    )
            )
        }

        // Top action pair: × dismiss + + add to Moments
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                    .clickable(onClick = onDismiss),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Dismiss suggestion",
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .clickable(onClick = onAccept),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppIcons.Add,
                    contentDescription = "Add to Moments",
                    tint = Color(0xFF0A0A0A),
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(12.dp)
        ) {
            Text(
                text = suggestion.dateLabel,
                style = MaterialTheme.typography.titleSmall.copy(
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                ),
                maxLines = 1
            )
            Text(
                text = countLabel,
                style = MaterialTheme.typography.labelSmall.copy(
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 11.sp
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun WavyScallopedDivider(
    color: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val path = Path()
        val waveLength = 26.dp.toPx().coerceAtLeast(16f)
        val amplitude = 3.2.dp.toPx()
        val centerY = size.height * 0.5f
        path.moveTo(0f, centerY)
        var x = 0f
        val step = 4f
        while (x <= size.width) {
            val angle = (x / waveLength) * 2f * PI.toFloat()
            val y = centerY + sin(angle) * amplitude
            path.lineTo(x, y)
            x += step
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = 1.2.dp.toPx())
        )
    }
}

@Composable
private fun MomentAdaptiveCollageCard(
    moment: CuratedMoment,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val items = moment.items
    val shape = RoundedCornerShape(22.dp)
    val specularBorder = Brush.verticalGradient(
        colors = listOf(
            if (colors.isDark) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.14f),
            if (colors.isDark) Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.05f)
        )
    )

    val containerModifier = Modifier
        .fillMaxWidth()
        .aspectRatio(
            when (moment.layoutStyle) {
                MomentLayoutStyle.FULL_HERO -> 1.02f
                MomentLayoutStyle.TWO_COLUMN_SPLIT -> 1.28f
                MomentLayoutStyle.HERO_COLLAGE -> 1.15f
            }
        )
        .clip(shape)
        .background(if (colors.isDark) Color(0xFF0A0A0D) else Color(0xFFF3F4F6))
        .border(1.dp, specularBorder, shape)
        .clickable(onClick = onClick)

    Box(modifier = containerModifier) {
        when {
            items.isEmpty() -> Unit
            moment.layoutStyle == MomentLayoutStyle.FULL_HERO || items.size == 1 -> {
                val lead = items[0]
                AsyncImage(
                    model = ImageRequest.Builder(context).data(lead.toThumbModel()).size(840).build(),
                    imageLoader = AppImageLoader.get(context),
                    contentDescription = lead.filename,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.68f)
                                )
                            )
                        )
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "${items.size}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp)
                ) {
                    if (!moment.customTitle.isNullOrBlank()) {
                        Text(
                            text = moment.customTitle.uppercase(),
                            style = MaterialTheme.typography.titleLarge.copy(
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.8.sp
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = moment.subtitleDateRange,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    )
                }
            }
            moment.layoutStyle == MomentLayoutStyle.TWO_COLUMN_SPLIT || items.size == 2 -> {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items.take(2).forEachIndexed { idx, item ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(context).data(item.toThumbModel()).size(540).build(),
                                imageLoader = AppImageLoader.get(context),
                                contentDescription = item.filename,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (idx == 1 && items.size > 2) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.36f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "+${items.size - 2}",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }
            else -> {
                // HERO_COLLAGE (Hero Left + 2 stacked Right)
                val lead = items[0]
                val topRight = items[1]
                val bottomRight = items[2]
                val overflowCount = items.size - 3
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    AsyncImage(
                        model = ImageRequest.Builder(context).data(lead.toThumbModel()).size(640).build(),
                        imageLoader = AppImageLoader.get(context),
                        contentDescription = lead.filename,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .weight(1.35f)
                            .fillMaxHeight()
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(topRight.toThumbModel()).size(420).build(),
                            imageLoader = AppImageLoader.get(context),
                            contentDescription = topRight.filename,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(context).data(bottomRight.toThumbModel()).size(420).build(),
                                imageLoader = AppImageLoader.get(context),
                                contentDescription = bottomRight.filename,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (overflowCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.42f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.65f))
                                            .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                                            .padding(horizontal = 12.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = "+$overflowCount",
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                color = Color.White,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun MomentTitleDialog(
    dialogTitle: String,
    initialTitle: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onSave: (String?) -> Unit
) {
    val colors = LocalAppColors.current
    var text by remember(initialTitle) { mutableStateOf(initialTitle) }

    com.example.photo.ui.components.GlimpseAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = dialogTitle,
                color = colors.textPrimary,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Moment title (e.g. End of this Era...)", color = colors.textSecondary) },
                singleLine = true,
                shape = RoundedCornerShape(AppRadii.card),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    focusedBorderColor = colors.textPrimary,
                    unfocusedBorderColor = colors.border,
                    focusedContainerColor = colors.cardFill,
                    unfocusedContainerColor = colors.cardFill,
                    cursorColor = colors.textPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { onSave(text.trim().takeIf { it.isNotEmpty() }) },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primaryButtonFill,
                    contentColor = colors.primaryButtonContent
                )
            ) {
                Text(confirmLabel, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = colors.textSecondary)
            }
        },
        shape = RoundedCornerShape(AppRadii.cardLarge),
        containerColor = if (!colors.isDark) Color.White else colors.surfaceElevated,
        modifier = Modifier.border(1.dp, colors.border, RoundedCornerShape(AppRadii.cardLarge))
    )
}
