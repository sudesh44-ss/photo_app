package com.example.photo.ui.screens.player

import android.app.PictureInPictureParams
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.TypedValue
import android.view.LayoutInflater
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.FastRewind
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.MainActivity
import com.example.photo.R
import com.example.photo.data.AppPreferences
import com.example.photo.data.MediaRepository
import com.example.photo.data.VideoMediaItem
import com.example.photo.engine.db.PhotoDatabaseHelper
import com.example.photo.engine.db.dao.VideoBookmarkDao
import com.example.photo.engine.db.dao.VideoBookmarkEntity
import com.example.photo.engine.db.dao.VideoChapterDao
import com.example.photo.engine.db.dao.VideoProgressEntity
import com.example.photo.engine.ingestion.InstantMediaSyncEngine
import com.example.photo.engine.ingestion.MediaRenameRepository
import com.example.photo.engine.player.AbLoopRange
import com.example.photo.engine.player.CaptionProgressState
import com.example.photo.engine.player.CaptionSpeechLanguage
import com.example.photo.engine.player.DoubleTapZone
import com.example.photo.engine.player.DubCue
import com.example.photo.engine.player.DubVoiceGender
import com.example.photo.engine.player.DubbedAudioMixer
import com.example.photo.engine.player.DubbingProgressState
import com.example.photo.engine.player.LiveAudioDubbingEngine
import com.example.photo.engine.player.LocalIsInPictureInPictureMode
import com.example.photo.engine.extensions.ExtensionPackManager
import com.example.photo.engine.extensions.DynamicPluginHost
import com.example.photo.engine.player.MediaTitleArtResolver
import com.example.photo.engine.player.MediaTrackChoice
import com.example.photo.engine.player.PipController
import com.example.photo.engine.player.PlayerVerticalGestureZone
import com.example.photo.engine.player.ResolvedMediaTitleArt
import com.example.photo.engine.player.SharpFrameExtractor
import com.example.photo.engine.player.SilenceInterval
import com.example.photo.engine.player.SilenceSkipProcessor
import com.example.photo.engine.player.SleepTimerMode
import com.example.photo.engine.player.SmartAudioEnhancer
import com.example.photo.engine.player.SmartAudioEnhancerState
import com.example.photo.engine.player.SmartVocalCaptionEngine
import com.example.photo.engine.player.SubtitleCue
import com.example.photo.engine.player.SubtitleCueUtils
import com.example.photo.engine.player.SubtitleTextSize
import com.example.photo.engine.player.SyncedSubtitleTranslator
import com.example.photo.engine.player.UniversalPlayerFactory
import com.example.photo.engine.player.VideoAutoRotateController
import com.example.photo.engine.player.VideoChapter
import com.example.photo.engine.player.VideoChapterMath
import com.example.photo.engine.player.VideoChapterRepository
import com.example.photo.engine.player.VideoDecoderMode
import com.example.photo.engine.player.VideoLoopMode
import com.example.photo.engine.player.VideoLutEffectsEngine
import com.example.photo.engine.player.VideoLutPreset
import com.example.photo.engine.player.VideoOrientationController
import com.example.photo.engine.player.VideoOrientationPolicy
import com.example.photo.engine.player.VideoSensorOrientation
import com.example.photo.engine.player.VideoWatchTransitionMath
import com.example.photo.engine.player.WatchQualityChoice
import com.example.photo.engine.player.WatchVerticalSwipeAction
import com.example.photo.engine.player.UpNextViewMode
import com.example.photo.engine.player.YtOriginRoutePolicy
import com.example.photo.engine.player.YtVideoPlaybackController
import com.example.photo.engine.player.YtWatchMode
import com.example.photo.engine.player.findHostActivity
import com.example.photo.engine.viewer.GoogleLensLaunchResult
import com.example.photo.engine.viewer.launchGoogleLens
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.components.GlimpseGlassTokens
import com.example.photo.ui.screens.collections.VideoWatchProgressBar
import com.example.photo.ui.screens.viewer.AmbientEdgeLightOverlay
import com.example.photo.ui.screens.viewer.HeartBurstOverlay
import com.example.photo.ui.screens.viewer.HeartCollectorDock
import com.example.photo.ui.screens.viewer.NeonHeartRippleOverlay
import com.example.photo.ui.screens.viewer.rememberHeartCollectorState
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.AppImageLoader
import com.example.photo.util.MediaVideoThumbModel
import com.example.photo.util.ShareHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class WatchUtilityOverlaySheet {
    NONE,
    UTILITIES,
    SLEEP,
    INFO,
    WATERMARK,
    LUT,
    CHAPTERS,
    DIGEST
}

/**
 * Full YouTube-Style Collapsible Video Watch Screen (`102304.jpg` & `102303.jpg`):
 * - Top 16:9 Media3 `TextureView` Player with swipe-down / `⌄` minimize, transport cluster,
 *   elapsed/total timestamp, scrub slider, and fullscreen expand handoff.
 * - Frosted Liquid Glass Metadata & Action Pills (`Favorite ♥` with 4-Stage Heart Burst + Pink Edge Light,
 *   `Edit / Trim`, `Share`, `Move to Trash`).
 * - Scrollable `"Up Next • All Device Videos"` queue across all non-trashed videos with shuffle & loop.
 */
