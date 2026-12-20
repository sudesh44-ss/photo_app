package com.example.photo.ui.screens.creative

import android.view.ViewGroup
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.AppImageLoader
import java.io.File
import java.util.Locale

const val MAX_TIMELINE_CLIPS = 98

enum class ClipsPickerFilterTab(val label: String) {
    ALL("All"),
    IMAGES("Images"),
    VIDEOS("Videos")
}

data class ClipsFolderOption(
    val key: String,
    val label: String,
    val count: Int
)

object ClipsPickerHelper {
    const val KEY_ALL = "__all__"
    const val KEY_VIDEOS = "__videos__"
    const val KEY_CAMERA = "__camera__"
    const val KEY_SCREENSHOTS = "__screenshots__"
    const val KEY_WHATSAPP = "__whatsapp__"

    fun buildFolderOptions(items: List<ScreenshotItem>): List<ClipsFolderOption> {
        val out = mutableListOf(ClipsFolderOption(KEY_ALL, "All photos", items.size))

        val videoCount = items.count { it.isVideo }
        if (videoCount > 0) out.add(ClipsFolderOption(KEY_VIDEOS, "Videos", videoCount))

        val cameraCount = items.count { isCameraItem(it) }
        if (cameraCount > 0) out.add(ClipsFolderOption(KEY_CAMERA, "Camera", cameraCount))

        val ssCount = items.count { it.isScreenshot && !it.isVideo }
        if (ssCount > 0) out.add(ClipsFolderOption(KEY_SCREENSHOTS, "Screenshots", ssCount))

        val waCount = items.count { isWhatsAppItem(it) }
        if (waCount > 0) out.add(ClipsFolderOption(KEY_WHATSAPP, "WhatsApp", waCount))

        val coveredNames = setOf("camera", "screenshots", "whatsapp images", "whatsapp video")
        items
            .mapNotNull { it.bucketName?.trim()?.takeIf { name -> name.isNotEmpty() } }
            .groupingBy { it }
            .eachCount()
            .entries
            .filter { (name, _) -> name.lowercase(Locale.ROOT) !in coveredNames }
            .sortedByDescending { it.value }
            .forEach { (name, count) ->
                out.add(ClipsFolderOption("bucket:$name", name, count))
            }

        return out
    }

    fun filterItems(
        items: List<ScreenshotItem>,
        folderKey: String,
        tab: ClipsPickerFilterTab
    ): List<ScreenshotItem> {
        val folderFiltered = when {
            folderKey == KEY_ALL -> items
            folderKey == KEY_VIDEOS -> items.filter { it.isVideo }
            folderKey == KEY_CAMERA -> items.filter { isCameraItem(it) }
            folderKey == KEY_SCREENSHOTS -> items.filter { it.isScreenshot && !it.isVideo }
            folderKey == KEY_WHATSAPP -> items.filter { isWhatsAppItem(it) }
            folderKey.startsWith("bucket:") -> {
                val targetBucket = folderKey.removePrefix("bucket:")
                items.filter { it.bucketName.equals(targetBucket, ignoreCase = true) }
            }
            else -> items
        }
        return when (tab) {
            ClipsPickerFilterTab.ALL -> folderFiltered
            ClipsPickerFilterTab.IMAGES -> folderFiltered.filterNot { it.isVideo }
            ClipsPickerFilterTab.VIDEOS -> folderFiltered.filter { it.isVideo }
        }
    }

    fun formatDurationShort(durationMs: Long): String {
        val totalSec = (durationMs / 1000L).coerceAtLeast(1L)
        val m = totalSec / 60L
        val s = totalSec % 60L
        return String.format(Locale.US, "%d:%02d", m, s)
    }

    private fun isCameraItem(item: ScreenshotItem): Boolean {
        val b = item.bucketName.orEmpty().lowercase(Locale.ROOT)
        val p = item.filePath.lowercase(Locale.ROOT)
        return item.hasCameraExif || b == "camera" || p.contains("dcim/camera")
    }

    private fun isWhatsAppItem(item: ScreenshotItem): Boolean {
        val b = item.bucketName.orEmpty().lowercase(Locale.ROOT)
        val p = item.filePath.lowercase(Locale.ROOT)
        return b.contains("whatsapp") || p.contains("whatsapp")
    }
}

