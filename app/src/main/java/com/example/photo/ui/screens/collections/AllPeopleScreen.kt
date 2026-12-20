package com.example.photo.ui.screens.collections

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CallMerge
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.zIndex
import com.example.photo.data.FaceReviewSuggestionUi
import com.example.photo.data.PersonCluster
import com.example.photo.data.UserPreferencesRepository
import com.example.photo.data.mergeFilteredReorderIntoAllClusters
import com.example.photo.data.partitionMyFaceAndFilteredClusters
import com.example.photo.data.reorderNamedPersonClusters
import com.example.photo.data.reorderPersonClustersWithinSection
import com.example.photo.data.resolveMyFaceCluster
import com.example.photo.data.sortPersonClusters
import com.example.photo.data.sortPersonClustersAlphabetically
import com.example.photo.engine.ai.FaceClusteringEngine
import com.example.photo.engine.ai.FaceGender
import com.example.photo.ui.components.EmptyState
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.rememberShakeListener
import kotlin.math.roundToInt

enum class PeopleGenderFilter(val label: String) {
    ALL("All"),
    MALE("Male"),
    FEMALE("Female")
}

data class PeopleGenderCounts(
    val all: Int,
    val male: Int,
    val female: Int
)

fun computePeopleGenderCounts(people: List<PersonCluster>): PeopleGenderCounts {
    var male = 0
    var female = 0
    for (p in people) {
        when (p.gender) {
            FaceGender.MALE -> male++
            FaceGender.FEMALE -> female++
            FaceGender.UNKNOWN -> {}
        }
    }
    return PeopleGenderCounts(all = people.size, male = male, female = female)
}

fun filterPeopleByGender(
    people: List<PersonCluster>,
    filter: PeopleGenderFilter
): List<PersonCluster> = when (filter) {
    PeopleGenderFilter.ALL -> people
    PeopleGenderFilter.MALE -> people.filter { it.gender == FaceGender.MALE }
    PeopleGenderFilter.FEMALE -> people.filter { it.gender == FaceGender.FEMALE }
}

internal data class PeopleAvatarBounds(
    val cellWidthDp: Float,
    val minDiameterDp: Float,
    val maxDiameterDp: Float
)

internal fun computePeopleAvatarBounds(
    availableWidthDp: Float,
    columns: Int = 3,
    horizontalPaddingDp: Float = 32f,
    gridHorizontalSpacingDp: Float = 12f
): PeopleAvatarBounds {
    val safeColumns = columns.coerceAtLeast(1)
    val totalSpacing = gridHorizontalSpacingDp * (safeColumns - 1)
    val cellWidth = ((availableWidthDp - horizontalPaddingDp - totalSpacing) / safeColumns).coerceAtLeast(74f)
    val minDiameter = 52f
    val maxDiameter = (cellWidth - 10f).coerceAtLeast(64f)
    return PeopleAvatarBounds(
        cellWidthDp = cellWidth,
        minDiameterDp = minDiameter,
        maxDiameterDp = maxDiameter
    )
}

internal fun computePeopleAvatarDiameterDp(
    availableWidthDp: Float,
    scaleFraction: Float,
    columns: Int = 3,
    horizontalPaddingDp: Float = 32f,
    gridHorizontalSpacingDp: Float = 12f
): Float {
    val bounds = computePeopleAvatarBounds(
        availableWidthDp = availableWidthDp,
        columns = columns,
        horizontalPaddingDp = horizontalPaddingDp,
        gridHorizontalSpacingDp = gridHorizontalSpacingDp
    )
    val clamped = scaleFraction.coerceIn(0f, 1f)
    return bounds.minDiameterDp + (bounds.maxDiameterDp - bounds.minDiameterDp) * clamped
}

internal fun findPeopleMergeTargetId(
    draggedId: Long,
    pointerRoot: Offset,
    slotBounds: Map<Long, Rect>,
    mergeCoreRadiusPx: Float
): Long? {
    var bestId: Long? = null
    var bestDistance = Float.MAX_VALUE
    for ((candidateId, rect) in slotBounds) {
        if (candidateId == draggedId) continue
        val distance = (pointerRoot - rect.center).getDistance()
        if (distance <= mergeCoreRadiusPx && distance < bestDistance) {
            bestDistance = distance
            bestId = candidateId
        }
    }
    return bestId
}

internal object PeopleDragMath {
    fun computeEdgeAutoScrollDeltaPx(
        pointerRootY: Float,
        containerTopY: Float,
        containerBottomY: Float,
        edgeZonePx: Float,
        maxStepPx: Float = 24f
    ): Float {
        if (edgeZonePx <= 0f || containerBottomY <= containerTopY) return 0f
        val distFromTop = pointerRootY - containerTopY
        val distFromBottom = containerBottomY - pointerRootY
        return when {
            distFromTop < edgeZonePx -> {
                val intensity = ((edgeZonePx - distFromTop) / edgeZonePx).coerceIn(0.15f, 1f)
                -maxStepPx * intensity
            }
            distFromBottom < edgeZonePx -> {
                val intensity = ((edgeZonePx - distFromBottom) / edgeZonePx).coerceIn(0.15f, 1f)
                maxStepPx * intensity
            }
            else -> 0f
        }
    }

    fun findHitDraggedPersonId(
        pointerRoot: Offset,
        slotBounds: Map<Long, Rect>,
        eligibleIds: Set<Long>
    ): Long? {
        for ((id, rect) in slotBounds) {
            if (id in eligibleIds && rect.contains(pointerRoot)) {
                return id
            }
        }
        return null
    }
}

