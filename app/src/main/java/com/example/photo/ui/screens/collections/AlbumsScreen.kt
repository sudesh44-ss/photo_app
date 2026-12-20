package com.example.photo.ui.screens.collections

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Scale
import com.example.photo.model.CollectionItem
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.components.ConfirmationDialog
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.AppImageLoader
import com.example.photo.util.PersistentThumbModel
import com.example.photo.util.ThumbnailCacheManager

enum class AlbumFilterOption(val label: String) {
    ALL("All"),
    MY_ALBUMS("My Albums"),
    AUTO_ALBUMS("Auto Albums"),
    PINNED("Pinned"),
    GOOGLE_PHOTOS("Google Photos")
}

enum class AlbumSortOption(val label: String) {
    MOST_RECENT_PHOTO("Most recent photo"),
    TITLE_AZ("Album title (A–Z)"),
    LAST_MODIFIED("Last modified"),
    MOST_ITEMS("Item count (High to Low)")
}

data class AlbumDisplayEntry(
    val collection: CollectionItem,
    val itemsInAlbum: List<ScreenshotItem>,
    val coverItem: ScreenshotItem?,
    val latestPhotoDateAdded: Long,
    val effectiveCount: Int
)

/**
 * Pure filter/sort pipeline for [AlbumsScreen] enabling fast deterministic JVM tests.
 */
internal fun filterAndSortAlbums(
    collections: List<CollectionItem>,
    allActiveItems: List<ScreenshotItem>,
    filter: AlbumFilterOption,
    sortOption: AlbumSortOption,
    searchQuery: String
): List<AlbumDisplayEntry> {
    val nonHidden = collections.filter { !it.isHidden }
    val cleanQuery = searchQuery.trim().lowercase()

    val filteredCollections = nonHidden.filter { col ->
        val matchesFilter = when (filter) {
            AlbumFilterOption.ALL -> true
            AlbumFilterOption.MY_ALBUMS -> !col.isAuto || col.isSavedCollection || col.id == "col_saved"
            AlbumFilterOption.AUTO_ALBUMS -> col.isAuto && !col.isSavedCollection && col.id != "col_saved"
            AlbumFilterOption.PINNED -> col.isPinned
            AlbumFilterOption.GOOGLE_PHOTOS ->
                col.name.contains("Google Photos", ignoreCase = true) ||
                    col.description.contains("Google Photos", ignoreCase = true) ||
                    allActiveItems.any { item ->
                        col.id in item.collectionIds && (
                            item.tags.any { it.equals("Google Photos", ignoreCase = true) } ||
                                item.filePath.contains("Glimpse/GooglePhotos", ignoreCase = true) ||
                                item.originalRelativePath.orEmpty().contains("Glimpse/GooglePhotos", ignoreCase = true)
                            )
                    }
        }
        val matchesQuery = cleanQuery.isEmpty() ||
            col.name.lowercase().contains(cleanQuery) ||
            col.description.lowercase().contains(cleanQuery)
        matchesFilter && matchesQuery
    }

    val entries = filteredCollections.map { col ->
        val itemsInAlbum = when {
            col.isFavoriteCollection -> allActiveItems.filter { it.isFavorite }
            col.isTaggedCollection || col.id == "col_tagged" -> allActiveItems.filter { it.tags.isNotEmpty() }
            else -> allActiveItems.filter { col.id in it.collectionIds }
        }
        val sortedByNewest = itemsInAlbum.sortedByDescending { it.dateAdded }
        val explicitCover = col.coverScreenshotId?.let { covId -> itemsInAlbum.find { it.id == covId } }
        val coverItem = explicitCover ?: sortedByNewest.firstOrNull()
        val latestDate = sortedByNewest.firstOrNull()?.dateAdded ?: col.updatedAt
        val effectiveCount = if (itemsInAlbum.isNotEmpty()) itemsInAlbum.size else col.imageCount

        AlbumDisplayEntry(
            collection = col,
            itemsInAlbum = sortedByNewest,
            coverItem = coverItem,
            latestPhotoDateAdded = latestDate,
            effectiveCount = effectiveCount
        )
    }

    return when (sortOption) {
        AlbumSortOption.MOST_RECENT_PHOTO -> entries.sortedWith(
            compareByDescending<AlbumDisplayEntry> { it.collection.isPinned }
                .thenByDescending { it.latestPhotoDateAdded }
                .thenBy { it.collection.name.lowercase() }
        )
        AlbumSortOption.TITLE_AZ -> entries.sortedBy { it.collection.name.lowercase() }
        AlbumSortOption.LAST_MODIFIED -> entries.sortedWith(
            compareByDescending<AlbumDisplayEntry> { it.collection.updatedAt }
                .thenBy { it.collection.name.lowercase() }
        )
        AlbumSortOption.MOST_ITEMS -> entries.sortedWith(
            compareByDescending<AlbumDisplayEntry> { it.effectiveCount }
                .thenBy { it.collection.name.lowercase() }
        )
    }
}

