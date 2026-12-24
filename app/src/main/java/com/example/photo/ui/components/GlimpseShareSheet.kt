package com.example.photo.ui.components

import android.content.Context
import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.outlined.AutoAwesomeMosaic
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.GpsOff
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.engine.cloud.DirectPersonTarget
import com.example.photo.engine.cloud.DirectShareTargetsEngine
import com.example.photo.engine.cloud.ShareActivityTarget
import com.example.photo.engine.cloud.ShareAppDiscovery
import com.example.photo.engine.cloud.ShareAppGroup
import com.example.photo.engine.cloud.ShareFrequencyStore
import com.example.photo.engine.db.dao.PersonDao
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.AppImageLoader
import com.example.photo.util.MediaVideoThumbModel
import com.example.photo.util.PersistentThumbModel
import com.example.photo.util.QrLocalShareSession
import com.example.photo.util.QrShareServerEngine
import com.example.photo.util.ShareExportEngine
import com.example.photo.util.ShareHelper
import com.example.photo.util.SharePrepareOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class GlimpseShareCoordinator {
    var stagedItems by mutableStateOf<List<ScreenshotItem>?>(null)
        private set

    val isVisible: Boolean
        get() = !stagedItems.isNullOrEmpty()

    fun openShare(items: List<ScreenshotItem>) {
        if (items.isNotEmpty()) {
            stagedItems = items
        }
    }

    fun dismiss() {
        stagedItems = null
    }
}

val LocalShareCoordinator = compositionLocalOf<GlimpseShareCoordinator?> { null }

