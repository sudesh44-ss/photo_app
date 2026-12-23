package com.example.photo.ui.screens.viewer

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.HideSource
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.data.PersonCluster
import com.example.photo.engine.ai.FaceBatchHelper
import com.example.photo.engine.ai.FaceCalibrationBreakdown
import com.example.photo.engine.ai.FaceCorrectionCommit
import com.example.photo.engine.ai.FaceCorrectionSlot
import com.example.photo.engine.ai.FaceReviewQueueState
import com.example.photo.engine.ai.StagedFaceDecision
import com.example.photo.engine.ai.StagedFaceDecisionType
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.theme.AppRadii
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.AppImageLoader
import kotlinx.coroutines.launch

internal fun accuracyColorForPercent(score: Int, isDark: Boolean): Color = when {
    score <= 25 -> if (isDark) Color(0xFFEF4444) else Color(0xFFDC2626)
    score <= 50 -> if (isDark) Color(0xFFF97316) else Color(0xFFEA580C)
    score <= 90 -> if (isDark) Color(0xFFEAB308) else Color(0xFFCA8A04)
    else -> if (isDark) Color(0xFF22C55E) else Color(0xFF16A34A)
}

/**
 * Multi-Photo Batch Review & Rapid Verification Deck (`Identify & Fix`)
 * styled in Glimpse's Light Mode & AMOLED `#000000` Frosted Liquid Glass design system.
 */
