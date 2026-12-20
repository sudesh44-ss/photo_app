package com.example.photo.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.MovieCreation
import androidx.compose.material.icons.outlined.PhotoAlbum
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.engine.creative.CreatedMediaResult
import com.example.photo.model.CollectionItem
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.AppImageLoader

data class SharedAlbumTarget(
    val momentId: Long,
    val title: String,
    val itemCount: Int,
    val coverItem: ScreenshotItem? = null
)

enum class MultiSelectCreateOption {
    ALBUM,
    VIDEO_MAKER,
    ANIMATION,
    COLLAGE,
    CINEMATIC_PHOTO
}

/**
 * Frosted Liquid Glass `+` (Add to / Create) Bottom Sheet opened from the multi-select top bar (`100516.jpg`).
 * Sections:
 * 1. `Create` (`Album`, `Video maker`, `Animation`, `Collage`, `Cinematic photo`)
 * 2. `Recent` (recently used albums or `"No items"`)
 * 3. `All albums` (collapsible `Shared` row + user albums for 1-tap batch insertion)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MultiSelectCreateSheet(
    selectedCount: Int,
    collections: List<CollectionItem>,
    recentCollectionIds: List<String>,
    sharedAlbums: List<SharedAlbumTarget>,
    albumCoverLookup: (CollectionItem) -> ScreenshotItem?,
    onCreateSelected: (MultiSelectCreateOption) -> Unit,
    onAddToCollection: (String) -> Unit,
    onAddToSharedAlbum: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val sheetFill = if (colors.isDark) Color(0xF60A0B0E) else colors.background
    val specularBorder = Brush.verticalGradient(
        colors = listOf(
            if (colors.isDark) Color.White.copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.14f),
            if (colors.isDark) Color.White.copy(alpha = 0.04f) else Color.Black.copy(alpha = 0.04f)
        )
    )

    val userAlbums = remember(collections) {
        collections.filter { !it.isAuto && !it.isFavoriteCollection && !it.isSavedCollection && !it.isTaggedCollection }
    }
    val recentAlbums = remember(userAlbums, recentCollectionIds) {
        recentCollectionIds.mapNotNull { id -> userAlbums.find { it.id == id } }.take(6)
    }
    var isSharedExpanded by remember { mutableStateOf(sharedAlbums.isNotEmpty()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = sheetShape,
        containerColor = Color.Transparent,
        scrimColor = Color.Black.copy(alpha = 0.62f),
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(sheetShape)
                .background(sheetFill)
                .border(1.dp, specularBorder, sheetShape)
                .imePadding()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .padding(horizontal = 18.dp, vertical = 10.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 4.dp, bottom = 12.dp)
                    .width(38.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(if (colors.isDark) Color.White.copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.20f))
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Add to or create",
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.2).sp
                    )
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.cardFill)
                        .border(1.dp, colors.border, CircleShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "$selectedCount selected",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = colors.textSecondary,
                            fontWeight = FontWeight.Medium
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 1. CREATE SECTION (100516.jpg)
            Text(
                text = "Create",
                style = MaterialTheme.typography.labelLarge.copy(
                    color = colors.textSecondary,
                    fontWeight = FontWeight.SemiBold
                ),
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
            LazyRow(
                contentPadding = PaddingValues(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(
                    listOf(
                        Triple(MultiSelectCreateOption.ALBUM, "Album", Icons.Outlined.PhotoAlbum),
                        Triple(MultiSelectCreateOption.VIDEO_MAKER, "Video maker", Icons.Outlined.MovieCreation),
                        Triple(MultiSelectCreateOption.ANIMATION, "Animation", Icons.Outlined.Animation),
                        Triple(MultiSelectCreateOption.COLLAGE, "Collage", Icons.Outlined.DashboardCustomize),
                        Triple(MultiSelectCreateOption.CINEMATIC_PHOTO, "Cinematic\nphoto", Icons.Rounded.AutoAwesome)
                    ),
                    key = { it.first.name }
                ) { (option, title, icon) ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .width(74.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                onDismiss()
                                onCreateSelected(option)
                            }
                            .padding(vertical = 6.dp, horizontal = 4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(colors.cardFill)
                                .border(1.dp, colors.border, RoundedCornerShape(16.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = title,
                                tint = colors.textPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = colors.textPrimary,
                                fontWeight = FontWeight.Medium,
                                lineHeight = 14.sp
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 10.dp),
                thickness = 1.dp,
                color = if (colors.isDark) Color(0xFF1E1E24) else colors.border
            )

            // 2. RECENT SECTION (100516.jpg)
            Text(
                text = "Recent",
                style = MaterialTheme.typography.labelLarge.copy(
                    color = colors.textSecondary,
                    fontWeight = FontWeight.SemiBold
                ),
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
            if (recentAlbums.isEmpty()) {
                Text(
                    text = "No items",
                    style = MaterialTheme.typography.bodySmall.copy(color = colors.textMuted),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp)
                )
            } else {
                LazyRow(
                    contentPadding = PaddingValues(vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(recentAlbums, key = { it.id }) { album ->
                        AlbumQuickChipCard(
                            title = album.name,
                            subtitle = "${album.imageCount} items",
                            coverItem = albumCoverLookup(album),
                            onClick = {
                                onDismiss()
                                onAddToCollection(album.id)
                            }
                        )
                    }
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 10.dp),
                thickness = 1.dp,
                color = if (colors.isDark) Color(0xFF1E1E24) else colors.border
            )

            // 3. ALL ALBUMS SECTION + COLLAPSIBLE SHARED ROW (100516.jpg)
            Text(
                text = "All albums",
                style = MaterialTheme.typography.labelLarge.copy(
                    color = colors.textSecondary,
                    fontWeight = FontWeight.SemiBold
                ),
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )

            // Collapsible Shared row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { isSharedExpanded = !isSharedExpanded }
                    .padding(horizontal = 6.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.cardFill)
                            .border(1.dp, colors.border, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Group,
                            contentDescription = "Shared albums",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Shared",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = colors.textPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        Text(
                            text = if (sharedAlbums.isEmpty()) "No shared albums yet" else "${sharedAlbums.size} shared album${if (sharedAlbums.size == 1) "" else "s"}",
                            style = MaterialTheme.typography.labelSmall.copy(color = colors.textSecondary)
                        )
                    }
                }
                Icon(
                    imageVector = if (isSharedExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (isSharedExpanded) "Collapse Shared" else "Expand Shared",
                    tint = colors.textSecondary
                )
            }

            AnimatedVisibility(
                visible = isSharedExpanded && sharedAlbums.isNotEmpty(),
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Column(
                    modifier = Modifier.padding(start = 10.dp, bottom = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    sharedAlbums.forEach { target ->
                        AlbumListInsertionRow(
                            title = target.title,
                            subtitle = "${target.itemCount} items • Shared",
                            coverItem = target.coverItem,
                            onClick = {
                                onDismiss()
                                onAddToSharedAlbum(target.momentId)
                            }
                        )
                    }
                }
            }

            if (userAlbums.isEmpty()) {
                Text(
                    text = "Tap Album above to create your first custom album",
                    style = MaterialTheme.typography.bodySmall.copy(color = colors.textMuted),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp)
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    userAlbums.forEach { album ->
                        AlbumListInsertionRow(
                            title = album.name,
                            subtitle = "${album.imageCount} items",
                            coverItem = albumCoverLookup(album),
                            onClick = {
                                onDismiss()
                                onAddToCollection(album.id)
                            }
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun AlbumQuickChipCard(
    title: String,
    subtitle: String,
    coverItem: ScreenshotItem?,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    Column(
        modifier = Modifier
            .width(100.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(2.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(96.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.cardFill)
                .border(1.dp, colors.border, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (coverItem != null) {
                AsyncImage(
                    model = ImageRequest.Builder(context).data(coverItem.toThumbModel()).size(240).build(),
                    imageLoader = AppImageLoader.get(context),
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(Icons.Outlined.CollectionsBookmark, null, tint = colors.textSecondary, modifier = Modifier.size(24.dp))
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium.copy(color = colors.textPrimary, fontWeight = FontWeight.Medium),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall.copy(color = colors.textSecondary),
            maxLines = 1
        )
    }
}

@Composable
private fun AlbumListInsertionRow(
    title: String,
    subtitle: String,
    coverItem: ScreenshotItem?,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(colors.cardFill)
                .border(1.dp, colors.border, RoundedCornerShape(11.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (coverItem != null) {
                AsyncImage(
                    model = ImageRequest.Builder(context).data(coverItem.toThumbModel()).size(160).build(),
                    imageLoader = AppImageLoader.get(context),
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(Icons.Outlined.PhotoAlbum, null, tint = colors.textSecondary, modifier = Modifier.size(20.dp))
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(color = colors.textSecondary),
                maxLines = 1
            )
        }
    }
}

/**
 * Prompts for a new album title and creates a Room album pre-populated with all selected items.
 */
