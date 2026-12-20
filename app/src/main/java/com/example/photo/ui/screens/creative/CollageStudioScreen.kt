package com.example.photo.ui.screens.creative

import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.engine.creative.CollageAspectRatio
import com.example.photo.engine.creative.CollageSlot
import com.example.photo.engine.creative.CollageSlotCropState
import com.example.photo.engine.creative.CollageStudioEngine
import com.example.photo.engine.creative.CollageStudioTab
import com.example.photo.engine.creative.FreestyleBackdropStyle
import com.example.photo.engine.creative.FreestyleCardTransform
import com.example.photo.engine.creative.MinimalBorderSubTab
import com.example.photo.engine.creative.PosterTemplate
import com.example.photo.engine.creative.StitchDirection
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.components.CreativeMultiPhotoPickerBody
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.AppImageLoader
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

private val MINIMAL_CANVAS_COLORS = listOf(
    0xFFFFFFFF.toInt(), // Pure White
    0xFF0A0A0D.toInt(), // AMOLED Black
    0xFFF7EFE5.toInt(), // Warm Cream
    0xFFFCE7F3.toInt(), // Soft Blush
    0xFFE0F2FE.toInt(), // Sky Pastel
    0xFFDCFCE7.toInt(), // Sage Mint
    0xFFF3E8FF.toInt(), // Soft Lavender
    0xFFFFE4DF.toInt()  // Pastel Peach
)

/**
 * Complete 4-Mode `Collage` & `Stitching` Studio (`100549.jpg`–`100553.jpg`):
 * - **`Minimal`:** Dynamic `2..9` layouts, `Ratio` pill (`3:4`, `1:1`, `4:3`, `9:16`, `16:9`), `Borders`/`Color` switcher & sliders
 * - **`Freestyle`:** Interactive draggable, pinch-zoomable, rotatable photo cards + patterned/solid wallpapers
 * - **`Poster`:** Editorial magazine (`CHIC 100`), diary, gallery, and 35mm reel templates
 * - **`Stitching`:** Seamless vertical & horizontal stitching + film-strip mode
 */
