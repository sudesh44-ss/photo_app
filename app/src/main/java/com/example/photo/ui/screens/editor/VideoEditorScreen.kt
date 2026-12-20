package com.example.photo.ui.screens.editor

import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect as AndroidRenderEffect
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.view.TextureView
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn as AndroidxOptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBackIosNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Exposure
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Flare
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Grain
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoFilter
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.Tonality
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Vignette
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix as ComposeColorMatrix
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.example.photo.engine.editor.MusicMoodFilter
import com.example.photo.engine.editor.NormalizedCropRect
import com.example.photo.engine.editor.VideoAdjustParams
import com.example.photo.engine.editor.VideoAudioTrackSpec
import com.example.photo.engine.editor.VideoCropAspectRatio
import com.example.photo.engine.editor.VideoEditorState
import com.example.photo.engine.editor.VideoEditorTool
import com.example.photo.engine.editor.VideoEffectPreset
import com.example.photo.engine.editor.VideoExportEngine
import com.example.photo.engine.editor.VideoExportResult
import com.example.photo.engine.editor.VideoFilterPreset
import com.example.photo.engine.editor.VideoMotionPreset
import com.example.photo.engine.editor.VideoTextOverlaySpec
import com.example.photo.engine.player.UniversalPlayerFactory
import com.example.photo.ui.theme.AppSpacing
import com.example.photo.ui.theme.LocalAppColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class VideoAdjustChannel(val label: String, val groupIndex: Int) {
    BRIGHTNESS("Brightness", 0),
    CONTRAST("Contrast", 0),
    BRILLIANCE("Brilliance", 0),
    WHITE_POINT("White point", 0),
    BLACK_POINT("Black point", 0),
    HIGHLIGHTS("Highlights", 0),
    SHADOWS("Shadows", 0),
    SATURATION("Saturation", 1),
    WARMTH("Warmth", 1),
    TINT("Tint", 1),
    SKIN_TONE("Skin tone", 1),
    BLUE_TONE("Blue tone", 1),
    VIGNETTE("Vignette", 2)
}

private enum class CropSubTab(val label: String) {
    ROTATE("Rotate"),
    ASPECT("Aspect Ratio")
}

private enum class FiltersEffectsSubTab {
    FILTERS,
    EFFECTS
}

@AndroidxOptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoEditorScreen(
    videoUriString: String,
    title: String,
    initialPositionMs: Long = 0L,
    initialDurationMs: Long = 0L,
    onSavedVideo: (VideoExportResult) -> Unit,
    onCloseClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalAppColors.current
    val isDarkSurface = colors.textPrimary.luminance() > 0.5f
    val accentBlue = if (isDarkSurface) Color(0xFF60A5FA) else Color(0xFF2563EB)
    val surfaceBg = if (isDarkSurface) Color(0xFF000000) else colors.background

    val sourceUri = remember(videoUriString) { Uri.parse(videoUriString) }

    var editorState by remember(videoUriString) {
        mutableStateOf(
            VideoEditorState(
                sourceUriString = videoUriString,
                sourceTitle = title,
                durationMs = initialDurationMs.coerceAtLeast(0L),
                trimStartMs = 0L,
                trimEndMs = initialDurationMs.coerceAtLeast(0L)
            )
        )
    }

    var probedWidth by remember { mutableIntStateOf(1080) }
    var probedHeight by remember { mutableIntStateOf(1920) }
    var filmstripFrames by remember { mutableStateOf<List<Bitmap>>(emptyList()) }

    var activeTool by remember { mutableStateOf<VideoEditorTool?>(null) }
    var cropSubTab by remember { mutableStateOf(CropSubTab.ROTATE) }
    var draftCropRect by remember { mutableStateOf(NormalizedCropRect()) }
    var draftRotationSteps by remember { mutableIntStateOf(0) }
    var draftStraightenDeg by remember { mutableFloatStateOf(0f) }
    var draftMirror by remember { mutableStateOf(false) }
    var draftAspectRatio by remember { mutableStateOf(VideoCropAspectRatio.ORIGINAL) }

    var selectedAdjustChannel by remember { mutableStateOf(VideoAdjustChannel.BRIGHTNESS) }
    var snapshotAdjustBeforeEdit by remember { mutableStateOf(VideoAdjustParams()) }
    var snapshotMotionBeforeEdit by remember { mutableStateOf(VideoMotionPreset.NONE) }
    var snapshotFilterBeforeEdit by remember { mutableStateOf(VideoFilterPreset.NONE) }
    var snapshotEffectBeforeEdit by remember { mutableStateOf(VideoEffectPreset.NONE) }
    var snapshotVolumeBeforeEdit by remember { mutableFloatStateOf(1.0f) }
    var snapshotMutedBeforeEdit by remember { mutableStateOf(false) }
    var snapshotMusicVolBeforeEdit by remember { mutableFloatStateOf(0.8f) }
    var snapshotSpeedBeforeEdit by remember { mutableFloatStateOf(1.0f) }
    var filtersEffectsSubTab by remember { mutableStateOf(FiltersEffectsSubTab.FILTERS) }
    var showExportFramePill by remember { mutableStateOf(false) }
    var isScrubbingFilmstrip by remember { mutableStateOf(false) }
    var showMusicSheet by remember { mutableStateOf(false) }
    var onDeviceMusicList by remember { mutableStateOf<List<VideoAudioTrackSpec>>(emptyList()) }

    var textSubTab by remember { mutableStateOf(TextEditorSubTab.KEYBOARD) }
    var snapshotOverlaysBeforeTextEdit by remember { mutableStateOf<List<VideoTextOverlaySpec>>(emptyList()) }
    var activeTextOverlayId by remember { mutableStateOf<Long?>(null) }

    val openTextToolSession: (Long?) -> Unit = { preferredId ->
        snapshotOverlaysBeforeTextEdit = editorState.textOverlays
        val targetId = when {
            preferredId != null -> preferredId
            editorState.textOverlays.isNotEmpty() -> editorState.textOverlays.last().id
            else -> {
                val created = VideoTextOverlaySpec(
                    id = System.currentTimeMillis(),
                    text = ""
                )
                editorState = editorState.copy(textOverlays = listOf(created))
                created.id
            }
        }
        activeTextOverlayId = targetId
        textSubTab = TextEditorSubTab.KEYBOARD
        activeTool = VideoEditorTool.TEXT
    }

    var isPlaying by remember { mutableStateOf(false) }
    var currentPosMs by remember { mutableLongStateOf(initialPositionMs.coerceAtLeast(0L)) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }
    var exportProgress by remember { mutableFloatStateOf(0f) }
    var isCapturingFrame by remember { mutableStateOf(false) }
    var showCompressDialog by remember { mutableStateOf(false) }
    val glassToastHostState = remember { SnackbarHostState() }
    val showEditorGlassToast: (String) -> Unit = { msg ->
        scope.launch {
            glassToastHostState.currentSnackbarData?.dismiss()
            glassToastHostState.showSnackbar(message = msg, duration = SnackbarDuration.Short)
        }
    }

    // Probe real video dimensions, duration, and filmstrip keyframes
    LaunchedEffect(videoUriString) {
        val probe = VideoExportEngine.probeVideoMetadata(context, sourceUri, initialDurationMs)
        probedWidth = probe.width
        probedHeight = probe.height
        val safeDur = probe.durationMs.coerceAtLeast(initialDurationMs).coerceAtLeast(1_000L)
        editorState = editorState.copy(
            durationMs = safeDur,
            trimStartMs = 0L,
            trimEndMs = safeDur
        )
        filmstripFrames = VideoExportEngine.extractFilmstripThumbnails(
            context = context,
            uri = sourceUri,
            durationMs = safeDur,
            count = 12
        )
    }

    // Dedicated ExoPlayer preview instance
    val exoPlayer = remember(videoUriString) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(sourceUri))
            repeatMode = Player.REPEAT_MODE_ONE
            prepare()
            seekTo(initialPositionMs.coerceAtLeast(0L))
            playWhenReady = false
        }
    }

    // Secondary MediaPlayer for background music preview synced to play/pause
    var musicPreviewPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    LaunchedEffect(editorState.selectedMusicTrack, editorState.musicVolume) {
        runCatching { musicPreviewPlayer?.release() }
        musicPreviewPlayer = null
        val track = editorState.selectedMusicTrack ?: return@LaunchedEffect
        val audioUri = if (!track.uriString.isNullOrBlank()) {
            Uri.parse(track.uriString)
        } else {
            val wav = File(context.cacheDir, "mood_${track.id}.wav")
            if (!wav.exists()) wav.writeBytes(VideoEditorState.synthesizeMoodWavBytes(track.id))
            Uri.fromFile(wav)
        }
        runCatching {
            val mp = MediaPlayer().apply {
                setDataSource(context, audioUri)
                isLooping = true
                setVolume(editorState.musicVolume.coerceIn(0f, 1f), editorState.musicVolume.coerceIn(0f, 1f))
                prepare()
                if (isPlaying) start()
            }
            musicPreviewPlayer = mp
        }
    }

    LaunchedEffect(editorState.musicVolume) {
        val v = editorState.musicVolume.coerceIn(0f, 1f)
        runCatching { musicPreviewPlayer?.setVolume(v, v) }
    }

    LaunchedEffect(isPlaying) {
        runCatching {
            val mp = musicPreviewPlayer ?: return@runCatching
            if (isPlaying && !mp.isPlaying) mp.start()
            else if (!isPlaying && mp.isPlaying) mp.pause()
        }
    }

    // Keep ExoPlayer volume & speed synced live
    LaunchedEffect(editorState.effectiveOriginalVolume, editorState.speedMultiplier) {
        exoPlayer.volume = editorState.effectiveOriginalVolume.coerceIn(0f, 1f)
        exoPlayer.setPlaybackSpeed(editorState.speedMultiplier.coerceIn(0.25f, 4f))
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playingNow: Boolean) {
                isPlaying = playingNow
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
        }
    }

    // Loop playback inside trimmed bounds cleanly (only poll while actively playing)
    LaunchedEffect(exoPlayer, isPlaying, editorState.trimStartMs, editorState.trimEndMs, editorState.durationMs) {
        if (!isPlaying) return@LaunchedEffect
        while (true) {
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            currentPosMs = pos
            val trimEnd = editorState.trimEndMs
            val trimStart = editorState.trimStartMs
            if (trimEnd > trimStart && pos >= trimEnd) {
                exoPlayer.seekTo(trimStart)
            }
            delay(65L)
        }
    }

    val latestFilmstripFrames by rememberUpdatedState(filmstripFrames)
    DisposableEffect(Unit) {
        onDispose {
            runCatching { exoPlayer.release() }
            runCatching { musicPreviewPlayer?.release() }
            latestFilmstripFrames.forEach { bmp -> runCatching { bmp.recycle() } }
        }
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { pickedUri ->
        if (pickedUri != null) {
            val displayName = pickedUri.lastPathSegment?.substringAfterLast('/') ?: "Device Audio Track"
            val spec = VideoAudioTrackSpec(
                id = "device_${pickedUri.hashCode()}",
                title = displayName,
                artist = "On device",
                durationSec = 60,
                mood = MusicMoodFilter.ALL,
                uriString = pickedUri.toString(),
                isOnDevice = true
            )
            onDeviceMusicList = (listOf(spec) + onDeviceMusicList).distinctBy { it.uriString }
            editorState = editorState.copy(selectedMusicTrack = spec)
            showMusicSheet = false
            Toast.makeText(context, "Added audio: $displayName", Toast.LENGTH_SHORT).show()
        }
    }

    val attemptClose: () -> Unit = {
        if (!isExporting) {
            if (activeTool != null) {
                activeTool = null
            } else if (editorState.hasUnsavedChanges) {
                showDiscardDialog = true
            } else {
                onCloseClick()
            }
        }
    }

    BackHandler(onBack = attemptClose)

    val zoomPulseTransition = rememberInfiniteTransition(label = "zoomPulseEffect")
    val pulseScale by zoomPulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulseScale"
    )

    val effectiveStateForPreview = if (activeTool == VideoEditorTool.CROP) {
        editorState.copy(
            cropRect = draftCropRect,
            rotation90Steps = draftRotationSteps,
            straightenDegrees = draftStraightenDeg,
            isMirroredHorizontally = draftMirror,
            selectedAspectRatio = draftAspectRatio
        )
    } else {
        editorState
    }

    val sourceAspect = (probedWidth.toFloat() / probedHeight.toFloat().coerceAtLeast(1f)).coerceIn(0.35f, 3.0f)
    val isQuarterTurn = (effectiveStateForPreview.rotation90Steps % 2) != 0
    val effectivePreviewAspect = if (isQuarterTurn) (1f / sourceAspect).coerceIn(0.35f, 3.0f) else sourceAspect

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(surfaceBg)
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // 1. Top Action Bar (Close X + Saving Progress / Save pill)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = attemptClose,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(colors.cardFillBrush)
                    .border(1.dp, colors.cardBorderBrush, CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close editor",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }

            if (isExporting) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(accentBlue.copy(alpha = 0.14f))
                        .border(1.dp, accentBlue.copy(alpha = 0.35f), CircleShape)
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = accentBlue
                    )
                    Text(
                        text = "Saving ${(exportProgress * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = accentBlue,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                    )
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.cardFillBrush)
                            .border(1.dp, colors.cardBorderBrush, CircleShape)
                            .clickable {
                                exoPlayer.pause()
                                showCompressDialog = true
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Compress,
                            contentDescription = "Compress to target size",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Compress",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = colors.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.5.sp
                            )
                        )
                    }
                    Button(
                        onClick = {
                            if (!editorState.hasUnsavedChanges || isExporting) return@Button
                            exoPlayer.pause()
                            isExporting = true
                            exportProgress = 0f
                            scope.launch {
                                val result = VideoExportEngine.exportEditedVideo(
                                    context = context,
                                    state = editorState,
                                    onProgress = { p -> exportProgress = p }
                                )
                                isExporting = false
                                result.onSuccess { res ->
                                    showEditorGlassToast("Saved copy: ${res.displayName}")
                                    delay(900L)
                                    onSavedVideo(res)
                                }.onFailure { err ->
                                    showEditorGlassToast("Export failed: ${err.localizedMessage ?: "Unsupported codec"}")
                                }
                            }
                        },
                        enabled = editorState.hasUnsavedChanges && !isExporting,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentBlue,
                            contentColor = Color.White,
                            disabledContainerColor = colors.surfaceElevated,
                            disabledContentColor = colors.textSecondary
                        ),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "Save",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.5.sp
                            )
                        )
                    }
                }
            }
        }

        // 2. Interactive Center Video Preview Canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            val previewColorMatrixFloat = remember(
                effectiveStateForPreview.adjustParams,
                effectiveStateForPreview.selectedFilter,
                effectiveStateForPreview.isEnhanced,
                effectiveStateForPreview.selectedEffect
            ) {
                VideoEditorState.buildComposeColorMatrix(
                    adjust = effectiveStateForPreview.adjustParams,
                    filter = effectiveStateForPreview.selectedFilter,
                    isEnhanced = effectiveStateForPreview.isEnhanced,
                    effect = effectiveStateForPreview.selectedEffect
                )
            }

            BoxWithConstraints(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .aspectRatio(effectivePreviewAspect)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.Black)
                    .clipToBounds()
            ) {
                val boxWidthPx = with(LocalDensity.current) { maxWidth.toPx() }
                val boxHeightPx = with(LocalDensity.current) { maxHeight.toPx() }
                val textureSizingModifier = if (isQuarterTurn) {
                    Modifier.requiredSize(width = maxHeight, height = maxWidth)
                } else {
                    Modifier.fillMaxSize()
                }

                val trimmedDur = (effectiveStateForPreview.trimEndMs - effectiveStateForPreview.trimStartMs).coerceAtLeast(1L)
                val motionProgress = ((currentPosMs - effectiveStateForPreview.trimStartMs).toFloat() / trimmedDur.toFloat()).coerceIn(0f, 1f)
                val motionSample = VideoEditorState.evaluateMotionTransform(effectiveStateForPreview.selectedMotion, motionProgress)

                val stabilizeFactor = if (effectiveStateForPreview.isStabilized) 1.08f else 1f
                val activeEffect = effectiveStateForPreview.selectedEffect

                val gpuRenderEffect = remember(previewColorMatrixFloat) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        AndroidRenderEffect.createColorFilterEffect(
                            ColorMatrixColorFilter(ColorMatrix(previewColorMatrixFloat))
                        ).asComposeRenderEffect()
                    } else {
                        null
                    }
                }

                AndroidView(
                    factory = { ctx ->
                        TextureView(ctx).also { tv ->
                            exoPlayer.setVideoTextureView(tv)
                        }
                    },
                    modifier = textureSizingModifier
                        .graphicsLayer {
                            rotationZ = effectiveStateForPreview.totalRotationDegrees
                            scaleX = (if (effectiveStateForPreview.isMirroredHorizontally) -1f else 1f) * stabilizeFactor * motionSample.scaleX
                            scaleY = stabilizeFactor * motionSample.scaleY
                            translationX = motionSample.translateXFraction * boxWidthPx
                            translationY = motionSample.translateYFraction * boxHeightPx
                            if (gpuRenderEffect != null) {
                                renderEffect = gpuRenderEffect
                            }
                        }
                )

                // Subtle vignette / effect preview overlay (all 10 effects — 100503.jpg–100505.jpg)
                val vignetteAlpha = (effectiveStateForPreview.adjustParams.vignette.coerceIn(0f, 1f) * 0.65f) +
                    if (activeEffect == VideoEffectPreset.LOMO || activeEffect == VideoEffectPreset.BW_FILM) 0.42f else 0f
                if (vignetteAlpha > 0.02f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = vignetteAlpha.coerceAtMost(0.82f)))
                                )
                            )
                    )
                }
                if (activeEffect != VideoEffectPreset.NONE) {
                    VideoEffectLiveOverlay(
                        effect = activeEffect,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Live Interactive Text Overlays (100478.jpg – 100484.jpg)
                effectiveStateForPreview.textOverlays.forEach { overlay ->
                    InteractiveVideoTextBox(
                        overlay = overlay,
                        boxWidthPx = boxWidthPx,
                        boxHeightPx = boxHeightPx,
                        isEditingTextTool = activeTool == VideoEditorTool.TEXT,
                        isSelected = overlay.id == activeTextOverlayId,
                        onSelect = {
                            
                            if (activeTool == VideoEditorTool.TEXT) {
                                activeTextOverlayId = overlay.id
                            } else {
                                openTextToolSession(overlay.id)
                            }
                        },
                        onTransform = { dxFrac, dyFrac, scaleDelta, rotDelta ->
                            editorState = editorState.copy(
                                textOverlays = editorState.textOverlays.map { spec ->
                                    if (spec.id == overlay.id) {
                                        spec.copy(
                                            xFraction = (spec.xFraction + dxFrac).coerceIn(0.06f, 0.94f),
                                            yFraction = (spec.yFraction + dyFrac).coerceIn(0.06f, 0.94f),
                                            scale = (spec.scale * scaleDelta).coerceIn(0.5f, 2.8f),
                                            rotationDegrees = (spec.rotationDegrees + rotDelta) % 360f
                                        )
                                    } else spec
                                }
                            )
                        },
                        onDelete = {
                            val remaining = editorState.textOverlays.filterNot { it.id == overlay.id }
                            editorState = editorState.copy(textOverlays = remaining)
                            activeTextOverlayId = remaining.lastOrNull()?.id
                        }
                    )
                }

                // Interactive Corner Crop Brackets Overlay when in CROP tool
                if (activeTool == VideoEditorTool.CROP) {
                    CropCornerBracketsOverlay(
                        cropRect = draftCropRect,
                        onCropChange = { updated ->
                            draftCropRect = updated
                            draftAspectRatio = VideoCropAspectRatio.CUSTOM
                        }
                    )
                } else if (!effectiveStateForPreview.cropRect.isFullFrame) {
                    // Dimmed mask showing non-cropped framing cleanly outside CROP mode
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val c = effectiveStateForPreview.cropRect
                        val l = c.left * size.width
                        val t = c.top * size.height
                        val r = c.right * size.width
                        val b = c.bottom * size.height
                        val maskColor = Color.Black.copy(alpha = 0.55f)
                        drawRect(maskColor, topLeft = Offset.Zero, size = Size(size.width, t))
                        drawRect(maskColor, topLeft = Offset(0f, b), size = Size(size.width, size.height - b))
                        drawRect(maskColor, topLeft = Offset(0f, t), size = Size(l, b - t))
                        drawRect(maskColor, topLeft = Offset(r, t), size = Size(size.width - r, b - t))
                    }
                }
            }
        }

        // 3. Transport + Timestamp Pill (toggles elevated "Export frame" pill — 100510.jpg) + Frame Snapshot Bar
        val totalTrimmedDur = (editorState.trimEndMs - editorState.trimStartMs).coerceAtLeast(0L)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AnimatedVisibility(visible = showExportFramePill) {
                    Box(
                        modifier = Modifier
                            .padding(bottom = 6.dp)
                            .clip(CircleShape)
                            .background(if (isDarkSurface) Color(0xFF1F242D) else colors.surfaceElevated)
                            .border(1.dp, colors.border, CircleShape)
                            .clickable(enabled = !isCapturingFrame) {
                                isCapturingFrame = true
                                showExportFramePill = false
                                scope.launch {
                                    val savedFrame = VideoExportEngine.captureFrameSnapshot(
                                        context = context,
                                        uri = sourceUri,
                                        positionMs = currentPosMs,
                                        editorState = editorState
                                    )
                                    isCapturingFrame = false
                                    showEditorGlassToast(
                                        if (savedFrame != null) "Frame saved to Pictures/Glimpse_Frames" else "Failed to capture frame"
                                    )
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 7.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PhotoCamera,
                                contentDescription = "Export frame",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Export frame",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 13.sp
                                )
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            if (isPlaying) {
                                exoPlayer.pause()
                            } else {
                                if (currentPosMs < editorState.trimStartMs || currentPosMs >= editorState.trimEndMs) {
                                    exoPlayer.seekTo(editorState.trimStartMs)
                                }
                                exoPlayer.play()
                            }
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(colors.cardFillBrush)
                            .border(1.dp, colors.cardBorderBrush, CircleShape)
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = colors.textPrimary
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.cardFillBrush)
                            .border(
                                width = 1.dp,
                                brush = if (showExportFramePill) Brush.linearGradient(listOf(accentBlue, accentBlue)) else colors.cardBorderBrush,
                                shape = CircleShape
                            )
                            .clickable { showExportFramePill = !showExportFramePill }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "${VideoEditorState.formatClockMs(currentPosMs)} / ${VideoEditorState.formatClockMs(totalTrimmedDur.takeIf { it > 0L } ?: editorState.durationMs)}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFeatureSettings = "tnum",
                                color = colors.textPrimary,
                                fontWeight = FontWeight.Medium,
                                fontSize = 12.sp
                            )
                        )
                    }

                    IconButton(
                        onClick = { editorState = editorState.copy(isMuted = !editorState.isMuted) },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(colors.cardFillBrush)
                            .border(1.dp, colors.cardBorderBrush, CircleShape)
                    ) {
                        Icon(
                            imageVector = if (editorState.isMuted || editorState.originalVolume <= 0.01f) {
                                Icons.AutoMirrored.Rounded.VolumeOff
                            } else {
                                Icons.AutoMirrored.Rounded.VolumeUp
                            },
                            contentDescription = "Toggle mute",
                            tint = colors.textPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }

        // 4. Dotted Second Scrubbing Ruler (100509.jpg) + Frame-Accurate Filmstrip Trimmer Timeline
        AnimatedVisibility(visible = isScrubbingFilmstrip) {
            DottedSecondScrubbingRuler(
                durationMs = editorState.durationMs,
                currentPosMs = currentPosMs,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp)
            )
        }
        VideoFilmstripTrimmer(
            frames = filmstripFrames,
            durationMs = editorState.durationMs,
            trimStartMs = editorState.trimStartMs,
            trimEndMs = editorState.trimEndMs,
            currentPosMs = currentPosMs,
            onTrimChange = { newStart, newEnd ->
                val (s, e) = VideoEditorState.normalizeTrimRange(
                    startMs = newStart,
                    endMs = newEnd,
                    durationMs = editorState.durationMs
                )
                editorState = editorState.copy(trimStartMs = s, trimEndMs = e)
            },
            onSeek = { seekMs ->
                val clamped = seekMs.coerceIn(0L, editorState.durationMs.coerceAtLeast(0L))
                currentPosMs = clamped
                exoPlayer.seekTo(clamped)
            },
            onScrubbingChange = { scrubbing -> isScrubbingFilmstrip = scrubbing },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
        )

        Spacer(modifier = Modifier.height(6.dp))

        // 5. Bottom Contextual Sub-Panel OR Horizontal Tool Strip (100468.jpg – 100475.jpg)
        when (activeTool) {
            null -> {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(VideoEditorTool.entries, key = { it.name }) { tool ->
                        val active = when (tool) {
                            VideoEditorTool.QUICK_FIX -> editorState.isEnhanced || editorState.isStabilized || editorState.isAutoTrimApplied
                            VideoEditorTool.CROP -> !editorState.cropRect.isFullFrame || abs(editorState.totalRotationDegrees) >= 0.1f || editorState.isMirroredHorizontally
                            VideoEditorTool.MUSIC -> editorState.selectedMusicTrack != null
                            VideoEditorTool.TEXT -> editorState.textOverlays.isNotEmpty()
                            VideoEditorTool.ADJUST -> !editorState.adjustParams.isDefault
                            VideoEditorTool.FILTERS -> editorState.selectedFilter != VideoFilterPreset.NONE
                            VideoEditorTool.EFFECTS -> editorState.selectedEffect != VideoEffectPreset.NONE
                            VideoEditorTool.MOTION -> editorState.selectedMotion != VideoMotionPreset.NONE
                            VideoEditorTool.SPEED -> abs(editorState.speedMultiplier - 1f) >= 0.01f
                            VideoEditorTool.VOLUME -> editorState.isMuted || abs(editorState.originalVolume - 1f) >= 0.01f
                        }
                        VideoEditorToolTile(
                            tool = tool,
                            highlighted = active,
                            accent = accentBlue,
                            onClick = {
                                when (tool) {
                                    VideoEditorTool.CROP -> {
                                        draftCropRect = editorState.cropRect
                                        draftRotationSteps = editorState.rotation90Steps
                                        draftStraightenDeg = editorState.straightenDegrees
                                        draftMirror = editorState.isMirroredHorizontally
                                        draftAspectRatio = editorState.selectedAspectRatio
                                        activeTool = VideoEditorTool.CROP
                                    }
                                    VideoEditorTool.MUSIC -> {
                                        showMusicSheet = true
                                    }
                                    VideoEditorTool.TEXT -> {
                                        openTextToolSession(null)
                                    }
                                    VideoEditorTool.ADJUST -> {
                                        snapshotAdjustBeforeEdit = editorState.adjustParams
                                        activeTool = VideoEditorTool.ADJUST
                                    }
                                    VideoEditorTool.MOTION -> {
                                        snapshotMotionBeforeEdit = editorState.selectedMotion
                                        activeTool = VideoEditorTool.MOTION
                                    }
                                    VideoEditorTool.FILTERS -> {
                                        snapshotFilterBeforeEdit = editorState.selectedFilter
                                        snapshotEffectBeforeEdit = editorState.selectedEffect
                                        filtersEffectsSubTab = FiltersEffectsSubTab.FILTERS
                                        activeTool = VideoEditorTool.FILTERS
                                    }
                                    VideoEditorTool.EFFECTS -> {
                                        snapshotFilterBeforeEdit = editorState.selectedFilter
                                        snapshotEffectBeforeEdit = editorState.selectedEffect
                                        filtersEffectsSubTab = FiltersEffectsSubTab.EFFECTS
                                        activeTool = VideoEditorTool.EFFECTS
                                    }
                                    VideoEditorTool.SPEED -> {
                                        snapshotSpeedBeforeEdit = editorState.speedMultiplier
                                        activeTool = VideoEditorTool.SPEED
                                    }
                                    VideoEditorTool.VOLUME -> {
                                        snapshotVolumeBeforeEdit = editorState.originalVolume
                                        snapshotMutedBeforeEdit = editorState.isMuted
                                        snapshotMusicVolBeforeEdit = editorState.musicVolume
                                        activeTool = VideoEditorTool.VOLUME
                                    }
                                    else -> activeTool = tool
                                }
                            }
                        )
                    }
                }
            }

            VideoEditorTool.QUICK_FIX -> {
                QuickFixSubPanel(
                    state = editorState,
                    accent = accentBlue,
                    onBack = { activeTool = null },
                    onToggleAutoTrim = {
                        val dur = editorState.durationMs
                        if (!editorState.isAutoTrimApplied && dur > 3_000L) {
                            val cut = (dur * 0.06f).toLong().coerceIn(250L, 1_500L)
                            val (s, e) = VideoEditorState.normalizeTrimRange(cut, dur - cut, dur)
                            editorState = editorState.copy(isAutoTrimApplied = true, trimStartMs = s, trimEndMs = e)
                            exoPlayer.seekTo(s)
                        } else {
                            editorState = editorState.copy(isAutoTrimApplied = false, trimStartMs = 0L, trimEndMs = dur)
                        }
                    },
                    onToggleEnhance = { editorState = editorState.copy(isEnhanced = !editorState.isEnhanced) },
                    onToggleStabilize = { editorState = editorState.copy(isStabilized = !editorState.isStabilized) }
                )
            }

            VideoEditorTool.CROP -> {
                CropAndRotateSubPanel(
                    subTab = cropSubTab,
                    onSubTabChange = { cropSubTab = it },
                    straightenDeg = draftStraightenDeg,
                    isMirrored = draftMirror,
                    aspectRatio = draftAspectRatio,
                    accent = accentBlue,
                    onMirrorToggle = { draftMirror = !draftMirror },
                    onRotate90 = { draftRotationSteps = (draftRotationSteps + 1) % 4 },
                    onStraightenChange = { draftStraightenDeg = it },
                    onSelectAspect = { preset ->
                        draftAspectRatio = preset
                        draftCropRect = NormalizedCropRect.fittedForAspectRatio(
                            targetRatio = preset.ratio,
                            sourceAspect = effectivePreviewAspect
                        )
                    },
                    onCancel = { activeTool = null },
                    onApply = {
                        editorState = editorState.copy(
                            cropRect = draftCropRect,
                            rotation90Steps = draftRotationSteps,
                            straightenDegrees = draftStraightenDeg,
                            isMirroredHorizontally = draftMirror,
                            selectedAspectRatio = draftAspectRatio
                        )
                        activeTool = null
                    }
                )
            }

            VideoEditorTool.TEXT -> {
                val activeOverlay = editorState.textOverlays.find { it.id == activeTextOverlayId }
                    ?: editorState.textOverlays.lastOrNull()
                    ?: VideoTextOverlaySpec(id = System.currentTimeMillis(), text = "").also { created ->
                        editorState = editorState.copy(textOverlays = listOf(created))
                        activeTextOverlayId = created.id
                    }
                VideoTextEditorBottomBar(
                    activeTab = textSubTab,
                    onSelectTab = { textSubTab = it },
                    activeOverlay = activeOverlay,
                    overlayCount = editorState.textOverlays.size,
                    accentColor = accentBlue,
                    onTextChange = { updatedText ->
                        editorState = editorState.copy(
                            textOverlays = editorState.textOverlays.map {
                                if (it.id == activeOverlay.id) it.copy(text = updatedText) else it
                            }
                        )
                    },
                    onCycleAlignment = {
                        editorState = editorState.copy(
                            textOverlays = editorState.textOverlays.map {
                                if (it.id == activeOverlay.id) it.copy(alignment = it.alignment.next()) else it
                            }
                        )
                    },
                    onSelectFontStyle = { fontStyle ->
                        editorState = editorState.copy(
                            textOverlays = editorState.textOverlays.map {
                                if (it.id == activeOverlay.id) it.copy(fontStyle = fontStyle) else it
                            }
                        )
                    },
                    onSelectColor = { colorArgb ->
                        editorState = editorState.copy(
                            textOverlays = editorState.textOverlays.map {
                                if (it.id == activeOverlay.id) it.copy(colorArgb = colorArgb) else it
                            }
                        )
                    },
                    onCycleBackdrop = {
                        editorState = editorState.copy(
                            textOverlays = editorState.textOverlays.map {
                                if (it.id == activeOverlay.id) it.copy(backdropMode = it.backdropMode.next()) else it
                            }
                        )
                    },
                    onAddNewOverlay = {
                        val newSpec = VideoTextOverlaySpec(
                            id = System.currentTimeMillis(),
                            text = "",
                            yFraction = (activeOverlay.yFraction + 0.14f).coerceIn(0.15f, 0.85f)
                        )
                        editorState = editorState.copy(textOverlays = editorState.textOverlays + newSpec)
                        activeTextOverlayId = newSpec.id
                        textSubTab = TextEditorSubTab.KEYBOARD
                    },
                    onCancel = {
                        editorState = editorState.copy(textOverlays = snapshotOverlaysBeforeTextEdit)
                        activeTextOverlayId = null
                        activeTool = null
                    },
                    onCommit = {
                        val cleaned = editorState.textOverlays.filter { it.text.isNotBlank() }
                        editorState = editorState.copy(textOverlays = cleaned)
                        activeTextOverlayId = null
                        activeTool = null
                    }
                )
            }

            VideoEditorTool.ADJUST -> {
                AdjustSubPanel(
                    params = editorState.adjustParams,
                    selectedChannel = selectedAdjustChannel,
                    accent = accentBlue,
                    onSelectChannel = { selectedAdjustChannel = it },
                    onValueChange = { channel, v ->
                        val cur = editorState.adjustParams
                        editorState = editorState.copy(
                            adjustParams = when (channel) {
                                VideoAdjustChannel.BRIGHTNESS -> cur.copy(brightness = v)
                                VideoAdjustChannel.CONTRAST -> cur.copy(contrast = v)
                                VideoAdjustChannel.BRILLIANCE -> cur.copy(brilliance = v)
                                VideoAdjustChannel.WHITE_POINT -> cur.copy(whitePoint = v)
                                VideoAdjustChannel.BLACK_POINT -> cur.copy(blackPoint = v)
                                VideoAdjustChannel.HIGHLIGHTS -> cur.copy(highlights = v)
                                VideoAdjustChannel.SHADOWS -> cur.copy(shadows = v)
                                VideoAdjustChannel.SATURATION -> cur.copy(saturation = v)
                                VideoAdjustChannel.WARMTH -> cur.copy(warmth = v)
                                VideoAdjustChannel.TINT -> cur.copy(tint = v)
                                VideoAdjustChannel.SKIN_TONE -> cur.copy(skinTone = v)
                                VideoAdjustChannel.BLUE_TONE -> cur.copy(blueTone = v)
                                VideoAdjustChannel.VIGNETTE -> cur.copy(vignette = v.coerceIn(0f, 1f))
                            }
                        )
                    },
                    onCancel = {
                        editorState = editorState.copy(adjustParams = snapshotAdjustBeforeEdit)
                        activeTool = null
                    },
                    onApply = { activeTool = null }
                )
            }

            VideoEditorTool.FILTERS, VideoEditorTool.EFFECTS -> {
                DualFiltersAndEffectsSubPanel(
                    activeTab = filtersEffectsSubTab,
                    onSelectTab = { filtersEffectsSubTab = it },
                    selectedFilter = editorState.selectedFilter,
                    selectedEffect = editorState.selectedEffect,
                    previewFrameBitmap = filmstripFrames.getOrNull(filmstripFrames.size / 2),
                    adjustParams = editorState.adjustParams,
                    isEnhanced = editorState.isEnhanced,
                    accent = accentBlue,
                    onSelectFilter = { editorState = editorState.copy(selectedFilter = it) },
                    onSelectEffect = { editorState = editorState.copy(selectedEffect = it) },
                    onCancel = {
                        editorState = editorState.copy(
                            selectedFilter = snapshotFilterBeforeEdit,
                            selectedEffect = snapshotEffectBeforeEdit
                        )
                        activeTool = null
                    },
                    onApply = { activeTool = null }
                )
            }

            VideoEditorTool.MOTION -> {
                MotionCameraGridSubPanel(
                    selected = editorState.selectedMotion,
                    accent = accentBlue,
                    onSelect = { motion ->
                        editorState = editorState.copy(selectedMotion = motion)
                        if (motion != VideoMotionPreset.NONE && !isPlaying) {
                            exoPlayer.play()
                        }
                    },
                    onCancel = {
                        editorState = editorState.copy(selectedMotion = snapshotMotionBeforeEdit)
                        activeTool = null
                    },
                    onApply = { activeTool = null }
                )
            }

            VideoEditorTool.SPEED -> {
                SpeedSubPanel(
                    speed = editorState.speedMultiplier,
                    accent = accentBlue,
                    onSelectSpeed = { editorState = editorState.copy(speedMultiplier = it) },
                    onCancel = {
                        editorState = editorState.copy(speedMultiplier = snapshotSpeedBeforeEdit)
                        activeTool = null
                    },
                    onApply = { activeTool = null }
                )
            }

            VideoEditorTool.VOLUME -> {
                VolumeSubPanel(
                    volume = editorState.originalVolume,
                    isMuted = editorState.isMuted,
                    hasMusic = editorState.selectedMusicTrack != null,
                    musicVolume = editorState.musicVolume,
                    accent = accentBlue,
                    onVolumeChange = { editorState = editorState.copy(originalVolume = it, isMuted = it <= 0.01f) },
                    onToggleMute = { editorState = editorState.copy(isMuted = !editorState.isMuted) },
                    onMusicVolumeChange = { editorState = editorState.copy(musicVolume = it) },
                    onCancel = {
                        editorState = editorState.copy(
                            originalVolume = snapshotVolumeBeforeEdit,
                            isMuted = snapshotMutedBeforeEdit,
                            musicVolume = snapshotMusicVolBeforeEdit
                        )
                        activeTool = null
                    },
                    onApply = { activeTool = null }
                )
            }

            VideoEditorTool.MUSIC -> {
                activeTool = null
            }
        }
    }

    // Expandable Frosted Liquid Glass Music Sheet (100476.jpg & 100477.jpg)
    if (showMusicSheet) {
        VideoMusicSheet(
            selectedTrack = editorState.selectedMusicTrack,
            originalVolume = editorState.originalVolume,
            musicVolume = editorState.musicVolume,
            pickedDeviceTracks = onDeviceMusicList,
            accentColor = accentBlue,
            onLaunchDeviceAudioPicker = { audioPickerLauncher.launch("audio/*") },
            onSelectTrack = { track ->
                editorState = editorState.copy(selectedMusicTrack = track)
                if (!isPlaying) {
                    exoPlayer.play()
                }
            },
            onRemoveTrack = {
                editorState = editorState.copy(selectedMusicTrack = null)
                showMusicSheet = false
            },
            onOriginalVolumeChange = { v ->
                editorState = editorState.copy(originalVolume = v, isMuted = v <= 0.01f)
            },
            onMusicVolumeChange = { v ->
                editorState = editorState.copy(musicVolume = v)
            },
            onDismiss = { showMusicSheet = false }
        )
    }

    // Discard Changes Confirmation Dialog
    if (showDiscardDialog) {
        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("Discard edits?") },
            text = { Text("You have unsaved video edits. Are you sure you want to discard them?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardDialog = false
                        onCloseClick()
                    }
                ) {
                    Text("Discard", color = Color(0xFFEF4444))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) { Text("Keep editing") }
            }
        )
    }

    if (showCompressDialog) {
        com.example.photo.ui.screens.player.VideoCompressorDialog(
            sourceUri = sourceUri,
            baseTitle = title,
            durationMs = editorState.durationMs,
            sourceWidth = probedWidth,
            sourceHeight = probedHeight,
            saveToMovies = true,
            onDismiss = { showCompressDialog = false },
            onCompressed = { compressed ->
                showCompressDialog = false
                val mb = String.format(java.util.Locale.US, "%.1f MB", compressed.outputBytes / (1024.0 * 1024.0))
                showEditorGlassToast("Compressed to $mb (${compressed.targetShortEdgePx}p): Movies/Glimpse_Compressed")
            }
        )
    }
    com.example.photo.ui.components.GlimpseGlassToastHost(
        hostState = glassToastHostState,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(horizontal = 16.dp, vertical = 88.dp)
    )
    } // end Box
}

