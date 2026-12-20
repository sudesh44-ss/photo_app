package com.example.photo.ui.screens.search

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.search.QueryRefinement
import com.example.photo.engine.search.SearchMatch
import com.example.photo.model.CategoryItem
import com.example.photo.model.CollectionItem
import com.example.photo.model.DatePreset
import com.example.photo.model.FilterCriteria
import com.example.photo.model.ImageTypeFilter
import com.example.photo.model.ScreenshotItem
import com.example.photo.model.SortOrder
import com.example.photo.ui.components.EmptyState
import com.example.photo.ui.components.FilterSheet
import com.example.photo.ui.components.GlassPill
import com.example.photo.ui.components.SearchBarComponent
import com.example.photo.ui.components.ScreenshotGrid
import com.example.photo.ui.components.ScreenshotGridItem
import com.example.photo.ui.components.SortSheet
import com.example.photo.ui.theme.AmoledBackground
import com.example.photo.data.PersonCluster
import com.example.photo.ui.screens.collections.PersonCircularAvatar
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.GlassBorder
import com.example.photo.ui.theme.GlassCardFill
import com.example.photo.ui.theme.GlassSurfaceElevated
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.ui.theme.TextMuted
import com.example.photo.ui.theme.TextPrimary
import com.example.photo.ui.theme.TextSecondary

