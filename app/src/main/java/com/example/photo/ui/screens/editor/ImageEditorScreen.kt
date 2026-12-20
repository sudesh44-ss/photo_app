package com.example.photo.ui.screens.editor

import android.app.Activity
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.Brightness6
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material.icons.outlined.Deblur
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Exposure
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.FilterBAndW
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Flare
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.Gradient
import androidx.compose.material.icons.outlined.Grain
import androidx.compose.material.icons.outlined.Healing
import androidx.compose.material.icons.outlined.Highlight
import androidx.compose.material.icons.outlined.InvertColors
import androidx.compose.material.icons.outlined.OpenWith
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PhotoFilter
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Rotate90DegreesCcw
import androidx.compose.material.icons.outlined.Rotate90DegreesCw
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.Tonality
import androidx.compose.material.icons.outlined.Transform
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Vignette
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.editor.AskCommandInterpreter
import com.example.photo.engine.editor.AutoEnhancePreset
import com.example.photo.engine.editor.BeautyParams
import com.example.photo.engine.editor.BokehParams
import com.example.photo.engine.editor.CropAspectRatio
import com.example.photo.engine.editor.CropHandle
import com.example.photo.engine.editor.CropRectNorm
import com.example.photo.engine.editor.DoodleBrushStyle
import com.example.photo.engine.editor.DoodleMarkSubTab
import com.example.photo.engine.editor.DoodleStroke
import com.example.photo.engine.editor.EditorState
import com.example.photo.engine.editor.EditorStroke
import com.example.photo.engine.editor.LightEffectPreset
import com.example.photo.engine.editor.MagicEraserProcessor
import com.example.photo.engine.editor.MarkShapeAnnotation
import com.example.photo.engine.editor.MarkShapeType
import com.example.photo.engine.editor.MosaicBrushStyle
import com.example.photo.engine.editor.MosaicStroke
import com.example.photo.engine.editor.PhotoTextFont
import com.example.photo.engine.editor.RotationGestureMath
import com.example.photo.engine.editor.TextBubbleStyle
import com.example.photo.engine.editor.EditorTab
import com.example.photo.engine.editor.EditorTextAnnotation
import com.example.photo.engine.editor.EditorToolId
import com.example.photo.engine.editor.FilterPreset
import com.example.photo.engine.editor.FramingTransformController
import com.example.photo.engine.editor.HorizonAndPerspectiveEngine
import com.example.photo.engine.editor.ImageEditorPipeline
import com.example.photo.engine.editor.MovePatchOp
import com.example.photo.engine.editor.NormalizedPoint
import com.example.photo.engine.editor.PerspectiveAdjustMode
import com.example.photo.engine.editor.PerspectiveQuad
import com.example.photo.engine.editor.SkyStylePreset
import com.example.photo.engine.editor.StrokeMode
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.components.ConfirmationDialog
import com.example.photo.ui.theme.LocalAppColors
import androidx.compose.ui.draw.clipToBounds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private enum class PerspectiveCorner { TL, TR, BR, BL }

