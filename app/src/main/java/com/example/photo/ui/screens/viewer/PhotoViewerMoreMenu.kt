package com.example.photo.ui.screens.viewer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import com.example.photo.engine.extensions.ImagePluginHost
import com.example.photo.engine.viewer.ViewerUtilities
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Cast
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LibraryAdd
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material.icons.rounded.AutoDelete
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MedicalInformation
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.viewer.ViewerExportFormat
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.LocalAppColors

/**
 * Clean 4-Action Single-Photo Viewer Bottom Bar (`100546.jpg`):
 * `Share` | `Edit` | `Delete` | `More ⋮`
 */
@Composable
fun PhotoViewerBottomBar(
    canEdit: Boolean,
    onShare: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    moreMenuContent: @Composable () -> Unit,
    onOpenMoreMenu: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.background)
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        ViewerBottomActionButton(
            icon = AppIcons.Share,
            label = "Share",
            onClick = onShare
        )
        if (canEdit) {
            ViewerBottomActionButton(
                icon = Icons.Outlined.Edit,
                label = "Edit",
                onClick = onEdit
            )
        }
        ViewerBottomActionButton(
            icon = AppIcons.Trash,
            label = "Delete",
            onClick = onDelete
        )
        Box {
            ViewerBottomActionButton(
                icon = AppIcons.MoreVert,
                label = "More",
                onClick = onOpenMoreMenu
            )
            moreMenuContent()
        }
    }
}

@Composable
private fun ViewerBottomActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(colors.cardFill)
                .border(1.dp, colors.borderSubtle, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = colors.textPrimary,
                modifier = Modifier.size(19.dp)
            )
        }
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = colors.textSecondary,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * Full 10-Action Single-Photo Viewer `More ⋮` Frosted Liquid Glass Menu (`100547.jpg`)
 * plus Glimpse library utilities cleanly grouped beneath a divider.
 */
