package com.example.photo.ui.screens.creative

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.photo.engine.creative.CollageBackground
import com.example.photo.engine.creative.CollageTemplate
import com.example.photo.engine.creative.CreatedMediaResult
import com.example.photo.engine.creative.MediaCreationEngine
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.components.CreativeMultiPhotoPickerBody
import com.example.photo.ui.components.GlassIconButton
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.LocalAppColors
import kotlinx.coroutines.launch

@Composable
internal fun CreativeStudioTopBar(
    title: String,
    actionLabel: String,
    actionEnabled: Boolean,
    isWorking: Boolean,
    onBack: () -> Unit,
    onAction: () -> Unit
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        GlassIconButton(
            icon = AppIcons.ArrowBack,
            onClick = onBack,
            contentDescription = "Back"
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(
                color = colors.textPrimary,
                fontWeight = FontWeight.SemiBold
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Button(
            onClick = onAction,
            enabled = actionEnabled && !isWorking,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.primaryButtonFill,
                contentColor = colors.primaryButtonContent
            ),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
        ) {
            if (isWorking) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = colors.primaryButtonContent
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(actionLabel, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
internal fun CreatedResultBanner(
    result: CreatedMediaResult,
    subtitle: String,
    onOpen: () -> Unit,
    onShare: () -> Unit
) {
    val colors = LocalAppColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(if (colors.isDark) Color(0xFF141418) else Color(0xFFF3F4F6))
            .border(1.dp, colors.border, RoundedCornerShape(18.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(
                imageVector = Icons.Outlined.CheckCircle,
                contentDescription = null,
                tint = Color(0xFF34C759),
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = result.displayName,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = onOpen,
                shape = CircleShape,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Outlined.OpenInNew, null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Open")
            }
            Button(
                onClick = onShare,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primaryButtonFill,
                    contentColor = colors.primaryButtonContent
                ),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Outlined.Share, null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Share")
            }
        }
    }
}

@Composable
internal fun StudioOptionPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) colors.primaryButtonFill else colors.cardFill)
            .border(1.dp, if (selected) colors.primaryButtonFill else colors.border, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                color = if (selected) colors.primaryButtonContent else colors.textPrimary,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            )
        )
    }
}

/**
 * Interactive Collage Maker (`2..9` photos): templates, border spacing, corner radius,
 * AMOLED / White / Pastel backgrounds, and high-res PNG export to `Pictures/Glimpse/Collages/`.
 */
@Composable
fun CollageMakerScreen(
    availableItems: List<ScreenshotItem>,
    onBackClick: () -> Unit,
    onSavedMedia: () -> Unit,
    initialSelectedItems: List<ScreenshotItem>? = null
) {
    CollageStudioScreen(
        availableItems = availableItems,
        onBackClick = onBackClick,
        onSavedMedia = onSavedMedia,
        initialSelectedItems = initialSelectedItems
    )
}

@Composable
private fun LegacyCollageMakerBodyRemovedKeep(
    availableItems: List<ScreenshotItem>,
    onBackClick: () -> Unit,
    onSavedMedia: () -> Unit,
    initialSelectedItems: List<ScreenshotItem>? = null
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var chosenItems by remember(initialSelectedItems) {
        mutableStateOf(initialSelectedItems?.takeIf { it.size >= 2 }?.take(9))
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
                title = "New Collage",
                subtitle = "Select 2 to 9 photos",
                items = availableItems,
                minSelection = 2,
                maxSelection = 9,
                confirmLabel = "Next",
                onBack = onBackClick,
                onConfirmSelection = { chosenItems = it }
            )
        }
        return
    }

    var template by remember(selectedList.size) {
        mutableStateOf(MediaCreationEngine.recommendedTemplateForCount(selectedList.size))
    }
    var spacingRatio by remember { mutableFloatStateOf(0.014f) }
    var cornerRatio by remember { mutableFloatStateOf(0.025f) }
    var bg by remember { mutableStateOf(CollageBackground.AMOLED) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var savedResult by remember { mutableStateOf<CreatedMediaResult?>(null) }

    DisposableEffect(Unit) {
        onDispose { previewBitmap?.let { if (!it.isRecycled) it.recycle() } }
    }

    LaunchedEffect(selectedList, template, spacingRatio, cornerRatio, bg) {
        val next = MediaCreationEngine.renderCollageBitmap(
            context = context,
            items = selectedList,
            template = template,
            spacingPxRatio = spacingRatio,
            cornerRadiusRatio = cornerRatio,
            background = bg,
            canvasSizePx = 900
        )
        val old = previewBitmap
        previewBitmap = next
        if (old != null && old !== next && !old.isRecycled) old.recycle()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .navigationBarsPadding()
    ) {
        CreativeStudioTopBar(
            title = "Collage Studio",
            actionLabel = "Save PNG",
            actionEnabled = true,
            isWorking = isSaving,
            onBack = { chosenItems = null },
            onAction = {
                scope.launch {
                    isSaving = true
                    val res = MediaCreationEngine.saveCollagePng(
                        context = context,
                        items = selectedList,
                        template = template,
                        spacingPxRatio = spacingRatio,
                        cornerRadiusRatio = cornerRatio,
                        background = bg
                    )
                    isSaving = false
                    if (res != null) {
                        savedResult = res
                        onSavedMedia()
                        Toast.makeText(context, "Saved to Pictures/Glimpse/Collages", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Failed to save collage", Toast.LENGTH_SHORT).show()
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
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF0A0A0D))
                    .border(1.dp, colors.border, RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center
            ) {
                val bmp = previewBitmap
                if (bmp != null && !bmp.isRecycled) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Collage Preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    CircularProgressIndicator(color = colors.textPrimary)
                }
            }

            if (isSaving) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().clip(CircleShape),
                    color = colors.textPrimary
                )
            }

            savedResult?.let { result ->
                CreatedResultBanner(
                    result = result,
                    subtitle = "Saved to Pictures/Glimpse/Collages",
                    onOpen = { MediaCreationEngine.openResultIntent(context, result) },
                    onShare = { MediaCreationEngine.shareResultIntent(context, result) }
                )
            }

            Text(
                text = "Template",
                style = MaterialTheme.typography.labelLarge.copy(color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(CollageTemplate.entries) { entry ->
                    StudioOptionPill(
                        label = entry.label,
                        selected = template == entry,
                        onClick = { template = entry }
                    )
                }
            }

            Text(
                text = "Background",
                style = MaterialTheme.typography.labelLarge.copy(color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CollageBackground.entries.forEach { option ->
                    val isSelected = bg == option
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (isSelected) colors.surfaceElevated else colors.cardFill)
                            .border(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) colors.textPrimary else colors.border,
                                shape = CircleShape
                            )
                            .clickable { bg = option }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(Color(option.colorInt))
                                .border(1.dp, colors.border, CircleShape)
                        )
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.labelMedium.copy(color = colors.textPrimary)
                        )
                    }
                }
            }

            Column {
                Text(
                    text = "Border spacing",
                    style = MaterialTheme.typography.labelMedium.copy(color = colors.textSecondary)
                )
                Slider(
                    value = spacingRatio,
                    onValueChange = { spacingRatio = it },
                    valueRange = 0f..0.036f,
                    colors = SliderDefaults.colors(
                        thumbColor = colors.textPrimary,
                        activeTrackColor = colors.textPrimary
                    )
                )
                Text(
                    text = "Corner radius",
                    style = MaterialTheme.typography.labelMedium.copy(color = colors.textSecondary)
                )
                Slider(
                    value = cornerRatio,
                    onValueChange = { cornerRatio = it },
                    valueRange = 0f..0.075f,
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
