package com.example.photo.ui.screens.organizer

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.engine.organizer.SwipeFilterSpec
import com.example.photo.engine.organizer.SwipeFolderFilter
import com.example.photo.engine.organizer.SwipeFolderPreviewGroup
import com.example.photo.engine.organizer.SwipeMediaTypeFilter
import com.example.photo.engine.organizer.SwipeOrganizerEngine
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.AppImageLoader
import com.example.photo.util.PersistentThumbModel

/**
 * Full-screen Frosted Liquid Glass `Filter Media` screen (`101410.jpg`) connected to `Quick Sort`:
 * - Top Header: `←`, centered `Filter Media`, top-right `Apply` pill
 * - `Featured` 2-column Bento cards: `Last Year Today` and `Random Day`
 * - `Month` & `Day` clearable Frosted Glass filter cards (`×` clear + picker sheet)
 * - `Type` segmented pills (`All`, `Images`, `Videos`)
 * - `Folder` preview cards (`All (M/N)`, `Screenshots (M/N)`) with horizontal 6-thumbnail strip + `+N` tile
 * - Bottom `Hidden Folders (N >)` row
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeFilterMediaScreen(
    allItems: List<ScreenshotItem>,
    initialSpec: SwipeFilterSpec,
    hiddenFolderCount: Int = 0,
    onDismiss: () -> Unit,
    onApply: (SwipeFilterSpec) -> Unit,
    onOpenHiddenFolders: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val isDark = colors.isDark

    var draftSpec by remember(initialSpec) { mutableStateOf(initialSpec) }
    var showMonthPicker by remember { mutableStateOf(false) }
    var showDayPicker by remember { mutableStateOf(false) }

    // Stable initial random day preview so card shows e.g. "39 photos" immediately
    val initialRandomDay = remember(allItems, draftSpec.mediaType) {
        SwipeOrganizerEngine.pickRandomDay(allItems, mediaType = draftSpec.mediaType)
    }
    var pickedRandomDay by remember { mutableStateOf(initialRandomDay) }

    val lastYearTodayCount = remember(allItems, draftSpec.mediaType) {
        SwipeOrganizerEngine.computeLastYearTodayItems(allItems, mediaType = draftSpec.mediaType).size
    }
    val folderGroups = remember(allItems, draftSpec) {
        SwipeOrganizerEngine.buildFolderPreviewGroups(allItems, draftSpec)
    }
    val monthCounts = remember(allItems, draftSpec.mediaType) {
        SwipeOrganizerEngine.availableMonthCounts(allItems, mediaType = draftSpec.mediaType)
    }
    val dayCounts = remember(allItems, draftSpec.mediaType, draftSpec.monthKey) {
        SwipeOrganizerEngine.availableDayCounts(
            allItems = allItems,
            mediaType = draftSpec.mediaType,
            monthKey = draftSpec.monthKey
        )
    }

    BackHandler { onDismiss() }

    val bgColor = if (colors.isAmoled) Color(0xFF000000) else colors.background
    val cardFill = if (isDark) Color(0xE014161D) else Color(0xFFFFFFFF)
    val cardBorder = if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.10f)
    val accentBlue = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Header: ← Back | Filter Media | Apply
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(cardFill)
                    .border(1.dp, cardBorder, CircleShape)
                    .clickable { onDismiss() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppIcons.ArrowBack,
                    contentDescription = "Back",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Text(
                text = "Filter Media",
                style = MaterialTheme.typography.titleMedium.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 17.sp
                )
            )

            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(accentBlue)
                    .clickable { onApply(draftSpec) }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Apply",
                    style = MaterialTheme.typography.labelLarge.copy(
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Section 1: Featured (2-Column Bento Cards)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterSectionLabel("Featured")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val isLastYearActive = draftSpec.lastYearTodayOnly
                        FeaturedFilterBentoCard(
                            title = "Last Year Today",
                            subtitle = if (lastYearTodayCount == 1) "1 photo" else "$lastYearTodayCount photos",
                            icon = Icons.Outlined.History,
                            accentColor = Color(0xFFF59E0B),
                            isSelected = isLastYearActive,
                            cardFill = cardFill,
                            cardBorder = cardBorder,
                            onClick = {
                                draftSpec = if (isLastYearActive) {
                                    draftSpec.copy(lastYearTodayOnly = false)
                                } else {
                                    draftSpec.copy(
                                        lastYearTodayOnly = true,
                                        monthKey = null,
                                        dayKey = null
                                    )
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )

                        val randomCount = pickedRandomDay?.second ?: 0
                        val randomSubtitle = if (draftSpec.dayKey != null && pickedRandomDay?.first == draftSpec.dayKey) {
                            "${draftSpec.dayKey} • $randomCount"
                        } else {
                            "$randomCount photos"
                        }
                        val isRandomActive = pickedRandomDay != null && draftSpec.dayKey == pickedRandomDay?.first
                        FeaturedFilterBentoCard(
                            title = "Random Day",
                            subtitle = randomSubtitle,
                            icon = Icons.Outlined.Casino,
                            accentColor = Color(0xFF38BDF8),
                            isSelected = isRandomActive,
                            cardFill = cardFill,
                            cardBorder = cardBorder,
                            onClick = {
                                val nextRandom = SwipeOrganizerEngine.pickRandomDay(
                                    allItems = allItems,
                                    mediaType = draftSpec.mediaType
                                )
                                if (nextRandom != null) {
                                    pickedRandomDay = nextRandom
                                    draftSpec = draftSpec.copy(
                                        dayKey = nextRandom.first,
                                        monthKey = nextRandom.first.take(7),
                                        lastYearTodayOnly = false
                                    )
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Section 2: Month & Day Clearable Cards
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterSectionLabel("Date")
                    ClearableDateFilterCard(
                        label = "Month",
                        activeValue = draftSpec.monthKey,
                        placeholder = "All months",
                        icon = Icons.Outlined.CalendarMonth,
                        cardFill = cardFill,
                        cardBorder = cardBorder,
                        accentColor = accentBlue,
                        onCardClick = { showMonthPicker = true },
                        onClearClick = {
                            draftSpec = draftSpec.copy(monthKey = null, dayKey = null, lastYearTodayOnly = false)
                        }
                    )
                    ClearableDateFilterCard(
                        label = "Day",
                        activeValue = draftSpec.dayKey,
                        placeholder = "All days",
                        icon = Icons.Outlined.Event,
                        cardFill = cardFill,
                        cardBorder = cardBorder,
                        accentColor = accentBlue,
                        onCardClick = { showDayPicker = true },
                        onClearClick = {
                            draftSpec = draftSpec.copy(dayKey = null, lastYearTodayOnly = false)
                        }
                    )
                }
            }

            // Section 3: Type Segmented Pills (All | Images | Videos)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterSectionLabel("Type")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(cardFill)
                            .border(1.dp, cardBorder, CircleShape)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SwipeMediaTypeFilter.values().forEach { typeOption ->
                            val selected = draftSpec.mediaType == typeOption
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(CircleShape)
                                    .background(if (selected) accentBlue else Color.Transparent)
                                    .clickable {
                                        draftSpec = draftSpec.copy(mediaType = typeOption)
                                    }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = typeOption.label,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        color = if (selected) Color.White else colors.textSecondary,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                    )
                                )
                            }
                        }
                    }
                }
            }

            // Section 4: Folder Preview Cards (6-thumbnail strip + +N overflow + Hidden Folders row)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterSectionLabel("Folder")
                    folderGroups.forEach { group ->
                        val isSelected = draftSpec.folderFilter == group.folderFilter
                        FolderPreviewFilterCard(
                            group = group,
                            isSelected = isSelected,
                            cardFill = cardFill,
                            cardBorder = cardBorder,
                            accentColor = accentBlue,
                            onClick = {
                                draftSpec = draftSpec.copy(folderFilter = group.folderFilter)
                            }
                        )
                    }

                    // Bottom Hidden Folders (0 >) row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(cardFill)
                            .border(1.dp, cardBorder, RoundedCornerShape(18.dp))
                            .clickable { onOpenHiddenFolders() }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FolderOff,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(19.dp)
                            )
                            Text(
                                text = "Hidden Folders",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "$hiddenFolderCount",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = colors.textSecondary,
                                    fontFeatureSettings = "tnum"
                                )
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showMonthPicker) {
        DateKeyPickerSheet(
            title = "Select Month",
            options = monthCounts,
            activeKey = draftSpec.monthKey,
            onDismiss = { showMonthPicker = false },
            onSelect = { key ->
                draftSpec = draftSpec.copy(
                    monthKey = key,
                    dayKey = if (key == null || draftSpec.dayKey?.startsWith(key) == true) draftSpec.dayKey else null,
                    lastYearTodayOnly = false
                )
                showMonthPicker = false
            }
        )
    }

    if (showDayPicker) {
        DateKeyPickerSheet(
            title = "Select Day",
            options = dayCounts,
            activeKey = draftSpec.dayKey,
            onDismiss = { showDayPicker = false },
            onSelect = { key ->
                draftSpec = draftSpec.copy(
                    dayKey = key,
                    monthKey = key?.take(7) ?: draftSpec.monthKey,
                    lastYearTodayOnly = false
                )
                showDayPicker = false
            }
        )
    }
}

@Composable
private fun FilterSectionLabel(text: String) {
    val colors = LocalAppColors.current
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge.copy(
            color = colors.textSecondary,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp
        ),
        modifier = Modifier.padding(horizontal = 4.dp)
    )
}

@Composable
private fun FeaturedFilterBentoCard(
    title: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accentColor: Color,
    isSelected: Boolean,
    cardFill: Color,
    cardBorder: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(20.dp)
    val activeBorder = if (isSelected) accentColor else cardBorder
    val activeBg = if (isSelected) accentColor.copy(alpha = 0.16f) else cardFill

    Column(
        modifier = modifier
            .clip(shape)
            .background(activeBg)
            .border(if (isSelected) 1.5.dp else 1.dp, activeBorder, shape)
            .clickable { onClick() }
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(accentColor.copy(alpha = 0.16f))
                .border(1.dp, accentColor.copy(alpha = 0.35f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = accentColor,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(
                    color = colors.textSecondary,
                    fontFeatureSettings = "tnum"
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ClearableDateFilterCard(
    label: String,
    activeValue: String?,
    placeholder: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    cardFill: Color,
    cardBorder: Color,
    accentColor: Color,
    onCardClick: () -> Unit,
    onClearClick: () -> Unit
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(18.dp)
    val isActive = activeValue != null

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cardFill)
            .border(1.dp, if (isActive) accentColor.copy(alpha = 0.65f) else cardBorder, shape)
            .clickable { onCardClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (isActive) accentColor else colors.textSecondary,
                modifier = Modifier.size(19.dp)
            )
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(color = colors.textSecondary)
                )
                Text(
                    text = activeValue ?: placeholder,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = if (isActive) colors.textPrimary else colors.textSecondary,
                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                        fontFeatureSettings = "tnum"
                    )
                )
            }
        }

        if (isActive) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(colors.textSecondary.copy(alpha = 0.14f))
                    .clickable { onClearClick() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Clear $label",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@Composable
private fun FolderPreviewFilterCard(
    group: SwipeFolderPreviewGroup,
    isSelected: Boolean,
    cardFill: Color,
    cardBorder: Color,
    accentColor: Color,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(20.dp)
    val borderColor = if (isSelected) accentColor else cardBorder

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(cardFill)
            .border(if (isSelected) 1.5.dp else 1.dp, borderColor, shape)
            .clickable { onClick() }
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${group.title} (${group.matchedCount}/${group.totalCount})",
                style = MaterialTheme.typography.titleSmall.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum"
                )
            )
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) accentColor else Color.Transparent)
                    .border(1.5.dp, if (isSelected) accentColor else colors.textSecondary.copy(alpha = 0.4f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = "Selected",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        if (group.previewItems.isNotEmpty()) {
            val overflow = (group.matchedCount - group.previewItems.size).coerceAtLeast(0)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val visibleThumbs = group.previewItems.take(6)
                visibleThumbs.forEachIndexed { idx, thumbItem ->
                    val isLastOverflowSlot = idx == visibleThumbs.lastIndex && overflow > 0
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.Black.copy(alpha = 0.25f))
                    ) {
                        val req = remember(thumbItem.id) {
                            ImageRequest.Builder(context)
                                .data(
                                    PersistentThumbModel(
                                        id = thumbItem.id,
                                        uri = thumbItem.uri,
                                        filePath = thumbItem.filePath,
                                        isHidden = thumbItem.isHidden,
                                        vaultFilePath = thumbItem.vaultFilePath,
                                        thumbnailPath = thumbItem.thumbnailPath
                                    )
                                )
                                .size(180)
                                .crossfade(false)
                                .build()
                        }
                        AsyncImage(
                            model = req,
                            imageLoader = AppImageLoader.get(context),
                            contentDescription = thumbItem.filename,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (isLastOverflowSlot) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.62f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "+$overflow",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                        }
                    }
                }
                if (visibleThumbs.size < 6) {
                    repeat(6 - visibleThumbs.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateKeyPickerSheet(
    title: String,
    options: List<Pair<String, Int>>,
    activeKey: String?,
    onDismiss: () -> Unit,
    onSelect: (String?) -> Unit
) {
    val colors = LocalAppColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (colors.isDark) Color(0xF50B0B0E) else Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (activeKey == null) colors.textPrimary.copy(alpha = 0.12f) else colors.cardFill)
                            .clickable { onSelect(null) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "All",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = colors.textPrimary,
                                fontWeight = if (activeKey == null) FontWeight.Bold else FontWeight.Medium
                            )
                        )
                    }
                }
                items(options) { (key, count) ->
                    val selected = activeKey == key
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) colors.textPrimary.copy(alpha = 0.14f) else colors.cardFill)
                            .clickable { onSelect(key) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = key,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = colors.textPrimary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                fontFeatureSettings = "tnum"
                            )
                        )
                        Text(
                            text = "$count items",
                            style = MaterialTheme.typography.labelMedium.copy(color = colors.textSecondary)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