@Composable
fun PhotoViewerMoreMenu(
    expanded: Boolean,
    item: ScreenshotItem,
    hasSimilarAction: Boolean,
    hasArchiveAction: Boolean,
    hasPermanentDeleteAction: Boolean,
    onDismiss: () -> Unit,
    onSetWallpaper: () -> Unit,
    onSetContactPicture: () -> Unit,
    onGlimpseLens: () -> Unit = {},
    onGoogleLens: () -> Unit,
    onGeneratePdfOrPpt: () -> Unit,
    onSuperDocuments: () -> Unit,
    onCopyToAlbum: () -> Unit,
    onMoveToAlbum: () -> Unit,
    onToggleHide: () -> Unit,
    onRename: () -> Unit,
    onSlideshow: () -> Unit,
    onFindSimilar: () -> Unit,
    onFindMatchingVibes: () -> Unit = {},
    onExtractAiPrompt: () -> Unit = {},
    onCleanWatermark: () -> Unit = {},
    onWatermarkStamp: () -> Unit = {},
    onAssignCategory: () -> Unit,
    onManageTags: () -> Unit,
    onImproveAnalysis: () -> Unit,
    onToggleArchive: () -> Unit,
    onAboutInfo: () -> Unit,
    onCopyImageToClipboard: () -> Unit,
    onCast: () -> Unit,
    onPrint: () -> Unit,
    onDeleteForever: () -> Unit,
    onRestoreRecycled: () -> Unit,
    onToggleAutoExpire: ((Boolean) -> Unit)? = null,
    onPinFloating: (() -> Unit)? = null,
    onCompareAdjacent: (() -> Unit)? = null,
    onSafeViewLock: (() -> Unit)? = null,
    onToggleEmergencyIce: ((Boolean) -> Unit)? = null,
    onRescanFaces: (() -> Unit)? = null,
    onOpenInFolder: (() -> Unit)? = null
) {
    val colors = LocalAppColors.current
    val menuContainerColor = if (!colors.isDark) Color(0xFFFDFDFE) else Color(0xEB0E0E11)

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        containerColor = menuContainerColor,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.verticalGradient(
                if (colors.isDark) listOf(Color(0x52FFFFFF), Color(0x18FFFFFF))
                else listOf(Color(0x28000000), Color(0x12000000))
            )
        ),
        modifier = Modifier
            .heightIn(max = 520.dp)
            .background(menuContainerColor, RoundedCornerShape(22.dp))
    ) {
        // 0. Quick Rename, Clip-Pin & Compare
        MoreMenuEntry(
            label = "Rename",
            icon = Icons.Rounded.DriveFileRenameOutline,
            onClick = { onDismiss(); onRename() }
        )
        if (!item.isRecycled && onOpenInFolder != null) {
            MoreMenuEntry(
                label = "Open in Folder",
                icon = Icons.Rounded.FolderOpen,
                onClick = { onDismiss(); onOpenInFolder() }
            )
        }
        if (!item.isRecycled && onPinFloating != null) {
            MoreMenuEntry(
                label = "Pin Floating Bubble",
                icon = Icons.Rounded.PushPin,
                onClick = { onDismiss(); onPinFloating() }
            )
        }
        if (!item.isRecycled && onCompareAdjacent != null) {
            MoreMenuEntry(
                label = "Compare Side-by-Side",
                icon = Icons.Rounded.Compare,
                onClick = { onDismiss(); onCompareAdjacent() }
            )
        }
        if (!item.isRecycled && onSafeViewLock != null) {
            MoreMenuEntry(
                label = "Safe-View Lock",
                icon = Icons.Outlined.Lock,
                onClick = { onDismiss(); onSafeViewLock() }
            )
        }
        HorizontalDivider(color = colors.borderSubtle, modifier = Modifier.padding(vertical = 2.dp))
        // 1. Set as wallpaper
        MoreMenuEntry(
            label = "Set as wallpaper",
            icon = Icons.Outlined.Wallpaper,
            onClick = { onDismiss(); onSetWallpaper() }
        )
        // 2. Set as contact profile picture
        MoreMenuEntry(
            label = "Set as contact profile picture",
            icon = Icons.Outlined.Person,
            onClick = { onDismiss(); onSetContactPicture() }
        )
        // 3. Glimpse Lens & Direct Google Lens
        MoreMenuEntry(
            label = "Glimpse Lens",
            icon = Icons.Outlined.DocumentScanner,
            onClick = { onDismiss(); onGlimpseLens() }
        )
        MoreMenuEntry(
            label = "Google Lens",
            icon = Icons.Rounded.CenterFocusStrong,
            onClick = { onDismiss(); onGoogleLens() }
        )
        // 4. Generate PDF/PPT (with subtle accent dot indicator matching 100547.jpg)
        DropdownMenuItem(
            text = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Generate PDF/PPT",
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFEF4444))
                    )
                }
            },
            leadingIcon = {
                Icon(Icons.Outlined.Description, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(20.dp))
            },
            colors = MenuDefaults.itemColors(textColor = colors.textPrimary, leadingIconColor = colors.textPrimary),
            onClick = { onDismiss(); onGeneratePdfOrPpt() }
        )
        // 5. Super Documents & AI Watermark Remover
        MoreMenuEntry(
            label = "Super Documents",
            icon = Icons.Outlined.AutoFixHigh,
            onClick = { onDismiss(); onSuperDocuments() }
        )
        if (!item.isVideo) {
            MoreMenuEntry(
                label = "Extract AI Prompt",
                icon = Icons.Outlined.AutoFixHigh,
                onClick = { onDismiss(); onExtractAiPrompt() }
            )
            MoreMenuEntry(
                label = "Clean Watermark",
                icon = Icons.Outlined.CleaningServices,
                onClick = { onDismiss(); onCleanWatermark() }
            )
        }
        MoreMenuEntry(
            label = "Watermark Stamp",
            icon = Icons.Outlined.AutoFixHigh,
            onClick = { onDismiss(); onWatermarkStamp() }
        )
        HorizontalDivider(color = colors.borderSubtle, modifier = Modifier.padding(vertical = 2.dp))
        // 6. Copy to album
        MoreMenuEntry(
            label = "Copy to album",
            icon = Icons.Outlined.LibraryAdd,
            onClick = { onDismiss(); onCopyToAlbum() }
        )
        // 7. Move to album
        MoreMenuEntry(
            label = "Move to album",
            icon = Icons.Outlined.Folder,
            onClick = { onDismiss(); onMoveToAlbum() }
        )
        // 8. Hide / Unhide
        MoreMenuEntry(
            label = if (item.isHidden) "Unhide" else "Hide",
            icon = if (item.isHidden) AppIcons.Visibility else AppIcons.VisibilityOff,
            onClick = { onDismiss(); onToggleHide() }
        )
        // 9. Slideshow
        MoreMenuEntry(
            label = "Slideshow",
            icon = Icons.Outlined.Slideshow,
            onClick = { onDismiss(); onSlideshow() }
        )

        HorizontalDivider(color = colors.borderSubtle, modifier = Modifier.padding(vertical = 2.dp))

        if (hasSimilarAction) {
            MoreMenuEntry(
                label = "Find Similar Images",
                icon = AppIcons.IntelligenceClassification,
                onClick = { onDismiss(); onFindSimilar() }
            )
        }
        MoreMenuEntry(
            label = "Find Similar Aesthetic / Outfit",
            icon = AppIcons.IntelligenceClassification,
            onClick = { onDismiss(); onFindMatchingVibes() }
        )
        MoreMenuEntry(
            label = "Manage Tags",
            icon = AppIcons.Tag,
            onClick = { onDismiss(); onManageTags() }
        )
        MoreMenuEntry(
            label = "Assign Category",
            icon = AppIcons.Categories,
            onClick = { onDismiss(); onAssignCategory() }
        )
        MoreMenuEntry(
            label = "About / Info",
            icon = Icons.Outlined.Info,
            onClick = { onDismiss(); onAboutInfo() }
        )
        MoreMenuEntry(
            label = "Copy image",
            icon = Icons.Outlined.ContentCopy,
            onClick = { onDismiss(); onCopyImageToClipboard() }
        )
        if (!item.isRecycled && !item.isVideo && onRescanFaces != null) {
            MoreMenuEntry(
                label = "Rescan Faces",
                icon = Icons.Rounded.FaceRetouchingNatural,
                onClick = { onDismiss(); onRescanFaces() }
            )
        }
        if (!item.isRecycled && onToggleEmergencyIce != null) {
            MoreMenuEntry(
                label = if (item.isEmergencyIce) "Remove Emergency ICE" else "Tag as Emergency ICE",
                icon = Icons.Rounded.MedicalInformation,
                tint = if (item.isEmergencyIce) Color(0xFFEF4444) else null,
                onClick = { onDismiss(); onToggleEmergencyIce(!item.isEmergencyIce) }
            )
        }
        if (!item.isRecycled && hasArchiveAction) {
            MoreMenuEntry(
                label = if (item.isArchived) "Unarchive" else "Archive",
                icon = AppIcons.Archive,
                onClick = { onDismiss(); onToggleArchive() }
            )
        }
        if (!item.isRecycled && onToggleAutoExpire != null && (item.ephemeralCategory != null || item.autoExpireEnabled)) {
            DropdownMenuItem(
                text = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Auto-Expire",
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Switch(
                            checked = item.autoExpireEnabled,
                            onCheckedChange = null,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.Black,
                                checkedTrackColor = Color(0xFFF59E0B)
                            )
                        )
                    }
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.AutoDelete,
                        contentDescription = null,
                        tint = if (item.autoExpireEnabled) Color(0xFFF59E0B) else colors.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                },
                colors = MenuDefaults.itemColors(textColor = colors.textPrimary, leadingIconColor = colors.textPrimary),
                onClick = {
                    onDismiss()
                    onToggleAutoExpire(!item.autoExpireEnabled)
                }
            )
        }
        MoreMenuEntry(
            label = "Cast",
            icon = Icons.Outlined.Cast,
            onClick = { onDismiss(); onCast() }
        )
        MoreMenuEntry(
            label = "Print",
            icon = Icons.Outlined.Print,
            onClick = { onDismiss(); onPrint() }
        )
        MoreMenuEntry(
            label = "Improve Analysis",
            icon = AppIcons.AboutDiagnostics,
            onClick = { onDismiss(); onImproveAnalysis() }
        )

        if (!item.isVideo && !item.isRecycled) {
            val menuContext = LocalContext.current
            val imagePlugins = remember(expanded) {
                if (expanded) ImagePluginHost.getInstalledImagePlugins(menuContext) else emptyList()
            }
            if (imagePlugins.isNotEmpty()) {
                HorizontalDivider(color = colors.borderSubtle, modifier = Modifier.padding(vertical = 2.dp))
                imagePlugins.forEach { plugin ->
                    val pluginBitmap = remember(plugin.packageName, plugin.activityName) {
                        runCatching { plugin.icon?.toBitmap(width = 64, height = 64)?.asImageBitmap() }.getOrNull()
                    }
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = plugin.label,
                                color = colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            if (pluginBitmap != null) {
                                Image(
                                    bitmap = pluginBitmap,
                                    contentDescription = plugin.label,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.AutoFixHigh,
                                    contentDescription = null,
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        },
                        colors = MenuDefaults.itemColors(textColor = colors.textPrimary),
                        onClick = {
                            onDismiss()
                            val shareableUri = ViewerUtilities.resolveShareableUri(menuContext, item)
                            ImagePluginHost.launchImagePlugin(menuContext, plugin, shareableUri)
                        }
                    )
                }
            }
        }

        if (item.isRecycled) {
            HorizontalDivider(color = colors.borderSubtle)
            MoreMenuEntry(
                label = "Restore",
                icon = AppIcons.Refresh,
                onClick = { onDismiss(); onRestoreRecycled() }
            )
            MoreMenuEntry(
                label = "Delete Forever",
                icon = AppIcons.Trash,
                tint = Color(0xFFEF4444),
                onClick = { onDismiss(); onDeleteForever() }
            )
        } else if (hasPermanentDeleteAction) {
            HorizontalDivider(color = colors.borderSubtle)
            MoreMenuEntry(
                label = "Delete from device",
                icon = Icons.Outlined.DeleteForever,
                tint = Color(0xFFEF4444),
                onClick = { onDismiss(); onDeleteForever() }
            )
        }
    }
}