@Composable
fun ImageEditorScreen(
    item: ScreenshotItem?,
    isResolvingItem: Boolean = false,
    onBackClick: () -> Unit,
    onSavedCopy: (Uri) -> Unit,
    onOverwroteOriginal: (Uri) -> Unit = onSavedCopy,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val appColors = LocalAppColors.current

    if (item == null) {
        Box(
            modifier = modifier.fillMaxSize().background(appColors.background),
            contentAlignment = Alignment.Center
        ) {
            if (isResolvingItem) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(color = appColors.textPrimary)
                    Text("Loading photo...", color = appColors.textSecondary, fontSize = 13.sp)
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Image not found", color = appColors.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    OutlinedButton(onClick = onBackClick) {
                        Text("Go Back", color = appColors.textPrimary)
                    }
                }
            }
        }
        return
    }

    // Undo / Redo non-destructive history
    var editorState by remember(item.id) { mutableStateOf(EditorState()) }
    val undoStack = remember(item.id) { mutableStateListOf<EditorState>() }
    val redoStack = remember(item.id) { mutableStateListOf<EditorState>() }

    fun pushState(next: EditorState, recordUndo: Boolean = true) {
        if (next == editorState) return
        if (recordUndo) {
            undoStack.add(editorState)
            if (undoStack.size > 40) undoStack.removeAt(0)
            redoStack.clear()
        }
        editorState = next
    }

    fun performUndo() {
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.add(editorState)
        editorState = prev
    }

    fun performRedo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.add(editorState)
        editorState = next
    }

    // Navigation & active tool states
    val appPrefs = remember { com.example.photo.data.AppPreferences(context) }
    var activeTab by remember { mutableStateOf(EditorTab.AUTO) }
    var activeTool by remember { mutableStateOf<EditorToolId?>(EditorToolId.AUTO_ENHANCE) }
    var isComparingOriginal by remember { mutableStateOf(false) }
    var beautySnapshotBeforeEdit by remember { mutableStateOf<BeautyParams?>(null) }
    var bokehSnapshotBeforeEdit by remember { mutableStateOf<BokehParams?>(null) }
    var lightEffectSnapshotBeforeEdit by remember { mutableStateOf<Pair<LightEffectPreset, Float>?>(null) }
    var mosaicSnapshotBeforeEdit by remember { mutableStateOf<List<MosaicStroke>?>(null) }
    val mosaicStrokeRedoStack = remember { mutableStateListOf<MosaicStroke>() }
    var selectedMosaicStyle by remember { mutableStateOf(MosaicBrushStyle.GAUSSIAN_BLUR) }
    var mosaicBrushWidthNorm by remember { mutableFloatStateOf(0.06f) }
    var isMosaicEraserMode by remember { mutableStateOf(false) }

    // Doodle & Mark state (100539.jpg, 100540.jpg)
    var doodleSnapshotBeforeEdit by remember { mutableStateOf<Pair<List<DoodleStroke>, List<MarkShapeAnnotation>>?>(null) }
    val doodleRedoStack = remember { mutableStateListOf<DoodleStroke>() }
    var doodleSubTab by remember { mutableStateOf(DoodleMarkSubTab.DOODLE) }
    var activeDoodleBrush by remember { mutableStateOf(DoodleBrushStyle.SOLID_PEN) }
    var activeMarkShapeType by remember { mutableStateOf(MarkShapeType.ARROW) }
    var activeDoodleColorArgb by remember { mutableIntStateOf(0xFFEF4444.toInt()) }
    var doodleBrushWidthNorm by remember { mutableFloatStateOf(0.022f) }
    var isDoodleEraserMode by remember { mutableStateOf(false) }
    var customTextBrushPhrase by remember { mutableStateOf("Glimpse") }
    var showCustomTextBrushDialog by remember { mutableStateOf(false) }
    var selectedMarkId by remember(item.id) { mutableStateOf<Long?>(null) }

    var isEyedropperActive by remember { mutableStateOf(false) }
    var editingTextAnnotationId by remember { mutableStateOf<Long?>(null) }
    var hasSeenBokehPinchHint by remember { mutableStateOf(appPrefs.hasSeenBokehPinchHint()) }
    var showDiscardDialog by remember { mutableStateOf(false) }
    var showAskSheet by remember { mutableStateOf(false) }
    var showToolSearchSheet by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var showSaveMenu by remember { mutableStateOf(false) }
    var askStatusBanner by remember { mutableStateOf<String?>(null) }
    var selectedTextId by remember(item.id) { mutableStateOf<Long?>(null) }

    // Markup / Action brush controls
    var brushSizeLevel by remember { mutableIntStateOf(1) } // 0 = S, 1 = M, 2 = L
    var selectedMarkupColor by remember { mutableIntStateOf(0xFFEF4444.toInt()) }
    var redactPixelateMode by remember { mutableStateOf(false) }
    var pendingErasePoints by remember { mutableStateOf<List<NormalizedPoint>>(emptyList()) }
    var pendingEraseMaskAll by remember { mutableStateOf<List<EditorStroke>>(emptyList()) }
    var magicEraserBrushDp by remember { mutableFloatStateOf(MagicEraserProcessor.DEFAULT_BRUSH_DP) }
    var showUnblurSplitModal by remember { mutableStateOf(false) }
    var showAddTextDialog by remember { mutableStateOf(false) }
    var newTextDraft by remember { mutableStateOf("") }
    var showWatermarkDialog by remember { mutableStateOf(false) }
    var isApplyingWatermark by remember { mutableStateOf(false) }
    var showWatermarkRemoverSheet by remember { mutableStateOf(false) }
    var showAllFilesOverwritePrompt by remember { mutableStateOf(false) }

    // Move selection draft box & drag offset
    var moveSourceRect by remember { mutableStateOf(CropRectNorm(0.32f, 0.32f, 0.68f, 0.68f)) }
    var moveDestCenter by remember { mutableStateOf(NormalizedPoint(0.5f, 0.5f)) }

    // Preview bitmaps & ML subject analysis
    var sourcePreview by remember(item.id) { mutableStateOf<Bitmap?>(null) }
    var interactiveProxySource by remember(item.id) { mutableStateOf<Bitmap?>(null) }
    var renderedPreview by remember(item.id) { mutableStateOf<Bitmap?>(null) }
    var renderedStateSnapshot by remember(item.id) { mutableStateOf(EditorState()) }
    var lastRenderedAppliedGeometry by remember(item.id) { mutableStateOf(true) }
    var lastRenderedAppliedCropRect by remember(item.id) { mutableStateOf(true) }
    var isBokehScrubbing by remember { mutableStateOf(false) }
    var isRulerScrubbing by remember { mutableStateOf(false) }
    var doodleZoomScale by remember(item.id) { mutableFloatStateOf(1f) }
    var doodlePanOffset by remember(item.id) { mutableStateOf(Offset.Zero) }
    var isCanvasTwisting by remember(item.id) { mutableStateOf(false) }
    var perspectiveAdjustMode by remember(item.id) { mutableStateOf(PerspectiveAdjustMode.FOUR_CORNER_PINS) }
    var miniFilterThumb by remember(item.id) { mutableStateOf<Bitmap?>(null) }
    var subjectAnalysis by remember(item.id) { mutableStateOf<ImageEditorPipeline.SubjectAnalysis?>(null) }
    var isRenderingPreview by remember { mutableStateOf(false) }
    var hasDecodeFailed by remember(item.id) { mutableStateOf(false) }
    val renderSignalChannel = remember(item.id) { kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED) }

    val overwritePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            scope.launch {
                isSaving = true
                val retryRes = ImageEditorPipeline.overwriteOriginalImageInGallery(
                    context = context,
                    sourceUri = item.uri,
                    sourcePath = item.filePath,
                    state = editorState,
                    subjectAnalysis = subjectAnalysis,
                    baseFileName = item.filename,
                    imageId = item.id
                )
                isSaving = false
                when (retryRes) {
                    is ImageEditorPipeline.OverwriteOriginalResult.Success -> {
                        Toast.makeText(context, "Updated original photo", Toast.LENGTH_SHORT).show()
                        onOverwroteOriginal(retryRes.uri)
                    }
                    is ImageEditorPipeline.OverwriteOriginalResult.Error -> {
                        Toast.makeText(context, retryRes.message, Toast.LENGTH_SHORT).show()
                    }
                    is ImageEditorPipeline.OverwriteOriginalResult.RequiresWritePermission -> {
                        Toast.makeText(context, "Write permission not granted", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    val executeOverwriteOriginal: () -> Unit = {
        scope.launch {
            isSaving = true
            when (
                val overwriteRes = ImageEditorPipeline.overwriteOriginalImageInGallery(
                    context = context,
                    sourceUri = item.uri,
                    sourcePath = item.filePath,
                    state = editorState,
                    subjectAnalysis = subjectAnalysis,
                    baseFileName = item.filename,
                    imageId = item.id
                )
            ) {
                is ImageEditorPipeline.OverwriteOriginalResult.Success -> {
                    isSaving = false
                    Toast.makeText(context, "Updated original photo", Toast.LENGTH_SHORT).show()
                    onOverwroteOriginal(overwriteRes.uri)
                }
                is ImageEditorPipeline.OverwriteOriginalResult.RequiresWritePermission -> {
                    isSaving = false
                    overwritePermissionLauncher.launch(
                        IntentSenderRequest.Builder(overwriteRes.intentSender).build()
                    )
                }
                is ImageEditorPipeline.OverwriteOriginalResult.Error -> {
                    isSaving = false
                    Toast.makeText(context, overwriteRes.message, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val allFilesAccessOverwriteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        executeOverwriteOriginal()
    }

    val isEditingPerspectivePins = activeTab == EditorTab.CROP &&
        activeTool == EditorToolId.CROP_PERSPECTIVE &&
        perspectiveAdjustMode == PerspectiveAdjustMode.FOUR_CORNER_PINS
    val isInCropTab = activeTab == EditorTab.CROP

    LaunchedEffect(item.id) {
        hasDecodeFailed = false
        val decoded = withContext(Dispatchers.IO) {
            ImageEditorPipeline.decodeBoundedBitmap(
                context = context,
                uri = item.uri,
                filePath = item.filePath,
                maxDimension = ImageEditorPipeline.PREVIEW_MAX_DIM,
                imageId = item.id
            )
        }
        sourcePreview = decoded
        renderedPreview = decoded
        if (decoded != null) {
            val aspect = decoded.width.toFloat() / max(1, decoded.height).toFloat()
            val proxyMax = 640
            val (proxyW, proxyH) = if (max(decoded.width, decoded.height) <= proxyMax) {
                decoded.width to decoded.height
            } else if (aspect >= 1f) {
                proxyMax to (proxyMax / aspect).roundToInt().coerceAtLeast(120)
            } else {
                (proxyMax * aspect).roundToInt().coerceAtLeast(120) to proxyMax
            }
            interactiveProxySource = Bitmap.createScaledBitmap(decoded, proxyW, proxyH, true)
            val thumbW = if (aspect >= 1f) 96 else (96 * aspect).roundToInt().coerceAtLeast(48)
            val thumbH = if (aspect >= 1f) (96 / aspect).roundToInt().coerceAtLeast(48) else 96
            miniFilterThumb = Bitmap.createScaledBitmap(decoded, thumbW, thumbH, true)
            subjectAnalysis = withContext(Dispatchers.Default) {
                ImageEditorPipeline.analyzeSubject(decoded)
            }
        } else {
            hasDecodeFailed = true
        }
    }

    DisposableEffect(item.id) {
        onDispose {
            renderSignalChannel.close()
            val src = sourcePreview
            val prx = interactiveProxySource
            val rnd = renderedPreview
            val thm = miniFilterThumb
            if (rnd != null && rnd !== src && rnd !== prx && !rnd.isRecycled) rnd.recycle()
            if (prx != null && prx !== src && !prx.isRecycled) prx.recycle()
            if (thm != null && !thm.isRecycled) thm.recycle()
            if (src != null && !src.isRecycled) src.recycle()
        }
    }

    // Emit immediate dirty signals whenever state, tab, perspective pins, or drag scrub state changes (never cancels mid-drag!)
    LaunchedEffect(sourcePreview, subjectAnalysis) {
        snapshotFlow {
            Triple(editorState, activeTab, isEditingPerspectivePins) to isRulerScrubbing
        }.collect {
            renderSignalChannel.trySend(Unit)
        }
    }

    // Non-cancelling conflated render worker: true 60-120fps 640px proxy feedback while dragging + instant 1600px settle on release
    LaunchedEffect(sourcePreview, subjectAnalysis) {
        val fullSrc = sourcePreview ?: return@LaunchedEffect
        for (signal in renderSignalChannel) {
            val stateSnapshot = editorState
            val tabSnapshot = activeTab
            val pinsMode = isEditingPerspectivePins
            val applyGeom = !pinsMode
            val applyCrop = tabSnapshot != EditorTab.CROP
            val applyBokehPass = tabSnapshot != EditorTab.BOKEH
            val applyMosaicPass = tabSnapshot != EditorTab.MOSAIC
            val applyDoodleMarksPass = tabSnapshot != EditorTab.DOODLE
            val scrubbingNow = isRulerScrubbing

            val fastSrc = interactiveProxySource
            val chosenSrc = if (scrubbingNow && fastSrc != null && !fastSrc.isRecycled) fastSrc else fullSrc
            val nextBitmap = withContext(Dispatchers.Default) {
                ImageEditorPipeline.renderEditedBitmap(
                    source = chosenSrc,
                    state = stateSnapshot,
                    subjectAnalysis = subjectAnalysis,
                    applyGeometryAndCrop = applyGeom,
                    applyCropRect = applyCrop,
                    applyPerspectivePins = !pinsMode,
                    applyBokeh = applyBokehPass,
                    applyMosaic = applyMosaicPass,
                    applyDoodleAndMarks = applyDoodleMarksPass
                )
            }
            val prevRendered = renderedPreview
            Snapshot.withMutableSnapshot {
                renderedPreview = nextBitmap
                renderedStateSnapshot = stateSnapshot
                lastRenderedAppliedGeometry = applyGeom
                lastRenderedAppliedCropRect = applyCrop
            }
            if (prevRendered != null && prevRendered !== fullSrc && prevRendered !== fastSrc && prevRendered !== nextBitmap && !prevRendered.isRecycled) {
                prevRendered.recycle()
            }
        }
    }

    BackHandler(enabled = true) {
        when {
            showToolSearchSheet -> showToolSearchSheet = false
            showAskSheet -> showAskSheet = false
            showAddTextDialog -> showAddTextDialog = false
            editorState.isModified -> showDiscardDialog = true
            else -> onBackClick()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(appColors.background)
    ) {
        // 1. TOP ACTION BAR (Back, Undo, Redo | Compare, Save)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = {
                        if (editorState.isModified) showDiscardDialog = true else onBackClick()
                    },
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(appColors.cardFill)
                        .border(1.dp, appColors.border, CircleShape)
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close Editor", tint = appColors.textPrimary, modifier = Modifier.size(20.dp))
                }
                IconButton(
                    enabled = undoStack.isNotEmpty(),
                    onClick = ::performUndo,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(appColors.cardFill)
                        .border(1.dp, appColors.borderSubtle, CircleShape)
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = "Undo",
                        tint = appColors.textPrimary.copy(alpha = if (undoStack.isNotEmpty()) 1f else 0.32f),
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(
                    enabled = redoStack.isNotEmpty(),
                    onClick = ::performRedo,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(appColors.cardFill)
                        .border(1.dp, appColors.borderSubtle, CircleShape)
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Redo,
                        contentDescription = "Redo",
                        tint = appColors.textPrimary.copy(alpha = if (redoStack.isNotEmpty()) 1f else 0.32f),
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f).widthIn(min = 12.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Compare (press and hold)
                Box(
                    modifier = Modifier
                        .height(38.dp)
                        .clip(CircleShape)
                        .background(if (isComparingOriginal) appColors.primaryButtonFill else appColors.cardFill)
                        .border(1.dp, appColors.border, CircleShape)
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onPress = {
                                    isComparingOriginal = true
                                    tryAwaitRelease()
                                    isComparingOriginal = false
                                }
                            )
                        }
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isComparingOriginal) "Original" else "Compare",
                        color = if (isComparingOriginal) appColors.primaryButtonContent else appColors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                // Save (Save Copy / Overwrite Original / Reset All)
                Box {
                    Box(
                        modifier = Modifier
                            .height(38.dp)
                            .clip(CircleShape)
                            .background(if (isSaving) appColors.textMuted else appColors.primaryButtonFill)
                            .clickable(enabled = !isSaving && sourcePreview != null) {
                                showSaveMenu = true
                            }
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = appColors.primaryButtonContent,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text(
                                text = "Save",
                                color = appColors.primaryButtonContent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = showSaveMenu,
                        onDismissRequest = { showSaveMenu = false },
                        containerColor = appColors.surfaceElevated
                    ) {
                        if (editorState.isModified) {
                            DropdownMenuItem(
                                text = { Text("Reset all edits", color = appColors.textSecondary) },
                                onClick = {
                                    showSaveMenu = false
                                    pushState(EditorState())
                                    pendingEraseMaskAll = emptyList()
                                    selectedTextId = null
                                    askStatusBanner = "Reset all edits"
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Save as New Copy", color = appColors.textPrimary) },
                            onClick = {
                                showSaveMenu = false
                                scope.launch {
                                    isSaving = true
                                    val savedUri = ImageEditorPipeline.saveEditedCopyToGallery(
                                        context = context,
                                        sourceUri = item.uri,
                                        sourcePath = item.filePath,
                                        state = editorState,
                                        subjectAnalysis = subjectAnalysis,
                                        baseFileName = item.filename,
                                        imageId = item.id
                                    )
                                    isSaving = false
                                    if (savedUri != null) {
                                        Toast.makeText(context, "Saved as new copy", Toast.LENGTH_SHORT).show()
                                        onSavedCopy(savedUri)
                                    } else {
                                        Toast.makeText(context, "Failed to save edited copy", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        )
                        if (editorState.isModified) {
                            DropdownMenuItem(
                                text = { Text("Replace Original", color = appColors.textPrimary) },
                                onClick = {
                                    showSaveMenu = false
                                    if (com.example.photo.engine.storage.MediaStorageManager.shouldShowOneTimeAllFilesPrompt(
                                            hasPromptedBefore = appPrefs.hasPromptedAllFilesAccess(),
                                            allFilesGranted = com.example.photo.engine.storage.MediaStorageManager.hasAllFilesAccess()
                                        )
                                    ) {
                                        appPrefs.setHasPromptedAllFilesAccess(true)
                                        showAllFilesOverwritePrompt = true
                                    } else {
                                        executeOverwriteOriginal()
                                    }
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Watermark Stamp Studio", color = appColors.textPrimary) },
                            onClick = {
                                showSaveMenu = false
                                showWatermarkDialog = true
                            }
                        )
                    }
                }
            }
        }

        // Optional status toast pill (e.g. from Ask Assistant)
        if (askStatusBanner != null || isApplyingWatermark) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                if (isApplyingWatermark) {
                    com.example.photo.ui.components.GlimpseProcessingStatusPill(label = "Applying Stamp...")
                } else {
                    Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(appColors.surfaceElevated)
                        .border(1.dp, appColors.border, CircleShape)
                        .clickable { askStatusBanner = null }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = appColors.textPrimary, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = askStatusBanner.orEmpty(),
                        color = appColors.textPrimary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                }
            }
        }

        // 2. HERO CANVAS WITH INTERACTIVE CROP / PERSPECTIVE / MAGIC ERASER / MARKUP / MOVE OVERLAYS
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            val activeBitmap = if (isComparingOriginal) sourcePreview else renderedPreview
            val density = LocalDensity.current

            if (activeBitmap == null) {
                if (hasDecodeFailed) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(appColors.cardFill)
                            .border(1.dp, appColors.border, RoundedCornerShape(18.dp))
                            .padding(24.dp)
                    ) {
                        Text(
                            text = "Unable to decode image",
                            color = appColors.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = item.filename,
                            color = appColors.textSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        OutlinedButton(onClick = onBackClick) {
                            Text("Close", color = appColors.textPrimary)
                        }
                    }
                } else {
                    CircularProgressIndicator(color = appColors.textPrimary)
                }
            } else {
                val boxW = constraints.maxWidth.toFloat()
                val boxH = constraints.maxHeight.toFloat()
                val srcBase = sourcePreview ?: activeBitmap
                val (drawnW, drawnH) = if (isComparingOriginal) {
                    FramingTransformController.computeFittedViewportSize(
                        sourceWidth = srcBase.width,
                        sourceHeight = srcBase.height,
                        quarterTurns = 0,
                        cropRect = CropRectNorm(),
                        applyCropBounds = false,
                        containerWidthPx = boxW,
                        containerHeightPx = boxH
                    )
                } else {
                    FramingTransformController.computeFittedViewportSize(
                        sourceWidth = srcBase.width,
                        sourceHeight = srcBase.height,
                        quarterTurns = editorState.rotationQuarterTurns,
                        cropRect = editorState.cropRect,
                        applyCropBounds = activeTab != EditorTab.CROP,
                        containerWidthPx = boxW,
                        containerHeightPx = boxH
                    )
                }
                val imgAspect = drawnW / drawnH.coerceAtLeast(1f)

                // Track corner drag for Perspective Loupe Magnifier
                var draggingPerspectiveCorner by remember { mutableStateOf<PerspectiveCorner?>(null) }

                val bakedQuarterTurns = if (isComparingOriginal || !lastRenderedAppliedGeometry) 0 else renderedStateSnapshot.rotationQuarterTurns
                val targetQuarterTurns = if (isComparingOriginal) 0 else editorState.rotationQuarterTurns
                val quarterDelta = FramingTransformController.normalizeQuarterTurns(targetQuarterTurns - bakedQuarterTurns)
                val bakedFineAngle = if (isComparingOriginal || !lastRenderedAppliedGeometry) 0f else renderedStateSnapshot.straightenDeg
                val targetFineAngle = if (isComparingOriginal) 0f else editorState.straightenDeg
                val liveFineDelta = targetFineAngle - bakedFineAngle

                val liveMirrorX = if (!isComparingOriginal && (!lastRenderedAppliedGeometry && editorState.mirrorHorizontal || lastRenderedAppliedGeometry && renderedStateSnapshot.mirrorHorizontal != editorState.mirrorHorizontal)) -1f else 1f
                val liveMirrorY = if (!isComparingOriginal && (!lastRenderedAppliedGeometry && editorState.mirrorVertical || lastRenderedAppliedGeometry && renderedStateSnapshot.mirrorVertical != editorState.mirrorVertical)) -1f else 1f

                val liveRotZ = if (isComparingOriginal) 0f else (quarterDelta * 90f + liveFineDelta)
                val liveZoomFill = if (!isComparingOriginal && quarterDelta == 0 && abs(liveFineDelta) > 0.05f) {
                    HorizonAndPerspectiveEngine.computeInscribedRotationScale(
                        width = drawnW.roundToInt(),
                        height = drawnH.roundToInt(),
                        degrees = liveFineDelta
                    )
                } else 1f

                val isZoomableDrawTab = activeTab == EditorTab.DOODLE ||
                    activeTab == EditorTab.MOSAIC ||
                    (activeTab == EditorTab.MARKUP && activeTool != EditorToolId.MK_TEXT) ||
                    activeTool == EditorToolId.ACT_MAGIC_ERASER ||
                    activeTool == EditorToolId.ACT_TOUCH_UP
                val activeZoom = if (!isComparingOriginal && isZoomableDrawTab) doodleZoomScale else 1f
                val activePan = if (!isComparingOriginal && isZoomableDrawTab) doodlePanOffset else Offset.Zero
                val activeBmpAspect = activeBitmap.width.toFloat() / max(1, activeBitmap.height).toFloat()
                val bmpMatchesBoxAspect = abs(activeBmpAspect - imgAspect) < 0.04f

                Box(
                    modifier = Modifier
                        .size(with(density) { drawnW.toDp() }, with(density) { drawnH.toDp() })
                        .clipToBounds()
                        .pointerInput(activeTab, activeTool, isComparingOriginal) {
                            if (isComparingOriginal || (activeTab != EditorTab.CROP && activeTool != EditorToolId.CROP_STRAIGHTEN)) {
                                return@pointerInput
                            }
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                var twistStartSnapshot: EditorState? = null
                                var rawTwistTotalDeg = editorState.rotationAngle
                                var lastTwistCardinal = RotationGestureMath.snapCardinalAngle(rawTwistTotalDeg).snappedCardinalDeg
                                do {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val pointerCount = event.changes.count { it.pressed }
                                    if (pointerCount >= 2) {
                                        if (twistStartSnapshot == null) {
                                            twistStartSnapshot = editorState
                                            rawTwistTotalDeg = editorState.rotationAngle
                                            lastTwistCardinal = RotationGestureMath.snapCardinalAngle(rawTwistTotalDeg).snappedCardinalDeg
                                            isCanvasTwisting = true
                                        }
                                        val rotDelta = event.calculateRotation()
                                        if (rotDelta != 0f) {
                                            rawTwistTotalDeg = RotationGestureMath.normalizeDegrees360(rawTwistTotalDeg + rotDelta)
                                            val snap = RotationGestureMath.snapCardinalAngle(rawTwistTotalDeg)
                                            if (snap.didSnap) {
                                                if (lastTwistCardinal != snap.snappedCardinalDeg) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    lastTwistCardinal = snap.snappedCardinalDeg
                                                }
                                            } else {
                                                lastTwistCardinal = null
                                            }
                                            val (qTurns, fineDeg) = RotationGestureMath.decomposeRotationDegrees(snap.angleDeg)
                                            editorState = editorState.copy(
                                                rotationQuarterTurns = qTurns,
                                                straightenDeg = fineDeg
                                            )
                                        }
                                        event.changes.forEach { change -> change.consume() }
                                    }
                                } while (event.changes.any { it.pressed })

                                val started = twistStartSnapshot
                                if (started != null) {
                                    isCanvasTwisting = false
                                    lastTwistCardinal?.let { snapped ->
                                        val (qTurns, fineDeg) = RotationGestureMath.decomposeRotationDegrees(snapped)
                                        editorState = editorState.copy(
                                            rotationQuarterTurns = qTurns,
                                            straightenDeg = fineDeg
                                        )
                                    }
                                    if (editorState != started) {
                                        undoStack.add(started)
                                        if (undoStack.size > 40) undoStack.removeAt(0)
                                        redoStack.clear()
                                    }
                                }
                            }
                        }
                ) {
                    Image(
                        bitmap = activeBitmap.asImageBitmap(),
                        contentDescription = "Edited Preview",
                        contentScale = if (bmpMatchesBoxAspect) ContentScale.FillBounds else ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                transformOrigin = TransformOrigin.Center
                                if (quarterDelta != 0) {
                                    rotationZ = liveRotZ
                                    val rotFit = min(drawnW / drawnH.coerceAtLeast(1f), drawnH / drawnW.coerceAtLeast(1f))
                                    val effFit = if (quarterDelta % 2 != 0) rotFit else 1f
                                    // Compose graphicsLayer applies scale before rotationZ; swap mirror axes on 90/270deg delta so post-rotate Mirror matches Rotate->Mirror
                                    val preRotMirrorX = if (quarterDelta % 2 != 0) liveMirrorY else liveMirrorX
                                    val preRotMirrorY = if (quarterDelta % 2 != 0) liveMirrorX else liveMirrorY
                                    scaleX = preRotMirrorX * effFit * activeZoom
                                    scaleY = preRotMirrorY * effFit * activeZoom
                                } else {
                                    rotationZ = liveFineDelta
                                    scaleX = liveMirrorX * liveZoomFill * activeZoom
                                    scaleY = liveMirrorY * liveZoomFill * activeZoom
                                }
                                translationX = activePan.x
                                translationY = activePan.y
                            }
                    )

                    // Interactive 3x3 Rule-of-Thirds & Horizon Level Guide Overlay while Straightening
                    if (!isComparingOriginal && activeTab == EditorTab.CROP && activeTool == EditorToolId.CROP_STRAIGHTEN) {
                        StraightenGridOverlayCanvas(straightenDeg = editorState.straightenDeg)
                    }

                    // Interactive Crop 4-Corner L-Brackets + Rule of Thirds (stays synced on Rotate / Mirror / Crop!)
                    if (!isComparingOriginal && activeTab == EditorTab.CROP &&
                        (activeTool == EditorToolId.CROP_FREE ||
                            activeTool == EditorToolId.CROP_ROTATE ||
                            activeTool == EditorToolId.CROP_MIRROR ||
                            activeTool == EditorToolId.CROP_FLIP_VERTICAL)
                    ) {
                        CropOverlayCanvas(
                            cropRect = editorState.cropRect,
                            aspectRatio = editorState.aspectRatio,
                            sourceAspect = imgAspect,
                            onCropChanged = { newCrop ->
                                pushState(editorState.copy(cropRect = newCrop), recordUndo = false)
                            },
                            onCommitGesture = { snapshotBefore ->
                                undoStack.add(snapshotBefore)
                                redoStack.clear()
                            },
                            currentStateProvider = { editorState }
                        )
                    }

                    // Interactive Perspective 4-Corner Keystone Quad + Zoomed Loupe
                    if (!isComparingOriginal &&
                        activeTab == EditorTab.CROP &&
                        activeTool == EditorToolId.CROP_PERSPECTIVE &&
                        perspectiveAdjustMode == PerspectiveAdjustMode.FOUR_CORNER_PINS
                    ) {
                        PerspectiveOverlayCanvas(
                            quad = editorState.perspectiveQuad,
                            sourceBitmap = activeBitmap,
                            draggingCorner = draggingPerspectiveCorner,
                            onDraggingCornerChange = { draggingPerspectiveCorner = it },
                            onQuadChanged = { newQuad ->
                                editorState = editorState.copy(perspectiveQuad = newQuad)
                            },
                            onGestureStart = {
                                undoStack.add(editorState)
                                redoStack.clear()
                            }
                        )
                    }

                    // Interactive Bokeh Focus Mask + 120fps Feathered GPU Layer (103414.jpg)
                    if (!isComparingOriginal && activeTab == EditorTab.BOKEH) {
                        BokehFocusCanvasOverlay(
                            baseBitmap = activeBitmap,
                            params = editorState.bokehParams,
                            isSliderScrubbing = isBokehScrubbing,
                            showPinchHintCoachmark = !hasSeenBokehPinchHint,
                            onDismissPinchHint = {
                                hasSeenBokehPinchHint = true
                                appPrefs.setHasSeenBokehPinchHint(true)
                            },
                            onParamsChange = { updated ->
                                editorState = editorState.copy(bokehParams = updated)
                            }
                        )
                    }

                    // Interactive 120fps Offscreen Mosaic Canvas (103415.jpg & 103416.jpg)
                    if (!isComparingOriginal && activeTab == EditorTab.MOSAIC) {
                        MosaicPaintCanvasOverlay(
                            baseBitmap = activeBitmap,
                            committedStrokes = editorState.mosaicStrokes,
                            activeStyle = selectedMosaicStyle,
                            brushWidthNorm = mosaicBrushWidthNorm,
                            isEraserMode = isMosaicEraserMode,
                            zoomScale = doodleZoomScale,
                            panOffset = doodlePanOffset,
                            onZoomPanChange = { z, p ->
                                doodleZoomScale = z
                                doodlePanOffset = p
                            },
                            onStrokeCompleted = { stroke ->
                                Snapshot.withMutableSnapshot {
                                    mosaicStrokeRedoStack.clear()
                                    editorState = editorState.copy(mosaicStrokes = editorState.mosaicStrokes + stroke)
                                }
                            }
                        )
                    }

                    // Interactive Doodle Brushes & Geometric Mark Shapes Canvas (103417.jpg & 103418.jpg)
                    if (!isComparingOriginal && activeTab == EditorTab.DOODLE) {
                        DoodleMarkCanvasOverlay(
                            subTab = doodleSubTab,
                            activeBrush = activeDoodleBrush,
                            activeColorArgb = activeDoodleColorArgb,
                            brushWidthNorm = doodleBrushWidthNorm,
                            isEraserMode = isDoodleEraserMode,
                            customTextPhrase = customTextBrushPhrase,
                            isEyedropperActive = isEyedropperActive,
                            sourceBitmap = activeBitmap,
                            doodleStrokes = editorState.doodleStrokes,
                            markShapes = editorState.markShapes,
                            selectedMarkId = selectedMarkId,
                            zoomScale = doodleZoomScale,
                            panOffset = doodlePanOffset,
                            onZoomPanChange = { z, p ->
                                doodleZoomScale = z
                                doodlePanOffset = p
                            },
                            onEyedropperSampled = { argb, finished ->
                                activeDoodleColorArgb = argb
                                val targetMarkId = selectedMarkId ?: editorState.markShapes.lastOrNull()?.id
                                if (doodleSubTab == DoodleMarkSubTab.MARK && targetMarkId != null) {
                                    editorState = editorState.copy(
                                        markShapes = editorState.markShapes.map {
                                            if (it.id == targetMarkId) it.copy(colorArgb = argb) else it
                                        }
                                    )
                                }
                                if (finished) isEyedropperActive = false
                            },
                            onDoodleStrokeCompleted = { stroke ->
                                Snapshot.withMutableSnapshot {
                                    doodleRedoStack.clear()
                                    editorState = editorState.copy(doodleStrokes = editorState.doodleStrokes + stroke)
                                }
                            },
                            onSelectMark = { id -> selectedMarkId = id },
                            onUpdateMark = { updated ->
                                editorState = editorState.copy(
                                    markShapes = editorState.markShapes.map { if (it.id == updated.id) updated else it }
                                )
                            },
                            onDeleteMark = { id ->
                                editorState = editorState.copy(markShapes = editorState.markShapes.filterNot { it.id == id })
                                if (selectedMarkId == id) selectedMarkId = null
                            }
                        )
                    }

                    // Finger-brush overlay for Magic Eraser, Touch Up, Pen, Highlighter, Redact
                    val isBrushTool = !isComparingOriginal && (
                        activeTool == EditorToolId.ACT_MAGIC_ERASER ||
                            activeTool == EditorToolId.ACT_TOUCH_UP ||
                            activeTool == EditorToolId.MK_PEN ||
                            activeTool == EditorToolId.MK_HIGHLIGHTER ||
                            activeTool == EditorToolId.MK_REDACT
                        )
                    if (isBrushTool) {
                        val brushWidthNorm = if (activeTool == EditorToolId.ACT_MAGIC_ERASER) {
                            MagicEraserProcessor.brushDpToNormalizedWidth(magicEraserBrushDp, 360f)
                        } else {
                            when (brushSizeLevel) {
                                0 -> 0.025f
                                2 -> 0.085f
                                else -> 0.050f
                            }
                        }
                        val strokeMode = when (activeTool) {
                            EditorToolId.ACT_MAGIC_ERASER -> StrokeMode.MAGIC_ERASE_MASK
                            EditorToolId.ACT_TOUCH_UP -> StrokeMode.TOUCH_UP_MASK
                            EditorToolId.MK_HIGHLIGHTER -> StrokeMode.HIGHLIGHTER
                            EditorToolId.MK_REDACT -> if (redactPixelateMode) StrokeMode.REDACT_PIXELATE else StrokeMode.REDACT_BLACK
                            else -> StrokeMode.PEN
                        }
                        EditorBrushCanvasOverlay(
                            strokeMode = strokeMode,
                            brushWidthNorm = brushWidthNorm,
                            colorArgb = selectedMarkupColor,
                            pendingEraseMaskAll = pendingEraseMaskAll,
                            zoomScale = activeZoom,
                            panOffset = activePan,
                            onZoomPanChange = { z, p ->
                                doodleZoomScale = z
                                doodlePanOffset = p
                            },
                            onCommitStroke = { newStroke ->
                                Snapshot.withMutableSnapshot {
                                    when (newStroke.mode) {
                                        StrokeMode.MAGIC_ERASE_MASK -> {
                                            pushState(
                                                editorState.copy(
                                                    magicEraseStrokes = editorState.magicEraseStrokes + newStroke
                                                )
                                            )
                                            pendingEraseMaskAll = emptyList()
                                        }
                                        StrokeMode.TOUCH_UP_MASK -> {
                                            pushState(editorState.copy(touchUpStrokes = editorState.touchUpStrokes + newStroke))
                                        }
                                        else -> {
                                            pushState(editorState.copy(markupStrokes = editorState.markupStrokes + newStroke))
                                        }
                                    }
                                }
                            }
                        )
                    }

                    // Markup Stroke Eraser overlay
                    if (!isComparingOriginal && activeTool == EditorToolId.MK_ERASER) {
                        val eraserRadiusNorm = when (brushSizeLevel) {
                            0 -> 0.025f
                            2 -> 0.065f
                            else -> 0.042f
                        }
                        EditorEraserCanvasOverlay(
                            eraserRadiusNorm = eraserRadiusNorm,
                            zoomScale = activeZoom,
                            panOffset = activePan,
                            currentStrokesProvider = { editorState.markupStrokes },
                            currentStateProvider = { editorState },
                            onZoomPanChange = { z, p ->
                                doodleZoomScale = z
                                doodlePanOffset = p
                            },
                            onUpdateMarkupStrokes = { remaining ->
                                editorState = editorState.copy(markupStrokes = remaining)
                            },
                            onRecordUndoSnapshot = { before ->
                                if (before != editorState) {
                                    undoStack.add(before)
                                    if (undoStack.size > 40) undoStack.removeAt(0)
                                    redoStack.clear()
                                }
                            }
                        )
                    }

                    // Speech-Bubble & Callout Text Box Overlay + Eyedropper (`100537.jpg` & `100538.jpg`)
                    if (!isComparingOriginal && activeTool == EditorToolId.MK_TEXT) {
                        PhotoTextCalloutCanvasOverlay(
                            annotations = editorState.textAnnotations,
                            selectedId = selectedTextId,
                            isEyedropperActive = isEyedropperActive,
                            sourceBitmap = activeBitmap,
                            onSelectText = { id -> selectedTextId = id },
                            onEditTextTap = { txt ->
                                editingTextAnnotationId = txt.id
                                newTextDraft = if (txt.text == "Tap to enter") "" else txt.text
                                showAddTextDialog = true
                            },
                            onDuplicateText = { txt ->
                                val dupId = System.nanoTime()
                                selectedTextId = dupId
                                pushState(
                                    editorState.copy(
                                        textAnnotations = editorState.textAnnotations + txt.copy(
                                            id = dupId,
                                            xNorm = (txt.xNorm + 0.05f).coerceAtMost(0.90f),
                                            yNorm = (txt.yNorm + 0.05f).coerceAtMost(0.90f)
                                        )
                                    )
                                )
                            },
                            onDeleteText = { id ->
                                val remaining = editorState.textAnnotations.filterNot { it.id == id }
                                selectedTextId = remaining.lastOrNull()?.id
                                pushState(editorState.copy(textAnnotations = remaining))
                            },
                            onUpdateAnnotation = { updated ->
                                editorState = editorState.copy(
                                    textAnnotations = editorState.textAnnotations.map {
                                        if (it.id == updated.id) updated else it
                                    }
                                )
                            },
                            onEyedropperSampled = { sampledColor, finished ->
                                val targetId = selectedTextId ?: editorState.textAnnotations.lastOrNull()?.id
                                if (targetId != null) {
                                    editorState = editorState.copy(
                                        textAnnotations = editorState.textAnnotations.map {
                                            if (it.id == targetId) it.copy(colorArgb = sampledColor) else it
                                        }
                                    )
                                }
                                if (finished) isEyedropperActive = false
                            }
                        )
                    }

                    // Interactive Move Lasso Box Overlay
                    if (!isComparingOriginal && activeTool == EditorToolId.ACT_MOVE) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        val dx = dragAmount.x / size.width
                                        val dy = dragAmount.y / size.height
                                        moveDestCenter = NormalizedPoint(
                                            (moveDestCenter.x + dx).coerceIn(0.15f, 0.85f),
                                            (moveDestCenter.y + dy).coerceIn(0.15f, 0.85f)
                                        )
                                    }
                                }
                        ) {
                            val sr = moveSourceRect
                            drawRect(
                                color = Color.White.copy(alpha = 0.45f),
                                topLeft = Offset(sr.left * size.width, sr.top * size.height),
                                size = Size(sr.width * size.width, sr.height * size.height),
                                style = Stroke(width = 2.dp.toPx())
                            )
                            val dstX = (moveDestCenter.x - sr.width * 0.5f) * size.width
                            val dstY = (moveDestCenter.y - sr.height * 0.5f) * size.height
                            drawRect(
                                color = Color.White,
                                topLeft = Offset(dstX, dstY),
                                size = Size(sr.width * size.width, sr.height * size.height),
                                style = Stroke(width = 2.5.dp.toPx())
                            )
                        }
                    }
                }

                if (isCanvasTwisting) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 8.dp)
                            .clip(CircleShape)
                            .background(Color(0xE0111116))
                            .border(
                                width = 1.dp,
                                brush = Brush.verticalGradient(
                                    colors = listOf(Color.White.copy(alpha = 0.42f), Color.White.copy(alpha = 0.14f))
                                ),
                                shape = CircleShape
                            )
                            .padding(horizontal = 13.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = com.example.photo.engine.editor.RotationGestureMath.formatEditorAngleBadge(editorState.rotationAngle),
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (isRenderingPreview) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color(0x99000000)),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }

        // 3. MULTI-TIER BOTTOM CONTROL DOCK (Dedicated Beauty / Bokeh sub-panels OR Main Tabs)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(appColors.background)
                .navigationBarsPadding()
                .padding(top = 4.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
        if (activeTab == EditorTab.BEAUTY) {
            BeautyEditorPanel(
                beautyParams = editorState.beautyParams,
                onParamsChange = { updated ->
                    editorState = editorState.copy(beautyParams = updated)
                },
                onCompareHoldChange = { held -> isComparingOriginal = held },
                onCancel = {
                    val prev = beautySnapshotBeforeEdit
                    if (prev != null) {
                        editorState = editorState.copy(beautyParams = prev)
                    }
                    beautySnapshotBeforeEdit = null
                    isComparingOriginal = false
                    activeTab = EditorTab.AUTO
                    activeTool = EditorToolId.AUTO_ENHANCE
                },
                onApply = {
                    val prev = beautySnapshotBeforeEdit
                    if (prev != null && prev != editorState.beautyParams) {
                        undoStack.add(editorState.copy(beautyParams = prev))
                        if (undoStack.size > 40) undoStack.removeAt(0)
                        redoStack.clear()
                    }
                    beautySnapshotBeforeEdit = null
                    isComparingOriginal = false
                    activeTab = EditorTab.AUTO
                    activeTool = EditorToolId.AUTO_ENHANCE
                }
            )
        } else if (activeTab == EditorTab.BOKEH) {
            BokehEditorPanel(
                params = editorState.bokehParams,
                onParamsChange = { updated ->
                    editorState = editorState.copy(bokehParams = updated)
                },
                onScrubStateChange = { scrubbing -> isBokehScrubbing = scrubbing },
                onCancel = {
                    val prev = bokehSnapshotBeforeEdit
                    if (prev != null) {
                        editorState = editorState.copy(bokehParams = prev)
                    }
                    bokehSnapshotBeforeEdit = null
                    isBokehScrubbing = false
                    activeTab = EditorTab.AUTO
                    activeTool = EditorToolId.AUTO_ENHANCE
                },
                onApply = {
                    val prev = bokehSnapshotBeforeEdit
                    if (prev != null && prev != editorState.bokehParams) {
                        undoStack.add(editorState.copy(bokehParams = prev))
                        if (undoStack.size > 40) undoStack.removeAt(0)
                        redoStack.clear()
                    }
                    bokehSnapshotBeforeEdit = null
                    isBokehScrubbing = false
                    activeTab = EditorTab.AUTO
                    activeTool = EditorToolId.AUTO_ENHANCE
                }
            )
        } else if (activeTab == EditorTab.LIGHT_EFFECTS) {
            LightEffectsPanel(
                selectedPreset = editorState.lightEffectPreset,
                intensity = editorState.lightEffectIntensity,
                previewThumb = miniFilterThumb,
                onSelectPreset = { preset ->
                    editorState = editorState.copy(lightEffectPreset = preset)
                },
                onIntensityChange = { pct ->
                    editorState = editorState.copy(lightEffectIntensity = pct)
                },
                onCancel = {
                    val prev = lightEffectSnapshotBeforeEdit
                    if (prev != null) {
                        editorState = editorState.copy(
                            lightEffectPreset = prev.first,
                            lightEffectIntensity = prev.second
                        )
                    }
                    lightEffectSnapshotBeforeEdit = null
                    activeTab = EditorTab.AUTO
                    activeTool = EditorToolId.AUTO_ENHANCE
                },
                onApply = {
                    val prev = lightEffectSnapshotBeforeEdit
                    if (prev != null && (prev.first != editorState.lightEffectPreset || prev.second != editorState.lightEffectIntensity)) {
                        undoStack.add(editorState.copy(lightEffectPreset = prev.first, lightEffectIntensity = prev.second))
                        if (undoStack.size > 40) undoStack.removeAt(0)
                        redoStack.clear()
                    }
                    lightEffectSnapshotBeforeEdit = null
                    activeTab = EditorTab.AUTO
                    activeTool = EditorToolId.AUTO_ENHANCE
                }
            )
        } else if (activeTab == EditorTab.MOSAIC) {
            MosaicEditorPanel(
                selectedStyle = selectedMosaicStyle,
                brushWidthNorm = mosaicBrushWidthNorm,
                isEraserMode = isMosaicEraserMode,
                canUndoStroke = editorState.mosaicStrokes.isNotEmpty(),
                canRedoStroke = mosaicStrokeRedoStack.isNotEmpty(),
                onSelectStyle = { selectedMosaicStyle = it },
                onBrushWidthChange = { mosaicBrushWidthNorm = it },
                onToggleEraser = { isMosaicEraserMode = it },
                onUndoStroke = {
                    val last = editorState.mosaicStrokes.lastOrNull()
                    if (last != null) {
                        mosaicStrokeRedoStack.add(last)
                        editorState = editorState.copy(mosaicStrokes = editorState.mosaicStrokes.dropLast(1))
                    }
                },
                onRedoStroke = {
                    val next = mosaicStrokeRedoStack.removeLastOrNull()
                    if (next != null) {
                        editorState = editorState.copy(mosaicStrokes = editorState.mosaicStrokes + next)
                    }
                },
                onCompareHoldChange = { held -> isComparingOriginal = held },
                onCancel = {
                    val prev = mosaicSnapshotBeforeEdit
                    if (prev != null) {
                        editorState = editorState.copy(mosaicStrokes = prev)
                    }
                    mosaicSnapshotBeforeEdit = null
                    mosaicStrokeRedoStack.clear()
                    isComparingOriginal = false
                    doodleZoomScale = 1f
                    doodlePanOffset = Offset.Zero
                    activeTab = EditorTab.AUTO
                    activeTool = EditorToolId.AUTO_ENHANCE
                },
                onApply = {
                    val prev = mosaicSnapshotBeforeEdit
                    if (prev != null && prev != editorState.mosaicStrokes) {
                        undoStack.add(editorState.copy(mosaicStrokes = prev))
                        if (undoStack.size > 40) undoStack.removeAt(0)
                        redoStack.clear()
                    }
                    mosaicSnapshotBeforeEdit = null
                    mosaicStrokeRedoStack.clear()
                    isComparingOriginal = false
                    doodleZoomScale = 1f
                    doodlePanOffset = Offset.Zero
                    activeTab = EditorTab.AUTO
                    activeTool = EditorToolId.AUTO_ENHANCE
                }
            )
        } else if (activeTab == EditorTab.DOODLE) {
            DoodleMarkEditorPanel(
                subTab = doodleSubTab,
                activeBrush = activeDoodleBrush,
                activeShapeType = activeMarkShapeType,
                activeColorArgb = activeDoodleColorArgb,
                brushWidthNorm = doodleBrushWidthNorm,
                isEraserMode = isDoodleEraserMode,
                customTextPhrase = customTextBrushPhrase,
                isEyedropperActive = isEyedropperActive,
                canUndoDoodle = editorState.doodleStrokes.isNotEmpty(),
                canRedoDoodle = doodleRedoStack.isNotEmpty(),
                selectedMark = editorState.markShapes.find { it.id == (selectedMarkId ?: editorState.markShapes.lastOrNull()?.id) },
                onSelectSubTab = { nextSub ->
                    isEyedropperActive = false
                    doodleSubTab = nextSub
                },
                onSelectBrush = { brush ->
                    isDoodleEraserMode = false
                    activeDoodleBrush = brush
                    if (brush == DoodleBrushStyle.PINK_HEARTS) {
                        activeDoodleColorArgb = 0xFFFB7185.toInt()
                    } else if (brush == DoodleBrushStyle.CUSTOM_TEXT_PATH) {
                        showCustomTextBrushDialog = true
                    }
                },
                onSelectShapeTile = { shapeType ->
                    activeMarkShapeType = shapeType
                    val newId = System.nanoTime()
                    val offsetCount = editorState.markShapes.size
                    val delta = (offsetCount % 4) * 0.04f
                    val placed = MarkShapeAnnotation(
                        id = newId,
                        type = shapeType,
                        colorArgb = activeDoodleColorArgb,
                        strokeWidthNorm = 0.012f,
                        centerXNorm = (0.5f + delta).coerceAtMost(0.75f),
                        centerYNorm = (0.5f + delta).coerceAtMost(0.75f)
                    )
                    selectedMarkId = newId
                    editorState = editorState.copy(markShapes = editorState.markShapes + placed)
                },
                onSelectColor = { argb ->
                    activeDoodleColorArgb = argb
                    val targetMark = selectedMarkId ?: editorState.markShapes.lastOrNull()?.id
                    if (doodleSubTab == DoodleMarkSubTab.MARK && targetMark != null) {
                        editorState = editorState.copy(
                            markShapes = editorState.markShapes.map {
                                if (it.id == targetMark) it.copy(colorArgb = argb) else it
                            }
                        )
                    }
                },
                onToggleEraser = { eraser -> isDoodleEraserMode = eraser },
                onWidthChange = { wNorm ->
                    if (doodleSubTab == DoodleMarkSubTab.MARK) {
                        val targetMark = selectedMarkId ?: editorState.markShapes.lastOrNull()?.id
                        if (targetMark != null) {
                            editorState = editorState.copy(
                                markShapes = editorState.markShapes.map {
                                    if (it.id == targetMark) it.copy(strokeWidthNorm = wNorm) else it
                                }
                            )
                        }
                    } else {
                        doodleBrushWidthNorm = wNorm
                    }
                },
                onToggleEyedropper = { isEyedropperActive = !isEyedropperActive },
                onEditCustomTextPhrase = { showCustomTextBrushDialog = true },
                onUndoDoodle = {
                    val last = editorState.doodleStrokes.lastOrNull()
                    if (last != null) {
                        doodleRedoStack.add(last)
                        editorState = editorState.copy(doodleStrokes = editorState.doodleStrokes.dropLast(1))
                    }
                },
                onRedoDoodle = {
                    val next = doodleRedoStack.removeLastOrNull()
                    if (next != null) {
                        editorState = editorState.copy(doodleStrokes = editorState.doodleStrokes + next)
                    }
                },
                onDeleteSelectedMark = selectedMarkId?.let { delId ->
                    {
                        editorState = editorState.copy(markShapes = editorState.markShapes.filterNot { it.id == delId })
                        selectedMarkId = editorState.markShapes.lastOrNull()?.id
                    }
                },
                onCancel = {
                    val prev = doodleSnapshotBeforeEdit
                    if (prev != null) {
                        editorState = editorState.copy(doodleStrokes = prev.first, markShapes = prev.second)
                    }
                    doodleSnapshotBeforeEdit = null
                    doodleRedoStack.clear()
                    selectedMarkId = null
                    isEyedropperActive = false
                    doodleZoomScale = 1f
                    doodlePanOffset = Offset.Zero
                    activeTab = EditorTab.AUTO
                    activeTool = EditorToolId.AUTO_ENHANCE
                },
                onConfirm = {
                    val prev = doodleSnapshotBeforeEdit
                    if (prev != null && (prev.first != editorState.doodleStrokes || prev.second != editorState.markShapes)) {
                        undoStack.add(editorState.copy(doodleStrokes = prev.first, markShapes = prev.second))
                        if (undoStack.size > 40) undoStack.removeAt(0)
                        redoStack.clear()
                    }
                    doodleSnapshotBeforeEdit = null
                    doodleRedoStack.clear()
                    selectedMarkId = null
                    isEyedropperActive = false
                    doodleZoomScale = 1f
                    doodlePanOffset = Offset.Zero
                    activeTab = EditorTab.AUTO
                    activeTool = EditorToolId.AUTO_ENHANCE
                }
            )
        } else {
        if (activeTool == EditorToolId.ACT_MAGIC_ERASER) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Brush ${magicEraserBrushDp.toInt()}dp",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = appColors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp
                    )
                )
                Slider(
                    value = magicEraserBrushDp,
                    onValueChange = { magicEraserBrushDp = it },
                    valueRange = MagicEraserProcessor.MIN_BRUSH_DP..MagicEraserProcessor.MAX_BRUSH_DP,
                    colors = SliderDefaults.colors(
                        thumbColor = Color(0xFFEF4444),
                        activeTrackColor = Color(0xFFEF4444),
                        inactiveTrackColor = appColors.textPrimary.copy(alpha = 0.18f)
                    ),
                    modifier = Modifier.weight(1f)
                )
                SmallGlassChip(
                    label = if (editorState.magicEraseStrokes.isEmpty()) "Swipe to erase" else "${editorState.magicEraseStrokes.size} erased",
                    isActive = editorState.magicEraseStrokes.isNotEmpty()
                ) {}
            }
        } else if (activeTool == EditorToolId.ACT_TOUCH_UP ||
            activeTool == EditorToolId.MK_PEN ||
            activeTool == EditorToolId.MK_HIGHLIGHTER ||
            activeTool == EditorToolId.MK_REDACT ||
            activeTool == EditorToolId.MK_ERASER
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BrushSizeChips(brushSizeLevel) { brushSizeLevel = it }
                Spacer(modifier = Modifier.weight(1f).widthIn(min = 12.dp))
                if (activeTool == EditorToolId.MK_REDACT) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SmallGlassChip("Blackout", !redactPixelateMode) { redactPixelateMode = false }
                        SmallGlassChip("Pixelate 16px", redactPixelateMode) { redactPixelateMode = true }
                    }
                } else if (activeTool == EditorToolId.MK_ERASER) {
                    Text(
                        text = if (editorState.markupStrokes.isEmpty()) "No strokes to erase" else "Swipe over strokes to erase",
                        color = appColors.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else if (activeTool == EditorToolId.MK_PEN || activeTool == EditorToolId.MK_HIGHLIGHTER) {
                    val palette = listOf(0xFFEF4444.toInt(), 0xFFFACC15.toInt(), 0xFF38BDF8.toInt(), 0xFFFFFFFF.toInt(), 0xFF000000.toInt())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        palette.forEach { argb ->
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .border(
                                        width = if (selectedMarkupColor == argb) 2.dp else 1.dp,
                                        color = if (selectedMarkupColor == argb) appColors.textPrimary else appColors.border,
                                        shape = CircleShape
                                    )
                                    .clickable { selectedMarkupColor = argb }
                            )
                        }
                    }
                }
            }
        } else if (activeTool == EditorToolId.MK_TEXT) {
            val selectedText = editorState.textAnnotations.find { it.id == selectedTextId }
                ?: editorState.textAnnotations.lastOrNull()
            PhotoTextCalloutPanel(
                selectedAnnotation = selectedText,
                isEyedropperActive = isEyedropperActive,
                onToggleEyedropper = { isEyedropperActive = !isEyedropperActive },
                onSelectColor = { argb ->
                    val target = selectedText ?: return@PhotoTextCalloutPanel
                    pushState(
                        editorState.copy(
                            textAnnotations = editorState.textAnnotations.map {
                                if (it.id == target.id) it.copy(colorArgb = argb) else it
                            }
                        )
                    )
                },
                onSelectBubbleStyle = { bubble ->
                    val target = selectedText ?: return@PhotoTextCalloutPanel
                    pushState(
                        editorState.copy(
                            textAnnotations = editorState.textAnnotations.map {
                                if (it.id == target.id) it.copy(bubbleStyle = bubble, hasBackdrop = bubble != TextBubbleStyle.PLAIN) else it
                            }
                        )
                    )
                },
                onSelectFont = { font ->
                    val target = selectedText ?: return@PhotoTextCalloutPanel
                    pushState(
                        editorState.copy(
                            textAnnotations = editorState.textAnnotations.map {
                                if (it.id == target.id) it.copy(fontStyle = font) else it
                            }
                        )
                    )
                },
                onAddNewTextBox = {
                    editingTextAnnotationId = null
                    newTextDraft = ""
                    showAddTextDialog = true
                }
            )
        } else if (activeTool == EditorToolId.ACT_MOVE) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Drag box to reposition lifted region",
                    color = appColors.textSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallGlassChip("Reset", isActive = false) {
                        moveSourceRect = CropRectNorm(0.32f, 0.32f, 0.68f, 0.68f)
                        moveDestCenter = NormalizedPoint(0.5f, 0.5f)
                    }
                    SmallGlassChip("Apply Move", isActive = true) {
                        val op = MovePatchOp(moveSourceRect, moveDestCenter.x, moveDestCenter.y, 1f)
                        pushState(editorState.copy(moveOps = editorState.moveOps + op))
                    }
                }
            }
        } else if (activeTool == EditorToolId.CROP_PERSPECTIVE) {
            var perspectiveDragStart by remember(perspectiveAdjustMode) { mutableStateOf<EditorState?>(null) }
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(PerspectiveAdjustMode.entries, key = { it.name }) { mode ->
                        SmallGlassChip(
                            label = mode.label,
                            isActive = perspectiveAdjustMode == mode
                        ) {
                            perspectiveAdjustMode = mode
                        }
                    }
                    item(key = "persp_auto") {
                        SmallGlassChip(label = "Auto", isActive = false) {
                            val src = sourcePreview ?: return@SmallGlassChip
                            scope.launch {
                                val detected = withContext(Dispatchers.Default) {
                                    HorizonAndPerspectiveEngine.detectAutoPerspective(src)
                                }
                                if (abs(detected.verticalTilt) > 0.3f || abs(detected.horizontalSkew) > 0.3f) {
                                    pushState(
                                        editorState.copy(
                                            verticalTilt = detected.verticalTilt,
                                            horizontalSkew = detected.horizontalSkew,
                                            perspectiveQuad = PerspectiveQuad()
                                        )
                                    )
                                    askStatusBanner = "Auto Perspective applied (V ${String.format(Locale.US, "%+.1f", detected.verticalTilt)}°, H ${String.format(Locale.US, "%+.1f", detected.horizontalSkew)}°)."
                                } else {
                                    askStatusBanner = "Lines are already balanced — adjust manually if needed."
                                }
                            }
                        }
                    }
                    item(key = "persp_reset") {
                        val hasPerspEdits = !editorState.perspectiveQuad.isIdentity ||
                            abs(editorState.verticalTilt) > 0.1f ||
                            abs(editorState.horizontalSkew) > 0.1f
                        SmallGlassChip(label = "Reset", isActive = hasPerspEdits) {
                            pushState(
                                editorState.copy(
                                    verticalTilt = 0f,
                                    horizontalSkew = 0f,
                                    perspectiveQuad = PerspectiveQuad()
                                )
                            )
                        }
                    }
                    item(key = "persp_apply") {
                        SmallGlassChip(
                            label = "Apply",
                            isActive = !editorState.perspectiveQuad.isIdentity ||
                                abs(editorState.verticalTilt) > 0.1f ||
                                abs(editorState.horizontalSkew) > 0.1f
                        ) {
                            activeTool = EditorToolId.CROP_FREE
                        }
                    }
                }

                if (perspectiveAdjustMode == PerspectiveAdjustMode.VERTICAL_TILT) {
                    PrecisionRulerSlider(
                        label = "Vertical Tilt",
                        value = editorState.verticalTilt,
                        range = -45f..45f,
                        suffix = "°",
                        decimalPrecision = true,
                        onDragStart = { perspectiveDragStart = editorState },
                        onValueChange = { v ->
                            val snapped = if (abs(v) < 0.6f) 0f else v
                            editorState = editorState.copy(verticalTilt = snapped.coerceIn(-45f, 45f))
                        },
                        onDragEnd = {
                            val startState = perspectiveDragStart
                            if (startState != null && startState != editorState) {
                                undoStack.add(startState)
                                if (undoStack.size > 40) undoStack.removeAt(0)
                                redoStack.clear()
                            }
                            perspectiveDragStart = null
                        },
                        onResetTap = {
                            pushState(editorState.copy(verticalTilt = 0f))
                        }
                    )
                } else if (perspectiveAdjustMode == PerspectiveAdjustMode.HORIZONTAL_SKEW) {
                    PrecisionRulerSlider(
                        label = "Horizontal Skew",
                        value = editorState.horizontalSkew,
                        range = -45f..45f,
                        suffix = "°",
                        decimalPrecision = true,
                        onDragStart = { perspectiveDragStart = editorState },
                        onValueChange = { h ->
                            val snapped = if (abs(h) < 0.6f) 0f else h
                            editorState = editorState.copy(horizontalSkew = snapped.coerceIn(-45f, 45f))
                        },
                        onDragEnd = {
                            val startState = perspectiveDragStart
                            if (startState != null && startState != editorState) {
                                undoStack.add(startState)
                                if (undoStack.size > 40) undoStack.removeAt(0)
                                redoStack.clear()
                            }
                            perspectiveDragStart = null
                        },
                        onResetTap = {
                            pushState(editorState.copy(horizontalSkew = 0f))
                        }
                    )
                }
            }
        } else if (activeTab == EditorTab.CROP && activeTool == EditorToolId.CROP_ROTATE) {
            // Dedicated Rotate Controls (`Rotate Left -90°`, live angle pill, `Rotate Right +90°`, `Reset`) + Aspect Presets
            val currentAngle = FramingTransformController.quarterTurnsAngleDegrees(editorState.rotationQuarterTurns)
            val framingPreviewAspect = sourcePreview?.let {
                val (pw, ph) = FramingTransformController.computeRotatedDimensions(it.width, it.height, editorState.rotationQuarterTurns)
                pw.toFloat() / max(1, ph).toFloat()
            } ?: 1f

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(appColors.cardFill)
                            .border(1.dp, appColors.border, CircleShape)
                            .clickable {
                                val nextTurns = FramingTransformController.normalizeQuarterTurns(editorState.rotationQuarterTurns - 1)
                                val nextCrop = if (editorState.cropRect.isFull) {
                                    editorState.cropRect
                                } else {
                                    FramingTransformController.rotateCropRectCounterClockwise(editorState.cropRect)
                                }
                                pushState(editorState.copy(rotationQuarterTurns = nextTurns, cropRect = nextCrop))
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Rotate90DegreesCcw,
                            contentDescription = "Rotate Left 90",
                            tint = appColors.textPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text("-90°", color = appColors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(appColors.surfaceElevated)
                            .border(1.dp, appColors.border, CircleShape)
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${currentAngle}°",
                            color = appColors.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(appColors.cardFill)
                            .border(1.dp, appColors.border, CircleShape)
                            .clickable {
                                val nextTurns = FramingTransformController.normalizeQuarterTurns(editorState.rotationQuarterTurns + 1)
                                val nextCrop = if (editorState.cropRect.isFull) {
                                    editorState.cropRect
                                } else {
                                    FramingTransformController.rotateCropRectClockwise(editorState.cropRect)
                                }
                                pushState(editorState.copy(rotationQuarterTurns = nextTurns, cropRect = nextCrop))
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Rotate90DegreesCw,
                            contentDescription = "Rotate Right 90",
                            tint = appColors.textPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text("+90°", color = appColors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }

                    SmallGlassChip(
                        label = "Reset",
                        isActive = currentAngle != 0
                    ) {
                        if (currentAngle != 0) {
                            pushState(editorState.copy(rotationQuarterTurns = 0))
                        }
                    }
                }

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(CropAspectRatio.framingPresets, key = { it.name }) { preset ->
                        val isSelected = editorState.aspectRatio == preset
                        SmallGlassChip(
                            label = preset.label,
                            isActive = isSelected
                        ) {
                            val normAspect = preset.normalizedRatioForImage(framingPreviewAspect)
                            val nextCrop = if (normAspect == null) {
                                editorState.cropRect
                            } else {
                                editorState.cropRect.constrainedToRatio(normAspect)
                            }
                            pushState(editorState.copy(aspectRatio = preset, cropRect = nextCrop))
                        }
                    }
                }
            }
        } else if (activeTab == EditorTab.CROP &&
            (activeTool == EditorToolId.CROP_FREE ||
                activeTool == EditorToolId.CROP_MIRROR ||
                activeTool == EditorToolId.CROP_FLIP_VERTICAL)
        ) {
            // Framing Control Dock (100544.jpg, 100545.jpg):
            // 90° Rotate (left) + -45°..+45° Straighten Ruler Dial (center) + Mirror Flip (right)
            var framingDragStart by remember { mutableStateOf<EditorState?>(null) }
            val framingPreviewAspect = sourcePreview?.let {
                val swap = editorState.rotationQuarterTurns % 2 != 0
                val pw = if (swap) it.height else it.width
                val ph = if (swap) it.width else it.height
                pw.toFloat() / max(1, ph).toFloat()
            } ?: 1f

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = {
                            val nextTurns = FramingTransformController.normalizeQuarterTurns(editorState.rotationQuarterTurns + 1)
                            val nextCrop = if (editorState.cropRect.isFull) {
                                editorState.cropRect
                            } else {
                                FramingTransformController.rotateCropRectClockwise(editorState.cropRect)
                            }
                            pushState(editorState.copy(rotationQuarterTurns = nextTurns, cropRect = nextCrop))
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(appColors.cardFill)
                            .border(1.dp, appColors.border, CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Rotate90DegreesCw,
                            contentDescription = "90° Rotate",
                            tint = appColors.textPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        PrecisionRulerSlider(
                            toolKey = EditorToolId.CROP_STRAIGHTEN,
                            label = "Straighten",
                            value = editorState.straightenDeg,
                            range = -45f..45f,
                            suffix = "°",
                            decimalPrecision = true,
                            onDragStart = {
                                isRulerScrubbing = true
                                framingDragStart = editorState
                            },
                            onValueChange = { deg ->
                                val snapped = if (abs(deg) < 0.8f) 0f else deg
                                editorState = editorState.copy(straightenDeg = snapped.coerceIn(-45f, 45f))
                            },
                            onDragEnd = {
                                isRulerScrubbing = false
                                val startState = framingDragStart
                                if (startState != null && startState != editorState) {
                                    undoStack.add(startState)
                                    if (undoStack.size > 40) undoStack.removeAt(0)
                                    redoStack.clear()
                                }
                                framingDragStart = null
                            },
                            onResetTap = {
                                pushState(editorState.copy(straightenDeg = 0f))
                            }
                        )
                    }

                    SmallGlassChip(
                        label = "Auto",
                        isActive = false
                    ) {
                        val src = sourcePreview ?: return@SmallGlassChip
                        scope.launch {
                            val res = withContext(Dispatchers.Default) {
                                HorizonAndPerspectiveEngine.detectAutoHorizonTilt(src)
                            }
                            if (res.appliedAutoCorrection) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                pushState(editorState.copy(straightenDeg = res.straightenDegrees))
                                askStatusBanner = "Auto-Leveled horizon by ${String.format(Locale.US, "%+.1f", res.straightenDegrees)}°"
                            } else {
                                askStatusBanner = "Horizon already level (0.0°)"
                            }
                        }
                    }

                    IconButton(
                        onClick = {
                            val nextCrop = if (editorState.cropRect.isFull) {
                                editorState.cropRect
                            } else {
                                FramingTransformController.mirrorCropRectHorizontal(editorState.cropRect)
                            }
                            pushState(editorState.copy(mirrorHorizontal = !editorState.mirrorHorizontal, cropRect = nextCrop))
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(if (editorState.mirrorHorizontal) appColors.primaryButtonFill else appColors.cardFill)
                            .border(
                                1.dp,
                                if (editorState.mirrorHorizontal) appColors.primaryButtonFill else appColors.border,
                                CircleShape
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Flip,
                            contentDescription = "Mirror Flip",
                            tint = if (editorState.mirrorHorizontal) appColors.primaryButtonContent else appColors.textPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                // 11 Scrollable Aspect Ratio Presets (`Freestyle`, `Original`, `1:1`, `4:3`, `3:4`, `16:9`, `9:16`, `3:2`, `2:3`, `7:5`, `5:7`)
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(CropAspectRatio.framingPresets, key = { it.name }) { preset ->
                        val isSelected = editorState.aspectRatio == preset
                        SmallGlassChip(
                            label = preset.label,
                            isActive = isSelected
                        ) {
                            val normAspect = preset.normalizedRatioForImage(framingPreviewAspect)
                            val nextCrop = if (normAspect == null) {
                                editorState.cropRect
                            } else {
                                editorState.cropRect.constrainedToRatio(normAspect)
                            }
                            pushState(editorState.copy(aspectRatio = preset, cropRect = nextCrop))
                        }
                    }
                }
            }
        } else if (activeTool == EditorToolId.ADJ_SKY_STYLES) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(SkyStylePreset.entries) { preset ->
                    SmallGlassChip(
                        label = preset.label,
                        isActive = editorState.skyStyle == preset
                    ) {
                        val nextStrength = if (preset == SkyStylePreset.NONE) 0f else editorState.skyStyleStrength.coerceAtLeast(55f)
                        pushState(editorState.copy(skyStyle = preset, skyStyleStrength = nextStrength))
                    }
                }
            }
        }

        // Precision Ruler Dial when a slider control OR non-Original filter is active
        val currentSliderTool = activeTool?.takeIf { it.isSliderControl }
        if (currentSliderTool != null) {
            if (currentSliderTool == EditorToolId.ACT_UNBLUR) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "AI Face & Detail Restoration",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = appColors.textSecondary,
                            fontSize = 11.sp
                        )
                    )
                    SmallGlassChip(
                        label = "2x / 4x HD Split View",
                        isActive = true
                    ) {
                        showUnblurSplitModal = true
                    }
                }
            }
            if (currentSliderTool == EditorToolId.CROP_STRAIGHTEN) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Horizon Leveling & Auto-Fill",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = appColors.textSecondary,
                            fontSize = 11.sp
                        )
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SmallGlassChip(
                            label = "Auto",
                            isActive = false
                        ) {
                            val src = sourcePreview ?: return@SmallGlassChip
                            scope.launch {
                                val res = withContext(Dispatchers.Default) {
                                    HorizonAndPerspectiveEngine.detectAutoHorizonTilt(src)
                                }
                                if (res.appliedAutoCorrection) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    pushState(editorState.copy(straightenDeg = res.straightenDegrees))
                                    askStatusBanner = "Auto-Leveled horizon by ${String.format(Locale.US, "%+.1f", res.straightenDegrees)}°"
                                } else {
                                    askStatusBanner = "Horizon already level (0.0°)"
                                }
                            }
                        }
                        if (abs(editorState.straightenDeg) > 0.05f) {
                            SmallGlassChip(label = "Reset", isActive = false) {
                                pushState(editorState.copy(straightenDeg = 0f))
                            }
                        }
                    }
                }
            }
            key(currentSliderTool) {
                val range = editorState.sliderRange(currentSliderTool)
                val currentVal = editorState.sliderValue(currentSliderTool)
                var dragStartState by remember(currentSliderTool) { mutableStateOf<EditorState?>(null) }

                PrecisionRulerSlider(
                    toolKey = currentSliderTool,
                    label = currentSliderTool.title,
                    value = currentVal,
                    range = range,
                    suffix = if (currentSliderTool == EditorToolId.CROP_STRAIGHTEN) "°" else "",
                    decimalPrecision = currentSliderTool == EditorToolId.CROP_STRAIGHTEN,
                    onDragStart = {
                        isRulerScrubbing = true
                        dragStartState = editorState
                    },
                    onValueChange = { nextVal ->
                        val resolved = if (currentSliderTool == EditorToolId.CROP_STRAIGHTEN && abs(nextVal) < 0.6f) {
                            0f
                        } else {
                            nextVal
                        }
                        editorState = editorState.withSliderValue(currentSliderTool, resolved)
                    },
                    onDragEnd = {
                        isRulerScrubbing = false
                        val startState = dragStartState
                        if (startState != null && startState != editorState) {
                            undoStack.add(startState)
                            if (undoStack.size > 40) undoStack.removeAt(0)
                            redoStack.clear()
                        }
                        dragStartState = null
                    },
                    onResetTap = {
                        pushState(editorState.withSliderValue(currentSliderTool, 0f))
                    }
                )
            }
        } else if (activeTab == EditorTab.FILTERS && editorState.filterPreset != FilterPreset.ORIGINAL) {
            key(editorState.filterPreset) {
                var filterDragStart by remember(editorState.filterPreset) { mutableStateOf<EditorState?>(null) }
                PrecisionRulerSlider(
                    toolKey = editorState.filterPreset,
                    label = "${editorState.filterPreset.label} Strength",
                    value = editorState.filterIntensity * 100f,
                    range = 0f..100f,
                    suffix = "%",
                    onDragStart = {
                        isRulerScrubbing = true
                        filterDragStart = editorState
                    },
                    onValueChange = { pct ->
                        editorState = editorState.copy(filterIntensity = (pct / 100f).coerceIn(0f, 1f))
                    },
                    onDragEnd = {
                        isRulerScrubbing = false
                        val startState = filterDragStart
                        if (startState != null && startState != editorState) {
                            undoStack.add(startState)
                            if (undoStack.size > 40) undoStack.removeAt(0)
                            redoStack.clear()
                        }
                        filterDragStart = null
                    },
                    onResetTap = {
                        pushState(editorState.copy(filterIntensity = 1f))
                    }
                )
            }
        }

        // 4. HORIZONTAL SUB-TOOL / FILTER CARDS CAROUSEL
        SubToolCarousel(
            activeTab = activeTab,
            activeTool = activeTool,
            editorState = editorState,
            miniFilterThumb = miniFilterThumb,
            onSelectAuto = { preset, toolId ->
                activeTool = toolId
                pushState(editorState.withAutoPreset(preset))
            },
            onSelectAutoAdjust = {
                pushState(editorState.toggleAdjustAuto())
            },
            onSelectCropTool = { toolId ->
                when (toolId) {
                    EditorToolId.CROP_ROTATE -> {
                        activeTool = toolId
                        val nextTurns = FramingTransformController.normalizeQuarterTurns(editorState.rotationQuarterTurns + 1)
                        val nextCrop = if (editorState.cropRect.isFull) {
                            editorState.cropRect
                        } else {
                            FramingTransformController.rotateCropRectClockwise(editorState.cropRect)
                        }
                        pushState(editorState.copy(rotationQuarterTurns = nextTurns, cropRect = nextCrop))
                    }
                    EditorToolId.CROP_MIRROR -> {
                        activeTool = toolId
                        val nextCrop = if (editorState.cropRect.isFull) {
                            editorState.cropRect
                        } else {
                            FramingTransformController.mirrorCropRectHorizontal(editorState.cropRect)
                        }
                        pushState(editorState.copy(mirrorHorizontal = !editorState.mirrorHorizontal, cropRect = nextCrop))
                    }
                    EditorToolId.CROP_FLIP_VERTICAL -> {
                        activeTool = toolId
                        val nextCrop = if (editorState.cropRect.isFull) {
                            editorState.cropRect
                        } else {
                            FramingTransformController.mirrorCropRectVertical(editorState.cropRect)
                        }
                        pushState(editorState.copy(mirrorVertical = !editorState.mirrorVertical, cropRect = nextCrop))
                    }
                    EditorToolId.CROP_AUTO_FRAME -> {
                        activeTool = EditorToolId.CROP_FREE
                        val autoCrop = subjectAnalysis?.autoFrameCrop ?: CropRectNorm(0.06f, 0.06f, 0.94f, 0.94f)
                        pushState(editorState.copy(cropRect = autoCrop))
                        askStatusBanner = "Auto Frame snapped to detected subject bounds."
                    }
                    else -> activeTool = toolId
                }
            },
            onSelectTool = { toolId ->
                if (toolId == EditorToolId.ACT_WATERMARK_REMOVER) {
                    activeTool = toolId
                    showWatermarkRemoverSheet = true
                } else if (toolId == EditorToolId.MK_TEXT) {
                    activeTool = toolId
                    if (editorState.textAnnotations.isEmpty()) {
                        val initId = System.nanoTime()
                        selectedTextId = initId
                        pushState(
                            editorState.copy(
                                textAnnotations = listOf(
                                    EditorTextAnnotation(
                                        id = initId,
                                        text = "Tap to enter",
                                        xNorm = 0.5f,
                                        yNorm = 0.5f
                                    )
                                )
                            )
                        )
                    } else {
                        selectedTextId = selectedTextId ?: editorState.textAnnotations.lastOrNull()?.id
                    }
                } else {
                    isEyedropperActive = false
                    activeTool = toolId
                }
            },
            onSelectFilter = { preset ->
                pushState(editorState.copy(filterPreset = preset, filterIntensity = 1f))
            }
        )

        // Row D — Scrollable Primary Category Tab Bar [✨ Ask, Auto, Crop, Adjust, Actions, Markup, Filters] + Pinned 🔍
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LazyRow(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(appColors.cardFill)
                            .border(1.dp, appColors.border, CircleShape)
                            .clickable { showAskSheet = true }
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                    ) {
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = "Ask AI Editor", tint = appColors.textPrimary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Ask", color = appColors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                    }
                }
                items(EditorTab.entries) { tab ->
                    val selected = tab == activeTab
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (selected) appColors.surfaceElevated else Color.Transparent)
                            .border(
                                width = if (selected) 1.dp else 0.dp,
                                color = if (selected) appColors.textPrimary else Color.Transparent,
                                shape = CircleShape
                            )
                            .clickable {
                                when (tab) {
                                    EditorTab.BEAUTY -> {
                                        beautySnapshotBeforeEdit = editorState.beautyParams
                                    }
                                    EditorTab.BOKEH -> {
                                        bokehSnapshotBeforeEdit = editorState.bokehParams
                                        if (!editorState.bokehParams.enabled) {
                                            editorState = editorState.copy(
                                                bokehParams = editorState.bokehParams.copy(enabled = true)
                                            )
                                        }
                                    }
                                    EditorTab.LIGHT_EFFECTS -> {
                                        lightEffectSnapshotBeforeEdit = editorState.lightEffectPreset to editorState.lightEffectIntensity
                                    }
                                    EditorTab.MOSAIC -> {
                                        mosaicSnapshotBeforeEdit = editorState.mosaicStrokes
                                        mosaicStrokeRedoStack.clear()
                                    }
                                    EditorTab.DOODLE -> {
                                        doodleSnapshotBeforeEdit = editorState.doodleStrokes to editorState.markShapes
                                        doodleRedoStack.clear()
                                    }
                                    else -> Unit
                                }
                                isEyedropperActive = false
                                if (tab != EditorTab.DOODLE && tab != EditorTab.MOSAIC && tab != EditorTab.MARKUP) {
                                    doodleZoomScale = 1f
                                    doodlePanOffset = Offset.Zero
                                }
                                activeTab = tab
                                activeTool = defaultToolForTab(tab)
                            }
                            .padding(horizontal = 13.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = tab.label,
                            color = if (selected) appColors.textPrimary else appColors.textSecondary,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Trailing Circular Tool Search (🔍)
            Box(
                modifier = Modifier
                    .padding(end = 16.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(appColors.cardFill)
                    .border(1.dp, appColors.border, CircleShape)
                    .clickable { showToolSearchSheet = true },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.Search, contentDescription = "Search Editor Tools", tint = appColors.textPrimary, modifier = Modifier.size(18.dp))
            }
        }
        }
        }
    }

    // DIALOGS & SHEETS
    if (showWatermarkRemoverSheet) {
        com.example.photo.ui.screens.viewer.WatermarkRemoverSheet(
            item = item,
            onDismiss = { showWatermarkRemoverSheet = false },
            onSaveSuccess = { savedUri, overwroteOriginal ->
                showWatermarkRemoverSheet = false
                if (overwroteOriginal) {
                    onOverwroteOriginal(savedUri)
                } else {
                    onSavedCopy(savedUri)
                }
            }
        )
    }

    if (showWatermarkDialog) {
        com.example.photo.engine.editor.BatchWatermarkDialog(
            items = listOf(item),
            onDismiss = { showWatermarkDialog = false },
            onCompleted = { res ->
                showWatermarkDialog = false
                Toast.makeText(context, "Watermarked copy saved to ${res.folderDisplay}", Toast.LENGTH_LONG).show()
                res.outputUris.firstOrNull()?.let { onSavedCopy(it) }
            },
            onApplyNonBlocking = { config ->
                showWatermarkDialog = false
                isApplyingWatermark = true
                scope.launch {
                    val outUri = com.example.photo.engine.editor.BatchWatermarkStudio.applyWatermarkSingleFast(
                        context = context,
                        item = item,
                        config = config
                    )
                    isApplyingWatermark = false
                    if (outUri != null) {
                        Toast.makeText(context, "Watermark applied", Toast.LENGTH_SHORT).show()
                        onSavedCopy(outUri)
                    } else {
                        Toast.makeText(context, "Unable to export watermarked photo", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    if (showDiscardDialog) {
        ConfirmationDialog(
            title = "Discard unsaved edits?",
            message = "Your non-destructive edits on this image haven't been saved to a copy yet.",
            confirmLabel = "Discard",
            onConfirm = {
                showDiscardDialog = false
                onBackClick()
            },
            onDismiss = { showDiscardDialog = false },
            isDestructive = true
        )
    }

    if (showAllFilesOverwritePrompt) {
        com.example.photo.ui.components.AllFilesAccessOneTimePromptDialog(
            onGrantOnce = {
                showAllFilesOverwritePrompt = false
                runCatching {
                    allFilesAccessOverwriteLauncher.launch(
                        com.example.photo.engine.storage.MediaStorageManager.createAllFilesAccessSettingsIntent(context)
                    )
                }.onFailure {
                    executeOverwriteOriginal()
                }
            },
            onContinueWithStandard = {
                showAllFilesOverwritePrompt = false
                executeOverwriteOriginal()
            },
            onDismiss = {
                showAllFilesOverwritePrompt = false
            }
        )
    }

    if (showAddTextDialog) {
        val appColorsDialog = LocalAppColors.current
        val targetEditId = editingTextAnnotationId
        com.example.photo.ui.components.GlimpseAlertDialog(
            onDismissRequest = {
                editingTextAnnotationId = null
                showAddTextDialog = false
            },
            containerColor = appColorsDialog.surfaceElevated,
            title = {
                Text(
                    text = if (targetEditId != null) "Edit Text" else "Add Text Label",
                    color = appColorsDialog.textPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                OutlinedTextField(
                    value = newTextDraft,
                    onValueChange = { newTextDraft = it },
                    placeholder = { Text("Enter text...", color = appColorsDialog.textMuted) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = appColorsDialog.textPrimary,
                        unfocusedTextColor = appColorsDialog.textPrimary,
                        focusedBorderColor = appColorsDialog.textPrimary,
                        unfocusedBorderColor = appColorsDialog.border
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = newTextDraft.trim()
                        if (trimmed.isNotEmpty()) {
                            if (targetEditId != null) {
                                pushState(
                                    editorState.copy(
                                        textAnnotations = editorState.textAnnotations.map {
                                            if (it.id == targetEditId) it.copy(text = trimmed) else it
                                        }
                                    )
                                )
                            } else {
                                val offsetIdx = editorState.textAnnotations.size
                                val yNorm = (0.5f + (offsetIdx % 4) * 0.08f).coerceAtMost(0.86f)
                                val newId = System.nanoTime()
                                selectedTextId = newId
                                pushState(
                                    editorState.copy(
                                        textAnnotations = editorState.textAnnotations + EditorTextAnnotation(
                                            id = newId,
                                            text = trimmed,
                                            xNorm = 0.5f,
                                            yNorm = yNorm
                                        )
                                    )
                                )
                            }
                        }
                        newTextDraft = ""
                        editingTextAnnotationId = null
                        showAddTextDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = appColorsDialog.primaryButtonFill,
                        contentColor = appColorsDialog.primaryButtonContent
                    )
                ) { Text(if (targetEditId != null) "Save" else "Add") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        editingTextAnnotationId = null
                        showAddTextDialog = false
                    }
                ) { Text("Cancel", color = appColorsDialog.textSecondary) }
            }
        )
    }

    if (showCustomTextBrushDialog) {
        CustomTextPathDialog(
            initialText = customTextBrushPhrase,
            onConfirm = { next ->
                customTextBrushPhrase = next
                showCustomTextBrushDialog = false
            },
            onDismiss = { showCustomTextBrushDialog = false }
        )
    }

    if (showUnblurSplitModal) {
        UnblurRestoreModal(
            item = item,
            onSavedCopy = { fileName ->
                showUnblurSplitModal = false
                Toast.makeText(context, "Saved $fileName to Pictures/Glimpse", Toast.LENGTH_SHORT).show()
            },
            onError = { msg ->
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showUnblurSplitModal = false }
        )
    }

    if (showAskSheet) {
        AskAssistantSheet(
            onDismiss = { showAskSheet = false },
            onSubmitPrompt = { prompt ->
                val result = AskCommandInterpreter.interpret(prompt, editorState)
                pushState(result.updatedState)
                activeTab = result.targetTab
                activeTool = result.targetTool
                askStatusBanner = result.statusMessage
                showAskSheet = false
            }
        )
    }

    if (showToolSearchSheet) {
        ToolSearchOverlaySheet(
            onDismiss = { showToolSearchSheet = false },
            onSelectEntry = { entry ->
                when (entry.tab) {
                    EditorTab.BEAUTY -> beautySnapshotBeforeEdit = editorState.beautyParams
                    EditorTab.BOKEH -> {
                        bokehSnapshotBeforeEdit = editorState.bokehParams
                        if (!editorState.bokehParams.enabled) {
                            editorState = editorState.copy(bokehParams = editorState.bokehParams.copy(enabled = true))
                        }
                    }
                    EditorTab.LIGHT_EFFECTS -> lightEffectSnapshotBeforeEdit = editorState.lightEffectPreset to editorState.lightEffectIntensity
                    EditorTab.MOSAIC -> {
                        mosaicSnapshotBeforeEdit = editorState.mosaicStrokes
                        mosaicStrokeRedoStack.clear()
                    }
                    EditorTab.DOODLE -> {
                        doodleSnapshotBeforeEdit = editorState.doodleStrokes to editorState.markShapes
                        doodleRedoStack.clear()
                    }
                    else -> Unit
                }
                activeTab = entry.tab
                if (entry.filterPreset != null) {
                    activeTool = EditorToolId.FILTERS_BROWSE
                    pushState(editorState.copy(filterPreset = entry.filterPreset, filterIntensity = 1f))
                } else {
                    activeTool = entry.toolId
                }
                showToolSearchSheet = false
            }
        )
    }
}

private fun defaultToolForTab(tab: EditorTab): EditorToolId? = when (tab) {
    EditorTab.AUTO -> EditorToolId.AUTO_ENHANCE
    EditorTab.CROP -> EditorToolId.CROP_FREE
    EditorTab.ADJUST -> EditorToolId.ADJ_EXPOSURE
    EditorTab.BEAUTY -> EditorToolId.BEAUTY_RETOUCH
    EditorTab.BOKEH -> EditorToolId.BOKEH_LENS
    EditorTab.LIGHT_EFFECTS -> EditorToolId.LIGHT_EFFECTS_BROWSE
    EditorTab.MOSAIC -> EditorToolId.MOSAIC_BRUSH
    EditorTab.DOODLE -> EditorToolId.DOODLE_DRAW
    EditorTab.ACTIONS -> EditorToolId.ACT_MAGIC_ERASER
    EditorTab.MARKUP -> EditorToolId.MK_PEN
    EditorTab.FILTERS -> EditorToolId.FILTERS_BROWSE
}

@Composable
private fun SmallGlassChip(
    label: String,
    isActive: Boolean,
    onClick: () -> Unit
) {
    val appColors = LocalAppColors.current
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (isActive) appColors.primaryButtonFill else appColors.cardFill)
            .border(1.dp, if (isActive) appColors.primaryButtonFill else appColors.border, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            color = if (isActive) appColors.primaryButtonContent else appColors.textPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun BrushSizeChips(sizeLevel: Int, onChange: (Int) -> Unit) {
    val appColors = LocalAppColors.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf(0 to "S", 1 to "M", 2 to "L").forEach { (lvl, lbl) ->
            val isActive = sizeLevel == lvl
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(if (isActive) appColors.primaryButtonFill else appColors.cardFill)
                    .border(1.dp, if (isActive) appColors.primaryButtonFill else appColors.border, CircleShape)
                    .clickable { onChange(lvl) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = lbl,
                    color = if (isActive) appColors.primaryButtonContent else appColors.textPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun StraightenGridOverlayCanvas(
    straightenDeg: Float
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val gridLineColor = Color.White.copy(alpha = 0.34f)
        val levelColor = if (abs(straightenDeg) < 0.1f) Color(0xFF34D399) else Color(0xFF38BDF8)

        // 3x3 Rule-of-Thirds fine grid while leveling
        for (idx in 1..2) {
            val x = (w * idx) / 3f
            val y = (h * idx) / 3f
            drawLine(gridLineColor, Offset(x, 0f), Offset(x, h), strokeWidth = 1.dp.toPx())
            drawLine(gridLineColor, Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
        }
        // Center horizon spirit-level guide line + center tick
        val midY = h * 0.5f
        val midX = w * 0.5f
        drawLine(
            color = levelColor.copy(alpha = 0.88f),
            start = Offset(w * 0.12f, midY),
            end = Offset(w * 0.88f, midY),
            strokeWidth = 1.5.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawLine(
            color = levelColor,
            start = Offset(midX, midY - 8.dp.toPx()),
            end = Offset(midX, midY + 8.dp.toPx()),
            strokeWidth = 1.8.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun PrecisionRulerSlider(
    toolKey: Any = Unit,
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    suffix: String,
    decimalPrecision: Boolean = false,
    onDragStart: () -> Unit,
    onValueChange: (Float) -> Unit,
    onDragEnd: () -> Unit,
    onResetTap: () -> Unit
) {
    val appColors = LocalAppColors.current
    val haptic = LocalHapticFeedback.current
    val span = (range.endInclusive - range.start).coerceAtLeast(1f)
    val latestValue by rememberUpdatedState(value)
    val latestOnDragStart by rememberUpdatedState(onDragStart)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val latestOnDragEnd by rememberUpdatedState(onDragEnd)
    val latestOnResetTap by rememberUpdatedState(onResetTap)

    var isActivelyDragging by remember(toolKey) { mutableStateOf(false) }
    var lastHapticStep by remember(toolKey) { mutableIntStateOf(value.roundToInt()) }

    val formattedValue = if (decimalPrecision) {
        val rounded = (value * 10f).roundToInt() / 10f
        if (abs(rounded) < 0.05f) "0.0$suffix" else "${String.format(Locale.US, "%+.1f", rounded)}$suffix"
    } else {
        "${value.roundToInt()}$suffix"
    }

    val graduationLabels: List<Pair<Float, String>> = remember(range.start, range.endInclusive, suffix, decimalPrecision) {
        val s = range.start
        val e = range.endInclusive
        when {
            s == 0f && e == 100f -> listOf(
                0.00f to "0",
                0.25f to "25",
                0.50f to "50",
                0.75f to "75",
                1.00f to "100"
            )
            s == -100f && e == 100f -> listOf(
                0.00f to "-100",
                0.25f to "-50",
                0.50f to "0",
                0.75f to "+50",
                1.00f to "+100"
            )
            s == -45f && e == 45f -> listOf(
                0.00f to "-45°",
                0.25f to "-22°",
                0.50f to "0°",
                0.75f to "+22°",
                1.00f to "+45°"
            )
            else -> {
                val mid = (s + e) * 0.5f
                listOf(
                    0f to "${s.roundToInt()}$suffix",
                    0.5f to "${mid.roundToInt()}$suffix",
                    1f to "${e.roundToInt()}$suffix"
                )
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = label, color = appColors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = formattedValue,
                    color = appColors.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(appColors.surfaceElevated)
                        .pointerInput(toolKey) {
                            detectTapGestures(onDoubleTap = { latestOnResetTap() })
                        }
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                )
                if (abs(value) > if (decimalPrecision) 0.05f else 0.4f) {
                    Text(
                        text = "Reset",
                        color = appColors.textSecondary,
                        fontSize = 11.sp,
                        modifier = Modifier.clickable(onClick = { latestOnResetTap() })
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(62.dp)
        ) {
            val density = LocalDensity.current
            val trackW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
            val normVal = ((value - range.start) / span).coerceIn(0f, 1f)
            val zeroNorm = ((0f - range.start) / span).coerceIn(0f, 1f)

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .align(Alignment.Center)
                    .pointerInput(toolKey) {
                        detectTapGestures(onDoubleTap = { latestOnResetTap() })
                    }
                    .pointerInput(toolKey, range, decimalPrecision) {
                        var anchorValue = latestValue
                        var cumulativeDeltaPx = 0f
                        detectDragGestures(
                            onDragStart = {
                                anchorValue = latestValue
                                cumulativeDeltaPx = 0f
                                lastHapticStep = anchorValue.roundToInt()
                                isActivelyDragging = true
                                latestOnDragStart()
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                cumulativeDeltaPx += dragAmount.x
                                val deltaVal = (cumulativeDeltaPx / size.width.toFloat().coerceAtLeast(1f)) * span
                                val rawNext = (anchorValue + deltaVal).coerceIn(range.start, range.endInclusive)
                                val quantized = if (decimalPrecision) ((rawNext * 10f).roundToInt() / 10f) else rawNext
                                val intStep = quantized.roundToInt()
                                val stepInterval = if (decimalPrecision) 1 else 5
                                if (abs(intStep - lastHapticStep) >= stepInterval) {
                                    lastHapticStep = intStep
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                latestOnValueChange(quantized)
                            },
                            onDragEnd = {
                                isActivelyDragging = false
                                latestOnDragEnd()
                            },
                            onDragCancel = {
                                isActivelyDragging = false
                                latestOnDragEnd()
                            }
                        )
                    }
            ) {
                val tickCount = 36
                val centerPx = size.height * 0.42f

                for (i in 0..tickCount) {
                    val tx = (i / tickCount.toFloat()) * size.width
                    val isMajor = i % 9 == 0
                    val halfH = if (isMajor) 9.dp.toPx() else 4.5.dp.toPx()
                    val inActiveSpan = if (range.start < 0f) {
                        val tNorm = i / tickCount.toFloat()
                        (tNorm in min(zeroNorm, normVal)..max(zeroNorm, normVal))
                    } else {
                        (i / tickCount.toFloat()) <= normVal
                    }
                    drawLine(
                        color = if (inActiveSpan) appColors.textPrimary else appColors.textMuted.copy(alpha = 0.45f),
                        start = Offset(tx, centerPx - halfH),
                        end = Offset(tx, centerPx + halfH),
                        strokeWidth = if (isMajor) 1.6.dp.toPx() else 1.dp.toPx()
                    )
                }

                // Thumb indicator needle
                val thumbX = (normVal * size.width).coerceIn(1.dp.toPx(), size.width - 1.dp.toPx())
                drawLine(
                    color = Color(0xFF38BDF8),
                    start = Offset(thumbX, 0f),
                    end = Offset(thumbX, centerPx + 11.dp.toPx()),
                    strokeWidth = 2.6.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // Floating Live Numeric Pill directly above active thumb needle while scrubbing (`103420.jpg`)
            if (isActivelyDragging) {
                val thumbPx = (normVal * trackW).coerceIn(with(density) { 22.dp.toPx() }, trackW - with(density) { 22.dp.toPx() })
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset { IntOffset((thumbPx - with(density) { 20.dp.toPx() }).roundToInt(), 0) }
                        .clip(CircleShape)
                        .background(Color(0xFF38BDF8))
                        .padding(horizontal = 7.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = formattedValue,
                        color = Color.Black,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Numeric Scale Graduations (`0, 25, 50, 75, 100` or `-100, -50, 0, +50, +100`)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
            ) {
                graduationLabels.forEach { (normPos, lbl) ->
                    val halfLblPx = with(density) { 14.dp.toPx() }
                    val xPx = (normPos * trackW - halfLblPx).coerceIn(0f, (trackW - halfLblPx * 2f).coerceAtLeast(0f))
                    Text(
                        text = lbl,
                        color = appColors.textMuted.copy(alpha = 0.85f),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.offset { IntOffset(xPx.roundToInt(), 0) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SubToolCarousel(
    activeTab: EditorTab,
    activeTool: EditorToolId?,
    editorState: EditorState,
    miniFilterThumb: Bitmap?,
    onSelectAuto: (AutoEnhancePreset, EditorToolId) -> Unit,
    onSelectAutoAdjust: () -> Unit,
    onSelectCropTool: (EditorToolId) -> Unit,
    onSelectTool: (EditorToolId) -> Unit,
    onSelectFilter: (FilterPreset) -> Unit
) {
    when (activeTab) {
        EditorTab.AUTO -> {
            val autoTools = listOf(
                Triple(AutoEnhancePreset.ENHANCE, EditorToolId.AUTO_ENHANCE, Icons.Outlined.AutoFixHigh),
                Triple(AutoEnhancePreset.DYNAMIC, EditorToolId.AUTO_DYNAMIC, Icons.Outlined.WbSunny),
                Triple(AutoEnhancePreset.AI_ENHANCE, EditorToolId.AUTO_AI_ENHANCE, Icons.Outlined.AutoAwesome)
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(autoTools) { (preset, toolId, icon) ->
                    val isSelected = editorState.autoPreset == preset
                    EditorSquareCard(
                        title = preset.label,
                        icon = icon,
                        selected = isSelected,
                        onClick = {
                            val targetPreset = if (isSelected) AutoEnhancePreset.NONE else preset
                            onSelectAuto(targetPreset, toolId)
                        }
                    )
                }
            }
        }

        EditorTab.CROP -> {
            val cropTools = listOf(
                EditorToolId.CROP_FREE to Icons.Outlined.Crop,
                EditorToolId.CROP_STRAIGHTEN to Icons.Outlined.Straighten,
                EditorToolId.CROP_ROTATE to Icons.Outlined.Rotate90DegreesCw,
                EditorToolId.CROP_PERSPECTIVE to Icons.Outlined.Transform,
                EditorToolId.CROP_AUTO_FRAME to Icons.Outlined.CropFree,
                EditorToolId.CROP_MIRROR to Icons.Outlined.Flip,
                EditorToolId.CROP_FLIP_VERTICAL to Icons.Outlined.SwapVert
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(cropTools) { (toolId, icon) ->
                    val badge = when (toolId) {
                        EditorToolId.CROP_STRAIGHTEN -> editorState.straightenDeg.takeIf { abs(it) > 0.3f }?.let { "${it.roundToInt()}°" }
                        EditorToolId.CROP_MIRROR -> if (editorState.mirrorHorizontal) "Flipped" else null
                        EditorToolId.CROP_FLIP_VERTICAL -> if (editorState.mirrorVertical) "Flipped" else null
                        EditorToolId.CROP_PERSPECTIVE -> if (!editorState.perspectiveQuad.isIdentity) "Warped" else null
                        else -> null
                    }
                    EditorSquareCard(
                        title = toolId.title,
                        icon = icon,
                        selected = activeTool == toolId,
                        valueBadge = badge,
                        onClick = { onSelectCropTool(toolId) }
                    )
                }
            }
        }

        EditorTab.ADJUST -> {
            val adjustTools = listOf(
                EditorToolId.ADJ_AUTO to Icons.Outlined.AutoAwesome,
                EditorToolId.ADJ_EXPOSURE to Icons.Outlined.Exposure,
                EditorToolId.ADJ_BRIGHTNESS to Icons.Outlined.Brightness6,
                EditorToolId.ADJ_CONTRAST to Icons.Outlined.Contrast,
                EditorToolId.ADJ_HIGHLIGHTS to Icons.Outlined.Highlight,
                EditorToolId.ADJ_SHADOWS to Icons.Outlined.Tonality,
                EditorToolId.ADJ_SATURATION to Icons.Outlined.Palette,
                EditorToolId.ADJ_VIBRANCE to Icons.Outlined.AutoFixHigh,
                EditorToolId.ADJ_WARMTH to Icons.Outlined.Thermostat,
                EditorToolId.ADJ_TONE to Icons.Outlined.Tune,
                EditorToolId.ADJ_SHARPNESS to Icons.Outlined.CenterFocusStrong,
                EditorToolId.ADJ_FADING to Icons.Outlined.FilterBAndW,
                EditorToolId.ADJ_VIGNETTE to Icons.Outlined.Vignette,
                EditorToolId.ADJ_ENHANCE to Icons.Outlined.Flare,
                EditorToolId.ADJ_DEHAZE to Icons.Outlined.WbSunny,
                EditorToolId.ADJ_PORTRAIT_LIGHT to Icons.Outlined.Face,
                EditorToolId.ADJ_WHITE_POINT to Icons.Outlined.WbSunny,
                EditorToolId.ADJ_BLACK_POINT to Icons.Outlined.FilterBAndW,
                EditorToolId.ADJ_TINT to Icons.Outlined.InvertColors,
                EditorToolId.ADJ_SKIN_TONE to Icons.Outlined.Face,
                EditorToolId.ADJ_BLUE_TONE to Icons.Outlined.PhotoFilter,
                EditorToolId.ADJ_SKY_STYLES to Icons.Outlined.Gradient,
                EditorToolId.ADJ_LIGHT_LEAKS to Icons.Outlined.Flare,
                EditorToolId.ADJ_GRAIN to Icons.Outlined.Grain,
                EditorToolId.ADJ_HALATION to Icons.Outlined.Flare,
                EditorToolId.ADJ_NOISE to Icons.Outlined.Tune
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(adjustTools) { (toolId, icon) ->
                    val isAuto = toolId == EditorToolId.ADJ_AUTO
                    val v = editorState.sliderValue(toolId)
                    EditorSquareCard(
                        title = toolId.title,
                        icon = icon,
                        selected = if (isAuto) editorState.adjustAutoEnabled else activeTool == toolId,
                        valueBadge = when {
                            isAuto && editorState.adjustAutoEnabled -> "ON"
                            !isAuto && abs(v) > 0.5f -> "${v.roundToInt()}"
                            else -> null
                        },
                        onClick = {
                            if (isAuto) {
                                onSelectAutoAdjust()
                            } else {
                                onSelectTool(toolId)
                            }
                        }
                    )
                }
            }
        }

        EditorTab.ACTIONS -> {
            val actionTools = listOf(
                EditorToolId.ACT_MAGIC_ERASER to Icons.Outlined.AutoFixHigh,
                EditorToolId.ACT_WATERMARK_REMOVER to Icons.Outlined.CleaningServices,
                EditorToolId.ACT_UNBLUR to Icons.Outlined.Deblur,
                EditorToolId.ACT_TOUCH_UP to Icons.Outlined.Healing,
                EditorToolId.ACT_MOVE to Icons.Outlined.OpenWith,
                EditorToolId.ACT_PORTRAIT_BLUR to Icons.Outlined.BlurOn,
                EditorToolId.ACT_POP to Icons.Outlined.CenterFocusStrong,
                EditorToolId.ACT_SHARPEN to Icons.Outlined.Tune,
                EditorToolId.ACT_DENOISE to Icons.Outlined.PhotoFilter
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(actionTools) { (toolId, icon) ->
                    val v = editorState.sliderValue(toolId)
                    val badge = when {
                        toolId == EditorToolId.ACT_MAGIC_ERASER && editorState.magicEraseStrokes.isNotEmpty() -> "${editorState.magicEraseStrokes.size}"
                        toolId.isSliderControl && abs(v) > 0.5f -> "${v.roundToInt()}"
                        else -> null
                    }
                    EditorSquareCard(
                        title = toolId.title,
                        icon = icon,
                        selected = activeTool == toolId,
                        valueBadge = badge,
                        onClick = { onSelectTool(toolId) }
                    )
                }
            }
        }

        EditorTab.MARKUP -> {
            val markupTools = listOf(
                EditorToolId.MK_PEN to Icons.Outlined.Edit,
                EditorToolId.MK_HIGHLIGHTER to Icons.Outlined.Draw,
                EditorToolId.MK_REDACT to Icons.Outlined.PrivacyTip,
                EditorToolId.MK_ERASER to Icons.AutoMirrored.Outlined.Backspace,
                EditorToolId.MK_TEXT to Icons.Outlined.TextFields
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(markupTools) { (toolId, icon) ->
                    val badge = when (toolId) {
                        EditorToolId.MK_TEXT -> editorState.textAnnotations.takeIf { it.isNotEmpty() }?.let { "${it.size}" }
                        else -> null
                    }
                    EditorSquareCard(
                        title = toolId.title,
                        icon = icon,
                        selected = activeTool == toolId,
                        valueBadge = badge,
                        onClick = { onSelectTool(toolId) }
                    )
                }
            }
        }

        EditorTab.FILTERS -> {
            val appColorsFilters = LocalAppColors.current
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(FilterPreset.entries) { preset ->
                    val selected = editorState.filterPreset == preset
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .widthIn(min = 68.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onSelectFilter(preset) }
                            .padding(horizontal = 2.dp, vertical = 2.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(appColorsFilters.cardFill)
                                .border(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) appColorsFilters.textPrimary else appColorsFilters.border,
                                    shape = RoundedCornerShape(14.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (miniFilterThumb != null && !miniFilterThumb.isRecycled) {
                                Image(
                                    bitmap = miniFilterThumb.asImageBitmap(),
                                    contentDescription = preset.label,
                                    contentScale = ContentScale.Crop,
                                    colorFilter = ColorFilter.colorMatrix(ColorMatrix(preset.colorMatrix20())),
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(Icons.Outlined.Brush, contentDescription = null, tint = appColorsFilters.textPrimary)
                            }
                        }
                        Spacer(modifier = Modifier.height(5.dp))
                        Text(
                            text = preset.label,
                            color = if (selected) appColorsFilters.textPrimary else appColorsFilters.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        EditorTab.BEAUTY, EditorTab.BOKEH, EditorTab.LIGHT_EFFECTS, EditorTab.MOSAIC, EditorTab.DOODLE -> Unit
    }
}

@Composable
private fun EditorSquareCard(
    title: String,
    icon: ImageVector,
    selected: Boolean,
    valueBadge: String? = null,
    onClick: () -> Unit
) {
    val appColors = LocalAppColors.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .widthIn(min = 74.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(if (selected) appColors.surfaceElevated else appColors.cardFill)
                .border(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) appColors.textPrimary else appColors.border,
                    shape = RoundedCornerShape(16.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = appColors.textPrimary,
                modifier = Modifier.size(22.dp)
            )
            if (valueBadge != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(3.dp)
                        .clip(CircleShape)
                        .background(appColors.primaryButtonFill)
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                ) {
                    Text(valueBadge, color = appColors.primaryButtonContent, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = title,
            color = if (selected) appColors.textPrimary else appColors.textSecondary,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun CropOverlayCanvas(
    cropRect: CropRectNorm,
    aspectRatio: CropAspectRatio,
    sourceAspect: Float,
    onCropChanged: (CropRectNorm) -> Unit,
    onCommitGesture: (EditorState) -> Unit,
    currentStateProvider: () -> EditorState
) {
    var activeHandle by remember { mutableStateOf(CropHandle.NONE) }
    var gestureStartState by remember { mutableStateOf<EditorState?>(null) }

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(aspectRatio, sourceAspect) {
                detectDragGestures(
                    onDragStart = { start ->
                        gestureStartState = currentStateProvider()
                        val nx = start.x / size.width
                        val ny = start.y / size.height
                        activeHandle = CropRectNorm.detectHandle(currentStateProvider().cropRect, nx, ny)
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val dx = dragAmount.x / size.width
                        val dy = dragAmount.y / size.height
                        val cur = currentStateProvider().cropRect
                        val targetRatio = aspectRatio.normalizedRatioForImage(sourceAspect)
                        val finalCrop = CropRectNorm.applyDrag(cur, activeHandle, dx, dy, targetRatio)
                        onCropChanged(finalCrop)
                    },
                    onDragEnd = {
                        val before = gestureStartState
                        if (before != null && before != currentStateProvider()) {
                            onCommitGesture(before)
                        }
                        activeHandle = CropHandle.NONE
                        gestureStartState = null
                    },
                    onDragCancel = {
                        activeHandle = CropHandle.NONE
                        gestureStartState = null
                    }
                )
            }
    ) {
        val l = cropRect.left * size.width
        val t = cropRect.top * size.height
        val r = cropRect.right * size.width
        val b = cropRect.bottom * size.height
        val midX = (l + r) * 0.5f
        val midY = (t + b) * 0.5f

        // Dim outside crop region
        val scrim = Color(0x99000000)
        drawRect(scrim, Offset.Zero, Size(size.width, t))
        drawRect(scrim, Offset(0f, b), Size(size.width, size.height - b))
        drawRect(scrim, Offset(0f, t), Size(l, b - t))
        drawRect(scrim, Offset(r, t), Size(size.width - r, b - t))

        // Crop border & rule-of-thirds grid
        drawRect(Color.White, Offset(l, t), Size(r - l, b - t), style = Stroke(width = 1.5.dp.toPx()))
        for (k in 1..2) {
            val vx = l + (r - l) * (k / 3f)
            val hy = t + (b - t) * (k / 3f)
            drawLine(Color.White.copy(alpha = 0.35f), Offset(vx, t), Offset(vx, b), strokeWidth = 1.dp.toPx())
            drawLine(Color.White.copy(alpha = 0.35f), Offset(l, hy), Offset(r, hy), strokeWidth = 1.dp.toPx())
        }

        // Interactive Blue Corner L-Bracket handles (4) + Edge midpoints (100544.jpg, 100545.jpg)
        val bracketBlue = Color(0xFF38BDF8)
        val handleLen = 20.dp.toPx()
        val strokeW = 3.5.dp.toPx()
        listOf(
            Offset(l, t) to Pair(Offset(l + handleLen, t), Offset(l, t + handleLen)),
            Offset(r, t) to Pair(Offset(r - handleLen, t), Offset(r, t + handleLen)),
            Offset(r, b) to Pair(Offset(r - handleLen, b), Offset(r, b - handleLen)),
            Offset(l, b) to Pair(Offset(l + handleLen, b), Offset(l, b - handleLen))
        ).forEach { (corner, ends) ->
            drawLine(bracketBlue, corner, ends.first, strokeWidth = strokeW, cap = StrokeCap.Round)
            drawLine(bracketBlue, corner, ends.second, strokeWidth = strokeW, cap = StrokeCap.Round)
        }

        // Edge midpoint handles (4 -> total 8 handles)
        val edgeBarHalf = 11.dp.toPx().coerceAtMost(((r - l) * 0.2f).coerceAtLeast(4f))
        val vEdgeBarHalf = 11.dp.toPx().coerceAtMost(((b - t) * 0.2f).coerceAtLeast(4f))
        drawLine(bracketBlue, Offset(midX - edgeBarHalf, t), Offset(midX + edgeBarHalf, t), strokeWidth = strokeW, cap = StrokeCap.Round)
        drawLine(bracketBlue, Offset(midX - edgeBarHalf, b), Offset(midX + edgeBarHalf, b), strokeWidth = strokeW, cap = StrokeCap.Round)
        drawLine(bracketBlue, Offset(l, midY - vEdgeBarHalf), Offset(l, midY + vEdgeBarHalf), strokeWidth = strokeW, cap = StrokeCap.Round)
        drawLine(bracketBlue, Offset(r, midY - vEdgeBarHalf), Offset(r, midY + vEdgeBarHalf), strokeWidth = strokeW, cap = StrokeCap.Round)
    }
}

@Composable
private fun PerspectiveOverlayCanvas(
    quad: PerspectiveQuad,
    sourceBitmap: Bitmap,
    draggingCorner: PerspectiveCorner?,
    onDraggingCornerChange: (PerspectiveCorner?) -> Unit,
    onQuadChanged: (PerspectiveQuad) -> Unit,
    onGestureStart: () -> Unit
) {
    var liveQuad by remember(quad) { mutableStateOf(quad) }

    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { start ->
                            onGestureStart()
                            val nx = start.x / size.width
                            val ny = start.y / size.height
                            val corners = mapOf(
                                PerspectiveCorner.TL to liveQuad.tl,
                                PerspectiveCorner.TR to liveQuad.tr,
                                PerspectiveCorner.BR to liveQuad.br,
                                PerspectiveCorner.BL to liveQuad.bl
                            )
                            val closest = corners.minByOrNull { (_, p) ->
                                val dx = p.x - nx
                                val dy = p.y - ny
                                dx * dx + dy * dy
                            }?.key
                            onDraggingCornerChange(closest)
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val corner = draggingCorner ?: return@detectDragGestures
                            val dx = dragAmount.x / size.width
                            val dy = dragAmount.y / size.height
                            val updated = when (corner) {
                                PerspectiveCorner.TL -> liveQuad.copy(tl = NormalizedPoint((liveQuad.tl.x + dx).coerceIn(0f, 0.9f), (liveQuad.tl.y + dy).coerceIn(0f, 0.9f)))
                                PerspectiveCorner.TR -> liveQuad.copy(tr = NormalizedPoint((liveQuad.tr.x + dx).coerceIn(0.1f, 1f), (liveQuad.tr.y + dy).coerceIn(0f, 0.9f)))
                                PerspectiveCorner.BR -> liveQuad.copy(br = NormalizedPoint((liveQuad.br.x + dx).coerceIn(0.1f, 1f), (liveQuad.br.y + dy).coerceIn(0.1f, 1f)))
                                PerspectiveCorner.BL -> liveQuad.copy(bl = NormalizedPoint((liveQuad.bl.x + dx).coerceIn(0f, 0.9f), (liveQuad.bl.y + dy).coerceIn(0.1f, 1f)))
                            }
                            liveQuad = updated
                            onQuadChanged(updated)
                        },
                        onDragEnd = { onDraggingCornerChange(null) },
                        onDragCancel = { onDraggingCornerChange(null) }
                    )
                }
        ) {
            val pts = listOf(liveQuad.tl, liveQuad.tr, liveQuad.br, liveQuad.bl).map {
                Offset(it.x * size.width, it.y * size.height)
            }
            val quadPath = Path().apply {
                moveTo(pts[0].x, pts[0].y)
                lineTo(pts[1].x, pts[1].y)
                lineTo(pts[2].x, pts[2].y)
                lineTo(pts[3].x, pts[3].y)
                close()
            }
            drawPath(quadPath, color = Color.White, style = Stroke(width = 2.dp.toPx()))
            pts.forEach { pt ->
                drawCircle(color = Color.White, radius = 9.dp.toPx(), center = pt)
                drawCircle(color = Color.Black, radius = 4.dp.toPx(), center = pt)
            }
        }

        // Zoomed 2.2x Loupe Magnifier while dragging a keystone corner
        if (draggingCorner != null) {
            val pt = when (draggingCorner) {
                PerspectiveCorner.TL -> liveQuad.tl
                PerspectiveCorner.TR -> liveQuad.tr
                PerspectiveCorner.BR -> liveQuad.br
                PerspectiveCorner.BL -> liveQuad.bl
            }
            val alignRight = pt.x < 0.5f
            Box(
                modifier = Modifier
                    .align(if (alignRight) Alignment.TopEnd else Alignment.TopStart)
                    .padding(12.dp)
                    .size(92.dp)
                    .clip(CircleShape)
                    .background(Color.Black)
                    .border(2.dp, Color.White, CircleShape)
            ) {
                val imgW = sourceBitmap.width
                val imgH = sourceBitmap.height
                val cropSide = (min(imgW, imgH) * 0.18f).roundToInt().coerceAtLeast(32)
                val cx = (pt.x * imgW).roundToInt()
                val cy = (pt.y * imgH).roundToInt()
                val sx = (cx - cropSide / 2).coerceIn(0, max(0, imgW - cropSide))
                val sy = (cy - cropSide / 2).coerceIn(0, max(0, imgH - cropSide))
                val sw = min(cropSide, imgW - sx).coerceAtLeast(1)
                val sh = min(cropSide, imgH - sy).coerceAtLeast(1)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawImage(
                        image = sourceBitmap.asImageBitmap(),
                        srcOffset = IntOffset(sx, sy),
                        srcSize = IntSize(sw, sh),
                        dstOffset = IntOffset.Zero,
                        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt())
                    )
                    // Crosshair center target
                    drawLine(Color.White, Offset(size.width * 0.5f, 0f), Offset(size.width * 0.5f, size.height), strokeWidth = 1.dp.toPx())
                    drawLine(Color.White, Offset(0f, size.height * 0.5f), Offset(size.width, size.height * 0.5f), strokeWidth = 1.dp.toPx())
                }
            }
        }
    }
}

@Composable
private fun AskAssistantSheet(
    onDismiss: () -> Unit,
    onSubmitPrompt: (String) -> Unit
) {
    val appColors = LocalAppColors.current
    var query by remember { mutableStateOf("") }
    com.example.photo.ui.components.GlimpseAlertDialog(
        onDismissRequest = onDismiss,
        containerColor = appColors.surfaceElevated,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = appColors.textPrimary, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Ask AI Editor", color = appColors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Describe an edit (e.g., \"Blur background\")", color = appColors.textMuted) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = appColors.textPrimary,
                        unfocusedTextColor = appColors.textPrimary,
                        focusedBorderColor = appColors.textPrimary,
                        unfocusedBorderColor = appColors.border
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AskCommandInterpreter.quickPrompts.forEach { cmd ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = appColors.cardFill,
                            border = BorderStroke(1.dp, appColors.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSubmitPrompt(cmd) }
                        ) {
                            Text(
                                text = cmd,
                                color = appColors.textPrimary,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = query.isNotBlank(),
                onClick = { onSubmitPrompt(query) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = appColors.primaryButtonFill,
                    contentColor = appColors.primaryButtonContent
                )
            ) { Text("Apply") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = appColors.textSecondary) }
        }
    )
}

@Composable
private fun ToolSearchOverlaySheet(
    onDismiss: () -> Unit,
    onSelectEntry: (com.example.photo.engine.editor.SearchableToolEntry) -> Unit
) {
    val appColors = LocalAppColors.current
    var query by remember { mutableStateOf("") }
    val results = remember(query) { EditorToolId.searchTools(query) }

    com.example.photo.ui.components.GlimpseAlertDialog(
        onDismissRequest = onDismiss,
        containerColor = appColors.surfaceElevated,
        title = {
            Text("Search Editor Tools", color = appColors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Perspective, Magic Eraser, Skin tone...", color = appColors.textMuted) },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = appColors.textSecondary) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = appColors.textPrimary,
                        unfocusedTextColor = appColors.textPrimary,
                        focusedBorderColor = appColors.textPrimary,
                        unfocusedBorderColor = appColors.border
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(results) { entry ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(appColors.cardFill)
                                .border(1.dp, appColors.borderSubtle, RoundedCornerShape(12.dp))
                                .clickable { onSelectEntry(entry) }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(entry.title, color = appColors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text(entry.subtitle, color = appColors.textSecondary, fontSize = 11.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = appColors.textSecondary) }
        }
    )
}

@Composable
private fun EditorBrushCanvasOverlay(
    strokeMode: StrokeMode,
    brushWidthNorm: Float,
    colorArgb: Int,
    pendingEraseMaskAll: List<EditorStroke>,
    zoomScale: Float,
    panOffset: Offset,
    onZoomPanChange: (Float, Offset) -> Unit,
    onCommitStroke: (EditorStroke) -> Unit
) {
    val density = LocalDensity.current
    var currentPathPts by remember { mutableStateOf<List<NormalizedPoint>>(emptyList()) }
    val latestBrushWidthNorm by rememberUpdatedState(brushWidthNorm)
    val latestStrokeMode by rememberUpdatedState(strokeMode)
    val latestMarkupColor by rememberUpdatedState(colorArgb)
    val latestZoomScale by rememberUpdatedState(zoomScale)
    val latestPanOffset by rememberUpdatedState(panOffset)

    BoxWithConstraints(modifier = Modifier.fillMaxSize().clipToBounds()) {
        val boxW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val boxH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = zoomScale
                    scaleY = zoomScale
                    translationX = panOffset.x
                    translationY = panOffset.y
                }
        ) {
            val minDim = min(size.width, size.height)
            val activeStrokes = if (strokeMode == StrokeMode.MAGIC_ERASE_MASK) pendingEraseMaskAll else emptyList()
            (activeStrokes + listOfNotNull(
                currentPathPts.takeIf { it.isNotEmpty() }?.let {
                    EditorStroke(0L, strokeMode, colorArgb, brushWidthNorm, it)
                }
            )).forEach { stroke ->
                val path = Path()
                stroke.points.forEachIndexed { idx, p ->
                    val px = p.x * size.width
                    val py = p.y * size.height
                    if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                val drawColor = when (stroke.mode) {
                    StrokeMode.MAGIC_ERASE_MASK -> Color(0x88EF4444)
                    StrokeMode.TOUCH_UP_MASK -> Color(0x8893C5FD)
                    StrokeMode.HIGHLIGHTER -> Color(stroke.colorArgb).copy(alpha = 0.45f)
                    StrokeMode.REDACT_BLACK -> Color.Black
                    StrokeMode.REDACT_PIXELATE -> Color(0x9952525B)
                    StrokeMode.PEN -> Color(stroke.colorArgb)
                }
                drawPath(
                    path = path,
                    color = drawColor,
                    style = Stroke(
                        width = (stroke.strokeWidthNorm * minDim).coerceAtLeast(6f),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(boxW, boxH) {
                    awaitBrushDrawOrZoomPan(
                        boxW = boxW,
                        boxH = boxH,
                        getZoom = { latestZoomScale },
                        getPan = { latestPanOffset },
                        onZoomPanChange = onZoomPanChange,
                        onStartPoint = { pt -> currentPathPts = listOf(pt) },
                        onMovePoint = { pt -> currentPathPts = currentPathPts + pt },
                        onCommitStroke = { cancelledForPinch ->
                            val pts = currentPathPts
                            if (!cancelledForPinch && pts.isNotEmpty()) {
                                onCommitStroke(
                                    EditorStroke(
                                        id = System.nanoTime(),
                                        mode = latestStrokeMode,
                                        colorArgb = latestMarkupColor,
                                        strokeWidthNorm = latestBrushWidthNorm,
                                        points = pts
                                    )
                                )
                            }
                            currentPathPts = emptyList()
                        },
                        onCancelStroke = { currentPathPts = emptyList() }
                    )
                }
        )
    }
}

@Composable
private fun EditorEraserCanvasOverlay(
    eraserRadiusNorm: Float,
    zoomScale: Float,
    panOffset: Offset,
    currentStrokesProvider: () -> List<EditorStroke>,
    currentStateProvider: () -> EditorState,
    onZoomPanChange: (Float, Offset) -> Unit,
    onUpdateMarkupStrokes: (List<EditorStroke>) -> Unit,
    onRecordUndoSnapshot: (EditorState) -> Unit
) {
    val density = LocalDensity.current
    var eraserPointer by remember { mutableStateOf<NormalizedPoint?>(null) }
    var eraseStartSnapshot by remember { mutableStateOf<EditorState?>(null) }
    val latestEraserRadius by rememberUpdatedState(eraserRadiusNorm)
    val latestEraserZoom by rememberUpdatedState(zoomScale)
    val latestEraserPan by rememberUpdatedState(panOffset)

    BoxWithConstraints(modifier = Modifier.fillMaxSize().clipToBounds()) {
        val boxW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val boxH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = zoomScale
                    scaleY = zoomScale
                    translationX = panOffset.x
                    translationY = panOffset.y
                }
        ) {
            eraserPointer?.let { pt ->
                val rPx = eraserRadiusNorm * min(size.width, size.height)
                val center = Offset(pt.x * size.width, pt.y * size.height)
                drawCircle(
                    color = Color.White.copy(alpha = 0.25f),
                    radius = rPx,
                    center = center
                )
                drawCircle(
                    color = Color.White,
                    radius = rPx,
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(boxW, boxH) {
                    awaitBrushDrawOrZoomPan(
                        boxW = boxW,
                        boxH = boxH,
                        getZoom = { latestEraserZoom },
                        getPan = { latestEraserPan },
                        onZoomPanChange = onZoomPanChange,
                        onStartPoint = { pt ->
                            eraseStartSnapshot = currentStateProvider()
                            eraserPointer = pt
                            val curStrokes = currentStrokesProvider()
                            val remaining = EditorStroke.eraseStrokesNear(curStrokes, listOf(pt), latestEraserRadius)
                            if (remaining.size != curStrokes.size) {
                                onUpdateMarkupStrokes(remaining)
                            }
                        },
                        onMovePoint = { pt ->
                            eraserPointer = pt
                            val curStrokes = currentStrokesProvider()
                            val remaining = EditorStroke.eraseStrokesNear(curStrokes, listOf(pt), latestEraserRadius)
                            if (remaining.size != curStrokes.size) {
                                onUpdateMarkupStrokes(remaining)
                            }
                        },
                        onCommitStroke = { _ ->
                            eraseStartSnapshot?.let(onRecordUndoSnapshot)
                            eraserPointer = null
                            eraseStartSnapshot = null
                        },
                        onCancelStroke = {
                            eraserPointer = null
                            eraseStartSnapshot = null
                        }
                    )
                }
        )
    }
}