/**
 * Full-Screen Multi-Tab `All` / `Images` / `Videos` Media Picker (`100573.jpg`):
 * - Top Bar: `✕`, `All photos ⌄` Folder Dropdown, `✓` Confirm
 * - 3 Filter Tabs: `All`, `Images`, `Videos`
 * - 4-Column Grid with numbered top-right selection checkbox (`□` -> `1, 2, 3`) and bottom-right `⤢` expand preview
 * - Bottom Status Bar: `Select items (0/98)`
 */
@Composable
fun AddClipsPickerScreen(
    availableItems: List<ScreenshotItem>,
    maxSelection: Int = MAX_TIMELINE_CLIPS,
    onClose: () -> Unit,
    onConfirmSelection: (List<ScreenshotItem>) -> Unit
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val accentBlue = Color(0xFF3B82F6)
    val cappedMax = maxSelection.coerceIn(1, MAX_TIMELINE_CLIPS)

    val folderOptions = remember(availableItems) {
        ClipsPickerHelper.buildFolderOptions(availableItems)
    }
    var selectedFolderKey by remember { mutableStateOf(ClipsPickerHelper.KEY_ALL) }
    var showFolderDropdown by remember { mutableStateOf(false) }
    var activeTab by remember { mutableStateOf(ClipsPickerFilterTab.ALL) }
    val selectedOrderList = remember { mutableStateListOf<ScreenshotItem>() }
    var previewLightboxItem by remember { mutableStateOf<ScreenshotItem?>(null) }

    BackHandler {
        if (previewLightboxItem != null) {
            previewLightboxItem = null
        } else {
            onClose()
        }
    }

    val filteredItems = remember(availableItems, selectedFolderKey, activeTab) {
        ClipsPickerHelper.filterItems(availableItems, selectedFolderKey, activeTab)
    }
    val selectedFolderLabel = remember(folderOptions, selectedFolderKey) {
        folderOptions.find { it.key == selectedFolderKey }?.label ?: "All photos"
    }

    fun toggleSelect(item: ScreenshotItem) {
        val existingIdx = selectedOrderList.indexOfFirst { it.id == item.id }
        if (existingIdx >= 0) {
            selectedOrderList.removeAt(existingIdx)
        } else if (selectedOrderList.size < cappedMax) {
            selectedOrderList.add(item)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .navigationBarsPadding()
    ) {
        // 1. TOP BAR (`✕` + `All photos ⌄` Dropdown + `✓` Confirm)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(colors.cardFill)
                    .border(1.dp, colors.border, CircleShape)
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Close Picker", tint = colors.textPrimary, modifier = Modifier.size(19.dp))
            }

            Spacer(modifier = Modifier.width(12.dp))

            Box(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { showFolderDropdown = true }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = selectedFolderLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Switch folder", tint = colors.textPrimary, modifier = Modifier.size(20.dp))
                }

                DropdownMenu(
                    expanded = showFolderDropdown,
                    onDismissRequest = { showFolderDropdown = false },
                    modifier = Modifier.background(colors.surfaceElevated)
                ) {
                    folderOptions.forEach { folder ->
                        DropdownMenuItem(
                            text = {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = folder.label,
                                        color = if (folder.key == selectedFolderKey) accentBlue else colors.textPrimary,
                                        fontWeight = if (folder.key == selectedFolderKey) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Text(
                                        text = "${folder.count}",
                                        fontSize = 12.sp,
                                        color = colors.textSecondary
                                    )
                                }
                            },
                            onClick = {
                                selectedFolderKey = folder.key
                                showFolderDropdown = false
                            }
                        )
                    }
                }
            }

            IconButton(
                enabled = selectedOrderList.isNotEmpty(),
                onClick = { onConfirmSelection(selectedOrderList.toList()) },
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(if (selectedOrderList.isNotEmpty()) accentBlue else colors.cardFill)
                    .border(
                        1.dp,
                        if (selectedOrderList.isNotEmpty()) accentBlue else colors.border,
                        CircleShape
                    )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Confirm selection",
                    tint = if (selectedOrderList.isNotEmpty()) Color.White else colors.textMuted,
                    modifier = Modifier.size(19.dp)
                )
            }
        }

        // 2. 3-TAB MEDIA FILTER BAR (`All` | `Images` | `Videos` — 100573.jpg)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .border(BorderStroke(0.5.dp, colors.borderSubtle))
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ClipsPickerFilterTab.entries.forEach { tab ->
                val selected = activeTab == tab
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { activeTab = tab }
                        .padding(top = 8.dp)
                ) {
                    Text(
                        text = tab.label,
                        fontSize = 14.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) accentBlue else colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(7.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.52f)
                            .height(2.5.dp)
                            .clip(CircleShape)
                            .background(if (selected) accentBlue else Color.Transparent)
                    )
                }
            }
        }

        // 3. 4-COLUMN SELECTION GRID (`2.dp` spacing — 100573.jpg)
        if (filteredItems.isEmpty()) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text("No items in this view", color = colors.textSecondary, fontSize = 14.sp)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                items(filteredItems, key = { it.id }) { item ->
                    val selIdx = selectedOrderList.indexOfFirst { it.id == item.id }
                    val isSelected = selIdx >= 0
                    val model = remember(item.id, item.vaultFilePath, item.uri) {
                        item.vaultFilePath?.let { File(it) } ?: item.uri
                    }

                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .background(colors.cardFill)
                            .clickable { toggleSelect(item) }
                    ) {
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(model).size(280).build(),
                            imageLoader = AppImageLoader.get(context),
                            contentDescription = item.filename,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )

                        if (isSelected) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .border(2.dp, accentBlue)
                                    .background(accentBlue.copy(alpha = 0.14f))
                            )
                        }

                        // Top-right Selection Checkbox (`□` -> Numbered Blue Badge `1`, `2`, `3`)
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(5.dp)
                                .size(22.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isSelected) accentBlue else Color(0x66000000))
                                .border(
                                    1.5.dp,
                                    if (isSelected) accentBlue else Color.White.copy(alpha = 0.9f),
                                    RoundedCornerShape(6.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Text(
                                    text = "${selIdx + 1}",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // Bottom-left Video Duration Badge (`0:15 ▶`)
                        if (item.isVideo) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(4.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(Color(0xA8000000))
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(11.dp))
                                Text(
                                    text = ClipsPickerHelper.formatDurationShort(item.durationMs),
                                    color = Color.White,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        // Bottom-right `⤢` Expand Preview Button (`100573.jpg`)
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp)
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(0x99000000))
                                .clickable { previewLightboxItem = item },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.OpenInFull,
                                contentDescription = "Expand preview",
                                tint = Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }
        }

        // 4. BOTTOM STATUS COUNTER BAR (`Select items (0/98)` — 100573.jpg)
        Surface(
            color = colors.surfaceElevated,
            border = BorderStroke(0.5.dp, colors.borderSubtle),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Select items (${selectedOrderList.size}/$cappedMax)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )

                if (selectedOrderList.isNotEmpty()) {
                    Text(
                        text = "Clear",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accentBlue,
                        modifier = Modifier.clickable { selectedOrderList.clear() }
                    )
                }
            }
        }
    }

    // In-Picker Full-Screen Expand Preview (`⤢`) Lightbox
    val previewItem = previewLightboxItem
    if (previewItem != null) {
        PickerLightboxPreviewDialog(
            item = previewItem,
            isSelected = selectedOrderList.any { it.id == previewItem.id },
            onToggleSelect = { toggleSelect(previewItem) },
            onDismiss = { previewLightboxItem = null }
        )
    }
}