@Composable
private fun VideoEditorToolTile(
    tool: VideoEditorTool,
    highlighted: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    val icon: ImageVector = when (tool) {
        VideoEditorTool.QUICK_FIX -> Icons.Rounded.AutoFixHigh
        VideoEditorTool.CROP -> Icons.Rounded.Crop
        VideoEditorTool.MUSIC -> Icons.Rounded.MusicNote
        VideoEditorTool.TEXT -> Icons.Rounded.Title
        VideoEditorTool.ADJUST -> Icons.Rounded.Tune
        VideoEditorTool.MOTION -> Icons.Rounded.SlowMotionVideo
        VideoEditorTool.FILTERS -> Icons.Rounded.PhotoFilter
        VideoEditorTool.EFFECTS -> Icons.Rounded.BlurOn
        VideoEditorTool.VOLUME -> Icons.AutoMirrored.Rounded.VolumeUp
        VideoEditorTool.SPEED -> Icons.Rounded.Speed
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .width(68.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (highlighted) accent.copy(alpha = 0.14f) else colors.cardFill)
            .border(1.dp, if (highlighted) accent else colors.border, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = tool.label,
            tint = if (highlighted) accent else colors.textPrimary,
            modifier = Modifier.size(21.dp)
        )
        Text(
            text = tool.label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Medium,
                color = if (highlighted) accent else colors.textSecondary
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun VideoFilmstripTrimmer(
    frames: List<Bitmap>,
    durationMs: Long,
    trimStartMs: Long,
    trimEndMs: Long,
    currentPosMs: Long,
    onTrimChange: (Long, Long) -> Unit,
    onSeek: (Long) -> Unit,
    onScrubbingChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val safeDur = durationMs.coerceAtLeast(1_000L)
    val startFrac = (trimStartMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 0.95f)
    val endFrac = (trimEndMs.toFloat() / safeDur.toFloat()).coerceIn(startFrac + 0.02f, 1f)
    val playFrac = (currentPosMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)

    BoxWithConstraints(
        modifier = modifier
            .height(50.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF141820))
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
    ) {
        val totalW = with(LocalDensity.current) { maxWidth.toPx() }.coerceAtLeast(1f)
        val handleHitPx = with(LocalDensity.current) { 32.dp.toPx() }
        val latestStartMs by rememberUpdatedState(trimStartMs)
        val latestEndMs by rememberUpdatedState(trimEndMs)
        val latestOnTrimChange by rememberUpdatedState(onTrimChange)
        val latestOnSeek by rememberUpdatedState(onSeek)
        val latestOnScrubbingChange by rememberUpdatedState(onScrubbingChange)

        // Extracted filmstrip thumbnails
        Row(modifier = Modifier.fillMaxSize()) {
            if (frames.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize().background(Color(0xFF1C212B)))
            } else {
                frames.forEach { bmp ->
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        }

        // Dimmed regions outside trim range + active white trim frame + playhead needle
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(safeDur, totalW) {
                    detectTapGestures { offset ->
                        val frac = (offset.x / totalW).coerceIn(0f, 1f)
                        latestOnSeek((frac * safeDur).toLong())
                    }
                }
                .pointerInput(safeDur, totalW) {
                    var draggingTarget = 0 // 1 = start, 2 = end, 3 = playhead
                    var anchorStartMs = 0L
                    var anchorEndMs = 0L
                    var cumulativeDx = 0f
                    detectDragGestures(
                        onDragStart = { startOffset ->
                            latestOnScrubbingChange(true)
                            anchorStartMs = latestStartMs
                            anchorEndMs = latestEndMs
                            cumulativeDx = 0f
                            val sx = (anchorStartMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 0.95f) * totalW
                            val ex = (anchorEndMs.toFloat() / safeDur.toFloat()).coerceIn((anchorStartMs.toFloat() / safeDur.toFloat()) + 0.02f, 1f) * totalW
                            val distStart = abs(startOffset.x - sx)
                            val distEnd = abs(startOffset.x - ex)
                            draggingTarget = when {
                                distStart <= handleHitPx && distStart <= distEnd -> 1
                                distEnd <= handleHitPx -> 2
                                else -> 3
                            }
                        },
                        onDragEnd = {
                            draggingTarget = 0
                            latestOnScrubbingChange(false)
                        },
                        onDragCancel = {
                            draggingTarget = 0
                            latestOnScrubbingChange(false)
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            cumulativeDx += dragAmount.x
                            val deltaMs = ((cumulativeDx / totalW) * safeDur).toLong()
                            when (draggingTarget) {
                                1 -> latestOnTrimChange(anchorStartMs + deltaMs, anchorEndMs)
                                2 -> latestOnTrimChange(anchorStartMs, anchorEndMs + deltaMs)
                                3 -> {
                                    val frac = (change.position.x / totalW).coerceIn(0f, 1f)
                                    latestOnSeek((frac * safeDur).toLong())
                                }
                            }
                        }
                    )
                }
        ) {
            val sx = startFrac * size.width
            val ex = endFrac * size.width
            val px = playFrac * size.width

            // Dim outside selection
            drawRect(Color.Black.copy(alpha = 0.62f), Offset.Zero, Size(sx, size.height))
            drawRect(Color.Black.copy(alpha = 0.62f), Offset(ex, 0f), Size(size.width - ex, size.height))

            // White trim border + left/right handle bars with subtle vertical grips
            drawRect(Color.White, Offset(sx, 0f), Size((ex - sx).coerceAtLeast(4f), 3.dp.toPx()))
            drawRect(Color.White, Offset(sx, size.height - 3.dp.toPx()), Size((ex - sx).coerceAtLeast(4f), 3.dp.toPx()))
            val handleW = 12.dp.toPx()
            val rightHandleX = (ex - handleW).coerceAtLeast(sx + 4f)
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(sx, 0f),
                size = Size(handleW, size.height),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f)
            )
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(rightHandleX, 0f),
                size = Size(handleW, size.height),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f)
            )
            drawLine(
                color = Color(0xFF141820),
                start = Offset(sx + handleW * 0.5f, size.height * 0.30f),
                end = Offset(sx + handleW * 0.5f, size.height * 0.70f),
                strokeWidth = 2.dp.toPx()
            )
            drawLine(
                color = Color(0xFF141820),
                start = Offset(rightHandleX + handleW * 0.5f, size.height * 0.30f),
                end = Offset(rightHandleX + handleW * 0.5f, size.height * 0.70f),
                strokeWidth = 2.dp.toPx()
            )

            // Playhead needle
            drawLine(
                color = Color.White,
                start = Offset(px, 0f),
                end = Offset(px, size.height),
                strokeWidth = 2.5.dp.toPx()
            )
        }
    }
}