@OptIn(UnstableApi::class)
@Composable
fun YtStyleVideoWatchSheet(
    controller: YtVideoPlaybackController,
    allDeviceVideos: List<VideoMediaItem>,
    videoProgressMap: Map<String, VideoProgressEntity>,
    onExpandToFullscreenPlayer: (VideoMediaItem, Long) -> Unit,
    onEditVideoClick: (VideoMediaItem, Long, Long) -> Unit,
    onMoveVideoToTrash: (VideoMediaItem) -> Unit,
    isReelsFeedEnabled: Boolean = false,
    onOpenReelsFeed: (VideoMediaItem) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val activeVideo = controller.currentVideo ?: return
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val repository = remember(context) { MediaRepository.getInstance(context) }
    val userPrefs = remember(repository) { repository.userPreferencesRepository }
    val appPrefs = remember(context) { AppPreferences(context.applicationContext) }
    val dbWritable = remember(context) { PhotoDatabaseHelper.getInstance(context).writableDatabase }
    val videoChapterRepository = remember(context, dbWritable) {
        VideoChapterRepository(context = context, chapterDao = VideoChapterDao(dbWritable))
    }
    val bookmarkDao = remember(dbWritable) {
        VideoBookmarkDao(dbWritable)
    }
    val favoriteVideoUris by userPrefs.favoriteVideoUrisFlow.collectAsState(initial = emptySet())
    val ambientLightEffectEnabled by userPrefs.ambientLightEffectEnabledFlow.collectAsState(initial = true)
    val neonHeartRippleEnabled by userPrefs.neonHeartRippleEnabledFlow.collectAsState(initial = true)
    val autoplayEnabled by userPrefs.videoAutoplayEnabledFlow.collectAsState(initial = true)
    val upNextViewModeRaw by userPrefs.upNextViewModeFlow.collectAsState(initial = UpNextViewMode.COMPACT_LIST.name)
    val upNextViewMode = remember(upNextViewModeRaw) { UpNextViewMode.fromKey(upNextViewModeRaw) }
    val autoSkipIntroOutro by appPrefs.autoSkipIntroOutro.collectAsState(initial = false)
    val autoSkipSponsors by appPrefs.autoSkipSponsors.collectAsState(initial = false)
    val autoRotateVideoEnabled by appPrefs.videoAutoRotateEnabled.collectAsState(initial = true)
    val tmdbReadToken by appPrefs.tmdbReadToken.collectAsState()
    val fanartApiKey by appPrefs.fanartApiKey.collectAsState()

    val isFavorite = activeVideo.uri.toString() in favoriteVideoUris
    var heartBurstToken by remember { mutableIntStateOf(0) }
    var heartBurstOriginInRoot by remember { mutableStateOf<Offset?>(null) }
    val heartCollectorState = rememberHeartCollectorState()
    var rootCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var favPillOriginInRoot by remember { mutableStateOf<Offset?>(null) }

    val hostActivity = remember(context) { context.findHostActivity() }
    val isInPip = LocalIsInPictureInPictureMode.current
    var isWatchFullscreen by remember { mutableStateOf(false) }
    val playerExpandProgress = remember {
        Animatable(if (controller.mode == YtWatchMode.MINI_WINDOW) 0f else 1f)
    }
    var isDraggingExpandSheet by remember { mutableStateOf(false) }
    var isDraggingMiniCard by remember { mutableStateOf(false) }
    var videoSurfaceScale by remember { mutableFloatStateOf(1f) }
    var videoSurfaceOffsetX by remember { mutableFloatStateOf(0f) }
    var videoSurfaceOffsetY by remember { mutableFloatStateOf(0f) }
    var showMoreVideosOverlay by remember(activeVideo.id) { mutableStateOf(false) }
    var isIntroMetadataVisible by remember(activeVideo.id) { mutableStateOf(false) }
    var activeSensorZone by remember { mutableStateOf<VideoSensorOrientation?>(null) }
    var activeVideoWidth by remember(activeVideo.id) { mutableIntStateOf(activeVideo.width) }
    var activeVideoHeight by remember(activeVideo.id) { mutableIntStateOf(activeVideo.height) }
    var videoContainerWindowRect by remember { mutableStateOf<android.graphics.Rect?>(null) }
    var videoSurfaceBounds by remember { mutableStateOf<android.graphics.Rect?>(null) }

    var controlsVisible by remember { mutableStateOf(true) }
    var controlsResetToken by remember { mutableIntStateOf(0) }
    var playerContainerWidthPx by remember { mutableIntStateOf(0) }
    var doubleTapSeekBadge by remember { mutableStateOf<Pair<Boolean, Int>?>(null) }
    var centerPlayPauseBadge by remember { mutableStateOf<Pair<Boolean, Int>?>(null) }
    val watchAudioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    var watchHudState by remember { mutableStateOf<PlayerBrightnessVolumeHudState?>(null) }
    var isWatchHudVisible by remember { mutableStateOf(false) }
    var isDraggingWatchHud by remember { mutableStateOf(false) }
    var watchHudReleaseToken by remember { mutableIntStateOf(0) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPreviewMs by remember { mutableLongStateOf(0L) }
    var audioSubtitlesFocusSection by remember { mutableStateOf<AudioSubtitlesFocusSection?>(null) }
    var showQualitySheet by remember { mutableStateOf(false) }
    val smartAudioEnhancer = remember { SmartAudioEnhancer() }
    var nightModeEnabled by remember(activeVideo.id) { mutableStateOf(false) }
    var voiceBoostEnabled by remember(activeVideo.id) { mutableStateOf(false) }
    var skipSilencesEnabled by remember(activeVideo.id) { mutableStateOf(false) }
    var silentIntervals by remember(activeVideo.id) { mutableStateOf<List<SilenceInterval>>(emptyList()) }
    var isCurrentlySkippingSilence by remember(activeVideo.id) { mutableStateOf(false) }
    var subtitleTextSize by remember { mutableStateOf(SubtitleTextSize.NORMAL) }
    var subtitleDelayMs by remember(activeVideo.id) { mutableLongStateOf(0L) }
    var aiCaptionCues by remember(activeVideo.id) { mutableStateOf<List<SubtitleCue>>(emptyList()) }
    var loadedExternalCues by remember(activeVideo.id) { mutableStateOf<List<SubtitleCue>>(emptyList()) }
    var isAiCaptionsEnabled by remember(activeVideo.id) { mutableStateOf(false) }
    var isTranslatedSubtitlesActive by remember(activeVideo.id) { mutableStateOf(false) }
    var selectedCaptionSpeechLang by remember(activeVideo.id) { mutableStateOf(CaptionSpeechLanguage.ENGLISH) }
    var sourceTranslateLangCode by remember(activeVideo.id) { mutableStateOf("auto") }
    var targetTranslateLangCode by remember(activeVideo.id) { mutableStateOf("ja") }
    var captionProgress by remember(activeVideo.id) { mutableStateOf(CaptionProgressState()) }
    var captionJob by remember(activeVideo.id) { mutableStateOf<Job?>(null) }
    var activeAiCueText by remember(activeVideo.id) { mutableStateOf<String?>(null) }
    var dualSubtitlesEnabled by remember(activeVideo.id) { mutableStateOf(false) }
    var secondarySubtitleLangCode by remember(activeVideo.id) { mutableStateOf("hi") }
    var secondarySubtitleCues by remember(activeVideo.id) { mutableStateOf<List<SubtitleCue>>(emptyList()) }
    var isAiDubbingEnabled by remember(activeVideo.id) { mutableStateOf(false) }
    var dubCues by remember(activeVideo.id) { mutableStateOf<List<DubCue>>(emptyList()) }
    var dubSourceLangCode by remember(activeVideo.id) { mutableStateOf("auto") }
    var dubTargetLangCode by remember(activeVideo.id) { mutableStateOf("hi") }
    var dubVoiceGender by remember(activeVideo.id) { mutableStateOf(DubVoiceGender.FEMALE) }
    var dubOriginalBgmVolume by remember(activeVideo.id) { mutableFloatStateOf(DubbedAudioMixer.DEFAULT_ORIGINAL_BGM_VOLUME) }
    var dubProgress by remember(activeVideo.id) { mutableStateOf(DubbingProgressState()) }
    var dubJob by remember(activeVideo.id) { mutableStateOf<Job?>(null) }
    val dubMixer = remember { DubbedAudioMixer() }
    var activeUtilitySheet by remember { mutableStateOf(WatchUtilityOverlaySheet.NONE) }
    var isWatchOrientationLocked by remember { mutableStateOf(false) }
    var isOneHandMode by remember { mutableStateOf(false) }
    var sleepTimerMode by remember { mutableStateOf(SleepTimerMode.OFF) }
    var sleepRemainingSeconds by remember { mutableIntStateOf(0) }
    var sleepSelectedMinutes by remember { mutableIntStateOf(0) }
    var sleepTimerToken by remember { mutableIntStateOf(0) }
    var abLoopRange by remember(activeVideo.id) { mutableStateOf(AbLoopRange()) }
    var selectedLutPreset by remember(activeVideo.id) { mutableStateOf(VideoLutPreset.ORIGINAL) }
    var isExportingLutVideo by remember { mutableStateOf(false) }
    var sharpFrameCaptureInProgress by remember { mutableStateOf(false) }
    var videoChapters by remember(activeVideo.id) { mutableStateOf<List<VideoChapter>>(emptyList()) }
    var loopingChapterIndex by remember(activeVideo.id) { mutableStateOf<Int?>(null) }
    var isGeneratingChapters by remember { mutableStateOf(false) }
    var videoBookmarks by remember(activeVideo.id) { mutableStateOf<List<VideoBookmarkEntity>>(emptyList()) }
    var showAddBookmarkDialog by remember { mutableStateOf(false) }
    var bookmarkPendingTsMs by remember { mutableLongStateOf(0L) }
    var bookmarkDraftNote by remember { mutableStateOf("") }
    var showRenameDialog by remember { mutableStateOf(false) }
    var pendingRenameBase by remember { mutableStateOf<String?>(null) }
    var renamedTitlesByUri by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var renamedPathsByUri by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var watchStatusToast by remember { mutableStateOf<String?>(null) }
    var watchStatusToastToken by remember { mutableIntStateOf(0) }
    val showWatchToast: (String) -> Unit = { msg ->
        watchStatusToast = msg
        watchStatusToastToken += 1
    }

    val effectiveTitle = renamedTitlesByUri[activeVideo.uri.toString()] ?: activeVideo.filename
    val effectiveFilePath = renamedPathsByUri[activeVideo.uri.toString()] ?: activeVideo.filePath
    val extPackManager = remember(context) { ExtensionPackManager.getInstance(context) }
    val extPacks by extPackManager.packs.collectAsState()
    var extensionResolvedTitle by remember(activeVideo.uri, effectiveTitle, extPacks) {
        mutableStateOf<String?>(null)
    }
    LaunchedEffect(activeVideo.uri, effectiveTitle, extPacks) {
        extensionResolvedTitle = DynamicPluginHost.enrichItem(
            context = context,
            itemKey = activeVideo.uri.toString(),
            fileName = effectiveTitle,
            filePath = effectiveFilePath,
            folderName = activeVideo.bucketName.orEmpty()
        )?.displayTitle
    }
    var resolvedTitleArt by remember(activeVideo.uri, effectiveTitle) {
        mutableStateOf<ResolvedMediaTitleArt?>(null)
    }
    LaunchedEffect(activeVideo.uri, effectiveTitle, tmdbReadToken, fanartApiKey) {
        resolvedTitleArt = runCatching {
            MediaTitleArtResolver.resolveOrFetch(
                context = context,
                rawTitleOrFilename = effectiveTitle,
                videoUri = activeVideo.uri,
                filePath = effectiveFilePath,
                folderName = activeVideo.bucketName,
                appPrefs = appPrefs,
                tmdbToken = tmdbReadToken,
                fanartApiKey = fanartApiKey
            )
        }.getOrNull()
    }

    val musicNotificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    val videoRenamePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val pendingBase = pendingRenameBase
        pendingRenameBase = null
        if (result.resultCode == android.app.Activity.RESULT_OK && !pendingBase.isNullOrBlank()) {
            scope.launch {
                when (
                    val res = repository.renameVideoItem(
                        videoUri = activeVideo.uri,
                        currentFilename = effectiveTitle,
                        filePath = effectiveFilePath,
                        requestedBaseName = pendingBase,
                        commitAfterPermission = true
                    )
                ) {
                    is MediaRepository.MediaRenameResult.Success -> {
                        val key = activeVideo.uri.toString()
                        val updatedPath = MediaRenameRepository.computeUpdatedFilePath(
                            oldFilePath = effectiveFilePath,
                            oldFilename = effectiveTitle,
                            newFilename = res.newFilename
                        )
                        renamedTitlesByUri = renamedTitlesByUri + (key to res.newFilename)
                        if (!updatedPath.isNullOrBlank()) {
                            renamedPathsByUri = renamedPathsByUri + (key to updatedPath)
                        }
                        showWatchToast("Renamed to ${res.newFilename}")
                    }
                    is MediaRepository.MediaRenameResult.Failed -> showWatchToast(res.message)
                    else -> Unit
                }
            }
        }
    }

    val externalSubtitlePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { subUri ->
        if (subUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    subUri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val displayName = runCatching {
                context.contentResolver.query(subUri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            }.getOrNull() ?: subUri.lastPathSegment?.substringAfterLast('/') ?: "subtitle.srt"
            isAiCaptionsEnabled = false
            isTranslatedSubtitlesActive = false
            scope.launch {
                val parsed = withContext(Dispatchers.IO) {
                    runCatching {
                        val rawExt = context.contentResolver.openInputStream(subUri)?.bufferedReader()?.use { it.readText() }
                        if (!rawExt.isNullOrBlank()) SubtitleCueUtils.parseSrtOrVttCues(rawExt) else emptyList()
                    }.getOrDefault(emptyList())
                }
                if (parsed.isNotEmpty()) {
                    loadedExternalCues = parsed
                }
                controller.attachExternalSubtitle(subUri, displayName)
                showWatchToast("Subtitle loaded: $displayName")
            }
        }
    }

    val isPortraitClip = VideoOrientationController.isPortraitVideo(activeVideoWidth, activeVideoHeight)

    LaunchedEffect(watchStatusToast, watchStatusToastToken) {
        if (watchStatusToast != null) {
            delay(1_800L)
            watchStatusToast = null
        }
    }

    LaunchedEffect(activeVideo.id) {
        videoChapters = withContext(Dispatchers.IO) {
            videoChapterRepository.loadChapters(activeVideo.uri, effectiveFilePath, activeVideo.durationMs)
        }
        videoBookmarks = withContext(Dispatchers.IO) {
            bookmarkDao.getBookmarksForVideo(activeVideo.uri.toString(), activeVideo.id)
        }
    }

    LaunchedEffect(isWatchFullscreen, activeVideoWidth, activeVideoHeight, activeSensorZone, hostActivity) {
        if (!isWatchOrientationLocked) {
            VideoOrientationController.applyFullscreenWindowState(
                activity = hostActivity,
                fullscreen = isWatchFullscreen,
                videoWidthPx = activeVideoWidth,
                videoHeightPx = activeVideoHeight,
                sensorHint = activeSensorZone
            )
        }
    }

    DisposableEffect(hostActivity) {
        onDispose {
            VideoOrientationController.applyFullscreenWindowState(
                activity = hostActivity,
                fullscreen = false,
                videoWidthPx = 0,
                videoHeightPx = 0
            )
        }
    }

    val latestIsPortraitClip by rememberUpdatedState(isPortraitClip)
    val latestIsWatchFullscreen by rememberUpdatedState(isWatchFullscreen)
    val latestIsInPip by rememberUpdatedState(isInPip)
    val latestModalBlockingTilt by rememberUpdatedState(
        audioSubtitlesFocusSection != null ||
            showQualitySheet ||
            activeUtilitySheet != WatchUtilityOverlaySheet.NONE ||
            showRenameDialog ||
            showAddBookmarkDialog ||
            isWatchOrientationLocked ||
            controller.showSeriesEpisodesDrawer
    )
    val watchAutoRotateController = remember(context) {
        VideoAutoRotateController(context) { zone ->
            activeSensorZone = zone
            if (!VideoOrientationPolicy.isSystemAutoRotateEnabled(context) || !autoRotateVideoEnabled) {
                return@VideoAutoRotateController
            }
            if (latestIsPortraitClip || latestModalBlockingTilt || latestIsInPip) {
                return@VideoAutoRotateController
            }
            when {
                zone.isLandscapeZone() -> {
                    isWatchFullscreen = true
                    controlsResetToken += 1
                }
                zone == VideoSensorOrientation.PORTRAIT && latestIsWatchFullscreen -> {
                    isWatchFullscreen = false
                    activeSensorZone = null
                    controlsResetToken += 1
                }
            }
        }
    }
    DisposableEffect(watchAutoRotateController) {
        watchAutoRotateController.start()
        onDispose { watchAutoRotateController.stop() }
    }

    BackHandler(enabled = !isInPip && controller.mode == YtWatchMode.EXPANDED) {
        when {
            showRenameDialog -> showRenameDialog = false
            showAddBookmarkDialog -> showAddBookmarkDialog = false
            audioSubtitlesFocusSection != null -> audioSubtitlesFocusSection = null
            activeUtilitySheet != WatchUtilityOverlaySheet.NONE -> activeUtilitySheet = WatchUtilityOverlaySheet.NONE
            controller.showSeriesEpisodesDrawer -> controller.dismissSeriesEpisodesDrawer()
            showMoreVideosOverlay -> showMoreVideosOverlay = false
            isWatchFullscreen -> {
                isWatchFullscreen = false
                activeSensorZone = null
            }
            else -> controller.minimizeToMiniWindow()
        }
    }

    LaunchedEffect(controller.mode, isWatchFullscreen, isDraggingExpandSheet) {
        if (isDraggingExpandSheet) return@LaunchedEffect
        val targetProgress = when {
            controller.mode == YtWatchMode.MINI_WINDOW -> {
                if (isWatchFullscreen) isWatchFullscreen = false
                0f
            }
            isWatchFullscreen -> 2f
            else -> 1f
        }
        if (abs(playerExpandProgress.value - targetProgress) > 0.002f) {
            playerExpandProgress.animateTo(
                targetValue = targetProgress,
                animationSpec = spring(
                    dampingRatio = if (targetProgress <= 1f) Spring.DampingRatioLowBouncy else Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
    }

    LaunchedEffect(isWatchFullscreen) {
        videoSurfaceScale = 1f
        videoSurfaceOffsetX = 0f
        videoSurfaceOffsetY = 0f
    }

    val player = controller.activePlayer ?: remember(controller) { controller.getOrCreatePlayer() }
    val watchMediaCaptionKey = remember(activeVideo.uri, effectiveTitle, activeVideo.durationMs) {
        "${activeVideo.uri}_${effectiveTitle}_${activeVideo.durationMs}"
    }
    DisposableEffect(activeVideo.id) {
        onDispose {
            captionJob?.cancel()
            dubJob?.cancel()
            dubMixer.reset { vol -> runCatching { player.volume = vol } }
        }
    }
    DisposableEffect(smartAudioEnhancer) {
        onDispose { smartAudioEnhancer.release() }
    }
    LaunchedEffect(player.audioSessionId, nightModeEnabled, voiceBoostEnabled) {
        val sessionId = runCatching { player.audioSessionId }.getOrDefault(0)
        smartAudioEnhancer.applyState(
            audioSessionId = sessionId,
            state = SmartAudioEnhancerState(
                nightModeEnabled = nightModeEnabled,
                voiceBoostEnabled = voiceBoostEnabled
            )
        )
    }
    LaunchedEffect(skipSilencesEnabled, activeVideo.uri, controller.durationMs) {
        if (!skipSilencesEnabled) {
            silentIntervals = emptyList()
            isCurrentlySkippingSilence = false
            return@LaunchedEffect
        }
        val dur = controller.durationMs.coerceAtLeast(activeVideo.durationMs)
        if (dur > 0L) {
            val anchorNow = runCatching { player.currentPosition.coerceAtLeast(0L) }.getOrDefault(0L)
            silentIntervals = withContext(Dispatchers.IO) {
                SilenceSkipProcessor.detectSilentAndStaticIntervals(
                    context = context,
                    videoUri = activeVideo.uri,
                    filePath = effectiveFilePath,
                    anchorPositionMs = anchorNow,
                    durationMs = dur
                )
            }
        }
    }
    LaunchedEffect(isAiCaptionsEnabled, aiCaptionCues, subtitleDelayMs, isTranslatedSubtitlesActive, controller.isPlaying) {
        if (!isAiCaptionsEnabled || aiCaptionCues.isEmpty()) {
            activeAiCueText = null
            return@LaunchedEffect
        }
        while (true) {
            val pos = runCatching { player.currentPosition }.getOrDefault(controller.positionMs)
            activeAiCueText = SyncedSubtitleTranslator.getSynchronizedCueText(
                cues = aiCaptionCues,
                positionMs = pos,
                subtitleDelayMs = subtitleDelayMs,
                showTranslated = isTranslatedSubtitlesActive
            )
            delay(45L)
        }
    }
    LaunchedEffect(isAiDubbingEnabled, dubCues, controller.audioSyncOffsetMs, controller.isPlaying, dubOriginalBgmVolume) {
        if (!isAiDubbingEnabled) {
            dubMixer.reset { vol -> runCatching { player.volume = vol } }
            return@LaunchedEffect
        }
        while (true) {
            val pos = runCatching { player.currentPosition }.getOrDefault(controller.positionMs)
            val playingNow = runCatching { player.isPlaying }.getOrDefault(controller.isPlaying)
            val curSpeed = runCatching { player.playbackParameters.speed }.getOrDefault(1.0f)
            dubMixer.syncFrame(
                playerPositionMs = pos,
                audioDelayMs = controller.audioSyncOffsetMs,
                isPlaying = playingNow,
                playerSpeed = curSpeed,
                cues = dubCues,
                originalBgmVolume = dubOriginalBgmVolume,
                onApplyOriginalVideoVolume = { targetVol ->
                    runCatching { player.volume = targetVol }
                }
            )
            delay(45L)
        }
    }
    LaunchedEffect(controller.positionMs, skipSilencesEnabled, silentIntervals, controller.isPlaying) {
        if (skipSilencesEnabled && controller.isPlaying && silentIntervals.isNotEmpty()) {
            val decision = SilenceSkipProcessor.evaluatePlaybackSpeed(
                positionMs = controller.positionMs,
                normalSpeed = 1.0f,
                intervals = silentIntervals,
                enabled = true
            )
            if (isCurrentlySkippingSilence != decision.isSkippingSilence) {
                isCurrentlySkippingSilence = decision.isSkippingSilence
                runCatching { player.setPlaybackSpeed(decision.targetSpeed) }
            }
        } else if (isCurrentlySkippingSilence) {
            isCurrentlySkippingSilence = false
            runCatching { player.setPlaybackSpeed(1.0f) }
        }
    }
    LaunchedEffect(selectedLutPreset, player) {
        runCatching {
            player.setVideoEffects(VideoLutEffectsEngine.buildLiveVideoEffects(selectedLutPreset))
        }
    }
    LaunchedEffect(controller.positionMs, abLoopRange, player) {
        val a = abLoopRange.pointAMs
        val b = abLoopRange.pointBMs
        if (abLoopRange.isActive && a != null && b != null && controller.positionMs >= b) {
            player.seekTo(a)
        }
    }
    LaunchedEffect(sleepTimerMode, sleepTimerToken, player) {
        if (sleepTimerMode == SleepTimerMode.MINUTES) {
            while (sleepRemainingSeconds > 0 && sleepTimerMode == SleepTimerMode.MINUTES) {
                delay(1_000L)
                sleepRemainingSeconds = (sleepRemainingSeconds - 1).coerceAtLeast(0)
            }
            if (sleepTimerMode == SleepTimerMode.MINUTES && sleepRemainingSeconds == 0) {
                for (step in 1..20) {
                    player.volume = (1f - step / 20f).coerceIn(0f, 1f)
                    delay(100L)
                }
                player.pause()
                player.volume = 1f
                sleepTimerMode = SleepTimerMode.OFF
                showWatchToast("Sleep timer paused playback")
            }
        }
    }
    var livePlayerIsPlaying by remember(player) {
        mutableStateOf(UniversalPlayerFactory.isPlayerActivelyPlaying(player))
    }

    // Receive Previous / Play-Pause / Next RemoteActions while Watch Screen is in Picture-in-Picture
    DisposableEffect(player, controller) {
        val pipReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val cmd = PipController.resolvePipCommandFromIntent(intent)
                if (cmd == 0) return
                when (cmd) {
                    UniversalPlayerFactory.PIP_CMD_PREVIOUS -> controller.playPrevious()
                    UniversalPlayerFactory.PIP_CMD_PLAY_PAUSE -> {
                        val nextPlaying = UniversalPlayerFactory.togglePlayPauseDirect(player)
                        livePlayerIsPlaying = nextPlaying
                        val mainHost = hostActivity as? MainActivity
                        if (mainHost != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            val allowAutoEnter = PipController.shouldEnableAutoPip(
                                isPlaying = nextPlaying,
                                isMusicModeActive = controller.isMusicModeActive
                            )
                            mainHost.updateAutoPipConfig(
                                autoEnter = allowAutoEnter,
                                paramsProvider = {
                                    PipController.buildPipParams(
                                        context = context,
                                        videoWidth = activeVideoWidth,
                                        videoHeight = activeVideoHeight,
                                        isPlaying = nextPlaying,
                                        sourceRectHint = videoSurfaceBounds,
                                        autoEnterEnabled = allowAutoEnter
                                    )
                                },
                                forceActionUpdate = true
                            )
                        }
                    }
                    UniversalPlayerFactory.PIP_CMD_NEXT -> controller.playNext()
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(UniversalPlayerFactory.ACTION_PIP_CONTROL)
            addAction(PipController.ACTION_PIP_PREVIOUS)
            addAction(PipController.ACTION_PIP_PLAY_PAUSE)
            addAction(PipController.ACTION_PIP_NEXT)
        }
        ContextCompat.registerReceiver(
            context,
            pipReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose {
            runCatching { context.unregisterReceiver(pipReceiver) }
        }
    }

    // Pause cleanly when user taps `×` Close / swipes away System PiP (`true -> false` in CREATED/STOPPED state)
    val componentHostActivity = hostActivity as? androidx.activity.ComponentActivity
    DisposableEffect(componentHostActivity, player, controller) {
        var wasInPip = componentHostActivity?.let {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && it.isInPictureInPictureMode
        } ?: false
        val pipDismissListener = androidx.core.util.Consumer<androidx.core.app.PictureInPictureModeChangedInfo> { info ->
            val nowInPip = info.isInPictureInPictureMode
            val act = componentHostActivity
            if (act != null && PipController.shouldPauseOnPipExit(
                    wasInPip = wasInPip,
                    nowInPip = nowInPip,
                    isLifecycleStoppedOrCreated = !act.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED),
                    isMusicModeActive = controller.isMusicModeActive,
                    isChangingConfigurations = act.isChangingConfigurations
                )
            ) {
                controller.pauseForPipDismiss()
            }
            wasInPip = nowInPip
        }
        componentHostActivity?.addOnPictureInPictureModeChangedListener(pipDismissListener)
        onDispose {
            componentHostActivity?.removeOnPictureInPictureModeChangedListener(pipDismissListener)
        }
    }

    // Pause cleanly when the user dismisses the PiP window or backgrounds while Music Mode is OFF
    val watchLifecycleOwner = LocalLifecycleOwner.current
    val latestMusicMode by rememberUpdatedState(controller.isMusicModeActive)
    DisposableEffect(watchLifecycleOwner, player, hostActivity) {
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                val stillInPip = latestIsInPip ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && hostActivity?.isInPictureInPictureMode == true)
                val keepServiceAlive = com.example.photo.engine.player.GlimpsePlaybackService.isMusicModeSessionActive &&
                    (player.isPlaying || player.playWhenReady)
                if (!stillInPip && !latestMusicMode && !keepServiceAlive && hostActivity?.isChangingConfigurations != true) {
                    player.pause()
                }
            }
        }
        watchLifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        onDispose {
            watchLifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
        }
    }

    LaunchedEffect(videoContainerWindowRect, activeVideoWidth, activeVideoHeight, isInPip) {
        if (isInPip) {
            videoSurfaceScale = 1f
            videoSurfaceOffsetX = 0f
            videoSurfaceOffsetY = 0f
        } else {
            val rect = videoContainerWindowRect
            if (rect != null && !rect.isEmpty) {
                videoSurfaceBounds = PipController.computeFittedVideoSourceRectHint(
                    containerLeft = rect.left,
                    containerTop = rect.top,
                    containerRight = rect.right,
                    containerBottom = rect.bottom,
                    videoWidth = activeVideoWidth,
                    videoHeight = activeVideoHeight
                )
            }
        }
    }

    // Sync MainActivity auto-PiP state (Android 12+ setAutoEnterEnabled & pre-S onUserLeaveHint)
    LaunchedEffect(
        livePlayerIsPlaying,
        controller.isMusicModeActive,
        activeVideoWidth,
        activeVideoHeight,
        isInPip,
        videoSurfaceBounds,
        hostActivity
    ) {
        val mainHost = hostActivity as? MainActivity ?: return@LaunchedEffect
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val allowAutoEnter = PipController.shouldEnableAutoPip(
                isPlaying = livePlayerIsPlaying,
                isMusicModeActive = controller.isMusicModeActive
            )
            val provider: () -> PictureInPictureParams = {
                PipController.buildPipParams(
                    context = context,
                    videoWidth = activeVideoWidth,
                    videoHeight = activeVideoHeight,
                    isPlaying = livePlayerIsPlaying,
                    sourceRectHint = videoSurfaceBounds,
                    autoEnterEnabled = allowAutoEnter
                )
            }
            mainHost.updateAutoPipConfig(allowAutoEnter, provider)
        } else {
            mainHost.updateAutoPipConfig(false, null)
        }
    }

    DisposableEffect(hostActivity) {
        onDispose {
            (hostActivity as? MainActivity)?.updateAutoPipConfig(false, null)
        }
    }
    DisposableEffect(player) {
        val syncListener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlayingNow: Boolean) {
                livePlayerIsPlaying = UniversalPlayerFactory.isPlayerActivelyPlaying(player)
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                livePlayerIsPlaying = UniversalPlayerFactory.isPlayerActivelyPlaying(player)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                livePlayerIsPlaying = UniversalPlayerFactory.isPlayerActivelyPlaying(player)
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val (orientedW, orientedH) = PipController.resolveOrientedVideoDimensions(
                        rawWidth = videoSize.width,
                        rawHeight = videoSize.height,
                        unappliedRotationDegrees = videoSize.unappliedRotationDegrees,
                        pixelWidthHeightRatio = videoSize.pixelWidthHeightRatio
                    )
                    if (orientedW > 0 && orientedH > 0) {
                        activeVideoWidth = orientedW
                        activeVideoHeight = orientedH
                    }
                }
            }
        }
        player.addListener(syncListener)
        livePlayerIsPlaying = UniversalPlayerFactory.isPlayerActivelyPlaying(player)
        player.videoSize.let { vs ->
            if (vs.width > 0 && vs.height > 0) {
                val (orientedW, orientedH) = PipController.resolveOrientedVideoDimensions(
                    rawWidth = vs.width,
                    rawHeight = vs.height,
                    unappliedRotationDegrees = vs.unappliedRotationDegrees,
                    pixelWidthHeightRatio = vs.pixelWidthHeightRatio
                )
                if (orientedW > 0 && orientedH > 0) {
                    activeVideoWidth = orientedW
                    activeVideoHeight = orientedH
                }
            }
        }
        onDispose {
            player.removeListener(syncListener)
        }
    }

    LaunchedEffect(doubleTapSeekBadge) {
        if (doubleTapSeekBadge != null) {
            delay(650L)
            doubleTapSeekBadge = null
        }
    }

    LaunchedEffect(centerPlayPauseBadge) {
        if (centerPlayPauseBadge != null) {
            delay(650L)
            centerPlayPauseBadge = null
        }
    }

    LaunchedEffect(isDraggingWatchHud, watchHudReleaseToken) {
        if (!isDraggingWatchHud && isWatchHudVisible) {
            delay(650L)
            isWatchHudVisible = false
        }
    }

    LaunchedEffect(controller.mode, hostActivity) {
        if (controller.mode == YtWatchMode.MINI_WINDOW) {
            UniversalPlayerFactory.clearWindowBrightnessOverride(hostActivity)
        }
    }

    DisposableEffect(hostActivity) {
        onDispose {
            UniversalPlayerFactory.clearWindowBrightnessOverride(hostActivity)
        }
    }

    LaunchedEffect(activeVideo.id, isWatchFullscreen) {
        if (isWatchFullscreen) {
            isIntroMetadataVisible = true
            delay(CinematicIdlePausePolicy.INTRO_METADATA_DURATION_MS)
            isIntroMetadataVisible = false
        } else {
            isIntroMetadataVisible = false
            showMoreVideosOverlay = false
        }
    }
    LaunchedEffect(controlsVisible, controlsResetToken, livePlayerIsPlaying, isScrubbing, activeVideo.id, isWatchFullscreen) {
        if (controlsVisible && livePlayerIsPlaying && !isScrubbing) {
            delay(UniversalPlayerFactory.FULLSCREEN_HUD_AUTO_HIDE_MS)
            controlsVisible = false
        }
    }
    val swipeFullscreenThresholdPx = with(density) {
        VideoOrientationController.SWIPE_FULLSCREEN_THRESHOLD_DP.dp.toPx()
    }
    val fullscreenSwipeExitThresholdPx = with(density) {
        VideoWatchTransitionMath.FULLSCREEN_SWIPE_EXIT_DP.dp.toPx()
    }
    val miniExpandSwipeUpPx = with(density) {
        VideoWatchTransitionMath.MINI_EXPAND_SWIPE_UP_DP.dp.toPx()
    }
    val effectiveDuration = controller.durationMs.coerceAtLeast(activeVideo.durationMs).coerceAtLeast(0L)
    val shownPos = if (isScrubbing) scrubPreviewMs else controller.positionMs.coerceIn(0L, effectiveDuration.coerceAtLeast(1L))
    val folderFilterChips = remember(allDeviceVideos, favoriteVideoUris) {
        YtOriginRoutePolicy.buildFolderFilterChips(allDeviceVideos, favoriteVideoUris)
    }
    val activeChipSpec = remember(folderFilterChips, controller.selectedFolderFilterKey) {
        folderFilterChips.firstOrNull { it.key == controller.selectedFolderFilterKey }
            ?: folderFilterChips.firstOrNull()
    }
    LaunchedEffect(favoriteVideoUris, allDeviceVideos) {
        controller.syncAvailableVideos(allDeviceVideos, favoriteVideoUris)
    }

    val upNextVideos = remember(controller.queue, activeVideo.id, controller.selectedFolderFilterKey) {
        if (controller.selectedFolderFilterKey == YtOriginRoutePolicy.KEY_ALL) {
            controller.queue.ifEmpty { listOf(activeVideo) }
        } else {
            controller.queue
        }
    }
    val techSpec = remember(
        effectiveTitle,
        activeVideoWidth,
        activeVideoHeight,
        controller.telemetrySnapshot.videoCodec
    ) {
        UniversalPlayerFactory.extractTechnicalSpec(
            filename = effectiveTitle,
            width = activeVideoWidth,
            height = activeVideoHeight,
            sampleMimeType = null,
            codecs = controller.telemetrySnapshot.videoCodec.takeIf { it.isNotBlank() }
        )
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { rootCoordinates = it }
    ) {
        val screenW = if (isInPip) {
            constraints.maxWidth.toFloat().coerceAtLeast(1f)
        } else {
            constraints.maxWidth.toFloat().coerceAtLeast(320f)
        }
        val screenH = if (isInPip) {
            constraints.maxHeight.toFloat().coerceAtLeast(1f)
        } else {
            constraints.maxHeight.toFloat().coerceAtLeast(480f)
        }
        val statusTopPx = with(density) { WindowInsets.statusBars.asPaddingValues().calculateTopPadding().toPx() }
        val navBottomPx = with(density) { WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding().toPx() }
        val miniWidthPx = with(density) { VideoWatchTransitionMath.MINI_WIDTH_DP.dp.toPx() }
        val miniHeightPx = with(density) { VideoWatchTransitionMath.MINI_HEIGHT_DP.dp.toPx() }
        val miniMarginHPx = with(density) { 14.dp.toPx() }
        val miniMarginTopPx = statusTopPx + with(density) { 12.dp.toPx() }
        val miniMarginBottomPx = navBottomPx + with(density) { 92.dp.toPx() }

        val miniCornerTarget = remember(
            controller.miniCorner,
            screenW,
            screenH,
            miniWidthPx,
            miniHeightPx,
            miniMarginHPx,
            miniMarginTopPx,
            miniMarginBottomPx
        ) {
            YtOriginRoutePolicy.cornerOffsetPx(
                corner = controller.miniCorner,
                containerWidthPx = screenW,
                containerHeightPx = screenH,
                cardWidthPx = miniWidthPx,
                cardHeightPx = miniHeightPx,
                marginHorizontalPx = miniMarginHPx,
                marginTopPx = miniMarginTopPx,
                marginBottomPx = miniMarginBottomPx
            )
        }
        val miniOffsetX = remember { Animatable(miniCornerTarget.first) }
        val miniOffsetY = remember { Animatable(miniCornerTarget.second) }
        LaunchedEffect(controller.miniCorner, miniCornerTarget, isDraggingMiniCard) {
            if (!isDraggingMiniCard) {
                miniOffsetX.snapTo(miniCornerTarget.first)
                miniOffsetY.snapTo(miniCornerTarget.second)
            }
        }

        val expandProgress = if (isInPip) 2f else playerExpandProgress.value
        val isMiniModeUi = !isInPip && expandProgress <= 0.16f
        val hudFadeAlpha = ((expandProgress - 0.60f) / 0.40f).coerceIn(0f, 1f)
        val backdropAlpha = if (isInPip) 1f else VideoWatchTransitionMath.computeBackdropScrimAlpha(expandProgress)
        val panelAlpha = if (isWatchFullscreen || isInPip) 0f else VideoWatchTransitionMath.computeWatchPanelAlpha(expandProgress)
        val fsDragScale = if (isInPip) 1f else VideoWatchTransitionMath.computeFullscreenDragScale(expandProgress)

        val watchW = screenW
        val watchH = screenW * 9f / 16f
        val watchY = statusTopPx
        val curX: Float
        val curY: Float
        val curW: Float
        val curH: Float
        val curCornerDp: androidx.compose.ui.unit.Dp
        if (isInPip) {
            curX = 0f
            curY = 0f
            curW = screenW
            curH = screenH
            curCornerDp = 0.dp
        } else if (expandProgress <= 1f) {
            val t = expandProgress.coerceIn(0f, 1f)
            curX = VideoWatchTransitionMath.lerpFloat(miniOffsetX.value, 0f, t)
            curY = VideoWatchTransitionMath.lerpFloat(miniOffsetY.value, watchY, t)
            curW = VideoWatchTransitionMath.lerpFloat(miniWidthPx, watchW, t)
            curH = VideoWatchTransitionMath.lerpFloat(miniHeightPx, watchH, t)
            curCornerDp = VideoWatchTransitionMath.lerpFloat(14f, 0f, t).dp
        } else {
            val t = (expandProgress - 1f).coerceIn(0f, 1f)
            curX = 0f
            curY = VideoWatchTransitionMath.lerpFloat(watchY, 0f, t)
            curW = screenW
            curH = VideoWatchTransitionMath.lerpFloat(watchH, screenH, t)
            curCornerDp = 0.dp
        }

        if (!isInPip && backdropAlpha > 0.01f) {
            val bgColor = if (isWatchFullscreen) Color.Black
            else if (colors.isDark) Color.Black else Color(0xFFF6F7FA)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(1f)
                    .background(bgColor.copy(alpha = backdropAlpha))
                    .then(
                        if (expandProgress > 0.25f) {
                            Modifier.pointerInput(Unit) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false).consume()
                                }
                            }
                        } else Modifier
                    )
            )
        }

        // 1. Single Persistent Collapsible / Fullscreen / Mini Media3 Video Container (zero PlayerView recreation)
        val containerShape = RoundedCornerShape(curCornerDp)
        Surface(
            shape = containerShape,
            color = Color.Black,
            border = if (isMiniModeUi) {
                BorderStroke(
                    1.dp,
                    if (colors.isDark) Color.White.copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.16f)
                )
            } else null,
            shadowElevation = if (isMiniModeUi) 14.dp else 0.dp,
            modifier = if (isInPip) {
                Modifier
                    .fillMaxSize()
                    .zIndex(20f)
            } else {
                Modifier
                    .zIndex(20f)
                    .offset { IntOffset(curX.roundToInt(), curY.roundToInt()) }
                    .width(with(density) { curW.toDp() })
                    .height(with(density) { curH.toDp() })
                    .graphicsLayer {
                        scaleX = fsDragScale
                        scaleY = fsDragScale
                    }
                    .clip(containerShape)
            }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .onSizeChanged { playerContainerWidthPx = it.width }
                    .onGloballyPositioned { coords ->
                        if (!isInPip && !isMiniModeUi) {
                            val b = coords.boundsInWindow()
                            if (!b.isEmpty) {
                                videoContainerWindowRect = android.graphics.Rect(
                                    b.left.toInt(),
                                    b.top.toInt(),
                                    b.right.toInt(),
                                    b.bottom.toInt()
                                )
                            }
                        }
                    }
                    .then(
                        if (isInPip) {
                            Modifier
                        } else {
                            Modifier
                                .pointerInput(
                                    activeVideo.id,
                                    player,
                                    isInPip,
                                    isMiniModeUi,
                                    playerContainerWidthPx,
                                    effectiveDuration,
                                    showMoreVideosOverlay
                                ) {
                        if (isInPip) return@pointerInput
                        detectTapGestures(
                            onTap = {
                                if (isMiniModeUi) {
                                    controller.expandFromMiniWindow()
                                } else if (showMoreVideosOverlay) {
                                    showMoreVideosOverlay = false
                                } else {
                                    controlsVisible = !controlsVisible
                                    if (!controlsVisible) {
                                        isIntroMetadataVisible = false
                                    }
                                    controlsResetToken += 1
                                }
                            },
                            onDoubleTap = { tapOffset ->
                                if (isMiniModeUi || isInPip) return@detectTapGestures
                                val widthPx = playerContainerWidthPx
                                    .takeIf { it > 0 }
                                    ?.toFloat()
                                    ?: size.width.toFloat().coerceAtLeast(1f)
                                val seekByDelta: (Long) -> Unit = { deltaMs ->
                                    val curPos = player.currentPosition.coerceAtLeast(0L)
                                    val maxDur = effectiveDuration.coerceAtLeast(player.duration.coerceAtLeast(0L))
                                    val targetMs = UniversalPlayerFactory.computeSkipTargetMs(
                                        currentPositionMs = curPos,
                                        deltaMs = deltaMs,
                                        durationMs = maxDur
                                    )
                                    controller.seekToPosition(targetMs)
                                    val isForward = deltaMs > 0L
                                    val prev = doubleTapSeekBadge
                                    val nextStackCount = if (prev != null && prev.first == isForward) {
                                        prev.second + 1
                                    } else {
                                        1
                                    }
                                    doubleTapSeekBadge = isForward to nextStackCount
                                }
                                when (UniversalPlayerFactory.resolveDoubleTapZone(tapOffset.x, widthPx)) {
                                    DoubleTapZone.LEFT_REWIND -> {
                                        seekByDelta(-UniversalPlayerFactory.DOUBLE_TAP_SEEK_MS)
                                    }
                                    DoubleTapZone.RIGHT_FORWARD -> {
                                        seekByDelta(UniversalPlayerFactory.DOUBLE_TAP_SEEK_MS)
                                    }
                                    DoubleTapZone.CENTER_TOGGLE_PLAY_PAUSE -> {
                                        controller.togglePlayPause()
                                        centerPlayPauseBadge =
                                            controller.isPlaying to ((centerPlayPauseBadge?.second ?: 0) + 1)
                                    }
                                }
                                controlsResetToken += 1
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        )
                    }
                    .pointerInput(
                        activeVideo.id,
                        isInPip,
                        isMiniModeUi,
                        screenW,
                        screenH,
                        miniWidthPx,
                        miniHeightPx
                    ) {
                        if (isInPip || !isMiniModeUi) return@pointerInput
                        val velocityTracker = VelocityTracker()
                        var dragDeltaX = 0f
                        var dragDeltaY = 0f
                        detectDragGestures(
                            onDragStart = {
                                isDraggingMiniCard = true
                                dragDeltaX = 0f
                                dragDeltaY = 0f
                                velocityTracker.resetTracking()
                            },
                            onDragCancel = {
                                isDraggingMiniCard = false
                                scope.launch {
                                    launch { miniOffsetX.animateTo(miniCornerTarget.first, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow)) }
                                    launch { miniOffsetY.animateTo(miniCornerTarget.second, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow)) }
                                }
                            },
                            onDragEnd = {
                                isDraggingMiniCard = false
                                val vel = velocityTracker.calculateVelocity()
                                if (dragDeltaY < -miniExpandSwipeUpPx ||
                                    (vel.y < -VideoWatchTransitionMath.FLING_VELOCITY_THRESHOLD_PX_PER_SEC &&
                                        abs(dragDeltaY) > abs(dragDeltaX))
                                ) {
                                    controller.expandFromMiniWindow()
                                    return@detectDragGestures
                                }
                                if (!controller.isPlaying && abs(dragDeltaX) > miniWidthPx * 0.72f) {
                                    controller.closeAndRelease()
                                    return@detectDragGestures
                                }
                                val centerX = miniOffsetX.value + miniWidthPx * 0.5f
                                val centerY = miniOffsetY.value + miniHeightPx * 0.5f
                                val nearest = YtOriginRoutePolicy.snapToNearestCorner(
                                    centerX = centerX,
                                    centerY = centerY,
                                    containerWidthPx = screenW,
                                    containerHeightPx = screenH
                                )
                                controller.updateCorner(nearest)
                                val target = YtOriginRoutePolicy.cornerOffsetPx(
                                    corner = nearest,
                                    containerWidthPx = screenW,
                                    containerHeightPx = screenH,
                                    cardWidthPx = miniWidthPx,
                                    cardHeightPx = miniHeightPx,
                                    marginHorizontalPx = miniMarginHPx,
                                    marginTopPx = miniMarginTopPx,
                                    marginBottomPx = miniMarginBottomPx
                                )
                                scope.launch {
                                    launch { miniOffsetX.animateTo(target.first, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow)) }
                                    launch { miniOffsetY.animateTo(target.second, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow)) }
                                }
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                                dragDeltaX += dragAmount.x
                                dragDeltaY += dragAmount.y
                                val maxX = (screenW - miniWidthPx - miniMarginHPx).coerceAtLeast(miniMarginHPx)
                                val maxY = (screenH - miniHeightPx - miniMarginBottomPx).coerceAtLeast(miniMarginTopPx)
                                scope.launch {
                                    miniOffsetX.snapTo((miniOffsetX.value + dragAmount.x).coerceIn(miniMarginHPx * 0.25f, maxX + miniMarginHPx * 0.5f))
                                    miniOffsetY.snapTo((miniOffsetY.value + dragAmount.y).coerceIn(miniMarginTopPx, maxY))
                                }
                            }
                        )
                    }
                    .pointerInput(
                        activeVideo.id,
                        isWatchFullscreen,
                        isInPip,
                        isMiniModeUi,
                        isPortraitClip,
                        upNextVideos.size,
                        screenH,
                        watchAudioManager
                    ) {
                        if (isInPip || isMiniModeUi) return@pointerInput
                        val touchSlopPx = viewConfiguration.touchSlop
                        val seekbarBottomGuardPx = 44.dp.toPx()
                        val minimizeSpanPx = (screenH * 0.45f).coerceAtLeast(240f)
                        val fullscreenSpanPx = (screenH * 0.65f).coerceAtLeast(300f)
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            if (down.position.y > size.height - seekbarBottomGuardPx) return@awaitEachGesture
                            val viewportWidthPx = size.width.toFloat().coerceAtLeast(1f)
                            val viewportHeightPx = size.height.toFloat().coerceAtLeast(1f)
                            val hasMoreVideos = isWatchFullscreen && !isPortraitClip && upNextVideos.size > 1
                            val verticalZone = UniversalPlayerFactory.resolveThreeZoneVerticalGesture(
                                startX = down.position.x,
                                startY = down.position.y,
                                viewportWidthPx = viewportWidthPx,
                                viewportHeightPx = viewportHeightPx,
                                bottomEdgeHandlePx = if (hasMoreVideos) seekbarBottomGuardPx else 0f,
                                hasMoreVideos = hasMoreVideos
                            )
                            var brightAccum = UniversalPlayerFactory.readEffectiveBrightnessFraction(
                                context = context,
                                activity = hostActivity
                            )
                            val maxVol = watchAudioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15
                            var volNormAccum = ((watchAudioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0).toFloat() / maxVol.toFloat())
                                .coerceIn(0f, 1f)
                            var lastAppliedVolStep = UniversalPlayerFactory.normalizedVolumeToStreamStep(volNormAccum, maxVol)
                            val velocityTracker = VelocityTracker()
                            velocityTracker.addPosition(down.uptimeMillis, down.position)
                            var totalDx = 0f
                            var totalDy = 0f
                            var verticalLocked = false

                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val pressed = event.changes.count { it.pressed }
                                    if (pressed == 0 || pressed >= 2) break
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.first()
                                    val delta = change.positionChange()
                                    if (!verticalLocked) {
                                        totalDx += delta.x
                                        totalDy += delta.y
                                        if (abs(totalDx) > touchSlopPx && abs(totalDx) >= abs(totalDy)) break
                                        if (abs(totalDy) > touchSlopPx && abs(totalDy) > abs(totalDx)) {
                                            if (verticalZone == PlayerVerticalGestureZone.CENTER_OR_BOTTOM_DRAWER) {
                                                verticalLocked = true
                                                isDraggingExpandSheet = true
                                            } else {
                                                // Inline/portrait mode: disable left/right Brightness & Volume vertical swipes
                                                // so scrolling or accidental touches never change volume or brightness.
                                                break
                                            }
                                        }
                                    } else {
                                        totalDy += delta.y
                                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                                        when (verticalZone) {
                                            PlayerVerticalGestureZone.LEFT_BRIGHTNESS -> {
                                                if (delta.y != 0f) {
                                                    change.consume()
                                                    brightAccum = UniversalPlayerFactory.applyWindowBrightnessFraction(
                                                        activity = hostActivity,
                                                        fraction = UniversalPlayerFactory.mapVerticalDragToUnitFraction(
                                                            currentFraction = brightAccum,
                                                            dyPx = delta.y,
                                                            viewportHeightPx = viewportHeightPx,
                                                            minVal = UniversalPlayerFactory.BRIGHTNESS_MIN,
                                                            maxVal = UniversalPlayerFactory.BRIGHTNESS_MAX
                                                        )
                                                    )
                                                    watchHudState = PlayerBrightnessVolumeHudState(
                                                        kind = PlayerBrightnessVolumeKind.BRIGHTNESS,
                                                        levelFraction = brightAccum
                                                    )
                                                    isWatchHudVisible = true
                                                }
                                            }
                                            PlayerVerticalGestureZone.RIGHT_VOLUME -> {
                                                if (delta.y != 0f) {
                                                    change.consume()
                                                    val am = watchAudioManager ?: continue
                                                    volNormAccum = UniversalPlayerFactory.mapVerticalDragToUnitFraction(
                                                        currentFraction = volNormAccum,
                                                        dyPx = delta.y,
                                                        viewportHeightPx = viewportHeightPx,
                                                        minVal = 0f,
                                                        maxVal = 1f
                                                    )
                                                    val nextStep = UniversalPlayerFactory.normalizedVolumeToStreamStep(volNormAccum, maxVol)
                                                    if (nextStep != lastAppliedVolStep) {
                                                        am.setStreamVolume(AudioManager.STREAM_MUSIC, nextStep, 0)
                                                        lastAppliedVolStep = nextStep
                                                    }
                                                    watchHudState = PlayerBrightnessVolumeHudState(
                                                        kind = PlayerBrightnessVolumeKind.VOLUME,
                                                        levelFraction = volNormAccum
                                                    )
                                                    isWatchHudVisible = true
                                                }
                                            }
                                            PlayerVerticalGestureZone.CENTER_OR_BOTTOM_DRAWER -> {
                                                if (!isWatchFullscreen) {
                                                    if (totalDy > 0f) {
                                                        val p = (1f - totalDy / minimizeSpanPx).coerceIn(0f, 1f)
                                                        scope.launch { playerExpandProgress.snapTo(p) }
                                                        change.consume()
                                                    }
                                                } else if (totalDy > 0f) {
                                                    val p = (2f - (totalDy / fullscreenSpanPx).coerceIn(0f, 0.35f))
                                                    scope.launch { playerExpandProgress.snapTo(p) }
                                                    change.consume()
                                                }
                                            }
                                        }
                                    }
                                }
                            } finally {
                                if (verticalZone == PlayerVerticalGestureZone.CENTER_OR_BOTTOM_DRAWER) {
                                    if (verticalLocked) {
                                        val vel = velocityTracker.calculateVelocity()
                                        isDraggingExpandSheet = false
                                        if (isWatchFullscreen) {
                                            if (!isPortraitClip && upNextVideos.size > 1 && totalDy <= -swipeFullscreenThresholdPx) {
                                                showMoreVideosOverlay = true
                                                controlsVisible = false
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                scope.launch {
                                                    playerExpandProgress.animateTo(2f, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow))
                                                }
                                            } else if (totalDy > 0f &&
                                                VideoWatchTransitionMath.shouldExitFullscreenOnSwipeDown(totalDy, fullscreenSwipeExitThresholdPx, vel.y)
                                            ) {
                                                showMoreVideosOverlay = false
                                                isWatchFullscreen = false
                                                activeSensorZone = null
                                                controlsResetToken += 1
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                scope.launch {
                                                    playerExpandProgress.animateTo(1f, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow))
                                                }
                                            } else {
                                                scope.launch {
                                                    playerExpandProgress.animateTo(2f, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow))
                                                }
                                            }
                                        } else {
                                            if (totalDy < -swipeFullscreenThresholdPx ||
                                                (vel.y < -VideoWatchTransitionMath.FLING_VELOCITY_THRESHOLD_PX_PER_SEC && totalDy < 0f)
                                            ) {
                                                activeSensorZone = null
                                                isWatchFullscreen = true
                                                controlsResetToken += 1
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            } else if (totalDy > 0f &&
                                                VideoWatchTransitionMath.shouldSnapToMini(playerExpandProgress.value, vel.y)
                                            ) {
                                                controller.minimizeToMiniWindow()
                                                scope.launch {
                                                    playerExpandProgress.animateTo(0f, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow))
                                                }
                                            } else {
                                                scope.launch {
                                                    playerExpandProgress.animateTo(1f, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow))
                                                }
                                            }
                                        }
                                    } else {
                                        isDraggingExpandSheet = false
                                    }
                                } else {
                                    isDraggingExpandSheet = false
                                    if (verticalLocked) {
                                        isDraggingWatchHud = false
                                        watchHudReleaseToken += 1
                                    }
                                }
                            }
                        }
                    }
                        }
                    )
            ) {
                var boundPlayerView by remember { mutableStateOf<PlayerView?>(null) }
                AndroidView(
                    factory = { ctx ->
                        UniversalPlayerFactory.inflateTexturePlayerView(
                            context = ctx,
                            resizeMode = if (isMiniModeUi && !isInPip) {
                                AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            } else {
                                AspectRatioFrameLayout.RESIZE_MODE_FIT
                            }
                        ).apply {
                            keepScreenOn = livePlayerIsPlaying
                            subtitleView?.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, subtitleTextSize.spValue)
                            this.player = player
                            boundPlayerView = this
                        }
                    },
                    update = { pv ->
                        val desiredResize = if (isMiniModeUi && !isInPip) {
                            AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        } else {
                            AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                        if (pv.resizeMode != desiredResize) {
                            pv.resizeMode = desiredResize
                            pv.requestLayout()
                        }
                        if (pv.player !== player) {
                            pv.player = player
                        }
                        if (pv.keepScreenOn != livePlayerIsPlaying) {
                            pv.keepScreenOn = livePlayerIsPlaying
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = if (isInPip) 1f else videoSurfaceScale
                            scaleY = if (isInPip) 1f else videoSurfaceScale
                            translationX = if (isInPip) 0f else videoSurfaceOffsetX
                            translationY = if (isInPip) 0f else videoSurfaceOffsetY
                        }
                        .align(Alignment.Center)
                )
                LaunchedEffect(boundPlayerView, isWatchFullscreen, activeVideo.id) {
                    boundPlayerView?.requestLayout()
                }
                LaunchedEffect(boundPlayerView, subtitleTextSize) {
                    boundPlayerView?.subtitleView?.setFixedTextSize(
                        TypedValue.COMPLEX_UNIT_SP,
                        subtitleTextSize.spValue
                    )
                }
                DisposableEffect(Unit) {
                    onDispose {
                        boundPlayerView?.player = null
                        boundPlayerView = null
                    }
                }

                if (isMiniModeUi) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(38.dp)
                            .align(Alignment.TopCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent)
                                )
                            )
                    )
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .fillMaxWidth()
                            .height(36.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MiniControlCircleButton(
                            icon = if (controller.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (controller.isPlaying) "Pause" else "Play",
                            onClick = { controller.togglePlayPause() },
                            modifier = Modifier.offset(x = 6.dp, y = 4.dp)
                        )
                        MiniControlCircleButton(
                            icon = Icons.Rounded.Close,
                            contentDescription = "Close mini-player",
                            onClick = { controller.closeAndRelease() },
                            modifier = Modifier.offset(x = (-6).dp, y = 4.dp)
                        )
                    }
                    if (effectiveDuration > 0L) {
                        val frac = (shownPos.toFloat() / effectiveDuration.toFloat()).coerceIn(0f, 1f)
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .height(2.5.dp)
                                .background(Color.White.copy(alpha = 0.22f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(frac)
                                    .height(2.5.dp)
                                    .background(Color(0xFFFF4D8D))
                            )
                        }
                    }
                }

                if (!isMiniModeUi && !isInPip) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = hudFadeAlpha }
                    ) {

                // Left/Right Double-Tap ±15s Ripple & Pill Overlay (works in both compact & fullscreen watch modes)
                val seekFeedback = doubleTapSeekBadge
                if (seekFeedback != null && !isInPip) {
                    val isForward = seekFeedback.first
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(if (isForward) Alignment.CenterEnd else Alignment.CenterStart)
                            .padding(horizontal = if (isWatchFullscreen) 42.dp else 20.dp)
                            .zIndex(24f)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(Color(0x59FFFFFF), Color(0x00FFFFFF))
                                )
                            )
                            .padding(18.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0xD90E0E14))
                                .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = if (isForward) Icons.Outlined.FastForward else Icons.Outlined.FastRewind,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = (seekFeedback.second * 15).let { sec -> if (isForward) "+${sec}s" else "-${sec}s" },
                                style = MaterialTheme.typography.labelLarge.copy(
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                )
                            )
                        }
                    }
                }

                // Center Double-Tap Play/Pause Pill Overlay
                val playPauseFeedback = centerPlayPauseBadge
                if (playPauseFeedback != null && !isInPip) {
                    val isNowPlaying = playPauseFeedback.first
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .zIndex(24f)
                            .clip(CircleShape)
                            .background(Color(0xD90E0E14))
                            .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                            .padding(horizontal = 16.dp, vertical = 9.dp)
                    ) {
                        Icon(
                            imageVector = if (isNowPlaying) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (isNowPlaying) "Play" else "Pause",
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                }

                // Left Brightness / Right Volume Frosted Liquid Glass Pill
                BrightnessVolumeHudPill(
                    state = watchHudState,
                    visible = isWatchHudVisible && !isInPip && !isMiniModeUi,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .zIndex(25f)
                )

                // Translucent "Stats for Nerds" live stream telemetry pill
                if (controller.statsForNerdsEnabled && !isInPip) {
                    val summary = controller.telemetrySnapshot.formatCompactSummary()
                    if (summary.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(10.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.Black.copy(alpha = 0.66f))
                                .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 9.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = summary,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = Color(0xFFE2E8F0),
                                    fontSize = 10.5.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Live Media3 Transformer Hardware Proxy Progress Pill
                val transcodeProg = controller.proxyTranscodeProgress
                if (transcodeProg != null && !isInPip) {
                    val pct = (transcodeProg * 100f).roundToInt().coerceIn(0, 100)
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .zIndex(25f)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.72f))
                            .border(1.dp, Color(0xAA38BDF8), CircleShape)
                            .padding(start = 11.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Optimizing ${controller.proxyTranscodingTargetLabel ?: "HD"}… $pct%",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = Color(0xFFE0F2FE),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = "tnum"
                            )
                        )
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .clickable { controller.cancelProxyTranscode() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Cancel quality optimization",
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }

                // PlaybackHealthMonitor Lag-Recovery Banner
                val activeLag = controller.lagSuggestion
                if (activeLag != null && transcodeProg == null && !isInPip) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 10.dp, vertical = 12.dp)
                            .zIndex(25f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.Black.copy(alpha = 0.80f))
                            .border(1.dp, Color(0xAAFBBF24), RoundedCornerShape(14.dp))
                            .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = activeLag.message,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = Color(0xFFFEF3C7),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0xFF38BDF8))
                                .clickable { controller.acceptLagSuggestionTo720p() }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "Switch",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = Color.Black,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .clickable { controller.dismissLagSuggestion() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss lag alert",
                                tint = Color.White.copy(alpha = 0.82f),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }

                // Synchronized AI Captions / Translated Subtitles / Dual Subtitles Overlay
                val dualBaseCues = aiCaptionCues.ifEmpty { loadedExternalCues }
                val watchCueBottomPad = if (controlsVisible) 62.dp else 14.dp
                if (dualSubtitlesEnabled && !isInPip && dualBaseCues.isNotEmpty()) {
                    DualSubtitleOverlay(
                        enabled = true,
                        positionMs = controller.positionMs,
                        subtitleDelayMs = subtitleDelayMs,
                        primaryCues = dualBaseCues,
                        secondaryCues = secondarySubtitleCues.ifEmpty { dualBaseCues },
                        controlsVisible = controlsVisible,
                        isSkipPillVisible = activeLag != null,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                } else if (isAiCaptionsEnabled && !isInPip && !activeAiCueText.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(start = 18.dp, end = 18.dp, bottom = watchCueBottomPad)
                            .zIndex(21f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xB8000000))
                            .border(0.75.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = activeAiCueText.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = Color.White,
                                fontSize = subtitleTextSize.spValue.sp,
                                lineHeight = (subtitleTextSize.spValue * 1.28f).sp,
                                fontWeight = FontWeight.Medium
                            ),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }

                // Subtle persistent thin progress line when HUD is hidden
                if (!controlsVisible && effectiveDuration > 0L && !isInPip) {
                    val frac = (shownPos.toFloat() / effectiveDuration.toFloat()).coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(2.5.dp)
                            .background(Color.White.copy(alpha = 0.22f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(frac)
                                .height(2.5.dp)
                                .background(Color(0xFFFF4D8D))
                        )
                    }
                }

                // Left dark shadow + metadata overlay for first 10 seconds (or when controls are tapped open) in fullscreen
                val activeWatchChapter = remember(videoChapters, shownPos) {
                    VideoChapterMath.findActiveChapter(videoChapters, shownPos)?.title
                }
                val liveWatchFps = remember(controller.telemetrySnapshot.fpsLabel) {
                    controller.telemetrySnapshot.fpsLabel.removeSuffix("fps").trim().toFloatOrNull() ?: 0f
                }
                CinematicIdlePauseOverlay(
                    visible = (isIntroMetadataVisible || controlsVisible) &&
                        isWatchFullscreen &&
                        !isInPip &&
                        !showMoreVideosOverlay &&
                        activeUtilitySheet == WatchUtilityOverlaySheet.NONE &&
                        !showQualitySheet &&
                        audioSubtitlesFocusSection == null,
                    isLandscape = isWatchFullscreen && !isPortraitClip,
                    filename = effectiveTitle,
                    folderName = activeVideo.bucketName,
                    dateAdded = activeVideo.dateAdded,
                    activeChapterTitle = activeWatchChapter,
                    resolutionLabel = techSpec.resolutionLabel,
                    frameRate = liveWatchFps,
                    durationMs = effectiveDuration,
                    codecLabel = techSpec.codecLabel,
                    sizeBytes = activeVideo.sizeBytes,
                    privateNote = null,
                    digestSummary = null,
                    isSafeViewLocked = false,
                    resolvedTitleArt = resolvedTitleArt,
                    exitFadeMs = CinematicIdlePausePolicy.INTRO_EXIT_FADE_MS,
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(12f)
                )

                // Player Controls HUD Overlay (`102304.jpg`) positioned strictly above surface/tap layer
                androidx.compose.animation.AnimatedVisibility(
                    visible = controlsVisible && !isInPip && !showMoreVideosOverlay,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(15f)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        Color.Black.copy(alpha = 0.58f),
                                        Color.Black.copy(alpha = 0.22f),
                                        Color.Black.copy(alpha = 0.68f)
                                    )
                                )
                            )
                            .then(
                                if (isWatchFullscreen) {
                                    Modifier
                                        .statusBarsPadding()
                                        .navigationBarsPadding()
                                        .padding(horizontal = 16.dp, vertical = 12.dp)
                                } else {
                                    Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                }
                            )
                    ) {
                        // Top Row: Minimize `⌄` / Exit Fullscreen + Utility Controls & Fullscreen Toggle
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.52f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                                modifier = Modifier
                                    .size(36.dp)
                                    .clickable {
                                        if (isWatchFullscreen) {
                                            isWatchFullscreen = false
                                            activeSensorZone = null
                                        } else {
                                            controller.minimizeToMiniWindow()
                                        }
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = if (isWatchFullscreen) {
                                            "Exit Fullscreen"
                                        } else {
                                            "Minimize to Mini-Player"
                                        },
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isWatchFullscreen) {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color.Black.copy(alpha = 0.52f),
                                        border = BorderStroke(
                                            1.dp,
                                            if (isFavorite) Color(0xFFFF4D8D) else Color.White.copy(alpha = 0.22f)
                                        ),
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clickable {
                                                val targetFavorite = !isFavorite
                                                if (targetFavorite) {
                                                    heartBurstOriginInRoot = null
                                                    heartBurstToken += 1
                                                }
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                scope.launch {
                                                    val added = userPrefs.toggleFavoriteVideoUri(activeVideo.uri.toString())
                                                    withContext(Dispatchers.IO) {
                                                        runCatching { repository.syncVideoFavoriteState(activeVideo, added) }
                                                    }
                                                }
                                            }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                                contentDescription = if (isFavorite) "Unlike" else "Like",
                                                tint = if (isFavorite) Color(0xFFFF4D8D) else Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }

                                    Surface(
                                        shape = CircleShape,
                                        color = Color.Black.copy(alpha = 0.52f),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clickable {
                                                controller.refreshTrackChoices()
                                                audioSubtitlesFocusSection = AudioSubtitlesFocusSection.AUDIO
                                            }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Outlined.Audiotrack,
                                                contentDescription = "Audio Tracks",
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }

                                    Surface(
                                        shape = CircleShape,
                                        color = Color.Black.copy(alpha = 0.52f),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clickable {
                                                controller.refreshTrackChoices()
                                                audioSubtitlesFocusSection = AudioSubtitlesFocusSection.SUBTITLES
                                            }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Outlined.ClosedCaption,
                                                contentDescription = "Subtitles",
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }

                                    if (controller.activeSeriesGroup != null) {
                                        Surface(
                                            shape = CircleShape,
                                            color = Color.Black.copy(alpha = 0.52f),
                                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clickable { controller.openSeriesEpisodesDrawer() }
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Outlined.VideoLibrary,
                                                    contentDescription = "Episodes list",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                Surface(
                                    shape = CircleShape,
                                    color = Color.Black.copy(alpha = 0.52f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clickable {
                                            controller.refreshQualityOptions()
                                            activeUtilitySheet = WatchUtilityOverlaySheet.UTILITIES
                                        }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Outlined.Settings,
                                            contentDescription = "Player Utilities",
                                            tint = Color.White,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Center Transport Cluster: Previous / Play-Pause / Next
                        Row(
                            modifier = Modifier.align(Alignment.Center),
                            horizontalArrangement = Arrangement.spacedBy(24.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { controller.playPrevious() },
                                enabled = upNextVideos.size > 1,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.45f))
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipPrevious,
                                    contentDescription = "Previous video",
                                    tint = if (upNextVideos.size > 1) Color.White else Color.White.copy(alpha = 0.4f),
                                    modifier = Modifier.size(26.dp)
                                )
                            }

                            IconButton(
                                onClick = {
                                    livePlayerIsPlaying = UniversalPlayerFactory.togglePlayPauseDirect(player)
                                    controlsResetToken += 1
                                },
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.62f))
                                    .border(1.dp, Color.White.copy(alpha = 0.32f), CircleShape)
                            ) {
                                Icon(
                                    imageVector = if (livePlayerIsPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (livePlayerIsPlaying) "Pause" else "Play",
                                    tint = Color.White,
                                    modifier = Modifier.size(32.dp)
                                )
                            }

                            IconButton(
                                onClick = { controller.playNext() },
                                enabled = upNextVideos.size > 1,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.45f))
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipNext,
                                    contentDescription = "Next video",
                                    tint = if (upNextVideos.size > 1) Color.White else Color.White.copy(alpha = 0.4f),
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }

                        // Bottom Scrub Bar + `0:01 / 2:25` Timestamp
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                        ) {
                            val totalText = YtOriginRoutePolicy.formatTimestamp(effectiveDuration)
                            val elapsedText = YtOriginRoutePolicy.formatTimestamp(shownPos)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "$elapsedText / $totalText",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum"
                                    )
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (isWatchFullscreen && !isPortraitClip && upNextVideos.size > 1) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.56f))
                                                .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                                                .clickable {
                                                    showMoreVideosOverlay = true
                                                    controlsVisible = false
                                                }
                                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.KeyboardArrowUp,
                                                contentDescription = "More videos",
                                                tint = Color.White,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Text(
                                                text = "More videos",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    color = Color.White,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            )
                                        }
                                    }
                                    activeVideo.resolutionBadge?.let { resBadge ->
                                        Text(
                                            text = resBadge,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = Color.White.copy(alpha = 0.85f),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(Color.Black.copy(alpha = 0.45f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = Color.Black.copy(alpha = 0.52f),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clickable {
                                                activeSensorZone = null
                                                showMoreVideosOverlay = false
                                                isWatchFullscreen = !isWatchFullscreen
                                                controlsResetToken += 1
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (isWatchFullscreen) {
                                                    Icons.Rounded.FullscreenExit
                                                } else {
                                                    Icons.Rounded.Fullscreen
                                                },
                                                contentDescription = if (isWatchFullscreen) {
                                                    "Exit Fullscreen"
                                                } else {
                                                    "Fullscreen Player"
                                                },
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            Slider(
                                value = if (effectiveDuration > 0L) {
                                    (shownPos.toFloat() / effectiveDuration.toFloat()).coerceIn(0f, 1f)
                                } else 0f,
                                onValueChange = { fraction ->
                                    isScrubbing = true
                                    scrubPreviewMs = (fraction * effectiveDuration).toLong()
                                },
                                onValueChangeFinished = {
                                    controller.seekTo(scrubPreviewMs)
                                    isScrubbing = false
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = Color(0xFFFF4D8D),
                                    activeTrackColor = Color(0xFFFF4D8D),
                                    inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(26.dp)
                            )
                        }
                    }
                }
                // YouTube-style Landscape "More videos" Swipe-Up Carousel Drawer (`103839.jpg`)
                LandscapeMoreVideosOverlay(
                    visible = showMoreVideosOverlay && isWatchFullscreen && !isPortraitClip && !isInPip && upNextVideos.size > 1,
                    currentVideo = activeVideo,
                    playlistVideos = upNextVideos,
                    videoProgressMap = videoProgressMap,
                    autoplayEnabled = autoplayEnabled,
                    onToggleAutoplay = {
                        scope.launch {
                            userPrefs.setVideoAutoplayEnabled(!autoplayEnabled)
                        }
                    },
                    onSelectVideo = { _, vid ->
                        controller.selectQueueVideo(vid)
                        showMoreVideosOverlay = false
                    },
                    onDismiss = { showMoreVideosOverlay = false },
                    modifier = Modifier.zIndex(32f)
                )
                    }
                }
            }
        }

        if (!isWatchFullscreen && !isInPip && panelAlpha > 0.01f) {
            // 2. Video Metadata, Quick Actions & Up Next Global Queue (`103848_2.jpg`)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(10f)
                    .padding(top = with(density) { (curY + curH).coerceAtLeast(0f).toDp() })
                    .graphicsLayer { alpha = panelAlpha }
                    .background(if (colors.isDark) Color.Black else Color(0xFFF6F7FA))
            ) {
                val dateLabel = remember(activeVideo.dateAdded) {
                    if (activeVideo.dateAdded > 0L) {
                        SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(activeVideo.dateAdded))
                    } else ""
                }
                val sizeMb = remember(activeVideo.sizeBytes) {
                    if (activeVideo.sizeBytes > 0L) {
                        String.format(Locale.US, "%.1f MB", activeVideo.sizeBytes / (1024.0 * 1024.0))
                    } else ""
                }
                val metaLine = remember(activeVideo.bucketName, dateLabel, activeVideo.resolutionBadge, sizeMb) {
                    listOfNotNull(
                        activeVideo.bucketName?.takeIf { it.isNotBlank() },
                        dateLabel.takeIf { it.isNotBlank() },
                        activeVideo.resolutionBadge,
                        sizeMb.takeIf { it.isNotBlank() }
                    ).joinToString(" • ")
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 28.dp)
                ) {
                // Title + Folder/Resolution Info + Frosted Action Pills (`102304.jpg`)
                item(key = "watch_metadata_header") {
                    val seriesEp = controller.activeSeriesEpisode
                    val seriesGroup = controller.activeSeriesGroup
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (seriesEp != null && seriesGroup != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0x2238BDF8))
                                        .border(1.dp, Color(0x6638BDF8), RoundedCornerShape(8.dp))
                                        .clickable { controller.openSeriesEpisodesDrawer() }
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = "Season ${seriesEp.seasonNumber} Episode ${seriesEp.episodeNumber}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = Color(0xFF38BDF8),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp
                                        )
                                    )
                                }
                                Text(
                                    text = seriesGroup.seriesTitle,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = colors.textSecondary,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Text(
                            text = extensionResolvedTitle ?: seriesEp?.episodeTitle ?: effectiveTitle,
                            style = MaterialTheme.typography.titleMedium.copy(
                                color = colors.textPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (metaLine.isNotBlank()) {
                            Text(
                                text = metaLine,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = colors.textSecondary,
                                    fontSize = 12.sp
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            WatchGlassActionPill(
                                icon = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                label = if (isFavorite) "Favorited" else "Favorite",
                                highlighted = isFavorite,
                                activeTint = Color(0xFFFF4D8D),
                                onClick = {
                                    val targetFavorite = !isFavorite
                                    if (targetFavorite) {
                                        heartBurstOriginInRoot = favPillOriginInRoot
                                        heartBurstToken += 1
                                    }
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    scope.launch {
                                        val added = userPrefs.toggleFavoriteVideoUri(activeVideo.uri.toString())
                                        withContext(Dispatchers.IO) {
                                            runCatching { repository.syncVideoFavoriteState(activeVideo, added) }
                                        }
                                    }
                                },
                                modifier = Modifier.onGloballyPositioned { coords ->
                                    if (coords.isAttached) {
                                        favPillOriginInRoot = coords.positionInRoot() + Offset(
                                            coords.size.width / 2f,
                                            coords.size.height / 2f
                                        )
                                    }
                                }
                            )

                            WatchGlassActionPill(
                                icon = Icons.Outlined.Headphones,
                                label = "Music Mode",
                                highlighted = controller.isMusicModeActive,
                                activeTint = Color(0xFF38BDF8),
                                onClick = {
                                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                                        val granted = androidx.core.content.ContextCompat.checkSelfPermission(
                                            context,
                                            android.Manifest.permission.POST_NOTIFICATIONS
                                        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                                        if (!granted) {
                                            musicNotificationPermissionLauncher.launch(
                                                android.Manifest.permission.POST_NOTIFICATIONS
                                            )
                                        }
                                    }
                                    controller.enterMusicMode()
                                }
                            )

                            WatchGlassActionPill(
                                icon = Icons.Outlined.Audiotrack,
                                label = if (controller.audioTracks.size > 1) {
                                    "Audio (${controller.audioTracks.size})"
                                } else {
                                    "Audio"
                                },
                                highlighted = controller.audioTracks.size > 1,
                                onClick = {
                                    controller.refreshTrackChoices()
                                    audioSubtitlesFocusSection = AudioSubtitlesFocusSection.AUDIO
                                }
                            )

                            WatchGlassActionPill(
                                icon = Icons.Outlined.ClosedCaption,
                                label = if (!controller.externalSubtitleName.isNullOrBlank() ||
                                    controller.subtitleTracks.any { it.isSelected } ||
                                    isAiCaptionsEnabled
                                ) {
                                    "CC On"
                                } else {
                                    "Subtitles"
                                },
                                highlighted = !controller.externalSubtitleName.isNullOrBlank() ||
                                    controller.subtitleTracks.any { it.isSelected } ||
                                    isAiCaptionsEnabled,
                                activeTint = Color(0xFF34D399),
                                onClick = {
                                    controller.refreshTrackChoices()
                                    audioSubtitlesFocusSection = AudioSubtitlesFocusSection.SUBTITLES
                                }
                            )

                            WatchGlassActionPill(
                                icon = Icons.Outlined.HighQuality,
                                label = when {
                                    controller.proxyTranscodeProgress != null ->
                                        "${controller.proxyTranscodingTargetLabel ?: "HD"}…"
                                    controller.selectedQualityChoice == WatchQualityChoice.AUTO -> "Quality"
                                    else -> controller.selectedQualityChoice.shortLabel
                                },
                                highlighted = controller.selectedQualityChoice != WatchQualityChoice.AUTO,
                                activeTint = Color(0xFF38BDF8),
                                onClick = {
                                    controller.refreshQualityOptions()
                                    showQualitySheet = true
                                }
                            )

                            val seriesEpPill = controller.activeSeriesEpisode
                            if (seriesEpPill != null && controller.activeSeriesGroup != null) {
                                WatchGlassActionPill(
                                    icon = Icons.Outlined.VideoLibrary,
                                    label = "Episodes",
                                    highlighted = controller.showSeriesEpisodesDrawer,
                                    activeTint = Color(0xFF38BDF8),
                                    onClick = { controller.openSeriesEpisodesDrawer() }
                                )
                            }

                            WatchGlassActionPill(
                                icon = Icons.Outlined.ContentCut,
                                label = "Edit / Trim",
                                highlighted = false,
                                onClick = {
                                    val curPos = controller.positionMs
                                    controller.minimizeToMiniWindow()
                                    onEditVideoClick(activeVideo, curPos, effectiveDuration)
                                }
                            )

                            WatchGlassActionPill(
                                icon = Icons.Outlined.Share,
                                label = "Share",
                                highlighted = false,
                                onClick = { shareVideoMedia(context, activeVideo) }
                            )

                            WatchGlassActionPill(
                                icon = Icons.Outlined.DeleteOutline,
                                label = "Trash",
                                highlighted = false,
                                activeTint = Color(0xFFFF6B6B),
                                isDestructive = true,
                                onClick = { onMoveVideoToTrash(activeVideo) }
                            )
                        }
                    }

                    HorizontalDivider(color = colors.border)

                    // Horizontal Scrollable Folder Filter Chip Bar (`102306.jpg`)
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(
                            items = folderFilterChips,
                            key = { chip -> chip.key }
                        ) { chip ->
                            val isSelected = chip.key == controller.selectedFolderFilterKey
                            val chipFill = when {
                                isSelected && colors.isDark -> Color.White
                                isSelected && !colors.isDark -> Color(0xFF111114)
                                else -> colors.cardFill
                            }
                            val chipText = when {
                                isSelected && colors.isDark -> Color.Black
                                isSelected && !colors.isDark -> Color.White
                                else -> colors.textPrimary
                            }
                            val chipBorder = if (isSelected) chipFill else colors.border
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(chipFill)
                                    .border(1.dp, chipBorder, RoundedCornerShape(10.dp))
                                    .clickable {
                                        controller.selectFolderFilter(
                                            filterKey = chip.key,
                                            allDeviceVideos = allDeviceVideos,
                                            favoriteVideoUris = favoriteVideoUris
                                        )
                                    }
                                    .padding(horizontal = 13.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = chip.label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = chipText,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = colors.border)
                }

                // Up Next Queue Header (`102303.jpg`)
                item(key = "up_next_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            val queueHeaderTitle = if (controller.selectedFolderFilterKey == YtOriginRoutePolicy.KEY_ALL || activeChipSpec == null) {
                                "Up Next • All Device Videos"
                            } else {
                                "Up Next • ${activeChipSpec.label}"
                            }
                            Text(
                                text = queueHeaderTitle,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.Bold
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${upNextVideos.size} ${if (upNextVideos.size == 1) "video" else "videos"}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = colors.textSecondary
                                )
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val isLargeCards = upNextViewMode == UpNextViewMode.LARGE_CARDS
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        if (isLargeCards) {
                                            if (colors.isDark) Color(0x33FF4D8D) else Color(0x22FF4D8D)
                                        } else {
                                            colors.cardFill
                                        }
                                    )
                                    .border(
                                        1.dp,
                                        if (isLargeCards) Color(0xFFFF4D8D) else colors.border,
                                        CircleShape
                                    )
                                    .clickable {
                                        val nextMode = upNextViewMode.toggle()
                                        scope.launch {
                                            userPrefs.setUpNextViewMode(nextMode.name)
                                        }
                                    }
                                    .padding(horizontal = 11.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isLargeCards) {
                                        Icons.Rounded.ViewList
                                    } else {
                                        Icons.Rounded.ViewAgenda
                                    },
                                    contentDescription = if (isLargeCards) {
                                        "Switch to Compact List"
                                    } else {
                                        "Switch to Large Cards"
                                    },
                                    tint = if (isLargeCards) Color(0xFFFF4D8D) else colors.textPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(colors.cardFill)
                                    .border(1.dp, colors.border, CircleShape)
                                    .clickable { onOpenReelsFeed(activeVideo) }
                                    .padding(horizontal = 11.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = androidx.compose.ui.res.painterResource(id = R.drawable.ic_reels_feed),
                                    contentDescription = "Open Reels Feed",
                                    tint = colors.textPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            QueueControlChip(
                                icon = Icons.Rounded.Shuffle,
                                label = "Shuffle",
                                active = controller.isShuffled,
                                onClick = { controller.toggleShuffle(allDeviceVideos, favoriteVideoUris) }
                            )
                        }
                    }
                }

                // Global Suggestion Queue Rows (`102303.jpg` & `103865.jpg`)
                items(
                    items = upNextVideos,
                    key = { "yt_queue_${it.id}_${it.uri}" },
                    contentType = {
                        if (upNextViewMode == UpNextViewMode.LARGE_CARDS) {
                            "yt_up_next_large_card"
                        } else {
                            "yt_up_next_row"
                        }
                    }
                ) { candidate ->
                    val isCurrent = candidate.uri.toString() == activeVideo.uri.toString()
                    val watchFrac = VideoProgressEntity.watchFraction(videoProgressMap[candidate.uri.toString()])
                    if (upNextViewMode == UpNextViewMode.LARGE_CARDS) {
                        UpNextLargeCardItem(
                            video = candidate,
                            isCurrentlyPlaying = isCurrent,
                            watchFraction = watchFrac,
                            onClick = { controller.selectQueueVideo(candidate) },
                            onShare = { shareVideoMedia(context, candidate) },
                            onMoveToTrash = { onMoveVideoToTrash(candidate) }
                        )
                    } else {
                        UpNextQueueRow(
                            video = candidate,
                            isCurrentlyPlaying = isCurrent,
                            watchFraction = watchFrac,
                            onClick = { controller.selectQueueVideo(candidate) }
                        )
                    }
                }

                item(key = "queue_bottom_nav_pad") {
                    Spacer(modifier = Modifier.navigationBarsPadding())
                }
            }
            }
        }

        // Synchronized Light Pink Ambient Edge Lighting + 4-Stage Heart Burst
        val watchCollectorBottomDp = if (isWatchFullscreen) 86 else 136
        if (!isInPip && !isMiniModeUi) {
        AmbientEdgeLightOverlay(
            triggerToken = heartBurstToken,
            enabled = ambientLightEffectEnabled,
            modifier = Modifier.zIndex(50f)
        )
        HeartBurstOverlay(
            burstToken = heartBurstToken,
            burstOriginInRoot = heartBurstOriginInRoot,
            isFavorite = isFavorite,
            ambientLightEffectEnabled = ambientLightEffectEnabled,
            onToggleFavoriteFromPill = {},
            showSettledPill = false,
            modifier = Modifier.zIndex(51f)
        )
        NeonHeartRippleOverlay(
            burstToken = heartBurstToken,
            burstOriginInRoot = heartBurstOriginInRoot,
            isFavorite = isFavorite,
            enabled = neonHeartRippleEnabled,
            onToggleFavoriteFromPill = {},
            showSettledPill = false,
            pillBottomPaddingDp = 28,
            collectorState = heartCollectorState,
            collectorBottomPaddingDp = watchCollectorBottomDp,
            modifier = Modifier.zIndex(52f)
        )
        HeartCollectorDock(
            state = heartCollectorState,
            bottomPaddingDp = watchCollectorBottomDp,
            modifier = Modifier.zIndex(53f)
        )

        audioSubtitlesFocusSection?.let { focusSection ->
            AudioSubtitlesSheet(
                initialFocusSection = focusSection,
                audioTracks = controller.audioTracks,
                subtitleTracks = controller.subtitleTracks,
                externalSubtitleName = controller.externalSubtitleName,
                subtitleSize = subtitleTextSize,
                audioDelayMs = controller.audioSyncOffsetMs,
                subtitleDelayMs = subtitleDelayMs,
                onSelectAudioTrack = { choice ->
                    isAiDubbingEnabled = false
                    dubJob?.cancel()
                    dubMixer.reset { vol -> runCatching { player.volume = vol } }
                    controller.selectAudioTrack(choice)
                    audioSubtitlesFocusSection = null
                },
                onSelectSubtitleTrack = { choice ->
                    isAiCaptionsEnabled = false
                    isTranslatedSubtitlesActive = false
                    controller.selectSubtitleTrack(choice)
                    audioSubtitlesFocusSection = null
                },
                onDisableSubtitles = {
                    captionJob?.cancel()
                    captionJob = null
                    captionProgress = CaptionProgressState()
                    isAiCaptionsEnabled = false
                    isTranslatedSubtitlesActive = false
                    controller.disableSubtitles()
                    audioSubtitlesFocusSection = null
                },
                onPickExternalSubtitle = {
                    audioSubtitlesFocusSection = null
                    externalSubtitlePicker.launch(arrayOf("*/*"))
                },
                onSelectSubtitleSize = { subtitleTextSize = it },
                onAdjustAudioDelayMs = { nextDelayMs ->
                    val minBound = if (isAiDubbingEnabled) -30_000L else -2_000L
                    val clamped = nextDelayMs.coerceIn(minBound, 30_000L)
                    controller.setAudioSyncOffsetMs(clamped)
                    val sign = if (clamped > 0L) "+" else ""
                    showWatchToast("Audio delay: ${sign}${clamped} ms")
                },
                onAdjustSubtitleDelayMs = { nextDelayMs ->
                    val clamped = nextDelayMs.coerceIn(-30_000L, 30_000L)
                    subtitleDelayMs = clamped
                    showWatchToast("Subtitle delay: ${clamped} ms")
                },
                onDismiss = { audioSubtitlesFocusSection = null },
                isAiCaptionsActive = isAiCaptionsEnabled,
                isTranslatedActive = isTranslatedSubtitlesActive,
                aiCueCount = aiCaptionCues.size,
                selectedSpeechLanguage = selectedCaptionSpeechLang,
                sourceTranslateLanguageCode = sourceTranslateLangCode,
                targetTranslateLanguageCode = targetTranslateLangCode,
                captionProgress = captionProgress,
                onAutoGenerateCaptions = { speechLang ->
                    captionJob?.cancel()
                    selectedCaptionSpeechLang = speechLang
                    isAiCaptionsEnabled = true
                    isTranslatedSubtitlesActive = false
                    UniversalPlayerFactory.disableTrackType(player, C.TRACK_TYPE_TEXT, true)
                    val anchorMs = runCatching { player.currentPosition }.getOrDefault(0L)
                    val totalDur = runCatching { player.duration }.getOrDefault(effectiveDuration).coerceAtLeast(effectiveDuration)
                    captionJob = scope.launch {
                        val cues = SmartVocalCaptionEngine.generateSmartCaptions(
                            context = context,
                            videoUri = activeVideo.uri,
                            mediaKey = watchMediaCaptionKey,
                            speechLanguage = speechLang,
                            autoDetectLanguage = false,
                            durationMs = totalDur,
                            anchorPositionMs = anchorMs,
                            onProgress = { progress -> captionProgress = progress },
                            onIncrementalCues = { partial -> aiCaptionCues = partial }
                        )
                        if (cues.isNotEmpty()) {
                            aiCaptionCues = cues
                            showWatchToast("${speechLang.shortLabel} captions ready (${cues.size} lines)")
                        }
                    }
                },
                onTranslateSubtitles = { srcCode, dstCode ->
                    captionJob?.cancel()
                    sourceTranslateLangCode = srcCode
                    targetTranslateLangCode = dstCode
                    isAiCaptionsEnabled = true
                    UniversalPlayerFactory.disableTrackType(player, C.TRACK_TYPE_TEXT, true)
                    val anchorMs = runCatching { player.currentPosition }.getOrDefault(0L)
                    val totalDur = runCatching { player.duration }.getOrDefault(effectiveDuration).coerceAtLeast(effectiveDuration)
                    val existingSource = if (loadedExternalCues.isNotEmpty()) loadedExternalCues else aiCaptionCues
                    captionJob = scope.launch {
                        val translated = SyncedSubtitleTranslator.translateVideoOrLoadedSubtitles(
                            context = context,
                            videoUri = activeVideo.uri,
                            mediaKey = watchMediaCaptionKey,
                            existingCues = existingSource,
                            sourceLanguageCode = srcCode,
                            targetLanguageCode = dstCode,
                            durationMs = totalDur,
                            anchorPositionMs = anchorMs,
                            defaultSpeechLanguage = selectedCaptionSpeechLang,
                            onProgress = { p -> captionProgress = p },
                            onIncrementalCues = { partial ->
                                aiCaptionCues = partial
                                isTranslatedSubtitlesActive = partial.any { !it.translatedText.isNullOrBlank() }
                            }
                        )
                        if (translated.isNotEmpty()) {
                            aiCaptionCues = translated
                            isTranslatedSubtitlesActive = true
                            val targetName = SubtitleCueUtils.findLanguageOption(dstCode)?.displayName ?: dstCode.uppercase()
                            showWatchToast("Translated to $targetName")
                        }
                    }
                },
                onCancelCaptionJob = {
                    captionJob?.cancel()
                    captionJob = null
                    captionProgress = CaptionProgressState()
                },
                isAiDubbingActive = isAiDubbingEnabled,
                dubSourceLanguageCode = dubSourceLangCode,
                dubTargetLanguageCode = dubTargetLangCode,
                dubVoiceGender = dubVoiceGender,
                dubOriginalBgmVolume = dubOriginalBgmVolume,
                dubProgress = dubProgress,
                dubCueCount = dubCues.size,
                onStartAiDubbing = { srcCode, dstCode, gender ->
                    dubJob?.cancel()
                    dubSourceLangCode = srcCode
                    dubTargetLangCode = dstCode
                    dubVoiceGender = gender
                    isAiDubbingEnabled = true
                    val anchorMs = runCatching { player.currentPosition }.getOrDefault(0L)
                    val totalDur = runCatching { player.duration }.getOrDefault(effectiveDuration).coerceAtLeast(effectiveDuration)
                    val existingSource = if (loadedExternalCues.isNotEmpty()) loadedExternalCues else aiCaptionCues
                    dubJob = scope.launch {
                        val synthesized = LiveAudioDubbingEngine.generateDubbedTrack(
                            context = context,
                            videoUri = activeVideo.uri,
                            mediaKey = watchMediaCaptionKey,
                            existingCues = existingSource,
                            sourceLanguageCode = srcCode,
                            targetLanguageCode = dstCode,
                            voiceGender = gender,
                            durationMs = totalDur,
                            anchorPositionMs = anchorMs,
                            defaultSpeechLanguage = selectedCaptionSpeechLang,
                            onProgress = { p -> dubProgress = p },
                            onIncrementalDubCues = { partial -> dubCues = partial }
                        )
                        if (synthesized.isNotEmpty()) {
                            dubCues = synthesized
                            val dstLabel = SubtitleCueUtils.findLanguageOption(dstCode)?.displayName ?: dstCode.uppercase()
                            showWatchToast("$dstLabel AI Dubbing ready (${synthesized.size} lines)")
                        }
                    }
                },
                onChangeDubBgmVolume = { vol -> dubOriginalBgmVolume = vol.coerceIn(0f, 1f) },
                onCancelDubbingJob = {
                    dubJob?.cancel()
                    dubJob = null
                    dubProgress = DubbingProgressState()
                    isAiDubbingEnabled = false
                    dubMixer.reset { vol -> runCatching { player.volume = vol } }
                },
                autoSkipIntroOutro = autoSkipIntroOutro,
                onToggleAutoSkipIntroOutro = { checked ->
                    appPrefs.setAutoSkipIntroOutro(checked)
                    showWatchToast(if (checked) "Auto-Skip Intro & Outro ON" else "Auto-Skip Intro & Outro OFF")
                },
                nightModeEnabled = nightModeEnabled,
                onToggleNightMode = { checked ->
                    nightModeEnabled = checked
                    showWatchToast(if (checked) "Night Mode (DRC) ON" else "Night Mode (DRC) OFF")
                },
                voiceBoostEnabled = voiceBoostEnabled,
                onToggleVoiceBoost = { checked ->
                    voiceBoostEnabled = checked
                    showWatchToast(if (checked) "Voice Boost ON" else "Voice Boost OFF")
                },
                skipSilencesEnabled = skipSilencesEnabled,
                onToggleSkipSilences = { checked ->
                    skipSilencesEnabled = checked
                    showWatchToast(if (checked) "Skip Silences (2.5x) ON" else "Skip Silences OFF")
                },
                autoSkipSponsors = autoSkipSponsors,
                onToggleAutoSkipSponsors = { checked ->
                    appPrefs.setAutoSkipSponsors(checked)
                    showWatchToast(if (checked) "Auto-Skip Sponsors ON" else "Auto-Skip Sponsors OFF")
                },
                dualSubtitlesEnabled = dualSubtitlesEnabled,
                onToggleDualSubtitles = { checked ->
                    dualSubtitlesEnabled = checked
                    showWatchToast(if (checked) "Dual Subtitles ON" else "Dual Subtitles OFF")
                },
                secondarySubtitleLangCode = secondarySubtitleLangCode,
                onSelectSecondaryLanguage = { code ->
                    secondarySubtitleLangCode = code
                    dualSubtitlesEnabled = true
                    val srcList = aiCaptionCues.ifEmpty { loadedExternalCues }
                    if (srcList.isNotEmpty()) {
                        scope.launch {
                            val translated = SyncedSubtitleTranslator.translateVideoOrLoadedSubtitles(
                                context = context,
                                videoUri = activeVideo.uri,
                                mediaKey = "${watchMediaCaptionKey}_dual_$code",
                                existingCues = srcList,
                                sourceLanguageCode = "auto",
                                targetLanguageCode = code,
                                durationMs = effectiveDuration,
                                anchorPositionMs = runCatching { player.currentPosition }.getOrDefault(0L),
                                defaultSpeechLanguage = selectedCaptionSpeechLang,
                                onProgress = { _ -> },
                                onIncrementalCues = { partial ->
                                    secondarySubtitleCues = partial
                                }
                            )
                            secondarySubtitleCues = translated
                        }
                    }
                }
            )
        }

        if (showQualitySheet) {
            val resText = if (activeVideo.width > 0 && activeVideo.height > 0) {
                "${minOf(activeVideo.width, activeVideo.height)}p"
            } else {
                controller.telemetrySnapshot.resolutionLabel.ifBlank { "Source" }
            }
            VideoQualitySheet(
                entries = controller.activeQualityEntries,
                selectedChoice = controller.selectedQualityChoice,
                isAdaptiveStream = controller.isAdaptiveStreamPlayback,
                sourceResolutionLabel = resText,
                transcodeProgress = controller.proxyTranscodeProgress,
                transcodeTargetLabel = controller.proxyTranscodingTargetLabel,
                transcodeError = controller.proxyTranscodeError,
                onSelectChoice = { choice ->
                    controller.selectVideoQuality(choice)
                },
                onCancelTranscode = {
                    controller.cancelProxyTranscode()
                },
                onDismiss = { showQualitySheet = false }
            )
        }

        val effectiveLoopMode = controller.loopMode
        val sourceMaxShortEdgePx = remember(activeVideoWidth, activeVideoHeight) {
            if (activeVideoWidth > 0 && activeVideoHeight > 0) {
                minOf(activeVideoWidth, activeVideoHeight)
            } else 0
        }

        when (activeUtilitySheet) {
            WatchUtilityOverlaySheet.NONE -> Unit

            WatchUtilityOverlaySheet.UTILITIES -> {
                PlayerMoreSettingsGlassSheet(
                    isLandscape = isWatchFullscreen && !isPortraitClip,
                    selectedQuality = controller.selectedQualityChoice.linkedOption,
                    sourceMaxShortEdgePx = sourceMaxShortEdgePx,
                    autoplayEnabled = autoplayEnabled,
                    autoSkipIntroOutro = autoSkipIntroOutro,
                    loopMode = effectiveLoopMode,
                    sleepTimerMode = sleepTimerMode,
                    sleepRemainingSeconds = sleepRemainingSeconds,
                    isOneHandMode = isOneHandMode,
                    playlistCount = upNextVideos.size,
                    badgeSummary = techSpec.badgeSummary,
                    canEditVideo = true,
                    onEditVideo = {
                        activeUtilitySheet = WatchUtilityOverlaySheet.NONE
                        val curPos = player.currentPosition.coerceAtLeast(0L)
                        player.pause()
                        onEditVideoClick(activeVideo, curPos, effectiveDuration)
                    },
                    canCleanWatermark = true,
                    onCleanWatermark = {
                        player.pause()
                        activeUtilitySheet = WatchUtilityOverlaySheet.WATERMARK
                    },
                    canRenameVideo = true,
                    onRenameVideo = {
                        activeUtilitySheet = WatchUtilityOverlaySheet.NONE
                        showRenameDialog = true
                    },
                    canHideVideo = false,
                    onHideVideo = {},
                    onOpenQuality = {
                        activeUtilitySheet = WatchUtilityOverlaySheet.NONE
                        controller.refreshQualityOptions()
                        showQualitySheet = true
                    },
                    onToggleAutoplay = { checked ->
                        scope.launch { userPrefs.setVideoAutoplayEnabled(checked) }
                        showWatchToast(if (checked) "Autoplay ON" else "Autoplay OFF")
                    },
                    onToggleAutoSkipIntroOutro = { checked ->
                        appPrefs.setAutoSkipIntroOutro(checked)
                        showWatchToast(if (checked) "Auto-Skip Intro & Outro ON" else "Auto-Skip Intro & Outro OFF")
                    },
                    autoRotateVideoEnabled = autoRotateVideoEnabled,
                    onToggleAutoRotateVideo = { checked ->
                        appPrefs.setVideoAutoRotateEnabled(checked)
                        if (checked && !isWatchOrientationLocked) {
                            watchAutoRotateController.resetLastDispatched()
                        }
                        showWatchToast(if (checked) "Auto-Rotate Video ON" else "Auto-Rotate Video OFF")
                    },
                    isOrientationLocked = isWatchOrientationLocked,
                    onToggleOrientationLock = { checked ->
                        isWatchOrientationLocked = checked
                        if (checked) {
                            val currentlyLandscape = isWatchFullscreen && !isPortraitClip
                            hostActivity?.requestedOrientation = VideoOrientationPolicy.resolveSafeLockOrientation(
                                isCurrentlyLandscape = currentlyLandscape,
                                lastSensorOrientation = activeSensorZone ?: VideoSensorOrientation.PORTRAIT
                            )
                            showWatchToast("Orientation locked")
                        } else {
                            watchAutoRotateController.resetLastDispatched()
                            VideoOrientationController.applyFullscreenWindowState(
                                activity = hostActivity,
                                fullscreen = isWatchFullscreen,
                                videoWidthPx = activeVideoWidth,
                                videoHeightPx = activeVideoHeight,
                                sensorHint = activeSensorZone
                            )
                            showWatchToast("Orientation unlocked")
                        }
                    },
                    onToggleLoop = { checked ->
                        val next = if (checked) VideoLoopMode.ONE else VideoLoopMode.OFF
                        controller.setLoopMode(next)
                        showWatchToast(next.label)
                    },
                    onCycleLoopMode = {
                        val next = controller.cycleLoopMode()
                        showWatchToast(next.label)
                    },
                    onSelectLoopMode = { mode ->
                        controller.setLoopMode(mode)
                        showWatchToast(mode.label)
                    },
                    decoderMode = controller.decoderMode,
                    onSelectDecoderMode = { mode ->
                        controller.setDecoderMode(mode)
                        showWatchToast("Decoder: ${mode.badge}")
                    },
                    onOpenSleepTimer = { activeUtilitySheet = WatchUtilityOverlaySheet.SLEEP },
                    onToggleOneHandMode = { checked ->
                        isOneHandMode = checked
                        showWatchToast(if (checked) "One-Hand mode ON" else "One-Hand mode OFF")
                    },
                    initialTmdbToken = appPrefs.tmdbReadToken.value,
                    onSaveTmdbToken = { token ->
                        appPrefs.setTmdbReadToken(token)
                        showWatchToast(
                            if (token.isBlank()) "TMDB ClearLogo token cleared" else "TMDB ClearLogo token saved"
                        )
                    },
                    initialFanartApiKey = appPrefs.fanartApiKey.value,
                    onSaveFanartApiKey = { key ->
                        appPrefs.setFanartApiKey(key)
                        showWatchToast(
                            if (key.isBlank()) "Fanart.tv ClearLogo key cleared" else "Fanart.tv ClearLogo key saved"
                        )
                    },
                    chaptersCount = videoChapters.size,
                    canGenerateAutoChapters = VideoChapterRepository.canGenerateAutoChapters(effectiveDuration),
                    isGeneratingChapters = isGeneratingChapters,
                    onOpenOrGenerateChapters = {
                        if (videoChapters.isNotEmpty()) {
                            activeUtilitySheet = WatchUtilityOverlaySheet.CHAPTERS
                        } else if (!isGeneratingChapters && VideoChapterRepository.canGenerateAutoChapters(effectiveDuration)) {
                            isGeneratingChapters = true
                            showWatchToast("Generating AI chapters...")
                            scope.launch {
                                val generated = videoChapterRepository.generateAutoChapters(
                                    videoUri = activeVideo.uri,
                                    filePath = effectiveFilePath,
                                    durationMs = effectiveDuration,
                                    cachedTranscriptCues = emptyList()
                                )
                                isGeneratingChapters = false
                                if (generated.isNotEmpty()) {
                                    videoChapters = generated
                                    activeUtilitySheet = WatchUtilityOverlaySheet.CHAPTERS
                                } else {
                                    showWatchToast("No clear topic boundaries detected")
                                }
                            }
                        }
                    },
                    onOpenMoreVideos = {
                        activeUtilitySheet = WatchUtilityOverlaySheet.NONE
                        if (isWatchFullscreen && !isPortraitClip && upNextVideos.size > 1) {
                            showMoreVideosOverlay = true
                            controlsVisible = false
                        } else {
                            isWatchFullscreen = false
                            activeSensorZone = null
                            controlsVisible = false
                        }
                    },
                    onGrabSharpFrame = {
                        if (!sharpFrameCaptureInProgress) {
                            sharpFrameCaptureInProgress = true
                            val capturePos = player.currentPosition.coerceAtLeast(0L)
                            val totalDur = player.duration.coerceAtLeast(effectiveDuration)
                            activeUtilitySheet = WatchUtilityOverlaySheet.NONE
                            showWatchToast("Evaluating ±15 sharpest frames...")
                            scope.launch {
                                val captured = SharpFrameExtractor.grabSharpestFrameAndSave(
                                    context = context,
                                    videoUri = activeVideo.uri,
                                    filePath = effectiveFilePath,
                                    centerPositionMs = capturePos,
                                    durationMs = totalDur
                                )
                                sharpFrameCaptureInProgress = false
                                if (captured != null) {
                                    InstantMediaSyncEngine.requestSync(
                                        debounceMs = 0L,
                                        isVideo = false,
                                        isResumeSweep = false
                                    )
                                    showWatchToast("Saved sharp frame to Glimpse")
                                } else {
                                    showWatchToast("Unable to extract sharp frame from this stream")
                                }
                            }
                        }
                    },
                    canGoogleLensFrame = !livePlayerIsPlaying,
                    onGoogleLensFrame = {
                        val capturePosMs = player.currentPosition.coerceAtLeast(0L)
                        activeUtilitySheet = WatchUtilityOverlaySheet.NONE
                        showWatchToast("Capturing paused frame for Google Lens...")
                        scope.launch {
                            val frameUri = PausedFrameOcrEngine.extractPausedFrameShareUri(
                                context = context,
                                videoUri = activeVideo.uri,
                                filePath = effectiveFilePath,
                                positionMs = capturePosMs
                            )
                            if (frameUri == null) {
                                showWatchToast("Unable to capture paused frame")
                            } else {
                                val res = launchGoogleLens(context, frameUri)
                                if (res == GoogleLensLaunchResult.UNAVAILABLE) {
                                    showWatchToast("Google Lens app not installed")
                                }
                            }
                        }
                    },
                    abLoopRange = abLoopRange,
                    onSetLoopA = {
                        val ms = player.currentPosition.coerceAtLeast(0L)
                        abLoopRange = abLoopRange.withPointA(ms)
                        showWatchToast("Loop Point A set at ${VideoMediaItem.formatDuration(ms)}")
                    },
                    onSetLoopB = {
                        val ms = player.currentPosition.coerceAtLeast(0L)
                        abLoopRange = abLoopRange.withPointB(ms)
                        activeUtilitySheet = WatchUtilityOverlaySheet.NONE
                        showWatchToast("Looping A–B segment")
                    },
                    onClearAbLoop = {
                        abLoopRange = AbLoopRange()
                        showWatchToast("A–B loop cleared")
                    },
                    bookmarksCount = videoBookmarks.size,
                    onPinBookmark = {
                        bookmarkPendingTsMs = player.currentPosition.coerceAtLeast(0L)
                        bookmarkDraftNote = ""
                        activeUtilitySheet = WatchUtilityOverlaySheet.NONE
                        showAddBookmarkDialog = true
                    },
                    selectedLutPreset = selectedLutPreset,
                    onOpenLutPicker = { activeUtilitySheet = WatchUtilityOverlaySheet.LUT },
                    onOpenQuickDigest = { activeUtilitySheet = WatchUtilityOverlaySheet.DIGEST },
                    canSafeViewLock = false,
                    onActivateSafeViewLock = {},
                    onOpenFileInfo = { activeUtilitySheet = WatchUtilityOverlaySheet.INFO },
                    onDismiss = { activeUtilitySheet = WatchUtilityOverlaySheet.NONE }
                )
            }

            WatchUtilityOverlaySheet.SLEEP -> {
                SleepTimerSheet(
                    currentMode = sleepTimerMode,
                    remainingSeconds = sleepRemainingSeconds,
                    selectedPresetMinutes = sleepSelectedMinutes,
                    onSelectOff = {
                        sleepTimerMode = SleepTimerMode.OFF
                        sleepRemainingSeconds = 0
                        sleepSelectedMinutes = 0
                        sleepTimerToken += 1
                        activeUtilitySheet = WatchUtilityOverlaySheet.NONE
                        showWatchToast("Sleep timer off")
                    },
                    onSelectMinutes = { mins ->
                        val clamped = UniversalPlayerFactory.clampSleepMinutes(mins)
                        sleepSelectedMinutes = clamped
                        sleepRemainingSeconds = clamped * 60
                        sleepTimerMode = SleepTimerMode.MINUTES
                        sleepTimerToken += 1
                        activeUtilitySheet = WatchUtilityOverlaySheet.NONE
                        showWatchToast("Sleep timer: $clamped min")
                    },
                    onSelectEndOfVideo = {
                        sleepTimerMode = SleepTimerMode.END_OF_VIDEO
                        sleepRemainingSeconds = 0
                        sleepSelectedMinutes = 0
                        sleepTimerToken += 1
                        activeUtilitySheet = WatchUtilityOverlaySheet.NONE
                        showWatchToast("Sleep timer: End of video")
                    },
                    onDismiss = { activeUtilitySheet = WatchUtilityOverlaySheet.NONE }
                )
            }

            WatchUtilityOverlaySheet.INFO -> {
                VideoPlayerInfoDialog(
                    activeTitle = effectiveTitle,
                    activeUri = activeVideo.uri,
                    activeFilePath = effectiveFilePath,
                    activeSizeBytes = activeVideo.sizeBytes,
                    currentVideoId = activeVideo.id,
                    videoWidth = activeVideoWidth,
                    videoHeight = activeVideoHeight,
                    durationMs = effectiveDuration,
                    techSpec = techSpec,
                    sampleMimeType = null,
                    canRenameVideo = true,
                    canHideVideo = false,
                    onRenameClick = {
                        activeUtilitySheet = WatchUtilityOverlaySheet.NONE
                        showRenameDialog = true
                    },
                    onHideClick = {},
                    onDismiss = { activeUtilitySheet = WatchUtilityOverlaySheet.NONE }
                )
            }

            WatchUtilityOverlaySheet.WATERMARK -> {
                VideoWatermarkSheet(
                    videoUri = activeVideo.uri,
                    filePath = effectiveFilePath,
                    videoTitle = effectiveTitle,
                    onDismiss = { activeUtilitySheet = WatchUtilityOverlaySheet.NONE },
                    onExportCompleted = { _, overwrote ->
                        InstantMediaSyncEngine.requestSync(
                            debounceMs = 0L,
                            isVideo = true,
                            isResumeSweep = false
                        )
                        showWatchToast(
                            if (overwrote) "Watermark removed & original updated" else "Saved cleaned video copy"
                        )
                    }
                )
            }

            WatchUtilityOverlaySheet.LUT -> {
                VideoPlayerLutSheet(
                    isLandscape = isWatchFullscreen && !isPortraitClip,
                    selectedLutPreset = selectedLutPreset,
                    isExportingLutVideo = isExportingLutVideo,
                    onSelectPreset = { preset ->
                        selectedLutPreset = preset
                        showWatchToast("LUT: ${preset.label}")
                    },
                    onExportGradedVideo = { preset ->
                        isExportingLutVideo = true
                        scope.launch {
                            val exportedUri = VideoLutEffectsEngine.exportVideoWithLut(
                                context = context,
                                sourceUri = activeVideo.uri,
                                preset = preset,
                                baseTitle = effectiveTitle.substringBeforeLast('.')
                            )
                            isExportingLutVideo = false
                            if (exportedUri != null) {
                                InstantMediaSyncEngine.requestSync(
                                    debounceMs = 0L,
                                    isVideo = true,
                                    isResumeSweep = false
                                )
                                showWatchToast("Saved graded MP4 to Movies/Glimpse_LUT")
                            } else {
                                showWatchToast("Unable to export LUT video")
                            }
                        }
                    },
                    onDismiss = { activeUtilitySheet = WatchUtilityOverlaySheet.NONE }
                )
            }

            WatchUtilityOverlaySheet.CHAPTERS -> {
                val activeIdx = VideoChapterMath.findActiveChapterIndex(videoChapters, shownPos)
                ChaptersDrawerSheet(
                    isLandscape = isWatchFullscreen && !isPortraitClip,
                    chapters = videoChapters,
                    activeChapterIndex = activeIdx,
                    loopingChapterIndex = loopingChapterIndex,
                    onSeekToChapter = { chapter ->
                        if (loopingChapterIndex != null && loopingChapterIndex != chapter.index) {
                            loopingChapterIndex = null
                        }
                        controller.seekTo(chapter.startMs)
                    },
                    onToggleLoopChapter = { chapter ->
                        val nextLoop = if (loopingChapterIndex == chapter.index) null else chapter.index
                        loopingChapterIndex = nextLoop
                        if (nextLoop != null) {
                            val cur = player.currentPosition.coerceAtLeast(0L)
                            if (cur < chapter.startMs || cur >= chapter.endMs) {
                                controller.seekTo(chapter.startMs)
                            }
                            showWatchToast("Looping chapter: ${chapter.title}")
                        } else {
                            showWatchToast("Chapter loop OFF")
                        }
                    },
                    onShareChapterTimestamp = { chapter ->
                        val ts = VideoChapterMath.formatChapterTimestamp(chapter.startMs)
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, effectiveTitle)
                            putExtra(Intent.EXTRA_TEXT, "$effectiveTitle • $ts — ${chapter.title}")
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(shareIntent, "Share chapter timestamp"))
                        }.onFailure {
                            showWatchToast("Unable to share chapter")
                        }
                    },
                    onLoadChapterThumbnail = { chapter ->
                        val path = videoChapterRepository.loadOrExtractChapterThumbnail(
                            videoUri = activeVideo.uri,
                            filePath = effectiveFilePath,
                            chapter = chapter,
                            durationMs = effectiveDuration
                        )
                        if (!path.isNullOrBlank()) {
                            videoChapters = videoChapters.map { ch ->
                                if (ch.index == chapter.index) ch.copy(thumbnailPath = path) else ch
                            }
                        }
                        path
                    },
                    onOpenQuickDigest = { activeUtilitySheet = WatchUtilityOverlaySheet.DIGEST },
                    onDismiss = { activeUtilitySheet = WatchUtilityOverlaySheet.NONE }
                )
            }

            WatchUtilityOverlaySheet.DIGEST -> {
                VideoDigestSheet(
                    cues = emptyList(),
                    chapters = videoChapters,
                    onJumpToTimestamp = { tsMs ->
                        controller.seekTo(tsMs)
                        activeUtilitySheet = WatchUtilityOverlaySheet.NONE
                    },
                    onDismiss = { activeUtilitySheet = WatchUtilityOverlaySheet.NONE }
                )
            }
        }

        if (showAddBookmarkDialog) {
            VideoPlayerAddBookmarkDialog(
                timestampMs = bookmarkPendingTsMs,
                draftNote = bookmarkDraftNote,
                onDraftNoteChange = { bookmarkDraftNote = it },
                onConfirmBookmark = { note ->
                    showAddBookmarkDialog = false
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            bookmarkDao.insertBookmark(
                                mediaStoreId = activeVideo.id,
                                videoUri = activeVideo.uri.toString(),
                                timestampMs = bookmarkPendingTsMs,
                                noteText = note
                            )
                        }
                        videoBookmarks = withContext(Dispatchers.IO) {
                            bookmarkDao.getBookmarksForVideo(activeVideo.uri.toString(), activeVideo.id)
                        }
                        showWatchToast("Pinned bookmark: $note")
                    }
                },
                onDismiss = { showAddBookmarkDialog = false }
            )
        }

        if (showRenameDialog) {
            VideoPlayerRenameDialog(
                activeUri = activeVideo.uri,
                activeFilePath = effectiveFilePath,
                activeTitle = effectiveTitle,
                effectivePlaylist = allDeviceVideos,
                onConfirmRename = { requestedBase ->
                    showRenameDialog = false
                    when (
                        val res = repository.renameVideoItem(
                            videoUri = activeVideo.uri,
                            currentFilename = effectiveTitle,
                            filePath = effectiveFilePath,
                            requestedBaseName = requestedBase,
                            commitAfterPermission = false
                        )
                    ) {
                        is MediaRepository.MediaRenameResult.Success -> {
                            val key = activeVideo.uri.toString()
                            val updatedPath = MediaRenameRepository.computeUpdatedFilePath(
                                oldFilePath = effectiveFilePath,
                                oldFilename = effectiveTitle,
                                newFilename = res.newFilename
                            )
                            renamedTitlesByUri = renamedTitlesByUri + (key to res.newFilename)
                            if (!updatedPath.isNullOrBlank()) {
                                renamedPathsByUri = renamedPathsByUri + (key to updatedPath)
                            }
                            showWatchToast("Renamed to ${res.newFilename}")
                        }
                        is MediaRepository.MediaRenameResult.RequiresWritePermission -> {
                            pendingRenameBase = requestedBase
                            videoRenamePermissionLauncher.launch(
                                IntentSenderRequest.Builder(res.intentSender).build()
                            )
                        }
                        is MediaRepository.MediaRenameResult.Failed -> {
                            showWatchToast(res.message)
                        }
                    }
                },
                onDismiss = { showRenameDialog = false }
            )
        }

        AnimatedVisibility(
            visible = watchStatusToast != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 58.dp, start = 20.dp, end = 20.dp)
                .zIndex(64f)
        ) {
            watchStatusToast?.let { toastText ->
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0xE6101218))
                        .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = toastText,
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        SeriesEpisodesOverlayHost(
            visible = controller.showSeriesEpisodesDrawer,
            isLandscape = isWatchFullscreen && !isPortraitClip,
            seriesGroup = controller.activeSeriesGroup,
            activeVideoUriString = activeVideo.uri.toString(),
            useCinemaDarkSurface = isWatchFullscreen,
            onSelectEpisode = { episode ->
                controller.selectSeriesEpisode(episode)
            },
            onDismiss = { controller.dismissSeriesEpisodesDrawer() }
        )
        }
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WatchGlassActionPill(
    icon: ImageVector,
    label: String,
    highlighted: Boolean,
    activeTint: Color = Color(0xFF60A5FA),
    isDestructive: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val fill = when {
        highlighted -> activeTint.copy(alpha = if (colors.isDark) 0.22f else 0.14f)
        isDestructive -> Color(0x1AFF453A)
        else -> colors.cardFill
    }
    val border = when {
        highlighted -> activeTint.copy(alpha = 0.55f)
        isDestructive -> Color(0x44FF6B6B)
        else -> colors.border
    }
    val contentTint = when {
        highlighted -> activeTint
        isDestructive -> Color(0xFFFF6B6B)
        else -> colors.textPrimary
    }

    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(fill)
            .border(1.dp, border, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = contentTint, modifier = Modifier.size(16.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                color = contentTint,
                fontWeight = FontWeight.SemiBold
            )
        )
    }
}