@Composable
fun FaceFeedbackScreen(
    initialImageItem: ScreenshotItem?,
    allPeople: List<PersonCluster>,
    onLoadReviewQueue: suspend () -> FaceReviewQueueState,
    onLoadFaceSlots: suspend (ScreenshotItem) -> List<FaceCorrectionSlot>,
    onCommitBatchCorrections: suspend (Map<Long, List<FaceCorrectionCommit>>) -> Boolean,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val accentColor = if (colors.isDark) Color(0xFF60A5FA) else Color(0xFF2563EB)
    val confirmGreen = if (colors.isDark) Color(0xFF22C55E) else Color(0xFF16A34A)
    val rejectRed = if (colors.isDark) Color(0xFFEF4444) else Color(0xFFDC2626)
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var reviewItems by remember(initialImageItem?.id) {
        mutableStateOf(listOfNotNull(initialImageItem))
    }
    var isLoadingQueue by remember(initialImageItem?.id) { mutableStateOf(true) }
    var isSaving by remember(initialImageItem?.id) { mutableStateOf(false) }

    val slotsByImageId = remember(initialImageItem?.id) {
        mutableStateMapOf<Long, List<FaceCorrectionSlot>>()
    }
    val loadingImageIds = remember(initialImageItem?.id) {
        mutableStateMapOf<Long, Boolean>()
    }
    val stagedDecisions = remember(initialImageItem?.id) {
        mutableStateMapOf<Pair<Long, Int>, StagedFaceDecision>()
    }

    var selectedSlotIndex by remember { mutableIntStateOf(0) }
    var activePickerSlot by remember { mutableStateOf<Pair<Long, FaceCorrectionSlot>?>(null) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var showThumbnailJumpStrip by remember { mutableStateOf(false) }

    val pageCount = reviewItems.size.coerceAtLeast(1)
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { pageCount })

    // Load ordered uncertain-face review queue starting at the tapped image
    LaunchedEffect(initialImageItem?.id) {
        isLoadingQueue = true
        val queue = onLoadReviewQueue()
        val resolved = if (queue.items.isNotEmpty()) queue.items else listOfNotNull(initialImageItem)
        reviewItems = resolved
        isLoadingQueue = false
        if (queue.startIndex in resolved.indices && queue.startIndex != pagerState.currentPage) {
            pagerState.scrollToPage(queue.startIndex)
        }
    }

    // Load active slide faces immediately and prefetch sliding window (+1 / +2 / -1)
    LaunchedEffect(pagerState.currentPage, reviewItems) {
        selectedSlotIndex = 0
        val currentIdx = pagerState.currentPage
        val loadIndices = listOf(currentIdx, currentIdx + 1, currentIdx + 2, currentIdx - 1)
            .filter { it in reviewItems.indices }
            .distinct()
        for (idx in loadIndices) {
            val targetItem = reviewItems[idx]
            if (!slotsByImageId.containsKey(targetItem.id) && loadingImageIds[targetItem.id] != true) {
                loadingImageIds[targetItem.id] = true
                val loaded = try {
                    onLoadFaceSlots(targetItem)
                } finally {
                    loadingImageIds[targetItem.id] = false
                }
                slotsByImageId[targetItem.id] = loaded
            }
        }
    }

    DisposableEffect(initialImageItem?.id) {
        onDispose {
            slotsByImageId.values.flatten().forEach { slot ->
                val bmp = slot.faceCropBitmap
                if (bmp != null && !bmp.isRecycled) bmp.recycle()
            }
        }
    }

    val handleBackNavigation = {
        if (stagedDecisions.isNotEmpty()) {
            showDiscardDialog = true
        } else {
            onBackClick()
        }
    }

    BackHandler(enabled = !isSaving) {
        handleBackNavigation()
    }

    val currentItem = reviewItems.getOrNull(pagerState.currentPage) ?: initialImageItem
    val currentSlots = currentItem?.let { slotsByImageId[it.id] }.orEmpty()
    val isCurrentLoading = isLoadingQueue || (currentItem != null && !slotsByImageId.containsKey(currentItem.id))
    val reviewedImageCount = FaceBatchHelper.countReviewedImages(stagedDecisions.values)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // 1. TOP BAR (`Back` | `Identify & Fix` + reviewed count | `Done` Final Batch Commit)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = handleBackNavigation,
                enabled = !isSaving,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceElevated)
                    .border(1.dp, colors.border, CircleShape)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = colors.textPrimary
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Identify & Fix",
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 17.sp
                    )
                )
                if (reviewedImageCount > 0) {
                    Text(
                        text = "$reviewedImageCount reviewed",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = confirmGreen,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp
                        )
                    )
                }
            }

            Button(
                onClick = {
                    if (isSaving) return@Button
                    val batchMap = FaceBatchHelper.buildBatchCommitMap(stagedDecisions.values)
                    if (batchMap.isEmpty()) {
                        onBackClick()
                        return@Button
                    }
                    isSaving = true
                    scope.launch {
                        onCommitBatchCorrections(batchMap)
                        isSaving = false
                        Toast.makeText(
                            context,
                            "Saved $reviewedImageCount photo review${if (reviewedImageCount == 1) "" else "s"}",
                            Toast.LENGTH_SHORT
                        ).show()
                        onBackClick()
                    }
                },
                enabled = !isLoadingQueue && !isSaving,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentColor,
                    contentColor = if (colors.isDark) Color.Black else Color.White
                )
            ) {
                Text(
                    text = if (isSaving) "Saving..." else "Done",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
            }
        }

        // 2. SWIPEABLE 4:3 IMAGE STAGE (`HorizontalPager`)
        if (reviewItems.isNotEmpty()) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth()
            ) { pageIndex ->
                val pageItem = reviewItems[pageIndex]
                val pageSlots = slotsByImageId[pageItem.id].orEmpty()
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .aspectRatio(4f / 3f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (colors.isDark) Color(0xFF0A0A0D) else Color(0xFFF3F4F6))
                        .border(1.dp, colors.border, RoundedCornerShape(20.dp))
                ) {
                    AsyncImage(
                        model = ImageRequest.Builder(context).data(pageItem.uri).build(),
                        imageLoader = AppImageLoader.get(context),
                        contentDescription = pageItem.filename,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )

                    val wPx = constraints.maxWidth.toFloat()
                    val hPx = constraints.maxHeight.toFloat()
                    val imgAspect = if (pageItem.height > 0) {
                        pageItem.width.toFloat() / pageItem.height.toFloat()
                    } else 4f / 3f
                    val boxAspect = if (hPx > 0f) wPx / hPx else 4f / 3f

                    val (renderW, renderH, offsetX, offsetY) = if (imgAspect > boxAspect) {
                        val rw = wPx
                        val rh = wPx / imgAspect
                        listOf(rw, rh, 0f, (hPx - rh) * 0.5f)
                    } else {
                        val rh = hPx
                        val rw = hPx * imgAspect
                        listOf(rw, rh, (wPx - rw) * 0.5f, 0f)
                    }

                    val activePageSlot = if (pageIndex == pagerState.currentPage) {
                        pageSlots.firstOrNull { it.slotIndex == selectedSlotIndex } ?: pageSlots.firstOrNull()
                    } else {
                        null
                    }
                    val padPx = with(androidx.compose.ui.platform.LocalDensity.current) { 10.dp.toPx() }
                    val targetDimAlpha = if (activePageSlot != null) 0.55f else 0f
                    val animatedDimAlpha by animateFloatAsState(
                        targetValue = targetDimAlpha,
                        animationSpec = tween(durationMillis = 220),
                        label = "faceSpotlightDimAlpha"
                    )
                    val targetCutoutRect = if (activePageSlot != null) {
                        val nb = activePageSlot.normalizedBounds
                        val l = (offsetX + nb.left * renderW - padPx).coerceAtLeast(0f)
                        val t = (offsetY + nb.top * renderH - padPx).coerceAtLeast(0f)
                        val r = (offsetX + nb.right * renderW + padPx).coerceAtMost(wPx)
                        val b = (offsetY + nb.bottom * renderH + padPx).coerceAtMost(hPx)
                        Rect(l, t, r.coerceAtLeast(l + 1f), b.coerceAtLeast(t + 1f))
                    } else {
                        Rect(wPx * 0.5f, hPx * 0.5f, wPx * 0.5f + 1f, hPx * 0.5f + 1f)
                    }
                    val animatedCutoutRect by animateRectAsState(
                        targetValue = targetCutoutRect,
                        animationSpec = tween(durationMillis = 220),
                        label = "faceSpotlightRect"
                    )

                    // Spotlight dim scrim with offscreen BlendMode.Clear cutout around focused face
                    if (animatedDimAlpha > 0.01f && activePageSlot != null) {
                        Canvas(
                            modifier = Modifier
                                .matchParentSize()
                                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                        ) {
                            drawRect(color = Color.Black.copy(alpha = animatedDimAlpha))
                            drawRoundRect(
                                color = Color.Transparent,
                                topLeft = Offset(animatedCutoutRect.left, animatedCutoutRect.top),
                                size = Size(animatedCutoutRect.width, animatedCutoutRect.height),
                                cornerRadius = CornerRadius(24f, 24f),
                                blendMode = BlendMode.Clear
                            )
                        }
                    }

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        pageSlots.forEach { slot ->
                            val nb = slot.normalizedBounds
                            val left = offsetX + nb.left * renderW
                            val top = offsetY + nb.top * renderH
                            val rectW = (nb.right - nb.left) * renderW
                            val rectH = (nb.bottom - nb.top) * renderH
                            val staged = stagedDecisions[pageItem.id to slot.slotIndex]
                            val isSelected = pageIndex == pagerState.currentPage && slot.slotIndex == selectedSlotIndex
                            val ringColor = when {
                                staged?.decisionType == StagedFaceDecisionType.IGNORED -> rejectRed
                                staged?.decisionType == StagedFaceDecisionType.NOT_SURE -> Color(0xFFF59E0B)
                                staged != null -> confirmGreen
                                isSelected -> accentColor
                                else -> Color.White.copy(alpha = 0.72f)
                            }
                            if (isSelected) {
                                drawRoundRect(
                                    color = ringColor,
                                    topLeft = Offset(animatedCutoutRect.left, animatedCutoutRect.top),
                                    size = Size(animatedCutoutRect.width, animatedCutoutRect.height),
                                    cornerRadius = CornerRadius(24f, 24f),
                                    style = Stroke(width = 2.dp.toPx())
                                )
                            } else {
                                drawRoundRect(
                                    color = ringColor,
                                    topLeft = Offset(left, top),
                                    size = Size(rectW, rectH),
                                    cornerRadius = CornerRadius(14f, 14f),
                                    style = Stroke(width = if (staged != null) 4.5f else 3f)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 3. 5-ELEMENT QUICK-DECISION & NAVIGATION BAR DIRECTLY BENEATH THE 4:3 IMAGE
        val activeSlot = currentSlots.firstOrNull { it.slotIndex == selectedSlotIndex } ?: currentSlots.firstOrNull()
        val canPrev = pagerState.currentPage > 0
        val canNext = pagerState.currentPage < (reviewItems.size - 1).coerceAtLeast(0)
        val totalCount = reviewItems.size.coerceAtLeast(1)
        val activeStage = if (currentItem != null && activeSlot != null) {
            stagedDecisions[currentItem.id to activeSlot.slotIndex]
        } else null

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Far Left: Circular X (Reject / Wrong Match)
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(rejectRed.copy(alpha = if (colors.isDark) 0.16f else 0.10f))
                    .border(
                        width = if (activeStage?.decisionType == StagedFaceDecisionType.IGNORED ||
                            activeStage?.decisionType == StagedFaceDecisionType.REASSIGNED) 1.8.dp else 1.dp,
                        color = rejectRed.copy(alpha = 0.55f),
                        shape = CircleShape
                    )
                    .clickable(enabled = !isCurrentLoading && activeSlot != null && currentItem != null) {
                        val slot = activeSlot ?: return@clickable
                        val item = currentItem ?: return@clickable
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val suggested = slot.suggestedCandidate
                        val existing = stagedDecisions[item.id to slot.slotIndex]
                        if (suggested != null && existing?.targetPersonId != suggested.personId) {
                            stagedDecisions[item.id to slot.slotIndex] = StagedFaceDecision(
                                imageId = item.id,
                                slotIndex = slot.slotIndex,
                                oldPersonId = slot.currentPersonId,
                                decisionType = StagedFaceDecisionType.REASSIGNED,
                                targetPersonId = suggested.personId,
                                targetPersonName = suggested.name ?: "Person #${suggested.personId}",
                                normalizedBoundsJson = slot.normalizedBounds.toJsonString(),
                                faceEmbedding = slot.faceEmbedding,
                                poseBucket = slot.poseBucket,
                                yawDeg = slot.yawDeg,
                                gender = slot.gender,
                                faceCropBitmap = slot.faceCropBitmap,
                                calibrationBreakdownJson = slot.calibrationBreakdown
                                    ?.copy(usedVerifiedAnchor = true)
                                    ?.toJson()
                                    .orEmpty()
                            )
                        } else {
                            activePickerSlot = item.id to slot
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Reject AI match",
                    tint = rejectRed,
                    modifier = Modifier.size(22.dp)
                )
            }

            // Inner Left: Dedicated Previous (<) button
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .alpha(if (canPrev) 1f else 0.36f)
                    .clip(CircleShape)
                    .background(colors.surfaceElevated)
                    .border(1.dp, colors.border, CircleShape)
                    .clickable(enabled = canPrev) {
                        scope.launch {
                            pagerState.animateScrollToPage((pagerState.currentPage - 1).coerceAtLeast(0))
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = "Previous image",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }

            // Center: Live Counter Pill ("2 / 33")
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.cardFillBrush)
                    .border(1.dp, colors.border, CircleShape)
                    .clickable(enabled = reviewItems.size > 1) {
                        showThumbnailJumpStrip = !showThumbnailJumpStrip
                    }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "${pagerState.currentPage + 1} / $totalCount",
                    style = MaterialTheme.typography.labelLarge.copy(
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        fontFeatureSettings = "tnum"
                    )
                )
            }

            // Inner Right: Dedicated Next (>) button
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .alpha(if (canNext) 1f else 0.36f)
                    .clip(CircleShape)
                    .background(colors.surfaceElevated)
                    .border(1.dp, colors.border, CircleShape)
                    .clickable(enabled = canNext) {
                        scope.launch {
                            pagerState.animateScrollToPage((pagerState.currentPage + 1).coerceAtMost(totalCount - 1))
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = "Next image",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }

            // Far Right: Circular Check (Accept / Confirm Match -> 100% Green + Auto-Advance)
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(confirmGreen.copy(alpha = if (colors.isDark) 0.18f else 0.12f))
                    .border(
                        width = if (activeStage != null && activeStage.decisionType != StagedFaceDecisionType.IGNORED) 1.8.dp else 1.dp,
                        color = confirmGreen.copy(alpha = 0.60f),
                        shape = CircleShape
                    )
                    .clickable(enabled = !isCurrentLoading && activeSlot != null && currentItem != null) {
                        val slot = activeSlot ?: return@clickable
                        val item = currentItem ?: return@clickable
                        val key = item.id to slot.slotIndex
                        val existing = stagedDecisions[key]
                        if (existing != null && existing.decisionType != StagedFaceDecisionType.IGNORED) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (canNext) {
                                scope.launch {
                                    pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                }
                            }
                            return@clickable
                        }

                        val resolvedTargetId = slot.currentPersonId ?: slot.suggestedCandidate?.personId
                        if (resolvedTargetId == null) {
                            activePickerSlot = item.id to slot
                            return@clickable
                        }

                        val decisionType = if (slot.currentPersonId != null) {
                            StagedFaceDecisionType.CONFIRMED
                        } else {
                            StagedFaceDecisionType.REASSIGNED
                        }
                        val resolvedName = if (slot.currentPersonId != null) {
                            slot.currentPersonName
                        } else {
                            slot.suggestedCandidate?.name
                        }

                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        stagedDecisions[key] = StagedFaceDecision(
                            imageId = item.id,
                            slotIndex = slot.slotIndex,
                            oldPersonId = slot.currentPersonId,
                            decisionType = decisionType,
                            targetPersonId = resolvedTargetId,
                            targetPersonName = resolvedName,
                            normalizedBoundsJson = slot.normalizedBounds.toJsonString(),
                            faceEmbedding = slot.faceEmbedding,
                            poseBucket = slot.poseBucket,
                            yawDeg = slot.yawDeg,
                            gender = slot.gender,
                            faceCropBitmap = slot.faceCropBitmap,
                            calibrationBreakdownJson = slot.calibrationBreakdown
                                ?.copy(usedVerifiedAnchor = true)
                                ?.toJson()
                                .orEmpty()
                        )
                        if (canNext) {
                            scope.launch {
                                pagerState.animateScrollToPage(pagerState.currentPage + 1)
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Confirm face match",
                    tint = confirmGreen,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // Optional Quick Thumbnail Jump Strip (toggled by tapping "2 / 33")
        AnimatedVisibility(visible = showThumbnailJumpStrip && reviewItems.size > 1) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                itemsIndexed(reviewItems, key = { _, it -> it.id }) { idx, thumbItem ->
                    val isPageSelected = idx == pagerState.currentPage
                    val itemDecisions = stagedDecisions.values.filter { it.imageId == thumbItem.id }
                    val dotColor = when {
                        itemDecisions.any { it.decisionType == StagedFaceDecisionType.IGNORED } -> rejectRed
                        itemDecisions.isNotEmpty() -> confirmGreen
                        else -> null
                    }
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .border(
                                width = if (isPageSelected) 2.dp else 1.dp,
                                color = if (isPageSelected) accentColor else colors.border,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable {
                                scope.launch { pagerState.animateScrollToPage(idx) }
                            }
                    ) {
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(thumbItem.uri).build(),
                            imageLoader = AppImageLoader.get(context),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (dotColor != null) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(3.dp)
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                                    .border(1.dp, colors.background, CircleShape)
                            )
                        }
                    }
                }
            }
        }

        // 4. SYNCHRONIZED 3-SLOT FACE IDENTITY CARDS & ACCURACY BAR
        if (isCurrentLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(color = accentColor, modifier = Modifier.size(28.dp))
                    Text(
                        text = "Analyzing faces & runner-up matches...",
                        style = MaterialTheme.typography.bodySmall.copy(color = colors.textSecondary)
                    )
                }
            }
        } else if (currentSlots.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No recognizable faces detected in this image.",
                    style = MaterialTheme.typography.bodyMedium.copy(color = colors.textSecondary),
                    textAlign = TextAlign.Center
                )
            }
        } else {
            val activeImgId = currentItem?.id ?: return@Column
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(currentSlots, key = { _, s -> "${activeImgId}_${s.slotIndex}" }) { _, slot ->
                    val staged = stagedDecisions[activeImgId to slot.slotIndex]
                    val isRowSelected = slot.slotIndex == selectedSlotIndex
                    val suggested = slot.suggestedCandidate

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(AppRadii.cardLarge))
                            .background(colors.cardFillBrush)
                            .border(
                                width = if (isRowSelected) 1.5.dp else 1.dp,
                                color = if (isRowSelected) accentColor else colors.border,
                                shape = RoundedCornerShape(AppRadii.cardLarge)
                            )
                            .clickable { selectedSlotIndex = slot.slotIndex }
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Face #${slot.slotIndex + 1}",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = colors.textSecondary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                            val targetBadge = when (staged?.decisionType) {
                                StagedFaceDecisionType.CONFIRMED -> "Verified: ${staged.targetPersonName ?: "Matched person"}"
                                StagedFaceDecisionType.REASSIGNED -> "Will assign to: ${staged.targetPersonName ?: "Selected"}"
                                StagedFaceDecisionType.NEW_PERSON -> "Will assign to: + ${staged.createNewName}"
                                StagedFaceDecisionType.IGNORED -> "Will ignore (Not a person)"
                                StagedFaceDecisionType.NOT_SURE -> "Skipped (Not sure)"
                                null -> null
                            }
                            if (targetBadge != null) {
                                val badgeColor = when (staged?.decisionType) {
                                    StagedFaceDecisionType.IGNORED -> rejectRed
                                    StagedFaceDecisionType.CONFIRMED -> confirmGreen
                                    StagedFaceDecisionType.NOT_SURE -> Color(0xFFF59E0B)
                                    else -> accentColor
                                }
                                Text(
                                    text = targetBadge,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = badgeColor,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // 3-SLOT IDENTITY CORRECTION ROW
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.Top
                        ) {
                            // SLOT 1 (Left): Detected Face
                            val isConfirmedCurrent = staged?.decisionType == StagedFaceDecisionType.CONFIRMED
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable(enabled = slot.currentPersonId != null) {
                                        selectedSlotIndex = slot.slotIndex
                                        val pid = slot.currentPersonId ?: return@clickable
                                        stagedDecisions[activeImgId to slot.slotIndex] = StagedFaceDecision(
                                            imageId = activeImgId,
                                            slotIndex = slot.slotIndex,
                                            oldPersonId = pid,
                                            decisionType = StagedFaceDecisionType.CONFIRMED,
                                            targetPersonId = pid,
                                            targetPersonName = slot.currentPersonName,
                                            normalizedBoundsJson = slot.normalizedBounds.toJsonString(),
                                            faceEmbedding = slot.faceEmbedding,
                                            poseBucket = slot.poseBucket,
                                            yawDeg = slot.yawDeg,
                                            gender = slot.gender,
                                            faceCropBitmap = slot.faceCropBitmap,
                                            calibrationBreakdownJson = slot.calibrationBreakdown
                                                ?.copy(usedVerifiedAnchor = true)
                                                ?.toJson()
                                                .orEmpty()
                                        )
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(68.dp)
                                        .clip(CircleShape)
                                        .background(colors.surfaceElevated)
                                        .border(
                                            width = if (isConfirmedCurrent) 2.2.dp else 1.5.dp,
                                            color = if (isConfirmedCurrent) confirmGreen else colors.border,
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val crop = slot.faceCropBitmap
                                    if (crop != null && !crop.isRecycled) {
                                        Image(
                                            bitmap = crop.asImageBitmap(),
                                            contentDescription = "Detected face",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize().clip(CircleShape)
                                        )
                                    } else {
                                        PickerPersonAvatar(slot.currentAvatarPath, 68)
                                    }
                                }
                                Text(
                                    text = "Detected Face",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = colors.textPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.sp
                                    ),
                                    maxLines = 1
                                )
                                Text(
                                    text = "Currently: ${slot.currentPersonName?.takeIf { it.isNotBlank() } ?: "Unknown"}",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = if (isConfirmedCurrent) confirmGreen else colors.textSecondary,
                                        fontSize = 10.5.sp
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }

                            // SLOT 2 (Middle): Suggested Match ("Could this be?") or Ignore Toggle
                            val isSuggestedPicked = suggested != null &&
                                staged?.decisionType == StagedFaceDecisionType.REASSIGNED &&
                                staged.targetPersonId == suggested.personId
                            val isIgnorePicked = suggested == null &&
                                staged?.decisionType == StagedFaceDecisionType.IGNORED
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        selectedSlotIndex = slot.slotIndex
                                        if (suggested != null) {
                                            stagedDecisions[activeImgId to slot.slotIndex] = StagedFaceDecision(
                                                imageId = activeImgId,
                                                slotIndex = slot.slotIndex,
                                                oldPersonId = slot.currentPersonId,
                                                decisionType = StagedFaceDecisionType.REASSIGNED,
                                                targetPersonId = suggested.personId,
                                                targetPersonName = suggested.name ?: "Person #${suggested.personId}",
                                                normalizedBoundsJson = slot.normalizedBounds.toJsonString(),
                                                faceEmbedding = slot.faceEmbedding,
                                                poseBucket = slot.poseBucket,
                                                yawDeg = slot.yawDeg,
                                                gender = slot.gender,
                                                faceCropBitmap = slot.faceCropBitmap,
                                                calibrationBreakdownJson = slot.calibrationBreakdown
                                                    ?.copy(usedVerifiedAnchor = true)
                                                    ?.toJson()
                                                    .orEmpty()
                                            )
                                        } else {
                                            if (isIgnorePicked) {
                                                stagedDecisions.remove(activeImgId to slot.slotIndex)
                                            } else {
                                                stagedDecisions[activeImgId to slot.slotIndex] = StagedFaceDecision(
                                                    imageId = activeImgId,
                                                    slotIndex = slot.slotIndex,
                                                    oldPersonId = slot.currentPersonId,
                                                    decisionType = StagedFaceDecisionType.IGNORED,
                                                    normalizedBoundsJson = slot.normalizedBounds.toJsonString(),
                                                    faceEmbedding = slot.faceEmbedding,
                                                    poseBucket = slot.poseBucket,
                                                    yawDeg = slot.yawDeg,
                                                    gender = slot.gender,
                                                    faceCropBitmap = slot.faceCropBitmap
                                                )
                                            }
                                        }
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(68.dp)
                                        .clip(CircleShape)
                                        .background(colors.surfaceElevated),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (suggested != null) {
                                        PickerPersonAvatar(suggested.avatarPath, 64)
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.HideSource,
                                            contentDescription = "Not a person",
                                            tint = if (isIgnorePicked) rejectRed else colors.textSecondary,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        drawCircle(
                                            color = when {
                                                isIgnorePicked -> rejectRed
                                                isSuggestedPicked -> accentColor
                                                else -> accentColor.copy(alpha = 0.55f)
                                            },
                                            style = Stroke(
                                                width = if (isSuggestedPicked || isIgnorePicked) 5f else 3f,
                                                pathEffect = if (isSuggestedPicked) null else PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                                            )
                                        )
                                    }
                                }
                                Text(
                                    text = if (suggested != null) "Could this be?" else "Not a person",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = colors.textPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.sp
                                    ),
                                    maxLines = 1
                                )
                                val subLabel = if (suggested != null) {
                                    suggested.name?.takeIf { it.isNotBlank() } ?: "Person #${suggested.personId}"
                                } else {
                                    if (isIgnorePicked) "Ignore face" else "Tap to ignore"
                                }
                                Text(
                                    text = subLabel,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = if (isSuggestedPicked) accentColor else colors.textSecondary,
                                        fontSize = 10.5.sp
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                                if (suggested != null) {
                                    val matchPct = suggested.confidencePercent
                                        .takeIf { it > 0 }
                                        ?: slot.runnerUpConfidencePercent
                                    val chipColor = accuracyColorForPercent(matchPct, colors.isDark)
                                    Text(
                                        text = "$matchPct%",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = chipColor,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp,
                                            fontFeatureSettings = "tnum"
                                        ),
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(chipColor.copy(alpha = if (colors.isDark) 0.16f else 0.12f))
                                            .border(0.75.dp, chipColor.copy(alpha = 0.45f), CircleShape)
                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                            }

                            // SLOT 3 (Right): More / New (+)
                            val isCustomPicked = staged != null && (
                                staged.decisionType == StagedFaceDecisionType.NEW_PERSON ||
                                    (staged.decisionType == StagedFaceDecisionType.REASSIGNED && !isSuggestedPicked)
                                )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        selectedSlotIndex = slot.slotIndex
                                        activePickerSlot = activeImgId to slot
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(68.dp)
                                        .clip(CircleShape)
                                        .background(if (isCustomPicked) accentColor.copy(alpha = 0.18f) else colors.surfaceElevated)
                                        .border(
                                            width = if (isCustomPicked) 2.dp else 1.2.dp,
                                            color = if (isCustomPicked) accentColor else colors.border,
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isCustomPicked) Icons.Rounded.Check else Icons.Rounded.Add,
                                        contentDescription = "Choose or create person",
                                        tint = if (isCustomPicked) accentColor else colors.textPrimary,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                                Text(
                                    text = "More / New",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = colors.textPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 11.sp
                                    ),
                                    maxLines = 1
                                )
                                Text(
                                    text = when {
                                        staged?.decisionType == StagedFaceDecisionType.NEW_PERSON -> "+ ${staged.createNewName}"
                                        isCustomPicked -> staged?.targetPersonName ?: "Selected"
                                        else -> "Pick or create"
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = if (isCustomPicked) accentColor else colors.textSecondary,
                                        fontSize = 10.5.sp
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        // Explicit Not-Sure (?) & Not-a-Person chips even when a Suggested Match is displayed
                        val markedNotSure = staged?.decisionType == StagedFaceDecisionType.NOT_SURE
                        val notSureAmber = Color(0xFFF59E0B)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (markedNotSure) Color(0x28F59E0B) else colors.surfaceElevated)
                                    .border(
                                        1.dp,
                                        if (markedNotSure) notSureAmber else colors.border,
                                        CircleShape
                                    )
                                    .clickable {
                                        if (markedNotSure) {
                                            stagedDecisions.remove(activeImgId to slot.slotIndex)
                                        } else {
                                            stagedDecisions[activeImgId to slot.slotIndex] = StagedFaceDecision(
                                                imageId = activeImgId,
                                                slotIndex = slot.slotIndex,
                                                oldPersonId = slot.currentPersonId,
                                                decisionType = StagedFaceDecisionType.NOT_SURE,
                                                normalizedBoundsJson = slot.normalizedBounds.toJsonString(),
                                                faceEmbedding = slot.faceEmbedding,
                                                poseBucket = slot.poseBucket,
                                                yawDeg = slot.yawDeg,
                                                gender = slot.gender,
                                                faceCropBitmap = slot.faceCropBitmap
                                            )
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "?",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = if (markedNotSure) notSureAmber else colors.textSecondary,
                                        fontSize = 11.sp
                                    )
                                )
                                Text(
                                    text = if (markedNotSure) "Skipped (Not sure)" else "Not sure",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = if (markedNotSure) notSureAmber else colors.textSecondary,
                                        fontSize = 10.5.sp
                                    )
                                )
                            }
                            if (suggested != null) {
                                val markedIgnore = staged?.decisionType == StagedFaceDecisionType.IGNORED
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (markedIgnore) Color(0x28F87171) else colors.surfaceElevated)
                                        .border(
                                            1.dp,
                                            if (markedIgnore) rejectRed else colors.border,
                                            CircleShape
                                        )
                                        .clickable {
                                            if (markedIgnore) {
                                                stagedDecisions.remove(activeImgId to slot.slotIndex)
                                            } else {
                                                stagedDecisions[activeImgId to slot.slotIndex] = StagedFaceDecision(
                                                    imageId = activeImgId,
                                                    slotIndex = slot.slotIndex,
                                                    oldPersonId = slot.currentPersonId,
                                                    decisionType = StagedFaceDecisionType.IGNORED,
                                                    normalizedBoundsJson = slot.normalizedBounds.toJsonString(),
                                                    faceEmbedding = slot.faceEmbedding,
                                                    poseBucket = slot.poseBucket,
                                                    yawDeg = slot.yawDeg,
                                                    gender = slot.gender,
                                                    faceCropBitmap = slot.faceCropBitmap
                                                )
                                            }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PersonOutline,
                                        contentDescription = null,
                                        tint = if (markedIgnore) rejectRed else colors.textSecondary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = if (markedIgnore) "Ignoring false face" else "Not a person",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = if (markedIgnore) rejectRed else colors.textSecondary,
                                            fontSize = 10.5.sp
                                        )
                                    )
                                }
                            }
                        }

                        // Color-Coded AI Identification Accuracy Bar & Percentage Readout
                        val isStagedVerified = staged != null &&
                            staged.decisionType != StagedFaceDecisionType.IGNORED &&
                            staged.decisionType != StagedFaceDecisionType.NOT_SURE
                        val isIgnoredState = staged?.decisionType == StagedFaceDecisionType.IGNORED
                        val isNotSureState = staged?.decisionType == StagedFaceDecisionType.NOT_SURE
                        val isVerifiedState = !isIgnoredState && !isNotSureState && (slot.isUserVerified || isStagedVerified)
                        val displayPercent = when {
                            isIgnoredState -> 0
                            isVerifiedState -> 100
                            else -> slot.confidencePercent.coerceIn(0, 100)
                        }
                        val statusTitle = when {
                            isIgnoredState -> "Ignored (Not a person)"
                            isVerifiedState -> "Verified by You (100%)"
                            else -> "AI Identification Accuracy"
                        }
                        FaceAccuracyIndicatorBar(
                            label = statusTitle,
                            percent = displayPercent,
                            isMuted = isIgnoredState,
                            breakdown = slot.calibrationBreakdown
                        )
                    }
                }
            }
        }
    }

    val popupEntry = activePickerSlot
    if (popupEntry != null) {
        val (popupImageId, popupSlot) = popupEntry
        val existingStage = stagedDecisions[popupImageId to popupSlot.slotIndex]
        PersonPickerPopup(
            allPeople = allPeople,
            currentSelectedPersonId = existingStage?.targetPersonId ?: popupSlot.currentPersonId,
            facePreviewBitmap = popupSlot.faceCropBitmap,
            onSelectExistingPerson = { chosen ->
                stagedDecisions[popupImageId to popupSlot.slotIndex] = StagedFaceDecision(
                    imageId = popupImageId,
                    slotIndex = popupSlot.slotIndex,
                    oldPersonId = popupSlot.currentPersonId,
                    decisionType = if (chosen.personId == popupSlot.currentPersonId) {
                        StagedFaceDecisionType.CONFIRMED
                    } else {
                        StagedFaceDecisionType.REASSIGNED
                    },
                    targetPersonId = chosen.personId,
                    targetPersonName = chosen.displayName,
                    normalizedBoundsJson = popupSlot.normalizedBounds.toJsonString(),
                    faceEmbedding = popupSlot.faceEmbedding,
                    poseBucket = popupSlot.poseBucket,
                    yawDeg = popupSlot.yawDeg,
                    gender = popupSlot.gender,
                    faceCropBitmap = popupSlot.faceCropBitmap,
                    calibrationBreakdownJson = popupSlot.calibrationBreakdown
                        ?.copy(usedVerifiedAnchor = true)
                        ?.toJson()
                        .orEmpty()
                )
                activePickerSlot = null
            },
            onCreateNewPerson = { name ->
                stagedDecisions[popupImageId to popupSlot.slotIndex] = StagedFaceDecision(
                    imageId = popupImageId,
                    slotIndex = popupSlot.slotIndex,
                    oldPersonId = popupSlot.currentPersonId,
                    decisionType = StagedFaceDecisionType.NEW_PERSON,
                    createNewName = name,
                    normalizedBoundsJson = popupSlot.normalizedBounds.toJsonString(),
                    faceEmbedding = popupSlot.faceEmbedding,
                    poseBucket = popupSlot.poseBucket,
                    yawDeg = popupSlot.yawDeg,
                    gender = popupSlot.gender,
                    faceCropBitmap = popupSlot.faceCropBitmap,
                    calibrationBreakdownJson = popupSlot.calibrationBreakdown
                        ?.copy(usedVerifiedAnchor = true)
                        ?.toJson()
                        .orEmpty()
                )
                activePickerSlot = null
            },
            onDismiss = { activePickerSlot = null }
        )
    }

    if (showDiscardDialog) {
        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            containerColor = colors.surfaceElevated,
            titleContentColor = colors.textPrimary,
            textContentColor = colors.textSecondary,
            title = { Text("Discard unsaved reviews?", fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    "You have staged reviews for $reviewedImageCount photo${if (reviewedImageCount == 1) "" else "s"}. Tap Done to save them, or discard and exit."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onBackClick()
                    }
                ) {
                    Text("Discard", color = rejectRed, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text("Keep Reviewing", color = accentColor, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }
}

@Composable
private fun FaceAccuracyIndicatorBar(
    label: String,
    percent: Int,
    isMuted: Boolean,
    breakdown: FaceCalibrationBreakdown? = null,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val clamped = percent.coerceIn(0, 100)
    val barColor = if (isMuted) colors.textSecondary else accuracyColorForPercent(clamped, colors.isDark)
    var showMetrics by remember { mutableStateOf(false) }
    val animatedProgress by animateFloatAsState(
        targetValue = clamped / 100f,
        animationSpec = tween(durationMillis = 360),
        label = "faceAccuracyProgress"
    )
    val trackColor = if (colors.isDark) {
        Color.White.copy(alpha = 0.10f)
    } else {
        Color.Black.copy(alpha = 0.08f)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    color = colors.textSecondary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "$clamped%",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = barColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                modifier = Modifier
                    .clip(CircleShape)
                    .background(barColor.copy(alpha = if (colors.isDark) 0.14f else 0.10f))
                    .border(0.75.dp, barColor.copy(alpha = 0.35f), CircleShape)
                    .then(
                        if (breakdown != null) {
                            Modifier.clickable { showMetrics = !showMetrics }
                        } else {
                            Modifier
                        }
                    )
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(50))
                .background(trackColor)
        ) {
            if (animatedProgress > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedProgress.coerceIn(0f, 1f))
                        .height(6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(barColor)
                )
            }
        }
        AnimatedVisibility(visible = showMetrics && breakdown != null) {
            if (breakdown != null) {
                Text(
                    text = breakdown.toReadableSummary(),
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = colors.textSecondary,
                        fontSize = 10.5.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