@Composable
private fun CropCornerBracketsOverlay(
    cropRect: NormalizedCropRect,
    onCropChange: (NormalizedCropRect) -> Unit
) {
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(cropRect) {
                var activeCorner = 0 // 1=TL, 2=TR, 3=BL, 4=BR
                detectDragGestures(
                    onDragStart = { pos ->
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        val l = cropRect.left * w
                        val t = cropRect.top * h
                        val r = cropRect.right * w
                        val b = cropRect.bottom * h
                        val distTL = (pos - Offset(l, t)).getDistance()
                        val distTR = (pos - Offset(r, t)).getDistance()
                        val distBL = (pos - Offset(l, b)).getDistance()
                        val distBR = (pos - Offset(r, b)).getDistance()
                        val minD = minOf(distTL, distTR, distBL, distBR)
                        activeCorner = when (minD) {
                            distTL -> 1
                            distTR -> 2
                            distBL -> 3
                            else -> 4
                        }
                    },
                    onDrag = { change, drag ->
                        change.consume()
                        val dx = drag.x / size.width.toFloat().coerceAtLeast(1f)
                        val dy = drag.y / size.height.toFloat().coerceAtLeast(1f)
                        val next = when (activeCorner) {
                            1 -> cropRect.copy(left = cropRect.left + dx, top = cropRect.top + dy)
                            2 -> cropRect.copy(right = cropRect.right + dx, top = cropRect.top + dy)
                            3 -> cropRect.copy(left = cropRect.left + dx, bottom = cropRect.bottom + dy)
                            else -> cropRect.copy(right = cropRect.right + dx, bottom = cropRect.bottom + dy)
                        }.clamped(minSize = 0.20f)
                        onCropChange(next)
                    }
                )
            }
    ) {
        val l = cropRect.left * size.width
        val t = cropRect.top * size.height
        val r = cropRect.right * size.width
        val b = cropRect.bottom * size.height
        val mask = Color.Black.copy(alpha = 0.55f)
        drawRect(mask, Offset.Zero, Size(size.width, t))
        drawRect(mask, Offset(0f, b), Size(size.width, size.height - b))
        drawRect(mask, Offset(0f, t), Size(l, b - t))
        drawRect(mask, Offset(r, t), Size(size.width - r, b - t))

        // Rule of thirds subtle border
        drawRect(
            color = Color.White.copy(alpha = 0.7f),
            topLeft = Offset(l, t),
            size = Size(r - l, b - t),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
        )

        // Bold white L-corner brackets (100471.jpg)
        val arm = 22.dp.toPx()
        val strokeW = 3.5.dp.toPx()
        // TL
        drawLine(Color.White, Offset(l, t), Offset(l + arm, t), strokeW)
        drawLine(Color.White, Offset(l, t), Offset(l, t + arm), strokeW)
        // TR
        drawLine(Color.White, Offset(r, t), Offset(r - arm, t), strokeW)
        drawLine(Color.White, Offset(r, t), Offset(r, t + arm), strokeW)
        // BL
        drawLine(Color.White, Offset(l, b), Offset(l + arm, b), strokeW)
        drawLine(Color.White, Offset(l, b), Offset(l, b - arm), strokeW)
        // BR
        drawLine(Color.White, Offset(r, b), Offset(r - arm, b), strokeW)
        drawLine(Color.White, Offset(r, b), Offset(r, b - arm), strokeW)
    }
}

