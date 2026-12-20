package com.example.photo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.intelligence.OcrTagCleaner
import com.example.photo.model.CategoryItem
import com.example.photo.model.CollectionItem
import com.example.photo.model.DatePreset
import com.example.photo.model.FilterCriteria
import com.example.photo.model.FolderSortOrder
import com.example.photo.model.ImageTypeFilter
import com.example.photo.model.SortOrder
import com.example.photo.ui.theme.AmoledBackground
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.DividerSubtle
import com.example.photo.ui.theme.GlassBorder
import com.example.photo.ui.theme.GlassCardFill
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.ui.theme.TextMuted
import com.example.photo.ui.theme.TextSecondary

/**
 * AMOLED Liquid Glass Filter Modal Bottom Sheet.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FilterSheet(
    currentFilter: FilterCriteria,
    availableCategories: List<CategoryItem>,
    availableCollections: List<CollectionItem>,
    availableTags: List<String> = emptyList(),
    onApplyFilter: (FilterCriteria) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedCategoryId by remember { mutableStateOf(currentFilter.categoryId) }
    var selectedCollectionId by remember { mutableStateOf(currentFilter.collectionId) }
    var onlyFavorites by remember { mutableStateOf(currentFilter.onlyFavorites) }
    var selectedDatePreset by remember { mutableStateOf(currentFilter.datePreset) }
    var selectedImageType by remember { mutableStateOf(currentFilter.imageType) }
    var selectedTag by remember { mutableStateOf(currentFilter.tag) }

    val colors = LocalAppColors.current
    val sheetBg = if (!colors.isDark) Color(0xFFFFFFFF) else Color(0xFF14141A).copy(alpha = 0.97f)
    val sheetScrim = if (!colors.isDark) Color.Black.copy(alpha = 0.45f) else Color.Black.copy(alpha = 0.68f)
    val sheetTopRim = if (!colors.isDark) Color(0x14000000) else Color.White.copy(alpha = 0.16f)
    val sheetTitleColor = if (!colors.isDark) Color(0xFF0A0A0A) else Color(0xFFF4F4F6)
    val sectionLabelColor = if (!colors.isDark) Color(0xFF4B5563) else Color(0xFFA1A1AA)
    val cleanDisplayTags = remember(availableTags) {
        OcrTagCleaner.sanitizeTags(availableTags, limit = 15)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = sheetBg,
        scrimColor = sheetScrim,
        dragHandle = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(sheetTopRim)
                )
                BottomSheetDefaults.DragHandle(
                    color = if (!colors.isDark) Color(0x26000000) else Color.White.copy(alpha = 0.24f)
                )
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm)
                .verticalScroll(rememberScrollState())
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Filter Screenshots",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = sheetTitleColor
                    )
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = AppIcons.Close,
                        contentDescription = "Close",
                        tint = sheetTitleColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.md))

            // 1. Date Range Presets
            Text(
                text = "Time Period",
                style = MaterialTheme.typography.labelLarge.copy(color = sectionLabelColor)
            )
            Spacer(modifier = Modifier.height(AppSpacing.xs))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DatePreset.values().forEach { preset ->
                    val isSelected = selectedDatePreset == preset
                    GlassFilterChip(
                        selected = isSelected,
                        label = preset.displayName,
                        onClick = { selectedDatePreset = preset }
                    )
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.lg))

            // 2. Image Types
            Text(
                text = "Image Type",
                style = MaterialTheme.typography.labelLarge.copy(color = sectionLabelColor)
            )
            Spacer(modifier = Modifier.height(AppSpacing.xs))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ImageTypeFilter.values().forEach { type ->
                    val isSelected = selectedImageType == type
                    GlassFilterChip(
                        selected = isSelected,
                        label = type.displayName,
                        onClick = { selectedImageType = type }
                    )
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.lg))

            // 3. Favorites & Attributes
            Text(
                text = "Attributes",
                style = MaterialTheme.typography.labelLarge.copy(color = sectionLabelColor)
            )
            Spacer(modifier = Modifier.height(AppSpacing.xs))
            GlassFilterChip(
                selected = onlyFavorites,
                label = "Favorites Only",
                onClick = { onlyFavorites = !onlyFavorites }
            )

            // 4. Dynamic Categories
            if (availableCategories.isNotEmpty()) {
                Spacer(modifier = Modifier.height(AppSpacing.lg))
                Text(
                    text = "Categories",
                    style = MaterialTheme.typography.labelLarge.copy(color = sectionLabelColor)
                )
                Spacer(modifier = Modifier.height(AppSpacing.xs))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    availableCategories.forEach { category ->
                        val isSelected = selectedCategoryId == category.id
                        GlassFilterChip(
                            selected = isSelected,
                            label = category.name,
                            onClick = {
                                selectedCategoryId = if (isSelected) null else category.id
                            }
                        )
                    }
                }
            }

            // 5. Collections
            if (availableCollections.isNotEmpty()) {
                Spacer(modifier = Modifier.height(AppSpacing.lg))
                Text(
                    text = "Collections",
                    style = MaterialTheme.typography.labelLarge.copy(color = sectionLabelColor)
                )
                Spacer(modifier = Modifier.height(AppSpacing.xs))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    availableCollections.forEach { collection ->
                        val isSelected = selectedCollectionId == collection.id
                        GlassFilterChip(
                            selected = isSelected,
                            label = collection.name,
                            onClick = {
                                selectedCollectionId = if (isSelected) null else collection.id
                            }
                        )
                    }
                }
            }

            // 6. Clean Semantic Tags (OCR noise filtered out)
            if (cleanDisplayTags.isNotEmpty()) {
                Spacer(modifier = Modifier.height(AppSpacing.lg))
                Text(
                    text = "Tags",
                    style = MaterialTheme.typography.labelLarge.copy(color = sectionLabelColor)
                )
                Spacer(modifier = Modifier.height(AppSpacing.xs))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    cleanDisplayTags.forEach { tag ->
                        val isSelected = selectedTag == tag
                        GlassFilterChip(
                            selected = isSelected,
                            label = "#$tag",
                            onClick = {
                                selectedTag = if (isSelected) null else tag
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.xl))

            // Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                GlassSecondaryButton(
                    text = "Reset",
                    onClick = {
                        selectedCategoryId = null
                        selectedCollectionId = null
                        onlyFavorites = false
                        selectedDatePreset = DatePreset.ALL
                        selectedImageType = ImageTypeFilter.ALL
                        selectedTag = null
                    }
                )
                Spacer(modifier = Modifier.width(AppSpacing.md))
                GlassPrimaryButton(
                    text = "Apply Filters",
                    onClick = {
                        val now = System.currentTimeMillis()
                        val oneDayMs = 24L * 60 * 60 * 1000
                        val (start, end) = when (selectedDatePreset) {
                            DatePreset.ALL -> Pair(null, null)
                            DatePreset.LAST_7_DAYS -> Pair(now - 7 * oneDayMs, now)
                            DatePreset.LAST_30_DAYS -> Pair(now - 30 * oneDayMs, now)
                            DatePreset.LAST_90_DAYS -> Pair(now - 90 * oneDayMs, now)
                            DatePreset.CUSTOM -> Pair(currentFilter.startDate, currentFilter.endDate)
                        }

                        onApplyFilter(
                            currentFilter.copy(
                                categoryId = selectedCategoryId,
                                collectionId = selectedCollectionId,
                                onlyFavorites = onlyFavorites,
                                datePreset = selectedDatePreset,
                                startDate = start,
                                endDate = end,
                                imageType = selectedImageType,
                                tag = selectedTag
                            )
                        )
                        onDismiss()
                    }
                )
            }

            Spacer(modifier = Modifier.height(AppSpacing.xxl))
        }
    }
}

/**
 * AMOLED Liquid Glass Sort Order Modal Bottom Sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SortSheet(
    currentSort: SortOrder,
    onSelectSort: (SortOrder) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val colors = LocalAppColors.current
    val sheetBg = if (!colors.isDark) Color(0xFFFFFFFF) else Color(0xFF14141A).copy(alpha = 0.97f)
    val sheetScrim = if (!colors.isDark) Color.Black.copy(alpha = 0.45f) else Color.Black.copy(alpha = 0.68f)
    val sheetTopRim = if (!colors.isDark) Color(0x14000000) else Color.White.copy(alpha = 0.16f)
    val sheetTitleColor = if (!colors.isDark) Color(0xFF0A0A0A) else Color(0xFFF4F4F6)
    val unselectedOptionColor = if (!colors.isDark) Color(0xFF4B5563) else Color(0xFFA1A1AA)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = sheetBg,
        scrimColor = sheetScrim,
        dragHandle = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(sheetTopRim)
                )
                BottomSheetDefaults.DragHandle(
                    color = if (!colors.isDark) Color(0x26000000) else Color.White.copy(alpha = 0.24f)
                )
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Sort By",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = sheetTitleColor
                    )
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = AppIcons.Close,
                        contentDescription = "Close",
                        tint = sheetTitleColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.sm))

            SortOrder.values().forEach { order ->
                val isSelected = currentSort == order
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(AppRadii.sm))
                        .clickable {
                            onSelectSort(order)
                            onDismiss()
                        }
                        .padding(vertical = AppSpacing.md, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .border(1.dp, if (isSelected) sheetTitleColor else colors.border, CircleShape)
                            .background(if (isSelected) sheetTitleColor else Color.Transparent),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(if (!colors.isDark) Color(0xFFFFFFFF) else Color(0xFF14141A))
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(AppSpacing.md))
                    Text(
                        text = order.displayName,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            color = if (isSelected) sheetTitleColor else unselectedOptionColor,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                        )
                    )
                }
                HorizontalDivider(color = colors.borderSubtle)
            }

            Spacer(modifier = Modifier.height(AppSpacing.xxl))
        }
    }
}

/**
 * AMOLED Liquid Glass Folder Sort Order Modal Bottom Sheet for Categories and Collections.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderSortSheet(
    title: String = "Sort Categories",
    currentSort: FolderSortOrder,
    onSelectSort: (FolderSortOrder) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = LocalAppColors.current
    val sheetBg = if (!colors.isDark) Color(0xFFFFFFFF) else Color(0xFF14141A).copy(alpha = 0.97f)
    val sheetScrim = if (!colors.isDark) Color.Black.copy(alpha = 0.45f) else Color.Black.copy(alpha = 0.68f)
    val sheetTopRim = if (!colors.isDark) Color(0x14000000) else Color.White.copy(alpha = 0.16f)
    val sheetTitleColor = if (!colors.isDark) Color(0xFF0A0A0A) else Color(0xFFF4F4F6)
    val unselectedOptionColor = if (!colors.isDark) Color(0xFF4B5563) else Color(0xFFA1A1AA)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = sheetBg,
        scrimColor = sheetScrim,
        dragHandle = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(sheetTopRim)
                )
                BottomSheetDefaults.DragHandle(
                    color = if (!colors.isDark) Color(0x26000000) else Color.White.copy(alpha = 0.24f)
                )
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = sheetTitleColor
                    )
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = AppIcons.Close,
                        contentDescription = "Close",
                        tint = sheetTitleColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.sm))

            FolderSortOrder.values().forEach { order ->
                val isSelected = currentSort == order
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(AppRadii.sm))
                        .clickable {
                            onSelectSort(order)
                            onDismiss()
                        }
                        .padding(vertical = AppSpacing.md, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .border(1.dp, if (isSelected) sheetTitleColor else colors.border, CircleShape)
                            .background(if (isSelected) sheetTitleColor else Color.Transparent),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(if (!colors.isDark) Color(0xFFFFFFFF) else Color(0xFF14141A))
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(AppSpacing.md))
                    Text(
                        text = order.displayName,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            color = if (isSelected) sheetTitleColor else unselectedOptionColor,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                        )
                    )
                }
                HorizontalDivider(color = colors.borderSubtle)
            }

            Spacer(modifier = Modifier.height(AppSpacing.xxl))
        }
    }
}

@Composable
private fun GlassFilterChip(
    selected: Boolean,
    label: String,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    val bg = if (selected) colors.primaryButtonFill else (if (!colors.isDark) Color(0x0A000000) else Color(0xFF22222B))
    val fg = if (selected) colors.primaryButtonContent else (if (!colors.isDark) Color(0xFF0A0A0A) else Color(0xFFF4F4F6))
    val border = if (selected) colors.primaryButtonFill else (if (!colors.isDark) Color(0x1F000000) else Color.White.copy(alpha = 0.14f))

    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, border, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selected) {
            Icon(
                imageVector = AppIcons.Check,
                contentDescription = null,
                tint = fg,
                modifier = Modifier
                    .size(13.dp)
                    .padding(end = 4.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 12.sp,
                color = fg,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            )
        )
    }
}