/**
 * Custom Frosted Liquid Glass Share Sheet (`100677.jpg` layout) replacing Android's system chooser:
 * - Header + Preview Stage with Inline `✎` Quick Edit badge
 * - Privacy & Quality toggles (`Strip Location / EXIF`, `Balanced 1080p`, `Share as ZIP`)
 * - Row 1: Direct Person Targets & AI Face-to-Contact suggestions with corner app badges
 * - Native Glimpse Quick-Action Chips (`Copy Image`, `Create Collage`, `Hide in Vault`, `Save Copy`, `QR Share`)
 * - Usage-Ranked 5-Column Installed Apps Grid with `▾` Multi-Activity Sub-Target Picker
 * - Bottom `More / System Share` fallback pill
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlimpseShareSheet(
    items: List<ScreenshotItem>,
    personDao: PersonDao?,
    defaultStripMetadata: Boolean = true,
    onQuickEdit: (ScreenshotItem) -> Unit,
    onCreateCollage: (List<ScreenshotItem>) -> Unit,
    onHideInVault: (List<ScreenshotItem>) -> Unit,
    onDismiss: () -> Unit
) {
    if (items.isEmpty()) return

    val context = LocalContext.current
    val colors = LocalAppColors.current
    val isDark = colors.isDark
    val scope = rememberCoroutineScope()

    val sheetBg = if (isDark) Color(0xFF141416) else Color(0xFFFFFFFF)
    val cardBg = if (isDark) Color(0xFF1B1C24) else Color(0xFFF3F4F6)
    val cardBorder = if (isDark) Color(0x28FFFFFF) else Color(0x18000000)

    var stripExifLocation by remember(items, defaultStripMetadata) { mutableStateOf(defaultStripMetadata) }
    var balancedQuality by remember { mutableStateOf(false) }
    var shareAsZip by remember(items.size) { mutableStateOf(false) }
    var isPreparingExport by remember { mutableStateOf(false) }

    var expandedMultiTargetGroup by remember { mutableStateOf<ShareAppGroup?>(null) }
    var qrSession by remember { mutableStateOf<QrLocalShareSession?>(null) }
    var compressVideoTarget by remember { mutableStateOf<ScreenshotItem?>(null) }
    var compressTargetDurationMs by remember { mutableStateOf(15_000L) }

    val hasAnyImages = remember(items) { items.any { !it.isVideo } }
    val allPhotosForCollage = remember(items) { items.size in 2..4 && items.all { !it.isVideo } }
    val totalSizeLabel = remember(items) {
        val bytes = items.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        if (bytes > 0L) ShareExportEngine.formatTotalBytes(bytes) else ""
    }
    val headerTitle = remember(items, totalSizeLabel) {
        when {
            items.size == 1 && items.first().isVideo -> {
                if (totalSizeLabel.isNotEmpty()) "Sharing video • $totalSizeLabel" else "Sharing video"
            }
            items.size == 1 -> {
                if (totalSizeLabel.isNotEmpty()) "Sharing image • $totalSizeLabel" else "Sharing image"
            }
            totalSizeLabel.isNotEmpty() -> "Sharing ${items.size} items • $totalSizeLabel"
            else -> "Sharing ${items.size} items"
        }
    }

    val effectiveMime = remember(items, shareAsZip) {
        if (shareAsZip && items.size >= 2) {
            "application/zip"
        } else if (items.all { it.isVideo }) {
            "video/*"
        } else {
            ShareHelper.resolveCommonMimeType(context, items)
        }
    }

    var rankedApps by remember(effectiveMime, items.size, shareAsZip) {
        mutableStateOf(
            com.example.photo.engine.cloud.ShareTargetRepository.getCachedRankedTargets(
                context = context,
                mimeType = effectiveMime,
                isMultiple = items.size > 1 && !shareAsZip
            ).orEmpty()
        )
    }
    var directTargets by remember(effectiveMime, items.size, shareAsZip) {
        mutableStateOf(
            com.example.photo.engine.cloud.ShareTargetRepository.buildInstantMessagingDirectTargets(rankedApps)
        )
    }

    LaunchedEffect(items, effectiveMime) {
        val groups = withContext(Dispatchers.IO) {
            com.example.photo.engine.cloud.ShareTargetRepository.getOrQueryShareApps(
                context = context,
                mimeType = effectiveMime,
                isMultiple = items.size > 1 && !shareAsZip
            )
        }
        rankedApps = groups
        if (directTargets.isEmpty()) {
            directTargets = com.example.photo.engine.cloud.ShareTargetRepository.buildInstantMessagingDirectTargets(groups)
        }
        directTargets = DirectShareTargetsEngine.loadDirectTargets(
            context = context,
            personDao = personDao,
            imageIds = items.filter { !it.isVideo }.map { it.id },
            mimeType = effectiveMime,
            rankedApps = groups
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            qrSession?.stop()
        }
    }

    fun dispatchShareToTarget(
        packageName: String?,
        activityName: String?,
        shortcutId: String? = null,
        useSystemChooser: Boolean = false
    ) {
        if (isPreparingExport) return
        scope.launch {
            isPreparingExport = true
            try {
                val options = SharePrepareOptions(
                    stripExifLocation = stripExifLocation,
                    balancedQuality = balancedQuality,
                    shareAsZip = shareAsZip
                )
                val payload = ShareExportEngine.prepareItemsForShare(context, items, options)
                if (!packageName.isNullOrBlank()) {
                    ShareFrequencyStore.fromContext(context).recordShare(packageName)
                }
                if (useSystemChooser || packageName.isNullOrBlank()) {
                    ShareHelper.launchSystemChooserForPayload(context, payload)
                } else {
                    val intent = ShareExportEngine.buildTargetedShareIntent(
                        context = context,
                        payload = payload,
                        packageName = packageName,
                        activityName = activityName,
                        shortcutId = shortcutId
                    )
                    runCatching {
                        context.startActivity(intent)
                    }.onFailure {
                        // Clean fallback to package-scoped intent without explicit sub-activity
                        val fallbackIntent = ShareExportEngine.buildTargetedShareIntent(
                            context = context,
                            payload = payload,
                            packageName = packageName,
                            activityName = null,
                            shortcutId = null
                        )
                        runCatching { context.startActivity(fallbackIntent) }
                            .onFailure { ShareHelper.launchSystemChooserForPayload(context, payload) }
                    }
                }
                onDismiss()
            } catch (e: Exception) {
                Toast.makeText(context, "Share failed: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
            } finally {
                isPreparingExport = false
            }
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = sheetShape,
        containerColor = Color.Transparent,
        scrimColor = if (isDark) Color.Black.copy(alpha = 0.72f) else Color.Black.copy(alpha = 0.45f),
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(sheetShape)
                .background(sheetBg)
                .border(1.dp, cardBorder, sheetShape)
                .imePadding()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                )
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Handle pill
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(38.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(colors.textSecondary.copy(alpha = 0.35f))
            )

            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = headerTitle,
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close share sheet",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            // 1. Preview Stage + Inline Quick Edit Badge
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                if (items.size == 1) {
                    SharePreviewThumbCard(
                        item = items.first(),
                        sizeDp = 128.dp,
                        showEditButton = true,
                        onEditClick = {
                            onDismiss()
                            onQuickEdit(items.first())
                        }
                    )
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp)
                    ) {
                        items(items, key = { it.id }) { mediaItem ->
                            SharePreviewThumbCard(
                                item = mediaItem,
                                sizeDp = 104.dp,
                                showEditButton = mediaItem.id == items.first().id,
                                onEditClick = {
                                    onDismiss()
                                    onQuickEdit(mediaItem)
                                }
                            )
                        }
                    }
                }
            }

            // 2. Prominent Frosted Liquid Glass Metadata Privacy Toggle Card + Option Pills
            if (hasAnyImages) {
                val shieldGreen = Color(0xFF10B981)
                val cardShape = RoundedCornerShape(20.dp)
                val privacyCardBg = if (stripExifLocation) {
                    if (isDark) Color(0xFF0E1B16) else Color(0xFFECFDF5)
                } else {
                    cardBg
                }
                val privacyCardBorder = if (stripExifLocation) {
                    shieldGreen.copy(alpha = 0.55f)
                } else {
                    cardBorder
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(cardShape)
                        .background(privacyCardBg)
                        .border(1.dp, privacyCardBorder, cardShape)
                        .clickable { stripExifLocation = !stripExifLocation }
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(
                                if (stripExifLocation) shieldGreen.copy(alpha = 0.18f)
                                else colors.textSecondary.copy(alpha = 0.14f)
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.GpsOff,
                            contentDescription = "Remove Metadata",
                            tint = if (stripExifLocation) shieldGreen else colors.textSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Remove Metadata",
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (stripExifLocation) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(shieldGreen.copy(alpha = 0.2f))
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "Protected",
                                        color = if (isDark) Color(0xFF34D399) else Color(0xFF047857),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                        Text(
                            text = if (stripExifLocation) {
                                "GPS location, camera info & timestamps will be stripped"
                            } else {
                                "Original photo with full EXIF & location will be shared"
                            },
                            color = colors.textSecondary,
                            fontSize = 11.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Switch(
                        checked = stripExifLocation,
                        onCheckedChange = { stripExifLocation = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = shieldGreen,
                            uncheckedThumbColor = colors.textSecondary,
                            uncheckedTrackColor = if (isDark) Color(0xFF23252D) else Color(0xFFE5E7EB)
                        )
                    )
                }
            }

            if (hasAnyImages || items.size >= 2) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (hasAnyImages) {
                        item(key = "quality_balanced") {
                            ShareOptionToggleChip(
                                icon = Icons.Outlined.Compress,
                                label = if (balancedQuality) "Balanced 1080p" else "Original Quality",
                                selected = balancedQuality,
                                onClick = { balancedQuality = !balancedQuality }
                            )
                        }
                    }
                    if (items.size >= 2) {
                        item(key = "bundle_zip") {
                            ShareOptionToggleChip(
                                icon = Icons.Outlined.FolderZip,
                                label = "Share as ZIP",
                                selected = shareAsZip,
                                onClick = { shareAsZip = !shareAsZip }
                            )
                        }
                    }
                }
            }

            // 3. Direct Person Targets & AI Face-to-Contact Suggestions Row
            if (directTargets.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Direct People & Quick Contacts",
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(directTargets, key = { it.id }) { target ->
                            DirectTargetAvatarItem(
                                target = target,
                                onClick = {
                                    dispatchShareToTarget(
                                        packageName = target.packageName,
                                        activityName = target.activityName,
                                        shortcutId = target.shortcutId
                                    )
                                }
                            )
                        }
                    }
                }
            }

            // 4. Native Glimpse Quick-Action Chips Row
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (hasAnyImages && items.firstOrNull { !it.isVideo } != null) {
                    item(key = "action_copy") {
                        val copyTarget = items.first { !it.isVideo }
                        NativeShareActionChip(
                            icon = Icons.Outlined.ContentCopy,
                            label = "Copy Image",
                            onClick = {
                                scope.launch {
                                    val ok = ShareExportEngine.copyPrimaryItemToClipboard(
                                        context = context,
                                        item = copyTarget,
                                        stripExifLocation = stripExifLocation
                                    )
                                    Toast.makeText(
                                        context,
                                        if (ok) "Copied clean image to clipboard" else "Copy not supported for this file",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    if (ok) onDismiss()
                                }
                            }
                        )
                    }
                }
                if (allPhotosForCollage) {
                    item(key = "action_collage") {
                        NativeShareActionChip(
                            icon = Icons.Outlined.AutoAwesomeMosaic,
                            label = "Create Collage",
                            onClick = {
                                onDismiss()
                                onCreateCollage(items)
                            }
                        )
                    }
                }
                val firstVideoItem = items.firstOrNull { it.isVideo }
                if (firstVideoItem != null) {
                    item(key = "action_compress_video") {
                        NativeShareActionChip(
                            icon = Icons.Outlined.Compress,
                            label = "Compress Video",
                            onClick = {
                                val retriever = android.media.MediaMetadataRetriever()
                                val dur = runCatching {
                                    retriever.setDataSource(context, firstVideoItem.uri)
                                    retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)
                                        ?.toLongOrNull() ?: 15_000L
                                }.getOrDefault(15_000L)
                                runCatching { retriever.release() }
                                compressTargetDurationMs = dur.coerceAtLeast(2_000L)
                                compressVideoTarget = firstVideoItem
                            }
                        )
                    }
                }
                item(key = "action_hide") {
                    NativeShareActionChip(
                        icon = Icons.Outlined.VisibilityOff,
                        label = "Hide in Vault",
                        onClick = {
                            onDismiss()
                            onHideInVault(items)
                        }
                    )
                }
                item(key = "action_save") {
                    NativeShareActionChip(
                        icon = Icons.Outlined.Download,
                        label = "Save Copy",
                        onClick = {
                            scope.launch {
                                isPreparingExport = true
                                val savedCount = ShareExportEngine.exportItemsToDeviceDownloads(
                                    context = context,
                                    items = items,
                                    options = SharePrepareOptions(
                                        stripExifLocation = stripExifLocation,
                                        balancedQuality = balancedQuality,
                                        shareAsZip = shareAsZip
                                    )
                                )
                                isPreparingExport = false
                                Toast.makeText(
                                    context,
                                    if (savedCount > 0) "Saved $savedCount file(s) to Downloads/Glimpse"
                                    else "Unable to save copy",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    )
                }
                item(key = "action_qr") {
                    NativeShareActionChip(
                        icon = Icons.Outlined.QrCode2,
                        label = "QR Share",
                        onClick = {
                            scope.launch {
                                isPreparingExport = true
                                val prepared = ShareExportEngine.prepareItemsForShare(
                                    context = context,
                                    items = items,
                                    options = SharePrepareOptions(
                                        stripExifLocation = stripExifLocation,
                                        balancedQuality = balancedQuality,
                                        shareAsZip = items.size >= 2 || shareAsZip
                                    )
                                )
                                val session = QrShareServerEngine.startSession(context, prepared)
                                isPreparingExport = false
                                if (session != null) {
                                    qrSession?.stop()
                                    qrSession = session
                                } else {
                                    Toast.makeText(context, "Unable to start local QR share server", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    )
                }
            }

            // 5. Usage-Ranked 5-Column Installed Apps Grid
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(cardBg)
                    .border(1.dp, cardBorder, RoundedCornerShape(20.dp))
                    .padding(horizontal = 10.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Share to Apps",
                        color = colors.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (isPreparingExport) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = colors.textPrimary
                        )
                    }
                }

                val rows = remember(rankedApps) { rankedApps.chunked(5) }
                if (rows.isEmpty()) {
                    Text(
                        text = "Loading share targets...",
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                    )
                } else {
                    rows.forEach { rowGroups ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowGroups.forEach { group ->
                                ShareAppGridTile(
                                    group = group,
                                    onClick = {
                                        if (group.hasMultipleSubTargets) {
                                            expandedMultiTargetGroup = group
                                        } else {
                                            dispatchShareToTarget(
                                                packageName = group.packageName,
                                                activityName = group.primaryTarget.activityName
                                            )
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            repeat(5 - rowGroups.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // 6. System Share Fallback Pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(cardBg)
                    .border(1.dp, cardBorder, CircleShape)
                    .clickable {
                        dispatchShareToTarget(
                            packageName = null,
                            activityName = null,
                            useSystemChooser = true
                        )
                    }
                    .padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.OpenInNew,
                    contentDescription = null,
                    tint = colors.textPrimary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Share via System Sheet...",
                    color = colors.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }

    // Multi-Activity Sub-Target Picker Dialog (e.g., Instagram Chats / Feed / Stories)
    expandedMultiTargetGroup?.let { group ->
        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = { expandedMultiTargetGroup = null },
            containerColor = sheetBg,
            title = {
                Text(
                    text = "Share to ${group.appLabel}",
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    group.targets.forEach { target ->
                        val bmp = remember(target.packageName, target.activityName) {
                            (target.icon ?: group.primaryIcon)?.toComposeImageBitmap()
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(cardBg)
                                .border(1.dp, cardBorder, RoundedCornerShape(14.dp))
                                .clickable {
                                    expandedMultiTargetGroup = null
                                    dispatchShareToTarget(
                                        packageName = target.packageName,
                                        activityName = target.activityName
                                    )
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp,
                                    contentDescription = target.activityLabel,
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                )
                            }
                            Text(
                                text = target.activityLabel,
                                color = colors.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { expandedMultiTargetGroup = null }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    // Local Offline Wi-Fi / Hotspot QR Share Dialog
    qrSession?.let { activeQr ->
        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = {
                activeQr.stop()
                qrSession = null
            },
            containerColor = sheetBg,
            title = {
                Text(
                    text = "QR Local Share",
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (activeQr.isLanReachable) {
                            "Scan this QR code from any nearby phone on the same Wi-Fi or Hotspot to download instantly."
                        } else {
                            "Turn on Hotspot or connect both phones to the same Wi-Fi"
                        },
                        color = colors.textSecondary,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                    if (activeQr.isLanReachable && activeQr.shareUrl.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .size(210.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color.White)
                                .padding(14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val n = activeQr.qrMatrix.size
                                val cell = size.width / n.toFloat()
                                for (y in 0 until n) {
                                    for (x in 0 until n) {
                                        if (activeQr.qrMatrix[x, y]) {
                                            drawRect(
                                                color = Color.Black,
                                                topLeft = Offset(x * cell, y * cell),
                                                size = Size(cell + 0.5f, cell + 0.5f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(cardBg)
                                .border(1.dp, cardBorder, RoundedCornerShape(12.dp))
                                .clickable {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("QR Share URL", activeQr.shareUrl))
                                    Toast.makeText(context, "Copied local transfer URL", Toast.LENGTH_SHORT).show()
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = activeQr.shareUrl,
                                color = colors.textPrimary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = "Copy URL",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        activeQr.stop()
                        qrSession = null
                    }
                ) {
                    Text("Close", color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }

    compressVideoTarget?.let { targetVideo ->
        com.example.photo.ui.screens.player.VideoCompressorDialog(
            sourceUri = targetVideo.uri,
            baseTitle = targetVideo.filename.substringBeforeLast("."),
            durationMs = compressTargetDurationMs,
            sourceWidth = targetVideo.width,
            sourceHeight = targetVideo.height,
            saveToMovies = false,
            onDismiss = { compressVideoTarget = null },
            onCompressed = { compressed ->
                compressVideoTarget = null
                val mb = String.format(java.util.Locale.US, "%.1f MB", compressed.outputBytes / (1024.0 * 1024.0))
                Toast.makeText(context, "Compressed to $mb — ready to share", Toast.LENGTH_SHORT).show()
                val shareIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "video/mp4"
                    putExtra(android.content.Intent.EXTRA_STREAM, compressed.uri)
                    addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                runCatching {
                    context.startActivity(android.content.Intent.createChooser(shareIntent, "Share Compressed Video"))
                }
                onDismiss()
            }
        )
    }
}

@Composable
private fun SharePreviewThumbCard(
    item: ScreenshotItem,
    sizeDp: androidx.compose.ui.unit.Dp,
    showEditButton: Boolean,
    onEditClick: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(20.dp)
    val model = remember(item.id, item.isVideo, item.vaultFilePath, item.uri) {
        if (item.isVideo) {
            MediaVideoThumbModel(item.id, item.uri, item.filePath)
        } else {
            PersistentThumbModel(
                id = item.id,
                uri = item.uri,
                filePath = item.filePath,
                isHidden = item.isHidden,
                vaultFilePath = item.vaultFilePath,
                thumbnailPath = item.thumbnailPath
            )
        }
    }

    Box(
        modifier = Modifier
            .size(sizeDp)
            .clip(shape)
            .background(if (colors.isDark) Color(0xFF1A1A20) else Color(0xFFE5E7EB))
            .border(1.dp, colors.border, shape)
    ) {
        AsyncImage(
            model = remember(model) {
                ImageRequest.Builder(context)
                    .data(model)
                    .size(AppImageLoader.GRID_THUMB_SIZE, AppImageLoader.GRID_THUMB_SIZE)
                    .allowHardware(true)
                    .crossfade(false)
                    .build()
            },
            imageLoader = AppImageLoader.get(context),
            contentDescription = item.filename,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        if (item.isVideo) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(11.dp)
                    )
                    Text(
                        text = PeekMediaPayload.formatPeekDuration(item.durationMs),
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
        if (showEditButton) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(7.dp)
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(colors.primaryButtonFill)
                    .border(1.5.dp, if (colors.isDark) Color.Black else Color.White, CircleShape)
                    .clickable(onClick = onEditClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = "Quick Edit before sharing",
                    tint = colors.primaryButtonContent,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun ShareOptionToggleChip(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    val bg = when {
        selected && colors.isDark -> Color(0xFF1D4ED8).copy(alpha = 0.28f)
        selected -> Color(0xFFDBEAFE)
        colors.isDark -> Color(0xFF14141A)
        else -> Color(0xFFF3F4F6)
    }
    val borderColor = when {
        selected -> Color(0xFF3B82F6)
        colors.isDark -> Color(0x28FFFFFF)
        else -> Color(0x16000000)
    }
    val fg = when {
        selected && colors.isDark -> Color(0xFF93C5FD)
        selected -> Color(0xFF1D4ED8)
        else -> colors.textPrimary
    }
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, borderColor, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = if (selected) Icons.Rounded.Check else icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = label,
            color = fg,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun NativeShareActionChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (colors.isDark) Color(0xFF17171F) else Color(0xFFF3F4F6))
            .border(1.dp, if (colors.isDark) Color(0x28FFFFFF) else Color(0x18000000), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = colors.textPrimary,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = label,
            color = colors.textPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun DirectTargetAvatarItem(
    target: DirectPersonTarget,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val appBmp = remember(target.id, target.packageName, target.activityName) {
        com.example.photo.engine.cloud.ShareTargetRepository.getOrDecodeIcon(
            component = android.content.ComponentName(target.packageName, target.activityName.orEmpty()),
            drawable = target.appIcon,
            sizePx = 72
        ) ?: target.appIcon?.toComposeImageBitmap(64)
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .width(66.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp)
    ) {
        Box(modifier = Modifier.size(56.dp)) {
            val avatarModel: Any? = target.contactPhotoUri
                ?: target.faceAvatarPath?.takeIf { File(it).exists() }?.let { File(it) }
            if (avatarModel != null) {
                AsyncImage(
                    model = remember(avatarModel) {
                        ImageRequest.Builder(context)
                            .data(avatarModel)
                            .size(160, 160)
                            .allowHardware(true)
                            .crossfade(false)
                            .build()
                    },
                    imageLoader = AppImageLoader.get(context),
                    contentDescription = target.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .border(
                            1.5.dp,
                            if (target.isAiFaceMatch) Color(0xFF3B82F6) else colors.border,
                            CircleShape
                        )
                )
            } else if (appBmp != null) {
                Image(
                    bitmap = appBmp,
                    contentDescription = target.displayName,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(if (colors.isDark) Color(0xFF23232C) else Color(0xFFE5E7EB)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = target.displayName.take(1).uppercase(),
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                }
            }

            // Corner 20.dp App Badge
            if (appBmp != null && avatarModel != null) {
                Image(
                    bitmap = appBmp,
                    contentDescription = target.badgeAppLabel,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .border(1.5.dp, if (colors.isDark) Color.Black else Color.White, CircleShape)
                )
            }
        }

        Text(
            text = if (target.isAiFaceMatch) "Send to ${target.displayName}" else target.displayName,
            color = colors.textPrimary,
            fontSize = 11.sp,
            fontWeight = if (target.isAiFaceMatch) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 2,
            lineHeight = 13.sp,
            textAlign = TextAlign.Center,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ShareAppGridTile(
    group: ShareAppGroup,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val appBmp = remember(group.packageName, group.primaryTarget.activityName) {
        com.example.photo.engine.cloud.ShareTargetRepository.getOrDecodeIcon(
            component = android.content.ComponentName(group.packageName, group.primaryTarget.activityName),
            drawable = group.primaryIcon,
            sizePx = 96
        ) ?: group.primaryIcon?.toComposeImageBitmap(96)
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(if (colors.isDark) Color(0xFF1D1D24) else Color.White),
            contentAlignment = Alignment.Center
        ) {
            if (appBmp != null) {
                Image(
                    bitmap = appBmp,
                    contentDescription = group.appLabel,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(14.dp))
                )
            } else {
                Icon(
                    imageVector = Icons.Outlined.Share,
                    contentDescription = group.appLabel,
                    tint = colors.textPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = group.appLabel,
                color = colors.textPrimary,
                fontSize = 10.sp,
                lineHeight = 12.sp,
                maxLines = 2,
                textAlign = TextAlign.Center,
                overflow = TextOverflow.Ellipsis
            )
            if (group.hasMultipleSubTargets) {
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = "More activities",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}

private fun Drawable.toComposeImageBitmap(sizePx: Int = 128): ImageBitmap? {
    return runCatching {
        if (this is BitmapDrawable && bitmap != null && !bitmap.isRecycled) {
            return bitmap.asImageBitmap()
        }
        val w = intrinsicWidth.coerceAtLeast(1).coerceAtMost(sizePx)
        val h = intrinsicHeight.coerceAtLeast(1).coerceAtMost(sizePx)
        val targetW = if (w > 1) w else sizePx
        val targetH = if (h > 1) h else sizePx
        val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        setBounds(0, 0, canvas.width, canvas.height)
        draw(canvas)
        bmp.asImageBitmap()
    }.getOrNull()
}