@Composable
private fun PickerLightboxPreviewDialog(
    item: ScreenshotItem,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val accentBlue = Color(0xFF3B82F6)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            if (item.isVideo) {
                val player = remember(item.uri) {
                    ExoPlayer.Builder(context).build().apply {
                        setMediaItem(MediaItem.fromUri(item.uri))
                        prepare()
                        playWhenReady = true
                    }
                }
                DisposableEffect(item.uri) {
                    onDispose { player.release() }
                }
                AndroidView(
                    factory = { ctx ->
                        com.example.photo.engine.player.UniversalPlayerFactory.inflateTexturePlayerView(
                            context = ctx,
                            resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                        ).apply {
                            this.player = player
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                val model = item.vaultFilePath?.let { File(it) } ?: item.uri
                AsyncImage(
                    model = ImageRequest.Builder(context).data(model).size(1440).build(),
                    imageLoader = AppImageLoader.get(context),
                    contentDescription = item.filename,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color(0x99000000))
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close preview", tint = Color.White)
                }

                Surface(
                    shape = CircleShape,
                    color = if (isSelected) accentBlue else Color(0x99000000),
                    border = BorderStroke(1.dp, if (isSelected) accentBlue else Color.White),
                    modifier = Modifier.clickable { onToggleSelect() }
                ) {
                    Text(
                        text = if (isSelected) "Selected ✓" else "Select",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}
