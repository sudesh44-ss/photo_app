package com.example.photo.ui.screens.settings

import android.app.Activity
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.engine.storage.CleanupMediaItem
import com.example.photo.engine.storage.SpaceManagerEngine
import com.example.photo.engine.storage.SpaceManagerSnapshot
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.components.EmptyState
import com.example.photo.ui.components.GlassPill
import com.example.photo.ui.components.GlassPrimaryButton
import com.example.photo.ui.components.GlassTopBar
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.ui.theme.PastelCoralRose
import com.example.photo.ui.theme.PastelLavenderViolet
import com.example.photo.ui.theme.PastelMintEmerald
import com.example.photo.ui.theme.PastelSkyCyan
import com.example.photo.ui.theme.PastelWarmAmber
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class SpaceCleanupBucket(val title: String, val emptyMsg: String) {
    ALL_IMAGES("Images", "No images found on device."),
    ALL_VIDEOS("Videos", "No videos found on device."),
    LARGE_FILES("Large Files", "No large files found on device."),
    WHATSAPP("WhatsApp Media", "No WhatsApp images, videos, or media files found."),
    LARGE_VIDEOS("Large Videos (> 50 MB)", "No videos larger than 50 MB found on device."),
    APKS_DOWNLOADS("APKs & Downloads", "No downloaded APK installers or large downloads found."),
    OLD_SCREENSHOTS("Old Screenshots (> 30 Days)", "No screenshots older than 30 days waiting to be reviewed.")
}

/**
 * Real device Space Manager styled in Glimpse's Frosted Liquid Glass design system
 * across Light Mode and AMOLED `#000000` Dark Mode.
 */
