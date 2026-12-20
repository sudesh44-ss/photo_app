package com.example.photo.ui.screens.creative

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.engine.creative.CreatedMediaResult
import com.example.photo.engine.creative.MediaCreationEngine
import com.example.photo.engine.creative.MoodPreset
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.components.CreativeMultiPhotoPickerBody
import com.example.photo.ui.components.toThumbModel
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.AppImageLoader
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Animated GIF Studio (`2..15` photos/bursts): adjustable frame speed (`150ms..600ms`),
 * live playback preview, and deterministic GIF89a export to `Pictures/Glimpse/GIFs/`.
 */
@Composable
fun GifAnimationMakerScreen(
    availableItems: List<ScreenshotItem>,
    onBackClick: () -> Unit,
    onSavedMedia: () -> Unit,
    initialSelectedItems: List<ScreenshotItem>? = null
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var chosenItems by remember(initialSelectedItems) {
        mutableStateOf(initialSelectedItems?.takeIf { it.size >= 2 }?.take(15))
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
                title = "GIF Animation",
                subtitle = "Select 2 to 15 photos or bursts",
                items = availableItems,
                minSelection = 2,
                maxSelection = 15,
                confirmLabel = "Next",
                onBack = onBackClick,
                onConfirmSelection = { chosenItems = it }
            )
        }
        return
    }

    var delayMs by remember { mutableFloatStateOf(250f) }
    var frameIndex by remember { mutableIntStateOf(0) }
    var progress by remember { mutableFloatStateOf(0f) }
    var isWorking by remember { mutableStateOf(false) }
    var savedResult by remember { mutableStateOf<CreatedMediaResult?>(null) }

    LaunchedEffect(selectedList, delayMs) {
        while (true) {
            delay(delayMs.roundToInt().toLong().coerceIn(150L, 600L))
            frameIndex = (frameIndex + 1) % selectedList.size
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .navigationBarsPadding()
    ) {
        CreativeStudioTopBar(
            title = "Animation Studio",
            actionLabel = "Save GIF",
            actionEnabled = true,
            isWorking = isWorking,
            onBack = { chosenItems = null },
            onAction = {
                scope.launch {
                    isWorking = true
                    progress = 0.05f
                    val res = MediaCreationEngine.exportAnimatedGif(
                        context = context,
                        items = selectedList,
                        frameDelayMs = delayMs.roundToInt(),
                        onProgress = { progress = it }
                    )
                    isWorking = false
                    if (res != null) {
                        savedResult = res
                        onSavedMedia()
                        Toast.makeText(context, "GIF saved to Pictures/Glimpse/GIFs", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Failed to export GIF", Toast.LENGTH_SHORT).show()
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
            val activeItem = selectedList[frameIndex.coerceIn(selectedList.indices)]
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.Black)
                    .border(1.dp, colors.border, RoundedCornerShape(20.dp))
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(activeItem.toThumbModel())
                        .size(720)
                        .build(),
                    imageLoader = AppImageLoader.get(context),
                    contentDescription = "GIF Frame",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${frameIndex + 1} / ${selectedList.size}",
                        style = MaterialTheme.typography.labelSmall.copy(color = Color.White)
                    )
                }
            }

            if (isWorking) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().clip(CircleShape),
                    color = colors.textPrimary
                )
            }

            savedResult?.let { result ->
                CreatedResultBanner(
                    result = result,
                    subtitle = "Saved to Pictures/Glimpse/GIFs",
                    onOpen = { MediaCreationEngine.openResultIntent(context, result) },
                    onShare = { MediaCreationEngine.shareResultIntent(context, result) }
                )
            }

            Column {
                Text(
                    text = "Frame speed: ${delayMs.roundToInt()} ms / frame",
                    style = MaterialTheme.typography.labelLarge.copy(color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                )
                Slider(
                    value = delayMs,
                    onValueChange = { delayMs = it },
                    valueRange = 150f..600f,
                    colors = SliderDefaults.colors(
                        thumbColor = colors.textPrimary,
                        activeTrackColor = colors.textPrimary
                    )
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

/**
 * Multi-page PDF Document Builder (`1..40` screenshots/documents): reorder pages cleanly,
 * name the document, export crisp A4 PDF via `PdfDocument` to `Documents/Glimpse/` with Open & Share.
 */
@Composable
fun PdfDocumentMakerScreen(
    availableItems: List<ScreenshotItem>,
    onBackClick: () -> Unit,
    onSavedPdf: (String) -> Unit = {},
    initialSelectedItems: List<ScreenshotItem>? = null
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pageItems by remember(initialSelectedItems) {
        mutableStateOf(initialSelectedItems?.takeIf { it.isNotEmpty() }?.take(40))
    }

    BackHandler(enabled = pageItems != null) {
        if (!initialSelectedItems.isNullOrEmpty()) onBackClick() else pageItems = null
    }

    val pages = pageItems
    if (pages == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            CreativeMultiPhotoPickerBody(
                title = "PDF Document",
                subtitle = "Select 1 to 40 pages",
                items = availableItems,
                minSelection = 1,
                maxSelection = 40,
                confirmLabel = "Arrange",
                onBack = onBackClick,
                onConfirmSelection = { pageItems = it }
            )
        }
        return
    }

    var docTitle by remember { mutableStateOf("Glimpse Document") }
    var progress by remember { mutableFloatStateOf(0f) }
    var isWorking by remember { mutableStateOf(false) }
    var savedResult by remember { mutableStateOf<CreatedMediaResult?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .navigationBarsPadding()
    ) {
        CreativeStudioTopBar(
            title = "PDF Builder",
            actionLabel = "Export PDF",
            actionEnabled = pages.isNotEmpty(),
            isWorking = isWorking,
            onBack = { pageItems = null },
            onAction = {
                scope.launch {
                    isWorking = true
                    progress = 0.05f
                    val res = MediaCreationEngine.exportPdfDocument(
                        context = context,
                        items = pages,
                        documentTitle = docTitle,
                        onProgress = { progress = it }
                    )
                    isWorking = false
                    if (res != null) {
                        savedResult = res
                        onSavedPdf(res.displayName)
                        Toast.makeText(context, "PDF saved to Documents/Glimpse", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Could not create PDF", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = docTitle,
                onValueChange = { docTitle = it },
                label = { Text("Document Title", color = colors.textSecondary) },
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

            if (isWorking) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().clip(CircleShape),
                    color = colors.textPrimary
                )
            }

            savedResult?.let { result ->
                CreatedResultBanner(
                    result = result,
                    subtitle = "Saved to Documents/Glimpse (${pages.size} pages)",
                    onOpen = { MediaCreationEngine.openResultIntent(context, result) },
                    onShare = { MediaCreationEngine.shareResultIntent(context, result) }
                )
            }

            Text(
                text = "Page Order (${pages.size} pages)",
                style = MaterialTheme.typography.labelLarge.copy(color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(pages, key = { idx, item -> "${item.id}_$idx" }) { idx, item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.cardFill)
                        .border(1.dp, colors.border, RoundedCornerShape(16.dp))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(item.toThumbModel())
                            .size(160)
                            .build(),
                        imageLoader = AppImageLoader.get(context),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Page ${idx + 1}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = colors.textPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        Text(
                            text = item.filename,
                            style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = {
                            if (idx > 0) {
                                val mutable = pages.toMutableList()
                                val swapped = mutable.removeAt(idx)
                                mutable.add(idx - 1, swapped)
                                pageItems = mutable
                            }
                        },
                        enabled = idx > 0
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ArrowUpward,
                            contentDescription = "Move Up",
                            tint = if (idx > 0) colors.textPrimary else colors.textMuted
                        )
                    }
                    IconButton(
                        onClick = {
                            if (idx < pages.lastIndex) {
                                val mutable = pages.toMutableList()
                                val swapped = mutable.removeAt(idx)
                                mutable.add(idx + 1, swapped)
                                pageItems = mutable
                            }
                        },
                        enabled = idx < pages.lastIndex
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ArrowDownward,
                            contentDescription = "Move Down",
                            tint = if (idx < pages.lastIndex) colors.textPrimary else colors.textMuted
                        )
                    }
                    if (pages.size > 1) {
                        IconButton(
                            onClick = {
                                pageItems = pages.filterIndexed { i, _ -> i != idx }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "Remove Page",
                                tint = colors.textSecondary
                            )
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

/**
 * One-Tap Aesthetic Moods Studio (`1..20` photos): visual preset cards
 * (`AMOLED Noir`, `Golden Hour`, `Soft Film`, `Cool Studio`), live LUT preview,
 * and batch save into `Pictures/Glimpse/Moods/` + auto-created themed Album.
 */
@Composable
fun MoodsStudioScreen(
    availableItems: List<ScreenshotItem>,
    onBackClick: () -> Unit,
    onCreateMoodAlbum: suspend (albumName: String, savedDisplayNames: Set<String>) -> Unit
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var chosenItems by remember { mutableStateOf<List<ScreenshotItem>?>(null) }

    BackHandler(enabled = chosenItems != null) { chosenItems = null }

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
                title = "Moods Studio",
                subtitle = "Select 1 to 20 photos to grade",
                items = availableItems,
                minSelection = 1,
                maxSelection = 20,
                confirmLabel = "Style",
                onBack = onBackClick,
                onConfirmSelection = { chosenItems = it }
            )
        }
        return
    }

    var selectedMood by remember { mutableStateOf(MoodPreset.AMOLED_NOIR) }
    var albumName by remember(selectedMood) { mutableStateOf(selectedMood.title) }
    var progress by remember { mutableFloatStateOf(0f) }
    var isWorking by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .navigationBarsPadding()
    ) {
        CreativeStudioTopBar(
            title = "Moods",
            actionLabel = "Apply (${selectedList.size})",
            actionEnabled = albumName.isNotBlank(),
            isWorking = isWorking,
            onBack = { chosenItems = null },
            onAction = {
                scope.launch {
                    isWorking = true
                    progress = 0.05f
                    val savedNames = MediaCreationEngine.exportMoodCopies(
                        context = context,
                        items = selectedList,
                        mood = selectedMood,
                        onProgress = { progress = it }
                    )
                    if (savedNames.isNotEmpty()) {
                        onCreateMoodAlbum(albumName.trim(), savedNames.toSet())
                        isWorking = false
                        Toast.makeText(
                            context,
                            "Created \"$albumName\" with ${savedNames.size} graded photos",
                            Toast.LENGTH_SHORT
                        ).show()
                        onBackClick()
                    } else {
                        isWorking = false
                        Toast.makeText(context, "Could not apply mood filter", Toast.LENGTH_SHORT).show()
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
            val lead = selectedList.first()
            val previewFilter = remember(selectedMood) {
                ColorFilter.colorMatrix(ColorMatrix(selectedMood.filterPreset.blendedMatrix20(0.9f)))
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.Black)
                    .border(1.dp, colors.border, RoundedCornerShape(20.dp))
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(lead.toThumbModel())
                        .size(900)
                        .build(),
                    imageLoader = AppImageLoader.get(context),
                    contentDescription = "Mood Preview",
                    contentScale = ContentScale.Crop,
                    colorFilter = previewFilter,
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (isWorking) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().clip(CircleShape),
                    color = colors.textPrimary
                )
            }

            OutlinedTextField(
                value = albumName,
                onValueChange = { albumName = it },
                label = { Text("New Themed Album Name", color = colors.textSecondary) },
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

            Text(
                text = "Select Mood Preset",
                style = MaterialTheme.typography.labelLarge.copy(color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(MoodPreset.entries) { mood ->
                    val isSelected = mood == selectedMood
                    Column(
                        modifier = Modifier
                            .width(146.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (isSelected) colors.surfaceElevated else colors.cardFill)
                            .border(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) colors.textPrimary else colors.border,
                                shape = RoundedCornerShape(16.dp)
                            )
                            .clickable { selectedMood = mood }
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(mood.previewColorHex))
                                .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape)
                        )
                        Text(
                            text = mood.title,
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = colors.textPrimary,
                                fontWeight = FontWeight.SemiBold
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = mood.subtitle,
                            style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