/**
 * Dedicated "All People" Screen (`Collections -> People -> View all`).
 * - Always keeps named face clusters sorted cleanly above unnamed ("Add name") clusters.
 * - Disables long-press completely on unnamed ("Add name") items.
 * - Supports smooth long-press drag-to-rearrange strictly among named people (persisted in SQLite)
 *   plus a floating Frosted Liquid Glass `Rename` / `Hide` pill on stationary long-press.
 * - Includes an inline Frosted Liquid Glass Avatar Size SeekBar bounded by a strict >= 10dp gap clamp.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AllPeopleScreen(
    visiblePeople: List<PersonCluster>,
    hiddenPeople: List<PersonCluster>,
    reviewSuggestions: List<FaceReviewSuggestionUi> = emptyList(),
    isScanningFaces: Boolean = false,
    faceScanProgress: com.example.photo.engine.ai.FaceScanProgressState = com.example.photo.engine.ai.FaceScanProgressState(),
    avatarScaleFraction: Float = UserPreferencesRepository.DEFAULT_PEOPLE_AVATAR_SCALE,
    shakeToArrangeEnabled: Boolean = false,
    myFaceClusterId: Long? = null,
    onSetMyFaceClusterId: (Long?) -> Unit = {},
    onEnrollMyFaceFromUri: (Uri, (FaceClusteringEngine.MyFaceEnrollmentResult) -> Unit) -> Unit = { _, _ -> },
    onEnrollMyFaceFromBitmap: (Bitmap, (FaceClusteringEngine.MyFaceEnrollmentResult) -> Unit) -> Unit = { _, _ -> },
    onAvatarScaleChange: (Float) -> Unit = {},
    onLoadHiddenPeople: () -> Unit,
    onPersonClick: (PersonCluster) -> Unit,
    onRenamePerson: (Long, String?) -> Unit,
    onHidePerson: (Long) -> Unit = {},
    onReorderNamedPeople: (List<Long>) -> Unit = {},
    onShakeArrangeAlphabetically: () -> Unit = {},
    onMergePeople: (Long, Long) -> Unit,
    onResolveFaceReview: (Long, Boolean) -> Unit = { _, _ -> },
    onOpenPeopleInMemories: () -> Unit = {},
    onScanFacesNow: () -> Unit = {},
    onCleanRebuildFaceClusters: () -> Unit = {},
    onUnhidePerson: (Long) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val clickHoldThresholdPx = remember(density) { with(density) { 8.dp.toPx() } }

    var showHidden by remember { mutableStateOf(false) }
    var selectedGenderFilter by remember { mutableStateOf(PeopleGenderFilter.ALL) }
    var isMergeMode by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var isResizeBarOpen by remember { mutableStateOf(false) }
    var showMyFaceSetupSheet by remember { mutableStateOf(false) }
    var showMyFaceActionPill by remember { mutableStateOf(false) }
    var showCleanRebuildConfirm by remember { mutableStateOf(false) }
    var localScaleFraction by remember(avatarScaleFraction) {
        mutableFloatStateOf(avatarScaleFraction.coerceIn(0f, 1f))
    }
    var measuredGridWidthDp by remember { mutableFloatStateOf(393f) }
    var selectedForMerge by remember { mutableStateOf(emptySet<Long>()) }
    var quickRenameTarget by remember { mutableStateOf<PersonCluster?>(null) }

    // Drag-to-reorder / drop-to-merge + floating action pill state (optimistically locked until Room/ViewModel commits)
    var draggedPersonId by remember { mutableStateOf<Long?>(null) }
    var hoveredMergeTargetId by remember { mutableStateOf<Long?>(null) }
    var pendingDragMergePair by remember { mutableStateOf<Pair<PersonCluster, PersonCluster>?>(null) }
    var pendingSavedOrderIds by remember { mutableStateOf<List<Long>?>(null) }
    var dragPointerRoot by remember { mutableStateOf(Offset.Zero) }
    var dragGrabOffsetInSlot by remember { mutableStateOf(Offset.Zero) }
    var gridContainerRootTopLeft by remember { mutableStateOf(Offset.Zero) }
    var totalDragDistance by remember { mutableFloatStateOf(0f) }
    var actionPillPersonId by remember { mutableStateOf<Long?>(null) }
    val itemBounds = remember { mutableStateMapOf<Long, Rect>() }

    LaunchedEffect(showHidden) {
        if (showHidden) {
            actionPillPersonId = null
            showMyFaceActionPill = false
            onLoadHiddenPeople()
        }
    }

    val basePeople = remember(visiblePeople, hiddenPeople, showHidden) {
        if (showHidden) {
            (visiblePeople + hiddenPeople).distinctBy { it.personId }
        } else {
            visiblePeople
        }
    }

    val myFaceCluster = remember(basePeople, myFaceClusterId) {
        resolveMyFaceCluster(basePeople, myFaceClusterId)
    }

    val genderCounts = remember(basePeople) {
        computePeopleGenderCounts(basePeople)
    }

    val displayedPeople = remember(basePeople, myFaceClusterId, selectedGenderFilter) {
        val (_, remaining) = partitionMyFaceAndFilteredClusters(
            clusters = basePeople,
            myFaceClusterId = myFaceClusterId,
            filterPredicate = { person ->
                when (selectedGenderFilter) {
                    PeopleGenderFilter.ALL -> true
                    PeopleGenderFilter.MALE -> person.gender == FaceGender.MALE
                    PeopleGenderFilter.FEMALE -> person.gender == FaceGender.FEMALE
                }
            }
        )
        sortPersonClusters(remaining)
    }

    var orderedPeople by remember { mutableStateOf(displayedPeople) }
    LaunchedEffect(pendingSavedOrderIds) {
        if (pendingSavedOrderIds != null) {
            kotlinx.coroutines.delay(1500L)
            pendingSavedOrderIds = null
        }
    }
    LaunchedEffect(displayedPeople, draggedPersonId, pendingSavedOrderIds) {
        if (draggedPersonId != null) return@LaunchedEffect
        val pending = pendingSavedOrderIds
        if (pending != null) {
            if (displayedPeople.map { it.personId } == pending) {
                pendingSavedOrderIds = null
                orderedPeople = displayedPeople
            }
        } else {
            orderedPeople = displayedPeople
        }
    }

    val hiddenIdSet = remember(hiddenPeople) { hiddenPeople.map { it.personId }.toSet() }
    var shakeFeedbackBanner by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(shakeFeedbackBanner) {
        if (shakeFeedbackBanner != null) {
            kotlinx.coroutines.delay(2400L)
            shakeFeedbackBanner = null
        }
    }

    rememberShakeListener(
        enabled = shakeToArrangeEnabled && !isMergeMode && !showHidden && basePeople.size > 1,
        onShake = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            actionPillPersonId = null
            val alphaAll = sortPersonClustersAlphabetically(basePeople)
            val alphaSubset = filterPeopleByGender(alphaAll, selectedGenderFilter)
            pendingSavedOrderIds = alphaSubset.map { it.personId }
            orderedPeople = alphaSubset
            onShakeArrangeAlphabetically()
            shakeFeedbackBanner = "Arranged alphabetically by name"
        }
    )

    val colors = LocalAppColors.current
    val isDark = colors.isDark
    val screenBg = if (!isDark) Color(0xFFF4F5F7) else colors.background
    val controlBg = if (!isDark) Color(0xFFFFFFFF) else Color(0xFF141416)
    val controlBorder = if (!isDark) Color(0x1F000000) else Color(0x33FFFFFF)
    val textPrimary = if (!isDark) Color(0xFF0A0A0A) else Color.White
    val textSecondary = if (!isDark) Color(0xFF4B5563) else Color(0xFFA1A1AA)
    val textMuted = if (!isDark) Color(0xFF6B7280) else Color(0xFF71717A)
    val activeBg = if (!isDark) Color(0xFF0A0A0A) else Color.White
    val activeFg = if (!isDark) Color.White else Color.Black

    BackHandler(enabled = isMergeMode || actionPillPersonId != null || showMyFaceActionPill || isResizeBarOpen) {
        when {
            actionPillPersonId != null -> actionPillPersonId = null
            showMyFaceActionPill -> showMyFaceActionPill = false
            isResizeBarOpen -> isResizeBarOpen = false
            isMergeMode -> {
                isMergeMode = false
                selectedForMerge = emptySet()
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(screenBg)
            .statusBarsPadding()
    ) {
        // Top Header with Back, weighted "People" title block, "Merge" pill, and unclipped 40.dp 3-dot Menu (`103461.jpg`)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        actionPillPersonId = null
                        if (isMergeMode) {
                            isMergeMode = false
                            selectedForMerge = emptySet()
                        } else {
                            onBackClick()
                        }
                    },
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(controlBg)
                        .border(1.dp, controlBorder, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = textPrimary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isMergeMode) "Merge" else "People",
                        color = textPrimary,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isMergeMode) {
                            "${selectedForMerge.size} picked"
                        } else if (draggedPersonId != null) {
                            "Drag named faces"
                        } else {
                            val displayCount = orderedPeople.size + if (!showHidden && myFaceCluster != null) 1 else 0
                            "$displayCount clusters${if (showHidden) " · Hidden shown" else ""}"
                        },
                        color = textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Merge toggle pill
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isMergeMode) activeBg else controlBg)
                        .border(1.dp, if (isMergeMode) activeBg else controlBorder, CircleShape)
                        .clickable {
                            actionPillPersonId = null
                            isMergeMode = !isMergeMode
                            selectedForMerge = emptySet()
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.CallMerge,
                            contentDescription = "Merge",
                            tint = if (isMergeMode) activeFg else textPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isMergeMode) "Cancel" else "Merge",
                            color = if (isMergeMode) activeFg else textPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                // 3-Dot (⋮) Overflow Menu (`Show hidden`, `Resize faces`, `People in memories`, `Scan faces`, `Clean rebuild`)
                Box {
                    IconButton(
                        onClick = {
                            actionPillPersonId = null
                            showOverflowMenu = true
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(controlBg)
                            .border(1.dp, controlBorder, CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MoreVert,
                            contentDescription = "People options",
                            tint = textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { showOverflowMenu = false },
                        shape = RoundedCornerShape(16.dp),
                        containerColor = if (!isDark) Color(0xFFFFFFFF) else Color(0xFF141416),
                        border = BorderStroke(1.dp, controlBorder)
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (showHidden) "Hide Hidden Faces" else "Show Hidden Faces",
                                    color = textPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (showHidden) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                                    contentDescription = null,
                                    tint = textPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            trailingIcon = {
                                if (showHidden) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Enabled",
                                        tint = Color(0xFF38BDF8),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            },
                            onClick = {
                                showOverflowMenu = false
                                actionPillPersonId = null
                                showHidden = !showHidden
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (isResizeBarOpen) "Hide Avatar Size Bar" else "Resize Face Circles",
                                    color = textPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                            },
                            leadingIcon = {
                                CircleScaleStrokeIcon(
                                    tint = textPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            trailingIcon = {
                                if (isResizeBarOpen) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Open",
                                        tint = Color(0xFF38BDF8),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            },
                            onClick = {
                                showOverflowMenu = false
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                actionPillPersonId = null
                                isResizeBarOpen = !isResizeBarOpen
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "People in memories",
                                    color = textPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.AutoAwesome,
                                    contentDescription = null,
                                    tint = textPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            onClick = {
                                showOverflowMenu = false
                                onOpenPeopleInMemories()
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (isScanningFaces) "Scanning faces..." else "Scan faces now",
                                    color = textPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = null,
                                    tint = textPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            enabled = !isScanningFaces,
                            onClick = {
                                showOverflowMenu = false
                                onScanFacesNow()
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "Clean rebuild face clusters",
                                    color = textPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.AutoAwesome,
                                    contentDescription = null,
                                    tint = Color(0xFF60A5FA),
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            enabled = !isScanningFaces,
                            onClick = {
                                showOverflowMenu = false
                                showCleanRebuildConfirm = true
                            }
                        )
                    }
                }
            }
        }

        // Frosted Liquid Glass Male / Female / All Filter Pills
        if (basePeople.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val filterEntries = listOf(
                    Triple(PeopleGenderFilter.ALL, "All", genderCounts.all),
                    Triple(PeopleGenderFilter.MALE, "Male", genderCounts.male),
                    Triple(PeopleGenderFilter.FEMALE, "Female", genderCounts.female)
                )
                for ((filter, label, count) in filterEntries) {
                    val selected = selectedGenderFilter == filter
                    Surface(
                        shape = CircleShape,
                        color = if (selected) activeBg else controlBg,
                        border = BorderStroke(1.dp, if (selected) activeBg else controlBorder),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                actionPillPersonId = null
                                selectedGenderFilter = filter
                            }
                    ) {
                    Text(
                        text = "$label ($count)",
                        color = if (selected) activeFg else textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }

    AnimatedVisibility(
        visible = shakeFeedbackBanner != null,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = CircleShape,
                color = if (isDark) Color(0xE614181F) else Color(0xFAFFFFFF),
                border = BorderStroke(1.dp, controlBorder),
                shadowElevation = if (isDark) 0.dp else 4.dp
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = if (isDark) Color(0xFF34D399) else Color(0xFF16A34A),
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = shakeFeedbackBanner.orEmpty(),
                        color = textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
    }

    // Inline Frosted Liquid Glass Avatar Size SeekBar Pill
        AnimatedVisibility(
            visible = isResizeBarOpen,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            val scalePct = (localScaleFraction * 100f).roundToInt().coerceIn(0, 100)
            val liveDiameterDp = remember(measuredGridWidthDp, localScaleFraction) {
                computePeopleAvatarDiameterDp(
                    availableWidthDp = measuredGridWidthDp,
                    scaleFraction = localScaleFraction
                ).roundToInt()
            }
            val barBg = if (isDark) Color(0xCC121216) else Color(0xF5FFFFFF)
            val barBorder = if (isDark) Color(0x44FFFFFF) else Color(0x1F000000)

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = barBg,
                border = BorderStroke(1.dp, barBorder),
                shadowElevation = if (isDark) 0.dp else 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Avatar size",
                                color = textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Surface(
                                shape = CircleShape,
                                color = if (isDark) Color(0x22FFFFFF) else Color(0x120A0A0A)
                            ) {
                                Text(
                                    text = "$scalePct% • ${liveDiameterDp}dp",
                                    color = textSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .border(1.dp, controlBorder, CircleShape)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        val def = UserPreferencesRepository.DEFAULT_PEOPLE_AVATAR_SCALE
                                        localScaleFraction = def
                                        onAvatarScaleChange(def)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = "Reset",
                                    color = textSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(activeBg)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        isResizeBarOpen = false
                                    }
                                    .padding(horizontal = 11.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = "Done",
                                    color = activeFg,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .border(1.5.dp, textSecondary, CircleShape)
                        )
                        Slider(
                            value = localScaleFraction,
                            onValueChange = { next ->
                                localScaleFraction = next.coerceIn(0f, 1f)
                            },
                            onValueChangeFinished = {
                                onAvatarScaleChange(localScaleFraction)
                            },
                            valueRange = 0f..1f,
                            colors = SliderDefaults.colors(
                                thumbColor = activeBg,
                                activeTrackColor = activeBg,
                                inactiveTrackColor = if (isDark) Color(0x33FFFFFF) else Color(0x260A0A0A)
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .border(1.6.dp, textPrimary, CircleShape)
                        )
                    }
                }
            }
        }

        if (isMergeMode && selectedForMerge.size >= 2) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Button(
                    onClick = {
                        val selectedList = orderedPeople.filter { it.personId in selectedForMerge }
                        val target = selectedList.firstOrNull { it.isNamed } ?: selectedList.maxByOrNull { it.photoCount }
                        if (target != null) {
                            selectedList.filter { it.personId != target.personId }.forEach { src ->
                                onMergePeople(src.personId, target.personId)
                            }
                            Toast.makeText(
                                context,
                                "Merged ${selectedList.size} clusters into ${target.displayName}",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                        isMergeMode = false
                        selectedForMerge = emptySet()
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = activeBg, contentColor = activeFg),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Merge ${selectedForMerge.size} Selected People",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        if (!isMergeMode && !showHidden && reviewSuggestions.isNotEmpty()) {
            val topSuggestion = reviewSuggestions.first()
            val similarityPct = (topSuggestion.similarity * 100f).roundToInt().coerceIn(50, 99)
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = controlBg,
                border = BorderStroke(1.dp, controlBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy((-10).dp)) {
                        PersonCircularAvatar(
                            avatarPath = topSuggestion.sourcePerson.effectiveAvatarPath,
                            fallbackItem = topSuggestion.sourcePerson.coverItem,
                            sizeDp = 42
                        )
                        PersonCircularAvatar(
                            avatarPath = topSuggestion.targetPerson.effectiveAvatarPath,
                            fallbackItem = topSuggestion.targetPerson.coverItem,
                            sizeDp = 42
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Same person? ($similarityPct% match)",
                            color = textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Close lookalike detected • Confirm before merging",
                            color = textSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .border(1.dp, controlBorder, CircleShape)
                                .clickable { onResolveFaceReview(topSuggestion.suggestionId, false) }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "Different",
                                color = textSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(activeBg)
                                .clickable {
                                    onResolveFaceReview(topSuggestion.suggestionId, true)
                                    Toast.makeText(context, "Merged face clusters", Toast.LENGTH_SHORT).show()
                                }
                                .padding(horizontal = 11.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "Same",
                                color = activeFg,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = isScanningFaces,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            val scanLabel = com.example.photo.engine.ai.FaceScanRecoveryHelper.formatProgressLabel(
                faceScanProgress.copy(isScanning = true)
            )
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = if (isDark) Color(0xCC121216) else Color(0xF5FFFFFF),
                border = BorderStroke(1.dp, controlBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = if (isDark) Color(0xFF7AD3FF) else Color(0xFF1565C0)
                        )
                        Text(
                            text = scanLabel,
                            color = textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                    if (faceScanProgress.totalCount > 0) {
                        LinearProgressIndicator(
                            progress = {
                                (faceScanProgress.scannedCount.toFloat() / faceScanProgress.totalCount.toFloat())
                                    .coerceIn(0f, 1f)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(CircleShape),
                            color = if (isDark) Color(0xFF7AD3FF) else Color(0xFF1565C0),
                            trackColor = if (isDark) Color(0x26FFFFFF) else Color(0x16000000)
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(CircleShape),
                            color = if (isDark) Color(0xFF7AD3FF) else Color(0xFF1565C0),
                            trackColor = if (isDark) Color(0x26FFFFFF) else Color(0x16000000)
                        )
                    }
                }
            }
        }

        val showEmptyHiddenOnly = showHidden && orderedPeople.isEmpty()
        if (showEmptyHiddenOnly) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                EmptyState(
                    icon = AppIcons.Person,
                    title = "No Hidden Profiles",
                    description = "Hidden face clusters will appear here when hidden."
                )
            }
        } else {
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                LaunchedEffect(maxWidth) {
                    measuredGridWidthDp = maxWidth.value
                }
                val bounds = remember(maxWidth) {
                    computePeopleAvatarBounds(
                        availableWidthDp = maxWidth.value,
                        columns = 3,
                        horizontalPaddingDp = 32f,
                        gridHorizontalSpacingDp = 12f
                    )
                }
                val minAvatarDiameter = bounds.minDiameterDp.dp
                val maxAvatarDiameter = bounds.maxDiameterDp.dp
                val targetAvatarDiameter = lerp(
                    minAvatarDiameter,
                    maxAvatarDiameter,
                    localScaleFraction.coerceIn(0f, 1f)
                )
                val animatedAvatarDiameter by animateDpAsState(
                    targetValue = targetAvatarDiameter,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "peopleAvatarDiameter"
                )
                val badgeClockMillis = rememberPeopleBadgeClockMillis()
                val myFaceAccent = if (isDark) Color(0xFF60A5FA) else Color(0xFF2563EB)
                val mergeHoverAccent = Color(0xFF38BDF8)
                val gridState = rememberLazyGridState()
                var gridContainerBounds by remember { mutableStateOf(Rect.Zero) }
                val gapSlopPx = remember(density) { with(density) { 10.dp.toPx() } }
                val edgeZonePx = remember(density) { with(density) { 80.dp.toPx() } }
                // Inner 60% radius of the circular avatar triggers Merge; outer edge / gaps trigger Reorder
                val mergeCoreRadiusPx = remember(density, animatedAvatarDiameter) {
                    with(density) { (animatedAvatarDiameter * 0.34f).toPx() }
                }

                // Smooth 60fps edge auto-scroll when dragging near top/bottom 80dp edges of the grid
                LaunchedEffect(draggedPersonId) {
                    if (draggedPersonId == null) return@LaunchedEffect
                    while (draggedPersonId != null) {
                        val scrollDelta = PeopleDragMath.computeEdgeAutoScrollDeltaPx(
                            pointerRootY = dragPointerRoot.y,
                            containerTopY = gridContainerBounds.top,
                            containerBottomY = gridContainerBounds.bottom,
                            edgeZonePx = edgeZonePx
                        )
                        if (scrollDelta != 0f) {
                            gridState.scrollBy(scrollDelta)
                        }
                        delay(16L)
                    }
                }

                val latestOrderedPeople by rememberUpdatedState(orderedPeople)
                val latestBasePeople by rememberUpdatedState(basePeople)
                val latestMyFaceCluster by rememberUpdatedState(myFaceCluster)

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onGloballyPositioned { coords ->
                            val b = coords.boundsInRoot()
                            gridContainerBounds = b
                            gridContainerRootTopLeft = b.topLeft
                        }
                        .then(
                            if (!isMergeMode && !showHidden) {
                                Modifier.pointerInput(isMergeMode, showHidden, animatedAvatarDiameter) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = { startOffset ->
                                            val pointerRoot = gridContainerRootTopLeft + startOffset
                                            val eligibleIds = latestOrderedPeople.map { it.personId }.toSet()
                                            val hitId = PeopleDragMath.findHitDraggedPersonId(
                                                pointerRoot = pointerRoot,
                                                slotBounds = itemBounds,
                                                eligibleIds = eligibleIds
                                            ) ?: return@detectDragGesturesAfterLongPress

                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            actionPillPersonId = null
                                            showMyFaceActionPill = false
                                            pendingSavedOrderIds = null
                                            val slotRect = itemBounds[hitId]
                                            dragPointerRoot = pointerRoot
                                            dragGrabOffsetInSlot = if (slotRect != null) {
                                                pointerRoot - slotRect.topLeft
                                            } else {
                                                Offset.Zero
                                            }
                                            hoveredMergeTargetId = null
                                            draggedPersonId = hitId
                                            totalDragDistance = 0f
                                        },
                                        onDrag = { change, dragAmount ->
                                            val activeId = draggedPersonId ?: return@detectDragGesturesAfterLongPress
                                            val draggedPerson = latestOrderedPeople.firstOrNull { it.personId == activeId }
                                                ?: return@detectDragGesturesAfterLongPress
                                            change.consume()
                                            dragPointerRoot += dragAmount
                                            totalDragDistance += dragAmount.getDistance()

                                            val mergeCandidateId = findPeopleMergeTargetId(
                                                draggedId = activeId,
                                                pointerRoot = dragPointerRoot,
                                                slotBounds = itemBounds,
                                                mergeCoreRadiusPx = mergeCoreRadiusPx
                                            )
                                            if (mergeCandidateId != null) {
                                                if (hoveredMergeTargetId != mergeCandidateId) {
                                                    hoveredMergeTargetId = mergeCandidateId
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                                return@detectDragGesturesAfterLongPress
                                            }

                                            hoveredMergeTargetId = null
                                            val listSnapshot = latestOrderedPeople
                                            val currentIdx = listSnapshot.indexOfFirst { it.personId == activeId }
                                            if (currentIdx >= 0 && listSnapshot.size > 1 && totalDragDistance >= clickHoldThresholdPx) {
                                                var hitIdx = -1
                                                for (idx in listSnapshot.indices) {
                                                    if (idx == currentIdx) continue
                                                    val cand = listSnapshot[idx]
                                                    if (cand.isNamed != draggedPerson.isNamed) continue
                                                    val candRect = itemBounds[cand.personId] ?: continue
                                                    if (candRect.inflate(gapSlopPx).contains(dragPointerRoot)) {
                                                        hitIdx = idx
                                                        break
                                                    }
                                                }
                                                if (hitIdx >= 0 && hitIdx != currentIdx) {
                                                    orderedPeople = reorderPersonClustersWithinSection(
                                                        clusters = listSnapshot,
                                                        fromIndex = currentIdx,
                                                        toIndex = hitIdx
                                                    )
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                            }
                                        },
                                        onDragEnd = {
                                            val activeId = draggedPersonId ?: return@detectDragGesturesAfterLongPress
                                            val draggedPerson = latestOrderedPeople.firstOrNull { it.personId == activeId }
                                                ?: latestBasePeople.firstOrNull { it.personId == activeId }
                                            val dropMergeTargetId = hoveredMergeTargetId
                                            val wasClickHold = totalDragDistance < clickHoldThresholdPx && dropMergeTargetId == null
                                            hoveredMergeTargetId = null
                                            draggedPersonId = null
                                            if (draggedPerson == null) return@detectDragGesturesAfterLongPress

                                            if (dropMergeTargetId != null) {
                                                val targetCluster = when {
                                                    latestMyFaceCluster?.personId == dropMergeTargetId -> latestMyFaceCluster
                                                    else -> latestOrderedPeople.firstOrNull { it.personId == dropMergeTargetId }
                                                        ?: latestBasePeople.firstOrNull { it.personId == dropMergeTargetId }
                                                }
                                                if (targetCluster != null && targetCluster.personId != draggedPerson.personId) {
                                                    pendingDragMergePair = draggedPerson to targetCluster
                                                }
                                            } else if (wasClickHold) {
                                                if (!draggedPerson.name.isNullOrBlank()) {
                                                    actionPillPersonId = draggedPerson.personId
                                                }
                                            } else {
                                                val listSnapshot = latestOrderedPeople
                                                val orderedIdsSubset = listSnapshot.map { it.personId }
                                                val nonPinnedSorted = sortPersonClusters(
                                                    latestBasePeople.filter { it.personId != latestMyFaceCluster?.personId }
                                                )
                                                val mergedNonPinned = mergeFilteredReorderIntoAllClusters(
                                                    allSortedClusters = nonPinnedSorted,
                                                    reorderedSubset = listSnapshot
                                                )
                                                val myId = latestMyFaceCluster?.personId
                                                val fullOrderedIds = if (myId != null) {
                                                    listOf(myId) + mergedNonPinned
                                                } else {
                                                    mergedNonPinned
                                                }
                                                pendingSavedOrderIds = orderedIdsSubset
                                                if (fullOrderedIds.isNotEmpty()) {
                                                    onReorderNamedPeople(fullOrderedIds)
                                                }
                                            }
                                        },
                                        onDragCancel = {
                                            draggedPersonId = null
                                            hoveredMergeTargetId = null
                                        }
                                    )
                                }
                            } else {
                                Modifier
                            }
                        )
                ) {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(3),
                    userScrollEnabled = draggedPersonId == null,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 36.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                ) {
                    // Permanently pinned Top-Left Slot #1: My Face (Me)
                    if (!showHidden) {
                        item(key = "pinned_my_face_slot") {
                            val meCluster = myFaceCluster
                            val isMeMergeSelected = meCluster != null && meCluster.personId in selectedForMerge
                            val isMeMergeHoverTarget = meCluster != null && hoveredMergeTargetId == meCluster.personId
                            val meSlotScale by animateFloatAsState(
                                targetValue = if (isMeMergeHoverTarget) 1.07f else 1f,
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                label = "meMergeHoverScale"
                            )
                            Box(
                                contentAlignment = Alignment.TopCenter,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .zIndex(if (showMyFaceActionPill || isMeMergeHoverTarget) 10f else 1f)
                                    .onGloballyPositioned { coords ->
                                        if (meCluster != null) {
                                            itemBounds[meCluster.personId] = coords.boundsInRoot()
                                        }
                                    }
                                    .graphicsLayer {
                                        scaleX = meSlotScale
                                        scaleY = meSlotScale
                                    }
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .combinedClickable(
                                            onClick = {
                                                actionPillPersonId = null
                                                showMyFaceActionPill = false
                                                if (meCluster == null) {
                                                    showMyFaceSetupSheet = true
                                                } else if (isMergeMode) {
                                                    selectedForMerge = if (isMeMergeSelected) {
                                                        selectedForMerge - meCluster.personId
                                                    } else {
                                                        selectedForMerge + meCluster.personId
                                                    }
                                                } else {
                                                    onPersonClick(meCluster)
                                                }
                                            },
                                            onLongClick = {
                                                if (!isMergeMode) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    actionPillPersonId = null
                                                    if (meCluster != null) {
                                                        showMyFaceActionPill = true
                                                    } else {
                                                        showMyFaceSetupSheet = true
                                                    }
                                                }
                                            }
                                        )
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (meCluster == null) {
                                            // Unconfigured State: Frosted circle + user face scan icon + `+` badge
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(animatedAvatarDiameter)
                                                    .clip(CircleShape)
                                                    .background(controlBg)
                                                    .border(
                                                        width = 1.5.dp,
                                                        color = myFaceAccent.copy(alpha = 0.65f),
                                                        shape = CircleShape
                                                    )
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Face,
                                                    contentDescription = "Set up My Face",
                                                    tint = myFaceAccent,
                                                    modifier = Modifier.size((animatedAvatarDiameter * 0.42f).coerceIn(26.dp, 42.dp))
                                                )
                                            }
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .padding(2.dp)
                                                    .size(22.dp)
                                                    .clip(CircleShape)
                                                    .background(myFaceAccent)
                                                    .border(1.5.dp, screenBg, CircleShape)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Add,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        } else {
                                            // Configured State: Clean unobstructed circular face avatar (no standalone blue `Me` badge)
                                            PersonCircularAvatar(
                                                avatarPath = meCluster.effectiveAvatarPath,
                                                fallbackItem = meCluster.coverItem,
                                                size = animatedAvatarDiameter
                                            )
                                            if (isMeMergeHoverTarget) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(animatedAvatarDiameter)
                                                        .clip(CircleShape)
                                                        .background(mergeHoverAccent.copy(alpha = 0.16f))
                                                        .border(2.5.dp, mergeHoverAccent, CircleShape)
                                                )
                                            }
                                            if (isMeMergeSelected) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(animatedAvatarDiameter)
                                                        .clip(CircleShape)
                                                        .background(Color(0x66000000))
                                                        .border(2.dp, Color.White, CircleShape),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.Check,
                                                        contentDescription = null,
                                                        tint = Color.White,
                                                        modifier = Modifier.size((animatedAvatarDiameter * 0.34f).coerceIn(18.dp, 30.dp))
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = if (meCluster != null) {
                                            com.example.photo.data.formatPersonDisplayLabel(meCluster.name, isCurrentUser = true)
                                        } else {
                                            "My Face"
                                        },
                                        color = if (meCluster != null) textPrimary else myFaceAccent,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                }

                                if (showMyFaceActionPill && meCluster != null) {
                                    val pillOffsetPx = remember(density) { with(density) { (-48).dp.roundToPx() } }
                                    val pillBorder = if (isDark) {
                                        Brush.verticalGradient(listOf(Color(0x66FFFFFF), Color(0x22FFFFFF)))
                                    } else {
                                        Brush.verticalGradient(listOf(Color(0x22000000), Color(0x14000000)))
                                    }
                                    Popup(
                                        alignment = Alignment.TopCenter,
                                        offset = IntOffset(0, pillOffsetPx),
                                        onDismissRequest = { showMyFaceActionPill = false },
                                        properties = PopupProperties(focusable = true)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(if (isDark) Color(0xEE121216) else Color(0xFCFFFFFF))
                                                .border(1.dp, pillBorder, CircleShape)
                                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .clickable {
                                                        showMyFaceActionPill = false
                                                        showMyFaceSetupSheet = true
                                                    }
                                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Face,
                                                    contentDescription = "Change My Face",
                                                    tint = textPrimary,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                                Spacer(modifier = Modifier.width(5.dp))
                                                Text(
                                                    text = "Change",
                                                    color = textPrimary,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .width(1.dp)
                                                    .height(16.dp)
                                                    .background(controlBorder)
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .clickable {
                                                        showMyFaceActionPill = false
                                                        onSetMyFaceClusterId(null)
                                                        Toast.makeText(context, "Unpinned My Face", Toast.LENGTH_SHORT).show()
                                                    }
                                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Close,
                                                    contentDescription = "Unpin My Face",
                                                    tint = textPrimary,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                                Spacer(modifier = Modifier.width(5.dp))
                                                Text(
                                                    text = "Unpin",
                                                    color = textPrimary,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (orderedPeople.isEmpty() && !showHidden) {
                        item(
                            key = "empty_non_pinned_people_footer",
                            span = { GridItemSpan(3) }
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 24.dp)
                            ) {
                                if (selectedGenderFilter != PeopleGenderFilter.ALL && basePeople.isNotEmpty()) {
                                    EmptyState(
                                        icon = AppIcons.Person,
                                        title = "No Other ${selectedGenderFilter.label} Profiles",
                                        description = "No other people are currently classified as ${selectedGenderFilter.label}."
                                    )
                                    Button(
                                        onClick = { selectedGenderFilter = PeopleGenderFilter.ALL },
                                        shape = CircleShape,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = activeBg,
                                            contentColor = activeFg
                                        ),
                                        border = BorderStroke(1.dp, controlBorder),
                                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp)
                                    ) {
                                        Text(
                                            text = "Show All People",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                } else if (basePeople.isEmpty()) {
                                    EmptyState(
                                        icon = AppIcons.Person,
                                        title = "No Faces Indexed Yet",
                                        description = "Detected people from photos and screenshots will appear here automatically."
                                    )
                                    Button(
                                        onClick = onScanFacesNow,
                                        enabled = !isScanningFaces,
                                        shape = CircleShape,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = activeBg,
                                            contentColor = activeFg,
                                            disabledContainerColor = controlBg,
                                            disabledContentColor = textSecondary
                                        ),
                                        border = BorderStroke(1.dp, controlBorder),
                                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp)
                                    ) {
                                        if (isScanningFaces) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(15.dp),
                                                strokeWidth = 2.dp,
                                                color = textSecondary
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "Scanning faces...",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Outlined.Refresh,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "Scan Faces Now",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                items(orderedPeople, key = { it.personId }) { person ->
                    val isNamed = !person.name.isNullOrBlank()
                    val isHiddenPerson = person.personId in hiddenIdSet
                    val isMergeSelected = person.personId in selectedForMerge
                    val isDragged = draggedPersonId == person.personId
                    val isMergeHoverTarget = hoveredMergeTargetId == person.personId
                    val isActionPillOpen = actionPillPersonId == person.personId
                    val avatarScale by animateFloatAsState(
                        targetValue = if (isMergeHoverTarget) 1.12f else 1f,
                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        label = "personDragScale"
                    )

                    Box(
                        contentAlignment = Alignment.TopCenter,
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(
                                placementSpec = spring(stiffness = Spring.StiffnessMediumLow)
                            )
                            .zIndex(if (isMergeHoverTarget || isActionPillOpen) 10f else 0f)
                            .onGloballyPositioned { coords ->
                                itemBounds[person.personId] = coords.boundsInRoot()
                            }
                            .graphicsLayer {
                                scaleX = avatarScale
                                scaleY = avatarScale
                            }
                            .alpha(if (isDragged) 0.25f else 1f)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    actionPillPersonId = null
                                    if (isMergeMode) {
                                        selectedForMerge = if (isMergeSelected) {
                                            selectedForMerge - person.personId
                                        } else {
                                            selectedForMerge + person.personId
                                        }
                                    } else {
                                        onPersonClick(person)
                                    }
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                PersonCircularAvatar(
                                    avatarPath = person.effectiveAvatarPath,
                                    fallbackItem = person.coverItem,
                                    size = animatedAvatarDiameter,
                                    showNewBadge = !isHiddenPerson && person.isWithinThreeDays(badgeClockMillis)
                                )
                                if (isMergeHoverTarget) {
                                    Box(
                                        modifier = Modifier
                                            .size(animatedAvatarDiameter)
                                            .clip(CircleShape)
                                            .background(mergeHoverAccent.copy(alpha = 0.16f))
                                            .border(2.5.dp, mergeHoverAccent, CircleShape)
                                    )
                                    Surface(
                                        shape = CircleShape,
                                        color = Color(0xFF0EA5E9),
                                        shadowElevation = 6.dp,
                                        modifier = Modifier
                                            .align(Alignment.TopCenter)
                                            .offset(y = (-8).dp)
                                    ) {
                                        Text(
                                            text = "Merge",
                                            color = Color.White,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                if (isDragged || isActionPillOpen) {
                                    Box(
                                        modifier = Modifier
                                            .size(animatedAvatarDiameter)
                                            .clip(CircleShape)
                                            .border(
                                                width = 1.5.dp,
                                                color = if (isDark) Color.White else Color(0xFF0A0A0A),
                                                shape = CircleShape
                                            )
                                    )
                                }
                                if (isMergeSelected) {
                                    Box(
                                        modifier = Modifier
                                            .size(animatedAvatarDiameter)
                                            .clip(CircleShape)
                                            .background(Color(0x66000000))
                                            .border(2.dp, Color.White, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size((animatedAvatarDiameter * 0.34f).coerceIn(18.dp, 30.dp))
                                        )
                                    }
                                }
                                if (isHiddenPerson) {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color(0xCC141416),
                                        border = BorderStroke(1.dp, Color(0x55FFFFFF)),
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .clickable { onUnhidePerson(person.personId) }
                                    ) {
                                        Text(
                                            text = "Unhide",
                                            color = Color.White,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))
                            val label = person.name?.takeIf { it.isNotBlank() } ?: "Add name"
                            Text(
                                text = label,
                                color = if (person.isNamed) textPrimary else textSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (person.isNamed) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                modifier = if (!person.isNamed && !isMergeMode) {
                                    Modifier.clickable { quickRenameTarget = person }
                                } else {
                                    Modifier
                                }
                            )
                        }

                        // Compact Floating Frosted Liquid Glass Action Pill on Stationary Long-Press of Named Face
                        if (isActionPillOpen && isNamed) {
                            val pillOffsetPx = remember(density) { with(density) { (-48).dp.roundToPx() } }
                            val pillBorder = if (isDark) {
                                Brush.verticalGradient(listOf(Color(0x66FFFFFF), Color(0x22FFFFFF)))
                            } else {
                                Brush.verticalGradient(listOf(Color(0x22000000), Color(0x14000000)))
                            }
                            Popup(
                                alignment = Alignment.TopCenter,
                                offset = IntOffset(0, pillOffsetPx),
                                onDismissRequest = { actionPillPersonId = null },
                                properties = PopupProperties(focusable = true)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (isDark) Color(0xEE121216) else Color(0xFCFFFFFF))
                                        .border(1.dp, pillBorder, CircleShape)
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .clickable {
                                                actionPillPersonId = null
                                                quickRenameTarget = person
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DriveFileRenameOutline,
                                            contentDescription = "Rename",
                                            tint = textPrimary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = "Rename",
                                            color = textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .width(1.dp)
                                            .height(16.dp)
                                            .background(controlBorder)
                                    )

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .clickable {
                                                actionPillPersonId = null
                                                onHidePerson(person.personId)
                                                Toast.makeText(context, "Hidden ${person.displayName}", Toast.LENGTH_SHORT).show()
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.VisibilityOff,
                                            contentDescription = "Hide",
                                            tint = textPrimary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = "Hide",
                                            color = textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                    }
                    } // close if (orderedPeople.isEmpty() && !showHidden) ... else
                }

                // Floating Frosted Liquid Glass Lifted Avatar Overlay tracking user's finger at 60/120fps
                val activeDraggedPerson = draggedPersonId?.let { id ->
                    orderedPeople.firstOrNull { it.personId == id }
                        ?: basePeople.firstOrNull { it.personId == id }
                }
                if (activeDraggedPerson != null) {
                    val activeHoverTarget = hoveredMergeTargetId?.let { targetId ->
                        if (myFaceCluster?.personId == targetId) myFaceCluster
                        else orderedPeople.firstOrNull { it.personId == targetId }
                            ?: basePeople.firstOrNull { it.personId == targetId }
                    }
                    val slotBounds = itemBounds[activeDraggedPerson.personId]
                    val slotWidthPx = slotBounds?.width ?: with(density) { animatedAvatarDiameter.toPx() }
                    val localTopLeft = dragPointerRoot - gridContainerRootTopLeft - dragGrabOffsetInSlot
                    val overlayScale by animateFloatAsState(
                        targetValue = 1.15f,
                        animationSpec = spring(stiffness = Spring.StiffnessMedium),
                        label = "floatingDragScale"
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    localTopLeft.x.roundToInt(),
                                    localTopLeft.y.roundToInt()
                                )
                            }
                            .width(with(density) { slotWidthPx.toDp() })
                            .graphicsLayer {
                                scaleX = overlayScale
                                scaleY = overlayScale
                            }
                            .zIndex(100f)
                    ) {
                        if (activeHoverTarget != null) {
                            Surface(
                                shape = CircleShape,
                                color = if (isDark) Color(0xEE0B1726) else Color(0xF5FFFFFF),
                                border = BorderStroke(1.2.dp, mergeHoverAccent),
                                shadowElevation = 18.dp,
                                modifier = Modifier.padding(bottom = 6.dp)
                            ) {
                                Text(
                                    text = "Merge with ${activeHoverTarget.displayName}",
                                    color = if (isDark) mergeHoverAccent else Color(0xFF0369A1),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = Color.Transparent,
                            shadowElevation = 18.dp,
                            border = BorderStroke(
                                width = 2.dp,
                                color = if (activeHoverTarget != null) mergeHoverAccent else Color.White.copy(alpha = 0.85f)
                            ),
                            modifier = Modifier.size(animatedAvatarDiameter)
                        ) {
                            PersonCircularAvatar(
                                avatarPath = activeDraggedPerson.effectiveAvatarPath,
                                fallbackItem = activeDraggedPerson.coverItem,
                                size = animatedAvatarDiameter
                            )
                        }
                    }
                }
                } // close Box wrapper for LazyVerticalGrid + floating drag overlay
            }
        }
    }

    pendingDragMergePair?.let { (source, target) ->
        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = { pendingDragMergePair = null },
            title = {
                Text(
                    text = "Merge \"${source.displayName}\" into \"${target.displayName}\"?",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "All ${source.photoCount} items of ${source.displayName} will be combined into ${target.displayName}.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDragMergePair = null
                        onMergePeople(source.personId, target.personId)
                        Toast.makeText(
                            context,
                            "Merged into ${target.displayName}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                ) {
                    Text("Merge", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                com.example.photo.ui.components.GlimpseSecondaryDialogButton(
                    text = "Cancel",
                    onClick = { pendingDragMergePair = null }
                )
            }
        )
    }

    MyFaceSetupSheet(
        visible = showMyFaceSetupSheet,
        allPeople = visiblePeople,
        currentMyFaceId = myFaceCluster?.personId ?: myFaceClusterId,
        onDismiss = { showMyFaceSetupSheet = false },
        onSelectExistingCluster = { selectedId ->
            onSetMyFaceClusterId(selectedId)
            Toast.makeText(context, "Pinned My Face to Slot #1", Toast.LENGTH_SHORT).show()
        },
        onEnrollFromUri = onEnrollMyFaceFromUri,
        onEnrollFromBitmap = onEnrollMyFaceFromBitmap,
        onUnpinMyFace = if (myFaceCluster != null || myFaceClusterId != null) {
            {
                onSetMyFaceClusterId(null)
                Toast.makeText(context, "Unpinned My Face", Toast.LENGTH_SHORT).show()
            }
        } else {
            null
        }
    )

    if (showCleanRebuildConfirm) {
        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = { showCleanRebuildConfirm = false },
            title = {
                Text(
                    text = "Clean Rebuild Face Clusters?",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Re-extracts 5-point 112x112 ArcFace embeddings across your gallery using strict Complete-Linkage clustering to eliminate cross-person mixing. Saved names stay preserved on anchor photos.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCleanRebuildConfirm = false
                        onCleanRebuildFaceClusters()
                    }
                ) {
                    Text("Rebuild", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                com.example.photo.ui.components.GlimpseSecondaryDialogButton(
                    text = "Cancel",
                    onClick = { showCleanRebuildConfirm = false }
                )
            }
        )
    }

    quickRenameTarget?.let { target ->
        val initialText = com.example.photo.data.stripMeSuffix(target.name)
        var nameFieldValue by remember(target.personId) {
            mutableStateOf(TextFieldValue(initialText, selection = TextRange(initialText.length)))
        }
        var pendingDuplicateMerge by remember(target.personId) { mutableStateOf<PersonCluster?>(null) }
        val focusRequester = remember { FocusRequester() }
        val isEditingExisting = initialText.isNotBlank()

        LaunchedEffect(target.personId) {
            runCatching { focusRequester.requestFocus() }
        }

        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = {
                pendingDuplicateMerge = null
                quickRenameTarget = null
            },
            title = {
                Text(
                    text = if (isEditingExisting) "Rename person" else "Add a name",
                    color = textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                OutlinedTextField(
                    value = nameFieldValue,
                    onValueChange = { nameFieldValue = it },
                    placeholder = { Text("Who is this? (e.g., Sudesh)", color = textMuted) },
                    singleLine = true,
                    colors = com.example.photo.ui.components.glimpseGlassTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                )
            },
            confirmButton = {
                Button(
                    enabled = isEditingExisting || nameFieldValue.text.isNotBlank(),
                    onClick = {
                        val cleanName = com.example.photo.data.stripMeSuffix(nameFieldValue.text)
                        if (cleanName.isEmpty()) {
                            onRenamePerson(target.personId, null)
                            quickRenameTarget = null
                        } else {
                            val duplicate = com.example.photo.data.findDuplicateNamedCluster(
                                clusters = basePeople,
                                candidateName = cleanName,
                                excludePersonId = target.personId
                            )
                            if (duplicate != null) {
                                pendingDuplicateMerge = duplicate
                            } else {
                                onRenamePerson(target.personId, cleanName)
                                quickRenameTarget = null
                            }
                        }
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = activeBg, contentColor = activeFg)
                ) { Text("Save", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                com.example.photo.ui.components.GlimpseSecondaryDialogButton(
                    text = "Cancel",
                    onClick = {
                        pendingDuplicateMerge = null
                        quickRenameTarget = null
                    }
                )
            }
        )

        pendingDuplicateMerge?.let { existingCluster ->
            val existingLabel = existingCluster.name?.takeIf { it.isNotBlank() } ?: existingCluster.displayName
            DuplicatePersonNameMergeDialog(
                existingName = existingLabel,
                existingPhotoCount = existingCluster.count,
                sourcePhotoCount = target.count,
                existingAvatar = {
                    PersonCircularAvatar(
                        avatarPath = existingCluster.effectiveAvatarPath,
                        fallbackItem = existingCluster.coverItem,
                        sizeDp = 56
                    )
                },
                sourceAvatar = {
                    PersonCircularAvatar(
                        avatarPath = target.effectiveAvatarPath,
                        fallbackItem = target.coverItem,
                        sizeDp = 56
                    )
                },
                onConfirmMerge = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onMergePeople(target.personId, existingCluster.personId)
                    pendingDuplicateMerge = null
                    quickRenameTarget = null
                    shakeFeedbackBanner = "Merged into $existingLabel"
                },
                onCancelRename = {
                    pendingDuplicateMerge = null
                    val current = nameFieldValue.text
                    nameFieldValue = TextFieldValue(current, selection = TextRange(0, current.length))
                    runCatching { focusRequester.requestFocus() }
                }
            )
        }
    }
}

@Composable
private fun CircleScaleStrokeIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val strokePx = 1.5.dp.toPx()
        val outerRadius = size.minDimension * 0.42f
        val innerRadius = size.minDimension * 0.21f
        val cx = size.width / 2f
        val cy = size.height / 2f

        // Outer circle ring representing scaled face bounds
        drawCircle(
            color = tint,
            radius = outerRadius,
            center = Offset(cx, cy),
            style = Stroke(width = strokePx)
        )
        // Inner concentric circle representing baseline compact size
        drawCircle(
            color = tint.copy(alpha = 0.65f),
            radius = innerRadius,
            center = Offset(cx, cy),
            style = Stroke(width = strokePx * 0.9f)
        )
        // Diagonal scale ticks (top-right & bottom-left)
        val diag = 0.7071f
        val p1Start = Offset(cx + innerRadius * diag, cy - innerRadius * diag)
        val p1End = Offset(cx + outerRadius * diag, cy - outerRadius * diag)
        drawLine(color = tint, start = p1Start, end = p1End, strokeWidth = strokePx, cap = StrokeCap.Round)

        val p2Start = Offset(cx - innerRadius * diag, cy + innerRadius * diag)
        val p2End = Offset(cx - outerRadius * diag, cy + outerRadius * diag)
        drawLine(color = tint, start = p2Start, end = p2End, strokeWidth = strokePx, cap = StrokeCap.Round)
    }
}