@Composable
fun SpaceManagerScreen(
    snapshot: SpaceManagerSnapshot,
    duplicateItems: List<ScreenshotItem>,
    similarItems: List<ScreenshotItem>,
    isAnalyzing: Boolean,
    onRefreshMetrics: () -> Unit,
    onOpenSimilarPhotos: () -> Unit,
    onOpenCompressPhotos: () -> Unit,
    onOpenOldMedia: () -> Unit,
    onOpenDuplicates: () -> Unit,
    onPlayLargeVideo: (CleanupMediaItem) -> Unit,
    onClearThumbnailCache: () -> Unit,
    onMoveScreenshotsToRecycleBin: (Set<Long>) -> Unit,
    onMediaStoreDeletedOrTrashed: () -> Unit,
    onBackClick: () -> Unit,
    allMediaItems: List<ScreenshotItem> = emptyList(),
    onArchiveItems: (Set<Long>) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val scope = rememberCoroutineScope()

    var activeBucket by remember { mutableStateOf<SpaceCleanupBucket?>(null) }
    var showRecommendedSheet by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        onRefreshMetrics()
    }

    val trashDeleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            Toast.makeText(context, "Freed storage via system Trash", Toast.LENGTH_SHORT).show()
            onMediaStoreDeletedOrTrashed()
            onRefreshMetrics()
        }
    }

    val requestTrashUris: (List<Uri>) -> Unit = { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val sender = SpaceManagerEngine.requestTrashOrDeleteUris(context, uris)
                if (sender != null) {
                    trashDeleteLauncher.launch(IntentSenderRequest.Builder(sender).build())
                } else {
                    Toast.makeText(context, "Removed ${uris.size} item(s)", Toast.LENGTH_SHORT).show()
                    onMediaStoreDeletedOrTrashed()
                    onRefreshMetrics()
                }
            }
        }
    }

    BackHandler(enabled = activeBucket != null || showRecommendedSheet) {
        when {
            activeBucket != null -> activeBucket = null
            showRecommendedSheet -> showRecommendedSheet = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = "Space Manager",
                onBackClick = onBackClick,
                actions = {
                    IconButton(onClick = onRefreshMetrics, enabled = !isAnalyzing) {
                        if (isAnalyzing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = colors.textPrimary
                            )
                        } else {
                            Icon(
                                imageVector = AppIcons.Refresh,
                                contentDescription = "Refresh Storage",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            )

            LazyColumn(
                contentPadding = PaddingValues(
                    start = AppSpacing.md,
                    end = AppSpacing.md,
                    top = AppSpacing.sm,
                    bottom = AppSpacing.subScreenBottomPadding
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                // 1. Real StatFs + MediaStore Hero Storage Status Card
                item(key = "hero_storage") {
                    StorageStatusHeroCard(
                        snapshot = snapshot,
                        onCleanRecommendedClick = { showRecommendedSheet = true }
                    )
                }

                // 1b. Smart Storage Habit Insights & 1-Tap Auto-Clean Rules
                item(key = "storage_habit_insights") {
                    StorageHabitInsightsCard(
                        items = allMediaItems,
                        onArchiveOtpScreenshots = { ids ->
                            onArchiveItems(ids)
                            Toast.makeText(
                                context,
                                "Archived ${ids.size} old OTP & payment screenshots",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        onTrashDuplicateWhatsapp = { ids ->
                            onMoveScreenshotsToRecycleBin(ids)
                            Toast.makeText(
                                context,
                                "Moved ${ids.size} duplicate WhatsApp forwards to Recycle Bin",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    )
                }

                // 1c. 4 Clickable Storage Breakdown Folders (Images, Videos, Large Files, Apps & System)
                item(key = "storage_breakdown_folders_row1") {
                    val st = snapshot.storageStatus
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SpaceSmartCleanupCard(
                            title = "Images",
                            subtitle = "${allMediaItems.count { !it.isVideo }} items",
                            badge = "${(st.imagesFraction * 100f).toInt()}%",
                            countAndSize = SpaceManagerEngine.formatSpaceSize(st.imagesBytes),
                            icon = androidx.compose.material.icons.Icons.Rounded.PhotoLibrary,
                            accentColor = PastelSkyCyan,
                            lightIconTint = Color(0xFF0284C7),
                            onClick = { activeBucket = SpaceCleanupBucket.ALL_IMAGES },
                            modifier = Modifier.weight(1f)
                        )
                        SpaceSmartCleanupCard(
                            title = "Videos",
                            subtitle = "${snapshot.largeVideos.size}+ videos",
                            badge = "${(st.videosFraction * 100f).toInt()}%",
                            countAndSize = SpaceManagerEngine.formatSpaceSize(st.videosBytes),
                            icon = AppIcons.VideoPlay,
                            accentColor = PastelLavenderViolet,
                            lightIconTint = Color(0xFF7C3AED),
                            onClick = { activeBucket = SpaceCleanupBucket.ALL_VIDEOS },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item(key = "storage_breakdown_folders_row2") {
                    val st = snapshot.storageStatus
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SpaceSmartCleanupCard(
                            title = "Large Files",
                            subtitle = "${snapshot.apkAndDownloadItems.size + snapshot.largeVideos.size} items",
                            badge = "${(st.largeFilesFraction * 100f).toInt()}%",
                            countAndSize = SpaceManagerEngine.formatSpaceSize(st.largeFilesBytes),
                            icon = AppIcons.Document,
                            accentColor = PastelMintEmerald,
                            lightIconTint = Color(0xFF059669),
                            onClick = { activeBucket = SpaceCleanupBucket.LARGE_FILES },
                            modifier = Modifier.weight(1f)
                        )
                        SpaceSmartCleanupCard(
                            title = "Apps & System",
                            subtitle = "Open Android Storage",
                            badge = "${(st.systemFraction * 100f).toInt()}%",
                            countAndSize = SpaceManagerEngine.formatSpaceSize(st.appsAndSystemBytes),
                            icon = AppIcons.Settings,
                            accentColor = PastelWarmAmber,
                            lightIconTint = Color(0xFFD97706),
                            onClick = {
                                val launched = runCatching {
                                    context.startActivity(
                                        android.content.Intent(android.provider.Settings.ACTION_INTERNAL_STORAGE_SETTINGS)
                                    )
                                }.isSuccess
                                if (!launched) {
                                    Toast.makeText(context, "System storage settings unavailable", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // 2. Smart Media Cleanup (2x2 Frosted Grid matching Smart Collections)
                item(key = "smart_media_header") {
                    SectionTitleRow(
                        title = "Smart Media Cleanup",
                        subtitle = "Visual AI & storage optimization"
                    )
                }

                item(key = "smart_media_grid_row1") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SpaceSmartCleanupCard(
                            title = "Similar Photos",
                            subtitle = "Keep best & clean rest",
                            badge = "Auto",
                            countAndSize = "${snapshot.similarCount} items • ${SpaceManagerEngine.formatSpaceSize(snapshot.similarReclaimableBytes)}",
                            icon = AppIcons.Sparkles,
                            accentColor = PastelSkyCyan,
                            lightIconTint = Color(0xFF0284C7),
                            onClick = onOpenSimilarPhotos,
                            modifier = Modifier.weight(1f)
                        )
                        SpaceSmartCleanupCard(
                            title = "Compress (3+ MB)",
                            subtitle = "Save ~${SpaceManagerEngine.formatSpaceSize(snapshot.largePhotosEstimatedSaveBytes)}",
                            badge = "Auto",
                            countAndSize = "${snapshot.largePhotosCount} items • ${SpaceManagerEngine.formatSpaceSize(snapshot.largePhotosTotalBytes)}",
                            icon = AppIcons.Sparkle,
                            accentColor = PastelMintEmerald,
                            lightIconTint = Color(0xFF059669),
                            onClick = onOpenCompressPhotos,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item(key = "smart_media_grid_row2") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SpaceSmartCleanupCard(
                            title = "Old Media (3+ Mo)",
                            subtitle = "Date & Year timeline",
                            badge = "Auto",
                            countAndSize = "${snapshot.oldMediaCount} items • ${SpaceManagerEngine.formatSpaceSize(snapshot.oldMediaTotalBytes)}",
                            icon = AppIcons.History,
                            accentColor = PastelLavenderViolet,
                            lightIconTint = Color(0xFF7C3AED),
                            onClick = onOpenOldMedia,
                            modifier = Modifier.weight(1f)
                        )
                        SpaceSmartCleanupCard(
                            title = "Exact Duplicates",
                            subtitle = "Remove identical copies",
                            badge = "Auto",
                            countAndSize = "${snapshot.duplicatesCount} items • ${SpaceManagerEngine.formatSpaceSize(snapshot.duplicatesReclaimableBytes)}",
                            icon = AppIcons.Copy,
                            accentColor = PastelWarmAmber,
                            lightIconTint = Color(0xFFD97706),
                            onClick = onOpenDuplicates,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // 3. Device & App Media Cleanup Rows
                item(key = "device_cleanup_header") {
                    SectionTitleRow(
                        title = "Device & App Media Cleanup",
                        subtitle = "Scoped MediaStore & Trash safe"
                    )
                }

                item(key = "row_whatsapp") {
                    DeviceCleanupRowCard(
                        icon = AppIcons.Feed,
                        accentColor = PastelMintEmerald,
                        lightIconTint = Color(0xFF059669),
                        title = "WhatsApp Media",
                        subtitle = "${snapshot.whatsappItems.size} files in WhatsApp folders",
                        sizeText = SpaceManagerEngine.formatSpaceSize(snapshot.whatsappTotalBytes),
                        onClick = { activeBucket = SpaceCleanupBucket.WHATSAPP }
                    )
                }

                item(key = "row_large_videos") {
                    DeviceCleanupRowCard(
                        icon = AppIcons.VideoPlay,
                        accentColor = PastelLavenderViolet,
                        lightIconTint = Color(0xFF7C3AED),
                        title = "Large Videos (> 50 MB)",
                        subtitle = "${snapshot.largeVideos.size} heavy video${if (snapshot.largeVideos.size == 1) "" else "s"}",
                        sizeText = SpaceManagerEngine.formatSpaceSize(snapshot.largeVideosTotalBytes),
                        onClick = { activeBucket = SpaceCleanupBucket.LARGE_VIDEOS }
                    )
                }

                item(key = "row_apks_downloads") {
                    DeviceCleanupRowCard(
                        icon = AppIcons.Download,
                        accentColor = PastelWarmAmber,
                        lightIconTint = Color(0xFFD97706),
                        title = "APKs & Downloads",
                        subtitle = "${snapshot.apkAndDownloadItems.size} installers & downloaded files",
                        sizeText = SpaceManagerEngine.formatSpaceSize(snapshot.apkAndDownloadsTotalBytes),
                        onClick = { activeBucket = SpaceCleanupBucket.APKS_DOWNLOADS }
                    )
                }

                item(key = "row_old_screenshots") {
                    DeviceCleanupRowCard(
                        icon = AppIcons.ScanningLibrary,
                        accentColor = PastelCoralRose,
                        lightIconTint = Color(0xFFE11D48),
                        title = "Old Screenshots",
                        subtitle = "${snapshot.oldScreenshots.size} screenshots older than 30 days",
                        sizeText = SpaceManagerEngine.formatSpaceSize(snapshot.oldScreenshotsTotalBytes),
                        onClick = { activeBucket = SpaceCleanupBucket.OLD_SCREENSHOTS }
                    )
                }
            }
        }

        // Review & Clean Recommended Confirmation Overlay
        if (showRecommendedSheet) {
            CleanRecommendedOverlay(
                snapshot = snapshot,
                duplicateItems = duplicateItems,
                similarItems = similarItems,
                onConfirmClean = { includeDupes, includeSimilarExtra, includeOldShots, includeThumbCache ->
                    showRecommendedSheet = false
                    val urisToTrash = mutableListOf<Uri>()
                    val idsForLocalRecycle = mutableSetOf<Long>()
                    if (includeDupes) {
                        duplicateItems.forEach { urisToTrash += it.uri; idsForLocalRecycle += it.id }
                    }
                    if (includeSimilarExtra) {
                        similarItems.filter { it.similarGroupId != null }
                            .groupBy { it.similarGroupId!! }
                            .values
                            .forEach { grp ->
                                val bestId = com.example.photo.engine.ingestion.SimilarityGroupingEngine.selectBestShotId(grp)
                                grp.filter { it.id != bestId }.forEach { urisToTrash += it.uri; idsForLocalRecycle += it.id }
                            }
                    }
                    if (includeOldShots) {
                        snapshot.oldScreenshots.forEach { urisToTrash += it.uri; idsForLocalRecycle += it.id }
                    }
                    if (includeThumbCache) {
                        onClearThumbnailCache()
                    }
                    if (idsForLocalRecycle.isNotEmpty()) {
                        onMoveScreenshotsToRecycleBin(idsForLocalRecycle)
                    } else if (urisToTrash.isNotEmpty()) {
                        requestTrashUris(urisToTrash.distinct())
                    } else if (includeThumbCache) {
                        Toast.makeText(context, "Cleared thumbnail cache", Toast.LENGTH_SHORT).show()
                        onRefreshMetrics()
                    }
                },
                onOpenCompressPhotos = {
                    showRecommendedSheet = false
                    onOpenCompressPhotos()
                },
                onDismiss = { showRecommendedSheet = false }
            )
        }

        // Device Bucket Cleanup Drilldown Overlay (WhatsApp, Large Videos, APKs & Downloads, Old Screenshots)
        activeBucket?.let { bucket ->
            val cleanupList: List<CleanupMediaItem> = remember(bucket, snapshot, allMediaItems) {
                when (bucket) {
                    SpaceCleanupBucket.ALL_IMAGES -> allMediaItems.filter { !it.isVideo }.map {
                        CleanupMediaItem(
                            id = it.id,
                            uri = it.uri,
                            displayName = it.filename,
                            mimeType = it.originalMimeType ?: "image/jpeg",
                            relativePath = it.originalRelativePath ?: "",
                            sizeBytes = it.sizeBytes,
                            dateAddedMs = it.dateAdded,
                            isImage = true
                        )
                    }
                    SpaceCleanupBucket.ALL_VIDEOS -> snapshot.largeVideos
                    SpaceCleanupBucket.LARGE_FILES -> (snapshot.largeVideos + snapshot.apkAndDownloadItems)
                        .distinctBy { it.id }
                        .sortedByDescending { it.sizeBytes }
                    SpaceCleanupBucket.WHATSAPP -> snapshot.whatsappItems
                    SpaceCleanupBucket.LARGE_VIDEOS -> snapshot.largeVideos
                    SpaceCleanupBucket.APKS_DOWNLOADS -> snapshot.apkAndDownloadItems
                    SpaceCleanupBucket.OLD_SCREENSHOTS -> snapshot.oldScreenshots.map {
                        CleanupMediaItem(
                            id = it.id,
                            uri = it.uri,
                            displayName = it.filename,
                            mimeType = it.originalMimeType ?: "image/png",
                            relativePath = it.originalRelativePath ?: "Pictures/Screenshots",
                            sizeBytes = it.sizeBytes,
                            dateAddedMs = it.dateAdded,
                            isImage = true
                        )
                    }
                }
            }
            CleanupBucketDetailOverlay(
                bucket = bucket,
                items = cleanupList,
                onPlayVideo = onPlayLargeVideo,
                onTrashSelected = { chosen ->
                    activeBucket = null
                    requestTrashUris(chosen.map { it.uri })
                },
                onDismiss = { activeBucket = null }
            )
        }
    }
}

@Composable
private fun StorageStatusHeroCard(
    snapshot: SpaceManagerSnapshot,
    onCleanRecommendedClick: () -> Unit
) {
    val colors = LocalAppColors.current
    val st = snapshot.storageStatus
    val cardShape = RoundedCornerShape(AppRadii.cardLarge)
    val usedPercent = if (st.totalBytes > 0L) {
        ((st.usedBytes.toDouble() / st.totalBytes.toDouble()) * 100.0).toInt().coerceIn(0, 100)
    } else 0
    val emerald = Color(0xFF34D399)
    val trackBg = colors.border.copy(alpha = 0.25f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(colors.cardFillBrush)
            .border(1.dp, colors.cardBorderBrush, cardShape)
            .padding(AppSpacing.md),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header Row with XX% Used Pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Storage Status",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${SpaceManagerEngine.formatSpaceSize(st.usedBytes)} of ${SpaceManagerEngine.formatSpaceSize(st.totalBytes)} used",
                    style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
                )
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (colors.isDark) Color(0xFF23252C) else Color(0xFFEEEFF3))
                    .padding(horizontal = 11.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "$usedPercent% Used",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                )
            }
        }

        // Visual Split Row: Donut Ring Chart + Vertical Percentage Legend
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier.size(116.dp),
                    contentAlignment = Alignment.Center
                ) {
                    androidx.compose.foundation.Canvas(modifier = Modifier.size(116.dp)) {
                        val strokePx = 14.dp.toPx()
                        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(
                            width = strokePx,
                            cap = androidx.compose.ui.graphics.StrokeCap.Butt
                        )
                        drawArc(
                            color = trackBg,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = stroke
                        )
                        var startAngle = -90f
                        val slices = listOf(
                            st.imagesFraction to PastelSkyCyan,
                            st.videosFraction to PastelLavenderViolet,
                            st.largeFilesFraction to PastelMintEmerald,
                            st.systemFraction to PastelWarmAmber
                        )
                        slices.forEach { (frac, col) ->
                            if (frac > 0.005f) {
                                val sweep = (frac.coerceIn(0f, 1f) * 360f)
                                drawArc(
                                    color = col,
                                    startAngle = startAngle,
                                    sweepAngle = sweep,
                                    useCenter = false,
                                    style = stroke
                                )
                                startAngle += sweep
                            }
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = SpaceManagerEngine.formatSpaceSize(st.usedBytes),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                fontSize = 13.5.sp
                            )
                        )
                        Text(
                            text = "of ${SpaceManagerEngine.formatSpaceSize(st.totalBytes)}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = colors.textSecondary,
                                fontSize = 9.5.sp
                            )
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(emerald.copy(alpha = 0.14f))
                        .padding(horizontal = 9.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "${SpaceManagerEngine.formatSpaceSize(st.availableBytes)} Free",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (colors.isDark) emerald else Color(0xFF059669),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.sp
                        )
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StorageLegendItem("Images", "${SpaceManagerEngine.formatSpaceSize(st.imagesBytes)} • ${(st.imagesFraction * 100f).toInt()}%", PastelSkyCyan)
                StorageLegendItem("Videos", "${SpaceManagerEngine.formatSpaceSize(st.videosBytes)} • ${(st.videosFraction * 100f).toInt()}%", PastelLavenderViolet)
                StorageLegendItem("Large Files", "${SpaceManagerEngine.formatSpaceSize(st.largeFilesBytes)} • ${(st.largeFilesFraction * 100f).toInt()}%", PastelMintEmerald)
                StorageLegendItem("Apps & System", "${SpaceManagerEngine.formatSpaceSize(st.appsAndSystemBytes)} • ${(st.systemFraction * 100f).toInt()}%", PastelWarmAmber)
            }
        }

        // Compact Segmented Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .background(trackBg)
        ) {
            if (st.imagesFraction > 0.005f) {
                Box(modifier = Modifier.weight(st.imagesFraction.coerceAtLeast(0.01f)).fillMaxHeight().background(PastelSkyCyan))
            }
            if (st.videosFraction > 0.005f) {
                Box(modifier = Modifier.weight(st.videosFraction.coerceAtLeast(0.01f)).fillMaxHeight().background(PastelLavenderViolet))
            }
            if (st.largeFilesFraction > 0.005f) {
                Box(modifier = Modifier.weight(st.largeFilesFraction.coerceAtLeast(0.01f)).fillMaxHeight().background(PastelMintEmerald))
            }
            if (st.systemFraction > 0.005f) {
                Box(modifier = Modifier.weight(st.systemFraction.coerceAtLeast(0.01f)).fillMaxHeight().background(PastelWarmAmber))
            }
            val usedSum = (st.imagesFraction + st.videosFraction + st.largeFilesFraction + st.systemFraction).coerceIn(0f, 1f)
            Spacer(modifier = Modifier.weight((1f - usedSum).coerceAtLeast(0.01f)))
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            GlassPrimaryButton(
                text = "Clean Recommended (${SpaceManagerEngine.formatSpaceSize(snapshot.recommendedReclaimableBytes)})",
                icon = AppIcons.Sparkles,
                onClick = onCleanRecommendedClick,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = "Safe to remove • Restore anytime",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = colors.textSecondary,
                    fontSize = 10.5.sp
                )
            )
        }
    }
}

@Composable
private fun StorageLegendItem(
    label: String,
    value: String,
    dotColor: Color,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = "$label:",
            style = MaterialTheme.typography.labelSmall.copy(color = colors.textSecondary),
            maxLines = 1
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SectionTitleRow(
    title: String,
    subtitle: String
) {
    val colors = LocalAppColors.current
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
        )
    }
}

@Composable
private fun SpaceSmartCleanupCard(
    title: String,
    subtitle: String,
    badge: String,
    countAndSize: String,
    icon: ImageVector,
    accentColor: Color,
    lightIconTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(AppRadii.cardLarge)
    val tint = if (colors.isDark) accentColor else lightIconTint

    Column(
        modifier = modifier
            .clip(shape)
            .background(colors.cardFillBrush)
            .border(1.dp, colors.cardBorderBrush, shape)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.border.copy(alpha = 0.2f))
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = colors.textSecondary
                    )
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 11.sp,
                    color = colors.textSecondary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = countAndSize,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = tint
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DeviceCleanupRowCard(
    icon: ImageVector,
    accentColor: Color,
    lightIconTint: Color,
    title: String,
    subtitle: String,
    sizeText: String,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(AppRadii.cardLarge)
    val tint = if (colors.isDark) accentColor else lightIconTint

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.cardFillBrush)
            .border(1.dp, colors.cardBorderBrush, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.14f))
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(
                text = sizeText,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    color = tint
                )
            )
        }
        Icon(
            imageVector = AppIcons.ChevronRight,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun CleanRecommendedOverlay(
    snapshot: SpaceManagerSnapshot,
    duplicateItems: List<ScreenshotItem>,
    similarItems: List<ScreenshotItem>,
    onConfirmClean: (includeDupes: Boolean, includeSimilarExtra: Boolean, includeOldScreenshots: Boolean, includeThumbCache: Boolean) -> Unit,
    onOpenCompressPhotos: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    var pickDupes by remember { mutableStateOf(duplicateItems.isNotEmpty()) }
    var pickSimilar by remember { mutableStateOf(similarItems.isNotEmpty()) }
    var pickOldShots by remember { mutableStateOf(snapshot.oldScreenshots.isNotEmpty()) }
    var pickThumbCache by remember { mutableStateOf(snapshot.thumbnailCacheBytes > 0L) }

    val selectedSavings =
        (if (pickDupes) snapshot.duplicatesReclaimableBytes else 0L) +
            (if (pickSimilar) snapshot.similarReclaimableBytes else 0L) +
            (if (pickOldShots) snapshot.oldScreenshotsTotalBytes else 0L) +
            (if (pickThumbCache) snapshot.thumbnailCacheBytes else 0L)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xCC000000))
            .clickable(onClick = onDismiss)
            .padding(18.dp),
        contentAlignment = Alignment.Center
    ) {
        val shape = RoundedCornerShape(24.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(if (colors.isDark) Color(0xFF101116) else Color.White)
                .border(1.dp, colors.cardBorderBrush, shape)
                .clickable(enabled = false, onClick = {})
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Review Recommended Cleanup",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            )
            Text(
                text = "Nothing is deleted without your review. Select items to move safely to Trash or clear cache:",
                style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
            )

            RecommendedToggleRow(
                label = "Exact Duplicates (${duplicateItems.size})",
                sizeText = SpaceManagerEngine.formatSpaceSize(snapshot.duplicatesReclaimableBytes),
                checked = pickDupes,
                onToggle = { pickDupes = !pickDupes }
            )
            RecommendedToggleRow(
                label = "Similar Extra Shots (${snapshot.similarCount})",
                sizeText = SpaceManagerEngine.formatSpaceSize(snapshot.similarReclaimableBytes),
                checked = pickSimilar,
                onToggle = { pickSimilar = !pickSimilar }
            )
            RecommendedToggleRow(
                label = "Old Screenshots > 30d (${snapshot.oldScreenshots.size})",
                sizeText = SpaceManagerEngine.formatSpaceSize(snapshot.oldScreenshotsTotalBytes),
                checked = pickOldShots,
                onToggle = { pickOldShots = !pickOldShots }
            )
            RecommendedToggleRow(
                label = "Thumbnail Cache",
                sizeText = SpaceManagerEngine.formatSpaceSize(snapshot.thumbnailCacheBytes),
                checked = pickThumbCache,
                onToggle = { pickThumbCache = !pickThumbCache }
            )

            if (snapshot.largePhotosCount > 0) {
                TextButton(onClick = onOpenCompressPhotos) {
                    Text("Or compress ${snapshot.largePhotosCount} large photos (> 3 MB) -> save ~${SpaceManagerEngine.formatSpaceSize(snapshot.largePhotosEstimatedSaveBytes)}")
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF34D399).copy(alpha = 0.12f))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = androidx.compose.material.icons.Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = Color(0xFF34D399),
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Your original Camera photos, Videos, Documents, and Apps are not included and stay untouched.",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = colors.textPrimary,
                        lineHeight = 15.sp
                    )
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text("Cancel")
                }
                Box(
                    modifier = Modifier
                        .weight(1.9f)
                        .clip(CircleShape)
                        .background(if (colors.isDark) Color.White else Color(0xFF111116))
                        .clickable {
                            onConfirmClean(pickDupes, pickSimilar, pickOldShots, pickThumbCache)
                        }
                        .padding(vertical = 12.dp, horizontal = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Move to Recycle Bin (${SpaceManagerEngine.formatSpaceSize(selectedSavings)})",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            color = if (colors.isDark) Color.Black else Color.White
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun RecommendedToggleRow(
    label: String,
    sizeText: String,
    checked: Boolean,
    onToggle: () -> Unit
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onToggle)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(if (checked) Color(0xFF34D399) else Color.Transparent)
                    .border(1.5.dp, if (checked) Color(0xFF34D399) else colors.textSecondary, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (checked) {
                    Icon(AppIcons.Check, null, tint = Color.Black, modifier = Modifier.size(12.dp))
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(color = colors.textPrimary),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = sizeText,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.SemiBold,
                color = colors.textSecondary
            )
        )
    }
}

@Composable
private fun CleanupBucketDetailOverlay(
    bucket: SpaceCleanupBucket,
    items: List<CleanupMediaItem>,
    onPlayVideo: (CleanupMediaItem) -> Unit,
    onTrashSelected: (List<CleanupMediaItem>) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    var selectedIds by remember(bucket) { mutableStateOf(emptySet<Long>()) }
    var showSearchBar by remember(bucket) { mutableStateOf(false) }
    var searchQuery by remember(bucket) { mutableStateOf("") }
    var sortByNewest by remember(bucket) { mutableStateOf(false) }
    var isGridView by remember(bucket) { mutableStateOf(false) }
    var groupGranularity by remember(bucket) { mutableStateOf("Day") }
    var gridSpanCount by remember(bucket) { mutableStateOf(3) }
    var pinchAccum by remember(bucket) { mutableStateOf(1f) }
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current

    val displayedItems = remember(items, searchQuery, sortByNewest) {
        val q = searchQuery.trim().lowercase()
        val filtered = if (q.isEmpty()) items else items.filter {
            it.displayName.lowercase().contains(q) || it.relativePath.lowercase().contains(q)
        }
        if (sortByNewest) filtered.sortedByDescending { it.dateAddedMs }
        else filtered.sortedByDescending { it.sizeBytes }
    }
    val allSelected = displayedItems.isNotEmpty() && selectedIds.size == displayedItems.size
    val selectedList = remember(displayedItems, selectedIds) { displayedItems.filter { it.id in selectedIds } }
    val selectedBytes = remember(selectedList) { selectedList.sumOf { it.sizeBytes } }
    val groupedSections = remember(displayedItems, groupGranularity) {
        val buckets = LinkedHashMap<String, MutableList<CleanupMediaItem>>()
        displayedItems.forEach { item ->
            val key = formatCleanupGroupKey(item.dateAddedMs, groupGranularity)
            buckets.getOrPut(key) { mutableListOf() }.add(item)
        }
        buckets.entries
            .map { (title, list) -> Triple(title, list, list.maxOfOrNull { it.dateAddedMs } ?: 0L) }
            .sortedByDescending { it.third }
            .map { it.first to it.second.toList() }
    }
    val pinchToZoomModifier = Modifier.pointerInput(bucket) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            var localAccum = 1f
            do {
                val event = awaitPointerEvent()
                val pressedCount = event.changes.count { it.pressed }
                if (pressedCount >= 2) {
                    val zoom = event.calculateZoom()
                    if (zoom != 1f && zoom.isFinite()) {
                        localAccum *= zoom
                        if (localAccum > 1.25f) {
                            localAccum = 1f
                            if (gridSpanCount > 1) {
                                gridSpanCount -= 1
                                isGridView = true
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        } else if (localAccum < 0.8f) {
                            localAccum = 1f
                            if (gridSpanCount < 6) {
                                gridSpanCount += 1
                                isGridView = true
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                        event.changes.forEach { it.consume() }
                    }
                }
            } while (event.changes.any { it.pressed })
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            GlassTopBar(
                title = bucket.title,
                onBackClick = onDismiss,
                actions = {
                    IconButton(onClick = { showSearchBar = !showSearchBar; if (!showSearchBar) searchQuery = "" }) {
                        Icon(AppIcons.Search, contentDescription = "Search", tint = colors.textPrimary, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = { sortByNewest = !sortByNewest }) {
                        Icon(AppIcons.Sort, contentDescription = "Sort", tint = if (sortByNewest) Color(0xFF38BDF8) else colors.textPrimary, modifier = Modifier.size(20.dp))
                    }
                    if (displayedItems.isNotEmpty()) {
                        IconButton(onClick = {
                            selectedIds = if (allSelected) emptySet() else displayedItems.map { it.id }.toSet()
                        }) {
                            Icon(androidx.compose.material.icons.Icons.Rounded.SelectAll, contentDescription = "Select All", tint = if (allSelected) Color(0xFF34D399) else colors.textPrimary, modifier = Modifier.size(20.dp))
                        }
                    }
                    IconButton(onClick = { isGridView = !isGridView }) {
                        Icon(if (isGridView) AppIcons.ListView else AppIcons.GridView, contentDescription = "Toggle Layout", tint = colors.textPrimary, modifier = Modifier.size(20.dp))
                    }
                }
            )
            if (showSearchBar) {
                androidx.compose.material3.OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search ${bucket.title}...", color = colors.textSecondary, fontSize = 13.sp) },
                    singleLine = true,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.md, vertical = 4.dp)
                )
            }

            // Day / Week / Month / Year Granularity Pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = AppSpacing.md, vertical = 6.dp)
                    .clip(CircleShape)
                    .background(if (colors.isDark) Color(0xFF1A1C22) else Color(0xFFECEEF2))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("Day" to 2, "Week" to 3, "Month" to 4, "Year" to 5).forEach { (label, suggestedSpan) ->
                    val active = groupGranularity == label
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (active) (if (colors.isDark) Color.White else Color(0xFF111114)) else Color.Transparent)
                            .clickable {
                                groupGranularity = label
                                gridSpanCount = suggestedSpan
                                isGridView = true
                            }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontSize = 11.5.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (active) (if (colors.isDark) Color.Black else Color.White) else colors.textSecondary
                        )
                    }
                }
            }

            if (displayedItems.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyState(
                        icon = AppIcons.Folder,
                        title = bucket.title,
                        description = if (searchQuery.isNotBlank()) "No items match \"$searchQuery\"" else bucket.emptyMsg
                    )
                }
            } else if (isGridView) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(gridSpanCount),
                    contentPadding = PaddingValues(
                        start = AppSpacing.md,
                        end = AppSpacing.md,
                        top = AppSpacing.xs,
                        bottom = 110.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .weight(1f)
                        .then(pinchToZoomModifier)
                ) {
                    groupedSections.forEach { (sectionTitle, sectionItems) ->
                        val sectionBytes = sectionItems.sumOf { it.sizeBytes }
                        val sectionAllSelected = sectionItems.isNotEmpty() && sectionItems.all { it.id in selectedIds }
                        item(
                            key = "header_${bucket.name}_${groupGranularity}_$sectionTitle",
                            span = { GridItemSpan(maxLineSpan) }
                        ) {
                            CleanupGroupHeader(
                                title = sectionTitle,
                                itemCount = sectionItems.size,
                                totalBytes = sectionBytes,
                                allSelected = sectionAllSelected,
                                onToggleSelectAll = {
                                    val ids = sectionItems.map { it.id }.toSet()
                                    selectedIds = if (sectionAllSelected) selectedIds - ids else selectedIds + ids
                                },
                                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                            )
                        }
                        gridItems(
                            items = sectionItems,
                            key = { "grid_${bucket.name}_${it.id}" }
                        ) { item ->
                            val isSelected = item.id in selectedIds
                            Box(
                                modifier = Modifier
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(if (gridSpanCount >= 5) 6.dp else 10.dp))
                                    .background(Color(0xFF14161D))
                                    .border(
                                        width = if (isSelected) 2.dp else 0.5.dp,
                                        color = if (isSelected) Color(0xFF34D399) else colors.border.copy(alpha = 0.35f),
                                        shape = RoundedCornerShape(if (gridSpanCount >= 5) 6.dp else 10.dp)
                                    )
                                    .clickable {
                                        if (bucket == SpaceCleanupBucket.LARGE_VIDEOS && selectedIds.isEmpty()) {
                                            onPlayVideo(item)
                                        } else {
                                            selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (item.isImage || item.isVideo) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(item.uri)
                                            .crossfade(false)
                                            .build(),
                                        contentDescription = item.displayName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        imageVector = AppIcons.Document,
                                        contentDescription = null,
                                        tint = PastelWarmAmber,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                if (item.isVideo) {
                                    Icon(
                                        imageVector = AppIcons.VideoPlay,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(if (gridSpanCount >= 5) 14.dp else 20.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(if (gridSpanCount >= 5) 3.dp else 6.dp)
                                        .size(if (gridSpanCount >= 5) 16.dp else 20.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) Color(0xFF34D399) else Color(0x73000000))
                                        .border(1.2.dp, if (isSelected) Color(0xFF34D399) else Color.White, CircleShape)
                                        .clickable {
                                            selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(AppIcons.Check, null, tint = Color.Black, modifier = Modifier.size(11.dp))
                                    }
                                }
                                if (gridSpanCount <= 3) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(5.dp)
                                            .clip(CircleShape)
                                            .background(Color(0x99000000))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = SpaceManagerEngine.formatSpaceSize(item.sizeBytes),
                                            color = Color.White,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(
                        start = AppSpacing.md,
                        end = AppSpacing.md,
                        top = AppSpacing.xs,
                        bottom = 110.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .then(pinchToZoomModifier)
                ) {
                    groupedSections.forEach { (sectionTitle, sectionItems) ->
                        val sectionBytes = sectionItems.sumOf { it.sizeBytes }
                        val sectionAllSelected = sectionItems.isNotEmpty() && sectionItems.all { it.id in selectedIds }
                        item(key = "list_header_${bucket.name}_${groupGranularity}_$sectionTitle") {
                            CleanupGroupHeader(
                                title = sectionTitle,
                                itemCount = sectionItems.size,
                                totalBytes = sectionBytes,
                                allSelected = sectionAllSelected,
                                onToggleSelectAll = {
                                    val ids = sectionItems.map { it.id }.toSet()
                                    selectedIds = if (sectionAllSelected) selectedIds - ids else selectedIds + ids
                                },
                                modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                            )
                        }
                        items(sectionItems, key = { "${bucket.name}_${it.id}" }) { item ->
                            val isSelected = item.id in selectedIds
                            val rowShape = RoundedCornerShape(16.dp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(rowShape)
                                    .background(colors.cardFillBrush)
                                    .border(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) Color(0xFF34D399) else colors.border,
                                        shape = rowShape
                                    )
                                    .clickable {
                                        if (bucket == SpaceCleanupBucket.LARGE_VIDEOS && selectedIds.isEmpty()) {
                                            onPlayVideo(item)
                                        } else {
                                            selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                                        }
                                    }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF14161D)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (item.isImage || item.isVideo) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context)
                                                .data(item.uri)
                                                .crossfade(false)
                                                .build(),
                                            contentDescription = item.displayName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            imageVector = AppIcons.Document,
                                            contentDescription = null,
                                            tint = PastelWarmAmber,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    if (item.isVideo) {
                                        Icon(
                                            imageVector = AppIcons.VideoPlay,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.displayName,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.textPrimary
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val detailSub = buildString {
                                        append(SpaceManagerEngine.formatSpaceSize(item.sizeBytes))
                                        if (item.durationMs > 0L) {
                                            val sec = item.durationMs / 1000L
                                            append(" • ${sec / 60}:${String.format(Locale.US, "%02d", sec % 60)}")
                                        }
                                        if (item.relativePath.isNotBlank()) {
                                            append(" • ${item.relativePath.trimEnd('/')}")
                                        }
                                    }
                                    Text(
                                        text = detailSub,
                                        style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) Color(0xFF34D399) else Color.Transparent)
                                        .border(1.5.dp, if (isSelected) Color(0xFF34D399) else colors.textSecondary, CircleShape)
                                        .clickable {
                                            selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(AppIcons.Check, null, tint = Color.Black, modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (selectedList.isNotEmpty()) {
            val dockShape = CircleShape
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .fillMaxWidth()
                    .clip(dockShape)
                    .background(if (colors.isDark) Color(0xEB101116) else Color(0xF5FFFFFF))
                    .border(1.dp, colors.cardBorderBrush, dockShape)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // 1. X (Cancel) + count
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { selectedIds = emptySet() }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Icon(AppIcons.Close, contentDescription = "Cancel", tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                    Text(
                        text = "${selectedList.size}",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, color = colors.textPrimary)
                    )
                }
                // 2. Select All
                TextButton(
                    onClick = {
                        selectedIds = if (allSelected) emptySet() else displayedItems.map { it.id }.toSet()
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (allSelected) "None" else "Select All",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                }
                // 3. Restore (keep items)
                TextButton(
                    onClick = {
                        selectedIds = emptySet()
                        Toast.makeText(context, "Kept ${selectedList.size} item(s)", Toast.LENGTH_SHORT).show()
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Restore",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF34D399)
                    )
                }
                // 4. Delete
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0xFFEF4444))
                        .clickable { onTrashSelected(selectedList) }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "Delete",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, color = Color.White)
                    )
                }
            }
        }
    }
}

@Composable
private fun CleanupGroupHeader(
    title: String,
    itemCount: Int,
    totalBytes: Long,
    allSelected: Boolean,
    onToggleSelectAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "$itemCount ${if (itemCount == 1) "item" else "items"} • ${SpaceManagerEngine.formatSpaceSize(totalBytes)}",
                style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary),
                maxLines = 1
            )
        }
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(if (allSelected) Color(0xFF34D399) else Color.Transparent)
                .border(1.5.dp, if (allSelected) Color(0xFF34D399) else colors.textSecondary, CircleShape)
                .clickable { onToggleSelectAll() },
            contentAlignment = Alignment.Center
        ) {
            if (allSelected) {
                Icon(AppIcons.Check, contentDescription = "Deselect group", tint = Color.Black, modifier = Modifier.size(13.dp))
            }
        }
    }
}

private fun formatCleanupGroupKey(dateAddedMs: Long, granularity: String): String {
    if (dateAddedMs <= 0L) return "Earlier"
    val cal = Calendar.getInstance().apply { timeInMillis = dateAddedMs }
    val now = Calendar.getInstance()
    return when (granularity) {
        "Day" -> {
            val sameDay = cal.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
                cal.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR)
            if (sameDay) {
                "Today"
            } else {
                val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
                val isYesterday = cal.get(Calendar.YEAR) == yesterday.get(Calendar.YEAR) &&
                    cal.get(Calendar.DAY_OF_YEAR) == yesterday.get(Calendar.DAY_OF_YEAR)
                if (isYesterday) "Yesterday"
                else SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(dateAddedMs))
            }
        }
        "Week" -> {
            val weekCal = (cal.clone() as Calendar).apply {
                set(Calendar.DAY_OF_WEEK, firstDayOfWeek)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            "Week of ${SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(weekCal.time)}"
        }
        "Month" -> SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(Date(dateAddedMs))
        "Year" -> SimpleDateFormat("yyyy", Locale.getDefault()).format(Date(dateAddedMs))
        else -> SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(dateAddedMs))
    }
}