@Composable
private fun MoreMenuEntry(
    label: String,
    icon: ImageVector,
    tint: Color? = null,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    val effectiveTint = tint ?: colors.textPrimary
    DropdownMenuItem(
        text = { Text(label, color = effectiveTint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(icon, contentDescription = null, tint = effectiveTint, modifier = Modifier.size(20.dp)) },
        colors = MenuDefaults.itemColors(textColor = effectiveTint, leadingIconColor = effectiveTint),
        onClick = onClick
    )
}

@Composable
fun PdfOrPptxExportDialog(
    initialTitle: String,
    isExporting: Boolean,
    onExportFormat: (ViewerExportFormat, String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    var titleDraft by remember(initialTitle) { mutableStateOf(initialTitle) }

    com.example.photo.ui.components.GlimpseAlertDialog(
        onDismissRequest = { if (!isExporting) onDismiss() },
        containerColor = colors.surfaceElevated,
        title = {
            Text("Generate PDF / PPT", color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Choose format & document name, then select your destination folder on the next step:",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
                OutlinedTextField(
                    value = titleDraft,
                    onValueChange = { titleDraft = it.take(48) },
                    enabled = !isExporting,
                    singleLine = true,
                    label = { Text("Document name") },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedBorderColor = colors.textPrimary,
                        unfocusedBorderColor = colors.border
                    )
                )
                if (isExporting) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Generating export...", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { onExportFormat(ViewerExportFormat.PDF, titleDraft) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.primaryButtonFill,
                                contentColor = colors.primaryButtonContent
                            )
                        ) {
                            Text("Save PDF", fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = { onExportFormat(ViewerExportFormat.PPTX, titleDraft) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, colors.border)
                        ) {
                            Text("Save PPTX", color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !isExporting, onClick = onDismiss) {
                Text("Close", color = colors.textSecondary)
            }
        }
    )
}

@Composable
fun RenameMediaDialog(
    currentFilename: String,
    existingSiblingNames: Set<String> = emptySet(),
    onConfirmRename: (String) -> Unit,
    onDismiss: () -> Unit
) {
    com.example.photo.ui.components.MediaRenameDialog(
        currentFilename = currentFilename,
        existingSiblingNames = existingSiblingNames,
        title = "Rename file",
        onConfirmRename = onConfirmRename,
        onDismiss = onDismiss
    )
}
