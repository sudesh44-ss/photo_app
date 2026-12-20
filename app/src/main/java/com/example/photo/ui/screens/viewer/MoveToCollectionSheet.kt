package com.example.photo.ui.screens.viewer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.photo.data.MediaRepository
import com.example.photo.engine.viewer.SystemFolderBrowser
import com.example.photo.engine.viewer.SystemFolderNode
import com.example.photo.model.CategoryItem
import com.example.photo.model.CollectionItem
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.LocalAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class OrganizerDestScope { COLLECTIONS_AND_CATEGORIES, SYSTEM_FOLDERS }

/**
 * Unified Frosted Liquid Glass `Add / Copy` & `Move` Destination Picker (`103436.jpg`):
 * 1. Preserves top segmented `Add / Copy` vs. `Move` switcher.
 * 2. Adds clean scope switcher:
 *    - `Collections & Categories`: Saved/custom collections (+ `+ Create New Collection`) AND ALL app-analyzed Smart Categories with item counts.
 *    - `System Folders`: Full-system folder + subfolder browser (`Pictures`, `Screenshots`, `Download`, `Documents`, `DCIM`, nested subfolders, `+ New Folder`) performing physical file moves/copies.
 */
@Composable
fun MoveToCollectionAndFolderSheet(
    item: ScreenshotItem,
    initialMoveMode: Boolean,
    collections: List<CollectionItem>,
    categories: List<CategoryItem>,
    onCreateCollection: (String) -> CollectionItem,
    onAddToCollection: (Long, String) -> Unit,
    onMoveToCollection: (Long, String) -> Unit,
    onAssignCategory: (Long, String) -> Unit,
    onCompletedToast: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalAppColors.current
    val isDark = colors.isDark

    val sheetFill = if (isDark) Color(0xF511131A) else Color(0xFAFFFFFF)
    val cardFill = if (isDark) Color(0xFF1A1D26) else Color(0xFFF3F4F6)
    val borderColor = if (isDark) Color.White.copy(alpha = 0.14f) else Color(0xFFE2E8F0)

    var isMoveMode by remember(item.id, initialMoveMode) { mutableStateOf(initialMoveMode) }
    var destScope by remember { mutableStateOf(OrganizerDestScope.COLLECTIONS_AND_CATEGORIES) }

    // Collection creator
    var isCreatingCol by remember { mutableStateOf(false) }
    var newColName by remember { mutableStateOf("") }

    // System Folder Browser state
    var currentRelPath by remember { mutableStateOf("Pictures") }
    var sessionCreatedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var folderNodes by remember { mutableStateOf<List<SystemFolderNode>>(emptyList()) }
    var refreshToken by remember { mutableIntStateOf(0) }
    var showNewFolderInput by remember { mutableStateOf(false) }
    var newFolderDraft by remember { mutableStateOf("") }
    var folderErrorText by remember { mutableStateOf<String?>(null) }
    var isTransferring by remember { mutableStateOf(false) }

    LaunchedEffect(currentRelPath, refreshToken, destScope) {
        if (destScope == OrganizerDestScope.SYSTEM_FOLDERS) {
            folderNodes = withContext(Dispatchers.IO) {
                SystemFolderBrowser.listChildFolders(
                    context = context,
                    currentRelativePath = currentRelPath,
                    sessionCreatedPaths = sessionCreatedPaths
                )
            }
        }
    }

    Dialog(
        onDismissRequest = { if (!isTransferring) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.56f))
                .padding(horizontal = 14.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.82f),
                shape = RoundedCornerShape(24.dp),
                color = sheetFill,
                border = BorderStroke(1.dp, borderColor)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(cardFill)
                                    .border(1.dp, borderColor, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(AppIcons.Collections, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                            }
                            Column {
                                Text(
                                    text = if (isMoveMode) "Move Item" else "Add / Copy Item",
                                    color = colors.textPrimary,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = item.filename,
                                    color = colors.textSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(enabled = !isTransferring, onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close", tint = colors.textSecondary)
                        }
                    }

                    // Mode Switcher: Add / Copy | Move
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(cardFill)
                            .border(1.dp, borderColor, CircleShape)
                            .padding(2.dp)
                    ) {
                        listOf(false to "Add / Copy", true to "Move").forEach { (moveFlag, label) ->
                            val active = isMoveMode == moveFlag
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable(enabled = !isTransferring) { isMoveMode = moveFlag },
                                shape = CircleShape,
                                color = if (active) colors.primaryButtonFill else Color.Transparent
                            ) {
                                Text(
                                    text = label,
                                    color = if (active) colors.primaryButtonContent else colors.textSecondary,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    // Scope Tabs: Collections & Categories | System Folders
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            OrganizerDestScope.COLLECTIONS_AND_CATEGORIES to "Collections & Categories",
                            OrganizerDestScope.SYSTEM_FOLDERS to "System Folders"
                        ).forEach { (tabScope, tabTitle) ->
                            val selected = destScope == tabScope
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) Color(0xFF38BDF8).copy(alpha = 0.2f) else cardFill)
                                    .border(
                                        1.dp,
                                        if (selected) Color(0xFF38BDF8) else borderColor,
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable(enabled = !isTransferring) { destScope = tabScope }
                                    .padding(vertical = 8.dp, horizontal = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = tabTitle,
                                    color = colors.textPrimary,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    if (destScope == OrganizerDestScope.COLLECTIONS_AND_CATEGORIES) {
                        if (isCreatingCol) {
                            OutlinedTextField(
                                value = newColName,
                                onValueChange = { newColName = it.take(40) },
                                label = { Text("New Collection Name") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                TextButton(onClick = { isCreatingCol = false }) { Text("Back to list") }
                                Button(
                                    enabled = newColName.isNotBlank(),
                                    onClick = {
                                        val trimmed = newColName.trim()
                                        val created = onCreateCollection(trimmed)
                                        if (isMoveMode) onMoveToCollection(item.id, created.id)
                                        else onAddToCollection(item.id, created.id)
                                        onCompletedToast(if (isMoveMode) "Moved to $trimmed" else "Saved to '$trimmed'")
                                        onDismiss()
                                    },
                                    shape = CircleShape
                                ) { Text("Create & Save") }
                            }
                        } else {
                            val availableCollections = remember(collections) {
                                collections.filterNot { it.isFavoriteCollection || it.isTaggedCollection }
                            }
                            val visibleCategories = remember(categories) {
                                categories.filterNot { it.isHidden }
                            }

                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                item {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "COLLECTIONS",
                                            color = colors.textMuted,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "+ Create New",
                                            color = Color(0xFF38BDF8),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { isCreatingCol = true }
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }

                                items(availableCollections, key = { "col_${it.id}" }) { col ->
                                    val isIn = col.id in item.collectionIds
                                    DestinationListCard(
                                        icon = AppIcons.Collections,
                                        title = col.name,
                                        subtitle = col.description.ifBlank { if (isIn) "Currently added" else "Collection" },
                                        countLabel = "${col.imageCount} items",
                                        highlighted = isIn,
                                        cardFill = cardFill,
                                        borderColor = borderColor,
                                        onClick = {
                                            if (isMoveMode) {
                                                onMoveToCollection(item.id, col.id)
                                                onCompletedToast("Moved to ${col.name}")
                                            } else {
                                                onAddToCollection(item.id, col.id)
                                                onCompletedToast("Added to ${col.name}")
                                            }
                                            onDismiss()
                                        }
                                    )
                                }

                                item {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = "SMART CATEGORIES (${visibleCategories.size})",
                                        color = colors.textMuted,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                items(visibleCategories, key = { "cat_${it.id}" }) { cat ->
                                    val isCurrentCat = item.categoryId == cat.id
                                    DestinationListCard(
                                        icon = Icons.Outlined.Category,
                                        title = cat.name,
                                        subtitle = cat.description?.takeIf { it.isNotBlank() }
                                            ?: if (isCurrentCat) "Current smart category" else "Smart Category",
                                        countLabel = "${cat.imageCount} items",
                                        highlighted = isCurrentCat,
                                        cardFill = cardFill,
                                        borderColor = borderColor,
                                        onClick = {
                                            onAssignCategory(item.id, cat.id)
                                            onCompletedToast(
                                                if (isMoveMode) "Moved to ${cat.name}" else "Categorized as ${cat.name}"
                                            )
                                            onDismiss()
                                        }
                                    )
                                }
                            }
                        }
                    } else {
                        // System Folders Browser + + New Folder
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf("Pictures", "Pictures/Screenshots", "Documents", "Download", "DCIM/Camera").forEach { quickPath ->
                                val active = currentRelPath == quickPath
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (active) Color(0xFF38BDF8).copy(alpha = 0.2f) else cardFill)
                                        .border(1.dp, if (active) Color(0xFF38BDF8) else borderColor, CircleShape)
                                        .clickable(enabled = !isTransferring) {
                                            currentRelPath = quickPath
                                            folderErrorText = null
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = quickPath.substringAfterLast('/'),
                                        color = colors.textPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                                    )
                                }
                            }
                        }

                        // Breadcrumb & + New Folder
                        val crumbs = remember(currentRelPath) { SystemFolderBrowser.parseBreadcrumbs(currentRelPath) }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .horizontalScroll(rememberScrollState()),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                crumbs.forEachIndexed { idx, (label, path) ->
                                    Text(
                                        text = label,
                                        color = if (idx == crumbs.lastIndex) colors.textPrimary else Color(0xFF38BDF8),
                                        fontSize = 11.5.sp,
                                        fontWeight = if (idx == crumbs.lastIndex) FontWeight.Bold else FontWeight.Medium,
                                        modifier = Modifier
                                            .clickable(enabled = !isTransferring && idx != crumbs.lastIndex) {
                                                currentRelPath = path
                                            }
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                    )
                                    if (idx < crumbs.lastIndex) {
                                        Text("/", color = colors.textMuted, fontSize = 11.sp)
                                    }
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0xFF38BDF8).copy(alpha = 0.16f))
                                    .clickable(enabled = !isTransferring) {
                                        showNewFolderInput = !showNewFolderInput
                                        folderErrorText = null
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Icon(Icons.Outlined.CreateNewFolder, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("+ New Folder", color = Color(0xFF38BDF8), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        if (showNewFolderInput) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = newFolderDraft,
                                    onValueChange = { newFolderDraft = it.take(40) },
                                    placeholder = { Text("Folder name") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                Button(
                                    enabled = newFolderDraft.isNotBlank(),
                                    onClick = {
                                        val clean = SystemFolderBrowser.sanitizeFolderName(newFolderDraft)
                                        val createRes = SystemFolderBrowser.createSubfolder(
                                            context = context,
                                            parentRelativePath = currentRelPath,
                                            parentSafNode = null,
                                            rawFolderName = clean
                                        )
                                        val createdPath = createRes.createdNode?.relativePath
                                        if (createRes.success && !createdPath.isNullOrBlank()) {
                                            sessionCreatedPaths = sessionCreatedPaths + createdPath
                                            currentRelPath = createdPath
                                            newFolderDraft = ""
                                            showNewFolderInput = false
                                            refreshToken++
                                        } else {
                                            folderErrorText = createRes.errorMessage ?: "Could not create folder here"
                                        }
                                    }
                                ) { Text("Create") }
                            }
                        }

                        if (!folderErrorText.isNullOrBlank()) {
                            Text(folderErrorText!!, color = Color(0xFFF87171), fontSize = 11.sp)
                        }

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (currentRelPath.isNotBlank()) {
                                item {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(cardFill)
                                            .clickable(enabled = !isTransferring) {
                                                currentRelPath = SystemFolderBrowser.parentRelativePath(currentRelPath)
                                            }
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("↑ Up one level", color = Color(0xFF38BDF8), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                            items(folderNodes, key = { it.relativePath }) { node ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(cardFill)
                                        .border(1.dp, borderColor, RoundedCornerShape(12.dp))
                                        .clickable(enabled = !isTransferring) {
                                            currentRelPath = node.relativePath
                                            folderErrorText = null
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Outlined.Folder, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(10.dp))
                                        Column {
                                            Text(node.name, color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                            if (node.subfolderCount > 0) {
                                                Text("${node.subfolderCount} subfolders", color = colors.textMuted, fontSize = 10.5.sp)
                                            }
                                        }
                                    }
                                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = colors.textMuted)
                                }
                            }
                        }

                        // Action Button
                        Button(
                            enabled = !isTransferring,
                            onClick = {
                                isTransferring = true
                                folderErrorText = null
                                scope.launch {
                                    val res = MediaRepository.getInstance(context).moveOrCopyItemToSystemFolder(
                                        item = item,
                                        relativeDestFolder = currentRelPath,
                                        isMove = isMoveMode
                                    )
                                    isTransferring = false
                                    if (res.success) {
                                        onCompletedToast(
                                            if (isMoveMode) "Moved to ${res.folderDisplay}" else "Copied to ${res.folderDisplay}"
                                        )
                                        onDismiss()
                                    } else {
                                        folderErrorText = res.errorMessage ?: "Transfer failed"
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF22C55E),
                                contentColor = Color.Black
                            )
                        ) {
                            if (isTransferring) {
                                CircularProgressIndicator(color = Color.Black, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(if (isMoveMode) "Moving..." else "Copying...", fontWeight = FontWeight.Bold)
                            } else {
                                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (isMoveMode) "Move to ${currentRelPath.ifBlank { "Internal Storage" }}"
                                    else "Copy to ${currentRelPath.ifBlank { "Internal Storage" }}",
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DestinationListCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    countLabel: String,
    highlighted: Boolean,
    cardFill: Color,
    borderColor: Color,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(AppRadii.card),
        color = if (highlighted) Color(0xFF38BDF8).copy(alpha = 0.14f) else cardFill,
        border = BorderStroke(1.dp, if (highlighted) Color(0xFF38BDF8).copy(alpha = 0.55f) else borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(icon, contentDescription = null, tint = if (highlighted) Color(0xFF38BDF8) else colors.textPrimary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = title,
                        color = colors.textPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = countLabel,
                color = colors.textSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