/**
 * AMOLED Liquid Glass Smart Search Screen:
 * - Header & Capsule Search Bar with filter toggle and sort controls
 * - Discovered Topics (FlowRow chips): styled as CircleShape glass pills with Color(0x0DFFFFFF) fill, 1.dp border, 12.sp #FFFFFF text
 * - Recent Searches with glass chips
 * - Explainable search results with glass cards
 * - Anti-overlap contentPadding: bottom = 96.dp
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: (String) -> Unit = onQueryChange,
    results: List<ScreenshotItem>,
    searchMatches: List<SearchMatch> = emptyList(),
    queryRefinements: List<QueryRefinement> = emptyList(),
    searchHistory: List<String>,
    onClearHistory: () -> Unit,
    onRemoveHistoryItem: ((String) -> Unit)? = null,
    categories: List<CategoryItem>,
    collections: List<CollectionItem>,
    availableTags: List<String> = emptyList(),
    filterCriteria: FilterCriteria,
    onApplyFilter: (FilterCriteria) -> Unit,
    onClearAllFilters: () -> Unit = { onApplyFilter(FilterCriteria()) },
    onRemoveCategoryFilter: () -> Unit = { onApplyFilter(filterCriteria.copy(categoryId = null)) },
    onRemoveCollectionFilter: () -> Unit = { onApplyFilter(filterCriteria.copy(collectionId = null)) },
    onRemoveFavoriteFilter: () -> Unit = { onApplyFilter(filterCriteria.copy(onlyFavorites = false)) },
    onRemoveDateFilter: () -> Unit = { onApplyFilter(filterCriteria.copy(startDate = null, endDate = null, datePreset = DatePreset.ALL)) },
    onRemoveImageTypeFilter: () -> Unit = { onApplyFilter(filterCriteria.copy(imageType = ImageTypeFilter.ALL, contentType = null)) },
    onRemoveTagFilter: () -> Unit = { onApplyFilter(filterCriteria.copy(tag = null)) },
    sortOrder: SortOrder,
    onSelectSort: (SortOrder) -> Unit,
    isSearching: Boolean = false,
    searchProgress: Int = 0,
    columns: Int = 3,
    matchingPeople: List<PersonCluster> = emptyList(),
    onPersonClick: ((PersonCluster) -> Unit)? = null,
    onScreenshotClick: (ScreenshotItem) -> Unit,
    onScreenshotWithContextClick: ((ScreenshotItem, List<ScreenshotItem>) -> Unit)? = null,
    autoFocusTrigger: Long = 0L,
    isSearchTabActive: Boolean = true,
    modifier: Modifier = Modifier
) {
    var showFilterSheet by remember { mutableStateOf(false) }
    var showSortSheet by remember { mutableStateOf(false) }
    var isGridView by remember { mutableStateOf(true) }
    var isSearchFocused by remember { mutableStateOf(false) }

    val searchFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val resultsGridState = rememberLazyGridState()
    val resultsListState = rememberLazyListState()
    var lastHandledFocusTrigger by remember { mutableStateOf(0L) }

    LaunchedEffect(autoFocusTrigger, isSearchTabActive) {
        if (autoFocusTrigger > 0L &&
            isSearchTabActive &&
            autoFocusTrigger != lastHandledFocusTrigger
        ) {
            lastHandledFocusTrigger = autoFocusTrigger
            withFrameNanos { }
            runCatching {
                searchFocusRequester.requestFocus()
                keyboardController?.show()
            }
        }
    }

    LaunchedEffect(resultsGridState.isScrollInProgress, resultsListState.isScrollInProgress) {
        if (isSearchFocused && (resultsGridState.isScrollInProgress || resultsListState.isScrollInProgress)) {
            focusManager.clearFocus()
            keyboardController?.hide()
        }
    }

    // Strictly cap discovered topics to at most 4 items, sorted by highest item count / relevance
    val discoverableTopics = remember(categories) {
        categories
            .filter { it.imageCount > 0 && !it.isHidden }
            .sortedByDescending { it.imageCount }
            .map { it.name }
            .take(4)
    }

    // Active live suggestions capped strictly at maximum 10 items:
    // Prioritize matching entries from user's last 10 searches -> matching topics -> matching OCR tags
    val activeSuggestions = remember(query, searchHistory, categories, availableTags) {
        if (query.isBlank()) {
            emptyList()
        } else {
            val q = query.trim()
            val matchingRecent = searchHistory.take(10)
                .filter { it.contains(q, ignoreCase = true) }
            val matchingTopics = categories
                .filter { !it.isHidden && it.imageCount > 0 && it.name.contains(q, ignoreCase = true) }
                .sortedByDescending { it.imageCount }
                .map { it.name }
            val matchingTags = availableTags
                .filter { it.contains(q, ignoreCase = true) }
                .map { if (it.startsWith("#")) it else "#$it" }

            (matchingRecent + matchingTopics + matchingTags)
                .distinctBy { it.lowercase() }
                .take(10)
        }
    }

    val matchExplanationMap = remember(searchMatches) {
        searchMatches.associate { match ->
            match.image.id to (match.matchReasons.firstOrNull() ?: match.matchedField)
        }
    }

    val colors = LocalAppColors.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        // Search Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.lg, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Smart Search",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Search OCR, concepts, categories, and tags",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        color = colors.textSecondary
                    )
                )
            }

            if ((query.isNotEmpty() || filterCriteria.isActive) && results.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { showSortSheet = true }) {
                        Icon(
                            imageVector = AppIcons.Sort,
                            contentDescription = "Sort",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(onClick = { isGridView = !isGridView }) {
                        Icon(
                            imageVector = if (isGridView) AppIcons.ListView else AppIcons.GridView,
                            contentDescription = "Toggle Grid/List View",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // Search Input Field
        SearchBarComponent(
            query = query,
            onQueryChange = onQueryChange,
            onSearch = onSubmitSearch,
            isFilterActive = filterCriteria.isActive,
            onFilterClick = { showFilterSheet = true },
            onFocusChanged = { isSearchFocused = it },
            focusRequester = searchFocusRequester,
            isSearchFocused = isSearchFocused,
            modifier = Modifier.padding(horizontal = AppSpacing.lg, vertical = 4.dp)
        )

        // Active Filters Bar
        if (filterCriteria.isActive) {
            ActiveFiltersBar(
                filterCriteria = filterCriteria,
                categories = categories,
                collections = collections,
                onRemoveCategory = onRemoveCategoryFilter,
                onRemoveCollection = onRemoveCollectionFilter,
                onRemoveFavorite = onRemoveFavoriteFilter,
                onRemoveDate = onRemoveDateFilter,
                onRemoveImageType = onRemoveImageTypeFilter,
                onRemoveTag = onRemoveTagFilter,
                onClearAll = onClearAllFilters,
                modifier = Modifier.padding(horizontal = AppSpacing.lg, vertical = 4.dp)
            )
        }

        // Active Search Suggestions Bar (strictly max 10 suggestions: prioritized recent searches -> topics/tags)
        if (query.isNotBlank() && activeSuggestions.isNotEmpty()) {
            ActiveSuggestionsBar(
                suggestions = activeSuggestions,
                recentSearches = searchHistory.take(10),
                onSelectSuggestion = { suggestion ->
                    val cleanText = suggestion.removePrefix("#")
                    onSubmitSearch(cleanText)
                },
                modifier = Modifier.padding(horizontal = AppSpacing.lg, vertical = 4.dp)
            )
        }

        // Query Refinement Suggestions
        if (query.isNotBlank() && queryRefinements.isNotEmpty()) {
            QueryRefinementsBar(
                refinements = queryRefinements,
                onSelectRefinement = { refinement ->
                    if (refinement.categoryId != null) {
                        onApplyFilter(filterCriteria.copy(categoryId = refinement.categoryId))
                    } else {
                        onSubmitSearch(refinement.queryText)
                    }
                },
                modifier = Modifier.padding(horizontal = AppSpacing.lg, vertical = 4.dp)
            )
        }

        // Matching Named People Row
        if (query.isNotBlank() && matchingPeople.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = AppSpacing.lg, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(matchingPeople, key = { it.personId }) { person ->
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.cardFill)
                            .border(1.dp, colors.border, CircleShape)
                            .clickable { onPersonClick?.invoke(person) }
                            .padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PersonCircularAvatar(
                            avatarPath = person.effectiveAvatarPath,
                            fallbackItem = person.coverItem,
                            sizeDp = 30
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${person.displayName} (${person.count})",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Empty Search State (Show Search History & Discoverable Topics)
        if (query.isBlank() && !filterCriteria.isActive) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = AppSpacing.lg,
                    end = AppSpacing.lg,
                    top = AppSpacing.sm,
                    bottom = AppSpacing.bottomScrollPadding
                )
            ) {
                // Recent Searches
                if (searchHistory.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = AppIcons.History,
                                    contentDescription = null,
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Recent Searches",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary
                                    )
                                )
                            }
                            IconButton(onClick = onClearHistory) {
                                Icon(
                                    imageVector = AppIcons.Close,
                                    contentDescription = "Clear search history",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            searchHistory.take(10).forEach { historyQuery ->
                                RecentSearchChip(
                                    text = historyQuery,
                                    isSelected = query.equals(historyQuery, ignoreCase = true),
                                    onClick = { onSubmitSearch(historyQuery) },
                                    onRemove = if (onRemoveHistoryItem != null) {
                                        { onRemoveHistoryItem(historyQuery) }
                                    } else null
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(AppSpacing.xl))
                    }
                }

                // Discovered Topics (CircleShape glass pills with neutral frosted fill, 1.dp border)
                if (discoverableTopics.isNotEmpty()) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = AppIcons.Tag,
                                contentDescription = null,
                                tint = colors.textPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "# Discovered Topics",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                )
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            discoverableTopics.forEach { topic ->
                                GlassPill(
                                    text = topic,
                                    isSelected = query.equals(topic, ignoreCase = true),
                                    onClick = { onSubmitSearch(topic) }
                                )
                            }
                        }
                    }
                } else if (searchHistory.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = AppSpacing.xxxl),
                            contentAlignment = Alignment.Center
                        ) {
                            EmptyState(
                                icon = AppIcons.Search,
                                title = "Search Your Screenshots",
                                description = "Type keywords, text from screenshots, or topics to instantly find matches."
                            )
                        }
                    }
                }
            }
        } else {
            val contentState = when {
                isSearching && query.isNotBlank() -> SearchContentDisplayState.LOADING
                results.isEmpty() -> SearchContentDisplayState.EMPTY
                else -> SearchContentDisplayState.RESULTS
            }

            AnimatedContent(
                targetState = contentState,
                transitionSpec = {
                    fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                },
                label = "SearchContentTransition",
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) { state ->
                when (state) {
                    SearchContentDisplayState.LOADING -> {
                        SearchSkeletonLoadingContent(
                            query = query.trim(),
                            searchProgress = searchProgress,
                            columns = columns
                        )
                    }

                    SearchContentDisplayState.EMPTY -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            EmptyState(
                                icon = AppIcons.Search,
                                title = "No results found",
                                description = if (query.isNotBlank()) "No screenshots matched \"$query\" with the active filters." else "No screenshots matched the active filters.",
                                actionLabel = if (filterCriteria.isActive) "Reset Filters" else null,
                                onActionClick = {
                                    if (filterCriteria.isActive) onClearAllFilters()
                                }
                            )
                        }
                    }

                    SearchContentDisplayState.RESULTS -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = AppSpacing.lg, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (query.isNotBlank()) {
                                        val trimmed = query.trim()
                                        val unit = if (results.size == 1) "result" else "results"
                                        "${results.size} $unit for \"$trimmed\""
                                    } else {
                                        val unit = if (results.size == 1) "result" else "results"
                                        "${results.size} $unit"
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = colors.textSecondary,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Sorted by: ${sortOrder.displayName}",
                                    style = MaterialTheme.typography.labelSmall.copy(color = colors.textPrimary)
                                )
                            }

                            if (isGridView) {
                                ScreenshotGrid(
                                    items = results,
                                    columns = columns,
                                    gridState = resultsGridState,
                                    onItemClick = { item ->
                                        if (onScreenshotWithContextClick != null) {
                                            onScreenshotWithContextClick(item, results)
                                        } else {
                                            onScreenshotClick(item)
                                        }
                                    },
                                    contentPadding = PaddingValues(
                                        start = AppSpacing.sm,
                                        end = AppSpacing.sm,
                                        top = AppSpacing.xs,
                                        bottom = AppSpacing.bottomScrollPadding
                                    )
                                )
                            } else {
                                LazyColumn(
                                    state = resultsListState,
                                    contentPadding = PaddingValues(
                                        start = AppSpacing.lg,
                                        end = AppSpacing.lg,
                                        top = AppSpacing.xs,
                                        bottom = AppSpacing.bottomScrollPadding
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(AppSpacing.cardGap)
                                ) {
                                    items(results, key = { it.id }) { item ->
                                        SearchResultListItem(
                                            item = item,
                                            query = query,
                                            matchExplanation = matchExplanationMap[item.id],
                                            onClick = {
                                                if (onScreenshotWithContextClick != null) {
                                                    onScreenshotWithContextClick(item, results)
                                                } else {
                                                    onScreenshotClick(item)
                                                }
                                            },
                                            modifier = Modifier.animateItem()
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

    if (colors.isDark) {
        com.example.photo.ui.components.GeminiBottomAuroraWash(
            isFocused = isSearchFocused,
            isDark = true,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
    }

    // Filter Modal Sheet
    if (showFilterSheet) {
        FilterSheet(
            currentFilter = filterCriteria,
            availableCategories = categories,
            availableCollections = collections,
            availableTags = availableTags,
            onApplyFilter = onApplyFilter,
            onDismiss = { showFilterSheet = false }
        )
    }

    // Sort Order Sheet
    if (showSortSheet) {
        SortSheet(
            currentSort = sortOrder,
            onSelectSort = onSelectSort,
            onDismiss = { showSortSheet = false }
        )
    }
}

@Composable
private fun ActiveFiltersBar(
    filterCriteria: FilterCriteria,
    categories: List<CategoryItem>,
    collections: List<CollectionItem>,
    onRemoveCategory: () -> Unit,
    onRemoveCollection: () -> Unit,
    onRemoveFavorite: () -> Unit,
    onRemoveDate: () -> Unit,
    onRemoveImageType: () -> Unit,
    onRemoveTag: () -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val categoryMap = remember(categories) { categories.associateBy { it.id } }
    val collectionMap = remember(collections) { collections.associateBy { it.id } }
    val colors = LocalAppColors.current

    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "Active:",
            style = MaterialTheme.typography.labelSmall.copy(color = colors.textSecondary)
        )

        if (filterCriteria.onlyFavorites) {
            ActiveFilterPill(label = "Favorites", onRemove = onRemoveFavorite)
        }

        if (filterCriteria.categoryId != null) {
            val name = categoryMap[filterCriteria.categoryId]?.name ?: filterCriteria.categoryId
            ActiveFilterPill(label = "Cat: $name", onRemove = onRemoveCategory)
        }

        if (filterCriteria.collectionId != null) {
            val name = collectionMap[filterCriteria.collectionId]?.name ?: filterCriteria.collectionId
            ActiveFilterPill(label = "Col: $name", onRemove = onRemoveCollection)
        }

        if (filterCriteria.datePreset != DatePreset.ALL) {
            ActiveFilterPill(label = filterCriteria.datePreset.displayName, onRemove = onRemoveDate)
        }

        if (filterCriteria.imageType != ImageTypeFilter.ALL) {
            ActiveFilterPill(label = filterCriteria.imageType.displayName, onRemove = onRemoveImageType)
        }

        if (filterCriteria.tag != null) {
            ActiveFilterPill(label = "#${filterCriteria.tag}", onRemove = onRemoveTag)
        }

        TextButton(onClick = onClearAll) {
            Text(
                text = "Clear All",
                style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFFF87171))
            )
        }
    }
}

@Composable
private fun ActiveFilterPill(
    label: String,
    onRemove: () -> Unit
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(colors.surfaceElevated)
            .border(1.dp, colors.border, CircleShape)
            .clickable(onClick = onRemove)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                color = colors.textPrimary
            )
        )
        Spacer(modifier = Modifier.width(4.dp))
        Icon(
            imageVector = AppIcons.Close,
            contentDescription = "Remove",
            tint = colors.textPrimary,
            modifier = Modifier.size(12.dp)
        )
    }
}

@Composable
private fun QueryRefinementsBar(
    refinements: List<QueryRefinement>,
    onSelectRefinement: (QueryRefinement) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = AppIcons.IntelligenceClassification,
            contentDescription = null,
            tint = colors.textPrimary,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = "Refine:",
            style = MaterialTheme.typography.labelSmall.copy(color = colors.textSecondary)
        )

        refinements.forEach { refinement ->
            GlassPill(
                text = refinement.label,
                onClick = { onSelectRefinement(refinement) }
            )
        }
    }
}

@Composable
private fun ActiveSuggestionsBar(
    suggestions: List<String>,
    recentSearches: List<String>,
    onSelectSuggestion: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = AppIcons.Search,
            contentDescription = null,
            tint = colors.textPrimary,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = "Suggestions:",
            style = MaterialTheme.typography.labelSmall.copy(color = colors.textSecondary)
        )

        suggestions.forEach { suggestion ->
            val isRecent = recentSearches.any { it.equals(suggestion, ignoreCase = true) }
            val isTag = suggestion.startsWith("#")
            val icon = if (isRecent) AppIcons.History else (if (isTag) AppIcons.Tag else null)
            GlassPill(
                text = suggestion,
                leadingIcon = icon,
                onClick = { onSelectSuggestion(suggestion) }
            )
        }
    }
}

@Composable
private fun RecentSearchChip(
    text: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    onRemove: (() -> Unit)? = null
) {
    val colors = LocalAppColors.current
    val bg = if (isSelected) {
        if (!colors.isDark) Color(0xFF0A0A0A) else Color(0xFFFFFFFF)
    } else {
        if (!colors.isDark) Color(0x0A000000) else colors.cardFill
    }
    val contentColor = if (isSelected) {
        if (!colors.isDark) Color(0xFFFFFFFF) else Color(0xFF0A0A0A)
    } else {
        if (!colors.isDark) Color(0xFF0A0A0A) else colors.textPrimary
    }
    val border = if (isSelected) {
        if (!colors.isDark) Color(0xFF0A0A0A) else Color(0xFFFFFFFF)
    } else {
        if (!colors.isDark) Color(0x1F000000) else colors.border
    }

    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, border, CircleShape)
            .clickable(onClick = onClick)
            .padding(start = 12.dp, top = 7.dp, end = if (onRemove != null) 6.dp else 12.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = AppIcons.History,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(13.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                color = contentColor
            )
        )
        if (onRemove != null) {
            Spacer(modifier = Modifier.width(4.dp))
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .clickable { onRemove() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppIcons.Close,
                    contentDescription = "Remove search",
                    tint = contentColor.copy(alpha = 0.7f),
                    modifier = Modifier.size(11.dp)
                )
            }
        }
    }
}

@Composable
private fun SearchResultListItem(
    item: ScreenshotItem,
    query: String,
    matchExplanation: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(AppRadii.cardLarge)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.cardFillBrush)
            .border(1.dp, colors.cardBorderBrush, shape)
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, colors.border, RoundedCornerShape(14.dp))
            ) {
                ScreenshotGridItem(
                    item = item,
                    isSelected = false,
                    isSelectionMode = false,
                    onClick = onClick,
                    onLongClick = {}
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.aiTitle ?: item.filename,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (item.ocrText != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = item.ocrText,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.sp,
                            color = colors.textSecondary
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!matchExplanation.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.surfaceElevated)
                            .border(1.dp, colors.border, CircleShape)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = matchExplanation,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                color = colors.textPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.formattedSize,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            color = colors.textMuted
                        )
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = item.resolutionString,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            color = colors.textMuted
                        )
                    )
                }
            }
        }
    }
}

private enum class SearchContentDisplayState {
    LOADING,
    EMPTY,
    RESULTS
}

@Composable
private fun SearchSkeletonLoadingContent(
    query: String,
    searchProgress: Int,
    columns: Int
) {
    val colors = LocalAppColors.current
    val sessionCopy = remember(query) { SearchCopyPool.generateSessionCopy() }
    var monotonicProgress by remember(query) { mutableIntStateOf(0) }
    val rawClamped = searchProgress.coerceIn(0, 100)
    if (rawClamped > monotonicProgress) {
        monotonicProgress = rawClamped
    }
    val clampedProgress = monotonicProgress
    val activeStageCopy = remember(clampedProgress, sessionCopy) {
        SearchCopyPool.getForProgress(clampedProgress, sessionCopy)
    }
    val animatedProgress by animateFloatAsState(
        targetValue = clampedProgress / 100f,
        animationSpec = tween(durationMillis = 160),
        label = "searchProgressAnim"
    )

    val shimmerTransition = rememberInfiniteTransition(label = "searchSkeletonShimmer")
    val shimmerPhase by shimmerTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerSweep"
    )

    val baseTileColor = if (colors.isDark) Color(0x14FFFFFF) else Color(0x12000000)
    val highlightColor = if (colors.isDark) Color(0x28FFFFFF) else Color(0x22000000)
    val borderTopColor = if (colors.isDark) Color(0x2EFFFFFF) else Color(0x1F000000)
    val borderBottomColor = if (colors.isDark) Color(0x0DFFFFFF) else Color(0x0A000000)

    val sweepOffset = -300f + shimmerPhase * 900f
    val shimmerBrush = Brush.linearGradient(
        colors = listOf(baseTileColor, highlightColor, baseTileColor),
        start = Offset(sweepOffset, sweepOffset * 0.5f),
        end = Offset(sweepOffset + 320f, (sweepOffset + 320f) * 0.5f)
    )
    val specularBorderBrush = Brush.verticalGradient(
        colors = listOf(borderTopColor, borderBottomColor)
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = AppSpacing.lg, vertical = 6.dp)
    ) {
        // Frosted Liquid Glass Live Percentage Status Pill
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(AppRadii.card))
                .background(colors.cardFillBrush)
                .border(1.dp, colors.cardBorderBrush, RoundedCornerShape(AppRadii.card))
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnimatedContent(
                    targetState = activeStageCopy,
                    transitionSpec = {
                        (fadeIn(tween(260)) + slideInVertically(tween(260)) { it / 3 })
                            .togetherWith(fadeOut(tween(200)) + slideOutVertically(tween(200)) { -it / 3 })
                    },
                    label = "searchStageCopyTransition",
                    modifier = Modifier.weight(1f)
                ) { stageCopy ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stageCopy.mainLine,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.textPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stageCopy.subLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                color = colors.textSecondary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "$clampedProgress%",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                        color = colors.textPrimary
                    )
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { animatedProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(CircleShape),
                color = colors.textPrimary.copy(alpha = 0.85f),
                trackColor = if (colors.isDark) Color(0x1FFFFFFF) else Color(0x14000000),
                strokeCap = StrokeCap.Round
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Neutral Frosted Liquid Glass 3-Column Skeleton Grid (12 tiles)
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns.coerceIn(2, 4)),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            userScrollEnabled = false,
            contentPadding = PaddingValues(bottom = AppSpacing.bottomScrollPadding),
            modifier = Modifier.fillMaxSize()
        ) {
            items(12) {
                val tileShape = RoundedCornerShape(14.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(tileShape)
                        .background(shimmerBrush)
                        .border(1.dp, specularBorderBrush, tileShape)
                )
            }
        }
    }
}