@Composable
private fun QuickFixSubPanel(
    state: VideoEditorState,
    accent: Color,
    onBack: () -> Unit,
    onToggleAutoTrim: () -> Unit,
    onToggleEnhance: () -> Unit,
    onToggleStabilize: () -> Unit
) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.cardFillBrush)
                .border(1.dp, colors.cardBorderBrush, RoundedCornerShape(14.dp))
        ) {
            Icon(Icons.Rounded.ArrowBackIosNew, contentDescription = "Back", tint = colors.textPrimary, modifier = Modifier.size(16.dp))
        }
        QuickFixOptionTile("Auto trim", Icons.Rounded.ContentCut, state.isAutoTrimApplied, accent, onToggleAutoTrim, Modifier.weight(1f))
        QuickFixOptionTile("Enhance", Icons.Rounded.AutoFixHigh, state.isEnhanced, accent, onToggleEnhance, Modifier.weight(1f))
        QuickFixOptionTile("Stabilize", Icons.Rounded.BlurOn, state.isStabilized, accent, onToggleStabilize, Modifier.weight(1f))
    }
}

@Composable
private fun QuickFixOptionTile(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) accent.copy(alpha = 0.16f) else colors.cardFill)
            .border(1.dp, if (selected) accent else colors.border, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp)
    ) {
        Icon(icon, contentDescription = label, tint = if (selected) accent else colors.textPrimary, modifier = Modifier.size(20.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = if (selected) accent else colors.textSecondary
            )
        )
    }
}

