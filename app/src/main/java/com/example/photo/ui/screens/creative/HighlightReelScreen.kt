package com.example.photo.ui.screens.creative

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.engine.creative.CreatedMediaResult
import com.example.photo.engine.creative.MediaCreationEngine
import com.example.photo.engine.creative.ReelAspectRatio
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.components.CreativeMultiPhotoPickerBody
import com.example.photo.ui.components.toThumbModel
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.AppImageLoader
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Highlight Reel Studio (`3..20` photos): aspect ratio (`9:16`, `1:1`, `16:9`),
 * slide duration (`1.5s` / `2.5s`), live preview playback, and MediaCodec MP4 export to `Movies/Glimpse/`.
 */
@Composable
fun HighlightReelScreen(
    availableItems: List<ScreenshotItem>,
    onBackClick: () -> Unit,
    onSavedMedia: () -> Unit,
    initialSelectedItems: List<ScreenshotItem>? = null
) {
    VideoMakerStudioScreen(
        availableItems = availableItems,
        onBackClick = onBackClick,
        onSavedVideo = {
            com.example.photo.engine.ingestion.InstantMediaSyncEngine.requestSync(
                debounceMs = 0L,
                isVideo = true,
                isResumeSweep = false
            )
            onSavedMedia()
        },
        initialSelectedItems = initialSelectedItems
    )
}

@Composable
private fun LegacyHighlightReelUnused(
    availableItems: List<ScreenshotItem>,
    onBackClick: () -> Unit,
    onSavedMedia: () -> Unit,
    initialSelectedItems: List<ScreenshotItem>? = null
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var chosenItems by remember(initialSelectedItems) {
        mutableStateOf(initialSelectedItems?.takeIf { it.isNotEmpty() }?.take(20))
    }

    BackHandler(enabled = chosenItems != null) {
        if (!initialSelectedItems.isNullOrEmpty()) onBackClick() else chosenItems = null
    }

    val selectedList = chosenItems
    if (selectedList == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            CreativeMultiPhotoPickerBody(
                title = "Highlight Reel",
                subtitle = "Select 3 to 20 items",
                items = availableItems,
                minSelection = 3,
                maxSelection = 20,
                confirmLabel = "Next",
                onBack = onBackClick,
                onConfirmSelection = { chosenItems = it }
            )
        }
        return
    }

    var aspectRatio by remember { mutableStateOf(ReelAspectRatio.PORTRAIT_9_16) }
    var slideDurationMs by remember { mutableLongStateOf(1500L) }
    var activeSlideIndex by remember { mutableStateOf(0) }
    var exportProgress by remember { mutableFloatStateOf(0f) }
    var isExporting by remember { mutableStateOf(false) }
    var savedResult by remember { mutableStateOf<CreatedMediaResult?>(null) }

    LaunchedEffect(selectedList, slideDurationMs) {
        while (true) {
            delay(slideDurationMs)
            activeSlideIndex = (activeSlideIndex + 1) % selectedList.size
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .navigationBarsPadding()
    ) {
        CreativeStudioTopBar(
            title = "Highlight Reel",
            actionLabel = "Export MP4",
            actionEnabled = true,
            isWorking = isExporting,
            onBack = { chosenItems = null },
            onAction = {
                scope.launch {
                    isExporting = true
                    exportProgress = 0.02f
                    val res = try {
                        MediaCreationEngine.exportHighlightReelMp4(
                            context = context,
                            items = selectedList,
                            aspectRatio = aspectRatio,
                            slideDurationMs = slideDurationMs,
                            onProgress = { p -> exportProgress = p }
                        )
                    } catch (_: Exception) {
                        null
                    }
                    isExporting = false
                    if (res != null) {
                        savedResult = res
                        onSavedMedia()
                        Toast.makeText(context, "Reel saved to Movies/Glimpse", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Could not encode MP4 reel on this device", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            val previewRatio = aspectRatio.width.toFloat() / aspectRatio.height.toFloat()
            val previewItem = selectedList[activeSlideIndex.coerceIn(selectedList.indices)]
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(300.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.Black)
                    .border(1.dp, colors.border, RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .aspectRatio(previewRatio)
                        .clip(RoundedCornerShape(14.dp))
                ) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(previewItem.toThumbModel())
                            .size(900)
                            .build(),
                        imageLoader = AppImageLoader.get(context),
                        contentDescription = "Reel Frame",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${activeSlideIndex + 1} / ${selectedList.size}",
                        style = MaterialTheme.typography.labelSmall.copy(color = Color.White)
                    )
                }
            }

            if (isExporting) {
                LinearProgressIndicator(
                    progress = { exportProgress },
                    modifier = Modifier.fillMaxWidth().clip(CircleShape),
                    color = colors.textPrimary
                )
            }

            savedResult?.let { result ->
                CreatedResultBanner(
                    result = result,
                    subtitle = "Saved to Movies/Glimpse",
                    onOpen = { MediaCreationEngine.openResultIntent(context, result) },
                    onShare = { MediaCreationEngine.shareResultIntent(context, result) }
                )
            }

            Text(
                text = "Aspect Ratio",
                style = MaterialTheme.typography.labelLarge.copy(color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReelAspectRatio.entries.forEach { ratio ->
                    StudioOptionPill(
                        label = ratio.label,
                        selected = aspectRatio == ratio,
                        onClick = { aspectRatio = ratio }
                    )
                }
            }

            Text(
                text = "Slide Duration",
                style = MaterialTheme.typography.labelLarge.copy(color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StudioOptionPill(
                    label = "1.5s / slide",
                    selected = slideDurationMs == 1500L,
                    onClick = { slideDurationMs = 1500L }
                )
                StudioOptionPill(
                    label = "2.5s / slide",
                    selected = slideDurationMs == 2500L,
                    onClick = { slideDurationMs = 2500L }
                )
            }

            Text(
                text = "Clips Order (${selectedList.size})",
                style = MaterialTheme.typography.labelLarge.copy(color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(selectedList, key = { idx, it -> "${it.id}_$idx" }) { idx, item ->
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(
                                width = if (idx == activeSlideIndex) 2.dp else 1.dp,
                                color = if (idx == activeSlideIndex) colors.textPrimary else colors.border,
                                shape = RoundedCornerShape(12.dp)
                            )
                    ) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(item.toThumbModel())
                                .size(180)
                                .build(),
                            imageLoader = AppImageLoader.get(context),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
