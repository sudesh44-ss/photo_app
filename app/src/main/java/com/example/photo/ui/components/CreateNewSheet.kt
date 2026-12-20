package com.example.photo.ui.components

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Animation
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.DriveFolderUpload
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.MovieCreation
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.AppImageLoader
import com.example.photo.util.PersistentThumbModel

enum class CreateNewAction {
    ALBUM,
    COLLAGE,
    VIDEO_MAKER,
    ANIMATION_GIF,
    PDF_DOCUMENT,
    MOODS,
    PROMPT_STUDIO,
    SWIPE_ORGANIZER,
    IMPORT_GOOGLE_PHOTOS,
    IMPORT_OTHER
}

/**
 * Glimpse AMOLED Liquid Glass Modal Bottom Sheet opened from the Collections `+` FAB.
 * Contains Section 1 ("Create new": 6 local on-device creative tools) and Section 2 ("Get photos").
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateNewSheet(
    onDismiss: () -> Unit,
    onActionSelected: (CreateNewAction) -> Unit
) {
    val colors = LocalAppColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val sheetFill = if (colors.isDark) Color(0xF50B0B0E) else Color(0xFFFFFFFF)
    val specularBorder = Brush.verticalGradient(
        colors = listOf(
            if (colors.isDark) Color.White.copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.14f),
            if (colors.isDark) Color.White.copy(alpha = 0.04f) else Color.Black.copy(alpha = 0.04f)
        )
    )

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
                    .padding(top = 4.dp, bottom = 14.dp)
                    .width(38.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(if (colors.isDark) Color.White.copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.20f))
            )

            Text(
                text = "Create new",
                style = MaterialTheme.typography.titleMedium.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.2).sp
                ),
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))

            CreateSheetRow(
                icon = Icons.Outlined.CreateNewFolder,
                title = "Album",
                subtitle = "Organize selected photos & screenshots",
                onClick = {
                    onDismiss()
                    onActionSelected(CreateNewAction.ALBUM)
                }
            )
            CreateSheetRow(
                icon = Icons.Outlined.DashboardCustomize,
                title = "Collage",
                subtitle = "Combine 2–9 items in custom templates",
                onClick = {
                    onDismiss()
                    onActionSelected(CreateNewAction.COLLAGE)
                }
            )
            CreateSheetRow(
                icon = Icons.Outlined.MovieCreation,
                title = "Video maker",
                subtitle = "Export MP4 highlight reel offline",
                badgeText = "New",
                onClick = {
                    onDismiss()
                    onActionSelected(CreateNewAction.VIDEO_MAKER)
                }
            )
            CreateSheetRow(
                icon = Icons.Outlined.Animation,
                title = "Animation",
                subtitle = "Turn photos or bursts into looping GIF",
                onClick = {
                    onDismiss()
                    onActionSelected(CreateNewAction.ANIMATION_GIF)
                }
            )
            CreateSheetRow(
                icon = Icons.Outlined.PictureAsPdf,
                title = "PDF Document",
                subtitle = "Merge study notes, bills & IDs to A4 PDF",
                onClick = {
                    onDismiss()
                    onActionSelected(CreateNewAction.PDF_DOCUMENT)
                }
            )
            CreateSheetRow(
                icon = Icons.Outlined.AutoAwesome,
                title = "Moods",
                subtitle = "Apply aesthetic color LUT into a new album",
                onClick = {
                    onDismiss()
                    onActionSelected(CreateNewAction.MOODS)
                }
            )
            CreateSheetRow(
                icon = Icons.Outlined.AutoAwesome,
                title = "Prompt Studio",
                subtitle = "Extract exact style-transfer AI prompt from any photo",
                badgeText = "AI",
                onClick = {
                    onDismiss()
                    onActionSelected(CreateNewAction.PROMPT_STUDIO)
                }
            )
            CreateSheetRow(
                icon = Icons.Outlined.Layers,
                title = "Swipe Organizer",
                subtitle = "Sort & clean photos fast with card swipes",
                onClick = {
                    onDismiss()
                    onActionSelected(CreateNewAction.SWIPE_ORGANIZER)
                }
            )

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 10.dp),
                thickness = 1.dp,
                color = if (colors.isDark) Color(0xFF1E1E24) else colors.border
            )

            Text(
                text = "Get photos",
                style = MaterialTheme.typography.titleMedium.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.2).sp
                ),
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))

            CreateSheetRow(
                icon = Icons.Outlined.CloudDownload,
                title = "Import from Google Photos",
                subtitle = "Select cloud photos & albums to save offline in Glimpse",
                badgeText = "Cloud",
                onClick = {
                    onDismiss()
                    onActionSelected(CreateNewAction.IMPORT_GOOGLE_PHOTOS)
                }
            )
            CreateSheetRow(
                icon = Icons.Outlined.DriveFolderUpload,
                title = "Import from other places",
                subtitle = "Downloads, SD Card, USB Drive or Files",
                onClick = {
                    onDismiss()
                    onActionSelected(CreateNewAction.IMPORT_OTHER)
                }
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

/**
 * Shared AMOLED Frosted Liquid Glass pill shown during active Google Photos cloud media offline import.
 */
