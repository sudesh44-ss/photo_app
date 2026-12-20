package com.example.photo.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.photo.data.DeviceFolderBucket
import com.example.photo.data.DocumentGroup
import com.example.photo.data.PersonCluster
import com.example.photo.data.PinnedItem
import com.example.photo.data.PinnedItemType
import com.example.photo.data.PlaceCluster
import com.example.photo.data.UserPreferencesRepository
import com.example.photo.model.CollectionItem
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.LocalAppColors

/**
 * Resolves a monochrome 1.5dp AppIcon for any [PinnedItem] key/type cleanly.
 */
fun resolvePinnedIcon(iconKey: String, type: PinnedItemType): ImageVector = when (iconKey) {
    "favorite" -> AppIcons.Heart
    "saved" -> AppIcons.SavedItems
    "tagged" -> AppIcons.Tag
    "screenshots" -> AppIcons.ScanningLibrary
    "trash" -> AppIcons.Trash
    "copy" -> AppIcons.Copy
    "similar" -> AppIcons.Sparkles
    "history" -> AppIcons.History
    "compress" -> AppIcons.Sparkle
    "alert" -> AppIcons.AlertCircle
    "album" -> AppIcons.Collections
    "person" -> AppIcons.Person
    "place" -> AppIcons.LocationPin
    "document" -> AppIcons.Document
    "video" -> AppIcons.VideoPlay
    "moments" -> AppIcons.Sparkles
    "archive" -> AppIcons.Archive
    "locked" -> AppIcons.Lock
    else -> when (type) {
        PinnedItemType.SMART -> AppIcons.Sparkles
        PinnedItemType.ALBUM -> AppIcons.Collections
        PinnedItemType.DEVICE_FOLDER -> AppIcons.Folder
        PinnedItemType.PERSON -> AppIcons.Person
        PinnedItemType.PLACE -> AppIcons.LocationPin
        PinnedItemType.DOCUMENT -> AppIcons.Document
        PinnedItemType.UTILITY -> AppIcons.Lock
    }
}

private data class PinCategoryGroup(
    val key: String,
    val title: String,
    val icon: ImageVector,
    val candidates: List<PinnedItem>
)