@Composable
private fun CropAndRotateSubPanel(
    subTab: CropSubTab,
    onSubTabChange: (CropSubTab) -> Unit,
    straightenDeg: Float,
    isMirrored: Boolean,
    aspectRatio: VideoCropAspectRatio,
    accent: Color,
    onMirrorToggle: () -> Unit,
    onRotate90: () -> Unit,
    onStraightenChange: (Float) -> Unit,
    onSelectAspect: (VideoCropAspectRatio) -> Unit,
    onCancel: () -> Unit,
    onApply: () -> Unit
) {
    val colors = LocalAppColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        when (subTab) {
            CropSubTab.ROTATE -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    IconButton(onClick = onMirrorToggle) {
                        Icon(
                            Icons.Rounded.Flip,
                            contentDescription = "Mirror horizontal",
                            tint = if (isMirrored) accent else colors.textPrimary
                        )
                    }
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "${straightenDeg.roundToInt()}°",
                            style = MaterialTheme.typography.labelSmall.copy(color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                        )
                        Slider(
                            value = straightenDeg,
                            onValueChange = onStraightenChange,
                            valueRange = -45f..45f,
                            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                        )
                    }
                    IconButton(onClick = onRotate90) {
                        Icon(Icons.Rounded.RotateRight, contentDescription = "Rotate 90", tint = colors.textPrimary)
                    }
                }
            }
            CropSubTab.ASPECT -> {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(VideoCropAspectRatio.entries, key = { it.name }) { preset ->
                        val active = preset == aspectRatio
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) accent.copy(alpha = 0.16f) else colors.cardFill)
                                .border(1.dp, if (active) accent else colors.border, RoundedCornerShape(12.dp))
                                .clickable { onSelectAspect(preset) }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 12.sp,
                                    color = if (active) accent else colors.textPrimary
                                )
                            )
                        }
                    }
                }
            }
        }

        // Bottom Cancel (X) / Tab Switcher Pill / Confirm (Check) Row (100471.jpg - 100473.jpg)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onCancel) {
                Icon(Icons.Rounded.Close, contentDescription = "Cancel crop", tint = colors.textPrimary)
            }
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.cardFillBrush)
                    .border(1.dp, colors.cardBorderBrush, CircleShape)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                CropSubTab.entries.forEach { tab ->
                    val sel = tab == subTab
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (sel) accent else Color.Transparent)
                            .clickable { onSubTabChange(tab) }
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (sel) Color.White else colors.textSecondary,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }
            }
            IconButton(onClick = onApply) {
                Icon(Icons.Rounded.Check, contentDescription = "Apply crop", tint = accent)
            }
        }
    }
}