@Composable
fun GooglePhotosImportProgressPill(
    message: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(Color(0xEB111116))
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(Color.White.copy(alpha = 0.42f), Color.White.copy(alpha = 0.14f))
                ),
                shape = CircleShape
            )
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(15.dp),
            color = Color.White,
            strokeWidth = 2.dp
        )
        Text(
            text = message,
            style = MaterialTheme.typography.labelMedium.copy(
                color = Color.White,
                fontWeight = FontWeight.Medium
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CreateSheetRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badgeText: String? = null,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(if (colors.isDark) Color(0x16FFFFFF) else Color(0x0A000000))
                .border(1.dp, if (colors.isDark) Color(0x24FFFFFF) else Color(0x18000000), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = colors.textPrimary,
                modifier = Modifier.size(22.dp)
            )
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Medium
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (badgeText != null) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (colors.isDark) Color(0x28FFFFFF) else Color(0x18000000))
                            .border(
                                1.dp,
                                if (colors.isDark) Color(0x40FFFFFF) else Color(0x24000000),
                                CircleShape
                            )
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = colors.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 10.sp
                            )
                        )
                    }
                }
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = colors.textSecondary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Upgraded New Album / Collection dialog supporting title, optional description,
 * and optional inline multi-photo selection to populate the album on creation.
 */
@Composable
fun CreateAlbumWithPickerDialog(
    availableItems: List<ScreenshotItem>,
    onDismiss: () -> Unit,
    onCreate: (name: String, description: String, selectedIds: Set<Long>) -> Unit
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    val previewCandidates = remember(availableItems) { availableItems.take(24) }

    com.example.photo.ui.components.GlimpseAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "New Album",
                color = colors.textPrimary,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Album Name", color = colors.textSecondary) },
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
                Spacer(modifier = Modifier.height(AppSpacing.sm))
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (Optional)", color = colors.textSecondary) },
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
                if (previewCandidates.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = if (selectedIds.isEmpty()) "Add Photos (Optional)" else "${selectedIds.size} selected",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = colors.textSecondary,
                            fontWeight = FontWeight.Medium
                        )
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(previewCandidates, key = { it.id }) { item ->
                            val isSelected = item.id in selectedIds
                            val model = remember(item.id, item.thumbnailPath, item.uri) {
                                item.toThumbModel()
                            }
                            Box(
                                modifier = Modifier
                                    .size(62.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) colors.textPrimary else colors.border,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable {
                                        selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                                    }
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context).data(model).size(180).build(),
                                    imageLoader = AppImageLoader.get(context),
                                    contentDescription = item.filename,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (isSelected) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color.Black.copy(alpha = 0.35f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Check,
                                            contentDescription = "Selected",
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onCreate(name.trim(), description.trim(), selectedIds)
                    }
                },
                enabled = name.isNotBlank(),
                shape = CircleShape,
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
        },
        shape = RoundedCornerShape(AppRadii.cardLarge),
        containerColor = if (!colors.isDark) Color(0xFFFFFFFF) else colors.surfaceElevated,
        modifier = Modifier.border(
            1.dp,
            if (!colors.isDark) Color(0x1F000000) else colors.border,
            RoundedCornerShape(AppRadii.cardLarge)
        )
    )
}

internal fun ScreenshotItem.toThumbModel(): PersistentThumbModel = PersistentThumbModel(
    id = id,
    uri = uri,
    filePath = filePath,
    isHidden = isHidden,
    vaultFilePath = vaultFilePath,
    thumbnailPath = thumbnailPath
)

/**
 * Reusable AMOLED Liquid Glass multi-photo selector shared by Collage, Highlight Reel, GIF, PDF & Moods.
 */
@Composable
fun CreativeMultiPhotoPickerBody(
    title: String,
    subtitle: String,
    items: List<ScreenshotItem>,
    minSelection: Int,
    maxSelection: Int,
    initialSelectedIds: List<Long> = emptyList(),
    confirmLabel: String = "Continue",
    onBack: () -> Unit,
    onConfirmSelection: (List<ScreenshotItem>) -> Unit
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    var orderedIds by remember(initialSelectedIds) { mutableStateOf(initialSelectedIds) }
    val itemById = remember(items) { items.associateBy { it.id } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .padding(top = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassIconButton(
                icon = AppIcons.ArrowBack,
                onClick = onBack,
                contentDescription = "Back"
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                )
                Text(
                    text = "$subtitle • ${orderedIds.size}/$maxSelection",
                    style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
                )
            }
            Button(
                onClick = {
                    val chosen = orderedIds.mapNotNull { itemById[it] }
                    if (chosen.size >= minSelection) onConfirmSelection(chosen)
                },
                enabled = orderedIds.size in minSelection..maxSelection,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primaryButtonFill,
                    contentColor = colors.primaryButtonContent
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(confirmLabel, fontWeight = FontWeight.SemiBold)
            }
        }

        if (items.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No media available in library yet", color = colors.textSecondary)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                items(items, key = { it.id }) { item ->
                    val orderIdx = orderedIds.indexOf(item.id)
                    val isSelected = orderIdx >= 0
                    val model = remember(item.id, item.thumbnailPath, item.uri) {
                        item.toThumbModel()
                    }
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .border(
                                width = if (isSelected) 2.dp else 0.5.dp,
                                color = if (isSelected) colors.textPrimary else colors.border,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                orderedIds = when {
                                    isSelected -> orderedIds - item.id
                                    orderedIds.size < maxSelection -> orderedIds + item.id
                                    else -> orderedIds
                                }
                            }
                    ) {
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(model).size(320).build(),
                            imageLoader = AppImageLoader.get(context),
                            contentDescription = item.filename,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isSelected) colors.primaryButtonFill else Color.Black.copy(alpha = 0.48f)
                                )
                                .border(1.dp, Color.White.copy(alpha = 0.72f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Text(
                                    text = "${orderIdx + 1}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = colors.primaryButtonContent,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    )
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = null,
                                    tint = Color.Transparent,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