/**
 * Full-height Glimpse AMOLED Liquid Glass Customize & Pin Sheet.
 * Supports smooth `=` handle drag-to-reorder + `Unpin` pills and expandable Glimpse categories.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomizeCollectionsSheet(
    pinnedItems: List<PinnedItem>,
    autoCollections: List<CollectionItem>,
    userAlbums: List<CollectionItem>,
    deviceFolders: List<DeviceFolderBucket>,
    people: List<PersonCluster>,
    places: List<PlaceCluster>,
    documents: List<DocumentGroup>,
    onPinItem: (PinnedItem) -> Unit,
    onUnpinItem: (String) -> Unit,
    onReorderItems: (fromIndex: Int, toIndex: Int) -> Unit,
    onOpenSortAlbums: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    val haptic = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val sheetFill = if (colors.isDark) Color(0xFF000000) else Color(0xFFFFFFFF)
    val specularBorder = Brush.verticalGradient(
        colors = listOf(
            if (colors.isDark) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.14f),
            if (colors.isDark) Color.White.copy(alpha = 0.04f) else Color.Black.copy(alpha = 0.04f)
        )
    )

    var localPinned by remember(pinnedItems) { mutableStateOf(pinnedItems) }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragStartIndex by remember { mutableIntStateOf(-1) }
    var dragCurrentIndex by remember { mutableIntStateOf(-1) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val rowStepPx = with(LocalDensity.current) { 64.dp.toPx() }

    val pinnedIds = remember(localPinned) { localPinned.map { it.id }.toSet() }
    var expandedCategoryKey by remember { mutableStateOf<String?>(null) }

    val categoryGroups = remember(
        autoCollections,
        userAlbums,
        deviceFolders,
        people,
        places,
        documents
    ) {
        val smartCandidates = buildList {
            autoCollections.forEach { col ->
                val iconKey = when {
                    col.id == "col_favorites" || col.isFavoriteCollection -> "favorite"
                    col.id == "col_saved" -> "saved"
                    col.id == "col_tagged" || col.isTaggedCollection -> "tagged"
                    else -> "smart"
                }
                add(PinnedItem("smart:${col.id}", PinnedItemType.SMART, col.name, iconKey))
            }
            add(PinnedItem("smart:recycle_bin", PinnedItemType.SMART, "Recycle Bin", "trash"))
            add(PinnedItem("smart:duplicates", PinnedItemType.SMART, "Duplicates", "copy"))
            add(PinnedItem("smart:similar_photos", PinnedItemType.SMART, "Similar Photos", "similar"))
            add(PinnedItem("smart:old_images", PinnedItemType.SMART, "Old Images", "history"))
            add(PinnedItem("smart:compress_photos", PinnedItemType.SMART, "Compress Photos", "compress"))
            add(PinnedItem("smart:failed", PinnedItemType.SMART, "Failed", "alert"))
        }

        val deviceCandidates = buildList {
            add(PinnedItem("smart:screenshots", PinnedItemType.SMART, "Screenshots", "screenshots"))
            deviceFolders
                .filterNot { it.name.equals("Screenshots", ignoreCase = true) }
                .forEach { folder ->
                    add(
                        PinnedItem(
                            id = "device:${folder.bucketId}",
                            type = PinnedItemType.DEVICE_FOLDER,
                            title = folder.name,
                            iconKey = "folder"
                        )
                    )
                }
        }

        val albumCandidates = userAlbums.map { album ->
            PinnedItem("album:${album.id}", PinnedItemType.ALBUM, album.name, "album")
        }

        val peopleCandidates = people.map { person ->
            val label = person.name?.takeIf { it.isNotBlank() } ?: "Person ${person.personId}"
            PinnedItem("person:${person.personId}", PinnedItemType.PERSON, label, "person")
        }

        val placeCandidates = places.map { place ->
            PinnedItem("place:${place.id}", PinnedItemType.PLACE, place.name, "place")
        }

        val documentCandidates = documents.map { doc ->
            PinnedItem("doc:${doc.id}", PinnedItemType.DOCUMENT, doc.title, "document")
        }

        val utilityCandidates = listOf(
            PinnedItem("utility:videos", PinnedItemType.UTILITY, "Videos", "video"),
            PinnedItem("utility:moments", PinnedItemType.UTILITY, "Moments", "moments"),
            PinnedItem("utility:archive", PinnedItemType.UTILITY, "Archive", "archive"),
            PinnedItem("utility:locked", PinnedItemType.UTILITY, "Locked", "locked")
        )

        listOf(
            PinCategoryGroup("smart", "Smart Collections", AppIcons.Sparkles, smartCandidates),
            PinCategoryGroup("albums", "Albums", AppIcons.Collections, albumCandidates),
            PinCategoryGroup("device", "On this device", AppIcons.Folder, deviceCandidates),
            PinCategoryGroup("people", "People", AppIcons.Person, peopleCandidates),
            PinCategoryGroup("places", "Places", AppIcons.LocationPin, placeCandidates),
            PinCategoryGroup("documents", "Documents", AppIcons.Document, documentCandidates),
            PinCategoryGroup("utilities", "Other Collections", AppIcons.Lock, utilityCandidates)
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = sheetShape,
        containerColor = Color.Transparent,
        scrimColor = Color.Black.copy(alpha = 0.72f),
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .clip(sheetShape)
                .background(sheetFill)
                .border(1.dp, specularBorder, sheetShape)
                .imePadding()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
        ) {
            // Drag pill
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 10.dp, bottom = 6.dp)
                    .width(38.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(if (colors.isDark) Color.White.copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.18f))
            )

            // Header bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Customize Collections",
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 18.sp
                    ),
                    modifier = Modifier.weight(1f)
                )

                if (onOpenSortAlbums != null) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.cardFill)
                            .border(1.dp, colors.border, CircleShape)
                            .clickable {
                                onDismiss()
                                onOpenSortAlbums()
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.Sort,
                                contentDescription = "Sort Albums",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Sort",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                }

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.primaryButtonFill)
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 16.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Done",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = colors.primaryButtonContent,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Pinned",
                    style = MaterialTheme.typography.titleSmall.copy(
                        color = colors.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                )

                if (localPinned.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (colors.isDark) Color(0xFF111116) else Color(0xFFF3F4F6))
                            .border(1.dp, colors.border, RoundedCornerShape(20.dp))
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No pinned shortcuts yet — pick from categories below",
                            style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
                        )
                    }
                } else {
                    localPinned.forEachIndexed { idx, item ->
                        key(item.id) {
                            val isDragged = draggingId == item.id
                            val scale by animateFloatAsState(
                                targetValue = if (isDragged) 1.02f else 1f,
                                label = "pinned_drag_scale"
                            )
                            val pillShape = RoundedCornerShape(28.dp)
                            val pillFill = when {
                                isDragged && colors.isDark -> Color(0xFF1B1B22)
                                colors.isDark -> Color(0xFF111116)
                                else -> Color(0xFFF5F6F8)
                            }
                            val topLitBorder = Brush.verticalGradient(
                                colors = listOf(
                                    if (colors.isDark) Color.White.copy(alpha = if (isDragged) 0.34f else 0.16f)
                                    else Color.Black.copy(alpha = 0.14f),
                                    if (colors.isDark) Color.White.copy(alpha = 0.04f)
                                    else Color.Black.copy(alpha = 0.05f)
                                )
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .zIndex(if (isDragged) 2f else 0f)
                                    .graphicsLayer {
                                        translationY = if (isDragged) dragOffsetY else 0f
                                        scaleX = scale
                                        scaleY = scale
                                    }
                                    .clip(pillShape)
                                    .background(pillFill)
                                    .border(1.dp, topLitBorder, pillShape)
                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Left `=` drag handle capturing vertical drag exclusively
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .pointerInput(item.id) {
                                            detectVerticalDragGestures(
                                                onDragStart = {
                                                    val startIdx = localPinned.indexOfFirst { it.id == item.id }
                                                    if (startIdx >= 0) {
                                                        draggingId = item.id
                                                        dragStartIndex = startIdx
                                                        dragCurrentIndex = startIdx
                                                        dragOffsetY = 0f
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    }
                                                },
                                                onDragEnd = {
                                                    if (dragStartIndex >= 0 && dragCurrentIndex >= 0 &&
                                                        dragStartIndex != dragCurrentIndex
                                                    ) {
                                                        onReorderItems(dragStartIndex, dragCurrentIndex)
                                                    }
                                                    draggingId = null
                                                    dragStartIndex = -1
                                                    dragCurrentIndex = -1
                                                    dragOffsetY = 0f
                                                },
                                                onDragCancel = {
                                                    localPinned = pinnedItems
                                                    draggingId = null
                                                    dragStartIndex = -1
                                                    dragCurrentIndex = -1
                                                    dragOffsetY = 0f
                                                },
                                                onVerticalDrag = { change, dragAmount ->
                                                    change.consume()
                                                    dragOffsetY += dragAmount
                                                    val curIdx = dragCurrentIndex
                                                    if (curIdx >= 0) {
                                                        if (dragOffsetY > rowStepPx * 0.6f && curIdx < localPinned.lastIndex) {
                                                            localPinned = UserPreferencesRepository.applyReorder(
                                                                localPinned, curIdx, curIdx + 1
                                                            )
                                                            dragCurrentIndex = curIdx + 1
                                                            dragOffsetY -= rowStepPx
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        } else if (dragOffsetY < -rowStepPx * 0.6f && curIdx > 0) {
                                                            localPinned = UserPreferencesRepository.applyReorder(
                                                                localPinned, curIdx, curIdx - 1
                                                            )
                                                            dragCurrentIndex = curIdx - 1
                                                            dragOffsetY += rowStepPx
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        }
                                                    }
                                                }
                                            )
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        repeat(2) {
                                            Box(
                                                modifier = Modifier
                                                    .width(15.dp)
                                                    .height(2.dp)
                                                    .clip(CircleShape)
                                                    .background(colors.textSecondary)
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.width(6.dp))

                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(if (colors.isDark) Color(0x16FFFFFF) else Color(0x0D000000))
                                        .border(1.dp, colors.border, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = resolvePinnedIcon(item.iconKey, item.type),
                                        contentDescription = null,
                                        tint = colors.textPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = colors.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )

                                Spacer(modifier = Modifier.width(8.dp))

                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (colors.isDark) Color(0xFF2A1215) else Color(0xFFFEE2E2))
                                        .border(
                                            1.dp,
                                            if (colors.isDark) Color(0x44FF6B6B) else Color(0x44EF4444),
                                            CircleShape
                                        )
                                        .clickable {
                                            localPinned = UserPreferencesRepository.applyUnpin(localPinned, item.id)
                                            onUnpinItem(item.id)
                                        }
                                        .padding(horizontal = 13.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Unpin",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = if (colors.isDark) Color(0xFFFF6B6B) else Color(0xFFDC2626),
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp),
                    thickness = 1.dp,
                    color = if (colors.isDark) Color(0xFF1E1E24) else colors.border
                )

                Text(
                    text = "Select to pin",
                    style = MaterialTheme.typography.titleSmall.copy(
                        color = colors.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    modifier = Modifier.padding(bottom = 2.dp)
                )

                categoryGroups.forEach { group ->
                    val isExpanded = expandedCategoryKey == group.key
                    val cardShape = RoundedCornerShape(16.dp)
                    val cardFill = if (colors.isDark) Color(0xFF0C0C0F) else Color(0xFFF9FAFB)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize()
                            .clip(cardShape)
                            .background(cardFill)
                            .border(1.dp, colors.border, cardShape)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    expandedCategoryKey = if (isExpanded) null else group.key
                                }
                                .padding(horizontal = 14.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(if (colors.isDark) Color(0x14FFFFFF) else Color(0x0A000000))
                                    .border(1.dp, colors.border, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = group.icon,
                                    contentDescription = null,
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = group.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = colors.textPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                )
                                Text(
                                    text = "${group.candidates.size} item${if (group.candidates.size == 1) "" else "s"}",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = colors.textSecondary,
                                        fontSize = 11.sp
                                    )
                                )
                            }
                            Icon(
                                imageVector = if (isExpanded) AppIcons.ChevronDown else AppIcons.ChevronRight,
                                contentDescription = if (isExpanded) "Collapse" else "Expand",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        AnimatedVisibility(visible = isExpanded) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (group.candidates.isEmpty()) {
                                    Text(
                                        text = "No items in this section yet",
                                        style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
                                    )
                                } else {
                                    group.candidates.forEach { candidate ->
                                        val isPinned = candidate.id in pinnedIds
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (colors.isDark) Color(0x12FFFFFF) else Color(0x08000000))
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = resolvePinnedIcon(candidate.iconKey, candidate.type),
                                                contentDescription = null,
                                                tint = colors.textSecondary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Text(
                                                text = candidate.title,
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    color = colors.textPrimary,
                                                    fontWeight = FontWeight.Medium,
                                                    fontSize = 13.sp
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (isPinned) colors.primaryButtonFill
                                                        else if (colors.isDark) Color(0x18FFFFFF) else Color(0x0E000000)
                                                    )
                                                    .border(
                                                        1.dp,
                                                        if (isPinned) colors.primaryButtonFill else colors.border,
                                                        CircleShape
                                                    )
                                                    .clickable {
                                                        if (isPinned) {
                                                            localPinned = UserPreferencesRepository.applyUnpin(localPinned, candidate.id)
                                                            onUnpinItem(candidate.id)
                                                        } else {
                                                            localPinned = UserPreferencesRepository.applyPin(localPinned, candidate)
                                                            onPinItem(candidate)
                                                        }
                                                    }
                                                    .padding(horizontal = 12.dp, vertical = 5.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = if (isPinned) "Pinned ✓" else "Pin",
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        color = if (isPinned) colors.primaryButtonContent else colors.textPrimary,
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

                Spacer(modifier = Modifier.height(18.dp))
            }
        }
    }
}
