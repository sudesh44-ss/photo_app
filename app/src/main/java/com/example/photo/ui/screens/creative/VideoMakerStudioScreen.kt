package com.example.photo.ui.screens.creative

import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MovieFilter
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.engine.creative.ExportResolutionPreset
import com.example.photo.engine.creative.TimelineAspectPreset
import com.example.photo.engine.creative.TimelineClip
import com.example.photo.engine.creative.TimelinePrimaryTool
import com.example.photo.engine.creative.TimelineStudioState
import com.example.photo.engine.creative.TimelineTrimSubTool
import com.example.photo.engine.creative.VideoMakerStudioEngine
import com.example.photo.engine.creative.VideoThemePreset
import com.example.photo.engine.editor.MusicMoodFilter
import com.example.photo.engine.editor.VideoAdjustParams
import com.example.photo.engine.editor.VideoAudioTrackSpec
import com.example.photo.engine.editor.VideoEditorState
import com.example.photo.engine.editor.VideoEffectPreset
import com.example.photo.engine.editor.VideoExportEngine
import com.example.photo.engine.editor.VideoExportResult
import com.example.photo.engine.editor.VideoFilterPreset
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.components.ConfirmationDialog
import com.example.photo.ui.components.CreativeMultiPhotoPickerBody
import com.example.photo.ui.screens.editor.VideoMusicSheet
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.AppImageLoader
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Multi-Clip Video Maker & Timeline Studio (`100562.jpg` – `100570.jpg`).
 * Supports mixed photos & videos, Split, Cut trim handles, Copy, Sort reorder,
 * 0.1x–4.0x Speed ruler + Apply-to-all, + Add music, and H.265/4K–480P Media3 Transformer Export.
 */
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoMakerStudioScreen(
    availableItems: List<ScreenshotItem>,
    onBackClick: () -> Unit,
    onSavedVideo: (VideoExportResult) -> Unit,
    initialSelectedItems: List<ScreenshotItem>? = null
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var chosenItems by remember(initialSelectedItems) {
        mutableStateOf(initialSelectedItems?.takeIf { it.isNotEmpty() }?.take(MAX_TIMELINE_CLIPS))
    }

    val initialList = chosenItems
    if (initialList == null) {
        AddClipsPickerScreen(
            availableItems = availableItems,
            maxSelection = MAX_TIMELINE_CLIPS,
            onClose = onBackClick,
            onConfirmSelection = { chosenItems = it }
        )
        return
    }

    var studioState by remember { mutableStateOf(TimelineStudioState()) }
    val undoStack = remember { mutableStateListOf<TimelineStudioState>() }
    val redoStack = remember { mutableStateListOf<TimelineStudioState>() }

    fun pushTimelineState(next: TimelineStudioState, recordUndo: Boolean = true) {
        if (next == studioState) return
        if (recordUndo && studioState.clips.isNotEmpty()) {
            undoStack.add(studioState)
            if (undoStack.size > 40) undoStack.removeAt(0)
            redoStack.clear()
        }
        studioState = next
    }

    fun performUndo() {
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.add(studioState)
        studioState = prev
    }

    fun performRedo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.add(studioState)
        studioState = next
    }

    // Build initial clips metadata when chosenItems arrives
    LaunchedEffect(initialList) {
        val clips = VideoMakerStudioEngine.buildInitialTimelineClips(context, initialList)
        studioState = TimelineStudioState(clips = clips)
        undoStack.clear()
        redoStack.clear()
    }

    // Extracted filmstrip keyframe bitmaps per clip id
    val clipThumbsMap = remember { mutableStateMapOf<Long, List<Bitmap>>() }
    LaunchedEffect(studioState.clips.map { it.sourceItem.id to it.isPhoto }) {
        studioState.clips.forEach { clip ->
            if (!clip.isPhoto && !clipThumbsMap.containsKey(clip.sourceItem.id)) {
                val thumbs = VideoExportEngine.extractFilmstripThumbnails(
                    context = context,
                    uri = clip.sourceItem.uri,
                    durationMs = clip.sourceDurationMs,
                    count = 6
                )
                clipThumbsMap[clip.sourceItem.id] = thumbs
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            clipThumbsMap.values.flatten().forEach { if (!it.isRecycled) it.recycle() }
        }
    }

    // Playback & Tool State
    var playheadMs by remember { mutableLongStateOf(0L) }
    var isPlaying by remember { mutableStateOf(false) }
    var activePrimaryTool by remember { mutableStateOf<TimelinePrimaryTool?>(null) }
    var trimSubTool by remember { mutableStateOf(TimelineTrimSubTool.NONE) }
    var trimSnapshotBeforeEdit by remember { mutableStateOf<TimelineStudioState?>(null) }
    var speedApplyToAll by remember { mutableStateOf(false) }
    var isTimelineCollapsed by remember { mutableStateOf(false) }
    var draggingSortClipId by remember { mutableStateOf<Long?>(null) }
    var draggingSortOffsetX by remember { mutableFloatStateOf(0f) }

    // Sheets & Dialogs
    var showQualitySheet by remember { mutableStateOf(false) }
    var showAddClipsSheet by remember { mutableStateOf(false) }
    var showMusicSheet by remember { mutableStateOf(false) }
    var showSortClipsDialog by remember { mutableStateOf(false) }
    var showTextPromptDialog by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }
    var exportProgress by remember { mutableFloatStateOf(0f) }

    val pickedDeviceTracks = remember { mutableStateListOf<VideoAudioTrackSpec>() }
    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { pickedUri: Uri? ->
        if (pickedUri != null) {
            val title = resolveAudioTitle(context, pickedUri) ?: "Device Track"
            val spec = VideoAudioTrackSpec(
                id = "dev_${pickedUri.hashCode()}",
                title = title,
                artist = "On device",
                mood = MusicMoodFilter.ALL,
                durationSec = 120,
                uriString = pickedUri.toString(),
                isOnDevice = true
            )
            pickedDeviceTracks.add(0, spec)
            pushTimelineState(studioState.copy(selectedMusicTrack = spec))
        }
    }

    val totalDurationMs = studioState.totalDurationMs.coerceAtLeast(250L)
    if (playheadMs > totalDurationMs) playheadMs = totalDurationMs
    val currentSlice = VideoMakerStudioEngine.clipAtTimelineMs(studioState.clips, playheadMs)
    val activeClip = currentSlice?.clip

    // Lightweight ExoPlayer for video clip preview playback
    val exoPlayer = remember(context) { ExoPlayer.Builder(context).build() }
    DisposableEffect(Unit) {
        onDispose { exoPlayer.release() }
    }

    LaunchedEffect(activeClip?.id, activeClip?.sourceItem?.uri, activeClip?.isPhoto) {
        val clip = activeClip ?: return@LaunchedEffect
        if (!clip.isPhoto) {
            exoPlayer.setMediaItem(MediaItem.fromUri(clip.sourceItem.uri))
            exoPlayer.prepare()
            val localSrc = clip.trimStartMs +
                ((currentSlice.localEffectiveOffsetMs * clip.speed).roundToLong())
            exoPlayer.seekTo(localSrc.coerceIn(clip.trimStartMs, clip.trimEndMs))
        } else {
            exoPlayer.pause()
        }
    }

    LaunchedEffect(isPlaying, activeClip?.id, activeClip?.speed, studioState.isOriginalAudioMuted, activeClip?.volume) {
        val clip = activeClip ?: return@LaunchedEffect
        if (!clip.isPhoto) {
            exoPlayer.playbackParameters = PlaybackParameters(clip.speed.coerceIn(0.1f, 4.0f))
            exoPlayer.volume = if (studioState.isOriginalAudioMuted) 0f else clip.volume
            exoPlayer.playWhenReady = isPlaying
        } else {
            exoPlayer.playWhenReady = false
        }
    }

    // Playhead ticker advancing timeline seamlessly across both video and photo clips
    LaunchedEffect(isPlaying, totalDurationMs, studioState.clips) {
        if (isPlaying && studioState.clips.isNotEmpty()) {
            var lastTick = System.currentTimeMillis()
            while (isPlaying) {
                delay(40L)
                val now = System.currentTimeMillis()
                val delta = (now - lastTick).coerceIn(0L, 120L)
                lastTick = now
                val nextPos = playheadMs + delta
                if (nextPos >= totalDurationMs) {
                    playheadMs = 0L
                    isPlaying = false
                } else {
                    playheadMs = nextPos
                }
            }
        }
    }

    BackHandler {
        when {
            showQualitySheet -> showQualitySheet = false
            showMusicSheet -> showMusicSheet = false
            showAddClipsSheet -> showAddClipsSheet = false
            showSortClipsDialog -> showSortClipsDialog = false
            trimSubTool != TimelineTrimSubTool.NONE || activePrimaryTool == TimelinePrimaryTool.TRIM -> {
                trimSnapshotBeforeEdit?.let { studioState = it }
                trimSnapshotBeforeEdit = null
                trimSubTool = TimelineTrimSubTool.NONE
                activePrimaryTool = null
                isTimelineCollapsed = false
            }
            isTimelineCollapsed -> isTimelineCollapsed = false
            activePrimaryTool != null -> activePrimaryTool = null
            undoStack.isNotEmpty() -> showDiscardDialog = true
            else -> if (!initialSelectedItems.isNullOrEmpty()) onBackClick() else chosenItems = null
        }
    }

    val accentBlue = Color(0xFF3B82F6)
    val filterPreset = if (studioState.selectedFilter != VideoFilterPreset.NONE) {
        studioState.selectedFilter
    } else {
        studioState.selectedTheme.filter
    }
    val previewColorFilter = remember(filterPreset) {
        if (filterPreset == VideoFilterPreset.NONE) null
        else {
            val mat = VideoEditorState.buildComposeColorMatrix(
                adjust = VideoAdjustParams(),
                filter = filterPreset,
                isEnhanced = false,
                effect = VideoEffectPreset.NONE
            )
            ColorFilter.colorMatrix(ColorMatrix(mat))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .navigationBarsPadding()
    ) {
        // 1. TOP EXPORT BAR (`✕` | `1080P ⌄` | `Export` — 100564.jpg & 100563.jpg)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    if (undoStack.isNotEmpty()) showDiscardDialog = true
                    else if (!initialSelectedItems.isNullOrEmpty()) onBackClick() else chosenItems = null
                },
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(colors.cardFill)
                    .border(1.dp, colors.border, CircleShape)
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Close Video Maker", tint = colors.textPrimary, modifier = Modifier.size(19.dp))
            }

            Spacer(modifier = Modifier.weight(1f))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                // Resolution Dropdown Pill (`1080P ⌄`)
                Surface(
                    shape = CircleShape,
                    color = colors.cardFill,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.clickable { showQualitySheet = true }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 7.dp, bottom = 7.dp)
                    ) {
                        Text(
                            text = if (studioState.exportConfig.exportOriginalQuality) "Orig" else studioState.exportConfig.resolution.label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Export quality", tint = colors.textPrimary, modifier = Modifier.size(16.dp))
                    }
                }

                // Primary Blue Export Button
                Button(
                    enabled = !isExporting && studioState.clips.isNotEmpty(),
                    onClick = {
                        isPlaying = false
                        isExporting = true
                        exportProgress = 0.02f
                        scope.launch {
                            val result = runCatching {
                                VideoMakerStudioEngine.compileAndExportTimeline(
                                    context = context,
                                    state = studioState,
                                    onProgress = { p -> exportProgress = p }
                                )
                            }.getOrNull()
                            isExporting = false
                            if (result != null) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                Toast.makeText(context, "Exported ${result.displayName}", Toast.LENGTH_SHORT).show()
                                onSavedVideo(result)
                            } else {
                                Toast.makeText(context, "Could not compile timeline video on this device", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = accentBlue, contentColor = Color.White),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    if (isExporting) {
                        CircularProgressIndicator(modifier = Modifier.size(15.dp), color = Color.White, strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("${(exportProgress * 100).roundToInt()}%", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    } else {
                        Text("Export", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // 2. VIDEO / PHOTO PREVIEW STAGE
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            val previewRatio = studioState.aspectPreset.ratio ?: (16f / 9f)
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .aspectRatio(previewRatio, matchHeightConstraintsFirst = true)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                if (activeClip != null) {
                    if (activeClip.isPhoto) {
                        val model = remember(activeClip.sourceItem.id, activeClip.sourceItem.vaultFilePath, activeClip.sourceItem.uri) {
                            activeClip.sourceItem.vaultFilePath?.let { File(it) } ?: activeClip.sourceItem.uri
                        }
                        AsyncImage(
                            model = ImageRequest.Builder(context).data(model).size(960).build(),
                            imageLoader = AppImageLoader.get(context),
                            contentDescription = activeClip.sourceItem.filename,
                            contentScale = ContentScale.Crop,
                            colorFilter = previewColorFilter,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        AndroidView(
                            factory = { ctx ->
                                com.example.photo.engine.player.UniversalPlayerFactory.inflateTexturePlayerView(
                                    context = ctx,
                                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                ).apply {
                                    player = exoPlayer
                                }
                            },
                            update = { view ->
                                if (view.player !== exoPlayer) view.player = exoPlayer
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                // Title / Theme Caption Banner Overlay
                val displayText = studioState.titleOverlayText.trim().ifBlank { studioState.selectedTheme.captionHint }
                if (displayText.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xAA0E1016),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 14.dp)
                    ) {
                        Text(
                            text = displayText,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }

                if (isExporting) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xAA000000))
                            .padding(24.dp)
                    ) {
                        Spacer(modifier = Modifier.weight(1f))
                        Text("Compiling Multi-Clip Movie...", color = Color.White, fontWeight = FontWeight.SemiBold)
                        LinearProgressIndicator(
                            progress = { exportProgress },
                            color = accentBlue,
                            trackColor = Color(0x33FFFFFF),
                            modifier = Modifier.fillMaxWidth(0.7f).height(6.dp).clip(CircleShape)
                        )
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        // 3. TRANSPORT & UNDO/REDO ROW (`↶` `↷` | `▶` | `00:16/00:21` — 100564.jpg)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    enabled = undoStack.isNotEmpty(),
                    onClick = ::performUndo,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = "Undo",
                        tint = if (undoStack.isNotEmpty()) colors.textPrimary else colors.textMuted,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(
                    enabled = redoStack.isNotEmpty(),
                    onClick = ::performRedo,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Redo,
                        contentDescription = "Redo",
                        tint = if (redoStack.isNotEmpty()) colors.textPrimary else colors.textMuted,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            IconButton(
                onClick = { isPlaying = !isPlaying },
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(colors.cardFill)
                    .border(1.dp, colors.border, CircleShape)
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            Text(
                text = "${formatClock(playheadMs)}/${formatClock(totalDurationMs)}",
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary
            )
        }

        // 4. QUICK-CLIP ACTION BAR (`Cut`, `Split`, `Delete`, `Speed` — 100564.jpg)
        if (trimSubTool == TimelineTrimSubTool.NONE && activePrimaryTool != TimelinePrimaryTool.TRIM) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                QuickClipMiniButton(
                    icon = Icons.Outlined.ContentCut,
                    label = "Cut",
                    onClick = {
                        trimSnapshotBeforeEdit = studioState
                        trimSubTool = TimelineTrimSubTool.CUT
                    }
                )
                QuickClipMiniButton(
                    icon = Icons.Outlined.SwapVert,
                    label = "Split",
                    onClick = {
                        val splitList = VideoMakerStudioEngine.splitClipAtTimelineMs(studioState.clips, playheadMs)
                        if (splitList.size > studioState.clips.size) {
                            pushTimelineState(studioState.copy(clips = splitList))
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        } else {
                            Toast.makeText(context, "Move playhead away from clip edges to split", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
                QuickClipMiniButton(
                    icon = Icons.Outlined.DeleteOutline,
                    label = "Delete",
                    enabled = studioState.clips.size > 1,
                    onClick = {
                        val target = activeClip ?: return@QuickClipMiniButton
                        val reduced = VideoMakerStudioEngine.deleteClip(studioState.clips, target.id)
                        pushTimelineState(studioState.copy(clips = reduced))
                    }
                )
                QuickClipMiniButton(
                    icon = Icons.Outlined.Speed,
                    label = "Speed",
                    onClick = {
                        trimSnapshotBeforeEdit = studioState
                        trimSubTool = TimelineTrimSubTool.SPEED
                    }
                )
            }
        }

        // 5. DUAL-TRACK FILMSTRIP (`🔇`, Clip Thumbnails + Trim Handles, `+`, `+ Add music` — 100565–100570.jpg)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Mute Original Audio Button (`🔇`)
                    IconButton(
                        onClick = {
                            pushTimelineState(studioState.copy(isOriginalAudioMuted = !studioState.isOriginalAudioMuted))
                        },
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (studioState.isOriginalAudioMuted) Color(0x28EF4444) else colors.cardFill)
                            .border(
                                1.dp,
                                if (studioState.isOriginalAudioMuted) Color(0x88EF4444) else colors.border,
                                RoundedCornerShape(10.dp)
                            )
                    ) {
                        Icon(
                            imageVector = if (studioState.isOriginalAudioMuted) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp,
                            contentDescription = "Mute audio",
                            tint = if (studioState.isOriginalAudioMuted) Color(0xFFEF4444) else colors.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    // Multi-Clip Scrollable Filmstrip (Pinch-in -> 48.dp square compact reorder tiles; Pinch-out -> full filmstrip)
                    val density = LocalDensity.current
                    val compactTileStepPx = with(density) { 54.dp.toPx() }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(58.dp)
                            .pointerInput(isTimelineCollapsed) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    var pinchAccum = 1f
                                    do {
                                        val event = awaitPointerEvent()
                                        val downCount = event.changes.count { it.pressed }
                                        if (downCount >= 2) {
                                            val zoom = event.calculateZoom()
                                            pinchAccum *= zoom
                                            if (pinchAccum < 0.86f && !isTimelineCollapsed) {
                                                isTimelineCollapsed = true
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                pinchAccum = 1f
                                            } else if (pinchAccum > 1.16f && isTimelineCollapsed) {
                                                isTimelineCollapsed = false
                                                if (trimSubTool == TimelineTrimSubTool.SORT) trimSubTool = TimelineTrimSubTool.NONE
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                pinchAccum = 1f
                                            }
                                            event.changes.forEach { it.consume() }
                                        }
                                    } while (event.changes.any { it.pressed })
                                }
                            }
                    ) {
                        if (isTimelineCollapsed) {
                            // Collapsed 48.dp × 48.dp Square Reorder Strip (`100571.jpg`, `100572.jpg`)
                            LazyRow(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                var accumCollapsedMs = 0L
                                itemsIndexed(studioState.clips, key = { _, c -> c.id }) { idx, clip ->
                                    val clipStartMs = accumCollapsedMs
                                    val clipDurMs = clip.effectiveDurationMs
                                    accumCollapsedMs += clipDurMs
                                    val isActive = currentSlice?.clipIndex == idx
                                    val isDragging = draggingSortClipId == clip.id

                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .zIndex(if (isDragging) 10f else 0f)
                                            .offset { IntOffset(if (isDragging) draggingSortOffsetX.roundToInt() else 0, 0) }
                                            .graphicsLayer {
                                                scaleX = if (isDragging) 1.08f else 1f
                                                scaleY = if (isDragging) 1.08f else 1f
                                            }
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(colors.cardFill)
                                            .border(
                                                width = if (isActive || isDragging) 2.dp else 1.dp,
                                                color = if (isActive || isDragging) accentBlue else colors.border,
                                                shape = RoundedCornerShape(10.dp)
                                            )
                                            .clickable {
                                                isPlaying = false
                                                playheadMs = clipStartMs + clipDurMs / 2L
                                            }
                                            .pointerInput(clip.id, studioState.clips.size, compactTileStepPx) {
                                                detectDragGesturesAfterLongPress(
                                                    onDragStart = {
                                                        draggingSortClipId = clip.id
                                                        draggingSortOffsetX = 0f
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    },
                                                    onDrag = { change, dragAmount ->
                                                        change.consume()
                                                        draggingSortOffsetX += dragAmount.x
                                                        val curIdx = studioState.clips.indexOfFirst { it.id == clip.id }
                                                        if (curIdx >= 0) {
                                                            if (draggingSortOffsetX > compactTileStepPx * 0.65f && curIdx < studioState.clips.lastIndex) {
                                                                val moved = VideoMakerStudioEngine.moveClipOrder(studioState.clips, curIdx, curIdx + 1)
                                                                studioState = studioState.copy(clips = moved)
                                                                draggingSortOffsetX -= compactTileStepPx
                                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            } else if (draggingSortOffsetX < -compactTileStepPx * 0.65f && curIdx > 0) {
                                                                val moved = VideoMakerStudioEngine.moveClipOrder(studioState.clips, curIdx, curIdx - 1)
                                                                studioState = studioState.copy(clips = moved)
                                                                draggingSortOffsetX += compactTileStepPx
                                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                            }
                                                        }
                                                    },
                                                    onDragEnd = {
                                                        draggingSortClipId = null
                                                        draggingSortOffsetX = 0f
                                                    },
                                                    onDragCancel = {
                                                        draggingSortClipId = null
                                                        draggingSortOffsetX = 0f
                                                    }
                                                )
                                            }
                                    ) {
                                        val model = remember(clip.sourceItem.id, clip.sourceItem.uri, clip.sourceItem.vaultFilePath) {
                                            clip.sourceItem.vaultFilePath?.let { File(it) } ?: clip.sourceItem.uri
                                        }
                                        AsyncImage(
                                            model = ImageRequest.Builder(context).data(model).size(180).build(),
                                            imageLoader = AppImageLoader.get(context),
                                            contentDescription = clip.sourceItem.filename,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }
                            }
                        } else {
                            // Expanded Frame-by-Frame Filmstrip (`100564.jpg`–`100570.jpg`)
                            LazyRow(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                var accumMs = 0L
                                itemsIndexed(studioState.clips, key = { _, c -> c.id }) { idx, clip ->
                                    val clipStartMs = accumMs
                                    val clipDurMs = clip.effectiveDurationMs
                                    accumMs += clipDurMs
                                    val isActive = currentSlice?.clipIndex == idx
                                    val widthDp = ((clipDurMs / 1000f) * 20f).coerceIn(72f, 220f).dp
                                    val videoFrames = clipThumbsMap[clip.sourceItem.id]

                                    Box(
                                        modifier = Modifier
                                            .width(widthDp)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(colors.cardFill)
                                            .border(
                                                width = if (isActive) 2.dp else 1.dp,
                                                color = if (isActive) accentBlue else colors.border,
                                                shape = RoundedCornerShape(8.dp)
                                            )
                                            .clickable {
                                                isPlaying = false
                                                playheadMs = clipStartMs + clipDurMs / 2L
                                            }
                                    ) {
                                        if (!clip.isPhoto && !videoFrames.isNullOrEmpty()) {
                                            Row(modifier = Modifier.fillMaxSize()) {
                                                videoFrames.forEach { bmp ->
                                                    Image(
                                                        bitmap = bmp.asImageBitmap(),
                                                        contentDescription = null,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.weight(1f).fillMaxHeight()
                                                    )
                                                }
                                            }
                                        } else {
                                            val model = remember(clip.sourceItem.id, clip.sourceItem.uri, clip.sourceItem.vaultFilePath) {
                                                clip.sourceItem.vaultFilePath?.let { File(it) } ?: clip.sourceItem.uri
                                            }
                                            AsyncImage(
                                                model = ImageRequest.Builder(context).data(model).size(240).build(),
                                                imageLoader = AppImageLoader.get(context),
                                                contentDescription = clip.sourceItem.filename,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }

                                        if (isActive && trimSubTool == TimelineTrimSubTool.CUT) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.CenterStart)
                                                    .width(18.dp)
                                                    .fillMaxHeight()
                                                    .background(accentBlue)
                                                    .pointerInput(clip.id, clip.sourceDurationMs) {
                                                        detectDragGestures { change, drag ->
                                                            change.consume()
                                                            val deltaMs = (drag.x * 16f).roundToLong()
                                                            val nextStart = (clip.trimStartMs + deltaMs)
                                                                .coerceIn(0L, clip.trimEndMs - TimelineClip.MIN_CLIP_MS)
                                                            studioState = studioState.copy(
                                                                clips = studioState.clips.map {
                                                                    if (it.id == clip.id) it.copy(trimStartMs = nextStart) else it
                                                                }
                                                            )
                                                        }
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(Icons.Rounded.ChevronLeft, contentDescription = "Trim start", tint = Color.White, modifier = Modifier.size(16.dp))
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.CenterEnd)
                                                    .width(18.dp)
                                                    .fillMaxHeight()
                                                    .background(accentBlue)
                                                    .pointerInput(clip.id, clip.sourceDurationMs) {
                                                        detectDragGestures { change, drag ->
                                                            change.consume()
                                                            val deltaMs = (drag.x * 16f).roundToLong()
                                                            val nextEnd = (clip.trimEndMs + deltaMs)
                                                                .coerceIn(clip.trimStartMs + TimelineClip.MIN_CLIP_MS, clip.sourceDurationMs)
                                                            studioState = studioState.copy(
                                                                clips = studioState.clips.map {
                                                                    if (it.id == clip.id) it.copy(trimEndMs = nextEnd) else it
                                                                }
                                                            )
                                                        }
                                                    },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(Icons.Rounded.ChevronRight, contentDescription = "Trim end", tint = Color.White, modifier = Modifier.size(16.dp))
                                            }
                                        }

                                        val durLabel = if (clipDurMs < 10_000L && clipDurMs % 1000L >= 100L) {
                                            String.format(Locale.US, "%.1fs", clipDurMs / 1000f)
                                        } else {
                                            "${(clipDurMs / 1000f).roundToInt()}s"
                                        }
                                        Surface(
                                            shape = CircleShape,
                                            color = Color(0xB8090B10),
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .padding(start = if (isActive && trimSubTool == TimelineTrimSubTool.CUT) 22.dp else 4.dp, bottom = 3.dp)
                                        ) {
                                            Text(
                                                text = durLabel + if (abs(clip.speed - 1f) > 0.05f) " · ${String.format(Locale.US, "%.1fx", clip.speed)}" else "",
                                                color = Color.White,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Vertical Blue Center Playhead Needle (`100564.jpg`, `100572.jpg`)
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .width(2.5.dp)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .background(accentBlue)
                        )
                    }

                    // Trailing `+` Add More Clips Button (`100569.jpg`, `100570.jpg`)
                    IconButton(
                        onClick = { showAddClipsSheet = true },
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(colors.cardFill)
                            .border(1.dp, colors.border, CircleShape)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add more clips", tint = colors.textPrimary, modifier = Modifier.size(20.dp))
                    }
                }
            }

            // Track 2: Full-width rounded Blue `+ Add music` Bar (`100564.jpg`, `100569.jpg`, `100570.jpg`)
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = accentBlue.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, accentBlue.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showMusicSheet = true }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 12.dp)
                ) {
                    Icon(Icons.Outlined.MusicNote, contentDescription = null, tint = accentBlue, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = studioState.selectedMusicTrack?.let { "${it.title} • Change music" } ?: "+ Add music",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accentBlue,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // 6. CONTEXTUAL SUB-PANEL OR BOTTOM PRIMARY TOOL DOCK (`100562.jpg` – `100570.jpg`)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when {
                // `Cut` Trim Helper Sub-Panel (100565.jpg – 100567.jpg)
                trimSubTool == TimelineTrimSubTool.CUT -> {
                    Text(
                        text = "Drag the handle to set the start and end time of the clip",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    SubPanelHeaderBar(
                        title = "Cut",
                        onCancel = {
                            trimSnapshotBeforeEdit?.let { studioState = it }
                            trimSnapshotBeforeEdit = null
                            trimSubTool = TimelineTrimSubTool.NONE
                        },
                        onConfirm = {
                            trimSnapshotBeforeEdit?.let { snap ->
                                if (snap != studioState) {
                                    undoStack.add(snap)
                                    redoStack.clear()
                                }
                            }
                            trimSnapshotBeforeEdit = null
                            trimSubTool = TimelineTrimSubTool.NONE
                        }
                    )
                }

                // `Change speed` Precision Ruler Slider (`0.1x .. 4.0x` + `Apply to all clips` — 100568.jpg)
                trimSubTool == TimelineTrimSubTool.SPEED && activeClip != null -> {
                    SpeedRulerPanel(
                        currentSpeed = activeClip.speed,
                        applyToAll = speedApplyToAll,
                        accentBlue = accentBlue,
                        onSpeedChange = { nextSpeed ->
                            val updated = VideoMakerStudioEngine.applySpeedToClips(
                                clips = studioState.clips,
                                targetClipId = activeClip.id,
                                speed = nextSpeed,
                                applyToAll = speedApplyToAll
                            )
                            studioState = studioState.copy(clips = updated)
                        },
                        onToggleApplyToAll = { checked ->
                            speedApplyToAll = checked
                            if (checked) {
                                val updated = VideoMakerStudioEngine.applySpeedToClips(
                                    clips = studioState.clips,
                                    targetClipId = activeClip.id,
                                    speed = activeClip.speed,
                                    applyToAll = true
                                )
                                studioState = studioState.copy(clips = updated)
                            }
                        },
                        onCancel = {
                            trimSnapshotBeforeEdit?.let { studioState = it }
                            trimSnapshotBeforeEdit = null
                            trimSubTool = TimelineTrimSubTool.NONE
                        },
                        onConfirm = {
                            trimSnapshotBeforeEdit?.let { snap ->
                                if (snap != studioState) {
                                    undoStack.add(snap)
                                    redoStack.clear()
                                }
                            }
                            trimSnapshotBeforeEdit = null
                            trimSubTool = TimelineTrimSubTool.NONE
                        }
                    )
                }

                // `Sort` Compact Drag-to-Reorder Helper Sub-Panel (100571.jpg, 100572.jpg)
                trimSubTool == TimelineTrimSubTool.SORT -> {
                    Text(
                        text = "Long-press and drag square clips above to reorder • Pinch out to expand",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                    )
                    SubPanelHeaderBar(
                        title = "Sort Clips",
                        onCancel = {
                            trimSnapshotBeforeEdit?.let { studioState = it }
                            trimSnapshotBeforeEdit = null
                            trimSubTool = TimelineTrimSubTool.NONE
                            isTimelineCollapsed = false
                        },
                        onConfirm = {
                            trimSnapshotBeforeEdit?.let { snap ->
                                if (snap != studioState) {
                                    undoStack.add(snap)
                                    redoStack.clear()
                                }
                            }
                            trimSnapshotBeforeEdit = null
                            trimSubTool = TimelineTrimSubTool.NONE
                            isTimelineCollapsed = false
                        }
                    )
                }

                // `Volume` Per-Clip Slider
                trimSubTool == TimelineTrimSubTool.VOLUME && activeClip != null -> {
                    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Clip Volume", fontSize = 12.sp, color = colors.textSecondary)
                            Slider(
                                value = activeClip.volume,
                                onValueChange = { vol ->
                                    studioState = studioState.copy(
                                        clips = studioState.clips.map {
                                            if (it.id == activeClip.id) it.copy(volume = vol) else it
                                        }
                                    )
                                },
                                valueRange = 0f..1.5f,
                                modifier = Modifier.weight(1f),
                                colors = SliderDefaults.colors(thumbColor = accentBlue, activeTrackColor = accentBlue)
                            )
                            Text("${(activeClip.volume * 100).roundToInt()}%", fontSize = 12.sp, color = colors.textPrimary)
                        }
                        SubPanelHeaderBar(
                            title = "Volume",
                            onCancel = {
                                trimSnapshotBeforeEdit?.let { studioState = it }
                                trimSnapshotBeforeEdit = null
                                trimSubTool = TimelineTrimSubTool.NONE
                            },
                            onConfirm = {
                                trimSnapshotBeforeEdit?.let { snap ->
                                    if (snap != studioState) {
                                        undoStack.add(snap)
                                        redoStack.clear()
                                    }
                                }
                                trimSnapshotBeforeEdit = null
                                trimSubTool = TimelineTrimSubTool.NONE
                            }
                        )
                    }
                }

                // `Trim` Sub-Panel (`Cut`, `Split`, `Delete`, `Volume`, `Copy`, `Sort` — 100562.jpg)
                activePrimaryTool == TimelinePrimaryTool.TRIM -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            item {
                                DockToolButton(Icons.Outlined.ContentCut, "Cut", false) {
                                    trimSnapshotBeforeEdit = studioState
                                    trimSubTool = TimelineTrimSubTool.CUT
                                }
                            }
                            item {
                                DockToolButton(Icons.Outlined.SwapVert, "Split", false) {
                                    val splitList = VideoMakerStudioEngine.splitClipAtTimelineMs(studioState.clips, playheadMs)
                                    if (splitList.size > studioState.clips.size) {
                                        pushTimelineState(studioState.copy(clips = splitList))
                                    } else {
                                        Toast.makeText(context, "Move playhead inside clip to split", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                            item {
                                DockToolButton(Icons.Outlined.DeleteOutline, "Delete", false) {
                                    activeClip?.let { target ->
                                        if (studioState.clips.size > 1) {
                                            pushTimelineState(
                                                studioState.copy(clips = VideoMakerStudioEngine.deleteClip(studioState.clips, target.id))
                                            )
                                        }
                                    }
                                }
                            }
                            item {
                                DockToolButton(Icons.AutoMirrored.Outlined.VolumeUp, "Volume", false) {
                                    trimSnapshotBeforeEdit = studioState
                                    trimSubTool = TimelineTrimSubTool.VOLUME
                                }
                            }
                            item {
                                DockToolButton(Icons.Outlined.ContentCopy, "Copy", false) {
                                    activeClip?.let { target ->
                                        val copied = VideoMakerStudioEngine.duplicateClip(studioState.clips, target.id)
                                        pushTimelineState(studioState.copy(clips = copied))
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                            }
                            item {
                                DockToolButton(Icons.Outlined.SwapVert, "Sort", false) {
                                    trimSnapshotBeforeEdit = studioState
                                    isTimelineCollapsed = true
                                    trimSubTool = TimelineTrimSubTool.SORT
                                }
                            }
                        }

                        SubPanelHeaderBar(
                            title = "Trim",
                            onCancel = {
                                trimSnapshotBeforeEdit?.let { studioState = it }
                                trimSnapshotBeforeEdit = null
                                activePrimaryTool = null
                            },
                            onConfirm = {
                                trimSnapshotBeforeEdit = null
                                activePrimaryTool = null
                            }
                        )
                    }
                }

                // Frame / Aspect Ratio Tool
                activePrimaryTool == TimelinePrimaryTool.FRAME -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(TimelineAspectPreset.entries) { preset ->
                                val sel = studioState.aspectPreset == preset
                                Surface(
                                    shape = CircleShape,
                                    color = if (sel) accentBlue else colors.cardFill,
                                    border = BorderStroke(1.dp, if (sel) accentBlue else colors.border),
                                    modifier = Modifier.clickable {
                                        pushTimelineState(studioState.copy(aspectPreset = preset))
                                    }
                                ) {
                                    Text(
                                        text = preset.label,
                                        color = if (sel) Color.White else colors.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                        SubPanelHeaderBar(
                            title = "Frame",
                            onCancel = { activePrimaryTool = null },
                            onConfirm = { activePrimaryTool = null }
                        )
                    }
                }

                // Filters Tool
                activePrimaryTool == TimelinePrimaryTool.FILTERS -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(VideoFilterPreset.entries.take(14)) { preset ->
                                val sel = studioState.selectedFilter == preset
                                Surface(
                                    shape = CircleShape,
                                    color = if (sel) accentBlue else colors.cardFill,
                                    border = BorderStroke(1.dp, if (sel) accentBlue else colors.border),
                                    modifier = Modifier.clickable {
                                        pushTimelineState(studioState.copy(selectedFilter = preset))
                                    }
                                ) {
                                    Text(
                                        text = preset.label,
                                        color = if (sel) Color.White else colors.textPrimary,
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                        SubPanelHeaderBar(
                            title = "Filters",
                            onCancel = { activePrimaryTool = null },
                            onConfirm = { activePrimaryTool = null }
                        )
                    }
                }

                // Theme Tool
                activePrimaryTool == TimelinePrimaryTool.THEME -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(VideoThemePreset.entries) { theme ->
                                val sel = studioState.selectedTheme == theme
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (sel) accentBlue.copy(alpha = 0.16f) else colors.cardFill,
                                    border = BorderStroke(1.dp, if (sel) accentBlue else colors.border),
                                    modifier = Modifier.clickable {
                                        pushTimelineState(
                                            studioState.copy(
                                                selectedTheme = theme,
                                                selectedFilter = theme.filter
                                            )
                                        )
                                    }
                                ) {
                                    Text(
                                        text = theme.label,
                                        color = if (sel) accentBlue else colors.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }
                        SubPanelHeaderBar(
                            title = "Theme",
                            onCancel = { activePrimaryTool = null },
                            onConfirm = { activePrimaryTool = null }
                        )
                    }
                }

                // Default Bottom Primary Tool Dock (`Magic Auto-Edit` + `Trim`, `Frame`, `Music`, `Filters`, `Text`, `Theme` — 100564.jpg)
                else -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = {
                                pushTimelineState(VideoMakerStudioEngine.magicAutoEdit(studioState))
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                Toast.makeText(context, "Magic Auto-Edit applied", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(accentBlue.copy(alpha = 0.16f))
                                .border(1.dp, accentBlue, CircleShape)
                        ) {
                            Icon(Icons.Outlined.AutoFixHigh, contentDescription = "Magic Auto-Edit", tint = accentBlue, modifier = Modifier.size(20.dp))
                        }

                        LazyRow(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(TimelinePrimaryTool.entries) { tool ->
                                val icon = when (tool) {
                                    TimelinePrimaryTool.TRIM -> Icons.Outlined.ContentCut
                                    TimelinePrimaryTool.FRAME -> Icons.Outlined.AspectRatio
                                    TimelinePrimaryTool.MUSIC -> Icons.Outlined.MusicNote
                                    TimelinePrimaryTool.FILTERS -> Icons.Outlined.Palette
                                    TimelinePrimaryTool.TEXT -> Icons.Outlined.TextFields
                                    TimelinePrimaryTool.THEME -> Icons.Outlined.MovieFilter
                                }
                                DockToolButton(
                                    icon = icon,
                                    label = tool.label,
                                    selected = activePrimaryTool == tool
                                ) {
                                    when (tool) {
                                        TimelinePrimaryTool.MUSIC -> showMusicSheet = true
                                        TimelinePrimaryTool.TEXT -> showTextPromptDialog = true
                                        TimelinePrimaryTool.TRIM -> {
                                            trimSnapshotBeforeEdit = studioState
                                            activePrimaryTool = TimelinePrimaryTool.TRIM
                                        }
                                        else -> activePrimaryTool = tool
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // MODALS & SHEETS
    if (showQualitySheet) {
        ModalBottomSheet(
            onDismissRequest = { showQualitySheet = false },
            dragHandle = { BottomSheetDefaults.DragHandle() },
            containerColor = colors.surfaceElevated
        ) {
            val cfg = studioState.exportConfig
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Video export quality",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = cfg.formattedEstimateSummary(totalDurationMs),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = accentBlue
                    )
                }

                // Resolution chips (`4K`, `1080P`, `720P`, `480P`)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExportResolutionPreset.entries.forEach { preset ->
                        val sel = !cfg.exportOriginalQuality && cfg.resolution == preset
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (sel) accentBlue.copy(alpha = 0.16f) else colors.cardFill,
                            border = BorderStroke(1.dp, if (sel) accentBlue else colors.border),
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    studioState = studioState.copy(
                                        exportConfig = cfg.copy(resolution = preset, exportOriginalQuality = false)
                                    )
                                }
                        ) {
                            Text(
                                text = preset.label,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (sel) accentBlue else colors.textPrimary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 10.dp)
                            )
                        }
                    }
                }

                // H.265 Toggle (100563.jpg)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("H.265 (high efficiency)", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                        Text(
                            "Uses H.265/HEVC coding. Video files are smaller, but may not be supported for playback or sharing on other devices.",
                            fontSize = 11.sp,
                            color = colors.textSecondary
                        )
                    }
                    Switch(
                        checked = cfg.useH265,
                        onCheckedChange = { checked ->
                            studioState = studioState.copy(exportConfig = cfg.copy(useH265 = checked))
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = accentBlue)
                    )
                }

                // Export Original-Quality Video Toggle (100563.jpg)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Export original-quality video", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = colors.textPrimary)
                            Icon(Icons.Outlined.Info, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(14.dp))
                        }
                        Text(
                            "Preserves source resolution & high bitrate without downscaling.",
                            fontSize = 11.sp,
                            color = colors.textSecondary
                        )
                    }
                    Switch(
                        checked = cfg.exportOriginalQuality,
                        onCheckedChange = { checked ->
                            studioState = studioState.copy(exportConfig = cfg.copy(exportOriginalQuality = checked))
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = accentBlue)
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }

    if (showMusicSheet) {
        VideoMusicSheet(
            selectedTrack = studioState.selectedMusicTrack,
            originalVolume = if (studioState.isOriginalAudioMuted) 0f else 1f,
            musicVolume = studioState.musicVolume,
            pickedDeviceTracks = pickedDeviceTracks,
            accentColor = accentBlue,
            onLaunchDeviceAudioPicker = { audioPickerLauncher.launch("audio/*") },
            onSelectTrack = { track ->
                pushTimelineState(studioState.copy(selectedMusicTrack = track))
                showMusicSheet = false
            },
            onRemoveTrack = {
                pushTimelineState(studioState.copy(selectedMusicTrack = null))
                showMusicSheet = false
            },
            onOriginalVolumeChange = { vol ->
                pushTimelineState(studioState.copy(isOriginalAudioMuted = vol <= 0.02f), recordUndo = false)
            },
            onMusicVolumeChange = { vol ->
                studioState = studioState.copy(musicVolume = vol)
            },
            onDismiss = { showMusicSheet = false }
        )
    }

    if (showAddClipsSheet) {
        Dialog(
            onDismissRequest = { showAddClipsSheet = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            AddClipsPickerScreen(
                availableItems = availableItems,
                maxSelection = (MAX_TIMELINE_CLIPS - studioState.clips.size).coerceAtLeast(1),
                onClose = { showAddClipsSheet = false },
                onConfirmSelection = { appended ->
                    showAddClipsSheet = false
                    scope.launch {
                        val newClips = VideoMakerStudioEngine.buildInitialTimelineClips(context, appended)
                        pushTimelineState(studioState.copy(clips = studioState.clips + newClips))
                    }
                }
            )
        }
    }

    if (showSortClipsDialog) {
        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = { showSortClipsDialog = false },
            containerColor = colors.surfaceElevated,
            title = { Text("Sort Clips", color = colors.textPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    itemsIndexed(studioState.clips, key = { _, c -> c.id }) { idx, clip ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.width(86.dp)
                        ) {
                            val model = clip.sourceItem.vaultFilePath?.let { File(it) } ?: clip.sourceItem.uri
                            AsyncImage(
                                model = ImageRequest.Builder(context).data(model).size(220).build(),
                                imageLoader = AppImageLoader.get(context),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(72.dp).clip(RoundedCornerShape(10.dp))
                            )
                            Text("Clip ${idx + 1}", fontSize = 11.sp, color = colors.textSecondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                IconButton(
                                    enabled = idx > 0,
                                    onClick = {
                                        val moved = VideoMakerStudioEngine.moveClipOrder(studioState.clips, idx, idx - 1)
                                        pushTimelineState(studioState.copy(clips = moved))
                                    },
                                    modifier = Modifier.size(28.dp).clip(CircleShape).background(colors.cardFill)
                                ) {
                                    Icon(Icons.Rounded.ArrowBack, null, tint = if (idx > 0) colors.textPrimary else colors.textMuted, modifier = Modifier.size(15.dp))
                                }
                                IconButton(
                                    enabled = idx < studioState.clips.lastIndex,
                                    onClick = {
                                        val moved = VideoMakerStudioEngine.moveClipOrder(studioState.clips, idx, idx + 1)
                                        pushTimelineState(studioState.copy(clips = moved))
                                    },
                                    modifier = Modifier.size(28.dp).clip(CircleShape).background(colors.cardFill)
                                ) {
                                    Icon(Icons.Rounded.ArrowForward, null, tint = if (idx < studioState.clips.lastIndex) colors.textPrimary else colors.textMuted, modifier = Modifier.size(15.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showSortClipsDialog = false }) { Text("Done") }
            }
        )
    }

    if (showTextPromptDialog) {
        var draft by remember(studioState.titleOverlayText) { mutableStateOf(studioState.titleOverlayText) }
        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = { showTextPromptDialog = false },
            containerColor = colors.surfaceElevated,
            title = { Text("Timeline Text Overlay", color = colors.textPrimary, fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it.take(48) },
                    singleLine = true,
                    placeholder = { Text("Enter title or caption...") }
                )
            },
            confirmButton = {
                Button(onClick = {
                    pushTimelineState(studioState.copy(titleOverlayText = draft.trim()))
                    showTextPromptDialog = false
                }) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = { showTextPromptDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showDiscardDialog) {
        ConfirmationDialog(
            title = "Discard movie edits?",
            message = "Your timeline cuts and speed changes haven't been exported yet.",
            confirmLabel = "Discard",
            isDestructive = true,
            onConfirm = {
                showDiscardDialog = false
                if (!initialSelectedItems.isNullOrEmpty()) onBackClick() else chosenItems = null
            },
            onDismiss = { showDiscardDialog = false }
        )
    }
}

@Composable
private fun QuickClipMiniButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    val tint = if (enabled) colors.textPrimary else colors.textMuted
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
        Text(text = label, fontSize = 10.sp, color = tint, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun DockToolButton(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    val accentBlue = Color(0xFF3B82F6)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) accentBlue.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = if (selected) accentBlue else colors.textPrimary, modifier = Modifier.size(20.dp))
        Text(text = label, fontSize = 11.sp, color = if (selected) accentBlue else colors.textSecondary, maxLines = 1)
    }
}

@Composable
private fun SubPanelHeaderBar(
    title: String,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        IconButton(
            onClick = onCancel,
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(colors.cardFill)
                .border(1.dp, colors.border, CircleShape)
        ) {
            Icon(Icons.Rounded.Close, contentDescription = "Cancel", tint = colors.textPrimary, modifier = Modifier.size(17.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        )
        IconButton(
            onClick = onConfirm,
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(colors.primaryButtonFill)
        ) {
            Icon(Icons.Rounded.Check, contentDescription = "Apply", tint = colors.primaryButtonContent, modifier = Modifier.size(17.dp))
        }
    }
}

/**
 * `Change speed` Ruler Sub-Panel (`0.1x .. 4.0x` labeled notches + `Apply to all clips` checkbox — 100568.jpg).
 */
@Composable
private fun SpeedRulerPanel(
    currentSpeed: Float,
    applyToAll: Boolean,
    accentBlue: Color,
    onSpeedChange: (Float) -> Unit,
    onToggleApplyToAll: (Boolean) -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    val colors = LocalAppColors.current
    val haptic = LocalHapticFeedback.current
    var lastHapticNotch by remember { mutableIntStateOf((currentSpeed * 10f).roundToInt()) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = String.format(Locale.US, "%.1fx", currentSpeed),
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = accentBlue,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )

        // Precision Ruler Slider (0.1x .. 4.0x)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .pointerInput(Unit) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        val norm = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        val rawSpeed = 0.1f + norm * 3.9f
                        val snapped = (rawSpeed * 10f).roundToInt() / 10f
                        val notch = (snapped * 10f).roundToInt()
                        if (notch != lastHapticNotch) {
                            lastHapticNotch = notch
                            if (notch in setOf(10, 20, 30, 40)) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                        onSpeedChange(snapped.coerceIn(0.1f, 4.0f))
                    }
                }
        ) {
            val notches = 39 // 0.1 .. 4.0 in 0.1 increments
            val centerY = size.height * 0.55f
            for (i in 0..notches) {
                val x = (i.toFloat() / notches) * size.width
                val speedVal = (1 + i)
                val isLabeled = speedVal in setOf(1, 10, 20, 30, 40)
                val tickH = if (isLabeled) 12.dp.toPx() else 6.dp.toPx()
                drawLine(
                    color = if (isLabeled) colors.textPrimary else colors.textMuted.copy(alpha = 0.45f),
                    start = Offset(x, centerY - tickH),
                    end = Offset(x, centerY + tickH),
                    strokeWidth = if (isLabeled) 2.dp.toPx() else 1.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
            val thumbNorm = ((currentSpeed - 0.1f) / 3.9f).coerceIn(0f, 1f)
            val thumbX = thumbNorm * size.width
            drawLine(
                color = accentBlue,
                start = Offset(thumbX, 2.dp.toPx()),
                end = Offset(thumbX, size.height - 2.dp.toPx()),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // Labels (`0.1x`, `1.0x`, `2.0x`, `3.0x`, `4.0x`) + Bottom-Right `Apply to all clips` checkbox
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf(0.1f, 1.0f, 2.0f, 3.0f, 4.0f).forEach { mark ->
                    Text(
                        text = "${mark}x",
                        fontSize = 10.sp,
                        fontWeight = if (abs(currentSpeed - mark) < 0.08f) FontWeight.Bold else FontWeight.Normal,
                        color = if (abs(currentSpeed - mark) < 0.08f) accentBlue else colors.textSecondary,
                        modifier = Modifier.clickable { onSpeedChange(mark) }
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onToggleApplyToAll(!applyToAll) }
            ) {
                Checkbox(
                    checked = applyToAll,
                    onCheckedChange = onToggleApplyToAll,
                    colors = CheckboxDefaults.colors(checkedColor = accentBlue),
                    modifier = Modifier.size(28.dp)
                )
                Text(
                    text = "Apply to all clips",
                    fontSize = 11.sp,
                    color = colors.textPrimary
                )
            }
        }

        SubPanelHeaderBar(title = "Change speed", onCancel = onCancel, onConfirm = onConfirm)
    }
}

private fun formatClock(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d", min, sec)
}

private fun resolveAudioTitle(context: android.content.Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    }
}.getOrNull()