@Composable
fun CollageStudioScreen(
    availableItems: List<ScreenshotItem>,
    onBackClick: () -> Unit,
    onSavedMedia: () -> Unit,
    initialSelectedItems: List<ScreenshotItem>? = null
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var chosenItems by remember(initialSelectedItems) {
        mutableStateOf(initialSelectedItems?.takeIf { it.size >= 2 }?.take(9))
    }

    BackHandler(enabled = chosenItems != null) {
        if (!initialSelectedItems.isNullOrEmpty()) onBackClick() else chosenItems = null
    }

    val initialList = chosenItems
    if (initialList == null) {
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

    var workingItems by remember(initialList) { mutableStateOf(initialList) }
    var activeTab by remember { mutableStateOf(CollageStudioTab.MINIMAL) }
    var aspectRatio by remember { mutableStateOf(CollageAspectRatio.RATIO_3_4) }

    val availableMinimalLayouts = remember(workingItems.size) {
        CollageStudioEngine.buildMinimalLayoutsForCount(workingItems.size)
    }
    var selectedLayoutId by remember(workingItems.size) {
        mutableStateOf(availableMinimalLayouts.first().id)
    }
    val activeMinimalLayout = remember(availableMinimalLayouts, selectedLayoutId) {
        availableMinimalLayouts.find { it.id == selectedLayoutId } ?: availableMinimalLayouts.first()
    }

    var borderSubTab by remember { mutableStateOf(MinimalBorderSubTab.BORDERS) }
    var spacingNorm by remember { mutableFloatStateOf(0.015f) }
    var cornerRadiusNorm by remember { mutableFloatStateOf(0.025f) }
    var minimalBgColorArgb by remember {
        mutableIntStateOf(if (colors.isDark) 0xFF0A0A0D.toInt() else 0xFFFFFFFF.toInt())
    }

    // Per-slot pan/zoom & tap-to-swap state across Minimal / Poster
    val slotCropMap = remember(workingItems.size) { mutableStateMapOf<Int, CollageSlotCropState>() }
    var focusedSlotIndex by remember { mutableStateOf<Int?>(null) }
    var replaceTargetSlotIndex by remember { mutableStateOf<Int?>(null) }

    // Freestyle state
    var freestyleStyle by remember { mutableStateOf(FreestyleBackdropStyle.PEACH_HEARTS) }
    var freestyleCustomColorArgb by remember { mutableIntStateOf(0xFFFFFFFF.toInt()) }
    var freestyleCards by remember(workingItems) {
        mutableStateOf(CollageStudioEngine.buildInitialFreestyleCards(workingItems))
    }
    var selectedFreestyleCardId by remember { mutableStateOf<Long?>(null) }

    // Poster & Stitching state
    var posterTemplate by remember { mutableStateOf(PosterTemplate.CHIC_100) }
    var stitchDirection by remember { mutableStateOf(StitchDirection.VERTICAL_CLEAN) }
    var stitchSpacingRatio by remember { mutableFloatStateOf(0.014f) }

    // Offscreen composited preview (for Minimal, Poster, Stitching)
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isRenderingPreview by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    val slotCropSignature = slotCropMap.entries.sortedBy { it.key }.joinToString { "${it.key}:${it.value.panXNorm},${it.value.panYNorm},${it.value.zoom}" }

    DisposableEffect(Unit) {
        onDispose {
            previewBitmap?.let { if (!it.isRecycled) it.recycle() }
        }
    }

    LaunchedEffect(
        activeTab,
        workingItems,
        aspectRatio,
        activeMinimalLayout,
        spacingNorm,
        cornerRadiusNorm,
        minimalBgColorArgb,
        slotCropSignature,
        posterTemplate,
        stitchDirection,
        stitchSpacingRatio
    ) {
        if (activeTab == CollageStudioTab.FREESTYLE) return@LaunchedEffect
        delay(35)
        isRenderingPreview = true
        val next = CollageStudioEngine.renderStudioBitmap(
            context = context,
            tab = activeTab,
            items = workingItems,
            aspectRatio = aspectRatio,
            minimalLayout = activeMinimalLayout,
            spacingNorm = spacingNorm,
            cornerRadiusNorm = cornerRadiusNorm,
            minimalColorArgb = minimalBgColorArgb,
            slotCrops = slotCropMap.toMap(),
            freestyleStyle = freestyleStyle,
            freestyleCustomColorArgb = freestyleCustomColorArgb,
            freestyleCards = freestyleCards,
            posterTemplate = posterTemplate,
            stitchDirection = stitchDirection,
            stitchSpacingPxRatio = stitchSpacingRatio,
            maxLongEdgePx = 1080
        )
        val prev = previewBitmap
        previewBitmap = next
        if (prev != null && prev !== next && !prev.isRecycled) prev.recycle()
        isRenderingPreview = false
    }

    fun exportCollage(andShare: Boolean) {
        if (isSaving) return
        scope.launch {
            isSaving = true
            val fullRes = CollageStudioEngine.renderStudioBitmap(
                context = context,
                tab = activeTab,
                items = workingItems,
                aspectRatio = aspectRatio,
                minimalLayout = activeMinimalLayout,
                spacingNorm = spacingNorm,
                cornerRadiusNorm = cornerRadiusNorm,
                minimalColorArgb = minimalBgColorArgb,
                slotCrops = slotCropMap.toMap(),
                freestyleStyle = freestyleStyle,
                freestyleCustomColorArgb = freestyleCustomColorArgb,
                freestyleCards = freestyleCards,
                posterTemplate = posterTemplate,
                stitchDirection = stitchDirection,
                stitchSpacingPxRatio = stitchSpacingRatio,
                maxLongEdgePx = 2160
            )
            val saved = try {
                CollageStudioEngine.saveCollageToGallery(context, fullRes)
            } finally {
                if (!fullRes.isRecycled) fullRes.recycle()
            }
            isSaving = false
            if (saved != null) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onSavedMedia()
                if (andShare) {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = saved.mimeType
                        putExtra(Intent.EXTRA_STREAM, saved.shareUri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Share Collage"))
                } else {
                    Toast.makeText(context, "Saved to Pictures/Glimpse_Collages/", Toast.LENGTH_SHORT).show()
                }
            } else {
                Toast.makeText(context, "Could not save collage", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val accentBlue = if (colors.isDark) Color(0xFF60A5FA) else Color(0xFF0284C7)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .navigationBarsPadding()
    ) {
        // 1. TOP ACTION BAR (`✕`, `Collage` | Direct `Share ↗` & `Save 💾` — 100549.jpg)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    if (!initialSelectedItems.isNullOrEmpty()) onBackClick() else chosenItems = null
                },
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(colors.cardFill)
                    .border(1.dp, colors.border, CircleShape)
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Close Collage", tint = colors.textPrimary, modifier = Modifier.size(19.dp))
            }

            Spacer(modifier = Modifier.width(12.dp))

            Text(
                text = "Collage",
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp),
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    enabled = !isSaving,
                    onClick = { exportCollage(andShare = true) },
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(colors.cardFill)
                        .border(1.dp, colors.border, CircleShape)
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = "Share Collage", tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                }

                IconButton(
                    enabled = !isSaving,
                    onClick = { exportCollage(andShare = false) },
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(colors.primaryButtonFill)
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = colors.primaryButtonContent,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Save,
                            contentDescription = "Save Collage",
                            tint = colors.primaryButtonContent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // 2. INTERACTIVE COLLAGE STAGE
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            when (activeTab) {
                CollageStudioTab.MINIMAL, CollageStudioTab.POSTER -> {
                    val stageRatio = if (activeTab == CollageStudioTab.POSTER) 3f / 4f else aspectRatio.aspectFloat
                    val interactiveSlots = remember(activeTab, activeMinimalLayout, posterTemplate, workingItems.size) {
                        if (activeTab == CollageStudioTab.POSTER) {
                            CollageStudioEngine.buildPosterSlots(posterTemplate, workingItems.size)
                        } else {
                            activeMinimalLayout.slots
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .aspectRatio(stageRatio, matchHeightConstraintsFirst = true)
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.dp, colors.borderSubtle, RoundedCornerShape(14.dp))
                    ) {
                        val bmp = previewBitmap
                        if (bmp != null && !bmp.isRecycled) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Collage Preview",
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            CircularProgressIndicator(
                                color = colors.textPrimary,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }

                        // Per-Slot Pan, Pinch-Zoom & Tap-to-Swap / Replace
                        InteractiveSlotOverlay(
                            slots = interactiveSlots,
                            focusedSlotIndex = focusedSlotIndex,
                            onSlotTap = { tappedIdx ->
                                val prevSelected = focusedSlotIndex
                                if (prevSelected == null) {
                                    focusedSlotIndex = tappedIdx
                                } else if (prevSelected == tappedIdx) {
                                    focusedSlotIndex = null
                                } else {
                                    // Swap two slots cleanly
                                    if (prevSelected in workingItems.indices && tappedIdx in workingItems.indices) {
                                        val mutable = workingItems.toMutableList()
                                        val tmp = mutable[prevSelected]
                                        mutable[prevSelected] = mutable[tappedIdx]
                                        mutable[tappedIdx] = tmp
                                        workingItems = mutable
                                    }
                                    focusedSlotIndex = null
                                }
                            },
                            onSlotPanZoom = { slotIdx, panDx, panDy, zoomFactor ->
                                val cur = slotCropMap[slotIdx] ?: CollageSlotCropState()
                                val nextZoom = (cur.zoom * zoomFactor).coerceIn(1f, 3.5f)
                                val nextPanX = (cur.panXNorm + panDx).coerceIn(-1f, 1f)
                                val nextPanY = (cur.panYNorm + panDy).coerceIn(-1f, 1f)
                                slotCropMap[slotIdx] = CollageSlotCropState(nextPanX, nextPanY, nextZoom)
                            }
                        )

                        // Floating slot action pill when a cell is tapped
                        val selSlot = focusedSlotIndex
                        if (selSlot != null) {
                            Surface(
                                shape = CircleShape,
                                color = Color(0xE6101014),
                                border = BorderStroke(1.dp, Color(0x44FFFFFF)),
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = "Tap another photo to swap",
                                        color = Color.White,
                                        fontSize = 11.sp
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(accentBlue)
                                            .clickable { replaceTargetSlotIndex = selSlot }
                                            .padding(horizontal = 8.dp, vertical = 3.dp)
                                    ) {
                                        Icon(Icons.Outlined.SwapHoriz, null, tint = Color.White, modifier = Modifier.size(13.dp))
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text("Replace", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }

                        if (isRenderingPreview) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(8.dp)
                                    .size(16.dp)
                            )
                        }
                    }
                }

                CollageStudioTab.FREESTYLE -> {
                    FreestyleInteractiveCanvas(
                        items = workingItems,
                        aspectRatio = aspectRatio,
                        backdropStyle = freestyleStyle,
                        customColorArgb = freestyleCustomColorArgb,
                        cards = freestyleCards,
                        selectedCardId = selectedFreestyleCardId,
                        onSelectCard = { id ->
                            selectedFreestyleCardId = id
                            if (id != null) {
                                val topZ = (freestyleCards.maxOfOrNull { it.zIndex } ?: 0) + 1
                                freestyleCards = freestyleCards.map { if (it.itemId == id) it.copy(zIndex = topZ) else it }
                            }
                        },
                        onTransformCard = { id, dxNorm, dyNorm, zoomMul, rotDelta ->
                            freestyleCards = freestyleCards.map { card ->
                                if (card.itemId == id) {
                                    card.copy(
                                        centerXNorm = (card.centerXNorm + dxNorm).coerceIn(0.08f, 0.92f),
                                        centerYNorm = (card.centerYNorm + dyNorm).coerceIn(0.08f, 0.92f),
                                        scale = (card.scale * zoomMul).coerceIn(0.45f, 2.1f),
                                        rotationDeg = (card.rotationDeg + rotDelta) % 360f
                                    )
                                } else card
                            }
                        }
                    )
                }

                CollageStudioTab.STITCHING -> {
                    val bmp = previewBitmap
                    val isHorizontal = stitchDirection == StitchDirection.HORIZONTAL_CLEAN
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.dp, colors.borderSubtle, RoundedCornerShape(14.dp))
                    ) {
                        if (bmp != null && !bmp.isRecycled) {
                            if (isHorizontal) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .horizontalScroll(rememberScrollState()),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Horizontal Stitch",
                                        contentScale = ContentScale.FillHeight,
                                        modifier = Modifier.fillMaxHeight()
                                    )
                                }
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(rememberScrollState()),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Vertical Stitch",
                                        contentScale = ContentScale.FillWidth,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        } else {
                            CircularProgressIndicator(
                                color = colors.textPrimary,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }
                    }
                }
            }
        }

        // 3. CONTEXTUAL MODE CONTROLS (`Minimal`, `Freestyle`, `Poster`, `Stitching`)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (activeTab) {
                CollageStudioTab.MINIMAL -> {
                    // Borders / Color Sub-Tab + Slider / Color Swatches (100552.jpg, 100553.jpg)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = colors.cardFill,
                            border = BorderStroke(1.dp, colors.border)
                        ) {
                            Row(modifier = Modifier.padding(3.dp)) {
                                MinimalBorderSubTab.entries.forEach { st ->
                                    val sel = borderSubTab == st
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(if (sel) colors.primaryButtonFill else Color.Transparent)
                                            .clickable { borderSubTab = st }
                                            .padding(horizontal = 12.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            text = st.label,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (sel) colors.primaryButtonContent else colors.textSecondary
                                        )
                                    }
                                }
                            }
                        }

                        if (borderSubTab == MinimalBorderSubTab.BORDERS) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text("Gap", fontSize = 10.sp, color = colors.textSecondary)
                                    Slider(
                                        value = spacingNorm,
                                        onValueChange = { spacingNorm = it },
                                        valueRange = 0f..0.045f,
                                        modifier = Modifier.weight(1f).height(24.dp),
                                        colors = SliderDefaults.colors(
                                            thumbColor = accentBlue,
                                            activeTrackColor = accentBlue
                                        )
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text("Curve", fontSize = 10.sp, color = colors.textSecondary)
                                    Slider(
                                        value = cornerRadiusNorm,
                                        onValueChange = { cornerRadiusNorm = it },
                                        valueRange = 0f..0.08f,
                                        modifier = Modifier.weight(1f).height(24.dp),
                                        colors = SliderDefaults.colors(
                                            thumbColor = accentBlue,
                                            activeTrackColor = accentBlue
                                        )
                                    )
                                }
                            }
                        } else {
                            LazyRow(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                items(MINIMAL_CANVAS_COLORS) { argb ->
                                    val sel = minimalBgColorArgb == argb
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(Color(argb))
                                            .border(
                                                width = if (sel) 2.5.dp else 1.dp,
                                                color = if (sel) accentBlue else colors.border,
                                                shape = CircleShape
                                            )
                                            .clickable { minimalBgColorArgb = argb }
                                    )
                                }
                            }
                        }
                    }

                    // Ratio Switcher Tile + Dynamic Layout Thumbnails (`2..9` photos — 100552.jpg, 100553.jpg)
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.cardFill)
                                    .border(1.dp, accentBlue, RoundedCornerShape(12.dp))
                                    .clickable { aspectRatio = aspectRatio.next() }
                            ) {
                                Icon(Icons.Outlined.AspectRatio, contentDescription = "Aspect Ratio", tint = accentBlue, modifier = Modifier.size(18.dp))
                                Text(aspectRatio.label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = accentBlue)
                            }
                        }

                        items(availableMinimalLayouts, key = { it.id }) { preset ->
                            val selected = preset.id == activeMinimalLayout.id
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        selectedLayoutId = preset.id
                                        focusedSlotIndex = null
                                    }
                                    .padding(2.dp)
                            ) {
                                Canvas(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (selected) accentBlue.copy(alpha = 0.14f) else colors.cardFill)
                                        .border(
                                            width = if (selected) 2.dp else 1.dp,
                                            color = if (selected) accentBlue else colors.border,
                                            shape = RoundedCornerShape(12.dp)
                                        )
                                        .padding(6.dp)
                                ) {
                                    val gapPx = 2.dp.toPx()
                                    preset.slots.forEach { s ->
                                        val left = s.left * size.width + gapPx * 0.5f
                                        val top = s.top * size.height + gapPx * 0.5f
                                        val w = (s.right - s.left) * size.width - gapPx
                                        val h = (s.bottom - s.top) * size.height - gapPx
                                        drawRoundRect(
                                            color = if (selected) accentBlue else colors.textSecondary.copy(alpha = 0.7f),
                                            topLeft = Offset(left, top),
                                            size = Size(w.coerceAtLeast(2f), h.coerceAtLeast(2f)),
                                            cornerRadius = CornerRadius(2.dp.toPx())
                                        )
                                    }
                                }
                                Text(
                                    text = preset.label,
                                    fontSize = 10.sp,
                                    color = if (selected) accentBlue else colors.textSecondary,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                CollageStudioTab.FREESTYLE -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Drag, pinch & twist cards freely",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = colors.cardFill,
                                border = BorderStroke(1.dp, colors.border),
                                modifier = Modifier.clickable {
                                    freestyleCards = CollageStudioEngine.buildInitialFreestyleCards(workingItems)
                                    selectedFreestyleCardId = null
                                }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Icon(Icons.Rounded.Refresh, null, tint = colors.textPrimary, modifier = Modifier.size(13.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Reset", fontSize = 11.sp, color = colors.textPrimary)
                                }
                            }
                        }
                    }

                    if (freestyleStyle == FreestyleBackdropStyle.CUSTOM_COLOR) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(MINIMAL_CANVAS_COLORS) { argb ->
                                val sel = freestyleCustomColorArgb == argb
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(Color(argb))
                                        .border(if (sel) 2.dp else 1.dp, if (sel) accentBlue else colors.border, CircleShape)
                                        .clickable { freestyleCustomColorArgb = argb }
                                )
                            }
                        }
                    }

                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(FreestyleBackdropStyle.entries, key = { it.name }) { style ->
                            val sel = freestyleStyle == style
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.clickable { freestyleStyle = style }
                            ) {
                                Canvas(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(if (sel) 2.dp else 1.dp, if (sel) accentBlue else colors.border, RoundedCornerShape(12.dp))
                                ) {
                                    drawIntoCanvas { c ->
                                        CollageStudioEngine.drawFreestyleBackdrop(
                                            canvas = c.nativeCanvas,
                                            width = size.width,
                                            height = size.height,
                                            style = style,
                                            customColorArgb = freestyleCustomColorArgb
                                        )
                                    }
                                }
                                Text(
                                    text = style.label,
                                    fontSize = 10.sp,
                                    color = if (sel) accentBlue else colors.textSecondary,
                                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                CollageStudioTab.POSTER -> {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(PosterTemplate.entries, key = { it.name }) { template ->
                            val sel = posterTemplate == template
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        posterTemplate = template
                                        focusedSlotIndex = null
                                    }
                                    .padding(2.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 58.dp, height = 74.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(template.backgroundArgb))
                                        .border(if (sel) 2.dp else 1.dp, if (sel) accentBlue else colors.border, RoundedCornerShape(10.dp))
                                        .padding(5.dp)
                                ) {
                                    Text(
                                        text = template.headline,
                                        color = Color(template.accentTextArgb),
                                        fontSize = 7.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Clip,
                                        modifier = Modifier.align(Alignment.TopCenter)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(40.dp)
                                            .align(Alignment.Center)
                                            .background(Color(template.accentTextArgb).copy(alpha = 0.14f), RoundedCornerShape(4.dp))
                                    )
                                    Text(
                                        text = template.subline,
                                        color = Color(template.accentTextArgb).copy(alpha = 0.7f),
                                        fontSize = 5.sp,
                                        maxLines = 1,
                                        modifier = Modifier.align(Alignment.BottomCenter)
                                    )
                                }
                                Text(
                                    text = template.label,
                                    fontSize = 10.sp,
                                    color = if (sel) accentBlue else colors.textSecondary,
                                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                CollageStudioTab.STITCHING -> {
                    if (stitchDirection == StitchDirection.VERTICAL_FRAMED || stitchDirection == StitchDirection.FILM_STRIP) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Divider", fontSize = 11.sp, color = colors.textSecondary)
                            Slider(
                                value = stitchSpacingRatio,
                                onValueChange = { stitchSpacingRatio = it },
                                valueRange = 0.008f..0.045f,
                                modifier = Modifier.weight(1f),
                                colors = SliderDefaults.colors(thumbColor = accentBlue, activeTrackColor = accentBlue)
                            )
                        }
                    }
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(StitchDirection.entries, key = { it.name }) { dir ->
                            val sel = stitchDirection == dir
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (sel) accentBlue.copy(alpha = 0.16f) else colors.cardFill,
                                border = BorderStroke(if (sel) 1.5.dp else 1.dp, if (sel) accentBlue else colors.border),
                                modifier = Modifier.clickable { stitchDirection = dir }
                            ) {
                                Text(
                                    text = dir.label,
                                    fontSize = 12.sp,
                                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (sel) accentBlue else colors.textPrimary,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 4. BOTTOM 4-TAB BAR (`Minimal`, `Freestyle`, `Poster`, `Stitching`)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CollageStudioTab.entries.forEach { tab ->
                    val selected = tab == activeTab
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (selected) colors.primaryButtonFill else Color.Transparent)
                            .clickable {
                                activeTab = tab
                                focusedSlotIndex = null
                            }
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = tab.label,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) colors.primaryButtonContent else colors.textSecondary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }

    // Slot Replacement Photo Picker Modal
    val replaceIdx = replaceTargetSlotIndex
    if (replaceIdx != null) {
        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = { replaceTargetSlotIndex = null },
            containerColor = colors.surfaceElevated,
            title = {
                Text("Replace Photo in Cell", color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
            },
            text = {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                ) {
                    items(availableItems.filterNot { it.isVideo }.take(90), key = { it.id }) { candidate ->
                        val model = remember(candidate.id, candidate.vaultFilePath, candidate.uri) {
                            candidate.vaultFilePath?.let { File(it) } ?: candidate.uri
                        }
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(model).size(240).build(),
                            imageLoader = AppImageLoader.get(context),
                            contentDescription = candidate.filename,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    if (replaceIdx in workingItems.indices) {
                                        val mutable = workingItems.toMutableList()
                                        mutable[replaceIdx] = candidate
                                        workingItems = mutable
                                        slotCropMap.remove(replaceIdx)
                                    }
                                    focusedSlotIndex = null
                                    replaceTargetSlotIndex = null
                                }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { replaceTargetSlotIndex = null }) {
                    Text("Close", color = colors.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun InteractiveSlotOverlay(
    slots: List<CollageSlot>,
    focusedSlotIndex: Int?,
    onSlotTap: (Int) -> Unit,
    onSlotPanZoom: (Int, Float, Float, Float) -> Unit
) {
    val density = LocalDensity.current
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val boxW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val boxH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        slots.forEachIndexed { idx, slot ->
            val leftPx = slot.left * boxW
            val topPx = slot.top * boxH
            val widthPx = ((slot.right - slot.left) * boxW).coerceAtLeast(12f)
            val heightPx = ((slot.bottom - slot.top) * boxH).coerceAtLeast(12f)
            val selected = focusedSlotIndex == idx

            Box(
                modifier = Modifier
                    .offset { IntOffset(leftPx.roundToInt(), topPx.roundToInt()) }
                    .size(
                        width = with(density) { widthPx.toDp() },
                        height = with(density) { heightPx.toDp() }
                    )
                    .then(
                        if (selected) {
                            Modifier.border(2.5.dp, Color(0xFF38BDF8), RoundedCornerShape(6.dp))
                        } else {
                            Modifier
                        }
                    )
                    .pointerInput(idx) {
                        detectTapGestures { onSlotTap(idx) }
                    }
                    .pointerInput(idx, widthPx, heightPx) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            if (zoom != 1f || kotlin.math.abs(pan.x) > 1f || kotlin.math.abs(pan.y) > 1f) {
                                onSlotPanZoom(idx, pan.x / widthPx, pan.y / heightPx, zoom)
                            }
                        }
                    }
            )
        }
    }
}

@Composable
private fun FreestyleInteractiveCanvas(
    items: List<ScreenshotItem>,
    aspectRatio: CollageAspectRatio,
    backdropStyle: FreestyleBackdropStyle,
    customColorArgb: Int,
    cards: List<FreestyleCardTransform>,
    selectedCardId: Long?,
    onSelectCard: (Long?) -> Unit,
    onTransformCard: (Long, Float, Float, Float, Float) -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val itemMap = remember(items) { items.associateBy { it.id } }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxHeight()
            .aspectRatio(aspectRatio.aspectFloat, matchHeightConstraintsFirst = true)
            .clip(RoundedCornerShape(14.dp))
            .pointerInput(Unit) {
                detectTapGestures { onSelectCard(null) }
            }
    ) {
        val boxW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val boxH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        Canvas(modifier = Modifier.fillMaxSize()) {
            drawIntoCanvas { c ->
                CollageStudioEngine.drawFreestyleBackdrop(
                    canvas = c.nativeCanvas,
                    width = size.width,
                    height = size.height,
                    style = backdropStyle,
                    customColorArgb = customColorArgb
                )
            }
        }

        val sortedCards = cards.sortedBy { it.zIndex }
        val baseCardDp = with(density) { (boxW * 0.36f).toDp() }
        sortedCards.forEach { card ->
            val item = itemMap[card.itemId] ?: return@forEach
            val isSelected = selectedCardId == card.itemId
            val cardW = baseCardDp * card.scale
            val cardH = cardW * 1.15f
            val cardWPx = with(density) { cardW.toPx() }
            val cardHPx = with(density) { cardH.toPx() }
            val model = remember(item.id, item.vaultFilePath, item.uri) {
                item.vaultFilePath?.let { File(it) } ?: item.uri
            }

            Box(
                modifier = Modifier
                    .offset {
                        val cx = card.centerXNorm * boxW
                        val cy = card.centerYNorm * boxH
                        IntOffset((cx - cardWPx * 0.5f).roundToInt(), (cy - cardHPx * 0.5f).roundToInt())
                    }
                    .size(width = cardW, height = cardH)
                    .graphicsLayer {
                        rotationZ = card.rotationDeg
                    }
                    .shadow(if (isSelected) 10.dp else 4.dp, RoundedCornerShape(8.dp))
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White)
                    .then(
                        if (isSelected) {
                            Modifier.border(2.dp, Color(0xFF38BDF8), RoundedCornerShape(8.dp))
                        } else {
                            Modifier
                        }
                    )
                    .padding(start = 5.dp, end = 5.dp, top = 5.dp, bottom = 14.dp)
                    .pointerInput(card.itemId) {
                        detectTapGestures { onSelectCard(card.itemId) }
                    }
                    .pointerInput(card.itemId, boxW, boxH) {
                        detectTransformGestures { _, pan, zoom, rotation ->
                            onSelectCard(card.itemId)
                            val rad = card.rotationDeg * (PI / 180.0)
                            val dx = pan.x * cos(rad).toFloat() - pan.y * sin(rad).toFloat()
                            val dy = pan.x * sin(rad).toFloat() + pan.y * cos(rad).toFloat()
                            onTransformCard(card.itemId, dx / boxW, dy / boxH, zoom, rotation)
                        }
                    }
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(context).data(model).size(480).build(),
                    imageLoader = AppImageLoader.get(context),
                    contentDescription = item.filename,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(4.dp))
                )
            }
        }
    }
}