@Composable
fun CreateAlbumFromSelectionDialog(
    selectedCount: Int,
    onConfirmCreate: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    var albumTitle by remember { mutableStateOf("") }

    com.example.photo.ui.components.GlimpseAlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (colors.isDark) Color(0xFF141416) else colors.background,
        title = {
            Text(
                text = "New Album ($selectedCount items)",
                color = colors.textPrimary,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            OutlinedTextField(
                value = albumTitle,
                onValueChange = { albumTitle = it },
                label = { Text("Album name") },
                placeholder = { Text("e.g. Goa Trip, College Memories") },
                singleLine = true,
                shape = RoundedCornerShape(AppRadii.card),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    focusedBorderColor = colors.textPrimary,
                    unfocusedBorderColor = colors.border,
                    cursorColor = colors.textPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                enabled = albumTitle.isNotBlank(),
                onClick = { onConfirmCreate(albumTitle.trim()) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primaryButtonFill,
                    contentColor = colors.primaryButtonContent
                )
            ) {
                Text("Create", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = colors.textSecondary)
            }
        }
    )
}

/**
 * Progress & completion modal shown while rendering 3D Parallax `Cinematic photo` MP4.
 */
@Composable
fun CinematicPhotoProgressDialog(
    isWorking: Boolean,
    progress: Float,
    result: CreatedMediaResult?,
    onOpenResult: (CreatedMediaResult) -> Unit,
    onShareResult: (CreatedMediaResult) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    com.example.photo.ui.components.GlimpseAlertDialog(
        onDismissRequest = { if (!isWorking) onDismiss() },
        containerColor = if (colors.isDark) Color(0xFF141416) else colors.background,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = colors.textPrimary, modifier = Modifier.size(20.dp))
                Text(
                    text = if (isWorking) "Creating Cinematic photo…" else if (result != null) "Cinematic photo saved" else "Creation failed",
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (isWorking) {
                    Text(
                        text = "Rendering 3D parallax depth zoom (3.5s MP4) on-device…",
                        color = colors.textSecondary,
                        fontSize = 13.sp
                    )
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape),
                        color = colors.textPrimary
                    )
                } else if (result != null) {
                    Text(
                        text = "Saved cleanly to Movies/Glimpse_Creations (${result.displayName})",
                        color = colors.textSecondary,
                        fontSize = 13.sp
                    )
                } else {
                    Text(
                        text = "Could not render Cinematic parallax video on this device.",
                        color = colors.textSecondary,
                        fontSize = 13.sp
                    )
                }
            }
        },
        confirmButton = {
            if (!isWorking && result != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        onClick = { onOpenResult(result); onDismiss() },
                        shape = CircleShape,
                        color = colors.cardFill,
                        border = BorderStroke(1.dp, colors.border)
                    ) {
                        Text(
                            text = "Open",
                            color = colors.textPrimary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Button(
                        onClick = { onShareResult(result); onDismiss() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primaryButtonFill,
                            contentColor = colors.primaryButtonContent
                        )
                    ) {
                        Text("Share")
                    }
                }
            } else if (!isWorking) {
                TextButton(onClick = onDismiss) { Text("Close", color = colors.textPrimary) }
            }
        },
        dismissButton = {
            if (!isWorking && result != null) {
                TextButton(onClick = onDismiss) { Text("Done", color = colors.textSecondary) }
            }
        }
    )
}
