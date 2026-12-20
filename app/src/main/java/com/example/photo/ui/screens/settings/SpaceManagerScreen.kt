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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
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
import java.util.Locale

private enum class SpaceCleanupBucket(val title: String, val emptyMsg: String) {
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
            val cleanupList: List<CleanupMediaItem> = remember(bucket, snapshot) {
                when (bucket) {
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

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(colors.cardFillBrush)
            .border(1.dp, colors.cardBorderBrush, cardShape)
            .padding(AppSpacing.md),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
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
                    text = "${SpaceManagerEngine.formatSpaceSize(st.usedBytes)} of ${SpaceManagerEngine.formatSpaceSize(st.totalBytes)} used • ${SpaceManagerEngine.formatSpaceSize(st.availableBytes)} free",
                    style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
                )
            }
        }

        // Segmented Progress Bar (Images, Videos, Large Files, Apps & System)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(CircleShape)
                .background(colors.border.copy(alpha = 0.25f))
        ) {
            if (st.imagesFraction > 0.005f) {
                Box(
                    modifier = Modifier
                        .weight(st.imagesFraction.coerceAtLeast(0.01f))
                        .fillMaxHeight()
                        .background(PastelSkyCyan)
                )
            }
            if (st.videosFraction > 0.005f) {
                Box(
                    modifier = Modifier
                        .weight(st.videosFraction.coerceAtLeast(0.01f))
                        .fillMaxHeight()
                        .background(PastelLavenderViolet)
                )
            }
            if (st.largeFilesFraction > 0.005f) {
                Box(
                    modifier = Modifier
                        .weight(st.largeFilesFraction.coerceAtLeast(0.01f))
                        .fillMaxHeight()
                        .background(PastelMintEmerald)
                )
            }
            if (st.systemFraction > 0.005f) {
                Box(
                    modifier = Modifier
                        .weight(st.systemFraction.coerceAtLeast(0.01f))
                        .fillMaxHeight()
                        .background(PastelWarmAmber)
                )
            }
            val usedSum = (st.imagesFraction + st.videosFraction + st.largeFilesFraction + st.systemFraction).coerceIn(0f, 1f)
            val freeFrac = (1f - usedSum).coerceAtLeast(0.01f)
            Spacer(modifier = Modifier.weight(freeFrac))
        }

        // Legend Row (2x2 clean dots)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StorageLegendItem("Images", SpaceManagerEngine.formatSpaceSize(st.imagesBytes), PastelSkyCyan, Modifier.weight(1f))
                StorageLegendItem("Videos", SpaceManagerEngine.formatSpaceSize(st.videosBytes), PastelLavenderViolet, Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StorageLegendItem("Large Files", SpaceManagerEngine.formatSpaceSize(st.largeFilesBytes), PastelMintEmerald, Modifier.weight(1f))
                StorageLegendItem("Apps & System", SpaceManagerEngine.formatSpaceSize(st.appsAndSystemBytes), PastelWarmAmber, Modifier.weight(1f))
            }
        }

        GlassPrimaryButton(
            text = "Clean Recommended (${SpaceManagerEngine.formatSpaceSize(snapshot.recommendedReclaimableBytes)})",
            icon = AppIcons.Sparkles,
            onClick = onCleanRecommendedClick,
            modifier = Modifier.fillMaxWidth()
        )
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
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text("Cancel")
                }
                Box(
                    modifier = Modifier
                        .weight(1.6f)
                        .clip(CircleShape)
                        .background(if (colors.isDark) Color.White else Color(0xFF111116))
                        .clickable {
                            onConfirmClean(pickDupes, pickSimilar, pickOldShots, pickThumbCache)
                        }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Clean ${SpaceManagerEngine.formatSpaceSize(selectedSavings)}",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            color = if (colors.isDark) Color.Black else Color.White
                        )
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
    val allSelected = items.isNotEmpty() && selectedIds.size == items.size
    val selectedList = remember(items, selectedIds) { items.filter { it.id in selectedIds } }
    val selectedBytes = remember(selectedList) { selectedList.sumOf { it.sizeBytes } }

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
                    if (items.isNotEmpty()) {
                        TextButton(onClick = {
                            selectedIds = if (allSelected) emptySet() else items.map { it.id }.toSet()
                        }) {
                            Text(if (allSelected) "None" else "Select All")
                        }
                    }
                }
            )

            if (items.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyState(
                        icon = AppIcons.Folder,
                        title = bucket.title,
                        description = bucket.emptyMsg
                    )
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
                    modifier = Modifier.weight(1f)
                ) {
                    items(items, key = { "${bucket.name}_${it.id}" }) { item ->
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

        if (selectedList.isNotEmpty()) {
            val dockShape = RoundedCornerShape(AppRadii.cardLarge)
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .fillMaxWidth()
                    .clip(dockShape)
                    .background(if (colors.isDark) Color(0xEB101116) else Color(0xF5FFFFFF))
                    .border(1.dp, colors.cardBorderBrush, dockShape)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${selectedList.size} selected",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                    )
                    Text(
                        text = "Free ${SpaceManagerEngine.formatSpaceSize(selectedBytes)}",
                        style = MaterialTheme.typography.bodySmall.copy(color = Color(0xFF6EE7B7))
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0xFFEF4444))
                        .clickable { onTrashSelected(selectedList) }
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = "Move to Trash (${selectedList.size})",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, color = Color.White)
                    )
                }
            }
        }
    }
}