/**
 * Dedicated Glimpse Albums Hub Screen in AMOLED #000000 + Frosted Liquid Glass aesthetic.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun AlbumsScreen(
    collections: List<CollectionItem>,
    allActiveItems: List<ScreenshotItem>,
    isGridView: Boolean,
    onToggleGridView: (Boolean) -> Unit,
    onAlbumClick: (CollectionItem) -> Unit,
    onCreateAlbum: (String) -> CollectionItem,
    onRenameAlbum: (String, String) -> Unit,
    onSetAlbumPinned: (String, Boolean) -> Unit,
    onSetAlbumCover: (String, Long?) -> Unit,
    onDeleteAlbum: (String) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    var activeFilter by remember { mutableStateOf(AlbumFilterOption.ALL) }
    var sortOption by remember { mutableStateOf(AlbumSortOption.MOST_RECENT_PHOTO) }
    var showSortMenu by remember { mutableStateOf(false) }
    var isSearchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    var showCreateDialog by remember { mutableStateOf(false) }
    var newAlbumName by remember { mutableStateOf("") }
    var contextMenuAlbum by remember { mutableStateOf<AlbumDisplayEntry?>(null) }
    var albumToRename by remember { mutableStateOf<CollectionItem?>(null) }
    var albumToPickCover by remember { mutableStateOf<AlbumDisplayEntry?>(null) }
    var albumToDelete by remember { mutableStateOf<CollectionItem?>(null) }

    val entries = remember(collections, allActiveItems, activeFilter, sortOption, searchQuery) {
        filterAndSortAlbums(
            collections = collections,
            allActiveItems = allActiveItems,
            filter = activeFilter,
            sortOption = sortOption,
            searchQuery = searchQuery
        )
    }

    val colors = LocalAppColors.current
    val isDark = colors.isDark
    val screenBg = if (!isDark) Color(0xFFF4F5F7) else colors.background
    val controlBg = if (!isDark) Color(0xFFFFFFFF) else Color(0xFF141416)
    val pillBg = if (!isDark) Color(0xFFFFFFFF) else Color(0xFF121215)
    val surfaceBg = if (!isDark) Color(0xFFFFFFFF) else Color(0xFF0E0E11)
    val subtleBg = if (!isDark) Color(0xFFF1F3F6) else Color(0xFF18191E)
    val controlBorder = if (!isDark) Color(0x1F000000) else Color(0x33FFFFFF)
    val chipBorder = if (!isDark) Color(0x1A000000) else Color(0x2EFFFFFF)
    val softBorder = if (!isDark) Color(0x14000000) else Color(0x28FFFFFF)
    val textPrimary = if (!isDark) Color(0xFF0A0A0A) else Color.White
    val textSecondary = if (!isDark) Color(0xFF4B5563) else Color(0xFFA1A1AA)
    val textMuted = if (!isDark) Color(0xFF6B7280) else Color(0xFF71717A)
    val activeBg = if (!isDark) Color(0xFF0A0A0A) else Color.White
    val activeFg = if (!isDark) Color.White else Color.Black

    BackHandler(enabled = isSearchExpanded) {
        searchQuery = ""
        isSearchExpanded = false
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(screenBg)
            .statusBarsPadding()
    ) {
        // 1. Top App Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBackClick,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(controlBg)
                        .border(1.dp, controlBorder, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "Albums",
                    color = textPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(
                    onClick = {
                        if (isSearchExpanded) {
                            searchQuery = ""
                            isSearchExpanded = false
                        } else {
                            isSearchExpanded = true
                        }
                    },
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (isSearchExpanded) activeBg else controlBg)
                        .border(1.dp, if (isSearchExpanded) activeBg else controlBorder, CircleShape)
                ) {
                    Icon(
                        imageVector = if (isSearchExpanded) Icons.Rounded.Close else Icons.Outlined.Search,
                        contentDescription = "Search Albums",
                        tint = if (isSearchExpanded) activeFg else textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                IconButton(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(controlBg)
                        .border(1.dp, controlBorder, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = "Create Album",
                        tint = textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Expandable Inline Search Bar
        AnimatedVisibility(visible = isSearchExpanded) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search albums...", color = textMuted, fontSize = 14.sp) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = textSecondary) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = textSecondary, modifier = Modifier.size(18.dp))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = textPrimary,
                    unfocusedTextColor = textPrimary,
                    focusedBorderColor = textPrimary,
                    unfocusedBorderColor = controlBorder,
                    focusedContainerColor = controlBg,
                    unfocusedContainerColor = controlBg,
                    cursorColor = textPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        // 2. Glimpse-Native Local Filter Chips Row (All, My Albums, Auto Albums, Pinned)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(AlbumFilterOption.entries) { filter ->
                val isSelected = activeFilter == filter
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isSelected) activeBg else controlBg)
                        .border(1.dp, if (isSelected) activeBg else chipBorder, CircleShape)
                        .clickable { activeFilter = filter }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = activeFg,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                    }
                    Text(
                        text = filter.label,
                        color = if (isSelected) activeFg else textPrimary,
                        fontSize = 13.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                    )
                }
            }
        }

        // 3. Sort Dropdown Pill + Grid / List Toggle Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(pillBg)
                        .border(1.dp, softBorder, CircleShape)
                        .clickable { showSortMenu = true }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Sort,
                        contentDescription = "Sort order",
                        tint = textPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = sortOption.label,
                        color = textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                DropdownMenu(
                    expanded = showSortMenu,
                    onDismissRequest = { showSortMenu = false },
                    containerColor = controlBg
                ) {
                    AlbumSortOption.entries.forEach { option ->
                        DropdownMenuItem(
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = option.label,
                                        color = textPrimary,
                                        fontWeight = if (sortOption == option) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                }
                            },
                            trailingIcon = {
                                if (sortOption == option) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = textPrimary, modifier = Modifier.size(16.dp))
                                }
                            },
                            onClick = {
                                sortOption = option
                                showSortMenu = false
                            }
                        )
                    }
                }
            }

            // Grid (2-column) / List View Toggle
            IconButton(
                onClick = { onToggleGridView(!isGridView) },
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(pillBg)
                    .border(1.dp, softBorder, CircleShape)
            ) {
                Icon(
                    imageVector = if (isGridView) Icons.AutoMirrored.Rounded.ViewList else Icons.Outlined.GridView,
                    contentDescription = if (isGridView) "Switch to list view" else "Switch to grid view",
                    tint = textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // 4. 2-Column Album Bento Grid vs Compact List View
        if (isGridView) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Tile #1: Always "New album" action card
                item(key = "new_album_tile") {
                    NewAlbumGridTile(onClick = { showCreateDialog = true })
                }

                // Tiles #2+: Album cover cards
                items(entries, key = { it.collection.id }) { entry ->
                    AlbumBentoGridCard(
                        entry = entry,
                        onClick = { onAlbumClick(entry.collection) },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            contextMenuAlbum = entry
                        }
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "new_album_row") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(surfaceBg)
                            .border(1.dp, controlBorder, RoundedCornerShape(18.dp))
                            .clickable { showCreateDialog = true }
                            .padding(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(subtleBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, tint = textPrimary, modifier = Modifier.size(24.dp))
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Text("New album", color = textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                items(entries, key = { it.collection.id }) { entry ->
                    AlbumCompactListRow(
                        entry = entry,
                        onClick = { onAlbumClick(entry.collection) },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            contextMenuAlbum = entry
                        }
                    )
                }
            }
        }
    }

    // Create Album Dialog
    if (showCreateDialog) {
        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("New album", color = textPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(
                    value = newAlbumName,
                    onValueChange = { newAlbumName = it },
                    placeholder = { Text("Album title (e.g., Bills, Travel)", color = textMuted) },
                    singleLine = true,
                    colors = com.example.photo.ui.components.glimpseGlassTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = newAlbumName.isNotBlank(),
                    onClick = {
                        val trimmed = newAlbumName.trim()
                        if (trimmed.isNotEmpty()) {
                            onCreateAlbum(trimmed)
                            Toast.makeText(context, "Created album '$trimmed'", Toast.LENGTH_SHORT).show()
                        }
                        newAlbumName = ""
                        showCreateDialog = false
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = activeBg, contentColor = activeFg)
                ) { Text("Create", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                com.example.photo.ui.components.GlimpseSecondaryDialogButton(
                    text = "Cancel",
                    onClick = { showCreateDialog = false }
                )
            }
        )
    }

    // Long-press Liquid Glass Context Action Dialog
    contextMenuAlbum?.let { selectedEntry ->
        val col = selectedEntry.collection
        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = { contextMenuAlbum = null },
            title = {
                Text(col.name, color = textPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ContextSheetRow(
                        icon = if (col.isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                        label = if (col.isPinned) "Unpin album" else "Pin to top"
                    ) {
                        onSetAlbumPinned(col.id, !col.isPinned)
                        contextMenuAlbum = null
                    }
                    if (!col.isAuto) {
                        ContextSheetRow(
                            icon = Icons.Outlined.DriveFileRenameOutline,
                            label = "Rename album"
                        ) {
                            contextMenuAlbum = null
                            albumToRename = col
                        }
                    }
                    if (selectedEntry.itemsInAlbum.isNotEmpty()) {
                        ContextSheetRow(
                            icon = Icons.Outlined.PhotoLibrary,
                            label = "Change cover photo"
                        ) {
                            contextMenuAlbum = null
                            albumToPickCover = selectedEntry
                        }
                    }
                    if (!col.isAuto) {
                        ContextSheetRow(
                            icon = Icons.Outlined.DeleteOutline,
                            label = "Delete album",
                            isDestructive = true
                        ) {
                            contextMenuAlbum = null
                            albumToDelete = col
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                com.example.photo.ui.components.GlimpseSecondaryDialogButton(
                    text = "Close",
                    onClick = { contextMenuAlbum = null }
                )
            }
        )
    }

    // Rename Dialog
    albumToRename?.let { target ->
        var draft by remember(target.id) { mutableStateOf(target.name) }
        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = { albumToRename = null },
            title = { Text("Rename album", color = textPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    singleLine = true,
                    colors = com.example.photo.ui.components.glimpseGlassTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = draft.isNotBlank(),
                    onClick = {
                        onRenameAlbum(target.id, draft.trim())
                        albumToRename = null
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = activeBg, contentColor = activeFg)
                ) { Text("Save", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                com.example.photo.ui.components.GlimpseSecondaryDialogButton(
                    text = "Cancel",
                    onClick = { albumToRename = null }
                )
            }
        )
    }

    // Change Cover Picker Dialog
    albumToPickCover?.let { targetEntry ->
        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = { albumToPickCover = null },
            title = { Text("Choose Cover", color = textPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                ) {
                    items(targetEntry.itemsInAlbum.take(24), key = { it.id }) { pic ->
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .border(
                                    width = if (targetEntry.collection.coverScreenshotId == pic.id) 2.dp else 1.dp,
                                    color = if (targetEntry.collection.coverScreenshotId == pic.id) textPrimary else softBorder,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable {
                                    onSetAlbumCover(targetEntry.collection.id, pic.id)
                                    albumToPickCover = null
                                }
                        ) {
                            AlbumThumbnailImage(item = pic, modifier = Modifier.fillMaxSize())
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                com.example.photo.ui.components.GlimpseSecondaryDialogButton(
                    text = "Cancel",
                    onClick = { albumToPickCover = null }
                )
            }
        )
    }

    // Delete Confirmation Dialog
    albumToDelete?.let { target ->
        ConfirmationDialog(
            title = "Delete '${target.name}'?",
            message = "This removes the album folder only. Your screenshots and photos stay safely on device.",
            confirmLabel = "Delete Album",
            onConfirm = {
                onDeleteAlbum(target.id)
                albumToDelete = null
            },
            onDismiss = { albumToDelete = null },
            isDestructive = true
        )
    }
}

@Composable
private fun NewAlbumGridTile(onClick: () -> Unit) {
    val colors = LocalAppColors.current
    val isDark = colors.isDark
    val surfaceBg = if (!isDark) Color(0xFFFFFFFF) else Color(0xFF0E0E11)
    val iconWellBg = if (!isDark) Color(0xFFF3F4F6) else Color(0x16FFFFFF)
    val iconWellBorder = if (!isDark) Color(0x1F000000) else Color(0x33FFFFFF)
    val textPrimary = if (!isDark) Color(0xFF0A0A0A) else Color.White
    val textSecondary = if (!isDark) Color(0xFF4B5563) else Color(0xFF8E8E93)
    val topSpecular = if (isDark) {
        Brush.verticalGradient(listOf(Color(0x52FFFFFF), Color(0x18FFFFFF)))
    } else {
        Brush.verticalGradient(listOf(Color(0x18000000), Color(0x10000000)))
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(20.dp))
                .background(surfaceBg)
                .border(1.dp, topSpecular, RoundedCornerShape(20.dp)),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(iconWellBg)
                    .border(1.dp, iconWellBorder, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = "New album",
                    tint = textPrimary,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "New album",
            color = textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "Create local folder",
            color = textSecondary,
            fontSize = 12.sp,
            maxLines = 1
        )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun AlbumBentoGridCard(
    entry: AlbumDisplayEntry,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val colors = LocalAppColors.current
    val isDark = colors.isDark
    val cardBg = if (!isDark) Color(0xFFFFFFFF) else Color(0xFF121216)
    val cardBorder = if (!isDark) Color(0x14000000) else Color(0x28FFFFFF)
    val emptyIconTint = if (!isDark) Color(0xFF9CA3AF) else Color(0xFF636366)
    val textPrimary = if (!isDark) Color(0xFF0A0A0A) else Color.White
    val textSecondary = if (!isDark) Color(0xFF4B5563) else Color(0xFF8E8E93)
    val col = entry.collection
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(20.dp))
                .background(cardBg)
                .border(1.dp, cardBorder, RoundedCornerShape(20.dp)),
            contentAlignment = Alignment.Center
        ) {
            val cover = entry.coverItem
            if (cover != null) {
                AlbumThumbnailImage(item = cover, modifier = Modifier.fillMaxSize())
            } else {
                Icon(
                    imageVector = Icons.Outlined.Folder,
                    contentDescription = null,
                    tint = emptyIconTint,
                    modifier = Modifier.size(40.dp)
                )
            }

            if (col.isPinned) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color(0xCC0D0E12))
                        .border(1.dp, Color(0x44FFFFFF), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = "Pinned",
                        tint = Color.White,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = col.name,
            color = textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "${entry.effectiveCount} ${if (entry.effectiveCount == 1) "item" else "items"}",
            color = textSecondary,
            fontSize = 12.sp,
            maxLines = 1
        )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun AlbumCompactListRow(
    entry: AlbumDisplayEntry,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val colors = LocalAppColors.current
    val isDark = colors.isDark
    val surfaceBg = if (!isDark) Color(0xFFFFFFFF) else Color(0xFF0E0E11)
    val thumbBg = if (!isDark) Color(0xFFF1F3F6) else Color(0xFF18191E)
    val cardBorder = if (!isDark) Color(0x14000000) else Color(0x24FFFFFF)
    val emptyIconTint = if (!isDark) Color(0xFF9CA3AF) else Color(0xFF636366)
    val textPrimary = if (!isDark) Color(0xFF0A0A0A) else Color.White
    val textSecondary = if (!isDark) Color(0xFF4B5563) else Color(0xFF8E8E93)
    val col = entry.collection
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(surfaceBg)
            .border(1.dp, cardBorder, RoundedCornerShape(18.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(thumbBg),
            contentAlignment = Alignment.Center
        ) {
            val cover = entry.coverItem
            if (cover != null) {
                AlbumThumbnailImage(item = cover, modifier = Modifier.fillMaxSize())
            } else {
                Icon(Icons.Outlined.Folder, contentDescription = null, tint = emptyIconTint, modifier = Modifier.size(24.dp))
            }
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = col.name,
                color = textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${entry.effectiveCount} ${if (entry.effectiveCount == 1) "item" else "items"}${if (col.isAuto) " · Auto" else ""}",
                color = textSecondary,
                fontSize = 12.sp
            )
        }
        if (col.isPinned) {
            Icon(Icons.Rounded.PushPin, contentDescription = "Pinned", tint = textPrimary, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun ContextSheetRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    isDestructive: Boolean = false,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    val isDark = colors.isDark
    val rowBg = if (!isDark) Color(0xFFF3F4F6) else Color(0xFF1C1F24)
    val textPrimary = if (!isDark) Color(0xFF0A0A0A) else Color.White
    val destructiveTint = if (!isDark) Color(0xFFDC2626) else Color(0xFFF87171)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(rowBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (isDestructive) destructiveTint else textPrimary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            color = if (isDestructive) destructiveTint else textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun AlbumThumbnailImage(
    item: ScreenshotItem,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val model = remember(item.id, item.isHidden, item.thumbnailPath, item.vaultFilePath, item.uri) {
        PersistentThumbModel(
            id = item.id,
            uri = item.uri,
            filePath = item.filePath,
            isHidden = item.isHidden,
            vaultFilePath = item.vaultFilePath,
            thumbnailPath = item.thumbnailPath
        )
    }
    val req = remember(model, item.dateModified, item.sizeBytes) {
        ImageRequest.Builder(context)
            .data(model)
            .memoryCacheKey("album_cov_${item.id}_${item.dateModified}")
            .diskCacheKey("album_cov_${item.id}_${item.dateModified}")
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .bitmapConfig(Bitmap.Config.RGB_565)
            .allowHardware(true)
            .size(ThumbnailCacheManager.THUMBNAIL_SIZE, ThumbnailCacheManager.THUMBNAIL_SIZE)
            .scale(Scale.FILL)
            .crossfade(false)
            .build()
    }
    AsyncImage(
        model = req,
        imageLoader = AppImageLoader.get(context),
        contentDescription = item.filename,
        contentScale = ContentScale.Crop,
        modifier = modifier
    )
}