@Composable
private fun QueueControlChip(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    val fill = if (active) colors.primaryButtonFill else colors.cardFill
    val contentColor = if (active) colors.primaryButtonContent else colors.textPrimary
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(fill)
            .border(1.dp, if (active) colors.primaryButtonFill else colors.border, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = contentColor, modifier = Modifier.size(15.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                color = contentColor,
                fontWeight = FontWeight.SemiBold
            )
        )
    }
}

@Composable
private fun UpNextQueueRow(
    video: VideoMediaItem,
    isCurrentlyPlaying: Boolean,
    watchFraction: Float,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val thumbModel = remember(video.id, video.uri, video.filePath) {
        MediaVideoThumbModel(video.id, video.uri, video.filePath)
    }
    val rowBg = if (isCurrentlyPlaying) {
        if (colors.isDark) Color(0x1FFF4D8D) else Color(0x16FF4D8D)
    } else {
        Color.Transparent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .width(124.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF101014))
                .border(
                    width = if (isCurrentlyPlaying) 1.5.dp else 1.dp,
                    color = if (isCurrentlyPlaying) Color(0xFFFF4D8D) else colors.border,
                    shape = RoundedCornerShape(10.dp)
                )
        ) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(thumbModel)
                    .size(360)
                    .build(),
                imageLoader = AppImageLoader.get(context),
                contentDescription = video.filename,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(5.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color.Black.copy(alpha = 0.74f))
                    .padding(horizontal = 5.dp, vertical = 1.5.dp)
            ) {
                Text(
                    text = video.formattedDuration,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    )
                )
            }
            VideoWatchProgressBar(
                progressFraction = watchFraction,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (isCurrentlyPlaying) {
                Text(
                    text = "Now Playing",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = Color(0xFFFF4D8D),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
            Text(
                text = video.filename,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = colors.textPrimary,
                    fontWeight = if (isCurrentlyPlaying) FontWeight.Bold else FontWeight.SemiBold
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val sub = remember(video.bucketName, video.resolutionBadge, video.sizeBytes) {
                formatUpNextSubtitle(video)
            }
            if (sub.isNotBlank()) {
                Text(
                    text = sub,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = colors.textSecondary,
                        fontSize = 11.sp
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * YouTube-style full-width `16:9` card layout for the `Up Next` queue (`103865.jpg`).
 */
@Composable
private fun UpNextLargeCardItem(
    video: VideoMediaItem,
    isCurrentlyPlaying: Boolean,
    watchFraction: Float,
    onClick: () -> Unit,
    onShare: () -> Unit,
    onMoveToTrash: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val thumbModel = remember(video.id, video.uri, video.filePath) {
        MediaVideoThumbModel(video.id, video.uri, video.filePath)
    }
    var menuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (isCurrentlyPlaying) {
                    if (colors.isDark) Color(0x16FF4D8D) else Color(0x12FF4D8D)
                } else {
                    Color.Transparent
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(14.dp))
                .background(if (colors.isDark) Color(0xFF101014) else Color(0xFFE6E8EF))
                .border(
                    width = if (isCurrentlyPlaying) 1.5.dp else 1.dp,
                    color = if (isCurrentlyPlaying) Color(0xFFFF4D8D) else colors.border,
                    shape = RoundedCornerShape(14.dp)
                )
        ) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(thumbModel)
                    .size(720)
                    .build(),
                imageLoader = AppImageLoader.get(context),
                contentDescription = video.filename,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.56f)
                        )
                    )
            )
            if (isCurrentlyPlaying) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0xEBFF4D8D))
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Now Playing",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.78f))
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    text = video.formattedDuration,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    )
                )
            }
            VideoWatchProgressBar(
                progressFraction = watchFraction,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = video.filename,
                    style = MaterialTheme.typography.titleSmall.copy(
                        color = colors.textPrimary,
                        fontWeight = if (isCurrentlyPlaying) FontWeight.Bold else FontWeight.SemiBold,
                        lineHeight = 19.sp
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                val sub = remember(video.bucketName, video.resolutionBadge, video.sizeBytes) {
                    formatUpNextSubtitle(video)
                }
                if (sub.isNotBlank()) {
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = colors.textSecondary,
                            fontSize = 12.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "More options",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = colors.surfaceElevated
                ) {
                    DropdownMenuItem(
                        text = { Text("Share", color = colors.textPrimary) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = null,
                                tint = colors.textPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onShare()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Move to Trash", color = Color(0xFFFF6B6B)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                tint = Color(0xFFFF6B6B),
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onMoveToTrash()
                        }
                    )
                }
            }
        }
    }
}

private fun formatUpNextSubtitle(video: VideoMediaItem): String {
    val mb = if (video.sizeBytes > 0L) {
        String.format(Locale.US, "%.1f MB", video.sizeBytes / (1024.0 * 1024.0))
    } else {
        null
    }
    return listOfNotNull(
        video.bucketName?.takeIf { it.isNotBlank() },
        video.resolutionBadge,
        mb
    ).joinToString(" • ")
}

private fun shareVideoMedia(context: android.content.Context, video: VideoMediaItem) {
    val shareItem = ScreenshotItem(
        id = video.id,
        uri = video.uri,
        filePath = video.filePath,
        filename = video.filename,
        dateAdded = video.dateAdded,
        dateModified = video.dateAdded,
        width = video.width,
        height = video.height,
        sizeBytes = video.sizeBytes,
        isScreenshot = false,
        isVideo = true,
        durationMs = video.durationMs,
        bucketId = video.bucketId,
        bucketName = video.bucketName
    )
    ShareHelper.shareImages(context, listOf(shareItem))
}