@Composable
private fun AdjustSubPanel(
    params: VideoAdjustParams,
    selectedChannel: VideoAdjustChannel,
    accent: Color,
    onSelectChannel: (VideoAdjustChannel) -> Unit,
    onValueChange: (VideoAdjustChannel, Float) -> Unit,
    onCancel: () -> Unit,
    onApply: () -> Unit
) {
    val colors = LocalAppColors.current
    fun channelValue(ch: VideoAdjustChannel): Float = when (ch) {
        VideoAdjustChannel.BRIGHTNESS -> params.brightness
        VideoAdjustChannel.CONTRAST -> params.contrast
        VideoAdjustChannel.BRILLIANCE -> params.brilliance
        VideoAdjustChannel.WHITE_POINT -> params.whitePoint
        VideoAdjustChannel.BLACK_POINT -> params.blackPoint
        VideoAdjustChannel.HIGHLIGHTS -> params.highlights
        VideoAdjustChannel.SHADOWS -> params.shadows
        VideoAdjustChannel.SATURATION -> params.saturation
        VideoAdjustChannel.WARMTH -> params.warmth
        VideoAdjustChannel.TINT -> params.tint
        VideoAdjustChannel.SKIN_TONE -> params.skinTone
        VideoAdjustChannel.BLUE_TONE -> params.blueTone
        VideoAdjustChannel.VIGNETTE -> params.vignette
    }

    fun channelIcon(ch: VideoAdjustChannel): ImageVector = when (ch) {
        VideoAdjustChannel.BRIGHTNESS -> Icons.Rounded.WbSunny
        VideoAdjustChannel.CONTRAST -> Icons.Rounded.Tonality
        VideoAdjustChannel.BRILLIANCE -> Icons.Rounded.Flare
        VideoAdjustChannel.WHITE_POINT -> Icons.Rounded.Brightness6
        VideoAdjustChannel.BLACK_POINT -> Icons.Rounded.Exposure
        VideoAdjustChannel.HIGHLIGHTS -> Icons.Rounded.WbSunny
        VideoAdjustChannel.SHADOWS -> Icons.Rounded.Grain
        VideoAdjustChannel.SATURATION -> Icons.Rounded.Palette
        VideoAdjustChannel.WARMTH -> Icons.Rounded.Thermostat
        VideoAdjustChannel.TINT -> Icons.Rounded.WaterDrop
        VideoAdjustChannel.SKIN_TONE -> Icons.Rounded.Face
        VideoAdjustChannel.BLUE_TONE -> Icons.Rounded.WaterDrop
        VideoAdjustChannel.VIGNETTE -> Icons.Rounded.Vignette
    }

    val curVal = channelValue(selectedChannel)
    val scaledInt = (curVal * 100f).roundToInt()
    val formattedVal = if (scaledInt > 0) "+$scaledInt" else scaledInt.toString()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Precision -100..+100 Slider with double-tap to reset to 0 (100490.jpg)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(selectedChannel) {
                    detectTapGestures(onDoubleTap = { onValueChange(selectedChannel, 0f) })
                },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = selectedChannel.label,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.5.sp
                )
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (abs(curVal) >= 0.01f) accent.copy(alpha = 0.16f) else colors.surfaceElevated)
                    .pointerInput(selectedChannel) {
                        detectTapGestures(onDoubleTap = { onValueChange(selectedChannel, 0f) })
                    }
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            ) {
                Text(
                    text = formattedVal,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFeatureSettings = "tnum",
                        color = if (abs(curVal) >= 0.01f) accent else colors.textSecondary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp
                    )
                )
            }
        }

        Slider(
            value = curVal,
            onValueChange = { onValueChange(selectedChannel, it) },
            valueRange = if (selectedChannel == VideoAdjustChannel.VIGNETTE) 0f..1f else -1f..1f,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent
            )
        )

        // 56.dp x 52.dp rounded-square tiles with hairline dividers between tonal / color / vignette groups (100491.jpg & 100492.jpg)
        val channels = VideoAdjustChannel.entries
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Bottom,
            contentPadding = PaddingValues(horizontal = 2.dp)
        ) {
            items(channels.size, key = { channels[it].name }) { idx ->
                val ch = channels[idx]
                val sel = ch == selectedChannel
                val modified = abs(channelValue(ch)) >= 0.01f
                val needsLeadingDivider = idx > 0 && channels[idx - 1].groupIndex != ch.groupIndex

                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (needsLeadingDivider) {
                        Box(
                            modifier = Modifier
                                .padding(bottom = 12.dp)
                                .width(1.dp)
                                .height(28.dp)
                                .background(colors.border)
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.clickable { onSelectChannel(ch) }
                    ) {
                        Text(
                            text = ch.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (sel) accent else colors.textSecondary
                            ),
                            maxLines = 1
                        )
                        Box(
                            modifier = Modifier
                                .size(width = 56.dp, height = 52.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (sel) accent.copy(alpha = 0.16f) else colors.cardFill)
                                .border(
                                    width = if (sel) 1.5.dp else 1.dp,
                                    color = if (sel) accent else colors.border,
                                    shape = RoundedCornerShape(14.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = channelIcon(ch),
                                contentDescription = ch.label,
                                tint = if (sel) accent else colors.textPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                            if (modified) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(5.dp)
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(accent)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom Cancel (X) / Centered "Adjust" / Confirm (Check) Row (100490.jpg)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onCancel,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(colors.cardFill)
                    .border(1.dp, colors.border, CircleShape)
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Cancel adjust", tint = colors.textPrimary, modifier = Modifier.size(18.dp))
            }
            Text(
                text = "Adjust",
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
            )
            IconButton(
                onClick = onApply,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(accent)
            ) {
                Icon(Icons.Rounded.Check, contentDescription = "Apply adjust", tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun MotionCameraGridSubPanel(
    selected: VideoMotionPreset,
    accent: Color,
    onSelect: (VideoMotionPreset) -> Unit,
    onCancel: () -> Unit,
    onApply: () -> Unit
) {
    val colors = LocalAppColors.current
    val animTransition = rememberInfiniteTransition(label = "motionCardAnim")
    val phase01 by animTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Restart),
        label = "motionPhase01"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Top Header: Cancel (X) / Centered "Motion" / Apply (Check) (100493.jpg & 100494.jpg)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onCancel,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(colors.cardFill)
                    .border(1.dp, colors.border, CircleShape)
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Cancel motion", tint = colors.textPrimary, modifier = Modifier.size(18.dp))
            }
            Text(
                text = "Motion",
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
            )
            IconButton(
                onClick = onApply,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(accent)
            ) {
                Icon(Icons.Rounded.Check, contentDescription = "Apply motion", tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }

        // 4-Column Camera Motion Animation Grid (100493.jpg & 100494.jpg)
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            modifier = Modifier
                .fillMaxWidth()
                .height(198.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            gridItems(VideoMotionPreset.entries, key = { it.name }) { preset ->
                val sel = preset == selected
                val sample = if (sel) VideoEditorState.evaluateMotionTransform(preset, phase01) else VideoEditorState.evaluateMotionTransform(preset, 0.55f)
                val icon: ImageVector = when (preset) {
                    VideoMotionPreset.NONE -> Icons.Rounded.Close
                    VideoMotionPreset.ZOOM_OUT -> Icons.Rounded.ZoomOut
                    VideoMotionPreset.ZOOM_IN -> Icons.Rounded.ZoomIn
                    VideoMotionPreset.PAN_LEFT -> Icons.Rounded.ArrowBackIosNew
                    VideoMotionPreset.PAN_AND_ZOOM -> Icons.Rounded.SlowMotionVideo
                    VideoMotionPreset.PAN_RIGHT -> Icons.Rounded.PlayArrow
                    VideoMotionPreset.BOUNCE_IN -> Icons.Rounded.Flare
                    VideoMotionPreset.STRETCH_IN -> Icons.Rounded.BlurOn
                    VideoMotionPreset.SHAKE -> Icons.Rounded.Vibration
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.clickable { onSelect(preset) }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (sel) accent.copy(alpha = 0.18f) else colors.cardFill)
                            .border(
                                width = if (sel) 2.dp else 1.dp,
                                color = if (sel) accent else colors.border,
                                shape = RoundedCornerShape(14.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .graphicsLayer {
                                    scaleX = sample.scaleX.coerceIn(0.8f, 1.35f)
                                    scaleY = sample.scaleY.coerceIn(0.8f, 1.35f)
                                    translationX = sample.translateXFraction * 60f
                                    translationY = sample.translateYFraction * 60f
                                }
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (sel) accent.copy(alpha = 0.25f) else colors.surfaceElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = preset.label,
                                tint = if (sel) accent else colors.textPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Text(
                        text = preset.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.5.sp,
                            fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (sel) accent else colors.textSecondary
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
private fun DualFiltersAndEffectsSubPanel(
    activeTab: FiltersEffectsSubTab,
    onSelectTab: (FiltersEffectsSubTab) -> Unit,
    selectedFilter: VideoFilterPreset,
    selectedEffect: VideoEffectPreset,
    previewFrameBitmap: Bitmap?,
    adjustParams: VideoAdjustParams,
    isEnhanced: Boolean,
    accent: Color,
    onSelectFilter: (VideoFilterPreset) -> Unit,
    onSelectEffect: (VideoEffectPreset) -> Unit,
    onCancel: () -> Unit,
    onApply: () -> Unit
) {
    val colors = LocalAppColors.current
    val allFilters = VideoFilterPreset.entries
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        when (activeTab) {
            FiltersEffectsSubTab.FILTERS -> {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(allFilters.size, key = { allFilters[it].name }) { idx ->
                        val preset = allFilters[idx]
                        val showDivider = idx > 0 && preset.isMonochrome && !allFilters[idx - 1].isMonochrome
                        val sel = preset == selectedFilter
                        val lutFloat = remember(preset, adjustParams, isEnhanced) {
                            VideoEditorState.buildComposeColorMatrix(
                                adjust = adjustParams,
                                filter = preset,
                                isEnhanced = isEnhanced
                            )
                        }
                        val colorFilter = remember(lutFloat) {
                            ColorFilter.colorMatrix(ComposeColorMatrix(lutFloat))
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (showDivider) {
                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .height(54.dp)
                                        .padding(bottom = 12.dp)
                                        .background(colors.border)
                                )
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.clickable { onSelectFilter(preset) }
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .border(
                                            width = if (sel) 2.dp else 1.dp,
                                            color = if (sel) Color.White else colors.border,
                                            shape = RoundedCornerShape(14.dp)
                                        )
                                        .background(colors.cardFill),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (previewFrameBitmap != null) {
                                        Image(
                                            bitmap = previewFrameBitmap.asImageBitmap(),
                                            contentDescription = preset.label,
                                            contentScale = ContentScale.Crop,
                                            colorFilter = colorFilter,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(if (preset.isMonochrome) Color.Gray.copy(alpha = 0.35f) else accent.copy(alpha = 0.25f))
                                        )
                                    }
                                }
                                Text(
                                    text = preset.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (sel) accent else colors.textSecondary
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            FiltersEffectsSubTab.EFFECTS -> {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(horizontal = 2.dp)
                ) {
                    items(VideoEffectPreset.entries, key = { it.name }) { preset ->
                        val sel = preset == selectedEffect
                        val effectLut = remember(preset, adjustParams, isEnhanced) {
                            VideoEditorState.buildComposeColorMatrix(
                                adjust = adjustParams,
                                filter = VideoFilterPreset.NONE,
                                isEnhanced = isEnhanced,
                                effect = preset
                            )
                        }
                        val colorFilter = remember(effectLut) {
                            ColorFilter.colorMatrix(ComposeColorMatrix(effectLut))
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.clickable { onSelectEffect(preset) }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .border(
                                        width = if (sel) 2.dp else 1.dp,
                                        color = if (sel) Color.White else colors.border,
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    .background(colors.cardFill),
                                contentAlignment = Alignment.Center
                            ) {
                                if (previewFrameBitmap != null) {
                                    Image(
                                        bitmap = previewFrameBitmap.asImageBitmap(),
                                        contentDescription = preset.label,
                                        contentScale = ContentScale.Crop,
                                        colorFilter = colorFilter,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(accent.copy(alpha = 0.22f))
                                    )
                                }
                                if (preset != VideoEffectPreset.NONE) {
                                    VideoEffectLiveOverlay(
                                        effect = preset,
                                        modifier = Modifier.fillMaxSize(),
                                        compactTile = true
                                    )
                                }
                            }
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (sel) accent else colors.textSecondary
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Bottom Row: Cancel (X) / 2-Tab Segmented Pill (Overlapping Circles vs Sparkle Star) / Apply (Check) (100495.jpg)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onCancel,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(colors.cardFill)
                    .border(1.dp, colors.border, CircleShape)
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Cancel filters", tint = colors.textPrimary, modifier = Modifier.size(18.dp))
            }

            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.cardFill)
                    .border(1.dp, colors.border, CircleShape)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Overlapping Circles Icon for Color Filters (100495.jpg)
                val filterTabSel = activeTab == FiltersEffectsSubTab.FILTERS
                Box(
                    modifier = Modifier
                        .size(width = 48.dp, height = 34.dp)
                        .clip(CircleShape)
                        .background(if (filterTabSel) accent else Color.Transparent)
                        .clickable { onSelectTab(FiltersEffectsSubTab.FILTERS) },
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(20.dp)) {
                        val iconTint = if (filterTabSel) Color.White else colors.textSecondary
                        drawCircle(
                            color = iconTint,
                            radius = size.minDimension * 0.28f,
                            center = Offset(size.width * 0.36f, size.height * 0.50f),
                            style = Stroke(width = 1.8.dp.toPx())
                        )
                        drawCircle(
                            color = iconTint,
                            radius = size.minDimension * 0.28f,
                            center = Offset(size.width * 0.64f, size.height * 0.50f),
                            style = Stroke(width = 1.8.dp.toPx())
                        )
                    }
                }

                // Sparkle Star Icon for Visual Effects (100495.jpg)
                val effectTabSel = activeTab == FiltersEffectsSubTab.EFFECTS
                Box(
                    modifier = Modifier
                        .size(width = 48.dp, height = 34.dp)
                        .clip(CircleShape)
                        .background(if (effectTabSel) accent else Color.Transparent)
                        .clickable { onSelectTab(FiltersEffectsSubTab.EFFECTS) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = "Visual effects",
                        tint = if (effectTabSel) Color.White else colors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            IconButton(
                onClick = onApply,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(accent)
            ) {
                Icon(Icons.Rounded.Check, contentDescription = "Apply filters", tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun SpeedSubPanel(
    speed: Float,
    accent: Color,
    onSelectSpeed: (Float) -> Unit,
    onCancel: () -> Unit,
    onApply: () -> Unit
) {
    val colors = LocalAppColors.current
    val tiers = VideoEditorState.speedPresetTiers
    val selectedIndex = tiers.indexOfFirst { abs(it.second - speed) < 0.05f }.coerceAtLeast(2)
    val frac = (selectedIndex.toFloat() / (tiers.size - 1).coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Subtle scrubbing progress line above speed tiers (100508.jpg)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
        ) {
            val cy = size.height / 2f
            drawLine(
                color = colors.border,
                start = Offset(12.dp.toPx(), cy),
                end = Offset(size.width - 12.dp.toPx(), cy),
                strokeWidth = 2.dp.toPx()
            )
            val activeX = 12.dp.toPx() + (size.width - 24.dp.toPx()) * frac
            drawLine(
                color = accent,
                start = Offset(12.dp.toPx(), cy),
                end = Offset(activeX, cy),
                strokeWidth = 2.5.dp.toPx()
            )
            drawCircle(color = accent, radius = 4.5.dp.toPx(), center = Offset(activeX, cy))
        }

        // 5 equal-width rounded preset pills: ¼X, ½X, ✓ 1X, 2X, 4X (100508.jpg)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            tiers.forEach { tier ->
                val sel = abs(speed - tier.second) < 0.05f
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (sel) accent else colors.cardFill)
                        .border(1.dp, if (sel) accent else colors.border, RoundedCornerShape(14.dp))
                        .clickable { onSelectSpeed(tier.second) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (sel) "✓ ${tier.first}" else tier.first,
                        color = if (sel) Color.White else colors.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }

        // Bottom X / Speed / Check Row (100508.jpg)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onCancel,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(colors.cardFill)
                    .border(1.dp, colors.border, CircleShape)
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Cancel speed", tint = colors.textPrimary, modifier = Modifier.size(18.dp))
            }
            Text(
                text = "Speed",
                style = MaterialTheme.typography.titleSmall.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            )
            IconButton(
                onClick = onApply,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(accent)
            ) {
                Icon(Icons.Rounded.Check, contentDescription = "Apply speed", tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun VolumeSubPanel(
    volume: Float,
    isMuted: Boolean,
    hasMusic: Boolean,
    musicVolume: Float,
    accent: Color,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onMusicVolumeChange: (Float) -> Unit,
    onCancel: () -> Unit,
    onApply: () -> Unit
) {
    val colors = LocalAppColors.current
    val shownPct = if (isMuted) 0 else (volume * 100f).roundToInt()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Wide horizontal slider (0%..200%) with leading speaker icon & trailing 44.dp circular Mute toggle (100507.jpg)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = "Original audio",
                tint = colors.textSecondary,
                modifier = Modifier.size(20.dp)
            )
            Slider(
                value = if (isMuted) 0f else volume,
                onValueChange = onVolumeChange,
                valueRange = 0f..2f,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "$shownPct%",
                color = colors.textSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium
            )
            IconButton(
                onClick = onToggleMute,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(if (isMuted) Color(0xFFEF4444).copy(alpha = 0.18f) else colors.cardFill)
                    .border(
                        1.dp,
                        if (isMuted) Color(0xFFEF4444) else colors.border,
                        CircleShape
                    )
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.VolumeOff,
                    contentDescription = if (isMuted) "Unmute" else "Mute",
                    tint = if (isMuted) Color(0xFFEF4444) else colors.textPrimary,
                    modifier = Modifier.size(19.dp)
                )
            }
        }

        if (hasMusic) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = "Background music volume",
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
                Slider(
                    value = musicVolume,
                    onValueChange = onMusicVolumeChange,
                    valueRange = 0f..1.5f,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${(musicVolume * 100).roundToInt()}%",
                    color = colors.textSecondary,
                    fontSize = 11.5.sp
                )
            }
        }

        // Bottom X / Volume / Check Row (100507.jpg)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onCancel,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(colors.cardFill)
                    .border(1.dp, colors.border, CircleShape)
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Cancel volume", tint = colors.textPrimary, modifier = Modifier.size(18.dp))
            }
            Text(
                text = "Volume",
                style = MaterialTheme.typography.titleSmall.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            )
            IconButton(
                onClick = onApply,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(accent)
            ) {
                Icon(Icons.Rounded.Check, contentDescription = "Apply volume", tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun DottedSecondScrubbingRuler(
    durationMs: Long,
    currentPosMs: Long,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val safeDur = durationMs.coerceAtLeast(1_000L)
    val ticks = remember(safeDur) { VideoEditorState.computeRulerTickMs(safeDur) }
    val activeLabel = VideoEditorState.formatClockShort(currentPosMs)
    val playFrac = (currentPosMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)

    BoxWithConstraints(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(colors.cardFill.copy(alpha = 0.88f))
            .border(1.dp, colors.border, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        val trackW = maxWidth
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(modifier = Modifier.fillMaxWidth()) {
                val pillWidth = 44.dp
                val xOffset = ((trackW - pillWidth).coerceAtLeast(0.dp)) * playFrac
                Box(
                    modifier = Modifier
                        .offset(x = xOffset)
                        .width(pillWidth)
                        .clip(CircleShape)
                        .background(colors.textPrimary)
                        .padding(vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = activeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFeatureSettings = "tnum",
                            fontWeight = FontWeight.SemiBold,
                            color = colors.background,
                            fontSize = 11.sp
                        ),
                        maxLines = 1
                    )
                }
            }
            Spacer(modifier = Modifier.height(3.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                ticks.forEachIndexed { idx, tickMs ->
                    Text(
                        text = VideoEditorState.formatClockShort(tickMs),
                        color = colors.textSecondary,
                        fontSize = 10.sp,
                        maxLines = 1
                    )
                    if (idx < ticks.lastIndex) {
                        Text(
                            text = "• • •",
                            color = colors.textSecondary.copy(alpha = 0.6f),
                            fontSize = 9.sp,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoEffectLiveOverlay(
    effect: VideoEffectPreset,
    modifier: Modifier = Modifier,
    compactTile: Boolean = false
) {
    Canvas(modifier = modifier) {
        val strokeScale = if (compactTile) 0.45f else 1f
        when (effect) {
            VideoEffectPreset.DUST_MIX -> {
                val count = if (compactTile) 16 else 48
                repeat(count) { i ->
                    val x = ((i * 73 + 19) % 100) / 100f * size.width
                    val y = ((i * 41 + 7) % 100) / 100f * size.height
                    drawCircle(
                        color = Color(0xFFFFF6DC).copy(alpha = 0.48f),
                        radius = (1.5f + (i % 3) * 0.7f) * strokeScale.coerceAtLeast(0.7f),
                        center = Offset(x, y)
                    )
                }
            }
            VideoEffectPreset.PAPER_TEAR -> {
                val strip = size.minDimension * 0.065f
                drawRect(Color(0xFFF3EFE6).copy(alpha = 0.85f), Offset.Zero, Size(size.width, strip))
                drawRect(Color(0xFFF3EFE6).copy(alpha = 0.85f), Offset(0f, size.height - strip), Size(size.width, strip))
            }
            VideoEffectPreset.LIGHT_LEAK -> {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFFF8A2B).copy(alpha = 0.48f),
                            Color(0xFFFF5277).copy(alpha = 0.18f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.85f, size.height * 0.18f),
                        radius = size.minDimension * 0.85f
                    )
                )
            }
            VideoEffectPreset.CHROMATIC -> {
                val sw = (3.5.dp.toPx() * strokeScale).coerceAtLeast(1.5f)
                drawRect(Color(0xFFFF3B5C).copy(alpha = 0.45f), Offset(2f, 2f), Size(size.width - 4f, size.height - 4f), style = Stroke(width = sw))
                drawRect(Color(0xFF38BDF8).copy(alpha = 0.45f), Offset(0f, 0f), Size(size.width - 2f, size.height - 2f), style = Stroke(width = sw))
            }
            VideoEffectPreset.FRAMED -> {
                val bw = size.minDimension * 0.055f
                drawRect(Color(0xFFF5F5F5).copy(alpha = 0.9f), Offset(bw / 2f, bw / 2f), Size(size.width - bw, size.height - bw), style = Stroke(width = bw))
            }
            VideoEffectPreset.LAYOUTS -> {
                val sw = (2.dp.toPx() * strokeScale).coerceAtLeast(1.2f)
                drawLine(Color.White.copy(alpha = 0.85f), Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), strokeWidth = sw)
                drawLine(Color.White.copy(alpha = 0.85f), Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), strokeWidth = sw)
                drawRect(Color.White.copy(alpha = 0.85f), Offset.Zero, size, style = Stroke(width = sw))
            }
            VideoEffectPreset.LOMO -> {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.28f),
                            Color.Black.copy(alpha = 0.72f)
                        ),
                        center = Offset(size.width / 2f, size.height / 2f),
                        radius = size.maxDimension * 0.72f
                    )
                )
            }
            VideoEffectPreset.BW_FILM,
            VideoEffectPreset.POSTER,
            VideoEffectPreset.NONE -> Unit
        }
    }
}
